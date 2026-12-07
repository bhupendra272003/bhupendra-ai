# Milestone 44 — Kotlin Gradle DSL and LiteRT-LM API alignment

## Kotlin compiler configuration
The Android application uses the legacy Android Kotlin Gradle plugin
(`org.jetbrains.kotlin.android`), not the Kotlin Multiplatform Android target.
For this plugin, configure JVM compiler options through the top-level
`kotlin { compilerOptions { ... } }` extension. Do not place
`compilerOptions` inside the Android Gradle `android { }` block.

The project targets JVM 17 for Kotlin and Java compilation.

## LiteRT-LM API alignment
The app pins `com.google.ai.edge.litertlm:litertlm-android:0.18.0`.
The inference adapter now uses `Conversation.sendMessageStream(prompt)`,
the current Flow-based streaming API. The older `sendMessageAsync` method
is deprecated in the current Kotlin API documentation.

Engine initialization remains on a dedicated single-thread executor, not
the Android main thread. The app remains CPU-first and does not silently
switch to a network inference service.

## Compatibility evidence
- Kotlin Gradle Plugin 2.4.21 supports Gradle 8.9 and Android Gradle Plugin
  8.7.3 according to Kotlin's published compatibility table.
- LiteRT-LM Android 0.18.0 requires a Kotlin compiler 2.3 or newer because
  its AAR carries Kotlin 2.4 metadata; this project uses Kotlin 2.4.21.
- The current LiteRT-LM Kotlin guide documents `sendMessageStream` as the
  recommended Flow API and marks `sendMessageAsync` deprecated.

References:
- https://kotlinlang.org/docs/gradle-compiler-options.html
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md

## Validation boundary
This change corrects the two known integration points from CI and API review.
It does not prove the Android project compiles until GitHub Actions passes.
It does not prove a model loads or generates output. That still requires a
publisher-sourced `.litertlm` model, its verified requirements, and physical
Android device testing. No model weights are bundled or downloaded.
