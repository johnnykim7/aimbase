# CR-233 bp-office AI 대화 조회 위임 싣기

> 설계 버전: 1.0 | 최종 수정: 2026-12-10 | 관련 CR: CR-233

- 원본 요구사항: [origins/원본_요구사항_CR233_bp_office_AI_대화_조회_위임_20261209.md](origins/원본_요구사항_CR233_bp_office_AI_대화_조회_위임_20261209.md)
- 요청: bp-office CR-069(전 화면 AI 대화 단추) 워커, 수동협업 작업 ID `CR-069-AI대화`. bp-office `docs/협업/aimbase_요청_CR-069_AI_대화_조회_위임.md`
- 앞 건: CR-054(http_request 도구와 HTTP 연결), CR-058(위젯 토큰), CR-129(연결 노출 도구), CR-178, CR-194(대화 주인 user_ref, 함께 보기 키), CR-183, CR-185(실행기가 싣는 대화 세션 머리글), CR-206(토큰에 묶은 허용 자료), CR-215(회사 시스템 연결)
- 규모: 중. 저장소 간 계약(위젯 토큰 발급 칸)이 늘고 토큰 발급, 인증, 대화 요청, 도구 실행 네 곳이 바뀐다. 새 테이블은 없다(Redis 키 둘). 실행기(cli-runner, aimbase-agent)와 위젯은 바뀌지 않는다
- 사용자 승인: 2026-12-09 23:57:07 「1」(조회 위임 값은 서버에만 두고 토큰 기한에 지움, 위임이 실린 토큰은 AI 도우미 연결로만 대화, bp-office 주소 읽기 호출에만 서버가 값을 붙이고 AI 가 쓴 값은 버림, CLI 실행기 연결도 같게)
- 기능 ID: PRD-690 ~ PRD-693
- 규칙: BIZ-345 ~ BIZ-351
- 단위시험: TC-CHT-215 ~ TC-CHT-222
- 번호 대역: 다른 가지가 PRD-686, BIZ-341, TC-CHT-209 까지 쓰고 있어(12/10 모든 가지 확인) PRD-690, BIZ-345, TC-CHT-215 부터 잡았다
- 상태: 완료 (2026-12-11). 운영 chaws api 반영 2026-12-10 14:51(main 3577a7bd), 개발기 59 는 bp-office 화면에서 위임 대화까지 확인. 운영 위임 대화 확인은 bp-office CR-069 운영 반영 때 그 창이 한다(14절 5번). FlowGuard 시험항목 저장 남음(로그인 끊김)

## 1. 범위

### 1.1 넣는 것

| 순번 | 기능 | 기능 ID | 바뀌는 곳 |
|---|---|---|---|
| 1 | 조회 위임 받기: 위젯 토큰 발급에 `delegation`(대상 HTTP 연결, 값)을 받는다. 값은 Aimbase 서버(Redis)에만 두고 토큰 기한이 지나면 지운다. 토큰에는 값 대신 위임 번호만 싣는다 | PRD-690 | 토큰 발급, 인증 |
| 2 | 대화 연결 고정: 위젯 토큰 발급에 `connection_ids` 를 받아, 그 토큰의 대화는 목록 안의 연결과 연결 묶음으로만 한다. 조회 위임을 받는 토큰은 이 칸이 있어야 한다 | PRD-691 | 토큰 발급, 대화 요청 |
| 3 | 조회 위임 싣기: 위임이 묶인 대화에서 http_request 가 위임 대상 연결을 부를 때만 서버가 위임 값을 머리글에 싣는다. AI 가 쓴 같은 이름 머리글과 인증 머리글은 버린다. 대상 연결에 정한 방법(처음 GET)만 부른다. API 연결과 CLI 연결이 같다 | PRD-692 | 도구 실행 |
| 4 | 위임 대화 잠금: 위임이 묶인 대화는 연결의 노출 도구 안의 도구만 쓰고, 위임 대상이 아닌 HTTP 연결을 부르지 않는다. 요청의 도구 방식, 작업 폴더, 액션 켜기를 받지 않고, 허용 자료 목록 밖의 지식 자료를 찾지 않는다 | PRD-693 | 대화 요청, 도구 실행 |

### 1.2 넣지 않는 것

- 범위 판정. bp-office 서버가 조회 위임 값으로 묻는 사람을 확인하고 화면과 같게 판정한다
- 새 MCP 도구. AI 도우미는 bp-office 의 기존 읽기 창구를 http_request 로 부른다
- 관리 화면. HTTP 연결의 `delegation` 설정과 연결의 노출 도구는 연결 API 로 넣는다(CR-215 와 같다). HTTP 연결을 등록하는 화면은 지금도 없다
- 위임 값을 암호화해 보관하기. 값은 Redis 에 토큰 기한(최대 3600초)만 머물고 디스크 테이블에 쓰지 않는다. bp-office 는 해시만 저장하고 토큰마다 새 값을 만든다
- 실행기 수정. CLI 는 서버 도구 통로로 http_request 를 부르고 도구는 서버에서 돈다. 위임 값은 실행기와 CLI 에 가지 않는다
- 위임 토큰이 아닌 위젯 대화의 잠금. 연결 고정(`connection_ids`)만 준 토큰은 연결만 고정하고 나머지는 지금과 같다

## 2. 지금 상태 (설계 근거, origin/dev 0d18d547)

