# CR-237: 설치 묶음의 bp-office 첫 준비

- 발번: 2026-12-10
- 원본 요구사항: `docs/origins/원본_요구사항_CR237_설치_묶음의_bp_office_첫_준비_20261210.md`
- 요청: bp-office CR-066 작업 16-1. bp-office `docs/협업/aimbase_요청_CR-066_설치_묶음의_bp-office_첫_준비.md`(2026-12-06). 회사 구분 컨타 bp-office-62120 이 이 창을 열었다
- 사용자 결정: 2026-12-06 17:26:17 「1」(Aimbase 에는 설치 스크립트의 bp-office 대상 하나만 요청), 2026-12-10 19:24:51 「1=1」(이 창이 맡음)
- 앞 건: CR-161(연결 묶음 `cli-runner-bp-office-rr`), CR-196(실행기 계정 1년 토큰), CR-215(회사 시스템 연결), CR-217(회사 준비 창구), CR-231(운영 chaws bp-office 실행기와 연결 묶음)
- 규모: 중. 실행기 계정 인증 규칙(BIZ-283)에 API 키를 둔 계정 폴더가 더해지고, bp-office 와 맺는 설치 계약이다. 새 창구, 화면, 테이블, 마이그레이션 없음
- 상태: 완료 (2026-12-11. dev 반영, 맥 로컬 확인. API 키로 받는 실제 답은 사용자 결정으로 확인하지 않음)

---

## 1. 배경

설치형은 회사마다 bp-office 와 함께 Aimbase 도 새로 세운다. 빈 Aimbase 에 bp-office 가 AI 작업을 보내려면 첫 관리자, bp-office 테넌트, 앱 키와 실행기 키, AI 모델 연결과 연결 묶음이 있어야 한다. 요청서는 이 일을 Aimbase 설치 방법의 bp-office 대상으로 두고, bp-office 설치 묶음은 결과 키만 받아 쓰게 해 달라고 한다. 설치하는 회사에 Claude 구독 계정 로그인이 없고 Claude API 키만 있을 수 있다.

## 2. 지금 (2026-12-10 origin/dev 79fee7f5 소스, 실행하지 않음)

| 순번 | 무엇 | 본 곳 |
|---|---|---|
| 1 | 요청서 이후 CR-231(12-09)이 설치 스크립트에 대상 `bp-office` 를 더했다. 테넌트 `bp_office`, 실행기 `aimbase-agent-bp-office`(`cli-runner-bp-office`), 비밀값 파일 `agent-bp-office.env`, 소비앱 키 `secrets/bp-office-api-key` | `scripts/chaws-bootstrap.sh` 13 ~ 14행, 105 ~ 117행 |
| 2 | `admin` 은 첫 관리자를 SQL 로 넣고(비밀번호는 만들어 `secrets/admin-password`), CLI 허용 테넌트에 `bp_office` 를 더한다. 이미 있으면 건너뛴다 | 같은 파일 188 ~ 201행 |
| 3 | `tenant` 는 테넌트와 DB 를 만들고(테넌트 관리자 비밀번호 `secrets/bp_office-admin-password`), 실행기 호출 키와 실행기 전용 키를 `agent-bp-office.env` 에, 소비앱 키를 `secrets/bp-office-api-key` 에 쓴다. 이미 있으면 건너뛴다 | 같은 파일 212 ~ 268행 |
| 4 | `connections` 는 실행기 계정 폴더 가운데 1년 토큰 파일이 있는 계정마다 연결을 만들고 묶음 `-rr`, 연결 `-001`(계정 `WIDGET_ACCOUNT`, 기본 work01)을 만든다. Codex 로그인이 있으면 `-codex-001` 과 묶음 `-codex` 도 만든다. 토큰을 넣은 계정이 없으면 아무것도 만들지 않고 멈춘다 | 같은 파일 272 ~ 350행, 352 ~ 384행 |
| 5 | 실행기는 Claude 계정을 계정 폴더의 1년 토큰(`sk-ant-oat01-`)으로만 띄운다. 실행기 환경에 `ANTHROPIC_API_KEY` 가 있어도 CLI 에 넘기지 않는다 | `cli-runner/.../ClaudeAccountToken.java` 20 ~ 47행, `ClaudeCliWorker.java` 386 ~ 387행 |
| 6 | API 연결(Claude API 어댑터)의 LLM_CALL 단계는 도구 없이 한 번 답한다. 회사 시스템 조회 범위(`db_connections`)를 주어도 무시한다 | `workflow/step/LlmCallStepExecutor.java` 246 ~ 253행, 829행 |
| 7 | bp-office 워크플로우는 24개다. 묶음 `-rr` 17개, 연결 `-001` 3개, 묶음 `-codex` 4개. 이 가운데 6개(업무 배정 제안, 입찰 검토, 토론 사실 확인, 접수 조사, 리드 보고, 과제 실행)는 지시문이 CLI 의 bash 로 psql 을 불러 bp-office DB 를 읽는다. 회사 시스템 조회 범위를 쓰는 워크플로우는 아직 없다 | bp-office `docs/자산/AI_워크플로우/*.json` |
| 8 | 소비앱 키(테넌트에 묶인 키)는 그 테넌트의 관리자 권한을 받는다. 지식 소스 창구(만들기, 파일 올리기, 글 넣기, 문서 지우기, 검색)는 별도 권한 검사가 없다 | CR-231 2절 8, `api/KnowledgeController.java` 104 ~ 284행 |

