"""CR-251 실시간 받아쓰기의 키를 머리값으로도 받는지 본다. 모델은 올리지 않는다."""

import pytest
from fastapi.testclient import TestClient
from starlette.websockets import WebSocketDisconnect

import app as sidecar
import streaming
from conftest import TEST_KEY


@pytest.fixture
def client(monkeypatch):
    async def ready():
        return None

    async def echo(websocket, session_id):
        await websocket.send_text(session_id)

    monkeypatch.setattr(streaming, "get_asr", ready)
    monkeypatch.setattr(streaming, "handle_stream", echo)
    return TestClient(sidecar.app)


@pytest.mark.parametrize("path, headers", [
    ("/stream?session_id=s1", {"X-Api-Key": TEST_KEY}),
    (f"/stream?api_key={TEST_KEY}&session_id=s1", {}),
])
def test_머리값과_주소의_키를_받는다(client, path, headers):
    with client.websocket_connect(path, headers=headers) as ws:
        assert ws.receive_text() == "s1"


def test_키가_틀리면_받지_않는다(client):
    with pytest.raises(WebSocketDisconnect) as closed:
        with client.websocket_connect("/stream", headers={"X-Api-Key": "wrong"}):
            pass
    assert closed.value.code == 1008
