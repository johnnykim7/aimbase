#!/bin/bash
# deploy.sh - FE + BE + RAG 통합 배포 스크립트 (CI/CD 도입 전 임시)
# 배포 디렉토리: /home/therecommerce/aimbase/
#   ├── platform-core.jar        (BE jar)
#   ├── docker-compose.yml       (prod compose)
#   ├── .env                     (서버에서 관리, 건드리지 않음)
#   ├── frontend/                (FE 정적 파일, 외부 nginx가 서빙)
#   └── python-sidecar/          (RAG 소스, 서버에서 이미지 빌드)
#
# 사용법: ./deploy.sh         (FE + BE + RAG 모두)
#         ./deploy.sh fe      (FE만)
#         ./deploy.sh be      (BE만 — jar 교체 + api 재기동)
#         ./deploy.sh rag     (RAG 소스 동기화 + 이미지 재빌드 + 재기동)
#         ./deploy.sh agent   (러너 1개 — aimbase-agent 만)
#         ./deploy.sh agents  (러너 전체, 아래 AGENT_SERVICES)
#         ./deploy.sh agent-wes-cs (bp-wes CS 실행기만. api 와 다른 러너는 다시 올리지 않는다)
#         ./deploy.sh agent-wes-assist (bp-wes 일반 화면 실행기만. 처음이면 폴더를 만든다. api 와 다른 러너는 다시 올리지 않는다)
#         ./deploy.sh mcp     (BE + 러너 전체 — MCP 프로토콜 변경 시 필수)
#         ./deploy.sh sandbox (스킬 실행 컨테이너 소스 동기화 + 이미지 재빌드 + 재기동)
#         ./deploy.sh tts     (같은 목소리 음성 생성기 소스 동기화 + 이미지 재빌드 + 재기동)
#
# 개발기 59 는 맥 작업 폴더(dev)를 빌드한다.
#
# 소비앱별 운영 서버는 ./deploy.sh <서버>-<대상> 으로 올린다. 서버는 deploy/servers/ 의 파일 하나가 하나다(chaws 운영 3PL, wjbid 우진비드 AWS, axopm AXOPM AWS).
# 운영 서버에는 origin/main 에 병합된 커밋만 올리고, 올릴 커밋은 <서버>_COMMIT 으로 준다.
#         CHAWS_COMMIT=origin/main ./deploy.sh chaws-be   (운영 3PL 서버의 api)
#         WJBID_COMMIT=origin/main ./deploy.sh wjbid      (우진비드 AWS 서버의 sandbox, be, agent 를 이 순서로)
# 대상 이름, 되돌리기, 새 서버 더하는 법은 deploy/release.sh 머리말에 있다.
#
# ⚠️ CR-124 이후: BE 와 러너는 MCP transport(Streamable HTTP)가 맞아야 도구 호출이 된다.
#    한쪽만 올리면 그 사이 BE↔agent 도구 호출이 실패하므로, MCP 관련 배포는
#    반드시 `./deploy.sh mcp` 로 BE + 러너 전체를 연속 배포할 것.
set -e

TARGET="${1:-all}"
SERVER="therecommerce@59.8.160.12"
SSH_KEY="$HOME/.ssh/id_ed25519"
REMOTE="/home/therecommerce/aimbase"

# ── 헬퍼 함수 ───────────────────────────────────────────
ssh_run() { ssh -i "$SSH_KEY" -o StrictHostKeyChecking=no -o IdentitiesOnly=yes "$SERVER" "$@"; }
scp_send() { scp -i "$SSH_KEY" -o StrictHostKeyChecking=no -o IdentitiesOnly=yes "$@"; }

deploy_fe() {
  echo "━━━ FE 빌드 ━━━"
  cd frontend
  npm run build
  cd ..

  echo "━━━ FE 배포 ━━━"
  ssh_run "mkdir -p $REMOTE/frontend"
  ssh_run "rm -rf $REMOTE/frontend/*"
  scp_send -r frontend/dist/. "$SERVER:$REMOTE/frontend/"
  echo "✅ FE 완료 → $REMOTE/frontend/"
}

