# install.sh, uninstall.sh, check.sh 가 같이 쓰는 값과 함수.
DAEMONS=/Library/LaunchDaemons
DOMAIN=system
# 이름, ~/Server 아래 폴더, 암호화 포트, 준비가 끝나면 /health 에서 true 가 되는 칸
SERVERS="com.aimbase.transcribe:transcribe-sidecar:8292:stream_loaded
com.aimbase.tts:tts-mac-sidecar:8392:loaded"

# 서버를 실행할 사용자. sudo 를 실행한 사람이다.
load_user() {
  RUN_USER=$SUDO_USER
  [ -n "$RUN_USER" ] && [ "$RUN_USER" != root ] || {
    echo "서버를 실행할 사용자 계정의 터미널에서 sudo 로 실행해 주세요."; return 1; }
  RUN_UID=$(id -u "$RUN_USER") || return 1
  RUN_HOME=$(dscl . -read "/Users/$RUN_USER" NFSHomeDirectory | awk '{print $2}')
  AGENTS=$RUN_HOME/Library/LaunchAgents
  BACKUP=$RUN_HOME/Server/launchagents-backup
}

pid_of() {  # 영역/이름
  launchctl print "$1" 2>/dev/null | awk '$1 == "pid" {print $3; exit}'
}

# 앞 프로세스가 끝나기 전에 다시 등록하면 실패하므로 등록이 사라질 때까지 기다린다.
remove_service() {  # 영역/이름
  launchctl bootout "$1" 2>/dev/null
  for _ in $(seq 1 60); do
    launchctl print "$1" >/dev/null 2>&1 || return 0
    sleep 0.5
  done
  return 1
}

add_service() {  # 영역, 등록 파일
  for _ in 1 2 3 4 5; do
    launchctl bootstrap "$1" "$2" 2>/dev/null && return 0
    sleep 1
  done
  return 1
}

health() {  # 포트
  curl -sk -m 3 "https://127.0.0.1:$1/health"
}

# 모델까지 올라와 요청을 받을 수 있을 때까지 최대 2분 기다린다.
wait_ready() {  # 포트, 준비 칸
  local until=$((SECONDS + 120))
  while [ $SECONDS -lt $until ]; do
    health "$1" | grep -q "\"$2\":true" && return 0
    sleep 0.5
  done
  return 1
}
