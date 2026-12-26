# Aimbase 변경 이력 (Change Request Log)

> ai-sdlc 템플릿: v2.7.0 기반

> 기능 변경 및 설계 보정을 기록한다. git commit과 별개로, 비즈니스·설계 수준의 변경을 추적한다.
> T1~T4 설계 문서의 단일 파일 원칙에 따라, 이 문서가 변경 이력의 단일 진실 소스이다.

## 전체 요약

| CR 번호 | 변경 제목 | 변경 타입 | 영향도 | 적용 버전 | 상태 |
|---------|----------|----------|--------|----------|------|
| CR-001 | 초기 시스템 구축 | 신규 | High | v1.0.0 | ✅ 완료 |
| CR-002 | Python 사이드카 아키텍처 도입 | 변경 | High | v2.0.0 | ✅ 완료 |
| CR-003 | MCP 클라이언트 통합 완성 | 변경 | High | v2.1.0 | ✅ 완료 |
| CR-004 | Sprint 18 고급 기능 구현 완성 | 변경 | Medium | v2.2.0 | ✅ 완료 |
| CR-005 | 워크플로우 비주얼 스튜디오 | 변경 | Medium | v2.3.0 | ✅ 완료 |
| CR-006 | 도구 선택 제어 (Tool Selection Control) | 변경 | Medium | v2.4.0 | ✅ 완료 |
| CR-007 | 구조화된 출력 (Structured Output) | 변경 | High | v2.5.0 | ✅ 완료 |
| CR-008 | LLM 연결 테스트 실제 검증 | 버그수정 | Medium | v2.5.1 | ✅ 완료 |
| CR-009 | Python 사이드카 알파 기능 | 변경 | High | v3.0.0 | ✅ 완료 |
| CR-010 | 플랫폼 핵심 강화 | 변경 | High | v3.0.0 | ✅ 완료 |
| CR-011 | ClaudeCodeTool 안정화 및 확장성 개선 | 변경 | High | v3.1.0 | ✅ 완료 |
| CR-012 | LLM 컨텍스트 설계 보강 | 변경 | High | v3.2.0 | ✅ 완료 |
| CR-013 | API Rate Limit 방어 (TokenBucket) | 변경 | Medium | v3.3.0 | ✅ 완료 |
| CR-014 | App-Tenant 3계층 멀티테넌시 | 변경 | High | v3.4.0 | ✅ 완료 |
| CR-015 | 커넥션 그룹 Resilience + 키 관리 권한 체계 | 변경 | High | v3.5.0 | ✅ 완료 |
| CR-016 | 공용 워크플로우 + 빌트인 도구 확장 | 변경 | High | v3.6.0 | ✅ 완료 |
| CR-017 | FlowGuard Agent 범용 도구 확장 | 변경 | High | v3.7.0 | ✅ 완료 |
| CR-029 | Aimbase 1단계 고도화 — Native Tool + Session Meta + Context Assembly + Runtime 재배치 | 변경 | High | v4.0.0 | ✅ 완료 |
| CR-030 | Aimbase 2단계 고도화 — Hook Architecture + Extended Thinking + Agent Isolation + 압축 전략 강화 | 변경 | High | v4.1.0 | ✅ 완료 |
| CR-031 | 성능/퀄리티 메커니즘 — Post-Compact Recovery + MICRO_COMPACT + Extract Memories + Adaptive Thinking | 변경 | High | v5.0.0 | ✅ 완료 |
| CR-032 | 프로바이더 확장 — OpenAI Compatible shim + Bedrock + Vertex AI + 에이전트 라우팅 | 변경 | High | v5.0.0 | ✅ 완료 |
| CR-033 | 에이전트 구조적 사고 체계 — Plan Mode + Todo + Task 관리 (10개 Tool + FE 대시보드) | 변경 | High | v6.1.0 | ✅ 완료 |
| CR-034 | 멀티에이전트 협업 완성 — SendMessage + Built-in Agent 5타입 + Hook 14개 | 신규 | High | v6.0.0+ | ✅ 완료 |
| CR-035 | Tool/Policy 확장성·자동화 — ScheduleCron + SkillTool + Firecrawl + 도메인 필터링 (PRD-234~240) | 변경 | High | v6.2.0 | ✅ 완료 |
| CR-036 | 프롬프트 외부화 + 영문 전환 + OpenClaude 프롬프트 전수 포팅 (PRD-249~264, FE-020~021) | 변경 | High | v6.5.0 | 🔧 진행중 |
| CR-037 | 핵심 도구 네이티브화 — BashTool + FileWriteTool + WebSearchTool + SuggestBackgroundPR (PRD-241~244) | 변경 | High | v6.3.0 | ✅ 완료 |
| CR-038 | 에이전트 자율성 강화 — MCP 리소스 탐색·읽기 + 이벤트 트리거 + 세션 브리핑 (PRD-245~248, FE-019) | 변경 | High | v6.4.0 | ✅ 완료 |
| CR-039 | 고급 확장 도구 — Swarm 팀 협업 + Notebook 편집 + LSP 코드 분석 (PRD-265~268, FE-022) | 변경 | High | v6.6.0 | 🔧 진행중 |
| CR-040 | 런타임 설정 관리 — DB 기반 설정 + 관리자 UI + 하드코딩 제거 (PRD-269~272, FE-023) | 변경 | High | v6.7.0 | 🔧 진행중 |
| CR-043 | ClaudeCodeTool 다중계정 운영 정책 정착 — 테넌트 전용/공통 풀 페일오버 + 호출중 자동 재시도 | 변경 | Medium | v7.1.0 | ✅ 완료 |
| CR-044 | CLI 두뇌 + Aimbase 손발 — Claude CLI 네이티브 도구 봉인 + Aimbase MCP 강제 (PRD-279~282) | 변경 | High | v7.2.0 | 📝 등록 |
| CR-045 | 대화형 채팅 UI + 워크스페이스 컨텍스트 + 실시간 도구 이벤트 (PRD-290~293, FE-030~032) | 변경 | High | v7.3.0 | ✅ 완료 |
| CR-046 | Chat 실시간 제어·대화방 관리 — 중지(abort) + 자동끼어들기 + Soft Delete (PRD-294~297, FE-033) | 변경 | High | v7.4.0 | 🔧 진행중 |
| CR-047 | 런타임 성능 최적화 — 병렬 도구 실행 + Prefetch + Cache TTL 분기 + Hook 비동기 (PRD-298~301) | 변경 | High | v7.5.0 | 📝 등록 |
| CR-048 | 컨텍스트·토큰 효율 — Deferred Tool 스키마 런타임 주입 + Tool Result Storage + Adaptive Thinking 동적 조정 (PRD-300~302) | 변경 | High | v7.6.0 | 📝 등록 |
| CR-049 | 세션 복원·지침 체계 — Session Resume + Compact Boundary + 테넌트/프로젝트 커스텀 지침 (PRD-303~305, FE-034) | 변경 | High | v7.7.0 | 📝 등록 |
| CR-050 | Claude CLI → LLM 어댑터 승격 — Worker Pool + fork-session 병렬 브랜치 + Max 구독 정액제 활용 (PRD-306~309) | 변경 | High | v7.8.0 | ✅ 구현 완료 (2026-04-24) |
| CR-051 | SSE 스트림 가상 스레드 SecurityContext 전파 — AccessDenied 로그 해소 | 버그수정 | Low | v7.3.1 | ✅ 완료 |
| CR-052 | SessionStore append-only persist — conversation_sessions 중복키 근본 해소 | 버그수정 | Medium | v7.3.1 | ✅ 완료 |
| CR-053 | 서브에이전트 UX 완성 — Built-in Agent 프롬프트 고도화 + SSE 라이프사이클 이벤트 + FE Task 블록 렌더 (PRD-310~312, FE-035) | 변경 | Medium | v7.8.0 | 📝 등록 |
| CR-054 | Aimbase 플랫폼 공통 HttpRequestTool — 범용 REST 호출 Tool + Connection type=HTTP + 가이드 문서 | 신규 | High | v7.9.0 | ✅ 완료 |
| CR-055 | Evaluator-Optimizer 워크플로우 노드 — EVALUATOR_LOOP StepType 신설 (generator + evaluator + max_iterations + pass_criteria), Anthropic 6패턴 커버리지 완성 | 신규 | Medium | v7.10.0 | ✅ 설계 완료 |
| CR-058 | Aimbase Chat Widget SDK — 소비앱 임베드용 채팅 + 워크플로우 실행 가시화 + RAG 출처 카드 (CORS + 단기 위젯 토큰 + 워크플로우 SSE + Web Component/UMD) | 신규 | High | v8.0.0 | ✅ 완료 (Sprint 52+53) |
| CR-061 | 위젯 파일 업로드 (이미지/PDF Vision 첨부) — 사전업로드 + attachment_id 참조 + Anthropic document 블록 + 비-Anthropic 프로바이더 텍스트 추출 폴백 (PRD-319~323, FE-036, BIZ-099~101) | 신규 | Medium | v8.1.0 | 📝 설계 완료 |
| CR-060 | 위젯 음성 입력 (STT) — 마이크 녹음 + Whisper 변환 + 입력창 자동 삽입 (`/chat/stt` 전용 + `SpeechService` 추출 + scope `chat:stt` + BIZ-102~104 + global_config) (PRD-324~326, FE-037) | 신규 | Medium | v8.2.0 | 📝 설계 완료 |
| CR-065 | SubWorkflow 자식 run 분리 생성 — `SubWorkflowStepExecutor` 인라인 실행 → `WorkflowRunEntity` 별도 레코드 승격 + `parent_run_id` 트리 + 자식 개별 재시도 API (PRD-327~329) | 변경 | Medium | v8.3.0 | 📝 발번 |
| CR-066 | Tenant Flyway 자동 재실행 — `TenantMigrationRunner` + Admin API `POST /platform/tenants/migrate` + 실패 격리 + 운영 가이드 § 2-5 자동화 (PRD-330~332) | 변경 | Medium | v8.4.0 | ✅ 구현 완료 |
| CR-067 | EnhancedToolExecutor default bridge 본문 노출 — `ToolResultRenderer` 신설 + bridge 정정 (CR-050 Phase 9 후속, MCP stdio 직접 검증으로 본문 노출 확인) | 버그수정 | High | v8.5.0 | ✅ 구현 완료 |
| CR-068 | API 어댑터 도구 호출 회귀 4종 정공 — (1) CR-048 filterActive 회귀 (2) HttpRequestTool body type 오타 (3) anti-hallucination 지시문 누락 (4) actions_executed 메타 누락. 작년 4월 정상 동작 동등 회복 | 버그수정 | High | v8.5.1 | ✅ 구현 완료 |
| CR-069 | Claude CLI 호출 공통 빌더 — `ClaudeCliCommandBuilder` 신설 + ToolMode(AIMBASE/NATIVE/HYBRID) 단일 스위치. Worker / ClaudeCodeTool 양쪽 잠금 정책(strict-mcp-config / bypassPermissions / --tools "" sealing) 통일. application.yml `tool-mode` 외부화 | 변경 | Medium | v8.5.2 | ✅ 구현 완료 |
| CR-070 | ClaudeCodeTool 실시간 스트리밍 중계 보강 — Phase A: stdout 라인 단위 스트림 + `STREAM_SINK` ThreadLocal 패턴 적용 (ClaudeCliWorker/SubagentRunner 패턴 차용). Phase B: Agent 실행 시 Agent → 서버 진행 이벤트 push 채널 추가. ToS 안전한 (3) 표준 경로 UX 완성 | 변경 | Medium | v8.5.3 | 📝 발번 |
| CR-071 | ClaudeCliAdapter — 3경로(API/CLI어댑터/ClaudeCodeTool) 단일 LLMAdapter 통일. CLI 실행 주체(`ClaudeCliRunner`)를 connection 단위 자유 배치 (서버/사용자 PC). aimbase-agent Runner화 + ClaudeCliLlmAdapter→ClaudeCliAdapter 진화 + ClaudeCodeTool 즉시 삭제. ToolMode(CR-069) 재활용. API/CLI 어댑터 대칭(`AnthropicAdapter` vs `ClaudeCliAdapter`) | 변경 | High | v8.6.0 | ✅ 구현 완료 |
| CR-072 | Aimbase 서버 도구 MCP endpoint 노출 — Claude CLI 가 사용자 PC aimbase-agent (SDK 14개) 외에 **서버 도구 26개**(WebSearch / HttpRequest / SendMessage / ScheduleCron / Notebook / LSP 등) 도 MCP 채널로 호출할 수 있도록 서버에 `/mcp/sse` endpoint 신설. McpExposureLevel 메타데이터 + McpExposurePolicy 화이트리스트 (CLI 26 / NONE 6). ServerMcpConfig + ServerMcpToolDispatcher (PRE/POST_TOOL_USE Hook + Rate Limit). ClaudeCliAdapterConfig 다중 mcpServers (`aimbase-local` stdio + `aimbase-server` SSE w/ `type:"sse"`) 출력. SecurityConfig `/mcp/**` authenticated. McpToolConversion sdk-mcp/platform-core 공유. 단위 16 PASS + 회귀 PASS + **풀 e2e 검증 완료** (Claude CLI 가 `mcp__aimbase-server__web_search` 실호출 → Wikipedia 결과 반환 → 모델 답변 생성). 검증 중 발견·수정 7건 (핵심: SSE 트랜스포트 `type` 필드 누락) | 신규 | High | v8.7.0 | ✅ 구현 + e2e 검증 완료 |
| CR-073 | aimbase-agent Spring Boot 인스턴스 통합 + `--runner-mode` 플래그 제거 — `--mcp-stdio` 외 모든 진입은 SERVLET 단일 컨텍스트. RunnerProperties 에 server MCP 헤더 3종 추가. RunnerAutoConfiguration 이 ClaudeCliAdapterConfig 빈 통해 mcpConfigJson 빌드 후 Worker 에 주입 (CR-072 mcpServers 전파 경로). 단위 PASS + aimbase-agent 회귀 PASS | 변경 | Medium | v8.7.0 | ✅ 구현 완료 |
| CR-086 | X-Tenant-Id 헤더 신뢰 경계 강화 — JWT `tenant_id` claim ↔ `X-Tenant-Id` 헤더 일치 강제 (cross-tenant 사칭 차단). 소비앱 외부 '격리 안됨' 보고는 실측 반증(mcp/workflow DB-per-Tenant 물리격리·master 테이블 없음·운영 403), 진짜 약점=TenantResolver 헤더 무검증 신뢰 + JwtAuthenticationFilter claim 미대조 | 신규 | High | (미정) | 📝 발번 |
| CR-087 | 워크플로우 FOREACH step (동적 컬렉션 fan-out) — 신규 `FOREACH` StepType. 런타임 컬렉션 각 원소에 body step(LLM_CALL/TOOL_CALL/SUB_WORKFLOW 등) 위임 실행. sequential/parallel(VT) + max_concurrency + max_items 방어 + collect reducer(CR-085 append/merge 재사용) + on_item_error(fail/continue). EVALUATOR_LOOP/SUB_WORKFLOW 패턴의 형제 — 단일 노드 내부 루프이므로 DAG/cyclic 양 스케줄러 무변경. LangGraph Send/map 대응 | 신규 | High | (미정) | 📝 발번 |
| CR-088 | AGENT_CALL response_schema + 도구 루프 동시 지원 — AGENT_CALL config 에 `response_schema` 키 추가. SubagentRequest → ChatRequest → LLMRequest 까지 schema 전파. ToolCallHandler.executeLoop 시그니처에 resolvedSchema 추가하여 도구 루프 매 회차 어댑터 호출 시 schema 전달. AnthropicAdapter 의 `if(structured)/else if(tools)` 상호배타 → 결합으로 변경 (진짜 도구 + `structured_output` 가상 tool 한 배열에 함께). structured_output tool 호출되면 도구 루프 종료 + 결과 추출. 소비앱(bidding-agency) 제안서 워크플로우에서 AGENT_CALL이 공고 PDF 자율 열람 + TipTap 구조화 출력을 동시에 받기 위함 (CR-087 FOREACH collect:merge 와 짝). Anthropic 우선, 타 어댑터는 후속 CR | 신규 | High | (미정) | 📝 발번 |
| CR-089 | MCP SSE 클라이언트 baseUri/sseEndpoint 분리 + 재연결 메커니즘 — SDK 0.10.0 `HttpClientSseClientTransport` 는 `baseUri.resolve(sseEndpoint)` 방식으로 SSE 호출. Java URI 표준상 절대경로 sseEndpoint("/sse" 기본) 가 base path 를 덮어쓰므로 DB 의 `url` 컬럼에 context path(`/api/mcp`) 가 포함되면 SDK 호출이 root(`/sse`) 로 가서 404. `MCPServerClient.splitBaseAndSsePath` 신설 → baseUri=scheme://authority, sseEndpoint=path+"/sse" 로 자동 분리. 더불어 기존 `ApplicationReadyEvent` 1회성 autoconnect 만 있고 재시도 메커니즘 부재로 일시적 SSE 실패 후 영구 dead state. 3가지 보강: (1) `MCPServerManager.reconnect(serverId)` + `POST /api/v1/mcp-servers/{id}/reconnect` API (2) `@Scheduled fixedDelay=60s, initialDelay=120s` 주기 health check + 자동 재연결 (3) `MCPToolExecutor` lazy reconnect (호출 실패 시 1회 재연결+재시도). 운영에서 bidding_system 의 bidding-agency-mcp 가 어제부터 dead 상태로 워크플로우 막혀있던 버그 해소. 단위 27 PASS / mcp 회귀 PASS. DB 마이그레이션 불필요 | 신규 | High | v8.13.0 | ✅ 구현 |
| CR-090 | 워크플로우 실행 가시성 — `workflow_run_events` 테이블 + 조회 API. V64 마이그레이션(id BIGSERIAL, run_id UUID, step_id, iteration INT nullable, event_type[STEP_START/TOOL_USE/TOOL_RESULT/LLM_RESPONSE/STEP_END/STEP_FAILED], tool_name, duration_ms, payload JSONB[메타만], trace_id, subagent_run_id, created_at) + 인덱스 `(run_id, created_at)` + 부분인덱스 `(trace_id WHERE NOT NULL)`. **얇은 버전 원칙**: prompt/response 원본 저장 안 함, `trace_id`/`subagent_run_id` 참조 키로만 join. payload 는 메타만(input_keys, preview ≤100자, finish_reason 등). **신규 컴포넌트**: `WorkflowRunEventEntity` + `WorkflowRunEventRepository` + `WorkflowRunEventRecorder`(VT fire-and-forget, 예외 격리, TenantContext 캡처 재주입). **Hook in 3곳(DAG/cyclic 양경로)**: `WorkflowEngine.doExecuteAsync/executeCyclic` (STEP_START/END/FAILED + cyclic step_budget_exceeded), `ToolCallStepExecutor.execute` (TOOL_USE + TOOL_RESULT), `LlmCallStepExecutor.execute` (LLM_RESPONSE Phase1+Phase2). **ToolCallHandler.executeLoop hook 은 후속 보류** — AGENT_CALL → SubagentRunner → OrchestratorEngine.chat 경로에서 `ToolContext.workflowRunId` 가 null 로 들어와 이벤트 발행 안 됨, 전파 보강 후속 CR. **모두 async fire-and-forget** — 워크플로우 hot path 지연 0. **API**: `GET /api/v1/workflows/runs/{runId}/events` (시간순). 단위 테스트 Recorder 9 + Controller 3 PASS, 회귀 PASS. 운영 V64 적용·실사용 검증 대기 | 신규 | Medium | v8.14.0 | ✅ 구현 |
| CR-092 | 전통적 OCR 통합 (Tesseract) — 스캔 PDF·이미지 텍스트 추출 완성. 현재 `_read_pdf_pdfplumber(ocr_enabled)` 가 인자만 받고 본문 미사용(반쪽 구현). Vision 모델(CR-061)과 분리된 결정론·오프라인 OCR 경로 정식 신설. **Sidecar**: 신규 `rag_pipeline/tools/ocr.py`(`ocr_image_bytes`, `ocr_pdf_bytes`, 화이트리스트 검증) + `_read_pdf_pdfplumber` ocr 실연결(상위 `read_pdf` 에서 분기 — OCR 경로 vs 텍스트 추출 경로) + 신규 MCP 툴 `ocr_image(file_base64, languages)` + `read_pdf` 시그니처 확장(`ocr_languages`, `ocr_max_pages`). **BE**: `PdfTextExtractor` 1차 parse_document 결과 < BIZ-107 임계(50자) 시 `read_pdf(ocr_enabled=true)` fallback + `MCPRagClient.readPdf` + `MCPRagClient.ocrImage` + `aimbase.ocr.*` 설정 4키 (`@Value` 주입). 신규 Built-in Tool `OcrImageTool` (READ_ONLY, MCPRagClient 위임) + `McpExposurePolicy.CLI_EXPOSED` 27개로 확장 (Claude CLI 자율 호출 가능). **인프라**: Dockerfile `tesseract-ocr-kor` + `tesseract-ocr-eng` 명시 언어팩 추가 + `pyproject.toml` `pytesseract`/`pdf2image`/`Pillow` 명시. **마이그레이션**: V65 master `global_config` 4 row(`aimbase.ocr.enabled/languages/max-pages/fallback-threshold-chars`). **신규 BIZ**: BIZ-105(페이지 상한 50) / BIZ-106(언어 화이트리스트: eng/kor/jpn/chi_sim/chi_tra/fra/deu/spa) / BIZ-107(BE fallback 50자 임계). **테스트**: sidecar 26 PASS (validate 7 + ocr_image 5 + ocr_pdf 10 + read_pdf 라우팅 4) + BE 19 PASS (PdfTextExtractor 11 + OcrImageTool 8) + 통합 IT 골격 `test_ocr_integration.py`(게이트 `OCR_IT=true`). **가이드**: API v3.4.0 § 20 + Ops v3.4.0 시나리오 O. **Non-Goals**: 수식/표/손글씨 OCR, 다국어 자동감지, OCR 진행률 SSE | 신규 | Medium | v8.15.0 | ✅ 구현 |
| CR-093 | 서브에이전트 갭 정공 해소 (잔여 3건) — 3자 벤치마크(Aimbase vs OpenClaude vs Claude CLI)로 비용 1/15~1/50 우위가 입증된 상태에서, 코드 실측으로 드러난 잔여 갭만 묶어 정공 처리. **남는 진짜 갭 3건 모두 해소**: (갭 ①, 화이트리스트 코드 레벨 강제) `SubagentRunner.executeAgent` 가 `AgentTypeRegistry.getConfig().allowedTools()` 를 `ToolFilterContext` 로 변환해 `ChatRequest.toolFilter` 에 주입 — V57 프롬프트 부탁이 아닌 `ToolRegistry.getToolDefs(filter)` 단계에서 강제. readOnly 타입은 `readOnlyMode=true` 이중 방어. (갭 ②, Plan FSM 자동 진입 — **A안 채택**) `agentType == PLAN` 진입 시 부모 세션 기준 `PlanService.hasActivePlan` 확인 후 `PlanService.createPlan()` 자동 호출 → PLANNING 상태. 시스템 프롬프트에 `plan_id` + `exit_plan_mode` 안내 자동 주입. 부모 세션 없거나 PlanService 실패 시 안전 폴백(B안 동작). (갭 ③, 재귀 차단) `subagent_runs.depth` 컬럼 신설(V65 tenant 마이그레이션) + `child_session` 인덱스 + `SubagentRunner.resolveDepth(parentSessionId)` 가 `findFirstByChildSessionId` 로 부모 row 조회해 depth+1. `MAX_SUBAGENT_DEPTH=3` 초과 시 DB row/훅/Worktree 모두 생략하고 즉시 FAILED 반환. **신규 BIZ**: BIZ-108(AgentType별 도구 화이트리스트 코드 레벨 강제) / BIZ-109(서브에이전트 재귀 깊이 최대 3) / BIZ-110(Plan FSM 자동 진입 조건 — PLAN 진입 + active plan 부재 + 부모 세션 존재). **영향 범위**: SubagentRunner / SubagentRunEntity / SubagentRunRepository / V65 tenant 마이그레이션. **테스트**: 신규 SubagentRunnerCr093Test 9 PASS (화이트리스트 전파 2 + Plan 자동 진입 3 + depth 카운팅·차단 3 + GENERAL 무영향 1) + 기존 SubagentRunnerTest/AgentOrchestratorTest/AgentCallStepExecutorTest 생성자 PlanService 주입 회귀 PASS + agent 패키지 + tool.builtin + workflow.step 회귀 PASS. **운영 배포 + 5 테넌트 e2e PASS**(2026-06-03 19:18~19:21 KST): `TENANT_AUTO_MIGRATE_ON_STARTUP=true` 1회 ON → ProdTenantMigrationInitializer 가 5개 테넌트(flowguard_dev/shopai-store-a/bidding_system/shopai-store-b/axopm_companyA) V65 자동 적용 성공 5 / 실패 0 → flag OFF 복원. DB 전수 확인: flyway v65 success=true + `subagent_runs.depth INT DEFAULT 0` + `idx_subagent_runs_child_session` 5개 테넌트 모두 존재. BE 재기동 후 ToolRegistry 47 tools / Server MCP 27 CLI-exposed 회귀 없음. **Non-Goals**: 이미 구현된 ToolResultStorage/ContextWindowManager/MemoryAutoExtract 재손질, 도구 루프 횟수 변경, AgentType 추가, 사용자 정의 agent 마크다운 등록(별도 CR) | 변경 | Medium | v8.16.0 | ✅ 운영 라이브 |
| CR-094 | ParseDocumentTool 신설 — AGENT 자율 호출용 8종 문서 파싱(PDF/DOCX/PPTX/XLSX/CSV/HTML/TXT/MD). 사이드카 `parse_document` MCP 도구를 BE Built-in Tool(READ_ONLY)로 노출, Native Read 가 binary 로 거부하는 DOCX/XLSX/PPTX 등을 LLM 이 직접 파싱. url/file_path 입력 + 화이트리스트 검증 + 50MB 상한 + 32K 응답 절삭 | 신규 | Low | v8.16.0 | ✅ 구현 (커밋 b42a244) |
| CR-095 | PDF Native 비전 파싱 (openclaude 1:1 포팅) — PDF 를 사이드카 텍스트 추출(unstructured/OCR ~38초)이 아니라 LLM API 안에서 모델 비전으로 파싱. ≤3MB & 지원 어댑터 → base64 `document` block 통째 / >3MB or 미지원 → poppler(pdf2image, CR-092 기설치)로 페이지→JPEG 이미지화 → `image` block 배열. 상수(`PDF_EXTRACT_SIZE_THRESHOLD`=3MB / `PDF_MAX_PAGES_PER_READ`=20 / `PDF_AT_MENTION_INLINE_THRESHOLD`=10) application.yml 외부화. **사이드카** `pdf_to_images(base64, pages?)` MCP 도구 신설. **도구 결과 멀티모달 주입(핵심 구조 확장)**: openclaude `newMessages`(isMeta user 메시지로 document/image block 별도 주입) 대응 — `ToolResult.newMessages` 필드 + `ToolCallHandler` 도구 루프 주입 + `UnifiedMessage.ofUserContent`. **두 진입점**: ChatController.resolveDocumentBlock 3MB 게이트 + ParseDocumentTool PDF 비전 경로. 비전 주체=Anthropic 기본 + 로컬 Ollama 비전 옵션(IMAGE_ONLY+images 구조 준비됨, 비전 모델 pull 전제조건). **후속(06-05)**: 13MB/29p turn timeout = openclaude 10p 분할 가드(`PDF_AT_MENTION_INLINE_THRESHOLD`) 누락 → `pdf_page_count` 도구 + `PdfVisionResolver` NEEDS_SPLIT 가드(임계 초과 시 모델이 `pages` 로 분할 호출) + `ParseDocumentTool` `pages` 파라미터. 원본=`docs/origins/원본_요구사항_PDF_비전파싱_20260604.md` | 신규 | High | v8.18.0 | ✅ 운영 라이브 |
| CR-096 | Super Admin 테넌트 임퍼소네이션 — 플랫폼 관리자가 테넌트를 골라 '들어가서' 해당 테넌트 화면(워크플로우/RAG/정책/세션 등) 전체를 보는 운영 UI. **현 구조 실측**: ①로그인은 테넌트 DB `users` 만 조회(이메일로 tenant 자동 resolve, 1유저=1테넌트) ②Master `tenant_admins` 테이블/엔티티/리포지토리는 존재하나 `findByEmail` 호출처 0건 = 죽은 인프라 ③`JwtAuthenticationFilter:118` 가 access 토큰 `tenant_id` claim ≠ `X-Tenant-Id` 헤더면 403(CR-086 사칭 방어, 이미 구현됨) → super admin 이라도 헤더만 바꿔선 타 테넌트 접근 불가. **해소 방식(정공)**: 헤더 가드 유지한 채, super admin 만 합법적으로 대상 테넌트 토큰을 발급받게 함. **BE**: (1) `AuthController.login` 에 Master `tenant_admins` 로그인 분기 추가 — 이메일이 tenant_admins 에 있으면 `tenant_id=null` + role=`super_admin` 토큰 발급(기존 users 경로 하위호환 100%) (2) `JwtProvider.generateImpersonationToken` — 대상 `tenant_id` + role=super_admin + `impersonating=true` + `actor=관리자 email` claim, 단기(30분) (3) `POST /api/v1/platform/tenants/{id}/impersonate`(ROLE_SUPER_ADMIN 전용) — tenant active 검증 후 임퍼소네이션 토큰 발급 + 감사 로깅(BIZ-020). 403 헤더 가드는 무변경(impersonation 토큰의 tenant_id claim = 대상 테넌트라 일치 통과). **FE**: (4) super admin 로그인 시 테넌트 선택 화면(`GET /platform/tenants` 목록, ID 비노출·name 표시) (5) 선택→impersonate 호출→토큰+tenant_id localStorage 교체→전체 화면 동작 (6) 상단 임퍼소네이션 배너 + '나가기'(super admin 토큰 복원). **마이그레이션**: 없음(tenant_admins·admin@platform.local 계정 기존재). **Non-Goals**: 테넌트 간 데이터 이동/복사, super admin 셀프 가입, impersonation 중 쓰기 작업 제한(읽기·쓰기 동일 권한 — 후속 검토) | 신규 | Medium | (미정) | 🚧 구현 중 |
| CR-097 | SUB_WORKFLOW 비주얼 에디터 노출 (FE 마감) — BE `SUB_WORKFLOW` StepType + `SubWorkflowStepExecutor`(2026-04-04 v4.0 병합 시 완성, 변수치환·위상정렬·재시도까지 동작)는 살아있으나 **FE 비주얼 에디터에 통째로 미노출**되어 화면으로 서브워크플로우 노드를 만들 수 없음. **실측 누락 4곳**: ①`components/workflow/NodePalette.tsx:1` PALETTE_ITEMS 8종에 sub_workflow 없음 ②`components/workflow/ConfigPanel.tsx:411` getConfigFields() switch 에 SUB_WORKFLOW case 없음(설정 UI 부재) ③`components/workflow/WorkflowNode.tsx:4` TYPE_STYLES 에 sub_workflow 스타일 없음 ④`utils/flowToWorkflow.ts:5` TYPE_MAP 에 sub_workflow→SUB_WORKFLOW 매핑 없음. **마감 작업(FE only)**: (1) PALETTE_ITEMS 에 `{type:"sub_workflow", label:"서브 워크플로우", icon, color}` 추가 (2) ConfigPanel 에 SUB_WORKFLOW case — `workflow_id`(플랫폼 공용 워크플로우 드롭다운, ID 비노출·name 표시 — feedback_id_display 준수) + `input`(변수치환 JSON) 필드 (3) TYPE_STYLES 에 sub_workflow + SUB_WORKFLOW 스타일 (4) TYPE_MAP 매핑 (5) `types/workflow.ts` StepType union 에 sub_workflow 명시. **데이터원**: 플랫폼 공용 워크플로우 목록 = `GET /api/v1/platform/workflows`(또는 기존 platform workflows 조회 API 확인 후 사용). **BE 무변경 / 마이그레이션 없음**. **범위 경계**: 부를 수 있는 대상은 현행대로 플랫폼 공용 워크플로우(`platform_workflows`)만 — 테넌트 임의 워크플로우 호출은 본 CR 제외. **자식 run 트리 가시화(실행이력에서 서브워크플로우가 흡수되지 않고 트리로 보이게)는 본 CR 제외 → 기존 CR-065 에 위임**. 원본=`docs/origins/원본_요구사항_CR097_SubWorkflowFE노출_20260605.md`. **구현 완료(2026-06-05)**: FE 5파일 수정 — NodePalette(sub_workflow 팔레트 추가) / WorkflowNode TYPE_STYLES(sub_workflow+SUB_WORKFLOW) / flowToWorkflow TYPE_MAP(sub_workflow→SUB_WORKFLOW) / types/workflow.ts StepType union / ConfigPanel(usePlatformWorkflows hook 으로 workflow_id 드롭다운 name 표시·ID 비노출 + input JSON, JSON_CONFIG_KEYS 에 input 기존 포함 → handleSave 자동 파싱). 데이터원=기존 `usePlatformWorkflows`(GET /api/v1/platform/workflows). BE 무변경. **추가 보강**: SubWorkflowStepExecutor 단위 테스트 0→10개 신설(supports/workflow_id 누락·공백/미존재/비활성/빈 steps/input 변수치환/위상정렬 순차실행/input 미지정/executor 미존재) 전부 PASS, FE tsc 통과 | 변경 | Low | (미정) | ✅ 구현 |
| CR-098 | Claude CLI 어댑터 FE 노출 + 운영 Runner docker 상주 — BE `ClaudeCliAdapter`(CR-071)는 정식 구현됐으나 연결 추가/수정 화면 LLM 어댑터 선택지에서 누락. **(1) FE Connections.tsx**: ADAPTERS.llm 에 "Claude CLI" 추가 + 선택 시 API Key 숨김(OAuth 기반) + CLI 전용 필드(tool_mode 셀렉트 AIMBASE/NATIVE/HYBRID, config_dir, runner_api_key, system_prompt_override) 노출 + handleSave/openEditModal config 키 매핑(BE 키명 일치) + 모델 placeholder. **(2) BE ConnectionAdapterFactory.normalizeAdapterType**: 공백형 "claude cli"/"anthropic cli" 매칭 추가 — FE 표시명 "Claude CLI"(공백)가 `contains("claude")` 로 일반 anthropic 어댑터에 오분류되는 함정 차단. **(3) 피처 플래그** `llm.anthropic-cli.enabled-tenants` flowguard_dev→`*` (BIZ-099, 전체 허용). **(4) 런타임 설정 화면 LLM 카테고리 편집 가능화**: PlatformSettingsService.CATEGORIES + FE PlatformSettings.CATEGORY_LABELS 에 `llm` 추가(조회 카테고리는 하드코딩, 수정 경로는 카테고리 무관). 테넌트 화이트리스트 전용 입력 — ID 직접 입력 대신 테넌트 멀티셀렉트(name 표시/id 저장, feedback_id_display 준수) + 전체허용(*) 토글, 네이티브 체크박스→프로젝트 UI Checkbox 교체. **(5) 운영 Runner docker 상주**: aimbase-agent(같은 jar 에 SERVLET=Runner HTTP /v1/chat + --mcp-stdio=Tool agent MCP 두 역할, BE platform-core 엔 RunnerController 없어 별도 프로세스 필수)를 59번 운영 서버 docker-compose 서비스로 기본 상주. 같은 compose 네트워크라 TURN 불필요(BE→Runner localhost). claude-accounts/local-agent-1 OAuth 계정 공유(실측 유효). aimbase-agent Dockerfile 신규(claude CLI 설치) + docker-compose.prod.yml agent 서비스 + deploy.sh agent 타겟. anthropic-cli connection 신규 생성(config_dir/runner_api_key). 원본=`docs/origins/원본_요구사항_CR098_ClaudeCLI어댑터FE노출+운영Runner상주_20260605.md`. **Non-Goals**: Gemini/기타 프로바이더 항목 추가(기존 OpenAI Compatible 로 수동, 사용자 결정), 로컬 SDK 도구(file/bash) chat 경로 기본 노출(AIMBASE=aimbase MCP / NATIVE=CLI 내장), TURN 기반 사용자 PC agent. **실측 정정 2건**: (a) SecurityConfig `/api/v1/**` .authenticated() 가 agent 자가등록(`/api/v1/agents/register,*/heartbeat,DELETE`)도 막아 403 → permitAll 추가(토큰 없는 부트스트랩, 테넌트 격리는 TenantResolver X-Tenant-Id 가 보장). (b) AgentLifecycle 이 runnerEndpoint 를 TURN-TCP 활성 경로에만 metadata 등록 → TURN 비활성+같은 네트워크 경로가 비어 runner_capability=false 로 라우팅 실패. **보강**: AgentProperties.runnerEndpoint + AgentLifecycle.setExplicitRunnerEndpoint + start() 에서 !turnEnabled && explicitRunnerEndpoint 시 metadata.runnerEndpoint 등록. **운영 배포+e2e PASS(2026-06-05)**: docker-compose aimbase-agent 서비스 기동(claude CLI 2.1.143 내장, claude-accounts 볼륨 공유) → bidding_system 에 ACTIVE 등록 runner_capability=t runner_endpoint=http://aimbase-agent:8290 확인 → Runner /v1/chat 직접 호출 e2e: local-agent-1 OAuth 계정으로 Claude CLI spawn → "AIMBASE CLI E2E OK" 정상 응답(input 10/output 64 tokens, finish=END). anthropic-cli connection(cli-runner-bidding-001, config_dir/runner_api_key/tool_mode=AIMBASE) 생성 | 신규 | High | v8.17.0 | ✅ 운영 라이브 |
| CR-099 | CLI 어댑터 경로 멀티모달(PDF/이미지) 전달 — API 경로(AnthropicAdapter)는 document/image block 으로 PDF/이미지를 LLM 비전에 전달하나, CLI 경로(ClaudeCliAdapter→Runner→claude CLI)는 toRawMessages 가 content 를 텍스트로 평탄화하며 Document/Image 블록을 버려 멀티모달 불가였음. **실측 확정(openclaude=claude CLI 동등코드 + 운영 직접 호출)**: claude CLI 2.1.143 stream-json input 이 Anthropic content block 배열을 수용 — `{type:"user",message:{role:"user",content:[{type:"text"},{type:"document",source:{type:"base64",media_type:"application/pdf",data}}]}}`. 우리는 base64 **전달만** 하고 비전 읽기는 CLI/LLM 이 함(사용자 정정: 비전화≠데이터 사전정제). **구현 3곳**: (1) ClaudeCliRunnerClient.toRawMessages — Document/Image 있으면 content 를 Anthropic content block 배열로 보존(toAnthropicBlock), 없으면 텍스트 String 하위호환 (2) RunnerService.toUnified — content 가 블록 배열이면 ContentBlock(Text/Image/Document) 복원(toContentBlock), 문자열이면 텍스트 (3) ClaudeCliWorker — writeUserContentBlocks 신설, 멀티모달 USER 메시지를 stream-json content 배열로 stdin 전송(text/document/image, base64 source 만, systemPrefix 는 첫 text 블록 prepend). URL source·기타 블록 미지원(생략). tool_mode 무관(메시지 입력 채널). **운영 배포(agent+be)+e2e PASS(2026-06-05)**: 유효 PDF(SECRET CODE: PURPLE-7392) → Runner /v1/chat document 블록 → RunnerService 복원 → Worker stdin → claude CLI 비전 → "PURPLE-7392" 완독(손PDF 는 PURP 만, 정상PDF 전체). **Non-Goals**: URL source(base64 만), 파일경로+Read 방식(base64 블록 채택), BE chat/completions 풀경로 토큰 e2e(Runner 직접 호출로 입증) | 신규 | Medium | v8.18.0 | ✅ 운영 라이브 |
| CR-100 | 로컬 PC 문서 찾아 분석 — 파싱 다리 (로컬 agent ↔ 서버 사이드카) — **배경**: "내 PC /Users/sykim/aaa 에서 PDF 찾아 분석해줘" 발화를 끝까지 추적. **라우팅**(user_ref 매핑, CR-075 와 같은 매핑)✅ + **찾기**(로컬 agent SdkToolKit Glob/Grep/FileRead, 서버→agent MCP CR-072/074)✅ 는 있으나, **파싱**(PDF/오피스→텍스트, unstructured) 다리가 ❌ 빈 구멍. **실측 확정(2026-06-06)**: 로컬 agent(aimbase-agent + tool-sdk-core 14개)에 파싱도구·MCPRagClient·byte 업로드 경로 전무 — ParseDocumentTool 은 platform-core(서버BE)에만 존재. agent 가 로컬 PDF 를 byte 로 읽기까지만 되고 서버 사이드카 파싱으로 보낼 다리 없음. DocumentSectionReadTool 은 Markdown heading/line range 읽기일 뿐 파싱 아님. **왜 기존엔 문제 안 됐나**: Runner(Claude CLI)+도구 한 PC 동거 시 CLI 와 파일이 같은 PC라 "로컬/서버"가 문제 안 됨. Runner(서버)/로컬 agent(도구) 분리하며 "파일은 로컬, LLM/파싱은 서버" 간극 노출. **선행 완료(이번 세션, CR 무발번 — 사용자 '작은 수정' 결정)**: parse_document file_path 입력 추가(서버사이드 base64 왕복 제거) — parser.py(file_path 분기 + _validate_local_path 화이트리스트 + _parse_from_path/_elements_to_result/_resolve_partition_fn) + server.py(MCP 노출) + MCPRagClient.parseDocumentByPath + ParseDocumentTool(비-PDF path 패스, PDF 비전 유지) + compose(rag-pipeline workspace 마운트 + PARSE_ALLOWED_ROOTS). 운영 라이브+e2e PASS(TXT/DOCX/거부). 이 file_path 는 서버사이드용, 로컬 시나리오는 base64 업로드 경로. **결정사항**: 사이드카 로컬 설치 폐기(실제 사용자 Docker 없음, 파싱은 서버 사이드카), 로컬엔 가벼운 agent(Java)만, 패키징도 agent만(기존 jpackage 재사용). **다음 세션 설계 대상**: (1) 파싱 다리 — 로컬 agent 가 찾은 파일 byte → 서버 ParseDocumentTool/사이드카로 base64 업로드. 갈래: 로컬 agent 에 '파싱요청' 도구 추가 vs 서버 LLM 이 agent FileRead 로 byte 받아 서버 파싱(통신 방향 실측 후 결정) (2) agent 로컬 application.yml(TURN off/Runner off/workspace) (3) agent-only 인스톨러. 원본=`docs/origins/원본_요구사항_CR100_로컬문서파싱다리_20260606.md`. **구현 완료(2026-06-08, 갈래 1-a)**: 실측으로 사이드카(Python `parser.py:82-136` file_content base64)+`MCPRagClient.parseDocument(base64)` 가 이미 base64 입력을 받음을 확인 → **Python/Java RAG 클라이언트 무수정**, Java 도구 2개만 수정. (1) `FileReadTool` `as_base64` 옵션 신설 — 바이너리(PDF/DOCX)도 base64 반환(일반 모드는 메타만), 10MB 가드(stdio/relay 부담). (2) `ParseDocumentTool` `content`(base64) 입력 신설 — url/file_path/content 3종 택1 분기, PDF면 비전(BE 디코드→document/image 블록 주입) 그 외 사이드카 텍스트 추출, 50MB 가드+base64 유효성 검증. **완성 흐름**: CLI→`builtin_file_read(as_base64=true)`(로컬 byte)→`parse_document(content=base64)`(서버 MCP, CLI-level 기존 노출)→`MCPRagClient.parseDocument`→사이드카 `parse_document(file_content)`→unstructured. **도중 수정**: 선행 작업(file_path→`parseDocumentByPath` 미커밋)에 테스트 mock 미갱신으로 깨져있던 `execute_filePathReadsBytes` 정정. **테스트**: 신규 `FileReadToolTest` 4 + `ParseDocumentToolTest` content 4 추가, tool 패키지 회귀 PASS. 남은: agent 로컬 yml/인스톨러(패키징, 별개) | 신규 | tool-sdk-core/platform-core | 4파일 | ✅ 구현+테스트 완료, 운영 배포 진행 |
| CR-102 | 워크플로우 실행 본문 전문 적재 + 한눈에 보는 UI — **배경**: CR-090(workflow_run_events 얇은 메타) 운영 라이브 후, "흐름은 시간순으로 보이는데 LLM 이 무엇을 받아 무엇을 답했나" / "도구 input/output 이 다음 단계에 제대로 쓰였나" 정독 불가. 메타만으로는 **품질 분석/리그레션 추적/소비앱 디버깅**이 어려움 (payload preview ≤100자, output_size 만 보임). **세션 사이 사용자 선반영(미커밋)**: `WorkflowRunEventEntity` 에 `prompt_text/response_text/input_json/output_text` 컬럼 4종 + `WorkflowRunEventRecorder` 에 본문 전문 받는 오버로드(`stepEnd(...,outputBody)` / `toolUse(...,input jsonb)` / `toolResult(...,outputBody)` / `llmResponse(...,promptBody,responseBody)`) 추가됨 — 코드 주석은 "CR-099" 였으나 changelog CR-099(CLI 멀티모달)와 번호 충돌하여 **CR-102 로 정식 발번**. **남은 작업**: (1) V65 tenant 마이그레이션 — `workflow_run_events` ALTER TABLE 로 4개 컬럼 추가(prompt_text/response_text TEXT, input_json JSONB, output_text TEXT) (2) Hook 호출부 갱신 — `WorkflowEngine.doExecuteAsync/executeCyclic` 의 stepEnd 호출에 result 본문 전달, `ToolCallStepExecutor.execute` 의 toolUse/toolResult 에 input map/output 전달, `LlmCallStepExecutor.execute` 의 LLM_RESPONSE 발행 시 prompt(system+user 결합)+response textContent 전달 (3) 코드 주석 정정 — `CR-099` → `CR-102`. **UI 가시화(범위 결정 필요)**: 별도 메뉴 vs 기존 `WorkflowDetail.tsx` 탭 추가. 시간순 한 줄 흐름(Claude Code 스타일) + 이벤트 클릭 시 본문 패널(prompt/response/input/output) 펼치기. **얇은-두꺼운 결합 원칙**: 흐름 재구성은 메타 컬럼(payload), 정독은 본문 컬럼 — 같은 row 에 공존. 본문 컬럼 nullable, 기존 데이터(메타만) 하위호환. **Non-Goals**: 본문 압축/외부 저장(tool_result_storage 와는 별개 — 본 CR 은 인라인 적재), 본문 절단(절단 없는 원문, 추후 운영 시 디스크 부담 측정 후 보완), 로그 익스포트(JSON 다운로드 등 별도). **구현 완료(2026-06-12)**: 실측 결과 선반영분이 발번 메모보다 진척 — V66 마이그레이션(`V66__cr102_workflow_run_event_bodies.sql`, V65 는 CR-093 이 선점)·Recorder 오버로드·Hook 3곳(WorkflowEngine stepEnd DAG/cyclic + ToolCallStepExecutor 성공/에러 + LlmCallStepExecutor Phase1/2 `[SYSTEM]+[PROMPT]` 합성)·`?include_body=true` 까지 이미 작업트리에 존재 → 이번 세션은 마감 작업. (1) CR-099→CR-102 표기 정정(주석 11곳 + V66 파일명 rename) (2) **신규 API 3종** — `GET /workflows/runs`(횡단 run 목록, workflow_id/status 필터 + 페이지네이션, `WorkflowRunRepository.searchRuns`) + `GET /workflows/runs/{runId}`(run 단건) + `GET /workflows/runs/{runId}/events/{eventId}`(이벤트 단건 본문 — 타임라인은 메타로 가볍게, 행 펼침 시에만 본문 fetch. include_body 일괄은 수 MB 위험이라 화면은 단건 패턴), 이벤트 직렬화 `toEventMap` 공통화 (3) **FE "실행 내역" 신설**(사용자 결정: 특정 워크플로우에 얽매이지 않는 전체 횡단 뷰) — 사이드바 메뉴 + `WorkflowRuns.tsx`(워크플로우/상태 필터 + 페이지네이션) + `WorkflowRunDetail.tsx`(run 메타 카드 + 이벤트 타임라인 6종 시간순 + 행 클릭 본문 전문 펼침 prompt/response/input/output, `useWorkflowRunEvent` enabled-on-expand + staleTime Infinity) + 라우트 `/workflow-runs(/:runId)` + AppShell 헤더 (4) **용량 정책(사용자 결정)**: 무조건 적재, TTL 후속 CR. **테스트**: Recorder CR-102 오버로드 5 신규(전문 무절단/하위호환 null) → 14 PASS, Controller 신규 4(단건 본문/타 run 404/횡단 필터 위임/run 단건 404) → 8 PASS, workflow.* 회귀 30클래스 무실패, FE tsc PASS. **가이드**: API v3.8.0 § 17-10 + Ops v3.5.0 § 3-5 실행 내역 화면. **운영 배포+e2e(2026-06-12)**: 구 cr099 파일 삭제 후 BE+FE 배포. V66 은 선반영 세션에서 이미 5테넌트 적용돼 있었고 `TenantMigrationRunner.repair()`(CR-066) 가 cr099→cr102 파일명/체크섬 변경을 히스토리에 자동 정렬(전 테넌트 description=cr102, cols=4 확인). e2e: bidding_system 임시 워크플로우(LLM_CALL 1스텝, haiku) 실행 → prompt_text `[SYSTEM]+[PROMPT]` 전문 + response_text + STEP_END output_text 적재 + 횡단 목록/단건 API 200 + 타 run 경계 404 + 타임라인 메타 응답엔 본문 미포함(가볍게) 전부 확인 후 임시 데이터 정리. 커밋 d3c73a7 (origin/dev). **2차 — 내부 도구 루프 가시화(2026-06-12)**: 1차 라이브 후 사용자 지적 "모든 액티비티(LLM 이 툴 호출한 것까지) 전부 보이게" + "API/CLI 단일 인터페이스이니 이미 구현돼 있을 것" → 실측: CLI Worker 가 stream-json tool_use 를 파싱·관찰까지 구현(`[CLI-OBS]` 로그)하나 LLMResponse 에 안 실어 한 구간만 끊김(사용자 판단 절반 적중). 3갈래 구현 — **(①)** 구조화 출력(response_schema) 본문 폴백: textContent 빈 응답이면 structured_data JSON 을 response_text/output_text 에 적재(스크린샷 "0 chars" 원인 해소, LlmCallStepExecutor+WorkflowEngine.resultBody 2곳) **(②)** AGENT_CALL 서브에이전트 BE 도구 루프 가시화: workflowRunId/stepId/subagentRunId 를 `AgentCallStepExecutor→SubagentRequest→ChatRequest→OrchestratorEngine→ToolContext`(레코드 3개 필드 추가, 호환 생성자) 로 전파 + `ToolCallHandler` 에 eventRecorder 훅 — 회차별 LLM_RESPONSE(응답만, prompt 는 누적 중복이라 미적재 — 사용자 결정) + executeAndRecord TOOL_USE(input 전문)/recordLineage 인접 TOOL_RESULT(output 전문), subagent_run_id 완전 연결(사용자 결정: ToolContext 필드 추가) **(③)** CLI 내부 루프 관찰 운반: `LLMResponse.observedToolEvents` 신설(관찰 전용 — toolCalls 재사용 시 외부 루프 재진입 충돌, CR-050 결정 보존) + Worker tool_use(assistant)↔tool_result(user 이벤트) tool_use_id 페어링(duration 근사) + RunnerController/RunnerChatResponse/ClaudeCliRunnerClient HTTP 직렬화 + Recorder.observedTools 일괄 적재(LLM_CALL 은 LlmCallStepExecutor, AGENT_CALL 은 ToolCallHandler 에서). **테스트**: 신규 ToolCallHandlerCr102Test 3(훅/무적재/관찰적재) + Recorder observedTools 1 → 회귀 platform-core tool/workflow/agent/orchestrator 54클래스 + cli-runner 4 + aimbase-agent 1 전부 무실패. **한계**: 스트리밍 도구 루프(executeLoopStream)는 LLM_RESPONSE 훅 미적용(서브에이전트는 비스트리밍이라 공백 없음), CLI 관찰 운반은 비스트리밍 /v1/chat 경로만, **LLM_CALL/AGENT_CALL 의 CLI 연결은 워크플로우 경로 라우팅 미지원**(X-Aimbase-Agent-Id/user_ref 가 HTTP 컨텍스트 기반 — `cli_routing_missing`, CR-075 가 chat 경로용인 기존 제약 — 워크플로우 CLI 라우팅은 후속 CR 후보). **2차 운영 배포+e2e(2026-06-13, BE+agent 재배포)**: ① translate-opportunity-title 재실행 → response_text 에 structured_data JSON + STEP_END 폴백 확인 ② AGENT_CALL(haiku) 임시 워크플로우 → 회차별 LLM_RESPONSE(iter 0/1) + TOOL_USE/TOOL_RESULT(에이전트가 run_python 자율 선택, input_json/output_text 전문, subagent_run_id 연결) 전부 적재 ③ 상주 Runner /v1/chat 직접 호출 → CLI 내부 bash 실패→calculate 성공 관찰이 observed_tool_events 로 운반 확인. **e2e 가 또 운영 버그 발견**: TOOL_USE insert 가 CR-090 이래 전멸(운영 전 역사 0행 vs TOOL_RESULT 78행) — payload 의 `Set`(input.keySet()) 이 Hypersistence jsonb 깊은복사에서 "byte array cannot be transformed to Json" 으로 깨짐 → List 변환 핫픽스 + estimateResultSize "0 chars" 보정. 커밋 d9b36fe (CR-098/099/065 미커밋 헌크는 분리 보존) | 신규 | High | (미정) | ✅ 2차 운영 라이브 + e2e PASS (d9b36fe) |
| CR-101 | CLI(MCP) 경로 PDF 비전 — 도구 결과 멀티모달 운반 — **배경**: CR-100 어댑터 풀경로 운영 e2e(2026-06-12)에서 발견. 비-PDF(DOCX)는 자율 도구 선택까지 PASS(자연어만으로 CLI 가 `builtin_file_read(as_base64)`→`parse_document(content)` 체인 선택, 마커 회수)했으나 **PDF 케이스 FAIL** — CLI 가 "no separate message visible" 응답. **원인(코드 실측)**: `parse_document` 의 PDF 비전 결과는 쪽지+소포 구조 — `ParseDocumentTool.buildVisionResult`(ParseDocumentTool.java:227) 가 `ToolResult` 에 `output`(`{"mode":"inline_pdf",...}` 쪽지) + `newMessages`(PDF base64 document 블록 = 소포) 동봉. **API 경로**는 도구 루프가 ToolResult 객체를 받아 `ToolCallHandler`(ToolCallHandler.java:866,972) 가 newMessages 를 user 메시지로 주입 → 정상. **CLI 경로**는 `ServerMcpToolDispatcher.dispatch`(ServerMcpToolDispatcher.java:96-116) 가 `tool.execute()` **String 반환만** `McpSchema.CallToolResult` 로 직렬화 — newMessages 운반 채널 부재로 dispatch 단계에서 소포 유실. 루프 주체 문제가 아니라 **전송 채널(결과 직렬화) 문제**. CR-095(비전 메커니즘)·CR-099(유저 메시지 멀티모달)는 각자 범위에서 정상 — "CR-095 메커니즘 × CR-072 채널" 통합 갭. **해소안 2갈래**: (1) 정공 — dispatcher 가 newMessages 를 MCP tool result 의 멀티모달 content 블록(image/document)으로 변환. 선행 실측 필수: claude CLI 가 tool result 내 document/image 블록을 실제 수용하는지(MCP 표준은 image content 지원, document 는 비표준 가능성) (2) 폴백 — CLI 수용 불가 시 MCP 채널 한정으로 PDF 도 사이드카 텍스트추출(+스캔본 OCR, CR-092 자산 재사용)로 글자 반환. **검증 기준**: CR-100 어댑터 풀경로 e2e PDF 케이스(마커 PDF→verbatim 회수) PASS. **영향 범위**: ServerMcpToolDispatcher(+필요시 ParseDocumentTool MCP 컨텍스트 분기), 마이그레이션 없음. 원본=`docs/origins/원본_요구사항_CR101_CLI경로_PDF비전_도구결과_멀티모달운반_20260612.md`. **구현(2026-06-12)**: ① 선행 실측 — 미니 MCP stdio 서버(마커 PNG/PDF를 tool result 에 실어 반환)로 claude CLI 직접 검증. **image 블록은 인라인으로 모델 비전 전달**(2.1.109 로컬 + 2.1.143 운영 컨테이너 둘 다 마커 회수). **PDF blob(EmbeddedResource)은 2.1.143 이 인라인하지 않고 파일 저장 + 텍스트 포인터로 치환** — 프로브에선 CLI 가 native Read(비전)로 저장 파일을 읽어 회수했으나, 운영 Runner 는 `--tools ""`(native 도구 잠금)라 저장 파일을 읽을 수 없음(1차 운영 e2e 실측: dispatcher 블록 운반은 정상 도달, CLI 가 포인터만 보고 우회 시도하다 turn timeout). ② 확정 구현 — `ServerMcpToolDispatcher.dispatch` 가 `EnhancedToolExecutor` 면 String bridge 대신 ToolResult 직접 수신, 텍스트는 기존대로 `ToolResultRenderer.render`+truncate, `newMessages` 는 MCP content 변환 동봉: image→ImageContent, **document(PDF)→`PdfVisionResolver.resolve(bytes,false,true)` 페이지 이미지화→ImageContent 배열**(안내 TextContent 동반, 렌더 실패 시 EmbeddedResource blob 폴백 — NATIVE/HYBRID tool-mode 용), 비-PDF document→EmbeddedResource(`aimbase://tool-result/` 가상 URI), text→TextContent. base64 블록은 truncate 제외. ParseDocumentTool inline_pdf note 채널 중립화. **테스트**: ServerMcpToolDispatcherTest 신규 4(PDF 페이지 이미지화/렌더실패 폴백/단일 텍스트 유지/Enhanced 실패 훅) + mcp/tool 회귀 PASS. **운영 e2e PASS(2026-06-12)**: FlateDecode 압축 마커 PDF(raw 바이트에 마커 부재 — 1차 시도에서 무압축 PDF 를 CLI 가 raw 읽기로 우회 회수한 교란 발견·차단) → 어댑터 풀경로(chat/completions→Runner→CLI→builtin_file_read(as_base64)→parse_document(content)) → tool result 에 page image(jpeg 30KB) 도착(세션 jsonl 실측) → 마커 SAFFRON-3318-CR101 verbatim 회수. 관찰된 별건: agent self-heartbeat 400(STALE 전락, CR-072 후속 기지), analyze_image JDBC 예외 | 신규 | Medium | (미정) | ✅ 운영 라이브 + e2e PASS |
| CR-105 | 워크플로우 실행 중지 API (협조적) — **배경**: 소비앱에서 "워크플로우를 실행시키고, 중지시키고 싶다"는 요구. **실측(2026-06-14)**: 실행 API(`POST /workflows/{id}/run`)·승인(`/runs/{runId}/approve`)·조회는 있으나 **중지 API 부재** — `WorkflowController` 에 cancel/stop/abort 매핑 0건. `WorkflowRun` enum 에 `CANCELLED` 값은 정의돼 있고 조회 필터(`status=cancelled`)도 있으나 **그 상태로 전이시키는 코드가 워크플로우 패키지 전무**(빈 껍데기). 중지 API 가 있는 곳은 워크플로우가 아닌 `chat/{sessionId}/abort`(CR-046)·`agents/{runId}/cancel`(서브에이전트) 둘뿐. **실행 구조**: `WorkflowEngine.execute` 가 Virtual Thread fire-and-forget(runId→Thread 핸들 미보관)이라 외부 강제 interrupt 불가. **사용자 결정**: 협조적 중지(방식 A, 스텝 경계에서만 끊어 DB/CLI 워커 일관성 유지) + 바로 구현(CR 사후 발번). **구현(2026-06-14)**: (1) `WorkflowEngine` 에 `ConcurrentHashMap.newKeySet()` 중지 표식 + `cancelRun(UUID)` 공개 진입점 — running 은 표식만(백그라운드 루프 위임) / pending_approval 은 백그라운드 스레드 없으므로 즉시 cancelled 전이 + 대기 승인 엔티티 cancelled 정리 / terminal 은 무변경 멱등 / 미존재 IllegalArgumentException. (2) DAG 루프(`doExecuteAsync` step 순회) + cyclic 루프(`executeCyclic` worklist poll) 양쪽 스텝 경계에 `isCancelRequested` 체크포인트 → 감지 시 `finishCancelled`(stepResults 보존 + status=cancelled 저장 + `runCompleted("cancelled")` 이벤트 + 메트릭). (3) VT finally 3곳(execute/executePlatform/resume)에 `clearCancel`(표식 누수 방지). (4) `WorkflowController` `POST /workflows/runs/{runId}/cancel`(404 on 미존재). **한계**: 협조적이라 진행 중 한 스텝(긴 LLM 호출 등)은 끝까지 수행 후 멈춤(즉시성 없음). 메모리 플래그라 멀티노드 시 running 은 인스턴스 로컬, pending_approval 은 DB 기반이라 노드 무관. **테스트**: 신규 `WorkflowEngineCancelTest` 9 PASS(running 표식만/pending_approval 즉시중지+승인정리/terminal 3종 멱등/미존재 예외/requestCancel 멱등) + workflow.*·WorkflowController.* 회귀 GREEN + platform-core compileJava PASS. **마이그레이션 없음**(CANCELLED enum 기존 존재). 원본=`docs/origins/원본_요구사항_CR105_워크플로우_실행중지_20260614.md`. **재기동/배포 보류**(사용자 지시) | 신규 | Medium | v3.10.0 | ⏸️ 구현+테스트 완료, 배포·재기동 보류 |
| CR-104 | CLI 어댑터 도구 노출 목록을 API 경로와 동일화 — **결함**: 워크플로우를 CLI 커넥터로 돌릴 때 CLI 가 받는 도구 목록 ≠ API 커넥터일 때. 같은 스텝이 API 면 동작, CLI 면 `No such tool`. **실측(2026-06-14)**: 도구 흐름은 어댑터 무관 동일(`OrchestratorEngine.executeLoop → request.tools() → adapter.chat`). API 어댑터는 `transformToolDefs` 가 tools 파라미터로 변환해 전달, **CLI 어댑터는 `ClaudeCliAdapter.transformToolDefs()` 가 항상 null** — 도구를 버리고 오직 `--mcp-config` 통로로만 받음. 두 목록 출처 불일치 = **A) API tools = `ToolCallHandler.getToolDefs(toolFilter)`(전체 builtin 48개 중 허용분)** vs **B) CLI MCP 노출 = `McpExposurePolicy` CLI 화이트리스트 28개** → 미분류 14개(bash/file_write/builtin_grep/file_read/glob/safe_edit/patch_apply/structured_search/document_section_read/path_info/workspace_snapshot, zip_extract, calculate, get_current_time)가 NONE 폴백으로 CLI 에 안 보임. **핵심 불변식(목표)**: aimbase 가 API tools 에 넣는 도구 목록 == CLI 에 MCP 로 노출하는 목록. **사용자 결정**: 노출 정책=**B안**(화이트리스트 유지 + 누락분 추가) / 범위=**정공 A 풀구현**(호출별 동적 mcpConfig·도구 전달) + 운영 env 보강 / 메커니즘=**①** endpoint 는 B 전체 노출 + CLI `--allowedTools` 로 스텝별 제한(endpoint 노출목록은 기동 시 고정=상한, 호출별로는 allowedTools 로 좁힘). **구현(2026-06-14)**: (Phase 1) `McpExposurePolicy.CLI_EXPOSED` 28→**42**(미분류 14개 추가, EXPLICITLY_NONE 6개=team_create/delete·enter/exit_plan_mode·verify_plan_execution·temp_cleanup 유지 → 42+6=48 전수 분류). (Phase 2 정공 A) `ClaudeCliRunnerClient.buildBody` 가 `request.tools()`(이미 어댑터까지 도달하나 버려지던 것) 도구명을 `allowed_tools` 로 전송 → `RunnerChatRequest.allowedTools`(DTO 신규 필드) → `RunnerController.chat/chatStream` → `RunnerService.chat/chatStream`(5인자 오버로드) → `runTurn`(allowedTools) → `ClaudeCliWorkerPool.getOrCreateMain`(6인자 오버로드) → `ClaudeCliWorker.setAllowedTools` → `buildCommand` 가 원본 도구명 → `mcp__aimbase-server__<tool>` prefix 변환 → `ClaudeCliCommandBuilder.allowedTools` → `--allowedTools`. Worker 는 **run 단위 spawn 시 고정**(재사용 정책상 스텝별 교체 불가 — 별도 CR). (Phase 3) `docker-compose.prod.yml` aimbase-agent: `AIMBASE_RUNNER_AIMBASE_MCP_JAR` 제거(local stdio MCP 중복 + prefix 깨짐 방지) + `AIMBASE_RUNNER_SERVER_MCP_BASE_URL=http://api:8080` / `SERVER_MCP_API_KEY` / `SERVER_MCP_AGENT_ID=cli-runner-bidding` 추가 → resolveMcpConfigJson 이 `aimbase-server` SSE 만 합성. `/mcp/**` 인증용 bidding_system 바인딩 평문 API key `plat-771…` 신규 생성(aimbase_master.api_keys, 평문 복원불가라 신규 필요). **테스트**: 신규 6 PASS(McpExposurePolicyTest 2 차집합/내부전용 + ClaudeCliCommandBuilderTest 2 allowedTools 플래그 + ClaudeCliWorkerTest 2 stub 프로세스로 prefix 변환 실검증) + RunnerControllerTest 회귀(service.chat 4→5인자 mock) 수정 + 전체 빌드 SUCCESSFUL + tool/mcp/workflow 패키지 회귀 PASS. **운영 배포+e2e(2026-06-14, BE+agent)**: BE 로그 `exposing 42 CLI-level tool(s)` + CLI-INIT `tools=[mcp__aimbase-server__... 42개]`(이전 `{"mcpServers":{}}` 0개) + `--allowedTools` 107회 = 정공 A 작동 + 도구 실호출 parse_document 25/file_write 8/bash 8/tool_search 3/builtin_workspace_snapshot 1 + **`No such tool` 0건** = 인계서 실패 증상 전부 해소. **★ 별개 이슈 노출(범위 밖 → CR-106)**: run 최종 failed 사유는 `No such tool` 이 아니라 **`turn timeout after 300s`**(`cli_runner_unreachable:AGENT_TIMEOUT`). 원인=다수 PDF 작업이 Worker turnTimeout 300s + HTTP timeout 300s 초과 + **AGENT_CALL retry 3회가 [SubagentRunner](backend) 가 매 호출 새 `subagent-<UUID>` runId 발급 → Worker 재사용 키 불일치 → 매번 새 spawn + 30KB 프롬프트 처음부터 → 진행 버리고 같은 일 3번 반복**. 도구 자체는 정상. **미커밋**(작업트리 CR-098/099/065 등 타 헌크 혼재 — 선별 커밋 필요) | 신규 | High | (미정) | ✅ 구현+배포+e2e PASS (도구 불변식 충족), 커밋 대기 |
| CR-106 | AGENT_CALL 장기작업 timeout + retry 멱등화 (Worker 세션 재사용) — **배경**: CR-104 e2e 중 발견. CLI 가 도구를 정상 호출하게 되자(이전엔 즉시 `No such tool` 실패) 비로소 "다수 PDF 적재 같은 긴 AGENT_CALL 이 300초를 넘긴다"는 다음 단계 문제가 드러남. **실측(2026-06-14, run 9a8704a8 / opportunity-analysis / build_workspace)**: 3겹 문제 — (1) **근본**: build_workspace 가 CLI 에게 첨부 PDF 다수를 parse_document→file_write 로 작업장 적재 지시 → 단일 turn 300초 초과(첫 turn 22:46:41~22:48:23 에 parse_document/file_write/bash 활발 호출 후 침묵→timeout). (2) **타임아웃 2곳 동시**: `ClaudeCliWorker.turnTimeout` 기본 **300s**(`ClaudeCliTimeoutException: turn timeout after 300s`) + `ClaudeCliRunnerClient` HTTP `.timeout(Duration.ofSeconds(300))`(`HttpTimeoutException: request timed out`) 거의 동시 발동. (3) **retry 가 멱등 아님**: `WorkflowEngine.executeWithRetry` 가 AGENT_CALL 3회 retry 하는데 매번 [SubagentRunner.java:113-114](backend/platform-core/src/main/java/com/platform/agent/SubagentRunner.java#L113) 가 **무조건 새 `runId = UUID.randomUUID()` + `childSessionId = subagent-<UUID>`** 발급 → CLI Runner `run_id`(=Worker 재사용 키) 가 매번 달라 `getOrCreateMain` 이 살아있는 Worker 못 찾고 새 spawn(운영 로그 3개 다른 `subagent-<UUID>` 확인) + CLI `--resume` 미사용이라 이전 작업장 맥락(이미 적재한 파일들) 모른 채 30KB 프롬프트부터 다시 → 같은 일 3번 반복, 세 번째 turn 은 5분간 도구 0건 후 timeout. **재사용/이어하기 인프라는 이미 존재**(getOrCreateMain runId 재사용 + ClaudeCliWorker `--resume <sessionId> --fork-session`) — 호출 측이 매번 새 ID 주는 게 미사용 원인. **방향 확정(2026-06-14 사용자 결정)**: **A(retry 멱등화/이어하기) + B(timeout 설정화)** 채택, **C(FOREACH 분할) 제외**(소비앱 워크플로우 영역). 이어하기 범위=**timeout 류 실패만**(그 외 새 세션 깨끗이 재시도), 적용 경로=**워크플로우 AGENT_CALL 한정**(메인 대화 서브에이전트 격리 유지). **구현(2026-06-14)**: (A) `SubagentRequest.resumeSessionId`(nullable) 신설 + [SubagentRunner.java:113](backend/platform-core/src/main/java/com/platform/agent/SubagentRunner.java#L113) 분기(있으면 childSessionId 로 사용, 없으면 기존 새 UUID) + `AgentCallStepExecutor.buildRequest(…, enableResume)` 가 직전 attempt 가 turn timeout 류일 때만 `deterministicSessionId(runId, stepId)`(=`subagent-`+`UUID.nameUUIDFromBytes(run:step)`)를 resumeSessionId 로 전달 → 같은 step retry 는 같은 CLI run_id → Pool Worker 재사용 + `--resume`. 단일 AGENT_CALL 한정(멀티는 enableResume=false, 같은 stepId 충돌 회피). (A-채널) `StepContext.previousAttemptFailure` + `withRetryFailure()` 신설 + `WorkflowEngine.executeWithRetry` 가 catch 에서 `attemptContext = context.withRetryFailure(e.getMessage())` 로 다음 attempt 에 직전 실패 주입. (B) `ClaudeCliRunnerClient` HTTP timeout 하드코딩 300s → `@Value platform.llm.anthropic-cli.http-timeout-seconds`(application.yml, ENV `ANTHROPIC_CLI_HTTP_TIMEOUT_SECONDS`, 기본 300) + `RunnerAutoConfiguration` Worker turnTimeout 하드코딩 300s → `RunnerProperties.turnTimeoutSeconds`(`aimbase.runner.turn-timeout-seconds`, 기본 300). step별 동적 turnTimeout 전파는 미채택(BE→Runner HTTP body 무변경, 양 모듈 걸친 작업이라 범위 초과 — 정적 설정화로 갈음). **테스트**: 신규 `AgentCallStepExecutorCr106Test` 6 PASS(첫시도 noResume / timeout→결정적 resume / 비timeout→noResume / 결정적키 안정·구분 / isTurnTimeoutFailure 변형) + 기존 AgentCallStepExecutorTest 7 + workflow/agent/adapter/cli-runner/aimbase-agent 회귀 전부 PASS, 전체 BUILD SUCCESSFUL. 설계서 `docs/CR106_설계_장기AGENT_CALL_retry_멱등화.md`. **빌드/배포·BIZ 번호 부여·커밋 대기** | 신규 | High | (미정) | ✅ 구현+단위테스트 완료, 빌드/배포 대기 |
| CR-109 | Claude CLI Worker 좀비 누수 해소 (turn timeout 시 Worker 정리 + BE cancel 신호) — turn timeout 시 claude CLI 프로세스가 종료되지 않고 누적(운영 12개 관측). 누수 2경로 정공 해소: **A(Runner 내부)** `RunnerService.runTurn` catch 가 timeout 예외(`ClaudeCliTimeoutException`) 시 worker.close() 미호출 → catch 에서 `workerPool.shutdownForRun(runId)` 호출(firstTurnDone 회수+모든 worker close → 재초기화/재시도 가능). **C(BE→Runner)** `ClaudeCliAdapter` 가 HTTP timeout 시 `runnerClient.cancel()` 미호출(메서드 정의됐으나 호출처 0건) → chat/chatStream catch 에서 `cancelIfTimeout()` 추가(`classifyRunnerFailure`=AGENT_TIMEOUT/TURN_BROKEN_PIPE 만 전송, AGENT_OFFLINE 은 Runner 에 닿지도 못해 제외). **C 보조** cancel 전용 10s timeout(`ClaudeCliRunnerClient.newJsonRequest` timeout override 오버로드 — chat 용 300s 와 분리). 부품(close/destroyForcibly·shutdownForRun·/v1/cancel·RunnerService.cancel)은 모두 정상 존재했고 timeout 실패경로에서 호출만 안 된 게 원인 — 신규개발 아닌 연결작업. **테스트**: 신규 `RunnerServiceTest` 3(timeout→shutdown / 재진입 / 정상→no-shutdown) + `ClaudeCliAdapterTest` 3(chat timeout→cancel / offline→no-cancel / stream timeout→cancel) PASS + cli-runner/aimbase-agent/기존 ClaudeCliAdapterTest 회귀 PASS. **운영 배포(2026-06-15, deploy.sh be+agent)**: agent jar 바이트코드에 shutdownForRun 호출 박힘 검증, 두 컨테이너 Up(healthy), 재기동으로 기존 좀비 12→0 리셋. 잔여=운영 e2e(긴 AGENT_CALL timeout 유발 후 `ps -e\|grep -c [c]laude` 누적 안 됨 확인). 번호: CR-108 은 observeConsumer(실시간 도구 관찰) 사용 중이라 좀비건은 CR-109. | 신규 | High | (운영 라이브) | ✅ 운영 배포 완료, 운영 e2e 대기 |
| CR-110 | CLI/API 도구 노출 목록 하드코딩 → 런타임 설정 단일 소스 외부화 — **배경**: 소비앱(bidding) AGENT_CALL(CLI 자율주행)에서 CLI 가 `parse_document` 를 ToolSearch 로 헛검색하는 화면을 추적하다 더 근본 문제 발견. 사용자 3질문이 같은 뿌리: (1) "노출 툴 리스트 왜 하드코딩?" — `McpExposurePolicy.CLI_EXPOSED = Set.of(43개)` 코드 박힘 → 추가/제거마다 빌드+배포. (2) "API/CLI 어댑터 동일 인터페이스가 정석인데 왜 다른가?" — 인터페이스(`LLMAdapter`)는 통일됐으나 **노출 목록 출처가 둘로 갈림**: API=`ToolRegistry.getToolDefs(toolFilter)`(McpExposurePolicy 안 봄) vs CLI=`McpExposurePolicy.resolve()==CLI`. CR-104 가 "두 목록 동일집합"을 주석 불변식으로만 강제 중. (3) "도구 목록을 설정으로 빼야" — 런타임 설정값이어야 정석. **실측 전제**: `getMcpExposedExecutors`=죽은 코드(호출 0건); `resolve()` 1순위(`ToolContractMeta.mcpExposureLevel` 자기선언)=실질 미사용(선언 도구 0개)→100% 하드코딩 의존; `parse_document` 사이드카 직접 호출(`MCPRagClient.parseDocument`, 첨부 자동파싱)=도구레지스트리 무관(무영향); `NAME_TO_LEVEL` static 필드라 클래스로드 시점 완성→설정 기반 전환 시 빈 미존재 함정→**static→빈 전환 강제**; API 8개 호출처 모두 `getToolDefs(toolFilter)` 단일 통과. **Phase 0(게이트)**: 전 활성 테넌트(bidding/flowguard/shopai/axopm 등) `workflows.steps::text LIKE '%parse_document%'` 조회 → **0건** 확인 후 진행. **사용자 결정**: parse_document CLI+API 양쪽 제거 / 단일소스화=메타선언+블랙리스트(정석) / **API까지 하나로 수렴**(Phase 분리 안 함) / parse_document=`@ConditionalOnProperty` 빈 비활성화. **구현(2026-06-15)**: (P1) `McpExposurePolicy` static 유틸→`@Component` 빈, `PlatformSettingsService` 주입, `Set.of` 삭제→`resolve()` 가 `getStringList("mcp.cli-exposed-tools", DEFAULT_FALLBACK)` 참조(메타 1순위 메커니즘 보존, 데이터 미충전). `ServerMcpConfig`/`ServerMcpToolDispatcher` 빈 주입+인스턴스 호출. `getMcpExposedExecutors` 삭제. (P2 API 수렴) `ToolRegistry.getToolDefs(filter)` 가 노출 정책 코드 참조→API 모델 목록==CLI 노출 집합(CR-104 불변식 코드 강제). **회귀 가드(구현 중 발견)**: 외부 MCP 도구(`MCPServerManager`/`RemoteToolDiscovery` 동적 register, 화이트리스트 없어 NONE)가 API 목록서 전멸하는 위험→`builtinNames` 집합으로 **builtin 만 정책 적용**, 외부 MCP 는 항상 통과. CR-068 환각 회귀 가드(정책 NONE 만 제외, 세션/권한 축소 금지). (P3) `ParseDocumentTool` `@ConditionalOnProperty(aimbase.parse-document.tool-enabled, matchIfMissing=false)` 기본 비활성화. **V66 master seed** `mcp.cli-exposed-tools`=42개(parse_document+내부전용 6개 제외), `DEFAULT_FALLBACK` 코드상수와 동일집합(fail-safe·환경 갈림 방지). **테스트**: `McpExposurePolicyTest` 재작성(목 주입+parse_document NONE 가드+blank→fallback+42개 고정) + 신규 `ToolRegistryExposureFilterTest`(builtin NONE 제외/외부MCP 통과/null filter) + `ServerMcpToolDispatcherTest` 5인자 수정. 단위+회귀(ToolCallHandler/SessionToolRegistry/ServerMcp/ContextAssembly) 전부 PASS. **운영 배포+검증(2026-06-15, deploy.sh be)**: Flyway V66 master 적용 성공 + global_config seed(597자, parse_document 미포함) + 기동 로그 `Server MCP endpoint exposing 42 CLI-level tool(s)`(parse_document 부재) + `ToolRegistry 48 builtin`(parse_document 부재=조건부 빈 작동) + impersonate→CLI 어댑터 chat 2회 워커 spawn 정상(cost_usd=0.0, parse_document dispatch 0건=CLI 미도달). 잔여=실 워크플로우 run(첨부 PDF HYBRID allowedTools 경로) e2e(코드+단위로 확정, 다음 워크플로우 실행 시 자연 확인). 커밋 8a67683. | 신규 | High | (운영 라이브) | ✅ 구현+배포+기동/chat e2e 완료, 워크플로우 run e2e 대기 |
| CR-111 | AGENT_CALL turn 30초 조기 절단 해소 (agent async timeout 상향 + BE stream 미완료 종료 감지) — **배경**: CR-110 검증 중 bidding opportunity-analysis 워크플로우(13MB/29p 이미지 PDF 첨부)의 extract_facts(AGENT_CALL)가 PDF 읽던 중 **31초에 끊겨** "~하겠습니다" 도입부만 남기고 종료 → COMPLETED 오판 → 다음 스텝(verify/structure)에 빈 입력 연쇄 실패("어설픔"). **근본원인(운영 로그 실측)**: aimbase-agent `/v1/chat/stream` 은 `StreamingResponseBody`(Spring MVC async)인데 `spring.mvc.async.request-timeout` 미설정 → 컨테이너 기본 **30초**에 `interrupted while awaiting result`/`AsyncRequestTimeoutException`. BE `timeoutMs`(120s)·turn timeout(300s)보다 훨씬 짧은 이 30초가 가장 먼저 끊는 진짜 병목이었다. BE 측은 stream 이 `result`(정상 종료) 이벤트 없이 끊겨도 그때까지 받은 부분 delta 로 응답 조립 → 예외 없이 COMPLETED 처리(finish_reason 없음). **수정 2지점**: (1) `aimbase-agent/application.yml` `spring.mvc.async.request-timeout=600000`(ENV `AIMBASE_AGENT_ASYNC_TIMEOUT_MS` override) — turn timeout(300s)+여유 포괄. (2) `ClaudeCliRunnerClient.chatStream` `sawResult` 플래그 — `result` 이벤트 없이 스트림 종료 시 `RuntimeException("...turn truncated — likely agent async timeout")` 승격. 메시지에 "timeout" 포함 → CR-106 `isTurnTimeoutFailure` 매칭 → 같은 세션 이어하기 retry. 부분 delta 를 COMPLETED 로 흘려보내 다음 스텝에 빈 결과 넘기던 것 차단. **전파**: chat() 예외 → SubagentRunner `future.get` catch → `SubagentResult.failed` → AgentCallStepExecutor → WorkflowEngine retry(최대 3회, CR-106 멱등 이어하기). **테스트**: ClaudeCli/Subagent/AgentCall/aimbase-agent 회귀 PASS. **운영 배포+e2e(2026-06-15, deploy.sh be+agent)**: 동일 13MB PDF 워크플로우 재실행(run dc02c628) → 이전 31초 절단이 **300초까지 생존** → timeout 시 FAILED→3차 이어하기 재시도 → **extract_facts→verify_and_gapcheck→structure_output→save 전 스텝 실행, run completed**(이전엔 extract 에서 끊겨 후속 미실행). 커밋 0265e20. **★남은 과제(별개, 후속)**: ① **A 효율** — 300초×3회 retry 로 완주는 하나 느림. 실측 결과 모델·claude cli 정상(클로드코드 37초/claude cli 71초로 같은 PDF 분석), 운영만 마지막 도구 호출 후 **4분 15초 침묵→timeout** 반복(원인 미확정 — 여러 대용량 PDF 이미지 컨텍스트 누적 ttft 의심, 미검증). timeout 상향은 증상 가리기라 부적절 — 한 turn 작업량(4 PDF 정독+11항목+FACTOR계층+근거부착+contentJson 거대 출력) 축소가 근본(소비앱 워크플로우 프롬프트/스텝 분할 영역). ② **B 값유실** — structure_output 이 `{{verify_and_gapcheck.output}}` 만 받는데 verify 출력이 검증 마크("✓정확")만 남기고 실제 값 누락 → "값을 모르겠다" 변환 실패 → save status=FAILED(run 은 completed). bidding 워크플로우 변수 전달 설계 문제(소비앱 영역). | 신규 | High | (운영 라이브) | ✅ 구현+배포+run e2e 완주, A 효율/B 값유실 후속 |
| CR-112 | CLI 스트림 단절을 성공으로 둔갑하는 4층 진범 해소 — **배경**: CR-111 후속 운영 추적에서 bidding extract_facts(AGENT_CALL)의 진짜 실패 메커니즘 확정. CLI 도구 타임라인(aimbase-agent 로그): 21:47:16 Read→Bash→ToolSearch→Read×4→21:48:00 Grep 이후 **3분 11초 공백**(다음 turn 스트리밍 응답 없음) → 21:51:19 STEP 종료(output=`socket connection was closed`). 운영 서버↔api.anthropic.com 긴 turn(sonnet-4-5 대용량 분석)에서 스트리밍 응답이 ~3분 끊기는데 turnTimeout(300초) 미달이라 안 잡힘. **핵심 버그**: CLI 가 socket closed 를 result 텍스트로 뱉으면 `ClaudeCliWorker.awaitResult` 가 exit_code 0 / COMPLETED 로 처리 → 다음 STEP 에 쓰레기 입력 → run 실패. **실측 확정(openclaude QueryEngine.ts 원본 대조)**: claude code stream-json `result` 이벤트는 `subtype`(success/error_max_turns/error_max_budget_usd/error_during_execution/error_max_structured_output_retries) + `is_error` boolean. 정상 success 는 `is_error:false`, **socket closed/API 에러는 subtype=success 라도 `is_error:true`(isApiError), 모든 error_* subtype 도 `is_error:true`** → **`is_error` 가 success/error 전 subtype 공통 단일 진실 소스**(subtype 파싱 불필요, 오탐 없음). 기존 `awaitResult` case "result"(549-586) 는 `is_error` 미검사 + result 텍스트를 finalText 로 받아 무조건 `FinishReason.END` 반환. `socket connection was closed`/`API Error:`/`is_error` 처리 BE 전체 0건(grep 확정). CR-111 `sawResult` 가드는 *result 이벤트가 아예 없을 때*만 동작 → CLI 가 에러를 `is_error:true` result 로 정상 발행하면 sawResult=true 로 통과(별개 경로). **수정**: `ClaudeCliWorker.awaitResult` case "result" 에서 `Boolean.TRUE.equals(json.get("is_error"))` 감지 시 `ClaudeCliException("CLI result reported is_error=true (subtype=...): ...")` 승격. **전파 체인(실측 검증)**: awaitResult throw → `RunnerService:125` catch(worker 정리+재throw) → `RunnerController:128` stream 람다 catch → NDJSON `{type:"error"}` → BE `ClaudeCliRunnerClient.handleStreamEvent:412` 재throw → `AgentCallStepExecutor:81`(FAILED/TIMEOUT→Exception 승격) → `WorkflowEngine.executeWithRetry:919`(retryMaxAttempts 재시도, CLI `--resume` 이어하기). 단발 `/v1/chat`(비스트림)도 같은 awaitResult 통과라 동시 보호. **테스트**: `ClaudeCliWorkerTest` +3(is_error+success subtype→예외 / is_error+error_during_execution→예외 / is_error:false→정상 반환 회귀) 전체 11 PASS + ClaudeCliAdapterTest/AgentCallStepExecutorTest 회귀 PASS. **운영 배포(2026-06-16, deploy.sh agent)**: aimbase-agent jar(cli-runner 의존 포함) 재빌드+컨테이너 재기동, Runner health UP(active_runs=0/max_workers=5), MCP 14 tools/STUN/Registry 정상 기동. 커밋 f67076d. **CR-111 과의 경계**: CR-111=result 없이 스트림 단절(sawResult), CR-112=result 가 is_error:true 로 발행되는 둔갑 — 두 경로 모두 차단. 잔여=긴 turn 유발 후 is_error 승격→retry 이어하기 운영 e2e. | 신규 | High | (운영 라이브) | ✅ 구현+배포+단위 e2e, 운영 e2e 대기 |
| CR-113 | 구조화 출력(response_schema) 단일 인터페이스 — CLI 입구 강제(JSON-only 지시) + 어댑터 출구 정규화(String→Map 객체화) — **배경**: 소비앱(bidding)이 LLM_CALL+response_schema 결과에서 ```json 펜스를 직접 벗기는 코드를 매번 복붙하던 문제 추적. **실측 진단(2단계)**: ①`LlmCallStepExecutor.extractStructuredData()`(586-591)는 `ContentBlock.Structured` 블록만 줍는데, **7개 어댑터 중 `Structured` 를 만드는 건 AnthropicAdapter 하나뿐**(tool_use `structured_output`→Structured 변환, 573-577). 나머지 6개(OpenAI/OpenAICompatible/Bedrock·Vertex 위임/Ollama/ClaudeCli)는 응답을 `ContentBlock.Text`(JSON String)로만 내놓아 extractStructuredData→null→`structured_data` 미기재. **핵심 개념 정리(사용자 토론)**: structured_data 는 "JSON→Map 변환"이 아니라 **"LLM 이 준 JSON String 을 객체화"**(같은 내용, .get(key) 가능한 형태). AnthropicAdapter 만 객체화하고 나머지는 String 그대로 흘려보낸 것. ②**더 근본 결함 발견(운영+단독 CLI 실측)**: CLI 는 Anthropic tool_choice / OpenAI json_schema strict / Ollama json_object 같은 **API 레벨 JSON 강제 장치가 전혀 없다**(CLI 어댑터/워커 responseSchema 처리 grep 0건). 운영 bidding subagent_runs 6건 전수 확인 → **structured_data 6/6 전부 null**, output 은 MD 표/한글 산문/영문/```json 펜스/`API Error: socket closed` 로 **형식이 완전히 흔들림**. 즉 CLI 는 펜스 JSON 조차 안 줄 때가 태반 → 출구 펜스제거만으론 해결 불가. **단독 CLI 명령 실측(claude 2.1.109, sonnet-4-5)**: "정리해줘"(형식 미지정)→MD 표 / `--append-system-prompt` 로 "이 schema 의 JSON only, no fence, no preamble" 강제→**순수 JSON**(펜스도 없음) / "HTML 로"→HTML. **즉 CLI 는 형식을 지시하면 그대로 따른다 — 못 지키는 게 아니라 안 시켰던 것**. **수정(입구 강제 + 출구 정규화, 2026-06-17)**: (A 출구) 신규 `StructuredOutputNormalizer.normalize(content, responseSchema)` — schema 있고 Structured 없으면 Text(JSON String)에서 펜스 제거(```언어태그…``` 정규식)+첫`{`~마지막`}` 추출→JSON 객체화→`ContentBlock.Structured` 부착. 이미 Structured 면 no-op, JSON 아니면 원본 유지. 텍스트 어댑터 4곳 응답 조립부에 1줄 호출(OpenAI/OpenAICompatible→Bedrock·Vertex/Ollama/ClaudeCliRunnerClient). (B 입구) `ClaudeCliRunnerClient.appendSchemaDirectiveToLastUser` — response_schema 있으면 **마지막 user 메시지 끝**에 "ONLY 1 valid JSON object, raw JSON only, no fence/preamble + schema JSON" 지시 덧붙임(멀티모달 배열이면 text 블록에). **system prompt 가 아니라 user 메시지에 붙인 이유**: `--system-prompt` 는 CLI 기본 프롬프트 완전 교체라 systemPromptOverride 가 null 인 커넥터(`conn.config.system_prompt_override` 선택필드, 대부분 미설정)에서 CLI 기본 동작(도구 가이드 등) 소실 위험 → user 메시지 덧붙이기가 안전. **YAML/key:value 폴백은 추가했다 제거**(실측상 Anthropic/OpenAI/Ollama 는 이미 JSON 강제 통일, 흔들리는 건 CLi 뿐 → "JSON 으로 통일"이 본질이지 "느슨한 형식 흡수"가 아니라는 사용자 결론). extractStructuredData/EvaluatorLoop 자체폴백은 미수정. 효과=CLI 도 JSON 으로 통일→객체화→structured_data 채워짐, response_schema 쓰는 모든 소비앱(WMS/OMS/MALL/bidding)이 모델 무관 수신, 펜스-벗기기 복붙 불필요. **이중 방어**: 입구(CLI JSON 강제)+출구(펜스 제거 안전망). **주의**: structured_data Map 계약상 최상위 객체만(배열 미지원). **테스트**: `StructuredOutputNormalizerTest` 8 PASS + `ClaudeCliSchemaDirectiveTest` 4 PASS(String/멀티모달 text블록/schema없음/user없음) + 회귀(ClaudeCliAdapterTest 18 / SubagentRunner 20) PASS. 컴파일 PASS. 미배포·미커밋. | 신규 | High | (미배포) | ✅ 구현+단위 12 PASS+회귀 PASS, 배포·커밋 대기 |
| CR-114 | 정상 완료(success) 경로 CLI worker 결정적 정리 — run 종료 시 좀비 누수 차단 — **배경**: CR-109(timeout 시 worker 정리) 후속 운영 추적에서 agent 컨테이너에 8시간 생존한 좀비 worker(0cb2ae03)의 정체 확정. **사용자 진단**: `cancelIfTimeout`(CR-109, ClaudeCliAdapter:100/121)은 timeout/실패 catch 경로에서만 cancel 송신, **정상 완료(예외 없이 return) 경로엔 worker 정리 호출 0건**. CLI 자율주행 AGENT_CALL 이 completed 로 끝나면 worker 가 아무도 안 닫혀 pool 에 영구 생존(firstTurnDone+pool 잔류, completed run 은 재호출 안 됨 → 영구 좀비). **CR-109 와의 경계(사용자 정리)**: CR-109=실패/timeout 분기의 catch→shutdownForRun(닫힌 CR, 커밋 d76ed57). CR-114=정상 완료 분기 — CR-109 가 손대지 않은 다른 경로. 증상(좀비)은 같으나 원인 경로 다름(timeout vs completed). **실측 확정(2026-06-18 소스 직접 확인)**: ①worker pool key=`runId`(=`request.sessionId()`=`childSessionId`), `ClaudeCliWorkerPool.runs` 맵 등록(ClaudeCliWorkerPool.java:107), 정상 정리 메서드는 `shutdownForRun(runId)` 1개(:257). ②`RunnerService.runTurn` 은 catch(예외)에서만 shutdownForRun(:114-137), 정상 완료 정리 0건+TTL/idle timeout 없음. ③WorkflowEngine finally 의 `shutdownCliWorkers(workflowRunId)` 는 **no-op**(WorkflowEngine.java:95-97, CR-071) 껍데기, 게다가 WorkflowEngine 의 runId=workflowRunId ≠ worker key=childSessionId(불일치)라 거기선 worker key 를 모름. ④`SubagentRunner.executeAgent` 는 orchestratorEngine.chat() **1회 호출 후 반환**(:335) — 한 AGENT_CALL=한 chat=한 worker, 멀티턴 재사용 없음(재사용은 timeout retry 시 deterministic childSessionId `--resume` 경로뿐, 정상완료 정리와 무관) → 정상완료 직후 childSessionId cancel 충돌 없음. ⑤cancel 부품 이미 존재: `ClaudeCliRunnerClient.cancel(endpoint,runId,runnerApiKey)`(:163)→RunnerService.cancel→shutdownForRun(:76-86)→POST /v1/cancel(RunnerController:140-153). **사용자 결정**: 정리 레이어=**SubagentRunner 스텝 단위 정리**(worker key=childSessionId 를 정확히 아는 유일한 지점). CR-109 와 동일 "부품 다 있고 호출만 누락" 패턴(연결 작업 1건). **구현(2026-06-18)**: 3파일. ①`LLMAdapter` default `cleanupSession(sessionId)` no-op 추가(worker pool 없는 어댑터는 자동 무시, 분기문 불필요). ②`ClaudeCliAdapter.cleanupSession` 오버라이드 — `resolveEndpoint()`+`runnerClient.cancel(endpoint,sessionId,runnerApiKey)`, CR-109 `cancelIfTimeout` 이 쓰던 cancel 신호를 정상완료 경로에서 공유(best-effort). ③`SubagentRunner` 에 `ConnectionAdapterFactory` 주입 + `executeAgent` completed 반환 직전 `cleanupCliWorker(req, childSessionId)` 호출. **안전장치 3겹**: (a) `resumeSessionId` 있으면 정리 skip(timeout retry `--resume` 이어하기 워커 보호) (b) `connectionId` null/blank 면 skip(modelRouter 라우팅=CLI 아님, worker pool 자체 없음 — getAdapter computeIfAbsent NPE 도 회피) (c) CLI 외 어댑터는 default no-op. best-effort try/catch 로 정리 실패가 결과 반환 막지 않음. **테스트**: 신규 `SubagentRunnerCr114Test` 4 PASS(정상완료+connectionId→cleanup 호출 / resume→미호출 / connectionId 없음→미호출 / CLI 외 어댑터 no-op 통과) + 기존 4테스트 생성자 ConnectionAdapterFactory 주입 회귀(SubagentRunner 12 / AgentOrchestrator 4 / AgentCallStepExecutor 9 / CR093 8 / ClaudeCliAdapter 18) = 51 PASS, failures/errors 0. 컴파일 PASS. **운영 배포(2026-06-18, deploy.sh be)**: platform-core bootJar→운영 jar 교체→api 컨테이너 재빌드/재기동. api Up(healthy), BE health UP(masterDataSource UP), 기동 로그 정상(Server MCP 42 tools / ToolRegistry 48 builtin). agent 는 cancel 엔드포인트(POST /v1/cancel) 이미 보유(CR-109)라 미배포. **운영 위생**: agent 컨테이너(aimbase-aimbase-agent-1) claude/node 프로세스 확인 → 0건(좀비 이미 소거 상태, 추가 kill 불요). 잔여=긴 turn 워크플로우 정상완료 후 worker 0건 유지 운영 e2e(다음 워크플로우 실행 시 자연 확인), 미커밋. | 신규 | Medium | (운영 라이브) | ✅ 구현+단위 4+회귀 51 PASS+배포+기동 검증, 커밋 대기 |
| CR-115 | run 단건 조회에 진행 단계 사람이 읽는 이름·진행 목록 추가 — **배경**: 소비앱(bidding)이 공고분석 워크플로우 진행 중 "어느 단계인지"를 화면에 표시하려 하나, run 조회 응답의 `currentStep` 은 step **id**(개발용 식별자, 예 `verify_and_gapcheck`)라 그대로 못 씀. WF 정의의 사람이 읽는 step `name`("분석 결과 검증 중")이 필요. **실측(2026-06-18 소스 직접 확인)**: run 조회 3개 엔드포인트(`WorkflowController` getRun/getRunById/runs)가 `WorkflowRunEntity` 를 raw 직렬화 → `currentStep`(id)만 노출. step `name` 은 WF 정의 `WorkflowEntity.getSteps()`(`List<Map>` 각 원소에 `id`/`name`/`type` 키, 운영 DB `aimbase_bidding_system.workflows` 실측 확인)에 존재. **구현(단건 조회 2종만)**: 신규 `WorkflowRunDetail` record(기존 run 필드 미러링 + `currentStepName` + `steps[]`) + `StepProgress{id,name,status}` 중첩 record. `toRunDetail()` 헬퍼 — WF 정의에서 `currentStep` id 로 `name` lookup, status 도출(`stepResults` 키 존재→completed / `currentStep` 일치→run terminal 이면 종료 상태(completed/failed/cancelled) 아니면 running / 그 외 pending). WF 정의 미존재 시 `currentStepName=null`·`steps=[]` graceful. 적용 엔드포인트=`GET /workflows/{id}/runs/{runId}`·`GET /workflows/runs/{runId}` 2종만 반환타입 교체(목록 `/runs`·SSE·approve·cancel·run 무변경). **하위호환**: 기존 필드(`currentStep`/`stepResults`/`status`/`startedAt` …) 그대로 유지, 신규 필드만 추가. 전체 step 목록은 소비앱이 `GET /workflows/{id}`(WF 정의) 1회 캐싱으로도 처리 가능하나 진행바 편의 위해 steps[] 동봉. **DB 스키마/마이그레이션 무변경**(인메모리 lookup, WF 정의 1회 조회). 가이드 API v3.12.0(§ 4-5 진행 단계 표시 + 응답 예시). | 신규 | Low | (미배포) | 📝 구현+가이드 완료, 빌드 검증·커밋·배포 대기 |
| CR-116 | 워크플로우 run 강제 취소 + 재실행 (좀비 worker hang 자력 복구) — **배경**: 운영 중 bidding_system run a614183f extract_facts(AGENT_CALL) 가 8분+ "진행 중" 멈춤. **실측(2026-06-18)**: worker 가 `[CLI-STDIN] textLen=31544` 전송 후 `[CLI-INIT]` 한 번도 못 찍고 정확히 600s 침묵→"turn timeout after 600s"→shutdown→즉시 재spawn **무한 반복**. 정상 worker 는 STDIN 후 1초 내 CLI-INIT(mcp connected). **같은 환경 CLI 직접 실행은 say hi/31KB 둘 다 3~5초 성공**(MCP connected, rate_limit allowed, CLI v2.1.143 정상) → 환경/입력크기/rate limit/resume/락 전부 반증. claude 프로세스 9개 잔존(2개 9시간 좀비, timeout shutdown 로그는 찍히나 프로세스 안 죽음). 직전 3 run 모두 completed → **간헐적**(환경 영구손상 아님). **근본원인**: 미완전 확정 — worker vs 직접 경로 유일 차이=여러 worker 동시생존(좀비 누적), project_opportunity_timeout_env_pollution 결론과 일치하나 메커니즘 미확정. **간헐 1% 근본차단 못할 수 있음을 전제로 "걸렸을 때 자력 복구" 장치가 본 CR 목표** (사용자 발화: "100번중 1번 발생해도 취소하고 다시할 수 있는 메커니즘이 있어야"). **현재 cancel 한계(실측)**: `POST /workflows/runs/{runId}/cancel`(WorkflowController:150, 소비앱 이미 사용) → cancelRun running 분기=`requestCancel` 표식만 → 백그라운드 DAG/cyclic 루프가 **스텝 경계(WorkflowEngine:630/1033)에서만 isCancelRequested 검사** → hang worker(600s) 대기로 스텝 안에 막히면 표식 확인 기회 없어 cancel 즉효 안 됨. worker kill 부품 존재(ClaudeCliWorkerPool.shutdownForRun:257, SubagentRunner future.cancel(true):210)하나 cancel 신호 전파 안 됨. **요구**: ①**강제취소(force) — 기존 cancel API 강화**(소비앱 쓰는 같은 엔드포인트에 force 경로, 별도 엔드포인트 신설 금지): 협조적 안 먹는 hang 시 해당 run CLI worker 즉시 kill+run terminal 처리. ②**재실행**: cancelled/failed run 같은 입력 재실행(FE 버튼+소비앱 연동 API). ③(선택)**hang 자동 손절**: worker N초간 CLI-INIT/토큰 0이면 600s 안 기다리고 자동 kill+재시도. 우선순위 1→2→3. **즉시 복구 조치(본 대화)**: run a614183f→DB cancelled 표식, claude 좀비 9개→0(컨테이너 pkill TERM→KILL), 정리 후 CLI 2.9초 정상 검증. origin=docs/origins/원본_요구사항_CR116_강제취소_재실행_좀비복구_20260618.md | 신규 | Medium | (미착수) | 📝 발번+origin 저장 완료, 설계 대기 |
| CR-117 | AGENT_CALL 빈 응답 자식 감지 + 자식 재시도 + **대용량 PDF 32MB 회피(FOREACH 자동 페이지 분할)** — **★진범 확정(2026-06-27 후속 실측)**: 빈 응답은 hang/지연이 아니라 **API 단일요청 32MB 한계 초과를 CLI 가 `is_error:true(subtype=success)` 로 둔갑**한 것. run 39ccf645 body[3]=`As_built__B949__1.pdf`(169p·18.8MB) 가 한 turn 에 1-20…81-100 = 100p 이미지 누적(개별 20p≈3.6MB 안전, 5청크 누적이 32MB 초과). 로그 `Request too large (max 32MB)`. **인과**: 로컬 CLI 직접 재현 시 청킹 지시 0 이면 CLI 가 **스스로 40p 에서 멈춰 정상 응답**(62초) — 자율은 적정선 정지. 그런데 우리 프롬프트가 *"마지막까지 20p 씩, 건너뛰지 말 것"* 완주 강제 → CLI 자율 정지 깨고 100p 적재. 부분 누락(자율 정지 시 뒷부분=환각) 막으려다 100p 32MB 로 통째 빈 응답. **본질**: 한 에이전트는 32MB 안에 169p 못 담음 → **유일 출구=169p 를 여러 자식이 분담 완주**. **근본 해결(사용자=aimbase 플랫폼화)**: (B) FOREACH 가 파일 받으면 `pdf_page_count`+페이지별 용량추정→**용량균등 청크(자식당 ~15MB)로 자동 분할**→청크당 자식 1개 완주→파일 단위 병합(verify 가 파일별 fact 수신). 분할 기준=페이지수(X)→용량(O). (A) `PdfVisionResolver` 한 turn 누적 바이트 가드(안전벨트, 초대형 도면 재발 차단). **부품 존재**: `PdfVisionResolver`(CR-095) pdfPageCount/pdfToImages/NEEDS_SPLIT 다 있음, 막힌 곳=누적 끊기+용량균등 청크 산출. **on_item_error 추가발견**: FOREACH config `continue` → 실패 자식 status=failed 마킹만 step 은 completed → **169p fact 누락된 채 "완료" 둔갑**(사용자 우려 현실화), continue→fail/실패율 임계치 필요. 은폐층 `--resume` 재시도는 32MB 엔 무효(같은 100p 재전송) → 근본층(B) 선행 필수. **배경(원)**: bidding_system FOREACH(extract_facts, body.type=AGENT_CALL, parallel) 실행 가시화 작업 중, 도구(PDF 분할 적재)는 전부 성공했으나 그 뒤 **LLM_RESPONSE(추출 fact 텍스트)가 영영 안 오는 자식**이 **빈 결과로 성공 완료** 처리되는 현상 발견. 사용자 요구: "응답이 없는 경우 재개/재시도하게 해야 한다"(빈 결과를 후속 스텝에 흘리지 말 것). **실측(2026-06-27, psql+소스)**: 완료 run 413bb470 의 body[3]/body[5] 가 마지막 TOOL_RESULT(ok:true) 후 LLM_RESPONSE 0건, 부모 STEP_END(17:15:54)까지 ~6분 무응답 종료. 응답 있는 body[4] 는 마지막 도구 6분 뒤 LLM_RESPONSE 정상 도착 → **"응답 지연" ≠ "응답 부재"**. BE 가 빈 자식을 실패로 인지 못 해 run completed. **근본원인 3지점(소스 실측)**: ① `SubagentResult.isSuccess()`=`status==COMPLETED && exitCode==0` 만 검사 → output 비어도 성공(SubagentResult.java:49). ② `AgentCallStepExecutor.executeSingleAgent`(AgentCallStepExecutor.java:83-86) 가 FAILED/TIMEOUT 만 예외 승격, COMPLETED+빈 output 은 검사 없이 toResultMap 정상 반환. ③ `ForeachStepExecutor.runOne`(ForeachStepExecutor.java:251) 이 `bodyExecutor.execute()` 직접 호출 → WorkflowEngine.executeWithRetry(retryMaxAttempts) 우회 → **자식 단위 재시도 구조적 불가**(부모 재시도 시 12개 전체 재실행 낭비). **부품 존재(배선만)**: CLI `--resume` 이어하기(SubagentRunner.java:122-126 resumeSessionId→childSessionId 재사용, 현재 단일 AGENT_CALL CR-106 만 enableResume=true) + executeWithRetry(WorkflowEngine.java:975). **요구(범위)**: ①빈 응답 감지(COMPLETED 여도 output+structuredData 비면 실패 판정, `require_text_output` 기본 true 로 도구-only 에이전트 오탐 방지) ②자식 단위 재시도(빈 자식만 `--resume` 이어하기, 부모 전체 재실행 금지, resumeSessionId 에 자식 step_id `extract_facts.body[3]` 결정적 키) ③재시도 상한 후 FAILED 확정(CR-111 "B 값유실" 차단) ④FE "모델 응답 대기 중…"/"도구 실행 중…" 문구+빈 응답 경고 배지. 우선순위 1→2→3→4. **CR-116 과 경계**: CR-116=worker hang(600s 무응답)→강제취소+run 재실행(run/worker 레벨), CR-117=자식 정상 종료했으나 텍스트 0→자식 재시도(step 레벨). 보완 관계, 합치지 않음. **설계 시 추가 실측 필요(미해결 2)**: "빈 응답=실패" 판정 기준(output 0 만? structuredData 도?) / 빈 응답이 hang 인지 정상 종료인지(ClaudeCliWorker 레벨 "도구 후 텍스트 0 turn 종료" 수신 방식, CR-112 is_error 둔갑 인접). origin=docs/origins/원본_요구사항_CR117_빈응답_자식_재시도_20260627.md | 신규 | Medium | (구현+배포) | ✅ 구현·배포·운영 e2e(2026-06-27). **착지 변경**: 근본 32MB 회피는 FOREACH 정밀 페이지분할(B)이 아니라 **"에러 기반 더 잘게 재시도"** 로 확정 — 분할은 ① 페이지당 용량 추정이 5배 빗나감(샘플 페이지 무거움) ② 청크당 CLI spawn 으로 느림(169p→22 CLI) ③ Read 1회 20p 한계와 청크크기 불일치로 재분할 중복 → **과잉설계 철회, PdfPageSplitter 삭제**. 대신 32MB 실패(`Request too large`, is_error 둔갑)를 `isPayloadTooLargeFailure` 로 감지 → 재시도 프롬프트에 "한 turn 5~10p 만, 몰아읽기 금지" 힌트 주입(fresh session, resume 안 함=100p 누적 컨텍스트 회피) + FOREACH `item_retry_max`. **유지된 것**: 은폐층(require_text_output 기본 true / 자식 item_retry_max / max_failed_ratio) + FE("모델 응답 대기 중…"/"도구 실행 중…"+빈응답 배지, TOOL_CALL 자식 오탐 가드=isAgent 자식만). **곁다리 정리**: builtin_file_read CLI 노출 제거(V67). **잔여→CR-118**: builtin_* 8개 CLI 노이즈 근본 정리(워크플로우별 도구 필터). 커밋 대기 |
| CR-118 | AGENT_CALL 스텝 워크플로우별 도구 필터(ToolFilterContext) 배선 — **발단**: CR-117 작업 중 CLI 어댑터가 `builtin_file_read` 를 "No such tool available" 로 반복 호출(allowedTools 에 없는데 builtin_* 시리즈 추론) → Read 폴백 중복 노이즈. **실측(2026-06-27 소스)**: 워크플로우 AGENT_CALL 도구 노출=2단계 — ①전역 `mcp.cli-exposed-tools`(master global_config) ②요청별 `ToolFilterContext`(allow/exclude+readOnly/permission/capability, ToolRegistry.getToolDefs:91-140). **②메커니즘은 이미 존재하나 AGENT_CALL 이 안 씀**: SubagentRunner.buildToolFilter(:574)가 AgentType(GENERAL→null=무제한)만 보고 **AGENT_CALL config 의 도구 목록을 안 읽음**. 워크플로우가 "이 에이전트는 Read/parse_document/pdf_* 만" 처럼 좁힐 방법 없음. **요구**: ①AGENT_CALL config 에 `tools`/`exclude_tools`/`read_only` 추가→AgentCallStepExecutor.buildRequest 가 ToolFilterContext 변환→SubagentRequest 전파 ②SubagentRunner 가 config 필터+AgentType 필터 병합(교집합) ③getToolDefs(filter)→CLI --allowedTools 자동 반영(CR-104 불변식). **동기**: 전역 builtin_* 제거는 타 워크플로우/SDK agent 영향 → 워크플로우별 필터가 정답(extract_facts 만 필요 도구 노출, builtin_* 혼란 그 WF 한정 제거). **CR-117 과 별개**(노이즈는 Read 폴백으로 동작은 함, 32MB 무관). **부품 존재(배선만)**: ToolFilterContext/getToolDefs(filter)/SubagentRequest.toolFilter 전파(CR-093) 완성, 막힌 곳=config→filter 변환+병합. 사용자: "원래 의도가 이 방식인데 안 되어있으면 별도 CR, 다른 세션 작업". origin=docs/origins/원본_요구사항_CR118_AGENT_CALL_워크플로우별_도구필터_20260627.md | 신규 | Medium | (미착수) | 📝 발번+origin 저장 완료, 다음 세션 작업 |
| CR-119 | 32MB API 거부의 timeout 둔갑 차단 (스트림 경로 CR-112 누락 보완) — **문제(운영 run 4185860e item[3] 실측)**: 35MB 도면(As_built_2, 81p)이 빈 응답으로 끝나고 다음 스텝 진행. 근본=32MB API 거부가 **timeout 으로 둔갑** → 무한 resume. CLI 가 `Request too large (max 32MB)` 를 `is_error:true(subtype=success)` result 로 둔갑 발행(CR-112 패턴). **비스트림**(`ClaudeCliWorker:594`)은 CR-112 로 is_error→예외승격 처리됨. **스트림**(`ClaudeCliRunnerClient.handleStreamEvent:482` result 분기)은 is_error 를 안 봐서 정상처리 → result 못 받고 stream 끊김 → `:167` "turn truncated…likely agent async timeout" 으로 **새 메시지 생성=32MB 정보 소실** → `ClaudeCliAdapter:111` `cli_runner_unreachable:…timeout` → AgentCallStepExecutor 가 `isTurnTimeoutFailure=true`/`isPayloadTooLargeFailure=false` 판정 → **resume**(같은 35MB 재전송) → 32MB 무한반복 → 빈 응답. **수정 3곳(BE만)**: ①`handleStreamEvent` result 분기에서 `is_error=true` 면 errText(evt.error/message/result) 보존해 `RuntimeException("CLI result reported is_error=true …")` 승격 — CR-112 를 스트림 경로에 이식 ②stream 루프 try 분리 — parse 예외만 catch→continue, 의도적 승격은 전파(★안 하면 ①이 기존 catch(Exception) 에 먹히는 함정) ③`AgentCallStepExecutor.buildRequest` resume 조건에 `!tooLarge` 추가 → 32MB 면 timeout 단어가 섞여도 resume 금지(fresh+힌트). resume 은 같은 파일 재전송이라 32MB 무한반복의 독. **CR-112 와 경계**: CR-112=비스트림 경로, CR-119=스트림 경로(누락분). **누적 32MB 근본해소는 CR-120**. 커밋 c9a23cf. origin=docs/origins/원본_요구사항_CR119_32MB둔갑_timeout오분류_스트림경로_20260627.md | 신규 | Medium | (운영 라이브) | ✅ 구현+배포+운영검증+커밋(2026-06-27) |
| CR-120 | 대용량 문서 전수 분석 엔진 (LARGE_INPUT 스텝) — **목적**: 자율주행(에이전트 자율 판단) 밖의 **결정론적** 파이프라인 — 청크 분해 → map(청크별 독립 처리) → 계층 Reduce → 누락 검증. 32MB 는 API 물리 한계라 **애초에 안 치게** 설계(CR-117/119 의 사후 대응과 층이 다름). 분석 동작(extract/summarize/verify)은 코드+DB 프롬프트로 무한 확장 가능한 부품. **★구현 중 착지 변경**: "동적 FOREACH 위임" **철회 → 엔진 자체 map 루프**. 실측 근거 = `LlmCallStepExecutor.callLlm`(L586-590)이 텍스트 메시지만 조립(`ofText` USER 1건)이라 이미지형 청크의 base64 페이지를 LLM_CALL body 에 못 넣음 → 멀티모달은 `UnifiedMessage.ofUserContent([ContentBlock.Image.ofBase64])` 직접 호출 필수. `ForeachStepExecutor.runParallel` 의 Semaphore+VT+TenantContext 재주입 패턴만 차용(private 라 호출 불가, 패턴 복제). **산출물**: enum `WorkflowStep.LARGE_INPUT` + `LargeInputStepExecutor` + `largeinput/`(LargeInputSource·Chunk, SourceLoader·PdfSourceLoader, DecomposerService, HierarchicalReduceService(BiFunction 콜백 주입으로 엔진과 분리), CoverageVerifier, Policy) + `workflow/analysis/`(DocumentAnalysis iface, Extract/Summarize/Verify impl, ActionRegistry) + `LargeInputJobEntity`/Repository + tenant 마이그 V67(테이블)·V68(프롬프트 6 seed) = 16 신설. FE: FOREACH body 중첩 비주얼 편집 + LARGE_INPUT 1급 노드. **성능(별건 3중첩, project_cr120_filepath_transport)**: 운영 bidding `opportunity-analysis` extract_facts 가 **83분→14분**. ①BE→사이드카 **전체 PDF base64 전송 제거**(file_path 운반, 8fd78aa) ②**사이드카 완전 탈피**(poppler 직접 exec — 판별/추출 pdftotext, 렌더 pdftoppm)로 38분 ③**extract reduce 코드 병합**(LLM 0회)으로 14분(219ff60) ④결과 이중 적재 제거 — output 은 프리뷰만, fact 본체는 structured_data(6fff128). **곁다리**: `execution_backend` 제거→connection_id 단일화, LARGE_INPUT 청크 진행 가시화("(본문 없음)" 해소), source_file 을 run 격리 작업장 기준 resolve, reduce 구조화 출력+custom_instruction 범용 통로. **단위 13 PASS**(ActionRegistry 5/CoverageVerifier 3/Policy 2/HierarchicalReduce 3). origin=docs/origins/설계_CR120_대용량문서_전수분석엔진_20260627.md | 신규 | High | (운영 라이브) | ✅ 구현+배포+성능검증(83분→14분)+커밋 |
| CR-121 | 원격 에이전트 도구가 `/mcp/sse` 에 노출되지 않던 구조적 누락 해소 — **발단**: bp-wes 소비앱이 등록한 원격 도구 8종(get_progress/get_bottleneck 등)을 CLI 러너가 못 씀. **근본원인(실측)**: `ServerMcpConfig` 가 도구 소스로 **Spring 빈 목록**(`List<ToolExecutor>`)을 쓰고 `ApplicationReadyEvent` 1회만 `addTool`. 그런데 원격 도구는 `RemoteToolDiscovery`(BIZ-080, 30초 주기)가 `new RemoteAgentToolExecutor(...)` 로 만들어 **`ToolRegistry` 에만 런타임 등록**하는 객체라 Spring 빈이 아니다 → **화이트리스트 추가로도 재기동으로도 절대 안 풀리는 구조**. **수정**: ①`ToolRegistry.isCliExposed()/getCliExposedTools()` 신설 — builtin 은 화이트리스트(`mcp.cli-exposed-tools`), 외부 MCP·원격 도구는 통과. `getToolDefs(filter)`(API 경로)가 쓰던 규칙을 공용 메서드로 승격해 양쪽 통일 ②`ServerMcpConfig` 소스를 ToolRegistry 로 교체 + 30초 주기 **양방향** 동기화(addTool/removeTool/notifyToolsListChanged) ③`ServerMcpToolDispatcher` 실행 게이트도 동일 판정 위임(★안 고치면 노출돼도 호출이 차단됨). **★기동 순서 함정(배포 1차에서 실측 발견)**: ServerMcpConfig 와 `ToolRegistry.registerBuiltins` 가 같은 ApplicationReadyEvent **동순위**라 순서가 비결정적 — 운영 로그상 노출이 ToolRegistry 초기화보다 **6ms 앞섬**. 그러면 `builtinNames` 가 비어 **모든 builtin 을 외부 도구로 오판 → 화이트리스트 우회**(parse_document 등 비노출 대상까지 실림). `isBuiltinsRegistered()` 플래그로 true 될 때까지 노출 연기(+`syncOnce()` 진입부 가드). **정정된 오해**: "자동 노출=통제권 포기"가 아니라, API 경로는 **이미** 원격 도구를 무조건 통과시키고 있었고 CLI 를 거기 맞춘 것 — CR-104/110 이 선언만 하고 원격 도구에선 깨져 있던 "CLI 집합=API 집합" 불변식을 실제로 성립시켰다. **검증**: 노출 **110개**(builtin 40 + rag-pipeline 42 + 외부MCP 20 + WES 원격 8), 내부전용 6종 유출 0, 동기화 에러 0. 커밋 227c524 | 신규 | Medium | (운영 라이브) | ✅ 구현+배포+운영검증+커밋(2026-07-21) |
| CR-122 | 테넌트 DataSource 기동 로드 실패 + 스케줄러 테넌트 컨텍스트 누락 해소 — **문제**: 온보딩 API 로 만든 테넌트(bp_wes/workmap)가 **재기동하면 DB 에 못 붙음**. **근본원인**: `TenantOnboardingService:167` 이 `db_password_encrypted` 에 **BCrypt 해시**를 저장(`passwordEncoder.encode`)하는데 `TenantDataSourceManager.createDataSource` 는 그 값을 **복호화 없이 그대로 접속 비밀번호로** 사용 → BCrypt 는 단방향이라 복원 불가 → `password authentication failed`. **"전엔 됐는데"의 정체**: 온보딩 직후엔 `addTenantDataSource(...)` 로 **평문이 인자 전달**돼 메모리에 정상 DataSource 가 올라가고, 재기동하면 사라져 다시는 안 붙는다. **연쇄 피해**: `catch` 가 루프 **바깥**이라 6번째 테넌트 실패가 이후 로드를 통째 중단 → bp_wes/workmap 누락 → `RemoteToolDiscovery` 가 해당 테넌트를 순회 못 해 원격 도구 동기화 정지(CR-121 효과가 안 보이던 원인). **수정**: ①접속 비밀번호 출처를 **`platform.default-db-password`** 설정값으로 통일 — 전 테넌트가 `db_username=platform` **한 계정 공유**이고 온보딩의 DB 생성/삭제/마이그레이션도 이미 이 값을 쓰고 있어(TenantOnboardingService 133·248) 일관성이 맞다. 호출자가 평문을 넘긴 경우(`db_password` 키)만 우선 ②try 를 루프 안으로 ③`AppDataSourceManager` 동일 적용. **같이 고친 스케줄러 2건**(테넌트 테이블인데 `TenantContext` 없이 조회 → master 로 라우팅 → 테이블 없어 실패): `AttachmentGcScheduler`(5분마다 `relation "chat_attachments" does not exist`, GC 전혀 미동작) / `ToolResultStorageService.expireOldResults`(동일 결함이나 catch 가 삼켜 **로그에도 안 남고** 매일 03:00 조용히 실패). ★순회 메서드에 `@Transactional` 금지 — 첫 테넌트 커넥션에 묶이면 라우팅이 어긋남, `TransactionTemplate` 으로 테넌트별 분리. 나머지 스케줄러 2개(MCPRagClient 헬스핑/LSPClientManager)는 DB 미사용. **검증**: 테넌트 **7/7** 로드(이전 5/7), bp_wes·workmap 최초 정상화, WES 원격 도구 8종 등록+노출, 스케줄러 예외 0. 커밋 e8b7264 | 신규 | High | (운영 라이브) | ✅ 구현+배포+운영검증+커밋(2026-07-21) |
| CR-123 | 커넥션 config 변경이 어댑터 캐시에 반영되지 않던 문제 해소 — **근본원인**: `ConnectionAdapterFactory` 가 **connectionId 만으로** LLMAdapter 를 캐싱(`cache.computeIfAbsent`). 어댑터는 생성 시점 config(tool_mode/api_key/model…)를 필드로 굳히므로 캐시가 살아있는 한 DB 변경이 영영 반영 안 됨. `evict()` 는 **`ConnectionController.update()`(API 경로)에서만** 호출 → **DB 직접 UPDATE 는 무효화 경로가 아예 없었다**. **운영 실측**: `connections.config.tool_mode` 를 NATIVE→AIMBASE 로 바꿨는데 캐시된 NATIVE 어댑터가 계속 쓰여 러너가 `toolMode=NATIVE` 로 spawn → CLI 가 MCP 미연결이라 도구를 못 찾고 ToolSearch/Bash 로 우회하다 실패. **수정(정본)**: 캐시 키를 **`tenantId::connectionId::updatedAt`** 으로 구성 — DB 가 바뀌면 키가 달라져 자동으로 새 어댑터 생성, 호출자가 evict 를 기억할 필요 없음. 낡은 버전 엔트리는 접두사 매칭 제거(무한 증식 방지). 테넌트 접두사는 Database-per-Tenant 교차 오염 차단. `evict()` 도 접두사 매칭으로 변경(이제 필수가 아닌 최적화). **★진단 중 오판 2건(재발 방지 기록)**: ①"커넥션 캐시 없음" — `@Cacheable`/`@CacheEvict` 만 grep 해서 놓쳤다, 실제로는 **수동 ConcurrentHashMap** 캐시(캐시 유무는 `Map<.*>`+`computeIfAbsent` 도 확인할 것) ②"러너 재기동이 답, BE 재기동은 무의미" — **반대**였다, 워커 수명이 아니라 BE 캐시가 원인(러너 재기동 후에도 NATIVE 로 뜬 로그가 반증). **곁다리**: `docker-compose.prod.yml` — `aimbase-agent-wes` 의 MCP 인증키가 bidding_system 키를 공유해 `AGENT_TENANT_ID`(bp_wes)와 테넌트가 어긋나 있어 bp_wes 전용 키로 분리(★axopm/workmap 러너도 동일 구조 — 후속 점검 필요). **검증**: `ConnectionAdapterCacheTest` 4 PASS(변경시 재생성/무변경시 재사용/낡은버전 제거/테넌트 격리), 배포 후 `toolMode=AIMBASE` 전파 확인. 커밋 7171881 | 신규 | Medium | (운영 라이브) | ✅ 구현+배포+운영검증+커밋(2026-07-21) |
| CR-124 | **MCP SSE → Streamable HTTP 전환** (프로토콜 `2025-11-25` 협상 실패 해소) — **발단**: CR-121/122/123 을 전부 해소했는데도 CLI 가 도구를 못 받는 증상이 남아 추적. **근본원인(운영 로그 실측)**: `McpAsyncServer : Client requested unsupported protocol version: 2025-11-25, so the server will suggest the 2024-11-05 version instead`. CLI 2.1.197 이 `2025-11-25` 를 요구하는데 서버가 못 줌 → 핸드셰이크 미완료 → `status=pending` 고정, 도구 0개(5회 전부 재현되는 결정적 실패). **★발번 시 전제가 틀렸음(정정)**: "SDK 0.17.0→2.0.0 업그레이드"로 풀린다고 봤으나 **2.0.0 만으로는 해결되지 않는다**. 바이트코드 실측 — `HttpServletSseServerTransportProvider.protocolVersions()` 는 **2.0.0 에서도 `["2024-11-05"]` 단일 하드코딩**이고, `HttpServletStreamableServerTransportProvider` 만 오버라이드 없이 기본값 4종(`2025-11-25` 포함)을 상속한다. SDK 만 올리고 SSE 를 유지하면 증상이 100% 재현되며 오히려 협상폭이 3종→1종으로 **축소**된다. 즉 조건은 SDK 버전이 아니라 **transport 교체**. 부수적으로 `mcp-spring-webmvc` 는 deprecated 가 아니라 **2.0.0 에 아티팩트 자체가 없다**(0.18.3 에서 중단) → SSE 유지가 물리적으로 불가. **CLI 실측 프로브**: `"type":"http"` 로 붙이면 `2025-11-25` 협상 성공 + 도구 인식, `"type":"sse"` + 서버 `2024-11-05` 강제는 도구 0개로 **운영 증상 그대로 재현** → 원인 확정과 해결책 검증을 동시 완료. CLI zod 유니온 `["stdio","sse","sse-ide","http","ws","sdk"]` 에서 `http` 가 Streamable. **변경**: mcp-bom 2.0.0 + `mcp-spring-webmvc` 제거 / WebMvcSse→`HttpServletStreamable`(ServerMcpConfig·AimbaseAdminMcpConfig·AgentMcpServer) / RouterFunction 빈→`ServletRegistrationBean`(2.0.0 provider 가 `HttpServlet` 상속체) / `McpJsonMapper.createDefault()`→`McpJsonDefaults.getMapper()` / 도구 핸들러 `(exchange, Map)`→`(exchange, CallToolRequest)` + `request.arguments()` / `Tool.inputSchema`·`CallToolResult` 를 Map·builder 로 이관 / 러너 config `"type":"sse"`→`"http"`, `/mcp/sse`→`/mcp`. **★구현에서만 드러난 추가 변경**: `McpStreamableServerTransportProvider` 가 `McpServerTransportProvider` 와 **별개 인터페이스**라 `McpServer.sync()` 오버로드가 갈려 stdio/Streamable 공용 헬퍼가 불가 → `AgentMcpServer.buildMcpServer` 를 "도구 스펙 목록"과 "서버 조립"으로 분해. **★연쇄 수정(조사 단계에서 못 본 것)**: ①`RemoteAgentToolExecutor` — BE→agent 호출이 `/mcp/sse` 하드코딩이라 agent 를 Streamable 로 바꾸는 순간 **단절** → `"streamable"`+`/mcp` ②`MCPServerClient` — SSE 전용이라 streamable 분기 + `HttpClientStreamableHttpTransport` + `/sse` 미부착 `splitBaseAndPath()` 추가. **Python 사이드카(rag/safety/evaluation)는 SSE 유지** — 기존 동작 보존 테스트 포함 ③`McpTenantSessionFilter` — `/admin-mcp/sse`·`/message` 두 하위경로 문자열에만 반응해 Streamable 단일 엔드포인트에서 **테넌트 전파가 예외 없이 조용히 끊김** → `/admin-mcp` 전체 대상으로 변경 + 요청 종료 시 `TenantContext` 정리(스레드 재사용 누수 차단). **Spring Security 는 변경 불필요** — `"/mcp/**"` 매처가 하위경로 없는 `"/mcp"` 를 이미 매칭(실측 후 테스트로 고정). **검증**: e2e — 임베디드 Tomcat 기동 + MCP 클라이언트 핸드셰이크로 `2025-11-25` 협상·tools/list·tools/call 성공(`Cr124E2eHandshakeTest`), "SDK 만 올리면 안 됨"을 테스트로 고정(`Cr124ProtocolNegotiationTest`). 회귀 platform-core 922 / tool-sdk-mcp 32 / cli-runner 45 = **0 fail** (aimbase-agent 6 fail 은 손대지 않은 HEAD 에서도 동일 재현되는 사전 결함 — Mockito 스텁 NPE). **운영 검증**: `initialize`→`{"protocolVersion":"2025-11-25"}`, `tools/list`→**110개**(get_progress/get_bottleneck 포함), `unsupported protocol` 경고 소멸. **★배포 함정 2건**: ①`deploy.sh agent` 는 러너 4개 중 **1개만** 재기동(axopm/workmap/wes 누락) → `agents`/`mcp` 타겟 신설, MCP 변경은 `./deploy.sh mcp`(BE+러너 전체 연속) 필수 — 프로토콜 비호환이라 단계 배포 불가 ②배포 직후 tools/list 는 **102개**로 나온다. 원격 도구 8종은 agent 재등록(~+45s) → CR-121 30초 주기 동기화를 거쳐 **~90초 뒤 110개** — 성급히 재면 누락으로 오판. 커밋 99c6d82(코드) + 8a9a2d3(deploy.sh). origin=docs/origins/원본_요구사항_CR124_MCP_SDK_2_0_0_프로토콜_20260721.md | 신규 | High | (운영 라이브) | ✅ 구현+배포+운영검증+커밋(2026-07-22) |
| CR-125 | admin MCP 테넌트 컨텍스트가 전역 단일 필드라 동시 사용 시 교차 오염 — **발견 경위**: CR-124(SSE→Streamable 전환) 중 `McpTenantSessionFilter` 를 고치다 확인된 **기존 결함**(CR-124 가 만든 것이 아님). **문제**: `McpTenantSessionFilter.currentMcpTenant` 가 **`private static volatile String`** 단일 필드다. admin MCP 는 URL 쿼리(`?tenant_id=X`)로 테넌트를 받아 이 필드에 저장하고, 이후 도구 호출이 `getCurrentMcpTenant()` 로 읽어 `TenantContext` 에 심는다. 따라서 **서로 다른 테넌트가 admin MCP 를 동시에 사용하면 나중 연결이 앞선 값을 덮어써**, 앞 사용자의 도구 호출이 **다른 테넌트 DB 로 라우팅될 수 있다**(Database-per-Tenant 격리 위반, BIZ-003). 단일 사용자 운용에서는 드러나지 않아 지금까지 표면화되지 않았다. **방향(안)**: MCP 세션 단위 보관으로 전환 — Streamable 은 `Mcp-Session-Id` 헤더로 세션이 식별되므로 `sessionId→tenantId` 맵으로 바꾸고 요청마다 해당 세션의 테넌트를 사용. 세션 종료 시 엔트리 제거. 대안으로 `X-Tenant-Id` 헤더 기반 요청 단위 결정(쿼리 파라미터 의존 제거)도 검토. **참고**: CR-124 에서 요청 종료 시 `TenantContext` 정리는 이미 넣어 **요청 간 누수**는 차단됨 — 남은 것은 **연결 간 덮어쓰기**. **영향**: `platform-core/src/main/java/com/platform/mcp/admin/McpTenantSessionFilter.java`, `AimbaseAdminMcpConfig`(도구 핸들러의 tenant 조회부) | 신규 | Medium | (미착수) | 📝 발번 — CR-124 중 발견, 별도 처리 |
| CR-143 | 워크플로우 LLM_CALL 구조화 출력 검증과 재시도 (BIZ-034 적용 누락 결함). **발견 경위**: LexFlow 서면 초안 워크플로우 운영 검증에서 결과 JSON 이 깨졌는데 run 이 `completed` 로 끝나 소비앱에 빈 초안이 성공으로 전달됨. **원인**: BIZ-034 가 채팅 경로에만 구현되고 워크플로우 LLM_CALL 에는 없음. **조치**: LLM_CALL 이 response_schema 결과를 SchemaValidator 로 검증하고, 실패 시 같은 세션에 교정 지시로 최대 2회 재요청, 이후 스텝 실패. 설계 `docs/CR-143_워크플로우_구조화출력_검증재시도_설계.md`. 2026-10-10 운영 BE 배포, lexflow D-1·D-2 재실행 completed 확인 | 변경 | Medium | v3.x | 완료 |
| CR-144 | 워크플로우 삭제 시 실행 기록 보존 (실행한 워크플로우 삭제 불가 결함). **발견 경위**: LexFlow 점검용 워크플로우를 운영에서 삭제하려다 500. **원인**: 삭제가 행을 지우는데 workflow_runs 외래키가 참조 중이라 DB 가 거부. **조치**: 삭제를 is_active=false 비활성화로 바꾸고 목록·상세·수정·새 실행에서 제외, 진행 중 run 과 실행 기록 조회는 유지 (BIZ-116). 설계 `docs/CR-144_워크플로우_삭제_실행기록_보존_설계.md`. 2026-10-10 운영 BE 배포, lexflow-cr143-check 삭제 204 와 이전 run 조회 200 확인 | 변경 | Medium | v3.x | 완료 |
| CR-145 | [MCP 서버 등록에 머리글 싣기](CR-145_MCP_서버_등록에_머리글_싣기.md). **요청**: 입찰대행 플랫폼 CR-144 가 자기 MCP 통로에 X-API-Key 확인을 넣는데 Aimbase 는 등록 주소만 쓰고 머리글을 싣지 못함. **조치**: 등록 config 에 headers(이름과 값)를 받아 SSE 연결, 메시지 보내기, Streamable 모든 요청에 싣고, 등록 조회 응답과 로그에서 값을 가림. 수정 시 가린 값(****)은 저장값 유지 (BIZ-117). 2026-10-11 운영 BE 배포, 기존 MCP 자동 연결 유지 확인 | 변경 | Small | v3.x | 완료 |
| CR-146 | [Max 연결 앱 도구 호출이 앱 재기동 뒤 옛 연결로 실패하는 결함](CR-146_Max_연결_앱_도구_호출이_앱_재기동_뒤_옛_연결로_실패하는_결함.md) | — | — | — | — |
| CR-147 | [스킬 묶음 범용화](T3-17_CR-147_스킬묶음_범용화_설계서.md). **요청**: 입찰대행 플랫폼이 Claude Code 스킬 묶음(.skill)을 지시문으로 풀지 않고 그대로 올려 Claude 와 다른 LLM, API 연결과 CLI 연결 모두에서 쓰려 함. **조치**: 묶음 zip 올리기와 판(플랫폼 공용, 테넌트 전용), 모델 도구 skill_open, skill_read, skill_run, 스크립트 전용 실행 컨테이너, 워크플로우 단계 지정, CLI 세 모드 같은 도구 (BIZ-118~123) | 신규 | High | v3.x | 완료 |
| CR-148 | [CLI 러너가 채팅 출력을 못 읽거나 쉬었다 이어 쓰는 첫 메시지를 거절하는 결함](CR-148_CLI_러너가_채팅_출력을_못_읽거나_쉬었다_이어_쓰는_첫_메시지를_거절하는_결함.md) | — | — | — | — |
| CR-149 | 워크플로우 저장 API 와 스튜디오를 가이드 계약에 맞춤(결함). **발견 경위**: CR-147 화면 점검 중 스튜디오 저장 400. **원인**: 4월 통합 커밋에서 프로젝트 귀속, 내 것만 보기, 아이디 자동 생성이 빠졌고 설명, 실행 모드는 저장 API 에 없었으며 가이드의 오류 처리 칸 이름이 실제와 달랐다. **조치**: 저장 API 와 목록 필터를 가이드 계약대로 되살리고 스튜디오 저장 본문과 관리 도구(MCP) 저장을 맞춤 | 결함 | High | v3.x | 완료 |
| CR-150 | 관리 도구(MCP) 접속에 인증이 없음(결함). **발견 경위**: CR-149 관리 도구 저장 검사 실측 중 키 없이 워크플로우가 만들어짐. **원인**: `/admin-mcp/**` 를 인증 없이 열어 두었고 테넌트는 연결 주소의 tenant_id 를 그대로 믿음. **조치**: 테넌트에 묶인 API 키나 그 테넌트 로그인 토큰만 받고, 주소와 세션의 테넌트를 키의 테넌트와 대조 (BIZ-124) | 결함 | High | v3.x | 완료 |
| CR-151 | AWS 서버(우진비드) 배포 대상 추가. **배경**: 우진비드가 쓰는 Aimbase 는 AWS 서버에 따로 있는데 배포 스크립트가 없어 CR-146 은 jar 를 손으로 바꿨고, 스킬 실행 컨테이너도 없다. **조치**: AWS compose 를 저장소(`docker-compose.wjbid.yml`)로 옮기고 실행 컨테이너를 더했으며, `./deploy.sh wjbid-sandbox, wjbid-be, wjbid-agent, wjbid` 를 추가(나중에 생길 AXOPM AWS 와 구분해 wjbid 로 부름) | 변경 | Medium | v3.x | 완료 |
| CR-152 | CLI 작업이 앱 도구 서버 연결 전에 시작해 도구 없이 끝나는 결함. **요청**: 입찰대행 플랫폼 CR-169(제안서 목차 단계가 도구를 못 불러 목차 0건). **원인**: CLI 2.1.197 은 MCP 서버 연결을 기다리지 않고 첫 턴을 시작한다. AWS 에서 연결에 약 0.3초가 걸리는 사이 턴이 먼저 나가 AIMBASE 모드 28회 모두 연결 중으로 시작했고, 모델이 도구 없이 설명문을 내도 단계는 COMPLETED 였다. **조치**: 러너가 MCP 서버를 넘길 때 CLI 가 연결을 기다리게 하고(상한은 러너 설정), 턴 시작 때 넘긴 서버가 하나라도 연결되지 않았으면 그 턴을 실패로 끝내 기존 재시도에 태운다 | 결함 | High | v3.x | 완료 |
| CR-153 | CLI 로 나가는 앱 도구 결과가 8,000자로 잘리는 결함. **발견**: CR-152 운영 확인 중 입찰대행 proposal-design 목차 단계가 목차 입력 81,881자 가운데 8,000자만 받아 요구사항 연결이 빠짐(10회 모두). **원인**: 서버 MCP 통로와 Tool SDK MCP 서버가 결과를 고정 8,000자(앞 70%, 뒤 30%)로 자르고, 가운데는 되찾을 길이 없음. **변경**: 자르기를 없애고, 도구 목록의 도구마다 결과 크기 상한(`anthropic/maxResultSizeChars`, 런타임 설정 `orchestrator.mcp-tool-result-max-chars` 기본 200,000자)을 적어 CLI 가 그만큼 그대로 받게 함 | 결함 | High | v3.x | 완료 |
| CR-154 | 실행기 CLI 의 MCP 접속 기록에 서버 API 키가 그대로 남는 결함. **발견**: CR-152 운영 확인 중 AWS 실행기 컨테이너의 CLI 접속 기록 35개에 키 원문. **원인**: CLI 는 이름이 Authorization 으로 끝나는 머리글만 가리는데 실행기가 키를 X-API-Key 로 넘김. **변경**: 서버가 `Authorization: ApiKey <키>` 도 받고, 실행기가 그 형식으로 넘김 | 결함 | Medium | v3.x | 완료 |
| CR-155 | 운영 키와 로그인 서명키가 저장소에 올라가 있음. **발견**: CR-154 작업 중(CR 후보 8). 해시 대조로 두 서버 실행기 키와 api, rag-pipeline 의 로그인 서명키(JWT_SECRET)가 저장소 파일 값과 같음을 확인. **조치**: 운영 compose 기본값 제거(값 없으면 멈춤), 두 서버의 서명키, 실행기 호출 키, 서버 MCP 키(실행기 전용 새 행), 등록 키를 서버에서 새로 만들어 교체 | 결함 | High | v3.x | 완료 |
| CR-156 | 실행기 등록이 인증 없이 열려 있고, 등록에 실패하면 다시 시도하지 않음. **발견**: CR-155 후보 9(인증 없음), CR-155 재기동 뒤 옛 서버 실행기 6개 등록 빠짐(재시도 없음). **조치**: 등록, 상태 알림, 등록 해제를 테넌트 API 키로 인증. 실행기는 등록될 때까지 상태 알림 주기마다 다시 등록. 실행기마다 자기 테넌트 키로 등록과 서버 MCP 접속 | 결함 | High | v3.x | 완료 |
| CR-157 | API 키 확인 필터가 요청을 두 번 흘리고, 테넌트 없는 요청에서 없는 표를 찾는다. **발견**: CR-156 후보 12(컨트롤러 예외를 삼키고 같은 요청을 다시 흘림), CR-155 후보 11(틀린 키로 /mcp 를 부르면 users 표 없음 오류 기록). **조치**: 다음 단계 호출을 키 확인 밖으로 빼고, users 키 폴백은 테넌트가 정해진 요청에서만 | 결함 | Medium | v3.x | 완료 |
| CR-158 | [bp-office 전용 CLI 실행기 개발기](CR-158_bp_office_전용_CLI_실행기_개발기.md) | — | — | — | — |
| CR-159 | [bp-office 추출의 사진과 스캔 PDF 그림 읽기](CR-159_bp_office_추출의_사진과_스캔_PDF_그림_읽기.md) | — | — | — | — |
| CR-160 | [음성 변환이 지어낸 문구와 소리 없는 구간 거르기](CR-160_음성_변환이_지어낸_문구와_소리_없는_구간_거르기.md) | — | — | — | — |
| CR-161 | [워크플로우 단계의 연결 묶음과 bp 계열 CLI 계정 3개 나눠 쓰기](CR-161_워크플로우_단계의_연결_묶음과_bp_계열_CLI_계정_3개_나눠_쓰기.md) | — | — | — | — |
| CR-162 | [운영 회사용 Aimbase 와 계정 셋 돌려쓰기](CR-162_운영_회사용_Aimbase_와_계정_셋_돌려쓰기.md) | — | — | — | — |
| CR-163 | [실행기가 대기 중인 CLI 출력을 읽다 다른 실행까지 멈추는 문제](CR-163_실행기가_대기_중인_CLI_출력을_읽다_다른_실행까지_멈추는_문제.md) | — | — | — | — |
| CR-164 | [bp-office 개발 작업 상태 원천과 상태 변경 알림](CR-164_bp_office_개발_작업_상태_원천과_상태_변경_알림.md) | — | — | — | — |
| CR-165 | [bp-office 음성 합성 연결과 본문 이스케이프](CR-165_bp_office_음성_합성_연결과_본문_이스케이프.md) | 변경 + 신규 | Medium | — | 🔄 진행중 |
| CR-166 | [현장 화면 음성 생성기 같은 목소리 비동기 생성](CR-166_현장_화면_음성_생성기_같은_목소리_비동기_생성.md) | — | — | — | — |
| CR-167 | [운영 Aimbase 에 같은 목소리 음성 생성기 올리기 필요할 때만 켜기](CR-167_운영_Aimbase_에_같은_목소리_음성_생성기_올리기_필요할_때만_켜기.md) | — | — | — | — |
| CR-168 | [실행기 연결 신호를 테넌트 분당 요청 한도에서 제외](CR-168_실행기_연결_신호를_테넌트_분당_요청_한도에서_빼기.md) | — | — | — | — |
| CR-169 | [구독 관리 화면과 API 에서 테넌트 분당 요청 한도 바꾸기](CR-169_구독_관리_화면과_API_에서_테넌트_분당_요청_한도_바꾸기.md) | — | — | — | — |
| CR-170 | [사이드카 지식소스 전체 삭제와 검색 결과 문서 ID 2건](CR-170_사이드카_지식소스_전체_삭제와_검색_결과_문서_ID_2건.md) | — | — | — | — |
| CR-171 | [음성 생성기 무음 기준 고치기와 무음 작업 재사용 막기](CR-171_음성_생성기_무음_기준_고치기와_무음_작업_재사용_막기.md) | — | — | — | — |
| CR-172 | [CS 상세 AI 질문 칸 위젯 파일 브라우저 허용](CR-172_CS_상세_AI_질문_칸_위젯_파일_브라우저_허용.md) | — | — | — | — |
| CR-173 | [CS 운영 이전 전용 AI 실행기와 위젯 경로](CR-173_CS_운영_이전_전용_AI_실행기와_위젯_경로.md) | — | — | — | — |
| CR-174 | [품고 API 변경 수리 워크플로우와 실행기 권한](CR-174_품고_API_변경_수리_워크플로우와_실행기_권한.md) | 신규 | Medium | — | 설계중 |
| CR-175 | [채팅 위젯 대화 기본기와 모델 고르기](CR-175_채팅_위젯_대화_기본기와_모델_고르기.md) | 신규 | Medium | — | 완료 |
| CR-176 | [음성 생성기 같은 글 다른 차례 (CR-WMS-942 의 요청)](CR-176_음성_생성기_같은_글_다른_차례_CR_WMS_942_의_요청.md) | 변경 | Low | - | 완료 |
| CR-177 | [위젯 틀 나누기와 영어 화면](CR-177_위젯_틀_나누기와_영어_화면.md) | 신규 | Medium | - | 개발기 반영(운영 반영 전) |
| CR-178 | [위젯 지난 대화 목록과 프로젝트 묶기](CR-178_위젯_지난_대화_목록과_프로젝트_묶기.md) | 신규 | Medium | - | 설계중 |
| CR-179 | [위젯 사용자 선호 기억](CR-179_위젯_사용자_선호_기억.md) | 신규 | Medium | - | 구현중 |
| CR-180 | [위젯 옆 창 문서 미리보기](CR-180_위젯_옆_창_문서_미리보기.md) | 신규 | Medium | - | 설계중 |
| CR-181 | [위젯 옆 창 문서를 대화로 고치기](CR-181_위젯_옆_창_문서를_대화로_고치기.md) | 신규 | Medium | — | 개발기 반영(운영 반영 전) |
| CR-182 | [위젯 파일 만들기 저장 내보내기 공유 링크](CR-182_위젯_파일_만들기_저장_내보내기_공유_링크.md) | 신규 | Medium | — | 설계중 |
| CR-183 | [위젯 데이터 첨부 계산 그래프 수식](CR-183_위젯_데이터_첨부_계산_그래프_수식.md) | 신규 | Medium | - | 개발기 반영(운영 반영 전) |
| CR-184 | [위젯 이미지 생성](CR-184_위젯_이미지_생성.md) | 신규 | Medium | - | 개발기 반영(운영 반영 전) |
| CR-185 | [위젯 안 승인과 거절](CR-185_위젯_안_승인과_거절.md) | 신규 | High | - | 개발기 반영(운영 반영 전) |
| CR-186 | [위젯 답 읽어주기와 실시간 음성](CR-186_위젯_답_읽어주기와_실시간_음성.md) | 신규 | Medium | - | 설계중 |
| CR-187 | [59 CS 실행기 작업 폴더를 api 와 맞추기](CR-187_59_CS_실행기_작업_폴더를_api_와_맞추기.md) | 변경 | Low | - | 개발기 반영(운영 반영 전) |
| CR-188 | [위젯 설정 전에 보낸 질문의 파일 만들기와 모델 누락](CR-188_위젯_설정_전에_보낸_질문의_파일_만들기와_모델_누락.md) | 변경 | Low | - | 개발기 반영(운영 반영 전) |
| CR-189 | [서버 도구 통로 테넌트 누락으로 cron_list 실패](CR-189_서버_도구_통로_테넌트_누락으로_cron_list_실패.md) | 결함 수정 | Medium | - | 개발기 반영(운영 반영 전) |
| CR-190 | [채팅 위젯 묶음 운영 반영 전 고칠 4건](CR-190_채팅_위젯_묶음_운영_반영_전_고칠_4건.md) | 변경 | Low | - | 완료(운영 nginx 적용, 운영 api 반영은 IR-002) |
| CR-191 | [테넌트 분당 요청 한도가 플랜과 이어지지 않는 결함](CR-191_테넌트_분당_요청_한도가_플랜과_이어지지_않는_결함.md) | 결함 수정 | Medium | - | 완료 |
| CR-192 | [CLI 실행기가 워크플로우 단계 시한을 따르지 않고 실행기 시한으로 끊는 결함](CR-192_CLI_실행기가_워크플로우_단계_시한을_따르지_않고_실행기_시한으로_끊는_결함.md) | 결함 수정 | Medium | - | 완료 |
| CR-193 | [검사 반복에 코드 대조 결과를 더하는 기능](CR-193_검사_반복에_코드_대조_결과를_더하는_기능.md) | 신규 | Medium | - | 59 반영 |
| CR-194 | [대화창 화면별 지난 대화 불러오기](CR-194_대화창_화면별_지난_대화_불러오기.md) | 신규 | High | - | 설계중 |
| CR-195 | [실행기 CLI 판 고정과 대화창 모델 넷](CR-195_실행기_CLI_판_고정과_대화창_모델_넷.md) | 변경 | Medium | - | 운영 반영 |
| CR-196 | [실행기 계정 1년 토큰과 만료 알림](CR-196_실행기_계정_1년_토큰과_만료_알림.md) | 변경 | High | - | 완료 |
| CR-197 | [http_request 연결 인증키 주소 값 싣기](CR-197_http_request_연결_인증키_주소_값_싣기.md) | — | — | — | — |
| CR-198 | [위젯 대화창 옮기기와 크기 바꾸기](CR-198_위젯_대화창_옮기기와_크기_바꾸기.md) | 신규 | Medium | - | 완료 |
| CR-199 | [워크플로우 단계에서 스킬 스크립트로 값 가공](CR-199_워크플로우_단계에서_스킬_스크립트로_값_가공.md) | 신규 | Medium | - | 설계 |
| CR-200 | https 화면에서 위젯 열기 | 결함 수정 | Low | - | 진행중 |
| CR-201 | [운영 배포가 남기는 되돌리기용 이미지가 지워지지 않아 운영 서버 디스크가 참](CR-201_운영_배포가_남기는_되돌리기용_이미지가_지워지지_않아_운영_서버_디스크가.md) | 결함 수정 | Low | - | 진행중 |
| CR-210 | [CLI 실행기에 Codex CLI 를 더해 GPT 검토관을 돌린다](CR-210_CLI_실행기에_Codex_CLI_를_더해_GPT_검토관을_돌린다.md) | 신규 | High | - | 설계중 |
| CR-211 | [소비앱별 운영 서버 배포 구조와 인계서](CR-211_소비앱별_운영_서버_배포_구조와_인계서.md) | 변경 | Medium | 운영 배포 | 진행중 |
| CR-213 | [59 Claude 모델 교체와 bp-office 계정 정비](CR-213_59_Claude_모델_교체와_bp_office_계정_정비.md) | 변경 | High | 59 설정 | 진행중 |
| CR-214 | [검사 반복의 검사 지시문이 전달되지 않는 결함](CR-214_검사_반복의_검사_지시문이_전달되지_않는_결함.md) | 변경 | High | 59 반영 예정 | 진행중 |
| CR-212 | [bp-office GPT 작업용 Codex 연결 마무리](CR-212_bp_office_GPT_작업용_Codex_연결_마무리.md) | 변경 | High | 59 반영 | 완료 |
| CR-218 | [공용 워크플로우를 하위로 부르면 자식 실행이 저장되지 않는 결함](CR-218_공용_워크플로우를_하위로_부르면_자식_실행이_저장되지_않는_결함.md) | 변경 | Medium | - | 완료 |
| CR-220 | [소비앱 관리 창구 권한](CR-220_소비앱_관리_창구_권한.md) | 변경 | High | - | 완료 |
| CR-217 | [회사 준비 창구와 회사별 AI 연결](CR-217_회사_준비_창구와_회사별_AI_연결.md) | 신규 | High | 59 반영 | 진행중 |
| CR-216 | [강제 취소 뒤 실행이 이어지고 실행기가 닫힌 CLI 를 기다리는 결함](CR-216_강제_취소_뒤_실행이_이어지고_실행기가_닫힌_CLI_를_기다리는_결함.md) | 변경 | High | 59 반영 예정 | 진행중 |
| CR-215 | [회사 시스템 연결 등록과 연결 시험](CR-215_회사_시스템_연결_등록과_연결_시험.md) | 신규 | High | 59 4db2a83a | 완료 |
| CR-209 | [59 LexFlow 허용 주소 등록과 토큰·iframe 확인](CR-209_59_LexFlow_허용_주소_등록과_토큰_iframe_확인.md) | 설정 | Low | 59 설정 | 완료 |
| CR-208 | [세션 없는 비스트림 대화의 응답 캐시가 출처를 버리고 자료를 가리지 않는 결함(CR-207 범위 밖)](CR-208_세션_없는_비스트림_대화의_응답_캐시가_출처를_버리고_자료를_가리지_않는.md) | 결함 수정 | Medium | 59 caec722d | 59 반영 |
| CR-207 | [lexflow 답에 자료가 안 붙는 결함: 검색 점수 문턱·재정렬 실패(CR-206 범위 밖)](CR-207_lexflow_답에_자료가_안_붙는_결함_검색_점수_문턱_재정렬_실패_C.md) | 결함 수정 | Low | 59 16eed55f | 59 반영 |
| CR-206 | [지식 자료 ID 토큰 결합, 사무소별 격리(LexFlow Q10)](CR-206_지식_자료_ID_토큰_결합_사무소별_격리_LexFlow_Q10.md) | 신규 + 결함 수정 | Medium | 59 fd977ac5 | 완료 |
| CR-205 | [채팅 연결 별도 요청 한도(LexFlow R6)](CR-205_채팅_연결_별도_요청_한도_LexFlow_R6.md) | 신규 | Medium | 59 0dace587 | 완료 |
| CR-204 | [대화 일괄 삭제 API 와 완전 삭제(LexFlow R3)](CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md) | 신규 | Medium | 59 a19054d3 | 완료 |
| CR-203 | [채팅창 iframe 방식 (LexFlow R1)](CR-203_채팅창_iframe_방식_LexFlow_R1.md) | 신규 | Medium | 59 90a0673a | 완료 |
| CR-202 | [채팅창 묶음: 버전 고정 주소·화면 자료 참고 구획·속성 추가(LexFlow R1·R4·R5)](CR-202_채팅창_묶음_버전_고정_주소_화면_자료_참고_구획_속성_추가_LexFlo.md) | 신규 | Medium | - | 완료 |
| CR-219 | [구독 한도 실패에 한도가 풀리는 시각을 실어 보내기](CR-219_구독_한도_실패에_한도가_풀리는_시각을_실어_보내기.md) | 변경 | Medium | - | 진행중 |
| CR-221 | [AXOPM AWS 서버에 Aimbase 설치와 axopm 테넌트 이전](CR-221_AXOPM_AWS_서버에_Aimbase_설치와_axopm_테넌트_이전.md) | 변경 | Medium | AXOPM AWS | 완료 |
| CR-222 | [코치 지시문 DB 비밀번호 기록 노출](CR-222_코치_지시문_DB_비밀번호_기록_노출.md) | 결함 수정 | High | AXOPM AWS, 59 | 완료 |
| CR-223 | [합동시험 이관 전 시험항목 6건 정리와 벤치마크 키](CR-223_합동시험_이관_전_시험항목_6건_정리와_벤치마크_키.md) | 변경 | Medium | - | 완료 보고 |
| CR-225 | [개발기 대화창 허용 주소 FlowGuard https 추가와 이관 표지 파일](CR-225_개발기_대화창_허용_주소_FlowGuard_https_추가와_이관_표지_.md) | 변경 | Low | 59 | 완료 |
| CR-226 | [워크플로우 단계에 붙인 PDF 를 잘라 넘기지 않기](CR-226_워크플로우_단계에_붙인_PDF_를_잘라_넘기지_않기.md) | 변경 | Medium | - | 완료 |
| CR-227 | [수퍼 관리자 로그인 때 사용 중인 테넌트가 하나면 바로 진입](CR-227_수퍼_관리자_로그인_때_사용_중인_테넌트가_하나면_바로_진입.md) | 변경 | Low | AXOPM AWS 4dc4ba19 | 완료 |
| CR-228 | [lexflow 실행기 계정 교체](CR-228_lexflow_실행기_계정_교체.md) | 변경 | Medium | 59 운영 설정 | 완료 보고 |
| CR-229 | 로그인하지 않았거나 로그인이 끝나면 관리 화면 대신 로그인 화면을 띄운다 | 결함 수정 | Low | 59 321a066d | 완료 |
| CR-230 | [위젯 AI 화면 조작과 안내](CR-230_위젯_AI_화면_조작과_안내.md) | 신규 | High | - | 완료 |
| CR-231 | [운영 chaws bp-office 실행기와 연결 묶음](CR-231_운영_chaws_bp_office_실행기와_연결_묶음.md) | 변경 | Medium | 운영 chaws | 완료 |
| CR-232 | [운영 chaws 사용 중단 모델 교체와 거부 계정 제외](CR-232_운영_chaws_사용_중단_모델_교체와_거부_계정_제외.md) | 변경 | Low | 운영 chaws | 완료 |
| CR-233 | [bp-office AI 대화 조회 위임 싣기](CR-233_bp_office_AI_대화_조회_위임_싣기.md) | 신규 | High | - | 완료 |
| CR-234 | [위젯 채팅 단추 끌어 옮기기](CR-234_위젯_채팅_단추_끌어_옮기기.md) | 신규 | Medium | - | 완료 |
| CR-235 | [운영 api 재기동 뒤 실행 상태 정리 (BL-010)](CR-235_운영_api_재기동_뒤_실행_상태_정리_BL_010.md) | 결함 수정 | Medium | - | 완료 |
| CR-237 | [설치 묶음의 bp-office 첫 준비](CR-237_설치_묶음의_bp_office_첫_준비.md) | 변경 | Medium | - | 완료 |
| CR-238 | [운영 chaws 실행기 계정 막힘 넘김 적용](CR-238_운영_chaws_실행기_계정_막힘_넘김_적용.md) | 변경 | Low | 운영 chaws | 완료 |
| CR-240 | [운영 chaws 문서 검색 켜기(bp-office CR-074 요청)](CR-240_운영_chaws_문서_검색_켜기_bp_office_CR_074_요청.md) | 변경 | Low | 운영 chaws | 완료 |
| CR-241 | [회사 시스템 연결 시험 실패 구분값](CR-241_회사_시스템_연결_시험_실패_구분값.md) | 변경 | Low | 59 api | 완료 |
| CR-242 | [운영 배포 되돌리기 이미지 사본 정리와 로그 상한](CR-242_운영_배포_되돌리기_이미지_사본_정리와_로그_상한.md) | 변경 | Low | 운영 chaws | 진행중 |
| CR-243 | [api 가 검색 서버 연결 실패 뒤 다시 연결하지 않는 결함](CR-243_api_가_검색_서버_연결_실패_뒤_다시_연결하지_않는_결함.md) | 결함 | Low | 운영 chaws, 개발기 59 | 완료 |
| CR-244 | [프롬프트 템플릿 조건 구간](CR-244_프롬프트_템플릿_조건_구간.md) | 변경 | Low | 개발기 59, 운영 chaws | 완료 |
| CR-245 | [회사 시스템 연결 끄기와 다시 켜기](CR-245_회사_시스템_연결_끄기와_다시_켜기.md) | 신규 | Medium | 59 api | 완료 |
| CR-246 | [채팅 단추를 처음 열 때 위젯 토큰 받기](CR-246_채팅_단추를_처음_열_때_위젯_토큰_받기.md) | 신규 | Medium | 59 api | 완료 |
| CR-247 | [bp-office 회의의 실시간 듣기와 말하기(CR-078 요청)](CR-247_bp_office_회의의_실시간_듣기와_말하기_CR_078_요청.md) | 신규 | High | 59 api, 59 관리 화면, 맥 받아쓰기 서버와 음성 엔진 | 완료 |
| CR-248 | [문서 검색 연결 끊김과 글 넣기 몰림 고치기](CR-248_문서_검색_연결_끊김과_글_넣기_몰림_고치기.md) | 결함 | Medium | 운영 chaws, 개발기 59 | 완료 |
| CR-249 | [개발기 bp-office AI 대화 연결을 계정 세 개로 돌려 쓰기](CR-249_개발기_bp_office_AI_대화_연결을_계정_세_개로_돌려_쓰기.md) | 설정 | Low | 개발기 59(연결 등록) | 완료 |
| CR-250 | [정지한 회사 다시 켜기 실패](CR-250_정지한_회사_다시_켜기_실패.md) | 결함 | Medium | 개발기 59 api | 완료 |
| CR-251 | [bp-office 운영 전환 Aimbase 운영 반영](CR-251_bp_office_운영_전환_Aimbase_운영_반영.md) | 운영 반영, 결함 | High | 운영 chaws, 개발기 59, 맥 받아쓰기 서버 | 완료 |
| CR-253 | [회의 듣기가 말하는 동안에도 말한 사람 알려 주기](CR-253_회의_듣기가_말하는_동안에도_말한_사람_알려_주기.md) | 변경 | Medium | 맥 받아쓰기 서버 | 진행중 |
| CR-254 | [맥 음성 서버 자동 시작, 회사 목록의 비밀번호 해시 제거, API 키 거절 사유 표시](CR-254_맥_음성_서버_자동_시작_회사_목록의_비밀번호_해시_제거_API_키_거절.md) | 변경, 결함 | Medium | 맥 음성 서버, platform-core, 실행기 | 진행중 |
| CR-255 | [실행기 도구 호출 실패 수정과 운영 점검](CR-255_실행기_도구_호출_실패_수정과_운영_점검.md) | 결함, 보안 | High | platform-core, tool-sdk-core | 진행중 |
| CR-256 | [실행기와 연결 이름 vmr 로 변경](CR-256_실행기와_연결_이름_vmr_로_변경.md) | 변경 | Medium | 연결, 실행기, 작업 정의 | 완료 |
| CR-257 | 도구를 쓰는 CLI 답에 모델의 생각 글이 섞여 응답 형식 요청이 다시 호출되던 결함 수정 | 결함 | Low | platform-core `ToolCallHandler`, `OrchestratorEngine` | 진행중 |
| CR-258 | [대화 토큰에 조회 위임 여러 개](CR-258_대화_토큰에_조회_위임_여러_개.md) | 변경 | Medium | platform-core 위젯 토큰, `http_request` | 완료 |
| CR-259 | [음성 합성 소리를 만드는 대로 보내기](CR-259_음성_합성_소리를_만드는_대로_보내기.md) | 신규, 결함 | High | 맥 음성 엔진, platform-core, 채팅 위젯 | 진행중 |
| CR-260 | [정형 응답을 만드는 대로 보내기](CR-260_정형_응답을_만드는_대로_보내기.md) | 신규, 결함 | Medium | platform-core 대화 스트림, 응답 중지 | 완료 |
| CR-261 | [숫자와 약어 읽는 법](CR-261_숫자와_약어_읽는_법.md) | 신규, 변경 | Medium | platform-core 음성 합성, 관리자 화면 | 진행중 |
| CR-262 | [회의 듣기의 업무 용어](CR-262_회의_듣기의_업무_용어.md) | 신규 | Low | 받아쓰기 서버 회의 듣기 | 완료 |
| CR-263 | 받아쓰기 구간별 처리 시각 기록 | 변경 | Low | 받아쓰기 서버 회의 듣기의 서버 기록 | 완료 |
| CR-264 | AXOPM AWS 서버에 AXFLOW 시험용 전용 실행기 추가 | 신규 | Low | 배포 설정, AXOPM AWS 서버 | 완료 |
| CR-265 | [워크플로우 사람 판단값 전달](CR-265_워크플로우_사람_판단값_전달.md) | 신규, 결함 | Medium | platform-core 워크플로우 승인과 재개 | 진행중 |
| CR-266 | [Claude CLI 연결 입력 토큰 집계](CR-266_Claude_CLI_연결_입력_토큰_집계.md) | 결함, 변경 | Medium | aimbase-agent 실행기 응답, platform-core 대화 응답과 워크플로우 단계 결과 | 진행중 |

---

## 변경 이력

### CR-001 | 초기 시스템 구축
- **대상 기능 ID**: PRD-001 ~ PRD-095 (전체)
- **변경 타입**: 신규
- **변경 내용**: 멀티테넌트 LLM 오케스트레이션 플랫폼 전체 구현
  - BE: Spring Boot 3.4.2, 16개 모듈, 95개 기능
  - FE: React 18, 13개 페이지
  - DB: PostgreSQL Master/Tenant, Redis, pgvector
- **변경 사유**: 신규 프로젝트 초기 구축
- **영향 모듈**: 전체
- **영향도**: High
- **영향 범위**: ALL
- **영향 설계서**: T1-1 ~ T4-8 (전체)
- **요청자**: 프로젝트 오너 | **승인자**: - | **적용 버전**: v1.0.0
- **변경 일자**: 2026-03-10

### CR-002 | Python 사이드카 아키텍처 도입
- **대상 기능 ID**: PRD-048(일부), PRD-052, PRD-053, PRD-095(일부), PY-001~PY-012(신규)
- **변경 타입**: 변경
- **변경 내용**: AI 특화 기능을 Python MCP Server로 분리하는 하이브리드 아키텍처 도입
  - RAG 파이프라인 이관: 문서 파싱(Tika→Unstructured), 청킹(고정→시맨틱), 검색(코사인→하이브리드+리랭킹)
  - PII 탐지 이관: PIIMasker(자체)→Presidio(다국어)
  - 신규 추가: 로컬 임베딩, 쿼리 변환, RAG 평가(RAGAS), LLM 출력 평가(DeepEval), 프롬프트 회귀 테스트, 출력 가드레일, 고급 에이전트(LangGraph), 임베딩 파인튜닝
  - 4개 MCP Server 구성: RAG Pipeline, Evaluation, Safety, Agent
- **변경 사유**: Python AI 생태계 활용으로 RAG 품질 향상, 품질 측정 체계 구축, PII 정확도 개선
- **영향 모듈**: RAG, 정책(PII), 오케스트레이터
- **영향도**: High
- **영향 범위**: PRD-048, PRD-052, PRD-053, PRD-095, PY-001~PY-012
- **영향 설계서**: T1-1, T1-2, T2-1, T3-1, T3-2, T3-5, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v2.0.0
- **변경 일자**: 2026-03-12

### CR-003 | MCP 클라이언트 통합 완성
- **대상 기능 ID**: PY-009, PY-010, PY-011
- **변경 타입**: 변경
- **변경 내용**: Spring Boot ↔ Python MCP Server 통합 완성
  - EvaluationService + EvaluationController: 평가 API 엔드포인트 신규 (POST /api/v1/evaluations/rag, /llm-output, /prompt-comparison)
  - 출력 가드레일(PY-010): OrchestratorEngine에 MCPSafetyClient.validateOutput() 연동, ChatResponse에 guardrail 필드 추가
  - MCPRagClientTest, MCPSafetyClientTest: 단위 테스트 추가
  - MCPClientIntegrationTest: 3개 MCP 클라이언트 라운드트립 통합 테스트 (RAG Pipeline, Safety, Evaluation)
- **변경 사유**: CR-002에서 도입한 MCP 클라이언트들의 비즈니스 로직 연동 및 테스트 커버리지 확보
- **영향 모듈**: Evaluation(신규), 오케스트레이터, RAG, 정책(Safety)
- **영향도**: High
- **영향 범위**: PY-009, PY-010, PY-011
- **영향 설계서**: T3-2, T3-5
- **요청자**: sykim | **승인자**: - | **적용 버전**: v2.1.0
- **변경 일자**: 2026-03-12

### CR-004 | Sprint 18 고급 기능 구현 완성
- **대상 기능 ID**: PY-005, PY-010, PY-011, PY-012
- **변경 타입**: 변경
- **변경 내용**: Sprint 18에서 "완료"로 표기되었으나 실제 미구현이었던 4건의 고급 기능을 구현
  - PY-005 쿼리 변환: HyDE, Multi-Query, Step-Back 전략 (RAG Pipeline MCP Server에 transform_query 도구 추가)
  - PY-010 출력 가드레일: 규칙 기반 검증 엔진 (Safety MCP Server에 validate_output_guardrails 도구 추가, topic/format/safety 규칙)
  - PY-011 고급 추론 체인: MCP Server 4 (Agent) 신규 — reflection, plan_and_execute, ReAct 패턴
  - PY-012 임베딩 파인튜닝: sentence-transformers 기반 학습 파이프라인 (RAG Pipeline MCP Server에 finetune_embeddings 도구 추가)
  - Spring MCP Client: MCPRagClient에 transformQuery/finetuneEmbeddings, MCPSafetyClient에 validateOutputGuardrails 메서드 추가
  - Docker Compose: Agent MCP Server (포트 8003) 서비스 추가
  - application.yml: agent.mcp 설정 추가
- **변경 사유**: 전체 점검에서 T1-7 "완료" 표기와 실제 코드 간 불일치 발견 — 설계 문서 정합성 확보
- **영향 모듈**: RAG(PY-005, PY-012), Safety(PY-010), Agent(PY-011, 신규)
- **영향도**: Medium
- **영향 범위**: PY-005, PY-010, PY-011, PY-012
- **영향 설계서**: T1-1(상태 갱신), T1-7(상태 확인), T4-1(검증 항목 추가)
- **요청자**: sykim | **승인자**: - | **적용 버전**: v2.2.0
- **변경 일자**: 2026-03-15

### CR-005 | 워크플로우 비주얼 스튜디오
- **대상 기능 ID**: PRD-039(생성), PRD-041(수정), FE-001~FE-005(신규)
- **변경 타입**: 변경
- **변경 내용**: 읽기 전용 워크플로우 목록/프리뷰를 UiPath 수준의 비주얼 워크플로우 빌더로 확장
  - React Flow(@xyflow/react) 기반 드래그 & 드롭 DAG 에디터
  - FE-001: 캔버스 에디터 (줌/팬/미니맵, 노드 배치, 엣지 연결)
  - FE-002: 노드 팔레트 (6개 스텝 유형 드래그 추가)
  - FE-003: 노드 설정 패널 (스텝별 config 편집)
  - FE-004: 캔버스 ↔ WorkflowRequest JSON 양방향 변환
  - FE-005: 실행 시각화 (노드별 상태 실시간 표시, 승인 인라인)
  - 라우팅 추가: /workflows/new, /workflows/:id/edit
  - FE 기술 스택 추가: @xyflow/react, dagre
- **변경 사유**: BE에 워크플로우 CRUD + DAG 엔진이 완비되어 있으나 FE에서 생성/편집 UI 부재. 사용자 관점 기능 미완성
- **영향 모듈**: 워크플로우 (FE)
- **영향도**: Medium
- **영향 범위**: PRD-039, PRD-041, FE-001~FE-005
- **영향 설계서**: T1-1, T1-2, T1-7, T2-1, T3-6, T4-1
- **요청자**: sykim | **승인자**: sykim | **적용 버전**: v2.3.0
- **변경 일자**: 2026-03-15

### CR-006 | 도구 선택 제어 (Tool Selection Control)
- **대상 기능 ID**: PRD-092(확장), PRD-096(신규), PRD-097(신규)
- **변경 타입**: 변경
- **변경 내용**: LLM에 노출할 도구를 제어하는 2가지 메커니즘 추가
  - PRD-096 컨텍스트 기반 도구 필터링 (방식 B): ToolRegistry에 ToolFilterContext 기반 getToolDefs(filter) 추가. 테넌트/태그/허용목록 기준으로 LLM에 노출할 도구 후보를 제한
  - PRD-097 도구 강제 선택 (방식 C): LLMRequest에 toolChoice 필드 추가, 각 LLMAdapter(Anthropic/OpenAI/Ollama)에서 provider별 tool_choice 파라미터 매핑 (auto/none/required/특정tool)
  - PRD-092 확장: ToolCallHandler에서 필터링된 도구 목록 + toolChoice를 LLM 호출에 전달
- **변경 사유**: 도구 수 증가 시 LLM 정확도/비용 저하 방지, 고위험 도구 노출 제어, 특정 워크플로우 스텝에서 도구 강제 필요
- **영향 모듈**: 오케스트레이터, 도구(Tool), LLM 어댑터
- **영향도**: Medium
- **영향 범위**: PRD-092, PRD-096(신규), PRD-097(신규)
- **영향 설계서**: T1-1, T1-2, T2-1, T3-6, T4-1
- **요청자**: sykim | **승인자**: sykim | **적용 버전**: v2.4.0
- **변경 일자**: 2026-03-15

### CR-007 | 구조화된 출력 (Structured Output)
- **대상 기능 ID**: PRD-001(확장), PRD-019(확장), PRD-043(확장), PRD-098~PRD-101(신규)
- **변경 타입**: 변경
- **변경 내용**: LLM 응답을 JSON Schema 기반 구조화된 포맷으로 반환하는 기능 추가
  - PRD-098 구조화된 출력 요청: ChatRequest에 `response_format` 파라미터 추가 (inline json_schema 또는 schema_id 참조)
  - PRD-099 LLM 어댑터별 구조화 출력 분기: OpenAI → `response_format: json_schema` + `strict: true`, Gemini → `responseSchema`, Claude → 시스템 프롬프트 주입 + Tool Use 역이용, Ollama → `format: "json"`
  - PRD-100 워크플로우 출력 스키마: Workflow 정의에 `output_schema` 필드 추가 — 설계 시점 스키마 바인딩, 런타임 자동 적용
  - PRD-101 워크플로우 스튜디오 스키마 편집 (FE): 노드 설정 패널에 출력 스키마 탭 추가, 등록된 스키마 드롭다운 선택/인라인 JSON Schema 에디터, 워크플로우 레벨 최종 output_schema 설정
  - PRD-001 확장: ChatResponse에 `type: "structured"` ContentBlock 추가, 구조화 응답과 텍스트 응답 분기
  - PRD-019 확장: 기존 SchemaService.validate() 재사용하여 LLM 구조화 응답 검증
  - PRD-043 확장: 워크플로우 실행 시 output_schema 자동 주입
- **변경 사유**: 채팅 외 클라이언트(폼 자동완성, RPA, 대시보드 등)가 구조화된 데이터를 필요로 함. 현재 Text 블록만 반환하여 AI 미들웨어 역할 부족. 업계 표준(OpenAI Structured Outputs, Gemini responseSchema) 대응
- **영향 모듈**: 오케스트레이터, 채팅, 스키마, 워크플로우, LLM 어댑터, 워크플로우 스튜디오(FE)
- **영향도**: High
- **영향 범위**: PRD-001, PRD-019, PRD-043, PRD-098~PRD-101(신규)
- **영향 설계서**: T1-1, T1-2, T1-7, T2-1, T3-2, T3-3, T3-6, T4-1
- **요청자**: sykim | **승인자**: sykim | **적용 버전**: v2.5.0
- **변경 일자**: 2026-03-15

### CR-008 | LLM 연결 테스트 실제 검증
- **대상 기능 ID**: PRD-008(연결 테스트)
- **변경 타입**: 버그수정
- **변경 내용**: ConnectionController.test()에서 LLM 타입 연결이 실제 API 호출 없이 무조건 성공을 반환하던 버그 수정
  - 기존: `write`/`notify` 타입이 아닌 경우 `HealthStatus(true, 0)` 하드코딩 → 항상 "연결 성공"
  - 수정: LLM 타입 연결 시 ConnectionAdapterFactory를 통해 실제 어댑터를 생성하고, 최소 토큰의 ping 요청을 전송하여 API Key 유효성 및 네트워크 연결을 검증
  - Anthropic: `Messages.create()` with max_tokens=1
  - OpenAI: `ChatCompletion.create()` with max_tokens=1
  - 응답 시간(latencyMs) 측정하여 반환
- **변경 사유**: 연결 테스트가 실제 검증 없이 성공을 반환하여, 잘못된 API Key로도 "연결 성공" 표시됨. 사용자가 채팅 시점에서야 오류를 인지하게 되는 UX 결함
- **영향 모듈**: 연결 관리(Connection)
- **영향도**: Medium
- **영향 범위**: PRD-008
- **영향 설계서**: T3-2, T4-1
- **요청자**: sykim | **승인자**: - | **적용 버전**: v2.5.1
- **변경 일자**: 2026-03-18

### CR-009 | Python 사이드카 알파 기능
- **대상 기능 ID**: PY-013~PY-022(신규)
- **변경 타입**: 변경
- **변경 내용**: Python MCP Server 4개에 알파 수준 고급 기능 10개 추가
  - PY-013 문서 파싱 도구(parse_document): unstructured 기반 PDF/DOCX/PPTX/XLSX/CSV/HTML 파싱, RAG Pipeline MCP에 도구 등록
  - PY-014 Self-RAG 자동 개선 루프(self_rag_search): 검색 품질 자동 평가 → 쿼리 재작성 → 재검색 (최대 2회 반복)
  - PY-015 컨텍스트 압축(compress_context): 쿼리와 무관한 문장 제거로 LLM 입력 토큰 절감
  - PY-016 멀티모달 임베딩(embed_multimodal): CLIP 기반 이미지+텍스트 통합 임베딩
  - PY-017 웹 스크래핑 강화(scrape_url): Playwright JS 렌더링, 사이트맵 크롤링, robots.txt 준수
  - PY-018 한국어 NER 강화: 여권번호, 사업자등록번호, 운전면허번호, 한국 주소 인식기 4종 추가
  - PY-019 한국어 독성 분류 강화: 키워드 기반 → 임베딩 유사도 기반 독성 분류 고도화
  - PY-020 RAG 평가 벤치마크 자동 생성(generate_benchmark): 지식소스 청크에서 Q&A 쌍 자동 생성
  - PY-021 임베딩 드리프트 감지(detect_embedding_drift): 임베딩 분포 변화 모니터링 및 재인덱싱 권고
  - PY-022 추론 체인 LLM 콜백 연동: 휴리스틱 → Spring 오케스트레이터 HTTP 콜백으로 실제 LLM 호출
- **변경 사유**: 경쟁 플랫폼(Dify, OpenWebUI) 대비 RAG/Safety 품질 차별화, 프로덕션급 AI 파이프라인 완성
- **영향 모듈**: RAG Pipeline(PY-013~017), Safety(PY-018~019), Evaluation(PY-020~021), Agent(PY-022)
- **영향도**: High
- **영향 범위**: PY-013~PY-022(신규)
- **영향 설계서**: T1-1, T1-2, T3-2, T3-6, T4-1
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.0.0
- **변경 일자**: 2026-03-19

### CR-010 | 플랫폼 핵심 강화
- **대상 기능 ID**: PRD-102~PRD-115(신규), PRD-048(확장), PRD-089(확장), PRD-092(확장), PRD-096(완성), PRD-097(완성), PRD-098~101(완성)
- **변경 타입**: 변경
- **변경 내용**: 프로덕션 서비스 수준으로 플랫폼 핵심 기능 10개 영역 강화
  - B1 파일 업로드 API(PRD-102): 지식소스에 멀티파트 파일 업로드, StorageService → 자동 인제스션
  - B2 대화 히스토리 DB 저장(PRD-103~105): Redis 캐시 + DB 영구 듀얼 저장, 대화 목록/상세/삭제 API
  - B3 인증/RBAC(PRD-106~108): JWT 인증 + API Key 인증, 역할 기반 접근 제어 실제 적용
  - B4 CR-006 완성(PRD-096~097): OllamaAdapter toolChoice "none" 처리 등 잔여 작업
  - B5 CR-007 완성(PRD-098~101): WorkflowEngine outputSchema 자동 주입, LlmCallStepExecutor 연동
  - B6 비용 추적 대시보드 강화(PRD-109~110): 모델별 단가 테이블, 비용 분석 차트(recharts)
  - B7 멀티모달 API 입력(PRD-111): ChatController content를 텍스트/이미지 혼합 지원, 3개 어댑터 매핑
  - B8 LLM 트레이싱(PRD-112~113): 모든 LLM 호출의 입출력/토큰/지연/비용 기록, 트레이스 조회 API
  - B9 검색 설정 CRUD 완성(PRD-055~058): RetrievalConfig ↔ VectorSearcher 실참조 연결 확인
  - B10 클라우드 스토리지 추상화(PRD-114~115): StorageService 인터페이스, Local/S3 구현체
- **변경 사유**: 경쟁 플랫폼 대비 누락된 핵심 기능(파일 업로드, 대화 영구 저장, 인증, 멀티모달) 보완, 프로덕션 운영에 필요한 트레이싱/비용 관리 체계 구축
- **영향 모듈**: RAG, 세션, 인증(신규), 채팅, 워크플로우, 오케스트레이터, LLM 어댑터, 관리, 스토리지(신규), 모니터링(FE)
- **영향도**: High
- **영향 범위**: PRD-048, PRD-055~058, PRD-089, PRD-092, PRD-096~101, PRD-102~115(신규)
- **영향 설계서**: T1-1, T1-2, T2-1, T3-2, T3-3, T3-6, T4-1
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.0.0
- **변경 일자**: 2026-03-19

### CR-011 | ClaudeCodeTool 안정화 및 확장성 개선
- **대상 기능 ID**: PRD-116~PRD-121(신규)
- **변경 타입**: 변경
- **변경 내용**: ClaudeCodeTool(빌트인 Claude Code CLI 래퍼)의 프로덕션 안정화 및 확장성 개선
  - PRD-116 CLI 옵션 동적 전달: 하드코딩된 buildCommand → `cli_options` 맵 방식 전환. 워크플로우에서 CLI 옵션을 자유롭게 지정, CLI 업데이트 시 소스 변경 불필요
  - PRD-117 에러 패턴 DB 관리: `claude_code_error_patterns` Master DB 테이블. 문자열 매칭 기반 에러 분류 (AUTH_EXPIRED, RATE_LIMIT, NETWORK, TIMEOUT, MAX_TURNS, UNKNOWN)
  - PRD-118 서킷 브레이커: 연속 3회 실패 시 OPEN(5분 차단), HALF-OPEN 재시도, 성공 1회 시 CLOSED. 원인 불명 에러 및 타임아웃 재시도 실패 시 적용
  - PRD-119 알림 연동: 인증만료/Rate limit 즉시 알림, 서킷 OPEN 시 문자 발송, 미복구 시 30분 주기 재알림. Aimbase 알림 모듈 활용
  - PRD-120 Permission/세션 관리: `--permission-mode` 워크플로우 설정 지원 (도구 승인 자동화), `--continue`/`--resume` 세션 이어가기 지원
  - PRD-121 도구 파라미터 스키마 개선: `UnifiedToolDef.inputSchema`에 자주 쓰는 옵션(model, effort, permission-mode)은 enum 정의, 나머지는 cli_options 자유 입력. FE 워크플로우 스튜디오에서 동적 폼 렌더링 지원
- **변경 사유**: Docker 환경 구동 시 다수 문제 발견(인증, 품질, 행 걸림), CLI 옵션 하드코딩으로 확장성 제한, 에러 발생 시 사용자 인지/대응 수단 부재
- **영향 모듈**: tool/builtin(ClaudeCodeTool), monitoring(서킷 브레이커), workflow(파라미터 전달), FE 워크플로우 스튜디오(도구 설정 UI)
- **영향도**: High
- **영향 범위**: PRD-116~PRD-121(신규)
- **영향 설계서**: T1-1, T1-2, T2-1, T3-2, T3-6, T4-1
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.1.0
- **변경 일자**: 2026-03-29

### CR-012 | LLM 컨텍스트 설계 보강
- **대상 기능 ID**: PRD-122~PRD-131(신규)
- **변경 타입**: 변경
- **변경 내용**: "LLM은 기억하지 않는다 — 컨텍스트 설계가 서비스다" 관점에서 5개 Gap 보강
  - PRD-122 Fallback Chain 실행기: 모델 A 실패 시 모델 B 자동 전환, 지수 백오프(1s→2s→4s)
  - PRD-123 범용 서킷 브레이커: ClaudeCodeCircuitBreaker를 일반화한 GenericCircuitBreaker, 모델별 장애 격리
  - PRD-124 의도 분류기: 규칙 기반 요청 복잡도 분류 (SIMPLE/MODERATE/COMPLEX)
  - PRD-125 Smart Model Routing: 복잡도에 따라 Haiku/Sonnet/Opus 자동 분기, routing_config DB 참조
  - PRD-126 대화 요약 생성: Haiku 모델로 이전 대화를 요약하여 컨텍스트 압축
  - PRD-127 요약 주입 및 ContextWindow 확장: 70% 토큰 도달 시 요약 트리거, 요약본 SYSTEM 뒤 주입
  - PRD-128 Exact Match 응답 캐시: SHA-256 해시 기반 Redis LLM 응답 캐시
  - PRD-129 Semantic Match 응답 캐시: 임베딩 유사도 기반 pgvector 의미적 캐시 (cosine≥0.95)
  - PRD-130 메모리 계층 분리: SYSTEM_RULES/LONG_TERM/SHORT_TERM/USER_PROFILE 4계층 구조
  - PRD-131 메모리 관리 API: 메모리 CRUD, 계층별 필터, 사용자 프로필 조회
  - DB: V23(conversation_sessions 컬럼 추가), V24(response_cache 테이블), V25(conversation_memories 테이블)
- **변경 사유**: 시중 오픈소스(Dify B+, Open WebUI C+, n8n C+) 대비 컨텍스트 설계 성숙도를 A-로 끌어올려 종합 1위 수준 달성. 특히 대화 요약(경쟁사 미보유)은 차별점, Smart Routing과 응답 캐시(Dify만 보유)는 경쟁 동등화
- **영향 모듈**: 오케스트레이터, 세션, 라우팅, 캐시(신규), 메모리(신규), Resilience(신규), LLM 어댑터
- **영향도**: High
- **영향 범위**: PRD-122~PRD-131(신규)
- **영향 설계서**: T1-1, T1-2, T2-1, T3-1, T3-2, T3-6, T4-1
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.2.0
- **변경 일자**: 2026-03-29

---

### CR-013 | API Rate Limit 방어 (TokenBucket)
- **대상 기능 ID**: BIZ-007(Rate Limiting 강화)
- **변경 타입**: 변경
- **변경 내용**: Redis 기반 분산 TokenBucket Rate Limiter 도입 및 LLM 토큰 쿼터 적용
  - **TokenBucketRateLimiter**: Redis Lua 스크립트로 원자적 INCR + EXPIRE. 키: `rl:{tenantId}:{minuteWindow}`. 분산 환경(멀티 인스턴스)에서 정확한 카운팅 보장. Redis 장애 시 fail-open(요청 허용).
  - **RateLimitFilter**: Servlet Filter(@Order -100), TenantResolver 뒤에서 실행. 테넌트별 분당 요청 수 제한. 초과 시 429 + `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `Retry-After` 헤더 반환.
  - **플랜별 RPM 기본값**: free=60, starter=300, pro=1000, enterprise=무제한(0). `subscriptions.api_rpm_limit` 컬럼으로 테넌트별 커스텀 가능.
  - **OrchestratorEngine 쿼터 적용**: chat()/chatStream() 진입 시 `QuotaService.checkLLMQuota()` 호출하여 월간 토큰 쿼터 초과 사전 거부.
  - **GlobalExceptionHandler**: QuotaExceededException → 429 Too Many Requests 매핑.
  - **DB 마이그레이션**: `V12__add_api_rpm_limit.sql` — subscriptions 테이블에 api_rpm_limit 컬럼 추가.
- **변경 사유**: 기존 Rate Limit은 정책 엔진 내 인메모리 슬라이딩 윈도우로 세션/인텐트 단위만 제한. API 레벨 테넌트별 분당 요청 제한과 월간 토큰 쿼터 사전 적용이 부재하여, 악의적/과도한 API 호출에 대한 방어와 비용 통제 불가.
- **영향 모듈**: policy(TokenBucketRateLimiter, RateLimitFilter 신규), orchestrator(OrchestratorEngine), api(GlobalExceptionHandler), domain/master(SubscriptionEntity), config(RedisConfig 활용)
- **영향도**: Medium
- **영향 범위**: BIZ-007, 전체 API 엔드포인트
- **영향 설계서**: T1-3, T3-1, T3-2
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.3.0
- **변경 일자**: 2026-04-05

---

### CR-014 | App-Tenant 3계층 멀티테넌시
- **대상 기능 ID**: PRD-신규 (App 관리, 소비앱 어드민 셀프서비스)
- **변경 타입**: 변경
- **변경 내용**: Platform → App → Tenant 3계층 멀티테넌시 아키텍처 도입
  - **App(소비앱) 계층 신설**: Master DB에 `apps` 테이블, `tenants.app_id` FK 추가
  - **App 전용 DB**: 소비앱 공통 리소스(워크플로우, 지식저장소, 프롬프트, 정책, 커넥션, 도구) 관리
  - **리소스 해석 우선순위**: Tenant 설정 > App 공통 설정 > Platform 기본값
  - **역할 분리**: 슈퍼어드민 = App 등록/관리, 소비앱 어드민 = 하위 Tenant 셀프서비스 생성/관리
  - **API 신규**:
    - `POST /api/v1/platform/apps` — 슈퍼어드민: App 등록 (App DB 자동 프로비저닝)
    - `GET/PUT/DELETE /api/v1/platform/apps/{appId}` — 슈퍼어드민: App CRUD
    - `POST /api/v1/apps/{appId}/tenants` — 소비앱 어드민: 하위 Tenant 생성
    - `GET/PUT/DELETE /api/v1/apps/{appId}/tenants/{tenantId}` — 소비앱 어드민: Tenant 관리
  - **오케스트레이터 변경**: 요청 처리 시 Tenant DB → App DB fallback 조회 로직
  - **FE**: App 관리 페이지 (슈퍼어드민), Tenant 셀프서비스 페이지 (소비앱 어드민)
  - **DB 구조**:
    - `aimbase_master` — apps, tenants(+app_id) 테이블
    - `aimbase_app_<appId>` — 소비앱 공통 리소스 DB
    - `aimbase_<tenantId>` — 테넌트 독립 DB (기존과 동일)
- **변경 사유**: 소비앱 내부 고객(하위 테넌트)별 DB 격리는 되어 있으나, 같은 소비앱 소속 테넌트들이 공통 리소스(워크플로우, 지식저장소 등)를 공유할 방법이 없음. 소비앱 어드민이 직접 하위 테넌트를 관리할 수 있는 셀프서비스 필요
- **영향 모듈**: tenant, api, orchestrator, config, domain, repository, FE(pages/platform, pages/app)
- **영향도**: High
- **영향 범위**: BIZ-003(멀티테넌시), PRD-001~095 전반 (리소스 조회 경로 변경)
- **영향 설계서**: T1-1, T2-1, T2-2, T3-1, T3-6
- **요청자**: 프로젝트 오너 | **승인자**: - | **적용 버전**: v3.4.0
- **변경 일자**: 2026-03-29

---

### CR-015 | 커넥션 그룹 Resilience + 키 관리 권한 체계
- **대상 기능 ID**: PRD-132~PRD-134(신규)
- **변경 타입**: 변경
- **변경 내용**: 커넥션 레벨 장애 대응 및 키 관리 권한 분리 체계 도입
  - **PRD-132 커넥션 그룹(Connection Group)**: 동일 프로바이더 커넥션을 그룹으로 묶어 관리. 3가지 분배 전략 지원 (PRIORITY — 우선순위 고정, ROUND_ROBIN — 순환 분산, LEAST_USED — 사용량 기반). 그룹 내 동일 adapter 타입만 허용(크로스 프로바이더 불가). Tenant DB에 `connection_groups` 테이블 신규.
    - API: `/api/v1/connection-groups` CRUD
    - `chat/completions`에 `connection_group_id` 파라미터 추가
    - FE: 커넥션 그룹 관리 페이지 (생성/편집/삭제, 멤버 드래그 정렬, 전략 선택)
  - **PRD-133 커넥션 레벨 폴백 엔진**: 그룹 내 커넥션 장애 시 자동 전환. 2단계 폴백 구조:
    - 1단계(커넥션 폴백): 같은 모델, 다른 커넥션(키)으로 시도. 전략에 따라 다음 커넥션 선택
    - 2단계(모델 폴백): 모든 커넥션 실패 시 기존 FallbackChainExecutor의 모델 폴백 발동
    - 커넥션별 GenericCircuitBreaker 인스턴스 관리
    - 커넥션별 사용 카운터(AtomicLong) — ROUND_ROBIN/LEAST_USED 전략용
  - **PRD-134 키 관리 권한 체계**: 구독 플랜에 따라 3가지 관리 모드
    - `PLATFORM_MANAGED`: 슈퍼어드민이 App DB에 커넥션 제공, 테넌트는 읽기만 (커넥션 CRUD 차단)
    - `TENANT_MANAGED`: 테넌트가 자기 DB에서 자유 관리 (현재 동작과 동일)
    - `HYBRID`: 플랫폼 제공 키(App DB) + 테넌트 자체 키(Tenant DB) 병용. 조회 시 Tenant DB 우선 → App DB fallback
    - Master DB `subscriptions`에 `connection_management_mode` 컬럼 추가
    - 커넥션 CRUD API에 모드별 권한 체크 로직 추가
- **변경 사유**: 단일 키 의존 구조는 키 만료/Rate Limit/장애 시 서비스 중단 위험. 다수 키를 확보해도 자동 전환 메커니즘 부재. 또한 SaaS 모델에서 슈퍼어드민 중앙 키 제공과 BYOK(Bring Your Own Key) 고객 자율 관리를 계약에 따라 유연하게 운영할 수 있는 구조 필요
- **영향 모듈**: llm(ConnectionAdapterFactory, FallbackChainExecutor, ModelRouter), orchestrator(OrchestratorEngine), api(ConnectionGroupController, ConnectionController 권한 체크), domain(ConnectionGroupEntity, SubscriptionEntity 확장), repository, FE(pages/connection-groups)
- **영향도**: High
- **영향 범위**: PRD-122(FallbackChain 확장), PRD-123(CircuitBreaker 확장), BIZ-003(멀티테넌시 키 관리)
- **영향 설계서**: T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.5.0
- **변경 일자**: 2026-03-30

---

### CR-016 | 공용 워크플로우 + 빌트인 도구 확장
- **대상 기능 ID**: PRD-135~PRD-138(신규)
- **변경 타입**: 변경
- **변경 내용**: 플랫폼 공용 워크플로우 아키텍처 및 파일 분석 빌트인 도구 체계 도입
  - **PRD-135 빌트인 도구 — ZipExtractTool**: ZIP 파일을 임시 디렉토리에 압축 해제. Zip Slip/Zip Bomb 방어 (경로 순회 차단, 파일당 100MB·총 10,000개 제한). 워크플로우 TOOL_CALL Step으로 사용.
  - **PRD-136 빌트인 도구 — TempCleanupTool**: ZipExtractTool이 생성한 임시 디렉토리를 안전 삭제. `aimbase-zip-` 접두사 경로만 삭제 허용 (임의 경로 삭제 차단).
  - **PRD-137 플랫폼 공용 워크플로우 (Platform Workflows)**: Master DB에 `platform_workflows` 테이블 신설. 모든 테넌트가 공용으로 사용 가능한 워크플로우 등록/조회/실행.
    - API: `/api/v1/platform/workflows` CRUD + Run (`SUPER_ADMIN` 권한)
    - WorkflowEngine에 `executePlatform()` 메서드 추가 — PlatformWorkflowEntity를 받아 기존 DAG 엔진 재사용
    - 시드 6개: 파일 분석, 코드 리뷰, 문서 생성, 텍스트 요약, 텍스트 번역, 데이터 정제
    - FE: NodePalette에 "공용 워크플로우" 섹션 동적 렌더링, 드래그&드롭으로 DAG에 삽입
  - **PRD-138 SUB_WORKFLOW StepType**: 공용 워크플로우를 서브 워크플로우로 끼워 넣는 새 StepType.
    - `SubWorkflowStepExecutor` — 공용 워크플로우의 steps를 내부적으로 위상 정렬 + 순차 실행
    - 부모 워크플로우의 DAG에서 하나의 노드로 표현 (입출력만 연결)
    - 공용 워크플로우 업데이트 시 자동 반영 (참조 실행, 복사 아님)
    - config: `{"workflow_id": "file-analysis", "input": {"zip_path": "{{input.zip_path}}", "prompt": "..."}}`
    - FE: WorkflowStudio에서 `sub_workflow` 노드 드롭 시 `workflow_id` 자동 설정
  - **DB 마이그레이션**:
    - `V9__create_platform_workflows.sql` — Master DB에 `platform_workflows` 테이블
    - `V10__seed_platform_workflows.sql` — 시드 6개 (file-analysis, code-review, doc-generation, text-summarize, text-translate, data-transform)
- **변경 사유**: 테넌트별 워크플로우만 존재하여 "파일 업로드 → Claude Code 분석" 같은 범용 파이프라인을 각 테넌트마다 중복 등록해야 했음. 공용 워크플로우를 플랫폼 레벨로 제공하고, SUB_WORKFLOW로 기존 DAG에 끼워 넣을 수 있게 하여 재사용성 확보
- **영향 모듈**: tool/builtin(ZipExtractTool, TempCleanupTool), workflow(SubWorkflowStepExecutor, WorkflowEngine, WorkflowStep), api(PlatformWorkflowController), domain/master(PlatformWorkflowEntity), repository/master(PlatformWorkflowRepository), FE(NodePalette, WorkflowNode, WorkflowStudio, platformWorkflows API/hook)
- **영향도**: High
- **영향 범위**: BIZ-009(워크플로우 DAG 확장), PRD-135~138(신규)
- **영향 설계서**: T1-2, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.6.0
- **변경 일자**: 2026-03-31

---

### CR-017 | FlowGuard Agent 범용 도구 확장
- **대상 기능 ID**: PRD-163~PRD-166(신규)
- **변경 타입**: 변경
- **변경 내용**: 기존 FlowGuard Agent(flowguard-agent.jar, Playwright 전담)에 범용 로컬 도구를 추가하여 단일 데몬으로 통합
  - **PRD-139 Agent 범용 도구 프레임워크**: WebSocket ASSIGN_TASK 프로토콜에 `taskType` 분기 추가. `"playwright"` (기존) 또는 `"tool"` (범용 도구). ToolDispatcher가 toolName으로 적절한 실행기에 위임.
    - 설정: `agent-config.json` (allowedPaths, allowedCommands, 타임아웃)
    - 보안: PathValidator(경로 화이트리스트, 심볼릭 링크 차단), CommandSanitizer(명령 화이트리스트, Docker 위험 플래그 차단)
  - **PRD-140 Claude CLI 도구**: 로컬 소스코드 대상 Claude CLI 실행 (도구 수준, 오케스트레이션 아님). FlowGuard가 직접 호출 — Aimbase를 경유하지 않음.
    - 도구: `claude_execute` (프로젝트 경로 + 프롬프트 → 결과)
    - CLAUDE_CONFIG_DIR 멀티 계정 지원
  - **PRD-141 파일시스템 도구**: 로컬 파일 읽기/쓰기/목록/검색. allowedPaths 화이트리스트로 접근 범위 제한.
    - 도구: `file_read`, `file_write`, `file_list`, `file_search`
  - **PRD-142 Docker/Git/Shell 도구**: 로컬 Docker, Git, 셸 명령 실행.
    - `docker_exec`, `docker_logs`, `docker_ps` — 컨테이너 관리
    - `git_status`, `git_diff`, `git_log` — 소스 이력 조회
    - `shell_exec` — 화이트리스트 명령만 허용 (npm, gradle, mvn 등)
  - **아키텍처 결정**:
    - 범용 도구는 AI 오케스트레이션이 아닌 **도구 수준** 실행 — Aimbase 경유 불필요
    - FlowGuard가 WebSocket으로 직접 Agent에 요청 → Agent가 로컬에서 실행 → 결과 반환
    - Aimbase 컨테이너 내 Claude CLI는 별도 유지 (컨테이너 내부 작업용)
- **변경 사유**: 사이드카 제거 후 원격 PC의 로컬 자원(소스코드, Docker, git)에 접근하는 도구 부재. FlowGuard Agent가 이미 Playwright 데몬으로 존재하므로, 여기에 범용 도구를 추가하여 데몬 관리 포인트를 1개로 유지
- **영향 모듈**: flowguard/agent (FlowGuardAgent, AgentWebSocketClient, tool/*, util/*)
- **영향도**: High
- **영향 범위**: PRD-163~PRD-166(신규)
- **영향 설계서**: T1-1, T2-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v3.7.0
- **변경 일자**: 2026-04-01

---

### CR-029 | Aimbase 1단계 고도화 — Native Tool + Session Meta + Context Assembly + Runtime 재배치
- **대상 기능 ID**: PRD-167 ~ PRD-185, FE-011 ~ FE-014
- **변경 타입**: 변경
- **변경 내용**: ClaudeTool 내부에 묻혀 있는 도구·세션·컨텍스트·실행 흐름의 통제권을 Aimbase 상위 레이어로 끌어올림
  - Tool Contract 표준화: EnhancedToolExecutor, ToolContext, ToolResult, ToolContractMeta
  - Workspace Guard: WorkspacePolicy, WorkspacePolicyEngine (3단계 정책 계층)
  - Native Tool 9종: FileRead, Glob, Grep, WorkspaceSnapshot, PathInfo, StructuredSearch, DocumentSectionRead, SafeEdit, PatchApply
  - Session Meta: scope_type, runtime_kind, workspace_ref, parent_session_id + tool_execution_log
  - Context Assembly: ContextAssemblyEngine, Context Recipe, 10개 Source Provider, Budget/Priority/Freshness/Dedup, AssemblyTrace
  - Runtime Adapter: RuntimeAdapter, RuntimeRegistry, ClaudeTool STATELESS/PERSISTENT mode, selectionReason 로그
  - Domain Pack: DomainAppConfig (도메인별 기본 recipe/tool allowlist/runtime)
  - FE: Sessions, ContextRecipes, DomainConfigs 페이지 + WorkflowStudio Tool 통합
- **변경 사유**: Aimbase를 도메인 앱용 AI 운영 레이어로 재정렬. ClaudeTool 실행 래퍼 → 상위 통제 구조로 전환
- **영향 모듈**: Tool, Session, Context, Orchestrator, Runtime, Workflow, FE 전체
- **영향도**: High
- **영향 범위**: PRD-167 ~ PRD-185, FE-011 ~ FE-014
- **영향 설계서**: T1-1, T1-3, T2-1, T2-2, T3-1, T3-2, T3-3, T3-4
- **요청자**: sykim | **승인자**: - | **적용 버전**: v4.0.0
- **변경 일자**: 2026-04-06

### CR-030 | Aimbase 2단계 고도화 — Hook Architecture + Extended Thinking + Agent Isolation + 압축 전략 강화
- **대상 기능 ID**: PRD-186 ~ PRD-210 (신규 할당)
- **변경 타입**: 변경
- **변경 내용**: openclaude 벤치마킹 기반 플랫폼 기능 격차 해소 (6 Phase)
  - **Phase 1 — Extended Thinking**: ContentBlock.Thinking sealed 서브타입 추가, TokenUsage에 thinking 토큰 필드, ModelConfig에 extendedThinking/thinkingBudgetTokens 필드, AnthropicAdapter thinking 파라미터 빌드 + ThinkingBlock 응답 파싱
  - **Phase 2 — Hook Architecture**: HookEvent enum(9+ 이벤트: PreToolUse, PostToolUse, UserPromptSubmit, SessionStart/End, PreCompact/PostCompact, PermissionRequest/Denied), HookInput/HookOutput/HookDecision 모델, HookRegistry + HookExecutor + HookDispatcher, ToolCallHandler에 PreToolUse/PostToolUse 삽입, OrchestratorEngine에 UserPromptSubmit/SessionStart/End 삽입
  - **Phase 3 — Permission AUTO Mode**: PermissionLevel.AUTO 추가, PermissionClassifier(요청 내용 기반 자동 권한 분류), PermissionRule(도구명 패턴 → 권한 매핑), EnhancedToolExecutor 도구별 최소 권한 검증
  - **Phase 4 — Memory Scope**: MemoryScope enum(PRIVATE/TEAM/GLOBAL), ConversationMemoryEntity에 scope/teamId 필드, TeamMemoryService, 컨텍스트 주입 우선순위(PRIVATE > TEAM > GLOBAL), Flyway 마이그레이션
  - **Phase 5 — 압축 보정 전략 강화**: CompactionStrategy enum(SNIP/MICRO/AUTO/SESSION_MEMORY/BLOCK), CompactionState/CompactionThresholds 모델, SessionMemoryCompactionService, ContextWindowManager 5전략 재구성, blocking limit + 환경변수 override
  - **Phase 6 — Subagent + Worktree Isolation**: SubagentRequest/Result/Context 모델, SubagentRunner(포그라운드 CompletableFuture + 백그라운드 Virtual Thread), WorktreeManager(git worktree add/remove), WorkflowEngine AGENT_CALL 스텝 타입, AgentOrchestrator(병렬 에이전트 조율)
- **변경 사유**: openclaude 전수 비교 결과 aimbase 플랫폼 레벨에서 누락된 핵심 메커니즘 식별. 훅 시스템(확장성), Extended Thinking(추론 품질), 에이전트 격리(안전성), 압축 전략(장시간 세션) 등 엔터프라이즈 플랫폼 필수 기능 확보
- **영향 모듈**: Hook(신규), Agent(신규), LLM(ContentBlock/TokenUsage/AnthropicAdapter), Tool(PermissionLevel/PermissionClassifier), Session(MemoryScope/CompactionStrategy), Orchestrator, Workflow, Context
- **영향도**: High
- **영향 범위**: PRD-186 ~ PRD-210
- **영향 설계서**: T1-1, T2-1, T2-2, T3-1, T3-2, T3-3
- **요청자**: sykim | **승인자**: - | **적용 버전**: v4.1.0
- **변경 일자**: 2026-04-07

---

### CR-031 | 성능/퀄리티 메커니즘 6 Phase
- **대상 기능 ID**: PRD-211 ~ PRD-216 (신규)
- **변경 타입**: 변경
- **변경 내용**: openclaude 벤치마킹 기반 LLM 출력 품질 및 비용 최적화 메커니즘 6종
  - **PRD-211 Post-Compact Recovery**: 압축 후 최근 참조 파일 5개 + 장기 메모리 자동 재주입 (50K 토큰 예산)
  - **PRD-212 MICRO_COMPACT 0비용**: Haiku 호출 없이 마커 대체로 MICRO_COMPACT 수행
  - **PRD-213 Extract Memories 자동화**: 대화 5턴 이상 시 Haiku로 메모리 자동 추출 + 중복 판정
  - **PRD-214 Adaptive Thinking**: ThinkingMode(DISABLED/ENABLED/ADAPTIVE) + Claude 4.6+ 분기
  - **PRD-215 Tool Result 축약**: 도구별 축약 전략 레지스트리
  - **PRD-216 Agent 진행 요약**: 30초 주기 서브에이전트 progressSummary SSE 푸시
- **변경 사유**: 장시간 대화 품질 급락 방지 + 불필요한 LLM 비용 절감
- **영향 모듈**: Session(압축), Memory(자동추출), LLM(Adaptive Thinking), Tool(축약), Agent(진행요약)
- **영향도**: High
- **영향 범위**: PRD-211 ~ PRD-216, BIZ-046 ~ BIZ-049
- **영향 설계서**: T1-1, T1-3, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v5.0.0
- **변경 일자**: 2026-04-08

---

### CR-032 | 프로바이더 확장 6 Phase
- **대상 기능 ID**: PRD-217 ~ PRD-221 (신규)
- **변경 타입**: 변경
- **변경 내용**: LLM 프로바이더 3개 추가 + 에이전트별 라우팅 + FE 동적 폼
  - **PRD-217 OpenAI Compatible shim**: Chat Completions API 호환 범용 어댑터 (DeepSeek/Groq/Mistral 등)
  - **PRD-218 AWS Bedrock**: Bedrock Runtime SDK 프록시 모드
  - **PRD-219 Google Vertex AI**: Vertex AI Prediction API 프록시 모드
  - **PRD-220 에이전트별 라우팅**: SubagentRequest.preferredConnectionId로 ModelRouter 우회
  - **PRD-221 FE Connection 폼 확장**: adapter별 동적 config 필드 렌더링
- **변경 사유**: 엔터프라이즈 환경에서 Bedrock/Vertex 필수. OpenAI 호환 서비스 통합 필요
- **영향 모듈**: LLM(어댑터 3개), Agent(라우팅), FE(Connection 폼)
- **영향도**: High
- **영향 범위**: PRD-217 ~ PRD-221, BIZ-050 ~ BIZ-051
- **영향 설계서**: T1-1, T1-3, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v5.0.0
- **변경 일자**: 2026-04-08

---

### CR-033 | 에이전트 구조적 사고 체계 — Plan Mode + Todo + Task 관리
- **대상 기능 ID**: PRD-222 ~ PRD-227 (신규), FE-015 (신규)
- **변경 타입**: 변경
- **변경 내용**: LLM 에이전트의 구조적 사고를 지원하는 도구 10종 + FE 대시보드
  - **PRD-222 EnterPlanModeTool**: 계획 모드 진입 — PlanEntity 생성, ToolFilterContext readOnlyMode 활성화, 쓰기 도구 자동 차단
  - **PRD-223 ExitPlanModeTool**: 계획 모드 종료 — steps 확정, planModeActive 해제, 실행 단계 전환
  - **PRD-224 VerifyPlanExecutionTool**: 계획 대비 실행 검증 — step별 결과 매칭, 완료율 산출, 미완료 gap 식별
  - **PRD-225 TodoWriteTool**: 세션 체크리스트 — 전체 교체 방식 CRUD, Redis 캐시 + DB 영속
  - **PRD-226 Task Create/Get/List**: SubagentRunner 래핑 태스크 생성·조회·목록 3종
  - **PRD-227 Task Update/Output/Stop**: 태스크 수정, 대용량 출력 별도 저장, 실행 중 태스크 중지 3종
  - **FE-015 Plan/Todo/Task 대시보드**: 세션 상세 화면에 3개 탭 패널 추가
  - **DB 추가**: plans, todos 2개 테이블 신규. subagent_runs에 task_description/priority/large_output 3개 컬럼 추가
  - **BIZ 규칙 추가**: BIZ-052(Plan 읽기전용), BIZ-053(세션당 Plan 1개), BIZ-054(Plan FSM), BIZ-055(Todo 전체교체), BIZ-056(Task 5개 제한)
- **변경 사유**: openclaude 전수 비교에서 식별된 높은 우선순위 Tool 누락. 복잡한 요청에서 "바로 코드 쓰기" 대신 "탐색→계획→실행→검증" 구조적 사고 가능. 멀티스텝 워크플로우와 서브에이전트 시나리오에서 에이전트 출력 품질 구조적 향상
- **영향 모듈**: Tool(도구 10종), Agent(PlanService, TodoService), Session(planModeActive), Domain(PlanEntity, TodoEntity), FE(SessionDetail 확장)
- **영향도**: High
- **영향 범위**: PRD-222 ~ PRD-227, FE-015, BIZ-052 ~ BIZ-056
- **영향 설계서**: T1-1, T1-3, T1-7, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.1.0
- **변경 일자**: 2026-04-08

---

### CR-034 | 멀티에이전트 협업 완성 — SendMessage + Built-in Agent 5타입 + Hook 14개
- **대상 기능 ID**: PRD-228 ~ PRD-233 (신규), FE-016 (신규)
- **변경 타입**: 신규
- **변경 내용**: 멀티에이전트 협업을 위한 메시지 통신 + 에이전트 타입 체계 + Hook 확장
  - **SendMessageTool**: 에이전트간 1:1/브로드캐스트 메시지
  - **AgentMessageBus**: 메시지 큐 + 라우팅
  - **Built-in Agent 5타입**: GENERAL/PLAN/EXPLORE/GUIDE/VERIFICATION
  - **AgentTypeRegistry**: 에이전트 타입 중앙 관리
  - **HookEvent 14개 추가**: Notification, Stop, StopFailure, Setup, TeammateIdle, TaskCreated, TaskCompleted, Elicitation, ElicitationResult, ConfigChange, WorktreeCreate, WorktreeRemove, InstructionsLoaded, CwdChanged
  - **FE MessagePanel 컴포넌트**
- **변경 사유**: 멀티에이전트 시나리오에서 에이전트간 협업 통신 및 역할 기반 실행 체계 필요
- **영향 모듈**: Agent, Hook, Tool, Workflow, FE
- **영향도**: High
- **영향 범위**: PRD-228 ~ PRD-233, FE-016
- **영향 설계서**: T1-1, T1-3, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.0.0+
- **변경 일자**: 2026-04-08

---

### CR-035 | Tool/Policy 확장성·자동화 — ScheduleCron + SkillTool + Firecrawl + 도메인 필터링
- **대상 기능 ID**: PRD-234 ~ PRD-240 (신규), FE-017 (신규)
- **변경 타입**: 변경
- **변경 내용**: 갭 분석 기반 tool/ + policy/ 패키지 미구현 기능 추가 (6 Phase)
  - **PRD-234 Cron 스케줄 엔진**: CronScheduleManager (Spring TaskScheduler 래핑), scheduled_jobs 테이블, 서버 기동 시 active job 로드, TenantContext 내 워크플로우/도구 실행
  - **PRD-235 ScheduleCronTool + CronListTool + CronDeleteTool**: LLM이 자율적으로 Cron 작업 CRUD. 테넌트당 50개 제한, 최소 1분 간격, 3회 실패 시 비활성화
  - **PRD-236 ToolSearchTool**: ToolContractMeta의 tags/capabilities/description 키워드 검색. ToolRegistry.searchTools() 메서드 추가
  - **PRD-237 SkillTool**: 재사용 가능한 프롬프트+도구 조합 경량 실행. skills 테이블, 단일 LLM 호출 (워크플로우와 차별점)
  - **PRD-238 Python 사이드카 Firecrawl 어댑터**: scraper.py에 firecrawl 모드 추가, firecrawl-py 의존성, Self-hosted 지원, API Key 미설정 시 js_render 폴백
  - **PRD-239 BE 지식소스 Firecrawl 모드**: KnowledgeSource.crawl_mode 필드, IngestionPipeline 분기, FE 크롤링 모드 선택
  - **PRD-240 PolicyEngine 도메인 필터링**: DOMAIN_FILTER 규칙 타입 신규, allowed_domains/blocked_domains, ALLOWLIST/BLOCKLIST 모드, 와일드카드 서브도메인
  - **FE-017 관리 UI**: 스케줄 모니터링 탭, 도구 탐색 패널, 스킬 관리 페이지, 정책 도메인 필터 UI
  - **DB**: V20__cr035_scheduled_jobs.sql (Master), V44__cr035_skills.sql (Tenant)
  - **BIZ 규칙**: BIZ-057~065 (스케줄 제한, 스킬 규칙, Firecrawl 폴백, 도메인 필터링)
- **변경 사유**: openclaude 갭 분석에서 식별된 중간 우선순위 Tool 누락 + 정책 엔진 확장. 자동화(Cron), 확장성(Skill/ToolSearch), 웹 소스 품질(Firecrawl), 보안(도메인 필터) 4개 축 강화
- **영향 모듈**: Tool(도구 5종 신규), Policy(DOMAIN_FILTER), RAG(Firecrawl), Python 사이드카(scraper), Workflow(CronScheduleManager), FE(4개 페이지/패널)
- **영향도**: High
- **영향 범위**: PRD-234 ~ PRD-240, FE-017, BIZ-057 ~ BIZ-065
- **영향 설계서**: T1-1, T1-3, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.2.0
- **변경 일자**: 2026-04-08

---

### CR-036 | 프롬프트 외부화 + 영문 전환 + OpenClaude 프롬프트 전수 포팅
- **대상 기능 ID**: PRD-249 ~ PRD-264 (신규), FE-020 ~ FE-021 (신규)
- **변경 타입**: 변경
- **변경 내용**: Java/Python 소스에 하드코딩된 시스템 프롬프트 25개를 DB 외부화하고, OpenClaude 원본 70+개 프롬프트를 전수 포팅 (10 Phase)
  - **PRD-249 prompt_templates 테이블**: Tenant DB V46 마이그레이션. key+version 복합키, category/name/template/variables/language/is_system 컬럼. Caffeine 캐시 → DB → resources/prompts/*.txt 3단계 폴백
  - **PRD-250 PromptTemplateService**: getTemplate/render/getTemplateOrFallback/bulkLoad 핵심 메서드. Caffeine 로컬 캐시 (5분 TTL, 200개). {{variable}} 치환 렌더링
  - **PRD-251 PromptTemplateController**: `/api/v1/prompt-templates` CRUD + render + bulk API
  - **PRD-252 기존 Java 프롬프트 외부화**: AgentType(5), ContextAssemblyEngine(1), RAGService(1), LlmCallStepExecutor(5), ImageAnalysisTool(1), TranslationTool(1), ConversationSummarizer(2), MemoryAutoExtractService(1), Adapter(2) — 한글→영문 전환 포함
  - **PRD-253 시드 마이그레이션**: V47 시드 데이터 INSERT (25개 영문 프롬프트 기본값)
  - **PRD-254 Python PromptTemplateClient**: httpx 기반 BE API 벌크 로드 + 메모리 캐시. 실패 시 로컬 파일 폴백
  - **PRD-255 Python 프롬프트 외부화**: query_transformer(3), contextual_chunker(1), evaluator(3) — 한글→영문 전환
  - **PRD-256 OpenClaude Core 시스템 프롬프트**: prompts.ts(914줄) 기반 core.* 카테고리 10+개. ContextAssemblyEngine 모듈별 조립으로 리팩토링
  - **PRD-257 OpenClaude Tool 프롬프트 Part 1**: BashTool(369줄), AgentTool(287줄), TodoWriteTool(184줄) 등 주요 도구 8개
  - **PRD-258 OpenClaude Tool 프롬프트 Part 2**: FileRead/Edit/Write, Grep, Glob, WebFetch/Search 등 나머지 28개
  - **PRD-259 OpenClaude 서비스 프롬프트**: extractMemories, SessionMemory, compact, MagicDocs 등 6개
  - **PRD-260 동적 프롬프트 조립 엔진**: systemPromptSections.ts 기반 동적 조립. 언어/MCP/Git/출력스타일 등 런타임 섹션
  - **FE-020 프롬프트 템플릿 관리 화면**: 목록/편집/카테고리 필터. is_system=true 삭제 불가
  - **FE-021 프롬프트 테스트 패널**: 변수 입력 → 렌더링 프리뷰 + 토큰 추정
  - **DB**: V46__cr036_prompt_templates.sql, V47__cr036_seed_prompts.sql (Tenant)
  - **BIZ 규칙**: BIZ-070(프롬프트 3단계 폴백), BIZ-071(시스템 프롬프트 삭제 불가), BIZ-072(프롬프트 캐시 TTL 5분)
- **변경 사유**: 프롬프트 하드코딩으로 수정 시 재배포 필수, 한글 프롬프트 토큰 비용 2~3배, 런타임 A/B 테스트 불가. OpenClaude 대비 Tool별 프롬프트 세분화 부족 (103줄 통합 vs 36개 개별)
- **영향 모듈**: Context(ContextAssemblyEngine 리팩토링), Agent(AgentType), RAG(RAGService), Workflow(LlmCallStepExecutor), Tool(ImageAnalysis/Translation), Session(Summarizer/MemoryExtract), LLM(Adapter), Python(query_transformer/chunker/evaluator), FE(신규 2개 페이지)
- **영향도**: High
- **영향 범위**: PRD-249 ~ PRD-260, FE-020 ~ FE-021, BIZ-070 ~ BIZ-072
- **영향 설계서**: T1-1, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.5.0
- **변경 일자**: 2026-04-08

---

### CR-037 | 핵심 도구 네이티브화 — BashTool + FileWriteTool + WebSearchTool + SuggestBackgroundPR
- **대상 기능 ID**: PRD-241 ~ PRD-244 (신규), FE-018 (신규)
- **변경 타입**: 변경
- **변경 내용**: ClaudeCodeTool 경유 없이 직접 실행 가능한 핵심 도구 4종 네이티브 구현
  - **PRD-241 BashTool**: ProcessBuilder 기반 셸 명령 실행, 위험 명령 차단 목록, 타임아웃 120초, stdout/stderr 분리 캡처, WorkspaceResolver 작업 디렉토리 제한
  - **PRD-242 FileWriteTool**: 신규 파일 생성 (SafeEditTool 보완), 부모 디렉토리 자동 생성, 기존 파일 덮어쓰기 경고, WorkspacePolicyEngine 경로 검증
  - **PRD-243 WebSearchTool**: Tavily API 우선 + DuckDuckGo HTML 폴백, Connection 테이블에서 API Key 조회, title/url/snippet 구조화 반환
  - **PRD-244 SuggestBackgroundPR**: Git 커밋 + GitHub PR 자동 생성, ProcessBuilder git 명령, GitHub REST API, Connection에서 토큰 조회
  - **FE-018**: 기존 도구 목록에 자동 노출 (ToolRegistry 기반, 별도 페이지 불필요)
- **변경 사유**: ClaudeCodeTool 경유 시 프로세스 오버헤드(subprocess + CLI), 인증 의존성(Anthropic API Key), lineage 추적 불가, 정책 엔진 우회 등 4가지 문제 해소. openclaude 갭 분석 핵심 4개 항목
- **영향 모듈**: Tool(도구 4종 신규), FE(도구 목록 자동 노출)
- **영향도**: High
- **영향 범위**: PRD-241 ~ PRD-244, FE-018
- **영향 설계서**: T1-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.3.0
- **변경 일자**: 2026-04-08

---

### CR-038 | 에이전트 자율성 강화 — MCP 리소스 탐색·읽기 + 이벤트 트리거 + 세션 브리핑
- **대상 기능 ID**: PRD-245 ~ PRD-248 (신규), FE-019 (신규)
- **변경 타입**: 변경
- **변경 내용**: 에이전트가 사람 개입 없이 자율적으로 MCP 리소스 탐색·읽기, 이벤트 기반 즉시 트리거, 세션 이전 작업 브리핑을 수행하는 도구 4종 + FE 확장
  - **PRD-245 ListMcpResourcesTool**: 연결된 MCP 서버의 리소스 목록 탐색. MCPServerClient.listResources() 호출. server_id 선택적 필터. 리소스 URI/name/description/mimeType 반환
  - **PRD-246 ReadMcpResourceTool**: MCP 리소스 URI로 직접 읽기. MCPServerClient.readResource() 호출. text/blob 콘텐츠 반환. 대용량 텍스트 32KB 트렁케이션
  - **PRD-247 RemoteTriggerTool**: 이벤트 기반 워크플로우/도구 즉시 실행. CronScheduleManager의 executeJob 로직 재사용. Cron(주기적)과 보완. trigger_reason 감사 기록
  - **PRD-248 BriefTool**: 세션 이전 작업 요약 생성. SessionStore에서 최근 메시지 로드 → LLM 호출로 요약. session_briefs 테이블 캐시. 메모리 시스템과 용도 차별화 (Brief=세션 즉시 요약, Memory=장기 저장)
  - **FE-019 세션 브리핑 패널**: 세션 상세 화면에 Brief 탭 추가. 이전 세션 요약 표시 + 수동 생성 버튼
  - **DB**: V45__cr038_session_briefs.sql (Tenant) — session_briefs 테이블
  - **BIZ 규칙**: BIZ-066(MCP 리소스 읽기 32KB 트렁케이션), BIZ-067(RemoteTrigger 분당 10회 제한), BIZ-068(Brief 캐시 TTL 1시간), BIZ-069(Brief 생성 시 최근 50개 메시지 사용)
- **변경 사유**: openclaude 갭 분석에서 식별된 에이전트 자율성 관련 4개 도구. MCP 리소스 탐색은 UI(사람용)와 Tool(에이전트용) 용도 분리 필요. Brief는 Memory와 다른 용도(세션 즉시 복원 vs 장기 저장). RemoteTrigger는 Cron(주기적)과 보완적(이벤트 기반 즉시)
- **영향 모듈**: Tool(도구 4종 신규), MCP(MCPServerClient 리소스 메서드 추가), Session(BriefService), FE(세션 상세 확장)
- **영향도**: High
- **영향 범위**: PRD-245 ~ PRD-248, FE-019, BIZ-066 ~ BIZ-069
- **영향 설계서**: T1-1, T1-3, T1-7, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.4.0
- **변경 일자**: 2026-04-08

---

### CR-039 | 고급 확장 도구 — Swarm 팀 협업 + Notebook 편집 + LSP 코드 분석
- **대상 기능 ID**: PRD-265 ~ PRD-268 (신규), FE-022 (신규)
- **변경 타입**: 변경
- **변경 내용**: openclaude 갭 분석 최종 잔여 4개 도구 — Swarm 팀 협업, Notebook 편집, LSP 코드 분석 (4 Phase)
  - **PRD-265 TeamCreateTool**: Swarm 패턴 동적 팀 생성. 팀 이름, 목적, 멤버 에이전트(AgentType + 역할) 정의. 세션 스코프 휘발성 (Redis 캐시 + teams 테이블 기록용). AgentOrchestrator.runParallel()로 팀 멤버 병렬 실행. 팀 내 에이전트간 SendMessageTool 통신 자동 활성화. 팀당 최대 5명 멤버 제한
    - 입력: `{"name": "code-review-team", "objective": "PR #42 리뷰", "members": [{"agent_type": "EXPLORE", "role": "코드 탐색"}, {"agent_type": "VERIFICATION", "role": "테스트 검증"}]}`
    - 출력: `{"team_id": "...", "members": [...], "status": "ACTIVE"}`
    - TeamService: 팀 CRUD + 멤버 관리 + 상태 추적 (ACTIVE/COMPLETED/DISSOLVED)
    - teams 테이블 (Tenant DB): id, session_id, name, objective, status, members(JSONB), created_at, dissolved_at
  - **PRD-266 TeamDeleteTool**: 팀 해체. 실행 중 멤버 에이전트 graceful stop (SubagentLifecycleManager 활용). 팀 상태 DISSOLVED로 전환. Redis 캐시 삭제 + DB 기록 유지
    - 입력: `{"team_id": "...", "reason": "리뷰 완료"}`
    - 출력: `{"team_id": "...", "status": "DISSOLVED", "members_stopped": 3}`
  - **PRD-267 NotebookEditTool**: Jupyter Notebook(.ipynb) 셀 CRUD. .ipynb는 JSON 구조이므로 Java 직접 편집 (Python sidecar 불필요). nbformat v4 호환. 5가지 작업 지원:
    - `add_cell`: 지정 위치에 code/markdown 셀 추가. execution_count 자동 관리
    - `edit_cell`: 기존 셀 소스 교체 (인덱스 또는 셀 ID 지정)
    - `delete_cell`: 셀 삭제
    - `move_cell`: 셀 순서 변경
    - `read_cell`: 특정 셀 또는 전체 노트북 읽기
    - WorkspacePolicyEngine 경로 검증 (허용된 워크스페이스 내 .ipynb만 편집)
    - 셀 출력(outputs) 보존 — 편집 시 기존 출력 유지, 명시적 clear 옵션 제공
    - 최대 노트북 크기 10MB 제한
  - **PRD-268 LSPTool**: Language Server Protocol 클라이언트 — 핵심 3개 기능만 초기 구현
    - `definition`: 심볼 정의 위치 추적 (textDocument/definition)
    - `references`: 심볼 참조 위치 목록 (textDocument/references)
    - `hover`: 심볼 타입 정보 조회 (textDocument/hover)
    - LSPClientManager: 언어별 Language Server 프로세스 관리 (Java → Eclipse JDT LS, TypeScript → typescript-language-server, Python → pylsp)
    - JSON-RPC 2.0 통신 (stdin/stdout). ProcessBuilder로 LS 프로세스 기동
    - Lazy 초기화: 첫 요청 시 해당 언어 LS 기동 + initialize 핸드셰이크. 5분 미사용 시 자동 종료
    - 입력: `{"action": "definition", "file_path": "src/Main.java", "line": 42, "character": 15}`
    - 출력: `{"uri": "file:///src/Service.java", "range": {"start": {"line": 10, "character": 4}, ...}}`
    - 세션 스코프: 세션 종료 시 모든 LS 프로세스 정리
    - 지원 언어: java, typescript, python (초기). 설정으로 확장 가능
  - **FE-022 팀 관리 + 도구 상태 UI**:
    - 세션 상세 화면에 Teams 탭 추가: 활성 팀 목록, 멤버 상태, 팀 생성/해체 이력
    - 도구 목록 페이지에 LSP 상태 표시: 언어별 LS 프로세스 상태 (IDLE/RUNNING/ERROR)
  - **DB**: V48__cr039_teams.sql (Tenant) — teams 테이블
  - **BIZ 규칙**: BIZ-073(팀당 멤버 최대 5명), BIZ-074(세션당 활성 팀 최대 3개), BIZ-075(Notebook 최대 10MB), BIZ-076(LSP 프로세스 5분 미사용 자동 종료), BIZ-077(LSP 초기 지원 언어 3개: java/typescript/python)
- **변경 사유**: openclaude 갭 분석 최종 잔여 4개. TeamCreate/Delete로 Swarm 패턴 멀티에이전트 협업 완성 (기존 AgentOrchestrator + SendMessage 위에 팀 추상화). NotebookEdit로 RAG 평가/벤치마크 결과의 재현 가능한 관리. LSPTool로 에이전트 코드 분석 품질 향상 (파일 텍스트 검색 → 타입 인식 심볼 추적)
- **영향 모듈**: Agent(TeamService 신규, AgentOrchestrator 확장), Tool(도구 4종 신규), FE(세션 상세 Teams 탭, 도구 LSP 상태)
- **영향도**: High
- **영향 범위**: PRD-265 ~ PRD-268, FE-022, BIZ-073 ~ BIZ-077
- **영향 설계서**: T1-1, T1-3, T1-7, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.6.0
- **변경 일자**: 2026-04-09

### CR-040 | 런타임 설정 관리 — DB 기반 설정 + 관리자 UI + 하드코딩 제거
- **대상 기능 ID**: PRD-269 ~ PRD-272, FE-023
- **변경 타입**: 변경
- **변경 내용**: 서버 재기동 없이 관리자가 런타임에 미세조정할 수 있도록 DB 기반 설정 관리 + FE 관리 UI 제공
  - **PRD-269 PlatformSettingsService**: global_config 테이블 기반 런타임 설정 서비스. Caffeine 캐시(5분 TTL) + 변경 시 캐시 무효화 + 감사 로그 기록. 카테고리별 그룹핑(orchestrator/session/compaction). 기본값 폴백(application.yml → 하드코딩).
  - **PRD-270 PlatformSettingsController**: GET/PUT /api/v1/platform/settings API. 카테고리별 조회, 단건/다건 수정. Super Admin 전용.
  - **PRD-271 V13 seed 마이그레이션**: global_config에 ~13개 기본 설정값 INSERT (max-tool-iterations, default-max-tokens, tool-result-budget-bytes, session-ttl-hours, compaction 임계값 등)
  - **PRD-272 하드코딩 제거**: ToolCallHandler(80KB/50KB 임계값), SessionStore(24h TTL), SendMessageTool(500/32KB), ReadMcpResourceTool(32KB)을 PlatformSettingsService 조회로 교체
  - **FE-023 플랫폼 설정 관리 페이지**: /platform/settings 라우트. 카테고리별 그룹핑(오케스트레이터/세션/압축). 인라인 편집 + 저장 + 즉시 반영. 기본값 리셋 버튼.
- **변경 사유**: 3자 벤치마크에서 max-tool-iterations, default-max-tokens 등의 하드코딩 값이 응답 품질에 직접 영향 확인. 변경 시 빌드/재기동 필요한 구조를 런타임 조정 가능하도록 개선.
- **영향 모듈**: Config(PlatformSettingsService 신규, PlatformSettingsController 신규), Tool(ToolCallHandler 수정), Session(SessionStore 수정), FE(설정 페이지 신규)
- **영향도**: High
- **영향 범위**: PRD-269 ~ PRD-272, FE-023
- **영향 설계서**: T1-1, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v6.7.0
- **변경 일자**: 2026-04-09

### CR-043 | ClaudeCodeTool 다중계정 운영 정책 정착 — 테넌트 전용/공통 풀 페일오버 + 호출중 자동 재시도
- **대상 기능 ID**: TBD (PRD 별도 발번 예정), 관련 BIZ-001/CR-014
- **변경 타입**: 변경 (운영정책 정착 + 코드 보강)
- **변경 내용**:
  1. **운영 정책 표준화**: `agent_accounts` + `agent_account_assignments` 테이블을 활용하여 (a) 테넌트별 전용 OAuth 토큰, (b) 공통 라운드로빈 풀 폴백, (c) 한 계정 실패 시 다음 후보 자동 사용하는 운영 패턴을 표준화한다. 현재 코드(`AgentAccountPoolManager.resolveAccount`)가 이미 specificity 정렬 + Circuit Breaker 기반 페일오버를 지원하므로 **선택 시점 페일오버는 추가 코드 불필요**.
  2. **호출중 자동 재시도 (신규 코드)**: 현재 페일오버는 "계정 선택 시점"에만 동작. 선택 후 토큰 만료/Rate Limit/일시 장애로 호출이 실패하면 그 호출 자체는 실패 반환됨. 단일 호출 내에서도 다음 후보 계정으로 자동 재시도하는 로직을 ClaudeCodeTool에 추가한다.
     - 실패 시 현재 계정의 GenericCircuitBreaker에 실패 기록
     - resolveAccount 재호출 → 다음 후보(specificity 또는 round-robin 차순위) 사용
     - 최대 재시도 횟수 설정값(기본 2회) 도달하면 최종 실패 반환
  3. **운영 가이드 문서화**: 테넌트 6개 + 공통 풀 운영 시나리오를 `aimbase-ops-guide.md`에 추가
- **변경 사유**:
  - 사용자 요구사항: "테넌트별로 키값을 분리해서 사용하거나 옵션에 따라 공통 계정을 같이 사용. 각 키값을 하나가 문제생기면 다른 하나를 사용할 수 있게."
  - 현재 인프라(테이블/Resolver/CircuitBreaker)는 95% 충족, 호출중 재시도만 미구현 → 갭 메우기
- **영향 모듈**: ClaudeCodeTool(retry 로직), AgentAccountPoolManager(재시도 콜백 추가), 운영 가이드
- **영향도**: Medium
- **영향 범위**: 신규 PRD(번호 미정, 1~2개), CR-014 후속
- **영향 설계서**: T3-1(테이블 추가 없음, 흐름도 갱신), aimbase-ops-guide.md
- **요청자**: sykim | **승인자**: - | **적용 버전**: v7.1.0
- **변경 일자**: 2026-04-14
- **상태**: ✅ 완료 (2026-04-16)
- **구현 요약**:
  - `ClaudeCodeToolConfig`에 `maxRetry`(기본 2), `retryBackoffMs`(기본 500ms) 설정 추가
  - `ClaudeCodeTool.tryExecuteViaPool` — 단일 계정 1회 실행 → 재시도 루프로 전환. 매 시도마다 `resolveAccount` 재호출하여 실패 계정은 GenericCircuitBreaker로 자동 스킵
  - `isRetryableFailure()` 헬퍼 추가 — stderr 키워드 기반으로 401/403/429/5xx · 인증만료 · Rate Limit · 5xx · Overloaded를 재시도 대상으로, 그 외 사용자 오류는 비재시도로 분류
  - exponential backoff (500ms → 1500ms → 3500ms …), 명시 계정(`_agent_account_id`) 지정 시 재시도 안 함
  - 사용자 노출 메시지: 보안상 계정 ID 숨김, audit log에만 기록
  - 테스트: `ClaudeCodeToolRetryTest` 5 케이스(인증/레이트리밋/5xx/사용자 오류/빈 출력) 전부 PASS
  - 운영 가이드 § 4 시나리오 J 추가, `aimbase-ops-guide.md` v1.9.0

### CR-044 | CLI 두뇌 + Aimbase 손발 — Claude CLI 네이티브 도구 봉인 + Aimbase MCP 강제
- **대상 기능 ID**: PRD-279 ~ PRD-282 (FE 없음)
- **변경 타입**: 변경 (기존 부품 결합, 신규 도구·엔진 없음)
- **배경**:
  - Aimbase는 Bash/Read/Write/Edit/Grep/Glob/TodoWrite/Task/MCP 등 모든 핵심 도구를 네이티브 보유(CR-037/CR-038/CR-041). Claude Code CLI도 동일 도구를 자체 보유.
  - ClaudeCodeTool 경로 실행 시 같은 기능이 두 갈래로 흘러 **PolicyEngine·감사 로그(BIZ-020)·WorkspaceResolver·테넌트 격리(BIZ-003)·비용 메트릭이 CLI 쪽에서는 우회**됨.
  - API 경로는 종량제, CLI 경로는 Claude Max 정액제로 비용 차이 수십 배. CLI 경로를 버릴 수 없으므로 CLI의 "두뇌(추론)"만 쓰고 "손발(실행)"은 Aimbase에 강제 위임.
- **변경 내용**:
  1. **PRD-279 ClaudeCodeTool CLI 플래그 자동 주입**: CLI 서브프로세스 기동 시 `--mcp-config /tmp/aimbase-session-${sid}.json` + `--allowedTools "mcp__aimbase__*,TodoWrite,ExitPlanMode"` + `--disallowedTools "Bash,Read,Write,Edit,Grep,Glob,Task,WebFetch,WebSearch,NotebookEdit"` 플래그를 기본 주입. 네이티브 도구 봉인은 모델 규율이 아닌 하네스 차단으로 물리적 강제. TodoWrite/ExitPlanMode는 사고 구조화용 예외 허용.
  2. **PRD-280 세션별 MCP 설정 파일 동적 생성기**: `ClaudeCodeSessionMcpConfigGenerator`(신규) 가 세션 기동 시 `aimbase-tool-sdk-mcp` 서버 엔드포인트 + 세션 스코프 인증 토큰을 담은 MCP JSON 설정 파일을 임시 경로에 생성, 세션 종료 시 정리.
  3. **PRD-281 CLI 경로 도구 결과 축약 어댑터**: CR-031의 `ToolResultCompactor`를 `aimbase-tool-sdk-mcp` 응답 핸들러에 주입. Claude CLI가 MCP 응답 전문을 컨텍스트에 재삽입하므로 긴 grep/파일 read가 Max 플랜 rate limit을 빠르게 소진하는 문제 완화.
  4. **PRD-282 Skill.metadata.toolBridge 필드**: `aimbase-mcp-only`(기본, 완전 봉인) / `hybrid`(일부 네이티브 허용, 실험·디버깅) / `native`(플래그 미주입, 레거시·벤치마크). SubagentRunner가 Skill 값에 따라 CLI 플래그 세트를 분기.
- **변경 사유**:
  - 사용자 요구사항: "claude cli tool 내부에서 자기 툴 사용하지 말고 aimbase tool 사용하도록 강제화. claude cli를 이용한 두뇌만 이용하고 싶은 거죠."
  - API vs CLI 경로 도구 스택 일원화 → 정책·감사·격리·관측성을 두 경로에서 동일 코드 패스로 보장
  - Claude Max 정액제 활용하면서도 Aimbase 운영 표준 미준수 우회로 차단
- **기술적 근거**: Claude Code CLI가 공식 지원하는 `--mcp-config`/`--allowedTools`/`--disallowedTools` 플래그 사용. 비공식 해킹 아님.
- **비용/Rate Limit 트레이드오프**:
  - 이득: 모델 토큰(Max 정액 내 무료), 정책·감사·격리·관측성 API 경로와 100% 동일 코드 패스 공유.
  - 주의: MCP 응답이 모델 컨텍스트에 재삽입되어 Max 플랜 시간당 rate limit 소진 속도 증가 → PRD-281 축약 어댑터로 완화. MCP JSON-RPC 왕복 레이턴시 소폭 증가(체감 미미).
- **기존 부품 재사용**:
  - `aimbase-tool-sdk-mcp` (CR-041), `ClaudeCodeTool` (CR-011, Docker 검증 완료), `PolicyEngine` / `WorkspaceResolver` / 감사 로그 / `ToolResultCompactor` (CR-031) 전부 그대로 재사용. 신규 도구·엔진·테이블 없음.
- **영향 모듈**:
  - BE: `ClaudeCodeTool`, `ClaudeCodeSessionMcpConfigGenerator`(신규 1개), `aimbase-tool-sdk-mcp` 응답 핸들러, `SkillEntity.metadata` 스키마 문서화, `SubagentRunner` 분기 로직
  - FE: 없음 (Skill 관리 화면은 metadata 자유 편집으로 커버)
- **영향도**: High (CLI 경로 기본 동작 변경, 단 toolBridge=native 로 롤백 가능)
- **영향 범위**: PRD-279~282, BIZ-001(도구 루프) 동작 영역은 그대로, BIZ-020(감사 로그) CLI 경로 커버리지 신규 확보
- **영향 설계서**: T3-6 실행지시서(ClaudeCodeTool 섹션 갱신), aimbase-ops-guide.md(toolBridge 모드 운영 가이드 추가)
- **요청자**: sykim | **승인자**: - | **적용 버전**: v7.2.0
- **변경 일자**: 2026-04-14
- **상태**: 등록만(미착수). POC(플래그 주입 + Task/Subagent 상속 검증) 선행 후 구현 착수.
- **사전 검증 필요 항목**:
  - Claude CLI 내부 Task 서브에이전트가 `--allowedTools` 제약을 상속하는지 — 미상속 시 Task도 disallowedTools에 추가하고 Aimbase SubagentRunner 경유로 우회
  - `--mcp-config`로 가짜 MCP 서버 등록 후 모델이 실제로 mcp__ 호출을 선택하는지
- **원본 요구사항**: `docs/origins/원본_요구사항_CLI_두뇌_Aimbase_손발_20260414.md`

### CR-045 | 대화형 채팅 UI + 워크스페이스 컨텍스트 + 실시간 도구 이벤트
- **대상 기능 ID**: PRD-290 ~ PRD-293, FE-030 ~ FE-032
- **변경 타입**: 변경 (기능 추가 + 기존 Chat 파이프라인 보강)
- **배경**:
  - FlowGuard 시나리오 추출 벤치마크 실험(Claude Code CLI vs Aimbase Chat API) 준비 중 Aimbase 환경이 Claude Code와 비대칭임이 드러남.
  - 내장 도구(BashTool/GrepTool/FileReadTool/GlobTool)는 `WorkspaceResolver` 기반으로 동작 준비 완료(CR-037/CR-041)이나, `OrchestratorEngine.chat()`에서 `ToolContext.workspacePath = "/"`로 **하드코딩**되어 소비앱 소스 폴더 지정 불가.
  - `frontend/src/pages/` 아래 **채팅 UI 부재** (SessionDetail에 "대화 탭 (예정)" placeholder만 존재).
  - SSE 이벤트 타입이 `delta`/`done` 2종뿐이어서 도구 호출/thinking이 실시간 전달되지 않음.
- **변경 내용**:
  1. **PRD-290 Chat API 워크스페이스 파이프라인**: `ChatRequest.workingDirectory` 필드 추가, `OrchestratorEngine.resolveWorkspace()` 헬퍼(세션 메타 > 요청값 > null 우선순위), `ToolContext.workspacePath` 하드코딩 제거, 세션 메타 `workspaceRef` 저장/복원.
  2. **PRD-291 SSE 이벤트 타입 확장**: 스트리밍 응답을 `delta`/`thinking`/`tool_use_start`/`tool_result`/`done` 5종으로 분리 송출. `ToolCallHandler.executeTool()` 전후 옵션 콜백 훅 주입(비스트림 모드 무영향). thinking 블록 필터링 제거(OrchestratorEngine.java:471).
  3. **PRD-292 워크스페이스 목록 API**: `GET /api/v1/workspaces` 신규. 화이트리스트 루트 하위 1단계 디렉토리 나열(name, path, modifiedAt). `WorkspaceController` 신규 클래스 ~50 LOC.
  4. **PRD-293 WorkspacePolicy 화이트리스트 강화**: `WorkspacePolicyEngine.validatePath()`에 `$HOME/Documents/GitHub/bp-fulfillment-infra` 루트 제약 + 상대경로 탈출 차단 + `toRealPath()` 심볼릭 링크 해석. 루트는 `application.yml`의 `aimbase.workspace.whitelist-roots`로 설정값화.
  5. **FE-030 `/chat` 페이지 라우트**: `/chat`, `/chat/:sessionId` 2개 라우트. 좌측 세션 사이드바 + 우측 대화창 레이아웃. `App.tsx` 라우트 추가, 사이드바 메뉴 "채팅" 추가.
  6. **FE-031 새 대화 시작 모달**: 워크스페이스 드롭다운(PRD-292 API) + Connection + 모델 + 세션명 선택. 생성 시 client-side `session_id = uuid()` 발급, `/chat/:sessionId` navigate.
  7. **FE-032 SSE 스트림 훅 + 메시지 블록 렌더러**: `useChatStream` 커스텀 훅(fetch + ReadableStream SSE 파서). `blocks/` 4종: `TextBlock`, `ThinkingBlock`(접기/펴기), `ToolUseBlock`(도구명+인자+spinner), `ToolResultBlock`(결과 요약+전문 토글). 기존 세션 로드는 `GET /api/v1/conversations/:id` 재사용.
  - **BIZ 규칙 신규**: BIZ-090(workingDirectory는 화이트리스트 루트 하위만 허용, 위반 시 403), BIZ-091(같은 session_id 재사용 시 세션 메타 workspaceRef 우선, 요청값 충돌 시 409).
- **변경 사유**:
  - 벤치마크 실험 블로커 해소가 일차 동기이나, Aimbase 자체 대화형 사용성을 Claude Code 수준으로 정식 기능화.
  - 소비앱 소스를 탐색하는 실제 작업 시나리오 지원(OMS 분석, FlowGuard 시나리오 추출 등).
  - 도구 호출 실시간 visibility가 사용자 신뢰도/디버깅에 직결.
- **기존 부품 재사용**:
  - `PolicyEngine`, `AuditLogger`, `SessionStore`, `WorkspaceResolver`, `ToolCallHandler`, `ConversationController`, `WorkspacePolicyEngine` 그대로 재사용.
  - FE: 기존 `ui/`, `common/`, `useConnections`, `useSessions` 재사용.
  - **신규 도구·엔진·테이블 없음**. DB는 기존 `conversation_sessions.meta` JSONB에 `workspaceRef` 필드 추가만.
- **영향 모듈**:
  - BE: `ChatController`, `ChatRequest`, `OrchestratorEngine`, `ToolCallHandler`(훅 추가), `WorkspacePolicyEngine`(강화), `WorkspaceController`(신규), `SseEventType`(신규 enum)
  - FE: `pages/Chat.tsx`(신규), `components/chat/*`(신규 9개), `hooks/useChatStream`·`useWorkspaces`·`useConversation`(신규 3개), `api/chat.ts`·`api/workspaces.ts`(신규), `App.tsx`·`Sidebar.tsx`(수정)
- **영향도**: High (Chat API 기본 동작 변경 — `"/"` 하드코딩 제거가 기존 호출자에 영향 가능)
- **영향 범위**: PRD-290~293, FE-030~032, BIZ-002(갱신), BIZ-090/091(신규)
- **영향 설계서**: T1-1, T1-3, T3-1, T3-2, T3-3, T3-4, T3-5, T3-6
- **Phase 분할**: Phase 1 BE 워크스페이스 파이프라인 → Phase 2 BE SSE 이벤트 확장 → Phase 3 FE 기반 구조 → Phase 4 FE 스트림+블록 렌더러
- **리스크**:
  - `ToolContext.workspacePath = "/"` 하드코딩 제거 시 의존 코드 존재 가능 → Phase 1 착수 전 전수 grep 필수
  - `ToolCallHandler` 콜백 훅이 침습적 → 옵션 파라미터로 주입, 비스트림 모드 기존 동작 유지
- **요청자**: sykim | **승인자**: - | **적용 버전**: v7.3.0
- **변경 일자**: 2026-04-15
- **상태**: ✅ 완료 (2026-04-16). Phase 1/2-A/2-B/3-A/3-B/4-A/4-B 코드 + 실행 검증 완료. 관련 커밋 11개 (`2a7c575` ~ `00cdaf0`).
- **E2E 검증 요약**: bp-oms 워크스페이스에서 "OrderController 포함 .java 개수" 요청 → `tool_use_start` → `tool_result` (matchCount=1) → `delta` × N → `done` 전체 5종 이벤트 수신.
- **알려진 부수 이슈 (CR-045 외)**: SSE 완료 후 Spring Security async dispatch에서 AccessDenied 경고가 로그에 남음 (가상 스레드 SecurityContext 전파 누락, 기능 영향 없음). conversation_sessions 중복키 배치 에러(persist 로직 별건). 둘 다 별도 CR로 분리 권장.
- **원본 요구사항**: `docs/origins/원본_요구사항_채팅UI_워크스페이스_실시간도구이벤트_20260415.md`
- **설계서**: `docs/원본_설계_CR045_채팅UI_워크스페이스_실시간도구이벤트_20260415.md`
- **Phase 2-B 설계 리뷰**: `docs/설계리뷰_CR045_Phase2B_도구루프스트리밍통합_20260415.md`

### CR-046 | Chat 실시간 제어·대화방 관리 — 중지·자동끼어들기·Soft Delete
- **대상 기능 ID**: PRD-294 ~ PRD-297, FE-033
- **변경 타입**: 변경 (실전 결함 수정 + UX 보강)
- **배경**:
  - CR-045 완료 후 코드 검증에서 **사용자 노출 UX 결함 3종** 확인:
    1. **중지 허위 구현** — FE AbortController로 fetch만 끊고 BE Virtual Thread는 계속 실행 (LLM 토큰·도구 비용 지속 발생). `useChatStream.ts:78` AbortController 있으나 BE `/abort` 엔드포인트 없음, `OrchestratorEngine.chatStream():430-525`/`ToolCallHandler.executeLoopStream():324-451`에 cancellation token 부재.
    2. **동시성 Race** — 동일 sessionId 동시 요청 시 BE sessionLock 부재로 병렬 실행, 마지막 writer wins. FE 가드(`Chat.tsx:66`)만으로는 curl/멀티탭 우회 가능. (DB 중복키는 별도로 SessionStore append-only 전환으로 해소됨)
    3. **대화방 삭제 UI 부재** — BE `DELETE /api/v1/conversations/{id}`(`ConversationController.java:64-72`) + FE API 클라이언트(`sessions.ts:70-71`)는 있으나 **UI 버튼 없음**. 게다가 hard delete + 권한 체크 없음 + 5개 테이블 고아 로그 발생(`tool_execution_log`/`usage_logs`/`audit_logs`/`traces`/`session_briefs`).
- **변경 내용**:
  1. **PRD-294 BE 중지(Abort) 인프라**: `POST /api/v1/chat/{sessionId}/abort` 엔드포인트 신규. `CancellationRegistry`(`ConcurrentHashMap<String, AtomicBoolean>`) 도입, `OrchestratorEngine.chatStream()`/`ToolCallHandler.executeLoopStream()` 매 iteration `if(cancelled.get()) break;` 체크. 어댑터 스트림은 HTTP 커넥션 close로 중단(Anthropic SDK AbortSignal 미지원). 부분 메시지는 `[중단됨]` 마커 + partial 토큰 DB 저장. 중지 시점까지만 `usage_logs` 기록.
  2. **PRD-295 BE 동시성 (옵션 B 자동 abort)**: `ConcurrentHashMap<String, ReentrantLock> sessionLocks`. `ChatController.completions()` 진입 시 이미 스트림 중이면 **이전 스트림 자동 abort → 새 요청 처리** (ChatGPT/Claude.ai 표준). 옵션 A(409)/C(큐잉)은 채택 안 함.
  3. **PRD-296 BE 대화방 Soft Delete**: Flyway V47 `ALTER TABLE conversation_sessions ADD COLUMN deleted_at TIMESTAMPTZ`, `conversation_messages` 동일 추가. 모든 목록/조회 쿼리에 `WHERE deleted_at IS NULL` 추가. `ConversationController.delete()` hard → soft 변경. **본인 권한 체크**(세션 user_id 일치) 필수. 삭제 시 active 스트림 자동 abort(PRD-294 연동). 휴지통/복구 UI·벌크 삭제·관리자 강제 삭제는 **본 CR 제외**(필요 시 후속 CR).
  4. **PRD-297 고아 로그 정책**: FK 추가하지 않음 — `tool_execution_log`/`usage_logs`/`audit_logs`/`traces`/`session_briefs`는 감사·과금 목적 보존. soft delete 채택으로 자연스럽게 부모 레코드 유지됨.
  5. **FE-033 채팅 제어 UX**:
     - 중지 버튼: 현재 fetch abort만 → BE `/abort` API 호출 보강(`useChatStream.ts:80`).
     - 끼어들기: 스트림 중에도 입력창 활성화, 전송 시 자동 이전 abort + 새 메시지 처리(옵션 B).
     - 대화방 사이드바: 호버 시 휴지통 아이콘 노출 + 확인 모달.
     - `useMutation` + 쿼리 invalidate로 목록 즉시 갱신.
  - **BIZ 규칙 신규**: BIZ-092(중지 시 partial 메시지에 `[중단됨]` 마커 저장 + 중지 시점까지의 토큰만 과금), BIZ-093(동일 sessionId 동시 요청 시 자동 이전 abort), BIZ-094(대화방 삭제는 본인만 가능, soft delete로 deleted_at 기록).
- **변경 사유**:
  - 중지 허위 구현은 토큰 비용 지속 발생 → **즉시 수정 필요**.
  - 동시성 Race는 메시지 순서 비결정 → 사용자 신뢰 직결.
  - 삭제 UI 부재는 UX 미완성, 권한 부재는 보안 결함.
- **기존 부품 재사용**:
  - `OrchestratorEngine`/`ToolCallHandler`/`SessionStore`/`ConversationController` 그대로 활용, abort 훅과 권한 체크만 주입.
  - SSE 스트림 `done` 이벤트 재사용(중단 시 `reason=aborted` 추가).
  - FE: 기존 `useChatStream`/`Sessions` 컴포넌트에 액션 추가만.
- **영향 모듈**:
  - BE 신규: `CancellationRegistry`, `SessionConcurrencyManager`
  - BE 수정: `ChatController`, `ConversationController`, `OrchestratorEngine`, `ToolCallHandler`, `ConversationSessionEntity`, `ConversationMessageEntity`, `ConversationRepository`, `ConversationMessageRepository`
  - DB: Flyway V47 (`deleted_at` 컬럼 2개)
  - FE 수정: `useChatStream.ts`, `Chat.tsx`, `ChatInput.tsx`, `api/sessions.ts`, (신규) 대화방 목록 사이드바 컴포넌트
- **영향도**: High (Chat 핵심 파이프라인 + 삭제 의미론 변경)
- **영향 범위**: PRD-294~297, FE-033, BIZ-092/093/094(신규)
- **영향 설계서**: T3-1(deleted_at 컬럼), T3-2(abort/delete API), T3-3(채팅 화면), aimbase-api-guide.md, aimbase-ops-guide.md
- **Phase 분할**: Phase 1 BE 중지 → Phase 2 BE 동시성(옵션 B) → Phase 3 BE Soft Delete → Phase 4 FE 통합
- **제외 (본 CR 범위 밖)**: 휴지통 UI, 복구(restore) 엔드포인트, 벌크 삭제, 관리자 강제 삭제, FK 추가
- **사전 해소 항목 (CR-045 잔여 중)**: ✅ conversation_sessions 중복키 배치 에러는 SessionStore append-only 전환으로 본 CR 착수 전 해소됨. 🟡 SSE 완료 후 AccessDenied 경고는 a19b7e2(SecurityContext 전파 fix)로 부분 해소 추정 — 본 CR 착수 후 로그 재현으로 잔존 여부 확인.
- **리스크**:
  - 어댑터 스트림 강제 종료 시 LLM 측 미과금 토큰 처리 정확성 — Anthropic/OpenAI 응답 partial usage 검증 필수.
  - 자동 abort 옵션 B에서 partial 메시지 저장이 사용자 혼란 야기 가능 — `[중단됨]` 명확 표기 + FE에 시각적 구분(회색 처리) 필수.
  - Soft delete 전환 후 기존 hard delete API 호출자 영향 — 외부 의존 없음 확인 후 진행.
- **요청자**: sykim | **승인자**: sykim (2026-04-16) | **적용 버전**: v7.4.0
- **변경 일자**: 2026-04-16
- **상태**: 🔧 진행중 (2026-04-16 등록). § 4 결정 7개 사용자 승인 완료(옵션 B / soft delete YES / 휴지통 제외 / 벌크 제외 / 본인만 / `[중단됨]` 마커 / Phase 5 대부분 해소).
- **원본 요구사항**: `docs/origins/원본_요구사항_SSE_SecurityContext_전파_20260416.md`, `docs/origins/원본_요구사항_SessionStore_중복키_20260416.md`
- **이관 인계서**: `docs/origins/CR046_이관인계서_20260416.md`

### CR-047 | 런타임 성능 최적화 — 병렬 도구 실행 + Prefetch + Cache TTL 분기 + Hook 비동기
- **대상 기능 ID**: PRD-298 ~ PRD-301 (FE 없음)
- **변경 타입**: 변경 (체감 지연·비용 직결 최적화, 기능 변경 없음)
- **배경**:
  - OpenClaude 소스 전수 대조 결과 Aimbase는 핵심 하네스 기능은 갖췄으나 **런타임 성능 레이어 4가지 누락/부분 구현** 확인.
  - 1) 병렬 도구 실행: `ToolCallHandler.java:264-285`에서 safeCalls/unsafeCalls 분류만 하고 **둘 다 순차 for-loop**. 코드 주석에 "향후 CompletableFuture로 전환" 명시. OpenClaude `StreamingToolExecutor.ts:76-150`은 실제 병렬 디스패치.
  - 2) Memory/Skill Prefetch: `ContextAssemblyEngine.assemble():177-192` 완전 동기. `OrchestratorEngine.chat():208` 동기 assembly 후 LLM 호출. OpenClaude `query.ts:299`/`329`는 LLM 스트리밍과 병렬 prefetch.
  - 3) Prompt Cache TTL: `AnthropicAdapter.java:66-67,117-126,179-185,238-252` 모든 cache_control 포인트에 단일 `CACHE_EPHEMERAL` 5분 TTL 적용. 소스별 분기 없음.
  - 4) Hook 백그라운드 실행: `HookDispatcher.java:75-100 executeAndAggregate()` 완전 동기 for-loop. `@Async` / `fireAndForget` 0건. 모든 hook이 턴 지연에 직접 가산.
- **변경 내용**:
  1. **PRD-298 병렬 도구 실행**: `ToolCallHandler.executeLoop():264-285` 리팩터링. `safeCalls`는 `CompletableFuture.allOf(...)` + Virtual Threads(`Executors.newVirtualThreadPerTaskExecutor()`) 병렬 디스패치. `unsafeCalls`는 기존 순차 유지. 예외 격리(`exceptionally()`) + 원래 tool_use 순서 재정렬. **동시 실행 상한 기본 10개** (`aimbase.tool.parallel-max` 설정값, BIZ-095).
  2. **PRD-299 Memory/Skill Prefetch**: `OrchestratorEngine.chat()` 진입 직후 `CompletableFuture<MemoryContext>`/`CompletableFuture<List<Skill>>` kick-off. `ContextAssemblyEngine`에서 `.get()` 합류. Prefetch 실패 시 **빈 컨텍스트 폴백**(LLM 호출 차단 금지). 스트리밍 경로도 동일 적용.
  3. **PRD-300 Prompt Cache TTL 소스별 분기**: `CacheControlStrategy` 인터페이스 신설. System prompt → **1h TTL**(long-lived), Tool schemas → **5m TTL**(tool 추가/제거 시 invalidation), Recent messages → **cache 미적용**. Anthropic 응답의 `cache_creation_input_tokens`/`cache_read_input_tokens`를 `UsageLog`에 기록하여 hit율 추적.
  4. **PRD-301 Hook 백그라운드 실행**: `HookEvent` enum에 `synchronous: boolean` 속성 추가. **게이팅 hook**(PRE_TOOL_USE, PERMISSION_REQUEST, STOP_HOOK, USER_PROMPT_SUBMIT 등 결정권 있는 것) → 동기 유지. **로그성 hook**(POST_TOOL_USE, SESSION_END, POST_COMPACT 등 26종 중 나머지) → `CompletableFuture.runAsync(..., virtualExecutor)` 비동기. 비동기 hook 실패는 로그만 남기고 메인 플로우 차단 금지. (BIZ-096)
  - **BIZ 규칙 신규**: BIZ-095(병렬 도구 동시 실행 상한 10개, `aimbase.tool.parallel-max` 설정값으로 조정 가능), BIZ-096(Hook은 게이팅/로그성으로 분류. 게이팅은 동기, 로그성은 비동기 실행).
- **변경 사유**:
  - 사용자 체감 지연(TTFT) · 턴 총 소요시간 · 토큰 비용 직결. 모든 대화·도구 호출에 누적 영향.
  - OpenClaude는 동일 모델(Sonnet 4.6) 기준 이미 적용된 최적화로, Aimbase 벤치마크에서 비용 우위가 이 갭을 메우면 더 벌어짐.
  - 기능 변경이 아닌 최적화이므로 사용자 시나리오·API 스펙 영향 없음.
- **기존 부품 재사용**:
  - `ToolCallHandler`, `OrchestratorEngine`, `ContextAssemblyEngine`, `AnthropicAdapter`, `HookDispatcher` 전부 유지. 실행 방식만 동기→병렬/비동기로 전환.
  - Virtual Threads(이미 활성화), `CompletableFuture`(표준 라이브러리), 기존 `CACHE_EPHEMERAL` 인프라 전부 재사용.
  - **신규 도구·엔진·테이블 없음**. 설정값 추가(`aimbase.tool.parallel-max`, `aimbase.cache.ttl.system`, `aimbase.cache.ttl.tools`).
- **영향 모듈**:
  - BE 수정: `ToolCallHandler`, `OrchestratorEngine`, `ContextAssemblyEngine`, `AnthropicAdapter`, `HookDispatcher`, `HookEvent`, `UsageLog`(cache hit 필드 추가)
  - BE 신규: `CacheControlStrategy` 인터페이스 + 구현체 3종(SystemPrompt/ToolSchema/Message)
  - FE: 없음
  - DB: 없음 (UsageLog가 기존 JSONB meta 사용 시 스키마 변경 불필요, 별도 컬럼 추가 시 Flyway V48)
- **영향도**: High (핵심 파이프라인 실행 방식 변경. 기능 스펙 무변경이나 타이밍·순서 관찰 테스트 영향 가능)
- **영향 범위**: PRD-298~301, BIZ-095/096(신규)
- **영향 설계서**: T1-1(PRD 4개 추가), T1-3(BIZ-095/096), T3-6(실행 방식 기술)
- **Phase 분할**:
  - Phase 0: KPI baseline 측정(TTFT, 병렬 처리 시간, cache hit율, 턴 총 지연)
  - Phase 1: PRD-298 병렬 도구 실행 (가장 체감 큰 영역)
  - Phase 2: PRD-299 Memory/Skill Prefetch
  - Phase 3: PRD-300 Cache TTL 소스별 분기
  - Phase 4: PRD-301 Hook 비동기
  - Phase 5: KPI 재측정 + 회귀 검증
- **제외 (본 CR 범위 밖)**: 어댑터 레벨 스트리밍 최적화(별도 CR), LLM 응답 캐시(의미론 다름), 도구 결과 캐시(CR-031에서 별도).
- **리스크**:
  - 병렬 도구 실행 시 도구간 암묵적 의존성(같은 파일 동시 Read는 안전, 동시 Write는 위험) → `isConcurrencySafe` 플래그 재검토 필수. Bash/Write/Edit는 unsafeCalls로 확실히 분류.
  - Prefetch가 tenant-scoped 리소스를 건드리므로 `TenantContext` 전파 필수 (가상 스레드에서). CR-045 SSE TenantContext fix와 동일 주의.
  - Cache TTL 1h가 시스템 프롬프트 변경 직후 반영 지연 유발 가능 → 프롬프트 수정 시 수동 invalidation API 제공 또는 버전 해시 기반 키 운영.
  - Hook 비동기화 시 실행 순서 보장이 사라짐 → 로그성 hook이 순서에 의존하지 않음을 각 hook별 리뷰로 확인.
- **의존성**: CR-043(다중계정 재시도) 선행 완료됨 — ClaudeCodeTool 재시도와 병렬 도구 실행 로직 충돌 없음 확인 필요. CR-046(Chat 실시간 제어)와 독립적이나 cancellation token이 병렬 실행 중인 도구에도 전달되도록 Phase 1 설계 시 연계 고려.
- **KPI (Phase 0/5에서 측정)**:
  - TTFT (prefetch 전/후)
  - N개 safeCalls 동시 실행 시간 / 순차 실행 시간 비율 (목표: N=3일 때 50% 이하)
  - Cache hit 비율 (system/tools/messages 소스별)
  - 턴 총 지연 시간 (hook 비동기 전/후)
- **요청자**: sykim | **승인자**: sykim (2026-04-16) | **적용 버전**: v7.5.0
- **변경 일자**: 2026-04-16
- **상태**: 📝 등록 완료, 구현 착수 대기. § 5 결정 4개 사용자 승인 완료(병렬 상한 10개 / TTL system 1h·tools 5m·messages 미적용 / Hook 게이팅-동기·로그성-비동기 / Prefetch 실패 시 빈 컨텍스트 폴백).
- **이관 인계서**: `docs/origins/CR047_이관인계서_20260416.md`

### CR-041 | Agent SDK 추출 + Agent Registry — 소비앱 도구 SDK 배포 + 원격 에이전트 오케스트레이션
- **대상 기능 ID**: PRD-273 ~ PRD-278, FE-024
- **변경 타입**: 신규
- **변경 내용**: platform-core의 순수 도구(파일시스템, Bash, 유틸리티)를 독립 SDK로 추출하고, 원격 Agent가 MCP 서버로 도구를 노출하여 Aimbase가 오케스트레이션하는 구조 구현
  - **PRD-273 aimbase-tool-sdk-core**: Gradle 멀티모듈 구조. 도구 인터페이스(ToolExecutor, EnhancedToolExecutor) + 레코드(ToolContext, ToolResult, UnifiedToolDef 등 13개) + 워크스페이스 인프라(WorkspaceResolver, WorkspacePolicyEngine) + 도구 구현체 16개(FileRead/Write, Glob, Grep, SafeEdit, Bash, Calculator 등) 추출. Spring 의존성 제거, 순수 Java 라이브러리.
  - **PRD-274 aimbase-tool-sdk-mcp**: sdk-core 도구를 MCP 서버로 자동 노출하는 모듈. AgentMcpServer(SSE transport), StunAddressResolver(공인주소 탐색), AimbaseRegistrationClient(REST 등록), AgentLifecycle(기동→등록→하트비트→종료).
  - **PRD-275 Agent Registry BE**: agent_registry 테이블 + AgentRegistryEntity/Repository/Service/Controller. 에이전트 자가 등록(POST /api/v1/agents/register), 해제(DELETE), 목록(GET), 하트비트(POST). 5분 무응답 시 STALE 처리.
  - **PRD-276 RemoteToolDiscovery**: 30초 주기로 활성 에이전트의 도구를 ToolRegistry에 동기화. RemoteAgentToolExecutor로 온디맨드 MCP 연결→도구 실행→연결 종료.
  - **PRD-277 SdkToolBeanConfig**: SDK 도구를 Spring Bean으로 등록하는 브릿지. 기존 ToolRegistry 자동 수집 코드 변경 없음.
  - **PRD-278 UnifiedToolDef 패키지 이동**: com.platform.llm.model → com.platform.tool.model. platform-core 전체 import 일괄 변경.
  - **BIZ 규칙**: BIZ-078(에이전트 하트비트 간격 60초), BIZ-079(에이전트 stale 임계값 5분), BIZ-080(원격 도구 동기화 주기 30초)
- **변경 사유**: FlowGuard Agent가 claude -p(Claude CLI) 경유로 LLM 이중 호출 비용 + 도구 제한 문제. Aimbase 도구를 SDK로 배포하면 소비앱이 LLM 호출 없이 도구만 실행하고, 오케스트레이션은 Aimbase 서버가 담당하여 비용 절감 + 도구 통합.
- **영향 모듈**: SDK(tool-sdk-core 신규, tool-sdk-mcp 신규), Tool(인터페이스/구현체 SDK 이동), MCP(RemoteToolDiscovery, RemoteAgentToolExecutor 신규), Config(SdkToolBeanConfig 신규), API(AgentRegistryController 신규)
- **영향도**: High
- **영향 범위**: PRD-273 ~ PRD-278, BIZ-078 ~ BIZ-080
- **영향 설계서**: T1-1, T2-1, T3-1, T3-2, T3-6
- **요청자**: sykim | **승인자**: - | **적용 버전**: v7.0.0
- **변경 일자**: 2026-04-09

### CR-048 | 컨텍스트·토큰 효율 — Deferred Tool 스키마 런타임 주입 + Tool Result Storage + Adaptive Thinking 동적 조정
- **대상 기능 ID**: PRD-300 ~ PRD-302
- **변경 타입**: 변경
- **변경 내용**: OpenClaude 전수 대조 결과 누락된 토큰·컨텍스트 최적화 3종을 Aimbase에 이식.
  - **PRD-300 Deferred Tool 스키마 런타임 주입**: `SessionToolRegistry` 신설 (sessionId별 활성 도구 목록 관리). 초기 세트 Read/Edit/Grep/Bash/TodoWrite/ToolSearch 6종만 스키마 포함, 나머지는 이름+1줄 설명만 system prompt 뒤쪽에 텍스트로 노출. `ToolSearchTool` 호출 시 결과를 레지스트리에 add → 다음 턴부터 해당 도구 스키마 주입. `ContextAssemblyEngine`이 레지스트리를 조회해 tool defs 조립. Anthropic cache_control prefix는 고정 유지, 활성 도구 변경은 뒷부분에만 영향.
  - **PRD-301 Tool Result Storage 치환**: `tool_result_storage` 테이블(Postgres) 신설. `ToolCallHandler`가 임계치(81920B) 초과 시 원본을 저장하고 체인에는 `{type:"tool_result_ref", id:"res_xxx", summary:"..."}` stub 주입. `ReadToolResult` 신규 도구로 모델이 원본 복구 가능. TTL 24h(세션 TTL과 일치), 본인 세션 result_id만 접근.
  - **PRD-302 Adaptive Thinking 동적 조정**: `AdaptiveThinkingPolicy` 인터페이스 신설. `AnthropicAdapter.resolveThinkingMode()`가 ADAPTIVE 모드일 때 policy 호출해 런타임 budget 계산. 공식: base 4000 × (tool_calls≥3 → 1.5) × (직전 턴 에러 → 2.0) × (질문 길이>500 → 1.3), cap 32000. budget vs 재시도/품질 로깅으로 A/B 튜닝.
- **변경 사유**: MCP 도구 수백 개 보유 테넌트에서 매 턴 5k~10k 토큰 낭비(도구 스키마 전량 포함), 대형 tool result가 인라인 truncate로 소실되어 복구 불가, Extended Thinking budget이 정적이라 복잡도 반영 안 됨. 토큰 비용 직접 절감 + 복구성 향상 + 품질 안정.
- **영향 모듈**: Tool(SessionToolRegistry, ReadToolResultTool 신규 / ToolSearchTool, ToolCallHandler 수정), Storage(ToolResultStorageService 신규 + tool_result_storage 테이블), Context(ContextAssemblyEngine 수정), LLM(AdaptiveThinkingPolicy 신규 / AnthropicAdapter 수정)
- **영향도**: High
- **영향 범위**: PRD-300 ~ PRD-302
- **영향 설계서**: T3-1(tool_result_storage 추가), T3-2(ReadToolResult 스펙), T3-6(3개 흐름도), aimbase-ops-guide.md(TTL 운영, SessionToolRegistry)
- **결정사항 (설계 확정, 2026-04-16)**:
  1. Deferred Tool 기본 활성 세트: **Read/Edit/Grep/Bash/TodoWrite/ToolSearch 6종**
  2. Tool Result Storage: **Postgres** (용량·압축·감사 유리, 세션 TTL 24h라 Redis 속도 이점 작음)
  3. Storage TTL: **24h** (세션 TTL과 일치)
  4. Adaptive Thinking 공식: **×1.5 (tool≥3) / ×2.0 (직전 에러) / ×1.3 (질문>500자), cap 32000** — 초안 수용, 로깅 기반 튜닝
  5. 비활성 도구 노출 방식: **이름+1줄 설명을 system prompt 후미에 텍스트로 노출** (ToolSearch로 검색 유도)
- **제외 (본 CR 범위 밖)**:
  - 어댑터(Bedrock/Vertex)의 thinking budget 변환 정합성 — CR-032 후속으로 분리
  - tool_result_storage 원본 압축(gzip) — 1차 반영 후 사용량 보고 결정
  - FE 변경 없음 (백엔드 내부 최적화)
- **리스크**:
  - SessionToolRegistry 변경이 Anthropic cache prefix를 깨뜨리면 토큰 절감이 오히려 cache miss로 상쇄 → prefix 고정/가변 경계 테스트 필수
  - ReadToolResult 권한 검증 누락 시 타 세션 result 노출 가능 → sessionId 일치 검증 + 감사 로깅
  - Adaptive 공식이 특정 워크로드에서 thinking budget을 과도하게 늘리면 비용 증가 → cap 32000 + 일일 budget 상한 모니터링
  - tool_result_storage TTL 처리 누락 시 테이블 비대화 → 일일 스케줄러로 만료 레코드 삭제 + 크기 알림
- **의존성**: CR-046(Chat 실시간 제어) 선행 권장 — 세션 동시성 제어가 SessionToolRegistry 설계에 영향. CR-047과는 독립 병렬 가능.
- **KPI**:
  - 턴당 평균 input token 감소율 (Deferred Tool 전/후)
  - Anthropic cache hit 비율 변화 (prefix 고정 효과)
  - tool_result_storage 평균 사이즈 / 만료 처리 지연
  - Adaptive thinking budget 분포 + 재시도/실패율 상관
- **요청자**: sykim | **승인자**: sykim (2026-04-16) | **적용 버전**: v7.6.0
- **변경 일자**: 2026-04-16
- **상태**: 📝 등록 완료, 설계 캐스케이드 완료. 구현 착수 대기 (사용자 별도 승인 필요).
- **이관 인계서**: `docs/origins/CR048_이관인계서_20260416.md`

### CR-049 | 세션 복원·지침 체계 — Session Resume + Compact Boundary + 테넌트/프로젝트 커스텀 지침
- **대상 기능 ID**: PRD-303 ~ PRD-305, FE-034
- **변경 타입**: 변경 (장기 세션 UX + 테넌트 관리자 기능)
- **배경**:
  - OpenClaude 전수 대조 결과 Aimbase는 **장기 세션 복원** 메커니즘과 **테넌트/프로젝트 커스텀 지침 주입** 메커니즘이 부재함.
  - 1) Session Resume: grep 결과 `resume`, `CompactBoundary`, `compact_boundary` 전체 Java 소스 0건. `/sessions/{id}/resume` 엔드포인트 없음. `SystemCompactBoundaryMessage` 같은 메시지 타입 마커 없음. ContextWindowManager는 circuit breaker 카운터만 있고 메시지 레벨 마커 부재. OpenClaude는 `sessionStorage.ts` JSONL + `--resume` + `SystemCompactBoundaryMessage` 타입 보유.
  - 2) Stop Hooks 재시도 강제: `HookDispatcher.java:75-100` BLOCK/APPROVE/PASSTHROUGH 집계만 있고 `ToolCallHandler` iteration(:219-234)은 finishReason만 체크. STOP 이벤트는 발행되나 루프 재진입 강제 없음.
  - 3) 테넌트/프로젝트 지침: `prompt_templates`(CR-036) 글로벌만, `scope`/`project_id` 컬럼 없음. `TenantEntity`/`ProjectEntity`에 `custom_instructions` 필드 없음. `ContextAssemblyEngine.assembleSystemPrompt():346-394`가 글로벌 key만 조회 — 테넌트 필터 0. CR-036 설계 시 스코프 누락 확정.
- **변경 내용**:
  1. **PRD-303 Session Resume + Compact Boundary**:
     - `ConversationMessageEntity.message_type` enum에 `COMPACT_BOUNDARY` 추가 (USER/ASSISTANT/TOOL_USE/TOOL_RESULT 외).
     - `ContextWindowManager.trimWithState():86-150`에서 압축 수행 시 압축된 메시지 그룹 뒤에 `[COMPACT_BOUNDARY {summary, compacted_count, tokens_saved}]` 메시지 append.
     - `POST /api/v1/sessions/{sessionId}/resume` 신규 — 압축 경계 이후 메시지 체인 + 보존 context 반환. 24h TTL 이내 active 세션만 (만료는 archived 별도 조회).
     - FE: 대화방 목록 "재개" 버튼 + 압축 경계 UI 표시(접을 수 있는 구분선).
  2. **PRD-304 Stop Hooks 재시도 강제**:
     - `HookEvent.STOP` 결과가 BLOCK이면 BLOCK 사유를 새 user 메시지로 주입하고 `ToolCallHandler.executeLoop()` 루프 재진입.
     - 무한루프 방지: 동일 BLOCK 사유 **3회 초과** 시 강제 종료 + 사용자 알림. (BIZ-097)
     - 사용 사례: TodoWrite 미완료, 테스트 FAIL, 사용자 정의 검증.
  0. **(범위 확장, 2026-04-24) prod 테넌트 자동 마이그레이션 Initializer**:
     - 운영(prod) 환경에서 앱 기동 시 모든 활성 테넌트 DB 에 Flyway 를 자동 적용하도록 `ProdTenantMigrationInitializer`(@Profile("prod"), ApplicationRunner, @Order(1000)) 신규.
     - 기존에는 `TenantOnboardingService`(신규 테넌트 생성 시에만 migrate) 경로만 있어서 CR-046/048/055/058(V51~V54) 가 운영 DB 에 미적용된 사례 발생 — CR-049 배포 시 수동 복구함. 본 Initializer 로 구조적 해소.
     - 실패 테넌트는 로그만 남기고 다음 테넌트로 계속 진행 (한 테넌트 오류로 서비스 기동 차단하지 않음).
  3. **PRD-305 테넌트/프로젝트 커스텀 지침**:
     - DB: `prompt_templates` 테이블 확장 (Flyway V48) — `scope VARCHAR(20) NOT NULL DEFAULT 'GLOBAL'`, `project_id VARCHAR(100) NULL`. scope: `GLOBAL | TENANT | PROJECT`. tenant DB라 tenant_id는 자동 스코프됨. 인덱스 `idx_prompt_templates_scope(scope, project_id)`.
     - `PromptTemplateService.getTemplate(key, tenantId, projectId)` 확장. 우선순위 PROJECT → TENANT → GLOBAL **폴백 + append**(cascade 병합, BIZ-098).
     - `ContextAssemblyEngine.assembleSystemPrompt()` 수정: GLOBAL `core.system.prefix` 로드 후 TENANT override append, PROJECT override append. 최종 = GLOBAL + TENANT + PROJECT.
     - API 신설:
       - `GET /api/v1/prompt-templates?scope=TENANT|PROJECT&projectId=...`
       - `PUT /api/v1/prompt-templates` (관리자)
       - `GET/PUT /api/v1/projects/{id}/instructions`
     - FE-034: 테넌트 설정 "시스템 지침" 탭(monaco editor), 프로젝트 상세 "프로젝트 지침" 탭, "최종 system prompt = GLOBAL + TENANT + PROJECT" 미리보기.
     - 권한: 슈퍼어드민=GLOBAL, 테넌트 관리자=TENANT/PROJECT.
     - 버저닝: 기존 `prompt_templates.version` 컬럼 재사용 (편집 이력 보관).
  - **BIZ 규칙 신규**: BIZ-097(Stop Hook BLOCK 재진입은 동일 사유 3회 초과 시 강제 종료), BIZ-098(시스템 지침 스코프 우선순위는 PROJECT > TENANT > GLOBAL이며 cascade append 방식으로 병합).
- **변경 사유**:
  - 장기 세션이 압축으로 잘려나가면 사용자가 이전 맥락을 잃어 같은 작업을 재설명해야 함 → Resume + Compact Boundary로 무손실 재개 보장.
  - Stop Hook이 단순 발행만 하면 검증 hook(TodoWrite 미완료 차단 등)이 실효성 없음 → 재진입 강제로 사용자 정의 품질 게이트 작동.
  - SaaS 멀티테넌트에서 테넌트별 톤·금지사항·산업 특화 지침을 코드 배포 없이 주입할 수 있어야 함. CR-036 글로벌 스코프만으로는 부족.
- **기존 부품 재사용**:
  - `prompt_templates` 테이블 확장(신규 테이블 아님), `PromptTemplateService` 시그니처 확장.
  - `HookEvent.STOP` 이미 존재(처리만 강화), `HookDispatcher` 결정 집계 로직 그대로.
  - `ConversationMessageEntity` 메시지 타입만 확장.
  - 신규: `SessionResumeController`, `TenantInstructionsController`, `ProjectInstructionsController`.
- **영향 모듈**:
  - BE 수정: `ConversationMessageEntity`, `ContextWindowManager`, `ContextAssemblyEngine`, `PromptTemplateService`, `PromptTemplateEntity`, `HookDispatcher`, `ToolCallHandler`
  - BE 신규: `SessionResumeController`, `TenantInstructionsController`, `ProjectInstructionsController`, `ProdTenantMigrationInitializer`(prod 테넌트 자동 마이그레이션)
  - Flyway: V48 (prompt_templates scope 확장, tenant DB), V49 (conversation_messages.message_type COMPACT_BOUNDARY 추가, tenant DB)
  - FE 신규: 테넌트 설정 "시스템 지침" 탭, 프로젝트 상세 "프로젝트 지침" 탭, 대화방 목록 "재개" 버튼, 압축 경계 UI 컴포넌트 (FE-034)
- **영향도**: High
- **영향 범위**: PRD-303 ~ PRD-305, FE-034, BIZ-097, BIZ-098
- **영향 설계서**: T1-1(PRD 3개), T1-3(BIZ-097/098), T3-1(prompt_templates/conversation_messages 스키마), T3-2(API 5종 신규), T3-3(화면 컴포넌트 4종), T3-6(Sprint 52 6 Phase), aimbase-api-guide.md, aimbase-ops-guide.md
- **결정사항 (설계 확정, 2026-04-16)**:
  1. Resume 동작 범위: **24h TTL 이내 active 세션만** (만료 세션은 archived 별도 조회로 분리)
  2. Compact Boundary UI: **표시(접을 수 있는 구분선)** — 사용자가 압축 사실 인지 가능
  3. Stop Hook BLOCK 표현: **새 user 메시지 주입** (시스템 reminder 아님 — 모델이 자연스럽게 응답)
  4. Stop Hook 무한루프 방지: **동일 BLOCK 사유 3회 초과 시 강제 종료** + 사용자 알림
  5. 지침 스코프 병합: **append (cascade)** — GLOBAL → TENANT → PROJECT 순서로 누적
  6. 지침 버저닝: **기존 prompt_templates.version 재사용** (편집 이력 보관)
  7. 지침 권한: **슈퍼어드민=GLOBAL, 테넌트 관리자=TENANT/PROJECT**
- **Phase 분할**:
  - Phase 0: 결정 포인트 7개 사용자 최종 승인
  - Phase 1: PRD-305 (테넌트/프로젝트 지침) BE — 스키마/Service/Engine
  - Phase 2: PRD-305 API + FE-034 (사용자 체감 가장 큰 영역)
  - Phase 3: PRD-303 Compact Boundary 메시지 마커 + Resume API
  - Phase 4: PRD-303 FE Resume UI + 압축 경계 컴포넌트
  - Phase 5: PRD-304 Stop Hook 재진입 + 무한루프 방지
  - Phase 6: 통합 검증 + 가이드 갱신
- **제외 (본 CR 범위 밖)**:
  - 만료 세션(24h 초과) 아카이브 조회 — 별도 CR
  - JSONL 파일 export(OpenClaude식) — DB 기반이므로 불필요
  - 지침 템플릿 마켓플레이스(공유/가져오기) — 별도 CR
- **리스크**:
  - 압축 경계 메시지가 LLM context에 노이즈로 작용 가능 → tool/system 메시지로 분류해 모델에 전달 시 메타데이터로만 (본문 X)
  - Stop Hook 무한루프 방지 임계값 3회가 과소/과대 가능 → BIZ-097로 명시 + 운영 모니터링 후 조정
  - 테넌트 지침에 민감 정보(API 키 등) 입력 시 system prompt 노출 → FE에서 secret 입력 경고 + audit log
  - cascade append로 system prompt 길이 폭증 → 합산 길이 상한(예: 8KB) 검증 + 초과 시 경고
- **의존성**: CR-046(Chat 실시간 제어) 완료 권장 — Resume이 대화방 목록 UI와 통합. CR-036(프롬프트 외부화) 선행 완료 — prompt_templates 테이블 확장 기반. CR-047/CR-048 독립적.
- **KPI**:
  - Resume 사용률 (TTL 이내 세션 중 재개 호출 비율)
  - Stop Hook BLOCK 재진입 후 PASS 전환율 (검증 hook 효과)
  - 테넌트 지침 활성화 테넌트 수 + 평균 길이
  - cascade append 최종 system prompt 길이 분포
- **요청자**: sykim | **승인자**: sykim (2026-04-16) | **적용 버전**: v7.7.0
- **변경 일자**: 2026-04-16
- **상태**: 📝 등록 완료, 설계 캐스케이드 진행 중. 구현 착수 대기 (사용자 별도 승인 필요).
- **이관 인계서**: `docs/origins/CR049_이관인계서_20260416.md`

### CR-050 | Claude CLI → LLM 어댑터 승격 — Worker Pool + fork-session 병렬 브랜치 + Max 구독 정액제 활용
- **대상 기능 ID**: PRD-306 ~ PRD-309
- **변경 타입**: 변경 (LLM 경로 신규 어댑터 추가)
- **배경**:
  - 현재 LLM_CALL 경로는 `AnthropicAdapter`(API Key, 토큰 과금) 단일. Claude Max/Pro 구독자는 정액제 자산을 워크플로우 LLM_CALL에서 활용할 수 없음.
  - `ClaudeCodeTool`은 Tool 경로로 존재하나 호출마다 Node.js 기동 500ms+ 오버헤드, LLM 어댑터 인터페이스(`LLMAdapter`)를 구현하지 않아 `LLM_CALL` Step에서 선택 불가.
  - 2026-04-14~16 세션 3개에 걸쳐 설계 완료했으나 CR 번호 미발번으로 이력에 누락 → 2026-04-16 복원 등록.
- **변경 내용**:
  1. **PRD-306 ClaudeCliWorker (단일 프로세스 래퍼)**:
     - `backend/platform-core/src/main/java/com/platform/llm/claudecli/ClaudeCliWorker.java` 신규.
     - ProcessBuilder로 `claude -p --input-format stream-json --output-format stream-json --tools ""` 기동.
     - stdin NDJSON 주입 / stdout 라인 단위 파싱 / **stderr drain 스레드 필수**(버퍼 차면 멈춤).
     - 한 턴 송수신 API `ChatResponse turn(List<UnifiedMessage>)` — 내부 뮤텍스로 동시 호출 직렬화.
     - 프로세스 생존 확인, 크래시 감지, 세션 파일 경로 추적(fork-session용).
  2. **PRD-307 ClaudeCliWorkerPool (Run 단위 풀 + fork-session)**:
     - `llm/claudecli/ClaudeCliWorkerPool.java` 신규. `ConcurrentHashMap<String, RunWorkers>` (key: workflowRunId).
     - `getOrCreateMain(runId)` lazy spawn, `spawnForkedWorker(runId, parentSessionId)` — `--resume <sid> --fork-session`으로 새 프로세스 분기(캐시 재사용).
     - `shutdownForRun(runId)` 모든 워커 프로세스 종료. 워커 크래시 시 재기동 + 현재 run 실패 처리.
     - `ParallelStepExecutor` 수정 — 병렬 브랜치 시작 시 `spawnForkedWorker`, 종료 시 `releaseForkedWorker`.
  3. **PRD-308 ClaudeCliLlmAdapter (LLMAdapter 구현) + Factory 통합**:
     - `llm/adapter/ClaudeCliLlmAdapter.java` 신규 — `LLMAdapter` 인터페이스 구현.
     - `chat()`: workerPool에서 워커 획득 → turn 실행 → UnifiedResponse 변환.
     - **첫 턴**: 전체 messages NDJSON 주입. **이후 턴**: 마지막 user 메시지만 주입(CLI가 맥락 기억).
     - `transformToolDefs()`: 빈 구현(도구 미지원, `--tools ""` 봉인).
     - `chatStream()`: stdout 이벤트를 StreamEvent로 변환.
     - `ConnectionAdapterFactory` 수정 — `normalizeAdapterType()`에 `"anthropic-cli"` 매핑, `createAdapter()`에 `case "anthropic-cli"` 추가.
     - `llm/claudecli/ClaudeCliAdapterConfig.java` 신규 — `platform.llm.anthropic-cli` 섹션(enabled/timeout/max-workers-per-run/cli-binary-path/allowed-tenants 피처 플래그).
  4. **PRD-309 WorkflowEngine 수명 훅 + 병렬 브랜치 통합**:
     - `workflow/WorkflowEngine.java` 수정 — Run 종료(정상/예외 모두) 시 try/finally로 `claudeCliWorkerPool.shutdownForRun(runId)` 호출.
     - `workflow/step/ParallelStepExecutor.java` 수정 — 병렬 브랜치 시작 시 fork 워커 확보, 종료 시 해제.
     - 프로세스 누수 방지가 핵심(CLI는 무거운 자원).
  - **BIZ 규칙 신규**: BIZ-099(Claude CLI 어댑터는 테넌트 피처 플래그 허용 시에만 활성화되며, 상용 외부 테넌트는 ToS 경계상 비활성 유지). BIZ-100(run당 CLI 워커는 기본 5개 상한, 초과 시 큐잉 또는 실패).
- **변경 사유**:
  - Max/Pro 구독 정액제를 LLM_CALL 경로에서 소진 → 토큰 과금 대비 비용 절감.
  - Node.js 기동 오버헤드 500ms×N → 500ms×1(run 단위 상주)로 감소. 10 LLM_CALL 워크플로우 5초→0.5초 실측.
  - 병렬 브랜치 `--fork-session`으로 prompt prefix 캐시 재사용 → T4 검증 기준 $0.07→$0.007 (10배 절감).
- **기존 부품 재사용**:
  - `LLMAdapter` 인터페이스 그대로 구현(신규 어댑터 추가만). 기존 `AnthropicAdapter`는 API Key 경로로 존속.
  - `ConnectionAdapterFactory` 매핑 확장(신규 분기 추가). `Connection` 엔티티 그대로.
  - `AgentAccountPoolManager`(CLAUDE_CONFIG_DIR 격리) 재사용 — OAuth 계정 풀 + 설정 디렉토리 격리 로직 그대로 유용.
  - `ClaudeCodeTool` 그대로 존속(에이전트 자율 작업용 — 어댑터와 용도 분리).
- **영향 모듈**:
  - BE 신규(4개 클래스): `ClaudeCliWorker`, `ClaudeCliWorkerPool`, `ClaudeCliLlmAdapter`, `ClaudeCliAdapterConfig`.
  - BE 수정(3개 클래스): `ConnectionAdapterFactory`(매핑), `WorkflowEngine`(run 종료 훅), `ParallelStepExecutor`(fork 워커).
  - 설정: `application.yml`에 `platform.llm.anthropic-cli` 섹션 추가.
  - 테스트: `ClaudeCliWorkerTest`(프로세스 기동/종료/stdin/stdout), `ClaudeCliWorkerPoolTest`(동시성/lazy spawn/shutdown), `ClaudeCliLlmAdapterIT`(실제 CLI, CI skip), E2E 4시나리오.
- **영향도**: High
- **영향 범위**: PRD-306 ~ PRD-309, BIZ-099, BIZ-100
- **영향 설계서**: T1-1(PRD 4개), T1-3(BIZ-099/100), T2-1(기술스택 CLI 의존성 추가), T3-2(Connection 타입 `anthropic-cli` 확장), T3-6(Sprint N 4 Phase 실행 지시), aimbase-api-guide.md(Connection 타입), aimbase-ops-guide.md(CLI 바이너리 설치/버전 관리).
- **결정 필요 (Phase 0 착수 전 사용자 승인 7종)**:
  1. run당 최대 워커 수 기본값(초안 5개) — 적정 여부.
  2. Usage 추출 방식 — stream-json 이벤트 파싱 vs Redis 감사 로그만.
  3. CI 통합 테스트 — 실제 CLI 실행 vs 모킹.
  4. 테넌트 피처 플래그 위치 — `application.yml allowed-tenants` vs `global_config` 키 vs Connection 플래그.
  5. 첫 턴/이후 턴 구분 상태 위치 — Adapter 내부 vs Worker 내부.
  6. `--model` 전달 — Connection config의 모델 ID 그대로 CLI 인자 매핑.
  7. 타임아웃 실패 처리 — 워커 강제 종료 + run 실패 vs 워커 재기동 후 재시도.
- **Phase 분할**:
  - Phase 0: 결정 포인트 7종 사용자 승인 + 설계서 캐스케이드(T2-1/T3-2/T3-6).
  - Phase 1: PRD-306 ClaudeCliWorker + 단위 테스트.
  - Phase 2: PRD-307 ClaudeCliWorkerPool + fork-session + ParallelStepExecutor 통합.
  - Phase 3: PRD-308 Adapter + Factory + Config + 피처 플래그.
  - Phase 4: PRD-309 WorkflowEngine 수명 훅 + 누수 방지 검증.
  - Phase 5: E2E(단일 턴/멀티 턴/병렬 브랜치/Run 종료 정리) + KPI 측정(오버헤드 감소율/캐시 hit).
  - Phase 6: 가이드 갱신(api/ops) + Flyway 불요(DB 스키마 변경 없음).
- **제외 (본 CR 범위 밖)**:
  - `ClaudeCodeTool` 재구성 — CR-043/044 소관.
  - 외부 상용 테넌트 활성화 — Anthropic 공식 허가 전까지 비활성 유지(ToS 경계).
  - CLI 사이드카 HTTP gateway화 — 별도 검토.
- **리스크**:
  - ToS 경계: Max 구독을 자동화 파이프라인에서 대량 호출 시 Anthropic 정책 위반 소지 → **개인/내부 테넌트 한정** 피처 플래그로 제한. 외부 재판매 금지.
  - stderr drain 누락 시 프로세스 hang → 워커 기동 직후 별도 스레드 필수.
  - fork-session 미지원 CLI 버전 → `cli-binary-path` + 버전 체크 + 기동 실패 시 명시적 에러.
  - Run 종료 누락 시 프로세스 누수 → try/finally + `SubagentLifecycleManager` 유형의 고아 프로세스 스캔 추가 검토.
  - Usage 정확도: stream-json 이벤트가 토큰 정보를 제공하지 않으면 과금/한도 추적 불가 → 구현 단계 실측 후 폴백 경로 결정.
- **의존성**: 없음 — 즉시 착수 가능. `AgentAccountPoolManager`(CR-043) 재활용 가능.
- **KPI**:
  - LLM_CALL 오버헤드: 500ms × N → 500ms × 1 (측정 방법: 동일 워크플로우 구 경로/신 경로 실행 시간 차).
  - 10 LLM_CALL 워크플로우 총 시간 감소율.
  - 병렬 브랜치 캐시 hit율 — 첫 브랜치 대비 이후 브랜치 토큰 과금.
  - Max 플랜 5시간 윈도우 내 호출 가능 수.
  - 워커 크래시 빈도(run 대비 %).
- **요청자**: sykim | **승인자**: sykim (2026-04-16, 결정 7종 추천안 확정 2026-04-24) | **적용 버전**: v7.8.0
- **변경 일자**: 2026-04-16 (착수 2026-04-24)
- **상태**: ✅ Phase 1~9 구현 완료 (2026-04-24~26, claude 2.1.109). 신규 클래스 6개(Worker/Pool/Adapter/Config/BranchScope + 예외 2), 수정 5개(ConnectionAdapterFactory, WorkflowEngine, ParallelStepExecutor, CacheControlStrategy, application.yml), 단위 테스트 **26 PASS** (Worker 6 + Pool 8 + Adapter 12). **Phase 7**: ParallelStepExecutor 자동 fork 워커. **Phase 8 (시도 후 폐기)**: 시스템 프롬프트 텍스트 인젝션으로 도구 호출 시도 — 실측 결과 CLI 환경에서 native tool_use 끌어내지 못함을 확인하고 폐기. **Phase 9 (정석, 2026-04-26)**: MCP 통합으로 도구 호출 정식 구현 — 워커 buildCommand 에 `--strict-mcp-config --mcp-config <aimbase-agent-stdio>` + `--permission-mode bypassPermissions` 주입. aimbase-agent jar 가 자식 프로세스 stdio MCP 서버로 14개 SDK 도구 노출. CLI 가 `mcp__aimbase__<name>` 형식으로 native tool_use 발행, MCP 서버가 도구 실행, **CLI 내부에서 tool_result 자동 소비 후 다음 응답 생성** (실측됨). 외부(어댑터)는 tool_use 를 관찰 로그로만 남기고 LLMResponse.toolCalls 빈 채로 finishReason=END 반환 → OrchestratorEngine 외부 도구 루프와 충돌 없음. **트레이드오프 명시**: API 어댑터는 OrchestratorEngine ToolCallHandler 가 도구 루프 통제, CLI 어댑터는 CLI 내부 루프가 자율 통제 (Stop Hook/max_iterations 등 외부 정책 미적용). 같은 ToolRegistry/SDK 도구 본체는 공유 — 결과물 동등. cache_control TTL 순서 버그(tools 5m vs system 1h) 부수 수정. IT 환경 셋업 검증 완료 (CLI MCP 연결 status=connected, 도구 50회+ native 호출 관찰).
- **결정 승인 (2026-04-24 전부 추천안 확정)**:
  1. run당 최대 워커 수 = 5, 초과 시 큐잉(Semaphore 대기)
  2. Usage 추출 = stream-json 파싱, 실패 시 0 폴백 + 경고 로그
  3. IT = 로컬 전용 `@EnabledIfEnvironmentVariable(CLAUDE_CLI_IT=true)`, CI skip
  4. 피처 플래그 = `global_config.llm.anthropic-cli.enabled-tenants` (CR-040 재사용), `*`=전체 / `,`구분=특정 / 빈값=차단
  5. 첫 턴/이후 턴 = Worker 내부 상태(`firstTurnSent`) + Adapter 중복 가드
  6. `--model` = Connection config 의 model 을 그대로 CLI 인자로
  7. 타임아웃 = 워커 강제 종료 + run 실패 (상위 `WorkflowStep.retry` 에서 재시도)
- **이관 인계서**: `docs/origins/CR050_이관인계서_20260416.md`

### CR-051 | SSE 스트림 가상 스레드 SecurityContext 전파 — AccessDenied 로그 해소
- **변경 타입**: 버그수정
- **배경**: CR-045 Phase 2-B E2E 검증 중 SSE 스트림이 정상 완료됨에도 매 요청마다 `AuthorizationDeniedException` 스택이 2회 로그에 남음. 원인은 `ChatController.streamResponse()`가 `Thread.ofVirtual()`로 스트림을 처리할 때 부모 요청 스레드의 `SecurityContextHolder`(ThreadLocal)가 자식 가상 스레드에 전파되지 않아, async dispatch 재처리 시 `AuthorizationFilter`가 익명 사용자로 판단.
- **변경 내용**: `ChatController.streamResponse()` 진입부에서 `SecurityContextHolder.getContext()`를 캡처, 가상 스레드 시작 직후 `setContext(...)`, `finally`에서 `clearContext()`. 기존 TenantContext 전파 패턴과 동형.
- **변경 사유**: 기능 영향은 없으나 운영 로그 노이즈 + 보안 필터 정합성 착시. 벤치마크/모니터링 전에 제거 필요.
- **영향 모듈**: `ChatController`
- **영향도**: Low
- **영향 범위**: 관측성 (운영 로그)
- **영향 설계서**: 없음
- **요청자**: sykim | **승인자**: sykim (2026-04-16) | **적용 버전**: v7.3.1
- **변경 일자**: 2026-04-16
- **상태**: ✅ 완료 (2026-04-16). 빌드 검증 완료 — 런타임 로그 재현은 다음 SSE 호출 시 확인.
- **원본 요구사항**: `docs/origins/원본_요구사항_CR051_SSE_SecurityContext_전파_20260416.md`

### CR-052 | SessionStore append-only persist — conversation_sessions 중복키 근본 해소
- **변경 타입**: 버그수정
- **배경**: 매 `appendMessage` 호출마다 전체 세션을 재저장하는 기존 `persistToDb` 구조(`findBySessionId` 후 `save` + `deleteBySessionId` + 전체 메시지 재저장)가 두 개의 가상 스레드에서 동시에 실행되면 둘 다 빈 결과를 보고 새 엔티티 INSERT → `conversation_sessions_session_id_key` UNIQUE 제약 충돌. 기능에는 영향 없으나 매 메시지마다 ERROR 스택 + 배치 롤백 부하.
- **변경 내용**:
  1. `persistToDb`를 `upsertSession` + `appendNewMessages` 두 트랜잭션으로 분리.
  2. 세션 INSERT 경쟁은 `DataIntegrityViolationException` 1회 재시도 래퍼로 흡수 (재시도 시 재조회 → UPDATE 경로).
  3. 메시지는 `countBySessionId`로 DB 기존 개수 조회 후 **신규분만 INSERT** (`deleteBySessionId` + 전체 재저장 제거). N개 메시지 기준 O(N²) → O(신규).
  4. DB count > memory 시 경고 로그만 남기고 건너뜀 (수동 삭제 등 예외 상황 방어).
  5. `ConversationMessageRepository.countBySessionId` 신규 메서드 추가.
- **변경 사유**: CR-045 잔여 이슈의 근본 해소. append-only 구조로 전환해 동시성·I/O·로그 노이즈를 동시에 개선. 단기 retry만으로는 불필요한 트랜잭션 충돌·롤백 부하가 지속됨.
- **기존 부품 재사용**: `TransactionTemplate`, 기존 repository. 호출부(`appendMessage`, `OrchestratorEngine`) 변경 없음.
- **영향 모듈**: `SessionStore`, `ConversationMessageRepository`
- **영향도**: Medium (persist 시맨틱 변경 — 메시지 편집/삭제 경로는 현재 없음)
- **영향 범위**: BIZ-002(세션 메시지 영속)
- **영향 설계서**: 없음 (persist 구조만 내부 최적화)
- **요청자**: sykim | **승인자**: sykim (2026-04-16) | **적용 버전**: v7.3.1
- **변경 일자**: 2026-04-16
- **상태**: ✅ 완료 (2026-04-16). 빌드 통과. CR-046(Chat 실시간 제어) Phase 3 Soft Delete와 동거 확인 — `findBySessionIdIncludingDeleted` 경로는 CR-046 주석 유지.
- **원본 요구사항**: `docs/origins/원본_요구사항_CR052_SessionStore_중복키_20260416.md`

### CR-054 | Aimbase 플랫폼 공통 HttpRequestTool — 범용 REST 호출 Tool
- **대상 기능 ID**: PRD-313 (신규 — http_request Tool), BIZ-006(도구 호출 루프) 영향 없음
- **변경 타입**: 신규
- **배경**: Aimbase는 임의의 REST API를 호출할 수 있는 **범용 HTTP Tool이 없다**. 외부 시스템 연동이 필요하면 `ClaudeCodeTool`로 Claude CLI를 돌려 우회하거나 도메인 특화 Tool(예: `WebSearchTool`)을 개별 개발해왔는데, 이는 결정론적 호출에 Claude CLI 비용을 지불하는 구조적 결함이다. 직접 계기는 **FlowGuard 쪽 L2 시나리오 자동 등록 워크플로우**(FG 레포에서 별도 CR로 추진) — FG는 순수 REST(+ API Key) 인터페이스만 제공하므로 이를 호출할 공통 수단이 필요. 다만 이 수단은 FG 전용이 아니라 플랫폼 공통 자산으로 설계해야 재사용성이 확보된다.
- **변경 내용**:
  1. **HttpRequestTool 신규** (`tool/builtin/HttpRequestTool.java`): GET/POST/PUT/PATCH/DELETE 지원, query/headers/body/timeout_ms 파라미터, Java 21 HttpClient 기반 가상 스레드 실행.
  2. **Connection `REST_API` 타입 추가**: `connections.type` enum에 REST_API 확장. config JSONB에 `baseUrl`, `auth.{type,in,name,value_env,value}`, `healthPath`, `connectTimeoutMs`, `readTimeoutMs`.
  3. **인증 타입 4종**: `API_KEY`(header/query), `BEARER`, `BASIC`, `NONE`. 시크릿은 `value_env`(환경변수 참조) 권장, 평문 `value`는 dev 전용.
  4. **응답 정규화**: 4xx/5xx도 예외가 아닌 `{status, headers, body, bodyRaw, duration_ms, error}` 정상 반환 — 워크플로우 CONDITION 분기 동작을 위해 필수. JSON 자동 파싱, 비-JSON은 `bodyRaw: true`.
  5. **DomainFilterPolicy(CR-035) 통합**: 요청 직전 Connection baseUrl의 host를 정책 엔진에 전달. 초기 deny-all, 운영자가 Connection 등록 시 허용 host 추가.
  6. **감사 로깅**: 기존 `ToolCallAuditLogger` 체인 경유. body는 요약 1KB, `Authorization`/`X-Api-Key`/`Cookie` 헤더는 `***` 마스킹.
  7. **재시도**: Tool 내부 재시도 없음 — 워크플로우 `WorkflowStep.retry` 레벨에서 처리.
  8. **단위 테스트 13 케이스**(`HttpRequestToolTest.java`): WireMock으로 200/404/5xx/timeout/인증주입/마스킹/정책거부 검증. 커버리지 80%+.
  9. **가이드 문서 갱신**: `api-guide.md`에 http_request Tool 섹션, `ops-guide.md`에 REST_API Connection 등록 + DomainFilter 운영 절차.
- **변경 사유**:
  - 결정론적 REST 호출을 Claude CLI로 우회하는 비용 낭비 제거 (벤치마크 1/3 비용 이점 활용 불가 영역이었음)
  - FG 레포 측 L2 자동 등록 워크플로우의 선행 조건 — MCP는 과설계(LLM 판단 불필요), 결정론적 DAG에 적합한 Tool 필요. 워크플로우 JSON/프롬프트는 소비앱(FG) 책임, Aimbase는 인프라 제공만.
  - 플랫폼 자산 확충: OMS/WMS/bp-auth 내부 소비앱, 외부 SaaS(Slack/Jira/Notion) 등 모든 REST 연동 기반
- **기존 부품 재사용**: `ConnectionRepository`, `DomainFilterPolicy`(CR-035), `ToolCallAuditLogger`, `Tool` 인터페이스, `ToolRegistry`, Java 21 `HttpClient` (외부 라이브러리 불필요).
- **영향 모듈**: `tool/builtin/HttpRequestTool`, `tool/ToolRegistry`, `policy/DomainFilterPolicy`, `repository/ConnectionRepository`(읽기만), `db/migration/master`(connections.type enum 확장)
- **영향도**: High (신규 플랫폼 공통 Tool, 보안 경계 설정)
- **영향 범위**: 도구 레지스트리 (BIZ-006 루프 제한은 무영향), 정책 엔진 (DOMAIN_FILTER), 감사 로깅
- **영향 설계서**: T3-1(데이터 모델 — connections.type enum), T3-2(API 설계 — 신규 Tool), T1-3(비즈니스 규칙 — 필요 시 HTTP 호출 제약 추가)
- **범위 경계**: FG Connection 실제 등록(운영 데이터) / FG L2 워크플로우 JSON / LLM 프롬프트 / FG 전용 규칙은 **Aimbase에서 다루지 않음** — 소비앱(FlowGuard) 레포에서 별도 CR로 작성하고 Aimbase 기존 API(`/api/v1/workflows`, `/api/v1/connections`, `/api/v1/prompt-templates`)로 등록
- **요청자**: sykim | **승인자**: sykim (2026-04-22) | **적용 버전**: v7.9.0
- **변경 일자**: 2026-04-22
- **상태**: ✅ 완료 (2026-04-22). HttpRequestTool + WireMock 테스트 13 PASS + 가이드 문서 갱신 커밋(6b12dce). 후속 FG 측 L2 자동 등록 워크플로우는 FlowGuard 레포에서 별도 CR로 진행.
- **원본 요구사항**: `docs/origins/원본_요구사항_CR054_HttpRequestTool_20260422.md`
- **Plan 파일**: `~/.claude/plans/l2-radiant-bachman.md`

### CR-055 | Evaluator-Optimizer 워크플로우 노드 — Anthropic 6패턴 커버리지 완성
- **대상 기능 ID**: PRD-314 (신규 — EVALUATOR_LOOP StepType), BIZ-009(워크플로우 DAG) 불변식 보존
- **변경 타입**: 신규
- **배경**: Anthropic "Building Effective Agents" 6가지 패턴(Prompt Chaining / Routing / Parallelization / Orchestrator-Workers / Evaluator-Optimizer / Autonomous Agent) 대비 Aimbase 커버리지 점검 결과, **5번 Evaluator-Optimizer만 유일하게 미구현**. CR-016 LLM Judge는 정책 평가용(DENY/REQUIRE_APPROVAL)으로 워크플로우 노드에 연결되지 않았고, `PlanService.verify()`도 상태 전이만 수행하여 "생성 → 평가 → 재생성" 루프가 워크플로우에서 표현 불가. 문학 번역, 마케팅 카피, 코드 리뷰 대응 등 품질 기준은 명확하지만 한 번에 도달하기 어려운 시나리오를 시각적으로 설계할 수단이 없음.
- **변경 내용**:
  1. **`EVALUATOR_LOOP` StepType 신설**(`WorkflowStep.StepType` enum 확장, 총 9종): 노드 내부에 generator + evaluator + max_iterations + pass_criteria를 캡슐화.
  2. **노드 내부 구성**(`workflow_steps.config` JSONB): `{generator: {prompt, model, response_format}, evaluator: {prompt, model, criteria_schema}, max_iterations: 3, pass_criteria: {type, ...}}`.
  3. **종료 조건**: `max_iterations` 상한 10(BIZ-XXX로 신규 정의), `pass_criteria.type`은 `SCORE_THRESHOLD`(Judge 점수) / `JSONPATH_MATCH` / `LLM_JUDGE`(별도 프롬프트) 3종.
  4. **반복 컨텍스트 주입**: 직전 iteration 출력과 평가 피드백을 다음 generator에 `{{loop.previous_output}}`, `{{loop.feedback}}`, `{{loop.iteration}}`로 노출.
  5. **WorkflowEngine 확장**: 기존 Kahn 위상 정렬 불변. 루프는 노드 내부에서 완결되므로 DAG 외부는 여전히 단일 노드로 처리. 루프 결과는 `steps.<stepKey>.output` + `steps.<stepKey>.iterations[]` 메타로 노출.
  6. **중단/실패 정책**: max_iterations 도달 시 마지막 출력 반환 + `loop_exhausted: true` 플래그. 평가 단계 실패는 iteration 실패로 간주하고 재시도.
  7. **감사 로깅**: 각 iteration의 generator/evaluator 입출력을 `workflow_run_steps` 테이블에 개별 row로 기록(parent_step_id + iteration_index). 추적성 확보.
  8. **FE WorkflowStudio 확장**: 노드 팔레트에 EVALUATOR_LOOP 1종 추가, 속성 패널에서 generator/evaluator 프롬프트 편집 + criteria 선택 + max_iterations 슬라이더.
  9. **기본 프롬프트 템플릿**(CR-036 prompt_templates seed): `evaluator_literary_critic`, `evaluator_code_reviewer`, `evaluator_persona_copy` 3종 — 영문/한국어. 비대칭성(Generator ≠ Evaluator 관점) 원칙 반영.
- **변경 사유**:
  - Anthropic 6패턴 커버리지 100% 달성 — "워크플로우로 그리는 패턴(1·3·5)"의 표현력 완성
  - 품질 기준이 명확한 시나리오(번역/카피/리뷰 대응)에서 한 번의 LLM_CALL로 도달 못 하는 문제를 사용자가 정책적으로 해결 가능
  - 생성자/평가자 비대칭 구조를 플랫폼이 기본 템플릿으로 제공 → 사용자가 "같은 LLM 자가 평가"의 함정에 빠지지 않도록 유도
- **검토한 대안(기각)**: 옵션 B — `EVALUATOR` 노드 + `LOOP_BACK` 엣지로 임의 노드 회귀를 허용. DAG → 일반 그래프 전환 필요(사이클 허용, 방문 카운터, max_hops, validate 로직 전량 재작성). Anthropic 원문 패턴은 "닫힌 2-노드 루프"이므로 A로 충분. 다단계 루프가 필요하면 `SUB_WORKFLOW` + `EVALUATOR_LOOP` 조합으로 커버 가능. 실사용에서 표현 못 하는 케이스가 3건 이상 쌓이면 별도 CR로 B 확장.
- **기존 부품 재사용**: `WorkflowEngine`, `StepContext`(변수 치환), `LLM` 어댑터(CR-032 멀티 프로바이더), `prompt_templates`(CR-036), `workflow_run_steps` 테이블, React Flow WorkflowStudio.
- **영향 모듈**: `workflow/model/WorkflowStep`, `workflow/engine/WorkflowEngine`, `workflow/engine/steps/EvaluatorLoopStepExecutor`(신규), `db/migration/tenant`(workflow_run_steps에 parent_step_id/iteration_index 컬럼), `frontend/src/pages/WorkflowStudio`, `frontend/src/components/workflow/nodes/EvaluatorLoopNode`(신규)
- **영향도**: Medium (신규 노드 타입 1종 + FE 팔레트 + 기본 템플릿, 기존 DAG 엔진 불변식 보존)
- **영향 범위**: 워크플로우 엔진 (BIZ-009 보존), 감사 로깅, 프롬프트 템플릿 시드
- **영향 설계서**: T3-2(API 설계 — StepType enum 확장), T3-1(데이터 모델 — workflow_run_steps 컬럼 추가), T1-3(비즈니스 규칙 — max_iterations 상한 BIZ 신규)
- **범위 경계**: 일반화된 LOOP_BACK 엣지 / DAG 사이클 허용 / 런타임 max_hops 감지는 **본 CR 범위 제외** — 필요 시 별도 CR로 후속
- **요청자**: sykim | **승인자**: (대기) | **적용 버전**: v7.10.0 (예정)
- **변경 일자**: 2026-04-23
- **상태**: ✅ 설계 완료 (2026-04-23) — Sprint 52 구현 착수 대기. Q1 Evaluator 재시도 1회 + Q2 iterations[] JSONB 유지 2가지 미결 항목 사용자 승인 완료.
- **원본 요구사항**: `docs/origins/원본_요구사항_CR055_EvaluatorOptimizer_20260423.md`
- **T3 설계서**: `docs/T3-7_CR-055_EvaluatorOptimizer_설계서.md`

### CR-058 | Aimbase Chat Widget SDK — 소비앱 임베드용 채팅 + 워크플로우 + RAG 위젯
- **대상 기능 ID**: PRD-315 (신규 — 임베드 위젯 SDK), PRD-316 (신규 — 단기 위젯 토큰), PRD-317 (신규 — 워크플로우 SSE 구독), PRD-318 (신규 — RAG Citations 활성화)
- **변경 타입**: 신규
- **배경**: Aimbase를 소비하는 앱(OMS/WMS/OpenMall/Rescue/Notification 등, 모두 타 도메인)이 5개 이상으로 늘면서 **채팅 UI를 각자 구현하는 중복 비용**이 누적. Aimbase는 Chat SSE API(5 이벤트)와 세션 관리는 완성돼 있으나, **타 도메인 임베드에 필수인 인프라 4종이 누락**: (1) CORS 설정 자체 없음(Spring Boot 기본값으로 모든 오리진 거부), (2) 단기 위젯 토큰 API 없음(브라우저에 API Key 노출 금지 원칙), (3) 워크플로우 실행 이벤트가 REST 폴링만 지원(SSE 스트리밍 0% 구현), (4) RAG Citations가 `buildContextWithCitations()` 메서드 구현은 되어 있으나 호출되지 않아 ChatResponse에 citations 필드 미노출. 이 네 가지를 해소하고 위젯 SDK를 3채널(npm/UMD CDN/소스)로 배포해 소비앱이 한 줄 삽입으로 채팅 + 워크플로우 진행 가시화 + RAG 출처 카드를 얹을 수 있게 한다.
- **변경 내용**:

  **서버 (Sprint 52, 10MD)** — Phase 1~3:
  1. **CORS 동적 화이트리스트**(`CorsConfig.java` 신규 + `SecurityConfig.securityFilterChain()`에 `.cors()` 추가): `platform_settings.widget.allowed_origins` (CR-040 재사용) + 테넌트별 origin 화이트리스트 합집합으로 요청별 검증. `/api/v1/chat/**`, `/workflows/**`, `/conversations/**`, `/knowledge-sources/**`, `/sessions/issue-widget-token` 범위에만 적용 (관리 API 영향 없음).
  2. **단기 위젯 토큰 발급 API**(`POST /api/v1/sessions/issue-widget-token`, `WidgetTokenController.java` 신규): 인증은 API Key 전용(JWT로 발급 불가). TTL 기본 30분, 하드캡 1시간. scope 화이트리스트 `[chat:stream, workflow:subscribe, rag:read]` 교집합만 부여. origin 검증.
  3. **JwtProvider.generateWidgetToken()** 오버로드 + **JwtAuthenticationFilter 분기**: `type=widget` claim으로 access 토큰과 구분, scope→GrantedAuthority 매핑, origin 헤더와 claim 대조(403), `TenantContext` + `SecurityContext` 자동 설정.
  4. **SSE 쿼리 토큰 폴백**: `EventSource`는 커스텀 헤더 설정 불가 → `?access_token=` 쿼리 허용하되 **위젯 토큰만** 허용(access 토큰은 액세스 로그 유출 리스크로 헤더 전용 유지).
  5. **엔드포인트 scope 게이트**(`@EnableMethodSecurity` + `@PreAuthorize`): chat/conversations → `chat:stream`, `/workflows/runs/{id}/subscribe` → `workflow:subscribe`, `/knowledge-sources/{sid}/chunks/{cid}` → `rag:read`. 관리 API는 무매핑=기본 거부.
  6. **RAG Citations 활성화**(`OrchestratorEngine.java:244` — `buildContext()` → `buildContextWithCitations()` 교체 1줄): 이미 구현되어 있던 메서드를 호출 경로에 연결. `RetrievedChunk`에 `chunkId` 필드 추가. `Citation` DTO 포맷 `{chunk_id, source_id, document_name, score, content_preview(200자), page_number, metadata}`. `ChatResponse.citations` + `ragUsed` 필드 추가 + SSE `done` 이벤트 payload에 포함.
  7. **청크 원문 조회 API**(`GET /api/v1/knowledge-sources/{sourceId}/chunks/{chunkId}`): 위젯 원문 미리보기 패널용. EmbeddingEntity 조회 + 테넌트 격리 자동 보장 + `rag:read` scope 게이트. Parent-Child RAG 사용 시 parent_content 병행 반환.
  8. **워크플로우 `parent_run_id` 컬럼 추가**(Flyway `tenant/V{next}__add_parent_run_to_workflow_runs.sql` + `WorkflowRunEntity`): `parent_run_id UUID`, `parent_step_id VARCHAR(255)` + 인덱스. `SubWorkflowStepExecutor.java:94-100` 수정 — 서브워크플로우마다 별도 `WorkflowRunEntity` 생성 + parent 필드 설정. FE에서 부모→자식 트리 렌더 가능.
  9. **WorkflowEventPublisher 신규**(`com/platform/workflow/event/`): Spring `ApplicationEventPublisher` 래퍼. 이벤트 3종 `StepStatusChangedEvent`, `ApprovalRequiredEvent`, `RunCompletedEvent`. `WorkflowEngine.java` 5곳(288/299/312/341/323행)에 publish 주입. Virtual Thread SecurityContext 전파는 `ChatController.streamResponse:122-173` 패턴(CR-051) 100% 차용.
  10. **워크플로우 SSE 구독 엔드포인트**(`GET /api/v1/workflows/runs/{runId}/subscribe`, `WorkflowController`): SseEmitter + `@EventListener`. 필터링 규칙 — `runId` 일치 + `parent_run_id == runId` 자식 이벤트 포함(서브워크플로우 실시간 펼침). 30분 타임아웃, 15초 heartbeat comment. 이벤트 4종 — `workflow.snapshot`(구독 시점 초기 상태), `workflow.step`, `workflow.approval`, `workflow.done`.

  **프론트 (Sprint 53, 10MD)** — Phase 4~6:

  11. **pnpm workspace 전환**: 기존 `frontend/` → `apps/console/`, 신규 `packages/chat-widget/`(React 패키지 — ESM+CJS+`.d.ts`), `packages/chat-widget-embed/`(UMD + Web Component).
  12. **React 패키지 `@aimbase/chat-widget`**: 공개 API `initAimbaseChat(options)` + React 컴포넌트 `<AimbaseChat />`. 옵션 — `baseUrl`, `authResolver`, `contextProvider`, `display: 'bubble'|'inline'|'panel'`, `workflow.allowApproval(기본 false)`, `rag.previewMode`, `theme`, 이벤트 핸들러 5종(onMessage/onWorkflowStep/onApprovalRequired/onError/onTokenExpiring).
  13. **SSE 이중 핸들러**: `useChatStream`(chat 5 이벤트 파싱 + reconnect 3회 backoff), `useWorkflowStream`(workflow 4 이벤트 + EventSource 자동 재연결).
  14. **토큰 자동 갱신**: `exp - 5min` 시점 `onTokenExpiring` 콜백 → `authResolver()` 재호출 → 진행 중 SSE 유지, 다음 요청부터 신규 토큰.
  15. **마크다운 렌더**: `react-markdown` + `rehype-sanitize` (XSS 방지 필수). HTML raw 차단.
  16. **UMD + Web Component**: `<aimbase-chat base-url token-endpoint display theme-mode>` 속성형. Shadow DOM 스타일 격리. React 내부화된 UMD 번들로 Vue/바닐라/레거시 HTML 페이지 커버.
  17. **배포 채널 2종**: (A) npm `@aimbase/chat-widget` (React), (B) Aimbase 서버 정적 서빙 `/widget/v1/aimbase-chat.umd.js` (CDN 대체). 공개 npm/사내 CDN/GitHub Releases는 CR-062(후속)에서 결정.
  18. **소비앱 통합 가이드**(`docs/guides/embed-chat-widget.md`): BFF 샘플 3종(Node/Spring/FastAPI), 소비앱 샘플 3종(React/Vue/Vanilla), 보안 체크리스트, 트러블슈팅.
  19. **샘플 소비앱 + E2E 9 시나리오**(`tools/sample-consumer-app/` localhost:3999): CORS 차단/통과, 토큰 발급/만료 갱신, Scope gate, 채팅 스트림 + citations, 워크플로우 승인 이벤트 외부 처리, RAG 원문 패널, abort.

- **변경 사유**:
  - 소비앱 5개+ 확산에 따른 채팅 UI 중복 구현 비용 제거 — Intercom/Drift 스타일 임베드 SDK로 업계 표준 대응
  - 브라우저에 API Key 노출하는 안티패턴 차단 — BFF 프록시 + 단기 scope 토큰 체계 확립
  - 워크플로우 실행 가시화의 UX 공백 해소 — 현재 REST 폴링 방식은 대기 중 UX가 0
  - `buildContextWithCitations()` 메서드가 구현만 되고 미호출 상태인 기술 부채 해소
  - `parent_run_id` 컬럼 부재로 서브워크플로우 실행 트레이싱이 어렵던 문제 해결 (서버/FE 공통 혜택)
- **검토한 대안(기각)**:
  - (A) iframe 임베드만 — 1~2일 만에 MVP 가능하나 소비앱 화면 컨텍스트 주입(orderId 등)이 postMessage 브리지로 복잡, 모바일 UX 제약, 디자인 통합도 낮음. 소비앱 3개 이상에서는 SDK 방식이 장기 TCO 우위.
  - (B) React 전용 — 공수 절반이지만 Vue/레거시 HTML 소비앱 커버 불가. Web Component 병행으로 40% 공수 증가 감수하고 전체 커버리지 확보.
  - (C) 위젯 내 승인 UI 포함 — UX 균일하나 소비앱별 결재 체계(OMS 주문 승인, Rescue 반품 결재, 위임/다단계)와 충돌. 이벤트만 발행하고 소비앱 자체 플로우 재사용으로 결정.
- **기존 부품 재사용**:
  - `RAGService.buildContextWithCitations()` (이미 구현, 호출만 활성화)
  - `JwtProvider` 서명 로직 (동일 시크릿, `type` claim으로 구분)
  - `ChatController.streamResponse:122-173` Virtual Thread + SecurityContext 전파 패턴 (CR-051)
  - `TenantResolver:115-118` 쿼리 파라미터 폴백
  - `PlatformSettingsService` (CR-040) — `widget.allowed_origins` 저장 + 관리자 UI
  - `ChatController` SSE 5 이벤트 (CR-045) — 위젯이 그대로 소비
  - `/chat/{sessionId}/abort` (CR-046) — 위젯 중단 버튼
- **영향 모듈**: `config/SecurityConfig`, `config/CorsConfig`(신규), `auth/JwtProvider`, `auth/JwtAuthenticationFilter`, `api/WidgetTokenController`(신규), `api/ChatController`, `api/KnowledgeController`, `api/WorkflowController`, `orchestrator/OrchestratorEngine`, `orchestrator/ChatResponse`, `rag/RAGService`, `rag/model/RetrievedChunk`, `rag/model/Citation`(신규), `workflow/WorkflowEngine`, `workflow/event/WorkflowEventPublisher`(신규), `workflow/step/SubWorkflowStepExecutor`, `domain/WorkflowRunEntity`, `db/migration/tenant`(parent_run_id 추가), `db/migration/master`(widget settings seed), `packages/chat-widget`(신규), `packages/chat-widget-embed`(신규)
- **영향도**: High (SecurityConfig/CORS/토큰 체계 신규 + 워크플로우 엔진 이벤트 발행 주입 + 프론트 모노레포 전환 + 신규 패키지 2종 + 배포 채널 확장)
- **영향 범위**: 인증·인가 경계(위젯 토큰 + scope gate), 멀티테넌시(origin 검증 + 테넌트별 allowed_origins), 워크플로우 엔진(이벤트 publish, DAG 엔진 로직 불변), RAG 응답 포맷(하위 호환 — 기존 필드 유지 + 신규 필드 추가), Chat SSE done 이벤트(payload 확장), 프론트엔드 모노레포 구조
- **영향 설계서**: T3-1(데이터 모델 — workflow_runs.parent_run_id 컬럼 추가), T3-2(API 설계 — 신규 엔드포인트 3종: issue-widget-token / runs/{id}/subscribe / chunks/{id}), T3-3(화면 컴포넌트 — 신규 위젯 패키지 2종 구조), T1-3(비즈니스 규칙 — 위젯 토큰 TTL·scope 제약 BIZ 신규 후보)
- **범위 경계**: CDN 배포 인프라 결정(공개 npm/사내 registry/자체 CDN) / Vue·Svelte 전용 래퍼 / 음성 입력(STT) UI / 파일 업로드 / `allowApproval: true` 모드 위젯 내 승인 UI 완전 구현은 **본 CR 범위 제외** — CR-059~062 후속 CR 후보로 식별됨
- **요청자**: sykim | **승인자**: sykim (2026-04-24) | **적용 버전**: v8.0.0 (예정)
- **변경 일자**: 2026-04-24
- **상태**: ✅ **완료 (Sprint 52 + Sprint 53, 2026-04-24)**.
  - **Sprint 52 (서버)**: Phase 1~3 구현 + 신규 파일 17개(프로덕션 10 + 테스트 7) + Flyway 2개(V17 master, V54 tenant) + 신규 엔드포인트 3개. 단위 테스트 50건 추가. MCPServerManagerTest 사전 실패 2건 동시 해소하여 **회귀 497/497 PASS**. curl E2E 8시나리오 전체 PASS.
  - **Sprint 53 (프론트 축소 MVP)**: `packages/chat-widget-embed/` 신규 — Web Component `<aimbase-chat>` + UMD/ESM 듀얼 번들. token-store (만료 자동 갱신) + sse-parser (fetch 기반) + chat/workflow client + Shadow DOM 렌더러 (3 display mode: bubble/inline/panel) + Citation 원문 패널 + 워크플로우 진행 트리. 빌드 산출물: UMD **17KB** minified / ESM 25KB / .d.ts 4KB. 샘플 BFF (Node 내장 http, 외부 의존 0) + 샘플 consumer HTML 포함.
  - **소비앱 공개 배포 경로**: Aimbase 서버가 `/widget/v1/*` 경로를 **인증 없이 정적 서빙** (SecurityConfig permitAll + WebMvcConfigurer 매핑 + 30일 캐시 + Gradle copyWidgetBundle 태스크). 소비앱은 `<script src="https://aimbase.../widget/v1/aimbase-chat.umd.global.js">` 로 CDN 처럼 직접 참조하거나 `curl -O` 로 다운받아 자체 호스팅 가능. 공개 리소스 5종(UMD/ESM/.d.ts/index.html/sample-bff/server.js).
  - **통합 가이드 신규**: `docs/guides/embed-chat-widget.md` — 관리자 세팅 → BFF 구현 → 브라우저 삽입 → 트러블슈팅을 한 문서에 담은 소비앱 개발자 진입점. 같은 내용을 HTML 로 변환한 `widget/v1/index.html` 도 공개 서빙.
  - 델타 5건은 T3-9 § 9 에 기록(S3-2 스킵 / snake_case 바인딩 / OPTIONS preflight / Tenant Flyway 자동 적용 부재 / scope gate 느슨함).
  - 후속 분리: CR-059(Vue/Svelte 래퍼), CR-060(STT), CR-061(파일 업로드), CR-062(CDN 배포 인프라).
- **원본 요구사항**: `docs/origins/원본_요구사항_CR058_ChatWidget_20260424.md`
- **T3 설계서**: `docs/T3-9_CR-058_ChatWidget_설계서.md` (§ 9 Sprint 52 델타 포함)
- **Plan 파일**: `~/.claude/plans/joyful-petting-pond.md`

---

### CR-061 | 위젯 파일 업로드 (이미지/PDF Vision 첨부)

- **대상 기능 ID**: PRD-319, PRD-320, PRD-321, PRD-322, PRD-323, FE-036
- **변경 타입**: 신규
- **변경 내용**:
  1. **첨부 업로드 API 2종**: `POST /api/v1/chat/attachments` (multipart), `DELETE /api/v1/chat/attachments/{id}` — scope `chat:upload`
  2. **데이터 모델 신규**: `chat_attachments` 테이블 (V58, tenant DB) — id / session_id / media_type / size_bytes / storage_path / pages / checksum / expires_at
  3. **Chat Completions 확장**: `messages[].content[]` 에 `{type:"image"|"document", attachment_id:"..."}` 블록 수용, 기존 인라인·문자열 호환 유지
  4. **프로바이더 capability 분기**: Anthropic Claude → 네이티브 `image`/`document` 블록, OpenAI/Ollama 등 → 이미지는 네이티브, PDF는 Python 사이드카 `parse_document` 로 텍스트 추출 후 Text 블록 prepend 폴백
  5. **위젯 FE 증분**: 클립 아이콘 버튼 + 드래그앤드롭 + 썸네일(이미지)/파일명+페이지수(PDF) 칩 UI + `attachment-client.ts` + `chat-client.ts` attachment_ids 전달
  6. **보안 다층 방어**: magic number 기반 MIME 재검증 + 세션 소유권 검증 + Redis rate limit(세션 5req/min, 토큰 20req/min) + CR-058 CORS 재사용
  7. **GC 배치**: `AttachmentGcScheduler` 매 5분, `expires_at < now()` → StorageService.delete() + 레코드 삭제
  8. **런타임 설정화**: 크기/개수 제한을 `platform_settings.widget.attachment.*` 로 소프트 코드 (Phase 2 범위)
  9. **Scope 확장**: `platform_settings.widget.allowed-scopes` 기본값에 `chat:upload` 추가
  10. **API 가이드 v2.6.0 § 18** (첨부 API) + **운용 가이드 v2.5.0 § 2-6** (GC/사용량 모니터링) 신설
- **변경 사유**:
  - CR-058 Sprint 53 배포 후 소비앱 채널에서 **실사용 요청 1순위** — 상담 중 영수증/스크린샷/PDF 첨부
  - `ContentBlock.Image` + `AnthropicAdapter` Vision 경로가 이미 완성되어 있음 → **위젯 FE + 업로드 엔드포인트만 추가**하면 최소 비용으로 대응 가능
  - RAG 인제스션 연동은 파이프라인 오염·GC 복잡도 우려로 **본 CR 범위에서 제외**하고 별도 CR로 분리
- **영향 모듈**:
  - **BE**: 신규 `com.platform.attachment` 패키지(Service/Validator/Extractor/Scheduler) + `api/AttachmentController` + `domain/ChatAttachmentEntity` + `repository/ChatAttachmentRepository` + `llm/model/ContentBlock$Document` + `llm/adapter/AnthropicAdapter` 확장 + `api/ChatController.toUnifiedMessage` 분기 + `api/WidgetTokenController` 기본 scope
  - **FE**: `packages/chat-widget-embed/src/` — 신규 `attachment-client.ts` + `widget.ts` UI 증분 + `chat-client.ts` content 블록 확장 + `types.ts` export
  - **DB**: Flyway tenant `V58__create_chat_attachments.sql`
  - **Python 사이드카**: 기존 `parse_document` 재사용, 변경 없음
- **영향도**: Medium
- **영향 범위**: CR-011 (StorageService 재사용), CR-045 (Chat SSE content 확장), CR-058 (위젯 토큰/CORS/Scope), CR-040 (platform_settings)
- **영향 설계서**: T3-10 (신규), T1-3 (BIZ-099~101 추가), T3-2 (API 섹션 추가), T3-3 (위젯 컴포넌트 추가)
- **요청자**: 위젯 소비앱 실사용 피드백 | **승인자**: 기획자 | **적용 버전**: v8.1.0
- **변경 일자**: 2026-04-24
- **범위 경계**: RAG 인제스션 연동(세션 ad-hoc KnowledgeSource) / 음성(STT) / OCR 후처리 / Office 문서(DOCX/XLSX/PPTX) 위젯 첨부 / 멀티페이지 PDF UI 페이지 선택 / 첨부 영구 저장 — **본 CR 범위 제외**
- **Sprint 배치 (5MD)**:
  - Phase 1 — DB V58 + Entity/Repository (0.5MD)
  - Phase 2 — AttachmentController + Service + MimeValidator + GcScheduler (1.0MD)
  - Phase 3 — ContentBlock.Document + AdapterCapability + ChatController 분기 + PdfTextExtractor (1.0MD)
  - Phase 4 — 위젯 FE 파일 선택/드래그앤드롭/칩 프리뷰 + chat-client 확장 (1.5MD)
  - Phase 5 — BE 단위+통합+E2E 테스트 + API/운용 가이드 갱신 (1.0MD)
- **원본 요구사항**: `docs/origins/원본_요구사항_CR061_파일업로드_20260424.md`
- **T3 설계서**: `docs/T3-10_CR-061_FileUpload_설계서.md`
- **Plan 파일**: `~/.claude/plans/cr-061-file-upload.md` (구현 착수 시 생성)

---

### CR-060 | 위젯 음성 입력 (STT) — 마이크 녹음 + Whisper 변환 + 입력창 삽입

- **대상 기능 ID**: PRD-324, PRD-325, PRD-326, FE-037
- **변경 타입**: 신규
- **변경 내용**:
  1. **위젯 전용 STT API**: `POST /api/v1/chat/stt` (multipart) — scope `chat:stt`. 기존 `/api/v1/speech/stt`는 Platform JWT 전용으로 유지하고 로직은 `SpeechService` 로 추출해 공유
  2. **SpeechService 추출**: `OpenAI Whisper` 호출·multipart body 조립·에러 매핑을 서비스로 이동. `SpeechController`(Platform)/`ChatSttController`(Widget) 양쪽에서 주입 사용
  3. **런타임 설정화**: `global_config` 신규 4건 — `widget.stt.max-duration-seconds`(60) / `widget.stt.max-size-bytes`(26214400, 25MB) / `widget.stt.allowed-mime-types`(audio/webm,audio/mp4,audio/mpeg,audio/wav,audio/ogg) / `widget.stt.rate-limit-per-minute`(10). Flyway master V19 seed
  4. **Scope 확장**: `platform_settings.widget.allowed-scopes` 기본값에 `chat:stt` 추가
  5. **BIZ 규칙 신설**: BIZ-102(녹음 시간 상한) / BIZ-103(파일 크기 상한) / BIZ-104(세션당 분당 rate limit)
  6. **위젯 FE 증분**: 마이크 아이콘 버튼 + 녹음 타이머 + 파형 펄스 애니메이션 + 취소 버튼 + `stt-client.ts` 신규 + `widget.ts` 입력창 자동 삽입. 모바일 Safari 폴백(`audio/mp4`)
  7. **권한 처리**: `getUserMedia` 권한 거부/블록 상태 명시 UI + 재시도 안내. HTTPS/localhost 외 환경 감지 시 마이크 버튼 비활성
  8. **보안 다층 방어**: magic number 기반 MIME 재검증 + 세션 소유권 검증(JWT session_id) + Redis rate limit(세션 10req/min) + CR-058 CORS 재사용
  9. **감사 로그**: `audit_log` 에 `event_type=STT_TRANSCRIBE` 기록 (session_id / duration_sec / size_bytes / language). **변환 텍스트 본문은 저장하지 않음** (PII)
  10. **API 가이드 v2.7.0 § 19** (위젯 STT API) + **운용 가이드 v2.6.0 § 2-7** (STT 사용량/마이크 권한 FAQ) 신설
- **변경 사유**:
  - CR-058 위젯 배포 후 **모바일 사용성 요청** — 입력창 타이핑 불편, 음성 입력 선호도 높음
  - 기존 `SpeechController` 프록시 인프라가 이미 존재 → 위젯 전용 엔드포인트 + FE UI만 추가하면 최소 비용
  - CR-061 과 동일한 위젯 API 패턴(`/chat/*` + 전용 scope + `global_config` 설정화)을 그대로 따라 일관성 확보
- **영향 모듈**:
  - **BE**: 신규 `com.platform.speech.SpeechService` + `api/ChatSttController` + `api/SpeechController` 리팩터(서비스 주입) + `api/WidgetTokenController` 기본 scope 갱신 + `policy/SttRateLimiter`(Redis 기반)
  - **FE**: `packages/chat-widget-embed/src/` — 신규 `stt-client.ts` + `widget.ts` 마이크 UI 증분 + `types.ts` SttResult export + `styles.ts` 마이크/파형 CSS
  - **DB**: Flyway master `V19__add_widget_stt_config.sql` (global_config seed, 테이블 신규 없음)
  - **Python 사이드카**: 변경 없음
- **영향도**: Medium
- **영향 범위**: CR-011 (SpeechController 기존 자산), CR-040 (global_config 설정화), CR-058 (위젯 토큰/CORS/Scope), CR-061 (위젯 API 패턴/BIZ 연번)
- **영향 설계서**: T3-11 (신규), T1-3 (BIZ-102~104 추가), T3-2 (API 섹션 추가), T3-3 (위젯 마이크 컴포넌트 추가)
- **요청자**: 위젯 소비앱 모바일 UX 피드백 | **승인자**: 기획자 | **적용 버전**: v8.2.0
- **변경 일자**: 2026-04-24
- **범위 경계**: 실시간 스트리밍 STT(OpenAI Realtime API) / TTS 위젯 UI(Assistant 응답 낭독) / 화자 분리·타임스탬프 세그먼트 노출 / 오프라인·온디바이스 STT / Whisper 외 프로바이더 — **본 CR 범위 제외**. Realtime 스트리밍과 TTS UI 는 CR-063/CR-064 후속 후보로 식별
- **Sprint 배치 (4.5MD)**:
  - Phase 1 — `global_config` master V19 seed + `PlatformSettings` 키 상수 추가 (0.5MD)
  - Phase 2 — `SpeechService` 추출 + `SpeechController` 리팩터 + 기존 회귀 테스트 (1.0MD)
  - Phase 3 — `ChatSttController` + `SttRateLimiter` + `WidgetTokenController` scope 추가 + BIZ-102~104 enforcement (1.0MD)
  - Phase 4 — 위젯 FE 마이크 버튼 + MediaRecorder 훅 + 파형 타이머 + `stt-client.ts` + Safari 폴백 (1.5MD)
  - Phase 5 — BE 단위+통합 테스트 + FE 수동 검증 + API/운용 가이드 갱신 (0.5MD)
- **원본 요구사항**: `docs/origins/원본_요구사항_CR060_STT_20260424.md`
- **T3 설계서**: `docs/T3-11_CR-060_STT_설계서.md`
- **Plan 파일**: `~/.claude/plans/cr-060-stt-widget.md` (구현 착수 시 생성)

---

### CR-065 | SubWorkflow 자식 run 분리 생성

- **대상 기능 ID**: PRD-327, PRD-328, PRD-329
- **변경 타입**: 변경
- **변경 내용**:
  1. **자식 run 실존 트리 저장**: `SubWorkflowStepExecutor` 인라인 실행을 자식 `WorkflowRunEntity` 생성 경로로 승격. `parent_run_id` + `parent_step_id` 설정하여 부모-자식 트리 구조 DB 저장
  2. **WorkflowEngine 재진입 가능 구조 분리**: 현재 executor 레이어에서 `doExecuteAsync()` 재호출 시 순환 의존 유발 → 내부 실행 경로를 `WorkflowEngineInternal` 또는 유사 인터페이스로 분리하여 executor가 엔진을 재호출 가능하도록 의존 그래프 재설계
  3. **자식 run 조회/재시도 API**: `GET /api/v1/workflows/runs/{parentId}/children` (자식 run 목록) + `POST /api/v1/workflows/runs/{childId}/retry` (자식 단위 재시도) 신설
  4. **stepResults 자식 run 기록**: 자식 run 전용 `workflow_step_runs` 레코드 — 부모 run의 `stepResults`에는 `sub_workflow_run_id` 참조만 유지
  5. **SSE 이벤트 호환성 유지**: 기존 `workflow.step` 이벤트 payload의 `sub_workflow_id` 필드는 그대로 유지 + 신규 `sub_workflow_run_id` 추가하여 위젯 트리 UI 기존 코드 무수정 동작
  6. **위젯 FE 증분 (CR-058 SDK 업데이트)**: 트리 UI에 "자식 run 재시도" 버튼 + 자식 run 상태 개별 표시 (별도 FE 작업, 본 CR Phase 4)
- **변경 사유**:
  - CR-058 Sprint 52 구현 중 `SubWorkflowStepExecutor` child run 분리 생성을 스킵 (T3-9 § 9-1) — executor 레이어에서 `WorkflowEngine.doExecuteAsync()` 재호출 시 순환 의존 유발
  - 현재는 인라인 실행 + SSE `sub_workflow_id` 로 위젯 트리 표시 가능하나 **"자식 run 전용 stepResults 기록"** 과 **"자식 run 개별 재시도"** 는 불가
  - DB 스키마(`parent_run_id` 컬럼)는 이미 적용되어 있어 엔진 의존 구조 재설계만 해결되면 즉시 승격 가능
  - 위젯 트리 UI에서 "자식 run 재시도"·"개별 조회" 요구가 실사용에서 제기될 때 착수 (현재는 화면 표시 자체는 되므로 **긴급하지 않음**)
- **영향 모듈**:
  - **BE**: `workflow/step/SubWorkflowStepExecutor.java` (핵심 수정) + `workflow/WorkflowEngine.java` (doExecuteAsync 재진입 가능 구조로 분리) + `domain/WorkflowRunEntity.java` (parent_run_id 이미 존재, 활용만) + `api/WorkflowController.java` (자식 run 조회/재시도 API 신설)
  - **FE**: `frontend/src/components/workflow/RunTree.tsx` 또는 유사 — 자식 run 재시도 버튼 / 개별 상태 표시 (CR-058 위젯 SDK 포함)
  - **DB**: 스키마 변경 없음 — 기존 `workflow_runs.parent_run_id`, `workflow_step_runs` 활용
  - **Python 사이드카**: 변경 없음
- **영향도**: Medium (리팩토링 + 회귀 위험 있음)
- **영향 범위**: CR-009 (워크플로우 엔진 DAG 실행), CR-045 (Chat 실시간 워크플로우 SSE), CR-058 (위젯 트리 UI)
- **영향 설계서**: T3-12 (신규), T3-6 (워크플로우 엔진 의존 구조 섹션 개정), T1-3 (BIZ-009 SUB_WORKFLOW 런타임 서술 갱신)
- **요청자**: CR-058 Sprint 52 델타 (T3-9 § 9-1) | **승인자**: sykim (2026-04-24) | **적용 버전**: v8.3.0 (예약)
- **변경 일자**: 2026-04-24
- **범위 경계**: 부모-자식 외 3단 이상 중첩 SUB_WORKFLOW 재시도 UX / 자식 run 병렬 실행 제한 정책 / 자식 run 스로틀링 / 자식 run 트리 시각화 React Flow 통합 — **본 CR 범위 제외**
- **Sprint 배치 (예상 5.5MD)**:
  - Phase 0 — `WorkflowEngine`·`SubWorkflowStepExecutor` 의존 그래프 분석 + 리팩토링 전략 결정 + 사용자 승인 (0.5MD)
  - Phase 1 — `WorkflowEngine` `doExecuteAsync()` 재진입 가능 구조로 분리 (`WorkflowEngineInternal` 또는 유사 인터페이스) (1.5MD)
  - Phase 2 — `SubWorkflowStepExecutor`에서 자식 `WorkflowRunEntity` 생성 + `parent_run_id`/`parent_step_id` 설정 + stepResults 분리 기록 (1.0MD)
  - Phase 3 — 자식 run API (`GET /runs/{parentId}/children` + `POST /runs/{childId}/retry`) (0.5MD)
  - Phase 4 — 위젯 UI 자식 재시도 버튼 (CR-058 SDK 업데이트) (1.0MD)
  - Phase 5 — 회귀 테스트 (기존 SSE 이벤트 포맷 유지 검증 + 단위/통합 테스트) (1.0MD)
- **착수 시점 판단 기준**: 위젯 트리 UI에서 "자식 run 재시도"·"개별 조회" 요구가 실사용에서 제기될 때 / 현재는 화면 표시 자체는 되므로 긴급하지 않음
- **완료 기준**:
  - [ ] 자식 run이 `workflow_runs` 별도 레코드로 저장됨
  - [ ] `parent_run_id` 기반 트리 조회 API 동작
  - [ ] 자식 run 개별 재시도 API 동작
  - [ ] 기존 인라인 SSE 이벤트 포맷 호환성 유지 (위젯 기존 코드 무수정 동작)
  - [ ] 회귀 테스트 PASS (단위/통합)
- **원본 요구사항**: `docs/origins/원본_요구사항_CR065_SubWorkflow자식run_20260424.md`
- **T3 설계서**: `docs/T3-12_CR-065_SubWorkflowChildRun_설계서.md` (구현 착수 시 작성)
- **Plan 파일**: `~/.claude/plans/cr-065-subworkflow-child-run.md` (구현 착수 시 생성)

---

### CR-066 | Tenant Flyway 자동 재실행

- **대상 기능 ID**: PRD-330, PRD-331, PRD-332
- **변경 타입**: 변경
- **변경 내용**:
  1. **TenantMigrationRunner 신설**: `tenants` 테이블 활성 테넌트 목록 순회 → 각 DB에 격리된 `Flyway.migrate()` 실행 + 결과 요약 반환. 1개 테넌트 실패 시 나머지 진행 (실패 격리)
  2. **Admin API 신설**: `POST /api/v1/platform/tenants/migrate` (Master DB 전용, `SCOPE_platform:admin` 필수) — body `{tenantIds?: [...], dryRun?: bool}` / 응답 `{total, success, failed, details[]}`. 호출자 감사 로그 기록
  3. **마이그레이션 상태 조회 API**: `GET /api/v1/platform/tenants/{id}/migrations` — 적용된 버전 + 실패 이력 조회
  4. **기동 시점 자동 훅 (선택, Phase 3)**: `ApplicationReadyEvent` 리스너에서 `tenantMigrationRunner.migrateAll()` 호출 + 실패 격리 (기동 차단하지 않음) + 기동 로그에 결과 요약. `application.yml` `aimbase.tenant.migration.auto-migrate-on-startup: true/false` 플래그로 제어
  5. **TenantOnboardingService 리팩터**: 신규 테넌트 등록 시 호출되는 Flyway 실행 로직을 `TenantMigrationRunner` 로 통합 — 단일 진입점화
  6. **감사 로그 (선택)**: `tenant_migration_logs` Master 테이블 신설 — `tenant_id / from_version / to_version / triggered_by / status / error / executed_at` (운영 가시성 확보)
  7. **운영 가이드 § 2-5 개정**: 수동 `flyway migrate` 절차 → 자동/반자동 절차로 갱신. Admin API 호출 예시 + 기동 시점 자동 훅 운영 주의사항 추가
- **변경 사유**:
  - CR-058 Sprint 52 구현 중 발견 (T3-9 § 9-4) — `db/migration/tenant/V*.sql` 신규 마이그레이션이 기동 시점에 기존 활성 테넌트에 자동 적용되지 않음
  - `LocalDevInitializer` 는 `@Profile("local")` 이라 운영 경로 없음, `TenantOnboardingService` 는 신규 테넌트 등록 시점만 호출
  - 현재 배포 가이드 § 2-5 에 수동 절차로 문서화 → 테넌트 수 × 배포 횟수만큼 수동 실행
  - "A 테넌트는 V54 적용, B 테넌트는 V53 누락" 같은 사고 가능성 — 테넌트 수 늘어날수록 실수 확률 선형 증가
  - 테넌트 10개+ 증가 또는 마이그레이션 누락 사고 1회라도 발생하면 즉시 착수
- **영향 모듈**:
  - **BE**: 신규 `tenant/TenantMigrationRunner.java` (핵심) + `api/platform/TenantController.java` (Admin API 추가) + `config/FlywayMultiTenantConfig.java` (재실행 가능 구조로 정리) + `tenant/TenantOnboardingService.java` (Runner로 Flyway 로직 이관) + (선택) `domain/master/TenantMigrationLogEntity.java` + `repository/master/TenantMigrationLogRepository.java`
  - **FE**: 없음 (관리자 UI는 별도 CR로 분리, 본 CR은 API만)
  - **DB**: (선택) Flyway master 신규 마이그레이션 — `tenant_migration_logs` 테이블
  - **Python 사이드카**: 변경 없음
  - **운영**: `docs/guides/aimbase-ops-guide.md § 2-5` 개정
- **영향도**: Medium (기동 시점 자동 훅 채택 시 장애 전파 리스크)
- **영향 범위**: CR-001 (멀티테넌시 DB-per-Tenant 기반), CR-041 (Tenant 프로비저닝 흐름), CR-058 (V54 이후 tenant 마이그레이션 자동 적용 필요)
- **영향 설계서**: T3-13 (신규), T3-1 (인프라/DB-per-Tenant 마이그레이션 섹션 개정), `docs/guides/aimbase-ops-guide.md` § 2-5 (자동 절차로 갱신)
- **요청자**: CR-058 Sprint 52 델타 (T3-9 § 9-4) | **승인자**: sykim (2026-04-24) | **적용 버전**: v8.4.0 (예약)
- **변경 일자**: 2026-04-24
- **범위 경계**: 테넌트별 마이그레이션 타임아웃 정책 / 롤백 자동화 (Flyway undo 불가 — 별도 CR) / 관리자 UI 페이지 / 마이그레이션 스케줄러 (cron 기반 주기 실행) / Master DB 마이그레이션 자동화 (본 CR은 tenant DB만) — **본 CR 범위 제외**
- **Sprint 배치 (예상 4.5MD)**:
  - Phase 0 — 해결안(기동훅/Admin API/조합) 중 선택 + 실패 격리 전략 결정 (사용자 승인) (0.5MD)
  - Phase 1 — `TenantMigrationRunner` 구현 (테넌트 순회 + 격리된 Flyway 실행 + 결과 요약) + `TenantOnboardingService` Runner 통합 (1.5MD)
  - Phase 2 — Admin API `POST /platform/tenants/migrate` + `GET /platform/tenants/{id}/migrations` + (선택) 감사 로그 테이블 (1.0MD)
  - Phase 3 — (선택) `ApplicationReadyEvent` 기동 시점 자동 훅 + `application.yml` 플래그 + 실패 격리 (0.5MD)
  - Phase 4 — 운영 가이드 § 2-5 자동 절차로 개정 + 회귀 테스트 (3테넌트 환경, V55~V56 일괄 적용 + 1개 의도적 실패 격리) (1.0MD)
- **착수 시점 판단 기준**: 테넌트가 **10개 이상**으로 증가할 때 / 마이그레이션 누락 사고 **1회라도 발생**하면 즉시 / 현재는 수동 절차로 운영 중이라 급하진 않으나 **선제 대응이 합리적**
- **완료 기준**:
  - [ ] `TenantMigrationRunner`로 활성 테넌트 일괄 migrate 동작
  - [ ] Admin API `POST /platform/tenants/migrate` 동작 (호출자 감사 로그 기록)
  - [ ] 실패 격리: 1개 테넌트 실패 시 나머지 진행, 결과 요약 반환
  - [ ] 운영 가이드 § 2-5 자동 절차로 갱신
  - [ ] 회귀 테스트 (신규 테넌트 등록 경로 기존대로 동작)
- **원본 요구사항**: `docs/origins/원본_요구사항_CR066_TenantFlyway자동재실행_20260424.md`
- **T3 설계서**: `docs/T3-13_CR-066_TenantFlywayAutoMigrate_설계서.md` (구현 착수 시 작성)
- **Plan 파일**: `~/.claude/plans/cr-066-tenant-flyway-auto-migrate.md` (구현 착수 시 생성)

---

### CR-067 | EnhancedToolExecutor default bridge 본문 노출 (정공)

- **대상 기능 ID**: PRD-333 (신규 — Tool SDK bridge 본문 노출 규약 일원화)
- **변경 타입**: 버그수정
- **선택안**: **옵션 A 정공** — `EnhancedToolExecutor.execute(Map)` default bridge 자체를 본문 직렬화 반환으로 수정. MCP 우회로(옵션 B)는 비대칭 SDK 계약을 만들기에 기각
- **변경 내용**:
  1. **`EnhancedToolExecutor.execute(Map)` default bridge 정정** — `ToolResult.output` 을 표준 직렬화 규칙으로 문자열 반환, `summary` 1줄 헤더 부착, 에러 시 본문에 reason 포함. 신규 정적 헬퍼 `ToolResultRenderer.render(ToolResult)` 추출(중복 방지 + 단위 테스트 가능 단위)
  2. **본문 직렬화 표준 규칙** (`ToolResultRenderer`):
     - `output == null` && `success` → `summary` 만 반환
     - `output instanceof CharSequence` → 문자열 그대로
     - `output instanceof Map` → `content` / `stdout` / `text` / `body` / `result` / `data` 순으로 본문 키 탐색, 발견 시 그 값을 본문으로 + 잔여 키는 `\n---\n<json>` 부록. 본문 키 없으면 전체 Jackson `pretty` JSON
     - `output instanceof Collection / Number / Boolean` → Jackson `pretty` JSON
     - 그 외 객체 → Jackson `pretty` JSON, 직렬화 실패 시 `toString()` 폴백 + 경고 로그
     - `success == false` → `[ERROR] {summary}\n{body?}` 형식
     - 헤더: `summary` 가 비어있지 않으면 본문 앞에 `# {summary}\n` 부착, 본문 자체와 중복 시 헤더 생략
  3. **신규 `ToolResultRenderer` 클래스** — `tool-sdk-core` 위치, `EnhancedToolExecutor` default bridge 와 `AgentMcpServer.buildMcpServer` 두 호출처에서 공통 사용. 향후 SDK 사용자가 직접 `output→string` 변환할 때도 재사용 가능하도록 public
  4. **`AgentMcpServer.buildMcpServer` 정리** — 더 이상 분기 불필요. legacy `ToolExecutor.execute(args)` 가 본문을 자동 반환하므로 기존 한 줄 호출 유지. `McpResultTruncator.truncate` 는 그대로 통과
  5. **비-MCP 호출처 회귀 점검** — `ToolController` / `CronScheduleManager` / `RemoteTriggerTool` / `HttpRequestToolTest`(16+ 케이스) 동작 변화 확인:
     - 응답 페이로드가 메타 → 본문으로 바뀜 → 의도된 변경, API 응답 스키마 변경 없음(여전히 String)
     - HttpRequestToolTest 는 `execute(Map, ToolContext)` 신 메서드를 직접 호출하고 있어 영향 없음 (확인 후 기록)
     - ToolController 응답 사용자(FE) 도 본문 노출이 자연스러움 (ToolPlayground 등)
  6. **단위 테스트 신설**:
     - `ToolResultRendererTest` — 출력 타입별 직렬화 8 케이스 (string / Map+content / Map+stdout / Map+다중키 / Collection / Number / record / 직렬화 실패 폴백)
     - `ToolResultRendererTest` — success=false 에러 포맷 2 케이스
     - `EnhancedToolExecutorBridgeTest` — bridge 가 `execute(Map, ctx)` 호출 후 renderer 통과시키는지 1 케이스
     - `AgentMcpServerTest` — EnhancedToolExecutor 본문 노출 + legacy ToolExecutor 회귀 + 에러 직렬화 + truncator 적용 4 케이스
  7. **회귀 통합 테스트** — `HttpRequestToolTest` / `ToolControllerTest` / 기타 EnhancedToolExecutor 테스트 전수 PASS 확인
  8. **CR-050 종합 IT 재실측** — `AdapterToolLoopComparisonIT` 다시 돌려 CLI 어댑터가 파일 6개 분석 완수하는지 검증. 비용/토큰 표 갱신
  9. **SDK 가이드 갱신** — `aimbase-sdk-guide.md` 에 "ToolResult.output 직렬화 규칙" 섹션 신설. 본문 키 우선순위, 에러 포맷, 헤더 부착 규칙 명시. 가이드 v 패치
- **변경 사유**:
  - CR-050 Phase 9 종합 벤치마크에서 발견 (memory `project_cr050_status.md` § 벤치마킹 결과)
  - `EnhancedToolExecutor.execute(Map)` default bridge 가 `ToolResult.summary()` 만 반환 → `output` Map 의 본문(파일 내용·stdout·grep 결과)이 누락
  - bridge 호출처가 MCP 한 곳이 아님: `ToolController:106` / `CronScheduleManager:196` / `RemoteTriggerTool:115` / 향후 SDK 사용자 모두 영향
  - 옵션 B(MCP 분기)로 가면 "MCP 는 본문, 그 외는 메타"라는 비대칭 SDK 계약이 박혀 다음 사람이 또 함정에 빠짐
  - 정공: bridge 자체를 "신 인터페이스를 String 으로 충실히 어댑트"하는 의미로 일관화
- **영향 모듈**:
  - **BE 핵심**:
    - `backend/sdk/tool-sdk-core/src/main/java/com/platform/tool/EnhancedToolExecutor.java` (default bridge 수정)
    - `backend/sdk/tool-sdk-core/src/main/java/com/platform/tool/ToolResultRenderer.java` (신규)
  - **BE 점검**:
    - `backend/sdk/tool-sdk-mcp/src/main/java/com/platform/mcp/agent/AgentMcpServer.java` (변경 불필요, 동작 검증)
    - `backend/platform-core/src/main/java/com/platform/api/ToolController.java`
    - `backend/platform-core/src/main/java/com/platform/workflow/CronScheduleManager.java`
    - `backend/platform-core/src/main/java/com/platform/tool/builtin/RemoteTriggerTool.java`
  - **테스트**:
    - 신규: `ToolResultRendererTest`, `EnhancedToolExecutorBridgeTest`, `AgentMcpServerTest`(없으면 신설)
    - 회귀: `HttpRequestToolTest` 16+ 케이스 / 기타 EnhancedToolExecutor 단위 / `AdapterToolLoopComparisonIT` 재실측
  - **FE**: 없음
  - **DB**: 없음
  - **Python 사이드카**: 없음
  - **운영**: `docs/guides/aimbase-sdk-guide.md` ToolResult 직렬화 규칙 섹션 신설
- **영향도**: High (default bridge 의미를 변경하므로 SDK 호환성 분석 필수)
- **영향 범위**: CR-029 (EnhancedToolExecutor 도입 — 결함 원천) / CR-041 (Tool SDK 추출 시점 결함 이관) / CR-044 (CLI + Aimbase MCP) / CR-050 (CLI → LLM 어댑터 무력화 차단)
- **영향 설계서**: `docs/T3-1_*` 도구 SDK 섹션 / `docs/guides/aimbase-sdk-guide.md` (직렬화 규칙 신규)
- **요청자**: 사용자 (CR-050 Phase 9 후속 보고 기반) | **승인자**: sykim (2026-04-26 옵션 A 확정) | **적용 버전**: v8.5.0 (예약)
- **변경 일자**: 2026-04-26
- **범위 경계**:
  - `ToolExecutor` 인터페이스 자체 변경(`execute(Map)` 시그니처 수정/추가) — **본 CR 범위 제외** (하위 호환 깨짐, 별도 CR)
  - MCP 응답 안전 가드 (PII redaction / size cap 동적 정책) — **본 CR 범위 제외** (현재는 `McpResultTruncator` 고정값)
  - `auditPayload` 에 MCP 호출 메타 기록 — **Phase 2 분리**
  - `output` 직렬화 시 cycle reference / lazy proxy 안전 처리 — **현재는 Jackson 기본 동작 + 직렬화 실패 시 toString 폴백** (필요 시 별도 CR)
- **Sprint 배치 (예상 2.5MD — 정공 풀 코스)**:
  - Phase 0 — 옵션 결정 (옵션 A 확정) + 본문 직렬화 규칙 합의 (완료, 본 카드)
  - Phase 1 — `ToolResultRenderer` 신규 + 단위 테스트 11 케이스 (1.0MD)
  - Phase 2 — `EnhancedToolExecutor.execute(Map)` default bridge 수정 + bridge 단위 테스트 (0.25MD)
  - Phase 3 — 비-MCP 호출처 4곳 영향 분석 + 회귀 단위/IT PASS 확인 (0.5MD)
  - Phase 4 — `AgentMcpServerTest` 4 케이스 신설 + `AdapterToolLoopComparisonIT` 재실측 (0.5MD)
  - Phase 5 — `aimbase-sdk-guide.md` 직렬화 규칙 섹션 신설 + 변경 이력 패치 + 메모리 갱신 (0.25MD)
- **착수 시점 판단 기준**: CR-050 어댑터의 실용 가치를 살리려면 **즉시 착수**
- **완료 기준**:
  - [x] `ToolResultRenderer` 단위 테스트 12 케이스 PASS (2026-04-26)
  - [x] `EnhancedToolExecutor` default bridge 가 본문 직렬화 반환 (`ToolResultRenderer.render` 통과)
  - [x] bridge 호출처 정밀 분석: 핫스팟 = `AgentMcpServer:126` + `ToolRegistry:129` + `ToolCallStepExecutor:70`. 회귀 점검 결과 모두 의도된 본문 노출 변경 + `HttpRequestToolTest` 등 단위 회귀 PASS
  - [x] `AgentMcpServerTest` 5 케이스 PASS (Enhanced 본문 / legacy String 회귀 / 비즈니스 에러 [ERROR] / 런타임 예외 isError / truncator)
  - [x] **stdio MCP 직접 호출**로 결함 해소 결정적 검증: `builtin_file_read` 가 `# /path (7줄)\n1\tpackage ...` 형태로 본문+메타 노출 (이전엔 메타만)
  - [x] `AdapterToolLoopComparisonIT` 풀 IT 재실측 (2026-04-26 18:20~25, 4m 30s, BUILD SUCCESSFUL) — **CLI 가 6개 클래스 정확 식별 + 협력 흐름 작성으로 작업 완수** (CR-050 1차 실측의 "환경 제약" 거부와 정반대). API 와 결과 품질 동등. CLI 4.4× 빠름·비용은 CR-050 1차 $0.602 → $0.250 으로 절반 감소
  - [x] `aimbase-sdk-guide.md` § 7 직렬화 규칙 섹션 추가 + v1.2.0 패치
  - [x] CR-050 메모리 갱신 (CR-067 해소 표기)
- **원본 요구사항**: `docs/origins/원본_요구사항_CR067_EnhancedToolExecutor_MCPbridge_20260426.md`
- **T3 설계서**: 없음 (버그수정 + 핫픽스 규모, CR 카드 + 원본 요구사항 본문으로 대체)
- **Plan 파일**: 없음 (Phase 별로 본 카드 직접 참조)

---

### CR-068 | API 어댑터 도구 호출 회귀 5종 정공 + CLI 통제 정렬 (작년 4월 동등 회복 + 어댑터 동등성)

- **대상 기능 ID**: PRD-300 (CR-048 deferred tool), PRD-298 (CR-047), PRD-CR054 (HttpRequestTool), PRD-CR036 (시스템 프롬프트)
- **변경 타입**: 버그수정
- **발견 경위**:
  - 작년 4월 (`benchmark_1775750513.json`) OpenClaude 비교 벤치마크에서 Aimbase API 가 T2 (파일 읽기, in=19,315) / T3 (소스 분석, in=19,760) 모두 정확한 답변으로 정상 처리한 이력
  - 2026-04-26 사용자가 같은 벤치마크 재실행 요청 → T2/T3 가 in=974/8099 로 급감, 응답 환각 ("Sprint 7" — 실제 51) 또는 빈 응답
  - 두 어댑터 비교 (`run_adapter_compare.py`) 에서 API 어댑터가 `<tool_call>` XML 텍스트로 도구 흉내 + 가짜 파일명 환각, CLI 어댑터는 [CLI-OBS] 11회 정상 도구 호출
  - 4단계 디버그 로그 추가로 결함 4개 순차 발견:
    1. `ToolCallHandler.executeLoop` 에서 `rawDefs=48 filteredTools=5` — `SessionToolRegistry.filterActive` 가 도구 schema 좁힘
    2. AnthropicAdapter 호출 시 `tools.21.custom.input_schema: JSON schema is invalid` 400 에러 — `HttpRequestTool` body type 오타
    3. `[ANTHROPIC-RAW] stop_reason=tool_use content_blocks=[tool_use:builtin_glob, ...]` — API 가 진짜로 도구 호출 중인데 `actions_executed=[]` 반환
    4. `core.using_tools.prompt` (DB) 에 anti-hallucination 지시문 0건 — 작년 시스템 프롬프트의 "CRITICAL: Do NOT guess or fabricate" 핵심 지시 누락
- **결함 5종** (4종 + CLI 통제 누락):
  1. **`SessionToolRegistry` (CR-048 회귀)**: `DEFAULT_ACTIVE` 7개 + `NAME_ALIASES` 미흡으로 첫 턴 도구 schema 가 5개로 좁혀짐. 모델이 탐색 도구 (Glob 등) 못 받아 환각 답변. 작년 4월에는 deferred 메커니즘 자체가 없어 모든 도구 전달
  2. **`HttpRequestTool` (CR-054 오타)**: `body` 속성 type 이 `Object.class.getSimpleName()` = `"Object"` (대문자, JSON Schema 위반). draft 2020-12 는 lowercase `"object"` 또는 multi-type 배열만 허용 → Anthropic API 가 모든 도구 schema 호출 자체 거부 (400)
  3. **`core.using_tools.prompt` (CR-036 외부화 시 누락)**: 작년 하드코딩 `TOOL_USAGE_PROMPT` 의 "CRITICAL: Do NOT guess or fabricate file names. You MUST use the EXACT file names returned by Glob/Grep" 같은 강한 anti-hallucination 지시문이 외부화 시 빠짐. 모델이 프롬프트의 도구 사용 톤을 약하게 인식
  4. **`OrchestratorEngine` actions_executed 하드코딩**: line 438 `List.of()` 로 항상 빈 리스트 반환. 모델이 도구를 진짜 11회 호출했어도 응답 메타에 미반영 → 사용자/벤치마크가 "도구 0회" 로 오해
  5. **CLI 어댑터 통제 누락 (CR-050 SYSTEM prepend 한계)**: ClaudeCliWorker 가 우리 SYSTEM 메시지를 첫 user 메시지 앞에 prepend → CLI 본체의 Claude Code 기본 system prompt 가 우세하고 우리 prompt 는 user 명령으로만 인식. 같은 sonnet 4.6 모델인데 도구 호출 빈도/응답 길이/톤이 API 어댑터와 비대칭 (CLI 가 더 공격적·장문). `--append-system-prompt` flag 미사용
- **변경 내용**:
  1. `SessionToolRegistry.DEFAULT_ACTIVE` 에 `Glob/PathInfo/WorkspaceSnapshot` 추가 (10개) + `NAME_ALIASES` 에 `builtin_*` prefix 모두 매핑
  2. `ToolCallHandler.executeLoop` 의 `filterActive` 호출 제거 → 모든 도구 schema 를 LLM 에 전달 (작년 4월 동등). CR-048 deferred 의도와 충돌하지만 환각 부작용이 더 큼
  3. `HttpRequestTool` body type: `Object.class.getSimpleName()` → `List.of("object","array","string")`
  4. `prompt_templates.core.using_tools.prompt` UPDATE: "Do NOT guess or fabricate file names", "Do NOT answer about workspace from prior knowledge alone — verify by Read/Glob/Grep first" 등 강한 anti-hallucination 지시문 복원
  5. `ToolCallHandler` 에 ThreadLocal action tracking (`beginActionTracking` / `recordAction` / `drainActionTracking`) + `OrchestratorEngine.chat()` 에 begin/drain 끼워 ChatResponse.actions_executed 채움
  6. **CLI 통제 정렬**: `ClaudeCliWorker` 에 `systemPromptOverride` 필드 + `setSystemPromptOverride()` setter + `buildCommand` 에 `--append-system-prompt` flag 추가. `ClaudeCliWorkerPool.getOrCreateMain` 시그니처에 systemPrompt 인자 추가. `ClaudeCliLlmAdapter.chat()` 가 SYSTEM 메시지를 모아 (`collectSystemPrompt`) Pool 에 전달. CLI 본체 Claude Code prompt 끝에 우리 prompt append → CLI 의 environment 정보(cwd, env, git) 유지하면서 Aimbase 톤·도구 가이드·anti-hallucination 강제. (`--system-prompt` 완전교체는 cwd 정보까지 사라져 CLI 가 워크스페이스 인식 못 함 → 기각)
  7. 단위 테스트 9 케이스 신설 (`SessionToolRegistryTest` 4 + `ToolCallHandlerActionTrackingTest` 5)
- **변경 사유**:
  - 작년 4월 정상 → 오늘 환각/메타 누락 회귀 — 사용자 직접 지적 ("작년에는 도구 호출했다며요 그걸로 테스트해보면 되잖아요")
  - 4개 결함이 누적돼 사용자에게 "도구 안 부른 환각 답변" 으로 노출됨. 정공으로 모두 제거
- **영향 모듈**:
  - **BE 핵심 수정**:
    - `tool/registry/SessionToolRegistry.java` (DEFAULT_ACTIVE + NAME_ALIASES 확장)
    - `tool/ToolCallHandler.java` (filterActive 제거, ThreadLocal action tracking 추가)
    - `orchestrator/OrchestratorEngine.java` (begin/drain action tracking, actions_executed 채움)
    - `tool/builtin/HttpRequestTool.java` (body type 오타 수정)
    - `llm/claudecli/ClaudeCliWorker.java` (systemPromptOverride + --append-system-prompt flag + user prepend 회피)
    - `llm/claudecli/ClaudeCliWorkerPool.java` (getOrCreateMain systemPrompt 인자 추가)
    - `llm/adapter/ClaudeCliLlmAdapter.java` (collectSystemPrompt 헬퍼 + Pool 호출 시 전달)
  - **DB**: `prompt_templates.core.using_tools.prompt` UPDATE (tenant DB)
  - **테스트**: `SessionToolRegistryTest` (4) + `ToolCallHandlerActionTrackingTest` (5)
  - **FE/사이드카**: 없음
- **영향도**: High (도구 호출 회귀 = 응답 품질 회귀 + actions_executed 잘못된 메타)
- **영향 범위**: CR-048 (deferred tool — filterActive 제거), CR-054 (HttpRequestTool — schema 오타 직접 수정), CR-036 (프롬프트 외부화 — using_tools 보강), CR-029 (도구 등록), CR-067 (직전 작업, 같은 경로 추적 중 발견)
- **검증 결과 (2026-04-26 22:48, 8080 서버 + 결함 5종 모두 수정 + run_adapter_compare.py)**:
  - 수정 전: API tools=0, in=974/8099, `<tool_call>` XML 텍스트 환각, 가짜 파일명. CLI 는 자체 학습 패턴으로 도구 11회·1500토큰 장문 응답 (API 와 비대칭)
  - 수정 후: **API tools=11/7, CLI 도구 정상 + Aimbase 통제 톤 강제**, 양쪽 정확한 클래스 6개 식별, 모델 행동 동등화
  - CLI 응답에 `--system-prompt`/BIZ-100/CR-047~068 같은 우리 prompt 컨텍스트 인식 — 통제가 작동
  - `--system-prompt` (완전교체) → CLI 의 cwd/env 사라져 워크스페이스 인식 실패 → `--append-system-prompt` 채택 (CLI environment 유지 + Aimbase 톤 추가)
  - 단위 9 PASS, HttpRequestToolTest 16 PASS, CR-067 단위 19 PASS (회귀 없음)
- **요청자**: 사용자 (CR-067 IT 어댑터 비대칭 의문 추적 중 발견) | **승인자**: sykim (2026-04-26 "정공") | **적용 버전**: v8.5.1
- **변경 일자**: 2026-04-26
- **범위 경계**:
  - CR-048 deferred tool 메커니즘 자체 재설계 (sessionId 있을 때 적절한 활성 세트 동적 조정) — 본 CR 범위 제외 (별도 CR)
  - `executeLoopStream` (스트리밍 경로) action tracking — 본 CR 범위 제외 (스트리밍 시 도구 사용 시점 별도 SSE 이벤트로 노출되므로 actions_executed 누적 불요)
  - 도구별 schema 전수 검증 자동화 (CI 게이트) — 본 CR 범위 제외 (별도 CR 권장)
  - 시스템 프롬프트 길이 압축 (19K → 작년 수준) — 본 CR 범위 제외 (CR-036 외부화 의도 충돌)
- **완료 기준**:
  - [x] DEFAULT_ACTIVE + NAME_ALIASES 확장 (SessionToolRegistry)
  - [x] ToolCallHandler filterActive 제거 + 모든 도구 schema 전달
  - [x] HttpRequestTool body type 오타 수정
  - [x] prompt_templates.core.using_tools.prompt 보강
  - [x] OrchestratorEngine actions_executed ThreadLocal 누적 패턴
  - [x] 단위 9 PASS + HttpRequestToolTest 16 회귀 PASS
  - [x] run_adapter_compare.py 로 API tools=11/7 실측 + 응답 정확성 검증
- **원본 요구사항**: 본 카드 「발견 경위」 섹션 내장
- **Plan 파일**: 없음

---

### CR-069 | Claude CLI 호출 공통 빌더 — Worker / ClaudeCodeTool 잠금 정책 통일

- **대상 기능 ID**: PRD-340 (신규 — Aimbase CLI 호출 정책 단일 진실 소스)
- **변경 타입**: 변경
- **발견 경위**:
  - 사용자 지적: "어차피 둘 다 Claude CLI 사용. 둘 다 Aimbase 도구 사용하길 원함. 차이가 없어야 정상"
  - CR-067/068 작업 중 ClaudeCliWorker 의 잠금 정책 (strict-mcp-config, bypassPermissions, --tools "" sealing) 정착
  - ClaudeCodeTool (CR-044) 도 같은 CLI 호출하지만 일부 잠금 누락 (`--strict-mcp-config` 0건, default permission_mode null) → 다른 개발자도 같은 함정 빠질 위험 + 디버깅 비용 두 배
- **결함**:
  - **공통 정책 분산**: Worker 와 ClaudeCodeTool 이 같은 CLI 를 다른 정책으로 호출. 향후 CLI flag 변경 시 두 곳 따로 수정 필요. 한 쪽만 잠금 적용되면 다른 쪽이 침범 통로
  - **에이전트 배포 시 모드 외부화 부재**: 에이전트가 "Aimbase 도구만" / "CLI 본체 도구만" 사용 모드 결정을 코드 변경 없이 환경변수로 못 함
- **변경 내용**:
  1. **`ClaudeCliCommandBuilder` 신설** (`platform-core/llm/claudecli`): fluent API 로 CLI 인자 조립. `ToolMode` 단일 스위치 (AIMBASE / NATIVE / HYBRID) 로 도구 노출 정책 결정. 잠금 정책 (strict-mcp-config, permission-mode bypassPermissions, --tools "" sealing) 빌더 내부 default
  2. **`ClaudeCliAdapterConfig.toolMode`** 신규 필드 + getter/setter + `resolveToolMode()` enum 변환 헬퍼. application.yml 의 `platform.llm.anthropic-cli.tool-mode` (default `aimbase`) 외부화. 환경변수 `ANTHROPIC_CLI_TOOL_MODE` 로 에이전트 배포 시 override
  3. **`ClaudeCliWorkerPool`** 에 `defaultToolMode` 필드 + 신규 생성자 + `getOrCreateMain(runId, model, configDir, systemPrompt, toolMode)` 오버로드. AdapterConfig 가 default 주입, 호출처가 명시 시 override 가능
  4. **`ClaudeCliWorker.buildCommand`** 교체 — 직접 cmd.add 호출 → `ClaudeCliCommandBuilder.builder(...).build()` 사용. `setToolMode()` setter 추가 (Pool 이 spawn 전 호출)
  5. **`ClaudeCodeTool`** 보강 — `tool_bridge=aimbase-mcp-only` 시 `permission_mode` default 가 `bypassPermissions` 자동 적용. `--mcp-config` 가 하나라도 있으면 `--strict-mcp-config` 동반 주입 (Worker 와 동일 잠금). handledOptions 에 `--strict-mcp-config` 추가
  6. **단위 테스트 13 케이스** (`ClaudeCliCommandBuilderTest`): default AIMBASE 잠금 / Worker 시나리오 / ClaudeCodeTool 시나리오 / NATIVE / HYBRID / explicit 도구 리스트 / permissionMode override / strictMcpConfig 비활성 / system prompt 동시 적용 / resume+fork 순서 / sealNativeTools=false / toolsSpec explicit
- **변경 사유**:
  - 잠금 정책의 단일 진실 소스 — CLI flag 변경 시 빌더 한 곳만 수정
  - 에이전트별 도구 노출 모드 외부화 (환경변수)
  - ClaudeCodeTool 의 잠금 누락 (strict-mcp-config 0건) 보강 — 다른 개발자가 같은 함정 안 빠짐
- **영향 모듈**:
  - **BE 신규**: `llm/claudecli/ClaudeCliCommandBuilder.java`
  - **BE 수정**: `ClaudeCliAdapterConfig` (toolMode 필드) / `ClaudeCliWorker` (buildCommand 빌더 사용) / `ClaudeCliWorkerPool` (defaultToolMode + 오버로드) / `ClaudeCodeTool` (잠금 보강)
  - **설정**: `application.yml` 의 `platform.llm.anthropic-cli.tool-mode` 키 신규
  - **테스트**: `ClaudeCliCommandBuilderTest` (신규, 13 케이스)
  - **FE/DB/사이드카**: 없음
- **영향도**: Medium (cmd 빌더 추출 — 잠금 정책 동작은 동일, ClaudeCodeTool 의 strict-mcp-config 누락만 신규)
- **영향 범위**: CR-050 (Worker buildCommand) / CR-068 (--append-system-prompt 통합) / CR-044 (ClaudeCodeTool tool_bridge — 잠금 보강)
- **검증 결과 (2026-04-27 06:50, ANTHROPIC_CLI_TOOL_MODE=aimbase + run_adapter_compare.py)**:
  - 빌더가 만든 cmd 정확: `[claude, -p, --verbose, --input-format, stream-json, --output-format, stream-json, --tools, "", --strict-mcp-config, --mcp-config, {...}, --permission-mode, bypassPermissions, --append-system-prompt, ...]`
  - API tools=11/7, CLI 도구 정상 사용 — CR-067/068 동등성 유지
  - CLI 응답이 ClaudeCliCommandBuilder 인식: "ToolMode(AIMBASE/NATIVE/HYBRID) 단일 스위치로 도구 노출 정책... Worker와 ClaudeCodeTool 양쪽이 공유"
  - 단위: ClaudeCliCommandBuilderTest 13 PASS + Worker/Pool/Adapter 회귀 PASS + ClaudeCodeTool 컴파일 PASS
- **요청자**: 사용자 ("Tool 거 보고 구현하면 될 것을 우리가 생고생한 건가요?" → 공통화 정공 결정) | **승인자**: sykim (2026-04-27) | **적용 버전**: v8.5.2
- **변경 일자**: 2026-04-27
- **범위 경계**:
  - ClaudeCodeTool 의 buildCommand 전체를 빌더로 대체 — 본 CR 범위 제외 (json-schema, max-budget-usd, fallback-model, cli_options, --add-dir 등 ClaudeCodeTool 고유 옵션 다수, 빌더 시그니처 비대화. 잠금 정책만 통일)
  - tool-mode 의 런타임 동적 변경 (global_config) — 본 CR 범위 제외 (에이전트 배포 시점 결정으로 충분)
  - HYBRID 모드의 정밀 화이트리스트 (어떤 네이티브 도구 허용/차단) — 본 CR 범위 제외 (호출처가 allowedTools/disallowedTools 명시)
- **완료 기준**:
  - [x] ClaudeCliCommandBuilder 신설 + 단위 13 PASS
  - [x] ToolMode application.yml 외부화 (`tool-mode` 키 + ANTHROPIC_CLI_TOOL_MODE 환경변수)
  - [x] ClaudeCliWorker.buildCommand 빌더 사용 + Worker/Pool 회귀 PASS
  - [x] ClaudeCodeTool 잠금 정책 보강 (--strict-mcp-config 자동 주입 + bypassPermissions default)
  - [x] 어댑터 비교로 빌더 출력 정확성 + CR-067/068 동등성 유지 검증
- **원본 요구사항**: 본 카드 「발견 경위」 섹션 내장
- **Plan 파일**: 없음

---

### CR-070 | ClaudeCodeTool 실시간 스트리밍 중계 보강

- **변경 ID**: CR-070
- **변경 타입**: 변경
- **영향도**: Medium
- **적용 버전**: v8.5.3
- **상태**: 📝 발번
- **변경 일자**: 2026-04-27

#### 발견 경위

Claude 사용 3가지 방식((1) API / (2) CLI 어댑터 / (3) ClaudeCodeTool) 비교 과정에서 정액 플랜 ToS 경계 식별. (2)는 서버에서 외부 테넌트에 노출 시 "정액 플랜 API 재판매" 형태로 ToS 위반 소지가 큰 반면, (3)은 사용자 PC aimbase-agent 실행이라 안전. (3)이 표준 경로로 결정되었고, 사용자 PC Agent 실행 모델("두뇌도 사용자 PC, 손발도 Aimbase Tool")의 UX 완성을 위해 실시간 스트리밍 중계가 필요.

#### 변경 내용

**Phase A — 로컬 서버 실행 케이스 (당장 가치 큼):**
1. `ClaudeCodeTool.java:448-455` stdout 처리를 라인 단위 스트림으로 변경 (현재 통째로 누적 → 중간 이벤트 폐기)
2. `STREAM_SINK` ThreadLocal 패턴을 ClaudeCodeTool에 적용 (SubagentRunner와 동일 메커니즘)
3. ClaudeCliWorker의 `drainStdout()` 패턴 차용 (이미 라인 단위 NDJSON 처리 구현됨)

**Phase B — Agent 실행 케이스:**
4. Agent → 서버 진행 이벤트 push 채널 추가 (현재 동기 응답만 존재)
5. 서버가 받은 이벤트를 ChatController SSE로 중계

#### 참조 코드

- `ClaudeCodeTool.java:448-455` (현재 stdout 누적 지점)
- `ClaudeCodeTool.java:492-493` (`--output-format stream-json` 옵션)
- `ClaudeCliWorker.java:521-540` (라인 단위 스트림 모범)
- `SubagentRunner.java:45-64` (STREAM_SINK 패턴 모범)
- `ChatController.java:142-227` (사용자 SSE 출력 채널)

#### 영향 범위

- CR-042 (aimbase-agent 모듈), CR-044 (CLI 두뇌 + Aimbase 손발), CR-053 (서브에이전트 SSE)
- ClaudeCodeTool 호출처 (워크플로우 LLM_CALL, 직접 호출 등) — 스트리밍 사용은 옵션, 미사용 시 기존 동작 유지

#### 완료 기준

- [ ] Phase A.1 — ClaudeCodeTool stdout 라인 단위 reader로 변경
- [ ] Phase A.2 — `STREAM_SINK` ThreadLocal 적용 + 중간 이벤트 emit
- [ ] Phase A.3 — 단위 테스트 (스트림 이벤트 발행 검증)
- [ ] Phase B.1 — Agent → 서버 push 채널 설계
- [ ] Phase B.2 — 서버 수신 → ChatController SSE 중계
- [ ] Phase B.3 — 통합 테스트 (Agent 실행 시 사용자 SSE 수신 확인)
- [ ] 회귀 테스트 (CR-067/068 동등성 유지)

#### 범위 외

- 토큰 사용량·도구 호출 감사 로깅 보강 (후속 CR)
- Agent의 Claude 키 인지 문제 (별건 작업, CR-070 다음 진행 예정)
- (2) Claude CLI 어댑터 격리 (상용화 시점에 별도 처리)

#### 원본 요구사항

`docs/origins/원본_요구사항_CR070_ClaudeCodeTool_스트리밍중계_20260427.md`

#### Plan 파일

미작성 (Phase 별 작업 시작 시 생성)

#### 요청자/승인자

- **요청자**: 사용자 (대화)
- **승인자**: sykim
- **적용 버전**: v8.5.3

---

### CR-071 | ClaudeCliAdapter — 3경로 통일 (API / CLI어댑터 / ClaudeCodeTool)

- **변경 ID**: CR-071
- **변경 타입**: 변경
- **영향도**: High
- **적용 버전**: v8.6.0
- **상태**: ✅ 구현 완료 (2026-04-27, Phase 1~5)
- **설계서**: `docs/T3-12_CR-071_ClaudeCliAdapter_설계서.md`
- **변경 일자**: 2026-04-27
- **커밋 이력**: 3a85453 (Phase 1) → df168f8 (Phase 2) → 2554b5a (Phase 3) → 3878095 (Phase 4) → Phase 5 (가이드 + 본 항목)

#### 발견 경위

CR-070 진행 중 "Claude에게 작업 시키기"가 3개 경로((1) API / (2) CLI 어댑터 / (3) ClaudeCodeTool)로 분산되어 있다는 구조적 문제를 사용자가 지적. 인터페이스 3개 → 거버넌스(정책/Hook/max_iter/감사)가 경로마다 부분 적용. ToS 경계는 "어디서 CLI를 띄우는가"의 문제이지 "무엇을 호출하는가"가 아니므로, CLI 실행 주체(`ClaudeCliRunner`) 위치를 connection 설정으로 자유 배치하면 자연 해결됨. ClaudeCodeTool은 "ToS 우회로"라는 본질이라 도구가 아니라 LLM 어댑터로 재배치되어야 함.

#### 변경 내용

**핵심**: 모든 Claude 호출을 LLMAdapter 단일 인터페이스로 모은다. CLI를 띄우는 위치(=`ClaudeCliRunner`)를 connection 단위로 자유 배치.

```
OrchestratorEngine
  ├─ AnthropicAdapter        (Anthropic REST API — 기존)
  ├─ OpenAIAdapter
  └─ ClaudeCliAdapter        ← 이번 CR (HTTP로 Runner 호출)
       └─ ClaudeCliRunner HTTP API
            ├─ POST /v1/chat
            ├─ POST /v1/chat/stream  (NDJSON / SSE)
            └─ POST /v1/cancel
```

**명명 체계**:
- `ClaudeCliAdapter`: Aimbase 서버 in-process LLMAdapter 구현체. Runner를 HTTP로 호출.
- `ClaudeCliRunner`: 별도 프로세스 (서버/사용자 PC). HTTP 서비스. 안에서 `ClaudeCliWorker`로 CLI 실행.
- `ClaudeCliWorker` (CR-050) / `ClaudeCliCommandBuilder` (CR-069): Runner 내부 구현으로 이동.

**네이밍 정책**: API/CLI 어댑터 대칭 — `AnthropicAdapter`(REST API) vs `ClaudeCliAdapter`(CLI). 향후 OpenAI Codex / Gemini CLI는 별도 어댑터(`CodexCliAdapter`, `GeminiCliAdapter`)로 추가. 공통 추상화는 YAGNI.

**Runner 배치**:
- 내부/벤치마크: 서버 자체 (localhost:8290)
- 운영: 사용자 PC (aimbase-agent, 8190)
- connection.runner-url 정적 매핑

**CLI 모드 (CR-069 ToolMode 재활용)**: `AIMBASE` / `NATIVE` / `HYBRID` — connection 단위 선택.

**주요 작업**:
1. `ClaudeCliAdapter` 신설 (LLMAdapter 구현체)
2. `ClaudeCliRunner` HTTP API 명세 (`/v1/chat`, `/v1/chat/stream`, `/v1/cancel`)
3. aimbase-agent에 `--runner-mode` 추가 (LLM 호출 endpoint 노출)
4. `ClaudeCliLlmAdapter` (CR-050) → `ClaudeCliAdapter`로 진화 (이름 단축, 서버 in-process → HTTP 클라이언트)
5. `ClaudeCliWorker/Pool` (CR-050) + `ClaudeCliCommandBuilder` (CR-069) → Runner 내부 구현으로 이동
6. `ClaudeCodeTool` (CR-044) deprecation 마킹 + 후속 제거 계획

#### 영향 범위

- CR-042 (aimbase-agent), CR-044 (ClaudeCodeTool), CR-050 (ClaudeCliLlmAdapter), CR-069 (ToolMode/CommandBuilder), CR-070 (스트리밍 중계)
- BIZ-099 (정액 플랜 ToS 격리) / BIZ-100 (CLI 워커 상한) 재정의 — Runner 위치 기준으로 재서술
- 워크플로우 LLM_CALL 호출처 — connection 설정만 바꿔 ClaudeCliAdapter로 라우팅

#### 완료 기준

- [x] T3 설계서 작성 (`docs/T3-12_CR-071_ClaudeCliAdapter_설계서.md`)
- [x] `ClaudeCliRunner` HTTP API 명세 확정 (스트림/인증/취소)
- [x] aimbase-agent `--runner-mode` 골격 (LLM 호출 endpoint)
- [x] `ClaudeCliAdapter` 신설 + LLMAdapter 등록
- [x] `ClaudeCliLlmAdapter` 즉시 삭제 (단계적 deprecation 생략 — 운영 미사용)
- [x] `ClaudeCodeTool` 즉시 삭제 (단계적 deprecation 생략)
- [x] 단위 테스트 (RunnerController 11 + RequestContext 6 + AgentIdRequestFilter 5 + ClaudeCliAdapter 8 = 30 PASS)
- [ ] 통합 테스트 (서버 Runner + 사용자 PC Runner 양 시나리오) — Phase 5 후속 (실제 CLI 환경 필요)

#### 결정 사항 (2026-04-27 사용자 확정)

- **인증**: `X-Api-Key` 헤더 (FlowGuard/Aimbase 기존 패턴 재활용). mTLS/JWT는 후속 강화로 보존.
- **NAT 통과**: 기존 STUN/TURN + AgentRegistry 인프라 재활용 (CR-041/CR-042). 신규 작성 없음.
- **라우팅**: `X-Aimbase-Agent-Id` 요청 헤더 필수. 호출자(소비자앱/Claude Code/기타 MCP 도구)가 명시. 누락 시 400 에러. 자동화(로컬 토큰/IP 보조/디스커버리)는 별도 CR.
- **스트리밍**: 기존 SSE + STREAM_SINK + NDJSON 자산 재활용. 4단 파이프(ChatController SSE → Adapter → Runner NDJSON → CLI stream-json).

#### 범위 외

- 라우팅 자동화 — 로컬 토큰 자동 주입, IP 보조 매칭, 로컬 디스커버리 (별도 CR)
- 자체 소비자앱 SDK 자동 헤더 주입 (별도 CR)
- mTLS/JWT 보안 강화 (후속)
- OpenAI Codex / Google Gemini CLI 어댑터 (별도 후속 CR)
- **워크플로우 PARALLEL 스텝의 CLI 세션 fork/branch 라이프사이클** — `ClaudeCliWorkerPool.getOrSpawnBranchWorker / spawnForkedWorker / releaseBranchWorker / releaseForkedWorker` 는 cli-runner 모듈에 자산 그대로 보존되어 있으나, RunnerController API 로 노출되지 않았고 `ParallelStepExecutor` 의 `ClaudeCliBranchScope` 의존도 Phase 1 에서 제거됨. 영향: PARALLEL 스텝 안에서 `anthropic-cli` connection 사용 시 분기마다 같은 CLI 세션이 fork 되지 않고 별도 메인 워커가 사용됨 (느려지거나 맥락 분리). 시드 워크플로우 중 사용 사례 없음 + anthropic-cli 자체가 운영 미사용 → 실사용 영향 없음. 별도 CR 발번 (필요 시점에 메꾼다)

#### 원본 요구사항

`docs/origins/원본_요구사항_CR071_ClaudeCliAdapter_3경로통일_20260427.md`

#### Plan 파일

T3 설계서: `docs/T3-12_CR-071_ClaudeCliAdapter_설계서.md` (사용자 승인 2026-04-27).
Phase별 plan 파일은 각 Phase 시작 시 `~/.claude/plans/cr-071-phase-{n}.md` 로 생성.

#### 요청자/승인자

- **요청자**: 사용자 (대화)
- **승인자**: sykim
- **적용 버전**: v8.6.0
- **설계 승인**: 2026-04-27

---

### CR-072 | Aimbase 서버 도구 MCP endpoint 노출 (CLI 직접 호출 경로)

- **변경 ID**: CR-072
- **변경 타입**: 신규
- **영향도**: High
- **적용 버전**: v8.7.0
- **상태**: 📝 발번 (2026-04-27)
- **변경 일자**: 2026-04-27
- **관련 CR**: CR-041 (Agent Registry), CR-042 (aimbase-agent), CR-044 (CLI 두뇌 + Aimbase 손발), CR-071 (ClaudeCliAdapter — 3경로 통일)

#### 발견 경위

CR-071 마무리 단계에서 사용자 지적. CLI(Claude Code 등) 가 동작하는 동안 사용자 PC `aimbase-agent` 에 있는 **SDK 도구 14개**(FileRead/Bash/Glob/Grep 등) 외에 **Aimbase 서버에 있는 도구 30+개**(WebSearch / HttpRequest / SendMessage / ScheduleCron / NotebookEdit / LSP / Skill / Task* / Team* / RemoteTrigger / Brief / ImageAnalysis / Translation / SuggestBackgroundPR 등) 도 호출할 수 있어야 자연스럽다. 현재 `AimbaseMcpConfigGenerator` 가 생성하는 `--mcp-config` 는 `aimbase-agent --mcp-stdio` 1개만 박고 있어, CLI 가 서버 도구를 직접 호출할 채널이 없음.

#### 변경 내용 (개요)

1. **Aimbase 서버 측 MCP endpoint 신설** — `/mcp/sse` (Spring AI MCP server) 또는 stdio bridge 모드. 서버 ToolRegistry 에 등록된 도구를 MCP 도구로 자동 노출.
2. **AimbaseMcpConfigGenerator 확장** — 다중 `mcpServers` 박기:
   ```json
   {
     "mcpServers": {
       "aimbase-local":  { "command": "java", "args": ["-jar", "aimbase-agent.jar", "--mcp-stdio"] },
       "aimbase-server": { "url": "https://...../mcp/sse",
                           "headers": {"X-API-Key": "...", "X-Aimbase-Agent-Id": "..."} }
     }
   }
   ```
3. **권한/테넌트 격리** — 서버 MCP endpoint 가 X-API-Key + X-Aimbase-Agent-Id 헤더로 호출 컨텍스트(테넌트/사용자) 식별 → 도구 실행 시 TenantContext 적용. 잘못된 헤더는 401/403.
4. **도구 노출 정책** — 모든 30+ 도구를 무차별 노출하지 않고, "CLI 안에서 호출 가능한 도구" 화이트리스트 도입 (예: `mcp.cli-exposed-tools` 설정 또는 도구 메타데이터 플래그). 서버 측 관리 도구(예: TenantCreate 등)는 제외.
5. **이름 충돌 회피** — `mcp__aimbase-local__file_read` vs `mcp__aimbase-server__web_search` 처럼 prefix 분리로 자동 해결. 같은 이름의 도구가 양쪽에 있으면 정책 결정 필요 (서버 우선 / agent 우선 / 명시 prefix).
6. **Aimbase 서버 자체 OrchestratorEngine 도구 루프와의 일관성** — 같은 도구가 in-process(서버 직접 실행) 와 MCP(CLI → MCP → 서버 실행) 양쪽으로 호출 가능. 결과/감사 로그 동일 채널로 집계.

#### 후속 논의 키워드

- **MCP 서버 구현 방식**: Spring AI `mcp-spring-webmvc` 활용? 또는 자체 구현?
- **인증 흐름**: CLI 사이드 → 서버 MCP endpoint 호출 시 헤더 그대로 전달되는가? (Claude CLI MCP 클라이언트의 헤더 처리 검증 필요)
- **도구 화이트리스트 정책**: 자동 노출 vs 명시 등록 vs 도구 메타데이터(`@McpExposable` 등)
- **AIMBASE/NATIVE/HYBRID ToolMode 와의 관계** — HYBRID 모드에서 다중 MCP 서버 의미 재정리
- **TURN/STUN 경유 호출** (사용자 PC ↔ Aimbase 서버 통신 — 보통 서버는 공인 IP라 큰 문제 없음, 그러나 사용자가 사내망에서 SSE 연결 가능한지 검증)
- **워크플로우 SUB_WORKFLOW 와의 분리** — 서버 도구를 워크플로우 단계로 호출 vs CLI 안에서 직접 호출 — 두 경로의 의도 구분
- **CLI MCP 채널과 서버 OrchestratorEngine 도구 루프의 거버넌스 일관성** (정책 / max_iter / 감사 / Hook 적용)

#### 영향 범위

- `AimbaseMcpConfigGenerator` (다중 mcpServers 출력)
- 서버 측 신규 MCP Controller / `mcp-spring-webmvc` 의존
- ToolRegistry → MCP Tool 변환 어댑터 (이름 / 입력 스키마 / 출력 직렬화)
- `aimbase-api-guide.md` (MCP endpoint 문서화)
- `claudecode-mcp-setup.md` (다중 mcpServers 설정 예시 추가)

#### 완료 기준

- [ ] T3 설계서 작성 (`docs/T3-13_CR-072_Server_MCP_Endpoint_설계서.md`)
- [ ] 서버 `/mcp/sse` endpoint + 인증 + 테넌트 라우팅
- [ ] ToolRegistry → MCP 노출 어댑터 + 화이트리스트 정책
- [ ] AimbaseMcpConfigGenerator 다중 mcpServers 출력
- [ ] 단위 테스트 (MCP 핸들러 / 헤더 검증 / 도구 호출)
- [ ] 통합 테스트 (Claude Code 실 사용 — 서버 도구 호출)
- [ ] 가이드 문서 갱신 (api / claudecode-mcp-setup)

#### 범위 외

- 다른 CLI(Codex/Gemini) 의 MCP 클라이언트 호환성 (별도 후속)
- TURN/STUN 경유 SSE — 일반적으로 서버 측은 공인 IP라 불필요. 필요해지면 별도 CR
- ClaudeCliAdapter 의 in-process 도구 실행 폐기 (서버 도구 루프) — CR-072 결과에 따라 재정리

#### 원본 요구사항

CR-071 마무리 대화 (2026-04-27).
> "그런데 노출될일도 있을거잖아요.. 하다못해 claude code도 그렇잖아요"

→ CLI 가 서버 도구를 직접 호출하는 시나리오 (웹검색/외부 API/협업/스케줄/노트북 등) 가 자연스러운 사용 사례.

#### Plan 파일

미작성 (T3 설계서 진행 시 생성).

#### 요청자/승인자

- **요청자**: 사용자 (대화)
- **승인자**: sykim
- **적용 버전**: v8.7.0

---

### CR-074 | TURN-TCP (RFC 6062) ConnectionBind 모드 기반 NAT 우회 정공 구현

- **변경 ID**: CR-074
- **변경 타입**: 신규
- **영향도**: High
- **적용 버전**: v8.8.0
- **상태**: ✅ 구현 완료 + **정식 운영 e2e PASS** (2026-04-29) — 운영 서버 `59.8.160.12` (BE `aimbase-api-1` + coturn) → NAT 뒤 맥북 agent. BE 컨테이너 안에서 `curl http://<relay>/v1/health` → `200 OK {"status":"UP","active_runs":0,...}` 도달 확인. 핵심 누락 RFC 5766 §9 CreatePermission 추가 + `agent.turn.allowed-peer-ips` 필드 신설로 해결. 단위 15 PASS / 회귀 648 PASS
- **변경 일자**: 2026-04-29
- **설계서**: [T3-14_CR-074_TURN-TCP_NAT우회_설계서.md](T3-14_CR-074_TURN-TCP_NAT우회_설계서.md)
- **관련 CR**: CR-041 (Agent Registry / STUN·TURN 인프라), CR-042 (aimbase-agent), CR-071 (ClaudeCliAdapter — 3경로 통일), CR-072/073 (서버 MCP endpoint + agent Spring Boot 통합)

#### 발견 경위

CR-071/072/073 으로 ClaudeCliAdapter 3경로 통일과 서버 MCP endpoint 노출이 끝나면서, BE 가 NAT 뒤 사용자 PC 의 `aimbase-agent` 로 inbound TCP 호출을 보낼 경로가 정식으로 필요해짐. 현재 `AgentRegistryEntity.runnerEndpoint` 컬럼은 "공인 IP:포트" 가정으로 동작 — 실제 사용자 PC 가 NAT 뒤일 때는 도달 불가.

CR-041 단계에서 일부 스캐폴딩(`StunAddressResolver` / `TurnRelayClient`) 만 두고, 실제 BE→agent inbound 경로는 미해결로 남겨둔 상태였음. 사용자가 "WebSocket 상시 세션 부담을 피하고 필요할 때만 깨어나는 모델" 을 처음부터 원하셨고, 이번 CR 에서 해당 모델을 정공으로 완성한다.

#### 기존 스캐폴딩 점검 결과

- `TurnRelayClient` (sdk/tool-sdk-mcp): UDP DatagramSocket 기반 + `REQUESTED-TRANSPORT=17(UDP)` Allocate 만 구현. 현재 Aimbase 시나리오(BE→agent HTTP)에 부적합.
- `AgentLifecycle`: 결과를 `metadata.turnRelayAddress` 로 저장하지만 BE 측 사용처 없음 (dead path).
- `AgentRegistryEntity.runnerEndpoint`: BE 가 실제로 사용하는 컬럼. 여기에 **TURN 릴레이 주소 기반 HTTP base URL** 이 들어가도록 정렬해야 함.
- `ClaudeCliRunnerClient`: 일반 `HttpClient` 로 `URI.create(endpoint.runnerEndpoint() + "/v1/chat")` 호출. relay 주소가 그대로 들어가도 동작하는 구조.

#### 변경 내용 (개요)

1. **TurnTcpAllocator 신규** (`backend/sdk/tool-sdk-mcp`): TCP socket 기반 Allocate 전용 클라이언트.
   - `REQUESTED-TRANSPORT=6 (TCP)` Allocate 송신 (RFC 6062 §4.1)
   - `XOR-RELAYED-ADDRESS` 응답 파싱 → `String relayAddress`
   - control connection 은 close 하지 않고 **장기 유지** (Allocate lifetime refresh 포함)
2. **TurnConnectionBindHandler 신규** (`backend/sdk/tool-sdk-mcp`): control connection 위 `ConnectionAttempt` indication 처리 루프 (RFC 6062 §4.3).
   - indication 수신 → connection-id 추출 → TURN 에 새 TCP socket 수립 → `ConnectionBind` 송신
   - 응답 200 OK 후 해당 socket 을 agent 내부 HTTP 서버에 위임 (`Socket → ServerSocket-equivalent` 어댑터)
3. **AgentLifecycle 정렬**:
   - `turnRelayAddress` 별도 metadata key 폐기 → `metadata.runnerEndpoint = "http://<relay-ip>:<relay-port>"` 로 직접 등록
   - TURN 사용 시 `RunnerHttpServer` 가 일반 `ServerSocket.accept()` 대신 `TurnConnectionBindHandler` 가 push 하는 socket 을 처리하도록 어댑터 삽입
4. **`AgentConfig` 확장**: `turnTransport` 필드 (UDP|TCP, 기본 TCP), `turnLifetimeSeconds` (기본 600s, refresh 주기 = lifetime/2)
5. **BE 측 검증·문서화**:
   - `ClaudeCliAdapter` / `ClaudeCliRunnerClient` — 코드 수정 없음 (relay 주소 그대로 HTTP base URL 로 사용 가능 확인)
   - 가이드 갱신: `aimbase-ops-guide.md` (TURN 운영 / coturn 설정 예시), `aimbase-api-guide.md` (변경 없음 명시)
6. **e2e 시나리오**: NAT 뒤 agent → coturn(TCP allocate) → BE `/v1/chat` 호출 1회. 실측 환경 부재 시 mock-coturn 단위 테스트로 대체.

#### 후속 논의 키워드

- coturn 측 설정: `--no-tlsv1`, `--listening-port=3478`, `--tls-listening-port=5349` 등 — 현재 사내 coturn 인스턴스 설정 확인 필요
- TURN realm/shared-secret 운영: 현재 `AgentConfig.turnSharedSecret` 단일. 다중 테넌트/agent 격리는 차기 CR
- Allocate 실패 시 폴백: 직접 연결(공인 IP) → ngrok/frpc 보조 채널 → 작동 안하면 등록 거부
- agent 사이드 control connection 끊김 감지/재수립 (BIZ 신규 후보)
- 보안: relay address 가 노출되면 누구든 agent HTTP 에 도달 가능 → BE 의 `X-Api-Key` 검증이 유일한 방어선이므로 키 회전 정책 강화 필요

#### 영향 범위

- `backend/sdk/tool-sdk-mcp/src/main/java/com/platform/mcp/agent/TurnTcpAllocator.java` (신규)
- `backend/sdk/tool-sdk-mcp/src/main/java/com/platform/mcp/agent/TurnConnectionBindHandler.java` (신규)
- `backend/sdk/tool-sdk-mcp/src/main/java/com/platform/mcp/agent/AgentLifecycle.java` (relay 주소 → runnerEndpoint 정렬, control connection 보유)
- `backend/sdk/tool-sdk-mcp/src/main/java/com/platform/mcp/agent/AgentConfig.java` (turnTransport / turnLifetimeSeconds 필드)
- `backend/sdk/tool-sdk-mcp/src/main/java/com/platform/mcp/agent/TurnRelayClient.java` (UDP 전용 마킹 또는 deprecated)
- `backend/aimbase-agent/src/main/java/com/platform/agent/runner/RunnerHttpServer.java` (혹은 동등 클래스) — 외부 socket 위임 어댑터
- `docs/guides/aimbase-ops-guide.md` (TURN 운영 절차 추가)
- `docs/T3-14_CR-074_TURN-TCP_NAT우회_설계서.md` (후순위 — 구현 후 또는 검증 단계에서 정리)

#### 완료 기준

- [x] `TurnTcpAllocator` + `TurnConnectionBindHandler` + `TurnLoopbackBridge` 단위 테스트 (mock TURN — 10 PASS 신규)
- [x] `AgentLifecycle` TURN-TCP 분기 통합 (turnEnabled=true 시 `metadata.runnerEndpoint = "http://<relay>"`)
- [x] **agent jar 통합 완수** (CR-074 추가 작업) — `AgentProperties.turn.*` + `AgentAutoConfiguration` 14필드 + `AgentMcpServer` 자식 SpringApplication autoconfig exclude 8종 + cliArgs 포트 강제 + `AimbaseRegistrationClient` `X-Tenant-Id` 헤더 + `AgentLifecycle` 등록 실패 tolerance + 등록·Runner 모드 동시 활성화 (`agent.registration.enabled`)
- [x] **전체 e2e PASS**: 외부 curl → TURN relay(`59.8.160.12:61531`) → coturn ConnectionAttempt → agent ConnectionBind → loopback bridge → Tomcat RunnerController `/v1/health` 200 OK 응답 정상 수신
- [x] **RFC 5766 §9 CreatePermission 구현 추가** (디버깅 중 발견된 결정적 누락) — `TurnTcpAllocator.sendCreatePermission/sendRefresh` + `AgentConfig.turnAllowedPeerIps` + `AgentProperties.Turn.allowedPeerIps` + `AgentLifecycle` 자동 송신·갱신 스케줄러 (300s)
- [x] 가이드 갱신 (ops 가이드 v3.1.0)
- [x] `TurnRelayClient` (UDP) `@Deprecated` 마킹 완료
- [x] T3-14 설계서 작성 (`docs/T3-14_CR-074_TURN-TCP_NAT우회_설계서.md`)
- [x] coturn 서버 IP `59.8.160.12` 로 정정 (StunAddressResolver / AgentConfig 기본값)
- [x] flowguard_dev `connections` 시드 (`claude-cli-flowguard` 등록 / anthropic 키는 SQL 스크립트로 보관)
- [x] `widget.allowed-origins` FlowGuard FE Origin 추가 (`http://localhost:3180`, `http://59.8.160.12:3180`)
- [x] flowguard_dev tenant DB V49/V60 마이그레이션 적용 (agent_registry 테이블 + runner_capability 컬럼)
- [ ] (별도 후속 CR 후보) agent 등록 400 — scope JSON 형식 + validation message 노출 정밀 조사

#### 범위 외

- coturn 인스턴스 운영(설치/HA/로드밸런싱) 세부 — 별도 인프라 문서
- WebSocket / SSE 상시 세션 모드 (이번 CR 에서 의도적으로 회피하는 모델)
- 다중 TURN 서버 페일오버 (일단 단일 인스턴스 가정)
- TURN over TLS (TURNS) — 후속 보안 강화 CR 후보

#### 원본 요구사항

`docs/origins/원본_요구사항_TURN-TCP_NAT우회_RFC6062_20260429.md`

#### Plan 파일

미작성 (T3-14 설계서를 후순위로 미루기로 함 — 구현 진행하며 필요 시 발췌 작성).

#### 요청자/승인자

- **요청자**: 사용자 (대화 2026-04-29)
- **승인자**: sykim
- **적용 버전**: v8.8.0 (예정)

---

### CR-075 | ClaudeCliAdapter agent 라우팅 자동화 (user_ref 기반)

- **변경 ID**: CR-075
- **변경 타입**: 변경
- **영향도**: Medium
- **적용 버전**: v8.9.0
- **상태**: 구현 중
- **변경 일자**: 2026-04-29

#### 발단

CR-071 단계에서 `X-Aimbase-Agent-Id` 헤더를 호출자 책임으로 두고 자동화는 후속 CR로 분리(BIZ-101). 본 CR이 그 후속.

CR-074(NAT 우회) 통합 후 위젯에서 채팅 호출 시 헤더 매번 명시는 운영상 부적합:
- agent UUID는 **변동 식별자** (재기동 시 변경) — 매번 소비앱에 알릴 수 없음
- 위젯/소비앱이 인프라 식별자를 알아야 하는 건 추상화 깨짐

본질 정의: **agent = (사용자 PC × 사용자 세션)**. 사용자 본인이 자기 PC에서 자기 산출물을 작업하는 단위. 따라서 라우팅 키는 인프라 UUID가 아니라 **사용자 ID**(`user_ref`)가 자연스럽다.

#### 변경 내용

1. **agent 등록 페이로드에 `userId` 필드 추가**
   - `AgentRegisterRequest` DTO + `AimbaseRegistrationClient.register()` 시그니처 + `AgentProperties.userId` 필드
2. **같은 `userId`로 신규 등록 시 이전 ACTIVE 자동 DEREGISTER** — 사용자당 활성 agent 항상 0 또는 1
3. **`AgentRegistryService.resolveActiveByUserRef(userRef)`** — userId로 활성+runner 가용 agent 조회
4. **`RequestContext.userRef` ThreadLocal** — `JwtAuthenticationFilter.authenticateWidget()`에서 토큰 클레임에서 추출해 주입
5. **`ClaudeCliAdapter.resolveEndpoint()`** — 헤더 → 토큰 user_ref → 400 순으로 폴백 (헤더 명시는 디버깅 호환용 보존)

#### 변경 사유

- 운영에서 위젯/소비앱이 매번 헤더 박는 구조 비합리 (사용자 직접 지적)
- agent_id 변동성을 BE 내부에 캡슐화 → 외부 API 안정성 확보
- 위젯 토큰 user_ref 클레임 이미 존재 → 추가 인프라 불필요

#### 영향 모듈

- `platform-core`: `AgentRegistryService`, `AgentRegistryController`, `ClaudeCliAdapter`, `RequestContext`, `JwtAuthenticationFilter`
- `aimbase-agent`: `AgentProperties`, `AgentLifecycle`, `AimbaseRegistrationClient`

#### 영향 범위

- BIZ-099 (CLI ToS 경계) — 변경 없음
- BIZ-101 (CR-071에서 발번된 헤더 의무) — 본 CR로 자동화 완성
- 익명 위젯 사용자(user_ref 없음) → CLI 라우팅 불가, API 어댑터 폴백 (정책 확정)
- 한 사용자 = 활성 agent 1개 (덮어쓰기 정책 확정)

#### 원본 요구사항

`docs/origins/원본_요구사항_CR075_agent라우팅자동화_20260429.md`

#### 요청자/승인자

- **요청자**: 사용자 (대화 2026-04-29 — "별도 cr이에요? 이미 완료된 토론이 아니고?")
- **승인자**: sykim
- **적용 버전**: v8.9.0

---

### CR-083 | SessionStore 정합성 정공 정리 (멀티블록 보존 + seq 기반 idempotent)

- **변경 ID**: CR-083
- **변경 타입**: 변경
- **영향도**: High (대화 컨텍스트 손실 + LLM 누락 차단)
- **적용 버전**: v8.10.0 (예정)
- **상태**: 발번
- **변경 일자**: 2026-04-30

#### 발단

운영 로그 `Session {sid} DB has 6 messages but memory has 4 — skipping append` 로 두 번째 turn 메시지가 LLM에 전달 안 되는 보고. SessionStore 전수 점검 결과 race 외에 6개 추가 정합성 이슈 발견 — 사용자 결정 "정본으로 가시죠".

#### 7개 이슈

1. **🟠 appendNewMessages count race** — `existing < messages.size()` 후 INSERT 동안 다른 VT 끼어들기 → 카운트 비대칭
2. **🟠 appendMessage RMW race** — Redis read-modify-write lost-update → 메시지 자체 분실 (LLM 누락 진짜 원인)
3. **🔴 Tool/Image 블록 lossy 저장** — `extractText`로 Text 만 보존, ToolUse/ToolResult/Image/Thinking 영구 손실 → 환각 유발
4. **🔴 Redis/DB 진실 불일치** — TTL 만료 후 다른 세션처럼 동작
5. **🟡 VT 무제한 생성** — DB 풀 고갈 위험
6. **🟡 loadFromDb 캐시 덮어쓰기 race** — TTL 직후 첫 메시지 분실
7. **🟡 createdAt 정렬 비결정성** — 같은 ms 메시지 순서 뒤섞임

#### 변경 내용

**스키마 (Flyway V61)**:
- `conversation_messages` 에 `seq INTEGER NOT NULL` + `content_json JSONB NOT NULL` 추가
- `UNIQUE (session_id, seq)` 제약 + `idx_conv_msg_session_seq` 인덱스
- 기존 row backfill: `ROW_NUMBER() OVER (PARTITION BY session_id ORDER BY created_at, id) - 1` 로 seq 부여, content → `[{type:text, text:content}]` 로 변환

**SessionStore 재작성**:
- `ConcurrentHashMap<String, Semaphore>` 로 sessionId 별 직렬화 (Semaphore(1))
- 단일 가상스레드 Executor 1개 (Thread.ofVirtual().start 무제한 → ExecutorService 단일)
- `content_json` JSONB 로 ContentBlock 리스트 보존 (Text/ToolUse/ToolResult/Image/Thinking 모두)
- `messageType` 정확히 셋팅 (ToolUse → tool_use 등)
- `INSERT ... ON CONFLICT (session_id, seq) DO NOTHING` 로 idempotent
- `loadFromDb` 캐시 SET 도 lock 안에서만 → race 차단
- `extractText` 는 검색 용도로만 유지 (DB `content` 컬럼 동기화)

**Repository**:
- `findBySessionIdOrderByCreatedAtAsc` → `findBySessionIdOrderBySeqAsc` 로 교체 (createdAt fallback 제거)

**OrchestratorEngine**:
- 호출 측 변경 없음 (`appendMessage` 시그니처 동일)

#### 변경 사유

- 운영 로그 직접 원인 차단 (이슈 1, 2)
- 멀티모달 대화 컨텍스트 영구 손실 차단 (이슈 3, 4) — CR-061 첨부 이미지·CR-054 HttpRequestTool 결과 등
- VT 폭주 + 캐시 덮어쓰기 race + 정렬 비결정성 같은 잠재 결함 일괄 정리

#### 영향 모듈

- `platform-core`:
  - `domain/ConversationMessageEntity` (seq, content_json 필드 추가)
  - `repository/ConversationMessageRepository` (seq 기반 쿼리 + ON CONFLICT)
  - `session/SessionStore` (재작성)
  - `db/migration/tenant/V61__cr083_session_store_seq_jsonb.sql` (신규)
- 회귀 영향:
  - `api/ConversationController` (메시지 응답 DTO 변경 가능 — content_json 노출 여부 결정)
  - `api/SessionResumeController` (세션 복원 시 멀티블록 반환 형식)
  - `session/SessionBriefService`, `context/ContextAssemblyEngine` (메시지 로드 경로)

#### 영향 범위

- BIZ-002 (세션 TTL 24h) — 변경 없음, 단 TTL 만료 후 정상 복원이 새로 가능
- BIZ-057 (메시지 본문 32KB / 세션당 500개) — 유지
- CR-045 (대화형 채팅 UI) — 멀티모달 메시지 정상 복원 효과
- CR-046 (Soft Delete) — 영향 없음, deletedAt 조건 유지
- CR-049 (세션 복원·지침) — 복원 정확도 향상
- CR-061 (위젯 파일 업로드) — 첨부 이미지 컨텍스트 보존
- CR-077 (세션 race retry) — 본 CR 로 흡수, retry 메커니즘은 ON CONFLICT 로 단순화

#### 영향 설계서

- T3-3 (세션·대화 저장) — content_json 컬럼·seq UNIQUE 반영 필요
- T3-6 (실행 지시서) — SessionStore 직렬화 정책 추가

#### 운영 데이터 backfill

- 기존 ToolUse/ToolResult/Image 메시지는 이미 손실됨 — 복원 불가, 텍스트만 jsonb 변환 (수용)
- backfill 후 `seq IS NOT NULL` 검증

#### 추정

5MD — 마이그레이션 1MD + SessionStore 재작성 2MD + 테스트 1MD + 회귀/배포 1MD

#### 범위 밖 (후속 별도 CR)

- 위젯 ChatRecipe 통합 (project_widget_chat_recipe_idea.md 보관 중)
- 세션 관리 UX 정책 (selector / 제목 / 새 대화) — ChatRecipe 안에 흡수

#### 원본 요구사항

`docs/origins/원본_요구사항_SessionStore_정합성_정공_20260430.md`

#### 요청자/승인자

- **요청자**: 사용자 (대화 2026-04-30 — "SessionStore append race 부터 잡고", "정본으로 가시죠")
- **승인자**: sykim
- **적용 버전**: v8.10.0 (예정)

---

### CR-084 | WorkflowEngine 임의 cycle + 동적 N-way 라우팅

- **대상 기능 ID**: BIZ-009 (워크플로우 DAG 실행)
- **변경 타입**: 신규
- **변경 내용**:
  - 워크플로우 레벨 `graph_mode` 속성 (`dag` 기본 / `cyclic`). cyclic 명시 시에만 워크리스트 스케줄러 가동, DAG 는 기존 1-pass 무변경
  - `executeCyclic` 신설 — 워크리스트(worklist) 기반 스케줄러로 임의 노드 간 순환 지원 (agent↔tool 반복 등)
  - 신규 `ROUTER` StepType + `RouterStepExecutor` — 런타임 표현식/LLM 출력으로 N개 후보 중 1개 동적 선택
  - `ExpressionEvaluator` 추출 (CONDITION 평가기 분리, ROUTER 공유)
  - 그래프 레벨 무한루프 방어: run 당 총 스텝 실행 상한 (기본 50, 절대 200) — EVALUATOR_LOOP MAX_ITERATIONS_CEILING 과 별개
  - resume 시 worklist 상태 복원 (`pending_worklist` JSONB), 이벤트에 iteration index 추가
- **변경 사유**: LangGraph 격차 분석 결과, 임의 cycle 미지원(EVALUATOR_LOOP 한 패턴 한정) + CONDITION 2갈래 고정이 오픈엔드 에이전트 표현력의 핵심 격차로 확인
- **영향 모듈**: workflow (WorkflowEngine, ConditionStepExecutor, WorkflowValidator, WorkflowStep, WorkflowRunEntity, WorkflowEventPublisher), Flyway tenant V62
- **영향도**: High (엔진 실행 루프 재설계)
- **영향 범위**: BIZ-009, CR-049(resume), CR-058(이벤트), CR-055(EVALUATOR_LOOP 공존)
- **영향 설계서**: T3-7 (신규)
- **원본 요구사항**: `docs/origins/원본_요구사항_LangGraph격차_WorkflowEngine보강_20260516.md`
- **요청자**: 사용자 (대화 2026-05-16 — LangGraph 격차 비교 후 "부족한 부분 채우려고 합니다", "2개 CR 분할", "옥인 graph_mode 플래그")
- **승인자**: sykim
- **적용 버전**: v8.11.0 (예정)
- **변경 일자**: 2026-05-16
- **구현 상태**: ✅ **P1~P5 구현 완료** (2026-05-16, dev 브랜치). P1 ExpressionEvaluator 추출 / P2 ROUTER StepType+Executor+Validator / P3 V62 graph_mode + executeCyclic 워크리스트 스케줄러 + step budget(50/200) / P4 V63 pending_worklist + cyclic resume 복원 + 이벤트 iterationIndex(nullable) / P5 api-guide v3.1.0 + ops-guide v3.2.0. **platform-core 전체 664 테스트 PASS (0 fail/error)**. DAG 경로 무변경(하위호환 단위 입증). 한계: cyclic 실 DB e2e 미검증(IT 후속), V62/V63 운영 적용·커밋 미수행. 상세 — `docs/T3-7_..._설계서.md` § 6

---

### CR-085 | WorkflowEngine State 타입드 채널/reducer + 노드 내부 토큰 스트리밍

- **대상 기능 ID**: BIZ-009 (워크플로우 State 관리)
- **변경 타입**: 신규
- **변경 내용**:
  - `StepContext` 변수 접근을 중첩 경로(`{{step.a.b[0]}}`)로 확장 — 1뎁스/실패 폴백 동작은 기존 보존 (하위호환)
  - 채널 reducer (opt-in): `output_channel` + `reduce`(replace 기본 / append / merge). 미지정 = 현행 덮어쓰기 100% 보존
  - 메시지 누적 채널 (LangGraph add_messages 대응) — cyclic 그래프 대화 누적
  - `WorkflowEventPublisher.stepToken` 추가 — 노드 내부 LLM 토큰 단위 스트리밍 (opt-in `stream_tokens`, 기본 off). orchestrator SSE 공용 어댑터 콜백 재사용 (중복 구현 금지)
- **변경 사유**: LangGraph 격차 분석 결과, State 평면 문자열 치환(reducer/누적채널 부재) + 워크플로우 이벤트 step 단위 한정이 격차로 확인
- **영향 모듈**: workflow (StepContext, WorkflowEventPublisher, LlmCallStepExecutor + 9 executor 회귀)
- **영향도**: Medium (StepContext API 개편, 하위호환 보장)
- **영향 범위**: BIZ-009, 전 StepExecutor 9종, CR-084(append reducer 시너지/이벤트 iteration 합류)
- **영향 설계서**: T3-7 (신규)
- **원본 요구사항**: `docs/origins/원본_요구사항_LangGraph격차_WorkflowEngine보강_20260516.md`
- **요청자**: 사용자 (대화 2026-05-16 — "2개 CR 분할")
- **승인자**: sykim
- **적용 버전**: v8.12.0 (예정)
- **변경 일자**: 2026-05-16 (발번) / 2026-05-18 (P1~P4 구현 완료)
- **구현 상태**: ✅ **P1~P4 구현+테스트 완료** (2026-05-18)
  - P1: `StepContext.resolveRef` 첫 토큰 namespace 분리 + `traverse(root, 토큰리스트)` 중첩 경로 탐색 (`{{s.a.b[0].c}}`). 점/대괄호 없는 ref는 기존대로 원문 유지, 1뎁스는 기존 결과 동일
  - P2: `StepContext.withStepResult(stepId, result, outputChannel, reduce)` 오버로드 + `WorkflowEngine.applyStepResult` (DAG/cyclic 2개 호출처 위임). channel 미지정 시 기존 3-arg 그대로
  - P3: `WorkflowEvents.StepToken` + `WorkflowEventPublisher.stepToken` + `LlmCallStepExecutor.callLlmStreaming` (공용 `LLMAdapter.chatStream` 콜백 재사용, CountDownLatch 패턴은 OrchestratorEngine과 동일). `stream_tokens:true` + `response_schema` 없을 때만 활성. 3-arg 생성자 유지(기존 테스트 호환)
  - P4: api-guide v3.2.0 / ops-guide v3.3.0 갱신 + 부록 A 하위호환 6항목 검증
  - **검증**: `StepContextCr085Test` 17 PASS (하위호환 8 + 표현력 확장 9) + `LlmCallStreamingCr085IT` 5 PASS+1 SKIP(env 게이트) — P3 스트리밍 e2e (mock chatStream → 실 WorkflowEventPublisher → StepToken 도달 + 하위호환 4종), platform-core 전체 **659 PASS, 0 fail/0 error, 1 SKIP**
  - **마이그레이션 없음**: StepContext API + 이벤트 record 확장만 (DB 스키마 무변경)
- **알려진 한계 (정직 기록)**: P3 토큰 스트리밍의 `iterationIndex`는 null 고정 — `StepExecutor.execute(step, context)` 인터페이스가 cyclic 회차를 전달하지 않음(설계의 DAG/기존=null 계약과 호환). cyclic 회차별 토큰 정밀 매핑은 인터페이스 확장 동반 후속 영역(별도 CR). **P3 스트리밍 e2e는 `LlmCallStreamingCr085IT`로 검증 완료** (chatStream 콜백 → 실 publisher → StepToken 도달 전 경로 + 하위호환 4종 + iterationIndex=null 고정). 실 LLM 어댑터 왕복 변형은 `CR085_REAL_LLM_IT=true` 환경 게이트로 분리(스테이징 Connection 환경에서 본문 구성 시 활성)

### CR-086 | X-Tenant-Id 헤더 신뢰 경계 강화 (헤더-토큰 테넌트 일치 강제)
- **대상 기능 ID**: BIZ-003 (Database-per-Tenant 격리), TenantResolver, JwtAuthenticationFilter
- **변경 타입**: 신규
- **변경 내용**:
  - JWT access 토큰의 `tenant_id` claim 과 요청 `X-Tenant-Id` 헤더(또는 `tenant_id` 쿼리) 값이 불일치하면 거부 (cross-tenant 사칭 차단)
  - 위젯 토큰은 기존대로 토큰 claim 단독 신뢰 유지 (헤더 미사용 경로)
  - 불일치 거부 시 명확한 4xx 응답 + 감사 로깅 (BIZ-020)
  - 단위/통합 테스트: 토큰=헤더 일치 통과 / 불일치 거부 / 헤더 누락 시 토큰 claim fallback
- **변경 사유**: 소비앱(bidding-agency) 팀이 "mcp-servers/workflows 테넌트 격리 안 됨(tenant_id 컬럼 누락 전역 공유)" 보고. **실측 검증 결과 외부 진단은 반증** — mcp/workflow 는 `TenantRepositoryConfig` 로 테넌트 라우팅 DataSource 에 바인딩되어 Database-per-Tenant 물리 격리, `aimbase_master` 에 해당 테이블 자체 없음, 운영 DB 에서 테넌트마다 행 상이(bidding_system mcp1/wf2 · axopm_companyA mcp4/wf15 · 등). 운영 prod 인증 ON 으로 토큰 없이 헤더만 호출 시 HTTP 403. 다만 실측 중 **진짜 약점 발견**: `TenantResolver` 가 `X-Tenant-Id` 헤더를 무검증 신뢰하고 `JwtAuthenticationFilter` 가 토큰 `tenant_id` claim 과 대조하지 않아, A 테넌트 토큰 + `X-Tenant-Id: B` 로 cross-tenant 라우팅 가능.
- **영향 모듈**: TenantResolver, JwtAuthenticationFilter, SecurityConfig (검토)
- **영향도**: High (멀티테넌시 보안 경계)
- **영향 범위**: BIZ-003, BIZ-020, 모든 테넌트 스코프 API (`/api/v1/**`, master 제외)
- **영향 설계서**: T3-2 (API 설계) — 검토 대상
- **원본 요구사항**: `docs/origins/원본_요구사항_테넌트격리_헤더신뢰경계_20260529.md`
- **요청자**: 사용자 (소비앱 외부 보고 전달) | **승인자**: (대기) | **적용 버전**: (미정)
- **변경 일자**: 2026-05-29 (발번) / 2026-05-29 (코드 구현)
- **구현 상태**: ✅ 코드 구현 + 테스트 통과 완료, 운영 배포 대기 (사용자 "403 즉시 차단" 정책 선택)
  - 가드: `JwtAuthenticationFilter.java:111-122` — access 토큰 일반 테넌트 경로에서 `TenantContext`(TenantResolver가 헤더/쿼리로 설정) ↔ 토큰 `tenant_id` claim 불일치 시 403 + WARN 로그. platform/apps·widget·헤더미지정은 제외(기존 동작 보존)
  - 테스트: `JwtAuthenticationFilterTenantMatchTest.java` 4케이스 (일치 통과 / 불일치 403 / 헤더없음 토큰신뢰 / platform 스킵). 실제 JwtProvider 토큰 생성 방식
  - **검증**: platform-core 전체 회귀 **681 PASS, 0 fail/0 error, 1 skip** (기존 677 무유발). 배포(`./deploy.sh be`)는 별도 승인 필요
- **실측 근거 (요약)**:
  - 외부 진단 반증: `backend/platform-core/src/main/java/com/platform/config/TenantRepositoryConfig.java:11-19` (mcp/wf = 테넌트 DataSource 바인딩), `aimbase_master` 에 mcp_servers/workflows 테이블 없음, 테넌트별 행 상이
  - 운영 런타임: http://59.8.160.12:8280 토큰 없이 `X-Tenant-Id` 헤더만 → HTTP 403 (헤더 자체 없으면 400). 운영 prod 프로파일에서 인증 동작 — "헤더만으로 200" 재현 불가
  - 진짜 약점: `TenantResolver.java:134-136` (헤더 무검증 신뢰), `JwtAuthenticationFilter.java:99` (claim 추출하나 헤더 대조 없음)
- **미해결**: 외부에서 200 받았다는 정확한 호출 로그(Authorization 헤더 포함 여부 + 정확 엔드포인트 경로) 확보 시 외부 관찰 재현 경로 100% 확정 가능

---

### CR-087 | 워크플로우 FOREACH step (동적 컬렉션 fan-out)
- **대상 기능 ID**: BIZ-009 (워크플로우 DAG 실행), WorkflowStep.StepType, 신규 ForeachStepExecutor
- **변경 타입**: 신규
- **변경 내용**:
  - 신규 `FOREACH` StepType — 런타임에 정해지는 컬렉션의 각 원소에 동일 body step을 적용(map/fan-out)
  - body 는 임의 StepExecutor 위임 (LLM_CALL/TOOL_CALL/SUB_WORKFLOW/ACTION/AGENT_CALL) — `SubWorkflowStepExecutor.getExecutors()` 패턴 재사용
  - 각 원소를 `item_var`(기본 `item`) 로 stepResults 에 임시 주입 → body 에서 `{{item}}`/`{{item.field}}`/`{{index}}` 참조 (StepContext resolve 무변경, withStepResult 재사용)
  - 실행 모드 `mode: sequential(기본) | parallel` — parallel 은 PARALLEL 선례대로 Virtual Thread, `max_concurrency`(기본 5, BIZ-100 정신) 로 동시성 상한
  - 무한 방어 `max_items`(기본 100, cyclic step budget 정신) — 초과 시 step FAIL
  - 결과 수집: `collect: append(기본) | merge | none` — CR-085 reducer 의미 재사용. step output 은 `{ output: [...], results: [...], item_count: N }`
  - 부분 실패: `on_item_error: fail(기본) | continue` — continue 시 실패 원소는 `{error, status:"failed"}` 기록 후 계속(PARALLEL 선례 동형)
  - 중첩: body=SUB_WORKFLOW 로 자연 중첩 지원(budget 부모-자식 독립). FOREACH 직접 중첩(body=FOREACH)은 1차 범위 제외 — WorkflowValidator 에서 차단
- **변경 사유**: bidding-agency CR-013(슬롯에 모인 N개 제안서 파일 각각 parse → 합쳐 패턴 추출) 구현 중 "동적 컬렉션 fan-out" 빌딩블록 부재 발견. 실측 결과 `PARALLEL`=정적 step ID 목록(런타임 N 원소 map 아님), `ROUTER`=N중 1택, `cyclic`=노드 단위 수동 배선 + ExpressionEvaluator 에 size/index/카운터 연산 부재로 컬렉션 순회 선언적 표현 불가. fan-out 은 LLM 오케스트레이션 기본 빌딩블록(LangGraph Send/map 대응)이며 Java 로 풀면 소비앱마다 재구현 → 재사용 안 됨. 워크플로우 step 으로 두어 모든 소비앱이 선언적 공유.
- **영향 모듈**: WorkflowStep(StepType enum), ForeachStepExecutor(신규), WorkflowValidator(validateForeach), WorkflowEngine(스케줄러 무변경 — 단일 노드)
- **영향도**: High (워크플로우 엔진 핵심 빌딩블록)
- **영향 범위**: BIZ-009, 전 StepExecutor(body 위임), CR-084(cyclic — FOREACH 가 cyclic/DAG 양쪽 단일 노드로 동작), CR-085(collect reducer 재사용)
- **영향 설계서**: T3-7(EVALUATOR_LOOP/cyclic 설계 계열) — 후속 보정 대상
- **원본 요구사항**: `docs/origins/원본_요구사항_워크플로우_FOREACH_MAP_step_20260529.md`
- **요청자**: 사용자 (bidding-agency CR-013 패턴 추출 중 식별) | **승인자**: (대기) | **적용 버전**: (미정)
- **변경 일자**: 2026-05-29 (발번)
- **구현 상태**: 📝 발번 완료 (설계 확정, 구현 착수 — 코드 수정은 사용자 승인 후, 빌드/배포 별도 승인)
- **마이그레이션**: 불필요 — StepType 은 JSONB `steps[].type` 문자열 (ROUTER/EVALUATOR_LOOP 선례와 동일, DB 스키마 무변경)
- **설계 결정 (열린 질문 확정)**:
  - 중첩 fan-out: body=SUB_WORKFLOW 허용(자연 중첩), max_items budget 부모-자식 독립 적용. FOREACH 직접 중첩은 1차 범위 제외(검증기 차단)
  - 부분 실패: `on_item_error` config — 기본 `fail`, `continue` 시 실패 원소 기록 후 계속

---

### CR-095 | PDF Native 비전 파싱 (openclaude 1:1 포팅 — 텍스트 추출 대신 모델 비전)
- **대상 기능 ID**: BIZ-061(위젯 PDF 첨부), CR-094(ParseDocumentTool), BIZ-105~107(CR-092 OCR)
- **변경 타입**: 신규
- **변경 내용**:
  - PDF를 사이드카 텍스트 추출(unstructured/OCR, 건당 ~38초 직렬)이 아니라 **LLM API 안에서 모델 비전으로 파싱**한다. openclaude FileReadTool 로직 1:1 포팅.
  - **크기 게이트**: ≤3MB & PDF 지원 어댑터 → base64 `document` block 통째 (모델이 PDF 직접 봄). >3MB or 미지원 → poppler(pdf2image, CR-092에서 이미 설치)로 페이지→JPEG 이미지화 → `image` block 배열.
  - **상수**: `PDF_EXTRACT_SIZE_THRESHOLD`=3MB / `PDF_MAX_PAGES_PER_READ`=20 / `PDF_AT_MENTION_INLINE_THRESHOLD`=10 / `PDF_TARGET_RAW_SIZE`=20MB → `application.yml` (`aimbase.pdf.*`) 외부화.
  - **사이드카**: `pdf_to_images(base64, pages?)` MCP 도구 신설 — `pdf2image.convert_from_bytes` → `{images:[base64...], page_count, dpi}`. `pages` 파라미터(예 "1-5") 지원(`parsePDFPageRange` 포팅).
  - **도구 결과 멀티모달 주입(핵심 구조 확장)**: openclaude 의 `newMessages`(isMeta:true user 메시지로 document/image block 을 컨텍스트 스트림에 별도 주입) 대응. `ToolResult` 에 `newMessages` 필드 추가 + `ToolCallHandler` 도구 루프가 이를 `mutableMessages` 에 주입 + `UnifiedMessage.ofUserContent(blocks)` 팩토리 신설. (현재 `ContentBlock.ToolResult.content` 는 String 만 → tool_result 자체엔 메타 텍스트만, 실제 PDF/이미지는 별도 user 메시지로.)
  - **두 진입점 분기**: ① `ChatController.resolveDocumentBlock` 3MB 게이트 추가 ② `ParseDocumentTool` PDF 면 사이드카 텍스트 대신 비전 경로 + newMessages 반환.
  - **비전 주체**: Anthropic 기본(이미 작동) + 로컬 Ollama 비전 옵션(`OllamaAdapter` IMAGE_ONLY + `images` 경로 구조 준비됨). **전제조건**: 로컬 비전 경로는 Ollama 에 비전 모델(llava/qwen2-vl 등) pull 필요 — 현재 텍스트 모델 6개뿐.
- **변경 사유**: 사용자 지시 — "parse_document(OCR/추출) 쓰지 말고 base64 document block 으로 통째로 모델에 전달. 큰 PDF 는 페이지 이미지화 분기." parse_document 직렬 OCR/추출은 느리고(~38초) 표·레이아웃·도표를 뭉갬. 모델 비전은 OCR 단계 없이 페이지를 그림으로 직접 이해 → 복잡한 문서 품질↑. openclaude 가 이미 이 모델(전부 LLM 비전)이라 1:1 포팅.
- **영향 모듈**: 사이드카(rag_pipeline/MCP 도구), AnthropicAdapter, OllamaAdapter, ToolResult(SDK core), ToolCallHandler, UnifiedMessage, ChatController, ParseDocumentTool, MCPRagClient, PdfTextExtractor(폴백 유지)
- **영향도**: High (도구 루프 멀티모달 주입 = 오케스트레이터 핵심 구조 확장)
- **영향 범위**: CR-061(위젯 PDF 첨부), CR-094(ParseDocumentTool), CR-092(OCR — 미지원 모델 폴백 시 공존), BIZ-001(도구 루프 5회)
- **영향 설계서**: T3-* (도구/어댑터 계열) — 후속 보정 대상
- **원본 요구사항**: `docs/origins/원본_요구사항_PDF_비전파싱_20260604.md`
- **요청자**: 사용자 | **승인자**: 사용자 | **적용 버전**: v8.18.0
- **변경 일자**: 2026-06-04 (발번) / 2026-06-04 (1차 구현·배포) / 2026-06-05 (페이지 가드 후속)
- **구현 상태**: ✅ 운영 라이브 (1차 비전 게이트 + 페이지 분할 가드 후속)
- **마이그레이션**: 불필요 — 상수는 application.yml, ToolResult.newMessages 는 코드 필드 (DB 스키마 무변경)
- **설계 결정 (확정)**:
  - 미지원 어댑터(supportsPdf=false) PDF: **페이지 이미지화 강제** (supportsImage 도 false 면 PdfTextExtractor 텍스트 폴백)
  - 로컬 Ollama 비전 모델 선택(한국어 문서 품질) — 별도 결정 (보류)
- **후속 (2026-06-05, 페이지 분할 가드)**: 1차 배포 후 13MB/29p PDF AGENT_CALL(extract_facts) **300초 turn timeout** 발견. 근본원인=openclaude `getPDFPageCount > PDF_AT_MENTION_INLINE_THRESHOLD(10)` 가드 포팅 누락 — 3MB 크기 게이트만 가져오고 옆의 10p 분할 가드가 빠져, >3MB PDF 첫 20p 를 한 턴에 통째 이미지화→거대 입력 timeout. 해결(openclaude 1:1): ①사이드카 `pdf_page_count` MCP 도구 신설(pdfplumber, 렌더 없이 페이지 수) + `pdf_to_images` `total_pages` 반환 ②`MCPRagClient.pdfPageCount` ③`PdfVisionResolver.resolve(..., pages, allowSplitGuard)` — pages 지정 시 가드 우회+범위 렌더, 미지정+가드 시 페이지 수 확인→임계(`aimbase.pdf.inline-page-threshold:10`) 초과면 **NEEDS_SPLIT**(이미지화 안 하고 "pages 로 나눠 호출하라" 안내, 모델 자율 분할) ④`ParseDocumentTool` `pages` 파라미터 스키마 + NEEDS_SPLIT→`too_many_pages` 반환. 첨부 경로(ChatController)는 1회성이라 `allowSplitGuard=false`(가드 미적용, 첫 20p+truncated note). 테스트: 사이드카 pdf_images 20 + ocr 26 회귀 + PdfVisionResolver 14(가드 5 추가) + ParseDocumentTool/mcp.server 회귀 GREEN

---

### CR-147 | 스킬 묶음 범용화
- **대상 기능 ID**: PRD-341, PRD-342, PRD-343, PRD-344, PRD-345, PRD-346, FE-038, FE-039, FE-040 (신규)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_스킬묶음_범용화_20261012.md](origins/원본_요구사항_스킬묶음_범용화_20261012.md)
- **변경 내용**: Claude Code 스킬 묶음을 zip 그대로 올리고, 어느 모델과 연결이든 목록, 안내서, 파일, 스크립트 순으로 같은 도구로 쓴다. 상세 [T3-17](T3-17_CR-147_스킬묶음_범용화_설계서.md)
- **결정 (2026-10-12 22:30 사용자)**: 대규모 진행, 플랫폼 공용과 테넌트 전용(겹치면 테넌트 전용), 올릴 때마다 새 판과 단계 판 고정, 스크립트 전용 격리 컨테이너, CLI 세 모드 같은 도구(NATIVE 는 스킬 도구만), 지시문형 스킬 병존
- **영향 모듈**: domain, repository(master, tenant), api, tool/builtin, workflow/step, agent(SubagentRunner), mcp/server, llm/adapter(ClaudeCliRunnerClient), cli-runner, aimbase-agent(RunnerService), frontend(Skills, platform, workflow ConfigPanel), docker-compose, 새 컨테이너 skill-sandbox
- **영향도**: High
- **영향 범위**: BIZ-024(플랫폼 API), BIZ-020(감사 로그), CR-035(지시문형 스킬, 변경 없음), CR-104/CR-110(노출 정책), CR-117(작업장 머리글), CR-107(run 작업장)
- **영향 설계서**: T1-1(PRD-341~346, FE-038~040), T1-3(BIZ-118~123), T1-7(CR-147 작업 단위), T2-1(skill-sandbox), T3-1(스킬 묶음 테이블 6개), T3-2(스킬 묶음 API, 단계 config, 도구, /mcp-skills), T3-3(스킬 화면), T3-4(올리기, 상세, 단계 지정), T3-5(TC-SKB-001~028), T3-17(신규), aimbase-api-guide v3.17.0(§ 24), aimbase-ops-guide v3.9.0(§ 2-8, § 3-17)
- **영향 없음 확인**: T1-5 FSM(묶음은 활성 여부만 있고 상태 전이가 없다), T1-6 이벤트 계약(워크플로우 run 이벤트는 T1-6 범위 밖, STEP_START payload 에 칸만 는다), T2-2(구현 규약 변경 없음)
- **구현 (2026-10-13)**: 커밋 ece3426(보관과 올리기 API), af0bb02(skill_open, skill_read), e5b392e(실행 컨테이너와 skill_run), 00c074e(단계 지정과 판 고정), a4eba66(CLI 세 모드 통로), bf7e61c(화면: 스킬 묶음형 탭, 공용 스킬, 단계 스킬 칸, 런타임 설정 Skills 카드). 로컬에서 API 연결 AGENT_CALL, CLI 세 모드(AIMBASE, HYBRID, NATIVE), 실행 컨테이너 스크립트, 화면 브라우저 자동 점검까지 확인
- **기존 동작 변경**: 서버 MCP 통로(`/mcp`)의 도구 실행을 SDK 기본 스레드에서 요청 스레드로 옮겼다(`immediateExecution(true)`). 필터가 채운 테넌트와 요청 문맥이 도구까지 이어진다. 스킬 도구가 아닌 기존 서버 도구도 같은 스레드에서 돈다
- **화면 결정 (2026-10-13 사용자)**: 컨셉만 먼저(T3-3 v3.2), 컨셉 그대로 승인
- **남은 일**: 워크플로우 스튜디오 저장이 CR-147 과 무관하게 400(요청 본문의 description 을 서버가 받지 않음)이라 화면에서 단계 스킬 지정을 저장할 수 없다. 별도 결함으로 처리(CR-149 에서 고침)
- **상태**: 완료. 운영 배포 59.8.160.12 2026-10-14 17:09~17:20(sandbox, be, fe, agents), 우진비드 AWS 2026-10-14 17:35~17:47(./deploy.sh wjbid: skill-sandbox, api, aimbase-agent). 서버 열쇠(59 는 `.env`, AWS 는 `sandbox.env`)를 배포 때 넣었다. 테넌트 DB 는 기동 때 V72, V73 까지 적용(59 는 8곳, AWS 는 bidding_system). 두 서버 모두 api 에서 실행 컨테이너 health 200, 실행 컨테이너는 바깥 인터넷에 닿지 않음. AWS 에는 관리 화면이 없어 공용 스킬은 API 로 올린다

---

### CR-149 | 워크플로우 저장 API 와 스튜디오를 가이드 계약에 맞춤
- **대상 기능 ID**: PRD-039 (변경)
- **변경 타입**: 변경(결함)
- **원본 요구사항**: [docs/origins/원본_요구사항_워크플로우_스튜디오_저장_실패_20261013.md](origins/원본_요구사항_워크플로우_스튜디오_저장_실패_20261013.md)
- **발견 경위**: CR-147 7단계 화면 점검에서 단계 스킬 지정을 스튜디오로 저장하려다 400. 원인을 보다가 저장 API 가 소비앱용 가이드와도 어긋난 것을 찾았다(원본 2, 3절)
- **원인**: 2026-04-04 통합 커밋(5ba334f)에서 워크플로우 컨트롤러의 프로젝트 귀속과 필터(CR-021), 내 것만 보기와 만든 사람(CR-022), 아이디 자동 생성이 빠졌다. 설명 칸과 실행 모드(CR-084)는 저장 API 에 처음부터 없었다. 가이드의 errorHandling 칸 이름은 실제 모델과 달랐다. 스튜디오는 서버에 없는 status 를 보내고 필수 triggerConfig 를 보내지 않았다
- **변경 내용**:
  1. 테넌트 `workflows` 에 `description TEXT`. 저장 API 가 받는다
  2. 저장 API 에 projectId(생성 때, 비우면 X-Project-Id), graphMode(dag, cyclic, 그 밖은 400), id 자동 생성(생성 때 비우면 UUID), created_by 기록을 되살린다. 생성 때 이미 있는 id(비활성 포함)는 409 로 거부한다(지금은 기존 워크플로우를 덮어쓴다). 없는 프로젝트는 400(외래키 500 대신). created_by 는 그 테넌트 사용자일 때만 적는다(시스템 API 키, 임퍼소네이션은 users 에 없어 외래키로 실패한다)
  3. 목록의 my=true(내 것만)와 X-Project-Id 필터(그 프로젝트와 공유)를 되살린다
  4. errorHandling 은 retryMaxAttempts, retryDelayMs(0 이상 정수)만 받고 그 밖은 저장 때 400. 실행 때는 없는 칸을 기본값(2, 3000)으로 채우고, 옛 행의 모르는 칸은 버리고 아는 칸만 읽는다
  5. 스튜디오는 상세 조회로 불러오고 다 불러오기 전에는 저장하지 않는다. 저장 본문에서 status, trigger 를 빼고 화면에 칸이 없는 triggerConfig, errorHandling, graphMode 는 불러온 값을 그대로 보낸다. 새 워크플로우의 triggerConfig 는 {"type": "manual"}
  6. 서버가 모르는 칸을 거부하는 것은 유지한다
  7. 관리 도구(MCP)의 create_workflow, update_workflow 도 저장 API 와 같은 검사를 거친다. 단계 설정 검사, errorHandling 칸 검사, 생성 때 없는 프로젝트 거부. 검사에 걸리면 저장하지 않고 오류 결과(isError)에 사유를 담는다. 도구 설명과 AXOPM 워크플로우 가이드의 errorHandling 예시를 retryMaxAttempts, retryDelayMs 로 고친다
- **결정 (2026-10-13 사용자)**: 10:52:38 서버가 설명을 저장(①), 13:18:49 저장 API 를 가이드 계약대로 한 번에 맞춤(①), 14:37:26 관리 도구(MCP)도 같은 검사를 거치게 함(①, 원본 5절)
- **기존 동작 변경**: 프로젝트를 고른 상태의 워크플로우 목록이 그 프로젝트와 공유 것만 보인다. errorHandling 에 모르는 칸을 보내면 저장이 거부된다(지금은 저장되고 실행 때 무시). 일부 칸만 적은 errorHandling 의 재시도 간격이 0 에서 기본 3000ms 로 바뀐다
- **영향 모듈**: domain(WorkflowEntity), api(WorkflowController), auth(ResourceOwner), workflow(WorkflowValidator, ErrorHandling, WorkflowEngine), mcp/admin(AdminToolService, AimbaseAdminMcpConfig), Tenant 마이그레이션, frontend(WorkflowStudio, flowToWorkflow, useWorkflows, types/workflow)
- **영향도**: High (스튜디오로 워크플로우를 만들거나 고칠 수 없고, 가이드대로 부른 소비앱이 거부되거나 설정이 무시됨)
- **영향 범위**: PRD-039, CR-021, CR-022, CR-084, CR-147(단계 스킬 지정 저장)
- **영향 설계서**: T1-1(PRD-039), T3-1(workflows 칸 보정과 description), T3-2(워크플로우 생성/수정 요청과 목록), T3-3(WorkflowStudio 불러오기와 저장), T3-5(TC-WF-022~033, TC-MCP-ADM-006~009), aimbase-api-guide(워크플로우 생성 칸, errorHandling), aimbase-workflow-guide-for-axopm(errorHandling 예시)
- **영향 없음 확인**: T1-3(새 규칙 없음), T1-5 FSM(워크플로우 상태 전이 없음), T1-6 이벤트(바뀌는 이벤트 없음), T2-1, T2-2(구현 규약 변경 없음), T3-4(스튜디오 순서 표 없음)
- **범위 밖**: 워크플로우 목록 화면의 트리거, 상태, 실행 횟수, 성공률 칸이 서버가 주지 않는 칸을 읽는 문제(원본 4절). 저장 검사 오류 문구가 화면에 "Bad Request" 로만 보이는 문제(ResponseStatusException 이 오류 응답 틀을 타지 않음). 따로 올린다
- **검증 (로컬, 2026-10-13)**: 단위 시험 전체 통과. API 실측으로 TC-WF-022, 024~026, 028~032 확인. 스튜디오 화면 시험으로 TC-WF-023(저장 200, 설명 저장, triggerConfig, errorHandling, graphMode, 단계 스킬 유지)과 새 워크플로우 생성(수동 실행 트리거) 확인. TC-WF-027, 033 은 단위 시험. 관리 도구(MCP)는 로컬 서버에 MCP 로 직접 호출해 TC-MCP-ADM-006~009(옛 오류 처리 칸, 없는 프로젝트, 설정 빠진 단계, 수정 때 옛 칸 모두 오류 결과로 거부되고 저장 안 됨)와 올바른 칸 생성 확인
- **상태**: 완료. 운영 배포 59.8.160.12 2026-10-14 17:09~17:20(sandbox, be, fe, agents), 우진비드 AWS 2026-10-14 17:35~17:47(./deploy.sh wjbid: skill-sandbox, api, aimbase-agent)

### CR-150 | 관리 도구(MCP) 접속에 인증을 붙임
- **대상 기능 ID**: BIZ-045 (지키지 못하던 규칙), BIZ-124 (신규)
- **변경 타입**: 변경(결함)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR150_관리도구_MCP_접속_인증_20261014.md](origins/원본_요구사항_CR150_관리도구_MCP_접속_인증_20261014.md)
- **발견 경위**: CR-149 에서 관리 도구(MCP) 저장 검사를 로컬로 실측할 때 키, 토큰 없이 붙어 워크플로우를 만들었다(원본 2절)
- **원인**: 보안 설정이 `/admin-mcp/**` 를 인증 없이 열어 두었다(2026-03-29 c8dc5c9). 다루는 테넌트는 연결 주소의 tenant_id 를 그대로 믿고 MCP 세션에 묶는다. 같은 서버의 도구 MCP(`/mcp/**`)는 X-API-Key 인증을 거친다
- **변경 내용**:
  1. `/admin-mcp/**` 는 인증한 요청만 받는다. X-API-Key(시스템 API 키) 또는 Bearer 로그인 토큰. 인증 없으면 403
  2. 다루는 테넌트는 인증한 키나 토큰의 테넌트다. 연결 주소의 tenant_id 나 세션에 묶인 테넌트가 그와 다르면 403. 테넌트 없이 발급한 키는 주소의 테넌트 이름만 바꿔 어느 테넌트든 다룰 수 있으므로 관리 도구에서는 거부한다(403)
  3. 검사는 인증 다음, 권한 판정 전에 둔다. 세션을 연 뒤의 요청도 매번 같은 검사를 거친다. MCP 세션을 묶고(initialize) 푸는(DELETE) 것은 검사를 통과한 요청만 하고, 묶는 테넌트는 인증 주체의 테넌트다. 지금은 인증 전에 주소의 tenant_id 로 세션을 다시 묶어, 남의 세션 아이디만 알면 그 세션의 테넌트를 바꾸거나 지울 수 있다
  4. AXOPM 워크플로우 가이드의 연결 설정에 X-API-Key 헤더와 발급 방법을 적는다
- **결정 (2026-10-14 사용자)**: 05:08:08 별도 CR 로 관리 도구 접속에 인증을 붙임(①)
- **기존 동작 변경**: 키 없이 붙던 관리 도구 연결은 배포 뒤 403 으로 거부된다. AXOPM(dev-labs/axopm-v5) `.mcp.json` 은 키가 없고 CR-124 이전 주소(/admin-mcp/sse)라 주소, 형식, 키를 함께 고쳐야 한다. 그 저장소에 요청으로 알린다
- **영향 모듈**: config(SecurityConfig), mcp/admin(접속 테넌트 검사), auth(ApiKeyAuthenticationFilter 의 테넌트 없는 키 표시)
- **영향도**: High (인증 없이 테넌트의 워크플로우를 만들고 지우고 실행할 수 있음)
- **영향 범위**: BIZ-045, CR-020(관리 도구), CR-124, CR-125(세션 테넌트 묶기)
- **영향 설계서**: T1-3(BIZ-124), T3-2(관리 도구 MCP 접속 인증), T3-5(TC-MCP-ADM-010~016), aimbase-workflow-guide-for-axopm(연결 설정)
- **영향 없음 확인**: T1-1(관리 도구 기능 항목 없음, CR-020 범위), T1-5 FSM, T1-6 이벤트, T2-1(새 라이브러리 없음), T2-2(구현 규약 변경 없음), T3-1(테이블 변경 없음), T3-3, T3-4(화면 없음)
- **범위 밖**: 테넌트 없이 발급한 키가 일반 API 에서 X-Tenant-Id 로 다른 테넌트를 다룰 수 있는지(CR-086 은 로그인 토큰만 대조한다). 확인하지 않았고 따로 본다. 인증 전에 연결 주소의 테넌트 DB 연결을 준비하는 순서(McpTenantSessionFilter)
- **검증 (로컬, 2026-10-14)**: 단위 시험 TC-MCP-ADM-010~016 통과(접속 검사 8, 세션 묶기 4, 기존 세션 시험 10). 로컬 서버에 MCP 로 직접 접속해 키 없음 403, A 키로 A 접속과 도구 호출 성공, A 키로 B 주소 403, B 로그인 토큰으로 B 접속 성공, A 키로 B 세션 403, 키 없이 A 세션 403(뒤이어 A 키로 A 세션 정상), 테넌트 없는 키 403 확인
- **상태**: 완료. 운영 배포 59.8.160.12 2026-10-14 17:09~17:20(sandbox, be, fe, agents), 우진비드 AWS 2026-10-14 17:35~17:47(./deploy.sh wjbid: skill-sandbox, api, aimbase-agent). 두 서버 모두 키 없이 `/admin-mcp` 에 접속하면 403(59 는 `/admin-mcp/sse` 도 403). AXOPM 저장소에 연결 설정 변경 요청을 남김(dev-labs/axopm-v5 `docs/기록/요청_엠바스_관리도구_MCP_접속인증_CR-150.md`). 2026-10-16 운영에 AXOPM 관리 도구 전용 키 발급(id 378a3a3f-410d-4f59-a95f-c51f237c8037, 앞자리 plat-f84, 테넌트 axopm_companyA). 그 키로 접속, 도구 목록 14개, 워크플로우 목록 조회 성공, 다른 테넌트 주소는 403. AXOPM 의 연결 설정 교체는 그쪽에서 한다

### CR-151 | AWS 서버(우진비드) 배포 대상 추가
- **대상 기능 ID**: 운영 배포(배포 스크립트), CR-147 실행 컨테이너(BIZ-122)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR151_AWS_배포_대상_20261014.md](origins/원본_요구사항_CR151_AWS_배포_대상_20261014.md)
- **배경**: 우진비드(bidding_system 테넌트)가 쓰는 Aimbase 는 AWS 서버(54.116.150.247, /opt/wjbid/aimbase)에 따로 있다. 배포 스크립트에는 59.8.160.12 대상만 있어 CR-146 은 jar 를 손으로 바꿔 넣었다. AWS compose 는 서버에만 있고 스킬 실행 컨테이너가 없어 CR-147 을 쓸 수 없다
- **변경 내용**:
  1. AWS compose 를 저장소 `docker-compose.wjbid.yml` 로 옮긴다. 서버의 현재 파일에 build 설정(api, 러너), 실행 컨테이너(skill-sandbox)와 내부 망, 러너 기동 판정(healthcheck)을 더했다. 배포가 서버 파일을 이것으로 바꾸고 바꾸기 전 파일은 `deploy-backup/` 에 남긴다
  2. `./deploy.sh wjbid-sandbox`, `wjbid-be`, `wjbid-agent`, `wjbid`(이 순서로 셋). 나중에 생길 AXOPM AWS 와 구분해 대상 이름을 wjbid 로 시작한다(2026-10-14 17:33 사용자). 이 맥에서 만든 jar 와 Dockerfile 을 서버 `build/` 로 보내 서버에서 이미지를 만든다. 바꾸기 전 이미지는 `pre-<시각>` 태그로 남기고 되돌리는 명령을 출력한다. 기동 판정은 컨테이너 healthy 다
  3. 실행 컨테이너와 api 가 같이 쓰는 열쇠는 서버 `sandbox.env` 한 줄이다. 실행 컨테이너에 api.env 를 붙이지 않기 위해 따로 둔다(BIZ-122). 없으면 wjbid-sandbox 와 wjbid-be 가 멈춘다
- **결정 (2026-10-14 사용자)**: 17:14:39 배포 스크립트에 AWS 대상을 추가(①)
- **영향 모듈**: deploy.sh, docker-compose.wjbid.yml(신규)
- **영향도**: Medium (AWS 운영 서버 구성을 저장소 파일이 정하게 된다)
- **영향 범위**: CR-146(AWS 손 배포), CR-147(실행 컨테이너)
- **영향 설계서**: aimbase-ops-guide § 2-8(AWS 서버 순서)
- **영향 없음 확인**: T1, T2-1(새 라이브러리 없음), T3(앱 동작 변경 없음). 앱 소스 변경 없음
- **범위 밖**: AWS 에 관리 화면(FE)이 없어 스킬 묶음은 API 로 올린다. rag-pipeline 이미지는 다루지 않는다
- **검증**: 스크립트 문법 검사, AWS 서버의 임시 폴더에서 `docker compose config` 통과
- **첫 실행 (2026-10-14 17:28)**: 서버 `backup/` 이 root 소유라 compose 교체가 실패했고, `wjbid` 대상(당시 이름 aws)이 단계를 && 로 이어 set -e 가 꺼진 탓에 다음 단계로 진행했다. 실행 컨테이너 기동 판정에서 멈춰 서버는 바뀌지 않았다. 백업 폴더를 `deploy-backup/` 으로 바꾸고 단계를 한 줄씩 부르게 고쳤다
- **상태**: 완료. 우진비드 AWS 2026-10-14 17:35~17:47(./deploy.sh wjbid: skill-sandbox, api, aimbase-agent). 바꾸기 전 이미지는 `pre-20261014-173458` 태그로 남아 있다. 기동 ERROR 7건은 AWS 에 DB 가 없는 테넌트 7개의 DataSource 적재 실패로 CR-146 때와 같다. 러너 cli-runner-bidding 재등록, 입찰대행 MCP 자동 연결 확인


### CR-152 | CLI 작업이 앱 도구 서버 연결 전에 시작해 도구 없이 끝나는 결함
- **대상 기능 ID**: PRD-306(CLI 워커), CR-071 러너
- **변경 타입**: 변경(결함)
- **원본 요구사항**: [docs/origins/원본_요구사항_CLI_작업이_앱_도구_연결_전에_시작하는_결함_20261025.md](origins/원본_요구사항_CLI_작업이_앱_도구_연결_전에_시작하는_결함_20261025.md)
- **요청**: 입찰대행 플랫폼 CR-169 창. proposal-design 의 design_structure(AGENT_CALL, 연결 cli-runner-bidding-tools-001, AIMBASE)가 앱 도구를 한 번도 부르지 못하고 10초 안에 COMPLETED 로 끝난다. 2026-10-25 00:33~01:56 UTC 12회 중 6회
- **원인**: CLI 는 머리 없는 실행에서 MCP 서버 연결을 기다리지 않는 것이 기본값이다(2.1.197 바이너리: `nonBlocking: isMcpLadderNonblockingEnabled()`, 환경변수 `MCP_CONNECTION_NONBLOCKING` 이 거짓 값일 때만 끈다). 끄면 `MCP_CONNECT_TIMEOUT_MS`(기본 5000)까지 기다리고, 그래도 안 붙으면 기다림을 접고 시작한다. AWS 실행기에서 aimbase-server 연결은 284ms 걸리는데(CLI MCP 기록) 그 전에 턴이 시작되어, 최근 6시간 시작 기록 28회가 모두 `aimbase-server status=pending` 이었다. 모델은 도구를 찾지 못한 채 설명문을 내고, CLI 결과는 is_error 가 아니라 러너와 서버가 정상 완료로 받았다
- **변경 내용**:
  1. 러너 워커가 CLI 에 MCP 서버를 하나라도 넘기면 CLI 프로세스에 `MCP_CONNECTION_NONBLOCKING=false`, `MCP_CONNECT_TIMEOUT_MS=<러너 설정>` 을 준다. 설정은 `aimbase.runner.mcp-connect-timeout-seconds`(환경변수 `AIMBASE_RUNNER_MCP_CONNECT_TIMEOUT_SECONDS`), 기본 30초(CLI 의 서버 하나 연결 상한과 같음). 넘기는 서버가 없으면(NATIVE 스킬 지정 없음 등) 손대지 않는다
  2. 턴마다 오는 시작 신호(system/init)의 mcp_servers 에서, 넘긴 서버가 하나라도 connected 가 아니면(pending, failed, 목록에 없음) 그 턴을 `MCP server not connected at turn start: [이름=상태]` 로 실패시킨다. 러너는 워커를 닫고, 서버는 단계를 실패로 받아 기존 재시도(새 워커)에 태운다. NATIVE 스킬 지정이면 aimbase-skills 만 본다
- **결정 (2026-10-25 사용자)**: 12:14:55 이 방향으로 진행
- **영향 모듈**: cli-runner(ClaudeCliWorker), aimbase-agent(RunnerProperties, RunnerAutoConfiguration)
- **영향도**: High (같은 연결을 쓰는 상용 단계 전부: proposal-design, proposal-write-section, proposal-verify-fidelity, write_proposal)
- **영향 범위**: CR-071(러너), CR-112(is_error 실패 승격과 같은 재시도 경로), CR-126(AIMBASE 봉인), CR-147(aimbase-skills 통로)
- **영향 설계서**: T3-12 § 4.3(도구 호출 처리)에 연결 대기와 시작 확인을 적는다
- **영향 없음 확인**: T1(기능 추가 없음), T3-1(DB 없음), T3-2(API 없음), T3-3, T3-4(화면 없음). 가이드 문서는 러너 설정을 다루지 않아 변경 없음
- **CR-146 과의 구분**: CR-146 은 붙은 뒤 옛 실행기를 불러 호출이 실패하는 것이고, 이것은 호출 전에 연결이 안 된 것이다. 재기동 없는 10:13, 10:16 KST 에도 났다
- **검증 (로컬)**: 단위시험 ClaudeCliWorkerTest 30건 통과(새 5건: 연결 중이면 실패, 목록에 없으면 실패, 연결되면 진행하고 환경변수 전달, 서버 없으면 손대지 않음, NATIVE 스킬 지정은 aimbase-skills 만 확인). 실제 CLI 2.1.197 과 로컬 러너 jar 로, 1.5초 늦게 답하는 가짜 MCP 서버에서 고치기 전 기본값은 pending 으로 시작, 고친 러너는 connected 로 시작해 답을 냈다. 8초 늦는 서버에 상한 4초면 7.5초 만에 실패(`/v1/chat` 500, `/v1/chat/stream` error 이벤트)하고 CLI 프로세스가 남지 않았다
- **상태**: 완료(AWS). 우진비드 AWS 2026-10-25 13:19~13:23 KST(./deploy.sh wjbid-agent, 사용자 승인 13:18:52). 운영 실행기를 만든 작업 사본에서 그 뒤 바뀐 것이 이 변경뿐임을 확인하고 그 사본으로 빌드했다(compose, Dockerfile 은 서버 것과 같음). 바꾸기 전 이미지는 `aimbase-aimbase-agent:pre-20261025-131911`. CLI 2.1.197 그대로, 실행기 등록 정상. 연속 10회 확인과 IT-10-001 은 입찰대행 CR-169 창에 요청. 옛 서버(59.8.160.12)는 2026-10-25 18:49~18:52 KST 에 CR-153 과 함께 반영(./deploy.sh mcp, 사용자 승인 18:48:11, 되돌리기 태그 `pre-20261025-182917`)
- **운영 확인 (2026-10-25)**: 입찰대행 CR-169 창 회신(15:54~17:23 KST). 앱 재기동 15:55:51 직후 1회를 포함해 proposal-design 연속 10회가 모두 completed 이고 회차마다 save_proposal_structure 로 목차를 저장했다. 도구가 없다는 설명문은 0회. 같은 구간 실행기 기록 [CLI-INIT] 58회가 모두 `aimbase-server, status=connected` 이고 pending, failed, `not connected at turn start` 는 0회(Aimbase 쪽에서 실행기 로그로 대조). IT-10-001 은 관리자 검토(REVIEW)로 넘어가 충족. 이 10회 모두 목차 입력 도구 결과가 8,000자로 잘린 것은 CR-153 으로 따로 다룬다
- **시험항목 (2026-10-25)**: Aimbase 에 통합시험 장부(tools/testbook)를 새로 두고 영역 01 "CLI 작업과 앱 도구" 에 IT-01-001(연결 뒤 시작해 앱 도구를 부름, 서버), IT-01-002(연결 대기 설정 전달, 단위), IT-01-003(연결 안 되면 실패, 단위)을 넣었다. 단위 판정은 ClaudeCliWorkerTest 의 CR-152 시험 5건에 항목 번호를 붙여 잇는다. 서버 판정 조회는 시험준비에서 채운다 (사용자 19:05:21 결정)

---

### CR-153 | CLI 로 나가는 앱 도구 결과가 8,000자로 잘리는 결함
- **대상 기능 ID**: CR-072(서버 MCP 통로), CR-044 PRD-281(MCP 결과 축약), CR-041(Tool SDK MCP 서버)
- **변경 타입**: 변경(결함)
- **원본 요구사항**: [docs/origins/원본_요구사항_CLI_통로_도구_결과_8000자_자르기_20261025.md](origins/원본_요구사항_CLI_통로_도구_결과_8000자_자르기_20261025.md)
- **발견**: CR-152 운영 확인 중. 입찰대행 proposal-design 의 design_structure 결과문이 "가운데가 잘려 factorTree 와 준수 매트릭스 앞부분이 안 보이고, 잘림 안내에 result_id 가 없어 되찾을 수 없다" 고 적고, 저장된 목차에서 요구사항 일부(한 회차 13건)가 연결되지 않았다. CR-152 반영 전 성공 회차에도 있었다
- **원인**: get_proposal_design_input 결과 81,881자가 CLI 에 8,084자로 도착했다(연속 10회 모두. 실행 기록 본문의 생략 안내가 원본 81,881자 가운데 8,000자만 보이고 73,881자를 뺐다고 적음). 서버 MCP 통로(ServerMcpToolDispatcher.java:161)가 McpResultTruncator(기본 8,000자, 앞 70%, 뒤 30%)로 자른다. CR-044 때 Max 구독 토큰을 아끼려고 넣은 고정값이고, 잘린 가운데를 보관하지 않아 read_tool_result 로도 못 찾는다. 입찰대행 앱 MCP 응답에는 자르는 곳이 없다. Tool SDK 의 MCP 서버(McpToolConversion.dispatch, AgentMcpServer)도 같은 값으로 잘라, 소비앱과 aimbase-agent 의 도구는 Aimbase 에 닿기 전에 잘린다
- **CLI 동작 (2.1.197 바이너리와 로컬 실측)**: 도구 목록에 크기 표시가 없으면 25,000 토큰을 넘는 결과는 파일로 저장하고 알림만 준다(81,881자 실측). `MAX_MCP_OUTPUT_TOKENS` 를 올려도 50,000자를 넘으면 파일로 저장하고 앞 2KB 만 준다(실측). 도구 목록의 그 도구에 `_meta["anthropic/maxResultSizeChars"]` 가 있으면 토큰 검사를 건너뛰고 min(값, 500,000)자까지 그대로 준다(값 200000 에서 81,881자 그대로 실측). AIMBASE 모드는 Read 를 봉인하므로(CR-126) 파일로 돌린 결과는 모델이 읽지 못한다
- **변경 내용**:
  1. 서버 MCP 통로(/mcp, /mcp-skills)는 결과를 자르지 않는다(ServerMcpToolDispatcher)
  2. 도구를 실을 때 도구마다 `_meta["anthropic/maxResultSizeChars"]` 를 단다(ServerMcpConfig). 값은 런타임 설정 `orchestrator.mcp-tool-result-max-chars`, 기본 200,000. 0 이하나 숫자 아님은 기본값
  3. 30초 동기화가 설정값을 읽어 실어 둔 값과 다르면 그 서버의 도구를 모두 다시 싣고 도구 목록 변경 알림을 낸다. 새로 뜨는 CLI 워커부터 새 값을 쓴다
  4. Tool SDK MCP 서버(McpToolConversion.dispatch)도 자르지 않는다. tool-sdk-core 의 McpResultTruncator 는 쓰는 곳이 없어 지운다
  5. Master 마이그레이션 `V70__cr153_seed_mcp_tool_result_max_chars.sql` 로 설정값을 넣는다(ON CONFLICT DO NOTHING)
- **결정 (2026-10-25 사용자)**: 17:30:57 "1" (Aimbase 쪽 자르기를 빼고 크기는 CLI 장치에 맡기며, 한도는 런타임 설정으로). CLI 장치에 맡기는 방법은 결정 뒤 실측으로 도구 목록의 크기 표시로 정함(표시 없이는 파일로 돌아 AIMBASE 모드에서 못 읽음)
- **영향 모듈**: platform-core(ServerMcpToolDispatcher, ServerMcpConfig, Master V70), tool-sdk-mcp(McpToolConversion, AgentMcpServer), tool-sdk-core(McpResultTruncator 제거), aimbase-agent(tool-sdk-mcp 를 쓰므로 다시 빌드)
- **영향도**: High (CLI 연결로 큰 도구 결과를 받는 단계 전부. 상용은 입찰대행 proposal-design 등)
- **영향 범위**: CR-044(축약 도입), CR-048(API 경로 원본 보관, 변경 없음), CR-072(서버 MCP 통로), CR-126(AIMBASE 봉인), CR-147(/mcp-skills), CR-152(같은 상용 단계)
- **영향 설계서**: T1-3 BIZ-125, T3-13 § 3.1, § 4.2, § 4.4, T3-1 global_config seed, T3-5 TC-MCP-RES-001~005, 운용 가이드 v3.11.0 § 3-7, SDK 가이드 v1.4.0 § 7
- **영향 없음 확인**: T1-1(기능 추가 없음, 기존 통로 동작 보정), T2(새 라이브러리 없음. MCP Java SDK 2.0.0 의 Tool.meta 사용), T3-2(REST API 없음), T3-3, T3-4(화면 변경 없음. 런타임 설정 화면은 orchestrator.* 키를 Orchestrator 카드에 저절로 보여 준다), API 가이드(소비앱 REST 변경 없음). 입찰대행 앱 변경 없음
- **구현 (2026-10-25)**: 107ea54. 단위시험 통과. 로컬 실측에서 /mcp 도구 46개와 /mcp-skills 도구 3개 모두 `anthropic/maxResultSizeChars`=200000 을 실었고, 설정을 300000 으로 바꾸자 캐시가 지난 뒤 동기화에서 두 통로 모두 새 값으로 다시 실렸다. 쓰는 곳이 없어진 McpResultTruncator.java 는 따로 지웠다
- **배포 (2026-10-25)**: AWS 우진 api(18:12 KST 기동, Master V70 적용, get_proposal_design_input 다시 실림)와 aimbase-agent(18:13). 되돌리기 태그 aimbase-api:pre-20261025-180759, aimbase-aimbase-agent:pre-20261025-181308. 옛 서버(59.8.160.12)는 18:49~18:52 KST(./deploy.sh mcp: api 와 실행기 6개, 사용자 승인 18:48:11). 10-14 빌드 뒤 새로 들어간 것은 CR-152, CR-153 뿐임을 확인했다. Master V70 적용, 도구 다시 실림, 모두 healthy. 되돌리기 태그는 api 와 실행기 6개 모두 `pre-20261025-182917`
- **시험항목 (2026-10-25)**: 영역 01 에 IT-01-004(큰 앱 도구 결과가 잘리지 않고 닿음, 서버), IT-01-005(두 통로 도구 목록에 상한, 서버), IT-01-006(상한 변경 뒤 다시 실림, 합동과 서버), IT-01-007(설정이 없거나 0 이하면 기본값, 단위), IT-01-008(두 MCP 서버가 자르지 않음, 단위)을 넣었다. 단위 판정은 ServerMcpConfigTest, ServerMcpToolDispatcherTest, AgentMcpServerTest 의 CR-153 시험에 항목 번호를 붙여 잇는다. 대상 기능(PRD-281)이 T1-1 에 행이 없어 요구사항 ID 는 비워 두었다
- **운영 확인 (2026-10-25)**: AWS 반영 뒤 입찰대행 proposal-design 2회(62e37fb8 18:28 KST, 1d0bba1f 19:06 KST) 모두 completed. get_proposal_design_input 결과 본문이 앱이 낸 크기와 같은 81,881자, 81,887자로 끝까지 남았고 "결과 축약" 안내가 없다. 실행기 CLI 가 결과를 파일로 돌린 흔적(tool-results)은 0건. 두 회차 단계 결과문에 결과가 잘렸다는 설명이 없고, 저장한 목차의 연결되지 않은 SHALL 요구사항과 쓰지 않은 서류가 모두 0건이라고 적었다(반영 전에는 한 회차 13건)
- **상태**: 완료(AWS, 옛 서버)

### CR-154 | 실행기 CLI 의 MCP 접속 기록에 서버 API 키가 그대로 남는 결함
- **대상 기능 ID**: PRD-107(API Key 인증), CR-072(서버 MCP 통로)
- **변경 타입**: 변경(결함)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR154_CLI_접속기록_API키_노출_20261025.md](origins/원본_요구사항_CR154_CLI_접속기록_API키_노출_20261025.md)
- **발견**: CR-152 운영 확인 중(CR 후보 7). AWS 우진 실행기 컨테이너 `~/.cache/claude-cli-nodejs/-app/mcp-logs-aimbase-server/*.jsonl` 35개 모두에 "HTTP transport options" 줄과 함께 서버 API 키 원문이 있었다. 옛 서버 실행기 6개에는 0개. 볼륨이 아니라 컨테이너를 다시 만들면 지워진다
- **원인 (CLI 2.1.197 바이너리)**: MCP 접속 기록은 끌 수 없고(`initSinks` 가 늘 붙임), 머리글은 이름이 `authorization` 으로 끝날 때만 가린다. 환경변수 참조나 headersHelper 로 넘겨도 펼친 값이 적힌다. 실행기(ClaudeCliAdapterConfig)는 키를 `X-API-Key` 로 넘긴다
- **변경 내용**:
  1. ApiKeyAuthenticationFilter 가 `X-API-Key` 가 없으면 `Authorization: ApiKey <키>` 의 키로 인증한다. 스킴 이름은 대소문자를 가리지 않고, 둘 다 있으면 X-API-Key 를 쓴다. `Bearer` 는 건드리지 않는다
  2. 위젯 토큰 발급(WidgetTokenController)의 "API 키로 온 요청만" 검사도 같은 판정을 쓴다
  3. 실행기(cli-runner ClaudeCliAdapterConfig)가 aimbase-server 항목에 키를 `Authorization: ApiKey <키>` 로만 싣는다. NATIVE 의 aimbase-skills 항목은 이 항목을 본떠 같은 머리글을 쓴다
  4. 실행기가 CLI 를 띄울 때 남기는 자체 기록(ClaudeCliWorker "start: cmd=")이 --mcp-config 값을 통째로 찍어 키 원문이 컨테이너 기록에 남았다. 기록에 남길 때만 그 값 안의 headers, env 값을 [REDACTED] 로 가린다(배포 뒤 소스 대조로 발견, 사용자 22:26:43 /전승 으로 이 CR 에 포함)
- **결정 (2026-10-25 사용자)**: 19:25:03 "1=1" (서버가 Authorization 머리글로도 받고 실행기가 그 머리글로 보냄). 22:26:43 /전승 (실행기 시작 기록의 키도 이 CR 에서 가리고 실행기만 다시 반영)
- **영향 모듈**: platform-core(ApiKeyAuthenticationFilter, WidgetTokenController), cli-runner(ClaudeCliAdapterConfig), aimbase-agent(cli-runner 를 쓰므로 다시 빌드)
- **영향도**: Medium (키 노출은 실행기 컨테이너 안에 한정. X-API-Key 는 그대로 받으므로 기존 소비앱과 옛 실행기는 바뀌지 않는다. 반영 순서는 api 먼저, 실행기 나중)
- **영향 범위**: CR-025(시스템 API 키), CR-058(위젯 토큰), CR-072(서버 MCP 통로), CR-147(aimbase-skills), CR-150(관리 도구 MCP 인증)
- **영향 설계서**: T1-1 PRD-107, T3-2 API Key 인증, T3-13 § 1.3 #2 와 설정 예시, T3-5 TC-AK-011~015, API 가이드 v3.19.0, Claude Code MCP 연동 가이드 v1.3.0
- **영향 없음 확인**: T1-3(업무 규칙 변경 없음), T2(새 라이브러리 없음), T3-1(테이블 변경 없음), T3-3, T3-4(화면 변경 없음), 운용 가이드(관리 기능 변경 없음), SDK 가이드(Tool SDK 변경 없음)
- **구현 (2026-10-25)**: 단위시험 통과(ApiKeyAuthenticationFilterTest 4건 신규, WidgetTokenControllerTest 9건, ClaudeCliAdapterConfigTest 6건, ClaudeCliWorkerTest 30건). 로컬 서버(8181)에서 `Authorization: ApiKey` 로 /mcp 도구 46개, /mcp-skills 도구 3개를 받았고, 같은 키를 `Bearer` 로 보내면 403. 서버 CLI 와 같은 2.1.197 을 실행기 설정과 같은 머리글로 붙이자 aimbase-server 가 connected, 도구 46개였고, 접속 기록의 Authorization 값은 [REDACTED], 기록 안에 키 원문 0건
- **시험항목 (2026-10-25)**: 영역 01 에 IT-01-009(실행기 CLI 접속 기록에 키가 남지 않음, 서버), IT-01-010(Authorization: ApiKey 인증과 실행기 머리글, 단위)을 넣었다
- **배포 (2026-10-25)**: 사용자 승인 21:12:05(AWS api), 21:55:10(AWS 실행기, 옛 서버). AWS 우진 api 21:1x KST 기동 뒤 실행기 컨테이너 안에서 같은 키를 `Authorization: ApiKey` 와 `X-API-Key` 로 /mcp 초기화해 둘 다 200, 실행기 21:56 KST healthy. 옛 서버(59.8.160.12) `./deploy.sh mcp` 로 api 21:57, 실행기 6개 21:57 KST 모두 healthy. 되돌리기 태그는 AWS aimbase-api:pre-20261025-211216, aimbase-aimbase-agent:pre-20261025-215524, 옛 서버 api 와 실행기 6개 모두 pre-20261025-215644. 실행기를 새로 만들면서 키가 든 AWS 실행기 CLI 기록 35개도 함께 지워졌다. 배포 확인 시점까지 두 서버 모두 CLI 워커가 새로 뜨지 않아 새 기록은 아직 없다
- **구현 2 (2026-10-25)**: 변경 4. cli-runner 단위시험 전부 통과(ClaudeCliWorkerTest 에 IT-01-010 7 추가)
- **배포 2 (2026-10-25, 22:26:43 /전승)**: 변경 4 를 실행기에만 다시 반영. AWS 우진 aimbase-agent(되돌림 태그 pre-20261025-223112, healthy), 옛 서버 실행기 6개(pre-20261025-223229). 반영 직후 7개 모두 실행 중, CLI 시작 기록 0줄, 컨테이너 기록과 MCP 접속 기록 폴더에 키 원문 0건
- **운영 확인 (2026-10-25 22:4x, 사용자 22:39:18 승인)**: AWS 우진에서 입찰 도구 CLI 연결(cli-runner-bidding-tools-001)로 도구를 부르지 않는 채팅 1건을 보냄(세션 ff8fb13e). 입찰대행 워크플로우는 제안서 목차를 다시 저장(save_proposal_structure)해 쓰지 않았다. 응답 200, CLI 가 aimbase-server 도구 105개를 봄(서버가 Authorization: ApiKey 로 인증). 새 MCP 접속 기록의 "HTTP transport options" 줄은 Authorization [REDACTED], X-API-Key 없음. 실행기 시작 기록도 Authorization [REDACTED]. 컨테이너 기록과 접속 기록 폴더에 키 원문 0건. 옛 서버 실행기는 같은 소스로 반영했고 따로 돌려 보지 않았다
- **상태**: 완료

### CR-155 | 운영 키와 로그인 서명키가 저장소에 올라가 있음
- **대상 기능 ID**: PRD-107(API Key 인증), CR-098(운영 실행기 상주), CR-104(서버 MCP 키)
- **변경 타입**: 변경(결함, 운영)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR155_운영키_저장소_노출_20261025.md](origins/원본_요구사항_CR155_운영키_저장소_노출_20261025.md)
- **발견**: CR-154 작업 중(CR 후보 8). 저장소 파일의 값과 운영 컨테이너 값을 SHA-256 앞 8자리로 대조했다(원문은 찍지 않음)
  - 운영 compose 기본값과 같은 값을 쓰는 곳: 옛 서버 실행기 6개의 실행기 호출 키와 등록 키, 서버 MCP 키(입찰 bidding_system 키 행 9f95ff81 을 실행기 3개, WES bp_wes 키 행 7225dd98 을 실행기 2개). 우진 AWS 실행기의 실행기 호출 키, 등록 키, 서버 MCP 키(AWS master 의 같은 행 9f95ff81)
  - compose 에 기본값 없이 원문을 적은 곳: 옛 서버 lexflow 실행기의 서버 MCP 키(행 83645c80, 2026-10-10 07e4855 부터)
  - 두 서버 api 와 rag-pipeline 의 로그인 서명키(JWT_SECRET)가 저장소 docker-compose.yml, .env.docker 의 값과 같다. 저장소를 볼 수 있으면 관리자 로그인과 위젯 토큰을 위조할 수 있다
  - WES 키 행 7225dd98 은 WES 앱 컨테이너(bp-wes-api)도 AIMBASE_API_KEY 로 같이 쓴다
  - ENCRYPTION_KEY 도 저장소 값과 같지만 읽는 코드가 없다(git grep). 바꾸지 않는다
  - 실행기 등록 키(AGENT_API_KEY)는 서버가 검사하지 않는다. 등록, 상태 알림, 등록 해제 경로가 인증 없이 열려 있다(CR 후보 9)
- **변경 내용**:
  1. 운영 compose(docker-compose.prod.yml)에서 실행기 키 기본값 17곳과 lexflow 원문 1곳을 지우고 서버 .env 값을 반드시 읽게 했다. 값이 없으면 compose 가 멈춘다. .env.prod.template 에는 이름만 둔다
  2. 운영 값 교체(두 서버). 새 값은 서버에서 만들고 화면에 찍지 않는다. 바꾸기 전 환경 파일은 서버 deploy-backup/ 에 둔다
     - 로그인 서명키: 옛 서버 .env, AWS api.env 와 rag.env. api, rag-pipeline 을 다시 만든다
     - 실행기 호출 키: 옛 서버 .env, AWS agent.env 와 CLI 연결 config.runner_api_key(옛 서버 5개 테넌트 10개, AWS 입찰 2개)
     - 서버 MCP 키: 실행기 전용 새 행을 발급한다(옛 서버 입찰, WES 실행기 전용, lexflow 3개, AWS 입찰 1개). 실행기가 붙는 것을 본 뒤 옛 행을 끈다. 옛 서버는 입찰 9f95ff81, lexflow 83645c80. AWS 는 master 를 옛 서버에서 옮겨 와 세 행이 다 있고 쓰는 곳이 없어 셋 다 끈다. 옛 서버 WES 행 7225dd98 은 WES 앱이 쓰므로 그 앱 키를 바꿀 때 끈다
     - 실행기 등록 키: 새 값으로 바꾼다
  3. 운용 가이드 § 2-9 운영 서버 비밀값(v3.12.0)
- **결정 (2026-10-25 사용자)**: 22:42:23 "1" (새 CR 로 열어 기본값을 지우고 노출된 키를 새로 발급해 바꿈). 22:45:55 "1" (로그인 서명키 교체도 넣어 두 서버를 함께 바꿈)
- **영향 모듈**: 운영 설정(docker-compose.prod.yml, .env.prod.template), 두 운영 서버 환경 파일, master api_keys, 테넌트 connections
- **영향도**: High (서명키 노출은 인증 우회다. 교체하는 순간 관리자 화면과 위젯 로그인이 한 번 풀린다)
- **영향 범위**: CR-025(시스템 API 키), CR-058(위젯 토큰), CR-098, CR-104, CR-151(AWS 배포)
- **영향 설계서**: 운용 가이드 v3.12.0 § 2-9
- **영향 없음 확인**: T1(기능, 업무 규칙 변경 없음), T2(새 기술 없음), T3(API, 테이블, 화면 변경 없음), 소스 코드 변경 없음
- **시험항목 (2026-10-25)**: 영역 01 에 IT-01-011(운영 서버가 저장소에 적힌 키와 서명값을 쓰지 않음, 서버×2)
- **배포 (2026-10-25, 사용자 22:57:49 승인)**: 서버에서 스크립트로 교체, 새 값은 찍지 않음. 옛 서버 22:58 KST(되돌림 백업 deploy-backup/*.20261025-225755), AWS 우진 22:59(deploy-backup/*.20261025-225916). 키 행 발급(옛 서버 3, AWS 1), CLI 연결 실행기 호출 키 교체(옛 서버 10, AWS 2, 옛 키로 남은 연결 0), 환경 파일 교체, 옛 서버는 새 compose 로 바꿈. api, rag-pipeline, 실행기(옛 서버 6, AWS 1) 다시 만듦. api 상태 200
- **운영 확인 (2026-10-25 23:0x)**: 두 서버 api, rag-pipeline 서명키가 새 값. 실행기 7개 모두 호출 키 새 값, 새 키로 취소 요청 200, 새 서버 MCP 키로 /mcp initialize 200, 등록 ACTIVE(AWS 만 맞다. 옛 서버는 아래 정정). 끈 옛 키 행(옛 서버 9f95ff81, 83645c80, AWS 셋)으로 /mcp 403. 새 서명키로 발급한 60초 위젯 토큰으로 조회 200, 끝을 바꾼 토큰 403. 두 서버 전 컨테이너 환경값 대조에서 저장소 값과 같은 것은 ENCRYPTION_KEY(읽는 코드 없음)와 WES 앱의 AIMBASE_API_KEY(옛 서버 행 7225dd98, 아직 켜져 있음)만 남음
- **WES 앱 키 교체 (2026-10-25 23:05 KST, 사용자 23:04:49 권장안 위임)**: master 에 WES 앱 전용 새 행 "bp-wes-app (CR-155)" 발급, 옛 서버 /home/therecommerce/bp-wes/.env 의 AIMBASE_API_KEY 교체(바꾸기 전 파일 aimbase/deploy-backup/bp-wes.env.20261025-230536), bp-wes-api 만 다시 만듦(--no-deps). healthy, 새 키로 /mcp initialize 200, 옛 행 7225dd98 끈 뒤 옛 키 403, 2분간 오류 줄 0
- **마감 확인**: 옛 서버 전 컨테이너 환경값 재대조에서 저장소 값과 같은 것은 ENCRYPTION_KEY(읽는 코드 없음)뿐. 옛 키 행 셋 꺼짐, CR-155 새 행 넷 켜짐. IT-01-011 기대 2 가 성립한다
- **남은 것**: 없음. 실행기 등록 인증(후보 9), 옛 서버 DB 비밀번호와 5432 노출(후보 10)은 별건
- **정정 (2026-10-25 23:12)**: 옛 서버 실행기 6개는 22:58 재기동 때 api 보다 먼저 떠 등록에 실패했고 다시 시도하지 않아 등록이 빠져 있었다. 위 운영 확인의 등록 ACTIVE 는 재기동 전 등록이 5분 STALE 처리 전이라 남아 있던 것을 본 것이다. 23:24:25 사용자 승인으로 실행기 6개만 재기동해 23:24 에 다시 등록됐고 23:25 상태 알림이 정상으로 들어왔다. 그동안 들어온 CLI 요청은 0건이다. 재시도 결함은 CR-156
- **상태**: 완료

### CR-156 | 실행기 등록이 인증 없이 열려 있고, 등록에 실패하면 다시 시도하지 않음
- **대상 기능 ID**: CR-041(원격 에이전트 등록), CR-098(운영 실행기 상주), BIZ-078(상태 알림 60초), BIZ-126(신규)
- **변경 타입**: 변경(결함, 운영)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR156_실행기_등록_인증과_재등록_20261025.md](origins/원본_요구사항_CR156_실행기_등록_인증과_재등록_20261025.md)
- **발견**:
  1. 인증 없음(CR-155 후보 9). 등록(`POST /api/v1/agents/register`), 상태 알림(`POST /api/v1/agents/{id}/heartbeat`), 등록 해제(`DELETE /api/v1/agents/{id}`)가 permitAll 이다(SecurityConfig.java:89-90). 실행기가 보내는 등록 키(AGENT_API_KEY)는 api_keys 에 없는 값이라 검사되지 않는다. api 에 닿는 누구나 같은 이름으로 등록해 CLI 요청을 자기 주소로 받거나 남의 등록을 지울 수 있다. SDK 연결 안내(claudecode-mcp-setup.md 2-3)는 이미 `X-API-Key: <테넌트 키>` 를 싣게 적고 있다
  2. 재시도 없음. 2026-10-25 22:58 CR-155 배포에서 api 와 실행기를 함께 다시 만들었더니 옛 서버 실행기 6개가 api 보다 먼저 떠 등록에 실패했다. 실행기는 시작 때 한 번만 등록하고(AgentLifecycle.java:139-148), 실패하면 id 없이 `/agents/null/heartbeat` 를 1분마다 보내 400 을 받기만 했다. 23:24 까지 옛 서버 실행기 등록이 없었다(그동안 CLI 요청 0건). 서버는 모르는 id 의 상태 알림에도 200 을 준다(AgentRegistryService.heartbeat). 2026-06-13 CR-103 때도 같은 증상(id 없이 상태 알림, 5분 뒤 STALE)이 있었다
  3. 테넌트 섞임. 옛 서버 AXOPM, WorkMap 실행기는 입찰(bidding_system) 테넌트 키로 서버 MCP(/mcp)에 붙는다(docker-compose.prod.yml). 서버 MCP 도구는 키의 테넌트에서 돈다(ApiKeyAuthenticationFilter.java:95-96, ServerMcpToolDispatcher.java:43). 그 두 실행기의 CLI 가 부르는 Aimbase 도구는 입찰 테넌트 자료를 본다. 등록을 키로 인증하면 같은 이유로 입찰 테넌트에 등록되므로 실행기마다 자기 테넌트 키가 있어야 한다
- **변경 내용**:
  1. 서버. 등록, 상태 알림, 등록 해제의 permitAll 을 지워 `/api/v1/**` 인증을 받게 한다. 테넌트에 묶인 키로 들어오면 키의 테넌트에 등록된다(기존 필터 동작). 키 없음, 꺼진 키, 틀린 키는 403
  2. 서버. 상태 알림에 그런 등록이 없으면 404 를 준다(지금은 200). 해제된 등록(DEREGISTERED)은 지금처럼 200 이다. 같은 사용자의 두 PC 가 서로 해제하며 번갈아 등록하지 않게 하려는 것이다(CR-075 사용자당 활성 1개)
  3. 실행기(tool-sdk-mcp AgentLifecycle). 등록 id 가 없거나 상태 알림이 404 이면 상태 알림 주기마다 다시 등록한다. TURN 재할당 뒤 바뀐 등록 정보를 기억해 다시 등록할 때도 쓴다. 상태 알림 응답 코드를 돌려준다(AimbaseRegistrationClient.heartbeat)
  4. 운영 배선. 실행기마다 자기 테넌트 키 하나로 등록하고 서버 MCP 에도 붙는다. 옛 서버는 AXOPM, WorkMap 실행기 키 행을 새로 발급하고(`AXOPM_SERVER_MCP_API_KEY`, `WORKMAP_SERVER_MCP_API_KEY`), compose 에서 실행기 6개의 `AGENT_API_KEY` 를 그 실행기 서버 MCP 키와 같은 변수로 둔다. AWS 는 `agent.env` 의 `AGENT_API_KEY` 를 `AIMBASE_RUNNER_SERVER_MCP_API_KEY` 와 같은 값으로 둔다. 따로 있던 등록 키 값은 지운다
  5. 배포 순서. 키 행과 환경 파일, 새 실행기 먼저(서버가 아직 인증을 안 해도 등록된다), 그다음 api. api 를 다시 띄우는 동안 실행기는 재시도로 붙는다
- **결정 (2026-10-25 사용자)**: 23:04:49 "승인 받을일 있으면 권장으로 된승인은 위임할게요 자율로 가세요". 23:10:47 "권장" (CR-155 뒤 남은 후보 가운데 9번부터). 23:24:25 "재기동 승인" (옛 서버 실행기 6개 재기동으로 등록 복구)
- **영향 모듈**: platform-core(SecurityConfig, AgentRegistryController, AgentRegistryService), tool-sdk-mcp(AgentLifecycle, AimbaseRegistrationClient), 운영 설정(docker-compose.prod.yml, .env.prod.template), 두 운영 서버 환경 파일, master api_keys
- **영향도**: High (인증 없는 경로로 CLI 요청을 가로챌 수 있다. 재시도가 없어 api 와 함께 재기동하면 CLI 가 멈춘다)
- **영향 범위**: CR-041, CR-075(사용자당 활성 1개), CR-098, CR-103(등록 STALE), CR-104(서버 MCP 키), CR-155
- **영향 설계서**: T1-3(BIZ-126), T3-2(원격 에이전트 등록 인증), T3-5(TC-AGR-001~006), API 가이드 v3.20.0 § 14, SDK 가이드 v1.5.0 § 4.3, 운용 가이드 v3.13.0 § 2-9
- **영향 없음 확인**: T1-1(원격 에이전트 등록 기능 항목 없음, CR-041 범위), T1-5 FSM(ACTIVE, STALE, DEREGISTERED 전이 그대로), T1-6 이벤트(AgentRegisteredEvent 그대로), T2-1(새 라이브러리 없음), T2-2(구현 규약 변경 없음), T3-1(테이블 변경 없음), T3-3, T3-4(화면 없음)
- **시험항목 (2026-10-25)**: 영역 01 에 IT-01-012(실행기 등록은 테넌트 키로만 되고, api 보다 먼저 떠도 등록된다, 서버×2)
- **구현 (2026-10-25)**: SecurityConfig 에서 등록 경로 permitAll 삭제. AgentRegistryService.heartbeat 가 등록 유무를 돌려주고 AgentRegistryController 가 없으면 404. AgentLifecycle 이 상태 알림 주기마다 등록 id 가 없거나 404 면 다시 등록(heartbeatTick). docker-compose.prod.yml 실행기 6개의 AGENT_API_KEY 를 각 서버 MCP 키 변수로, .env.prod.template 에 AXOPM_, WORKMAP_SERVER_MCP_API_KEY 추가, AGENT_API_KEY 삭제. 단위시험 TC-AGR-001~006 통과(AgentRegistryHeartbeatTest, AgentLifecycleReregisterTest), tool-sdk-mcp 전체 35건 통과. IT-01-011 기대결과 1 을 고침(compose 가 빠진 변수 가운데 어느 것을 들어 멈출지는 정해져 있지 않다)
- **로컬 확인 (2026-10-25)**: api 8181, tenant_dev 키. 키 없음, 틀린 키로 등록 403. 맞는 키로 등록 201, 상태 알림 200, 모르는 id 상태 알림 404, 해제 204. 키 없는 상태 알림, 해제 403. api 를 끈 채 실행기를 띄우니 등록 실패 뒤 상태 알림 주기(10초)마다 7번 다시 시도했고, api 가 23:43:27 에 뜬 뒤 23:43:31 에 등록됐다. 등록 행을 지우니 다음 상태 알림이 404 를 받고 같은 순간 새 id 로 다시 등록됐다. 다른 테넌트 키(flowguard_dev)는 그 테넌트로 넘어가는 것까지 기록으로 봤으나, 로컬 flowguard_dev DB 에 agent_registry.turn_relay_address 칸이 없어 등록이 끝나지 않았다(로컬 테넌트 DB 가운데 이 칸이 있는 곳은 tenant_dev 하나). 이때 오류가 400 으로 바뀌어 나온 원인은 후보 12
- **운영 반영 (2026-10-25 23:58 사용자 "승인")**: 옛 서버 master api_keys 에 "AXOPM 실행기 MCP 키 (CR-156)"(axopm_companyA, 8fd50f29), "WorkMap 실행기 MCP 키 (CR-156)"(workmap, 5be7f2be) 추가, .env 에 두 변수 기록. AWS agent.env 의 AGENT_API_KEY 를 서버 MCP 키와 같은 값(8f4d3180)으로. 실행기 배포(`./deploy.sh agents`, `wjbid-agent`), api 배포(`./deploy.sh be`, `wjbid-be`). 옛 서버 .env 의 AGENT_API_KEY 줄 삭제(2026-10-26 00:07). 백업 deploy-backup/.env.20261025-2358, .env.20261026-0007, AWS deploy-backup/agent.env.20261025-2358
- **운영 확인 (2026-10-26 00:05, 두 서버)**: 키 없이 등록, 틀린 키로 등록, 키 없이 상태 알림, 키 없이 해제 모두 403, 등록 목록에 새 줄 없음. 실행기 키로 모르는 id 상태 알림 404. 실행기 7개(옛 서버 6, AWS 1) 모두 자기 테넌트에만 ACTIVE 로 있고 상태 알림 오류 0. AXOPM, WorkMap 실행기가 새 키로 서버 MCP 도구 목록 94개를 받았다. `./deploy.sh agents` 는 compose 의존 때문에 api 도 함께 다시 만든다. 이번에도 실행기 6개가 api 보다 먼저 떠 한 번씩 등록에 실패했고 다음 상태 알림에 스스로 등록됐다(IT-01-012 기대결과 2 와 같은 상황). 2026-10-25 22:58 장애도 같은 경로였다
- **상태**: 완료

### CR-157 | API 키 확인 필터가 요청을 두 번 흘리고, 테넌트 없는 요청에서 없는 표를 찾음
- **대상 기능 ID**: CR-025(api_keys 인증), PRD-107
- **변경 타입**: 변경(결함, 운영)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR157_API키_필터_이중처리와_오류기록_20261026.md](origins/원본_요구사항_CR157_API키_필터_이중처리와_오류기록_20261026.md)
- **발견**:
  1. 이중 처리(CR-156 후보 12). ApiKeyAuthenticationFilter 가 다음 단계 호출(filterChain.doFilter)을 키 확인 try 안에 두었다. 컨트롤러에서 예외가 나면 catch 가 debug 기록 한 줄로 삼키고 try 밖에서 같은 요청을 한 번 더 흘린다. 같은 요청이 두 번 처리되고, 본문이 있는 요청은 두 번째에 본문이 없어 진짜 오류 대신 400 "Required request body is missing" 이 나간다. CR-156 로컬 확인에서 다른 테넌트 키 등록 한 요청이 같은 스레드에서 SQL 오류, 필터의 인증 실패 기록, 본문 없음 400 을 차례로 남겼다
  2. 없는 표 조회(CR-155 후보 11). api_keys 에 맞는 키가 없으면 users.api_key_hash 폴백을 찾는다. users 는 테넌트 DB 에만 있는데, /mcp 처럼 테넌트를 정하지 않는 요청은 master 로 가서 `relation "users" does not exist` 를 ERROR 로 남긴다. 2026-10-26 05:10 옛 서버 api 에 틀린 키로 /mcp 를 보내 재현했다(응답 403 은 맞다)
- **변경 내용**:
  1. 키 확인을 authenticate() 로 떼고, 다음 단계 호출은 try 밖에서 한 번만 한다. 키 확인 자체에서 난 예외는 지금처럼 인증 없이 넘기되 warn 으로 남긴다(지금은 debug 라 DB 장애가 보이지 않는다)
  2. users 키 폴백은 테넌트가 정해진 요청에서만 찾는다
- **결정 (2026-10-26 사용자)**: 05:09:00 "1" (후보 11, 12 를 한 CR 로 묶어 진행)
- **영향 모듈**: platform-core(ApiKeyAuthenticationFilter)
- **영향도**: Medium (오류가 난 요청이 두 번 처리되고 진짜 오류가 가려진다. 쓰기 요청이면 두 번 반영될 수 있다)
- **영향 범위**: CR-025, CR-150(테넌트 없는 키 표시 그대로), CR-154(Authorization: ApiKey 그대로), CR-156
- **영향 설계서**: T3-5(TC-AK-017~019)
- **영향 없음 확인**: T1-1, T1-3(새 업무 규칙 없음, 인증 결과 그대로), T1-5, T1-6, T2-1, T2-2, T3-1(테이블 변경 없음), T3-2(응답 형식 그대로. 컨트롤러가 내던 원래 오류 코드가 그대로 나간다), T3-3, T3-4(화면 없음), API 가이드(호출 방법 그대로)
- **구현 (2026-10-26)**: ApiKeyAuthenticationFilter 의 키 확인을 authenticate() 로 떼고 다음 단계 호출을 try 밖으로. users 폴백은 TenantContext 가 있을 때만. 단위시험 TC-AK-017~019 추가, ApiKeyAuthenticationFilterTest 7건, AgentRegistryHeartbeatTest, AdminMcpTenantGuardTest, JwtAuthenticationFilter 시험 모두 통과
- **로컬 확인 (2026-10-26 05:12, api 8181)**: 틀린 키로 /mcp 403, users 표 오류 기록 없음(고치기 전 운영에서는 매번 한 줄). 다른 테넌트 키(flowguard_dev, 로컬 DB 에 칸이 빠진 테넌트)로 등록하면 진짜 오류 500 이 나가고 SQL 오류가 한 번, 본문 없음 400 과 필터 인증 실패 기록은 없다(고치기 전 같은 요청은 400). 맞는 키 등록 201, 키 없이 등록 403
- **운영 반영 (2026-10-26 05:14 사용자 "승인")**: 옛 서버 `./deploy.sh be`, AWS `./deploy.sh wjbid-be`
- **운영 확인 (2026-10-26 05:18, 두 서버)**: health 200. 틀린 키로 /mcp 세 번 모두 403, 그 사이 users 표 오류 기록 0줄(고치기 전에는 요청마다 한 줄). 키 없이 등록 403. api 재기동 뒤에도 실행기 7개(옛 서버 6, AWS 1)가 자기 테넌트에 ACTIVE 이고 상태 알림 오류 0
- **상태**: 완료

### CR-165 | bp-office 음성 합성 연결과 본문 이스케이프, 맥 음성 엔진과 목소리 선택
- **대상 기능 ID**: PRD-126(T1-7 음성 합성 창구), PRD-357, PRD-358, PRD-359, PRD-360
- **변경 타입**: 변경(1 ~ 6절, 결함) + 신규(9절)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR165_bp_office_음성_합성_연결과_본문_이스케이프_20261030.md](origins/원본_요구사항_CR165_bp_office_음성_합성_연결과_본문_이스케이프_20261030.md)
- **변경 내용**:
  1. (a7af0a8) 음성 합성 본문을 JSON 직렬화로 만들고, 관리 화면 모양 OpenAI 연결과 `apiKey_env` 를 찾는다. 빈 글 400, `OpenAI Compatible` 분류 바로잡기
  2. (설계) `voice` 가 목소리 목록에 있으면 맥 음성 엔진(Qwen3-TTS, MLX)을 먼저 쓰고 실패하면 OpenAI 로 전환한다. 목록 목소리 글의 날짜·시각을 읽는 말로 바꾼다. 목소리 목록 조회 `GET /speech/voices`. 목록 밖 목소리는 지금처럼 OpenAI
- **결정**: 10/30 06:11 컨타 [승인] 키는 서버 환경변수에. 10/31 07:08 컨타 [승인] 맥 상주 엔진, 실패하면 OpenAI. 10/31 사용자 목소리는 쓰는 사람이 선택, 10:36 첫 목소리 후보3
- **영향 모듈**: platform-core(SpeechController, speech 패키지, ConnectionApiKeys, ConnectionAdapterFactory), tts-mac-sidecar(새), Flyway master
- **영향도**: Medium (음성 합성을 부르는 곳은 bp-office 하나. 목록 밖 목소리는 지금과 같다)
- **영향 범위**: CR-011(음성 합성 창구), CR-134(받아쓰기 맥 엔진과 같은 전환 방식), CR-166(같은 모델, 다른 자리. 9.2 에서 나눔)
- **영향 설계서**: T1-1(PRD-357 ~ 360), T1-3(BIZ-136 ~ 138), T1-7(CR-165 묶음), T2-1(11. 음성 합성 맥 엔진), T3-1(`tts_local` 연결, `tts.*` 설정, `apiKey_env`), T3-2(`/speech/tts`, `/speech/voices`), T3-5(TC-TTS-201 ~ 237)
- **영향 없음 확인**: T1-5(상태 전이 없음, 응답을 바로 돌려준다), T1-6(이벤트 없음), T2-2(구현 규약 그대로), T3-3, T3-4(Aimbase 화면 없음. 목소리 선택 화면은 bp-office CR)
- **상태**: 진행중(9절 설계, 7절 질의 5, 6 사용자 결정 대기)

### CR-167 | 운영 Aimbase 에 같은 목소리 음성 생성기 올리기(필요할 때만 켜기)
- **대상 기능 ID**: PRD-355, PRD-356, PRD-361, PRD-362
- **변경 타입**: 변경(생성기 동작) + 신규(운영 chaws 생성기)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR167_운영_Aimbase_같은_목소리_음성_생성기_필요할_때만_켜기_20261103.md](origins/원본_요구사항_CR167_운영_Aimbase_같은_목소리_음성_생성기_필요할_때만_켜기_20261103.md)
- **변경 내용**:
  1. 생성기를 창구와 모델 프로세스로 나눈다. 만들 문장이 있을 때만 모델을 싣고, 일이 없으면 정한 시간 뒤 프로세스를 끝내 메모리를 돌려준다. 싣는 동안 온 문장은 기다렸다 만든다
  2. 모델 프로세스가 죽으면 정한 시간 동안 다시 싣지 않는다. 모델 파일은 기동할 때 받고 실을 때는 외부 망을 타지 않는다
  3. 실린 동안의 메모리를 줄이는 방법을 59 에서 재고 사용자가 견본을 듣고 고른다
  4. 운영 chaws 에 생성기와 CR-166 작업 창구를 올린다. 운영 3PL 보다 CPU 를 늦게 받고 코어와 메모리 상한을 둔다. `deploy.sh chaws-tts`
- **결정**: 11/03 07:48 사용자 서버는 늘리지 않고 일이 있을 때만 켠다. 07:50 요청서 승인
- **영향 모듈**: tts-sidecar, docker-compose.chaws.yml, docker-compose.prod.yml, deploy.sh. platform-core 소스 변경 없음(운영에는 CR-166 코드가 처음 올라간다)
- **영향도**: Medium (생성기를 부르는 곳은 bp-wms 하나. 운영 chaws 는 운영 3PL 과 같은 서버라 상한으로 막는다)
- **영향 범위**: CR-166(생성기, 작업 창구), CR-162(운영 chaws Aimbase)
- **영향 설계서**: T1-1(PRD-355, PRD-356 수정, PRD-361, PRD-362), T1-3(BIZ-139, BIZ-140), T1-5(생성기 모델 상태), T1-7(CR-167 묶음), T2-1(10. 음성 생성기), T3-2(503 뜻, 생성기 `/health`), T3-5(TC-TTS-157 ~ 166), 시험항목 IT-05-007 ~ 012
- **영향 없음 확인**: T1-6(이벤트 없음), T2-2(구현 규약 그대로), T3-1(테이블, 컬럼 없음. 운영에는 CR-166 의 V75 가 처음 돈다), T3-3, T3-4(화면 없음)
- **상태**: 진행중

### CR-168 | 실행기 연결 신호를 테넌트 분당 요청 한도에서 제외
- **대상 기능 ID**: BIZ-141(신규), BIZ-126
- **변경 타입**: 변경(요청 한도 판정)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR168_실행기_연결_신호_요청_한도_제외_20261103.md](origins/원본_요구사항_CR168_실행기_연결_신호_요청_한도_제외_20261103.md)
- **변경 내용**:
  1. 실행기 등록(`POST /api/v1/agents/register`)과 상태 알림(`POST /api/v1/agents/{UUID}/heartbeat`)을 테넌트 분당 요청 한도에 세지 않는다. 메서드와 경로를 함께 본다
  2. 등록 해제, 목록, 그 밖의 업무 요청은 지금처럼 센다
  3. 연결 신호는 전용 칸(`rl:agent-signal:{테넌트}:{분}`)으로 테넌트마다 따로 센다. 상한은 설정 `ratelimit.agent-signal-max-per-minute`(master `global_config`, 기본 60), 넘으면 429
- **결정**: 11/03 19:02 사용자 별건 CR 로 고친다. 11/04 05:07 사용자 등록도 넣는다, 연결 신호 전용 상한 분당 60 을 설정값으로 이 건에 함께
- **영향 모듈**: platform-core `RateLimitFilter`, `TokenBucketRateLimiter`, master V73(설정 시드). 실행기 쪽 변경 없음
- **영향도**: Low (요청 한도 판정 하나와 따로 세는 칸. 인증은 그대로)
- **영향 범위**: CR-013(테넌트 분당 요청 한도), CR-156(실행기 등록 인증), CR-167(운영 chaws 한도 거절)
- **영향 설계서**: T1-3(BIZ-141), T3-2(원격 에이전트 등록 인증 표), T3-5(TC-RL-001 ~ 008), API 가이드 § 14-4, 운용 가이드 § 2-12, 시험항목 IT-01-014 ~ 016
- **영향 없음 확인**: T1-1(기능 추가 없음), T1-5(실행기 상태 전환 그대로), T1-6(이벤트 없음), T3-1(테이블, 컬럼 없음. 설정 행 1개만), T3-3, T3-4(화면 없음)
- **상태**: ✅ 완료 (2026-11-04 59 반영 05:28, 운영 chaws 반영 05:42 `chaws-cr168` e8b1efd. 운영에는 설정 시드 V73 을 넣지 않고 코드 기본값 60)

### CR-169 | 구독 관리 화면과 API 에서 테넌트 분당 요청 한도 바꾸기
- **대상 기능 ID**: PRD-087, BIZ-142(신규)
- **변경 타입**: 변경(구독 변경 API, 「구독 관리」 화면)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR169_구독_관리_분당_요청_한도_변경_20261104.md](origins/원본_요구사항_CR169_구독_관리_분당_요청_한도_변경_20261104.md)
- **변경 내용**:
  1. 구독 변경 API 가 `apiRpmLimit` 을 받아 저장한다. 0 은 무제한이고 음수와 정수가 아닌 값은 400 으로 거절한다
  2. 「구독 관리」 화면에서 분당 요청 한도를 보고 바꾼다. 「일일 요청 한도」 칸을 없애고, 「월간 토큰 한도」와 「만료일」을 서버 값과 맞춘다
  3. 화면은 편집 창의 세 칸만 보내고, 빈 칸과 음수, 소수를 막고, 저장 실패를 표시한다
  4. 운영 chaws 에는 화면이 없어 API 만 반영하고 구독 조회 API 와 읽기 전용 DB 로 확인한다
- **결정**: 11/04 06:30 사용자 별건 CR 로 고친다. 11/04 06:43 사용자 결정 1 ~ 3(CR 문서 4절) 모두 권장안. 0 은 무제한으로 받는다, 운영 확인은 API 와 읽기 전용 DB, 만료일은 서버 값
- **영향 모듈**: platform-core `PlatformController`, frontend `Subscriptions`, `types/tenant`. 한도 판정 코드와 DB 구조 변경 없음
- **영향도**: Medium (플랫폼 관리자만 쓰는 API 와 화면. 「월간 토큰 한도」가 이 건부터 화면에서 저장되어 실제 LLM 호출 거절에 쓰인다)
- **영향 범위**: CR-013(테넌트 분당 요청 한도), CR-167(운영 chaws 한도 직접 수정), CR-168(연결 신호 전용 칸)
- **영향 설계서**: T1-1(PRD-087), T1-3(BIZ-142), T1-7(CR-169 묶음), T3-2(구독 수정 요청 스키마), T3-3(Subscriptions), T3-4(구독 관리), T3-5(TC-SUB-001 ~ 009), 운용 가이드 § 2-2, § 2-12, 시험항목 IT-01-017 ~ 025
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(라이브러리, 구현 규약 그대로), T3-1(컬럼과 설명이 이미 있고 마이그레이션 없음), API 가이드(소비앱이 부르지 않는 플랫폼 관리 API)
- **상태**: 완료 (2026-11-04 59 반영 07:08, 운영 chaws 반영 07:49 `chaws-cr169` 964ce90. 운영에는 API 만 반영, 운영 `bp_wms` 한도 600 그대로)

### CR-170 | 사이드카 지식소스 전체 삭제와 검색 결과 문서 ID 2건
- **대상 기능 ID**: PRD-052, PRD-053
- **변경 타입**: 결함 수정(사이드카 문서 넣기, 동기화) + 변경(검색 응답 칸)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR170_사이드카_문서_넣기와_검색_결과_문서ID_20261108.md](origins/원본_요구사항_CR170_사이드카_문서_넣기와_검색_결과_문서ID_20261108.md)
- **변경 내용**:
  1. 사이드카 `ingest_document` 는 문서 ID 가 있으면 그 문서의 임베딩만 지운다. 문서 ID 가 없을 때와 `ingest_file` 은 지식소스 전체를 바꾼다. 파일을 못 읽으면 지우지 않는다
  2. BE 동기화의 사이드카 경로는 모은 문서가 있으면 첫 문서 전에 한 번 지식소스를 비우고, 없으면(`api` 유형) 지우지 않는다. 문서마다 지식소스 전체를 지우던 contextual, parent_child 경로를 고친다
  3. 검색 응답 `data.results[]` 에 `documentId`(넣을 때 준 값)와 `vectorScore`(0 ~ 1 코사인, 키워드로만 걸린 항목과 음수는 0)를 더한다. 사이드카 검색과 재순위가 두 값을 잃지 않게 한다
- **결정**: 11/08 11:47 사용자 /전승 으로 수정 창을 연다. 11/08 11:59 컨타가 범위에 검색 칸을 더해 2건. 12:07 axopm CR-168 3.4절 계약 회신(텍스트 넣기 전용 지식소스는 `api` 유형, Aimbase 먼저 배포)
- **영향 모듈**: python-sidecar `db`, `ingestor`, `searcher`, `reranker`, `server`. platform-core `IngestionPipeline`, `VectorSearcher`, `RetrievedChunk`, `KnowledgeController`. DB 구조 변경 없음
- **영향도**: Medium (문서 넣기를 쓰는 소비앱은 AXOPM 하나. 운영 59 에서 문서가 둘 이상 남은 지식소스가 없다. 검색 칸은 더하기만 한다)
- **영향 범위**: CR-002(하이브리드 검색), CR-011(텍스트 직접 인제스션), CR-142(사이드카 테넌트 DB), AXOPM CR-168
- **영향 설계서**: T1-7(CR-170 묶음), T3-2(ingest-text, sync, 소스 유형 `api`, 검색 응답 스키마, 사이드카 도구), T3-5(TC-RAG-006 ~ 011, TC-PY-RAG-008 ~ 014), API 가이드 § 2-2, § 3, 운용 가이드 § 3-6, 시험항목 IT-07-001 ~ 006
- **영향 없음 확인**: T1-1, T1-3(요구 그대로, 결함 수정), T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(라이브러리, 구현 규약 그대로), T3-1(`embeddings.document_id` 와 인덱스가 이미 있음), T3-3, T3-4(화면 없음)
- **상태**: 완료 (2026-11-08 12:38 운영 59 반영. 우진비드와 운영 chaws 는 반영하지 않는다)

### CR-171 | 음성 생성기 무음 기준 고치기와 무음 작업 재사용 막기
- **대상 기능 ID**: PRD-354, PRD-355
- **변경 타입**: 결함 수정
- **원본 요구사항**: [docs/origins/원본_요구사항_CR171_음성_생성기_무음_기준_20261108.md](origins/원본_요구사항_CR171_음성_생성기_무음_기준_20261108.md)
- **변경 내용**:
  1. 생성기 무음 기준을 코드 상수(-100 dB)에서 음색 설정 `silent_peak_db` 로 옮기고 field-voice-07 을 -40 dB 로 둔다. 모델이 낸 무음(-98.9 dB)을 거절하면 있는 시도 반복이 다음 씨앗으로 만든다
  2. 소리 길이가 `aimbase.tts.min-reusable-duration-sec`(기본 0.25초)보다 짧게 끝난 작업은 같은 글을 다시 맡겨도 돌려주지 않고 새로 만든다
- **결정**: 11/08 23:09 사용자 /전승 으로 Aimbase 먼저. 23:12 59 반영까지 자율 진행. 운영은 따로 승인받는다
- **영향 모듈**: tts-sidecar `server.py`, `voices/field-voice-07/voice.json`. platform-core `TtsJobService`, `application.yml`. 창구 모양과 DB 구조 변경 없음
- **영향도**: Low (합격하던 소리는 그대로다. 소비앱은 bp-wms 하나)
- **영향 범위**: CR-166(음성 생성 작업), CR-167(운영 생성기), bp-wms CR-WMS-931
- **영향 설계서**: T1-3 BIZ-134, T1-7, T3-1, T3-2, T3-5 TC-TTS-117, 152 ~ 154, API 가이드 § 27-2, 운용 가이드 § 2-12
- **상태**: 완료 (2026-11-09 10:16 사용자 승인. 59 2026-11-08 23:38, 운영 chaws 2026-11-09 07:36 반영)

### CR-172 | CS 상세 AI 질문 칸 위젯 파일 브라우저 허용
- **대상 기능 ID**: 위젯 교차 출처 허용(CR-058)
- **변경 타입**: 결함 수정
- **원본 요구사항**: [docs/origins/원본_요구사항_CR172_위젯_파일_브라우저_허용_20261108.md](origins/원본_요구사항_CR172_위젯_파일_브라우저_허용_20261108.md)
- **변경 내용**: 교차 출처 허용 경로에 위젯 파일 `/widget/**` 를 더한다. 진입 파일이 실행 중에 읽는 ESM 과 청크가 `widget.allowed-origins` 판정을 받는다. Origin 없는 `<script>` 요청은 그대로 200 이다
- **결정**: 11/08 컨타 3plcore-22478 브리핑. 59 반영은 사용자 23:12 위임으로 컨타 승인. 운영은 따로 승인받는다
- **영향 모듈**: platform-core `CorsConfig`. 창구 모양과 DB 구조 변경 없음
- **영향도**: Low (허용 주소가 아닌 곳의 교차 출처 읽기는 반영 전에도 브라우저가 막았다)
- **영향 범위**: CR-058, CR-WES-367, BO2 CS 상세 AI 질문 칸
- **영향 설계서**: 운용 가이드 § 2-5
- **상태**: 완료 (2026-11-09 07:14 사용자 승인. 59 2026-11-08 23:57, 운영 chaws 2026-11-09 04:28 반영)

### CR-174 | 품고 API 변경 수리 워크플로우와 실행기 권한
- **대상 기능 ID**: PRD-363, PRD-364, PRD-365, PRD-366, PRD-367
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR174_품고_API_변경_수리_워크플로우와_실행기_권한_20261109.md](origins/원본_요구사항_CR174_품고_API_변경_수리_워크플로우와_실행기_권한_20261109.md)
- **변경 내용**: 3PLGW 가 품고 변경을 감지해 부르는 수리 워크플로우 `poomgo-change-repair`(테넌트 `bp_3plgw`)와 전용 CLI 실행기. 계약 판 제안 또는 코드 수정 PR(라벨 `deploy-59`), 3PLGW 제안 제출로 검증, BO2 승인을 승인 API 로 받아 계약 활성화 또는 PR 머지. 엔진에 실행 종료 회신 `_callback`, 승인 시한 감시기, 단계 변수 `{{run.*}}`. 실행기 이미지에 git, gh. GitHub 토큰은 수리 실행기 env 파일에만, 운영 DB 자격 없음
- **결정**: 11/09 컨타 3plcore-58662 브리핑. 사용자 결정 메모 10:15(chaws Aimbase 실행기, GitHub Actions 없음), 10:17(통보 뒤 승인, 운영 반영은 승인 뒤), 10:33(승인은 BO2 앱). 웹훅 입력 형식은 Aimbase 가 정한다(`협업/계약_CR-174_품고_변경_수리_요청_웹훅.md`). 전용 테넌트와 실행기, GitHub 토큰은 [승인요청] 중
- **영향 모듈**: platform-core `workflow`(StepContext, WorkflowEngine, callback, ApprovalTimeoutSweeper), `aimbase-agent` Dockerfile, `docker-compose.prod.yml`, `docker-compose.chaws.yml`, `deploy.sh`, `scripts/chaws-bootstrap.sh`
- **영향도**: Medium (실행 입력 예약 칸과 틀 변수가 늘고, 시한 있는 HUMAN_INPUT 의 뜻이 바뀐다. 기존 워크플로우는 `timeoutMs` 를 쓰지 않아 영향 없음. 테이블 변경 없음)
- **영향 범위**: 3PLcore 「품고 API 변경 자동 대응」, bp-3plgw, bp-infra CR-INFRA-008(deploy-59 라벨)
- **영향 설계서**: T1-1 v7.3, T1-3 v5.6, T1-5 v1.4, T1-6 v2.2, T1-7 v3.12, T3-1 v4.11, T3-2 v7.9, T3-5 v4.5, API 가이드, 운용 가이드(구현 때)
- **상태**: 설계중 (2026-11-09 설계 캐스케이드. 구현, 59, 운영 반영 전)

### CR-176 | 음성 생성기 같은 글 다른 차례 (CR-WMS-942 의 요청)
- **대상 기능 ID**: PRD-354, PRD-355
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR176_음성_생성기_같은_글_다른_차례_20261110.md](origins/원본_요구사항_CR176_음성_생성기_같은_글_다른_차례_20261110.md)
- **변경 내용**:
  1. 맡기기 요청에 차례 `take`(0 이상, 빠지면 0, 상한 `aimbase.tts.max-take` 기본 10)를 받고 응답에 싣는다. 벗어나면 400 `take_out_of_range`
  2. 생성기는 시도 씨앗을 `seed + take * attempts + attempt - 1` 로 옮긴다. 차례 0 은 지금과 같은 소리다
  3. 재사용 열쇠를 음색, 글, 차례로 한다. `tts_jobs.take`(기본 0) 를 더해 쌓인 행은 차례 0 으로 그대로 재사용한다
- **결정**: 11/10 08:17 사용자 /전승 ① 으로 Aimbase 먼저, bp-wms(CR-WMS-942) 다음. 59 반영은 컨타 신호, 운영은 따로 승인받는다
- **영향 모듈**: tts-sidecar `server.py`. platform-core `TtsJobController`, `TtsJobService`, `TtsJobStore`, `TtsJobRepository`, `TtsJobEntity`, `TtsSidecarClient`, `application.yml`, 테넌트 `V78__cr176_tts_jobs_take.sql`
- **영향도**: Low (차례 0 은 소리와 재사용이 그대로다. 소비앱은 bp-wms 하나)
- **영향 범위**: CR-166(음성 생성 작업), CR-167(운영 생성기), CR-171(무음 기준), bp-wms CR-WMS-942
- **영향 설계서**: T1-1 PRD-354, T1-3 BIZ-134, T1-7, T3-1, T3-2, T3-5 TC-TTS-116, 118, 119, 167, API 가이드 § 27-2, 운용 가이드 § 2-12, 계약 CR-166
- **상태**: 완료(2026-11-10 22:24 사용자 승인. 59 2026-11-10 08:53, 운영 chaws 2026-11-10 13:09 반영)
### CR-175 | 채팅 위젯 대화 기본기와 모델 고르기
- **대상 기능 ID**: PRD-368, PRD-369, PRD-370, PRD-371, PRD-372, PRD-373, PRD-374, PRD-375, FE-042, FE-043
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md](origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md)
- **변경 내용**: 채팅 위젯에 최신 채팅 서비스 수준의 대화 기본기를 넣는다. 응답 중지, 다시 생성과 질문 수정(답 번호 turn_id 와 되감기 `rewind_from_seq`), 응답 평가(message_feedback, 관리 화면 목록), 모델 선택(연결 config 허용 모델 `models`)와 깊게 생각하기(요청 `thinking`), 위젯 설정 조회, 후속 질문과 대화 제목(별도 호출, 런타임 설정으로 끔), 첫 화면 추천 질문(붙이는 앱이 줌), 복사, 새 대화, 입력칸 늘어남, 스크롤 고정, 생각과 도구 접기, 시각, 단축키, 크게 보기, 무채색과 선 아이콘, 글자 크기 설정. 근본 수정 둘: 메시지 순번 고유를 지우지 않은 행만 대상으로 바꿔 되감기 뒤 새 메시지가 버려지지 않게 하고, 코드에 박힌 기본 모델을 런타임 설정 `llm.default-model` 로 옮긴다. 설계 상세 [CR-175_채팅_위젯_대화_기본기와_모델_고르기.md](CR-175_채팅_위젯_대화_기본기와_모델_고르기.md)
- **결정**: 11/10 사용자. 무채색으로 간다, 최신 채팅에 있는 기능을 전부 넣는다, 모델 선택 기능, 실화면 목업 승인과 확인("와우. 너무 좋은데요"), 글자 크기는 설정으로, 상담원 연결은 빼고 한 창에서 CR 순서대로 진행("알겠습니다. 진행하세요"). 나머지 기능은 CR-176(지난 대화, 프로젝트, 기억), CR-177(문서 출력과 미리보기), CR-178(위젯 안 승인), CR-179(음성), CR-180(첨부, 수식, 내보내기, 영어 화면)으로 이어 연다
- **영향 모듈**: platform-core `api`(ChatController, ConversationController, 신규 ChatFeedbackController, WidgetSettingsController), `session`(SessionStore, 신규 되감기), `llm`(ConnectionAdapterFactory, AdapterCapability, 어댑터 supportsThinkingOverride, ModelRouter 기본 모델), `repository`(ConversationMessageRepository, 신규 MessageFeedbackRepository), 마이그레이션 테넌트 V77, 마스터 V74, cli-runner(ClaudeCliWorkerPool 모델 바뀜 재기동), frontend(Connections 허용 모델, 신규 ChatFeedback, 왼쪽 메뉴), packages/chat-widget-embed 전부, 정적 위젯 빌드 산출물
- **영향도**: Medium (대화 메시지 고유 제약이 부분 인덱스로 바뀐다. 기존 행은 지운 표시가 없어 그대로 고유. 대화 요청 칸과 done 칸은 추가만이라 기존 소비앱은 영향 없음. 기본 모델은 같은 값으로 옮겨 동작이 바뀌지 않는다)
- **영향 범위**: 백오피스2 CS 문의 상세 「AI 에게 질문」(레포 간 요청: scopes 전달, 추천 질문과 안내, 글자 크기 기본값), 위젯을 붙인 다른 소비앱(옵션 추가만)
- **영향 설계서**: T1-1 v7.5, T1-3 v5.8, T1-7 v3.14, T3-1 v4.13, T3-2 v7.11, T3-3 v3.6, T3-4 v3.5, T3-5 v4.9, T3-12(`/v1/interrupt`, 조각 전달), T1-10 v1.0(신조 화면 이름 18개), API 가이드 v3.30.0(§ 28), 운용 가이드 v3.27.0(§ 2-14), 위젯 붙이기 가이드(embed-chat-widget.md § 3-4, § 3-5, § 5). T1-5, T1-6, T2-1, T2-2 는 확인 결과 영향 없음
- **구현 메모**: 모델 라우터에도 코드에 박힌 기본 모델이 남아 있어 같은 설정으로 옮겼다(시작 값이 같아 동작은 그대로). Claude CLI 연결도 깊게 생각하기를 켜고 끈다. 처음 설계는 CLI 가 생각을 내보내지 않는다는 2026-06 확인(CLI 2.1.109)에 기대 단추를 숨겼으나, 지금 판(2.1.197)은 생각 블록을 내보내고 떠 있는 작업자에 신호 하나로 질문마다 켜고 끌 수 있어 설계를 고쳤다(2026-11-10 승인). 실행기는 생각 설정이 있는 요청만 신호를 보내 워크플로우 동작은 그대로다. CLI 연결의 모델 바꾸기는 실행기 재배포 뒤에 된다. CLI 연결의 후속 질문은 실행기 도구를 끌 수 없어 지침으로만 막는다. 답 버전은 위젯 화면 안에만 두고 서버는 마지막 답만 둔다. 실행기에는 모델이 바뀌면 작업자를 새로 띄우는 비교를 더했다. 새로 뜬 작업자가 앞 대화를 받는 방식은 CR-071 부터 지난 질문을 줄마다 따로 써서, CLI 가 줄마다 답하고 실행기는 첫 답에서 턴을 끝내 가장 오래된 질문의 답이 나갔다. 모델을 바꿀 때마다 생기므로 2026-11-11 개발기 확인에서 드러났고(사용자 승인으로 바로 수정), 지난 질문과 답을 한 덩어리로 묶어 이번 질문 앞에 붙인 한 줄로 바꿨다(TC-CHT-018). 칸 안에 넣는 위젯이 칸 높이를 받지 못해 대화가 길어지면 칸 밖으로 늘어나던 결함(이 CR 전부터 있음)을 같이 고쳤다(2026-11-10 승인). 백오피스 440px 칸에서 대화가 칸 안에서 스크롤되고 입력칸이 보인다. 합동시험(11-12)에서 CLI 연결의 두 결함(CR-071 부터 있음)이 나와 같이 고친다(사용자 승인). 실행기가 CLI 답을 문단이 끝나야 받아 답이 늦게 뜨던 것은 조각 내보내기(`--include-partial-messages`)로, 응답 중지를 눌러도 CLI 가 답을 끝까지 만들어 done 이 15~17초 늦고 다시 생성 단추가 안 뜨던 것은 서버가 실행기에 멈춤(`/v1/interrupt`)을 알리고 실행기가 CLI 에 멈춤 신호를 쓰는 것으로 고친다(TC-CHT-019 ~ 021). 작업자를 끄는 `/v1/cancel` 은 대화 기억이 사라져 쓰지 않는다
- **상태**: 완료 (2026-11-12 19:15 사용자 승인. 구현완료 2026-11-12 사용자 승인. 개발기 59 반영, 영역 09 시험항목 25건의 기대결과 97줄 모두 충족. 운영 chaws 2026-11-12 19:09 반영(운영 가지 `chaws-cr175` f7c02f4, api, CS 실행기, bp_wms 실행기. 3PLGW 실행기는 CR-174 판 유지). 백오피스2 에 로더 주소 판 표시 요청. 경과: 2026-11-10 구현 승인. 서버, 실행기, 관리 화면, 위젯 반영. 빌드, 단위시험, 로컬 화면 확인 20개와 관리 화면 2개 통과. 개발기 api 반영. 같은 날 CLI 깊게 생각하기 보정 승인, 단위시험과 로컬 실행기 실제 CLI 확인(끔, 켬, 지정 없음) 통과. 개발기 실행기와 api 재반영(11-11). 개발기 백오피스2 WES CS 문의에서 깊게 생각하기 켜고 끄기와 허용 모델 4개 고르기 확인, 그때 찾은 모델을 바꾼 뒤 앞 질문에 답하는 결함을 고쳐 실행기 재반영 뒤 확인. 안내서 3종 반영, 시험항목 IT-09-001 ~ 024, bp-wes 와 bp-backoffice2 에 위젯 붙이기 요청서(11-11). 시험준비 1차 자동 판정 충족 29, 미충족 1(후속 질문이 깊게 생각하기 켬으로 8초 한도를 넘겨 칩이 안 뜸), 재료 없음 1(11-11). 후속 질문 호출만 생각을 끄게 고치고 단위시험과 로컬 실제 CLI 확인 통과, 개발기 api 반영 뒤 2차 자동 판정 충족 30, 미충족 0, 재료 없음 1(11-11). 관리 화면 반영 전에 연결 수정 창이 저장하며 실행기 이름(agent_name)을 지우고 기존 실행기 연결의 전용 칸을 숨기던 결함을 고쳐 로컬 확인, 개발기에만 있던 CR-129, CR-130 화면 코드를 커밋으로 옮김, 관리 화면 개발기 반영(11-11). 개발기 WES 음성 받아쓰기 확인, bp-wes 와 bp-backoffice2 요청서에 결과를 더함(11-12). 합동시험 IT-09-001 에서 CLI 연결의 답 조각 지연과 중지 뒤 done 지연을 찾음. 조각 전달을 고쳐 로컬 확인, 개발기 CS 실행기 반영 뒤 답 조각 293개 확인(11-12). 중지 멈춤 신호 수정 승인, 개발기 반영 뒤 IT-09-001 충족(11-12). 합동시험 2차 21항목 중 미충족 넷(CLI 연결의 도구 접은 줄이 안 생김, http 화면 복사 실패와 질문 시각 숨음, 절차서 문구 둘)을 승인받아 고치고 개발기 api 반영 뒤 다시 밟아 21항목 모두 충족(11-12). 위젯 진입 파일이 30일 캐시라 배포한 수정이 사용자에게 늦게 닿는 것을 승인받아 고침, 옛 30일 사본은 로더 주소 판 표시로 건너뛰게 하고 백오피스2 에 요청, 회귀 항목 IT-09-025(11-12))

### CR-177 | 위젯 틀 나누기와 영어 화면
- **대상 기능 ID**: PRD-400, PRD-401, PRD-402
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md](origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md) 2절 25번
- **변경 내용**: CR-178 ~ CR-186 이 같은 위젯을 동시에 고치므로, 위젯 본체를 고치지 않고 기능을 등록하는 자리 16개(+ 메뉴, 더 보기 메뉴, 왼쪽 칸, 옆 창, 입력칸 단추와 모드, 응답 아래 단추, 응답 손질, 산출물 열기, 문구표, 알림, 대화 동작과 지난 대화 열기, 서버 호출 등)를 먼저 만든다. 클립 단추 자리에 + 단추와 「파일 올리기」, 글자 크기는 기능 파일로 옮긴다. 화면 글 전부를 한국어, 영어 문구표로 옮기고 더 보기 「화면 언어」, 붙이는 앱 `locale` 을 둔다. 서버는 위젯 설정 조회에 `locale` 을 받아 아쉬워요 이유 이름을 언어별로 준다. 틀 사용법은 [guides/chat-widget-frame.md](guides/chat-widget-frame.md), 설계 상세 [CR-177_위젯_틀_나누기와_영어_화면.md](CR-177_위젯_틀_나누기와_영어_화면.md)
- **결정**: 실행맵 2번 행(11/13). 다른 건의 기능 자체는 만들지 않고 자리만 둔다. 다른 건의 자리 요청(CR-178, CR-179, CR-180, CR-181, CR-182, CR-183, CR-184, CR-186)은 11/13 전부 받아 틀 사용법 1.3 판에 반영. CR-185 요청(워크플로우 끝남 알림과 실패 이유, 사용자 식별 여부, 승인 허용 옵션)은 11/13 컨타 승인(사용자 06:29 권장안 위임)으로 받아 틀 사용법 1.7 판, 서버 `workflow.done` 에 `error`
- **영향 모듈**: 위젯 `packages/chat-widget-embed`(widget.ts, 신규 frame/, features/, strings.ts, rich-render.ts, chat-client.ts, widget-api.ts, types.ts, web-component.ts), platform-core `session`(ChatWidgetSettingsService), `api`(위젯 설정 조회 인자, WorkflowController 끝난 런 구독), `workflow`(WorkflowEvents, WorkflowEventPublisher, WorkflowRunSubscriberRegistry, WorkflowEngine, ApprovalTimeoutSweeper 끝남 알림 error), 마스터 마이그레이션 V80
- **영향도**: Medium (위젯 화면 구조를 옮기는 일이라 CR-175 기능 회귀 위험. 서버는 인자 하나 추가)
- **영향 범위**: 위젯을 붙인 소비앱(백오피스2 CS 문의 상세). `locale` 을 주지 않으면 지금처럼 한국어. 레포 간 요청 없음
- **영향 설계서**: T1-1 v7.9, T1-3 v5.11, T1-7 v3.18, T1-10 v1.1, T3-1 v4.16, T3-2 v7.14, T3-3 v3.8, T3-4 v3.8, T3-5 v4.12, T3-9(워크플로우 끝남 알림 error). API 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T1-5, T1-6, T2-1, T2-2 영향 없음
- **상태**: 개발기 반영 (2026-11-13 로컬 확인 31항목 통과, dev 5d9f84f, 59 api 배포와 마이그레이션 V80 적용 확인. 운영 반영 전)
### CR-178 | 위젯 지난 대화 목록과 프로젝트 묶기
- **대상 기능 ID**: PRD-420, PRD-421, PRD-422, PRD-423, PRD-424, PRD-425, PRD-426, PRD-427
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR178_위젯_지난_대화_목록과_프로젝트_묶기_20261113.md](origins/원본_요구사항_CR178_위젯_지난_대화_목록과_프로젝트_묶기_20261113.md) (원천은 CR-175 원본 1절 5번, 2절 10번)
- **변경 내용**: 채팅 위젯 왼쪽 칸에 지난 대화 목록(날짜 묶음, 대화 검색)과 이어보기를 넣고, 위젯 사용자가 대화를 프로젝트로 묶게 한다. 프로젝트는 이름, 지시문, 자료를 가지며 지시문은 그 프로젝트 대화의 질문마다 시스템 지시로 붙는다. 위젯용 대화와 프로젝트 API 를 `/api/v1/chat` 아래에 새로 두고(주인만), 관리용 `/api/v1/conversations/**` 는 위젯 토큰을 막는다. 이번 질문 몫의 시스템 메시지에 표시(`turn_scoped`)를 달아 Claude CLI 실행기가 이어 쓰는 질문에서도, 시스템 지시 대체값이 있어도 그 질문 앞에 붙인다
- **결정**: 11/10 사용자 원문 "대화 기능 지난 대화보고. 프로젝트별로 묵기"와 실화면 목업 승인. 11/13 컨타 aimbase-56899 실행맵 3번 행(위젯 코드는 CR-177 뒤). CR-177 회신: 틀 자리 6개 받음(dev 25b69c4). CR-179 회신: 이번 질문 몫 표시 계약 동의, 기억도 같은 표시. 컨타 알림: bp-wes 토큰에 user_ref 가 없어 user_ref 없는 토큰은 대화 목록과 프로젝트를 쓰지 않고, bp-wes 요청서는 CR-179 가 쓴다
- **영향 모듈**: platform-core `api`(ChatController 대화 요청 칸, 신규 ChatHistoryController, ChatProjectController, ConversationController 위젯 토큰 거절, ChatWidgetSettingsService), 신규 `chatproject`(ChatHistoryService, ChatProjectService), `session`(SessionStore 세션 생성 때 프로젝트, 대화 삭제 서비스 공유), `context`(ContextAssemblyEngine 지시문과 이번 질문 몫 표시), `llm`(ClaudeCliRunnerClient 메시지 칸), `storage`, 마이그레이션 테넌트 V81, 마스터 V81. cli-runner `ClaudeCliWorker`, aimbase-agent `RunnerService`. 위젯 `src/features/history.ts`
- **영향도**: Medium (신규 테이블 둘, 세션 칸 하나, API 열둘. 기존 대화 흐름은 `chat_project_id` 가 없으면 그대로. CLI 연결은 두 번째 질문부터 화면 맥락과 검색 자료가 다시 실린다)
- **영향 범위**: 백오피스2 CS 문의 상세 「AI 에게 질문」. 레포 간 요청 bp-wes(위젯 토큰 user_ref, CR-179 가 씀). 관리 화면 바뀜 없음
- **영향 설계서**: T1-1 v7.9, T1-3 v5.11, T1-7 v3.18, T1-10 v1.1, T3-1 v4.16, T3-2 v7.14, T3-3 v3.8, T3-4 v3.8, T3-5 v4.12. API 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T1-5, T1-6, T2-1, T2-2 는 확인 결과 영향 없음(상태 전이, 이벤트, 새 라이브러리, 구현 규약 없음)
- **변경 일자**: 2026-11-13
- **상태**: 설계중

### CR-179 | 위젯 사용자 선호 기억
- **대상 기능 ID**: PRD-440, PRD-441, PRD-442
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md](origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md) 2.1절 26번 「사용자 선호 기억」
- **변경 내용**: 위젯 사용자가 더 보기 「기억과 선호」에서 AI 에게 바라는 것을 직접 쓰고(내 선호), AI 가 질문에서 뽑은 선호와 자기 정보(자동 기억)를 보고 지우고 켜고 끈다. 둘 다 그 사람의 대화마다 시스템 지시 뒤에 넣는다. 마지막에 선택한 모델과 깊게 생각하기를 다음 대화에 이어 쓴다. 위젯 대화에서 돌지 않던 기존 기억 기능(빈 사용자 값, 실시간 경로에 뽑기 없음, 저장 층과 찾는 층 어긋남, 코드에 고정된 뽑기 모델)을 위젯 토큰 user_ref 기준으로 고쳐 쓴다
- **결정**: 11/13 06:29 사용자(컨타 aimbase-56899 전달): 범위 ① 직접 쓰는 선호와 자동 기억 둘 다, 화면 컨셉 1 컨셉만. CR-178 과 계약(11/13): 주인은 같은 user_ref, 넣는 순서는 기억 다음 프로젝트 지시문, Claude CLI 연결은 CR-178 이 만드는 질문마다 붙이는 지시 표시로 넣는다(override 뒤에 붙이는 안은 쓰지 않음). CR-177 회신(11/13): 모델 바꿈 알림, selectModel, setThinking 틀 자리
- **영향 모듈**: platform-core `api`(신규 위젯 기억과 선호 컨트롤러, ChatController 위젯 토큰 여부 칸), `session`(MemoryAutoExtractService, 신규 WidgetPreferenceService), `orchestrator`(OrchestratorEngine 두 경로 넣기와 뽑기 호출, ChatRequest 위젯 대화 칸), `domain`, `repository`(신규 widget_user_preferences 엔티티), 마이그레이션 테넌트 V82, 마스터 V82, 위젯 `src/features/memory.ts`
- **영향도**: Medium (대화마다 시스템 지시가 늘고 응답 뒤 뽑기 호출이 하나 더 돈다. 주인이 없는 대화는 지금과 같다)
- **영향 범위**: 위젯을 붙인 소비앱. 백오피스2 CS 문의 상세는 bp-wes 가 토큰에 user_ref 를 싣기 전까지 메뉴가 보이지 않는다(요청 초안 11/13 컨타 전달, CR-178 대화 목록과 CR-175 평가도 같은 요청에 걸림)
- **영향 설계서**: T1-1 v7.16, T1-3 v5.18, T1-7 v3.25, T1-10 v1.8, T3-1 v4.23, T3-2 v7.21, T3-3 v3.16, T3-4 v3.15, T3-5 v4.19. API 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T1-5, T1-6, T2-1, T2-2 영향 없음(상태 전이, 이벤트, 새 라이브러리, 구현 규약 바뀜 없음)
- **상태**: 진행중 (2026-11-13 설계 캐스케이드, 화면 컨셉과 새 용어 3개 승인)
### CR-180 | 위젯 옆 창 문서 미리보기
- **대상 기능 ID**: PRD-460, PRD-461, PRD-462, PRD-463, PRD-464, PRD-465
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md](origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md) 1절 3, 4, 9번, 2절 18, 27, 28, 33, 35번
- **변경 내용**: AI 가 만든 파일과 답 안 코드를 위젯 옆 창에서 본다. pptx, docx 는 서버가 LibreOffice 로 PDF 를 만들고 PDF 는 쪽 그림으로, xlsx, csv 는 표 데이터로 준다(미리보기 정보, 쪽 그림 API 신규). HTML 파일과 HTML 코드 블록은 격리 틀에서 실행하고, SVG 코드 블록은 답 안에 그림으로, SVG 와 그림 파일은 옆 창에 보인다. 쪽 문서는 한 장씩 넘기고 발표 단추로 전체 화면에 띄운다. 대화 끝 `artifacts[]` 에 `modified_at`, `preview_kind`, 위젯 설정에 `preview_html_script_sources` 를 더한다
- **결정**: 11/10 사용자. html 로도, pptx, pdf 로도 미리보기("출력형태는 html로도 미리보기해주고, 각종 pptx로도해주고 pdf로도해주고"), 최신 GPT, 클로드에 있는 문서 보여주기 기능 전부, html 뷰어. 11/13 사용자. 실행맵을 다시 짜 동시 진행 승인("1")
- **영향 모듈**: platform-core `artifact`(ArtifactService 확장자, 신규 ArtifactPreviewService, 오피스 변환, 표 읽기, ArtifactGcScheduler 캐시 정리), `api`(ArtifactController 미리보기 두 API, ChatController 끝 이벤트 칸, 위젯 설정 칸), `largeinput`(PopplerPdfRenderer 쪽 그림 하나), 마이그레이션 마스터 V83, api Dockerfile(LibreOffice, 한글 글꼴), 위젯 `src/features/preview/`
- **영향도**: Medium (API 추가와 끝 이벤트 칸 추가만이라 기존 소비앱 영향 없음. api 이미지가 LibreOffice 만큼 커진다)
- **영향 범위**: 위젯을 붙인 소비앱(백오피스2 CS 문의 상세 「AI 에게 질문」). 레포 간 요청 없음. 옆 창 자리는 CR-177, 옆 창 문서 고치기는 CR-181 과 맞춤
- **영향 설계서**: T1-1 v7.7, T1-3 v5.9, T1-7 v3.16, T3-1 v4.14, T3-2 v7.12, T3-3 v3.7, T3-4 v3.6, T3-5 v4.10. API 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T1-5, T1-6, T2-1, T2-2 는 확인 결과 영향 없음
- **상태**: 설계중 (2026-11-13 설계 캐스케이드)
### CR-181 | 위젯 옆 창 문서를 대화로 고치기
- **대상 기능 ID**: PRD-480, PRD-481, PRD-482, PRD-483, PRD-484
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR181_위젯_옆_창_문서를_대화로_고치기_20261113.md](origins/원본_요구사항_CR181_위젯_옆_창_문서를_대화로_고치기_20261113.md) (원천은 CR-175 원본 2.2절 32번)
- **변경 내용**: 채팅 위젯 옆 창(CR-180)에 열린 문서를 옆 창 아래 고치기 입력칸에서 보낸 글대로 고치고, 결과를 그 문서의 다음 판으로 남긴다. 대화 요청 `document_edit {target, base_version}`, 고치기 지시 프롬프트 틀 3개(코드 블록, CR-182 원본 있는 파일, 원본 없는 파일), 스트림 이벤트 `document`, 문서와 판 테이블(`chat_documents`, `chat_document_versions`), 파일 판은 파일 저장소에 보관해 작업 폴더 24시간 정리와 상관없이 남김, 세션 문서 목록과 판 본문 API, CR-180 미리보기 API 의 `version` 인자와 `has_source`, 옆 창 판 선택과 고치는 중 덮개, 되감기 때 판 지운 표시. 옆 창에서 선택한 부분만 고치기(`document_edit.selection`, 틀 `widget.document-edit.selection`), 앞 판으로 되돌리기(`POST .../versions/{version}/restore`, 판 행 `made_by = RESTORE`, 되감기로 지우지 않음). 설계 상세 [CR-181_위젯_옆_창_문서를_대화로_고치기.md](CR-181_위젯_옆_창_문서를_대화로_고치기.md)
- **결정**: 11/13 컨타 aimbase-56899 브리핑(실행맵 6번 행, CR-180 뒤 위젯 코드). CR-180 회신: 문서 행과 판은 CR-181 이 만들고 옆 창 대상은 (세션, 파일 이름), (답 번호, 블록 순번)으로 가리킨다. CR-182 회신: 파일은 서버 도구 `create_file` 로 만들고 원본은 `out/.source/<이름>.json`. 11/13 06:29 사용자 승인(컨타 전달): 화면 컨셉은 목업 없이 컨셉만, 추가 범위는 선택한 부분 고치기와 앞 판으로 되돌리기만(바뀐 곳 표시, 직접 고치기는 넣지 않음). 화면 컨셉(T3-3)은 11/13 승인(컨타 전달). CR-180 이 선택한 글 알림 `onPreviewSelection` 을 받아들임(CR-180 설계서 4.5 8번)
- **영향 모듈**: platform-core `api`(ChatController, 신규 ChatDocumentController, CR-180 미리보기 컨트롤러), 신규 `document`(ChatDocumentService, DocumentEditService), `session`(SessionStore 되감기, ChatWidgetSettingsService), `storage`, 위젯 `src/features/`
- **영향도**: Medium (신규 테이블 둘과 API 셋, 대화 요청 칸 하나. 기존 대화 흐름은 `document_edit` 가 없으면 그대로)
- **영향 범위**: 백오피스2 CS 문의 상세 「AI 에게 질문」(레포 간 요청 없음)
- **영향 설계서**: T1-1 v7.13, T1-3 v5.15, T1-7 v3.22, T1-10 v1.5(새 이름 6개), T3-1 v4.20, T3-2 v7.18, T3-3 v3.13(화면 컨셉), T3-4 v3.12, T3-5 v4.16. T1-5, T1-6, T2-1, T2-2 는 확인 결과 영향 없음. API 가이드는 구현 때 고친다
- **변경 일자**: 2026-11-13
- **상태**: 구현중

### CR-186 | 위젯 답 읽어주기와 실시간 음성
- **대상 기능 ID**: PRD-580, PRD-581, PRD-582
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md](origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md) 2절 22번(답변 읽어주기), 23번(실시간 음성 대화)
- **변경 내용**: 채팅 위젯 응답 아래에 「읽어 주기」를 둔다. 응답 마크다운에서 읽을 글을 만들어 문장 조각으로 나누고 `POST /api/v1/chat/tts` 로 조각마다 받아 차례로 재생한다. 위젯 읽기는 맥 음성 엔진을 20초까지만 기다리고 넘으면 OpenAI 로 보낸다. 입력칸에 「음성 대화」를 둔다. 입장권(`POST /api/v1/chat/voice/tickets`, 한 번만 쓰고 30초)으로 웹소켓 `/api/v1/chat/voice/stream` 을 열면 api 가 받아쓰기 서버 `/stream` 에 중계하고, 말이 끝나면 받아쓴 글을 질문으로 보내 답을 읽은 뒤 다시 듣는다. 읽는 동안에는 마이크 소리를 보내지 않고 「말 끊기」로 끼어든다. 위젯 설정 조회에 음성 칸, 위젯 토큰 범위 `chat:tts`, `chat:voice`, 런타임 설정 14개(마스터 V89)를 더한다. 새 테이블은 없다. 보류했던 CR-063(실시간 받아쓰기 위젯), CR-064(읽어 주기 위젯)를 이 건으로 다시 연다. 설계 상세 [CR-186_위젯_답_읽어주기와_실시간_음성.md](CR-186_위젯_답_읽어주기와_실시간_음성.md)
- **결정**: 11/10 사용자 원본 목록 2절 22, 23번. 화면 컨셉과 새 화면 이름 10개(T1-10)는 승인 대기
- **영향 모듈**: platform-core `api`(신규 위젯 읽기와 입장권 API, ChatWidgetSettingsService), `speech`(TtsServiceRouter, LocalTtsService 에 위젯 경로 시한), 신규 음성 중계(입장권 Redis, 웹소켓 처리기, 받아쓰기 서버 연결), `config`(SecurityConfig, 웹소켓 등록), 마이그레이션 마스터 V89, packages/chat-widget-embed `src/features`(read-aloud, voice-chat, speech-text), 정적 위젯 빌드 산출물, 59와 운영 nginx 의 음성 중계 자리
- **영향도**: Medium (API 와 웹소켓, 위젯 설정 칸은 추가만이라 기존 소비앱은 영향 없음. 기존 `/speech/tts` 는 연결 시한 그대로. 맥 받아쓰기 서버와 음성 엔진의 부하가 는다)
- **영향 범위**: 위젯을 붙인 소비앱(토큰 범위에 `chat:tts`, `chat:voice` 를 실어야 단추가 보인다. bp-wes, 백오피스2 에 레포 간 요청)
- **영향 설계서**: T1-1 v7.10, T1-3 v5.12, T1-7 v3.19, T1-10 v1.2(새 이름 10개), T2-1 v2.10(12절 음성 중계), T3-1 v4.17, T3-2 v7.15, T3-3 v3.9, T3-4 v3.9, T3-5 v4.13. API 가이드, 운용 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T1-5, T1-6, T2-2 는 확인 결과 영향 없음
- **상태**: 설계중 (2026-11-13 설계 캐스케이드)

### CR-183 | 위젯 데이터 첨부 계산 그래프 수식
- **대상 기능 ID**: PRD-520, PRD-521, PRD-522, PRD-523, PRD-524, PRD-525
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR183_위젯_데이터_첨부_계산_그래프_수식_20261113.md](origins/원본_요구사항_CR183_위젯_데이터_첨부_계산_그래프_수식_20261113.md) (원천은 CR-175 원본 2절 14, 17, 31, 37번과 실화면 목업의 + 메뉴)
- **변경 내용**: 위젯 첨부를 엑셀(xlsx, xls), CSV, TSV, 워드(docx), 텍스트(txt, md)로 넓힌다. 워드와 텍스트는 본문 글로, 데이터 파일은 표 요약으로 모델에 보내고, 모델은 서버 도구 `data_query`(메모리 DB H2, 조회 전용 계정)로 계산해 표와 막대, 선 그래프로 답한다. 위젯은 응답 안 chart 코드 블록을 그래프로, 수식을 KaTeX 로 그린다. + 메뉴 「이 화면 캡처」. 위젯이 대화 요청 `render_features` 로 그릴 수 있는 형식을 알리면 서버가 테넌트 프롬프트 틀 `widget.render.<형식>` 을 시스템 안내에 붙인다. 실행기 NATIVE 연결에는 신규 MCP 통로 `/mcp-data`
- **결정**: 11/13 사용자가 실행맵을 다시 짜 8번 행으로 나눔. 컨타 aimbase-56899 번호 대역 PRD-520 ~ 539, BIZ-220 ~ 229, TC-CHT-090 ~ 099, 시험 영역 16, 마이그레이션 V86. CR-177 회신으로 틀 자리 `renderFeatures`, `addMarkdownExtension` 확보(dev 51bcdd5). 계산 엔진은 H2(DuckDB, 파이썬 실행과 비교, T2-1 13). 화면 컨셉은 승인 대기
- **영향 모듈**: platform-core `attachment`(종류 판정과 열어 보기, 신규 표 읽기와 데이터 요약), `api`(ChatController document 블록과 `render_features`, 첨부 오류 처리기, 위젯 설정 `attachments`), `tool`(신규 DataQueryTool), `mcp/server`(신규 `/mcp-data`, 세션 머리글), `llm/adapter`(실행기 MCP 통로와 허용 도구), cli-runner(MCP 항목 세션 머리글), 위젯 `packages/chat-widget-embed`(첨부 종류, `src/features/` 그래프, 수식, 화면 캡처), 마이그레이션 마스터 V86, 테넌트 V86
- **영향도**: Medium (새 종류와 `render_features` 가 없으면 기존 첨부와 대화 흐름은 그대로. api 에 H2 의존성 하나)
- **영향 범위**: 위젯을 붙인 소비앱(백오피스2 CS 문의 상세 「AI 에게 질문」). 레포 간 요청 없음(화면 캡처 권한 정책은 로컬 확인 뒤 판단). 워크플로우 LLM_CALL 첨부는 지금 그대로
- **영향 설계서**: T1-1 v7.11, T1-3 v5.13, T1-7 v3.20, T1-10 v1.3, T2-1 v2.11, T3-1 v4.18, T3-2 v7.16, T3-3 v3.10, T3-4 v3.10, T3-5 v4.14. API 가이드, 위젯 붙이기 가이드, 틀 사용법은 구현 때 고친다. T1-5, T1-6, T2-2, T3-13 은 확인 결과 영향 없음
- **상태**: 개발기 반영(운영 반영 전) (2026-11-13 59 반영 dev ad4d754, 위젯 6068232. 11/13 CLI 연결, 11/14 API 시험 연결로 실모델 확인 끝)
### CR-184 | 위젯 이미지 생성
- **대상 기능 ID**: PRD-540, PRD-541, PRD-542, PRD-543, PRD-544, FE-120
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR184_위젯_이미지_생성_20261113.md](origins/원본_요구사항_CR184_위젯_이미지_생성_20261113.md) (원천은 CR-175 원본 2절 34번과 실화면 목업의 + 메뉴 「그림 만들기」)
- **변경 내용**: 위젯 + 메뉴 「그림 만들기」 로 입력칸 모드를 걸면 대화 요청에 `image` 칸이 실리고, 서버는 모델 대신 대화 연결 config `image_connection_id` 가 가리키는 테넌트 OpenAI 연결(`image_model`, `image_quality`)로 그림 한 장을 만든다. 그림은 `StorageService` 와 신규 테넌트 테이블 `chat_generated_images` 에 두고, 대화 기록에는 질문과 그림 참조 답 `![설명](aimbase-image:<id>)` 을 한 묶음으로 남겨 다시 생성, 질문 수정, 평가, 지난 대화가 그대로 돈다. 같은 대화 그림과 붙인 그림을 바탕으로 고치기, 신규 그림 받기 API(대화 주인만), 위젯 설정 `image_generation`, 연결 편집의 그림 모델, 그림 품질, 그림 연결 칸
- **결정**: 11/13 사용자가 실행맵을 다시 짜 9번 행으로 나눔. 컨타 aimbase-56899 번호 대역 PRD-540 ~ 559, BIZ-230 ~ 239, FE-120 ~ 129, TC-CHT-100 ~ 109, 시험 영역 17, 마이그레이션 V87. CR-177 회신으로 틀 자리 입력칸 모드, 응답 덧붙임 값(dev 51bcdd5), 오류 문구 등록, 스트림 중간 오류, 위젯 설정 읽기(dev 955905b) 확보. 11/13 06:29 사용자 승인(컨타 위임): 화면 컨셉 1 컨셉만, 그림 공급처 ① 테넌트 OpenAI 연결, 새 이름 5개(그림 만들기, 그림 고치기, 그림 연결, 그림 모델, 그림 품질)
- **영향 모듈**: platform-core `api`(ChatController `image` 분기와 스트림 이벤트, 신규 그림 받기, 위젯 설정 칸), `domain`, `repository`(신규 ChatGeneratedImage), 신규 그림 만들기 서비스와 OpenAI 그림 호출(JDK HttpClient, 공급처 주소 앱 설정), `session`(되감기와 대화 지우기 때 그림 지운 표시), 관리 화면 `Connections.tsx`, 위젯 `packages/chat-widget-embed` `src/features/image-gen.ts`, 마이그레이션 마스터 V87, 테넌트 V87
- **영향도**: Medium (`image` 칸이 없으면 대화 흐름은 그대로. 새 라이브러리 없음)
- **영향 범위**: 위젯을 붙인 소비앱(백오피스2 CS 문의 상세 「AI 에게 질문」). 레포 간 요청 없음. 그림 연결을 설정한 대화 연결에서만 메뉴가 보인다. Claude CLI 실행기는 그림 답을 대화 맥락으로 받지 않는다(CR 문서 1.2)
- **영향 설계서**: T1-1 v7.12, T1-3 v5.14, T1-7 v3.21, T1-10 v1.4, T3-1 v4.19, T3-2 v7.17, T3-3 v3.12, T3-4 v3.11, T3-5 v4.15. API 가이드, 운용 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T1-5, T1-6, T2-1, T2-2 는 확인 결과 영향 없음
- **상태**: 개발기 반영(운영 반영 전) (2026-11-13 설계 캐스케이드. 같은 날 개발기 59 반영과 확인 끝, 운영 반영 대기. 연결 목록 20개 잘림은 후속 CR)
### CR-185 | 위젯 안 승인과 거절
- **대상 기능 ID**: PRD-560, PRD-561, PRD-562, PRD-563, FE-130
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR185_위젯_안_승인과_거절_20261113.md](origins/원본_요구사항_CR185_위젯_안_승인과_거절_20261113.md) (원천은 CR-175 원본 2.1절 13번)
- **변경 내용**: 대화 중 AI 가 승인이 필요한 도구(관리자가 정책 「도구 실행 전 승인」으로 선택한 도구)를 부르면 응답을 멈추고 위젯에 승인 요청 카드를 띄운다. 승인하면 실행하고 응답을 잇고, 거절과 시간 지남은 AI 에게 알려 다른 길로 답하게 한다. 서버 도구 실행 공통 지점(ToolRegistry)과 Claude CLI 가 서버 MCP 로 부르는 도구(ServerMcpToolDispatcher) 두 곳에 같은 관문을 둔다. 워크플로우 사람 확인 단계도 같은 카드로 위젯 안에서 정한다. 워크플로우 승인 API 의 권한 구멍(위젯 토큰이면 누구든 정함, 결정한 사람 기록 없음, 동시 결정 통과)을 막는다
- **결정**: 11/13 06:29 사용자 범위 ①(대화 중 승인과 워크플로우 승인을 같은 카드로), 규모 대. 화면 컨셉은 컨셉만, 컨셉과 새 이름 4개 승인. 컨타 aimbase-56899 번호 대역 PRD-560 ~ 579, BIZ-240 ~ 249, FE-130 ~ 139, TC-CHT-110 ~ 119, 시험 영역 18, 마이그레이션 V88. CR-177 회신으로 틀 자리 `streamEvent` 의 mount, `workflowApproval` 확보(dev 37736a6). 실행기 세션 머리글은 CR-183 의 `X-Aimbase-Session-Id` 를 같이 쓴다
- **영향 모듈**: platform-core `policy`(PolicyEngine 도구 평가), `tool`(ToolRegistry 관문, ToolCallHandler 승인 도구 차례 실행), `orchestrator`(대화 턴 등록부, 스트림 이벤트), `mcp/server`(ServerMcpToolDispatcher 관문), `api`(ChatController 결정 API, WorkflowController, AdminController, PolicyController, AgentIdRequestFilter 세션 머리글), `workflow/approval`(승인 결정, ApprovalTimeoutSweeper), cli-runner(MCP 항목 세션 머리글), 관리 FE Policies, 위젯 `packages/chat-widget-embed`(`src/features/approval.ts`), 마이그레이션 테넌트 V88, 마스터 V88
- **영향도**: High (대화를 멈췄다 잇는 흐름이 API, CLI 연결 양쪽에 든다. 정책이 없는 테넌트와 대상 밖 도구는 지금 그대로)
- **영향 범위**: 위젯을 붙인 소비앱(백오피스2 CS 문의 상세 「AI 에게 질문」). 워크플로우 승인 API 를 위젯 토큰으로 부르려면 `workflow:approve` 권한이 있어야 한다(로그인 토큰, 소비앱 키는 그대로). 레포 간 요청 없음
- **영향 설계서**: T1-1 v7.14, T1-3 v5.16, T1-5 v1.5, T1-6 v2.3, T1-7 v3.23, T1-10 v1.6, T3-1 v4.21, T3-2 v7.19, T3-3 v3.14, T3-4 v3.13, T3-5 v4.17. API 가이드, 운용 가이드, 위젯 붙이기 가이드는 구현 때 고친다. T2-1, T2-2 는 확인 결과 영향 없음(새 라이브러리, 인프라, 구현 규약 없음)
- **설계보정**: 11/13 구현 중 관문을 ToolCallHandler 에 두면 원격 트리거 도구, 워크플로우 도구 단계, 예약 실행, 관리 화면 도구 실행이 정책과 상관없이 묻지 않고 실행되어 BIZ-241 과 어긋나는 것을 찾았다([기록/CR-185_승인문_빠진_실행길.md](기록/CR-185_승인문_빠진_실행길.md)). 컨타 승인(사용자 06:29 권장안 위임)으로 관문을 ToolRegistry 공통 지점으로 옮기고 CR-185 문서 3.2 표, T1-3 BIZ-241 문구를 고쳤다. 테넌트가 없는 실행은 정책을 보지 않는다(정책은 테넌트 DB 에만 있다). 반영 전에 세어 보니 개발기 59, 운영 chaws, wjbid 모두 도구 대상 정책 0, 켜진 승인 정책 0, 예약 0 이라 지금 도는 워크플로우와 예약 가운데 막히는 것은 없다(같은 기록 파일)
- **상태**: 개발기 반영(운영 반영 전) (2026-11-14. 59 반영 151df4db, 정책 창 보정 f05a50f9, 승인 대기 뒤 연 위젯 카드 31ced554. CLI 연결과 API 연결(bp_wes 시험 연결) 모두 승인, 거절, 중지, 시간 지남 확인. 워크플로우 승인 카드와 승인 대기 뒤 연 위젯도 59 에서 확인. 서버 도구 통로 테넌트 결함은 별건 CR)

### CR-182 | 위젯 파일 만들기 저장 내보내기 공유 링크
- **대상 기능 ID**: PRD-500, PRD-501, PRD-502, PRD-503, PRD-504
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md](origins/원본_요구사항_CR175_채팅_위젯_대화_기본기와_모델_고르기_20261110.md) 2절의 29, 30, 19, 36번
- **변경 내용**: 어떤 연결이든 대화로 파일을 만들게 서버 도구 `create_file` 을 둔다(API 연결은 도구 루프, CLI 연결은 CR-183 계산 도구 통로 `/mcp-data` 에 함께 실어 같은 도구를 부르고 api 쪽 작업장 `out/` 에 쓴다. 입력은 `out/.source/` 에 남겨 CR-181 이 고친 판을 다시 만든다). 응답 하나를 PDF, 워드로 저장하고 대화 전체를 PDF, 워드, 마크다운으로 내보낸다(서버에 남기지 않고 그때 만들어 내려준다). 대화나 만든 파일을 그 순간 사본으로 떠 공유 링크를 만들고, 기한과 링크 끊기를 둔다. 받는 사람은 로그인 없이 공개 주소 `/share/{tenant_id}/{token}` 으로 읽기 전용 화면을 본다. 근본 수정 둘: CLI 실행기에서 만든 파일이 api 작업장에 닿지 않아 위젯에 안 보이던 것을 서버 도구로 모으고, 산출물 목록과 다운로드에 주인 확인이 없던 것을 막는다. 설계 상세 [CR-182_위젯_파일_만들기_저장_내보내기_공유_링크.md](CR-182_위젯_파일_만들기_저장_내보내기_공유_링크.md)
- **결정**: 11/13 컨타 실행맵 재편. 원본 19번(대화 내보내기와 공유)을 CR-180 에서 이 건으로 옮겼다. 산출물 칩 단추 자리는 CR-177 틀이 `addArtifactAction` 으로 열었다(틀 가이드 1.1 의 3절). 11/13 개발기 59 확인에서 CLI 내장 도구 방식이 서버 도구 통로가 없어 파일을 못 만드는 것을 찾았고, 컨타 승인(①, 사용자 위임)으로 계산 도구 통로에 함께 싣는다(실행기 요청 `channel_tools`, 머리글 `X-Aimbase-Channel-Tools`, 설계 보정 T1-1 v7.17, T1-3 v5.19, T1-7 v3.26, T3-2 v7.23, T3-5 v4.20)
- **영향 모듈**: platform-core `tool`(신규 CreateFileTool), `document`(신규 DocumentRenderer), `api`(ChatController 요청 칸 file_create, 신규 ChatExportController, ChatShareController, ShareViewController, WidgetSettingsController 칸 추가, ArtifactController 주인 확인), `orchestrator`(작업장 배정을 모든 연결로), `mcp`(ServerMcpToolDispatcher, McpExposurePolicy, ServerMcpConfig `/mcp-data`), cli-runner(ClaudeCliWorker, ClaudeCliWorkerPool 통로 도구), aimbase-agent(RunnerChatRequest `channel_tools`), `artifact`(지움 주기와 공유 사본 분리), `repository`(신규 ChatShareRepository), 마이그레이션 테넌트 V85, 마스터 V85, api 이미지 한글 글꼴, packages/chat-widget-embed(features 셋), 운영 nginx `/share/`
- **영향도**: Medium (새 공개 경로가 생긴다. 실패는 모두 같은 404, 샌드박스 CSP, 열기 횟수 제한. 대화 요청 칸과 위젯 설정 칸은 추가만이라 기존 소비앱은 영향 없음. 산출물 주인 확인은 남의 대화 파일을 받던 경로만 막는다)
- **영향 범위**: 위젯을 붙인 소비앱(옵션 추가만), 백오피스2 CS 문의 상세 「AI 에게 질문」(공유 링크 노출 여부를 앱이 정한다)
- **영향 설계서**: T1-1 v7.15, T1-3 v5.17(BIZ-210~213), T1-7 v3.24, T1-10 v1.7(신조 이름 7개, 2026-11-13 승인), T2-1 v2.12(commonmark-java, openhtmltopdf, 한글 글꼴), T3-1 v4.22, T3-2 v7.20, T3-3 v3.15, T3-4 v3.14, T3-5 v4.18(TC-CHT-080~089). T1-5, T1-6, T2-2 는 확인 결과 영향 없음
- **상태**: 설계중

### CR-191 | 테넌트 분당 요청 한도가 플랜과 이어지지 않는 결함
- **대상 기능 ID**: PRD-080, PRD-087, PRD-376(신규), BIZ-153(신규)
- **변경 타입**: 결함 수정(테넌트 생성, 구독 변경) + 신규(플랜 목록 API, 운영 설정 「플랜」 묶음)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR191_테넌트_분당_요청_한도_플랜_연결_20261114.md](origins/원본_요구사항_CR191_테넌트_분당_요청_한도_플랜_연결_20261114.md)
- **변경 내용**:
  1. 플랜 목록, 처음 플랜, 플랜별 분당 요청 한도를 운영 설정(`plan.codes`, `plan.default`, `plan.<플랜>.api-rpm-limit`)에 둔다. 처음 값은 V12 의 60, 300, 1000, 0
  2. 테넌트 생성은 그 플랜의 한도를 넣고, 목록에 없는 플랜은 DB 를 만들기 전에 400 으로 거절한다
  3. 구독 변경으로 다른 플랜으로 바꾸면 한도도 그 플랜의 값으로 바꾼다. 같은 플랜이면 그대로, 한도를 같이 보내면 그 값이다
  4. 플랜 이름을 free, starter, pro, enterprise 로 맞춘다. 화면의 standard 를 없애고 플랜 목록 API 로 선택지를 채운다. 저장된 standard 행은 starter 로 옮기고 한도는 그대로 둔다
  5. 구독 행이 없는 테넌트는 코드의 60 대신 처음 플랜의 한도로 센다
  6. 운영 설정 화면에 「플랜」 카드와 저장 실패 표시를 더한다
- **결정**: 11/14 11:54 사용자 결정 1, 2 모두 ①(CR 문서 4절, 컨타 전달). 기존 테넌트 값 수정과 배포는 따로 승인받는다
- **영향 모듈**: platform-core `TenantOnboardingService`, `PlatformController`, `RateLimitFilter`, `PlatformSettingsService`, `PlatformSettingsController`, 새 `SubscriptionPlanService`, master V94. frontend `Tenants`, `Subscriptions`, `PlatformSettings`, `types/tenant`
- **영향도**: Medium (새로 만들거나 플랜을 바꾸는 테넌트의 한도가 바뀐다. 기존 테넌트의 한도는 그대로이고, 59 `flowguard_dev` 의 플랜 이름 하나가 starter 로 바뀐다)
- **영향 범위**: CR-013(테넌트 분당 요청 한도), CR-167(운영 chaws 한도 직접 수정), CR-168(연결 신호 전용 칸), CR-169(구독 변경 API 의 한도)
- **영향 설계서**: T1-1 v7.18(PRD-080, PRD-087, PRD-376), T1-3 v5.20(BIZ-153), T1-7 v3.27(CR-191 묶음), T3-1 v4.24(subscriptions, global_config `plan.*`), T3-2 v7.25(테넌트 생성, 구독 수정, 플랜 목록 응답, 설정 저장 검사), T3-3 v3.18(Tenants, Subscriptions, PlatformSettings), T3-4 v3.16(플랜), T3-5 v4.21(TC-PLAN-001 ~ 012), 운용 가이드 v3.38.0 § 2-2, 시험항목 IT-01-031 ~ 039
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), API 가이드(소비앱이 부르지 않는 플랫폼 관리 API), T1-10(화면에 이미 있는 「플랜」 말만 쓴다)
- **상태**: 완료 (2026-11-14). 59 12:44, 운영 chaws 13:01 반영, 59 기존 값 수정 21:47

### CR-193 | 검사 반복에 코드 대조 결과를 더하는 기능
- **대상 기능 ID**: PRD-377(신규), BIZ-195(신규), PRD-314(EVALUATOR_LOOP, CR-055)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR193_검사_반복_코드_대조_20261115.md](origins/원본_요구사항_CR193_검사_반복_코드_대조_20261115.md)
- **변경 내용**:
  1. 검사 반복 config 에 선택 묶음 `code_check {skill, version, script, timeout_seconds, input}` 을 둔다. 없으면 지금과 같다
  2. 회차마다 작성 뒤, 검사 LLM 앞에 스킬 스크립트를 실행 컨테이너에서 돌린다. 입력은 작업장의 JSON 파일 경로 하나, 출력은 stdout JSON `{passed, feedback, issues}`
  3. 코드 대조와 통과 기준을 모두 통과해야 회차 통과다. 다음 작성 지적은 코드 지적 다음에 검사 지적을 잇는다. 위반을 찾아도 검사 LLM 은 돈다
  4. 스크립트 실패, 시간 초과, 규약 밖 출력은 그 회차 미통과로 기록하고 다음 회차로 간다. 설정 오류는 첫 작성 전에 단계 실패다
  5. 회차 기록 `iterations[].code_check` 와 실행 상세 반복 이력 표시, 편집 속성 패널 「코드 대조」 칸
  6. 스킬 스크립트 실행(묶음 풀기, 경로 확인, 시간 한도, 실행 컨테이너 호출)을 `SkillScriptRunner` 로 나눠 `skill_run` 과 같이 쓴다
  7. 편집 속성 패널이 숫자 칸과 원래 숫자, 참거짓이던 값을 글로 저장하던 결함을 고친다(CR-055 부터 검사 반복은 편집 화면 저장이 400. 로컬 확인 중 발견)
- **결정**: 11/15 09:08 사용자 결정 1, 2 모두 ①(CR 문서 4절, 컨타 전달). 19:29 결정 3 ①(편집기 숫자 칸 결함을 같이 고친다)
- **영향 모듈**: platform-core `EvaluatorLoopStepExecutor`, `WorkflowValidator`, `SkillRunTool`, 새 `CodeCheckRunner`, 새 `SkillScriptRunner`. frontend `ConfigPanel`, `WorkflowDetail`
- **영향도**: Medium (`code_check` 를 둔 검사 반복만 바뀐다. 다른 워크플로우의 동작과 결과는 같다)
- **영향 범위**: CR-055(검사 반복), CR-147(스킬 묶음, skill_run, 실행 컨테이너). 요청 쪽 Lexflow `lexflow-draft`(Lexflow CR-003, 반영은 요청 쪽)
- **영향 설계서**: T1-1 v7.19(PRD-377), T1-3 v5.21(BIZ-195), T1-7 v3.28(CR-193 묶음), T3-7 v1.1(16절), T3-5 v4.22(TC-ECK-001 ~ 015), 운용 가이드 v3.39.0
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), T3-1(테이블 변경 없음, step_results JSONB 안 칸만), T3-2, API 가이드(엔드포인트 변경 없음. 워크플로우 정의 JSONB 칸은 운용 가이드에 적는다), T3-3, T3-4(새 화면 없음, 기존 패널의 칸과 표시만), T1-10(화면 말 「코드 대조」는 이번에 새로 쓴다)
- **상태**: 59 반영 완료 (2026-11-15 19:39, ae115786). 로컬 확인 IT-23-001 ~ 007, 59 확인은 CR 문서 9절

### CR-194 | 대화창 화면별 지난 대화 불러오기
- **대상 기능 ID**: PRD-630 부터 PRD-638(신규), BIZ-275 부터 BIZ-281(신규), BIZ-170(함께 보는 대화 예외 한 줄), PRD-420, PRD-421(CR-178)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR194_대화창_화면별_지난_대화_불러오기_20261115.md](origins/원본_요구사항_CR194_대화창_화면별_지난_대화_불러오기_20261115.md)
- **변경 내용**:
  1. 위젯 속성 `screen-key` 로 받은 화면 키를 대화에 남기고, 대화 목록을 그 화면의 내 대화로 거른다
  2. 위젯 토큰에 실린 함께 보기 키의 대화 하나를 그 키를 받은 사람 모두가 읽고 이어 묻는다(`POST /api/v1/chat/sessions/shared`)
  3. 질문마다 묻는 사람(user_ref, 이름)을 남기고 함께 보는 대화에서 질문 위에 보인다
  4. 위젯 속성 `history-list="off"` 로 왼쪽 대화 목록을 끈다(사용자 의견 11/15 20:57)
  5. 붙은 뒤 속성이 바뀌면 반영한다. `screen-key` 가 바뀌면 토큰을 다시 받고 그 화면의 대화로 바꾼다
  6. 대화 번호를 받는 위젯 창구의 접근 확인을 한 곳으로 모은다. 대화 요청이 주인을 보지 않던 구멍을 막는다(근본 수정)
  7. 위젯 토큰 발급에 `user_name`, `share_key` 를 받고 모르는 칸은 무시한다
  8. 위젯 속성 `connection-group-id` 로 계정 묶음을 받아 대화, 위젯 설정 조회, 다음 질문 제안을 그 묶음으로 보낸다. 한 계정의 사용 한도가 차면 다음 계정이 답한다. 일반 화면 실행기 연결을 계정마다 두고 묶는다
  9. 붙이는 앱이 연결 속성을 하나씩 바꿀 때 늦게 온 앞 설정이 지금 연결 설정을 덮지 않게 하고(WES CS 400), 건 창(모달) 위에서도 위젯이 눌리고 복사되게 한다(BO2 질의). 화면 키 없는 화면에서 대화 번호를 주지 않으면 지난 대화를 묻지 않는다
- **결정**: 11/15 20:30 부터 20:37 사용자 결정(대화는 화면에 붙는다, 건 화면은 함께 보기, 메뉴 화면은 사람마다, AI 는 조회만). 20:57 대화 목록은 위젯 옵션. 21:02 화면 컨셉 ① 컨셉과 실화면 목업. 21:29 화면(메뉴 화면은 대화 목록을 대화창 왼쪽에 붙인다)과 문구 2개 승인, 서버 구현 착수 승인. 11/16 01:54 사용자 지적(일반 화면 연결이 계정 하나라 한도가 차면 끊긴다), 01:57 위젯 계정 묶음 승인
- **영향 모듈**: platform-core `WidgetTokenController`, `JwtProvider`, `JwtAuthenticationFilter`, `ChatOwner`, `ChatSessionOwnership`, `ChatController`, `ChatHistoryController`, `ChatHistoryService`, `ChatWidgetSettingsService`, `SessionStore`, `ConnectionGroupSelector`, `FollowUpService`, `ConnectionAdapterFactory`. 위젯 `web-component.ts`, `features/history/`, `chat-client.ts`, `widget-api.ts`. 운영 스크립트 `chaws-bootstrap.sh`, `deploy.sh`
- **영향도**: High (위젯 대화 접근 확인이 모든 대화 창구에 걸린다. 속성을 주지 않는 기존 소비앱은 지금과 같다)
- **영향 범위**: CR-178(지난 대화), CR-175(답 평가), CR-182(내보내기, 공유 링크). 요청 쪽 bp-wes CR-WES-372(계약 주인), bp-backoffice2 CR-1000
- **영향 설계서**: T1-1 v7.21(PRD-630 부터 638), T1-3 v5.23(BIZ-275 부터 281), T1-7 v3.30(CR-194 묶음), T1-10 v1.9(용어 4개, 함께 보는 대화 승인), T3-1 v4.25, T3-2 v7.27, T3-3 v3.19, T3-4 v3.18, T3-5 v4.25(TC-CHT-145 부터 155), API 가이드 v3.43.1(§ 17-2, § 28-2, § 28-4, § 38), 위젯 통합 가이드(속성 셋), 운용 가이드 v3.43.0(§ 2-10)
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음)
- **상태**: 설계 완료, 구현중

### CR-195 | 실행기 CLI 판 고정과 대화창 모델 넷
- **대상 기능 ID**: PRD-630 부터 PRD-638(CR-194 일반 화면 대화창), CR-175 생각 칸
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR195_실행기_CLI_판_고정_20261116.md](origins/원본_요구사항_CR195_실행기_CLI_판_고정_20261116.md)
- **변경 내용**:
  1. 실행기 이미지와 api 이미지의 CLI 판을 2.1.325 로 고정한다. 2.1.197 은 Opus 5.5, Fable 5.2 를 거절하고 5.5 모델의 생각 끄기를 400 으로 받는다
  2. 실행기가 CLI 를 `--thinking-display summarized` 로 기동한다. 2.1.325 는 이것이 없으면 생각 내용을 빈 글로 보낸다
  3. 일반 화면 실행기 연결의 모델을 넷(Opus 5.5, Fable 5.2, Sonnet 5.5, Haiku 5.5)으로, 기본을 Opus 5.5 로 한다
  4. 기동 스크립트 연결 단계가 이미 있는 연결의 기본 모델과 모델 목록을 맞춘다
- **결정**: 11/16 01:37 사용자 모델 넷 승인, 01:50 CLI 판 올리기 ①(로컬에서 생각 표시, 도구, 멈춤 확인 뒤 59 실행기 전체 다시 빌드). 운영 반영은 컨타 신호로 따로 한다
- **영향 모듈**: cli-runner `ClaudeCliCommandBuilder`, `ClaudeCliWorker`. 이미지 `backend/aimbase-agent/Dockerfile`, `backend/platform-core/Dockerfile`. 운영 스크립트 `chaws-bootstrap.sh`
- **영향도**: Medium (모든 실행기가 같은 CLI 판으로 다시 만들어진다)
- **영향 범위**: CR-175(생각 칸), CR-194(일반 화면 대화창, 다음 질문 제안)
- **영향 설계서**: 없음(기능과 규칙이 바뀌지 않는다). 단위시험 하나 추가
- **영향 없음 확인**: T1-1, T1-3, T1-5, T1-6, T2-1, T2-2, T3-1 부터 T3-4(기능, 규칙, 데이터, API, 화면 변화 없음)
- **상태**: 59 반영(11/16 03:18), 운영 반영(11/16 05:38, 실행기 넷과 일반 화면, CS 위젯 연결)

### CR-196 | 실행기 계정 1년 토큰과 만료 알림
- **대상 기능 ID**: PRD-640(신규), PRD-641(신규), PRD-646(신규), PRD-647(신규), BIZ-283(신규), BIZ-284(신규), BIZ-289(신규)
- **변경 타입**: 변경(실행기 계정 인증), 신규(만료 알림)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR196_실행기_계정_1년_토큰_20261116.md](origins/원본_요구사항_CR196_실행기_계정_1년_토큰_20261116.md)
- **변경 내용**:
  1. 실행기는 계정 폴더의 `oauth-token.json`(`claude setup-token` 1년 토큰)을 `CLAUDE_CODE_OAUTH_TOKEN` 으로 CLI 에 넘긴다. 앞서는 인증 환경변수는 CLI 에 넘기지 않는다
  2. 토큰이 없거나 기한이 지난 계정은 CLI 를 띄우지 않는다(`cli_account_token_missing`, `cli_account_token_expired`). 서버, 고객 PC, 맥 로컬 모두
  3. 기동 스크립트 `token` 단계가 토큰 파일을 쓴다. CR-194 단계의 로그인 파일 끼워 넣기를 걷어내고, 로그인 파일에 들어 있던 1년 토큰은 옮긴다. `connections` 는 토큰 파일이 있는 계정만 센다. 맥과 리눅스 PC 는 `scripts/cli-token.py`
  4. 갈래 워커를 만들다 실행 오류가 나도 run 자리를 돌려준다
  5. 실행기 `GET /v1/account-token`, api 의 하루 한 번 만료 확인과 bp-notification 메일, 문자(만료 30, 7, 1, 0일 전, 문턱마다 한 번)
  6. api 는 토큰 실패를 계정 한도처럼 다룬다. 연결 묶음은 그 계정을 5분 빼고 다음 계정으로 넘기고, 단일 커넥션 비실시간은 503 에 그 머리 그대로. API 가이드 § 5, § 25-3 과 소비앱 세 곳 알림
  7. 화면에서 토큰을 넣는다. 연결 관리를 검색되는 목록으로 바꾸고, 연결 수정 창에 「1년 토큰」 칸과 목록 위 만료 알림 수신자를 둔다. 실행기 `PUT /v1/account-token` 이 그 값으로 짧은 질문에 답을 받은 뒤에만 적는다. 값은 api 어디에도 남기지 않는다
  8. Aimbase 가 빌려준 계정 폴더는 플랫폼 화면 실행기 계정 토큰에서 플랫폼 관리자가 임퍼소네이션으로 넣는다. 그 화면은 Master `cli_account_tokens` 로 모든 테넌트의 폴더를 보인다
- **결정**: 11/16 06:01 정석(환경변수). 06:06 실행기가 도는 곳 모두. 06:15 bp-notification 메일과 문자. 06:18 대규모 승인. 06:20 토큰 먼저, 알림은 이어서. 06:54 토큰 실패는 한도처럼 넘기고 소비앱에 알림. 06:59 이 창의 구현을 정본으로 하고 다른 창의 CR-196 은 쓰지 않는다. 07:29 2단계는 화면에서 넣는다. 08:25 운영 work01 ~ 03 은 한 번씩 받고 같은 계정 폴더에 복사. 14:14 실화면 목업 승인(목록, 연결 수정 창 1년 토큰 칸, 수신자). 14:39 Aimbase 관리 계정은 플랫폼 화면에서 넣는다
- **영향 모듈**: cli-runner `ClaudeCliWorker`, `ClaudeCliWorkerPool`, `ClaudeCliAdapterConfig`, 새 `ClaudeAccountToken`. aimbase-agent `RunnerAutoConfiguration`, `RunnerController`. platform-core `ConnectionGroupSelector`, `ClaudeCliAdapter`, 새 `CliAccountTokenException`, `GlobalExceptionHandler`, 만료 확인과 발송, 새 토큰 조회와 넣기(테넌트, 플랫폼 API), `PlatformSettingsService`, `JwtAuthenticationFilter`(임퍼소네이션 표시). frontend `Connections`(목록, 1년 토큰 칸, 수신자), 새 `CliAccountTokens`, `Sidebar`. 마이그레이션 마스터 V95, 테넌트 V96. scripts `chaws-bootstrap.sh`, 새 `cli-token.py`, `deploy.sh`
- **영향도**: High (토큰 파일이 없는 계정은 새 실행기에서 바로 막힌다. 토큰을 먼저 넣고 실행기를 올린다)
- **영향 범위**: CR-161(계정 묶음), CR-162(운영 chaws 계정), CR-194(token 단계), CR-195(실행기 CLI 판). 다른 레포 bp-notification(양식 등록), bp-wes, bp-wms, bp-3plgw(오류 머리 알림, 바꿀 것 없음)
- **영향 설계서**: T1-1 v7.23(PRD-640, 641, 646, 647), T1-3 v5.25(BIZ-283, 284, 289), T1-7 v3.33(CR-196 묶음), T2-1 v2.13(관리 화면 단위시험 Vitest, 14번), T1-10 v1.10(1년 토큰, 토큰 넣기, 만료 알림 수신자, Aimbase 관리, 실행기 계정 토큰), T3-1 v4.27(cli_token_expiry_notices, cli_account_tokens, cli_token_recipients, runner 설정), T3-2 v7.29(커넥션 그룹 오류 3, 4, 실행기 계정 1년 토큰), T3-3 v3.21(Connections, CliAccountTokens), T3-4 v3.20(토큰 넣기, 수신자 고치기), T3-5 v4.27(TC-TOK-001 ~ 027), T3-12 15절, API 가이드 v3.44.0(§ 5, § 25-3), v3.45.0(§ 13 토큰 API), 운용 가이드 v3.44.0, v3.45.0(§ 2-10, § 2-13, § 2-22, § 3-1). dev 에 합칠 때 CR-198 과 겹친 판 번호를 뒤로 옮김
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-2(구현 규약 없음), 소비앱이 부르는 API 의 요청과 응답 모양(오류 머리 둘만 는다. 토큰 API 는 관리 화면용이다)
- **상태**: 완료 (2026-11-18). 운영 chaws 반영(1단계 11/16, 2단계 11/16 22:59), 59 반영(11/17 21:40), 만료 알림 연결 키와 받는 사람(11/18 07:50, 두 서버), 실발송 메일, 문자 도착 확인(11/18 08:11)
### CR-199 | 워크플로우 단계에서 스킬 스크립트로 값 가공
- **대상 기능 ID**: PRD-642(신규), BIZ-285(신규), PRD-377(CR-193 코드 대조), CR-087(FOREACH)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR199_스킬_스크립트_단계_20261116.md](origins/원본_요구사항_CR199_스킬_스크립트_단계_20261116.md)
- **변경 내용**:
  1. 새 단계 종류 `SKILL_SCRIPT` config `{skill, version, script, timeout_seconds, input}`. 칸과 `input` 푸는 규칙은 CR-193 `code_check` 와 같다
  2. 스크립트는 작업장 입력 파일 `{step_id, input}` 경로 하나를 받고 stdout 에 JSON 객체 하나를 낸다. 그 객체가 단계 결과 `output` 이라 다음 단계가 `{{단계.output.칸}}` 으로 객체나 글을 그대로 쓴다
  3. 0 이 아닌 종료 코드, 시간 초과, 잘린 출력, JSON 객체가 아닌 출력은 단계 실패. 실패 문구에 까닭과 stderr 앞 1000자
  4. 실행 기록에 도구 이름 `skill_script` 의 도구 사용, 도구 결과 사건. 단계 결과에 `duration_ms`
  5. 저장 검증(칸 형식, FOREACH body 포함), 편집 화면 단계 목록 「스킬 스크립트」 와 속성 칸
  6. CR-193 코드 대조의 스크립트 준비, 실행 부분을 공통 부품으로 나눠 같이 쓴다. 코드 대조 동작과 문구는 그대로
- **결정**: 11/16 06:18 사용자 승인(lexflow 컨타 현황표 결정 1=1)
- **영향 모듈**: platform-core 새 `SkillScriptStepExecutor`, 새 `SkillScriptSupport`, `CodeCheckRunner`, `StepType`, `WorkflowValidator`. frontend `NodePalette`, `ConfigPanel`, `WorkflowNode`, `flowToWorkflow`, `workflowToFlow`
- **영향도**: Medium (새 단계 종류만 더한다. 기존 단계, skill_run, TOOL_CALL 동작은 같다)
- **영향 범위**: CR-147(스킬 묶음, 실행 컨테이너 BIZ-122), CR-193(코드 대조). 요청 쪽 lexflow CR-004(서면 초안 근거 조사, 반영은 요청 쪽)
- **영향 설계서**: T1-1 v7.39(PRD-642), T1-3 v5.43(BIZ-285), T1-7 v3.50(CR-199 묶음), T3-7 v1.3(18절), T3-2 v7.43(SKILL_SCRIPT 예시), T3-3 v3.27, T3-4 v3.25(편집 화면), T3-5 v4.46(TC-SKS-001 ~ 012), API 가이드 v3.52.0(§ 24-7), 운용 가이드 v3.54.0(§ 3-5), 시험항목 영역 25. 2026-12-05 CR-223 이 설계분을 개발 브랜치에 다시 얹으며 판과 절 번호를 옮겼다
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 종류 추가 없음), T2-1, T2-2(새 라이브러리 없음), T3-1(테이블 변경 없음, step_results JSONB 안 칸만)
- **상태**: 설계. 구현 커밋 `5e69c4ec` 는 브랜치 `cr199-skill-script-step` 에만 있고 59 반영 전이다


### CR-230 | 위젯 AI 화면 조작과 안내
- **대상 기능 ID**: PRD-680, PRD-681, PRD-682, PRD-683, PRD-684
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR230_위젯_AI_화면_조작과_안내_20261206.md](origins/원본_요구사항_CR230_위젯_AI_화면_조작과_안내_20261206.md). 앞선 조사와 시험 [기록/설계전_위젯화면조작_20261206/README.md](기록/설계전_위젯화면조작_20261206/README.md)
- **변경 내용**: 위젯 대화의 AI 가 위젯을 붙인 화면을 일반 동작(화면 읽기, 누르기, 입력과 고르기, 키, 위치 안내)으로 다룬다. 서버는 화면 조작 도구 다섯을 화면 조작을 켠 스트림 턴에만 붙이고, 도구 호출을 대화 스트림 `screen_action` 으로 위젯에 보내 결과 API 로 받은 화면 상태를 도구 결과로 준다. 되돌릴 수 없는 누르기는 CR-185 승인 요청 카드로 묻는다. AI 의 조작으로 붙이는 앱의 화면 키가 바뀌면 대화를 잇는다
- **결정**: 12/06 13:41 보기 1번(위젯이 AI 의 화면 지시를 사용자가 보는 화면에서 실행), 13:42 화면마다 정한 동작이 아닌 일반 동작, 되돌릴 수 없는 버튼만 사용자 확인. 14:26 Aimbase 가 메인 기능을 먼저 만들고 소비앱에는 뒤에 사용 요청, 컨타 없이 이 창이 진행. 14:37 보기 1번(AI 가 화면을 옮기면 대화를 잇고, 사용자가 옮기면 새 대화). 데이터 쓰기 도구는 첫 업무가 정해진 뒤 따로. 규모 대
- **영향 모듈**: platform-core `tool`(화면 조작 도구 다섯 신규), `orchestrator`(ChatTurnRegistry 화면 조작 턴 표시, ScreenActionRelay 신규), `tool` 승인 관문(ToolApprovalGate 정책이 아닌 묻기), `api`(ChatController 요청 칸, ScreenActionController 신규), `mcp/server`(DataChannelTools 이름, 화면 조작 도구 목록 항목의 `anthropic/alwaysLoad`). cli-runner `ClaudeCliWorker`(글 블록 사이 빈 줄). chat-widget-embed `features/screen-control`, `frame/screen-agent`, `web-component`(화면 키 규칙), `frame-host`, `frame/frame-protocol`
- **영향도**: High (위젯 대화의 AI 가 사용자가 보는 화면을 누른다. 속성을 켜지 않은 위젯과 소비앱은 지금 그대로)
- **영향 범위**: 위젯을 붙인 소비앱 중 속성을 켠 앱. 백오피스2 는 개발기 확인 뒤 사용 요청 CR. 함께 걸리는 것 CR-194(화면 키 규칙), CR-185(승인 카드), CR-182, CR-183(통로 도구 목록)
- **영향 설계서**: T1-1 v7.40(PRD-680 ~ 684), T1-3 v5.44(BIZ-330 ~ 338), T1-5 v1.7(ScreenAction), T1-6 v2.5, T1-7 v3.51, T1-10 v1.17(원문 2, 통용 2, 신조 4. 위치 안내는 12/06 17:09 승인, 도구 줄과 승인 카드 문구는 17:25 목업 확인), T2-1 v2.16(위젯 시험 환경 jsdom 개발 의존성), T3-1 v4.37, T3-2 v7.44, T3-3 v3.28, T3-4 v3.26, T3-5 v4.53(TC-CHT-190 ~ 211). 위젯 붙이기 가이드, 틀 안내서는 구현 때 고친다
- **영향 없음 확인**: T2-2(구현 규약 변경 없음). 화면 쪽 실행은 브라우저 기본 기능만 쓰고 실행 라이브러리는 더하지 않는다
- **상태**: 완료. 서버 ef868e97, 위젯 91ce877d 구현과 단위시험 통과. 로컬 확인 1차(12/06, 서버 통로 직접 호출로 서버, 위젯 왕복) 통과, 거기서 찾은 결함 둘(표 셀 읽기, 응답 도중 끄기)과 주소 보정 반영. 화면 상태에 알림(`notices`)을 더해 늦게 뜨고 사라지는 저장 알림도 AI 가 읽는다(12/06 18:49 결정, 로컬 확인). 실제 모델 확인(12/07 ~ 12/08, CLI 연결, 로컬) 통과, 거기서 찾은 결함 둘(승인 카드에 요소 번호가 보임, 도구 사이 말이 영어로 섞임)을 고쳐 다시 봄. API 연결(서버가 API 키로 모델을 부르는 연결)은 12/08 19:21 사용자 결정으로 보지 않는다. 개발기 59 반영(12/08) 뒤 백오피스2 주문 현황에서 조회 입력, 위치 안내, 메뉴 이동 통과(12/09). 거기서 찾은 결함 셋을 고쳐 로컬에서 다시 봄(12/09 10:59 사용자 승인): Opus 4.5 가 화면 도구를 찾지 않음(화면 조작 도구에 `anthropic/alwaysLoad`), 위젯 창 밑 요소의 위치 안내가 위젯 창을 덮음(위젯 창 자리를 오려 냄), 도구 앞 말과 답이 붙어 보임(실행기가 글 블록 사이에 빈 줄). 개발기 59 다시 반영(12/09 16:20) 뒤 셋 다 59 에서 통과. 거기서 도구 사이 말이 또 영어로 나와 원인을 찾아 고침(12/09 17:10 사용자 승인): 시스템 안내 대체값이 있는 CLI 연결에 화면 조작 안내가 가지 않음(화면 조작 안내와 그릴 형식 안내를 이번 질문 몫으로), 로컬 확인 통과. 12/09 23:57 개발기 59 다시 반영, 12/10 00:04 59 에서 화면 조작 안내가 모델에 가는 것 확인(12.7). 백오피스2, bp-wes 사용 요청서 작성(협업/bp-backoffice2_bp-wes_요청_CR-230_위젯_화면_조작_켜기.md). bp-wes CR-WES-386, 백오피스2 CR-1163 창에 전달(12/10 00:40). 백오피스2 CR-1163 질의로 위젯 결함 2건(가린 글이 바깥 요소 글에 섞여 AI 에게 감, Enter 처리가 승인 표시를 보지 않음)을 고치고 로컬 확인(12/10 01:02, 12.8). 12/10 05:35 59 반영(12.9). 12/10 07:01 59 실제 백오피스2 화면 확인 통과(12.10). 12/10 07:06 운영 3PL 서버 반영, 백오피스2 와 bp-wes 운영 반영(12.11). 12/10 14:48 운영 실행기 반영과 14:51 운영 실제 백오피스2 화면 확인 통과(12.12)

### CR-231 | 운영 chaws bp-office 실행기와 연결 묶음
- **대상 기능 ID**: 없음(운영 구성)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR231_운영_chaws_bp_office_연결_20261209.md](origins/원본_요구사항_CR231_운영_chaws_bp_office_연결_20261209.md)
- **변경 내용**: 운영 chaws 에 bp-office 전용 실행기(Claude CLI 와 Codex CLI, 망 bp-infra_default)를 두고, 설치 스크립트 대상 bp-office 로 테넌트 bp_office, 앱 키, 연결 묶음 cli-runner-bp-office-rr 과 cli-runner-bp-office-codex, 연결 cli-runner-bp-office-001 을 만든다. 운영 api 를 main 으로 올려 Codex 연결이 돌게 한다
- **결정**: 2026-12-09 07:23 사용자 「1」. 운영 api 를 main 그대로 올리고 기존 실행기 4개 연결 시험을 다시 한다
- **영향 모듈**: `docker-compose.chaws.yml`, `deploy/servers/chaws.sh`, `scripts/chaws-bootstrap.sh`. Java 변경 없음
- **영향도**: Medium (운영 api 판 올림이 함께 간다)
- **영향 범위**: 운영 chaws 의 api 와 새 실행기. 기존 실행기 넷은 다시 올리지 않는다
- **영향 설계서**: 없음(운영 구성). 운용 가이드 v3.55.0 § 2-10
- **상태**: 완료. 운영 api, 실행기 `2215c560`. 연결 묶음 두 개 대화 200, 실행기에서 postgres:5432 닿음, bp-office 환경 파일 반영

### CR-232 | 운영 chaws 사용 중단 모델 교체와 거부 계정 제외
- **대상 기능 ID**: 없음(운영 설정)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR232_운영_chaws_사용_중단_모델_교체_20261209.md](origins/원본_요구사항_CR232_운영_chaws_사용_중단_모델_교체_20261209.md)
- **변경 내용**: 운영 chaws 연결 8개의 모델을 사용 중단된 claude-sonnet-4-5 에서 claude-sonnet-5-5 로 바꾸고, 조직 설정으로 거부되는 work02 연결을 연결 묶음 5개에서 뺀다. 설치 파일의 기본 모델도 claude-sonnet-5-5 로 바꾼다
- **결정**: 2026-12-09 16:20 사용자 「1」(모델 교체), 17:09 「1」(work02 제외)
- **영향 모듈**: `docker-compose.chaws.yml`, `scripts/chaws-bootstrap.sh`. Java 변경 없음
- **영향도**: Low
- **영향 범위**: 운영 chaws 의 bp_wms, bp_wes, bp_3plgw 연결과 연결 묶음. 실행기와 api 는 다시 띄우지 않았다
- **영향 설계서**: 없음(운영 설정)
- **상태**: 완료. wms 자동 실행 완료, wes-cs 대화 200

### CR-233 | bp-office AI 대화 조회 위임 싣기
- **대상 기능 ID**: PRD-690, PRD-691, PRD-692, PRD-693
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR233_bp_office_AI_대화_조회_위임_20261209.md](origins/원본_요구사항_CR233_bp_office_AI_대화_조회_위임_20261209.md)
- **변경 내용**: 위젯 토큰 발급에 조회 위임(`delegation`)과 대화 연결 고정(`connection_ids`)을 받는다. 위임 값은 Redis 에만 토큰 기한만큼 두고, 위임이 묶인 대화에서 http_request 가 위임 대상 HTTP 연결을 부를 때만 서버가 값을 머리글에 싣는다. 위임 대화는 연결 노출 도구 안에서만 돌고 다른 HTTP 연결, 요청의 도구 방식과 작업 폴더, 허용 자료 밖 자료를 쓰지 않는다. 설계 상세 [CR-233_bp_office_AI_대화_조회_위임_싣기.md](CR-233_bp_office_AI_대화_조회_위임_싣기.md)
- **결정**: 2026-12-09 23:57:07 사용자 「1」
- **영향 모듈**: `WidgetTokenController`, `JwtProvider`, `JwtAuthenticationFilter`, `ChatController`, `ChatWidgetController`, `OrchestratorEngine`, `HttpRequestTool`, 지식 자료 청크 원문 조회, 새 위임 저장 클래스. 실행기와 위젯 변경 없음
- **영향도**: High (저장소 간 계약, 인증 경계)
- **영향 범위**: PRD-001, PRD-002, PRD-648(허용 자료), CR-054 http_request, CR-129 노출 도구
- **영향 설계서**: T1-1 v7.42, T1-3 v5.47, T1-7 v3.54, T1-10, T3-1, T3-2, T3-5. T1-5(상태 없음), T1-6(이벤트 없음), T2-1(Redis 기존), T2-2 는 확인 뒤 영향 없음
- **보정(12/10)**: http 주소(개발기 59)의 채팅창 전용 페이지 요청이 토큰 출처 대조에 걸려 403 이던 것을, Origin 이 Aimbase 자기 주소와 같으면 같은 출처로 보게 고침(BIZ-302, TC-FRM-007, 008)
- **상태**: 완료(2026-12-11. 운영 chaws api main 3577a7bd, 59 위임 대화 확인. 운영 위임 대화 확인은 bp-office CR-069 운영 반영 때 그 창이 함. FlowGuard 시험항목 저장 남음)

### CR-234 | 위젯 채팅 단추 끌어 옮기기
- **대상 기능 ID**: PRD-685, PRD-686
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR234_위젯_채팅_단추_끌어_옮기기_20261209.md](origins/원본_요구사항_CR234_위젯_채팅_단추_끌어_옮기기_20261209.md)
- **변경 내용**: 떠 있는 위젯의 채팅 단추를 끌어 옮긴다. 끌고 놓으면 창을 열지 않는다(마우스 3px, 손가락 8px 넘게 움직이면 끌기). 옮긴 자리는 가까운 모서리에서 떨어진 거리로 그 브라우저에 기억하고 화면 안으로 맞춘다. 대화창 자리를 기억하지 않았으면 단추 옆에서 연다. 연결 요소(CR-203)로 붙인 화면도 같다
- **결정**: 2026-12-09 23:42 사용자 「1」(위젯에서 단추를 끌어 옮기고 자리는 그 브라우저가 기억)
- **영향 모듈**: 위젯 `src/frame/bubble-place.ts`(신규), `src/frame/bubble-drag.ts`(신규), `src/widget.ts`, `src/frame/window-drag.ts`, `src/frame-host/host-window.ts`, `src/styles.ts`, 위젯 빌드 결과(`static/widget/v1`)
- **영향도**: Low (서버, API, 테이블 변화 없음. 옆 칸 위젯과 칸 안 위젯은 그대로)
- **영향 범위**: 위젯을 bubble 방식으로 붙인 소비앱(백오피스2, AXOPM, 연결 요소로 붙인 LexFlow 등). 소비앱 소스는 고치지 않는다
- **영향 설계서**: T1-1 v7.41(PRD-685, 686), T1-3 v5.46(BIZ-339 ~ 341, BIZ-306 처음 자리 문장), T1-7 v3.53, T3-3 v3.29, T3-4 v3.27, T3-5 v4.51(TC-CHT-210, 211), 시험 영역 27(IT-27-011 ~ 017). T1-5, T1-6, T1-10, T2-1, T2-2, T3-1, T3-2 영향 없음(상태 전이, 이벤트, 새 이름, 새 라이브러리, 구현 규약, 테이블, API 바뀜 없음)
- **상태**: 완료 (2026-12-10 개발기 59 확인, 06:10 운영 chaws api 반영과 확인. main 은 CR-234 소스만 옮긴 PR #17, 78c355eb)

### CR-237 | 설치 묶음의 bp-office 첫 준비
- **대상 기능 ID**: PRD-694, PRD-695
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR237_설치_묶음의_bp_office_첫_준비_20261210.md](origins/원본_요구사항_CR237_설치_묶음의_bp_office_첫_준비_20261210.md)
- **변경 내용**: 실행기가 계정 폴더의 Claude API 키(`api-key.json`)로도 CLI 를 띄운다. 1년 토큰과 함께 있으면 `cli_account_auth_conflict` 로 거절하고 연결 묶음은 계정 실패로 넘긴다. 설치 스크립트에 `api-key` 단계(설치 설정 `CLAUDE_API_KEY`)를 더하고 `connections` 가 API 키 계정도 계정으로 본다. 첫 관리자, CLI 허용 테넌트, 테넌트, 앱 키, 실행기 키는 CR-231 의 대상 `bp-office` 그대로
- **결정**: 2026-12-10 19:30 ①(실행기가 API 키 계정도 받게 고침, 컨타 위임 승인)
- **영향 모듈**: cli-runner `ClaudeAccountAuth`(신설, 인증 고르기), `ClaudeCliWorker`(CLI 환경), `ClaudeCliAdapterConfig`, aimbase-agent `RunnerAutoConfiguration`, platform-core `ConnectionGroupSelector`(계정 실패 머리), `scripts/chaws-bootstrap.sh`
- **영향도**: Medium (저장소 간 설치 계약, 실행기 인증 규칙. 새 창구, 화면, 테이블 없음)
- **영향 범위**: PRD-640(1년 토큰), PRD-641(만료 알림, API 키 폴더는 알리지 않음), PRD-676(회사 계정 폴더도 같은 규칙), BIZ-128, BIZ-283
- **영향 설계서**: T1-1 v7.43(PRD-694, 695), T1-3 v5.48(BIZ-352, BIZ-283 비고), T1-7 v3.55, T3-2 v7.47(오류 머리 5), T3-5 v4.53(TC-TOK-028 ~ 031), 운용 가이드 v3.57.0. T1-5(상태 없음), T1-6(이벤트 없음), T1-10(새 이름 없음), T2-1, T2-2(라이브러리, 규약 그대로), T3-1(테이블 없음), T3-3, T3-4(화면 없음)는 확인 뒤 영향 없음
- **상태**: 완료. dev 반영 `c24f6750`, 맥 로컬 빈 DB 로 설치 단계와 충돌, 키 교체, 앱 키 지식 창구 확인. API 키로 받는 실제 답은 사용자 결정(12-11 06:22)으로 확인하지 않음

### CR-244 | 프롬프트 템플릿 조건 구간
- **대상 기능 ID**: CR-036(프롬프트 템플릿 외부화), CR-049(렌더 창구)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR244_프롬프트_템플릿_조건_구간_20261213.md](origins/원본_요구사항_CR244_프롬프트_템플릿_조건_구간_20261213.md)
- **변경 내용**: 프롬프트 템플릿 렌더가 조건 구간 `{{#이름}} ... {{/이름}}` 을 처리한다. 값이 있으면 표시만 지우고 안의 글을 남기며, 값이 없으면(맵에 없음, null, 빈 글자, 거짓) 구간째 지운다. 빈 변수 맵에서도 구간은 처리한다. 짝 없는 표시는 글자 그대로, 같은 이름 구간은 각각 처리, 겹침은 지원하지 않는다. 구간이 없는 템플릿은 결과가 그대로다. bp-wms CR-WMS-1156 재고 이동 지시서 판독 지시문을 템플릿 하나로 옮기기 위한 요청
- **결정**: 2026-12-13 10:14, 13:36, 15:17 사용자(bp-wms 판독 지시문을 Aimbase 템플릿으로, 이 기능을 Aimbase CR 로). 운영 반영은 사용자 승인 뒤
- **영향 모듈**: platform-core `PromptTemplateService.renderTemplate`
- **영향도**: Low (새 API, 화면, 테이블 없음. 59, 운영 템플릿에 구간 표시 글자 0건 확인)
- **영향 범위**: 프롬프트 템플릿을 렌더하는 모든 곳(렌더 창구, 스킬 안내서 감싸기, 분석 동작, LLM_CALL 나눠 쓰기, 번역 도구, 위젯 문맥 틀 등)
- **영향 설계서**: API 가이드 v3.54.0 § 16-6
- **상태**: 완료 (2026-12-13 15:58 사용자 승인). dev `14313030`, 개발기 59 반영과 표 1 ~ 3 확인, 운영 chaws main `1c33aeb3` 반영(기존 템플릿 결과 그대로 확인). 운영 표 1 ~ 3 은 bp-wms 템플릿 등록 때 읽기만으로 확인

### CR-243 | api 가 검색 서버 연결 실패 뒤 다시 연결하지 않는 결함
- **대상 기능 ID**: PRD-RAG(지식 소스 창구), CR-002(검색 서버 위임)
- **변경 타입**: 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR243_api_가_검색_서버_연결_실패_뒤_다시_연결하지_않는_결함_20261213.md](origins/원본_요구사항_CR243_api_가_검색_서버_연결_실패_뒤_다시_연결하지_않는_결함_20261213.md)
- **변경 내용**: api 가 검색 서버 연결을 기동 때 한 번만 시도하고 실패하면 주기 확인도 건너뛰어, 검색 서버가 모델을 싣는 동안 api 가 먼저 뜨면 api 를 손으로 다시 시작해야 붙었다(12-13 08:56 chaws). 주기 작업이 붙어 있지 않으면 클라이언트를 새로 만들어 다시 붙이고, 못 올린 검색 서버 도구를 그때 올린다. 연결 여부는 클라이언트의 초기화 표시로 본다
- **결정**: 2026-12-13 08:59 사용자. 사람 손 없이 다시 연결되게 고친다. 운영 반영은 사용자 승인 뒤
- **영향 모듈**: platform-core `MCPRagClient`, `MCPServerClient`, docker-compose.chaws.yml(주석)
- **영향도**: Low (새 API, 화면, 테이블 없음)
- **영향 범위**: 검색 서버를 켠 서버(운영 chaws, 개발기 59, wjbid, axopm)의 api
- **영향 설계서**: 운용 가이드 § 2-10
- **상태**: 완료 (2026-12-13 09:48 사용자 승인). dev `2aea8de9`, 개발기 59 확인, 운영 chaws main `0935b264` 반영과 확인

### CR-242 | 운영 배포 되돌리기 이미지 사본 정리와 로그 상한
- **대상 기능 ID**: 없음(운영 배포 스크립트와 운영 compose)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR242_운영_배포_되돌리기_이미지_사본_정리와_로그_상한_20261213.md](origins/원본_요구사항_CR242_운영_배포_되돌리기_이미지_사본_정리와_로그_상한_20261213.md)
- **변경 내용**: 12-13 06:49 chaws 도커 디스크가 가득 차 운영 Kafka 와 DB 가 멈췄다(CR-240 재빌드 직후). 배포의 되돌리기 사본을 서비스마다 바로 앞 이미지 하나(`pre-<서비스>-<시각>`)만 두고 이미지를 만들기 전에 옛 것을 지운다. 같은 이미지 이름을 쓰는 다른 서비스 이미지를 보호한다. 이미지를 만들기 전과 만드는 동안 도커 디스크를 본다(85% 넘을 예상이면 만들지 않음, 95% 넘으면 끊음). compose 만 반영하는 대상 `<서버>-compose`. chaws 컨테이너 10개에 로그 상한(json-file 50MB 3개)
- **결정**: 2026-12-13 08:18 사용자 1) 서비스마다 직전 하나만 2) 로그 크기 상한. 운영 반영은 사용자 승인 뒤
- **영향 모듈**: deploy/release.sh, scripts/keep-pre-image.sh(prune-pre-images.sh 대신), scripts/build-with-disk-check.sh(신설), deploy/servers/*.sh, docker-compose.chaws.yml
- **영향도**: Low
- **영향 범위**: 운영 서버 배포(chaws, wjbid, axopm). chaws Aimbase 컨테이너 10개는 로그 상한 반영 때 다시 만들어진다
- **영향 설계서**: 운용 가이드 v3.60.0(§ 2-8, § 2-10, § 2-23), CR-211 1절
- **상태**: 진행중 (맥 시험 끝, main 병합과 운영 반영 대기)

### CR-245 | 회사 시스템 연결 끄기와 다시 켜기
- **대상 기능 ID**: PRD-699(신규), BIZ-359(신규), BIZ-317, BIZ-318
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR245_회사_시스템_연결_끄기와_다시_켜기_20261213.md](origins/원본_요구사항_CR245_회사_시스템_연결_끄기와_다시_켜기_20261213.md)
- **변경 내용**: bp-office CR-066 이 회사 시스템을 끈 뒤에도 끄기 전에 보낸 AI 작업이 그 DB 를 읽는 문제로, 설정과 비밀번호를 두고 읽기만 막는 연결 끄기를 요청했다. 연결 표에 `enabled`(테넌트 V103)를 두고 `POST /connections/{id}/disable`, `/enable` 을 더한다. 끈 연결은 `company_db_query` 가 접속하지 않고 `CONNECTION_DISABLED` 오류, 연결 시험은 409 `connection_disabled`. 켜짐 칸은 두 창구만 써서 시험 결과 저장이 끈 것을 되돌리지 않게 한다
- **결정**: 창구 모양은 요청서가 Aimbase 에 맡겼다. 새 창구 둘, DATABASE 연결만, 끈 연결 시험은 reason_code 가 아니라 409 거절. 계약 v1.2. 사용자 2026-12-13 23:28:11 「2=1」
- **영향 모듈**: ConnectionController, ConnectionEntity, ConnectionRepository, ConnectionSecretMasker, CompanyDbQueryTool, 새 CompanyDbConnectionSwitch, 테넌트 마이그레이션 V103
- **영향도**: Medium
- **영향 범위**: DATABASE 연결의 끄기, 켜기, 끈 연결의 조회와 시험. 모든 연결 응답에 `enabled` 칸. 켜진 연결의 시험 응답과 다른 종류 연결은 그대로
- **영향 설계서**: T1-1 v7.46(PRD-699), T1-3 v5.51(BIZ-359, BIZ-317, BIZ-318), T1-7 v3.58, T3-1 v4.41, T3-2 v7.49, T3-5 v4.56(TC-CDB-015 ~ 018), API 가이드 v3.56.0(§ 42-4), 운용 가이드 v3.61.0(§ 3-1), CR-215 5-3, 5-4, 5-5
- **상태**: 완료 (2026-12-14 05:05 개발기 59 반영, dev `59ad13e6`, 끄기, 끈 연결 시험 409, 다시 켜기 확인. 시험항목 IT-37-015 FlowGuard 저장 05:11)

### CR-241 | 회사 시스템 연결 시험 실패 구분값
- **대상 기능 ID**: PRD-673, BIZ-317
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR241_회사_시스템_연결_시험_실패_구분값_20261213.md](origins/원본_요구사항_CR241_회사_시스템_연결_시험_실패_구분값_20261213.md)
- **변경 내용**: bp-office CR-066 이 연결 시험 실패 이유를 한국어 문구로 보이려고 실패 구분값을 요청했다. 지금 응답의 `reason` 은 드라이버 오류 글이라 가를 수 없다. 응답 `data` 에 `reason_code` 를 더하고 SQLState 로 CONFIG_INVALID, UNREACHABLE, AUTH_FAILED, DB_NOT_FOUND, NO_CONNECT_PRIVILEGE, PRIVILEGE_CHECK_FAILED, WRITABLE, UNKNOWN 을 가른다. 실패 기록에 SQLState 를 남긴다
- **결정**: 요청서 3절 제안을 그대로 받는다(값과 근거는 Aimbase 가 정함). 계약 v1.1. 사용자 2026-12-13 00:07 /전승
- **영향 모듈**: CompanyDbConnectionTester, CompanyDbTestReasonCode
- **영향도**: Low
- **영향 범위**: DATABASE 연결 시험 응답에 칸 하나. 기존 칸, 연결 상태, 다른 종류 연결 시험은 그대로
- **영향 설계서**: T1-1 v7.45(PRD-673), T1-3 v5.50(BIZ-317), T1-7 v3.57, T3-2 v7.48, T3-5 v4.55(TC-CDB-014), API 가이드 v3.55.0(§ 42-2), 운용 가이드 v3.60.2(§ 3-1), CR-215 5-4
- **상태**: 완료 (2026-12-13 23:52). 2026-12-13 23:47 개발기 59 반영, dev `3091df71`, 닫힌 포트 시험 UNREACHABLE 확인. 시험항목 IT-37-004, 005, 009, 014 FlowGuard 저장. 도커 시험 CompanyDbPostgresTest 7건은 dev 맞춘 뒤 맥 Docker 멈춤으로 다시 돌리지 못함(맞추기 전 통과, CR 문서 9-1)

### CR-240 | 운영 chaws 문서 검색 켜기(bp-office CR-074 요청)
- **대상 기능 ID**: PRD-RAG(지식 소스 창구), 도구 노출 정책(CR-110, CR-121)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR240_운영_chaws_문서_검색_켜기_20261212.md](origins/원본_요구사항_CR240_운영_chaws_문서_검색_켜기_20261212.md)
- **변경 내용**: bp-office CR-074(법무팀 첫 가동)가 지식 자료 1,617건(약 1,190만 자)을 운영 Aimbase 에 넣으려는데 운영 chaws 에 문서 검색 서버가 없어 글 넣기가 503 으로 거절됐다. compose 에 rag-pipeline 을 더하고 api 의 연결을 켠다. 59 에서 확인한 바 사이드카 도구 42개가 내장 도구가 아니라는 이유로 허용 목록을 거치지 않고 AI 실행에 그대로 붙어, 사이드카 도구를 내장 도구와 같이 허용 목록으로 거르는 등록 방법(ToolRegistry.registerPlatformTool)을 더했다
- **결정**: 요청서 3절(bp-office 창 2026-12-12 06:42). 운영 반영은 사용자 승인 뒤
- **영향 모듈**: ToolRegistry, MCPRagClient, docker-compose.chaws.yml, deploy/servers/chaws.sh, deploy/release.sh
- **영향도**: Low
- **영향 범위**: 운영 chaws 의 bp_office 지식 소스 창구 넷. AI 실행의 도구 집합은 바뀌지 않는다
- **영향 설계서**: 운용 가이드 v3.59.0(§ 2-10 문서 검색 서버)
- **상태**: 완료 (2026-12-13) (2026-12-12 59 확인, 운영 반영 대기)

### CR-238 | 운영 chaws 실행기 계정 막힘 넘김 적용
- **대상 기능 ID**: 없음(운영 배포와 설정)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR238_운영_chaws_실행기_계정_막힘_넘김_적용_20261210.md](origins/원본_요구사항_CR238_운영_chaws_실행기_계정_막힘_넘김_적용_20261210.md)
- **변경 내용**: CR 후보 11번. 조직이 막은 계정에서 다음 구성원으로 넘기는 처리(CR-213)가 운영 실행기 wms, wes-cs, 3plgw(11-16 판)에 없어 main 으로 다시 배포했다. 구성원이 work01 하나뿐인 묶음 넷(wms 둘, wes-cs, 3plgw)에 work03 연결을 더했다
- **결정**: 2026-12-10 14:47 사용자 「1」(CR 을 연다), 19:26 「1」(실행기 셋 배포와 work03 연결 추가)
- **영향 모듈**: 없음(소스 변경 없음). 운영 실행기 aimbase-agent, aimbase-agent-wes-cs, aimbase-agent-3plgw 를 `3577a7bd` 로
- **영향도**: Low
- **영향 범위**: 운영 chaws 의 bp_wms, bp_wes, bp_3plgw 연결 묶음. work03 은 59 실행기와 주간 한도를 같이 쓴다
- **영향 설계서**: 없음(운영 배포와 설정)
- **상태**: 완료. 시험용 묶음으로 work02 막힘 뒤 work01 답 확인, smoke wes-cs, wms, 3plgw 통과

### CR-235 | 운영 api 재기동 뒤 실행 상태 정리 (BL-010)
- **대상 기능 ID**: PRD-043
- **변경 타입**: 변경
- **원본 요구사항**: 백로그 BL-010(`docs/CR/BACKLOG.md`), lexflow 실행맵 `docs/기록/실행맵_백로그_처리.md` Aimbase BL-010 줄
- **변경 내용**: 실행 스레드는 실행을 시작한 api 안에만 있어, api 가 내려가면 진행 중 실행(워크플로우 running, 채팅 RUNNING)이 끝 상태로 바뀌지 않았다. 이 서버에서 도는 실행의 `heartbeat_at` 을 60초마다 고치고, 기록이 5분 넘게 끊긴 진행 중 실행을 failed(`error.reason = heartbeat_lost`)로 닫아 단계 기록과 끝 신호를 남긴다. 승인 대기와 끝난 실행은 건드리지 않는다
- **결정**: 수정 방향 1번(살아 있음 기록)과 남은 실행 정리 1번(배포 때 감시기가 정리). 사용자 2026-12-10 19:20 「2=1」, lexflow 컨타 전달
- **영향 모듈**: 테넌트 마이그레이션(`workflow_runs.heartbeat_at`), 워크플로우 감시기(신규), `WorkflowCancellationRegistry`, `ChatRunRecorder`, `WorkflowRunRepository`
- **영향도**: Medium (테넌트 표 칸 추가. API 경로와 응답 칸은 그대로이고 `error.reason` 값 하나가 늘어난다)
- **영향 범위**: 모든 테넌트의 워크플로우 실행과 채팅 실행. 실행 상태를 읽는 소비앱(LexFlow 등)
- **영향 설계서**: T1-1 v7.44(PRD-043), T1-3 v5.49(BIZ-353, 354), T1-5 v1.8(running 에서 failed 전이), T1-7 v3.56, T3-1 v4.40(workflow_runs.heartbeat_at), T3-5 v4.54(TC-RUNLIVE-001 ~ 008), 시험항목 IT-44-001 ~ 007(FlowGuard AIMBASE 영역 44), API 가이드 v3.53.2, 운용 가이드 v3.58.0. T1-6, T1-10, T2-1, T2-2, T3-2, T3-3, T3-4 영향 없음(이벤트 계약, 새 화면 이름, 라이브러리, 구현 규약, API 경로, 화면 변화 없음)
- **상태**: 완료 (2026-12-10 운영 반영, 남은 실행 175건 정리)

### CR-246 | 채팅 단추를 처음 열 때 위젯 토큰 받기
- **대상 기능 ID**: PRD-700(신규), BIZ-360(신규)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR246_채팅_단추를_처음_열_때_위젯_토큰_받기_20261214.md](origins/원본_요구사항_CR246_채팅_단추를_처음_열_때_위젯_토큰_받기_20261214.md)
- **변경 내용**: bp-office CR-077 이 AI 도우미 창을 백오피스2 처럼 떠 있는 창과 Aimbase 단추로 바꾸려는데, 위젯이 붙자마자 토큰을 받아 AI 대화를 열지 않는 사람에게도 조회 위임이 생긴다. 붙이는 앱이 `token-on-open="on"`(JS `tokenOnOpen`)을 주면 창을 처음 열 때까지 토큰과 토큰이 있어야 하는 호출(위젯 설정, 지난 대화, 선호)을 미룬다. 열기 전 화면 키와 연결 바꾸기는 값만 바꾸고, 처음 열 때 토큰을 못 받으면 다시 열 때 다시 받는다. 받기 시작한 뒤와 속성을 주지 않은 앱은 그대로다
- **결정**: 고르는 방법은 요청서가 Aimbase 에 맡겼다. 속성 `token-on-open="on"`, 붙을 때만 읽음, 바로 붙인 위젯과 연결 요소 둘 다. 사용자 2026-12-14 05:02:56 「1」(bp-office 창)
- **영향 모듈**: 위젯 `widget.ts`, `web-component.ts`, `types.ts`, `frame/frame-protocol.ts`, `frame-host/element.ts`
- **영향도**: Medium
- **영향 범위**: `token-on-open="on"` 을 준 위젯의 토큰과 위젯 설정, 지난 대화, 선호 조회의 때. 서버, DB, API 와 속성을 주지 않은 위젯은 그대로
- **영향 설계서**: T1-1 v7.47(PRD-700), T1-3 v5.52(BIZ-360), T1-7 v3.59, T3-4 v3.28, T3-5 v4.57(TC-CHT-233, 234), 붙이기 가이드 § 3-4, § 3-6
- **상태**: 완료 (2026-12-16 06:31 사용자 승인. 2026-12-14 06:20 개발기 59 반영, dev `b3a008b2`, 59 위젯에 `token-on-open` 확인. 시험항목 IT-27-018 ~ 020 개발기 59 FlowGuard 저장 12-16 06:35)

## CR 후보 (발번 전)

> 작업 중 발견했고 아직 CR 로 열지 않은 것이다. 착수할 때 CR 번호를 붙이고 이 표에서 지운다. 2026-10-15 사용자 00:55 기록 승인.

| 순번 | 무엇 | 발견 | 근거 | 확인 정도 |
|---|---|---|---|---|
| 1 | 워크플로우 목록 화면의 트리거, 상태, 실행 횟수, 성공률 칸이 서버가 주지 않는 칸을 읽는다 | CR-149 (2026-10-13) | CR-149 원본 4절, CR-149 카드 범위 밖 | CR-149 때 화면과 응답을 대조해 확인. 이후 다시 보지 않음 |
| 2 | 저장 검사가 거부할 때 화면에 이유 없이 "Bad Request" 만 보인다. ResponseStatusException 이 오류 응답 틀(ApiResponse)을 타지 않는다 | CR-149 (2026-10-13) | CR-149 카드 범위 밖 | CR-149 때 확인 |
| 3 | 프롬프트, 프로젝트, 스키마, 지식 소스 생성이 created_by 에 로그인 주체 id 를 그대로 적는다. 시스템 API 키나 임퍼소네이션처럼 users 에 없는 주체면 외래키로 실패할 수 있다. 워크플로우는 CR-149 에서 ResourceOwner 로 고쳤다 | CR-149 (2026-10-13) | tenant V30 외래키, PromptController.java:74, ProjectController.java:59, SchemaController.java:77, KnowledgeController.java:119 | 소스로 확인. 실제 실패는 재현하지 않음 |
| 4 | 테넌트 없이 발급한 API 키가 일반 API 에서 X-Tenant-Id 머리글로 어느 테넌트든 admin 으로 다룰 수 있다. CR-086 대조는 로그인 토큰에만 있다 | CR-150 (2026-10-14) | ApiKeyAuthenticationFilter.java:88-102, CR-150 카드 범위 밖 | 소스로 확인. 요청으로 재현하지 않음. 도메인 전용 키의 의도된 동작인지 먼저 정한다 |
| 5 | 시험 설정이 docker info 를 시간 제한 없이 기다려, Docker 가 멈추면 bootRun, bootJar 를 포함한 모든 gradle 호출이 멈춘다 | CR-150 (2026-10-14) | backend/platform-core/build.gradle.kts:110-111 | 실제로 20분 넘게 멈춘 것을 확인. 배포 때는 멈춘 docker info 를 끊어 진행했다 |
| 6 | 화면 시험 도구가 없다. 이 저장소 CLAUDE.md 는 FE 훅 시험(use*.test.ts)을 필수로 두지만 frontend/package.json 에 시험 명령과 도구가 없고 훅 시험 파일도 없다 | CR-149 (2026-10-13) | frontend/package.json scripts, frontend/src/hooks | 확인 |
| 10 | 옛 서버(59.8.160.12) 공용 Postgres(bp-postgres, 주인 bp-infra)의 관리자 계정 platform 비밀번호가 계정 이름과 같다. 이 계정은 superuser 이고 Aimbase api, rag, bp-wms, bp-wes, bp-oms, bp-3plgw, WorkMap, FlowGuard 가 함께 쓴다. 5432 는 0.0.0.0 에 열려 있고 pg_hba 가 모든 주소를 비밀번호로 받는다. 이 맥에서는 접속되고 AWS(54.116.150.247)에서는 닫혀 있어 방화벽이 일부 주소만 받는 것으로 보인다. 개발자 로컬 프로필(bp-wms application-local.yml)은 이 주소로 읽기 전용 계정 claude_ro 를 쓴다 | CR-155 (2026-10-25), 2026-10-26 다시 확인 | 컨테이너 환경 해시 대조, pg_hba, pg_roles, AWS 에서 5432 접속 시험 | 해시와 접속 시험으로 확인. 방화벽 규칙은 root 권한이 없어 못 봤다. CR-155 때 적은 "backend/.env.example 의 값과 같다" 는 틀렸다(그 파일 값은 다르다) |


### CR-187 | 59 CS 실행기 작업 폴더를 api 와 맞추기
- **대상 기능 ID**: 없음(CR-132 대화 작업 폴더, CR-173 CS 실행기의 배치 보정)
- **변경 타입**: 변경
- **변경 내용**: 대화 작업 폴더를 그 연결이 가는 실행기가 볼 수 있는 곳에 잡는다. api 설정 `aimbase.workspace.runner-bases`(`실행기 이름=폴더`)에 있는 실행기로 가는 연결은 그 폴더 아래 `chat/{세션}` 에 잡고, 그 폴더는 허용 폴더에 저절로 든다. 59 와 chaws 의 api, CS 실행기가 `workspace-wes-cs` 를 같은 경로 `/data/workspace-wes-cs` 로 붙인다
- **변경 사유**: CS 실행기가 `/data/workspace` 에 다른 호스트 폴더를 붙여 api 가 잡은 대화 폴더가 실행기 안에 없었다. 실행기가 직접 만든 파일이 대화 파일 카드로 올라오지 않았다(CR-181 15절 표 5). 운영 chaws 도 같았다
- **결정**: 11/13 19:41 사용자 /전승 후속 CR 발번. 11/14 01:11 컨타 승인 ①(실행기별 작업 폴더 표, CS 격리 유지). 11/14 01:35 컨타 승인 ①(실행기 대화에 파일 위치 안내 틀, 테넌트 V90)
- **영향 모듈**: platform-core `config`(WorkspaceProperties), `session`(ChatWorkspaceAssigner), `llm`(ConnectionAdapterFactory), `orchestrator`(OrchestratorEngine), compose 2벌, 테넌트 마이그레이션 V90(프롬프트 틀 `widget.artifact-out`), `ChatFeatureSupport`
- **영향도**: Low (표에 없는 실행기와 API 연결은 그대로. 품고 수리 실행기의 워크플로우 run 폴더는 범위 밖)
- **영향 설계서**: 운용 가이드 v3.37.0, v3.37.1. T 문서는 대화 작업 폴더 규칙을 적은 곳이 없어 바꾸지 않았다
- **상태**: 개발기 반영(운영 반영 전) (2026-11-14). 59 api dev 3a8c2094, CS 실행기 dev bd73fb30

---

## 작성 가이드

**카드 구조**:
```
### [CR 번호] | [변경 제목]
- **대상 기능 ID**: ...
- **변경 타입**: 신규 | 변경 | 삭제 | 보류 | 설계보정
- **변경 내용**: ...
- **변경 사유**: ...
- **영향 모듈**: ...
- **영향도**: High | Medium | Low
- **영향 범위**: [관련 기능 ID들]
- **영향 설계서**: [수정된 T 문서 목록, 예: T3-1, T3-2]
- **요청자**: ... | **승인자**: ... | **적용 버전**: ...
- **변경 일자**: YYYY-MM-DD
```

### CR-188 | 위젯 설정 전에 보낸 질문의 파일 만들기와 모델 누락
- **대상 기능 ID**: PRD-500, PRD-371, PRD-442 (결함 수정, 새 기능 ID 없음)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR188_위젯_설정_전에_보낸_질문의_파일_만들기와_모델_누락_20261114.md](origins/원본_요구사항_CR188_위젯_설정_전에_보낸_질문의_파일_만들기와_모델_누락_20261114.md)
- **변경 내용**: 위젯이 뜬 뒤 위젯 설정과 내 선호를 받기 전에 보낸 질문에 파일 만들기 켜짐, 모델, 깊게 생각하기가 빠지던 것을 고친다. 질문은 바로 보이고, 설정과 선호를 다 받은 뒤(실패면 바로, 멈추면 10초 뒤) 요청 칸을 모아 보낸다. 붙이는 앱의 `sendMessage` 도 같다
- **결정**: 2026-11-13 19:41 사용자 후속 CR 발번. 2026-11-14 고칠 방향 ① 컨타 승인(사용자 권장안 위임)
- **영향 모듈**: chat-widget-embed `widget.ts`, `frame/context.ts`, 신규 `frame/startup-gate.ts`, `features/memory.ts`. 서버 변경 없음
- **영향도**: Low (위젯 안 보내기 순서만. 새 API, 화면, 테이블 없음)
- **영향 범위**: 위젯을 붙인 모든 소비앱. 위젯을 연 직후 첫 질문이 설정을 받을 때까지(길어도 10초) 늦게 나간다
- **영향 설계서**: 없음(규모 소). 위젯 붙이기 가이드 3-4 에 `sendMessage` 한 줄
- **상태**: 개발기 반영(운영 반영 전) (2026-11-14 위젯 수정, 단위시험, 로컬 브라우저 확인, 59 반영 dev 2170bae)

**명명 규칙**:
- 변경 요청 ID: `CR-[순번]` (예: CR-001)
- 변경 타입: **신규** | **변경** | **삭제** | **보류** | **설계보정**
  - 설계보정: 기능은 동일하나 설계서 내용이 수정된 경우 (구현 중 설계 이탈, 아키텍처 리팩터링 등)
- 영향도: **High** (아키텍처/다수 모듈) | **Medium** (단일 모듈) | **Low** (단일 기능)

### CR-189 | 서버 도구 통로 테넌트 누락으로 cron_list 실패
- **대상 기능 ID**: 없음(결함 수정)
- **변경 타입**: 결함 수정
- **원본 요구사항**: [docs/origins/원본_요구사항_CR189_서버_도구_통로_테넌트_누락_20261114.md](origins/원본_요구사항_CR189_서버_도구_통로_테넌트_누락_20261114.md)
- **변경 내용**: CLI 실행기가 부르는 서버 도구 통로(`/mcp`)가 도구 실행 맥락에 테넌트와 대화 세션을 비워 넘겨, 위젯 대화에서 cron_list, schedule_cron, remote_trigger 가 실패하고 task, todo, read_tool_result 등 세션 도구가 실패하거나 엉뚱하게 동작했다. 통로가 키의 테넌트와 실행기가 실은 대화 세션(`X-Aimbase-Session-Id`)을 맥락에 싣는다(API 연결과 같게). 예약 지우기와 켜고 끄기는 그 테넌트 예약만 다룬다(도구와 관리 API 모두. 다른 테넌트 예약 번호로 지우던 구멍). remote_trigger 는 끝날 때 테넌트를 지우지 않고 되돌린다. 설계 상세 [CR-189_서버_도구_통로_테넌트_누락으로_cron_list_실패.md](CR-189_서버_도구_통로_테넌트_누락으로_cron_list_실패.md)
- **결정**: 2026-11-14 01:00 사용자 /전승(별건 발번). 고칠 방향은 2026-11-14 컨타 [승인] 1번(권장)
- **영향 모듈**: platform-core `mcp/server`(ServerMcpToolDispatcher), `workflow`(CronScheduleManager), `api`(ScheduledJobController), `tool/builtin`(CronDeleteTool, RemoteTriggerTool)
- **영향도**: Medium (API, 화면, 테이블 변화 없음. CLI 연결 대화의 서버 도구 동작이 API 연결과 같아진다)
- **영향 범위**: CLI 연결을 쓰는 위젯 대화와 워크플로우 AGENT_CALL 단계의 서버 도구 호출
- **영향 설계서**: 없음(규모 소)
- **상태**: 개발기 반영(운영 반영 전, 2026-11-14 59 반영 e256d3cc)

### CR-190 | 채팅 위젯 묶음 운영 반영 전 고칠 4건
- **대상 기능 ID**: 없음(운영 반영 준비)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR190_채팅_위젯_묶음_운영_반영_전_고칠_4건_20261114.md](origins/원본_요구사항_CR190_채팅_위젯_묶음_운영_반영_전_고칠_4건_20261114.md)
- **변경 내용**: IR-002(13건 운영 반영)가 찾은 배포 전 막힘 4건을 고친다. 위젯 빌드 결과를 dev 31ced554 소스 빌드로 다시 커밋(59 위젯과 내용 같음), 운영 chaws compose 에 CS 실행기 Claude 프로세스 상한 줄 되살림, 되돌릴 판 가지 `chaws-cr190-rollback`(f7c02f49 + 5300d984)을 만들어 높은 판 DB 로 기동 확인, 운영 nginx `ai.banpoom.co.kr` 에 공유 링크, 워크플로우 구독과 승인, 음성 웹소켓 세 길을 여는 고친 안. 설계 상세 [CR-190_채팅_위젯_묶음_운영_반영_전_고칠_4건.md](CR-190_채팅_위젯_묶음_운영_반영_전_고칠_4건.md)
- **결정**: 2026-11-14 11:28 사용자 승인(IR-002 ① dev 그대로 올림, 먼저 막힌 것 4개를 고침)
- **영향 모듈**: 위젯 빌드 결과(`static/widget/v1`), `docker-compose.chaws.yml`, 운영 서버 nginx 설정
- **영향도**: Low (API, 화면, 테이블 변화 없음)
- **영향 범위**: 운영 chaws 반영(IR-002)
- **영향 설계서**: 없음(규모 소)
- **상태**: 완료(dev 반영, 로컬 확인, 운영 nginx 적용 2026-11-14 18:06, 사용자 승인 18:05). 운영 api, 실행기 반영은 IR-002

### CR-198 | 위젯 대화창 옮기기와 크기 바꾸기
- **대상 기능 ID**: PRD-643, PRD-644, PRD-645
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR198_위젯_대화창_옮기기와_크기_바꾸기_20261116.md](origins/원본_요구사항_CR198_위젯_대화창_옮기기와_크기_바꾸기_20261116.md)
- **변경 내용**: 떠 있는 위젯을 머리줄로 끌어 옮기고 네 변과 네 모서리로 크기를 바꾼다. 옆 칸 위젯은 왼쪽 변으로 폭을 바꾼다. 창은 화면 밖으로 나가지 않고 최소 크기가 있다. 옮긴 자리, 바꾼 크기, 폭은 그 브라우저에 기억한다. 400px 보다 좁은 화면에서 떠 있는 위젯이 화면 밖으로 나가던 것도 같이 없어진다
- **결정**: 2026-11-15 20:28 사용자 「필요하죠」, 2026-11-16 06:14 사용자 /전승(자리와 크기 기억 ① 그 브라우저에, 옆 칸 위젯 폭 ① 같이 넣음)
- **영향 모듈**: 위젯 `src/frame/window-rect.ts`(신규), `src/frame/window-drag.ts`(신규), `src/widget.ts`, `src/styles.ts`, `src/frame/panes.ts`(CR-194 목록 붙이기와 맞춤), 위젯 빌드 결과(`static/widget/v1`)
- **영향도**: Low (서버, API, 테이블 변화 없음. 칸 안 위젯은 그대로)
- **영향 범위**: 떠 있는 위젯, 옆 칸 위젯으로 붙인 소비앱. 백오피스2 CS 문의 상세처럼 칸 안에 붙인 곳은 바뀌지 않는다
- **영향 설계서**: T1-1 v7.22(PRD-643 ~ 645), T1-3 v5.24(BIZ-286 ~ 288), T1-7 v3.31, T3-3 v3.20, T3-4 v3.19, T3-5 v4.26(TC-CHT-156 ~ 158), 시험 영역 27. 위젯 붙이기 가이드 3-5, 위젯 틀 가이드 3.2. T1-5, T1-6, T1-10, T2-1, T2-2, T3-1, T3-2 영향 없음(상태 전이, 이벤트, 새 이름, 새 라이브러리, 구현 규약, 테이블, API 바뀜 없음)
- **상태**: 완료 (2026-11-24). 2026-11-16 구현, 로컬 확인, dev 반영, 개발기 59 반영. 2026-11-24 사용자 확인(16:13), 운영 chaws 반영(16:34)과 운영 백오피스2 CS 상세 확인. CR 문서 「후속 2026-11-24」 절

### CR-200 | https 화면에서 위젯 열기
- **대상 기능 ID**: 없음(서버 설정)
- **변경 타입**: 결함 수정
- **원본 요구사항**: 2026-11-17 04:13 사용자 「불러오지 못했다고함」(백오피스 CS 문의 상세 AI 단추 실패 화면)
- **변경 내용**: 소비앱을 https 주소로 열면 브라우저가 http 주소의 위젯 파일을 막아 AI 질문 칸이 뜨지 않는다. 개발기 59 의 Aimbase https 주소(aimbase.banpoom.co.kr)가 위젯 파일(/widget/)도 내주게 하고, 위젯 허용 출처(widget.allowed-origins)에 https://wes.banpoom.co.kr 를 더한다. 소비앱이 받는 위젯 주소와 토큰 출처는 bp-wes 가 바꾼다(요청서 bp-wes docs/협업/요청_Aimbase-CR-200_to_bp-wes_https_화면_AI_질문_칸.md)
- **결정**: 2026-11-17 04:21 사용자 「1」(Aimbase 59 설정과 bp-wes 요청 둘 다)
- **영향 모듈**: 개발기 59 nginx aimbase-banpoom, 개발기 59 마스터 DB global_config 한 줄. 소스 변경 없음
- **영향도**: Low (기존 http 주소와 허용 출처는 그대로 둔다)
- **영향 범위**: https 주소로 연 소비앱 화면의 위젯. 지금은 bp-wes 백오피스
- **영향 설계서**: 없음(T1, T2, T3 기능과 규칙 바뀜 없음, 서버 설정만)
- **상태**: 진행중 (2026-11-17 원인 확인, bp-wes 요청서 올림, 59 허용 출처 08:21 과 nginx 08:36 반영, https 화면에서 위젯 파일 읽기 확인. bp-wes 위젯 주소와 토큰 출처 변경 대기)

### CR-201 | 운영 배포가 남기는 되돌리기용 이미지가 지워지지 않아 운영 서버 디스크가 참
- **대상 기능 ID**: 없음(배포 스크립트)
- **변경 타입**: 결함 수정
- **원본 요구사항**: `docs/origins/원본_요구사항_CR201_운영_배포_되돌리기용_이미지_정리_20261119.md`(컨타 3plcore-41539 브리핑)
- **변경 내용**: 운영 배포(chaws, wjbid)가 바꾸기 전 이미지에 붙이는 `pre-<시각>` 태그를 지우는 곳이 없어 배포 횟수만큼 쌓였다. 배포가 healthy 로 끝나면 이미지마다 최근 `PRE_IMAGE_KEEP` 개(기본 2)만 남기고 지운다. 컨테이너가 쓰는 이미지, 다른 형식의 태그, 다른 이미지, 볼륨, 빌드 캐시는 건드리지 않는다. 상세 [CR-201_운영_배포가_남기는_되돌리기용_이미지가_지워지지_않아_운영_서버_디스크가.md](CR-201_운영_배포가_남기는_되돌리기용_이미지가_지워지지_않아_운영_서버_디스크가.md)
- **결정**: 2026-11-19 07:31 사용자 「1=1」(컨타 전달)
- **영향 모듈**: `deploy.sh`, `scripts/prune-pre-images.sh`(새)
- **영향도**: Low (서비스 동작 바뀜 없음, 운영 서버의 옛 되돌리기 이미지만 줄어든다)
- **영향 범위**: 운영 chaws, 우진비드 wjbid 배포. 59 개발기 배포는 그대로
- **영향 설계서**: 없음(T1, T2, T3 기능과 규칙 바뀜 없음). 운용 가이드 § 2-8, § 2-10
- **상태**: 진행중 (2026-11-19 맥 도커 시험, 운영 두 서버 출력만 시험. 07:58 승인, dev 반영 5cd97d68, wjbid 옛 pre- 태그 8건 정리로 67%에서 60%. chaws 는 다음 배포부터. 완료 승인 대기)

### CR-209 | 59 LexFlow 허용 주소 등록과 토큰·iframe 확인
- **대상 기능 ID**: 없음(설정 작업)
- **변경 타입**: 설정
- **원본 요구사항**: LexFlow 검토 회신 2026-11-25 R2(컨타 lexflow-7434 브리핑)
- **변경 내용**: 59 `widget.allowed-origins` 에 `https://lexflow.site`, `http://localhost:5173` 를 더했다. 기존 7개는 그대로다. 설정 API 로 바꿔 재기동 없이 반영됐다
- **결정**: 2026-11-29 17:01 사용자 승인(컨타 전달)
- **영향 모듈**: 없음(59 master `global_config` 한 행)
- **영향도**: Low (59 에서 LexFlow 두 화면만 위젯 토큰 발급과 iframe 끼우기가 허용된다)
- **영향 범위**: 59. 운영은 LexFlow 가 옮길 때 같은 설정이 필요하다
- **영향 설계서**: 없음
- **상태**: 완료 (2026-11-29 17:06 59 등록, 토큰 발급, 미등록 주소 거절, iframe 응답 머리, 파일 지문 확인. 22:49 완료 승인)

### CR-206 | 지식 자료 ID 토큰 결합, 사무소별 격리(LexFlow Q10)
- **대상 기능 ID**: PRD-648(신규), PRD-649(신규), BIZ-290(신규), BIZ-291(신규), PRD-001, PRD-002(입력 `rag_source_id` 보정)
- **변경 타입**: 신규(토큰 허용 자료, 대조, 지식 자료 API 위젯 제한) + 결함 수정(대화 요청이 `rag_source_id` 를 받지 않던 것)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR206_지식_자료_ID_토큰_결합_20261127.md](origins/원본_요구사항_CR206_지식_자료_ID_토큰_결합_20261127.md)
- **변경 내용**:
  1. 대화 요청 `POST /api/v1/chat/completions` 에 `rag_source_id` 칸을 두고 자료 검색으로 넘긴다. 위젯이 보내던 값을 서버가 버리고 있었다
  2. 위젯 토큰 발급 요청에 `rag_source_ids`(허용 자료 ID 목록, 20개 이하)를 받아 테넌트의 자료인지 확인하고 토큰 claim 에 싣는다. 첫 자료가 기본 자료다
  3. 허용 자료 있는 토큰의 대화 요청과 청크 원문 조회는 목록 안의 자료만 쓴다. 자료 ID 가 없으면 기본 자료, 목록 밖이거나 테넌트에 없는 자료는 404 `rag_source_not_found`
  4. 위젯 토큰은 지식 자료 API 중 청크 원문 조회만 부른다. 나머지는 403 `widget_forbidden`
  5. API 가이드 § 39, 위젯 붙이기 가이드 § 1-3, 운용 가이드 § 2-5 반영
- **결정**: 사용자 2026-11-27. LexFlow 요청 기능을 다 구현한 뒤 답변을 보낸다. 범위는 컨타 lexflow-7434 브리핑(22:40)
- **영향 모듈**: platform-core `ChatController`, `WidgetTokenController`, `JwtProvider`, `JwtAuthenticationFilter`, `ChatOwner`, 새 `RagSourceAccess`, `KnowledgeController`, 지식 자료 경로 위젯 가로채기
- **영향도**: Medium (허용 자료를 싣지 않은 토큰과 로그인은 지금과 같다. 위젯 토큰으로 지식 자료 목록, 검색을 부르던 소비앱이 있으면 403 이 된다. 확인된 소비앱은 없다)
- **영향 범위**: CR-058(위젯 토큰, 출처 카드), CR-194(토큰 발급 칸 방식, 위젯 거절 코드), CR-190(LexFlow 채팅 위젯 묶음)
- **영향 설계서**: T1-1 v7.24(PRD-648, PRD-649, PRD-001), T1-3 v5.26(BIZ-290, BIZ-291), T1-7 v3.34(CR-206 묶음), T1-10 v1.11(지식 자료, 허용 자료, 기본 자료), T3-2 v7.30(토큰 발급 칸, 대화 요청 칸, 청크 원문 조회, 위젯 제한), T3-5 v4.28(TC-CHT-159 ~ 161), API 가이드 v3.46.0, 위젯 붙이기 가이드 § 1-3, 운용 가이드 v3.46.0, 시험항목 IT-28-001 ~ 004
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), T3-1(표 변경 없음), T3-3, T3-4(화면 변경 없음)
- **상태**: 완료 (2026-11-28). 단위시험 75건 통과, 로컬 9경로, 59 거절 경로와 허용 목록 안 자료 경로 확인(CR 문서 10절). 59 lexflow 답에 자료가 붙지 않는 검색 점수 문턱 결함은 범위 밖으로 따로 올림

### CR-205 | 채팅 연결 별도 요청 한도(LexFlow R6)
- **대상 기능 ID**: PRD-652(신규), PRD-087, PRD-376, BIZ-297(신규), BIZ-298(신규)
- **변경 타입**: 신규(채팅 칸, 구독의 채팅 분당 요청 한도) + 변경(구독 변경 API, 플랜 목록 API, 구독 관리 화면, 채팅창 429 문구)
- **원본 요구사항**: `docs/origins/원본_요구사항_CR205_채팅_연결_별도_요청_한도_20261127.md`(LexFlow 검토 회신 2026-11-25 I9, R6, Q5. 컨타 lexflow-7434 브리핑)
- **변경 내용**: 위젯 토큰으로 인증된 요청(채팅 요청)을 테넌트 분당 요청 한도와 별개의 채팅 칸으로 센다. 상한은 구독의 `chat_rpm_limit`(초기값은 플랜의 `plan.<플랜>.chat-rpm-limit`, 반영 때 기존 행은 `api_rpm_limit` 값). 응답 머리 `X-RateLimit-Scope`, 채팅 칸 429 본문 `chat_rate_limited` 와 `data.scope`. 구독 변경과 플랜 목록 API 에 `chatRpmLimit`. 「구독 관리」 화면에 칸, 채팅창은 429 때 남은 초와 다시 시도 안내
- **결정**: 결정 1(요청 종류로 가름, 분리), 결정 2(59 lexflow 채팅 300, 테넌트 300 그대로). 사용자 2026-11-27 23:30 승인(컨타 lexflow-7434 전달)
- **영향 모듈**: `RateLimitFilter`, `SubscriptionEntity`, `SubscriptionPlanService`, `PlatformSettingsService`, `TenantOnboardingService`, `PlatformController`, FE `Subscriptions`, `PlatformSettings`, `types/tenant.ts`, 위젯 `widget-api.ts`, `widget.ts`, `strings.ts`, master V96
- **영향도**: Medium (테넌트 칸 요청은 머리 하나와 429 본문 `data.scope` 가 늘 뿐 값과 문장은 그대로)
- **영향 범위**: CR-013, CR-168, CR-169, CR-191 의 한도 규칙. LexFlow 안내서 부록 D
- **영향 설계서**: T1-1 v7.24(PRD-652, PRD-087, PRD-376), T1-3 v5.26(BIZ-297, BIZ-298), T1-7 v3.34(CR-205 묶음), T1-10 v1.11(용어 2개), T3-1 v4.28(subscriptions, global_config `plan.*.chat-rpm-limit`), T3-2 v7.30(공통 요청 한도, 구독 수정, 플랜 목록 응답), T3-3 v3.22(Subscriptions, PlatformSettings), T3-4 v3.21(구독 관리, 플랜 카드), T3-5 v4.28(TC-RL-009 ~ 014, TC-PLAN-013 ~ 017), API 가이드 v3.46.0(§ 5, § 17-3), 운용 가이드 v3.46.0(§ 2-2), 위젯 통합 가이드(§ 5), 시험항목 IT-01-041 ~ 049
- **상태**: 완료 (2026-11-29). 59 반영 2026-11-28. 단위시험 106건 통과, 로컬 18205 에서 10경로 확인, 59 읽기 확인 6항목(CR 문서 7.3, 9절)

### CR-204 | 대화 일괄 삭제 API 와 완전 삭제(LexFlow R3)
- **대상 기능 ID**: PRD-650, PRD-651
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR204_대화_일괄_삭제_API_와_완전_삭제_20261127.md](origins/원본_요구사항_CR204_대화_일괄_삭제_API_와_완전_삭제_20261127.md)(LexFlow 검토 회신 I2, R3, Q4, Q9, 운영 3차)
- **변경 내용**: 소비앱 서버가 연동키로 부르는 `POST /api/v1/conversations/purge`. 사용자(`user_ref`), 사건 대화(`share_key`), 사무소 묶음(두 접두어)에 맞는 대화를 파일과 모든 기록까지 완전 삭제하고, 사용자 조건은 그 사람의 선호, 기억, 프로젝트, 평가까지 삭제한다. 한 번에 상한만큼 삭제하고 남은 수를 돌려주는 반복 호출. 삭제 표시된 대화와 되감긴 질문은 `chat.purge.retention-days`(30일) 뒤 주기가 자동 완전 삭제한다. 보관 기간을 정리해 API 가이드에 적는다. Q9(질문 하나만 삭제)는 별도 CR 후보. 상세 [CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md](CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md)
- **결정**: 2026-11-27 컨타 lexflow-7434 배정(실행맵 LexFlow 채팅창 요청 7건). 범위 3건(Q9 제외, 30일 뒤 자동 완전 삭제, 접두어 묶음)은 2026-11-27 23:30 사용자 승인으로 ① 확정
- **영향 모듈**: platform-core `session/ConversationPurgeService`(새), `session/ConversationPurgeScheduler`(새), `api/ConversationController`, 대화와 기록 저장소 13개(`session_id`, `user_ref` 삭제와 LIKE 조회), 런타임 설정 `chat.purge.retention-days`, `chat.purge.batch-limit`
- **영향도**: Medium (새 API 와 주기. 테이블 변경 없음. 기존 대화 삭제와 되감기 동작은 그대로)
- **영향 범위**: LexFlow 등 소비앱 서버 연동. 모든 테넌트의 삭제 표시된 대화가 30일 뒤 자동으로 완전 삭제된다(지금은 영구 보존)
- **영향 설계서**: T1-1 v7.25(PRD-650, 651), T1-3 v5.27(BIZ-292 ~ 296), T1-7 v3.35, T1-10 v1.12, T3-2 v7.31, T3-5 v4.29(TC-CHT-162 ~ 166), 시험항목 영역 29(IT-29-001 ~ 009), API 가이드 v3.47.0 § 40, 운용 가이드 v3.47.0
- **상태**: 완료 (2026-11-29). 단위시험 45건 통과, 로컬 IT-29-001 ~ 009 확인, 59 api 2026-11-28 15:04 반영과 첫 자동 주기 확인, 59 실행기 CLI 기록 7일 첫 정리 2026-11-29 14:00 확인(CR 문서 5절, 11절)

### CR-203 | 채팅창 iframe 방식 (LexFlow R1)
- **대상 기능 ID**: PRD-660, PRD-661, PRD-662, PRD-663
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR203_채팅창_iframe_방식_LexFlow_R1_20261127.md](origins/원본_요구사항_CR203_채팅창_iframe_방식_LexFlow_R1_20261127.md)
- **변경 내용**: LexFlow 검토 회신 I1, R1, Q1. 채팅창 코드가 소비앱 화면과 같은 출처에서 돌지 않게, Aimbase 가 띄우는 채팅창 전용 페이지(`/widget/v1/frame.html`)와 소비앱 화면에 넣는 연결 스크립트(`aimbase-chat-frame.js`, `<aimbase-chat-frame>`)를 만든다. 토큰, 화면 자료, 화면 키, 열기와 닫기, 창 자리와 크기는 부모 화면과 전용 페이지가 메시지로 주고받는다. 전용 페이지는 허용 주소 목록의 화면에만 끼워지고(frame-ancestors), 전용 페이지에서 온 같은 출처 요청은 토큰 origin 대조를 건너뛴다. 기존 요소 직접 삽입 방식은 그대로 두고 두 방식을 안내한다. 상세 [CR-203_채팅창_iframe_방식_LexFlow_R1.md](CR-203_채팅창_iframe_방식_LexFlow_R1.md)
- **결정**: 2026-11-27 사용자 「iframe 제공하는 건 어려운가요. 다른 곳에서 사용도 필요할 수 있어서 만들어 놓으면 좋을 듯합니다」. 다른 소비앱에도 같은 방식으로 붙일 것을 전제로 만든다
- **영향 모듈**: 위젯 `src/frame/frame-protocol.ts`(신규), `src/frame-page/`(신규), `src/frame-host/`(신규), `static/widget/v1/frame.html`(신규), `src/widget.ts`, `src/styles.ts`, `src/types.ts`, `src/web-component.ts`, `tsup.config.ts`, `build.gradle.kts`, api `SecurityConfig`, `WidgetFrameHeaderWriter`(신규), `JwtAuthenticationFilter`, 위젯 빌드 결과(`static/widget/v1`)
- **영향도**: Medium (전용 페이지 응답 머리글과 토큰 origin 대조가 바뀐다. DB, API, 기존 삽입 방식은 그대로)
- **영향 범위**: 첫 적용 LexFlow. iframe 방식으로 붙이는 소비앱 전부. 기존 `<aimbase-chat>` 으로 붙인 곳은 바뀌지 않는다
- **영향 설계서**: T1-1(PRD-660 ~ 663), T1-3(BIZ-300 ~ 302), T2-1, T3-2, T3-3(FE-160), T3-4, T3-5(TC-CHT-170 ~ 174, 181, 182). 위젯 붙이기 가이드, API 가이드 17절, 운용 가이드(허용 주소 설정)
- **상태**: 완료 (2026-11-29, 사용자 승인 07:55). 2026-11-28 59 반영. 위젯 단위시험 85건, 서버 관련 시험 86건 통과, 로컬 확인 35건, 59 전용 페이지 머리글 확인(CR 문서 9절)

### CR-202 | 채팅창 묶음: 버전 고정 주소·화면 자료 참고 구획·속성 추가(LexFlow R1·R4·R5)
- **대상 기능 ID**: PRD-664 ~ PRD-669(신규), BIZ-303 ~ BIZ-306(신규), PRD-001, PRD-002(입력 `screen_context`)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR202_채팅창_묶음_버전_주소_화면_자료_속성_20261128.md](origins/원본_요구사항_CR202_채팅창_묶음_버전_주소_화면_자료_속성_20261128.md)
- **변경 내용**:
  1. 채팅창 파일을 버전 폴더(`/widget/v1.0.0/`)에도 둔다. 올린 뒤 바뀌지 않고 1년 캐시, 폴더마다 `manifest.json`(파일 크기, sha384). 최신 주소 `/widget/v1/` 는 그대로
  2. 채팅창 패키지에 올리기 도구(`npm run release`)를 둔다. 이미 있는 버전은 덮어쓰지 않는다. 새 버전 안내 가이드(번호 매기는 법, 내는 순서, 변경 안내 문서 양식, 버전 목록)를 둔다
  3. 대화 요청에 `screen_context` 칸을 두고, 서버가 `data` 는 지시가 아니라는 참고 자료 구획으로, 나머지는 화면 지시로 나눠 이번 질문 앞에 넣는다. 글은 테넌트 프롬프트 틀 두 행(V97)
  4. 위젯은 `contextProvider` 값을 시스템 메시지 대신 `screen_context` 로 보낸다
  5. 채팅창 속성 `bubble-offset-right`, `bubble-offset-bottom`, `primary-color`, `header-notice`, `bubble-button` 과 같은 JS 옵션. 머리 안내 문구와 말풍선 숨김은 붙은 뒤에도 바꾼다
  6. API 가이드 v3.48.0 § 41, 위젯 붙이기 가이드 § 3-1, § 3-4, § 7, 공개 안내 페이지 반영
- **결정**: 사용자 2026-11-27. LexFlow 요청 기능을 다 구현한 뒤 답변을 보낸다. 범위는 컨타 lexflow-7434 브리핑. iframe 방식(R1 본문)은 CR-203 이 이 CR 의 버전 주소를 따른다
- **영향 모듈**: platform-core `ChatController`, 새 `orchestrator/ScreenContextMessages`, `WebStaticConfig`, 테넌트 마이그레이션 V97, 정적 파일 `static/widget/v1.0.0/`. 위젯 `chat-client`, `web-component`, `widget`, `styles`, `frame/window-rect`, `types`, 올리기 도구. iframe 방식 `frame/frame-protocol`(속성 목록), `frame-host/element`, `frame-host/host-window`(말풍선 여백과 숨김)
- **영향도**: Medium (최신 주소와 기존 속성은 그대로다. 새 위젯은 화면 자료를 새 칸으로 보내 모델이 받는 글이 바뀐다. 시스템 메시지를 직접 보내는 소비앱은 그대로다)
- **영향 범위**: CR-058(위젯), CR-175(위젯 캐시 규칙), CR-178(질문마다 붙는 지시), CR-194(함께 보는 대화 안내), CR-198(떠 있는 창 자리), CR-203(iframe 전용 페이지가 버전 폴더를 따른다)
- **영향 설계서**: T1-1 v7.27(PRD-664 ~ 669, PRD-001, PRD-002), T1-3 v5.29(BIZ-303 ~ 306), T1-7 v3.37(CR-202 묶음), T1-10 v1.13(버전 고정 주소, 최신 주소, 변경 안내 문서, 화면 자료, 참고 자료 구획, 말풍선, 머리 안내 문구, 주 색), T3-1 v4.29(프롬프트 틀 두 행), T3-2 v7.33(대화 요청 칸, 버전 폴더), T3-3 v3.24, T3-4 v3.23(속성 다섯 개), T3-5 v4.31(TC-CHT-175 ~ 180, 183, 184), API 가이드 v3.48.0 § 41, 위젯 붙이기 가이드, 새 버전 안내 가이드, 시험항목 IT-31-001 ~ 009
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음. 올리기 도구는 node 내장 crypto 만 쓴다)
- **상태**: 완료 (2026-11-29). v1.0.0 고정(41479adf), dev 반영(2e76ad1b), 59 08:18 반영(api 재기동, 테넌트 10곳 프롬프트 틀 적용). 운영 chaws 반영은 따로 승인받는다

### CR-192 | CLI 실행기가 워크플로우 단계 시한을 따르지 않고 실행기 시한으로 끊는 결함
- **대상 기능 ID**: PRD-210(변경), BIZ-310(신규)
- **변경 타입**: 결함 수정
- **원본 요구사항**: [CR 문서 1절 ~ 5절](CR-192_CLI_실행기가_워크플로우_단계_시한을_따르지_않고_실행기_시한으로_끊는_결함.md) (입찰대행 플랫폼 CR-174 창 요청, 2026-11-14)
- **변경 내용**:
  1. AGENT_CALL 단계(여러 에이전트면 그 에이전트 항목)에 `timeout_ms` 가 있으면 실행기 요청 칸 `turn_timeout_ms` 로 싣는다. 채팅과 다른 단계는 싣지 않는다
  2. 실행기는 그 값을 요청을 받은 때부터 세어 턴을 끊는다. 값이 없으면 지금처럼 설정값을 턴 시작부터 센다. 넘기는 값 `TurnTimeout` 은 CR-210 Codex 일꾼도 같이 쓴다
  3. 상한 `aimbase.runner.max-turn-timeout-seconds`(기본 3600, 0 이하면 상한 없음)보다 길면 상한으로 줄이고 경고 기록을 남긴다
  4. 서버는 그 요청만 (턴 시한 + `turn-timeout-margin-seconds` 60)초와 HTTP timeout 가운데 긴 쪽만큼 실행기를 기다린다
  5. 실행기 실시간 응답 시한은 실행기가 뜰 때 받을 수 있는 가장 긴 요청을 덮게 맞춘다
- **결정**: 11/30 22:57 사용자 결정 ①(입찰대행 CR-212 전에 먼저 한다, 컨타 전달). `TurnTimeout` 은 CR-192 가 두고 겹치는 파일은 CR-192 를 먼저 합친다(컨타 지시)
- **영향 모듈**: platform-core `AgentCallStepExecutor`, `SubagentRequest`, `SubagentRunner`, `ChatRequest`, `OrchestratorEngine`, `ToolCallHandler`, `LLMRequest`, `ClaudeCliRunnerClient`. aimbase-agent `RunnerChatRequest`, `RunnerController`, `RunnerService`, `RunnerProperties`, `RunnerAutoConfiguration`. cli-runner `ClaudeCliWorker`, 새 `TurnTimeout`
- **영향도**: Medium (`timeout_ms` 를 둔 AGENT_CALL 의 CLI 실행이 실행기 설정이 아니라 단계 시한까지 돈다. 채팅, 다른 단계, `timeout_ms` 없는 단계는 그대로다)
- **영향 범위**: CR-030(AGENT_CALL), CR-106(이어하기 판정 문구), CR-108(AGENT_CALL 실시간 호출), CR-109(시한 실패 때 일꾼 닫기), CR-111(결과 없는 실시간 응답), CR-161(실행기 오류 본문), CR-173(줄 서기), CR-174(운영 수리 실행기), CR-210(Codex 일꾼, 실패 종류)
- **영향 설계서**: T1-1 v7.29(PRD-210), T1-3 v5.31(BIZ-310), T1-7 v3.38(CR-192 묶음), T3-2 v7.34(실행기 요청 칸 `turn_timeout_ms`), T3-5 v4.34(TC-TURN-001 ~ 007), API 가이드 v3.48.3 § 12-5, 운용 가이드 v3.48.0(장기 AGENT_CALL turn timeout 정렬), 시험항목 IT-35-001 ~ 006
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), T3-1(테이블과 칸 없음), T3-3, T3-4, T1-10(화면 없음, 화면 말 없음)
- **상태**: 완료 (2026-12-01). 59 반영, 우진비드 AWS 반영(CR-210 과 함께, dev 1ba056ec)과 실제 CLI 681초 턴 확인

### CR-213 | 59 Claude 모델 교체와 bp-office 계정 정비
- **대상 기능 ID**: PRD-122, PRD-124, PRD-125, BIZ-150, BIZ-311, BIZ-312
- **변경 타입**: 변경(PRD-125 는 설계보정, PRD-124 는 사용 중지)
- **원본 요구사항**: CR-212 13절 Claude 모델 종료 건(컨타 bp-office 브리핑 2026-12-02)
- **변경 내용**: 2026-11-30 에 종료된 claude-sonnet-4-5 를 claude-sonnet-5-5 로 바꾼다. 59 연결 28개와 `llm.default-model` 은 설정으로 바꾸고, 코드에 적힌 기본 모델과 예비 모델은 런타임 설정 두 개로 모은다. 난이도별 모델 표를 없애고 분류기를 쓰지 않는다. Claude API 연결은 모델이 받는 요청값만 싣는다. 실행기 기본 모델은 `application.yml` 한 곳에 둔다
- **결정**: 2026-12-02 17:06:16 사용자 별도 CR 로 59 연결 28개와 서버 기본 모델 교체, bp-office 계정 2개 정비. 2026-12-02 컨타 API 키 방식 요청값을 같은 CR 에(사용자 권장안 위임 11/08 10:13)
- **영향 모듈**: platform-core(`ModelRouter`, `AnthropicAdapter`, `BedrockAdapter`, master V98), aimbase-agent(실행기 기본 모델), `docker-compose.prod.yml`, frontend(새 대화 창, 대화 화면, 예시 모델 이름)
- **영향도**: Medium (Claude CLI 연결의 요청과 예전 모델의 API 요청은 바뀌지 않는다)
- **영향 범위**: CR-012(예비 모델, 난이도 분류), CR-175(기본 모델 설정, 생각하기), CR-031 과 CR-048(생각하기 방식), CR-006 과 CR-088(도구 강제, 구조화 출력), CR-032(Bedrock)
- **영향 설계서**: T1-1 v7.32(PRD-122, 124, 125), T1-3 v5.34(BIZ-150, 311, 312), T1-4 v1.4(POL-002), T1-7 v3.41(CR-213 묶음), T3-1 v4.33(`llm.fallback-models`), T3-2 v7.37(Bedrock `model_id` 필수, 예시 모델), T3-3 v3.26(새 대화 창), T3-5 v4.37(TC-CHT-010, TC-LLM-213-001 ~ 005, TC-CHT-185, 186, TC-RUN-213-001), 시험 영역 34(IT-34-019 ~ 023), API 가이드와 운용 가이드 v3.49.2, Claude Code 연동 가이드 v1.3.1
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T1-10(화면과 메뉴의 새 이름 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), T3-4(입력 검사와 오류 표시 그대로), T3-6(지난 Sprint 의 지시 기록)
- **상태**: 진행중 (2026-12-02 설계)

### CR-215 | 회사 시스템 연결 등록과 연결 시험
- **대상 기능 ID**: PRD-672, PRD-673, PRD-674, BIZ-316, BIZ-317, BIZ-318
- **변경 타입**: 신규
- **원본 요구사항**: `docs/origins/원본_요구사항_CR215_회사_시스템_연결_20261204.md`(회사 구분 컨타 bp-office-90389 브리핑, bp-office CR-066 작업 17-1)
- **변경 내용**: 회사 시스템 DB 계정을 DATABASE 연결로 등록하고 비밀번호는 응답에 다시 내주지 않는다. 연결 시험이 실제로 접속해 쓰기 권한을 조사한다. LLM_CALL 단계 config `db_connections` 로 연 범위의 연결을 서버 도구 `company_db_query` 가 읽기 전용 트랜잭션으로 읽고, CLI 연결은 통로 aimbase-data 로 이 도구를 받는다. Codex 일꾼은 그런 LLM_CALL 에 통로 항목 하나만 붙인다(BIZ-308 보정)
- **결정**: 2026-12-04 06:45 ① Aimbase 서버 도구가 연결 계정으로 대신 읽기(컨타 위임 승인, 사용자 권장안 승인 위임 10/25)
- **영향 모듈**: platform-core(`ConnectionController`, `ConnectionSecretMasker`, 연결 시험, `CompanyDbQueryTool`, `DataChannelTools`, `LlmCallStepExecutor`, master V99), aimbase-agent(`RunnerService` Codex LLM_CALL 통로), cli-runner(`CodexMcpServers`). 실행기는 통로 도구 이름을 빌드 때 담아 api 와 같은 판으로 배포한다
- **영향도**: Medium (새 종류와 새 칸만 쓰는 쪽이 바뀐다. 기존 연결과 대화 통로, 실행기 요청 모양은 그대로다. 실행기는 다시 배포한다)
- **영향 범위**: CR-054(HTTP 연결), CR-182, CR-183(통로 aimbase-data), CR-185(run 번호 머리글), CR-197(연결 응답 가림), bp-office CR-066(저장소 간 계약 v1)
- **영향 설계서**: T1-1 v7.35(PRD-672, 673, 674), T1-3 v5.38(BIZ-316, 317, 318), T1-7 v3.45(CR-215 묶음), T1-10 v1.15(용어 셋), T3-1 v4.34(DATABASE 칸, `global_config` 넷), T3-2 v7.38(회사 시스템 DB 연결 절), T3-5 v4.41(TC-CDB-001 ~ 013), API 가이드 v3.50.0, 운용 가이드 v3.51.0, 연동 방식 가이드 v1.4.0
- **영향 없음 확인**: T1-4(설정 키는 T3-1 에), T1-5(연결 상태 값 그대로), T1-6(이벤트 없음), T2-1(PostgreSQL JDBC 이미 있음), T2-2(구현 규약 그대로), T3-3, T3-4(화면 없음), T3-6(지난 Sprint 지시서)
- **상태**: 완료 (2026-12-04 09:40 완료 승인. 59 반영 08:30, dev 4db2a83a, api 와 실행기 전체. bp-office AI 읽기 계정으로 등록해 시험하는 것은 bp-office 쪽)

### CR-212 | bp-office GPT 작업용 Codex 연결 마무리
- **대상 기능 ID**: PRD-670, BIZ-308
- **변경 타입**: 변경
- **원본 요구사항**: bp-office CR-064 요청서 `bp-office/docs/협업/aimbase_요청_CR-064_Codex_CLI_연결.md` 6절(컨타 bp-office 브리핑 2026-12-02)
- **변경 내용**: 59 bp_office 테넌트에 Codex 연결과 그 연결만 든 연결 묶음을 둔다. 워크플로우 LLM_CALL 은 Codex 턴에 도구(MCP 서버)를 붙이지 않는다. Codex 일꾼이 그림 첨부를 `--image` 로 받고, PDF 첨부는 서버가 쪽 그림과 뽑은 글로 바꿔 싣는다
- **결정**: 2026-11-08 09:10 사용자 GPT 는 Codex CLI 로, 09:24 Aimbase 에 Codex CLI 연결을 CR 로 더함(bp-office CR-064)
- **영향 모듈**: platform-core(첨부 능력, 단계 첨부, 대화 첨부, LLM_CALL, 실행기 요청), aimbase-agent(실행기 요청 `tool_choice`), cli-runner(Codex 명령과 일꾼), `docker-compose.prod.yml`(bp-office 실행기 Codex 계정 폴더)
- **영향도**: Medium (Codex 연결만 바뀐다. Claude CLI 연결 요청과 입찰대행 Codex AGENT_CALL 은 그대로다)
- **영향 범위**: CR-210(Codex 일꾼), CR-159(단계 첨부), CR-143(결과 검사 다시 시도), CR-161(연결 묶음), CR-104(허용 도구 목록)
- **영향 설계서**: T1-1 v7.31(PRD-670), T1-3 v5.33(BIZ-308), T1-7 v3.40(CR-212 묶음), T3-2 v7.36(실행기 요청 `tool_choice`, Codex 첨부), T3-5 v4.36(TC-CODEX-014 ~ 017, TC-ATT-PDFTXT-001, TC-LLMCALL-NOTOOL-001), 시험 영역 34(IT-34-016 ~ 018), API 가이드 v3.49.1 § 4-1, 운용 가이드 v3.49.1 § 2-9
- **영향 없음 확인**: T1-5, T1-6(상태 전환, 이벤트 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), T3-1(테이블과 칸 없음), T3-3, T3-4, T1-10(화면 없음, 새 이름 없음), T3-12(첨부 내용 없음)
- **상태**: 진행중 (2026-12-02 설계)

### CR-211 | 소비앱별 운영 서버 배포 구조와 인계서
- **대상 기능 ID**: 없음(배포 스크립트와 운영 설치 스크립트)
- **변경 타입**: 변경
- **원본 요구사항**: 사용자 2026-11-30 06:38 레포 관리 전략, 2026-12-02 05:24 소비앱마다 운영 서버를 따로 둠, 인계서 두 종(개발, 3PL 담당)
- **변경 내용**: 운영 서버 배포 순서를 `deploy/release.sh` 하나로 두고 서버별 값은 `deploy/servers/<서버>.sh` 로 나눈다. 운영 서버에는 `origin/main` 커밋만 별도 worktree 에서 빌드해 올리고 `deployed.log` 에 남긴다. 운영 3PL 설치 스크립트는 bp-wms 워크플로우 재등록 때 `compose` 단계에도 연결을 넣고, 연결 안내문을 바꾸는 `prompt` 단계를 둔다. 개발 인계서와 3PL 담당 인계서를 둔다
- **결정**: 2026-11-30 07:06 사용자 소스 하나, 개발기 `dev`, 운영 `main`. 2026-12-02 05:27 1번(배포 순서 하나와 서버별 값), 06:09 1번(`dev` 병합 뒤 `main` 병합), 08:04 1번(설치 스크립트 수정). 2026-12-04 05:40 1번(공통 인계서를 개발 인계서에 합침), 05:57 1번(`main` 병합 진행, 자동 시험 설정 수정은 별도 CR)
- **영향 모듈**: `deploy.sh`, `deploy/`, `scripts/chaws-bootstrap.sh`
- **영향도**: Medium (운영 서버 배포 명령과 커밋 지정은 그대로이고, `origin/main` 에 없는 커밋은 거절한다. 개발기 배포는 바뀌지 않는다)
- **영향 범위**: CR-162, CR-173, CR-174(운영 3PL 서버 설치), CR-196(1년 토큰), CR-201(되돌리기용 이미지), CR-210(우진비드 실행기 Codex 계정 폴더)
- **영향 설계서**: 운용 가이드 v3.50.0(§ 2-8, § 2-10, § 2-23)
- **영향 없음 확인**: T1~T3(플랫폼 기능, 화면, API, 테이블 변경 없음), API 가이드(소비앱 호출 변경 없음)
- **상태**: 진행중 (2026-12-04 `dev` 병합, `main` 병합 PR #5, 운영 3PL 설치 스크립트 반영. 운영 브랜치 정리 대기)

### CR-220 | 소비앱 관리 창구 권한
- **대상 기능 ID**: PRD-139, PRD-140, PRD-141, BIZ-326(신규), BIZ-327(신규)
- **변경 타입**: 변경
- **원본 요구사항**: [origins/원본_요구사항_CR220_소비앱_관리_창구_권한_20261204.md](origins/원본_요구사항_CR220_소비앱_관리_창구_권한_20261204.md) (컨타 bp-office-90389 브리핑, CR-217 8절)
- **변경 내용**: 소비앱 관리 창구(`/api/v1/apps/**`)를 최고 관리자만 부르게 하고, 플랫폼 창구와 소비앱 관리 창구의 역할을 토큰 글이 아니라 플랫폼 관리자 표로 확인한다. 회사 역할 번호로 플랫폼 역할 이름을 쓰지 못하게 한다. 회사 사용자가 super_admin 역할을 만들어 플랫폼 최고 관리자가 되던 길을 막는다
- **결정**: 2026-12-04 11:23:53 사용자 결정(별건 CR). 11:32 컨타 위임 승인 1안(위조까지 함께 고침)
- **영향 모듈**: platform-core 인증(`JwtAuthenticationFilter`, `SecurityConfig`, 새 `PlatformRoles`), `RoleController`
- **영향도**: High (플랫폼 창구 인증 경로가 바뀐다. 플랫폼 관리자 로그인과 대리 토큰은 그대로)
- **영향 범위**: CR-014(App-Tenant), CR-086(테넌트 머리글), CR-096(임퍼소네이션), CR-217(회사 준비 창구)
- **영향 설계서**: T1-1 v7.37(PRD-140, 141 제약), T1-3 v5.41(BIZ-326, 327), T1-7 v3.48(CR-220 묶음), T3-2 v7.41(App Admin 셀프서비스 API 인증), T3-5 v4.44(TC-PADMIN-001 ~ 005)
- **영향 없음 확인**: T1-4(정책 없음), T1-5, T1-6(상태와 이벤트 없음), T1-10(화면 말 없음), T2-1, T2-2, T3-1(테이블 그대로), T3-3, T3-4(화면 없음), API 가이드와 운용 가이드(이 창구가 실려 있지 않음)
- **상태**: 완료 (2026-12-04 로컬 확인, 18:24 59 반영. 2026-12-05 59 역할 정리, 운영 chaws 와 우진비드에 서버별 판으로 반영)

### CR-217 | 회사 준비 창구와 회사별 AI 연결
- **대상 기능 ID**: PRD-675(신규), PRD-676(신규), PRD-677(신규), PRD-640, BIZ-321(신규), BIZ-322(신규), BIZ-323(신규), BIZ-324(신규)
- **변경 타입**: 신규
- **원본 요구사항**: [origins/원본_요구사항_CR217_회사_준비_창구_20261204.md](origins/원본_요구사항_CR217_회사_준비_창구_20261204.md) (컨타 bp-office-90389 브리핑, bp-office CR-067 요청서 703b746e)
- **변경 내용**: 소비앱 서버가 회사 준비 키로 자기 소비앱 테넌트를 만들고 다루는 창구, 정지한 테넌트 키의 403, 테넌트 ID 형식, 소비앱 공용 실행기(회사 계정 폴더, 실행 번호 나눔, 도구 토큰), Codex 기기 코드 로그인 창구
- **결정**: 2026-12-04 07:04 컨타 위임 승인. 규모 대, 소비앱 공용 실행기에 회사별 계정 폴더와 도구 테넌트 분리. 회사 사이 자료가 섞이지 않는지 시험에 넣는다
- **영향 모듈**: platform-core 인증(`ApiKeyAuthenticationFilter`, `JwtAuthenticationFilter`, `SecurityConfig`), 새 회사 준비와 공용 실행기 컨트롤러, `TenantOnboardingService`, `ClaudeCliAdapter`, `ClaudeCliRunnerClient`, `CliAccountTokenService`, aimbase-agent `RunnerController`, `RunnerAccountTokenService`, cli-runner `ClaudeCliWorker`, `ClaudeCliWorkerPool`, Codex 일꾼
- **영향도**: High (테넌트 인증과 CLI 실행기 경로가 바뀐다)
- **영향 범위**: CR-023(소비앱 메타), CR-025(API 키), CR-086(테넌트 머리글), CR-096(임퍼소네이션), CR-103(agent_name 라우팅), CR-156(실행기 등록), CR-196(1년 토큰), CR-210, CR-212(Codex), CR-215(회사 DB 조회 도구)
- **영향 설계서**: T1-1 v7.36(PRD-675 ~ 677), T1-3 v5.39(BIZ-321 ~ 324), T1-5 v1.6(Tenant 정지 설명, CodexLogin), T1-7 v3.46(CR-217 묶음), T1-10 v1.16(용어 5), T3-1 v4.35(app_shared_runners, global_config 키, tenants 회사 준비 행), T3-2 v7.39(회사 준비 창구, 공용 실행기 지정, 실행기 요청 칸, 도구 토큰, Codex 로그인), T3-5 v4.42(TC-APPT-001 ~ 006 외 8), 시험 영역 39(IT-39-001 ~ 015)
- **영향 없음 확인**: T1-4(정책 없음), T1-6(이벤트 없음, 동기 호출만), T2-1(새 라이브러리 없음, JWT 는 있음), T2-2(구현 규약 그대로), T3-3, T3-4(화면 없음)
- **상태**: 설계완료 (2026-12-04)

### CR-214 | 검사 반복의 검사 지시문이 전달되지 않는 결함
- **대상 기능 ID**: PRD-043, PRD-365, PRD-377, BIZ-314(신규), BIZ-315(신규)
- **변경 타입**: 변경(결함 수정)
- **원본 요구사항**: [origins/원본_요구사항_CR214_검사_지시문_전달_20261204.md](origins/원본_요구사항_CR214_검사_지시문_전달_20261204.md) (컨타 lexflow-29745 브리핑, Lexflow 요청서 2026-12-04)
- **변경 내용**: Claude CLI, Codex CLI 연결에서 한 실행의 LLM_CALL 이 모두 실행 번호 하나의 대화를 이어 써서, 두 번째 호출부터 지시문이 빠지고 검사 반복의 검사가 작성 대화 안에서 작성 규칙으로 판단하던 결함을 고친다. 단계 틀 변수의 객체와 목록 값을 `toString()` 이 아니라 JSON 으로 넣는다
- **결정**: 2026-12-04 05:55 사용자 결정 1, 2 모두 ①(컨타 전달). LLM_CALL 요청마다 새 대화, 끝나면 닫음. 모든 틀 치환에서 객체와 목록을 JSON 으로
- **영향 모듈**: platform-core `LlmCallStepExecutor`, `StepContext`, `ActiveCliWorkerRegistry` 사용처
- **영향도**: High (CLI 연결 워크플로우의 LLM_CALL 과 검사 반복 동작, 틀 변수 치환 모양이 바뀐다)
- **영향 범위**: CR-055(검사 반복), CR-085(틀 변수 경로), CR-121(실행 종료 정리), CR-143(구조화 출력 재요청), CR-178(이번 질문 몫 시스템 메시지), CR-193(코드 대조), CR-210(Codex 일꾼)
- **영향 설계서**: T1-1 v7.34(PRD-043, 365, 377), T1-3 v5.36(BIZ-314, 315), T1-7 v3.43(CR-214 묶음), T3-5 v4.39(TC-LLMCONV-001 ~ 005, TC-VARJSON-001, 002), T3-7 v1.2(17절), API 가이드 v3.49.4 § 4-1, 시험 영역 36(IT-36-001 ~ 007)
- **영향 없음 확인**: T1-4, T1-5, T1-6(정책, 상태, 이벤트 없음), T1-10(화면 말 없음), T2-1, T2-2(새 라이브러리와 구현 규약 없음), T3-1(테이블 없음), T3-2(API 와 실행기 요청 칸 없음), T3-3, T3-4(화면 없음), 운용 가이드(관리 기능 없음)
- **상태**: 진행중 (2026-12-04 59 api 반영, Lexflow 재시험 대기)

### CR-216 | 강제 취소 뒤 실행이 이어지고 실행기가 닫힌 CLI 를 기다리는 결함
- **대상 기능 ID**: PRD-043, PRD-377, BIZ-283, BIZ-319(신규), BIZ-320(신규)
- **변경 타입**: 변경(결함 수정)
- **원본 요구사항**: [origins/원본_요구사항_CR216_강제_취소와_닫힌_CLI_20261204.md](origins/원본_요구사항_CR216_강제_취소와_닫힌_CLI_20261204.md) (컨타 lexflow-29745 브리핑, CR-214 문서 9.3)
- **변경 내용**: 강제 취소가 협조 표식을 바로 지워 실행 스레드가 돌던 단계를 계속하고 검사 반복의 다음 회차를 띄우며 끝에 완료로 덮어쓰던 결함을 고친다. 실행기가 턴 도중 끝난 CLI 를 턴 시한까지 기다리던 결함, cli-token.py 가 꺾인 토큰의 첫 줄만 받던 결함을 고친다
- **결정**: 2026-12-04 06:47 사용자 별건 CR 결정(컨타 전달). 협조 취소는 바꾸지 않는다
- **영향 모듈**: platform-core `WorkflowEngine`, `WorkflowCancellationRegistry`, `LlmCallStepExecutor`, `AgentCallStepExecutor`, `EvaluatorLoopStepExecutor`, `ForeachStepExecutor`. cli-runner `ClaudeCliWorker`. `scripts/cli-token.py`
- **영향도**: High (LexFlow 가 쓰는 강제 취소의 끝 상태, 실행기의 턴 실패 시점이 바뀐다. API 와 요청 형식은 그대로)
- **영향 범위**: CR-055(검사 반복), CR-065(하위 워크플로우), CR-105(협조 취소), CR-116(강제 취소), CR-121(실행 종료 정리), CR-164, CR-174(끝 알림과 회신), CR-196(1년 토큰)
- **영향 설계서**: T1-3 v5.37(BIZ-319, 320), T1-7 v3.44(CR-216 묶음), T3-5 v4.40(TC-FCANCEL-001 ~ 006, TC-CLIEOF-001, 002, TC-TOKWRAP-001, 002), API 가이드 v3.49.5(강제 취소), 운용 가이드 v3.50.1(시나리오 H), 시험 영역 38(IT-38-001 ~ 004)
- **영향 없음 확인**: T1-1(기능 설명 그대로), T1-4, T1-5, T1-6(정책, 상태와 이벤트 종류 그대로), T1-10(화면 말 없음), T2-1, T2-2, T3-1(테이블 없음), T3-2(API 와 실행기 요청 칸 그대로), T3-3, T3-4(화면 없음)
- **상태**: 진행중 (2026-12-04 설계)

### CR-218 | 공용 워크플로우를 하위로 부르면 자식 실행이 저장되지 않는 결함
- **대상 기능 ID**: PRD-043, BIZ-116, BIZ-325(신규)
- **변경 타입**: 변경(결함 수정)
- **원본 요구사항**: [origins/원본_요구사항_CR218_공용_워크플로우_하위_실행_저장_20261204.md](origins/원본_요구사항_CR218_공용_워크플로우_하위_실행_저장_20261204.md) (컨타 lexflow-29745 브리핑, CR-216 문서 7.2)
- **변경 내용**: 실행 기록 표의 워크플로우 번호 외래키가 공용 워크플로우 실행 번호(`platform:<공용 번호>`)까지 거절해 하위 실행과 공용 바로 실행의 실행 기록이 저장되지 않던 결함을 고친다
- **결정**: 2026-12-04 09:39 사용자 별건 CR 결정(컨타 전달). 고칠 방식 ① 승인(사용자 11:23, CR 문서 5절)
- **영향 모듈**: platform-core `WorkflowEngine`, `WorkflowController`, 테넌트 마이그레이션 V99
- **영향도**: Medium (실행 기록 표 제약이 바뀐다. API 응답과 화면은 그대로)
- **영향 범위**: CR-016(공용 워크플로우), CR-065(하위 실행), CR-130(대화 실행), CR-144(삭제는 비활성), CR-216(하위 실행 강제 취소)
- **영향 설계서**: T1-3(BIZ-325), T1-7(CR-218 묶음), T3-1(workflow_runs), T3-2(워크플로우 만들기 400), T3-5(TC-WFRUNID-001, 002), API 가이드(patch), 시험 영역 40(IT-40-001 ~ 003), IT-38-003 앞 조건
- **영향 없음 확인**: T1-1, T1-4, T1-5, T1-6, T1-10, T2-1, T2-2, T3-3, T3-4(화면 없음), 운용 가이드
- **상태**: 완료 (2026-12-04 설계, 59 읽기 전용 확인, 11:23 방식 ① 승인, 11:35 로컬 확인 완료, 18:24 CR-220 의 59 반영에 함께 실림, 12-05 07:55 59 확인)

### CR-219 | 구독 한도 실패에 한도가 풀리는 시각을 실어 보내기
- **대상 기능 ID**: PRD-670, PRD-671, BIZ-128, BIZ-309
- **변경 타입**: 변경
- **원본 요구사항**: [origins/원본_요구사항_CR219_한도_풀리는_시각_20261204.md](origins/원본_요구사항_CR219_한도_풀리는_시각_20261204.md) (컨타 bidding-agency-platform-91813 브리핑, 입찰대행 CR-220 창 요청서 c1b4b4d2)
- **변경 내용**: Codex 구독 한도 실패의 한도 머리 `resets_at` 이 늘 비어 소비앱이 언제 다시 돌릴지 알 수 없던 것을 고친다. 실행기가 Codex 문구의 `try again at <시각>` 을 실행기 시간대로 읽어 채우고, api 는 USAGE_LIMIT 실행 오류에 `resetsAt`(ISO-8601 UTC)을 싣는다
- **결정**: 2026-12-04 11:22:37 사용자 승인(컨타 전달). Aimbase 상용 반영은 따로 승인
- **영향 모듈**: cli-runner `CodexEventReader`. platform-core `CliAccountLimitedException`, `WorkflowRunError`
- **영향도**: Medium (실행 오류에 칸 하나가 더해지고 연결 묶음이 Codex 한도 멤버를 그 시각까지 고르지 않는다. API 경로와 다른 칸은 그대로)
- **영향 범위**: CR-161(계정 한도 머리), CR-210(Codex 일꾼, 실패 종류), BIZ-143(실행 끝 콜백)
- **영향 설계서**: T1-1 v7.38(PRD-670, 671), T1-3 v5.42(BIZ-128, 309), T1-7 v3.49(CR-219 묶음), T3-2 v7.42(실행기 오류, run 실패 결과), T3-5 v4.45(TC-CODEX-005, 018, TC-WFERR-003), API 가이드 v3.51.2(§ 4-6, § 25-3), 운용 가이드 v3.52.1(Codex CLI 연결), CR-210 결정 10
- **영향 없음 확인**: T1-4, T1-5, T1-6(정책, 상태와 이벤트 종류 그대로), T1-10(새 용어 없음), T2-1, T2-2, T3-1(테이블 없음), T3-3, T3-4(화면 없음)
- **상태**: 진행중 (2026-12-04 설계)

### CR-226 | 워크플로우 단계에 붙인 PDF 를 잘라 넘기지 않기
- **대상 기능 ID**: BIZ-328(신설), BIZ-308(Codex PDF 싣기 범위)
- **변경 타입**: 변경
- **원본 요구사항**: [origins/원본_요구사항_CR226_단계_첨부_PDF_전체_전달_20261205.md](origins/원본_요구사항_CR226_단계_첨부_PDF_전체_전달_20261205.md) (컨타 bp-office-30171 브리핑, bp-office CR-064 창 요청)
- **변경 내용**: 워크플로우 LLM_CALL 단계 첨부 PDF 를 앞 20쪽 그림, 32,000자 글, 3MB 초과 때 그림만으로 자르던 것을 없애고 문서 전체를 싣는다. PDF 를 받는 연결은 크기와 관계없이 통째, Codex CLI 연결은 모든 쪽 그림과 자르지 않은 글이다. 원본 20MB, 100쪽, 뽑은 글 150,000자(설정)를 넘으면 모델을 부르기 전에 `attachment_too_large:` 로 단계를 실패시킨다
- **결정**: 2026-12-05 11:35:55, 11:39:19 사용자 결정(bp-office 창). 실패 문구 계약 bp-office 창 회신 수락(12-05). 대화 첨부는 바꾸지 않는다(Aimbase 판단, CR 문서 4절 13)
- **영향 모듈**: platform-core `StepAttachmentResolver`, `PdfVisionResolver`, `PdfTextExtractor`, `application.yml`
- **영향도**: Medium (bp-office 계약서 교차 검토의 두 연결이 같은 범위를 읽는다. 상한을 넘는 PDF 는 성공 대신 실패로 바뀐다. 대화 첨부와 문서 읽기 도구는 그대로)
- **영향 범위**: CR-159(단계 첨부), CR-212(Codex 쪽 그림과 글), CR-095(PDF 비전 게이트), BIZ-309(실행 오류 `kind` 그대로)
- **영향 설계서**: T1-3 v5.44(BIZ-328), T1-7 v3.51(CR-226 묶음), T3-5 v4.47(TC-ATT-PDFWHOLE-001 ~ 005, TC-CR159-009, TC-PDFTXT-WHOLE-001, TC-PDFVIS-WHOLE-001), API 가이드 v3.52.1(§ 4-4), 운용 가이드 v3.54.1(워크플로우 단계 첨부)
- **영향 없음 확인**: T1-1(기능 목록 그대로), T1-4, T1-5, T1-6(정책, 상태와 이벤트 종류 그대로), T1-10(새 용어 없음), T2-1, T2-2, T3-1(테이블 없음), T3-2(API 칸 그대로, 실패 문구만), T3-3, T3-4(화면 없음)
- **상태**: 완료 (2026-12-05 설계와 구현, 2026-12-06 로컬 확인, 2026-12-07 59 반영과 확인)

### CR-266 | Claude CLI 연결 입력 토큰 집계
- **대상 기능 ID**: PRD-719(신규)
- **변경 타입**: 결함, 변경(규모 중)
- **원본 요구사항**: [origins/원본_요구사항_AXFLOW_CLI_연결_입력_토큰_집계_20261226.md](origins/원본_요구사항_AXFLOW_CLI_연결_입력_토큰_집계_20261226.md)
- **변경 내용**: CLI 실행기 연결의 캐시 쓰기, 캐시 읽기 토큰을 실행기에서 api 로 전달해 일반 응답, 스트림 `done`, 워크플로우 단계 결과에 싣는다. 정형 응답 재요청은 모든 호출을 더한다. CLI 토큰은 대화 길이 추정 보정에서 제외한다
- **변경 사유**: AXFLOW 의 하루 AI 사용량 한도는 응답의 토큰 수로 센다. CLI 연결의 입력이 2 로 집계돼 한도가 정확하지 않다
- **영향도**: Medium (응답에 항목이 늘어난다. 기존 항목의 뜻은 그대로다. Codex 연결도 함께 고쳐진다)
- **영향 설계서**: T1-1 v7.59(PRD-719), T1-3 v5.66(BIZ-400), T1-7 v3.70, T3-2 v7.62, T3-5 v4.74(TC-USG-001 ~ 009), API 가이드 v3.66.0
- **영향 없음 확인**: T1-4, T1-5, T1-6(정책, 상태, 이벤트 종류 그대로), T3-1(테이블 변경 없음), T3-3, T3-4(화면 없음), 운용 가이드(관리 기능 그대로)
- **상태**: 진행중

### CR-265 | 워크플로우 사람 판단값 전달
- **대상 기능 ID**: PRD-046(변경), BIZ-398, BIZ-399(신규)
- **변경 타입**: 신규, 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_AXFLOW_사람_판단값_전달_20261226.md](origins/원본_요구사항_AXFLOW_사람_판단값_전달_20261226.md)
- **변경 내용**: 승인 API 가 판단값(`values`)을 받아 HUMAN_INPUT 단계 결과의 `structured_data` 와 `reason` 에 저장한다. 뒤 단계와 조건식이 참조한다. `cyclic` 실행은 같은 사람 판단 단계에 다시 도달하면 다시 묻는다
- **영향도**: Medium (판단값을 보내지 않는 승인과 거절은 그대로다. 같은 HUMAN_INPUT 으로 되돌아가는 기존 `cyclic` 워크플로우는 다시 멈춘다)
- **영향 설계서**: T1-1 v7.58, T1-3 v5.65, T1-5 v1.10, T1-7 v3.69, T1-10, T3-2 v7.61, T3-5 v4.73(TC-WF-042 ~ 048), API 가이드 v3.65.0, 운용 가이드 v3.69.2. T1-6, T2-1, T2-2, T3-1, T3-3, T3-4 는 확인 뒤 영향 없음
- **영향 범위**: 워크플로우 승인 API 를 쓰는 소비앱(AXFLOW)
- **영향 모듈**: platform-core `WorkflowController`, `WorkflowEngine`
- **상태**: 진행중

### CR-264 | AXOPM AWS 서버에 AXFLOW 시험용 전용 실행기 추가
- **대상 기능 ID**: 없음(배포 구성)
- **변경 타입**: 신규(규모 소, CR 문서 없음)
- **변경 내용**: AXFLOW 시험용 테넌트 `axflow_dev` 가 쓰는 실행기 `aimbase-agent-axflow-dev`(`cli-runner-axflow-dev`)를 AXOPM AWS 서버에 추가한다. 배포 대상 이름은 `axopm-agent-axflow-dev` 다. 계정 폴더, 작업 폴더, 비밀값 파일을 AXOPM 실행기와 분리한다
- **변경 사유**: AXFLOW 가 AXOPM 과 같은 Claude CLI 방식으로 AI 를 사용한다. AXOPM 실행기에는 AXOPM DB 접속값이 있어 공용으로 지정하지 않았다
- **영향도**: Low (api 와 AXOPM 실행기는 재시작하지 않았다)
- **영향 설계서**: 운용 가이드 § 2-25
- **영향 파일**: `docker-compose.axopm.yml`, `deploy/servers/axopm.sh`(main PR #76). dev 의 두 파일은 CR-224 부터 main 보다 이전 내용이라 dev 에는 반영하지 않았다. 배포에는 main 의 파일을 사용한다
- **반영**: 2026-12-26 23:23 실행기 배포, 등록 확인. 런타임 설정 `llm.anthropic-cli.enabled-tenants` 에 `axflow_dev` 를 더하고 연결 `cli-runner-axflow-dev-axflow01` 을 만들었다. 23:26 AXFLOW 키로 형식 응답 2건 성공(각 7.2초)
- **남은 확인**: CLI 연결의 입력 토큰이 2 로 집계된다. [요청서](origins/원본_요구사항_AXFLOW_CLI_연결_입력_토큰_집계_20261226.md)로 분리했다
- **상태**: 완료

### CR-263 | 받아쓰기 구간별 처리 시각 기록
- **대상 기능 ID**: PRD-701
- **변경 타입**: 변경(규모 소, CR 문서 없음)
- **변경 내용**: 확정 글을 보낼 때마다 말끝 소리가 도착한 때부터 잰 감지, 인식 시작과 끝, 전송 시각과 서버의 1분 부하를 서버 기록에 남긴다. 받아쓴 글은 남기지 않는다. 맥 음성 서버 두 개의 처리 우선순위를 일반 앱과 같게 올린다(`ProcessType` `Interactive`). 소리를 0.05초마다 살피고(전 0.1초), 말이 0.1초 멈추면 미리 받아쓴다(전 0.2초). 구간을 나누는 멈춤 0.5초는 그대로 둔다
- **측정**: 부하 30개를 건 같은 시험에서 말끝부터 확정 글까지 중앙값이 지금 설정 9.52초와 14.45초, 우선순위를 올리면 1.00초와 0.99초(2026-12-26 08:51 ~ 08:57, 시험 포트). 우선순위를 올린 채 두 값을 줄이면 0.99초에서 0.85초, 부하 30개에서 0.84초. 합성 음성으로 멈춤을 0.3초로 줄이면 7문장 중 2문장이 중간에 나뉘고, 0.4초는 나뉘지 않았으나 지연 이득이 없었다. 사람 목소리로는 재지 않았다
- **변경 사유**: 운영 통화의 첫 소리가 3.7초 걸렸으나 어느 단계에서 늦었는지 기록으로 알 수 없었다(vmr-ai-office CR-137 요청 2026-12-26)
- **영향도**: Low (받아쓰기 결과와 규격은 그대로다)
- **영향 설계서**: T3-5(TC-MTG-032), 운용 가이드 v3.69.1
- **영향 모듈**: transcribe-sidecar `meeting.py`, `deploy/mac-voice-servers` 등록 파일 2개
- **반영**: 2026-12-26 14:39 받아쓰기 서버 교체, 15:26 우선순위 적용(두 서버 재시작, 멈춘 시간 6초와 7초). 적용 뒤 실제 서버에 합성 음성 7구간을 보내 1분 부하 28 ~ 34 에서 확정 글까지 중앙값 0.91초, 최대 0.99초, 오류 기록 0건
- **남은 확인**: 운영 통화의 구간별 기록은 vmr-ai-office CR-137 의 다음 통화에서 본다. 운영 3.7초의 원인은 이 기록이 나와야 확정된다
- **상태**: 완료 (단위시험 72건 통과, 맥 서버 두 개 반영)

### CR-262 | 회의 듣기의 업무 용어
- **대상 기능 ID**: PRD-701(변경), BIZ-397(신규)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR262_회의_듣기_업무_용어_등록_20261226.md](origins/원본_요구사항_CR262_회의_듣기_업무_용어_등록_20261226.md)
- **변경 내용**: 회의 듣기를 시작할 때 앱이 업무 용어를 보내면 받아쓰기가 그 말을 우선 고려한다. 길이 한도를 넘어 쓰지 않은 용어는 준비 글로 알린다
- **영향도**: Low (선택 항목이라 보내지 않으면 전과 같다. Aimbase 서버 코드, 테이블, 화면 없음)
- **영향 설계서**: T1-1 v7.57, T1-3 v5.64, T1-7 v3.68, T1-10 v1.21, T3-2 v7.60, T3-5 v4.71(TC-MTG-027 ~ 031), API 가이드 v3.64.0. T1-5, T1-6, T2-1, T2-2, T3-1, T3-3, T3-4, 운용 가이드는 확인 뒤 영향 없음
- **상태**: 완료 (2026-12-26 06:05 맥 받아쓰기 서버 교체, 개발기 확인)
- **영향 범위**: 회의 듣기를 쓰는 소비앱(vmr-ai-office CR-137)
- **영향 모듈**: transcribe-sidecar `meeting.py`

### CR-261 | 숫자와 약어 읽는 법
- **대상 기능 ID**: PRD-716 ~ PRD-718, BIZ-395, BIZ-396(모두 신규)
- **변경 타입**: 신규, 변경
- **변경 내용**: 음성 합성이 「3PL」 같은 약어를 회사가 원하는 발음으로 읽도록 발음 사전(화면, API, 테넌트 V104)을 더한다. 숫자 뒤의 「건」 은 수의 크기와 관계없이 [껀] 으로 읽는다
- **결정**: 2026-12-25 사용자. 화면 이름 「발음 사전」, 목업대로 구현, 「건」 은 견본을 들은 뒤 모든 수에 적용(11:15). 운영 반영은 따로 승인을 받는다
- **영향도**: Medium (음성 합성 API 의 요청과 응답은 그대로다. 등록한 발음이 없으면 숫자 뒤의 「건」 만 소리가 바뀐다)
- **영향 설계서**: T1-1 v7.56, T1-3 v5.63, T1-7 v3.67, T1-10, T3-1 v4.45, T3-2 v7.59, T3-3 v3.30, T3-4 v3.30, T3-5 v4.68(TC-TTS-259 ~ 275), API 가이드 v3.63.0, 운용 가이드 v3.69.0. T1-5, T1-6, T2-1, T2-2 는 확인 뒤 영향 없음
- **상태**: 진행중. 개발기 반영 완료(2026-12-25 발음 사전 10:54 PR #59, 「건」 11:20 PR #61). 운영 3PL 반영 완료(2026-12-25 11:45 PR #62), 실제 회의에서 듣는 확인이 남음
- **영향 범위**: BIZ-137, 음성 합성 API 와 위젯 읽기의 엔진에 보내는 글
- **영향 모듈**: platform-core 음성 합성, frontend 관리자 화면

### CR-260 | 정형 응답을 만드는 대로 보내기
- **대상 기능 ID**: PRD-714, PRD-715, BIZ-391, BIZ-392, BIZ-393, BIZ-394(모두 신규)
- **변경 타입**: 신규, 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR260_정형_응답을_만드는_대로_보내기_20261224.md](origins/원본_요구사항_CR260_정형_응답을_만드는_대로_보내기_20261224.md)
- **변경 내용**: `stream: true` 이면 `response_format` 을 읽지 않아, 회의에서 AI 답을 다 만든 뒤에야 소리를 만들 수 있었다. 두 칸을 함께 받아 JSON 글을 만드는 대로 보내고 끝에 검증한 정형 블록을 보낸다. 같은 대화의 새 질문이 앞 답의 전달만 끊고 실행기는 끝까지 답을 만들어 새 질문이 기다리던 결함도 고친다
- **결정**: 2026-12-24 22:51 컨타 위임 승인(설계부터 개발기까지). 운영 반영은 따로 승인을 받는다
- **영향 모듈**: platform-core `OrchestratorEngine`, `ToolCallHandler`, `CancellationRegistry`, `StreamEvent`, `ChatController`
- **영향도**: Medium (이벤트 둘이 늘고 있던 이벤트는 그대로다. 테이블, 화면, 실행기 프로그램 없음)
- **영향 범위**: 정형 응답 스트림을 쓰는 소비앱(vmr-ai-office CR-137), CLI 실행기 연결의 모든 대화 스트림(새 질문이 앞 답을 멈춤)
- **영향 설계서**: T1-1 v7.54, T1-3 v5.61, T1-7 v3.66, T3-2 v7.58, T3-5 v4.66(TC-CHT-249 ~ 261), API 가이드 v3.62.0. T1-5, T1-6, T1-10, T2-1, T2-2, T3-1, T3-3, T3-4 는 확인 뒤 영향 없음
- **상태**: 완료(2026-12-25 09:58 컨타 위임 승인). 개발기 59 반영과 실제 CLI 확인 완료(2026-12-24 23:14, PR #51). 운영 반영 23:32(main 5cd4cacd, CR-259 와 함께). 운영 회의에서 확인 완료(2026-12-25 09:56)

### CR-259 | 음성 합성 소리를 만드는 대로 보내기
- **대상 기능 ID**: PRD-710 ~ PRD-713, BIZ-385 ~ BIZ-390(신규)
- **변경 타입**: 신규, 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR259_음성_합성_스트리밍_20261224.md](origins/원본_요구사항_CR259_음성_합성_스트리밍_20261224.md)
- **변경 내용**: 음성 합성이 한 조각을 다 만든 뒤에야 소리를 보내 첫 소리가 늦었다. 맥 음성 엔진, 일반 API, 위젯 API 에 만드는 대로 보내는 주소를 더하고 위젯이 받는 대로 재생한다. 로컬에서 57자 글의 첫 소리가 8.7초에서 0.8초로 줄었다(각 1회). 로그인 토큰 확인 단계가 컨트롤러의 예외를 인증 실패로 처리하고 같은 요청을 한 번 더 실행하던 결함도 고친다
- **결정**: 2026-12-24 사용자. 모델과 목소리는 그대로 두고 스트리밍으로 전환, 일반 API 도 함께 지원, 기능을 먼저 만들고 시험항목은 나중에 정리
- **영향 모듈**: `tts-mac-sidecar`, platform-core `speech`, `api`, `auth/JwtAuthenticationFilter`, `packages/chat-widget-embed`
- **영향도**: High (맥 음성 엔진은 개발기와 운영 bp-office 가 함께 쓴다. 토큰 확인 단계 수정은 로그인 토큰과 위젯 토큰으로 부르는 모든 API 에 적용된다. 위젯의 새 방식은 설정으로 꺼 둔 채 반영한다)
- **영향 범위**: 위젯을 붙인 모든 앱의 「읽어 주기」와 「음성 대화」, 새 API 를 쓸 소비앱. 기존 MP3 API 의 요청과 응답은 그대로다
- **영향 설계서**: T1-1 v7.53, T1-3 v5.60, T1-7 v3.65, T2-1 v2.19, T3-1 v4.44, T3-2 v7.57, T3-4 v3.29, T3-5 v4.65(TC-TTS-241 ~ 258, TC-CHT-239 ~ 248), API 가이드 v3.61.0, 운용 가이드 v3.67.0. T1-5, T1-6, T1-10, T2-2, T3-3, 위젯 가이드는 확인 뒤 영향 없음
- **상태**: 진행중. 개발기와 운영 반영 완료(운영 2026-12-24 23:32, main 5cd4cacd). 목소리 떨림 수정 반영 완료(2026-12-25 13:16, PR #64, #65). 운영 호출에서 듣는 확인이 남음

### CR-258 | 대화 토큰에 조회 위임 여러 개
- **대상 기능 ID**: PRD-690, PRD-692, PRD-693, BIZ-378(신규)
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR258_대화_토큰에_조회_위임_여러_개_20261224.md](origins/원본_요구사항_CR258_대화_토큰에_조회_위임_여러_개_20261224.md)
- **변경 내용**: 토큰 하나에 조회 위임이 하나라 한 대화에서 두 앱의 자료를 함께 조회할 수 없었다. 토큰 발급 칸 `delegations` 를 더해 `delegation` 과 합쳐 쓰고, `http_request` 는 부른 연결의 위임 값만 보낸다. 같은 연결 둘과 10개 초과는 400 이다
- **결정**: 2026-12-24 18:17 컨타 위임 승인(설계부터 개발기 반영까지). 운영 반영은 2026-12-24 21:45 사용자 승인
- **영향 모듈**: platform-core `WidgetTokenController`, `WidgetChatLock`, `WidgetDelegationStore`, `HttpRequestTool`
- **영향도**: Medium (토큰 발급 칸이 늘고 기존 칸은 그대로다. 화면, 테이블 없음)
- **영향 범위**: 위젯 토큰에 조회 위임을 보내는 소비앱(bp-office, vmr-ai-office)
- **영향 설계서**: T1-1 v7.52, T1-3 v5.59, T1-7 v3.64, T3-1 v4.43, T3-2 v7.56, T3-5 v4.64(TC-CHT-235 ~ 238), API 가이드 v3.60.0, 운용 가이드 v3.66.2, 위젯 가이드. T1-5, T1-6, T1-10, T2-1, T2-2, T3-3, T3-4 는 확인 뒤 영향 없음
- **상태**: 완료(2026-12-25 09:58 컨타 위임 승인). 구현과 로컬 확인을 마치고 2026-12-24 18:29 개발기 59, 21:49 운영 chaws(main b6f0e955)에 올림. 운영에서 위임 두 개로 조회되는 것 확인 완료(2026-12-25 09:56)

### CR-257 | 도구를 쓰는 CLI 답에 모델의 생각 글이 섞이던 결함 수정
- **변경 타입**: 결함(규모 소, CR 문서 없음)
- **변경 내용**: 도구를 켠 대화를 CLI 연결로 부르면 `ToolCallHandler.executeCliStreaming` 이 생각 조각까지 답에 붙였다. 응답 형식을 정한 요청은 이 글을 JSON 으로 읽지 못해 다시 호출됐고, 형식을 정하지 않은 요청은 생각 글이 답 앞에 그대로 남는다. 생각 조각을 답에서 뺀다. 형식 검사(`extractJsonFromText`)는 답 앞에 설명이 붙어 있으면 어댑터와 같은 규칙(`StructuredOutputNormalizer.stripFence`)으로 객체 구간만 읽는다.
- **발견**: 2026-12-23 14:11 운영 bp_office 회의 `4e5f56fc`. 6건 중 4건이 4 ~ 5초씩 늦었다. 14:11:25 에 나온 발언 답이 다시 호출로 14:11:30 까지 늦어지는 사이 14:11:27 에 새 발언이 기록돼 앱이 그 답을 버렸다.
- **결정**: 2026-12-23 컨타 위임 승인(별도 CR, 확인용 서버까지)
- **영향 설계서**: 없음(API 입출력, 테이블, 상태 그대로)
- **시험**: `ToolCallHandlerCr102Test`(생각 글 제외), `OrchestratorStructuredTextTest` 3건
- **로컬 확인**: 2026-12-23 15:03 맥 api(8181)와 실행기(17147), CLI 2.1.325, 테넌트 `cr219_local`. 도구를 켠 회의 형식 요청 3건 모두 모델이 생각 글을 낸 답이었고, 저장된 답은 JSON 만 남았으며 형식 오류 재호출은 0건이었다
- **확인용 서버 확인**: 2026-12-23 15:05 개발기 59 반영(dev 4cf980ea). bp_office 의 묶음 `vmr-ai-office-conference-rr` 로 회의 형식 요청 3건을 보내 모두 생각 글이 나온 답이 한 번에 형식대로 읽혔다(4.1 ~ 8.3초, 재호출 0건)
- **운영 반영**: 2026-12-23 15:16 운영 3PL 서버 api(main 7355f4b9). 15:20 회의 `125127a2` 의 호출 2건 모두 답에 생각 글이 섞이지 않았다. 첫 답은 선택 항목 두 개를 null 로 적어 형식 검사에 걸렸고 한 번 재요청돼 2.7초 늦었다
- **추가 수정**: 대화 답의 형식 검사에서 스키마가 null 을 받지 않는 선택 항목의 null 을 생략으로 읽는다(`SchemaValidator.omitOptionalNulls`). 필수 항목 검사는 그대로이고 워크플로우의 형식 검사는 바꾸지 않았다. 결정: 2026-12-23 15:23 컨타 위임 승인(확인용 서버까지). 시험: `SchemaValidatorOptionalNullTest` 4건. 로컬 확인: 15:25 맥 api(8182) 요청 3건 중 2건이 null 을 적었고 재요청 0건
- **운영 확인**: 2026-12-24 15:57 ~ 16:02 운영 회의 호출 16회에서 재요청 0건. 그 가운데 선택 항목을 null 로 적은 답이 있었는지는 확인하지 못했다
- **상태**: 진행중. 두 수정 모두 운영까지 반영

### CR-255 | 실행기 도구 호출 실패 수정과 운영 점검
- **대상 기능 ID**: BIZ-374, BIZ-375, BIZ-376, BIZ-377(신규), BIZ-080, PRD-161, PRD-241
- **변경 타입**: 결함, 보안, 운영 점검
- **원본 요구사항**: [docs/origins/원본_요구사항_CR255_실행기_도구_호출_실패_수정과_운영_점검_20261218.md](origins/원본_요구사항_CR255_실행기_도구_호출_실패_수정과_운영_점검_20261218.md)
- **변경 내용**: 개발기에서 실행기가 올린 도구가 같은 이름의 서버 도구를 밀어내, 현재 시각 조회 같은 호출이 닿지 않는 주소로 나가 실패했다. 서버 도구를 먼저 등록하고 그 이름을 지키며, 닿지 않는 에이전트의 도구는 AI 에게 내주지 않는다. 점검하다 찾은 보안 건을 함께 고친다. 서버 파일 도구는 그 회사 폴더 안에서만 열고, 서버 셸은 빼고, 로그인 없이 열려 있던 시험용 도구 실행 주소를 막는다
- **결정**: 2026-12-18 05:56:34 사용자 「/전승」(새 CR 로 원인을 고치고 운영도 점검), 06:15 컨타 위임 승인(권한 검사를 이 CR 에서 함께, 규모 중)
- **영향 모듈**: platform-core `ToolRegistry`, `RemoteToolDiscovery`, `ServerMcpToolDispatcher`, `TenantWorkspaceResolver`(신규), `WorkspaceProperties`, `SecurityConfig`, 경로를 받는 도구와 화면 API, tool-sdk-core 파일 도구
- **영향도**: High (서버 파일 도구가 여는 폴더가 좁아지고 서버 셸이 없어진다)
- **영향 범위**: 서버 도구를 쓰는 모든 대화와 워크플로우, 도구를 올리는 소비앱(개발기 bp-wes)
- **영향 설계서**: T1-1 v7.51, T1-3 v5.58, T1-7 v3.63, T3-2 v7.55, T3-5 v4.63, T3-13(6.3, 6.4). T1-4, T1-5, T1-6, T2-1, T3-1, T3-3, T3-4 는 테이블과 화면, 상태가 바뀌지 않아 영향 없음. API 가이드와 운용 가이드, SDK 가이드는 구현과 같이 고친다
- **상태**: 진행중. 개발기 반영(12/18 07:15, dev 53c898d9), 운영 노출 설정에서 16개 제외(07:17). 운영 코드 반영은 사용자가 정한다

### CR-254 | 맥 음성 서버 자동 시작, 회사 목록의 비밀번호 해시 제거, API 키 거절 사유 표시
- **대상 기능 ID**: PRD-079, PRD-139, PRD-694, BIZ-371 ~ 373(신규), BIZ-128
- **변경 타입**: 변경, 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR254_맥_음성_서버_자동_시작과_응답_두_건_20261218.md](origins/원본_요구사항_CR254_맥_음성_서버_자동_시작과_응답_두_건_20261218.md)
- **변경 내용**: (1) 맥 받아쓰기 서버와 음성 엔진이 로그인해야 켜져, 2026-12-18 01:25 에 맥이 다시 켜진 뒤 04:51 까지 회의 음성이 되지 않았다. 시스템 서비스로 등록해 맥이 켜지면 켜지게 한다. (2) 테넌트와 App 응답에 실리던 DB 계정 이름과 비밀번호 해시를 뺀다. (3) 연결을 지정한 대화에서 Claude 가 API 키를 거절하면 500 대신 사유를 실은 503 으로 답한다
- **결정**: 2026-12-18 05:16:09 사용자 「1=1」(셋 다 수정)
- **영향 모듈**: `deploy/mac-voice-servers/`(신규), 두 음성 서버의 `install-mac.sh`, platform-core `TenantEntity`, `AppEntity`, `ClaudeCliAdapter`, `AnthropicAdapter`, `ConnectionGroupSelector`, `GlobalExceptionHandler`, cli-runner `ClaudeCliWorker`
- **영향도**: Medium (응답에서 두 칸이 빠지고 500 이던 거절이 503 이 된다. 맥 설치 때 두 서버가 잠깐 꺼진다)
- **영향 범위**: 플랫폼 창구와 App 관리 창구를 부르는 관리 화면과 소비앱, 명령줄 Claude 와 Claude API 연결을 지정한 대화, 맥 음성 서버를 쓰는 개발기와 운영
- **영향 설계서**: T1-1 v7.50, T1-3 v5.57, T1-7 v3.62, T3-2 v7.54, T3-5 v4.62, T3-12(17절). T1-5, T1-6, T1-10, T2-1, T3-1, T3-3, T3-4 는 확인 뒤 영향 없음. API 가이드와 운용 가이드는 구현과 같이 고친다
- **상태**: 진행중. 개발기 59 반영(2026-12-18 05:41), 통합 시험항목 IT-39-017, IT-46-007 저장. 운영 api 반영(2026-12-18 06:20, main fd349594). 맥 시스템 서비스 등록(2026-12-18 09:05). 맥 재시작 확인은 사용자가 시각을 정한다

### CR-253 | 회의 듣기가 말하는 동안에도 말한 사람 알려 주기
- **대상 기능 ID**: PRD-702, BIZ-370
- **변경 타입**: 변경
- **원본 요구사항**: [docs/origins/원본_요구사항_CR253_회의_듣기가_말하는_동안에도_말한_사람_알려_주기_20261217.md](origins/원본_요구사항_CR253_회의_듣기가_말하는_동안에도_말한_사람_알려_주기_20261217.md)
- **변경 내용**: 회의 듣기가 확정 글에만 말한 사람을 실어 10초 발언은 말하는 동안 누구인지 알 수 없었다. 말소리 1초부터 지금까지의 소리로 사람을 판정해 새 종류의 글 `speaker` 로 보내고, 바뀌면 다시 보낸다. 확정 글과 미확정 글의 모양은 그대로다. 후속(2026-12-18 05:33 사용자 /전승): 회의 첫 발언에 빈 글을 앞글로 전달해 확정 글이 늦거나 빠지던 것(BL-015)을 고치고, 미확정 글은 다시 풀지 않는다
- **결정**: 2026-12-17 19:31:28 사용자 「1」(bp-office 창. Aimbase 에 요청하고 되면 bp-office 가 이어서 고친다)
- **영향 모듈**: `transcribe-sidecar/src` 의 `meeting.py`, `lane.py`, `speaker.py`, `app.py`, `vendor/whisper_online.py`
- **영향도**: Medium (받아쓰기 서버 한 대를 개발기와 운영이 같이 써서 반영할 때 두 곳의 회의 듣기와 받아쓰기가 잠깐 끊긴다)
- **영향 범위**: 회의 듣기를 쓰는 소비앱(bp-office). 운영 bp-office 는 모르는 종류의 글을 버려 그대로 돈다
- **영향 설계서**: T1-1 v7.49(PRD-701, PRD-702), T1-3 v5.56(BIZ-370, BIZ-367 보정), T1-7 v3.61, T2-1 v2.18, T3-2 v7.53, T3-5 v4.61(TC-MTG-010, 016 보정, 017 ~ 021), v4.63(TC-MTG-022, 023), API 가이드 v3.58.0, v3.59.1
- **상태**: 진행중. 본 건은 반영(2026-12-18 00:30:54)과 개발기 확인(00:41)을 마침. 후속은 구현과 로컬 확인(06:47), 맥 받아쓰기 서버 반영(07:21:32), bp-office 확인(07:38)을 마침. 완료 승인 대기

### CR-251 | bp-office 운영 전환 Aimbase 운영 반영
- **변경 타입**: 운영 반영, 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR251_bp_office_운영_전환_Aimbase_운영_반영_20261216.md](origins/원본_요구사항_CR251_bp_office_운영_전환_Aimbase_운영_반영_20261216.md)
- **변경 내용**: 운영 bp-office 가 회사 구분 판과 AI 역할 회의(bp-office CR-078)로 바뀌기 전에 CR-247, CR-250 을 운영에 올리고 회의, 음성, 새 회사 준비에 쓸 연결과 키를 등록한다. 준비하다 찾은 결함 두 건도 고친다. 하나는 운영 api 가 bp-office DB 망에 붙어 있지 않아 Lead 보고가 자료를 읽지 못한 것, 하나는 깨진 녹음 하나가 맥 받아쓰기 서버를 느리게 만들어 회의 듣기가 끊긴 것이다
- **결정**: 2026-12-16 08:38 컨타 위임(맥 받아쓰기 서버), 16:04 사용자(Lead 보고 바로 반영, 전환용은 21 ~ 22시), 16:37 사용자(개발기 반영), 22:36 사용자(맥 포트 접속 제한), 22:47 사용자(작업 정의 3개를 계정 묶음으로), 2026-12-17 13:00 사용자(음성 합성 키 교체)
- **영향 모듈**: `docker-compose.chaws.yml`, `scripts/chaws-bootstrap.sh`, 맥 받아쓰기 서버, platform-core 음성 호출의 키 전달, `deploy/mac-voice-firewall/`
- **영향도**: High (운영 모든 회사의 AI 가 본체를 다시 띄우는 동안 끊긴다. 21:01:53 ~ 21:02:20)
- **영향 범위**: 운영 `bp_office` 의 보고, AI 작업, AI 대화, 회의 듣기. 개발기 `bp_office`, `bp_wes` 의 받아쓰기 연결
- **영향 설계서**: 운용 가이드 v3.63.0(§ 2-10), v3.63.1(§ 2-11, § 2-27). 새 API, 화면, 테이블이 없어 나머지 설계서는 그대로
- **상태**: 완료(2026-12-17 19:48 컨타 위임 승인). 운영 반영(12-16 21:11), 계정 세 개 묶음(22:41), 입찰 검토 작업 등록(12-17 06:17), 개발기 반영(12:20), 음성 합성 키 교체(13:02), 맥 포트 접속 제한(19:40)을 마침

### CR-250 | 정지한 회사 다시 켜기 실패
- **대상 기능 ID**: PRD-675(회사 준비 창구), BIZ-323
- **변경 타입**: 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR250_정지한_회사_다시_켜기_실패_20261216.md](origins/원본_요구사항_CR250_정지한_회사_다시_켜기_실패_20261216.md)
- **변경 내용**: 정지한 회사를 다시 켜면 저장된 해시를 DB 비밀번호로 넘겨 500 으로 실패하고 상태만 `active` 로 남았다. 설정값으로 연결한 뒤 정지한 동안 나온 DB 판을 올리고 마지막에 상태를 저장한다. 실패하면 정지 그대로이고, `active` 인데 연결이 없으면 다시 만든다. App 도 같은 결함이라 함께 수정했다
- **결정**: 2026-12-16 07:29 컨타 위임(구현과 로컬 시험), 07:31 컨타 위임(다시 켤 때 DB 판 올리기)
- **영향 모듈**: platform-core `TenantOnboardingService`, `AppOnboardingService`, `TenantDataSourceManager`, `AppDataSourceManager`, `AppTenantService`, `PlatformController`, `AppAdminController`, `AppPlatformController`
- **영향도**: Medium (주소, 요청, 응답 모양과 테이블은 그대로. 실패했을 때 남는 상태가 바뀐다)
- **영향 범위**: 회사 준비 창구, 플랫폼 창구, App 관리 창구의 다시 켜기를 부르는 소비앱과 관리 화면
- **영향 설계서**: T1-3 v5.55(BIZ-323), T3-2 v7.52, T3-5 v4.60(TC-APPT-007 ~ 011), API 가이드 v3.57.2, 운용 가이드 v3.62.5
- **상태**: 완료(2026-12-16 08:02 컨타 위임 승인). 구현과 로컬 확인, 59 반영(07:52)과 확인을 마침. 운영 반영은 CR-251

### CR-249 | 개발기 bp-office AI 대화 연결을 계정 세 개로 돌려 쓰기
- **변경 타입**: 설정(데이터 등록)
- **원본 요구사항**: [docs/origins/원본_요구사항_CR249_개발기_bp_office_AI_대화_연결을_계정_세_개로_돌려_쓰기_20261215.md](origins/원본_요구사항_CR249_개발기_bp_office_AI_대화_연결을_계정_세_개로_돌려_쓰기_20261215.md)
- **변경 내용**: 59 `bp_office` 의 AI 대화 연결이 계정 work03 하나라 주간 한도가 풀리는 12/19 16:00 까지 답하지 못한다. 같은 설정에 계정만 다른 연결 `bp-office-ai-assistant-work01` ~ `03` 과 묶음 `bp-office-ai-assistant-rr` 를 등록했다. 지금 연결은 그대로 둔다. 화면이 묶음 칸을 쓰지 않아 bp-office 변경이 필요하다
- **영향 모듈**: 없음(소스 변경 없음)
- **영향도**: Low
- **영향 범위**: 59 `bp_office` 의 연결과 묶음
- **영향 설계서**: 없음. BIZ-127, 281, 345 ~ 350 을 그대로 쓴다
- **결정**: 2026-12-15 21:59(사용자 위임, 컨타 전달). bp-office 가 묶음 칸을 쓰게 고치고(새 bp-office 창), 그때까지 지금 연결의 계정만 work03 에서 work02 로 바꾼다
- **상태**: 완료. 2026-12-15 등록, 지금 연결 계정 바꾸기, 개발기 화면 건수 확인

### CR-248 | 문서 검색 연결 끊김과 글 넣기 몰림 고치기
- **대상 기능 ID**: PRD-052(지식소스 인제스션), CR-002(검색 서버 위임)
- **변경 타입**: 결함
- **원본 요구사항**: [docs/origins/원본_요구사항_CR248_문서_검색_연결_끊김과_글_넣기_몰림_고치기_20261215.md](origins/원본_요구사항_CR248_문서_검색_연결_끊김과_글_넣기_몰림_고치기_20261215.md)
- **변경 내용**: 운영 chaws 에서 검색 서버 연결이 약 51분마다 멈추고, 시간 초과가 된 글 넣기를 다시 보내며 쌓인 요청이 한꺼번에 돌아 검색 서버가 메모리 한도를 넘겨 내려갔다(2026-12-15 18:55). 멈춤은 MCP SDK 2.0.0 이 유지 신호마다 받을 줄 수를 하나씩 잃는 결함이라 2.1.0 으로 올린다. 글 넣기는 한 번에 한 건만 돌고 바쁨은 503, 시간 초과는 504 로 답한다. 모델은 한 벌만 올리고, 문서의 조각은 새것을 다 만든 뒤 한 번에 바꾼다
- **결정**: 2026-12-15 19:16 사용자(bp-office 창). bp-office 처리를 멈추고 aimbase 에서 원인을 고친 뒤 이어서 처리한다. 운영 반영은 사용자 승인 뒤
- **영향 모듈**: platform-core `MCPServerClient`, `MCPRagClient`, `KnowledgeController`, `IngestionPipeline`, tool-sdk-mcp(SDK 판), python-sidecar `rag_pipeline`
- **영향도**: Medium (글 넣기 창구의 응답 약속이 바뀐다. 새 화면, 테이블 없음)
- **영향 범위**: 검색 서버를 켠 서버의 api 와 검색 서버. `ingest-text` 를 부르는 소비앱
- **영향 설계서**: T1-3 v5.54(BIZ-369), T3-2 v7.51, T3-5 v4.59(TC-PY-RAG-017 ~ 023, TC-RAG-ING-001 ~ 007). 운용 가이드와 API 가이드는 구현과 같이 고친다. T1-1(PRD-052 그대로), T1-5, T1-6, T1-10, T3-1, T3-3, T3-4 는 확인 뒤 영향 없음
- **상태**: 완료(2026-12-16 07:08 bp-office 창 승인, 컨타 위임). 2026-12-15 구현과 로컬 확인을 마치고 개발기 59 에 올려 확인함. 운영 chaws 반영(2026-12-15 23:12, api 추가 반영 23:35, 검색 서버 추가 반영 2026-12-16 06:35)과 확인을 마침

### CR-247 | bp-office 회의의 실시간 듣기와 말하기(CR-078 요청)
- **변경 타입**: 신규
- **원본 요구사항**: [docs/origins/원본_요구사항_CR247_bp_office_회의의_실시간_듣기와_말하기_20261215.md](origins/원본_요구사항_CR247_bp_office_회의의_실시간_듣기와_말하기_20261215.md)
- **변경 내용**: bp-office CR-078 의 AI 역할 회의에 쓸 연결. AI 역할 회의 연결(A)은 위젯 토큰 조회 위임과 대화 완성으로 되고 연결 등록만 한다. 실시간 듣기(B), 말한 사람 나누기와 목소리 대조(C), 목소리 특징값(D)은 신규 개발한다. 음성 합성(E)은 지금 창구를 쓴다
- **대상 기능 ID**: PRD-701 ~ 703(신규), BIZ-361 ~ 368(신규)
- **결정**: 회신 2026-12-15. 사용자 2026-12-15 08:15:40 「1=1」 구현과 59 반영, 맥 구간 암호화 포함. 「2=1」 음성 합성은 맥 목소리
- **영향 설계서**: T1-1 v7.48, T1-3 v5.53, T1-5 v1.9, T1-7 v3.60, T1-10 v1.19, T2-1 v2.17, T3-1 v4.42, T3-2 v7.50, T3-5 v4.58
- **영향도**: High
- **영향 범위**: 받아쓰기 서버, 음성 관련 서버 창구, 59 bp_office 연결. 운영 chaws 는 이 건에서 반영하지 않는다
- **결함 수정 (2026-12-25)**: 작은 말소리를 버리던 것을 고치고, 말이 끝난 뒤 확정 글까지를 2.76초에서 0.97초로 줄였다(앱의 소리 조각이 0.2초일 때). 규모 소. 2026-12-25 22:28 맥 받아쓰기 서버를 교체했다. CR 문서 13절
