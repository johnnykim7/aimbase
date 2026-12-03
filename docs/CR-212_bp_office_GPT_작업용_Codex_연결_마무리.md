# CR-212: bp-office GPT 작업용 Codex 연결 마무리

> 설계 버전: 1.0 | 최종 수정: 2026-12-02 | 관련 CR: CR-210, CR-192, CR-161, CR-159, CR-143, CR-129, CR-104, CR-095

- 발번: 2026-12-02
- 요청: bp-office CR-064 창(결정 토론과 계약서 교차 검토). 요청서 `bp-office/docs/협업/aimbase_요청_CR-064_Codex_CLI_연결.md` 6절
- 규모: 중. 새 API, 화면, 표는 없지만 서버 api(첨부 능력, LLM_CALL 요청, 실행기 요청 칸)와 실행기 두 모듈(aimbase-agent, cli-runner), 59 bp-office 실행기 구성까지 세 층을 함께 바꾼다
- 상태: 완료(2026-12-02)
- 변경 이력 등록: Aimbase 창(2026-12-02)
- 규칙: BIZ-308 고침(Codex 일꾼의 도구와 첨부)
- 사용자 결정: 2026-11-08 09:10:11 GPT 쪽은 Codex CLI 로 돌린다. 09:24:17 Aimbase 에 Codex CLI 연결을 더하고 Aimbase 에는 CR 로 요청한다

---

## 1. 배경

bp-office 의 결정 토론과 계약서 교차 검토는 같은 일을 Claude 와 GPT 가 따로 하고 결과를 견준다.
CR-210 이 Codex CLI 연결(`codex-cli`)을 만들었고 입찰대행 테넌트의 AGENT_CALL 로 확인했다.
bp-office 는 LLM_CALL 단계와 연결 묶음(`connection_group_id`)으로 부르고, 계약서 검토는 계약서 PDF 하나를 첨부(`files`)로 보낸다.

## 2. 지금 (2026-12-02 dev 7f403755, 59 조회)

| 순번 | 무엇 | 근거 |
|---|---|---|
| 1 | 59 bp_office 테넌트 연결은 Claude CLI 넷과 음성 하나다. 연결 묶음은 `cli-runner-bp-office-rr`(Claude CLI 셋) 하나다 | 59 `aimbase_bp_office.connections`, `connection_groups` |
| 2 | bp-office 실행기(`aimbase-agent-bp-office`, 실행기 이름 `cli-runner-bp-office`)에는 Codex 가 깔려 있지 않고 Codex 계정 폴더도 달려 있지 않다. 이미지가 CR-210 반영 전(11/30 20:34)에 만들어졌고, compose 에 Codex 계정 볼륨이 입찰대행 실행기(`aimbase-agent`)에만 있다 | 59 `docker exec`, `docker-compose.prod.yml` |
| 3 | LLM_CALL 은 요청에 도구 목록을 싣지 않는다. CLI 연결은 요청 도구가 없으면 연결의 `exposed_tools`, 그것도 없으면 서버가 CLI 에 여는 도구 전체를 싣는다. 59 의 그 목록은 44개이고 `web_search`, `http_request`, `send_notification`, `send_message`, `remote_trigger`, `schedule_cron`, `file_write` 가 들어 있다. Codex 일꾼은 MCP 승인을 생략(`approve`)하므로 LLM_CALL 에서 이 도구를 부를 수 있다 | `ClaudeCliRunnerClient.buildBody`, `CodexMcpServers.from`, 59 `global_config` `mcp.cli-exposed-tools` |
| 4 | Codex 연결의 첨부 능력은 「그림, PDF 모두 못 받음」 이다. 그래서 LLM_CALL 첨부 PDF 는 서버가 뽑은 글(32,000자까지, 글이 없으면 OCR)로만 싣고, 그림 첨부는 단계 실패다 | `CodexCliAdapter.capabilities`, `StepAttachmentResolver.addPdf` |
| 5 | 실행기 Codex 일꾼은 그림, 문서 블록이 있는 요청을 실패로 돌린다 | `CodexCliWorker.rejectAttachments` |
| 6 | Codex CLI 는 그림을 받는다(`codex exec -i <파일>`, `codex exec resume -i <파일>`). PDF 를 받는 칸은 없다. 셸을 봉인해 Codex 가 PDF 를 스스로 열 수도 없다 | `codex exec --help`(0.171.0-alpha.13.2, 맥) |

## 3. 요청 (브리핑)

