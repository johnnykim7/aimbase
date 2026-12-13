package com.platform.api;

import com.platform.rag.IngestionPipeline;
import com.platform.rag.MCPRagClient;
import com.platform.rag.RagSidecarConnectingException;
import com.platform.rag.VectorSearcher;
import com.platform.repository.EmbeddingRepository;
import com.platform.repository.IngestionLogRepository;
import com.platform.repository.KnowledgeSourceRepository;
import com.platform.repository.ProjectResourceRepository;
import com.platform.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * CR-243: 검색 서버에 붙기 전의 지식 검색은 소스를 정하지 않아도 빈 결과가 아니라 503(IllegalStateException)으로 끝난다.
 * 소스를 정하지 않은 검색은 소스별 실패를 삼켜, 막지 않으면 「결과 없음」 으로 보인다.
 */
@ExtendWith(MockitoExtension.class)
class KnowledgeControllerSidecarConnectingTest {

    @Mock private KnowledgeSourceRepository knowledgeSourceRepository;
    @Mock private IngestionLogRepository ingestionLogRepository;
    @Mock private EmbeddingRepository embeddingRepository;
    @Mock private IngestionPipeline ingestionPipeline;
    @Mock private MCPRagClient mcpRagClient;
    @Mock private VectorSearcher vectorSearcher;
    @Mock private StorageService storageService;
    @Mock private ProjectResourceRepository projectResourceRepository;

    private KnowledgeController controller;

    @BeforeEach
    void setUp() {
        controller = new KnowledgeController(
                knowledgeSourceRepository, ingestionLogRepository, embeddingRepository,
                ingestionPipeline, mcpRagClient, vectorSearcher, storageService,
                projectResourceRepository, new com.platform.session.RagSourceAccess(knowledgeSourceRepository));
        doThrow(new RagSidecarConnectingException()).when(mcpRagClient).failIfConnecting();
    }

    @Test
    void searchAcrossSources_whenSidecarConnecting_failsInsteadOfEmptyResult() {
        assertThatThrownBy(() -> controller.search(new KnowledgeController.SearchRequest("반품 오류", null, 5)))
                .isInstanceOf(RagSidecarConnectingException.class);
        verifyNoInteractions(vectorSearcher);
    }

    @Test
    void searchOneSource_whenSidecarConnecting_fails() {
        assertThatThrownBy(() -> controller.search(new KnowledgeController.SearchRequest("반품 오류", "src-1", 5)))
                .isInstanceOf(RagSidecarConnectingException.class);
        verifyNoInteractions(vectorSearcher);
    }
}
