package com.platform.tool.builtin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.platform.domain.ConnectionEntity;
import com.platform.repository.ConnectionRepository;
import com.platform.tool.ToolContext;
import com.platform.tool.ToolResult;
import com.platform.tool.ValidationResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CR-054: HttpRequestTool 단위 테스트.
 * WireMock으로 실제 HTTP 라운드트립 검증 — 200/404/5xx/timeout/인증주입/마스킹/JSON파싱/비JSON.
 */
class HttpRequestToolTest {

    private WireMockServer wireMock;
    private ConnectionRepository connectionRepository;
    private HttpRequestTool tool;
    private String baseUrl;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(wireMockConfig().dynamicPort());
        wireMock.start();
        baseUrl = "http://localhost:" + wireMock.port();

        connectionRepository = mock(ConnectionRepository.class);
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        tool = new HttpRequestTool(connectionRepository, new ObjectMapper(), client);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    private ConnectionEntity noneAuthConnection(String id) {
        return buildConnection(id, "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "NONE")
        ));
    }

    private ConnectionEntity buildConnection(String id, String type, Map<String, Object> config) {
        ConnectionEntity e = new ConnectionEntity();
        e.setId(id);
        e.setName(id);
        e.setAdapter("http");
        e.setType(type);
        e.setConfig(new LinkedHashMap<>(config));
        return e;
    }

    private void stubConnection(ConnectionEntity entity) {
        when(connectionRepository.findById(entity.getId())).thenReturn(Optional.of(entity));
    }

    // ── T1: GET 200 + JSON 파싱 ──
    @Test
    void get_200_parses_json_body() {
        stubConnection(noneAuthConnection("c1"));
        wireMock.stubFor(get(urlEqualTo("/ping?x=1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"ok\":true,\"value\":42}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "c1",
                "method", "GET",
                "path", "/ping",
                "query", Map.of("x", "1")
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
        Map<?, ?> out = (Map<?, ?>) result.output();
        assertThat(out.get("status")).isEqualTo(200);
        assertThat(out.get("bodyRaw")).isEqualTo(false);
        Map<?, ?> body = (Map<?, ?>) out.get("body");
        assertThat(body.get("ok")).isEqualTo(true);
        assertThat(body.get("value")).isEqualTo(42);
    }

    // ── T2: POST 201 + body 직렬화 ──
    @Test
    void post_201_serializes_json_body() {
        stubConnection(noneAuthConnection("c2"));
        wireMock.stubFor(post(urlPathEqualTo("/items"))
                .withHeader("Content-Type", equalTo("application/json"))
                .withRequestBody(matchingJsonPath("$.name", equalTo("x")))
                .willReturn(aResponse().withStatus(201)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"abc\"}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "c2",
                "method", "POST",
                "path", "/items",
                "body", Map.of("name", "x", "tags", List.of("a", "b"))
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
        Map<?, ?> out = (Map<?, ?>) result.output();
        assertThat(out.get("status")).isEqualTo(201);
    }

    // ── T3: 404 → status=404, success=false, 예외 없음 ──
    @Test
    void get_404_returns_status_without_exception() {
        stubConnection(noneAuthConnection("c3"));
        wireMock.stubFor(get(urlEqualTo("/missing"))
                .willReturn(aResponse().withStatus(404).withBody("not found")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "c3",
                "method", "GET",
                "path", "/missing"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        Map<?, ?> out = (Map<?, ?>) result.output();
        assertThat(out.get("status")).isEqualTo(404);
        assertThat(out.get("error")).isNull();
    }

    // ── T4: 5xx → status=500, 예외 없음 ──
    @Test
    void get_500_returns_status_without_exception() {
        stubConnection(noneAuthConnection("c4"));
        wireMock.stubFor(get(urlEqualTo("/err"))
                .willReturn(aResponse().withStatus(500)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":\"boom\"}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "c4",
                "method", "GET",
                "path", "/err"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        Map<?, ?> out = (Map<?, ?>) result.output();
        assertThat(out.get("status")).isEqualTo(500);
        Map<?, ?> body = (Map<?, ?>) out.get("body");
        assertThat(body.get("error")).isEqualTo("boom");
    }

    // ── T5: Connection 미존재 ──
    @Test
    void missing_connection_returns_error() {
        when(connectionRepository.findById("ghost")).thenReturn(Optional.empty());

        ToolResult result = tool.execute(Map.of(
                "connection_id", "ghost",
                "method", "GET",
                "path", "/x"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        assertThat(result.summary()).contains("Connection not found");
    }

    // ── T6: Connection 타입 ≠ HTTP ──
    @Test
    void wrong_connection_type_returns_error() {
        stubConnection(buildConnection("search", "SEARCH", Map.of("baseUrl", baseUrl)));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "search",
                "method", "GET",
                "path", "/x"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        assertThat(result.summary()).contains("Connection type must be HTTP");
    }

    // ── T7: 인증 API_KEY(header) 자동 주입 ──
    @Test
    void api_key_header_is_injected() {
        stubConnection(buildConnection("fg", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "API_KEY", "in", "header", "name", "X-Api-Key", "value", "secret-123")
        )));
        wireMock.stubFor(get(urlEqualTo("/hello"))
                .withHeader("X-Api-Key", equalTo("secret-123"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "fg",
                "method", "GET",
                "path", "/hello"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
        wireMock.verify(1, getRequestedFor(urlEqualTo("/hello")));
    }

    // ── T8: BEARER 인증 자동 주입 ──
    @Test
    void bearer_auth_is_injected() {
        stubConnection(buildConnection("bearer", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "BEARER", "value", "tok-xyz")
        )));
        wireMock.stubFor(get(urlEqualTo("/me"))
                .withHeader("Authorization", equalTo("Bearer tok-xyz"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"user\":\"me\"}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "bearer",
                "method", "GET",
                "path", "/me"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
    }

    // ── T9: 비-JSON 응답 → bodyRaw=true, body=string ──
    @Test
    void non_json_response_marked_bodyRaw() {
        stubConnection(noneAuthConnection("c9"));
        wireMock.stubFor(get(urlEqualTo("/html"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "text/html")
                        .withBody("<html>hi</html>")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "c9",
                "method", "GET",
                "path", "/html"
        ), ToolContext.minimal(null, null));

        Map<?, ?> out = (Map<?, ?>) result.output();
        assertThat(out.get("bodyRaw")).isEqualTo(true);
        assertThat(out.get("body")).isEqualTo("<html>hi</html>");
    }

    // ── T10: Read timeout → status=null + error 메시지 ──
    @Test
    void read_timeout_returns_null_status_with_error() {
        stubConnection(noneAuthConnection("c10"));
        wireMock.stubFor(get(urlEqualTo("/slow"))
                .willReturn(aResponse().withFixedDelay(2000).withStatus(200).withBody("ok")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "c10",
                "method", "GET",
                "path", "/slow",
                "timeout_ms", 200
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        Map<?, ?> out = (Map<?, ?>) result.output();
        assertThat(out.get("status")).isNull();
        Map<?, ?> error = (Map<?, ?>) out.get("error");
        assertThat(error).isNotNull();
        assertThat(error.get("kind")).isIn("timeout", "io_error");
    }

    // ── T11: 감사 payload의 인증 헤더 마스킹 ──
    @Test
    void audit_payload_masks_auth_headers() {
        stubConnection(buildConnection("mask", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "API_KEY", "name", "X-Api-Key", "value", "secret")
        )));
        wireMock.stubFor(get(urlEqualTo("/z"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "mask",
                "method", "GET",
                "path", "/z"
        ), ToolContext.minimal(null, null));

        Map<String, Object> audit = result.auditPayload();
        Map<?, ?> reqHeaders = (Map<?, ?>) audit.get("requestHeaders");
        assertThat(reqHeaders.get("X-Api-Key")).isEqualTo("***");
    }

    // ── CR-164: 실제 Spring 이 만든 도구도 연결을 읽는다(기본 생성자를 고르면 연결 조회가 비어 모든 호출이 실패) ──
    @Test
    void spring_context_wires_connection_repository() {
        stubConnection(noneAuthConnection("wired"));
        wireMock.stubFor(get(urlEqualTo("/wired"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"ok\":true}")));
        try (var ctx = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            ctx.getBeanFactory().registerSingleton("connectionRepository", connectionRepository);
            ctx.getBeanFactory().registerSingleton("objectMapper", new ObjectMapper());
            // CR-233: 조회 위임 저장소도 생성자로 받는다
            ctx.getBeanFactory().registerSingleton("widgetDelegationStore",
                    mock(com.platform.session.WidgetDelegationStore.class));
            ctx.register(HttpRequestTool.class);
            ctx.refresh();

            ToolResult result = ctx.getBean(HttpRequestTool.class).execute(Map.of(
                    "connection_id", "wired",
                    "method", "GET",
                    "path", "/wired"
            ), ToolContext.minimal(null, null));

            assertThat(result.success()).isTrue();
        }
    }

    // ── CR-164 TC-DW-116: 연결 auth 의 API_KEY 머리값 이름도 감사에서 가린다 ──
    @Test
    void audit_payload_masks_connection_auth_header_name() {
        stubConnection(buildConnection("svc", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "API_KEY", "in", "header", "name", "X-Service-Token", "value", "svc-secret")
        )));
        wireMock.stubFor(post(urlEqualTo("/inbound"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "svc",
                "method", "POST",
                "path", "/inbound",
                "body", Map.of("workItemId", "W-1")
        ), ToolContext.minimal(null, null));

        wireMock.verify(com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor(urlEqualTo("/inbound"))
                .withHeader("X-Service-Token", equalTo("svc-secret")));
        Map<?, ?> reqHeaders = (Map<?, ?>) result.auditPayload().get("requestHeaders");
        assertThat(reqHeaders.get("X-Service-Token")).isEqualTo("***");
        assertThat(result.auditPayload().toString()).doesNotContain("svc-secret");
    }

    // ── CR-164 TC-DW-117: 입력 headers 로 같은 이름(대소문자 달라도)을 실어도 가린다 ──
    @Test
    void audit_payload_masks_input_header_with_auth_name_case_insensitive() {
        stubConnection(buildConnection("svc2", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "API_KEY", "in", "header", "name", "X-Service-Token", "value_env", "CR164_UNSET_ENV")
        )));
        wireMock.stubFor(get(urlEqualTo("/h"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "svc2",
                "method", "GET",
                "path", "/h",
                "headers", Map.of("x-service-token", "typed-secret")
        ), ToolContext.minimal(null, null));

        Map<?, ?> reqHeaders = (Map<?, ?>) result.auditPayload().get("requestHeaders");
        assertThat(reqHeaders.get("x-service-token")).isEqualTo("***");
        assertThat(result.auditPayload().toString()).doesNotContain("typed-secret");
    }

    // ── CR-164 TC-DW-118: 기존 가림 이름은 그대로 가리고 일반 머리값은 건드리지 않는다 ──
    @Test
    void audit_payload_keeps_existing_masks_and_plain_headers() {
        stubConnection(buildConnection("svc3", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "BEARER", "value", "bearer-secret")
        )));
        wireMock.stubFor(get(urlEqualTo("/p"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "svc3",
                "method", "GET",
                "path", "/p",
                "headers", Map.of("X-Request-Id", "req-1")
        ), ToolContext.minimal(null, null));

        Map<?, ?> reqHeaders = (Map<?, ?>) result.auditPayload().get("requestHeaders");
        assertThat(reqHeaders.get("Authorization")).isEqualTo("***");
        assertThat(reqHeaders.get("X-Request-Id")).isEqualTo("req-1");
    }

    private ConnectionEntity queryAuthConnection(String id, Map<String, Object> auth) {
        return buildConnection(id, "HTTP", Map.of("baseUrl", baseUrl, "auth", auth));
    }

    private static Map<String, Object> queryAuth(String value) {
        return Map.of("type", "API_KEY", "in", "query", "name", "OC", "value", value);
    }

    private LoggedRequest onlyRequest(String path) {
        List<LoggedRequest> requests = wireMock.findAll(getRequestedFor(urlPathEqualTo(path)));
        assertThat(requests).hasSize(1);
        return requests.get(0);
    }

    // ── CR-197: API_KEY in=query 면 연결 키를 주소 값으로 싣고 URL 인코딩한다 ──
    @Test
    void api_key_query_is_injected_url_encoded() {
        stubConnection(queryAuthConnection("law", queryAuth("k&ey=1/가")));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .withQueryParam("OC", equalTo("k&ey=1/가"))
                .withQueryParam("target", equalTo("law"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/law",
                "query", Map.of("target", "law")
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
        LoggedRequest req = onlyRequest("/law");
        assertThat(req.getUrl()).contains("OC=k%26ey%3D1%2F%EA%B0%80");
        assertThat(req.containsHeader("OC")).isFalse();
        assertThat(req.containsHeader("X-Api-Key")).isFalse();
    }

    // ── CR-197: 입력 query 의 같은 이름(대소문자 무관)은 연결 키에 진다 ──
    @Test
    void api_key_query_cannot_be_overridden_by_input_query() {
        stubConnection(queryAuthConnection("law", queryAuth("conn-key")));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .willReturn(aResponse().withStatus(200).withBody("ok")));

        Map<String, Object> query = new LinkedHashMap<>();
        query.put("OC", "workflow-key");
        query.put("oc", "workflow-key-2");
        query.put("target", "law");
        tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/law",
                "query", query
        ), ToolContext.minimal(null, null));

        String url = onlyRequest("/law").getUrl();
        assertThat(url).doesNotContain("workflow-key");
        assertThat(url.toLowerCase().split("oc=", -1)).hasSize(2);
        assertThat(url).contains("OC=conn-key").contains("target=law");
    }

    // ── CR-197: 감사 기록 주소, 결과 요약, 결과 본문에 키가 남지 않는다 ──
    @Test
    void api_key_query_is_masked_in_audit_and_summary() {
        stubConnection(queryAuthConnection("law", queryAuth("secret-oc")));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/law",
                "query", Map.of("target", "law")
        ), ToolContext.minimal(null, null));

        String auditUri = (String) result.auditPayload().get("uri");
        assertThat(auditUri).contains("OC=***").contains("target=law").doesNotContain("secret-oc");
        assertThat(result.summary()).contains("OC=***").doesNotContain("secret-oc");
        assertThat(String.valueOf(result.output())).doesNotContain("secret-oc");
        assertThat(String.valueOf(result.auditPayload())).doesNotContain("secret-oc");
    }

    // ── CR-197: 호출이 실패해도 기록에 키가 남지 않는다 ──
    @Test
    void api_key_query_is_masked_on_timeout() {
        stubConnection(queryAuthConnection("law", queryAuth("secret-oc")));
        wireMock.stubFor(get(urlPathEqualTo("/slow"))
                .willReturn(aResponse().withFixedDelay(2000).withStatus(200).withBody("ok")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/slow",
                "timeout_ms", 200
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        assertThat((String) result.auditPayload().get("uri")).contains("OC=***").doesNotContain("secret-oc");
        assertThat(result.summary()).doesNotContain("secret-oc");
    }

    // ── CR-197: 주소가 잘못됐다는 오류 문구에도 키가 남지 않는다 ──
    @Test
    void api_key_query_is_masked_in_malformed_url_error() {
        stubConnection(queryAuthConnection("law", queryAuth("secret-oc")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/bad path"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isFalse();
        assertThat(result.summary()).contains("Malformed URL").contains("OC=***").doesNotContain("secret-oc");
    }

    // ── CR-197: 연결 값이 비면 싣지 않고, 입력의 같은 이름 값은 기록에서 가린다 ──
    @Test
    void api_key_query_without_value_passes_input_but_masks_it() {
        stubConnection(queryAuthConnection("law", Map.of(
                "type", "API_KEY", "in", "query", "name", "OC",
                "value_env", "CR197_UNSET_ENV_FOR_TEST")));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .willReturn(aResponse().withStatus(200).withBody("ok")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/law",
                "query", Map.of("oc", "typed-key")
        ), ToolContext.minimal(null, null));

        assertThat(onlyRequest("/law").getUrl()).isEqualTo("/law?oc=typed-key");
        assertThat((String) result.auditPayload().get("uri")).contains("oc=***").doesNotContain("typed-key");
        assertThat(result.summary()).doesNotContain("typed-key");
    }

    // ── CR-197 회귀: 머리값 방식은 주소에 키를 싣지 않는다 ──
    @Test
    void api_key_header_mode_keeps_key_out_of_url() {
        stubConnection(buildConnection("hdr", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "API_KEY", "in", "header", "name", "OC", "value", "hdr-key")
        )));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .withHeader("OC", equalTo("hdr-key"))
                .willReturn(aResponse().withStatus(200).withBody("ok")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "hdr",
                "method", "GET",
                "path", "/law",
                "query", Map.of("target", "law")
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
        assertThat(onlyRequest("/law").getUrl()).isEqualTo("/law?target=law");
        Map<?, ?> reqHeaders = (Map<?, ?>) result.auditPayload().get("requestHeaders");
        assertThat(reqHeaders.get("OC")).isEqualTo("***");
    }

    // ── CR-197: 응답 본문(JSON)과 머리값이 키를 되돌려 줘도 결과와 감사 요약에서 가린다 ──
    @Test
    @SuppressWarnings("unchecked")
    void echoed_key_in_json_body_and_headers_is_masked() {
        stubConnection(queryAuthConnection("law", queryAuth("sec/ret-oc")));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withHeader("X-Echo", "OC=sec/ret-oc")
                        .withBody("{\"PrecSearch\":{\"prec\":[{\"판례상세링크\":"
                                + "\"/DRF/lawService.do?OC=sec\\/ret-oc&target=prec&ID=1\"}]}}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/law"
        ), ToolContext.minimal(null, null));

        Map<String, Object> out = (Map<String, Object>) result.output();
        Map<String, Object> search = (Map<String, Object>) ((Map<String, Object>) out.get("body")).get("PrecSearch");
        Map<String, Object> first = ((List<Map<String, Object>>) search.get("prec")).get(0);
        assertThat(first.get("판례상세링크")).isEqualTo("/DRF/lawService.do?OC=***&target=prec&ID=1");
        assertThat(((Map<String, String>) out.get("headers")).get("x-echo")).isEqualTo("OC=***");
        assertThat(String.valueOf(out)).doesNotContain("ret-oc");
        assertThat(String.valueOf(result.auditPayload())).doesNotContain("ret-oc");
    }

    // ── CR-197: 글 본문에 URL 인코딩된 꼴로 되돌아온 키도 가린다 ──
    @Test
    void echoed_url_encoded_key_in_text_body_is_masked() {
        stubConnection(queryAuthConnection("law", queryAuth("k&ey=1")));
        wireMock.stubFor(get(urlPathEqualTo("/law"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "text/xml")
                        .withBody("<link>/DRF/lawService.do?OC=k%26ey%3D1&amp;ID=1</link><raw>k&ey=1</raw>")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "law",
                "method", "GET",
                "path", "/law"
        ), ToolContext.minimal(null, null));

        Object body = ((Map<?, ?>) result.output()).get("body");
        assertThat(body).isEqualTo("<link>/DRF/lawService.do?OC=***&amp;ID=1</link><raw>***</raw>");
        assertThat((String) result.auditPayload().get("responseSummary")).doesNotContain("k%26ey").doesNotContain("k&ey");
    }

    // ── CR-197: 머리값 방식, BEARER 의 값이 응답에 되돌아와도 가린다 ──
    @Test
    void echoed_bearer_token_in_body_is_masked() {
        stubConnection(buildConnection("bearer-echo", "HTTP", Map.of(
                "baseUrl", baseUrl,
                "auth", Map.of("type", "BEARER", "value", "tok-xyz")
        )));
        wireMock.stubFor(get(urlEqualTo("/me"))
                .withHeader("Authorization", equalTo("Bearer tok-xyz"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"authorization\":\"Bearer tok-xyz\"}")));

        ToolResult result = tool.execute(Map.of(
                "connection_id", "bearer-echo",
                "method", "GET",
                "path", "/me"
        ), ToolContext.minimal(null, null));

        assertThat(result.success()).isTrue();
        assertThat(String.valueOf(((Map<?, ?>) result.output()).get("body"))).contains("Bearer ***").doesNotContain("tok-xyz");
    }

    // ── T12: 입력 검증 — connection_id 누락 ──
    @Test
    void validateInput_missing_connection_id() {
        ValidationResult v = tool.validateInput(Map.of("method", "GET", "path", "/x"),
                ToolContext.minimal(null, null));
        assertThat(v.valid()).isFalse();
        assertThat(v.message()).contains("connection_id");
    }

    // ── T13: 입력 검증 — 허용 method ──
    @Test
    void validateInput_rejects_unknown_method() {
        ValidationResult v = tool.validateInput(Map.of(
                "connection_id", "x",
                "method", "OPTIONS",
                "path", "/x"
        ), ToolContext.minimal(null, null));
        assertThat(v.valid()).isFalse();
        assertThat(v.message()).contains("method");
    }
}
