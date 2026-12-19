# FM Runtime + Terminal Bridge implementation plan

## Goal

Make FM Runner Manager self-contained on the Android device: an app-managed Ubuntu ARM64 runtime, an in-app terminal, and a local FM Bridge between the UI, runtime manager, and shell session. DroidRunner is the behavioral reference, not a runtime dependency.

Target device baseline: Android 13 / API 33 / arm64-v8a (ZTE Z2352N, Unisoc T820). Keep Android minSdk and the existing applicationId unchanged.

## Architecture

### 1. Runtime manager

- Ship an ARM64 PRoot executable and its 64-bit loader as Android native libraries in `jniLibs/arm64-v8a`; Android cannot reliably execute binaries extracted into ordinary app-private data on modern releases. The 32-bit guest loader is optional and only needed if armhf guest binaries are to be supported.
- Install a data-only Ubuntu 24.04 ARM64 rootfs and pinned runtime tools under app-private `filesDir`, never `cacheDir`.
- Verify a signed ECDSA P-256 manifest and SHA-256 archive hash before extraction. The signing private key belongs only in protected release infrastructure; only the public key is compiled into the APK.
- Download with resume support, validate free storage before transfer, extract to a staging directory, validate required files, and atomically activate while retaining a recoverable previous runtime.
- Keep runtime versioning independent from APK versioning so an app update cannot silently downgrade a newer runtime.
- Expose installed version, architecture, available storage, install/update progress, and a safe failure reason.

### 2. FM Terminal

- Terminal is a separate local shell process; closing the terminal screen must not stop a runner service or destroy the runtime.
- Keep terminal session ownership outside the Activity/UI lifecycle. The UI attaches/detaches from a session; it does not own the shell process.
- Do not persist access tokens or secrets in terminal history.
- Initial implementation is line-oriented Bash over stdin/stdout pipes. It is not a PTY: curses apps, job control, raw Ctrl-C, and terminal resizing are not supported.
- Stop/restart controls act only on the terminal session, never on GitHub Actions or a runner process.
- The current process-scoped bridge survives Activity recreation/navigation only while Android keeps the app process alive. A foreground service is a later milestone if process-reclamation resilience is required.

### 3. FM Bridge

- In-process, app-private bridge API between Dashboard/Terminal UI and RuntimeManager/TerminalSession.
- Expose typed operations: runtime status/install/update; terminal start/attach/send/stop; output subscription; workspace path lookup.
- No public localhost listener, exported service, unauthenticated socket, or token-bearing environment variables.
- Keep shell working directory inside the app-private workspace by default. Commands can still alter that workspace; show a clear local-device warning before first shell start.
- GitHub integration remains a separate read-only adapter. The bridge must not turn GitHub metadata access into repository write, workflow dispatch, or runner registration capability.

## Porting and licensing

The user has explicitly approved PRoot inclusion with its applicable GPL obligations. DroidRunner's repository is GPL-2.0; any direct source reuse must retain copyright notices, GPL-2.0 terms, corresponding source, and a clear record of FM modifications. Third-party PRoot, talloc, Android build scripts, Ubuntu packages, and runtime tools each retain their own licenses. Pin exact source revisions and checksums before packaging binaries. Keep source, build scripts, patches, and notices available to recipients. Do not use an unverified prebuilt binary.

## Implementation gates

1. **Foundation — PASS (source only):** architecture documented; isolated feature branch created; no APK claim.
2. **Runtime core — IMPLEMENTED, TESTS PENDING:** signed manifest verification, HTTPS resumable download, storage preflight, safe tar extraction, payload validation, staging, activation, and rollback manager added. Unit/device failure-injection tests remain.
3. **FM Terminal / Bridge — UI WIRED, RUNTIME PENDING:** process-scoped line-mode Bash bridge and Dashboard controls added. A working rootfs and native PRoot payload are required before shell execution can be verified.
4. **Native runtime — NOT STARTED:** pin PRoot and talloc source, add license/source inventory, build the ARM64 executable and 64-bit loader, optionally build the armhf loader, and package verified outputs under `jniLibs/arm64-v8a`.
5. **Ubuntu rootfs — NOT STARTED:** build a minimal Ubuntu 24.04 ARM64 rootfs, inventory package licenses, create archive, hash it, and sign its manifest.
6. **Build integration — PENDING:** configure public key and HTTPS release URLs, build the app, and publish corresponding source and notices with the runtime.
7. **Device verification — PENDING:** test cold install, reboot, app switch, screen off/on, low storage, interrupted download, update/rollback, terminal commands, and process cleanup on the ZTE device.

The inspected Termux `libtalloc` build recipe creates and installs `libtalloc.a` (static archive). The final PRoot build must explicitly choose static linkage with appropriate LGPL relinking materials or independently produce and verify a replaceable shared library; the current source review does not authorize either packaging choice yet.

## Code-review corrections — 19 December 2026

- Runtime extraction now enforces the signed maximum across the entire archive, not just each individual file; manifest and detached-signature response sizes are also bounded.
- The architecture-rejection test now signs the altered ARMv7 manifest with the fixture key, so it reaches the intended architecture validation rather than failing early on signature verification.
- FM Terminal no longer requires the optional 32-bit guest loader to start an ARM64-only Ubuntu shell. If the optional loader is packaged, the bridge exposes it to PRoot; otherwise 32-bit guest binaries remain unsupported.
- These are source-level corrections. CI and device verification remain pending.

## Current verification status

- Runtime source foundation and Dashboard Install/Update wiring are committed on `feat/fm-runtime-terminal-bridge`.
- Runtime manifest verification, download, safe extraction, and rollback code are implemented but have not yet passed CI and Android device tests.
- Terminal bridge and UI are wired but cannot run a Linux shell until Ubuntu rootfs and native PRoot/loader files are supplied.
- No Ubuntu rootfs archive or PRoot binary is packaged.
- Exact PRoot/talloc source revisions and checksums remain unpinned.
- No APK build or physical-device verification is claimed for this feature.
- GitHub account/repository access remains read-only. Runner registration, workflow dispatch, and job execution are out of scope for this PR.
- PR #12 remains Draft and unmerged; PR #10 is its base and also remains Draft/unmerged.

## Next actions

1. Add a reproducible Android ARM64 PRoot build using a pinned GPL-compatible source revision and record all notices/corresponding-source files.
2. Add CI smoke checks for the produced ELF binaries and archive source/build outputs.
3. Build and publish the minimal Ubuntu ARM64 rootfs and signed manifest.
4. Run Android unit tests/build, fix all failures, then perform the device acceptance matrix.
5. Keep PR #12 Draft until CI and device gates pass; do not merge without explicit approval.
