# Android llama.cpp native POC

Status: build experiment only. This is not a production integration and does not load a model.

## Target device facts

The supplied VYRON diagnostics reported Android 12 / API 31, arm64-v8a support, 3.70 GiB total RAM, 1.14 GiB available RAM at capture time, and 8.73 GiB available storage. These are point-in-time values. The first native build targets only arm64-v8a and Android API 28 or newer; it does not imply that a model will fit in memory.

## Pinned source and build

- Upstream: https://github.com/ggml-org/llama.cpp
- Release tag: v1.1.1
- Build target: Android NDK, arm64-v8a, API 28
- Portable baseline: GGML_NATIVE=OFF, GGML_OPENMP=OFF, GGML_LLAMAFILE=OFF, LLAMA_OPENSSL=OFF
- Build output is isolated under this POC and is not added to the shipping APK.

The upstream Android guide documents NDK cross-compilation for arm64-v8a at Android API 28 and warns against host-native CPU flags for cross-compilation. See https://github.com/ggml-org/llama.cpp/blob/v1.1.1/docs/android.md.

## Acceptance gates

1. CI must configure and compile the pinned upstream source successfully.
2. Artifact inventory must contain the installed CLI and native libraries.
3. Inspect ELF architecture for every shared library and executable; it must be AArch64.
4. Confirm the artifact installs/loads on Android API 31 before any model benchmark.
5. Select a model only after verifying its exact GGUF architecture, quantization, source, checksum, and model license.
6. Benchmark cold load, first-token latency, sustained tokens/sec, peak process memory, thermal throttling, and battery use on the physical OPPO A16.
7. Keep the runtime behind the existing provider contract; retain the unavailable provider as production default until device acceptance.
8. No cloud fallback, background microphone, or network permission is introduced by this POC.

## Known limitation

The upstream Android Studio sample currently has a higher minSdk than the target phone. This POC intentionally uses the documented lower-level NDK route and does not copy that sample module into the application.
