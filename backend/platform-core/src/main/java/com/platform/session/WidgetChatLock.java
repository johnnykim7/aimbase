package com.platform.session;

import com.platform.auth.UserPrincipal;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.ConnectionGroupSelector;
import com.platform.repository.ConnectionRepository;
import com.platform.tenant.TenantContext;
import com.platform.tool.ToolRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * CR-233: 위젯 토큰의 대화 연결 고정과 조회 위임 규칙(BIZ-345, BIZ-346, BIZ-350).
 *
 * <p>소비앱 서버가 토큰 발급 때 보증한 연결과 위임만 쓰게 한다. 브라우저가 보내는 대화 요청은 고칠 수 있으므로
 * 연결, 도구, 실행 방식의 상한을 토큰 쪽 값으로 정한다.
 */
@Component
public class WidgetChatLock {

    private static final Logger log = LoggerFactory.getLogger(WidgetChatLock.class);

    public static final String CONNECTION_INVALID = "widget_token_invalid:connection_id";
    public static final String USER_REF_INVALID = "widget_token_invalid:user_ref";
    public static final String DELEGATION_SHARED = "widget_token_invalid:delegation_shared";
    public static final String DELEGATION_CHAT_CONNECTION = "widget_token_invalid:delegation_chat_connection";
    public static final String DELEGATION_CONNECTION = "widget_token_invalid:delegation_connection";
    public static final String DELEGATION_VALUE = "widget_token_invalid:delegation_value";
    public static final String DELEGATION_DUPLICATE = "widget_token_invalid:delegation_duplicate";
    public static final String DELEGATION_COUNT = "widget_token_invalid:delegation_count";
    public static final String CONNECTION_NOT_ALLOWED = "widget_connection_not_allowed";
    public static final String DELEGATION_MISSING = "widget_delegation_missing";
    public static final String OVERRIDE_NOT_ALLOWED = "widget_override_not_allowed";

    /** 연결 ID 한 개의 길이와 목록 크기 상한. 허용 자료 목록(CR-206)과 같은 입력 검사 한도다 */
    public static final int CONNECTION_ID_MAX = 100;
    public static final int CONNECTION_LIST_MAX = 10;
    /** 토큰 하나의 위임 수 상한(BIZ-378) */
    public static final int DELEGATION_LIST_MAX = 10;
    /** 위임 값 길이 상한. 머리글 한 줄에 싣는 값이라 받는 서버의 머리글 한도보다 충분히 작게 둔다 */
    public static final int DELEGATION_VALUE_MAX = 512;

    /** 위임 머리글로 쓸 수 없는 이름. 인증과 요청 틀을 바꾸는 머리글이다 */
    private static final Set<String> BLOCKED_HEADER_NAMES =
            Set.of("authorization", "proxy-authorization", "cookie", "host", "content-length");
    private static final String CLI_ADAPTER = "anthropic-cli";
    private static final String CLI_ENGINE_ADAPTER_SUFFIX = "-cli";
    private static final String TOOL_MODE_AIMBASE = "AIMBASE";
    private static final String HTTP_TYPE = "HTTP";

    private final ConnectionRepository connections;
    private final ConnectionGroupSelector groups;
    private final WidgetDelegationStore delegations;
    private final ToolRegistry toolRegistry;

    public WidgetChatLock(ConnectionRepository connections, ConnectionGroupSelector groups,
                          WidgetDelegationStore delegations, @Lazy ToolRegistry toolRegistry) {
        this.connections = connections;
        this.groups = groups;
        this.delegations = delegations;
        this.toolRegistry = toolRegistry;
    }

    /** 대화에 쓸 연결 하나 또는 연결 묶음 하나. */
    public record Target(String connectionId, String connectionGroupId) {
        public boolean isGroup() {
            return connectionGroupId != null && !connectionGroupId.isBlank();
        }
    }

    /** 발급 요청이 보낸 위임 하나. */
    public record RequestedDelegation(String connectionId, String value) {
        @Override
        public String toString() {
            return "RequestedDelegation[connection=" + connectionId + "]";
        }
    }

    // ─── 토큰 발급 ───

