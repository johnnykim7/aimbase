# CR-213: 59 Claude 모델 교체와 bp-office 계정 정비

> 설계 버전: 1.1 | 최종 수정: 2026-12-03 | 관련 CR: CR-212, CR-175, CR-088, CR-047, CR-031, CR-012, CR-007

- 발번: 2026-12-02
- 요청: bp-office 컨타(CR-212 완료 뒤 이관). CR-212 13절과 15절의 Claude 모델 종료 건
- 규모: 중. 새 화면과 새 API 는 없지만 서버 api, 실행기, 관리 화면 기본값, 플랫폼 설정 마이그레이션을 함께 바꾸고 59 연결 28개를 바꾼다
- 상태: 진행중
- 규칙: BIZ-311 신설(Claude API 요청값), BIZ-312 신설(기본 모델과 예비 모델의 출처), BIZ-150 고침(생각하기 기본). 후속 2026-12-03: BIZ-313 신설(계정 사용 막힘), BIZ-128 고침(넘길 실패)
- 사용자 결정: 2026-12-02 17:06:16 별도 CR 로 59 의 연결 28개와 서버 기본 모델을 claude-sonnet-5-5 로 바꾸고 bp-office 계정 2개를 정비한다
- 컨타 결정: 2026-12-02 API 키 방식 Claude 연결의 요청값 고치기를 이 CR 에 넣는다(사용자의 권장안 위임 11/08 10:13 에 따름). 실제 API 키 과금 호출은 하지 않고 시험으로 확인한다. 사유는 기본 모델 교체로 생기는 실패이기 때문이다. API 키 방식의 사용 기록은 bidding_system 과 axopm 두 테넌트만 조회했고, 나머지 테넌트에서 쓰는지는 [추정]이다

---

## 1. 배경

`claude-sonnet-4-5` 가 2026-11-30 에 종료되었다. 59 의 Claude CLI 연결 28개와 플랫폼 기본 모델이 이 모델이라 호출이 실패했다.
연결과 설정 값을 바꾸면 지금 실패는 멈추지만, 코드와 실행기 설정, 관리 화면에 같은 이름이 흩어져 있어 다음 종료 때 같은 일이 되풀이된다.

## 2. 지금 (2026-12-02 dev 88500628, 59 조회)

| 순번 | 무엇 | 근거 |
|---|---|---|
| 1 | 59 의 `claude-sonnet-4-5` 연결은 28개, 모두 `anthropic-cli` 였다. 바꾸기 전 값은 `docs/기록/CR-213_59_연결_모델_바꾸기_전.csv` | 59 전 테넌트 `connections` |
| 2 | 플랫폼 기본 모델 `llm.default-model` 은 master DB 설정이고 씨앗 값이 `anthropic/claude-sonnet-4-5` 다 | `V74__cr175_seed_widget_chat_settings.sql` |
| 3 | `ModelRouter` 는 모델이 비었거나 `auto` 면 질문 난이도를 나눠 Haiku 4.5, Sonnet 4.5, Opus 4.5 가운데 하나로 어댑터를 고른다. 세 모델이 모두 Anthropic 이라 어댑터는 늘 같고, 실제로 보내는 모델은 `resolveModelId` 가 정한 `llm.default-model` 이다. 난이도에 맞는 모델이 실제로 나간 적이 없다. 기본 모델을 다른 공급자로 바꾸면 그 모델 이름이 Anthropic 어댑터로 간다 | `ModelRouter`, `OrchestratorEngine`, `LlmCallStepExecutor`, `LargeInputStepExecutor` |
| 4 | 연결을 정하지 않은 대화의 예비 모델 둘(`claude-sonnet-4-5`, `claude-haiku-4-5-20251001`)이 코드 상수다 | `ModelRouter.getFallbackChain` |
| 5 | Claude API 연결(`anthropic`)은 생각 예산(`budget_tokens`), `temperature`, 도구 강제(`tool_choice` any, tool)를 싣는다. claude-sonnet-5-5 는 셋 다 400 으로 거절한다 | `AnthropicAdapter`, Anthropic 모델 전환 안내 |
| 6 | Claude API 연결의 비용 표와 지원 모델 목록에 claude-sonnet-5-5 가 없다 | `AnthropicAdapter` |
| 7 | Bedrock 연결은 `model_id` 가 없으면 코드 상수(Sonnet 4.5)로 돈다 | `BedrockAdapter` |
| 8 | 실행기 기본 모델이 Java 상수와 59 compose 9곳에 적혀 있다. 서버는 늘 모델을 실어 보내므로 서버를 거치지 않고 실행기를 직접 부를 때만 쓰인다 | `RunnerProperties`, `docker-compose.prod.yml`, `ClaudeCliAdapter.ensureModel` |
| 9 | 관리 화면의 새 대화 창과 대화 화면이 모델을 `claude-sonnet-4-5` 로 채워 보낸다 | `NewChatModal`, `Chat` |

