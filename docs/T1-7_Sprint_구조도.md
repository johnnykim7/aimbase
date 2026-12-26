# T1-7. Sprint 구조도

> 설계 버전: 3.70 | 최종 수정: 2026-12-27 | 관련 CR: CR-006, CR-007, CR-011, CR-015, CR-016, CR-017, CR-026, CR-031, CR-032, CR-035, CR-037, CR-038, CR-147, CR-161, CR-164, CR-165, CR-166, CR-167, CR-169, CR-170, CR-171, CR-174, CR-176, CR-175, CR-180, CR-181, CR-177, CR-186, CR-183, CR-184, CR-185, CR-178, CR-182, CR-179, CR-191, CR-193, CR-194, CR-198, CR-196, CR-206, CR-205, CR-204, CR-203, CR-202, CR-192, CR-210, CR-212, CR-213, CR-214, CR-216, CR-215, CR-217, CR-218, CR-220, CR-219, CR-199, CR-230, CR-226, CR-234, CR-233, CR-237, CR-235, CR-241, CR-245, CR-246, CR-247, CR-253, CR-254, CR-258, CR-259, CR-260, CR-261, CR-262, CR-265, CR-266

> **프로젝트**: Aimbase
> **작성일**: 2026-03-10 (역설계)

---

## Sprint 의존관계

```mermaid
flowchart LR
    S0[Sprint 0: 인프라 세팅] --> S1[Sprint 1: 핵심 채팅]
    S0 --> S2[Sprint 2: 연결 관리]
    S1 --> S3[Sprint 3: 도구 & MCP]
    S2 --> S3
    S1 --> S4[Sprint 4: 정책 엔진]
    S3 --> S5[Sprint 5: RAG]
    S3 --> S6[Sprint 6: 워크플로우]
    S4 --> S6
    S1 --> S7[Sprint 7: 사용자 & RBAC]
    S6 --> S8[Sprint 8: 관리 & 모니터링]
    S7 --> S8
    S0 --> S9[Sprint 9: 멀티테넌시]
    S9 --> S10[Sprint 10: 플랫폼 관리]
    S8 --> S10
    S2 --> S11[Sprint 11: FE 기본]
    S3 --> S12[Sprint 12: FE 확장]
    S11 --> S12
    S8 --> S13[Sprint 13: FE 관리]
    S12 --> S13
    S10 --> S14[Sprint 14: FE 플랫폼]
    S13 --> S14
    S5 --> S22[Sprint 22: RAG A++ Phase 1]
    S15 --> S22
    S22 --> S23[Sprint 23: RAG A++ Phase 2]
    S17 --> S23
    S23 --> S24[Sprint 24: RAG A++ Phase 3]
    S3 --> S20[Sprint 20: 도구 선택 제어]
    S1 --> S21[Sprint 21: 구조화된 출력]
    S8 --> S21
    S4 --> S25[Sprint 25: 정책 엔진 확장]
    S12 --> S25
    S23 --> S26[Sprint 26: RAG 평가 LLM Judge]
    S19 --> S27[Sprint 27: ConfigPanel 완성]
    S6 --> S27
    S14 --> S34[Sprint 34: Metronic 인프라+레이아웃]
    S34 --> S35[Sprint 35: 공통 컴포넌트 교체]
    S35 --> S36[Sprint 36: 기본 CRUD 페이지]
    S35 --> S37[Sprint 37: 고급 페이지]
    S35 --> S38[Sprint 38: WorkflowStudio+플랫폼]
    S36 --> S39[Sprint 39: 정리+검증]
    S37 --> S39
    S38 --> S39
    S1 --> S42[Sprint 42: 성능/퀄리티 CR-031]
    S39 --> S42
    S2 --> S43[Sprint 43: 프로바이더 확장 CR-032]
    S39 --> S43
    S3 --> S46[Sprint 46: Tool/Policy 확장 CR-035]
    S4 --> S46
    S6 --> S46
    S3 --> S47[Sprint 47: 핵심 도구 네이티브화 CR-037]
    S2 --> S47
```

---

## Sprint 구조

### Sprint 0: 인프라 세팅

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Gradle 프로젝트 구조 생성 (platform-core 모듈) | 없음 | ./gradlew build 성공 | BE | 완료 |
| - | Docker Compose 구성 (PostgreSQL, Redis, pgvector) | 없음 | docker compose up 정상 기동 | BE | 완료 |
| - | Flyway Master DB 마이그레이션 (V1~V2) | Docker Compose | Master 테이블 생성 확인 | BE | 완료 |
| - | Flyway Tenant DB 마이그레이션 (V1~V17) | Docker Compose | 모든 Tenant 테이블 생성 확인 | BE | 완료 |
| - | application.yml / .env 설정 | 없음 | Spring Boot 기동 성공 | BE | 완료 |
| - | TenantRoutingDataSource 구현 | Flyway | 멀티DB 라우팅 동작 확인 | BE | 완료 |
| - | SecurityConfig, RedisConfig, OpenApiConfig | 없음 | /swagger-ui.html 접근 가능 | BE | 완료 |
| - | ApiResponse 공통 래퍼 구현 | 없음 | 통합테스트 통과 | BE | 완료 |

---

### Sprint 1: 핵심 채팅

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-001 | ChatController + OrchestratorEngine (동기) | Sprint 0 | POST /chat/completions 200 응답 | BE | 완료 |
| PRD-002 | SSE 스트리밍 지원 | PRD-001 | stream=true 시 SSE 이벤트 수신 | BE | 완료 |
| PRD-089 | SessionStore (Redis) 구현 | Sprint 0 | 세션별 메시지 저장/조회 | BE | 완료 |
| PRD-090 | ContextWindowManager 구현 | PRD-089 | 토큰 초과 시 이전 메시지 트리밍 | BE | 완료 |
| PRD-091 | ModelRouter + ConnectionAdapterFactory | Sprint 0 | 모델명 기반 어댑터 선택 | BE | 완료 |
| - | LLMAdapter 인터페이스 + Anthropic/OpenAI/Ollama 구현 | Sprint 0 | 3개 프로바이더 채팅 성공 | BE | 완료 |
| - | UnifiedMessage/ContentBlock 통합 모델 | 없음 | 프로바이더 간 메시지 변환 | BE | 완료 |

---

### Sprint 2: 연결 관리

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-003 | ConnectionController GET / | Sprint 0 | 목록 조회 + 페이지네이션 | BE | 완료 |
| PRD-004 | ConnectionController POST / | Sprint 0 | 연결 생성 후 DB 저장 확인 | BE | 완료 |
| PRD-005 | ConnectionController GET /{id} | PRD-004 | 상세 조회 정상 | BE | 완료 |
| PRD-006 | ConnectionController PUT /{id} | PRD-004 | 수정 반영 확인 | BE | 완료 |
| PRD-007 | ConnectionController DELETE /{id} | PRD-004 | 삭제 후 404 확인 | BE | 완료 |
| PRD-008 | ConnectionController POST /{id}/test | PRD-004 | 헬스체크 ok/latencyMs 반환 | BE | 완료 |

---

### Sprint 3: 도구 & MCP

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-092 | ToolCallHandler (도구 호출 루프) | Sprint 1 | 도구 호출 → 결과 → 재호출 루프 | BE | 완료 |
| - | ToolRegistry + 내장 도구 (Calculator, GetCurrentTime) | Sprint 1 | 내장 도구 실행 성공 | BE | 완료 |
| PRD-009 | MCPController GET / | Sprint 0 | MCP 서버 목록 조회 | BE | 완료 |
| PRD-010 | MCPController POST / | Sprint 0 | MCP 서버 등록 | BE | 완료 |
| PRD-013 | MCPController POST /{id}/discover | PRD-010 | 도구 탐색 + ToolRegistry 등록 | BE | 완료 |
| PRD-014 | MCPController POST /{id}/disconnect | PRD-010 | 연결 해제 + 도구 등록 해제 | BE | 완료 |
| - | MCPServerManager (자동연결, 도구 캐싱) | PRD-010 | autoStart 서버 앱 시작 시 연결 | BE | 완료 |

---

### Sprint 4: 정책 엔진

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-020~024 | PolicyController CRUD | Sprint 0 | 정책 생성/조회/수정/삭제 | BE | 완료 |
| PRD-025 | PolicyController PATCH activate | PRD-021 | 활성/비활성 토글 | BE | 완료 |
| PRD-026 | PolicyController POST simulate | PRD-021 | 시뮬레이션 결과 반환 | BE | 완료 |
| PRD-095 | PolicyEngine 구현 (SpEL 조건 평가) | PRD-021 | DENY/APPROVAL/TRANSFORM 동작 | BE | 완료 |
| - | RateLimiter (Redis 슬라이딩 윈도우) | Sprint 0 | Rate Limit 초과 시 거부 | BE | 완료 |
| - | PIIMasker (PII 마스킹) | 없음 | 민감정보 마스킹 확인 | BE | 완료 |
| - | AuditLogger 구현 | Sprint 0 | 감사 로그 DB 저장 확인 | BE | 완료 |

---

### Sprint 5: RAG

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-047~051 | KnowledgeController CRUD | Sprint 0 | 지식소스 CRUD | BE | 완료 |
| PRD-052 | IngestionPipeline (Tika + 청킹 + 임베딩) | PRD-048 | 문서 인제스션 → 벡터 저장 | BE | 완료 |
| PRD-053 | VectorSearcher (코사인 유사도) | PRD-052 | 쿼리 → top-K 결과 반환 | BE | 완료 |
| PRD-054 | 인제스션 로그 조회 | PRD-052 | 인제스션 이력 조회 | BE | 완료 |
| PRD-055~058 | RetrievalConfigController CRUD | Sprint 0 | 검색 설정 CRUD | BE | 완료 |
| - | RAGService (컨텍스트 빌더) | PRD-053 | 채팅 시 RAG 컨텍스트 주입 확인 | BE | 완료 |

---

### Sprint 6: 워크플로우

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-038~042 | WorkflowController CRUD | Sprint 0 | 워크플로우 CRUD | BE | 완료 |
| PRD-043 | WorkflowEngine (DAG 실행, Kahn 정렬) | PRD-039 | 스텝 순차/병렬 실행 | BE | 완료 |
| PRD-044~045 | 실행 이력 조회 | PRD-043 | 실행 결과 + 상세 조회 | BE | 완료 |
| PRD-046 | HUMAN_INPUT 승인 처리 | PRD-043 | 일시정지 → 승인 → 재개 | BE | 완료 |
| - | 스텝 실행기 (LLM/Tool/Action/Condition/Parallel) | Sprint 3, 4 | 각 스텝 유형 정상 실행 | BE | 완료 |
| PRD-093 | ActionExecutor (Write) | Sprint 2 | PostgreSQL INSERT/UPDATE | BE | 완료 |
| PRD-094 | ActionExecutor (Notify - Slack/WebSocket) | Sprint 2 | Slack/WS 알림 발송 | BE | 완료 |

---

### Sprint 7: 사용자 & RBAC

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-066~071 | UserController CRUD + API 키 | Sprint 0 | 사용자 CRUD + 키 생성 | BE | 완료 |
| PRD-072~076 | RoleController CRUD | Sprint 0 | 역할 CRUD + 권한 매핑 | BE | 완료 |
| - | JWT 인증 (SecurityConfig) | Sprint 0 | 토큰 기반 인증/인가 | BE | 완료 |

---

### Sprint 8: 관리 & 모니터링

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-059 | AdminController dashboard | Sprint 6, 7 | 대시보드 통계 반환 | BE | 완료 |
| PRD-060~062 | AdminController 로그 조회 | Sprint 4, 6 | 액션/감사/사용량 로그 조회 | BE | 완료 |
| PRD-063~065 | AdminController 승인/거부 | Sprint 6 | 승인 대기 관리 | BE | 완료 |
| PRD-077~078 | 모니터링 API | Sprint 1 | 모델별 성능 통계 | BE | 완료 |
| PRD-033~037 | RoutingController CRUD | Sprint 1 | 라우팅 설정 관리 | BE | 완료 |
| PRD-015~019 | SchemaController CRUD + validate | Sprint 0 | 스키마 관리 + 검증 | BE | 완료 |
| PRD-027~032 | PromptController CRUD + test | Sprint 0 | 프롬프트 관리 + 렌더링 | BE | 완료 |

---

### Sprint 9: 멀티테넌시

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | TenantContext (ThreadLocal) | Sprint 0 | 요청별 테넌트 격리 | BE | 완료 |
| - | TenantResolver (인터셉터) | Sprint 0 | 헤더/JWT에서 tenantId 추출 | BE | 완료 |
| - | TenantDataSourceManager | Sprint 0 | 동적 DataSource 생성/캐싱 | BE | 완료 |
| - | TenantOnboardingService | Sprint 0 | 6단계 프로비저닝 자동화 | BE | 완료 |
| - | FlywayMultiTenantConfig | Sprint 0 | Master/Tenant 별 마이그레이션 | BE | 완료 |

---

### Sprint 10: 플랫폼 관리

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-079~085 | PlatformController 테넌트 관리 | Sprint 9 | 테넌트 CRUD + 정지/활성화/삭제 | BE | 완료 |
| PRD-086~087 | PlatformController 구독 관리 | Sprint 9 | 구독 조회/수정 | BE | 완료 |
| PRD-088 | PlatformController 사용량 대시보드 | Sprint 9 | 플랫폼 전체 통계 | BE | 완료 |

---

### Sprint 11: FE 기본 (프론트엔드)

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | React + Vite + TypeScript 프로젝트 생성 | 없음 | npm run dev 정상 | FE | 완료 |
| - | AppShell + Sidebar + PageHeader 레이아웃 | 없음 | 네비게이션 정상 동작 | FE | 완료 |
| - | 공통 컴포넌트 (DataTable, Modal, Badge, FormField 등) | 없음 | 컴포넌트 렌더링 | FE | 완료 |
| - | API Client (Axios + 인터셉터) | 없음 | API 호출 정상 | FE | 완료 |
| - | theme.ts (색상, 폰트 정의) | 없음 | 테마 적용 | FE | 완료 |
| - | Dashboard 페이지 | Sprint 8 BE API | 대시보드 통계 표시 | FE | 완료 |
| - | Connections 페이지 | Sprint 2 BE API | 연결 CRUD + 헬스체크 UI | FE | 완료 |

---

### Sprint 12: FE 확장

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | MCPServers 페이지 | Sprint 3 BE API | MCP 서버 관리 + 도구 탐색 UI | FE | 완료 |
| - | Schemas 페이지 | Sprint 8 BE API | 스키마 관리 + 검증 UI | FE | 완료 |
| - | Policies 페이지 | Sprint 4 BE API | 정책 관리 + 시뮬레이션 UI | FE | 완료 |
| - | Prompts 페이지 | Sprint 8 BE API | 프롬프트 버전 관리 + A/B 테스트 UI | FE | 완료 |
| - | Workflows 페이지 | Sprint 6 BE API | 워크플로우 DAG 시각화 + 실행 UI | FE | 완료 |
| - | Knowledge 페이지 | Sprint 5 BE API | 지식소스 관리 + 검색 테스트 UI | FE | 완료 |

---

### Sprint 13: FE 관리

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Auth 페이지 (Users + Roles) | Sprint 7 BE API | 사용자/역할 관리 + API 키 UI | FE | 완료 |
| - | Monitoring 페이지 | Sprint 8 BE API | 모델 성능/비용 차트 | FE | 완료 |

---

### Sprint 14: FE 플랫폼

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Tenants 페이지 | Sprint 10 BE API | 테넌트 CRUD + 정지/활성화 UI | FE | 완료 |
| - | Subscriptions 페이지 | Sprint 10 BE API | 구독 쿼터 인라인 편집 UI | FE | 완료 |
| - | PlatformMonitoring 페이지 | Sprint 10 BE API | 플랫폼 전체 통계 + 테넌트별 사용량 | FE | 완료 |

---

---

### Sprint 15: Python 사이드카 — RAG Pipeline (MCP Server 1) [v2.0, CR-002]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Python 프로젝트 세팅 (uv + pyproject.toml + FastMCP) | 없음 | FastMCP 서버 기동 확인 | Python | 완료 |
| - | Docker Compose에 Python 서비스 추가 | Sprint 0 | docker compose up 정상 기동 | Python | 완료 |
| PY-001 | 시맨틱 청킹 (LlamaIndex SemanticSplitter) | Python 세팅 | MCP tool 호출 → 청크 반환 | Python | 완료 |
| PY-002 | 로컬 임베딩 (sentence-transformers, KoSimCSE) | Python 세팅 | MCP tool 호출 → 임베딩 벡터 반환 | Python | 완료 |
| PY-004 | 하이브리드 검색 (BM25 + 벡터 + RRF) | PY-002 | MCP tool 호출 → 하이브리드 결과 반환 | Python | 완료 |
| PY-003 | 리랭킹 (cross-encoder) | PY-004 | MCP tool 호출 → 리랭킹 결과 반환 | Python | 완료 |
| PRD-052 | 인제스션 파이프라인 이관 (Tika→Unstructured) | PY-001, PY-002 | Spring MCP Client → Python 인제스션 호출 성공 | Python+BE | 완료 |
| PRD-053 | 벡터 검색 이관 | PY-003, PY-004 | Spring MCP Client → Python 검색 호출 성공 | Python+BE | 완료 |

---

### Sprint 16: Python 사이드카 — Safety (MCP Server 3) [v2.0, CR-002]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PY-009 | PII 탐지/마스킹 (Presidio + 한국어 커스텀) | Sprint 15 Python 세팅 | MCP tool 호출 → PII 탐지 + 마스킹 결과 | Python | 완료 |
| PRD-095 | PII 마스킹 이관 (PIIMasker→Presidio MCP) | PY-009 | Spring PolicyEngine → Python PII MCP 호출 성공 | Python+BE | 완료 |

