"""Turn-taking for ingest calls (BIZ-369).

Embedding a document keeps every core busy and holds the model's working memory,
so concurrent ingests only slow each other down until the container runs out of
memory. One ingest runs at a time; a call that does not get its turn soon is told
to come back instead of piling up here.
"""

from collections.abc import Callable

import anyio
import anyio.to_thread

from rag_pipeline.config import settings

IngestKey = tuple[str, str, str]


class IngestGate:
    def __init__(self, max_concurrency: int, wait_seconds: float, retry_after_seconds: int):
        self._turn = anyio.Semaphore(max_concurrency)
        # Own thread budget, so waiting or running ingests never take the threads searches use.
        self._threads = anyio.CapacityLimiter(max_concurrency)
        self._wait_seconds = wait_seconds
        self._retry_after_seconds = retry_after_seconds
        self._active: set[IngestKey] = set()

    async def run(self, key: IngestKey, ingest: Callable[[], dict]) -> dict:
        """Run ingest when its turn comes, or return a busy result.

        key is (database, source ID, document ID). The same document is refused at
        once while an earlier call for it waits or runs: a caller that timed out and
        sends it again would otherwise do the same work twice.
        """
        if key in self._active:
            return self._busy(key, "The same document is still being ingested")

        self._active.add(key)
        try:
            has_turn = False
            with anyio.move_on_after(self._wait_seconds):
                await self._turn.acquire()
                has_turn = True
            if not has_turn:
                return self._busy(key, "Another document is being ingested")
            try:
                # A started ingest is not abandoned when its caller disconnects: the
                # thread keeps running, so the turn has to stay taken until it ends.
                return await anyio.to_thread.run_sync(ingest, limiter=self._threads)
            finally:
                self._turn.release()
        finally:
            self._active.discard(key)

    def _busy(self, key: IngestKey, reason: str) -> dict:
        return {
            "source_id": key[1],
            "document_id": key[2],
            "chunks_created": 0,
            "success": False,
            "busy": True,
            "retry_after_seconds": self._retry_after_seconds,
            "errors": [{"error": f"{reason}. Retry later."}],
        }


ingest_gate = IngestGate(
    settings.INGEST_MAX_CONCURRENCY,
    settings.INGEST_WAIT_SECONDS,
    settings.INGEST_RETRY_AFTER_SECONDS,
)
