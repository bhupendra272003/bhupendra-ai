# M46 — Project audit and chat/runtime hardening

Audit date: 2026-12-07
Repository: `bhupendra272003/bhupendra-ai`
Audit branch base: M45 commit `f4dfd87250ef9b8c67594d000ec71a450503ca9d`

## Scope inspected

- Android app manifest, Gradle configuration, CI workflow, chat UI/lifecycle, encrypted conversation storage, model import/catalog, runtime manifest parser, device readiness gate, LiteRT-LM adapter, and the associated unit-test tree.
- Repository tree includes separate Python API, desktop, integration, voice, and provider packages. These are separate from the Android app's current inference path; this pass did not certify every Python module or external provider integration.

## M45 CI failure and correction

Run #71 compiled Android production Kotlin successfully and failed only at `compileDebugUnitTestKotlin`: a second deprecated `createTempDir()` remained at line 27 of `LiteRtLmInferenceProviderTest.kt`. The first text replacement had changed only the first occurrence. M45 commit `f4dfd87250ef9b8c67594d000ec71a450503ca9d` replaces all remaining occurrences in that file. Run #72 is the validation run for that correction.

## Findings

### Fixed in M46
- Removed a duplicate consecutive `catch (CancellationException)` branch in `MainActivity.kt`. It was redundant and obscured the actual exception-handling path.

### Confirmed safeguards
- Android manifest declares no `INTERNET` permission and no cleartext-traffic allowance. The current Android chat inference interface explicitly prohibits silent network fallback.
- Conversation payloads use AES-GCM with a 256-bit Android Keystore key, authenticated conversation identifiers, bounded decoding, and app-private files.
- Model import writes into app-private storage, calculates SHA-256 while copying, uses a staging directory, enforces size/free-space limits, and validates canonical model paths before activation.
- Activation re-checks the imported bytes, manifest/model hash binding, LiteRT-LM runtime ID, and device requirements before constructing the local provider.
- The manifest documentation correctly states that a matching hash binds metadata to bytes but does not authenticate the publisher.

### Remaining risks / blockers (not yet fixed)
1. **No real model has been loaded or run.** Existing activation tests use tiny dummy bytes and fake device metrics. They test the gate, not native LiteRT-LM initialization or token generation.
2. **Manifest provenance is not authenticated.** A user-supplied manifest with a matching model hash can set the resource requirements. The hash detects mismatch, not a malicious or inaccurate manifest. A trusted publisher signature or curated signed model catalog is still needed before treating requirements as authoritative.
3. **Model import cap is 512 MiB with a 1 GiB reserve.** This may reject otherwise suitable models larger than 512 MiB; raising it without checking device storage and RAM would be unsafe.
4. **Conversation store is bounded.** A conversation is limited to 100 messages, 10,000 characters per message, and 1 MiB encoded plaintext. Larger histories can fail to save; UI should eventually surface truncation/limit behavior clearly.
5. **Runtime resource failures are generic.** Native initialization/generation exceptions map to `RuntimeFailure` without diagnostics. This avoids leaking internal details into chat, but a local diagnostics log would make device troubleshooting possible.
6. **No physical OPPO A16 validation.** Emulator/CI compilation cannot establish actual memory headroom, native ABI compatibility, thermals, or generation speed on the target phone.
7. **CI maintenance warnings are non-blocking.** Current workflow uses older GitHub Actions major versions and Gradle 8.9; CI reported deprecation warnings, not the cause of run #71 failure. Upgrade after a green build in a separate maintenance change.
8. **Python/desktop subsystem is separate.** The repository also contains API, desktop, and provider integrations. Their network/provider behavior is not part of Android's current no-network inference route and needs its own security and test audit before any claim that the entire repository is offline-only.

## Validation boundary

- Run #71: failed at test-source compilation due to the single remaining deprecated temp-directory helper; Android production source compiled.
- Run #72: pending at the time this audit was written; it must pass unit tests and the APK assembly/upload steps before an APK artifact can be claimed.
- No release APK, real-model inference, publisher authenticity, or physical-device result is claimed by this audit.

## Next gates

1. Get M45 run #72 green, including debug APK artifact upload.
2. Add a documented, genuine LiteRT-LM sample model and trusted source/signature metadata; do not invent manifest limits.
3. Add a native integration test that initializes the pinned runtime and generates a short response from that real model.
4. Install and measure on the OPPO A16 before finalizing model-size/RAM requirements.
5. Add local diagnostic error codes and explicit UI handling for model/resource/storage limits.
