# Tool Permission Contract

VYRON's registered workspace tools expose immutable policy metadata through
`ToolPolicy` and `get_tool_policy()`.

Each policy records:
- a bounded risk classification (`low`, `medium`, or `high`)
- whether explicit approval is required before execution

The API resolves policy metadata from the existing tool catalog before dispatch.
Unknown tools and malformed policy metadata are rejected. The current catalog
requires explicit per-call approval for every registered tool. This contract
does not grant new capabilities, bypass workspace path restrictions, or change
the audit trail.

Future tools must default to requiring approval. A tool may be marked as not
requiring approval only after a separate security review and tests for its
specific behavior. High-risk actions are not enabled by this contract.
