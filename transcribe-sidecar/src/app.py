"""
Aimbase Transcribe Sidecar — 회의녹음 배치 전사 (faster-whisper)

독립 프로세스로 동작하며 BE 는 HTTP 로만 호출한다.
백엔드는 두 가지이며 환경변수로 고른다.

  WHISPER_BACKEND      mlx | faster   (기본 auto → Apple Silicon 이면 mlx)
    mlx    : lightning-whisper-mlx. Apple Silicon GPU 를 쓴다. 맥 전용.
    faster : faster-whisper(CTranslate2). CPU/CUDA. 리눅스 이관 시 이쪽.

  WHISPER_MODEL        모델 크기 (기본 large-v3)
  WHISPER_BATCH_SIZE   mlx 전용 배치 크기 (기본 12)
  WHISPER_DEVICE       faster 전용: auto | cpu | cuda      (기본 auto)
  WHISPER_COMPUTE_TYPE faster 전용: int8 | float16 | ...   (기본 auto)

  TRANSCRIBE_API_KEY   X-Api-Key 헤더로 요구할 키. 공유기 포트포워딩으로
                       인터넷에 노출되므로 반드시 설정한다. 미설정이면 기동을 거부한다.

CR-247 회의 듣기(/meeting)와 목소리 특징값(/speaker-embedding)을 더했다.
모델 추론은 lane 의 한 줄에서 하나씩 돈다(BIZ-367).
"""

import asyncio
import hmac
import logging
import os
import platform
import shutil
import tempfile
import time
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile, WebSocket
from fastapi.responses import FileResponse, JSONResponse
from pydantic import BaseModel

import lane

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
log = logging.getLogger("transcribe")

MODEL_SIZE = os.getenv("WHISPER_MODEL", "large-v3")
DEVICE = os.getenv("WHISPER_DEVICE", "auto")
COMPUTE_TYPE = os.getenv("WHISPER_COMPUTE_TYPE", "auto")
BATCH_SIZE = int(os.getenv("WHISPER_BATCH_SIZE", "12"))


def _resolve_backend() -> str:
    """Apple Silicon 이면 mlx, 아니면 faster-whisper."""
    configured = os.getenv("WHISPER_BACKEND", "auto")
    if configured != "auto":
        return configured
    return "mlx" if (platform.system() == "Darwin" and platform.machine() == "arm64") else "faster"


BACKEND = _resolve_backend()

API_KEY = os.getenv("TRANSCRIBE_API_KEY", "").strip()
if not API_KEY:
    raise RuntimeError(
        "TRANSCRIBE_API_KEY 가 비어 있다. 이 사이드카는 포트포워딩으로 인터넷에 노출되므로 "
        "인증 없이 기동하지 않는다. run.sh 또는 환경변수에 키를 설정할 것."
    )



@asynccontextmanager
async def lifespan(app: FastAPI):
    # 스트리밍 받아쓰기는 MLX 전용이다. 첫 연결이 모델 올리기(실측 약 10초)를 기다리지 않게
    # 기동 때 뒤에서 올려 둔다. 그동안 배치 전사와 /health 는 그대로 받는다.
    if BACKEND == "mlx":
        from meeting import sweep_forever
        from streaming import preload

        app.state.stream_preload = asyncio.create_task(preload())
        app.state.speaker_preload = asyncio.create_task(_preload_speaker())
        app.state.meeting_sweeper = asyncio.create_task(sweep_forever())
    yield


async def _preload_speaker():
    try:
        await _speaker_model()
    except Exception:
        log.exception("[CR-247] 목소리 모델을 미리 올리지 못했다. 첫 요청에서 다시 시도한다")


_speaker_lock = asyncio.Lock()


async def _speaker_model():
    import speaker

    async with _speaker_lock:
        if not speaker.ready():
            await lane.run_voice(speaker.load)
    return speaker


app = FastAPI(title="Aimbase Transcribe Sidecar", version="0.1.0", lifespan=lifespan)

_model = None


def _require_api_key(provided: str | None) -> None:
    """상수 시간 비교로 키를 검증한다. 실패 시 401."""
    if not provided or not hmac.compare_digest(provided, API_KEY):
        raise HTTPException(status_code=401, detail="invalid or missing X-Api-Key")


