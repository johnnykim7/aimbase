"""PY-001: Semantic Chunking MCP Tool.

Splits documents into semantic units using LlamaIndex SemanticSplitter.
Supports semantic, recursive, and fixed strategies.
"""

from llama_index.core.base.embeddings.base import BaseEmbedding
from llama_index.core.node_parser import (
    SemanticSplitterNodeParser,
    SentenceSplitter,
)
from llama_index.core.schema import Document

from rag_pipeline.config import settings
from rag_pipeline.tools.embedder import get_local_model


class _SharedModelEmbedding(BaseEmbedding):
    """LlamaIndex view of the model the embedder already holds.

    LlamaIndex's own HuggingFaceEmbedding loads a second copy of the same weights.
    """

    def _get_text_embeddings(self, texts: list[str]) -> list[list[float]]:
        vectors = get_local_model(self.model_name).encode(
            texts, batch_size=self.embed_batch_size, normalize_embeddings=True
        )
        return vectors.tolist()

    def _get_text_embedding(self, text: str) -> list[float]:
        return self._get_text_embeddings([text])[0]

    def _get_query_embedding(self, query: str) -> list[float]:
        return self._get_text_embedding(query)

    async def _aget_query_embedding(self, query: str) -> list[float]:
        return self._get_query_embedding(query)


def chunk_document(
    content: str,
    strategy: str = "semantic",
    config: dict | None = None,
) -> list[dict]:
    """Split document content into chunks.

    Args:
        content: Raw document text
        strategy: "semantic" | "recursive" | "fixed"
        config: {max_chunk_size, similarity_threshold, overlap}

    Returns:
        List of {content, metadata, token_count}
    """
    if not content or not content.strip():
        return []

    cfg = config or {}
    max_chunk_size = cfg.get("max_chunk_size", settings.DEFAULT_CHUNK_SIZE)
    overlap = cfg.get("overlap", settings.DEFAULT_CHUNK_OVERLAP)
    similarity_threshold = cfg.get(
        "similarity_threshold", settings.DEFAULT_SIMILARITY_THRESHOLD
    )

    doc = Document(text=content)

    if strategy == "semantic":
        embed_model = _SharedModelEmbedding(model_name=settings.DEFAULT_EMBED_MODEL)
        parser = SemanticSplitterNodeParser(
            embed_model=embed_model,
            buffer_size=1,
            breakpoint_percentile_threshold=int(similarity_threshold * 100),
        )
    elif strategy == "recursive":
        parser = SentenceSplitter(
            chunk_size=max_chunk_size,
            chunk_overlap=overlap,
        )
    else:  # fixed
        parser = SentenceSplitter(
            chunk_size=max_chunk_size,
            chunk_overlap=overlap,
            paragraph_separator="\n\n",
        )

    nodes = parser.get_nodes_from_documents([doc])

    chunks = []
    for i, node in enumerate(nodes):
        text = node.get_content()
        chunks.append({
            "content": text,
            "metadata": {
                "chunk_index": i,
                "strategy": strategy,
            },
            "token_count": len(text.split()),  # approximate
        })

    return chunks
