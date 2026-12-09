# CR-231: 운영 chaws bp-office 실행기와 연결 묶음

- 발번: 2026-12-09
- 원본 요구사항: `docs/origins/원본_요구사항_CR231_운영_chaws_bp_office_연결_20261209.md`
- 요청: bp-office CR-068(AWS 운영 배포 준비) 창. bp-office `docs/협업/aimbase_요청_CR-068_운영_bp-office_연결.md`
- 사용자 결정: 2026-12-09 07:23 「1」. 운영 api 를 main 그대로 올리고, 올린 뒤 기존 실행기 4개의 연결 시험을 다시 한다
- 앞 건: CR-158(59 bp-office 실행기), CR-162(운영 회사용 Aimbase), CR-173(운영 CS 실행기, 같은 틀), CR-210(Codex CLI 일꾼), CR-212(59 bp-office Codex 연결)
- 규모: 소. 운영 구성 파일, 운영 서버 배포 설정, 설치 스크립트만 바꾼다. 새 창구, 화면, 테이블, 마이그레이션, Java 변경 없음
- 상태: 완료

---

## 1. 배경

bp-office 운영 서버가 chaws 에 올라가고, AI 작업은 chaws Aimbase 로 보낸다. 59 에 해 둔 준비(테넌트 `bp_office`, 앱 키, 연결 묶음, 실행기)가 chaws 에는 없다.

## 2. 지금 (2026-12-09 07:15 부터 07:20, 읽기 전용)

| 순번 | 무엇 | 본 곳 |
|---|---|---|
| 1 | chaws 테넌트는 `bp_3plgw`, `bp_wes`, `bp_wms` 셋이다. CLI 허용 테넌트도 이 셋이다 | chaws `aimbase_master.tenants`, `global_config` |
| 2 | 운영 api 는 `b208e332`(12-05), 실행기 넷은 `980f4cb1`(11-16) 이다. 둘 다 CR-210(Codex 일꾼, `0e548b5f`)이 없고, 실행기 넷 모두 `codex` 명령이 없다 | chaws `deploy-backup/deployed.log`, `docker exec ... command -v codex`, `git merge-base` |
| 3 | `b208e332` 와 origin/main `4dc4ba19` 사이 api 소스 차이는 304개 파일이고 마이그레이션은 master 5개(V96 부터 V100), tenant 3개(V97 부터 V99)다 | `git diff b208e332 origin/main` |
| 4 | bp-postgres 는 망 `bp-infra_default` 에서 `bp-postgres`, `postgres` 두 이름으로 불린다. DB `bp_office` 가 있다 | chaws `docker inspect bp-postgres`, `pg_database` |
| 5 | bp-office 의 환경 파일은 `/home/ubuntu/projects/bp-fulfillment-infra/bp-infra/env/bp-office.env`(600)이고 `OFFICE_AIMBASE_TENANT_ID`, `OFFICE_AIMBASE_API_KEY` 가 아직 없다 | chaws 파일의 변수 이름만 |
| 6 | 59 `bp_office` 연결: Claude CLI `cli-runner-bp-office-work01`, `-work02`, `-work03`, `-001`(모두 `claude-sonnet-5-5`, `NATIVE`, 노출 도구 칸 없음), Codex `cli-runner-bp-office-codex-001`(`gpt-6-astra`, `AIMBASE`, 계정 폴더 `bp-office`). 묶음 `cli-runner-bp-office-rr`(ROUND_ROBIN, work01 부터 work03), `cli-runner-bp-office-codex`(PRIORITY, codex-001) | 59 `aimbase_bp_office.connections`, `connection_groups` |
| 7 | bp-office 워크플로우 23개는 묶음 `-rr` 16곳, `-codex` 4곳, 연결 `cli-runner-bp-office-001` 3곳(`bp-office-debate-fact-check`, `bp-office-calendar-conflict`, `bp-office-lead-report`)을 쓴다. 요청서에는 `-001` 이 없지만 없으면 세 워크플로우가 돌지 않는다 | bp-office `docs/자산/AI_워크플로우/*.json` |
| 8 | 소비앱 키(테넌트가 있는 키)는 그 테넌트의 관리자 권한을 받는다. 워크플로우 등록, 지식 소스 창구를 부를 수 있다 | `ApiKeyAuthenticationFilter.authenticate` |

