# CR-192: CLI 실행기가 워크플로우 단계 시한을 따르지 않고 실행기 시한으로 끊는 결함

> 설계 버전: 1.0 | 최종 수정: 2026-11-30 | 관련 CR: CR-192, CR-210, CR-174, CR-173, CR-111, CR-109, CR-106

- 발번: 2026-11-14
- 요청: 입찰대행 플랫폼 CR-174 창 (전체 리뷰 워크플로우 proposal-review)
- 규모: 중. 서버 api 와 실행기 사이 요청에 칸 하나가 늘고(두 배포물의 약속), 실행기 상한 설정과 업무 규칙(BIZ-310)이 생긴다. 새 API, 화면, 테이블은 없다
- 상태: 구현 완료, 로컬 확인 완료, 59 와 우진비드 배포 대기 (2026-11-30)
- 변경 이력 등록: Aimbase 창(2026-11-30)
- 기능 ID: PRD-210(AGENT_CALL 스텝, 변경)
- 규칙: BIZ-310(AGENT_CALL 단계 시한과 CLI 실행기 턴 시한)
- 사용자 결정: 11/30 22:57 입찰대행 CR-212(제안서 전체 리뷰 두 검토관과 네 심사위원)의 선행이라 지금 진행한다. 큰 제안서의 전체 리뷰가 실행기 시한에 끊기지 않아야 CR-212 를 배포한다
- 같은 자리를 고치는 CR: CR-210(실행기 Codex 일꾼). 단계 시한을 실행기 호출에 싣는 공통 경로는 이 CR 이 만들고, Codex 일꾼이 그 값을 받는 것은 CR-210 이 한다

---

## 1. 문제

입찰대행 플랫폼의 전체 리뷰 워크플로우 `proposal-review` 는 AGENT_CALL 단계 하나이고 `timeout_ms` 가 1800000(30분)이다.
2026-11-14 우진비드 AWS 서버에서 큰 시험 제안서의 전체 리뷰가 두 시도 모두 `turn timeout after 600s` 로 실패했다.
단계가 30분을 주어도 실행기가 10분에 끊는다. 큰 제안서의 전체 리뷰는 이 결함이 풀릴 때까지 끝나지 않는다.

## 2. 원인

| 항목 | 위치 |
|---|---|
| 실행기 일꾼의 턴 시한은 일꾼을 만들 때 실행기 설정 한 값으로 정해진다. 기본 300초이고 우진비드 서버는 600초다(실패 문구) | `RunnerProperties.java:30`, `RunnerAutoConfiguration.java:55` |
| 턴은 시작 시각에 그 시한을 더한 때 끊긴다. 호출마다 다른 시한을 받을 자리가 없다 | `ClaudeCliWorker.java:620`, `636~639` |
| cli-runner 쪽 설정도 실행기 한 값이다 | `ClaudeCliAdapterConfig.java:18`, `102`, `193~197` |
| 단계의 `timeout_ms` 는 플랫폼이 결과를 기다리는 시간으로만 쓰이고 실행기 턴 시한에 닿지 않는다 | `AgentCallStepExecutor.java:180~183`, `SubagentRunner.java:224` |

운영 3PL 서버는 같은 문제를 수리 단계 전용 실행기를 따로 두고 턴 시한을 단계 시한(1800초)과 같게 맞춰 풀었다(`docker-compose.chaws.yml:118~133`, Aimbase CR-174).
우진비드 서버는 실행기가 하나라 실행기 시한을 올리면 입찰대행의 다른 모든 실행(공고 분석, 절 작성)도 멈췄을 때 30분 동안 일꾼을 잡는다.

## 3. 요청

1. AGENT_CALL 단계에 `timeout_ms` 가 있으면 그 실행의 실행기 턴 시한이 그 값이 되게 한다
2. 단계에 값이 없거나 워크플로우가 아닌 호출(채팅 등)은 지금처럼 실행기 설정값을 쓴다
3. 실행기 설정값보다 긴 단계 시한을 받을 상한이 필요하면 설정으로 둔다. 코드에 박지 않는다

