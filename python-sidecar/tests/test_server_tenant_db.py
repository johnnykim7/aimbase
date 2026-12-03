"""TC-PY-RAG-015, 016 (CR-207): every RAG tool accepts tenant_db.

The backend adds tenant_db to every call of this server (CR-142). FastMCP
rejects an argument a tool does not declare, so rerank_results failed on
every tenant request and search fell back to the hybrid score.
"""

import json

from fastmcp import Client

from rag_pipeline import server
from rag_pipeline.db import current_db_name


def _input_schema(tool) -> dict:
    # FastMCP 4 renamed inputSchema to input_schema; the image installs the latest release.
    return getattr(tool, "input_schema", None) or tool.inputSchema


async def test_every_tool_declares_tenant_db():
    """TC-PY-RAG-015: the input schema of every registered tool has tenant_db."""
    async with Client(server.mcp) as client:
        tools = await client.list_tools()

    assert tools
    missing = [
        t.name for t in tools
        if server.TENANT_DB_ARG not in (_input_schema(t).get("properties") or {})
    ]
    assert missing == []


async def test_rerank_results_accepts_tenant_db(monkeypatch):
    """TC-PY-RAG-016: rerank_results runs with tenant_db and binds that database."""
    seen = {}

    def fake_rerank(query, documents, top_k, model):
        seen["db"] = current_db_name()
        return [{**d, "rerank_score": 1.5} for d in documents][:top_k]

    monkeypatch.setattr("rag_pipeline.tools.reranker.rerank_results", fake_rerank)
    documents = [
        {"content": "상속 포기는 3개월 안에 합니다.", "metadata": {}, "vector_score": 0.82},
    ]

    async with Client(server.mcp) as client:
        result = await client.call_tool("rerank_results", {
            "query": "상속 포기 기한",
            "documents": json.dumps(documents, ensure_ascii=False),
            "top_k": 1,
            "tenant_db": "aimbase_lexflow",
        })

    body = json.loads(result.content[0].text)
    assert body["results"][0]["rerank_score"] == 1.5
    assert body["results"][0]["vector_score"] == 0.82
    assert seen["db"] == "aimbase_lexflow"
