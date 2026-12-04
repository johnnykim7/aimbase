# CR-210: CLI 실행기에 Codex CLI 를 더해 GPT 검토관을 돌린다

> 설계 버전: 1.0 | 최종 수정: 2026-11-30 | 관련 CR: CR-210, CR-192, CR-196, CR-185, CR-183, CR-178, CR-175, CR-161, CR-154, CR-147, CR-130, CR-117, CR-112, CR-106, CR-104, CR-102

- 발번: 2026-11-29
- 요청: 입찰대행 플랫폼 창 (제안서 전체 리뷰를 Claude 검토관과 GPT 검토관 두 벌로 돌리려는 건)
- 규모: 대. 실행기에 새 CLI 일꾼(프로세스 띄우기, 출력 읽기, 시한, 취소, 이어하기)을 더하고, 서버 api 의 연결 종류, 워크플로우 실패 결과 형식, 연결 화면, 실행기 이미지를 함께 바꾼다. 소비앱(입찰대행 CR-212)과 맞춘 결과 형식이 걸린다
- 상태: 설계중
- 변경 이력 등록: Aimbase 창(2026-11-30)
- 기능 ID: PRD-670(Codex CLI 연결과 실행기 Codex 일꾼), PRD-671(워크플로우 실패 결과의 실패 종류)
- 규칙: BIZ-308(Codex 일꾼의 도구와 봉인), BIZ-309(워크플로우 실패 결과 `error` 의 칸과 실패 종류)
- 사용자 결정: 11/29 17:04 GPT 검토관은 Codex CLI 로 돌린다. 11/29 17:07 로그인은 ChatGPT 구독 계정으로 한다(지금 맥에서 Codex 를 쓰는 방식과 같다). 11/29 22:06 OpenAI API 가 아니라 Codex CLI 구독 로그인. 11/30 22:13 Aimbase CR-210 을 먼저 하고 입찰대행 CR-212 와 함께 반영한다
- 승인: 2026-11-30 컨타(bidding-agency-platform) 전달 「규모 대로 진행. 방향(연결 종류 codex-cli, 지금 실행기 통로 그대로, codex exec + resume) 그대로 승인. 서버 반영은 그때 다시 승인요청」

---

## 1. 배경

입찰대행 플랫폼의 전체 리뷰 워크플로우 `proposal-review` 는 AGENT_CALL 단계 하나이고 `connection_id` 가 `cli-runner-bidding-tools-001`(Claude CLI)이다.
제안서를 쓴 모델과 검사하는 모델이 같은 Claude 라서 쓴 쪽이 놓친 것을 검사하는 쪽도 같이 놓친다.
사람이 쓰는 문서검토 절차처럼 Claude 와 GPT 가 따로 검토하고 갈린 지적만 심사하게 하려 한다.

GPT 검토관도 지금 Claude 검토관처럼 입찰대행 서버 도구(`get_review_context`, `get_review_section`, `save_review_findings`)로 절을 하나씩 읽고 지적을 저장해야 한다.
제안서 한 건이 25만 자라 한 번에 넘기지 못한다(입찰대행 CR-174 1절).
그래서 도구를 쓰는 에이전트 실행이 필요하고, 사용자는 Codex CLI 를 골랐다.

## 2. 지금 (2026-11-29 소스 기준)

| 항목 | 위치 |
|---|---|
| CLI 실행기는 Claude CLI 만 띄운다. 실행기 패키지는 claudecli 하나다 | `backend/cli-runner/src/main/java/com/platform/runner/claudecli/` |
| Codex 는 "향후 별도 어댑터로 추가" 로만 적혀 있다 | `docs/T3-12_CR-071_ClaudeCliAdapter_설계서.md` 27, 578행 |
| 실행기 계정 표에 agent_type `codex` 자리가 있다 | `V7__create_agent_accounts.sql` 7행 |
| Claude 일꾼은 계정 폴더(`CLAUDE_CONFIG_DIR`)로 로그인을 가르고, 도구는 `--mcp-config` 로 넣고, 턴 시한을 일꾼마다 둔다 | `ClaudeCliWorker.java` 72~74, 265, 620행 |
| OpenAI API 어댑터는 있으나 CLI 실행기가 아니다 | `platform-core/src/main/java/com/platform/llm/adapter/OpenAIAdapter.java` |

## 3. 요청

1. CLI 실행기에 Codex CLI 일꾼을 더한다. Claude 일꾼과 같은 틀(일꾼 묶음, 이어하기, 턴 시한, 취소, 실행 기록)을 쓴다
2. 로그인은 ChatGPT 구독 계정이다. 계정마다 Codex 설정 폴더(`CODEX_HOME`)를 두고 그 폴더의 로그인 파일로 계정을 가른다. 실행기 계정 표의 `codex` 자리를 쓴다
3. AGENT_CALL 단계의 `connection_id` 로 Codex 연결을 고르면 Codex 일꾼이 돈다. 소비앱의 워크플로우 정의는 연결만 바꾸면 되게 한다
4. 단계에 걸린 도구(소비앱 MCP 서버, 머리글의 서버 키 포함)를 Codex 에도 넣고, 도구 허용 목록(CR-104)을 지킨다. 기록에 남는 명령에서 머리글의 키를 가린다(CR-154 와 같음)
5. 단계 스킬(CR-147)의 시스템 메시지와 스킬 도구를 Codex 에도 싣는다
6. 단계 시한은 CR-192 와 같이 단계 값(`timeout_ms`)을 따른다. CR-192 를 고칠 때 Codex 일꾼도 같은 값을 받게 한다
7. 오류로 끝난 실행이 성공으로 둔갑하는 것(CR-112, CR-113)을 Codex 출력 형식에서도 막는다
8. 우진비드 AWS 실행기 서버에 Codex CLI 를 설치하고 구독 계정으로 로그인한다. 로그인은 사람이 한 번 해야 한다

