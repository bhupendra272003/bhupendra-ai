"""Parse local vision suggestions into review-only screen targets."""

from __future__ import annotations

import json
import re
from typing import Any


def parse_ui_targets(response: str, width: int, height: int) -> list[dict[str, Any]]:
    """Return bounded candidate centers; these are suggestions, never executable actions."""
    if width <= 0 or height <= 0:
        raise ValueError("A valid screenshot size is required.")
    if len(response) > 12_000:
        raise ValueError("Vision response exceeded the 12 KB parsing limit.")
    text = response.strip()
    fenced = re.fullmatch(
        r"\x60\x60\x60(?:json)?\s*(.*?)\s*\x60\x60\x60",
        text,
        re.DOTALL | re.IGNORECASE,
    )
    if fenced:
        text = fenced.group(1)
    try:
        payload = json.loads(text)
    except json.JSONDecodeError as exc:
        raise ValueError(
            "Vision response was not valid JSON. Try analysing the screenshot again."
        ) from exc
    elements = payload.get("elements") if isinstance(payload, dict) else None
    if not isinstance(elements, list):
        raise ValueError("Vision response must contain an elements array.")
    targets: list[dict[str, Any]] = []
    for item in elements[:20]:
        if not isinstance(item, dict):
            continue
        label = item.get("label")
        x, y = item.get("center_x"), item.get("center_y")
        if not isinstance(label, str) or not label.strip() or len(label) > 100:
            continue
        if (
            isinstance(x, bool)
            or isinstance(y, bool)
            or not isinstance(x, int)
            or not isinstance(y, int)
        ):
            continue
        if 0 <= x < width and 0 <= y < height:
            targets.append({"label": label.strip(), "x": x, "y": y})
    return targets
