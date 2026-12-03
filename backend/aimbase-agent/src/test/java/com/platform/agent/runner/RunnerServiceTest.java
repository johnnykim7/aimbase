package com.platform.agent.runner;

import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliCommandBuilder;
import com.platform.runner.claudecli.ClaudeCliWorker;
import com.platform.runner.claudecli.ClaudeCliWorkerPool;
import com.platform.tool.SkillRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-109: turn 예외(특히 turn timeout) 시 Worker 가 정리되어 좀비 CLI 프로세스가 누수되지 않는지 검증.
 */
class RunnerServiceTest {

    private ClaudeCliWorkerPool pool;
    private ClaudeCliWorker worker;
    private RunnerService service;

    @BeforeEach
    void setUp() {
        pool = mock(ClaudeCliWorkerPool.class);
        worker = mock(ClaudeCliWorker.class);
        service = new RunnerService(pool, "claude-sonnet-4-5");
        // RunnerService 가 부르는 12-인자 오버로드(CR-217 도구 토큰까지)를 정확히 타겟. doReturn 으로 오버로드 모호성 회피.
        org.mockito.Mockito.doReturn(worker).when(pool).getOrCreateMain(
                anyString(), nullable(String.class), nullable(String.class),
                nullable(String.class), nullable(ClaudeCliCommandBuilder.ToolMode.class),
                ArgumentMatchers.<List<String>>any(), nullable(String.class), anyBoolean(),
                ArgumentMatchers.<List<SkillRef>>any(), nullable(String.class), ArgumentMatchers.<List<String>>any(), nullable(String.class));
        // 풀이 돌려주는 워커는 새로 띄운 것으로 본다(첫 턴).
        when(worker.claimFirstTurn()).thenReturn(true);
    }