## 4. 알고 정한 것

- 구독 계정은 사용 한도가 있어 리뷰가 몰리면 한도에 걸려 멈출 수 있다. 사용자가 이를 알고 구독 계정으로 정했다(11/29 17:07)
- 한도에 걸린 실패는 다른 실패와 갈라 실행 결과에 남겨 달라. 입찰대행 쪽이 관리자 화면에 그 사유를 보일 수 있다
- 실행 결과의 `error` 를 객체로 주고 실패 종류를 `error.kind` 에 담아 달라. 값은 `USAGE_LIMIT`(구독 사용 한도)와 `TIMEOUT`(단계 시한) 둘이고, 그 밖의 실패는 `kind` 를 비운다. 사람이 읽을 사유는 지금처럼 `error.message` 에 둔다. 입찰대행은 `kind` 가 없거나 모르는 값이면 일반 실패로 본다

## 5. 범위 밖

- 입찰대행 쪽 리뷰 구조(Claude 검토관과 GPT 검토관, 갈린 지적의 심사)는 입찰대행 CR 로 따로 한다

## 6. 확인 방법

- 입찰대행 시험 입찰 건으로 Codex 연결을 쓴 `proposal-review` 를 한 번 돌린다
- 실행 기록에 `get_review_context`, `get_review_section` 호출이 남고, `save_review_findings` 로 리뷰 지적이 저장되면 통과다
- 일부러 짧은 시한을 준 실행이 실패로 끝나고 성공으로 기록되지 않는지 본다

---

# 설계 (Aimbase 창, 2026-11-30)

## 7. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 연결 종류 | 새 연결 종류 `codex-cli`(화면 이름 「Codex CLI」). 지금 Claude CLI 연결과 같은 실행기 통로(`/v1/chat`, `/v1/chat/stream`, `/v1/cancel`, `/v1/interrupt`)를 쓰고 요청에 `engine: "codex"` 를 싣는다 | 컨타 승인 11/30 |
| 2 | 실행 방식 | 턴마다 `codex exec --json` 프로세스 하나를 띄우고, 같은 run 의 다음 턴은 `codex exec resume <thread_id>` 로 잇는다. Claude 일꾼처럼 프로세스를 상주시키지 않는다 | 컨타 승인 11/30. Codex 0.171 의 `exec` 는 한 턴을 돌고 끝나며 표준입력 대화 통로가 없다(11/30 맥 실측) |
| 3 | 계정 | 연결 설정 `config_dir` 을 Codex 설정 폴더(`CODEX_HOME`)로 쓴다. 폴더 안의 로그인 파일(`auth.json`)이 계정을 가른다. 요청 3.2 의 실행기 계정 표(`agent_accounts`)는 쓰지 않는다 | Claude 계정도 그 표가 아니라 `config_dir` 로 가르고, 그 표를 읽는 서버 코드가 없다. 승인된 「지금 실행기 통로 그대로」 |
| 4 | 도구 방식 | AIMBASE 만. 서버 MCP(`/mcp`), 스킬 도구(CR-147), 대화 계산 도구 통로(CR-183)를 Codex MCP 설정으로 싣는다. NATIVE, HYBRID 연결은 실행기가 거절한다 | 지금 쓰는 곳이 없다. Codex 기본 도구(셸, 패치)는 Claude 기본 도구와 뜻이 달라 같은 모드로 옮길 수 없다 |
| 5 | 기본 도구 봉인 | 셸, 명령 실행, 웹 검색, 그림 보기, 그림 만들기, 앱, 플러그인, 브라우저, 컴퓨터 조작, 스킬 찾기, 잠자기, 도구 추천, 목표, 훅 기능을 끄고, 샌드박스를 읽기 전용(`sandbox_mode="read-only"`)으로, 셸 환경 변수를 물려주지 않는다(`shell_environment_policy.inherit="none"`) | 11/30 맥 실측: 셸 명령, 파일 읽기, 외부 주소 읽기가 모두 실패했고 파일 쓰기(`apply_patch`)는 읽기 전용 샌드박스가 거절했다 |
| 6 | MCP 도구 승인 | MCP 서버 항목마다 `default_tools_approval_mode="approve"`. 서버 쪽 승인 규칙(BIZ-241)은 그대로 서버가 지킨다 | `exec` 는 사람에게 물을 수 없어 이 값이 없으면 모든 MCP 호출이 「approval policy is never」 로 거절된다(11/30 실측) |
| 7 | 하위 에이전트 | Codex 는 하위 에이전트 도구를 설정으로 끌 수 없다. 하위 에이전트도 같은 샌드박스, 같은 MCP 설정, 같은 턴 시한 안에서 돈다. 연결의 「Subagent 허용」 칸은 Codex 연결에 두지 않는다 | 11/30 실측(0.171 알파): `multi_agent`, `multi_agent_v2` 를 끄고 `agents.max_depth=0` 을 주어도 하위 에이전트가 만들어졌다 |
| 8 | 턴 시한 | Claude 일꾼과 같이 CR-192 의 요청 턴 시한(BIZ-310)을 받는다. 실행기가 요청을 받은 때 시한을 정해 두 일꾼에 같은 값으로 전달한다. 요청이 `turn_timeout_ms` 를 실었으면 받은 때부터 세고, 같은 일꾼의 앞 턴 기다리기와 프로세스 자리 기다리기가 그 안에 든다. 싣지 않았으면 실행기 설정값(`aimbase.runner.turn-timeout-seconds`)을 턴 시작부터 센다. 받은 때 이미 시한이 지났으면 Codex 를 시작하지 않는다. 시한이 지나면 Codex 프로세스를 끊고 Claude 일꾼과 같은 `turn timeout after <초>s` 로 실패한다 | 요청 3.6. 이 문구는 워크플로우 이어하기(CR-106)의 신호다. CR-192 를 먼저 합치고 그 위에 올렸다(컨타 11/30 23:3x) |
| 9 | 실패 종류 | 워크플로우 run 실패 결과 `error` 객체에 `message` 와 `kind` 를 더한다. `kind` 는 `USAGE_LIMIT`(구독 사용 한도), `TIMEOUT`(단계 시한이나 실행기 턴 시한) 둘이고 그 밖의 실패는 `kind` 를 넣지 않는다. 기존 `error`, `step` 칸은 그대로 두고 `message` 는 `error` 와 같은 글이다 | 요청 4절. 기존 연동(콜백, 실행 상세 화면)이 `error` 칸을 읽는다 |
| 10 | 사용 한도 판정 | Codex 실패 문구에 `usage limit` 이나 `out of credits` 가 있으면 실행기가 CR-161 한도 머리 `cli_account_limited:resets_at=:type=usage_limit:` 로 돌려준다. 재개 시각은 Codex 문구가 사람용 날짜라 비운다(CR-219 에서 문구의 시각을 읽어 채우도록 바꿨다)(BIZ-128 대로 서킷 브레이커 열림 시간을 쓴다) | 연결 묶음(BIZ-128)과 실패 종류가 같은 머리 하나로 돈다 |
| 11 | 첨부 | Codex 일꾼은 그림, 문서 첨부가 있는 요청을 받지 않고 사유를 적어 실패로 돌려준다 | 지금 쓰는 곳이 없다. 말없이 첨부를 버리면 답이 첨부와 상관없이 나간다 |
| 12 | 판 고정 | 실행기 이미지에 Codex CLI 판을 고정해 설치한다(Dockerfile `CODEX_VERSION`) | JSON 출력 형식이 판마다 바뀔 수 있다. Claude CLI 판 고정(CR-195)과 같다 |
| 13 | 옛 실행기 | 실행기 응답에 `engine` 을 되돌려 준다. 서버 api 는 Codex 요청에 `engine: "codex"` 가 돌아오지 않으면 실패로 돌린다 | 옛 실행기는 모르는 칸을 무시하고 Claude 로 답하므로, 그대로 두면 GPT 검토관 자리에 Claude 답이 들어간다 |

