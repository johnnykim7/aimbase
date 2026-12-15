"""CR-247 회의 듣기: 말한 사람 묶기, 등록 목소리 대조, 다시 잇기, 시각, 추론 한 줄."""

import asyncio
import base64
import json
import threading
import time

import numpy as np
import pytest

import lane
import meeting
import speaker
from meeting import MeetingState, Params, Registry, Timeline


def unit(*values):
    vec = np.zeros(speaker.DIMENSIONS, dtype=np.float32)
    vec[: len(values)] = values
    return speaker.normalize(vec)


A = unit(1.0, 0.0)
A2 = unit(0.95, 0.31)       # A 와 가까움(0.95)
B = unit(0.0, 1.0)          # A 와 멂(0)
P = Params()


def b64(vec):
    return base64.b64encode(np.asarray(vec, dtype="<f4").tobytes()).decode()


# TC-MTG-011
def test_same_voice_gets_same_key_far_voice_gets_new_key():
    state = MeetingState(key="t:m1")
    assert state.assign(A, P).key == "S1"
    assert state.assign(A2, P).key == "S1"
    assert state.assign(B, P).key == "S2"


def test_short_segment_follows_previous_speaker():
    state = MeetingState(key="t:m1")
    state.assign(A, P)
    state.assign(B, P)
    assert state.assign(None, P).key == "S2"


# TC-MTG-012
def test_registered_voice_binds_once_and_only_above_threshold():
    state = MeetingState(key="t:m1")
    state.set_voices({"emp-1": A})
    assert state.assign(A2, P).person_id == "emp-1"
    assert state.assign(B, P).person_id is None
    # 같은 등록 목소리에 가까운 다른 말한 사람(이미 S1 에 붙음)
    other = unit(0.7, -0.71)
    sp = state.assign(other, Params(same_threshold=0.99))
    assert sp.key == "S3" and sp.person_id is None


def test_closer_registered_voice_wins():
    state = MeetingState(key="t:m1")
    state.set_voices({"far": unit(0.6, 0.8), "near": unit(0.99, 0.14)})
    assert state.assign(A, P).person_id == "near"


# TC-MTG-013
def test_resume_within_time_keeps_speakers_and_expired_starts_fresh():
    now = [0.0]
    reg = Registry(clock=lambda: now[0])
    state, resumed = reg.open("t:m1")
    assert resumed is False
    state.assign(A, P)
    assert reg.open("t:m1") == (None, False)  # 연결 중인 같은 회의
    reg.detach(state, 300)
    now[0] = 299
    again, resumed = reg.open("t:m1")
    assert resumed is True and again is state and again.speakers[0].key == "S1"
    reg.detach(again, 300)
    now[0] = 600
    fresh, resumed = reg.open("t:m1")
    assert resumed is False and fresh.speakers == []


def test_end_removes_state():
    reg = Registry()
    state, _ = reg.open("t:m1")
    state.set_voices({"emp-1": A})
    reg.remove(state)
    assert len(reg) == 0
    fresh, resumed = reg.open("t:m1")
    assert resumed is False and fresh.voices == {}


def test_other_tenant_same_meeting_is_separate():
    reg = Registry()
    a, _ = reg.open("t1:m1")
    b, _ = reg.open("t2:m1")
    assert a is not None and b is not None and a is not b


# TC-MTG-002 (받아쓰기 서버 쪽)
def test_start_with_other_method_is_ignored_not_rejected():
    raw = json.dumps({"type": "start", "meeting_key": "t:m1", "offset_ms": 0, "voices": [
        {"person_id": "emp-1", "method": speaker.METHOD, "embedding": b64(A)},
        {"person_id": "emp-2", "method": "old-v0", "embedding": "AAAA"},
    ]})
    key, offset, voices, ignored, _ = meeting.parse_start(raw)
    assert key == "t:m1" and list(voices) == ["emp-1"] and ignored == ["emp-2"]


@pytest.mark.parametrize("raw", [
    json.dumps({"type": "end"}),
    json.dumps({"type": "start"}),
    json.dumps({"type": "start", "meeting_key": "t:m1", "offset_ms": -1}),
    json.dumps({"type": "start", "meeting_key": "t:m1", "voices": [
        {"person_id": "emp-1", "method": speaker.METHOD, "embedding": "AAAA"}]}),
    "not json",
])
def test_bad_start_is_rejected(raw):
    with pytest.raises(Exception):
        meeting.parse_start(raw)


# TC-MTG-014
def _timeline(spans, now):
    tl = Timeline()
    tl.add_speech(spans)
    tl.real = int(now * meeting.SAMPLE_RATE)
    return tl


def test_short_gaps_join_and_pause_splits_turns():
    tl = _timeline([(0.0, 2.0), (2.05, 3.0), (3.3, 5.5), (7.1, 9.0)], 9.2)
    assert [(u[0], u[1]) for u in tl.utterances] == [(0.0, 5.5), (7.1, 9.0)]
    assert tl.utterances[0][2] == [(3.0, 3.3)]
    assert tl.pop_closed() == [(0.0, 5.5)]
    assert tl.pop_closed() == []            # 아직 0.5초 쉬지 않음
    tl.real = int(9.6 * meeting.SAMPLE_RATE)
    assert tl.pop_closed() == [(7.1, 9.0)]


