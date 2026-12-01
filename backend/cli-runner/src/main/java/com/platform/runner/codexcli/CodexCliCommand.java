package com.platform.runner.codexcli;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * CR-210: Codex CLI 한 턴의 명령과 환경 변수.
 *
 * <p>첫 턴은 {@code codex exec}, 같은 run 의 다음 턴은 {@code codex exec resume <thread_id>} 다. 두 명령 모두
 * 표준입력({@code -})으로 질문을 받는다. {@code exec resume} 에는 {@code -s}, {@code -C} 칸이 없어 샌드박스는
 * {@code -c sandbox_mode} 로, 작업 폴더는 프로세스가 도는 폴더로 준다(0.169.0 실측).
 *
 * <p>MCP 머리글 값(서버 키, 작업 폴더, 스킬 지정, 세션 번호)은 명령에 쓰지 않는다. 환경 변수로 넘기고 명령에는
 * {@code env_http_headers} 로 변수 이름만 둔다. 실행기 기록에 남는 명령에 키가 없다(CR-154).
 */
public final class CodexCliCommand {

    /**
     * Codex 기본 도구 가운데 끄는 기능. 이름은 Codex 판마다 다르고 모르는 이름이면 Codex 가 시작하지 않으므로
     * 실행기 이미지의 판(Dockerfile CODEX_VERSION)과 함께 바꾼다. code_mode_host 는 MCP 도구를 부르는 통로라 끄지 않는다.
     */
    public static final List<String> DEFAULT_DISABLED_FEATURES = List.of(
            "shell_tool", "unified_exec", "multi_agent", "image_generation", "view_image", "apps", "plugins",
            "browser_use", "computer_use", "skill_search", "sleep_tool", "tool_suggest", "goals", "hooks");

    static final String ENV_PREFIX = "AIMBASE_CODEX_MCP_";
    public static final String IMAGE_FLAG = "--image";
    private static final Pattern BARE_KEY = Pattern.compile("[A-Za-z0-9_-]+");

    /** Codex 에 넘길 MCP 서버 항목. {@code enabledTools} 가 null 이면 그 서버의 도구 전체다. */
    public record McpServer(String key, String url, Map<String, String> headers, List<String> enabledTools) {
        public McpServer {
            headers = headers == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
            enabledTools = enabledTools == null ? null : List.copyOf(enabledTools);
        }
    }

    /** 실행할 명령과 그 프로세스에 더할 환경 변수(머리글 값). */
    public record Built(List<String> command, Map<String, String> env) {}

    private CodexCliCommand() {}

    /**
     * @param threadId   이어 갈 Codex 대화. null 이면 새 대화
     * @param model      비면 Codex 계정의 기본 모델
     * @param imagePaths 질문에 붙일 그림 파일(CR-212). {@code --image} 는 값을 여럿 받아 뒤따르는 대화 번호와
     *                   표준입력 {@code -} 까지 그림으로 읽으므로, 다른 칸 앞에 하나씩 둔다
     */
    public static Built build(String binary, String model, String threadId, List<String> disabledFeatures,
                              List<McpServer> servers, Duration startupTimeout, Duration toolTimeout,
                              List<String> imagePaths) {
        List<String> cmd = new ArrayList<>();
        cmd.add(binary == null || binary.isBlank() ? "codex" : binary);
        cmd.add("exec");
        if (threadId != null) cmd.add("resume");
        for (String path : imagePaths == null ? List.<String>of() : imagePaths) {
            cmd.add(IMAGE_FLAG);
            cmd.add(path);
        }
        cmd.add("--json");
        cmd.add("--ignore-user-config");
        cmd.add("--skip-git-repo-check");
        if (model != null && !model.isBlank()) {
            cmd.add("-m");
            cmd.add(model);
        }
        for (String feature : disabledFeatures == null ? DEFAULT_DISABLED_FEATURES : disabledFeatures) {
            cmd.add("--disable");
            cmd.add(feature);
        }
        config(cmd, "web_search", toml("disabled"));
        config(cmd, "shell_environment_policy.inherit", toml("none"));
        config(cmd, "sandbox_mode", toml("read-only"));

        Map<String, String> env = new LinkedHashMap<>();
        int s = 0;
        for (McpServer server : servers == null ? List.<McpServer>of() : servers) {
            String base = "mcp_servers." + tomlKey(server.key()) + ".";
            config(cmd, base + "url", toml(server.url()));
            if (!server.headers().isEmpty()) {
                StringBuilder table = new StringBuilder("{");
                int h = 0;
                for (Map.Entry<String, String> header : server.headers().entrySet()) {
                    String var = ENV_PREFIX + s + "_" + h;
                    env.put(var, header.getValue());
                    if (h > 0) table.append(',');
                    table.append(toml(header.getKey())).append('=').append(toml(var));
                    h++;
                }
                config(cmd, base + "env_http_headers", table.append('}').toString());
            }
            if (server.enabledTools() != null) {
                config(cmd, base + "enabled_tools", tomlArray(server.enabledTools()));
            }
            // 서버에 붙지 못한 채 도구 없이 답을 끝내면 성공으로 보인다(CR-152). 붙지 못하면 Codex 가 시작하지 않게 한다.
            config(cmd, base + "required", "true");
            // exec 는 사람에게 물을 수 없어 이 값이 없으면 모든 MCP 호출이 거절된다. 서버 쪽 승인 규칙(BIZ-241)은 서버가 지킨다.
            config(cmd, base + "default_tools_approval_mode", toml("approve"));
            if (startupTimeout != null && startupTimeout.toSeconds() > 0) {
                config(cmd, base + "startup_timeout_sec", String.valueOf(startupTimeout.toSeconds()));
            }
            if (toolTimeout != null && toolTimeout.toSeconds() > 0) {
                config(cmd, base + "tool_timeout_sec", String.valueOf(toolTimeout.toSeconds()));
            }
            s++;
        }
        if (threadId != null) cmd.add(threadId);
        cmd.add("-");
        return new Built(List.copyOf(cmd), Collections.unmodifiableMap(env));
    }

    private static void config(List<String> cmd, String key, String tomlValue) {
        cmd.add("-c");
        cmd.add(key + "=" + tomlValue);
    }

    static String tomlKey(String key) {
        return BARE_KEY.matcher(key).matches() ? key : toml(key);
    }

    static String toml(String value) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20 || c == 0x7f) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    private static String tomlArray(List<String> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(toml(values.get(i)));
        }
        return sb.append(']').toString();
    }
}