## 4. 참고: 시한 실패 뒤 재시도가 처음부터 다시 했다

같은 실패에서 두 번째 시도(CR-106 의 이어하기 대상)는 앞 시도에 이어 쓰지 않고 리뷰를 처음부터 다시 했다.
두 번째 시도가 저장한 지적 32건 가운데 18건이 첫 시도의 지적 28건과 같은 블록을 다시 짚었다.
입찰대행은 리뷰 단계의 재시도를 끄는 것으로 막는다(입찰대행 워크플로우 설정, Aimbase 할 일 아님).
이어하기가 실제로 앞 작업을 이어 가는지는 Aimbase 창이 볼 일이다.

## 5. 확인 방법

- 단위: `timeout_ms` 를 준 AGENT_CALL 실행이 실행기 턴 시한을 그 값으로 받는다. 값이 없으면 설정값을 받는다
- 우진비드 서버: 입찰대행 창이 큰 시험 제안서의 전체 리뷰를 한 번 돌려 10분을 넘겨 끝나는지 본다. 반영되면 입찰대행 CR-174 창에 알려 준다

---

# 설계 (Aimbase 창, 2026-11-30)

## 6. 지금 끊는 자리 (2026-11-30 origin/dev 소스와 우진비드 AWS 설정 실측)

AGENT_CALL 단계를 CLI 연결로 돌리면 서버 api 는 실행기의 실시간 통로 `/v1/chat/stream` 을 부른다(`ToolCallHandler.executeCliStreaming`, CR-108).
한 실행을 끊을 수 있는 시한이 네 겹이고, 단계 `timeout_ms` 는 그중 마지막 하나에만 닿는다.

| 순번 | 자리 | 우진비드 AWS 값 | 소스 |
|---|---|---|---|
| 1 | 실행기 일꾼의 턴 시한 | `AIMBASE_RUNNER_TURN_TIMEOUT_SECONDS=600` | `ClaudeCliWorker.awaitResult`, `RunnerAutoConfiguration.workerFactory` |
| 2 | 실행기의 실시간 응답 시한(Spring MVC 비동기 시한) | 설정 없음, 기본 600000ms | `aimbase-agent/src/main/resources/application.yml` 7행 |
| 3 | 서버 api 가 실행기 응답을 기다리는 시한 | `ANTHROPIC_CLI_HTTP_TIMEOUT_SECONDS=660` | `ClaudeCliRunnerClient.newJsonRequest` |
| 4 | 단계 시한 | 단계 config `timeout_ms`(없으면 120000) | `AgentCallStepExecutor.buildRequest`, `SubagentRunner` 의 결과 대기 |

1 만 단계 값으로 바꾸면 600초에 2 가 실시간 응답을 닫아 「Runner stream ended without result event」 로 실패한다(CR-111 의 판정).
3 은 실행기가 첫 글자를 보내기 전까지만 걸리지만, 실행기 줄 서기(CR-173)나 긴 첫 도구 호출로 첫 글자가 660초 뒤에 나오면 걸린다.
그래서 1, 2, 3 을 함께 단계 값에 맞춘다.