| 순번 | 무엇 | 근거 |
|---|---|---|
| 1 | 토큰 발급은 `user_ref`, `user_name`, `share_key`, `rag_source_ids`, `scopes`, `origin`, `ttl_seconds` 를 받고 모르는 칸은 무시한다. 기한은 런타임 설정 `widget.token-ttl-seconds`(1800), 상한 `widget.token-max-ttl-seconds`(3600) | WidgetTokenController.java `issueWidgetToken`, `IssueRequest` |
| 2 | 위젯 대화는 요청 칸 `connection_id`, `connection_group_id` 를 그대로 쓴다. 위젯 토큰이 연결을 제한하는 곳이 없다. 따라 질문(follow-ups) 창구도 요청의 연결을 그대로 쓴다 | ChatController.java `targetConnections`, ChatRequest 생성부, ChatWidgetController.java `followUps` |
| 3 | 위젯 대화 요청이 `tool_mode`, `working_directory`, `system_prompt_override`, `actions_enabled` 를 실을 수 있다 | ChatController.java `ChatCompletionRequest` |
| 4 | http_request 는 연결 config 의 고정 인증(`auth`)만 싣고 AI 가 쓴 `headers` 를 그대로 보낸다 | HttpRequestTool.java `execute`, `injectAuth` |
| 5 | CLI 연결의 도구는 요청 도구 목록이 있으면 그것, 없으면 연결 `exposed_tools` 다. 연결 `exposed_tools` 가 상한이 아니다 | ClaudeCliRunnerClient.java CR-129 주석 아래 `allowedTools` |
| 6 | CLI 가 서버 도구 통로로 부른 도구는 실행기가 실은 `X-Aimbase-Session-Id` 를 대화 세션으로 받는다. API 연결은 OrchestratorEngine 이 대화 세션을 도구 맥락에 싣는다 | ServerMcpToolDispatcher.java `buildToolContext`, OrchestratorEngine.java `new ToolContext`, ClaudeCliWorker.java `SESSION_HEADER` |
| 7 | 도구 감사 기록은 Authorization, X-Api-Key, Cookie, Proxy-Authorization 과 연결 키 이름만 가린다. 도구 결과에는 요청 머리글이 없다 | HttpRequestTool.java `MASKED_HEADERS`, `auditPayload`, `output` |
| 8 | 위젯은 토큰 기한 5분 전에 새 토큰을 받는다. 401 을 받고 다시 받는 동작은 없다 | packages/chat-widget-embed/src/token-store.ts `refresh`, `scheduleRefresh` |

## 3. 서버

### 3.1 토큰 발급 칸 [PRD-690, PRD-691, BIZ-345, BIZ-346]

`POST /api/v1/sessions/issue-widget-token` 요청에 칸 둘을 더한다. 모르는 칸은 지금처럼 무시한다. 응답은 지금과 같다.

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| connection_ids | string[] | 선택 | 대화 연결 고정. 연결 ID 또는 연결 묶음 ID. 첫 값이 기본 연결. 각 100자 이하, 10개 이하. 빈 값과 중복은 빼고 싣는다. 모두 이 테넌트에 있어야 한다 |
| delegation | object | 선택 | 조회 위임 |
| delegation.connection_id | string | 필수 | 위임 대상 HTTP 연결 ID |
| delegation.value | string | 필수 | 위임 값. 보이는 ASCII 글자(0x21 ~ 0x7E)만, 512자 이하 |

`delegation` 은 아래를 모두 갖춰야 받는다. 어기면 400 이고 토큰을 만들지 않는다.

| 순번 | 조건 | 어기면 |
|---|---|---|
| 1 | `user_ref` 가 있다. 위임은 사람 한 명의 자격이다 | `widget_token_invalid:user_ref` |
| 2 | `share_key` 가 없다. 함께 보는 대화에는 다른 사람이 본 자료가 남는다 | `widget_token_invalid:delegation_shared` |
| 3 | `connection_ids` 가 있고, 그 연결(묶음이면 구성원 모두)이 API 연결이거나 `tool_mode` 가 `AIMBASE` 인 Claude CLI 연결(`anthropic-cli`)이며 `exposed_tools` 가 비어 있지 않다 | `widget_token_invalid:delegation_chat_connection` |
| 4 | 대상 연결이 이 테넌트의 `type` `HTTP` 연결이고 config `delegation.header` 가 있다. 머리글 이름은 Authorization, Proxy-Authorization, Cookie, Host, Content-Length 가 아니다 | `widget_token_invalid:delegation_connection` |
| 5 | 값이 비어 있지 않고 위 글자와 길이를 지킨다 | `widget_token_invalid:delegation_value` |

`connection_ids` 에 테넌트에 없는 연결, 100자 초과, 10개 초과가 있으면 400 `widget_token_invalid:connection_id`.

발급하면 토큰 claim 에 `connection_ids`(정리한 목록)와 `dlg`(위임 번호, 무작위 32바이트 base64url)를 싣는다. 위임 값은 토큰에 없다. 서버는 Redis `widget:dlg:{위임 번호}` 에 테넌트 id, user_ref, 대상 연결 id, 값을 두고 수명을 토큰 기한과 같게 둔다.

### 3.2 대화 연결 고정 [PRD-691, BIZ-346]

`connection_ids` 가 있는 위젯 토큰은 연결을 받는 위젯 창구 모두에서 그 목록만 쓴다. 대화(`POST /api/v1/chat/completions`, 되감기와 문서 고치기 포함)와 따라 질문(`POST /api/v1/chat/sessions/{sessionId}/follow-ups`)이 해당한다.

| 요청의 연결 | 결과 |
|---|---|
| `connection_group_id` 또는 `connection_id` 가 목록 안 | 그 연결로 대화 |
| 둘 다 없음 | 목록 첫 값으로 대화. 첫 값이 연결 묶음 ID 면 묶음으로 |
| 목록 밖 | 403 `widget_connection_not_allowed`. 대화를 열지 않는다 |

`connection_ids` 가 없는 토큰과 로그인 요청은 지금과 같다.

### 3.3 위임 묶기 [PRD-690, BIZ-347]

위젯 토큰의 대화 요청 하나마다, 대화 세션이 정해진 뒤(새 대화면 새로 만든 세션) 그 세션에 위임을 묶는다.

| 토큰 | Redis `widget:dlg:{위임 번호}` | 결과 |
|---|---|---|
| `dlg` 있음 | 있음 | `widget:dlg-session:{테넌트}:{세션}` 에 위임 번호와 이 대화가 쓸 도구(3.5 의 1번 허용 목록)를 둔다. 수명은 위임의 남은 수명 |
| `dlg` 있음 | 없음(서버가 Redis 를 비웠음) | 401 `widget_delegation_missing`. 대화를 열지 않는다. 화면을 새로 열면 새 토큰을 받는다 |
| `dlg` 없음 | - | 그 세션의 묶음을 지운다 |

질문마다 다시 묶으므로 위젯이 새 토큰을 받으면 다음 질문부터 새 위임이 실린다. 지난 토큰의 위임은 수명이 끝나 사라진다.

