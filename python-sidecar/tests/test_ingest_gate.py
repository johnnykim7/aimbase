"""Ingest turn-taking (CR-248, BIZ-369)."""

import json
import threading
import time

import anyio
import pytest
from fastmcp import Client

from rag_pipeline import server
from rag_pipeline.ingest_gate import IngestGate

DONE = {"success": True}


async def _run_together(*calls):
    results = [None] * len(calls)

    async def one(index, call):
        results[index] = await call()

    async with anyio.create_task_group() as group:
        for index, call in enumerate(calls):
            group.start_soon(one, index, call)
            await anyio.sleep(0.02)
    return results


async def test_one_ingest_runs_at_a_time():
    """TC-PY-RAG-017"""
    gate = IngestGate(max_concurrency=1, wait_seconds=5, retry_after_seconds=15)
    lock = threading.Lock()
    running = 0
    most = 0

    def ingest():
        nonlocal running, most
        with lock:
            running += 1
            most = max(most, running)
        time.sleep(0.1)
        with lock:
            running -= 1
        return DONE

    results = await _run_together(
        *(lambda i=i: gate.run(("db", "src", f"doc-{i}"), ingest) for i in range(3))
    )

    assert results == [DONE] * 3
    assert most == 1


async def test_call_without_a_turn_is_told_to_come_back():
    """TC-PY-RAG-018"""
    gate = IngestGate(max_concurrency=1, wait_seconds=0.1, retry_after_seconds=15)
    ran = []

    first, second = await _run_together(
        lambda: gate.run(("db", "src", "doc-1"), lambda: time.sleep(0.5) or DONE),
        lambda: gate.run(("db", "src", "doc-2"), lambda: ran.append("doc-2") or DONE),
    )

    assert first == DONE
    assert second["success"] is False
    assert second["busy"] is True
    assert second["retry_after_seconds"] == 15
    assert ran == []
    assert await gate.run(("db", "src", "doc-2"), lambda: DONE) == DONE


async def test_same_document_is_refused_at_once():
    """TC-PY-RAG-019"""
    gate = IngestGate(max_concurrency=1, wait_seconds=30, retry_after_seconds=15)
    key = ("db", "src", "doc-1")

    async def again():
        started = time.monotonic()
        result = await gate.run(key, lambda: DONE)
        return result, time.monotonic() - started

    first, (second, waited), other_db = await _run_together(
        lambda: gate.run(key, lambda: time.sleep(0.4) or DONE),
        again,
        lambda: gate.run(("other-db", "src", "doc-1"), lambda: DONE),
    )

    assert first == DONE
    assert second["busy"] is True
    assert waited < 0.2
    assert other_db == DONE


async def test_turn_is_released_when_ingest_fails():
    gate = IngestGate(max_concurrency=1, wait_seconds=0.1, retry_after_seconds=15)

    def fail():
        raise RuntimeError("broken")

    with pytest.raises(RuntimeError):
        await gate.run(("db", "src", "doc-1"), fail)

    assert await gate.run(("db", "src", "doc-1"), lambda: DONE) == DONE


async def test_caller_that_leaves_while_waiting_never_runs():
    gate = IngestGate(max_concurrency=1, wait_seconds=30, retry_after_seconds=15)
    ran = []

    async with anyio.create_task_group() as group:
        group.start_soon(gate.run, ("db", "src", "doc-1"), lambda: time.sleep(0.4) or DONE)
        await anyio.sleep(0.05)
        with anyio.move_on_after(0.1):
            await gate.run(("db", "src", "doc-2"), lambda: ran.append("doc-2") or DONE)

    assert ran == []


async def test_ingest_tool_uses_the_tenant_database_in_its_key(monkeypatch):
    """The same document number in two tenants is two documents."""
    seen = []

    class _Gate:
        async def run(self, key, ingest):
            seen.append(key)
            return DONE

    monkeypatch.setattr(server, "ingest_gate", _Gate())

    async with Client(server.mcp) as client:
        for db in ("aimbase_one", "aimbase_two"):
            result = await client.call_tool("ingest_document", {
                "source_id": "src", "content": "본문", "document_id": "doc-1", "tenant_db": db,
            })
            assert json.loads(result.content[0].text) == DONE

    assert seen == [("aimbase_one", "src", "doc-1"), ("aimbase_two", "src", "doc-1")]
