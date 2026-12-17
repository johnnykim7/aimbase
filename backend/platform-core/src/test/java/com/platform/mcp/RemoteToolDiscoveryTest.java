package com.platform.mcp;

import com.platform.domain.AgentRegistryEntity;
import com.platform.mcp.server.McpExposurePolicy;
import com.platform.monitoring.PlatformMetrics;
import com.platform.service.AgentRegistryService;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tool.McpExposureLevel;
import com.platform.tool.ToolExecutor;
import com.platform.tool.ToolRegistry;
import com.platform.tool.model.UnifiedToolDef;
import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CR-255 BIZ-374: 실행기가 올린 도구가 서버 내장 도구를 밀어내지 않고, 부를 수 없는 에이전트의 도구는 싣지 않는다.
 */
class RemoteToolDiscoveryTest {

    private final AgentRegistryService agents = mock(AgentRegistryService.class);
    private final TenantDataSourceManager dataSources = mock(TenantDataSourceManager.class);
    private HttpServer agentServer;
    private volatile int agentStatus = 400;

    @BeforeEach
    void setUp() throws Exception {
        when(dataSources.getAllCachedDataSources()).thenReturn(Map.of("tenant_a", mock(HikariDataSource.class)));
        agentServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        agentServer.createContext("/mcp", exchange -> {
            exchange.sendResponseHeaders(agentStatus, -1);
            exchange.close();
        });
        agentServer.start();
    }

    @AfterEach
    void tearDown() {
        agentServer.stop(0);
    }

    @Test
    void agent_tool_waits_until_builtins_are_registered() throws Exception {
        ToolExecutor builtin = tool("get_current_time");
        ToolRegistry registry = registry(builtin);
        RemoteToolDiscovery discovery = discovery(registry);
        activeAgents(agent("runner", agentServer.getAddress().getPort(), "get_current_time", "wes_progress"));

        discovery.syncRemoteTools();
        assertThat(registry.getRegisteredToolNames()).isEmpty();

        registerBuiltins(registry);
        discovery.syncRemoteTools();
        assertThat(registry.getExecutor("get_current_time")).isSameAs(builtin);
        assertThat(registry.getExecutor("wes_progress")).isInstanceOf(RemoteAgentToolExecutor.class);
    }

    @Test
    void several_agents_with_builtin_names_never_replace_the_builtin() throws Exception {
        ToolExecutor bash = tool("bash");
        ToolRegistry registry = registry(bash);
        registerBuiltins(registry);
        RemoteToolDiscovery discovery = discovery(registry);
        int port = agentServer.getAddress().getPort();
        activeAgents(agent("runner-a", port, "bash"), agent("runner-b", port, "bash"));

        discovery.syncRemoteTools();
        discovery.syncRemoteTools();

        assertThat(registry.getExecutor("bash")).isSameAs(bash);
    }

    /** TC-TWS-014: 서버에 없는 이름이라도 실행기의 기본 도구는 서버 도구가 되지 않는다. */
    @Test
    void runner_default_tools_are_never_offered() throws Exception {
        ToolRegistry registry = registry();
        registerBuiltins(registry);
        RemoteToolDiscovery discovery = discovery(registry);
        activeAgents(agent("runner", agentServer.getAddress().getPort(), "bash", "builtin_file_read", "wes_progress"));

        discovery.syncRemoteTools();

        assertThat(registry.getRegisteredToolNames()).containsExactly("wes_progress");
    }

    @Test
    void external_mcp_tool_keeps_its_name() throws Exception {
        ToolRegistry registry = registry();
        registerBuiltins(registry);
        ToolExecutor external = tool("search_orders");
        registry.register(external);
        RemoteToolDiscovery discovery = discovery(registry);
        activeAgents(agent("app", agentServer.getAddress().getPort(), "search_orders"));

        discovery.syncRemoteTools();
        activeAgents();
        discovery.syncRemoteTools();

        assertThat(registry.getExecutor("search_orders")).isSameAs(external);
    }

