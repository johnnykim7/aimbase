#!/bin/bash
# 운영 chaws 회사용 Aimbase 를 처음 세운 뒤 한 번씩 하는 일(CR-162, CR-173, CR-174, 운용 가이드 § 2-10, § 2-13).
# ./deploy.sh chaws-be, chaws-agent-wes-cs 가 서버 build/ 에 올리고, 서버 폴더(/home/ubuntu/aimbase)에서 돌린다.
#   ssh chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh <단계> [대상]'
# 대상은 실행기 하나와 그 테넌트다. 주지 않으면 wms 다.
#   wms     테넌트 bp_wms, 실행기 aimbase-agent(cli-runner-bp-wms), 비밀값 agent.env, 소비앱 키 secrets/bp-wms-api-key
#   wes-cs  테넌트 bp_wes, 실행기 aimbase-agent-wes-cs(cli-runner-bp-wes-cs), 비밀값 agent-wes-cs.env,
#           소비앱 키 secrets/bp-wes-api-key. CS 상세 AI 대화(위젯)용 연결 -001 을 더 둔다
#   wes-assist  테넌트 bp_wes, 실행기 aimbase-agent-wes-assist(cli-runner-bp-wes-assist), 비밀값 agent-wes-assist.env.
#           BO2 일반 화면 AI 대화(위젯). 위젯이 계정 묶음을 받으므로 CS 와 같이 계정별 연결과 묶음을 둔다(CR-194 3.9)
#   3plgw   테넌트 bp_3plgw, 실행기 aimbase-agent-3plgw(cli-runner-bp-3plgw), 비밀값 agent-3plgw.env,
#           소비앱 키 secrets/bp-3plgw-api-key. 품고 변경 수리(CR-174). HTTP 연결은 http 단계
#   bp-office  테넌트 bp_office, 실행기 aimbase-agent-bp-office(cli-runner-bp-office), 비밀값 agent-bp-office.env,
#           소비앱 키 secrets/bp-office-api-key(CR-231). Claude 계정 묶음 -rr 과 연결 -001, Codex 연결 묶음 -codex
#   vmr-ai-office  bp-office 의 새 이름(CR-256). 테넌트 bp_office, 소비앱 키와 회사 준비 키(secrets/bp-office-*)는 그대로 쓰고
#           실행기 aimbase-agent-vmr-ai-office(cli-runner-vmr-ai-office), 비밀값 agent-vmr-ai-office.env, Codex 계정 폴더 vmr-ai-office,
#           연결과 묶음 이름만 vmr-ai-office 로 바꾼다. 옛 대상 bp-office 는 옛 연결을 지울 때까지 둔다
# 59 도 같은 스크립트로 세운다. ./deploy.sh be 가 build/ 에 올리고 서버 폴더(/home/therecommerce/aimbase)에서 돌린다.
# 비밀값 파일 배치가 다르다. chaws 는 api.env, agent*.env 로 나뉘고 59 는 compose 가 읽는 .env 하나와 실행기별
# .env.runner-* 다. api.env 가 있으면 chaws 배치로 본다.
# 비밀값은 secrets/ 와 실행기 비밀값 파일에만 쓰고 화면과 명령 인자에 싣지 않는다. 이미 된 일은 건너뛴다.
#   admin        첫 관리자(tenant_admins)와 CLI 허용 테넌트에 대상 테넌트
#   tenant       대상 테넌트와 DB, 실행기 호출 키와 실행기 전용 키(실행기 비밀값 파일), 소비앱 키
#   connections  계정마다 연결 하나와 ROUND_ROBIN 묶음. 계정은 실행기의 claude-accounts 아래 1년 토큰 파일
#                (oauth-token.json)이나 API 키 파일(api-key.json, CR-237)이 있는 폴더다. 계정을 더한 뒤 다시 돌리면
#                연결을 더하고 묶음 구성원을 맞춘다. ACCOUNTS="work01 work02" 처럼 주면 그 목록을 쓴다.
#                위젯 연결(-001)의 계정은 WIDGET_ACCOUNT, 주지 않으면 목록에 work01 이 있으면 work01, 없으면 첫 계정
#                Codex 를 쓰는 대상(bp-office)은 Codex 로그인이 있으면 Codex 연결과 PRIORITY 묶음도 만든다
#   widget       위젯 허용 주소(widget.allowed-origins)에 대상의 화면 주소. WIDGET_ORIGIN 으로 바꿀 수 있다
#   http         (3plgw) HTTP 연결 bp-3plgw, github-bp-3plgw. 3PLGW 주소는 TPLGW_BASE_URL 로 준다
#   workflow     워크플로우 정의(표준 입력)를 등록한다. wms 는 단계 opinion, compose 의 연결을 work01 로 바꾼다.
#                3plgw 는 표준 입력이 없으면 build/poomgo-change-repair.workflow.json 을 쓴다
#   prompt       연결 묶음(셋째 인자)의 연결마다 연결 안내문을 표준 입력의 글로 바꾼다. 다른 설정은 그대로 둔다.
#                소비앱이 안내문을 보내지 않고 연결의 안내문을 쓰는 기능용이다(bp-wms 재배치 계획)
#   conference   (bp-office, vmr-ai-office) AI 역할 회의(CR-247, CR-251). 토큰을 넣은 계정마다 <이름>-conference-<계정> 과
#                묶음 <이름>-conference-rr. 계정을 더하면 다시 돌린다. 대상 bp-office 는 조회 위임 연결 bp-office-conference-api 도
#                만들고 주소는 연결 bp-office-api 의 것을 쓴다. vmr-ai-office 의 회의 조회 연결 vmr-office-conference-api 는
#                부메랑 오피스 쪽이 만든다(CR-256)
#   assistant    (bp-office, vmr-ai-office) 첫 회사의 AI 도우미(CR-256). 조회 위임 연결 <이름>-api(주소 OFFICE_API_URL,
#                기본 http://<이름>-api:8224), 계정마다 <이름>-ai-assistant-<계정> 과 묶음 -rr, 단독 연결 <이름>-ai-assistant
#                (계정 ASSISTANT_ACCOUNT, 기본 WIDGET_ACCOUNT). 안내문은 소비앱의 ai-assistant-instructions.md 를 표준 입력으로 준다
#   copy-accounts  (vmr-ai-office) 옛 실행기 aimbase-agent-bp-office 의 계정 폴더를 새 실행기 폴더로 복사한다(CR-256).
#                chaws 는 Claude, Codex, 회사 계정 폴더와 비밀값 파일, 59 는 Codex 계정 폴더 하나다(나머지는 두 실행기가 같이 붙인다).
#                받는 폴더에 파일이 있으면 건너뛴다. 새 실행기를 올리기 전에 친다
#   voice        (bp-office, vmr-ai-office) 맥 받아쓰기와 음성 합성 연결 stt-local-mac-001, tts-local-mac-001(CR-247). 표준 입력으로
#                {"stt": {"base_url", "api_key", "tls_cert_sha256"}, "tts": {같음}} 을 받는다. 열쇠가 들어 있어 파일로 두지 않는다
#   prepare      (bp-office, vmr-ai-office) 새 회사 등록 준비(CR-217): 회사 준비 키 secrets/bp-office-prepare-key, 공용 실행기 지정,
#                CLI 허용 테넌트를 전체(*)로. 회사마다 테넌트가 늘어 하나씩 적지 않는다
#   smoke       소비앱이 부르는 길로 한 번 불러 본다. work01 토큰을 넣은 뒤에 한다. 3plgw 는 등록 상태와 실행기 도구를 본다
#   codex-login  (bp-office, vmr-ai-office) Codex 계정 폴더에 ChatGPT 구독 계정으로 로그인한다. 사람이 ssh -t 로 치고 찍힌 주소와 코드를 브라우저에 넣는다
#   api-key      설치 설정의 Claude API 키(환경변수 CLAUDE_API_KEY)를 계정 폴더 API_KEY_ACCOUNT(기본 api)에 넣는다(CR-237).
#                구독 계정 로그인 없이 API 키만 있는 설치용이다. 실행기가 떠 있어야 한다. 값은 명령 인자로 주지 않는다
#                (set -a; . <설치 설정 파일>; set +a; bash build/chaws-bootstrap.sh api-key bp-office)
#   token        계정 하나에 1년 토큰(claude setup-token)을 넣는다(CR-196). 셋째 인자가 계정 폴더 이름이다.
#                사람이 ssh -t 로 친다. 실행기는 토큰 파일이 없거나 기한이 지난 계정으로 CLI 를 띄우지 않는다.
#                둘째 인자가 대상 이름이 아니면 실행기 compose 서비스 이름으로 본다(59 의 aimbase-agent-axopm 등)
set -euo pipefail
umask 077

