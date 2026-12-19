# FM Runtime + Terminal Bridge implementation plan

## Goal

Make FM Runner Manager self-contained on the Android device: an app-managed Ubuntu ARM64 runtime, an in-app terminal, and a local FM Bridge between the UI, runtime manager, and shell session. DroidRunner is the behavioral reference, not a dependency at runtime.

Target device baseline: Android 13 / API 33 / arm64-v8a (ZTE Z2352N, Unisoc T820). Keep Android minSdk and the existing applicationId unchanged.

## Architecture

### 1. Runtime manager

- Ship an ARM64 PRoot executable and its loaders as Android native libraries in jniLibs/arm64-v8a; Android cannot reliably execute binaries extracted into ordinary app-private data on modern releases.
- Install a data-only Ubuntu 24.04 ARM64 rootfs and pinned runtime tools under app-private filesDir, never cacheDir.
- Use a signed manifest (ECDSA P-256) and SHA-256 archive verification before extraction. The signing private key belongs only in the release secret store; only the public key is compiled into the APK.
- Download with resume support, validate free storage before transfer, extract to a staging directory, validate required files, and atomically activate while retaining a recoverable previous runtime.
- First install may use an APK-bundled archive. Runtime updates must use a separately versioned signed manifest so an app update cannot silently downgrade a newer runtime.
- Runtime status must expose installed version, architecture, available storage, install/update progress, and a safe failure reason.

### 2. FM Terminal

- Terminal is a separate local shell process; closing the terminal screen must not stop a runner service or destroy the runtime.
- Keep terminal session ownership outside the Activity/UI lifecycle. The UI attaches/detaches from a session; it does not own the shell process.
- Persist bounded command/output history locally. Do not persist access tokens or secrets in terminal history.
- Initial implementation may be line-oriented Bash (stdin/stdout pipes). It is not a PTY: curses apps, job control, raw Ctrl-C, and terminal resizing require a native PTY layer and must not be advertised until implemented.
- Stop/restart controls must act only on the terminal session, never on GitHub Actions or a runner process.

### 3. FM Bridge

- In-process, app-private bridge API between Dashboard/Terminal UI and RuntimeManager/TerminalSession.
- Expose typed operations: runtime status/install/update; terminal start/attach/send/stop; output subscription; workspace path lookup.
- No public localhost listener, exported service, unauthenticated socket, or token-bearing environment variables.
- Keep shell working directory inside the app-private workspace by default. Commands can still alter that workspace; show a clear local-device warning before first shell start.
- GitHub integration remains a separate read-only adapter. The bridge must not turn GitHub metadata access into repository write, workflow dispatch, or runner registration capability.

## Porting and licensing

DroidRunner's repository is GPL-2.0. Runtime/terminal code reuse must retain copyright notices and GPL-2.0 terms, provide corresponding source for distributed binaries, and identify FM modifications. Third-party PRoot (GPL-2.0), talloc (LGPL-3.0), and Ubuntu package notices must also be preserved. Prefer a clean, documented port of the required components rather than copying unrelated runner, NPU, or account code.

## Implementation gates

1. Foundation (current): audit DroidRunner runtime/terminal implementation and document FM architecture; create an isolated feature branch. No APK claims.
2. Runtime core: port/adapt manifest verification, resumable download, safe tar extraction, rollback activation, and architecture-specific PRoot build. Add unit tests for path traversal, hash mismatch, interrupted activation, and insufficient storage.
3. FM Bridge: implement lifecycle-owned terminal session manager and typed bridge API; test attach/detach and session isolation.
4. UI integration: add Runtime Setup/Status and Terminal screens to FM dashboard; retain session when navigating away or switching apps.
5. Build integration: build ARM64 PRoot in CI, produce signed runtime bundle, package first-install asset if size/storage policy permits, and publish corresponding source/licence notices.
6. Device verification: install on ZTE Z2352N; test cold install, reboot, app switch, screen off/on, low storage, interrupted download, update/rollback, and terminal process cleanup.

## Current verification status

- DroidRunner source audit: complete for runtime installer, activation, download, safe tar extraction, terminal screen, and runner service boundaries.
- FM implementation: architecture plan and a process-scoped, line-oriented terminal bridge foundation are committed. The bridge validates expected runtime files, prepares persistent app-private PRoot scratch/workspace directories, launches a separate Bash process, and supports attach/send/stop without tying shell ownership to an Activity.
- Runtime installation is not integrated: no Ubuntu rootfs, PRoot binary, signed runtime manifest, resumable installer, or rollback manager has been added yet. The dashboard has not been wired to the bridge.
- The bridge is not usable until the runtime and native PRoot payload are supplied. It is not a PTY and does not survive Android killing the entire app process.
- No APK has been built or tested for this feature.
- Existing PR #10 remains Draft and unmerged; this work is isolated on feat/fm-runtime-terminal-bridge.
