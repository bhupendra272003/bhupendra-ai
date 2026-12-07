"""Explicitly approved, bounded desktop actions. No autonomous action planner lives here."""

from __future__ import annotations

import io
from dataclasses import dataclass

MAX_TYPED_CHARACTERS = 500
SCREENSHOT_MAX_AGE_SECONDS = 30


@dataclass(frozen=True)
class ScreenCapture:
    png_bytes: bytes
    width: int
    height: int


def validate_click(x: int, y: int, width: int, height: int) -> tuple[int, int]:
    if width <= 0 or height <= 0:
        raise ValueError("Capture the screen before approving a click.")
    if not (0 <= x < width and 0 <= y < height):
        raise ValueError(f"Coordinates must be within the captured screen (0–{width - 1}, 0–{height - 1}).")
    return x, y


def validate_text(text: str) -> str:
    if not text:
        raise ValueError("Enter text before requesting a typing action.")
    if len(text) > MAX_TYPED_CHARACTERS:
        raise ValueError(f"Typing is limited to {MAX_TYPED_CHARACTERS} characters per approved action.")
    if "\\x00" in text:
        raise ValueError("Null characters are not allowed.")
    return text


def capture_screen() -> ScreenCapture:
    """Capture one screenshot on explicit user request; never writes it to disk."""
    try:
        import pyautogui
    except ImportError as exc:
        raise RuntimeError("Install computer controls with: uv sync --extra computer") from exc
    shot = pyautogui.screenshot()
    buffer = io.BytesIO()
    shot.save(buffer, format="PNG")
    return ScreenCapture(buffer.getvalue(), shot.width, shot.height)


def click_screen(x: int, y: int, width: int, height: int) -> None:
    validate_click(x, y, width, height)
    try:
        import pyautogui
    except ImportError as exc:
        raise RuntimeError("Install computer controls with: uv sync --extra computer") from exc
    pyautogui.FAILSAFE = True
    pyautogui.PAUSE = 0.1
    pyautogui.click(x=x, y=y)


def type_into_focused_control(text: str) -> None:
    validate_text(text)
    try:
        import pyautogui
    except ImportError as exc:
        raise RuntimeError("Install computer controls with: uv sync --extra computer") from exc
    pyautogui.FAILSAFE = True
    pyautogui.PAUSE = 0.1
    pyautogui.write(text, interval=0.02)