### 3.4 http_request 에서 싣기 [PRD-692, PRD-693, BIZ-348, BIZ-349]

HTTP 연결 config 에 위임 칸을 둔다.

```json
{
  "baseUrl": "http://<bp-office API 주소>",
  "delegation": { "header": "X-Office-Delegation", "methods": ["GET"] }
}
```

`methods` 가 없으면 GET 만 받는다. 이 칸이 있는 연결을 위임 대상 연결이라 한다.

http_request 는 실행할 때 도구 맥락의 대화 세션으로 묶음과 위임을 찾는다. 위임의 테넌트가 지금 테넌트와 다르면 없는 것으로 본다.

| 순번 | 부를 연결 | 이 대화의 위임 | 결과 |
|---|---|---|---|
| 1 | 위임 대상 연결 | 있고 대상이 이 연결 | AI 가 쓴 머리글에서 위임 머리글과 같은 이름(대소문자 무시), Authorization, Proxy-Authorization, Cookie 를 뺀다. 연결의 고정 인증(`auth`)은 싣지 않는다. 위임 값을 `delegation.header` 에 싣고 부른다 |
| 2 | 위임 대상 연결 | 있고 방법이 `methods` 밖 | 부르지 않는다. 도구 오류 `delegation_method_not_allowed` |
| 3 | 위임 대상 연결 | 없음, 끝남, 대상이 다른 연결 | 부르지 않는다. 도구 오류 `delegation_missing`(AI 에게 「이 대화의 조회 위임이 없거나 끝났으니 사용자에게 화면을 새로 열고 다시 물어 달라고 안내하라」 는 뜻의 영문) |
| 4 | 위임 대상이 아닌 HTTP 연결 | 있음 | 부르지 않는다. 도구 오류 `delegation_other_connection` |
| 5 | 위임 대상이 아닌 HTTP 연결 | 없음 | 지금과 같다 |

API 연결은 OrchestratorEngine 이 도구 맥락에 대화 세션을 싣고, CLI 연결은 실행기가 서버 도구 통로에 `X-Aimbase-Session-Id` 로 싣는다. 두 길 모두 같은 도구 코드를 지나므로 같게 된다. 하위 에이전트처럼 대화 세션이 다른 맥락에서 부르면 3번 줄로 막힌다.

### 3.5 위임 대화 잠금 [PRD-693, BIZ-350]

`dlg` 가 있는 토큰의 대화 요청은 아래를 따른다.

| 순번 | 무엇 | 위임 대화에서 |
|---|---|---|
| 1 | 도구 | 연결 `exposed_tools` 와 요청 `tool_filter` 를 함께 만족하는 도구만 싣는다. 묶음이면 구성원 `exposed_tools` 모두에 있는 도구만. 둘을 함께 만족하는 도구가 하나도 없으면 400 `widget_override_not_allowed`(빈 허용 목록은 전체 허용으로 읽히므로 열지 않는다). 허용 도구는 붙인 도구로도 실어 스트림 도구 고리(세션에 열린 도구만 싣는다)에서도 처음부터 보인다. 실행 단계에서도 막는다. 도구 실행 승인 관문(API 도구 고리와 CLI 의 서버 도구 창구가 함께 지난다)이 세션 묶음의 도구 밖이면 실행하지 않고 AI 에게 「이 대화는 연결에 지정된 도구만 쓸 수 있어 실행하지 않았습니다」를 돌려준다. CLI 실행기는 모든 권한 허용으로 돌아 서버 도구 목록을 통째로 받으므로 CLI 상한은 이 관문이 지킨다. API 연결과 CLI 연결이 같다 |
| 2 | 요청 칸 `tool_mode`, `working_directory` | 400 `widget_override_not_allowed`. 대화를 열지 않는다 |
| 3 | 도구 켜기(`actions_enabled`) | 서버가 켠다. 요청 값은 보지 않는다. API 연결은 도구를 켜야 도구 고리를 돌아 http_request 를 부를 수 있다. 싣는 도구는 1번 상한 안이다(로컬 확인에서 찾아 고침, 12장) |
| 4 | 지식 자료 | 토큰에 `rag_source_ids` 가 없으면 허용 자료가 빈 토큰으로 본다. 요청 `rag_source_id` 와 청크 원문 조회는 404 `rag_source_not_found`(CR-206 규칙을 빈 목록에 적용) |

`system_prompt_override` 는 막지 않는다. 지시문을 바꿔도 자료는 위임 값으로만 오고 범위는 bp-office 가 판정한다.

### 3.6 기록에 남기지 않기 [BIZ-351]

위임 값은 Redis 두 키 밖 어디에도 쓰지 않는다.

| 자리 | 처리 |
|---|---|
| 토큰 | 값 대신 위임 번호 |
| 도구 감사 기록 `requestHeaders` | 위임 머리글 이름을 가림 목록에 더한다 |
| 도구 결과(응답 머리글, 본문) | 위임 값이 있으면 가린다(고정 인증값과 같은 방법) |
| 대화 메시지, 실행 내역, 지시문 | 값이 들어가는 길이 없다. AI 는 값을 보지 못한다 |
| 로그 | 위임 번호 앞 8자만 쓴다. 토큰 발급 요청 본문은 지금도 로그에 쓰지 않는다 |
| 실행기 환경 변수 | 값이 실행기에 가지 않는다 |

## 4. AI 도우미 연결과 개발기, 운영 반영 (구현 확인 뒤 사용자 승인)

`bp_office` 테넌트(개발기 59, 운영 chaws)에 아래를 둔다. 운영 DB 쓰기는 사용자 승인 뒤에 한다.

| 순번 | 무엇 | 값 |
|---|---|---|
| 1 | 위임 대상 HTTP 연결 | `baseUrl` bp-office API(Aimbase 서버가 닿는 주소), `delegation` `{header: X-Office-Delegation, methods: [GET]}`, 고정 인증 없음 |
| 2 | AI 도우미 연결 | Claude CLI(`anthropic-cli`), bp-office 실행기, `tool_mode` `AIMBASE`, `exposed_tools` `[http_request]`, 지시문은 bp-office `docs/자산/AI_대화/`. DB 접속 정보 없음 |
| 3 | 위젯 허용 출처 `widget.allowed-origins` | 개발기 bp-office 화면 주소, 운영 `https://office.voomerang.kr` |

