"""RAG Pipeline configuration."""

import os


class Settings:
    # Database
    DB_HOST: str = os.getenv("DB_HOST", "localhost")
    DB_PORT: int = int(os.getenv("DB_PORT", "5432"))
    DB_NAME: str = os.getenv("DB_NAME", "aimbase_tenant_dev")
    DB_USER: str = os.getenv("DB_USER", "platform")
    DB_PASSWORD: str = os.getenv("DB_PASSWORD", "platform")

    # Embedding (BGE-M3: 다국어 오픈소스 최상위, 한국어 강함)
    # 환경변수로 교체 가능: KoSimCSE(768), OpenAI API 등
    DEFAULT_EMBED_MODEL: str = os.getenv("DEFAULT_EMBED_MODEL", "BAAI/bge-m3")
    EMBED_DIMENSIONS: int = int(os.getenv("EMBED_DIMENSIONS", "1024"))

    # Chunking
    DEFAULT_CHUNK_SIZE: int = int(os.getenv("DEFAULT_CHUNK_SIZE", "512"))
    DEFAULT_CHUNK_OVERLAP: int = int(os.getenv("DEFAULT_CHUNK_OVERLAP", "128"))
    DEFAULT_SIMILARITY_THRESHOLD: float = float(os.getenv("DEFAULT_SIMILARITY_THRESHOLD", "0.7"))

    # Reranking
    DEFAULT_RERANK_MODEL: str = os.getenv("DEFAULT_RERANK_MODEL", "cross-encoder/ms-marco-MiniLM-L-6-v2")

    # Ingest turn-taking (BIZ-369)
    INGEST_MAX_CONCURRENCY: int = int(os.getenv("INGEST_MAX_CONCURRENCY", "1"))
    INGEST_WAIT_SECONDS: float = float(os.getenv("INGEST_WAIT_SECONDS", "20"))
    INGEST_RETRY_AFTER_SECONDS: int = int(os.getenv("INGEST_RETRY_AFTER_SECONDS", "15"))

    # Server
    MCP_HOST: str = os.getenv("MCP_HOST", "0.0.0.0")
    MCP_PORT: int = int(os.getenv("MCP_PORT", "8002"))
    # 쉬는 연결을 닫기까지의 시간(초). api(JDK HttpClient)는 30초 쉰 연결을 닫는다. 이보다 짧으면 api 가 막 닫힌
    # 연결로 요청을 보내 세션을 새로 맺고, 그때 돌던 다른 호출이 끊긴다.
    MCP_KEEP_ALIVE_SECONDS: int = int(os.getenv("MCP_KEEP_ALIVE_SECONDS", "75"))

    # CR-036: Aimbase BE API (프롬프트 템플릿 벌크 로드)
    AIMBASE_API_URL: str = os.getenv("AIMBASE_API_URL", "http://localhost:8181")

    def db_url_for(self, db_name: str) -> str:
        """Build a connection URL for an arbitrary database (CR-142: tenant routing)."""
        return f"postgresql://{self.DB_USER}:{self.DB_PASSWORD}@{self.DB_HOST}:{self.DB_PORT}/{db_name}"

    @property
    def db_url(self) -> str:
        return self.db_url_for(self.DB_NAME)


settings = Settings()
