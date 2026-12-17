# CR-254: 맥 음성 서버 자동 시작, 회사 목록의 비밀번호 해시 제거, API 키 거절 사유 표시

- 유형: 변경, 결함
- 규모: 중. 오류 코드가 더해지고 응답 칸이 줄며 맥 서버의 등록 방식이 바뀐다. 새 주소, 화면, 테이블은 없다
- 요청: 컨타 bp-office-30959(뒤에 bp-office-69627). 사용자 승인 2026-12-18 05:16:09 「1=1」
- 원본: docs/origins/원본_요구사항_CR254_맥_음성_서버_자동_시작과_응답_두_건_20261218.md
- 앞 건: CR-251(맥 포트 접속 제한), CR-237(실행기 계정 API 키), CR-213(계정 사용 막힘), TR-002 4절
- 상태: 진행중

## 1. 맥 음성 서버 자동 시작 (BIZ-373)

### 1-1. 지금

| 순번 | 내용 | 본 곳 |
|---|---|---|
| 1 | 두 서버는 사용자 로그인 세션(`gui/501`)의 LaunchAgents 로 등록돼 있어 로그인해야 켜진다 | `launchctl print gui/501/com.aimbase.transcribe` |
| 2 | 2026-12-18 01:25:45 에 맥이 켜졌고 04:50 에 로그인, 04:51:00 에 두 프로세스가 시작됐다. 3시간 25분 동안 응답이 없었다 | `kern.boottime`, `last`, 프로세스 시작 시각 |
| 3 | 프로세스가 시작되고 포트가 열리기까지 약 15초, 모델까지 준비되기까지 음성 합성 32초, 받아쓰기 38초(맥이 켜진 직후) | 두 서버 `sidecar.log` |
| 4 | 로그인 전에도 유선 망(en0)과 사용자 폴더를 쓸 수 있다. FileVault 가 꺼져 있다 | `route`, `fdesetup status` |
| 5 | 로그인 화면과 무관한 세션(`user/501`, Background)에서 두 서버의 파이썬으로 작은 GPU 계산이 된다 | 2026-12-18 05:18 실행. `Device(gpu, 0)` |

5번은 로그인한 상태에서 잰 값이다. 로그인 전은 설치 스크립트의 검사(시스템 영역)와 맥 재시작으로 확인한다.

### 1-2. 바꾸는 것

두 서버를 시스템 서비스(`/Library/LaunchDaemons`)로 등록하고 `UserName` 을 사용자 계정으로 둔다. 저장소 `deploy/mac-voice-servers/` 에 둔다.

| 순번 | 파일 | 하는 일 |
|---|---|---|
| 1 | `install.sh` | 관리자 권한으로 한 번 실행한다. 아래 순서로 바꾸고, 확인에 실패하면 스스로 되돌린다 |
| 2 | `uninstall.sh` | 시스템 서비스를 빼고 로그인할 때 켜지는 등록으로 되돌린다 |
| 3 | `check.sh` | 맥을 다시 켠 뒤 실행한다. 맥이 켜진 시각, 두 서버와 모델이 준비된 시각, 로그인한 시각을 견줘 로그인 전에 켜졌는지 알린다. 관리자 권한이 필요 없다 |
| 4 | `com.aimbase.transcribe.plist`, `com.aimbase.tts.plist` | 시스템 서비스 등록 견본. 두 서버 `deploy/` 에 있던 로그인용 견본을 대신한다 |

`install.sh` 의 순서:

| 순번 | 할 일 | 실패하면 |
|---|---|---|
| 1 | 시스템 영역에서 사용자 계정으로 작은 GPU 계산을 해 본다 | 서버를 멈추지 않고 끝낸다 |
| 2 | 8292, 8392 에 열린 연결이 있는지 본다 | 회의 중일 수 있어 멈추지 않고 끝낸다. `--force` 로 넘길 수 있다 |
| 3 | 받아쓰기, 음성 합성 차례로 로그인용 등록을 빼고(파일은 `~/Server/launchagents-backup/` 으로 옮기고 그 등록은 막는다) 시스템 서비스로 등록한다 | 되돌린다 |
| 4 | 모델까지 준비됐는지(`stream_loaded`, `loaded`), 프로세스 주인이 사용자 계정인지, 짧은 글이 소리로 만들어지는지 본다 | 되돌린다 |
| 5 | 서버마다 멈춘 시간을 보여 준다 | |
| 6 | 정전 뒤 전기가 들어오면 맥을 스스로 켤지(`pmset autorestart`) 묻는다 | 기본은 그대로 둔다 |

