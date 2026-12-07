from pathlib import Path

import pytest

from vyron.voice.engine import SpeechEngineError, speak_text, transcribe_audio


def test_transcription_rejects_missing_audio_before_loading_model(tmp_path: Path) -> None:
    with pytest.raises(SpeechEngineError, match="does not exist"):
        transcribe_audio(tmp_path / "missing.wav")


def test_transcription_rejects_empty_audio(tmp_path: Path) -> None:
    audio = tmp_path / "empty.wav"
    audio.write_bytes(b"")
    with pytest.raises(SpeechEngineError, match="non-empty"):
        transcribe_audio(audio)


def test_transcription_rejects_unsupported_model_before_loading_model(tmp_path: Path) -> None:
    audio = tmp_path / "sample.wav"
    audio.write_bytes(b"audio")
    with pytest.raises(SpeechEngineError, match="Unsupported"):
        transcribe_audio(audio, "unknown")


def test_speech_rejects_empty_or_oversized_text_before_optional_import() -> None:
    with pytest.raises(SpeechEngineError, match="1–5000"):
        speak_text("   ")
    with pytest.raises(SpeechEngineError, match="1–5000"):
        speak_text("x" * 5001)


def test_speech_rate_is_bounded_before_optional_import() -> None:
    with pytest.raises(SpeechEngineError, match="between 100 and 250"):
        speak_text("Hello", rate=300)
