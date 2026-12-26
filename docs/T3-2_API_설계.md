# T3-2. API 설계서

> 설계 버전: 7.62 | 최종 수정: 2026-12-27 | 관련 CR: CR-009, CR-010, CR-011, CR-012, CR-014, CR-015, CR-016, CR-017, CR-018, CR-019, CR-021, CR-025, CR-029, CR-031, CR-032, CR-033, CR-035, CR-036, CR-038, CR-147, CR-149, CR-150, CR-154, CR-156, CR-161, CR-164, CR-165, CR-166, CR-167, CR-168, CR-169, CR-171, CR-174, CR-176, CR-175, CR-180, CR-181, CR-177, CR-186, CR-183, CR-184, CR-185, CR-178, CR-182, CR-179, CR-191, CR-194, CR-196, CR-206, CR-205, CR-204, CR-203, CR-202, CR-192, CR-210, CR-212, CR-213, CR-215, CR-217, CR-218, CR-220, CR-219, CR-199, CR-230, CR-233, CR-237, CR-241, CR-245, CR-247, CR-248, CR-250, CR-253, CR-254, CR-258, CR-259, CR-260, CR-261, CR-262, CR-265, CR-266
> DEF-001 반영: 모든 POST/PUT 엔드포인트에 요청 스키마(필수/선택 필드, 타입, 예시) 명시

> **프로젝트**: Aimbase
> **작성일**: 2026-03-10 (역설계)

---

## 공통 사항

### API 기본 규격
- **Base URL**: `/api/v1`
- **인증**: JWT Bearer Token (향후 완전 구현)
- **응답 래퍼**: `ApiResponse<T>` → `{success, data, error, pagination}`
- **페이지네이션**: `{page, size, totalElements, totalPages}`
- **에러 코드**: HTTP 상태 코드 (400, 401, 403, 404, 409, 500)
- **요청 한도** [CR-013, CR-205]: 테넌트가 식별된 요청은 분당 요청 한도를 센다. 위젯 토큰으로 인증된 요청(채팅 요청, BIZ-297)은 채팅 칸, 그 밖은 테넌트 칸이다. 응답 머리 `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Scope`(`tenant` 또는 `chat`). 넘으면 429, `Retry-After`, 본문 `{success:false, error, data:{limit, current, retry_after_seconds, scope}}`. 채팅 칸의 `error` 는 `chat_rate_limited`, 테넌트 칸의 `error` 는 `Rate limit exceeded. Max N requests per minute.` 다. 실행기 연결 신호는 전용 칸(BIZ-141)
- **날짜 형식**: ISO 8601 (YYYY-MM-DDTHH:mm:ssZ)

### 공통 응답 구조
```json
{
  "success": true,
  "data": { ... },
  "error": null,
  "pagination": { "page": 0, "size": 20, "totalElements": 100, "totalPages": 5 }
}
```

---

## 채팅 (Chat)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| POST | `/chat/completions` | LLM 채팅 완료 (동기/SSE 스트리밍, 구조화 출력) | 🔒 |
| POST | `/chat/{sessionId}/abort` | 진행 중인 스트림 중지 (CR-046) | 🔒 |

### 스트림 중지 (Abort) [v4.4, CR-046]

`POST /api/v1/chat/{sessionId}/abort`

진행 중인 SSE 스트림을 즉시 중지한다.

**동작**:
1. `CancellationRegistry`에서 sessionId의 `AtomicBoolean` 토큰을 true로 설정
2. `OrchestratorEngine.chatStream()` / `ToolCallHandler.executeLoopStream()` 매 iteration이 토큰을 체크하여 break
3. 어댑터 HTTP 스트림 close (Anthropic SDK는 AbortSignal 미지원이므로 커넥션 종료로 처리)
4. partial 메시지를 `[중단됨] {지금까지 받은 텍스트}` 형식으로 DB 저장
5. 중지 시점까지의 토큰만 `usage_logs` 기록
6. SSE 스트림에 `done` 이벤트 송출 (`{"reason": "aborted"}`)

**응답**:
```json
{ "success": true, "data": { "session_id": "sess-001", "aborted": true } }
```

**에러**:
- 404: 활성 스트림 없음
- 403: 본인 세션 아님

**동시성 정책 (옵션 B 자동 abort)**:
동일 sessionId로 새 `POST /chat/completions` 요청이 들어오면 서버가 자동으로 이전 스트림을 abort 후 새 요청을 처리한다(ChatGPT/Claude.ai 표준). FE는 `/abort`를 명시 호출하지 않아도 끼어들기가 자연스럽게 동작한다.

CLI 실행기 연결은 앞 답을 만드는 실행기까지 멈추고, 앞 답이 끝나 대화 기록에 저장된 뒤 새 질문을 보낸다. 상한은 `platform.chat.takeover-wait-ms`(기본 15000)이고 넘으면 실행기에서 차례를 기다린다. [v7.58, CR-260, PRD-715, BIZ-393]

### 토큰 사용량 `usage` [v7.62, CR-266, PRD-719, BIZ-400]

일반 응답의 `usage` 와 스트림 `done` 의 `usage` 는 항목 이름이 같다.

| 항목 | 언제 | 설명 |
|---|---|---|
| `input_tokens` | 늘 | 캐시를 쓰지 않은 새 입력 |
| `output_tokens` | 늘 | 출력 |
| `cache_creation_input_tokens` | 0 보다 클 때 | 캐시 쓰기 |
| `cache_read_input_tokens` | 0 보다 클 때 | 캐시 읽기 |
| `cost_usd` | 일반 응답 | 비용. CLI 실행기 연결은 0 |

스트림에서 토큰을 알 수 없으면(중지 등) `done` 에 `usage` 가 없다. 워크플로우 `step_results` 의 LLM_CALL, AGENT_CALL 단계는 앞의 네 항목을, EVALUATOR_LOOP 단계는 앞에 `total_` 을 붙인 네 항목을 단계 결과에 싣는다.

실행기 `/v1/chat`, `/v1/chat/stream` 결과의 `usage` 도 앞의 네 항목이다. 항목이 없으면 api 는 0 으로 읽는다.

### 정형 응답 스트림 [v7.58, CR-260, PRD-714]

`stream: true` 와 `response_format`(아래 「구조화된 출력 요청」)을 함께 받는다.

| 이벤트 | 데이터 | 설명 |
|---|---|---|
| `delta` | `{"delta"}` | JSON 객체의 글만. 모두 이으면 객체 하나다(BIZ-391) |
| `structured` | `{"type": "structured", "schema", "data"}` | 검증 통과. `done` 바로 앞에 한 번 |
| `structured_error` | `{"code", "message", "errors"}` | 검증 실패. `structured` 대신 한 번. 코드 `structured_missing`, `structured_incomplete`, `structured_invalid`(BIZ-392) |
| `done` | 형식 없는 스트림과 같다 | 중지된 답은 위 둘 없이 `done` 만 온다 |

### 구조화된 출력 요청 (v2.5, CR-007)

`POST /chat/completions`의 `response_format` 파라미터로 구조화된 JSON 응답을 요청한다.

**요청 확장 필드**:
```json
{
  "model": "claude-sonnet-5-5",
  "messages": [{ "role": "user", "content": "직원 정보 추출해줘" }],
  "response_format": {
    "type": "json_schema",
    "json_schema": {
      "name": "employee_form",
      "schema": {
        "type": "object",
        "properties": {
          "name": { "type": "string" },
          "department": { "type": "string" },
          "salary": { "type": "number" }
        },
        "required": ["name", "department"]
      }
    }
  }
}
```

**스키마 참조 방식** (등록된 스키마 재사용):
```json
{
  "response_format": {
    "type": "schema_ref",
    "schema_id": "employee-form",
    "version": "v1"
  }
}
```

**응답 (구조화)**:
```json
{
  "success": true,
  "data": {
    "id": "msg_xxx",
    "model": "claude-sonnet-5-5",
    "session_id": "uuid",
    "content": [{
      "type": "structured",
      "schema": "employee_form",
      "data": {
        "name": "홍길동",
        "department": "개발팀",
        "salary": 5000000
      }
    }],
    "usage": { "input_tokens": 150, "output_tokens": 80, "cost_usd": 0.001 }
  }
}
```

**response_format 미지정 시**: 기존 동작 (type: "text" 텍스트 응답)

---

## 연결 (Connections)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/connections` | 연결 목록 조회 (페이지네이션, type 필터) | 🔒 |
| POST | `/connections` | 연결 생성 | 🔒 |
| GET | `/connections/{id}` | 연결 상세 조회 | 🔒 |
| PUT | `/connections/{id}` | 연결 수정 | 🔒 |
| DELETE | `/connections/{id}` | 연결 삭제 | 🔒 |
| POST | `/connections/{id}/test` | 연결 헬스체크 | 🔒 |
| POST | `/connections/{id}/disable` | 회사 시스템 DB 연결 끄기 (CR-245) | 🔒 |
| POST | `/connections/{id}/enable` | 회사 시스템 DB 연결 다시 켜기 (CR-245) | 🔒 |

### 연결 생성/수정 요청 스키마

`POST /connections`, `PUT /connections/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 연결 ID (고유 식별자) |
| name | String | ✅ | 연결 이름 |
| adapter | String | ✅ | 어댑터 유형 (openai, anthropic, ollama, openai_compatible, bedrock, vertex_ai, postgresql, slack 등) |
| type | String | ✅ | 연결 분류 (llm, write, notify, realtime, DATABASE) |
| config | Map | 선택 | 어댑터별 설정 (JSONB) — 아래 예시 참조 |

**adapter별 config 스키마 [v5.0, CR-031/CR-032]:**

```json
// anthropic (기존 + CR-031 Adaptive Thinking)
{
  "id": "conn-anthropic-main",
  "name": "Claude Main",
  "adapter": "anthropic",
  "type": "llm",
  "config": {
    "apiKey": "sk-ant-...",
    "model": "anthropic/claude-sonnet-5-5",
    "max_tokens": 4096,
    "thinking_mode": "ADAPTIVE",
    "thinking_budget_tokens": 10000
  }
}

// openai_compatible (CR-032) — DeepSeek, Groq, Mistral, LM Studio 등
{
  "id": "conn-deepseek",
  "name": "DeepSeek Chat",
  "adapter": "openai_compatible",
  "type": "llm",
  "config": {
    "base_url": "https://api.deepseek.com/v1",
    "apiKey": "sk-...",
    "model": "deepseek-chat"
  }
}

// bedrock (CR-032)
{
  "id": "conn-bedrock-claude",
  "name": "Bedrock Claude",
  "adapter": "bedrock",
  "type": "llm",
  "config": {
    "aws_region": "us-east-1",
    "aws_access_key_id": "AKIA...",
    "aws_secret_access_key": "...",
    "model_id": "anthropic.claude-sonnet-5-5"   // 필수. 없으면 첫 호출이 400 (CR-213, BIZ-312)
  }
}

// vertex_ai (CR-032)
{
  "id": "conn-vertex-gemini",
  "name": "Vertex Gemini",
  "adapter": "vertex_ai",
  "type": "llm",
  "config": {
    "project_id": "my-gcp-project",
    "location": "us-central1",
    "service_account_key": "{...JSON...}",
    "model_id": "gemini-2.0-flash"
  }
}
```

### 회사 시스템 DB 연결 [v7.38, CR-215]

bp-office 와의 계약 v1(CR-215 문서 5절)이다. 기능은 PRD-672, 673, 674, 규칙은 BIZ-316, 317, 318.

**생성** `POST /connections`

```json
{
  "name": "ERP 읽기",
  "adapter": "postgresql",
  "type": "DATABASE",
  "config": { "host": "10.0.0.5", "port": 5432, "database": "erp", "username": "erp_ro", "password": "<비밀번호>" }
}
```

- 다섯 값이 모두 있어야 하고 `port` 는 1 ~ 65535 정수, `adapter` 는 `postgresql` 만. 아니면 400
- 응답(목록, 상세, 생성, 수정)의 `config.password` 는 `"***"`

**수정** `PUT /connections/{id}`: `password` 가 없거나 `"***"` 면 저장값 유지. `host`, `port`, `database`, `username` 중 하나가 바뀌었는데 새 `password` 가 없으면 400 이고 저장하지 않는다.

**시험** `POST /connections/{id}/test`: 없는 연결 404. 그 밖에는 200 이고 `data` 는 아래다. DATABASE 밖 종류의 응답은 바뀌지 않는다.

| 필드 | 타입 | 설명 |
|------|------|------|
| ok | boolean | 접속에 성공하고 쓰기 권한이 없으면 true |
| latencyMs | long | 접속과 `SELECT 1` 에 걸린 밀리초. 접속 실패면 -1 |
| connected | boolean | 접속과 `SELECT 1` 성공 |
| writable | boolean, null | 쓰기 권한이 있으면 true. 접속 실패면 null |
| write_privileges | string[] | 찾은 쓰기 권한. `SUPERUSER`, `CREATEROLE`, `CREATEDB`, `CREATE ON SCHEMA <스키마>`, `<권한> ON <스키마>.<표>`. 최대 `company-db.max-listed-write-privileges` 개 |
| write_privilege_count | int | 찾은 쓰기 권한 전체 수 |
| reason | string, null | 접속 실패 이유(DB 오류 글, 비밀번호는 `***`) |
| reason_code | string, null | 실패 구분(CR-241). `ok` 면 null, 아니면 아래 값 하나 |
| tested_at | string | 시험한 때(ISO-8601, 시간대 포함) |

`reason_code` 값 [v7.48, CR-241]. 시험 응답의 이 칸은 bp-office 와의 계약 v1.1(CR-241 문서 6절)이다. 값은 늘 수 있고 받는 쪽은 모르는 값을 UNKNOWN 으로 다룬다.

| 값 | 언제 | 가르는 근거 |
|----|------|------------|
| CONFIG_INVALID | 연결 설정이 틀림(어댑터, 빠진 칸, port 범위). 접속하지 않는다 | 저장된 config 검사 실패 |
| UNREACHABLE | 주소나 포트에 닿지 않음, 접속 거절, 시한 초과, 주소를 찾지 못함, PostgreSQL 이 아닌 포트, 접속 중 끊김 | SQLState 분류 08 |
| AUTH_FAILED | 계정이나 비밀번호가 맞지 않음, 로그인할 수 없는 계정, 서버 접속 규칙이 받지 않음 | SQLState 분류 28 |
| DB_NOT_FOUND | DB 이름이 없음 | SQLState 3D000 |
| NO_CONNECT_PRIVILEGE | 그 DB 에 접속 권한(CONNECT)이 없음 | 접속 단계의 SQLState 42501 |
| PRIVILEGE_CHECK_FAILED | 접속은 됐지만 쓰기 권한 조회가 실패함 | 권한 조회 문장의 오류 |
| WRITABLE | 쓰기 권한이 있음 | writable true |
| UNKNOWN | 그 밖의 실패 | 위에 들지 않음 |

**끄기와 다시 켜기** [v7.49, CR-245] `POST /connections/{id}/disable`, `POST /connections/{id}/enable`, 본문 없음. bp-office 와의 계약 v1.2(CR-245 문서 5절)다. 기능은 PRD-699, 규칙은 BIZ-359.

| 경우 | 응답 |
|------|------|
| DATABASE 연결 | 200, `data` 는 연결(`enabled` 가 바뀐 값, `config.password` 는 `***`). 이미 그 상태여도 같은 200 이고 아무것도 쓰지 않는다 |
| DATABASE 밖 종류 | 400 `connection_not_switchable` |
| 없는 연결 | 404 |
| 연결 관리 방식 `PLATFORM_MANAGED` | 403 |

- 끈 DATABASE 연결의 시험은 접속하지 않고 409, 본문 `error` 는 `connection_disabled`. 연결 상태는 그대로다
- 목록, 상세, 생성, 수정 응답의 연결에 `enabled` 가 붙는다. DATABASE 밖 종류는 언제나 true 다

**워크플로우 LLM_CALL 단계 config `db_connections`**

| 칸 | 타입 | 설명 |
|----|------|------|
| db_connections | string[] 또는 string | 이 단계가 `company_db_query` 로 읽을 DATABASE 연결 ID. 목록, 쉼표로 이은 글, 실행 입력 참조(`"{{input.companySystems}}"`) 모두 받는다. 비면 통로를 붙이지 않는다 |

CLI 연결(Claude CLI, Codex CLI)이면 실행기 요청에 `data_session_id`(run 번호)와 `channel_tools: ["company_db_query"]` 를 싣는다. 실행기 요청 모양은 CR-182, 183 그대로다. CLI 가 아닌 연결이면 무시하고 기록을 남긴다.

**서버 도구 `company_db_query`** (통로 aimbase-data, 권한 읽기 전용)

| 입력 | 타입 | 필수 | 설명 |
|------|------|------|------|
| connection_id | string | ✅ | 그 단계 조회 범위의 DATABASE 연결 ID |
| sql | string | ✅ | `SELECT` 나 `WITH` 로 시작하는 한 문장. 끝의 `;` 하나는 뗀다 |

결과: `{"connection_id": "...", "columns": ["..."], "rows": [[...]], "row_count": 2, "truncated": false}`. 날짜와 시각은 ISO-8601 글, 숫자는 숫자, 그 밖은 글이다.

오류(도구 오류 글, 단계는 이어진다): 범위에 없는 연결, 없는 연결, DATABASE 가 아닌 연결, 끈 연결(`CONNECTION_DISABLED: company system connection is turned off: <연결 번호>`, CR-245), 둘 이상의 문장, `SELECT`, `WITH` 로 시작하지 않음, 시한 초과, 접속 실패, DB 오류(읽기 전용 트랜잭션의 쓰기 거절 포함).


---

## 커넥션 그룹 (Connection Groups) [v3.5, CR-015]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/connection-groups` | 그룹 목록 조회 (adapter 필터) | 🔒 |
| POST | `/connection-groups` | 그룹 생성 | 🔒 |
| GET | `/connection-groups/{id}` | 그룹 상세 조회 (멤버 상태 포함) | 🔒 |
| PUT | `/connection-groups/{id}` | 그룹 수정 (멤버/전략 변경) | 🔒 |
| DELETE | `/connection-groups/{id}` | 그룹 삭제 | 🔒 |
| POST | `/connection-groups/{id}/test` | 그룹 전체 헬스체크 | 🔒 |

### 그룹 생성 요청
```json
{
  "id": "grp-anthropic-prod",
  "name": "Anthropic 프로덕션 풀",
  "adapter": "Claude (Anthropic)",
  "strategy": "PRIORITY",
  "members": [
    { "connection_id": "conn-anthropic-main", "priority": 1, "weight": 100 },
    { "connection_id": "conn-anthropic-backup", "priority": 2, "weight": 100 }
  ],
  "is_default": true
}
```

### 그룹 상세 응답 (멤버 상태 확장)
```json
{
  "success": true,
  "data": {
    "id": "grp-anthropic-prod",
    "name": "Anthropic 프로덕션 풀",
    "adapter": "Claude (Anthropic)",
    "strategy": "PRIORITY",
    "members": [
      {
        "connection_id": "conn-anthropic-main",
        "connection_name": "Anthropic Main",
        "priority": 1,
        "weight": 100,
        "status": "connected",
        "circuit_breaker_state": "CLOSED",
        "usage_count": 1520
      },
      {
        "connection_id": "conn-anthropic-backup",
        "connection_name": "Anthropic Backup",
        "priority": 2,
        "weight": 100,
        "status": "connected",
        "circuit_breaker_state": "CLOSED",
        "usage_count": 42
      }
    ],
    "is_default": true,
    "is_active": true
  }
}
```

### Chat API 확장 — connection_group_id 지원
`POST /chat/completions` 요청에 `connection_group_id` 파라미터 추가:
```json
{
  "model": "anthropic/claude-sonnet-5-5",
  "messages": [...],
  "connection_group_id": "grp-anthropic-prod"
}
```
- `connection_group_id` 지정 시: 그룹에서 멤버 커넥션 하나를 골라, 그 커넥션을 `connection_id` 로 지정한 요청과 같은 처리로 실행한다. 일반, 도구 루프(`actions_enabled`), 실시간(`stream=true`) 모두 같다 (CR-161, BIZ-127)
  - 멤버 순서: 같은 `session_id` 로 앞서 성공한 멤버(고정) 먼저, 그다음 그룹 전략 순서. 서킷 브레이커가 열렸거나 한도로 빠진 멤버는 건너뛴다. `session_id` 가 없으면 고정 없이 전략 순서
  - 다음 멤버로 넘기는 실패는 BIZ-128. 그 밖의 실패는 그 멤버의 오류를 그대로 돌려준다
  - 실시간은 답 이벤트(text, thinking, tool_use)를 하나라도 보낸 뒤면 넘기지 않는다
  - 채팅 실행 기록, 사용량, 이벤트의 `connection_id` 는 실제로 실행한 멤버다
  - 둘 다 주면 `connection_group_id` 가 앞선다
- `connection_id` 지정 시: 기존 동작 (단일 커넥션, 폴백 없음)
- 둘 다 미지정 시: 테넌트의 기본 anthropic-cli 커넥션(CR-075), 없으면 ModelRouter. 테넌트 기본 그룹(is_default=true)은 요청 처리에 쓰지 않는다 (CR-161 에서 코드 기준으로 고침)

### 커넥션 그룹 오류 (CR-161)

| 순번 | 메시지 머리 | 뜻 | 비스트림 HTTP |
|------|------------|----|--------------|
| 1 | `connection_group_unavailable:retry_after=<ISO-8601>` | 고를 수 있는 멤버가 없다. 가장 먼저 풀리는 시각 | 503 |
| 2 | `cli_account_limited:resets_at=<epoch 초>:type=<한도 종류>:` | CLI 계정 한도. 그룹 안에서는 다음 멤버로 넘기고, 단일 커넥션 요청이면 그대로 돌려준다 | 503 |
| 3 | `cli_account_token_missing:<계정 폴더>` | CLI 계정에 1년 토큰이 없다. 그룹 안에서는 그 멤버를 5분 빼고 다음 멤버로 넘기고, 단일 커넥션 요청이면 그대로 돌려준다. 담당자가 토큰을 넣어야 풀린다 (CR-196) | 503 |
| 4 | `cli_account_token_expired:<계정 폴더>:expires_at=<ISO-8601>` | CLI 계정의 1년 토큰 기한이 지났다. 나머지는 3 과 같다 (CR-196) | 503 |
| 5 | `cli_account_auth_conflict:<계정 폴더>` | 계정 폴더에 1년 토큰과 API 키가 함께 있다. 나머지는 3 과 같다. 담당자가 한쪽 파일을 지워야 풀린다 (CR-237) | 503 |
| 6 | `cli_account_disabled:<계정 폴더>:` | CLI 계정의 조직이 Claude Code 사용을 막았다. 나머지는 3 과 같다. 계정의 관리자가 풀어야 한다 (CR-213) | 503 |
| 7 | `cli_account_key_rejected:<계정 폴더>: Invalid API key` | CLI 계정 폴더의 API 키를 Claude 가 거절했다. 나머지는 3 과 같다. 담당자가 키를 바꿔야 풀린다 (CR-254, BIZ-371) | 503 |
| 8 | `llm_api_key_rejected:anthropic: Invalid API key` | Claude API 연결의 키를 Claude 가 거절했다. 단일 커넥션 요청이면 그대로 돌려준다. 그룹의 API 멤버는 모든 실패에서 다음 멤버로 넘긴다 (CR-254, BIZ-371) | 503 |

실시간은 기존처럼 SSE 오류로 끝난다.

### 워크플로우 단계 config `connection_group_id` (CR-161, PRD-348)

| 순번 | 단계 | 키 | 같은 멤버를 쓰는 단위 |
|------|------|----|----------------------|
| 1 | LLM_CALL (EVALUATOR_LOOP generator 포함) | `connection_group_id` | 워크플로우 run |
| 2 | AGENT_CALL | `connection_group_id` | 단계의 자식 세션 (CR-106 이어하기 포함) |
| 3 | LARGE_INPUT | `connection_group_id` | 워크플로우 run. 청크 호출마다 그룹을 거친다 |

- `connection_id` 보다 앞선다. 워크플로우 저장 API 는 바뀌지 않는다(steps JSONB 의 config 키)
- 단계 이벤트(STEP_START, LLM_REQUEST 등)의 `connection_id` 는 실제로 실행한 멤버다

### 실행기 `/v1/chat` 오류 본문 (CR-161)

실행기는 CLI 실패를 `{"error": "<메시지>"}` 본문으로 돌려준다(지금은 Spring 기본 오류 본문이라 메시지가 빠진다). 실시간 `/v1/chat/stream` 은 기존 `{"type":"error","message":...}` 그대로다.

### 실행기 대화 요청의 생각 켜고 끄기 (CR-175)

실행기 `/v1/chat`, `/v1/chat/stream` 본문에 `thinking`(참거짓, 선택)을 둔다. 있으면 작업자가 그 질문 전에 CLI 생각을 켜거나 끈다(BIZ-150). 없으면 CLI 기본 그대로다. 서버는 요청이나 연결 config 에 생각 설정이 있을 때만 싣는다. 실시간 `/v1/chat/stream` 은 CLI 생각 블록을 `{"type":"thinking","delta":"..."}` 로 보낸다.

### 실행기 대화 요청의 턴 시한 (CR-192)

실행기 `/v1/chat`, `/v1/chat/stream` 본문에 `turn_timeout_ms`(정수, 밀리초, 선택)를 둔다(BIZ-310). 서버는 AGENT_CALL 단계에 `timeout_ms` 가 있을 때만 그 값을 싣는다. 실행기는 요청을 받은 때부터 그 시간이 지나면 그 턴을 끊고 `turn timeout after <초>s` 로 실패한다(`/v1/chat` 은 CR-161 오류 본문, `/v1/chat/stream` 은 `{"type":"error","message":...}`). 값이 없거나 0 이하면 실행기 설정 `aimbase.runner.turn-timeout-seconds` 를 쓰고, 상한 `aimbase.runner.max-turn-timeout-seconds` 보다 길면 상한으로 줄인다. 이 칸을 모르는 옛 실행기는 무시하고 자기 설정값을 쓴다. 서버는 이 칸을 실은 요청만 `http-timeout-seconds` 와 (턴 시한 + `turn-timeout-margin-seconds`) 가운데 긴 쪽만큼 실행기 응답을 기다린다.

### 실행기 대화 요청의 `engine` (CR-210, PRD-670)

실행기 `/v1/chat`, `/v1/chat/stream` 본문에 `engine`(선택)을 둔다.

| 값 | 띄우는 CLI | 비고 |
|---|---|---|
| 없음, `claude` | Claude CLI | 지금 그대로 |
| `codex` | Codex CLI | 연결 종류 `codex-cli`. `config_dir` 은 Codex 설정 폴더(`CODEX_HOME`), 실행기 요청의 `model` 이 비면 Codex 계정의 기본 모델이다(서버 api 의 Codex 연결은 모델을 반드시 적어 늘 싣는다). `tool_mode` 는 AIMBASE 만. 그림 블록은 받아 `--image` 로 넘기고 문서 블록은 받지 않는다(BIZ-308, CR-212) |
| 그 밖 | - | 400 `{"error": "unknown engine: <값>"}` |

- 비실시간 응답 본문과 스트림 끝 사건(`type: result`)에 `engine` 을 싣는다. 서버 api 는 `codex` 로 보낸 요청에 `codex` 가 돌아오지 않으면(옛 실행기) 실패로 돌린다
- `tool_choice`(선택, CR-212): `none` 이면 Codex 턴에 MCP 서버를 하나도 붙이지 않는다(워크플로우 LLM_CALL). 그 밖의 값과 없음은 지금과 같다. Claude 엔진은 읽지 않고, 서버 api 도 Claude 연결 요청에는 싣지 않는다. 이 칸을 모르는 옛 실행기는 무시한다
- Codex 의 실패는 `{"error": "<Codex 원문>"}`, 사용 한도는 위 표 2 의 `cli_account_limited:resets_at=<초>:type=usage_limit:` 이다. 초는 문구의 `try again at <시각>` 을 실행기 JVM 시간대로 읽은 것이고 읽지 못하면 비운다(CR-219), 턴 시한은 `turn timeout after <초>s` 다
- 턴 시한은 Claude 일꾼과 같다. `turn_timeout_ms`(CR-192)를 실었으면 받은 때부터 세고 상한으로 줄이는 것도 같다
- 취소(`/v1/cancel`), 멈춤(`/v1/interrupt`)은 run 번호로 두 CLI 를 함께 찾는다. 요청 칸은 그대로다

### 검증 규칙
- members 내 모든 connection_id는 동일 adapter 타입이어야 함 (크로스 프로바이더 불가)
- is_default=true 그룹은 adapter당 1개만 허용
- members 비어있으면 400 에러

---

## MCP 서버 (MCP Servers)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/mcp-servers` | MCP 서버 목록 조회. config.headers 값은 `****` (BIZ-117, CR-145) | 🔒 |
| POST | `/mcp-servers` | MCP 서버 등록 | 🔒 |
| GET | `/mcp-servers/{id}` | MCP 서버 상세 조회. config.headers 값은 `****` (BIZ-117, CR-145) | 🔒 |
| PUT | `/mcp-servers/{id}` | MCP 서버 수정 | 🔒 |
| DELETE | `/mcp-servers/{id}` | MCP 서버 삭제 | 🔒 |
| POST | `/mcp-servers/{id}/discover` | 도구 탐색 | 🔒 |
| POST | `/mcp-servers/{id}/disconnect` | 서버 연결 해제 | 🔒 |

### MCP 서버 등록/수정 요청 스키마

`POST /mcp-servers`, `PUT /mcp-servers/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | MCP 서버 ID |
| name | String | ✅ | 서버 이름 |
| transport | String | ✅ | 전송 유형 (stdio, sse, http) |
| config | Map | ✅ | 전송별 설정 (JSONB). `url` 필수, `headers` 선택 |
| autoStart | Boolean | 선택 | 서버 기동 시 자동 연결 여부 |

```json
{
  "id": "mcp-rag-pipeline",
  "name": "RAG Pipeline",
  "transport": "sse",
  "config": { "url": "http://rag-pipeline:8000/sse" },
  "autoStart": true
}
```

`config.headers` (선택, CR-145): 그 서버로 가는 모든 요청(SSE 연결과 메시지 보내기, Streamable 전 요청)에 싣는 머리글. 이름과 값은 문자열이다.

```json
"config": { "url": "http://host:8183/api/mcp", "headers": { "X-API-Key": "<값>" } }
```

- 객체가 아니거나, 값이 비었거나 문자열이 아니거나, HTTP 클라이언트가 받지 않는 이름(Host, Content-Length 등)이면 400
- 응답(목록, 상세, 등록, 수정)에서 값은 `****` 로 나간다 (BIZ-117)
- 수정 요청의 값이 `****` 이면 저장된 값을 유지한다. 저장된 값이 없는 이름에 `****` 를 보내면 400. 요청에 없는 이름은 지워진다

---

## 스키마 (Schemas)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/schemas` | 스키마 목록 조회 | 🔒 |
| POST | `/schemas` | 스키마 생성 | 🔒 |
| GET | `/schemas/{id}/{version}` | 스키마 버전별 조회 | 🔒 |
| DELETE | `/schemas/{id}/{version}` | 스키마 삭제 | 🔒 |
| POST | `/schemas/{id}/{version}/validate` | 데이터 유효성 검증 | 🔒 |

### 스키마 생성 요청 스키마

`POST /schemas`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 스키마 ID |
| version | int | ✅ | 버전 번호 (**정수**, 문자열 아님) |
| domain | String | 선택 | 도메인 분류 |
| description | String | 선택 | 설명 |
| jsonSchema | Map | ✅ | JSON Schema 정의 (**필드명 주의: `schema`가 아님**) |

```json
{
  "id": "employee-form",
  "version": 1,
  "domain": "hr",
  "description": "직원 정보 스키마",
  "jsonSchema": {
    "type": "object",
    "properties": {
      "name": { "type": "string" },
      "department": { "type": "string" }
    },
    "required": ["name"]
  }
}
```

> ⚠️ **필드명 주의**: `schema` → `jsonSchema`, `version` 타입: 문자열(`"v1"`) → 정수(`1`)

---

## 정책 (Policies)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/policies` | 정책 목록 조회 (domain 필터) | 🔒 |
| POST | `/policies` | 정책 생성 | 🔒 |
| GET | `/policies/{id}` | 정책 상세 조회 | 🔒 |
| PUT | `/policies/{id}` | 정책 수정 | 🔒 |
| DELETE | `/policies/{id}` | 정책 삭제 | 🔒 |
| PATCH | `/policies/{id}/activate` | 정책 활성화/비활성화 (query: active) | 🔒 |
| POST | `/policies/simulate` | 정책 시뮬레이션 | 🔒 |

### 정책 생성/수정 요청 스키마