    private static LLMRequest request(String runId) {
        return new LLMRequest(
                "claude-sonnet-4-5",
                List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "안녕")),
                null, ModelConfig.defaults(), false, runId);
    }

    @Test
    @DisplayName("CR-109: 첫 턴 timeout 예외 시 shutdownForRun 호출 — 좀비 워커 정리")
    void firstTurnTimeoutClosesWorker() {
        when(worker.turnFirst(any(), any(), any()))
                .thenThrow(new RuntimeException("turn timeout after 300s"));

        assertThatThrownBy(() -> service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE,
                null, null))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("timeout");

        // 핵심: 예외 시 워커 정리를 위한 shutdownForRun 호출
        verify(pool, times(1)).shutdownForRun("run-1");
    }

    @Test
    @DisplayName("CR-109: timeout 후 같은 runId 재호출은 다시 첫 턴 경로로 재진입(마커 회수 → 재시도 가능)")
    void retryAfterTimeoutReinitializes() {
        // 1차 turnFirst → 예외, 2차 turnFirst → 정상. 연속 스텁으로 호출 회차별 동작 지정.
        LLMResponse ok = new LLMResponse(
                "run-1", "claude-sonnet-4-5",
                List.of(new com.platform.llm.model.ContentBlock.Text("ok")),
                List.of(), new com.platform.llm.model.TokenUsage(0, 0),
                LLMResponse.FinishReason.END, 1L, 0.0);
        when(worker.turnFirst(any(), any(), any()))
                .thenThrow(new RuntimeException("turn timeout after 300s"))
                .thenReturn(ok);

        // 1차: timeout → 정리
        assertThatThrownBy(() -> service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE,
                null, null))
                .isInstanceOf(RuntimeException.class);
        verify(pool, times(1)).shutdownForRun("run-1");

        // 2차: 정리 뒤 새로 뜬 워커라 다시 turnFirst(첫 턴) 경로로 진입해 정상 응답
        LLMResponse resp = service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null);
        verify(worker, times(2)).turnFirst(any(), any(), any());
        assertThatNoException(resp);
    }

    @Test
    @DisplayName("CR-109: 정상 완료 시에는 shutdownForRun 호출 안 함 (정리는 run 종료 훅 책임)")
    void happyPathDoesNotShutdown() {
        LLMResponse ok = new LLMResponse(
                "run-1", "claude-sonnet-4-5",
                List.of(new com.platform.llm.model.ContentBlock.Text("ok")),
                List.of(), new com.platform.llm.model.TokenUsage(0, 0),
                LLMResponse.FinishReason.END, 1L, 0.0);
        when(worker.turnFirst(any(), any(), any())).thenReturn(ok);

        service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null);

        verify(pool, times(0)).shutdownForRun(eq("run-1"));
    }

    @Test
    @DisplayName("CR-147: 요청의 스킬 지정이 메인 워커 기동에 그대로 넘어간다")
    void skillSetReachesWorkerPool() {
        LLMResponse ok = new LLMResponse(
                "run-1", "claude-sonnet-4-5",
                List.of(new com.platform.llm.model.ContentBlock.Text("ok")),
                List.of(), new com.platform.llm.model.TokenUsage(0, 0),
                LLMResponse.FinishReason.END, 1L, 0.0);
        when(worker.turnFirst(any(), any(), any())).thenReturn(ok);
        List<SkillRef> pins = List.of(new SkillRef("ax-proposal", "tenant", 1));

        service.chat(request("run-1").withSkillSet(pins), ClaudeCliCommandBuilder.ToolMode.NATIVE, null, null);

        verify(pool).getOrCreateMain(eq("run-1"), nullable(String.class), nullable(String.class),
                nullable(String.class), eq(ClaudeCliCommandBuilder.ToolMode.NATIVE),
                ArgumentMatchers.<List<String>>any(), nullable(String.class), anyBoolean(), eq(pins),
                nullable(String.class), ArgumentMatchers.<List<String>>any(), nullable(String.class));
    }

    @Test
    @DisplayName("CR-182 TC-CHT-083: 대화 세션과 통로 도구를 풀에 넘겨 워커가 aimbase-data 통로에 싣게 한다")
    void passesDataChannelToPool() {
        when(worker.turnFirst(any(), any(), any())).thenReturn(okResponse());

        service.chat(request("run-1").withDataChannel("cs-1", List.of("create_file")),
                ClaudeCliCommandBuilder.ToolMode.NATIVE, null, null);

        verify(pool).getOrCreateMain(eq("run-1"), nullable(String.class), nullable(String.class),
                nullable(String.class), eq(ClaudeCliCommandBuilder.ToolMode.NATIVE),
                ArgumentMatchers.<List<String>>any(), nullable(String.class), anyBoolean(),
                ArgumentMatchers.<List<SkillRef>>any(), eq("cs-1"), eq(List.of("create_file")), nullable(String.class));
    }

    @Test
    @DisplayName("CR-173: 턴이 끝나면 성공이든 실패든 워커 lease 를 푼다(실행기 전체 상한의 자리 내기 대상이 된다)")
    void turnReleasesLeaseOnSuccessAndFailure() {
        when(worker.turnFirst(any(), any(), any())).thenReturn(okResponse())
                .thenThrow(new RuntimeException("turn timeout after 300s"));

        service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null);
        assertThatThrownBy(() -> service.chat(request("run-2"), ClaudeCliCommandBuilder.ToolMode.AIMBASE,
                null, null)).isInstanceOf(RuntimeException.class);

        verify(worker, times(2)).unlease();
    }

    @Test
    @DisplayName("CR-173: 같은 run 이라도 워커가 새로 떴으면(유휴 회수, 자리 내기) 대화 전체를 첫 턴으로 다시 넣는다")
    void freshWorkerForKnownRunGetsWholeConversation() {
        when(worker.claimFirstTurn()).thenReturn(true, false, true);
        when(worker.turnFirst(any(), any(), any())).thenReturn(okResponse());
        when(worker.turn(anyList(), any(), any())).thenReturn(okResponse());

        service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null);
        service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null);
        service.chat(request("run-1"), ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null);

        verify(worker, times(2)).turnFirst(any(), any(), any());
        verify(worker, times(1)).turn(anyList(), any(), any());
    }

    @Test
    @DisplayName("CR-175: 응답 중지는 워커에 멈춤만 보내고 실행을 정리하지 않는다")
    void interruptDoesNotShutdownRun() {
        when(pool.interruptRun("run-1")).thenReturn(1);
        when(pool.interruptRun("run-idle")).thenReturn(0);

        org.assertj.core.api.Assertions.assertThat(service.interrupt("run-1")).isTrue();
        org.assertj.core.api.Assertions.assertThat(service.interrupt("run-idle")).isFalse();
        org.assertj.core.api.Assertions.assertThat(service.interrupt(" ")).isFalse();
        verify(pool, org.mockito.Mockito.never()).shutdownForRun(any());
    }

    private static LLMResponse okResponse() {
        return new LLMResponse(
                "run-1", "claude-sonnet-4-5",
                List.of(new com.platform.llm.model.ContentBlock.Text("ok")),
                List.of(), new com.platform.llm.model.TokenUsage(0, 0),
                LLMResponse.FinishReason.END, 1L, 0.0);
    }

    private static void assertThatNoException(LLMResponse resp) {
        org.assertj.core.api.Assertions.assertThat(resp).isNotNull();
        org.assertj.core.api.Assertions.assertThat(resp.textContent()).isEqualTo("ok");
    }

    private static LLMRequest withTurnTimeout(String runId, java.time.Duration turnTimeout) {
        return request(runId).withTurnTimeout(turnTimeout);
    }

    @Test
    @DisplayName("CR-192 TC-TURN-005: 요청 턴 시한은 받은 때부터 센다")
    void turnTimeoutCountsFromReceipt() {
        com.platform.runner.claudecli.TurnTimeout tt =
                service.turnTimeoutFor(withTurnTimeout("run-1", java.time.Duration.ofSeconds(1800)), 10_000L);

        org.assertj.core.api.Assertions.assertThat(tt.limit()).isEqualTo(java.time.Duration.ofSeconds(1800));
        org.assertj.core.api.Assertions.assertThat(tt.countFromMs()).isEqualTo(10_000L);
        org.assertj.core.api.Assertions.assertThat(tt.deadlineMs()).isEqualTo(10_000L + 1_800_000L);
    }

    @Test
    @DisplayName("CR-192 TC-TURN-005: 상한보다 긴 턴 시한은 상한으로 줄인다")
    void turnTimeoutIsCappedByMax() {
        com.platform.runner.claudecli.TurnTimeout tt =
                service.turnTimeoutFor(withTurnTimeout("run-1", java.time.Duration.ofSeconds(7200)), 0L);

        org.assertj.core.api.Assertions.assertThat(tt.limit()).isEqualTo(java.time.Duration.ofSeconds(3600));
        org.assertj.core.api.Assertions.assertThat(tt.limitSeconds()).isEqualTo(3600L);
    }

    @Test
    @DisplayName("CR-192 TC-TURN-005: 상한이 0 이하면 줄이지 않는다")
    void noCapKeepsAskedTurnTimeout() {
        RunnerService uncapped = new RunnerService(pool, "claude-sonnet-4-5", 0L);

        org.assertj.core.api.Assertions.assertThat(
                uncapped.turnTimeoutFor(withTurnTimeout("run-1", java.time.Duration.ofSeconds(7200)), 0L).limit())
                .isEqualTo(java.time.Duration.ofSeconds(7200));
    }

    @Test
    @DisplayName("CR-192 TC-TURN-005: 턴 시한이 없으면 일꾼 설정값을 쓴다")
    void noTurnTimeoutUsesWorkerSetting() {
        org.assertj.core.api.Assertions.assertThat(service.turnTimeoutFor(request("run-1"))).isNull();
    }

    @Test
    @DisplayName("CR-192 TC-TURN-005: 받은 턴 시한을 일꾼에 그대로 넘긴다")
    void turnTimeoutIsPassedToWorker() {
        LLMRequest req = withTurnTimeout("run-1", java.time.Duration.ofSeconds(1800));
        com.platform.runner.claudecli.TurnTimeout tt = service.turnTimeoutFor(req);
        when(worker.turnFirst(any(), any(), any())).thenReturn(new LLMResponse("id", "m",
                List.of(new com.platform.llm.model.ContentBlock.Text("ok")), List.of(),
                new com.platform.llm.model.TokenUsage(1, 1), LLMResponse.FinishReason.END, 1L, 0.0));

        service.chat(req, ClaudeCliCommandBuilder.ToolMode.AIMBASE, null, null, null, false, null, tt);

        verify(worker).turnFirst(any(), any(), eq(tt));
    }
}
