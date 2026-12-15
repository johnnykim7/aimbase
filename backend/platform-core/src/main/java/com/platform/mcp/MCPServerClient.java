package com.platform.mcp;

import com.platform.tool.model.UnifiedToolDef;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpTransportException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 단일 MCP 서버와의 연결을 관리하는 클라이언트.
 *
 * MCP Java SDK 2.1.0 사용. 2.0.x 는 SSE 유지 신호가 쌓이면 응답을 더 읽지 않아 쓸 수 없다(CR-248).
 * 현재 지원 transport: http/sse
 * - "http", "sse" → HttpClientSseClientTransport
 */
public class MCPServerClient implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(MCPServerClient.class);

    private final String serverId;
    /** CR-124: true 면 Streamable HTTP, false 면 기존 SSE. */
    private final boolean streamable;
    // SSE 세션 무효화(사이드카 재기동 등) 시 reconnect 로 교체하므로 final 아님.
    private volatile McpSyncClient client;
    /** 끊긴 것을 확인하고 닫은 연결. 새 연결로 바뀌기 전에 온 호출이 이 연결을 쓰지 않게 한다. */
    private volatile McpSyncClient closedAsLost;
    // 호출자가 락 없이 읽어 연결 여부를 판단한다(MCPRagClient.isAvailable, 재연결 주기 작업).
    private volatile boolean initialized = false;

    /**
     * 세션 생명주기 보호 — ReadWriteLock.
     *
     * <p>원래 문제: 단일 공유 {@link #client}(SSE 세션 1개)를 여러 스레드가 동시에 쓰는데,
     * 한 스레드의 reconnect(close+교체)가 진행 중인 다른 스레드의 세션을 무효화
     * ("MCP session with server terminated" → 상호 reconnect race).
     *
     * <p>해법: 정상 호출(callTool/discoverTools/list·readResource/connect)은 <b>read 락</b>으로
     * 서로 동시 허용한다(SSE 세션은 동시 요청 다중화 지원 — 사이드카 렌더 N개 병렬 유지).
     * 세션을 교체하는 reconnect/close 만 <b>write 락</b>으로 배타 실행한다. 정상 호출 중에는 reconnect 가
     * write 락을 못 잡아 "호출 중 세션 교체"가 불가능 → race 제거. 동시에 정상 호출끼리는 직렬화하지
     * 않아 throughput 보존(전면 직렬화의 부작용 — 무거운 렌더 1건이 뒤를 막던 문제 — 해소).
     */
    private final java.util.concurrent.locks.ReadWriteLock sessionLock =
            new java.util.concurrent.locks.ReentrantReadWriteLock();

    // reconnect 시 동일 파라미터로 client 를 재생성하기 위해 보존.
    private final UrlSplit urlSplit;
    private final int requestTimeoutSeconds;
    /** CR-145: 등록 config.headers. 값은 비밀이라 로그에는 이름만 남긴다. */
    private final Map<String, String> headers;

    /** 기본 requestTimeout 30초. 문서 파싱처럼 오래 걸리는 호출은 아래 오버로드로 상향한다. */
    private static final int DEFAULT_REQUEST_TIMEOUT_SECONDS = 30;

    /** 핑에 이 시간 안에 답이 없으면 끊긴 연결로 본다. 서버가 바빠 늦게 답하는 때를 끊김으로 보지 않을 만큼 둔다. */
    private static final int PING_TIMEOUT_SECONDS = 30;

    /**
     * 호출 하나가 쓸 연결을 기다리는 시간의 끝. 다시 연결하는 시간도 들어간다. 넘으면 쌓아 두지 않고 나중에 다시
     * 보내라고 답해, 부른 쪽이 기다리는 시간이 이 시간과 요청 제한 시간을 더한 것을 넘지 않게 한다.
     */
    private static final int SESSION_WAIT_SECONDS = 15;

    private static final int RETRY_AFTER_SECONDS = 30;

    /** SDK 2.1.0 의 기본 한도 16MB 는 PDF 여러 쪽을 그림으로 받는 답보다 작아, 넘으면 답이 오지 않는다. 한도를 두지 않는다. */
    private static final int MAX_RESPONSE_CHARS = Integer.MAX_VALUE;

    public MCPServerClient(String serverId, String transport, Map<String, Object> config) {
        this(serverId, transport, config, DEFAULT_REQUEST_TIMEOUT_SECONDS);
    }

    /**
     * requestTimeout 을 외부에서 주입하는 생성자.
     * PDF 다운로드+파싱처럼 오래 걸리는 사이드카 호출(parse_document 등)은 30초로 부족하므로
     * 호출부(MCPRagClient)에서 더 긴 값을 넘긴다. connect/initialization 은 30초 유지(연결·핸드셰이크는 빨라야 함).
     */
    public MCPServerClient(String serverId, String transport, Map<String, Object> config, int requestTimeoutSeconds) {
        this.serverId = serverId;

        String url = (String) config.get("url");
        if (url == null) {
            throw new IllegalArgumentException("MCP server config must contain 'url' for transport: " + transport);
        }

        // CR-124: "streamable"/"streamable-http" 는 Streamable HTTP 클라이언트로 붙는다.
        // aimbase agent 는 SDK 2.0.0 전환으로 /mcp(Streamable) 만 노출하므로 이 경로가 필요하다.
        // Python 사이드카(rag/safety/evaluation)는 여전히 SSE 라 기존 경로를 유지한다.
        this.streamable = "streamable".equalsIgnoreCase(transport)
                || "streamable-http".equalsIgnoreCase(transport);

        // SDK 0.10.0 의 HttpClientSseClientTransport 는 baseUri + sseEndpoint("/sse" 기본)
        // 형태로 호출. Java URI.resolve 는 절대경로(sseEndpoint) 가 base path 를 덮어쓰므로,
        // baseUri 에 context path(`/api/mcp`) 가 포함돼 있으면 호출이 root(`/sse`) 로 가서 404.
        // → DB url(`http://host:8183/api/mcp`) 을 scheme://authority 와 path 로 분리해
        //    baseUri = scheme://authority, sseEndpoint = path + "/sse" 로 설정한다.
        // CR-124: Streamable 은 "/sse" 를 붙이면 안 된다(단일 엔드포인트를 그대로 사용).
        UrlSplit split = this.streamable ? splitBaseAndPath(url) : splitBaseAndSsePath(url);
        this.headers = MCPServerHeaders.from(config);
        log.info("MCP server '{}' transport split: baseUri={}, endpoint={}, streamable={}, headers={}",
                serverId, split.baseUri, split.sseEndpoint, this.streamable, this.headers.keySet());

        this.urlSplit = split;
        this.requestTimeoutSeconds = requestTimeoutSeconds;
        this.client = buildClient();
    }

    /**
     * transport + sync client 생성. 생성자와 {@link #reconnect()} 가 공용으로 사용한다.
     * 보존된 urlSplit/requestTimeoutSeconds 로 동일 구성을 재현한다.
     */
    private McpSyncClient buildClient() {
        // CR-124: Streamable 은 단일 엔드포인트(하위경로 없음)라 baseUri+endpoint 로 그대로 붙인다.
        // CR-145: 머리글이 있을 때만 요청 꾸밈을 건다. 없는 등록은 SDK 기본 경로를 그대로 탄다.
        McpClientTransport httpTransport;
        if (streamable) {
            HttpClientStreamableHttpTransport.Builder builder = HttpClientStreamableHttpTransport
                    .builder(urlSplit.baseUri())
                    .endpoint(urlSplit.sseEndpoint())
                    .customizeClient(b -> b.connectTimeout(Duration.ofSeconds(30)))
                    .maxResponseSize(MAX_RESPONSE_CHARS);
            if (!headers.isEmpty()) builder.httpRequestCustomizer(this::applyHeaders);
            httpTransport = builder.build();
        } else {
            HttpClientSseClientTransport.Builder builder = HttpClientSseClientTransport
                    .builder(urlSplit.baseUri())
                    .sseEndpoint(urlSplit.sseEndpoint())
                    .customizeClient(b -> b.connectTimeout(Duration.ofSeconds(30)))
                    .maxResponseSize(MAX_RESPONSE_CHARS);
            if (!headers.isEmpty()) builder.httpRequestCustomizer(this::applyHeaders);
            httpTransport = builder.build();
        }
        return McpClient.sync(httpTransport)
                .clientInfo(new McpSchema.Implementation("aimbase", "1.0.0"))
                .requestTimeout(Duration.ofSeconds(requestTimeoutSeconds))
                .initializationTimeout(Duration.ofSeconds(30))
                .build();
    }

    /** SDK 가 SSE 연결, 메시지 보내기, Streamable 요청마다 부른다. 같은 이름은 등록 값으로 덮는다. */
    private void applyHeaders(HttpRequest.Builder request, String method, URI endpoint, String body,
                              McpTransportContext context) {
        headers.forEach(request::setHeader);
    }

    /**
     * 연결이 없거나 핑에 답하지 않으면 새로 연결한다. 핑은 도구 호출과 달리 서버가 바빠도 바로 답하므로, 답이 없으면
     * 연결이 끊긴 것이다.
     *
     * @return 새로 연결했으면 true
     */
    public boolean reconnectIfDead() {
        // 연결이 없으면 다른 호출이 지금 새로 연결하는 중일 수 있으므로 client 를 닫지 않는다
        McpSyncClient checked = initialized ? client : null;
        if (checked != null) {
            if (isAlive(checked)) {
                return false;
            }
            closeLost(checked);
        }
        reconnectUnlessReplaced(checked);
        return true;
    }

    /**
     * 끊긴 연결을 바로 닫는다. 그 연결로 답을 기다리던 호출이 제한 시간까지 붙잡고 있으면 새 연결도 그만큼 늦어진다.
     */
    private void closeLost(McpSyncClient lost) {
        if (client != lost || closedAsLost == lost) {
            return;
        }
        closedAsLost = lost;
        closeQuietly(lost);
    }

    private void closeQuietly(McpSyncClient target) {
        try {
            target.close();
        } catch (Exception e) {
            log.warn("MCP server '{}' error closing stale client: {}", serverId, e.getMessage());
        }
    }

    /**
     * 새 client 로 다시 초기화한다. 다른 호출이 이미 새로 연결했으면 그 연결을 쓰고, 그 연결이 초기화에 실패해 있으면
     * 다시 만든다. 세션 교체는 write 락(배타)이라 진행 중인 read 호출이 다 빠진 뒤에 일어난다.
     *
     * @param failed 바꿀 연결. 연결이 없었으면 null
     */
    private void reconnectUnlessReplaced(McpSyncClient failed) {
        sessionLock.writeLock().lock();
        try {
            if (initialized && client != failed) {
                return;
            }
            closeQuietly(client);
            this.initialized = false;
            this.client = buildClient();
            connectLocked();
            log.info("MCP server '{}' reconnected (new session)", serverId);
        } finally {
            sessionLock.writeLock().unlock();
        }
    }

    private boolean isAlive(McpSyncClient target) {
        try {
            CompletableFuture.runAsync(target::ping, Thread::startVirtualThread)
                    .get(PING_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return true;
        } catch (ExecutionException e) {
            // 핑을 모르는 서버도 오류로 답했으면 연결은 살아 있다
            return e.getCause() instanceof McpError;
        } catch (TimeoutException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * DB 에 저장된 단일 url 을 SDK 가 요구하는 (baseUri, sseEndpoint) 쌍으로 분리.
     *
     * 규칙:
     * - 입력에 path 가 없거나 "/" 만 있으면 baseUri=입력, sseEndpoint="/sse" (SDK 기본 동작과 동일)
     * - 입력에 path 가 있으면 baseUri=scheme://authority, sseEndpoint=path 끝의 "/sse" 보장
     *   - 이미 "/sse" 로 끝나면 그대로 사용
     *   - 끝이 "/" 면 "sse" 만 붙임
     *   - 그 외엔 "/sse" 를 append
     * - 잘못된 URL 이면 IllegalArgumentException
     *
     * package-private — 단위 테스트용.
     */
    static UrlSplit splitBaseAndSsePath(String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid MCP server url: " + url, e);
        }
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("MCP server url must be absolute (scheme://host): " + url);
        }
        String authority = uri.getScheme() + "://" + uri.getRawAuthority();
        String path = uri.getRawPath();
        if (path == null || path.isEmpty() || "/".equals(path)) {
            return new UrlSplit(authority, "/sse");
        }
        String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        String sseEndpoint;
        if (trimmed.endsWith("/sse")) {
            sseEndpoint = trimmed;
        } else {
            sseEndpoint = trimmed + "/sse";
        }
        if (!sseEndpoint.startsWith("/")) {
            sseEndpoint = "/" + sseEndpoint;
        }
        return new UrlSplit(authority, sseEndpoint);
    }

    /**
     * CR-124: Streamable HTTP 용 분리 — {@code "/sse"} 를 붙이지 않고 경로를 그대로 보존한다.
     *
     * <p>Streamable 은 하위경로 없는 단일 엔드포인트(예: {@code /mcp})로 동작하므로
     * SSE 규칙(경로 끝에 {@code /sse} 보장)을 적용하면 존재하지 않는 경로로 붙게 된다.</p>
     *
     * package-private — 단위 테스트용.
     */
    static UrlSplit splitBaseAndPath(String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid MCP server url: " + url, e);
        }
        if (uri.getScheme() == null || uri.getHost() == null) {
            throw new IllegalArgumentException("MCP server url must be absolute (scheme://host): " + url);
        }
        String authority = uri.getScheme() + "://" + uri.getRawAuthority();
        String path = uri.getRawPath();
        if (path == null || path.isEmpty() || "/".equals(path)) {
            return new UrlSplit(authority, "/mcp");
        }
        String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        if (!trimmed.startsWith("/")) {
            trimmed = "/" + trimmed;
        }
        return new UrlSplit(authority, trimmed);
    }

    /** package-private — splitBaseAndSsePath 의 반환 타입. */
    record UrlSplit(String baseUri, String sseEndpoint) {}

    /**
     * MCP 서버 초기화 핸드쉐이크 수행.
     * listTools(), callTool() 호출 전에 반드시 호출해야 함.
     */
    public void connect() {
        // 초기화는 initialized 플래그를 쓰므로 write 락(배타). 한 번만 일어나고 드물다.
        sessionLock.writeLock().lock();
        try {
            connectLocked();
        } finally {
            sessionLock.writeLock().unlock();
        }
    }

    /** write 락(connect/reconnect)을 이미 보유한 상태에서 호출되는 초기화 본체. */
    private void connectLocked() {
        if (!initialized) {
            McpSchema.InitializeResult result = client.initialize();
            initialized = true;
            log.info("Connected to MCP server '{}' — serverInfo={}, protocol={}",
                    serverId,
                    result.serverInfo() != null ? result.serverInfo().name() : "unknown",
                    result.protocolVersion());
        }
    }

    /** 호출 진입 시 초기화 보장 — 미초기화면 write 락으로 connect. 이미 초기화면 즉시 통과(락 없음). */
    private void ensureConnected() {
        if (!initialized) {
            connect();
        }
    }

    /**
     * MCP 서버에서 사용 가능한 도구 목록 조회.
     * @return UnifiedToolDef 목록 (ToolRegistry에 등록 가능한 형태)
     */
    public List<UnifiedToolDef> discoverTools() {
        ensureConnected();
        sessionLock.readLock().lock();
        try {
            List<McpSchema.Tool> mcpTools = client.listTools().tools();
            log.info("Discovered {} tool(s) from MCP server '{}'", mcpTools.size(), serverId);
            return mcpTools.stream()
                    .map(this::toUnifiedToolDef)
                    .toList();
        } finally {
            sessionLock.readLock().unlock();
        }
    }

    /**
     * MCP 서버에서 특정 도구 실행.
     *
     * <p>보내지 못한 요청(서버 재기동으로 없어진 세션, 연결 거부)은 다시 연결해 한 번 더 보낸다. 제한 시간 안에 답이
     * 없는 요청은 다시 보내지 않는다(CR-248). 서버에서 돌고 있을 수 있어 다시 보내면 같은 일이 겹쳐 쌓인다.</p>
     *
     * @param toolName 도구 이름
     * @param input    도구 입력 파라미터
     * @return 실행 결과 문자열
     * @throws MCPToolTimeoutException 제한 시간 안에 답이 없음
     * @throws RetryLaterException     다시 연결하는 중이라 보내지 않았거나, 도는 중에 연결이 끊김
     */
    public String callTool(String toolName, Map<String, Object> input) {
        ensureConnected();
        long sessionDeadline = System.nanoTime() + Duration.ofSeconds(SESSION_WAIT_SECONDS).toNanos();
        McpSyncClient used = acquireSession(sessionDeadline);
        McpSchema.CallToolResult result;
        try {
            // 정상 경로 = read 락(동시 호출 허용, 서로 안 막음 — 렌더 N개 병렬 유지).
            result = callAndRelease(used, toolName, input);
        } catch (MCPToolTimeoutException e) {
            // 부른 쪽은 이미 제한 시간을 다 기다렸으므로 연결 확인은 뒤에서 한다
            Thread.startVirtualThread(this::reconnectQuietlyIfDead);
            throw e;
        } catch (Exception e) {
            // ★read 락을 잡은 채 reconnect(write 락)를 호출하면 업그레이드 deadlock → 반드시 read 락이
            //   풀린 상태에서 reconnect 한다(callAndRelease 의 finally 가 read 락 해제 후 여기 도달).
            if (isSendFailure(e)) {
                closeLost(used);
            } else if (client != used || closedAsLost == used) {
                throw new RetryLaterException("Connection to MCP server '" + serverId + "' was lost while '"
                        + toolName + "' was running. Retry shortly.", RETRY_AFTER_SECONDS);
            }
            log.warn("MCP tool '{}' call failed ({}), reconnecting and retrying once", toolName, e.getMessage());
            reconnectUnlessReplaced(used);
            result = callAndRelease(acquireSession(sessionDeadline), toolName, input);
        }

        String text = extractText(result);

        // CR-127: isError 를 삼키지 않는다. 이전에는 로그만 남기고 텍스트를 정상 반환값처럼
        // 돌려줘, 호출자(디스패처)가 실패를 알 수 없었다. 디스패처는 예외만 errorResult 로
        // 변환하므로 CLI 에는 isError:false 로 나갔고, 모델은 실패를 모른 채 없는 데이터를
        // 창작했다. 예외로 승격해 실패가 CLI 까지 실패로 전달되게 한다.
        if (Boolean.TRUE.equals(result.isError())) {
            log.warn("MCP tool '{}' returned an error result: {}", toolName, text);
            throw new MCPToolErrorException(toolName, text);
        }

        return text;
    }

    /** CallToolResult 의 TextContent 블록만 이어붙인다. */
    private static String extractText(McpSchema.CallToolResult result) {
        return result.content().stream()
                .filter(c -> c instanceof McpSchema.TextContent)
                .map(c -> ((McpSchema.TextContent) c).text())
                .collect(Collectors.joining("\n"));
    }

    /**
     * read 락을 잡고 지금 연결을 돌려준다. 다시 연결하는 동안 호출이 쌓였다가 한꺼번에 나가지 않게 기다리는 시간에
     * 끝을 둔다.
     */
    private McpSyncClient acquireSession(long deadlineNanos) {
        long left = deadlineNanos - System.nanoTime();
        boolean locked = false;
        try {
            locked = left > 0 && sessionLock.readLock().tryLock(left, TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!locked) {
            throw new RetryLaterException("MCP server '" + serverId + "' is reconnecting. Retry shortly.",
                    RETRY_AFTER_SECONDS);
        }
        return client;
    }

    /** {@link #acquireSession} 으로 잡은 연결에서 도구를 한 번 부르고 read 락을 푼다(reconnect 업그레이드 회피). */
    private McpSchema.CallToolResult callAndRelease(McpSyncClient session, String toolName, Map<String, Object> input) {
        try {
            if (session == closedAsLost) {
                throw new McpTransportException("connection is closed");
            }
            return session.callTool(new McpSchema.CallToolRequest(toolName, input));
        } catch (RuntimeException e) {
            if (isRequestTimeout(e)) {
                throw new MCPToolTimeoutException(toolName, requestTimeoutSeconds, e);
            }
            throw e;
        } finally {
            sessionLock.readLock().unlock();
        }
    }

    /** 요청이 서버에 닿지 못한 실패(없어진 세션의 404, 연결 거부). */
    private static boolean isSendFailure(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof McpTransportException || cause instanceof IOException) {
                return true;
            }
        }
        return false;
    }

    /** SDK 는 requestTimeout 을 넘기면 TimeoutException 을 감싸 던진다. 연결 실패(ConnectException 등)와 구분한다. */
    private static boolean isRequestTimeout(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof TimeoutException) {
                return true;
            }
        }
        return false;
    }

    private void reconnectQuietlyIfDead() {
        try {
            if (reconnectIfDead()) {
                log.warn("MCP server '{}' did not answer a ping after a timed out call, reconnected", serverId);
            }
        } catch (Exception e) {
            log.warn("MCP server '{}' reconnect failed: {}", serverId, e.getMessage());
        }
    }

    /**
     * MCP 서버에서 리소스 목록 조회.
     * @return 리소스 목록 (URI, name, description, mimeType)
     */
    public List<Map<String, Object>> listResources() {
        ensureConnected();
        sessionLock.readLock().lock();
        try {
            McpSchema.ListResourcesResult result = client.listResources();
            return result.resources().stream()
                    .map(r -> {
                        Map<String, Object> m = new java.util.LinkedHashMap<>();
                        m.put("uri", r.uri());
                        m.put("name", r.name());
                        if (r.description() != null) m.put("description", r.description());
                        if (r.mimeType() != null) m.put("mimeType", r.mimeType());
                        m.put("serverId", serverId);
                        return m;
                    })
                    .toList();
        } catch (Exception e) {
            log.warn("listResources failed for server '{}': {}", serverId, e.getMessage());
            return List.of();
        } finally {
            sessionLock.readLock().unlock();
        }
    }

    /**
     * MCP 서버에서 특정 리소스 읽기.
     * @param uri 리소스 URI
     * @return 콘텐츠 맵 { uri, mimeType, content, type }
     */
    public Map<String, Object> readResource(String uri) {
        ensureConnected();
        sessionLock.readLock().lock();
        try {
            McpSchema.ReadResourceResult result = client.readResource(
                    new McpSchema.ReadResourceRequest(uri));

            Map<String, Object> response = new java.util.LinkedHashMap<>();
            response.put("uri", uri);

            if (result.contents() != null && !result.contents().isEmpty()) {
                var content = result.contents().get(0);
                if (content instanceof McpSchema.TextResourceContents textContent) {
                    response.put("type", "text");
                    response.put("mimeType", textContent.mimeType());
                    response.put("content", textContent.text());
                } else if (content instanceof McpSchema.BlobResourceContents blobContent) {
                    response.put("type", "blob");
                    response.put("mimeType", blobContent.mimeType());
                    response.put("content", blobContent.blob());
                }
            }
            return response;
        } finally {
            sessionLock.readLock().unlock();
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    @Override
    public void close() {
        // 세션 종료 = write 락(배타). 진행 중 read 호출이 다 빠진 뒤 닫는다.
        sessionLock.writeLock().lock();
        try {
            client.close();
            initialized = false;
            log.info("Disconnected from MCP server '{}'", serverId);
        } catch (Exception e) {
            log.warn("Error closing MCP client for server '{}': {}", serverId, e.getMessage());
        } finally {
            sessionLock.writeLock().unlock();
        }
    }

    private UnifiedToolDef toUnifiedToolDef(McpSchema.Tool tool) {
        Map<String, Object> schema = buildSchema(tool.inputSchema());
        return new UnifiedToolDef(tool.name(), tool.description(), schema);
    }

    /**
     * CR-124 (SDK 2.0.0): {@code Tool.inputSchema()} 게터 반환 타입이
     * {@code McpSchema.JsonSchema} → {@code Map<String,Object>} 로 바뀌었다.
     * 원격 서버가 준 스키마 Map 을 그대로 신뢰하지 않고 필요한 키만 정규화해 옮긴다.
     */
    private Map<String, Object> buildSchema(Map<String, Object> jsonSchema) {
        if (jsonSchema == null || jsonSchema.isEmpty()) {
            return Map.of("type", "object", "properties", Map.of());
        }
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        if (jsonSchema.get("type") != null) result.put("type", jsonSchema.get("type"));
        if (jsonSchema.get("properties") != null) result.put("properties", jsonSchema.get("properties"));
        if (jsonSchema.get("required") != null) result.put("required", jsonSchema.get("required"));
        if (jsonSchema.get("additionalProperties") != null)
            result.put("additionalProperties", jsonSchema.get("additionalProperties"));
        if (result.isEmpty()) {
            result.put("type", "object");
            result.put("properties", Map.of());
        }
        return result;
    }
}
