#!/bin/bash
# 맥 음성 서버 둘(받아쓰기, 음성 합성)을 로그인과 상관없이 맥이 켜지면 켜지게 등록한다.
# 확인에 실패하면 스스로 되돌린다. 바꾸는 동안 서버마다 잠깐 멈추므로 회의가 없는 때에 실행한다.
# 사용: sudo bash install.sh [--force]   --force 는 열린 연결이 있어도 진행한다
export PATH=/usr/bin:/bin:/usr/sbin:/sbin
cd "$(dirname "$0")" || exit 1
. ./common.sh
CHECK_LABEL=com.aimbase.voice-gpu-check
CHECK_DIR=/private/var/tmp/$CHECK_LABEL

[ "$(id -u)" = 0 ] || { echo "관리자 권한이 필요합니다. sudo 를 붙여 실행해 주세요."; exit 1; }
load_user || exit 1

# 서버를 멈추기 전에, 바꾼 뒤와 같은 조건(시스템 영역, 사용자 계정)에서 그래픽 계산이 되는지 본다.
gpu_works() {  # 서버 폴더
  local rc=1
  install -d -o "$RUN_USER" -m 755 "$CHECK_DIR"
  : > "$CHECK_DIR/result"
  chown "$RUN_USER" "$CHECK_DIR/result"
  cat > "$CHECK_DIR/check.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>Label</key><string>$CHECK_LABEL</string>
<key>UserName</key><string>$RUN_USER</string>
<key>EnvironmentVariables</key><dict><key>HOME</key><string>$RUN_HOME</string></dict>
<key>ProgramArguments</key><array>
<string>$RUN_HOME/Server/$1/.venv/bin/python</string><string>-c</string>
<string>import mlx.core as mx
a = mx.random.normal((1024, 1024))
mx.eval((a @ a).sum())
print("gpu ok" if mx.default_device() == mx.Device(mx.gpu) else "gpu not used")</string></array>
<key>RunAtLoad</key><true/>
<key>StandardOutPath</key><string>$CHECK_DIR/result</string>
<key>StandardErrorPath</key><string>$CHECK_DIR/result</string>
</dict></plist>
PLIST
  chmod 644 "$CHECK_DIR/check.plist"
  remove_service "$DOMAIN/$CHECK_LABEL"
  if add_service "$DOMAIN" "$CHECK_DIR/check.plist"; then
    for _ in $(seq 1 60); do
      grep -q '^gpu ok$' "$CHECK_DIR/result" && { rc=0; break; }
      sleep 1
    done
  fi
  remove_service "$DOMAIN/$CHECK_LABEL"
  [ $rc = 0 ] || tail -5 "$CHECK_DIR/result"
  return $rc
}

# 짧은 글을 소리로 만들어 본다. 키는 명령 인자에 싣지 않고 화면에도 내지 않는다.
synthesize_works() {
  local key
  key=$(sed -n 's/^TTS_API_KEY=//p' "$RUN_HOME/Server/tts-mac-sidecar/.env" | tr -d "\"'")
  printf 'header = "X-Api-Key: %s"\n' "$key" | curl -sk -m 120 -K - -o /dev/null -w '%{http_code}' \
    -H 'Content-Type: application/json' -d '{"text":"확인합니다.","voice":"ko-female-01"}' \
    https://127.0.0.1:8392/synthesize | grep -q '^200$'
}

for row in $SERVERS; do
  IFS=: read -r label dir port ready <<< "$row"
  [ -x "$RUN_HOME/Server/$dir/run.sh" ] || {
    echo "$RUN_HOME/Server/$dir 에 실행 파일이 없습니다. 그 서버의 install-mac.sh 를 먼저 실행해 주세요."; exit 1; }
  echo "그래픽 계산 확인: $dir"
  gpu_works "$dir" || {
    echo "로그인과 무관한 영역에서 그래픽 계산이 되지 않아 바꾸지 않았습니다. 서버는 멈추지 않았습니다."; exit 1; }
done
if [ "$1" != --force ]; then
  for row in $SERVERS; do
    IFS=: read -r label dir port ready <<< "$row"
    if lsof -nP -iTCP:"$port" -sTCP:ESTABLISHED >/dev/null 2>&1; then
      echo "$port 에 열린 연결이 있어 바꾸지 않았습니다. 회의가 끝난 뒤 다시 실행해 주세요."
      echo "회의가 없는 것을 확인했다면 sudo bash install.sh --force 로 진행할 수 있습니다."
      exit 1
    fi
  done
fi

ok=1
report=
for row in $SERVERS; do
  IFS=: read -r label dir port ready <<< "$row"
  sed -e "s|__USER__|$RUN_USER|g" -e "s|__HOME__|$RUN_HOME|g" "$label.plist" > "$DAEMONS/$label.plist"
  chown root:wheel "$DAEMONS/$label.plist"
  chmod 644 "$DAEMONS/$label.plist"

  SECONDS=0
  remove_service "gui/$RUN_UID/$label"
  remove_service "$DOMAIN/$label"
  # 로그인용 등록이 남아 있으면 로그인할 때 같은 서버가 또 켜진다.
  launchctl disable "gui/$RUN_UID/$label"
  if [ -f "$AGENTS/$label.plist" ]; then
    install -d -o "$RUN_USER" "$BACKUP"
    mv "$AGENTS/$label.plist" "$BACKUP/$label.plist"
  fi
  launchctl enable "$DOMAIN/$label"
  if ! add_service "$DOMAIN" "$DAEMONS/$label.plist"; then
    echo "$label 등록에 실패했습니다."; ok=; break
  fi
  if ! wait_ready "$port" "$ready"; then
    echo "$label 이 2분 안에 준비되지 않았습니다. $RUN_HOME/Server/$dir/logs/sidecar.log 를 확인해 주세요."; ok=; break
  fi
  report="$report$label: 멈춘 시간 ${SECONDS}초"$'\n'
  pid=$(pid_of "$DOMAIN/$label")
  [ "$(ps -o user= -p "${pid:-0}" | tr -d ' ')" = "$RUN_USER" ] || {
    echo "$label 이 $RUN_USER 계정으로 실행되고 있지 않습니다."; ok=; break; }
done
if [ -n "$ok" ] && ! synthesize_works; then
  echo "음성 합성이 소리를 만들지 못했습니다."; ok=
fi

if [ -z "$ok" ]; then
  echo "확인에 실패해 되돌립니다."
  bash uninstall.sh
  exit 1
fi
printf '%s' "$report"
echo "등록했습니다. 맥이 켜지면 로그인하지 않아도 8292, 8392 가 응답합니다."

if pmset -g custom | grep -q '^ *autorestart  *0'; then
  echo
  echo "정전 뒤 전기가 들어와도 지금은 맥이 스스로 켜지지 않습니다."
  read -r -p "스스로 켜지게 할까요? [y/N] " answer
  case $answer in
    [yY]*) pmset -a autorestart 1 && echo "설정했습니다. 되돌리려면 sudo pmset -a autorestart 0 을 실행합니다." ;;
    *) echo "그대로 두었습니다. 나중에 켜려면 sudo pmset -a autorestart 1 을 실행합니다." ;;
  esac
fi
