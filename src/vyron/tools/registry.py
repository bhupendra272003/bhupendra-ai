from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path, PurePosixPath
from typing import Any, Literal

MAX_READ_BYTES = 256 * 1024
MAX_WRITE_CHARS = 128 * 1024
ALLOWED_WRITE_SUFFIXES = {".txt", ".md", ".json", ".csv"}

TOOL_CATALOG: dict[str, dict[str, Any]] = {
    "list_workspace_files": {
        "description": "List regular files in VYRON's private workspace.",
        "risk": "low", "approval_required": True, "arguments": {},
    },
    "read_text_file": {
        "description": "Read a UTF-8 text file from the private workspace.",
        "risk": "low", "approval_required": True,
        "arguments": {"path": "Workspace-relative file path"},
    },
    "create_text_file": {
        "description": "Create a new UTF-8 text file; existing files are never overwritten.",
        "risk": "medium", "approval_required": True,
        "arguments": {"path": "New .txt, .md, .json, or .csv path", "content": "Text (max 128 KB)"},
    },
}


@dataclass(frozen=True)
class ToolPolicy:
    """Immutable approval and risk metadata for a registered tool."""

    risk: Literal["low", "medium", "high"]
    approval_required: bool


def get_tool_policy(name: str) -> ToolPolicy:
    """Return validated policy metadata without exposing mutable catalog entries."""
    definition = TOOL_CATALOG.get(name)
    if definition is None:
        raise ToolExecutionError("Unknown tool.")
    risk = definition.get("risk")
    approval_required = definition.get("approval_required")
    if (not isinstance(risk, str) or risk not in {"low", "medium", "high"}
            or not isinstance(approval_required, bool)):
        raise ToolExecutionError("Tool policy metadata is invalid.")
    return ToolPolicy(risk=risk, approval_required=approval_required)


class ToolExecutionError(ValueError):
    """A safe, user-correctable tool execution error."""


def _workspace_path(workspace: Path, relative_path: str) -> Path:
    if not relative_path or "\x00" in relative_path or "\\" in relative_path:
        raise ToolExecutionError("Provide a valid workspace-relative path.")
    supplied = PurePosixPath(relative_path)
    if supplied.is_absolute() or any(part in {"..", "."} for part in supplied.parts):
        raise ToolExecutionError("Path must stay inside the VYRON workspace.")
    root = workspace.resolve()
    target = (root / Path(*supplied.parts)).resolve()
    if not target.is_relative_to(root):
        raise ToolExecutionError("Path must stay inside the VYRON workspace.")
    return target


def execute_tool(name: str, arguments: dict[str, Any], workspace: Path) -> dict[str, Any]:
    if name not in TOOL_CATALOG:
        raise ToolExecutionError("Unknown tool.")
    workspace.mkdir(parents=True, exist_ok=True)
    if name == "list_workspace_files":
        files = []
        for current, directories, filenames in os.walk(workspace, followlinks=False):
            directories[:] = [d for d in directories if not d.startswith(".")
                              and not (Path(current) / d).is_symlink()]
            for filename in filenames:
                candidate = Path(current) / filename
                if filename.startswith(".") or candidate.is_symlink() or not candidate.is_file():
                    continue
                files.append({"path": candidate.relative_to(workspace).as_posix(),
                              "size_bytes": candidate.stat().st_size})
                if len(files) >= 100:
                    return {"files": files, "truncated": True}
        return {"files": sorted(files, key=lambda item: item["path"]), "truncated": False}

    relative = arguments.get("path")
    if not isinstance(relative, str):
        raise ToolExecutionError("A workspace-relative 'path' is required.")
    target = _workspace_path(workspace, relative)
    if name == "read_text_file":
        if target.is_symlink() or not target.is_file():
            raise ToolExecutionError("File does not exist or is not a regular file.")
        if target.stat().st_size > MAX_READ_BYTES:
            raise ToolExecutionError("File exceeds the 256 KB read limit.")
        try:
            return {"path": relative, "content": target.read_text(encoding="utf-8")}
        except UnicodeDecodeError as exc:
            raise ToolExecutionError("Only UTF-8 text files can be read.") from exc

    if name == "create_text_file":
        content = arguments.get("content")
        if not isinstance(content, str):
            raise ToolExecutionError("Text 'content' is required.")
        if len(content) > MAX_WRITE_CHARS:
            raise ToolExecutionError("Content exceeds the 128 KB write limit.")
        if target.suffix.lower() not in ALLOWED_WRITE_SUFFIXES:
            raise ToolExecutionError("Only .txt, .md, .json, and .csv files can be created.")
        if not target.parent.is_dir():
            raise ToolExecutionError("Parent directory must already exist in the workspace.")
        if target.exists() or target.is_symlink():
            raise ToolExecutionError("File already exists; VYRON never overwrites files.")
        try:
            with target.open("x", encoding="utf-8", newline="") as handle:
                handle.write(content)
        except FileExistsError as exc:
            raise ToolExecutionError("File already exists; VYRON never overwrites files.") from exc
        return {"path": relative, "created": True, "characters_written": len(content)}
    raise ToolExecutionError("Tool is not implemented.")
