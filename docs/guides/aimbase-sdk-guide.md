# Aimbase Tool SDK 사용 가이드

> **v1.6.0** | 2026-12-18 | CR-041, CR-042, CR-067, CR-071, CR-073, CR-153, CR-156, CR-255

소비앱이 Aimbase 도구를 로컬에서 사용하거나, 원격 Agent로 Aimbase 오케스트레이션에 참여하는 방법을 안내합니다.

---

## 1. 개요

### 아키텍처

```
[Aimbase 서버]                              [Agent (소비앱 로컬)]
  오케스트레이터 (두뇌)                         도구 실행 (팔다리)
  LLM 호출                                   aimbase-tool-sdk 사용
  프롬프트/정책/설정 (DB)                       로컬 파일 접근
  Agent 레지스트리 (주소 관리)                   MCP 서버로 대기
```

- **Agent는 도구 실행만** — LLM 호출 없음, 비용 절감
- **오케스트레이션은 Aimbase 서버** — LLM + 도구 루프 관리
- **통신은 MCP** — 온디맨드 연결 (상시 연결 없음)

### 사용 패턴

| 패턴 | 의존성 | 설명 |
|------|--------|------|
| ① LLM 대화만 | SDK 불필요 | Aimbase REST API 호출 ([API 가이드](aimbase-api-guide.md) 참조) |
| ② 로컬 도구만 | `sdk-core` | 파일 읽기/쓰기, Bash, Grep 등을 앱 내부에서 직접 사용 |
| ③ Aimbase 연동 Agent | `sdk-mcp` | MCP 서버로 도구 노출 + Aimbase 자동 등록 |
| ④ 독립 실행형 Agent | `aimbase-agent.jar` | 코드 작성 없이 설치만으로 Agent 실행 (§ 6 참조) |

---

## 2. 의존성 추가

### Gradle (Kotlin DSL)

```kotlin
// ① 도구만 필요한 앱
implementation("com.platform:aimbase-tool-sdk-core:0.0.1-SNAPSHOT")

// ② MCP 서버까지 필요한 앱 (Agent 용도)
implementation("com.platform:aimbase-tool-sdk-mcp:0.0.1-SNAPSHOT")
```

### Gradle (Groovy)

```groovy
implementation 'com.platform:aimbase-tool-sdk-core:0.0.1-SNAPSHOT'
// 또는
implementation 'com.platform:aimbase-tool-sdk-mcp:0.0.1-SNAPSHOT'
```

> **참고**: `sdk-mcp`는 `sdk-core`를 transitively 포함합니다.

### 요구사항

- Java 21+
- `sdk-core`: 추가 프레임워크 불필요 (순수 Java)
- `sdk-mcp`: Spring Boot 3.4+ (MCP SSE 전송 계층)

---

## 3. 패턴 ②: 로컬 도구 직접 사용

Spring 없이도 사용 가능합니다.

### 3.1 SdkToolKit으로 한 번에 생성

```java
import com.platform.tool.SdkToolKit;
import com.platform.tool.ToolExecutor;

// 워크스페이스 경로 지정 (null이면 기본값 /data/workspaces)
SdkToolKit kit = new SdkToolKit("/home/user/project");

// 모든 SDK 도구 (14개) 한 번에 사용
List<ToolExecutor> tools = kit.getAllTools();

// 도구 목록 출력
tools.forEach(t -> System.out.println(t.getDefinition().name()));
```

### 3.2 개별 도구 사용

```java
import com.platform.tool.nativetool.FileReadTool;
import com.platform.tool.workspace.WorkspaceResolver;
import com.platform.tool.workspace.WorkspacePolicyEngine;
import com.platform.tool.ToolContext;

// 워크스페이스 설정
WorkspaceResolver resolver = new WorkspaceResolver("/home/user/project");
WorkspacePolicyEngine policy = new WorkspacePolicyEngine(resolver);

// 도구 생성
FileReadTool readTool = new FileReadTool(resolver, policy);

// 실행
ToolContext ctx = ToolContext.minimal("tenant1", "session1");
var result = readTool.execute(
    Map.of("file_path", "/home/user/project/src/Main.java"),
    ctx
);

System.out.println(result.summary());
// → /home/user/project/src/Main.java (42줄)
```

