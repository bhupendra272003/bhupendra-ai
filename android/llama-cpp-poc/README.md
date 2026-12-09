# Android llama.cpp native runtime POC

Status: native core library build experiment only. This is not a production integration and does not load a model.

## Target device facts

The supplied VYRON diagnostics reported Android 12 / API 31, arm64-v8a support, 3.70 GiB total RAM, 1.14 GiB available RAM at capture time, and 8.73 GiB available storage. These are point-in-time values. The first native build targets arm64-v8a and Android API 28 or newer; it does not imply that a model will fit in memory.

## Pinned source and build

- Upstream: https://github.com/ggml-org/llama.cpp
- Release tag: v1.1.1
- Build target: Android NDK, arm64-v8a, API 28
- Portable baseline: GGML_NATIVE=OFF, GGML_OPENMP=OFF, GGML_LLAMAFILE=OFF, LLAMA_OPENSSL=OFF
- Build scope: core `llama` shared library and its GGML dependencies only
- Disabled: common utilities, examples, tools, server, unified CLI, tests, and MTMD
- The output is isolated under this POC and is not added to the shipping APK.

The upstream CMake project exposes separate build switches for optional tools, examples, server, tests, and common utilities. This POC disables those optional targets so the artifact contains only the libraries needed for a project-owned JNI adapter. See the pinned upstream [CMakeLists.txt](https://github.com/ggml-org/llama.cpp/blob/v1.1.1/CMakeLists.txt) and [Android NDK guide](https://github.com/ggml-org/llama.cpp/blob/v1.1.1/docs/android.md).

## CI verification

The workflow checks every packaged shared object with the pinned Android NDK `llvm-readelf` and requires the ELF machine to be `AArch64`. It also requires the expected `libllama.so`, `libggml.so`, `libggml-base.so`, and `libggml-cpu.so` libraries, and rejects unexpected executable files in the minimal package.

## Acceptance gates

1. CI must configure and compile the pinned upstream source successfully.
2. Every packaged shared library must pass the AArch64 ELF check.
3. Confirm the libraries load on Android API 31 before any model benchmark.
4. Select a model only after verifying its exact GGUF architecture, quantization, source, checksum, and model license.
5. Benchmark cold load, first-token latency, sustained tokens/sec, peak process memory, thermal throttling, and battery use on the physical OPPO A16.
6. Integrate only behind the existing provider contract; retain the unavailable provider as production default until device acceptance.
7. No cloud fallback, background microphone, or network permission is introduced by this POC.

## Known limitations

- The upstream Android Studio sample declares a higher minSdk than the target phone, so this POC uses the lower-level NDK route instead.
- No JNI bridge, Kotlin lifecycle adapter, model, or inference call is included yet.
- A successful host CI cross-compile is not a substitute for installation and runtime validation on the physical device.
