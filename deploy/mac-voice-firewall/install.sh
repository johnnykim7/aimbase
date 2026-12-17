#!/bin/bash
# 맥 음성 포트 제한을 적용하고 부팅 때마다 적용되게 등록한다. 확인에 실패하면 스스로 되돌린다.
# 사용: sudo bash install.sh
export PATH=/usr/bin:/bin:/usr/sbin:/sbin
cd "$(dirname "$0")" || exit 1
LABEL=com.aimbase.voice-pf
ANCHOR=com.apple/aimbase.voice
PLIST=/Library/LaunchDaemons/$LABEL.plist

[ "$(id -u)" = 0 ] || { echo "관리자 권한이 필요합니다. sudo 를 붙여 실행해 주세요."; exit 1; }
pfctl -nf rules.pf >/dev/null 2>&1 || { echo "규칙 파일에 오류가 있어 적용하지 않았습니다."; exit 1; }
pfctl -sr 2>/dev/null | grep -q '^anchor "com.apple/\*"' || {
  echo "맥 기본 방화벽 규칙이 올라와 있지 않아 적용하지 않았습니다."; exit 1; }

install -d -o root -g wheel -m 755 /etc/pf.anchors /Library/PrivilegedHelperTools
install -o root -g wheel -m 644 rules.pf /etc/pf.anchors/com.aimbase.voice
install -o root -g wheel -m 755 apply.sh /Library/PrivilegedHelperTools/$LABEL.sh
install -o root -g wheel -m 644 $LABEL.plist "$PLIST"

# 해제가 끝나기 전에 다시 등록하면 실패하므로 몇 번 되풀이한다.
launchctl bootout system/$LABEL 2>/dev/null
launchctl enable system/$LABEL
for _ in 1 2 3 4 5; do
  launchctl bootstrap system "$PLIST" 2>/dev/null && break
  sleep 1
done

ok=
for _ in 1 2 3 4 5 6 7 8 9 10; do
  sleep 1
  pfctl -s info 2>/dev/null | grep -q '^Status: Enabled' || continue
  [ "$(pfctl -a $ANCHOR -sr 2>/dev/null | grep -c '^block drop in quick')" = 2 ] || continue
  ok=1
  break
done
[ -n "$ok" ] || echo "방화벽 규칙이 올라오지 않았습니다."
launchctl print system/$LABEL >/dev/null 2>&1 || { echo "자동 실행 등록에 실패했습니다."; ok=; }
for host in 127.0.0.1 192.168.0.7; do
  for port in 8292 8392; do
    nc -z -G 3 $host $port >/dev/null 2>&1 || { echo "이 맥에서 $host:$port 접속이 되지 않습니다."; ok=; }
  done
done

if [ -z "$ok" ]; then
  echo "확인에 실패해 되돌립니다."
  bash uninstall.sh
  exit 1
fi
echo "적용했습니다. 8292, 8392 는 개발기, 운영, 이 맥, 내부망에서만 접속됩니다."
