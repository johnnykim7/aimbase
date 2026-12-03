package com.platform.runner.codexcli;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.runner.claudecli.ClaudeCliWorker;
import com.platform.runner.claudecli.McpTenantToken;
import com.platform.tool.DataChannelTools;
import com.platform.tool.SkillRef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CR-210: Claude 일꾼과 같은 MCP 설정을 만든 뒤 Codex MCP 서버 항목으로 옮긴다.
 *
 * <p>머리글은 Claude 일꾼과 같다(작업 폴더 CR-117, 스킬 CR-147, 세션 CR-185, 계산 도구 통로 CR-182, CR-183).
 * 허용 목록(CR-104)은 서버 항목마다 {@code enabled_tools} 다. Claude 일꾼은 허용 목록이 있으면 aimbase-server,
 * aimbase-data 이름만 허용하므로 Codex 도 그때는 다른 서버 항목을 싣지 않는다.
 */
public final class CodexMcpServers {

    private static final Logger log = LoggerFactory.getLogger(CodexMcpServers.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    static final String SERVER_KEY = "aimbase-server";

    private CodexMcpServers() {}

    /**
     * CR-215: 워크플로우 LLM_CALL({@code tool_choice: none})은 서버 MCP 항목을 붙이지 않는다(BIZ-308). 다만 단계가
     * 회사 시스템 조회 범위를 열어 통로 세션 번호를 실었으면 통로 항목 aimbase-data 하나만 붙인다(BIZ-318).
     */
    public static List<CodexCliCommand.McpServer> dataOnly(String mcpConfigJson, String runId,
                                                           String dataSessionId, List<String> channelTools) {
        if (dataSessionId == null || dataSessionId.isBlank()) return List.of();
        return from(mcpConfigJson, null, null, runId, dataSessionId, channelTools, null).stream()
                .filter(server -> ClaudeCliWorker.DATA_SERVER_KEY.equals(server.key()))
                .toList();
    }

    /**
     * @param allowedTools 이 호출의 도구 목록(원본 이름). 비면 서버가 노출하는 전체
     * @throws IllegalStateException 스킬 지정이 있는데 aimbase-server 항목이 없을 때(BIZ-123)
     */
    public static List<CodexCliCommand.McpServer> from(String mcpConfigJson, String workingDirectory,
                                                       List<SkillRef> skillSet, String runId,
                                                       String dataSessionId, List<String> channelTools,
                                                       List<String> allowedTools) {
        return from(mcpConfigJson, workingDirectory, skillSet, runId, dataSessionId, channelTools, allowedTools, null);
    }

    /** CR-217: 회사 요청이면 Aimbase 서버 항목의 인증을 회사 도구 토큰으로 바꾼다(BIZ-324). Claude 일꾼과 같다. */
    public static List<CodexCliCommand.McpServer> from(String mcpConfigJson, String workingDirectory,
                                                       List<SkillRef> skillSet, String runId,
                                                       String dataSessionId, List<String> channelTools,
                                                       List<String> allowedTools, String mcpTenantToken) {
        String config = ClaudeCliWorker.injectServerHeaders(mcpConfigJson, workingDirectory, skillSet, runId);
        config = McpTenantToken.apply(config, mcpTenantToken);
        if (skillSet != null) {
            ClaudeCliWorker.serverEntry(config);
        }
        List<String> open = ClaudeCliWorker.channelKey(dataSessionId, channelTools);
        if (dataSessionId != null) {
            config = ClaudeCliWorker.withDataEntry(config, config, dataSessionId, open);
        }
        if (config == null || config.isBlank()) return List.of();

        boolean limited = allowedTools != null && !allowedTools.isEmpty();
        List<String> serverAllowed = limited
                ? allowedTools.stream().filter(n -> !DataChannelTools.NAMES.contains(n)).toList()
                : null;

        Map<String, Object> servers;
        try {
            Object root = MAPPER.readValue(config, MAP_TYPE).get("mcpServers");
            if (!(root instanceof Map<?, ?> m)) return List.of();
            servers = new LinkedHashMap<>();
            m.forEach((k, v) -> servers.put(String.valueOf(k), v));
        } catch (Exception e) {
            throw new IllegalStateException("Codex MCP config unreadable: " + e.getMessage(), e);
        }

        List<CodexCliCommand.McpServer> out = new ArrayList<>();
        for (Map.Entry<String, Object> entry : servers.entrySet()) {
            String key = entry.getKey();
            if (!(entry.getValue() instanceof Map<?, ?> server)) continue;
            if (!(server.get("url") instanceof String url) || url.isBlank()) {
                // stdio 항목은 Codex 일꾼이 다루지 않는다(CR-210 범위 밖 5).
                log.info("Codex MCP: skipping '{}' (no url, stdio entry)", key);
                continue;
            }
            List<String> enabled;
            if (SERVER_KEY.equals(key)) {
                enabled = serverAllowed;
            } else if (ClaudeCliWorker.DATA_SERVER_KEY.equals(key)) {
                // 열지 않은 통로 도구는 허용 목록이 없을 때도 모델에 보이지 않게 막는다(CR-182).
                enabled = open;
            } else if (limited) {
                continue;
            } else {
                enabled = null;
            }
            Map<String, String> headers = new LinkedHashMap<>();
            if (server.get("headers") instanceof Map<?, ?> h) {
                h.forEach((name, value) -> {
                    if (value != null) headers.put(String.valueOf(name), String.valueOf(value));
                });
            }
            out.add(new CodexCliCommand.McpServer(key, url, headers, enabled));
        }
        return out;
    }
}
