"""
CR-259: 소리를 만드는 대로 내보내는 작업. 생성은 작업 스레드가, 전송은 이벤트 루프가 맡는다.

둘을 나눈 까닭은 받는 쪽이 느려도 생성 차례(GPU 한 자리)를 붙잡지 않게 하기 위해서다.
형식은 PCM 16비트 모노 리틀 엔디언이다(BIZ-385).
"""

import asyncio
import logging
import subprocess
import threading
import time
from collections.abc import AsyncIterator, Callable, Iterator

import numpy as np
from fastapi.responses import StreamingResponse

log = logging.getLogger("tts")

# 앞 생성을 기다리는 동안 상대가 끊었는지 보는 간격(초)
_LOCK_POLL_SECONDS = 0.1
_READ_BYTES = 9600


def to_pcm16(audio: np.ndarray) -> bytes:
    return (np.clip(audio, -1.0, 1.0) * 32767.0).astype("<i2").tobytes()


def build_tempo_command(speed: float, sample_rate: int) -> list[str]:
    fmt = ["-f", "s16le", "-ar", str(sample_rate), "-ac", "1"]
    # 입력을 살펴보느라 첫 소리가 늦어지지 않게 분석 크기를 줄이고 나오는 대로 내보낸다.
    return ["ffmpeg", "-hide_banner", "-loglevel", "error", "-probesize", "32", "-analyzeduration", "0",
            *fmt, "-i", "pipe:0", "-filter:a", f"atempo={speed:g}", "-flush_packets", "1", *fmt, "pipe:1"]


class StreamJob:
    """한 요청의 소리 만들기. cancel 하면 다음 조각에서 생성을 멈추고 차례를 넘긴다."""

    def __init__(self, lock: threading.Lock, make: Callable[[], Iterator[np.ndarray]],
                 sample_rate: Callable[[], int], speed: float, label: str):
        self._lock = lock
        self._make = make
        self._sample_rate = sample_rate
        self._speed = speed
        self._label = label
        self._cancelled = threading.Event()
        self._loop = asyncio.get_running_loop()
        self._queue: asyncio.Queue[bytes | BaseException | None] = asyncio.Queue()

    def start(self) -> None:
        threading.Thread(target=self._run, name="tts-stream", daemon=True).start()

    def cancel(self) -> None:
        self._cancelled.set()

    async def next(self) -> bytes | None:
        """다음 소리. 끝이면 None, 생성이 실패했으면 그 예외를 던진다."""
        item = await self._queue.get()
        if isinstance(item, BaseException):
            raise item
        return item

    def _emit(self, item: bytes | BaseException | None) -> None:
        if self._cancelled.is_set():
            return
        try:
            self._loop.call_soon_threadsafe(self._queue.put_nowait, item)
        except RuntimeError:
            # 서버가 내려가 루프가 닫혔다. 받을 곳이 없다.
            self._cancelled.set()

    def _acquire(self) -> bool:
        while not self._cancelled.is_set():
            if self._lock.acquire(timeout=_LOCK_POLL_SECONDS):
                return True
        return False

    def _run(self) -> None:
        if not self._acquire():
            log.info("생성 전에 끊김: %s", self._label)
            return
        started = time.time()
        first = None
        samples = 0
        tempo = None
        try:
            for audio in self._make():
                if self._cancelled.is_set():
                    break
                if not len(audio):
                    continue
                if first is None:
                    first = time.time() - started
                    if self._speed != 1.0:
                        tempo = _Tempo(self._speed, self._sample_rate(), self._emit)
                samples += len(audio)
                pcm = to_pcm16(audio)
                tempo.write(pcm) if tempo else self._emit(pcm)
            if first is None and not self._cancelled.is_set():
                raise RuntimeError("엔진이 소리를 만들지 않았다")
        except Exception as e:
            log.exception("이어 보내기 생성 실패: %s", self._label)
            self._emit(e)
            self._cancelled.set()
        finally:
            self._lock.release()

        cancelled = self._cancelled.is_set()
        if tempo:
            try:
                tempo.abort() if cancelled else tempo.finish()
            except Exception as e:
                log.exception("빠르기 바꾸기 실패: %s", self._label)
                self._emit(e)
                return
        self._emit(None)
        log.info("이어 보내기 %s: %s, 첫 소리 %.2fs, 소리 %.1fs, %.1fs 걸림", "끊김" if cancelled else "끝",
                 self._label, first or 0.0, samples / self._sample_rate() if samples else 0.0, time.time() - started)


class _Tempo:
    """ffmpeg 에 이어 넣고 이어 받아 빠르기를 바꾼다."""

    def __init__(self, speed: float, sample_rate: int, emit: Callable[[bytes], None]):
        self._proc = subprocess.Popen(build_tempo_command(speed, sample_rate),
                                      stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self._reader = threading.Thread(target=self._read, args=(emit,), name="tts-tempo", daemon=True)
        self._reader.start()

    def _read(self, emit: Callable[[bytes], None]) -> None:
        while data := self._proc.stdout.read1(_READ_BYTES):
            emit(data)

    def write(self, pcm: bytes) -> None:
        self._proc.stdin.write(pcm)
        self._proc.stdin.flush()

    def finish(self) -> None:
        self._proc.stdin.close()
        self._reader.join()
        if self._proc.wait() != 0:
            raise RuntimeError(f"ffmpeg 실패: {self._proc.returncode}")

    def abort(self) -> None:
        self._proc.kill()
        self._reader.join()
        self._proc.wait()


class JobResponse(StreamingResponse):
    """전송이 어떻게 끝나든(끝, 상대가 끊음, 실패) 생성을 멈춘다."""

    def __init__(self, job: StreamJob, first: bytes, media_type: str):
        super().__init__(self._body(job, first), media_type=media_type, headers={"Cache-Control": "no-store"})
        self._job = job

    @staticmethod
    async def _body(job: StreamJob, first: bytes) -> AsyncIterator[bytes]:
        yield first
        while (data := await job.next()) is not None:
            yield data

    async def __call__(self, scope, receive, send) -> None:
        try:
            await super().__call__(scope, receive, send)
        finally:
            self._job.cancel()
