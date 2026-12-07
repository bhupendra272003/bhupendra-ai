# VYRON AI for Android

Native Android application built with Kotlin and Jetpack Compose. This is a separate Android client; it does not require VyronOS and must not modify the VyronOS source tree.

## Implemented foundations

- Native launcher, branded splash resources, and dark chat interface.
- Runtime-neutral inference provider contract and LiteRT-LM Android provider.
- Encrypted local conversation storage.
- User-selected model import into app-private storage, size limits, SHA-256 verification, catalog, and model lifecycle controls.
- Runtime manifest parsing and device-readiness preflight checks.
- Device diagnostics for Android API, supported ABIs, RAM, and app-data filesystem storage.
- User-initiated copy of a privacy-limited device-readiness report (M50).
- JVM unit tests and an opt-in instrumentation test that requires a real model file.

## Important status — not yet release-ready

- No model weights are bundled in the APK.
- A model must be imported and explicitly activated by the user.
- The current LiteRT-LM Android dependency is pinned to 0.18.0.
- CI compiles the instrumentation test APK; CI does not run native inference on an OPPO A16.
- A successful debug build does not prove that a model loads, generates a response, or performs acceptably on the target phone.
- Physical OPPO A16 installation, real-model inference, memory/thermal/latency checks, and repeated-turn validation remain outstanding.
- No Android INTERNET permission, cloud fallback, or laptop pairing is implemented. The Android app is designed to remain standalone and offline.

## Model import policy

The current model store enforces a maximum model file size of 512 MiB and preserves at least 1 GiB of free storage. It computes SHA-256 while importing and can compare against a user-supplied expected hash.

A matching hash verifies byte identity only. It does not authenticate the publisher, establish the license, prove the model format, or establish runtime/device compatibility. Model source, license, immutable revision, manifest, runtime version, ABI, RAM, storage, and real inference must all be checked before a model is approved.

See:
- `../docs/ANDROID_MODEL_ASSET_LIFECYCLE.md`
- `../docs/ANDROID_M46_PROJECT_AUDIT.md`
- `../docs/ANDROID_M49_MODEL_CANDIDATE_AUDIT.md`
- `../docs/ANDROID_M51_LITERT_MODEL_CANDIDATE_RESEARCH.md`

## Build

Requirements:
- JDK 17
- Android SDK Platform 35 and Build Tools 35.0.0
- Gradle 8.9

From the repository root:

    gradle -p android testDebugUnitTest
    gradle -p android assembleAndroidTest
    gradle -p android assembleDebug

Expected debug APK:

    android/app/build/outputs/apk/debug/app-debug.apk

GitHub Actions runs the Android unit tests, assembles the instrumentation APK, builds the debug APK, and uploads the debug artifact. These checks validate compilation and JVM tests only; they are not a substitute for a connected-device inference run.

## Target-device validation

The first physical test target is the OPPO A16. The reported retail configuration is 4 GB RAM and 64 GB storage, but the actual installed Android version, API level, ABI, currently available RAM, and free app-data storage must be read from the phone.

After installing a CI debug APK:

1. Open **Device & Runtime Readiness**.
2. Tap **Refresh device profile**.
3. Tap **Copy device report**.
4. Paste the report into the development conversation when ready.
5. Run the real-model instrumentation test only with a reviewed model file, immutable source revision, verified SHA-256, and compatible runtime.
6. Record successful generation, repeated-turn correctness, cold-start time, latency, peak memory, thermal behaviour, and crash-free lifecycle behaviour.

Do not claim OPPO A16 model compatibility until the physical-device gates pass.

## Next development gates

1. Receive and review the real OPPO A16 device-readiness report.
2. Decide whether the LiteRT-LM runtime can safely move from 0.18.0 to a version required by a suitable model.
3. Pin one exact model revision only after source, license, size, hash, manifest, and runtime compatibility review.
4. Pass the real-model instrumentation test on the OPPO A16.
5. Complete performance, memory, thermal, lifecycle, and multi-turn chat validation.
6. Prepare signed release packaging only after the device validation gates pass.

Secure laptop companion pairing remains a separate future design and is not part of the standalone offline Android release.