### 3.3 포함된 도구 목록

| 도구 | 클래스 | 설명 |
|------|--------|------|
| `builtin_file_read` | FileReadTool | 파일 읽기 (오프셋/리밋, 바이너리 감지) |
| `builtin_file_write` | FileWriteTool | 파일 쓰기 (자동 mkdir, 10MB 제한) |
| `builtin_glob` | GlobTool | 패턴 매칭 파일 검색 |
| `builtin_grep` | GrepTool | 파일 내용 정규식 검색 |
| `builtin_safe_edit` | SafeEditTool | 구조화된 파일 편집 (insert/replace/delete) |
| `builtin_patch_apply` | PatchApplyTool | 유니파이드 diff 적용 |
| `builtin_path_info` | PathInfoTool | 파일 메타데이터 (크기, 타입, mtime) |
| `builtin_structured_search` | StructuredSearchTool | 멀티포맷 검색 (코드, 마크다운, JSON) |
| `builtin_document_section_read` | DocumentSectionReadTool | PDF/문서 섹션 추출 |
| `builtin_workspace_snapshot` | WorkspaceSnapshotTool | 디렉토리 트리 스냅샷 |
| `bash` | BashTool | 셸 명령 실행 (위험 명령 차단, 타임아웃) |
| `calculator` | CalculatorTool | 사칙연산 |
| `get_current_time` | GetCurrentTimeTool | 현재 시각 (ISO-8601) |
| `zip_extract` | ZipExtractTool | ZIP 압축 해제 (Zip Bomb 방어). `WorkspaceResolver` 를 넘기면 작업 폴더 안에 풀고, 넘기지 않으면 시스템 임시 폴더에 푼다 |

`builtin_grep`, `builtin_structured_search`, `builtin_workspace_snapshot` 은 바로 가기(심볼릭 링크) 파일과 폴더를 열지 않는다.

---

## 4. 패턴 ③: Aimbase 연동 Agent 구축

### 4.1 최소 코드

```java
import com.platform.mcp.agent.AgentConfig;
import com.platform.mcp.agent.AgentLifecycle;

public class MyAgent {
    public static void main(String[] args) throws Exception {
        AgentConfig config = new AgentConfig(
            "my-agent",                    // 에이전트 이름
            "http://aimbase-server:8080",  // Aimbase 서버 주소
            "my-api-key",                  // API 키
            8190,                          // MCP 서버 포트
            "/workspace/path"              // 워크스페이스 루트
        );

        try (AgentLifecycle agent = new AgentLifecycle(config)) {
            agent.start();
            // MCP 서버 기동 → STUN 주소 탐색 → Aimbase 등록 → 하트비트 시작

            System.out.println("Agent running. Press Ctrl+C to stop.");
            Thread.currentThread().join();  // 대기
        }
        // close() 자동 호출 → 하트비트 중지 → Aimbase 해제 → MCP 서버 중지
    }
}
```

### 4.2 커스텀 도구 추가

SDK 기본 도구 외에 앱 고유 도구를 추가할 수 있습니다.

```java
import com.platform.tool.ToolExecutor;
import com.platform.tool.SdkToolKit;
import com.platform.tool.model.UnifiedToolDef;

// 커스텀 도구 구현
ToolExecutor myTool = new ToolExecutor() {
    @Override
    public UnifiedToolDef getDefinition() {
        return new UnifiedToolDef("my_custom_tool",
            "프로젝트 빌드 상태를 확인합니다.",
            Map.of("type", "object", "properties", Map.of()));
    }

    @Override
    public String execute(Map<String, Object> input) {
        return "{\"status\": \"green\", \"coverage\": 87.5}";
    }
};

// SDK 기본 도구 + 커스텀 도구 합치기
List<ToolExecutor> allTools = new ArrayList<>(new SdkToolKit("/workspace").getAllTools());
allTools.add(myTool);

// 커스텀 도구 포함 Agent 생성
AgentLifecycle agent = new AgentLifecycle(config, allTools);
agent.start();
```