1. 59 bp_office 테넌트에 Codex 연결과 Codex 연결만 담은 연결 묶음 하나. Codex 계정 로그인은 사용자가 기기 코드로 한다. 계정 값은 메시지와 문서에 쓰지 않는다
2. LLM_CALL 과 연결 묶음, `response_schema` 결과 검사와 다시 시도(CR-143)로도 Codex 가 도는지 확인하고, 안 되면 고친다
3. 계약서 PDF 하나를 첨부로 보내면 Codex 가 그 내용을 읽게 한다
4. 회신: 연결 묶음 이름, 모델 이름, 첨부 형식과 크기 한계, 한 실행의 시간 상한과 동시 실행 수

# 설계 (Aimbase 창, 2026-12-02)

## 7. 정한 것

| 순번 | 무엇 | 정한 것 | 근거 |
|---|---|---|---|
| 1 | 실행기 | bp_office 의 Codex 연결은 bp-office 실행기(`cli-runner-bp-office`)에서 돈다. 이 실행기에 서버의 Codex 계정 폴더(`./codex-accounts`)를 입찰대행 실행기와 같은 자리에 단다. 이미지는 CR-210 의 Dockerfile 그대로(Codex 0.169.0) 다시 만든다 | 테넌트마다 실행기를 나눈 지금 틀을 따른다. Claude 계정 폴더도 실행기들이 같은 폴더를 단다. 입찰대행 실행기와 계정은 건드리지 않는다 |
| 2 | 계정 | Codex 계정 폴더 `bp-office` 를 새로 두고 사용자가 기기 코드로 로그인한다 | 입찰대행 계정(`bidding-review`)의 동작을 바꾸지 않는다 |
| 3 | 연결 | `cli-runner-bp-office-codex-001`: 종류 `codex-cli`, 모델 `gpt-6-astra`, 실행기 `cli-runner-bp-office`, 계정 폴더 `/home/appuser/.codex-accounts/bp-office`, 도구 방식 AIMBASE, 실행기 키는 bp-office Claude 연결과 같은 값 | 모델은 입찰대행 연결과 같다. 바꾸는 곳은 이 연결 설정의 `model` |
| 4 | 연결 묶음 | `cli-runner-bp-office-codex`: 종류 `codex-cli`, 순서 PRIORITY, 멤버는 3 의 연결 하나 | 묶음은 종류가 다른 연결을 받지 않는다(`ConnectionGroupController.validateMembers`). Codex 가 막혀도 Claude 로 넘어가지 않는다(요청서 3절 4) |
| 5 | LLM_CALL 의 도구 | LLM_CALL 단계는 도구 없이 한 번 부르는 단계다. 단계가 요청에 「도구 고르지 않음」(`tool_choice` = `none`)을 싣고, Codex 연결이면 서버 api 가 실행기 요청에 `tool_choice: "none"` 을 싣는다. Codex 일꾼은 그 턴에 MCP 서버를 하나도 붙이지 않는다 | 2절 3. API 연결의 LLM_CALL 은 처음부터 도구가 없다. API 어댑터는 도구가 있을 때만 `tool_choice` 를 읽으므로 그대로다. Claude CLI 연결 요청에는 싣지 않는다(CR-210 7절 1 과 같이 Claude 요청은 지금과 같아야 한다) |
| 6 | 첨부 능력 | Codex 연결은 「그림을 받고, PDF 통째는 못 받고, PDF 는 쪽 그림과 뽑은 글을 함께 받는다」 | Codex CLI 가 받는 입력이 그림이다(2절 6). 글만 주면 표, 도장, 서명, 글자 층이 깨진 PDF 를 못 본다. 그림만 주면 인용(`quote`)을 그림 글자 읽기에 기대고 앞 20쪽 뒤를 잃는다. Claude 가 PDF 를 받을 때처럼 쪽마다 글과 그림을 함께 준다 |
| 7 | PDF 싣기 | 서버 api 가 PDF 를 쪽 그림(앞 `aimbase.pdf.max-pages-per-read` 쪽, 기본 20, `aimbase.pdf.image-dpi` 기본 100)과 뽑은 글(`PdfTextExtractor`, 32,000자, 글이 없으면 OCR 50쪽)로 바꿔 싣는다. 글을 그림 앞에 둔다. 쪽 그림을 못 만들면 지금처럼 뽑은 글만 싣고, 글도 그림도 없으면 단계 실패다. 워크플로우 첨부(LLM_CALL)와 대화 첨부가 같다 | 능력 값 하나가 두 길에서 같은 뜻이어야 한다. 대화 첨부도 같은 능력 값을 읽는다(`ChatController.resolveDocumentBlock`) |
| 8 | 그림 넘기기 | 실행기 Codex 일꾼은 그림 블록을 턴마다 임시 폴더에 파일로 써 `codex exec` 에 `--image` 로 넘기고 턴이 끝나면 지운다. 새 Codex 대화로 시작하는 턴(첫 턴, 기억한 대화가 없는 턴)은 지난 대화의 그림까지 싣고, 이어 가는 턴은 이번 질문의 그림만 싣는다. 문서(PDF 통째) 블록은 지금처럼 사유를 적어 실패로 돌린다 | 결과 검사 다시 시도(CR-143)가 실행기 재기동 뒤 새 대화로 시작해도 첨부를 잃지 않는다 |

