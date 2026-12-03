package com.platform.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.tool.ToolFilterContext;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 응답 캐시 열쇠(CR-208, BIZ-307).
 *
 * <p>답은 모델에 가는 입력이 모두 같을 때만 다시 쓸 수 있다. 그래서 요청 칸을 골라 담지 않고
 * 자료 검색, 기억, 화면 맥락, 지시를 모두 붙인 뒤의 메시지 전부와 모델 설정, 도구 설정을 해시한다.
 * 칸을 골라 담으면 나중에 답을 바꾸는 입력이 늘 때 열쇠에서 빠진다(자료 ID 가 그렇게 빠졌다).
 *
 * @param scopeKey        마지막 사용자 메시지의 글을 뺀 입력의 해시. 비슷한 질문 찾기는 이 값이 같은 캐시끼리만 견준다
 * @param cacheKey        scopeKey 에 그 글을 더한 해시. 같은 질문 찾기의 열쇠
 * @param semanticAllowed 마지막 사용자 메시지가 글로만 되어 있을 때만 참이다. 그림이나 PDF 가 붙으면 질문 글이 같아도 답이 다르다
 */
public record ResponseCacheKey(String scopeKey, String cacheKey, boolean semanticAllowed) {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);

    /**
     * 메시지 밖에서 답을 바꾸는 입력. 그룹 요청이면 connectionId 는 고른 구성원이다.
     *
     * @param workingDirectory 요청이 정한 작업 폴더. 실행기는 그 폴더의 지침 파일을 읽어 답이 달라진다.
     *                         세션 없는 대화에 자동으로 잡는 폴더는 요청마다 새로 만든 빈 폴더라 넣지 않는다.
     *                         넣으면 같은 질문도 열쇠가 매번 달라진다
     */
    public record Scope(String tenantId, String connectionId, String model, String ragSourceId,
                        ModelConfig modelConfig, boolean actionsEnabled, String toolChoice,
                        ToolFilterContext toolFilter, String toolModeOverride, String systemPromptOverride,
                        boolean dataTools, boolean fileCreate, String workingDirectory, String turnInstruction) {
    }

    public static ResponseCacheKey of(Scope scope, List<UnifiedMessage> messages) {
        int question = lastUserIndex(messages);
        List<String> questionTexts = new ArrayList<>();
        boolean textOnly = question >= 0;

        List<Object> serialized = new ArrayList<>();
        for (int i = 0; i < messages.size(); i++) {
            UnifiedMessage m = messages.get(i);
            List<Object> blocks = new ArrayList<>();
            for (ContentBlock b : m.content()) {
                if (i == question && b instanceof ContentBlock.Text t) {
                    blocks.add(fields("type", "question"));
                    questionTexts.add(t.text());
                } else {
                    if (i == question) textOnly = false;
                    blocks.add(block(b));
                }
            }
            serialized.add(fields("role", m.role().name(), "turn_scoped", m.turnScoped(), "blocks", blocks));
        }

        Map<String, Object> input = fields(
                "tenant", scope.tenantId(),
                "connection", scope.connectionId(),
                "model", scope.model(),
                "rag_source", scope.ragSourceId(),
                "model_config", scope.modelConfig(),
                "actions_enabled", scope.actionsEnabled(),
                "tool_choice", scope.toolChoice(),
                "tool_filter", scope.toolFilter(),
                "tool_mode", scope.toolModeOverride(),
                "system_prompt_override", scope.systemPromptOverride(),
                "data_tools", scope.dataTools(),
                "file_create", scope.fileCreate(),
                "working_directory", scope.workingDirectory(),
                "turn_instruction", scope.turnInstruction(),
                "messages", serialized);

        String scopeKey = sha256(input);
        String cacheKey = sha256(List.of(scopeKey, questionTexts));
        return new ResponseCacheKey(scopeKey, cacheKey, textOnly && !questionTexts.isEmpty());
    }

    private static int lastUserIndex(List<UnifiedMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).role() == UnifiedMessage.Role.USER) return i;
        }
        return -1;
    }

    private static Map<String, Object> block(ContentBlock b) {
        return switch (b) {
            case ContentBlock.Text t -> fields("type", "text", "text", t.text());
            case ContentBlock.Image img -> fields("type", "image",
                    "media_type", img.mediaType(), "data", img.data(), "url", img.url());
            case ContentBlock.Document d -> fields("type", "document",
                    "media_type", d.mediaType(), "data", d.data(), "url", d.url(), "filename", d.filename());
            case ContentBlock.ToolUse u -> fields("type", "tool_use", "id", u.id(), "name", u.name(), "input", u.input());
            case ContentBlock.ToolResult r -> fields("type", "tool_result", "tool_use_id", r.toolUseId(), "content", r.content());
            case ContentBlock.Structured s -> fields("type", "structured", "schema", s.schema(), "data", s.data());
            case ContentBlock.Thinking th -> fields("type", "thinking", "thinking", th.thinking(), "signature", th.signature());
        };
    }

    /** 값에 null 이 올 수 있어 Map.of 를 쓰지 않는다. */
    private static Map<String, Object> fields(Object... keyValues) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put((String) keyValues[i], keyValues[i + 1]);
        }
        return m;
    }

    /** 그림, PDF 의 base64 가 커서 글로 한 번 더 만들지 않고 해시로 바로 흘린다. */
    private static String sha256(Object value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (OutputStream out = new DigestOutputStream(OutputStream.nullOutputStream(), digest)) {
                MAPPER.writeValue(out, value);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
