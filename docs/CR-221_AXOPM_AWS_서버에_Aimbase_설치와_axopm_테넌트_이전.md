# CR-221: AXOPM AWS 서버에 Aimbase 설치와 axopm 테넌트 이전

- 발번: 2026-12-04
- 요청: axopm-v5 CR-181 창(AWS 상용 이전)
- 규모: 소. 앱 소스 변경 없이 운영 서버 하나를 배포 틀(deploy/release.sh)에 더하고 테넌트 자료를 옮긴다. 새 API, 화면, 테이블 없음 (Aimbase 창 판정)
- 상태: 완료. 2026-12-05 07:20 운영 반영과 시험 끝
- 변경 이력 등록: CR_변경_이력.md (2026-12-04)
- 결정: 2026-12-04 22:12:43 사용자 "1~4논스트으로 진행"(CR-181 창). Aimbase 는 Aimbase 창이 설치
- 원본 요구사항: [origins/원본_요구사항_CR221_AXOPM_AWS_20261204.md](origins/원본_요구사항_CR221_AXOPM_AWS_20261204.md)

## 1. 요청

AXOPM 상용을 AWS(13.125.153.225)로 옮기면서 AXOPM 이 쓰는 Aimbase 도 같은 서버에 설치하고, 59.8.160.12 Aimbase 의 axopm_companyA 테넌트 자료를 옮긴다. 59 는 읽기만 한다. 앱이 ID 와 키를 그대로 쓰고 주소만 바꾸게 하는 것이 목표다.

## 2. 59 실측 (2026-12-04 22:20 KST, 읽기만)

| 항목 | 값 |
|---|---|
| 테넌트 | axopm_companyA, DB aimbase_axopm_companyA 436MB, 테넌트 마이그레이션 V99 |
| 자료 | 지식 소스 72(모두 BAAI/bge-m3), 임베딩 약 4.6만, 워크플로우 15, 실행 기록 6,639, 대화 세션 1,348, 연결 3, MCP 서버 4 |
| 최근 사용 | 신호 설명(EV-EXPLAIN) 워크플로우 14일 526회, 마지막 12-04 18:05 KST |
| 연결 | 8051ea0e Anthropic API(크레딧 소진, 앱이 쓰지 않음), 290a3c4c CLI 형식답(AIMBASE), 6c215520 CLI 코치(NATIVE, bash) |
| 실행기 | aimbase-agent-axopm, 이름 cli-runner-axopm, Claude 계정 폴더 local-agent-1(입찰 실행기와 같이 씀, 1년 토큰 만료 2027-04-27) |
| master 키 | e4b39c37 앱 정식 연동키(plat-d3d), 378a3a3f 관리 도구 키(plat-f84), ded083c8 실행기 키(plat-e46), test-key-1776116824(test-cli) |
| 업로드 파일 | aimbase-storage/axopm_companyA 11MB(지식 소스 원본) |
| 스킬 | 테넌트 스킬 묶음 0, 공용 스킬 묶음 0. 스킬 실행 컨테이너를 쓰지 않는다 |
| 코치 지시문 | 6c215520 의 system_prompt_override 가 59 MariaDB 주소와 읽기 전용 계정으로 AXOPM DB 를 조회하게 한다 |

## 3. 설치 설계

배포는 CR-211 의 소비앱별 운영 서버 틀을 따른다. `deploy/servers/axopm.sh` 와 `docker-compose.axopm.yml` 을 더하면 `AXOPM_COMMIT=<main 커밋> ./deploy.sh axopm-<대상>` 으로 올라간다. 운영 서버에는 origin/main 에 병합된 커밋만 올린다.

| 서비스 | 설치 | 근거 |
|---|---|---|
| rag-pipeline | 설치. 저장소 python-sidecar 로 서버에서 이미지를 만든다 | 지식 검색과 색인의 bge-m3 임베딩 |
| api | 설치. 127.0.0.1:8280, 172.17.0.1:8280 | 앱이 host.docker.internal:8280 으로 부른다 |
| aimbase-agent | 설치. 이름 cli-runner-axopm | CLI 연결 둘이 이 실행기로 간다 |
| skill-sandbox | 설치하지 않음 | 스킬을 쓰지 않는다 |
| 관리 화면(FE) | 설치하지 않음 | 밖에 열지 않는다. 관리는 ssh 터널로 API |

