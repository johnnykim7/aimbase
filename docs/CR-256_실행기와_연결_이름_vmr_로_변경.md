# CR-256 실행기와 연결 이름 vmr 로 변경

> 상태: 완료 (59 와 운영 chaws 모두 새 이름으로 반영. 2026-12-23 회의 호출과 AI 작업을 새 실행기가 처리한 것까지 확인. 결과는 실행표 `docs/기록/CR-256_운영_반영_실행표_20261223.md` 2.1. 운영 회의록 작업 확인은 BL-018, 운영 옛 이름 삭제는 BL-019 로 백로그에 등록)
> 요청: vmr-ai-office CR-133 창, `bp-office/docs/협업/CR-133_요청_Aimbase_실행기와_연결_이름변경_20261221.md`
> 결정: 사용자 2026-12-21 06:07 「5=1」(AI 도우미, 조회 위임, 회의 연결과 실행기 이름을 모두 vmr 앞머리로)
> 회신: `docs/협업/CR-256_회신_CR-133_실행기와_연결_이름변경_20261221.md`
> 규모: 소(배포 설정과 등록 스크립트. API, DB 구조, 권한, 화면은 바뀌지 않는다)

## 1. 배경

bp-office 를 vmr-ai-office(AI 오피스)와 vmr-office(부메랑 오피스) 두 레포로 나눴다(CR-095, CR-133). 두 앱이 Aimbase 에 등록한 실행기와 연결 이름을 레포 이름과 같은 규칙으로 바꾼다. 테넌트 `bp_office`, Aimbase 키 이름 `bp-office`(소비앱 키, 회사 준비 키), 이미 넣은 지식 자료와 작업 세션의 앞머리(`bp-office-knowledge-`, `bp-office-work-`)는 바꾸지 않는다.

## 2. 바꿀 이름

| 순번 | 대상 | 옛 이름 | 새 이름 | 만드는 곳 |
|---|---|---|---|---|
| 1 | 실행기 | `cli-runner-bp-office` | `cli-runner-vmr-ai-office` | compose |
| 2 | 실행기 컨테이너, 이미지 | `aimbase-agent-bp-office`, `aimbase-aimbase-agent-bp-office` | `aimbase-agent-vmr-ai-office`, `aimbase-aimbase-agent-vmr-ai-office` | compose |
| 3 | chaws 실행기 폴더와 비밀값 파일 | `claude-accounts-bp-office`, `codex-accounts-bp-office/bp-office`, `company-accounts-bp-office`, `workspace-bp-office`, `agent-bp-office.env` | 같은 꼴로 `vmr-ai-office` | bootstrap `copy-accounts` |
| 4 | 59 Codex 계정 폴더 | `codex-accounts/bp-office` | `codex-accounts/vmr-ai-office` | bootstrap `copy-accounts` |
| 5 | chaws 작업 폴더 설정 | `cli-runner-bp-office=/data/workspace-bp-office` | `cli-runner-vmr-ai-office=/data/workspace-vmr-ai-office` 추가 | compose |
| 6 | 배포 대상 | `agent-bp-office`, `chaws-agent-bp-office` | `agent-vmr-ai-office`, `chaws-agent-vmr-ai-office` | deploy.sh, chaws.sh |
| 7 | 업무 연결과 묶음 | `cli-runner-bp-office-<계정>`, `-001`, `-rr`, `-codex-001`, `-codex` | `cli-runner-vmr-ai-office-` 같은 꼴 | bootstrap `connections` |
| 8 | AI 도우미 연결과 묶음 | `bp-office-ai-assistant`, `-<계정>`, `-rr` | `vmr-ai-office-ai-assistant` 같은 꼴 | bootstrap `assistant`(새 단계) |
| 9 | 회의 도우미 연결과 묶음 | `bp-office-conference-<계정>`, `-rr` | `vmr-ai-office-conference-` 같은 꼴 | bootstrap `conference` |
| 10 | AI 오피스 조회 위임 연결 | `bp-office-api` | `vmr-ai-office-api` | bootstrap `assistant` |
| 11 | 공용 실행기 지정 | `bp_office / cli-runner-bp-office` | `bp_office / cli-runner-vmr-ai-office` | bootstrap `prepare` |

소비앱이 만드는 것: 부메랑 오피스 조회 위임 연결 `vmr-office-api`, 회의 조회 연결 `vmr-office-conference-api`, 두 앱의 작업 정의(`vmr-ai-office-*`, `vmr-office-*`), 첫 회사가 아닌 회사의 단독 연결(CR-133 창 회신 2026-12-21).

## 3. 개발기 실측(2026-12-21 06:13, 59 DB 읽기)

- 옛 이름을 가리키는 테넌트는 `bp_office` 하나다. 다른 회사 테넌트(domain_app `bp_office`)는 없다.
- 테넌트 `bp_office` 의 연결 14개, 묶음 4개, 작업 정의 48개(부메랑 15개, 시험용 8개 포함, 진행 중인 실행 0건)가 옛 이름을 쓴다.
- 공용 실행기 지정은 `bp_office / cli-runner-bp-office` 한 줄이다.
- 59 의 옛 실행기는 Claude 계정, Codex 계정, 회사 계정, 작업 폴더를 다른 실행기와 같은 폴더(`./claude-accounts` 등)로 붙인다. 복사가 필요한 것은 Codex 계정 하위 폴더뿐이다.