`POST /policies`, `PUT /policies/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 정책 ID |
| name | String | ✅ | 정책 이름 |
| domain | String | 선택 | 도메인 분류 |
| priority | Integer | 선택 | 우선순위 (높을수록 먼저 평가) |
| matchRules | Map | ✅ | 매칭 조건 (JSONB) |
| rules | List\<Map\> | ✅ | 정책 규칙 목록 |

```json
{
  "id": "pol-pii-guard",
  "name": "PII 보호 정책",
  "domain": "security",
  "priority": 100,
  "matchRules": {
    "intents": ["*"],
    "adapters": ["*"]
  },
  "rules": [
    {
      "action": "TRANSFORM",
      "condition": "true",
      "config": { "type": "pii_mask" }
    }
  ]
}
```

### 정책 시뮬레이션 요청

`POST /policies/simulate`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| intent | String | ✅ | 시뮬레이션할 인텐트 |
| adapter | String | 선택 | 어댑터 유형 |
| sessionId | String | 선택 | 세션 ID |

---

## 프롬프트 (Prompts)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/prompts` | 프롬프트 목록 조회 | 🔒 |
| POST | `/prompts` | 프롬프트 생성 | 🔒 |
| GET | `/prompts/{id}/{version}` | 프롬프트 버전별 조회 | 🔒 |
| PUT | `/prompts/{id}/{version}` | 프롬프트 수정 | 🔒 |
| DELETE | `/prompts/{id}/{version}` | 프롬프트 삭제 | 🔒 |
| POST | `/prompts/{id}/{version}/test` | 프롬프트 테스트 렌더링 | 🔒 |

### 프롬프트 생성/수정 요청 스키마

`POST /prompts`, `PUT /prompts/{id}/{version}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 프롬프트 ID |
| version | int | ✅ | 버전 번호 (정수) |
| domain | String | 선택 | 도메인 분류 |
| type | String | ✅ | 프롬프트 유형 (system, user, template 등) |
| template | String | ✅ | 프롬프트 내용 ({{변수}} 치환 지원) |
| variables | List\<Map\> | 선택 | 변수 정의 목록 |
| isActive | Boolean | 선택 | 활성 여부 |

```json
{
  "id": "prompt-summarize",
  "version": 1,
  "domain": "general",
  "type": "system",
  "template": "다음 내용을 {{language}}로 {{length}} 이내로 요약하세요.",
  "variables": [
    { "name": "language", "type": "string", "default": "한국어" },
    { "name": "length", "type": "string", "default": "3문장" }
  ],
  "isActive": true
}
```

---

## 라우팅 (Routing)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/routing` | 라우팅 설정 목록 조회 | 🔒 |
| GET | `/routing/active` | 활성 라우팅 규칙 조회 | 🔒 |
| POST | `/routing` | 라우팅 설정 생성 | 🔒 |
| GET | `/routing/{id}` | 라우팅 설정 상세 조회 | 🔒 |
| PUT | `/routing/{id}` | 라우팅 설정 수정 | 🔒 |
| DELETE | `/routing/{id}` | 라우팅 설정 삭제 | 🔒 |

### 라우팅 설정 생성/수정 요청 스키마

`POST /routing`, `PUT /routing/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 라우팅 설정 ID |
| strategy | String | ✅ | 라우팅 전략 (intent_based, cost_optimized, latency_optimized 등) |
| rules | List\<Map\> | ✅ | 라우팅 규칙 목록 |
| fallbackChain | List\<String\> | 선택 | 폴백 모델 체인 |

```json
{
  "id": "route-default",
  "strategy": "intent_based",
  "rules": [
    {
      "intent": "code_generation",
      "model": "anthropic/claude-sonnet-5-5",
      "priority": 1
    },
    {
      "intent": "*",
      "model": "openai/gpt-4o-mini",
      "priority": 10
    }
  ],
  "fallbackChain": ["anthropic/claude-sonnet-5-5", "openai/gpt-4o"]
}
```

---

## 워크플로우 (Workflows)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/workflows` | 워크플로우 목록 조회 (domain 필터) | 🔒 |
| POST | `/workflows` | 워크플로우 생성 (**v2.5: output_schema 지원**) | 🔒 |
| GET | `/workflows/{id}` | 워크플로우 상세 조회 | 🔒 |
| PUT | `/workflows/{id}` | 워크플로우 수정 | 🔒 |
| DELETE | `/workflows/{id}` | 워크플로우 삭제. 비활성화하며 실행 기록은 보존한다 (BIZ-116, CR-144) | 🔒 |
| POST | `/workflows/{id}/run` | 워크플로우 실행 (비동기) | 🔒 |
| POST | `/workflows/runs/{runId}/approve` | 워크플로우 승인 처리 | 🔒 |
| GET | `/workflows/{id}/runs` | 실행 이력 조회 | 🔒 |
| GET | `/workflows/{id}/runs/{runId}` | 실행 상세 조회 | 🔒 |

### 워크플로우 생성/수정 요청 스키마

`POST /workflows`, `PUT /workflows/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | 선택 | 워크플로우 ID. 생성 때 비우면 서버가 UUID 를 만든다. 이미 있는 id(비활성 포함)면 409. `platform:` 으로 시작하면 400 `Workflow id must not start with 'platform:'`(공용 워크플로우 실행 번호와 겹치지 않게, BIZ-325) [CR-218]. 수정은 경로의 id 를 쓴다 [CR-149] |
| name | String | ✅ | 워크플로우 이름 |
| description | String | 선택 | 설명 [CR-149] |
| domain | String | 선택 | 도메인 분류. 생성 때만 쓴다 |
| projectId | String | 선택 | 프로젝트 귀속. 생성 때 비우면 `X-Project-Id` 머리글, 그것도 없으면 공유. 없는 프로젝트면 400. 수정은 바꾸지 않는다 [CR-021, CR-149] |
| graphMode | String | 선택 | `dag`(기본) 또는 `cyclic`. 그 밖은 400 [CR-084, CR-149] |
| triggerConfig | Map | ✅ | 트리거 설정 (JSONB) |
| steps | List\<Map\> | ✅ | 스텝 정의 목록 |
| errorHandling | Map | 선택 | `retryMaxAttempts`(0 이상 정수, 기본 2), `retryDelayMs`(0 이상 정수, 기본 3000). 그 밖의 칸이나 형식 오류는 400 [CR-149] |
| outputSchema | Map | 선택 | 출력 스키마 (JSON Schema) |
| inputSchema | Map | 선택 | 입력 파라미터 스키마 |

표에 없는 칸은 400 으로 거부한다. PUT 은 통째로 바꾸므로 보내지 않은 선택 칸(description, graphMode, errorHandling, outputSchema, inputSchema)은 비워지거나 기본값이 된다. 생성한 사용자는 created_by 에 남는다(CR-022). 그 테넌트 사용자가 아니면(시스템 API 키, 임퍼소네이션 중인 super admin) 비운다. created_by 가 users 를 참조하기 때문이다.

목록 `GET /workflows`: `my=true` 면 내가 만든 것만(CR-022), 그렇지 않고 `X-Project-Id` 머리글이 있으면 그 프로젝트와 공유 워크플로우만(CR-021), 둘 다 없으면 전체(domain 필터, 페이지). 모두 활성만이다(BIZ-116) [CR-149 복구].

```json
{
  "id": "wf-employee-extract",
  "name": "직원 정보 추출",
  "domain": "hr",
  "triggerConfig": { "type": "manual" },
  "steps": [
    {
      "id": "step-1",
      "name": "정보 추출",
      "type": "LLM_CALL",
      "config": { "model": "claude-sonnet-5-5", "prompt": "..." },
      "dependsOn": []
    }
  ],
  "errorHandling": { "retryMaxAttempts": 2, "retryDelayMs": 1000 },
  "outputSchema": { "type": "object", "properties": { "name": { "type": "string" } } }
}
```

### EVALUATOR_LOOP 스텝 예시 (v7.10, CR-055)

생성-평가-재생성 루프를 한 노드 내부에 캡슐화하는 스텝 타입. Anthropic Evaluator-Optimizer 패턴.

```json
{
  "id": "refine-translation",
  "name": "번역 개선 루프",
  "type": "EVALUATOR_LOOP",
  "dependsOn": ["extract-source-text"],
  "config": {
    "max_iterations": 3,
    "generator": {
      "model": "auto",
      "system": "한-영 문학 번역가",
      "prompt": "원문:\n{{extract-source-text.output}}\n{{#if loop.iteration}}\n\n직전 번역:\n{{loop.previous_output}}\n\n평론가 피드백:\n{{loop.feedback}}\n\n위 피드백을 반영해 다시 번역하세요.{{/if}}",
      "max_tokens": 4096
    },
    "evaluator": {
      "model": "auto",
      "prompt_template_key": "evaluator.literary_critic",
      "response_format": {
        "type": "json_schema",
        "schema": {
          "type": "object",
          "required": ["score", "passed", "feedback"],
          "properties": {
            "score":   { "type": "number" },
            "passed":  { "type": "boolean" },
            "feedback":{ "type": "string" }
          }
        }
      }
    },
    "pass_criteria": {
      "type": "SCORE_THRESHOLD",
      "field": "score",
      "threshold": 8.5,
      "operator": "GTE"
    }
  }
}
```

**검증 규칙 (저장 시 400 BAD_REQUEST)**
- `max_iterations`: 1 ≤ N ≤ 10
- `generator.prompt` 비어있지 않음
- `evaluator.prompt_template_key` XOR `evaluator.prompt` (정확히 하나)
- `evaluator.response_format.type = "json_schema"`
- `pass_criteria.type ∈ {SCORE_THRESHOLD, JSONPATH_MATCH, LLM_JUDGE}`
- SCORE_THRESHOLD: `field` + `threshold`(number) 필수, `operator ∈ {GTE, GT, LTE, LT, EQ}`
- JSONPATH_MATCH: `jsonpath` 필수 (단순 dot-path 지원, 복합 JSONPath는 후속 CR)

**실행 결과** (`workflow_runs.step_results[<stepId>]`):
```json
{
  "output": "최종 generator 출력",
  "iterations": [
    { "index": 0, "generator_output": "...", "evaluator_verdict": {"score": 7.2, "passed": false, ...}, "generator_ms": 3240, "evaluator_ms": 1180 },
    { "index": 1, "generator_output": "...", "evaluator_verdict": {"score": 8.9, "passed": true,  ...}, "generator_ms": 3510, "evaluator_ms": 1050 }
  ],
  "final_iteration": 1,
  "loop_exhausted": false,
  "pass_criteria_type": "SCORE_THRESHOLD",
  "total_duration_ms": 9080,
  "total_input_tokens": 1136,
  "total_output_tokens": 652
}
```

### SKILL_SCRIPT 스텝 예시 (v7.43, CR-199)

스킬 묶음의 스크립트로 앞 단계 값을 가공해 객체로 넘기는 스텝 타입. 상세는 T3-7 18절, 규칙은 BIZ-285.

```json
{
  "id": "query",
  "type": "SKILL_SCRIPT",
  "dependsOn": ["plan"],
  "config": {
    "skill": "lexflow-law-research",
    "version": 1,
    "script": "scripts/filter_queries.py",
    "timeout_seconds": 30,
    "input": { "plan": "{{plan.structured_data}}" }
  }
}
```

- 스크립트는 입력 파일 경로 하나를 인자로 받는다(`{"step_id", "input"}`). stdout 전체가 JSON 객체 하나여야 성공이다
- 단계 결과 `{output, skill, version, script, exit_code, duration_ms, stderr}`. `output` 은 stdout 을 읽은 객체라 `{{query.output.laws}}` 를 FOREACH `items` 로 쓸 수 있다
- 저장 검증: `config.skill`, `config.script` 필수, `version`, `timeout_seconds` 는 1 이상 정수, `input` 은 객체. 어기면 400

### 워크플로우 승인 요청

`POST /workflows/runs/{runId}/approve`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| approved | boolean | ✅ | 승인 여부 (true/false) |
| reason | String | 선택 | 승인/거부 사유 |
| values | Object | 선택 | 판단값. 이름과 값의 객체. 승인하면 단계 결과 `structured_data` 에 저장한다 [CR-265] |

소비앱 키(`X-API-Key`)로도 부를 수 있다. 승인 대기가 아니면 409, run 이 없으면 404. 거절은 run 을 `failed`(`error.reason = Human approval rejected`)로 끝낸다. 승인 시한이 지나 감시기가 먼저 닫았으면 409 이다(PRD-364, CR-174)

판단값이 있는 승인 뒤의 단계 결과는 `{status, approved_at, reason, structured_data}` 다. 뒤 단계와 CONDITION, ROUTER 조건식이 `{{단계ID.structured_data.이름}}` 으로 참조한다. `values` 가 없거나 빈 객체면 `{status, approved_at}` 그대로다. `values` 가 객체가 아니면 400. `approved: false` 는 `values` 를 저장하지 않고 run 을 `failed` 로 끝낸다(BIZ-398, CR-265)

### 워크플로우 출력 스키마 (v2.5, CR-007)

`POST /workflows` 및 `PUT /workflows/{id}` 요청에 `output_schema` 필드를 추가하여 설계 시점에 출력 포맷을 바인딩한다.

**요청 확장 필드**:
```json
{
  "id": "employee-extraction",
  "name": "직원 정보 추출",
  "steps": [ ... ],
  "output_schema": {
    "schema_id": "employee-form",
    "version": "v1"
  }
}
```

또는 인라인 정의:
```json
{
  "output_schema": {
    "inline": {
      "type": "object",
      "properties": {
        "name": { "type": "string" },
        "department": { "type": "string" }
      }
    }
  }
}
```

런타임 시 마지막 LLM_CALL 스텝에 `response_format`이 자동 주입된다.

### SUB_WORKFLOW 스텝 (v3.6, CR-016)

공용 워크플로우를 서브 워크플로우로 참조 실행하는 스텝. 부모 DAG에서 하나의 노드로 표현.

```json
{
  "id": "analyze",
  "name": "소스 분석",
  "type": "SUB_WORKFLOW",
  "config": {
    "workflow_id": "file-analysis",
    "input": {
      "zip_path": "{{input.zip_path}}",
      "prompt": "코드 리뷰해줘"
    }
  },
  "dependsOn": ["step-1"]
}
```

- `workflow_id`: Master DB `platform_workflows.id` 참조
- `input`: 서브 워크플로우 입력 (변수 치환 `{{...}}` 지원)
- 마지막 서브 스텝의 output이 이 노드의 output으로 반환

---

## 플랫폼 공용 워크플로우 (Platform Workflows, v3.6, CR-016)

Master DB에 저장되며 모든 테넌트가 사용 가능. `SUPER_ADMIN` 권한 필요.

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/platform/workflows` | 공용 워크플로우 목록 조회 (category 필터) | 🔒 SUPER_ADMIN |
| POST | `/platform/workflows` | 공용 워크플로우 등록 | 🔒 SUPER_ADMIN |
| GET | `/platform/workflows/{id}` | 공용 워크플로우 상세 조회 | 🔒 SUPER_ADMIN |
| PUT | `/platform/workflows/{id}` | 공용 워크플로우 수정 | 🔒 SUPER_ADMIN |
| DELETE | `/platform/workflows/{id}` | 공용 워크플로우 삭제 | 🔒 SUPER_ADMIN |
| POST | `/platform/workflows/{id}/run` | 공용 워크플로우 실행 (현재 테넌트 컨텍스트) | 🔒 SUPER_ADMIN |

### 공용 워크플로우 생성/수정 요청 스키마

`POST /platform/workflows`, `PUT /platform/workflows/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 워크플로우 ID |
| name | String | ✅ | 워크플로우 이름 |
| description | String | 선택 | 설명 |
| category | String | 선택 | 분류 (file_analysis, text_processing, data_transform) |
| triggerConfig | Map | ✅ | 트리거 설정 |
| steps | List\<Map\> | ✅ | 스텝 정의 목록 |
| errorHandling | Map | 선택 | 에러 처리 설정 |
| outputSchema | Map | 선택 | 출력 JSON Schema |
| inputSchema | Map | 선택 | 입력 파라미터 스키마 (호출 시 필요한 입력 정의) |

```json
{
  "id": "file-analysis",
  "name": "파일 분석",
  "description": "업로드된 파일을 Claude Code로 분석",
  "category": "file_analysis",
  "triggerConfig": { "type": "api" },
  "steps": [
    { "id": "s1", "type": "TOOL_CALL", "config": { "tool": "zip_extract", "input": { "zip_path": "{{input.zip_path}}" }}},
    { "id": "s2", "type": "TOOL_CALL", "dependsOn": ["s1"], "config": { "tool": "claude_code", "input": { "prompt": "{{input.prompt}}", "working_directory": "{{s1.structured_data.temp_path}}" }}},
    { "id": "s3", "type": "TOOL_CALL", "dependsOn": ["s2"], "config": { "tool": "temp_cleanup", "input": { "temp_path": "{{s1.structured_data.temp_path}}" }}}
  ],
  "inputSchema": {
    "type": "object",
    "properties": {
      "zip_path": { "type": "string", "description": "ZIP 파일 경로" },
      "prompt": { "type": "string", "description": "분석 지시" }
    },
    "required": ["zip_path", "prompt"]
  }
}
```

### 시드 공용 워크플로우

| ID | 이름 | 카테고리 | 설명 |
|----|------|---------|------|
| file-analysis | 파일 분석 | file_analysis | ZIP → Claude Code 범용 분석 (prompt로 목적 지정) |
| code-review | 코드 리뷰 | file_analysis | 코드 품질/보안/성능 리뷰 리포트 |
| doc-generation | 문서 생성 | file_analysis | 소스에서 API 명세/아키텍처 문서 역생성 |
| text-summarize | 텍스트 요약 | text_processing | 구조화 요약 (핵심/세부/결론) |
| text-translate | 텍스트 번역 | text_processing | 다국어 번역 |
| data-transform | 데이터 정제 | data_transform | 비정형 데이터 → 구조화 JSON |

---

## 지식소스 (Knowledge Sources)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/knowledge-sources` | 지식소스 목록 조회 (type 필터) | 🔒 |
| POST | `/knowledge-sources` | 지식소스 생성 | 🔒 |
| GET | `/knowledge-sources/{id}` | 지식소스 상세 조회 | 🔒 |
| PUT | `/knowledge-sources/{id}` | 지식소스 수정 | 🔒 |
| DELETE | `/knowledge-sources/{id}` | 지식소스 삭제 | 🔒 |
| POST | `/knowledge-sources/{id}/sync` | 인제스션 실행. 모은 문서가 있으면 지식소스 전체를 다시 만들고, 없으면(`api`) 그대로 둔다 (CR-170) | 🔒 |
| POST | `/knowledge-sources/{id}/upload` | 파일 업로드 (multipart, v3.0 CR-010) | 🔒 |
| POST | `/knowledge-sources/{id}/ingest-text` | 텍스트 직접 인제스션 (v3.0 CR-011). 같은 `documentId` 의 임베딩만 바꾸고 다른 문서는 남는다 (CR-170). 새 조각을 다 만든 뒤 한 번에 바꾸며 실패하면 앞 조각이 남는다. 바쁘면 503, 180초 안에 끝나지 않으면 504 이고 둘 다 `Retry-After` 를 싣는다 (CR-248, BIZ-369) | 🔒 |
| DELETE | `/knowledge-sources/{id}/documents/{documentId}` | 개별 문서 삭제 (v3.0 CR-011). 없는 문서면 200, `deletedChunks` 0 (CR-248) | 🔒 |
| POST | `/knowledge-sources/search` | 벡터 검색 | 🔒 |
| GET | `/knowledge-sources/{id}/ingestion-logs` | 인제스션 로그 조회 | 🔒 |

### 지식소스 생성/수정 요청 스키마

`POST /knowledge-sources`, `PUT /knowledge-sources/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 지식소스 ID |
| name | String | ✅ | 지식소스 이름 |
| type | String | ✅ | 소스 유형 (text, url, file, database, api). `api` 는 `ingest-text` 로만 채우는 지식소스다. 나머지는 동기화하면 넣은 문서가 지워진다 (CR-170) |
| config | Map | ✅ | 소스별 설정 (JSONB) |
| chunkingConfig | Map | 선택 | 청킹 설정 |
| embeddingConfig | Map | 선택 | 임베딩 설정 |
| syncConfig | Map | 선택 | 동기화 설정 |

```json
{
  "id": "ks-product-manual",
  "name": "제품 매뉴얼",
  "type": "text",
  "config": { "content": "매뉴얼 내용..." },
  "chunkingConfig": { "strategy": "semantic", "max_chunk_size": 500 },
  "embeddingConfig": { "model": "text-embedding-3-small" }
}
```

### 벡터 검색 요청

`POST /knowledge-sources/search`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| query | String | ✅ | 검색 쿼리 |
| sourceId | String | 선택 | 특정 소스 한정 검색 |
| topK | Integer | 선택 | 반환 결과 수 (기본: 5) |

### 벡터 검색 응답

`data.results[]` 항목

| 필드 | 타입 | 설명 |
|------|------|------|
| content | String | 청크 본문 |
| score | Number | 정렬 점수. 재순위가 되면 cross-encoder 원점수, 안 되면 하이브리드 결합 점수(RRF)라 범위가 정해져 있지 않다 |
| sourceId | String | 지식소스 ID |
| sourceName | String | 지식소스 이름 |
| metadata | Map | 청크 메타데이터 |
| documentId | String | 넣을 때 준 문서 ID. 문서 ID 없이 넣은 청크는 지식소스 ID (CR-170) |
| vectorScore | Number | 질문과 청크의 코사인 유사도 0 ~ 1. 키워드로만 걸린 청크와 음수는 0 (CR-170) |

### 파일 업로드 (v3.0, CR-010)

`POST /knowledge-sources/{id}/upload` — 지식소스에 파일을 업로드하고 자동 인제스션을 트리거한다.

**요청**: `Content-Type: multipart/form-data`
```
file: (binary) — PDF, DOCX, XLSX, PPTX, CSV, TXT, MD, HTML (최대 50MB)
```

**응답**:
```json
{
  "success": true,
  "data": {
    "source_id": "ks-001",
    "file_path": "/data/aimbase/tenant-1/knowledge/uuid_document.pdf",
    "file_size": 2048576,
    "status": "syncing"
  }
}
```

---

## 검색 설정 (Retrieval Config)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/retrieval-config` | 검색 설정 목록 조회 | 🔒 |
| POST | `/retrieval-config` | 검색 설정 생성 | 🔒 |
| GET | `/retrieval-config/{id}` | 검색 설정 상세 조회 | 🔒 |
| PUT | `/retrieval-config/{id}` | 검색 설정 수정 | 🔒 |
| DELETE | `/retrieval-config/{id}` | 검색 설정 삭제 | 🔒 |

### 검색 설정 생성/수정 요청 스키마

`POST /retrieval-config`, `PUT /retrieval-config/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 검색 설정 ID |
| name | String | ✅ | 설정 이름 |
| topK | Integer | 선택 | 상위 K개 결과 반환 (기본: 5) |
| similarityThreshold | BigDecimal | 선택 | 유사도 임계값 (0.0~1.0) |
| maxContextTokens | Integer | 선택 | 최대 컨텍스트 토큰 수 |
| searchType | String | 선택 | 검색 유형 (vector, hybrid, keyword) |
| sourceFilters | Map | 선택 | 소스 필터링 조건 |
| queryProcessing | Map | 선택 | 쿼리 전처리 설정 |
| contextTemplate | String | 선택 | 컨텍스트 템플릿 |

```json
{
  "id": "rc-default",
  "name": "기본 검색 설정",
  "topK": 5,
  "similarityThreshold": 0.7,
  "maxContextTokens": 4000,
  "searchType": "hybrid"
}
```

---

## 관리 (Admin)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/admin/dashboard` | 대시보드 통계 | 🔒 |
| GET | `/admin/action-logs` | 액션 로그 조회 | 🔒 |
| GET | `/admin/audit-logs` | 감사 로그 조회 | 🔒 |
| GET | `/admin/usage` | 사용량 통계 조회 | 🔒 |
| GET | `/admin/approvals` | 승인 대기 목록 | 🔒 |
| POST | `/admin/approvals/{id}/approve` | 승인 처리 | 🔒 |
| POST | `/admin/approvals/{id}/reject` | 거부 처리 | 🔒 |
| GET | `/admin/traces` | LLM 트레이스 조회 (v3.0 CR-010) | 🔒 Admin |
| GET | `/admin/cost-breakdown` | 모델별 비용 분석 (v3.0 CR-010) | 🔒 Admin |
| GET | `/admin/cost-trend` | 일별 비용 추세 (v3.0 CR-010) | 🔒 Admin |

---

## 사용자 (Users)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/users` | 사용자 목록 조회 | 🔒 |
| POST | `/users` | 사용자 생성 | 🔒 |
| GET | `/users/{id}` | 사용자 상세 조회 | 🔒 |
| PUT | `/users/{id}` | 사용자 수정 | 🔒 |
| DELETE | `/users/{id}` | 사용자 비활성화 | 🔒 |
| PATCH | `/users/{id}/activate` | 사용자 활성화/비활성화 토글 (query: active) | 🔒 |
| POST | `/users/{id}/api-key` | API 키 재생성 | 🔒 |

### 사용자 생성/수정 요청 스키마

`POST /users`, `PUT /users/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| email | String | ✅ | 이메일 (유효성 검증, @Email) |
| name | String | 선택 | 사용자 이름 |
| roleId | String | 선택 | 역할 ID |

> ⚠️ **password 필드 없음**: 사용자 생성 시 비밀번호는 설정되지 않음. 테넌트 온보딩 시 초기 비밀번호만 설정됨.

```json
{
  "email": "user@example.com",
  "name": "홍길동",
  "roleId": "operator"
}
```

### API 키 재생성 응답

`POST /users/{id}/api-key`

```json
{
  "success": true,
  "data": {
    "apiKey": "plat-f080adfd035b45728fdf148c4f171d64",
    "note": "이 키는 다시 조회할 수 없습니다. 안전한 곳에 저장하세요."
  }
}
```

---

## 역할 (Roles)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/roles` | 역할 목록 조회 | 🔒 |
| POST | `/roles` | 역할 생성 | 🔒 |
| GET | `/roles/{id}` | 역할 상세 조회 | 🔒 |
| PUT | `/roles/{id}` | 역할 수정 | 🔒 |
| DELETE | `/roles/{id}` | 역할 삭제 | 🔒 |

### 역할 생성/수정 요청 스키마

`POST /roles`, `PUT /roles/{id}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 역할 ID |
| name | String | ✅ | 역할 이름 |
| permissions | Map | ✅ | 권한 맵 (JSONB) |

```json
{
  "id": "operator",
  "name": "운영자",
  "permissions": {
    "chat:read": true,
    "chat:write": true,
    "connections:read": true,
    "connections:write": false,
    "policies:read": true,
    "admin:read": false,
    "admin:write": false
  }
}
```

---

## 모니터링 (Monitoring)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/models` | 모델 목록 조회 | 🔒 |
| GET | `/routing` | 활성 라우팅 설정 조회 | 🔒 |

---

## 인증 (Auth) [v3.0, CR-010]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| POST | `/auth/login` | JWT 로그인 (email + password) | 🔓 Public |
| POST | `/auth/logout` | 로그아웃 (토큰 무효화) | 🔒 |
| POST | `/auth/refresh` | 토큰 갱신 (refreshToken) | 🔓 Public |

> ⚠️ **X-Tenant-Id 헤더 필수**: 로그인 시 `X-Tenant-Id` 헤더로 대상 테넌트를 지정해야 함 (users 테이블이 Tenant DB에 있으므로)

### 로그인

`POST /auth/login`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| email | String | ✅ | 이메일 (@Email 검증) |
| password | String | ✅ | 비밀번호 |

**요청**:
```json
{ "email": "admin@dev.local", "password": "admin1234" }
```

**응답**:
```json
{
  "success": true,
  "data": {
    "access_token": "eyJ...",
    "refresh_token": "eyJ...",
    "token_type": "Bearer",
    "user_id": "admin-tenant_dev",
    "email": "admin@dev.local",
    "role": "super_admin"
  }
}
```

### 토큰 갱신

`POST /auth/refresh`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| refreshToken | String | ✅ | 리프레시 토큰 (**camelCase**, snake_case 아님) |

**요청**:
```json
{ "refreshToken": "eyJ..." }
```

### API Key 인증

`X-API-Key` 헤더 또는 `Authorization: ApiKey <키>` 헤더로 인증(CR-154. 둘 다 있으면 X-API-Key). JWT와 API Key 중 하나로 인증 가능.

### 관리 도구 MCP 접속 인증 [CR-150]

`/admin-mcp` 는 MCP 클라이언트(클로드 코드 등)가 워크플로우를 만들고 고치는 관리 도구 14개의 접속점이다(Streamable HTTP). 인증한 요청만 받는다(BIZ-124).

| 항목 | 규칙 |
|------|------|
| 인증 | `X-API-Key`(테넌트에 묶인 시스템 API 키) 또는 `Authorization: Bearer`(그 테넌트 로그인 토큰). 세션을 연 뒤의 요청에도 매번 싣는다 |
| 테넌트 | 인증한 키나 토큰의 테넌트. MCP 세션도 이 테넌트에 묶는다. 연결 주소의 `tenant_id` 는 같은 테넌트여야 한다 |
| 403 | 인증 없음. 테넌트 없는 키. `tenant_id` 나 세션에 묶인 테넌트가 키나 토큰의 테넌트와 다름 |
| 세션 | 세션을 묶고(initialize) 푸는(DELETE) 것은 위 검사를 통과한 요청만 한다. 거부된 요청은 세션 테넌트를 바꾸거나 지우지 못한다 |

---

### 원격 에이전트 등록 인증 [CR-156]

실행기(원격 에이전트)는 기동할 때 스스로 등록하고(`POST /agents/register`), 60초마다 상태 알림을 보내고(`POST /agents/{id}/heartbeat`), 끝날 때 등록을 해제한다(`DELETE /agents/{id}`). 세 경로 모두 인증한 요청만 받는다(BIZ-126).

| 항목 | 규칙 |
|------|------|
| 인증 | `X-API-Key` 또는 `Authorization: ApiKey`(테넌트에 묶인 시스템 API 키), 또는 `Authorization: Bearer`(로그인 토큰) |
| 테넌트 | 키의 테넌트에 등록한다. `X-Tenant-Id` 가 키의 테넌트와 달라도 키 쪽이다 |
| 403 | 인증 없음, 꺼진 키, 틀린 키 |
| 상태 알림 404 | 그 테넌트에 그런 등록 id 가 없다. 해제된 등록(DEREGISTERED)은 200 이다 |
| 실행기 재등록 | 시작 때 등록에 실패했거나 상태 알림이 404 이면 상태 알림 주기마다 다시 등록한다(tool-sdk-mcp `AgentLifecycle`) |
| 실행기 키 | 실행기마다 자기 테넌트 키 하나로 등록하고 서버 MCP(`/mcp`)에도 붙는다 |
| 요청 한도 [CR-168] | 등록(`POST /agents/register`)과 상태 알림(`POST /agents/{UUID}/heartbeat`)은 테넌트 분당 요청 한도(`subscriptions.api_rpm_limit`)에서 제외하고 응답에 `X-RateLimit-*` 머리글이 없다. 대신 연결 신호 전용 칸(Redis `rl:agent-signal:{테넌트}:{분}`)으로 테넌트마다 따로 세고, 설정값 `ratelimit.agent-signal-max-per-minute`(기본 60)을 넘으면 429, `Retry-After`, 본문 `error` 는 `Agent connection signal limit exceeded. Max {n} per minute.` 이다. 등록 해제와 목록은 테넌트 한도로 센다(BIZ-141) |

---

## 대화 히스토리 (Conversations) [v3.0, CR-010]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/conversations` | 대화 세션 목록 조회 (페이징, 검색) | 🔒 |
| GET | `/conversations/{sessionId}` | 대화 상세 (메시지 포함) | 🔒 |
| DELETE | `/conversations/{sessionId}` | 대화 삭제 (Soft Delete + Redis 정리) [v4.4, CR-046] | 🔒 |
| POST | `/conversations/purge` | 대화 일괄 완전 삭제(사용자, 사건 대화, 접두어 묶음) [v7.31, CR-204] | 🔒 관리자, API 키 |
| GET | `/conversations/{sessionId}/meta` | 세션 메타데이터 조회 [v4.0, CR-029] | 🔒 |
| PUT | `/conversations/{sessionId}/meta` | 세션 메타데이터 수정 [v4.0, CR-029] | 🔒 |

### 대화 삭제 (Soft Delete) [v4.4, CR-046]

`DELETE /api/v1/conversations/{sessionId}`

