# Android llama.cpp native runtime POC

Status: the isolated diagnostic app now includes a bounded user-selected GGUF import path and explicit native model load/unload controls. It still does not generate tokens and is not connected to production chat.

## Target and build

- Upstream: https://github.com/ggml-org/llama.cpp
- Pinned release: v1.1.1
- Android NDK, arm64-v8a, API 28 baseline
- Diagnostic APK: minSdk 28, targetSdk 35
- Portable CPU baseline: GGML_NATIVE=OFF, GGML_OPENMP=OFF, GGML_LLAMAFILE=OFF, LLAMA_OPENSSL=OFF
- Exactly five native libraries: llama, ggml, ggml-cpu, ggml-base, and the project JNI bridge
- The POC is isolated and is not added to the shipping APK.

## Diagnostic model-load flow

1. User explicitly chooses a document through Android's system document picker.
2. The app copies the selected file into app-private storage; it does not download or bundle model weights.
3. Import rejects files over 500 MiB, requires at least 700 MiB currently available system RAM, and performs a bounded GGUF magic/version (v2/v3) preflight.
4. The app calculates SHA-256 as an integrity fingerprint. This is not publisher authentication, a digital signature, or proof of model license.
5. After native backend initialization, the user explicitly taps **Load selected model**. llama.cpp loads one model with CPU-only settings and memory mapping.
6. The user can explicitly unload the model. Backend shutdown also frees a loaded model before releasing llama.cpp.
7. The copyable device report records import, model-load, shutdown, model size, local SHA-256, device/OS/ABI, current RAM/storage, and clearly labels token generation as not implemented.

The 500 MiB import cap and 700 MiB available-RAM floor are conservative diagnostic gates, not a guarantee that a model fits. The GGUF header check is not a complete GGUF parser or security validation. Only load models whose architecture, quantization, source checksum, and license have been independently reviewed. Use a trusted model source.

## JNI lifecycle

- nativeInitialize initializes the backend.
- nativeLoadModel accepts an app-private path and loads at most one model.
- nativeUnloadModel releases the model.
- nativeShutdown releases any remaining model and then the backend.
- Kotlin serializes operations and exposes the lifecycle only from the diagnostic activity.
- The JNI adapter is not registered as the production inference provider. The production unavailable provider remains the default.
- No INTERNET permission, cloud fallback, background microphone, or automatic model downloader is added.

## CI verification

The ARM64 workflow builds the pinned llama.cpp libraries and diagnostic APK. It verifies the final merged APK manifest, package ID, SDK levels, absence of INTERNET permission, ARM64-only packaging, exactly five shared libraries, AArch64 ELF machine type, dependency closure, and all four exported JNI methods (nativeInitialize, nativeLoadModel, nativeUnloadModel, nativeShutdown).

CI compilation does not prove that a selected model loads on a physical phone. Physical OPPO A16 testing must capture model identity/license, cold load result and duration, memory before/after, unload/shutdown, and airplane-mode status. Token generation, first-token latency, tokens/sec, cancellation, thermal and battery testing remain later gates.

## Safety and acceptance boundary

- Keep all changes on feature/b-one-hybrid-intelligence-foundation; do not change main.
- Keep production inference disabled until physical-device evidence is reviewed.
- Never treat a local SHA-256 as publisher verification.
- Do not infer model compatibility or available memory from a past device snapshot.
- No cloud fallback or network permission is introduced by this POC.
