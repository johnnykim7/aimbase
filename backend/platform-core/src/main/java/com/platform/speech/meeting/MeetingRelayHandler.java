package com.platform.speech.meeting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.platform.policy.AuditLogger;
import com.platform.speech.voice.SttStreamClient;
import com.platform.tenant.TenantContext;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * CR-247: 회의 듣기 중계(PRD-701, PRD-702). 소비앱 웹소켓 하나와 맥 받아쓰기 서버 {@code /meeting} 웹소켓 하나를
 * 한 연결 동안 잇는다. 소리, 받아쓴 글, 목소리 특징값은 저장하지 않는다(BIZ-364). 말한 사람 정보는 받아쓰기 서버가
 * 회의 키로 들고 있어, 이 연결이 끊겨도 다시 잇기 시간 안에 같은 회의로 열면 이어진다(BIZ-363).
 */
@Component
public class MeetingRelayHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MeetingRelayHandler.class);

    static final int CLOSE_START_INVALID = 4400;
    static final int CLOSE_BUSY = 4409;
    static final int CLOSE_FULL = 4429;
    static final int CLOSE_TOO_LONG = 4408;
    static final int CLOSE_UPSTREAM = 1011;
    static final int CLOSE_IDLE = 1001;
    static final String AUDIT_ACTION = "MEETING_STREAM";

    /** start 글은 등록 목소리 100개(하나에 base64 약 1KB)까지 실을 수 있다. 웹소켓 서버 기본값은 8KB 다. */
    private static final int TEXT_LIMIT_BYTES = 512 * 1024;
    private static final int BINARY_LIMIT_BYTES = 512 * 1024;
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    /** 받아쓰기 서버가 붙기 전에 쌓아 두는 소리 상한. 준비 시간(30초) 동안의 회의 소리보다 넉넉하다. */
    private static final long PENDING_LIMIT_BYTES = 8L * 1024 * 1024;
    private static final String ATTR_RELAY = "meeting.relay";
    private static final String END_JSON = "{\"type\":\"end\"}";

    private final MeetingRegistry registry;
    private final MeetingSettings settings;
    private final SttStreamClient streamClient;
    private final AuditLogger auditLogger;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService timers = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "meeting-relay-timer");
        t.setDaemon(true);
        return t;
    });

    public MeetingRelayHandler(MeetingRegistry registry,
                               MeetingSettings settings,
                               SttStreamClient streamClient,
                               AuditLogger auditLogger,
                               ObjectMapper objectMapper) {
        this.registry = registry;
        this.settings = settings;
        this.streamClient = streamClient;
        this.auditLogger = auditLogger;
        this.objectMapper = objectMapper;
    }

    @PreDestroy
    void shutdown() {
        timers.shutdownNow();
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        MeetingHandshakeInterceptor.Target target =
                (MeetingHandshakeInterceptor.Target) session.getAttributes().get(MeetingHandshakeInterceptor.ATTR_TARGET);
        if (target == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        String key = MeetingRegistry.key(target.tenantId(), target.meetingId());
        MeetingRegistry.Open open = registry.tryOpen(key, settings.maxConcurrent());
        if (open != MeetingRegistry.Open.OK) {
            int code = open == MeetingRegistry.Open.BUSY ? CLOSE_BUSY : CLOSE_FULL;
            session.close(new CloseStatus(code, closeText(code)));
            return;
        }
        session.setTextMessageSizeLimit(TEXT_LIMIT_BYTES);
        session.setBinaryMessageSizeLimit(BINARY_LIMIT_BYTES);
        Relay relay = new Relay(session, target, key);
        session.getAttributes().put(ATTR_RELAY, relay);
        relay.begin();
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Relay relay = relay(session);
        if (relay == null) return;
        relay.touch();
        relay.clientText(message.getPayload());
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        Relay relay = relay(session);
        if (relay == null) return;
        relay.touch();
        ByteBuffer payload = message.getPayload();
        byte[] chunk = new byte[payload.remaining()];
        payload.get(chunk);
        relay.clientAudio(chunk);
    }

    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
        Relay relay = relay(session);
        if (relay != null) relay.touch();
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Relay relay = relay(session);
        if (relay != null) relay.finish(CLOSE_UPSTREAM, "client_error");
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Relay relay = relay(session);
        if (relay == null) return;
        relay.finish(status.getCode(), "client_closed");
        relay.audit();
    }

    private static Relay relay(WebSocketSession session) {
        return (Relay) session.getAttributes().get(ATTR_RELAY);
    }

    /** 닫을 때 함께 보내는 까닭. 소비앱과 맞춘 오류 이름이다(T3-2). */
    static String closeText(int code) {
        return switch (code) {
            case CLOSE_START_INVALID -> "start_invalid";
            case CLOSE_BUSY -> "meeting_busy";
            case CLOSE_FULL -> "meeting_limit";
            case CLOSE_TOO_LONG -> "meeting_too_long";
            case CLOSE_UPSTREAM -> "upstream";
            case CLOSE_IDLE -> "idle";
            default -> "";
        };
    }

    private <T> T inTenant(String tenantId, Supplier<T> work) {
        String previous = TenantContext.getTenantId();
        TenantContext.setTenantId(tenantId);
        try {
            return work.get();
        } finally {
            if (previous == null) TenantContext.clear();
            else TenantContext.setTenantId(previous);
        }
    }

    /**
     * 한 회의 연결의 중계. 소비앱 쪽 보내기는 여러 스레드(받아쓰기 서버 콜백, 시간 재기)에서 오므로 동시 보내기 장식으로 감싼다.
     * 받아쓰기 서버가 붙기 전에 온 소리와 end 는 받은 차례대로 쌓았다가 start 뒤에 보낸다.
     */
    final class Relay implements SttStreamClient.Listener {
        private final WebSocketSession out;
        private final MeetingHandshakeInterceptor.Target target;
        private final String key;
        private final long openedNanos = System.nanoTime();
        private final long idleNanos = settings.idleTimeout().toNanos();
        private final AtomicLong audioBytes = new AtomicLong();
        private final AtomicBoolean finished = new AtomicBoolean();
        private final AtomicBoolean audited = new AtomicBoolean();
        private final Object upstreamLock = new Object();
        private final List<Consumer<SttStreamClient.Stream>> pending = new ArrayList<>();
        private SttStreamClient.Stream upstream;
        private long pendingBytes;
        private volatile long lastSeenNanos = System.nanoTime();
        private volatile boolean started;
        private volatile boolean ended;
        private volatile int voices;
        private volatile String endReason;
        private volatile ScheduledFuture<?> pingTask;
        private volatile ScheduledFuture<?> readyTimer;
        private volatile ScheduledFuture<?> lengthTimer;
        private volatile ScheduledFuture<?> finalTimer;

        Relay(WebSocketSession session, MeetingHandshakeInterceptor.Target target, String key) {
            this.out = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BINARY_LIMIT_BYTES);
            this.target = target;
            this.key = key;
        }

        /** 소리가 없다는 까닭으로는 닫지 않는다. ping 에 답도 없고 글과 소리도 없을 때만 끊긴 것으로 본다. */
        void begin() {
            long every = settings.pingInterval().toMillis();
            pingTask = timers.scheduleAtFixedRate(this::heartbeat, every, every, TimeUnit.MILLISECONDS);
        }

        void touch() {
            lastSeenNanos = System.nanoTime();
        }

        private void heartbeat() {
            if (finished.get()) return;
            if (System.nanoTime() - lastSeenNanos >= idleNanos) {
                finish(CLOSE_IDLE, "idle");
                return;
            }
            try {
                out.sendMessage(new PingMessage());
            } catch (Exception e) {
                log.debug("[CR-247] 소비앱으로 ping 을 보내지 못했습니다: {}", e.getMessage());
                finish(CLOSE_UPSTREAM, "client_send_failed");
            }
        }

        void clientText(String payload) {
            if (finished.get()) return;
            JsonNode node;
            try {
                node = objectMapper.readTree(payload);
            } catch (Exception e) {
                node = null;
            }
            String type = node != null && node.isObject() ? node.path("type").asText("") : "";
            if (!started) {
                if (!"start".equals(type)) {
                    finish(CLOSE_START_INVALID, "start_invalid");
                    return;
                }
                started = true;
                openUpstream((ObjectNode) node);
            } else if ("end".equals(type)) {
                end();
            }
        }

        void clientAudio(byte[] chunk) {
            if (finished.get()) return;
            if (!started) {
                finish(CLOSE_START_INVALID, "start_invalid");
                return;
            }
            // end 뒤 소리는 받아쓰지 않는다. 마지막 글이 오면 닫힌다.
            if (ended || chunk.length == 0) return;
            audioBytes.addAndGet(chunk.length);
            toUpstream(s -> s.sendAudio(chunk), chunk.length);
        }

        private void openUpstream(ObjectNode start) {
            JsonNode list = start.path("voices");
            voices = list.isArray() ? list.size() : 0;
            // 회의 키에 회사를 넣어 다른 회사의 같은 회의 번호와 섞이지 않게 한다(BIZ-003). 기준값은 소비앱이 아니라 설정이 정한다.
            start.put("meeting_key", key);
            start.put("same_threshold", settings.sameThreshold());
            start.put("person_threshold", settings.personThreshold());
            start.put("min_segment_ms", settings.minSegmentMs());
            start.put("resume_seconds", settings.resumeSeconds());
            String startJson = start.toString();

            Duration wait = settings.connectTimeout();
            readyTimer = timers.schedule(() -> finish(CLOSE_UPSTREAM, "ready_timeout"), wait.toMillis(), TimeUnit.MILLISECONDS);
            try {
                streamClient.openMeeting(target.baseUrl(), target.apiKey(), target.certSha256(), wait, this)
                        .whenComplete((stream, error) -> {
                            if (error != null) {
                                log.warn("[CR-247] 받아쓰기 서버에 잇지 못했습니다: {}, {}", target, error.getMessage());
                                finish(CLOSE_UPSTREAM, "connect_failed");
                                return;
                            }
                            attach(stream, startJson);
                        });
            } catch (RuntimeException e) {
                log.warn("[CR-247] 받아쓰기 서버에 잇지 못했습니다: {}, {}", target, e.getMessage());
                finish(CLOSE_UPSTREAM, "connect_failed");
            }
        }

        private void attach(SttStreamClient.Stream stream, String startJson) {
            synchronized (upstreamLock) {
                if (finished.get()) {
                    stream.close();
                    return;
                }
                stream.sendText(startJson);
                pending.forEach(op -> op.accept(stream));
                pending.clear();
                pendingBytes = 0;
                upstream = stream;
            }
        }

        private void toUpstream(Consumer<SttStreamClient.Stream> op, long bytes) {
            boolean overflow = false;
            synchronized (upstreamLock) {
                if (upstream != null) {
                    op.accept(upstream);
                    return;
                }
                pendingBytes += bytes;
                if (pendingBytes > PENDING_LIMIT_BYTES) overflow = true;
                else pending.add(op);
            }
            if (overflow) finish(CLOSE_UPSTREAM, "upstream_slow");
        }

        private void end() {
            if (ended) return;
            ended = true;
            toUpstream(s -> s.sendText(END_JSON), 0);
            long wait = settings.finalTimeout().toMillis();
            finalTimer = timers.schedule(() -> finish(CLOSE_UPSTREAM, "final_timeout"), wait, TimeUnit.MILLISECONDS);
        }

        @Override
        public void onText(String json) {
            if (finished.get()) return;
            String type;
            try {
                type = objectMapper.readTree(json).path("type").asText("");
            } catch (Exception e) {
                log.debug("[CR-247] 받아쓰기 서버가 보낸 글을 읽지 못했습니다: {}", e.getMessage());
                return;
            }
            if ("ready".equals(type)) {
                cancel(readyTimer);
                // 받아쓰기 서버가 준비되기를 기다린 시간은 회의 길이에 넣지 않는다.
                long limit = settings.maxLength().toMillis();
                lengthTimer = timers.schedule(() -> finish(CLOSE_TOO_LONG, "too_long"), limit, TimeUnit.MILLISECONDS);
            }
            send(json);
            if ("final".equals(type)) finish(CloseStatus.NORMAL.getCode(), "final");
        }

        /** 받아쓰기 서버가 start 를 거절했거나 같은 회의가 거기 열려 있으면 그 번호를 그대로 넘긴다. */
        @Override
        public void onClosed(int code, String reason) {
            if (code == CLOSE_START_INVALID) finish(CLOSE_START_INVALID, "start_invalid");
            else if (code == CLOSE_BUSY) finish(CLOSE_BUSY, "meeting_busy");
            else finish(CLOSE_UPSTREAM, "upstream_closed");
        }

        @Override
        public void onError(Throwable error) {
            log.warn("[CR-247] 받아쓰기 서버 연결 오류: {}, {}", target, error.getMessage());
            finish(CLOSE_UPSTREAM, "upstream_error");
        }

        /**
         * 한 번만 돈다. 다음 연결이 바로 자리를 얻도록 소비앱을 닫기 전에 자리부터 푼다. 받아쓰기 서버에는 end 없이
         * 닫으므로 그쪽은 말한 사람 정보를 다시 잇기 시간 동안 둔다.
         */
        void finish(int code, String reason) {
            if (!finished.compareAndSet(false, true)) return;
            endReason = reason;
            registry.close(key);
            cancel(pingTask);
            cancel(readyTimer);
            cancel(lengthTimer);
            cancel(finalTimer);
            synchronized (upstreamLock) {
                pending.clear();
                if (upstream != null) upstream.close();
            }
            try {
                if (out.isOpen()) out.close(new CloseStatus(code, closeText(code)));
            } catch (Exception e) {
                log.debug("[CR-247] 소비앱 웹소켓을 닫지 못했습니다: {}", e.getMessage());
            }
        }

        /** 회의 번호와 양만 남긴다. 글과 특징값은 남기지 않는다(BIZ-364). */
        void audit() {
            if (!audited.compareAndSet(false, true)) return;
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("meeting_id", target.meetingId());
            detail.put("duration_ms", (System.nanoTime() - openedNanos) / 1_000_000L);
            detail.put("audio_bytes", audioBytes.get());
            detail.put("voices", voices);
            detail.put("end_reason", endReason);
            inTenant(target.tenantId(), () -> {
                auditLogger.log(AUDIT_ACTION, "meeting_stream", target.userId(), target.meetingId(), detail, null);
                return null;
            });
        }

        private void send(String json) {
            try {
                out.sendMessage(new TextMessage(json));
            } catch (Exception e) {
                log.debug("[CR-247] 소비앱으로 보내지 못했습니다: {}", e.getMessage());
                finish(CLOSE_UPSTREAM, "client_send_failed");
            }
        }

        private void cancel(ScheduledFuture<?> f) {
            if (f != null) f.cancel(false);
        }
    }
}
