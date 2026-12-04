package com.platform.companydb;

import com.platform.llm.adapter.AdapterCapability;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ToolCall;
import com.platform.tool.builtin.CompanyDbQueryTool;
import com.platform.tool.model.UnifiedToolDef;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * CR-215: 회사 시스템 조회 범위를 연 LLM_CALL 단계의 CLI 요청마다 통로 aimbase-data 와 company_db_query 를 싣는다
 * (BIZ-318). 통로 세션 번호는 run 번호이고, 도구는 그 번호로 단계가 연 범위를 찾는다.
 *
 * <p>단계 안의 모든 호출(나눠 읽기, 계획, 합치기, 구조화 출력 다시 묻기)이 같은 통로를 갖도록 어댑터를 감싼다.
 * 그 밖의 동작은 감싼 어댑터에 그대로 맡긴다.
 */
public final class CompanyDbChannelAdapter implements LLMAdapter {

    private static final List<String> TOOLS = List.of(CompanyDbQueryTool.NAME);

    private final LLMAdapter delegate;
    private final String runId;

    public CompanyDbChannelAdapter(LLMAdapter delegate, String runId) {
        this.delegate = delegate;
        this.runId = runId;
    }

    LLMRequest withChannel(LLMRequest request) {
        return request.withDataChannel(runId, TOOLS);
    }

    @Override
    public String getProvider() {
        return delegate.getProvider();
    }

    @Override
    public List<String> getSupportedModels() {
        return delegate.getSupportedModels();
    }

    @Override
    public CompletableFuture<LLMResponse> chat(LLMRequest request) {
        return delegate.chat(withChannel(request));
    }

    @Override
    public void chatStream(LLMRequest request, Consumer<LLMStreamChunk> chunkConsumer) {
        delegate.chatStream(withChannel(request), chunkConsumer);
    }

    @Override
    public Object transformToolDefs(List<UnifiedToolDef> tools) {
        return delegate.transformToolDefs(tools);
    }

    @Override
    public List<ToolCall> parseToolCalls(Object nativeResponse) {
        return delegate.parseToolCalls(nativeResponse);
    }

    @Override
    public boolean supports(String modelId) {
        return delegate.supports(modelId);
    }

    @Override
    public boolean supportsThinkingOverride() {
        return delegate.supportsThinkingOverride();
    }

    @Override
    public boolean thinksByDefault() {
        return delegate.thinksByDefault();
    }

    @Override
    public AdapterCapability capabilities() {
        return delegate.capabilities();
    }

    @Override
    public void cleanupSession(String sessionId) {
        delegate.cleanupSession(sessionId);
    }

    @Override
    public void cleanupSessionsByPrefix(String runIdPrefix) {
        delegate.cleanupSessionsByPrefix(runIdPrefix);
    }

    @Override
    public void interrupt(String sessionId) {
        delegate.interrupt(sessionId);
    }
}
