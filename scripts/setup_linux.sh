#!/usr/bin/env bash
set -euo pipefail
python3.12 -m pip install --user uv
uv sync --extra dev
[ -f .env ] || cp .env.example .env
echo "VYRON AI environment prepared. Run: uv run uvicorn vyron.api.app:app --host 127.0.0.1 --port 8765 --reload"