### 2.1 요청서 2절(12-06 소스)과 달라진 곳

| 순번 | 요청서 2절 | 지금 |
|---|---|---|
| 1 | 대상은 wms, 3plgw 둘이다 | wms, wes-cs, wes-assist, 3plgw, bp-office 다섯이다. 요청 3절 1(첫 관리자, CLI 허용 테넌트, 테넌트, 앱 키, 실행기 키, 다시 부르면 건너뜀)은 CR-231 이 이미 했다 |
| 2 | connections 는 CLI 계정마다 연결과 ROUND_ROBIN 묶음 | 그대로이고 연결 `-001`, Codex 연결과 묶음이 더해졌다. Claude API 키만 있는 설치를 받는 길은 없다(2절 4, 5) |

## 3. 남은 일

1. 요청 3절 3: Claude API 키만 있는 설치에서 bp-office 워크플로우가 도는 연결과 묶음 `-rr`, `-001`
2. 요청 3절 2: Claude API 키를 설치 설정(환경변수)으로 받는 곳. 만든 키를 내주는 파일은 2절 3 그대로
3. 회신 4절 1 ~ 4

## 4. 결정: API 키만 있는 설치의 Claude 연결 (2026-12-10 19:30 ① 승인, 컨타 위임)

| 순번 | 방식 | 워크플로우 | 잃는 것 |
|---|---|---|---|
| ① (권장) | 실행기가 Claude 계정 폴더에 API 키를 둔 계정도 받아 CLI 를 그 API 키로 띄운다. 설치 단계가 설치 설정의 Claude API 키를 실행기 계정 폴더 하나에 넣고, 그 계정으로 연결과 묶음 `-rr`, 연결 `-001` 을 만든다. 실행기는 서버의 도커 컨테이너라 맥이 없어도 된다 | Claude 워크플로우 20개가 지금과 같은 실행기 길로 돈다. bp-office DB 읽기(6개)와 회사 시스템 읽기(CR-215)가 그대로 된다 | 실행기 소스를 고치므로 설계 캐스케이드가 먼저다(규모 중: 실행기 계정 인증 규칙 BIZ-283 이 바뀌고 저장소 간 설치 계약이다). 설치 묶음은 새 판 실행기 이미지를 쓴다 |
| ② | 실행기를 고치지 않고 Claude API 어댑터 연결로 묶음 `-rr` 과 연결 `-001` 을 만든다 | DB 를 읽지 않는 14개는 돈다 | DB 를 읽는 6개가 bp-office 자료를 못 읽고, 회사 시스템 읽기도 안 된다(2절 6). 요청 3절 3 「워크플로우가 돈다」 를 다 지키지 못한다 |

두 방식 모두 같은 것: GPT 작업 4개(묶음 `-codex`)는 Codex 로그인(`codex-login` 단계, ChatGPT 구독)이 있어야 돈다. 설치 설정에 Claude API 키만 있으면 이 4개는 돌지 않는다. OpenAI API 키로 Codex 를 띄우는 길은 이번 요청에 없어 만들지 않고 회신에 적는다.

