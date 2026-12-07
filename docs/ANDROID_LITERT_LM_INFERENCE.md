# Milestone 40 — LiteRT-LM Android inference adapter

VYRON AI now declares Google's LiteRT-LM Android runtime and includes a CPU-first
adapter implementing the existing `InferenceProvider` boundary.

## Runtime choice

- Artifact: `com.google.ai.edge.litertlm:litertlm-android:0.18.0`
- Input model: a local `.litertlm` file stored outside the APK.
- Backend: CPU by default; GPU is deliberately not enabled until device-specific
  native-library support and stability have been validated.
- Network: this adapter performs no model download and no remote inference.

## Lifecycle guarantees

Engine initialization, conversation creation, streaming, and cleanup are serialized
through one dedicated single-thread executor. Initialization runs off the UI thread.
The engine is retained only after successful initialization; conversation cleanup
precedes engine cleanup. The provider must be closed by its lifecycle owner.

## Safety and readiness

The caller is responsible for supplying a model that has passed file-integrity and
runtime-compatibility checks. The adapter does not infer compatibility from the
filename and does not load arbitrary files itself. It does not automatically select
an imported model or download model weights.

## Remaining integration work

- Wire a selected, manifest-validated `.litertlm` asset into the provider.
- Surface initialization and native runtime errors distinctly in the chat UI.
- Validate the build against the Android CI workflow.
- Load a compatible model and measure actual first-token latency, tokens/second,
  peak memory, thermal behaviour, and sustained stability on the OPPO A16.
- Only after those checks should the model be considered usable on that device.

A successful Gradle build proves dependency and source compatibility only; it does
not prove that a model can run on the target phone.
