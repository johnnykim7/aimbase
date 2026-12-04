# Aimbase 개발 인계서

> 작성: 2026-12-02 | 대상: Aimbase 개발 담당 | 기준 소스: `origin/dev`

## 한눈에 보기

1. Aimbase 소스는 하나이며, 소비앱별 차이는 테넌트 설정(프롬프트, 워크플로우, 연결)으로 관리합니다.
2. `dev` 브랜치는 개발기(59)에, `main` 브랜치는 운영 서버에 배포합니다.
3. 운영 서버는 소비앱마다 따로 둡니다. 배포 순서는 모든 운영 서버가 함께 쓰며, 서버를 추가할 때는 서버 파일과 compose 파일만 추가합니다(5-4).
4. 운영 서버에는 `main` 에 병합된 커밋만 배포되며, 배포 스크립트가 이를 확인합니다.
5. 운영 서버의 점검, 배포 대상, 되돌리기, 계정 토큰 갱신, 장애 대응은 6절에 있습니다.
6. 인계 직후 처리할 일은 10절에 있습니다(`dev` 를 `main` 에 병합, 맥 기본 작업 폴더 정리).

## 용어

| 순번 | 용어 | 뜻 |
|---|---|---|
| 1 | 소비앱 | Aimbase 를 호출하여 AI 기능을 사용하는 서비스 |
| 2 | 테넌트 | 소비앱 하나에 해당하는 Aimbase 사용 단위. 테넌트마다 DB 가 따로 있습니다 |
| 3 | 실행기 | Claude CLI 를 기동하여 질문을 처리하는 서버 쪽 프로그램 |
| 4 | 연결 | Aimbase 가 외부 시스템이나 LLM 에 접속하는 설정 하나 |
| 5 | 연결 묶음 | 여러 연결을 한 그룹으로 지정하여 차례로 사용하는 설정. 한 계정이 사용 한도에 도달하면 다음 계정이 처리합니다 |
| 6 | 개발기 | 개발 확인용 서버(59.8.160.12) |
| 7 | 운영 서버 | 소비앱이 실제 업무에 사용하는 서버. 소비앱마다 따로 둡니다 |
| 8 | 서버 파일 | 서버별 접속 정보와 배포 전 확인 항목을 기재한 배포 설정 파일(`deploy/servers/<서버>.sh`) |
| 9 | 계정 폴더 | 실행기 안에서 Claude 계정 하나의 설정과 1년 토큰을 두는 폴더 |
| 10 | 1년 토큰 | `claude setup-token` 으로 발급하는 기한 1년의 Claude 계정 토큰 |

## 1. 개요

Aimbase 는 여러 소비앱이 함께 사용하는 멀티테넌트 LLM 오케스트레이션 플랫폼입니다. 소비앱은 테넌트 단위로 분리되며, 테넌트마다 DB 가 따로 있습니다(Database-per-Tenant).

소스는 모든 소비앱이 하나를 공유합니다. 소비앱 이름에 따른 분기나 소비앱 전용 기능은 소스에 두지 않으며, 소비앱별 차이는 아래 위치에 둡니다.

| 순번 | 구분 | 위치 |
|---|---|---|
| 1 | 프롬프트 | 테넌트 DB `prompt_templates` |
| 2 | 워크플로우 | 테넌트 DB `workflows` |
| 3 | 연결, 연결 묶음 | 테넌트 DB `connections`, `connection_groups` |
| 4 | 서버별 키와 주소 | 서버의 비밀값 파일(`.env`, `api.env`, `agent*.env` 등), `docker-compose.<서버>.yml` |

## 2. 소스 구성

| 순번 | 경로 | 내용 |
|---|---|---|
| 1 | `backend/platform-core` | API 서버(Spring Boot 3.4, Java 21). 관리 API, 채팅, 워크플로우, 정책, 위젯 파일 제공 |
| 2 | `backend/aimbase-agent`, `backend/cli-runner` | 실행기. Claude CLI 를 기동하여 채팅과 워크플로우 단계를 처리 |
| 3 | `backend/sdk` | 소비앱용 Tool SDK |
| 4 | `frontend` | 관리 화면(React, Vite) |
| 5 | `packages/chat-widget-embed` | 소비앱 화면에 삽입하는 채팅 위젯 |
| 6 | `python-sidecar` | RAG 처리 서버(rag-pipeline) |
| 7 | `skill-sandbox` | 스킬 실행 컨테이너 |
| 8 | `transcribe-sidecar`, `tts-sidecar`, `tts-mac-sidecar` | 음성 인식, 음성 합성 |
| 9 | `deploy.sh`, `deploy/`, `docker-compose.*.yml`, `scripts/` | 배포 스크립트(개발기 배포, 운영 서버 공통 배포 순서, 서버별 값)와 서버별 컨테이너 구성 |