## 8. 설계

### 8.1 연결 (서버 api)

- 어댑터 이름 정규화: `codex-cli`, `codex` 를 `codex-cli` 로 본다. `openai`, `gpt` 판정보다 먼저 본다(`ConnectionAdapterFactory.normalizeAdapterType`)
- API 키가 필요 없다. 연결 시험(ping)은 Claude CLI 연결처럼 그 테넌트가 CLI 허용 테넌트(`llm.anthropic-cli.enabled-tenants`)인지만 본다
- CLI 연결 판정(`isCliConnection`, 대화 실행 기록 CR-130)은 `codex-cli` 도 CLI 연결로 본다. 연결을 지정하지 않은 대화의 기본 CLI 연결 찾기(CR-075)는 지금처럼 `anthropic-cli` 만 본다
- 어댑터: `CodexCliAdapter`(Claude CLI 어댑터를 이어받음). provider 는 `codex-cli`, 실행기 요청에 `engine: "codex"`. 연결 설정 키는 Claude CLI 와 같다: `model`(반드시 적는다. 플랫폼 기본 모델은 Claude 모델이라 Codex 에 쓸 수 없어, 비어 있으면 어댑터를 만들 때와 연결 기본 모델을 찾을 때 400 으로 막는다), `config_dir`, `agent_name`, `runner_api_key`, `system_prompt_override`, `exposed_tools`. `tool_mode` 가 비면 AIMBASE 로 보내고, NATIVE, HYBRID 로 적힌 연결은 그대로 보내 실행기가 사유를 적어 거절한다(7절 4). `subagent_enabled` 는 읽지 않는다
- 엔진이 「실행기 안에서 도구를 돌리는 CLI 어댑터인가」 를 provider 글자(`anthropic-cli`)로 보던 네 곳(`OrchestratorEngine` 세 곳, `ToolCallHandler` 한 곳)은 어댑터 종류로 본다. Codex 연결도 Claude CLI 처럼 도구 루프를 실행기 안에서 끝내고, 연결 실패 때 다른 공급자로 넘기지 않는다(CR-082)
- 실행기 계정 1년 토큰(CR-196)은 Claude CLI 연결만이다
- 원본 없는 파일 고치기(BIZ-203)와 대화 파일 위치 안내(CR-187)는 작업 폴더에 쓰는 실행기 연결만이라 Claude CLI 연결만 본다(`writesWorkspaceFiles`). Codex 일꾼은 읽기 전용이라 작업 폴더에 쓰지 못한다(예외 11)

### 8.2 실행기 Codex 일꾼 (cli-runner, aimbase-agent)

