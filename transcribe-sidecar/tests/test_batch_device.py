"""CR-251 읽지 못하는 녹음 하나가 그 뒤의 추론을 CPU 로 돌리지 않는지 본다."""

import pytest

mx = pytest.importorskip("mlx.core", reason="맥 전용 엔진")
pytest.importorskip("lightning_whisper_mlx", reason="맥 전용 엔진")


def test_읽지_못하는_파일_뒤에도_기본_장치가_그대로다(tmp_path):
    from vendor import lightning_transcribe

    broken = tmp_path / "broken.m4a"
    broken.write_bytes(b"not audio")
    before = mx.default_device()

    with pytest.raises(RuntimeError):
        lightning_transcribe.log_mel_spectrogram(str(broken))

    assert mx.default_device() == before
