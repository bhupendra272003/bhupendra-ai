# VYRON desktop application

The optional PySide6 desktop app is a local client for the existing FastAPI service. It does not bypass API policy or implement a second execution path.

## Install and launch

~~~powershell
uv sync --extra desktop
uv run vyron desktop
~~~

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
- **Approved Tools:** load the allowlisted catalog, enter arguments as JSON, inspect the exact action in a confirmation dialog, and execute only after confirmation.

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
