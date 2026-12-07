# Milestone 38 — Runtime readiness dashboard

The Android Device screen now consumes the Milestone 37
`RuntimeDeviceProfileCollector` and displays a live, locally collected profile:

- Android API level
- Primary ABI
- Available RAM
- Available storage in the app-private data filesystem

The screen refreshes these values on demand. It also explicitly separates device
measurement from model compatibility.

## Why compatibility remains pending

The current model asset catalog verifies imported file integrity and metadata.
It does not yet provide a trusted model-runtime manifest containing minimum API,
supported ABIs, minimum available RAM, required free storage, and a supported
model format/runtime identifier. Without those values, the app must not display
a green compatibility result or infer that a model is runnable from its filename,
extension, file size, or hash.

When a selected model has a validated requirements manifest, the next integration
step is to pass the collected `RuntimeDeviceProfile` and manifest-derived
`RuntimeModelRequirements` to `RuntimeReadinessEvaluator.evaluate`. A positive
preflight result must still be described as preliminary, not as proof that
inference will succeed.

## Privacy

All measurements use Android APIs locally. No network permission, device
identifier, account data, contacts, or location access is introduced. The values
are not persisted or uploaded by this screen.

## Validation still required

- Android CI compile and unit-test workflows.
- Physical OPPO A16 capture to confirm actual API, ABI, RAM, and app-data storage.
- Model-specific manifest validation and inference benchmarks are future work.
