"""
CR-247: 목소리 특징값(말한 사람 나누기와 등록 목소리 대조).

모델은 SpeechBrain ECAPA-TDNN(speechbrain/spkrec-ecapa-voxceleb, Apache-2.0) 192차원이다.
CPU 에서 10초 소리 한 마디가 약 0.12초라 MLX 와 GPU 를 다투지 않는다(2026-12-15 실측).
특징값은 길이 1로 맞춰 내보내고 견줄 때는 코사인 가까움을 쓴다.

추론 함수(embed, speech_spans, enroll)는 lane.VOICE 안에서만 부른다.
"""

import base64
import copy
import logging
import os
import time
from collections import deque
from pathlib import Path

import numpy as np

log = logging.getLogger("transcribe.speaker")

METHOD = "ecapa-voxceleb-192-v1"
DIMENSIONS = 192
SAMPLE_RATE = 16000

MODEL_SOURCE = "speechbrain/spkrec-ecapa-voxceleb"
MODEL_DIR = os.getenv("SPEAKER_MODEL_DIR", "./sb_models/spkrec-ecapa-voxceleb")
SILERO_LOCAL = Path(os.getenv("SILERO_VAD_DIR", str(Path.home() / ".cache/torch/hub/snakers4_silero-vad_master")))

# 등록 녹음의 말소리 구간을 이만큼씩 잘라 각각 특징값을 만들고, 서로 다른 목소리가 섞였는지 본다.
# 구간을 넘어 이어 붙여 자르면 두 사람에 걸친 창이 생겨 두 무리를 하나로 이어 버린다(2026-12-15 실측).
ENROLL_WINDOW_SEC = 3.0
# 둘째로 큰 무리가 이 비율 이상이면 다른 사람 목소리가 섞인 것으로 본다. 기침 같은 창 하나로는 거절하지 않는다.
ENROLL_SECOND_SHARE = 0.25

_encoder = None
_vad = None
_speech_timestamps = None


class EnrollError(Exception):
    """특징값 만들기를 거절하는 이유. code 는 그대로 소비앱에 간다."""

    def __init__(self, code: str):
        super().__init__(code)
        self.code = code


def load():
    """ECAPA 와 소리 구간 검출 모델을 올린다. VOICE 안에서 부른다."""
    global _encoder, _vad, _speech_timestamps
    if _encoder is None:
        from speechbrain.inference.speaker import EncoderClassifier

        started = time.time()
        _encoder = EncoderClassifier.from_hparams(
            source=MODEL_SOURCE, savedir=MODEL_DIR, run_opts={"device": "cpu"}
        )
        log.info("[CR-247] 목소리 모델 준비 (%.1fs)", time.time() - started)
    if _vad is None:
        import torch

        # 기동 때마다 GitHub 에 묻지 않도록 받아 둔 사본이 있으면 그것을 쓴다.
        if (SILERO_LOCAL / "hubconf.py").exists():
            model, utils = torch.hub.load(repo_or_dir=str(SILERO_LOCAL), model="silero_vad", source="local")
        else:
            model, utils = torch.hub.load(repo_or_dir="snakers4/silero-vad", model="silero_vad", trust_repo=True)
        _vad, _speech_timestamps = model, utils[0]
    return _encoder


def ready() -> bool:
    return _encoder is not None and _vad is not None


def embed(pcm: np.ndarray) -> np.ndarray:
    """float32 16kHz 소리 하나의 특징값(길이 1)."""
    import torch

    with torch.no_grad():
        vec = _encoder.encode_batch(torch.from_numpy(np.ascontiguousarray(pcm, dtype=np.float32)).unsqueeze(0))
    return normalize(vec.squeeze().cpu().numpy().astype(np.float32))


def normalize(vec: np.ndarray) -> np.ndarray:
    norm = float(np.linalg.norm(vec))
    return vec / norm if norm > 0 else vec


def cosine(a: np.ndarray, b: np.ndarray) -> float:
    return float(np.dot(normalize(a), normalize(b)))


def encode(vec: np.ndarray) -> str:
    return base64.b64encode(np.asarray(vec, dtype="<f4").tobytes()).decode("ascii")


def decode(text: str) -> np.ndarray:
    """소비앱이 넘긴 등록 목소리. 모양이 틀리면 ValueError."""
    raw = base64.b64decode(text, validate=True)
    if len(raw) != DIMENSIONS * 4:
        raise ValueError("embedding size")
    vec = np.frombuffer(raw, dtype="<f4").astype(np.float32)
    if not np.all(np.isfinite(vec)) or float(np.linalg.norm(vec)) == 0:
        raise ValueError("embedding value")
    return normalize(vec)


def speech_spans(pcm: np.ndarray) -> list[tuple[int, int]]:
    """말소리 구간(표본 번호)."""
    import torch

    with torch.no_grad():
        spans = _speech_timestamps(
            torch.from_numpy(np.ascontiguousarray(pcm, dtype=np.float32)), _vad, sampling_rate=SAMPLE_RATE
        )
    return [(int(s["start"]), int(s["end"])) for s in spans]


