import typer
from rich import print

from vyron.voice import SpeechEngineError, list_voices, speak_text, transcribe_audio

app = typer.Typer(help="VYRON AI command line")


@app.command()
def hello() -> None:
    """Verify that the VYRON CLI environment is installed."""
    print("[bold cyan]VYRON AI[/bold cyan] foundation is ready. API: uv run uvicorn vyron.api.app:app")


@app.command("voice-transcribe")
def voice_transcribe(
    audio_file: str = typer.Argument(..., help="Path to a local audio file (maximum 25 MiB)."),
    model: str = typer.Option("tiny", help="Local Whisper model: tiny, base, small, medium, large-v3."),
) -> None:
    """Transcribe a supplied audio file using local Whisper."""
    try:
        result = transcribe_audio(__import__("pathlib").Path(audio_file), model)
        print(f"[bold cyan]Transcript[/bold cyan] ({result['language']}):")
        print(result["text"])
    except SpeechEngineError as exc:
        raise typer.BadParameter(str(exc)) from exc


@app.command("voice-voices")
def voice_voices() -> None:
    """List speech voices installed on this computer."""
    try:
        for voice in list_voices():
            print(f"{voice['name']}  [dim]{voice['id']}[/dim]")
    except SpeechEngineError as exc:
        raise typer.BadParameter(str(exc)) from exc


@app.command("voice-speak")
def voice_speak(
    text: str = typer.Argument(..., help="Text to speak locally (maximum 5000 characters)."),
    rate: int = typer.Option(175, min=100, max=250, help="Speech rate in words per minute."),
    voice_id: str | None = typer.Option(None, help="Optional installed system voice ID."),
) -> None:
    """Speak supplied text using a locally installed system voice."""
    try:
        result = speak_text(text, rate, voice_id)
        print(f"[green]Spoken locally ({result['characters']} characters).[/green]")
    except SpeechEngineError as exc:
        raise typer.BadParameter(str(exc)) from exc
