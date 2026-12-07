# Permissioned Tool Execution

## Design and approval

VYRON exposes a small allowlisted tool catalog. Each execution request must explicitly set `approved: true`. Approval is per call, not a persistent grant. A client should show the tool, arguments, and effect to the user before sending the approval.

## Allowlisted tools

| Tool | Action | Limits |
| --- | --- | --- |
| `list_workspace_files` | List regular workspace files | Maximum 100; hidden files and symlinks skipped |
| `read_text_file` | Read UTF-8 text | Workspace only; maximum 256 KB |
| `create_text_file` | Create new text file | `.txt`, `.md`, `.json`, `.csv`; maximum 128 KB; no overwrite |

## Workspace boundary

Files are restricted to `<data_dir>/workspace`. Absolute paths, parent traversal, backslash paths, and resolved paths outside the workspace are rejected. Symlinks are skipped during listing and cannot be read or overwritten as targets. New files require an existing parent directory.

## API flow

1. Retrieve `GET /api/v1/tools`.
2. Present the tool name, arguments, and effect.
3. Obtain explicit user approval for that exact action.
4. Submit `POST /api/v1/tools/{tool_name}/execute` with `approved: true`.
5. Inspect recent attempts through `GET /api/v1/tools/audit?limit=50`.

Denied and invalid actions are not executed. Audit records include tool name, path, status, short detail, and timestamp, but not file contents.

## Deliberate exclusions

No shell or process execution, arbitrary Python, unrestricted filesystem access, network browsing, destructive deletion, overwriting, cloud tool execution, or automatic approval. Keep the service bound to loopback; do not expose it to an untrusted network.