class SpeechStream:
    """
    이어지는 소리의 말소리 구간. 앞 소리를 기억한 채 판정한다.
    1초씩 따로 판정하면 앞뒤를 몰라 작은 말소리를 절반 넘게 놓친다(2026-12-25 실측).
    연결마다 하나씩 만든다. VOICE 안에서 부른다.
    """

    FRAME = 512
    # silero 의 get_speech_timestamps 기본값과 같다.
    ON, OFF = 0.5, 0.35
    MIN_SPEECH = SAMPLE_RATE * 250 // 1000
    MIN_SILENCE = SAMPLE_RATE * 100 // 1000
    PAD = SAMPLE_RATE * 30 // 1000
    KEEP = SAMPLE_RATE * 120 // FRAME

    def __init__(self):
        load()
        self._model = copy.deepcopy(_vad)
        self._model.reset_states()
        self._rest = np.zeros(0, dtype=np.float32)
        self._at = 0
        self._start: int | None = None
        self._end = 0
        self._told = 0
        self._quiet = False
        self._scores: deque[tuple[int, float]] = deque(maxlen=self.KEEP)

    def feed(self, pcm: np.ndarray) -> list[tuple[int, int]]:
        """이 소리까지 듣고 더 알게 된 말소리 구간(표본 번호, 연결 시작부터)."""
        import torch

        spans = []
        self._rest = np.concatenate([self._rest, pcm])
        with torch.no_grad():
            while len(self._rest) >= self.FRAME:
                frame, self._rest = self._rest[: self.FRAME], self._rest[self.FRAME:]
                score = float(self._model(torch.from_numpy(frame.copy()), SAMPLE_RATE).item())
                self._scores.append((self._at, score))
                self._hear(score)
                self._at += self.FRAME
                if self._start is not None and self._end > self._told and self._end - self._start >= self.MIN_SPEECH:
                    start = max(0, max(self._start, self._told) - self.PAD)
                    if spans and start <= spans[-1][1]:
                        start = spans.pop()[0]
                    spans.append((start, self._end + self.PAD))
                    self._told = self._end
        return spans

    def _hear(self, score: float):
        after = self._at + self.FRAME
        if score >= self.ON:
            if self._start is None:
                self._start = self._at
            self._end, self._quiet = after, False
        elif self._start is not None:
            if score < self.OFF:
                self._quiet = True
            elif not self._quiet:
                self._end = after
            if self._quiet and after - self._end >= self.MIN_SILENCE:
                self._start, self._quiet = None, False

    def score(self, start: int, end: int) -> float:
        """이 구간에서 말소리로 본 때의 평균 점수. 사람 말은 높고 소음을 말로 잘못 본 구간은 낮다."""
        heard = [s for at, s in self._scores if start <= at < end and s >= self.ON]
        return sum(heard) / len(heard) if heard else 0.0


def group(vectors: list[np.ndarray], threshold: float) -> list[list[int]]:
    """가까움이 threshold 이상인 것끼리 차례로 묶는다. 무리마다 번호 목록, 큰 무리 먼저."""
    groups: list[list[int]] = []
    sums: list[np.ndarray] = []
    for i, vec in enumerate(vectors):
        best, best_sim = -1, -2.0
        for g, total in enumerate(sums):
            sim = cosine(vec, total)
            if sim > best_sim:
                best, best_sim = g, sim
        if best >= 0 and best_sim >= threshold:
            groups[best].append(i)
            sums[best] = sums[best] + vec
        else:
            groups.append([i])
            sums.append(vec.copy())
    return sorted(groups, key=len, reverse=True)


def enroll(pcm: np.ndarray, min_seconds: float, same_threshold: float) -> dict:
    """등록 녹음 하나에서 특징값을 만든다(BIZ-366). VOICE 안에서 부른다."""
    spans = speech_spans(pcm)
    speech = np.concatenate([pcm[s:e] for s, e in spans]) if spans else np.zeros(0, dtype=np.float32)
    speech_seconds = len(speech) / SAMPLE_RATE
    if speech_seconds < min_seconds:
        raise EnrollError(f"voice_too_short:min_seconds={_plain(min_seconds)}")

    window = int(ENROLL_WINDOW_SEC * SAMPLE_RATE)
    # 짧은 토막은 특징값이 흔들려 무리 나누기를 어지럽힌다.
    pieces = [pcm[i:min(e, i + window)] for s, e in spans for i in range(s, e, window) if min(e, i + window) - i >= window // 2]
    if not pieces:
        pieces = [speech]
    vectors = [embed(p) for p in pieces]
    groups = group(vectors, same_threshold)
    if len(groups) > 1 and len(groups[1]) >= 2 and len(groups[1]) / len(vectors) >= ENROLL_SECOND_SHARE:
        raise EnrollError("voice_multiple_speakers")

    mean = normalize(np.sum([vectors[i] for i in groups[0]], axis=0))
    return {
        "method": METHOD,
        "dimensions": DIMENSIONS,
        "embedding": encode(mean),
        "speech_seconds": round(speech_seconds, 1),
    }


def _plain(value: float) -> str:
    return str(int(value)) if float(value).is_integer() else str(value)
