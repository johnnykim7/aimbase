#!/bin/bash
# 운영 배포가 서비스 이미지를 다시 만들기 전에 서버에서 bash -s 로 돈다(CR-242).
# 그 서비스 컨테이너가 지금 쓰는 이미지에 <이미지>:pre-<서비스>-<YYYYMMDD-HHMMSS> 태그를 붙이고,
# 그 서비스의 더 오래된 되돌리기 태그는 남길 개수만 두고 지운다. 지울 대상만 보려면 --dry-run 을 앞에 준다.
#   ssh <서버> 'bash -s -- [--dry-run] <남길 개수> <compose 폴더> <서비스> <compose 의 image> <시각>' < scripts/keep-pre-image.sh
#
# 태그를 이미지 이름이 아니라 서비스마다 세는 까닭: chaws 는 실행기 둘(aimbase-agent, aimbase-agent-3plgw)이
# 이미지 이름 aimbase-aimbase-agent 하나를 같이 쓰고 서로 다른 빌드로 돈다. 이미지 이름으로 세면 한쪽의 앞 이미지가 지워진다(CR-201 4절).
# latest 가 아니라 컨테이너가 쓰는 이미지에 붙이는 까닭도 같다. 다른 실행기가 막 만든 latest 는 이 서비스의 앞 이미지가 아니다.
#
# 빌드 전에 지우는 까닭: 옛 사본을 새 이미지가 healthy 가 될 때까지 두면 빌드하는 동안 그만큼 디스크를 더 쓴다
# (2026-12-13 chaws 도커 디스크가 가득 차 운영 DB 가 멈췄다). 지금 컨테이너가 정상이 아니면(앞 배포가 실패한 채 남은 경우)
# 새 태그를 붙이지 않고 옛 태그도 지우지 않는다. 그때 되돌릴 곳은 옛 태그다.
#
# CR-201 형식(pre-<시각>) 태그도 이 이미지의 옛 사본으로 보고 같이 센다. 사람이 붙인 다른 형식의 태그, 다른 이미지,
# 볼륨, 빌드 캐시는 보지 않는다. 컨테이너(멈춘 것 포함)가 쓰는 이미지의 태그는 남긴다.
# docker rmi 는 -f 없이 부른다. 태그가 더 있는 이미지는 태그만 떨어지고, 마지막 태그면 이미지가 지워진다.
set -u

dry=0
if [ "${1:-}" = "--dry-run" ]; then
  dry=1
  shift
fi
if [ $# -ne 5 ]; then
  echo "[pre 정리] 인자: [--dry-run] <남길 개수> <compose 폴더> <서비스> <compose 의 image> <시각>"
  exit 2
fi
keep=$1 dir=$2 svc=$3 ref=$4 stamp=$5
image=${ref%:*}
case "$keep" in
  ''|*[!0-9]*) echo "[pre 정리] 남길 개수가 숫자가 아닙니다: '$keep'"; exit 2 ;;
esac
if [ "$keep" -lt 1 ]; then
  echo "[pre 정리] 남길 개수는 1 이상이어야 합니다. 0 이면 되돌릴 이미지가 없어집니다"
  exit 2
fi

new_tag="pre-$svc-$stamp"

# 이 서비스의 되돌리기 태그를 시각이 늦은 것부터 찍는다. 시각은 태그 끝 15자다.
service_tags() {
  docker image ls --format '{{.Tag}}' "$image" \
    | grep -E "^pre-($svc-)?[0-9]{8}-[0-9]{6}\$" \
    | awk '{ print substr($0, length($0) - 14) " " $0 }' | sort -r | cut -d' ' -f2
}

rollback_hint() {
  echo "[pre 정리] 되돌리기: docker tag $image:$1 $ref && cd $dir && docker compose up -d --no-deps --force-recreate $svc"
}