    /** 발급 요청의 연결 고정 목록을 정리한다. 빈 값과 중복은 빼고, 남은 ID 는 모두 이 테넌트의 연결이나 묶음이어야 한다. */
    public List<String> connectionsForToken(List<String> requested) {
        if (requested == null) return List.of();
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (String raw : requested) {
            String id = ChatKeys.blankToNull(raw);
            if (id == null) continue;
            if (id.length() > CONNECTION_ID_MAX) throw badRequest(CONNECTION_INVALID);
            ids.add(id);
        }
        if (ids.size() > CONNECTION_LIST_MAX) throw badRequest(CONNECTION_INVALID);
        for (String id : ids) {
            if (!connections.existsById(id) && groups.findMemberConnectionIds(id).isEmpty()) {
                throw badRequest(CONNECTION_INVALID);
            }
        }
        return List.copyOf(ids);
    }

    /**
     * 조회 위임을 모두 검사해 서버에 두고 위임 번호를 돌려준다. 위임이 없으면 null. 하나라도 어긋나면 저장하지 않는다(BIZ-378).
     *
     * @param pinned 정리한 연결 고정 목록
     */
    public String delegationForToken(String tenantId, String userRef, String shareKey, List<String> pinned,
                                     List<RequestedDelegation> requested, long ttlSeconds) {
        if (requested == null || requested.isEmpty()) return null;
        if (userRef == null) throw badRequest(USER_REF_INVALID);
        if (shareKey != null) throw badRequest(DELEGATION_SHARED);
        if (pinned == null || pinned.isEmpty()) throw badRequest(DELEGATION_CHAT_CONNECTION);
        for (String id : pinned) {
            for (String member : membersOf(id)) {
                if (!lockable(member)) throw badRequest(DELEGATION_CHAT_CONNECTION);
            }
        }
        if (requested.size() > DELEGATION_LIST_MAX) throw badRequest(DELEGATION_COUNT);
        Set<String> targets = new HashSet<>();
        List<WidgetDelegationStore.Delegation> accepted = new ArrayList<>();
        for (RequestedDelegation r : requested) {
            String target = r == null ? null : ChatKeys.blankToNull(r.connectionId());
            if (target == null || delegationHeaderOf(target).isEmpty()) throw badRequest(DELEGATION_CONNECTION);
            if (!targets.add(target)) throw badRequest(DELEGATION_DUPLICATE);
            if (!validValue(r.value())) throw badRequest(DELEGATION_VALUE);
            accepted.add(new WidgetDelegationStore.Delegation(tenantId, userRef, target, r.value()));
        }
        try {
            return delegations.save(List.copyOf(accepted), ttlSeconds);
        } catch (IllegalStateException e) {
            throw new ChatRejectedException(HttpStatus.SERVICE_UNAVAILABLE, "widget_delegation_unavailable");
        }
    }

    /** 위임 대상 HTTP 연결의 머리글 이름. 위임 대상이 아니거나 막힌 이름이면 빈 값. http_request 도 같은 기준을 쓴다. */
    public Optional<String> delegationHeaderOf(String connectionId) {
        return connections.findById(connectionId).flatMap(WidgetChatLock::delegationHeaderOf);
    }

    public static Optional<String> delegationHeaderOf(ConnectionEntity connection) {
        if (connection == null || !HTTP_TYPE.equalsIgnoreCase(connection.getType())) return Optional.empty();
        Map<String, Object> config = connection.getConfig();
        if (config == null || !(config.get("delegation") instanceof Map<?, ?> d)) return Optional.empty();
        if (!(d.get("header") instanceof String header) || !validHeaderName(header)) return Optional.empty();
        return Optional.of(header);
    }

    /** 위임 대상 연결이 받는 방법. 칸이 없으면 GET 만(BIZ-348). */
    public static Set<String> delegationMethodsOf(ConnectionEntity connection) {
        Map<String, Object> config = connection.getConfig();
        if (config != null && config.get("delegation") instanceof Map<?, ?> d && d.get("methods") instanceof Collection<?> c) {
            Set<String> methods = new LinkedHashSet<>();
            for (Object m : c) {
                if (m instanceof String s && !s.isBlank()) methods.add(s.trim().toUpperCase(Locale.ROOT));
            }
            if (!methods.isEmpty()) return methods;
        }
        return Set.of("GET");
    }