연결 ID, Aimbase 브라우저 주소, 위젯 스크립트 경로, Aimbase 가 닿는 bp-office API 주소는 반영 뒤 확인한 값으로 bp-office 에 회신한다(7절).

## 5. 데이터

새 테이블과 마이그레이션은 없다. Redis 키 둘이다.

| 키 | 값 | 수명 |
|---|---|---|
| `widget:dlg:{위임 번호}` | 테넌트 id, user_ref, 대상 연결 id, 위임 값 | 토큰 기한 |
| `widget:dlg-session:{테넌트}:{세션}` | `{"dlg": 위임 번호, "tools": [이 대화가 쓸 도구]}` | 위임의 남은 수명 |

HTTP 연결 config 에 `delegation` 칸이 는다(JSONB, 기존 연결은 칸이 없어 지금과 같다).

## 6. API 요약

| 창구 | 바뀜 |
|---|---|
| `POST /api/v1/sessions/issue-widget-token` | 요청 칸 `connection_ids`, `delegation`. 오류 코드 6개 |
| `POST /api/v1/chat/completions` | 연결 고정 403 `widget_connection_not_allowed`, 위임 401 `widget_delegation_missing`, 400 `widget_override_not_allowed` |
| `POST /api/v1/chat/sessions/{sessionId}/follow-ups` | 연결 고정 403 `widget_connection_not_allowed` |
| `GET /api/v1/knowledge-sources/{sourceId}/chunks/{chunkId}` | 위임 토큰은 허용 자료 목록 대조(빈 목록이면 404) |
| http_request 도구 | 도구 오류 `delegation_missing`, `delegation_method_not_allowed`, `delegation_other_connection` |

## 7. 레포 간 회신 (bp-office)

bp-office 요청서 5절에 이 순서로 회신한다. 연결 번호와 주소는 4절 반영 뒤 채운다.

| 순번 | 요청서 물음 | 회신 |
|---|---|---|
| 1 | 칸 이름과 모양, 판 | 3.1 의 `connection_ids`, `delegation.connection_id`, `delegation.value`. 판 1. 머리글 이름은 bp-office 가 보내지 않고 Aimbase 의 대상 연결 설정에 둔다 |
| 2 | 어느 도구로, CLI 실행기 연결도 같은지 | http_request. 서버에서 실행되어 API, CLI 연결이 같다. CLI 연결은 `tool_mode` `AIMBASE` 여야 위임 토큰이 발급된다 |
| 3 | AI 도우미 연결 번호(개발기, 운영) | 개발기 `bp-office-ai-assistant`(Claude CLI, bp-office 실행기, `tool_mode` `AIMBASE`, 노출 도구 http_request 하나, DB 접속 정보 없음). 위임 대상 연결 `bp-office-api`. 운영 chaws 도 같은 이름 `bp-office-ai-assistant`(실행기 `cli-runner-bp-office`, 계정 폴더 work01, 모델 `claude-opus-5-5`, 지시문 7bbcb083 판 2492자)와 위임 대상 연결 `bp-office-api` |
| 4 | 허용 출처, 브라우저용 주소, bp-office 에 닿는 주소 | 개발기 허용 출처 `http://59.8.160.12:3224`. 브라우저 주소 `http://59.8.160.12:8280`(api 가 위젯 스크립트, `frame.html`, 대화 API 를 바로 준다. 3200 은 관리 화면이라 위젯 경로에 관리 화면 HTML 이 온다), 위젯 스크립트 `/widget/v1/aimbase-chat.umd.global.js`, 연결 요소 `/widget/v1/aimbase-chat-frame.js`. Aimbase 가 부르는 bp-office API `http://bp-office-api:8224`(bp-office-api 가 `aimbase_default` 망에 들어와야 닿는다, 13절). 운영 허용 출처 `https://office.voomerang.kr`. 운영 브라우저 주소 `https://ai.banpoom.co.kr`(위젯 경로와 대화 API 를 api 로 넘긴다). Aimbase 가 부르는 운영 bp-office API `http://bp-office:8224`(운영 bp-office 는 `aimbase-apps` 망에 있다). 운영 bp-office 서버가 토큰을 받을 주소는 같은 망의 `http://aimbase-api:8080` |
| 5 | CR 번호 | aimbase CR-233 |

토큰 발급은 소비앱 키 `X-API-Key` 와 `X-Tenant-Id: bp_office` 머리글을 함께 보낸다.

bp-office 가 맞출 것: 토큰 발급 때 `connection_ids` 에 AI 도우미 연결 ID 를 넣고, 대화 요청에 다른 연결을 보내지 않는다. 함께 보기 키를 보내지 않는다. 대화 요청에 `tool_mode`, `working_directory` 를 싣지 않는다. 도구 켜기는 서버가 정하므로 보내지 않아도 된다.

## 8. 예외·경계 상황

