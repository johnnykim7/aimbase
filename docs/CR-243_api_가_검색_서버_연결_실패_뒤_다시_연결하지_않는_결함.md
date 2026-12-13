# CR-243: api 가 검색 서버 연결 실패 뒤 다시 연결하지 않는 결함

- 유형: 결함
- 규모: 소. 검색 서버 연결 클래스(`MCPRagClient`) 안의 연결 유지 처리와 MCP 클라이언트의 연결 표시 하나. 새 API, 화면, 테이블 없음
- 요청: 컨타(3plcore-97170) 브리핑, 2026-12-13 08:59
- 원본: docs/origins/원본_요구사항_CR243_api_가_검색_서버_연결_실패_뒤_다시_연결하지_않는_결함_20261213.md
- 결정: 2026-12-13 08:59 사용자. api 가 검색 서버에 연결하지 못했거나 연결이 끊겼을 때 사람 손 없이 다시 연결되게 고친다
- 앞 건: CR-240(운영 chaws 문서 검색 서버), CR-242(12-13 08:55 운영 반영 뒤 api 를 손으로 다시 시작함)
- 상태: 완료(2026-12-13 09:48 사용자 승인). 운영 반영과 확인 2026-12-13 09:41

## 1. 지금 (2026-12-13 09:00 부터, 코드와 chaws)

| 순번 | 본 것 | 결과 |
|---|---|---|
| 1 | api 기동 때 연결(`MCPRagClient.init`) | 기동 때 한 번만 붙어 본다. 실패하면 `connected=false` 로 두고 다시 시도하지 않는다 |
| 2 | 주기 확인(`healthCheckPing`, 60초) | `connected` 가 false 면 건너뛴다. 그래서 기동 때 실패하면 api 를 다시 시작할 때까지 검색 서버를 쓰지 않는다 |
| 3 | 쓰는 중 끊김 | `connected` 는 true 로 남는다. 호출이 실패하면 `MCPServerClient.callTool` 이 새 클라이언트로 한 번 다시 붙는다. 그것도 실패하면 그 뒤 호출은 초기화에 실패한 같은 클라이언트에 initialize 만 다시 부른다. SDK(2.0.0)가 이때 새 SSE 연결을 여는지는 보장되지 않는다 |
| 4 | 검색 서버 기동(chaws compose) | 모델(bge-m3)을 먼저 받고 실은 뒤 창구(8000)를 연다. healthcheck start_period 900초. api 는 rag-pipeline 을 기다리지 않는다(depends_on 없음) |
| 5 | chaws api 기동 기록(12-13) | 08:56:21 「Failed to connect to RAG Pipeline MCP Server」, 08:59:08 api 를 손으로 다시 시작한 뒤 「Connected」, 「Registered 42 MCP tool(s)」 |
| 6 | 붙지 못한 동안의 검색, 글 넣기 응답 | 찾기(`/knowledge-sources/search`)는 자바 대체 경로로 빠진다. chaws api 에는 OpenAI 키가 없어(`api.env` 해당 줄 0) 「EmbeddingService unavailable」 503 이다. 글 넣기(`ingest-text`)는 「RAG sidecar is not available」 503 이다 |

## 2. 원인

api 는 검색 서버 연결을 기동 때 한 번만 시도하고, 실패하면 주기 확인도 건너뛰어 다시 붙지 않는다. 검색 서버는 모델을 실은 뒤에 창구를 열기 때문에 둘을 같이 다시 만들면 api 가 먼저 떠서 늘 실패한다.

## 3. 고치는 것

| 순번 | 위치 | 바뀌는 것 |
|---|---|---|
| 1 | `MCPRagClient.init` | 연결에 실패해도 클라이언트를 남긴다. 기록은 「Will retry in the background」 |
| 2 | `MCPRagClient.maintainConnection`(`healthCheckPing` 대신) | 주기마다 붙어 있지 않으면 클라이언트를 새로 만들어 다시 붙는다(`reconnect`). 붙어 있으면 지금처럼 핑으로 세션을 확인한다. 핑과 그 안의 재연결까지 실패하면 연결 표시가 내려가 다음 주기에 다시 붙인다 |
| 3 | 도구 등록 | 기동 때 못 올린 검색 서버 도구(42개)를 재연결 뒤 한 번 올린다. 도구 실행기는 같은 클라이언트를 들고 있어 재연결 뒤에도 그대로 쓴다 |
| 4 | `MCPRagClient.isAvailable` | 따로 둔 `connected` 대신 클라이언트의 초기화 표시를 본다. 호출 중 재연결까지 실패하면 바로 「쓸 수 없음」 이 된다 |
| 5 | `MCPServerClient.initialized` | 락 없이 읽으므로 volatile |
| 6 | `docker-compose.chaws.yml` api 주석, 운용 가이드 § 2-10 | 「api 를 다시 만든다」, 「`docker compose restart api` 로 다시 붙인다」 안내를 「api 가 스스로 다시 붙는다」 로 고친다 |

