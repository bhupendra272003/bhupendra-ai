from __future__ import annotations

from typing import Protocol, runtime_checkable


@runtime_checkable
class TextGenerationProvider(Protocol):
    """Minimal async text-generation contract shared by inference adapters."""

    async def chat(self, message: str) -> str:
        """Return a non-empty assistant response for one user message."""
        ...


@runtime_checkable
class ImageAnalysisProvider(Protocol):
    """Optional local vision capability; not every provider must implement it."""

    async def analyze_image(self, prompt: str, image_base64: str) -> str:
        """Analyze one already-validated image and return a text response."""
        ...
