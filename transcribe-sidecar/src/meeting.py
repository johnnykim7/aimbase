"""
CR-247: 회의 듣기와 말한 사람 나누기 (WS /meeting).

Aimbase 서버가 회의 하나를 연결 하나로 중계한다. 조각마다 소리 구간 검출(silero)로 말소리를 찾고,
0.5초 넘게 빈 곳으로 나눈 말소리 덩어리 하나를 마디 하나로 본다. 덩어리가 끝나면 그 소리를 통째로
받아쓰고(CR-135 와 같은 Whisper 모델), 같은 소리의 목소리 특징값으로 말한 사람(S1, S2, ...)을 정한다(BIZ-365).
아직 끝나지 않은 덩어리는 조각마다 다시 받아써 미확정 글(buffer)로 보낸다.

실시간 받아쓰기(/stream)처럼 낱말을 조금씩 확정하는 방식(LocalAgreement)은 회의에 쓰지 않는다.
확정이 몇 초에서 십여 초 늦고 들쭉날쭉해 마디와 낱말이 어긋나 말 차례 첫 낱말이 빠졌다(2026-12-15 실측).

회의 상태(말한 사람, 등록 목소리)는 이 프로세스 메모리에만 두고, end 를 받으면 바로,
끊긴 뒤 다시 잇기 시간이 지나면 지운다(BIZ-363, BIZ-364). 받아쓴 글과 특징값은 기록에 남기지 않는다.
"""

import asyncio
import json
import logging
import time
from dataclasses import dataclass, field

import numpy as np
from fastapi import WebSocket

import lane
import speaker
from streaming import SAMPLE_RATE, SILENCE_RMS, STREAM_LANG, _looks_hallucinated, _start_ffmpeg, get_asr

log = logging.getLogger("transcribe.meeting")

# 말소리를 살피는 조각 길이. 마디가 끝난 것을 이만큼 늦게 안다.
CHUNK_SEC = 1.0
BYTES_PER_CHUNK = int(SAMPLE_RATE * CHUNK_SEC) * 2
# 말소리 사이가 이만큼 비면 마디를 끊는다.
SEGMENT_PAUSE_SEC = 0.5
# 쉼 없이 길게 이어져도 이 길이 안에서 끊는다. 너무 긴 마디는 말한 사람이 바뀌어도 한 사람으로 붙는다.
SEGMENT_MAX_SEC = 20.0
# 말소리 구간이 조각 경계에서 이만큼 안으로 붙어 있으면 한 구간으로 본다.
SPEECH_JOIN_SEC = 0.15
# 마디 앞뒤로 이만큼 소리를 더 담아 받아쓴다. 검출이 말머리, 말끝을 조금 깎는다.
SEGMENT_PAD_SEC = 0.15
# 미확정 글은 열린 덩어리가 이만큼 자랄 때마다 다시 받아쓴다. 추론 줄이나 이 회의의 소리가 밀려 있으면 건너뛴다.
BUFFER_EVERY_SEC = 2.0
# 앞 마디 글을 이만큼까지 다음 받아쓰기의 실마리로 준다.
PROMPT_CHARS = 200
# Whisper 가 말소리가 아니라고 본 구간을 버리는 기준(Whisper 기본 판정과 같다).
NO_SPEECH_PROB = 0.6
LOW_LOGPROB = -1.0
# 마디 소리를 자를 수 있게 최근 소리를 이만큼 둔다.
RING_SEC = 120
START_TIMEOUT_SEC = 30
# 추론 줄을 이만큼 쓰지 않았으면 회의가 연결될 때 모델을 한 번 돌려 둔다.
WARM_UP_IDLE_SEC = 60
MAX_VOICES = 100

CLOSE_START_INVALID = 4400
CLOSE_BUSY = 4409


@dataclass
class Speaker:
    key: str
    total: np.ndarray
    person_id: str | None = None


@dataclass
class Params:
    same_threshold: float = 0.60
    person_threshold: float = 0.50
    min_segment_ms: int = 1000
    resume_seconds: int = 300