## 4. 변경

| 파일 | 바뀌는 것 |
|---|---|
| `docker-compose.prod.yml` | 59 새 실행기 `aimbase-agent-vmr-ai-office`. 옛 실행기와 같은 폴더, 테넌트, 키를 쓰고 이름만 다르다 |
| `docker-compose.chaws.yml` | chaws 새 실행기(`-vmr-ai-office` 폴더 넷과 `agent-vmr-ai-office.env`), api 의 작업 폴더 설정과 폴더 연결 추가 |
| `deploy.sh` | 실행기 목록, 배포 대상 `agent-vmr-ai-office`, 첫 배포 폴더 준비(`VMR_AI_OFFICE_DIRS`) |
| `deploy/servers/chaws.sh` | `chaws-agent-vmr-ai-office` 배포 전 검사(옛 실행기 검사와 합침) |
| `scripts/chaws-bootstrap.sh` | 대상 `vmr-ai-office`, 단계 `assistant`, `copy-accounts`, 회의 단계의 이름을 대상 이름에서 짓기, 안내문 바꾸기를 함수 `set_prompt` 로 뺌 |
| `docs/guides/aimbase-ops-guide.md` | § 2-28, v3.66.0(dev 가지 번호. main 가지는 § 2-26, v3.56.0) |

옛 대상 `bp-office`, 옛 실행기와 그 배포 대상은 8절 6번(옛 것 삭제)까지 그대로 둔다.

## 5. 예외·경계 상황

| 순번 | 상황 | 처리 |
|---|---|---|
| 1 | `copy-accounts` 를 두 번 친다 | 받는 폴더에 파일이 있으면 건너뛰고 비밀값 파일도 있으면 둔다(로컬 확인) |
| 2 | 옛 폴더가 없다 | `cp` 가 실패해 단계가 멈춘다. 빈 폴더로 시작하지 않는다(작업 폴더만 빈 폴더로 만든다) |
| 3 | 받는 폴더의 상위 폴더가 없다(chaws `codex-accounts-vmr-ai-office`) | root 컨테이너가 만들고 appuser 소유, 700 으로 둔다. 상위가 서버 폴더 자체이면 손대지 않는다 |
| 4 | Codex 로그인 파일 복사로 두 폴더가 같은 갱신 토큰을 갖는다 | 함께 두는 동안 Codex 작업은 새 연결로만. 끊기면 `codex-login vmr-ai-office` [추정·미확인: 갱신 토큰 1회용 여부] |
| 5 | `assistant` 를 안내문 없이 친다 | 표준 입력이 화면이거나 비었으면 멈춘다 |
| 6 | 연결이 이미 있다 | 설정은 두고 안내문만 다시 넣는다(다시 쳐도 같은 결과) |
| 7 | 계정을 더한 뒤 다시 친다 | 새 계정 연결을 더하고 묶음 구성원을 계정 목록으로 맞춘다(기존 `ensure_group`) |
| 8 | `conference vmr-ai-office` | 회의 조회 연결을 만들지 않는다(부메랑 오피스가 `vmr-office-conference-api` 를 만든다) |
| 9 | 옛 실행기와 새 실행기가 같은 계정 폴더를 붙인다(59) | 이미 여러 실행기가 같은 폴더를 붙이는 배치다. 토큰 갱신이 한 곳이라 문제가 없다 |
| 10 | 공용 실행기 지정이 두 줄이 된다 | 조회는 (소비앱, 실행기 이름) 으로 찾아 연결의 실행기 이름에 맞는 줄을 쓴다(`SharedRunnerService.resolve`). 회사 삭제 때는 두 실행기 모두에 회사 폴더 삭제를 보낸다 |
| 11 | 59 는 dev 가지에서 배포한다 | 같은 변경을 dev 가지에도 얹어 그 가지로 배포한다. main 가지로 59 api 를 치지 않는다 |
| 12 | 비밀값 | 로그인 파일과 키는 화면에 찍지 않는다. 복사 결과는 폴더마다 파일 수만 찍는다 |

## 6. 로컬 확인(2026-12-21)

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 두 compose 파일을 풀어 옛 실행기와 새 실행기 비교 | 59 는 실행기 이름 셋만, chaws 는 이름, 이미지, 비밀값 파일, 폴더 넷만 다르다. chaws api 작업 폴더 설정과 폴더 연결에 새 실행기가 더해졌다 |
| 2 | `copy-accounts` 를 로컬 도커(실행기 이미지)와 가짜 폴더로 | chaws 배치 폴더 넷과 비밀값 파일, 59 배치 Codex 폴더 하나 복사. 두 번째는 건너뜀 |
| 3 | `assistant`, `conference` 를 가짜 Aimbase 창구(127.0.0.1:8280)로 | 조회 위임 연결 1, AI 도우미 연결 4와 묶음 1, 안내문 4건, 회의 연결 2와 묶음 1. 설정은 59 옛 연결과 같고 이름만 다르다 |
| 4 | `bash -n` | deploy.sh, chaws.sh, bootstrap 통과 |

