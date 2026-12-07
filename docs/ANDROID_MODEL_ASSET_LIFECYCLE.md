# Android model asset lifecycle

**Milestone 26 — design specification**  
**Status: specification only; no model download, import screen, runtime, or model binary is implemented.**

## Purpose

Define a safe, predictable lifecycle for language-model files on Android before adding a runtime or selecting a model for the OPPO A16. The first release should support deliberate local import from a user-selected file. Network download is a separate feature requiring an explicit product and permission review.

## Non-negotiable privacy and platform boundaries

- Standalone Offline mode must not need the Android INTERNET permission.
- Do not add a background downloader, analytics SDK, remote model catalogue, or automatic cloud fallback as part of model management.
- The user must initiate every import, replacement, and deletion.
- Model files and metadata stay in app-private storage. Do not expose them through a public shared directory.
- Use Android's Storage Access Framework (SAF) document picker. Do not request broad storage permissions.
- A selected document URI is an input source, not the permanent model location. Copy the selected content into app-private storage and verify the copy before marking it ready.
- Never execute model files or treat model metadata as instructions.

## Model package contract

Each installed model must have a local metadata record with at least:

| Field | Requirement |
|---|---|
| model_id | App-generated stable identifier; not derived from an untrusted filename |
| display_name | Sanitized display-only label |
| source_name | Original filename retained only as display metadata |
| format | Explicit allowlisted format/runtime family; initially unsupported until implementation |
| size_bytes | Actual copied byte count, not only a claimed value |
| sha256 | SHA-256 of the exact installed model file |
| expected_sha256 | Optional expected digest supplied by a trusted, independently verified source |
| license_id | License identifier or unknown; unknown must block distribution decisions |
| license_url | Source URL for license review, if supplied |
| source_uri_label | Human-readable source label; do not persist a sensitive URI unnecessarily |
| created_at | Installation timestamp |
| runtime_compatibility | Runtime and model architecture requirements, verified before activation |
| status | IMPORTING, VERIFIED, READY, INCOMPATIBLE, CORRUPT, or REMOVING |

A locally computed SHA-256 proves file consistency after import; it does not prove that the model is authentic or safe. Authenticity requires a trusted expected digest or signed manifest obtained through a separately verified channel. Never describe a self-computed hash as a signature.

## Import workflow

1. User opens Settings → Models → Import model and sees supported formats, estimated free-space needs, and a warning that model files can be large.
2. Launch the SAF document picker for a single file. Do not ask for whole-device storage access.
3. Validate the selected content stream and reported size. Reject empty files, unsupported formats, and files above the configured product limit before copying.
4. Check usable internal storage with a safety reserve. Required free space is at least the incoming file size plus temporary-copy overhead and the reserve; do not rely on a stale estimate.
5. Copy to an app-private temporary file using bounded buffered I/O. Track progress and support cancellation.
6. Compute SHA-256 while copying. If a trusted expected digest exists, compare it before installation.
7. Flush and close the temporary file, then atomically rename it into a generated model directory. Never activate a partially copied file.
8. Persist metadata with status VERIFIED. Runtime compatibility checks are a separate step; only a compatible, load-tested model can become READY.
9. Reconcile interrupted imports at next launch: remove stale temporary files and mark incomplete metadata as failed. Do not silently resume from an untrusted partial stream.

## Replacement and deletion

- Replacement is a two-phase operation: import and verify the new model first, then switch the active model pointer. Keep the old model until the new one passes compatibility validation and activation succeeds.
- If activation fails, retain the previous working model and restore its active pointer.
- Deletion requires an explicit confirmation naming the selected model. Do not delete the active model while inference is running.
- Stop/unload inference, release native resources, then delete the model directory and metadata. If deletion fails, report the remaining storage state accurately.
- Provide a separate Delete all models action with a stronger confirmation. It must not delete conversations or app settings unless the user separately chooses that action.

## Storage and low-memory policy

- Keep models in internal app-private storage by default. External/removable storage support is out of scope until runtime random-access and reliability requirements are tested.
- Do not keep a second full copy after a successful import.
- Never unpack arbitrary archives in the first import implementation. If a future format requires a container, use a strict allowlist, path normalization, entry-count and expanded-size limits, and reject traversal, absolute paths, links, and duplicate paths.
- Enforce a configurable model-size ceiling and a free-space reserve. These values must be based on measured device behavior, not guessed from the OPPO A16's advertised storage.
- Do not load a model just to display its details. Model loading is explicit and must report insufficient memory without crashing the app.
- Only one model should be loaded at a time on the initial low-memory target. Release model resources when the user unloads it or the app leaves the inference session, subject to runtime lifecycle requirements.
- Treat Android low-memory callbacks and process death as normal conditions. Persist metadata, not native runtime handles.

## Integrity, compatibility, and licensing gates

A model cannot be marked READY until all gates pass:

1. File size and SHA-256 match the installed metadata.
2. The model format and architecture are supported by the selected pinned runtime version.
3. The model's declared license and source have been reviewed for the intended use and redistribution.
4. A trusted expected digest or signed manifest is checked when available; absence must be visible in model details.
5. The target device has sufficient measured storage and memory headroom.
6. A physical-device load and inference test succeeds without unacceptable thermal, battery, or stability behavior.
7. A full airplane-mode conversation succeeds after installation.

Do not bundle model binaries in Git, APK, or AAB during this milestone. Model licensing and size may make redistribution inappropriate.

## User-facing states

- Not installed: no compatible model is available.
- Importing: copy and verification are in progress; cancellation is available.
- Verifying: integrity and metadata checks are running.
- Ready: installed and compatible; this label does not by itself claim acceptable performance.
- Incompatible: file is intact but runtime/architecture is unsupported.
- Corrupt: integrity check failed; never load it.
- Insufficient storage: show required and available bytes where Android reports them.
- Insufficient memory: model could not be safely loaded; keep the app usable and do not retry in a loop.

## Test plan for implementation

- Import a valid small fixture through SAF and verify byte-for-byte SHA-256.
- Reject empty, truncated, oversized, wrong-format, and digest-mismatched inputs.
- Cancel during copy and verify temporary files are cleaned up.
- Simulate process death during import and reconcile on next launch.
- Verify atomic activation and rollback when replacement activation fails.
- Verify deletion while idle, and safe refusal while inference is active.
- Verify no broad storage permission and no INTERNET permission in the standalone build.
- Verify airplane-mode operation after a model is installed.
- Measure peak memory, cold-load time, first-token latency, sustained throughput, battery, and thermal behavior on the physical target.

## Explicitly deferred

- Model catalogue and automatic downloads.
- Cloud-hosted model discovery or telemetry.
- External SD-card model storage.
- Multiple simultaneously loaded models.
- Model conversion, quantization, or archive extraction on the phone.
- Runtime-specific loading code and model selection for the OPPO A16.

The user has confirmed Android 12 on the physical OPPO A16. Exact ColorOS build, CPU ABI, free internal storage, and memory behavior remain to be measured before choosing model limits or a runtime.
