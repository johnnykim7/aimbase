package com.platform.api;

import com.platform.config.WorkspaceProperties;
import com.platform.domain.ConversationSessionEntity;
import com.platform.repository.ConversationSessionRepository;
import com.platform.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-255 TC-TWS-012: 작업 폴더를 받는 요청은 다른 회사 폴더를 400 으로 거절한다. */
class WorkspaceFolderRequestTest {

    @TempDir
    Path base;

    private final ConversationSessionRepository sessions = mock(ConversationSessionRepository.class);
    private final ConversationSessionEntity session = new ConversationSessionEntity();
    private WorkspaceProperties props;
    private ConversationController conversations;
    private String mine;
    private String theirs;

    @BeforeEach
    void setUp() {
        props = new WorkspaceProperties();
        props.setBase(base.toString());
        props.setWhitelistRoots(List.of(base.toString()));
        mine = base.resolve("tenant_a/general").toString();
        theirs = base.resolve("tenant_b/general").toString();
        session.setSessionId("s1");
        when(sessions.findBySessionId("s1")).thenReturn(Optional.of(session));
        conversations = new ConversationController(sessions, null, null, null, props);
        TenantContext.setTenantId("tenant_a");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("대화 정보 수정과 대화 미리 만들기")
    void conversation_workspace_ref() {
        assertBadRequest(() -> conversations.updateMeta("s1", Map.of("workspaceRef", theirs)));
        assertBadRequest(() -> conversations.create(Map.of("sessionId", "s1", "workspaceRef", theirs)));
        verify(sessions, never()).save(any());

        conversations.updateMeta("s1", Map.of("workspaceRef", mine));
        assertThat(session.getWorkspaceRef()).isEqualTo(mine);
        Map<String, Object> cleared = new HashMap<>();
        cleared.put("workspaceRef", null);
        conversations.updateMeta("s1", cleared);
        assertThat(session.getWorkspaceRef()).isNull();
    }

    @Test
    @DisplayName("대화 요청의 working_directory")
    void chat_working_directory() {
        ChatController chat = mock(ChatController.class);
        ReflectionTestUtils.setField(chat, "workspaceProperties", props);

        assertBadRequest(() -> validate(chat, theirs));
        assertBadRequest(() -> validate(chat, base.toString()));
        assertThatCode(() -> validate(chat, mine)).doesNotThrowAnyException();
        assertThatCode(() -> validate(chat, null)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("작업 폴더 목록에는 자기 회사 폴더만 나온다")
    void workspace_list_hides_other_tenants() throws Exception {
        Files.createDirectories(Path.of(mine));
        Files.createDirectories(Path.of(theirs));

        Object listed = new WorkspaceController(props).list().data();

        assertThat(String.valueOf(listed)).contains("tenant_a").doesNotContain("tenant_b");
    }

    private static void validate(ChatController chat, String folder) {
        ReflectionTestUtils.invokeMethod(chat, "validateWorkingDirectory", folder, "s1");
    }

    private static void assertBadRequest(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
