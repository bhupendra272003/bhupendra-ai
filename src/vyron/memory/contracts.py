from __future__ import annotations

from typing import Protocol, runtime_checkable


@runtime_checkable
class ConversationMemory(Protocol):
    """Local conversation persistence and retrieval contract."""

    def save_message(self, conversation_id: str, role: str, content: str) -> None:
        ...

    def recent_messages(self, conversation_id: str, limit: int = 12) -> list[dict]:
        ...

    def search_messages(
        self, query: str, conversation_id: str | None = None, limit: int = 20
    ) -> list[dict]:
        ...
