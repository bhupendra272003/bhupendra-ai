# Android mobile application architecture

**Status: Phase 2 shell implemented and CI-built.** PR #21 is merged. A debug APK artifact was produced by GitHub Actions; physical OPPO A16 installation and compatibility testing are still pending. The current app is a UI shell with placeholder replies, not an AI assistant.

This document defines the first mobile workstream for VYRON AI. It deliberately separates a true offline Android assistant from an optional companion connection to a laptop. The Android app must not depend on the laptop or internet for its core offline chat mode.

## Product goals

1. Provide a native Android application, distributed first as a directly installable APK for testing and later as a signed AAB for Google Play.
2. Keep local chat, conversation history, and model inference on the phone when Standalone Offline mode is selected.
3. Offer an optional Laptop Companion mode for using the more capable VYRON service running on a Windows or Linux computer.
4. Make network access, cloud use, model downloads, and device pairing explicit user choices.
5. Preserve the existing local-first, approval-gated behavior. A mobile client must not silently gain shell, unrestricted file, or computer-control capabilities.

## Two operating modes

### A. Standalone Offline

- Android hosts the chat interface, local conversation store, and on-device inference runtime.
- The user explicitly downloads/imports a compatible model while online or transfers it to the phone.
- Once the model and required runtime files are present, ordinary chat must work in airplane mode.
- Local history remains on the phone. It is not automatically uploaded or synchronized.
- Cloud providers are unavailable unless the user deliberately switches modes and grants per-request consent.
- Image and voice features are optional and must clearly show whether their models are installed locally.

### B. Laptop Companion

- The phone is a native client for a VYRON instance running on the user's Windows or Linux laptop.
- Pairing is explicit and revocable. The first implementation should support pairing on the same trusted local network.
- The laptop remains the inference and data host; phone requests are sent to the laptop only after pairing and while the companion connection is enabled.
- The phone must clearly indicate that it is connected to the laptop and whether the selected provider is local Ollama or cloud.
- The app must not expose the laptop API to a LAN by simply changing its bind address. A dedicated authenticated mobile transport and threat model are required first.
- No internet relay, public tunnel, or automatic port forwarding is part of the initial design.

## Recommended Android technology direction

- Native Android application using Kotlin and Jetpack Compose.
- A repository/use-case architecture so UI, local inference, laptop transport, and persistence remain separate.
- Android Keystore-backed secrets for paired-device credentials.
- A local database for conversations and settings, with encryption at rest evaluated before storing sensitive content.
- A replaceable inference interface. The exact on-device runtime and model format remain an implementation decision until target phone RAM, Android version, CPU/GPU/NPU support, and storage are known.
- Background model downloads must be user initiated, resumable, storage-aware, and accompanied by model source, size, checksum, and license information.
- APK for sideload testing; signed AAB for Play Store distribution.

## Mobile security requirements

- Never ship a shared administrator token or hard-coded API credential in the APK.
- Pairing must use a short-lived, one-time approval flow and issue a unique credential per phone.
- Store only a verifier/hash of device credentials on the laptop; allow per-device revocation.
- Authenticate every companion request. Reject unpaired clients by default.
- Use authenticated encrypted transport; do not treat a private Wi-Fi network as authentication.
- Keep the laptop API loopback-only until the dedicated mobile transport has been implemented and reviewed.
- Do not reuse the existing integration bridge's administrator token as a mobile chat credential. The current bridge is disabled by default and intentionally exposes only a limited read-only capability surface.
- Keep cloud consent explicit for each cloud request. Never attach local conversation history to cloud requests automatically.
- Do not log message bodies, tokens, model prompts, or private file contents.
- Mobile tools must use the existing allowlist and require a fresh user confirmation for each consequential action.

## Mobile feature phases

### Phase 1 — Architecture and compatibility discovery
- [x] Define standalone offline and optional laptop companion modes.
- [x] Define data ownership, privacy, security boundaries, and pairing requirements.
- [x] Record OPPO A16 as the first target (4 GB RAM; verify exact Android version on device).
- [ ] Confirm the phone's installed Android version and available storage.
- [ ] Select an inference runtime and small-model compatibility matrix only after device details and benchmark criteria are confirmed.
- No LAN exposure.

### Phase 2 — Native app shell
- [x] Kotlin/Compose launcher and local chat shell.
- [x] Explicit placeholder messaging so users are not misled about AI inference.
- [x] No INTERNET permission, network client, model runtime, cloud provider, or laptop pairing.
- [x] GitHub Actions debug APK build and artifact upload.
- [ ] Install and smoke-test on the physical OPPO A16; record Android version, startup, layout, and basic interaction.
- Repository interfaces and production inference remain future work.

### Phase 3 — On-device inference
- Integrate the selected local inference runtime behind a provider interface.
- Add explicit model import/download, integrity verification, storage checks, cancellation, and model removal.
- Test airplane-mode chat on supported physical devices and monitor memory, battery, and thermal behavior.

### Phase 4 — Local history and privacy controls
- Add conversation persistence, search, export, deletion, and clear-data controls.
- Verify that local mode makes no network requests during ordinary chat.
- Add tests for app restart, process death, and offline persistence.

### Phase 5 — Secure Laptop Companion
- Implement one-time pairing, per-device credentials, revocation, authenticated encrypted transport, and minimal mobile-specific endpoints.
- Add connection status and explicit laptop selection in the app.
- Test rejection of unpaired, revoked, malformed, and replayed requests.
- Preserve loopback-only defaults for desktop use.

### Phase 6 — Release readiness
- Test on physical Android devices across the supported compatibility matrix.
- Validate airplane mode, interrupted model downloads, low storage, app upgrades, backup/restore behavior, and credential revocation.
- Produce a signed APK for controlled testing and an AAB only after release checks pass.

## Acceptance criteria for a genuine offline claim

The app may advertise Standalone Offline only when all of the following pass on a physical supported phone:

1. The model and runtime are installed before disconnecting.
2. The phone is placed in airplane mode with Wi-Fi and mobile data disabled.
3. The user can launch the app, start a new conversation, receive a locally generated answer, and reopen prior local history.
4. No DNS, HTTP, telemetry, or cloud requests are required for that workflow.
5. The UI clearly reports missing-model and insufficient-resource conditions rather than silently falling back to cloud.
6. Tests confirm no message content leaves the device in Standalone Offline mode.

## Known current repository boundaries

- The current VYRON backend is a Python/FastAPI service with local Ollama as its default provider.
- The existing Windows desktop UI is PySide6; it is not an Android application and cannot be installed as an Android app.
- The Windows installer and portable build do not bundle Ollama or its model files.
- The current API defaults to loopback and its existing integration bridge is disabled by default and intentionally limited.
- The Android source module and a CI-built debug APK artifact now exist.
- The APK is a development UI shell only. No model runtime, inference, persistent chat history, AAB, or mobile pairing implementation exists yet.

## Inputs needed before selecting a phone model

The on-device model must be chosen against the actual target phone. Record:
- Exact phone make and model.
- RAM and free internal storage.
- Android version.
- Whether the first test target is this phone only or a wider range of devices.

Do not promise a model size, response speed, or supported-device list until these details and physical-device tests are available.