@dataclass
class MeetingState:
    key: str
    voices: dict[str, np.ndarray] = field(default_factory=dict)
    speakers: list[Speaker] = field(default_factory=list)
    last_speaker: Speaker | None = None
    seq: int = 0
    connected: bool = False
    expires_at: float = 0.0

    def set_voices(self, voices: dict[str, np.ndarray]):
        """다시 이을 때 넘어온 목록으로 바꾼다. 빠진 사람의 대조는 푼다."""
        self.voices = voices
        for sp in self.speakers:
            if sp.person_id is not None and sp.person_id not in voices:
                sp.person_id = None

    def assign(self, vec: np.ndarray | None, params: Params) -> Speaker:
        """마디 하나의 말한 사람(BIZ-365). vec 이 없으면(짧은 마디) 앞 마디 사람을 잇는다."""
        if vec is None and self.last_speaker is not None:
            return self.last_speaker
        if vec is None:
            # 회의 첫 마디가 짧아 특징값이 없으면 새 사람으로 두되 평균에는 넣지 않는다.
            chosen = Speaker(key=f"S{len(self.speakers) + 1}", total=np.zeros(speaker.DIMENSIONS, dtype=np.float32))
            self.speakers.append(chosen)
            self.last_speaker = chosen
            return chosen

        best, best_sim = None, -2.0
        for sp in self.speakers:
            if not np.any(sp.total):
                continue
            sim = speaker.cosine(vec, sp.total)
            if sim > best_sim:
                best, best_sim = sp, sim
        if best is not None and best_sim >= params.same_threshold:
            best.total = best.total + vec
            chosen = best
        else:
            empty = next((sp for sp in self.speakers if not np.any(sp.total)), None)
            if empty is not None:
                empty.total = vec.copy()
                chosen = empty
            else:
                chosen = Speaker(key=f"S{len(self.speakers) + 1}", total=vec.copy())
                self.speakers.append(chosen)
        if chosen.person_id is None:
            self._bind_person(chosen, params.person_threshold)
        self.last_speaker = chosen
        return chosen

    def _bind_person(self, sp: Speaker, threshold: float):
        """한 등록 목소리는 한 말한 사람에만 붙는다. 둘 다 가까우면 더 가까운 쪽."""
        taken = {s.person_id for s in self.speakers if s.person_id is not None}
        best, best_sim = None, -2.0
        for person_id, vec in self.voices.items():
            if person_id in taken:
                continue
            sim = speaker.cosine(sp.total, vec)
            if sim > best_sim:
                best, best_sim = person_id, sim
        if best is not None and best_sim >= threshold:
            sp.person_id = best


class Registry:
    """열린 회의와 끊겨 다시 잇기를 기다리는 회의. 메모리에만 둔다."""

    def __init__(self, clock=time.monotonic):
        self._meetings: dict[str, MeetingState] = {}
        self._clock = clock

    def open(self, key: str) -> tuple[MeetingState | None, bool]:
        """(회의, 다시 이었나). 같은 회의가 연결 중이면 (None, False)."""
        self.sweep()
        state = self._meetings.get(key)
        if state is not None and state.connected:
            return None, False
        resumed = state is not None
        if state is None:
            state = MeetingState(key=key)
            self._meetings[key] = state
        state.connected = True
        return state, resumed

    def detach(self, state: MeetingState, resume_seconds: int):
        state.connected = False
        state.expires_at = self._clock() + max(0, resume_seconds)

    def remove(self, state: MeetingState):
        if self._meetings.get(state.key) is state:
            del self._meetings[state.key]

    def sweep(self):
        now = self._clock()
        for key in [k for k, s in self._meetings.items() if not s.connected and s.expires_at <= now]:
            del self._meetings[key]

    def __len__(self):
        return len(self._meetings)


REGISTRY = Registry()


async def sweep_forever(interval: float = 30.0):
    while True:
        await asyncio.sleep(interval)
        REGISTRY.sweep()


def parse_start(raw: str) -> tuple[str, int, dict[str, np.ndarray], list[str], Params]:
    """첫 글. 모양이 틀리면 ValueError. 방식 이름이 다른 등록 목소리는 ignored 로 돌려준다(BIZ-366)."""
    msg = json.loads(raw)
    if not isinstance(msg, dict) or msg.get("type") != "start":
        raise ValueError("type")
    key = msg.get("meeting_key")
    if not isinstance(key, str) or not key or len(key) > 200:
        raise ValueError("meeting_key")
    language = msg.get("language") or STREAM_LANG
    if language != STREAM_LANG:
        raise ValueError("language")
    offset_ms = msg.get("offset_ms", 0) or 0
    if not isinstance(offset_ms, int) or isinstance(offset_ms, bool) or offset_ms < 0:
        raise ValueError("offset_ms")
    params = Params()
    for name in ("same_threshold", "person_threshold"):
        if msg.get(name) is not None:
            setattr(params, name, float(msg[name]))
    for name in ("min_segment_ms", "resume_seconds"):
        if msg.get(name) is not None:
            setattr(params, name, int(msg[name]))

    voices, ignored = {}, []
    items = msg.get("voices") or []
    if not isinstance(items, list) or len(items) > MAX_VOICES:
        raise ValueError("voices")
    for item in items:
        if not isinstance(item, dict):
            raise ValueError("voice")
        person_id = item.get("person_id")
        if not isinstance(person_id, str) or not person_id or len(person_id) > 64:
            raise ValueError("person_id")
        if item.get("method") != speaker.METHOD:
            ignored.append(person_id)
            continue
        voices[person_id] = speaker.decode(item.get("embedding") or "")
    return key, offset_ms, voices, ignored, params


