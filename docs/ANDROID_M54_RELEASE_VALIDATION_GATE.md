# M54 — Android release validation gate

Status: checklist prepared; physical-device evidence is intentionally pending.
Target device: OPPO A16. Do not mark this milestone complete from CI or emulator results alone.

## Why this gate exists

The Android code now contains the branded shell, encrypted local history, model import and integrity checks, device-readiness checks, and a LiteRT-LM provider path. Those pieces do not by themselves prove that a genuine model can initialize and generate on the target phone. This checklist separates build evidence from real-device evidence.

## Gate A — repository and CI

- [ ] M53 official BCR GROUP logo PR is reviewed and merged in stack order.
- [ ] Android CI passes production compilation, unit-test compilation, unit tests, and debug APK assembly.
- [ ] Confirm APK artifact exists, record workflow run URL, artifact name, and SHA-256.
- [ ] Confirm launcher icon, adaptive icon mask, app header, and Android 12+ splash use the exact approved `bcr logo.png` source asset; app display name remains VYRON AI.
- [ ] Confirm no Android INTERNET permission, cloud fallback, or model auto-download has been introduced.

## Gate B — OPPO A16 installation and shell

Record Android version/API, ABI, free app-private storage, and available RAM from the app's local diagnostics. Do not record device/account identifiers.

- [ ] Install the exact CI APK and record its SHA-256.
- [ ] Cold launch, background/resume, rotation, and process recreation do not crash.
- [ ] Confirm BCR GROUP launcher/splash/header artwork renders correctly and is not clipped by adaptive icon masking.
- [ ] Open chat, model manager, diagnostics, history, and About screen.
- [ ] Confirm the app remains usable in airplane mode and makes no network request.

## Gate C — real model provenance and compatibility

A candidate is not approved merely because it is small or has a matching hash.

- [ ] Record model publisher/source URL, immutable revision, license, exact filename, byte size, and SHA-256.
- [ ] Verify the selected file is genuinely in the format expected by the pinned LiteRT-LM runtime.
- [ ] Use trusted, reviewed runtime requirements; document how their publisher authenticity is established. A matching SHA-256 alone binds metadata to bytes and does not authenticate the publisher.
- [ ] Import through Android's system document picker; verify the app's computed SHA-256 matches the independently recorded value.
- [ ] Confirm unsupported ABI/API/RAM/storage requirements fail closed with a clear explanation.

## Gate D — native inference on the physical phone

- [ ] Activate the verified model through the app UI.
- [ ] Capture successful native engine initialization evidence.
- [ ] Send a short prompt and confirm a non-empty generated response from the local model.
- [ ] Complete at least three consecutive turns; verify the conversation context is coherent.
- [ ] Repeat after app background/resume and a cold restart.
- [ ] Record elapsed generation time, peak/available RAM observations, storage, device temperature/thermal behavior, and any crash or ANR.
- [ ] Confirm no cloud/network fallback occurred.

If a genuine compatible model is not available, mark this gate BLOCKED; do not substitute dummy bytes or a fake provider and call it inference success.

## Gate E — persistence, privacy, and recovery

- [ ] Confirm conversation history restores after process restart.
- [ ] Confirm per-conversation deletion and delete-all work.
- [ ] Confirm deleting all history also invalidates the local encryption key as designed.
- [ ] Confirm model integrity re-check detects altered model bytes.
- [ ] Confirm failed activation leaves the chat in a safe, understandable inactive state.
- [ ] Confirm copied diagnostics contain only the documented minimal technical fields.

## Evidence record

| Field | Result |
|---|---|
| APK workflow run / artifact | Pending |
| APK SHA-256 | Pending |
| Phone Android version / API | Pending device capture |
| ABI | Pending device capture |
| Model source / immutable revision | Pending approved candidate |
| Model SHA-256 | Pending approved candidate |
| Native initialization | Not verified |
| First generated response | Not verified |
| Three-turn test | Not verified |
| Restart / history test | Pending device test |
| Thermal / latency / memory notes | Pending device test |
| Final decision | BLOCKED until Gates A–E have evidence |

## Release decision rule

A green GitHub Actions run proves only the checks executed in CI. A release-ready Android AI claim requires the exact APK, an approved genuine model, successful native generation on the target phone, and completed persistence/privacy checks. Keep the milestone open while any required evidence is missing.
