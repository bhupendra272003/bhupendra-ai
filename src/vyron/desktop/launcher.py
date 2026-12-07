"""Standalone entry point used by the optional Windows desktop bundle."""

from __future__ import annotations

import os
import shutil
import sys
from collections.abc import Mapping
from pathlib import Path


def prepare_frozen_user_home(
    executable_path: Path, environ: Mapping[str, str] | None = None
) -> Path:
    """Create a writable per-user home without placing data in Program Files."""
    environment = os.environ if environ is None else environ
    local_app_data = environment.get("LOCALAPPDATA")
    base = Path(local_app_data) if local_app_data else Path.home() / "AppData" / "Local"
    app_home = base / "VYRON AI"
    app_home.mkdir(parents=True, exist_ok=True)

    example = executable_path.resolve().parent / ".env.example"
    target = app_home / ".env"
    if not target.exists() and example.is_file():
        shutil.copyfile(example, target)

    return app_home


def main() -> None:
    """Launch the same supervised desktop/API flow as the VYRON CLI."""
    if getattr(sys, "frozen", False):
        # Keep editable configuration, SQLite data and logs outside the install folder.
        os.chdir(prepare_frozen_user_home(Path(sys.executable)))
    else:
        # PyInstaller and direct source invocation both need the src/ package root.
        sys.path.insert(0, str(Path(__file__).resolve().parents[2]))

    import typer

    from vyron.cli import desktop

    try:
        desktop()
    except typer.Exit as exc:
        raise SystemExit(exc.exit_code) from exc


if __name__ == "__main__":
    main()