STEP="${1:?단계를 주세요: admin | tenant | connections | widget | http | workflow | prompt | conference | assistant | copy-accounts | voice | prepare | smoke | codex-login | api-key | token}"
TARGET="${2:-wms}"
ACCOUNT="${3:-}"
PROMPT_GROUP="${3:-}"
# claude setup-token 토큰의 유효 기간. 토큰은 기한을 알려 주지 않아 넣은 날부터 세어 토큰 파일에 적는다.
TOKEN_DAYS="${TOKEN_DAYS:-365}"
TOKEN_PY="$(dirname "$0")/cli-token.py"
API="http://127.0.0.1:8280/api/v1"
ADMIN_EMAIL="platform-admin@aimbase.local"
ACCOUNTS="${ACCOUNTS:-}"
WIDGET_CONNECTION=""
# 계정 하나에 묶은 연결의 이름에 붙는 말. 위젯이 아닌 대상은 바꾼다.
WIDGET_NAME="위젯"
# Codex 연결(CR-210, CR-212). 대상이 CODEX_CONNECTION 을 정할 때만 만든다. 계정은 실행기의 .codex-accounts 아래 폴더다.
CODEX_CONNECTION=""
CODEX_MODEL="gpt-6-astra"
CODEX_ACCOUNT=""
# 연결 기본 모델과 위젯에서 고를 수 있는 모델(config.models, 「id=이름」 을 쉼표로). 대상이 정하지 않으면 지금 값이다.
MODEL="claude-sonnet-5-5"
MODELS=""
# 정의 파일에는 연결을 적지 않는다. 등록할 때 이 단계들(공백으로 나열)의 연결을 WORKFLOW_CONNECTION 으로 넣는다.
WORKFLOW_STEP_CONNECTION="opinion compose"
# 계정 하나에 1년 토큰을 넣는다(CR-196, 사용자 2026-11-16 06:01, 06:06). 실행기 컨테이너 안에서 cli-token.py 가
# setup-token 을 띄우고, 붙여 넣은 값을 계정 폴더의 oauth-token.json 으로 적은 뒤 실행기와 같은 인증으로 확인한다.
# 로그인 파일에 이미 1년 토큰이 있으면(CR-194 단계) 다시 받지 않고 옮길지 묻는다. 로그인 파일은 고치지 않는다.
# 토큰 값은 컨테이너 안의 화면 입력으로만 받는다. 이 스크립트, 명령 인자, 기록에는 지나가지 않는다.
step_token() {
  [ -n "$ACCOUNT" ] || { echo "계정을 주세요: token <대상 또는 실행기 서비스> <계정>"; exit 1; }
  [ -t 0 ] || { echo "[token] 사람이 ssh -t 로 칩니다. 토큰 값을 화면에서 받습니다"; exit 1; }
  [ -f "$TOKEN_PY" ] || { echo "[token] $TOKEN_PY 가 없습니다. deploy.sh 가 build/ 에 같이 올립니다"; exit 1; }
  echo "[token] 실행기 $AGENT_SERVICE 계정 $ACCOUNT"
  docker compose exec -e TOKEN_DAYS="$TOKEN_DAYS" "$AGENT_SERVICE" \
    python3 -c "$(cat "$TOKEN_PY")" "/home/appuser/.claude-accounts/$ACCOUNT"
}

case "$TARGET" in
  wms)
    TENANT="bp_wms"; APP="bp-wms"; LABEL="bp-wms"; TAG="CR-162"
    RUNNER="cli-runner-bp-wms"; AGENT_SERVICE="aimbase-agent"; AGENT_ENV="agent.env"
    TOOL_MODE="AIMBASE"; EXPOSED_TOOLS="get_current_time"
    WIDGET_ORIGIN="${WIDGET_ORIGIN:-}" ;;
  wes-cs)
    # 연결 설정은 59 의 cli-runner-bp-wes-cs-* 와 같다. CLI 가 bash 로 psql 을 불러 운영 3PL DB 를 읽는다.
    TENANT="bp_wes"; APP="bp-wes"; LABEL="bp-wes CS"; TAG="CR-173"
    RUNNER="cli-runner-bp-wes-cs"; AGENT_SERVICE="aimbase-agent-wes-cs"; AGENT_ENV="agent-wes-cs.env"
    TOOL_MODE="NATIVE"; EXPOSED_TOOLS="bash get_current_time"
    # CS 상세 위젯은 연결 하나로 간다(bp-wes WES_CS_AIMBASE_WIDGET_CONNECTION_ID). 위젯은 CR-194 부터 묶음 번호도 받는다.
    WIDGET_CONNECTION="$RUNNER-001"
    WIDGET_ORIGIN="${WIDGET_ORIGIN:-https://admin.banpoom.co.kr}" ;;
  wes-assist)
    # BO2 일반 화면 AI 대화(CR-194, CR-WES-372 계약 5절). CS 와 같은 틀에 조회 계정만 wes_assist_ai 다.
    # 시스템 지시 대체값을 두지 않는다. 두면 위젯이 보내는 화면 맥락이 모델에 닿지 않는다.
    TENANT="bp_wes"; APP="bp-wes"; LABEL="bp-wes 일반 화면"; TAG="CR-194"
    RUNNER="cli-runner-bp-wes-assist"; AGENT_SERVICE="aimbase-agent-wes-assist"; AGENT_ENV="agent-wes-assist.env"
    TOOL_MODE="NATIVE"; EXPOSED_TOOLS="bash get_current_time"
    # 대화창 모델 목록. 적은 순서가 화면 순서다. 실행기 CLI 를 2.1.325 로 고정한 뒤 넷을 둔다(CR-195).
    MODEL="claude-opus-5-5"
    MODELS="claude-opus-5-5=Opus 5.5,claude-fable-5-2=Fable 5.2,claude-sonnet-5-5=Sonnet 5.5,claude-haiku-5-5=Haiku 5.5"
    WIDGET_ORIGIN="${WIDGET_ORIGIN:-https://admin.banpoom.co.kr}" ;;
  3plgw)
    # 품고 변경 수리 실행기(CR-174). CLI 가 레포를 고치고 PR 을 만들므로 HYBRID. 워크플로우 정의는 연결을 바꾸지 않는다.
    TENANT="bp_3plgw"; APP="bp-3plgw"; LABEL="bp-3plgw"; TAG="CR-174"
    RUNNER="cli-runner-bp-3plgw"; AGENT_SERVICE="aimbase-agent-3plgw"; AGENT_ENV="agent-3plgw.env"
    TOOL_MODE="HYBRID"; EXPOSED_TOOLS="get_current_time"
    WORKFLOW_STEP_CONNECTION=""
    WIDGET_ORIGIN="${WIDGET_ORIGIN:-}" ;;
  bp-office)
    # bp-office 업무 AI(CR-231). 연결 설정은 59 의 cli-runner-bp-office-* 와 같다. CLI 가 bash 로 psql 을 불러
    # bp-office 가 작업마다 실어 보내는 역할별 읽기 계정으로 bp_office DB 를 읽는다. 노출 도구는 59 와 같이 두지 않는다.
    # 워크플로우 3개가 연결 -001 을 바로 쓴다(bp-office docs/자산/AI_워크플로우). 계정은 WIDGET_ACCOUNT 다.
    # 회사마다 세우는 설치 묶음(bp-office CR-066)도 이 대상으로 첫 준비를 한다. API 키만 있으면 api-key 단계 뒤 connections(CR-237).
    TENANT="bp_office"; APP="bp-office"; LABEL="bp-office"; TAG="CR-231"
    RUNNER="cli-runner-bp-office"; AGENT_SERVICE="aimbase-agent-bp-office"; AGENT_ENV="agent-bp-office.env"
    TOOL_MODE="NATIVE"; EXPOSED_TOOLS=""
    MODEL="claude-sonnet-5-5"
    WIDGET_CONNECTION="$RUNNER-001"; WIDGET_NAME="단독"
    CODEX_CONNECTION="$RUNNER-codex-001"; CODEX_ACCOUNT="bp-office"
    WORKFLOW_STEP_CONNECTION=""
    WIDGET_ORIGIN="${WIDGET_ORIGIN:-}"
    CONFERENCE_API="bp-office-conference-api" ;;
  vmr-ai-office)
    # bp-office 의 새 이름(CR-256, 사용자 2026-12-21 06:07). 하는 일과 연결 설정은 bp-office 와 같고 이름만 다르다.
    # 테넌트, 소비앱 키, 회사 준비 키는 바꾸지 않는다(APP 이 키 파일 이름을 정한다).
    TENANT="bp_office"; APP="bp-office"; LABEL="vmr-ai-office"; TAG="CR-256"
    RUNNER="cli-runner-vmr-ai-office"; AGENT_SERVICE="aimbase-agent-vmr-ai-office"; AGENT_ENV="agent-vmr-ai-office.env"
    OLD_LABEL="bp-office"; OLD_AGENT_SERVICE="aimbase-agent-bp-office"
    TOOL_MODE="NATIVE"; EXPOSED_TOOLS=""
    MODEL="claude-opus-5-5"
    WIDGET_CONNECTION="$RUNNER-001"; WIDGET_NAME="단독"
    CODEX_CONNECTION="$RUNNER-codex-001"; CODEX_ACCOUNT="vmr-ai-office"
    WORKFLOW_STEP_CONNECTION=""
    WIDGET_ORIGIN="${WIDGET_ORIGIN:-}"
    CONFERENCE_API="" ;;
  *)
    if [ "$STEP" = token ]; then AGENT_SERVICE="$TARGET"; step_token; exit 0; fi
    echo "대상: wms | wes-cs | wes-assist | 3plgw | bp-office | vmr-ai-office"; exit 1 ;;
