# Android runtime device profile — Milestone 37

## Purpose

M36 introduced a pure readiness evaluator. M37 adds the Android platform adapter that supplies a point-in-time profile to that evaluator.

## Collected locally

- Android API level from `Build.VERSION.SDK_INT`.
- Primary ABI from the first entry in `Build.SUPPORTED_ABIS`.
- Currently available system RAM from `ActivityManager.MemoryInfo.availMem`.
- Available bytes on the app-private data filesystem from `StatFs(filesDir)`.

The adapter reads only platform state. It does not request new permissions, inspect user files, or send diagnostics off-device.

## Important limitations

- Available RAM is volatile and must be sampled again immediately before model loading.
- The primary ABI is only a concise selection value; a runtime may have a different native ABI support matrix.
- Free bytes on the app data filesystem are not a per-app quota and may change after the snapshot.
- A passing readiness result is not proof that the runtime will load or remain stable.
- No model-specific thresholds are selected in this milestone because the runtime and exact model remain unpinned.

## Validation

JVM tests cover deterministic ABI selection. Android CI compiles the platform adapter and runs the Android unit test suite. Physical OPPO A16 readings and runtime benchmarks remain outstanding.
