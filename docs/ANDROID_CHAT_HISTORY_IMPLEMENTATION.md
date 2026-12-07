# Android Chat History — Milestone 35

## Implemented

- The Android chat screen creates a local conversation store in the app-private `filesDir/conversations` directory.
- Existing encrypted conversations are loaded on screen startup; the latest conversation is restored.
- New user messages and assistant replies are persisted through the M34 AES-GCM store.
- A history panel lists saved conversations and restores a selected conversation.
- A per-conversation delete action removes one saved record.
- Delete-all requires a confirmation dialog and removes saved records plus the Android Keystore key.
- The send action is disabled while initial history restoration is running to avoid overwriting restored state.
- UI status text explains that history is local and reports storage/decryption failures without logging message contents.

## Boundaries

- The default inference provider remains `UnavailableInferenceProvider`; this milestone does not enable AI inference.
- No network permission, cloud sync, account, telemetry, automatic export, or external storage is added.
- The history store is app-private and encrypted; deleting app data or uninstalling the app removes the local data and key.
- This milestone has not yet been physically tested on the OPPO A16.

## Validation still required

- Android unit tests and debug APK build.
- Install on the OPPO A16, send a conversation, force-stop/reopen, and verify restoration.
- Test delete-one and delete-all, then verify deleted conversations cannot be restored.
- Test low-storage and Keystore invalidation/recovery behavior.