- 요청 칸 `engine`: 없거나 `claude` 면 지금 Claude 일꾼, `codex` 면 Codex 일꾼. 그 밖의 값은 400. 응답에 `engine` 을 싣는다
- 일꾼 묶음 `CodexCliWorkerPool`: run 번호마다 Codex 대화(thread) 하나를 기억한다. 한 run 안의 턴은 하나씩 돈다. 동시에 도는 Codex 프로세스는 `codex-max-processes`(0 이면 상한 없음)까지이고 넘으면 `process-queue-timeout-seconds` 동안 기다린다. 쉬는 대화는 Claude 일꾼과 같은 정리 주기와 기준(`reaper-*`)으로 잊는다
- 첫 턴: `codex exec --json ... -` 의 표준입력에 [시스템 메시지, 지난 대화(`<previous_conversation>`), 이번 질문] 을 Claude 일꾼과 같은 규칙으로 한 덩어리로 쓴다. `system_prompt_override` 가 있으면 시스템 메시지 자리에 그것을 쓴다
- 다음 턴: `codex exec resume --json ... <thread_id> -` 에 이번 질문과 이번 질문 몫 시스템 메시지(CR-178)만 쓴다. 기억한 대화가 없으면(실행기 재기동, 정리 뒤) 첫 턴처럼 지난 대화를 붙여 새 대화로 시작한다
- 명령 칸: `--ignore-user-config`, `--skip-git-repo-check`, `-m <모델>`(있을 때), `-c sandbox_mode="read-only"`, 기본 도구 끄기(`--disable <기능>` 목록), `-c web_search="disabled"`, `-c shell_environment_policy.inherit="none"`, MCP 서버마다 `url`, `env_http_headers`, `enabled_tools`(허용 목록이 있을 때), `required=true`, `default_tools_approval_mode="approve"`, `startup_timeout_sec`, `tool_timeout_sec`
- 작업 폴더(있을 때)는 명령 칸이 아니라 프로세스가 도는 폴더로 준다. `exec resume` 에는 `-s`, `-C` 칸이 없어 첫 턴과 다음 턴을 같은 형식(`-c sandbox_mode`, 프로세스 폴더)으로 맞춘다. 0.169.0 에서 두 턴 모두 읽기 전용이 걸리는 것을 실측했다
- 머리글 값(서버 키, 작업 폴더, 스킬 지정, 세션 번호)은 명령 줄에 쓰지 않는다. 프로세스 환경 변수로 넘기고 명령에는 환경 변수 이름만 둔다(`env_http_headers`). 기록에 남는 명령에 키가 없다(요청 3.4, CR-154)
- MCP 설정: Claude 일꾼이 만드는 같은 MCP 설정(실행기 설정의 서버 항목에 작업 폴더 CR-117, 스킬 CR-147, 세션 CR-185 머리글을 넣고, 대화면 계산 도구 통로 CR-183 을 더한 것)을 만든 뒤 Codex 설정 칸으로 옮긴다. 허용 목록(CR-104)은 서버 항목마다 `enabled_tools` 다. 스킬 지정이 있는데 서버 항목이 없으면 Claude 일꾼처럼 시작하지 않는다(BIZ-123)
- 출력 읽기(줄마다 JSON):
  - `thread.started` 의 `thread_id` 를 이 run 의 대화로 기억한다
  - 턴의 답은 마지막 `agent_message` 다. 앞 글은 진행 안내라 답에 넣지 않는다. 스트림 요청이면 턴이 끝날 때 답을 한 조각으로 넘긴다(서버 api 는 받은 조각을 이어 답으로 삼는다)
  - `mcp_tool_call` 은 도구 관찰 기록(CR-102)으로 넘긴다: 도구 이름, 입력, 결과 글, 성공 여부(`status`), 시작과 끝 사이 시간
  - `turn.completed` 의 `usage` 로 토큰 수를 채운다(`input_tokens`, `cached_input_tokens`, `output_tokens`)
  - `turn.failed`, `error` 는 실패다
- 성공 둔갑 막기(요청 3.7): `turn.completed` 를 받은 턴만 성공이다. `turn.failed`, 프로세스가 `turn.completed` 없이 끝남, 종료 코드가 0 이 아님은 모두 실패이고 실패 문구에 Codex 원문을 싣는다
- 시한: 턴 시작 시각에 턴 시한을 더한 때가 지나면 프로세스(자식 포함)를 끊고 `turn timeout after <초>s`
- 취소(`/v1/cancel`, 접두어 취소): 그 run 의 Codex 프로세스를 끊고 기억한 대화를 지운다. 멈춤(`/v1/interrupt`, CR-175): 프로세스를 끊고 그때까지 받은 글로 정상 끝낸다. 대화는 기억해 다음 질문에 잇는다
- 실행 기록: 시작(가린 명령, 계정 폴더, run 번호), 끝(thread_id, 종료 코드, 걸린 시간, 도구 호출 수), 실패(Codex 마지막 오류)
- 실행기 설정(`aimbase.runner.*`): `codex-binary`(기본 `codex`), `codex-max-processes`(기본 0), `codex-disabled-features`(끌 기능 목록, 기본은 5번의 목록)

### 8.3 실패 종류 (워크플로우)

