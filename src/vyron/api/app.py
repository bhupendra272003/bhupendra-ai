import re
import sqlite3
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Any, Literal

import httpx
from fastapi import FastAPI, HTTPException, Query
from pydantic import BaseModel, Field

from vyron.config.settings import get_settings
from vyron.providers.ollama import OllamaProvider
from vyron.providers.openai_responses import OpenAIResponsesProvider
from vyron.tools import TOOL_CATALOG, ToolExecutionError, execute_tool

settings = get_settings()


def init_database(db_path: Path) -> None:
    db_path.parent.mkdir(parents=True, exist_ok=True)
    with sqlite3.connect(db_path) as connection:
        connection.execute("""CREATE TABLE IF NOT EXISTS messages (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            conversation_id TEXT NOT NULL,
            role TEXT NOT NULL CHECK(role IN ('user', 'assistant')),
            content TEXT NOT NULL,
            created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
        )""")
        connection.execute("""CREATE VIRTUAL TABLE IF NOT EXISTS messages_fts
            USING fts5(content, conversation_id UNINDEXED, role UNINDEXED,
            content='messages', content_rowid='id')""")
        connection.executescript("""
            CREATE TRIGGER IF NOT EXISTS messages_ai AFTER INSERT ON messages BEGIN
              INSERT INTO messages_fts(rowid, content, conversation_id, role)
              VALUES (new.id, new.content, new.conversation_id, new.role);
            END;
            CREATE TRIGGER IF NOT EXISTS messages_ad AFTER DELETE ON messages BEGIN
              INSERT INTO messages_fts(messages_fts, rowid, content, conversation_id, role)
              VALUES ('delete', old.id, old.content, old.conversation_id, old.role);
            END;
            CREATE TRIGGER IF NOT EXISTS messages_au AFTER UPDATE ON messages BEGIN
              INSERT INTO messages_fts(messages_fts, rowid, content, conversation_id, role)
              VALUES ('delete', old.id, old.content, old.conversation_id, old.role);
              INSERT INTO messages_fts(rowid, content, conversation_id, role)
              VALUES (new.id, new.content, new.conversation_id, new.role);
            END;
        """)
        connection.execute("""INSERT INTO messages_fts(rowid, content, conversation_id, role)
            SELECT m.id, m.content, m.conversation_id, m.role FROM messages m
            WHERE NOT EXISTS (SELECT 1 FROM messages_fts f WHERE f.rowid=m.id)""")
        connection.execute("""CREATE TABLE IF NOT EXISTS tool_audit (
            id INTEGER PRIMARY KEY AUTOINCREMENT, tool_name TEXT NOT NULL, path TEXT,
            status TEXT NOT NULL, detail TEXT NOT NULL,
            created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
        )""")
        connection.commit()


def save_message(db_path: Path, conversation_id: str, role: str, content: str) -> None:
    with sqlite3.connect(db_path) as connection:
        connection.execute("INSERT INTO messages (conversation_id, role, content) VALUES (?, ?, ?)",
                           (conversation_id, role, content))


def recent_messages(db_path: Path, conversation_id: str, limit: int = 12) -> list[dict]:
    with sqlite3.connect(db_path) as connection:
        connection.row_factory = sqlite3.Row
        rows = connection.execute(
            "SELECT role, content, created_at FROM messages WHERE conversation_id=? "
            "ORDER BY id DESC LIMIT ?", (conversation_id, limit)).fetchall()
    return [dict(row) for row in reversed(rows)]


def search_messages(db_path: Path, query: str, conversation_id: str | None,
                    limit: int) -> list[dict]:
    terms = re.findall(r"[A-Za-z0-9_]+", query)
    if not terms:
        return []
    match_query = " AND ".join(f'"{term}"' for term in terms)
    sql = ("SELECT m.conversation_id, m.role, m.content, m.created_at "
           "FROM messages_fts f JOIN messages m ON m.id=f.rowid WHERE messages_fts MATCH ?")
    params: list[object] = [match_query]
    if conversation_id:
        sql += " AND m.conversation_id=?"
        params.append(conversation_id)
    sql += " ORDER BY m.id DESC LIMIT ?"
    params.append(limit)
    with sqlite3.connect(db_path) as connection:
        connection.row_factory = sqlite3.Row
        return [dict(row) for row in connection.execute(sql, params).fetchall()]


def audit_tool(db_path: Path, tool_name: str, path: str | None,
               status: str, detail: str) -> None:
    with sqlite3.connect(db_path) as connection:
        connection.execute(
            "INSERT INTO tool_audit (tool_name, path, status, detail) VALUES (?, ?, ?, ?)",
            (tool_name, path, status, detail[:300]))


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings.data_dir.mkdir(parents=True, exist_ok=True)
    settings.log_dir.mkdir(parents=True, exist_ok=True)
    (settings.data_dir / "workspace").mkdir(parents=True, exist_ok=True)
    init_database(settings.data_dir / "vyron.db")
    yield


