package com.platform.agent.runner;

import com.platform.runner.claudecli.ClaudeAccountAuth;
import com.platform.runner.claudecli.ClaudeCliAdapterConfig;
import com.platform.runner.claudecli.ClaudeCliWorker;
import com.platform.runner.claudecli.ClaudeCliWorkerPool;
import com.platform.runner.codexcli.CodexCliWorker;
import com.platform.runner.codexcli.CodexCliWorkerPool;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Duration;

/**
 * CR-071 Phase 2: Runner 모드 활성 시 Spring Bean 등록.
 *
 * <p>{@code aimbase.runner.enabled=true} (또는 {@code --runner-mode} 진입 시 자동 설정) 일 때만
 * RunnerController + RunnerService + ClaudeCliWorkerPool 이 빈으로 올라온다.
 *
 * <p>그 외 모드(기본 등록 모드, --mcp-stdio) 에서는 본 설정이 비활성 — HTTP 서버도 뜨지 않는다.
 */
@Configuration
@EnableConfigurationProperties(RunnerProperties.class)
@ConditionalOnProperty(prefix = "aimbase.runner", name = "enabled", havingValue = "true")
public class RunnerAutoConfiguration {

    @Bean
    public ClaudeCliAdapterConfig claudeCliAdapterConfig(RunnerProperties props) {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        cfg.setEnabled(props.isEnabled());
        cfg.setCliBinaryPath(props.getClaudeBinary());
        cfg.setMaxWorkersPerRun(props.getMaxWorkers());
        if (props.getAimbaseMcpJar() != null) {
            cfg.setAimbaseAgentJar(props.getAimbaseMcpJar());
        }
        // CR-072: 서버 MCP endpoint 노출 활성 시 mcpServers 다중화
        cfg.setServerMcpBaseUrl(props.getServerMcpBaseUrl());
        cfg.setServerMcpApiKey(props.getServerMcpApiKey());
        cfg.setServerMcpAgentId(props.getServerMcpAgentId());
        // 외부 MCP 서버(playwright 등) 추가 주입 — Runner 가 도는 PC 에서만 의미 있는 도구용.
        cfg.setExtraMcpServersJson(props.getExtraMcpServersJson());
        return cfg;
    }

    @Bean
    public ClaudeCliWorkerPool claudeCliWorkerPool(RunnerProperties props, ClaudeCliAdapterConfig adapterConfig) {
        // CR-072: 빌드된 mcpConfigJson 을 Worker 에 주입 — AIMBASE/HYBRID 일 때 CommandBuilder 가 그대로 박음.
        ClaudeCliWorkerPool.WorkerFactory factory =
                workerFactory(props, adapterConfig.resolveMcpConfigJson(), Clock.systemUTC());
        // CR-121: reaper 설정 주입 — idle 좀비 워커 자동 회수.
        ClaudeCliWorkerPool pool = new ClaudeCliWorkerPool(factory, props.getMaxWorkers(), Duration.ofSeconds(60),
                (com.platform.runner.claudecli.ClaudeCliCommandBuilder.ToolMode) null,
                Duration.ofSeconds(props.getReaperIntervalSeconds()),
                Duration.ofSeconds(props.getReaperIdleThresholdSeconds()));
        // CR-126: AIMBASE 봉인 대상 override (미설정이면 null → 빌더 기본 상수)
        pool.setSealedNativeTools(props.resolveSealedNativeTools());
        // CR-173: 실행기 전체 Claude 프로세스 상한과 줄 서기
        pool.setProcessLimit(props.getMaxProcesses(), Duration.ofSeconds(props.getProcessQueueTimeoutSeconds()));
        return pool;
    }

