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


def closed(start, end, voice=None):
    return meeting.Closed(start, end, np.zeros(int((end - start) * speaker.SAMPLE_RATE), dtype=np.float32), voice)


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
    key, offset, voices, ignored, _, _ = meeting.parse_start(raw)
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

    conn = meeting._Connection(FakeWs(), MeetingState(key="t:m1"), 60000, P)
    texts = iter(["내일 회의는 열시입니다.", "네 좋습니다.", "", "그럼 마치죠"])

    async def go():
        for start, end in [(0.2, 1.9), (4.0, 5.2), (6.0, 6.4), (7.0, 9.8)]:
            await conn._emit(closed(start, end), next(texts))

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
    assert lane.LANE._max_workers == lane.VOICE._max_workers == 1
    assert len({id(lane.LANE), id(lane.BATCH), id(lane.VOICE)}) == 3


def test_voice_model_does_not_wait_for_transcription():
    release = threading.Event()

    async def go():
        slow = asyncio.create_task(lane.run(release.wait, 5))
        await asyncio.sleep(0.02)
        result = await asyncio.wait_for(lane.run_voice(lambda: "voice"), timeout=1)
        assert not slow.done()
        release.set()
        await slow
        return result

    assert asyncio.run(go()) == "voice"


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
    conn = _connection_with([n - 100, n + 200, n, 300])
    fed = []

    async def feed(raw, final=False):
        fed.append(len(raw))

    conn._feed = feed
    asyncio.run(conn._listen_loop())
    assert fed == [n, n, n]
    assert len(conn.pcm) == 100 + 300


def test_interim_text_is_skipped_while_transcription_is_waiting(monkeypatch):
    conn = _connection_with([])
    calls = []

    async def transcribe(clip, draft=False):
        calls.append(len(clip))
        return ""

    async def send(text):
        pass

    conn._transcribe = transcribe
    conn._send_buffer = send
    conn.timeline.append(np.ones(3 * speaker.SAMPLE_RATE, dtype=np.int16))
    conn.timeline.add_speech([(0.0, 3.0)])
    monkeypatch.setattr(lane, "waiting", lambda: 1)
    asyncio.run(conn._update_buffer())
    assert calls == []
    monkeypatch.setattr(lane, "waiting", lambda: 0)
    asyncio.run(conn._update_buffer())
    assert calls == [3 * speaker.SAMPLE_RATE]


def test_model_is_warmed_up_only_after_idle(monkeypatch):
    ran = []
    conn = _connection_with([])
    conn.asr = type("A", (), {"transcribe": lambda self, pcm, init_prompt: ran.append("asr")})()
    monkeypatch.setattr(speaker, "embed", lambda pcm: ran.append("embed"))
    monkeypatch.setattr(lane, "_last_used", time.monotonic() - meeting.WARM_UP_IDLE_SEC - 1)
    asyncio.run(conn._warm_up())
    assert sorted(ran) == ["asr", "embed"]
    asyncio.run(conn._warm_up())
    assert len(ran) == 2


# TC-MTG-017
def test_guess_tells_what_assign_would_give_without_changing_state():
    state = MeetingState(key="t:m1")
    state.set_voices({"emp-1": A, "emp-2": B})
    state.assign(A, P)
    totals = [sp.total.copy() for sp in state.speakers]

    assert state.guess(A2, P, allow_new=False) == ("S1", "emp-1")
    assert state.guess(B, P, allow_new=False) is None
    assert state.guess(B, P, allow_new=True) == ("S2", "emp-2")

    assert [sp.key for sp in state.speakers] == ["S1"]
    assert all(np.array_equal(sp.total, t) for sp, t in zip(state.speakers, totals))
    confirmed = state.assign(B, P)
    assert (confirmed.key, confirmed.person_id) == ("S2", "emp-2")


def test_guess_uses_number_given_to_short_first_segment():
    state = MeetingState(key="t:m1")
    state.assign(None, P)
    assert state.guess(A, P, allow_new=True) == ("S1", None)
    assert state.assign(A, P).key == "S1"


class _Hearing:
    """0 이 아닌 소리를 말소리로 보는 구간 검출 흉내."""

    def __init__(self):
        self.at = 0
        self.points = 0.9

    def feed(self, pcm):
        on = np.flatnonzero(pcm)
        start, self.at = self.at, self.at + len(pcm)
        return [(start + int(on[0]), start + int(on[-1]) + 1)] if len(on) else []

    def score(self, start, end):
        return self.points


