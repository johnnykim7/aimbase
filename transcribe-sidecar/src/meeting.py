"""
CR-247: 회의 듣기와 말한 사람 나누기 (WS /meeting).

Aimbase 서버가 회의 하나를 연결 하나로 중계한다. 소리를 이어 들으며 구간 검출(silero)로 말소리를 찾고,
0.5초 넘게 빈 곳으로 나눈 말소리 덩어리 하나를 마디 하나로 본다. 덩어리가 끝나면 그 소리를 통째로
받아쓰고(CR-135 와 같은 Whisper 모델), 같은 소리의 목소리 특징값으로 말한 사람(S1, S2, ...)을 정한다(BIZ-365).
아직 끝나지 않은 덩어리는 자랄 때마다 다시 받아써 미확정 글(buffer)로 보내고, 지금까지의 소리로
말하는 중인 사람을 판정해 정해지거나 바뀔 때 알린다(speaker, BIZ-370).

실시간 받아쓰기(/stream)처럼 낱말을 조금씩 확정하는 방식(LocalAgreement)은 회의에 쓰지 않는다.
확정이 몇 초에서 십여 초 늦고 들쭉날쭉해 마디와 낱말이 어긋나 말 차례 첫 낱말이 빠졌다(2026-12-15 실측).

회의 상태(말한 사람, 등록 목소리)는 이 프로세스 메모리에만 두고, end 를 받으면 바로,
끊긴 뒤 다시 잇기 시간이 지나면 지운다(BIZ-363, BIZ-364). 받아쓴 글과 특징값은 기록에 남기지 않는다.
"""

import asyncio
import json
import logging
import os
import time
from collections import deque
from dataclasses import dataclass, field, replace

import numpy as np
from fastapi import WebSocket

import lane
import speaker
from streaming import SAMPLE_RATE, STREAM_LANG, _looks_hallucinated, _start_ffmpeg, get_asr

log = logging.getLogger("transcribe.meeting")