---

### Sprint 17: Python 사이드카 — Evaluation (MCP Server 2) [v2.0, CR-002]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PY-006 | RAG 품질 평가 (RAGAS) | Sprint 15 | MCP tool 호출 → faithfulness/relevancy 점수 | Python | 완료 |
| PY-007 | LLM 출력 평가 (DeepEval) | Sprint 15 Python 세팅 | MCP tool 호출 → hallucination/toxicity 점수 | Python | 완료 |

---

### Sprint 18: Python 사이드카 — 고급 기능 (향후) [v2.0, CR-002]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PY-005 | 쿼리 변환 (HyDE, Multi-Query) | Sprint 15 | MCP tool 호출 → 변환된 쿼리 반환 | Python | 완료 |
| PY-008 | 프롬프트 회귀 테스트 | Sprint 17 | A/B 비교 점수 반환 | Python | 완료 |
| PY-010 | 출력 가드레일 (Guardrails AI) | Sprint 16 | MCP tool 호출 → 안전성 검증 결과 | Python | 완료 |
| PY-011 | 고급 추론 체인 (LangGraph) | Sprint 15 | MCP tool 호출 → 추론 결과 반환 | Python | 완료 |
| PY-012 | 임베딩 파인튜닝 파이프라인 | Sprint 15 | 학습 완료 → 모델 파일 생성 | Python | 완료 |

---

### Sprint 19: FE 워크플로우 스튜디오 [v2.3, CR-005]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| FE-001 | 비주얼 캔버스 에디터 (React Flow) | Sprint 12 FE | 드래그&드롭 노드 배치 + 엣지 연결 | FE | 미완료 |
| FE-002 | 노드 팔레트 (6개 스텝 유형) | FE-001 | 팔레트→캔버스 드래그 추가 | FE | 미완료 |
| FE-003 | 노드 설정 패널 | FE-001 | 노드 클릭→설정 편집→저장 | FE | 미완료 |
| FE-004 | 캔버스 ↔ JSON 양방향 변환 | FE-001 | 저장→API 호출→리로드 정합성 | FE | 미완료 |
| FE-005 | 실행 시각화 | FE-001, Sprint 6 BE | 실행 시 노드별 상태 실시간 표시 | FE | 미완료 |
| - | 라우팅 추가 (/workflows/new, /:id/edit) | Sprint 12 FE | 스튜디오 페이지 진입 | FE | 미완료 |
| - | @xyflow/react + dagre 의존성 추가 | 없음 | npm install 성공 | FE | 미완료 |

---

### Sprint 21: 구조화된 출력 (BE + FE) [v2.5, CR-007]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-098 | ChatRequest에 response_format 파라미터 추가 + OrchestratorEngine 분기 | Sprint 1, Sprint 8(스키마) | response_format 지정 시 구조화된 JSON 응답 반환 | BE | 미완료 |
| PRD-099 | LLM 어댑터별 구조화 출력 분기 (OpenAI/Claude/Ollama) | PRD-098 | OpenAI strict, Claude 프롬프트+ToolUse, Ollama format:json | BE | 미완료 |
| PRD-019 | SchemaService.validate() 연동 — LLM 응답 후처리 검증 | PRD-098 | 스키마 위반 시 재시도 또는 에러 | BE | 미완료 |
| PRD-100 | WorkflowEntity에 output_schema JSONB 컬럼 + WorkflowEngine 자동 주입 | Sprint 6, PRD-098 | 워크플로우 실행 시 output_schema 자동 적용 | BE | 미완료 |
| PRD-101 | 워크플로우 스튜디오 스키마 편집 UI | Sprint 19, PRD-100 | 스키마 선택/편집 → JSON 반영 | FE | 미완료 |
| - | Flyway 마이그레이션 (workflows 테이블에 output_schema 컬럼 추가) | Sprint 0 | 마이그레이션 성공 | BE | 미완료 |
| - | ContentBlock.Structured 레코드 추가 | PRD-098 | sealed interface 확장 | BE | 미완료 |

---

### Sprint 22: RAG A++ 고도화 — Phase 1 (Contextual Retrieval + Parent-Child) [v3.1, CR-011]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-116 | Contextual Retrieval — IngestionPipeline에 contextual 모드 추가 | Sprint 5, Sprint 15 | contextual=true 인제스션 시 맥락 프리픽스 포함 임베딩 생성 | BE+Python | 미완료 |
| PY-023 | contextual_chunk MCP 도구 구현 | Sprint 15 | MCP tool 호출 → LLM 맥락 프리픽스 생성 | Python | 미완료 |
| PRD-117 | Parent-Child 계층 청킹 + 검색 | Sprint 5 | child 매칭 → parent 반환 검증 | BE+Python | 미완료 |
| PY-024 | parent_child_search MCP 도구 구현 | Sprint 15 | MCP tool 호출 → 계층 검색 결과 반환 | Python | 미완료 |
| PRD-118 | Parent-Child FE 설정 UI | Sprint 12 | 청킹 전략 드롭다운 + 파라미터 입력 | FE | 미완료 |
| - | Flyway 마이그레이션 (embeddings.parent_id, context_prefix, content_hash) | Sprint 0 | 마이그레이션 성공 | BE | 미완료 |
| PRD-119 | Query Transform 전략 오케스트레이션 | Sprint 5, PY-025 | HyDE/Multi-Query/Step-Back 검색 결과 확인 | BE | 미완료 |
| PY-025 | transform_query 고도화 (HyDE/Multi-Query/Step-Back LLM 연동) | Sprint 18 | 3가지 전략별 MCP tool 호출 성공 | Python | 미완료 |

---

### Sprint 23: RAG A++ 고도화 — Phase 2 (RAGAS + 고급 파싱) [v3.1, CR-011]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-120 | RAG 평가 API (RAGAS 5개 메트릭) | Sprint 17, PY-026 | 5개 메트릭 점수 반환 + DB 저장 | BE | 미완료 |
| PY-026 | evaluate_rag_quality MCP 도구 (RAGAS) | Sprint 17 | MCP tool 호출 → 5개 메트릭 산출 | Python | 미완료 |
| PRD-121 | RAG 평가 대시보드 (FE) | Sprint 12, PRD-120 | 레이더 차트 + 추이 라인 차트 렌더링 | FE | 미완료 |
| PRD-122 | 테이블 구조 추출 파싱 | Sprint 15, PY-027 | PDF 내 표가 Markdown 테이블로 변환 확인 | BE+Python | 미완료 |
| PRD-123 | OCR 지원 (스캔 PDF/이미지) | Sprint 15, PY-027 | 스캔 PDF에서 텍스트 추출 확인 | BE+Python | 미완료 |
| PY-027 | advanced_parse MCP 도구 (테이블/OCR/레이아웃) | Sprint 15 | MCP tool 호출 → 구조화된 파싱 결과 반환 | Python | 미완료 |

---

### Sprint 24: RAG A++ 고도화 — Phase 3 (캐시 + Citation + 증분 + TTS/STT) [v3.1, CR-011]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-124 | 시맨틱 캐시 (Redis 임베딩 비교) | Sprint 5, PY-028 | 유사 질문 캐시 히트 + 캐시 미스 정상 동작 | BE+Python | 미완료 |
| PY-028 | semantic_cache MCP 도구 | Sprint 15 | MCP tool 호출 → 캐시 비교 결과 반환 | Python | 미완료 |
| PRD-125 | 인라인 Citation (출처 번호 삽입) | Sprint 1, Sprint 5 | LLM 응답에 [1][2] 인용 + citations 필드 반환 | BE | 미완료 |
| - | 증분 인제스션 (content_hash 비교 → 변경분만 재처리) | Sprint 5 | 동일 문서 재sync 시 스킵 확인 | BE | 미완료 |
| - | 인제스션 로그 확장 (documents_skipped/updated/new 필드) | Sprint 5 | 증분 인제스션 통계 반환 확인 | BE | 미완료 |
| PRD-126 | TTS API (OpenAI TTS 프록시) | Sprint 1, Sprint 2 | POST /tts → 오디오 바이너리 스트리밍 반환 | BE | 미완료 |
| PRD-127 | STT API (OpenAI Whisper 프록시) | Sprint 1, Sprint 2 | POST /stt → 텍스트 + segments 반환 | BE | 미완료 |

---

### Sprint 20: 도구 선택 제어 (BE + FE) [v3.0, CR-006]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-096 | ToolFilterContext record 구현 (allowedTools, excludeTools, tags) | Sprint 3 | isToolAllowed(), filterTools() 정상 동작 | BE | 미완료 |
| PRD-097 | tool_choice 파라미터 지원 (auto/none/required/{tool_name}) | Sprint 3 | LLM 어댑터별 tool_choice 매핑 검증 | BE | 미완료 |
| - | ChatRequest에 tool_choice, allowed_tools, blocked_tools 필드 추가 | PRD-096, PRD-097 | API 파라미터 정상 수신 | BE | 미완료 |
| - | ConfigPanel에서 LLM_CALL 노드에 tool_choice, allowed_tools, blocked_tools 필드 제공 | Sprint 19 | FE에서 도구 선택 제어 설정 가능 | FE | 미완료 |

---

### Sprint 25: 정책 엔진 Rule Type 확장 (BE + FE) [v3.3, CR-015]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-128 | 6개 규칙 타입 정의 + JSON 템플릿 자동 생성 | Sprint 4 | content_filter, cost_limit, token_limit, rate_limit, model_filter, time_restriction 템플릿 생성 확인 | BE | 미완료 |
| PRD-129 | FE Policies 페이지에 규칙 타입 select + 자동 JSON 템플릿 | Sprint 12 | 타입 변경 시 JSON 에디터에 템플릿 자동 채움 | FE | 미완료 |
| - | generateRuleTemplate() 함수 구현 | PRD-128 | 6개 타입별 올바른 JSON 구조 반환 | FE | 미완료 |

---

### Sprint 26: RAG 평가 LLM Judge (Python + BE + FE) [v3.4, CR-016]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PY-029 | LLM Judge 함수 구현 (_llm_judge_faithfulness, _llm_judge_context_relevancy, _llm_judge_answer_relevancy) | Sprint 23 | Claude Haiku API 호출 → 점수+근거 반환 | Python | 미완료 |
| - | _call_llm_for_score() 공통 함수 (Claude Haiku API 호출) | PY-029 | 프롬프트→점수(0.0~1.0)+reasoning 반환 | Python | 미완료 |
| PRD-130 | evaluate_rag() API에 mode 파라미터 추가 (fast/accurate) | PY-029 | fast=임베딩 유사도, accurate=LLM Judge 분기 검증 | BE+Python | 미완료 |
| PRD-131 | FE RagEvaluation 페이지에 Fast/Accurate 라디오 버튼 | PRD-130 | 모드 선택 → API 호출 시 mode 전달 | FE | 미완료 |
| - | 평가 결과에 judge_reasoning 접이식 패널 추가 | PRD-131 | Accurate 모드 결과에서 근거 표시 | FE | 미완료 |

---

### Sprint 27: 워크플로우 ConfigPanel 완성 (BE + FE) [v3.5, CR-017]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-132 | WorkflowStep record에 name 필드 추가 + @JsonIgnoreProperties + @JsonAlias("dependencies") | Sprint 6 | 기존 JSON 호환 + name 필드 정상 저장 | BE | 미완료 |
| PRD-133 | ConfigPanel 전체 StepType별 설정 폼 구현 | Sprint 19 | LLM_CALL, TOOL_CALL, CONDITION, PARALLEL, HUMAN_INPUT, ACTION 6가지 설정 편집 가능 | FE | 미완료 |
| - | LLM_CALL 설정: connection_id, model, prompt, system, temperature, tool_choice, allowed_tools, blocked_tools, response_schema | PRD-133, Sprint 20 | 모든 필드 입력→JSON 반영 검증 | FE | 미완료 |
| - | ACTION 설정: type(WRITE/NOTIFY), adapter, destination, payload ({{step.output}} 변수 치환) | PRD-133 | 변수 치환 가이드 인라인 표시 + payload 정상 반영 | FE | 미완료 |
| - | 스키마 프리셋 (분류/요약/추출) 제공 | PRD-133, Sprint 21 | 프리셋 선택 → response_schema 자동 채움 | FE | 미완료 |

---

### Sprint 34: Metronic 인프라 + 레이아웃 교체 (FE) [v5.0, CR-026]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Tailwind CSS 4 + Metronic 의존성 추가 | 없음 | npm run dev 정상 기동 | FE | 완료 |
| - | Metronic UI 컴포넌트 ~25개 선별 복사 | 없음 | 컴포넌트 import 정상 | FE | 완료 |
| - | CSS 변수 커스터마이징 (Aimbase 브랜드 색상) | 없음 | 색상 테마 적용 확인 | FE | 완료 |
| - | AppShell 레이아웃 교체 (인라인→Tailwind) | Tailwind 설치 | 전체 레이아웃 정상 | FE | 완료 |
| - | Sidebar(LNB) 교체 (이모지→Lucide, 인라인→Tailwind) | Tailwind 설치 | 네비게이션 + 활성 상태 정상 | FE | 완료 |
| - | PageHeader 교체 | Tailwind 설치 | 제목/액션 영역 정상 | FE | 완료 |

---

### Sprint 35: 공통 컴포넌트 교체 (FE) [v5.0, CR-026]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | ActionButton → Metronic Button 래퍼 | Sprint 34 | 5개 variant 시각 확인 | FE | 완료 |
| - | Badge → Metronic Badge 래퍼 | Sprint 34 | 6개 color 시각 확인 | FE | 완료 |
| - | Modal → Metronic Dialog 래퍼 | Sprint 34 | 열기/닫기 정상 | FE | 완료 |
| - | DataTable → Metronic Table 기반 | Sprint 34 | hover + click 정상 | FE | 완료 |
| - | FormField + inputStyle/selectStyle/textareaStyle 교체 | Sprint 34 | 폼 입력 정상 | FE | 완료 |
| - | StatCard, EmptyState, LoadingSpinner 교체 | Sprint 34 | 렌더링 정상 | FE | 완료 |
| - | theme.ts → CSS 변수 브릿지 전환 | Sprint 34 | 기존 페이지 색상 유지 | FE | 완료 |

---

### Sprint 36: 기본 CRUD 페이지 교체 (FE) [v5.0, CR-026]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Login 페이지 스타일 교체 | Sprint 35 | 로그인 폼 동작 정상 | FE | 완료 |
| - | Dashboard 페이지 스타일 교체 | Sprint 35 | StatCard + 로그 카드 표시 정상 | FE | 완료 |
| - | Connections 페이지 스타일 교체 | Sprint 35 | 카드 CRUD + 모달 정상 | FE | 완료 |
| - | Schemas 페이지 스타일 교체 | Sprint 35 | DataTable + 편집 패널 정상 | FE | 완료 |
| - | Policies 페이지 스타일 교체 | Sprint 35 | 아코디언 + 모달 CRUD 정상 | FE | 완료 |
| - | Prompts, Knowledge, MCPServers, Auth 페이지 스타일 교체 | Sprint 35 | 각 페이지 CRUD 정상 | FE | 완료 |

---

### Sprint 37: 고급 페이지 교체 (FE) [v5.0, CR-026]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Workflows 목록 + WorkflowDetail 스타일 교체 | Sprint 35 | 목록→상세 흐름 정상 | FE | 완료 |
| - | RagEvaluation 페이지 스타일 교체 | Sprint 35 | 메트릭 카드 표시 정상 | FE | 완료 |
| - | Documents 페이지 스타일 교체 (Tabs 적용) | Sprint 35 | 탭 전환 + 업로드 정상 | FE | 완료 |
| - | Projects 페이지 스타일 교체 | Sprint 35 | 카드 CRUD 정상 | FE | 완료 |
| - | Monitoring 페이지 스타일 교체 (Recharts 유지) | Sprint 35 | 차트 렌더링 정상 | FE | 완료 |

---

### Sprint 38: WorkflowStudio + 플랫폼 페이지 교체 (FE) [v5.0, CR-026]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | WorkflowStudio 주변 UI 교체 (React Flow 캔버스 유지) | Sprint 35 | 노드 드래그&드롭, 연결, 저장, 실행 정상 | FE | 완료 |
| - | NodePalette, StudioToolbar, ConfigPanel 스타일 교체 | Sprint 35 | 설정 폼 입력 정상 | FE | 완료 |
| - | WorkflowNode 카드 스타일 교체 (Handle 유지) | Sprint 35 | 노드 표시 + 연결점 정상 | FE | 완료 |
| - | Tenants, Subscriptions, ApiKeys, PlatformMonitoring 교체 | Sprint 35 | 플랫폼 CRUD 정상 | FE | 완료 |

---

### Sprint 39: 정리 + 최종 검증 (FE) [v5.0, CR-026]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | theme.ts 잔여 인라인 참조 정리 | Sprint 36~38 | 인라인 스타일 잔여물 제거 | FE | 완료 |
| - | 미사용 코드 제거 (hover useState 등) | Sprint 36~38 | Tailwind hover: 클래스로 전환 완료 | FE | 완료 |
| - | 전체 페이지 시각 + 반응형 검증 | Sprint 36~38 | 20+ 페이지 정상 | FE | 완료 |
| - | npm run build 정상 + tsc --noEmit 통과 | Sprint 36~38 | 빌드 에러 없음 | FE | 완료 |
| - | 설계 문서 최종 갱신 (T2-1, CLAUDE.md, T1-7) | Sprint 38 | 문서 현행화 완료 | FE | 완료 |

---