deploy_be() {
  echo "━━━ BE 빌드 ━━━"
  cd backend
  ./gradlew platform-core:bootJar
  cd ..

  echo "━━━ BE 배포 & api 재빌드/재시작 ━━━"
  ssh_run "mkdir -p $REMOTE/backend/platform-core/build/libs $REMOTE/workspace $REMOTE/claude-accounts"
  FAT_JAR=$(find backend/platform-core/build/libs -name '*.jar' ! -name '*plain*')
  scp_send "$FAT_JAR" "$SERVER:$REMOTE/backend/platform-core/build/libs/platform-core.jar"
  scp_send backend/platform-core/Dockerfile "$SERVER:$REMOTE/backend/platform-core/Dockerfile"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"
  # 설치 스크립트와 워크플로우 정의는 서버 폴더에서 bash build/chaws-bootstrap.sh <단계> <대상> 으로 돌린다(CR-174)
  ssh_run "mkdir -p $REMOTE/build"
  scp_send scripts/chaws-bootstrap.sh "$SERVER:$REMOTE/build/chaws-bootstrap.sh"
  scp_send scripts/cli-token.py "$SERVER:$REMOTE/build/cli-token.py"
  scp_send scripts/poomgo-change-repair.workflow.json "$SERVER:$REMOTE/build/poomgo-change-repair.workflow.json"
  ssh_run "cd $REMOTE && docker compose build api && docker compose up -d --force-recreate api"
  echo "✅ BE 완료 → $REMOTE/backend/platform-core/build/libs/platform-core.jar"
}

deploy_rag() {
  echo "━━━ RAG 소스 동기화 ━━━"
  ssh_run "mkdir -p $REMOTE/python-sidecar"
  # 소스 파일만 전송 (data/log/tests 제외)
  scp_send python-sidecar/Dockerfile "$SERVER:$REMOTE/python-sidecar/"
  scp_send python-sidecar/pyproject.toml "$SERVER:$REMOTE/python-sidecar/"
  scp_send -r python-sidecar/src "$SERVER:$REMOTE/python-sidecar/"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"

  echo "━━━ RAG 이미지 빌드 & 재시작 ━━━"
  ssh_run "cd $REMOTE && docker compose up -d --build rag-pipeline"
  echo "✅ RAG 완료 → $REMOTE/python-sidecar/"
}

# CR-147: 스킬 스크립트 실행 컨테이너. 열쇠가 비면 컨테이너가 기동을 거부하므로 서버 .env 를 먼저 본다.
# api 가 실행 컨테이너 망에 붙는 것은 api 를 다시 만들 때다(./deploy.sh be).
deploy_sandbox() {
  echo "[sandbox] 소스 동기화"
  if ! ssh_run "grep -Eq '^SKILL_SANDBOX_API_KEY=.+' $REMOTE/.env"; then
    echo "서버 $REMOTE/.env 에 SKILL_SANDBOX_API_KEY 가 없습니다. 운용 가이드대로 넣은 뒤 다시 실행하세요."
    exit 1
  fi
  ssh_run "mkdir -p $REMOTE/skill-sandbox"
  scp_send skill-sandbox/Dockerfile skill-sandbox/server.py "$SERVER:$REMOTE/skill-sandbox/"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"

  echo "[sandbox] 이미지 빌드와 재시작"
  ssh_run "cd $REMOTE && docker compose up -d --build skill-sandbox"
  echo "[sandbox] 완료: $REMOTE/skill-sandbox/"
}

# CR-166: 같은 목소리 음성 생성기. 처음 기동 때 모델(4.3GB)을 볼륨에 받아 /health 가 200 이 되기까지 몇 분 걸린다.
# api 가 생성기 주소를 환경변수로 받는 것은 api 를 다시 만들 때다(./deploy.sh be).
deploy_tts() {
  echo "[tts] 소스 동기화"
  ssh_run "mkdir -p $REMOTE/tts-sidecar"
  scp_send tts-sidecar/Dockerfile tts-sidecar/.dockerignore tts-sidecar/requirements.txt tts-sidecar/server.py \
    "$SERVER:$REMOTE/tts-sidecar/"
  scp_send -r tts-sidecar/voices "$SERVER:$REMOTE/tts-sidecar/"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"

  echo "[tts] 이미지 빌드와 재시작"
  ssh_run "cd $REMOTE && docker compose up -d --build tts-sidecar"
  echo "[tts] 완료: $REMOTE/tts-sidecar/"
}