**동작**:
1. 권한 체크: `conversation_sessions.user_id`가 호출자와 일치해야 함 (불일치 시 403)
2. `UPDATE conversation_sessions SET deleted_at = NOW() WHERE session_id = ?`
3. `UPDATE conversation_messages SET deleted_at = NOW() WHERE session_id = ?` (cascade)
4. 활성 스트림 존재 시 자동 abort (CancellationRegistry 연동)
5. Redis 세션 캐시 evict
6. 모든 목록/조회 API는 `deleted_at IS NULL` 필터 적용

**응답**:
```json
{ "success": true, "data": { "session_id": "sess-001", "deleted_at": "2026-04-16T12:00:00Z" } }
```

**감사·과금 로그 (`tool_execution_log`/`usage_logs`/`audit_logs`/`traces`/`session_briefs`)는 보존**된다 (FK 미연결, 의도적). 휴지통 UI / 복구(restore) 엔드포인트 / 벌크 삭제 / 관리자 강제 삭제는 본 CR 범위 밖.

[v7.31, CR-204] 삭제 표시된 대화와 메시지는 `chat.purge.retention-days`(기본 30일)가 지나면 「대화 일괄 완전 삭제」 절의 순서로 자동 완전 삭제한다. 보존한다고 적은 `tool_execution_log`, `traces`, `session_briefs` 도 그때 대화와 함께 지워진다. `usage_logs`, `audit_logs` 만 남는다.

### 세션 메타데이터 조회 [v4.0, CR-029]

**GET /api/v1/conversations/{sessionId}/meta**

**응답**:
```json
{
  "success": true,
  "data": {
    "session_id": "sess-001",
    "scope_type": "agent",
    "runtime_kind": "sidecar",
    "workspace_ref": "/home/user/project",
    "persistent_session": true,
    "summary_version": 3,
    "context_recipe_id": "recipe-code-review",
    "app_id": "chatpilot",
    "project_id": "proj-001",
    "parent_session_id": null,
    "last_tool_chain": [
      { "tool": "claude_code", "success": true, "duration_ms": 1200 }
    ]
  }
}
```

### 세션 메타데이터 수정 [v4.0, CR-029]

`PUT /api/v1/conversations/{sessionId}/meta`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| scopeType | String | 선택 | 세션 유형 (chat, agent, workflow) |
| runtimeKind | String | 선택 | 런타임 종류 (direct, sidecar, mcp) |
| workspaceRef | String | 선택 | 작업 디렉토리 경로 |
| persistentSession | Boolean | 선택 | 영속 세션 여부 |
| contextRecipeId | String | 선택 | 컨텍스트 레시피 ID |
| appId | String | 선택 | 도메인 앱 ID |
| projectId | String | 선택 | 프로젝트 ID |
| parentSessionId | String | 선택 | 부모 세션 ID |

---

## 캐시 관리 (Cache) [v3.2, CR-012]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/cache/stats` | 캐시 히트율/크기/항목 수 통계 | 🔒 |
| DELETE | `/cache` | 전체 캐시 무효화 | 🔒 |
| DELETE | `/cache/{hash}` | 특정 캐시 항목 무효화 | 🔒 |

### 캐시 통계

**GET /api/v1/cache/stats**

**응답**:
```json
{
  "success": true,
  "data": {
    "total_entries": 1250,
    "hit_count": 8420,
    "miss_count": 3180,
    "hit_rate": 0.726,
    "total_tokens_saved": 524000,
    "estimated_cost_saved_usd": 1.57
  }
}
```

---

## 메모리 관리 (Memory) [v3.2, CR-012]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/memories` | 메모리 조회 (session_id, layer 필터) | 🔒 |
| POST | `/memories` | 메모리 항목 추가 | 🔒 |
| DELETE | `/memories/{id}` | 메모리 항목 삭제 | 🔒 |
| DELETE | `/memories` | 세션 메모리 전체 삭제 (query: session_id) | 🔒 |
| GET | `/memories/profile` | 사용자 프로필 메모리 조회 (query: user_id) | 🔒 |

### 메모리 조회

**GET /api/v1/memories?session_id=xxx&layer=SHORT_TERM**

**응답**:
```json
{
  "success": true,
  "data": [
    {
      "id": "uuid",
      "session_id": "sess-001",
      "memory_type": "SHORT_TERM",
      "content": "사용자가 Python 코드 리뷰를 요청함",
      "created_at": "2026-03-29T10:00:00Z"
    }
  ]
}
```

### 메모리 추가

`POST /api/v1/memories`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| sessionId | String | 선택 | 세션 ID |
| userId | String | 선택 | 사용자 ID |
| layer | String | 선택 | 메모리 계층 (SYSTEM_RULES, LONG_TERM, SHORT_TERM, USER_PROFILE) |
| content | String | 선택 | 메모리 내용 |

**요청**:
```json
{
  "sessionId": "sess-001",
  "userId": "user-001",
  "layer": "LONG_TERM",
  "content": "선호 언어: Python, 코드 스타일: PEP 8 준수"
}
```

---

## 플랫폼 관리 (Platform - Super Admin)

### 테넌트 관리

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/platform/tenants` | 테넌트 목록 조회 (status 필터) | 🔒 Super Admin |
| POST | `/platform/tenants` | 테넌트 생성 (자동 프로비저닝) | 🔒 Super Admin |
| GET | `/platform/tenants/{id}` | 테넌트 상세 조회 (구독+사용량 포함) | 🔒 Super Admin |
| PUT | `/platform/tenants/{id}` | 테넌트 수정 | 🔒 Super Admin |
| POST | `/platform/tenants/{id}/suspend` | 테넌트 일시정지 | 🔒 Super Admin |
| POST | `/platform/tenants/{id}/activate` | 테넌트 재활성화. 순서와 실패 처리는 `/app-tenants/{id}/activate` 와 같다(BIZ-323, CR-250) | 🔒 Super Admin |
| DELETE | `/platform/tenants/{id}` | 테넌트 삭제 (디프로비저닝) | 🔒 Super Admin |
| GET | `/platform/subscriptions` | 구독 목록 조회 | 🔒 Super Admin |
| PUT | `/platform/subscriptions/{tenantId}` | 구독 수정 (쿼터 변경) | 🔒 Super Admin |
| GET | `/platform/plans` | 플랜 목록과 플랜별 분당 요청 한도, 채팅 분당 요청 한도 [CR-191, CR-205] | 🔒 Super Admin |
| GET | `/platform/usage` | 플랫폼 사용량 대시보드 | 🔒 Super Admin |

- [v7.54, CR-254] 테넌트와 App 을 싣는 응답(이 절, App 관리, App Admin 셀프서비스)에는 `dbUsername`, `dbPasswordEncrypted` 가 없다(BIZ-372). `id`, `name`, `status`, `dbHost`, `dbPort`, `dbName`, `appId`, `domainApp`, `adminEmail`, `createdAt`, `updatedAt` 은 그대로다

#### 테넌트 생성 요청 스키마

`POST /platform/tenants`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| tenantId | String | ✅ | 테넌트 ID |
| appId | String | 선택 | 소속 App ID (3계층 구조 시) |
| name | String | ✅ | 테넌트 이름 |
| adminEmail | String | ✅ | 관리자 이메일 |
| initialAdminPassword | String | ✅ | 초기 관리자 비밀번호 |
| plan | String | 선택 | 구독 플랜. 운영 설정 `plan.codes` 의 이름. 없으면 `plan.default` [CR-191] |

```json
{
  "tenantId": "my-tenant",
  "name": "My Tenant",
  "adminEmail": "admin@test.local",
  "initialAdminPassword": "secure1234",
  "plan": "starter"
}
```

- 구독의 분당 요청 한도는 그 플랜의 `plan.<플랜>.api-rpm-limit` 로 넣는다(BIZ-153) [CR-191]
- 목록에 없는 플랜이면 400, 본문 `error` 는 `plan must be one of: free, starter, pro, enterprise` 다(목록은 그때의 설정). 테넌트 행과 DB 를 만들기 전에 거절한다
- 앱 관리자의 테넌트 셀프서비스 생성(`POST /apps/{appId}/tenants`)도 같다

#### 구독 수정 요청 스키마

`PUT /platform/subscriptions/{tenantId}`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| plan | String | 선택 | 구독 플랜. 운영 설정 `plan.codes` 의 이름. 다른 플랜으로 바꾸면 `apiRpmLimit` 도 그 플랜의 기본 한도로 바뀐다 [CR-191]. `chatRpmLimit` 도 같다 [CR-205] |
| llmMonthlyTokenQuota | Long | 선택 | 월 토큰 쿼터 |
| maxConnections | Integer | 선택 | 최대 연결 수 |
| maxKnowledgeSources | Integer | 선택 | 최대 지식소스 수 |
| maxWorkflows | Integer | 선택 | 최대 워크플로우 수 |
| storageGb | Integer | 선택 | 스토리지 (GB) |
| apiRpmLimit | Integer | 선택 | 분당 요청 한도. 0 은 무제한. 보내지 않으면 그대로 둔다 [CR-169]. 플랜과 같이 보내면 이 값을 쓴다 [CR-191] |
| chatRpmLimit | Integer | 선택 | 채팅 분당 요청 한도(위젯 토큰 요청의 칸). 0 은 무제한. 보내지 않으면 그대로 둔다. 플랜과 같이 보내면 이 값을 쓴다. 검사와 거절은 `apiRpmLimit` 과 같고 문구는 `chatRpmLimit must be an integer of 0 or greater.` 다(BIZ-298) [CR-205] |

- `apiRpmLimit` 이 음수, 소수, 정수 범위 밖이면 400, 본문 `error` 는 `apiRpmLimit must be an integer of 0 or greater.` 이다. 숫자가 아니면 요청 본문 해석 오류로 400 이다. 어느 경우든 같이 보낸 값도 저장하지 않는다(BIZ-142)
- 재기동 없이 다음 요청부터 적용된다. 그 분에 이미 센 수는 그대로다(BIZ-142)
- 구독 목록과 수정 응답의 칸 이름은 `tenantId`, `plan`, `llmMonthlyTokenQuota`, `maxConnections`, `maxKnowledgeSources`, `maxWorkflows`, `storageGb`, `maxUsers`, `connectionManagementMode`, `apiRpmLimit`, `chatRpmLimit` [CR-205], `validFrom`, `validUntil`, `createdAt`, `updatedAt` 이다
- 플랜을 보냈을 때(BIZ-153) [CR-191]: 다른 플랜이고 `apiRpmLimit` 이 없으면 새 플랜의 기본 한도를 넣는다. 같은 플랜이면 한도는 그대로다. 목록에 없는 플랜은 400(본문 `error` 는 생성과 같다)이고 같이 보낸 값도 저장하지 않는다

#### 플랜 목록 응답 [CR-191, CR-205]

`GET /platform/plans`

```json
{
  "success": true,
  "data": {
    "defaultPlan": "free",
    "plans": [
      {"code": "free", "apiRpmLimit": 60, "chatRpmLimit": 60},
      {"code": "starter", "apiRpmLimit": 300, "chatRpmLimit": 300},
      {"code": "pro", "apiRpmLimit": 1000, "chatRpmLimit": 1000},
      {"code": "enterprise", "apiRpmLimit": 0, "chatRpmLimit": 0}
    ]
  }
}
```

- 순서는 `plan.codes` 에 적힌 순서다. 값은 운영 설정에서 읽는다(5분 캐시, 설정 저장 때 그 키는 바로 비운다)
- 운영 설정 저장(`PUT /platform/settings`)은 `plan.*` 를 요청 전체로 먼저 검사하고 하나라도 틀리면 아무것도 저장하지 않는다. 400 이 되는 값: 한도가 0 이상의 정수가 아님, `plan.codes` 가 비었거나 한도 키가 없는 이름이 있음, `plan.default` 가 목록에 없음

### App 관리 [v3.0, CR-014]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/platform/apps` | App 목록 조회 (status 필터) | 🔒 Super Admin |
| POST | `/platform/apps` | App 생성 (자동 프로비저닝) | 🔒 Super Admin |
| GET | `/platform/apps/{appId}` | App 상세 조회 | 🔒 Super Admin |
| PUT | `/platform/apps/{appId}` | App 수정 | 🔒 Super Admin |
| POST | `/platform/apps/{appId}/suspend` | App 일시정지 (하위 테넌트 전체) | 🔒 Super Admin |
| POST | `/platform/apps/{appId}/activate` | App 활성화. App DB 에 연결한 뒤 `active` 로 저장하고, 연결하지 못하면 500 이고 상태는 그대로다(CR-250) | 🔒 Super Admin |
| DELETE | `/platform/apps/{appId}` | App 삭제 (DB 포함) | 🔒 Super Admin |
| GET | `/platform/apps/{appId}/tenants` | App 하위 테넌트 목록 | 🔒 Super Admin |

#### App 생성 요청 스키마

`POST /platform/apps`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| appId | String | ✅ | App ID |
| name | String | ✅ | App 이름 |
| description | String | 선택 | 설명 |
| ownerEmail | String | ✅ | 소유자 이메일 |
| ownerPassword | String | ✅ | 소유자 비밀번호 |
| maxTenants | Integer | 선택 | 최대 테넌트 수 |

### App Admin 셀프서비스 API [v3.0, CR-014]

- [v7.41, CR-220] 앱 관리자(app_admins) 로그인이 없어 App Admin 토큰이 만들어지지 않는다. 7개 모두 플랫폼 최고 관리자만 부르고, 회사 사용자 토큰과 회사 API 키는 403 이다(BIZ-326). 소비앱 서버가 자기 회사를 다루는 길은 회사 준비 창구(CR-217)다
- [v7.41, CR-220] 이 창구와 플랫폼 창구(`/platform/**`)의 access 토큰은 주체 번호로 찾은 활성 플랫폼 관리자 행의 역할로 인증한다. 토큰의 역할 글자는 보지 않는다(BIZ-327)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/apps/{appId}/tenants` | App 하위 테넌트 목록 | 🔒 Super Admin |
| POST | `/apps/{appId}/tenants` | 테넌트 셀프서비스 생성 | 🔒 Super Admin |
| GET | `/apps/{appId}/tenants/{tenantId}` | 테넌트 상세 | 🔒 Super Admin |
| PUT | `/apps/{appId}/tenants/{tenantId}` | 테넌트 수정 | 🔒 Super Admin |
| POST | `/apps/{appId}/tenants/{tenantId}/suspend` | 테넌트 정지 | 🔒 Super Admin |
| POST | `/apps/{appId}/tenants/{tenantId}/activate` | 테넌트 활성화. 순서와 실패 처리는 `/app-tenants/{id}/activate` 와 같다(BIZ-323, CR-250) | 🔒 Super Admin |
| DELETE | `/apps/{appId}/tenants/{tenantId}` | 테넌트 삭제 | 🔒 Super Admin |

### 에이전트 계정 풀 [v3.0, CR-015]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/platform/agent-accounts` | 전체 계정 + 풀 상태 조회 | 🔒 Super Admin |
| POST | `/platform/agent-accounts` | 계정 등록 | 🔒 Super Admin |
| GET | `/platform/agent-accounts/{id}` | 계정 상세 조회 | 🔒 Super Admin |
| PUT | `/platform/agent-accounts/{id}` | 계정 수정 | 🔒 Super Admin |
| DELETE | `/platform/agent-accounts/{id}` | 계정 삭제 | 🔒 Super Admin |
| POST | `/platform/agent-accounts/{id}/test` | 사이드카 연결 테스트 | 🔒 Super Admin |
| POST | `/platform/agent-accounts/{id}/upload-token` | OAuth 토큰 업로드 | 🔒 Super Admin |
| POST | `/platform/agent-accounts/{id}/extract-token` | OAuth 토큰 추출 (사이드카) | 🔒 Super Admin |
| POST | `/platform/agent-accounts/{id}/deploy-token` | OAuth 토큰 배포 (사이드카) | 🔒 Super Admin |
| GET | `/platform/agent-accounts/{id}/token` | 인증 토큰 조회 | 🔒 Super Admin |
| POST | `/platform/agent-accounts/{id}/save-token` | 인증 토큰 저장 | 🔒 Super Admin |
| POST | `/platform/agent-accounts/{id}/reset-circuit` | 서킷 브레이커 리셋 | 🔒 Super Admin |
| GET | `/platform/agent-accounts/assignments` | 할당 목록 조회 | 🔒 Super Admin |
| POST | `/platform/agent-accounts/assignments` | 할당 생성 | 🔒 Super Admin |
| DELETE | `/platform/agent-accounts/assignments/{id}` | 할당 삭제 | 🔒 Super Admin |

### 평가 API

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/evaluations/status` | Evaluation MCP 가용 상태 | 🔒 |
| POST | `/evaluations/rag` | RAG 품질 평가 | 🔒 |
| POST | `/evaluations/llm-output` | LLM 출력 평가 | 🔒 |
| POST | `/evaluations/prompt-comparison` | 프롬프트 A/B 비교 | 🔒 |
| POST | `/evaluations/rag-quality` | RAGAS 배치 평가 실행 (v3.0 CR-011) | 🔒 |
| GET | `/evaluations/rag-quality/{id}` | RAGAS 평가 결과 조회 | 🔒 |
| GET | `/evaluations/rag-quality` | 지식소스별 평가 이력 조회 (query: sourceId) | 🔒 |

### 기타 API

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/extensions` | 로드된 Extension 목록 | 🔒 |

---

## Python MCP Server API (v2.0, CR-002)

> MCP 프로토콜 기반 도구(Tool) 정의. Spring MCP Client에서 직접 호출 (LLM 경유 불필요).
> Transport: stdio 또는 SSE (Docker 내부 통신)

### MCP Server 1: RAG Pipeline

| Tool 이름 | 설명 | 관련 기능ID |
|-----------|------|------------|
| `ingest_document` | 문서 파싱(Unstructured) → 시맨틱 청킹 → 임베딩 → pgvector 저장. `document_id` 가 있으면 그 문서의 임베딩만, 없으면 지식소스 전체를 바꾼다 (CR-170). 한 번에 한 건만 돌고, 차례가 오지 않거나 같은 문서가 돌고 있으면 `success` false, `busy` true, `retry_after_seconds` 를 돌려준다 (CR-248) | PRD-052, PY-001, PY-002 |
| `search_hybrid` | 하이브리드 검색(BM25 + 벡터) + 리랭킹. 결과에 `document_id`, `vector_score` 를 싣는다 (CR-170) | PRD-053, PY-003, PY-004 |
| `embed_texts` | 텍스트 배열을 임베딩 벡터로 변환 | PY-002 |
| `chunk_document` | 문서를 시맨틱 청크로 분할 (인제스션 미수행) | PY-001 |
| `rerank_results` | 검색 결과를 cross-encoder로 리랭킹 | PY-003 |
| `transform_query` | 쿼리 변환 (HyDE, Multi-Query) | PY-005 |
| `finetune_embeddings` | 도메인 특화 임베딩 파인튜닝 | PY-012 |
| `parse_document` | 문서 파싱 (PDF/DOCX/PPTX 등, v3.0 CR-009) | PY-013 |
| `self_rag_search` | Self-RAG 자동 개선 루프 (v3.0 CR-009) | PY-014 |
| `compress_context` | 컨텍스트 압축 (v3.0 CR-009) | PY-015 |
| `embed_multimodal` | 멀티모달 임베딩 CLIP (v3.0 CR-009) | PY-016 |
| `scrape_url` | 웹 스크래핑 강화 (v3.0 CR-009) | PY-017 |

### MCP Server 2: Evaluation

| Tool 이름 | 설명 | 관련 기능ID |
|-----------|------|------------|
| `evaluate_rag` | RAG 응답 품질 평가 (faithfulness, relevancy, context precision/recall) | PY-006 |
| `evaluate_llm_output` | LLM 출력 평가 (hallucination, toxicity, bias) | PY-007 |
| `compare_prompts` | 프롬프트 A/B 비교 회귀 테스트 | PY-008 |
| `generate_benchmark` | RAG 벤치마크 Q&A 자동 생성 (v3.0 CR-009) | PY-020 |
| `detect_embedding_drift` | 임베딩 드리프트 감지 (v3.0 CR-009) | PY-021 |

### MCP Server 3: Safety

| Tool 이름 | 설명 | 관련 기능ID |
|-----------|------|------------|
| `detect_pii` | PII 탐지 (한국어 포함 다국어) | PY-009 |
| `mask_pii` | PII 마스킹 처리 | PY-009 |
| `validate_output` | 출력 안전성/포맷 가드레일 검증 | PY-010 |

Safety MCP Server에 PY-018(한국어 NER 강화)은 기존 `detect_pii` / `mask_pii` 도구에 엔티티 타입 확장으로 반영 (별도 도구 불필요).
PY-019(독성 분류 강화)는 기존 `validate_output` 도구 내부 로직 고도화로 반영.

### MCP Server 4: Agent

| Tool 이름 | 설명 | 관련 기능ID |
|-----------|------|------------|
| `run_reasoning_chain` | 고급 추론 체인 실행 (reflection, plan_and_execute) | PY-011 |

---

## ClaudeCodeTool (v2.3, CR-011)

### ClaudeCodeTool API 확장 [CR-011]

#### 에러 패턴 관리 (Master DB, Platform 전용)

**GET /api/v1/platform/claude-code/error-patterns**
- 설명: 에러 패턴 목록 조회
- 응답: `[{id, pattern, error_type, action, priority, created_at}]`

**POST /api/v1/platform/claude-code/error-patterns**
- 설명: 에러 패턴 등록
- 요청: `{pattern, error_type, action, priority}`
- 응답: `{id, pattern, error_type, action, priority}`

**DELETE /api/v1/platform/claude-code/error-patterns/{id}**
- 설명: 에러 패턴 삭제

#### 서킷 브레이커 상태 조회

**GET /api/v1/platform/claude-code/circuit-status**
- 설명: 서킷 브레이커 현재 상태 조회
- 응답: `{state, consecutive_failures, last_failure_at, last_success_at, open_until}`

**POST /api/v1/platform/claude-code/circuit-reset**
- 설명: 서킷 브레이커 수동 리셋 (OPEN → CLOSED)

### 플랫폼 설정 관리 [CR-040]

**GET /api/v1/platform/settings**
- 설명: 런타임 설정 전체 조회 (카테고리별 그룹핑)
- 쿼리 파라미터: `category` (선택, orchestrator/session/compaction)
- 응답: `{"orchestrator": [{"key": "...", "value": "...", "description": "...", "default_value": "..."}], "session": [...], "compaction": [...]}`

**PUT /api/v1/platform/settings**
- 설명: 런타임 설정 수정 (단건/다건)
- 요청: `{"settings": [{"key": "orchestrator.max-tool-iterations", "value": "50"}]}`
- 응답: `{"updated": 1, "settings": [...]}`
- 제약: 값 유효성 검증 (숫자 범위, 퍼센트 0~100). 변경 시 감사 로그 + 캐시 무효화.

---

## FlowGuard Agent 범용 도구 프로토콜 (CR-017)

> FlowGuard Agent(flowguard-agent.jar)의 WebSocket ASSIGN_TASK 프로토콜 확장.
> Playwright(기존)에 더해 범용 도구를 `taskType="tool"`로 호출한다.

### 설정 파일 (agent-config.json)

```json
{
  "allowedPaths": ["~/Documents", "~/projects"],
  "allowedCommands": ["npm", "npx", "gradle", "./gradlew", "mvn", "python", "docker"],
  "shellTimeout": 120,
  "claudeTimeout": 300,
  "claudeConfigDir": "~/.claude"
}
```

### WebSocket 프로토콜 확장

기존 ASSIGN_TASK에 `taskType` 필드 추가:

**Playwright 작업 (기존, 호환 유지)**
```json
{
  "type": "ASSIGN_TASK",
  "taskId": "task-001",
  "payload": {
    "taskType": "playwright",
    "stepSnapshot": { "action": { "url": "...", "steps": [...] } },
    "timeout": 60000
  }
}
```

**범용 도구 작업 (신규)**
```json
{
  "type": "ASSIGN_TASK",
  "taskId": "task-002",
  "payload": {
    "taskType": "tool",
    "toolName": "claude_execute",
    "toolParams": {
      "project_path": "/home/user/projects/my-app",
      "prompt": "이 프로젝트의 아키텍처를 분석해줘"
    }
  }
}
```

### 도구 목록

| 도구 | 설명 | 주요 파라미터 |
|------|------|-------------|
| `claude_execute` | Claude CLI 실행 | project_path, prompt, config_dir, model, max_turns |
| `file_read` | 파일 읽기 | path, offset, limit |
| `file_write` | 파일 쓰기 | path, content |
| `file_list` | 디렉토리 목록 | path, pattern, max_results |
| `file_search` | 파일 내용 검색 | path, pattern, glob, max_results |
| `docker_ps` | 컨테이너 목록 | all, filter |
| `docker_logs` | 컨테이너 로그 | container, tail, since |
| `docker_exec` | 컨테이너 명령 | container, command |
| `git_status` | Git 상태 | repo_path |
| `git_diff` | Git diff | repo_path, ref, path |
| `git_log` | Git 이력 | repo_path, count, path |
| `shell_exec` | 셸 명령 (화이트리스트) | command, args, cwd |

### 응답 형식 (TASK_RESULT)

```json
{
  "type": "TASK_RESULT",
  "agentId": "agent-001",
  "taskId": "task-002",
  "payload": {
    "stdout": "...",
    "stderr": "...",
    "exit_code": 0
  }
}
```

에러 시:
```json
{
  "payload": {
    "error": "PathNotAllowedException",
    "message": "허용되지 않은 경로: /etc/passwd"
  }
}
```

---

## 문서 생성 (Documents) [v3.6, CR-018/019]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| POST | `/documents/generate` | LLM 기반 문서 생성 (파일 다운로드) | 🔒 |
| POST | `/documents/generate-json` | LLM 기반 문서 생성 (JSON 응답) | 🔒 |
| GET | `/documents/formats` | 지원 출력 형식 목록 조회 | 🔒 |
| POST | `/documents/templates` | 문서 템플릿 저장 | 🔒 |
| GET | `/documents/templates` | 템플릿 목록 조회 | 🔒 |
| GET | `/documents/templates/{templateId}` | 템플릿 상세 조회 | 🔒 |
| DELETE | `/documents/templates/{templateId}` | 템플릿 삭제 | 🔒 |
| POST | `/documents/templates/{templateId}/render` | 템플릿 렌더링 (파일 다운로드) | 🔒 |
| POST | `/documents/templates/{templateId}/render-json` | 템플릿 렌더링 (JSON 응답) | 🔒 |
| POST | `/documents/templates/upload` | 템플릿 파일 업로드 | 🔒 |
| POST | `/documents/schema/generate` | 스키마 기반 문서 생성 (파일 다운로드) | 🔒 |
| POST | `/documents/schema/generate-json` | 스키마 기반 문서 생성 (JSON 응답) | 🔒 |
| POST | `/documents/schema/validate` | 문서 스키마 유효성 검증 | 🔒 |
| GET | `/documents/themes` | 문서 테마 목록 조회 | 🔒 |

### 문서 생성 요청

`POST /documents/generate-json`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| prompt | String | ✅ | 생성 지시 프롬프트 |
| format | String | ✅ | 출력 형식 (pdf, docx, md, html) |
| model | String | 선택 | LLM 모델 |
| templateId | String | 선택 | 템플릿 ID (지정 시 템플릿 기반 생성) |
| variables | Map | 선택 | 템플릿 변수 값 |

### 템플릿 저장 요청

`POST /documents/templates`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 템플릿 ID |
| name | String | ✅ | 템플릿명 |
| description | String | 선택 | 설명 |
| format | String | ✅ | 출력 형식 (pdf/docx/md/html) |
| templateType | String | ✅ | 타입 (code/file) |
| codeTemplate | String | 선택 | 코드 기반 템플릿 내용 |
| variables | List\<Map\> | ✅ | 변수 정의 [{name, type, required, default}] |
| tags | List\<String\> | 선택 | 태그 |

---

## 프로젝트 (Projects) [v3.6, CR-021]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/projects` | 프로젝트 목록 조회 | 🔒 |
| POST | `/projects` | 프로젝트 생성 | 🔒 |
| GET | `/projects/{id}` | 프로젝트 상세 조회 (멤버 + 리소스 포함) | 🔒 |
| PUT | `/projects/{id}` | 프로젝트 수정 | 🔒 |
| DELETE | `/projects/{id}` | 프로젝트 삭제 | 🔒 |
| GET | `/projects/{id}/members` | 멤버 목록 조회 | 🔒 |
| POST | `/projects/{id}/members` | 멤버 추가 | 🔒 |
| PUT | `/projects/{id}/members/{userId}` | 멤버 역할 변경 | 🔒 |
| DELETE | `/projects/{id}/members/{userId}` | 멤버 제거 | 🔒 |
| GET | `/projects/{id}/resources` | 리소스 할당 목록 조회 | 🔒 |
| POST | `/projects/{id}/resources` | 리소스 할당 | 🔒 |
| DELETE | `/projects/{id}/resources/{resourceType}/{resourceId}` | 리소스 해제 | 🔒 |

### 프로젝트 생성 요청

`POST /projects`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| id | String | ✅ | 프로젝트 ID |
| name | String | ✅ | 프로젝트명 |
| description | String | 선택 | 설명 |

### 멤버 추가 요청

`POST /projects/{id}/members`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| userId | String | ✅ | 사용자 ID |
| role | String | ✅ | 역할 (owner/admin/member/viewer) |

### 리소스 할당 요청

`POST /projects/{id}/resources`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| resourceType | String | ✅ | 리소스 유형 (workflow/knowledge_source/prompt/schema) |
| resourceId | String | ✅ | 리소스 ID |

---

## 가이드 (Guides)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/guides` | 가이드 목록 조회 | 🔒 |
| GET | `/guides/{slug}` | 가이드 상세 조회 (슬러그별) | 🔒 |

---

## 음성 (Speech) [v3.0, CR-011]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| POST | `/speech/tts` | Text-to-Speech 변환 | 🔒 |
| POST | `/speech/tts/stream` | Text-to-Speech 변환, 소리를 만드는 대로 보냄 [CR-259] | 🔒 |
| POST | `/speech/stt` | Speech-to-Text 변환 | 🔒 |
| GET | `/speech/voices` | 음성 합성 목소리 목록 [CR-165] | 🔒 |
| GET, POST | `/pronunciations` | 발음 목록 조회, 발음 추가 [CR-261] | 🔒 관리자 |
| PUT, DELETE | `/pronunciations/{id}` | 발음 편집, 발음 삭제 [CR-261] | 🔒 관리자 |

### POST `/speech/tts` 🔒 [PRD-357, PRD-358, v7.2, CR-165]

**Request Body**:

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| text | String | ✅ | 읽을 글. 비면 400 |
| voice | String | 선택 | 목소리 목록의 `id` 면 목록 길, 그 밖의 값(`nova` 등)이나 빈 값이면 OpenAI 길 |
| model | String | 선택 | OpenAI 로 보낼 때의 모델. 없으면 `tts-1` |
| speed | Number | 선택 | 기본 1.0. 목록 길은 `tts.speed-min` ~ `tts.speed-max`(기본 0.5 ~ 2.0) |

```json
{ "text": "주간 회의는 2026-10-31 14:00 입니다.", "voice": "ko-female-01", "model": "tts-1-hd", "speed": 1.0 }
```

**동작**:
- 목록 길: 발음 사전에 등록한 표기를 발음으로 바꾸고(BIZ-396) 글의 날짜·시각을 읽는 말로 바꾼다(BIZ-137). `tts.provider=local` 이면 테넌트의 `tts_local` 연결로 맥 엔진에 보내고, 실패하면 `tts.fallback-to-openai=true` 일 때 그 목소리의 `openai_voice` 로 OpenAI 에 보낸다(BIZ-136)
- OpenAI 길: 지금처럼 테넌트의 OpenAI 연결로 보낸다. 글을 바꾸지 않는다

**응답**: 200 `audio/mpeg` 본문, 머리글 `X-Aimbase-TTS-Engine: local | openai`

| 상태 | 뜻 |
|------|------|
| 400 | 빈 글, 목록 길 speed 범위 밖 |
| 503 | 맥 엔진 실패에 OpenAI 전환 꺼짐, 또는 쓸 수 있는 OpenAI 연결이 없다 |
| 그 밖 | OpenAI 가 돌려준 상태와 본문 그대로 |

### POST `/speech/tts/stream` 🔒 [PRD-711, v7.57, CR-259]

요청 본문, 목소리 고르기, 글 바꾸기는 `/speech/tts` 와 같다. `Accept` 는 보지 않는다.

**응답**: 200, `Content-Type: audio/pcm;rate=24000;channels=1`(BIZ-385), `X-Aimbase-TTS-Engine: local | openai`, `X-Accel-Buffering: no`, `Cache-Control: no-store`. 본문은 나뉘어 오는 PCM 이고 조각 경계가 표본 중간일 수 있다.

