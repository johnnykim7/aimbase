#!/bin/bash
# 전사 사이드카 기동 스크립트.
#
# 기동 로직은 이 파일에만 둔다. launchd(plist) / systemd(unit) / Docker 는
# 이 스크립트를 호출만 하므로, 유지보수 대상은 여기 하나다.
#
# 주의: lightning-whisper-mlx 는 모델을 CWD 기준 ./mlx_models 에 받는다.
#       따라서 반드시 스크립트 디렉터리에서 실행해야 재다운로드(2.9G)를 피한다.
set -e

cd "$(dirname "$0")"

# 인증 키 등 비밀값은 .env 에서 읽는다 (git 미추적).
if [ -f .env ]; then
  set -a; . ./.env; set +a
fi

# 포트는 src/serve.py 가 연다. 평문 TRANSCRIBE_PORT(8291), TLS TRANSCRIBE_TLS_PORT(8292, CR-247).
# 공유기 포트 전달로 서버가 직접 부르므로 전체 인터페이스에 묶는다(TRANSCRIBE_HOST 기본 0.0.0.0).

# launchd 로 뜨면 PATH 가 /usr/bin:/bin 뿐이라 음성 디코딩에 쓰는 ffmpeg(homebrew)를 못 찾는다.
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"

export WHISPER_BACKEND="${WHISPER_BACKEND:-auto}"
export WHISPER_MODEL="${WHISPER_MODEL:-large-v3}"
export WHISPER_BATCH_SIZE="${WHISPER_BATCH_SIZE:-12}"

# 목소리 모델(CR-247)은 실행본 폴더의 sb_models 에 받는다.
export SPEAKER_MODEL_DIR="${SPEAKER_MODEL_DIR:-./sb_models/spkrec-ecapa-voxceleb}"

exec .venv/bin/python src/serve.py