# CR-210: Codex 계정 폴더가 서버에 없으면 docker 가 root 소유로 만들어 실행기 사용자가 로그인 파일을 쓰지 못한다.
# 실행기를 다시 만들기 전에 컨테이너 안에서 실행기 사용자 소유로 맞춘다. 이미 맞으면 바뀌는 것이 없다.
CODEX_ACCOUNTS_OWNER="docker compose run --rm --no-deps --user 0 --entrypoint sh"
CODEX_ACCOUNTS_CHOWN="chown appuser:appuser /home/appuser/.codex-accounts"

deploy_agent() {
  echo "━━━ Agent(Runner) 빌드 ━━━"
  cd backend
  ./gradlew aimbase-agent:bootJar
  cd ..

  echo "━━━ Agent 배포 & 재빌드/재시작 ━━━"
  ssh_run "mkdir -p $REMOTE/backend/aimbase-agent/build/libs"
  AGENT_JAR=$(find backend/aimbase-agent/build/libs -name '*.jar' ! -name '*plain*')
  scp_send "$AGENT_JAR" "$SERVER:$REMOTE/backend/aimbase-agent/build/libs/$(basename "$AGENT_JAR")"
  scp_send backend/aimbase-agent/Dockerfile "$SERVER:$REMOTE/backend/aimbase-agent/Dockerfile"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"
  ssh_run "cd $REMOTE && docker compose build aimbase-agent"
  ssh_run "cd $REMOTE && $CODEX_ACCOUNTS_OWNER aimbase-agent -c '$CODEX_ACCOUNTS_CHOWN'"
  ssh_run "cd $REMOTE && docker compose up -d --force-recreate aimbase-agent"
  echo "✅ Agent 완료 → $REMOTE/backend/aimbase-agent/build/libs/"
}

# 운영 러너 전체 — docker-compose.prod.yml 의 aimbase-agent* 서비스 목록과 일치해야 한다.
AGENT_SERVICES="aimbase-agent aimbase-agent-axopm aimbase-agent-workmap aimbase-agent-wes aimbase-agent-wes-cs aimbase-agent-wes-assist aimbase-agent-lexflow aimbase-agent-bp-office aimbase-agent-vmr-ai-office aimbase-agent-3plgw"

deploy_agents() {
  echo "━━━ Agent(Runner) 빌드 ━━━"
  cd backend
  ./gradlew aimbase-agent:bootJar
  cd ..

  echo "━━━ Agent jar/Dockerfile 전송 ━━━"
  ssh_run "mkdir -p $REMOTE/backend/aimbase-agent/build/libs"
  AGENT_JAR=$(find backend/aimbase-agent/build/libs -name '*.jar' ! -name '*plain*')
  scp_send "$AGENT_JAR" "$SERVER:$REMOTE/backend/aimbase-agent/build/libs/$(basename "$AGENT_JAR")"
  scp_send backend/aimbase-agent/Dockerfile "$SERVER:$REMOTE/backend/aimbase-agent/Dockerfile"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"

  # 러너마다 이미지가 별도로 명명된다 — compose 에 image: 미지정이라 서비스명 기반으로
  # aimbase-aimbase-agent / -wes / -workmap / -axopm 4개가 각각 만들어진다.
  # 따라서 build 를 서비스별로 전부 돌려야 한다. 1개만 빌드하면 나머지는 옛 이미지로
  # 재기동되어 새 jar 가 반영되지 않는다(CR-124 transport 불일치가 이 경로로 발생).
  echo "━━━ 러너 전체 재빌드/재기동: $AGENT_SERVICES ━━━"
  ssh_run "cd $REMOTE && docker compose build $AGENT_SERVICES"
  ssh_run "cd $REMOTE && $CODEX_ACCOUNTS_OWNER aimbase-agent -c '$CODEX_ACCOUNTS_CHOWN'"
  # CR-217 bp-office 실행기의 회사 계정 폴더를 agents 로 처음 올려도 실행 계정 소유가 되게 한다.
  ssh_run "cd $REMOTE && docker compose run --rm --no-deps --user 0 --entrypoint sh aimbase-agent-bp-office -c '$BP_OFFICE_DIRS'"
  ssh_run "cd $REMOTE && docker compose run --rm --no-deps --user 0 --entrypoint sh aimbase-agent-vmr-ai-office -c '$VMR_AI_OFFICE_DIRS'"
  ssh_run "cd $REMOTE && docker compose up -d --force-recreate $AGENT_SERVICES"
  echo "✅ Agent 전체 완료 → $AGENT_SERVICES"
}

