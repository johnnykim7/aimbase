# 운영 3PL 서버(CR-162). 운영 3PL 컨테이너와 같은 서버라 그쪽 폴더와 compose 를 쓰지 않는다. 화면은 없다.
# deploy/release.sh 가 읽는다. 대상 이름은 chaws-be, chaws-agent, chaws-agent-wes-cs, chaws-agent-wes-assist,
# chaws-agent-3plgw, chaws-agent-bp-office, chaws-agent-vmr-ai-office, chaws-tts, chaws-rag-pipeline, chaws-bootstrap, chaws-compose, chaws-init 이고 chaws 만 주면 GROUP 을 차례로 올린다.

# 안내에 쓰는 서버 이름
LABEL="운영 3PL 서버"
# ssh 접속 계정과 주소, 열쇠 파일
HOST="ubuntu@3.39.94.112"
HOST_KEY="$HOME/.ssh/id_ed25519_therecommerce"
# 서버의 Aimbase 폴더
HOST_DIR="/home/ubuntu/aimbase"
# 저장소의 compose 파일. 서버에는 docker-compose.yml 로 둔다.
COMPOSE="docker-compose.chaws.yml"
# ./deploy.sh chaws 가 올리는 대상과 순서. bp-wes 실행기와 음성 생성기는 따로 올린다.
GROUP="be agent"
# api 를 올리기 전에 띄워 두는 서비스. 이미 떠 있으면 다시 만들지 않는다.
BASE_SERVICES="db redis"
# 실행기를 세우는 설치 스크립트와 그 재료. be 와 bootstrap 이 서버 build/ 에 둔다.
SEND_FILES="scripts/chaws-bootstrap.sh scripts/cli-token.py scripts/poomgo-change-repair.workflow.json"

# 이미지를 조립할 서버(CR-252). 이 서버에서는 조립하지 않고 59번에서 조립해 보관소에 올린 이미지를 받아 교체한다.
# 운영이 실행하는 이미지와 59번에 남은 이미지가 같은 지문이라, 이 서버가 멈추면 59번이 같은 이미지로 대신 띄운다(bp-infra CR-INFRA-015).
# 59번 개발기 폴더(/home/therecommerce/aimbase)와 다른 폴더에서 조립한다.
BUILD_HOST="therecommerce@59.8.160.12"
BUILD_HOST_KEY="$HOME/.ssh/id_ed25519"
BUILD_DIR="/home/therecommerce/aimbase-release/chaws"
# 59번에 남길 이미지 수(이미지 이름마다). 운영이 쓰는 것과 바로 앞 것이다.
BUILD_KEEP=2
# 보관소, 그 사용자, 이미지에 적을 출처
REGISTRY="ghcr.io/johnnykim7"
REGISTRY_USER="johnnykim7"
REGISTRY_SOURCE="https://github.com/johnnykim7/aimbase"

# 보관소 토큰(패키지 읽기, 쓰기)을 맥 키체인에서 꺼낸다. 넣는 법은 운용 가이드 § 2-23.
server_registry_token() {
  security find-generic-password -s aimbase-ghcr -a johnnykim7 -w
}

