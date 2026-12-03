package com.platform.llm.adapter;

import com.platform.service.AgentRegistryService;
import com.platform.sharedrunner.SharedRunnerService;

import java.util.List;

/**
 * CR-210: 실행기의 Codex CLI 일꾼을 부르는 연결(provider {@code codex-cli}).
 *
 * <p>실행기 통로, 라우팅, 취소, 멈춤, 실패 사유 감싸기는 Claude CLI 어댑터와 같고 요청에 {@code engine: "codex"} 를 싣는다.
 * 연결에 모델이 있어야 한다. 플랫폼 기본 모델은 Claude 모델이라 Codex 에 쓸 수 없다.
 * 도구 방식은 AIMBASE 만 쓴다. 연결에 다른 값이 적혀 있으면 그대로 보내 실행기가 사유를 적어 거절한다.
 * Codex 일꾼은 하위 에이전트 끄기, 첨부, 생각 표시를 다루지 않는다.
 */
public class CodexCliAdapter extends ClaudeCliAdapter {

    public static final String PROVIDER = "codex-cli";
    public static final String ENGINE = "codex";
    static final String DEFAULT_TOOL_MODE = "AIMBASE";

    public CodexCliAdapter(ClaudeCliRunnerClient runnerClient,
                           AgentRegistryService agentRegistry,
                           String defaultModel,
                           String toolMode,
                           String configDir,
                           String systemPromptOverride,
                           String runnerApiKey,
                           String routingAgentName,
                           List<String> exposedTools) {
        this(runnerClient, agentRegistry, defaultModel, toolMode, configDir, systemPromptOverride, runnerApiKey,
                routingAgentName, exposedTools, null);
    }

    /** CR-217: 소비앱 공용 실행기 찾기를 붙인 생성자. */
    public CodexCliAdapter(ClaudeCliRunnerClient runnerClient,
                           AgentRegistryService agentRegistry,
                           String defaultModel,
                           String toolMode,
                           String configDir,
                           String systemPromptOverride,
                           String runnerApiKey,
                           String routingAgentName,
                           List<String> exposedTools,
                           SharedRunnerService sharedRunners) {
        super(runnerClient, agentRegistry, defaultModel,
                toolMode == null || toolMode.isBlank() ? DEFAULT_TOOL_MODE : toolMode,
                configDir, systemPromptOverride, runnerApiKey, routingAgentName, true, exposedTools, sharedRunners);
    }

    @Override
    public String getProvider() {
        return PROVIDER;
    }

    @Override
    public boolean supportsThinkingOverride() {
        return false;
    }

    @Override
    public boolean thinksByDefault() {
        return false;
    }

    /** Codex CLI 는 그림만 받는다({@code --image}). PDF 는 서버가 쪽 그림과 뽑은 글로 바꿔 싣는다(CR-212). */
    @Override
    public AdapterCapability capabilities() {
        return AdapterCapability.IMAGE_AND_PDF_TEXT;
    }

    @Override
    protected String engine() {
        return ENGINE;
    }
}
