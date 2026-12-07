# VYRON AI for Android — early native shell

This is the first native Android module for VYRON AI, built with Kotlin and Jetpack Compose.

## Current scope

- Native Android launcher activity and dark chat UI.
- Local in-memory message display for exercising the interface.
- No Android INTERNET permission, network client, cloud provider, model runtime, or laptop pairing.
- Assistant replies are explicit placeholders; this build does not perform AI inference.
- No model is bundled in the APK.

## Target device

The first physical test target is OPPO A16, 4 GB RAM. OPPO's India specification page lists Helio G35, 4 GB + 64 GB configuration, and ColorOS 11.1 based on Android 11. The app's minimum SDK is 26 (Android 8.0), so Android 11 is within the declared platform range. Verify the phone's actual Android version under Settings → About device.

A 4 GB phone has limited memory headroom for local language models. Do not assume that any model will fit or run acceptably. Model/runtime selection is a separate, benchmarked milestone.

## Build

Open the android/ directory in Android Studio with JDK 17 and Android SDK 35 installed, or build from a machine with Gradle 8.9:

    gradle -p android assembleDebug

Expected debug APK after a successful build:

    android/app/build/outputs/apk/debug/app-debug.apk

This APK is a UI shell for development only, not a functional AI assistant.

## Current validation status

- CI debug build: passed; artifact is published by the Android Actions workflow for a limited retention period.
- Physical OPPO A16 installation: not yet confirmed.
- Actual Android version and free storage: not yet confirmed by the device owner.
- On-device inference: not implemented; no model is bundled.

## Next stages

1. Install the debug APK and complete `docs/ANDROID_DEVICE_SMOKE_TEST.md` on the OPPO A16.
2. Record the phone's actual Android version and free internal storage.
3. Evaluate runtime/model candidates against measured memory, storage, latency, and thermal limits before selecting one.
4. Add durable local conversation storage with explicit privacy controls.
5. Add secure laptop companion pairing only after the mobile authentication design is implemented.
