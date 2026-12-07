# Android M50 — Shareable Device Readiness Report

## Purpose

Add a user-initiated way to copy a minimal local device profile from the Device & Runtime Readiness screen. This helps collect the real OPPO A16 Android API, ABI, current available RAM, and app-data storage before selecting a model.

## User flow

1. Open VYRON AI.
2. Tap **Device**.
3. Tap **Refresh device profile**.
4. Tap **Copy device report**.
5. Paste the report into the support/development conversation when the user chooses.

The app does not transmit the report. Copying is an explicit user action and uses Android's local clipboard.

## Data included

- Android release and API level.
- Supported ABIs and primary ABI.
- Current available RAM and reported total RAM.
- Current available app-data filesystem storage and partition total.
- Android low-RAM device flag.

## Data intentionally excluded

- Serial number, IMEI, Android ID, account identifiers.
- Precise location or network identifiers.
- Contacts, messages, files, or conversation contents.
- Model files, prompts, or chat history.

## Interpretation limits

- Available RAM is a changing snapshot and can vary with background apps.
- App-data filesystem free space is not a per-app quota.
- Device profile collection is not a model compatibility verdict.
- A model must still pass source/license/revision/hash checks and native LiteRT-LM inference on the actual phone.
- Copying the report does not send it anywhere automatically.

## Validation

The Android CI workflow should run unit tests, assemble instrumentation tests, build the debug APK, and upload the artifact. CI compilation does not exercise the Android clipboard UI on a physical device; verify the copy action on the OPPO A16 after installing a test build.