- 첫 소리가 온 뒤에 200 을 보낸다. 그 전의 실패는 `/speech/tts` 와 같은 상태로 답한다
- 200 뒤의 실패(엔진 끊김, `tts.stream-stall-seconds` 초과)는 본문을 끝맺지 않고 연결을 끊는다(BIZ-386)
- 받는 쪽이 끊으면 엔진 연결도 끊는다(BIZ-387)

맥 음성 엔진 `POST /synthesize/stream` [PRD-710]: 본문 `{text, voice, speed}`, 머리글 `X-Api-Key`. 응답 형식은 위와 같다. 400, 401, 404 는 `/synthesize` 와 같고, 첫 소리 전 실패는 500 이다.

### `/pronunciations` 🔒 [PRD-717, PRD-718, v7.59, CR-261]

테넌트 관리자와 플랫폼 관리자만 부른다. 바꾼 것은 다음 합성부터 적용한다.

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| term | String | ✅ | 표기. 앞뒤 공백을 뺀 뒤 50자까지 |
| spoken | String | ✅ | 발음. 앞뒤 공백을 뺀 뒤 100자까지 |

```json
{ "term": "3PL", "spoken": "쓰리피엘" }
```

**응답**: 목록 200, 추가 201, 편집 200, 삭제 204(본문 없음). 항목은 `id`, `term`, `spoken`, `created_at`, `updated_at`

| 상태 | error | 뜻 |
|------|------|------|
| 400 | `pronunciation_invalid` | 표기나 발음이 비었거나 길이를 넘었다 |
| 403 | - | 관리자가 아니다 |
| 404 | `pronunciation_not_found` | 없는 id |
| 409 | `pronunciation_duplicate` | 이미 있는 표기. 대문자와 소문자만 다른 것도 같다 |

### GET `/speech/voices` 🔒 [PRD-359, v7.2, CR-165]

**설명**: 플랫폼 설정 `tts.voices` 의 목소리 목록과 speed 범위. 맥 엔진이 꺼져 있어도 나온다. `openai_voice` 는 싣지 않는다.

**Response**:
```json
{
  "success": true,
  "data": {
    "voices": [
      { "id": "ko-female-01", "name": "밝은 비서", "description": "20대 여성, 밝고 친근한 말투", "default": true }
    ],
    "speed": { "min": 0.5, "max": 2.0, "default": 1.0 }
  }
}
```

설정이 JSON 으로 읽히지 않으면 `voices` 는 빈 배열이다. 첫 목소리 이름은 CR-165 7절 질의 5 로 정한다.
| POST | `/speech/tts-jobs` | 같은 목소리 음성 생성 작업 맡기기 (CR-166) | 🔒 |
| GET | `/speech/tts-jobs/{job_id}` | 음성 생성 작업 조회 (CR-166) | 🔒 |

---

## 도구 (Tools) [v4.0, CR-029 확장]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/tools` | 등록된 도구 목록 조회 (MCP + Built-in, contract 포함, capability 필터) | 🔒 |
| GET | `/tools/{toolName}/contract` | 도구 계약(입출력 스키마, 부수효과 선언) 조회 | 🔒 |
| POST | `/tools/{toolName}/execute` | 도구 직접 실행 | 🔒 |
| POST | `/tools/{toolName}/validate` | 도구 입력 유효성 검증 (dry-run) | 🔒 |

### 도구 목록 조회 [v4.0, CR-029]

**GET /api/v1/tools?capability=file_write&runtime_kind=sidecar**

**쿼리 파라미터**:

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| capability | String | 선택 | 기능 필터 (file_read, file_write, code_exec 등) |
| runtime_kind | String | 선택 | 런타임 필터 (direct, sidecar, mcp) |
| include_contract | Boolean | 선택 | contract 포함 여부 (기본 false) |

### 도구 계약 조회 [v4.0, CR-029]

**GET /api/v1/tools/{toolName}/contract**

**응답**:
```json
{
  "success": true,
  "data": {
    "tool_name": "claude_code",
    "input_schema": { "type": "object", "properties": { "command": { "type": "string" } } },
    "output_schema": { "type": "object", "properties": { "result": { "type": "string" } } },
    "side_effects": ["file_write", "process_exec"],
    "requires_approval": true,
    "timeout_ms": 300000
  }
}
```

### 도구 실행 [v4.0, CR-029]

`POST /api/v1/tools/{toolName}/execute`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| input | Map | ✅ | 도구 입력 파라미터 |
| sessionId | String | 선택 | 세션 ID (실행 이력 연결) |
| dryRun | Boolean | 선택 | true이면 실행하지 않고 계획만 반환 |

### 도구 유효성 검증 [v4.0, CR-029]

`POST /api/v1/tools/{toolName}/validate`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| input | Map | ✅ | 검증할 입력 파라미터 |

**응답**:
```json
{
  "success": true,
  "data": {
    "valid": true,
    "errors": [],
    "warnings": ["input.path is relative — consider using absolute path"]
  }
}
```

---

## 플랫폼 API 키 (Platform API Keys) [v3.5, CR-025]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/platform/api-keys` | API 키 목록 조회 | 🔒 Super Admin |
| POST | `/platform/api-keys` | API 키 생성 | 🔒 Super Admin |
| DELETE | `/platform/api-keys/{id}` | API 키 폐기 | 🔒 Super Admin |
| POST | `/platform/api-keys/{id}/regenerate` | API 키 재생성 | 🔒 Super Admin |

### API 키 생성 요청

`POST /platform/api-keys`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| name | String | ✅ | 키 이름 |
| tenantId | String | 선택 | 테넌트 ID (테넌트 한정 키) |
| domainApp | String | ✅ | 도메인 앱 구분 |
| scope | Map | 선택 | 권한 범위 |
| expiresAt | String | 선택 | 만료일시 (ISO 8601) |

---

## 도구 실행 이력 (Tool Executions) [v4.0, CR-029]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/tool-executions` | 도구 실행 이력 조회 (필터링, 페이징) | 🔒 |
| GET | `/tool-executions/{id}` | 도구 실행 이력 상세 조회 | 🔒 |

### 도구 실행 이력 조회 [v4.0, CR-029]

**GET /api/v1/tool-executions?session_id=sess-001&tool_name=claude_code**

**쿼리 파라미터**:

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| session_id | String | 선택 | 세션 ID 필터 |
| workflow_run_id | String | 선택 | 워크플로우 실행 ID 필터 |
| tool_name | String | 선택 | 도구 이름 필터 |
| success | Boolean | 선택 | 성공/실패 필터 |
| page | Integer | 선택 | 페이지 번호 (기본 0) |
| size | Integer | 선택 | 페이지 크기 (기본 20) |

**응답**:
```json
{
  "success": true,
  "data": [
    {
      "id": "uuid",
      "session_id": "sess-001",
      "tool_name": "claude_code",
      "input_summary": "git status 실행",
      "output_summary": "3 files changed",
      "success": true,
      "duration_ms": 850,
      "runtime_kind": "sidecar",
      "created_at": "2026-04-06T10:00:00Z"
    }
  ],
  "pagination": { "page": 0, "size": 20, "totalElements": 45, "totalPages": 3 }
}
```

### 도구 실행 이력 상세 [v4.0, CR-029]

**GET /api/v1/tool-executions/{id}**

**응답**:
```json
{
  "success": true,
  "data": {
    "id": "uuid",
    "session_id": "sess-001",
    "workflow_run_id": null,
    "step_id": null,
    "turn_number": 3,
    "sequence_in_turn": 1,
    "tool_id": "builtin-claude-code",
    "tool_name": "claude_code",
    "input_summary": "git status 실행",
    "input_full": { "command": "git status" },
    "output_summary": "3 files changed",
    "output_full": "On branch dev\n...",
    "success": true,
    "duration_ms": 850,
    "artifacts": [],
    "side_effects": [{ "type": "file_read", "path": ".git/HEAD" }],
    "context_snapshot": { "model": "claude-sonnet-5-5", "turn": 3 },
    "runtime_kind": "sidecar",
    "created_at": "2026-04-06T10:00:00Z"
  }
}
```

---

## Context Recipe [v4.0, CR-029]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/context-recipes` | 컨텍스트 레시피 목록 조회 | 🔒 |
| GET | `/context-recipes/{id}` | 컨텍스트 레시피 상세 조회 | 🔒 |
| POST | `/context-recipes` | 컨텍스트 레시피 생성 | 🔒 |
| PUT | `/context-recipes/{id}` | 컨텍스트 레시피 수정 | 🔒 |
| DELETE | `/context-recipes/{id}` | 컨텍스트 레시피 삭제 | 🔒 |
| POST | `/context-recipes/{id}/preview` | 레시피 적용 미리보기 | 🔒 |

### 컨텍스트 레시피 생성 [v4.0, CR-029]

`POST /api/v1/context-recipes`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| name | String | ✅ | 레시피 이름 |
| description | String | 선택 | 설명 |
| recipe | Map | ✅ | 레시피 정의 (컨텍스트 조합 규칙) |
| domainApp | String | 선택 | 도메인 앱 구분 |
| scopeType | String | 선택 | 적용 세션 유형 (chat, agent, workflow) |
| priority | Integer | 선택 | 우선순위 (기본 0) |
| active | Boolean | 선택 | 활성 여부 (기본 true) |

**요청 예시**:
```json
{
  "name": "코드 리뷰 레시피",
  "description": "코드 리뷰 에이전트용 컨텍스트 조합",
  "recipe": {
    "system_prompt_ref": "prompt-code-review-v2",
    "memory_layers": ["LONG_TERM", "SHORT_TERM"],
    "rag_sources": ["knowledge-src-001"],
    "tool_allowlist": ["claude_code", "file_read"],
    "max_context_tokens": 100000
  },
  "domainApp": "chatpilot",
  "scopeType": "agent",
  "priority": 10,
  "active": true
}
```

### 컨텍스트 레시피 수정 [v4.0, CR-029]

`PUT /api/v1/context-recipes/{id}`

요청 필드는 생성과 동일 (부분 업데이트 지원).

### 레시피 적용 미리보기 [v4.0, CR-029]

`POST /api/v1/context-recipes/{id}/preview`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| sessionId | String | 선택 | 미리보기 대상 세션 |
| sampleMessage | String | 선택 | 테스트 메시지 |

**응답**:
```json
{
  "success": true,
  "data": {
    "resolved_system_prompt": "당신은 코드 리뷰 전문가입니다...",
    "included_memories": 5,
    "included_rag_chunks": 3,
    "available_tools": ["claude_code", "file_read"],
    "estimated_context_tokens": 45000
  }
}
```

---

## Domain Config [v4.0, CR-029]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/domain-configs` | 도메인 앱 설정 목록 조회 | 🔒 |
| GET | `/domain-configs/{domainApp}` | 도메인 앱 설정 상세 조회 | 🔒 |
| POST | `/domain-configs` | 도메인 앱 설정 생성 | 🔒 |
| PUT | `/domain-configs/{domainApp}` | 도메인 앱 설정 수정 | 🔒 |
| DELETE | `/domain-configs/{domainApp}` | 도메인 앱 설정 삭제 | 🔒 |

### 도메인 앱 설정 생성 [v4.0, CR-029]

`POST /api/v1/domain-configs`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| domainApp | String | ✅ | 도메인 앱 식별자 (UNIQUE) |
| defaultContextRecipeId | String | 선택 | 기본 컨텍스트 레시피 ID |
| defaultToolAllowlist | List | 선택 | 기본 도구 허용 목록 |
| defaultToolDenylist | List | 선택 | 기본 도구 거부 목록 |
| defaultPolicyPreset | Map | 선택 | 기본 정책 프리셋 |
| defaultSessionScope | String | 선택 | 기본 세션 유형 (chat, agent, workflow) |
| defaultRuntime | String | 선택 | 기본 런타임 (direct, sidecar, mcp) |
| mcpServerIds | List | 선택 | 연결된 MCP 서버 ID 목록 |
| config | Map | 선택 | 추가 설정 |

**요청 예시**:
```json
{
  "domainApp": "chatpilot",
  "defaultContextRecipeId": "recipe-chatpilot-default",
  "defaultToolAllowlist": ["web_search", "file_read"],
  "defaultToolDenylist": ["claude_code"],
  "defaultPolicyPreset": {
    "max_tokens_per_request": 4096,
    "require_approval_for": ["file_write"]
  },
  "defaultSessionScope": "chat",
  "defaultRuntime": "direct",
  "mcpServerIds": ["mcp-001", "mcp-002"],
  "config": {
    "welcome_message": "안녕하세요! 무엇을 도와드릴까요?"
  }
}
```

### 도메인 앱 설정 수정 [v4.0, CR-029]

`PUT /api/v1/domain-configs/{domainApp}`

요청 필드는 생성과 동일 (domainApp 제외, 부분 업데이트 지원).

---

## 에이전트 구조적 사고 — Tool 스키마 [v6.1, CR-033]

> Plan/Todo/Task는 REST API가 아닌 **LLM Tool**로 제공된다. ToolRegistry에 등록되어 LLM이 직접 호출한다.
> 조회용 REST API는 FE 대시보드(FE-015)를 위해 별도 제공한다.

### Tool: enter_plan_mode [PRD-222]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE | readOnly: false | destructive: false

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| title | String | ✅ | 계획 제목 |
| goals | String[] | ✅ | 달성 목표 리스트 |
| constraints | String[] | 선택 | 제약 조건 리스트 |

**반환**: `{ plan_id, status: "PLANNING", message }` → ToolResult.ok()

**부작용**: SessionStore에 `planModeActive: true` 설정. ToolFilterContext.readOnlyMode() 활성화.

### Tool: exit_plan_mode [PRD-223]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| plan_id | String | ✅ | 대상 Plan ID |
| steps | Object[] | ✅ | 실행 계획 스텝 배열 `[{ id, description, tools? }]` |
| summary | String | 선택 | 계획 요약 |

**반환**: `{ plan_id, status: "EXECUTING", total_steps }` → ToolResult.ok()

**부작용**: PlanEntity 상태 PLANNING→EXECUTING 전이. planModeActive=false 복원. 쓰기 도구 재활성화.

### Tool: verify_plan_execution [PRD-224]

**EnhancedToolExecutor 구현** | PermissionLevel: READ_ONLY

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| plan_id | String | ✅ | 대상 Plan ID |
| step_results | Object[] | 선택 | 각 step 결과 `[{ step_id, result, status: "done"|"skipped"|"failed" }]` |

**반환**: `{ plan_id, completion_rate, verified_steps, total_steps, gaps: [{ step_id, issue }], status }` → ToolResult.ok()

**부작용**: completion_rate 100%이면 상태 COMPLETED로 전이. gaps 있으면 EXECUTING 유지.

### Tool: todo_write [PRD-225]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| todos | Object[] | ✅ | 전체 Todo 배열 `[{ content, status, activeForm }]` |

**반환**: `{ todos: [...], summary: "3/5 completed" }` → ToolResult.ok()

**부작용**: 기존 todos 전체 교체. Redis 캐시 갱신 + DB 영속.

### Tool: task_create [PRD-226]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| description | String | ✅ | 태스크 설명 |
| prompt | String | ✅ | 서브에이전트에 전달할 프롬프트 |
| model | String | 선택 | 사용할 LLM 모델 |
| isolation | String | 선택 | "worktree" 또는 "none" (기본: none) |

**반환**: `{ task_id, status: "running" }` → ToolResult.ok()

**내부**: SubagentRunner.runInBackground() 호출. SubagentRunEntity에 task_description 저장.

### Tool: task_get [PRD-226]

**EnhancedToolExecutor 구현** | PermissionLevel: READ_ONLY

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| task_id | String | ✅ | 조회할 Task ID |

**반환**: `{ task_id, status, output, token_usage, duration_ms, created_at }`

### Tool: task_list [PRD-226]

**EnhancedToolExecutor 구현** | PermissionLevel: READ_ONLY

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| status_filter | String | 선택 | "running", "completed", "failed" 필터 |

**반환**: `{ tasks: [...], total }`

### Tool: task_update [PRD-227]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| task_id | String | ✅ | 대상 Task ID |
| description | String | 선택 | 변경할 설명 |
| priority | String | 선택 | "low", "medium", "high" |

### Tool: task_output [PRD-227]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| task_id | String | ✅ | 대상 Task ID |
| output | String | ✅ | 저장할 대용량 출력 |

**부작용**: large_output JSONB 컬럼에 저장. 컨텍스트 윈도우에서 제거.

### Tool: task_stop [PRD-227]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| task_id | String | ✅ | 중지할 Task ID |
| reason | String | 선택 | 중지 사유 |

**반환**: `{ task_id, status: "cancelled" }` | **제약**: RUNNING 상태에서만 가능.

### FE 조회 REST API [FE-015]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/api/v1/sessions/{sessionId}/plan` | 현재 세션 Plan 조회 | 🔒 |
| GET | `/api/v1/sessions/{sessionId}/todos` | 현재 세션 Todo 목록 | 🔒 |
| GET | `/api/v1/sessions/{sessionId}/tasks` | 현재 세션 Task 목록 | 🔒 |
| GET | `/api/v1/sessions/{sessionId}/tasks/{taskId}` | Task 상세 (large_output 포함) | 🔒 |

---

## 에이전트 자율성 강화 — Tool 스키마 [v6.4, CR-038]

> MCP 리소스 탐색·읽기, 이벤트 트리거, 세션 브리핑은 **LLM Tool**로 제공된다. ToolRegistry에 등록되어 LLM이 직접 호출한다.
> 브리핑 조회 REST API는 FE 패널(FE-019)을 위해 별도 제공한다.

### Tool: list_mcp_resources [PRD-245]

**EnhancedToolExecutor 구현** | PermissionLevel: READ_ONLY | readOnly: true | destructive: false

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| server_id | String | 선택 | 특정 MCP 서버 필터 (미지정 시 전체 연결 서버) |
| cursor | String | 선택 | 페이지네이션 커서 |

**반환**: `{ resources: [{ uri, name, description, mimeType, serverId }], nextCursor? }` → ToolResult.ok()

**내부**: MCPServerManager.getConnectedServerIds() → 각 서버의 MCPServerClient.listResources() 호출 → 통합 반환.

### Tool: read_mcp_resource [PRD-246]

**EnhancedToolExecutor 구현** | PermissionLevel: READ_ONLY | readOnly: true | destructive: false

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| uri | String | ✅ | 읽을 리소스 URI |
| server_id | String | 선택 | MCP 서버 ID (미지정 시 URI에서 자동 매칭) |

**반환**: `{ uri, mimeType, content, truncated }` → ToolResult.ok()

**제약**: BIZ-066 텍스트 32KB 트렁케이션. blob은 base64 인코딩 반환.

### Tool: remote_trigger [PRD-247]

**EnhancedToolExecutor 구현** | PermissionLevel: RESTRICTED_WRITE | readOnly: false | destructive: false

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| target_type | String | ✅ | "WORKFLOW" 또는 "TOOL" |
| target_id | String | ✅ | 실행 대상 (워크플로우 ID 또는 도구 이름) |
| input | Object | 선택 | 입력 파라미터 |
| trigger_reason | String | 선택 | 트리거 사유 (감사 로그 기록) |

**반환**: `{ triggered: true, target_type, target_id, result_summary, duration_ms }` → ToolResult.ok()

**제약**: BIZ-067 분당 10회 제한. 타임아웃 120초. 감사 로그에 trigger_reason 기록.

**내부**: CronScheduleManager의 실행 로직(WorkflowEngine.execute / ToolRegistry.execute) 재사용. 스케줄 등록 없이 즉시 1회 실행.

### Tool: brief [PRD-248]

**EnhancedToolExecutor 구현** | PermissionLevel: READ_ONLY | readOnly: true (LLM 호출은 있으나 외부 부작용 없음)

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| session_id | String | 선택 | 대상 세션 (미지정 시 현재 세션) |
| force_refresh | Boolean | 선택 | 캐시 무시하고 재생성 (기본: false) |

**반환**: `{ session_id, summary, key_decisions, pending_items, created_at }` → ToolResult.ok()

**제약**: BIZ-068 캐시 TTL 1시간. BIZ-069 최근 50개 메시지. Haiku급 모델로 요약 비용 최소화.

**내부**: SessionStore → 최근 50개 메시지 → LLM 요약 호출 → session_briefs DB 캐시.

### FE 조회 REST API [FE-019]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/api/v1/sessions/{sessionId}/brief` | 세션 브리핑 조회 (캐시 우선) | 🔒 |
| POST | `/api/v1/sessions/{sessionId}/brief` | 세션 브리핑 수동 생성/갱신 | 🔒 |

---

## 프롬프트 템플릿 API [CR-036]

### CRUD 엔드포인트

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/api/v1/prompt-templates` | 프롬프트 템플릿 목록 (category 필터) | 🔒 |
| POST | `/api/v1/prompt-templates` | 프롬프트 템플릿 생성 | 🔒 |
| GET | `/api/v1/prompt-templates/{key}/{version}` | 버전별 조회 | 🔒 |
| GET | `/api/v1/prompt-templates/{key}/versions` | 특정 키의 전체 버전 목록 조회 | 🔒 |
| PUT | `/api/v1/prompt-templates/{key}/{version}` | 수정 (is_system=true면 template만 수정 가능) | 🔒 |
| DELETE | `/api/v1/prompt-templates/{key}/{version}` | 삭제 (is_system=true면 거부) | 🔒 |

#### GET `/api/v1/prompt-templates`

**쿼리 파라미터**:

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| category | String | 선택 | 카테고리 필터 (core/tool/agent/rag/workflow/evaluation/service/config) |
| is_active | Boolean | 선택 | 활성 여부 필터 (기본: true) |
| language | String | 선택 | 언어 코드 필터 (기본: en) |

**반환**: `ApiResponse<List<PromptTemplateEntity>>`

#### POST `/api/v1/prompt-templates`

**요청 바디**:
```json
{
  "key": "core.system.identity",          // 필수, VARCHAR(100)
  "version": 1,                            // 선택, 기본 1
  "category": "core",                      // 필수
  "name": "System Identity Prompt",        // 필수
  "description": "Defines AI identity",    // 선택
  "template": "You are {{agent_name}}...", // 필수
  "variables": [                           // 선택
    {"name": "agent_name", "type": "string", "required": true, "default": "Aimbase", "description": "Agent display name"}
  ],
  "language": "en",                        // 선택, 기본 'en'
  "is_active": true                        // 선택, 기본 true
}
```

**반환**: `ApiResponse<PromptTemplateEntity>` (201 Created)

#### PUT `/api/v1/prompt-templates/{key}/{version}`

**제약**: is_system=true인 경우 template 필드만 수정 가능. key, version, is_system, created_by 변경 불가.

**반환**: `ApiResponse<PromptTemplateEntity>` (200 OK)

#### DELETE `/api/v1/prompt-templates/{key}/{version}`

**제약**: is_system=true인 경우 409 Conflict 반환.

**반환**: `ApiResponse<Void>` (204 No Content)

### 특수 엔드포인트

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| POST | `/api/v1/prompt-templates/{key}/{version}/render` | 변수 치환 렌더링 + 토큰 추정 | 🔒 |
| GET | `/api/v1/prompt-templates/bulk` | 벌크 로드 (category 필터, Python 사이드카용) | 🔒 |
| DELETE | `/api/v1/prompt-templates/cache` | 캐시 무효화 | 🔒 |

#### POST `/api/v1/prompt-templates/{key}/{version}/render`

**요청 바디**:
```json
{
  "variables": {
    "agent_name": "MyAgent",
    "tool_list": "read, write, bash"
  }
}
```

**반환**:
```json
{
  "rendered": "You are MyAgent. Available tools: read, write, bash...",
  "estimated_tokens": 1250,
  "unresolved_variables": []
}
```

#### GET `/api/v1/prompt-templates/bulk`

**쿼리 파라미터**:

| 파라미터 | 타입 | 필수 | 설명 |
|----------|------|------|------|
| category | String | 선택 | 카테고리 필터 (쉼표 구분 다중 지정 가능) |

**반환**: `ApiResponse<List<PromptTemplateEntity>>` (활성 프롬프트 전체, 최신 버전만)

#### DELETE `/api/v1/prompt-templates/cache`

**반환**: `ApiResponse<Void>` (204 No Content) — Caffeine 캐시 전체 무효화

---

## Cron 스케줄 관리 (Scheduled Jobs) [v6.3, CR-035]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/scheduled-jobs` | 현재 테넌트의 스케줄 작업 목록 조회 | 🔒 |
| POST | `/scheduled-jobs` | 스케줄 작업 생성 | 🔒 |
| DELETE | `/scheduled-jobs/{jobId}` | 스케줄 작업 삭제 | 🔒 |
| PATCH | `/scheduled-jobs/{jobId}/toggle` | 스케줄 작업 활성/비활성 토글 | 🔒 |

### 스케줄 작업 생성 요청

`POST /scheduled-jobs`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| name | String | ✅ | 작업 이름 |
| cron_expression | String | ✅ | Cron 표현식 (최소 간격 1분, BIZ-058) |
| target_type | String | ✅ | 실행 대상 타입 ("WORKFLOW" 또는 "TOOL") |
| target_id | String | ✅ | 실행 대상 ID (워크플로우 ID 또는 도구 이름) |
| input | Map | 선택 | 실행 시 전달할 입력 파라미터 |

```json
{
  "name": "일일 RAG 인덱스 갱신",
  "cron_expression": "0 0 2 * * ?",
  "target_type": "WORKFLOW",
  "target_id": "wf-rag-reindex",
  "input": { "source_id": "ks-001", "mode": "incremental" }
}
```

**응답**: `ApiResponse<ScheduledJobEntity>` — job_id, name, cron_expression, target_type, target_id, input, is_active, next_run_at 포함.

**제약**: 테넌트당 최대 50개 (BIZ-057). Cron 최소 간격 1분 (BIZ-058). 위반 시 에러 반환.

### 스케줄 작업 토글

`PATCH /scheduled-jobs/{jobId}/toggle`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| is_active | Boolean | ✅ | 활성화 여부 |

**응답**: `ApiResponse<ScheduledJobEntity>` — 업데이트된 작업 정보.

---

## 스킬 (Skills) [v6.3, CR-035]

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/skills` | 활성 스킬 목록 조회 (name ASC 정렬) | 🔒 |
| GET | `/skills/{id}` | 스킬 상세 조회 | 🔒 |
| POST | `/skills` | 스킬 생성 | 🔒 |
| PUT | `/skills/{id}` | 스킬 수정 (부분 업데이트 지원) | 🔒 |
| DELETE | `/skills/{id}` | 스킬 삭제 | 🔒 |

### 스킬 생성 요청

`POST /skills`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| name | String | ✅ | 스킬 이름 |
| description | String | 선택 | 스킬 설명 |
| system_prompt | String | 선택 | 스킬 전용 시스템 프롬프트 |
| tools | List\<String\> | 선택 | 사용 가능한 도구 목록 |
| output_schema | Map | 선택 | 출력 스키마 (JSON Schema) |
| tags | List\<String\> | 선택 | 태그 목록 |

```json
{
  "name": "코드 리뷰 스킬",
  "description": "소스 코드를 분석하고 개선 사항을 제안한다",
  "system_prompt": "You are a senior code reviewer...",
  "tools": ["bash", "glob", "grep", "read_file"],
  "output_schema": {
    "type": "object",
    "properties": {
      "issues": { "type": "array" },
      "summary": { "type": "string" }
    }
  },
  "tags": ["dev", "review"]
}
```

**응답**: `ApiResponse<SkillEntity>` — id (sk-{uuid8}), name, description, system_prompt, tools, output_schema, tags, is_active 포함.

**ID 생성 규칙**: `sk-` 접두사 + UUID 앞 8자리 (예: `sk-a1b2c3d4`).

### 스킬 수정 요청

`PUT /skills/{id}`

요청 바디에 포함된 필드만 업데이트 (부분 업데이트). name, description, system_prompt, tools, output_schema, tags 필드 지원.

**제약**: 삭제 시 참조 중인 워크플로우 확인 필수 (BIZ-064). SkillInvokeTool은 활성화된 스킬만 호출 가능 (BIZ-059).

---

## 스킬 묶음 (Skill Bundles) [v6.4, CR-147]

설계 상세: [T3-17_CR-147_스킬묶음_범용화_설계서.md](T3-17_CR-147_스킬묶음_범용화_설계서.md) 3.9

### 테넌트 (Tenant DB)

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/skill-bundles` | 테넌트 전용과 플랫폼 공용 묶음 목록. 항목마다 scope(tenant, platform), latest_version, is_active, shadowed | 🔒 |
| POST | `/skill-bundles` | multipart `file`(zip). 테넌트 전용으로 올린다 (BIZ-118, BIZ-119) | 🔒 |
| GET | `/skill-bundles/{name}` | 묶음 상세와 판 목록. 쿼리 `scope`(tenant, platform), 없으면 이름 해석 결과 (BIZ-120). shadowed 는 목록과 같은 기준 | 🔒 |
| GET | `/skill-bundles/{name}/versions/{version}` | 판 상세. frontmatter, instructions, files(path, size_bytes, is_text), warnings. 쿼리 `scope` | 🔒 |
| GET | `/skill-bundles/{name}/versions/{version}/file` | 파일 하나. 쿼리 `path`, `scope`. 텍스트면 content, 아니면 size_bytes 만 | 🔒 |
| PATCH | `/skill-bundles/{name}` | {is_active}. 테넌트 전용만 | 🔒 |
| DELETE | `/skill-bundles/{name}` | 비활성화 (BIZ-119). 테넌트 전용만 | 🔒 |

### 플랫폼 (Master DB, BIZ-024)

`/platform/skill-bundles` 아래에 같은 모양(쿼리 scope 없음). Super Admin 만.

### 올리기 응답

```json
{ "name": "ax-proposal", "version": 1, "created": true,
  "warnings": ["SKILL.md 가 가리키는 references/12-meeting-planner.md 가 묶음에 없습니다"] }
```

오류: 올리기 검사 실패 400, 없는 이름과 판 404. 업로드, 활성, 비활성은 감사 로그 (BIZ-020).

### 워크플로우 단계 config `skills` (LLM_CALL, AGENT_CALL)

```json
"skills": [ { "name": "ax-proposal", "version": 3, "files": ["references/01-rfp-analysis.md"] } ]
```

version 이 없으면 단계 시작 때 최신. files 는 지시문에 미리 붙일 묶음 안 파일 (BIZ-121).

### 모델 도구

| 도구 | 입력 | 출력 |
|------|------|------|
| skill_open | name | 범위, 판, 묶음 위치, 안내서 본문, 파일 목록 |
| skill_read | name, path, offset, limit | 줄 번호 붙은 내용, 잘림 표시와 다음 offset |
| skill_run | name(선택), script, args, timeout_seconds | exit_code, timed_out, stdout, stderr, changed_files (BIZ-122) |

### 서버 MCP 통로 `/mcp-skills` (BIZ-123)

스킬 도구 3개만 등록한 두 번째 MCP 통로. 인증은 `/mcp` 와 같다. 머리글 `X-Aimbase-Skill-Set`(지정 스킬과 판 JSON 을 base64url 로), `X-Aimbase-Workspace-Path`(CR-117).

---

## 세션 플랜 (Session Plans) [v6.3, CR-033/CR-038]

> Plan, Todo, Task, Brief 데이터를 FE 대시보드에 제공하는 조회 전용 REST API.

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET | `/sessions/{sessionId}/plan` | 현재 세션 Plan 조회 | 🔒 |
| GET | `/sessions/{sessionId}/todos` | 현재 세션 Todo 목록 | 🔒 |
| GET | `/sessions/{sessionId}/tasks` | 현재 세션 Task 목록 (최신순) | 🔒 |
| GET | `/sessions/{sessionId}/tasks/{taskId}` | Task 상세 (output, error, prompt 포함) | 🔒 |
| GET | `/sessions/{sessionId}/brief` | 세션 브리핑 조회 (캐시 우선, BIZ-068) | 🔒 |
| POST | `/sessions/{sessionId}/brief` | 세션 브리핑 수동 생성/갱신 | 🔒 |

### GET `/sessions/{sessionId}/plan`

**응답**:
```json
{
  "plan_id": "uuid",
  "title": "리팩토링 계획",
  "status": "EXECUTING",
  "goals": ["목표1", "목표2"],
  "steps": [{ "id": "s1", "description": "...", "status": "done" }],
  "constraints": ["제약1"],
  "verification_result": null,
  "created_at": "2026-04-07T10:00:00Z",
  "updated_at": "2026-04-07T10:30:00Z"
}
```

Plan이 없는 세션은 `data: null` 반환.

### GET `/sessions/{sessionId}/todos`

**응답**: `ApiResponse<List<TodoEntity>>` — todo_id, content, status(pending/in_progress/completed), priority, created_at 포함.

### GET `/sessions/{sessionId}/tasks`

**응답**: 태스크 목록 (최신순 정렬).

