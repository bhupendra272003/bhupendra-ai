# Dual-provider routing and consent

VYRON AI supports local Ollama requests by default and an optional OpenAI Responses API adapter.

## Local-only default

- `VYRON_CLOUD_ENABLED=false` by default.
- Requests default to `provider: "ollama"`.
- Local requests do not call the OpenAI adapter.

## Enable cloud support

1. Add your OpenAI API key to the local `.env` file. Never commit it.
2. Set `VYRON_CLOUD_ENABLED=true`.
3. Restart the API service.
4. Select the OpenAI provider explicitly in a request and set `cloud_consent: true`.

Example request:

```json
{
  "message": "Explain this concept",
  "conversation_id": "default",
  "provider": "openai",
  "cloud_consent": true
}
```

Consent is required on every cloud request. If consent is absent, cloud support is disabled, or the key is missing, the request is rejected before the prompt is persisted or transmitted. VYRON never falls back from a failed local request to a cloud provider.

## Data handling

A cloud request sends the prompt text to the OpenAI Responses API. Do not send passwords, API keys, personal documents, or other sensitive data unless you have independently reviewed whether that transfer is appropriate. Chat messages are also stored in the local SQLite database by the existing chat persistence layer.

The provider status endpoint is `GET /api/v1/providers`. It reports whether cloud is configured, but does not reveal credentials.


## Conversation memory privacy

Local Ollama requests may include up to 12 recent messages from the same conversation. OpenAI requests receive only the current message; stored conversation history is not automatically attached to cloud requests. See [LOCAL_MEMORY.md](LOCAL_MEMORY.md).
