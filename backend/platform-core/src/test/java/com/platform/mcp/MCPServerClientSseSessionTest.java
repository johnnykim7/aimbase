package com.platform.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** SSE 연결 하나를 오래 쓰는 동안의 호출(CR-248). 도구 echo 는 바로 답하고 silent 는 답하지 않는다. */
class MCPServerClientSseSessionTest {

    private static final int KEEP_ALIVES = 600;
    private static final int REQUEST_TIMEOUT_SECONDS = 3;
    private static final int LARGE_ANSWER_CHARS = 20_000_000;

    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicInteger sseConnections = new AtomicInteger();
    private final List<String> toolCalls = new CopyOnWriteArrayList<>();
    private volatile int liveSession;
    private volatile OutputStream sse;
    private HttpServer server;
    private MCPServerClient client;

    @BeforeEach
    void connect() throws IOException {
        startServer(0);
        client = new MCPServerClient("fake", "sse",
                Map.of("url", "http://127.0.0.1:" + server.getAddress().getPort()), REQUEST_TIMEOUT_SECONDS);
        client.connect();
    }

    @AfterEach
    void close() {
        client.close();
        server.stop(0);
    }

    /**
     * TC-RAG-ING-001. 사이드카(sse-starlette)는 15초마다 주석 줄과 빈 줄로 된 유지 신호를 보낸다. SDK 2.0.x 는 신호마다
     * 받을 수 있는 줄 수(256)를 하나씩 잃어, 운영에서 약 51분마다 연결이 열린 채 응답을 읽지 않았다.
     */
    @Test
    void callStillAnswersAfterManyKeepAlives() throws Exception {
        for (int i = 0; i < KEEP_ALIVES; i++) {
            send(": ping - " + i + "\r\n\r\n");
        }

        assertThat(client.callTool("echo", Map.of())).isEqualTo("ok");
        assertThat(sseConnections).hasValue(1);
    }

    /** TC-RAG-ING-002 */
    @Test
    void timedOutCallIsSentOnceAndKeepsTheLiveSession() {
        assertThatThrownBy(() -> client.callTool("silent", Map.of())).isInstanceOf(MCPToolTimeoutException.class);

        assertThat(client.callTool("echo", Map.of())).isEqualTo("ok");
        assertThat(client.reconnectIfDead()).isFalse();
        assertThat(toolCalls).containsExactly("silent", "echo");
        assertThat(sseConnections).hasValue(1);
    }

    /** TC-RAG-ING-003 */
    @Test
    void callToLostSessionReconnectsAndIsSentAgain() {
        liveSession = -1;

        assertThat(client.callTool("echo", Map.of())).isEqualTo("ok");
        assertThat(toolCalls).containsExactly("echo");
        assertThat(sseConnections).hasValue(2);
    }

    /** TC-RAG-ING-006. 끊긴 연결로 답을 기다리던 호출이 제한 시간까지 새 연결을 막지 않는다. 이미 보낸 호출이라 다시 보내지도 않는다. */
    @Test
    void lostSessionEndsRunningCallsAtOnce() throws Exception {
        CompletableFuture<String> running = CompletableFuture.supplyAsync(() -> client.callTool("silent", Map.of()));
        while (toolCalls.isEmpty()) {
            Thread.sleep(10);
        }
        liveSession = -1;

        assertThat(client.callTool("echo", Map.of())).isEqualTo("ok");
        assertThatThrownBy(running::join).hasCauseInstanceOf(RetryLaterException.class);
        assertThat(toolCalls).containsExactly("silent", "echo");
    }

    /** 다시 연결하지 못한 뒤에도 서버가 돌아오면 다음 확인에서 붙는다. */
    @Test
    void reconnectsOnceTheServerIsBack() throws Exception {
        int port = server.getAddress().getPort();
        server.stop(0);
        assertThatThrownBy(() -> client.callTool("echo", Map.of())).isNotInstanceOf(MCPToolTimeoutException.class);
        assertThat(client.isInitialized()).isFalse();

        startServer(port);

        assertThat(client.reconnectIfDead()).isTrue();
        assertThat(client.callTool("echo", Map.of())).isEqualTo("ok");
    }

    /** TC-RAG-ING-007. 스캔 PDF 20쪽을 그림으로 받는 답은 SDK 2.1.0 의 기본 한도(16MB)를 넘을 수 있다. */
    @Test
    void readsAnswerLargerThanSdkDefaultLimit() {
        assertThat(client.callTool("large", Map.of())).hasSize(LARGE_ANSWER_CHARS);
        assertThat(client.callTool("echo", Map.of())).isEqualTo("ok");
        assertThat(sseConnections).hasValue(1);
    }

    private void startServer(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/sse", this::openSse);
        server.createContext("/messages", this::receiveMessage);
        server.start();
    }

    private void openSse(HttpExchange exchange) throws IOException {
        liveSession = sseConnections.incrementAndGet();
        exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
        exchange.sendResponseHeaders(200, 0);
        sse = exchange.getResponseBody();
        send("event: endpoint\r\ndata: /messages?session_id=" + liveSession + "\r\n\r\n");
    }

    private void receiveMessage(HttpExchange exchange) throws IOException {
        JsonNode message = mapper.readTree(exchange.getRequestBody());
        boolean known = ("session_id=" + liveSession).equals(exchange.getRequestURI().getQuery());
        exchange.sendResponseHeaders(known ? 202 : 404, -1);
        exchange.close();
        if (!known || !message.has("id")) {
            return;
        }
        Object result = switch (message.get("method").asText()) {
            case "initialize" -> Map.of(
                    "protocolVersion", message.at("/params/protocolVersion").asText(),
                    "capabilities", Map.of("tools", Map.of()),
                    "serverInfo", Map.of("name", "fake", "version", "1"));
            case "tools/call" -> callTool(message.at("/params/name").asText());
            case "tools/list" -> Map.of("tools", List.of(
                    Map.of("name", "echo", "inputSchema", Map.of("type", "object"))));
            default -> Map.of();
        };
        if (result != null) {
            send("event: message\r\ndata: " + mapper.writeValueAsString(
                    Map.of("jsonrpc", "2.0", "id", message.get("id"), "result", result)) + "\r\n\r\n");
        }
    }

    private Object callTool(String name) {
        toolCalls.add(name);
        if ("silent".equals(name)) {
            return null;
        }
        String text = "large".equals(name) ? "x".repeat(LARGE_ANSWER_CHARS) : "ok";
        return Map.of("content", List.of(Map.of("type", "text", "text", text)), "isError", false);
    }

    private synchronized void send(String frame) throws IOException {
        sse.write(frame.getBytes(StandardCharsets.UTF_8));
        sse.flush();
    }
}
