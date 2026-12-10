# LiteRT-LM Android compatibility probe

This is a deliberately isolated Android application. It is not included in the production `android/app` module and does not change the production inference provider.

## Pinned compatibility stack

- Android Gradle Plugin: 8.13.2
- Kotlin Android and Compose plugins: 2.3.21
- Gradle: 8.13
- JDK: 17
- LiteRT-LM Android artifact: 0.18.1
- Compile SDK / target SDK: 35
- Minimum SDK: 26
- First target ABI: arm64-v8a

The separate toolchain tests whether the pinned LiteRT-LM artifact can be resolved, compiled against, and packaged without upgrading the production app's Kotlin 2.0.21 toolchain.

## APK boundary verification

`verify-apk.sh` checks the final merged APK, not just Gradle source configuration:

- Application ID is `com.vyronai.runtimepoc`.
- Minimum SDK is 26 and target SDK is 35.
- The merged manifest does not request `android.permission.INTERNET`.
- At least one native shared library is packaged, and every packaged `.so` is under `lib/arm64-v8a/`.
- No `.litertlm`, `.gguf`, or `.tflite` model file is bundled.

The CI job runs Kotlin compilation, assembles the APK, runs the APK verifier, and only then uploads the compatibility artifact.

## What this probe does not prove

The activity references the LiteRT-LM `Engine` API to verify compile-time API visibility. It intentionally does not create an engine, load a model, run inference, or measure device performance. An APK build and a successful activity launch do not prove native runtime initialization or offline inference.

Do not copy this dependency into the production Android module based on this probe. Keep `UnavailableInferenceProvider` as the production default.

## Next acceptance gate

Install the CI-produced APK on the physical OPPO A16 (Android 12 / API 31 / arm64-v8a) and confirm that the isolated activity installs and opens. A later, separately reviewed probe must initialize the pinned runtime with a legally distributable compatible model, then measure peak memory, cold start, first-token latency, sustained generation, thermal impact, battery use, cancellation, and airplane-mode behavior. Do not bundle a model or enable production inference until those gates pass.