    @Test
    void tools_of_a_closed_port_are_not_offered() throws Exception {
        ToolRegistry registry = registry();
        registerBuiltins(registry);
        RemoteToolDiscovery discovery = discovery(registry);
        activeAgents(agent("app", closedPort(), "wes_progress"));

        discovery.syncRemoteTools();

        assertThat(registry.getExecutor("wes_progress")).isNull();
    }

    @Test
    void tools_leave_when_the_agent_stops_answering_and_return_when_it_recovers() throws Exception {
        ToolRegistry registry = registry();
        registerBuiltins(registry);
        RemoteToolDiscovery discovery = discovery(registry);
        activeAgents(agent("app", agentServer.getAddress().getPort(), "wes_progress"));

        discovery.syncRemoteTools();
        assertThat(registry.getExecutor("wes_progress")).isNotNull();

        agentStatus = 403;
        discovery.syncRemoteTools();
        assertThat(registry.getExecutor("wes_progress")).isNull();

        agentStatus = 405;
        discovery.syncRemoteTools();
        assertThat(registry.getExecutor("wes_progress")).isNotNull();
    }

    @Test
    void turn_relay_address_is_enough() throws Exception {
        ToolRegistry registry = registry();
        registerBuiltins(registry);
        RemoteToolDiscovery discovery = discovery(registry);
        AgentRegistryEntity agent = agent("pc", closedPort(), "pc_scan");
        agent.setTurnRelayAddress("127.0.0.1:" + agentServer.getAddress().getPort());
        activeAgents(agent);

        discovery.syncRemoteTools();

        assertThat(registry.getExecutor("pc_scan")).isInstanceOf(RemoteAgentToolExecutor.class);
    }

    /** 외부 MCP 서버를 기다리는 리스너보다 먼저 돌아야 그동안 서버 도구가 비지 않는다. */
    @Test
    void builtins_register_before_other_ready_listeners() throws Exception {
        Method m = ToolRegistry.class.getDeclaredMethod("registerBuiltins");
        assertThat(m.getAnnotation(Order.class).value()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
        assertThat(m.getAnnotation(org.springframework.context.event.EventListener.class).value())
                .containsExactly(ApplicationReadyEvent.class);
    }

    private RemoteToolDiscovery discovery(ToolRegistry registry) {
        return new RemoteToolDiscovery(agents, registry, dataSources);
    }

    private void activeAgents(AgentRegistryEntity... list) {
        when(agents.listActive()).thenReturn(List.of(list));
    }

    private static AgentRegistryEntity agent(String name, int port, String... tools) {
        AgentRegistryEntity e = new AgentRegistryEntity();
        e.setAgentName(name);
        e.setPublicAddress("127.0.0.1");
        e.setMcpPort(port);
        e.setToolsCache(java.util.Arrays.stream(tools).map(t -> Map.<String, Object>of("name", t)).toList());
        return e;
    }

    private static ToolRegistry registry(ToolExecutor... builtins) {
        McpExposurePolicy policy = mock(McpExposurePolicy.class);
        when(policy.resolve(any())).thenReturn(McpExposureLevel.CLI);
        return new ToolRegistry(List.of(builtins), mock(PlatformMetrics.class), policy, null);
    }

    private static void registerBuiltins(ToolRegistry registry) throws Exception {
        Method m = ToolRegistry.class.getDeclaredMethod("registerBuiltins");
        m.setAccessible(true);
        m.invoke(registry);
    }

    private static ToolExecutor tool(String name) {
        return new ToolExecutor() {
            @Override
            public UnifiedToolDef getDefinition() {
                return new UnifiedToolDef(name, name, Map.of());
            }

            @Override
            public String execute(Map<String, Object> input) {
                return "server";
            }
        };
    }

    private static int closedPort() throws Exception {
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return s.getLocalPort();
        }
    }
}