## 3. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 59 연결 | 28개의 `config.model` 만 `claude-sonnet-5-5` 로 바꾼다. 나머지 칸은 그대로 둔다 | 사용자 결정 |
| 2 | 기본 모델 | 출처는 `llm.default-model` 한 곳이다. `ModelRouter` 의 난이도별 모델 표와 난이도 나누기를 없앤다 | 2절 3. 지금 동작은 바뀌지 않는다(실제로 나가는 모델이 처음부터 기본 모델) |
| 3 | 예비 모델 | 새 플랫폼 설정 `llm.fallback-models`(쉼표 목록). 예비 순서는 기본 모델, 이 목록 순이다 | 2절 4. 코드 상수를 설정으로 |
| 4 | 설정 값 바꾸기 | master V98 이 `llm.default-model` 을 종료된 `anthropic/claude-sonnet-4-5` 일 때만 `anthropic/claude-sonnet-5-5` 로 바꾸고 `llm.fallback-models` 를 넣는다 | 사람이 다른 값으로 바꾼 곳은 덮지 않는다. 다음 운영 배포 때 운영에도 적용된다 |
| 5 | Claude API 요청값 | 모델에 따라 요청값을 나눈다. 4.6 까지의 모델은 지금과 같다. 그 뒤 모델은 `temperature` 를 싣지 않고, 생각하기는 `adaptive`, 도구는 `auto` 로 싣는다 | 2절 5. 기본 모델을 바꾸면 생기는 실패라 같은 CR 에 넣는다 |
| 6 | 생각하기 끔 | BIZ-150 의 「Anthropic API 는 안 함」 을 지킨다. claude-sonnet-5-5 는 생각하기 칸을 비우면 생각을 켜므로 `between_tools` 를 싣는다. 끌 수 없는 모델이 섞인 나머지 새 모델은 `output_config.effort` 를 `low` 로 싣는다 | 후속 질문처럼 최대 토큰이 작은 호출이 생각에 토큰을 다 써 답이 비는 것을 막는다 |
| 7 | 도구 강제 | `required` 나 도구 이름을 준 요청은 `auto` 로 바꾸고 시스템 글에 그 도구를 부르라는 지시를 덧붙인다. 구조화 출력은 지금 있는 지시와 `structured_output` 도구를 그대로 쓰고 `auto` 로 보낸다. 부르지 않으면 지금 있는 결과 검사와 다시 묻기(CR-007, CR-143)가 받는다 | 2절 5 |
| 8 | Bedrock | 모델을 적지 않은 연결은 400 으로 알린다 | Codex 연결과 같은 방식(CR-210). 코드 상수를 새 이름으로 바꾸면 다음 종료 때 되풀이된다 |
| 9 | 실행기 기본 모델 | 실행기 `application.yml` 의 `aimbase.runner.default-model` 한 곳에 둔다. Java 상수와 59 compose 의 9줄을 없앤다 | 2절 8. 환경변수 `AIMBASE_RUNNER_DEFAULT_MODEL` 로 덮는 길은 그대로다 |
| 10 | 관리 화면 | 새 대화의 모델 칸을 비워 두고, 비우면 연결 기본 모델(`auto`)로 보낸다. 안내 문구의 옛 모델 이름을 새 이름으로 바꾼다 | 2절 9 |
| 11 | 하지 않는 것 | 워크플로우 등 다른 설정에 직접 적힌 모델, 위젯 모델 선택 목록, 단가 표 행은 목록만 올린다(9절) | 요청 범위 |