# 말소리를 살피는 조각 길이. 마디가 끝난 것을 이만큼 늦게 안다.
CHUNK_SEC = 0.05
BYTES_PER_CHUNK = int(SAMPLE_RATE * CHUNK_SEC) * 2
# 말소리 사이가 이만큼 비면 마디를 끊는다. 0.3초로 줄이면 한 문장이 중간에 나뉜다(2026-12-26 실측).
SEGMENT_PAUSE_SEC = 0.5
# 말이 이만큼 멈추면 마디가 끝나기 전에 미리 받아쓴다. 말이 이어지지 않으면 그 글을 바로 확정한다.
EARLY_SEC = 0.1
# 말소리 점수가 이보다 낮은 마디는 받아쓰지 않는다. 소음에서 Whisper 가 「감사합니다」 같은 글을 지어낸다.
# 합성 음성에 소음을 섞어 재면 알아들을 수 있는 말은 0.82 이상, 소음에 묻힌 구간은 0.66 이하였다(2026-12-25).
SPEECH_SCORE = float(os.getenv("MEETING_SPEECH_SCORE", "0.7"))
# 쉼 없이 길게 이어져도 이 길이 안에서 끊는다. 너무 긴 마디는 말한 사람이 바뀌어도 한 사람으로 붙는다.
SEGMENT_MAX_SEC = 20.0
# 말소리 구간이 조각 경계에서 이만큼 안으로 붙어 있으면 한 구간으로 본다.
SPEECH_JOIN_SEC = 0.15
# 마디 앞뒤로 이만큼 소리를 더 담아 받아쓴다. 검출이 말머리, 말끝을 조금 깎는다.
SEGMENT_PAD_SEC = 0.15
# 미확정 글은 열린 덩어리가 이만큼 자랄 때마다 다시 받아쓴다. 받아쓰기 추론 줄이 밀려 있으면 건너뛴다.
BUFFER_EVERY_SEC = 2.0
# end 뒤 남은 소리와 마디를 마무리하는 시간 상한
FINISH_TIMEOUT_SEC = 60
# 말하는 중인 사람에게 새 번호를 주는 말소리 길이. 더 짧으면 아는 목소리도 기준에 못 미쳐 새 사람으로 보인다(2026-12-17 실측).
LIVE_NEW_SEC = 1.5
# 앞 마디 글을 이만큼까지 다음 받아쓰기의 실마리로 준다.
PROMPT_CHARS = 200
# Whisper 가 말소리가 아니라고 본 구간을 버리는 기준(Whisper 기본 판정과 같다).
NO_SPEECH_PROB = 0.6
LOW_LOGPROB = -1.0
# 같은 말을 되풀이한 글로 보는 압축률. mlx_whisper 가 다시 풀지 정하는 값과 같다
LOOP_COMPRESSION = 2.4
# 마디 소리를 자를 수 있게 최근 소리를 이만큼 둔다.
RING_SEC = 120
START_TIMEOUT_SEC = 30
# 추론 줄을 이만큼 쓰지 않았으면 회의가 연결될 때 모델을 한 번 돌려 둔다.
WARM_UP_IDLE_SEC = 60
MAX_VOICES = 100
MAX_TERMS = 50
TERM_CHARS = 30
# Whisper 는 실마리가 223토큰을 넘으면 앞부분을 버린다. 업무 용어를 뒤에 두고 이만큼까지만 쓴다.
TERMS_TOKENS = 160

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

        chosen = self._match(vec, params)
        if chosen is not None:
            chosen.total = chosen.total + vec
        else:
            chosen = self._voiceless()
            if chosen is not None:
                chosen.total = vec.copy()
            else:
                chosen = Speaker(key=self._next_key(), total=vec.copy())
                self.speakers.append(chosen)
        if chosen.person_id is None:
            chosen.person_id = self._person(chosen.total, params)
        self.last_speaker = chosen
        return chosen

    def guess(self, vec: np.ndarray, params: Params, allow_new: bool) -> tuple[str, str | None] | None:
        """지금 이 소리로 확정하면 assign 이 줄 (키, 담당자 번호). 회의 상태는 바꾸지 않는다(BIZ-370)."""
        known = self._match(vec, params)
        if known is not None:
            return known.key, known.person_id or self._person(known.total + vec, params)
        if not allow_new:
            return None
        voiceless = self._voiceless()
        return voiceless.key if voiceless is not None else self._next_key(), self._person(vec, params)

    def after(self, vecs: list[np.ndarray | None], params: Params) -> "MeetingState":
        """확정을 기다리는 마디들이 차례로 확정된 뒤의 상태 사본. 이 회의는 바꾸지 않는다."""
        ahead = MeetingState(key=self.key, voices=self.voices, speakers=[replace(sp) for sp in self.speakers])
        if self.last_speaker is not None:
            ahead.last_speaker = next(sp for sp in ahead.speakers if sp.key == self.last_speaker.key)
        for vec in vecs:
            ahead.assign(vec, params)
        return ahead

    def _match(self, vec: np.ndarray, params: Params) -> Speaker | None:
        """같은 사람으로 볼 만큼 가까운 말한 사람 가운데 가장 가까운 사람."""
        best, best_sim = None, -2.0
        for sp in self.speakers:
            if not np.any(sp.total):
                continue
            sim = speaker.cosine(vec, sp.total)
            if sim > best_sim:
                best, best_sim = sp, sim
        return best if best_sim >= params.same_threshold else None

    def _voiceless(self) -> Speaker | None:
        """짧은 첫 마디로 번호만 받고 목소리는 아직 모르는 말한 사람."""
        return next((sp for sp in self.speakers if not np.any(sp.total)), None)

    def _next_key(self) -> str:
        return f"S{len(self.speakers) + 1}"

    def _person(self, total: np.ndarray, params: Params) -> str | None:
        """한 등록 목소리는 한 말한 사람에만 붙는다. 둘 다 가까우면 더 가까운 쪽."""
        taken = {s.person_id for s in self.speakers if s.person_id is not None}
        best, best_sim = None, -2.0
        for person_id, vec in self.voices.items():
            if person_id in taken:
                continue
            sim = speaker.cosine(total, vec)
            if sim > best_sim:
                best, best_sim = person_id, sim
        return best if best_sim >= params.person_threshold else None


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


