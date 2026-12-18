# 소비앱별 운영 서버 배포. deploy.sh 가 불러 쓴다.
# 서버마다 다른 값(주소, 키, 폴더, compose 파일, 배포 전 확인)은 deploy/servers/<서버>.sh 에 두고, 배포 순서는 이 파일 하나에 둔다.
# 서버마다 순서를 따로 두면 한 군데를 고칠 때 서버 수만큼 같이 고쳐야 해서 나누지 않는다.
#
# 운영 서버에는 origin/main 에 병합된 커밋만 올린다. 올릴 커밋은 <서버>_COMMIT 으로 준다(예: CHAWS_COMMIT=origin/main ./deploy.sh chaws-be).
# 그 커밋을 받은 별도 worktree(~/.cache/aimbase-<서버>-build)에서 빌드하므로 맥 작업 폴더에 섞인 다른 변경이 들어가지 않는다.
#
# 대상 이름은 <서버>-<부분> 이고, 부분을 비우면 서버 파일의 GROUP 을 차례로 올린다.
#   be          api. 서버 파일의 BASE_SERVICES 를 먼저 띄우고 SEND_FILES 도 서버 build/ 에 둔다
#   agent       aimbase-agent. agent-<이름> 은 aimbase-agent-<이름>
#   tts         tts-sidecar
#   sandbox     skill-sandbox
#   bootstrap   SEND_FILES 만 서버 build/ 에 둔다. 다른 서비스는 다시 올리지 않는다
#   fe          관리 화면. 서버 파일에 FE_DIR 이 있을 때만 있다. 그 커밋의 frontend 를 빌드해 서버 FE_DIR 에 바꿔 넣는다
#   init        서버 파일의 server_init. 처음 한 번 폴더와 비밀값 파일을 만든다
#   compose     이미지를 만들지 않고 서버 compose 만 그 커밋 것으로 바꾼 뒤, 서버에 있는 컨테이너 가운데 설정이 바뀐 것을 다시 만든다
#   그 밖       compose 서비스 이름 그대로
#
# 서비스를 올릴 때는 compose 의 build 설정을 보고 재료를 보낸다. context 가 ./build/backend 이면 그 모듈의 jar 와 Dockerfile,
# ./build/<폴더> 이면 그 커밋의 <폴더> 파일이다. 서버에서 이미지를 만들고 그 서비스만 다시 만든다.
# 만들기 전에 그 서비스 컨테이너가 쓰는 이미지에 pre-<서비스>-<시각> 태그를 붙여 되돌리기 명령을 찍고, 그 서비스의 옛 태그를 지운다.
# 이미지는 도커 디스크 여유를 보고 만든다(scripts/build-with-disk-check.sh). healthy 뒤 서비스별 커밋을 deploy-backup/deployed.log 에 남긴다.
#
# 서버 파일에 BUILD_HOST 가 있으면(CR-252, chaws) 운영 서버에서 이미지를 만들지 않는다. 재료를 조립 서버(59번)로 보내 거기서 조립하고
# 보관소(REGISTRY)에 <보관소>/<compose 의 image 이름>:<커밋> 으로 올린다. 운영 서버는 그 태그로 받아 compose 이름을 붙이고 빌드 없이 교체한다.
# 운영이 실행하는 이미지와 59번에 남은 이미지가 같은 지문이어서, 운영 서버가 멈추면 59번이 같은 이미지로 대신 띄울 수 있다(bp-infra CR-INFRA-015).
# 배포가 healthy 로 끝나면 59번에는 이미지 이름마다 조립 시각이 최근인 BUILD_KEEP 개만 남긴다(scripts/prune-builder-images.sh).
#
# 새 서버는 deploy/servers/<서버>.sh 와 그 서버의 compose 파일을 main 에 더하면 ./deploy.sh <서버>-be 처럼 바로 쓸 수 있다.
# 서버 파일에 적는 값은 deploy/servers/chaws.sh 를 본다. 이미지를 만든 뒤 컨테이너를 다시 만들기 전에 서버에서 할 일이
# 있으면 서버 파일에 server_before_up <서비스> 를 둔다(예: deploy/servers/wjbid.sh).

