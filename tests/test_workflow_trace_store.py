from datetime import UTC, datetime
from pathlib import Path

import pytest
from pydantic import ValidationError

from vyron.agents.traces import SQLiteWorkflowTraceStore, WorkflowEvent


def test_workflow_trace_round_trip_and_order(tmp_path: Path) -> None:
    store = SQLiteWorkflowTraceStore(tmp_path / "vyron.db")
    first = WorkflowEvent(
        workflow_id="workflow-1",
        event_type="created",
        detail="Workflow submitted for approval.",
        occurred_at=datetime(2026, 1, 1, tzinfo=UTC),
    )
    second = WorkflowEvent(
        workflow_id="workflow-1",
        event_type="approved",
        detail="User approved the plan.",
        occurred_at=datetime(2026, 1, 2, tzinfo=UTC),
    )

    store.append(first)
    store.append(second)

    assert store.list_for_workflow("workflow-1") == [first, second]
    assert store.list_for_workflow("other-workflow") == []


def test_workflow_trace_limit_is_bounded(tmp_path: Path) -> None:
    store = SQLiteWorkflowTraceStore(tmp_path / "vyron.db")
    with pytest.raises(ValueError, match="limit"):
        store.list_for_workflow("workflow-1", limit=0)
    with pytest.raises(ValueError, match="limit"):
        store.list_for_workflow("workflow-1", limit=501)


def test_workflow_trace_rejects_unknown_event_type() -> None:
    with pytest.raises(ValidationError):
        WorkflowEvent(workflow_id="workflow-1", event_type="shell_executed")


def test_workflow_trace_rejects_oversized_detail() -> None:
    with pytest.raises(ValidationError):
        WorkflowEvent(workflow_id="workflow-1", event_type="created", detail="x" * 501)


def test_workflow_trace_limit_returns_latest_events_in_chronological_order(tmp_path: Path) -> None:
    store = SQLiteWorkflowTraceStore(tmp_path / "vyron.db")
    events = [
        WorkflowEvent(
            workflow_id="workflow-2",
            event_type=event_type,
            detail=event_type,
            occurred_at=datetime(2026, 1, day, tzinfo=UTC),
        )
        for day, event_type in enumerate(("created", "approved", "step_started"), start=1)
    ]
    for event in events:
        store.append(event)

    assert store.list_for_workflow("workflow-2", limit=2) == events[1:]
