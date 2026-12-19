# FM Runner Manager — Personal Full-Admin Architecture

Status: **Architecture baseline drafted; implementation not yet started.**

## Product decision

FM Runner Manager is a personal-use, owner-operated Android control center. The owner needs full administrative capability over the GitHub identities, repositories, device runtime, runner lifecycle, workflows, packages, logs, and recovery operations they are authorized to control.

"Full admin" means the app exposes the complete owner control surface. It does **not** bypass GitHub permissions, organization policy, Android sandboxing, signing requirements, or service billing. It also does not silently perform sensitive operations.

## Owner control model

- One explicit **Owner / Full Admin** profile controls the local app configuration.
- Support multiple independently connected GitHub identities; each identity has its own token vault, installation context, repository list, runner registration, workspace, and audit stream.
- Never infer that access to one account grants access to another account.
- Show the effective permission level returned by GitHub (owner/admin/maintain/write/read) for each repository and organization.
- A capability is enabled only when both local owner policy and the remote account permission allow it.
- Provide a read-only emergency mode that disables all mutations while retaining diagnostics and logs.

## Full-admin feature scope

1. **Accounts:** connect/disconnect, verify identity, switch active identity, list organizations and repositories, inspect effective permissions, revoke/re-authorize.
2. **Repositories:** inspect branches, commits, PRs, issues, Actions runs, artifacts and runner settings; allow authorized repository changes behind confirmation and audit.
3. **Runners:** register/remove a runner, inspect online/busy state, start/stop/restart the local runtime, recover a failed session, and view runner labels/version. Registration tokens remain short-lived and never appear in logs or UI text.
4. **Runtime:** FM-owned ARM64 runtime bundle, pinned versions, signed manifest, checksum/signature verification, install/upgrade/rollback, persistent data layout, and recovery backup.
5. **Jobs:** allowlisted task registry, queue, one active task per device initially, bounded execution time/output, logs, cancellation, exit status, and structured evidence.
6. **Packages:** detect first, show source/version/size/permissions, request approval, install one package at a time through a supported environment adapter, verify, and record rollback guidance.
7. **Device controls:** battery, charging, thermal, storage, network, boot state, foreground-service state, and job admission policy. Policies must be enforced by the runtime, not merely saved in UI preferences.
8. **Operations:** workflow dispatch, repository writes, runner registration/removal, package installation, service start/stop, and destructive cleanup are owner-confirmed operations.
9. **Audit and recovery:** append-only metadata audit with actor, selected account/repository, action, approval, task digest, timestamps, result, and evidence reference. Never record secrets, raw tokens, private keys, or secret-bearing environment values.
10. **Dashboard:** clear connected/disconnected, online/offline/busy/error, stale-data timestamps, current task, last result, runtime version, and recovery state.

## Execution security model

- Do not accept arbitrary shell strings from a UI, GitHub issue, PR, workflow input, or remote message.
- Use a versioned task envelope: task ID, account, repository, action ID, canonical parameters, expiry, nonce, requested capabilities, and payload digest.
- Bind approval to the complete canonical envelope. Reject modified payloads, expired tasks, replayed nonces, unknown action IDs, and missing approvals.
- Execute only registered actions with typed parameters and strict validation. Shell execution, if ever required internally, must be fixed by the action implementation; never interpolate untrusted strings.
- Separate request, authorization, execution, and result reporting.
- Treat repository workflow code as untrusted. Use isolated workspaces and least privilege; do not expose app credentials to project jobs.
- Require explicit confirmation for writes, dispatches, installs, registration changes, service controls, and deletion. Destructive operations additionally require a recovery checkpoint and a clear target summary.
- Fail closed when device state, account identity, permissions, approval, runtime integrity, or task evidence is unavailable.
- Keep the first production transport as the existing GitHub Actions runner only while its supported interface and trust boundaries are verified. Do not assume an Android app can control another app's process without documented authenticated IPC.

## Implementation phases and acceptance gates

### A0 — Owner/admin contract
- [x] Personal full-admin product direction recorded.
- [ ] Map each screen/action to required remote permission, local capability, approval type, and audit event.
- [ ] Define owner lock, emergency read-only mode, and account-switch protections.

### A1 — Admin foundation and tests
- [ ] Add capability registry and typed action catalog.
- [ ] Add task envelope canonicalization, digest binding, expiry, nonce/replay protection.
- [ ] Add audit redaction and append-only event model.
- [ ] Test permission denial, tampering, replay, expiry, cancellation, offline state, and secret redaction.

### A2 — Account and repository administration
- [ ] Complete secure GitHub authorization and Android Keystore-backed persistence.
- [ ] Implement per-account read-only metadata adapter and permission discovery.
- [ ] Add authorized repository mutations one capability at a time, with confirmation.

### A3 — FM-owned runtime
- [ ] Confirm licence and technical reuse rights for any DroidRunner components.
- [ ] Define signed ARM64 runtime bundle and pinned dependency manifest.
- [ ] Implement integrity verification, atomic install, rollback, and persistent workspace layout.
- [ ] Implement foreground service and single-session supervisor with bounded backoff and duplicate prevention.

### A4 — Runner and job administration
- [ ] Implement explicit registration/removal using short-lived tokens.
- [ ] Implement runner state monitoring and one harmless allowlisted task end-to-end.
- [ ] Implement task queue, logs, cancellation, results, and isolated workspaces.
- [ ] Verify the test job runs through FM-owned runtime without DroidRunner acting as the executor.

### A5 — Full admin operations
- [ ] Add workflow dispatch and repository write capabilities with exact target/permission previews.
- [ ] Add package install/update/rollback through supported adapters.
- [ ] Enforce device policies at job admission and during execution where safe.
- [ ] Test restore, interrupted upgrade, process death, network loss, reboot, and account switching.

### A6 — Release acceptance
- [ ] Signed APK verified against the owner-controlled certificate.
- [ ] In-place update preserves app identity, credentials, registrations, workspaces, and audit history.
- [ ] Physical-device acceptance on the ZTE Z2352N (Android 13, ARM64).
- [ ] README and release notes reflect only demonstrated capabilities.

## Current verified baseline

- DroidRunner successfully ran the read-only Device Probe on the ZTE ARM64 self-hosted runner. Evidence: workflow run https://github.com/fmmustaqeem/Runner_Manager/actions/runs/49924217725.
- The probe reported ARM64/aarch64 and writable workspace/temp directories.
- The current FM Runner Manager app still has no implemented production LocalRunnerAdapter, runtime supervisor, runner registration, or job executor.
- PR #4 remains a Draft read-only probe; it is not merged.
- The default-branch README and roadmap remain the source of truth until this architecture branch is reviewed and integrated.

## Non-goals

- Bypassing GitHub account/repository/organization permissions, plan limits, or billing.
- Silent privileged execution or arbitrary remote shell access.
- Sharing credentials, runner registrations, or workspaces between accounts.
- Claiming FM Runner is independent until a harmless job passes through its own runtime.