esac
# 비밀값 배치. chaws 는 실행기마다 env 파일에 호출 키(AIMBASE_RUNNER_API_KEY)를 둔다.
# 59 는 compose 가 .env 의 RUNNER_API_KEY(실행기 공유)와 실행기 전용 키 변수를 실행기 환경에 넣는다(docker-compose.prod.yml).
if [ -f api.env ]; then
  LAYOUT=split; API_ENV=api.env; RUNNER_KEY_FILE="$AGENT_ENV"; RUNNER_KEY_VAR=AIMBASE_RUNNER_API_KEY
else
  LAYOUT=dotenv; API_ENV=.env; AGENT_ENV=".env.runner-$TARGET"; RUNNER_KEY_FILE=.env; RUNNER_KEY_VAR=RUNNER_API_KEY
  case "$TARGET" in wms) RUNNER_MCP_KEY_VAR=SERVER_MCP_API_KEY ;; 3plgw) RUNNER_MCP_KEY_VAR=BP_3PLGW_SERVER_MCP_API_KEY ;; vmr-ai-office) RUNNER_MCP_KEY_VAR=BP_OFFICE_SERVER_MCP_API_KEY ;; *) RUNNER_MCP_KEY_VAR="" ;; esac
fi
WIDGET_ACCOUNT="${WIDGET_ACCOUNT:-}"
APP_KEY_FILE="secrets/$APP-api-key"
GROUP="$RUNNER-rr"
WORKFLOW_CONNECTION="$RUNNER-work01"
HDR="secrets/.auth-header"
trap 'rm -f "$HDR" secrets/.app-header secrets/.prompt.txt' EXIT
mkdir -p secrets

envv() { grep -E "^$1=" "$API_ENV" | head -1 | cut -d= -f2-; }
if [ "$LAYOUT" = split ]; then
  sql() { docker compose exec -T db psql -U platform -d "$1" -v ON_ERROR_STOP=1 -tAq; }
else
  # 59 의 DB 는 호스트 PostgreSQL 이다. 접속값은 .env 의 DB_* 를 쓴다
  sql() { PGPASSWORD="$(envv DB_PASSWORD)" psql -h localhost -p "$(envv DB_PORT)" -U "$(envv DB_USER)" -d "$1" -v ON_ERROR_STOP=1 -tAq; }
fi

# 쉼표로 나열한 master 설정값에 값 하나를 더하고 결과를 찍는다. 이미 있거나 전체 허용(*)이면 그대로 둔다.
add_to_list() {
  { printf "\\\\set k '%s'\n\\\\set v '%s'\n\\\\set d '%s'\n\\\\set by '%s'\n" "$1" "$2" "$3" "$TAG"
    cat <<'SQL'
insert into global_config (config_key, config_value, description, updated_by) values (:'k', :'v', :'d', :'by')
on conflict (config_key) do update
  set config_value = case when btrim(global_config.config_value) = '' then excluded.config_value
                          else global_config.config_value || ',' || excluded.config_value end,
      updated_by = excluded.updated_by, updated_at = now()
  where btrim(global_config.config_value) <> '*'
    and not (excluded.config_value = any (string_to_array(replace(global_config.config_value, ' ', ''), ',')));
select config_value from global_config where config_key = :'k';
SQL
  } | sql aimbase_master
}

# 토큰은 머리 파일로만 curl 에 넘긴다(-H @파일).
login() {
  python3 - "$ADMIN_EMAIL" <<'PY' | curl -fsS -H 'Content-Type: application/json' -d @- "$API/auth/login" \
    | python3 -c 'import json,sys; print("Authorization: Bearer " + json.load(sys.stdin)["data"]["access_token"])' > "$HDR"
import json, sys
print(json.dumps({"email": sys.argv[1], "password": open("secrets/admin-password").read().strip()}))
PY
}

# 테넌트 API 는 그 테넌트로 들어간 토큰(CR-096)으로 부른다.
login_tenant() {
  login
  curl -fsS -X POST -H @"$HDR" "$API/platform/tenants/$TENANT/impersonate" \
    | python3 -c 'import json,sys; print("Authorization: Bearer " + json.load(sys.stdin)["data"]["access_token"])' > "$HDR.t"
  mv "$HDR.t" "$HDR"
}

# 응답 본문에는 연결의 실행기 호출 키가 실려 오므로 찍지 않는다. 실패면 message 만 찍는다.
call() {
  local code
  code=$(curl -sS -o secrets/.resp -w '%{http_code}' -H @"$HDR" -H 'Content-Type: application/json' -H "X-Tenant-Id: $TENANT" "$@")
  case "$code" in 2*) ;; *) python3 -c 'import json,sys; b=json.load(open("secrets/.resp")); print("  message:", b.get("message") or b.get("error"), file=sys.stderr)' 2>&1 >&2 || true ;; esac
  rm -f secrets/.resp
  echo "$code"
}
status() { curl -s -o /dev/null -w '%{http_code}' -H @"$HDR" -H "X-Tenant-Id: $TENANT" "$1"; }

step_admin() {
  [ -s secrets/admin-password ] || openssl rand -hex 16 > secrets/admin-password
  if [ "$(echo "select count(*) from tenant_admins where email = '$ADMIN_EMAIL';" | sql aimbase_master)" = 0 ]; then
    echo "create extension if not exists pgcrypto;" | sql postgres
    H=$({ printf "\\\\set pw '%s'\n" "$(cat secrets/admin-password)"; echo "select crypt(:'pw', gen_salt('bf', 10));"; } | sql postgres)
    printf "insert into tenant_admins (email, password_hash, display_name, role) values ('%s', '%s', 'platform admin', 'super_admin');\n" "$ADMIN_EMAIL" "$H" | sql aimbase_master
    echo "[admin] 첫 관리자 $ADMIN_EMAIL 만듦. 비밀번호는 secrets/admin-password"
  else
    echo "[admin] 첫 관리자 있음"
  fi
  echo "[admin] CLI 허용 테넌트: $(add_to_list llm.anthropic-cli.enabled-tenants "$TENANT" 'CLI 연결을 쓰는 테넌트(BIZ-099, CR-162)')"
  login
  echo "[admin] 관리자 로그인 됨"
}

