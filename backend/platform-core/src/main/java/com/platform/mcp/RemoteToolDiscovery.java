package com.platform.mcp;

import com.platform.domain.AgentRegistryEntity;
import com.platform.service.AgentRegistryService;
import com.platform.tenant.TenantContext;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tool.SdkToolKit;
import com.platform.tool.ToolExecutor;
import com.platform.tool.ToolRegistry;
import com.platform.tool.model.UnifiedToolDef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * CR-041: BIZ-080 — 30초 주기로 활성 에이전트의 도구를 ToolRegistry에 동기화.
 * 원격 도구는 RemoteAgentToolExecutor로 등록되어 로컬 도구처럼 LLM에 노출된다.
 * 사라진 에이전트의 도구는 자동 해제된다.
 *
 * <p>CR-255 BIZ-374: 실행기(aimbase-agent)가 올리는 도구는 서버 내장 도구와 이름이 모두 같다. 내장 도구가 등록된 뒤에만
 * 동기화하고 내장 도구 이름은 건드리지 않는다. 그러지 않으면 도구 호출이 서버가 닿지 못하는 주소나 다른 테넌트의
 * 실행기로 나간다. 서버가 부를 수 없는 에이전트의 도구는 LLM 에 싣지 않는다.</p>
 */
@Component
public class RemoteToolDiscovery {

    private static final Logger log = LoggerFactory.getLogger(RemoteToolDiscovery.class);

    /** CR-255 (BIZ-377): 실행기가 저마다 올리는 기본 도구. 서버에 없는 이름(bash)이라도 원격 도구로 싣지 않는다. */
    private static final Set<String> RUNNER_TOOLS = new SdkToolKit().getAllTools().stream()
            .map(tool -> tool.getDefinition().name())
            .collect(Collectors.toUnmodifiableSet());

    private static final Duration PROBE_CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration PROBE_RESPONSE_TIMEOUT = Duration.ofSeconds(3);

    private final AgentRegistryService agentRegistryService;
    private final ToolRegistry toolRegistry;
    private final TenantDataSourceManager tenantDataSourceManager;

    /** 현재 등록된 원격 도구 이름 → 에이전트 MCP URL */
    private final Map<String, String> registeredRemoteTools = new ConcurrentHashMap<>();

    /** 지난 동기화에서 부를 수 없던 에이전트 MCP URL. 상태가 바뀔 때만 로그를 남기는 데 쓴다. */
    private final Set<String> unreachableAgents = ConcurrentHashMap.newKeySet();

    private final HttpClient probeClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(PROBE_CONNECT_TIMEOUT)
            .build();

    public RemoteToolDiscovery(AgentRegistryService agentRegistryService,
                               ToolRegistry toolRegistry,
                               TenantDataSourceManager tenantDataSourceManager) {
        this.agentRegistryService = agentRegistryService;
        this.toolRegistry = toolRegistry;
        this.tenantDataSourceManager = tenantDataSourceManager;
    }

