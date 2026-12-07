# Local voice engine

VYRON voice is an optional, on-device capability. Speech recognition uses faster-whisper on CPU; speech output uses the operating system's installed voices through pyttsx3. Neither feature sends audio or text to a cloud speech service.

## Install

Python 3.12 is required. From the repository root:

```powershell
uv sync --extra voice
```

The first transcription downloads the selected Whisper model from its model registry. Start with the tiny model to reduce download size. The model is cached by faster-whisper after its first download. Speech output uses voices already installed on Windows; it does not download a voice pack.

## Commands

```powershell
uv run vyron voice-transcribe .\recording.wav --model tiny
uv run vyron voice-voices
uv run vyron voice-speak "Hello, I am VYRON AI." --rate 175
```

Use `--voice-id` with the exact ID shown by `voice-voices` to select an installed voice. The speech rate range is 100–250 words per minute.

## Privacy and limits

- Recognition runs locally with Whisper on CPU (`int8`); there is no cloud fallback.
- Audio must be a non-empty file no larger than 25 MiB.
- Supported model choices: tiny, base, small, medium, and large-v3. Larger models require more disk space and memory.
- VYRON reads the supplied audio path and does not copy it into the application database.
- Spoken text is processed by the local operating-system speech engine.
- Microphone capture, always-listening mode, wake-word detection, and background recording are not included. The user explicitly supplies an audio file or text for each operation.
- Optional dependencies are loaded only when a voice command is used. Core API installation remains lightweight.