- 로그인용 등록을 막아 두므로(`launchctl disable gui/<번호>/<이름>`) 예전 `install-mac.sh` 를 돌려도 같은 서버가 두 번 켜지지 않는다.
- 소스를 고쳐 다시 설치하는 `install-mac.sh` 두 개는 파일만 바꾸고 떠 있는 서버를 종료한다. launchd 가 새 파일로 다시 켠다. 서버가 사용자 계정으로 돌아 관리자 권한이 필요 없다. 등록이 없는 맥이면 `install.sh` 를 실행하라고 알린다.
- 자동 로그인(`autoLoginUser`)은 쓰지 않는다. 맥 앞에 앉은 사람이 누구든 로그인된 화면을 쓰게 된다.

## 2. 응답에서 DB 계정 빼기 (BIZ-372)

| 순번 | 창구 | 실리던 것 |
|---|---|---|
| 1 | `GET /platform/tenants`, `GET /platform/tenants/{id}` 의 `tenant`, `PUT /platform/tenants/{id}` | 테넌트 |
| 2 | `GET /apps/{appId}/tenants`, `GET`, `PUT /apps/{appId}/tenants/{tenantId}` | 테넌트 |
| 3 | `GET /platform/apps/{appId}/tenants`, `GET /platform/apps/{appId}` 의 `tenants` | 테넌트 |
| 4 | `GET /platform/apps`, `GET /platform/apps/{appId}` 의 `app`, `PUT /platform/apps/{appId}` | App. 같은 두 칸이 있다 |

- 만들기 응답(`TenantOnboardingResult`, `AppOnboardingResult`), 회사 준비 창구(`/app-tenants`)에는 없다.
- 관리 화면은 `dbName` 만 보여 주고 두 칸을 읽지 않는다. 타입 정의에 `dbUsername` 이 있었을 뿐이라 함께 지운다. 이 맥에 있는 소비앱 소스에도 이 응답의 두 칸을 읽는 곳이 없다(bp-office 의 같은 이름 칸은 자기 회사 테이블이다).
- `TenantEntity`, `AppEntity` 의 두 칸을 JSON 으로 내보내지 않게 한다. 엔티티를 내보내는 창구가 열 곳이라 창구마다 고치면 다음에 더하는 창구가 또 빠진다. 나머지 칸은 이름과 값이 그대로다.

## 3. API 키 거절 사유 (BIZ-371)

### 3-1. 원인

엔진은 모델 호출 실패를 `RuntimeException("LLM call failed: ...")` 으로 감싸 올린다. 계정 한도, 토큰 없음, 계정 사용 막힘은 어댑터가 종류 있는 예외로 바꿔 503 과 사유가 나가지만, 키 거절은 종류가 없어 처리기가 없고 Spring 기본 500 이 된다. 길이 둘이다.

| 순번 | 길 | 지금 오는 신호 |
|---|---|---|
| 1 | 명령줄 Claude(`anthropic-cli`) 연결, 계정 폴더에 API 키(CR-237) | `is_error=true` 결과 글 「Invalid API key」 |
| 2 | Claude API(`anthropic`) 연결의 키 | SDK `UnauthorizedException`(HTTP 401) |

### 3-2. 바꾸는 것

지금 규칙(계정 문제는 503, 머리로 사유를 구분, 그룹은 5분 빼고 다음 멤버)을 그대로 따른다.

| 순번 | 길 | 메시지 | 비실시간 |
|---|---|---|---|
| 1 | 명령줄 Claude | `cli_account_key_rejected:<계정 폴더>: Invalid API key` | 503 |
| 2 | Claude API | `llm_api_key_rejected:anthropic: Invalid API key` | 503 |

- 뒤의 글은 공급자가 보낸 글을 옮기지 않고 정해 둔 글이다. 공급자에 따라 거절 글에 키 일부를 싣는다.
- 1번은 실행기가 머리를 붙이고 api 가 예외로 바꾼다. 그래서 api 와 실행기를 함께 올린다. 실행기만 옛 판이면 지금처럼 500 이고, api 만 옛 판이면 사유가 `cli_runner_unreachable` 안에 싸여 지금과 같다.
- 그룹의 명령줄 멤버는 토큰 없음과 같이 그 멤버를 5분 빼고 다음 멤버로 넘긴다(BIZ-128). Claude API 멤버는 전부터 모든 실패에서 넘긴다.
- 워크플로우 실행 기록에는 위 메시지가 남는다. 「Invalid API key」 가 그대로 들어 있어 IT-46-003 의 기대결과가 유지된다.
- 실시간은 전과 같이 SSE 오류로 끝난다.

## 4. 시험

단위시험은 T3-5 의 TC-CG-128 ~ 131, TC-TENANT-254-001. 통합 시험항목과 결과는 이 문서 6절에 적는다.

## 5. 반영 순서

| 순번 | 대상 | 무엇 | 누가 |
|---|---|---|---|
| 1 | 개발기 59 | api 와 실행기 | 컨타 승인 뒤 이 창 |
| 2 | 맥 | `sudo bash install.sh` | 사용자. 회의가 없는 때 |
| 3 | 맥 | 다시 켜고 로그인하지 않은 채 3분 뒤 로그인, `check.sh` | 사용자가 시간을 정함 |
| 4 | 운영 chaws | api 와 실행기 | 사용자가 정함 |

