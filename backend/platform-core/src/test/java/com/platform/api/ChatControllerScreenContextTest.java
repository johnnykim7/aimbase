package com.platform.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.UnifiedMessage;
import com.platform.orchestrator.ChatRequest;
import com.platform.orchestrator.OrchestratorEngine;
import com.platform.orchestrator.ScreenContextMessages;
import com.platform.repository.PromptTemplateRepository;
import com.platform.service.PromptTemplateService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** CR-202 TC-CHT-176 대화 요청 screen_context 가 이번 질문 앞 두 구획으로 ChatRequest 에 실린다(PRD-666). */
@ExtendWith(MockitoExtension.class)
class ChatControllerScreenContextTest {

    @Mock private OrchestratorEngine orchestrator;
    @Mock private com.platform.config.WorkspaceProperties workspaceProperties;
    @Mock private com.platform.session.CancellationRegistry cancellationRegistry;
    @Mock private com.platform.attachment.AttachmentService attachmentService;
    @Mock private com.platform.attachment.PdfTextExtractor pdfTextExtractor;
    @Mock private com.platform.attachment.PdfVisionResolver pdfVisionResolver;
    @Mock private com.platform.llm.LLMAdapterRegistry adapterRegistry;
    @Mock private com.platform.artifact.ArtifactService artifactService;
    @Mock private com.platform.llm.ConnectionAdapterFactory connectionAdapterFactory;
    @Mock private com.platform.session.ConversationRewindService rewindService;
    @Mock private com.platform.session.ChatWidgetSettingsService widgetSettings;
    @Mock private com.platform.session.ChatProjectService chatProjectService;
    @Mock private com.platform.repository.ConversationSessionRepository sessionRepository;
    @Mock private com.platform.session.ChatSessionOwnership sessionAccess;
    @Mock private com.platform.session.SharedConversationService sharedConversations;
    @Mock private com.platform.chatdoc.DocumentEditService documentEditService;
    @Mock private com.platform.session.RagSourceAccess ragSourceAccess;
    @Spy private ScreenContextMessages screenContextMessages =
            new ScreenContextMessages(new PromptTemplateService(mock(PromptTemplateRepository.class)));
    /** CR-233: 위젯 토큰 잠금. 이 시험의 토큰은 연결 고정과 위임이 없어 요청 연결을 그대로 돌려준다 */
    @Mock private com.platform.session.WidgetChatLock chatLock;

    @org.junit.jupiter.api.BeforeEach
    void passThroughChatLock() {
        org.mockito.Mockito.lenient().when(chatLock.pin(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> new com.platform.session.WidgetChatLock.Target(inv.getArgument(0), inv.getArgument(1)));
    }

    @InjectMocks private ChatController controller;

    @Test
    @DisplayName("TC-CHT-176 1 screen_context 가 있으면 화면 지시, 참고 자료, 질문 순서로 실린다")
    void screen_context_becomes_two_blocks() {
        List<UnifiedMessage> sent = send(Map.of("instructions", "사건 화면이다", "data", Map.of("summary", "원고 주장")));

        assertThat(sent).extracting(UnifiedMessage::role).containsExactly(
                UnifiedMessage.Role.SYSTEM, UnifiedMessage.Role.SYSTEM, UnifiedMessage.Role.USER);
        assertThat(text(sent.get(0))).startsWith("# Current screen context").contains("사건 화면이다");
        assertThat(text(sent.get(1))).contains("<screen_data>", "원고 주장");
        assertThat(text(sent.get(2))).isEqualTo("질문");
    }

    @Test
    @DisplayName("TC-CHT-176 2 screen_context 가 없으면 요청 메시지 그대로")
    void no_screen_context_keeps_messages() {
        List<UnifiedMessage> sent = send(null);
        assertThat(sent).hasSize(1);
        assertThat(text(sent.get(0))).isEqualTo("질문");
    }

    @Test
    @DisplayName("TC-CHT-176 3 screen_context 가 객체가 아니면 요청 본문을 읽지 못한다(400)")
    void non_object_is_unreadable() {
        ObjectMapper json = new ObjectMapper();
        for (String bad : List.of("\"abc\"", "[1]")) {
            String body = "{\"messages\":[{\"role\":\"user\",\"content\":\"q\"}],\"screen_context\":" + bad + "}";
            assertThatThrownBy(() -> json.readValue(body, ChatController.ChatCompletionRequest.class))
                    .as(bad).isInstanceOf(MismatchedInputException.class);
        }
    }

    private List<UnifiedMessage> send(Map<String, Object> screenContext) {
        ArgumentCaptor<ChatRequest> captured = ArgumentCaptor.forClass(ChatRequest.class);
        when(orchestrator.chat(captured.capture())).thenThrow(new UnsupportedOperationException("stop"));
        // 모델에 보낼 요청만 본다. 모델을 부르는 자리에서 멈춘다
        catchThrowable(() -> controller.completions(new ChatController.ChatCompletionRequest(
                null, "s-1", List.of(new ChatController.MessageDto("user", "질문")),
                false, false, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, screenContext)));
        return captured.getValue().messages();
    }

    private static String text(UnifiedMessage m) {
        return ((ContentBlock.Text) m.content().get(0)).text();
    }
}
