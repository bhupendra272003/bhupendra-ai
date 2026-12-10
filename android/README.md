# VYRON AI for Android

Native Android companion built with Kotlin and Jetpack Compose. This module is an evolving client foundation; it is **not yet a fully functional standalone AI assistant** because the default inference provider still reports that no compatible on-device runtime/model is activated.

## Implemented foundations

- Native launcher and Jetpack Compose chat interface with BCR/VYRON branding.
- Runtime-neutral `InferenceProvider` contract. The shipped `UnavailableInferenceProvider` safely returns `ModelNotReady`; it does not send prompts to a network service.
- Encrypted local conversation storage using AES-256-GCM and Android Keystore-backed keys.
- Explicit local history deletion, including erasure of the conversation encryption key.
- User-selected GGUF model-file import into app-private storage, bounded by configured size/free-space limits; a bounded GGUF v2/v3 header preflight rejects other formats, truncated headers, unsupported versions, and tensor/metadata counts whose combined minimum serialized-record footprint cannot fit in the remaining file. This is not a full GGUF parse.
- SHA-256 integrity metadata and re-verification for imported model assets; imports without an independently supplied publisher checksum are explicitly labelled `SELF_HASHED_UNVERIFIED`, while imports matching a user-supplied expected digest are labelled `EXPECTED_SHA256_MATCHED`. A digest match is not a digital signature or proof of publisher identity. Model catalog entries reject malformed IDs and all directory, metadata, or payload symlink aliases, including links that remain inside app-private storage.
- Installed-model inventory and user-initiated model deletion.
- Device diagnostics for Android API level, supported ABIs, available/total system RAM, and app-data filesystem storage, with a user-initiated copyable report; a runtime-readiness evaluator rejects invalid/negative measurements or model requirements instead of treating them as ready, and checks model ABI requirements against the device's full supported-ABI set rather than only its primary ABI.
- A model/runtime compatibility contract that compares runtime identity, numeric version, model format, and device requirements before activation; it is metadata-only and does not load models or discover/install a runtime.
- No bundled model binary and no automatic model download.

## Not implemented yet

- A production on-device inference runtime connected to the chat UI.
- Laptop/desktop pairing or cross-device synchronization.
- Android network/cloud provider integration.
- Always-listening microphone capture, wake-word detection, background recording, or an always-on service.
- Autonomous Android actions or unrestricted device control.

The model asset store accepts GGUF v2/v3 headers only for this llama.cpp-focused import path and records a local SHA-256 for every accepted import. Header preflight does not prove the complete model file is valid; the native runtime must still parse it before any future load. Without an independent expected checksum, this detects later changes but does not establish provenance or authenticity. When an expected checksum is supplied, the import is accepted only if it matches; that match still depends on the user obtaining the checksum from a trustworthy source. The store keeps assets in private storage; it does not prove that a model is compatible with a runtime or load/execute it. Runtime activation requires a separately reviewed adapter and device benchmarks.

## Device constraints

The first physical test target is an OPPO A16 with 4 GB RAM and 64 GB storage. Actual Android version, ABI, available RAM, and free storage must be read from the device before selecting a runtime/model. Do not assume that a model will fit or run acceptably based only on its file size.

## Inference runtime evaluation

The current Android runtime decision and device-specific benchmark gates are documented in [Android inference runtime evaluation](../docs/ANDROID_INFERENCE_RUNTIME_DECISION.md). The isolated LiteRT-LM compile/package experiment and its limitations are documented in [LiteRT-LM compatibility probe](runtime-compat-poc/README.md). No native inference dependency is enabled in the production app module; the unavailable provider remains the safe default until physical-device validation passes.

## Build and test

Requirements:
- JDK 17
- Android SDK platform 35 and build-tools 35.0.0
- Gradle 8.9

From the repository root:

```bash
gradle -p android testDebugUnitTest
gradle -p android assembleDebug
```

Expected debug APK after a successful build:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs Android unit tests and builds the debug APK when Android files change in a pull request, or on the configured Android workflow branches. The workflow uploads the APK as a 14-day artifact.

## Next implementation gates

1. Keep the unavailable inference provider as the safe default until a real runtime passes compatibility and resource tests.
2. Define a signed/verified model manifest and runtime compatibility contract before model activation.
3. Benchmark CPU, RAM, storage, thermal behavior, and battery on the actual OPPO A16.
4. Implement authenticated, opt-in desktop pairing only after a threat model, key lifecycle, revocation, and transport design are reviewed.
5. Add wake-word/background audio only with explicit user opt-in, visible microphone state, battery testing, and Android foreground-service compliance.

The Android app remains a lightweight companion target. Heavy desktop orchestration and large models are not assumed to run on a 4 GB phone.
