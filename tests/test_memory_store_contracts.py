from __future__ import annotations

import sqlite3

from vyron.api.app import init_database
from vyron.memory import ConversationMemory, SQLiteMemoryStore


def test_sqlite_memory_store_implements_contract_and_scopes_search(tmp_path) -> None:
    db_path = tmp_path / "vyron.db"
    init_database(db_path)
    memory = SQLiteMemoryStore(db_path)

    assert isinstance(memory, ConversationMemory)
    memory.save_message("alpha", "user", "The logistics dashboard uses Power BI.")
    memory.save_message("beta", "user", "The banking dashboard uses MySQL.")

    all_results = memory.search_messages("dashboard", limit=10)
    alpha_results = memory.search_messages("dashboard", conversation_id="alpha", limit=10)

    assert len(all_results) == 2
    assert len(alpha_results) == 1
    assert alpha_results[0]["conversation_id"] == "alpha"
    assert "Power BI" in alpha_results[0]["content"]


def test_sqlite_memory_store_returns_recent_messages_chronologically(tmp_path) -> None:
    db_path = tmp_path / "vyron.db"
    init_database(db_path)
    memory = SQLiteMemoryStore(db_path)
    memory.save_message("thread", "user", "first")
    memory.save_message("thread", "assistant", "second")
    memory.save_message("thread", "user", "third")

    rows = memory.recent_messages("thread", limit=2)

    assert [row["content"] for row in rows] == ["second", "third"]


def test_fts_index_tracks_message_updates_and_deletes(tmp_path) -> None:
    db_path = tmp_path / "vyron.db"
    init_database(db_path)
    memory = SQLiteMemoryStore(db_path)
    memory.save_message("thread", "user", "oldkeyword is present")

    with sqlite3.connect(db_path) as connection:
        message_id = connection.execute("SELECT id FROM messages").fetchone()[0]
        connection.execute(
            "UPDATE messages SET content=? WHERE id=?",
            ("newkeyword is present", message_id),
        )

    assert memory.search_messages("oldkeyword") == []
    assert len(memory.search_messages("newkeyword")) == 1

    with sqlite3.connect(db_path) as connection:
        connection.execute("DELETE FROM messages WHERE id=?", (message_id,))

    assert memory.search_messages("newkeyword") == []


def test_sqlite_memory_search_supports_unicode_terms(tmp_path) -> None:
    db_path = tmp_path / "vyron.db"
    init_database(db_path)
    memory = SQLiteMemoryStore(db_path)
    memory.save_message("hindi-thread", "user", "उदयपुर रिपोर्ट और logistics dashboard")

    results = memory.search_messages("उदयपुर", conversation_id="hindi-thread")

    assert len(results) == 1
    assert "उदयपुर" in results[0]["content"]


def test_sqlite_memory_store_bounds_query_limits_and_scopes_empty_id(tmp_path) -> None:
    import pytest

    db_path = tmp_path / "vyron.db"
    init_database(db_path)
    memory = SQLiteMemoryStore(db_path)
    memory.save_message("thread", "user", "shared dashboard note")

    assert memory.search_messages("dashboard", conversation_id="") == []
    with pytest.raises(ValueError, match="limit"):
        memory.recent_messages("thread", limit=-1)
    with pytest.raises(ValueError, match="limit"):
        memory.recent_messages("thread", limit=201)
    with pytest.raises(ValueError, match="limit"):
        memory.search_messages("dashboard", limit=0)
    with pytest.raises(ValueError, match="limit"):
        memory.search_messages("dashboard", limit=201)