- DB 와 Redis 는 CR-181 이 띄운 /opt/axopm/infra 것을 host.docker.internal 로 쓴다. Redis 는 앱과 같은 인스턴스라 Aimbase 는 Redis DB 1 번을 쓴다
- 비밀값은 서버의 api.env, rag.env, agent.env 에만 둔다. `./deploy.sh axopm-init` 이 서버에서 만들고 화면에 찍지 않는다. DB 비밀번호는 infra/.env 의 POSTGRES_PASSWORD 를 읽는다
- 실행기 계정 폴더는 claude-accounts 아래에 두고, 실행기는 1년 토큰(oauth-token.json)으로만 CLI 를 띄운다(CR-196)

## 4. 자료 이전 설계

| 대상 | 방법 |
|---|---|
| 테넌트 DB | 59 에서 pg_dump(읽기), 새 서버에 같은 이름으로 복원. ID 가 그대로라 연결, 지식 소스, 워크플로우 ID 가 바뀌지 않는다 |
| master | tenants, subscriptions, user_tenant_map 의 axopm 행, api_keys 의 앱 키와 관리 도구 키 행을 그대로 넣는다. 키 해시가 같아 앱 키 값이 그대로 통한다 |
| 실행기 키 | 새 서버에서 실행기 전용 키를 새로 발급한다(59 실행기와 나눈다) |
| 연결 설정 | 복사본에서만 runner_api_key 를 새 서버 실행기 호출 키로, config_dir 을 새 계정 폴더로, 코치 지시문의 DB 주소를 새 서버 MariaDB 로 바꾼다 |
| 실행기 등록 기록 | 복사본의 agent_registry 는 59 실행기 것이라 비운다. 새 실행기가 스스로 등록한다 |
| 업로드 파일 | aimbase-storage/axopm_companyA 를 복사 |

다시 맞추기: 복원은 몇 번이든 다시 돌릴 수 있다. 앱 전환 직전에 한 번 더 돌려 그 사이 59 에 쌓인 대화, 실행 기록, 색인을 맞춘다. 전환 뒤에는 새 서버가 원본이라 돌리지 않는다.

## 5. 사용자 결정 (2026-12-04 22:35:44 「1, 1 로 진행」, 둘 다 ①)

1. 실행기 Claude 계정
   - ① AXOPM 전용으로 쓸 Max 계정의 1년 토큰을 새로 넣는다(우진과 같음). 59 의 다른 앱과 사용 한도를 나누지 않는다 (권장)
   - ② 59 와 같은 local-agent-1 계정의 1년 토큰을 새 서버에도 넣는다. 입찰 등 59 실행기와 한도를 같이 쓴다
   - 어느 쪽이든 사용자가 그 계정으로 승인하는 setup-token 을 한 번 친다(서버 실행기 안, 명령은 회신에 적는다)
2. 설치할 판
   - ① dev 를 main 에 병합하고 그 판으로 설치한다. 59 에서 AXOPM 이 지금 쓰는 것과 같은 동작이다 (권장)
   - ② 지금 main 판으로 설치한다. dev 에만 있는 코드 수정 6건(CR-214, 215, 216, 217, 218, 220)이 빠진다. 그 가운데 CR-214(LLM_CALL 요청마다 새 대화, 틀 변수의 객체를 JSON 으로)는 AXOPM 이 하루 수십 번 돌리는 LLM_CALL 워크플로우의 입력 문장을 바꾼다

## 5-1. CR-181 창에 묻는 것

- 코치 연결(6c215520) 지시문이 59 MariaDB 와 읽기 전용 계정 axopm_coach_ro 로 AXOPM DB 를 조회한다. 새 서버 MariaDB 에도 그 계정을 같은 비밀번호로 만드는가. 새 서버 복사본에서는 지시문의 주소를 host.docker.internal:3306 으로 바꾼다(실행기 컨테이너에서 172.17.0.1 로 닿는다)

## 6. 진행 기록

