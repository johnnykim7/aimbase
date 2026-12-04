#!/bin/bash
# 59.8.160.12 Aimbase 의 AXOPM 테넌트(axopm_companyA)를 AXOPM AWS 서버 Aimbase 로 옮긴다(CR-221, 운용 가이드 § 2-25).
# 맥에서 돌린다. 59 는 읽기만 한다. AWS 의 테넌트 DB 는 지우고 59 것으로 다시 만든다.
# 몇 번이든 다시 돌릴 수 있다. AXOPM 앱이 AWS Aimbase 를 부르기 시작한 뒤에는 AWS 가 원본이므로 돌리지 않는다
# (돌리면 그 사이 AWS 에 쌓인 대화, 실행 기록, 색인이 59 것으로 덮인다).
#
#   ACCOUNT=<실행기 계정 폴더 이름> scripts/axopm-tenant-copy.sh
#
# 먼저 ./deploy.sh axopm-init, axopm-rag-pipeline, axopm-be 로 api 가 한 번 떠 있어야 한다(master 표는 api 가 만든다).
# 하는 일
#   1. 59 에서 테넌트 DB(pg_dump), master 의 테넌트, 구독, 로그인 연결, 앱 키와 관리 도구 키 행, 업로드 파일을 받는다
#   2. AWS 의 실행기, api, 문서 해석기를 멈추고 테넌트 DB 를 지우고 다시 만들어 복원한다
#   3. master 행을 넣고 CLI 허용 테넌트에 axopm_companyA 를 더하고, 토큰 만료 알림 받는 사람과 알림 열쇠를 59 와 맞춘다. 관리자가 없으면 만든다(비밀번호는 서버 secrets/admin-password)
#   4. 복사본의 CLI 연결에서 실행기 호출 키와 계정 폴더, 코치 지시문의 MariaDB 주소를 이 서버 것으로 바꾸고 실행기 등록 기록을 비운다
#   5. 문서 해석기, api 를 다시 띄우고, 실행기 전용 키가 없으면 발급해 agent.env 에 넣은 뒤 실행기를 띄운다
# 받은 자료는 맥의 작업 폴더(기본 ~/.cache/aimbase-axopm-copy)와 서버의 transfer/ 에 두었다가 끝나면 지운다. 대화 내용이 들어 있다.
set -euo pipefail
umask 077

ACCOUNT="${ACCOUNT:?실행기 계정 폴더 이름을 ACCOUNT=<이름> 으로 주세요. claude-accounts 아래 폴더이고 CLI 연결의 config_dir 이 됩니다}"
TENANT=axopm_companyA
TENANT_DB=aimbase_axopm_companyA
# 59 에서 옮기는 master 키 행. 앱 정식 연동키(plat-d3d)와 관리 도구 키(plat-f84, CR-150). 해시가 같아 앱의 키 값이 그대로 통한다.
# 59 실행기 키(ded083c8)는 59 실행기가 계속 쓰므로 옮기지 않고 이 서버에서 따로 발급한다.
COPY_KEY_IDS="e4b39c37-6d07-4060-a0df-46bc7e0b7152 378a3a3f-410d-4f59-a95f-c51f237c8037"
# 59 코치 연결의 지시문이 조회하는 MariaDB 주소. AWS 에서는 실행기 컨테이너가 host.docker.internal 로 AXOPM MariaDB 에 닿는다.
OLD_DB_HOST=59.8.160.12
NEW_DB_HOST=host.docker.internal

SRC="therecommerce@59.8.160.12"
SRC_KEY="$HOME/.ssh/id_ed25519"
SRC_DIR=/home/therecommerce/aimbase
DST="ubuntu@13.125.153.225"
DST_KEY="$HOME/.ssh/axopm-prod.pem"
DST_DIR=/opt/axopm/aimbase
INFRA_COMPOSE=/opt/axopm/infra/docker-compose.yml
WORK="${AXOPM_COPY_DIR:-$HOME/.cache/aimbase-axopm-copy}"

src() { ssh -i "$SRC_KEY" -o IdentitiesOnly=yes -o ConnectTimeout=10 "$SRC" "$@"; }
dst() { ssh -i "$DST_KEY" -o IdentitiesOnly=yes -o ConnectTimeout=10 "$DST" "$@"; }
dst_send() { scp -q -i "$DST_KEY" -o IdentitiesOnly=yes "$@"; }

