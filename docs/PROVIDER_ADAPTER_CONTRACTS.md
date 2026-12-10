# Provider adapter contracts

VYRON keeps provider-specific configuration and transport inside each adapter. Shared application code can depend on these small structural interfaces:

- `TextGenerationProvider`: async `chat(message) -> str`.
- `ImageAnalysisProvider`: optional async `analyze_image(prompt, image_base64) -> str`.

Ollama implements both contracts. OpenAI Responses implements text generation only. Vision is an optional capability and must never be assumed to exist on every provider.

These protocols do not select providers, initialize network clients, change consent behavior, or add automatic fallback. The API remains responsible for enforcing local-first routing and explicit per-request cloud consent before constructing or calling the cloud adapter.

The contracts are intentionally dependency-free and use Python structural typing. New engines can implement them without inheriting a VYRON base class or importing an upstream agent framework.

## Local model readiness

The read-only diagnostics endpoint reports Ollama service reachability separately from configured model availability. When Ollama is reachable, configured chat and vision models are reported as `available` or `missing`; when the service cannot be checked, their status is `unknown`, not `missing`. The installed model tag list is returned for local setup visibility. Diagnostics never downloads, installs, or switches models and does not trigger cloud fallback.
