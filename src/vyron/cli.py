import threading
import time

import httpx
import typer
import uvicorn
from rich import print

from vyron.voice import SpeechEngineError, list_voices, speak_text, transcribe_audio

app = typer.Typer(help="VYRON AI command line")


@app.command()
def hello() -> None:
    """Verify that the VYRON CLI environment is installed."""
    print("[bold cyan]VYRON AI[/bold cyan] foundation is ready. API: uv run uvicorn vyron.api.app:app")


@app.command("desktop")
def desktop() -> None:
    """Launch the optional VYRON desktop app and local loopback API."""
    try:
        from vyron.config.settings import get_settings
        from vyron.desktop.client import VYRONClient
        from vyron.desktop.window import run_desktop
    except ImportError as exc:
        raise typer.BadParameter(
            "Desktop dependencies are optional. Install them with: uv sync --extra desktop"
        ) from exc

    settings = get_settings()
    base_url = f"http://127.0.0.1:{settings.port}"
    server = None
    server_thread = None
    try:
        httpx.get(f"{base_url}/health", timeout=0.5)
        print(f"[green]Using existing local VYRON API at {base_url}[/green]")
    except httpx.HTTPError:
        config = uvicorn.Config(
            "vyron.api.app:app",
            host="127.0.0.1",
            port=settings.port,
            log_level="warning",
        )
        server = uvicorn.Server(config)
        server_thread = threading.Thread(target=server.run, daemon=True)
        server_thread.start()
        ready = False
        for _ in range(40):
            if server.started:
                ready = True
                break
            if not server_thread.is_alive():
                break
            time.sleep(0.25)
        if not ready:
            server.should_exit = True
            raise typer.BadParameter(
                f"Could not start the local API on 127.0.0.1:{settings.port}. "
                "Check whether the port is already in use."
            )
        print(f"[green]Started local VYRON API at {base_url}[/green]")

    client = VYRONClient(base_url)
    try:
        exit_code = run_desktop(client)
    finally:
        if server is not None:
            server.should_exit = True
            if server_thread is not None:
                server_thread.join(timeout=5)
    raise typer.Exit(code=exit_code)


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
