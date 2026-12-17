#!/bin/sh
# 맥 음성 포트 제한 규칙을 적용한다. launchd 가 부팅할 때와 1분마다 관리자 권한으로 부른다.
# 다른 프로그램(VPN 등)이나 macOS 가 방화벽을 끄거나 규칙을 비워도 1분 안에 다시 적용된다.
PATH=/usr/bin:/bin:/usr/sbin:/sbin
ANCHOR=com.apple/aimbase.voice
RULES=/etc/pf.anchors/com.aimbase.voice
TOKEN=/var/run/com.aimbase.voice-pf.token

# /etc/pf.conf 가 이미 부르는 com.apple/* 아래에 넣어 시스템 파일을 고치지 않는다.
if ! out=$(pfctl -a "$ANCHOR" -f "$RULES" 2>&1); then
  echo "$(date '+%Y-%m-%d %H:%M:%S') 규칙 적용 실패: $out"
  exit 1
fi

# pfctl -E 는 사용하는 곳의 수를 센다. 받은 번호로만 해제해야 다른 프로그램이 켠 방화벽이 꺼지지 않는다.
if [ ! -s "$TOKEN" ] || ! pfctl -s info 2>/dev/null | grep -q '^Status: Enabled'; then
  umask 077
  pfctl -E 2>&1 | sed -n 's/^Token : *//p' > "$TOKEN"
  echo "$(date '+%Y-%m-%d %H:%M:%S') 방화벽을 켰습니다"
fi
