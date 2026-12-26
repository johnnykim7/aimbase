# AXOPM AWS 서버(CR-221). AXOPM 앱과 같은 서버이고 DB(pgvector)와 Redis 는 AXOPM 이 띄운 /opt/axopm/infra 의 것을 같이 쓴다.
# 스킬 실행 컨테이너는 없다. 관리 화면은 정적 파일이고 서버 nginx(aimbase.axopm.com, 사무실 IP 만)가 연다(CR-224).
# 값의 뜻은 deploy/servers/chaws.sh 를 본다.
# 대상 이름은 axopm-init, axopm-rag-pipeline, axopm-be, axopm-agent, axopm-agent-axflow-dev, axopm-fe, axopm-bootstrap, axopm-compose 이고 axopm 만 주면 GROUP 을 차례로 올린다.
# 테넌트 자료는 scripts/axopm-tenant-copy.sh 가 59 에서 옮긴다. 처음 세우는 순서는 운용 가이드 § 2-25 에 있다.

LABEL="AXOPM AWS 서버"
HOST="ubuntu@13.125.153.225"
HOST_KEY="$HOME/.ssh/axopm-prod.pem"
HOST_DIR="/opt/axopm/aimbase"
COMPOSE="docker-compose.axopm.yml"
GROUP="rag-pipeline be agent agent-axflow-dev fe"
# 관리 화면 폴더. 서버 nginx 의 root 와 같아야 한다.
FE_DIR="/opt/axopm/aimbase/frontend"
# api 는 기동 때 한 번만 문서 해석기의 도구 목록을 받아 두므로 해석기가 먼저 떠 있어야 한다.
BASE_SERVICES="rag-pipeline"
# 실행기 계정에 1년 토큰을 넣는 token 단계(chaws-bootstrap.sh)와 그 재료.
SEND_FILES="scripts/chaws-bootstrap.sh scripts/cli-token.py"
# AXOPM 쪽 DB 와 Redis 의 compose. DB 비밀번호는 이 폴더의 .env 에 있다.
AXOPM_INFRA_DIR="/opt/axopm/infra"

server_check() {
  srv_require "[ -f api.env ] && [ -f rag.env ] && [ -f agent.env ]" \
    "$HOST_DIR 에 api.env, rag.env, agent.env 가 없습니다. ./deploy.sh axopm-init 을 먼저 실행하세요."
  srv_require "docker compose -f $AXOPM_INFRA_DIR/docker-compose.yml ps --status running postgres redis | grep -q postgres" \
    "$AXOPM_INFRA_DIR 의 postgres 가 떠 있지 않습니다. AXOPM 쪽 DB 를 먼저 띄워야 합니다."
  case "$1" in
    aimbase-agent)
      srv_require "grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent.env && grep -Eq '^AGENT_API_KEY=.+' agent.env" \
        "agent.env 에 axopm_companyA 실행기 전용 키가 없습니다. scripts/axopm-tenant-copy.sh 가 테넌트를 옮기며 발급합니다(운용 가이드 § 2-25)."
      ;;
    aimbase-agent-axflow-dev)
      srv_require "[ -d claude-accounts-axflow-dev ] && [ -d workspace-axflow-dev ]" \
        "claude-accounts-axflow-dev, workspace-axflow-dev 폴더가 없습니다. ./deploy.sh axopm-init 을 먼저 실행하세요."
      srv_require "grep -Eq '^AIMBASE_RUNNER_API_KEY=.+' agent-axflow-dev.env && grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent-axflow-dev.env && grep -Eq '^AGENT_API_KEY=.+' agent-axflow-dev.env" \
        "agent-axflow-dev.env 에 실행기 키가 없습니다. axflow_dev 테넌트의 실행기 전용 키를 발급해 넣은 뒤 다시 실행하세요(CR-264)."
      ;;
  esac
}

# 처음 한 번. 비밀값은 서버에서 만들고 화면에 찍지 않는다. 이미 있는 파일은 그대로 둔다.
# DB 비밀번호는 AXOPM 쪽 infra/.env 의 POSTGRES_PASSWORD 를 읽어 api.env, rag.env 에 적는다.
server_init() {
  echo "[axopm-init] 폴더, 비밀값 파일"
  srv_run "set -e; umask 077; cd $HOST_DIR
    mkdir -p build deploy-backup secrets
    P=\$(grep -E '^POSTGRES_PASSWORD=' $AXOPM_INFRA_DIR/.env | head -1 | cut -d= -f2-)
    [ -n \"\$P\" ] || { echo '[axopm-init] $AXOPM_INFRA_DIR/.env 에 POSTGRES_PASSWORD 가 없습니다'; exit 1; }
    if [ -f api.env ] && [ -f rag.env ]; then echo '[axopm-init] api.env, rag.env 있음. 그대로 둔다'
    elif [ -f api.env ] || [ -f rag.env ]; then echo '[axopm-init] api.env 와 rag.env 가운데 하나만 있습니다. 서명키가 어긋나니 손으로 맞추세요.'; exit 1
    else J=\$(openssl rand -hex 32)
      # OPENAI_API_KEY 는 false 여야 임베딩 빈이 만들어지지 않는다. 비어 있으면 대화마다 OpenAI 401 이 난다.
      printf 'MASTER_DB_USERNAME=platform\nMASTER_DB_PASSWORD=%s\nTENANT_DB_USERNAME=platform\nTENANT_DB_PASSWORD=%s\nJWT_SECRET=%s\nOPENAI_API_KEY=false\n' \"\$P\" \"\$P\" \"\$J\" > api.env
      printf 'DB_PASSWORD=%s\nJWT_SECRET=%s\n' \"\$P\" \"\$J\" > rag.env
      echo '[axopm-init] api.env, rag.env 만듦'
    fi
    [ -f agent.env ] || { printf 'AIMBASE_RUNNER_API_KEY=%s\n' \"\$(openssl rand -hex 32)\" > agent.env; echo '[axopm-init] agent.env 만듦'; }
    [ -f agent-axflow-dev.env ] || { printf 'AIMBASE_RUNNER_API_KEY=%s\n' \"\$(openssl rand -hex 32)\" > agent-axflow-dev.env; echo '[axopm-init] agent-axflow-dev.env 만듦'; }
    # 실행기와 api 는 실행 계정 999 로 돈다. 서버 계정으로 만들면 999 가 쓰지 못하므로 root 컨테이너 안에서 만든다.
    docker run --rm -v $HOST_DIR:/w --entrypoint sh pgvector/pgvector:0.8.0-pg16 -c 'umask 077; cd /w \
      && mkdir -p claude-accounts workspace aimbase-storage claude-accounts-axflow-dev workspace-axflow-dev \
      && chown -R 999 claude-accounts workspace aimbase-storage claude-accounts-axflow-dev workspace-axflow-dev'"
  echo "[axopm-init] 완료"
}