## 3. 로컬 실행

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | DB | 맥 로컬 PostgreSQL 16(`localhost:5432`, 계정 `platform`). 도커 DB 컨테이너(`aimbase-postgres`)는 사용하지 않습니다 |
| 2 | Redis | 로컬 도커 |
| 3 | API 서버 | `cd backend/platform-core && SERVER_PORT=8181 ../../gradlew bootRun --args='--spring.profiles.active=local'` |
| 4 | 관리 화면 | `cd frontend && npm install && npm run dev -- --port 3181` |
| 5 | 시험 | `cd backend && ./gradlew test`, `cd frontend && npm test` |
| 6 | 포트 | 포트 레지스트리(`~/.claude/refs/port-registry.md`)의 aimbase 할당은 API 8181, 관리 화면 3181 입니다 |
| 7 | DB 마이그레이션 | Flyway. master 는 `db/migration/master`, 테넌트는 `db/migration/tenant` 경로를 사용합니다. 테넌트 DB 적용은 운용 가이드 § 2-5 의 migrate API 를 참고합니다 |

## 4. 서버

| 순번 | 서버 | 접속 | 경로 | 용도 | 배포 기준 |
|---|---|---|---|---|---|
| 1 | 개발기 | `therecommerce@59.8.160.12` | `/home/therecommerce/aimbase` | 개발 확인, 소비앱 개발 연동. 관리 화면 `http://59.8.160.12:3200` | `dev` |
| 2 | 운영 3PL 서버 | `ssh chaws`(3.39.94.112) | `/home/ubuntu/aimbase` | 운영 | `main` |
| 3 | 우진비드 AWS 서버 | `ubuntu@54.116.150.247`(키 `~/.ssh/wjbid-prod.pem`) | `/opt/wjbid/aimbase` | 운영 | `main` |

운영 서버는 소비앱마다 따로 둡니다. 개발기 실행기 구성은 `docker-compose.prod.yml`, 실행기 키는 개발기 서버 `.env` 에 있습니다. 소비앱별 프롬프트, 워크플로우 등 업무 설정은 소비앱 담당 인계서(현재 [3PL 담당 Aimbase 인계서](3PL_담당_Aimbase_인계서.md))에 있습니다.

개발기와 운영 3PL 서버의 플랫폼 관리자 비밀번호는 서버 Aimbase 폴더의 `secrets/admin-password` 에 있습니다. 운영 3PL 서버에는 관리 화면이 없으므로 관리 작업은 관리 API 터널(`ssh -L 8280:127.0.0.1:8280 chaws` 실행 후 맥에서 `http://localhost:8280/api/v1` 호출)과 서버의 설치 스크립트(`build/chaws-bootstrap.sh`)로 수행합니다.

## 5. 개발과 배포 순서

### 5-1. 브랜치

| 순번 | 브랜치 | 용도 | 배포 대상 |
|---|---|---|---|
| 1 | 작업 브랜치 | CR 별 개발 | 로컬 |
| 2 | `dev` | 개발 통합 | 개발기 |
| 3 | `main` | 출시 | 운영 서버(소비앱별) |

CR 별 운영 브랜치(`chaws-crNNN`)는 생성하지 않습니다.

### 5-2. 순서

1. 작업 브랜치에서 개발하고 로컬에서 확인합니다.
2. `dev` 에 병합하고 개발기에 배포하여 확인합니다(`./deploy.sh be`, `./deploy.sh fe`, `./deploy.sh agents` 등).
3. 개발기 확인을 마친 `dev` 를 `main` 에 병합합니다.
4. 운영 서버에 `main` 의 커밋을 지정하여 배포합니다.

```bash
CHAWS_COMMIT=origin/main ./deploy.sh chaws-be
WJBID_COMMIT=origin/main ./deploy.sh wjbid-be
```

배포 대상 이름은 `deploy.sh` 상단 설명에 있습니다. MCP 방식을 변경하는 수정은 API 서버와 실행기를 함께 배포합니다(`./deploy.sh mcp`).

### 5-3. 운영 서버 배포 스크립트