# 59 master 에 SQL 을 표준 입력으로 넘긴다. 접속값은 59 .env 에서 서버 안에서 읽는다.
src_master() {
  src "cd $SRC_DIR && export PGPASSWORD=\"\$(grep -E '^MASTER_DB_PASSWORD=' .env | cut -d= -f2-)\" \
    && psql -h localhost -U \"\$(grep -E '^MASTER_DB_USERNAME=' .env | cut -d= -f2-)\" -d aimbase_master -v ON_ERROR_STOP=1 -tAq"
}
dst_master() {
  dst "docker compose -f $INFRA_COMPOSE exec -T postgres psql -U platform -d aimbase_master -v ON_ERROR_STOP=1 -tAq"
}

# $1 표. AWS master 에 있는 칸만 쉼표로 잇는다. 59 와 판이 달라도 양쪽에 있는 칸만 옮긴다.
dst_cols() {
  echo "select string_agg(column_name, ',' order by ordinal_position) from information_schema.columns where table_schema = 'public' and table_name = '$1';" | dst_master
}

echo "[확인] AWS api 가 master 표를 만들었는지"
if [ "$(echo "select to_regclass('public.tenants') is not null and to_regclass('public.tenant_admins') is not null;" | dst_master)" != t ]; then
  echo "AWS master 에 tenants 표가 없습니다. ./deploy.sh axopm-be 로 api 를 먼저 한 번 띄우세요."
  exit 1
fi

rm -rf "$WORK"
mkdir -p "$WORK"
trap 'rm -rf "$WORK"' EXIT

TENANT_COLS=$(dst_cols tenants)
SUB_COLS=$(dst_cols subscriptions)
MAP_COLS=$(dst_cols user_tenant_map)
KEY_COLS=$(dst_cols api_keys)
KEY_LIST="'$(echo "$COPY_KEY_IDS" | sed "s/ /','/g")'"

STAMP=$(TZ=Asia/Seoul date '+%Y-%m-%d %H:%M:%S KST')
echo "[59] 받기 시작 $STAMP"
{
  echo "\\copy (select $TENANT_COLS from tenants where id = '$TENANT') to stdout with csv"
} | src_master > "$WORK/tenants.csv"
echo "\\copy (select $SUB_COLS from subscriptions where tenant_id = '$TENANT') to stdout with csv" | src_master > "$WORK/subscriptions.csv"
echo "\\copy (select $MAP_COLS from user_tenant_map where tenant_id = '$TENANT') to stdout with csv" | src_master > "$WORK/user_tenant_map.csv"
echo "\\copy (select $KEY_COLS from api_keys where id in ($KEY_LIST) and tenant_id = '$TENANT') to stdout with csv" | src_master > "$WORK/api_keys.csv"
# 실행기 계정 토큰 만료 알림(CR-196)을 받는 사람. 이 서버 실행기의 토큰도 같은 사람이 받는다.
echo "\\copy (select config_key, config_value from global_config where config_key in ('runner.token_expiry.emails', 'runner.token_expiry.phones')) to stdout with csv" | src_master > "$WORK/global_config.csv"
[ "$(wc -l < "$WORK/tenants.csv")" -eq 1 ] || { echo "59 에 테넌트 $TENANT 행이 없습니다."; exit 1; }
[ "$(wc -l < "$WORK/api_keys.csv")" -eq "$(echo $COPY_KEY_IDS | wc -w)" ] || { echo "59 에 옮길 키 행이 모두 있지 않습니다."; exit 1; }

# 59 의 psql 은 12 판이라 16 판 서버를 받지 못한다. 16 판 이미지의 pg_dump 를 호스트 망에서 쓴다.
echo "[59] 테넌트 DB $TENANT_DB"
src "cd $SRC_DIR && export PGPASSWORD=\"\$(grep -E '^MASTER_DB_PASSWORD=' .env | cut -d= -f2-)\" \
  && docker run --rm --network host -e PGPASSWORD pgvector/pgvector:pg16 \
     pg_dump -h localhost -U \"\$(grep -E '^MASTER_DB_USERNAME=' .env | cut -d= -f2-)\" -Fc --no-owner --no-privileges -d $TENANT_DB" \
  > "$WORK/tenant.dump"
