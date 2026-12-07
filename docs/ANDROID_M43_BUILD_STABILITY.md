# Milestone 43 — Build stability and model startup

## Build configuration
The Android module now uses Kotlin's typed `compilerOptions` DSL and targets JVM 17.
The legacy `kotlinOptions.jvmTarget` property is rejected by the Kotlin Gradle
plugin version used by this project.

## Model manifest setup
The manifest is a user-supplied Java-properties-style text file. Copy this template
and replace every placeholder with values published for the exact model build and
runtime you obtained. Do not guess RAM, storage, ABI, Android API, format, or runtime
requirements.

```properties
schema_version=1
model_format=LITERT_LM
runtime_id=litert-lm
model_sha256=<64-character-lowercase-sha256-of-the-exact-model-file>
minimum_android_api=<minimum-supported-android-api>
supported_abis=<comma-separated-supported-abis>
minimum_available_ram_bytes=<documented-minimum-free-ram-in-bytes>
required_free_storage_bytes=<required-free-storage-in-bytes>
```

This template is not a model download, compatibility guarantee, or signed publisher
statement. A matching SHA-256 binds the manifest to imported bytes; it does not
authenticate the publisher. Use only model packages and manifests from sources
you trust.

## Runtime status and lifecycle
- Preflight activation confirms file integrity, manifest binding, and declared
  device requirements at activation time only.
- The native engine initializes lazily on the first non-empty prompt.
- Native initialization or generation failures now return a distinct generic
  runtime-failure result instead of being mislabeled as insufficient memory.
- Coroutine cancellation is propagated instead of being converted to a normal
  failure result.
- Provider shutdown queues native cleanup behind active generation and does not
  synchronously wait on the Activity lifecycle thread.

## Validation still required
A passing Android CI build is required before calling this milestone build-stable.
A real supported model must still be imported and tested on physical Android
hardware for load success, output quality, peak memory, latency, thermal behaviour,
and repeated open/close lifecycle behaviour. No model weights are bundled in the
APK or downloaded by this app.
