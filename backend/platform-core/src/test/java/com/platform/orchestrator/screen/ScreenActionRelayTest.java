package com.platform.orchestrator.screen;

import com.platform.config.PlatformSettingsService;
import com.platform.llm.adapter.RequestContext;
import com.platform.orchestrator.approval.ChatTurnRegistry;
import com.platform.orchestrator.approval.ChatTurnRegistry.ChatTurn;
import com.platform.orchestrator.approval.ToolApprovalGate;
import com.platform.orchestrator.stream.StreamEvent;
import com.platform.session.CancellationRegistry;
import com.platform.session.ChatRejectedException;
import com.platform.tenant.TenantContext;
import com.platform.tool.ToolResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-230 TC-CHT-191 ~ 197: 화면 조작 지시를 위젯에 넘기고 결과를 도구 결과로 돌려준다. */
class ScreenActionRelayTest {

    private static final String SESSION = "sess-1";
    private static final String TENANT = "t1";
    private static final String USER = "user-a";

    /** 시험이 앞당길 수 있는 시계. 마감과 연결 확인 간격을 실제로 기다리지 않게 한다. */
    static final class MovableClock extends Clock {
        private volatile Instant now = Instant.parse("2026-12-06T08:00:00Z");
        void advanceSeconds(long s) { now = now.plusSeconds(s); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private ChatTurnRegistry turns;
    private ToolApprovalGate gate;
    private PlatformSettingsService settings;
    private CancellationRegistry cancellation;
    private MovableClock clock;
    private ScreenActionRelay relay;
    private final List<StreamEvent> events = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        turns = new ChatTurnRegistry();
        gate = mock(ToolApprovalGate.class);
        settings = mock(PlatformSettingsService.class);
        cancellation = new CancellationRegistry();
        clock = new MovableClock();
        when(settings.getInt(eq(ScreenActionRelay.TIMEOUT_KEY), anyInt())).thenReturn(15);
        when(settings.getInt(eq(ScreenActionRelay.MAX_ITEMS_KEY), anyInt())).thenReturn(300);
        relay = new ScreenActionRelay(turns, gate, settings, cancellation, clock, 5L, 15_000L);
        TenantContext.setTenantId(TENANT);
        RequestContext.setUserRef(USER);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        RequestContext.clear();
        SecurityContextHolder.clearContext();
    }

    private ChatTurn openTurn(boolean screenActions) {
        return openTurn(screenActions, events::add);
    }

    private ChatTurn openTurn(boolean screenActions, Consumer<StreamEvent> sink) {
        AtomicBoolean token = cancellation.register(SESSION);
        return turns.open(SESSION, USER, sink, token, screenActions);
    }

    /** 도구는 응답을 흘리는 스레드에서 돈다. 테넌트를 그 스레드에 다시 싣는다. */
    private CompletableFuture<ToolResult> runAsync(String action, Map<String, Object> input) {
        return CompletableFuture.supplyAsync(() -> {
            TenantContext.setTenantId(TENANT);
            try {
                return relay.run(SESSION, action, input);
            } finally {
                TenantContext.clear();
            }
        });
    }

    private StreamEvent.ScreenAction awaitAction(int nth) throws Exception {
        for (int i = 0; i < 400; i++) {
            List<StreamEvent.ScreenAction> sent = actions();
            if (sent.size() >= nth) return sent.get(nth - 1);
            Thread.sleep(5);
        }
        throw new AssertionError("screen_action " + nth + " 번째가 오지 않음");
    }

    private List<StreamEvent.ScreenAction> actions() {
        List<StreamEvent.ScreenAction> out = new ArrayList<>();
        for (StreamEvent e : events) {
            if (e instanceof StreamEvent.ScreenAction a) out.add(a);
        }
        return out;
    }

    private static ScreenActionRelay.Submitted done(Map<String, Object> result) {
        return new ScreenActionRelay.Submitted("done", result, null, null, null);
    }

    private static ScreenActionRelay.Submitted failed(String code, String message) {
        return new ScreenActionRelay.Submitted("failed", null, code, message, null);
    }

