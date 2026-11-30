package com.platform.agent.runner;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CR-192 TC-TURN-007: 실행기 실시간 응답 시한은 받을 수 있는 가장 긴 요청보다 짧지 않다(BIZ-310).
 */
class RunnerAsyncTimeoutConfigurerTest {

    private static RunnerProperties props(int maxTurnTimeoutSeconds) {
        RunnerProperties props = new RunnerProperties();
        props.setProcessQueueTimeoutSeconds(600);
        props.setMcpConnectTimeoutSeconds(60);
        props.setMaxTurnTimeoutSeconds(maxTurnTimeoutSeconds);
        return props;
    }

    @Test
    void shorter_setting_is_raised_to_queue_plus_mcp_plus_cap() {
        assertThat(RunnerAsyncTimeoutConfigurer.resolve(600_000L, props(3600))).isEqualTo(4_260_000L);
    }

    @Test
    void longer_setting_is_kept() {
        assertThat(RunnerAsyncTimeoutConfigurer.resolve(9_000_000L, props(3600))).isEqualTo(9_000_000L);
    }

    @Test
    void no_setting_uses_longest_request() {
        assertThat(RunnerAsyncTimeoutConfigurer.resolve(null, props(3600))).isEqualTo(4_260_000L);
    }

    @Test
    void no_cap_means_no_stream_timeout() {
        assertThat(RunnerAsyncTimeoutConfigurer.resolve(600_000L, props(0))).isEqualTo(-1L);
    }

    @Test
    void setting_without_timeout_stays_without_timeout() {
        assertThat(RunnerAsyncTimeoutConfigurer.resolve(-1L, props(3600))).isEqualTo(-1L);
    }

    @Test
    void configurer_applies_resolved_value() {
        assertThat(new RunnerAsyncTimeoutConfigurer(600_000L, props(3600)).timeoutMs()).isEqualTo(4_260_000L);
    }
}
