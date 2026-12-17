package com.platform.llm.adapter;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.Model;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.ToolUseBlockParam;
import com.anthropic.models.messages.ThinkingBlock;
import com.anthropic.models.messages.ThinkingConfigEnabled;
import com.anthropic.models.messages.ToolChoice;
import com.anthropic.models.messages.ToolChoiceAny;
import com.anthropic.models.messages.ToolChoiceAuto;
import com.anthropic.models.messages.ToolChoiceNone;
import com.anthropic.models.messages.ToolChoiceTool;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.UrlImageSource;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.ToolCall;
import com.platform.llm.model.UnifiedMessage;
import com.platform.tool.model.UnifiedToolDef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Component
public class AnthropicAdapter implements LLMAdapter {

    private static final Logger log = LoggerFactory.getLogger(AnthropicAdapter.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AnthropicClient client;
    private final int defaultMaxTokens;
    /** CR-048 PRD-302: Adaptive Thinking budget 동적 계산 */
    private final com.platform.llm.thinking.AdaptiveThinkingPolicy adaptiveThinkingPolicy;

    // [input$/MTok, output$/MTok, cacheWrite$/MTok, cacheRead$/MTok]
    private static final Map<String, double[]> COSTS = Map.of(
            "claude-opus-4-6",           new double[]{15.0,  75.0, 18.75, 1.50},
            "claude-sonnet-4-6",         new double[]{ 3.0,  15.0,  3.75, 0.30},
            "claude-sonnet-5-5",         new double[]{ 2.0,  10.0,  2.50, 0.10},
            "claude-haiku-4-5-20251001", new double[]{ 0.25,  1.25, 0.30, 0.03}
    );

    /** CR-047 PRD-300: cache_control 소스별 TTL 분기 (system 1h / tools 5m / messages 미적용) */
    private static final CacheControlEphemeral CACHE_SYSTEM = CacheControlStrategy.SYSTEM_PROMPT.resolve();
    private static final CacheControlEphemeral CACHE_TOOLS  = CacheControlStrategy.TOOL_SCHEMA.resolve();

    /** CR-088: 구조화 출력 가상 tool 이름 — ToolCallHandler 가 루프 종료 시그널로 사용 */
    public static final String STRUCTURED_OUTPUT_TOOL_NAME = "structured_output";

    public AnthropicAdapter(AnthropicClient client,
                           @org.springframework.beans.factory.annotation.Value("${platform.orchestrator.default-max-tokens:16000}") int defaultMaxTokens,
                           com.platform.llm.thinking.AdaptiveThinkingPolicy adaptiveThinkingPolicy) {
        this.client = client;
        this.defaultMaxTokens = defaultMaxTokens;
        this.adaptiveThinkingPolicy = adaptiveThinkingPolicy;
    }

    @Override
    public String getProvider() { return "anthropic"; }

    /** CR-175: ModelConfig 의 생각 모드를 요청마다 읽어 thinking 블록을 붙인다. */
    @Override
    public boolean supportsThinkingOverride() {
        return true;
    }

    @Override
    public AdapterCapability capabilities() {
        // CR-061: Claude 3.5+ 는 이미지 + PDF Document 블록 네이티브 지원
        return AdapterCapability.IMAGE_AND_PDF;
    }

    @Override
    public List<String> getSupportedModels() {
        return List.of("claude-opus-4-6", "claude-sonnet-5-5", "claude-haiku-4-5-20251001");
    }

    @Override
    public CompletableFuture<LLMResponse> chat(LLMRequest request) {
        return CompletableFuture.supplyAsync(() -> {
            long start = Instant.now().toEpochMilli();
            String modelId = extractModelId(request.model());
            AnthropicRequestProfile profile = AnthropicRequestProfile.of(modelId);

            MessageCreateParams.Builder builder = MessageCreateParams.builder()
                    .model(Model.of(modelId))
                    .maxTokens(request.config() != null && request.config().maxTokens() != null
                            ? request.config().maxTokens() : defaultMaxTokens);

            List<MessageParam> userMessages = new ArrayList<>();
            StringBuilder systemText = new StringBuilder();
            for (UnifiedMessage msg : request.messages()) {
                if (msg.role() == UnifiedMessage.Role.SYSTEM) {
                    // 시스템 메시지가 여럿이면(기억, 검색 자료, 위젯 내 선호) 붙여 쓰지 않고 문단으로 가른다.
                    if (!systemText.isEmpty()) systemText.append("\n\n");
                    systemText.append(extractText(msg));
                } else {
                    userMessages.add(toAnthropicMessage(msg));
                }
            }

            // CR-007: Claude 구조화 출력 — system prompt에 스키마 주입 + Tool Use trick
            boolean structuredMode = request.responseSchema() != null && !request.responseSchema().isEmpty();
            if (structuredMode) {
                try {
                    String schemaJson = MAPPER.writeValueAsString(request.responseSchema());
                    systemText.append("\n\n[STRUCTURED OUTPUT INSTRUCTION]\n")
                            .append("You MUST respond by calling the 'structured_output' tool with data matching this JSON Schema:\n")
                            .append(schemaJson)
                            .append("\nDo NOT return plain text. You MUST call the tool.");
                } catch (Exception e) {
                    log.warn("Failed to serialize schema for Anthropic prompt injection: {}", e.getMessage());
                }
            }
            appendForcedToolInstruction(systemText, request, profile);
            // CR-047 PRD-300: System prompt → 1h TTL (long-lived)
            if (!systemText.isEmpty()) {
                builder.systemOfTextBlockParams(List.of(
                        TextBlockParam.builder()
                                .text(systemText.toString())
                                .cacheControl(CACHE_SYSTEM)
                                .build()
                ));
            }
            builder.messages(userMessages);

            // CR-031 PRD-214: Adaptive Thinking — 3모드 분기
            com.platform.llm.model.ThinkingMode thinkingMode = request.config() != null
                    ? request.config().resolveThinkingMode()
                    : com.platform.llm.model.ThinkingMode.DISABLED;

            if (!profile.legacy()) {
                applyAdaptiveThinking(builder, profile, thinkingMode);
            } else if (thinkingMode == com.platform.llm.model.ThinkingMode.ADAPTIVE) {
                // CR-048 PRD-302: 직전 턴 지표 기반 동적 budget 계산
                com.platform.llm.thinking.AdaptiveThinkingInputs inputs = collectAdaptiveInputs(request);
                int dynamicBudget = adaptiveThinkingPolicy.calculate(inputs);
                int maxTok = request.config() != null && request.config().maxTokens() != null
                        ? request.config().maxTokens() : defaultMaxTokens;
                int budget = Math.max(1024, Math.min(dynamicBudget, maxTok - 1));
                builder.enabledThinking(budget);
                log.debug("ADAPTIVE thinking budget={} (toolCalls={}, errors={}, qLen={})",
                        budget, inputs.lastTurnToolCalls(), inputs.lastTurnHadErrors(),
                        inputs.userQuestionLength());
            } else if (thinkingMode == com.platform.llm.model.ThinkingMode.ENABLED) {
                int budget = request.config().thinkingBudgetTokens() != null
                        ? request.config().thinkingBudgetTokens() : 10000;
                int maxTok = request.config().maxTokens() != null
                        ? request.config().maxTokens() : 16000;
                budget = Math.max(1024, Math.min(budget, maxTok - 1));
                builder.enabledThinking(budget);
            } else if (request.config() != null && request.config().temperature() != null) {
                // DISABLED — temperature 설정 가능 (thinking 비활성 시만)
                builder.temperature(request.config().temperature());
            }

            // CR-088: structured tool + 진짜 도구 결합 — 두 종류를 한 ToolUnion 배열에 합쳐 전달.
            // 단독 structured 모드는 기존 CR-007 동작(tool_choice: any) 유지.
            // 결합 모드는 모델이 도구 자율 사용 후 마지막에 structured_output 으로 마무리하도록 prompt 가이드 + tool_choice: auto.
            boolean hasRealTools = request.tools() != null && !request.tools().isEmpty();
            if (structuredMode || hasRealTools) {
                List<ToolUnion> toolUnions = new ArrayList<>();

                if (hasRealTools) {
                    @SuppressWarnings("unchecked")
                    List<Tool> anthropicTools = (List<Tool>) transformToolDefs(request.tools());
                    // CR-047 PRD-300: Tool schemas → 5m TTL (도구 추가/제거 시 자연스러운 invalidation)
                    List<Tool> cachedTools = new ArrayList<>(anthropicTools);
                    if (!cachedTools.isEmpty()) {
                        int last = cachedTools.size() - 1;
                        cachedTools.set(last, cachedTools.get(last).toBuilder()
                                .cacheControl(CACHE_TOOLS)
                                .build());
                    }
                    cachedTools.forEach(t -> toolUnions.add(ToolUnion.Companion.ofTool(t)));
                }

                if (structuredMode) {
                    Map<String, JsonValue> schemaProps = request.responseSchema().entrySet().stream()
                            .collect(Collectors.toMap(Map.Entry::getKey, e -> JsonValue.from(e.getValue())));
                    Tool structuredTool = Tool.builder()
                            .name(STRUCTURED_OUTPUT_TOOL_NAME)
                            .description("Return structured data matching the requested JSON Schema. Call this once you have all the information needed to produce the final structured output.")
                            .inputSchema(Tool.InputSchema.builder()
                                    .type(JsonValue.from("object"))
                                    .putAllAdditionalProperties(schemaProps)
                                    .build())
                            .build();
                    toolUnions.add(ToolUnion.Companion.ofTool(structuredTool));
                }

                builder.tools(toolUnions);

                // tool_choice 정책:
                // - structured 단독: any 강제 (CR-007 기존 동작). 강제를 받지 않는 모델은 auto (CR-213 BIZ-311)
                // - 결합(structured + 진짜 도구): auto — 모델이 도구 사용 마치면 structured_output 호출하도록 prompt 가이드에 의존
                // - 진짜 도구 단독: 요청 toolChoice 매핑 (CR-006)
                if (structuredMode && !hasRealTools) {
                    builder.toolChoice(mapToolChoice("required", profile));
                } else if (hasRealTools && request.toolChoice() != null) {
                    ToolChoice choice = mapToolChoice(request.toolChoice(), profile);
                    if (choice != null) {
                        builder.toolChoice(choice);
                    }
                }
            }

            Message response;
            try {
                response = client.messages().create(builder.build());
            } catch (UnauthorizedException e) {
                throw ApiKeyRejectedException.ofProvider(getProvider(), e); // CR-254
            }
            long latencyMs = Instant.now().toEpochMilli() - start;
            return toLLMResponse(response, request.model(), latencyMs);
        });
    }

    @Override
    public void chatStream(LLMRequest request, Consumer<LLMStreamChunk> chunkConsumer) {
        // CR-045: TenantContext 전파 (자식 가상 스레드에 ThreadLocal 재주입)
        final String propagatedTenantId = com.platform.tenant.TenantContext.getTenantId();
        Thread.ofVirtual().start(() -> {
            if (propagatedTenantId != null) {
                com.platform.tenant.TenantContext.setTenantId(propagatedTenantId);
            }
            try {
            long start = Instant.now().toEpochMilli();
            String modelId = extractModelId(request.model());
            AnthropicRequestProfile profile = AnthropicRequestProfile.of(modelId);
            String responseId = "msg_" + System.currentTimeMillis();

            MessageCreateParams.Builder builder = MessageCreateParams.builder()
                    .model(Model.of(modelId))
                    .maxTokens(request.config() != null && request.config().maxTokens() != null
                            ? request.config().maxTokens() : defaultMaxTokens);

            List<MessageParam> userMessages = new ArrayList<>();
            StringBuilder streamSystemText = new StringBuilder();
            for (UnifiedMessage msg : request.messages()) {
                if (msg.role() == UnifiedMessage.Role.SYSTEM) {
                    if (!streamSystemText.isEmpty()) streamSystemText.append("\n\n");
                    streamSystemText.append(extractText(msg));
                } else {
                    userMessages.add(toAnthropicMessage(msg));
                }
            }
            appendForcedToolInstruction(streamSystemText, request, profile);
            if (!streamSystemText.isEmpty()) {
                builder.systemOfTextBlockParams(List.of(
                        TextBlockParam.builder()
                                .text(streamSystemText.toString())
                                .cacheControl(CACHE_SYSTEM)
                                .build()
                ));
            }
            builder.messages(userMessages);

            // CR-045 Phase 2-B: 스트리밍에도 tools + tool_choice 전달 (비스트리밍 경로와 동일)
            if (request.tools() != null && !request.tools().isEmpty()) {
                @SuppressWarnings("unchecked")
                List<Tool> anthropicTools = (List<Tool>) transformToolDefs(request.tools());
                List<Tool> cachedTools = new ArrayList<>(anthropicTools);
                if (!cachedTools.isEmpty()) {
                    int last = cachedTools.size() - 1;
                    cachedTools.set(last, cachedTools.get(last).toBuilder()
                            .cacheControl(CACHE_TOOLS)
                            .build());
                }
                List<ToolUnion> toolUnions = cachedTools.stream()
                        .map(t -> ToolUnion.Companion.ofTool(t))
                        .toList();
                builder.tools(toolUnions);
                if (request.toolChoice() != null) {
                    ToolChoice choice = mapToolChoice(request.toolChoice(), profile);
                    if (choice != null) builder.toolChoice(choice);
                }
            }

            // CR-031 PRD-214: 스트리밍에도 Adaptive Thinking 3모드 적용
            com.platform.llm.model.ThinkingMode streamThinkingMode = request.config() != null
                    ? request.config().resolveThinkingMode()
                    : com.platform.llm.model.ThinkingMode.DISABLED;

            if (!profile.legacy()) {
                applyAdaptiveThinking(builder, profile, streamThinkingMode);
            } else if (streamThinkingMode == com.platform.llm.model.ThinkingMode.ADAPTIVE) {
                String reqModel = request.model() != null ? request.model() : "";
                if (reqModel.contains("opus-4-6") || reqModel.contains("sonnet-4-6")) {
                    builder.enabledThinking(0);
                } else {
                    int budget = request.config().thinkingBudgetTokens() != null
                            ? request.config().thinkingBudgetTokens() : 10000;
                    int maxTok = request.config().maxTokens() != null
                            ? request.config().maxTokens() : 16000;
                    budget = Math.max(1024, Math.min(budget, maxTok - 1));
                    builder.enabledThinking(budget);
                }
            } else if (streamThinkingMode == com.platform.llm.model.ThinkingMode.ENABLED) {
                int budget = request.config().thinkingBudgetTokens() != null
                        ? request.config().thinkingBudgetTokens() : 10000;
                int maxTok = request.config().maxTokens() != null
                        ? request.config().maxTokens() : 16000;
                budget = Math.max(1024, Math.min(budget, maxTok - 1));
                builder.enabledThinking(budget);
            }

            MessageAccumulator accumulator = MessageAccumulator.create();
            try (var stream = client.messages().createStreaming(builder.build())) {
                stream.stream().forEach(event -> {
                    accumulator.accumulate(event);
                    if (event.isContentBlockDelta()) {
                        var delta = event.asContentBlockDelta().delta();
                        if (delta.isText()) {
                            String text = delta.asText().text();
                            chunkConsumer.accept(LLMStreamChunk.text(responseId, request.model(), text));
                        } else if (delta.isThinking()) {
                            // CR-030: thinking delta는 별도 타입으로 전달
                            String thinking = delta.asThinking().thinking();
                            chunkConsumer.accept(LLMStreamChunk.thinking(responseId, request.model(), thinking));
                        }
                    }
                });
                var finalMsg = accumulator.message();
                TokenUsage usage = new TokenUsage(
                        (int) finalMsg.usage().inputTokens(),
                        (int) finalMsg.usage().outputTokens()
                );
                // CR-045 Phase 2-B: finishReason + toolUses를 완료 청크에 실어 보냄.
                // Anthropic SDK의 stopReason()은 Optional<StopReason>을 반환하므로 asString() 사용.
                String stopReason = finalMsg.stopReason()
                        .map(StopReason::asString).orElse("end_turn");
                LLMResponse.FinishReason fr = switch (stopReason) {
                    case "tool_use"   -> LLMResponse.FinishReason.TOOL_USE;
                    case "max_tokens" -> LLMResponse.FinishReason.MAX_TOKENS;
                    default           -> LLMResponse.FinishReason.END;
                };
                @SuppressWarnings("unchecked")
                List<com.platform.llm.model.ToolCall> toolUses =
                        (List<com.platform.llm.model.ToolCall>) (List<?>) parseToolCalls(finalMsg);
                chunkConsumer.accept(LLMStreamChunk.done(responseId, request.model(), usage, fr, toolUses));
            } catch (Exception e) {
                log.error("Anthropic streaming error", e);
                chunkConsumer.accept(new LLMStreamChunk("error", request.model(), null, true, null));
            }
            } finally {
                com.platform.tenant.TenantContext.clear();
            }
        });
    }

    @Override
    public Object transformToolDefs(List<UnifiedToolDef> tools) {
        return tools.stream().map(t -> {
            Map<String, JsonValue> jsonSchema = t.inputSchema().entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, e -> JsonValue.from(e.getValue())));
            return Tool.builder()
                    .name(t.name())
                    .description(t.description())
                    .inputSchema(Tool.InputSchema.builder()
                            .type(JsonValue.from("object"))
                            .putAllAdditionalProperties(jsonSchema)
                            .build())
                    .build();
        }).toList();
    }

    @Override
    public List<ToolCall> parseToolCalls(Object nativeResponse) {
        if (!(nativeResponse instanceof com.anthropic.models.messages.Message message)) {
            return List.of();
        }
        return message.content().stream()
                .filter(ContentBlock::isToolUse)
                .map(b -> {
                    ToolUseBlock toolUse = b.asToolUse();
                    return new ToolCall(
                            toolUse.id(),
                            toolUse.name(),
                            jsonValueToMap(toolUse._input())
                    );
                })
                .toList();
    }

    // ─── Private Helpers ────────────────────────────────────────────────

    /**
     * CR-006: toolChoice 문자열을 Anthropic ToolChoice로 매핑.
     * - "auto" / null → ToolChoice.ofAuto
     * - "none" → null (tools 전달하되 tool_choice 미설정 → Anthropic 기본 동작)
     * - "required" → ToolChoice.ofAny
     * - 그 외 → ToolChoice.ofTool (특정 도구 강제)
     *
     * <p>CR-213 BIZ-311: 강제를 받지 않는 모델은 required 와 도구 이름도 auto 로 보낸다.
     * 부르게 하는 것은 시스템 글 지시가 맡는다({@link #appendForcedToolInstruction}).
     */
    private ToolChoice mapToolChoice(String toolChoice, AnthropicRequestProfile profile) {
        if (!profile.legacy() && !"none".equals(toolChoice)) {
            return ToolChoice.ofAuto(ToolChoiceAuto.builder().build());
        }
        return switch (toolChoice) {
            case "auto" -> ToolChoice.ofAuto(ToolChoiceAuto.builder().build());
            case "none" -> ToolChoice.ofNone(ToolChoiceNone.builder().build());
            case "required" -> ToolChoice.ofAny(ToolChoiceAny.builder().build());
            default -> ToolChoice.ofTool(
                    ToolChoiceTool.builder().name(toolChoice).build());
        };
    }

    private static void appendForcedToolInstruction(StringBuilder systemText, LLMRequest request,
                                                    AnthropicRequestProfile profile) {
        String choice = request.toolChoice();
        boolean hasTools = request.tools() != null && !request.tools().isEmpty();
        if (profile.legacy() || !hasTools || choice == null
                || "auto".equals(choice) || "none".equals(choice)) {
            return;
        }
        if (!systemText.isEmpty()) systemText.append("\n\n");
        systemText.append("[TOOL USE INSTRUCTION]\n").append("required".equals(choice)
                ? "You MUST call at least one of the provided tools before answering."
                : "You MUST call the '" + choice + "' tool before answering.");
    }

    /** CR-213 BIZ-311: 생각 예산을 받지 않는 모델의 생각하기. SDK 2.12.0 에 이 값들의 타입이 없어 본문 칸으로 싣는다. */
    private static void applyAdaptiveThinking(MessageCreateParams.Builder builder, AnthropicRequestProfile profile,
                                              com.platform.llm.model.ThinkingMode mode) {
        profile.thinkingBody(mode != com.platform.llm.model.ThinkingMode.DISABLED)
                .forEach((key, value) -> builder.putAdditionalBodyProperty(key, JsonValue.from(value)));
    }

    private String extractModelId(String model) {
        return model.contains("/") ? model.substring(model.indexOf("/") + 1) : model;
    }

    /** UnifiedMessage content에서 텍스트 추출 */
    private String extractText(UnifiedMessage msg) {
        return msg.content().stream()
                .filter(b -> b instanceof com.platform.llm.model.ContentBlock.Text)
                .map(b -> ((com.platform.llm.model.ContentBlock.Text) b).text())
                .reduce("", (a, s) -> a + s);
    }

    private MessageParam toAnthropicMessage(UnifiedMessage msg) {
        return switch (msg.role()) {
            case ASSISTANT -> {
                boolean hasToolUse = msg.content().stream()
                        .anyMatch(b -> b instanceof com.platform.llm.model.ContentBlock.ToolUse);
                if (hasToolUse) {
                    // 어시스턴트가 tool_use 블록 포함 시 → ContentBlockParam 목록으로 변환
                    List<ContentBlockParam> params = msg.content().stream()
                            .map(b -> {
                                if (b instanceof com.platform.llm.model.ContentBlock.Text text) {
                                    return ContentBlockParam.ofText(
                                            TextBlockParam.builder().text(text.text()).build());
                                } else if (b instanceof com.platform.llm.model.ContentBlock.ToolUse tu) {
                                    Map<String, JsonValue> inputJson = tu.input().entrySet().stream()
                                            .collect(Collectors.toMap(
                                                    Map.Entry::getKey,
                                                    e -> JsonValue.from(e.getValue())));
                                    return ContentBlockParam.ofToolUse(
                                            ToolUseBlockParam.builder()
                                                    .id(tu.id())
                                                    .name(tu.name())
                                                    .input(ToolUseBlockParam.Input.builder()
                                                            .additionalProperties(inputJson)
                                                            .build())
                                                    .build());
                                }
                                return ContentBlockParam.ofText(
                                        TextBlockParam.builder().text("").build());
                            })
                            .toList();
                    yield MessageParam.builder()
                            .role(MessageParam.Role.ASSISTANT)
                            .contentOfBlockParams(params)
                            .build();
                }
                // 일반 텍스트 어시스턴트 메시지
                yield MessageParam.builder()
                        .role(MessageParam.Role.ASSISTANT)
                        .content(extractText(msg))
                        .build();
            }
            case TOOL_RESULT -> {
                // tool_result는 Anthropic에서 USER 역할 메시지로 전달
                List<ContentBlockParam> params = msg.content().stream()
                        .filter(b -> b instanceof com.platform.llm.model.ContentBlock.ToolResult)
                        .map(b -> {
                            com.platform.llm.model.ContentBlock.ToolResult tr =
                                    (com.platform.llm.model.ContentBlock.ToolResult) b;
                            return ContentBlockParam.ofToolResult(
                                    ToolResultBlockParam.builder()
                                            .toolUseId(tr.toolUseId())
                                            .content(tr.content())
                                            .build());
                        })
                        .toList();
                yield MessageParam.builder()
                        .role(MessageParam.Role.USER)
                        .contentOfBlockParams(params)
                        .build();
            }
            default -> {
                // PRD-111 + CR-061: 멀티모달 — Image / Document 블록 포함 시 ContentBlockParam 목록으로 변환
                boolean hasMultimodal = msg.content().stream()
                        .anyMatch(b -> b instanceof com.platform.llm.model.ContentBlock.Image
                                || b instanceof com.platform.llm.model.ContentBlock.Document);
                if (hasMultimodal) {
                    List<ContentBlockParam> params = msg.content().stream()
                            .map(b -> {
                                if (b instanceof com.platform.llm.model.ContentBlock.Image img) {
                                    return toImageBlockParam(img);
                                } else if (b instanceof com.platform.llm.model.ContentBlock.Document doc) {
                                    return toDocumentBlockParam(doc);
                                } else if (b instanceof com.platform.llm.model.ContentBlock.Text text) {
                                    return ContentBlockParam.ofText(
                                            TextBlockParam.builder().text(text.text()).build());
                                }
                                return ContentBlockParam.ofText(
                                        TextBlockParam.builder().text("").build());
                            })
                            .toList();
                    yield MessageParam.builder()
                            .role(MessageParam.Role.USER)
                            .contentOfBlockParams(params)
                            .build();
                }
                yield MessageParam.builder()
                        .role(MessageParam.Role.USER)
                        .content(extractText(msg))
                        .build();
            }
        };
    }

    /** PRD-111: Image ContentBlock → Anthropic ImageBlockParam (base64 또는 URL) */
    private ContentBlockParam toImageBlockParam(com.platform.llm.model.ContentBlock.Image img) {
        if (img.isBase64()) {
            Base64ImageSource.MediaType mediaType = switch (img.mediaType()) {
                case "image/png" -> Base64ImageSource.MediaType.IMAGE_PNG;
                case "image/gif" -> Base64ImageSource.MediaType.IMAGE_GIF;
                case "image/webp" -> Base64ImageSource.MediaType.IMAGE_WEBP;
                default -> Base64ImageSource.MediaType.IMAGE_JPEG;
            };
            return ContentBlockParam.ofImage(
                    ImageBlockParam.builder()
                            .source(Base64ImageSource.builder()
                                    .data(img.data())
                                    .mediaType(mediaType)
                                    .build())
                            .build());
        } else if (img.isUrl()) {
            return ContentBlockParam.ofImage(
                    ImageBlockParam.builder()
                            .source(UrlImageSource.builder()
                                    .url(img.url())
                                    .build())
                            .build());
        }
        return ContentBlockParam.ofText(TextBlockParam.builder().text("[unsupported image]").build());
    }

    /** CR-061: Document ContentBlock → Anthropic DocumentBlockParam (Base64 PDF). */
    private ContentBlockParam toDocumentBlockParam(com.platform.llm.model.ContentBlock.Document doc) {
        if (doc.isBase64() && "application/pdf".equals(doc.mediaType())) {
            return ContentBlockParam.ofDocument(
                    DocumentBlockParam.builder()
                            .source(DocumentBlockParam.Source.ofBase64(
                                    Base64PdfSource.builder()
                                            .data(doc.data())
                                            .build()))
                            .build());
        }
        String hint = doc.filename() != null ? doc.filename() : "document";
        return ContentBlockParam.ofText(TextBlockParam.builder()
                .text("[unsupported document: " + hint + "]").build());
    }

    private LLMResponse toLLMResponse(com.anthropic.models.messages.Message msg,
                                       String modelId, long latencyMs) {
        List<com.platform.llm.model.ContentBlock> content = msg.content().stream()
                .map(block -> {
                    // CR-030: Extended Thinking 블록 처리
                    if (block.isThinking()) {
                        ThinkingBlock tb = block.asThinking();
                        return (com.platform.llm.model.ContentBlock)
                                new com.platform.llm.model.ContentBlock.Thinking(
                                        tb.thinking(), tb.signature());
                    } else if (block.isText()) {
                        return (com.platform.llm.model.ContentBlock)
                                new com.platform.llm.model.ContentBlock.Text(block.asText().text());
                    } else if (block.isToolUse()) {
                        ToolUseBlock tu = block.asToolUse();
                        // CR-007: structured_output 가상 도구 → Structured 블록으로 변환
                        if ("structured_output".equals(tu.name())) {
                            Map<String, Object> data = jsonValueToMap(tu._input());
                            return (com.platform.llm.model.ContentBlock)
                                    new com.platform.llm.model.ContentBlock.Structured("structured_output", data);
                        }
                        return (com.platform.llm.model.ContentBlock)
                                new com.platform.llm.model.ContentBlock.ToolUse(
                                        tu.id(), tu.name(), jsonValueToMap(tu._input()));
                    }
                    return (com.platform.llm.model.ContentBlock)
                            new com.platform.llm.model.ContentBlock.Text("");
                })
                .toList();

        int cacheCreate = msg.usage().cacheCreationInputTokens().orElse(0L).intValue();
        int cacheRead   = msg.usage().cacheReadInputTokens().orElse(0L).intValue();
        TokenUsage usage = new TokenUsage(
                (int) msg.usage().inputTokens(),
                (int) msg.usage().outputTokens(),
                cacheCreate,
                cacheRead
        );

        // [input, output, cacheWrite, cacheRead] in $/MTok
        double[] c = COSTS.getOrDefault(extractModelId(modelId), new double[]{3.0, 15.0, 3.75, 0.30});
        double cost = (usage.inputTokens()              * c[0]
                     + usage.outputTokens()             * c[1]
                     + usage.cacheCreationInputTokens() * c[2]
                     + usage.cacheReadInputTokens()     * c[3]) / 1_000_000;

        String stopReasonStr = msg.stopReason().map(StopReason::asString).orElse("end_turn");
        LLMResponse.FinishReason finishReason = switch (stopReasonStr) {
            case "tool_use"   -> LLMResponse.FinishReason.TOOL_USE;
            case "max_tokens" -> LLMResponse.FinishReason.MAX_TOKENS;
            default           -> LLMResponse.FinishReason.END;
        };

        List<ToolCall> toolCalls = parseToolCalls(msg);
        return new LLMResponse(msg.id(), modelId, content, toolCalls, usage, finishReason, latencyMs, cost);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> jsonValueToMap(Object jsonValue) {
        try {
            String json = MAPPER.writeValueAsString(jsonValue);
            return MAPPER.readValue(json, Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }

    /**
     * CR-048 PRD-302: Adaptive Thinking 입력 지표 수집.
     * messages 리스트를 뒤에서부터 훑어 직전 턴 tool_use 수, 에러 발생, 현재 사용자 질문 길이를 추출.
     */
    private com.platform.llm.thinking.AdaptiveThinkingInputs collectAdaptiveInputs(LLMRequest request) {
        List<UnifiedMessage> msgs = request.messages();
        if (msgs == null || msgs.isEmpty()) {
            return com.platform.llm.thinking.AdaptiveThinkingInputs.empty();
        }

        int userQuestionLength = 0;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            UnifiedMessage m = msgs.get(i);
            if (m.role() == UnifiedMessage.Role.USER) {
                String text = extractText(m);
                userQuestionLength = text != null ? text.length() : 0;
                break;
            }
        }

        int toolCalls = 0;
        boolean hadErrors = false;
        for (int i = msgs.size() - 1; i >= 0; i--) {
            UnifiedMessage m = msgs.get(i);
            if (m.content() == null) continue;
            for (com.platform.llm.model.ContentBlock block : m.content()) {
                if (block instanceof com.platform.llm.model.ContentBlock.ToolUse) {
                    toolCalls++;
                } else if (block instanceof com.platform.llm.model.ContentBlock.ToolResult tr) {
                    String c = tr.content();
                    if (c != null && (c.startsWith("Error:")
                            || c.contains("TOOL_RESULT_FORBIDDEN")
                            || c.contains("TOOL_RESULT_NOT_FOUND")
                            || c.contains("blocked by policy hook"))) {
                        hadErrors = true;
                    }
                }
            }
            // 현재 턴(마지막 assistant tool_use + 그 직전 tool_result 블록)까지만 집계
            if (m.role() == UnifiedMessage.Role.USER && i < msgs.size() - 1) break;
        }

        return new com.platform.llm.thinking.AdaptiveThinkingInputs(
                toolCalls, hadErrors, userQuestionLength);
    }
}