### 4.3 Agent 생명주기

```
Agent 기동
  → MCP 서버 시작 (지정 포트)
  → STUN 서버에 요청 → 공인 IP 주소 확인
  → Aimbase에 자동 등록: POST /api/v1/agents/register (AgentConfig.apiKey 를 X-Api-Key 로 싣는다)
  → 60초 간격 하트비트 시작
  → 등록에 실패했거나 하트비트가 404 이면 하트비트 주기마다 다시 등록 (CR-156)

도구 실행 필요 시 (Aimbase가 주도)
  → Aimbase가 등록된 주소로 MCP 연결
  → 도구 호출 → 결과 반환
  → MCP 연결 종료

Agent 종료
  → 하트비트 중지
  → Aimbase에서 해제: DELETE /api/v1/agents/{id}
  → MCP 서버 중지
```

### 4.4 도구 실행 흐름 (전체)

```
1. 사용자 → Aimbase REST: "이 에러 분석해줘"
2. Aimbase 오케스트레이터 → LLM: "어떤 도구 쓸까?"
3. LLM: "order_search 써" (소비앱이 만든 도구)
4. Aimbase → Agent 레지스트리에서 해당 도구 보유 Agent 조회
5. Aimbase → Agent MCP 연결 → tool_call 실행 → 결과 수신
6. Aimbase → LLM: "파일 내용 이거야, 다음은?"
7. 3~6 반복 (최대 도구 루프 횟수)
8. MCP 연결 종료
9. Aimbase → 사용자: "최종 분석 결과"
```

> **도구 이름** (CR-255): Aimbase 서버에 이미 있는 이름과 SDK 기본 도구 14개(§ 3.3)의 이름은 Agent 가 올려도 서버에 실리지 않는다. 모델이 그 이름을 부르면 서버 도구가 실행된다. Agent 쪽에서 실행할 도구에는 소비앱 고유의 이름을 붙인다.
> 서버가 Agent 의 MCP 주소에 닿지 않으면 그 Agent 의 도구는 목록에서 빠지고, 다시 닿으면 30초 안에 돌아온다.

---

## 5. 설정 레퍼런스

### AgentConfig

| 필드 | 타입 | 기본값 | 설명 |
|------|------|--------|------|
| `agentName` | String | (필수) | 에이전트 식별 이름 |
| `aimbaseUrl` | String | (필수) | Aimbase 서버 URL |
| `apiKey` | String | (필수) | 인증 API 키 |
| `mcpPort` | int | (필수) | MCP 서버 바인딩 포트 |
| `workspaceBase` | String | `/data/workspaces` | 워크스페이스 루트 경로 |
| `heartbeatIntervalMs` | long | `60000` | 하트비트 간격 (ms) |
| `stunServer` | String | `stun.l.google.com` | STUN 서버 호스트 |
| `stunPort` | int | `19302` | STUN 서버 포트 |

### 비즈니스 규칙

| 규칙 | 값 | 설명 |
|------|-----|------|
| BIZ-078 | 60초 | 에이전트 하트비트 간격 |
| BIZ-079 | 5분 | 무응답 시 STALE 처리 임계값 |
| BIZ-080 | 30초 | Aimbase 측 원격 도구 동기화 주기 |

---

## 6. Spring Boot 앱에서 사용

Spring Boot 앱에서는 `SdkToolBeanConfig`를 참고하여 Bean으로 등록할 수 있습니다.

```java
@Configuration
public class ToolConfig {

    @Bean
    public SdkToolKit sdkToolKit() {
        return new SdkToolKit("/my/workspace");
    }

    @Bean
    public AgentLifecycle agentLifecycle(SdkToolKit kit) {
        AgentConfig config = new AgentConfig(
            "my-spring-agent", "http://aimbase:8080", "api-key", 8190);

        return new AgentLifecycle(config, kit.getAllTools());
    }
}
```