시험항목 번호는 FlowGuard 저장 뒤 4열에 적는다(12/10 FlowGuard 로그인이 끊겨 저장 대기).

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | 토큰 기한이 지나면 인증이 401 로 막고, Redis 의 위임도 같은 때 사라진다. 질문 도중 위임 기한이 끝나면 그 뒤 http_request 는 `delegation_missing` 이고 AI 가 사용자에게 화면을 새로 열어 다시 물어 달라고 답한다. 토큰은 살아 있는데 Redis 가 비워졌으면 대화 요청이 401 `widget_delegation_missing` 이다 | 저장 대기 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | `delegation` 이 없거나 null 이면 지금 위젯 토큰과 같다. `delegation.value` 가 빈 글이나 공백, 한글이면 400 `widget_token_invalid:delegation_value`. `connection_ids` 가 빈 배열이면 칸이 없는 것과 같다. 대상 연결 config 에 `methods` 가 없으면 GET 만 받는다 | 저장 대기 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | 대화 주인은 user_ref 라 다른 사람은 그 세션에 질문하지 못한다(CR-178). 같은 사람이 두 탭에서 같은 대화에 질문하면 나중 질문의 위임으로 다시 묶이고 두 위임 모두 그 사람의 것이다. 두 사람이 같은 bp-office 창구를 동시에 부르면 각자 자기 대화 세션의 위임이 실린다 | 저장 대기 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | 같은 토큰으로 질문을 두 번 보내면 같은 위임 번호로 두 번 묶어 결과가 같다. 토큰 발급을 두 번 하면 위임 번호가 둘 생기고 각 토큰에 하나씩 묶인다. bp-office 가 응답하지 않으면 http_request 의 지금 시간 제한 오류가 AI 에게 간다 | 저장 대기 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | 위임과 연결 고정을 보내지 않는 소비앱(LexFlow, 백오피스2 등)은 토큰과 대화가 지금과 같다. 워크플로우와 관리 화면의 http_request 는 대화 세션에 묶음이 없어 위임 대상이 아닌 연결을 지금처럼 부르고, 위임 대상 연결은 부르지 못한다(`delegation_missing`). CR-206 허용 자료, CR-194 함께 보기, CR-230 화면 조작은 위임 토큰이 아니면 그대로다 | 저장 대기 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 해당 없음: 화면이 바뀌지 않는다. 오류는 위젯의 지금 오류 표시로 나온다 | - |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | 토큰 발급 칸은 판 1(이 문서 3.1). 머리글 이름은 Aimbase 대상 연결 설정에 있어 이름이 바뀌면 bp-office 서버와 그 설정을 함께 바꾼다. 모르는 칸 무시 규칙(CR-194)으로 bp-office 가 먼저 칸을 보내도 Aimbase 반영 전에는 지금처럼 발급되고 위임만 실리지 않는다 | 저장 대기 |
| 8 | 이 CR 이 따라야 하는 기존 규칙은 무엇이고 그대로 되나 | BIZ-170(대화 주인 user_ref)으로 위임 대화의 주인을 정한다. BIZ-290(허용 자료)은 위임 토큰에서 빈 목록에도 적용한다. BIZ-241(도구 실행 전 승인)은 그대로 지나고, http_request 승인 정책이 있으면 승인 뒤 실행할 때 위임을 싣는다. BIZ-099(CLI 어댑터는 허용 테넌트만)는 bp_office 가 허용 테넌트라 그대로다. BIZ-020 감사 기록은 남기되 값은 가린다 | 저장 대기 |
| 9 | AI 가 지시문이나 자료 속 글에 속아 다른 곳으로 보내려 하면 | 실행할 수 있는 도구가 http_request 하나다. CLI 는 서버 도구 목록을 다 보지만 실행 관문이 그 밖 도구를 막는다. http_request 는 위임 대상이 아닌 HTTP 연결을 부르지 못하고(`delegation_other_connection`), 위임 대상 연결은 GET 만 받는다. CLI 내장 도구는 `AIMBASE` 방식에서 셸, 웹, 쓰기가 닫히고 실행기 작업 폴더 안 찾기(Glob, Grep)만 열린다 | 저장 대기 |
| 10 | AI 가 위임 머리글이나 Authorization 을 직접 쓰면 | 서버가 버리고 위임 값만 싣는다. bp-office 에는 AI 가 쓴 값이 가지 않는다 | 저장 대기 |
| 11 | 브라우저가 고정 목록 밖 연결이나 다른 도구 방식을 보내면 | 403 `widget_connection_not_allowed`, 400 `widget_override_not_allowed` 이고 대화가 열리지 않는다 | 저장 대기 |
| 12 | 질문 도중 도구를 실행할 때 Redis 를 읽지 못하면 | 위임 대화인지 알 수 없어 실행 관문은 막지 않는다(위임을 쓰지 않는 모든 대화의 도구가 Redis 때문에 멈추지 않게). 그때 http_request 는 위임을 찾지 못해 위임 대상 연결을 부르지 않으므로 bp-office 의 새 자료는 들어오지 않는다. 질문을 여는 때에는 Redis 가 없으면 401 이라 위임 대화가 시작되지 않는다 | 저장 대기 |
| 13 | bp-office 가 채팅창 전용 페이지(frame.html) 방식으로 붙이고 Aimbase 주소가 https 가 아니면(개발기 59) | 브라우저가 `Sec-Fetch-Site` 를 붙이지 않아도 Origin 이 Aimbase 자기 주소와 같으면 전용 페이지 요청으로 보고 토큰 출처 대조를 건너뛴다(BIZ-302 보정, 15절). 다른 출처는 그대로 거절 | TC-FRM-007, 008 |

## 9. 기획서 화면 대조

해당 없음: 화면 소스를 고치지 않는다.

## 10. 시험

### 10.1 단위시험 (T3-5)

| 번호 | 대상 |
|---|---|
| TC-CHT-215 | 토큰 발급 `delegation`, `connection_ids` 검사와 claim, Redis 저장 |
| TC-CHT-216 | 대화 연결 고정(대화, 따라 질문) |
| TC-CHT-217 | 위임 묶기(질문마다 다시 묶기, 위임 없는 토큰의 묶음 지우기, Redis 빈 경우 401) |
| TC-CHT-218 | http_request 위임 싣기와 AI 머리글 버리기, 고정 인증 빼기 |
| TC-CHT-219 | http_request 막기(방법, 위임 없음, 다른 연결) |
| TC-CHT-220 | 위임 대화 도구 상한(API, CLI, 묶음 교집합) |
| TC-CHT-221 | 위임 대화 요청 칸 막기와 허용 자료 빈 목록 |
| TC-CHT-222 | 감사 기록, 도구 결과, 로그에 위임 값 없음 |
| TC-FRM-007, 008 | 토큰 출처 대조에서 Aimbase 자기 주소의 요청 알아보기(15절) |

### 10.2 통합 시험항목

FlowGuard AIMBASE 새 영역 「bp-office AI 대화 조회 위임」 에 둔다. 12/10 FlowGuard 로그인이 끊겨 저장 대기다. 저장하면 번호를 8절 4열과 아래 표에 적는다.

