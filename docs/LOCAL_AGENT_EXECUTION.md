# Local specialist execution safety

VYRON runs one specialist step at a time through the configured local Ollama endpoint.

## Execution contract

- A workflow must be explicitly approved before any specialist step can run.
- The requested step must exist and every declared prerequisite must be completed.
- A step is atomically moved from pending to running before the provider call; duplicate concurrent runs are rejected.
- Only the configured local Ollama provider is used. This endpoint never invokes the OpenAI adapter and does not send conversation history or memory.
- The role is selected from the fixed allowlist: research, analysis, coding, writing, review.
- The model receives the objective, task description, prerequisite outputs, and optional caller-supplied context.
- The model has no tools, shell, filesystem, network, or cloud access. A coding role can suggest or review code but cannot execute it.
- The result is stored as a completed step. Provider failures reset the step to pending so it can be retried.
- The API runs only the requested step; it does not automatically advance through the workflow.

## Endpoint

`POST /api/v1/agents/workflows/{workflow_id}/steps/{step_id}/run`

Optional JSON body:

```json
{
  "additional_context": "Keep the result concise and cite uncertainties."
}
```

The response includes the role, step status, workflow status, and generated result.

## Operational boundary

The workflow approval field is an application-level gate, not user authentication. Keep the service bound to loopback and place it behind a trusted authenticated client before exposing it to other users or networks. Review generated output before using it in consequential decisions or before manually approving any separate tool action.
