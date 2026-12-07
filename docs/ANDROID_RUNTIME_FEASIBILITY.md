# Android on-device LLM runtime feasibility

**Milestone 23 — research and decision gate**  
**Status: evaluation only; no runtime or model is integrated.**

## Target and constraints

The first target remains OPPO A16 with 4 GB RAM and 64 GB storage. The published India configuration identifies a MediaTek Helio G35 and ColorOS 11.1 based on Android 11. The actual OS version, free storage, ABI, available memory under load, and thermal behavior must be confirmed on the physical device before selecting a runtime or model.

The Android shell currently declares minSdk 26, compileSdk 35, and targetSdk 35. Android 11 is above the minimum API level, but API compatibility alone does not establish that a model will fit or perform acceptably.

## Runtime candidates

### 1. LiteRT-LM (preferred candidate for a Kotlin-first prototype)

Google's current LiteRT-LM documentation lists Kotlin as stable and specifically positions it for native Android applications. Its Android setup documentation currently lists Android API 24+ and a Kotlin Android dependency. LiteRT-LM provides LLM-oriented orchestration, including conversational generation and streaming, on top of LiteRT.

**Advantages**
- Native Kotlin API aligns with the existing Jetpack Compose app.
- Official Android-focused documentation and sample applications.
- Designed for LLM execution rather than only general tensor inference.
- A documented path for CPU/GPU acceleration, subject to device/backend support.

**Risks / validation required**
- Confirm exact dependency coordinates and a pinned release before implementation.
- Confirm the selected model format and supported model architecture.
- Verify whether the target phone's GPU/backend is supported; CPU fallback must remain available.
- Benchmark memory peak, token generation speed, startup time, battery, and thermal throttling on the actual phone.
- Do not assume a 4 GB device can run a useful model merely because the API supports Android 24+.

### 2. llama.cpp Android binding (alternative candidate)

The upstream llama.cpp Android documentation describes a Kotlin/Android binding, GGUF metadata handling, model loading from app-private storage, and token streaming through Kotlin Flow. It also documents Android NDK builds and recommends conservative context sizing because memory use can rise substantially.

**Advantages**
- GGUF model ecosystem and explicit control over quantization/context settings.
- Android sample/binding exists upstream.
- Potentially useful CPU-first fallback when a supported LiteRT-LM model is unavailable.

**Risks / validation required**
- Native build, ABI packaging, JNI/lifecycle integration, and upgrades add maintenance cost.
- Device-specific CPU acceleration must be verified rather than assumed.
- GGUF model compatibility, licensing, memory use, and performance still require device tests.

### 3. MediaPipe LLM Inference (do not start new integration)

Google's current guidance says the MediaPipe LLM Inference API is in maintenance-only mode and recommends migration to LiteRT-LM. It is therefore not the preferred foundation for a new VYRON Android integration.

## Preliminary recommendation

Proceed with a small, isolated LiteRT-LM proof of concept first, while keeping the app's inference interface runtime-neutral. Keep llama.cpp as a fallback candidate if the chosen LiteRT-LM model/backend does not work on the OPPO A16.

This is a direction for a prototype, not a final runtime selection. Do not add a runtime dependency to the production app module or bundle a model until all decision gates below are satisfied.

## Mandatory decision gates

1. **Device confirmation:** record the actual Android version, CPU ABI (preferably from device diagnostics), free storage, and available RAM while the phone is idle.
2. **Model compatibility:** choose only a model explicitly supported by the runtime; record its exact revision, quantization, file size, license, and source.
3. **Memory budget:** measure runtime overhead plus model weights, KV cache, tokenizer, app UI, and Android system headroom. Reject configurations that risk OS process kills.
4. **Performance:** measure cold start, first-token latency, sustained tokens/second, peak memory, battery drain, and thermal throttling over repeated prompts.
5. **Offline proof:** after model installation, disable Wi-Fi and mobile data and verify a complete local conversation with no network permission or traffic.
6. **Failure behavior:** test missing/corrupt model, insufficient storage, cancellation, process death, and low-memory conditions. No silent cloud fallback.
7. **License and supply chain:** verify model and runtime licenses, checksums, dependency provenance, and pinned versions before shipping.

## Implementation boundary for the next milestone

The next code milestone should add a runtime-neutral provider contract and a fake provider test, not inference itself. A later isolated prototype can integrate the selected LiteRT-LM release behind that contract. Keep the app's current no-INTERNET-permission posture until a separately reviewed laptop-companion feature is ready.

## Primary references

- Android on-device AI overview: https://developer.android.com/ai/custom
- LiteRT-LM overview and Kotlin API status: https://developers.google.com/edge/litert-lm/overview
- LiteRT getting started and Android package guidance: https://developers.google.com/edge/litert/overview
- llama.cpp Android documentation: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md
- MediaPipe LLM Inference migration notice: https://ai.google.dev/edge/mediapipe/solutions/genai/llm_inference/android
