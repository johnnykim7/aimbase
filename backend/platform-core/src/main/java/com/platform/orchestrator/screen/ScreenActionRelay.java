package com.platform.orchestrator.screen;

import com.platform.config.PlatformSettingsService;
import com.platform.orchestrator.approval.ChatTurnRegistry;
import com.platform.orchestrator.approval.ChatTurnRegistry.ChatTurn;
import com.platform.orchestrator.approval.ToolApprovalGate;
import com.platform.orchestrator.approval.TurnWaiter;
import com.platform.orchestrator.stream.StreamEvent;
import com.platform.session.CancellationRegistry;
import com.platform.session.ChatRejectedException;
import com.platform.tenant.TenantContext;
import com.platform.tool.ToolResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CR-230 PRD-680, PRD-682: 화면 조작 도구 호출을 열린 대화 턴의 위젯에 넘기고, 위젯이 결과 API 로 보낸 결과를 도구 결과로 돌려준다.
 *
 * <p>동작 하나의 상태는 T1-5 「ScreenAction」(WAITING 에서 RECEIVED, TIMEOUT, CANCELLED)이고 메모리에만 둔다.
 * 대화 턴 등록부처럼 한 서버 안에서만 동작한다.
 */
@Component
public class ScreenActionRelay {

    private static final Logger log = LoggerFactory.getLogger(ScreenActionRelay.class);

    public static final String TIMEOUT_KEY = "chat.screen-action-timeout-seconds";
    public static final String MAX_ITEMS_KEY = "chat.screen-read-max-items";
    static final int TIMEOUT_DEFAULT = 15;
    static final int TIMEOUT_MIN = 5;
    static final int TIMEOUT_MAX = 25;
    static final int MAX_ITEMS_DEFAULT = 300;
    static final int MAX_ITEMS_MIN = 50;
    static final int MAX_ITEMS_MAX = 1000;

    public static final String READ = "read";
    public static final String CLICK = "click";
    public static final String TYPE = "type";
    public static final String PRESS = "press";
    public static final String HIGHLIGHT = "highlight";

    static final String DONE = "done";
    static final String FAILED = "failed";
    static final String NEEDS_APPROVAL = "needs_approval";
    private static final Set<String> STATUSES = Set.of(DONE, FAILED, NEEDS_APPROVAL);

    public static final String CODE_INVALID = "invalid_request";
    public static final String CODE_NOT_REQUESTER = "not_requester";
    public static final String CODE_CLOSED = "screen_action_closed";

    // AI 가 받는 도구 결과 문구(BIZ-330, BIZ-333, BIZ-334). 사용자 화면 문구가 아니다.
    static final String MSG_OFF = "화면 조작은 화면 조작을 켠 위젯 대화에서만 사용할 수 있습니다";
    static final String MSG_NO_RESULT = "화면 조작 결과를 받지 못했습니다";
    static final String MSG_CANCELLED = "응답이 중지되어 화면 조작을 하지 않았습니다";
    static final String MSG_REJECTED = "사용자가 누르기를 거절했습니다";
    static final String MSG_APPROVAL_TIMEOUT = "승인 시간이 지나 누르지 않았습니다";
    static final String MSG_FAILED = "화면 조작에 실패했습니다";
    static final Map<String, String> ERROR_MESSAGES = Map.of(
            "not_found", "그 번호의 요소가 화면에 없습니다. screen_read 로 다시 읽으세요",
            "disabled", "그 요소는 지금 사용할 수 없는 상태입니다",
            "not_allowed", "그 요소는 화면 조작이 허용되지 않습니다(비밀번호 필드, 파일 필드, 가린 영역)",
            "no_option", "그 선택 목록에 같은 이름의 항목이 없습니다");

    /**
     * 위젯이 승인 표시를 보고 needs_approval 을 돌려줄 수 있는 동작. 입력칸에서 Enter 를 받으면 바로 처리하는 화면이 있어
     * 누르기뿐 아니라 Enter 를 싣는 입력과 Enter 키도 묻는다(백오피스2 CR-1163 질의, 2026-12-10).
     */
    private static final Set<String> WIDGET_ASKS = Set.of(CLICK, TYPE, PRESS);