class Timeline:
    """실제 소리 위치(초)로 본 최근 소리와 말소리 덩어리."""

    def __init__(self):
        self.real = 0          # 지금까지 받은 표본 수
        self._ring = np.zeros(0, dtype=np.int16)
        self._ring_start = 0
        # 말소리 덩어리 [시작, 끝, 안쪽 짧은 쉼 목록]. 사이가 SEGMENT_PAUSE_SEC 보다 짧으면 한 덩어리로 잇는다.
        self.utterances: list[list] = []

    @property
    def now(self) -> float:
        return self.real / SAMPLE_RATE

    def append(self, pcm16: np.ndarray):
        self._ring = np.concatenate([self._ring, pcm16])
        self.real += len(pcm16)
        keep = RING_SEC * SAMPLE_RATE
        if len(self._ring) > keep * 3 // 2:
            cut = len(self._ring) - keep
            self._ring = self._ring[cut:]
            self._ring_start += cut

    def audio(self, start_sec: float, end_sec: float) -> np.ndarray:
        a = max(0, int(start_sec * SAMPLE_RATE) - self._ring_start)
        b = max(a, int(end_sec * SAMPLE_RATE) - self._ring_start)
        return self._ring[a:b].astype(np.float32) / 32768.0

    def add_speech(self, spans: list[tuple[float, float]]):
        for start, end in spans:
            last = self.utterances[-1] if self.utterances else None
            gap = start - last[1] if last else None
            if last is not None and gap < SEGMENT_PAUSE_SEC:
                if gap > SPEECH_JOIN_SEC:
                    last[2].append((last[1], start))
                last[1] = max(last[1], end)
            else:
                self.utterances.append([start, end, []])

    def pop_closed(self, final: bool = False) -> list[tuple[float, float]]:
        """다 끝난 덩어리 (시작, 끝). final 이면 열린 것까지."""
        out = []
        while self.utterances:
            start, end, gaps = self.utterances[0]
            if end - start >= SEGMENT_MAX_SEC:
                self._split_long()
                start, end, gaps = self.utterances[0]
            closed = final or len(self.utterances) > 1 or self.now - end >= SEGMENT_PAUSE_SEC
            if not closed:
                break
            self.utterances.pop(0)
            out.append((start, end))
        return out

    def _split_long(self):
        """SEGMENT_MAX_SEC 를 넘은 덩어리를 안쪽 쉼 가운데 가장 늦은 곳(앞쪽 절반 뒤)에서, 없으면 끝에서 자른다."""
        start, end, gaps = self.utterances[0]
        inner = [g for g in gaps if (g[0] + g[1]) / 2 >= start + SEGMENT_MAX_SEC / 2]
        if inner:
            g = inner[-1]
            head = [start, g[0], [x for x in gaps if x[1] <= g[0]]]
            rest = [g[1], end, [x for x in gaps if x[0] >= g[1]]]
        else:
            head = [start, end, gaps]
            rest = [end, end, []]
        self.utterances[0:1] = [head, rest]

    def open_utterance(self):
        return self.utterances[-1] if self.utterances else None


def join_words(words) -> str:
    return " ".join(w[2].strip() for w in words if w[2].strip())


async def handle_meeting(websocket: WebSocket):
    """연결 하나. 받아쓰기 서버는 accept 뒤에 부른다."""
    try:
        raw = await asyncio.wait_for(websocket.receive_text(), timeout=START_TIMEOUT_SEC)
        key, offset_ms, voices, ignored, params = parse_start(raw)
    except Exception as e:
        log.info("[CR-247] 첫 글이 start 가 아님: %s", type(e).__name__)
        await _close(websocket, CLOSE_START_INVALID, "start_invalid")
        return

    state, resumed = REGISTRY.open(key)
    if state is None:
        await _close(websocket, CLOSE_BUSY, "meeting_busy")
        return
    state.set_voices(voices)
    log.info("[CR-247] 회의 연결: resumed=%s voices=%d ignored=%d", resumed, len(voices), len(ignored))

    conn = _Connection(websocket, state, offset_ms, params)
    ended = False
    try:
        await websocket.send_json({"type": "ready", "resumed": resumed, "ignored_voices": ignored})
        ended = await conn.run()
    finally:
        if ended:
            REGISTRY.remove(state)
        else:
            REGISTRY.detach(state, params.resume_seconds)
        log.info("[CR-247] 회의 연결 끝: ended=%s 소리 %.0f초 받아쓰기 %d번 평균 %.2f초(줄 기다림 포함)", ended,
                 conn.timeline.now, conn.infer_count, conn.infer_seconds / max(1, conn.infer_count))


