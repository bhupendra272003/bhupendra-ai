# M47 — Real LiteRT-LM model instrumentation gate

**Status:** instrumentation test and reproducible device procedure added. A successful CI build only compiles the test; it does not run a native model or certify a device.

## What this adds

- An opt-in Android instrumentation test that accepts a real .litertlm file path.
- The test requires the expected SHA-256, model source, and exact revision; it verifies the bytes before native runtime initialization.
- The test constructs the production LiteRT-LM provider, initializes the native runtime through the first prompt, and requires a non-empty generated response.
- Device logs record model identity, Android version, ABI, available RAM, free app storage, and generation elapsed time.
- CI assembles the instrumentation APK. No model weights are committed, bundled, downloaded by the app, or fetched by CI.

## Device procedure

Use a genuine .litertlm model from a documented LiteRT Community model card. Confirm its license, exact immutable revision, file size, architecture support, and device requirements before use. A matching SHA-256 identifies exact bytes but does not authenticate the publisher or license.

1. Build and install the app plus instrumentation APK:
   cd android
   ./gradlew assembleDebug assembleDebugAndroidTest
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

2. Create the app-specific external test directory and push the model:
   adb shell mkdir -p /sdcard/Android/data/com.vyronai.mobile/files/vyron-integration
   adb push /absolute/path/to/your-model.litertlm /sdcard/Android/data/com.vyronai.mobile/files/vyron-integration/model.litertlm

3. Calculate the model SHA-256 on the host, and run with explicit source/revision metadata:
   sha256sum /absolute/path/to/your-model.litertlm
   ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.modelPath=/sdcard/Android/data/com.vyronai.mobile/files/vyron-integration/model.litertlm -Pandroid.testInstrumentationRunnerArguments.modelSha256=REPLACE_WITH_64_HEX_SHA256 -Pandroid.testInstrumentationRunnerArguments.modelSource=OFFICIAL_MODEL_CARD_URL -Pandroid.testInstrumentationRunnerArguments.modelRevision=IMMUTABLE_REVISION

4. Save the test result and logcat evidence:
   adb logcat -d -s VyronModelValidation:I
   Record the exact phone model, Android API, ABI, available RAM, free storage, model source/revision, model SHA-256, generation elapsed time, and any crash/thermal observations.

## Important boundaries

- The test intentionally fails if any required argument is missing, the digest is malformed, or the file hash differs. It does not silently skip.
- CI runs assembleDebugAndroidTest only. A connected physical device and a compatible model are required for connectedDebugAndroidTest.
- The existing in-app importer still enforces a 512 MiB model-file cap and a 1 GiB free-space reserve. The instrumentation procedure is a separate validation route and does not change those product safeguards.
- A model being in .litertlm format does not by itself establish that it fits the OPPO A16 or that the selected runtime build supports its architecture.
- Hash equality does not authenticate the publisher. The app's current user-supplied runtime manifest is still not publisher-signed.
- A successful test on one device/model pair is evidence only for that exact pair and configuration; it is not a universal compatibility claim.

## References

- LiteRT-LM Android Kotlin API: https://developers.google.com/edge/litert-lm/android
- LiteRT-LM model format and device/backend guidance: https://developers.google.com/edge/litert/next/litert_lm_npu
- LiteRT Community model example requiring LiteRT-LM 0.18.0 or newer: https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct
