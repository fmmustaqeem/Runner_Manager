# FM Android ARM64 runtime plan

Status: engineering specification; no runtime archive is bundled, downloaded, installed, or executed by this document.

## 1. Evidence and compatibility boundary

- The official GitHub Actions runner publishes a Linux ARM64 archive and documents its SHA-256 checksum in the runner release notes.
- GitHub lists ARM64 as a supported self-hosted runner architecture on Linux. That does **not** certify Android, Bionic, or PRoot as a supported host platform.
- FM's reference device is Android 13/API 33, ARM64 (Unisoc T820). DroidRunner has demonstrated a PRoot-based Linux ARM64 runner can connect and complete a debug-build workflow on this device. That is a useful compatibility observation, not proof that a new FM runtime will behave identically.
- The FM app must therefore treat Android/PRoot as an experimental host and run a staged compatibility suite before enabling registration or listener controls.

References:
- Official runner release notes and package checksums: https://github.com/actions/runner/blob/main/releaseNote.md
- Self-hosted runner OS/architecture requirements: https://docs.github.com/en/actions/reference/runners/self-hosted-runners

## 2. Runtime artifact policy

1. Pin an exact upstream runner version; never use a floating `latest` URL at install time.
2. Select only the official `actions-runner-linux-arm64-<version>.tar.gz` archive for the ARM64 Linux userland.
3. Obtain the expected archive SHA-256 from the corresponding official upstream release notes over HTTPS and record the source URL, version, archive size, and digest in a reviewed release manifest.
4. Keep the upstream runner archive separate from the Android APK. The APK contains the installer, verifier, and trust anchors; it does not silently bundle or replace the runtime.
5. Preserve upstream notices and licences. Before redistributing an archive or repackaging dependencies, review the current upstream licence and third-party notices. Do not claim FM authorship of upstream components.
6. Never fetch arbitrary runtime URLs, accept user-supplied manifests as trusted, or run an unpinned version.

## 3. Signed manifest contract

Use a UTF-8 manifest with a documented canonical serialization and detached ECDSA P-256/SHA-256 signature. The signed bytes must be exactly the bytes verified; do not parse and reserialize before signature verification.

Required fields:
- `schemaVersion`: integer, initially 1.
- `runtimeId`: fixed identifier, e.g. `fm-actions-runner-linux-arm64-proot`.
- `runtimeVersion`: FM runtime package version.
- `upstreamRunnerVersion`: exact upstream runner version.
- `architecture`: `arm64-v8a`.
- `userland`: pinned Linux distribution/release and PRoot compatibility profile.
- `archive`: fixed filename, HTTPS source URL, byte length, and SHA-256.
- `minimumAppVersionCode`: minimum compatible app version.
- `createdAt`: UTC timestamp.
- `keyId`: identifier of the trusted signing key.

The APK pins one or more public verification keys. Private signing keys remain offline/outside GitHub source and Actions logs. Unknown key IDs, unsupported schema versions, missing fields, expired/revoked runtime versions, invalid signatures, and digest/size mismatches must fail closed. Key rotation requires an app update that deliberately adds the new public key before using it.

## 4. Safe installation and activation

- Download into an app-private staging directory; enforce HTTPS, redirect policy, bounded download size, and network timeouts.
- Verify manifest signature, exact archive byte length, and SHA-256 before extraction.
- Extract without following symlinks or writing absolute paths, parent traversal paths, device nodes, or files outside staging. Enforce file-count and expanded-size limits.
- Verify required executable paths and ARM64 ELF headers after extraction.
- Write a completion marker only after every check succeeds.
- Atomically activate the verified version by switching a small pointer/metadata record; never extract over the active runtime.
- Keep the previous known-good runtime until a health check passes. On failure, restore the previous pointer and leave its files intact.
- Never delete runner credentials, registration files, workspaces, or user data during runtime update.
- Runtime install/update requires a fresh explicit user confirmation and a metadata-only audit event.

## 5. Required Android/PRoot compatibility tests

Run on the ZTE Z2352N/API 33/ARM64 reference device before enabling Start:
1. Confirm PRoot and Linux userland startup without root.
2. Verify runner binaries and bundled dependencies are AArch64 ELF and load under the selected userland.
3. Check required shared libraries, TLS/certificates, DNS, proxy/network reconnect, and clock behavior.
4. Test executable permissions, symlink semantics, file locks, process signals, child-process cleanup, and working-directory persistence.
5. Test temporary storage, disk-full handling, low-memory termination, battery/thermal throttling, and app process death.
6. Run a harmless single-job workflow and confirm complete job success, cancellation behavior, and clean listener shutdown.
7. Repeat after app update and runtime update; verify the prior runtime can be restored.

Android's application sandbox and background-execution limits remain in force. The app must use an Android foreground service for a user-started long-running listener and must not assume that a PRoot process survives OS process reclamation.

## 6. Implementation sequence

- R1: add manifest model/parser and canonical-byte signature tests (no network or execution).
- R2: add archive verifier and hostile-tar extraction tests (no activation).
- R3: implement staged installer with atomic activation and rollback tests.
- R4: publish a pinned, signed ARM64 runtime package after licence/provenance review.
- R5: implement Android foreground service and process adapter behind the existing lease and start gate.
- R6: run device compatibility suite and one harmless job.
- R7: only after all gates pass, enable registration and Start/Stop controls.

## 7. Current fail-closed state

The existing `AndroidRuntimeInspector` deliberately reports `integrityVerified = false`. The verifier currently has no provisioned trusted FM public key and is not connected to a production installer. There is no FM runtime archive in the app. The runner process and foreground-service ports are contracts/test doubles only. Keep Start/Stop disabled until R1-R6 are implemented and verified.

A successful CI build, a valid upstream Linux ARM64 archive, or DroidRunner's field success must not individually be described as proof that FM Runner Manager is a working Android runner.
