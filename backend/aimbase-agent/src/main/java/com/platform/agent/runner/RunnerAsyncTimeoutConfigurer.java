package com.platform.agent.runner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CR-192: 실행기 실시간 응답({@code /v1/chat/stream}) 시한을 받을 수 있는 가장 긴 요청보다 짧지 않게 맞춘다(BIZ-310).
 *
 * <p>실시간 응답은 요청마다 시한을 다르게 줄 수 없다. 요청이 실은 턴 시한(상한까지)이 설정
 * {@code spring.mvc.async.request-timeout} 보다 길면 턴보다 연결이 먼저 닫히므로, 실행기가 뜰 때
 * (줄 서기 + MCP 연결 + 상한) 초와 설정값 가운데 큰 값으로 둔다. 턴은 요청 시한이 끊으므로 이 값은 멈춘 연결을
 * 정리하는 뒤 받침이다. 상한이 없으면 가장 긴 요청을 정할 수 없어 시한을 두지 않는다.
 *
 * <p>Spring Boot 의 MVC 설정이 먼저 설정값을 넣고, 이 설정이 가장 나중에 돌아 그 값을 덮는다.
 */
public class RunnerAsyncTimeoutConfigurer implements WebMvcConfigurer, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RunnerAsyncTimeoutConfigurer.class);

    private final long timeoutMs;

    public RunnerAsyncTimeoutConfigurer(Long configuredMs, RunnerProperties props) {
        this.timeoutMs = resolve(configuredMs, props);
        log.info("실행기 실시간 응답 시한 {}ms (설정 {}ms, 줄 서기 {}초, MCP 연결 {}초, 턴 시한 상한 {}초)",
                timeoutMs, configuredMs, props.getProcessQueueTimeoutSeconds(),
                props.getMcpConnectTimeoutSeconds(), props.getMaxTurnTimeoutSeconds());
    }

    /**
     * @param configuredMs 설정 {@code spring.mvc.async.request-timeout} 밀리초. 없으면 null
     * @return 쓸 시한 밀리초. 0 이하는 시한 없음
     */
    static long resolve(Long configuredMs, RunnerProperties props) {
        if (props.getMaxTurnTimeoutSeconds() <= 0) return -1L;
        if (configuredMs != null && configuredMs <= 0) return configuredMs;
        long longest = 1000L * ((long) Math.max(0, props.getProcessQueueTimeoutSeconds())
                + Math.max(0, props.getMcpConnectTimeoutSeconds())
                + props.getMaxTurnTimeoutSeconds());
        return configuredMs == null ? longest : Math.max(configuredMs, longest);
    }

    long timeoutMs() {
        return timeoutMs;
    }

    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.setDefaultTimeout(timeoutMs);
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
