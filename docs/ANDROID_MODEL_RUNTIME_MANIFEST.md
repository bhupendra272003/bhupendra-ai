# Milestone 39 — Model runtime manifest and compatibility preflight

This milestone adds a strict version-1 Java-properties-style manifest parser and a
preflight evaluator for the existing Android model asset pipeline.

## Required manifest fields

```properties
schema_version=1
model_format=GGUF
runtime_id=llama.cpp
model_sha256=<64-character SHA-256 of the installed model.bin>
minimum_android_api=26
supported_abis=arm64-v8a
minimum_available_ram_bytes=1073741824
required_free_storage_bytes=536870912
```

Supported format identifiers are `GGUF` and `LITERT_LM`. Supported runtime
identifiers are `llama.cpp` and `litert-lm`. These are manifest identifiers,
not a claim that either inference engine is already bundled or operational.

## Validation and safety

- Maximum manifest length: 16 KiB.
- Unknown, duplicate, missing, malformed, and empty fields are rejected.
- Manifest SHA-256 must match the imported model bytes.
- API level, ABI, and RAM/storage requirements are range-checked.
- Only after model-file integrity is VERIFIED may the evaluator run the device
  requirements through the existing readiness evaluator.

A hash match binds a manifest to a particular file; it does not prove who authored
the manifest, prove model safety, or establish publisher authenticity. Manifests
are therefore treated as untrusted user-supplied metadata. Do not execute model
files or load native code based on a manifest.

## Status meanings

- `MODEL_INTEGRITY_NOT_VERIFIED`: model bytes must be verified before preflight.
- `DEVICE_NOT_READY`: one or more declared hardware/OS requirements are unmet.
- `PREFLIGHT_READY`: declared requirements pass at the time of measurement.

Preflight readiness is not an inference success guarantee. Actual runtime availability,
model architecture support, tokenizer compatibility, memory peaks, latency, and
thermal behaviour still require a real engine and physical-device tests.

## Next integration

The UI can now accept a manifest for a selected model and display the three
assessment states. Do not show a ready state until the selected asset's SHA-256
has been verified and the manifest hash matches it.