- `WorkflowErrorKind`: `USAGE_LIMIT`, `TIMEOUT`
- AGENT_CALL: 하위 실행 결과가 TIMEOUT(단계 `timeout_ms` 초과)이면 `TIMEOUT`, 실패 사유에 실행기 턴 시한 신호(`turn timeout after`)가 있으면 `TIMEOUT`, CLI 한도 머리(`cli_account_limited:`)가 있으면 `USAGE_LIMIT`. 단계 실패 예외에 종류를 실어 올린다
- 그 밖의 단계: 예외 사슬에 CLI 한도 예외가 있으면 `USAGE_LIMIT`
- run 의 `error` 를 만드는 자리(`WorkflowEngine` 여덟 곳과 승인 시한 정리 `ApprovalTimeoutSweeper` 한 곳)가 한 도우미를 쓴다. 예외로 끝난 실패(다섯 곳)는 `{step(단계 실패일 때), error, message, kind(종류가 있을 때)}` 다. 사유 코드로 끝나는 실패(사람 승인 거절, 승인 시한 초과, 하위 워크플로우의 사람 입력, 단계 예산 초과 네 곳)는 `kind` 가 없고 지금의 `reason`, `detail`, `budget`, `lastStep` 칸을 그대로 두고 `message` 만 더한다. 실행 끝 콜백(BIZ-143)과 실행 SSE `done` 은 run 의 `error` 를 그대로 싣는다
- 재시도(CR-106)는 지금처럼 돈다. 마지막 시도의 종류가 run 의 종류다

### 8.4 화면

- 「연결」 화면의 LLM 어댑터 목록에 「Codex CLI」 를 더한다. 저장 값은 다른 어댑터처럼 표시명(「Codex CLI」)이고 서버가 `codex-cli` 로 본다
- 칸: 모델(필수, 비우고 저장하면 칸 아래에 사유를 보이고 저장하지 않는다), Config Dir(선택, 자리 글 `/home/appuser/.codex-accounts/<계정>`), Runner API Key, System Prompt Override, Exposed Tools. API Key, Tool Mode, 1년 토큰, Subagent 허용 칸은 두지 않는다
- 연결 목록과 수정 창은 저장 값 `codex-cli` 를 「Codex CLI」 로 보인다
- 연결 목록 상태 칩에 「Codex CLI」 를 둔다. Codex 줄이 「CLI 아님」 에 들지 않게 하려는 것이고, 1년 토큰 칸은 비운다. 0건이면 칩이 숨으니 Codex 연결이 없는 테넌트는 지금 그대로다

### 8.5 실행기 이미지, 배포, 로그인

- 실행기 이미지(`backend/aimbase-agent/Dockerfile`)에 `@openai/codex@<CODEX_VERSION>` 을 설치한다
- 우진비드 compose(`docker-compose.wjbid.yml`) 실행기에 Codex 계정 볼륨(`/home/appuser/.codex-accounts`)을 단다. 59 실행기(`docker-compose.prod.yml` 의 `aimbase-agent`)도 같다
- 서버에 계정 폴더가 없으면 docker 가 root 소유로 만들어 실행기 사용자가 로그인 파일을 쓰지 못한다. 배포 스크립트가 실행기를 다시 만들기 전에 컨테이너 안에서 실행기 사용자 소유로 맞춘다(`agent`, `agents`, `wjbid-agent`)
- 로그인은 사람이 실행기 서버에서 한 번 한다: `docker exec -it <실행기 컨테이너> env CODEX_HOME=/home/appuser/.codex-accounts/<계정> codex login --device-auth` 를 치고 나온 주소와 코드를 브라우저에 넣는다(요청 3.8)
- 연결: 입찰대행 테넌트에 Codex 연결을 만든다. `agent_name` 과 `exposed_tools` 는 지금 Claude 리뷰 연결(`cli-runner-bidding-tools-001`)과 같게, `config_dir` 은 로그인한 Codex 계정 폴더

## 9. 데이터

- 새 표, 새 칸, 마이그레이션이 없다. Codex 연결은 기존 연결 표의 행이고, 실행 결과 `error` 는 기존 JSONB 칸에 키가 둘 늘어난다

## 10. 영향 범위

- Claude CLI 연결: 실행기 요청에 `engine` 을 싣지 않아 지금처럼 돈다. 실행기 응답에 `engine: "claude"` 가 더해진다
- 워크플로우 실패 결과: `error` 객체에 `message`, `kind` 가 더해진다. `error`, `step` 은 그대로라 실행 상세 화면과 기존 콜백 수신 쪽은 바뀌지 않는다
- 입찰대행 CR-212: 두 GPT 워크플로우의 `connection_id` 자리 표시를 Codex 연결 ID 로 바꾸고 `error.kind` 를 읽는다
- 실행기 이미지가 Codex 패키지만큼 커진다

## 11. 범위 밖