## 8. 설계

### 8.1 서버 api

- `AdapterCapability` 에 셋째 칸 `pdfTextWithPageImages` 를 더한다. 기존 두 칸 생성자와 상수(`IMAGE_ONLY`, `IMAGE_AND_PDF`, `NONE`)는 셋째 칸이 거짓이다. 새 상수 `IMAGE_AND_PDF_TEXT`(그림 받음, PDF 통째 못 받음, PDF 는 쪽 그림과 글)
- `CodexCliAdapter.capabilities()` 는 `IMAGE_AND_PDF_TEXT`
- `StepAttachmentResolver.addPdf`, `ChatController.resolveDocumentBlock`: 쪽 그림을 실을 때 능력의 셋째 칸이 참이면 뽑은 글을 그림 앞에 글 블록으로 싣는다. 뽑은 글이 비면(스캔 PDF 에서 OCR 도 비면) 그림만 싣는다. 실행 기록 요약은 「쪽 그림 N장과 뽑은 글」
- `LlmCallStepExecutor`: 실행기, API 어댑터로 보내는 요청(`callLlm`, `callLlmStreaming`)의 `toolChoice` 를 `none` 으로 둔다
- `ClaudeCliRunnerClient.buildBody`: 엔진이 `codex` 이고 요청 `toolChoice` 가 `none` 이면 `tool_choice: "none"` 을 싣고 `allowed_tools` 는 싣지 않는다. Claude 엔진이면 싣지 않는다

### 8.2 실행기 (aimbase-agent, cli-runner)

- 실행기 요청 칸 `tool_choice`(문자열). `none` 이면 Codex 턴에 MCP 서버를 붙이지 않는다. 그 밖의 값과 빈 값은 지금과 같다. Claude 엔진은 이 칸을 읽지 않는다
- `CodexCliCommand.build` 에 그림 파일 목록을 받는다. 파일마다 `--image <경로>` 를 MCP 칸 앞, 대화 번호와 `-` 앞에 둔다
- `CodexCliWorker`: 첫 턴은 모든 사용자 메시지의 그림을, 다음 턴은 이번 질문의 그림을 모은다. 그림이 있으면 임시 폴더(`codex-images-`)에 순서대로 `image-<n>.<확장자>`(png, jpg, gif, webp)로 쓰고 명령에 넣는다. 프로세스가 끝나면(성공, 실패, 시한, 취소 모두) 폴더를 지운다. 실행 기록에는 그림 수만 남긴다
- 문서 블록은 `Codex 일꾼은 문서 첨부를 받지 않습니다` 로 실패. 그림은 받는다

### 8.3 배포와 59 설정

- `docker-compose.prod.yml` `aimbase-agent-bp-office` 에 `./codex-accounts:/home/appuser/.codex-accounts` 를 단다
- 59 반영: `./deploy.sh be`(서버 api), `./deploy.sh agent-bp-office`(bp-office 실행기만 새 이미지. 이 대상을 배포 스크립트에 더하고, 계정 폴더 `bp-office` 를 실행 계정 소유로 먼저 만든다). 입찰대행 실행기(`aimbase-agent`)는 다시 올리지 않는다
- 로그인: `docker exec -it aimbase-aimbase-agent-bp-office-1 env CODEX_HOME=/home/appuser/.codex-accounts/bp-office codex login --device-auth` 의 주소와 코드를 사용자가 브라우저에 넣는다
- 연결과 묶음: bp_office 테넌트에 7절 3, 4 를 관리자 API 로 만든다

## 9. 데이터

- 새 표, 새 칸, 마이그레이션이 없다. 59 bp_office 테넌트에 연결 한 행, 연결 묶음 한 행을 더한다

## 10. 영향 범위

