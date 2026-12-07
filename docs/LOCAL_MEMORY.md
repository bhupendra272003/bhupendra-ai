# Local Memory & Retrieval

## Scope

This milestone adds local persistence, full-text search, conversation history retrieval, and bounded context for local Ollama requests.

## Storage

Messages remain in the existing SQLite `messages` table. Initialization creates an FTS5 external-content index and insert/update/delete triggers. Existing message rows are indexed during initialization, so databases created before this milestone remain readable.

## API

- `GET /api/v1/conversations/{conversation_id}/messages?limit=50`
- `GET /api/v1/memory/search?q=term&conversation_id=optional&limit=20`

History returns the newest requested messages in chronological order. Search uses quoted literal terms joined with AND and can be restricted to one conversation.

## Context policy

Local Ollama requests receive up to 12 recent messages from the same conversation, followed by the current user message. The current message is persisted after context assembly, preventing it from being duplicated in the prompt.

OpenAI requests receive only the current message. Previously stored messages are never automatically included in cloud prompts, even when the user consents to sending the current request. Cloud routing still requires per-request consent, cloud enabled in local configuration, and a configured API key.

## Data handling

Memory stays in the configured local data directory in `vyron.db`. This milestone does not add cloud synchronization, embeddings, automatic summarization, retention expiry, or destructive delete endpoints. Keep the database private and do not commit it to source control.