## 7. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 실행기 요청 칸 | `/v1/chat`, `/v1/chat/stream` 본문에 `turn_timeout_ms`(정수, 밀리초, 선택)를 둔다 | 단계 값이 밀리초라 바꾸지 않고 싣는다 |
| 2 | 싣는 조건 | AGENT_CALL 단계 config(여러 에이전트면 그 에이전트 항목)에 `timeout_ms` 가 0 보다 큰 수로 있을 때만 싣는다. 단계에 없을 때의 기본 120000 은 서버 대기값이라 싣지 않는다. 채팅, LLM_CALL, LARGE_INPUT, 서브에이전트 API, 작업 도구는 싣지 않는다 | 요청 3.2 |
| 3 | 실행기 턴 시한 | 요청값이 있으면 그 값, 없거나 0 이하면 지금처럼 `aimbase.runner.turn-timeout-seconds` | 요청 3.1, 3.2 |
| 4 | 상한 | 요청값이 `aimbase.runner.max-turn-timeout-seconds`(환경변수 `AIMBASE_RUNNER_MAX_TURN_TIMEOUT_SECONDS`, 기본 3600)보다 길면 상한으로 줄이고 경고 기록을 남긴다 | 요청 3.3. 공유 실행기에서 워크플로우 정의 하나가 일꾼을 끝없이 잡지 못하게 한다 |
| 5 | 요청값을 세는 때 | 요청값은 실행기가 요청을 받은 때부터 센다. 줄 서기(CR-173), 일꾼 띄우기, 같은 일꾼의 앞 턴 기다리기가 그 안에 든다. 설정값(3 의 없을 때)은 지금처럼 턴을 시작한 때부터 센다 | 단계 시한은 단계 전체의 시간이다. 턴 시작부터 세면 줄 선 만큼 서버 대기(단계 시한)보다 늦게 끊겨, 서버가 재시도로 같은 run 을 다시 부를 때 앞 턴이 아직 일꾼을 잡고 있다 |
| 6 | 실패 문구 | 시한이 지나면 지금과 같은 `turn timeout after <초>s` 로 실패한다. 초는 받은 시한(상한으로 줄였으면 상한)이다 | 워크플로우 이어하기(CR-106)와 CR-210 실패 종류가 이 문구를 본다 |
| 7 | 실행기 실시간 응답 시한 | 실행기가 뜰 때 `spring.mvc.async.request-timeout` 과 (`process-queue-timeout-seconds` + `mcp-connect-timeout-seconds` + `max-turn-timeout-seconds`) 초 가운데 큰 값으로 맞춘다 | 실시간 응답은 요청마다 시한을 다르게 줄 수 없어, 실행기가 받을 수 있는 가장 긴 요청을 덮게 한다. 턴은 4, 5 가 끊으므로 이 값은 멈춘 연결을 정리하는 뒤 받침이다. 상한이 0 이하(상한 없음)면 가장 긴 요청을 정할 수 없어 실시간 응답 시한을 두지 않는다 |
| 8 | 서버 api 의 실행기 대기 | 요청에 턴 시한이 있으면 `http-timeout-seconds` 와 (턴 시한 + `platform.llm.anthropic-cli.turn-timeout-margin-seconds`, 환경변수 `ANTHROPIC_CLI_TURN_TIMEOUT_MARGIN_SECONDS`, 기본 60) 가운데 큰 값을 그 요청에만 쓴다 | 실행기가 시한 실패를 돌려줄 틈을 준다. 지금 660 이 턴 600 에 60 을 더한 값이다 |
| 9 | 단계 대기 | 서버가 결과를 기다리는 단계 시한(6절 표 4)은 그대로 `timeout_ms` 다 | 바꿀 까닭이 없다 |
| 10 | Codex 일꾼 | 실행기는 요청 하나의 턴 시한을 한 곳(`RunnerService`)에서 정해 일꾼에 넘긴다. 넘기는 값은 cli-runner `com.platform.runner.claudecli.TurnTimeout`(받은 시한 `limit`, 센 시작 시각 `countFromMs`, 마감 `deadlineMs()`) 하나이고 CR-192 가 둔다. CR-210 의 Codex 일꾼도 이것을 받는다 | CR-210 요청 3.6, 설계 7절 8 |

## 8. 값이 흐르는 길

