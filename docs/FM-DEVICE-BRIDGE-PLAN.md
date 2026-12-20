# FM Device Bridge — implementation plan

Status: **Phase 0 scaffold; no remote command execution is enabled.**

## Objective

Provide a governed path for FM Home to request a narrowly defined task from the existing DroidRunner-hosted self-hosted GitHub Actions runner, then return machine-readable evidence without asking the owner to copy terminal output for every routine check.

## What exists today

- FM Runner Manager is a local-first Android dashboard and currently does not implement a control adapter for the DroidRunner process.
- The documented LocalRunnerAdapter is a design boundary, not a live IPC implementation.
- FM Home contains governance and worker authorization contracts. Its default-branch README explicitly says that contracts do not prove a live execution service exists.
- The current Android runner workspace observed by the owner contains Runner_Manager and AI-Cinema-Engine checkouts; FM Home was not present in that workspace at the time of the check.

## Phase 0 — prove the existing device runner

The workflow `.github/workflows/fm-device-bridge-probe.yml` is intentionally restricted:

- Manual dispatch and a push on this feature branch only.
- Requires a self-hosted Linux ARM64 runner.
- Uses read-only diagnostics: kernel, architecture, Python, Git, OpenSSL, and write access to the runner's existing workspace/temp directories.
- Does not accept command text or user-provided arguments.
- Does not install software, clone additional repositories, create files beyond normal Actions logs/summary, create credentials, start a server, register a runner, or access secrets.
- The workflow requests only `contents: read` and disables persisted checkout credentials.
- A failed or unavailable runner is reported as unverified; it is not treated as permission to fall back to a hosted runner.

## Phase 1 — governed task protocol

Only after Phase 0 succeeds:

1. Define a versioned task envelope with task ID, project, environment, action, expiry, nonce, capability list, and canonical payload digest.
2. Bind each approval to the complete canonical envelope; reject changed payloads, expired tasks, replayed nonces, unknown capabilities, and legacy approvals without a digest.
3. Use an allowlisted action registry (for example, device diagnostics and repository status). Never accept arbitrary shell strings as tasks.
4. Separate request, authorization, execution, and result reporting. Record actor, decision, task digest, timestamps, exit status, and evidence references; never log credentials or raw secret-bearing environment values.
5. Require explicit owner approval for writes, installs, network changes, workflow dispatches, service start/stop, and destructive actions.
6. Enforce one active task per device initially, bounded runtime, output size limits, cancellation, and fail-closed behavior.

## Phase 2 — transport and app integration

- Prefer the existing GitHub Actions runner as the first transport; do not assume Android app-to-app process control is available.
- Keep the Android UI as an approval/visibility surface; it must not store raw runner registration tokens or expose secrets.
- Evaluate authenticated local IPC only if a documented DroidRunner interface exists and Android permission boundaries can be verified.
- Return structured task results to FM Home and show them in the app with stale/offline state clearly indicated.

## Acceptance gates

- Phase 0 must run on the actual device runner and report ARM64 plus writable workspace/temp.
- No arbitrary shell input is accepted at any phase.
- Authorization tests cover tampering, replay, expiry, denial, cancellation, and secret redaction.
- A harmless read-only task must complete end-to-end before any write-capable action is considered.
- No APK install, runtime change, runner re-registration, production server, or merge is part of this phase.