def _resolve_compute_type(device: str) -> str:
    if COMPUTE_TYPE != "auto":
        return COMPUTE_TYPE
    # CPU 에서 float16 은 지원되지 않는다. GPU 면 float16 이 가장 빠르다.
    return "float16" if device == "cuda" else "int8"


def get_model():
    """모델은 최초 요청 때 한 번만 로드하고 프로세스 수명 동안 재사용한다."""
    global _model
    if _model is not None:
        return _model

    started = time.time()
    if BACKEND == "mlx":
        from lightning_whisper_mlx import LightningWhisperMLX

        log.info("모델 로드 시작: %s (backend=mlx, batch_size=%d)", MODEL_SIZE, BATCH_SIZE)
        _model = LightningWhisperMLX(model=MODEL_SIZE, batch_size=BATCH_SIZE, quant=None)
    else:
        from faster_whisper import WhisperModel

        device = DEVICE
        if device == "auto":
            try:
                import torch

                device = "cuda" if torch.cuda.is_available() else "cpu"
            except ImportError:
                device = "cpu"

        compute_type = _resolve_compute_type(device)
        log.info("모델 로드 시작: %s (backend=faster, device=%s, compute_type=%s)",
                 MODEL_SIZE, device, compute_type)
        _model = WhisperModel(MODEL_SIZE, device=device, compute_type=compute_type)

    log.info("모델 로드 완료 (%.1fs)", time.time() - started)
    return _model


class Segment(BaseModel):
    start: float
    end: float
    text: str
    # 지어낸 글을 거르는 판단은 BE 가 설정값으로 한다(CR-160). 여기서는 모델 값만 옮긴다.
    no_speech_prob: float | None = None
    avg_logprob: float | None = None
    compression_ratio: float | None = None


class TranscribeResponse(BaseModel):
    text: str
    language: str
    duration: float
    elapsed: float
    speed_ratio: float
    segments: list[Segment]


def _transcribe_mlx(model, path: str, language: str | None):
    """lightning-whisper-mlx: segments 는 [start, end, text, 창의 값] 리스트로 나온다.

    model.transcribe 는 창의 값을 버리므로 같은 인자로 사본(vendor/lightning_transcribe.py)을 부른다.
    """
    from vendor.lightning_transcribe import transcribe_audio

    result = transcribe_audio(
        path,
        path_or_hf_repo=f"./mlx_models/{model.name}",
        language=language,
        batch_size=model.batch_size,
    )
    segments = []
    for seg in result.get("segments", []):
        if isinstance(seg, (list, tuple)) and len(seg) >= 3:
            scores = seg[3] if len(seg) >= 4 and isinstance(seg[3], dict) else {}
            # MLX 는 시간을 1/100 초 단위 정수로 준다.
            segments.append(Segment(start=seg[0] / 100.0, end=seg[1] / 100.0, text=str(seg[2]).strip(),
                                    **_scores(scores)))
        elif isinstance(seg, dict):
            segments.append(Segment(start=seg["start"], end=seg["end"], text=seg["text"].strip()))
        else:
            log.warning("알 수 없는 세그먼트 포맷 무시: %r", seg)
    return segments, result.get("language") or language or "unknown"


def _transcribe_faster(model, path: str, language: str | None, beam_size: int):
    """faster-whisper: segments 는 지연 평가라 리스트로 소비해야 추론이 돈다."""
    segments_iter, info = model.transcribe(
        path,
        language=language or None,
        beam_size=beam_size,
        vad_filter=True,
    )
    segments = [
        Segment(start=s.start, end=s.end, text=s.text.strip(), **_scores({
            "no_speech_prob": s.no_speech_prob,
            "avg_logprob": s.avg_logprob,
            "compression_ratio": s.compression_ratio,
        }))
        for s in segments_iter
    ]
    return segments, info.language