async def _close(websocket: WebSocket, code: int, reason: str):
    try:
        await websocket.close(code=code, reason=reason)
    except Exception:
        pass


class _Connection:
    def __init__(self, websocket: WebSocket, state: MeetingState, offset_ms: int, params: Params):
        self.ws = websocket
        self.state = state
        self.offset_ms = offset_ms
        self.params = params
        self.timeline = Timeline()
        self.asr = None
        self.ffmpeg = None
        self.pcm = bytearray()
        self.pcm_arrived = asyncio.Event()
        self.pcm_done = False
        self.last_buffer = ""
        self.buffered_until = 0.0
        self.prompt = ""
        self.infer_count = 0
        self.infer_seconds = 0.0

    async def run(self) -> bool:
        """end 를 받아 끝까지 마쳤으면 True, 끊겼으면 False."""
        self.asr = await get_asr()
        self.ffmpeg = await _start_ffmpeg()
        warm_up = asyncio.create_task(self._warm_up())
        decoder = asyncio.create_task(self._decode_loop())
        ended = False
        try:
            while True:
                msg = await self.ws.receive()
                if msg.get("type") == "websocket.disconnect":
                    break
                data = msg.get("bytes")
                if data:
                    self.ffmpeg.stdin.write(data)
                    await self.ffmpeg.stdin.drain()
                    continue
                text = msg.get("text")
                if text and _is_end(text):
                    ended = True
                    break
        except Exception as e:
            log.info("[CR-247] 수신 중단: %s", type(e).__name__)
        finally:
            warm_up.cancel()
            try:
                self.ffmpeg.stdin.close()
            except Exception:
                pass

        if not ended:
            decoder.cancel()
            self._kill()
            return False

        try:
            await asyncio.wait_for(decoder, timeout=60)
            await self._finish()
            await self.ws.send_json({"type": "final"})
            await self.ws.close(code=1000)
        except Exception as e:
            log.exception("[CR-247] 마무리 중단: %s", type(e).__name__)
            await _close(self.ws, 1011, "upstream")
        finally:
            self._kill()
        return True

    def _kill(self):
        try:
            self.ffmpeg.kill()
        except Exception:
            pass

    async def _warm_up(self):
        """
        오래 쉰 모델은 메모리에서 밀려나 첫 추론이 십여 초 걸린다(2026-12-15 59 실측, 10시간 쉰 뒤 첫 마디 20초).
        첫 말이 오기 전에 빈 소리로 한 번 돌린다.
        """
        if lane.idle_seconds() < WARM_UP_IDLE_SEC:
            return
        asr, silence = self.asr, np.zeros(SAMPLE_RATE, dtype=np.float32)

        def run():
            asr.transcribe(silence, init_prompt="")
            speaker.embed(silence)

        try:
            await lane.run(run)
        except Exception as e:
            log.warning("[CR-247] 모델 준비 추론 실패: %s", type(e).__name__)

    async def _read_pcm(self):
        """추론이 늦어도 소리는 계속 받아 둔다. 쌓인 양으로 이 회의가 밀렸는지 안다."""
        try:
            while chunk := await self.ffmpeg.stdout.read(4096):
                self.pcm.extend(chunk)
                self.pcm_arrived.set()
        finally:
            self.pcm_done = True
            self.pcm_arrived.set()

    async def _decode_loop(self):
        reader = asyncio.create_task(self._read_pcm())
        try:
            while True:
                while self._behind():
                    # 조각 길이를 고정한다. 길이가 들쭉날쭉하면 같은 소리도 마디 경계와 말한 사람이 달라진다.
                    raw = bytes(self.pcm[:BYTES_PER_CHUNK])
                    del self.pcm[:BYTES_PER_CHUNK]
                    try:
                        await self._feed(raw)
                    except Exception:
                        # 한 조각을 잃어도 회의는 이어 간다. 소비앱 연결이 끊긴 경우는 수신 쪽에서 끝난다.
                        log.exception("[CR-247] 조각 처리 실패")
                if self.pcm_done:
                    break
                self.pcm_arrived.clear()
                await self.pcm_arrived.wait()
            await reader
        finally:
            reader.cancel()

    def _behind(self) -> bool:
        """처리하지 않은 소리가 한 조각 넘게 쌓였는지."""
        return len(self.pcm) >= BYTES_PER_CHUNK

    async def _feed(self, raw: bytes, final: bool = False):
        pcm16 = np.frombuffer(raw[: len(raw) // 2 * 2], dtype=np.int16)
        start = self.timeline.now
        self.timeline.append(pcm16)
        pcm = pcm16.astype(np.float32) / 32768.0
        spans = []
        if len(pcm) and float(np.sqrt(np.mean(pcm ** 2))) >= SILENCE_RMS:
            try:
                spans = await lane.run(speaker.speech_spans, pcm)
            except Exception as e:
                log.warning("[CR-247] 소리 구간 검출 실패: %s", type(e).__name__)
                spans = [(0, len(pcm))]
        self.timeline.add_speech([(start + s / SAMPLE_RATE, start + e / SAMPLE_RATE) for s, e in spans])

        for seg_start, seg_end in self.timeline.pop_closed(final):
            await self._emit(seg_start, seg_end)
        if not final:
            await self._update_buffer()

    async def _finish(self):
        """end 뒤 남은 소리까지 받아쓴다. 열린 덩어리도 마디로 닫는다."""
        await self._feed(bytes(self.pcm), final=True)
        self.pcm = bytearray()

    async def _transcribe(self, start: float, end: float) -> str:
        clip = self.timeline.audio(max(0.0, start - SEGMENT_PAD_SEC), end + SEGMENT_PAD_SEC)
        if len(clip) < SAMPLE_RATE // 4:
            return ""
        asr, prompt = self.asr, self.prompt

        def run():
            return asr.transcribe(clip, init_prompt=prompt)

        started = time.monotonic()
        segments = await lane.run(run)
        self.infer_count += 1
        self.infer_seconds += time.monotonic() - started
        text = " ".join(
            str(seg.get("text", "")).strip()
            for seg in segments
            if not (seg.get("no_speech_prob", 0) > NO_SPEECH_PROB and seg.get("avg_logprob", 0) < LOW_LOGPROB)
        ).strip()
        return "" if _looks_hallucinated(text) else text

    async def _update_buffer(self):
        """열린 덩어리를 받아써 미확정 글로 보낸다. 추론 줄이나 이 회의의 소리가 밀려 있으면 건너뛴다(마디 받아쓰기가 먼저다)."""
        open_utt = self.timeline.open_utterance()
        if open_utt is None:
            await self._send_buffer("")
            return
        start, end, _ = open_utt
        if end - start < 1.0 or end - self.buffered_until < BUFFER_EVERY_SEC:
            return
        if lane.waiting() > 0 or self._behind():
            return
        self.buffered_until = end
        try:
            text = await self._transcribe(start, end)
        except Exception as e:
            log.warning("[CR-247] 미확정 글 받아쓰기 실패: %s", type(e).__name__)
            return
        await self._send_buffer(text)

    async def _send_buffer(self, text: str):
        if text == self.last_buffer:
            return
        self.last_buffer = text
        await self.ws.send_json({"type": "buffer", "text": text})

    async def _emit(self, start: float, end: float):
        try:
            text = await self._transcribe(start, end)
        except Exception as e:
            log.warning("[CR-247] 마디 받아쓰기 실패: %s", type(e).__name__)
            return
        self.buffered_until = 0.0
        self.last_buffer = ""
        if not text:
            return
        self.prompt = (self.prompt + " " + text)[-PROMPT_CHARS:]
        vec = None
        if (end - start) * 1000 >= self.params.min_segment_ms:
            clip = self.timeline.audio(start, end)
            if len(clip):
                try:
                    vec = await lane.run(speaker.embed, clip)
                except Exception as e:
                    log.warning("[CR-247] 특징값 실패: %s", type(e).__name__)
        sp = self.state.assign(vec, self.params)
        self.state.seq += 1
        await self.ws.send_json({
            "type": "segment",
            "seq": self.state.seq,
            "start_ms": self.offset_ms + int(round(start * 1000)),
            "end_ms": self.offset_ms + int(round(end * 1000)),
            "text": text,
            "speaker": sp.key,
            "person_id": sp.person_id,
        })


def _is_end(text: str) -> bool:
    try:
        msg = json.loads(text)
    except Exception:
        return False
    return isinstance(msg, dict) and msg.get("type") == "end"
