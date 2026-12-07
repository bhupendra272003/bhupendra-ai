# Android Local Conversation Storage — Design

## Status

Design proposal for the next Android milestone. This document does not claim that chat history is implemented.

## Goals

- Keep conversation history on the Android device by default.
- Do not add network access, cloud sync, account sign-in, telemetry, or automatic uploads.
- Make data deletion explicit and predictable.
- Avoid writing prompts, replies, model content, or encryption keys to logs.
- Preserve the current runtime-neutral inference boundary.

## Proposed storage design

1. Store a versioned conversation document in the app-private internal files directory.
2. Encrypt the serialized document with AES-256-GCM.
3. Generate and retain the encryption key in Android Keystore; never serialize key material into app files or preferences.
4. Use a fresh random 96-bit nonce for every encryption operation with the same key. Store the nonce, ciphertext, authentication tag, and format version in a small binary envelope.
5. Use authenticated additional data containing the format version and application-defined record identifier to prevent envelope swapping.
6. Write to a temporary file, flush and close it, then atomically replace the previous file. Recover safely from an interrupted write.
7. Validate version, bounds, and authentication before deserializing. Reject malformed or unauthenticated data without displaying partial content.

## Data model

- Conversation: stable random identifier, title, created/updated timestamps, ordered messages.
- Message: stable identifier, role, text, timestamp.
- Keep model/runtime diagnostics separate from conversation content.
- Do not store API keys, passwords, or unrelated device identifiers in chat records.

## Key lifecycle and recovery

- Use a non-exportable Android Keystore AES key.
- If the key is invalidated, missing, or the ciphertext fails authentication, report that the local history cannot be decrypted. Do not silently recreate a key and overwrite the old data.
- Provide a clear user-initiated delete-all-history action. Delete encrypted files and the associated Keystore key.
- Reinstall/backup behavior must be explicitly designed; do not back up ciphertext without a corresponding supported key-recovery policy.

## Privacy and UX requirements

- Show a clear local-only explanation before enabling saved history.
- Offer a setting to disable history and delete existing records.
- Provide per-conversation deletion and delete-all confirmation.
- Never export or share history unless the user explicitly invokes an export action and confirms the destination.
- Keep lock-screen notifications free of message contents by default.

## Resource limits

- Bound message count, message size, and total stored bytes.
- Avoid loading the entire history into memory; paginate or load recent messages.
- Keep model files and chat history in separate directories and lifecycle paths.
- Storage availability must be checked before writes; failures must preserve the previous valid file.

## Test plan before implementation is accepted

- Encryption/decryption round trip and wrong-key/authentication failure.
- Nonce uniqueness across repeated writes.
- Corrupt/truncated envelope and unsupported version handling.
- Interrupted write recovery and atomic replacement.
- Delete one conversation and delete all history, including key deletion.
- Large history bounds and low-storage behavior.
- Process restart persistence.
- Verify the Android manifest still has no INTERNET permission and inspect the built APK permissions.
- Physical OPPO A16 test for startup time, memory pressure, and repeated chat-history reads/writes.

## Out of scope

- Cloud sync, laptop pairing, remote backup, analytics, telemetry, model inference, and automatic export.
- This design alone does not make the Android app a functioning AI assistant.


## Implementation status — Milestone 34

Implemented in the Android module:
- Android Keystore AES-256 key creation and lookup.
- AES/GCM/NoPadding encryption with a fresh platform-generated nonce for each encryption.
- A versioned encrypted file envelope with conversation ID and format version authenticated as additional data.
- App-private conversation files, bounded serialization, UUID path validation, and atomic replacement.
- Per-conversation deletion and delete-all with explicit Keystore key erasure.
- Fail-closed reads when the key is missing; the read path does not silently generate a replacement key.
- JVM tests for round-trip persistence, ciphertext tampering, unsafe identifiers, per-record deletion, key erasure, and missing-key handling.

Not yet implemented:
- Chat UI integration, history list/restore UX, opt-in setting, and retention controls.
- Physical-device validation of Android Keystore behavior on OPPO A16.
- Backup/restore or key-recovery support; Android app backup remains disabled.
- User-facing recovery UI for corrupted records or invalidated keys.

The repository performs file and cryptographic work on Dispatchers.IO. No chat content is logged or transmitted.
