package com.platform.speech;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.api.GlobalExceptionHandler;
import com.platform.api.SpeechController;
import com.platform.api.WidgetTtsController;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.ConnectionEntity;
import com.platform.policy.AuditLogger;
import com.platform.repository.ConnectionRepository;
import com.platform.repository.PronunciationRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-259: 소리를 만드는 대로 보내기(PRD-711, PRD-712, BIZ-385~387). 도중에 끊겼을 때 받는 쪽이 무엇을 보는지는
 * 서버가 연결을 어떻게 끝내는지에 달려 있어, 실제 Tomcat 을 띄우고 HTTP 로 부른다.
 */
class TtsStreamHttpTest {

    private static final String VOICES_JSON = "[{\"id\":\"ko-female-01\",\"name\":\"밝은 비서\","
            + "\"description\":\"20대 여성\",\"openai_voice\":\"nova\",\"default\":true}]";
    private static final String GENERAL = "/api/v1/speech/tts/stream";
    private static final byte[] PART_1 = "11112222".getBytes(StandardCharsets.UTF_8);
    private static final byte[] PART_2 = "33334444".getBytes(StandardCharsets.UTF_8);

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({ServletWebServerFactoryAutoConfiguration.class, DispatcherServletAutoConfiguration.class,
            WebMvcAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class, JacksonAutoConfiguration.class})
    static class WebOnly {}

    private interface Engine {
        void answer(HttpExchange exchange) throws Exception;
    }

    private final ConnectionRepository connectionRepository = mock(ConnectionRepository.class);
    private final PronunciationRepository pronunciationRepository = mock(PronunciationRepository.class);
    private final PlatformSettingsService settings = mock(PlatformSettingsService.class);
    private final WidgetRateLimiter rateLimiter = mock(WidgetRateLimiter.class);
    private final AuditLogger auditLogger = mock(AuditLogger.class);
    private final Map<String, String> settingValues = new HashMap<>();
    private final List<ConnectionEntity> connections = new CopyOnWriteArrayList<>();
    private final List<String> localBodies = new CopyOnWriteArrayList<>();
    private final List<String> openAiBodies = new CopyOnWriteArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();
    private final CountDownLatch release = new CountDownLatch(1);

    private volatile Engine localEngine;
    private volatile Engine openAiEngine;
    private HttpServer fakeLocal;
    private HttpServer fakeOpenAi;
    private ServletWebServerApplicationContext app;

    @BeforeEach
    void setUp() throws IOException {
        fakeLocal = engineServer("/synthesize/stream", localBodies, x -> localEngine.answer(x));
        fakeOpenAi = engineServer("/v1/audio/speech", openAiBodies, x -> openAiEngine.answer(x));
        localEngine = x -> sendParts(x, PART_1, PART_2);
        openAiEngine = x -> sendParts(x, PART_2);

        when(connectionRepository.findAll()).thenAnswer(inv -> List.copyOf(connections));
        when(settings.getString(anyString(), any()))
                .thenAnswer(inv -> settingValues.getOrDefault(inv.<String>getArgument(0), inv.getArgument(1)));
        when(settings.getDouble(anyString(), anyDouble())).thenAnswer(inv -> inv.getArgument(1));
        when(settings.getInt(anyString(), anyInt())).thenAnswer(inv -> settingValues.containsKey(inv.<String>getArgument(0))
                ? Integer.parseInt(settingValues.get(inv.<String>getArgument(0))) : inv.getArgument(1));
        when(settings.getLong(anyString(), anyLong())).thenAnswer(inv -> settingValues.containsKey(inv.<String>getArgument(0))
                ? Long.parseLong(settingValues.get(inv.<String>getArgument(0))) : inv.getArgument(1));
        when(rateLimiter.tryAcquire(anyString(), anyInt())).thenReturn(true);
        settingValues.put(TtsVoiceCatalog.KEY_VOICES, VOICES_JSON);
        connections.add(connection("tts-local", LocalTtsService.CONNECTION_TYPE, null,
                Map.of("apiKey", "k-local", "base_url", "http://127.0.0.1:" + fakeLocal.getAddress().getPort())));
        connections.add(connection("openai-1", "llm", "OpenAI", Map.of("apiKey", "k-openai")));

        TtsVoiceCatalog catalog = new TtsVoiceCatalog(settings);
        TtsServiceRouter router = new TtsServiceRouter(new LocalTtsService(connectionRepository, new MacServerTls()),
                new OpenAiTtsService(connectionRepository, new ObjectMapper(),
                        "http://127.0.0.1:" + fakeOpenAi.getAddress().getPort() + "/v1/audio/speech"), catalog, settings, new PronunciationService(pronunciationRepository));
        TtsStreamRelay relay = new TtsStreamRelay(settings);
        WidgetTtsService widget = new WidgetTtsService(router, relay, catalog, rateLimiter, settings, auditLogger);
        app = (ServletWebServerApplicationContext) new SpringApplicationBuilder(WebOnly.class)
                .initializers(c -> {
                    var beans = ((org.springframework.context.support.GenericApplicationContext) c);
                    beans.registerBean(SpeechController.class,
                            () -> new SpeechController(mock(SpeechService.class), router, catalog, relay));
                    beans.registerBean(WidgetTtsController.class, () -> new WidgetTtsController(widget));
                    beans.registerBean(GlobalExceptionHandler.class);
                })
                .properties("spring.config.name=cr259-none", "server.port=0", "spring.threads.virtual.enabled=true",
                        "spring.main.banner-mode=off")
                .run();
    }

