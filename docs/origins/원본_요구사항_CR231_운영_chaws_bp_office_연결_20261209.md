# 원본 요구사항: CR-231 운영 chaws Aimbase 에 bp-office 연결 준비

- 받은 때: 2026-12-09 07:13, bp-office CR-068 창의 요청을 사용자가 이 창에 붙여 넣음
- 사용자 결정: 2026-12-09 07:23 「1」(운영 api 를 main 그대로 올리고 기존 실행기 4개 연결 시험을 다시 한다)
- 원문 경로: bp-office `docs/협업/aimbase_요청_CR-068_운영_bp-office_연결.md`

---

# 요청: CR-068 운영(chaws) Aimbase 에 bp-office 연결 준비

- **보내는 쪽(소비처)**: bp-office, CR-068(AWS 운영 배포 준비)
- **받는 쪽(제작)**: aimbase, chaws 운영
- **작성**: 2026-12-09, CR-068 워커
- **근거**: 사용자 2026-12-08 19:56:35 「aimbase도 aws용사용하면되고」. bp-office 운영은 chaws 에 떠 있는 Aimbase 를 같이 쓴다
- **언제 쓰나**: bp-office 운영 첫 배포(office.voomerang.kr) 뒤 AI 작업을 보내기 전. 서버와 화면은 이 회신 없이 먼저 기동한다
- **상태**: 요청

---

## 1. 왜

bp-office 운영 서버를 chaws 에 올린다. AI 작업(접수 건 분류, 과제 실행, 결정 토론, 계약서 교차 검토 등)은 chaws Aimbase 로 보낸다. 개발기 Aimbase 에 해 둔 bp-office 준비(회사, 앱 키, 연결 묶음, 실행기)가 chaws 에는 아직 없다.

## 2. 지금 상태 (2026-12-09 chaws 확인)

| 순번 | 내용 | 본 곳 |
|---|---|---|
| 1 | chaws Aimbase 는 api, 실행기 4개(기본, 3plgw, wes-assist, wes-cs), DB, Redis, 음성 변환이 돈다. bp-office 전용 실행기는 없다 | chaws `docker ps` |
| 2 | api 는 aimbase-apps 망에서 `aimbase-api` 로 불린다. bp-office 서버는 이 망에 붙어 `http://aimbase-api:8080` 으로 부른다 | aimbase-api-1 망 별칭, bp-infra `docker-compose.services.yml` |
| 3 | 실행기 4개는 bp-infra_default 망에도 붙어 있어 `postgres:5432` 에 닿는다 | 실행기 컨테이너 망 |
| 4 | bp-office DB 는 bp-postgres 안의 `bp_office` 다. AI 역할 읽기 계정 `office_ai_alex` 등 8개는 bp-office 첫 기동 마이그레이션이 만들고, 접속 정보(주소, DB, 계정, 비밀번호)는 bp-office 가 작업마다 실어 보낸다 | bp-office `AimbaseProperties.readDbConnectionOf`, chaws `env/bp-office.env` |
| 5 | bp-office 워크플로우 23개 가운데 클로드 작업은 연결 묶음 `cli-runner-bp-office-rr`, GPT 작업 4개는 `cli-runner-bp-office-codex` 로 돈다 | bp-office `docs/자산/AI_워크플로우/*.json` |
| 6 | 워크플로우 이름은 개발기와 같은 `bp-office-<작업>` 으로 운영 설정에 넣어 두었다 | bp-infra `docker-compose.services.yml` |

## 3. 요청

| 순번 | 내용 | 이유 |
|---|---|---|
| 1 | chaws Aimbase 에 회사 `bp_office` 와 bp-office 앱 키를 만든다 | 개발기와 같은 회사 이름이면 bp-office 설정이 같다 |
| 2 | 연결 묶음 `cli-runner-bp-office-rr`(클로드 CLI)과 `cli-runner-bp-office-codex`(Codex CLI)을 만들고 그 묶음이 쓸 실행기를 둔다 | 워크플로우 파일이 이 두 이름을 쓴다 |
| 3 | 2 의 실행기는 bp-infra_default 망에 붙어 `postgres:5432` 의 `bp_office` DB 를 읽을 수 있어야 한다 | AI 가 역할별 읽기 계정으로 bp-office 자료를 직접 읽는다 |
| 4 | bp-office 앱 키로 워크플로우 등록(`POST /api/v1/workflows`)과 지식 소스 창구를 부를 수 있게 한다 | 워크플로우 23개와 지식 자료는 bp-office 가 직접 올린다 |
| 5 | 만든 값은 문서와 화면에 쓰지 않고 chaws `bp-infra/env/bp-office.env` 에 `OFFICE_AIMBASE_TENANT_ID`, `OFFICE_AIMBASE_API_KEY` 로 더한다. 직접 넣기 어려우면 키를 둔 파일 위치를 회신한다 | 그 파일만 권한 600 으로 비밀값을 가진다 |

요청하지 않는 것:

- 워크플로우 등록과 지식 자료 올리기. bp-office 가 받은 앱 키로 한다.
- AI 역할 읽기 계정과 비밀번호. bp-office 가 만들고 작업마다 실어 보낸다.

## 4. 회신 바라는 것

1. 회사 이름, 키를 넣은 곳
2. 두 연결 묶음과 실행기 이름, 실행기가 `postgres:5432` 에 닿는지
3. 앱 키로 워크플로우 등록과 지식 소스 창구를 부를 수 있는지
4. 만드는 CR 번호
