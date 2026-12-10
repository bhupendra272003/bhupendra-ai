# VYRON AI for Android — early native app

The Android module is a Kotlin and Jetpack Compose app shell for VYRON AI. It includes local device diagnostics, encrypted conversation history, and model-file management. **It does not yet include a working on-device inference runtime.**

## Implemented capabilities

- Native Android launcher, splash experience, and BCR GROUP-branded VYRON AI interface.
- Read-only device diagnostics for Android version/API, supported ABIs, available and total RAM, available and total app-data filesystem storage, and Android's low-RAM flag.
- Runtime-neutral `InferenceProvider` interface. The current default provider returns `ModelNotReady`; it never sends prompts to a network service.
- Encrypted on-device conversation history using AES-GCM and an Android Keystore-managed key.
- Conversation restore, history listing, individual deletion, and explicit delete-all/key-erasure flow.
- Model-file import through Android's Storage Access Framework into app-private storage.
- Streaming SHA-256 calculation during import, integrity re-verification, installed-model listing, and explicit model deletion.
- Import safety limits: 512 MiB maximum file size and a 1 GiB free-space reserve.
- Runtime-readiness evaluator and unit tests for declared Android API, ABI, available RAM, and free-storage requirements.

## Important current limitations

- No actual LLM inference runtime is integrated. The chat UI is not yet a functioning AI assistant.
- No model is bundled in the APK. Importing a file only stores and verifies its bytes; it does not prove the file is a supported model, load it, or make chat inference available.
- No Android `INTERNET` permission, network client, cloud provider, or automatic cloud fallback is included.
- No laptop pairing or companion connection is implemented.
- Readiness evaluation is a preflight check only. It does not guarantee that a model will load, remain stable, or perform acceptably.
- Model authenticity, architecture compatibility, quantization compatibility, runtime support, and license must be checked separately.

## Device diagnostic snapshot supplied for development

The supplied device snapshot reports:

| Property | Reported value |
|---|---:|
| Android version / API | Android 12 / API 31 |
| Supported ABIs | `arm64-v8a`, `armeabi-v7a`, `armeabi` |
| Total RAM | 3.70 GiB |
| Available RAM at capture | 1.15 GiB |
| Total storage partition | 48.69 GiB |
| Available storage at capture | 8.16 GiB |
| Android low-RAM device flag | No |

Available RAM and storage are point-in-time readings and can change. The ABI list is device capability information; the app must still package a compatible native runtime for the ABI it uses. Prefer the 64-bit `arm64-v8a` path when supported, while retaining 32-bit compatibility only if the selected runtime requires it.

**Do not select or promise a model based on total RAM alone.** Measure peak memory, cold-start time, first-token latency, sustained generation speed, battery use, and thermal behavior on the actual phone before enabling inference.

## Build

Open the `android/` directory in Android Studio with JDK 17 and Android SDK 35 installed, or use a machine with Gradle 8.9:

```bash
gradle -p android testDebugUnitTest
gradle -p android assembleDebug
```

Expected debug APK after a successful build:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

The repository's Android GitHub Actions workflow runs unit tests and builds a debug APK for matching pull requests and configured branches.

## Next development gates

1. Install the current shell on the physical phone and verify launch, navigation, diagnostics, encrypted history, and model import.
2. Capture a fresh device snapshot while idle and under normal app load.
3. Resolve a compatible Android Gradle Plugin/Kotlin/Compose toolchain before adding LiteRT-LM or another runtime.
4. Build an isolated CPU-first proof of concept with a specifically licensed, supported, quantized model.
5. Benchmark and validate offline operation, memory pressure, cancellation, corruption, low storage, process death, battery, and thermal behavior.
6. Only after those gates pass, connect the runtime behind `InferenceProvider` and expose model readiness in the chat UI.
7. Design secure laptop companion pairing separately; do not add network permissions until that feature has its own reviewed authentication and privacy design.