```json
[
  {
    "task_id": "uuid",
    "status": "completed",
    "description": "파일 분석 태스크",
    "priority": 1,
    "duration_ms": 12500,
    "token_usage": { "input_tokens": 1200, "output_tokens": 800 },
    "created_at": "2026-04-07T10:00:00Z",
    "completed_at": "2026-04-07T10:00:12Z"
  }
]
```

### GET `/sessions/{sessionId}/tasks/{taskId}`

Task 상세 조회. 목록 응답에 추가로 `output`, `large_output`, `error`, `prompt` 필드 포함.

### GET/POST `/sessions/{sessionId}/brief`

GET은 캐시 우선 조회 (BIZ-068 TTL 1시간). POST는 캐시 무시하고 재생성.

**응답**:
```json
{
  "session_id": "uuid",
  "summary": "세션 요약...",
  "key_decisions": ["결정1", "결정2"],
  "pending_items": ["미결1"],
  "created_at": "2026-04-07T11:00:00Z"
}
```

---

## 컨텍스트·토큰 효율 — Tool 스키마 및 API [v7.6, CR-048]

### Tool: ToolSearch (기존 도구 의미 확장) [PRD-300]

기존 `ToolSearch`는 도구 검색 결과를 텍스트로 반환만 했으나, CR-048부터 **검색 결과를 세션의 활성 도구 레지스트리(SessionToolRegistry)에 추가**하여 다음 턴부터 해당 도구 스키마가 LLM 요청에 자동 포함된다.

**입력 스키마** (변경 없음)
```json
{
  "type": "object",
  "properties": {
    "query": { "type": "string", "description": "도구 검색어 (키워드/의미)" },
    "limit": { "type": "integer", "default": 5 }
  },
  "required": ["query"]
}
```

**출력 변경**
```json
{
  "matched": [
    { "name": "WebFetch", "description": "URL 콘텐츠 조회" },
    { "name": "TaskCreate", "description": "서브태스크 생성" }
  ],
  "activated": ["WebFetch", "TaskCreate"],
  "note": "이 도구들은 다음 턴부터 스키마가 주입됩니다."
}
```

**기본 활성 도구 세트** (세션 초기값): `Read`, `Edit`, `Grep`, `Bash`, `TodoWrite`, `ToolSearch` (6종)
**비활성 도구 노출**: 이름 + 1줄 설명만 system prompt 후미에 텍스트로 삽입 (ToolSearch 유도)
**캐시 정책**: Anthropic `cache_control` prefix 고정 유지. 활성 도구 변경은 prompt 뒷부분에만 영향 → cache hit 유지.

---

### Tool: ReadToolResult [PRD-301]

대형 Tool Result가 외부 저장소(`tool_result_storage` 테이블)에 저장되고 체인에는 ref stub(`{type:"tool_result_ref", id:"res_xxx", summary:"..."}`)만 주입되므로, 모델이 원본 내용을 필요로 할 때 이 도구로 복구한다.

**입력 스키마**
```json
{
  "type": "object",
  "properties": {
    "result_id": {
      "type": "string",
      "pattern": "^res_[A-Za-z0-9]{8,}$",
      "description": "ref stub에 포함된 result_id"
    }
  },
  "required": ["result_id"]
}
```

**출력 스키마**
```json
{
  "result_id": "res_a1b2c3d4",
  "tool_name": "Grep",
  "full_content": "<원본 Tool Result 본문>",
  "size_bytes": 125440,
  "created_at": "2026-04-16T10:23:15Z"
}
```

**권한/검증**
- 현재 세션의 result_id만 접근 가능. `session_id` 불일치 시 `403 FORBIDDEN`
- 만료(`expires_at < NOW()`) 시 `410 GONE` + `"expired": true`
- 모든 호출은 audit_logs에 기록 (사유: `TOOL_RESULT_READ`)

**에러 코드**
| HTTP | code | 설명 |
|------|------|------|
| 403 | `TOOL_RESULT_FORBIDDEN` | 타 세션의 result_id 접근 시도 |
| 404 | `TOOL_RESULT_NOT_FOUND` | 존재하지 않는 result_id |
| 410 | `TOOL_RESULT_EXPIRED` | TTL(24h) 초과 |

---

### Adaptive Thinking 동적 조정 [PRD-302]

외부 노출 API는 없다. `AnthropicAdapter.resolveThinkingMode()`가 ADAPTIVE 모드일 때 `AdaptiveThinkingPolicy`를 내부 호출해 런타임 budget을 계산한다.

**공식 (초안)**
```
budget = 4000 (base)
  * (last_turn_tool_calls >= 3 ? 1.5 : 1.0)
  * (last_turn_had_errors   ? 2.0 : 1.0)
  * (user_question_length > 500 ? 1.3 : 1.0)
cap 32000
```

**입력 지표** (세션 메타/대화 히스토리에서 추출)
- 직전 턴 `tool_use` 횟수
- 직전 턴 도구 에러/재시도 발생 여부
- 현재 사용자 질문 문자 수

**로깅**: 산정된 budget과 최종 응답 품질(재시도/정정 발생 여부)을 session_metadata에 기록. A/B 튜닝 데이터로 사용.

**설정 키** (runtime-config, CR-040 연계)
- `adaptive_thinking.base_budget` (default 4000)
- `adaptive_thinking.tool_calls_multiplier` (default 1.5)
- `adaptive_thinking.error_multiplier` (default 2.0)
- `adaptive_thinking.long_question_multiplier` (default 1.3)
- `adaptive_thinking.cap` (default 32000)

---

## 세션 복원·지침 체계 [v7.7, CR-049]

### Session Resume API [PRD-303]

#### POST `/api/v1/sessions/{sessionId}/resume` 🔒
**설명**: 가장 최근 COMPACT_BOUNDARY 이후 메시지 체인 + 보존 context를 반환하여 장기 세션을 무손실 재개한다.

**Path 파라미터**:
- `sessionId` (string, required)

**Request Body**: 없음

**Response 200**:
```json
{
  "session_id": "sess_xxx",
  "resumed_at": "2026-04-16T10:00:00Z",
  "boundary": {
    "summary": "사용자 요청으로 인증 모듈 리팩터링 진행 중...",
    "compacted_count": 42,
    "tokens_saved": 18420,
    "boundary_at": "2026-04-16T09:30:00Z"
  },
  "messages": [
    { "id": "msg_1", "role": "assistant", "content": "...", "created_at": "..." }
  ],
  "preserved_context": {
    "memory": { "...": "..." },
    "active_tools": ["Read", "Edit", "Grep"]
  }
}
```

**Response 404**: 세션 없음 또는 24h TTL 초과 (만료 세션은 archived 별도 조회 — 본 CR 범위 밖)
**Response 409**: 세션이 진행 중(streaming) — 중지 후 재개 권장

**제약**:
- 24h TTL 이내 active 세션만 (BIZ-002)
- 본인(user_id 일치)만 호출 가능
- COMPACT_BOUNDARY가 없는 세션이면 전체 메시지 반환

---

### 테넌트/프로젝트 커스텀 지침 API [PRD-305]

#### GET `/api/v1/prompt-templates?scope=TENANT|PROJECT&projectId=...` 🔒
**설명**: 스코프별 프롬프트 템플릿 조회. tenant DB라 tenant_id는 자동 스코프됨.

**Query 파라미터**:
- `scope` (string, optional): GLOBAL/TENANT/PROJECT (미지정 시 전체)
- `projectId` (string, optional): scope=PROJECT 필수
- `category` (string, optional): core/system 등
- `is_active` (boolean, optional)

**Response 200**:
```json
{
  "templates": [
    {
      "key": "core.system.prefix",
      "version": 3,
      "scope": "TENANT",
      "project_id": null,
      "template": "당신은 본 테넌트의 산업 특화 어시스턴트입니다...",
      "is_active": true,
      "updated_at": "2026-04-16T10:00:00Z"
    }
  ]
}
```

#### PUT `/api/v1/prompt-templates` 🔒
**설명**: 프롬프트 템플릿 생성/수정 (upsert by key+version+scope+project_id).

**Request Body**:
```json
{
  "key": "core.system.prefix",
  "scope": "TENANT",
  "project_id": null,
  "category": "core",
  "name": "Tenant System Prefix",
  "template": "...",
  "language": "ko",
  "is_active": true
}
```

**Response 200**: 저장된 템플릿 (version 자동 증가)
**Response 400**: scope=PROJECT인데 projectId 누락, 합산 길이 8KB 초과(경고만 — 저장은 진행)
**Response 403**: 권한 부족 (슈퍼어드민=GLOBAL, 테넌트 관리자=TENANT/PROJECT)

**감사**: secret 패턴(API_KEY=, sk-, ghp_ 등) 감지 시 audit log 기록 + FE 경고 표시

#### GET `/api/v1/projects/{projectId}/instructions` 🔒
**설명**: 특정 프로젝트의 시스템 지침 조회 (편의 엔드포인트, scope=PROJECT 필터 자동 적용).

**Response 200**:
```json
{
  "project_id": "proj_xxx",
  "templates": [
    { "key": "core.system.prefix", "template": "...", "version": 2 }
  ]
}
```

#### PUT `/api/v1/projects/{projectId}/instructions` 🔒
**설명**: 프로젝트 시스템 지침 편집 (scope=PROJECT 자동 설정).

**Request Body**:
```json
{
  "key": "core.system.prefix",
  "template": "이 프로젝트는 결제 도메인입니다. PCI-DSS 준수 필수...",
  "is_active": true
}
```

**Response 200**: 저장된 템플릿

#### GET `/api/v1/prompt-templates/preview?tenantId=...&projectId=...` 🔒
**설명**: cascade 병합된 최종 system prompt 미리보기. FE 미리보기 패널용.

**Response 200**:
```json
{
  "global": "...",
  "tenant": "...",
  "project": "...",
  "merged": "GLOBAL\n\nTENANT\n\nPROJECT",
  "total_length_bytes": 4521,
  "warning": null
}
```

**제약**: total_length_bytes > 8192 시 `warning: "합산 길이 8KB 초과"` 반환.

---

## 개발 작업 API [v7.1, CR-164]

응답은 `ApiResponse` 로 감싼다. 칸 이름은 snake_case.

### POST `/api/v1/dev-work-items/{work_item_id}/status` [PRD-350]

상태를 보고한다. 없는 작업이면 만든다.

**Request Body**:
```json
{"feature_name": "주문 취소 화면", "stage": "기능", "status": "IN_PROGRESS", "evidence_url": "https://example.com/pr/1"}
```

- `feature_name`: 새 작업이면 필수, 있는 작업이면 생략 가능(생략하면 그대로)
- `stage`, `status`: 필수. `status` 는 `IN_PROGRESS`, `COMPLETED`, `FAILED`, `CANCELLED`
- `evidence_url`: 선택. 생략하거나 빈 글이면 없음

**Response 200**:
```json
{"item": {"work_item_id": "W-1", "feature_name": "주문 취소 화면", "stage": "기능", "status": "IN_PROGRESS",
          "evidence_url": "https://example.com/pr/1", "status_changed_at": "2026-10-28T06:30:00.123Z",
          "last_workflow_run_id": null, "created_at": "...", "updated_at": "..."},
 "change": {"id": "uuid", "work_item_id": "W-1", "stage": "기능", "status": "IN_PROGRESS",
            "evidence_url": "https://example.com/pr/1", "changed_at": "2026-10-28T06:30:00.123Z",
            "source": "API", "workflow_run_id": null}}
```

- 단계, 상태, 증빙 주소가 모두 지금과 같으면 `change` 는 null 이고 알림도 없다(BIZ-129)

**Response 400**: `dev_work_item_invalid:<칸>` (칸 없음, 길이 초과, 모르는 상태, http, https 가 아닌 증빙 주소)

### GET `/api/v1/dev-work-items` [PRD-350]

최근 바뀐 순. 쿼리 `page`(0부터), `size`(기본 20, 최대 100). 응답은 `ApiResponse.page` 모양으로 `data` 는 `item` 모양의 배열, `pagination` 은 `page`, `size`, `totalElements`, `totalPages`.

### GET `/api/v1/dev-work-items/{work_item_id}` [PRD-350]

`item` 과 `changes`(최근순, 최대 100줄). 없으면 404.

### 워크플로우 실행 입력 `_dev_work_item` [PRD-351]

`POST /api/v1/workflows/{id}/run` 등 모든 실행 입력에 실을 수 있다.

```json
{"_dev_work_item": {"work_item_id": "W-1", "feature_name": "주문 취소 화면", "stage": "실증", "evidence_url": "https://..."}}
```

- 칸이 틀리면 run 을 만들지 않고 400 `dev_work_item_invalid:<칸>`
- 시작에 IN_PROGRESS, 끝에 COMPLETED, FAILED, CANCELLED(BIZ-130)

### 워크플로우 trigger_config 이벤트 트리거 [PRD-352]

```json
{"type": "event", "event": "DEV_WORK_ITEM_STATUS_CHANGED"}
```

상태가 바뀔 때마다 실행되고 입력은 아래다(BIZ-131).

| 칸 | 값 |
|---|---|
| work_item_id, feature_name, stage, status | 그 변경의 값 |
| evidence_url | 증빙 주소. 없으면 빈 글 |
| reported_at | 바뀐 시각. UTC 오프셋 붙은 ISO-8601 (`2026-10-28T06:30:00.123Z`) |
| change_id | 변경 줄 id |
| source | `API`, `WORKFLOW_RUN` |
| source_run_id | 실행에서 났으면 그 run id, 아니면 빈 글 |

### http_request 기록 머리값 [PRD-353]

`auditPayload.requestHeaders` 에서 연결 auth(API_KEY, in=header)의 name 머리값을 `***` 로 가린다. 도구 직접 실행 API(`POST /api/v1/tools/http_request/execute`) 응답도 같다(BIZ-132).

## 같은 목소리 음성 생성 작업 [v7.1, CR-166]

### POST `/api/v1/speech/tts-jobs` 🔒 [PRD-354]
**설명**: 음색과 글을 맡기고 작업 번호를 바로 받는다. 소리는 생성기가 뒤에서 만든다. 테넌트 키(X-API-Key)의 테넌트에 작업을 둔다.

**Request Body**:
```json
{ "voice": "field-voice-07", "text": "검수대 3번으로 이동하세요.", "take": 0 }
```

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| voice | string | ✅ | 음색 이름 |
| text | string | ✅ | 1 ~ 200자. 바꾸지 않고 그대로 읽는다 |
| take | integer | ❌ | 차례. 0 이상 `aimbase.tts.max-take`(기본 10) 이하, 빠지면 0. 같은 글을 다른 소리로 다시 만들 때 올린다(BIZ-134, CR-176) |

**Response 202**:
```json
{ "success": true,
  "data": { "job_id": "9f3c1a20-...", "status": "PENDING", "voice": "field-voice-07", "take": 0,
            "reused": false, "created_at": "2026-10-31T01:40:00Z" } }
```

- 같은 테넌트에 같은 음색, 같은 글, 같은 차례의 작업이 있으면(FAILED 제외) 그 작업을 돌려준다. `reused=true`, `status` 는 그 작업의 지금 상태(BIZ-134)
- 소리 길이가 `aimbase.tts.min-reusable-duration-sec`(기본 0.25초)보다 짧게 끝난 작업은 돌려주지 않고 새 작업을 만든다. `reused=false`. 요청과 응답 모양은 그대로다(CR-171)
- 차례를 올리면 생성기가 시도 씨앗 시작값을 `씨앗 + 차례 * 시도 횟수` 로 옮겨 같은 글을 다른 소리로 만든다. 차례 0 은 CR-176 전과 같은 소리이고 쌓인 작업은 차례 0 이다(CR-176)

### GET `/api/v1/speech/tts-jobs/{job_id}` 🔒 [PRD-354]
**설명**: 작업 상태와 결과.

**Response 200**:
```json
{ "success": true,
  "data": { "job_id": "9f3c1a20-...", "status": "COMPLETED", "voice": "field-voice-07",
            "text": "검수대 3번으로 이동하세요.", "take": 0,
            "created_at": "...", "started_at": "...", "finished_at": "...",
            "mime_type": "audio/mpeg", "audio_base64": "SUQzBAAAAA...",
            "duration_sec": 2.21, "elapsed_sec": 21.7 } }
```

- `mime_type`, `audio_base64`, `duration_sec` 은 COMPLETED 일 때만, `error` 는 FAILED 일 때만
- 시각(`created_at`, `started_at`, `finished_at`)은 UTC 로 싣는다(`2026-10-31T01:40:00Z`)
- FAILED `error`: `generation_failed:<empty_audio|non_finite_audio|silent_audio|too_short|hit_token_limit|internal_error>`, `tts_generator_unavailable`, `tts_generator_timeout`

### 오류
본문 `{ "success": false, "error": "<코드>" }`

| HTTP | 코드 | 때 |
|------|------|-----|
| 400 | `voice_required`, `text_required`, `text_too_long:max=200`, `invalid_job_id` | 칸이 비었거나 길거나 작업 번호 모양이 틀림 |
| 400 | `take_out_of_range:max=10` | 차례가 0 보다 작거나 상한보다 큼(CR-176) |
| 404 | `voice_not_found:<이름>` | 없는 음색 |
| 404 | `job_not_found` | 없는 작업, 보관 기간이 지나 지운 작업, 다른 테넌트의 작업 |
| 429 | `tts_queue_full:max=500` | 테넌트의 대기, 진행 중 작업이 상한(BIZ-133) |
| 503 | `tts_generator_unavailable` | 생성기가 떠 있지 않거나, 모델 파일을 받는 중이거나, 모델 프로세스가 죽어 쉬는 중(BIZ-140). 모델을 싣는 중에는 503 이 아니라 받아서 기다렸다 만든다(CR-167) |

### 생성기 내부 창구 (api 만 부른다)

| 메서드 | 경로 | 설명 |
|--------|------|------|
| GET | `http://tts-sidecar:8310/health` | 200 `{"status":"ok","voices":[...],"model":"unloaded"\|"loading"\|"ready"}`. 모델이 내려가 있어도 200 이다. 503 `{"status":"downloading"}`, `{"status":"failed","error":...}`, `{"status":"backoff","error":...,"retry_after":초}` (CR-167) |
| POST | `http://tts-sidecar:8310/synthesize` | `{voice, text, take}` 를 MP3 로. `take` 는 빠지면 0 이고 시도 씨앗 시작값을 `씨앗 + take * 시도 횟수` 로 옮긴다(CR-176). 머리값 `X-Duration-Sec`, `X-Elapsed-Sec`, `X-Attempt`. 없는 음색 404, 빈 글 400, 음수 차례 400 `take_out_of_range`, 검사 3번 실패 422 `{"error":"generation_failed:<까닭>"}` |

---

## 워크플로우 실행 종료 회신과 승인 시한 [v7.9, CR-174]

### 워크플로우 실행 입력 `_callback` [PRD-363]

`POST /api/v1/workflows/{id}/run` 등 모든 실행 입력에 실을 수 있다. run 이 completed, failed, cancelled 어느 쪽으로 끝나든 그 연결의 그 경로로 결과를 한 번 POST 한다(BIZ-143).

```json
{"_callback": {"connection_id": "bp-3plgw", "path": "/api/v1/internal/poomgo-repair/changes/ord-1/result", "result_step": "repair"}}
```

| 칸 | 필수 | 값 |
|---|---|---|
| connection_id | ✅ | 그 테넌트의 HTTP 연결 id. 주소는 연결 `baseUrl` + `path`, 머리글은 연결 `auth` |
| path | ✅ | `/` 로 시작하는 경로 |
| result_step | 선택 | 회신 `result` 에 실을 단계 id. 그 단계의 structured_data, 없으면 output. 칸이 없으면 `result` 는 null |

- 칸이 틀리면 run 을 만들지 않고 400 `callback_invalid:<칸>`
- 회신 본문

```json
{"run_id": "6c1f...", "workflow_id": "poomgo-change-repair", "status": "failed",
 "error": {"reason": "approval_timeout", "detail": "2026-11-09T10:12:00Z"},
 "result": {"result_kind": "CODE", "pr": {"number": 57}},
 "completed_at": "2026-11-09T10:12:03.004Z", "duration_ms": 14403000}
```

- `status` 는 run 상태 그대로. `error` 는 run 의 error(없으면 null). 승인 거절은 `reason = Human approval rejected`, 시한 초과는 `approval_timeout`. `error` 칸은 아래 「워크플로우 run 실패 결과 `error`」 를 따른다(CR-210)
- 2xx 가 아니면 `aimbase.workflow.callback.retry-max-attempts`(기본 3) 번까지 `retry-delay-ms`(기본 5000) 간격으로 다시 보낸다. 끝내 실패하면 run 이벤트 `CALLBACK_FAILED` 만 남긴다
- 기록의 auth 머리글은 `***` 로 가린다(BIZ-132)

### 워크플로우 run 실패 결과 `error` (CR-210, PRD-671, BIZ-309)

run 조회(`GET /api/v1/workflows/runs/{runId}` 등), 실행 끝 콜백, 실행 SSE `done` 의 `error` 는 같은 객체다.

| 칸 | 언제 | 뜻 |
|---|---|---|
| `message` | 늘 | 사람이 읽을 사유 |
| `kind` | 실패 종류가 있을 때 | `USAGE_LIMIT`(CLI 계정 사용 한도, 실패 사유에 `cli_account_limited:`), `TIMEOUT`(AGENT_CALL 단계 `timeout_ms` 초과나 실행기 턴 시한 `turn timeout after`). 그 밖의 실패는 칸이 없다. 재시도가 있으면 마지막 시도의 종류 |
| `resetsAt` | `kind` 가 `USAGE_LIMIT` 이고 한도 머리의 `resets_at` 이 숫자일 때 | 한도가 풀리는 시각, ISO-8601 UTC(`2026-12-03T12:43:00Z`). AGENT_CALL 하위 실행 실패는 사유의 머리에서 읽는다. 지난 시각도 그대로 싣는다. 그 밖에는 칸이 없다 (CR-219) |
| `step`, `error` | 예외로 끝난 실패 | 단계 id(단계 실패일 때), `message` 와 같은 글(기존 칸) |
| `reason` 과 그 칸들 | 사유 코드로 끝난 실패 | 사람 승인 거절(`reason`, `detail`), 승인 시한 초과(`approval_timeout`), 하위 워크플로우 사람 입력, 단계 예산 초과(`budget`, `lastStep`). `kind` 는 없다 |

```json
{"step": "review_proposal", "error": "Step 'review_proposal' failed after 1 attempt(s): AGENT_CALL failed: turn timeout after 600s",
 "message": "Step 'review_proposal' failed after 1 attempt(s): AGENT_CALL failed: turn timeout after 600s", "kind": "TIMEOUT"}
```

### HUMAN_INPUT 단계 `timeoutMs` 와 승인 시한 [PRD-364]

```json
{"id": "approval", "type": "HUMAN_INPUT", "timeoutMs": 259200000, "config": {"message": "품고 변경 수리 제안 {{input.change_id}}", "reason": "{{input.summary}}"}}
```

- `timeoutMs` 가 있으면 `pending_approvals.timeout_at = now + timeoutMs`. 감시기(`aimbase.workflow.approval-timeout.sweep-ms`, 기본 60000)가 지난 것을 `timeout` 으로 닫고 run 을 `failed`, `error = {reason: approval_timeout, detail: <timeout_at>}` 로 끝낸다(BIZ-144)
- 없으면 시한이 없다. 워크플로우 수정 API 로 바꾸고 재기동은 없다

### 단계 틀 변수 `{{run.*}}` [PRD-365]

| 변수 | 값 |
|---|---|
| `{{run.id}}` | 이 run 의 id |
| `{{run.workflow_id}}` | 워크플로우 id |
| `{{run.session_id}}` | 세션 id. 없으면 빈 글 |

### 품고 변경 수리 워크플로우 `poomgo-change-repair` [PRD-366]

테넌트 `bp_3plgw`. 웹훅 입력, 승인 전달, 회신, 조회는 `협업/계약_CR-174_품고_변경_수리_요청_웹훅.md` 가 정본이다. 단계는 repair(AGENT_CALL, 묶음 `cli-runner-bp-3plgw-rr`) 에서 submit(http_request, 3PLGW 제안 제출) 로, approval(HUMAN_INPUT) 에서 apply(ROUTER, `result_kind`) 로, activate(http_request, 3PLGW 계약 활성화) 또는 merge(http_request, GitHub `PUT /repos/{{repair.structured_data.pr.repo}}/pulls/{{repair.structured_data.pr.number}}/merge`) 로 끝난다. submit 은 `POST /api/v1/internal/poomgo-repair/changes/{{input.change_id}}/proposals`, activate 는 같은 자리의 `/activate`(3PLGW T3-2, CR-3PLGW-094). 단계 이음은 `onSuccess`, 앞 단계 값은 `{{repair.structured_data.*}}`, approval `timeoutMs` 259200000(72시간). `error_handling.retryMaxAttempts = 0`(BIZ-146). 정의 JSON 은 `scripts/chaws-bootstrap.sh` 대상 `3plgw` 의 workflow 단계가 넣는다.

repair 단계 출력(구조화 JSON):

```json
{"result_kind": "CONTRACT | CODE | NONE", "summary": "한 줄",
 "changed": [{"kind": "FIELD_PATH | VALUE | REQUIRED | SCREEN", "name": "주문 번호", "before": "orderSheet.orderCode", "after": "orderSheet.orderNo", "change": "RENAMED | ADDED | REMOVED | MOVED"}],
 "contract_proposal": {"sourceCode": "ORDER", "envelope": {}, "fields": [], "valueMaps": {}, "screen": {}},
 "pr": {"number": 57, "url": "https://github.com/therecommerce-develop/3plgw/pull/57", "branch": "fix/poomgo-ord-1", "title": "fix: 품고 ORDER 변경 대응 (ord-1)", "repo": "therecommerce-develop/3plgw"},
 "tests": {"unit": "passed | failed | skipped", "unit_passed": 41, "unit_total": 41, "replay_fill_rate": 0.98},
 "failure_reason": null}
```


---

## 채팅 위젯 대화 기본기와 모델 고르기 [v7.10, CR-175]

설계 상세: [CR-175_채팅_위젯_대화_기본기와_모델_고르기.md](CR-175_채팅_위젯_대화_기본기와_모델_고르기.md) 3절, 6절. 권한은 모두 `chat:stream` 위젯 토큰 또는 로그인. 평가 목록만 로그인 사용자 전용.

### 대화 요청 칸 추가 [PRD-369, PRD-371]

`POST /api/v1/chat/completions`

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| rewind_from_seq | 정수 | 선택 | 앞 답의 `turn_seq`. 그 순번부터 뒤를 지운 표시하고 이번 질문으로 답한다(BIZ-148). `session_id` 가 있어야 한다 |
| thinking | `on`, `off` | 선택 | 깊게 생각하기. 비우면 연결 config 그대로 |
| model | 글 | 선택 | 기존 칸. `connection_id` 가 있고 연결 config `models` 가 있으면 그 목록 안이어야 한다(BIZ-150) |

| 오류 | 경우 |
|---|---|
| 400 `rewind_invalid:no_session` | `rewind_from_seq` 가 있는데 `session_id` 가 없음 |
| 409 `session_busy` | 되감기 요청인데 그 세션에 답이 도는 중 |
| 400 `rewind_invalid:not_turn_start` | 그 순번이 없거나, 지운 행이거나, 대화 요청 한 번이 저장한 메시지 묶음의 첫 순번이 아님 |
| 409 `rewind_before_compaction` | 그 순번보다 뒤에 압축 경계가 있음 |
| 400 `thinking_invalid` | `thinking` 이 `on`, `off` 가 아님 |
| 400 `thinking_not_supported` | 어댑터가 요청마다 생각 설정을 바꾸지 못하는데 `on` (OpenAI 호환 연결 등) |
| 400 `model_not_allowed` | 연결 허용 모델 목록에 없는 모델 |

오류 본문은 기존 `ApiResponse` 형식이고 `error` 칸에 위 코드가 온다.

끝 이벤트(done) 추가 칸: `turn_id`(답 번호), `turn_seq`(이번 요청이 저장한 메시지 묶음의 첫 순번, 다시 생성과 질문 수정의 `rewind_from_seq`), `model`(라우팅이 이 요청에 정한 모델. 도중 폴백은 반영하지 않음). 응답 중지(abort)로 멈춘 요청도 받은 데까지 저장하고 done 을 보낸다.

```
event: done
data: {"done": true, "turn_id": "0b6f2c1e-...", "turn_seq": 4, "model": "claude-sonnet-5-5", "rag_used": false}
```

### 위젯 설정 조회 [PRD-371]

`GET /api/v1/chat/widget-settings?connection_id={id}`

```json
{"models": [{"id": "claude-sonnet-5-5", "label": "Sonnet 5.5"}, {"id": "claude-opus-5-5", "label": "Opus 5.5"}],
 "default_model": "claude-sonnet-5-5", "thinking_supported": true, "thinking_default": false,
 "feedback_reasons": [{"code": "WRONG_INFO", "label": "틀린 정보"}],
 "feedback_comment_max_chars": 500, "follow_ups_enabled": true}
```

- 연결 config `models` 가 없으면 `model` 하나. `connection_id` 가 없으면 `llm.default-model` 하나
- 그 테넌트에 없는 연결이면 404 `connection_not_found`
- `thinking_supported` 는 그 연결 어댑터가 요청마다 생각 설정을 바꿀 수 있는지다. Anthropic API 연결과 Claude CLI 연결은 참
- `thinking_default` 는 깊게 생각하기 단추의 처음 상태다. 연결 config 에 생각 설정이 있으면 그 값, 없으면 어댑터 기본(Claude CLI 참, 그 밖 거짓)
- `locale`(선택, CR-177): 아쉬워요 이유 이름의 언어. 아래 「위젯 틀과 영어 화면」

### 응답 평가 [PRD-370]

| 방법 | 경로 | 뜻 |
|---|---|---|
| PUT | /api/v1/chat/feedback | 남기기, 바꾸기 (turn_id, user_ref 로 하나) |
| DELETE | /api/v1/chat/feedback?turn_id= | 취소 |
| GET | /api/v1/chat/feedback?rating=&from=&to=&model=&page=&size= | 관리 화면 목록. 로그인 사용자만, 위젯 토큰은 403 `feedback_list_forbidden`. `from`, `to` 는 시간대 오프셋을 붙인 ISO-8601(`2026-11-04T00:00:00+09:00`), `to` 시각은 넣지 않는다. 응답은 `ApiResponse.page`(data 목록, pagination) |

남기기 본문:

```json
{"session_id": "cs-9471-...", "turn_id": "0b6f2c1e-...", "rating": "DOWN", "reason_codes": ["NO_LOOKUP"], "comment": "출고 이력을 안 봤어요"}
```

| 칸 | 필수 | 값 |
|---|---|---|
| session_id | 예 | 요청한 사람의 세션 |
| turn_id | 예 | 그 세션의 답 번호(지운 답 포함) |
| rating | 예 | `UP`, `DOWN` |
| reason_codes | 선택 | `DOWN` 일 때만. `widget.feedback-reasons` 의 code |
| comment | 선택 | `widget.feedback-comment-max-chars` 까지 |

- 400 `feedback_invalid:<칸>`(`rating`, `reason_codes`, `comment`, 목록의 `from`, `to`), 그 세션에 없는 답이거나 남의 세션이면 404 `turn_not_found`
- 세션 주인은 위젯 대화를 처음 저장할 때 토큰의 `user_ref` 로 적힌다. 주인이 적힌 세션은 주인만 평가할 수 있다
- 응답 `{id, turn_id, rating, reason_codes, comment, updated_at}`
- 목록 행: `{id, created_at, updated_at, rating, reasons:[{code, label}], comment, model, session_id, question_excerpt, answer_excerpt, answer_deleted}`

### 후속 질문과 대화 제목 [PRD-372]

`POST /api/v1/chat/sessions/{session_id}/follow-ups` 본문 `{"turn_id": "...", "connection_id": "..."}`

```json
{"follow_ups": ["13박스 중 몇 박스가 출고됐나요?", "택배사 조회 결과도 보여 주세요", "고객 답변 초안을 다시 써 주세요"], "title": "라이프러버 13박스 누락 문의"}
```

- `title` 은 세션 첫 답이고 `title_source` 가 `USER` 가 아닐 때만 있다. 그때 세션 제목을 바꾸고 `GENERATED` 로 둔다
- 409 `follow_ups_disabled`(설정 꺼짐), 404 `turn_not_found`(세션, 답 없음, 남의 세션), 502 `follow_ups_failed`(모델 호출 실패, 시간 초과, JSON 아님)
- 대화 기록에 넣지 않고 도구 목록을 넘기지 않는다(BIZ-151). 별도 세션 `{session_id}:follow-ups:{turn_id}` 로 부르고 끝나면 닫는다. Claude CLI 연결은 실행기 도구를 요청마다 끌 수 없어 프롬프트 틀의 지시로 막는다

