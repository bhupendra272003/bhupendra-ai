"""Optional local speech capabilities for VYRON AI."""

from vyron.voice.engine import SpeechEngineError, list_voices, speak_text, transcribe_audio

__all__ = ["SpeechEngineError", "list_voices", "speak_text", "transcribe_audio"]
