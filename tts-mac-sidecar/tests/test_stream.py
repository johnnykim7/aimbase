"""CR-259 이어 보내기 시험. 끊김은 실제 소켓이 있어야 보이므로 uvicorn 을 띄워 본다."""

import socket
import threading
import time

import httpx
import numpy as np
import pytest
import uvicorn

import app as tts_app
from conftest import TEST_KEY

VOICE = "ko-female-01"
RATE = 24000
HEADERS = {"X-Api-Key": TEST_KEY}


class FakeStreamEngine:
    loaded = True
    sample_rate = RATE

    def __init__(self):
        self.pieces = 5
        self.step = 0.1
        self.made = 0
        self.fail_at: int | None = None

    def ensure_loaded(self):
        pass

    def generate_stream(self, text, voice):
        for i in range(self.pieces):
            time.sleep(self.step)
            if self.fail_at == i:
                raise RuntimeError("boom")
            self.made += 1
            yield np.full(RATE // 10, 0.5, dtype=np.float32)


@pytest.fixture
def engine(monkeypatch):
    e = FakeStreamEngine()
    monkeypatch.setattr(tts_app, "engine", e)
    monkeypatch.setattr(tts_app, "_generate_lock", threading.Lock())
    return e


@pytest.fixture
def url(engine):
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    server = uvicorn.Server(uvicorn.Config(tts_app.app, host="127.0.0.1", port=port, lifespan="off", log_level="error"))
    t = threading.Thread(target=server.run, daemon=True)
    t.start()
    while not server.started:
        time.sleep(0.01)
    yield f"http://127.0.0.1:{port}/synthesize/stream"
    server.should_exit = True
    t.join(5)


def body(**extra):
    return {"text": "안녕하세요.", "voice": VOICE, **extra}


def test_sends_first_sound_before_generation_ends(url, engine):
    started = time.monotonic()
    with httpx.stream("POST", url, json=body(), headers=HEADERS) as r:
        assert r.status_code == 200
        assert r.headers["content-type"] == "audio/pcm;rate=24000;channels=1"
        it = r.iter_raw()
        got = next(it)
        assert time.monotonic() - started < 0.35
        assert engine.made < engine.pieces
        got += b"".join(it)
    pcm = np.frombuffer(got, dtype="<i2")
    assert len(pcm) == RATE // 10 * engine.pieces
    assert set(pcm) == {16383}


@pytest.mark.parametrize("payload, key, status", [
    ({"text": " ", "voice": VOICE}, TEST_KEY, 400),
    ({"text": "안녕", "voice": "none"}, TEST_KEY, 404),
    ({"text": "안녕", "voice": VOICE, "speed": 3}, TEST_KEY, 400),
    ({"text": "안녕", "voice": VOICE}, "wrong", 401),
])
def test_rejects_like_synthesize(url, engine, payload, key, status):
    assert httpx.post(url, json=payload, headers={"X-Api-Key": key}).status_code == status
    assert engine.made == 0


def test_failure_before_first_sound_is_500(url, engine):
    engine.fail_at = 0
    assert httpx.post(url, json=body(), headers=HEADERS).status_code == 500


def test_failure_in_the_middle_breaks_the_connection(url, engine):
    engine.fail_at = 2
    with pytest.raises(httpx.RemoteProtocolError):
        httpx.post(url, json=body(), headers=HEADERS)
    engine.fail_at = None
    assert httpx.post(url, json=body(), headers=HEADERS).status_code == 200


def test_disconnect_stops_generation(url, engine):
    engine.pieces = 100
    with httpx.stream("POST", url, json=body(), headers=HEADERS) as r:
        next(r.iter_raw())
    time.sleep(0.5)
    made = engine.made
    time.sleep(0.4)
    assert engine.made == made < 15
    assert not tts_app._generate_lock.locked()


def test_disconnect_while_waiting_gives_up_the_turn(url, engine):
    tts_app._generate_lock.acquire()
    with pytest.raises(httpx.ReadTimeout):
        httpx.post(url, json=body(), headers=HEADERS, timeout=0.3)
    time.sleep(0.6)
    tts_app._generate_lock.release()
    time.sleep(0.4)
    assert engine.made == 0


def test_slow_reader_does_not_hold_the_turn(url, engine):
    with httpx.stream("POST", url, json=body(), headers=HEADERS) as r:
        it = r.iter_raw()
        next(it)
        time.sleep(0.8)
        assert engine.made == engine.pieces
        assert not tts_app._generate_lock.locked()


def test_speed_changes_length(url, engine):
    r = httpx.post(url, json=body(speed=2.0), headers=HEADERS)
    assert len(r.content) % 2 == 0
    assert len(r.content) / 2 / RATE == pytest.approx(0.25, abs=0.06)