# 이제 만들 이미지가 latest 를 가져가면, latest 로 돌던 같은 이름의 다른 서비스 이미지는 태그가 없어진다. containerd 이미지
# 저장소는 태그 없는 이미지를 목록에서 바로 지워(컨테이너는 계속 돈다) 그 서비스를 올릴 때 되돌리기 태그를 붙일 수 없게 된다
# (12-13 chaws aimbase-agent-1). 그래서 그 서비스에도 지금 이미지 그대로 pre-<그 서비스>-<시각> 을 붙여 둔다.
# 그 서비스의 옛 태그는 여기서 지우지 않는다. 그 서비스가 지금 쓰는 이미지라 디스크를 더 쓰지 않고, 그 서비스를 올릴 때 정리된다.
latest_id=$(docker image inspect --format '{{.Id}}' "$ref" 2>/dev/null)
if [ -n "$latest_id" ]; then
  (cd "$dir" && docker compose ps -a --format '{{.Service}} {{.ID}}' 2>/dev/null) | while read -r other ocid; do
    [ "$other" = "$svc" ] && continue
    [ "$(docker inspect --format '{{.Image}}' "$ocid" 2>/dev/null)" = "$latest_id" ] || continue
    if [ "$dry" -eq 1 ]; then
      echo "[pre 정리] 붙일 태그 $image:pre-$other-$stamp ($other 도 지금 $ref 로 돈다)"
    elif docker tag "$latest_id" "$image:pre-$other-$stamp"; then
      echo "[pre 정리] $other 도 지금 $ref 로 돌아 $image:pre-$other-$stamp 를 붙여 둠"
    fi
  done
fi

cid=$(cd "$dir" && docker compose ps -aq "$svc" 2>/dev/null | head -1)
if [ -z "$cid" ]; then
  echo "[pre 정리] $svc 컨테이너가 없어 되돌릴 이미지를 남기지 않습니다"
  exit 0
fi
state=$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$cid")
if [ "$state" != healthy ] && [ "$state" != running ]; then
  echo "[pre 정리] $svc 컨테이너가 지금 $state 라 새 태그를 붙이지 않고 옛 태그를 그대로 둡니다"
  old=$(service_tags | head -1)
  if [ -n "$old" ]; then
    rollback_hint "$old"
  fi
  exit 0
fi

current=$(docker inspect --format '{{.Image}}' "$cid")
if [ "$dry" -eq 1 ]; then
  echo "[pre 정리] 붙일 태그 $image:$new_tag"
elif ! docker tag "$current" "$image:$new_tag" 2>/dev/null; then
  echo "[pre 정리] $svc 가 지금 쓰는 이미지(${current:7:12})가 이미지 목록에 없어 되돌리기 태그를 붙이지 못했습니다. 옛 태그를 그대로 둡니다"
  echo "[pre 정리] 같은 이미지 이름을 쓰는 다른 서비스가 latest 를 다시 만들어 태그가 떨어진 경우입니다"
  old=$(service_tags | head -1)
  if [ -n "$old" ]; then
    rollback_hint "$old"
  fi
  exit 0
fi

used=""
containers=$(docker ps -aq)
if [ -n "$containers" ]; then
  # shellcheck disable=SC2086
  used=$(docker inspect --format '{{.Image}}' $containers)
fi

# 새 태그가 남길 개수 하나를 차지하므로 옛 태그는 keep - 1 개만 남긴다.
n=0
for tag in $(service_tags); do
  [ "$tag" = "$new_tag" ] && continue
  n=$((n + 1))
  if [ "$n" -lt "$keep" ]; then
    echo "[pre 정리] 남김 $image:$tag"
    continue
  fi
  id=$(docker image inspect --format '{{.Id}}' "$image:$tag" 2>/dev/null) || continue
  # 새 태그와 같은 이미지면 태그만 떨어지고 이미지는 남는다. 컨테이너가 쓰더라도 뗀다.
  if [ "$id" != "$current" ] && printf '%s\n' "$used" | grep -qxF "$id"; then
    echo "[pre 정리] 남김 $image:$tag (컨테이너가 쓰는 이미지)"
    continue
  fi
  if [ "$dry" -eq 1 ]; then
    echo "[pre 정리] 지울 대상 $image:$tag"
  elif docker rmi "$image:$tag" >/dev/null; then
    echo "[pre 정리] 지움 $image:$tag"
  else
    echo "[pre 정리] 못 지움 $image:$tag"
  fi
done
rollback_hint "$new_tag"
exit 0