| 순번 | 무엇 | 이유 |
|---|---|---|
| 1 | 단계 시한을 실행기 요청에 싣기 | CR-192 가 한다. 이 CR 은 그 위에 올려 Codex 일꾼도 같은 시한을 받게 했다(7절 8) |
| 2 | Codex 대화 기록 파일(`CODEX_HOME/sessions`) 정리 | 이어하기에 필요해 남긴다. 59 와 우진비드 서버에서 한 달 쌓인 크기를 본 뒤 정한다 |
| 3 | Codex NATIVE, HYBRID, 첨부, 생각 표시 | 지금 쓰는 곳이 없다(7절 4, 11) |
| 4 | 하위 에이전트 끄기 | Codex 판이 끄는 설정을 줄 때 한다(7절 7) |
| 5 | 실행기 설정의 stdio MCP 서버 항목 | Codex 일꾼은 주소(url)로 붙는 서버 항목만 옮기고 명령으로 띄우는 항목은 건너뛴다. 운영 실행기 설정에 stdio 항목이 없다(`docker-compose.prod.yml` 에서 뺌) |

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | 실행 중 취소(CR-105, CR-116)하면 실행기가 그 run 의 Codex 프로세스를 끊고 대화를 지운다. run 은 cancelled 로 남고 성공으로 기록되지 않는다. 시한으로 실패한 뒤 재시도(CR-106)는 같은 run 번호면 기억한 Codex 대화를 이어 간다. 끝난 run 에 같은 번호로 다시 오면 새 대화로 시작한다 | IT-34-010, IT-34-006 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | 연결에 모델이 비면 저장 화면이 막고, 저장돼 있어도 서버가 400 으로 막는다(Claude 기본 모델로 바꾸지 않는다). 실행기만 놓고 보면 모델이 빈 요청은 Codex 계정의 기본 모델로 돈다. `config_dir` 이 비면 실행기 사용자의 기본 Codex 폴더다. 허용 목록이 비면 서버 MCP 노출 도구 전체다. 로그인 파일이 없으면 Codex 오류 원문으로 실패하고 `kind` 는 없다. 답 글이 비면 AGENT_CALL 빈 응답 재시도(CR-117)를 탄다 | IT-34-004, IT-34-001 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | 리뷰 여러 건이 같은 Codex 계정으로 동시에 돌면 run 마다 프로세스가 따로 돈다. 동시 프로세스 상한을 넘으면 기다렸다 돈다. 같은 run 에 턴이 겹쳐 오면 하나씩 돈다. 구독 한도는 계정 하나를 나눠 쓴다(사용자가 알고 정함, 4절) | IT-34-011 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | 실행기에 닿지 못하면 지금 CLI 연결과 같은 `cli_runner_unreachable` 류로 실패한다. 실행기가 턴 도중 재기동하면 서버 api 가 연결 오류로 단계 실패를 받고 재시도는 새 Codex 대화로 지난 대화를 붙여 시작한다. MCP 서버에 닿지 못하면 `required=true` 로 Codex 가 시작하지 않고 실패한다(성공 둔갑 없음) | IT-34-012 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | Claude CLI 연결과 그 워크플로우는 그대로 돈다. 실패 결과 `error` 는 칸이 더해질 뿐이라 실행 상세 화면, 콜백(BIZ-143)을 읽는 소비앱은 그대로다. 연결 화면의 1년 토큰(CR-196)은 Claude CLI 연결에만 보이고, Codex 연결 줄은 「CLI 아님」 이 아니라 「Codex CLI」 칩에 든다. 대화 실행 기록(CR-130)은 Codex 연결 대화에도 남는다 | IT-34-008, IT-34-009 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 연결 수정 창에 선택지 하나를 더하고 칸은 기존 칸만 쓴다. 1440 폭에서 창이 지금과 같은 폭으로 보이고 넘치지 않는다 | IT-34-009 |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | 입찰대행과 맞춘 약속은 이 문서 4절(1판, 11/29): `error.message`, `error.kind`(USAGE_LIMIT, TIMEOUT). 바뀌면 입찰대행 `WorkflowErrorKind` 가 따라 바뀐다. 서버 api 와 실행기 사이 `engine` 칸은 이 CR 1판이고, 옛 실행기는 `engine` 을 돌려주지 않아 서버 api 가 실패로 돌린다. Codex JSON 출력 형식은 판 고정(7절 12)으로 묶고, 판을 올릴 때 이 CR 의 단위시험을 다시 돌린다 | IT-34-003, IT-34-013 |
| 8 | 이 CR 이 따라야 하는 기존 규칙(업무 규칙 번호, 상태 전이, 계약, 승인 문구)은 무엇이고 그대로 되나 | BIZ-128: Codex 한도도 같은 한도 머리라 연결 묶음이면 다음 멤버로 넘기고, 턴 시한 실패는 넘기지 않는다. BIZ-123: 스킬 지정에 서버 항목이 없으면 시작하지 않는다. BIZ-241: 워크플로우 run 에서 승인이 필요한 서버 도구는 서버가 실행하지 않는다(Codex 쪽 승인 생략과 별개). BIZ-143: 콜백 본문 `error` 에도 `message`, `kind` 가 실린다. CR-104 허용 목록, CR-154 기록 가림, CR-112 성공 둔갑 막기, CR-106 시한 이어하기 신호를 Codex 에서도 지킨다 | IT-34-005, IT-34-002, IT-34-007, IT-34-003 |
| 9 | 구독 사용 한도에 걸리면 | 실행기가 한도 머리로 돌려주고 run 은 failed, `error.kind` 는 `USAGE_LIMIT`, `error.message` 에 한도 머리가 남는다. 연결 묶음이면 다음 멤버로 넘긴다 | IT-34-005 |
| 10 | Codex 가 모르는 도구 방식(NATIVE, HYBRID)이나 첨부가 오면 | 실행기가 사유(「Codex 일꾼은 AIMBASE 도구 방식만 씁니다」, 「Codex 일꾼은 그림, 문서 첨부를 받지 않습니다」)를 적어 실패로 돌려준다 | IT-34-014 |
| 11 | 기본 도구로 셸 명령이나 파일 쓰기를 시키면 | 셸 도구가 없어 명령이 돌지 않고, 파일 쓰기는 읽기 전용 샌드박스가 거절한다. 작업 폴더에 파일이 생기지 않는다 | IT-34-015 |

## 기획서 화면 대조

해당 없음: Aimbase 관리 화면은 기획서 화면 없이 개발팀이 만든 사내 플랫폼 화면이고, 이 CR 은 기존 「연결」 수정 창의 어댑터 목록에 선택지 하나를 더하고 기존 칸을 보이고 숨기는 것만 바꾼다

## 12. 시험

### 12.1 단위시험 (T3-5)

