package com.platform.speech.meeting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.api.ApiResponse;
import com.platform.api.SpeakerEmbeddingController;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.ConnectionEntity;
import com.platform.policy.AuditLogger;
import com.platform.speech.MacServerTls;
import com.platform.speech.SttLocalConnections;
import com.platform.speech.TestMacCert;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-247: 목소리 특징값 창구(TC-MTG-007)와 맥 구간 암호화(TC-MTG-008). 받아쓰기 서버 자리에 실제 HTTP, HTTPS 서버를 띄운다.
 */
class SpeakerEmbeddingServiceTest {

    private static final String OK_BODY =
            "{\"method\":\"ecapa-voxceleb-192-v1\",\"dimensions\":192,\"embedding\":\"AAAA\",\"speech_seconds\":11.8}";

    @TempDir
    Path certDir;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PlatformSettingsService platformSettings = mock(PlatformSettingsService.class);
    private final SttLocalConnections sttConnections = mock(SttLocalConnections.class);
    private final AuditLogger auditLogger = mock(AuditLogger.class);
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> lastApiKey = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String body = OK_BODY;
    private HttpServer server;
    private SpeakerEmbeddingService service;

    @BeforeEach
    void setUp() {
        when(platformSettings.getString(anyString(), any())).thenAnswer(inv -> inv.getArgument(1));
        when(platformSettings.getInt(anyString(), anyInt())).thenAnswer(inv -> inv.getArgument(1));
        when(platformSettings.getLong(anyString(), anyLong())).thenAnswer(inv -> inv.getArgument(1));
        when(platformSettings.getDouble(anyString(), anyDouble())).thenAnswer(inv -> inv.getArgument(1));
        service = new SpeakerEmbeddingService(sttConnections, new MacServerTls(), new MeetingSettings(platformSettings),
                auditLogger, objectMapper);
    }

    @AfterEach
    void tearDown() {
        if (server != null) server.stop(0);
    }

    @Test
    @DisplayName("TC-MTG-007 녹음을 머리값 키와 함께 넘기고 method, dimensions, embedding, speech_seconds 를 돌려준다")
    void creates() throws Exception {
        String base = startHttp();
        useConnection(base, null);

        Map<String, Object> out = service.create(new byte[]{1, 2, 3}, "voice.webm", "audio/webm", "u1");

        assertThat(out).containsOnlyKeys("method", "dimensions", "embedding", "speech_seconds");
        assertThat(out).containsEntry("method", "ecapa-voxceleb-192-v1").containsEntry("dimensions", 192);
        assertThat(lastApiKey.get()).isEqualTo("k-stt");
        assertThat(lastBody.get()).contains("name=\"min_speech_seconds\"\r\n\r\n8.0")
                .contains("name=\"same_threshold\"\r\n\r\n0.6")
                .contains("filename=\"voice.webm\"");
    }

