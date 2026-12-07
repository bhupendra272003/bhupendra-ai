# VYRON AI

**A cross-platform, hybrid personal AI assistant for Windows and Linux.**

VYRON AI is an independent project and is not part of the VyronOS source tree. Future VyronOS integration will use a versioned local API/bridge.

> Status: early foundation / Milestone 0. The current starter includes a loopback-only FastAPI service, a basic Ollama chat adapter, local SQLite message persistence, configuration, CLI scaffold, setup scripts, and tests. Cloud routing, agents, desktop UI, voice, vision, and computer control are planned—not implemented yet.

## Features in this starter

- FastAPI health endpoint and chat endpoint
- Local Ollama chat adapter
- SQLite persistence for submitted user and assistant messages
- Environment-based configuration
- Loopback-only default binding
- Windows PowerShell and Ubuntu setup scripts
- Automated test foundation

## Requirements

- Python 3.12
- [uv](https://docs.astral.sh/uv/)
- Optional: [Ollama](https://ollama.com/) running locally with the configured model pulled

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

Open `http://127.0.0.1:8765/health` for health status and `http://127.0.0.1:8765/docs` for interactive API documentation.

## Chat API

Send a `POST` request to `/api/v1/chat`:

```json
{
  "message": "Hello, Vyron",
  "conversation_id": "default",
  "provider": "ollama"
}
```

The local provider expects Ollama at `http://127.0.0.1:11434` and the configured model to be available. The initial API only accepts the `ollama` provider. Cloud configuration fields are reserved for a later milestone and do not enable cloud execution in this starter.

## Configuration

Copy `.env.example` to `.env`. Common settings use the `VYRON_` prefix. Never commit `.env` or credentials.

## Security

- The service binds to `127.0.0.1` by default. Do not expose it to a LAN or the public internet.
- Cloud execution is not implemented in this milestone.
- No arbitrary shell execution or unrestricted desktop control is included.
- Runtime databases and logs are local and git-ignored.
- See [SECURITY.md](SECURITY.md) before enabling future integrations.

## Roadmap

1. Foundation and API stability
2. Dual-provider AI brain with explicit cloud consent
3. Memory and retrieval
4. Permissioned tool execution
5. Supervised multi-agent workflows
6. Voice engine
7. Desktop interface
8. Vision and computer interaction
9. Optional VyronOS integration bridge

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for boundaries and design principles.

## VyronOS preservation rule

VYRON AI is developed in its own repository and process. Do not copy this project into VyronOS or change VyronOS branches, boot configuration, desktop environment, packages, or deployment as part of VYRON AI development.