# 서비스마다 남길 되돌리기용 pre- 태그 개수(CR-201, CR-242). 기본은 바로 앞 이미지 하나다.
# 태그를 서비스마다 세므로 이미지 이름 하나를 같이 쓰는 chaws 실행기 둘도 각자 하나씩 남는다(scripts/keep-pre-image.sh).
# 관리 화면 앞 판 사본도 이 개수만 남긴다. 바꿀 때는 PRE_IMAGE_KEEP=2 ./deploy.sh chaws-be 처럼 준다.
PRE_IMAGE_KEEP="${PRE_IMAGE_KEEP:-1}"
# 이미지를 만들 때의 도커 디스크 선(CR-242). 빌드 뒤 예상 사용률이 BUILD_DISK_MAX_PCT 를 넘으면 만들지 않고,
# 만드는 중에 BUILD_DISK_STOP_PCT 를 넘으면 빌드를 끊는다. 85 는 운영 서버 디스크 경보(bp-infra scripts/server-watch.py)와 같다.
# 빌드가 더 쓰는 양은 지금 이미지 크기의 BUILD_DISK_IMAGE_TIMES 배로 본다(실측 근거는 scripts/build-with-disk-check.sh 머리말).
BUILD_DISK_MAX_PCT="${BUILD_DISK_MAX_PCT:-85}"
BUILD_DISK_STOP_PCT="${BUILD_DISK_STOP_PCT:-95}"
BUILD_DISK_IMAGE_TIMES="${BUILD_DISK_IMAGE_TIMES:-1}"
for v in PRE_IMAGE_KEEP BUILD_DISK_MAX_PCT BUILD_DISK_STOP_PCT BUILD_DISK_IMAGE_TIMES; do
  case "${!v}" in
    ''|*[!0-9]*|0) echo "$v 는 1 이상의 숫자여야 합니다: '${!v}'"; exit 1 ;;
  esac
done
if [ "$BUILD_DISK_MAX_PCT" -ge "$BUILD_DISK_STOP_PCT" ] || [ "$BUILD_DISK_STOP_PCT" -ge 100 ]; then
  echo "BUILD_DISK_MAX_PCT($BUILD_DISK_MAX_PCT) < BUILD_DISK_STOP_PCT($BUILD_DISK_STOP_PCT) < 100 이어야 합니다"
  exit 1
fi

RELEASE_STAMP="$(date +%Y%m%d-%H%M%S)"

