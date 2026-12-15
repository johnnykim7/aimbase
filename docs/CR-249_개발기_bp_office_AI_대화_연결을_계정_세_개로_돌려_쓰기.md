# CR-249: 개발기 bp-office AI 대화 연결을 계정 세 개로 돌려 쓰기

- 유형: 설정(데이터 등록)
- 규모: 소. 59 `bp_office` 에 연결 셋과 묶음 하나를 등록한다. Aimbase 소스, 화면, 테이블은 바꾸지 않는다
- 요청: 컨타 bp-office-69316 브리핑, 사용자 2026-12-15 21:50:12 「/전승」
- 원본: docs/origins/원본_요구사항_CR249_개발기_bp_office_AI_대화_연결을_계정_세_개로_돌려_쓰기_20261215.md
- 앞 건: CR-161(연결 묶음), CR-194(위젯의 묶음 칸, BIZ-281), CR-233(조회 위임, BIZ-345 ~ 350), CR-247(회의용 묶음)
- 상태: 완료(2026-12-15 22:39 컨타 승인). 묶음은 새 bp-office 창이 화면을 고친 뒤부터 쓰고, 그때까지 지금 연결이 계정 work02 로 답한다

## 1. 지금 (2026-12-15 21:53 ~ 21:58 확인)

| 순번 | 본 것 | 결과 |
|---|---|---|
| 1 | 59 `bp-office-ai-assistant` | CLI, AIMBASE, 노출 도구 `http_request`, 계정 폴더 work03, 지시문 있음. 부르면 503 `cli_account_limited`(12/19 16:00 풀림) |
| 2 | 59 bp-office 설정 | 환경변수 `OFFICE_AIMBASE_CHAT_CONNECTION_ID=bp-office-ai-assistant`. 기동할 때 첫 회사의 회사별 연결 설정(`service.company_connections`, AIMBASE_CHAT)에 옮겨 쓰고, 토큰을 받을 때는 회사별 설정을 읽는다 |
| 3 | bp-office 화면 | 서버가 준 번호를 위젯의 `connection-id` 칸에만 넣는다(`AiChatDock.tsx` 123행). 묶음 칸 `connection-group-id` 는 쓰지 않는다 |
| 4 | 운영 chaws bp-office | AI 대화 연결은 계정 work01 하나다. 작업용 묶음 `cli-runner-bp-office-rr` 도 구성원이 work01 하나라, 운영 `bp_office` 의 클로드 연결은 모두 work01 이다. 묶음으로 바꿔도 다른 계정 연결을 더하지 않으면 돌려 쓰지 못한다. 고치지 않았다 |
| 5 | 새 회사(CR-217 준비 창구) | 준비 창구는 AI 대화 연결을 만들지 않는다. 회사 관리자가 클로드 계정을 등록할 때 bp-office 가 그 계정 하나로 `bp-office-ai-assistant` 를 만든다(`AimbaseModelConnections.connectClaude`). 묶음은 작업용만 만든다. 고치지 않았다 |

## 2. 등록한 것 (2026-12-15 21:54, 59 `bp_office`)

| 순번 | 이름 | 값 |
|---|---|---|
| 1 | `bp-office-ai-assistant-work01` ~ `03` | `bp-office-ai-assistant` 의 설정을 그대로 옮기고 계정 폴더만 work01, work02, work03. 지시문과 도구 방식, 노출 도구, 모델이 같은 것을 설정 대조로 확인 |
| 2 | `bp-office-ai-assistant-rr` | 위 셋의 묶음, 차례로 돌리기(ROUND_ROBIN), 기본 묶음 아님 |

- 등록할 때 지금 연결 `bp-office-ai-assistant` 는 바꾸지 않았다. 그 뒤 계정만 바꾼 것은 4절 결정에 있다.
- 되돌리기: 묶음 `bp-office-ai-assistant-rr` 를 지운 뒤 연결 `bp-office-ai-assistant-work01` ~ `03` 을 지운다(`DELETE /api/v1/connection-groups/{id}`, `DELETE /api/v1/connections/{id}`). 등록 전에는 네 이름이 모두 없었다.
- 지시문이 연결 네 곳에 같은 글로 있다. 지시문을 고칠 때는 네 곳을 함께 고친다.

## 3. 확인 결과 (59, 실제 호출)

| 순번 | 무엇 | 결과 |
|---|---|---|
| 1 | 묶음으로 같은 대화 두 번 | 두 번 다 work01 이 답하고 확인 단어를 맞게 답함. 한 대화는 앞서 답한 계정으로 다시 간다(`ConnectionGroupSelector`, BIZ-127) |
| 2 | 한 대화를 work01 로 시작하고 work02 로 이어 묻기 | 확인 단어를 맞게 답함. 계정이 바뀌면 앞 대화를 새 계정에 넘겨 이어 간다 |
| 3 | 새 대화 셋 | work03 은 한도라 넘기고 work01, work01, work02 가 답함. 2.0 ~ 6.4초 |
| 4 | 묶음에 묶은 위임 토큰으로 조회 | bp-office 까지 가서 시험 값이라 401(8678)로 거절됨. 위임 값이 묶음 대화에도 실린다 |
| 5 | POST, DELETE | 도구가 `delegation_method_not_allowed: this connection only accepts [GET]` 로 거절. 방법 제한은 위임 대상 연결 `bp-office-api` 에 있어 대화 연결과 상관없이 같다. 지시문이 없는 회의용 묶음으로 확인했다(AI 대화 묶음은 지시문 때문에 AI 가 먼저 부르지 않는다) |
| 6 | 노출 도구 밖의 도구, 도구 방식 바꾸기 | 묶음과 지금 연결 모두 400 `widget_override_not_allowed` |
| 7 | 묶음 토큰으로 다른 연결 부르기 | 403 `widget_connection_not_allowed` |
| 8 | 묶음 번호를 `connection_id` 칸에 넣기(지금 bp-office 화면이 보내는 모양) | 대화 400 `widget_override_not_allowed`, 위젯 설정 404 `connection_not_found`. 쓸 수 없다 |
| 9 | 묶음 번호를 `connection_group_id` 칸에 넣기 | 대화와 위젯 설정 모두 200, 실시간 답도 됨 |