echo "[59] 업로드 파일 aimbase-storage/$TENANT"
src "tar -C $SRC_DIR/aimbase-storage -cf - $TENANT" > "$WORK/storage.tar"
SRC_COUNTS=$(echo "select 'embeddings=' || (select count(*) from embeddings) || ' workflow_runs=' || (select count(*) from workflow_runs) || ' conversation_messages=' || (select count(*) from conversation_messages) || ' knowledge_sources=' || (select count(*) from knowledge_sources);" \
  | src "cd $SRC_DIR && export PGPASSWORD=\"\$(grep -E '^MASTER_DB_PASSWORD=' .env | cut -d= -f2-)\" && psql -h localhost -U platform -d $TENANT_DB -tAq")
echo "[59] $(du -h "$WORK/tenant.dump" | cut -f1) 받음. $SRC_COUNTS"

# master 행을 넣는 SQL. 테넌트 행은 덮어쓰고(실행기 키 행이 이 행을 가리킨다), 구독, 로그인 연결, 옮기는 키 행은 지우고 다시 넣는다.
SET_LIST=$(echo "$TENANT_COLS" | tr ',' '\n' | grep -v '^id$' | sed 's/.*/&=excluded.&/' | paste -sd, -)
cat > "$WORK/master.sql" <<SQL
begin;
create temp table x_tenants on commit drop as select $TENANT_COLS from tenants where false;
\\copy x_tenants ($TENANT_COLS) from '/tmp/axopm-copy/tenants.csv' with csv
insert into tenants ($TENANT_COLS) select $TENANT_COLS from x_tenants on conflict (id) do update set $SET_LIST;
delete from subscriptions where tenant_id = '$TENANT';
\\copy subscriptions ($SUB_COLS) from '/tmp/axopm-copy/subscriptions.csv' with csv
delete from user_tenant_map where tenant_id = '$TENANT';
\\copy user_tenant_map ($MAP_COLS) from '/tmp/axopm-copy/user_tenant_map.csv' with csv
delete from api_keys where id in ($KEY_LIST);
\\copy api_keys ($KEY_COLS) from '/tmp/axopm-copy/api_keys.csv' with csv
-- CLI 연결은 허용 테넌트에서만 돈다(BIZ-099). 이미 있거나 전체 허용(*)이면 그대로 둔다.
insert into global_config (config_key, config_value, description, updated_by)
values ('llm.anthropic-cli.enabled-tenants', '$TENANT', 'CLI 연결을 쓰는 테넌트(BIZ-099, CR-221)', 'CR-221')
on conflict (config_key) do update
  set config_value = case when btrim(global_config.config_value) = '' then excluded.config_value
                          else global_config.config_value || ',' || excluded.config_value end,
      updated_by = excluded.updated_by, updated_at = now()
  where btrim(global_config.config_value) <> '*'
    and not (excluded.config_value = any (string_to_array(replace(global_config.config_value, ' ', ''), ',')));
create temp table x_gc (config_key text, config_value text) on commit drop;
\\copy x_gc from '/tmp/axopm-copy/global_config.csv' with csv
update global_config g set config_value = x.config_value, updated_by = 'CR-221', updated_at = now()
  from x_gc x where g.config_key = x.config_key and g.config_value is distinct from x.config_value;
commit;
SQL

# 토큰 만료 알림을 보내는 bp-notification 열쇠. 59 와 같은 Aimbase 솔루션 키라 59 .env 의 값을 서버끼리 옮기고 화면에 찍지 않는다.
if ! dst "grep -Eq '^NOTIFICATION_API_KEY=.+' $DST_DIR/api.env"; then
  src "grep -E '^NOTIFICATION_API_KEY=.+' $SRC_DIR/.env" | dst "cat >> $DST_DIR/api.env"
  echo "[AWS] api.env 에 NOTIFICATION_API_KEY 를 넣음"
fi