## 4. 설계

### 4.1 서버 api

- `ModelRouter`: `route` 는 `resolveModelId` 가 정한 모델의 어댑터를 준다. 생성자에서 `IntentClassifier` 를 뺀다. `getFallbackChain` 은 기본 모델 뒤에 `llm.fallback-models` 를 잇고, 설정이 비면 기본 모델 하나다
- `orchestrator/IntentClassifier` 는 부르는 곳이 없어진다(쓰는 곳이 `ModelRouter` 뿐). 파일 삭제는 사용자가 실행하므로 이 CR 커밋에는 남는다
- `AnthropicRequestProfile`(새 클래스, `llm/adapter`): 모델 이름으로 요청값 방식을 정한다. `claude-3*`, `claude-(opus|sonnet|haiku)-4` 부터 `4-6` 까지(날짜 붙은 이름 포함)는 예전 방식, 그 밖은 새 방식이다. 새 모델이 나와도 코드를 고치지 않도록 예전 모델을 세는 쪽으로 둔다
- `AnthropicAdapter.chat`, `chatStream`: 새 방식이면
  - `temperature` 를 싣지 않는다
  - 생각하기 켬(ENABLED, ADAPTIVE): `thinking: {type: adaptive, display: summarized}`. 예산 값은 쓰지 않는다
  - 생각하기 끔: claude-sonnet-5-5 는 `thinking: {type: between_tools}`, 그 밖은 `output_config: {effort: low}`
  - `tool_choice`: `auto`, `none` 은 그대로, `required` 와 도구 이름은 `auto` 와 시스템 글 지시
- `AnthropicAdapter` 비용 표: claude-sonnet-5-5 입력 2, 출력 10, 캐시 쓰기 2.5, 캐시 읽기 0.10(백만 토큰당 달러). 종료된 claude-sonnet-4-5 는 뺀다
- `BedrockAdapter`: `model_id`, 없으면 `model`. 둘 다 없으면 400 `Bedrock connection requires 'model_id'`

### 4.2 실행기

- `application.yml` 에 `aimbase.runner.default-model: claude-sonnet-5-5`. `RunnerProperties.defaultModel` 의 글자 값을 없앤다
- `docker-compose.prod.yml` 의 `AIMBASE_RUNNER_DEFAULT_MODEL` 9줄을 없앤다

### 4.3 관리 화면

- 새 대화 창: 모델 칸이 빈 채로 열리고 안내는 「비우면 연결 기본 모델」. 빈 값은 `auto` 로 보낸다
- 대화 화면: 저장된 모델이 없으면 `auto`. 머리글에는 모델 이름 대신 「연결 기본 모델」
- 연결 등록, 워크플로우 단계, 정책 화면의 예시 모델 이름

## 5. 데이터

- master V98: `global_config` 두 키(3절 3, 4)
- 59: 연결 28행의 `config.model`, `llm.default-model`(이미 바꿈). 테넌트 표 구조는 바뀌지 않는다

## 6. 영향 범위

- Claude CLI 연결: 서버 요청이 바뀌지 않는다. 바뀌는 것은 연결에 적힌 모델뿐이다
- Claude API 연결의 예전 모델(4.6 까지): 요청이 바뀌지 않는다
- 위젯 설정 조회의 기본 모델, 후속 질문: `llm.default-model` 을 그대로 읽는다
- 실행기를 직접 부르는 호출: 모델을 비우면 claude-sonnet-5-5 로 돈다
- 운영: 이번에 쓰기와 배포를 하지 않는다. 다음 배포 때 V98 이 돈다. 운영 compose(`docker-compose.chaws.yml`)의 `AIMBASE_RUNNER_DEFAULT_MODEL` 은 그대로라 운영 실행기를 직접 부르는 호출은 그 값으로 돈다(9절)