## 5. 설계

### 5.1 실행기: API 키를 둔 계정 폴더 (PRD-694, BIZ-352)

- 계정 폴더에 `api-key.json` `{"api_key": "<sk-ant-api 로 시작하는 값>", "issued_at": "<ISO-8601>"}` 를 권한 600 으로 둔다. 기한 칸은 없다. API 키는 날짜로 끝나지 않는다
- 값이 `sk-ant-api` 로 시작하지 않거나 공백이 있거나 파일을 읽지 못하면 그 파일은 없는 것으로 본다
- 실행기가 CLI 를 띄울 때 계정 폴더로 인증을 고른다

| 순번 | 1년 토큰(`oauth-token.json`) | API 키(`api-key.json`) | 실행기 |
|---|---|---|---|
| 1 | 있음 | 없음 | 지금과 같다(BIZ-283). 기한이 지났으면 `cli_account_token_expired` |
| 2 | 없음 | 있음 | CLI 환경 `ANTHROPIC_API_KEY` 에 그 값을 넣고 `CLAUDE_CODE_OAUTH_TOKEN`, `ANTHROPIC_AUTH_TOKEN`, `CLAUDE_CODE_USE_BEDROCK`, `CLAUDE_CODE_USE_VERTEX`, `CLAUDE_CODE_USE_FOUNDRY` 는 뺀다 |
| 3 | 있음 | 있음 | `cli_account_auth_conflict:<계정 폴더>` 로 거절하고 CLI 를 띄우지 않는다. 기한이 지난 토큰도 있음으로 본다 |
| 4 | 없음 | 없음 | 지금과 같다. `cli_account_token_missing:<계정 폴더>` |

- `cli_account_auth_conflict` 는 토큰 실패와 같이 다룬다. 연결 묶음은 그 멤버를 5분 빼고 다음 멤버로 넘기고, 단일 연결 비실시간 요청은 503 에 그 머리 그대로(BIZ-128, BIZ-283)
- 키 값은 기록, 응답, 실패 메시지, 명령 인자에 싣지 않는다
- 실행기 내장 공장(`ClaudeCliAdapterConfig`)과 실행기 공장(`RunnerAutoConfiguration`) 둘 다 같은 규칙이다
- 바꾸지 않는 것: 1년 토큰 넣기 창구와 그 확인 질문(CR-196), 토큰 조회 `GET /v1/account-token`, 만료 알림, Codex 일꾼. API 키 계정 폴더는 토큰 조회에 `present: false` 로 답하고 만료 알림을 받지 않는다

### 5.2 설치 스크립트 (PRD-695)

`scripts/chaws-bootstrap.sh`

| 순번 | 단계 | 바뀌는 것 |
|---|---|---|
| 1 | `api-key <대상>` (새 단계) | 설치 설정 환경변수 `CLAUDE_API_KEY` 를 실행기 계정 폴더 `API_KEY_ACCOUNT`(기본 `api`)의 `api-key.json` 에 적는다. 값은 표준 입력으로 실행기 컨테이너에 넘기고 명령 인자, 화면, 기록에 싣지 않는다. 모양이 틀리면 아무것도 쓰지 않고 멈춘다. 같은 값이 이미 있으면 건너뛰고 다른 값이면 바꾼다. 환경변수가 없을 때 파일이 있으면 건너뛰고 없으면 멈춘다. 그 폴더에 1년 토큰 파일이 있으면 멈춘다(5.1 의 3) |
| 2 | `connections` | 계정 목록이 1년 토큰 파일 또는 API 키 파일이 있는 폴더다. 연결 `-001` 의 계정은 `WIDGET_ACCOUNT` 를 주면 그것, 아니면 목록에 work01 이 있으면 work01, 없으면 목록의 첫 계정이다. 두 가지 계정이 다 있으면 모두 묶음 `-rr` 에 들고 번갈아 쓴다. 한쪽만 쓰려면 `ACCOUNTS` 로 준다 |
| 3 | `smoke bp-office` | 묶음 `-codex` 가 없으면(Codex 로그인 전) 그 대화 시험을 건너뛰고 알린다 |

bp-office 설치 묶음의 첫 준비 순서(빈 Aimbase):

