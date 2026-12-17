#!/bin/bash
# 전사 사이드카를 맥에 상주시킨다(launchd).
#
# launchd 가 띄운 프로세스는 ~/Documents 를 읽지 못한다(macOS 개인정보 보호,
# 2026-10-26 실측 "Operation not permitted", 종료코드 78). 그래서 실행본은 저장소 밖
# TRANSCRIBE_HOME 에 두고, 소스를 고치면 이 스크립트를 다시 돌린다.
set -euo pipefail

SRC="$(cd "$(dirname "$0")/.." && pwd)"
TARGET="${TRANSCRIBE_HOME:-$HOME/Server/transcribe-sidecar}"
PYTHON="${TRANSCRIBE_PYTHON:-/Library/Frameworks/Python.framework/Versions/3.10/bin/python3}"
LABEL=com.aimbase.transcribe

mkdir -p "$TARGET/logs"
rsync -a --delete --exclude __pycache__ "$SRC/src/" "$TARGET/src/"
cp "$SRC/run.sh" "$SRC/requirements.lock.txt" "$TARGET/"

# 비밀값과 모델(약 2.9G)은 처음 한 번만 옮긴다
[ -f "$TARGET/.env" ] || { cp "$SRC/.env" "$TARGET/.env"; chmod 600 "$TARGET/.env"; }
[ -d "$TARGET/mlx_models" ] || cp -R "$SRC/mlx_models" "$TARGET/mlx_models"

# 동작이 확인된 판 그대로 설치한다. requirements.txt 는 하한만 적혀 있어 새로 받으면 판이 바뀐다
[ -x "$TARGET/.venv/bin/python" ] || "$PYTHON" -m venv "$TARGET/.venv"
if ! cmp -s "$TARGET/requirements.lock.txt" "$TARGET/.venv/installed.lock.txt"; then
  "$TARGET/.venv/bin/pip" install -q -r "$TARGET/requirements.lock.txt"
  cp "$TARGET/requirements.lock.txt" "$TARGET/.venv/installed.lock.txt"
fi

# 목소리 모델(CR-247)은 설치 때 받아 둔다. 첫 회의 때 받으면 내려받는 동안 회의 연결 대기 시간을 넘겨 끊긴다.
# 이미 받았으면 내려받지 않고 실행본 sb_models 에 연결만 만든다(run.sh 의 SPEAKER_MODEL_DIR 와 같은 경로).
(cd "$TARGET" && .venv/bin/python -c "from speechbrain.inference.speaker import EncoderClassifier as E; E.from_hparams(source='speechbrain/spkrec-ecapa-voxceleb', savedir='./sb_models/spkrec-ecapa-voxceleb', run_opts={'device': 'cpu'})" >/dev/null)

# TLS 인증서(CR-247). 자체 서명이고 Aimbase 연결에 지문을 두어 그 인증서만 믿는다(BIZ-368).
# 다시 만들면 지문이 바뀌어 Aimbase 연결의 tls_cert_sha256 도 바꿔야 하므로 없을 때만 만든다.
if [ ! -f "$TARGET/certs/cert.pem" ]; then
  mkdir -p "$TARGET/certs"
  openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=aimbase-transcribe" \
    -keyout "$TARGET/certs/key.pem" -out "$TARGET/certs/cert.pem" 2>/dev/null
  chmod 600 "$TARGET/certs/key.pem"
fi
echo "tls_cert_sha256: $(openssl x509 -in "$TARGET/certs/cert.pem" -noout -fingerprint -sha256 | cut -d= -f2 | tr -d : | tr A-F a-f)"

# 등록은 deploy/mac-voice-servers/install.sh 가 관리자 권한으로 한 번 한다(CR-254). 여기서는 새 파일로 다시 켜기만 한다.
# 서버가 이 사용자 계정으로 실행되므로 종료할 수 있고, 종료하면 launchd 가 다시 켠다.
for domain in system "gui/$(id -u)"; do
  pid=$(launchctl print "$domain/$LABEL" 2>/dev/null | awk '$1 == "pid" {print $3; exit}') || true
  [ -z "$pid" ] || break
done
if [ -z "$pid" ]; then
  echo "설치했지만 실행되고 있지 않다: $TARGET"
  echo "자동 시작 등록: sudo bash deploy/mac-voice-servers/install.sh"
  exit 0
fi
kill "$pid"
# 열린 연결이 있으면 스스로 끝나지 않을 수 있어 launchd 가 종료할 때처럼 잠시 뒤 강제로 끝낸다.
for _ in $(seq 1 20); do
  kill -0 "$pid" 2>/dev/null || break
  sleep 0.5
done
kill -9 "$pid" 2>/dev/null || true
echo "installed: $TARGET (log: $TARGET/logs/sidecar.log)"