    /** 위젯에 넘기지 않는 입력. 승인은 서버가 묻는다. */
    private static final Set<String> SERVER_ONLY_ARGS = Set.of("confirm", "reason");

    /**
     * 위젯이 보낸 결과(T3-2 결과 API).
     *
     * @param status       done, failed, needs_approval
     * @param result       done 일 때 화면 상태(위치 안내는 {@code shown})
     * @param errorCode    failed 일 때 not_found, disabled, not_allowed, no_option, failed
     * @param errorMessage failed 일 때 위젯이 붙인 설명
     * @param label        needs_approval 일 때 누를 요소 이름
     */
    public record Submitted(String status, Map<String, Object> result, String errorCode, String errorMessage,
                            String label) {}

    private static final Submitted CLOSED = new Submitted(null, null, null, null, null);

    private record Pending(ChatTurn turn, String tenantId, CompletableFuture<Submitted> future) {}

    private final ChatTurnRegistry turns;
    private final ToolApprovalGate approvalGate;
    private final PlatformSettingsService settings;
    private final CancellationRegistry cancellationRegistry;
    private final Clock clock;
    private final TurnWaiter waiter;
    private final ConcurrentHashMap<UUID, Pending> pending = new ConcurrentHashMap<>();

    @Autowired
    public ScreenActionRelay(ChatTurnRegistry turns, @Lazy ToolApprovalGate approvalGate,
                             PlatformSettingsService settings, CancellationRegistry cancellationRegistry) {
        this(turns, approvalGate, settings, cancellationRegistry, Clock.systemUTC(), 1000L, 15_000L);
    }

    ScreenActionRelay(ChatTurnRegistry turns, ToolApprovalGate approvalGate, PlatformSettingsService settings,
                      CancellationRegistry cancellationRegistry, Clock clock, long sliceMillis, long keepAliveMillis) {
        this.turns = turns;
        this.approvalGate = approvalGate;
        this.settings = settings;
        this.cancellationRegistry = cancellationRegistry;
        this.clock = clock;
        this.waiter = new TurnWaiter(clock, sliceMillis, keepAliveMillis);
    }

    /** 도구 하나를 위젯에서 실행한다. 승인이 필요하면 먼저 묻는다(3.2, 3.4). */
    public ToolResult run(String sessionId, String action, Map<String, Object> input) {
        ChatTurn turn = turns.get(sessionId);
        if (turn == null || !turn.screenActions()) {
            log.info("CR-230 화면 조작을 켠 대화 턴 밖에서 불려 막음: action={}, session={}", action, sessionId);
            return ToolResult.error(MSG_OFF);
        }
        Map<String, Object> args = input == null ? Map.of() : input;
        boolean approved = false;
        if (CLICK.equals(action) && Boolean.TRUE.equals(args.get("confirm"))) {
            ToolResult missing = learnLabel(turn, args);
            if (missing != null) return missing;
            String status = approvalGate.askScreen(turn, ScreenTools.CLICK, cardInput(turn, args, null));
            if (!ChatTurnRegistry.APPROVED.equals(status)) return refusal(status);
            approved = true;
        }
        Outcome outcome = dispatch(turn, action, args, approved);
        if (outcome.submitted() != null && NEEDS_APPROVAL.equals(outcome.submitted().status())
                && WIDGET_ASKS.contains(action) && !approved) {
            String status = approvalGate.askScreen(turn, ScreenTools.CLICK,
                    cardInput(turn, args, outcome.submitted().label()));
            if (!ChatTurnRegistry.APPROVED.equals(status)) return refusal(status);
            outcome = dispatch(turn, action, args, true);
        }
        return toToolResult(turn, action, outcome);
    }