```java
@Component
public class AgentStartupRunner implements ApplicationRunner {

    private final AgentLifecycle agent;

    public AgentStartupRunner(AgentLifecycle agent) {
        this.agent = agent;
    }

    @Override
    public void run(ApplicationArguments args) {
        agent.start();
        Runtime.getRuntime().addShutdownHook(new Thread(agent::close));
    }
}
```

---

## 7. 트러블슈팅

### STUN 탐색 실패

```
WARN  StunAddressResolver - STUN discovery failed, falling back to local address
```

- 방화벽이 UDP 19302 포트를 차단하는 환경
- 폴백: `InetAddress.getLocalHost()` 사용 (같은 네트워크에서는 문제 없음)
- 사내 STUN 서버가 있으면 `AgentConfig`의 `stunServer` 지정

### 에이전트 STALE 처리

```
WARN  AgentRegistryService - Agent marked STALE: id=..., lastHeartbeat=...
```

- 5분간 하트비트 미수신 → 자동 STALE 처리
- 하트비트 재개 시 자동 ACTIVE 복구
- 원인: 네트워크 단절, 프로세스 일시 중지

### MCP 연결 타임아웃

```
WARN  RemoteAgentToolExecutor - Remote tool execution failed: Connection timed out
```

- Agent MCP 서버가 중지 또는 네트워크 도달 불가
- 로컬 네트워크에서는 방화벽 확인
- TURN 서버 미구축 시 NAT 뒤의 Agent는 직접 연결 불가

---

## 6. 독립 실행형 Agent (aimbase-agent)

코드 작성 없이 **설치만으로** Aimbase Agent를 사용할 수 있는 독립 실행형 모듈입니다.

### 설치

| 플랫폼 | 설치 파일 | 설치 방법 |
|--------|----------|----------|
| macOS | `AimbaseAgent.dmg` | DMG 열기 → Applications 드래그 |
| Windows | `AimbaseAgent.msi` | MSI 더블클릭 → 설치 마법사 |
| Linux | `aimbase-agent.jar` | `java -jar aimbase-agent.jar` |

### 설정

설치 후 `~/.aimbase-agent/config/application.yml`을 편집합니다:

```yaml
agent:
  name: my-agent                    # 에이전트 이름
  aimbase-url: http://server:8181   # Aimbase 서버 URL (필수)
  api-key: your-api-key             # API 키 (필수)
  mcp-port: 8190                    # MCP 서버 포트
  workspace-path: ~/my-workspace    # 작업 디렉토리 (비우면 ~/aimbase-workspace)
  disabled-tools: []                # 비활성화할 도구 (예: [bash])
```

### 실행/관리

```bash
# macOS — launchd 서비스 (설치 시 자동 등록)
launchctl start com.platform.aimbase-agent
launchctl stop com.platform.aimbase-agent

# Windows — WinSW 서비스 (설치 시 자동 등록)
# 시작 메뉴 → AimbaseAgent

# Linux — 수동 실행
java -jar aimbase-agent.jar \
  --agent.aimbase-url=http://server:8181 \
  --agent.api-key=your-key
```

### 로그/상태

- 로그: `~/.aimbase-agent/logs/agent.log` (14일 보관)
- 상태: `~/.aimbase-agent/status.json` (5분 주기 갱신)

### 기본 제공 도구 (14개)

| 도구 | 설명 |
|------|------|
| `file_read` | 파일 읽기 |
| `file_write` | 파일 쓰기 |
| `glob` | 패턴 파일 검색 |
| `grep` | 파일 내용 검색 |
| `safe_edit` | 안전한 파일 편집 |
| `patch_apply` | 패치 적용 |
| `path_info` | 경로 정보 조회 |
| `structured_search` | 구조화된 검색 |
| `document_section_read` | 문서 섹션 읽기 |
| `workspace_snapshot` | 워크스페이스 스냅샷 |
| `bash` | 셸 명령 실행 |
| `calculator` | 계산 |
| `get_current_time` | 현재 시간 |
| `zip_extract` | ZIP 압축 해제 |