    // ─── 대화 요청 ───

    /**
     * 토큰의 연결 고정 목록으로 대화 연결을 정한다. 목록이 없는 토큰과 로그인은 요청 그대로다.
     * 요청에 연결이 없으면 목록 첫 값, 목록 밖이면 403.
     */
    public Target pin(String connectionId, String connectionGroupId) {
        List<String> pinned = ChatOwner.currentConnectionIds();
        Target requested = new Target(ChatKeys.blankToNull(connectionId), ChatKeys.blankToNull(connectionGroupId));
        if (pinned.isEmpty()) return requested;
        if (requested.isGroup()) {
            if (!pinned.contains(requested.connectionGroupId())) throw forbidden();
            return requested;
        }
        if (requested.connectionId() != null) {
            if (!pinned.contains(requested.connectionId())) throw forbidden();
            return requested;
        }
        String first = pinned.get(0);
        return connections.existsById(first) ? new Target(first, null) : new Target(null, first);
    }

    /** 지금 요청이 조회 위임 토큰인지. */
    public boolean delegated() {
        return ChatOwner.currentDelegationId() != null;
    }

    /**
     * 위임 토큰은 도구 방식과 작업 폴더를 받지 않는다(BIZ-350). 도구 켜기는 받는다. 위임 대화는 서버가 도구를 켜고
     * 싣는 도구는 {@link #capTools} 가 연결 상한 안으로 좁힌다.
     */
    public void requireNoOverrides(String toolMode, String workingDirectory) {
        if (!delegated()) return;
        if (ChatKeys.blankToNull(toolMode) != null || ChatKeys.blankToNull(workingDirectory) != null) {
            throw badRequest(OVERRIDE_NOT_ALLOWED);
        }
    }

    /**
     * 이번 질문의 위임을 대화 세션에 묶는다(BIZ-347). 위임 토큰은 위임이 서버에 없으면 401 이고 대화를 열지 않는다.
     * 위임이 없는 위젯 토큰은 앞선 위임 토큰이 남긴 묶음을 지운다. 이 지우기는 위임을 쓰지 않는 소비앱에도 도므로
     * Redis 가 멈춰도 그 대화를 막지 않는다.
     *
     * @param tools 이 대화가 쓸 수 있는 도구. 위임 토큰이면 {@link #capTools} 가 정한 허용 목록을 넘긴다(BIZ-350)
     */
    public void bindTurn(String sessionId, List<String> tools) {
        UserPrincipal principal = ChatOwner.currentPrincipal();
        if (!ChatOwner.isWidget(principal) || sessionId == null || sessionId.isBlank()) return;
        String tenantId = TenantContext.getTenantId();
        String delegationId = ChatOwner.delegationIdOf(principal);
        if (delegationId == null) {
            try {
                delegations.unbindSession(tenantId, sessionId);
            } catch (RuntimeException e) {
                log.warn("[CR-233] 위임 묶음을 지우지 못했다 session={}: {}", sessionId, e.getClass().getSimpleName());
            }
            return;
        }
        if (!delegations.bindSession(tenantId, sessionId, delegationId, tools)) {
            throw new ChatRejectedException(HttpStatus.UNAUTHORIZED, DELEGATION_MISSING);
        }
    }

    /**
     * 위임 토큰 대화의 도구 상한. 연결이면 그 연결의 노출 도구, 묶음이면 구성원 모두에 있는 노출 도구(BIZ-350).
     * 위임 토큰이 아니면 null(상한 없음).
     */
    public List<String> toolCeiling(Target target) {
        if (!delegated()) return null;
        List<String> ids = target.isGroup() ? membersOf(target.connectionGroupId())
                : target.connectionId() != null ? List.of(target.connectionId()) : List.of();
        List<String> ceiling = null;
        for (String id : ids) {
            List<String> exposed = connections.findById(id).map(WidgetChatLock::exposedTools).orElse(List.of());
            if (ceiling == null) {
                ceiling = new ArrayList<>(exposed);
            } else {
                ceiling.retainAll(exposed);
            }
        }
        return ceiling == null ? List.of() : List.copyOf(ceiling);
    }

