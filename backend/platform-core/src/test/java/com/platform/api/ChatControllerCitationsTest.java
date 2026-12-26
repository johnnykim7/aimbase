package com.platform.api;

import com.platform.orchestrator.stream.StreamEvent;
import com.platform.image.ImageGenerationService;
import com.platform.image.ImageGenerationSettings;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.TokenUsage;
import com.platform.orchestrator.ChatResponse;
import com.platform.orchestrator.OrchestratorEngine;
import com.platform.session.ConversationRewindService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 비스트림 대화 응답에도 출처를 싣는다(CR-058 API 가이드 § 17-4, CR-208). */
@ExtendWith(MockitoExtension.class)
class ChatControllerCitationsTest {

    @Mock private OrchestratorEngine orchestrator;
    @Mock private com.platform.config.WorkspaceProperties workspaceProperties;
    @Mock private com.platform.session.CancellationRegistry cancellationRegistry;
    @Mock private com.platform.attachment.AttachmentService attachmentService;
    @Mock private com.platform.attachment.PdfTextExtractor pdfTextExtractor;
    @Mock private com.platform.attachment.PdfVisionResolver pdfVisionResolver;
    @Mock private com.platform.llm.LLMAdapterRegistry adapterRegistry;
    @Mock private com.platform.artifact.ArtifactService artifactService;
    @Mock private com.platform.llm.ConnectionAdapterFactory connectionAdapterFactory;
    @Mock private ConversationRewindService rewindService;
    @Mock private com.platform.session.ChatWidgetSettingsService widgetSettings;
    @Mock private ImageGenerationService imageGeneration;
    @Mock private ImageGenerationSettings imageSettings;
    @Mock private com.platform.session.ChatSessionOwnership sessionAccess;
    @Mock private com.platform.session.SharedConversationService sharedConversations;
    @Mock private com.platform.session.RagSourceAccess ragSourceAccess;
    /** CR-233: 위젯 토큰 잠금. 이 시험의 토큰은 연결 고정과 위임이 없어 요청 연결을 그대로 돌려준다 */
    @Mock private com.platform.session.WidgetChatLock chatLock;

    @org.junit.jupiter.api.BeforeEach
    void passThroughChatLock() {
        org.mockito.Mockito.lenient().when(chatLock.pin(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> new com.platform.session.WidgetChatLock.Target(inv.getArgument(0), inv.getArgument(1)));
    }

    @InjectMocks private ChatController controller;

    private static final List<Map<String, Object>> CITATIONS =
            List.of(Map.of("index", 1, "source_id", "kb_office_a", "document_id", "office_a_guide"));

    @Test
    void 자료를_쓴_답은_출처와_자료_사용_여부를_싣는다() {
        Map<String, Object> body = controller.toChatCompletionResponse(response("cache-hit", CITATIONS, true));

        assertThat(body.get("citations")).isEqualTo(CITATIONS);
        assertThat(body.get("rag_used")).isEqualTo(true);
    }

    @Test
    void 자료를_쓰지_않은_답은_출처_칸을_싣지_않는다() {
        Map<String, Object> body = controller.toChatCompletionResponse(response("c1", null, null));

        assertThat(body).doesNotContainKeys("citations", "rag_used");
    }

    private static ChatResponse response(String id, List<Map<String, Object>> citations, Boolean ragUsed) {
        return new ChatResponse(id, "model", null, List.of(new ContentBlock.Text("답")), List.of(),
                new TokenUsage(0, 0), 0.0, null, citations, ragUsed);
    }

    /** TC-USG-005 */
    @Test
    void 스트림_끝_이벤트에_토큰_사용량을_싣는다() {
        assertThat(ChatController.donePayload(new StreamEvent.Done(new TokenUsage(2, 258, 100, 900))))
                .containsEntry("done", true)
                .containsEntry("usage", Map.of("input_tokens", 2, "output_tokens", 258,
                        "cache_creation_input_tokens", 100, "cache_read_input_tokens", 900));
        assertThat(ChatController.donePayload(new StreamEvent.Done(null))).containsOnlyKeys("done");
        assertThat(ChatController.donePayload(new StreamEvent.Done(new TokenUsage(0, 0)))).containsOnlyKeys("done");
    }
}
