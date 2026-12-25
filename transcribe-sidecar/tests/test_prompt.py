"""CR-253 후속(BL-015). 앞글이 없을 때 받아쓰기 모델에 앞글을 전달하지 않는지 본다. 모델은 올리지 않는다."""

import numpy as np
import pytest

import streaming  # noqa: F401  vendor 폴더를 가져오기 경로에 넣는다
from whisper_online import MLXWhisper


@pytest.mark.parametrize("prompt, passed", [("", None), ("앞 사람의 말", "앞 사람의 말")])
def test_앞글이_없으면_빈_글을_전달하지_않는다(prompt, passed):
    calls = []
    asr = MLXWhisper.__new__(MLXWhisper)
    asr.original_language = "ko"
    asr.model_size_or_path = "model"
    asr.transcribe_kargs = {}
    asr.model = lambda audio, **options: calls.append(options) or {"segments": []}

    asr.transcribe(np.zeros(16000, dtype=np.float32), init_prompt=prompt)

    assert calls[0]["initial_prompt"] == passed