release_server_list() {
  local f out=
  for f in "$DEPLOY_ROOT"/deploy/servers/*.sh; do
    [ -f "$f" ] && out="$out, $(basename "$f" .sh)"
  done
  echo "${out#, }"
}

# 대상 이름에 맞는 서버를 찾아 SRV_NAME, SRV_PART 에 둔다. 서버 이름끼리 앞부분이 겹치면 긴 쪽을 고른다.
release_match() {
  local target=$1 f name
  SRV_NAME=
  SRV_PART=
  for f in "$DEPLOY_ROOT"/deploy/servers/*.sh; do
    [ -f "$f" ] || continue
    name=$(basename "$f" .sh)
    [ ${#name} -gt ${#SRV_NAME} ] || continue
    if [ "$target" = "$name" ]; then
      SRV_NAME=$name
      SRV_PART=
    else
      case "$target" in "$name"-?*) SRV_NAME=$name; SRV_PART=${target#"$name"-} ;; esac
    fi
  done
  [ -n "$SRV_NAME" ]
}

release_load() {
  local v
  LABEL= HOST= HOST_KEY= HOST_DIR= COMPOSE= GROUP= BASE_SERVICES= SEND_FILES= FE_DIR=
  BUILD_HOST= BUILD_HOST_KEY= BUILD_DIR= BUILD_KEEP= REGISTRY= REGISTRY_USER= REGISTRY_SOURCE=
  unset -f server_check server_init server_before_up server_registry_token
  . "$DEPLOY_ROOT/deploy/servers/$1.sh"
  for v in LABEL HOST HOST_KEY HOST_DIR COMPOSE GROUP; do
    if [ -z "${!v}" ]; then
      echo "deploy/servers/$1.sh 에 $v 가 없습니다."
      exit 1
    fi
  done
  if [ -n "$BUILD_HOST" ]; then
    for v in BUILD_HOST_KEY BUILD_DIR BUILD_KEEP REGISTRY REGISTRY_USER REGISTRY_SOURCE; do
      if [ -z "${!v}" ]; then
        echo "deploy/servers/$1.sh 에 BUILD_HOST 가 있으면 $v 도 있어야 합니다."
        exit 1
      fi
    done
    if ! declare -F server_registry_token >/dev/null; then
      echo "deploy/servers/$1.sh 에 BUILD_HOST 가 있으면 server_registry_token 도 있어야 합니다."
      exit 1
    fi
  fi
  SRV_WORKTREE="$HOME/.cache/aimbase-$1-build"
  SRV_COMMIT_VAR="$(printf '%s' "$1" | tr 'a-z-' 'A-Z_')_COMMIT"
  SRV_SHA=
  SRV_DONE=
  SRV_TOKEN=
}

srv_run()  { ssh -i "$HOST_KEY" -o IdentitiesOnly=yes -o ConnectTimeout=10 "$HOST" "$@"; }
srv_send() { scp -q -i "$HOST_KEY" -o IdentitiesOnly=yes "$@"; }
bld_run()  { ssh -i "$BUILD_HOST_KEY" -o IdentitiesOnly=yes -o ConnectTimeout=10 "$BUILD_HOST" "$@"; }
bld_send() { scp -q -i "$BUILD_HOST_KEY" -o IdentitiesOnly=yes "$@"; }

# 서버 파일의 server_check 가 쓴다. $1 을 서버 폴더에서 돌려 실패하면 $2 를 찍고 멈춘다.
srv_require() {
  if ! srv_run "cd $HOST_DIR && { $1; } 2>/dev/null"; then
    echo "[$LABEL] $2"
    exit 1
  fi
}

# srv_require 와 같되 실패해도 배포를 이어 간다.
srv_warn() {
  if ! srv_run "cd $HOST_DIR && { $1; } 2>/dev/null"; then
    echo "[$LABEL] $2"
  fi
}

srv_check() {
  if declare -F server_check >/dev/null; then
    server_check "$1"
  fi
}

# 한 번 실행에서 올리는 커밋은 하나라 처음 한 번만 고른다.
srv_checkout() {
  [ -z "$SRV_SHA" ] || return 0
  release_checkout "$SRV_NAME" "$SRV_COMMIT_VAR" "${!SRV_COMMIT_VAR}" "$SRV_WORKTREE"
  SRV_SHA=$BUILD_SHA
}

# 운영 서버에 올릴 커밋을 고르고 그 커밋만 받은 worktree 를 만든다. 맥 작업 폴더에는 다른 창의 덜 된 변경이 섞여 있고,
# 개발기에서 확인을 마쳐 main 에 병합된 커밋만 운영에 올린다. 고른 커밋의 전체 해시를 BUILD_SHA 에 둔다.
# $1 서버 이름(안내용), $2 커밋 변수 이름(안내용), $3 커밋, $4 worktree 경로.
release_checkout() {
  local label=$1 var=$2 commit=$3 worktree=$4
  if [ -z "$commit" ]; then
    echo "$label 에 올릴 커밋을 $var=<커밋> 으로 주세요. main 에 병합된 커밋이어야 합니다."
    exit 1
  fi
  git fetch -q origin main
  if ! BUILD_SHA=$(git rev-parse -q --verify "$commit^{commit}"); then
    echo "커밋 $commit 을 찾지 못했습니다."
    exit 1
  fi
  if ! git merge-base --is-ancestor "$BUILD_SHA" origin/main; then
    echo "커밋 ${BUILD_SHA:0:9} 은 origin/main 에 없습니다. 운영 서버에는 main 에 병합된 커밋만 올립니다."
    exit 1
  fi
  git worktree prune
  if [ -d "$worktree" ]; then
    if [ -n "$(git -C "$worktree" status --porcelain)" ]; then
      echo "$worktree 에 고친 파일이 있습니다. 커밋에 없는 것이 섞이니 비우고 다시 실행하세요."
      exit 1
    fi
    git -C "$worktree" checkout -q --detach "$BUILD_SHA"
  else
    git worktree add -q --detach "$worktree" "$BUILD_SHA"
  fi
  echo "[$label] 커밋 ${BUILD_SHA:0:9} 에서 빌드"
}

# $1 서비스. 그 커밋의 compose 에서 image, build context, dockerfile 을 읽어 SVC_IMAGE, SVC_CONTEXT, SVC_DOCKERFILE 에 둔다.
srv_service_info() {
  local info key val
  SVC_IMAGE= SVC_CONTEXT= SVC_DOCKERFILE=
  if [ ! -f "$SRV_WORKTREE/$COMPOSE" ]; then
    echo "[$LABEL] 커밋 ${SRV_SHA:0:9} 에 $COMPOSE 파일이 없습니다."
    exit 1
  fi
  if ! info=$(awk -v svc="$1" '
      function val(line) { sub(/^ *[a-z]+: */, "", line); sub(/ +#.*$/, "", line); gsub(/"/, "", line); return line }
      /^[^ #]/ { in_svc = ($0 ~ /^services:/); blk = 0; next }
      in_svc && /^  [A-Za-z0-9_.-]+: *$/ { n = $1; sub(/:$/, "", n); blk = (n == svc); if (blk) found = 1; next }
      in_svc && /^  [^ #]/ { blk = 0 }
      blk && /^    image:/        { print "image " val($0) }
      blk && /^      context:/    { print "context " val($0) }
      blk && /^      dockerfile:/ { print "dockerfile " val($0) }
      END { exit (found ? 0 : 1) }' "$SRV_WORKTREE/$COMPOSE"); then
    echo "[$LABEL] $COMPOSE 에 $1 서비스가 없습니다."
    exit 1
  fi
  while read -r key val; do
    case "$key" in
      image) SVC_IMAGE=$val ;;
      context) SVC_CONTEXT=$val ;;
      dockerfile) SVC_DOCKERFILE=$val ;;
    esac
  done <<EOF
