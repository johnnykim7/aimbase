"""Local models are loaded once and shared (CR-248)."""

import threading
import time

import numpy as np

from rag_pipeline.tools import chunker, embedder


class _FakeModel:
    loaded = 0

    def __init__(self, name):
        type(self).loaded += 1
        time.sleep(0.1)

    def encode(self, texts, **kwargs):
        return np.array([[float(len(t)), 1.0] for t in texts])


def test_concurrent_first_calls_load_one_model(monkeypatch):
    """TC-PY-RAG-020"""
    _FakeModel.loaded = 0
    monkeypatch.setattr(embedder, "SentenceTransformer", _FakeModel)
    monkeypatch.setattr(embedder, "_models", {})

    threads = [threading.Thread(target=embedder.embed_texts, args=(["글"],)) for _ in range(8)]
    threads += [
        threading.Thread(target=chunker.chunk_document, args=("첫 문장입니다. 다음 문장입니다. 끝 문장입니다.",))
        for _ in range(2)
    ]
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()

    assert _FakeModel.loaded == 1
