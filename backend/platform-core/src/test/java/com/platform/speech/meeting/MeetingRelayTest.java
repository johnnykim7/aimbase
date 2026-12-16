package com.platform.speech.meeting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.ConnectionEntity;
import com.platform.policy.AuditLogger;
import com.platform.speech.SttLocalConnections;
import com.platform.speech.voice.SttStreamClient;
import com.platform.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-247: 회의 듣기 핸드셰이크 검사와 중계(TC-MTG-001 ~ 006, 008). 받아쓰기 서버는 가짜 클라이언트로 바꾼다.
 */
class MeetingRelayTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PlatformSettingsService platformSettings = mock(PlatformSettingsService.class);
    private final SttLocalConnections sttConnections = mock(SttLocalConnections.class);
    private final AuditLogger auditLogger = mock(AuditLogger.class);
    private final Map<String, String> settingValues = new HashMap<>();
    private final FakeStt stt = new FakeStt();
    private final MeetingRegistry registry = new MeetingRegistry();
    private MeetingHandshakeInterceptor interceptor;
    private MeetingRelayHandler handler;
    private ConnectionEntity sttConnection;

    @BeforeEach
    void setUp() {
        TenantContext.setTenantId("t1");
        when(platformSettings.getString(anyString(), any()))
                .thenAnswer(inv -> settingValues.getOrDefault(inv.getArgument(0), inv.getArgument(1)));
        when(platformSettings.getInt(anyString(), anyInt()))
                .thenAnswer(inv -> settingValues.containsKey(inv.getArgument(0))
                        ? Integer.parseInt(settingValues.get(inv.<String>getArgument(0))) : inv.getArgument(1));
        when(platformSettings.getLong(anyString(), anyLong()))
                .thenAnswer(inv -> settingValues.containsKey(inv.getArgument(0))
                        ? Long.parseLong(settingValues.get(inv.<String>getArgument(0))) : inv.getArgument(1));
        when(platformSettings.getDouble(anyString(), anyDouble()))
                .thenAnswer(inv -> settingValues.containsKey(inv.getArgument(0))
                        ? Double.parseDouble(settingValues.get(inv.<String>getArgument(0))) : inv.getArgument(1));
        sttConnection = new ConnectionEntity();
        sttConnection.setId("stt-1");
        sttConnection.setType("stt_local");
        sttConnection.setStatus("connected");
        sttConnection.setConfig(new HashMap<>(Map.of("base_url", "http://127.0.0.1:9100/", "api_key", "k-stt")));
        when(sttConnections.findActive()).thenReturn(Optional.of(sttConnection));

        MeetingSettings settings = new MeetingSettings(platformSettings);
        interceptor = new MeetingHandshakeInterceptor(settings, sttConnections, objectMapper);
        handler = new MeetingRelayHandler(registry, settings, stt, auditLogger, objectMapper);
    }

    @AfterEach
    void tearDown() {
        handler.shutdown();
        TenantContext.clear();
    }

    // ---- TC-MTG-001 핸드셰이크 검사 ----

    @Test
    @DisplayName("TC-MTG-001 테넌트가 정해지지 않은 요청은 401 unauthorized")
    void rejectsWithoutTenant() throws Exception {
        TenantContext.clear();
        Handshake h = handshake("m1");
        assertThat(h.accepted).isFalse();
        assertThat(h.response.getStatus()).isEqualTo(401);
        assertThat(h.response.getContentAsString()).contains("unauthorized");
    }

    @Test
    @DisplayName("TC-MTG-001 회의 번호가 65자이거나 빈칸이 있으면 400 meeting_invalid:meeting_id")
    void rejectsBadMeetingId() throws Exception {
        for (String id : List.of("a".repeat(65), "a%20b", "a.b")) {
            Handshake h = handshake(id);
            assertThat(h.accepted).as(id).isFalse();
            assertThat(h.response.getStatus()).as(id).isEqualTo(400);
            assertThat(h.response.getContentAsString()).contains("meeting_invalid:meeting_id");
        }
        assertThat(handshake("a".repeat(64)).accepted).isTrue();
        assertThat(handshake("mtg_2026-12-15").accepted).isTrue();
    }

    @Test
    @DisplayName("TC-MTG-001 meeting.stream.enabled 가 false 면 409 meeting_disabled")
    void rejectsWhenDisabled() throws Exception {
        settingValues.put(MeetingSettings.ENABLED, "false");
        Handshake h = handshake("m1");
        assertThat(h.accepted).isFalse();
        assertThat(h.response.getStatus()).isEqualTo(409);
        assertThat(h.response.getContentAsString()).contains("meeting_disabled");
    }

    @Test
    @DisplayName("TC-MTG-001 사용 중인 stt_local 이 없으면 503 meeting_stt_unavailable 이고 받아쓰기 서버에 잇지 않는다")
    void rejectsWithoutStt() throws Exception {
        when(sttConnections.findActive()).thenReturn(Optional.empty());
        Handshake h = handshake("m1");
        assertThat(h.accepted).isFalse();
        assertThat(h.response.getStatus()).isEqualTo(503);
        assertThat(h.response.getContentAsString()).contains("meeting_stt_unavailable");
        assertThat(stt.opens).isZero();
    }

    @Test
    @DisplayName("TC-MTG-008 지문이 있는데 base_url 이 http 면 설정 오류로 503 이고 잇지 않는다")
    void rejectsFingerprintOnPlainUrl() throws Exception {
        sttConnection.getConfig().put("tls_cert_sha256", "a".repeat(64));
        Handshake h = handshake("m1");
        assertThat(h.accepted).isFalse();
        assertThat(h.response.getStatus()).isEqualTo(503);
        assertThat(stt.opens).isZero();
    }

    // ---- TC-MTG-002 start 검사 ----

    @Test
    @DisplayName("TC-MTG-002 start 없이 소리가 오면 4400")
    void audioBeforeStart() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new BinaryMessage(new byte[]{1, 2}));
        assertThat(ws.closed.get().getCode()).isEqualTo(4400);
        assertThat(ws.closed.get().getReason()).isEqualTo("start_invalid");
        assertThat(stt.opens).isZero();
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-002 첫 글의 type 이 start 가 아니면 4400")
    void otherTextBeforeStart() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage("{\"type\":\"hello\"}"));
        assertThat(ws.closed.get().getCode()).isEqualTo(4400);
        Ws ws2 = connect("t1", "m2");
        handler.handleMessage(ws2.session, new TextMessage("not json"));
        assertThat(ws2.closed.get().getCode()).isEqualTo(4400);
    }

    @Test
    @DisplayName("TC-MTG-002 받아쓰기 서버가 알린 ignored_voices 를 그대로 넘기고 회의는 열린 채다")
    void ignoredVoicesPassThrough() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(1)));
        String ready = "{\"type\":\"ready\",\"resumed\":false,\"ignored_voices\":[\"emp-old\"]}";
        stt.listener.onText(ready);
        assertThat(ws.texts()).containsExactly(ready);
        assertThat(ws.closed.get()).isNull();
    }

    @Test
    @DisplayName("TC-MTG-002 받아쓰기 서버가 start 를 4400 으로 거절하면 같은 번호로 닫는다")
    void upstreamStartRejected() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        stt.listener.onClosed(4400, "start_invalid");
        assertThat(ws.closed.get().getCode()).isEqualTo(4400);
        assertThat(registry.openCount()).isZero();
    }

    // ---- TC-MTG-003 상한과 같은 회의 ----

    @Test
    @DisplayName("TC-MTG-003 같은 회사 같은 회의는 4409, 다른 회사 같은 회의 번호는 열리고, 상한을 넘으면 4429")
    void limits() throws Exception {
        settingValues.put(MeetingSettings.MAX_CONCURRENT, "2");
        Ws first = connect("t1", "m1");
        assertThat(first.closed.get()).isNull();

        Ws same = connect("t1", "m1");
        assertThat(same.closed.get().getCode()).isEqualTo(4409);
        assertThat(same.closed.get().getReason()).isEqualTo("meeting_busy");

        Ws otherTenant = connect("t2", "m1");
        assertThat(otherTenant.closed.get()).isNull();

        Ws third = connect("t1", "m3");
        assertThat(third.closed.get().getCode()).isEqualTo(4429);
        assertThat(third.closed.get().getReason()).isEqualTo("meeting_limit");
        assertThat(registry.openCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("TC-MTG-003 받아쓰기 서버에 같은 회의가 열려 있다며 4409 로 닫으면 그대로 넘긴다")
    void upstreamBusy() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        stt.listener.onClosed(4409, "busy");
        assertThat(ws.closed.get().getCode()).isEqualTo(4409);
    }

    // ---- TC-MTG-004 중계 ----

    @Test
    @DisplayName("TC-MTG-004 start 에 회사 회의 키와 설정 기준값을 넣고, 소리와 end 를 차례대로, 받아쓰기 서버 글은 그대로 넘긴다")
    void relays() throws Exception {
        settingValues.put(MeetingSettings.SAME_THRESHOLD, "0.6");
        Ws ws = connect("t1", "m1");
        // 소비앱이 회의 키나 기준값을 실어 보내도 서버 설정이 이긴다.
        handler.handleMessage(ws.session, new TextMessage(
                "{\"type\":\"start\",\"language\":\"ko\",\"offset_ms\":60000,\"meeting_key\":\"t2:m9\",\"same_threshold\":0.1,\"voices\":[]}"));
        byte[][] chunks = {{1, 2, 3}, {4, 5}, {6}};
        for (byte[] c : chunks) handler.handleMessage(ws.session, new BinaryMessage(c));
        handler.handleMessage(ws.session, new BinaryMessage(new byte[0]));
        handler.handleMessage(ws.session, new TextMessage("{\"type\":\"end\"}"));

        assertThat(stt.baseUrl).isEqualTo("http://127.0.0.1:9100/");
        assertThat(stt.apiKey).isEqualTo("k-stt");
        assertThat(stt.certSha256).isNull();
        JsonNode upStart = objectMapper.readTree(stt.stream.texts.get(0));
        assertThat(upStart.path("meeting_key").asText()).isEqualTo("t1:m1");
        assertThat(upStart.path("offset_ms").asInt()).isEqualTo(60000);
        assertThat(upStart.path("same_threshold").asDouble()).isEqualTo(0.6);
        assertThat(upStart.path("person_threshold").asDouble()).isEqualTo(0.5);
        assertThat(upStart.path("min_segment_ms").asInt()).isEqualTo(1000);
        assertThat(upStart.path("resume_seconds").asInt()).isEqualTo(300);
        assertThat(stt.stream.audio).containsExactly(chunks);
        assertThat(stt.stream.texts).hasSize(2);
        assertThat(stt.stream.texts.get(1)).isEqualTo("{\"type\":\"end\"}");

        List<String> fromStt = List.of(
                "{\"type\":\"ready\",\"resumed\":false,\"ignored_voices\":[]}",
                "{\"type\":\"segment\",\"seq\":1,\"start_ms\":60100,\"end_ms\":62000,\"text\":\"a\",\"speaker\":\"S1\",\"person_id\":null}",
                "{\"type\":\"buffer\",\"text\":\"b\"}",
                "{\"type\":\"segment\",\"seq\":2,\"start_ms\":62500,\"end_ms\":64000,\"text\":\"b\",\"speaker\":\"S2\",\"person_id\":null}",
                "{\"type\":\"final\"}");
        fromStt.forEach(stt.listener::onText);
        assertThat(ws.texts()).containsExactlyElementsOf(fromStt);
        assertThat(ws.closed.get().getCode()).isEqualTo(1000);
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-004 받아쓰기 서버가 붙기 전에 온 소리와 end 도 start 뒤에 받은 차례대로 간다")
    void keepsOrderWhileConnecting() throws Exception {
        CompletableFuture<SttStreamClient.Stream> pending = new CompletableFuture<>();
        stt.pending = pending;
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        for (int i = 0; i < 20; i++) handler.handleMessage(ws.session, new BinaryMessage(new byte[]{(byte) i}));
        handler.handleMessage(ws.session, new TextMessage("{\"type\":\"end\"}"));
        assertThat(stt.stream.texts).isEmpty();

        pending.complete(stt.stream);
        assertThat(objectMapper.readTree(stt.stream.texts.get(0)).path("type").asText()).isEqualTo("start");
        assertThat(stt.stream.texts.get(1)).isEqualTo("{\"type\":\"end\"}");
        assertThat(stt.stream.audio).hasSize(20);
        for (int i = 0; i < 20; i++) assertThat(stt.stream.audio.get(i)[0]).isEqualTo((byte) i);
    }

    // ---- TC-MTG-005 시간 초과와 끊김 ----

    @Test
    @DisplayName("TC-MTG-005 최대 길이를 넘으면 4408 로 닫고 자리를 돌려준다")
    void tooLong() throws Exception {
        settingValues.put(MeetingSettings.MAX_SECONDS, "1");
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        stt.listener.onText("{\"type\":\"ready\",\"resumed\":false,\"ignored_voices\":[]}");
        waitFor(() -> ws.closed.get() != null, 3000);
        assertThat(ws.closed.get().getCode()).isEqualTo(4408);
        assertThat(ws.closed.get().getReason()).isEqualTo("meeting_too_long");
        assertThat(registry.openCount()).isZero();
        assertThat(stt.stream.closed).isTrue();
    }

    @Test
    @DisplayName("TC-MTG-005 받아쓰기 서버가 끊기면 1011 이고 자리를 돌려준다")
    void upstreamDropped() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        stt.listener.onClosed(1006, "");
        assertThat(ws.closed.get().getCode()).isEqualTo(1011);
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-005 받아쓰기 서버에 잇지 못하면 1011")
    void connectFailed() throws Exception {
        stt.fail = true;
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        assertThat(ws.closed.get().getCode()).isEqualTo(1011);
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-005 end 뒤 마지막 글이 오지 않으면 1011 이고 자리를 돌려준다")
    void finalTimeout() throws Exception {
        settingValues.put(MeetingSettings.FINAL_TIMEOUT, "1");
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        stt.listener.onText("{\"type\":\"ready\",\"resumed\":false,\"ignored_voices\":[]}");
        handler.handleMessage(ws.session, new TextMessage("{\"type\":\"end\"}"));
        waitFor(() -> ws.closed.get() != null, 3000);
        assertThat(ws.closed.get().getCode()).isEqualTo(1011);
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-005 받아쓰기 서버가 준비 시간 안에 ready 를 보내지 않으면 1011")
    void readyTimeout() throws Exception {
        settingValues.put(MeetingSettings.CONNECT_TIMEOUT, "1");
        stt.pending = new CompletableFuture<>();
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        waitFor(() -> ws.closed.get() != null, 3000);
        assertThat(ws.closed.get().getCode()).isEqualTo(1011);
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-005 소리가 없어도 pong 이 오면 열어 두고, pong 과 글과 소리가 모두 끊기면 1001 로 닫는다")
    void idle() throws Exception {
        settingValues.put(MeetingSettings.PING_SECONDS, "1");
        settingValues.put(MeetingSettings.IDLE_TIMEOUT, "2");
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        long until = System.currentTimeMillis() + 3500;
        while (System.currentTimeMillis() < until) {
            handler.handleMessage(ws.session, new PongMessage());
            Thread.sleep(300);
        }
        assertThat(ws.closed.get()).isNull();
        assertThat(ws.pings()).isGreaterThanOrEqualTo(2);

        waitFor(() -> ws.closed.get() != null, 5000);
        assertThat(ws.closed.get().getCode()).isEqualTo(1001);
        assertThat(ws.closed.get().getReason()).isEqualTo("idle");
        assertThat(registry.openCount()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-005 소비앱이 end 없이 끊으면 받아쓰기 서버에도 end 를 보내지 않고 닫아 다시 잇기를 남긴다")
    void clientDropKeepsResume() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(0)));
        handler.afterConnectionClosed(ws.session, CloseStatus.GOING_AWAY);
        assertThat(stt.stream.closed).isTrue();
        assertThat(stt.stream.texts).hasSize(1);
        assertThat(registry.openCount()).isZero();
    }

    // ---- TC-MTG-006 감사 기록 ----

    @Test
    @DisplayName("TC-MTG-006 MEETING_STREAM 에 회의 번호, 이은 시간, 소리 바이트, 목소리 수, 끝난 이유만 남긴다")
    @SuppressWarnings("unchecked")
    void audits() throws Exception {
        Ws ws = connect("t1", "m1");
        handler.handleMessage(ws.session, new TextMessage(start(2)));
        handler.handleMessage(ws.session, new BinaryMessage(new byte[100]));
        handler.handleMessage(ws.session, new BinaryMessage(new byte[50]));
        stt.listener.onText("{\"type\":\"segment\",\"seq\":1,\"start_ms\":0,\"end_ms\":900,\"text\":\"secret words\",\"speaker\":\"S1\",\"person_id\":\"emp-1\"}");
        stt.listener.onText("{\"type\":\"final\"}");
        handler.afterConnectionClosed(ws.session, ws.closed.get());

        ArgumentCaptor<Map<String, Object>> detail = ArgumentCaptor.forClass(Map.class);
        verify(auditLogger).log(eq("MEETING_STREAM"), eq("meeting_stream"), isNull(), eq("m1"), detail.capture(), isNull());
        assertThat(detail.getValue()).containsOnlyKeys("meeting_id", "duration_ms", "audio_bytes", "voices", "end_reason");
        assertThat(detail.getValue()).containsEntry("meeting_id", "m1").containsEntry("audio_bytes", 150L)
                .containsEntry("voices", 2).containsEntry("end_reason", "final");
        assertThat(String.valueOf(detail.getValue())).doesNotContain("secret").doesNotContain("AAAA");
    }

    // ---- 도우미 ----

    private String start(int voices) {
        StringBuilder sb = new StringBuilder("{\"type\":\"start\",\"language\":\"ko\",\"offset_ms\":0,\"voices\":[");
        for (int i = 0; i < voices; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"person_id\":\"emp-").append(i).append("\",\"method\":\"ecapa-voxceleb-192-v1\",\"embedding\":\"AAAA\"}");
        }
        return sb.append("]}").toString();
    }

    private record Handshake(boolean accepted, MockHttpServletResponse response, Map<String, Object> attributes) {
    }

    private Handshake handshake(String meetingId) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/speech/meetings/" + meetingId + "/stream");
        MockHttpServletResponse res = new MockHttpServletResponse();
        Map<String, Object> attrs = new ConcurrentHashMap<>();
        boolean accepted = interceptor.beforeHandshake(new ServletServerHttpRequest(req),
                new ServletServerHttpResponse(res), handler, attrs);
        return new Handshake(accepted, res, attrs);
    }

    private Ws connect(String tenantId, String meetingId) throws Exception {
        String previous = TenantContext.getTenantId();
        TenantContext.setTenantId(tenantId);
        try {
            Handshake h = handshake(meetingId);
            assertThat(h.accepted).isTrue();
            Ws ws = new Ws();
            ws.attributes.putAll(h.attributes);
            handler.afterConnectionEstablished(ws.session);
            return ws;
        } finally {
            TenantContext.setTenantId(previous);
        }
    }

    private static void waitFor(BooleanSupplier condition, long timeoutMs) throws InterruptedException {
        long until = System.currentTimeMillis() + timeoutMs;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < until) Thread.sleep(50);
    }

    /** 소비앱 쪽 웹소켓 하나. 보낸 글과 ping 수, 닫은 번호를 모은다. */
    static final class Ws {
        final Map<String, Object> attributes = new ConcurrentHashMap<>();
        final List<WebSocketMessage<?>> sent = Collections.synchronizedList(new ArrayList<>());
        final AtomicReference<CloseStatus> closed = new AtomicReference<>();
        final WebSocketSession session = mock(WebSocketSession.class);

        Ws() throws IOException {
            when(session.getAttributes()).thenReturn(attributes);
            when(session.getId()).thenReturn("ws-" + System.nanoTime());
            when(session.isOpen()).thenAnswer(inv -> closed.get() == null);
            doAnswer(inv -> {
                sent.add(inv.getArgument(0));
                return null;
            }).when(session).sendMessage(any());
            doAnswer(inv -> {
                closed.compareAndSet(null, inv.getArgument(0));
                return null;
            }).when(session).close(any(CloseStatus.class));
        }

        List<String> texts() {
            synchronized (sent) {
                return sent.stream().filter(m -> m instanceof TextMessage).map(m -> ((TextMessage) m).getPayload()).toList();
            }
        }

        long pings() {
            synchronized (sent) {
                return sent.stream().filter(m -> m instanceof org.springframework.web.socket.PingMessage).count();
            }
        }
    }

    static final class FakeStt implements SttStreamClient {
        volatile boolean fail;
        volatile CompletableFuture<Stream> pending;
        volatile int opens;
        volatile String baseUrl;
        volatile String apiKey;
        volatile String certSha256;
        volatile Duration connectTimeout;
        volatile Listener listener;
        final FakeStream stream = new FakeStream();

        @Override
        public CompletableFuture<Stream> open(String baseUrl, String apiKey, String certSha256, String sessionId,
                                              Duration connectTimeout, Listener listener) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CompletableFuture<Stream> openMeeting(String baseUrl, String apiKey, String certSha256,
                                                     Duration connectTimeout, Listener listener) {
            opens++;
            this.baseUrl = baseUrl;
            this.apiKey = apiKey;
            this.certSha256 = certSha256;
            this.connectTimeout = connectTimeout;
            this.listener = listener;
            if (pending != null) return pending;
            return fail ? CompletableFuture.failedFuture(new IOException("connection refused"))
                    : CompletableFuture.completedFuture(stream);
        }
    }

    static final class FakeStream implements SttStreamClient.Stream {
        final List<byte[]> audio = Collections.synchronizedList(new ArrayList<>());
        final List<String> texts = Collections.synchronizedList(new ArrayList<>());
        volatile boolean closed;

        @Override
        public void sendAudio(byte[] chunk) {
            audio.add(chunk.clone());
        }

        @Override
        public void sendText(String json) {
            texts.add(json);
        }

        @Override
        public void sendEnd() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