    /**
     * 결과 API. 기다리던 동작의 첫 결과만 받는다(BIZ-332). 턴을 연 주체가 아니면 관리자라도 받지 않는다.
     */
    public void submit(String actionId, Submitted submitted) {
        validate(submitted);
        UUID id;
        try {
            id = UUID.fromString(actionId);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ChatRejectedException(HttpStatus.CONFLICT, CODE_CLOSED);
        }
        Pending p = pending.get(id);
        if (p == null || !Objects.equals(p.tenantId(), TenantContext.getTenantId())) {
            throw new ChatRejectedException(HttpStatus.CONFLICT, CODE_CLOSED);
        }
        String actor = ChatTurnRegistry.currentActor();
        if (actor == null || !actor.equals(p.turn().requester())) {
            throw new ChatRejectedException(HttpStatus.FORBIDDEN, CODE_NOT_REQUESTER);
        }
        if (!p.future().complete(submitted)) {
            throw new ChatRejectedException(HttpStatus.CONFLICT, CODE_CLOSED);
        }
    }

    private record Outcome(TurnWaiter.End end, Submitted submitted) {}

    private Outcome dispatch(ChatTurn turn, String action, Map<String, Object> args, boolean approved) {
        int timeoutSeconds = clamp(settings.getInt(TIMEOUT_KEY, TIMEOUT_DEFAULT), TIMEOUT_MIN, TIMEOUT_MAX);
        int maxItems = clamp(settings.getInt(MAX_ITEMS_KEY, MAX_ITEMS_DEFAULT), MAX_ITEMS_MIN, MAX_ITEMS_MAX);
        OffsetDateTime expiresAt = OffsetDateTime.now(clock).plusSeconds(timeoutSeconds);
        UUID id = UUID.randomUUID();
        Pending p = new Pending(turn, TenantContext.getTenantId(), new CompletableFuture<>());
        pending.put(id, p);
        try {
            boolean sent = turn.send(new StreamEvent.ScreenAction(id.toString(), action, widgetArgs(args), approved,
                    maxItems, expiresAt.toString(), timeoutSeconds));
            TurnWaiter.Result<Submitted> r = sent
                    ? waiter.await(turn, p.future(), expiresAt)
                    : new TurnWaiter.Result<>(TurnWaiter.End.CANCELLED, null);
            // 마감이나 중지와 같은 순간에 온 결과는 받은 것으로 본다. 닫은 뒤 온 결과는 결과 API 가 409 로 돌려보낸다.
            if (r.end() != TurnWaiter.End.DONE && !p.future().complete(CLOSED)) {
                r = new TurnWaiter.Result<>(TurnWaiter.End.DONE, p.future().join());
            }
            log.info("CR-230 화면 조작 {}: action={}, session={}, id={}", r.end(), action, turn.sessionId(), id);
            return new Outcome(r.end(), r.value());
        } finally {
            pending.remove(id);
        }
    }

    private ToolResult toToolResult(ChatTurn turn, String action, Outcome outcome) {
        if (outcome.end() == TurnWaiter.End.TIMEOUT) return ToolResult.error(MSG_NO_RESULT);
        if (outcome.end() == TurnWaiter.End.CANCELLED) {
            cancellationRegistry.cancel(turn.cancelled());
            return ToolResult.error(MSG_CANCELLED);
        }
        Submitted s = outcome.submitted();
        if (DONE.equals(s.status())) {
            Map<String, Object> result = s.result();
            rememberLabels(turn, result);
            return ToolResult.ok(result, summary(action, result));
        }
        if (FAILED.equals(s.status())) {
            String message = ERROR_MESSAGES.get(s.errorCode());
            if (message == null) message = s.errorMessage() != null && !s.errorMessage().isBlank()
                    ? s.errorMessage() : MSG_FAILED;
            return ToolResult.error(message);
        }
        // 승인을 받은 뒤에도 승인을 요구하거나, 누르기 밖에서 승인을 요구하면 누르지 않은 것으로 본다
        return ToolResult.error(MSG_FAILED);
    }