## 7. 되돌리기

새 실행기와 새 연결은 옛 것 옆에 더해지므로, 옛 것을 지우기 전에는 소비앱 설정을 옛 이름으로 돌리면 된다. 새 실행기는 `docker compose rm -sf aimbase-agent-vmr-ai-office`, 새 연결과 묶음, 공용 실행기 지정 한 줄은 지운다. 옛 것을 지운 뒤에는 옛 대상 `bp-office` 로 bootstrap 을 다시 친다.

## 8. 진행

| 순번 | 할 일 | 담당 | 시작 시점 | 상태 |
|---|---|---|---|---|
| 1 | CR-133 요청 회신 | aimbase 창 | 바로 | 끝(06:16) |
| 2 | aimbase 레포 배포 파일과 bootstrap 이름 변경 | aimbase 창 | 바로 | 끝 |
| 3 | 59 새 실행기와 첫 회사 연결, 묶음, 공용 실행기 지정 | aimbase 창 | CR-133 창의 개발기 이름 변경 알림 뒤 | 끝(07:10, 11절) |
| 4 | 59 두 앱 배포와 확인 | CR-133 창 | 3번 뒤 | 끝(부메랑 14:58, AI 오피스 15:16) |
| 5 | 59 옛 실행기, 연결, 묶음, 작업 정의 삭제 | aimbase 창 | 4번 뒤, 진행 중인 AI 작업이 없을 때, 실행 전 컨타에 알림 | 끝(15:23, 14절) |
| 6 | 운영 chaws 같은 순서 | aimbase 창 | 컨타 승인 뒤 | 끝(2026-12-23 11:14, 실행표 2.1) |
| 7 | 운영 옛 실행기, 연결, 묶음, 작업 정의 삭제 | aimbase 창 | 운영 반영 2주 뒤(2027-01-06 이후), 별도 승인 | 백로그 BL-019 |

## 9. 옛 이름 삭제 절차(8절 5번, 59)

시작 조건: CR-133 창이 두 앱의 AI 작업 한 건씩, AI 도우미 질문, 회의 호출을 새 이름으로 확인했다고 알림. 진행 중인 AI 작업 0건. 지우기는 되돌릴 수 없어 실행 직전 컨타에 `[알림]` 을 보낸다.

| 순번 | 할 일 | 방법 | 확인 |
|---|---|---|---|
| 1 | 진행 중인 작업 확인 | 테넌트 `bp_office` 와 회사 테넌트의 `workflow_runs` 중 `RUNNING`, `PENDING` 수. 옛 실행기 CLI 프로세스 수 | 둘 다 0 |
| 2 | 지울 행 백업 | 3 ~ 5번 대상 행(연결, 묶음, 작업 정의, 공용 실행기 지정)을 서버 `deploy-backup/cr256-<일시>/` 에 SQL 로 남긴다. 연결 행에 실행기 열쇠가 있어 폴더는 700 | 파일 수와 행 수 |
| 3 | 옛 작업 정의 48건 삭제 | `DELETE /api/v1/workflows/{id}`. `bp-office-*` 25, `bp-boomerang-*` 15, 시험용 8(3절). 실행 기록은 남는다(CR-144) | 새 정의 `vmr-ai-office-*`, `vmr-office-*` 가 있고 옛 정의 0 |
| 4 | 옛 묶음 4개, 연결 14개 삭제 | 묶음 먼저 `DELETE /api/v1/connection-groups/{id}`, 그다음 `DELETE /api/v1/connections/{id}`. 3절의 이름. 부메랑 오피스 옛 조회 연결 `bp-boomerang-api`, `bp-boomerang-conference-api` 도 함께 지운다(CR-133 창 2026-12-21 07:46: 두 앱의 회사 연결은 모두 새 이름이고 쓰는 곳 없음) | 옛 이름 연결 0 |
| 5 | 공용 실행기 지정 삭제 | `DELETE /api/v1/platform/app-shared-runners/bp_office/cli-runner-bp-office` | 지정 1줄(`cli-runner-vmr-ai-office`) |
| 6 | 옛 실행기 내리기 | `docker compose stop aimbase-agent-bp-office` 뒤 컨테이너 삭제, 그 뒤 실행기 등록 삭제 `DELETE /api/v1/agents/{id}`(먼저 지우면 실행기가 다시 등록한다), 이미지 `aimbase-aimbase-agent-bp-office` 삭제 | 등록 목록에 옛 실행기 없음 |
| 7 | 레포에서 옛 실행기 정의 빼기 | 두 compose 의 옛 서비스, deploy.sh 의 옛 대상과 실행기 목록, chaws.sh 의 옛 검사, chaws api 의 옛 작업 폴더 설정. bootstrap 대상 `bp-office` 는 vmr-ai-office 설치 묶음(install.sh)이 새 대상을 쓰는 것을 확인한 뒤 뺀다 | main, dev 두 가지 커밋 |
| 8 | 옛 Codex 계정 폴더 삭제 | 59 `codex-accounts/bp-office`. Claude 계정, 회사 계정, 작업 폴더는 다른 실행기와 같이 쓰므로 둔다 | 폴더 없음 |

