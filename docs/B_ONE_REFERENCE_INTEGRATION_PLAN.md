# B-ONE Hybrid Intelligence Integration Plan

Status: Phase 1 repository reconnaissance complete; implementation gates remain open.
Target branch: `feature/b-one-hybrid-intelligence-foundation`
Primary product: VYRON AI / B-ONE in this repository. This plan does not authorize replacing existing application code or changing VyronOS.

## 1. Preservation baseline

The current README and inspected documentation describe these existing capabilities:

- Python 3.12 FastAPI service, local Ollama as the default inference provider, and optional OpenAI Responses API requests requiring explicit per-request consent.
- SQLite conversation persistence with FTS5 retrieval. Recent conversation context is attached to local Ollama requests only; cloud requests receive only the current message.
- Supervised workflows with validated plans, dependency tracking, explicit workflow approval, and one approved local-Ollama step per execution request.
- A small allowlisted tool catalog. Each tool call requires approval; workspace file operations are bounded and audited. No shell, arbitrary Python, unrestricted filesystem, or network tool is exposed to agents.
- Optional PySide6 desktop client, local file-based voice transcription/speech, local vision, diagnostics, and a single-action supervised computer-control foundation.
- Android development is represented by numerous feature branches and recent commits for encrypted chat history, model management, device diagnostics, branding, runtime readiness, and release validation. Android build/test status still requires a dedicated branch/workflow audit.

The latest inspected push runs for the current main head (commit `3f1f6395577374c22d958c1e9042888b0aa5db43`) completed successfully:
- `tests`: pytest and Ruff checks passed.
- `windows-desktop`: portable desktop and installer packaging steps passed.

This is a CI snapshot for that commit, not a claim that every platform or future change is validated.

## 2. Reference projects and reuse policy

### Ultron — `AbuZar-Ansarii/Ultron`

Use as a design reference for desktop workspace orchestration, desktop presence/context, voice interaction, and defensive workstation monitoring. The upstream README describes a broad workstation action surface and an MIT license.

Do not transplant unrestricted terminal, arbitrary process, biometric surveillance, webcam monitoring, destructive file, or autonomous self-evolution actions. Any desktop action adopted by B-ONE must be capability-scoped, visible, individually approved, logged, cancellable, and disabled by default until tested.

### OpenJarvis — `open-jarvis/OpenJarvis`

Use its documented modular concepts as architectural references: pluggable inference engines, agent interfaces, memory backends, traces/telemetry, and routing/learning policies. Its repository license is Apache-2.0; preserve required notices and attribution if any source is ever reused.

Do not import the framework wholesale before a dependency, Python-version, mobile-runtime, resource, and license compatibility review. Prefer small adapters that preserve VYRON's current provider, memory, API, and approval contracts.

## 3. Target architecture

Keep one product with platform-specific clients:

1. **Core API and policy layer** — retain FastAPI, Pydantic validation, loopback-first networking, provider consent, and audit policy.
2. **Inference adapter layer** — keep Ollama and explicit-consent cloud support; introduce typed engine interfaces only where they reduce coupling.
3. **Agent orchestration** — retain validated plans and one-step-at-a-time approvals. Add specialist agents behind the existing workflow boundary; agents must not receive implicit shell, filesystem, browser, or desktop access.
4. **Memory** — retain SQLite/FTS5 as the stable baseline. Evaluate optional local embeddings/hybrid retrieval behind a replaceable interface; no cloud memory sync by default.
5. **Desktop companion** — build on the existing PySide6 client and supervised computer-control flow. Add opt-in workspace modes and read-only system/security status before any write-capable automation.
6. **Android companion** — preserve the current Kotlin application, encrypted local chat history, model-asset integrity checks, device-readiness gates, and BCR branding. Android remains a lightweight client; heavy desktop orchestration and large models are not assumed to run on a 4 GB phone.
7. **Observability and security** — local traces, bounded logs, explicit permission prompts, emergency stop, and regression tests.

## 4. Phased implementation and acceptance gates

### Phase 0 — Complete source audit (next gate)

- Inspect Python source, test inventory, API schemas, dependency graph, desktop lifecycle, Android Gradle modules, Android CI, and branch relationships.
- Record baseline test/build commands and identify any uncommitted or branch-only work before changing code.
- Acceptance: source-level architecture map, test matrix, and risk register are committed.

### Phase 1 — Compatibility contracts

- Define typed interfaces for engines, agents, memory retrieval, tool permissions, and event/trace records.
- Add contract tests around existing Ollama, cloud-consent, FTS5, workflow, and tool-approval behavior.
- Acceptance: no existing endpoint or client flow regresses; all existing tests pass.

### Phase 2 — Local intelligence improvements

- Add optional model discovery/health and policy-based routing while preserving local-first behavior and no automatic cloud fallback.
- Evaluate retrieval improvements as optional backends; FTS5 remains available and is the fallback.
- Acceptance: offline tests pass; no chat history is attached to cloud requests; low-resource devices remain supported.

### Phase 3 — Safer specialist agents

- Add specialist roles through the existing supervised workflow API.
- Keep plans bounded, dependencies acyclic, step execution explicit, and every external capability separately permissioned.
- Acceptance: approval, denial, retry, cancellation, audit, and dependency tests pass. Cancellation must be rejected during an active specialist step and must prevent later execution.

### Phase 4 — Desktop workspace intelligence

- Add user-invoked workspace profiles and read-only system/security summaries.
- Any later click/type/file/process action must use a separate explicit confirmation and audit event.
- Acceptance: emergency stop, cancellation, action bounds, and OS-specific tests pass.

### Phase 5 — Android + desktop continuity

- Add authenticated, opt-in synchronization of approved metadata only; keep secrets and conversation content local unless the user explicitly chooses otherwise.
- Preserve encrypted Android storage and one-time client credential/revocation protections.
- Acceptance: Android unit/instrumentation/build checks and desktop API contract tests pass.

### Phase 6 — Release hardening

- Run Python tests/Ruff, Android build and tests, desktop packaging, dependency/license review, secret scan, and documented manual checks.
- Acceptance: all required CI workflows green; no known critical security issue; release notes describe limitations honestly.

## 5. Non-negotiable safety and privacy rules

- No always-on microphone, camera, screen, or activity monitoring without a clear user-controlled opt-in and visible status.
- No autonomous shell/PowerShell/Bash execution or unrestricted computer control.
- No destructive action, message sending, purchase, credential access, or external transmission without exact-action confirmation.
- No automatic cloud fallback and no automatic cloud memory synchronization.
- Keep API loopback-only by default; remote pairing must use authenticated, revocable clients and explicit opt-in.
- Do not store API keys, tokens, private data, model weights, local databases, or logs in Git.
- Do not modify VyronOS, its branches, boot configuration, or deployment as part of this work.

## 6. Current limitations of this reconnaissance

This first pass inspected the primary README, Python project configuration, selected security/provider/memory/voice/desktop documentation, recent commits, branch names, and the latest main-head CI jobs. It did not yet inspect every Python source file, Android module, all branch diffs, or upstream implementation files. No runtime code has been copied or changed in this phase.