app = FastAPI(title=settings.app_name, version="0.4.0", lifespan=lifespan)


class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=8000)
    conversation_id: str = Field(default="default", min_length=1, max_length=128)
    provider: Literal["ollama", "openai"] = "ollama"
    cloud_consent: bool = False


class ChatResponse(BaseModel):
    conversation_id: str
    provider: str
    reply: str


class ToolExecutionRequest(BaseModel):
    arguments: dict[str, Any] = Field(default_factory=dict)
    approved: bool = False


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok", "service": "vyron-ai", "version": "0.4.0"}


@app.get("/api/v1/providers")
async def providers() -> dict[str, object]:
    return {"local": {"name": "ollama", "available": True, "default": True},
            "cloud": {"name": "openai",
                      "enabled": settings.cloud_enabled and bool(settings.openai_api_key),
                      "requires_per_request_consent": True}}


@app.get("/api/v1/conversations/{conversation_id}/messages")
async def conversation_history(conversation_id: str,
                               limit: int = Query(default=50, ge=1, le=200)):
    rows = recent_messages(settings.data_dir / "vyron.db", conversation_id, limit)
    return {"conversation_id": conversation_id, "messages": rows}


@app.get("/api/v1/memory/search")
async def memory_search(q: str = Query(min_length=1, max_length=200),
                        conversation_id: str | None = Query(default=None, min_length=1, max_length=128),
                        limit: int = Query(default=20, ge=1, le=100)):
    rows = search_messages(settings.data_dir / "vyron.db", q, conversation_id, limit)
    return {"query": q, "count": len(rows), "results": rows}


@app.get("/api/v1/tools")
async def list_tools() -> dict[str, object]:
    return {"tools": TOOL_CATALOG, "execution_policy": "explicit_approval_per_call"}


@app.post("/api/v1/tools/{tool_name}/execute")
async def run_tool(tool_name: str, request: ToolExecutionRequest) -> dict[str, object]:
    if tool_name not in TOOL_CATALOG:
        raise HTTPException(status_code=404, detail="Unknown VYRON tool.")
    db_path = settings.data_dir / "vyron.db"
    path = request.arguments.get("path")
    safe_path = path if isinstance(path, str) else None
    if not request.approved:
        audit_tool(db_path, tool_name, safe_path, "denied", "Explicit approval was not supplied.")
        raise HTTPException(status_code=403, detail="Approval required. Review this exact action and approve it.")
    try:
        result = execute_tool(tool_name, request.arguments, settings.data_dir / "workspace")
    except ToolExecutionError as exc:
        audit_tool(db_path, tool_name, safe_path, "rejected", str(exc))
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    audit_tool(db_path, tool_name, safe_path, "success", "Approved tool execution completed.")
    return {"tool": tool_name, "status": "success", "result": result}


@app.get("/api/v1/tools/audit")
async def tool_audit(limit: int = Query(default=50, ge=1, le=200)):
    with sqlite3.connect(settings.data_dir / "vyron.db") as connection:
        connection.row_factory = sqlite3.Row
        rows = connection.execute(
            "SELECT id, tool_name, path, status, detail, created_at "
            "FROM tool_audit ORDER BY id DESC LIMIT ?", (limit,)).fetchall()
    return {"events": [dict(row) for row in rows]}


@app.post("/api/v1/chat", response_model=ChatResponse)
async def chat(request: ChatRequest) -> ChatResponse:
    db_path = settings.data_dir / "vyron.db"
    if request.provider == "openai":
        if not request.cloud_consent:
            raise HTTPException(status_code=403, detail="Cloud consent is required for this request. No data was sent.")
        if not settings.cloud_enabled:
            raise HTTPException(status_code=403, detail="Cloud provider is disabled in VYRON configuration.")
        if not settings.openai_api_key:
            raise HTTPException(status_code=503, detail="OpenAI API key is not configured. No cloud request was made.")
        provider = OpenAIResponsesProvider(api_key=settings.openai_api_key, model=settings.cloud_model)
        prompt = request.message
    else:
        provider = OllamaProvider(settings.ollama_base_url, settings.ollama_model)
        history = recent_messages(db_path, request.conversation_id, 12)
        context = "\n".join(f"{m['role'].capitalize()}: {m['content']}" for m in history)
        prompt = (f"Conversation history (use only when relevant):\n{context}\n\nUser: {request.message}"
                  if context else request.message)
    save_message(db_path, request.conversation_id, "user", request.message)
    try:
        reply = await provider.chat(prompt)
    except (httpx.HTTPError, RuntimeError) as exc:
        raise HTTPException(status_code=502, detail=f"AI provider error: {exc}") from exc
    save_message(db_path, request.conversation_id, "assistant", reply)
    return ChatResponse(conversation_id=request.conversation_id, provider=request.provider, reply=reply)