# 실행기 하나만 새 jar 로 다시 올린다(CR-173 CS 실행기, CR-194 일반 화면 실행기). api 와 다른 러너는 건드리지 않는다.
# --no-deps 를 빼면 depends_on 의 api 까지 다시 만들 수 있다. 다른 러너에도 같은 jar 를 실으려면 agents 로 올린다.
deploy_agent_only() {
  local svc="$1"
  echo "[$svc] 실행기 jar 빌드"
  cd backend
  ./gradlew aimbase-agent:bootJar
  cd ..

  echo "[$svc] jar, Dockerfile, compose 전송"
  ssh_run "mkdir -p $REMOTE/backend/aimbase-agent/build/libs"
  AGENT_JAR=$(find backend/aimbase-agent/build/libs -name '*.jar' ! -name '*plain*')
  scp_send "$AGENT_JAR" "$SERVER:$REMOTE/backend/aimbase-agent/build/libs/$(basename "$AGENT_JAR")"
  scp_send backend/aimbase-agent/Dockerfile "$SERVER:$REMOTE/backend/aimbase-agent/Dockerfile"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"
  ssh_run "cd $REMOTE && docker compose build $svc"
  # 처음 올릴 때 붙일 폴더가 없으면 docker 가 root 소유로 만들어 실행기가 쓰지 못한다. 실행 계정 소유로 먼저 맞춘다.
  if [ -n "${2:-}" ]; then
    ssh_run "cd $REMOTE && docker compose run --rm --no-deps --user 0 --entrypoint sh $svc -c '$2'"
  fi
  ssh_run "cd $REMOTE && docker compose up -d --no-deps --force-recreate $svc"
  echo "[$svc] 완료"
}

# CR-194 일반 화면 실행기의 계정 폴더 work01 과 작업 폴더. 계정 폴더는 로그인 파일이 있어 실행 계정만 연다.
WES_ASSIST_DIRS='mkdir -p /home/appuser/.claude-accounts/work01 /home/appuser/.claude-accounts/work02 /home/appuser/.claude-accounts/work03 /data/workspace-wes-assist && chown -R appuser:appuser /home/appuser/.claude-accounts /data/workspace-wes-assist && chmod 700 /home/appuser/.claude-accounts'

# CR-212 bp-office 실행기의 Codex 계정 폴더 bp-office. 입찰대행 실행기와 같은 폴더를 달고, 입찰대행 계정 폴더는 건드리지 않는다.
# CR-217 회사 계정 폴더 기준 claude, codex. 회사 폴더는 실행기가 700 으로 만든다.
BP_OFFICE_DIRS='mkdir -p /home/appuser/.codex-accounts/bp-office /home/appuser/.company-accounts/claude /home/appuser/.company-accounts/codex && chown appuser:appuser /home/appuser/.codex-accounts /home/appuser/.codex-accounts/bp-office /home/appuser/.company-accounts /home/appuser/.company-accounts/claude /home/appuser/.company-accounts/codex && chmod 700 /home/appuser/.codex-accounts/bp-office /home/appuser/.company-accounts'
# CR-256 vmr-ai-office 실행기. 폴더 구성은 같고 Codex 계정 폴더 이름만 vmr-ai-office 다.
VMR_AI_OFFICE_DIRS="${BP_OFFICE_DIRS//bp-office/vmr-ai-office}"