| 순번 | 구분 | 무엇 | 기능 ID |
|---|---|---|---|
| 1 | 정상 | 위임 토큰으로 대화, AI 가 bp-office 견본 창구를 GET 으로 부르고 머리글이 실림(API 연결) | PRD-690, 692 |
| 2 | 정상 | 같은 시험을 CLI 연결(`AIMBASE`)로 | PRD-692 |
| 3 | 정상 | 토큰을 새로 받은 뒤 다음 질문에 새 위임이 실림 | PRD-690 |
| 4 | 정상 | 연결 고정 토큰에서 연결 없이 질문하면 첫 연결로 대화 | PRD-691 |
| 5 | 예외 | 8절 1 ~ 5, 7 ~ 11번 줄 | 8절 |

## 11. 구현 순서

| 순번 | 할 일 | 확인 |
|---|---|---|
| 1 | 설계 캐스케이드(T1-1, T1-3, T1-10, T3-1, T3-2, T3-5, CR_변경_이력), 시험항목 | 이 문서 |
| 2 | 토큰 발급 칸, Redis 저장, claim, 인증의 위젯 정보 | TC-CHT-215 |
| 3 | 연결 고정, 위임 묶기, 요청 칸 막기, 도구 상한 | TC-CHT-216, 217, 220, 221 |
| 4 | http_request 위임 싣기, 막기, 가림 | TC-CHT-218, 219, 222 |
| 5 | 로컬 확인: 로컬 bootRun, 견본 HTTP 서버로 머리글 확인, API 연결과 로컬 CLI 실행기 연결 | 10.2 1 ~ 4 |
| 6 | 가이드 반영(api 가이드, 위젯 붙이기 가이드, 운용 가이드) | 문서 |
| 7 | 개발기 59 반영과 4절 연결, 허용 출처 등록(사용자 승인) | bp-office 회신 |
| 8 | 운영 chaws 반영(사용자 승인) | bp-office 회신 |

## 12. 로컬 확인 결과

2026-12-10 00:24 ~ 00:51. 작업 폴더 bootRun(local, 18233, Redis 도커 `cr233-redis` 16233), 맥 PG 테넌트 `cr233_local`(이 확인용으로 새로 만듦), 같은 작업 폴더의 실행기 jar(17233, 19233, 프로젝트 밖 폴더, Java 21, 실제 `claude`, 계정 폴더 `~/.claude-runner-local`), 가짜 bp-office API(18234, 받은 머리글을 적음), 위임 대상이 아닌 가짜 HTTP 서버(18236), 가짜 OpenAI 호환 LLM(18235, 정해 둔 도구 호출을 돌려줌).

연결: `office-api`(HTTP, `delegation` X-Office-Delegation GET), `other-http`(HTTP, 위임 칸 없음), `assistant-api`(openai_compatible, `exposed_tools` `[http_request]`), `plain-api`(노출 도구 없음), `assistant-cli`(anthropic-cli, AIMBASE, claude-sonnet-4-6, `exposed_tools` `[http_request]`), `native-cli`(anthropic-cli, NATIVE).

| 순번 | 확인 | 결과 | 판정 |
|---|---|---|---|
| 1 | 토큰 발급 거절 | `connection_ids` 없음, 노출 도구 없는 연결, NATIVE CLI 연결은 `delegation_chat_connection`. `share_key` 는 `delegation_shared`, 공백 든 값은 `delegation_value`, 위임 칸 없는 대상은 `delegation_connection`, `user_ref` 없음은 `user_ref`, 없는 연결은 `connection_id`. 모두 400 | OK |
| 2 | 토큰 내용 | claim 에 `connection_ids`, `dlg`(43자)만 있고 위임 값은 없음 | OK |
| 3 | API 연결 GET | 가짜 bp-office 가 `X-Office-Delegation` 에 위임 값을 받음. LLM 이 받은 도구는 http_request 하나 | OK |
| 4 | AI 가 쓴 머리글 | AI 가 위임 머리글(소문자), Authorization, Cookie, X-Trace 를 실어도 bp-office 에는 서버의 위임 값과 X-Trace 만 감 | OK |
| 5 | 방법, 다른 연결 | POST 는 `delegation_method_not_allowed`, 다른 HTTP 연결은 `delegation_other_connection`. 두 경우 모두 가짜 서버에 호출 없음 | OK |
| 6 | 요청 칸 | 목록 밖 연결 403 `widget_connection_not_allowed`. `tool_mode`, `working_directory`, 도구 상한과 겹치지 않는 `tool_filter` 는 400 `widget_override_not_allowed`. `actions_enabled` 참은 받음 | OK |
| 7 | 위임 없는 연결 고정 토큰 | 위임 대상 연결을 부르면 `delegation_missing`, 다른 도구는 지금처럼 실행 | OK |
| 8 | 새 토큰 | 같은 대화에서 새 토큰의 질문은 새 위임 값이 실림 | OK |
| 9 | Redis 에서 위임이 사라짐 | 다음 질문 401 `widget_delegation_missing`, bp-office 호출 없음 | OK |
| 10 | 실제 Claude CLI 연결 | http_request 로 부른 GET 에 위임 값이 실림. 허용 밖 서버 도구(get_current_time)는 실행 관문이 막음(api 기록 `CR-233 위임 대화에서 연결 밖 도구를 막음`) | OK |
| 11 | API 연결이 목록에 없는 도구 이름을 부름 | 실행 관문이 막고 AI 에게 「이 대화는 연결에 지정된 도구만 쓸 수 있어 실행하지 않았습니다」 | OK |
| 12 | 위임 값이 남는 곳 | api 기록 3회분, 실행기 기록, LLM 이 받은 요청 전부, CLI 계정 폴더(대화 기록 포함), 실행기 작업 폴더, 테넌트 DB 451칸과 master DB 90칸의 글 칸, Redis 의 위임 키 밖 값에서 0건 | OK |
| 13 | API 연결 스트림 | 가짜 LLM 연결(openai_compatible)은 스트림에서 원래 도구를 싣지 않는 연결이라 이 방식으로 보지 못함. 허용 도구를 붙인 도구로 싣는 것은 단위시험(TC-CHT-221)으로 봄 | 확인 못 함 |

로컬 확인에서 찾아 고친 것 세 가지.

