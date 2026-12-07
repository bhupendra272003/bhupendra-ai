# Android M49 — Model Candidate Audit

**Status:** Research gate only. No model is approved for OPPO A16 yet.  
**Audit date:** 2026-12-07  
**Runtime target:** LiteRT-LM Android 0.18.0, CPU-first  
**Current in-app import policy:** maximum model file size 512 MiB; retain at least 1 GiB free storage.

## Decision

Do not bundle or preselect a model in this milestone. The candidates reviewed below do not yet satisfy the app's complete device, size, and native-inference evidence requirements.

## Candidate review

### litert-community/Qwen2-0.5B-Instruct

- Repository: https://huggingface.co/litert-community/Qwen2-0.5B-Instruct
- License shown by the model repository: Apache-2.0.
- A concrete `.litertlm` file is available: `Qwen2_0.5B_Instruct.litertlm`.
- Hugging Face file page reports 647 MB and SHA-256 `0f01cc004b8eb62b92ba6be85ed05a248ba0d2f78af94c4949b313eccfb4c157`.
- File size exceeds the current 512 MiB import limit. Reject for current app policy; do not silently raise the limit.
- File page currently shows a commit short ID `0e209e1`; resolve and record the full immutable commit SHA before any future use.
- Source evidence: https://huggingface.co/litert-community/Qwen2-0.5B-Instruct/blob/main/Qwen2_0.5B_Instruct.litertlm

### litert-community/Qwen2.5-0.5B-Instruct

- Repository: https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct
- License shown by the model repository: Apache-2.0.
- The model card reports a dynamic-int8 model size of 521 MB and peak RSS of 1,363 MB on a Samsung S24 Ultra benchmark.
- The model card explicitly states that this repository has no `.litertlm` file for LiteRT-LM.
- Reject as a directly importable candidate: no matching LiteRT-LM asset is published in this repository. The benchmark device is not OPPO A16, so its performance/memory figures must not be represented as OPPO results.
- Source evidence: https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct

## Required approval gate for a future model

Before selecting a model, record all of the following in a reviewed manifest and test report:

1. Exact repository and full immutable revision commit SHA.
2. Exact `.litertlm` filename and byte size; must fit the current import limit unless a separately reviewed storage-policy change is made.
3. SHA-256 calculated from the downloaded file and independently verified at import and instrumentation time.
4. License text and any use/redistribution restrictions.
5. Runtime compatibility with the pinned LiteRT-LM Android 0.18.0 dependency and CPU backend.
6. Model-specific memory/context requirements and conservative free-storage requirements.
7. A real-device instrumentation run that initializes the native runtime and generates a non-empty response.
8. Device evidence captured from the target OPPO A16: Android API, ABI, available RAM, free app-private storage, model hash, elapsed generation time, and runtime result.

A matching SHA-256 binds the manifest to file bytes; it does not authenticate the publisher or prove license provenance. A repository's community membership is not a cryptographic signature.

## OPPO A16 validation boundary

No compatibility claim is made in this document. The actual phone's ABI, available memory, Android API level, and storage must be collected from the app/device before approving a model. CI compilation of instrumentation tests is not a native inference test.

## Next action

Find a smaller, genuinely published `.litertlm` chat model whose license, immutable revision, byte size, runtime compatibility, and memory needs can all be verified. Keep the current 512 MiB import cap and CPU-first offline design until evidence supports a change.