# 서버에서 돌릴 복원 순서. 표준 입력으로 넘기면 그 안의 docker compose exec 가 나머지 줄을 입력으로 삼켜
# 중간에서 조용히 끝나므로 파일로 보내 돌린다(2026-12-04 첫 실행).
cat > "$WORK/restore.sh" <<'REMOTE'
set -euo pipefail
umask 077
ACCOUNT=$1 TENANT=$2 TENANT_DB=$3 OLD_DB_HOST=$4 NEW_DB_HOST=$5 INFRA_COMPOSE=$6 STAMP=$7
cd /opt/axopm/aimbase
PG="docker compose -f $INFRA_COMPOSE exec -T postgres"
psql_db() { $PG psql -U platform -d "$1" -v ON_ERROR_STOP=1 -tAq; }
cleanup() { $PG rm -rf /tmp/axopm-copy >/dev/null 2>&1 || true; rm -rf transfer; rm -f secrets/.auth-header; }
trap cleanup EXIT

wait_healthy() {
  for _ in $(seq 1 "$2"); do
    [ "$(docker inspect --format '{{.State.Health.Status}}' "$(docker compose ps -q "$1")" 2>/dev/null)" = healthy ] && { echo "[AWS] $1 healthy"; return 0; }
    sleep 1
  done
  echo "[AWS] $1 이 $2초 안에 healthy 가 되지 않았습니다."
  docker compose logs --tail 60 "$1" || true
  exit 1
}

echo "[AWS] 실행기, api, 문서 해석기 멈춤"
docker compose stop aimbase-agent api rag-pipeline

$PG rm -rf /tmp/axopm-copy
docker compose -f "$INFRA_COMPOSE" cp transfer/. postgres:/tmp/axopm-copy

# 테넌트 DB 이름에 대문자가 있어 SQL 에서는 따옴표로 감싼다.
echo "[AWS] 테넌트 DB $TENANT_DB 다시 만들고 복원"
printf 'drop database if exists "%s" with (force);\ncreate database "%s" owner platform;\n' "$TENANT_DB" "$TENANT_DB" | psql_db postgres
$PG pg_restore -U platform -d "$TENANT_DB" --no-owner --no-privileges --exit-on-error /tmp/axopm-copy/tenant.dump

echo "[AWS] master 행"
$PG psql -U platform -d aimbase_master -v ON_ERROR_STOP=1 -q -f /tmp/axopm-copy/master.sql

# 플랫폼 관리자. 실행기 키 발급과 테넌트 확인(대리 로그인)에 쓴다. 비밀번호는 서버 파일에만 둔다.
mkdir -p secrets
[ -s secrets/admin-password ] || openssl rand -hex 16 > secrets/admin-password
if [ "$(echo "select count(*) from tenant_admins where email = 'platform-admin@aimbase.local';" | psql_db aimbase_master)" = 0 ]; then
  echo "create extension if not exists pgcrypto;" | psql_db postgres
  H=$({ printf "\\set pw '%s'\n" "$(cat secrets/admin-password)"; echo "select crypt(:'pw', gen_salt('bf', 10));"; } | psql_db postgres)
  printf "insert into tenant_admins (email, password_hash, display_name, role) values ('platform-admin@aimbase.local', '%s', 'platform admin', 'super_admin');\n" "$H" | psql_db aimbase_master
  echo "[AWS] 플랫폼 관리자 만듦. 비밀번호는 secrets/admin-password"
fi