- Claude CLI 연결: 실행기 요청이 바뀌지 않는다(`tool_choice` 를 싣지 않음). 첨부 능력도 그대로다
- API 연결의 LLM_CALL: 요청에 `toolChoice` `none` 이 실리지만 도구가 없는 요청이라 어댑터가 읽지 않는다(Anthropic, OpenAI 는 도구가 있을 때만 `tool_choice` 를 싣고, Ollama 는 `none` 이면 도구를 빼는데 도구가 없다)
- 입찰대행 Codex 연결: AGENT_CALL 로 부르므로 `tool_choice` 가 실리지 않는다. 첨부 능력이 바뀌어 대화에 그림, PDF 를 붙이면 Codex 에 그림이 간다. 입찰대행 실행기는 이번에 다시 올리지 않아 그런 요청은 옛 일꾼이 사유를 적어 실패로 돌린다. 지금 입찰대행은 Codex 연결에 첨부를 보내지 않는다
- 59 의 다른 실행기: 다시 올리지 않는다

## 11. 범위 밖

| 순번 | 무엇 | 이유 |
|---|---|---|
| 1 | Claude CLI 연결의 LLM_CALL 도구 | Claude CLI LLM_CALL 도 요청 도구가 없으면 서버 도구 전체가 실린다. bp-office Claude 워크플로우가 지금 그대로 돌고 있어 이 CR 에서 바꾸지 않는다. 후속 후보 |
| 2 | Codex 에 PDF 통째 넣기 | Codex CLI 에 받는 칸이 없다 |
| 3 | 워드, 글 파일 첨부 | 워크플로우 첨부(LLM_CALL)는 그림과 PDF 만 받는다(CR-159). bp-office 계약서 검토는 PDF 하나다 |
| 4 | 입찰대행 실행기와 우진비드 실행기 | 그림 넘기기가 필요한 곳이 없다. 다음 실행기 전체 반영 때 따라간다 |

## 예외·경계 상황

| 순번 | 질문 | 이 CR 에서 그때 어떻게 되나 | 시험항목 |
|---|---|---|---|
| 1 | 취소, 보류, 다시 연 것, 만료된 것, 이미 끝난 것이 들어오면 | 실행 중 취소하면 Codex 프로세스를 끊고 그림 임시 폴더를 지운다(CR-210 과 같음). 결과 검사 다시 시도는 같은 run 이라 기억한 Codex 대화를 이어 가고 교정 지시만 보낸다. 기억한 대화가 없으면 새 대화로 시작하며 지난 대화의 그림을 다시 싣는다 | IT-34-016 |
| 2 | 값이 비었거나 0 이거나 아직 없으면 | 첨부 참조가 비면 첨부 없이 돈다(CR-159). PDF 에서 쪽 그림을 못 만들면 뽑은 글만, 글이 비면 그림만, 둘 다 없으면 단계 실패. 연결 묶음 멤버가 없거나 Codex 계정이 로그인되지 않았으면 Codex 원문으로 실패하고 Claude 로 넘어가지 않는다 | IT-34-016, IT-34-017 |
| 3 | 두 사람이나 두 기기가 같은 것을 동시에 하면 | run 마다 Codex 프로세스와 그림 임시 폴더가 따로다. 같은 run 의 턴은 하나씩 돈다. Codex 계정 하나의 구독 한도를 나눠 쓴다 | IT-34-011 |
| 4 | 연결이 끊기거나 같은 요청이 두 번 오면 | 실행기에 닿지 못하면 묶음이 BIZ-128 대로 다음 멤버를 찾는데 멤버가 하나라 실패한다. 턴 도중 실행기가 다시 뜨면 임시 폴더는 컨테이너와 함께 사라진다 | IT-34-017 |
| 5 | 같은 데이터를 쓰는 다른 화면, 다른 CR 은 어떻게 되나 | Claude CLI 연결 요청은 바뀌지 않는다. 입찰대행 Codex AGENT_CALL 은 도구가 그대로 실린다. 대화 첨부 PDF 도 Codex 연결이면 쪽 그림과 글로 간다 | IT-34-008, IT-34-018 |
| 6 | 실제 기기 화면 크기(태블릿, 좁은 PC 폭)에서 어떻게 보이나 | 해당 없음: 화면을 바꾸지 않는다 | 해당 없음 |
| 7 | 상대 서버와 맞춘 약속은 몇 판이고, 바뀌면 어디가 따라 바뀌나 | bp-office 와 맞춘 것은 요청서 4절 회신 네 가지(1판, 12/02). 서버 api 와 실행기 사이 `tool_choice` 칸은 이 CR 1판이고, 옛 실행기는 모르는 칸을 무시해 Codex LLM_CALL 에 도구를 싣는다. bp-office 실행기는 이번에 새로 올린다 | IT-34-016 |
| 8 | 이 CR 이 따라야 하는 기존 규칙(업무 규칙 번호, 상태 전이, 계약, 승인 문구)은 무엇이고 그대로 되나 | BIZ-308 을 고친다(그림 받음, LLM_CALL 도구 없음). BIZ-128 묶음 넘기기, CR-143 결과 검사와 다시 시도, CR-159 단계 첨부, CR-104 허용 목록(AGENT_CALL)은 그대로 | IT-34-016, IT-34-017 |