    /**
     * BIZ-080: 30초 주기 동기화.
     */
    @Scheduled(fixedRate = 30_000, initialDelay = 10_000)
    public void syncRemoteTools() {
        if (!toolRegistry.isBuiltinsRegistered()) {
            return;
        }
        try {
            List<AgentRegistryEntity> agents = new ArrayList<>();
            for (String tenantId : tenantDataSourceManager.getAllCachedDataSources().keySet()) {
                try {
                    TenantContext.setTenantId(tenantId);
                    agents.addAll(agentRegistryService.listActive());
                } catch (Exception e) {
                    log.warn("Failed to load agents for tenant {}: {}", tenantId, e.getMessage());
                } finally {
                    TenantContext.clear();
                }
            }

            Set<String> currentRemoteTools = new HashSet<>();

            for (AgentRegistryEntity agent : agents) {
                String mcpUrl = agent.getMcpUrl();
                List<Map<String, Object>> offered = agent.getToolsCache().stream()
                        .filter(t -> t.get("name") instanceof String name && !isTakenByServer(name))
                        .toList();
                if (offered.isEmpty() || !isCallable(agent)) continue;

                for (Map<String, Object> toolInfo : offered) {
                    String toolName = (String) toolInfo.get("name");
                    currentRemoteTools.add(toolName);

                    // 이미 같은 에이전트에서 등록된 도구 → 건너뜀
                    if (mcpUrl.equals(registeredRemoteTools.get(toolName))) {
                        continue;
                    }

                    // 다른 에이전트 도구로 교체되는 경우 기존 해제
                    if (registeredRemoteTools.containsKey(toolName)) {
                        toolRegistry.unregister(toolName);
                    }

                    // 원격 도구 등록
                    String description = (String) toolInfo.getOrDefault("description", "");
                    @SuppressWarnings("unchecked")
                    Map<String, Object> inputSchema = (Map<String, Object>) toolInfo.getOrDefault("inputSchema", Map.of());
                    UnifiedToolDef def = new UnifiedToolDef(toolName, description, inputSchema);

                    String turnMcpUrl = agent.getTurnMcpUrl();
                    ToolExecutor executor = new RemoteAgentToolExecutor(mcpUrl, turnMcpUrl, def);
                    toolRegistry.register(executor);
                    registeredRemoteTools.put(toolName, mcpUrl);

                    log.info("Remote tool registered: {} (agent: {})", toolName, agent.getAgentName());
                }
            }

            // 사라진 에이전트 도구 해제
            Set<String> toRemove = new HashSet<>(registeredRemoteTools.keySet());
            toRemove.removeAll(currentRemoteTools);
            for (String toolName : toRemove) {
                registeredRemoteTools.remove(toolName);
                if (toolRegistry.getExecutor(toolName) instanceof RemoteAgentToolExecutor) {
                    toolRegistry.unregister(toolName);
                    log.info("Remote tool unregistered (agent gone or unreachable): {}", toolName);
                }
            }
        } catch (Exception e) {
            log.warn("Remote tool sync failed: {}", e.getMessage());
        }
    }

    /** 내장 도구이거나 외부 MCP 서버 도구가 이미 쓰는 이름. 원격 도구는 이 이름을 가져가지 않는다. */
    private boolean isTakenByServer(String toolName) {
        if (RUNNER_TOOLS.contains(toolName) || toolRegistry.isBuiltinName(toolName)) return true;
        ToolExecutor current = toolRegistry.getExecutor(toolName);
        return current != null && !(current instanceof RemoteAgentToolExecutor);
    }

    /** 직접 주소나 TURN 중계 주소 가운데 하나라도 {@link RemoteAgentToolExecutor} 가 부를 수 있는지. */
    private boolean isCallable(AgentRegistryEntity agent) {
        String mcpUrl = agent.getMcpUrl();
        String turnMcpUrl = agent.getTurnMcpUrl();
        boolean callable = answersMcp(mcpUrl) || (turnMcpUrl != null && answersMcp(turnMcpUrl));
        if (callable) {
            if (unreachableAgents.remove(mcpUrl)) {
                log.info("Remote agent reachable again: {} ({})", agent.getAgentName(), mcpUrl);
            }
        } else if (unreachableAgents.add(mcpUrl)) {
            log.warn("Remote agent not callable, its tools are not offered: {} ({})", agent.getAgentName(), mcpUrl);
        }
        return callable;
    }

    /**
     * 세션 없이 GET 을 보내 MCP 엔드포인트가 답하는지 본다. MCP 서버는 세션이 없다고 4xx 로 답하므로 그것도 닿은 것이다.
     * 호출할 때 인증 정보를 보내지 않으므로 401, 403 은 부를 수 없는 것으로 본다.
     */
    private boolean answersMcp(String baseUrl) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/mcp"))
                    .timeout(PROBE_RESPONSE_TIMEOUT)
                    .header("Accept", "text/event-stream")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = probeClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            response.body().close();
            int status = response.statusCode();
            return status < 500 && status != 401 && status != 403 && status != 404;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}