def _scores(values: dict) -> dict:
    """모델 값은 numpy 수일 수 있어 float 로 바꾼다. 없는 값은 None 으로 둔다."""
    return {
        key: (float(values[key]) if values.get(key) is not None else None)
        for key in ("no_speech_prob", "avg_logprob", "compression_ratio")
    }


@app.get("/health")
def health():
    return {
        "status": "ok",
        "backend": BACKEND,
        "model": MODEL_SIZE,
        "device": DEVICE,
        "loaded": _model is not None,
        "stream_loaded": stream_ready(),
        "speaker_loaded": speaker_ready(),
    }


def speaker_ready() -> bool:
    if BACKEND != "mlx":
        return False
    import speaker

    return speaker.ready()


def stream_ready() -> bool:
    if BACKEND != "mlx":
        return False
    from streaming import asr_ready

    return asr_ready()


@app.get("/stream-test")
def stream_test():
    """실시간 STT 확인용 테스트 페이지. 브라우저에서 마이크로 바로 검증한다."""
    return FileResponse(Path(__file__).parent / "static" / "stream.html")


@app.websocket("/stream")
async def stream(websocket: WebSocket):
    """
    CR-135: 실시간 스트리밍 STT.

    브라우저가 MediaRecorder 청크(WebM)를 바이너리로 계속 보내면
    확정/미확정 텍스트를 JSON 으로 돌려준다.

    인증: 머리값 X-Api-Key. 주소에 실은 키는 접속 기록에 남으므로 Aimbase 서버는 머리값으로 넘긴다(CR-251).
          웹소켓에 머리값을 붙이지 못하는 브라우저 시험 화면(/stream-test)과 앞 판 Aimbase 만 api_key 로 넘긴다.
    """
    from streaming import get_asr, handle_stream

    provided = websocket.headers.get("x-api-key") or websocket.query_params.get("api_key")
    if not provided or not hmac.compare_digest(provided, API_KEY):
        # accept 전에 닫으면 클라이언트가 이유를 모르므로 정책 위반 코드로 명시한다.
        await websocket.close(code=1008, reason="invalid or missing api_key")
        return

    session_id = websocket.query_params.get("session_id", "anonymous")
    # 모델이 준비되기 전에 받으면 상대는 듣는 중으로 알고 말하는데 말은 쌓이기만 한다.
    # 준비된 뒤에 받아서 첫 연결도 받는 순간부터 바로 듣게 한다.
    try:
        await get_asr()
    except Exception:
        log.exception("[CR-135] 스트리밍 ASR 을 올리지 못해 연결을 받지 않음: session=%s", session_id)
        await websocket.close(code=1011, reason="stream model unavailable")
        return
    await websocket.accept()
    log.info("[CR-135] 스트리밍 연결: session=%s", session_id)
    await handle_stream(websocket, session_id)


@app.websocket("/meeting")
async def meeting(websocket: WebSocket):
    """
    CR-247: 회의 듣기와 말한 사람 나누기. Aimbase 서버만 붙는다.

    키는 머리값 X-Api-Key 로만 받는다. 주소에 키를 실으면 접속 기록에 남는다.
    """
    from meeting import handle_meeting
    from streaming import get_asr

    provided = websocket.headers.get("x-api-key")
    if not provided or not hmac.compare_digest(provided, API_KEY):
        await websocket.close(code=1008, reason="unauthorized")
        return
    try:
        await get_asr()
        await _speaker_model()
    except Exception:
        log.exception("[CR-247] 모델을 올리지 못해 회의를 받지 않음")
        await websocket.close(code=1011, reason="model unavailable")
        return
    await websocket.accept()
    await handle_meeting(websocket)


# 소비앱이 보낸 파일을 Aimbase 가 먼저 거르지만 여기서도 끝없이 받지는 않는다.
SPEAKER_FILE_MAX_BYTES = 64 * 1024 * 1024


