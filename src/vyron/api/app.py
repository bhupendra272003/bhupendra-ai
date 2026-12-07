import sqlite3
from contextlib import asynccontextmanager
from pathlib import Path

import httpx
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from vyron.config.settings import get_settings
from vyron.providers.ollama import OllamaProvider

settings = get_settings()


def init_database(db_path: Path) -> None:
    db_path.parent.mkdir(parents=True, exist_ok=True)
    with sqlite3.connect(db_path) as connection:
        connection.execute(
            """CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                conversation_id TEXT NOT NULL,
                role TEXT NOT NULL CHECK(role IN ('user', 'assistant')),
                content TEXT NOT NULL,
                created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
            )"""
        )
        connection.commit()


def save_message(db_path: Path, conversation_id: str, role: str, content: str) -> None:
    with sqlite3.connect(db_path) as connection:
        connection.execute(
            "INSERT INTO messages (conversation_id, role, content) VALUES (?, ?, ?)",
            (conversation_id, role, content),
        )
        connection.commit()


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings.data_dir.mkdir(parents=True, exist_ok=True)
    settings.log_dir.mkdir(parents=True, exist_ok=True)
    init_database(settings.data_dir / "vyron.db")
    yield


app = FastAPI(title=settings.app_name, version="0.1.0", lifespan=lifespan)


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=8000)
    conversation_id: str = Field(default="default", min_length=1, max_length=128)
    provider: str = Field(default="ollama", pattern="^ollama$")


class ChatResponse(BaseModel):
    conversation_id: str
    provider: str
    reply: str


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok", "service": "vyron-ai", "version": "0.1.0"}


@app.post("/api/v1/chat", response_model=ChatResponse)
async def chat(request: ChatRequest) -> ChatResponse:
    db_path = settings.data_dir / "vyron.db"
    save_message(db_path, request.conversation_id, "user", request.message)
    provider = OllamaProvider(settings.ollama_base_url, settings.ollama_model)
    try:
        reply = await provider.chat(request.message)
    except (httpx.HTTPError, RuntimeError) as exc:
        raise HTTPException(status_code=502, detail=f"Local AI provider error: {exc}") from exc
    save_message(db_path, request.conversation_id, "assistant", reply)
    return ChatResponse(conversation_id=request.conversation_id, provider="ollama", reply=reply)