    private static Map<String, Object> screen() {
        return Map.of("url", "/oms/orders", "title", "주문 관리",
                "items", List.of(Map.of("ref", "e17", "role", "button", "label", "조회")),
                "truncated", false);
    }

    private static HttpStatus statusOf(Throwable t) {
        return ((ChatRejectedException) t).getStatus();
    }

    // ── TC-CHT-191 열린 턴 밖 호출 ──

    @Test
    @DisplayName("TC-CHT-191 열린 턴이 없거나 화면 조작을 켜지 않은 턴이거나 세션이 없으면 실행하지 않는다")
    void outsideScreenTurn_refused() {
        assertThat(relay.run(SESSION, ScreenActionRelay.READ, Map.of()).summary())
                .isEqualTo(ScreenActionRelay.MSG_OFF);

        openTurn(false);
        ToolResult off = relay.run(SESSION, ScreenActionRelay.READ, Map.of());
        ToolResult noSession = relay.run(null, ScreenActionRelay.READ, Map.of());

        assertThat(off.success()).isFalse();
        assertThat(off.summary()).isEqualTo(ScreenActionRelay.MSG_OFF);
        assertThat(noSession.summary()).isEqualTo(ScreenActionRelay.MSG_OFF);
        assertThat(events).isEmpty();
    }

    // ── TC-CHT-192 동작 보내고 결과 받기 ──

    @Test
    @DisplayName("TC-CHT-192 누르기를 위젯에 보내고 받은 화면 상태를 도구 결과로 준다")
    void click_sendsActionAndReturnsScreen() throws Exception {
        openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e17", "reason", "조회"));

        StreamEvent.ScreenAction sent = awaitAction(1);
        assertThat(UUID.fromString(sent.actionId())).isNotNull();
        assertThat(sent.action()).isEqualTo("click");
        assertThat(sent.args()).containsExactlyEntriesOf(Map.of("ref", "e17"));
        assertThat(sent.approved()).isFalse();
        assertThat(sent.maxItems()).isEqualTo(300);
        assertThat(sent.timeoutSeconds()).isEqualTo(15);
        assertThat(OffsetDateTime.parse(sent.expiresAt()))
                .isEqualTo(OffsetDateTime.parse("2026-12-06T08:00:15Z"));
        assertThat(sent.expiresAt()).endsWith("Z");

        relay.submit(sent.actionId(), done(screen()));

        ToolResult result = call.get(2, TimeUnit.SECONDS);
        assertThat(result.success()).isTrue();
        assertThat(result.output()).isEqualTo(screen());
        verify(gate, never()).askScreen(any(), any(), any());
    }

    @Test
    @DisplayName("TC-CHT-192 마감과 요소 개수 설정이 범위 밖이면 범위 끝으로 맞춘다")
    void settings_clamped() throws Exception {
        when(settings.getInt(eq(ScreenActionRelay.TIMEOUT_KEY), anyInt())).thenReturn(99);
        when(settings.getInt(eq(ScreenActionRelay.MAX_ITEMS_KEY), anyInt())).thenReturn(1);
        openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());

        StreamEvent.ScreenAction sent = awaitAction(1);
        assertThat(sent.timeoutSeconds()).isEqualTo(25);
        assertThat(sent.maxItems()).isEqualTo(50);
        relay.submit(sent.actionId(), done(screen()));
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    // ── TC-CHT-193 실패 코드 문장 ──

    @Test
    @DisplayName("IT-42-010 3 TC-CHT-193 위젯의 실패 코드를 AI 가 읽을 문장으로 바꿔 도구 오류로 준다")
    void failureCodes_mapped() throws Exception {
        openTurn(true);
        Map<String, String> expected = Map.of(
                "not_found", "그 번호의 요소가 화면에 없습니다. screen_read 로 다시 읽으세요",
                "disabled", ScreenActionRelay.ERROR_MESSAGES.get("disabled"),
                "not_allowed", ScreenActionRelay.ERROR_MESSAGES.get("not_allowed"),
                "no_option", ScreenActionRelay.ERROR_MESSAGES.get("no_option"),
                "failed", "x");
        int nth = 0;
        for (Map.Entry<String, String> e : expected.entrySet()) {
            CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e9"));
            StreamEvent.ScreenAction sent = awaitAction(++nth);
            relay.submit(sent.actionId(), failed(e.getKey(), "x"));
            ToolResult result = call.get(2, TimeUnit.SECONDS);
            assertThat(result.success()).as(e.getKey()).isFalse();
            assertThat(result.summary()).as(e.getKey()).isEqualTo(e.getValue());
        }
    }

