# Android Runtime Readiness Gate — Milestone 36

## Decision

Do not add LiteRT-LM to the production Android module yet. It is the leading runtime candidate, but the current project uses Kotlin Android and Compose compiler plugins 2.0.21. The current LiteRT-LM Kotlin getting-started guide warns that releases 0.17.0, 0.17.1, 0.18.0 and 0.18.1 carry Kotlin metadata 2.4.0 and require a Kotlin 2.3+ compiler. A direct dependency addition to this project would therefore be an unsafe toolchain mismatch.

The current guide says 0.16.1 carries Kotlin metadata 2.3.0 and needs Kotlin 2.2+, which is also above this project's current Kotlin 2.0.21. Do not pin a dependency merely to make Gradle resolve; first plan and validate a coordinated Android Gradle Plugin, Kotlin, Compose compiler, Gradle and JDK compatibility upgrade in an isolated branch.

## Runtime candidate

LiteRT-LM remains the preferred Kotlin-first proof-of-concept candidate. Its Android guide documents a .litertlm model file, CPU backend, optional GPU backend, asynchronous engine initialization, and streaming conversation API. Model files can be hundreds of MB or more and should not be bundled into the APK. The initial integration must use CPU fallback and an explicitly imported model. GPU native-library declarations are optional and must be validated on target hardware before enabling GPU.

## OPPO A16 constraints

The current target is the OPPO A16 with 4 GB RAM and 64 GB total storage. The user previously reported about 10 GB free internal storage. This is not enough evidence to promise that a model will run: available RAM under load, exact ABI, Android version, thermal behavior and model/runtime peak memory remain unmeasured on the physical phone.

Do not use the phone's total RAM as the available inference budget. A model profile must declare minimum available RAM and storage, minimum Android API, and supported ABIs. The app-side readiness evaluator added in M36 checks those explicit requirements and returns all blocking reasons. It is a preflight gate only, not a runtime memory guarantee.

## Implementation in M36

- Added a runtime-neutral RuntimeModelRequirements and RuntimeDeviceProfile contract.
- Added RuntimeReadinessEvaluator to check Android API, ABI, available RAM and free storage.
- Added unit tests for accepted devices, multiple simultaneous blockers, and unrestricted ABI declarations.
- No LiteRT-LM dependency, model binary, network permission, model downloader, or inference claim is added.

## Required next steps before real inference

1. Capture exact Android API, ABI and available RAM from the physical OPPO A16 using the diagnostics screen.
2. Plan a compatible coordinated toolchain upgrade in an isolated branch. Do not upgrade Kotlin plugins alone.
3. Verify a pinned LiteRT-LM artifact and its transitive Kotlin metadata on CI.
4. Select a model only after reviewing its official model card, supported backend, license, quantization and exact file size.
5. Run a small CPU-first proof of concept behind the existing InferenceProvider boundary.
6. Benchmark cold start, peak memory, first-token latency, sustained generation, battery and thermal behavior on the actual phone.
7. Confirm chat works in airplane mode with no network permission or cloud fallback.

## References checked 2026-12-07

- LiteRT-LM Kotlin getting started and Kotlin metadata compatibility notes: https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md
- LiteRT-LM Android guide: https://developers.google.com/edge/litert-lm/android
- Android LiteRT-LM integration skill and pinned example dependency: https://github.com/android/skills/blob/main/device-ai/litert/litert-lm/SKILL.md