| 순번 | 할 것 | 남는 것 |
|---|---|---|
| 1 | api 기동. master 마이그레이션은 기동 때 돈다 | |
| 2 | `admin bp-office` | 첫 관리자 `platform-admin@aimbase.local`, 비밀번호 `secrets/admin-password`. CLI 허용 테넌트에 `bp_office` |
| 3 | `tenant bp-office` | 테넌트 `bp_office` 와 DB, 테넌트 관리자 비밀번호 `secrets/bp_office-admin-password`, 실행기 키 둘 `agent-bp-office.env`, 앱 키 `secrets/bp-office-api-key` |
| 4 | 실행기 `aimbase-agent-bp-office` 기동 | 3 의 `agent-bp-office.env` 를 읽는다 |
| 5 | `api-key bp-office` (환경에 `CLAUDE_API_KEY`) | 계정 폴더 `api` 의 API 키 |
| 6 | (있으면) 사람이 `token bp-office <계정>`, `codex-login bp-office` | 1년 토큰, Codex 로그인 |
| 7 | `connections bp-office` | 연결 `cli-runner-bp-office-api`(또는 토큰 계정마다), `-001`, 묶음 `-rr`. Codex 로그인이 있으면 `-codex-001`, 묶음 `-codex` |
| 8 | `smoke bp-office` | 실행기에서 `postgres:5432`, 앱 키로 워크플로우와 지식 소스 목록, 묶음 대화 |

다시 불러도 이미 된 일은 건너뛴다(2 ~ 8).

배치 약속: 서버 폴더에 `api.env` 가 있어야 chaws 배치로 돈다. compose 서비스 이름은 `db`(PostgreSQL, 사용자 `platform`, master DB `aimbase_master`), `api`(호스트 `127.0.0.1:8280`), `aimbase-agent-bp-office`, 앱 망 `aimbase-apps` 이다. `docker-compose.chaws.yml` 과 같은 이름이다. 실행기가 bp-office DB 를 psql 로 읽으려면 실행기가 그 DB 에 닿는 망에 있어야 한다(chaws 는 `bp-infra_default` 의 `postgres:5432`).

### 5.3 범위 밖

| 순번 | 무엇 | 까닭 |
|---|---|---|
| 1 | API 키를 넣는 창구와 관리 화면 칸 | 요청은 설치 설정으로 받는 것이다. 관리 화면의 1년 토큰 칸에는 API 키 계정 폴더가 「토큰 없음」 으로 보인다. 운영형 배치(chaws)에는 관리 화면이 없다 |
| 2 | OpenAI API 키로 Codex 띄우기 | 요청에 없다. GPT 작업 4개는 Codex 로그인(ChatGPT 구독)이 있어야 돈다 |
| 3 | 개발기, 운영 반영 | 브리핑. 설치 묶음이 새 판 이미지를 쓴다 |
| 4 | 워크플로우 등록, 지식 자료, 회사 시스템 연결, 회사 준비 창구 | 요청서 3절 |

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | API 키는 기한이 없어 만료로 거절하지 않는다. 회사가 키를 폐기하면 CLI 가 인증 실패로 끝나고 그 오류가 단계 실패로 남는다. 새 키로 `api-key` 를 다시 부르면 파일을 바꾸고, 떠 있는 일꾼은 다음에 새로 띄울 때 새 키를 쓴다 | IT-46-004 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | `CLAUDE_API_KEY` 가 비었고 파일도 없으면 `api-key` 가 멈춘다. 모양이 틀린 값은 쓰지 않는다. 계정 폴더에 두 파일 다 없으면 지금처럼 `cli_account_token_missing`. 계정이 하나도 없으면 `connections` 가 지금처럼 아무것도 만들지 않고 멈춘다 | IT-46-002, IT-46-003 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | 계정 폴더 하나를 여러 일꾼이 같이 써도 API 키는 1년 토큰처럼 갱신이 어긋나지 않는다. 같은 폴더에 1년 토큰과 API 키를 함께 두면 `cli_account_auth_conflict` 로 거절한다 | IT-46-005 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | 설치 단계는 다시 불러도 이미 된 일을 건너뛴다. `api-key` 가 파일을 쓰다 멈추면 임시 파일만 남고 쓰던 파일은 그대로다. 실행기가 꺼져 있으면 `api-key`, `connections` 가 컨테이너를 찾지 못하고 멈춘다 | IT-46-001, IT-46-002 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | 1년 토큰 계정은 지금과 같다(CR-196). 토큰 목록과 만료 알림은 API 키 계정 폴더를 토큰 없음으로 보고 알림을 보내지 않는다. 회사별 계정 폴더(CR-217)도 같은 규칙으로 API 키 파일을 읽지만 그 폴더에 API 키를 넣는 창구는 없다. 다른 대상(wms, wes-cs 등)의 `-001` 은 work01 이 목록에 있으면 지금과 같다 | IT-46-006 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 해당 없음. 화면을 바꾸지 않는다 | - |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | bp-office 와의 설치 약속 1판(7절). 단계 이름, 설치 설정 `CLAUDE_API_KEY`, 내주는 파일 이름, compose 이름이 바뀌면 bp-office 설치 안내서와 설치 설정 목록(CR-066 작업 16-1)이 따라 바뀐다 | - |
| 8 | 이 CR 이 따라야 하는 기존 규칙(업무 규칙 번호, 상태 전이, 계약, 승인 문구)은 무엇이고 그대로 되나 | BIZ-283(인증 순서에서 앞서는 값은 CLI 에 넘기지 않음, 값은 기록에 싣지 않음): API 키 계정도 같다. BIZ-128(묶음은 계정 실패만 넘김): 충돌을 계정 실패에 더한다. BIZ-099(CLI 허용 테넌트): `admin` 이 지금처럼 넣는다. BIZ-100(run 당 워커 상한): 그대로 | 6.1 |

