# VYRON AI

**A cross-platform, hybrid personal AI assistant for Windows and Linux.**

VYRON AI is an independent project and is not part of the VyronOS source tree. Future VyronOS integration will use a versioned local API/bridge.

> Status: Local Ollama specialist engine with supervised workflow orchestration. Ollama is the local default. OpenAI cloud requests require local configuration and explicit per-request consent. Conversation history is retrieved for Ollama only and is never automatically attached to cloud requests.

## Current capabilities

- FastAPI health, provider-status, chat, conversation-history, and memory-search endpoints
- Local Ollama chat with up to 12 recent messages of conversation context
- Optional OpenAI Responses API adapter with explicit per-request consent
- SQLite persistence with an FTS5 full-text search index
- Conversation-scoped memory search and history retrieval
- Supervised workflows with validated plans, specialist-role assignment, dependency tracking, and explicit workflow approval
- Local Ollama execution for individually approved workflow steps, with role-specific instructions and prerequisite outputs
- Manual handoffs remain supported; agent calls have no tools, shell, filesystem, network, or cloud access
- Permissioned tool catalog with explicit approval on every execution
- Workspace-scoped file listing, UTF-8 text reading, and safe new-file creation
- SQLite audit trail for approved, rejected, and denied tool attempts
- Optional local voice transcription (faster-whisper CPU) and speech output (installed OS voices)
- Optional PySide6 desktop interface with first-run Ollama setup, read-only system diagnostics, chat, voice, local image analysis, supervised computer interaction, workflows, memory, approved tools, and integration client management
- On-demand screenshot preview, local vision suggestions for visible UI controls, and individually approved single-click or bounded text-entry actions (optional computer extra)
- Local image understanding through a separately configured Ollama vision model (PNG, JPEG, WebP; up to 5 MiB)
- Optional authenticated integration bridge with one-time client credentials, revocation, and heartbeat monitoring; disabled by default and loopback-only
- Desktop integration manager for bridge readiness, authenticated client listing/registration, one-time secret display, and confirmed revocation
- Cloud disabled by default; no automatic local-to-cloud fallback
- Environment-based configuration and loopback-only default binding
- Windows PowerShell and Ubuntu setup scripts
- Automated tests and Ruff linting in GitHub Actions

## Requirements