### Sprint 42: 성능/퀄리티 메커니즘 (BE) [v6.0, CR-031]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-211 | PostCompactRecoveryService 구현 | Sprint 1(ContextWindowManager) | 압축 후 최근 파일 5개 + 메모리 재주입 확인 | BE | ✅ 구현완료 |
| PRD-212 | MICRO_COMPACT 0비용 최적화 | Sprint 1(ConversationSummarizer) | Haiku 호출 없이 마커 대체 동작 확인 | BE | ✅ 구현완료 |
| PRD-213 | MemoryAutoExtractService 구현 | Sprint 1(OrchestratorEngine) | 5턴 이상 대화 종료 시 LONG_TERM 메모리 자동 생성 확인 | BE | ✅ 구현완료 |
| PRD-214 | ModelConfig ThinkingMode + AnthropicAdapter 분기 | Sprint 1(AnthropicAdapter) | ADAPTIVE 모드 → `{"type":"adaptive"}` API 파라미터 전송 확인 | BE | ✅ 구현완료 |
| PRD-215 | ToolResultCompactor 구현 | Sprint 3(ToolCallHandler) | 도구별 축약 전략 적용 + compact_output 생성 확인 | BE | ✅ 구현완료 |
| PRD-216 | SubagentProgressReporter 구현 | Sprint 41(SubagentRunner) | 30초 주기 progressSummary SSE 푸시 확인 | BE | ✅ 구현완료 |

---

### Sprint 43: 프로바이더 확장 (BE + FE) [v6.0, CR-032]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-217 | OpenAICompatibleAdapter 구현 | Sprint 2(ConnectionAdapterFactory) | base_url + api_key로 DeepSeek/Groq 채팅 성공 | BE | ✅ 구현완료 |
| PRD-218 | BedrockAdapter 구현 + Gradle 의존성 | Sprint 2(ConnectionAdapterFactory) | AWS Bedrock Claude/Llama 채팅 성공 | BE | ✅ 구현완료 |
| PRD-219 | VertexAIAdapter 구현 + Gradle 의존성 | Sprint 2(ConnectionAdapterFactory) | Vertex AI Gemini/Claude 채팅 성공 | BE | ✅ 구현완료 |
| PRD-220 | SubagentRequest 라우팅 확장 | Sprint 41(SubagentRunner) | preferredConnectionId 지정 시 해당 커넥션 사용 확인 | BE | 미구현 |
| PRD-221 | Connection 생성 폼 동적 필드 | Sprint 11(FE Connection) | adapter별 동적 입력 필드 렌더링 확인 | FE | 부분 구현 |
| - | ConnectionAdapterFactory switch 확장 | PRD-217~219 | 4개 신규 adapter 분기 동작 확인 | BE | ✅ 구현완료 |
| - | ConnectionAdapter enum + normalizeAdapterType 확장 | PRD-217~219 | openai_compatible/bedrock/vertex_ai 정규화 확인 | BE | ✅ 구현완료 |

---

### Sprint 44: 에이전트 구조적 사고 체계 (BE + FE) [v6.1, CR-033]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-222 | EnterPlanModeTool — Plan 도메인 + 계획모드 진입 | Sprint 3(ToolRegistry), CR-006(ToolFilterContext), CR-029(EnhancedToolExecutor) | 계획 모드 진입 시 readOnlyMode 활성화 + 쓰기 도구 차단 확인 | BE | ✅ 구현완료 |
| PRD-223 | ExitPlanModeTool — 계획모드 종료 + 실행 전환 | PRD-222 | 계획 확정 + planModeActive=false 복원 + 쓰기 도구 재활성화 확인 | BE | ✅ 구현완료 |
| PRD-224 | VerifyPlanExecutionTool — 계획 대비 실행 검증 | PRD-223 | 완료율 산출 + 미완료 gap 식별 + 100% 시 COMPLETED 전환 확인 | BE | ✅ 구현완료 |
| PRD-225 | TodoWriteTool — 세션 체크리스트 | Sprint 1(SessionStore), CR-029(EnhancedToolExecutor) | todos 전체 교체 + Redis 캐시 + DB 영속 확인 | BE | ✅ 구현완료 |
| PRD-226 | TaskCreate/Get/List — 태스크 생성/조회/목록 | CR-030(SubagentRunner) | SubagentRunner 백그라운드 실행 + 상태 조회 + 목록 필터링 확인 | BE | ✅ 구현완료 |
| PRD-227 | TaskUpdate/Output/Stop — 태스크 수정/출력/중지 | PRD-226 | large_output 저장 + 실행 중 태스크 취소 + COMPLETED 수정 거부 확인 | BE | ✅ 구현완료 |
| FE-015 | Plan/Todo/Task 대시보드 — 세션 상세 확장 | PRD-222~227, Sprint 11(FE Sessions) | 3개 탭 패널 렌더링 + SSE 실시간 업데이트 확인 | FE | ✅ 구현완료 |
| - | Flyway V42 마이그레이션 (plans + todos + subagent_runs 확장) | V41 이후 | 마이그레이션 성공 + 테이블 생성 확인 | BE | ✅ 구현완료 |
| - | BIZ-052~056 비즈니스 규칙 구현 검증 | PRD-222~227 | Plan 읽기전용 모드, 세션당 Plan 1개, FSM 전이, Task 5개 제한 검증 | BE | ✅ 구현완료 |

---

### Sprint 46: Tool/Policy 확장성·자동화 (BE + FE) [v6.2, CR-035]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-234 | CronScheduleManager — Spring TaskScheduler 래핑, scheduled_jobs 테이블, 서버 기동 시 active job 로드 | Sprint 6(WorkflowEngine), Sprint 9(TenantContext) | Cron 표현식 등록 + 지정 시각 워크플로우/도구 자동 실행 확인 | BE | 완료 |
| PRD-235 | ScheduleCronTool + CronListTool + CronDeleteTool — LLM 자율 Cron CRUD | PRD-234 | 테넌트당 50개 제한 + 최소 1분 간격 + 3회 실패 시 비활성화 확인 | BE | 완료 |
| PRD-236 | SkillInvokeTool — 재사용 프롬프트+도구 조합 경량 실행 | Sprint 3(ToolRegistry), CR-029(EnhancedToolExecutor) | skills 테이블 기반 단일 LLM 호출 + 결과 반환 확인 | BE | 완료 |
| PRD-237 | ToolSearchTool — ToolContractMeta tags/capabilities/description 키워드 검색 | Sprint 3(ToolRegistry) | ToolRegistry.searchTools() 키워드 매칭 + 결과 반환 확인 | BE | 완료 |
| PRD-238 | Python 사이드카 Firecrawl 어댑터 — scraper.py firecrawl 모드, Self-hosted 지원 | Sprint 15(Python 사이드카) | firecrawl-py 의존성 + API Key 미설정 시 js_render 폴백 확인 | Python | 완료 |
| PRD-239 | BE 지식소스 Firecrawl 모드 — KnowledgeSource.crawl_mode + IngestionPipeline 분기 | PRD-238, Sprint 5(RAG) | crawl_mode 선택 시 Firecrawl 경유 인제스션 + FE 크롤링 모드 선택 확인 | BE | 완료 |
| PRD-240 | DOMAIN_FILTER 규칙 타입 — PolicyEngine 도메인 필터링 | Sprint 4(PolicyEngine) | ALLOWLIST/BLOCKLIST 모드 + 와일드카드 서브도메인 + 차단 시 DENY 반환 확인 | BE | 완료 |
| FE-017 | 스케줄/스킬/도구탐색/도메인필터 관리 UI | PRD-234~240, Sprint 11(FE 기본) | 스케줄 모니터링 탭 + 스킬 관리 페이지 + 도구 탐색 패널 + 정책 도메인 필터 UI 렌더링 확인 | FE | 완료 |
| - | Flyway V20 (Master: scheduled_jobs) + V44 (Tenant: skills) 마이그레이션 | V19/V43 이후 | 마이그레이션 성공 + 테이블 생성 확인 | BE | 완료 |
| - | BIZ-057~065 비즈니스 규칙 구현 검증 | PRD-234~240 | 스케줄 제한, 스킬 규칙, Firecrawl 폴백, 도메인 필터링 검증 | BE | 완료 |

---

### Sprint 47: 핵심 도구 네이티브화 (BE) [v6.3, CR-037]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-241 | BashTool — ProcessBuilder 셸 명령 실행, 위험 명령 차단 목록 | Sprint 3(ToolRegistry), CR-029(EnhancedToolExecutor) | 타임아웃 120초 + stdout/stderr 분리 캡처 + WorkspaceResolver 작업 디렉토리 제한 확인 | BE | ✅ 구현완료 |
| PRD-242 | FileWriteTool — 신규 파일 생성 (SafeEditTool 보완) | Sprint 3(ToolRegistry), CR-029(EnhancedToolExecutor) | 부모 디렉토리 자동 생성 + 기존 파일 덮어쓰기 경고 + WorkspacePolicyEngine 경로 검증 확인 | BE | ✅ 구현완료 |
| PRD-243 | WebSearchTool — Tavily API 우선 + DuckDuckGo HTML 폴백 | Sprint 2(Connection), Sprint 3(ToolRegistry) | Connection에서 API Key 조회 + title/url/snippet 구조화 반환 + 폴백 동작 확인 | BE | ✅ 구현완료 |
| PRD-244 | SuggestBackgroundPR — Git 커밋 + GitHub PR 자동 생성 | Sprint 3(ToolRegistry), CR-029(EnhancedToolExecutor) | ProcessBuilder git 명령 + GitHub REST API + Connection 토큰 조회 확인 | BE | ✅ 구현완료 |
| FE-018 | 도구 목록 자동 노출 (ToolRegistry 기반) | PRD-241~244, Sprint 12(FE 확장) | 기존 도구 목록 페이지에 4종 자동 노출 확인 | FE | ✅ 구현완료 |

---

### Sprint 48: 에이전트 자율성 강화 (BE + FE) [v6.4, CR-038]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-245 | ListMcpResourcesTool — MCP 리소스 목록 탐색 | Sprint 3(MCP), CR-029(EnhancedToolExecutor) | 연결된 서버의 리소스 URI/name/mimeType 반환 확인 | BE | ✅ 구현완료 |
| PRD-246 | ReadMcpResourceTool — MCP 리소스 읽기 | PRD-245 | text/blob 콘텐츠 반환 + 32KB 트렁케이션 확인 | BE | ✅ 구현완료 |
| PRD-247 | RemoteTriggerTool — 이벤트 기반 즉시 트리거 | CR-035(CronScheduleManager) | 워크플로우/도구 즉시 실행 + 분당 10회 제한 확인 | BE | ✅ 구현완료 |
| PRD-248 | BriefTool — 세션 브리핑 | Sprint 1(SessionStore), CR-029(EnhancedToolExecutor) | 최근 50개 메시지 기반 요약 생성 + 캐시 확인 | BE | ✅ 구현완료 |
| FE-019 | 세션 브리핑 패널 — 세션 상세 확장 | PRD-248, Sprint 11(FE Sessions) | Brief 탭 렌더링 + 수동 생성 버튼 확인 | FE | ✅ 구현완료 |
| - | Flyway V45 마이그레이션 (session_briefs) | V44 이후 | 마이그레이션 성공 + 테이블 생성 확인 | BE | ✅ 구현완료 |
| - | BIZ-066~069 비즈니스 규칙 구현 검증 | PRD-245~248 | 32KB 트렁케이션, 분당 10회 제한, 캐시 TTL, 50개 메시지 제한 검증 | BE | ✅ 구현완료 |

### CR-147: 스킬 묶음 범용화 (BE + FE + 인프라) [v3.3, CR-147]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| - | Flyway Master V68(플랫폼 공용 묶음), V69(설정값, 노출 정책), Tenant V72(테넌트 전용 묶음) | Master V67, Tenant V71 이후 | 로컬 Flyway 적용 성공 | BE | 미착수 |
| PRD-341 | 묶음 올리기 검사, 판 저장, 테넌트와 플랫폼 API | 마이그레이션 | 계기 스킬 올리기 200 과 경고 1건, 같은 내용 재업로드 created=false | BE | 미착수 |
| PRD-342 | SkillCatalog 이름 해석 | PRD-341 | 테넌트 전용 우선, 판 지정 | BE | 미착수 |
| PRD-343 | skill_open, skill_read 도구와 노출 정책 | PRD-342 | API 연결 AGENT_CALL 로 열기, 읽기 | BE | 미착수 |
| PRD-344 | skill-sandbox 이미지와 compose, skill_run | PRD-343 | 계기 스킬 스크립트 3개와 워드 조립이 로컬 도커에서 돈다 | BE, 인프라 | 미착수 |
| PRD-345 | LLM_CALL 붙이기, AGENT_CALL 목록과 판 고정, STEP_START 기록 | PRD-343 | 로컬 워크플로우 run | BE | 미착수 |
| PRD-346 | 러너 skill_set, 머리글, /mcp-skills, NATIVE 통로 | PRD-345 | 로컬 러너 세 모드 같은 결과 | BE | 미착수 |
| FE-038~040 | 스킬 화면 묶음형 탭, 공용 스킬 화면, 단계 스킬 지정 | PRD-341, PRD-345 | 로컬 화면 확인 (화면 컨셉 승인 뒤) | FE | 미착수 |

### CR-161: 커넥션 그룹 경로 확장과 CLI 계정 한도 넘기기 (BE + FE + 실행기) [v3.4, CR-161]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-347 | 그룹 공통 실행(고정, 넘길 실패 분류, 테넌트별), 일반, 도구 루프, 실시간 채팅 | CR-015 | 로컬 채팅 3경로를 그룹으로 호출, 실행 기록 connection_id | BE | 설계중 |
| PRD-348 | LLM_CALL, AGENT_CALL, LARGE_INPUT 단계 connection_group_id, 강제 취소 정리 | PRD-347 | 로컬 워크플로우 run 이벤트의 connection_id | BE | 설계중 |
| PRD-349 | 실행기 한도 감지(cli_account_limited), /v1/chat 오류 본문 | - | 단위시험 TC-CG-118~121, 개발기 한도 계정으로 실제 확인 | BE(실행기) | 설계중 |
| FE-041 | ConfigPanel 커넥션 그룹 칸 | PRD-348 | 로컬 화면 확인 (화면 컨셉 승인 뒤) | FE | 설계중 |
| - | 개발기 bp 계열 계정 폴더 3개, 커넥션, 그룹, bp-office 워크플로우 단계 | 위 전부 | bp 테넌트 호출이 세 계정에 나뉜다 | 인프라 | 설계중 |

---

### CR-164: 개발 작업 상태 원천과 상태 변경 알림 (BE) [v3.5, CR-164]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-350 | dev_work_items, dev_work_item_changes(테넌트 V74), 상태 API, 상태 변경 이벤트 | - | 단위시험 TC-DW-101~106, 로컬 API 호출 | BE | 설계중 |
| PRD-351 | 실행 입력 `_dev_work_item` 검사, 시작과 종료 잇기, 종료 신호 빈자리 2곳 | PRD-350 | TC-DW-107~112, 로컬 실행 성공과 실패 | BE | 설계중 |
| PRD-352 | trigger_config 이벤트 트리거 실행 | PRD-350 | TC-DW-113~115, 로컬 Aimbase 에서 bp-office 로컬 창구로 실제 보내기 | BE | 설계중 |
| PRD-353 | http_request 연결 인증 머리값 가림 | - | TC-DW-116~118 | BE | 설계중 |

### CR-166: 같은 목소리 음성 생성기 (BE + 생성기 컨테이너 + 인프라) [v3.5, CR-166]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-356 | 생성기 컨테이너(PyTorch CPU fp32, qwen-tts 0.1.1, 한 번에 한 문장, 코어 8개 상한) | - | 생성기 단위시험, 로컬에서 같은 문장을 두 번 만들어 같은 소리 | 생성기 | 설계중 |
| PRD-355 | 음색 field-voice-07 등록 | PRD-356 | 만든 소리가 분류대 299개와 같은 길이, 높이 범위 | 생성기 | 설계중 |
| PRD-354 | tts-jobs 맡기기, 조회, 차례, 같은 글, 대기 상한, 보관 | PRD-356 | 단위시험 TC-TTS-101 ~ 116, 로컬 bootRun 으로 맡기기와 조회 | BE | 설계중 |
| - | 59 compose 서비스, deploy.sh tts, 모델 볼륨 | 위 전부 | bp-wms 키로 맡기기와 조회, 생성 중 api 응답 시간 | 인프라 | 설계중 |

---

### CR-165: 음성 합성 맥 엔진과 목소리 선택 (BE + 맥 엔진) [v3.6, CR-165]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-360 | 맥 음성 엔진(mlx-audio, Qwen3-TTS 1.7B Base bf16, launchd, 한 번에 하나), 첫 목소리 후보3 | - | 엔진 단위시험, 맥에서 같은 글 두 번이 같은 소리 | 맥 엔진 | 설계중 |
| PRD-358 | 날짜·시각 읽는 말 바꾸기 | - | 단위시험 TC-TTS-201 ~ 210 | BE | 설계중 |
| PRD-359 | 목소리 목록 조회 `GET /speech/voices`, 플랫폼 설정 `tts.*` | - | 단위시험 TC-TTS-221 ~ 223 | BE | 설계중 |
| PRD-357 | `POST /speech/tts` 목록 목소리 길, OpenAI 전환, 엔진 머리글 | PRD-358, PRD-359, PRD-360 | 단위시험 TC-TTS-211 ~ 220, 로컬 bootRun 과 맥 엔진으로 브리핑 글, 맥 엔진을 내리면 가짜 OpenAI 로 넘어감 | BE | 설계중 |
| - | 공유기 포트 전달, 개발기 `.env` 키 변수, bp_office `tts_local` 연결 | 위 전부 | 개발기에서 bp_office 키로 목록 목소리 한 번 | 인프라 | 설계중 |