## 3. 변경

| 순번 | 파일 | 변경 |
|---|---|---|
| 1 | `docker-compose.chaws.yml` | 실행기 `aimbase-agent-bp-office`. 테넌트 `bp_office`, 일꾼 3, Claude 프로세스 상한 3, Codex 프로세스 상한 2, `mem_limit 3g`, 망 default 와 `bp-infra_default`, 폴더 `claude-accounts-bp-office`, `codex-accounts-bp-office`, `workspace-bp-office`, 포트 8302와 8303(망 안, 59 와 같음). 이미지 이름 `aimbase-aimbase-agent-bp-office`. DB 접속값(PG*)은 두지 않는다. api 에 `workspace-bp-office` 를 같은 경로로 붙이고 `AIMBASE_WORKSPACE_RUNNER_BASES` 에 더한다(CR-187) |
| 2 | `deploy/servers/chaws.sh` | `chaws-init` 이 새 폴더 셋을 999 소유로 만든다. 배포 전 확인에 `aimbase-agent-bp-office`(폴더, 망, 키 파일) |
| 3 | `scripts/chaws-bootstrap.sh` | 대상 `bp-office`. `connections` 는 Claude 계정 묶음 `-rr`, 연결 `-001`, Codex 로그인이 있으면 Codex 연결 `-codex-001` 과 묶음 `-codex` 를 만든다. 새 단계 `codex-login`. `smoke` 는 실행기에서 `postgres:5432` 닿음, 소비앱 키로 워크플로우와 지식 소스 목록, 두 묶음의 대화를 본다. 노출 도구를 주지 않는 대상은 연결 설정에 `exposed_tools` 칸을 두지 않는다(다른 대상은 그대로) |

폴더를 나눈 까닭: `aimbase-agent`(bp_wms) 의 계정과 작업 폴더에는 지난 대화와 `claude_ro` 조회 결과가 남아 있다. bp-office 는 역할별 읽기 계정 비밀번호를 작업마다 실어 보내므로 다른 실행기와 대화 기록을 나눈다. CR-173 과 같은 까닭이다.

59 와 다른 점: 59 의 bp-office 실행기는 계정 폴더와 작업 폴더를 다른 실행기와 같이 쓴다. 운영은 나눈다. 연결 설정 값(모델, 도구 방식, 실행기 이름)은 같다.

## 4. 운영 반영 순서 (승인 뒤)

배포는 origin/main 기준(`CHAWS_COMMIT`)이다.

| 순번 | 할 것 | 운영 쓰기 |
|---|---|---|
| 1 | `CHAWS_COMMIT=<main> ./deploy.sh chaws-init` | 새 폴더 셋. 있는 파일은 그대로 |
| 2 | `CHAWS_COMMIT=<main> ./deploy.sh chaws-be` | api 를 main 으로. master, tenant 마이그레이션이 기동 때 돈다 |
| 3 | 기존 실행기 넷 연결 시험 | `bootstrap smoke` wms, wes-cs, wes-assist, 3plgw |
| 4 | `bootstrap admin bp-office` | CLI 허용 테넌트에 `bp_office` |
| 5 | `bootstrap tenant bp-office` | 테넌트, DB, 키(`agent-bp-office.env`, `secrets/bp-office-api-key`) |
| 6 | `CHAWS_COMMIT=<main> ./deploy.sh chaws-agent-bp-office` | 실행기 하나 기동 |
| 7 | 사람: `bootstrap token bp-office <계정>`(Claude 1년 토큰), `bootstrap codex-login bp-office`(ChatGPT 구독) | 계정 폴더 |
| 8 | `bootstrap connections bp-office` | 연결, 묶음 둘 |
| 9 | `bootstrap smoke bp-office` | 대화 두 번 |
| 10 | bp-office 환경 파일에 `OFFICE_AIMBASE_TENANT_ID`, `OFFICE_AIMBASE_API_KEY` | 서버 파일 한 개. 값은 화면에 찍지 않는다 |