## 10. 운영 chaws 절차(8절 6번, 상세 12절)

시작 조건: 59 에서 9절까지 끝, 이 CR 가지가 main 에 합쳐짐, CR-133 창이 운영 순서를 맞춤. 운영 배포, 운영 DB 쓰기, 원격 재기동이 들어 있어 아래 2 ~ 8번 전체를 컨타에 `[승인요청]` 으로 올리고 `[승인]` 뒤 친다. 10번 삭제는 따로 승인받는다.

| 순번 | 할 일 | 명령 | 영향 |
|---|---|---|---|
| 1 | 승인요청 | 컨타에 2 ~ 8번과 바뀌는 것 | 없음 |
| 2 | 설치 스크립트 올리기 | `./deploy.sh chaws-bootstrap` | 서버 `build/` 파일만 |
| 3 | 계정 폴더 복사 | chaws `bash build/chaws-bootstrap.sh copy-accounts vmr-ai-office` | 새 폴더 넷과 `agent-vmr-ai-office.env`. 옛 폴더는 그대로 |
| 4 | 새 실행기 | `./deploy.sh chaws-agent-vmr-ai-office`(59번에서 조립해 받음, CR-252) | 새 컨테이너만 |
| 5 | api 다시 만들기 | `./deploy.sh chaws-be` | 새 작업 폴더 설정과 폴더 연결. 운영 api 재기동 |
| 6 | 연결과 묶음 | `connections`, `assistant`(OFFICE_API_URL 은 운영 AI 오피스 주소, CR-133 창에서 받는다), `conference`, `prepare` | 테넌트 `bp_office` 에 새 연결, 공용 실행기 지정 1줄 추가 |
| 7 | 확인 | `smoke vmr-ai-office` | 업무 묶음과 Codex 묶음 응답 |
| 8 | 위젯 허용 주소 | `WIDGET_ORIGIN=https://aioffice.voomerang.kr bash build/chaws-bootstrap.sh widget vmr-ai-office`, 설정 캐시 비움(CR-233). 사용자 2026-12-21 06:17 주소 결정, CR-101 창과 맞춤 | `widget.allowed-origins` 에 1건 추가 |
| 9 | 두 앱 운영 배포와 확인 | CR-133 창 | |
| 10 | 옛 이름 삭제 | 9절과 같은 순서. chaws 는 옛 폴더 넷과 `agent-bp-office.env`, api 의 옛 작업 폴더 설정은 다음 api 배포 때 뺀다. 옛 작업 폴더에는 옛 대화의 파일이 있어 지우기 전에 사용자에게 묻는다 | 따로 승인 |

## 11. 59 등록 결과(2026-12-21)

| 순번 | 할 일 | 결과 |
|---|---|---|
| 1 | 등록 스크립트를 59 `build/` 에 올림(dev 가지), `copy-accounts` | `codex-accounts/bp-office` 에서 `codex-accounts/vmr-ai-office` 로 파일 472개 |
| 2 | `./deploy.sh agent-vmr-ai-office`(사용자 승인 07:07) | 컨테이너 healthy, 실행기 `cli-runner-vmr-ai-office` 등록. api, 옛 실행기는 그대로 |
| 3 | `connections`(계정 work01 ~ 03, 단독 -001 은 work03) | 연결 5개(Claude 4, Codex 1), 묶음 `-rr`, `-codex` |
| 4 | `assistant`(안내문 vmr-ai-office 6ad42bdcb, 단독 연결 work02) | 조회 위임 연결 `vmr-ai-office-api`, AI 도우미 연결 4개와 묶음 `-rr`, 안내문 4건 |
| 5 | `conference` | 회의 도우미 연결 3개와 묶음 `-rr` |
| 6 | `prepare` | 공용 실행기 지정 `bp_office / cli-runner-vmr-ai-office` 추가(옛 줄과 2줄) |
| 7 | 옛 연결과 설정 대조(DB) | 새 연결 13개 모두 옛 연결과 설정이 같다. 다른 것은 실행기 이름, Codex 폴더, AI 도우미 안내문(새 파일, 2,689자)뿐 |
| 8 | 묶음 4개에 실제 질문 한 번씩(대리 토큰) | 업무 6초, Codex 7초, AI 도우미 5초, 회의 5초, 모두 200 과 정답. 새 실행기 기록에 처리 기록, 옛 실행기에는 그 시간 처리 없음 |

`smoke` 단계는 59 에 소비앱 키 파일과 `aimbase-apps` 망이 없어 쓰지 않았다. `vmr-ai-office-api` 컨테이너는 등록 때 59 에 아직 없었고 CR-133 창이 앱을 올린 뒤 닿는다.

## 12. 운영 chaws 반영 준비(10절 상세)

### 12.1 운영 실측(2026-12-21 07:13, 읽기 조회만)