| 순번 | 찾은 것 | 고친 것 |
|---|---|---|
| 1 | API 연결은 요청에 도구 켜기가 있어야 도구 고리를 도는데, 설계가 위임 대화의 도구 켜기를 400 으로 막아 API 연결 AI 도우미는 도구를 하나도 받지 못함 | 위임 대화는 서버가 도구를 켠다. 싣는 도구는 연결 상한 안이다(3.5 의 3번) |
| 2 | 스트림 도구 고리는 세션에 열린 도구만 싣고 나머지는 도구 찾기로 열게 하는데, 위임 대화는 도구 찾기도 상한 밖이라 아무 도구도 보이지 않음 | 허용 도구를 붙인 도구로도 실어 처음부터 보이게 한다(3.5 의 1번) |
| 3 | CLI 실행기는 모든 권한 허용으로 돌아 `exposed_tools` 가 허용 목록일 뿐 실행을 막지 못함. 위임 대화의 CLI 가 허용 밖 서버 도구를 실제로 실행함 | 세션 묶음에 허용 도구를 두고 도구 실행 승인 관문이 그 밖 실행을 막는다(3.5 의 1번, 8장 9번, 12번) |


## 13. 개발기 59 반영 결과

2026-12-10 05:40 ~ 05:46. 사용자 05:34 승인. origin/dev c617b014(CR-234 와 병합, 설계서 충돌은 두 CR 을 모두 남기고 판을 하나씩 올림)를 이 작업 폴더에서 `./deploy.sh be` 로 올렸다.

| 순번 | 무엇 | 결과 |
|---|---|---|
| 1 | 위임 대상 연결 `bp-office-api` | `baseUrl` `http://bp-office-api:8224`, `delegation` X-Office-Delegation GET, 고정 인증 없음 |
| 2 | AI 도우미 연결 `bp-office-ai-assistant` | anthropic-cli, `agent_name` cli-runner-bp-office, `config_dir` work03(기존 `cli-runner-bp-office-001` 과 같음), `tool_mode` AIMBASE, `exposed_tools` `[http_request]`, 모델 claude-sonnet-5-5. 실행기 키는 서버 안에서 실행기 환경 값을 옮겨 넣음 |
| 3 | `widget.allowed-origins` | `http://59.8.160.12:3224` 를 더함(12개) |

확인(임시 소비앱 키를 만들어 쓰고 지움, 위임 값은 매번 새로 만든 시험 값).

| 순번 | 확인 | 결과 | 판정 |
|---|---|---|---|
| 1 | 3224 출처로 위임 토큰 발급 | 200, api 기록 `[CR-233] 조회 위임 저장 id=앞 8자.. connection=bp-office-api ttl=600s` | OK |
| 2 | 목록 밖 연결(`cli-runner-bp-office-001`) | 403 `widget_connection_not_allowed` | OK |
| 3 | `tool_mode` 칸 | 400 `widget_override_not_allowed` | OK |
| 4 | AI 도우미가 http_request 로 GET | 실제 CLI 가 서버 도구 http_request 로 `http://bp-office-api:8224/actuator/health` 를 부름. 연결 오류(io_error) | 망 막힘 |
| 5 | 위임 값이 남는 곳 | api 기록, bp-office 실행기 기록, 실행기의 계정 폴더와 작업 폴더, 59 의 claude-accounts 와 workspace 에서 0건 | OK |

브라우저 주소는 처음 회신에서 3200 이라 했으나 bp-office 창이 3200 의 위젯 경로가 관리 화면 HTML(text/html)로 오는 것을 찾아 8280 으로 바로잡았다(05:55 실측, 8280 은 text/javascript).

4번은 59 의 bp-office-api 가 `bp-auth_default`, `bp-office_default` 망에만 있어 Aimbase api 에서 이름이 풀리지 않고, 호스트 주소(172.17.0.1, 59.8.160.12, host.docker.internal 의 8224)는 시간 초과다. 59 의 다른 소비앱(bp-wms, bp-3plgw)은 자기 compose 에서 `aimbase_default` 망에 들어온다. bp-office compose 에 같은 망을 더해 달라고 bp-office 창에 요청했다. 들어온 뒤 머리글이 실려 200 이 오는지 다시 본다.

07:22 bp-office 가 bp-office-api 를 `aimbase_default` 망에 넣어 다시 올린 뒤(bp-office 9401fd8) 다시 봤다. AI 도우미가 http_request 로 `GET /api/v1/ai-chat/catalog` 를 불렀고, bp-office 는 받은 머리글 값으로 위임을 찾아(기록 `findDelegationByTokenHash`, 0건) 401 `AI_CHAT_DELEGATION_INVALID`(8678)를 돌려줬다. 시험 값이 무작위라 맞는 결과이고 머리글이 bp-office 까지 실려 가는 것은 확인됐다. 200 은 bp-office 서버가 만든 위임이 있어야 해서 bp-office 창이 59 3224 화면에서 본다.

06:25 bp-office 요청(CR-069 작업 20-2)으로 `bp-office-ai-assistant` 의 `system_prompt_override` 에 bp-office develop 9631e4ee `docs/자산/AI_대화/AI_도우미_지시문.md` 「지시문」 절 전체(2391자)를 넣었다. 지시문을 고칠 때는 bp-office 파일을 먼저 고치고 연결 지시문을 같은 글로 바꾼다. 위임 토큰 대화에서 AI 가 자기를 bp-office AI 도우미로 소개하고 할 수 없는 일(등록, 수정, 승인 등)과 볼 수 없는 자료를 말하는 것을 확인했다.

07:25 bp-office 창이 진짜 위임으로 59 3224 화면에서 AI 도우미가 catalog, tasks 를 불러 둘 다 200 인 것을 확인했다. 같은 때 지시문을 bp-office 7bbcb083 판(2492자, 상태를 코드 대신 화면 이름으로 말하기, 날짜 적는 형식)으로 바꿨다.

반영 중 본 기존 결함: 플랫폼 설정을 바꿀 때 남기는 감사 기록이 master DB 에 `audit_logs` 표가 없어 저장되지 않는다(설정 변경 자체는 됨). 이 CR 과 무관하다.

## 14. 운영 chaws 반영 결과

사용자 승인(2026-12-10 14:47 /전승) 뒤 반영했다.