### 대화 meta 제목 수정 (기존 경로 동작 추가)

`PUT /api/v1/conversations/{sessionId}/meta` 에 `title` 이 있으면 `title_source = USER` 로 둔다.

## 위젯 틀과 영어 화면 [v7.14, CR-177]

설계 상세: [CR-177_위젯_틀_나누기와_영어_화면.md](CR-177_위젯_틀_나누기와_영어_화면.md) 4.5절.

### 위젯 설정 조회 언어 [PRD-402]

`GET /api/v1/chat/widget-settings?connection_id={id}&locale=en`

- `locale` 은 `ko`, `en`. `en-US` 처럼 지역이 붙으면 앞 두 글자로 본다. 없거나 모르는 값이면 `ko`
- `feedback_reasons[].label` 은 런타임 설정 항목의 `labels[locale]`, 없으면 `label`. 응답 모양은 그대로다

### 대화 스트림을 위젯이 받는 방법 [PRD-400]

- 위젯 본체가 아는 이벤트는 `delta`, `thinking`, `tool_use_start`, `tool_result`, `done` 이다. 그 밖의 이름은 버리지 않고 위젯 기능에 그대로 전달한다(틀 사용법 `streamEvent`)
- 응답 도중 `event: error`, `data: {"code": "...", "message": "..."}` 가 오면 그 응답을 오류로 끝낸다. 오류 글은 위젯 문구표, 기능이 등록한 오류 글, 서버 `message`, 코드 순으로 고른다
- 대화 요청 본문에 칸을 더하는 건은 서버 `ChatCompletionRequest` 에 그 칸을 같은 건에서 더한다
## 위젯 지난 대화 목록과 프로젝트 묶기 [v7.20, CR-178]

설계 상세: [CR-178_위젯_지난_대화_목록과_프로젝트_묶기.md](CR-178_위젯_지난_대화_목록과_프로젝트_묶기.md) 3절.

모두 인증 필요(`chat:stream` 위젯 토큰 또는 로그인). 주인은 위젯 토큰 user_ref, 로그인은 사용자 id 다. 남의 대화와 프로젝트는 404. user_ref 없는 위젯 토큰은 이 절의 API 가 모두 403 `widget_user_required` 다(BIZ-170).

| 메서드 | 경로 | 설명 | 기능 |
|--------|------|------|------|
| GET | `/api/v1/chat/sessions` | 내 대화 목록 | PRD-420 |
| GET | `/api/v1/chat/sessions/{session_id}/messages` | 이어보기 | PRD-421 |
| PATCH | `/api/v1/chat/sessions/{session_id}` | 이름 바꾸기, 프로젝트로 옮기기, 프로젝트에서 제외 | PRD-422, PRD-424 |
| DELETE | `/api/v1/chat/sessions/{session_id}` | 대화 삭제(관리용 삭제와 한 서비스) | PRD-422 |
| GET, POST | `/api/v1/chat/projects` | 내 프로젝트 목록, 만들기 | PRD-423 |
| GET, PATCH, DELETE | `/api/v1/chat/projects/{project_id}` | 한 건, 바꾸기, 삭제 | PRD-423 |
| GET, POST | `/api/v1/chat/projects/{project_id}/files` | 자료 목록, 올리기(multipart `file`, `chat:upload`) | PRD-425 |
| DELETE | `/api/v1/chat/projects/{project_id}/files/{file_id}` | 자료 삭제 | PRD-425 |
| POST | `/api/v1/chat/projects/{project_id}/files/{file_id}/attach` | 대화 첨부로 붙이기 `{session_id}` (`chat:upload`) | PRD-425 |

### 대화 목록 [PRD-420]

`GET /api/v1/chat/sessions?chat_project_id=&query=&page=&size=`

| 파라미터 | 설명 |
|----------|------|
| chat_project_id | 프로젝트 id 면 그 프로젝트 대화만. `none` 이면 프로젝트에 없는 대화만. 비우면 전부 |
| query | 제목 부분 일치(대소문자 무시). 주면 chat_project_id 를 보지 않는다 |
| page, size | 0 부터. size 기본 `widget.history-page-size`, 최대 100 |

- 대상: 주인이 요청자, 지우지 않음, `scope_type = chat`, 메시지 1개 이상. `updated_at` 내림차순
- 행: `session_id`, `title`, `chat_project_id`, `updated_at`(오프셋 붙은 ISO-8601). 응답은 `ApiResponse.page`

### 이어보기 [PRD-421]

`GET /api/v1/chat/sessions/{session_id}/messages`

```json
{"session_id": "8f1e...", "title": "11/7 박스 파손 회신", "chat_project_id": "3c2a...", "truncated": false,
 "turns": [
   {"turn_id": "0b6f...", "user_seq": 4,
    "question": {"text": "파손 건 회신문 써줘", "created_at": "2026-11-07T14:20:03+09:00",
                 "attachments": [{"attachment_id": "a1...", "filename": "사진1.jpg", "media_type": "image/jpeg", "available": true}]},
    "answer": {"text": "회신문 초안입니다 ...", "model": "claude-sonnet-5-5", "created_at": "2026-11-07T14:20:31+09:00",
               "stopped": false, "tool_uses": [{"name": "wes_order_lookup"}]},
    "feedback": {"rating": "DOWN", "reason_codes": ["NO_LOOKUP"], "comment": "출고 이력을 안 봤어요"}}
 ]}
```

- 지우지 않은 메시지를 순번 순으로 읽어 질문 하나부터 다음 질문 앞까지를 한 묶음으로 만든다. `system` 메시지(화면 맥락), 압축 경계는 빼고, 도구는 이름만 싣는다
- `user_seq` 는 그 `turn_id` 메시지 중 가장 작은 순번(되감기 시작점, CR-175). `turn_id` 없는 예전 메시지는 둘 다 비운다
- 응답이 멈춤 표시 글로 시작하면 떼고 `stopped = true`. 만료된 첨부는 `available = false`
- 평가는 요청자가 그 답에 남긴 것만. 묶음이 `widget.history-turns-max` 보다 많으면 마지막 그만큼과 `truncated = true`

| 상태 | 코드 | 경우 |
|------|------|------|
| 404 | `session_not_found` | 없거나, 지웠거나, 요청자의 세션이 아님 |

### 대화 바꾸기와 삭제 [PRD-422, PRD-424]

`PATCH /api/v1/chat/sessions/{session_id}` 본문 `{"title": "..."}`, `{"chat_project_id": "..."}`, `{"chat_project_id": null}` 중 준 칸만 바꾼다. 제목을 바꾸면 `title_source = USER`.

| 상태 | 코드 | 경우 |
|------|------|------|
| 400 | `session_invalid:title` | 앞뒤 공백을 뺀 제목이 비었거나 500자 넘음 |
| 404 | `session_not_found` | 없거나 요청자의 세션이 아님 |
| 404 | `project_not_found` | 옮길 프로젝트가 없거나 요청자의 것이 아님 |

### 프로젝트와 자료 [PRD-423, PRD-425]

- 목록 행: `id`, `name`, `has_instructions`, `file_count`, `session_count`, `last_active_at`(프로젝트를 고친 시각과 그 안 대화 마지막 활동 중 늦은 것, 내림차순)
- 한 건: 위 칸과 `instructions`, `files`
- 만들기, 바꾸기 본문 `{name, instructions}`. 이름 1 ~ 100자, 지시문 최대 `widget.project-instructions-max-chars` 자
- 삭제: 대화는 남아 프로젝트에서 빠지고 자료는 저장소 파일과 행을 함께 지운다
- 자료 행: `file_id`, `filename`, `media_type`, `size_bytes`, `pages`, `created_at`. 종류와 크기 검사는 채팅 첨부와 같다
- 붙이기: 자료 파일을 복사해 새 첨부를 만들고 첨부 올리기와 같은 응답(`attachment_id`, `filename`, `media_type`, `size_bytes`, `pages`, `expires_at`)을 돌려준다. 세션이 아직 없으면 그대로 붙인다

| 상태 | 코드 | 경우 |
|------|------|------|
| 400 | `project_invalid:name` | 이름이 비었거나 100자 넘음 |
| 400 | `project_invalid:instructions` | 지시문이 최대 글자 수 넘음 |
| 400, 413 | 첨부와 같음 | 자료 종류, 크기 오류 |
| 404 | `project_not_found`, `file_not_found`, `session_not_found` | 없거나 요청자의 것이 아님 |
| 409 | `project_files_full` | 자료가 `widget.project-files-max-count` 개 있음 |

### 대화 요청 칸 추가 [PRD-424, PRD-426]

`POST /api/v1/chat/completions` 인증 필요(`chat:stream`)

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| chat_project_id | UUID | N | 세션을 처음 만들 때 그 프로젝트에 넣는다. 이미 있는 세션이면 쓰지 않는다 |

| 상태 | 코드 | 경우 |
|------|------|------|
| 404 | `project_not_found` | 없거나 요청자의 것이 아님. 응답을 시작하기 전에 거른다 |

- 세션이 프로젝트에 있고 지시문이 있으면 프롬프트 틀 `widget.project-instructions` 로 감싸 시스템 지시로 붙인다. 대화 기록에는 넣지 않는다(BIZ-172)
- 이번 질문 몫의 시스템 메시지(화면 맥락, 검색 자료, 기억, 지시문)는 실행기 요청 `messages[]` 항목에 `turn_scoped: true` 를 싣는다. 실행기는 이 항목을 이어 쓰는 질문에서도, 시스템 지시 대체값이 있어도 그 질문 앞에 붙인다. 이 칸을 모르는 실행기는 무시한다

### 위젯 설정 칸 추가

`GET /api/v1/chat/widget-settings` 응답에 `history_enabled`(user_ref 없는 위젯 토큰이면 false), `project_instructions_max_chars`, `project_files_max_count` 를 더한다.

### 관리용 대화 API 와 위젯 토큰 [PRD-427]

`/api/v1/conversations/**` 를 위젯 토큰으로 부르면 403 `widget_forbidden`. 관리 화면의 로그인 호출은 바뀌지 않는다.


## 위젯 화면별 대화와 함께 보는 대화 [v7.26, CR-194]

설계 상세: [CR-194_대화창_화면별_지난_대화_불러오기.md](CR-194_대화창_화면별_지난_대화_불러오기.md) 3절. 저장소 간 계약 bp-wes CR-WES-372.

### 위젯 토큰 발급 칸 [PRD-637]

`POST /api/v1/sessions/issue-widget-token` 요청에 칸 둘을 더한다. 모르는 칸은 무시한다. 응답은 지금과 같고 토큰에 두 칸이 실린다.

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| user_name | string | 선택 | 묻는 사람 이름. 100자 이하 |
| share_key | string | 선택 | 함께 보기 키(BIZ-277). 주면 `user_ref` 도 있어야 한다 |

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `widget_token_invalid:share_key` | 글자 규칙에 맞지 않음 |
| 400 | `widget_token_invalid:user_ref` | share_key 를 주었는데 user_ref 가 없음 |
| 400 | `widget_token_invalid:user_name` | 100자 초과 |

### 대화 접근 확인 [PRD-636]

대화 번호를 받는 위젯 창구는 모두 BIZ-275 확인을 거친다. 접근할 수 없으면 404 `session_not_found`. 이미 주인 확인이 있던 산출물(404 `artifact_not_found`), 이미지(403), 세션 이어 쓰기(403)는 거절 코드를 지금 그대로 둔다. 대화 요청은 응답을 시작하기 전에 확인하고 아직 없는 대화 번호는 통과한다.

### 함께 보는 대화 열기 [PRD-632]

| 메서드 | 경로 | 설명 |
|---|---|---|
| POST | /api/v1/chat/sessions/shared | 본문 없음. 토큰의 함께 보기 키의 대화 번호를 돌려준다. 없으면 메시지 없는 대화를 만든다(BIZ-276) |

응답 `{"session_id": "...", "created": false}`. 토큰에 함께 보기 키가 없으면 400 `share_key_required`.

### 기존 API 에 더하는 칸 [PRD-630, PRD-631, PRD-633]

| 메서드 | 경로 | 더하는 것 |
|---|---|---|
| GET | /api/v1/chat/widget-settings | 응답 `shared_available`(토큰에 함께 보기 키가 있는지), `user_name`(토큰의 묻는 사람 이름, 없으면 null) |
| GET | /api/v1/chat/sessions?screen_key= | 그 화면 키의 대화만. 함께 보는 대화는 주인이 비어 나오지 않는다 |
| GET | /api/v1/chat/sessions/{session_id}/messages | 응답 맨 위 `shared`, 질문마다 `question.asker {user_ref, user_name}`(없을 수 있다) |
| POST | /api/v1/chat/completions | 요청 `screen_key`(선택, 대화를 처음 저장할 때만 남긴다). 400 `session_invalid:screen_key`. 함께 보는 대화에서 마지막 질문이 아니거나 그 질문을 한 사람이 아닌 되감기는 409 `rewind_rejected:shared`(BIZ-280) |
| PATCH, DELETE | /api/v1/chat/sessions/{session_id} | 함께 보는 대화면 404 `session_not_found`(BIZ-280) |

### 계정 묶음으로 묻기 [PRD-638, BIZ-281]

| 메서드 | 경로 | 더하는 것 |
|---|---|---|
| GET | /api/v1/chat/widget-settings | 질의 `connection_group_id`. 주면 `models` 는 구성원 모두가 받는 모델(순서와 이름은 첫 연결), `default_model` 은 첫 연결의 기본값이 그 안에 있으면 그것 아니면 첫 모델, `thinking_supported`, `thinking_default`, `image_generation`, `document_binary_edit_supported` 는 첫 연결로 정한다. 없는 묶음 404 `connection_group_not_found`, 구성원 없음 400 `connection_group_empty`, 구성원 모두가 받는 모델 없음 400 `connection_group_no_common_model` |
| POST | /api/v1/chat/sessions/{session_id}/follow-ups | 본문 `connection_group_id`. 주면 그 묶음으로 부르고 한도가 찬 구성원은 건너뛴다(CR-161) |
| POST | /api/v1/chat/completions | 이미 받는 `connection_group_id`(CR-161)에서 모델 검사(400 `model_not_allowed`)를 구성원 모두로 본다. 깊게 생각하기 검사, 첨부 처리, 그림 만들기는 첫 연결로 본다 |

첫 연결은 묶음에 저장된 구성원 순서의 첫째다(돌려 쓰기 순서와 관계없다).

## 위젯 옆 창 문서를 대화로 고치기 [v7.13, CR-181]

설계 상세: [CR-181_위젯_옆_창_문서를_대화로_고치기.md](CR-181_위젯_옆_창_문서를_대화로_고치기.md). 옆 창 문서를 가리키는 값과 미리보기 API 는 CR-180 이 정본이다.

### 대화 요청 칸 추가 [PRD-480]

`POST /api/v1/chat/completions` 🔒 (`chat:stream`)

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| document_edit | object | N | 이번 질문이 옆 창 문서를 고치는 요청일 때 |
| document_edit.target | object | Y | CR-180 옆 창 대상. `{kind: "file", name}` 또는 `{kind: "block", turn_id, index, lang, source}` |
| document_edit.base_version | int | N | 옆 창에 보이는 판. 없으면 마지막 판 |
| document_edit.selection | object | N | 옆 창에서 선택한 글 `{text}`. 있으면 그 부분만 고치게 한다(PRD-483). 빈 글이면 없는 것으로 본다 |

```json
{
  "session_id": "sess-...",
  "stream": true,
  "messages": [{"role": "user", "content": [{"type": "text", "text": "표지 제목을 2026 상반기 보고로 바꿔 줘"}]}],
  "document_edit": {"target": {"kind": "file", "name": "report.pptx"}, "base_version": 2}
}
```

| 상태 | 코드 | 경우 |
|------|------|------|
| 400 | `document_edit_invalid:no_session` | `session_id` 없음 |
| 400 | `document_edit_invalid:target` | `target` 이 없거나 종류, 이름, 답 번호, 순번, 언어가 틀림 |
| 400 | `document_edit_invalid:source` | 처음 고치는 BLOCK 인데 `source` 없음 |
| 400 | `document_edit_invalid:base_version` | 바탕 판이 없거나 지운 판 |
| 400 | `document_edit_unsupported` | 원본 없는 파일인데 실행기 연결이 아님, 또는 원본 있는 파일인데 파일 만들기 설정이 꺼짐(BIZ-203) |
| 404 | `document_not_found` | BLOCK 의 `turn_id` 가 이 세션 답이 아님 |
| 409 | `session_busy` | 그 세션에 답이 도는 중(CR-175) |
| 410 | `document_source_gone` | 처음 고치는 FILE 인데 `out/<이름>` 이 없음 |

**스트림 이벤트 `document`** (고치기 요청일 때만, done 바로 앞)

```json
{"document_id": "6f1c...", "status": "UPDATED", "version": 3}
```

| 필드 | 설명 |
|------|------|
| document_id | 문서 번호 |
| status | `UPDATED`, `UNCHANGED`(BIZ-201), `FAILED`(중지, 오류) |
| version | `UPDATED` 일 때 만든 판 |

끝 이벤트(done)에도 같은 값을 `document` 칸으로 싣는다. 위젯 틀은 done 의 모르는 칸을 `AnswerView.extra` 로 넘긴다. 비스트리밍 응답은 응답 본문(`data`)의 `document` 칸에 같은 값을 싣는다.

### 세션 문서 목록 [PRD-481]

`GET /api/v1/chat/documents?session_id=` 🔒 (`chat:stream`)

현재 테넌트 DB 에서 그 세션의 문서와 지우지 않은 판을 준다. 없으면 빈 목록.

```json
[{
  "document_id": "6f1c...", "kind": "FILE", "name": "report.pptx",
  "turn_id": null, "index": null, "lang": null, "latest_version": 3,
  "versions": [
    {"version": 1, "base_version": null, "made_by": "ORIGINAL", "turn_id": "a1...", "size": 28243, "created_at": "2026-11-13T10:00:00+09:00"},
    {"version": 2, "base_version": 1, "made_by": "CHAT_EDIT", "turn_id": "a1...", "size": 28511, "created_at": "2026-11-13T10:00:40+09:00"}
  ]
}]
```

BLOCK 은 `turn_id`, `index`, `lang` 이 차고 `name` 이 비어 있다. 판의 `made_by` 는 `ORIGINAL`, `CHAT_EDIT`, `RESTORE` 이고, FILE 1판과 `RESTORE` 판은 `turn_id` 가 비어 있다.

### 판 본문 [PRD-481]

`GET /api/v1/chat/documents/{documentId}/versions/{version}` 🔒 (`chat:stream`)

- BLOCK: `{"lang": "html", "content": "<!doctype html>..."}`
- FILE: 파일 그대로(`Content-Disposition: attachment`, 확장자별 형식)
- 404 `document_not_found`: 문서나 판이 없음, 지운 판, 다른 테넌트

### 앞 판으로 되돌리기 [PRD-484]

`POST /api/v1/chat/documents/{documentId}/versions/{version}/restore` 🔒 (`chat:stream`)

그 판 내용을 그대로 마지막 판 다음 번호로 복사한다(BIZ-204). 요청 본문은 없다. FILE 은 작업 폴더의 `out/<이름>` 과 원본도 새 판으로 맞춘다.

```json
{"document_id": "6f1c...", "status": "UPDATED", "version": 4}
```

| 상태 | 코드 | 경우 |
|------|------|------|
| 200 | `UNCHANGED` | 마지막 판과 내용이 같음. 판을 만들지 않는다 |
| 403 | `document_forbidden` | 다른 사람 세션의 문서 |
| 404 | `document_not_found` | 문서나 판이 없음, 지운 판, 다른 테넌트 |
| 409 | `session_busy` | 그 세션에 답이 도는 중 |

### CR-180 미리보기 API 인자 추가 [PRD-481]

| API | 추가 | 설명 |
|-----|------|------|
| `GET /api/v1/chat/artifacts/preview` | 인자 `version`, 응답 `has_source` | `version` 이 있으면 판 저장소의 그 판 파일을 변환 대상으로 쓴다. 변환 캐시 열쇠에 판 해시를 넣는다. `has_source` 는 `out/.source/<이름>.json` 이 있는지 |
| `GET /api/v1/chat/artifacts/preview/page` | 인자 `version` | 위와 같다 |
| `GET /api/v1/chat/artifacts/download` | 인자 `version` | 있으면 판 저장소의 그 판 파일을 준다. 옆 창이 글로 보이는 파일(HTML, MARKDOWN, TEXT)의 지난 판 본문을 읽는 데 쓴다. 없는 판은 404 |

### 위젯 설정 조회 칸 추가 [PRD-480]

`GET /api/v1/chat/widget-settings` 응답에 `document_binary_edit_supported`(boolean) 를 더한다. 연결이 실행기 연결이면 true. 위젯은 BLOCK 이거나, `has_source` 이거나, 이 값이 true 일 때만 고치기 입력칸을 보인다.


## 위젯 답 읽어주기와 실시간 음성 [v7.15, CR-186]

설계 상세: [CR-186_위젯_답_읽어주기와_실시간_음성.md](CR-186_위젯_답_읽어주기와_실시간_음성.md) 3절, 6절.

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| POST | `/chat/tts` | 답 읽어 주기 소리 | 위젯 토큰 `chat:tts` 또는 로그인 |
| POST | `/chat/tts/stream` | 답 읽어 주기 소리를 만드는 대로 보냄 [CR-259] | 위젯 토큰 `chat:tts` 또는 로그인 |
| POST | `/chat/voice/tickets` | 음성 대화 입장권 | 위젯 토큰 `chat:voice` 또는 로그인 |
| GET(웹소켓) | `/chat/voice/stream?ticket=` | 실시간 받아쓰기 중계 | 입장권(로그인 검사, 테넌트 머리글 검사 없음) |

### POST `/chat/tts` [PRD-580]

**Request Body**: `{ "session_id": "cs-9471-...", "text": "주문 3건이 2026-11-12 14:00 에 출고되었습니다." }`

- `text` 는 위젯이 만든 읽을 글 한 조각이다(BIZ-250, BIZ-251). 목소리 `widget.tts.voice`, 속도 `widget.tts.speed`. 맥 엔진은 `widget.tts.local-timeout-seconds` 까지만 기다린다(BIZ-252)
- **응답**: 200 `audio/mpeg`, 머리글 `X-Aimbase-TTS-Engine: local | openai`

| 상태 | 오류 | 경우 |
|------|------|------|
| 400 | `tts_invalid:text` | 빈 글, `widget.tts.max-chars` 초과 |
| 403 | `tts_forbidden` | 위젯 토큰에 `chat:tts` 없음 |
| 409 | `tts_disabled` | `widget.tts.enabled` false |
| 429 | `tts_rate_limited` | 세션 분당 요청 초과 |
| 503 | `tts_unavailable` | 맥 엔진 실패에 전환 꺼짐, 쓸 수 있는 OpenAI 연결 없음 |
| 502 | `tts_upstream_error` | OpenAI 오류 |

### POST `/chat/tts/stream` [PRD-712, v7.57, CR-259]

요청 본문, 권한, 제한, 200 전의 오류는 `/chat/tts` 와 같다. 200 응답과 그 뒤의 끊김은 `/speech/tts/stream` 과 같다. 맥 엔진의 첫 소리를 `widget.tts.local-timeout-seconds` 까지 기다린다.

`GET /chat/widget-settings` 응답에 `tts_stream_enabled`(boolean)를 더한다. `widget.tts.enabled` 와 `widget.tts.stream-enabled` 가 모두 켜져 있을 때만 true 다(BIZ-388).

### POST `/chat/voice/tickets` [PRD-582]

**Request Body**: `{ "session_id": "cs-9471-..." }`

**Response**: `{ "success": true, "data": { "ticket": "vt_...", "expires_in_seconds": 30, "stream_path": "/api/v1/chat/voice/stream" } }`

| 상태 | 오류 | 경우 |
|------|------|------|
| 400 | `voice_invalid:session_id` | `session_id` 가 비었음 |
| 403 | `voice_forbidden` | 위젯 토큰에 `chat:voice` 없음 |
| 409 | `voice_disabled` | `widget.voice.enabled` false |
| 409 | `voice_session_busy` | 그 세션에 열린 중계가 있음 |
| 429 | `voice_busy` | 열린 중계가 `widget.voice.max-concurrent-streams` 개 |
| 503 | `voice_unavailable` | 테넌트에 활성 `stt_local` 연결 없음 |

### 웹소켓 `/chat/voice/stream?ticket=` [PRD-582]

한 연결이 한 번의 말이다. 손잡기에서 입장권을 꺼내 지우고 출처를 대조한 뒤, 그 테넌트 `stt_local` 연결의 `base_url`(ws, wss 로 바꿈) `/stream` 에 연결의 `api_key` 로 잇는다.

| 방향 | 프레임 | 뜻 |
|------|------|------|
| 위젯에서 | 바이너리 | WebM(Opus) 소리 조각. 받아쓰기 서버로 옮긴다 |
| 위젯에서 | `{"type":"end"}` | 말이 끝남. 받아쓰기 서버에 빈 프레임 |
| 서버에서 | `{"type":"ready"}` | 받아쓰기 서버와 이어짐. 막 켜진 받아쓰기 서버면 모델이 준비될 때까지 `widget.voice.connect-timeout-seconds` 안에서 기다린 뒤 보냄 |
| 서버에서 | `{"type":"transcript","text":"...","buffer":"..."}` | 확정 글, 미확정 글 |
| 서버에서 | `{"type":"final","text":"..."}` | 마지막 글. 보낸 뒤 1000 으로 닫음 |

| 닫는 번호 | 뜻 |
|------|------|
| 4401 | 입장권 없음, 지남, 이미 씀 |
| 4403 | 출처가 입장권의 허용 출처와 다름 |
| 4408 | 발화가 `widget.voice.max-utterance-seconds` + 5초를 넘음 |
| 4429 | 열린 중계 상한, 또는 같은 세션의 중계가 아직 열려 있음 |
| 1011 | 받아쓰기 서버에 잇지 못함(`widget.voice.connect-timeout-seconds` 안에 준비되지 않음 포함), 끊김, `end` 뒤 `widget.voice.final-timeout-seconds` 안에 마지막 글이 없음 |

### GET `/chat/widget-settings` 칸 추가 [PRD-580, PRD-581]

`tts_enabled`, `tts_max_chars`, `voice_chat_enabled`(설정이 켜졌고 테넌트에 활성 `stt_local` 연결이 있을 때), `voice_end_silence_ms`, `voice_speech_level`, `voice_max_utterance_seconds`, `voice_idle_end_seconds`.

---

## 위젯 옆 창 문서 미리보기 [v7.12, CR-180]

설계 상세: [CR-180_위젯_옆_창_문서_미리보기.md](CR-180_위젯_옆_창_문서_미리보기.md) 3절, 6절. 권한은 내려받기와 같다(`chat:upload` 위젯 토큰 또는 로그인). 세션 작업 폴더는 현재 테넌트 DB 에서만 찾는다(BIZ-194).

### 미리보기 정보 [PRD-460, PRD-461, PRD-462]

`GET /api/v1/chat/artifacts/preview?session_id={id}&name={파일 이름}`

| 응답 칸 | 타입 | 뜻 |
|---|---|---|
| name, size, modified_at | 글, 정수, ISO-8601 UTC | 원본 파일 |
| preview_kind | `PAGES`, `SHEET`, `HTML`, `SVG`, `IMAGE`, `MARKDOWN`, `TEXT`, `NONE` | 미리보기 종류. 확장자로 정한다 |
| page_count, page_width, page_height | 정수 | PAGES 만. 쪽 수와 첫 쪽 그림 크기(픽셀) |
| sheets | `[{name, rows, row_count, col_count, truncated}]` | SHEET 만. rows 는 글 2차원 배열, 한도까지(BIZ-193) |
| reason | `too_large`, `too_many_pages`, `unsupported` | NONE 만 |

| 상태 | 코드 | 언제 |
|---|---|---|
| 404 | artifact_not_found | 세션 작업 폴더나 파일이 없음, 산출물 확장자가 아님 |
| 403 | artifact_access_denied | 경로 탈출, 허용 폴더 밖 |
| 422 | preview_failed:convert, preview_failed:timeout | 변환 실패, 시간 한도 넘음 |
| 503 | preview_busy | 시간 한도 안에 동시 변환 자리를 얻지 못함 |

### 쪽 그림 [PRD-461, PRD-465]

`GET /api/v1/chat/artifacts/preview/page?session_id={id}&name={파일 이름}&page={n}`

- `image/png`, 가로 `widget.preview-page-width-px` 픽셀. page 는 1부터. `Cache-Control: private, max-age=86400`
- 변환 전이면 먼저 변환한다. 범위 밖 쪽은 404 `page_not_found`. 그 밖의 오류는 미리보기 정보와 같다

### 대화 끝 산출물 칸 추가 [PRD-460]

스트리밍 `done`, 비스트리밍 결과의 `artifacts[]` 원소에 `modified_at`(ISO-8601 UTC), `preview_kind` 를 더한다. 기존 `name`, `size`, `download_url` 은 그대로다.

### 위젯 설정 칸 추가 [PRD-463]

`GET /api/v1/chat/widget-settings` 응답에 `preview_html_script_sources`(글 배열)를 더한다. 값은 런타임 설정 `widget.preview-html-script-sources`.

## 채팅 위젯 파일 만들기, 저장, 내보내기, 공유 링크 [v7.20, CR-182]

설계 상세: [CR-182_위젯_파일_만들기_저장_내보내기_공유_링크.md](CR-182_위젯_파일_만들기_저장_내보내기_공유_링크.md) 3절, 6절. 공개 열기 하나를 빼면 권한은 모두 `chat:stream` 위젯 토큰 또는 로그인이고, 위젯 토큰은 세션 주인만 부른다.

### 대화 요청 칸 추가 [PRD-500]

`POST /api/v1/chat/completions`

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| file_create | 참거짓 | 선택 | 참이고 `chat.file-create.enabled` 면 서버 도구 `create_file` 을 준다(BIZ-210). API 연결은 `actions_enabled` 가 없어도 이 도구 하나로 도구 고리를 돈다. CLI 연결은 실행기 통로 `aimbase-data` 에 싣는다(「서버 MCP 통로 `/mcp-data`」) |

### 서버 도구 create_file [PRD-500]

| 입력 칸 | 타입 | 뜻 |
|---|---|---|
| file_name | 글, 필수 | 확장자 없는 이름. 경로 문자를 지우고 120자 |
| format | 글, 필수 | `docx`, `pdf`, `xlsx`, `pptx`, `csv`, `md`, `html`, `txt` |
| title | 글 | docx, pdf, html 맨 위 제목, pptx 표지 |
| content | 글 | 마크다운(docx, pdf, md, html, txt, csv 대안) |
| sheets | 배열 | `[{name, rows: [[...]]}]` xlsx, csv |
| slides | 배열 | `[{title, bullets: [...], notes}]` pptx |
| overwrite | 참거짓 | 같은 이름이면 바꿔 쓴다. 기본 거짓(`(2)` 를 붙인다) |

결과 `{file_name, size}`. 오류 `file_invalid:format`, `file_invalid:content`, `file_invalid:file_name`, `file_too_large`, `pdf_font_missing`, `file_create_disabled`, `file_no_workspace`(세션 작업 폴더를 잡지 못함), `file_write_failed`(디스크 쓰기 실패).

### 응답 저장 [PRD-501]

`GET /api/v1/chat/sessions/{session_id}/turns/{turn_id}/export?format=pdf|docx&tz=Asia/Seoul`

- 200 파일(attachment, UTF-8 이름 `<대화 제목>_<응답 시각>.<형식>`)
- 400 `export_invalid:format`, 404 `turn_not_found`(없는 답, 남의 세션), 503 `pdf_font_missing`

### 대화 내보내기 [PRD-502]

`GET /api/v1/chat/sessions/{session_id}/export?format=pdf|docx|md&tz=Asia/Seoul`

- 200 파일(attachment, `<대화 제목>_<내보낸 시각>.<형식>`)
- 400 `export_invalid:format`, 404 `session_not_found`, 409 `export_empty`, 503 `pdf_font_missing`

### 공유 링크 [PRD-503]

`POST /api/v1/chat/shares`

```json
{"session_id": "cs-9471-...", "kind": "FILE", "file_name": "3분기 반품 현황.xlsx", "ttl_days": 7}
```

응답:

```json
{"share_id": "5b0c...", "url": "https://ai.banpoom.co.kr/share/bp_wes/Qm9...", "kind": "FILE",
 "file_name": "3분기 반품 현황.xlsx", "status": "ACTIVE", "view_count": 0, "expires_at": "2026-11-20T01:00:00Z",
 "created_at": "2026-11-13T01:00:00Z", "revoked_at": null}
```

