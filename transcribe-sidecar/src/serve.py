"""
평문 포트와 TLS 포트를 한 프로세스에서 함께 연다(CR-247, BIZ-368).

uvicorn 명령은 포트를 하나만 열어, 둘을 따로 띄우면 모델을 두 번 올린다. 같은 앱을 두 서버로 묶는다.

  TRANSCRIBE_PORT       평문 포트(기본 8291). off 면 열지 않는다. 쓰는 연결을 TLS 로 다 옮긴 뒤 닫는다
  TRANSCRIBE_TLS_PORT   TLS 포트(기본 8292). 인증서가 없으면 열지 않는다
  TRANSCRIBE_TLS_CERT   인증서(기본 certs/cert.pem), TRANSCRIBE_TLS_KEY 개인 키(기본 certs/key.pem)
"""

import asyncio
import contextlib
import logging
import os
import signal
from pathlib import Path

import uvicorn

from app import app

log = logging.getLogger("serve")

HOST = os.getenv("TRANSCRIBE_HOST", "0.0.0.0")
PLAIN_PORT = os.getenv("TRANSCRIBE_PORT", "8291")
TLS_PORT = os.getenv("TRANSCRIBE_TLS_PORT", "8292")
TLS_CERT = Path(os.getenv("TRANSCRIBE_TLS_CERT", "certs/cert.pem"))
TLS_KEY = Path(os.getenv("TRANSCRIBE_TLS_KEY", "certs/key.pem"))


class _Server(uvicorn.Server):
    # 서버마다 종료 신호를 잡으면 마지막 서버만 받는다. 신호는 main 이 모두에게 알린다.
    @contextlib.contextmanager
    def capture_signals(self):
        yield


def _configs() -> list[uvicorn.Config]:
    configs = []
    common = {"host": HOST, "timeout_keep_alive": 600}
    if PLAIN_PORT and PLAIN_PORT != "off":
        configs.append(uvicorn.Config(app, port=int(PLAIN_PORT), **common))
    if TLS_PORT and TLS_PORT != "off":
        if TLS_CERT.exists() and TLS_KEY.exists():
            configs.append(uvicorn.Config(app, port=int(TLS_PORT), ssl_certfile=str(TLS_CERT),
                                          ssl_keyfile=str(TLS_KEY), **common))
        else:
            log.warning("TLS 인증서가 없어 TLS 포트를 열지 않음: %s", TLS_CERT)
    if not configs:
        raise SystemExit("열 포트가 없다")
    # 앱 기동 정리(모델 미리 올리기)는 한 번만 돌린다.
    for config in configs[1:]:
        config.lifespan = "off"
    return configs


async def main():
    servers = [_Server(config) for config in _configs()]
    loop = asyncio.get_running_loop()
    for sig in (signal.SIGTERM, signal.SIGINT):
        loop.add_signal_handler(sig, lambda: [setattr(s, "should_exit", True) for s in servers])
    await asyncio.gather(*(s.serve() for s in servers))


if __name__ == "__main__":
    asyncio.run(main())