    /** 위임 대화의 도구 고르기 칸. allowedTools 는 비지 않는다(비면 모든 도구가 열리는 규칙이라). */
    public record ToolCap(List<String> allowedTools, List<String> excludeTools) {}

    /**
     * 위임 토큰 대화의 도구 고르기 칸을 정한다. 위임 토큰이 아니면 null(요청 그대로).
     *
     * <p>허용 목록은 요청 목록과 상한을 함께 만족하는 것이다. 이 요청에 붙이는 도구(계산, 파일 만들기, 화면 조작)는
     * 허용 목록과 상관없이 붙고 제외 목록만 보므로, 상한 밖의 등록된 도구를 모두 제외 목록에 넣는다(BIZ-350).
     * 함께 만족하는 도구가 없으면 400 이다.
     */
    public ToolCap capTools(Target target, List<String> requestedAllowed, List<String> requestedExclude) {
        List<String> ceiling = toolCeiling(target);
        if (ceiling == null) return null;
        List<String> allowed;
        if (requestedAllowed == null || requestedAllowed.isEmpty()) {
            allowed = ceiling;
        } else {
            allowed = new ArrayList<>(requestedAllowed);
            allowed.retainAll(ceiling);
        }
        if (allowed.isEmpty()) throw badRequest(OVERRIDE_NOT_ALLOWED);
        LinkedHashSet<String> exclude = new LinkedHashSet<>();
        if (requestedExclude != null) exclude.addAll(requestedExclude);
        for (String name : toolRegistry.getRegisteredToolNames()) {
            if (!ceiling.contains(name)) exclude.add(name);
        }
        return new ToolCap(List.copyOf(allowed), List.copyOf(exclude));
    }

    // ─── 내부 ───

    private List<String> membersOf(String id) {
        if (connections.existsById(id)) return List.of(id);
        return groups.findMemberConnectionIds(id).orElse(List.of());
    }

    /** 위임 대화에 쓸 수 있는 연결: API 연결이거나 AIMBASE 방식 Claude CLI 연결이고 노출 도구가 있다. */
    private boolean lockable(String connectionId) {
        Optional<ConnectionEntity> found = connections.findById(connectionId);
        if (found.isEmpty()) return false;
        ConnectionEntity c = found.get();
        if (exposedTools(c).isEmpty()) return false;
        String adapter = c.getAdapter() == null ? "" : c.getAdapter().trim().toLowerCase(Locale.ROOT);
        if (CLI_ADAPTER.equals(adapter)) {
            Object mode = c.getConfig() == null ? null : c.getConfig().get("tool_mode");
            return mode instanceof String m && TOOL_MODE_AIMBASE.equalsIgnoreCase(m.trim());
        }
        // 다른 CLI 엔진(Codex 등)은 도구 방식 잠금을 확인할 수 없어 받지 않는다
        return !adapter.endsWith(CLI_ENGINE_ADAPTER_SUFFIX);
    }

    static List<String> exposedTools(ConnectionEntity c) {
        Object raw = c.getConfig() == null ? null : c.getConfig().get("exposed_tools");
        List<String> out = new ArrayList<>();
        if (raw instanceof Collection<?> list) {
            for (Object o : list) {
                if (o instanceof String s && !s.isBlank()) out.add(s.trim());
            }
        } else if (raw instanceof String s) {
            for (String part : s.split(",")) {
                if (!part.isBlank()) out.add(part.trim());
            }
        }
        return out;
    }

    private static boolean validHeaderName(String header) {
        if (header.isBlank() || BLOCKED_HEADER_NAMES.contains(header.trim().toLowerCase(Locale.ROOT))) return false;
        return header.chars().allMatch(ch -> ch > 0x20 && ch < 0x7F && ch != ':');
    }

    private static boolean validValue(String value) {
        if (value == null || value.isEmpty() || value.length() > DELEGATION_VALUE_MAX) return false;
        return value.chars().allMatch(ch -> ch >= 0x21 && ch <= 0x7E);
    }

    private static ChatRejectedException badRequest(String code) {
        return new ChatRejectedException(HttpStatus.BAD_REQUEST, code);
    }

    private static ChatRejectedException forbidden() {
        return new ChatRejectedException(HttpStatus.FORBIDDEN, CONNECTION_NOT_ALLOWED);
    }
}
