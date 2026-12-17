#!/bin/bash
# 맥 음성 포트 제한을 해제하고 자동 실행을 중지한다. 설치한 파일은 남지만 쓰이지 않는다.
# 사용: sudo bash uninstall.sh
export PATH=/usr/bin:/bin:/usr/sbin:/sbin
LABEL=com.aimbase.voice-pf
TOKEN=/var/run/$LABEL.token

[ "$(id -u)" = 0 ] || { echo "관리자 권한이 필요합니다. sudo 를 붙여 실행해 주세요."; exit 1; }

launchctl bootout system/$LABEL 2>/dev/null
launchctl disable system/$LABEL
pfctl -a com.apple/aimbase.voice -F rules 2>/dev/null
[ -s "$TOKEN" ] && pfctl -X "$(cat "$TOKEN")" 2>/dev/null
: > "$TOKEN"
echo "해제했습니다. 8292, 8392 의 접속 제한이 없습니다."