## 7. 범위 밖

| 순번 | 무엇 | 이유 |
|---|---|---|
| 1 | work02 오류를 계정 문제로 나눠 다음 계정으로 넘기기 | 사용자 2026-12-03 09:11 「1」 로 이 CR 에서 한다. 후속 2026-12-03 절 |
| 2 | 예전 모델의 요청값 손보기(스트리밍 ADAPTIVE 의 예산 0 등) | 이번 모델 교체와 무관하다. 후속 후보 |
| 3 | 도구 반복에서 생각 블록을 되돌려 보내기 | 지금도 되돌려 보내지 않는다. 새 방식(adaptive)은 빠져도 받는다. 품질 개선 후보 |

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | 모델을 바꾸기 전에 시작한 대화도 다음 질문부터 새 모델로 답한다. 이미 실패로 끝난 실행은 다시 돌리지 않는다. 종료된 모델을 요청에 직접 적으면 CLI 원문 오류로 실패한다 | IT-34-019 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | `llm.default-model` 이 비면 설정 이름을 담은 오류(CR-175 와 같음). `llm.fallback-models` 가 비거나 없으면 예비는 기본 모델 하나. Bedrock 연결에 모델이 없으면 400. 실행기 요청에 모델이 없으면 실행기 설정 값 | IT-34-020, IT-34-022 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | 연결 수정은 관리 API 한 건씩이고 마지막에 저장한 값이 남는다. 모델 말고 다른 칸은 바꾸기 전과 해시로 대조했다 | IT-34-019 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | V98 을 다시 돌려도 값이 같다(조건부 UPDATE, ON CONFLICT DO NOTHING). 기본 모델 호출이 실패하면 예비 순서대로 다시 부른다 | IT-34-020 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | 위젯 설정 조회(CR-175)는 같은 `llm.default-model` 을 읽는다. Codex 연결(CR-210, CR-212)은 플랫폼 기본 모델을 쓰지 않는다. CLI 실행기 시한(CR-192)은 그대로다 | IT-34-019, IT-34-022 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 새 대화 창의 칸 수와 배치는 그대로고 안내 문구만 바뀐다. 머리글 글자는 「연결 기본 모델」 로 지금 모델 이름보다 짧다 | IT-34-023 |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | Claude API 요청 모양이 모델마다 다르다(BIZ-311 1판, 12/02 Anthropic 안내). 서버와 실행기 사이 요청 칸은 바뀌지 않는다 | IT-34-021 |
| 8 | 이 CR 이 따라야 하는 기존 규칙(업무 규칙 번호, 상태 전이, 계약, 승인 문구)은 무엇이고 그대로 되나 | BIZ-150(기본 모델 출처, 생각하기 기본)을 지킨다. BIZ-128 묶음 넘기기, CR-007 과 CR-143 구조화 결과 검사, CR-082 CLI 실패 시 예비 모델로 가지 않음은 그대로다 | IT-34-020, IT-34-021 |

## 기획서 화면 대조

해당 없음: 기획서 화면이 없는 Aimbase 관리 화면이다.

## 8. 시험

### 8.1 단위시험 (T3-5)