## 5. 확인

### 5.1 로컬

운영 구성 파일과 설치 스크립트 사본을 포트 18241, 망 cr231-apps, cr231-bp-infra 로 바꿔 맥 도커에 띄웠습니다. bp-infra 쪽은 별칭 postgres, bp-postgres 를 단 빈 pgvector 컨테이너로 대신했습니다. 계정 토큰과 Codex 로그인 파일은 가짜 값을 넣었습니다.

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | compose 해석 | bp-office 실행기가 default, bp-infra 두 망에 붙고, api 에 작업 폴더 마운트와 RUNNER_BASES 항목이 들어감 |
| 2 | 실행기 이미지 | Codex 0.169.0 포함해 빌드됨 |
| 3 | server_init, server_check aimbase-agent-bp-office | 폴더 3종 생성, 검사 통과 |
| 4 | admin bp-office | CLI 허용 테넌트가 bp_wms,bp_office 가 됨 |
| 5 | tenant bp-office | 테넌트 bp_office 201, 실행기 키 2종과 소비앱 키가 파일에만 들어감 |
| 6 | 실행기 기동 | healthy, cli-runner-bp-office 로 등록됨 |
| 7 | connections bp-office (토큰 없음) | 토큰을 넣은 계정이 없다고 알리고 아무것도 만들지 않음 |
| 8 | connections bp-office (가짜 토큰과 로그인 파일) | cli-runner-bp-office-work01, -001, 묶음 -rr, -codex-001, 묶음 -codex 생성. exposed_tools 없음 |
| 9 | connections bp-office 다시 실행 | 겹쳐 만들지 않고 묶음 구성원만 맞춤 |
| 10 | 실행기에서 postgres:5432 | 이름이 풀리고 TCP 연결됨 |
| 11 | 소비앱 키로 workflows, knowledge-sources 조회 | 둘 다 200 |
| 12 | -rr 대화 | 가짜 토큰이라 cli_account_token_missing 으로 실패. 실행기까지 요청이 닿음 |
| 13 | -codex 대화 | Codex 가 api MCP 에 붙은 뒤 가짜 로그인 파일이라 인증 단계에서 실패. 실행기와 Codex 경로까지 닿음 |
| 14 | 회귀: tenant wes-cs, ACCOUNTS=work01 connections wes-cs | 연결 이름이 그대로이고 exposed_tools [bash, get_current_time] 이 들어감 |
| 15 | api 와 실행기의 작업 폴더 | 둘 다 /data/workspace-bp-office 를 같은 경로로 봄. 실행기 동시 처리 상한 3, Codex 2 |

실제 대화 응답은 운영에서 사람이 토큰과 Codex 로그인을 넣은 뒤 smoke 로 확인합니다.

