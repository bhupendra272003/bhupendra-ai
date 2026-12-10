from __future__ import annotations

import sqlite3
import uuid
from datetime import UTC, datetime
from pathlib import Path
from typing import Literal

from pydantic import BaseModel, Field

WorkflowEventType = Literal[
    "created",
    "approved",
    "step_started",
    "step_completed",
    "step_failed",
    "cancelled",
]


class WorkflowEvent(BaseModel):
    event_id: str = Field(default_factory=lambda: str(uuid.uuid4()))
    workflow_id: str = Field(min_length=1, max_length=64)
    event_type: WorkflowEventType
    step_id: str | None = Field(default=None, min_length=1, max_length=40)
    detail: str = Field(default="", max_length=500)
    occurred_at: datetime = Field(default_factory=lambda: datetime.now(UTC))


class SQLiteWorkflowTraceStore:
    """Append-only, local workflow event history using a dedicated SQLite table."""

    def __init__(self, db_path: Path):
        self.db_path = db_path
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        with sqlite3.connect(self.db_path) as connection:
            connection.execute(
                """
                CREATE TABLE IF NOT EXISTS workflow_events (
                    event_id TEXT PRIMARY KEY,
                    workflow_id TEXT NOT NULL,
                    event_type TEXT NOT NULL,
                    step_id TEXT,
                    detail TEXT NOT NULL,
                    occurred_at TEXT NOT NULL
                )
                """
            )
            connection.execute(
                "CREATE INDEX IF NOT EXISTS idx_workflow_events_workflow "
                "ON workflow_events(workflow_id, occurred_at, event_id)"
            )

    def append(self, event: WorkflowEvent) -> None:
        with sqlite3.connect(self.db_path) as connection:
            connection.execute(
                """
                INSERT INTO workflow_events
                    (event_id, workflow_id, event_type, step_id, detail, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (
                    event.event_id,
                    event.workflow_id,
                    event.event_type,
                    event.step_id,
                    event.detail,
                    event.occurred_at.isoformat(),
                ),
            )

    def list_for_workflow(self, workflow_id: str, limit: int = 100) -> list[WorkflowEvent]:
        if not 1 <= limit <= 500:
            raise ValueError("limit must be between 1 and 500")
        with sqlite3.connect(self.db_path) as connection:
            connection.row_factory = sqlite3.Row
            rows = connection.execute(
                """
                SELECT event_id, workflow_id, event_type, step_id, detail, occurred_at
                FROM workflow_events
                WHERE workflow_id = ?
                ORDER BY occurred_at DESC, rowid DESC
                LIMIT ?
                """,
                (workflow_id, limit),
            ).fetchall()
        return [
            WorkflowEvent(
                event_id=row["event_id"],
                workflow_id=row["workflow_id"],
                event_type=row["event_type"],
                step_id=row["step_id"],
                detail=row["detail"],
                occurred_at=datetime.fromisoformat(row["occurred_at"]),
            )
            for row in reversed(rows)
        ]