배포 순서는 모든 운영 서버가 하나를 함께 쓰고, 서버마다 다른 값만 서버 파일로 분리합니다.

| 순번 | 파일 | 내용 |
|---|---|---|
| 1 | `deploy.sh` | 배포 입구. `<서버>-<대상>` 이름이면 운영 서버 배포를 실행합니다 |
| 2 | `deploy/release.sh` | 운영 서버 공통 배포 순서 |
| 3 | `deploy/servers/<서버>.sh` | 서버별 접속 정보, 폴더, compose 파일, 배포 전 확인(현재 `chaws`, `wjbid`) |
| 4 | `docker-compose.<서버>.yml` | 서버별 컨테이너 구성 |

| 순번 | 동작 |
|---|---|
| 1 | 커밋 변수(`<서버>_COMMIT`, 예: `CHAWS_COMMIT`)가 비어 있으면 배포하지 않습니다 |
| 2 | 지정한 커밋이 `origin/main` 에 없으면 배포하지 않습니다 |
| 3 | 지정한 커밋으로 체크아웃한 별도 worktree(`~/.cache/aimbase-<서버>-build`)에서 빌드합니다. 맥 작업 폴더의 커밋하지 않은 변경은 포함되지 않습니다 |
| 4 | 배포한 서비스와 커밋을 각 서버의 `deploy-backup/deployed.log` 에 기록합니다 |
| 5 | 배포 전 이미지에 `pre-<시각>` 태그를 붙이고 되돌리기 명령을 출력합니다. 태그는 이미지마다 최근 2개를 보관합니다 |

대상 이름과 배포 순서의 상세는 운용 가이드 § 2-23 에 있습니다.

### 5-4. 새 운영 서버 추가

1. 서버에 Docker 를 설치하고 ssh 접속 계정과 Aimbase 폴더를 준비합니다.
2. `docker-compose.<서버>.yml` 과 `deploy/servers/<서버>.sh` 를 작성합니다. 기존 `chaws`, `wjbid` 파일을 참고합니다.
3. 서버에 비밀값 파일을 작성합니다(운용 가이드 § 2-9).
4. 두 파일을 `dev` 와 `main` 에 병합한 뒤 `<서버>_COMMIT=origin/main ./deploy.sh <서버>` 로 배포합니다.
5. 테넌트와 실행기 계정을 등록하고, 그 소비앱 담당 인계서를 `docs/인계/` 에 작성합니다.

### 5-5. 긴급 수정

`dev` 에 운영 반영 전인 변경이 있는 상태에서 운영 장애를 먼저 수정해야 할 때의 순서입니다.

1. `main` 에서 수정 브랜치를 생성합니다.
2. 수정하고 로컬에서 확인한 뒤 `main` 에 병합합니다.
3. 운영 서버에 그 커밋을 배포합니다.
4. 같은 수정을 `dev` 에도 병합합니다.

## 6. 운영 서버 관리

### 6-1. 일상 점검

서버의 Aimbase 폴더에서 실행합니다.

| 순번 | 점검 | 명령 | 정상 기준 |
|---|---|---|---|
| 1 | 컨테이너 상태 | `docker compose ps` | 전 컨테이너 `healthy` |
| 2 | 자원 사용량 | `docker stats --no-stream $(docker compose ps -q)` | 메모리 한도 이내 |
| 3 | 로그 | `docker compose logs --tail 200 <서비스>` | 오류 반복 없음 |
| 4 | 배포 이력 | `tail deploy-backup/deployed.log` | 서비스별 배포 시각과 커밋 |

### 6-2. 배포 대상과 되돌리기

운영 서버 배포 명령은 `<서버>_COMMIT=origin/main ./deploy.sh <서버>-<대상>` 입니다(예: `CHAWS_COMMIT=origin/main ./deploy.sh chaws-be`).

| 순번 | 대상 | 배포 범위 |
|---|---|---|
| 1 | (비움) | 그 서버의 기본 묶음을 차례로 배포합니다. 예: `./deploy.sh wjbid` |
| 2 | `be` | API 서버. 서버에 따라 DB, Redis, 문서 해석기를 먼저 기동합니다(기동 중이면 유지) |
| 3 | `agent`, `agent-<이름>` | 실행기 |
| 4 | `tts`, `sandbox` | 음성 생성기, 스킬 실행 컨테이너 |
| 5 | `bootstrap` | 설치 스크립트와 워크플로우 정의 등 서버 `build/` 에 둘 파일만 복사합니다. API 서버는 재기동하지 않습니다 |
| 6 | `init` | 처음 한 번 폴더와 비밀값 파일을 생성합니다(해당 서버만) |

