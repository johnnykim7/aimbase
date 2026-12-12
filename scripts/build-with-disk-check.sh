#!/bin/bash
# 운영 배포가 서버에서 서비스 이미지를 만들 때 bash -s 로 돈다(CR-242). 이 서버 도커 디스크에는 운영 DB 와 Kafka 도 있어,
# 이미지를 만들다 디스크가 차면 운영 DB 가 멈춘다(2026-12-13 chaws: 문서 검색 서버 이미지 12GB 를 만들다 가득 참).
#   ssh <서버> 'bash -s -- <compose 폴더> <서비스> <compose 의 image> <상한 %> <멈춤 %> <이미지 배수> <시각>' < scripts/build-with-disk-check.sh
#
# 1. 만들기 전에 빌드 뒤 예상 사용률이 상한(운영 서버 디스크 경보와 같은 85%)을 넘는지 본다.
#    예상으로 더 쓰는 양은 지금 이미지 크기의 <이미지 배수> 배다. 12-13 맥에서 containerd 저장소 도커 29 로 검색 서버 이미지를
#    캐시 없이 만들었더니 빌드 중 가장 많이 11.4GB, 빌드 뒤 11.5GB(그중 빌드 캐시 7.9GB)를 더 썼다. chaws 에서 같은 이미지의
#    크기가 12.2GB 라 배수 1 이면 맞는다. 넘으면 빌드 캐시를 지우고 다시 보고, 그래도 넘으면 만들지 않고 멈춘다.
#    컨테이너는 건드리지 않았으므로 지금 도는 서비스는 그대로다.
# 2. 만드는 동안 5초마다 여유를 재서 사용률이 멈춤 선을 넘으면 빌드를 끊고 빌드 캐시를 지운다. 예상이 빗나가도 디스크가 차지 않게 하는 마지막 선이다.
# 3. 빌드 전, 빌드 중 가장 적었던, 빌드 뒤 여유를 deploy-backup/build-disk.log 에 남긴다. 배수를 고칠 근거다.
#
# 크기는 docker image ls 의 SIZE(압축본과 풀린 층을 합친 디스크 크기)를 쓴다. containerd 이미지 저장소에서는 docker image inspect 의
# Size 가 압축본 크기라 실제보다 작다(chaws 검색 서버 3.9GB 대 12.2GB).
set -u

if [ $# -ne 7 ]; then
  echo "[디스크] 인자: <compose 폴더> <서비스> <compose 의 image> <상한 %> <멈춤 %> <이미지 배수> <시각>"
  exit 2
fi
dir=$1 svc=$2 ref=$3 max_pct=$4 stop_pct=$5 times=$6 stamp=$7
for v in "$max_pct" "$stop_pct" "$times"; do
  case "$v" in
    ''|*[!0-9]*) echo "[디스크] 상한, 멈춤, 배수는 숫자여야 합니다: '$v'"; exit 2 ;;
  esac
done
if [ "$max_pct" -ge "$stop_pct" ] || [ "$stop_pct" -ge 100 ]; then
  echo "[디스크] 상한($max_pct%) < 멈춤($stop_pct%) < 100 이어야 합니다"
  exit 2
fi

root=$(docker info --format '{{.DockerRootDir}}')
gb() { awk -v m="$1" 'BEGIN { printf "%.1fGB", m / 1024 }'; }
read_disk() { df -P -B1M "$root" | awk 'NR == 2 { print $2, $4 }'; }

# docker image ls 의 크기 글자(12.2GB, 830MB)를 MB 로 바꾼다. docker 는 1000 단위로 적는다.
image_mb() {
  docker image ls --format '{{.Size}}' "$ref" 2>/dev/null | head -1 | awk '
    match($0, /^[0-9.]+/) {
      n = substr($0, 1, RLENGTH); u = substr($0, RLENGTH + 1)
      f = (u == "TB") ? 1e12 : (u == "GB") ? 1e9 : (u == "MB") ? 1e6 : (u == "kB") ? 1e3 : 1
      printf "%d", n * f / 1048576
    }'
}

size_mb=$(image_mb)
size_mb=${size_mb:-0}
est_mb=$((size_mb * times))

read -r total avail <<< "$(read_disk)"
reserve_mb=$((total * (100 - max_pct) / 100))
floor_mb=$((total * (100 - stop_pct) / 100))

fits() { [ "$avail" -ge $((est_mb + reserve_mb)) ]; }

echo "[디스크] 여유 $(gb "$avail"), 지금 이미지 $(gb "$size_mb"), 빌드 예상 $(gb "$est_mb"), 빌드 뒤 남길 여유 $(gb "$reserve_mb")(사용률 $max_pct%)"
if ! fits; then
  echo "[디스크] 여유가 모자라 빌드 캐시를 지웁니다"
  docker builder prune -af >/dev/null
  read -r total avail <<< "$(read_disk)"
  echo "[디스크] 빌드 캐시를 지운 뒤 여유 $(gb "$avail")"
  if ! fits; then
    echo "[디스크] 여유 $(gb "$avail") 가 빌드 예상 $(gb "$est_mb") 와 남길 여유 $(gb "$reserve_mb") 의 합보다 적어 $svc 이미지를 만들지 않았습니다."
    echo "[디스크] 안 쓰는 이미지를 지우거나 도커 디스크를 늘린 뒤 다시 배포하세요. 지금 도는 $svc 는 그대로입니다."
    echo "$stamp $svc refused avail=${avail}MB est=${est_mb}MB reserve=${reserve_mb}MB" >> "$dir/deploy-backup/build-disk.log"
    exit 3
  fi
fi

before=$avail
low=$avail
stopped=0
(cd "$dir" && exec nice -n 10 docker compose build "$svc") &
build=$!
while kill -0 "$build" 2>/dev/null; do
  read -r total avail <<< "$(read_disk)"
  [ "$avail" -lt "$low" ] && low=$avail
  if [ "$avail" -lt "$floor_mb" ]; then
    stopped=1
    kill "$build" 2>/dev/null
    break
  fi
  sleep 5
done
wait "$build"
rc=$?
if [ "$stopped" -eq 1 ]; then
  docker builder prune -af >/dev/null
  rc=4
fi
read -r total after <<< "$(read_disk)"
echo "$stamp $svc rc=$rc before=${before}MB low=${low}MB after=${after}MB image_before=${size_mb}MB" >> "$dir/deploy-backup/build-disk.log"
echo "[디스크] 빌드 전 여유 $(gb "$before"), 빌드 중 가장 적은 여유 $(gb "$low"), 빌드 뒤 여유 $(gb "$after")"
if [ "$stopped" -eq 1 ]; then
  echo "[디스크] 빌드 중 여유가 $(gb "$floor_mb")(사용률 $stop_pct%) 아래로 내려가 빌드를 끊고 빌드 캐시를 지웠습니다. 지금 도는 $svc 는 그대로입니다."
fi
exit "$rc"