- 주기는 지금 값(`rag.mcp.healthcheck.interval-ms` 60초, 처음 90초)을 그대로 둔다. 검색 서버가 준비된 뒤 늦어도 60초 안에 붙는다.
- 주기 작업은 가상 스레드에서 돌아(`spring.threads.virtual.enabled`) 연결 시도가 길어져도 다른 주기 작업을 막지 않는다.
- api 에 rag-pipeline depends_on 을 걸지 않는다. 걸면 검색 서버가 모델을 싣는 동안(최대 900초) api 전체가 뜨지 않는다.

## 4. 준비 중에 들어온 요청의 응답

결정: 2026-12-13 09:15 사용자 ①(컨타 전달). 검색 서버를 쓰도록 설정된 서버(`RAG_MCP_ENABLED=true`)에서는 붙기 전의 찾기와 글 넣기를 자바 대체 경로로 보내지 않고 503 「RAG sidecar is connecting. Retry shortly.」 로 끝낸다.

- 왜: 대체 경로는 OpenAI 임베딩으로 찾거나 넣는다. 검색 서버(bge-m3)가 넣은 자료와 맞지 않는 결과를 내거나 다른 모델의 벡터를 섞어 넣는다. OpenAI 키가 없는 chaws 에서는 「Set spring.ai.openai.api-key」 라는 엉뚱한 안내의 503 이었다.
- 검색 서버를 끈 서버는 지금처럼 대체 경로를 쓴다.
- 문구는 소비앱이 받는 API 오류라 다른 API 오류와 같이 영어로 둔다.

| 순번 | 위치 | 바뀌는 것 |
|---|---|---|
| 1 | `MCPRagClient.failIfConnecting`, `RagSidecarConnectingException`(신설) | 설정은 켜졌는데 붙지 않았으면 던진다. IllegalStateException 이라 기존 처리기가 503 으로 돌려준다 |
| 2 | `VectorSearcher.search`, `searchParentChild` | 대체 경로 앞에서 거절 |
| 3 | `IngestionPipeline.doIngest` | 지식 소스 수집 처음에 거절. 수집 기록은 failed, 오류 문구가 남는다 |
| 4 | `KnowledgeController.search` | 처음에 거절. 소스를 정하지 않은 검색은 소스별 실패를 삼켜 막지 않으면 빈 결과 200 으로 보인다 |
| 5 | `KnowledgeController.ingestText` | 붙기 전이면 같은 문구. 검색 서버를 끈 서버는 지금처럼 「RAG sidecar is not available」 |

- 문서 해석(`parse_document`), OCR 처럼 검색 서버가 없으면 자바(PDFBox 등)로 대신하는 기능은 임베딩과 상관없어 그대로 둔다.

## 5. 확인

### 5.1 단위시험

`MCPRagClientTest`(16, 연결 유지 6 더함), `MCPRagClientCR011Test`(9), `MCPClientIntegrationTest`(10), `VectorSearcherTest`(5) 모두 통과.

### 5.2 맥 (2026-12-13 09:07 부터 09:13)

워크트리 bootRun(앱 18243, 주기 15초로 줄임)과 가짜 검색 서버(fastmcp 2.14.7 SSE, 18244, 도구 3개).

| 순번 | 한 것 | api 기록 |
|---|---|---|
| 1 | 검색 서버 없이 api 기동 | 09:08:03 「Failed to connect ... Will retry in the background」. 기동은 계속되어 09:08:09 Started |
| 2 | 꺼진 동안 | 09:08:54, 09:09:39, 09:10:24 「still unavailable, will retry」 |
| 3 | 09:10:37 검색 서버 켬 | 09:10:39 「Reconnected」, 「Registered 3 MCP tool(s)」 |
| 4 | 09:10:46 검색 서버 끔(쓰는 중 끊김) | 09:11:24 「health ping failed」(안의 재연결까지 실패), 09:12:09 「still unavailable」 |
| 5 | 09:12:15 검색 서버 다시 켬 | 09:12:24 「Reconnected」. 도구는 이미 올라 있어 다시 올리지 않음 |

- 검색 서버가 꺼져 있으면 연결 한 번이 초기화 제한 30초를 다 쓰고 실패한다. 그래서 한 주기가 「30초 + 주기」 다.
- 붙기 전 찾기의 503 은 맥에 관리자 로그인 값이 없어 59 에서 봤다(5.3).