# 발급 응답에서 키만 꺼내 파일에 쓴다.
issue_key() {
  python3 - "$1" "$TENANT" <<'PY' | curl -fsS -H @"$HDR" -H 'Content-Type: application/json' -d @- "$API/platform/api-keys" \
    | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["apiKey"])'
import json, sys
print(json.dumps({"name": sys.argv[1], "domainApp": sys.argv[2], "tenantId": sys.argv[2]}))
PY
}

step_tenant() {
  login
  if [ "$(status "$API/platform/tenants/$TENANT")" = 200 ]; then
    echo "[tenant] 테넌트 $TENANT 있음"
  else
    [ -s "secrets/$TENANT-admin-password" ] || openssl rand -hex 16 > "secrets/$TENANT-admin-password"
    code=$(python3 - "$TENANT" "$APP" <<'PY' | call -X POST -d @- "$API/platform/tenants"
import json, sys
t, app = sys.argv[1:3]
print(json.dumps({"tenantId": t, "name": app, "adminEmail": f"{app}-admin@aimbase.local",
                  "initialAdminPassword": open(f"secrets/{t}-admin-password").read().strip(), "domainApp": t}))
PY
)
    echo "[tenant] 테넌트 $TENANT 만들기 응답 $code"
    [ "$code" = 201 ] || exit 1
  fi
  if [ "$LAYOUT" = split ]; then
    touch "$AGENT_ENV"
    if grep -Eq '^AIMBASE_RUNNER_API_KEY=.+' "$AGENT_ENV"; then
      echo "[tenant] 실행기 호출 키 있음"
    else
      printf 'AIMBASE_RUNNER_API_KEY=%s\n' "$(openssl rand -hex 32)" >> "$AGENT_ENV"
      echo "[tenant] 실행기 호출 키를 $AGENT_ENV 에 넣음"
    fi
    if grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' "$AGENT_ENV"; then
      echo "[tenant] 실행기 전용 키 있음"
    else
      K=$(issue_key "$TENANT 실행기 MCP 키 ($TAG)")
      printf 'AIMBASE_RUNNER_SERVER_MCP_API_KEY=%s\nAGENT_API_KEY=%s\n' "$K" "$K" >> "$AGENT_ENV"
      echo "[tenant] 실행기 전용 키를 $AGENT_ENV 에 넣음"
    fi
  else
    [ -n "$RUNNER_MCP_KEY_VAR" ] || { echo "[tenant] 59 배치는 대상 wms, 3plgw 만 안다"; exit 1; }
    if grep -Eq "^$RUNNER_MCP_KEY_VAR=.+" .env; then
      echo "[tenant] 실행기 전용 키 있음(.env $RUNNER_MCP_KEY_VAR)"
    else
      K=$(issue_key "$TENANT 실행기 MCP 키 ($TAG)")
      printf '%s=%s\n' "$RUNNER_MCP_KEY_VAR" "$K" >> .env
      echo "[tenant] 실행기 전용 키를 .env 의 $RUNNER_MCP_KEY_VAR 에 넣음"
    fi
    [ -f "$AGENT_ENV" ] || { touch "$AGENT_ENV"; chmod 600 "$AGENT_ENV"; }
  fi
  if [ -s "$APP_KEY_FILE" ]; then
    echo "[tenant] $APP 키 있음"
  else
    issue_key "$APP-app ($TAG)" > "$APP_KEY_FILE"
    echo "[tenant] $APP 키를 $APP_KEY_FILE 에 넣음"
  fi
  if [ "$TARGET" = 3plgw ]; then
    # 사람이 넣는 값. GitHub 토큰은 3plgw 레포 contents, pull_requests 쓰기 권한의 fine-grained 토큰.
    for k in GH_TOKEN TPLGW_INTERNAL_KEY; do
      grep -Eq "^$k=.+" "$AGENT_ENV" || echo "[tenant] $AGENT_ENV 에 $k 가 없다. 운용 가이드 § 2-13 대로 넣어야 실행기가 뜬다"
    done
    for k in TPLGW_INTERNAL_KEY GITHUB_TOKEN_3PLGW; do
      grep -Eq "^$k=.+" "$API_ENV" || echo "[tenant] $API_ENV 에 $k 가 없다. HTTP 연결 auth 가 이 이름을 읽는다(§ 2-13)"
    done
  fi
}

# 계정 폴더는 실행 계정 999 소유라 서버 계정으로는 못 읽는다. 실행기 컨테이너 안에서 센다.
# 1년 토큰이나 API 키가 있는 폴더가 계정이다. 둘 다 있으면 실행기가 거절한다(CR-237 BIZ-352).
token_accounts() {
  docker compose exec -T "$AGENT_SERVICE" sh -c \
    'for d in /home/appuser/.claude-accounts/*/; do { [ -s "${d}oauth-token.json" ] || [ -s "${d}api-key.json" ]; } && basename "$d"; done; true' \
    | sort | paste -sd ' ' -
}

# 연결 하나를 없으면 만든다. 인자는 연결 ID, 계정 폴더 이름, 연결 이름.
# 이미 있는 연결은 기본 모델과 모델 목록만 이 스크립트 값으로 맞춘다. 다른 설정과 실행기 열쇠는 그대로 둔다(CR-195).
align_models() {
  [ -n "$MODELS" ] || { echo "[connections] $1 있음"; return; }
  local code
  code=$(curl -fsS -H @"$HDR" -H "X-Tenant-Id: $TENANT" "$API/connections/$1" \
    | python3 -c '
import json, sys
c = json.load(sys.stdin)["data"]
model, models = sys.argv[1], sys.argv[2]
cfg = dict(c.get("config") or {})
cfg["model"] = model
cfg["models"] = [{"id": i.strip(), "label": l.strip()} for i, l in (m.split("=", 1) for m in models.split(","))]
print(json.dumps({"name": c["name"], "adapter": c["adapter"], "type": c["type"], "config": cfg}))' "$MODEL" "$MODELS" \
    | call -X PUT -d @- "$API/connections/$1")
  echo "[connections] $1 있음, 모델을 맞춤 응답 $code"
}

ensure_connection() {
  if [ "$(status "$API/connections/$1")" = 200 ]; then align_models "$1"; return; fi
  code=$(python3 - "$1" "$2" "$3" "$RUNNER" "$RUNNER_KEY_FILE" "$RUNNER_KEY_VAR" "$TOOL_MODE" "$MODEL" "$MODELS" $EXPOSED_TOOLS <<'PY' | call -X POST -d @- "$API/connections"
import json, sys
cid, acct, name, runner, env_file, key_var, tool_mode, model, models = sys.argv[1:10]
key = [l.split("=", 1)[1].strip() for l in open(env_file) if l.startswith(key_var + "=")][0]
config = {"model": model, "tool_mode": tool_mode, "agent_name": runner,
          "config_dir": f"/home/appuser/.claude-accounts/{acct}", "runner_api_key": key}
# 노출 도구를 주지 않는 대상은 칸을 두지 않는다. 비우면 api 가 서버의 CLI 노출 목록을 쓴다(CR-129).
if sys.argv[10:]:
    config["exposed_tools"] = sys.argv[10:]
if models:
    config["models"] = [{"id": i.strip(), "label": l.strip()} for i, l in (m.split("=", 1) for m in models.split(","))]
print(json.dumps({"id": cid, "name": name, "adapter": "anthropic-cli", "type": "llm", "config": config}))
PY
)
  echo "[connections] $1 만들기 응답 $code"
}

# 계정마다 있는 연결(<앞부분>-<계정>)을 묶음 하나로 맞춘다. 인자는 묶음 ID, 묶음 이름, 연결 ID 앞부분.
ensure_group() {
  local body code
  body=$(python3 - "$1" "$2" "$3" $ACCOUNTS <<'PY'
import json, sys
gid, name, prefix, accts = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
print(json.dumps({"id": gid, "name": name, "adapter": "anthropic-cli", "strategy": "ROUND_ROBIN",
                  "members": [{"connection_id": f"{prefix}-{a}", "priority": i + 1} for i, a in enumerate(accts)],
                  "isDefault": False}))
PY
)
  if [ "$(status "$API/connection-groups/$1")" = 200 ]; then
    code=$(printf '%s' "$body" | call -X PUT -d @- "$API/connection-groups/$1")
    echo "[connections] 묶음 $1 구성원을 $ACCOUNTS 로 맞춤 응답 $code"
  else
    code=$(printf '%s' "$body" | call -X POST -d @- "$API/connection-groups")
    echo "[connections] 묶음 $1 만들기 응답 $code"
  fi
}

# 연결 하나를 본문대로 만들거나 고친다. 인자는 연결 ID, 본문은 표준 입력.
upsert_connection() {
  local code
  if [ "$(status "$API/connections/$1")" = 200 ]; then
    code=$(call -X PUT -d @- "$API/connections/$1"); echo "[$STEP] $1 고침 응답 $code"
  else
    code=$(call -X POST -d @- "$API/connections"); echo "[$STEP] $1 만들기 응답 $code"
  fi
}

find_accounts() {
  [ -z "$ACCOUNTS" ] || return 0
  ACCOUNTS=$(token_accounts)
  [ -n "${ACCOUNTS// /}" ] || { echo "[$STEP] 1년 토큰이나 API 키를 넣은 계정이 없음. token 또는 api-key 단계 뒤 다시 돌린다"; exit 1; }
  echo "[$STEP] 1년 토큰이나 API 키를 넣은 계정: $ACCOUNTS"
}

step_connections() {
  find_accounts
  if [ -z "$WIDGET_ACCOUNT" ]; then
    case " $ACCOUNTS " in
      *" work01 "*) WIDGET_ACCOUNT=work01 ;;
      *) read -r WIDGET_ACCOUNT _ <<< "$ACCOUNTS" ;;
    esac
  fi
  login_tenant
  for a in $ACCOUNTS; do
    ensure_connection "$RUNNER-$a" "$a" "$LABEL CLI $a"
  done
  [ -z "$WIDGET_CONNECTION" ] || ensure_connection "$WIDGET_CONNECTION" "$WIDGET_ACCOUNT" "$LABEL $WIDGET_NAME $WIDGET_ACCOUNT"
  ensure_group "$GROUP" "$LABEL CLI 계정 묶음" "$RUNNER"
  [ -z "$CODEX_CONNECTION" ] || codex_connections
}

