package com.platform.orchestrator.screen;

import com.platform.tool.EnhancedToolExecutor;
import com.platform.tool.McpExposureLevel;
import com.platform.tool.PermissionLevel;
import com.platform.tool.RetryPolicy;
import com.platform.tool.ToolContext;
import com.platform.tool.ToolContractMeta;
import com.platform.tool.ToolResult;
import com.platform.tool.ToolScope;
import com.platform.tool.ValidationResult;
import com.platform.tool.model.UnifiedToolDef;

import java.util.List;
import java.util.Map;

/**
 * CR-230 화면 조작 도구의 공통 몸체. 실행은 위젯이 하고 서버는 지시를 넘기고 결과를 받는다(ScreenActionRelay).
 *
 * <p>붙여야 보이는 도구라 노출 수준은 NONE 이다. 한 화면을 차례로 만지므로 같이 돌리지 않는다(concurrencySafe 거짓).
 */
abstract class ScreenTool implements EnhancedToolExecutor {

    private final ScreenActionRelay relay;
    private final String name;
    private final String action;
    private final boolean readOnly;

    ScreenTool(ScreenActionRelay relay, String name, String action, boolean readOnly) {
        this.relay = relay;
        this.name = name;
        this.action = action;
        this.readOnly = readOnly;
    }

    abstract String description();

    abstract Map<String, Object> properties();

    abstract List<String> required();

    @Override
    public UnifiedToolDef getDefinition() {
        return new UnifiedToolDef(name, description(),
                Map.of("type", "object", "properties", properties(), "required", required()));
    }

    @Override
    public ToolContractMeta getContractMeta() {
        return new ToolContractMeta(
                name, "1.0", ToolScope.NATIVE, readOnly ? PermissionLevel.READ_ONLY : PermissionLevel.RESTRICTED_WRITE,
                false, readOnly, false, false,
                RetryPolicy.NONE, List.of("screen", "widget"), List.of(readOnly ? "read" : "write"),
                McpExposureLevel.NONE);
    }

    @Override
    public ValidationResult validateInput(Map<String, Object> input, ToolContext ctx) {
        for (String key : required()) {
            Object value = input == null ? null : input.get(key);
            if (!(value instanceof String s) || ("ref".equals(key) && s.isBlank())) {
                return ValidationResult.fail(key + " 값이 필요합니다");
            }
        }
        return ValidationResult.OK;
    }

    @Override
    public ToolResult execute(Map<String, Object> input, ToolContext ctx) {
        // 통로 aimbase-data 로 온 호출은 입력 검증을 거치지 않아 여기서 한 번 더 본다
        ValidationResult validation = validateInput(input, ctx);
        if (!validation.valid()) return ToolResult.error(validation.message());
        return relay.run(ctx != null ? ctx.sessionId() : null, action, input);
    }

    static Map<String, Object> ref(String description) {
        return Map.of("type", "string", "description", description);
    }
}