def test_final_closes_open_utterance():
    tl = _timeline([(0.0, 2.0)], 2.1)
    assert tl.pop_closed() == []
    assert tl.pop_closed(final=True) == [(0.0, 2.0)]


def test_long_utterance_splits_at_late_inner_gap_or_at_end():
    tl = _timeline([(0.0, 6.0), (6.3, 14.0), (14.2, 21.0)], 21.0)
    assert tl.pop_closed() == [(0.0, 14.0)]
    assert [(u[0], u[1]) for u in tl.utterances] == [(14.2, 21.0)]
    tl = _timeline([(0.0, 21.0)], 21.0)
    assert tl.pop_closed() == [(0.0, 21.0)]
    tl.add_speech([(21.0, 22.0)])
    assert [(u[0], u[1]) for u in tl.utterances] == [(21.0, 22.0)]


def test_segment_times_include_offset_and_only_grow():
    sent = []

    class FakeWs:
        async def send_json(self, data):
            sent.append(data)

    conn = meeting._Connection(FakeWs(), MeetingState(key="t:m1"), 60000, Params(min_segment_ms=10**9))
    texts = iter(["내일 회의는 열시입니다.", "네 좋습니다.", "", "그럼 마치죠"])

    async def fake_transcribe(start, end):
        return next(texts)

    conn._transcribe = fake_transcribe

    async def go():
        for start, end in [(0.2, 1.9), (4.0, 5.2), (6.0, 6.4), (7.0, 9.8)]:
            await conn._emit(start, end)

    asyncio.run(go())
    assert [s["text"] for s in sent] == ["내일 회의는 열시입니다.", "네 좋습니다.", "그럼 마치죠"]
    starts = [s["start_ms"] for s in sent]
    assert starts[0] == 60200 and starts == sorted(starts)
    assert all(s["end_ms"] > s["start_ms"] >= 60000 for s in sent)
    assert [s["seq"] for s in sent] == [1, 2, 3]
    assert conn.prompt.endswith("그럼 마치죠")


# TC-MTG-010
def test_lane_runs_one_at_a_time():
    spans = []
    lock = threading.Lock()

    def work():
        start = time.monotonic()
        time.sleep(0.05)
        with lock:
            spans.append((start, time.monotonic()))

    async def go():
        await asyncio.gather(*[lane.run(work) for _ in range(5)])

    asyncio.run(go())
    spans.sort()
    assert len(spans) == 5
    assert all(spans[i][1] <= spans[i + 1][0] for i in range(4))
    assert lane.LANE._max_workers == 1 and lane.BATCH is not lane.LANE


# TC-MTG-016
class _Stdout:
    """FFmpeg 출력 흉내. 조각 크기가 들쭉날쭉하다."""

    def __init__(self, sizes):
        self.sizes = list(sizes)

    async def read(self, _):
        await asyncio.sleep(0)
        return b"\x01\x00" * (self.sizes.pop(0) // 2) if self.sizes else b""


def _connection_with(sizes):
    conn = meeting._Connection(None, MeetingState(key="t:m1"), 0, P)
    conn.ffmpeg = type("F", (), {"stdout": _Stdout(sizes)})()
    return conn


def test_audio_is_cut_into_fixed_chunks_and_rest_is_left_for_finish():
    n = meeting.BYTES_PER_CHUNK
    conn = _connection_with([n - 100, 4096, n, 300])
    fed = []

    async def feed(raw, final=False):
        fed.append(len(raw))

    conn._feed = feed
    asyncio.run(conn._decode_loop())
    assert fed == [n, n]
    assert len(conn.pcm) == 4096 - 100 + 300


def test_interim_text_is_skipped_while_audio_is_behind():
    n = meeting.BYTES_PER_CHUNK
    conn = _connection_with([])
    calls = []

    async def transcribe(start, end):
        calls.append((start, end))
        return ""

    async def send(text):
        pass

    conn._transcribe = transcribe
    conn._send_buffer = send
    conn.timeline.add_speech([(0.0, 3.0)])
    conn.pcm = bytearray(n)
    asyncio.run(conn._update_buffer())
    assert calls == []
    conn.pcm = bytearray(n - 2)
    asyncio.run(conn._update_buffer())
    assert calls == [(0.0, 3.0)]


def test_audio_keeps_arriving_while_inference_is_slow():
    n = meeting.BYTES_PER_CHUNK
    conn = _connection_with([n, n, n, n])
    behind = []

    async def feed(raw, final=False):
        await asyncio.sleep(0.02)
        behind.append(conn._behind())

    conn._feed = feed
    asyncio.run(conn._decode_loop())
    assert behind == [True, True, True, False]


def test_model_is_warmed_up_only_after_idle(monkeypatch):
    ran = []
    conn = _connection_with([])
    conn.asr = type("A", (), {"transcribe": lambda self, pcm, init_prompt: ran.append("asr")})()
    monkeypatch.setattr(speaker, "embed", lambda pcm: ran.append("embed"))
    monkeypatch.setattr(lane, "_last_used", time.monotonic() - meeting.WARM_UP_IDLE_SEC - 1)
    asyncio.run(conn._warm_up())
    assert ran == ["asr", "embed"]
    asyncio.run(conn._warm_up())
    assert ran == ["asr", "embed"]
