# VYRON desktop application

The optional PySide6 desktop app is a local client for the existing FastAPI service. It does not bypass API policy or implement a second execution path.

## Install and launch

~~~powershell
uv sync --extra desktop
uv run vyron desktop
~~~

The installed environment also exposes `uv run vyron-desktop` as a direct desktop entry point.

On Ubuntu, install the same optional extra in the project's Python environment. The launcher checks for an existing API at http://127.0.0.1:<VYRON_PORT>/health. If one is not running, it starts the API in a background thread bound only to 127.0.0.1. Closing the desktop app stops an API process it started itself; an API that was already running is left alone.

To enable the Chat & Voice tab's local speech actions, install the voice extra separately:

~~~powershell
uv sync --extra desktop --extra voice
~~~

Speech transcription downloads the tiny Whisper model on first use. No microphone is opened automatically. The transcription result is placed into the chat composer for review; it is not sent until the user presses Send.

## Interface

- **Chat & Voice:** conversation ID, local Ollama / configured OpenAI selector, explicit cloud consent checkbox, history loading, optional audio-file transcription, and local speech playback.
- **Agent Workflows:** create a workflow from editable JSON, inspect its ID/status, explicitly approve it, and confirm each individual local Ollama step before execution.
- **Memory:** search the local SQLite FTS index, optionally scoped to a conversation.
- **Approved Tools:** load the allowlisted catalog, enter arguments as JSON, inspect the exact action in a confirmation dialog, and execute only after confirmation.\n- **Integrations:** inspect bridge readiness, enter the administrator token for the current session, list registered clients, register clients with a one-time secret dialog, and revoke selected clients after confirmation.

HTTP requests run in Qt worker threads so the window remains responsive during model calls. The UI displays API errors instead of silently retrying through another provider.

## Privacy and security boundaries

- The launcher uses loopback HTTP only. Do not change the API bind address to a LAN/public interface.
- The desktop app does not store API keys. Cloud enablement and keys remain in the local .env configuration.
- OpenAI is selectable only when the API reports it configured, and each cloud message requires the explicit consent checkbox. The API independently enforces consent and configuration.
- Local chat, conversation history, and memory search continue to use the existing API and SQLite database.
- Workflow approval is confirmed separately from running each individual step. A step still uses the local Ollama specialist engine only.
- Tool execution shows the exact tool and JSON arguments before asking for confirmation. The API enforces the allowlist, workspace boundary, and per-call approval.
- Voice actions are optional and local. There is no automatic listening, wake word, or background recording.

The existing API approval flags are application-level gates, not user authentication. Keep VYRON bound to loopback and use a trusted authenticated client before considering any network exposure.


## Integration manager

The Integrations tab is a desktop client for the existing local bridge API. It does not enable the bridge or change its server-side security settings.

- Bridge readiness is read from the non-secret status endpoint.
- The administrator bearer token is entered into a password-masked field and held only in the running UI/request closure; it is not written to settings, files, or logs.
- Listing, registration, and revocation use the bridge administrator token over the existing loopback API.
- A newly registered client token is shown once. The dialog allows an explicit copy action; the app does not save the token. The bridge stores only a hash.
- The list shows client identity, active/revoked state, creation time, and last heartbeat. It never displays token hashes.
- Revocation requires a separate confirmation and takes effect immediately on the API.
- The bridge remains disabled by default, loopback-only, and read-only. The desktop manager adds no remote commands or automatic client heartbeat service.

Close the desktop app to clear the administrator token from its in-memory UI state. For best protection, do not use this feature on an untrusted desktop session.


## Windows portable build

A Windows-only PyInstaller build script creates a portable folder (not an MSI installer):

~~~powershell
./scripts/build_windows.ps1
~~~

The script installs the optional `desktop` and `packaging` extras, builds `dist/VYRON-AI/VYRON-AI.exe`, and copies the example configuration and documentation beside it. Copy the **entire** `VYRON-AI` folder to a writable location before launching it. The bundled launcher uses that folder as its working directory, so the local `.env`, `data/`, and `logs/` paths stay together.

For first-time setup, copy `.env.example` to `.env` and edit only the local settings you need. Keep cloud disabled unless you intentionally configure it. Ollama is still a separately installed local service and its model files are not bundled; optional voice models are also downloaded separately when first used.

GitHub Actions can build the same Windows portable ZIP manually from the Actions tab (workflow: `windows-desktop`) or when a `v*` tag is pushed. The artifact is temporary CI output, not an automatically published GitHub Release. This workflow currently builds Windows only; Linux users should use the Python/uv installation path above.

The portable build is unsigned and has not yet been packaged as an MSI/MSIX installer. Windows SmartScreen may display an unknown-publisher warning. Do not distribute the binary as a signed or installer-grade release until signing and clean-machine testing have been completed.