def parse_terms(items) -> list[str]:
    """업무 용어. 모양이 틀리면 ValueError."""
    if items is None:
        return []
    if not isinstance(items, list) or len(items) > MAX_TERMS or not all(isinstance(t, str) for t in items):
        raise ValueError("terms")
    terms = [" ".join(t.split()) for t in items]
    if any(not 1 <= len(t) <= TERM_CHARS for t in terms):
        raise ValueError("term")
    return list(dict.fromkeys(terms))


def fit_terms(terms: list[str]) -> tuple[str, list[str]]:
    """받아쓰기 실마리로 쓸 글과 길이 한도를 넘어 쓰지 않는 용어(BIZ-397)."""
    if not terms:
        return "", []
    from mlx_whisper.tokenizer import get_tokenizer  # 맥에만 있다

    tokenizer = get_tokenizer(True, num_languages=100, language=STREAM_LANG, task="transcribe")
    hint = ""
    for i, term in enumerate(terms):
        longer = f"{hint}, {term}" if hint else term
        if len(tokenizer.encode(f" {longer}.")) > TERMS_TOKENS:
            return f"{hint}.", terms[i:]
        hint = longer
    return f"{hint}.", []


def parse_start(raw: str) -> tuple[str, int, dict[str, np.ndarray], list[str], list[str], Params]:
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
    return key, offset_ms, voices, ignored, parse_terms(msg.get("terms")), params


@dataclass
class Closed:
    """끝나서 확정을 기다리는 덩어리. 받아쓰기가 밀려도 소리를 잃지 않게 끝난 때의 소리를 함께 둔다."""
    start: float
    end: float
    sound: np.ndarray          # 받아쓸 소리. 앞뒤로 SEGMENT_PAD_SEC 를 더 담는다
    voice: np.ndarray | None   # 목소리 특징값. 짧은 마디는 없다
    noticed: float = 0.0       # 말이 끝난 것을 안 때(time.monotonic)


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

    def padded(self, start: float, end: float) -> np.ndarray:
        return self.audio(max(0.0, start - SEGMENT_PAD_SEC), end + SEGMENT_PAD_SEC)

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
        key, offset_ms, voices, ignored, terms, params = parse_start(raw)
        hint, ignored_terms = fit_terms(terms)
    except Exception as e:
        log.info("[CR-247] 첫 글이 start 가 아님: %s", type(e).__name__)
        await _close(websocket, CLOSE_START_INVALID, "start_invalid")
        return

    state, resumed = REGISTRY.open(key)
    if state is None:
        await _close(websocket, CLOSE_BUSY, "meeting_busy")
        return
    state.set_voices(voices)
    log.info("[CR-247] 회의 연결: resumed=%s voices=%d ignored=%d terms=%d ignored_terms=%d", resumed,
             len(voices), len(ignored), len(terms), len(ignored_terms))

    conn = _Connection(websocket, state, offset_ms, params, hint)
    ended = False
    try:
        await websocket.send_json({"type": "ready", "resumed": resumed, "ignored_voices": ignored,
                                   "ignored_terms": ignored_terms})
        ended = await conn.run()
    finally:
        if ended:
            REGISTRY.remove(state)
        else:
            REGISTRY.detach(state, params.resume_seconds)
        log.info("[CR-247] 회의 연결 끝: ended=%s 소리 %.0f초 받아쓰기 %d번 평균 %.2f초(줄 기다림 포함)", ended,
                 conn.timeline.now, conn.infer_count, conn.infer_seconds / max(1, conn.infer_count))
        log.info("[CR-247] 회의 소리: 조각 %d 말소리 없음 %d 소음으로 버린 마디 %d 말소리 크기 중앙값 %.4f 확정 지연 중앙값 %.2f초",
                 conn.chunk_count, conn.silent_chunks, conn.dropped,
                 np.median(conn.levels) if conn.levels else 0.0, np.median(conn.delays) if conn.delays else 0.0)