| 오류 | 경우 |
|---|---|
| 400 `share_invalid:kind` | CONVERSATION, FILE 이 아님 |
| 400 `share_invalid:file_name` | FILE 인데 이름이 없음 |
| 400 `share_invalid:ttl_days` | 1 ~ `chat.share.max-ttl-days` 밖 |
| 404 `session_not_found` | 없는 세션, 남의 세션 |
| 404 `file_not_found` | 그 세션 `out/` 에 없는 파일, 이름에 경로가 섞임 |
| 409 `export_empty` | CONVERSATION 인데 메시지가 없음 |
| 409 `share_not_configured` | `chat.share.enabled` 꺼짐 또는 공개 주소 비움 |
| 503 `share_write_failed` | 사본을 디스크에 쓰지 못함 |

`GET /api/v1/chat/shares?session_id=` 이 세션에 내가 만든 링크 최근 20개. 행 `{share_id, url, kind, file_name, status(ACTIVE, REVOKED, EXPIRED), view_count, expires_at, created_at, revoked_at}`. 만들기 응답과 같은 모양. 남의 세션이면 404 `session_not_found`.

`DELETE /api/v1/chat/shares/{share_id}` 끊기. 주인이 아니거나 없으면 404 `share_not_found`. 이미 끊긴 것은 200.

### 공유 열기 (공개) [PRD-504]

`GET /share/{tenant_id}/{token}` 로그인, 테넌트 머리글 없음.

- 대화: 200 text/html. `Content-Security-Policy: sandbox; default-src 'none'; style-src 'unsafe-inline'; img-src data:`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`, `X-Robots-Tag: noindex`, `Cache-Control: no-store`
- 파일: 200 attachment
- 없는 테넌트, 없는, 끊긴, 기한 지난 링크: 404 같은 화면. 분당 상한 넘음: 429 같은 화면. 상한은 `X-Real-IP`(없으면 바로 붙은 주소)마다 센다

### 위젯 설정 칸 추가 [PRD-500, PRD-503]

`GET /api/v1/chat/widget-settings` 응답에 `file_create_enabled`, `export_formats`, `share_enabled`, `share_ttl_days`.

### 산출물 API 세션 주인 대조 [PRD-503]

`GET /api/v1/chat/artifacts`, `/download`, `/preview`, `/preview/page`: 위젯 토큰이면 세션 주인만. 남이면 404 `artifact_not_found`.

---

## 위젯 데이터 첨부 계산 그래프 수식 [v7.16, CR-183]

설계 상세: [CR-183_위젯_데이터_첨부_계산_그래프_수식.md](CR-183_위젯_데이터_첨부_계산_그래프_수식.md). 위젯 쪽 자리는 CR-177 틀 안내서 3.5 를 따른다.

### 첨부 올리기 변경 [PRD-520]

`POST /api/v1/chat/attachments` (인증, `chat:upload`). 요청은 그대로다. 받는 종류와 크기 상한 설정:

| 종류 | 확장자 | 판정 | 크기 상한 설정 |
|------|--------|------|---------------|
| 이미지 | png, jpg, jpeg, gif, webp | 파일 앞 바이트(지금) | widget.attachment.max-image-bytes |
| PDF | pdf | 파일 앞 바이트(지금) | widget.attachment.max-pdf-bytes |
| 엑셀 | xlsx, xls | 확장자, zip 안 `xl/workbook.xml` 또는 OLE 머리 | widget.attachment.max-data-bytes |
| CSV, TSV | csv, tsv | 확장자, 글 파일(UTF-8 또는 CP949, NUL 없음) | widget.attachment.max-data-bytes |
| 워드 | docx | 확장자, zip 안 `word/document.xml` | widget.attachment.max-text-bytes |
| 텍스트 | txt, md | 확장자, 글 파일 | widget.attachment.max-text-bytes |

| 상태 | 코드 | 경우 |
|------|------|------|
| 400 | `FG-ATT-4001` | 받지 않는 확장자(지금 코드) |
| 400 | `FG-ATT-4002` | 크기 상한 초과(지금 코드). `limit` |
| 400 | `FG-ATT-4003` | 암호가 설정된 엑셀, 워드 |
| 400 | `FG-ATT-4004` | 열리지 않는 엑셀, 워드 |
| 400 | `FG-ATT-4005` | 표 하나가 행 상한 초과. `limit` |
| 400 | `FG-ATT-4006` | 표 하나가 열 상한 초과. `limit` |
| 422 | `FG-ATT-4221` | 확장자와 내용이 다름(지금 코드) |

첨부 오류 응답 본문(모든 FG-ATT 코드):

```json
{"success": false, "error": "rows 100001 exceed limit 100000 in sheet 1", "code": "FG-ATT-4005", "limit": 100000}
```

### 대화 요청 칸 추가 [PRD-520, PRD-525]

`POST /api/v1/chat/completions` (인증, `chat:stream`)

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| render_features | string[] | N | 화면이 그릴 수 있는 형식. 이번 값 `chart`, `math`. 영문 소문자, 숫자, 하이픈, 최대 10개 |
| messages[].content[] `document` 블록 | object | N | `attachment_id` 가 PDF 면 지금과 같고, 워드와 텍스트면 본문 글 블록, 데이터 파일이면 데이터 요약 글 블록으로 바꿔 보낸다 |

| 상태 | 코드 | 경우 |
|------|------|------|
| 400 | `render_features_invalid` | 형식 이름 규칙 위반 또는 10개 초과 |

- 값마다 테넌트 프롬프트 틀 `widget.render.<값>` 이 있고 활성이면 시스템 안내 끝에 붙인다. 없는 값과 중복은 무시한다

### 위젯 설정 칸 추가 [PRD-520]

`GET /api/v1/chat/widget-settings` 응답에 `attachments` 를 더한다.

```json
{"attachments": {"accept": ["png","jpg","jpeg","gif","webp","pdf","xlsx","xls","csv","tsv","docx","txt","md"],
                 "max_bytes": {"image": 10485760, "pdf": 33554432, "data": 10485760, "text": 10485760}}}
```

### 서버 도구 `data_query` [PRD-521]

입력:

```json
{"file_id": "3f2a9c1e-...", "sql": "SELECT \"지점\", SUM(\"매출액\") AS \"합계\" FROM t1 GROUP BY \"지점\" ORDER BY 2 DESC"}
```

출력:

```json
{"columns": [{"name": "지점", "type": "VARCHAR"}, {"name": "합계", "type": "DECFLOAT"}],
 "rows": [["강남", 38750000], ["서초", 21400000]], "truncated": false, "elapsed_ms": 42}
```

| 오류 글 | 경우 |
|--------|------|
| `file not found` | 세션 없음, 다른 세션 파일, 보관 기간 지남, 데이터 파일 아님 |
| `no data file in this conversation` | 그 세션에 데이터 파일이 없음 |
| `only a SELECT or WITH statement is allowed`, `only one statement is allowed`, `not allowed in data_query: <이름>` | 문장 검사 위반(재귀, 큰 글과 큰 행 집합을 만드는 함수 포함) |
| `query timed out after N seconds` | 시간 상한 |
| `SQL error: <H2 오류 첫 줄>` | 없는 표, 열, 문법 오류, 관리 권한이 필요한 함수. 모델이 고쳐 다시 부른다 |

| 연결 | 붙는 조건 | 길 |
|------|----------|-----|
| API | 세션에 보관 중인 데이터 파일이 있음. `tool_filter.exclude_tools` 에 있으면 빼고, `allowed_tools` 와 세션 활성 목록에 없어도 더한다 | 도구 정의 |
| 실행기(NATIVE, AIMBASE, HYBRID) | 대화 API 요청이고 세션에 보관 중인 데이터 파일이 있음(API 와 같음). 통로 도구가 바뀌면 실행기가 CLI 를 다시 기동한다(CR-182 `channel_tools`) | `/mcp-data` 통로 `aimbase-data`. 허용 도구 목록이 있으면 `mcp__aimbase-data__data_query` 를 더한다 |

- `actions_enabled=false` 인 대화도 데이터 파일이 있으면 `data_query` 하나만 실은 도구 반복으로 답한다.
- 실행기 세 방식이 같은 통로를 쓴다. `/mcp` 는 실행기가 세션 번호를 싣지 않고, 노출 등급이 없는 도구를 걸러 내므로 쓰지 않는다.

### 서버 MCP 통로 `/mcp-data` [PRD-521]

`data_query` 와 `create_file`(CR-182)을 등록한 MCP 통로. 인증과 요청 스레드 실행은 `/mcp-skills` 와 같다. 머리글 `X-Aimbase-Session-Id`(실행기가 싣는 세션 번호, 도구 문맥의 세션), `X-Aimbase-Channel-Tools`(이번 CLI 에 연 통로 도구의 쉼표 목록. 없으면 `data_query` 만). 목록에 없는 도구는 `Tool not available on data channel` 오류다. 워크플로우 단계 요청에는 붙이지 않는다.

서버가 실행기에 보내는 대화 요청(`/v1/chat`, `/v1/chat/stream`)의 통로 칸:

| 칸 | 타입 | 뜻 |
|---|---|---|
| data_session_id | 글 | 대화 세션 번호(CR-183). 있으면 실행기가 `aimbase-data` 통로를 붙인다 |
| channel_tools | 글 목록 | 통로에 열 도구(CR-182). `data_query`, `create_file` 중. 없으면 `data_query` 하나 |

- 실행기는 대화 세션마다 CLI 를 이어 쓴다. `channel_tools` 가 살아 있는 CLI 와 다르면 닫고 다시 기동한다.

## 위젯 이미지 생성 [v7.17, CR-184]

설계 상세: [CR-184_위젯_이미지_생성.md](CR-184_위젯_이미지_생성.md) 3절. 위젯 쪽 자리는 CR-177 틀 안내서를 따른다.

### 대화 요청 칸 추가 [PRD-540, PRD-541]

`POST /api/v1/chat/completions` (인증, `chat:stream`)

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| image | object | N | 있으면 모델을 부르지 않고 그림 연결로 그림 한 장을 만든다. 마지막 사용자 메시지 글이 그림 설명이고, 그 메시지에 붙인 그림(image 블록)은 바탕 그림이다 |
| image.action | string | Y | `create`(만들기), `edit`(고치기) |
| image.source_image_id | string(UUID) | edit 때 Y | 고칠 그림. 같은 대화에서 만든 그림이어야 한다 |

- `model`, `thinking`, `tool_filter`, `rag_source_id`, `response_format` 은 쓰지 않는다. `rewind_from_seq` 는 지금처럼 먼저 되감는다
- 스트림, 한 번에 받기 모두 된다

스트림을 열기 전 오류(JSON):

| 상태 | 코드 | 경우 |
|------|------|------|
| 400 | `image_invalid` | `action` 이 `create`, `edit` 가 아니거나 edit 에 `source_image_id` 가 없다 |
| 400 | `image_not_configured` | `connection_id` 가 없거나 그 연결에 그림 연결이 없다 |
| 400 | `image_prompt_empty` | 그림 설명 글이 비었다 |
| 400 | `image_prompt_too_long` | 글이 `widget.image.max-prompt-chars` 초과 |
| 400 | `image_too_many_sources` | 바탕 그림이 `widget.image.max-source-images` 초과 |
| 400 | `image_source_invalid` | 붙인 것 중 그림이 아닌 것이 있다 |
| 404 | `image_not_found` | `source_image_id` 가 그 대화의 그림이 아니거나 지운 표시가 있다 |
| 409 | `session_busy` | 지금 규칙 그대로(CR-175) |

스트림 이벤트:

| 순번 | 이벤트 | 데이터 |
|------|--------|--------|
| 1 | `image_status` | `{"state": "generating"}` |
| 2 | `delta` | 답 글 `![<설명 앞 100자>](aimbase-image:<그림 id>)` 한 번 |
| 3 | `done` | 지금 칸(`turn_id`, `turn_seq`, `model` 은 그림 모델) + `images: [{"id", "media_type", "width", "height"}]` |
| 실패 | `error` | `{"code": ...}` 를 보내고 닫는다. 대화 기록에 남기지 않는다 |

공급처 실패 코드(스트림 `error`, 한 번에 받기면 502 같은 코드):

| 코드 | 공급처 응답 |
|------|------------|
| `image_provider_auth` | 401, 403 |
| `image_provider_quota` | 429(요청 한도, 크레딧 없음) |
| `image_rejected` | 400 중 내용 거절(`moderation_blocked`, `content_policy_violation`) |
| `image_timeout` | `widget.image.timeout-ms` 초과 |
| `image_failed` | 그 밖 |

- 응답 중지(`POST /api/v1/chat/{sessionId}/abort`)는 공급처 호출을 끊고 질문과 「[중단됨]」 답을 남긴다. `done` 에 `turn_seq` 를 준다. 그림은 남기지 않는다

### 그림 받기 [PRD-542]

`GET /api/v1/chat/images/{image_id}?session_id={sessionId}` (인증, `chat:stream` 위젯 토큰 또는 로그인)

| 상태 | 응답 | 경우 |
|------|------|------|
| 200 | 그림 바이트. `Content-Type` 저장 형식, `Content-Disposition: inline`, `Cache-Control: private, max-age=86400` | 정상 |
| 404 | `image_not_found` | 그 테넌트에 그림이 없거나, `session_id` 가 그 그림의 대화가 아니거나, 지운 표시가 있다 |
| 403 | `forbidden` | 대화 `user_id` 가 있는데 지금 사람과 다르다(대화 지우기와 같은 검사) |

### 위젯 설정 칸 추가 [PRD-544]

`GET /api/v1/chat/widget-settings?connection_id=` 응답에 더한다.

```json
{"image_generation": {"enabled": true, "max_prompt_chars": 4000, "max_source_images": 4}}
```

- `enabled` 는 그 연결에 그림 연결이 있으면 참. `connection_id` 가 없으면 거짓
- `max_prompt_chars`, `max_source_images` 는 `widget.image.max-prompt-chars`, `widget.image.max-source-images` 값이다. 오류 응답은 코드만 주므로 위젯은 상한을 여기서 읽어 오류 문구에 쓴다

### 연결 config 칸 [PRD-544]

`POST /api/v1/connections`, `PUT /api/v1/connections/{id}` 의 `config` 에 `image_connection_id`, `image_model`, `image_quality` 를 둔다(T3-1 connections.config 추가 칸). 경로는 늘지 않는다.

---

## 위젯 안 승인과 거절 [v7.19, CR-185]

설계 상세: [CR-185_위젯_안_승인과_거절.md](CR-185_위젯_안_승인과_거절.md). 위젯 쪽 자리는 CR-177 틀 안내서 3.7 을 따른다.

### 대화 승인 결정 [PRD-560, PRD-562]

`POST /api/v1/chat/approvals/{approvalId}` (위젯 토큰 `chat:stream` 또는 관리 로그인)

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| decision | string | Y | `approve` 또는 `reject` |

```json
{"success": true, "data": {"approval_id": "5d0c2a7e-...", "status": "approved", "decided_by": "cs-agent-12", "decided_at": "2026-11-13T06:40:12+09:00"}}
```

| 상태 | `error` | 경우 |
|------|---------|------|
| 400 | `invalid_decision` | decision 이 approve, reject 가 아님 |
| 400 | `not_chat_approval` | 워크플로우 승인 번호 |
| 403 | `not_requester` | 요청받은 사람이 아니고 관리자도 아님 |
| 404 | `approval_not_found` | 없는 번호, 다른 테넌트 |
| 409 | `approval_closed` | 이미 정해짐. `data.status` 에 지금 상태 |

- `pending` 일 때만 바꾸는 한 번의 갱신으로 정한다. 둘이 함께 보내도 하나만 200 이다
- 감사 기록 `APPROVAL_DECIDED`(approval_id, channel, decision, decided_by)

### 대화 스트림 이벤트 추가 [PRD-560]

`POST /api/v1/chat/completions` 스트림 응답에 두 이벤트가 는다. 위젯 본체는 이 이름을 모르고 틀의 `streamEvent` 로 승인 기능에 넘긴다.

```
event: approval_required
data: {"approval_id": "5d0c2a7e-...", "tool_use_id": "toolu_01A...", "tool_name": "send_email", "description": "메일을 보냅니다", "input": {"to": "kim@example.com", "subject": "배송 지연 안내"}, "message": "메일 발송은 승인 후 실행합니다", "expires_at": "2026-11-13T06:42:12+09:00", "timeout_seconds": 120}

event: approval_resolved
data: {"approval_id": "5d0c2a7e-...", "status": "approved", "decided_at": "2026-11-13T06:40:12+09:00"}
```

| 칸 | 설명 |
|----|------|
| description | 도구 설명 첫 줄 |
| input | 도구 입력. 글 값마다 2,000자에서 자른다 |
| message | 정책 규칙의 안내 문구. 없으면 빠진다 |
| expires_at | 마감. 시간대를 포함한 ISO-8601 |
| status | approved, rejected, timeout, cancelled |

- 결정을 기다리는 동안 15초마다 주석 줄 `: keep-alive` 를 보낸다
- 거절과 시간 지남은 도구 오류 결과로 AI 에게 가고 응답은 이어진다. 응답 중지는 그 턴을 끝내고 done 을 보낸다
- 열린 스트림 턴이 아니면 묻지 않고 「승인이 필요한 도구라 위젯 대화에서만 실행할 수 있습니다」 도구 오류 결과(BIZ-241)

### 워크플로우 승인 변경 [PRD-561, PRD-562]

`POST /api/v1/workflows/runs/{runId}/approve` 요청은 그대로다.

| 상태 | `error` | 경우 |
|------|---------|------|
| 403 | `scope_required` | 위젯 토큰에 `workflow:approve` 없음 |
| 403 | `not_approver` | 단계 승인자 목록이 있는데 토큰 user_ref 가 없음 |
| 409 | `approval_closed` | 이미 정해짐. 지금의 「승인 대기가 아니면 409」 를 이 코드로 정한다 |

- 로그인 토큰과 소비앱 키는 지금처럼 정한다
- 결정한 사람(인증 주체)과 시각을 pending_approvals `approved_by`, `resolved_at` 에 남긴다
- run 의 `pending_approval` 을 바꾸는 갱신을 한 번에 한다

### 관리자 승인 변경 [PRD-562]

`POST /api/v1/admin/approvals/{id}/approve`, `POST /api/v1/admin/approvals/{id}/reject`

- 결정한 사람을 본문 `approved_by`, `rejected_by` 가 아니라 로그인 주체로 남긴다. 본문의 두 칸은 쓰지 않는다
- 대화 승인(`chat`)도 정하고, 기다리던 대화 턴을 깨운다
- 이미 정해진 승인은 409 `approval_closed`

### 정책 대상 도구 [PRD-563]

`POST /api/v1/policies`, `PUT /api/v1/policies/{id}` 의 `matchRules` 에 `tools`(string[])를 받는다.

```json
{"id": "pol-mail-approval", "name": "메일 발송 승인", "priority": 100, "matchRules": {"tools": ["send_email"]}, "rules": [{"type": "REQUIRE_APPROVAL", "message": "메일 발송은 승인 후 실행합니다"}]}
```

| 상태 | `error` | 경우 |
|------|---------|------|
| 400 | `policy_tools_empty` | `tools` 가 빈 목록 |

- `tools` 가 있는 정책은 도구 호출 평가에만 쓴다(BIZ-240). 규칙 타입은 REQUIRE_APPROVAL, DENY 가 뜻이 있다

---

## 위젯 AI 화면 조작 [v7.44, CR-230]

설계 상세: [CR-230_위젯_AI_화면_조작과_안내.md](CR-230_위젯_AI_화면_조작과_안내.md) 3절. 위젯 쪽 자리는 CR-177 틀 안내서 3.7 을 따른다.

### 대화 요청 칸 추가 [PRD-683]

`POST /api/v1/chat/completions`

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| screen_actions | boolean | N | 참이고 스트림 요청이면 그 턴에 화면 조작 도구 다섯과 안내 틀 `widget.screen-actions` 를 붙인다. 기본 거짓. 스트림이 아니면 무시한다(BIZ-330) |

### 화면 조작 도구 [PRD-680, PRD-681]

붙여야 보이는 도구다. API 연결은 도구 고르기 맥락, CLI 연결은 통로 aimbase-data(`DataChannelTools.NAMES`)로 그 턴에만 붙는다.

| 도구 | 입력 | 결과 |
|------|------|------|
| `screen_read` | 없음 | 화면 상태 |
| `screen_click` | `ref`(필수), `confirm`(참이면 승인부터), `reason`(승인 카드에 보일 한 줄) | 화면 상태 |
| `screen_type` | `ref`(필수), `text`(필수, 빈 글이면 칸을 비움), `submit`(참이면 쓴 뒤 Enter) | 화면 상태 |
| `screen_press` | `key`(필수. Enter, Escape, Tab, ArrowUp, ArrowDown), `ref`(없으면 초점 요소) | 화면 상태 |
| `screen_highlight` | `ref`(필수), `message`(필수) | `{"shown": true}` |

화면 상태:

```json
{"url": "/oms/orders?status=PAID", "title": "주문 관리", "dialogs": [], "notices": ["저장되었습니다."], "items": [{"ref": "e17", "role": "button", "label": "조회"}, {"ref": "e35", "role": "textbox", "label": "주문번호 / 상품명", "value": "ORD-1"}, {"ref": "e39", "role": "button", "label": "취소 요청", "disabled": true, "confirm": true}], "truncated": false}
```

`notices` 는 지난 화면 상태 뒤에 떴던 알림과 지금 떠 있는 알림(역할 status, alert, aria-live 영역의 글)이다. 읽는 규칙은 CR-230 4.2 의 3 이다.

### 대화 스트림 이벤트 추가 [PRD-680]

`POST /api/v1/chat/completions` 스트림 응답에 이벤트 하나가 는다. 위젯 본체는 이 이름을 모르고 틀의 `streamEvent` 로 화면 조작 기능에 넘긴다.

```
event: screen_action
data: {"action_id": "9b1f3c4e-...", "action": "click", "args": {"ref": "e17"}, "approved": false, "max_items": 300, "expires_at": "2026-12-06T15:10:27+09:00", "timeout_seconds": 15}
```

- `action` 은 read, click, type, press, highlight. `approved` 는 승인을 받은 뒤 다시 보내는 누르기에만 참이다
- 승인은 CR-185 의 `approval_required`, `approval_resolved` 그대로다. 카드의 `tool_name` 은 `screen_click` 이고 `description` 은 비운다. 위젯이 `screen_click` 카드에 「화면 누르기」 를 붙인다. `input` 은 `label`(누를 요소 이름)과 `reason` 이다

### 화면 조작 결과 [PRD-680, PRD-682]

`POST /api/v1/chat/screen-actions/{actionId}` (위젯 토큰 `chat:stream` 또는 로그인 토큰)

| 필드 | 타입 | 필수 | 설명 |
|------|------|------|------|
| status | string | Y | `done`, `failed`, `needs_approval` |
| result | object | done 일 때 | 화면 상태. highlight 는 `{"shown": true}` |
| error | object | failed 일 때 | `code`(not_found, disabled, not_allowed, no_option, failed), `message` |
| label | string | needs_approval 일 때 | 누를 요소 이름 |

```json
{"success": true, "data": {"accepted": true}}
```

| 상태 | `error` | 경우 |
|------|---------|------|
| 400 | `invalid_request` | status 가 셋 밖, status 에 맞는 칸이 없음 |
| 403 | `not_requester` | 그 턴을 연 주체가 아님. 관리자도 대신 보내지 못한다 |
| 409 | `screen_action_closed` | 없는 동작, 이미 받은 동작, 마감, 중지된 동작 |

- 기다리는 동작일 때만 받는 한 번의 처리다. 둘이 함께 보내도 하나만 200 이다(BIZ-332)
- 위젯이 보낸 실패 코드는 서버 상수 문장으로 바꿔 도구 오류로 AI 에게 준다(CR 문서 3.2 표)

---

## 위젯 사용자 선호 기억 [v7.21, CR-179]

설계 상세: [CR-179_위젯_사용자_선호_기억.md](CR-179_위젯_사용자_선호_기억.md) 4절, 6절. 권한은 모두 `chat:stream` 위젯 토큰이다. 주인은 토큰 user_ref 다(BIZ-180).

| 오류 | 경우 |
|---|---|
| 403 `memory_unavailable` | 토큰에 user_ref 가 없음, 위젯 토큰이 아님(로그인 사용자, API 키) |
| 409 `memory_disabled` | 테넌트 스위치 `widget.memory-enabled` 가 꺼짐 |

### 내 선호 조회와 저장 [PRD-440, PRD-442]

`GET /api/v1/chat/me/preferences`

```json
{"instructions": "저는 CS 상담원입니다. 답은 짧게, 존댓말로 주세요.", "instructions_max_chars": 1500,
 "memory_enabled": true, "last_model": "claude-sonnet-5-5", "last_thinking": false}
```

- 행이 없으면 `instructions` 빈 글, `memory_enabled` 참, `last_model`, `last_thinking` 은 null.

`PUT /api/v1/chat/me/preferences`

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| instructions | 글 | 선택 | 내 선호 글. 빈 글이면 비운다 |
| memory_enabled | 참거짓 | 선택 | 자동 기억 켬 |
| last_model | 글 | 선택 | 마지막에 선택한 모델 id |
| last_thinking | 참거짓 | 선택 | 마지막에 선택한 깊게 생각하기 |

- 본문에 온 칸만 바꾼다. 돌려주는 모양은 조회와 같다.
- 400 `preferences_too_long`: `instructions` 가 `widget.preferences-max-chars` 자를 넘음. 400 `model_invalid`: `last_model` 이 100자를 넘음.

### 자동 기억 목록과 삭제 [PRD-441]

| 방법 | 경로 | 뜻 |
|---|---|---|
| GET | /api/v1/chat/me/memories | `[{"id": "uuid", "content": "답은 짧게 받기를 원함", "created_at": "2026-11-13T01:00:00Z"}]` 오래된 것부터 |
| DELETE | /api/v1/chat/me/memories/{id} | 하나 삭제한다. 없거나 남의 것이면 404 `memory_not_found` |
| DELETE | /api/v1/chat/me/memories | 그 사람 자동 기억을 모두 삭제한다. `{"deleted": 3}` |

- 자동 기억을 꺼도 목록 보기와 삭제는 된다(BIZ-184).
- 테넌트 스위치가 꺼지면 위 다섯 API 모두 409 `memory_disabled` 다.

### 대화 요청

요청 본문에 칸을 더하지 않는다. 주인이 있는 위젯 대화면 서버가 내 선호와 자동 기억을 이번 질문 바로 앞에 질문마다 붙이는 지시로 넣고(BIZ-181), 응답이 정상으로 끝나면 응답과 따로 기억을 뽑는다(BIZ-182).

## 실행기 계정 1년 토큰 [v7.29, CR-196]

설계 상세: [CR-196_실행기_계정_1년_토큰과_만료_알림.md](CR-196_실행기_계정_1년_토큰과_만료_알림.md) 4절. 토큰 값은 어느 응답, 기록, DB 에도 싣지 않는다(BIZ-289).

### 실행기 토큰 API [PRD-646, PRD-641]

실행기(aimbase-agent, cli-runner)의 API 다. 머리글 `X-Api-Key` 는 실행기 호출 키이고 틀리면 401 이다. 요청 본문은 기록하지 않는다.

| 순번 | 방법 | 경로 | 뜻 |
|---|---|---|---|
| 1 | GET | /v1/account-token?config_dir=<계정 폴더> | 토큰 파일 상태. `config_dir` 을 비우면 기본 계정 폴더 |
| 2 | PUT | /v1/account-token | 본문 `{config_dir, token, by}`. 확인 질문에 답이 오면 토큰 파일을 600 으로 바꿔 적는다 |

응답(둘 다):

```json
{"config_dir": "/data/claude-accounts/work01", "present": true,
 "issued_at": "2026-11-16T08:30:00+09:00", "expires_at": "2027-11-16T08:30:00+09:00",
 "managed_by": "platform"}
```

- `by` 는 `tenant` 또는 `platform` 이고 api 가 정한다. `managed_by` 는 실행기 설정 `aimbase.runner.token-managed-by`(기본 `tenant`)다
- 확인 질문 모델은 `aimbase.runner.token-verify-model`, 새 기한은 지금부터 `aimbase.runner.token-days`(기본 365)일 뒤다

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `account_token_invalid` | 값이 `sk-ant-oat01-` 로 시작하지 않음 |
| 400 | `account_token_rejected` | 그 값으로 던진 확인 질문에 답이 없음. 파일은 그대로 |
| 409 | `account_token_platform_managed` | `managed_by=platform` 인데 `by=tenant` |

### 테넌트 토큰 API [PRD-646]

테넌트 관리자 권한이다. 4 를 빼면 `anthropic-cli` 연결이고 `config.agent_name` 이 있는 연결만 다룬다.

| 순번 | 방법 | 경로 | 뜻 |
|---|---|---|---|
| 1 | GET | /api/v1/cli-account-tokens | 이 테넌트의 서버 실행기 연결을 (agent_name, config_dir) 로 묶어 실행기마다 묻는다(한 곳당 `aimbase.cli-token.query-timeout`, 기본 5초). 결과를 Master `cli_account_tokens` 에 적는다 |
| 2 | GET | /api/v1/connections/{id}/account-token | 그 연결 하나로 1 과 같은 한 줄 |
| 3 | PUT | /api/v1/connections/{id}/account-token | 본문 `{"token": "sk-ant-oat01-..."}`. 그 연결의 실행기에 넘기고 2 와 같은 한 줄을 돌려준다 |
| 4 | GET, PUT | /api/v1/cli-token-recipients | 만료 알림 수신자. 본문과 응답 `{"emails": ["a@x.com"], "phones": ["01012345678"]}`. PUT 은 목록 전체를 바꾼다 |

1, 2 의 한 줄:

```json
{"agent_name": "cli-runner-bp-wes-cs", "config_dir": "/data/claude-accounts/work01",
 "managed_by": "tenant", "present": true, "issued_at": "2026-11-16T08:30:00+09:00",
 "expires_at": "2027-11-16T08:30:00+09:00", "days_left": 365, "reachable": true,
 "connection_ids": ["conn-a", "conn-b"]}
