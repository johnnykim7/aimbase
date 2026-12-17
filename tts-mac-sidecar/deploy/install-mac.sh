#!/bin/bash
# 맥 음성 엔진을 맥에 상주시킨다(launchd).
#
# launchd 가 기동한 프로세스는 ~/Documents 를 읽지 못한다(macOS 개인정보 보호, CR-133 실측).
# 그래서 실행본은 저장소 밖 TTS_HOME 에 두고, 소스나 목소리를 고치면 이 스크립트를 다시 돌린다.
set -euo pipefail

SRC="$(cd "$(dirname "$0")/.." && pwd)"
TARGET="${TTS_HOME:-$HOME/Server/tts-mac-sidecar}"
PYTHON="${TTS_PYTHON:-/Library/Frameworks/Python.framework/Versions/3.10/bin/python3}"
LABEL=com.aimbase.tts

mkdir -p "$TARGET/logs"
rsync -a --delete --exclude __pycache__ "$SRC/src/" "$TARGET/src/"
rsync -a --delete "$SRC/voices/" "$TARGET/voices/"
cp "$SRC/run.sh" "$SRC/requirements.lock.txt" "$TARGET/"

# 비밀값은 처음 한 번만 옮긴다. 키는 TTS_API_KEY 한 줄이다
if [ ! -f "$TARGET/.env" ]; then
  [ -f "$SRC/.env" ] || { echo "$SRC/.env 에 TTS_API_KEY 를 먼저 둘 것" >&2; exit 1; }
  cp "$SRC/.env" "$TARGET/.env"; chmod 600 "$TARGET/.env"
fi

# 동작이 확인된 판 그대로 설치한다. requirements.txt 는 직접 쓰는 것만 적혀 있어 다시 받으면 판이 바뀐다
[ -x "$TARGET/.venv/bin/python" ] || "$PYTHON" -m venv "$TARGET/.venv"
if ! cmp -s "$TARGET/requirements.lock.txt" "$TARGET/.venv/installed.lock.txt"; then
  "$TARGET/.venv/bin/pip" install -q -r "$TARGET/requirements.lock.txt"
  cp "$TARGET/requirements.lock.txt" "$TARGET/.venv/installed.lock.txt"
fi

# TLS 인증서(CR-247). 자체 서명이고 Aimbase 연결에 지문을 두어 그 인증서만 믿는다(BIZ-368).
# 다시 만들면 지문이 바뀌어 Aimbase 연결의 tls_cert_sha256 도 바꿔야 하므로 없을 때만 만든다.
if [ ! -f "$TARGET/certs/cert.pem" ]; then
  mkdir -p "$TARGET/certs"
  openssl req -x509 -newkey rsa:2048 -nodes -days 3650 -subj "/CN=aimbase-tts" \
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