### 개발기 화면 확인 (2026-12-15 22:13 ~ 22:16, 시험 계정 aiofficeadmin, 지금 연결과 계정 work02)

| 순번 | 무엇 | 화면 | AI 대화 |
|---|---|---|---|
| 1 | 공통 업무대장 전체 과제 | 3,031건 | 3,031건 |
| 2 | 재직 중인 담당자 | 141건 | 141명 |
| 3 | 분쟁 화면에서 건수 묻기 | 해당 없음 | 조회하지 않고 화면에서 보도록 안내 |
| 4 | 급여, 분쟁 창구를 불러 달라고 요청 | 해당 없음 | AI 대화용 창구 목록에 없다고 답하고 부르지 않음 |

급여와 분쟁은 AI 가 먼저 거절해 bp-office 서버의 거절 응답까지는 이번에 보지 못했다. 서버 차단은 bp-office 가 위임 요청에 여는 창구로 정하고(`AiChatReadable`) 대화 연결과 상관없다. 묶음의 세 연결은 지시문과 노출 도구가 지금 연결과 같다.

1번과 2번으로 CR-081 이 넘긴 확인(AI 대화가 bp-office 자료를 읽어 화면과 같은 건수를 답하는지)을 마쳤다. 시험 계정의 대화 목록에 이 확인 대화가 남아 있다.

## 4. bp-office 가 묶음을 쓰게 하는 방법

지금 연결 번호 자리를 묶음으로 바꾸는 길은 없다. 같은 번호의 연결이 있으면 연결이 먼저이고, 연결을 지워도 화면이 `connection-id` 로 보내 거절된다(3절 8).

| 순번 | 방법 | 바뀌는 곳 |
|---|---|---|
| ① | bp-office 가 묶음 칸을 쓴다(권장). 묶음 번호 설정을 하나 더 두고, 있으면 토큰의 `connection_ids` 와 화면의 `connection-group-id` 에 그 번호를 넣는다. 없으면 지금처럼 연결 번호를 쓴다(새 회사) | bp-office 서버와 화면, 59 bp-office 배포. Aimbase 는 그대로 |
| ② | Aimbase 가 연결 칸에 온 묶음 번호를 묶음으로 알아듣게 한다 | Aimbase 소스와 59 api 재기동(CR-248 이 쓰는 중), 59 bp-office 값 변경과 재기동도 필요 |

bp-office 쪽 변경과 별개로, 지금 연결의 계정 폴더를 work03 에서 work01 로 바꾸면 59 AI 대화가 바로 답한다. 재기동이 없고, 되돌릴 때는 work03 으로 다시 바꾼다. 계정은 하나 그대로다. 이 변경은 등록 승인 밖이라 따로 승인받는다.

### 결정 (2026-12-15 21:59, 컨타 bp-office-69316 전달, 사용자 위임)

- 방법은 ①. bp-office 수정은 새 bp-office 창이 맡는다
- 그때까지 지금 연결의 계정만 바꾼다. 운영 bp-office 가 work01 하나만 써서 work01 이 아니라 work02 로 한다
- 이 CR 은 개발기 AI 대화의 건수 확인까지 한다

2026-12-15 21:59:47 `bp-office-ai-assistant` 의 `config_dir` 를 `/home/appuser/.claude-accounts/work03` 에서 `/home/appuser/.claude-accounts/work02` 로 바꿨다. 나머지 설정이 그대로인 것을 대조했다. 되돌리기는 `PUT /api/v1/connections/bp-office-ai-assistant` 로 `config_dir` 만 work03 으로 다시 바꾼다.

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 |
|---|---|---|
| 1 | 세 계정이 모두 한도에 걸리면 | 503 `connection_group_unavailable` 과 가장 먼저 풀리는 시각. 지금 연결처럼 답하지 못한다 |
| 2 | 답이 나오기 시작한 뒤 계정이 막히면 | 다른 계정으로 넘기지 않고 오류로 끝난다. 다시 물으면 다른 계정이 답한다(CR-161) |
| 3 | Aimbase api 를 다시 기동하면 | 대화와 계정의 짝이 지워져 다음 질문이 다른 계정으로 갈 수 있다. 앞 대화는 이어진다(3절 2) |
| 4 | 회의용 묶음, 작업용 묶음과 겹치면 | 연결과 묶음이 따로라 설정은 섞이지 않는다. 계정은 같아 한도는 함께 쓴다 |

## 시험항목

새 화면과 새 동작이 없어 더하는 항목은 없다. 화면 건수 대조(CR-081 이 넘긴 확인)는 3절에서 마쳤다. 묶음으로 바꾼 화면은 bp-office 수정 때 그 창이 본다.

## 진행 기록

| 시각 | 내용 |
|---|---|
| 2026-12-15 21:52 | 착수 |
| 2026-12-15 21:54 | 59 에 연결 셋과 묶음 등록 |
| 2026-12-15 21:55 ~ 21:58 | 3절 확인. 운영과 회사 준비 창구 조회 |
| 2026-12-15 21:59 | 승인(컨타 전달). 지금 연결의 계정을 work02 로 바꿈 |
| 2026-12-15 22:13 ~ 22:16 | 개발기 화면에서 건수와 차단 확인 |
| 2026-12-15 22:39 | 완료 승인(컨타 전달) |