    private static ToolResult refusal(String status) {
        return switch (status) {
            case ChatTurnRegistry.REJECTED -> ToolResult.error(MSG_REJECTED);
            case ChatTurnRegistry.TIMEOUT -> ToolResult.error(MSG_APPROVAL_TIMEOUT);
            default -> ToolResult.error(MSG_CANCELLED);
        };
    }

    /**
     * 이번 턴에 받은 화면 상태에 없는 번호면 묻기 전에 화면을 한 번 읽어 이름을 안다. 위젯은 같은 요소에 같은 번호를 붙여
     * AI 가 앞 턴에서 받은 번호로 바로 누르는데, 이름은 턴마다 새로 기억해 승인 카드에 번호가 보였다(12/07 실제 모델 확인).
     * 빠짐없이 읽은 화면에 그 번호가 없으면 없는 요소를 누를지 묻지 않고 not_found 를 준다.
     * 읽기가 오지 않으면 번호를 보인 채 묻는다.
     */
    private ToolResult learnLabel(ChatTurn turn, Map<String, Object> args) {
        String ref = args.get("ref") instanceof String r ? r : null;
        if (ref == null || turn.screenLabel(ref) != null) return null;
        Outcome read = dispatch(turn, READ, Map.of(), false);
        if (read.end() == TurnWaiter.End.CANCELLED) {
            cancellationRegistry.cancel(turn.cancelled());
            return ToolResult.error(MSG_CANCELLED);
        }
        Submitted s = read.submitted();
        if (read.end() != TurnWaiter.End.DONE || s == null || !DONE.equals(s.status())) return null;
        rememberLabels(turn, s.result());
        boolean complete = Boolean.FALSE.equals(s.result().get("truncated"));
        if (complete && turn.screenLabel(ref) == null) return ToolResult.error(ERROR_MESSAGES.get("not_found"));
        return null;
    }

    /** 승인 카드에 보일 입력. 위젯이 도구 이름으로 카드 문구를 고르고 이 값으로 줄을 채운다. */
    private static Map<String, Object> cardInput(ChatTurn turn, Map<String, Object> args, String label) {
        Map<String, Object> out = new LinkedHashMap<>();
        String ref = args.get("ref") instanceof String r ? r : null;
        String name = label != null && !label.isBlank() ? label : turn.screenLabel(ref);
        out.put("label", name != null ? name : ref);
        if (args.get("reason") instanceof String reason && !reason.isBlank()) out.put("reason", reason);
        return out;
    }

    private static Map<String, Object> widgetArgs(Map<String, Object> args) {
        Map<String, Object> out = new LinkedHashMap<>();
        args.forEach((k, v) -> {
            if (!SERVER_ONLY_ARGS.contains(k)) out.put(k, v);
        });
        return out;
    }

    private static void rememberLabels(ChatTurn turn, Map<String, Object> result) {
        if (result == null || !(result.get("items") instanceof List<?> items)) return;
        Map<String, String> labels = new LinkedHashMap<>();
        for (Object item : items) {
            if (item instanceof Map<?, ?> m && m.get("ref") instanceof String ref && m.get("label") instanceof String label) {
                labels.put(ref, label);
            }
        }
        turn.rememberScreenLabels(labels);
    }

    private static String summary(String action, Map<String, Object> result) {
        if (result == null) return "screen " + action;
        Object url = result.get("url");
        Object items = result.get("items");
        int count = items instanceof List<?> l ? l.size() : 0;
        return "screen " + action + (url != null ? " " + url : "") + (items != null ? ", " + count + " items" : "");
    }

    private static void validate(Submitted s) {
        if (s == null || s.status() == null || !STATUSES.contains(s.status())) {
            throw new ChatRejectedException(HttpStatus.BAD_REQUEST, CODE_INVALID);
        }
        if (DONE.equals(s.status()) && s.result() == null) {
            throw new ChatRejectedException(HttpStatus.BAD_REQUEST, CODE_INVALID);
        }
        if (FAILED.equals(s.status()) && (s.errorCode() == null || s.errorCode().isBlank())) {
            throw new ChatRejectedException(HttpStatus.BAD_REQUEST, CODE_INVALID);
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