### 5.3 개발기 59 (2026-12-13 09:21 부터 09:24, 사용자 09:20 승인)

origin/dev `2aea8de9` 를 `./deploy.sh be` 로 api 에 올렸다. 올리기 전 59 jar 와 항목별 CRC 를 대조해 이 건에서 고친 파일의 클래스만 다른 것을 봤다. 테넌트 axopm_companyA 로 소스를 정하지 않은 찾기를 5초마다 불렀다(서버 안 python, 관리자 로그인과 대리 토큰).

| 순번 | 시각 | 한 것과 결과 |
|---|---|---|
| 1 | 09:22:12 | api 기동 때 「Connected」, 「Registered 42 MCP tool(s)」 |
| 2 | 09:22:59 | 찾기 200, 결과 3건 |
| 3 | 09:23:01 | `docker compose restart rag-pipeline`(검색 서버만) |
| 4 | 09:23:01 부터 09:23:31 | 2 의 찾기가 재순위 중에 끊겨(ConnectException) 한 번 다시 붙다 30초 뒤 실패, 재순위 없이 찾은 결과로 200 |
| 5 | 09:23:36, 41, 46 | 찾기 503 「RAG sidecar is connecting. Retry shortly.」 |
| 6 | 09:23:46 | 「Reconnected to RAG Pipeline MCP Server」(재시작 45초 뒤, 사람 손 없음). 도구는 이미 올라 있어 다시 올리지 않음 |
| 7 | 09:23:51 | 찾기 200, 결과 3건 |

## 6. 운영 반영

순서(사용자 승인 뒤):

1. origin/main 에서 만든 `cr243-release` 에 코드, 시험, compose 주석, 이 문서와 원본을 옮겨 PR 을 연다. 대장과 운용 가이드는 dev 에만 둔다(main 에는 CR-242 운영 반영 기록 커밋이 없어 겹친다).
2. PR 을 main 에 병합한다.
3. `CHAWS_COMMIT=<병합 커밋> ./deploy.sh chaws-be` 로 chaws api 만 다시 만든다. 실행 중인 AI 작업이 없는 때에 한다. api 가 다시 뜨는 1분 남짓 동안 Aimbase 호출이 끊긴다.
4. 확인: api 기동 기록 「Connected」(또는 「Reconnected」)와 「Registered 42 MCP tool(s)」, 실행기 재등록. 운영 검색 서버는 다시 켜지 않는다(검색 서버만 다시 켜는 확인은 59 에서 끝냈다).

반영 기록 (2026-12-13, chaws)

| 순번 | 한 것 | 결과 |
|---|---|---|
| 1 | 09:35 PR #28 main 병합(사용자 09:33 승인) | 병합 커밋 `0935b264`. PR 자동 검사(BE, FE)는 이 건과 무관하게 실패한다(맥 전용 Java 경로 `org.gradle.java.home`, 맥 전용 FE 패키지). 앞 PR #27 도 같다 |
| 2 | `CHAWS_COMMIT=0935b264 ./deploy.sh chaws-be` | api 이미지 빌드(디스크 여유 83.6GB, 빌드 뒤 77.9GB), api 만 다시 생성, healthy. 되돌리기 꼬리표 `aimbase-api:pre-api-20261213-093444` |
| 3 | api 기동 기록 | 09:39:20 「Connected to RAG Pipeline MCP Server」, 「Registered 42 MCP tool(s)」, 09:39:26 Started. 실행기 5개 신호가 새 api 로 들어옴 |
| 4 | 주기 핑 | 09:40:50 api 가 같은 세션으로 보낸 호출을 검색 서버가 202 로 받았다. 「health ping failed」, 「still unavailable」 0건 |
| 5 | 찾기(`/knowledge-sources/search`, 서버 안 python, 대리 토큰) | bp_office 200, 결과 0건. chaws 의 테넌트 4개(bp_office, bp_3plgw, bp_wes, bp_wms) 모두 지식 소스가 없어 검색 서버까지 가는 찾기는 운영에서 보지 못했다. 자료를 넣는 것은 운영 데이터 쓰기라 하지 않았다. 검색 서버를 거친 찾기와 끊긴 동안의 503 은 59 에서 봤다(5.3) |

## 범위 밖

- 안전 검사(`MCPSafetyClient`), 평가(`MCPEvaluationClient`) 연결도 기동 때 한 번만 붙는 같은 구조다. 어느 서버 compose 에서도 꺼져 있어(`SAFETY_MCP_ENABLED`, `EVALUATION_MCP_ENABLED` 기본 false) 고치지 않는다.
