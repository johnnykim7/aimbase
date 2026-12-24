package com.platform.session;

import com.platform.auth.UserPrincipal;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.ConnectionGroupSelector;
import com.platform.repository.ConnectionRepository;
import com.platform.tenant.TenantContext;
import com.platform.tool.ToolRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-233: 위젯 토큰의 대화 연결 고정과 조회 위임 규칙(TC-CHT-215, 216, 217, 220, 221).
 */
class WidgetChatLockTest {

    private static final String TENANT = "bp_office";

    private ConnectionRepository connections;
    private ConnectionGroupSelector groups;
    private WidgetDelegationStore delegations;
    private ToolRegistry toolRegistry;
    private WidgetChatLock lock;

    @BeforeEach
    void setUp() {
        connections = mock(ConnectionRepository.class);
        groups = mock(ConnectionGroupSelector.class);
        delegations = mock(WidgetDelegationStore.class);
        toolRegistry = mock(ToolRegistry.class);
        lock = new WidgetChatLock(connections, groups, delegations, toolRegistry);
        when(groups.findMemberConnectionIds(anyString())).thenReturn(Optional.empty());
        when(toolRegistry.getRegisteredToolNames())
                .thenReturn(new LinkedHashSet<>(List.of("http_request", "web_fetch", "data_query", "screen_click", "get_current_time")));
        TenantContext.setTenantId(TENANT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ─── TC-CHT-215 토큰 발급 칸 ───

    @Test
    @DisplayName("TC-CHT-215 조건을 모두 갖춘 위임은 서버에 두고 위임 번호를 돌려준다")
    void delegationSavedWhenAllConditionsHold() {
        llm("assist", "anthropic-cli", Map.of("tool_mode", "AIMBASE", "exposed_tools", List.of("http_request")));
        http("office", Map.of("header", "X-Office-Delegation"));
        when(delegations.save(any(), anyLong())).thenReturn("dlg-id");

        String id = lock.delegationForToken(TENANT, "u-1", null, List.of("assist"), one("office", "v4lue-0123"), 1800);

        assertThat(id).isEqualTo("dlg-id");
        verify(delegations).save(List.of(new WidgetDelegationStore.Delegation(TENANT, "u-1", "office", "v4lue-0123")), 1800);
    }

    @Test
    @DisplayName("TC-CHT-215 위임 칸이 없으면 저장하지 않고 null")
    void noDelegationField() {
        assertThat(lock.delegationForToken(TENANT, null, null, List.of(), List.of(), 1800)).isNull();
        verify(delegations, never()).save(any(), anyLong());
    }

    @Test
    @DisplayName("TC-CHT-215 user_ref 없음, share_key 함께, 연결 고정 없음은 400")
    void personAndShareAndPinRequired() {
        rejects(() -> lock.delegationForToken(TENANT, null, null, List.of("assist"), one("office", "v"), 1800),
                WidgetChatLock.USER_REF_INVALID);
        rejects(() -> lock.delegationForToken(TENANT, "u-1", "case-1", List.of("assist"), one("office", "v"), 1800),
                WidgetChatLock.DELEGATION_SHARED);
        rejects(() -> lock.delegationForToken(TENANT, "u-1", null, List.of(), one("office", "v"), 1800),
                WidgetChatLock.DELEGATION_CHAT_CONNECTION);
    }

    @Test
    @DisplayName("TC-CHT-215 고정 연결이 NATIVE CLI, Codex CLI, 노출 도구 없음이면 400")
    void chatConnectionMustBeLockable() {
        http("office", Map.of("header", "X-Office-Delegation"));
        llm("native", "anthropic-cli", Map.of("tool_mode", "NATIVE", "exposed_tools", List.of("http_request")));
        llm("codex", "codex-cli", Map.of("exposed_tools", List.of("http_request")));
        llm("bare", "anthropic", Map.of());
        for (String id : List.of("native", "codex", "bare")) {
            rejects(() -> lock.delegationForToken(TENANT, "u-1", null, List.of(id), one("office", "v"), 1800),
                    WidgetChatLock.DELEGATION_CHAT_CONNECTION);
        }
    }

    @Test
    @DisplayName("TC-CHT-215 API 연결과 묶음 구성원이 모두 잠글 수 있으면 받는다")
    void apiAndGroupMembersAccepted() {
        http("office", Map.of("header", "X-Office-Delegation"));
        llm("api", "anthropic", Map.of("exposed_tools", "http_request,get_current_time"));
        llm("cli", "anthropic-cli", Map.of("tool_mode", "aimbase", "exposed_tools", List.of("http_request")));
        when(groups.findMemberConnectionIds("grp")).thenReturn(Optional.of(List.of("api", "cli")));
        when(delegations.save(any(), anyLong())).thenReturn("dlg-id");

        assertThat(lock.delegationForToken(TENANT, "u-1", null, List.of("grp"), one("office", "v"), 600)).isEqualTo("dlg-id");
    }

    @Test
    @DisplayName("TC-CHT-215 대상이 HTTP 가 아니거나 header 가 없거나 Authorization 이면 400")
    void targetMustBeDelegationConnection() {
        llm("assist", "anthropic", Map.of("exposed_tools", List.of("http_request")));
        llm("not-http", "anthropic", Map.of("delegation", Map.of("header", "X-Office-Delegation")));
        http("no-header", Map.of("methods", List.of("GET")));
        http("auth-header", Map.of("header", "Authorization"));
        for (String target : List.of("not-http", "no-header", "auth-header", "missing")) {
            rejects(() -> lock.delegationForToken(TENANT, "u-1", null, List.of("assist"), one(target, "v"), 1800),
                    WidgetChatLock.DELEGATION_CONNECTION);
        }
    }

    @Test
    @DisplayName("TC-CHT-215 값이 빈 글, 한글, 공백, 513자면 400")
    void valueMustBeVisibleAscii() {
        llm("assist", "anthropic", Map.of("exposed_tools", List.of("http_request")));
        http("office", Map.of("header", "X-Office-Delegation"));
        for (String value : new String[]{"", "값", "a b", "a".repeat(WidgetChatLock.DELEGATION_VALUE_MAX + 1), null}) {
            rejects(() -> lock.delegationForToken(TENANT, "u-1", null, List.of("assist"), one("office", value), 1800),
                    WidgetChatLock.DELEGATION_VALUE);
        }
    }

    @Test
    @DisplayName("TC-CHT-235 위임 여럿은 보낸 순서대로 한 번에 저장한다")
    void severalDelegationsSavedTogether() {
        twoTargets();
        when(delegations.save(any(), anyLong())).thenReturn("dlg-id");

        assertThat(issue(List.of(req("office", "v1"), req("mail", "v2")))).isEqualTo("dlg-id");
        verify(delegations).save(List.of(new WidgetDelegationStore.Delegation(TENANT, "u-1", "office", "v1"),
                new WidgetDelegationStore.Delegation(TENANT, "u-1", "mail", "v2")), 1800);
    }

    @Test
    @DisplayName("TC-CHT-235 같은 연결 둘, 11개, 한 원소라도 어긋난 목록은 400 이고 저장하지 않는다")
    void oneBadDelegationRejectsAll() {
        twoTargets();
        rejects(() -> issue(List.of(req("office", "v1"), req("office", "v2"))), WidgetChatLock.DELEGATION_DUPLICATE);
        rejects(() -> issue(java.util.Collections.nCopies(11, req("office", "v1"))), WidgetChatLock.DELEGATION_COUNT);
        rejects(() -> issue(List.of(req("office", "v1"), req("mail", "값"))), WidgetChatLock.DELEGATION_VALUE);
        rejects(() -> issue(List.of(req("office", "v1"), req("assist", "v2"))), WidgetChatLock.DELEGATION_CONNECTION);
        rejects(() -> issue(java.util.Arrays.asList(req("office", "v1"), null)), WidgetChatLock.DELEGATION_CONNECTION);
        verify(delegations, never()).save(any(), anyLong());
    }

    private void twoTargets() {
        llm("assist", "anthropic", Map.of("exposed_tools", List.of("http_request")));
        http("office", Map.of("header", "X-Office-Delegation"));
        http("mail", Map.of("header", "X-Conference-Delegation"));
    }

    private String issue(List<WidgetChatLock.RequestedDelegation> requested) {
        return lock.delegationForToken(TENANT, "u-1", null, List.of("assist"), requested, 1800);
    }

    private static WidgetChatLock.RequestedDelegation req(String connectionId, String value) {
        return new WidgetChatLock.RequestedDelegation(connectionId, value);
    }

    private static List<WidgetChatLock.RequestedDelegation> one(String connectionId, String value) {
        return List.of(req(connectionId, value));
    }

    @Test
    @DisplayName("TC-CHT-215 연결 고정 목록은 빈 값과 중복을 빼고, 없는 연결이나 11개는 400")
    void connectionListNormalized() {
        when(connections.existsById("a")).thenReturn(true);
        when(groups.findMemberConnectionIds("g")).thenReturn(Optional.of(List.of("a")));

        assertThat(lock.connectionsForToken(java.util.Arrays.asList("a", " ", null, "g", "a"))).containsExactly("a", "g");
        assertThat(lock.connectionsForToken(null)).isEmpty();
        rejects(() -> lock.connectionsForToken(List.of("nope")), WidgetChatLock.CONNECTION_INVALID);
        List<String> eleven = new java.util.ArrayList<>();
        for (int i = 0; i < WidgetChatLock.CONNECTION_LIST_MAX + 1; i++) eleven.add("c" + i);
        rejects(() -> lock.connectionsForToken(eleven), WidgetChatLock.CONNECTION_INVALID);
    }

    // ─── TC-CHT-216 대화 연결 고정 ───

    @Test
    @DisplayName("TC-CHT-216 고정 목록 안 연결과 묶음은 그대로, 없으면 첫 값, 밖이면 403")
    void pinRules() {
        widget(Map.of(ChatOwner.CONNECTION_IDS_KEY, List.of("grp", "assist")));
        when(connections.existsById("assist")).thenReturn(true);

        assertThat(lock.pin("assist", null)).isEqualTo(new WidgetChatLock.Target("assist", null));
        assertThat(lock.pin(null, "grp")).isEqualTo(new WidgetChatLock.Target(null, "grp"));
        assertThat(lock.pin(null, null)).isEqualTo(new WidgetChatLock.Target(null, "grp"));
        assertThatThrownBy(() -> lock.pin("native", null)).isInstanceOfSatisfying(ChatRejectedException.class,
                e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> lock.pin(null, "other-grp")).isInstanceOf(ChatRejectedException.class);
    }

    @Test
    @DisplayName("TC-CHT-216 첫 값이 연결이면 연결로 대화한다")
    void pinDefaultsToFirstConnection() {
        widget(Map.of(ChatOwner.CONNECTION_IDS_KEY, List.of("assist")));
        when(connections.existsById("assist")).thenReturn(true);

        assertThat(lock.pin(" ", null)).isEqualTo(new WidgetChatLock.Target("assist", null));
    }

    @Test
    @DisplayName("TC-CHT-216 고정 없는 토큰은 요청 그대로")
    void unpinnedTokenUnchanged() {
        widget(Map.of());
        assertThat(lock.pin("any", null)).isEqualTo(new WidgetChatLock.Target("any", null));
    }

    // ─── TC-CHT-217 위임 묶기 ───

    @Test
    @DisplayName("TC-CHT-217 위임 토큰은 질문마다 세션에 묶고, 서버에 위임이 없으면 401")
    void bindTurn() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1", ChatOwner.DELEGATION_KEY, "dlg-1"));
        when(delegations.bindSession(TENANT, "s-1", "dlg-1", List.of("http_request"))).thenReturn(true);
        lock.bindTurn("s-1", List.of("http_request"));
        verify(delegations).bindSession(TENANT, "s-1", "dlg-1", List.of("http_request"));

        when(delegations.bindSession(TENANT, "s-2", "dlg-1", List.of("http_request"))).thenReturn(false);
        assertThatThrownBy(() -> lock.bindTurn("s-2", List.of("http_request"))).isInstanceOfSatisfying(ChatRejectedException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(e.getMessage()).contains(WidgetChatLock.DELEGATION_MISSING);
        });
    }

