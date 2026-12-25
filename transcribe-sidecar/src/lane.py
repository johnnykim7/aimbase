"""
모델 추론을 줄로 세운다(BIZ-367).

실시간 받아쓰기(/stream)와 회의 듣기(/meeting)의 받아쓰기 추론은 LANE 에서 하나씩 돈다. 단어 시각을 내는 mlx_whisper 의 dtw_cpu 는 numba parallel 이라
여러 스레드에서 동시에 부르면 numba workqueue 가 프로세스를 끝낸다(2026-12-15 동시 3연결 실측).

긴 녹음 받아쓰기(/transcribe)는 한 번에 몇 분을 잡아 이 줄에 세우면 그동안 회의가 멈춘다.
단어 시각을 쓰지 않아 numba 병렬 함수를 부르지 않으므로 따로 BATCH 줄에서 돈다.

목소리 모델(소리 구간 검출, 특징값)은 VOICE 줄에서 하나씩 돈다. numba 를 부르지 않아 받아쓰기와 함께 돌아도 된다.
받아쓰기 하나가 길게는 십여 초 걸려, 같은 줄에 세우면 말하는 중인 사람 판정도 그만큼 멈춘다(CR-253).
"""

import asyncio
import time
from concurrent.futures import ThreadPoolExecutor

LANE = ThreadPoolExecutor(max_workers=1, thread_name_prefix="infer")
BATCH = ThreadPoolExecutor(max_workers=1, thread_name_prefix="batch")
VOICE = ThreadPoolExecutor(max_workers=1, thread_name_prefix="voice")

_last_used = float("-inf")


async def run(fn, *args):
    global _last_used
    try:
        return await asyncio.get_running_loop().run_in_executor(LANE, fn, *args)
    finally:
        _last_used = time.monotonic()


async def run_batch(fn, *args):
    return await asyncio.get_running_loop().run_in_executor(BATCH, fn, *args)


async def run_voice(fn, *args):
    return await asyncio.get_running_loop().run_in_executor(VOICE, fn, *args)


def waiting() -> int:
    """받아쓰기 추론 줄에서 차례를 기다리는 일 수."""
    return LANE._work_queue.qsize()


def idle_seconds() -> float:
    """받아쓰기 추론 줄을 마지막으로 쓴 뒤 지난 시간."""
    return time.monotonic() - _last_used
