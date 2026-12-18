#!/bin/bash
# 운영 배포가 끝난 뒤 조립 서버(59번)에서 bash -s 로 돈다(CR-252). 보관소 이미지 이름 하나의 커밋 태그를 조립 시각이 최근인 것만 남긴다.
#   ssh <조립 서버> 'bash -s -- [--dry-run] <남길 개수> <보관소 이미지> [지킬 이미지 번호...]' < scripts/prune-builder-images.sh
#
# 59번에 커밋 태그를 남기는 까닭: 운영 서버가 멈추면 59번이 보관소 없이 운영과 같은 이미지(같은 지문)로 Aimbase 를 대신 띄운다
# (bp-infra CR-INFRA-015). 59번 디스크가 차지 않도록 이미지마다 최근 것만 둔다.
# 조립 시각은 org.opencontainers.image.created 다. 이 표시가 없는 태그는 가장 오래된 것으로 보아 먼저 지운다.
# 지킬 이미지 번호는 운영 서버 컨테이너가 쓰는 이미지 번호(containerd 저장 방식이라 보관소 지문과 같다)다.
# 그 지문이 RepoDigests 에 있는 태그는 개수와 상관없이 남긴다. 운영이 되돌리기로 옛 이미지를 쓰고 있을 때를 위해서다.
# 이 이름의 태그만 본다. 59번 개발기 이미지(aimbase-api:latest 등), 빌드 캐시, 다른 이미지는 보지 않는다.
set -u

dry=0
if [ "${1:-}" = "--dry-run" ]; then
  dry=1
  shift
fi
if [ $# -lt 2 ]; then
  echo "[59 정리] 인자: [--dry-run] <남길 개수> <보관소 이미지> [지킬 이미지 번호...]"
  exit 2
fi
keep=$1 repo=$2
shift 2
protect=" $* "
case "$keep" in
  ''|*[!0-9]*|0) echo "[59 정리] 남길 개수는 1 이상의 숫자여야 합니다: '$keep'"; exit 2 ;;
esac

# 조립 시각이 늦은 것부터. 시각이 없는 줄은 맨 앞이 빈칸이라 sort -r 에서 맨 뒤로 간다.
docker image ls --format '{{.Repository}}:{{.Tag}}' "$repo" \
  | while read -r ref; do
      [ "${ref##*:}" = "<none>" ] && continue
      printf '%s %s\n' "$(docker image inspect -f '{{index .Config.Labels "org.opencontainers.image.created"}}' "$ref" 2>/dev/null)" "$ref"
    done \
  | sort -r | awk '{ print $NF }' \
  | {
      n=0
      while read -r ref; do
        n=$((n + 1))
        if [ "$n" -le "$keep" ]; then
          echo "[59 정리] 남김 $ref"
          continue
        fi
        kept=0
        for d in $(docker image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$ref" 2>/dev/null); do
          case "$protect" in *" ${d#*@} "*) kept=1 ;; esac
        done
        if [ "$kept" -eq 1 ]; then
          echo "[59 정리] 남김 $ref (운영 서버가 쓰는 이미지)"
        elif [ "$dry" -eq 1 ]; then
          echo "[59 정리] 지울 대상 $ref"
        elif docker image rm "$ref" >/dev/null 2>&1; then
          echo "[59 정리] 지움 $ref"
        else
          echo "[59 정리] 못 지움 $ref (쓰는 컨테이너가 있음)"
        fi
      done
    }
exit 0
