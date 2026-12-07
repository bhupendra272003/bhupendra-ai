"""Standalone entry point used by the optional Windows desktop bundle."""

from __future__ import annotations

import os
import sys
from pathlib import Path


def main() -> None:
    """Launch the same supervised desktop/API flow as the VYRON CLI."""
    if getattr(sys, "frozen", False):
        # Keep .env, data/, and logs/ beside the portable application folder.
        os.chdir(Path(sys.executable).resolve().parent)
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