## 기획서 화면 대조

해당 없음: 화면을 바꾸지 않는다.

## 12. 시험

### 12.1 단위시험 (T3-5)

| TC ID | 무엇 | 시험 클래스 |
|---|---|---|
| TC-CODEX-014 | 그림 파일마다 `--image` 가 대화 번호와 `-` 앞에 들어간다 | `CodexCliCommandTest` |
| TC-CODEX-015 | 첫 턴은 지난 대화까지 그림을 모으고 다음 턴은 이번 질문의 그림만 모은다. 그림을 임시 파일로 써 넘기고 턴이 끝나면 지운다. 문서 블록은 거절한다 | `CodexCliWorkerTest` |
| TC-CODEX-016 | `tool_choice` `none` 인 Codex 요청은 MCP 서버를 붙이지 않는다 | `RunnerCodexEngineTest` |
| TC-CODEX-017 | Codex 연결 요청에 `toolChoice` `none` 이면 `tool_choice` 를 싣고 `allowed_tools` 를 싣지 않는다. Claude 연결 요청에는 싣지 않는다 | `CodexCliRunnerEngineTest` |
| TC-ATT-PDFTXT-001 | 셋째 능력 칸이 참인 연결은 PDF 를 쪽 그림과 뽑은 글로 싣고, 글이 비면 그림만 싣는다. 다른 연결은 지금과 같다 | `StepAttachmentResolverTest` |
| TC-LLMCALL-NOTOOL-001 | LLM_CALL 요청의 `toolChoice` 가 `none` 이다 | `LlmCallStepExecutorAttachmentTest` |

### 12.2 통합 시험항목

영역 34 에 셋을 더한다. IT-34-014 는 NATIVE 거절만 보므로 그대로다.

| 항목 | 무엇을 보나 | 판정 |
|---|---|---|
| IT-34-016 | Codex 연결 묶음의 LLM_CALL 이 `response_schema` 결과를 내고 completed, 실행기 기록에 MCP 서버가 없다 | 서버 |
| IT-34-017 | Codex 연결 묶음의 LLM_CALL 에 PDF 를 첨부하면 실행기 기록에 그림 수가 남고 결과에 PDF 내용이 있다 | 서버 |
| IT-34-018 | Claude CLI 연결 묶음 LLM_CALL 이 그대로 completed 이고 실행기 요청에 `tool_choice` 가 없다 | 서버 |

## 13. 반영 기록

