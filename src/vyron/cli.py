import typer
from rich import print

app = typer.Typer(help="VYRON AI command line")


@app.command()
def hello() -> None:
    """Verify that the VYRON CLI environment is installed."""
    print("[bold cyan]VYRON AI[/bold cyan] foundation is ready. API: uv run uvicorn vyron.api.app:app")