## 6. 시험

### 6.1 단위시험 (T3-5)

| TC ID | 시나리오 | 기대 |
|---|---|---|
| TC-TOK-028 | 계정 인증 고르기: 토큰만 / API 키만 / 둘 다 / 둘 다 없음 / API 키 모양 틀림 / 기한 지난 토큰과 API 키 | 토큰 / API 키 / `cli_account_auth_conflict:<폴더>` / `cli_account_token_missing:<폴더>` / missing / conflict |
| TC-TOK-029 | 워커 환경: API 키 계정을 가짜 CLI 로 띄움, 실행기 환경에 CLAUDE_CODE_OAUTH_TOKEN 등 다섯 | CLI 환경 ANTHROPIC_API_KEY 가 그 값, CLAUDE_CODE_OAUTH_TOKEN 과 네 값 없음. 명령 인자와 실패 메시지에 값 없음 |
| TC-TOK-030 | 두 공장: 실행기 공장과 내장 공장에 API 키 계정 / 충돌 계정 | 워커를 만들고 API 키를 넘김 / 워커를 만들지 않고 conflict |
| TC-TOK-031 | 묶음과 단일 연결: w01 이 `cli_account_auth_conflict` / 단일 연결 비실시간 | w02 로 넘기고 w01 은 5분 빠짐 / 503 에 그 머리 |

### 6.2 통합 시험항목

FlowGuard AIMBASE 영역 46 「설치 묶음 첫 준비」 에 저장했다(2026-12-18, TR-002, 백로그 BL-011 완료). 3차 회차 서버 판정에서 여섯 항목의 기대결과 40줄이 모두 충족이다. 시험 구성과 실행 방법은 `tools/testbook/install-first/README.md` 에 있다.

| 순번 | 구분 | 무엇 | 기능 ID | 시험항목 |
|---|---|---|---|---|
| 1 | 정상 | 빈 Aimbase 에서 `admin`, `tenant`, 실행기 기동, `api-key`, `connections` 를 차례로 부르고 한 번 더 모두 부른다. 두 번째는 모두 건너뛴다 | PRD-695 | IT-46-001 |
| 2 | 예외 | `CLAUDE_API_KEY` 없음(파일 없음) / 모양 틀림 | PRD-695 | IT-46-002 |
| 3 | 정상 | API 키 계정만 있는 bp-office 테넌트에서 묶음 `-rr` 로 워크플로우 LLM_CALL 이 돌고 실행기 CLI 가 API 키로 인증한다 | PRD-694 | IT-46-003 |
| 4 | 정상 | `CLAUDE_API_KEY` 를 다른 값으로 다시 `api-key` 하면 파일이 바뀌고 다음 일꾼이 새 값을 쓴다 | PRD-694, 695 | IT-46-004 |
| 5 | 예외 | 같은 계정 폴더에 1년 토큰과 API 키가 함께 있으면 `api-key` 가 멈추고, 실행기는 conflict 로 거절한다 | BIZ-352 | IT-46-005 |
| 6 | 정상 | 앱 키로 지식 소스 만들기, 파일 올리기, 글 넣기, 문서 지우기, 소스 지정 검색 | 요청서 4절 3 | IT-46-006 |