class _Talk:
    """소리 값을 목소리로 보는 회의 흉내. 조각 하나는 1초이고 0 은 소리 없음이다."""

    VOICES = {1000: A, 2000: B}

    def __init__(self, monkeypatch):
        self.sent = []
        self.embedded = []
        self.clips = []
        self.loop = asyncio.new_event_loop()
        self.conn = meeting._Connection(self, MeetingState(key="t:m1"), 0, P)
        self.text_allowed = asyncio.Event()
        self.text_allowed.set()

        async def transcribe(clip, draft=False):
            self.clips.append(round(len(clip) / speaker.SAMPLE_RATE, 1))
            await self.text_allowed.wait()
            return "글"

        def embed(pcm):
            self.embedded.append(round(len(pcm) / speaker.SAMPLE_RATE, 1))
            level = int(round(float(np.median(pcm[pcm != 0])) * 32768))
            return self.VOICES[level]

        self.conn._transcribe = transcribe
        self.conn.hearing = _Hearing()
        monkeypatch.setattr(speaker, "embed", embed)

    async def send_json(self, data):
        self.sent.append(data)

    def lives(self):
        return [m["speaker"] for m in self.sent if m["type"] == "speaker"]

    def segments(self):
        return [m["speaker"] for m in self.sent if m["type"] == "segment"]

    @staticmethod
    def sound(level, seconds=1.0):
        return np.full(int(speaker.SAMPLE_RATE * seconds), level, dtype=np.int16).tobytes()

    def run(self, work):
        return self.loop.run_until_complete(work)

    async def settle(self):
        """받아쓰기가 막혀 있지 않으면 쌓인 일을 다 끝낼 때까지 기다린다."""
        for _ in range(200):
            await asyncio.sleep(0.001)
            if not self.conn.closed and not self.conn.heard.is_set():
                break

    def feed(self, *levels, seconds=1.0):
        async def go():
            writer = asyncio.create_task(self.conn._write_loop())
            for level in levels:
                await self.conn._feed(self.sound(level, seconds))
                await self.settle()
            writer.cancel()

        self.run(go())


# TC-MTG-018
def test_live_speaker_is_judged_as_speech_doubles_and_sent_only_on_change(monkeypatch):
    talk = _Talk(monkeypatch)
    talk.conn.state.assign(A, P)
    talk.feed(*[1000] * 16)
    assert talk.embedded == [1.0, 2.0, 4.0, 8.0, 16.0]
    assert talk.lives() == ["S1"]
    talk.feed(0)
    assert talk.lives() == ["S1", None]
    talk.feed(2000, 2000)
    assert talk.lives() == ["S1", None, "S2"]
    talk.feed(0)
    assert talk.segments() == ["S1", "S2"]


def test_resumed_connection_sends_live_speaker_again(monkeypatch):
    first = _Talk(monkeypatch)
    first.feed(1000, 1000)
    again = _Talk(monkeypatch)
    again.conn.state = first.conn.state
    again.feed(1000, 1000)
    assert first.lives() == again.lives() == ["S1"]


# TC-MTG-019
def test_new_number_counts_earlier_speech_waiting_for_confirmation(monkeypatch):
    talk = _Talk(monkeypatch)
    talk.conn.timeline.append(np.frombuffer(talk.sound(2000, 2.0), dtype=np.int16))
    talk.conn.timeline.add_speech([(0.0, 2.0)])
    talk.conn.closed.append(closed(0.0, 1.0, A))
    talk.run(talk.conn._update_speaker())
    assert talk.lives() == ["S2"] and talk.conn.state.speakers == []

    talk.run(talk.conn._emit(talk.conn.closed.popleft(), ""))
    talk.run(talk.conn._update_speaker())
    assert talk.lives() == ["S2", "S1"]


# TC-MTG-020
def test_sound_is_judged_without_waiting_for_the_next_one(monkeypatch):
    talk = _Talk(monkeypatch)
    sounds = [talk.sound(1000, 0.97), talk.sound(1000, 0.97)]

    class Stdout:
        async def read(self, _):
            if sounds:
                return sounds.pop(0)
            await asyncio.sleep(0.05)
            talk.before_end = talk.lives()
            return b""

    talk.conn.ffmpeg = type("F", (), {"stdout": Stdout()})()
    talk.run(talk.conn._listen_loop())
    assert talk.before_end == ["S1"]
    assert len(talk.conn.pcm) == len(talk.sound(1000, 0.04))


def test_failed_judgement_does_not_stop_text(monkeypatch):
    talk = _Talk(monkeypatch)

    def broken(pcm):
        raise RuntimeError

    monkeypatch.setattr(speaker, "embed", broken)
    talk.feed(1000, 1000, 1000, 0)
    assert {m["type"] for m in talk.sent} == {"buffer", "segment"}


