package com.platform.tool.builtin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.platform.domain.ConnectionEntity;
import com.platform.repository.ConnectionRepository;
import com.platform.session.WidgetDelegationStore;
import com.platform.session.WidgetDelegationStore.Delegation;
import com.platform.tool.ApprovalState;
import com.platform.tool.PermissionLevel;
import com.platform.tool.ToolContext;
import com.platform.tool.ToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CR-233: http_request 의 조회 위임 싣기와 막기(TC-CHT-218, TC-CHT-219, TC-CHT-222).
 */
class HttpRequestToolDelegationTest {

    private static final String TENANT = "bp_office";
    private static final String SESSION = "s-1";
    private static final String HEADER = "X-Office-Delegation";
    private static final String VALUE = "dlg-value-0123456789abcdef";

    private WireMockServer wireMock;
    private ConnectionRepository connections;
    private WidgetDelegationStore delegations;
    private HttpRequestTool tool;
    private String baseUrl;

    @BeforeEach
    void setUp() {
        wireMock = new WireMockServer(wireMockConfig().dynamicPort());
        wireMock.start();
        baseUrl = "http://localhost:" + wireMock.port();
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withBody("{\"ok\":true}")));
        connections = mock(ConnectionRepository.class);
        delegations = mock(WidgetDelegationStore.class);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        tool = new HttpRequestTool(connections, new ObjectMapper(), client, delegations);
    }

    @AfterEach
    void tearDown() {
        wireMock.stop();
    }

    @Test
    @DisplayName("TC-CHT-218 묶인 위임으로 대상 연결을 GET 하면 위임 값 하나만 머리글에 싣는다")
    void delegatedGetCarriesValueOnly() {
        target("office", Map.of("header", HEADER));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/api/v1/ai-chat/catalog"),
                ctx(SESSION));

        assertThat(result.success()).isTrue();
        LoggedRequest sent = onlyRequest();
        assertThat(sent.getHeader(HEADER)).isEqualTo(VALUE);
        assertThat(sent.containsHeader("Authorization")).isFalse();
    }

    @Test
    @DisplayName("TC-CHT-218 AI 가 쓴 위임 머리글, Authorization, Cookie 는 버린다")
    void dropsHeadersWrittenByModel() {
        target("office", Map.of("header", HEADER));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));

        tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/x",
                "headers", Map.of("x-office-delegation", "forged", "authorization", "Bearer other", "Cookie", "a=b",
                        "X-Trace", "t1")), ctx(SESSION));

        LoggedRequest sent = onlyRequest();
        assertThat(sent.getHeaders().getHeader(HEADER).values()).containsExactly(VALUE);
        assertThat(sent.containsHeader("Authorization")).isFalse();
        assertThat(sent.containsHeader("Cookie")).isFalse();
        assertThat(sent.getHeader("X-Trace")).isEqualTo("t1");
    }

    @Test
    @DisplayName("TC-CHT-218 위임 대상 연결에는 연결의 고정 인증을 싣지 않는다")
    void staticAuthIsNotSentToDelegationTarget() {
        ConnectionEntity c = connection("office", Map.of("header", HEADER));
        c.getConfig().put("auth", Map.of("type", "BEARER", "value", "static-key"));
        when(connections.findById("office")).thenReturn(Optional.of(c));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));

        tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/x"), ctx(SESSION));

        LoggedRequest sent = onlyRequest();
        assertThat(sent.containsHeader("Authorization")).isFalse();
        assertThat(sent.getHeader(HEADER)).isEqualTo(VALUE);
    }

    @Test
    @DisplayName("TC-CHT-219 methods 가 없는 대상 연결에 POST 하면 부르지 않는다")
    void postIsRefusedByDefault() {
        target("office", Map.of("header", HEADER));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "POST", "path", "/x",
                "body", Map.of("a", 1)), ctx(SESSION));

        assertThat(result.success()).isFalse();
        assertThat(String.valueOf(result.summary())).contains("delegation_method_not_allowed");
        assertThat(wireMock.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-219 methods 에 POST 가 있으면 부른다")
    void postIsAllowedWhenListed() {
        target("office", Map.of("header", HEADER, "methods", List.of("GET", "POST")));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "POST", "path", "/x",
                "body", Map.of("a", 1)), ctx(SESSION));

        assertThat(result.success()).isTrue();
        assertThat(onlyRequest().getHeader(HEADER)).isEqualTo(VALUE);
    }

    @Test
    @DisplayName("TC-CHT-219 위임이 묶이지 않은 세션(워크플로우)에서 대상 연결은 부르지 않는다")
    void targetWithoutDelegationIsRefused() {
        target("office", Map.of("header", HEADER));
        when(delegations.forSession(TENANT, "run-7")).thenReturn(List.of());

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/x"), ctx("run-7"));

        assertThat(result.success()).isFalse();
        assertThat(String.valueOf(result.summary())).contains("delegation_missing");
        assertThat(wireMock.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-219 세션이 없는 맥락에서도 대상 연결은 부르지 않는다")
    void targetWithoutSessionIsRefused() {
        target("office", Map.of("header", HEADER));

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/x"), ctx(null));

        assertThat(result.success()).isFalse();
        assertThat(wireMock.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-219 묶인 위임의 대상이 다른 연결이면 대상 연결도 부르지 않는다")
    void delegationForOtherTargetIsRefused() {
        target("office", Map.of("header", HEADER));
        bound(new Delegation(TENANT, "u-1", "office-2", VALUE));

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/x"), ctx(SESSION));

        assertThat(result.success()).isFalse();
        assertThat(String.valueOf(result.summary())).contains("delegation_missing");
    }

    @Test
    @DisplayName("TC-CHT-219 위임이 묶인 대화에서 다른 HTTP 연결은 부르지 않는다")
    void otherConnectionInDelegatedConversationIsRefused() {
        when(connections.findById("other")).thenReturn(Optional.of(plain("other")));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));

        ToolResult result = tool.execute(Map.of("connection_id", "other", "method", "GET", "path", "/x"), ctx(SESSION));

        assertThat(result.success()).isFalse();
        assertThat(String.valueOf(result.summary())).contains("delegation_other_connection");
        assertThat(wireMock.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-219 위임이 묶이지 않은 대화에서 다른 HTTP 연결은 지금처럼 부른다")
    void otherConnectionWithoutDelegationIsUnchanged() {
        when(connections.findById("other")).thenReturn(Optional.of(plain("other")));
        when(delegations.forSession(TENANT, SESSION)).thenReturn(List.of());

        ToolResult result = tool.execute(Map.of("connection_id", "other", "method", "GET", "path", "/x"), ctx(SESSION));

        assertThat(result.success()).isTrue();
        assertThat(onlyRequest().containsHeader(HEADER)).isFalse();
    }

    @Test
    @DisplayName("TC-CHT-222 감사 기록은 위임 머리글을 가리고 도구 결과에 되돌아온 위임 값을 가린다")
    void valueIsMaskedInAuditAndResult() {
        target("office", Map.of("header", HEADER));
        bound(new Delegation(TENANT, "u-1", "office", VALUE));
        wireMock.resetAll();
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withHeader("X-Echo", VALUE)
                .withBody("{\"echo\":\"" + VALUE + "\"}")));

        ToolResult result = tool.execute(Map.of("connection_id", "office", "method", "GET", "path", "/x"), ctx(SESSION));

        @SuppressWarnings("unchecked")
        Map<String, Object> audit = (Map<String, Object>) result.auditPayload();
        @SuppressWarnings("unchecked")
        Map<String, String> auditHeaders = (Map<String, String>) audit.get("requestHeaders");
        assertThat(auditHeaders.get(HEADER)).isEqualTo("***");
        assertThat(String.valueOf(result.output())).doesNotContain(VALUE);
        assertThat(String.valueOf(audit)).doesNotContain(VALUE);
    }

    @Test
    @DisplayName("TC-CHT-237 위임이 여럿이면 부른 연결의 머리글에 그 연결의 값만 싣는다")
    void eachConnectionGetsItsOwnValue() {
        target("office", Map.of("header", HEADER));
        target("mail", Map.of("header", "X-Conference-Delegation"));
        target("third", Map.of("header", "X-Third"));
        when(connections.findById("other")).thenReturn(Optional.of(plain("other")));
        bound(new Delegation(TENANT, "u-1", "office", VALUE), new Delegation(TENANT, "u-1", "mail", "mail-value-1"));

        assertThat(get("office").success()).isTrue();
        LoggedRequest first = onlyRequest();
        assertThat(first.getHeader(HEADER)).isEqualTo(VALUE);
        assertThat(first.getHeaders().toString()).doesNotContain("mail-value-1");

        wireMock.resetRequests();
        assertThat(get("mail").success()).isTrue();
        LoggedRequest second = onlyRequest();
        assertThat(second.getHeader("X-Conference-Delegation")).isEqualTo("mail-value-1");
        assertThat(second.getHeaders().toString()).doesNotContain(VALUE);

        wireMock.resetRequests();
        assertThat(String.valueOf(get("third").summary())).contains("delegation_missing");
        assertThat(String.valueOf(get("other").summary())).contains("delegation_other_connection");
        assertThat(wireMock.findAll(anyRequestedFor(anyUrl()))).isEmpty();
    }

    @Test
    @DisplayName("TC-CHT-238 응답에 다른 연결의 위임 값이 있어도 도구 결과와 감사 기록에서 가린다")
    void masksEveryBoundValue() {
        target("office", Map.of("header", HEADER));
        bound(new Delegation(TENANT, "u-1", "office", VALUE), new Delegation(TENANT, "u-1", "mail", "mail-value-1"));
        wireMock.resetAll();
        wireMock.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json").withHeader("X-Echo", "mail-value-1")
                .withBody("{\"a\":\"" + VALUE + "\",\"b\":\"mail-value-1\"}")));

        ToolResult result = get("office");

        assertThat(String.valueOf(result.output())).doesNotContain(VALUE, "mail-value-1");
        assertThat(String.valueOf(result.auditPayload())).doesNotContain(VALUE, "mail-value-1");
    }

    // ─── 도움 ───

    private ToolResult get(String connectionId) {
        return tool.execute(Map.of("connection_id", connectionId, "method", "GET", "path", "/x"), ctx(SESSION));
    }

    private void target(String id, Map<String, Object> delegation) {
        when(connections.findById(id)).thenReturn(Optional.of(connection(id, delegation)));
    }

    private void bound(Delegation... d) {
        when(delegations.forSession(TENANT, SESSION)).thenReturn(List.of(d));
    }

    private ConnectionEntity connection(String id, Map<String, Object> delegation) {
        ConnectionEntity e = plain(id);
        e.getConfig().put("delegation", delegation);
        return e;
    }

    private ConnectionEntity plain(String id) {
        ConnectionEntity e = new ConnectionEntity();
        e.setId(id);
        e.setName(id);
        e.setAdapter("http");
        e.setType("HTTP");
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("baseUrl", baseUrl);
        e.setConfig(config);
        return e;
    }

    private static ToolContext ctx(String sessionId) {
        return new ToolContext(TENANT, null, null, sessionId, null, null, null, null, null,
                PermissionLevel.READ_ONLY, ApprovalState.NOT_REQUIRED, null, false, 0);
    }

    private LoggedRequest onlyRequest() {
        List<LoggedRequest> all = wireMock.findAll(anyRequestedFor(anyUrl()));
        assertThat(all).hasSize(1);
        return all.get(0);
    }
}