배포 후 문제가 있으면 배포 때 출력된 되돌리기 명령을 서버의 Aimbase 폴더에서 실행합니다. API 서버의 예는 다음과 같습니다.

```bash
docker tag aimbase-api:pre-<시각> aimbase-api:latest && docker compose up -d --no-deps --force-recreate api
```

### 6-3. 정기 작업: 계정 1년 토큰

실행기는 계정 폴더의 1년 토큰으로 Claude CLI 를 기동합니다. 토큰이 없으면 요청이 `cli_account_token_missing`, 기한이 지나면 `cli_account_token_expired` 로 실패하므로 기한이 다가오면 새 토큰을 등록합니다. 운영 3PL 서버의 등록 명령은 다음과 같습니다.

```bash
ssh -t chaws 'cd /home/ubuntu/aimbase && bash build/chaws-bootstrap.sh token <대상> <계정>'
```

| 순번 | 대상 | 계정 폴더 | 계정 |
|---|---|---|---|
| 1 | `wms`, `3plgw` | `claude-accounts`(공용) | `work01`, `work02`, `work03` |
| 2 | `wes-cs` | `claude-accounts-wes-cs` | `work01`, `work02` |
| 3 | `wes-assist` | `claude-accounts-wes-assist` | `work01`, `work02`, `work03` |

1. 명령을 실행하면 실행기 컨테이너 안에서 `claude setup-token` 이 시작되고 승인 주소가 출력됩니다.
2. 맥 브라우저에서 해당 계정으로 승인하고 코드를 입력하면 `sk-ant-oat01-` 로 시작하는 값이 출력됩니다.
3. 이어지는 입력 칸에 그 값을 입력합니다.
4. 계정을 새로 추가한 경우 `bash build/chaws-bootstrap.sh connections <대상>` 을 실행하여 연결과 연결 묶음 구성원을 맞춥니다.

관리 화면의 플랫폼 메뉴 「실행기 계정 토큰」 에서 넣는 방법과 만료 알림 설정은 운용 가이드 § 2-22 를 참고합니다.

### 6-4. 장애 대응

| 순번 | 증상 | 확인 | 조치 |
|---|---|---|---|
| 1 | 실행기가 등록되지 않음 | 실행기 로그의 `Aimbase registration failed` | 실행기 env 파일(`agent*.env`)의 실행기 전용 키가 그 테넌트의 키인지 확인합니다(운용 가이드 § 2-9) |
| 2 | 요청이 `cli_account_token_missing` 또는 `cli_account_token_expired` 로 실패 | 해당 연결의 계정 폴더 | 6-3 의 방법으로 1년 토큰을 등록합니다 |
| 3 | 503 `connection_group_unavailable` | 연결 묶음의 모든 계정이 사용 한도에 도달 | 응답의 `retry_after` 이후 다시 요청합니다. 자주 발생하면 계정을 추가합니다 |
| 4 | 배포가 「origin/main 에 없습니다」 로 중단 | 지정한 커밋 | `main` 에 병합된 커밋을 지정합니다 |
| 5 | 배포가 「...가 없습니다」 로 중단 | 출력된 파일과 키 이름 | 안내된 비밀값 파일이나 키를 서버에 작성한 뒤 다시 배포합니다(운용 가이드 § 2-9) |
| 6 | 서버 디스크 부족 | `docker image ls` 의 `pre-` 태그 이미지 | 배포가 정상 완료되면 이미지마다 최근 2개를 제외하고 자동 삭제됩니다. 남아 있으면 오래된 `pre-` 태그 이미지를 정리합니다 |

## 7. 문서 위치