# TC-MTG-021
def test_speaker_is_told_while_transcription_is_stuck_and_no_segment_is_lost(monkeypatch):
    talk = _Talk(monkeypatch)
    talk.feed(1000, 1000)

    async def stuck_then_end():
        writer = asyncio.create_task(talk.conn._write_loop())
        talk.text_allowed.clear()
        for level in (0, 2000, 2000, 0, 1000, 1000, 1000):
            await talk.conn._feed(talk.sound(level))
        while_stuck = talk.lives(), talk.segments()
        await talk.conn._finish()
        talk.text_allowed.set()
        await asyncio.wait_for(writer, timeout=5)
        return while_stuck

    lives, segments = talk.run(stuck_then_end())
    # 첫 마디는 막히기 전에 다 받아써 두어 바로 확정한다.
    assert lives == ["S1", None, "S2", None, "S1"] and segments == ["S1"]
    assert talk.segments() == ["S1", "S2", "S1"]
    ends = [(m["start_ms"], m["end_ms"]) for m in talk.sent if m["type"] == "segment"]
    assert ends == [(0, 2000), (3000, 5000), (6000, 9000)]
    assert talk.clips[-2:] == [2.3, 3.1]


class _Asr:
    def __init__(self, **segment):
        self.segment = segment
        self.options = []
        self.prompts = []

    def transcribe(self, clip, init_prompt="", **options):
        self.prompts.append(init_prompt)
        self.options.append(options)
        return [self.segment]


@pytest.mark.parametrize("segment, draft, final", [
    ({"text": "다음 달 인력입니다.", "compression_ratio": 1.1, "avg_logprob": -0.2}, "다음 달 인력입니다.", "다음 달 인력입니다."),
    ({"text": "이 상황에서는 이 상황에서는", "compression_ratio": 2.5, "avg_logprob": -0.2}, None, "이 상황에서는 이 상황에서는"),
    ({"text": "알 수 없는 글", "compression_ratio": 1.1, "avg_logprob": -1.2}, None, "알 수 없는 글"),
    ({"text": "정리 정리 정리 정리 정리", "compression_ratio": 1.5, "avg_logprob": -0.2}, None, ""),
])
def test_draft_is_transcribed_once_and_untrusted_text_is_held(segment, draft, final):
    conn = meeting._Connection(None, MeetingState(key="t:m1"), 0, P)
    conn.asr = _Asr(**segment)
    clip = np.zeros(speaker.SAMPLE_RATE, dtype=np.float32)

    async def both():
        return await conn._transcribe(clip, draft=True), await conn._transcribe(clip)

    assert asyncio.new_event_loop().run_until_complete(both()) == (draft, final)
    assert conn.asr.options == [{"temperature": 0.0}, {}]


def test_untrusted_draft_keeps_the_text_already_shown(monkeypatch):
    talk = _Talk(monkeypatch)
    texts = iter(["다음 달", None, "다음 달 인력을 늘립니다."])

    async def transcribe(clip, draft=False):
        return next(texts) if draft else "글"

    talk.conn._transcribe = transcribe
    talk.feed(1000, 1000, 1000, 1000, 1000, 1000)
    assert [m["text"] for m in talk.sent if m["type"] == "buffer"] == ["다음 달", "다음 달 인력을 늘립니다."]


# TC-MTG-024
def test_pause_is_transcribed_early_and_confirmed_without_another_run(monkeypatch):
    talk = _Talk(monkeypatch)
    talk.feed(*[1000] * 6, seconds=0.1)
    talk.clips.clear()
    talk.feed(0, 0, 0, seconds=0.1)
    assert len(talk.clips) == 1 and talk.segments() == []
    talk.feed(0, 0, 0, seconds=0.1)
    assert len(talk.clips) == 1 and talk.segments() == ["S1"]


# TC-MTG-032
def test_times_of_each_confirmed_segment_are_logged_without_its_text(monkeypatch, caplog):
    conn = meeting._Connection(None, MeetingState(key="t:m1", seq=3), 0, P)
    conn.arrivals.extend([(1.0, 100.0), (2.0, 101.0), (2.1, 101.1)])
    conn.pcm_total = int(3.0 * speaker.SAMPLE_RATE) * 2
    monkeypatch.setattr(meeting.time, "monotonic", lambda: 102.0)
    segment = closed(0.5, 1.9, A)
    segment.noticed = 101.5
    with caplog.at_level("INFO", logger="transcribe.meeting"):
        conn._log_times(segment, (101.2, 101.3, 101.9))
    line = caplog.messages[0]
    assert "구간 3(1.4초): 말끝 도착 뒤 감지 0.50 인식 시작 0.30(줄 기다림 0.10) 인식 끝 0.90 전송 1.00" in line
    assert "밀린 소리 3.00초" in line