echo "[AWS] 복사본의 CLI 연결과 실행기 등록 기록"
RK=$(grep -E '^AIMBASE_RUNNER_API_KEY=' agent.env | cut -d= -f2-)
[ -n "$RK" ] || { echo "agent.env 에 AIMBASE_RUNNER_API_KEY 가 없습니다. ./deploy.sh axopm-init 을 먼저 실행하세요."; exit 1; }
{ printf "\\set rk '%s'\n\\set dir '%s'\n\\set oldh '%s'\n\\set newh '%s'\n" "$RK" "/home/appuser/.claude-accounts/$ACCOUNT" "$OLD_DB_HOST" "$NEW_DB_HOST"
  cat <<'SQL'
begin;
update connections
   set config = jsonb_set(jsonb_set(config, '{runner_api_key}', to_jsonb(:'rk'::text)), '{config_dir}', to_jsonb(:'dir'::text)),
       updated_at = now()
 where adapter = 'anthropic-cli' and config->>'agent_name' = 'cli-runner-axopm';
update connections
   set config = jsonb_set(config, '{system_prompt_override}',
                          to_jsonb(replace(config->>'system_prompt_override', 'host=''' || :'oldh' || '''', 'host=''' || :'newh' || ''''))),
       updated_at = now()
 where config->>'system_prompt_override' like '%' || :'oldh' || '%';
delete from agent_registry;
commit;
select 'CLI 연결 ' || count(*) filter (where config->>'config_dir' = :'dir') || '개 계정 폴더 바꿈, 59 주소 남은 연결 '
       || count(*) filter (where config::text like '%' || :'oldh' || '%') || '개'
  from connections;
SQL
} | psql_db "$TENANT_DB"

echo "[AWS] 업로드 파일"
docker run --rm -i -v /opt/axopm/aimbase/aimbase-storage:/s --entrypoint sh pgvector/pgvector:0.8.0-pg16 \
  -c "rm -rf /s/$TENANT && tar -xf - -C /s && chown -R 999 /s/$TENANT" < transfer/storage.tar

echo "[AWS] 문서 해석기, api 기동"
docker compose up -d rag-pipeline
wait_healthy rag-pipeline 300
docker compose up -d --no-deps --force-recreate api
wait_healthy api 300

if ! grep -Eq '^AIMBASE_RUNNER_SERVER_MCP_API_KEY=.+' agent.env; then
  echo "[AWS] 실행기 전용 키 발급"
  python3 - <<'PY' | curl -fsS -H 'Content-Type: application/json' -d @- http://127.0.0.1:8280/api/v1/auth/login \
    | python3 -c 'import json,sys; print("Authorization: Bearer " + json.load(sys.stdin)["data"]["access_token"])' > secrets/.auth-header
import json
print(json.dumps({"email": "platform-admin@aimbase.local", "password": open("secrets/admin-password").read().strip()}))
PY
  K=$(printf '{"name": "%s 실행기 MCP 키 (CR-221)", "domainApp": "axopm", "tenantId": "%s"}' "$TENANT" "$TENANT" \
    | curl -fsS -H @secrets/.auth-header -H 'Content-Type: application/json' -d @- http://127.0.0.1:8280/api/v1/platform/api-keys \
    | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["apiKey"])')
  printf 'AIMBASE_RUNNER_SERVER_MCP_API_KEY=%s\nAGENT_API_KEY=%s\n' "$K" "$K" >> agent.env
  echo "[AWS] 실행기 전용 키를 agent.env 에 넣음"
fi

if docker image inspect aimbase-aimbase-agent:latest >/dev/null 2>&1; then
  docker compose up -d --no-deps --force-recreate aimbase-agent
  wait_healthy aimbase-agent 180
else
  echo "[AWS] 실행기 이미지가 아직 없습니다. ./deploy.sh axopm-agent 로 올리세요."
fi

COUNTS=$(echo "select 'embeddings=' || (select count(*) from embeddings) || ' workflow_runs=' || (select count(*) from workflow_runs) || ' conversation_messages=' || (select count(*) from conversation_messages) || ' knowledge_sources=' || (select count(*) from knowledge_sources);" | psql_db "$TENANT_DB")
echo "[AWS] $COUNTS"
mkdir -p deploy-backup
echo "$STAMP 59 에서 받은 $TENANT 복원. $COUNTS" >> deploy-backup/tenant-copy.log
echo "[AWS] 복원 끝"
REMOTE

echo "[AWS] 자료 보내기"
dst "rm -rf $DST_DIR/transfer && mkdir -m 700 $DST_DIR/transfer"
dst_send "$WORK/tenant.dump" "$WORK/storage.tar" "$WORK/tenants.csv" "$WORK/subscriptions.csv" "$WORK/user_tenant_map.csv" \
  "$WORK/api_keys.csv" "$WORK/global_config.csv" "$WORK/master.sql" "$WORK/restore.sh" "$DST:$DST_DIR/transfer/"
dst "bash $DST_DIR/transfer/restore.sh '$ACCOUNT' '$TENANT' '$TENANT_DB' '$OLD_DB_HOST' '$NEW_DB_HOST' '$INFRA_COMPOSE' '$STAMP'" < /dev/null \
  | tee "$WORK/restore.log"
grep -q '^\[AWS\] 복원 끝$' "$WORK/restore.log" || { echo "서버 복원이 끝까지 돌지 않았습니다. 위 기록을 보세요."; exit 1; }

echo "옮김 완료. 59 에서 받기 시작한 시각 $STAMP 까지의 자료입니다."