| TC ID | 무엇 | 시험 클래스 |
|---|---|---|
| TC-CODEX-001 | 명령에 읽기 전용 샌드박스, 기본 도구 끄기, MCP 서버 칸, 승인 생략, 허용 목록이 들어가고 머리글 값은 환경 변수로만 간다 | `CodexCliCommandTest` |
| TC-CODEX-002 | 기록용 명령에 서버 키가 없다 | `CodexCliCommandTest` |
| TC-CODEX-003 | JSON 줄을 읽어 thread_id, 마지막 답 글, 도구 관찰, 토큰을 채운다 | `CodexEventReaderTest` |
| TC-CODEX-004 | `turn.failed`, `turn.completed` 없는 끝, 종료 코드 0 아님은 실패다 | `CodexEventReaderTest`, `CodexCliWorkerTest` |
| TC-CODEX-005 | 사용 한도 문구는 한도 머리로 바뀐다 | `CodexEventReaderTest`, `CodexCliWorkerTest` |
| TC-CODEX-006 | 첫 턴은 시스템 메시지와 지난 대화를 붙이고, 다음 턴은 resume 에 이번 질문만 쓴다 | `CodexCliWorkerTest` |
| TC-CODEX-007 | 시한이 지나면 프로세스를 끊고 `turn timeout after` 로 실패한다. 요청 시한(CR-192)은 받은 때부터 세고 Codex 일꾼까지 전달된다 | `CodexCliWorkerTest`, `RunnerCodexEngineTest` |
| TC-CODEX-008 | NATIVE, HYBRID, 첨부는 사유를 적어 거절한다 | `CodexCliWorkerTest`, `RunnerCodexEngineTest` |
| TC-CODEX-009 | 실행기가 `engine` 으로 일꾼을 고르고 응답에 `engine` 을 싣는다. 모르는 값은 400 | `RunnerCodexEngineTest` |
| TC-CODEX-010 | 취소와 멈춤이 Codex 프로세스를 끊는다 | `CodexCliWorkerTest`, `CodexCliWorkerPoolTest`, `RunnerCodexEngineTest` |
| TC-CODEX-011 | 연결 종류 `codex-cli` 정규화, API 키 불필요, CLI 연결 판정 | `CodexCliConnectionTest` |
| TC-CODEX-012 | Codex 어댑터가 `engine: "codex"` 를 싣고, 응답의 `engine` 이 다르면 실패한다 | `CodexCliRunnerEngineTest` |
| TC-CODEX-013 | 모델 없는 Codex 연결은 400 이고 플랫폼 기본 모델로 바꾸지 않는다 | `CodexCliConnectionTest` |
| TC-WFERR-001 | AGENT_CALL TIMEOUT 결과, 턴 시한 사유는 `kind` TIMEOUT 이고, 한도 머리는 USAGE_LIMIT, 그 밖은 `kind` 가 없다 | `WorkflowRunErrorTest` |
| TC-WFERR-002 | run `error` 에 `step`, `error`, `message`, `kind` 가 실리고 `error` 와 `message` 가 같다 | `WorkflowRunErrorTest` |

### 12.2 통합 시험항목

영역 34 「Codex CLI 연결과 실패 종류」 를 새로 둔다(`tools/testbook/items/items_34.py`). CLI 실행기를 덮는 기존 항목은 Claude CLI 만 보며 바뀌는 동작이 없어 고칠 항목은 없다.

| 항목 | 무엇을 보나 | 판정 |
|---|---|---|
| IT-34-001 | Codex 연결의 AGENT_CALL 워크플로우가 서버 MCP 도구를 불러 completed, 도구 흐름에 호출이 남는다 | 서버 |
| IT-34-002 | 허용 목록 밖 도구는 Codex 가 부르지 못한다 | 서버 |
| IT-34-003 | 실행기 턴 시한을 넘긴 실행은 failed, `error.kind` TIMEOUT, `error.message` 가 있다 | 서버 |
| IT-34-004 | Codex 가 실패로 끝낸 턴(없는 모델)은 failed, `kind` 없음, `message` 에 Codex 원문 | 서버 |
| IT-34-005 | 한도 머리로 끝난 실행은 failed, `error.kind` USAGE_LIMIT | 단위 |
| IT-34-006 | Codex 연결 대화의 두 번째 질문이 첫 질문을 기억한다 | 서버 |
| IT-34-007 | 실행기 기록의 Codex 명령에 서버 키가 없다 | 서버 |
| IT-34-008 | Claude CLI 연결 워크플로우가 그대로 돌고 응답 `engine` 이 claude | 서버 |
| IT-34-009 | 연결 화면에서 Codex CLI 를 고르면 Tool Mode, 1년 토큰, Subagent 칸이 없고 저장하면 `codex-cli`, 목록에 「Codex CLI」 칩 | 화면, 서버 |
| IT-34-010 | 실행 중 취소하면 Codex 프로세스가 끝나고 run cancelled | 서버 |
| IT-34-011 | 같은 Codex 연결로 두 run 을 동시에 돌리면 둘 다 completed | 서버 |
| IT-34-012 | 실행기 MCP 주소가 틀리면 Codex 실행이 failed 이고 completed 가 아니다 | 단위 |
| IT-34-013 | Codex 요청에 `engine` 을 돌려주지 않는 실행기면 실패한다 | 단위 |
| IT-34-014 | NATIVE 도구 방식 Codex 연결은 사유를 적어 failed | 서버 |
| IT-34-015 | 셸 명령을 시켜도 돌지 않고 작업 폴더에 파일이 생기지 않는다 | 서버 |

## 13. 반영 기록