| 순번 | 한 일 | 결과 |
|---|---|---|
| 1 | main 옮겨 싣기 | dev 에는 main 에 없는 다른 CR 커밋이 있어 main 에서 `cr233-release` 가지를 내 소스 커밋 c451fe54, 64cd36de 의 소스만 옮김(설계 문서는 dev 에 둠). 관련 단위시험 131건 통과. PR #24 병합(main 3577a7bd) |
| 2 | 운영 api | `CHAWS_COMMIT=origin/main ./deploy.sh chaws-be`. 반영 전 api 는 main 30f15ba6 이라 이번에 더해진 것은 CR-233 뿐. healthy, 되돌릴 이미지 `aimbase-api:pre-20261210-145113` |
| 3 | 위임 대상 연결 | `bp-office-api` 201. `baseUrl` `http://bp-office:8224`, 위임 머리글 `X-Office-Delegation`, GET 만 |
| 4 | AI 도우미 연결 | `bp-office-ai-assistant` 201. Claude CLI, 실행기 `cli-runner-bp-office`, 계정 폴더 work01, 모델 `claude-opus-5-5`(운영 bp-office 연결과 같음), `tool_mode` `AIMBASE`, 노출 도구 http_request 하나, 지시문 7bbcb083 판 2492자(원문과 같음) |
| 5 | 허용 출처 | `widget.allowed-origins` 에 `https://office.voomerang.kr` 추가, 설정 캐시 비움. 지금 값 `https://admin.banpoom.co.kr,https://office.voomerang.kr` |

| 순번 | 확인 | 결과 |
|---|---|---|
| 1 | api 기동 뒤 오류 | ERROR 2줄. 둘 다 허용 출처를 바꿀 때 남기는 감사 기록 저장 실패(`relation "audit_logs" does not exist`, BL-008). 설정 변경은 됨 |
| 2 | Aimbase api 에서 bp-office 닿음 | api 컨테이너에서 `GET http://bp-office:8224/api/v1/ai-chat/catalog` 가 위임 없이 401. 이름이 풀리고 bp-office 가 응답함 |
| 3 | 브라우저 주소 | `https://ai.banpoom.co.kr/widget/v1/aimbase-chat.umd.global.js`, `aimbase-chat-frame.js` 모두 200 text/javascript |
| 4 | 허용 출처 | `https://ai.banpoom.co.kr/api/v1/chat/completions` 사전 확인 요청이 출처 `https://office.voomerang.kr` 에 200 과 허용 머리글, 다른 출처에 403 |
| 5 | 진짜 위임 대화 | bp-office 운영 화면에서 bp-office 창이 확인한다 |

bp-office 창이 운영 주소 `http://bp-office:8224` 와 허용 출처를 같은 값으로 알려 왔다(14:53).

12/11 06:15 bp-office 창 회신: bp-office 운영 브랜치(main)에 bp-office CR-069 가 아직 들어가지 않아 운영 화면에 AI 대화 단추가 없다. 5번은 bp-office 운영 반영 시점(사용자가 정함) 뒤에 확인한다. Aimbase 쪽 운영 반영은 끝났다.

## 15. 개발기 채팅창 전용 페이지 거절 보정

2026-12-10 bp-office 창이 59 의 bp-office 화면(3224)에서 채팅창 전용 페이지 방식으로 질문을 보내면 `POST /api/v1/chat/completions` 가 본문 없는 403 으로 거절된다고 알려 왔다. 같은 토큰의 GET 은 200 이었다.

59 api 기록에 `Widget token origin mismatch, claim='http://59.8.160.12:3224', request='http://59.8.160.12:8280'` 이 남았다. 전용 페이지(8280) 안의 요청은 Origin 이 Aimbase 주소라 토큰의 출처(소비앱)와 다르다. CR-203 은 이 경우를 브라우저가 붙이는 `Sec-Fetch-Site: same-origin` 으로만 알아보는데, 브라우저는 https 와 localhost 주소에만 이 머리글을 붙여 http 주소인 59 에서는 늘 거절됐다. GET 은 같은 출처 요청에 Origin 을 붙이지 않아 대조를 거치지 않았다. 운영(`https://ai.banpoom.co.kr`)은 해당하지 않는다.

사용자 결정(12/10 22:47 「1」)으로 고쳤다. Origin 이 요청 주소(scheme, host, port)와 같으면 Aimbase 가 내준 페이지의 요청으로 보고 대조를 건너뛴다. Origin 은 페이지 스크립트가 바꿀 수 없어 `Sec-Fetch-Site` 와 같은 뜻이다. Origin 을 마음대로 쓸 수 있는 서버 간 요청은 원래 Origin 을 빼면 통과하므로 새로 열리는 길은 없다(BIZ-302, `JwtAuthenticationFilter.isSameOriginRequest`).

2026-12-11 06:08 사용자 06:06 승인으로 origin/dev df1ba705 를 59 에 `./deploy.sh be` 로 올렸다. api 는 정상 기동했고 기동 뒤 ERROR 기록은 0건이다. 임시 소비앱 키로 `http://59.8.160.12:3224` 출처 토큰을 받아(키는 확인 뒤 지움) Sec-Fetch-Site 없이 `http://59.8.160.12:8280` 으로 대화 API 를 불렀다. 목록 밖 연결로 불러 모델 호출 없이 인증 통과 여부만 봤다.

| 순번 | 요청 Origin | 결과 | 판정 |
|---|---|---|---|
| 1 | `http://59.8.160.12:8280`(Aimbase 자기 주소, 전용 페이지) | 403 `widget_connection_not_allowed`(인증 통과 뒤 연결 목록 검사) | OK |
| 2 | `http://59.8.160.12:3224`(토큰 출처, 웹 컴포넌트) | 403 `widget_connection_not_allowed`(인증 통과) | OK |
| 3 | `http://59.8.160.12:3225`(다른 출처) | 본문 없는 403(출처 대조 거절) | OK |

bp-office 창에 화면에서 전용 페이지 방식으로 다시 확인해 달라고 알렸다.

06:10 bp-office 창이 59 3224 화면에서 채팅창 전용 페이지 방식으로 질문해 대화 API 200 과 답(진행 중 과제 건수)까지 받은 것을 확인했다고 회신했다.