# CR-174 품고 수리 실행기만 다시 올린다(GitHub 토큰, env 를 바꿨을 때). api 와 다른 실행기는 건드리지 않는다.
# 실행기 jar 가 바뀌었으면 agents 로 전체를 올린다(한 서비스만 빌드하면 나머지는 옛 이미지로 남는다).
deploy_agent_3plgw() {
  if ! ssh_run "grep -Eq '^GH_TOKEN=.+' $REMOTE/.env.runner-3plgw && grep -Eq '^BP_3PLGW_SERVER_MCP_API_KEY=.+' $REMOTE/.env"; then
    echo "59 $REMOTE/.env.runner-3plgw 에 GH_TOKEN 이 없거나 .env 에 BP_3PLGW_SERVER_MCP_API_KEY 가 없습니다. 운용 가이드 § 2-13 대로 넣은 뒤 다시 실행하세요."
    exit 1
  fi
  echo "━━━ Agent(Runner) 빌드 ━━━"
  cd backend
  ./gradlew aimbase-agent:bootJar
  cd ..
  ssh_run "mkdir -p $REMOTE/backend/aimbase-agent/build/libs"
  AGENT_JAR=$(find backend/aimbase-agent/build/libs -name '*.jar' ! -name '*plain*')
  scp_send "$AGENT_JAR" "$SERVER:$REMOTE/backend/aimbase-agent/build/libs/$(basename "$AGENT_JAR")"
  scp_send backend/aimbase-agent/Dockerfile "$SERVER:$REMOTE/backend/aimbase-agent/Dockerfile"
  scp_send docker-compose.prod.yml "$SERVER:$REMOTE/docker-compose.yml"
  ssh_run "cd $REMOTE && docker compose build aimbase-agent-3plgw && docker compose up -d --no-deps --force-recreate aimbase-agent-3plgw"
  echo "✅ Agent 3plgw 완료 → aimbase-agent-3plgw"
}

# CR-124: MCP transport 변경은 BE 와 러너가 함께 올라가야 한다.
# 순서 = BE 먼저(서버가 새 엔드포인트를 열어둔 뒤 러너가 붙도록).
deploy_mcp() {
  echo "════ MCP 동시 배포: BE + 러너 전체 ════"
  deploy_be
  deploy_agents
  echo "════ 완료 — /mcp Streamable 엔드포인트로 BE·러너 정렬됨 ════"
}

# 소비앱별 운영 서버. 배포 순서는 deploy/release.sh, 서버마다 다른 값은 deploy/servers/<서버>.sh 에 있다.
DEPLOY_ROOT="$(cd "$(dirname "$0")" && pwd)"
. "$DEPLOY_ROOT/deploy/release.sh"
if release_match "$TARGET"; then
  release_run
  exit 0
fi

case "$TARGET" in
  fe)    deploy_fe ;;
  be)    deploy_be ;;
  rag)   deploy_rag ;;
  agent)  deploy_agent ;;
  agent-wes-cs) deploy_agent_only aimbase-agent-wes-cs ;;
  agent-wes-assist) deploy_agent_only aimbase-agent-wes-assist "$WES_ASSIST_DIRS" ;;
  agent-bp-office) deploy_agent_only aimbase-agent-bp-office "$BP_OFFICE_DIRS" ;;
  agent-vmr-ai-office) deploy_agent_only aimbase-agent-vmr-ai-office "$VMR_AI_OFFICE_DIRS" ;;
  agents) deploy_agents ;;
  agent-3plgw) deploy_agent_3plgw ;;
  mcp)    deploy_mcp ;;
  sandbox) deploy_sandbox ;;
  tts)    deploy_tts ;;
  all)   deploy_fe && deploy_rag && deploy_be ;;
  *)     echo "사용법: ./deploy.sh [fe|be|rag|agent|agent-wes-cs|agent-wes-assist|agent-bp-office|agent-vmr-ai-office|agents|agent-3plgw|mcp|sandbox|tts|all] 또는 <서버>-<대상> (서버: $(release_server_list))"; exit 1 ;;
esac

echo ""
echo "✅ 배포 완료 → http://59.8.160.12:3200"