    // ── TC-CHT-194 마감과 중지 ──

    @Test
    @DisplayName("IT-42-009 3 TC-CHT-194 결과 없이 마감이 지나면 결과를 받지 못했다는 도구 오류를 주고 뒤늦은 결과는 받지 않는다")
    void timeout_noResult() throws Exception {
        ChatTurn turn = openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());
        StreamEvent.ScreenAction sent = awaitAction(1);

        clock.advanceSeconds(16);

        ToolResult result = call.get(2, TimeUnit.SECONDS);
        assertThat(result.summary()).isEqualTo(ScreenActionRelay.MSG_NO_RESULT);
        assertThat(turn.cancelled().get()).isFalse();
        assertThatThrownBy(() -> relay.submit(sent.actionId(), done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT))
                .hasMessage(ScreenActionRelay.CODE_CLOSED);
    }

    @Test
    @DisplayName("TC-CHT-194 기다리는 중 응답을 중지하면 기다림을 닫고 턴을 끝낸다")
    void userCancel_endsTurn() throws Exception {
        ChatTurn turn = openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());
        awaitAction(1);

        cancellation.cancel(SESSION);

        ToolResult result = call.get(2, TimeUnit.SECONDS);
        assertThat(result.summary()).isEqualTo(ScreenActionRelay.MSG_CANCELLED);
        assertThat(turn.cancelled().get()).isTrue();
    }

    @Test
    @DisplayName("IT-42-012 1 TC-CHT-194 기다리는 중 스트림이 끊기면 기다림을 닫고 턴을 끝낸다")
    void streamLost_endsTurn() throws Exception {
        when(settings.getInt(eq(ScreenActionRelay.TIMEOUT_KEY), anyInt())).thenReturn(25);
        ChatTurn turn = openTurn(true, e -> {
            if (e instanceof StreamEvent.KeepAlive k) k.lost().set(true);
            events.add(e);
        });
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());
        StreamEvent.ScreenAction sent = awaitAction(1);

        clock.advanceSeconds(15);

        ToolResult result = call.get(2, TimeUnit.SECONDS);
        assertThat(result.summary()).isEqualTo(ScreenActionRelay.MSG_CANCELLED);
        assertThat(turn.cancelled().get()).isTrue();
        assertThatThrownBy(() -> relay.submit(sent.actionId(), done(screen())))
                .hasMessage(ScreenActionRelay.CODE_CLOSED);
    }

    // ── TC-CHT-195 결과 API ──

    @Test
    @DisplayName("IT-42-012 2 TC-CHT-195 같은 동작의 결과는 처음 하나만 받고 두 번째는 409 이다")
    void submit_onlyOnce() throws Exception {
        openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());
        StreamEvent.ScreenAction sent = awaitAction(1);

        relay.submit(sent.actionId(), done(screen()));
        assertThatThrownBy(() -> relay.submit(sent.actionId(), done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT))
                .hasMessage(ScreenActionRelay.CODE_CLOSED);
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    @Test
    @DisplayName("IT-42-012 2 TC-CHT-195 두 결과가 동시에 오면 하나만 받는다")
    void submit_concurrent_oneWins() throws Exception {
        openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());
        StreamEvent.ScreenAction sent = awaitAction(1);

        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<Boolean>> posts = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            posts.add(CompletableFuture.supplyAsync(() -> {
                TenantContext.setTenantId(TENANT);
                RequestContext.setUserRef(USER);
                try {
                    start.await();
                    relay.submit(sent.actionId(), done(screen()));
                    return true;
                } catch (ChatRejectedException e) {
                    return false;
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                } finally {
                    TenantContext.clear();
                    RequestContext.clear();
                }
            }));
        }
        start.countDown();

        long accepted = posts.stream().map(CompletableFuture::join).filter(Boolean::booleanValue).count();
        assertThat(accepted).isEqualTo(1);
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-195 턴을 연 사람이 아니면 관리자라도 403 이고, 다른 테넌트와 없는 번호는 409 다")
    void submit_rejectsOthers() throws Exception {
        openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.READ, Map.of());
        StreamEvent.ScreenAction sent = awaitAction(1);

        RequestContext.setUserRef("user-b");
        assertThatThrownBy(() -> relay.submit(sent.actionId(), done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.FORBIDDEN))
                .hasMessage(ScreenActionRelay.CODE_NOT_REQUESTER);
        RequestContext.clear();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        assertThatThrownBy(() -> relay.submit(sent.actionId(), done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.FORBIDDEN));
        SecurityContextHolder.clearContext();

        RequestContext.setUserRef(USER);
        TenantContext.setTenantId("t2");
        assertThatThrownBy(() -> relay.submit(sent.actionId(), done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT));
        TenantContext.setTenantId(TENANT);
        assertThatThrownBy(() -> relay.submit(UUID.randomUUID().toString(), done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> relay.submit("not-a-uuid", done(screen())))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.CONFLICT));

        relay.submit(sent.actionId(), done(screen()));
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-195 모르는 상태, 결과 없는 done, 코드 없는 failed 는 400 이다")
    void submit_invalidBody() {
        String id = UUID.randomUUID().toString();
        for (ScreenActionRelay.Submitted bad : List.of(
                new ScreenActionRelay.Submitted("x", screen(), null, null, null),
                new ScreenActionRelay.Submitted("done", null, null, null, null),
                new ScreenActionRelay.Submitted("failed", null, null, "x", null))) {
            assertThatThrownBy(() -> relay.submit(id, bad))
                    .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.BAD_REQUEST))
                    .hasMessage(ScreenActionRelay.CODE_INVALID);
        }
        assertThatThrownBy(() -> relay.submit(id, null))
                .satisfies(t -> assertThat(statusOf(t)).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    // ── TC-CHT-196 AI 가 승인 요청 ──

    @Test
    @DisplayName("TC-CHT-196 confirm 이 참이면 위젯에 보내기 전에 묻고 승인되면 approved 참으로 보낸다")
    void confirm_approved() throws Exception {
        ChatTurn turn = openTurn(true);
        turn.rememberScreenLabels(Map.of("e39", "취소 요청"));
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.APPROVED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK,
                Map.of("ref", "e39", "confirm", true, "reason", "주문을 취소합니다"));

        StreamEvent.ScreenAction sent = awaitAction(1);
        assertThat(sent.approved()).isTrue();
        assertThat(sent.args()).containsOnlyKeys("ref");
        verify(gate).askScreen(turn, ScreenTools.CLICK, Map.of("label", "취소 요청", "reason", "주문을 취소합니다"));

        relay.submit(sent.actionId(), done(screen()));
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-196 승인 카드에는 마지막 화면 상태의 요소 이름을 보인다")
    void confirm_cardUsesLastLabel() throws Exception {
        ChatTurn turn = openTurn(true);
        turn.rememberScreenLabels(Map.of("e39", "취소 요청"));
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.REJECTED);

        relay.run(SESSION, ScreenActionRelay.CLICK, Map.of("ref", "e39", "confirm", true));

        verify(gate).askScreen(turn, ScreenTools.CLICK, Map.of("label", "취소 요청"));
        assertThat(actions()).isEmpty();
    }

    private static Map<String, Object> screenWith(String ref, String label, boolean truncated) {
        return Map.of("url", "/oms/orders", "title", "주문 관리",
                "items", List.of(Map.of("ref", ref, "role", "button", "label", label)),
                "truncated", truncated);
    }

    @Test
    @DisplayName("TC-CHT-196 이번 턴에 읽지 않은 번호면 묻기 전에 화면을 읽어 그 이름을 승인 카드에 보인다")
    void confirm_unknownRef_readsFirst() throws Exception {
        ChatTurn turn = openTurn(true);
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.APPROVED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e11", "confirm", true));

        StreamEvent.ScreenAction read = awaitAction(1);
        assertThat(read.action()).isEqualTo(ScreenActionRelay.READ);
        verify(gate, never()).askScreen(any(), any(), any());
        relay.submit(read.actionId(), done(screenWith("e11", "저장", false)));

        StreamEvent.ScreenAction click = awaitAction(2);
        assertThat(click.action()).isEqualTo(ScreenActionRelay.CLICK);
        assertThat(click.approved()).isTrue();
        verify(gate).askScreen(turn, ScreenTools.CLICK, Map.of("label", "저장"));
        relay.submit(click.actionId(), done(screen()));
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-196 빠짐없이 읽은 화면에 그 번호가 없으면 묻지 않고 not_found 문장을 준다")
    void confirm_refGone_notFoundWithoutAsking() throws Exception {
        openTurn(true);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e11", "confirm", true));

        relay.submit(awaitAction(1).actionId(), done(screenWith("e17", "조회", false)));

        ToolResult result = call.get(2, TimeUnit.SECONDS);
        assertThat(result.success()).isFalse();
        assertThat(result.summary()).isEqualTo(ScreenActionRelay.ERROR_MESSAGES.get("not_found"));
        verify(gate, never()).askScreen(any(), any(), any());
        assertThat(actions()).hasSize(1);
    }

    @Test
    @DisplayName("TC-CHT-196 다 담지 못한 화면에 그 번호가 없으면 번호를 보인 채 묻는다")
    void confirm_refNotInTruncated_asksWithRef() throws Exception {
        ChatTurn turn = openTurn(true);
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.REJECTED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e11", "confirm", true));

        relay.submit(awaitAction(1).actionId(), done(screenWith("e17", "조회", true)));

        assertThat(call.get(2, TimeUnit.SECONDS).summary()).isEqualTo(ScreenActionRelay.MSG_REJECTED);
        verify(gate).askScreen(turn, ScreenTools.CLICK, Map.of("label", "e11"));
    }

    @Test
    @DisplayName("TC-CHT-196 거절, 시간 지남, 중지면 위젯에 보내지 않고 그 문장을 준다")
    void confirm_notApproved() {
        ChatTurn turn = openTurn(true);
        turn.rememberScreenLabels(Map.of("e39", "취소 요청"));
        Map<String, String> expected = Map.of(
                ChatTurnRegistry.REJECTED, ScreenActionRelay.MSG_REJECTED,
                ChatTurnRegistry.TIMEOUT, ScreenActionRelay.MSG_APPROVAL_TIMEOUT,
                ChatTurnRegistry.CANCELLED, ScreenActionRelay.MSG_CANCELLED);
        for (Map.Entry<String, String> e : expected.entrySet()) {
            when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(e.getKey());
            ToolResult result = relay.run(SESSION, ScreenActionRelay.CLICK, Map.of("ref", "e39", "confirm", true));
            assertThat(result.summary()).as(e.getKey()).isEqualTo(e.getValue());
        }
        assertThat(actions()).isEmpty();
    }

    // ── TC-CHT-197 요소 표시 승인 ──

    @Test
    @DisplayName("IT-42-005 3 TC-CHT-197 위젯이 needs_approval 을 돌려주면 묻고 승인되면 새 동작 번호로 approved 참을 다시 보낸다")
    void needsApproval_approved_resends() throws Exception {
        ChatTurn turn = openTurn(true);
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.APPROVED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e40"));

        StreamEvent.ScreenAction first = awaitAction(1);
        assertThat(first.approved()).isFalse();
        relay.submit(first.actionId(), new ScreenActionRelay.Submitted("needs_approval", null, null, null, "저장"));

        StreamEvent.ScreenAction second = awaitAction(2);
        assertThat(second.actionId()).isNotEqualTo(first.actionId());
        assertThat(second.approved()).isTrue();
        assertThat(second.args()).isEqualTo(first.args());
        verify(gate).askScreen(turn, ScreenTools.CLICK, Map.of("label", "저장"));

        relay.submit(second.actionId(), done(screen()));
        assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-197 요소 표시 승인을 거절하면 다시 보내지 않고 거절 문장을 준다")
    void needsApproval_rejected() throws Exception {
        ChatTurn turn = openTurn(true);
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.REJECTED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e40"));

        StreamEvent.ScreenAction first = awaitAction(1);
        relay.submit(first.actionId(), new ScreenActionRelay.Submitted("needs_approval", null, null, null, "저장"));

        assertThat(call.get(2, TimeUnit.SECONDS).summary()).isEqualTo(ScreenActionRelay.MSG_REJECTED);
        assertThat(actions()).hasSize(1);
    }

    @Test
    @DisplayName("TC-CHT-197 승인을 받고 보낸 누르기에 다시 needs_approval 이 오면 누르지 않은 것으로 본다")
    void needsApproval_afterApproval_failed() throws Exception {
        ChatTurn turn = openTurn(true);
        turn.rememberScreenLabels(Map.of("e40", "저장"));
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.APPROVED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.CLICK, Map.of("ref", "e40", "confirm", true));

        StreamEvent.ScreenAction sent = awaitAction(1);
        relay.submit(sent.actionId(), new ScreenActionRelay.Submitted("needs_approval", null, null, null, "저장"));

        assertThat(call.get(2, TimeUnit.SECONDS).summary()).isEqualTo(ScreenActionRelay.MSG_FAILED);
        assertThat(actions()).hasSize(1);
    }

    @Test
    @DisplayName("TC-CHT-211 Enter 를 싣는 입력과 Enter 키가 needs_approval 을 돌려주면 누르기 카드로 묻고 승인되면 approved 참으로 다시 보낸다")
    void needsApproval_enter_typeAndPress() throws Exception {
        ChatTurn turn = openTurn(true);
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.APPROVED);
        for (String action : new String[] {ScreenActionRelay.TYPE, ScreenActionRelay.PRESS}) {
            int before = actions().size();
            Map<String, Object> args = ScreenActionRelay.TYPE.equals(action)
                    ? Map.of("ref", "e41", "text", "A-1", "submit", true)
                    : Map.of("ref", "e41", "key", "Enter");
            CompletableFuture<ToolResult> call = runAsync(action, args);

            StreamEvent.ScreenAction first = awaitAction(before + 1);
            assertThat(first.approved()).isFalse();
            relay.submit(first.actionId(),
                    new ScreenActionRelay.Submitted("needs_approval", null, null, null, "위치 (Enter)"));

            StreamEvent.ScreenAction second = awaitAction(before + 2);
            assertThat(second.approved()).isTrue();
            assertThat(second.args()).isEqualTo(first.args());
            relay.submit(second.actionId(), done(screen()));
            assertThat(call.get(2, TimeUnit.SECONDS).success()).isTrue();
        }
        verify(gate, times(2)).askScreen(turn, ScreenTools.CLICK, Map.of("label", "위치 (Enter)"));
    }

    @Test
    @DisplayName("TC-CHT-211 Enter 승인을 거절하면 다시 보내지 않고 거절 문장을 준다")
    void needsApproval_enter_rejected() throws Exception {
        ChatTurn turn = openTurn(true);
        when(gate.askScreen(eq(turn), eq(ScreenTools.CLICK), any())).thenReturn(ChatTurnRegistry.REJECTED);
        CompletableFuture<ToolResult> call = runAsync(ScreenActionRelay.PRESS, Map.of("ref", "e41", "key", "Enter"));

        StreamEvent.ScreenAction first = awaitAction(1);
        relay.submit(first.actionId(), new ScreenActionRelay.Submitted("needs_approval", null, null, null, "위치 (Enter)"));

        assertThat(call.get(2, TimeUnit.SECONDS).summary()).isEqualTo(ScreenActionRelay.MSG_REJECTED);
        assertThat(actions()).hasSize(1);
    }
}
