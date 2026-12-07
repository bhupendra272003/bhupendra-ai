# Milestone 41 — Verified model activation gate

This milestone connects imported model assets, manifest validation, live device
metrics, and the LiteRT-LM provider behind one activation service.

## Activation order

1. Re-hash the selected model through `ModelAssetCatalog.verify`.
2. Parse the supplied manifest and require its SHA-256 to match the selected asset.
3. Require `model_format=LITERT_LM` and `runtime_id=litert-lm`.
4. Collect current Android API, ABI, available RAM, and private storage.
5. Evaluate all declared requirements.
6. Construct the LiteRT-LM provider only after every gate passes.

Any failure returns a rejection reason and does not create a native inference engine.

## Trust boundary

The manifest is untrusted local metadata. Hash matching binds it to the selected
file, but does not authenticate a publisher or establish that the model is safe.
This service does not download models, execute arbitrary code, or use a network
fallback.

## Scope

The activation service creates a provider after preflight; it does not initialize
the native engine until the first generation request. A successful activation
therefore means *eligible for an initialization attempt*, not that model loading
or inference has succeeded.

## Validation still required

- Connect a user-facing manifest import/selection flow in the model manager.
- Connect the activated provider to the chat screen and manage it across Android
  lifecycle transitions.
- Test with an actual compatible `.litertlm` model.
- Measure first-load time, generation speed, peak memory, thermal behaviour, and
  sustained stability on the OPPO A16.