| 때 | 무엇 |
|---|---|
| 2026-12-02 | 설계 |
| 2026-12-02 | 구현 49c9da98. 배포 스크립트에 `agent-bp-office` 대상을 더함 |
| 2026-12-02 | 로컬 확인(서버 18212, 실행기 17212, PDF 변환 대역 18213). Codex 묶음 LLM_CALL 에 2쪽 계약서 PDF(1쪽 글, 2쪽 그림만)를 첨부해 실행. 실행기가 받은 요청은 `engine` codex, `tool_choice` none, `allowed_tools` 없음, 블록은 첨부 이름, 추출한 글, 쪽 그림 2장, 지시 순. Codex 명령에 `--image` 2개가 붙고 MCP 서버 0개, 턴이 끝나면 그림 임시 폴더가 지워짐. Codex 기록에 글(12,500,000)과 그림 2장이 들어감. 같은 입력의 Claude CLI LLM_CALL 요청에는 `tool_choice` 가 없고 PDF 가 문서로 감. Codex 답은 로컬 계정 사용 한도로 10:33 뒤 확인 |
| 2026-12-02 | 로컬 Codex 실제 답(10:34, gpt-6-astra, 7.5초, 입력 4,452 토큰). 같은 계약서 PDF 로 `contract_amount` 12500000, `end_date` 2027-05-31, `termination_notice_days` 45, `signed_date` 2026-11-28 을 돌려줌. 45 는 2쪽 그림에만 있는 값이라 쪽 그림을 읽은 것. 응답 형식(`response_schema`)대로 `structured_data` 가 채워짐 |
| 2026-12-02 | 59 반영(컨타 승인, 사용자 12:46:58). dev 에 합침(f4597d74, 앞으로 감기). 서버 compose 는 이 건 앞 dev 와 같고 바뀌는 것은 bp-office 실행기의 Codex 계정 폴더 한 줄. `./deploy.sh be`(api 12:48:52 기동), `./deploy.sh agent-bp-office`(실행기 12:49:36 등록, Codex 0.169.0, 계정 폴더 `bp-office` 실행 계정 소유 700). 입찰대행 계정 폴더 `bidding-review` 는 그대로. bp_office 에 연결 `cli-runner-bp-office-codex-001`(codex-cli, gpt-6-astra, AIMBASE, 실행기 cli-runner-bp-office, 실행기 키는 기존 bp-office Claude 연결과 같고 실행기 설정과 대조함)과 이 연결만 든 묶음 `cli-runner-bp-office-codex`(PRIORITY)를 서버 안 관리자 로그인과 테넌트 임퍼소네이션으로 더함. 12:52 기기 코드 로그인을 컨타로 요청 |
| 2026-12-02 | 59 읽기 확인(12:54 이후). 입찰대행 실행기는 재기동하지 않았고 Codex 로그인 유지. 최근 60분에 시작한 실행 가운데 돌고 있거나 실패한 것은 bp_wes 1건뿐이고 api 재기동 뒤(12:50:01) 시작했다. 사유는 Claude CLI 의 「issue with the selected model (claude-sonnet-4-5)」 이고 같은 오류가 bp_wes 에서 12/01 08:50 부터 61건, axopm_companyA 에서 12/01 부터 47건이라 이 배포 전부터다. bp_office Claude 연결 4개도 모델이 claude-sonnet-4-5 다. 이 건에서는 고치지 않고 컨타에 알림. 배포 전에 돌고 있는 실행 수는 세지 않았다. 관리자 로그인 시험이 첫 번째 관리자에서 매번 401 한 번씩 남았다 |
| 2026-12-02 | 59 bp_office Claude 연결 읽기 확인(컨타 지시, 12:58). work01, work02, work03 의 상태 `disconnected` 는 10/30 06:02 추가 때의 값이고 수정 시각도 같아 이 반영 전부터다. 상태는 연결 테스트를 눌러야 바뀌고 묶음 선택은 이 값을 읽지 않는다(`ConnectionGroupSelector`). 계정 폴더의 1년 토큰 파일은 work01, work02 에 있고(기한 2027-11-16) work03 에는 없다. 실행기 코드는 토큰 파일이 없으면 `cli_account_token_missing` 으로 거절하고 묶음은 다음 멤버로 넘긴다. 59 실행기 기록에 이 오류가 남은 것은 0건이고 실제 호출은 하지 않았다. axopm_companyA 47건의 오류 글도 모델이 claude-sonnet-4-5 다(12/01 09:00 부터) |
| 2026-12-02 | 로컬 추가 확인(13:26, 실제 Codex). ① Codex 연결 AGENT_CALL 은 도구가 그대로 붙어 `calculate` 를 한 번 부르고 7006652 로 답함(run e10dd499, mcpServers=1, toolCalls=1). IT-34-018 의 2번은 같은 성질을 다른 도구로 본 것이고 `builtin_file_read` 로는 보지 않았다 ② 결과 검사와 다시 묻기: 맞출 수 없는 `response_schema`(최소 10, 최대 5)로 돌리면 같은 Codex 대화를 이어 다시 묻고, 단계 시도 3번에 걸쳐 모두 9턴 뒤 BIZ-034 사유로 failed(run 7f7b450f). 맞출 수 있는 형식은 세 번 모두 첫 답에서 맞아(run e6c99c0a, 85076492, ec0d1d93), 어긋난 답이 다시 묻기로 고쳐지는 경우는 실제 모델로 보지 못했다 |
| 2026-12-02 | 59 bp-office Codex 로그인 두 번 모두 입력 없이 15분이 지나 끝남(12:52, 13:09 코드). 13:25 조회에서 bp-office 로그인 전, 입찰대행 `bidding-review` 는 로그인 유지. 컨타 지시로 새 코드는 사용자가 로그인할 수 있다고 알릴 때 만든다. 59 확인용 임시 워크플로우도 사용자 결정 전에는 만들지 않는다 |
| 2026-12-02 | 세 번째 로그인 코드(14:37)도 15분이 지나 끝남. 14:53 조회에서 bp-office 는 로그인 전, 입찰대행 `bidding-review` 는 로그인 유지. 59 확인용 임시 워크플로우 2개는 사용자가 14:36 에 승인했고, 로그인 뒤에 돌리기로 해 아직 넣지 않았다 |
| 2026-12-02 | 네 번째 코드(15:19, 사용자 15:19:28 승인)로 15:20 에 bp-office Codex 로그인 성공. 입찰대행 `bidding-review` 로그인도 그대로다 |
| 2026-12-02 | 59 bp_office 실제 확인(사용자 14:36:49 승인). 임시 워크플로우 `cr212-tmp-codex-pdf`(묶음 `cli-runner-bp-office-codex`, 2쪽 시험 계약서 PDF, `response_schema`)를 한 번 실행해 15.1초에 completed, `contract_amount` 12500000, `end_date` 2027-05-31, `termination_notice_days` 45, `signed_date` 2026-11-28(run 151bae2d, gpt-6-astra, 실행기 기록 images=2, mcpServers=0, toolCalls=0, 6.3초). 임시 워크플로우 `cr212-tmp-claude`(묶음 `cli-runner-bp-office-rr`, PDF 없음)는 시도 3번 뒤 failed(run 7569918a). 실행기 기록에서 묶음의 세 계정이 서로 다른 사유로 실패했다. work01 은 「issue with the selected model (claude-sonnet-4-5)」(두 번), work02 는 「Your organization has disabled Claude subscription access for Claude Code」, work03 은 토큰 파일이 없어 `cli_account_token_missing`. 실행 결과에는 마지막 시도인 work01 의 사유만 남는다. 모델만 바꾸면 work02, work03 은 그대로 실패한다. 연결은 고치지 않았다. 두 워크플로우는 삭제 API 로 지워 조회가 404 이고, 행은 `is_active` false 로 남는다(BIZ-116). 실행 기록 2건과 첨부 1건은 남는다. bp_office 의 사용 중인 워크플로우는 18개다 |
| 2026-12-02 | 입찰대행 확인(15:22). 실행기는 12/01 20:34 기동 그대로 재기동 0회, Codex 로그인 유지, 연결 `cli-runner-bidding-codex-001` 은 바꾸지 않았다. 이 반영 뒤 입찰대행 테넌트에서 시작한 실행이 0건이라 실제 호출로 도는지는 보지 못했다 |
| 2026-12-02 | 로컬 정리(15:30). 시험 워크플로우 6개, 묶음 1개, 연결 2개를 지우고 실행기 키를 폐기했다. 시험 관리자 1줄을 지워 0건을 확인했다. 시험 서버(18212, 17212, 19212, 17213, 18213, 16212)를 내리고 포트 등록부에서 뺐다 |
| 2026-12-02 | bp-office 창이 59 bp_office 에 GPT 워크플로우 4개(`bp-office-debate-position-gpt`, `bp-office-debate-rebuttal-gpt`, `bp-office-debate-restatement-gpt`, `bp-office-contract-review-gpt`)를 묶음 `cli-runner-bp-office-codex` 로 등록하고 15:24 에 실행했다. 실행 기록 4건이 completed 이고, 실행기 기록의 Codex 턴 4번은 7.7초에서 20.1초다. 네 턴이 같은 시각에 시작해 함께 돌았다 |

