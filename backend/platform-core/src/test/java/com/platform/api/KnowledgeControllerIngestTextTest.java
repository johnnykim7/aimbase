package com.platform.api;

import com.platform.domain.KnowledgeSourceEntity;
import com.platform.mcp.MCPToolTimeoutException;
import com.platform.rag.IngestionPipeline;
import com.platform.rag.MCPRagClient;
import com.platform.rag.RagIngestBusyException;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** TC-RAG-ING-004: 글 넣기 응답 약속(CR-248, BIZ-369). */
@ExtendWith(MockitoExtension.class)
class KnowledgeControllerIngestTextTest {

    @Mock private KnowledgeSourceRepository knowledgeSourceRepository;
    @Mock private IngestionLogRepository ingestionLogRepository;
    @Mock private EmbeddingRepository embeddingRepository;
    @Mock private IngestionPipeline ingestionPipeline;
    @Mock private MCPRagClient mcpRagClient;
    @Mock private VectorSearcher vectorSearcher;
    @Mock private StorageService storageService;
    @Mock private ProjectResourceRepository projectResourceRepository;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new KnowledgeController(
                        knowledgeSourceRepository, ingestionLogRepository, embeddingRepository,
                        ingestionPipeline, mcpRagClient, vectorSearcher, storageService,
                        projectResourceRepository,
                        new com.platform.session.RagSourceAccess(knowledgeSourceRepository)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        KnowledgeSourceEntity source = new KnowledgeSourceEntity();
        source.setId("src-1");
        lenient().when(knowledgeSourceRepository.findById("src-1")).thenReturn(Optional.of(source));
        lenient().when(mcpRagClient.isAvailable()).thenReturn(true);
    }

    private ResultActions ingest() throws Exception {
        return mvc.perform(post("/api/v1/knowledge-sources/src-1/ingest-text")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"documentId\":\"doc-1\",\"content\":\"본문\"}"));
    }

    @Test
    void success_replacesWithoutDeletingFirst() throws Exception {
        when(mcpRagClient.ingestDocument(any(), any(), any(), any(), any(), any()))
                .thenReturn(Map.of("success", true, "chunks_created", 3));

        ingest().andExpect(status().isAccepted()).andExpect(jsonPath("$.data.success").value(true));

        verify(embeddingRepository, never()).deleteBySourceIdAndDocumentId(any(), any());
    }

    @Test
    void busy_is503WithRetryAfterAndKeepsStoredChunks() throws Exception {
        when(mcpRagClient.ingestDocument(any(), any(), any(), any(), any(), any()))
                .thenThrow(new RagIngestBusyException(15));

        ingest().andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "15"));

        verify(embeddingRepository, never()).deleteBySourceIdAndDocumentId(any(), any());
    }

    @Test
    void timeout_is504WithRetryAfter() throws Exception {
        when(mcpRagClient.ingestDocument(any(), any(), any(), any(), any(), any()))
                .thenThrow(new MCPToolTimeoutException("ingest_document", 180, null));

        ingest().andExpect(status().isGatewayTimeout()).andExpect(header().string("Retry-After", "30"));
    }

    @Test
    void connecting_is503WithRetryAfter() throws Exception {
        doThrow(new RagSidecarConnectingException()).when(mcpRagClient).failIfConnecting();

        ingest().andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "30"));
    }

    @Test
    void deletingUnknownDocument_is200WithZero() throws Exception {
        when(embeddingRepository.deleteBySourceIdAndDocumentId("src-1", "doc-9")).thenReturn(0);

        mvc.perform(delete("/api/v1/knowledge-sources/src-1/documents/doc-9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.deletedChunks").value(0));
    }
}
