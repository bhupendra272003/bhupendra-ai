from __future__ import annotations

from functools import lru_cache
from pathlib import Path

MAX_AUDIO_BYTES = 25 * 1024 * 1024
MAX_SPEECH_CHARACTERS = 5000


class SpeechEngineError(RuntimeError):
    """Raised when an optional local speech engine is unavailable or fails."""


@lru_cache(maxsize=2)
def _load_model(model_size: str):
    try:
        from faster_whisper import WhisperModel
    except ImportError as exc:
        raise SpeechEngineError("Speech recognition is optional. Install VYRON with: uv sync --extra voice") from exc
    try:
        return WhisperModel(model_size, device="cpu", compute_type="int8")
    except Exception as exc:
        raise SpeechEngineError(f"Could not load the local Whisper model '{model_size}': {exc}") from exc


def transcribe_audio(audio_path: Path, model_size: str = "tiny") -> dict[str, object]:
    path = audio_path.expanduser().resolve()
    if not path.is_file():
        raise SpeechEngineError("Audio file does not exist.")
    if path.stat().st_size == 0 or path.stat().st_size > MAX_AUDIO_BYTES:
        raise SpeechEngineError("Audio file must be non-empty and no larger than 25 MiB.")
    if model_size not in {"tiny", "base", "small", "medium", "large-v3"}:
        raise SpeechEngineError("Unsupported Whisper model size.")
    model = _load_model(model_size)
    try:
        segments, info = model.transcribe(str(path), beam_size=5, vad_filter=True)
        transcript = " ".join(segment.text.strip() for segment in segments).strip()
    except Exception as exc:
        raise SpeechEngineError(f"Local transcription failed: {exc}") from exc
    return {"text": transcript, "language": info.language,
            "language_probability": round(float(info.language_probability), 4),
            "model": model_size, "provider": "local-whisper"}


def list_voices() -> list[dict[str, str]]:
    try:
        import pyttsx3
    except ImportError as exc:
        raise SpeechEngineError("Speech output is optional. Install VYRON with: uv sync --extra voice") from exc
    try:
        engine = pyttsx3.init()
        voices = [{"id": str(voice.id), "name": str(voice.name)} for voice in engine.getProperty("voices")]
        engine.stop()
        return voices
    except Exception as exc:
        raise SpeechEngineError(f"Could not enumerate system voices: {exc}") from exc


def speak_text(text: str, rate: int = 175, voice_id: str | None = None) -> dict[str, object]:
    clean_text = text.strip()
    if not clean_text or len(clean_text) > MAX_SPEECH_CHARACTERS:
        raise SpeechEngineError("Speech text must contain 1–5000 characters.")
    if not 100 <= rate <= 250:
        raise SpeechEngineError("Speech rate must be between 100 and 250 words per minute.")
    try:
        import pyttsx3
    except ImportError as exc:
        raise SpeechEngineError("Speech output is optional. Install VYRON with: uv sync --extra voice") from exc
    try:
        engine = pyttsx3.init()
        engine.setProperty("rate", rate)
        if voice_id:
            valid_ids = {str(voice.id) for voice in engine.getProperty("voices")}
            if voice_id not in valid_ids:
                raise SpeechEngineError("The requested system voice ID is not available.")
            engine.setProperty("voice", voice_id)
        engine.say(clean_text)
        engine.runAndWait()
        engine.stop()
    except SpeechEngineError:
        raise
    except Exception as exc:
        raise SpeechEngineError(f"Local speech output failed: {exc}") from exc
    return {"status": "spoken", "characters": len(clean_text), "provider": "system-tts"}