## 14. 요청서 회신 (bp-office CR-064 4절 3)

59 설정값과 서버 코드 기준이다(2026-12-02 확인).

| 순번 | 항목 | 회신 |
|---|---|---|
| 1 | 방식 | 실행 입력 `files` 의 PDF 를 서버가 쪽 그림(JPEG, 100 DPI)과 추출한 글로 바꿔 Codex 에 넘긴다. 글이 50자 미만인 스캔본은 OCR(한국어, 영어, 최대 50쪽)로 글을 얻는다. 쪽 그림을 만들지 못하면 글만 넘기고, 글도 없으면 단계가 실패한다 |
| 2 | 받는 형식 | PDF 와 그림(PNG, JPEG, GIF, WEBP). 워드, 글 파일 같은 그 밖의 형식은 단계가 실패한다 |
| 3 | 크기 | 올리기 한도는 PDF 한 파일 32MB, 그림 한 파일 10MB, 한 대화(`session_id`)에 첨부 10개, 보관 24시간. 그림은 긴 변이 1568px 를 넘으면 줄여 보낸다. 20쪽을 넘는 PDF 는 앞 20쪽만 그림으로 가고, 글은 문서 전체에서 32,000자까지 간다 |
| 4 | 실행 시간 | Codex 한 번 호출은 bp-office 실행기 턴 시한 600초, 서버는 660초까지 기다린다. LLM_CALL 단계의 `timeout_ms` 는 실행기에 실리지 않는다(AGENT_CALL 만 해당). 실패하면 단계가 3초 간격으로 2번 더 시도한다. `response_schema` 에 맞지 않는 답은 같은 시도 안에서 최대 2번 다시 묻는다. 끝까지 맞지 않으면 한 실행에서 Codex 를 9번까지 부른다(시도 3번, 시도마다 3번. 로컬에서 확인) |
| 5 | 동시 실행 | Aimbase 쪽 Codex 동시 실행 상한은 없다(bp-office 실행기 Codex 프로세스 상한 0). 실제 상한은 Codex 계정의 사용 한도다. 한도에 걸린 연결은 묶음에서 5분 빠지고, 묶음에 다른 연결이 없으면 단계가 `connection_group_unavailable` 로 실패한다 |

