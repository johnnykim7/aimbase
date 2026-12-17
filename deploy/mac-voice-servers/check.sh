#!/bin/bash
# 맥을 다시 켠 뒤, 음성 서버 둘이 로그인 전에 켜졌는지 확인한다. 관리자 권한이 필요 없다.
# 맥을 다시 켜고 로그인 화면에서 3분쯤 둔 뒤 로그인해 실행한다.
# 사용: bash check.sh
export PATH=/usr/bin:/bin:/usr/sbin:/sbin LC_ALL=C
cd "$(dirname "$0")" || exit 1
. ./common.sh

at() { date -r "$1" '+%m/%d %H:%M:%S'; }
boot=$(sysctl -n kern.boottime | sed 's/^{ sec = \([0-9]*\).*/\1/')
echo "맥이 켜진 시각: $(at "$boot")"

# last 는 최근 것부터 분 단위로, 연도 없이 보여 준다. 마지막으로 켜진 줄까지만 읽어 이번에 켜진 뒤의 첫 로그인을 쓴다.
login=
while read -r stamp; do
  login=$(date -j -f '%Y %b %d %H:%M:%S' "$(date '+%Y') $stamp:00" '+%s')
done < <(last | awk '$1 == "reboot" {exit} $2 == "console" {print $4, $5, $6}')
if [ -n "$login" ]; then echo "첫 로그인 시각: $(at "$login")"; else echo "첫 로그인 시각: 아직 없음"; fi

fail=
for row in $SERVERS; do
  IFS=: read -r label dir port ready <<< "$row"
  pid=$(pid_of "$DOMAIN/$label")
  if [ -z "$pid" ]; then echo "$label: 시스템 서비스로 실행되고 있지 않습니다."; fail=1; continue; fi
  if ! health "$port" | grep -q "\"$ready\":true"; then echo "$label: $port 가 준비되지 않았습니다."; fail=1; continue; fi
  start=$(date -j -f '%a %b %d %T %Y' "$(ps -o lstart= -p "$pid" | xargs)" '+%s')
  # 모델을 그래픽 장치에 올린 시각이다. 로그인보다 앞서면 로그인 전에 그래픽 계산이 된 것이다.
  line=$(grep -aE '스트리밍 ASR 준비 완료|모델 올림' "$HOME/Server/$dir/logs/sidecar.log" | tail -1)
  model=$(date -j -f '%Y-%m-%d %H:%M:%S' "${line:0:19}" '+%s' 2>/dev/null || echo 0)
  if [ "$model" -lt "$start" ]; then echo "$label: 이번에 켜진 뒤 모델을 올린 기록이 없습니다."; fail=1; continue; fi
  if [ -z "$login" ] || [ "$model" -lt "$login" ]; then
    verdict="로그인 전에 준비됐습니다."
  else
    verdict="로그인한 뒤에 준비됐습니다. 로그인 전에 켜지는지는 확인되지 않았습니다."; fail=1
  fi
  echo "$label: 시작 $(at "$start"), 준비 $(at "$model"). $verdict"
done
[ -z "$fail" ]