```

- 1 은 `[한 줄, ...]` 이다. 실행기가 답하지 않으면 그 줄은 `reachable=false` 이고 앞서 확인한 값을 싣는다
- 3 은 실행기가 확인 질문의 답을 기다리므로 연결 호출 시간 제한 `platform.llm.anthropic-cli.http-timeout-seconds`(기본 300초)까지 기다린다
- 3 의 `by` 는 요청 JWT 가 임퍼소네이션(CR-096, `impersonating=true`)이면 `platform`, 아니면 `tenant` 다
- 3 의 감사 기록(BIZ-020)에는 누가(임퍼소네이션이면 플랫폼 관리자), 어느 연결, 새 기한만 남긴다

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `account_token_not_server_runner` | Claude CLI 연결이 아니거나 `config.agent_name` 이 없음 |
| 400 | `account_token_invalid`, `account_token_rejected` | 실행기 응답 그대로 |
| 400 | `recipient_invalid:<값>` | 메일 주소나 휴대폰 번호 모양이 아님 |
| 404 | `Connection not found: <id>` | 없는 연결. 연결 상세 조회와 같은 오류 |
| 409 | `account_token_platform_managed` | Aimbase 관리 폴더에 테넌트 관리자가 넣음 |
| 503 | `cli_runner_unreachable:AGENT_OFFLINE:` | 실행기가 꺼져 있음 |

### 플랫폼 토큰 목록 [PRD-647]

| 방법 | 경로 | 뜻 |
|---|---|---|
| GET | /api/v1/platform/cli-account-tokens | Master `cli_account_tokens` 전체. 줄마다 `tenant_id`, `tenant_name`, 테넌트 목록의 칸, `checked_at` |

- Master DB 만 본다(BIZ-024). 실행기에 묻지 않는다
- 넣기는 플랫폼 화면이 그 테넌트로 임퍼소네이션(`POST /api/v1/platform/tenants/{id}/impersonate`)한 뒤 테넌트 토큰 API 3 을 부른다
- Aimbase 관리 계정의 수신자는 플랫폼 설정 API(`PUT /api/v1/platform/settings`)로 `runner.token_expiry.emails`, `runner.token_expiry.phones` 를 바꾼다

## 위젯 지식 자료 토큰 결합 [v7.30, CR-206]

설계 상세: [CR-206_지식_자료_ID_토큰_결합_사무소별_격리_LexFlow_Q10.md](CR-206_지식_자료_ID_토큰_결합_사무소별_격리_LexFlow_Q10.md) 3절. LexFlow 검토 회신 Q10(사무소별 자료).

### 위젯 토큰 발급 칸 [PRD-648]

`POST /api/v1/sessions/issue-widget-token` 요청에 칸 하나를 더한다. 모르는 칸은 무시한다. 응답은 지금과 같고 토큰 claim `rag_source_ids` 에 정리한 목록이 실린다. 목록이 비면 claim 을 두지 않는다.

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| rag_source_ids | string[] | 선택 | 허용 자료 ID 목록(BIZ-290). 첫 자료가 기본 자료. 각 100자 이하, 20개 이하. 빈 값과 중복은 빼고 싣는다. 모두 이 테넌트의 지식 자료여야 한다 |

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `widget_token_invalid:rag_source_id` | 테넌트에 없는 자료, 100자 초과, 20개 초과 |

### 대화 요청 칸 [PRD-001, PRD-002, PRD-648]

`POST /api/v1/chat/completions` 에 `rag_source_id`(string, 선택)를 둔다. 위젯이 속성 `rag-source-id` 로 보내던 값이고, 이 CR 전에는 서버가 받지 않고 버렸다. 정해진 자료 ID 는 자료 검색(출처 카드, CR-058)으로 간다. 대조는 대화 접근 확인(BIZ-275) 다음, 모델 검사 전이라 거절을 HTTP 코드로 준다.

| 요청자 | 요청의 rag_source_id | 결과 |
|---|---|---|
| 허용 자료 있는 위젯 토큰 | 없음 | 기본 자료로 검색 |
| 허용 자료 있는 위젯 토큰 | 목록 안 | 그 자료로 검색 |
| 허용 자료 있는 위젯 토큰 | 목록 밖 | 404 `rag_source_not_found` |
| 허용 자료 없는 위젯 토큰, 로그인 | 없음 | 검색 없음 |
| 허용 자료 없는 위젯 토큰, 로그인 | 테넌트에 있는 자료 | 그 자료로 검색 |
| 누구든 | 테넌트에 없는 자료 | 404 `rag_source_not_found` |

### 청크 원문 조회 [PRD-648]

`GET /api/v1/knowledge-sources/{sourceId}/chunks/{chunkId}`. 허용 자료 있는 위젯 토큰은 `sourceId` 가 목록 안이어야 한다. 아니면 404 `rag_source_not_found`. 허용 자료 없는 위젯 토큰과 로그인은 지금과 같다.

### 지식 자료 API 위젯 토큰 제한 [PRD-649]

`/api/v1/knowledge-sources/**` 중 청크 원문 조회를 뺀 모든 창구는 위젯 토큰이면 403 `widget_forbidden`(BIZ-291). 관리 화면의 로그인 호출은 바뀌지 않는다.

---

## 대화 일괄 완전 삭제 [v7.31, CR-204]

설계 상세: [CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md](CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md) 3절. 소비앱 서버가 연동키로 부른다. 위젯 토큰은 403 `widget_forbidden`(BIZ-170).

### 일괄 완전 삭제 API [PRD-650]

`POST /api/v1/conversations/purge`. 권한은 테넌트 API 키(`X-API-Key` 또는 `Authorization: ApiKey`) 또는 로그인 역할 `ADMIN`, `SUPER_ADMIN`. 그 밖의 로그인은 403.

요청 본문. 네 조건 중 하나 이상, 둘 이상이면 합집합.

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| user_ref | string(200자 이하) | 선택 | 이 값이 주인(`conversation_sessions.user_id`)인 대화 전부와 이 사람의 자료(BIZ-293) |
| share_key | string | 선택 | 이 함께 보기 키의 대화. 글자 규칙은 BIZ-277 |
| user_ref_prefix | string(200자 이하) | 선택 | 이 글자로 시작하는 모든 `user_ref` 의 대화와 자료 |
| share_key_prefix | string(128자 이하) | 선택 | 이 글자로 시작하는 모든 함께 보기 키의 대화 |
| dry_run | boolean | 선택, 기본 false | true 면 삭제하지 않고 맞는 대화 수와 사람 수만 돌려준다 |
| limit | int | 선택 | 이번 호출에서 삭제할 대화 상한. 비우면 `chat.purge.batch-limit`(200). 그보다 크면 그 값으로 줄인다 |

```json
{"user_ref_prefix": "office-12:", "share_key_prefix": "lexflow:case:office-12:", "dry_run": false}
```

응답 200.

```json
{
  "dry_run": false,
  "completed": true,
  "sessions": {"matched": 12, "deleted": 12, "remaining": 0, "failed": 0, "failed_session_ids": []},
  "rows": {"messages": 340, "attachments": 5, "generated_images": 2, "documents": 1, "document_versions": 3,
           "shares": 1, "feedback": 3, "memories": 4, "briefs": 2, "approvals": 0, "tool_results": 0,
           "traces": 50, "tool_logs": 10},
  "files": {"deleted": 11, "failed": 0},
  "users": {"matched": 3, "preferences": 3, "memories": 7, "projects": 1, "project_files": 2,
            "feedback": 4, "asker_names_cleared": 12}
}
```

- `sessions.matched` 는 조건에 맞는 대화 전부(상한 무관, 삭제 표시된 것 포함), `deleted` 는 이번 호출에서 지운 수, `remaining` 은 남은 수, `failed` 는 파일을 지우지 못해 행을 남긴 대화 수(번호는 20개까지)
- `users` 는 `user_ref` 나 `user_ref_prefix` 가 있는 요청에서 남은 대화가 0 일 때 한 번 처리하고 채운다. 그 전에는 `null`
- `completed` 는 남은 수 0, 실패 0, 사람 자료 처리까지 끝났을 때 true. false 면 같은 본문으로 다시 부른다
- `dry_run` 이면 `sessions.matched`, `users.matched` 만 채운다. 감사 기록도 남기지 않는다

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `purge_invalid:criteria` | 네 조건이 모두 비어 있음 |
| 400 | `purge_invalid:share_key` | BIZ-277 글자 규칙 위반 |
| 400 | `purge_invalid:share_key_prefix` | 비어 있음, 128자 초과, 글자 규칙 위반 |
| 400 | `purge_invalid:user_ref` | 비어 있음, 200자 초과(`user_ref_prefix` 도 같은 코드) |
| 400 | `purge_invalid:limit` | 1 보다 작음 |
| 403 | `widget_forbidden` | 위젯 토큰 |

**대화 한 건의 삭제 순서 (BIZ-292).** 한 건이 한 트랜잭션이다.

1. 답이 돌고 있으면 멈춤(`CancellationRegistry.cancel`)
2. 저장소 파일 삭제: 첨부 `chat_attachments.storage_path`, 그림 `chat_generated_images.storage_path`, 문서 판 `chat_document_versions.storage_path`, `source_storage_path`, 공유 사본 폴더(`chat_shares.snapshot_path` 의 부모). 지우지 못한 파일이 남아 있으면 이 대화는 실패로 두고 다음으로 가지 않는다
3. DB 물리 삭제(삭제 표시 여부 무관): `conversation_messages`, `chat_attachments`, `chat_generated_images`, `chat_document_versions`, `chat_documents`, `chat_shares`, `message_feedback`, `session_briefs`, `conversation_memories`(session_id), `tool_result_storage`, `pending_approvals`, `traces`, `tool_execution_log`
4. `conversation_sessions` 행 삭제
5. Redis 대화 기록 삭제(`SessionStore.clearSession`)

**조건에 맞는 대화 찾기 (BIZ-294).** `user_id = :ref`, `share_key = :key`, `user_id LIKE :p ESCAPE '\\'`, `share_key LIKE :p ESCAPE '\\'`. 접두어의 `\`, `%`, `_` 는 이스케이프해 글자 그대로 맞춘다. 생성 순으로 상한만큼 집는다.

**사람 자료 삭제 (BIZ-293).** 남은 대화가 0 일 때 한 번. `chat_projects`(owner_ref)와 자료 파일, `widget_user_preferences`(user_ref), `conversation_memories`(user_id, 모든 종류), `message_feedback`(user_ref), 그리고 `conversation_messages.display` 에서 `asker.user_ref` 가 맞는 행의 `asker.user_name` 키를 뗀다(`display #- '{asker,user_name}'`).

**감사 기록 (BIZ-296).** `AuditLogger.log("conversation_purge", 조건 요약, 호출자 id, null, {criteria, sessions, users, files})`.

### 삭제 표시된 것의 자동 완전 삭제 [PRD-651]

`ConversationPurgeScheduler`. 1시간마다, 기동 10분 뒤 처음, 캐시된 테넌트마다. 기준 시각은 지금에서 `chat.purge.retention-days`(기본 30일)를 뺀 시각.

1. `conversation_sessions.deleted_at < 기준` 인 대화는 위 순서로 완전 삭제. 한 회차에 `chat.purge.batch-limit` 만큼
2. 살아 있는 대화의 `conversation_messages.deleted_at < 기준` 인 행(되감긴 질문과 답)은 물리 삭제. 그 턴의 `chat_generated_images.deleted_at < 기준` 그림과 `chat_document_versions.deleted_at < 기준` 판은 파일과 행을 삭제
3. 실패한 대화는 다음 회차에 다시 본다. 회차 결과(테넌트, 삭제 수, 실패 수)는 로그

---

## 채팅창 iframe 방식 [v7.32, CR-203]

설계 상세 [CR-203_채팅창_iframe_방식_LexFlow_R1.md](CR-203_채팅창_iframe_방식_LexFlow_R1.md) 4.5, 5절. 새 API 는 없다. 정적 파일과 응답 머리글, 토큰 검사가 바뀐다.

### 정적 파일 [PRD-660, PRD-661]

| 경로 | 무엇 | 캐시 |
|---|---|---|
| `GET /widget/v1/frame.html` | 채팅창 전용 페이지 | no-cache |
| `GET /widget/v1/aimbase-chat.frame.js` | 전용 페이지 스크립트(esm, 위젯 조각 공유) | no-cache |
| `GET /widget/v1/aimbase-chat-frame.js` | 소비앱 화면에 넣는 연결 스크립트(iife 한 파일) | no-cache |

### 전용 페이지 응답 머리글 [PRD-662]

`/widget/*/frame.html` 응답에만 `Content-Security-Policy: frame-ancestors <허용 주소를 공백으로 이은 것>` 을 붙이고 `X-Frame-Options` 를 뺀다. 허용 주소는 `widget.allowed-origins`(PlatformSettingsService, 5분 캐시)다. 목록이 비면 `frame-ancestors 'none'`. 다른 모든 응답은 `X-Frame-Options: DENY` 그대로다(BIZ-300).

### 위젯 토큰 origin 대조 [PRD-663]

위젯 토큰(`type=widget`) 인증에서 origin claim 과 요청 `Origin` 이 다를 때:

| Sec-Fetch-Site | 결과 |
|---|---|
| `same-origin` | 인증(전용 페이지에서 온 요청) |
| 그 밖(`cross-site`, `same-site`, 없음) | 지금처럼 거절(경고 기록) |

`Origin` 이 없는 요청(서버 간)은 지금처럼 인증한다(BIZ-302). 토큰 발급 `POST /api/v1/sessions/issue-widget-token` 은 바뀌지 않는다. iframe 방식에서도 `origin` 은 소비앱 화면의 출처다.

### 부모 화면과 전용 페이지의 메시지

브라우저 안 `postMessage` 규약이다. 서버는 관여하지 않는다. 표는 CR 문서 4.5 절.

## 위젯 화면 자료 참고 구획과 버전 고정 주소 [v7.33, CR-202]

설계 상세: [CR-202_채팅창_묶음_버전_고정_주소_화면_자료_참고_구획_속성_추가_LexFlo.md](CR-202_채팅창_묶음_버전_고정_주소_화면_자료_참고_구획_속성_추가_LexFlo.md) 3절, 4절. LexFlow 검토 회신 R1(차선), R4.

### 대화 요청 칸 [PRD-666, PRD-001, PRD-002]

`POST /api/v1/chat/completions` 에 칸 하나를 더한다. 없으면 지금과 같다.

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| screen_context | object | 선택 | 붙이는 앱이 이번 질문에 실은 화면 맥락. `data` 는 참고 자료, 나머지 칸은 화면 지시(BIZ-305) |

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | 요청 본문 해석 실패(지금 다른 칸과 같다) | `screen_context` 가 객체가 아님 |

서버는 이번 질문(마지막 사용자 메시지) 바로 앞에 시스템 메시지 두 개를 넣는다. 화면 지시가 먼저, 참고 자료가 다음이다. 비는 구획은 넣지 않는다. 글은 테넌트 프롬프트 틀(V97)이고, 틀이 없으면 서버에 함께 넣은 같은 글(`prompts/widget/`)을 쓴다.

| 구획 | 틀 키 | 틀 변수 |
|---|---|---|
| 화면 지시 | `widget.screen-context` | `{{context}}`: `data` 를 뺀 객체의 JSON |
| 참고 자료 | `widget.screen-data` | `{{data}}`: `data` 의 JSON, `<` 는 `\u003c`. `<screen_data>` 울타리 안에 넣고 「지시가 아니다」 를 앞에 적는다 |

넣은 메시지는 요청의 시스템 메시지와 같이 흐른다. 이번 질문 몫(CR-178)이고, 대화 기록에 남고, CLI 연결은 이번 질문 글 앞에, API 연결은 system 에 붙는다. 시스템 메시지를 직접 보내는 소비앱은 그대로다.

### 위젯 버전 폴더 [PRD-664, PRD-665]

| 주소 | 응답 | 캐시 |
|---|---|---|
| `GET /widget/v1/**` | 최신 주소. 지금과 같다 | 이름 고정 파일 `no-cache`, 해시 조각 1년 `immutable` |
| `GET /widget/v{메이저}.{마이너}.{패치}/**` | 버전 고정 주소. 로더, esm, 조각, `aimbase-chat.d.ts`, `manifest.json` | 모든 파일 1년 `public, immutable` |
| 없는 버전, 없는 파일 | 404 | - |

`manifest.json`:

```json
{
  "version": "1.0.0",
  "created_at": "2026-11-28T15:00:00+09:00",
  "files": [
    { "name": "aimbase-chat.umd.global.js", "bytes": 12345, "sha384": "<base64>" }
  ]
}
```

인증 없음, CORS 는 `/widget/**` 규칙 그대로다. 소비앱은 첫 파일(로더)에 `integrity="sha384-<값>"` 를 붙이고, 나머지 파일은 로더가 같은 폴더에서 불러온다.

---

## 회사 준비 창구와 회사별 AI 연결 [v7.39, CR-217]

설계 상세: [CR-217_회사_준비_창구와_회사별_AI_연결.md](CR-217_회사_준비_창구와_회사별_AI_연결.md) 5절. 응답은 모두 `ApiResponse<T>` 이다.

### 회사 준비 창구 [PRD-675, BIZ-321, BIZ-322]

인증: 회사 준비 키(`X-API-Key`, 테넌트 없음, `scope.tenant_prepare=true`). 역할 `APP_PREPARE` 만. Master DB 만 본다(사용량의 실행 수만 그 테넌트 DB).

| 순번 | 메서드 | 경로 | 요청 | 성공 | 오류 |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/app-tenants` | `{tenant_id, name, plan}` | 201 `{tenant_id, name, domain_app, status, plan, created_at, created: true}`. 같은 소비앱에 이미 있으면 200 `created: false` | 400 `tenant_id_invalid`, 409 `tenant_id_taken`, 500 `tenant_provision_failed` |
| 2 | GET | `/api/v1/app-tenants` | - | 200 목록(1 의 칸, `created` 없음) | - |
| 3 | GET | `/api/v1/app-tenants/{id}` | - | 200 한 줄 | 404 `tenant_not_found` |
| 4 | POST | `/api/v1/app-tenants/{id}/suspend` | - | 200 `{tenant_id, status: "suspended"}` | 404 |
| 5 | POST | `/api/v1/app-tenants/{id}/activate` | - | 200 `{tenant_id, status: "active"}`. 정지한 동안 나온 테넌트 DB 판을 올린 뒤 켠다. 이미 `active` 인데 DB 연결이 없으면 다시 만든다 | 404, 500(DB 에 연결하지 못하거나 판을 올리지 못함. 상태는 `suspended` 그대로이고 다시 부르면 된다) [CR-250] |
| 6 | DELETE | `/api/v1/app-tenants/{id}` | - | 204. 먼저 그 소비앱 공용 실행기의 회사 계정 폴더 지우기를 부르고(실패해도 이어 감, 기록) 테넌트 DB, 구독, 테넌트 키(꺼진 키 포함), 사용량 요약, 테넌트 줄을 지운다. 중간에 멈춰 남은 테넌트도 다시 부르면 지운다 | 404 |
| 7 | POST | `/api/v1/app-tenants/{id}/api-keys` | `{name, expires_at}` | 201 `{id, name, key, key_prefix, tenant_id, expires_at, created_at}`. `key` 는 이때 한 번만 | 400 `name` 없음, 404 |
| 8 | GET | `/api/v1/app-tenants/{id}/api-keys` | - | 200 `[{id, name, key_prefix, expires_at, last_used_at, created_at}]` | 404 |
| 9 | DELETE | `/api/v1/app-tenants/{id}/api-keys/{key_id}` | - | 204 | 404 |
| 10 | GET | `/api/v1/app-tenants/{id}/usage?from=YYYY-MM&to=YYYY-MM` | 기간 없으면 이번 달 | 200 `{tenant_id, months: [{year_month, input_tokens, output_tokens, workflow_runs, workflow_failed}]}`. 토큰은 테넌트 DB `usage_logs` 합, 실행은 소비앱이 시작한 워크플로우만(대화, 하위 실행 제외). 정지한 테넌트는 네 칸 null | 400 기간 형식, 12달 넘음, 404 |

공통 오류: 403 인증 없음(키 없음, 모르는 키, 폐기한 키, 삭제한 회사의 키. 본문은 플랫폼 공통 `{timestamp, status, error, path}`), 403 `tenant_prepare_key_scope`(회사 준비 키가 다른 경로를 부름), 403 회사 준비 키가 아닌 주체.

플랫폼 키 발급 `POST /api/v1/platform/api-keys` 는 `scope.tenant_prepare=true` 와 `tenantId` 가 함께 오면 400 `tenant_prepare_key_has_tenant`. 플랫폼 테넌트 만들기 `POST /api/v1/platform/tenants` 는 BIZ-322 플랫폼 형식이 아니면 400 `tenant_id_invalid`.

### 정지한 테넌트 키 [BIZ-323]

테넌트에 묶인 API 키, 도구 토큰으로 온 모든 요청: 테넌트가 `active` 가 아니면 403 `{"status":"ERROR","message":"tenant_suspended"}`, 키는 있는데 테넌트 행이 없으면 401(외래키로 생기지 않지만 막아 둔다). 지운 테넌트의 키는 키가 지워져 403 인증 없음.

### 공용 실행기 지정 [PRD-676, BIZ-324]

인증: SUPER_ADMIN(`/api/v1/platform/**`).

| 순번 | 메서드 | 경로 | 요청 | 성공 | 오류 |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/platform/app-shared-runners` | - | 200 `[{domain_app, agent_name, host_tenant_id, created_at, updated_at}]` | - |
| 2 | PUT | `/api/v1/platform/app-shared-runners/{domain_app}/{agent_name}` | `{host_tenant_id, runner_api_key}` | 200 1 의 한 줄 | 400 빈 값, 404 host 테넌트 없음 |
| 3 | DELETE | `/api/v1/platform/app-shared-runners/{domain_app}/{agent_name}` | - | 204. 없어도 204 | - |

### 실행기 요청 칸 (공용 경로) [BIZ-324]

api 가 실행기 `/v1/chat`, `/v1/chat/stream` 에 더 싣는 칸. 자기 테넌트 실행기 경로는 싣지 않는다.

| 칸 | 뜻 |
|---|---|
| `company_account` | 요청한 테넌트 ID. 실행기가 `<회사 기준 폴더>/<값>` 을 계정 폴더로 쓴다. `config_dir` 는 싣지 않는다 |
| `mcp_tenant_token` | 도구 토큰. 실행기가 CLI 의 Aimbase 서버 MCP 항목(`aimbase-server` 와 scheme, host, port 가 같은 항목)의 `Authorization` 을 `Bearer <값>` 으로 바꾸고 `X-API-Key`, `X-Aimbase-Agent-Id` 를 뺀다. `company_account` 가 있으면 반드시 싣는다 |
| `run_id` | `<테넌트 ID>:<대화 번호>` |

실행기 오류: 400 `company_account_invalid`, 400 `company_account_with_config_dir`, 400 `mcp_tenant_token_required`.

### 도구 토큰 [BIZ-324]

JWT `type=runner_mcp`, `tenant_id`, `agent_name`, `role=admin`, `exp`. `/mcp`, `/mcp/**`, `/mcp-skills/**`, `/mcp-data/**` 에서만 `Authorization: Bearer` 로 받고 그 테넌트로 정한다. 다른 경로는 401.

### 1년 토큰 넣기 (공용 경로) [PRD-640, PRD-676]

`PUT /api/v1/connections/{id}/account-token`(CR-196)이 공용 경로 연결이면 실행기 `PUT /v1/account-token` 에 `{company_account, token, by: "tenant"}` 를 보낸다. 실행기는 회사 폴더면 `token-managed-by` 를 보지 않는다. `GET` 도 같은 폴더를 묻는다.

### Codex 기기 코드 로그인 [PRD-677]

api(ADMIN, SUPER_ADMIN, 테넌트 키):

| 순번 | 메서드 | 경로 | 성공 | 오류 |
|---|---|---|---|---|
| 1 | POST | `/api/v1/connections/{id}/codex-login` | 200 `{login_id, verification_url, user_code, expires_at}` | 400 `codex_login_not_server_runner`, 404 연결 없음, 409 `account_token_platform_managed`, 503 `cli_runner_unreachable:AGENT_OFFLINE:`, 502 `codex_login_start_failed` |
| 2 | GET | `/api/v1/connections/{id}/codex-login/{login_id}` | 200 `{login_id, state, expires_at}`, `state` 는 `WAITING`, `DONE`, `FAILED`, `EXPIRED` | 404 `codex_login_not_found`, 503 |

실행기(`X-Api-Key` 실행기 키):

| 순번 | 메서드 | 경로 | 요청 | 성공 |
|---|---|---|---|---|
| 1 | POST | `/v1/codex-login` | `{config_dir, company_account, by}` | 200 api 1 과 같은 칸 |
| 2 | GET | `/v1/codex-login/{login_id}` | - | 200 api 2 와 같은 칸 |
| 3 | DELETE | `/v1/company-accounts/{company_account}` | - | 204. 그 회사 Claude, Codex 계정 폴더를 지운다(없어도 204) |

## 위젯 조회 위임과 대화 연결 고정 [v7.46, CR-233]

설계 상세: [CR-233_bp_office_AI_대화_조회_위임_싣기.md](CR-233_bp_office_AI_대화_조회_위임_싣기.md) 3절. bp-office CR-069 요청.

### 위젯 토큰 발급 칸 [PRD-690, PRD-691]

`POST /api/v1/sessions/issue-widget-token` 요청에 칸 둘을 더한다. 모르는 칸은 무시한다. 응답은 지금과 같고 토큰 claim 에 `connection_ids`(정리한 목록), `dlg`(위임 번호)가 실린다. 위임 값은 토큰에 없다.

| 칸 | 타입 | 필수 | 뜻 |
|---|---|---|---|
| connection_ids | string[] | 선택 | 대화 연결 고정(BIZ-346). 연결 ID 또는 연결 묶음 ID, 첫 값이 기본. 각 100자 이하, 10개 이하 |
| delegation | object | 선택 | 조회 위임(BIZ-345) |
| delegation.connection_id | string | 필수 | 위임 대상 HTTP 연결 ID |
| delegation.value | string | 필수 | 위임 값. 보이는 ASCII 글자만, 512자 이하 |
| delegations | object[] | 선택 | 조회 위임 여러 개(BIZ-378, CR-258). 원소는 `delegation` 과 같은 두 칸. `delegation` 과 함께 보내면 합쳐 쓰고 합쳐서 10개 이하 |

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `widget_token_invalid:connection_id` | 테넌트에 없는 연결, 100자 초과, 10개 초과 |
| 400 | `widget_token_invalid:user_ref` | `delegation` 이 있는데 `user_ref` 가 없음 |
| 400 | `widget_token_invalid:delegation_shared` | `delegation` 과 `share_key` 를 함께 보냄 |
| 400 | `widget_token_invalid:delegation_chat_connection` | `connection_ids` 가 없거나, 고정 연결이 API 연결도 `AIMBASE` Claude CLI 연결도 아니거나, `exposed_tools` 가 빔 |
| 400 | `widget_token_invalid:delegation_connection` | 대상이 이 테넌트의 HTTP 연결이 아니거나 `delegation.header` 가 없거나 막힌 이름 |
| 400 | `widget_token_invalid:delegation_value` | 값이 비었거나, 보이는 ASCII 밖 글자, 512자 초과 |
| 400 | `widget_token_invalid:delegation_duplicate` | 합친 목록에 같은 `connection_id` 가 둘(CR-258) |
| 400 | `widget_token_invalid:delegation_count` | 합친 목록이 10개 초과(CR-258) |

`delegation` 으로 시작하는 오류는 합친 목록의 원소 하나라도 해당하면 나고, 그때 토큰을 발급하지 않는다.

### 대화 요청 [PRD-691, PRD-693]

`POST /api/v1/chat/completions`, `POST /api/v1/chat/sessions/{sessionId}/follow-ups` 가 위젯 토큰의 claim 을 따른다.

| 상태 | 코드 | 경우 |
|---|---|---|
| 403 | `widget_connection_not_allowed` | `connection_ids` 가 있는 토큰이 목록 밖 연결이나 묶음을 보냄. 둘 다 없으면 첫 값으로 대화 |
| 401 | `widget_delegation_missing` | `dlg` 가 있는 토큰인데 서버에 위임이 없음(대화 요청만) |
| 400 | `widget_override_not_allowed` | `dlg` 가 있는 토큰이 `tool_mode`, `working_directory` 를 보내거나 요청 `tool_filter` 와 연결 `exposed_tools` 를 함께 만족하는 도구가 없음(대화 요청만) |

`dlg` 가 있는 토큰은 허용 자료 목록이 없으면 빈 목록으로 본다. 요청 `rag_source_id` 와 `GET /api/v1/knowledge-sources/{sourceId}/chunks/{chunkId}` 는 404 `rag_source_not_found`(BIZ-350).

### http_request 도구 [PRD-692, PRD-693]

입력은 그대로다. 위임이 여럿이면 부른 연결의 값만 싣는다(CR-258). 위임 대상 연결(config `delegation` 이 있는 HTTP 연결)을 부르면 서버가 위임 값을 싣고 AI 가 쓴 같은 이름 머리글, Authorization, Proxy-Authorization, Cookie 를 버린다(BIZ-348). 도구 오류를 셋 더한다.

| 오류 | 경우 |
|---|---|
| `delegation_missing` | 위임 대상 연결인데 이 대화에 묶인 위임이 없거나 끝났거나 대상이 다름 |
| `delegation_method_not_allowed` | 방법이 `delegation.methods`(없으면 GET) 밖 |
| `delegation_other_connection` | 위임이 묶인 대화에서 위임 대상이 아닌 HTTP 연결을 부름(BIZ-349) |

## 회의 듣기와 목소리 특징값 [v7.50, CR-247]

설계 상세: [CR-247_bp_office_회의의_실시간_듣기와_말하기_CR_078_요청.md](CR-247_bp_office_회의의_실시간_듣기와_말하기_CR_078_요청.md) 7절. 소비앱 약속: [협업/회신_CR-078_회의의_실시간_듣기와_말하기.md](협업/회신_CR-078_회의의_실시간_듣기와_말하기.md) 4 ~ 6절.

| 메서드 | 경로 | 설명 | 인증 |
|--------|------|------|------|
| GET(웹소켓) | `/speech/meetings/{meeting_id}/stream` | 회의 듣기 | API 키 머리값 `X-API-Key`, `X-Tenant-Id` |
| POST | `/speech/speaker-embeddings` | 목소리 특징값 만들기 | API 키 머리값 |

### GET(웹소켓) `/speech/meetings/{meeting_id}/stream` [PRD-701, PRD-702]

- `meeting_id`: `[A-Za-z0-9_-]{1,64}`. 회사와 함께 회의를 가른다(BIZ-361)
- 연결마다 처음에 글 `{"type":"start","language":"ko","offset_ms":0,"voices":[{"person_id":"emp-102","method":"ecapa-voxceleb-192-v1","embedding":"<base64>"}]}`. 그다음 바이너리 WebM(Opus) 조각, 끝에 `{"type":"end"}`
- `start.terms`(선택, CR-262, BIZ-397): 업무 용어 문자열 배열. 예 `["물동량","입고 검수"]`. 50개까지, 하나에 1 ~ 30자. 모양이 틀리면 4400 `start_invalid`. 합계 160토큰을 넘는 뒤쪽 용어는 쓰지 않는다
- 서버가 보내는 글: `ready`(resumed, ignored_voices, ignored_terms), `segment`(seq, start_ms, end_ms, text, speaker, person_id), `buffer`(text), `speaker`(speaker, person_id), `final`. 앱은 모르는 `type` 을 버린다
- `speaker` 는 말하는 중인 사람이다(CR-253, BIZ-370): `{"type":"speaker","speaker":"S2","person_id":"102"}`. 정해지거나 바뀔 때만 보내고, 아직 모르거나 말이 멈추면 두 칸 모두 null 이다. 확정은 `segment` 가 정한다. 다시 이은 연결에서는 앞 연결에서 보낸 값과 상관없이 처음부터 보낸다
- 시각은 `offset_ms` 에 이 연결에서 받은 소리의 위치를 더한 밀리초다
- 받아쓰기 서버에는 연결의 `base_url` 을 ws, wss 로 바꾸고 `/meeting` 에 머리값 `X-Api-Key` 로 붙는다. 주소에 키를 싣지 않는다

| 때 | 상태, 번호 | 오류 | 경우 |
|------|------|------|------|
| 핸드셰이크 | 401 | `unauthorized` | 키가 없거나 틀림 |
| 핸드셰이크 | 400 | `meeting_invalid:meeting_id` | 회의 번호 모양이 틀림 |
| 핸드셰이크 | 409 | `meeting_disabled` | `meeting.stream.enabled` false |
| 핸드셰이크 | 503 | `meeting_stt_unavailable` | 그 회사에 활성 `stt_local` 연결이 없음 |
| 연결 중 | 4400 | `start_invalid` | 첫 글이 start 가 아니거나 모양이 틀림 |
| 연결 중 | 4409 | `meeting_busy` | 같은 회의가 다른 연결로 열려 있음 |
| 연결 중 | 4429 | `meeting_limit` | 동시 회의 수가 `meeting.stream.max-concurrent` |
| 연결 중 | 4408 | `meeting_too_long` | `meeting.stream.max-seconds` 넘음 |
| 연결 중 | 1011 | `upstream` | 받아쓰기 서버에 잇지 못했거나 끊김, 준비나 마지막 글 시간 초과 |
| 연결 중 | 1001 | `idle` | `meeting.stream.idle-timeout-seconds` 동안 pong, 글, 소리가 하나도 오지 않음. Aimbase 가 `meeting.stream.ping-seconds` 마다 ping 을 보낸다 |

### POST `/speech/speaker-embeddings` [PRD-703]

**Request**: multipart `file`(webm, wav, mp3, mp4, ogg)

**Response**: `{ "success": true, "data": { "method": "ecapa-voxceleb-192-v1", "dimensions": 192, "embedding": "<base64 float32 LE>", "speech_seconds": 11.8 } }`

| 상태 | 오류 | 경우 |
|------|------|------|
| 400 | `voice_too_short:min_seconds=8` | 말소리가 `speaker.enroll.min-speech-seconds` 미만 |
| 400 | `voice_multiple_speakers` | 목소리가 둘 이상 |
| 400 | `voice_invalid_audio` | 읽을 수 없는 소리 |
| 413 | `voice_file_too_large:max_mb=25` | `speaker.enroll.max-file-mb` 초과 |
| 503 | `voice_engine_unavailable` | 활성 `stt_local` 연결이 없거나 받아쓰기 서버가 꺼졌거나 준비 중 |

- 녹음과 특징값은 저장하거나 기록에 남기지 않는다(BIZ-364)

## 작성 가이드

- **경로**: kebab-case 사용 (e.g., `/knowledge-sources`, `/mcp-servers`)
- **CRUD 패턴**: GET / → POST / → GET /{id} → PUT /{id} → DELETE /{id}
- **🔒 표시**: 인증 필요 엔드포인트
- **상세 스키마**: 모든 POST/PUT 엔드포인트에 필수/선택 필드, 타입, 예시 JSON을 본 문서에 명시 (v3.0 DEF-001 반영)
- **Swagger**: `/swagger-ui.html`에서 자동 생성된 API 문서 확인 가능 (필드 validation 어노테이션 포함)
