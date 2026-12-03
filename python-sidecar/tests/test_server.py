"""TC-PY-RAG-007: MCP Server integration test.

Verifies that the FastMCP server correctly exposes all RAG tools.
"""

from fastmcp import Client

from rag_pipeline.server import mcp


async def _list_tools():
    async with Client(mcp) as client:
        return await client.list_tools()


class TestMCPServerTools:
    """TC-PY-RAG-007: MCP server tool registration."""

    async def test_all_tools_registered(self):
        """All 5 RAG pipeline tools should be registered."""
        tool_names = {tool.name for tool in await _list_tools()}

        expected_tools = {
            "chunk_document",
            "embed_texts",
            "search_hybrid",
            "rerank_results",
            "ingest_document",
            "parse_document",
        }

        assert expected_tools.issubset(tool_names), (
            f"Missing tools: {expected_tools - tool_names}"
        )

    async def test_tool_descriptions_present(self):
        """Each tool should have a description."""
        for tool in await _list_tools():
            assert tool.description, f"Tool '{tool.name}' has no description"