| 시각 (KST) | 내용 |
|---|---|
| 2026-12-04 22:17 | 착수. 59, 우진 AWS, 새 서버 읽기 조회 |
| 2026-12-04 22:28 | CR-181 창 회신: 새 서버 MariaDB 에 axopm_coach_ro 를 59 와 같은 비밀번호 해시와 권한으로 만든다. 지시문 주소는 host.docker.internal:3306 |
| 2026-12-04 22:33 | 배포 파일 커밋 1ea5a2b3, dev 반영 |
| 2026-12-04 22:34 | `./deploy.sh axopm-init`. 서버에 api.env, rag.env, agent.env 와 폴더를 만듦 |
| 2026-12-04 22:35:44 | 사용자 결정 「1, 1 로 진행」(CR-181 창). 실행기 계정은 AXOPM 전용 Max 계정 1년 토큰을 새로, 설치 판은 dev 를 main 에 병합한 판 |
| 2026-12-04 22:39 | dev 를 main 에 병합(PR #7, 923f4933). 설치 시작 `AXOPM_COMMIT=923f4933 ./deploy.sh axopm-rag-pipeline`, `axopm-be` |
| 2026-12-04 22:50 | 첫 이전이 서비스를 멈춘 뒤 끝까지 돌지 않음. 원격 스크립트를 표준 입력으로 보내 `docker compose exec -T` 가 나머지를 삼킨 것. 서버에 restore.sh 파일로 보내고 끝 표시 줄로 확인하게 고침(c0a6c561). 토큰 만료 알림 주소와 열쇠도 옮김(54b016e6). PR #8 로 main 병합(57a43c64) |
| 2026-12-04 22:56 | 이전 다시 실행. 59 에서 22:56:09 KST 에 받기 시작한 자료. AWS 건수가 59 와 같음(임베딩 46,001, 실행 기록 6,638, 대화 메시지 2,473, 지식 소스 72). CLI 연결 2개 계정 폴더 axopm01, 59 주소 남은 연결 0 |
| 2026-12-04 23:06 | `AXOPM_COMMIT=57a43c64 ./deploy.sh axopm-be`, `axopm-agent`. 셋 다 healthy, 실행기 cli-runner-axopm 등록(ACTIVE). 계정 폴더에 1년 토큰을 넣는 사용자 승인 대기 |
| 2026-12-05 06:52 | 사용자가 실행기 계정 axopm01 에 1년 토큰을 넣음(만료 2027-12-05) |
| 2026-12-05 06:53 | 전환 직전 자료 다시 맞춤. 59 에서 06:53:47 KST 에 받기 시작한 자료. 건수가 59 와 같음 |
| 2026-12-05 06:57 | 시험 호출 500. 앱이 보내는 모델 claude-sonnet-4-5 가 2026-11-30 에 종료된 모델이라 CLI 가 거절했다. 요청에 적힌 모델이 연결 모델보다 앞선다. 앱 설정 AIMBASE_MODEL=claude-sonnet-5-5 로 고치기로 하고 CR-181 창에 넘김 |
| 2026-12-05 07:09 | CR-181 창이 앱을 AWS Aimbase(host.docker.internal:8280, 모델 claude-sonnet-5-5)로 전환. 형식답, 지식 검색 200 |
| 2026-12-05 07:15:22 | 사용자 승인 「1」(CR-181 창). 코치 DB 조회 실패는 실행기 이미지에 pymysql 이 없어서다. 이미지 pip 목록에 넣음(7b2171f7, PR #9 병합 71a03291) |
| 2026-12-05 07:19 | `AXOPM_COMMIT=71a03291 ./deploy.sh axopm-agent`. 코치 연결 시험 200. host.docker.internal:3306 으로 AWS MariaDB(axopm-infra-mariadb-1)를 조회 |

## 7. 결과

- 상용 AXOPM 앱이 2026-12-05 07:09 부터 AWS Aimbase 를 부른다. 59 의 axopm_companyA 자료는 06:53:47 KST 까지 옮겼고 59 에서는 지우지 않았다
- 앱 설정에서 바뀐 값은 AIMBASE_BASE_URL=http://host.docker.internal:8280 과 AIMBASE_MODEL=claude-sonnet-5-5 둘이다. 테넌트, 연결, 지식 소스, 워크플로우 ID 와 앱 키는 그대로다
- 새로 둔 비밀값: 실행기 전용 키(/opt/axopm/aimbase/agent.env), 플랫폼 관리자 비밀번호(/opt/axopm/aimbase/secrets/admin-password)
- 따로 다룰 것: 실행기 기록에 코치 지시문이 그대로 찍혀 읽기 전용 DB 계정 비밀번호가 기록에 남는다(59 도 같다). 59 실행기 이미지에도 pymysql 이 없다(AXOPM 은 이제 59 를 쓰지 않는다)