1. `AgentCallStepExecutor.buildRequest` 가 단계(또는 에이전트 항목) config 의 `timeout_ms` 를 보고 `SubagentRequest.turnTimeoutMs` 에 담는다. 없으면 비운다
2. `SubagentRunner` 가 그 값을 대화 요청 `ChatRequest.turnTimeout` 에 담는다
3. `OrchestratorEngine` 이 CLI 요청(`LLMRequest.turnTimeout`)을 만드는 두 자리(도구 고리의 CLI 실시간 호출, 도구 고리 없는 호출)에서 싣는다
4. `ClaudeCliRunnerClient.buildBody` 가 `turn_timeout_ms` 로 싣고, 같은 값으로 그 요청의 대기 시한(7절 8)을 정한다. CR-210 의 Codex 어댑터도 같은 실행기 클라이언트를 쓰므로 따로 고치지 않는다
5. 실행기 `RunnerController.toLlmRequest` 가 `LLMRequest.turnTimeout` 에 담는다
6. `RunnerService` 가 요청을 받은 때와 상한으로 그 요청의 턴 시한(`TurnTimeout`: 받은 시한, 센 시작 시각, 7절 10)을 정해 일꾼 턴에 넘긴다. 값이 없으면 넘기지 않고 일꾼 설정값을 쓴다
7. `ClaudeCliWorker` 는 넘겨받은 턴 시한이 있으면 그 마감으로, 없으면 지금처럼 턴 시작부터 설정값으로 끊는다

## 9. 시한 실패가 실행 결과에 남는 모양

- 단계 시한과 실행기 턴 시한이 같으므로 서버의 단계 대기가 먼저 끝난다(서버는 실행기를 부르기 전부터 센다). 단계 결과는 `TIMEOUT`, 실행 결과 `error` 는 `{"step": "<단계 id>", "error": "AGENT_CALL failed: Subagent execution timed out"}` 이다
- 실행기는 같은 마감에 그 턴을 끊고 일꾼을 닫는다(CR-109). 그 사이 재시도가 같은 run 으로 와도 앞 턴의 마감이 이미 지나 있어 오래 기다리지 않는다
- 단계 시한이 상한보다 길면 실행기가 상한에서 먼저 끊는다. 이때 `error` 에 `turn timeout after <상한 초>s` 가 들어 있다
- 두 경우 모두 문구에 `timed out` 이나 `timeout` 이 있어 이어하기 재시도(CR-106)가 시한 실패로 본다
- 실패 종류 `error.kind` 칸은 CR-210(BIZ-309)이 만든다. 이 CR 은 위 두 문구를 그대로 두고, CR-210 이 둘 다 `TIMEOUT` 으로 본다

## 10. 4절 이어하기를 본 결과