| 순번 | 항목 | 지금 |
|---|---|---|
| 1 | 테넌트 | `bp_office` 하나(domain_app `bp_office`). 회사 테넌트 없음 |
| 2 | 실행기 | `aimbase-agent-bp-office` healthy. 폴더 넷과 `agent-bp-office.env`(3줄) 있음. `vmr-ai-office` 폴더 없음 |
| 3 | 공용 실행기 지정 | `bp_office / cli-runner-bp-office` 1줄. CLI 허용 테넌트 `*` |
| 4 | 실행기 연결 | `cli-runner-bp-office-work01` ~ `03`, `-001`(work01), `-codex-001`(codex-accounts/bp-office), 묶음 `-rr`, `-codex` |
| 5 | AI 도우미 | 단독 연결 `bp-office-ai-assistant`(work01, 안내문 2,492자). 계정별 연결과 `-rr` 묶음은 없음 |
| 6 | 회의 도우미 | `bp-office-conference-work01` ~ `03`, 묶음 `-rr` |
| 7 | 조회 위임 | `bp-office-api`, `bp-office-conference-api`(`http://bp-office:8224`), `bp-boomerang-api`, `bp-boomerang-conference-api`(`http://bp-boomerang:8376`) |
| 8 | 회사 DB 연결 | `office-read-*` 7개(host `postgres`, DB `bp_office`), `office-sys-1` ~ `9`(DB `bp_boomerang`), 모두 켜짐. 운영 Aimbase DB 서버에는 이 두 DB 가 없고 host `postgres` 쪽에 있다 |
| 9 | 작업 정의 | 40개(`bp-office-*` 25, `bp-boomerang-*` 15) |
| 10 | 위젯 허용 주소 | `https://admin.banpoom.co.kr,https://office.voomerang.kr` |
| 11 | 디스크 | 68G 중 23G 사용(34%) |

### 12.2 등록 순서

운영 AI 오피스 api 주소는 이름을 바꾼 뒤 `http://vmr-ai-office:8224` 다(CR-133 창 회신 2026-12-21 07:25, bp-infra 서비스 `vmr-ai-office`). 옛 이름 `bp-office` 는 저장된 값을 모두 바꿀 때까지 망 별칭으로 남는다.

| 순번 | 할 일 | 명령(맥은 이 레포 main 가지, 서버는 `/home/ubuntu/aimbase`) | 운영에 생기는 것 |
|---|---|---|---|
| 1 | 설치 스크립트 | 맥 `./deploy.sh chaws-bootstrap` | 서버 `build/` 의 스크립트만 바뀐다 |
| 2 | 계정 폴더 복사 | 서버 `bash build/chaws-bootstrap.sh copy-accounts vmr-ai-office` | `claude-accounts-vmr-ai-office`, `codex-accounts-vmr-ai-office/vmr-ai-office`, `company-accounts-vmr-ai-office`, 빈 `workspace-vmr-ai-office`, `agent-vmr-ai-office.env`(옛 파일 복사) |
| 3 | 새 실행기 | 맥 `./deploy.sh chaws-agent-vmr-ai-office` | 59번에서 조립한 이미지로 컨테이너 `aimbase-agent-vmr-ai-office`. 다른 컨테이너는 그대로 |
| 4 | api 다시 만들기 | 맥 `./deploy.sh chaws-compose` | api 에 새 작업 폴더 설정과 폴더 연결. 지금 이미지 그대로 api 만 다시 만든다(운영 api 재기동). 운영 api 와 실행기는 12/18 main(b58ce876) 이고 이 PR 은 서버 코드를 바꾸지 않아 조립(`chaws-be`)이 필요 없다(2026-12-21 15:45 확인) |
| 5 | 실행기 연결 | 서버 `ACCOUNTS="work01 work02 work03" WIDGET_ACCOUNT=work01 bash build/chaws-bootstrap.sh connections vmr-ai-office` | 연결 5개(`cli-runner-vmr-ai-office-work01` ~ `03`, `-001`, `-codex-001`), 묶음 `-rr`, `-codex` |
| 6 | AI 도우미 | 맥 `ssh chaws 'cd aimbase && ACCOUNTS="work01 work02 work03" ASSISTANT_ACCOUNT=work01 OFFICE_API_URL=http://vmr-ai-office:8224 bash build/chaws-bootstrap.sh assistant vmr-ai-office' < vmr-ai-office/backend/src/main/resources/aimbase/ai-assistant-instructions.md`(운영에 나가는 커밋의 파일) | 연결 `vmr-ai-office-api`, `vmr-ai-office-ai-assistant`(work01), `-work01` ~ `03`, 묶음 `-rr`, 안내문 4건 |
| 7 | 회의 도우미 | 서버 `ACCOUNTS="work01 work02 work03" bash build/chaws-bootstrap.sh conference vmr-ai-office` | 연결 3개, 묶음 `vmr-ai-office-conference-rr` |
| 8 | 공용 실행기 지정 | 서버 `bash build/chaws-bootstrap.sh prepare vmr-ai-office` | `bp_office / cli-runner-vmr-ai-office` 1줄 추가 |
| 9 | 위젯 허용 주소(끝, 2026-12-21 15:49, 사용자 15:48 승인, CR-101 창 요청. 15:55 대화 토큰 발급 aioffice, office 200, 목록 밖 400) | 서버 `WIDGET_ORIGIN=https://aioffice.voomerang.kr bash build/chaws-bootstrap.sh widget vmr-ai-office`, 그 뒤 api 설정 캐시 비움(CR-233 과 같은 방법) | `widget.allowed-origins` 에 `https://aioffice.voomerang.kr` 추가(사용자 2026-12-21 06:17 주소 결정) |
| 10 | 회사 DB 연결 DB 이름 | CR-133 창이 운영 DB 이름을 바꾼 직후 `run-chaws.sh tool` 로 16건, aimbase 창은 연결 시험으로 확인(15절)(`office-read-*` 7건은 `vmr_ai_office`, `office-sys-1` ~ `9` 는 `vmr_office`) | 연결 16건의 DB 이름. 계정과 비밀번호는 그대로 |
| 11 | 확인 | 12.4 | |