---

### CR-167: 운영 Aimbase 에 같은 목소리 음성 생성기 올리기 (생성기 + 인프라) [v3.7, CR-167]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-361 | 창구와 모델 프로세스 분리, 필요할 때 싣기, 쉬면 내리기, 실패 뒤 쉬기, 실린 동안의 메모리 줄이기 | PRD-356 | 단위시험 TC-TTS-157 ~ 166, 59 에서 내린 뒤 메모리, 다시 실은 뒤 같은 소리, 첫 문장 10분 안 | 생성기 | 설계중 |
| PRD-362 | 운영 chaws 생성기 서비스, `deploy.sh chaws-tts`, 운영 api 에 CR-166 창구와 테넌트 이력표 | PRD-361, PRD-354 | 생성 중 운영 3PL 응답, 코어와 메모리 상한, 운영 `wms.field_voice_clips` 1행 이상 | 인프라 | 설계중 |

### CR-169: 구독 관리 화면과 API 에서 테넌트 분당 요청 한도 바꾸기 (BE + FE) [v3.9, CR-169]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-087 | 구독 변경 API 의 `apiRpmLimit`, 음수와 정수가 아닌 값 거절 | CR-013 | 단위시험 TC-SUB-001 ~ 009, 시험항목 IT-01-017 ~ 020, 025 | BE | 완료 |
| PRD-087 | 「구독 관리」 화면 칸을 서버 값과 맞춤, 편집 창 값 검사, 저장 실패 표시 | 위 API | 시험항목 IT-01-021 ~ 024 | FE | 완료 |

### CR-170: 사이드카 지식소스 전체 삭제와 검색 결과 문서 ID 2건 (Python + BE) [v3.10, CR-170]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-052 | 사이드카 문서 넣기는 같은 문서 ID 만 바꾸고, 동기화는 지식소스를 한 번만 비운다 | CR-011, CR-142 | 단위시험 TC-PY-RAG-008 ~ 012, TC-RAG-006 ~ 008, 시험항목 IT-07-001 ~ 003, 005, 006 | Python, BE | 완료 |
| PRD-053 | 검색 응답에 `documentId`, `vectorScore` | CR-002 | 단위시험 TC-PY-RAG-013, 014, TC-RAG-009 ~ 011, 시험항목 IT-07-004 | Python, BE | 완료 |

### CR-171: 음성 생성기 무음 기준과 무음 작업 재사용 (Python + BE) [v3.11, CR-171]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-355 | 생성기 무음 기준을 음색 설정 `silent_peak_db` 로 빼고 뒤처리와 맞춘다 | CR-166 | 단위시험 TC-TTS-152 ~ 154, 맥 실모델과 59 에서 일, 이, 육, 팔 | Python | 완료 |
| PRD-354 | 빈 소리로 끝난 작업을 재사용하지 않는다 | CR-166 | 단위시험 TC-TTS-117, 로컬 api, 59 | BE | 완료 |

### CR-176: 음성 생성기 같은 글 다른 차례 (Python + BE) [v3.13, CR-176]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-355 | 생성기 `/synthesize` 가 차례를 받아 시도 씨앗 시작값을 `씨앗 + 차례 * 시도 횟수` 로 옮긴다 | CR-166 | 단위시험 TC-TTS-167, 맥 실모델과 59 에서 「에스, 팔십이번」 차례 0, 1, 2 | Python | 진행중 |
| PRD-354 | 맡기기 차례 칸과 상한 설정, 재사용 열쇠에 차례, `tts_jobs.take` | CR-166, CR-171 | 단위시험 TC-TTS-116, 118, 119, 로컬 api, 59 | BE | 진행중 |

### CR-174: 품고 API 변경 수리 워크플로우와 실행기 권한 (BE + 실행기 + 인프라) [v3.12, CR-174]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-363 | 실행 입력 `_callback` 검사와 RunCompleted 때 결과 POST, 재시도 설정 | CR-164 | 단위시험 TC-WF-034 ~ 037, 로컬 가짜 수신기 | BE | 설계중 |
| PRD-364 | 승인 시한 감시기(테넌트 순회, timeout 닫기, run failed, RunCompleted) | CR-122 | 단위시험 TC-WF-038 ~ 040, 로컬 | BE | 설계중 |
| PRD-365 | 단계 틀 변수 `{{run.id}}`, `{{run.workflow_id}}`, `{{run.session_id}}` | 없음 | 단위시험 TC-WF-041 | BE | 설계중 |
| PRD-367 | 실행기 이미지 git, gh, openssh-client. 수리 실행기 env 에만 GitHub 토큰 | CR-173 | 59 실행기에서 git, gh 버전, PR 생성 | 실행기 | 설계중 |
| PRD-366 | 테넌트 `bp_3plgw`, 실행기 `aimbase-agent-3plgw`(59, chaws), CLI 연결 셋과 묶음, HTTP 연결 둘, 워크플로우 `poomgo-change-repair`, 설치 스크립트 대상 `3plgw` | CR-161, CR-173, 위 셋, 3PLGW API 계약 | 59 에서 가짜 품고 변경 웹훅부터 제안, PR, 승인, 반영 요청, 회신까지. 거절과 시한 초과 회신. 3PLcore 시험항목 | BE, 인프라 | 설계중 |


### CR-175: 채팅 위젯 대화 기본기와 모델 고르기 (BE + 관리 화면 + 위젯) [v3.13, CR-175]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|

### CR-191: 테넌트 분당 요청 한도가 플랜과 이어지지 않는 결함 (BE + FE) [v3.27, CR-191]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-080, PRD-087 | 플랜 설정 읽기, 테넌트 생성과 구독 변경의 플랜 확인과 한도 채우기, 구독 행이 없을 때의 한도, 운영 설정 「플랜」 묶음과 저장 검사, master V94 | CR-169 | 단위시험 TC-PLAN-001 ~ 011, 시험항목 IT-01-031 ~ 036, 037 | BE | 완료 |
| PRD-376 | 플랜 목록 API | 위 BE | 단위시험 TC-PLAN-012, 시험항목 IT-01-031 | BE | 완료 |
| PRD-080, PRD-376 | 「테넌트 관리」 생성 창 플랜 선택지, 표의 플랜 배지, 「운영 설정」 플랜 카드와 저장 실패 표시 | PRD-376 | 시험항목 IT-01-037, 036 | FE | 완료 |
| PRD-369 | 메시지 순번 부분 고유 인덱스, turn_id, delete_reason, 동기 저장과 순번 지정, 되감기와 CLI 작업자 닫기, done 칸(turn_id, turn_seq, model) | CR-083 | 단위시험 TC-CHT-001 ~ 005, 로컬 | BE | 구현완료 |
| PRD-370 | message_feedback, 평가 남기기, 취소, 관리 목록 API | PRD-369 | 단위시험 TC-CHT-006 ~ 008 | BE | 구현완료 |
| PRD-371 | 연결 config models 검사, `llm.default-model` 이전(연결 팩토리, 첨부 판정, 모델 라우터), thinking 칸과 supportsThinkingOverride, 위젯 설정 조회, 실행기 모델 바뀜 재기동과 대화 전체 재전달, CLI 생각 켜고 끄기와 생각 내용 전달 | CR-040 | 단위시험 TC-CHT-009 ~ 011, 015 ~ 017, 실행기 단위시험 | BE, 실행기 | 구현완료 |
| PRD-372 | 후속 질문과 제목 API, 프롬프트 틀, title_source | PRD-369, CR-036 | 단위시험 TC-CHT-012 ~ 014 | BE | 구현완료 |
| FE-042 | 연결 편집 「허용 모델」 칸 | PRD-371 | 로컬 화면 | FE | 구현완료 |
| FE-043 | 응답 평가 목록 화면 | PRD-370 | 로컬 화면 | FE | 구현완료 |
| PRD-368, PRD-373, PRD-374, PRD-375 | 위젯 화면 전부(응답 중지, 다시 생성, 질문 수정, 평가, 모델 선택, 후속 질문, 첫 화면, 읽기 편의, 무채색, 글자 크기) | 위 BE 전부 | 통합 시험항목 1 ~ 17 (CR-175 설계 9.2) | 위젯 | 구현완료 |
| (레포 간) | bp-backoffice2 CS 문의 상세: scopes 전달, 추천 질문과 안내, 글자 크기 기본값 | 위젯 | 백오피스2 화면에서 마이크, 추천 질문 확인 | bp-backoffice2 | 요청함(11-11 scopes, 추천 질문, 글자 크기. 11-12 로더 주소 판 표시) |

### CR-177: 위젯 틀 나누기와 영어 화면 (BE + 위젯) [v3.18, CR-177]

설계 상세: [CR-177_위젯_틀_나누기와_영어_화면.md](CR-177_위젯_틀_나누기와_영어_화면.md) 9절. 틀 사용법: [guides/chat-widget-frame.md](guides/chat-widget-frame.md)

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-402 | 위젯 설정 조회 `locale`, 이유 이름 `labels`, 런타임 설정 읽기가 새 값 모양을 받게, 마스터 V80 | CR-175 | 단위시험 TC-CHT-030 ~ 032, 로컬 Flyway | BE | 설계중 |
| PRD-400 | `src/frame/` 자리 16개, 기능 등록표, 위젯 본체를 틀 위로 옮기기(+ 메뉴, 더 보기 메뉴, 글자 크기 기능, 응답 자리, 알림, 대화 동작, 지난 대화 열기, 스트림 중간 오류) | CR-175 | typecheck, build, 로컬 화면, CR-175 통합 시험항목 1 ~ 17 다시 | 위젯 | 설계중 |
| PRD-401 | 문구표 ko, en, 화면 언어 기능, 옵션과 속성 `locale`, 붙이는 앱 글의 언어별 값 | PRD-400, PRD-402 | 통합 시험항목 영역 10 | 위젯 | 설계중 |
| (안내) | 틀 사용법 문서, 다른 건의 자리 요청 반영(CR-178 ~ CR-186) | - | 각 건에 [회신] | 문서 | 완료 |
### CR-178: 위젯 지난 대화 목록과 프로젝트 묶기 (BE + 실행기 + 위젯) [v3.24, CR-178]

설계 상세: [CR-178_위젯_지난_대화_목록과_프로젝트_묶기.md](CR-178_위젯_지난_대화_목록과_프로젝트_묶기.md) 10절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-423, PRD-425 | 테넌트 V81 chat_projects, chat_project_files, conversation_sessions.chat_project_id, 마스터 V81 런타임 설정 4개 | CR-175 | Flyway 로 한 번 돌려 확인 | BE | 설계중 |
| PRD-420, PRD-421, PRD-422 | 대화 목록, 이어보기, 대화 바꾸기와 삭제 API | 위 마이그레이션 | 단위시험 TC-CHT-040 ~ 044 | BE | 설계중 |
| PRD-423, PRD-424, PRD-425 | 프로젝트, 자료 API, 대화 요청 `chat_project_id` | 위 마이그레이션 | 단위시험 TC-CHT-045 ~ 047 | BE | 설계중 |
| PRD-426 | 프로젝트 지시문 프롬프트 틀, 이번 질문 몫 표시, 실행기 메시지 칸 `turn_scoped` 와 CLI 작업자 처리 | CR-175 | 단위시험 TC-CHT-048, 로컬 API 연결과 실행기 연결 | BE, 실행기 | 설계중 |
| PRD-427 | 관리용 대화 API 위젯 토큰 거절, 위젯 설정 `history_enabled` 와 상한 두 칸 | | 단위시험 TC-CHT-049 | BE | 설계중 |
| PRD-420 ~ PRD-425 | 위젯 `src/features/history/` 왼쪽 칸, 더 보기와 + 메뉴 항목, 프로젝트 설정 창, 프로젝트로 옮기기 창, 프로젝트 자료에서 창 | 위 BE, CR-177 위젯 틀(dev 25b69c4) | 통합 시험항목 영역 11 (CR-178 설계 9.2) | 위젯 | 설계중 |
| (레포 간) | bp-wes 위젯 토큰 user_ref 전달 | | 백오피스2 화면에서 대화 목록 단추 확인 | bp-wes | CR-179 가 요청 |

### CR-179: 위젯 사용자 선호 기억 (BE + 위젯) [v3.25, CR-179]

설계 상세: [CR-179_위젯_사용자_선호_기억.md](CR-179_위젯_사용자_선호_기억.md) 10절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-440, PRD-442 | 테넌트 V82 widget_user_preferences, conversation_memories.user_id 200자, 프롬프트 틀 2개, 마스터 V82 런타임 설정 6개, 내 선호 조회와 저장 API | CR-175 | 단위시험 TC-CHT-050, 051, 로컬 Flyway | BE | 설계중 |
| PRD-441 | 자동 기억 뽑기 고치기(위젯 대화 두 경로, 질문만, 모델 설정, 프롬프트 틀), 기억 목록과 삭제 API | CR-012, CR-175 | 단위시험 TC-CHT-052 ~ 056 | BE | 설계중 |
| PRD-440, PRD-441 | 대화에 넣기(CR-178 위젯 대화 칸에 위젯 토큰 여부 한 칸, 프롬프트 틀 `widget.user-memory`, 질문마다 붙이는 지시 표시, 일반과 실시간 두 경로) | CR-178 표시 | 단위시험 TC-CHT-057, 058 | BE | 설계중 |
| PRD-440 ~ PRD-442 | 위젯 `src/features/memory.ts` 더 보기 「기억과 선호」, 모델 바꿈 저장과 적용 | CR-177 위젯 틀 | 통합 시험항목 영역 12 | 위젯 | 설계중 |
| (레포 간) | bp-wes 위젯 토큰 user_ref | - | CS 화면에서 상담원마다 기억이 갈림 | bp-wes | 요청 초안(11-13) |

### CR-180: 위젯 옆 창 문서 미리보기 (BE + api 이미지 + 위젯) [v3.16, CR-180]

설계 상세: [CR-180_위젯_옆_창_문서_미리보기.md](CR-180_위젯_옆_창_문서_미리보기.md) 10절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-460 | 미리보기 종류(PreviewKind), 산출물 확장자 추가, 미리보기 정보 API, 끝 이벤트 `modified_at`, `preview_kind` | CR-132 | 단위시험 TC-CHT-060, 061, 069 | BE | 설계 |
| PRD-461 | LibreOffice 변환, 쪽 수, 쪽 그림 API, 캐시, 동시 변환과 시간 한도, 산출물 정리 확장, api 이미지(LibreOffice, 한글 글꼴) | PRD-460 | 단위시험 TC-CHT-063 ~ 067 | BE, 인프라 | 설계 |
| PRD-462 | xlsx, csv 표 읽기 | PRD-460 | 단위시험 TC-CHT-062, 068 | BE | 설계 |
| PRD-463 | 위젯 설정 `preview_html_script_sources`, 설정 마이그레이션 마스터 V83 | CR-175 | 로컬 | BE | 설계 |
| PRD-460 ~ PRD-465 | 위젯 옆 창 미리보기 전부(파일 칩, 종류별 보기, HTML 실행 틀, SVG 그림, 넘겨보기와 발표) | 위 BE, CR-177 위젯 틀 | 통합 시험항목 영역 13 (CR-180 설계 9.2) | 위젯 | 설계 |

### CR-181: 위젯 옆 창 문서를 대화로 고치기 (BE + 위젯) [v3.17, CR-181]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-481 | V84 chat_documents, chat_document_versions, 문서 판 저장(StorageService), 세션 문서 목록, 판 본문 API | CR-132 | 단위시험 TC-CHT-070 ~ 072 | BE | 설계중 |
| PRD-480 | 대화 요청 `document_edit`, 고치기 지시 프롬프트 틀 3개, 작업 폴더 바탕 판 맞추기와 되돌리기, `document` 이벤트, 위젯 설정 `document_binary_edit_supported` | PRD-481, CR-175, CR-182 | 단위시험 TC-CHT-073 ~ 077, 로컬 API 연결 html, 로컬 실행기 pptx | BE | 설계중 |
| PRD-481 | CR-180 미리보기 API `version` 인자와 `has_source` | CR-180 서버 dev 반영 | 단위시험 TC-CHT-078 | BE | 설계중 |
| PRD-482 | 되감기 때 판 지운 표시 | PRD-481, CR-175 | 단위시험 TC-CHT-079 | BE | 설계중 |
| PRD-483 | 고치기 요청 `document_edit.selection`, 프롬프트 틀 `widget.document-edit.selection` | PRD-480 | 단위시험 TC-CHT-077 | BE | 설계중 |
| PRD-484 | 되돌리기 API, 판 행 `made_by = RESTORE` | PRD-481 | 단위시험 TC-CHT-071 | BE | 설계중 |
| PRD-480 ~ 484 | 위젯 `src/features/document-edit/` 고치기 입력칸, 선택한 부분 칩, 판 선택, 앞 판 안내 줄과 되돌리기, 고치는 중 덮개, 답 아래 판 카드 | CR-177, CR-180 위젯 dev 반영, CR-180 `onPreviewSelection` | 통합 시험항목 영역 14 | 위젯 | 설계중 |