> `disabled-tools`에 도구 이름을 추가하면 해당 도구가 비활성화됩니다.

---

## 7. ToolResult → String 직렬화 규칙 (CR-067)

`EnhancedToolExecutor.execute(Map)` default bridge 와 `AgentMcpServer` (MCP 서버 도구 디스패치) 는 모두 `ToolResultRenderer.render(ToolResult)` 를 통해 `ToolResult` 를 String 으로 직렬화한다. **본문(파일 내용·stdout·grep 결과 등)을 손실 없이 노출**하는 표준 규칙이다.

### 규칙 요약

| 입력 | 직렬화 결과 |
|---|---|
| `ToolResult` 가 null | 빈 문자열 |
| `output == null` && `success=true` | `summary` 만 (헤더 없음) |
| `output instanceof CharSequence` | `# {summary}\n{본문}` |
| `output instanceof Map`, 본문 키 발견 | `# {summary}\n{본문}\n\n--- meta ---\n{잔여키 pretty JSON}` |
| `output instanceof Map`, 본문 키 미발견 | `# {summary}\n{전체 pretty JSON}` |
| `output instanceof Collection / Number / Boolean / record / 그 외` | `# {summary}\n{pretty JSON}` |
| `success=false` | `[ERROR] {summary}\n{output 본문?}` |
| 직렬화 실패 | `toString()` 폴백 + WARN 로그 |
| `summary == body` | 헤더 중복 생략 |
| `summary` 빈 문자열 | 헤더 생략, 본문만 |

### Map 본문 키 우선순위

`output instanceof Map` 인 경우, 본문 텍스트가 들어가는 키를 다음 순서로 탐색해 첫 발견 값을 본문으로 사용한다:

1. **텍스트 본문** (`CharSequence`): `content` → `stdout` → `text` → `body` → `tree` → `diff` → `appliedDiff`
2. **List 본문** (`Collection`): `matches` → `filenames` → `results` → `sections`

위 키에 매칭되는 값을 발견하면 그 값을 본문으로 추출하고, 잔여 키들은 `--- meta ---` 섹션 아래 pretty JSON 으로 부착한다. 매칭 키가 없으면 Map 전체를 pretty JSON 으로 직렬화한다.

### 도구 작성 가이드

- 본문이 큰 텍스트(파일 내용·stdout 등)는 위 표의 본문 키 중 하나로 `output` Map 에 넣는다 — 모델이 메타가 아닌 본문을 직접 받게 된다
- 본문이 List 인 경우(grep matches·glob filenames 등)도 동일하게 본문 키 사용
- 본문 키 우선순위에 없는 신규 도구 키를 쓰려면 `ToolResultRenderer` 의 `TEXT_BODY_KEYS` / `LIST_BODY_KEYS` 에 추가 필요 (PR 권장)
- `summary` 는 본문 헤더로 부착되므로 본문과 동일 텍스트로 두지 말 것 (한 줄 요약으로)

### 호출처

이 규칙은 다음 모든 경로에서 자동 적용된다:
- `AgentMcpServer.dispatch` (MCP 서버 도구 호출 → Claude CLI 등 MCP 클라이언트에 전달)
- `EnhancedToolExecutor.execute(Map)` default bridge (모든 1-arg 호출처 — 향후 SDK 사용자 포함)

### 결과 크기 (CR-153)

`AgentMcpServer.dispatch` 는 직렬화한 결과를 자르지 않고 그대로 보낸다. 이전 판은 8,000자(앞 70%, 뒤 30%)로 잘랐고, 가운데는 되찾을 수 없었다. 큰 결과는 받는 쪽이 다룬다. Aimbase API 경로는 도구 결과 축약과 원본 보관(read_tool_result), CLI 경로는 런타임 설정 `orchestrator.mcp-tool-result-max-chars`(기본 200,000자)까지 그대로 넘긴다. 그보다 큰 결과가 나오는 도구는 범위나 쪽 번호를 받아 나눠 주게 만든다. `McpResultTruncator` 는 tool-sdk-core 에서 빠졌다.