| TC ID | 무엇 | 시험 클래스 |
|---|---|---|
| TC-CHT-010 | 기본 모델 설정(고침): `auto` 와 빈 모델은 설정 모델의 어댑터로 간다 | `ModelRouterTest` |
| TC-LLM-213-001 | 예비 모델 순서: 기본 모델, `llm.fallback-models` 순. 설정이 비면 기본 모델 하나 | `ModelRouterTest` |
| TC-LLM-213-002 | 모델 이름으로 요청값 방식을 나눈다 | `AnthropicRequestProfileTest` |
| TC-LLM-213-003 | 새 방식 요청값(온도, 생각하기, 도구) | `AnthropicAdapterRequestTest` |
| TC-LLM-213-004 | 예전 모델의 요청값은 지금과 같다 | `AnthropicAdapterRequestTest` |
| TC-LLM-213-005 | 모델 없는 Bedrock 연결은 400 | `BedrockAdapterTest` |
| TC-CHT-185 | 새 대화에서 모델을 비우면 연결 기본 모델로 시작하고 머리글이 「연결 기본 모델」 | `NewChatModal.test.tsx` |
| TC-CHT-186 | Bedrock 연결은 모델이 비면 저장하지 않고 안내 | `Connections.test.tsx` |
| TC-RUN-213-001 | 실행기 기본 모델을 `application.yml` 에서 읽는다 | `RunnerPropertiesDefaultModelTest` |

### 8.2 통합 시험항목

| 항목 | 무엇을 보나 | 판정 |
|---|---|---|
| IT-34-019 | 59 전 테넌트에 `claude-sonnet-4-5` 연결이 0개이고, 바꾼 연결을 테넌트마다 하나 이상 불러 답이 온다 | 서버 |
| IT-34-020 | 연결 없이 모델 `auto` 로 부르면 `llm.default-model` 로 가고, 실패하면 예비 순서(기본 모델, `llm.fallback-models`)로 간다. 설정을 비우면 예비는 기본 모델 하나다 | 서버 |
| IT-34-021 | Claude API 연결에 claude-sonnet-5-5 로 보낸 요청에 `temperature`, `budget_tokens`, `tool_choice` any 와 tool 이 없다 | 서버 |
| IT-34-022 | 모델을 싣지 않고 실행기를 직접 부르면 실행기 `application.yml` 의 모델로 돈다 | 서버 |
| IT-34-023 | 관리 화면에서 모델을 비우고 새 대화를 만들면 머리글이 「연결 기본 모델」 이고 답이 온다 | 화면 |

## 9. 고치지 않고 목록만 올리는 것

| 순번 | 무엇 | 어디 |
|---|---|---|
| 1 | 위젯 모델 선택 목록에 claude-sonnet-4-5, claude-opus-4-5 | 59 bp_wes 연결 8개의 `config.models` |
| 2 | 종료된 모델로 남은 API 키 방식 연결 | 59 axopm 8051ea0e, bidding bb3bc8bc(`claude-sonnet-4-20250514`) |
| 3 | 단가 표의 옛 모델 행 | 59 테넌트 `model_pricing` |
| 4 | 워크플로우, 연결 묶음, 라우팅 설정, 프롬프트, 프로젝트, 정책 | 59 에서 0건 |
| 5 | 운영 실행기 설정의 claude-sonnet-4-5 | `docker-compose.chaws.yml` 4곳, `scripts/chaws-bootstrap.sh` 1곳 |
| 6 | 코드에 적힌 Haiku 4.5(대화 요약, 세션 브리핑, 연결 시험, 평가 도구) | `ConversationSummarizer`, `SessionBriefService`, `ConnectionAdapterFactory`, `python-sidecar` evaluator. 지금 쓸 수 있는 모델이다 |
| 7 | 실행 방식 안내용 모델 목록의 `claude-sonnet-4-20250514` | `LlmApiRuntimeAdapter` |
| 8 | 비용 표의 Opus 4.6, Haiku 4.5 단가가 공개 단가와 다름 | `AnthropicAdapter` |
| 9 | 부르는 곳이 없는 난이도 분류 클래스 둘 | `llm/router/IntentClassifier`, `orchestrator/IntentClassifier` 와 그 시험(이 CR 로 사용 중지) |
| 10 | claude-opus-4-5 종료 예정 2027-01-22 | 1번 목록에 들어 있음 |

## 10. 계정 정비

| 순번 | 연결 | 상태 | 남은 일 |
|---|---|---|---|
| 1 | work01, 001 | 실제 호출 성공 | 없음 |
| 2 | work02 | 조직이 Claude Code 구독 사용을 막았다는 오류. 모델과 무관 | 사용자가 계정 화면에서 확인. 그때까지 묶음은 work02 차례를 건너뛴다(후속 2026-12-03) |
| 3 | work03 | 계정 폴더에 토큰이 없음 | 사용자가 로그인해 토큰 발급 |

