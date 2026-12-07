$ErrorActionPreference = "Stop"
py -3.12 -m pip install --user uv
uv sync --extra dev
if (!(Test-Path .env)) { Copy-Item .env.example .env }
Write-Host "VYRON AI environment prepared. Run: uv run uvicorn vyron.api.app:app --host 127.0.0.1 --port 8765 --reload"