    @Test
    @DisplayName("TC-CHT-217 위임 없는 위젯 토큰은 묶음을 지우고, Redis 가 멈춰도 대화를 막지 않는다")
    void unbindForPlainWidget() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1"));
        lock.bindTurn("s-1", null);
        verify(delegations).unbindSession(TENANT, "s-1");

        org.mockito.Mockito.doThrow(new IllegalStateException("redis down")).when(delegations).unbindSession(TENANT, "s-2");
        lock.bindTurn("s-2", null);
    }

    // ─── TC-CHT-220 도구 상한 ───

    @Test
    @DisplayName("TC-CHT-220 위임 토큰은 연결 노출 도구 안에서만, 붙이는 도구까지 제외 목록에 넣는다")
    void toolCapForConnection() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1", ChatOwner.DELEGATION_KEY, "dlg-1"));
        llm("assist", "anthropic-cli", Map.of("tool_mode", "AIMBASE", "exposed_tools", List.of("http_request")));

        WidgetChatLock.ToolCap cap = lock.capTools(new WidgetChatLock.Target("assist", null), null, null);
        assertThat(cap.allowedTools()).containsExactly("http_request");
        assertThat(cap.excludeTools()).contains("web_fetch", "data_query", "screen_click").doesNotContain("http_request");

        WidgetChatLock.ToolCap narrowed = lock.capTools(new WidgetChatLock.Target("assist", null),
                List.of("web_fetch", "http_request"), List.of("x"));
        assertThat(narrowed.allowedTools()).containsExactly("http_request");
        assertThat(narrowed.excludeTools()).contains("x", "web_fetch");

        assertThatThrownBy(() -> lock.capTools(new WidgetChatLock.Target("assist", null), List.of("web_fetch"), null))
                .isInstanceOfSatisfying(ChatRejectedException.class,
                        e -> assertThat(e.getMessage()).contains(WidgetChatLock.OVERRIDE_NOT_ALLOWED));
    }

    @Test
    @DisplayName("TC-CHT-220 묶음이면 구성원 모두에 있는 노출 도구만")
    void toolCapForGroup() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1", ChatOwner.DELEGATION_KEY, "dlg-1"));
        llm("a", "anthropic", Map.of("exposed_tools", List.of("http_request", "get_current_time")));
        llm("b", "anthropic-cli", Map.of("tool_mode", "AIMBASE", "exposed_tools", List.of("http_request")));
        when(groups.findMemberConnectionIds("grp")).thenReturn(Optional.of(List.of("a", "b")));

        assertThat(lock.capTools(new WidgetChatLock.Target(null, "grp"), null, null).allowedTools())
                .containsExactly("http_request");
    }

    @Test
    @DisplayName("TC-CHT-220 위임 없는 토큰은 도구를 바꾸지 않는다")
    void noCapWithoutDelegation() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1"));
        assertThat(lock.capTools(new WidgetChatLock.Target("assist", null), null, null)).isNull();
    }

    // ─── TC-CHT-221 요청 칸 막기 ───

    @Test
    @DisplayName("TC-CHT-221 위임 토큰은 tool_mode, working_directory 를 받지 않는다")
    void overridesRejected() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1", ChatOwner.DELEGATION_KEY, "dlg-1"));
        rejects(() -> lock.requireNoOverrides("NATIVE", null), WidgetChatLock.OVERRIDE_NOT_ALLOWED);
        rejects(() -> lock.requireNoOverrides(null, "/tmp"), WidgetChatLock.OVERRIDE_NOT_ALLOWED);
        lock.requireNoOverrides(null, " ");
    }

    @Test
    @DisplayName("TC-CHT-221 위임 없는 토큰은 요청 칸을 지금처럼 받는다")
    void overridesAllowedWithoutDelegation() {
        widget(Map.of(ChatOwner.USER_REF_KEY, "u-1"));
        lock.requireNoOverrides("NATIVE", "/tmp");
    }

    // ─── 도움 ───

    private void widget(Map<String, Object> info) {
        UserPrincipal principal = new UserPrincipal("u-1", "u-1", TENANT, ChatOwner.WIDGET_ROLE, new HashMap<>(info));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private void llm(String id, String adapter, Map<String, Object> config) {
        ConnectionEntity e = new ConnectionEntity();
        e.setId(id);
        e.setName(id);
        e.setAdapter(adapter);
        e.setType("llm");
        e.setConfig(new LinkedHashMap<>(config));
        when(connections.findById(id)).thenReturn(Optional.of(e));
        when(connections.existsById(id)).thenReturn(true);
    }

    private void http(String id, Map<String, Object> delegation) {
        ConnectionEntity e = new ConnectionEntity();
        e.setId(id);
        e.setName(id);
        e.setAdapter("http");
        e.setType("HTTP");
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("baseUrl", "http://office");
        config.put("delegation", delegation);
        e.setConfig(config);
        when(connections.findById(id)).thenReturn(Optional.of(e));
        when(connections.existsById(id)).thenReturn(true);
    }

    private static void rejects(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ChatRejectedException.class,
                e -> assertThat(e.getMessage()).contains(code));
    }
}