## 6. 결과

### 6-1. 로컬 (2026-12-18 05:33, 맥)

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 백엔드 전체 단위시험(`:cli-runner:test`, `:platform-core:test`) | 통과 2416, 실패 0, 건너뜀 2 |
| 2 | 테넌트, App 조회 창구 7곳과 `PUT /platform/tenants/{id}` | 200. 두 칸과 해시 모양의 값이 없고 나머지 칸은 그대로다. 남은 `PUT` 두 곳은 단위시험으로 본다 |
| 3 | 지어낸 키를 넣은 `anthropic` 연결의 비실시간 대화 | 503 `llm_api_key_rejected:anthropic: Invalid API key` |
| 4 | 지어낸 키를 넣은 계정 폴더로 실행기를 띄운 `anthropic-cli` 연결의 비실시간 대화 | 503 `cli_account_key_rejected:<계정 폴더>: Invalid API key` |
| 5 | 3, 4 와 같은 연결의 워크플로우 LLM_CALL | 실행 기록의 오류에 「Invalid API key」 가 남는다 |
| 6 | 지어낸 키가 응답, api 기록, 실행기 기록에 있는지 | 없음 |
| 7 | 맥 설치, 되돌리기, 확인 스크립트 | 가짜 서버 둘(`user/501`)로 설치 성공, 확인 실패 때 되돌리기, 예전 등록의 이중 실행 막힘을 봤다. 실제 서버는 멈추지 않았다 |

3 ~ 6 은 임시 테넌트를 만들어 보고 지웠다.

### 6-2. 개발기 59 (2026-12-18 05:38 ~ 05:43)

사용자 승인 2026-12-18 05:36:31. dev 390eefd5 를 `deploy.sh mcp` 로 올렸다.

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | 올리기 전 실행 중인 AI 작업 | 테넌트 10곳 모두 실행 중인 워크플로우 0건, 최근 30분 대화 0건 |
| 2 | 함께 올라간 것 | 떠 있던 파일과 클래스별로 견줬다. api 는 CR-254 만. 실행기는 12/09 판이라 dev 에 있던 CR-230, CR-237, CR-248(MCP SDK 2.1.0)이 함께 올라갔다 |
| 3 | 서버와 실행기 | api 와 실행기 9개가 healthy 이고 아홉 개 모두 다시 등록됐다(`ACTIVE`). 실행기마다 짧은 대화 1건이 200 으로 답했다 |
| 4 | 테넌트, App 조회 창구 7곳 | 200. 두 칸과 해시 모양의 값이 없고 나머지 칸은 그대로다 |
| 5 | 지어낸 키의 비실시간 대화 | `anthropic` 503 `llm_api_key_rejected:anthropic: Invalid API key`, `anthropic-cli` 503 `cli_account_key_rejected:<계정 폴더>: Invalid API key`. 응답과 두 기록에 키 값이 없다. 만든 연결 둘은 지웠다 |
| 6 | 되돌릴 앞 버전 | 59 에 이미지 `pre-cr254` 10개와 `~/aimbase/backup/pre-cr254/` 의 jar 둘 |

3 을 보다가 AI 가 실행기에 있는 도구(`get_current_time`)를 부르면 `remote_execution_failed` 로 실패하는 것을 봤다. api 가 실행기를 공인 주소의 MCP 포트(예 8303)로 부르는데 그 포트는 밖으로 열려 있지 않다. 2026-06-15, 2026-11-25 실행 기록에도 같은 오류가 있어 이번 반영 탓이 아니다. 이 CR 에서는 고치지 않았다.

### 6-3. 통합 시험항목

FlowGuard AIMBASE 에 새로 저장했다. 판정은 돌리지 않았다.

| 순번 | 번호 | 확인하는 것 | 기대결과 |
|---|---|---|---|
| 1 | IT-39-017 | 테넌트와 App 응답에 DB 접속 계정 이름과 비밀번호 해시가 실리지 않는다 | 5 |
| 2 | IT-46-007 | Claude 가 API 키를 거절하면 비실시간 대화가 503 과 사유로 답하고 키 값은 남지 않는다 | 4 |

### 6-4. 남은 것

| 순번 | 대상 | 내용 |
|---|---|---|
| 1 | 맥 | CR-253 의 받아쓰기 서버 수정이 끝난 뒤 사용자가 `sudo bash ~/Server/voice-autostart/install.sh` 를 실행한다. 시스템 영역의 GPU 계산은 이때 처음 확인된다 |
| 2 | 맥 | 다시 켠 뒤 `bash ~/Server/voice-autostart/check.sh`. 시각은 사용자가 정한다 |
| 3 | 운영 chaws | 사용자가 시각을 정한다 |