    /**
     * CR-196 BIZ-283, CR-237 BIZ-352: 계정 폴더의 1년 토큰이나 API 키를 읽어 CLI 에 넘긴다. 인증이 없거나 기한이 지났거나
     * 둘 다 있는 계정은 워커를 만들지 않는다.
     */
    static ClaudeCliWorkerPool.WorkerFactory workerFactory(RunnerProperties props, String mcpConfig, Clock clock) {
        return (model, resumeSessionId, forkSession, configDir) -> {
            ClaudeAccountAuth auth = ClaudeAccountAuth.load(configDir, clock);
            ClaudeCliWorker worker = new ClaudeCliWorker(
                    props.getClaudeBinary(),
                    model,
                    resumeSessionId,
                    forkSession,
                    configDir,
                    Duration.ofSeconds(props.getTurnTimeoutSeconds()),  // CR-106: 설정화 (기본 300s)
                    mcpConfig);
            worker.setAccountAuth(auth);
            worker.setMcpConnectTimeout(Duration.ofSeconds(props.getMcpConnectTimeoutSeconds()));  // CR-152
            worker.setMcpToolTimeout(Duration.ofSeconds(props.getMcpToolTimeoutSeconds()));  // CR-185
            return worker;
        };
    }

    /**
     * CR-210: Codex 일꾼 묶음. MCP 설정은 Claude 일꾼과 같은 것을 쓰고, 턴 시한, MCP 연결과 도구 호출 상한,
     * 줄 서기 상한, 정리 주기도 Claude 일꾼과 같은 실행기 설정 한 자리에서 받는다(CR-192 가 요청별 시한을 실으면 여기서 함께 바뀐다).
     */
    @Bean(destroyMethod = "shutdown")
    public CodexCliWorkerPool codexCliWorkerPool(RunnerProperties props, ClaudeCliAdapterConfig adapterConfig) {
        CodexCliWorker.Config config = new CodexCliWorker.Config(
                props.getCodexBinary(),
                adapterConfig.resolveMcpConfigJson(),
                Duration.ofSeconds(props.getTurnTimeoutSeconds()),
                props.resolveCodexDisabledFeatures(),
                Duration.ofSeconds(props.getMcpConnectTimeoutSeconds()),
                Duration.ofSeconds(props.getMcpToolTimeoutSeconds()));
        return new CodexCliWorkerPool(config, props.getCodexMaxProcesses(),
                Duration.ofSeconds(props.getProcessQueueTimeoutSeconds()),
                Duration.ofSeconds(props.getReaperIntervalSeconds()),
                Duration.ofSeconds(props.getReaperIdleThresholdSeconds()));
    }

    @Bean
    public RunnerService runnerService(ClaudeCliWorkerPool pool, CodexCliWorkerPool codexPool, RunnerProperties props) {
        return new RunnerService(pool, codexPool, props.getDefaultModel(), props.getMaxTurnTimeoutSeconds());
    }

    /** CR-192: 실행기 실시간 응답 시한을 받을 수 있는 가장 긴 요청보다 짧지 않게 맞춘다(BIZ-310). */
    @Bean
    public RunnerAsyncTimeoutConfigurer runnerAsyncTimeoutConfigurer(
            RunnerProperties props,
            org.springframework.beans.factory.ObjectProvider<org.springframework.boot.autoconfigure.web.servlet.WebMvcProperties> mvc) {
        org.springframework.boot.autoconfigure.web.servlet.WebMvcProperties m = mvc.getIfAvailable();
        Duration configured = m != null ? m.getAsync().getRequestTimeout() : null;
        return new RunnerAsyncTimeoutConfigurer(configured != null ? configured.toMillis() : null, props);
    }

    @Bean
    public RunnerAccountTokenService runnerAccountTokenService(RunnerProperties props) {
        return new RunnerAccountTokenService(props, Clock.systemUTC());
    }

    /** CR-217: 소비앱 공용 실행기의 회사 계정 폴더. */
    @Bean
    public CompanyAccounts companyAccounts(RunnerProperties props) {
        return new CompanyAccounts(props);
    }

    /** CR-217: Codex 기기 코드 로그인. */
    @Bean
    public RunnerCodexLoginService runnerCodexLoginService(RunnerProperties props, CompanyAccounts companies) {
        return new RunnerCodexLoginService(props, companies, Clock.systemUTC());
    }

    @Bean
    public RunnerController runnerController(RunnerService service, RunnerProperties props,
                                             RunnerAccountTokenService accountTokens, CompanyAccounts companies,
                                             RunnerCodexLoginService codexLogins) {
        return new RunnerController(service, props, accountTokens, companies, codexLogins);
    }
}
