from __future__ import annotations

import re
import sqlite3
from pathlib import Path

from vyron.memory.contracts import ConversationMemory


class SQLiteMemoryStore:
    """SQLite/FTS5 implementation of VYRON's local conversation memory contract.

    The application initializes the schema and FTS5 triggers before using this store.
    """

    def __init__(self, db_path: Path) -> None:
        self.db_path = db_path

    def save_message(self, conversation_id: str, role: str, content: str) -> None:
        with sqlite3.connect(self.db_path) as connection:
            connection.execute(
                "INSERT INTO messages (conversation_id, role, content) VALUES (?, ?, ?)",
                (conversation_id, role, content),
            )

    def recent_messages(self, conversation_id: str, limit: int = 12) -> list[dict]:
        with sqlite3.connect(self.db_path) as connection:
            connection.row_factory = sqlite3.Row
            rows = connection.execute(
                "SELECT role, content, created_at FROM messages "
                "WHERE conversation_id=? ORDER BY id DESC LIMIT ?",
                (conversation_id, limit),
            ).fetchall()
        return [dict(row) for row in reversed(rows)]

    def search_messages(
        self, query: str, conversation_id: str | None = None, limit: int = 20
    ) -> list[dict]:
        terms = re.findall(r"[A-Za-z0-9_]+", query)
        if not terms:
            return []
        match_query = " AND ".join(f'"{term}"' for term in terms)
        sql = (
            "SELECT m.conversation_id, m.role, m.content, m.created_at "
            "FROM messages_fts f JOIN messages m ON m.id=f.rowid "
            "WHERE messages_fts MATCH ?"
        )
        params: list[object] = [match_query]
        if conversation_id:
            sql += " AND m.conversation_id=?"
            params.append(conversation_id)
        sql += " ORDER BY m.id DESC LIMIT ?"
        params.append(limit)
        with sqlite3.connect(self.db_path) as connection:
            connection.row_factory = sqlite3.Row
            rows = connection.execute(sql, params).fetchall()
        return [dict(row) for row in rows]