### 6.3 로컬 확인 (2026-12-10, 맥 로컬)

시험 compose `cr237`(빈 DB 컨테이너, api, 실행기 `aimbase-agent-bp-office`, bp-office DB 대역)에 이 가지의 jar 로 만든 이미지를 띄우고 설치 스크립트 사본(api 포트만 바꿈)을 불렀다. 개발기와 운영에는 돌리지 않았다. Claude API 키는 맥 로컬 tenant_dev 연결의 키를 시험 실행기 계정 폴더에만 넣었다.

| 순번 | 6.2 | 결과 |
|---|---|---|
| 1 | 1 | `admin`, `tenant`, 실행기 기동(`cli-runner-bp-office` 등록), `api-key`(넣음), `connections`(연결 `cli-runner-bp-office-api`, `-001`, 묶음 `-rr`) 차례로 됨. 두 번째는 모두 건너뜀. Codex 연결과 묶음은 Codex 로그인이 없어 만들지 않음. 통과 |
| 2 | 2 | 환경변수도 파일도 없으면 멈춤, 1년 토큰 모양 값이면 멈추고 파일을 만들지 않음. 환경변수 없이 파일만 있으면 건너뜀. 파일 권한 600. 통과 |
| 3 | 3 | 묶음 `-rr` 대화와, 앱 키로 올린 한 단계 워크플로우(LLM_CALL, 묶음 `-rr`, 지시문에 psql 접속)가 실행기 CLI 를 API 키로 띄워 Claude 에 닿음. 시험 키 잔액이 없어 「Credit balance is too low」 로 끝남(가짜 키는 「Invalid API key」). 실제 답과 psql 읽기는 확인하지 않았다(2026-12-11 06:22 사용자 「api키 시험은 안할건데요」). 실행기가 API 키로 Claude 에 닿는 것까지 확인 |
| 4 | 4 | 다른 값으로 `api-key` 하면 「바꿈」, 다음 대화가 새 값을 씀(가짜 키 「Invalid API key」, 되돌리면 「Credit balance is too low」). 통과 |
| 5 | 5 | 같은 폴더에 1년 토큰 파일을 두면 `api-key` 가 멈춤. 단일 연결 대화 503 `cli_account_auth_conflict:/home/appuser/.claude-accounts/api`, 묶음 대화 503 `connection_group_unavailable`. 통과 |
| 6 | 6 | 앱 키로 소스 만들기 201, 파일 올리기 200, 문서 지우기 200. 글 넣기 503(RAG 처리 서비스 없음), 소스 지정 검색 503(임베딩 없음). 키 없이 부르면 401. 권한은 통과, 글 넣기와 검색은 7절 3 |
| 7 | `smoke` | 실행기에서 `postgres:5432` 닿음, 앱 키로 워크플로우와 지식 소스 목록 200, 묶음 `-codex` 는 없어서 건너뜀 |

단위시험: 새 시험 10건 통과. 전체 cli-runner 175, aimbase-agent 73, platform-core 2335 건 가운데 실패는 이 건과 무관한 `HttpRequestToolTest` 1건이고 다시 돌리면 통과한다.

## 7. 회신 (요청서 4절, 구현과 로컬 확인 뒤 채운다)