1, 2, 5 ~ 9 는 운영 DB 쓰기 또는 운영 서버 파일 쓰기, 3, 4 는 운영 배포다. 3 이 서버 compose 를 이 커밋 것으로 바꾸고 새 실행기만 올리며, 4 는 설정이 바뀐 api 만 다시 만든다(옛 실행기와 다른 서비스는 설정이 같아 그대로). 운영 여유 기억 장치는 11GB, 쉬는 실행기 하나는 약 270MB 다. 1 ~ 9 를 한 번에 승인받고 차례대로 친다. 10 은 운영 DB 이름 바꾸기와 같은 때에 해야 한다. 앞서면 DB 이름을 바꾸기 전까지, 늦으면 바꾼 뒤부터 AI 읽기 연결이 끊긴다. CR-133 창의 운영 승인 요청에 함께 넣는다. 옛 연결, 묶음, 실행기, 작업 정의는 건드리지 않는다.

### 12.3 되돌리기

옛 것을 지우기 전까지는 새 것만 걷어 내면 지금 상태로 돌아간다. 소비앱이 새 이름을 쓰기 시작했으면 소비앱 설정을 먼저 옛 이름으로 돌린다.

| 순번 | 되돌릴 것 | 방법 |
|---|---|---|
| 1 | 위젯 허용 주소 | `widget.allowed-origins` 를 `https://admin.banpoom.co.kr,https://office.voomerang.kr` 로 되돌리고 설정 캐시 비움 |
| 2 | 공용 실행기 지정 | `DELETE /api/v1/platform/app-shared-runners/bp_office/cli-runner-vmr-ai-office` |
| 3 | 새 연결과 묶음 | 묶음 4개, 연결 13개를 `DELETE`(12.2 의 5 ~ 7 이름) |
| 4 | 새 실행기 | `docker compose stop aimbase-agent-vmr-ai-office` 뒤 컨테이너 삭제, 실행기 등록 삭제 `DELETE /api/v1/agents/{id}` |
| 5 | api | 새 설정은 더하기만 해서 그대로 둬도 된다. 되돌리려면 앞 이미지 사본으로 되돌린다(§ 2-23, CR-242) |
| 6 | 복사한 폴더 | 그대로 둬도 실행기가 없으면 쓰이지 않는다. 지울 때는 사용자 승인 |

### 12.4 확인 조회

| 순번 | 확인 | 조회 | 기대 |
|---|---|---|---|
| 1 | 새 실행기 | `docker ps` 와 `docker logs aimbase-aimbase-agent-vmr-ai-office-1 \| grep 'Agent registered'` | healthy, `name=cli-runner-vmr-ai-office` |
| 2 | 새 연결이 옛 연결과 같은 설정인지 | 11절 7번과 같은 대조 SQL(새 이름을 옛 이름으로 바꿔 짝지어 실행기 이름, 열쇠, 안내문, 계정 폴더 칸을 뺀 설정을 비교) | 모두 같음. 다른 것은 실행기 이름, Codex 폴더, 안내문 |
| 3 | 묶음 구성원 | `select id, members from connection_groups where id like '%vmr-ai-office%'` | 4개, 계정 work01 ~ 03 |
| 4 | 공용 실행기 지정 | `select * from app_shared_runners`(master) | 2줄 |
| 5 | 실제 응답 | 서버 `bash build/chaws-bootstrap.sh smoke vmr-ai-office`(업무, Codex 묶음), AI 도우미와 회의 묶음은 대리 토큰으로 한 번씩 | 모두 200 과 정답, 처리 기록이 새 실행기에 있음 |
| 6 | 위젯 허용 주소 | `curl -X OPTIONS https://ai.banpoom.co.kr/api/v1/chat/completions -H 'Origin: https://aioffice.voomerang.kr' -H 'Access-Control-Request-Method: POST'` 와 다른 출처 하나 | aioffice 200 과 허용 머리글, 다른 출처 403 |
| 7 | 옛 것 | 옛 실행기 healthy, 옛 연결 수 그대로 | 바뀐 것 없음 |

