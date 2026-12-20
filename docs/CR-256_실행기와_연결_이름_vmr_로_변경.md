# CR-256 실행기와 연결 이름 vmr 로 변경

> 상태: 진행중 (aimbase 레포 변경 끝, 개발기 등록은 CR-133 창의 개발기 이름 변경 알림 뒤)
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
| `docs/guides/aimbase-ops-guide.md` | § 2-26, v3.56.0 |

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
| 3 | 59 새 실행기와 첫 회사 연결, 묶음, 공용 실행기 지정 | aimbase 창 | CR-133 창의 개발기 이름 변경 알림 뒤 | 대기 |
| 4 | 59 두 앱 배포와 확인 | CR-133 창 | 3번 뒤 | 대기 |
| 5 | 59 옛 실행기, 연결, 묶음, 작업 정의 삭제 | aimbase 창 | 4번 뒤, 진행 중인 AI 작업이 없을 때, 실행 전 컨타에 알림 | 대기 |
| 6 | 운영 chaws 같은 순서 | aimbase 창 | 컨타 승인 뒤 | 대기 |