codex_home() { echo "/home/appuser/.codex-accounts/$CODEX_ACCOUNT"; }

# Codex 로그인 파일(auth.json)이 있는지 실행기 안에서 본다. 계정 폴더는 실행 계정 999 소유다.
codex_logged_in() {
  docker compose exec -T "$AGENT_SERVICE" sh -c "[ -s '$(codex_home)/auth.json' ]"
}

# Codex 연결 하나와 그 연결만 담은 PRIORITY 묶음(CR-212 7절 3, 4). 묶음은 종류가 다른 연결을 받지 않는다.
codex_connections() {
  local cgroup="$RUNNER-codex" code body
  if ! codex_logged_in; then
    echo "[connections] Codex 로그인 전이라 $CODEX_CONNECTION 은 건너뜀. codex-login 단계 뒤 다시 돌린다"
    return
  fi
  if [ "$(status "$API/connections/$CODEX_CONNECTION")" = 200 ]; then
    echo "[connections] $CODEX_CONNECTION 있음"
  else
    code=$(python3 - "$CODEX_CONNECTION" "$LABEL Codex $CODEX_ACCOUNT" "$RUNNER" "$RUNNER_KEY_FILE" "$RUNNER_KEY_VAR" "$CODEX_MODEL" "$(codex_home)" <<'PY' | call -X POST -d @- "$API/connections"
import json, sys
cid, name, runner, env_file, key_var, model, home = sys.argv[1:8]
key = [l.split("=", 1)[1].strip() for l in open(env_file) if l.startswith(key_var + "=")][0]
config = {"model": model, "tool_mode": "AIMBASE", "agent_name": runner, "config_dir": home, "runner_api_key": key}
print(json.dumps({"id": cid, "name": name, "adapter": "codex-cli", "type": "llm", "config": config}))
PY
)
    echo "[connections] $CODEX_CONNECTION 만들기 응답 $code"
  fi
  body=$(python3 - "$cgroup" "$LABEL" "$CODEX_CONNECTION" <<'PY'
import json, sys
gid, label, cid = sys.argv[1:4]
print(json.dumps({"id": gid, "name": f"{label} Codex 묶음", "adapter": "codex-cli", "strategy": "PRIORITY",
                  "members": [{"connection_id": cid, "priority": 1}], "isDefault": False}))
PY
)
  if [ "$(status "$API/connection-groups/$cgroup")" = 200 ]; then
    code=$(printf '%s' "$body" | call -X PUT -d @- "$API/connection-groups/$cgroup")
    echo "[connections] 묶음 $cgroup 구성원을 맞춤 응답 $code"
  else
    code=$(printf '%s' "$body" | call -X POST -d @- "$API/connection-groups")
    echo "[connections] 묶음 $cgroup 만들기 응답 $code"
  fi
}

# 설치 설정의 Claude API 키를 실행기 계정 폴더에 넣는다(CR-237 BIZ-352). 실행기는 그 폴더의 api-key.json 으로 CLI 를 띄운다.
# 값은 환경변수로 받아 표준 입력으로만 컨테이너에 넘긴다. 같은 값이 있으면 건너뛰고 다른 값이면 바꾼다.
# 1년 토큰이 있는 폴더에는 넣지 않는다. 둘 다 있으면 실행기가 그 계정을 거절한다.
API_KEY_PY=$(cat <<'PY'
import datetime, json, os, sys
d = sys.argv[1]
key = sys.stdin.read().strip()
kf, tf = os.path.join(d, "api-key.json"), os.path.join(d, "oauth-token.json")
def current():
    try:
        v = json.load(open(kf)).get("api_key")
    except Exception:
        return None
    return v if isinstance(v, str) else None
if os.path.isfile(tf) and os.path.getsize(tf) > 0:
    print(f"[api-key] {d} 에 1년 토큰이 있어 넣지 않음. 다른 폴더를 API_KEY_ACCOUNT 로 준다"); sys.exit(1)
if not key:
    if current():
        print(f"[api-key] {d} API 키 있음"); sys.exit(0)
    print("[api-key] CLAUDE_API_KEY 가 없음. 설치 설정 파일을 환경으로 읽고 다시 부른다"); sys.exit(1)
if not (key.startswith("sk-ant-api") and len(key) > len("sk-ant-api") and not any(c.isspace() for c in key)):
    print("[api-key] CLAUDE_API_KEY 모양이 틀림(sk-ant-api 로 시작). 아무것도 쓰지 않음"); sys.exit(1)
before = current()
if before == key:
    print(f"[api-key] {d} 같은 API 키 있음"); sys.exit(0)
os.makedirs(d, mode=0o700, exist_ok=True)
tmp = kf + ".new"
if os.path.exists(tmp):
    os.remove(tmp)
with os.fdopen(os.open(tmp, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w") as f:
    issued = datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds")
    f.write(json.dumps({"api_key": key, "issued_at": issued}) + "\n")
os.replace(tmp, kf)
print(f"[api-key] {d} 에 API 키를 {'바꿈' if before else '넣음'}")
PY
)
step_api_key() {
  local acct="${API_KEY_ACCOUNT:-api}"
  printf '%s' "${CLAUDE_API_KEY:-}" | docker compose exec -T "$AGENT_SERVICE" \
    python3 -c "$API_KEY_PY" "/home/appuser/.claude-accounts/$acct"
}

# 사람이 ssh -t 로 친다. 찍힌 주소와 코드를 브라우저에 넣어 ChatGPT 구독 계정으로 로그인한다(CR-212 8.3).
step_codex_login() {
  [ -n "$CODEX_ACCOUNT" ] || { echo "[codex-login] 대상 $TARGET 은 Codex 를 쓰지 않음"; exit 1; }
  [ -t 0 ] || { echo "[codex-login] 사람이 ssh -t 로 칩니다"; exit 1; }
  docker compose exec -e CODEX_HOME="$(codex_home)" "$AGENT_SERVICE" codex login --device-auth
  if codex_logged_in; then echo "[codex-login] $(codex_home) 로그인 파일 있음"; else echo "[codex-login] 로그인 파일이 없음"; exit 1; fi
}

# api 는 이 값을 5분까지 묵혀 두고 읽는다(PlatformSettingsService).
step_widget() {
  [ -n "$WIDGET_ORIGIN" ] || { echo "[widget] 대상 $TARGET 은 위젯 화면 주소가 없음. WIDGET_ORIGIN 으로 준다"; exit 1; }
  echo "[widget] 위젯 허용 주소: $(add_to_list widget.allowed-origins "$WIDGET_ORIGIN" '위젯을 여는 화면 주소(CR-058)')"
}

# 워크플로우 단계(submit, activate, merge)와 종료 회신이 쓰는 HTTP 연결. 토큰 값은 api 컨테이너 env 에서 읽는다(value_env).
step_http() {
  [ "$TARGET" = 3plgw ] || { echo "[http] 대상 3plgw 에만 있는 단계"; exit 1; }
  : "${TPLGW_BASE_URL:?3PLGW 주소를 TPLGW_BASE_URL 로 주세요(59 도 운영도 http://bp-3plgw:8187)}"
  login_tenant
  python3 - "$TPLGW_BASE_URL" <<'PY' | upsert_connection bp-3plgw
import json, sys
print(json.dumps({"id": "bp-3plgw", "name": "bp-3plgw 품고 수리 내부 API", "adapter": "http", "type": "HTTP",
                  "config": {"baseUrl": sys.argv[1],
                             "auth": {"type": "API_KEY", "in": "header", "name": "X-Internal-Service-Key", "value_env": "TPLGW_INTERNAL_KEY"},
                             "readTimeoutMs": 30000}}))
PY
  python3 -c '
import json
print(json.dumps({"id": "github-bp-3plgw", "name": "GitHub therecommerce-develop/3plgw", "adapter": "http", "type": "HTTP",
                  "config": {"baseUrl": "https://api.github.com",
                             "auth": {"type": "BEARER", "value_env": "GITHUB_TOKEN_3PLGW"},
                             "readTimeoutMs": 30000}}))' | upsert_connection github-bp-3plgw
}

only_bp_office() { case "$TARGET" in bp-office|vmr-ai-office) ;; *) echo "[$STEP] 대상 bp-office, vmr-ai-office 에만 있는 단계"; exit 1 ;; esac; }