# $1 서비스. 서버 폴더에서 확인해 빠진 것이 있으면 배포 전에 멈춘다.
# 실행기 전용 키(AIMBASE_RUNNER_SERVER_MCP_API_KEY)는 테넌트를 만든 뒤 발급해 각 env 파일에 더한다(운용 가이드 § 2-10).
server_check() {
  local t
  srv_require "[ -f db.env ] && [ -f api.env ] && [ -f agent.env ] && docker network inspect aimbase-apps >/dev/null 2>&1" \
    "$HOST_DIR 에 db.env, api.env, agent.env 또는 망 aimbase-apps 가 없습니다. ./deploy.sh chaws-init 을 먼저 실행하세요."
  case "$1" in
    aimbase-agent)
      srv_require "grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent.env && grep -Eq '^AGENT_API_KEY=.+' agent.env" \
        "agent.env 에 bp_wms 실행기 전용 키가 없습니다. 운용 가이드 § 2-10 대로 발급해 넣은 뒤 다시 실행하세요."
      ;;
    aimbase-agent-3plgw)
      # CR-174 수리 실행기는 수리 결과를 GitHub 에 올리므로 GH_TOKEN 도 있어야 한다.
      srv_require "grep -Eq '^GH_TOKEN=.+' agent-3plgw.env" \
        "agent-3plgw.env 에 GH_TOKEN 이 없습니다. 운용 가이드 § 2-13 대로 넣은 뒤 다시 실행하세요."
      srv_require "grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent-3plgw.env && grep -Eq '^AGENT_API_KEY=.+' agent-3plgw.env" \
        "agent-3plgw.env 에 bp_3plgw 실행기 전용 키가 없습니다. 운용 가이드 § 2-13 대로 발급해 넣은 뒤 다시 실행하세요."
      ;;
    aimbase-agent-wes-cs|aimbase-agent-wes-assist)
      # 운영 3PL DB 를 읽는 bp-wes 실행기(CR-173 CS, CR-194 일반 화면). 키 파일 agent-<대상>.env 는 bootstrap tenant <대상> 이 만든다.
      t=${1#aimbase-agent-}
      srv_require "[ -d claude-accounts-$t ] && [ -d workspace-$t ]" \
        "claude-accounts-$t, workspace-$t 폴더가 없습니다. ./deploy.sh chaws-init 을 먼저 실행하세요."
      srv_require "docker network inspect bp-infra_default >/dev/null 2>&1" \
        "운영 3PL 망 bp-infra_default 가 없습니다. 실행기가 운영 3PL DB 에 닿지 못합니다."
      srv_require "grep -Eq '^AIMBASE_RUNNER_API_KEY=.+' agent-$t.env && grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent-$t.env && grep -Eq '^AGENT_API_KEY=.+' agent-$t.env" \
        "agent-$t.env 에 실행기 키가 없습니다. bootstrap admin $t, bootstrap tenant $t 를 먼저 실행하세요(운용 가이드 § 2-10)."
      srv_warn "grep -Eq '^PGPASSWORD=.+' agent-$t-db.env" \
        "agent-$t-db.env 에 ${t//-/_}_ai 비밀번호가 없습니다. 실행기는 뜨지만 조회가 운영 3PL DB 에 붙지 못합니다."
      ;;
    aimbase-agent-bp-office|aimbase-agent-vmr-ai-office)
      # CR-231 bp-office 실행기와 이름을 바꾼 CR-256 vmr-ai-office 실행기. DB 접속값은 소비앱이 작업마다 실어 보내므로 DB 비밀값 파일이 없다.
      t=${1#aimbase-agent-}
      srv_require "[ -d claude-accounts-$t ] && [ -d codex-accounts-$t ] && [ -d company-accounts-$t ] && [ -d workspace-$t ]" \
        "claude-accounts-$t, codex-accounts-$t, company-accounts-$t, workspace-$t 폴더가 없습니다. ./deploy.sh chaws-init 을 먼저 실행하세요. vmr-ai-office 는 bootstrap copy-accounts vmr-ai-office 가 옛 폴더를 복사합니다."
      srv_require "docker network inspect bp-infra_default >/dev/null 2>&1" \
        "운영 3PL 망 bp-infra_default 가 없습니다. 실행기가 소비앱 DB 에 닿지 못합니다."
      srv_require "grep -Eq '^AIMBASE_RUNNER_API_KEY=.+' agent-$t.env && grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent-$t.env && grep -Eq '^AGENT_API_KEY=.+' agent-$t.env" \
        "agent-$t.env 에 실행기 키가 없습니다. bootstrap admin $t, bootstrap tenant $t 를 먼저 실행하세요(운용 가이드 § 2-10). vmr-ai-office 는 bootstrap copy-accounts vmr-ai-office 가 옛 파일을 복사합니다."
      ;;
  esac
}