두 번째 시도가 처음부터 다시 한 까닭은 실행기가 시한 실패 때 그 run 의 일꾼을 닫기 때문이다(`RunnerService.runTurn` 의 예외 처리, CR-109).
재시도는 같은 run 번호로 오지만(CR-106) 새로 뜬 일꾼은 앞 대화를 모르고, 서버는 처음 질문만 다시 넘긴다.
CR-106 의 이어하기는 작업장 파일을 이어 쓰는 것이고 CLI 대화를 잇지 않는다.
리뷰처럼 서버 쪽에 결과를 저장하는 일은 이어하기로 중복이 생긴다.
이 CR 의 범위(요청 3절)가 아니어서 고치지 않고, 백로그 후보로 컨타에 알린다. 입찰대행은 리뷰 단계 재시도를 끄는 것으로 막는다(4절).

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | 실행 취소(CR-105, CR-116)는 지금처럼 그 run 의 일꾼을 닫는다. 받은 턴 시한은 그 요청에만 있어 남는 것이 없다. 재시도(CR-106 이어하기)는 같은 run 번호로 새 요청이 오고, 그 요청의 `turn_timeout_ms` 로 다시 센다 | TC-TURN-005, IT-35-003 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | 단계에 `timeout_ms` 가 없거나 0 이하면 서버가 싣지 않고 실행기는 설정값으로 끊는다. 실행기가 0 이하를 받으면 없는 것으로 본다. 상한 설정이 0 이하면 상한을 두지 않는다 | TC-TURN-001, TC-TURN-004, IT-35-002 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | 턴 시한은 요청마다 따로 가고 일꾼에 남기지 않는다. 같은 run 의 두 요청이 한 일꾼을 기다리면 뒤 요청의 기다림도 그 요청 시한에 든다. 다른 run 과 채팅은 각자 시한(채팅은 설정값)을 쓴다 | TC-TURN-005, TC-TURN-006 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | 서버 대기가 먼저 끝나면 단계는 `TIMEOUT` 이고 실행기는 같은 마감에 턴을 끊어 일꾼을 닫는다. 실행기 실시간 응답 시한은 가장 긴 요청을 덮어 턴보다 먼저 연결을 닫지 않는다. 서버가 실행기에 닿지 못한 실패는 지금처럼 `cli_runner_unreachable` 이다 | TC-TURN-003, TC-TURN-007, IT-35-006 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | 채팅(위젯), LLM_CALL, LARGE_INPUT 은 싣지 않아 그대로다. CR-210 Codex 일꾼은 `RunnerService` 가 정한 같은 턴 시한을 받는다. CR-210 실패 종류(`error.kind`)는 9절의 두 문구를 `TIMEOUT` 으로 본다. 운영 chaws 수리 실행기(턴 1800)는 단계 값이 있으면 그 값을 따른다 | TC-TURN-002, IT-35-005 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 해당 없음: 화면을 고치지 않는다 | - |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | 서버 api 와 실행기 사이 요청 칸 `turn_timeout_ms` 가 하나 는다. 이 칸을 모르는 옛 실행기는 무시하고 자기 설정값을 쓰므로 어느 쪽을 먼저 올려도 실패하지 않는다. 입찰대행은 워크플로우 정의의 `timeout_ms` 만 쓰고 바뀌는 것이 없다 | TC-TURN-004 |
| 8 | 이 CR 이 따라야 하는 기존 규칙은 무엇이고 그대로 되나 | BIZ-100(run 당 일꾼 상한)과 CR-173 실행기 전체 상한, 줄 서기는 그대로이고 줄 선 시간은 요청 시한에 든다. BIZ-128 대로 턴 시간 초과는 다음 멤버로 넘기지 않는다. CR-109 대로 시한 실패 때 일꾼을 닫는다. CR-111 대로 결과 없이 끝난 실시간 응답은 실패다. CR-106 시한 실패 판정 문구는 그대로다 | TC-TURN-005, TC-TURN-006, IT-35-001 |
| 9 | 단계 시한이 상한보다 길면 | 실행기가 상한에서 끊고 `turn timeout after <상한 초>s` 로 실패한다. 실행기 기록에 줄인 사실이 남는다 | TC-TURN-005, IT-35-004 |

## 11. 시험

- 단위시험: TC-TURN-001 ~ 007 (T3-5)
- 통합 시험항목: 영역 35 「단계 시한과 실행기 턴 시한」 IT-35-001 ~ 006 (`tools/testbook/items/items_35.py`)
- 로컬 확인은 실행기 설정 시한을 짧게(예 5초) 두고 단계 `timeout_ms` 를 그보다 길게 준 AGENT_CALL 이 끝까지 도는지 본다. 우진비드 서버 확인은 5절대로 입찰대행 창이 한다

## 12. 영향 설계서