@app.post("/speaker-embedding")
async def speaker_embedding(
    file: UploadFile = File(...),
    min_speech_seconds: float = Form(8.0),
    same_threshold: float = Form(0.60),
    x_api_key: str | None = Header(None, alias="X-Api-Key"),
):
    """CR-247: 등록 녹음 하나로 목소리 특징값을 만든다. 녹음과 특징값은 저장하지 않는다(BIZ-364)."""
    _require_api_key(x_api_key)
    if BACKEND != "mlx":
        return _error(503, "voice_engine_unavailable")
    raw = await file.read(SPEAKER_FILE_MAX_BYTES + 1)
    if len(raw) > SPEAKER_FILE_MAX_BYTES:
        return _error(413, "voice_file_too_large")
    try:
        speaker = await _speaker_model()
    except Exception:
        log.exception("[CR-247] 목소리 모델을 올리지 못함")
        return _error(503, "voice_engine_unavailable")

    pcm = await _decode_pcm(raw)
    if pcm is None or len(pcm) == 0:
        return _error(400, "voice_invalid_audio")
    try:
        result = await lane.run_voice(speaker.enroll, pcm, min_speech_seconds, same_threshold)
    except speaker.EnrollError as e:
        return _error(400, e.code)
    log.info("[CR-247] 목소리 특징값 만듦: %.1fs 말소리", result["speech_seconds"])
    return result


def _error(status: int, code: str):
    return JSONResponse(status_code=status, content={"error": code})


async def _decode_pcm(raw: bytes):
    """아무 소리 파일이나 16kHz 한 채널 float32 로. 읽지 못하면 None."""
    import numpy as np

    proc = await asyncio.create_subprocess_exec(
        "ffmpeg", "-loglevel", "error", "-i", "pipe:0",
        "-f", "s16le", "-acodec", "pcm_s16le", "-ac", "1", "-ar", "16000", "pipe:1",
        stdin=asyncio.subprocess.PIPE, stdout=asyncio.subprocess.PIPE, stderr=asyncio.subprocess.DEVNULL,
    )
    out, _ = await proc.communicate(raw)
    if proc.returncode != 0 or not out:
        return None
    return np.frombuffer(out[: len(out) // 2 * 2], dtype=np.int16).astype(np.float32) / 32768.0


@app.post("/transcribe", response_model=TranscribeResponse)
async def transcribe(
    file: UploadFile = File(...),
    language: str | None = Form(None),
    beam_size: int = Form(5),
    x_api_key: str | None = Header(None, alias="X-Api-Key"),
):
    """오디오 파일 전체를 전사한다. 회의녹음 배치용이라 응답까지 오래 걸릴 수 있다."""
    _require_api_key(x_api_key)

    suffix = Path(file.filename or "audio").suffix or ".bin"
    tmp_path = None
    try:
        with tempfile.NamedTemporaryFile(suffix=suffix, delete=False) as tmp:
            shutil.copyfileobj(file.file, tmp)
            tmp_path = tmp.name

        def run():
            model = get_model()
            if BACKEND == "mlx":
                return _transcribe_mlx(model, tmp_path, language)
            return _transcribe_faster(model, tmp_path, language, beam_size)

        started = time.time()
        # 긴 녹음은 몇 분이 걸린다. 이벤트 루프에서 돌리면 그동안 회의와 실시간 받아쓰기가 멈추므로
        # 추론 줄 밖의 따로 줄에서 돌린다(BIZ-367).
        segments, detected_lang = await lane.run_batch(run)
        elapsed = time.time() - started
        # MLX 는 duration 을 주지 않으므로 마지막 세그먼트 끝을 쓴다.
        duration = segments[-1].end if segments else 0.0

        log.info(
            "전사 완료: %s (%.1fs 오디오, %.1fs 소요, %.1fx)",
            file.filename, duration, elapsed, duration / elapsed if elapsed else 0,
        )

        return TranscribeResponse(
            text=" ".join(s.text for s in segments).strip(),
            language=detected_lang,
            duration=duration,
            elapsed=elapsed,
            speed_ratio=duration / elapsed if elapsed else 0.0,
            segments=segments,
        )
    except HTTPException:
        raise  # 401 등 의도한 상태코드는 그대로 내보낸다.
    except Exception as e:
        log.exception("전사 실패: %s", file.filename)
        raise HTTPException(status_code=500, detail=f"transcribe failed: {e}") from e
    finally:
        if tmp_path:
            Path(tmp_path).unlink(missing_ok=True)