신 인터페이스 `EnhancedToolExecutor.execute(Map, ToolContext)` 를 직접 호출하는 경우(예: `ToolRegistry.execute(ToolCall, ToolContext)`)는 `ToolResult` 그대로 받으므로 별도 직렬화가 필요 없다.

---

## 변경 이력

| 버전 | 날짜 | 변경 내용 |
|------|------|----------|
| v1.6.0 | 2026-12-18 | **CR-255 도구 이름과 작업 폴더** (§ 3.3, § 4.4). 서버 도구나 SDK 기본 도구와 이름이 같은 도구는 Aimbase 에 실리지 않음. `ZipExtractTool(WorkspaceResolver)` 추가, 폴더를 훑는 도구는 바로 가기 파일을 열지 않음, `PatchApplyTool` 은 적용하는 쪽의 작업 폴더로 대상 파일을 다시 확인함 |
| v1.5.0 | 2026-10-25 | **CR-156 등록 인증과 재등록** (§ 4.3). `AgentConfig.apiKey` 는 그 테넌트의 시스템 API 키여야 한다(Aimbase 가 등록, 해제, 하트비트를 인증한다). `AgentLifecycle` 은 등록 실패나 하트비트 404 뒤 하트비트 주기마다 다시 등록한다. `AimbaseRegistrationClient.heartbeat` 가 응답 코드를 돌려준다 |
| v1.4.0 | 2026-10-25 | **CR-153 결과 크기** (§ 7). `AgentMcpServer.dispatch` 가 결과를 8,000자로 자르지 않는다. tool-sdk-core 의 `McpResultTruncator` 제거(BREAKING. 로컬 저장소 전체에서 쓰는 곳 없음) |
| v1.3.1 | 2026-06-18 | **현행화 — 헤더 동기화 + CR-073 명시**. 헤더 표기를 변경이력 최신에 맞춰 v1.3.1(2026-06-18)로 정정(이전 헤더 v1.2.0 으로 멈춰 있었음). **CR-073 (BREAKING)** — `aimbase-agent --runner-mode` 플래그 **폐지**. v1.3.0 카드의 `--runner-mode`(CR-071 도입)는 그 시점 기록이며, 이후 `--mcp-stdio` 외 모든 진입은 **SERVLET 단일 컨텍스트**로 통합되어 `--runner-mode` 플래그는 박혀 있어도 무시된다. § 6 본문(설치/config 편집)은 플래그를 안내하지 않으므로 무수정. 신규 코드 없음 — 문서만 |
| v1.3.0 | 2026-04-27 | CR-071 — aimbase-agent 에 `--runner-mode` 추가 (`ClaudeCliRunner` HTTP 서비스). 기존 `--mcp-stdio` 와 별개 모드 — Aimbase 서버의 `ClaudeCliAdapter` 가 `/v1/chat`, `/v1/chat/stream`, `/v1/cancel` 호출. agent 등록 시 metadata 에 `runnerEndpoint` / `runnerApiKeyHash` 포함하면 `runner_capability=true` 자동 설정. 신규 모듈 `cli-runner` (Worker/Pool/CommandBuilder, CR-050/CR-069 자산 이동). 기존 `ClaudeCliLlmAdapter` / `ClaudeCodeTool` 즉시 삭제 |
| v1.2.0 | 2026-04-26 | CR-067 — `ToolResultRenderer` 신설 + `EnhancedToolExecutor` default bridge 본문 노출 정정 + 직렬화 규칙 섹션 추가 |
| v1.1.0 | 2026-04-10 | CR-042 독립 실행형 Agent (aimbase-agent) 섹션 추가 |
| v1.0.0 | 2026-04-10 | CR-041 초판 — sdk-core 14개 도구, sdk-mcp Agent 생명주기, Agent Registry API |
