#!/bin/bash
# 맥 음성 서버 둘을 로그인할 때 켜지는 등록으로 되돌린다. 시스템 서비스 등록 파일은 남지만 쓰이지 않는다.
# 사용: sudo bash uninstall.sh
export PATH=/usr/bin:/bin:/usr/sbin:/sbin
cd "$(dirname "$0")" || exit 1
. ./common.sh

[ "$(id -u)" = 0 ] || { echo "관리자 권한이 필요합니다. sudo 를 붙여 실행해 주세요."; exit 1; }
load_user || exit 1

fail=
for row in $SERVERS; do
  IFS=: read -r label dir port ready <<< "$row"
  remove_service "$DOMAIN/$label"
  launchctl disable "$DOMAIN/$label"
  launchctl enable "gui/$RUN_UID/$label"
  [ -f "$BACKUP/$label.plist" ] && mv "$BACKUP/$label.plist" "$AGENTS/$label.plist"
  if [ ! -f "$AGENTS/$label.plist" ]; then
    echo "$label: 되돌릴 로그인용 등록이 없습니다. 서버가 꺼진 상태입니다."; fail=1
  elif ! launchctl print "gui/$RUN_UID" >/dev/null 2>&1; then
    echo "$label: $RUN_USER 계정으로 로그인하면 켜집니다."
  else
    # 설치가 중간에 되돌려지면 아직 바꾸지 않은 서버는 로그인용 등록 그대로 실행되고 있다.
    launchctl print "gui/$RUN_UID/$label" >/dev/null 2>&1 || add_service "gui/$RUN_UID" "$AGENTS/$label.plist"
    if wait_ready "$port" "$ready"; then
      echo "$label: 로그인할 때 켜지는 등록으로 실행되고 있습니다."
    else
      echo "$label: 2분 안에 준비되지 않았습니다. $RUN_HOME/Server/$dir/logs/sidecar.log 를 확인해 주세요."; fail=1
    fi
  fi
done
[ -z "$fail" ]