| 순번 | 문서 | 내용 |
|---|---|---|
| 1 | `CLAUDE.md` | 프로젝트 규칙(아키텍처, 멀티테넌시, 네이밍, 주의사항) |
| 2 | `docs/CR_변경_이력.md` | CR 목록과 상태 |
| 3 | `docs/CR-NNN_*.md` | CR 별 설계와 진행 기록 |
| 4 | `docs/T1-*`, `docs/T2-*`, `docs/T3-*` | 요구사항, 아키텍처, 상세 설계 |
| 5 | `docs/T1-10_용어표.md` | 화면과 문서의 용어 기준 |
| 6 | `docs/guides/aimbase-api-guide.md` | 소비앱 연동 API |
| 7 | `docs/guides/aimbase-ops-guide.md` | 서버 운영 절차 |
| 8 | `docs/CR/BACKLOG.md` | 미처리 과제 |
| 9 | `docs/협업/` | 다른 레포와의 계약과 요청 |
| 10 | `docs/기록/` | 인계, 완료 보고, 조사 기록 |
| 11 | `docs/인계/3PL_담당_Aimbase_인계서.md` | 3PL 소비앱 AI 기능별 프롬프트 위치와 고치는 방법 |

## 8. 진행 중인 일 (2026-11-30, CR 변경 이력 기준)

| 순번 | CR | 내용 | 상태 |
|---|---|---|---|
| 1 | CR-193 | 검사 반복에 코드 대조 결과 추가 | 개발기 반영 |
| 2 | CR-194 | 대화창 화면별 지난 대화 불러오기 | 설계중 |
| 3 | CR-200 | https 화면에서 위젯 열기 | 진행중 |
| 4 | CR-201 | 운영 배포의 되돌리기용 이미지 정리 | 진행중 |
| 5 | CR-207 | LexFlow 응답에 자료가 연결되지 않는 결함 | 개발기 반영 |
| 6 | CR-208 | 세션 없는 비스트림 대화의 응답 캐시 결함 | 개발기 반영 |

미처리 과제(BACKLOG)는 BL-001 부터 BL-006 까지 6건입니다. 상세는 `docs/CR/BACKLOG.md` 에 있습니다.

## 9. 작업 규칙

1. 소비앱 이름으로 분기하는 코드를 추가하지 않습니다.
2. 소비앱이 호출하는 API 를 변경하면 API 가이드를, 관리 기능을 변경하면 운용 가이드를 갱신하고 각 문서의 변경 이력에 기록합니다.
3. 운영 서버의 키와 비밀값은 서버의 비밀값 파일에만 둡니다. 저장소 파일에는 원문을 기록하지 않습니다.
4. `/api/v1/platform/**` 는 master DB 만 접근합니다.

## 10. 인계 시 확인 사항 (2026-12-04)

| 순번 | 항목 | 내용 |
|---|---|---|
| 1 | `main` 갱신 | 2026-12-04 `dev` 를 `main` 에 병합했습니다(GitHub PR #5, 병합 커밋 `90cd234c`). 이후 병합도 PR 의 병합 커밋 방식으로 합니다. 커밋 합치기(squash) 방식을 쓰면 `dev` 와 `main` 의 이력이 갈라져 다음 병합에서 충돌이 납니다 |
| 2 | 운영 3PL 서버 현재 커밋 | API 서버 `30f50f2d`(CR-198 운영 브랜치), 실행기 `980f4cb1`(CR-196). 두 커밋의 변경이 `dev` 에 있는 것을 확인했고, `dev` 는 `main` 에 병합되었습니다. 다음 운영 배포부터 `main` 의 커밋으로 바뀝니다 |
| 3 | 우진비드 AWS 서버 현재 커밋 | 지금까지 커밋 기록 없이 배포되어 확인할 수 없습니다. 다음 배포부터 `deployed.log` 에 기록됩니다 |
| 4 | 기존 운영 브랜치 | `chaws-crNNN` 브랜치 13개가 원격 저장소에 남아 있습니다. `main` 병합을 마쳤으므로 정리할 수 있습니다 |
| 5 | 맥 기본 작업 폴더 | `~/Documents/GitHub/bp-platform/aimbase` 는 `origin/dev` 보다 513커밋 뒤처져 있고, 커밋하지 않은 변경 파일이 205개 있습니다. 개발기 배포 전에 정리합니다 |
| 6 | 개발기 플랫폼 관리자 비밀번호 | 2026-12-03 14:27 에 변경했습니다. 값은 개발기 서버 `/home/therecommerce/aimbase/secrets/admin-password` 에 있습니다 |
| 7 | 자동 시험(GitHub Actions) | `main` 대상 PR 과 push 에서 실행되는 자동 시험이 시험 단계에 들어가기 전에 실패합니다. 서버 빌드의 자바 경로가 맥 경로로 고정되어 있고(`backend/gradle.properties`), 화면 빌드에 맥 전용 패키지가 필수 패키지로 들어가 있습니다(`frontend/package.json`). 별도 CR 로 수정합니다 |
