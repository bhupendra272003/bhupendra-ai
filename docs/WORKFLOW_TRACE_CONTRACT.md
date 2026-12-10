# Workflow Trace Contract

## Purpose

Provide a small, local-first, append-only event record for supervised agent workflows. The contract makes lifecycle events inspectable without introducing autonomous execution or changing approval behavior.

## Event vocabulary

- `created`: workflow plan persisted and awaiting approval
- `approved`: explicit user approval recorded
- `step_started`: a specialist handoff began
- `step_completed`: a step result was persisted
- `step_failed`: a step failed and its state was reset or marked failed
- `cancelled`: workflow cancellation was explicitly recorded

Events carry a workflow ID, optional step ID, bounded human-readable detail, unique event ID, and UTC timestamp.

## Storage and safety

- Events are stored in a dedicated SQLite `workflow_events` table.
- Writes are append-only through the store API; no update/delete operation is exposed.
- Reads are scoped to one workflow and bounded to 1–500 events.
- The trace store grants no tools, shell, filesystem, network, or cloud permissions.
- The API records workflow creation, approval, step starts, successful completions, local-provider failures, and explicit cancellation. The read-only workflow events endpoint is scoped to an existing workflow and bounds reads to 1–500 events.
- A workflow may be cancelled while awaiting approval or between steps. Cancellation marks all still-pending steps as `cancelled` and preserves completed results. Cancellation is rejected while a specialist step is actively running; it does not pretend to interrupt an in-flight model request. SQLite write locking serializes cancellation against approval and step state transitions.
- Desktop presentation now includes a user-invoked event-history refresh in the Agent Workflows panel. The history is rendered as a read-only timeline with timestamps, event types, step IDs, and bounded detail. Android timeline presentation remains follow-up work.