step_conference() {
  only_bp_office
  find_accounts
  login_tenant
  [ -z "$CONFERENCE_API" ] || curl -fsS -H @"$HDR" -H "X-Tenant-Id: $TENANT" "$API/connections/bp-office-api" | python3 -c '
import json, sys
base = json.load(sys.stdin)["data"]["config"]["baseUrl"]
print(json.dumps({"id": "bp-office-conference-api", "name": "bp-office 회의 조회 위임", "adapter": "http", "type": "HTTP",
                  "config": {"baseUrl": base, "delegation": {"header": "X-Office-Conference-Delegation", "methods": ["GET"]}}}))' \
    | upsert_connection "$CONFERENCE_API"
  # 회의 대화는 Aimbase 도구만 쓰고 조회 위임으로 소비앱을 읽는다. CLI 가 DB 를 직접 읽지 않는다.
  TOOL_MODE="AIMBASE"; EXPOSED_TOOLS="http_request"
  for a in $ACCOUNTS; do
    ensure_connection "$LABEL-conference-$a" "$a" "$LABEL 회의 도우미 $a"
  done
  ensure_group "$LABEL-conference-rr" "$LABEL 회의 도우미 묶음" "$LABEL-conference"
}

# 첫 회사의 AI 도우미(CR-256). 다른 회사의 단독 연결은 소비앱 서버가 회사 계정을 등록할 때 같은 설정으로 만든다.
# 도우미는 Aimbase 도구 http_request 만 쓰고 조회 위임 연결 <이름>-api 로 소비앱을 읽는다.
step_assistant() {
  only_bp_office
  [ ! -t 0 ] || { echo "[assistant] 안내문 파일을 표준 입력으로 주세요: assistant <대상> < ai-assistant-instructions.md"; exit 1; }
  cat > secrets/.prompt.txt
  [ -n "$(tr -d '[:space:]' < secrets/.prompt.txt)" ] || { echo "[assistant] 안내문이 비어 있음"; exit 1; }
  find_accounts
  login_tenant
  python3 - "$LABEL-api" "$LABEL" "${OFFICE_API_URL:-http://$LABEL-api:8224}" <<'PY' | upsert_connection "$LABEL-api"
import json, sys
cid, label, base = sys.argv[1:4]
print(json.dumps({"id": cid, "name": f"{label} API 조회 위임", "adapter": "http", "type": "HTTP",
                  "config": {"baseUrl": base, "delegation": {"header": "X-Office-Delegation", "methods": ["GET"]}}}, ensure_ascii=False))
PY
  TOOL_MODE="AIMBASE"; EXPOSED_TOOLS="http_request"
  local a c acct="${ASSISTANT_ACCOUNT:-$WIDGET_ACCOUNT}"
  [ -n "$acct" ] || read -r acct _ <<< "$ACCOUNTS"
  for a in $ACCOUNTS; do
    ensure_connection "$LABEL-ai-assistant-$a" "$a" "$LABEL AI 도우미 $a"
  done
  ensure_connection "$LABEL-ai-assistant" "$acct" "$LABEL AI 도우미"
  ensure_group "$LABEL-ai-assistant-rr" "$LABEL AI 도우미 묶음" "$LABEL-ai-assistant"
  for c in "$LABEL-ai-assistant" $(for a in $ACCOUNTS; do echo "$LABEL-ai-assistant-$a"; done); do
    set_prompt "$c"
  done
}