### CR-186: 위젯 답 읽어주기와 실시간 음성 (BE + 위젯) [v3.19, CR-186]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-580 | 마스터 V89 설정과 scope, 위젯 설정 칸, `POST /chat/tts`, 위젯 경로 맥 엔진 시한 | CR-165, CR-175 | 단위시험 TC-CHT-120 ~ 122 | BE | 설계중 |
| PRD-582 | 입장권, 웹소켓 중계, 보안 설정과 테넌트 머리글 예외, 동시 상한, 감사 로그 | CR-135 | 단위시험 TC-CHT-123 ~ 127, 로컬 맥 받아쓰기 서버 | BE | 설계중 |
| PRD-580, PRD-581 | 위젯 읽어 주기, 음성 대화(`src/features/`) | CR-177 틀, 위 BE | 단위시험 TC-CHT-128, 129, 통합 시험 영역 19 | 위젯 | 설계중 |
| (앞단) | 개발기 59, 운영 nginx 의 `/api/v1/chat/voice/stream` 웹소켓 전환 경로 | PRD-582 | 59 에서 음성 대화 한 바퀴 | 인프라 | 설계중 |
| (레포 간) | bp-wes 위젯 토큰 scopes 에 `chat:tts`, `chat:voice`. bp-backoffice2 scopes 전달 | 위젯 | 백오피스2 에서 두 단추가 보임 | bp-wes, bp-backoffice2 | 요청 전 |

### CR-183: 위젯 데이터 첨부 계산 그래프 수식 (BE + CLI 실행기 + 위젯) [v3.20, CR-183]

설계 상세: [CR-183_위젯_데이터_첨부_계산_그래프_수식.md](CR-183_위젯_데이터_첨부_계산_그래프_수식.md) 10절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-520 | 종류 판정과 열어 보기 검사, 첨부 오류 처리기(`code`, `limit`), 워드와 텍스트 글 블록, 위젯 설정 `attachments`, 마스터 V86 설정 | CR-061, CR-175 | 단위시험 TC-CHT-090, 091, 093, 로컬 Flyway | BE | 설계중 |
| PRD-521 | 표 읽기, 데이터 요약, `data_query`(H2), 도구 붙이기(API 도구 정의, 실행기 허용 도구, `/mcp-data`, 세션 머리글), 테넌트 V86 틀 | PRD-520, CR-147 | 단위시험 TC-CHT-092 ~ 098 | BE, CLI 실행기 | 설계중 |
| PRD-525 | 대화 요청 `render_features`, 틀 붙이기 | CR-036 | 단위시험 TC-CHT-099 | BE | 설계중 |
| PRD-520, PRD-522 ~ PRD-524 | 위젯 본체 첨부 종류와 요청 블록, `src/features/` 그래프, 수식, 이 화면 캡처 | CR-177 틀 dev 반영, 위 BE | 통합 시험항목 영역 16 | 위젯 | 설계중 |

### CR-184: 위젯 이미지 생성 (BE + 관리 화면 + 위젯) [v3.21, CR-184]

설계 상세: [CR-184_위젯_이미지_생성.md](CR-184_위젯_이미지_생성.md) 11절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-540, PRD-542 | 테이블 `chat_generated_images`(테넌트 V87), 설정(마스터 V87), 그림 연결 찾기, OpenAI 그림 만들기 호출, 대화 요청 `image` 분기, 대화 기록 저장, 스트림 이벤트, 응답 중지, 되감기와 대화 지우기의 그림 지운 표시, 그림 받기 API | CR-175 | 단위시험 TC-CHT-100 ~ 107, 109, 로컬 Flyway, 가짜 OpenAI | BE | 설계중 |
| PRD-541 | 바탕 그림(만든 그림, 붙인 그림)으로 고치기 호출 | PRD-540 | 단위시험 TC-CHT-101, 102 | BE | 설계중 |
| PRD-544 | 연결 config 그림 칸, 위젯 설정 `image_generation` | PRD-540 | 단위시험 TC-CHT-100, 108 | BE | 설계중 |
| FE-120 | 연결 편집 그림 모델, 그림 품질, 그림 연결 칸 | PRD-544 | 로컬 | FE | 설계중 |
| PRD-543 | 위젯 그림 만들기(`features/image-gen.ts`) | 위 BE, CR-177 위젯 틀 | 통합 시험항목 영역 17 (CR-184 설계 9.2) | 위젯 | 설계중 |

### CR-185: 위젯 안 승인과 거절 (BE + CLI 실행기 + 관리 화면 + 위젯) [v3.23, CR-185]

설계 상세: [CR-185_위젯_안_승인과_거절.md](CR-185_위젯_안_승인과_거절.md) 10절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-560, PRD-563 | 테넌트 V88 pending_approvals 대화 칸, 마스터 V88 `chat.approval-timeout-seconds`, PolicyEngine 도구 평가, 정책 `tools` 저장 검사, ChatTurnRegistry, ToolApprovalGate(API 도구 실행, 서버 MCP 도구), 스트림 이벤트 2종 | CR-174, CR-175 | 단위시험 TC-CHT-110 ~ 113, 115, 로컬 Flyway | BE | 설계중 |
| PRD-560 | 실행기 MCP 머리글 `X-Aimbase-Session-Id`(CR-183 과 같은 것), 서버 필터 | CR-183 | 단위시험 TC-CHT-116 | BE, CLI 실행기 | 설계중 |
| PRD-561, PRD-562 | 결정 API, 워크플로우 승인 권한(`workflow:approve`, 승인자 목록), 결정한 사람 기록, 한 번만 정하기, 관리자 승인 API, 마감 감시기 대화 승인 | CR-174 | 단위시험 TC-CHT-114, 117, 118 | BE | 설계중 |
| PRD-563, FE-130 | 관리 화면 Policies 「도구 실행 전 승인」 규칙 타입 | 위 BE | 통합 시험항목 영역 18 | 관리 FE | 설계중 |
| PRD-560, PRD-561 | 위젯 `src/features/approval.ts`, 승인 요청 카드 2종, 등록부 한 줄, `allowApproval` 기본값 | CR-177 틀 dev 반영, 위 BE | 통합 시험항목 영역 18 | 위젯 | 설계중 |

---

### CR-182: 채팅 위젯 파일 만들기, 저장, 내보내기, 공유 링크 (BE + 위젯) [v3.24, CR-182]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-500 | 문서 그리기(마크다운 해석, HTML, PDF, DOCX), 서버 도구 create_file(xlsx, pptx, csv 포함, 원본 저장), 도구 주는 조건(`file_create`, API 도구 고리, CLI 실행기 통로 `aimbase-data` 와 `channel_tools`, 머리글 `X-Aimbase-Channel-Tools`), 작업 폴더 할당 넓히기, api 이미지 한글 글꼴 | CR-132, CR-072 | 단위시험 TC-CHT-080 ~ 083, 로컬 API 연결 파일 만들기 | BE | 설계중 |
| PRD-501, PRD-502 | 응답 저장, 대화 내보내기 API, 산출물 API 세션 주인 대조 | CR-175 답 번호 | 단위시험 TC-CHT-084 ~ 085 | BE | 설계중 |
| PRD-503, PRD-504 | chat_shares, 공유 만들기, 목록, 끊기, 공개 열기, 사본 지우기, 위젯 설정 칸 | PRD-502 | 단위시험 TC-CHT-086 ~ 089 | BE | 설계중 |
| PRD-500 ~ PRD-503 | 위젯 기능 파일 셋(대화 내보내기, 공유, 응답 저장)과 `file_create` 싣기 | 위 BE, CR-177 틀 | 통합 시험 영역 15 (CR-182 설계 9.2) | 위젯 | 설계중 |
| (인프라) | 운영 nginx `/share/` 경로, 공개 주소 설정 | PRD-504 | 운영 반영 때 | 운영 | 설계중 |


### CR-193: 검사 반복에 코드 대조 결과를 더하는 기능 (BE + FE) [v3.28, CR-193]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-377 | `SkillScriptRunner` 로 스킬 스크립트 실행 나누기(`SkillRunTool` 동작 그대로) | CR-147 | 단위시험 TC-ECK-015, 기존 SkillRunToolTest | BE | 설계중 |
| PRD-377, BIZ-195 | `CodeCheckRunner`, 검사 반복 회차 흐름(코드 대조, 판정, 지적 합치기), 저장 검증 | 위 BE | 단위시험 TC-ECK-001 ~ 014, 시험항목 IT-23-001 ~ 004, 007 | BE | 설계중 |
| PRD-377 | 편집 속성 패널 「코드 대조」 칸, 실행 상세 반복 이력의 코드 대조 표시 | 위 BE | 시험항목 IT-23-005, 006 | FE | 설계중 |

### CR-202: 위젯 버전 고정 주소와 화면 자료, 말풍선 속성 (BE, 위젯) [v3.37, CR-202]

설계 상세: [CR-202_채팅창_묶음_버전_고정_주소_화면_자료_참고_구획_속성_추가_LexFlo.md](CR-202_채팅창_묶음_버전_고정_주소_화면_자료_참고_구획_속성_추가_LexFlo.md) 10절. LexFlow 검토 회신 R1(차선), R4, R5.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-666, PRD-001, PRD-002 | 대화 요청 칸 `screen_context`, `ScreenContextMessages`(두 구획, `<` 바꿈, 이번 질문 앞 자리), 틀 두 행 마이그레이션 | CR-178 BIZ-172 | 단위시험 TC-CHT-175, TC-CHT-176 | BE | 설계중 |
| PRD-666 | 위젯 `chat-client` 가 화면 자료를 `screen_context` 로 실음 | 위 BE | 단위시험 TC-CHT-178 | 위젯 | 설계중 |
| PRD-667 ~ PRD-669 | 요소 속성 다섯 개, 떠 있는 창 처음 자리, 주 색 변수, 머리 안내 줄 우선순위, 말풍선 숨김 | CR-194, CR-198 | 단위시험 TC-CHT-179, TC-CHT-180 | 위젯 | 설계중 |
| PRD-664 | 패키지 1.0.0, `npm run release`(버전 폴더, manifest), `WebStaticConfig` 버전 폴더 1년 캐시, 폴더 대조 시험 | CR-175, CR-131 | 단위시험 TC-CHT-177 | 위젯, BE | 설계중 |
| PRD-665 | 새 버전 안내 가이드, 위젯 붙이기 가이드, API 가이드, 공개 안내 페이지 | 위 전부 | 시험항목 영역 30 | 문서 | 설계중 |
| (레포 간) | LexFlow 안내서 둘과 답변 초안에 버전 주소, `data` 구획, 속성 다섯 개 반영 | aimbase 반영 뒤 | 컨타 lexflow-7434 알림 | lexflow(문서) | 설계중 |

### CR-199: 워크플로우 단계에서 스킬 스크립트로 값 가공 (BE + FE) [v3.50, CR-199]

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-642 | 코드 대조의 공통 부분(칸 읽기, 스킬 해석과 묶음 풀기, 입력 파일, stdout 읽기, input 풀기)을 공통 부품으로 나누기(코드 대조 동작 그대로) | CR-193 | 단위시험 TC-SKS-012, 기존 TC-ECK-001 ~ 015 | BE | 설계중 |
| PRD-642, BIZ-285 | `SKILL_SCRIPT` 실행기, 실행 기록 사건, 저장 검증 | 위 BE | 단위시험 TC-SKS-001 ~ 011, 시험항목 IT-25-001 ~ 003 | BE | 설계중 |
| PRD-642 | 편집 화면 단계 목록 「스킬 스크립트」 와 속성 칸 | 위 BE | 시험항목 IT-25-004 | FE | 설계중 |

---

### CR-192: CLI 실행기가 워크플로우 단계 시한을 따르지 않는 결함 (BE + 실행기) [v3.38, CR-192]

설계 상세: [CR-192_CLI_실행기가_워크플로우_단계_시한을_따르지_않고_실행기_시한으로_끊는_결함.md](CR-192_CLI_실행기가_워크플로우_단계_시한을_따르지_않고_실행기_시한으로_끊는_결함.md) 7절, 8절. 실행기 공통 경로는 CR-210(Codex 일꾼)이 그 위에 올린다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-210 | AGENT_CALL 단계 `timeout_ms` 를 서브에이전트 요청, 대화 요청, CLI 로 가는 LLM 요청의 턴 시한으로 싣기 | CR-108 | 단위시험 TC-TURN-001, TC-TURN-002 | BE | 설계중 |
| PRD-210 | 실행기 클라이언트 본문 `turn_timeout_ms` 와 그 요청의 대기 시한(턴 시한 + 여유), api 설정 `turn-timeout-margin-seconds` | 위 | 단위시험 TC-TURN-003 | BE | 설계중 |
| PRD-210 | 실행기 요청 칸, `RunnerService` 의 `TurnTimeout`(받은 때부터, 상한, 경고 기록), 일꾼 턴 마감, 실행기 설정 `max-turn-timeout-seconds` | 위 | 단위시험 TC-TURN-004, TC-TURN-005, TC-TURN-006 | 실행기 | 설계중 |
| PRD-210 | 실행기 실시간 응답 시한 바닥값 | 상한 설정 | 단위시험 TC-TURN-007 | 실행기 | 설계중 |
| PRD-210 | 59, 우진비드 서버 반영과 큰 제안서 전체 리뷰 확인 | 위 전부 | 시험항목 영역 35, 입찰대행 창 확인 | BE | 설계중 |

---

### CR-206: 지식 자료 ID 토큰 결합, 사무소별 격리 (BE) [v3.34, CR-206]

설계 상세: [CR-206_지식_자료_ID_토큰_결합_사무소별_격리_LexFlow_Q10.md](CR-206_지식_자료_ID_토큰_결합_사무소별_격리_LexFlow_Q10.md) 9절. LexFlow 검토 회신 Q10.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-001, PRD-002, PRD-648 | 대화 요청 칸 `rag_source_id` 를 받아 검색에 넘김. 토큰 발급 칸 `rag_source_ids` 와 테넌트 자료 확인, claim, 필터, `ChatOwner` 칸 | CR-058, CR-194 | 단위시험 TC-CHT-159, TC-CHT-160 | BE | 설계중 |
| PRD-648 | `RagSourceAccess` 로 대화 요청과 청크 원문 조회의 자료 대조 | 위 토큰 칸 | 단위시험 TC-CHT-160, TC-CHT-161 | BE | 설계중 |
| PRD-649 | 지식 자료 API 위젯 토큰 가로채기(청크 원문 조회만 통과) | | 단위시험 TC-CHT-161, 시험항목 영역 28 | BE | 설계중 |
| (레포 간) | LexFlow 안내서 둘과 답변 초안에 `rag_source_ids`, 속성 생략, 404 반영 | aimbase 반영 뒤 | 컨타 lexflow-7434 알림 | lexflow(문서) | 설계중 |

---

### CR-198: 위젯 대화창 옮기기와 크기 바꾸기 (위젯) [v3.31, CR-198]

설계 상세: [CR-198_위젯_대화창_옮기기와_크기_바꾸기.md](CR-198_위젯_대화창_옮기기와_크기_바꾸기.md) 8절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-643 ~ PRD-645 | 위젯 `src/frame/window-rect.ts` 계산(화면 안 맞추기, 끌기, 크기 바꾸기, 기억 읽고 쓰기) | CR-177 위젯 틀 | 단위시험 TC-CHT-156 ~ 158 | 위젯 | 설계중 |
| PRD-643 ~ PRD-645 | 위젯 `src/frame/window-drag.ts` 잡는 자리와 포인터 처리, `widget.ts` 연결, 스타일, 위젯 붙이기 가이드 | 위 계산 | 통합 시험항목 영역 27 | 위젯 | 설계중 |

---

### CR-194: 대화창 화면별 지난 대화 불러오기 (BE + 위젯) [v3.29, CR-194]

설계 상세: [CR-194_대화창_화면별_지난_대화_불러오기.md](CR-194_대화창_화면별_지난_대화_불러오기.md) 9절. 저장소 간 계약은 bp-wes CR-WES-372 이고 aimbase 가 먼저 반영한다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-630, PRD-632 | 테넌트 V95 conversation_sessions.screen_key, share_key, 함께 보기 키 부분 고유 색인, 화면 키 목록 색인 | CR-178 | Flyway 로 한 번 돌려 확인 | BE | 설계중 |
| PRD-637 | 위젯 토큰 발급 칸 user_name, share_key, 모르는 칸 무시 | | 단위시험 TC-CHT-145 | BE | 설계중 |
| PRD-636 | 대화 번호를 받는 위젯 창구의 접근 확인을 한 곳으로, 대화 요청은 응답 전에 확인 | 위 토큰 칸 | 단위시험 TC-CHT-146 | BE | 설계중 |
| PRD-630, PRD-631, PRD-632, PRD-633 | 함께 보는 대화 열기, 목록 화면 키 조건, 이어보기 shared 와 asker, 묻는 사람 저장, 함께 보는 대화 되감기 제한, 위젯 설정 두 칸 | 위 접근 확인 | 단위시험 TC-CHT-147 부터 150 | BE | 설계중 |
| PRD-630 부터 PRD-635 | 위젯 속성 screen-key, history-list, 붙은 뒤 속성 변경 반영, 함께 보는 대화 화면, 묻는 사람 표시 | 위 BE, 화면 컨셉 승인 | 단위시험 TC-CHT-151, 시험항목 영역 26 | 위젯 | 설계중 |
| PRD-638 | 계정 묶음: 위젯 설정 조회와 다음 질문 제안의 connection_group_id, 대화 모델 검사를 구성원 모두로, 위젯 속성 connection-group-id | 위 BE, CR-161 | 단위시험 TC-CHT-152, TC-CHT-153, 시험항목 IT-26-011, IT-26-012 | BE, 위젯 | 설계중 |
| (레포 간) | bp-wes 토큰 발급 칸 user_ref, user_name, share_key. 백오피스2 위젯 속성 | aimbase 반영 뒤 | 백오피스2 화면에서 화면 옮기기와 함께 보는 대화 확인 | bp-wes, bp-backoffice2 | 계약 CR-WES-372 |

---

### CR-196: 실행기 계정 1년 토큰과 만료 알림 (실행기 + BE + FE + 스크립트) [v3.32, v3.33, CR-196]

