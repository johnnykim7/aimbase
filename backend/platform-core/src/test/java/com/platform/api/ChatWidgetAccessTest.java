package com.platform.api;

import com.platform.auth.UserPrincipal;
import com.platform.session.ChatOwner;
import com.platform.session.ChatProjectService;
import com.platform.session.ChatRejectedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * TC-CHT-049 (CR-178 BIZ-170, PRD-427): 위젯 토큰의 관리용 대화 API 차단, user_ref 없는 위젯 토큰의 목록 차단,
 * 남의 프로젝트로 대화를 시작하면 응답을 시작하기 전에 404.
 */
@ExtendWith(MockitoExtension.class)
class ChatWidgetAccessTest {

    @Mock private com.platform.orchestrator.OrchestratorEngine orchestrator;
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
    @Mock private ChatProjectService chatProjectService;
    @Mock private com.platform.repository.ConversationSessionRepository sessionRepository;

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

    @InjectMocks private ChatController chatController;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void widget_token_cannot_use_admin_conversation_api() {
        signIn(widget(null));
        ConversationController controller = new ConversationController(null, null, null, null, null);

        assertRejected(controller::rejectWidgetToken, HttpStatus.FORBIDDEN, "widget_forbidden");

        signIn(login());
        assertThatCode(controller::rejectWidgetToken).doesNotThrowAnyException();
    }

    @Test
    void widget_token_without_user_ref_cannot_open_history_or_projects() {
        signIn(widget(null));
        assertRejected(ChatHistoryController::requireOwner, HttpStatus.FORBIDDEN, "widget_user_required");

        signIn(widget("u-77"));
        assertThat(ChatHistoryController.requireOwner()).isEqualTo("u-77");
    }

    @Test
    void starting_a_conversation_in_someone_elses_project_is_404_before_answering() {
        signIn(widget("u-77"));
        String othersProject = "5f0c3c1e-1111-4222-8333-944455556666";
        when(sessionRepository.findBySessionIdIncludingDeleted("s-new")).thenReturn(Optional.empty());
        when(chatProjectService.requireOwned(eq("u-77"), eq(othersProject)))
                .thenThrow(new ChatRejectedException(HttpStatus.NOT_FOUND, "project_not_found"));

        assertRejected(() -> chatController.completions(request("s-new", othersProject)),
                HttpStatus.NOT_FOUND, "project_not_found");
        verifyNoInteractions(orchestrator, rewindService);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-CHT-160 2 허용 목록 밖 자료의 대화 요청은 응답을 시작하기 전에 404 rag_source_not_found")
    void a_source_outside_the_token_list_is_404_before_answering() {
        signIn(widget("u-77"));
        doThrow(new ChatRejectedException(HttpStatus.NOT_FOUND, "rag_source_not_found"))
                .when(ragSourceAccess).resolve("kb_other");

        assertRejected(() -> chatController.completions(request("s-new", "kb_other", true)),
                HttpStatus.NOT_FOUND, "rag_source_not_found");
        verifyNoInteractions(orchestrator, rewindService, chatProjectService);
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-CHT-160 6 정해진 자료가 ChatRequest.ragSourceId 에 실려 검색으로 간다")
    void the_resolved_source_is_sent_with_the_request() {
        signIn(widget("u-77"));
        when(ragSourceAccess.resolve(null)).thenReturn("kb_a");
        ArgumentCaptor<com.platform.orchestrator.ChatRequest> sent =
                ArgumentCaptor.forClass(com.platform.orchestrator.ChatRequest.class);
        when(orchestrator.chat(sent.capture())).thenThrow(new UnsupportedOperationException("stop"));

        // 검색으로 보낸 요청만 본다. 모델을 부르는 자리에서 멈춘다
        org.assertj.core.api.Assertions.catchThrowable(() -> chatController.completions(request("s-new", null, false)));

        assertThat(sent.getValue().ragSourceId()).isEqualTo("kb_a");
        assertThat(sent.getValue().actionsEnabled()).isFalse();
        assertThat(sent.getValue().toolFilter()).isNull();
    }

    @Test
    @org.junit.jupiter.api.DisplayName("TC-CHT-221 위임 대화는 서버가 도구를 켜고 연결 상한 도구만 붙인 도구로 싣는다")
    void delegated_turn_turns_tools_on_within_the_ceiling() {
        signIn(widget("u-78"));
        when(chatLock.delegated()).thenReturn(true);
        when(chatLock.capTools(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new com.platform.session.WidgetChatLock.ToolCap(List.of("http_request"), List.of("bash")));
        ArgumentCaptor<com.platform.orchestrator.ChatRequest> sent =
                ArgumentCaptor.forClass(com.platform.orchestrator.ChatRequest.class);
        when(orchestrator.chat(sent.capture())).thenThrow(new UnsupportedOperationException("stop"));

        org.assertj.core.api.Assertions.catchThrowable(() -> chatController.completions(request("", null, false)));

        assertThat(sent.getValue().actionsEnabled()).isTrue();
        assertThat(sent.getValue().toolFilter().allowedTools()).containsExactly("http_request");
        assertThat(sent.getValue().toolFilter().excludeTools()).contains("bash");
        assertThat(sent.getValue().toolFilter().attachedTools()).containsExactly("http_request");
        assertThat(sent.getValue().sessionId()).isNotBlank();
    }

    private static ChatController.ChatCompletionRequest request(String sessionId, String ragSourceId, boolean stream) {
        return new ChatController.ChatCompletionRequest(
                null, sessionId, List.of(new ChatController.MessageDto("user", "질문")),
                stream, false, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, ragSourceId);
    }

    private static ChatController.ChatCompletionRequest request(String sessionId, String chatProjectId) {
        return new ChatController.ChatCompletionRequest(
                "claude-sonnet-4-5", sessionId,
                List.of(new ChatController.MessageDto("user", "질문")),
                true, false, null, null, null, null, null, null, null, null,
                null, null, null, chatProjectId);
    }

    private static UserPrincipal widget(String userRef) {
        Map<String, Object> permissions = userRef == null ? Map.of() : Map.of(ChatOwner.USER_REF_KEY, userRef);
        return new UserPrincipal("widget-sub", null, "tenant-a", ChatOwner.WIDGET_ROLE, permissions);
    }

    private static UserPrincipal login() {
        return new UserPrincipal("user-1", "a@example.com", "tenant-a", "ADMIN", Map.of());
    }

    private static void signIn(UserPrincipal principal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                       HttpStatus status, String code) {
        assertThatThrownBy(call).isInstanceOf(ChatRejectedException.class).hasMessage(code)
                .extracting("status").isEqualTo(status);
    }
}
