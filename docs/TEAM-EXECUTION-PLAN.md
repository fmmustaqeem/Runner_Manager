# FM Runner Manager — Final-Stage Team Execution Plan

Status: execution plan; implementation gates remain evidence-based.
Target device: ZTE Z2352N, Android 13 / API 33, arm64-v8a, Unisoc T820.
Product goal: an FM-owned, secure, updateable Android ARM64 GitHub Actions self-hosted runner, subject to compatibility validation.


## Compatibility and trust boundary (mandatory gate)

- GitHub's documented self-hosted runner host OS list includes Linux distributions, Windows, and macOS; Android is not listed as a supported host OS. ARM64 is a supported processor architecture for supported host platforms, but that alone does not certify Android compatibility.
- Therefore the ZTE target is an experimental Android-hosted Linux/PRoot environment. Do not advertise it as supported or enable registration until the exact upstream runner binary, glibc/runtime dependencies, process model, filesystem semantics, signals, and device lifecycle have passed on-device tests.
- The initial acceptance workflow must run only from a private, owner-controlled test repository. Do not attach this phone to public repositories that accept untrusted fork pull requests or other untrusted workflow code.
- No privileged secrets, production deployment credentials, or broad account access may be exposed to jobs on this phone. Use a dedicated test account/repository and least privilege.

## Team model

This repository is currently a personal-account fork, not an organization-managed repository with GitHub Teams. The work is therefore divided into virtual engineering workstreams, tracked in this file and enforced through pull-request CI. Do not represent these workstreams as real GitHub organization teams or claim independent human contributors are assigned.

| Workstream | Ownership | Deliverables |
|---|---|---|
| T1 Runtime & Supply Chain | Runtime engineering | ARM64 runtime decision, pinned source/version, signed manifest, integrity verification, installer, rollback |
| T2 Android Platform | Android engineering | foreground service, lifecycle, notification, restart/backoff, safe Stop, persistent state |
| T3 GitHub Identity | Identity/security engineering | supported auth flow, Keystore-backed vault, per-account isolation, short-lived registration tokens |
| T4 Runner Engine | Execution engineering | compatibility proof, runner registration/removal, listener, workspace isolation, job lifecycle and cancellation |
| T5 Device Reliability | Reliability engineering | battery/thermal/storage/network admission gates, low-resource mode, recovery and diagnostics |
| T6 QA & Security | Verification engineering | JVM/instrumentation tests, secret redaction, tamper tests, threat checks, device acceptance |
| T7 Release & Docs | Release engineering | signed APK, monotonic versioning, upgrade/rollback verification, README and release notes |

## Execution rules

1. Work only in feature branches. No direct implementation pushes to main.
2. Every workstream must submit a pull request with scope, tests, risks, and evidence.
3. CI must pass before review. A green build is not proof of device runtime compatibility.
4. Never merge PR #2 automatically. Review its code, licensing/provenance, tests, and compatibility gates separately.
5. Do not use or copy DroidRunner credentials, registration tokens, or private runtime data. DroidRunner is a compatibility reference only.
6. Never commit keystores, passwords, OAuth tokens, runner tokens, signing material, or device/customer data.
7. Runtime downloads must be pinned and hash/signature verified. Unknown or unverifiable runtime artifacts fail closed.
8. No automatic package installation, runner registration, repository selection, workflow dispatch, or deployment without an explicit user-approved action.
9. Keep the initial execution limit to one job at a time on the phone. Enforce power, thermal, storage, and network gates in the runtime, not only in UI preferences.
10. A signed APK release is not a production runner. Production acceptance requires a successful harmless end-to-end workflow on the target phone.

## Ordered milestones and acceptance gates

### M0 — Preserve and reconcile foundation
- [ ] Review draft PR #2; do not merge until all code and licensing checks pass.
- [ ] Confirm current app identity, release signing fingerprint, version code, and clean-install/update behaviour.
- [ ] Add/verify Gradle Wrapper and reproducible clean-checkout build.
- [ ] Keep user data and signing-key recovery instructions documented without storing secrets in Git.

Exit: clean CI build; signing identity and version policy documented; no unresolved critical review findings.