설계 상세: [CR-196_실행기_계정_1년_토큰과_만료_알림.md](CR-196_실행기_계정_1년_토큰과_만료_알림.md). 1단계(토큰)를 먼저 반영하고 2단계(화면에서 넣는 토큰과 알림)를 잇는다(사용자 06:20, 14:14, 14:39).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-640, BIZ-283 | `ClaudeAccountToken`(토큰 파일 읽기와 검사), 워커 환경(`CLAUDE_CODE_OAUTH_TOKEN`, 앞서는 인증 변수 빼기), 두 워커 공장에 검사, 갈래 워커 실행 오류 때 run 자리 반환 | CR-161 | 단위시험 TC-TOK-001 ~ 008, 시험항목 IT-28-001 ~ 004 | 실행기 | 운영 chaws 반영 |
| PRD-640 | 기동 스크립트 `token` 단계(토큰 파일, 로그인 파일의 1년 토큰 옮기기, 서비스 이름 받기), `connections` 구성원 세기, `scripts/cli-token.py` | 위 실행기 | 시험항목 IT-28-005 ~ 007 | 스크립트 | 운영 chaws 반영 |
| PRD-641, PRD-646 | 실행기 `GET /v1/account-token`(managed_by 포함), `PUT /v1/account-token`(확인 질문 뒤 적기), 실행기 설정 `aimbase.runner.token-managed-by`, `token-verify-model`, `token-days` | 위 실행기 | 단위시험 TC-TOK-009, 017 ~ 019, 시험항목 IT-28-008 | 실행기 | 설계중 |
| PRD-641, BIZ-284 | 마스터 V95 `cli_token_expiry_notices`(tenant_id 포함), 런타임 설정 분류 runner, 하루 한 번 확인과 bp-notification 발송 | 위 조회, bp-notification 양식 | 단위시험 TC-TOK-010 ~ 014, 024, 시험항목 IT-28-009 ~ 011 | BE | 설계중 |
| PRD-646, BIZ-289 | 마스터 V95 `cli_account_tokens`, 테넌트 V96 `cli_token_recipients`, 테넌트 API `GET /cli-account-tokens`, `GET/PUT /connections/{id}/account-token`, `GET/PUT /cli-token-recipients`, 임퍼소네이션 표시로 by 정하기 | 위 실행기 PUT | 단위시험 TC-TOK-020 ~ 023, 시험항목 IT-28-016 ~ 018 | BE | 설계중 |
| PRD-647, BIZ-024 | 플랫폼 API `GET /platform/cli-account-tokens` | 위 테넌트 API | 단위시험 TC-TOK-025 | BE | 설계중 |
| PRD-646 | 연결 관리 목록(검색, 상태 칩), 연결 수정 창 「1년 토큰」 칸, 만료 알림 수신자 카드 | 위 테넌트 API | 단위시험 TC-TOK-026, 027, 시험항목 IT-28-014 ~ 016, 020 | FE | 설계중 |
| PRD-647 | 플랫폼 화면 실행기 계정 토큰(목록, 1년 토큰 창, Aimbase 관리 계정 수신자), 메뉴 | 위 플랫폼 API | 시험항목 IT-28-019, 020 | FE | 설계중 |
| (레포 간) | bp-notification Aimbase 솔루션 키와 양식 둘 | | 59 에서 메일과 문자 한 번 | bp-notification | 요청 |


### CR-205: 채팅 연결 별도 요청 한도(LexFlow R6) (BE + FE + 위젯) [v3.34, CR-205]

설계 상세: [CR-205_채팅_연결_별도_요청_한도_LexFlow_R6.md](CR-205_채팅_연결_별도_요청_한도_LexFlow_R6.md) 4절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-652, BIZ-297 | 한도 판정 필터의 채팅 칸(위젯 토큰 요청), `X-RateLimit-Scope`, 429 본문 `chat_rate_limited` 와 `data.scope` | CR-168, CR-191 | 단위시험 TC-RL-009 ~ 014, 시험항목 IT-01-041 ~ 043 | BE | 설계중 |
| PRD-087, PRD-376, BIZ-298 | master V96(`subscriptions.chat_rpm_limit`, `plan.<플랜>.chat-rpm-limit` 4행), 생성과 플랜 변경의 채팅 분당 요청 한도 채우기, 구독 변경 `chatRpmLimit`, 플랜 목록 `chatRpmLimit`, 플랜 설정 저장 검사 | 위 BE | 단위시험 TC-PLAN-013 ~ 017, 시험항목 IT-01-044 ~ 046, 049 | BE | 설계중 |
| PRD-652 | 「구독 관리」 표와 편집 창의 「채팅 분당 요청 한도」, 「운영 설정」 플랜 카드 설명 | 위 BE | 시험항목 IT-01-046, 047 | FE | 설계중 |
| PRD-652 | 채팅창 429 문구(`chat_rate_limited`, 남은 초)와 다시 시도 | 위 BE | 시험항목 IT-01-048 | 위젯 | 설계중 |
| (레포 간) | LexFlow 안내서 부록 D 1행, 10행과 답변 문서 R6, Q5 | 위 전부 | 컨타에 문서 경로 알림 | lexflow 문서 | 대기 |
---

### CR-204: 대화 일괄 삭제 API 와 완전 삭제 (BE) [v3.35, CR-204]

설계 상세: [CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md](CR-204_대화_일괄_삭제_API_와_완전_삭제_LexFlow_R3.md). 범위 결정 3건(Q9 제외, 자동 완전 삭제, 접두어 묶음)은 1.4 에 두고 ① 안으로 설계한다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-650, BIZ-292, BIZ-294 | `ConversationPurgeService`(조건별 찾기, 대화 한 건 완전 삭제, 결과 집계), 저장소별 `session_id` 삭제와 LIKE 조회, 파일 먼저 삭제 | CR-046, CR-175, CR-178, CR-181, CR-182 | 단위시험 TC-CHT-162 ~ 164, 시험항목 IT-29-001 ~ 005 | BE | 설계중 |
| PRD-650, BIZ-293 | 사람 자료 삭제(선호, 기억, 프로젝트와 파일, 평가, 묻는 사람 이름 떼기) | 위 서비스 | 단위시험 TC-CHT-165, 시험항목 IT-29-006 | BE | 설계중 |
| PRD-650, BIZ-296 | `POST /api/v1/conversations/purge`(관리자 권한, 위젯 403, 값 검증, dry_run), 감사 기록 | 위 서비스 | 단위시험 TC-CHT-162, 시험항목 IT-29-007, 008 | BE | 설계중 |
| PRD-651, BIZ-295 | `ConversationPurgeScheduler`(1시간, 테넌트 순회, 삭제 표시 지난 대화와 행과 파일), 런타임 설정 `chat.purge.retention-days`, `chat.purge.batch-limit` | 위 서비스 | 단위시험 TC-CHT-166, 시험항목 IT-29-009 | BE | 설계중(결정 대기) |
| 문서 | API 가이드 39절, 운용 가이드 설정 키와 보관 기간, LexFlow 안내 `[알림]` | 위 전부 | 가이드 대조 | 문서 | 설계중 |

---

### CR-203: 채팅창 iframe 방식 (위젯 + BE) [v3.36, CR-203]

설계 상세: [CR-203_채팅창_iframe_방식_LexFlow_R1.md](CR-203_채팅창_iframe_방식_LexFlow_R1.md) 8절. CR-202 가 버전 고정 주소를 정하면 전용 페이지 주소를 그 체계에 맞춘다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-660, PRD-661 | 위젯 `src/frame/frame-protocol.ts` 메시지 봉투, 검사, 토큰 origin claim 해독 | CR-177 위젯 틀 | 단위시험 TC-CHT-170 ~ 172 | 위젯 | 설계중 |
| PRD-660 | 위젯 끼운 틀 모드(`widget.ts`, `styles.ts`, `web-component.ts`), `ContextProvider` 비동기, 전용 페이지 스크립트 `src/frame-page/`, `frame.html`, tsup 과 gradle 복사 | 위 규약 | 로컬 확인(전용 페이지 바로 열기 안내, 끼워서 대화) | 위젯 | 설계중 |
| PRD-661 | 연결 스크립트 `src/frame-host/` 요소, iframe 상자, 가림막 끌기, 잡는 자리, 기억 | 위 규약, CR-198 `window-rect.ts` | 단위시험 TC-CHT-173, 174. 로컬 확인(끌기, 크기, 기억, panel, inline) | 위젯 | 설계중 |
| PRD-662 | api `WidgetFrameHeaderWriter`, `SecurityConfig` 머리글 | | 단위시험 TC-FRM-004 ~ 006 | BE | 설계중 |
| PRD-663 | api `JwtAuthenticationFilter` 같은 출처 판정 | | 단위시험 TC-FRM-001 ~ 003 | BE | 설계중 |
| - | 위젯 붙이기 가이드 두 방식, API 가이드 17절, 운용 가이드 허용 주소, `index.html` | 위 전부 | 가이드 변경 이력 | 위젯 | 설계중 |
| (레포 간) | LexFlow 안내서와 답변 문서에 요소 이름, 속성, 주소, 두 방식 차이 반영 | 59 반영 뒤 | 컨타 lexflow-7434 에 [알림] | lexflow | 대기 |

### CR-210: 실행기 Codex CLI 일꾼과 워크플로우 실패 종류 (실행기 + BE + FE + 이미지) [v3.38, CR-210]

설계 상세: [CR-210_CLI_실행기에_Codex_CLI_를_더해_GPT_검토관을_돌린다.md](CR-210_CLI_실행기에_Codex_CLI_를_더해_GPT_검토관을_돌린다.md) 7절, 8절. 입찰대행 CR-212 와 함께 반영한다(사용자 11/30 22:13).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-670, BIZ-308 | cli-runner `codexcli` 꾸러미: 명령 만들기(봉인, MCP 칸, 환경 변수 머리글, 머리글 값은 명령에 쓰지 않음), JSON 줄 읽기(답, 도구 관찰, 토큰, 실패, 사용 한도 머리), 일꾼(첫 턴과 이어하기, 시한, 멈춤), 일꾼 묶음(run 별 대화, 프로세스 상한, 취소, 정리) | CR-161, CR-154, CR-104 | 단위시험 TC-CODEX-001 ~ 008, 010 | 실행기 | 설계중 |
| PRD-670 | aimbase-agent 실행기: 요청 `engine`, 응답 `engine`, `RunnerService` 일꾼 고르기, 취소와 멈춤과 접두어 취소를 두 묶음에, 설정 `codex-binary`, `codex-max-processes`, `codex-disabled-features`, 턴 시한을 한 자리에서 두 일꾼에 | 위 꾸러미 | 단위시험 TC-CODEX-009 | 실행기 | 설계중 |
| PRD-670 | api 연결 종류 `codex-cli`(정규화, API 키 불필요, 연결 시험, CLI 연결 판정), `CodexCliAdapter`, 실행기 요청 `engine` 과 응답 확인, 엔진의 CLI 판정 네 곳을 어댑터 종류로 | 위 실행기 | 단위시험 TC-CODEX-011, 012, 013, 시험항목 IT-34-001, 006, 008, 013 | BE | 설계중 |
| PRD-671, BIZ-309 | `WorkflowErrorKind`, run `error` 도우미, AGENT_CALL 실패 종류, `WorkflowEngine` 여덟 곳 | | 단위시험 TC-WFERR-001, 002, 시험항목 IT-34-003, 004, 005 | BE | 설계중 |
| PRD-670 | 연결 화면 「Codex CLI」 어댑터, 칸 보이고 숨기기, 표시 이름 | 위 api | 시험항목 IT-34-009 | FE | 설계중 |
| PRD-670 | 실행기 이미지 Codex CLI 판 고정 설치, 우진비드 compose Codex 계정 볼륨, 운용 가이드 로그인 절차 | 위 실행기 | 59, 우진비드 실행기에서 `codex --version` 과 로그인 상태 | 인프라 | 설계중 |
| (레포 간) | 입찰대행 CR-212: GPT 워크플로우 둘의 연결 ID, `error.kind` 읽기 | 59 반영 뒤 | 입찰대행 창이 시험 입찰 건으로 확인(요청 6절) | 입찰대행 | 요청 |

### CR-212: bp-office GPT 작업용 Codex 연결 마무리 (실행기 + BE + 59 설정) [v3.40, CR-212]

설계 상세: [CR-212_bp_office_GPT_작업용_Codex_연결_마무리.md](CR-212_bp_office_GPT_작업용_Codex_연결_마무리.md) 7절, 8절. bp-office CR-064 요청서 6절의 남은 것이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-670, BIZ-308 | cli-runner Codex 일꾼: 그림 블록을 임시 파일로 써 `--image` 로 넘기고 턴이 끝나면 지우기, 첫 턴은 지난 대화 그림까지, 문서 블록만 거절 | CR-210 | 단위시험 TC-CODEX-014, 015 | 실행기 | 설계중 |
| PRD-670, BIZ-308 | aimbase-agent 실행기: 요청 `tool_choice`, `none` 이면 Codex 턴에 MCP 서버를 붙이지 않음 | 위 일꾼 | 단위시험 TC-CODEX-016 | 실행기 | 설계중 |
| PRD-670 | api: 첨부 능력 셋째 칸과 Codex 연결 능력, PDF 를 쪽 그림과 뽑은 글로(단계 첨부, 대화 첨부), LLM_CALL `toolChoice` none, Codex 실행기 요청 `tool_choice` | 위 실행기 | 단위시험 TC-CODEX-017, TC-ATT-PDFTXT-001, TC-LLMCALL-NOTOOL-001, 시험항목 IT-34-016, 017, 018 | BE | 설계중 |
| PRD-670 | 59: bp-office 실행기 Codex 계정 볼륨과 새 이미지, Codex 계정 `bp-office` 기기 코드 로그인, bp_office 연결 `cli-runner-bp-office-codex-001` 과 묶음 `cli-runner-bp-office-codex` | 위 api | bp-office 실행기 `codex --version`, 연결 묶음 LLM_CALL completed | 인프라 | 설계중 |
| (레포 간) | bp-office CR-064: GPT 워크플로우 넷의 `connection_group_id` | 59 반영 뒤 | bp-office 창이 실제 GPT 로 확인 | bp-office | 요청 |

### CR-213: 59 Claude 모델 교체와 bp-office 계정 정비 (BE + 실행기 + FE + 59 설정) [v3.41, CR-213]

설계 상세: [CR-213_59_Claude_모델_교체와_bp_office_계정_정비.md](CR-213_59_Claude_모델_교체와_bp_office_계정_정비.md) 3절, 4절, 후속 2026-12-03 절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| BIZ-312 | 59: 연결 28개와 `llm.default-model` 을 claude-sonnet-5-5 로 | - | 전 테넌트 재조회 0개, 테넌트마다 실제 호출 1건 이상(IT-34-019) | 인프라 | 완료 |
| PRD-122, PRD-125, BIZ-312 | api: 기본 모델과 예비 모델을 런타임 설정에서 읽기, 난이도별 모델 표와 분류 제거, master V98, Bedrock 모델 필수 | - | 단위시험 TC-CHT-010, TC-LLM-213-001, 005, 시험항목 IT-34-020 | BE | 구현완료 |
| BIZ-311 | api: Claude API 연결의 모델별 요청값, 비용 표 | - | 단위시험 TC-LLM-213-002 ~ 004, 시험항목 IT-34-021 | BE | 구현완료 |
| BIZ-312 | 실행기 기본 모델을 `application.yml` 한 곳으로, 59 compose 9줄 제거 | - | 단위시험 TC-RUN-213-001, 시험항목 IT-34-022 | 실행기 | 구현완료 |
| BIZ-312 | 관리 화면 새 대화의 모델 기본값 제거, 예시 모델 이름 | - | 시험항목 IT-34-023 | FE | 구현완료 |
| BIZ-313, BIZ-128 | 실행기와 api: 계정 사용 막힘(`cli_account_disabled`)을 계정 문제로 분류해 묶음이 다음 구성원으로 넘기기 (후속 2026-12-03) | - | 단위시험 TC-CG-125 ~ 127, 시험항목 IT-34-024 | 실행기+BE | 완료 |
| (인프라) | 59 `SKILL_SANDBOX_API_KEY` 교체, api 와 skill-sandbox 다시 만들기 (후속 2026-12-03) | - | 두 컨테이너 healthy, api 에서 실행 컨테이너 열쇠 통과 | 인프라 | 완료 |
| (계정) | bp-office work02, work03 계정 정비 | 사용자 로그인 | 두 계정 연결 실제 호출 성공 | 사용자 | 대기 |


### CR-214: 검사 반복의 검사 지시문이 전달되지 않는 결함 (BE) [v3.43, CR-214]

설계 상세: [CR-214_검사_반복의_검사_지시문이_전달되지_않는_결함.md](CR-214_검사_반복의_검사_지시문이_전달되지_않는_결함.md) 6절, 예외·경계 상황.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-043, PRD-377, BIZ-314 | api: LLM_CALL 요청마다 새 대화 번호, 끝나면 닫기, 실행 중 작업자 목록 등록 | - | 단위시험 TC-LLMCONV-001 ~ 005, 시험항목 IT-36-001, 002, 006, 007 | BE | 구현 완료(로컬 확인, IT-36-007 은 별건 결함으로 NG) |
| PRD-365, BIZ-315 | api: 단계 틀 문자열 치환의 객체와 목록 값을 JSON 으로 | - | 단위시험 TC-VARJSON-001, 002, 시험항목 IT-36-003, 004 | BE | 구현 완료(로컬 확인) |
| BIZ-314 | 채팅 회귀: 실행기 절단 그대로 | - | 시험항목 IT-36-005 | BE | 로컬 확인 |
| (배포) | 59 api 반영(실행기는 바뀌지 않음) | 사용자 승인 | 59 lexflow-draft 실행 1건의 CLI 대화 확인, Lexflow 재시험은 lexflow 창 | 인프라 | 59 api 반영(2026-12-04 06:49) |