## 13. 59 회사 DB 연결 DB 이름 바꾸기(2026-12-21 07:17)

CR-133 창이 59 DB 이름을 `bp_office` 에서 `vmr_ai_office`, `bp_boomerang` 에서 `vmr_office` 로 바꿨다. 이 DB 를 읽는 Aimbase 연결이 옛 이름을 보고 있어 컨타 지시로 8절 4번보다 먼저 고쳤다.

| 순번 | 할 일 | 결과 |
|---|---|---|
| 1 | 모든 테넌트에서 DB 이름 칸에 옛 이름이 있는 연결 조회 | `aimbase_bp_office` 의 17건뿐. `office-read-alex`, `-claire`, `-julia`, `-leo`, `-maya`, `-morgan`, `-owen`, `-ryan` 은 `bp_office`, `office-sys-28` ~ `36` 은 `bp_boomerang` |
| 2 | 저장된 계정과 비밀번호로 새 DB 이름에 접속 | 17건 모두 성공. 옛 이름 DB 는 59 에 없다 |
| 3 | `PUT /api/v1/connections/{id}`(대리 토큰) | 17건 모두 200 |
| 4 | DB 조회 | DB 이름이 새 이름, 비밀번호 길이 그대로(32) |
| 5 | `POST /api/v1/connections/{id}/test` | 17건 모두 접속 성공, 쓰기 권한 0건 |

수정 API 는 접속 대상(host, port, DB 이름, 계정)이 바뀌면 새 비밀번호를 요구한다(CR-215 BIZ-316). 저장된 비밀번호가 다른 대상으로 가지 않게 하는 검사다. 이번은 같은 DB 의 이름만 바뀌었으므로, 서버 안에서 저장된 설정을 읽어 DB 이름만 바꾼 설정을 그대로 보냈다. 비밀번호는 화면과 기록에 나오지 않았다. 수정 API 가 어댑터 캐시도 비우므로 재기동은 필요 없다.

운영은 12.2 의 10번이다. 운영의 회사 DB 연결은 host `postgres` 의 `bp_office`, `bp_boomerang` 을 보고 있어 CR-133 창이 운영 DB 이름을 바꾸는 때에 같이 고친다.

10:02 CR-133 창 요청으로 `office-sys-28` ~ `36` 의 계정 이름 앞머리를 `boomerang_c1_` 에서 `office_c1_` 로 바꿨다(CR-133 창이 DB 계정 이름을 바꾼 직후, 컨타 승인). 같은 방법으로 먼저 새 계정 접속을 확인했고, 9건 모두 200, 연결 시험 접속 성공, 쓰기 권한 0건, 비밀번호 길이 그대로다. 계정은 SCRAM 방식이라 이름을 바꿔도 비밀번호가 남는다. `office-read-*` 8건의 계정은 AI 오피스가 고친다.

## 14. 59 옛 이름 삭제 결과(2026-12-21 15:23, 사용자 15:21 승인)

시작 조건: 부메랑 오피스 개발기 배포(14:58) 뒤 부메랑 작업 흐름 `vmr-office-suspect-segments` 한 건이 새 실행기로 정상 완료, 진행 중인 실행 0건, 옛 실행기 CLI 프로세스 0개. CR-133 창도 두 앱에서 대화 토큰, 회의 연결, 부메랑 과제 조회를 확인했다.

| 순번 | 할 일 | 결과 |
|---|---|---|
| 1 | 백업 | 59 `deploy-backup/cr256-20261221-150741/`(폴더 700, 파일 600). 연결 16, 묶음 4, 작업 정의 48, 공용 실행기 지정 1, 실행기 등록 21줄. 같은 시각의 `cr256-20261221-150734` 는 첫 시도에서 정렬 오류로 멈춘 빈 폴더다 |
| 2 | 작업 정의 | 40건 `DELETE` 204, 시험용 8건은 이미 비활성이라 404. 삭제 API 는 실행 기록을 남기려고 비활성으로 바꾼다(BIZ-116). 옛 작업 정의 48건 모두 비활성 |
| 3 | 묶음 | 4개 204 |
| 4 | 연결 | 8개 204, 8개는 호출 한도(429)에 걸려 10초 간격으로 다시 보내 204. 남은 옛 연결 0 |
| 5 | 공용 실행기 지정 | 204. 남은 지정 `cli-runner-vmr-ai-office` 하나 |
| 6 | 옛 실행기 | 재시작 정책을 끄고 멈춤(`Exited`). 등록 21건은 429 뒤 다시 보내 모두 `DEREGISTERED`. 새 실행기 등록은 `ACTIVE` 1건 |
| 7 | 삭제 뒤 호출 | 묶음 4개(업무, Codex, AI 도우미, 회의) 모두 200 과 정답, 부메랑 작업 흐름 5초 완료 |
| 8 | 레포 | 두 가지의 `docker-compose.prod.yml` 에서 옛 서비스, `deploy.sh` 에서 `AGENT_SERVICES` 의 옛 실행기와 `agent-bp-office` 대상을 뺐다. 운영 chaws 정의(`docker-compose.chaws.yml`, `deploy/servers/chaws.sh`, bootstrap 대상 `bp-office`)는 운영 반영 뒤에 뺀다 |

