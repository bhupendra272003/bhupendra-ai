# VYRON AI

**A cross-platform, hybrid personal AI assistant for Windows and Linux.**

VYRON AI is an independent project and is not part of the VyronOS source tree. Future VyronOS integration will use a versioned local API/bridge.

> Status: Local memory and retrieval foundation. Ollama is the local default. OpenAI cloud requests require local configuration and explicit per-request consent. Recent conversation history is retrieved for Ollama only and is never automatically attached to cloud requests.

## Current capabilities

- FastAPI health, provider-status, chat, conversation-history, and memory-search endpoints
- Local Ollama chat with up to 12 recent messages of conversation context
- Optional OpenAI Responses API adapter with explicit per-request consent
- SQLite persistence with an FTS5 full-text search index
- Conversation-scoped memory search and history retrieval
- Cloud disabled by default; no automatic local-to-cloud fallback
- Environment-based configuration and loopback-only default binding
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

Open `http://127.0.0.1:8765/health`, `/api/v1/providers`, or `/docs`.

## Memory API

- `GET /api/v1/conversations/{conversation_id}/messages?limit=50` — recent messages (1–200).
- `GET /api/v1/memory/search?q=logistics&conversation_id=default&limit=20` — full-text search (limit 1–100).

Memory is stored locally in `<data_dir>/vyron.db`. SQLite FTS5 indexes message text. Search terms are treated as literal terms rather than raw FTS syntax.

## Chat API

Local request (default):

```json
{"message": "Hello, Vyron", "conversation_id": "default", "provider": "ollama"}
```

Cloud request (only after configuring cloud and consciously approving this request):

```json
{"message": "Explain this concept", "conversation_id": "default", "provider": "openai", "cloud_consent": true}
```

**Privacy boundary:** recent history is added to local Ollama prompts only. Even with cloud consent, OpenAI receives only the current message. See [docs/DUAL_PROVIDER.md](docs/DUAL_PROVIDER.md) and [docs/LOCAL_MEMORY.md](docs/LOCAL_MEMORY.md).

## Security

- Bind to `127.0.0.1` by default; do not expose to a LAN or the public internet.
- Cloud calls are disabled by default and require explicit per-request consent.
- No automatic local-to-cloud fallback.
- Never commit `.env`, credentials, local databases, logs, or personal data.
- No arbitrary shell execution or unrestricted desktop control.

## Roadmap

1. Foundation and API stability — complete
2. Dual-provider routing and explicit cloud consent — complete
3. Local memory and retrieval — foundation complete
4. Permissioned tool execution
5. Supervised multi-agent workflows
6. Voice engine
7. Desktop interface
8. Vision and computer interaction
9. Optional VyronOS integration bridge

## VyronOS preservation rule

VYRON AI is developed in its own repository and process. Do not copy this project into VyronOS or change VyronOS branches, boot configuration, desktop environment, packages, or deployment as part of VYRON AI development.