### M1 — Runtime provenance and installation
- [ ] Resolve the unsupported-host-OS gap: prove the official ARM64 Linux runner works inside the selected Android/PRoot environment, or stop and choose a supported host platform.
- [ ] Record upstream source, exact version, architecture, licence, checksum, and update policy.
- [ ] Implement signed runtime manifest verification with a provisioned FM public trust key.
- [ ] Implement staged download, free-space check, extraction, post-install verification, atomic activation, and rollback.
- [ ] Reject compressed/unreadable APK asset streams and test installer file-descriptor handling.
- [ ] Add tests for tampering, truncation, wrong architecture, low storage, interrupted install, and rollback.

Exit: verified runtime installed persistently in app-private storage; tamper and interrupted-install tests pass; no execution before integrity verification.

### M2 — Android runtime supervisor
- [ ] Implement foreground service with visible notification and Android 13 permission handling.
- [ ] Implement explicit Start/Stop state machine, single-instance lock, heartbeat, restart/backoff, and crash recovery.
- [ ] Add safe shutdown and prevent duplicate listeners.
- [ ] Persist non-secret runtime state and expose truthful status in UI.

Exit: repeated start/stop/reboot/network-loss tests pass on the target device; no false Online state.

### M3 — GitHub identity and registration
- [ ] Select a supported authorization design and minimum permission set.
- [ ] Store refresh/access credentials only with Android Keystore-backed encryption.
- [ ] Isolate each account, repository, runner registration, configuration, and workspace.
- [ ] Obtain short-lived registration tokens only when the owner explicitly confirms registration.
- [ ] Implement registration removal and recovery without logging tokens.

Exit: account-isolation, expired-auth, denied-permission, disconnect, and token-redaction tests pass.

### M4 — Job execution
- [ ] Prove runner compatibility in the exact Android/PRoot environment before enabling registration.
- [ ] Implement runner listener and job state reporting.
- [ ] Use per-repository/account workspaces with restrictive permissions and cleanup safeguards.
- [ ] Implement cancellation, timeout, log redaction, and one-job-at-a-time scheduling.
- [ ] Run a harmless sample workflow in a dedicated private, owner-controlled test repository; reject untrusted fork PR workflows.

Exit: GitHub reports the phone runner online/listening and one harmless workflow completes successfully with logs and result verified.

### M5 — Device policy and resilience
- [ ] Enforce minimum battery and charging policy at job admission.
- [ ] Enforce thermal, free-storage, memory, network, and Android background-execution checks.
- [ ] Re-check policy during execution and cancel safely when required.
- [ ] Add crash recovery, stale-state detection, diagnostic export, and rollback tests.

Exit: policy tests prove unsafe conditions deny new jobs and produce accurate audit metadata.

### M6 — Release and final acceptance
- [ ] Build release APK with the preserved FM release signing key; never fall back to debug signing.
- [ ] Verify package ID, version monotonicity, APK signature, runtime manifest signature, and artifact hashes.
- [ ] Verify same-key in-place update and data preservation; verify rollback path.
- [ ] Run target-device smoke and end-to-end tests.
- [ ] Update README with PASS / FAIL / BLOCKED / NOT TESTED evidence and exact workflow links.

Exit: all security-critical gates pass and a harmless GitHub Actions job completes on ZTE Z2352N. Until then, label the app as a development manager/scaffold, not a working runner.

## Automation policy

- Pull requests and pushes to main run the lightweight Android/JVM CI workflow.
- CI builds a debug APK only; it never signs or publishes a release.
- Release signing remains a separate manually approved workflow.
- No scheduled polling, automatic runner registration, automatic workflow dispatch, or automatic deployment is enabled.
- If a check fails, fix the branch and rerun CI; do not bypass a failing gate.
- GitHub Actions minutes and storage must be monitored; prefer public-repository standard runners and short artifact retention.

## Current verified baseline (2026-12-09)

- Device diagnostics: ZTE Z2352N, Android 13/API 33, arm64-v8a; 87.81 GiB free storage and 2.74 GiB available RAM reported by the app.
- Battery was reported at 4% and not charging; device testing must wait until adequately charged.
- GitHub connection and runner registration are not configured in the installed app.
- Repository/job adapter is not implemented in the production app path.
- FM Commerce PHP Lint status is UNVERIFIED.
- A signed release APK build was verified separately, but this does not prove runtime installation or job execution.
- The repository currently has Issues disabled and is a personal-account fork. Until repository settings or ownership change, this plan is the canonical task board; do not claim GitHub Issues or organization Teams were created.