- Python 3.12
- [uv](https://docs.astral.sh/uv/)
- Optional: [Ollama](https://ollama.com/) running locally with the configured model pulled
- Optional cloud: an OpenAI API key, configured locally and never committed
- Optional desktop: install with `uv sync --extra desktop`; Windows portable build: `uv sync --extra desktop --extra packaging` via `scripts/build_windows.ps1`
- Optional computer interaction: install with `uv sync --extra desktop --extra computer`
- Optional voice: install with `uv sync --extra voice`; the first transcription downloads the chosen local Whisper model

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

## Desktop app

Install the optional GUI and voice extras:

```powershell
uv sync --extra desktop --extra voice
uv run vyron desktop
# or: uv run vyron-desktop
```

The desktop command starts the API bound to `127.0.0.1` if one is not already running, then opens the PySide6 window. The initial interface includes:

- Chat with local Ollama or configured OpenAI; cloud requires an enabled provider and a checked per-message consent box.
- Conversation history and local memory search.
- Workflow JSON creation, approval confirmation, status inspection, and one-step-at-a-time execution.
- Tool catalog and a confirmation dialog showing the exact tool name and arguments before execution.
- Optional local audio transcription into the chat composer and speech playback of the latest reply.
- Vision tab for local PNG/JPEG/WebP image analysis through the configured Ollama vision model.
- Computer Control tab for on-demand screenshot preview, local UI target suggestions, and one-action-at-a-time approved clicking or typing; install the separate computer extra to enable it.

The Welcome & Setup tab checks the local Ollama service and installed models without downloading anything. The System Diagnostics tab reports API, local Ollama/model, optional vision model, SQLite integrity, and workspace readiness using local-only read-only checks; saving a model choice updates only the Ollama keys in `.env`, preserving other settings. Restart VYRON to load the saved configuration. The app does not open the microphone automatically or run background listening. Tool execution and workflow execution remain separate explicit approvals. The Integrations tab manages local bridge clients using a session-only administrator token; client credentials are displayed once and revocation requires confirmation. For a Windows portable folder and installer build, run `./scripts/build_windows.ps1` in PowerShell on Windows. The `windows-desktop` GitHub Actions workflow builds temporary installer and portable ZIP artifacts (14-day retention); the installer is unsigned and is not an MSI/MSIX package. See [docs/DESKTOP_APP.md](docs/DESKTOP_APP.md), [docs/LOCAL_COMPUTER_CONTROL.md](docs/LOCAL_COMPUTER_CONTROL.md), and [docs/LOCAL_VISUAL_UI.md](docs/LOCAL_VISUAL_UI.md).

## Android app

A native Kotlin/Jetpack Compose Android client is under active development in `android/`. The current development branch includes encrypted local conversation storage, user-controlled model import and SHA-256 verification, runtime readiness checks, and a LiteRT-LM inference adapter.

The Android app has no internet permission, cloud fallback, or bundled model. A model must be imported and explicitly activated. The current LiteRT-LM dependency is 0.18.0. CI builds and unit tests do not prove real-device inference: OPPO A16 installation, model loading, repeated-turn correctness, memory, latency, and thermal validation remain pending. See [android/README.md](android/README.md) and [the M51 model research](docs/ANDROID_M51_LITERT_MODEL_CANDIDATE_RESEARCH.md).

## Desktop diagnostics

`GET /api/v1/diagnostics` and the desktop **System Diagnostics** tab report API version, local Ollama availability, selected chat/vision model presence, SQLite quick-check integrity, and workspace presence/writability. Checks are read-only, Ollama URLs are restricted to loopback, and responses omit credentials and absolute paths. Diagnostics never repair data, change settings, download models, or send reports to remote services.

## Local vision

Configure a vision-capable Ollama model separately from the normal chat model. For example, pull a model supported by your computer such as llava:7b, then set this in your local .env:

~~~dotenv
VYRON_OLLAMA_VISION_MODEL=llava:7b
~~~

The desktop app's Vision tab sends a user-selected PNG, JPEG, or WebP image (maximum 5 MiB) to the configured local Ollama server. The API validates the encoded image and file signature, returns the analysis, and does not save the image or analysis in conversation memory. The vision feature has no cloud fallback. In Computer Control, VYRON can also suggest visible UI target coordinates from a screenshot; suggestions must be reviewed and copied manually and never trigger actions. See docs/LOCAL_VISION.md and docs/LOCAL_VISUAL_UI.md.

## Local voice

Install the optional voice dependencies with `uv sync --extra voice`. Then use:

```powershell
uv run vyron voice-transcribe .\recording.wav --model tiny
uv run vyron voice-voices
uv run vyron voice-speak "Hello, I am VYRON AI." --rate 175
```

Voice runs locally: Whisper transcription uses CPU/int8 and pyttsx3 uses installed system voices. No microphone is opened automatically, no background listening is performed, and there is no cloud speech fallback. Audio files are limited to 25 MiB and are not copied into VYRON's database. See [docs/LOCAL_VOICE.md](docs/LOCAL_VOICE.md).

## Memory API

- `GET /api/v1/conversations/{conversation_id}/messages?limit=50` — recent messages.
- `GET /api/v1/memory/search?q=logistics&conversation_id=default&limit=20` — full-text search.

## Supervised agent workflows

- `GET /api/v1/agents/roles` — inspect the available specialist roles.
- `POST /api/v1/agents/plan` — validate a plan (1–10 steps, known roles, unique IDs, and an acyclic dependency graph).
- `POST /api/v1/agents/workflows` — persist a workflow in `awaiting_approval` state.
- `POST /api/v1/agents/workflows/{workflow_id}/approve` — explicitly approve the workflow.
- `POST /api/v1/agents/workflows/{workflow_id}/steps/{step_id}/run` — run one approved specialist step through local Ollama after its prerequisites are complete; accepts optional `additional_context`.
- `POST /api/v1/agents/workflows/{workflow_id}/steps/{step_id}/complete` — record a manually supervised step result after its prerequisites are complete.
- `GET /api/v1/agents/workflows/{workflow_id}` — inspect workflow and step state.

Each `/run` call executes exactly one specialist step through the configured local Ollama model. The API checks workflow approval and prerequisite completion, stores the result, and makes failed steps retryable. Role prompts define bounded tasks; agent calls do not receive tools, shell access, filesystem access, network access, or cloud access. No automatic multi-step execution is performed. Sensitive tool permissions remain separate and require approval on every tool call.

## Permissioned tools

- `GET /api/v1/tools` — inspect the allowlisted catalog.
- `POST /api/v1/tools/{tool_name}/execute` — execute only with `approved: true`.
- `GET /api/v1/tools/audit?limit=50` — inspect recent local audit events.

The initial tools list workspace files, read UTF-8 text, and create new `.txt`, `.md`, `.json`, or `.csv` files. All paths stay inside `<data_dir>/workspace`; traversal and symlink escapes are rejected. Existing files are never overwritten. Reads are limited to 256 KB and writes to 128 KB. Approval is required for every call.

**No shell, PowerShell, arbitrary Python, process execution, network browsing, or unrestricted filesystem access is exposed.** Audit events store tool name, path, status, short detail, and timestamp—not file contents.

## Chat privacy

Cloud requests require per-request consent, cloud enabled in local configuration, and a configured API key. Recent history is attached only to local Ollama prompts; OpenAI receives only the current message. See [docs/DUAL_PROVIDER.md](docs/DUAL_PROVIDER.md), [docs/LOCAL_MEMORY.md](docs/LOCAL_MEMORY.md), and [docs/TOOLS_SECURITY.md](docs/TOOLS_SECURITY.md).

## Security

- Bind to `127.0.0.1` by default; do not expose to a LAN or public internet.
- Cloud calls are disabled by default; no automatic local-to-cloud fallback.
- Never commit `.env`, credentials, local databases, logs, or personal data.
- Tool execution is allowlisted, workspace-scoped, approval-gated, size-limited, and audited.

## Roadmap

1. Foundation and API stability — complete
2. Dual-provider routing and explicit cloud consent — complete
3. Local memory and retrieval — foundation complete
4. Permissioned tool execution — foundation complete
5. Supervised agent workflows — foundation complete
6. Local Ollama specialist execution — foundation complete (one approved step per call)
7. Local voice engine — foundation complete (file-based, local)
8. Desktop interface — first usable version
9. Local image and screenshot understanding — foundation complete
10. Supervised computer interaction — first local desktop control layer
11. Visual UI understanding — local suggestion-only foundation complete
12. Optional VyronOS integration bridge — authenticated read-only foundation (disabled by default)
13. Integration client registration, revocation, and connection heartbeat management — foundation complete
14. Desktop integration manager — client administration UI with session-only admin credentials
15. Windows portable desktop packaging — first PyInstaller bundle and repeatable CI build

## Optional integration bridge

The bridge is disabled by default. To enable its read-only handshake and capability catalog, set `VYRON_BRIDGE_ENABLED=true` and provide a private random `VYRON_BRIDGE_TOKEN` of at least 32 characters in your local `.env`. Keep `VYRON_HOST=127.0.0.1`; the bridge refuses requests if the configured bind host is not loopback. Clients must send `Authorization: Bearer <token>`. The bridge exposes status, handshake, client registration/list/revocation, authenticated heartbeats, and a fixed read-only capability list only. Client secrets are shown once and stored as SHA-256 hashes. It does not provide remote commands, file access, workflow execution, screen capture, or computer control. See [docs/INTEGRATION_BRIDGE.md](docs/INTEGRATION_BRIDGE.md).

## VyronOS preservation rule

VYRON AI is developed in its own repository and process. Do not copy this project into VyronOS or change VyronOS branches, boot configuration, desktop environment, packages, or deployment as part of VYRON AI development.