$info
EOF
  if [ -z "$SVC_CONTEXT" ] || [ -z "$SVC_IMAGE" ]; then
    echo "[$LABEL] $COMPOSE 의 $1 에 build 와 image 가 다 있어야 이 스크립트로 올릴 수 있습니다."
    exit 1
  fi
  case "$SVC_IMAGE" in *:*) ;; *) SVC_IMAGE="$SVC_IMAGE:latest" ;; esac
}

# $1 모듈. 그 커밋의 소스로 bootJar 를 만들고 jar 경로를 SVC_JAR 에 둔다.
srv_build_jar() {
  (cd "$SRV_WORKTREE/backend" && ./gradlew "$1:bootJar")
  SVC_JAR=$(find "$SRV_WORKTREE/backend/$1/build/libs" -name '*.jar' ! -name '*plain*')
}

# $1 서비스, $2 명령 함수(srv_run, bld_run), $3 전송 함수(srv_send, bld_send), $4 접속, $5 폴더.
# 이미지를 만들 서버의 <폴더>/build/ 로 재료를 보낸다. 조립 서버(bld_run)에는 그 커밋에 없는 옛 파일이 섞이지 않게 폴더를 비우고 푼다.
srv_send_build() {
  local run=$2 send=$3 host=$4 root=$5 module dir archive
  case "$SVC_CONTEXT" in
    ./build/backend)
      case "$SVC_DOCKERFILE" in
        */Dockerfile) module=${SVC_DOCKERFILE%/Dockerfile} ;;
        *) echo "[$LABEL] $1 의 dockerfile 은 <모듈>/Dockerfile 이어야 합니다: $SVC_DOCKERFILE"; exit 1 ;;
      esac
      srv_build_jar "$module"
      $run "mkdir -p $root/build/backend/$module/build/libs"
      # Dockerfile 이 libs 의 *.jar 를 모두 복사하므로 이름을 하나로 고정해 덮어쓴다.
      $send "$SVC_JAR" "$host:$root/build/backend/$module/build/libs/$module.jar"
      $send "$SRV_WORKTREE/backend/$module/Dockerfile" "$host:$root/build/backend/$module/Dockerfile"
      ;;
    ./build/*)
      dir=${SVC_CONTEXT#./build/}
      archive=$(mktemp)
      git -C "$SRV_WORKTREE" archive --format=tar -o "$archive" "$SRV_SHA" "$dir"
      if [ "$run" = bld_run ]; then
        $run "rm -rf $root/build/$dir"
      fi
      $run "mkdir -p $root/build && tar -xf - -C $root/build" < "$archive"
      rm -f "$archive"
      ;;
    *)
      echo "[$LABEL] $1 의 build context $SVC_CONTEXT 는 ./build/ 아래여야 합니다."
      exit 1
      ;;
  esac
}

srv_send_files() {
  local f
  [ -n "$SEND_FILES" ] || return 0
  srv_run "mkdir -p $HOST_DIR/build"
  for f in $SEND_FILES; do
    srv_send "$SRV_WORKTREE/$f" "$HOST:$HOST_DIR/build/$(basename "$f")"
  done
}

# 서버의 backup/ 은 DB 덤프용으로 root 소유인 곳이 있어 deploy-backup 을 따로 쓴다.
srv_sync_compose() {
  srv_send "$SRV_WORKTREE/$COMPOSE" "$HOST:$HOST_DIR/docker-compose.yml.new"
  srv_run "cd $HOST_DIR && mkdir -p deploy-backup && { [ -f docker-compose.yml ] && diff -u docker-compose.yml docker-compose.yml.new || true; }"
  srv_run "cd $HOST_DIR && { [ -f docker-compose.yml ] && cp -p docker-compose.yml deploy-backup/docker-compose.yml.$RELEASE_STAMP || true; } && mv docker-compose.yml.new docker-compose.yml"
}

# 아래 두 서버 스크립트는 서버에 올리는 것이 아니라 deploy.sh 의 일부라 worktree 가 아니라 deploy.sh 와 같은 폴더 것을 쓴다.

# $1 이미지(태그 포함), $2 서비스. 이미지를 만들기 전에 부른다. 태그를 붙이지 못해도 배포는 이어 가고 그 사실만 찍는다.
srv_keep_image() {
  srv_run "bash -s -- $PRE_IMAGE_KEEP $HOST_DIR $2 $1 $RELEASE_STAMP" < "$DEPLOY_ROOT/scripts/keep-pre-image.sh" \
    || echo "[$SRV_NAME] $2 의 되돌리기 태그를 정리하지 못했습니다. 되돌릴 이미지가 없을 수 있습니다"
}

# $1 서비스, $2 이미지(태그 포함). 디스크가 모자라 만들지 않았거나 만드는 중에 끊었으면 배포를 멈춘다.
srv_build_image() {
  if ! srv_run "bash -s -- $HOST_DIR $1 $2 $BUILD_DISK_MAX_PCT $BUILD_DISK_STOP_PCT $BUILD_DISK_IMAGE_TIMES $RELEASE_STAMP" \
      < "$DEPLOY_ROOT/scripts/build-with-disk-check.sh"; then
    echo "[$SRV_NAME] $1 이미지를 만들지 못해 배포를 멈춥니다. 컨테이너는 바꾸지 않았습니다."
    exit 1
  fi
}

# 보관소 토큰은 서버 파일의 server_registry_token 이 맥에서 꺼낸다. 화면과 명령줄에 쓰지 않고 ssh 표준입력의 첫 줄로만 넘긴다.
srv_load_token() {
  [ -z "$SRV_TOKEN" ] || return 0
  SRV_TOKEN=$(server_registry_token 2>/dev/null) || SRV_TOKEN=
  if [ -z "$SRV_TOKEN" ]; then
    echo "[$LABEL] 보관소($REGISTRY) 토큰을 맥에서 찾지 못했습니다. 운용 가이드 § 2-23 대로 맥 키체인에 넣은 뒤 다시 실행하세요."
    exit 1
  fi
}

# $1 서비스. 조립 서버에서 이미지를 조립해 보관소에 올리고 보관소 이름을 SVC_REF, 보관소 지문을 SVC_DIGEST 에 둔다(CR-252).
# 그 커밋을 이미 조립해 올렸으면 jar 를 만들거나 재료를 보내지 않는다. 지문은 조립 서버 스크립트의 마지막 줄(DIGEST ...)에서 읽는다.
srv_assemble() {
  local svc=$1 repo log rc
  repo="$REGISTRY/${SVC_IMAGE%:*}"
  SVC_REF="$repo:$SRV_SHA"
  SVC_DIGEST=
  if bld_run "docker image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' $SVC_REF 2>/dev/null | grep -q '^$repo@'"; then
    echo "[$SRV_NAME $svc] $SVC_REF 는 이미 조립해 올렸습니다"
  else
    echo "[$SRV_NAME $svc] 빌드와 조립 서버 전송"
    srv_send_build "$svc" bld_run bld_send "$BUILD_HOST" "$BUILD_DIR"
  fi
  log=$(mktemp)
  { printf '%s\n' "$SRV_TOKEN"; cat "$DEPLOY_ROOT/scripts/build-and-push-image.sh"; } \
    | bld_run "IFS= read -r REG_TOKEN && export REG_TOKEN && bash -s -- $BUILD_DIR/build ${SVC_CONTEXT#./build/} $SVC_DOCKERFILE $SVC_REF $SRV_SHA $REGISTRY_USER $REGISTRY_SOURCE" \
    | tee "$log"
  rc=${PIPESTATUS[1]}
  SVC_DIGEST=$(awk '$1 == "DIGEST" { d = $2 } END { print d }' "$log")
  rm -f "$log"
  if [ "$rc" -ne 0 ] || [ -z "$SVC_DIGEST" ]; then
    echo "[$SRV_NAME] $svc 이미지를 조립 서버에서 조립해 올리지 못해 배포를 멈춥니다. 운영 서버는 바꾸지 않았습니다."
    exit 1
  fi
}

# $1 서비스. 운영 서버가 보관소에서 SVC_REF 를 받아 compose 이름(SVC_IMAGE)을 붙인다. 받은 이미지 번호가 SVC_DIGEST 와 다르면 멈춘다.
srv_pull_image() {
  if ! { printf '%s\n' "$SRV_TOKEN"; cat "$DEPLOY_ROOT/scripts/pull-pushed-image.sh"; } \
      | srv_run "IFS= read -r REG_TOKEN && export REG_TOKEN && bash -s -- $HOST_DIR $SVC_REF $SVC_DIGEST $SVC_IMAGE $REGISTRY_USER $BUILD_DISK_MAX_PCT $BUILD_DISK_IMAGE_TIMES"; then
    echo "[$SRV_NAME] $1 이미지를 받지 못해 배포를 멈춥니다. 컨테이너는 바꾸지 않았습니다."
    exit 1
  fi
}

# 배포가 healthy 로 끝난 뒤 59번에 이 이미지 이름의 최근 BUILD_KEEP 개만 남긴다. 운영 서버 컨테이너가 쓰는 이미지는 개수와 상관없이 남긴다.
# 정리는 배포의 일부가 아니다. 실패해도 배포는 끝난 것으로 둔다.
srv_prune_builder() {
  local used
  used=$(srv_run "docker ps -aq | xargs -r docker inspect --format '{{.Image}}'" | sort -u | tr '\n' ' ')
  if [ -z "${used// /}" ]; then
    echo "[$SRV_NAME] 운영 서버 컨테이너의 이미지 번호를 읽지 못해 59번 정리를 건너뜁니다"
    return 0
  fi
  bld_run "bash -s -- $BUILD_KEEP ${SVC_REF%:*} $used" < "$DEPLOY_ROOT/scripts/prune-builder-images.sh" \
    || echo "[$SRV_NAME] 59번의 ${SVC_REF%:*} 옛 이미지를 정리하지 못했습니다. 배포는 끝났습니다"
}

# $1 서비스. tts-sidecar(4.3GB)와 rag-pipeline(2.3GB, CR-240)은 처음에 모델을 받으므로 compose 의 start_period 에 맞춰 오래 기다린다.
# healthcheck 가 없는 서비스는 running 이면 된 것으로 본다.
srv_wait_healthy() {
  local seconds=180
  case "$1" in tts-sidecar|rag-pipeline) seconds=900 ;; esac
  if ! srv_run "for i in \$(seq 1 $seconds); do s=\$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}-nocheck{{end}}' \$(cd $HOST_DIR && docker compose ps -q $1) 2>/dev/null); case \"\$s\" in healthy|running-nocheck) exit 0 ;; esac; sleep 1; done; exit 1"; then
    echo "[$SRV_NAME] $1 이 ${seconds}초 안에 healthy 가 되지 않았습니다."
    srv_run "cd $HOST_DIR && docker compose logs --tail 80 $1" || true
    exit 1
  fi
  echo "[$SRV_NAME] $1 healthy"
}

# 지금 무엇이 도는지 서버에서 볼 수 있게 서비스별 커밋을 남긴다.
srv_record() {
  srv_run "echo '$RELEASE_STAMP $1 $SRV_SHA' >> $HOST_DIR/deploy-backup/deployed.log"
}

srv_service_of() {
  case "$1" in
    be) echo api ;;
    tts) echo tts-sidecar ;;
    sandbox) echo skill-sandbox ;;
    agent|agent-*) echo "aimbase-$1" ;;
    *) echo "$1" ;;
  esac
}

# $1 서비스. 같은 서버의 다른 서비스는 다시 만들지 않도록 --no-deps 로 그 서비스만 다시 만든다.
# 운영 3PL 서버처럼 다른 운영 컨테이너와 같이 쓰는 서버가 있어 이미지 빌드는 nice 로 낮춰 돌린다.
srv_deploy_service() {
  local svc=$1 base
  srv_check "$svc"
  srv_checkout
  srv_service_info "$svc"
  if [ -n "$BUILD_HOST" ]; then
    srv_load_token
    srv_assemble "$svc"
  else
    echo "[$SRV_NAME $svc] 빌드와 전송"
    srv_send_build "$svc" srv_run srv_send "$HOST" "$HOST_DIR"
  fi
  if [ "$svc" = api ]; then
    srv_send_files
  fi
  srv_sync_compose
  if [ "$svc" = api ] && [ -n "$BASE_SERVICES" ]; then
    echo "[$SRV_NAME $svc] $BASE_SERVICES"
    srv_run "cd $HOST_DIR && docker compose up -d $BASE_SERVICES"
    for base in $BASE_SERVICES; do
      srv_wait_healthy "$base"
    done
  fi
  srv_keep_image "$SVC_IMAGE" "$svc"
  if [ -n "$BUILD_HOST" ]; then
    echo "[$SRV_NAME $svc] 이미지 받기와 재시작"
    srv_pull_image "$svc"
  else
    echo "[$SRV_NAME $svc] 이미지 빌드와 재시작"
    srv_build_image "$svc" "$SVC_IMAGE"
  fi
  if declare -F server_before_up >/dev/null; then
    server_before_up "$svc"
  fi
  # --no-build: 조립 서버에서 받은 이미지가 없을 때 compose 가 운영 서버에서 조립하지 않게 한다.
  srv_run "cd $HOST_DIR && docker compose up -d --no-deps --no-build --force-recreate $svc"
  srv_wait_healthy "$svc"
  srv_record "$svc"
  if [ -n "$BUILD_HOST" ]; then
    srv_prune_builder
  fi
  SRV_DONE="$SRV_DONE $svc"
}

# compose 만 바뀐 때(CR-242 로그 상한처럼) 쓴다. 서버에 컨테이너가 있는 서비스만 다루고 없는 서비스를 새로 띄우지 않는다.
# 설정이 같은 컨테이너는 compose 가 그대로 둔다. 다시 만드는 컨테이너는 지금 latest 이미지로 뜬다.
srv_deploy_compose() {
  local services svc
  srv_check compose
  srv_checkout
  srv_sync_compose
  services=$(srv_run "cd $HOST_DIR && docker compose ps -a --services" | tr '\n' ' ')
  if [ -z "${services// /}" ]; then
    echo "[$SRV_NAME compose] 서버에 컨테이너가 없습니다. 서비스를 먼저 올리세요."
    exit 1
  fi
  echo "[$SRV_NAME compose] $services"
  srv_run "cd $HOST_DIR && docker compose up -d --no-build $services"
  for svc in $services; do
    srv_wait_healthy "$svc"
  done
  srv_record compose
  SRV_DONE="$SRV_DONE compose"
}

# 관리 화면. 컨테이너가 아니라 서버 nginx 가 FE_DIR 를 바로 읽는 정적 파일이다.
# 새 판은 옆 폴더(FE_DIR.new)에 다 받은 뒤 이름만 바꿔 넣어 반쯤 바뀐 화면이 보이지 않게 하고, 앞 판은 deploy-backup 에 둔다.
srv_deploy_fe() {
  local dir="$SRV_WORKTREE/frontend" built=0 backup="deploy-backup/frontend.$RELEASE_STAMP" keep_from
  if [ -z "$FE_DIR" ]; then
    echo "[$LABEL] 이 서버에는 관리 화면(FE_DIR)이 없습니다."
    exit 1
  fi
  srv_check fe
  srv_checkout
  echo "[$SRV_NAME fe] 빌드"
  # 화면 빌드 도구(tailwind)가 Node 20 이상을 요구한다. 맥 기본 node 가 그보다 낮을 수 있어 nvm 이 있으면 frontend/.nvmrc 판으로 빌드한다.
  (cd "$dir" \
    && { [ ! -s "$HOME/.nvm/nvm.sh" ] || { . "$HOME/.nvm/nvm.sh" && nvm use >/dev/null; }; } \
    && echo "[$SRV_NAME fe] node $(node -v)" \
    && npm ci --no-audit --no-fund && npm run build) || built=1
  # tsc -b 가 추적 파일 tsconfig.tsbuildinfo 를 고친다. 남겨 두면 다음 배포가 worktree 에 고친 파일이 있다며 멈추므로 커밋 것으로 되돌린다.
  git -C "$SRV_WORKTREE" checkout -q -- frontend
  if [ "$built" -ne 0 ] || [ ! -f "$dir/dist/index.html" ]; then
    echo "[$SRV_NAME fe] 빌드에 실패했습니다. 서버는 바꾸지 않았습니다."
    exit 1
  fi
  echo "[$SRV_NAME fe] 전송"
  srv_run "rm -rf $FE_DIR.new && mkdir -p $FE_DIR.new"
  srv_send -r "$dir/dist/." "$HOST:$FE_DIR.new/"
  # nginx 실행 계정이 읽을 수 있어야 한다.
  srv_run "chmod -R a+rX $FE_DIR.new && [ -f $FE_DIR.new/index.html ]"
  srv_run "set -e; cd $HOST_DIR && mkdir -p deploy-backup
    if [ -d $FE_DIR ]; then mv $FE_DIR $backup; fi
    mv $FE_DIR.new $FE_DIR"
  if srv_run "[ -d $HOST_DIR/$backup ]"; then
    echo "[$SRV_NAME] 되돌리기: cd $HOST_DIR && mv $FE_DIR deploy-backup/frontend.bad-$RELEASE_STAMP && mv $backup $FE_DIR"
  fi
  srv_record fe
  # 앞 판 사본은 이미지 pre- 태그와 같은 개수만 남긴다.
  keep_from=$((PRE_IMAGE_KEEP + 1))
  srv_run "cd $HOST_DIR/deploy-backup && ls -1d frontend.[0-9]* 2>/dev/null | sort -r | tail -n +$keep_from | xargs -r rm -rf --" \
    || echo "[$SRV_NAME] 옛 관리 화면 사본을 정리하지 못했습니다. 배포는 끝났습니다"
  echo "[$SRV_NAME fe] $FE_DIR 에 커밋 ${SRV_SHA:0:9} 판"
  SRV_DONE="$SRV_DONE fe"
}

# deploy.sh 가 release_match 로 서버를 찾은 뒤 부른다. && 로 이으면 함수 안에서 set -e 가 꺼지므로 한 줄씩 부른다.
release_run() {
  local part
  release_load "$SRV_NAME"
  case "$SRV_PART" in
    init)
      if ! declare -F server_init >/dev/null; then
        echo "[$LABEL] 이 서버에는 init 이 없습니다."
        exit 1
      fi
      server_init
      return 0
      ;;
    bootstrap)
      if [ -z "$SEND_FILES" ]; then
        echo "[$LABEL] 이 서버에는 서버에 둘 파일(SEND_FILES)이 없습니다."
        exit 1
      fi
      srv_check bootstrap
      srv_checkout
      srv_send_files
      echo "[$SRV_NAME] build/ 의 $SEND_FILES 를 커밋 ${SRV_SHA:0:9} 것으로 둠"
      return 0
      ;;
    compose)
      srv_deploy_compose
      echo "배포 완료: $LABEL $HOST$SRV_DONE"
      return 0
      ;;
  esac
  for part in ${SRV_PART:-$GROUP}; do
    case "$part" in
      fe) srv_deploy_fe ;;
      *) srv_deploy_service "$(srv_service_of "$part")" ;;
    esac
  done
  echo "배포 완료: $LABEL $HOST$SRV_DONE"
}
