# Android M45 — LiteRT-LM 0.18.0 API compatibility

## CI finding

M44 corrected the Kotlin Gradle DSL, allowing the Android unit-test task to reach Kotlin compilation. The first M44 CI run then failed because the resolved `litertlm-android:0.18.0` dependency does not expose `Conversation.sendMessageStream(String)`; compilation reported an unresolved reference in `LiteRtLmInferenceProvider.kt`.

## Change

Use the Flow-returning `Conversation.sendMessageAsync(String)` API that is documented for the Android LiteRT-LM integration and available to the pinned 0.18.0 dependency. Collection remains on the provider's single-thread dispatcher. This avoids upgrading the runtime dependency without evidence that a newer version is required.

## References

- Android LiteRT-LM guide: https://developers.google.com/edge/litert-lm/android
- Kotlin API source: https://github.com/google-ai-edge/LiteRT-LM/blob/main/kotlin/java/com/google/ai/edge/litertlm/Conversation.kt

## Validation boundary

This change addresses the exact compiler error from M44 run #68. M45 CI must still confirm compilation and tests. No APK, successful native model load, real inference, or physical-device test is claimed.