# $1 서비스. 이미지를 만든 뒤 컨테이너를 다시 만들기 전에 서버에서 할 일.
server_before_up() {
  case "$1" in
    rag-pipeline)
      # CR-240 문서 검색 서버의 DB 계정. db.env 와 같은 값을 사이드카가 읽는 이름(DB_USER, DB_PASSWORD)으로 둔다. 있으면 그대로 둔다.
      srv_run "cd $HOST_DIR && umask 077 && { [ -f rag.env ] || { . ./db.env && printf 'DB_USER=%s\nDB_PASSWORD=%s\n' \"\$POSTGRES_USER\" \"\$POSTGRES_PASSWORD\" > rag.env && echo '[chaws] rag.env 만듦'; }; }"
      ;;
  esac
}

# 처음 한 번. 비밀값은 서버에서 만들고 화면에 찍지 않는다. 이미 있는 파일은 그대로 둔다.
server_init() {
  echo "[chaws-init] 폴더, 비밀값 파일, 망"
  srv_run "set -e; umask 077; cd $HOST_DIR 2>/dev/null || { mkdir -p $HOST_DIR; cd $HOST_DIR; }
    mkdir -p build deploy-backup secrets
    if [ -f db.env ] && [ -f api.env ]; then echo '[chaws-init] db.env, api.env 있음. 그대로 둔다'
    elif [ -f db.env ] || [ -f api.env ]; then echo '[chaws-init] db.env 와 api.env 가운데 하나만 있습니다. DB 비밀번호가 어긋나니 손으로 맞추세요.'; exit 1
    else P=\$(openssl rand -hex 24)
      printf 'POSTGRES_USER=platform\nPOSTGRES_PASSWORD=%s\nPOSTGRES_DB=aimbase_master\n' \"\$P\" > db.env
      printf 'MASTER_DB_USERNAME=platform\nMASTER_DB_PASSWORD=%s\nTENANT_DB_USERNAME=platform\nTENANT_DB_PASSWORD=%s\nJWT_SECRET=%s\n' \"\$P\" \"\$P\" \"\$(openssl rand -hex 32)\" > api.env
      echo '[chaws-init] db.env, api.env 만듦'
    fi
    [ -f agent.env ] || { printf 'AIMBASE_RUNNER_API_KEY=%s\n' \"\$(openssl rand -hex 32)\" > agent.env; echo '[chaws-init] agent.env 만듦'; }
    docker network inspect aimbase-apps >/dev/null 2>&1 || docker network create aimbase-apps
    # 실행기 폴더는 실행 계정 999 소유라 한 번 만든 뒤에는 서버 계정이 그 아래에 폴더를 더하지 못한다. root 컨테이너 안에서 만든다.
    docker run --rm -v $HOST_DIR:/w --entrypoint sh pgvector/pgvector:pg16 -c 'umask 077; cd /w \
      && mkdir -p claude-accounts/work01 claude-accounts/work02 claude-accounts/work03 workspace aimbase-storage \
         claude-accounts-wes-cs/work01 claude-accounts-wes-cs/work02 workspace-wes-cs \
         claude-accounts-wes-assist/work01 claude-accounts-wes-assist/work02 claude-accounts-wes-assist/work03 workspace-wes-assist \
         claude-accounts-bp-office/work01 claude-accounts-bp-office/work02 claude-accounts-bp-office/work03 \
         codex-accounts-bp-office/bp-office company-accounts-bp-office/claude company-accounts-bp-office/codex workspace-bp-office \
      && chown -R 999 claude-accounts workspace aimbase-storage claude-accounts-wes-cs workspace-wes-cs claude-accounts-wes-assist workspace-wes-assist \
         claude-accounts-bp-office codex-accounts-bp-office company-accounts-bp-office workspace-bp-office'"
  echo "[chaws-init] 완료"
}