def test_speech_going_on_after_a_short_pause_is_transcribed_as_a_whole(monkeypatch):
    talk = _Talk(monkeypatch)
    talk.feed(*[1000] * 6, 0, 0, 0, *[1000] * 6, *[0] * 6, seconds=0.1)
    assert talk.segments() == ["S1"]
    ends = [(m["start_ms"], m["end_ms"]) for m in talk.sent if m["type"] == "segment"]
    assert ends == [(0, 1500)]
    assert talk.clips[-1] >= 1.5


# TC-MTG-025
def test_quiet_speech_is_kept_and_noise_heard_as_speech_is_dropped(monkeypatch):
    talk = _Talk(monkeypatch)
    talk.VOICES = {10: A}
    talk.feed(10, 10, 0)
    assert talk.segments() == ["S1"] and talk.conn.dropped == 0

    talk.conn.hearing.points = meeting.SPEECH_SCORE - 0.01
    talk.feed(10, 10, 0)
    assert talk.segments() == ["S1"] and talk.conn.dropped == 1
    assert (talk.conn.chunk_count, talk.conn.silent_chunks) == (6, 2)
    assert talk.conn.levels == pytest.approx([10 / 32768] * 2)


def _start(**extra):
    return json.dumps({"type": "start", "meeting_key": "t:m1", **extra})


# TC-MTG-027
@pytest.mark.parametrize("extra, terms", [
    ({}, []),
    ({"terms": None}, []),
    ({"terms": []}, []),
    ({"terms": [" 물동량 ", "입고   검수", "물동량", "3PL"]}, ["물동량", "입고 검수", "3PL"]),
])
def test_terms_are_read_in_order_once_with_spaces_tidied(extra, terms):
    assert meeting.parse_start(_start(**extra))[4] == terms


# TC-MTG-028
@pytest.mark.parametrize("terms", ["물동량", {"a": 1}, [1], [None], [" "], ["가" * 31], ["물동량"] * 51])
def test_malformed_terms_are_rejected(terms):
    with pytest.raises(ValueError):
        meeting.parse_start(_start(terms=terms))


def test_terms_at_the_limit_are_accepted():
    assert len(meeting.parse_start(_start(terms=["가" * 30] + [f"용어{i}" for i in range(49)]))[4]) == 50


# TC-MTG-029
def test_terms_over_the_length_limit_are_left_out_from_the_end_and_never_cut_by_the_model():
    terms = [f"입고검수{i}" for i in range(50)]
    hint, ignored = meeting.fit_terms(terms)
    used = terms[:len(terms) - len(ignored)]
    assert ignored and used and used + ignored == terms
    assert hint == ", ".join(used) + "."

    from mlx_whisper.tokenizer import get_tokenizer

    tokenizer = get_tokenizer(True, num_languages=100, language="ko", task="transcribe")
    whole = tokenizer.encode(" " + "뷁" * meeting.PROMPT_CHARS + " " + hint)
    assert len(whole) > 223 and tokenizer.decode(whole[-223:]).endswith(hint)


# TC-MTG-030, TC-MTG-031
@pytest.mark.parametrize("hint, first, later", [
    ("물동량, 3PL.", "물동량, 3PL.", "앞 마디 물동량, 3PL."),
    ("", "", "앞 마디"),
])
def test_terms_follow_the_previous_text_only_in_their_own_connection(hint, first, later):
    conn = meeting._Connection(None, MeetingState(key="t:m1"), 0, P, hint)
    conn.asr = _Asr(text="글")
    clip = np.zeros(speaker.SAMPLE_RATE, dtype=np.float32)

    async def go():
        await conn._transcribe(clip, draft=True)
        conn.prompt = "앞 마디"
        await conn._transcribe(clip)

    asyncio.new_event_loop().run_until_complete(go())
    assert conn.asr.prompts == [first, later]


# TC-MTG-030
def test_ready_tells_left_out_terms_and_log_has_only_counts(monkeypatch, caplog):
    terms = [f"입고검수{i}" for i in range(50)]
    hints, sent = [], []

    class Ws:
        async def receive_text(self):
            return _start(meeting_key="t:terms", terms=terms)

        async def send_json(self, data):
            sent.append(data)

    async def run(self):
        hints.append(self.hint)
        return True

    monkeypatch.setattr(meeting._Connection, "run", run)
    with caplog.at_level("INFO"):
        asyncio.new_event_loop().run_until_complete(meeting.handle_meeting(Ws()))
    hint, ignored = meeting.fit_terms(terms)
    assert hints == [hint] and sent[0]["ignored_terms"] == ignored
    assert f"terms=50 ignored_terms={len(ignored)}" in caplog.text and "입고검수" not in caplog.text
