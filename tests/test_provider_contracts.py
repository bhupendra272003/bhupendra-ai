from __future__ import annotations

import inspect

from vyron.providers.contracts import ImageAnalysisProvider, TextGenerationProvider
from vyron.providers.ollama import OllamaProvider
from vyron.providers.openai_responses import OpenAIResponsesProvider


def test_ollama_provider_implements_text_and_image_contracts() -> None:
    provider = OllamaProvider(base_url="http://127.0.0.1:11434", model="test-model")

    assert isinstance(provider, TextGenerationProvider)
    assert isinstance(provider, ImageAnalysisProvider)
    assert inspect.iscoroutinefunction(provider.chat)
    assert inspect.iscoroutinefunction(provider.analyze_image)


def test_openai_provider_implements_text_contract_only() -> None:
    provider = OpenAIResponsesProvider(api_key="test-key", model="test-model")

    assert isinstance(provider, TextGenerationProvider)
    assert not isinstance(provider, ImageAnalysisProvider)
    assert inspect.iscoroutinefunction(provider.chat)


def test_provider_contracts_do_not_require_provider_specific_configuration() -> None:
    class MinimalTextProvider:
        async def chat(self, message: str) -> str:
            return "response"

    class MinimalVisionProvider:
        async def analyze_image(self, prompt: str, image_base64: str) -> str:
            return "description"

    assert isinstance(MinimalTextProvider(), TextGenerationProvider)
    assert isinstance(MinimalVisionProvider(), ImageAnalysisProvider)
