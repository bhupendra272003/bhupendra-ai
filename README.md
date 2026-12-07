# VYRON AI

**A cross-platform, hybrid personal AI assistant for Windows and Linux.**

VYRON AI is an independent project and is not part of the VyronOS source tree. Future VyronOS integration will use a versioned local API/bridge.

> Status: Milestone 1 — dual-provider routing foundation. Ollama is the local default. An optional OpenAI Responses API adapter is available only when cloud is enabled in local configuration and the individual request explicitly carries cloud consent. The project is still an early foundation; memory, agents, desktop UI, voice, vision, and computer control are not implemented yet.

## Current capabilities

- FastAPI health, provider-status, and chat endpoints
- Local Ollama chat adapter
- Optional OpenAI Responses API adapter
- Cloud disabled by default and requires per-request consent
- SQLite persistence for submitted user and assistant messages
- Environment-based configuration
- Loopback-only default binding
- Windows PowerShell and Ubuntu setup scripts
- Automated tests and Ruff linting in GitHub Actions

## Requirements

- Python 3.12
- [uv](https://docs.astral.sh/uv/)
- Optional: [Ollama](https://ollama.com/) running locally with the configured model pulled
- Optional cloud: an OpenAI API key, configured locally and never committed

## Setup — Windows PowerShell

```powershell
py -3.12 -m pip install --user uv
uv sync --extra dev
Copy-Item .env.example .env
uv run pytest -q
uv run uvicorn vyron.api.app:app --host 127.0.0.1 --port 8765 --reload
```

## Setup — Ubuntu 24.04

```bash
python3.12 -m pip install --user uv
uv sync --extra dev
cp .env.example .env
uv run pytest -q
uv run uvicorn vyron.api.app:app --host 127.0.0.1 --port 8765 --reload
```

Open `http://127.0.0.1:8765/health` for health status, `http://127.0.0.1:8765/api/v1/providers` for provider availability, and `http://127.0.0.1:8765/docs` for interactive API documentation.

## Chat API

Local request (default):

```json
{
  "message": "Hello, Vyron",
  "conversation_id": "default",
  "provider": "ollama"
}
```

Cloud request (only after configuring cloud and consciously approving this request):

```json
{
  "message": "Explain this concept",
  "conversation_id": "default",
  "provider": "openai",
  "cloud_consent": true
}
```

See [docs/DUAL_PROVIDER.md](docs/DUAL_PROVIDER.md) for setup and data-handling details.

## Security

- The service binds to `127.0.0.1` by default. Do not expose it to a LAN or the public internet.
- Cloud calls are disabled by default and require explicit per-request consent.
- No automatic local-to-cloud fallback exists.
- Never commit `.env`, credentials, local databases, logs, or personal data.
- No arbitrary shell execution or unrestricted desktop control is included.

## Roadmap

1. Foundation and API stability — complete
2. Dual-provider AI brain and explicit cloud consent — foundation complete
3. Memory and retrieval
4. Permissioned tool execution
5. Supervised multi-agent workflows
6. Voice engine
7. Desktop interface
8. Vision and computer interaction
9. Optional VyronOS integration bridge

## VyronOS preservation rule

VYRON AI is developed in its own repository and process. Do not copy this project into VyronOS or change VyronOS branches, boot configuration, desktop environment, packages, or deployment as part of VYRON AI development.