    @AfterEach
    void tearDown() {
        release.countDown();
        app.close();
        fakeLocal.stop(0);
        fakeOpenAi.stop(0);
    }

    @Test
    @DisplayName("엔진이 다 만들기 전에 앞부분이 먼저 도착한다")
    void deliversBeforeEngineFinishes() throws Exception {
        localEngine = x -> {
            OutputStream out = begin(x);
            out.write(PART_1);
            out.flush();
            release.await(10, TimeUnit.SECONDS);
            out.write(PART_2);
            x.close();
        };

        HttpResponse<InputStream> res = general("안녕하세요", null);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.headers().firstValue("Content-Type")).hasValue(TtsStreamRelay.CONTENT_TYPE);
        assertThat(res.headers().firstValue(TtsStreamRelay.ENGINE_HEADER)).hasValue("local");
        assertThat(res.headers().firstValue("X-Accel-Buffering")).hasValue("no");
        assertThat(res.body().readNBytes(PART_1.length)).isEqualTo(PART_1);
        release.countDown();
        assertThat(res.body().readAllBytes()).isEqualTo(PART_2);
    }

    @ParameterizedTest(name = "맥 엔진 응답 {0}")
    @ValueSource(ints = {500, 404}) // 404: 새 주소가 없는 옛 맥 음성 서버
    @DisplayName("첫 소리 전에 맥 엔진이 실패하면 OpenAI 에 PCM 으로 다시 청한다")
    void fallsBackBeforeFirstAudio(int status) throws Exception {
        localEngine = x -> sendError(x, status);

        HttpResponse<InputStream> res = general("안녕하세요", null);

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.headers().firstValue(TtsStreamRelay.ENGINE_HEADER)).hasValue("openai");
        assertThat(res.body().readAllBytes()).isEqualTo(PART_2);
        JsonNode sent = new ObjectMapper().readTree(openAiBodies.get(0));
        assertThat(sent.get("response_format").asText()).isEqualTo("pcm");
        assertThat(sent.get("voice").asText()).isEqualTo("nova");
    }

    @Test
    @DisplayName("보내는 도중 엔진이 끊기면 정상 종료로 보이지 않고 OpenAI 로 바꾸지도 않는다")
    void breaksConnectionWhenEngineDiesMidway() throws Exception {
        localEngine = x -> {
            OutputStream out = begin(x);
            out.write(PART_1);
            out.flush();
            release.await(10, TimeUnit.SECONDS);
            throw new IllegalStateException("engine died");
        };

        HttpResponse<InputStream> res = general("안녕하세요", null);
        assertThat(res.body().readNBytes(PART_1.length)).isEqualTo(PART_1);
        release.countDown();

        assertThatThrownBy(() -> res.body().readAllBytes()).isInstanceOf(IOException.class);
        assertThat(openAiBodies).isEmpty();
    }

    @Test
    @DisplayName("보내는 도중 엔진이 멈추면 정한 시간 뒤 끊는다")
    void breaksConnectionWhenEngineStalls() throws Exception {
        settingValues.put(TtsStreamRelay.KEY_STALL_SECONDS, "1");
        localEngine = x -> {
            OutputStream out = begin(x);
            out.write(PART_1);
            out.flush();
            release.await(10, TimeUnit.SECONDS);
        };

        HttpResponse<InputStream> res = general("안녕하세요", null);
        assertThat(res.body().readNBytes(PART_1.length)).isEqualTo(PART_1);
        long from = System.nanoTime();

        assertThatThrownBy(() -> res.body().readAllBytes()).isInstanceOf(IOException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - from)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("받는 쪽이 끊으면 엔진 연결도 끊는다")
    void stopsEngineWhenListenerLeaves() throws Exception {
        CountDownLatch engineCut = new CountDownLatch(1);
        localEngine = x -> {
            OutputStream out = begin(x);
            try {
                for (int i = 0; i < 200; i++) {
                    out.write(new byte[19200]);
                    out.flush();
                    Thread.sleep(50);
                }
            } catch (IOException e) {
                engineCut.countDown();
            }
        };

        HttpResponse<InputStream> res = widget("안녕하세요");
        res.body().readNBytes(100);
        res.body().close();

        assertThat(engineCut.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(auditDetail()).containsEntry("completed", false);
    }

    @Test
    @DisplayName("위젯 읽기는 끝까지 보낸 뒤 첫 소리 시간과 엔진을 감사 로그에 남기고 글은 남기지 않는다")
    void auditsWidgetStream() throws Exception {
        HttpResponse<InputStream> res = widget("회의는 두 시입니다");

        assertThat(res.body().readAllBytes()).hasSize(PART_1.length + PART_2.length);
        Map<String, Object> detail = auditDetail();
        assertThat(detail).containsEntry("completed", true).containsEntry("engine", "local").containsKey("first_audio_ms");
        assertThat(detail.values()).noneMatch(v -> String.valueOf(v).contains("회의"));
    }

    @Test
    @DisplayName("소리가 나가기 전의 거절은 기존 API 와 같은 상태와 코드로 온다")
    void rejectsLikeExistingApis() throws Exception {
        assertThat(general("  ", null).statusCode()).isEqualTo(400);
        assertThat(general("안녕하세요", 9.0).statusCode()).isEqualTo(400);
        assertRejected(widget(" "), 400, "tts_invalid:text");
        assertThat(localBodies).isEmpty();

        settingValues.put(TtsServiceRouter.KEY_FALLBACK, "false");
        localEngine = x -> sendError(x, 500);
        assertThat(general("안녕하세요", null).statusCode()).isEqualTo(503);
        assertRejected(widget("안녕하세요"), 503, "tts_unavailable");

        settingValues.remove(TtsServiceRouter.KEY_FALLBACK);
        openAiEngine = x -> sendError(x, 429);
        HttpResponse<InputStream> upstream = general("안녕하세요", null);
        assertThat(upstream.statusCode()).isEqualTo(429);
        assertThat(new String(upstream.body().readAllBytes(), StandardCharsets.UTF_8)).contains("fail");
        assertRejected(widget("안녕하세요"), 502, "tts_upstream_error");
    }

    @Test
    @DisplayName("위젯은 맥 엔진의 첫 소리를 위젯 제한 시간만 기다린다")
    void widgetWaitsShortForFirstAudio() throws Exception {
        settingValues.put(WidgetTtsService.KEY_LOCAL_TIMEOUT, "1");
        localEngine = x -> release.await(10, TimeUnit.SECONDS);

        HttpResponse<InputStream> res = widget("안녕하세요");

        assertThat(res.headers().firstValue(TtsStreamRelay.ENGINE_HEADER)).hasValue("openai");
        assertThat(res.body().readAllBytes()).isEqualTo(PART_2);
    }

    private void assertRejected(HttpResponse<InputStream> res, int status, String code) throws IOException {
        assertThat(res.statusCode()).isEqualTo(status);
        assertThat(new String(res.body().readAllBytes(), StandardCharsets.UTF_8)).contains(code);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> auditDetail() {
        ArgumentCaptor<Map<String, Object>> detail = ArgumentCaptor.forClass(Map.class);
        verify(auditLogger, timeout(5000)).log(eq(WidgetTtsService.AUDIT_ACTION), anyString(), any(), any(), detail.capture(), any());
        return detail.getValue();
    }

    private HttpResponse<InputStream> general(String text, Double speed) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("text", text, "voice", "ko-female-01"));
        if (speed != null) body.put("speed", speed);
        return post(GENERAL, body);
    }

    private HttpResponse<InputStream> widget(String text) throws Exception {
        return post("/api/v1/chat/tts/stream", Map.of("session_id", "s1", "text", text));
    }

    private HttpResponse<InputStream> post(String path, Map<String, Object> body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + app.getWebServer().getPort() + path))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(new ObjectMapper().writeValueAsString(body)))
                .build(), HttpResponse.BodyHandlers.ofInputStream());
    }

    private static HttpServer engineServer(String path, List<String> bodies, Engine engine) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        s.createContext(path, x -> {
            bodies.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                engine.answer(x);
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                // 엔진 프로세스가 죽은 것처럼 본문을 끝맺지 않고 연결을 끊는다.
                throw new IOException(e);
            }
        });
        s.start();
        return s;
    }

    private static OutputStream begin(HttpExchange x) throws IOException {
        x.getResponseHeaders().add("Content-Type", TtsStreamRelay.CONTENT_TYPE);
        x.sendResponseHeaders(200, 0);
        return x.getResponseBody();
    }

    private static void sendParts(HttpExchange x, byte[]... parts) throws IOException {
        try (OutputStream out = begin(x)) {
            for (byte[] p : parts) out.write(p);
        }
    }

    private static void sendError(HttpExchange x, int status) throws IOException {
        byte[] body = "{\"detail\":\"fail\"}".getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(status, body.length);
        x.getResponseBody().write(body);
        x.close();
    }

    private static ConnectionEntity connection(String id, String type, String adapter, Map<String, Object> config) {
        ConnectionEntity c = new ConnectionEntity();
        c.setId(id);
        c.setName(id);
        c.setType(type);
        c.setAdapter(adapter);
        c.setStatus("connected");
        c.setConfig(new HashMap<>(config));
        return c;
    }
}