| 순번 | 설계서 | 바뀌는 것 |
|---|---|---|
| 1 | T1-1 PRD-210 | 단계 `timeout_ms` 가 CLI 실행기 턴 시한이 된다는 설명 |
| 2 | T1-3 BIZ-310 | 단계 시한과 실행기 턴 시한, 상한, 세는 때, 서버 대기 |
| 3 | T1-7 | CR-192 작업 표 |
| 4 | T2 | 영향 없음: 새 라이브러리, 인프라가 없다 |
| 5 | T3-1 | 영향 없음: 테이블, 칸이 늘지 않는다 |
| 6 | T3-2 | 실행기 `/v1/chat`, `/v1/chat/stream` 요청 칸 `turn_timeout_ms` |
| 7 | T3-3, T3-4 | 영향 없음: 화면을 고치지 않는다 |
| 8 | T3-5 | TC-TURN-001 ~ 007 |
| 9 | 운용 가이드 | 실행기 환경변수 `AIMBASE_RUNNER_MAX_TURN_TIMEOUT_SECONDS`, api 환경변수 `ANTHROPIC_CLI_TURN_TIMEOUT_MARGIN_SECONDS`, 단계 시한이 실행기 시한보다 앞선다는 운영 안내 |

## 13. 로컬 확인 (2026-11-30)

이 작업 폴더 사본으로 앱(18192)과 실행기(17192)를 로컬에 띄워 IT-35-001 ~ 006 을 돌렸다. 실행기 턴 시한은 20초, 상한은 120초로 두었다.
로컬에는 CLI 계정 로그인 파일(`oauth-token.json`, CR-196)이 없어 CLI 대신 같은 입출력 형식으로 답하는 대역 스크립트를 실행기에 물렸다. 대역은 프롬프트의 sleep 초만큼 기다린 뒤 「끝」 으로 답한다. 실제 CLI 와 모델 호출은 5절의 우진비드 서버 확인에서 본다.

| 순번 | 시험항목 | 조건 | 본 것 | 판정 |
|---|---|---|---|---|
| 1 | IT-35-001 | `timeout_ms` 90000, sleep 40 | 실행기 기록 「요청 턴 시한 90초, 받은 때부터 셉니다」. 41초 뒤 완료, 단계 결과 「끝」 | 통과 |
| 2 | IT-35-002 | `timeout_ms` 없음, sleep 40 | 요청 턴 시한 기록 없음. 25초 뒤 실패, error `{"step": "agent", "error": "Step 'agent' failed after 1 attempt(s): AGENT_CALL failed: java.lang.RuntimeException: cli_runner_unreachable:RuntimeException:Runner stream error: turn timeout after 20s"}` | 통과 |
| 3 | IT-35-003 | `timeout_ms` 30000, 재시도 끔, sleep 60 | 30초 뒤 실패, error `{"step": "agent", "error": "Step 'agent' failed after 1 attempt(s): AGENT_CALL failed: Subagent execution timed out"}`. 실행기도 같은 마감에 `turn timeout after 30s` 로 끊고 일꾼을 닫았다 | 통과 |
| 4 | IT-35-003 재시도 | 같은 조건, 재시도 1회 | 두 번째 시도를 새 요청으로 받아 30초를 다시 세었다(받은 때 23:37:48, 서버 실패 23:38:18). error 「failed after 2 attempt(s): AGENT_CALL failed: Subagent execution timed out」 | 통과 |
| 5 | IT-35-004 | `timeout_ms` 600000, sleep 150 | 실행기 경고 「요청 턴 시한 600초가 상한 120초보다 길어 상한으로 줄입니다」. 125초 뒤 실패, error 에 `turn timeout after 120s` | 통과 |
| 6 | IT-35-005 | 채팅 `POST /api/v1/chat/completions`, sleep 40 | 요청 턴 시한 기록 없음. `turn timeout after 20s` 로 실패(실행기 설정값) | 통과 |
| 7 | IT-35-006 | 실행기 실시간 응답 시한 30000ms, 서버 HTTP 시한 30초, `timeout_ms` 90000, sleep 50 | 실행기 기동 기록 「실행기 실시간 응답 시한 450000ms (설정 30000ms, 줄 서기 300초, MCP 연결 30초, 턴 시한 상한 120초)」. 50초 뒤 완료, 단계 결과 「끝」 | 통과 |

