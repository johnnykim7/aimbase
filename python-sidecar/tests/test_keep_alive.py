"""TC-PY-RAG-023. 검색 서버는 api 가 쉬는 연결을 닫는 시간(30초)보다 먼저 연결을 닫지 않는다."""

import http.client
import socket
import threading
import time

from rag_pipeline import prompt_client, server

CLIENT_IDLE_SECONDS = 31


def _free_port() -> int:
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def _connect(port: int) -> http.client.HTTPConnection:
    deadline = time.monotonic() + 20
    while True:
        connection = http.client.HTTPConnection("127.0.0.1", port, timeout=10)
        try:
            connection.connect()
            return connection
        except ConnectionRefusedError:
            if time.monotonic() > deadline:
                raise
            time.sleep(0.2)


def _post(connection: http.client.HTTPConnection) -> int:
    connection.request("POST", f"/messages/?session_id={'0' * 32}", b"{}", {"Content-Type": "application/json"})
    response = connection.getresponse()
    response.read()
    return response.status


def test_idle_connection_outlives_the_client_limit(monkeypatch):
    port = _free_port()
    monkeypatch.setattr(prompt_client, "load_all", lambda: None)
    monkeypatch.setattr(server.settings, "MCP_HOST", "127.0.0.1")
    monkeypatch.setattr(server.settings, "MCP_PORT", port)
    threading.Thread(target=server.main, daemon=True).start()

    connection = _connect(port)
    assert _post(connection) == 404
    used = connection.sock
    time.sleep(CLIENT_IDLE_SECONDS)

    assert _post(connection) == 404
    assert connection.sock is used
