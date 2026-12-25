"""CR-247 목소리 특징값 만들기(TC-MTG-015). 모델 대신 정해 둔 특징값으로 판정을 본다."""

import asyncio
import base64

import numpy as np
import pytest

import speaker

SR = speaker.SAMPLE_RATE


def unit(*values):
    vec = np.zeros(speaker.DIMENSIONS, dtype=np.float32)
    vec[: len(values)] = values
    return speaker.normalize(vec)


@pytest.fixture
def fake_model(monkeypatch):
    """소리 값이 0.1 이면 A 목소리, 0.2 면 B 목소리로 본다."""
    monkeypatch.setattr(speaker, "speech_spans", lambda pcm: [(0, len(pcm))])

    def embed(pcm):
        return unit(1.0, 0.0) if float(np.mean(pcm)) < 0.15 else unit(0.0, 1.0)

    monkeypatch.setattr(speaker, "embed", embed)


def voice(value, seconds):
    return np.full(int(seconds * SR), value, dtype=np.float32)


def test_one_voice_12s_gives_192_float32(fake_model):
    result = speaker.enroll(voice(0.1, 12), 8, 0.45)
    raw = base64.b64decode(result["embedding"])
    assert result["method"] == "ecapa-voxceleb-192-v1"
    assert result["dimensions"] == 192 and len(raw) == 192 * 4
    assert result["speech_seconds"] == 12.0


def test_short_voice_is_rejected(fake_model):
    with pytest.raises(speaker.EnrollError) as e:
        speaker.enroll(voice(0.1, 5), 8, 0.45)
    assert e.value.code == "voice_too_short:min_seconds=8"


def test_two_voices_alternating_are_rejected(fake_model):
    pcm = np.concatenate([voice(0.1, 3), voice(0.2, 3)] * 4)
    with pytest.raises(speaker.EnrollError) as e:
        speaker.enroll(pcm, 8, 0.45)
    assert e.value.code == "voice_multiple_speakers"


def test_one_odd_window_is_not_rejected(fake_model):
    pcm = np.concatenate([voice(0.1, 12), voice(0.2, 3)])
    assert speaker.enroll(pcm, 8, 0.45)["dimensions"] == 192


def test_not_audio_is_none():
    import app

    assert asyncio.run(app._decode_pcm(b"this is not audio")) is None


def test_decode_rejects_wrong_size():
    with pytest.raises(ValueError):
        speaker.decode(base64.b64encode(b"\0" * 16).decode())


def test_windows_follow_speech_spans_so_turns_do_not_blend(monkeypatch):
    """두 사람이 2.5초씩 번갈아 말하면 구간마다 창을 만들어 두 무리로 갈린다."""
    turns = [voice(0.1, 2.5), voice(0.2, 2.5)] * 3
    pcm = np.concatenate(turns)
    edges = np.cumsum([0] + [len(t) for t in turns])
    monkeypatch.setattr(speaker, "speech_spans", lambda p: [(int(edges[i]), int(edges[i + 1])) for i in range(len(turns))])
    monkeypatch.setattr(speaker, "embed", lambda p: unit(1.0, 0.0) if float(np.mean(p)) < 0.15 else unit(0.0, 1.0))
    with pytest.raises(speaker.EnrollError) as e:
        speaker.enroll(pcm, 8, 0.6)
    assert e.value.code == "voice_multiple_speakers"


class _Vad:
    """소리 값을 그대로 점수로 내는 검출 모델 흉내."""

    def reset_states(self):
        pass

    def __call__(self, frame, _):
        return frame.mean()


# TC-MTG-026
@pytest.mark.parametrize("chunk", [160, 1600, 16000, 48000])
def test_stream_gives_same_speech_for_any_chunk_size(monkeypatch, chunk):
    monkeypatch.setattr(speaker, "load", lambda: None)
    monkeypatch.setattr(speaker, "_vad", _Vad())
    frame = speaker.SpeechStream.FRAME
    # 조용함 10, 말 20, 짧은 쉼 2, 말 20, 조용함 10, 250ms 가 안 되는 소리 4, 조용함
    scores = [0.0] * 10 + [0.9] * 20 + [0.0] * 2 + [0.7] * 20 + [0.0] * 10 + [0.9] * 4 + [0.0] * 40
    pcm = np.repeat(np.array(scores, dtype=np.float32), frame)
    stream = speaker.SpeechStream()
    heard = np.zeros(len(pcm), dtype=bool)
    for at in range(0, len(pcm), chunk):
        for start, end in stream.feed(pcm[at:at + chunk]):
            heard[start:end] = True
    on = np.flatnonzero(heard)
    assert (on[0], on[-1] + 1) == (10 * frame - stream.PAD, 52 * frame + stream.PAD)
    assert heard[on[0]:on[-1] + 1].all()
    assert stream.score(on[0], on[-1]) == pytest.approx(0.8, abs=0.01)
    assert stream.score(0, 5 * frame) == 0.0