- 실행기가 끊은 실패(2, 5번)는 마감보다 5초쯤 늦게 서버에 닿는다. 시한 실패 뒤 일꾼을 닫으며 CLI 가 스스로 끝나기를 5초까지 기다리기 때문이고(CR-109 `ClaudeCliWorker.close`), 이 CR 전과 같다
- 실행기가 끊은 실패에는 앞에 `cli_runner_unreachable:` 이 붙는다. 실행기에 닿은 뒤의 실패도 이 말머리를 쓰는 것은 CR-082 부터의 모양이고 이 CR 은 바꾸지 않았다. 실패 종류를 이 말머리만 보고 가르면 시한 실패가 연결 실패로 갈리므로 CR-210 창에 알린다
- 로컬 DB 에 확인용 테넌트 `cr192_local` 과 그 관리자 계정이 남아 있다

## 14. 반영 계획 (2026-11-30 23:55 확인)

이 CR 은 api(턴 시한을 싣는다)와 실행기(받은 때부터 센다)가 둘 다 바뀌어야 효과가 난다. 한쪽만 먼저 올라가도 깨지지는 않는다. 옛 실행기는 모르는 칸을 버리고, 새 실행기는 칸이 없으면 설정값을 쓴다.

| 순번 | 서버 | 지금 api | 지금 실행기 | 올리는 방법 |
|---|---|---|---|---|
| 1 | 59 | 11-29 17:22 판(dev) | 11-17 21:40 판, 9개 | dev 에 합친 뒤 `./deploy.sh mcp`(api, 실행기 9개). 실행기를 올리면 api 도 다시 뜬다 |
| 2 | 우진비드 AWS | 10-26 05:16 판 | 11-10 04:36 판, `aimbase-agent` 하나 | 실행기 계정 토큰을 토큰 파일로 옮긴 뒤 `./deploy.sh wjbid-be`, `./deploy.sh wjbid-agent` |

우진비드에 걸리는 것:

- dev 최신판을 올리면 이 CR 말고도 api 는 CR 47건(CR-128, CR-159 ~ CR-208)과 마이그레이션 35개(공통 18, 테넌트 17), 실행기는 CR 8건(CR-174, 175, 178, 182, 183, 185, 195, 196)이 같이 올라간다. 지금 판의 커밋은 jar 날짜(api 10-26 05:15, 실행기 11-10 04:34)로 dev 에서 그 직전 커밋(`852eba09`, `32724a61`)을 잡아 센 것이다
- 실행기 계정 `local-agent-1` 에 토큰 파일 `oauth-token.json` 이 없다. 새 실행기는 토큰 파일이 없는 계정을 막아(CR-196 3.6) 옮기지 않고 올리면 우진비드의 CLI 호출이 모두 `cli_account_token_missing` 으로 실패한다. 로그인 파일에 1년 토큰(`sk-ant-oat01-`, 새로 고침 토큰 없음, 기한 2027-10-11)이 있어 CR-196 3.4 대로 다시 받지 않고 옮길 수 있다
- 실행기 턴 시한 설정은 600초(`agent.env`)이고 상한 설정은 없어 기본 3600초가 된다. 단계 `timeout_ms` 가 3600000 을 넘는 리뷰가 있으면 상한을 같이 올린다

정할 것:

1. ①(권장) dev 에 합치고 59 `./deploy.sh mcp`. 우진비드는 로그인 파일의 1년 토큰을 토큰 파일로 옮긴 뒤 `wjbid-be`, `wjbid-agent` 를 올린다
2. ② dev 합치기와 59 만 지금 한다. 우진비드는 같이 올라갈 47건을 입찰대행 쪽이 본 뒤에 한다(CR-212 배포가 그만큼 늦어진다)
3. ③ 우진비드에 지금 판과 CR-192 만 얹은 판을 따로 만들어 올린다(dev 와 갈라진 판이 운영에 남고, api 와 실행기의 옛 판이 서로 달라 둘을 따로 맞춰야 한다)