### CR-216: 강제 취소 뒤 실행이 이어지고 실행기가 닫힌 CLI 를 기다리는 결함 (BE, 실행기, 스크립트) [v3.44, CR-216]

설계 상세: [CR-216_강제_취소_뒤_실행이_이어지고_실행기가_닫힌_CLI_를_기다리는_결함.md](CR-216_강제_취소_뒤_실행이_이어지고_실행기가_닫힌_CLI_를_기다리는_결함.md) 4절, 예외·경계 상황.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-043, BIZ-319 | api: 강제 취소 표식을 실행 끝까지 두고, 실행 기록 저장과 강제 취소를 실행별 잠금으로 묶기 | - | 단위시험 TC-FCANCEL-001, 005, 시험항목 IT-36-007, IT-38-001 | BE | 설계 |
| PRD-377, BIZ-319 | api: LLM_CALL, AGENT_CALL, 단계 재시도, 검사 반복, FOREACH 재시도가 강제 취소 뒤 LLM 을 띄우지 않기 | - | 단위시험 TC-FCANCEL-002 ~ 004, 시험항목 IT-38-001 | BE | 설계 |
| BIZ-319 | api: 하위 워크플로우 자식 실행을 부모 표식에 잇기 | - | 단위시험 TC-FCANCEL-006, 시험항목 IT-38-003 | BE | 설계 |
| BIZ-320 | 실행기: 표준출력이 닫히면 턴 대기에 곧바로 알리기 | - | 단위시험 TC-CLIEOF-001, 002, 시험항목 IT-38-002 | 실행기 | 설계 |
| BIZ-283 | 스크립트: cli-token.py 가 꺾인 토큰을 잇기 | - | 단위시험 TC-TOKWRAP-001, 002, 시험항목 IT-38-004 | 스크립트 | 설계 |
| (배포) | 59 api 와 실행기 반영 | 사용자 승인 | 59 lexflow 실행 강제 취소 1건 | 인프라 | 대기 |
---

### CR-215: 회사 시스템 연결 등록과 연결 시험 (BE) [v3.45, CR-215]

설계 상세: [CR-215_회사_시스템_연결_등록과_연결_시험.md](CR-215_회사_시스템_연결_등록과_연결_시험.md) 4절, 5절. bp-office CR-066 작업 17-1 이 기다리는 일이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-672, BIZ-316 | api: DATABASE 연결 생성 검사, 비밀번호 가림과 수정 때 다시 받기 | - | 단위시험 TC-CDB-001 ~ 003, 시험항목 IT-37-001 ~ 003 | BE | ✅ 구현완료 |
| PRD-673, BIZ-317 | api: DATABASE 연결 시험(접속, 쓰기 권한 조사), master V99 설정 넷 | - | 단위시험 TC-CDB-004 ~ 006, 시험항목 IT-37-004, IT-37-005, IT-37-008, IT-37-009 | BE | ✅ 구현완료 |
| PRD-674, BIZ-318 | api: LLM_CALL `db_connections` 범위, 통로 도구 `company_db_query` | - | 단위시험 TC-CDB-007 ~ 012, 시험항목 IT-37-006, IT-37-007, IT-37-010 ~ 013 | BE | ✅ 구현완료 |
| BIZ-308, BIZ-318 | 실행기: Codex 일꾼 LLM_CALL 에 통로 항목 하나만 붙이기, 통로 도구 이름이 는 판으로 실행기 다시 배포 | api 와 같은 판 | 단위시험 TC-CDB-013 | BE | ✅ 구현완료 |
| (레포 간) | bp-office CR-066: OFC-SYS-001, 002-BE 와 워크플로우 지시문을 계약 v1 대로 | 59 반영 뒤 | bp-office 창이 확인 | bp-office | 59 반영 뒤 bp-office 차례 |

---

### CR-217: 회사 준비 창구와 회사별 AI 연결 (BE + 실행기 + 59 설정) [v3.46, CR-217]

설계 상세: [CR-217_회사_준비_창구와_회사별_AI_연결.md](CR-217_회사_준비_창구와_회사별_AI_연결.md) 5절. bp-office CR-067 요청서에 대한 회신이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-675, BIZ-321, BIZ-322, BIZ-323 | api: 회사 준비 키 인증, 회사 준비 창구, 온보딩 관리자 생략과 ID 형식, 정지 테넌트 키 거절 | - | 단위시험 TC-APPT-001 ~ 005, TC-AUTH-217-001, 시험항목 IT-39-001 ~ 010 | BE | 구현완료 |
| PRD-676, BIZ-324 | api: master V100, 공용 실행기 지정 창구, 실행기 찾기, 실행기 요청 칸, 도구 토큰, 1년 토큰 서비스의 회사 폴더 | 위 | 단위시험 TC-AUTH-217-002, TC-RUNROUTE-001, 002, 시험항목 IT-39-011, 012, 014 | BE | 구현완료 |
| PRD-676, BIZ-324 | 실행기: 회사 계정 폴더, MCP 인증 머리글 바꾸기, 토큰 기한에 따른 일꾼 다시 띄우기 | 위 api | 단위시험 TC-RUN-217-001 ~ 003 | 실행기 | 구현완료 |
| PRD-677 | 실행기와 api: Codex 기기 코드 로그인 창구 | 실행기 회사 폴더 | 단위시험 TC-CODEXLOGIN-001, 시험항목 IT-39-013 | 실행기+BE | 구현완료 |
| (인프라) | 59: api, bp-office 실행기(회사 계정 볼륨), 공용 실행기 지정, bp-office 회사 준비 키 | 위 전부 | 시험항목 IT-39-015 | 인프라 | 59 반영 |
| (레포 간) | bp-office CR-067: 회사 준비 단계(AIMBASE_COMPANY, AIMBASE_KEY)와 회사 AI 연결 화면 | 59 반영 뒤 | bp-office 창 | bp-office | 요청 |

### CR-218: 공용 워크플로우를 하위로 부르면 자식 실행이 저장되지 않는 결함 (BE) [v3.47, CR-218]

설계 상세: [CR-218_공용_워크플로우를_하위로_부르면_자식_실행이_저장되지_않는_결함.md](CR-218_공용_워크플로우를_하위로_부르면_자식_실행이_저장되지_않는_결함.md) 6절, 예외·경계 상황.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-043, BIZ-325 | api: 테넌트 마이그레이션 V99 로 실행 기록 외래키를 테넌트 워크플로우 번호 계산 칸으로 옮기기 | - | 로컬 Flyway 적용, 시험항목 IT-40-001, 002, IT-38-003 | BE | 완료 |
| BIZ-325 | api: 공용 실행 번호 접두사를 엔진 상수 하나로, 그 접두사로 시작하는 테넌트 워크플로우 만들기는 400 | - | 단위시험 TC-WFRUNID-001, 002, 시험항목 IT-40-003 | BE | 완료 |
| (배포) | 59 api 반영(기동 때 테넌트 V99) | 사용자 승인 | 59 테넌트별 V99 적용과 외래키 조회 | 인프라 | 완료(2026-12-04 18:24 CR-220 반영에 함께, CR 문서 10.2) |

### CR-220: 소비앱 관리 창구 권한 (BE) [v3.48, CR-220]

설계 상세: [CR-220_소비앱_관리_창구_권한.md](CR-220_소비앱_관리_창구_권한.md) 6절. CR-217 8절이 찾은 결함이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-139, PRD-140, PRD-141, BIZ-326 | api: 소비앱 관리 창구를 최고 관리자만, 받는 곳 없는 앱 로그인 열기 규칙 삭제 | - | CR-220 7절 로컬 호출 | BE | 구현완료 |
| BIZ-327 | api: 플랫폼, 소비앱 관리 창구의 역할을 플랫폼 관리자 표로, 회사 역할 번호에 플랫폼 역할 이름 금지 | - | 단위시험 TC-PADMIN-001 ~ 005, CR-220 7절 로컬 호출 | BE | 구현완료 |
| (인프라) | 59 api 반영 | 위 전부 | CR-220 8절 | 인프라 | 완료(12-04 18:24) |

### CR-219: 구독 한도 실패에 한도가 풀리는 시각 싣기 (실행기 + BE) [v3.49, CR-219]

설계 상세: [CR-219_구독_한도_실패에_한도가_풀리는_시각을_실어_보내기.md](CR-219_구독_한도_실패에_한도가_풀리는_시각을_실어_보내기.md) 7절. 입찰대행 CR-220 창 요청서에 대한 회신이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-670, BIZ-128 | 실행기: Codex 한도 문구의 `try again at <시각>` 을 실행기 시간대로 읽어 한도 머리 `resets_at` 채우기 | - | 단위시험 TC-CODEX-005, 018 | 실행기 | 구현완료 |
| PRD-671, BIZ-309 | api: 실행 오류 `resetsAt`(USAGE_LIMIT 이고 머리 시각이 숫자일 때, AGENT_CALL 사유 포함) | - | 단위시험 TC-WFERR-003 | BE | 구현완료 |
| (확인) | 로컬 실행기(한도 문구를 내는 가짜 Codex)와 로컬 api 로 run 조회 `error.resetsAt` | 위 둘 | CR 문서 8.2 | BE+실행기 | 로컬 확인 |
| (배포) | 59 api, 실행기 / 우진비드 AWS 실행기 / 우진비드 AWS api | 컨타 승인 | 59 jar 대조, 우진비드 Codex 한도 run 의 `error.resetsAt` | 인프라 | 59 완료(12-04 16:11), 우진비드 실행기 완료(12-04 18:02), 우진비드 api 완료(12-05 08:12) |
| (레포 간) | 입찰대행 CR-220: `error.resetsAt` 읽기 | 반영 뒤 | 입찰대행 창 | 입찰대행 | 진행중 |

### CR-226: 워크플로우 단계 첨부 PDF 전체 전달 (BE) [v3.51, CR-226]

설계 상세: [CR-226_워크플로우_단계에_붙인_PDF_를_잘라_넘기지_않기.md](CR-226_워크플로우_단계에_붙인_PDF_를_잘라_넘기지_않기.md) 4절. bp-office CR-064 창 요청에 대한 회신이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| BIZ-328 | api: 단계 첨부 PDF 문서 전체 싣기(통째, 모든 쪽 그림, 자르지 않은 글), 상한 세 개와 `attachment_too_large:` 실패 | - | 단위시험 TC-ATT-PDFWHOLE-001 ~ 005, TC-CR159-009, TC-PDFTXT-WHOLE-001, TC-PDFVIS-WHOLE-001 | BE | 구현완료 |
| (확인) | 로컬 api 와 실행기로 30쪽 넘는 PDF, 3MB 넘는 PDF, 상한 근처 PDF, 상한 초과 PDF 를 Claude CLI, Codex CLI 연결로 실행 | 위 | CR 문서 8절 | BE | 완료 |
| (배포) | 59 api | 사용자 승인 | 59 jar 대조, bp_office 계약서 검토 실행 | 인프라 | 완료 |
| (레포 간) | bp-office CR-064: 실패 머리로 「계약서가 너무 길어 검토할 수 없습니다」 안내 | 반영 뒤 | bp-office 창 | bp-office | 진행중 |

---


### CR-230: 위젯 AI 화면 조작과 안내 (서버 + 위젯) [v3.51, CR-230]

설계 상세: [CR-230_위젯_AI_화면_조작과_안내.md](CR-230_위젯_AI_화면_조작과_안내.md) 12절. 백오피스2 는 개발기 확인 뒤 사용 요청 CR 로 켠다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-683, BIZ-330, BIZ-331 | 서버: 요청 칸 `screen_actions`, 열린 턴 표시, 붙여야 보이는 도구 다섯, 통로 도구 이름, 안내 틀과 런타임 설정 마이그레이션 | - | 단위시험 TC-CHT-190, 191 | BE | 미착수 |
| PRD-680, BIZ-332, BIZ-333, BIZ-338 | 서버: ScreenActionRelay(기다림, 마감, 중지), 결과 API, 스트림 `screen_action` | 위 | TC-CHT-192 ~ 195 | BE | 미착수 |
| PRD-682, BIZ-334 | 서버: 정책이 아닌 화면 누르기 승인 길 | 위 | TC-CHT-196, 197 | BE | 미착수 |
| PRD-680, PRD-681, BIZ-335, BIZ-337 | 위젯: 화면 쪽 실행(읽기, 누르기, 입력, 고르기, 키, 위치 안내), 기능 파일 | 서버 계약 | TC-CHT-198 ~ 202 | 위젯 | 미착수 |
| PRD-683, PRD-684, BIZ-336 | 위젯: 켜기 속성, 화면 키 바뀜 규칙, iframe 메시지 | 위 | TC-CHT-203 ~ 205 | 위젯 | 미착수 |
| (확인) | 화면 조작 견본 화면, 로컬 bootRun, 로컬 실행기(CLI 연결)와 API 연결 | 위 전부 | 통합 시험항목 IT-42-001 ~ 019 | BE+위젯 | 미착수 |
| (배포) | 59 api, 위젯 | 사용자 승인 | 백오피스2 개발기 주문 관리 화면(시험 계정, 저장은 승인 카드에서 거절) | 인프라 | 미착수 |
| (레포 간) | 백오피스2 사용 요청 CR | 59 확인 뒤 | 백오피스2 창 | 백오피스2 | 미착수 |

---

### CR-233: bp-office AI 대화 조회 위임 싣기 (BE) [v3.54, CR-233]

설계 상세: [CR-233_bp_office_AI_대화_조회_위임_싣기.md](CR-233_bp_office_AI_대화_조회_위임_싣기.md) 11절. bp-office CR-069 요청.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-690, PRD-691, BIZ-345, BIZ-346 | 토큰 발급 칸 `connection_ids`, `delegation` 검사, Redis 저장, claim, 인증의 위젯 정보 | - | TC-CHT-215 | BE | 완료 |
| PRD-690, PRD-691, PRD-693, BIZ-346, BIZ-347, BIZ-350 | 대화와 따라 질문의 연결 고정, 질문마다 위임 묶기, 요청 칸 막기, 도구 상한, 허용 자료 빈 목록 | 위 | TC-CHT-216, 217, 220, 221 | BE | 완료 |
| PRD-692, PRD-693, BIZ-348, BIZ-349, BIZ-351 | http_request 위임 싣기, 막기, 감사 기록과 도구 결과 가림 | 위 | TC-CHT-218, 219, 222 | BE | 완료 |
| (확인) | 로컬 bootRun, 견본 HTTP 서버, API 연결과 로컬 CLI 실행기 연결 | 위 전부 | 통합 시험항목(FlowGuard 저장 대기) | BE | 로컬 확인 완료, FlowGuard 저장 대기 |
| (배포) | 59 api, 위임 대상 연결, AI 도우미 연결, 허용 출처 | 사용자 승인 | bp-office 회신 | 인프라 | 완료(59, 운영 chaws 12/10 14:51) |
| (레포 간) | bp-office 회신(칸, 연결 번호, 주소) | 59 확인 뒤 | bp-office 창 | bp-office | 59 확인 완료. 운영 확인은 bp-office CR-069 운영 반영 때 |

### CR-237: 설치 묶음의 bp-office 첫 준비 (실행기 + BE + 스크립트) [v3.55, CR-237]

설계 상세: [CR-237_설치_묶음의_bp_office_첫_준비.md](CR-237_설치_묶음의_bp_office_첫_준비.md) 5절. bp-office CR-066 작업 16-1 요청.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-694, BIZ-352 | 계정 폴더 인증 고르기(1년 토큰, API 키, 충돌), 워커 환경, 두 워커 공장 | - | TC-TOK-028, 029, 030 | 실행기 | 완료 |
| PRD-694, BIZ-128 | 연결 묶음과 단일 연결이 `cli_account_auth_conflict` 를 계정 실패로 본다 | 위 | TC-TOK-031 | BE | 완료 |
| PRD-695 | 설치 스크립트 `api-key` 단계, `connections` 계정 목록과 `-001` 계정, `smoke` 의 Codex 묶음 건너뛰기 | 위 | 통합 시험항목 1, 2, 4, 5 | 스크립트 | 완료 |
| (확인) | 맥 로컬 빈 DB 로 api, 로컬 실행기, 설치 스크립트 | 위 전부 | 통합 시험항목 1 ~ 6 | BE | 완료(3 의 실제 답은 사용자 결정으로 확인하지 않음) |

---

### CR-234: 위젯 채팅 단추 끌어 옮기기 (위젯) [v3.53, CR-234]

설계 상세: [CR-234_위젯_채팅_단추_끌어_옮기기.md](CR-234_위젯_채팅_단추_끌어_옮기기.md) 8절. 서버와 DB 변화 없음.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-685, PRD-686, BIZ-339 ~ 341 | `bubble-place.ts`(단추 자리 계산, 창 처음 자리, 기억), `bubble-drag.ts`(끌기와 누르기 가르기) | CR-198, CR-202 | 단위시험 TC-CHT-210, 211 | 위젯 | 설계중 |
| PRD-685, PRD-686 | `widget.ts`, `window-drag.ts`, `host-window.ts`(연결 요소 상자), 스타일 | 위 | 시험항목 IT-27-011 ~ 017 | 위젯 | 설계중 |
| (배포) | 59 api 위젯 반영 | 로컬 확인 | 개발기 백오피스2 에서 AI 전용 계정으로 단추 끌기 | 인프라 | 미착수 |


### CR-235: 운영 api 재기동 뒤 실행 상태 정리 (BE) [v3.56, CR-235]