async def _close(websocket: WebSocket, code: int, reason: str):
    try:
        await websocket.close(code=code, reason=reason)
    except Exception:
        pass


class _Connection:
    def __init__(self, websocket: WebSocket, state: MeetingState, offset_ms: int, params: Params, hint: str = ""):
        self.ws = websocket
        self.state = state
        self.offset_ms = offset_ms
        self.params = params
        self.timeline = Timeline()
        self.hearing: speaker.SpeechStream | None = None
        self.asr = None
        self.ffmpeg = None
        self.pcm = bytearray()
        self.pcm_done = False
        self.pcm_arrived = asyncio.Event()
        self.closed: deque[Closed] = deque()
        self.heard = asyncio.Event()  # 소리를 한 조각 처리해 받아쓸 것이 생겼을 수 있음
        self.finishing = False
        self.last_buffer = ""
        self.buffered_until = 0.0
        # 말하는 중인 사람으로 마지막에 보낸 (키, 담당자 번호)와 그때 본 덩어리의 시작, 끝, 다시 판정할 때(초)
        self.live: tuple[str, str | None] | None = None
        self.live_start = 0.0
        self.live_end = 0.0
        self.live_next = 0.0
        self.prompt = ""
        self.hint = hint  # 업무 용어를 이은 글
        self.infer_count = 0
        self.infer_seconds = 0.0
        # 미리 받아쓴 마디의 (시작, 끝), 글, 받아쓴 시각
        self.early: tuple[tuple[float, float], str, tuple[float, float, float]] | None = None
        # 기록에 남길 수. 글과 소리는 남기지 않는다.
        self.chunk_count = 0
        self.silent_chunks = 0
        self.dropped = 0
        self.levels: list[float] = []
        self.delays: list[float] = []
        # 받아쓰기 구간별 처리 시각. 소리 끝(초)과 그 소리가 도착한 때, 마지막 받아쓰기의 (요청, 시작, 끝)
        self.pcm_total = 0
        self.arrivals: deque[tuple[float, float]] = deque()
        self.last_run = (0.0, 0.0, 0.0)

    async def run(self) -> bool:
        """end 를 받아 끝까지 마쳤으면 True, 끊겼으면 False."""
        self.asr = await get_asr()
        self.hearing = await lane.run_voice(speaker.SpeechStream)
        self.ffmpeg = await _start_ffmpeg()
        warm_up = asyncio.create_task(self._warm_up())
        listener = asyncio.create_task(self._listen_loop())
        writer = asyncio.create_task(self._write_loop())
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
            listener.cancel()
            writer.cancel()
            self._kill()
            return False

        try:
            await asyncio.wait_for(listener, timeout=FINISH_TIMEOUT_SEC)
            await self._finish()
            await asyncio.wait_for(writer, timeout=FINISH_TIMEOUT_SEC)
            await self.ws.send_json({"type": "final"})
            await self.ws.close(code=1000)
        except Exception as e:
            log.exception("[CR-247] 마무리 중단: %s", type(e).__name__)
            await _close(self.ws, 1011, "upstream")
        finally:
            listener.cancel()
            writer.cancel()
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
        try:
            await lane.run_voice(speaker.embed, silence)
            await lane.run(lambda: asr.transcribe(silence, init_prompt=""))
        except Exception as e:
            log.warning("[CR-247] 모델 준비 추론 실패: %s", type(e).__name__)

    async def _read_pcm(self):
        try:
            while chunk := await self.ffmpeg.stdout.read(4096):
                self.pcm.extend(chunk)
                self.pcm_total += len(chunk)
                self.arrivals.append((self.pcm_total / 2 / SAMPLE_RATE, time.monotonic()))
                self.pcm_arrived.set()
        finally:
            self.pcm_done = True
            self.pcm_arrived.set()

    async def _listen_loop(self):
        """소리를 받아 말소리 덩어리를 나누고 말하는 중인 사람을 알린다. 글은 _write_loop 가 받아쓴다."""
        reader = asyncio.create_task(self._read_pcm())
        try:
            while True:
                while len(self.pcm) >= BYTES_PER_CHUNK:
                    # 조각 길이를 고정한다. 길이가 들쭉날쭉하면 같은 소리도 마디 경계와 말한 사람이 달라진다.
                    raw = bytes(self.pcm[:BYTES_PER_CHUNK])
                    del self.pcm[:BYTES_PER_CHUNK]
                    try:
                        await self._feed(raw)
                    except Exception:
                        # 한 조각을 잃어도 회의는 이어 간다.
                        log.exception("[CR-247] 조각 처리 실패")
                if self.pcm_done:
                    break
                self.pcm_arrived.clear()
                await self.pcm_arrived.wait()
            await reader
        finally:
            reader.cancel()

    async def _feed(self, raw: bytes, final: bool = False):
        pcm16 = np.frombuffer(raw[: len(raw) // 2 * 2], dtype=np.int16)
        start = self.timeline.now
        self.timeline.append(pcm16)
        spans = await self._speech(pcm16.astype(np.float32) / 32768.0, start)
        self.chunk_count += 1
        self.silent_chunks += not spans
        self.timeline.add_speech(spans)
        noticed = time.monotonic()
        for a, b in self.timeline.pop_closed(final):
            sound = self.timeline.audio(a, b)
            if len(sound):
                self.levels.append(float(np.sqrt(np.mean(sound ** 2))))
            if self.hearing.score(int(a * SAMPLE_RATE), int(b * SAMPLE_RATE)) < SPEECH_SCORE:
                self.dropped += 1
                continue
            self.closed.append(Closed(a, b, self.timeline.padded(a, b), await self._voice(a, b), noticed))
        self.heard.set()
        if not final:
            await self._update_speaker()

    async def _voice(self, start: float, end: float) -> np.ndarray | None:
        """끝난 덩어리의 목소리 특징값. 짧으면 없다."""
        clip = self.timeline.audio(start, end)
        if (end - start) * 1000 < self.params.min_segment_ms or not len(clip):
            return None
        try:
            return await lane.run_voice(speaker.embed, clip)
        except Exception as e:
            log.warning("[CR-247] 특징값 실패: %s", type(e).__name__)
            return None

    async def _write_loop(self):
        """끝난 덩어리를 차례로 확정하고, 남은 것이 없으면 열린 덩어리를 미확정 글로 받아쓴다."""
        while True:
            await self.heard.wait()
            self.heard.clear()
            while self.closed:
                first = self.closed[0]
                try:
                    if self.early and self.early[0] == (first.start, first.end):
                        text, run = self.early[1:]
                    else:
                        text = await self._transcribe(first.sound)
                        run = self.last_run
                except Exception as e:
                    # 한 마디를 잃어도 회의는 이어 간다. 소비앱 연결이 끊긴 경우는 수신 쪽에서 끝난다.
                    log.warning("[CR-247] 마디 받아쓰기 실패: %s", type(e).__name__)
                    text, run = "", self.last_run
                try:
                    await self._emit(self.closed.popleft(), text)
                    if text:
                        self._log_times(first, run)
                except Exception:
                    log.exception("[CR-247] 마디 처리 실패")
            if self.finishing:
                return
            try:
                if not await self._write_early():
                    await self._update_buffer()
            except Exception:
                log.exception("[CR-247] 미확정 글 처리 실패")

    async def _write_early(self) -> bool:
        """말이 잠깐 멈췄으면 열린 덩어리를 확정할 때와 같게 받아써 둔다. 멈춘 때이면 True."""
        utterance = self.timeline.open_utterance()
        if utterance is None or self.timeline.now - utterance[1] < EARLY_SEC:
            return False
        start, end, _ = utterance
        if self.early is None or self.early[0] != (start, end):
            text = await self._transcribe(self.timeline.padded(start, end))
            self.early = (start, end), text, self.last_run
            self.heard.set()
        return True

    async def _speech(self, pcm: np.ndarray, start: float) -> list[tuple[float, float]]:
        """start 초에서 시작하는 소리까지 듣고 알게 된 말소리 구간(초)."""
        if not len(pcm):
            return []
        try:
            spans = await lane.run_voice(self.hearing.feed, pcm)
        except Exception as e:
            log.warning("[CR-247] 소리 구간 검출 실패: %s", type(e).__name__)
            return [(start, start + len(pcm) / SAMPLE_RATE)]
        return [(a / SAMPLE_RATE, b / SAMPLE_RATE) for a, b in spans]

    async def _finish(self):
        """end 뒤 남은 소리까지 처리한다. 열린 덩어리도 마디로 닫고, 다 확정하면 _write_loop 가 끝난다."""
        rest, self.pcm = bytes(self.pcm), bytearray()
        await self._feed(rest, final=True)
        self.finishing = True

    async def _transcribe(self, clip: np.ndarray, draft: bool = False) -> str | None:
        """
        받아쓴 글. 미확정 글(draft)은 되풀이해 풀려도 다시 풀지 않고 None 을 준다.
        다시 풀면 몇 초가 걸려 뒤에 올 확정 글까지 늦어진다.
        """
        if len(clip) < SAMPLE_RATE // 4:
            return ""
        asr, prompt = self.asr, f"{self.prompt} {self.hint}".strip()
        options = {"temperature": 0.0} if draft else {}

        started = 0.0

        def run():
            nonlocal started
            started = time.monotonic()
            return asr.transcribe(clip, init_prompt=prompt, **options)

        asked = time.monotonic()
        segments = await lane.run(run)
        done = time.monotonic()
        self.last_run = (asked, started, done)
        self.infer_count += 1
        self.infer_seconds += done - asked
        if draft and any(
            seg.get("compression_ratio", 0) > LOOP_COMPRESSION or seg.get("avg_logprob", 0) < LOW_LOGPROB
            for seg in segments
        ):
            return None
        text = " ".join(
            str(seg.get("text", "")).strip()
            for seg in segments
            if not (seg.get("no_speech_prob", 0) > NO_SPEECH_PROB and seg.get("avg_logprob", 0) < LOW_LOGPROB)
        ).strip()
        if _looks_hallucinated(text):
            return None if draft else ""
        return text

    async def _update_speaker(self):
        """말하는 중인 사람을 알린다(BIZ-370). 판정이 실패해도 확정 글과 미확정 글은 이어 간다."""
        try:
            await self._judge()
        except Exception as e:
            log.warning("[CR-253] 말하는 중인 사람 판정 실패: %s", type(e).__name__)

    async def _judge(self):
        utterances = self.timeline.utterances
        if not utterances or self.timeline.now - utterances[-1][1] >= SEGMENT_PAUSE_SEC:
            await self._send_speaker(None)
            return

        start, end, _ = utterances[-1]
        if start - self.live_end >= SEGMENT_PAUSE_SEC:
            await self._send_speaker(None)
        if start - self.live_start >= SEGMENT_PAUSE_SEC:
            self.live_next = 0.0
        self.live_start, self.live_end = start, end
        length = end - start
        if length * 1000 < self.params.min_segment_ms or (self.live is not None and end < self.live_next):
            return

        vec = await lane.run_voice(speaker.embed, self.timeline.audio(start, end))
        # 짧을수록 흔들리므로 자주, 길어지면 드물게 다시 본다.
        self.live_next = end + length
        # 확정을 기다리는 앞말이 먼저 번호를 받는다. 막 끝나 아직 넘기지 않은 앞말이 있으면 다음 조각까지 새 번호를 미룬다.
        ahead = self.state.after([c.voice for c in self.closed], self.params)
        allow_new = len(utterances) == 1 and length >= LIVE_NEW_SEC
        await self._send_speaker(ahead.guess(vec, self.params, allow_new))

    async def _send_speaker(self, live: tuple[str, str | None] | None):
        if live == self.live:
            return
        self.live = live
        key, person_id = live or (None, None)
        await self.ws.send_json({"type": "speaker", "speaker": key, "person_id": person_id})

    async def _update_buffer(self):
        """열린 덩어리를 받아써 미확정 글로 보낸다. 받아쓰기 추론 줄이 밀려 있으면 건너뛴다(마디 받아쓰기가 먼저다)."""
        open_utt = self.timeline.open_utterance()
        if open_utt is None:
            await self._send_buffer("")
            return
        start, end, _ = open_utt
        if end - start < 1.0 or end - self.buffered_until < BUFFER_EVERY_SEC:
            return
        if lane.waiting() > 0:
            return
        self.buffered_until = end
        try:
            text = await self._transcribe(self.timeline.padded(start, end), draft=True)
        except Exception as e:
            log.warning("[CR-247] 미확정 글 받아쓰기 실패: %s", type(e).__name__)
            return
        if text is None:
            return
        # 받아쓰는 사이 말이 멈췄으면 이 글이 마디 전체다. 다시 받아쓰지 않는다.
        self.early = (start, end), text, self.last_run
        await self._send_buffer(text)

    async def _send_buffer(self, text: str):
        if text == self.last_buffer:
            return
        self.last_buffer = text
        await self.ws.send_json({"type": "buffer", "text": text})

    async def _emit(self, segment: Closed, text: str):
        self.buffered_until = 0.0
        self.last_buffer = ""
        if not text:
            # 이 마디가 번호를 받지 않으므로 말하는 중인 사람의 번호가 당겨질 수 있다.
            self.live_next = 0.0
            return
        self.delays.append(self.timeline.now - segment.end)
        self.prompt = (self.prompt + " " + text)[-PROMPT_CHARS:]
        sp = self.state.assign(segment.voice, self.params)
        self.state.seq += 1
        await self.ws.send_json({
            "type": "segment",
            "seq": self.state.seq,
            "start_ms": self.offset_ms + int(round(segment.start * 1000)),
            "end_ms": self.offset_ms + int(round(segment.end * 1000)),
            "text": text,
            "speaker": sp.key,
            "person_id": sp.person_id,
        })

    def _arrived(self, end: float) -> float:
        """end 초까지의 소리가 도착한 때."""
        while len(self.arrivals) > 1 and self.arrivals[0][0] < end:
            self.arrivals.popleft()
        return self.arrivals[0][1] if self.arrivals else 0.0

    def _log_times(self, segment: Closed, run: tuple[float, float, float]):
        """확정 글을 보낸 직후에 부른다. 시각은 말끝 소리가 도착한 때부터 잰 초이고, 이 기록의 시각이 보낸 시각이다."""
        sent = time.monotonic()
        base = self._arrived(segment.end)
        asked, started, done = run
        log.info("[CR-263] 구간 %d(%.1f초): 말끝 도착 뒤 감지 %.2f 인식 시작 %.2f(줄 기다림 %.2f) 인식 끝 %.2f 전송 %.2f, "
                 "밀린 소리 %.2f초, 1분 부하 %.1f",
                 self.state.seq, segment.end - segment.start, segment.noticed - base, started - base, started - asked,
                 done - base, sent - base, self.pcm_total / 2 / SAMPLE_RATE - self.timeline.now, os.getloadavg()[0])


def _is_end(text: str) -> bool:
    try:
        msg = json.loads(text)
    except Exception:
        return False
    return isinstance(msg, dict) and msg.get("type") == "end"