# 옛 실행기의 계정 폴더를 새 실행기 폴더로 복사한다(CR-256). 옛 실행기 이미지로 root 컨테이너를 띄워 서버 폴더 전체를 붙인다.
# 폴더는 실행 계정 appuser 소유이고 cp -a 가 소유와 권한을 그대로 옮긴다. 받는 폴더에 파일이 있으면 건드리지 않는다.
# 로그인 파일 내용은 화면에 찍지 않고 폴더마다 파일 수만 센다. 작업 폴더는 옮기지 않고 빈 폴더만 만든다.
step_copy_accounts() {
  [ "$TARGET" = vmr-ai-office ] || { echo "[copy-accounts] 대상 vmr-ai-office 에만 있는 단계"; exit 1; }
  local pairs
  if [ "$LAYOUT" = split ]; then
    pairs="claude-accounts-$OLD_LABEL:claude-accounts-$LABEL codex-accounts-$OLD_LABEL/$OLD_LABEL:codex-accounts-$LABEL/$CODEX_ACCOUNT"
    pairs="$pairs company-accounts-$OLD_LABEL:company-accounts-$LABEL -:workspace-$LABEL"
    if [ -s "$AGENT_ENV" ]; then
      echo "[copy-accounts] $AGENT_ENV 있음. 그대로 둔다"
    else
      cp -p "agent-$OLD_LABEL.env" "$AGENT_ENV"
      echo "[copy-accounts] agent-$OLD_LABEL.env 를 $AGENT_ENV 로 복사"
    fi
  else
    pairs="codex-accounts/$OLD_LABEL:codex-accounts/$CODEX_ACCOUNT"
  fi
  docker compose run --rm --no-deps --user 0 -v "$PWD:/w" --entrypoint sh "$OLD_AGENT_SERVICE" -c '
    set -e; cd /w
    for p in '"$pairs"'; do
      src=${p%%:*}; dst=${p#*:}
      if [ -d "$dst" ] && [ -n "$(ls -A "$dst")" ]; then echo "[copy-accounts] $dst 에 이미 파일이 있음. 건너뜀"; continue; fi
      par=$(dirname "$dst")
      [ -d "$par" ] || { mkdir -p "$par"; chown appuser:appuser "$par"; chmod 700 "$par"; }
      mkdir -p "$dst"
      [ "$src" = - ] || cp -a "$src/." "$dst/"
      chown appuser:appuser "$dst"; chmod 700 "$dst"
      if [ "$src" = - ]; then echo "[copy-accounts] 빈 폴더 $dst 만듦"
      else echo "[copy-accounts] $src 에서 $dst 로 파일 $(find "$dst" -type f | wc -l)개"; fi
    done'
}

step_voice() {
  only_bp_office
  [ ! -t 0 ] || { echo "[voice] 주소, 열쇠, 인증서 지문을 JSON 표준 입력으로 주세요"; exit 1; }
  local input kind
  input=$(cat)
  login_tenant
  for kind in stt tts; do
    printf '%s' "$input" | python3 -c '
import json, sys
kind = sys.argv[1]
v = json.load(sys.stdin)[kind]
missing = [k for k in ("base_url", "api_key", "tls_cert_sha256") if not v.get(k)]
if missing:
    sys.exit(f"[voice] {kind} 에 {missing} 가 없음")
config = {"base_url": v["base_url"], "tls_cert_sha256": v["tls_cert_sha256"]}
if kind == "stt":
    body = {"id": "stt-local-mac-001", "name": "Mac Whisper Sidecar (MLX)", "type": "stt_local",
            "config": {**config, "api_key": v["api_key"], "timeout_seconds": 1800}}
else:
    body = {"id": "tts-local-mac-001", "name": "Mac Qwen3 TTS (MLX)", "type": "tts_local", "config": {**config, "apiKey": v["api_key"]}}
print(json.dumps({**body, "adapter": "http"}))' "$kind" | upsert_connection "$kind-local-mac-001"
  done
}

step_prepare() {
  only_bp_office
  local f="secrets/$APP-prepare-key" code
  login
  if [ -s "$f" ]; then
    echo "[prepare] 회사 준비 키 있음($f)"
  else
    python3 -c 'import json, sys; print(json.dumps({"name": "bp-office 회사 준비 (CR-251)", "domainApp": sys.argv[1], "scope": {"tenant_prepare": True}}))' "$TENANT" \
      | curl -fsS -H @"$HDR" -H 'Content-Type: application/json' -d @- "$API/platform/api-keys" \
      | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["apiKey"])' > "$f.new"
    mv "$f.new" "$f"
    echo "[prepare] 회사 준비 키를 $f 에 넣음"
  fi
  code=$(python3 - "$TENANT" "$RUNNER_KEY_FILE" "$RUNNER_KEY_VAR" <<'PY' | call -X PUT -d @- "$API/platform/app-shared-runners/$TENANT/$RUNNER"
import json, sys
tenant, env_file, key_var = sys.argv[1:4]
key = [l.split("=", 1)[1].strip() for l in open(env_file) if l.startswith(key_var + "=")][0]
print(json.dumps({"host_tenant_id": tenant, "runner_api_key": key}))
PY
)
  echo "[prepare] 공용 실행기 지정 $TENANT/$RUNNER 응답 $code"
  echo "[prepare] CLI 허용 테넌트: $(echo "update global_config set config_value = '*', updated_by = 'CR-251', updated_at = now() where config_key = 'llm.anthropic-cli.enabled-tenants' and config_value <> '*'; select config_value from global_config where config_key = 'llm.anthropic-cli.enabled-tenants';" | sql aimbase_master)"
}

step_workflow() {
  login_tenant
  if [ -t 0 ] && [ "$TARGET" = 3plgw ]; then
    exec < build/poomgo-change-repair.workflow.json
  fi
  python3 -c '
import json, sys
wf = json.load(sys.stdin)
step_ids, conn = sys.argv[1].split(), sys.argv[2]
for s in wf["steps"]:
    if s["id"] in step_ids:
        s["config"]["connection_id"] = conn
print(json.dumps(wf, ensure_ascii=False))' "$WORKFLOW_STEP_CONNECTION" "$WORKFLOW_CONNECTION" > secrets/.workflow.json
  id=$(python3 -c 'import json; print(json.load(open("secrets/.workflow.json"))["id"])')
  if [ "$(status "$API/workflows/$id")" = 200 ]; then
    code=$(call -X PUT -d @secrets/.workflow.json "$API/workflows/$id")
    echo "[workflow] $id 고침 응답 $code"
  else
    code=$(call -X POST -d @secrets/.workflow.json "$API/workflows")
    echo "[workflow] $id 등록 응답 $code"
  fi
  rm -f secrets/.workflow.json
}

# 묶음 구성원을 묶음 정보에서 읽으므로 계정을 더하거나 뺀 뒤에도 그대로 쓴다.
# 앞뒤 빈 줄은 뗀다. bp-wms register.py 가 넣은 운영 값과 같은 방식이다.
step_prompt() {
  [ -n "$PROMPT_GROUP" ] || { echo "연결 묶음을 주세요: prompt <대상> <연결 묶음> < 안내문 파일"; exit 1; }
  [ ! -t 0 ] || { echo "안내문 파일을 표준 입력으로 주세요: prompt <대상> <연결 묶음> < 안내문 파일"; exit 1; }
  cat > secrets/.prompt.txt
  [ -n "$(tr -d '[:space:]' < secrets/.prompt.txt)" ] || { echo "[prompt] 안내문이 비어 있음"; exit 1; }
  login_tenant
  local members code
  members=$(curl -fsS -H @"$HDR" -H "X-Tenant-Id: $TENANT" "$API/connection-groups/$PROMPT_GROUP" \
    | python3 -c 'import json, sys; print(" ".join(m["connection_id"] for m in json.load(sys.stdin)["data"]["members"]))')
  [ -n "$members" ] || { echo "[prompt] 묶음 $PROMPT_GROUP 에 연결이 없음"; exit 1; }
  for c in $members; do
    set_prompt "$c"
  done
}

# 연결 하나의 안내문을 secrets/.prompt.txt 의 글로 바꾼다. 다른 설정은 그대로 둔다.
set_prompt() {
  local code
  code=$(curl -fsS -H @"$HDR" -H "X-Tenant-Id: $TENANT" "$API/connections/$1" \
    | python3 -c '
import json, sys
c = json.load(sys.stdin)["data"]
cfg = dict(c.get("config") or {})
cfg["system_prompt_override"] = open(sys.argv[1], encoding="utf-8").read().strip()
print(json.dumps({"name": c["name"], "adapter": c["adapter"], "type": c["type"], "config": cfg}, ensure_ascii=False))' secrets/.prompt.txt \
    | call -X PUT -d @- "$API/connections/$1")
  echo "[$STEP] $1 안내문 바꿈 응답 $code"
}

# 소비앱이 부르는 길 그대로 본다. aimbase-apps 망 안의 컨테이너가 소비앱 키로 aimbase-api 를 부른다.
app() {
  printf 'X-API-Key: %s\nX-Tenant-Id: %s\nContent-Type: application/json\n' "$(cat "$APP_KEY_FILE")" "$TENANT" > secrets/.app-header
  local img
  img=$(docker inspect --format '{{.Config.Image}}' "$(docker compose ps -q api)")
  docker run --rm --user 0 --network aimbase-apps -v "$PWD/secrets:/s:ro" --entrypoint curl "$img" -sS -H @/s/.app-header "$@"
}

# 입력은 시험용으로 지은 차수 후보 둘이다. 운영 WMS 자료는 읽지 않는다.
smoke_wms() {
  python3 -c '
import json
plan = {"planAt": "2026-10-27T14:00", "nextPlanAt": "2026-10-27T15:00", "remainingPlanTimes": ["15:00", "16:00"],
        "floorNo": 2, "unassignedOrderCount": 120, "stockHoldOrderCount": 3, "ruleKey": "A",
        "candidates": [
          {"key": "A", "name": "전체", "orderCount": 120, "itemQty": 180, "singleBasketCount": 6, "multiBasketCount": 2,
           "crossZoneBasketCount": 1, "cartCount": 3, "finishAt": "2026-10-27T15:20", "withinCutoff": True, "dueBeforeNextCount": 40,
           "zones": [{"zoneNo": 1, "workerCount": 2, "finishAt": "2026-10-27T15:20"}]},
          {"key": "B", "name": "마감 임박분", "orderCount": 70, "itemQty": 95, "singleBasketCount": 4, "multiBasketCount": 1,
           "crossZoneBasketCount": 0, "cartCount": 2, "finishAt": "2026-10-27T14:50", "withinCutoff": True, "dueBeforeNextCount": 40,
           "zones": [{"zoneNo": 1, "workerCount": 2, "finishAt": "2026-10-27T14:50"}]}]}
print(json.dumps({"planJson": json.dumps(plan, ensure_ascii=False)}, ensure_ascii=False))' > secrets/.smoke.json
  run=$(app -X POST -d @/s/.smoke.json http://aimbase-api:8080/api/v1/workflows/wms-wave-plan-opinion/run \
    | python3 -c 'import json,sys; d=json.load(sys.stdin); print(d["data"]["id"])')
  echo "[smoke] 실행 $run"
  for _ in $(seq 1 60); do
    app "http://aimbase-api:8080/api/v1/workflows/runs/$run" > secrets/.smoke-run.json
    st=$(python3 -c 'import json; print(json.load(open("secrets/.smoke-run.json"))["data"]["status"])')
    case "$st" in completed|failed|cancelled) break ;; esac
    sleep 5
  done
  python3 -c '
import json
d = json.load(open("secrets/.smoke-run.json"))["data"]
print("[smoke] 상태", d["status"])
o = (d.get("stepResults") or {}).get("opinion") or {}
print("[smoke] 결과", json.dumps(o.get("structured_data") or o.get("error") or d.get("error"), ensure_ascii=False)[:600])'
  rm -f secrets/.smoke.json secrets/.smoke-run.json
}