| 때 | 무엇 |
|---|---|
| 2026-11-30 | 설계. Codex CLI 0.171.0-alpha.13.2(맥, VS Code 확장 동봉)로 JSON 출력, 이어하기, MCP 호출, 기본 도구 봉인, 실패 형식을 실측 |
| 2026-11-30 | 실행기 이미지에 넣을 판을 npm `@openai/codex@0.169.0`(11/13 배포)으로 고정하고 같은 판으로 명령 칸을 다시 실측. `exec resume` 에 `-s`, `-C` 가 없어 샌드박스는 `-c sandbox_mode`, 작업 폴더는 프로세스 폴더로 바꿈. 끄는 기능 이름은 판마다 달라 모르는 이름이면 Codex 가 시작하지 않는다 |
| 2026-11-30 | 구현 중 보정: 엔진이 연결 기본 모델이 비면 플랫폼 기본 모델(Claude)을 실어 Codex 가 Claude 모델 이름으로 실패하는 것을 보고 Codex 연결은 모델을 필수로 바꿈. 작업 폴더에 쓰는 기능(BIZ-203, CR-187)은 Claude CLI 연결만 보게 함. 계정 폴더 소유자 맞추기를 배포 스크립트에 넣음. CR-192 를 먼저 합치기로 해(컨타 회신) 턴 시한은 받는 자리만 둠 |
| 2026-11-30 | CR-192(cb421407) 위로 다시 올림(컨타 지시). Codex 일꾼도 실행기가 요청을 받은 때부터 센 턴 시한을 받는다 |
| 2026-11-30 | 로컬 확인(api bootRun 18210, 실행기 jar 17210, Codex 0.169.0, 테넌트 cr160_local). ① Codex 연결 AGENT_CALL 이 서버 MCP 의 `get_current_time`, `calculate` 를 불러 completed(run 2037c485, 실행기 toolCalls=2), 응답 엔진 대조 통과 ② 턴 시한 5초 단계는 실행기 「요청 턴 시한 5초, 받은 때부터 셉니다」 뒤 5초에 끊겨 failed, `error.kind` TIMEOUT(run 00336460) ③ 로그인하지 않은 Codex 계정은 failed, `kind` 없음, `message` 에 Codex 원문 401(run 16e343dd). 사유 앞의 `cli_runner_unreachable:` 는 Claude 연결과 같은 기존 포장(CR-082)이고 실행기에는 닿았다. 로컬에서는 실행기의 공인 주소 찾기를 꺼야(`AGENT_STUN_SERVER=127.0.0.1`) 서버가 실행기 도구를 부를 수 있다 |
| 2026-11-30 | 로컬 확인 정리. 시험 연결 2개, 워크플로우 3개를 지우고 API 키를 폐기(이후 403), 맥 로컬 DB `aimbase_master.tenant_admins` 의 확인용 관리자 한 줄을 지운 뒤 같은 이메일 조회 0건. 로컬 앱, 실행기, Redis 를 내리고 임시 포트 등록을 뺌 |
| 2026-12-01 | dev 에 합침(CR-192 위, a06226e8). CR-192 의 두 시한 실패 문구(「Subagent execution timed out」, 말머리가 붙은 「turn timeout after N s」)를 모두 TIMEOUT 으로 가르는 단위시험을 더함. 59 반영(컨타 승인, 사용자 12/01 05:30): `./deploy.sh be`, `agent`, `fe`. 화면 빌드가 작업 폴더의 옛 화면 패키지로 멈춰 `npm ci` 뒤 다시 올림. 59 실행기 Codex 0.169.0, 계정 `bidding-review` 를 기기 코드로 로그인(「Logged in using ChatGPT」). bidding_system 에 연결 `cli-runner-bidding-codex-001`(codex-cli, 모델 gpt-6-astra, AIMBASE, 실행기 cli-runner-bidding)을 59 서버 안 관리자 로그인과 테넌트 임퍼소네이션으로 만들고, 이 연결로 대화 한 번이 「ok」 로 답함(실행기 turn end completed=true). 59 bidding_system 의 앱 MCP 는 연결 끊김이고 도구 목록에 리뷰 도구가 없어 GPT 검토관 확인 전에 입찰대행 쪽 준비가 필요하다. 우진비드 반영은 입찰대행 59 확인 뒤 |
| 2026-12-01 | 우진비드 AWS 반영(컨타 승인, 사용자 12/01 06:08). 돌고 있는 bidding_system 실행 0건 확인. CR-192 14절대로 실행기 계정 `local-agent-1` 의 로그인 파일 1년 토큰을 `cli-token.py` 로 토큰 파일에 옮김(기한 2027-10-11, 확인 질문 ok). dev `1ba056ec` 로 `./deploy.sh wjbid-be`, `wjbid-agent`. api 테넌트 마이그레이션 17건 성공, 실행기 등록, 실행기 기동 기록 「턴 시한 상한 3600초」. api 오류 기록 7줄은 DB 가 없는 다른 테넌트 7개를 건너뛴 기동 기록이다. Codex 계정 `bidding-review` 를 기기 코드로 로그인(코드 셋은 입력 없이 15분이 지나 끝나고 넷째 코드로 됨). 우진비드에는 관리자 비밀번호 파일이 없어 연결은 입찰대행 앱의 테넌트 키로 서버 안에서 만들었다. `cli-runner-bidding-codex-001`(codex-cli, 모델 gpt-6-astra, AIMBASE, 실행기 cli-runner-bidding, 기존 리뷰 연결 `cli-runner-bidding-tools-001` 과 같은 실행기 키), 대화 한 번 「ok」(실행기 completed=true) |