남은 것: 옛 컨테이너와 이미지, 옛 Codex 계정 폴더 `codex-accounts/bp-office` 의 삭제는 파일 삭제라 사용자에게 붙여넣을 명령으로 드린다.

같은 시각 CR-133 창 질의로 59 `widget.allowed-origins` 에 부메랑 오피스 개발기 화면 `http://59.8.160.12:3376` 을 더했다(bootstrap `widget` 단계). 이 주소는 이름 변경 전에도 없었다. 대화 창 머리글 `frame-ancestors` 에 15:08 반영 확인.

## 15. 운영 멈춤 전 등록(CR-133 5.14.2 의 6)

CR-133 운영 이름 변경의 멈춤 전 준비 가운데 Aimbase 몫이다. 서비스는 멈추지 않는다. DB 이름과 계정 이름이 들어가는 회사 DB 연결(`office-read-*` 7건, `office-sys-1` ~ `9`)은 여기서 하지 않고 멈춤 안 9번(CR-133 5.14.3)에서 한다.

시작 조건: 사용자 운영 승인(CR-133 승인요청에 함께), 이 CR 의 두 가지 PR 합침(아래 1번). 옛 이름은 그대로 두므로 지금 돌고 있는 두 앱에는 영향이 없다. 두 앱의 옛 버전은 `vmr-` 로 시작하는 작업 정의와 연결을 부르지 않는다.

| 순번 | 할 일 | 명령 | 누가 | 운영에 생기는 것 |
|---|---|---|---|---|
| 1 | PR 합침 | aimbase `cr256-vmr-rename` 을 main 에, `cr256-vmr-rename-dev` 를 dev 에 | 사용자 승인 뒤 aimbase 창 | main 에 새 실행기 정의와 bootstrap 단계 |
| 2 ~ 10 | 실행기와 Aimbase 연결 등록 | 12.2 의 1 ~ 9(설치 스크립트, 계정 폴더 복사, 새 실행기, api 다시 만들기, 실행기 연결, AI 도우미, 회의 도우미, 공용 실행기 지정, 위젯 허용 주소). AI 도우미의 `OFFICE_API_URL=http://vmr-ai-office:8224` | aimbase 창 | 실행기 `aimbase-agent-vmr-ai-office`, 연결 13개와 묶음 4개, 지정 1줄, 허용 주소 `https://aioffice.voomerang.kr` |
| 11 | AI 오피스 작업 정의 31개 | 맥 `cd vmr-ai-office/tools/office-switch && ./run-chaws.sh tool ./aimbase-59.sh --office-check`, 다른 것이 있으면 `--office-apply` | CR-133 도구, 실행은 aimbase 창 또는 CR-133 창 | `vmr-ai-office-*` 31개 |
| 12 | 부메랑 오피스 작업 정의 15개와 조회 위임 연결 둘 | 같은 폴더 `./run-chaws.sh tool ./aimbase-59.sh --check`, 없으면 `--apply` | 위와 같음 | `vmr-office-*` 15개, 연결 `vmr-office-api`, `vmr-office-conference-api` |
| 13 | 확인 | 12.4 의 1 ~ 7, 그리고 11, 12 의 `--check`, `--office-check` 가 모두 같음 | aimbase 창 | |

11, 12 는 5 ~ 7 뒤에 한다. 작업 정의가 묶음 `cli-runner-vmr-ai-office-rr`, `cli-runner-vmr-ai-office-codex` 를 부른다.

`run-chaws.sh` 는 CR-133 창이 새 이름 버전으로 고쳤다(fe66e1629, 2026-12-21 15:34). 부메랑 주소 `http://vmr-office:8376`, 비밀값 파일 `env/vmr-ai-office.env`, `aimbase-59.sh` 는 `AIOFFICE_AIMBASE_API_KEY` 를 먼저 읽는다. 새 컨테이너에는 옛 이름 `bp-office`, `bp-boomerang` 별칭이 한동안 남는다(bp-infra PR #268). 12 에서 만든 연결은 이 주소로 부메랑 서버를 부르므로, 멈춤 안 11번에서 새 컨테이너가 뜨기 전까지는 닿지 않는다. 등록만 하고 부르지 않으므로 문제는 없다.

멈춤 안 9번(회사 DB 연결)은 CR-133 창이 `run-chaws.sh tool` 로 하고, aimbase 창이 연결 시험(`POST /api/v1/connections/{id}/test`)으로 확인한다. 12.2 의 10번은 이 방법으로 바꾼다. 운영 회사 DB 연결은 16건이다(`office-read-*` 7건은 DB `bp_office`, `office-sys-1` ~ `9` 는 DB `bp_boomerang`, 계정 `boomerang_c1_*`).

되돌리기는 12.3 과 같다. 11, 12 의 작업 정의와 연결은 옛 버전 앱이 부르지 않으므로 그대로 둬도 된다.
