# VYRON AI for Android — early native shell

This is the first native Android module for VYRON AI, built with Kotlin and Jetpack Compose.

## Current scope

- Native Android launcher activity and dark chat UI.
- Chat submissions pass through a runtime-neutral InferenceProvider interface.
- The default UnavailableInferenceProvider explicitly reports that no on-device model is installed.
- No Android INTERNET permission, network client, cloud provider, model runtime, persistent chat store, or laptop pairing.
- No model is bundled in the APK.
- This build is not yet a functional AI assistant.

## Target device

The first physical test target is OPPO A16, 4 GB RAM and 64 GB storage. The published India configuration lists a MediaTek Helio G35 and ColorOS 11.1 based on Android 11. Verify the phone's actual Android version under Settings → About device.

A 4 GB phone has limited memory headroom for local language models. Do not assume that any model will fit or run acceptably. Model/runtime selection is a separate, benchmarked milestone.

## Build

Open the android/ directory in Android Studio with JDK 17 and Android SDK 35 installed, or build from a machine with Gradle 8.9:

    gradle -p android testDebugUnitTest
    gradle -p android assembleDebug

Expected debug APK after a successful build:

    android/app/build/outputs/apk/debug/app-debug.apk

This APK is a UI shell for development only, not a functional AI assistant.

## Model files

The model import, integrity, storage, replacement, and deletion design is documented in Android model asset lifecycle (../docs/ANDROID_MODEL_ASSET_LIFECYCLE.md). It is a specification only; no model manager or model binary is implemented yet.

## Next stages

1. Install the shell on the OPPO A16 and verify startup, layout, memory usage, and Android compatibility.
2. Confirm Android version, CPU ABI, and available storage on the physical phone.
3. Benchmark a small supported on-device inference runtime/model against the device's real memory and thermal limits.
4. Implement explicit model import and integrity verification before adding runtime-specific loading.
5. Add durable local conversation storage.
6. Add secure laptop companion pairing only after the mobile authentication design is implemented.