사용자가 할 일의 순서는 `docs/기록/CR-213_work02_work03_사용자_할일.md` 에 있다.

## 11. 반영 기록

| 때 | 무엇 |
|---|---|
| 2026-12-02 | 59 bp_office work01 하나를 먼저 바꿔 실제 호출 1건 확인 뒤 나머지 27개와 `llm.default-model` 을 바꿈. 전 테넌트 재조회에서 `claude-sonnet-4-5` 연결 0개, 모델을 뺀 설정 해시는 바꾸기 전과 같음 |
| 2026-12-02 | 실제 호출 성공: bp_office work01, 001 / axopm 290a3c4c / bidding 001 / bp_3plgw work01 / workmap 001 / bp_wes 001, work01, cs-001, cs-work01. 부르지 않음: axopm 6c215520, field-issue, relocation, pumgo-poc, cr175-jt-models(뒤의 둘은 실행기 응답 없음) |
| 2026-12-02 | 묶음 `cli-runner-bp-office-rr`: 캐시가 아닌 호출 4번 가운데 3번 성공. work02 차례 1번이 500 으로 실패하고, work03 차례는 서버가 건너뜀 |
| 2026-12-02 | 59 조회 중 `SKILL_SANDBOX_API_KEY` 값이 Aimbase 작업 창 기록에 찍힘. 값은 옮기지 않았고 교체 여부를 컨타가 사용자께 여쭙는 중 |
| 2026-12-02 | 설계 |
| 2026-12-02 | 구현. 단위시험 통과: platform-core 전체, aimbase-agent 전체, 화면 12건 |
| 2026-12-02 | 로컬 확인: 서버를 18213 으로 띄워 master V98 이 Flyway 로 적용되고 두 설정이 바뀜. 설정 API 에 두 값이 보임. 모델 `auto` 대화가 연결의 모델로 감(가짜 모델). 모델 없는 Bedrock 연결은 400. 실행기를 모델 없이 부르면 `--model claude-sonnet-5-5`, 모델을 적으면 그 모델로 뜸(명령 칸을 적는 시험용 실행 파일) |
| 2026-12-02 | 실제 화면(새 대화 창, 대화 머리글, Bedrock 연결 창)은 미확인. 브라우저 조작 명령이 품고 조작 방지 훅(`gate-sim-vnc.py`)에 막혀 실행하지 않았고, 부품 시험(TC-CHT-185, 186)만 통과함 |

## 후속 2026-12-03

- 승인: 사용자 2026-12-03 09:11 「1」(컨타 bp-office-71219 가 전달). 7절 1번을 이 CR 에서 하고 `SKILL_SANDBOX_API_KEY` 를 함께 바꾼다
- 규모: 중. 실행기와 api 두 모듈에 계정 실패 분류 하나가 늘고 BIZ-313 이 신설된다
- 규칙: BIZ-313 신설(계정 사용 막힘), BIZ-128 고침(넘길 실패에 추가)

### 후속 1. 지금

| 순번 | 무엇 | 근거 |
|---|---|---|
| 1 | work02 차례의 실패는 CLI 가 `is_error=true` 결과 글에 「Your organization has disabled Claude subscription access for Claude Code · Use an Anthropic API key instead, or ask your admin to enable access」 를 담아 끝낸 것이다. 실행기는 일반 CLI 실패(`CLI result reported is_error=true (subtype=success): …`)로 돌려주고, api 는 `cli_runner_unreachable:ResponseStatusException:Runner /v1/chat 실패: {"error": …}` 로 감싼다 | 2026-12-02 api 기록 원문(Aimbase 작업 창 기록). 59 api 는 그 뒤 다시 만들어져 기록이 없다 |
| 2 | 연결 묶음은 한도(`cli_account_limited:`), 토큰(`cli_account_token_missing:`, `cli_account_token_expired:`), 실행기에 닿지 못한 실패만 다음 구성원으로 넘긴다. 1번은 그 밖의 실패라 그대로 올려 그 호출이 실패한다 | `ConnectionGroupSelector.classify`, BIZ-128 |
| 3 | 59 `.env` 의 `SKILL_SANDBOX_API_KEY` 는 api(`env_file`)와 skill-sandbox(`environment`) 두 컨테이너가 같이 읽는다 | `docker-compose.prod.yml` api, skill-sandbox |

### 후속 2. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 신호 | 실행기가 `is_error=true` 결과 글에 「has disabled Claude subscription access」 가 있으면 계정 사용 막힘으로 보고 `cli_account_disabled:<계정 폴더>: <CLI 글>` 로 돌려준다 | CLI 가 구조화된 칸 없이 안내 글만 준다. 한도(`rate_limit_event`)와 토큰(파일)처럼 CLI 경계인 실행기가 분류한다 |
| 2 | 묶음 | `cli_account_disabled:` 는 토큰 실패와 같이 그 구성원을 5분 빼고 다음 구성원으로 넘긴다 | 계정의 관리자가 풀어야 하는 상태라 정해진 시각이 없다. BIZ-283 의 토큰 실패와 같은 처리 |
| 3 | 단일 커넥션 | 비실시간은 503 에 머리 그대로, 실시간은 SSE error. `cli_runner_unreachable` 로 감싸지 않는다 | CR-196 토큰 실패와 같다 |
| 4 | 키 교체 | 59 `.env` 의 `SKILL_SANDBOX_API_KEY` 를 서버 안에서 새로 만들어(`openssl rand -hex 32`) 바꾸고 api 와 skill-sandbox 를 다시 만든다. 새 값은 기록, 메시지, 문서 어디에도 찍지 않는다 | 12/02 조회 때 값이 작업 창 기록에 찍혔다. 운용 가이드의 발급 방식 그대로 |
| 5 | 하지 않는 것 | 글 표시를 설정으로 빼지 않는다. CLI 판이 바뀌어 글이 달라지면 코드 수정이다 | `rate_limit_event` 칸 이름과 같은 외부 프로그램의 신호 모양이다. 지금 바꿀 사람도 때도 없다 |

### 후속 3. 설계

- 실행기 `ClaudeCliWorker`: `ACCOUNT_DISABLED_PREFIX = "cli_account_disabled:"`(platform-core 와 같은 값). `is_error=true` 결과에서 한도 거절 다음으로 글을 본다(대소문자 무시). 머리는 `cli_account_disabled:<계정 폴더>: ` 뒤에 지금 실패 글. 계정 폴더는 `ClaudeAccountToken.accountDir(configDir)`
- api `ConnectionGroupSelector`: `ACCOUNT_DISABLED_PREFIX`, `Failure.ACCOUNT_DISABLED`. 열림 시간은 토큰 실패와 같은 5분
- api `CliAccountDisabledException`(새 클래스, `llm/adapter`): 사슬에서 머리(`cli_account_disabled:<공백 아닌 글>`)를 찾는다. `ClaudeCliAdapter.chat`, `chatStream` 이 한도, 토큰 다음으로 본다. `GlobalExceptionHandler` 는 503
- 가이드: API 가이드 § 25-3 과 503 표에 머리를 더한다(v3.49.3)

### 후속 4. 시험

| TC ID | 무엇 | 시험 클래스 |
|---|---|---|
| TC-CG-125 | 실행기: 막힘 글이 든 `is_error` 결과는 `cli_account_disabled:<계정 폴더>:` 예외, 다른 글은 지금과 같다 | `ClaudeCliAccountDisabledTest` |
| TC-CG-126 | 묶음: `cli_account_disabled:` 가 든 실패는 다음 구성원으로 넘기고 그 구성원은 5분 OPEN. 모두 막히면 묶음 사용 불가와 5분 뒤 | `ConnectionGroupSelectorTest` |
| TC-CG-127 | 단일 커넥션: 실행기 오류 본문과 스트림 오류의 머리를 `cli_runner_unreachable` 로 감싸지 않고 503 | `CliAccountDisabledTest` |

