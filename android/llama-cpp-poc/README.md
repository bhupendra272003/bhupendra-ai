# Android llama.cpp native runtime POC

Status: native core libraries and an isolated JNI backend probe are built in CI. This is not a production integration and does not load a model or perform inference.

## Target device facts

The supplied VYRON diagnostics reported Android 12 / API 31, arm64-v8a support, 3.70 GiB total RAM, 1.14 GiB available RAM at capture time, and 8.73 GiB available storage. These are point-in-time values. The native build targets arm64-v8a and Android API 28 or newer; it does not imply that a model will fit in memory.

## Pinned source and build

- Upstream: https://github.com/ggml-org/llama.cpp
- Release tag: v1.1.1
- Build target: Android NDK, arm64-v8a, API 28
- Standalone diagnostic app minimum SDK: API 28, aligned with the native libraries' Android API baseline.
- Portable baseline: GGML_NATIVE=OFF, GGML_OPENMP=OFF, GGML_LLAMAFILE=OFF, LLAMA_OPENSSL=OFF
- Build scope: core `llama` shared library and its GGML dependencies only
- Disabled: common utilities, examples, tools, server, unified CLI, tests, and MTMD
- JNI bridge: `libvyron_llama_jni.so`, linked against the four core shared libraries
- The output is isolated under this POC and is not added to the shipping APK.

The upstream CMake project exposes separate build switches for optional tools, examples, server, tests, and common utilities. This POC disables those optional targets so the artifact contains only the libraries needed for the project-owned JNI adapter. See the pinned upstream [CMakeLists.txt](https://github.com/ggml-org/llama.cpp/blob/v1.1.1/CMakeLists.txt) and [Android NDK guide](https://github.com/ggml-org/llama.cpp/blob/v1.1.1/docs/android.md).

## JNI probe boundary

- `LlamaCppNativeBridge.kt` declares the JNI methods used by the probe.
- `LlamaCppRuntimeProbe` loads libraries only when explicitly invoked, in dependency order.
- The native probe initializes llama.cpp's backend and returns its system-information string; shutdown releases the backend.
- Runtime exceptions during backend initialization are converted into an explicit unavailable result so the diagnostic screen can show a failure instead of remaining in a loading state.
- If JNI cannot allocate the system-information return string, the native bridge frees the backend before returning failure.
- The probe does not open a model, accept prompts, or generate tokens.
- The diagnostic screen provides a copyable device test report with UTC capture time, app package/version, exact branch commit, device/OS/ABI details, current available RAM and app-data filesystem storage, initialization and shutdown results, native system information, and explicit model/inference NOT TESTED labels. The clipboard and on-screen report use the same captured snapshot.
- The initialize and shutdown controls are disabled while each operation is running to prevent overlapping user actions.
- The Kotlin bridge is not registered as the production `InferenceProvider`; `UnavailableInferenceProvider` remains the safe default.
- No INTERNET permission or cloud fallback is added.

## CI verification

The workflow compiles the pinned llama.cpp core, compiles the JNI bridge with the Android NDK, and packages exactly five shared objects. Before upload, it inspects the final APK's merged manifest to confirm the package ID, minSdk 28, targetSdk 35, and absence of INTERNET permission; it also confirms that the APK contains exactly five native libraries under arm64-v8a and no other ABI. It then checks every packaged shared object with `llvm-readelf` for ELF machine `AArch64`, verifies that both JNI entry points required by the Kotlin bridge are exported, and confirms every internal llama.cpp/GGML shared-library dependency is present. Unexpected executable files are rejected. The workflow uploads the verified diagnostic APK plus the native library inventory.

## Acceptance gates

1. CI must configure and compile the pinned upstream source and JNI bridge successfully.
2. Every packaged shared library must pass the AArch64 ELF check, both JNI methods must be exported, and internal native dependencies must resolve within the packaged library set.
3. Install the diagnostic APK on Android API 31, tap **Initialize native backend**, then **Shutdown backend**, and use **Copy device test report** to capture the result. Both initialization and shutdown must report PASS.
4. Select a model only after verifying its exact GGUF architecture, quantization, source, checksum, and model license.
5. Benchmark cold load, first-token latency, sustained tokens/sec, peak process memory, thermal throttling, and battery use on the physical OPPO A16.
6. Integrate generation only behind the existing provider contract; retain the unavailable provider as production default until device acceptance.
7. No cloud fallback, background microphone, or network permission is introduced by this POC.

## Known limitations

- The upstream Android Studio sample declares a higher minSdk than the target phone, so this POC uses the lower-level NDK route instead.
- The isolated diagnostic APK is built by CI and contains only arm64-v8a native libraries. It exposes explicit initialize/shutdown buttons and reports a copyable device acceptance report stamped with the source commit and a resource snapshot. It does not load a model or generate tokens. The APK is a CI artifact; no on-device load test has been performed.
- A successful host CI cross-compile is not a substitute for installation and runtime validation on the physical device.
