#!/bin/bash
# 운영 배포가 조립 서버(59번)에서 이미지를 조립해 보관소에 올릴 때 bash -s 로 돈다(CR-252).
#   { printf '%s\n' <토큰>; cat scripts/build-and-push-image.sh; } \
#     | ssh <조립 서버> 'IFS= read -r REG_TOKEN && export REG_TOKEN && bash -s -- <build 폴더> <context> <dockerfile> <보관소 이미지:커밋> <커밋> <보관소 사용자> <출처 주소>'
# 토큰은 첫 줄로 받아 명령줄과 화면에 남기지 않는다. 마지막 줄에 보관소 지문을 DIGEST sha256:... 로 찍는다.
#
# 1. 이 커밋의 이미지가 이미 보관소에 올라가 있으면(RepoDigests 에 보관소 이름이 있으면) 다시 조립하지 않고 그 지문을 쓴다.
#    같은 커밋을 다시 배포하거나 이미지 이름이 같은 실행기 둘을 잇달아 올릴 때 운영과 59번의 이미지가 하나로 맞는다.
# 2. 증명 정보와 부품 목록(provenance, sbom)은 만들지 않는다. 운영 서버의 이미지 저장소가 containerd 방식이라
#    이미지에 함께 붙어 지문이 59번 이미지와 달라진다(bp-infra build59-deploy.yml 의 같은 설정).
# 3. 조립 시각(UTC)을 org.opencontainers.image.created 로 붙인다. 59번 정리(scripts/prune-builder-images.sh)가 이 시각으로 최근 것을 고른다.
# 4. 로그인 정보가 조립 서버의 기본 docker 설정 파일에 남지 않도록 이 실행 전용 설정 폴더를 쓰고 끝나면 지운다.
#
# 이미지 이름은 보관소 이름과 커밋 태그만 쓴다. 59번 개발기 compose(프로젝트 aimbase)의 로컬 이름(aimbase-api:latest 등)을 쓰거나 덮으면
# 59번 개발기가 운영 판으로 바뀐다.
set -u

if [ $# -ne 7 ]; then
  echo "[조립] 인자: <build 폴더> <context> <dockerfile> <보관소 이미지:커밋> <커밋> <보관소 사용자> <출처 주소>"
  exit 2
fi
root=$1 ctx=$2 dockerfile=$3 ref=$4 sha=$5 user=$6 source=$7
token=${REG_TOKEN:-}
unset REG_TOKEN
repo=${ref%:*}
registry=${ref%%/*}

digest_of() {
  docker image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$ref" 2>/dev/null \
    | awk -v r="$repo@" 'index($0, r) == 1 { print substr($0, length(r) + 1); exit }'
}

d=$(digest_of)
if [ -n "$d" ]; then
  echo "[조립] $ref 는 이미 조립해 보관소에 올린 이미지라 그대로 씁니다"
  echo "DIGEST $d"
  exit 0
fi
if [ -z "$token" ]; then
  echo "[조립] 보관소 토큰을 받지 못했습니다"
  exit 1
fi

cd "$root/$ctx" || exit 1
start=$(date +%s)
if ! nice -n 10 docker build --provenance=false --sbom=false --platform linux/amd64 -f "$dockerfile" \
    --label org.opencontainers.image.created="$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
    --label org.opencontainers.image.revision="$sha" \
    --label org.opencontainers.image.source="$source" \
    -t "$ref" .; then
  echo "[조립] $ref 를 조립하지 못했습니다"
  exit 1
fi
echo "[조립] $ref 조립 $(( $(date +%s) - start ))초"
p=$(docker image inspect --format '{{.Os}}/{{.Architecture}}' "$ref")
if [ "$p" != linux/amd64 ]; then
  echo "[조립] 플랫폼이 $p 입니다. 운영 서버(linux/amd64)와 달라 올리지 않습니다"
  exit 1
fi

DOCKER_CONFIG=$(mktemp -d)
export DOCKER_CONFIG
trap 'docker logout "$registry" >/dev/null 2>&1; rm -rf "$DOCKER_CONFIG"' EXIT
if ! printf '%s' "$token" | docker login "$registry" -u "$user" --password-stdin >/dev/null 2>&1; then
  echo "[조립] $registry 에 로그인하지 못했습니다. 토큰이 만료되었거나 패키지 쓰기 권한이 없습니다"
  exit 1
fi
token=
start=$(date +%s)
if ! docker push -q "$ref" >/dev/null; then
  echo "[조립] $ref 를 보관소에 올리지 못했습니다"
  exit 1
fi
d=$(digest_of)
if [ -z "$d" ]; then
  echo "[조립] 올린 뒤에도 $ref 의 보관소 지문이 없습니다"
  exit 1
fi
echo "[조립] $ref 올리기 $(( $(date +%s) - start ))초"
echo "DIGEST $d"
