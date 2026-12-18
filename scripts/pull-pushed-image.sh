#!/bin/bash
# 운영 배포가 운영 서버에서 조립 서버(59번)가 올린 이미지를 받을 때 bash -s 로 돈다(CR-252). 운영 서버에서는 이미지를 조립하지 않는다.
#   { printf '%s\n' <토큰>; cat scripts/pull-pushed-image.sh; } \
#     | ssh <서버> 'IFS= read -r REG_TOKEN && export REG_TOKEN && bash -s -- <compose 폴더> <보관소 이미지:커밋> <보관소 지문> <compose 의 image> <보관소 사용자> <상한 %> <이미지 배수>'
#
# 1. 받기 전에 받은 뒤 예상 사용률이 상한(운영 서버 디스크 경보와 같은 85%)을 넘는지 본다. 이 서버 도커 디스크에는 운영 DB 도 있다
#    (2026-12-13 디스크가 가득 차 운영 DB 가 멈췄다). 예상으로 더 쓰는 양은 지금 이미지 크기의 <이미지 배수> 배다.
#    넘으면 빌드 캐시를 지우고 다시 보고, 그래도 넘으면 받지 않고 멈춘다. 컨테이너는 건드리지 않았으므로 지금 도는 서비스는 그대로다.
# 2. 로그인 정보가 서버의 기본 docker 설정 파일에 남지 않도록 이 실행 전용 설정 폴더를 쓰고 끝나면 지운다.
# 3. 받은 이미지 번호가 59번이 올린 보관소 지문과 같은지 본다. containerd 저장 방식에서는 이미지 번호가 보관소 지문이라,
#    다르면 59번에 운영과 같은 이미지가 없는 것이다. 다르면 compose 이름을 붙이지 않고 멈춘다.
# 4. compose 가 쓰는 이름을 붙이고 보관소 이름 태그는 뗀다. 남겨 두면 옛 이미지가 태그 없는 이미지로 정리되지 않고 쌓인다.
set -u

if [ $# -ne 7 ]; then
  echo "[받기] 인자: <compose 폴더> <보관소 이미지:커밋> <보관소 지문> <compose 의 image> <보관소 사용자> <상한 %> <이미지 배수>"
  exit 2
fi
dir=$1 ref=$2 digest=$3 local_ref=$4 user=$5 max_pct=$6 times=$7
token=${REG_TOKEN:-}
unset REG_TOKEN
registry=${ref%%/*}
for v in "$max_pct" "$times"; do
  case "$v" in
    ''|*[!0-9]*) echo "[받기] 상한, 배수는 숫자여야 합니다: '$v'"; exit 2 ;;
  esac
done
if [ -z "$token" ]; then
  echo "[받기] 보관소 토큰을 받지 못했습니다"
  exit 1
fi

root=$(docker info --format '{{.DockerRootDir}}')
gb() { awk -v m="$1" 'BEGIN { printf "%.1fGB", m / 1024 }'; }
read_disk() { df -P -B1M "$root" | awk 'NR == 2 { print $2, $4 }'; }
# docker image ls 의 크기 글자(12.2GB, 830MB)를 MB 로 바꾼다. 압축본과 풀린 층을 합친 디스크 크기다(scripts/build-with-disk-check.sh).
image_mb() {
  docker image ls --format '{{.Size}}' "$local_ref" 2>/dev/null | head -1 | awk '
    match($0, /^[0-9.]+/) {
      n = substr($0, 1, RLENGTH); u = substr($0, RLENGTH + 1)
      f = (u == "TB") ? 1e12 : (u == "GB") ? 1e9 : (u == "MB") ? 1e6 : (u == "kB") ? 1e3 : 1
      printf "%d", n * f / 1048576
    }'
}
size_mb=$(image_mb)
est_mb=$(( ${size_mb:-0} * times ))
read -r total avail <<< "$(read_disk)"
reserve_mb=$((total * (100 - max_pct) / 100))
echo "[받기] 여유 $(gb "$avail"), 지금 이미지 $(gb "${size_mb:-0}"), 받기 예상 $(gb "$est_mb"), 받은 뒤 남길 여유 $(gb "$reserve_mb")(사용률 $max_pct%)"
if [ "$avail" -lt $((est_mb + reserve_mb)) ]; then
  echo "[받기] 여유가 모자라 빌드 캐시를 지웁니다"
  docker builder prune -af >/dev/null
  read -r total avail <<< "$(read_disk)"
  if [ "$avail" -lt $((est_mb + reserve_mb)) ]; then
    echo "[받기] 빌드 캐시를 지운 뒤에도 여유 $(gb "$avail") 라 받지 않습니다. 디스크를 비운 뒤 다시 실행하세요"
    exit 1
  fi
fi

DOCKER_CONFIG=$(mktemp -d)
export DOCKER_CONFIG
trap 'docker logout "$registry" >/dev/null 2>&1; rm -rf "$DOCKER_CONFIG"' EXIT
if ! printf '%s' "$token" | docker login "$registry" -u "$user" --password-stdin >/dev/null 2>&1; then
  echo "[받기] $registry 에 로그인하지 못했습니다. 토큰이 만료되었거나 패키지 읽기 권한이 없습니다"
  exit 1
fi
token=
start=$(date +%s)
if ! docker pull -q "$ref" >/dev/null; then
  echo "[받기] $ref 를 받지 못했습니다"
  exit 1
fi
docker logout "$registry" >/dev/null 2>&1
rm -rf "$DOCKER_CONFIG"
trap - EXIT

id=$(docker image inspect --format '{{.Id}}' "$ref")
if [ "$id" != "$digest" ]; then
  echo "[받기] 받은 이미지 번호 $id 가 59번이 올린 지문 $digest 와 다릅니다. compose 이름을 붙이지 않습니다"
  docker image rm "$ref" >/dev/null 2>&1
  exit 1
fi
docker tag "$ref" "$local_ref"
docker image rm "$ref" >/dev/null
read -r total avail <<< "$(read_disk)"
echo "[받기] $local_ref 에 $ref 를 붙임(이미지 번호 $id), 받기 $(( $(date +%s) - start ))초, 여유 $(gb "$avail")"