## 15. 59 bp_office Claude 묶음 실패 (이 건의 범위 밖, CR-213 으로 이관)

2026-12-02 15:21 에 임시 워크플로우로 본 결과와 15:24 의 읽기 조회다. 연결과 계정은 고치지 않았다.

### 15.1 계정별 오류 원문

묶음 `cli-runner-bp-office-rr`, 모델 claude-sonnet-4-5, 실행 7569918a. 단계 시도 3번에 계정 호출은 4번이다.

| 순번 | 시각 | 계정 폴더 | 오류 원문 |
|---|---|---|---|
| 1 | 15:21:20 | work01 | There's an issue with the selected model (claude-sonnet-4-5). It may not exist or you may not have access to it. Run --model to pick a different model. |
| 2 | 15:21:25 | work02 | Your organization has disabled Claude subscription access for Claude Code · Use an Anthropic API key instead, or ask your admin to enable access |
| 3 | 15:21:29 | work03 | cli_account_token_missing:/home/appuser/.claude-accounts/work03 |
| 4 | 15:21:31 | work01 | 1번과 같다(work03 이 빠져 다음 멤버로 넘어감) |

### 15.2 바꿀 모델과 근거

바꿀 모델은 `claude-sonnet-5-5` 다.

| 순번 | 근거 |
|---|---|
| 1 | Anthropic 모델 종료 안내(https://platform.claude.com/docs/en/about-claude/model-deprecations, 12/02 조회)에 claude-sonnet-4-5 는 2026-11-30 종료, 대체 모델은 claude-sonnet-5-5 로 나온다 |
| 2 | 59 에서 claude-sonnet-4-5 로 끝까지 간 마지막 실행은 axopm_companyA 11/30 18:12, bp_wes 11/30 11:50 이다. 12/01 08:50 부터 같은 오류가 난다 |
| 3 | 같은 계정 폴더 local-agent-1 과 같은 CLI 2.1.325 로 lexflow 가 claude-opus-5-5 를 써 12/02 14:37 실행이 completed 다. 계정이 아니라 모델 종료가 원인이라는 쪽의 근거다 |

claude-sonnet-5-5 를 59 계정으로 실제 부른 적은 없다. 바꾼 뒤 한 번 실행해 확인해야 한다.

### 15.3 계정별로 할 일

| 순번 | 연결 | 모델 교체 | 그 밖에 |
|---|---|---|---|
| 1 | cli-runner-bp-office-work01 | 필요 | 없음(오류가 모델뿐) |
| 2 | cli-runner-bp-office-work02 | 필요 | 계정 조직의 관리자가 Claude Code 구독 사용을 켜거나 다른 계정으로 바꿔야 한다 |
| 3 | cli-runner-bp-office-work03 | 필요 | 계정 로그인 토큰(oauth-token.json)을 넣어야 한다 |
| 4 | cli-runner-bp-office-001 | 필요 | 15.4 |

### 15.4 cli-runner-bp-office-001

실제로 부르지 않았다. 같은 오류가 날 것으로 예상한다. 모델이 claude-sonnet-4-5 이고 계정 폴더가 local-agent-1 이다. axopm 실행기가 같은 호스트 폴더(`/home/therecommerce/aimbase/claude-accounts`)의 local-agent-1 로 같은 모델을 불러 지금 실행기 기록에 있는 143번이 모두 이 오류다(15:26 조회). 이 연결을 쓰는 bp-office 워크플로우는 `bp-office-lead-report`, `bp-office-debate-fact-check` 다.

### 15.5 같은 모델을 쓰는 59 의 다른 연결

| 순번 | 테넌트 | 연결 수 |
|---|---|---|
| 1 | axopm_companyA | 2 |
| 2 | bidding_system | 1 |
| 3 | bp_3plgw | 3 |
| 4 | bp_office | 4 |
| 5 | bp_wes | 17 |
| 6 | workmap | 1 |

입찰대행(`bidding_system`)은 Codex 연결은 바꾸지 않았고 로그인도 유지되지만, Claude 연결 `cli-runner-bidding-001` 은 같은 모델이라 실패할 것으로 예상한다. 서버 코드의 기본 모델(`ModelRouter`, `FallbackChainExecutor`, `LLMAdapterRegistry`, 실행기 `RunnerProperties` 등)에도 claude-sonnet-4-5 가 있어 별도 CR 에서 함께 봐야 한다. 운영 서버는 보지 않았다.