    @Test
    @DisplayName("TC-MTG-007 25MB 를 넘으면 413 이고 받아쓰기 서버를 부르지 않는다")
    void tooLarge() throws Exception {
        useConnection(startHttp(), null);
        assertRejected(() -> service.create(new byte[26 * 1024 * 1024], "v.webm", "audio/webm", "u1"),
                413, "voice_file_too_large:max_mb=25");
        assertThat(calls.get()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-007 받아쓰기 서버의 400 거절 코드는 그대로 넘긴다")
    void passesRejection() throws Exception {
        useConnection(startHttp(), null);
        status = 400;
        body = "{\"error\":\"voice_multiple_speakers\"}";
        assertRejected(() -> service.create(new byte[]{1}, "v.webm", "audio/webm", "u1"), 400, "voice_multiple_speakers");
        body = "{\"error\":\"voice_too_short:min_seconds=8\"}";
        assertRejected(() -> service.create(new byte[]{1}, "v.webm", "audio/webm", "u1"), 400, "voice_too_short:min_seconds=8");
    }

    @Test
    @DisplayName("TC-MTG-007 사용 중인 stt_local 이 없거나 받아쓰기 서버가 503 이면 503 voice_engine_unavailable")
    void unavailable() throws Exception {
        when(sttConnections.findActive()).thenReturn(Optional.empty());
        assertRejected(() -> service.create(new byte[]{1}, "v.webm", "audio/webm", "u1"), 503, "voice_engine_unavailable");

        useConnection(startHttp(), null);
        status = 503;
        body = "{\"error\":\"voice_engine_unavailable\"}";
        assertRejected(() -> service.create(new byte[]{1}, "v.webm", "audio/webm", "u1"), 503, "voice_engine_unavailable");
    }

    @Test
    @DisplayName("TC-MTG-007 감사 기록에는 파일 크기와 결과 코드만 남고 녹음과 특징값은 없다")
    @SuppressWarnings("unchecked")
    void audits() throws Exception {
        useConnection(startHttp(), null);
        service.create(new byte[]{1, 2, 3}, "v.webm", "audio/webm", "u1");

        ArgumentCaptor<Map<String, Object>> detail = ArgumentCaptor.forClass(Map.class);
        verify(auditLogger).log(eq("SPEAKER_EMBEDDING"), eq("speaker_embedding"), eq("u1"), isNull(), detail.capture(), isNull());
        assertThat(detail.getValue()).containsOnlyKeys("file_bytes", "result");
        assertThat(detail.getValue()).containsEntry("file_bytes", 3L).containsEntry("result", "ok");
    }

    @Test
    @DisplayName("TC-MTG-007 창구는 거절을 상태와 오류 코드로 돌려준다")
    void controllerMapsRejection() throws Exception {
        when(sttConnections.findActive()).thenReturn(Optional.empty());
        SpeakerEmbeddingController controller = new SpeakerEmbeddingController(service);

        ResponseEntity<ApiResponse<Map<String, Object>>> res =
                controller.create(new MockMultipartFile("file", "v.webm", "audio/webm", new byte[]{1}));

        assertThat(res.getStatusCode().value()).isEqualTo(503);
        assertThat(res.getBody().error()).isEqualTo("voice_engine_unavailable");
    }

    @Test
    @DisplayName("TC-MTG-008 맞는 지문이면 https 받아쓰기 서버를 부른다")
    void pinnedHttps() throws Exception {
        TestMacCert cert = TestMacCert.create(certDir);
        useConnection(startHttps(cert), cert.sha256);

        assertThat(service.create(new byte[]{1}, "v.webm", "audio/webm", "u1")).containsKey("embedding");
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("TC-MTG-008 다른 지문이면 붙지 않고 503 voice_engine_unavailable")
    void otherFingerprint() throws Exception {
        TestMacCert cert = TestMacCert.create(certDir);
        useConnection(startHttps(cert), "f".repeat(64));

        assertRejected(() -> service.create(new byte[]{1}, "v.webm", "audio/webm", "u1"), 503, "voice_engine_unavailable");
        assertThat(calls.get()).isZero();
    }

    @Test
    @DisplayName("TC-MTG-008 지문이 있는데 base_url 이 http 면 설정 오류로 부르지 않는다")
    void fingerprintOnHttp() throws Exception {
        useConnection(startHttp(), "a".repeat(64));

        assertRejected(() -> service.create(new byte[]{1}, "v.webm", "audio/webm", "u1"), 503, "voice_engine_unavailable");
        assertThat(calls.get()).isZero();
    }

    private void useConnection(String baseUrl, String fingerprint) {
        ConnectionEntity c = new ConnectionEntity();
        c.setId("stt-1");
        c.setType("stt_local");
        c.setStatus("connected");
        Map<String, Object> cfg = new HashMap<>(Map.of("base_url", baseUrl, "api_key", "k-stt"));
        if (fingerprint != null) cfg.put(MacServerTls.CONFIG_KEY, fingerprint);
        c.setConfig(cfg);
        when(sttConnections.findActive()).thenReturn(Optional.of(c));
    }

    private String startHttp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serve();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private String startHttps(TestMacCert cert) throws Exception {
        HttpsServer https = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        https.setHttpsConfigurator(new HttpsConfigurator(cert.serverContext));
        server = https;
        serve();
        return "https://127.0.0.1:" + server.getAddress().getPort();
    }

    private void serve() {
        server.createContext("/speaker-embedding", exchange -> {
            calls.incrementAndGet();
            lastApiKey.set(exchange.getRequestHeaders().getFirst("X-Api-Key"));
            try (InputStream in = exchange.getRequestBody()) {
                lastBody.set(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(out);
            }
        });
        server.start();
    }

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(SpeakerEmbeddingService.EmbeddingException.class)
                .satisfies(e -> {
                    assertThat(((SpeakerEmbeddingService.EmbeddingException) e).status()).isEqualTo(status);
                    assertThat(((SpeakerEmbeddingService.EmbeddingException) e).code()).isEqualTo(code);
                });
    }
}