### 5.2 운영

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | api 배포 | `2215c560`(PR #15 병합본), 12-09 16:07 |
| 2 | 기존 실행기 넷 연결 시험 | wes-assist, 3plgw 정상. wms 실패, wes-cs 500. 원인은 연결 모델 `claude-sonnet-4-5` 사용 중단이며 이번 배포와 무관하다. CR-232 로 고쳤다 |
| 3 | admin, tenant bp-office | CLI 허용 테넌트에 `bp_office`, 테넌트와 DB, 실행기 키(`agent-bp-office.env`), 소비앱 키(`secrets/bp-office-api-key`) |
| 4 | 실행기 배포 | `aimbase-agent-bp-office` `2215c560`, 12-09 16:20, healthy, `cli-runner-bp-office` 로 등록 |
| 5 | 사람 로그인 | Claude 1년 토큰 work01, Codex 계정 폴더 `bp-office`. work02 는 조직이 구독 사용을 막아 쓰지 않는다(CR-232) |
| 6 | connections bp-office (ACCOUNTS=work01) | `cli-runner-bp-office-work01`, `-001`, 묶음 `-rr`, `-codex-001`, 묶음 `-codex` 모두 201 |
| 7 | smoke bp-office | 실행기에서 `postgres:5432` 닿음, 소비앱 키로 workflows, knowledge-sources 200, `-rr` 대화 200(`claude-sonnet-5-5`), `-codex` 대화 200(`gpt-6-astra`) |
| 8 | bp-office 환경 파일 | `OFFICE_AIMBASE_TENANT_ID`, `OFFICE_AIMBASE_API_KEY` 를 더함. 값은 화면에 찍지 않았고 파일 권한 600 그대로. 앞 파일은 같은 폴더 `bp-office.env.bak-cr231` |

## 6. 회신 (bp-office CR-068 요청서 4절)

| 순번 | 항목 | 회신 |
|---|---|---|
| 1 | 테넌트와 키 | 테넌트 `bp_office`. 소비앱 키는 chaws `bp-infra/env/bp-office.env` 의 `OFFICE_AIMBASE_TENANT_ID`, `OFFICE_AIMBASE_API_KEY` 로 넣었다. 원본은 chaws `/home/ubuntu/aimbase/secrets/bp-office-api-key` |
| 2 | 묶음과 실행기 | 묶음 `cli-runner-bp-office-rr`(ROUND_ROBIN, 지금 구성원 `cli-runner-bp-office-work01` 하나), `cli-runner-bp-office-codex`(PRIORITY, `cli-runner-bp-office-codex-001`). 워크플로우 3개가 바로 쓰는 연결 `cli-runner-bp-office-001` 도 만들었다. 실행기 `aimbase-agent-bp-office`(`cli-runner-bp-office`)가 `bp-infra_default` 에 붙어 `postgres:5432` 에 TCP 로 닿는다. 역할 계정으로 실제 읽는지는 bp-office 첫 기동 마이그레이션이 계정을 만든 뒤 확인한다 |
| 3 | 소비앱 키 권한 | 테넌트 관리자 권한이라 워크플로우 등록(`POST /api/v1/workflows`)과 지식 소스 창구를 부를 수 있다. 운영에서 workflows, knowledge-sources 목록 조회 200 |
| 4 | CR 번호 | Aimbase CR-231 |

계정 추가: `-rr` 에 계정을 늘리려면 사람이 `bootstrap token bp-office <계정>` 으로 토큰을 넣고 `ACCOUNTS="<계정 목록>" bootstrap connections bp-office` 를 다시 돌린다. work02 는 넣지 않는다.

## 7. 경과

| 때 | 무엇 |
|---|---|
| 2026-12-09 07:13 | 요청 받음 |
| 2026-12-09 07:23 | 사용자 결정 「1」 |
| 2026-12-09 10:59 | 사용자 결정 「1」(로컬 시험을 마치고 운영 반영) |
| 2026-12-09 11:05 | 로컬 시험 완료 |
| 2026-12-09 16:06 | 사용자 결정 「승인」(PR #15 병합 뒤 운영 api 배포) |
| 2026-12-09 16:07 | 운영 api 배포, 기존 실행기 넷 시험. wms, wes-cs 실패는 CR-232 로 넘김 |
| 2026-12-09 16:20 | 운영 bp-office 테넌트, 실행기 배포 |
| 2026-12-09 18:47 | 사람 로그인 완료(Claude work01, Codex bp-office) |
| 2026-12-09 18:49 | 연결, 묶음 생성, smoke 통과, bp-office 환경 파일 반영. 완료 |