| 순번 | 항목 | 회신 |
|---|---|---|
| 1 | 대상, 단계, 설치 설정, 파일 | 대상 `bp-office`. 단계와 순서는 5.2. 설치 설정은 `CLAUDE_API_KEY`(선택, `ACCOUNTS`, `WIDGET_ACCOUNT`, `API_KEY_ACCOUNT`). 내주는 파일: 앱 키 `secrets/bp-office-api-key`(테넌트 `bp_office`), 첫 관리자 비밀번호 `secrets/admin-password`, 테넌트 관리자 비밀번호 `secrets/bp_office-admin-password`. 실행기 키 `agent-bp-office.env` 는 실행기가 읽고 bp-office 가 옮길 것은 없다 |
| 2 | API 키만 있는 설치 | API 키 계정의 연결과 묶음 `-rr`, 연결 `-001` 은 1년 토큰 계정과 같은 실행기 길로 돈다. LLM 단계, 지시문의 psql 로 bp-office DB 읽기(실행기가 그 DB 에 닿는 망에 있어야 한다), 회사 시스템 읽기(CR-215)가 그대로다. GPT 작업 4개(묶음 `-codex`)는 Codex 로그인(`codex-login`, ChatGPT 구독)이 있어야 돌고 Claude API 키만으로는 돌지 않는다. 이때 `connections` 는 Codex 연결과 묶음을 만들지 않고 `smoke` 는 그 시험을 건너뛴다 |
| 3 | 앱 키로 지식 소스 창구 | 앱 키로 다섯 창구를 부를 권한이 있다(401, 403 없음). 만들기, 파일 올리기, 문서 지우기는 된다. 글 넣기와 소스 지정 검색, 올린 파일을 문서로 나누는 일은 RAG 처리 서비스(`rag-pipeline`, api 설정 `RAG_MCP_ENABLED=true`, `RAG_MCP_URL`) 또는 OpenAI 임베딩(`OPENAI_API_KEY`)이 설치에 있어야 한다. 없으면 글 넣기 503 「RAG sidecar is not available」, 검색 503 「EmbeddingModel not available」 이다. chaws 배치(`docker-compose.chaws.yml`)는 RAG 처리 서비스를 두지 않고 `RAG_MCP_ENABLED=false` 이며 compose 에 `OPENAI_API_KEY` 도 없다(서버의 `api.env` 는 보지 않았다). 설치 묶음에 지식 자료를 쓰려면 둘 가운데 하나를 설치에 더해야 한다 |
| 4 | CR 번호, dev 반영 | CR-237. dev 반영 2026-12-10 19:59(`c24f6750`). 설치 묶음은 이 판 이후로 만든 api, 실행기 이미지를 써야 한다 |

## 8. 진행 기록

| 일시 | 내용 |
|---|---|
| 2026-12-10 19:26 | 착수. origin/dev 79fee7f5 로 요청서와 CR-231 겹침 확인, 결정 요청 |
| 2026-12-10 19:30 | ① 승인(컨타 위임). 규모 중, 설계 캐스케이드 |
| 2026-12-10 19:36 | 설계 캐스케이드: T1-1 v7.43, T1-3 v5.48, T1-7 v3.55, T3-2 v7.47, T3-5 v4.53, 운용 가이드 v3.57.0, CR_변경_이력. 통합 시험항목은 FlowGuard 연결 실패로 저장 대기 |
| 2026-12-10 19:50 | 구현: 실행기 계정 인증 고르기(`ClaudeAccountAuth`), 두 공장, 묶음 계정 실패 머리, 설치 스크립트 `api-key` 단계와 계정 고르기, API 가이드 v3.53.1 |
| 2026-12-10 19:55 | 로컬 확인(6.3). 실제 답은 잔액 있는 시험 키를 기다림 |
| 2026-12-10 19:59 | dev 반영(`c24f6750`, CR-238 기록 위로 다시 올림) |
| 2026-12-11 06:22 | 잔액 있는 시험 키로 실제 답 확인은 하지 않기로 함(사용자, 컨타 전달). 확인 마감 |
| 2026-12-11 06:25 | 정리: 시험 compose `cr237` 의 컨테이너, DB 볼륨, 망, 이미지 삭제. 시험 키가 git 이력, 작업 폴더, 컨테이너 기록, 대화 기록에 없음을 확인. 시험 실행기 계정 폴더의 키 파일은 삭제 명령이 막혀 사용자 삭제로 넘김 |
| 2026-12-18 01:08 | 통합 시험항목 6건 저장(IT-46-001 ~ 006)과 3차 회차 서버 판정, 모두 충족(TR-002). 문서 검색 서버를 함께 기동해 글 넣기와 소스 지정 검색까지 확인했다 |
