# Milestone 42 — Model activation UI and chat provider wiring

This milestone connects the verified activation service to the Android model manager
and passes an activated provider into the existing chat screen.

## User flow

1. Import a model file through Android's document picker. It is copied to app-private
   storage and SHA-256 is calculated during import.
2. Select the imported model.
3. Choose its local runtime manifest (`.properties` text file).
4. Tap **Verify and activate for chat**.
5. The app re-hashes the model, checks the manifest hash binding, enforces LiteRT-LM
   identifiers, reads live device metrics, and evaluates declared requirements.
6. Only if every preflight check passes is the provider handed to the chat screen.

Manifest reading is capped at 16 KiB. A manifest mismatch or unsupported runtime
leaves the chat provider unchanged. No network fallback is introduced.

## Lifecycle

The Activity owns the activated provider and closes it when the Activity is destroyed.
Replacing an active provider closes the previous provider before storing the new one.
The chat UI displays whether a local provider is active. The native engine is initialized
on the first non-empty prompt, not at activation time.

## What activation does not prove

A passed preflight means only that file integrity and declared device requirements
passed at activation time. It does not prove the native runtime can load the model,
that the model architecture/tokenizer is supported, or that generation fits the
phone's memory and thermal limits.

## Remaining validation

- Android Gradle unit tests and debug APK build.
- Verify Kotlin/Compose and LiteRT-LM API compatibility in CI.
- Test a real, known-compatible LiteRT-LM model on physical hardware.
- Measure first-token latency, generation speed, peak RAM, thermal behaviour,
  and stability on the OPPO A16.
- Confirm Activity recreation and provider cleanup on device.