# 실행기의 DB 계정을 보고, bp-wes 가 부르는 길(stream=false)로 CLI 가 그 계정으로 psql 을 부르게 한다.
# 인자는 부르는 길(connection_group_id 또는 connection_id), 그 값, 모델(없으면 연결 기본)이다.
smoke_runner_db() {
  echo "[smoke] 실행기 DB 계정: $(docker compose exec -T "$AGENT_SERVICE" psql -tAc 'select current_user' 2>&1 | head -c 300)"
  # 같은 질문은 답 저장분에서 나와 실행기에 닿지 않으므로 질문마다 시험 번호를 붙인다.
  python3 - "$1" "$2" "${3:-}" <<'PY' > secrets/.smoke.json
import json, sys, time
body = {sys.argv[1]: sys.argv[2], "stream": False,
        "messages": [{"role": "user", "content": "시험 %d. Bash 도구로 psql -tAc 'select current_user' 를 실행하고 출력 한 줄만 답하세요." % time.time_ns()}]}
if sys.argv[3]:
    body["model"] = sys.argv[3]
print(json.dumps(body, ensure_ascii=False))
PY
  if [ "$LAYOUT" = dotenv ]; then
    # 59 에는 소비앱 키와 aimbase-apps 망이 없다. 관리자가 테넌트로 대리 로그인해 같은 API 를 부른다.
    login_tenant
    curl -sS --max-time 330 -w '\n%{http_code}' -H @"$HDR" -H 'Content-Type: application/json' -H "X-Tenant-Id: $TENANT" \
      -X POST -d @secrets/.smoke.json "$API/chat/completions" > secrets/.smoke-run.txt
  else
    app --max-time 330 -w '\n%{http_code}' -X POST -d @/s/.smoke.json http://aimbase-api:8080/api/v1/chat/completions > secrets/.smoke-run.txt
  fi
  python3 -c '
import json
body, _, code = open("secrets/.smoke-run.txt").read().rpartition("\n")
print("[smoke] 응답", code)
try:
    b = json.loads(body)
except ValueError:
    b = {"body": body}
print("[smoke] 결과", json.dumps(b.get("data") or b, ensure_ascii=False)[:600])'
  rm -f secrets/.smoke.json secrets/.smoke-run.txt
}

# 수리 워크플로우는 실제 변경 없이 돌릴 수 없다(레포 가지와 PR 이 생긴다). 등록 상태와 실행기 도구만 본다.
# 끝까지 돌리는 시험은 3PLGW 의 가짜 품고와 함께 한다(CR-174 7절).
smoke_3plgw() {
  login_tenant
  for p in "workflows/poomgo-change-repair" "connections/bp-3plgw" "connections/github-bp-3plgw" "connection-groups/$GROUP"; do
    echo "[smoke] $p $(status "$API/$p")"
  done
  docker compose exec -T "$AGENT_SERVICE" sh -c 'curl -sf http://localhost:8304/v1/health >/dev/null && echo "[smoke] 실행기 health ok"; git --version; gh --version | head -1; [ -n "$GH_TOKEN" ] && gh auth status 2>&1 | grep -i "logged in" || echo "[smoke] GH_TOKEN 없음 또는 인증 실패"; [ -n "$TPLGW_INTERNAL_KEY" ] && echo "[smoke] TPLGW_INTERNAL_KEY 있음" || echo "[smoke] TPLGW_INTERNAL_KEY 없음"'
}

# 실행기가 bp-postgres 에 닿는지(비밀번호 없이 포트만), 소비앱 키로 워크플로우와 지식 소스 창구를 읽는지,
# 두 묶음이 답하는지 본다. 역할별 읽기 계정은 bp-office 가 작업마다 실어 보내므로 여기서 쓰지 않는다.
smoke_bp_office() {
  docker compose exec -T "$AGENT_SERVICE" bash -c 'getent hosts postgres | head -1; if timeout 5 bash -c "</dev/tcp/postgres/5432"; then echo "[smoke] postgres:5432 닿음"; else echo "[smoke] postgres:5432 안 닿음"; fi'
  local p g
  for p in workflows knowledge-sources; do
    echo "[smoke] 소비앱 키 GET $p $(app -o /dev/null -w '%{http_code}' "http://aimbase-api:8080/api/v1/$p")"
  done
  for g in "$GROUP" "$RUNNER-codex"; do
    # API 키만 있는 설치는 Codex 로그인 전이라 Codex 묶음이 없다(CR-237).
    if [ "$g" = "$RUNNER-codex" ] && [ "$(app -o /dev/null -w '%{http_code}' "http://aimbase-api:8080/api/v1/connection-groups/$g")" != 200 ]; then
      echo "[smoke] 묶음 $g 없음(Codex 로그인 전). 건너뜀"
      continue
    fi
    python3 - "$g" <<'PY' > secrets/.smoke.json
import json, sys, time
print(json.dumps({"connection_group_id": sys.argv[1], "stream": False,
                  "messages": [{"role": "user", "content": "시험 %d. 17 더하기 25 는 얼마입니까? 숫자만 답하세요." % time.time_ns()}]},
                 ensure_ascii=False))
PY
    app --max-time 330 -w '\n%{http_code}' -X POST -d @/s/.smoke.json http://aimbase-api:8080/api/v1/chat/completions > secrets/.smoke-run.txt
    python3 - "$g" <<'PY'
import json, sys
body, _, code = open("secrets/.smoke-run.txt").read().rpartition("\n")
print("[smoke]", sys.argv[1], "응답", code)
try:
    b = json.loads(body)
except ValueError:
    b = {"body": body}
print("[smoke] 결과", json.dumps(b.get("data") or b, ensure_ascii=False)[:600])
PY
  done
  rm -f secrets/.smoke.json secrets/.smoke-run.txt
}

step_smoke() {
  case "$TARGET" in
    wms) smoke_wms ;;
    wes-cs) smoke_runner_db connection_group_id "$GROUP" ;;
    wes-assist) smoke_runner_db connection_group_id "$GROUP" "$MODEL" ;;
    3plgw) smoke_3plgw ;;
    bp-office|vmr-ai-office) smoke_bp_office ;;
  esac
}

case "$STEP" in
  admin) step_admin ;;
  tenant) step_tenant ;;
  connections) step_connections ;;
  widget) step_widget ;;
  http) step_http ;;
  workflow) step_workflow ;;
  prompt) step_prompt ;;
  conference) step_conference ;;
  assistant) step_assistant ;;
  copy-accounts) step_copy_accounts ;;
  voice) step_voice ;;
  prepare) step_prepare ;;
  smoke) step_smoke ;;
  codex-login) step_codex_login ;;
  api-key) step_api_key ;;
  token) step_token ;;
  *) echo "단계: admin | tenant | connections | widget | http | workflow | prompt | conference | voice | prepare | smoke | codex-login | api-key | token"; exit 1 ;;
esac