| 항목 | 무엇을 보나 | 판정 |
|---|---|---|
| IT-34-024 | 59 bp_office 묶음 `cli-runner-bp-office-rr` 을 캐시 없이 세 번 이상 불러 work02 차례에도 답이 오고, api 기록에 work02 가 `ACCOUNT_DISABLED` 로 넘어간 줄이 있다 | 서버 |

### 후속 5. 반영 기록

| 때 | 무엇 |
|---|---|
| 2026-12-03 | 설계 |
| 2026-12-03 | 구현. 단위시험 통과: cli-runner 148건, platform-core 2142건, aimbase-agent 58건(새 시험 TC-CG-125 ~ 127 포함) |
| 2026-12-03 | 로컬 확인: 실행기 jar 를 17214 로 기동하고 가짜 CLI 가 막힘 안내를 `is_error` 결과로 내게 해 `/v1/chat` 이 500 `{"error":"cli_account_disabled:<계정 폴더>: CLI result reported is_error=true (subtype=success): Your organization has disabled …"}` 로 답함. 다른 글의 실패는 지금과 같이 머리 없이 옴(단위시험) |
| 2026-12-03 | dev 푸시(311f9509). 59 열쇠 교체: `.env` 의 `SKILL_SANDBOX_API_KEY` 를 서버 안에서 새로 만들어 바꾸고(백업 `.env.bak-20261203-094337`, 600) `deploy.sh mcp`, `deploy.sh fe` 뒤 skill-sandbox 를 다시 만듦. `.env`, api, skill-sandbox 세 곳의 열쇠 요약값이 같고, api 안에서 실행 컨테이너를 부르면 열쇠는 통과하고 빈 본문만 거절됨(400) |
| 2026-12-03 | 59 반영 확인: master V98 적용(installed_rank 44, 00:47Z), `llm.fallback-models` 가 설정에 보임. api, 실행기 9개, skill-sandbox 모두 healthy. 배포 직전 실제로 도는 작업 0건(RUNNING 잔존 행은 8/13, 11/15 시작한 옛 기록) |
| 2026-12-03 | IT-34-024 통과: bp_office 묶음 `cli-runner-bp-office-rr` 을 확인 번호 질문으로 4번 불러 4번 모두 200 과 맞는 답(claude-sonnet-5-5). 2번째 호출에서 work02 가 `ACCOUNT_DISABLED`, work03 이 `ACCOUNT_TOKEN` 으로 빠지고 work01 이 답함(api 기록 00:51:38Z). 이후 호출은 두 계정을 5분 건너뜀 |
| 2026-12-04 | 사용자 00:04 「1」 로 59 `.env.bak-20261203-094337` 삭제 결정, 00:10 사용자가 맥 터미널에서 직접 실행(워커 창은 삭제 명령이 차단됨). 지워진 것을 확인함. 서버에 남은 옛 백업 셋(`.env.bak-cr165`, `.env.bak-cr174`, `.env.bak-cr196-20261118075046`)은 서로 같은 이전 열쇠를 담고 있어 지금 열쇠와 다르다(요약값 비교, 값은 보지 않음). 이 CR 범위 밖이라 컨타에 알림 |
| 2026-12-04 | 사용자 05:43 「여기서 처리」 로 옛 백업 셋(`.env.bak-cr165`, `.env.bak-cr174`, `.env.bak-cr196-20261118075046`)을 맥 터미널에서 직접 삭제, `.env.bak-*` 0개 확인. `.env` 는 600, 열쇠 줄 1개, api 와 skill-sandbox healthy. 컨타 확인으로 다른 이름의 옛 백업 다섯(`.env.bak.…`, 이전 JWT_SECRET 과 지금 DB 비밀번호 포함)이 더 있어 컨타 현황표에 사용자 결정으로 남김 |
