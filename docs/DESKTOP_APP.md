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

## First-run setup

The **Welcome & Setup** tab checks the local Ollama service version and lists already-installed models using read-only requests to `http://127.0.0.1:11434` by default. The address validator accepts loopback hosts only. The user can choose an installed model or enter a model tag, then explicitly save only the Ollama URL/model keys to the working `.env` file. Existing comments, cloud credentials, bridge settings, and other values are preserved. Restart VYRON after saving so the API reloads configuration.

If Ollama is unavailable, the tab explains how to install/start it. If a model is missing, it suggests a manual `ollama pull` command; VYRON never downloads a model automatically. Setup can be skipped and revisited later. The tab does not request an API key, enable cloud access, or send data outside the local machine.

## System diagnostics

The **System Diagnostics** tab refreshes `GET /api/v1/diagnostics`. The endpoint checks the configured Ollama service only after validating that its URL is loopback, confirms whether the configured chat and optional vision models are already installed, and runs SQLite `PRAGMA quick_check` against the existing database in read-only mode. It also reports whether the workspace exists and is writable. It does not create missing folders or databases, change settings, repair files, download models, inspect message contents, expose absolute paths or credentials, or contact a remote diagnostics service. If a check reports attention, the user decides what to do next. The desktop UI also provides **Copy report** and **Save report…** actions after a successful refresh. These actions export only the sanitized diagnostics response as JSON; export is disabled while a refresh is pending. Saving is user-initiated and local, and the report contains no credentials or absolute file paths.

## Interface

- **Welcome & Setup:** local Ollama version/model detection, editable local model selection, and explicit `.env` save.
- **System Diagnostics:** read-only API, local Ollama, chat/vision model, SQLite integrity, and workspace readiness checks. No secrets or absolute paths are displayed.
- **Chat & Voice:** conversation ID, local Ollama / configured OpenAI selector, explicit cloud consent checkbox, history loading, optional audio-file transcription, and local speech playback.
- **Agent Workflows:** create a workflow from editable JSON, inspect its ID/status, refresh its event history, explicitly approve it, confirm each individual local Ollama step before execution, and cancel a workflow with a separate confirmation. Workflow and step IDs are validated by the desktop client before they are inserted into API paths. Pending steps are marked cancelled; completed steps remain intact. An active specialist step must finish before cancellation can proceed.
- **Memory:** search the local SQLite FTS index, optionally scoped to a conversation.
- **Approved Tools:** load the allowlisted catalog, enter arguments as JSON, inspect the exact action in a confirmation dialog, and execute only after confirmation.
- **Integrations:** inspect bridge readiness, enter the administrator token for the current session, list registered clients, register clients with a one-time secret dialog, and revoke selected clients after confirmation.

HTTP requests run in Qt worker threads so the window remains responsive during model calls. The UI displays API errors instead of silently retrying through another provider.

### Worker and shutdown lifecycle

Desktop API requests run in window-owned Qt worker threads. Once the user closes the window, VYRON stops accepting new background tasks, ignores late UI callbacks, waits for active requests to finish, and only then closes the shared API client. This prevents workers from using a closed client or trying to update dialogs and widgets during shutdown. A slow in-flight local model request can therefore delay application exit until that request returns.

## Privacy and security boundaries

- The launcher uses loopback HTTP only. Do not change the API bind address to a LAN/public interface.
- The desktop app does not store API keys. Cloud enablement and keys remain in the local .env configuration.
- OpenAI is selectable only when the API reports it configured, and each cloud message requires the explicit consent checkbox. The API independently enforces consent and configuration.
- Local chat, conversation history, and memory search continue to use the existing API and SQLite database.
- Workflow approval is confirmed separately from running each individual step. A step still uses the local Ollama specialist engine only. Workflow cancellation is separately confirmed, preserves completed outputs, closes pending steps, and is rejected while a local model step is active.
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

## Windows portable build and installer

The Windows build creates both a portable folder/ZIP and a per-user Inno Setup installer:

~~~powershell
choco install innosetup --no-progress -y
./scripts/build_windows.ps1
~~~

Outputs:
- `dist/VYRON-AI/` — portable application folder
- `dist/VYRON-AI-windows-portable.zip` — portable ZIP (created by CI)
- `dist/VYRON-AI-Setup.exe` — Windows installer

The installer uses a per-user install under `%LOCALAPPDATA%\Programs\VYRON AI`, creates a Start Menu shortcut, offers an optional desktop shortcut, and registers a normal Windows uninstaller. It does not require administrator rights. The installer does not remove the user's data on uninstall.

On first launch, VYRON creates `%LOCALAPPDATA%\VYRON AI` and copies the bundled `.env.example` to `.env` only if the user has not already created a config. The SQLite database, workspace, and logs remain in this user-data folder, separate from the installed program. Upgrades therefore do not overwrite user settings or local memory.

The generated app icon is an original midnight-blue and teal VYRON monogram. Ollama and its model files are still installed separately and are not bundled. Optional voice models are downloaded separately when first used.

GitHub Actions builds temporary installer and portable ZIP artifacts (14-day retention). The executable is not code-signed; Windows may show an unknown-publisher/SmartScreen warning. This is an installer package, not an MSI/MSIX package. Test on a clean Windows machine before treating it as a production release.