설계 상세: [CR-235_운영_api_재기동_뒤_실행_상태_정리_BL_010.md](CR-235_운영_api_재기동_뒤_실행_상태_정리_BL_010.md) 5절, 예외·경계 상황. 백로그 BL-010.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| (마이그레이션) | 테넌트 `workflow_runs.heartbeat_at` 칸과 진행 중 실행 부분 인덱스 | - | 로컬 테넌트 migrate | BE | 완료 |
| PRD-043, BIZ-353 | api: 이 서버에서 도는 워크플로우 실행, 하위 자식 실행, 채팅 실행의 살아 있음 기록 | 위 | 단위시험 TC-RUNLIVE-001, 002, 008 | BE | 완료 |
| PRD-043, BIZ-354 | api: 기록이 끊긴 진행 중 실행을 실패로 닫고 사유, 단계 기록, 끝 신호 남기기 | 위 | 단위시험 TC-RUNLIVE-003 ~ 007 | BE | 완료 |
| (확인) | 로컬 bootRun 강제 종료와 재기동, 같은 로컬 DB 를 쓰는 api 두 개 | 위 전부 | 시험항목 IT-44-001 ~ 007 (FlowGuard AIMBASE 영역 44) | BE | 완료(로컬) |
| (배포) | 59 api 반영과 남은 실행 175건 정리 | 사용자 승인 | 59 테넌트 DB 조회 | 인프라 | 완료 |

---

### CR-241: 회사 시스템 연결 시험 실패 구분값 (BE) [v3.57, CR-241]

설계 상세: [CR-241_회사_시스템_연결_시험_실패_구분값.md](CR-241_회사_시스템_연결_시험_실패_구분값.md) 4절, 6절. bp-office CR-066 Sprint 17 요청서에 대한 회신이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-673, BIZ-317 | api: 연결 시험 응답에 실패 구분 `reason_code`, 실패 기록에 SQLState | - | 단위시험 TC-CDB-004, 005, 014 | BE | 구현완료 |
| (확인) | 로컬 bootRun 과 시험용 PostgreSQL 16 계정으로 값마다 한 번씩 시험 | 위 | 시험항목 IT-37-004, 005, 009, 014 (FlowGuard AIMBASE 영역 37) | BE | 완료(로컬). 시험항목 FlowGuard 저장(12-13 23:48) |
| (배포) | 59 api 반영 | 사용자 승인 | 59 에서 닫힌 포트 연결 시험 | 인프라 | 완료(12-13 23:47, dev 3091df71) |
| (레포 간) | bp-office CR-066: 실패 구분값마다 한국어 문구 설정과 시드 | 계약 v1.1 회신 | bp-office 창이 확인 | bp-office | 회신 뒤 bp-office 차례 |

---

### CR-245: 회사 시스템 연결 끄기와 다시 켜기 (BE) [v3.58, CR-245]

설계 상세: [CR-245_회사_시스템_연결_끄기와_다시_켜기.md](CR-245_회사_시스템_연결_끄기와_다시_켜기.md) 3절, 5절. bp-office CR-066 Sprint 17 요청서에 대한 회신이다.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-699, BIZ-359 | api: 연결 켜짐 칸(테넌트 V103), 끄기와 다시 켜기 창구, 감사 기록 | - | 단위시험 TC-CDB-015, 018 | BE | 구현, 로컬 확인 끝 |
| BIZ-317, BIZ-318 | api: 끈 연결의 시험 409, `company_db_query` 거절 | 위 | 단위시험 TC-CDB-016, 017 | BE | 구현, 로컬 확인 끝 |
| (확인) | 로컬 bootRun, 실행기 jar, 시험용 PostgreSQL 16 읽기 계정으로 끄기, 실행 중 조회 거절, 끈 연결 시험, 다시 켠 뒤 조회, 두 번 끄기 | 위 | 시험항목 IT-37-015 (FlowGuard AIMBASE 영역 37) | BE | 완료(로컬 12-13 23:59). 시험항목 FlowGuard 저장(12-14 05:11) |
| (배포) | 59 api 반영(기동 때 테넌트 V103) | 사용자 승인 | 59 에서 시험용 연결 끄기, 시험 409, 켜기 | 인프라 | 완료(12-14 05:05, dev 59ad13e6) |
| (레포 간) | bp-office CR-066: 회사 시스템 끄기, 다시 켜기에서 창구 부르기 | 계약 v1.2 회신 | bp-office 창이 확인 | bp-office | 회신 뒤 bp-office 차례 |

---

### CR-246: 채팅 단추를 처음 열 때 위젯 토큰 받기 (위젯) [v3.59, CR-246]

설계 상세: [CR-246_채팅_단추를_처음_열_때_위젯_토큰_받기.md](CR-246_채팅_단추를_처음_열_때_위젯_토큰_받기.md) 3절, 4절, 5절. bp-office CR-077 요청서에 대한 회신이다. 서버와 DB 변화 없음.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-700, BIZ-360 | 위젯: 뜰 때 하는 일을 처음 열 때로 미루기, 열기 전 연결과 화면 언어 바꾸기, 토큰 실패 뒤 다시 열기, 열기 전 질문 | - | 단위시험 TC-CHT-233 | FE | 구현, 로컬 확인 끝 |
| PRD-700 | 위젯 요소와 연결 요소: 속성 읽기와 넘기기, 화면 키로 다시 만들 때 받기 시작한 뒤 이어 가기 | 위 | 단위시험 TC-CHT-234 | FE | 구현, 로컬 확인 끝 |
| (확인) | 로컬 견본 화면에서 토큰 창구와 위젯 설정 창구를 부른 수 세기 | 위 | 시험항목 IT-27-018 ~ 020 (FlowGuard AIMBASE 영역 27) | FE | 완료(2026-12-14 05:40) |
| (배포) | 위젯 묶음 빌드, dev, 59 api 반영 | 사용자 승인 | 59 연결 스크립트와 위젯 조각에 속성 이름 | 인프라 | 완료(12-14 06:20, dev b3a008b2) |
| (레포 간) | bp-office CR-077: `display="bubble"` 과 `token-on-open="on"` 으로 붙이기 | 회신 | bp-office 창이 확인 | bp-office | 회신 뒤 bp-office 차례 |

---

### CR-247: bp-office 회의의 실시간 듣기와 말하기 (BE + 받아쓰기 서버) [v3.60, CR-247]

설계 상세: [CR-247_bp_office_회의의_실시간_듣기와_말하기_CR_078_요청.md](CR-247_bp_office_회의의_실시간_듣기와_말하기_CR_078_요청.md) 7절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-701 | 받아쓰기 서버 추론 한 줄(BIZ-367), 회의 웹소켓(시작, 끝 시각, offset, 다시 잇기 상태) | CR-135, CR-186 | 단위시험 TC-MTG-010, 013, 014, 로컬 동시 3연결 | 받아쓰기 서버 | 완료 |
| PRD-702, PRD-703 | ECAPA 특징값, 말한 사람 묶기, 등록 목소리 대조, 특징값 만들기 창구 | 위 | 단위시험 TC-MTG-011, 012, 015 | 받아쓰기 서버 | 완료 |
| PRD-701 | 마스터 V102 설정, 회의 웹소켓 핸드셰이크(키, 회사, 회의 번호), 중계, 상한, 감사 기록 | 위, CR-186 중계 | 단위시험 TC-MTG-001 ~ 006 | BE | 완료 |
| PRD-703 | `POST /speech/speaker-embeddings` 중계 | 위 | 단위시험 TC-MTG-007 | BE | 완료 |
| (59) | bp_office 연결 등록: `bp-office-conference-api`, `bp-office-conference-rr`, 맥 음성 엔진. 맥 받아쓰기 서버 재설치, 59 api 반영, 부하 측정 | 위 | bp-office 회의 전체 흐름, 동시 회의 수 확정 | 인프라 | 완료 |

### CR-253: 회의 듣기가 말하는 동안에도 말한 사람 알려 주기 (받아쓰기 서버) [v3.61, CR-253]

설계 상세: [CR-253_회의_듣기가_말하는_동안에도_말한_사람_알려_주기.md](CR-253_회의_듣기가_말하는_동안에도_말한_사람_알려_주기.md) 2, 3절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-702, BIZ-370 | 말하는 중인 사람 판정과 `speaker` 글 | CR-247 | 단위시험 TC-MTG-010, 016 ~ 021, 로컬 첫 판정 시간과 확정 글 시간 비교 | 받아쓰기 서버 | 진행중 |
| (배포) | 맥 받아쓰기 서버 재설치 | 사용자 승인, 열린 회의 없음 | 59 를 거친 회의 듣기에서 `speaker` 글 | 인프라 | 완료(2026-12-18 00:30 반영, 00:41 59 확인) |
| (레포 간) | bp-office CR-078: 말하는 사람 칸 밝히기 | 회신 | 시험항목 IT-03-168 의 2 | bp-office | 회신 뒤 bp-office 차례 |

### CR-254: 맥 음성 서버 자동 시작, DB 계정 칸 제거, API 키 거절 사유 (BE + 실행기 + 맥) [v3.62, CR-254]

설계 상세: [CR-254_맥_음성_서버_자동_시작_회사_목록의_비밀번호_해시_제거_API_키_거절.md](CR-254_맥_음성_서버_자동_시작_회사_목록의_비밀번호_해시_제거_API_키_거절.md) 1 ~ 3절.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| BIZ-373 | 맥 시스템 서비스 등록, 되돌리기, 확인 스크립트. `install-mac.sh` 두 개의 다시 시작 방식 | CR-251 | 시험용 서버로 등록, 실패 되돌리기, 되돌리기 실행. 맥 재시작 뒤 `check.sh` | 맥 | 맥 설치 완료(2026-12-18 09:05), 재시작 확인 남음 |
| PRD-079, PRD-139, BIZ-372 | 테넌트, App 응답에서 DB 계정 칸 제거 | 없음 | 단위시험 TC-TENANT-254-001, 로컬 응답 | BE, FE | 완료(개발기, 운영 2026-12-18) |
| PRD-694, BIZ-371 | API 키 거절 머리와 503 | CR-213, CR-237 | 단위시험 TC-CG-128 ~ 131, 로컬 거절 | 실행기, BE | 완료(개발기, 운영 api 2026-12-18. 운영 실행기는 CR-237 과 함께) |

### CR-255: 실행기 도구 호출 실패 수정, 서버 도구의 회사 폴더 검사 (BE) [v3.63, CR-255]

설계 상세: [CR-255_실행기_도구_호출_실패_수정과_운영_점검.md](CR-255_실행기_도구_호출_실패_수정과_운영_점검.md) 2, 4절, T3-13 6.3, 6.4.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| BIZ-374 | 서버 도구 등록 순서, 원격 도구 동기화 조건 | 없음 | 단위시험 TC-AGR-007 ~ 013, 로컬 실행기 연결 | BE | 로컬 확인 |
| BIZ-375 | `/actuator` 아래 시험용 주소 차단 | 없음 | 단위시험 TC-SEC-255-001, 002, 로컬 호출 | BE | 로컬 확인 |
| BIZ-376 | 서버 파일 도구의 회사 폴더 검사 | CR-045, CR-217 | 단위시험 TC-TWS-001 ~ 012, 로컬에서 다른 회사 폴더 거절 | BE, SDK | 진행중 |
| BIZ-377 | 서버 셸 제거 | BIZ-374 | 단위시험 TC-TWS-013, 014, 로컬 목록과 호출 | BE | 진행중 |

### CR-258: 대화 토큰에 조회 위임 여러 개 (BE) [v3.64, CR-258]

설계 상세: [CR-258_대화_토큰에_조회_위임_여러_개.md](CR-258_대화_토큰에_조회_위임_여러_개.md). vmr-ai-office CR-138 요청.

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-690, BIZ-378 | 토큰 발급 칸 `delegations`, 합치기와 검사, 목록 보관과 옛 모양 읽기 | CR-233 | TC-CHT-235, 236 | BE | 완료(개발기) |
| PRD-692, 693, BIZ-378 | http_request 가 부른 연결의 위임을 고르기, 값 모두 가림 | 위 | TC-CHT-237, 238 | BE | 완료(개발기) |

### CR-259: 음성 합성 소리를 만드는 대로 보내기 (맥 음성 엔진 + BE + 위젯) [v3.65, CR-259]

설계 상세: [CR-259_음성_합성_소리를_만드는_대로_보내기.md](CR-259_음성_합성_소리를_만드는_대로_보내기.md).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-710 | `POST /synthesize/stream` | CR-165 | TC-TTS-251 ~ 258, 실제 모델로 첫 소리 시간 | 맥 음성 엔진 | 로컬 완료, 맥 교체 전 |
| PRD-711, PRD-712 | 두 API 와 공통 전달, 마스터 V103 설정, 위젯 설정 칸 | 위 | TC-TTS-241 ~ 248, 250 | BE | 로컬 완료, 배포 전 |
| BIZ-386 | 로그인 토큰 확인 단계가 컨트롤러 예외를 삼키고 요청을 다시 실행하던 결함 | CR-157 | TC-TTS-249 | BE | 로컬 완료, 배포 전 |
| PRD-713 | 받는 대로 이어서 재생 | 위 | TC-CHT-239 ~ 248, 크롬과 WebKit 에서 읽기 | 위젯 | 로컬 완료, 배포 전 |
| (배포) | 맥 음성 엔진 교체, 개발기, 운영, 설정 켜기 순 | 사용자 승인 | CR 문서 7절 | 인프라 | 승인 전 |

### CR-260: 정형 응답을 만드는 대로 보내기 (BE) [v3.66, CR-260]

설계 상세: [CR-260_정형_응답을_만드는_대로_보내기.md](CR-260_정형_응답을_만드는_대로_보내기.md).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-714, BIZ-391, 392, 394 | 형식 지시, JSON 글만 고르기, 검증, 이벤트 둘 | CR-007, CR-257 | TC-CHT-249 ~ 256, 261 | BE | 완료 |
| PRD-715, BIZ-393 | 새 스트림이 앞 답을 멈추고 기다리기 | CR-046, CR-175 | TC-CHT-257 ~ 260, 실제 CLI 로 도구 중 교체 | BE | 완료 |

### CR-261: 숫자와 약어 읽는 법 (BE + 관리 화면) [v3.67, CR-261]

설계 상세: [CR-261_숫자와_약어_읽는_법.md](CR-261_숫자와_약어_읽는_법.md).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-717, BIZ-396 | 테넌트 V104 `pronunciations`, 등록한 표기를 발음으로 바꾸기, API | CR-165, CR-259 | TC-TTS-260 ~ 272 | BE | 완료(개발기) |
| PRD-718 | 발음 사전 화면 | 위 | TC-TTS-273 ~ 275, 목업 대조 | FE | 완료(개발기) |
| PRD-716, BIZ-395 | 숫자 뒤의 「건」 을 「껀」 으로 바꾸기 | 사용자의 견본 확인 | TC-TTS-259, 261 | BE | 완료(개발기) |

### CR-262: 회의 듣기의 업무 용어 (받아쓰기 서버) [v3.68, CR-262]

설계 상세: [CR-262_회의_듣기의_업무_용어.md](CR-262_회의_듣기의_업무_용어.md).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-701, BIZ-397 | `start.terms` 를 받아쓰기 실마리로 쓰기, `ready.ignored_terms` | CR-247 | 단위시험 TC-MTG-027 ~ 031, 로컬 회의 듣기에서 용어와 확정 시간 비교 | 받아쓰기 서버 | 완료 |
| (배포) | 맥 받아쓰기 서버 교체 | 사용자 승인, 진행 중인 회의 없음 | 개발기를 거친 회의 듣기에서 용어 반영 | 인프라 | 완료(2026-12-26 06:05) |

### CR-265: 워크플로우 사람 판단값 전달 (BE) [v3.69, CR-265]

설계 상세: [CR-265_워크플로우_사람_판단값_전달.md](CR-265_워크플로우_사람_판단값_전달.md).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-046, BIZ-398 | 승인 요청의 `values` 를 단계 결과에 저장 | CR-174, CR-185 | TC-WF-042 ~ 046, 로컬 API 확인 | BE | 설계 |
| PRD-046, BIZ-399 | 순환 실행에서 다시 도달한 사람 판단을 새로 묻기 | CR-084 | TC-WF-047, 048 | BE | 설계 |

### CR-266: Claude CLI 연결 입력 토큰 집계 (BE + 실행기) [v3.70, CR-266]

설계 상세: [CR-266_Claude_CLI_연결_입력_토큰_집계.md](CR-266_Claude_CLI_연결_입력_토큰_집계.md).

| 기능ID | 작업내용 | 의존관계 | 검증기준 | 담당 | 상태 |
|--------|---------|---------|---------|------|------|
| PRD-719, BIZ-400 | 실행기 전달, api 읽기, 스트림 `done` 의 `usage`, 단계 결과, 재요청 합계 | CR-210 | 단위시험 TC-USG-001 ~ 009, 로컬 실제 호출에서 CLI 값과 합 비교 | BE | 진행중 |
| (배포) | AXOPM AWS api 와 실행기 반영 | CR-265 와 묶음, 사용자 승인 | `axflow_dev` 형식 응답의 입력 토큰 합 | 인프라 | 대기 |

## Sprint 분리 원칙

1. **인프라 선행**: Sprint 0에서 DB, 설정, 공통 모듈을 먼저 구축
2. **핵심 → 부가**: 채팅(핵심) → 연결/도구(부가) → 정책/워크플로우(고급) 순서
3. **BE → FE → Python**: 백엔드 API → 프론트엔드 (Sprint 11~14) → Python 사이드카 (Sprint 15~18)
4. **의존 최소화**: 각 Sprint는 최소한의 선행 Sprint에만 의존
5. **Python 사이드카**: RAG Pipeline(핵심) → Safety(PII) → Evaluation(품질) → 고급 기능(향후) 순서
