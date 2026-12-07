# Android M51 — LiteRT-LM model candidate research

**Status:** Research only. No model is approved or bundled.  
**Target device:** OPPO A16 (reported 4 GB RAM; actual device report still pending).  
**Current app runtime:** LiteRT-LM Android 0.18.0.  
**Current import policy:** 512 MiB maximum model file; retain at least 1 GiB free storage.

## Finding

The M49 audit missed a smaller published candidate: `litert-community/SmolVLM2-500M`. It is a 500M-parameter vision-language model with a text path and a single-image question-answering path. The model repository declares Apache-2.0.

The candidate is small enough for the existing file-size policy, but the current repository revision is not compatible with the app's currently pinned runtime. This is a candidate for a controlled compatibility experiment, not a recommendation to download it onto the OPPO A16 yet.

## Exact current repository revision

- Repository: https://huggingface.co/litert-community/SmolVLM2-500M
- Immutable revision: `307bf6d1018edd2c2d0903b92628151bdb5cc2b7`
- File: `SmolVLM2-500M.litertlm`
- Exact size: 363,085,824 bytes (about 346.4 MiB; below 512 MiB)
- SHA-256: `7b432bbc0a5c54ba15ecb2f039a7711c1cfb1fe38badec01397a076b5043f74e`
- Manifest-declared minimum runtime: LiteRT-LM 0.19.0
- Manifest backends: CPU and GPU; default backend CPU
- Context length: 2,048
- Manifest declares image capability; it is primarily documented for single-image visual question answering.

The current app uses LiteRT-LM 0.18.0, so the current model revision must be treated as incompatible until the dependency is deliberately upgraded and the Android implementation is rebuilt and tested. Do not bypass the manifest's minimum runtime requirement.

## Historical revision — not approved for normal chat

The repository history contains an earlier immutable revision:

- Revision: `53203d98aaa42cfe7dc088a5ca7e28b02d5bee93`
- File size: 360,822,960 bytes (about 344.1 MiB)
- SHA-256: `b808b328d845a600a33c5295f93d9217487317bd334dbc91b2a8d50e26e60ad0`
- The historical manifest contains embedded model sections rather than the newer external-weight sections.
- The model card records an Android GPU generation gate on a Samsung Galaxy S26 with a LiteRT-LM v0.16.0 build. This is not OPPO A16 evidence.
- The historical card also documents a multi-turn stop-token/zero-embedding issue in LiteRT-LM 0.16.0–0.18.1. A one-question-per-conversation workaround is described, but that is not acceptable evidence for VYRON's normal multi-turn chat experience.

This historical revision is therefore not approved as a production chat model. Do not silently pin it just to avoid a runtime upgrade.

## Device memory evidence and limits

The current revision's published Galaxy S26 CPU measurement reports about 900 MB process peak memory; the GPU measurement reports about 431 MB process peak memory while separately noting additional GPU-driver allocation. These are measurements on a flagship Galaxy S26, not the OPPO A16.

The OPPO A16's actual Android API, ABI, currently available RAM, app-data free storage, and low-RAM flag must be collected from the handset. A 4 GB advertised RAM configuration is not enough to infer available memory or model fit.

## Decision

**Candidate status: HOLD — runtime mismatch and target-device validation outstanding.**

Do not:
- bundle or automatically download the model;
- raise the 512 MiB import limit;
- change the 1 GiB free-storage reserve;
- claim OPPO A16 compatibility based on Galaxy S26 results;
- switch the production runtime without a separate compatibility review.

## Required next gates

1. Collect the M50 device-readiness report from the actual OPPO A16.
2. Review whether upgrading the Android runtime from 0.18.0 to 0.19.0 is safe for the current Kotlin provider and Gradle setup.
3. If the upgrade is accepted, add/adjust runtime compatibility tests and rebuild the APK.
4. Verify the exact immutable model revision, license, file size, and SHA-256 again before any import.
5. Run the real-model instrumentation test on the OPPO A16 and require a non-empty generated response.
6. Record cold-start time, generation latency, peak memory, thermal behaviour, repeated-turn correctness, and crash-free lifecycle behaviour.
7. Approve the model only after those checks pass. Otherwise reject it and continue searching.

## Source evidence

- Current model card and runtime/version notes: https://huggingface.co/litert-community/SmolVLM2-500M/blob/main/README.md
- Current exact model manifest: https://huggingface.co/litert-community/SmolVLM2-500M/blob/307bf6d1018edd2c2d0903b92628151bdb5cc2b7/litertlm_manifest.json
- Current exact model file: https://huggingface.co/litert-community/SmolVLM2-500M/blob/307bf6d1018edd2c2d0903b92628151bdb5cc2b7/SmolVLM2-500M.litertlm
- Historical revision and documented runtime issue: https://huggingface.co/litert-community/SmolVLM2-500M/blob/53203d98aaa42cfe7dc088a5ca7e28b02d5bee93/README.md
- Historical exact manifest: https://huggingface.co/litert-community/SmolVLM2-500M/blob/53203d98aaa42cfe7dc088a5ca7e28b02d5bee93/litertlm_manifest.json

Research performed 2026-12-07. Re-check source manifests before any model download or runtime change because model repositories can be updated.
