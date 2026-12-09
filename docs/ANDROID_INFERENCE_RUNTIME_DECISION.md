# Android inference runtime evaluation

Status: evaluation only — no runtime dependency has been added and no model has been loaded on the device.

## Device snapshot supplied from VYRON AI diagnostics

| Measurement | Observed value |
|---|---:|
| Android version / API | Android 12 / API 31 |
| Supported ABIs | arm64-v8a, armeabi-v7a, armeabi |
| Total system RAM | 3.70 GiB |
| Available system RAM at snapshot | 1.14 GiB |
| Android low-RAM flag | No |
| Available storage | 8.73 GiB |
| Total storage partition | 48.69 GiB |

These are a point-in-time snapshot, not fixed device capabilities. Available RAM and storage can change while apps are running. The Android low-RAM flag being false is not evidence that a language model will fit. The device's arm64-v8a ABI is the target for any native inference prototype; 32-bit ABIs are not required for this device.

## Candidate comparison

### 1. llama.cpp — preferred first prototype for GGUF

- Upstream documents Android NDK builds and an Android app binding.
- Android's documented portable build targets arm64-v8a; the example uses Android platform API 28, below this device's API 31.
- The Android binding can read GGUF metadata and load an app-private model file.
- MIT license; retain the license and copyright notice when redistributing.
- A CPU-first prototype avoids assuming that this MediaTek device has a compatible GPU/NPU delegate. Hardware acceleration must be separately verified.
- Integration cost: native C++/JNI packaging, lifecycle and cancellation handling, ABI packaging, and strict memory/context limits.

Sources:
- https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md
- https://github.com/ggml-org/llama.cpp/blob/master/LICENSE

### 2. LiteRT-LM — strong alternative, different model pipeline

- Google provides Android Gradle packages and Kotlin APIs for local LLM sessions and streaming generation.
- The runtime expects LiteRT-LM compatible model artifacts; an imported GGUF file cannot be assumed to load directly. Model conversion/availability and exact Android device support must be proven first.
- Apache-2.0 license; preserve LICENSE and NOTICE/attribution requirements where applicable.
- The Android GPU path has additional native-library requirements; start with a CPU baseline unless the device backend is verified.

Sources:
- https://developers.google.com/edge/litert-lm/android
- https://github.com/google-ai-edge/LiteRT-LM
- https://github.com/google-ai-edge/LiteRT-LM/blob/main/LICENSE

### 3. ExecuTorch — viable, but not the first choice for this GGUF-oriented prototype

- Official Android AAR includes Java/Kotlin bindings and native libraries for arm64-v8a and x86_64.
- Its Android LLM Java APIs are documented as experimental.
- It uses ExecuTorch/PTE model artifacts, not arbitrary GGUF files.
- BSD license; retain required notices and disclaimers.

Sources:
- https://docs.pytorch.org/executorch/stable/using-executorch-android.html
- https://docs.pytorch.org/executorch/stable/llm/run-on-android.html
- https://github.com/pytorch/executorch/blob/main/LICENSE

## Android 12 compatibility finding (verified against upstream v1.1.1)

The upstream `examples/llama.android` app and its `:lib` module both declare `minSdk = 33`. This project targets Android API 26 and the supplied device is Android 12 / API 31. Therefore, **the upstream sample app/library cannot be dropped into this app unchanged**; Android 12 is below its declared minimum. The sample also uses a newer Android Gradle Plugin/Kotlin toolchain and NDK/CMake setup than this repository currently uses.

The upstream lower-level CMake documentation separately shows a portable Android NDK build targeting `arm64-v8a` and Android API 28. That route is compatible with an API 31 device at the native platform level, but it requires this project to own and test its JNI bridge, native packaging, Kotlin lifecycle adapter, and cancellation/resource cleanup. Do not bypass the sample's minSdk requirement by editing its Gradle metadata without auditing all API-33-only calls.

For reproducibility, the upstream latest release observed during this review is **v1.1.1**, tag target commit `1579b02545274244eb159d204218d8dfab37baf0`. Its root license is MIT and requires retaining the copyright and permission notice. Pin this exact tag/commit for any first prototype rather than tracking `master`; re-check the tag, license, transitive native dependencies, and sample API requirements before integrating.

Sources:
- https://github.com/ggml-org/llama.cpp/releases/tag/v1.1.1
- https://raw.githubusercontent.com/ggml-org/llama.cpp/v1.1.1/examples/llama.android/app/build.gradle.kts
- https://raw.githubusercontent.com/ggml-org/llama.cpp/v1.1.1/examples/llama.android/lib/build.gradle.kts
- https://github.com/ggml-org/llama.cpp/blob/v1.1.1/docs/android.md
- https://github.com/ggml-org/llama.cpp/blob/v1.1.1/LICENSE

## Decision

Use **llama.cpp v1.1.1 as the first isolated Android prototype candidate**, but build its native core for API 28 / arm64-v8a and write a project-owned JNI/Kotlin adapter; do not import the upstream Android sample module unchanged. It is not an approved production dependency yet. The reasons are its documented arm64 Android path, GGUF support, CPU-first option, and permissive MIT license. This is a format/build-path fit, not a claim that a particular model will perform well on this phone.

Do not add the native library to the shipping app until the following gates pass:

1. Pin an upstream release/commit and review its full license, notices, and bundled native dependencies.
2. Build only arm64-v8a for the first device prototype; verify the APK contains the expected native libraries and still installs on API 31.
3. Select a legally distributable, explicitly supported small GGUF model. Model-weight licensing must be reviewed separately from runtime licensing.
4. Use a conservative quantized model and short context as a benchmark starting point only; choose final values from measured peak memory, not file size.
5. Run on the physical device and record cold load time, prompt/decode speed, peak app/process memory, thermal behavior, battery drain, cancellation, and low-memory failure handling.
6. Keep `UnavailableInferenceProvider` as the default until the adapter passes the tests and explicit activation flow.
7. Never silently switch to cloud. A local runtime failure must remain a visible local failure.

## First device benchmark checklist

- [ ] Confirm the device ABI reported by Android is arm64-v8a.
- [ ] Record available RAM immediately before model load.
- [ ] Record model file size, model hash, model license, quantization, and context size.
- [ ] Measure cold load and first-token latency.
- [ ] Measure sustained generation and peak memory.
- [ ] Repeat after the device warms up; record throttling and battery impact.
- [ ] Verify cancel/close releases native resources.
- [ ] Verify insufficient-memory errors do not crash the app or leave the chat busy.
- [ ] Re-run on a clean install and with other ordinary apps open.

No model-size or tokens-per-second target is promised by this document. The supplied 1.14 GiB available-RAM snapshot is a warning to benchmark conservatively, not a guarantee that even a small model will run.
