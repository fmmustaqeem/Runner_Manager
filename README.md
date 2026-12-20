# FM Runner Manager

![FM Runner Manager project thumbnail](docs/fm-runner-manager-thumbnail.svg)

> Project-preview artwork only; it does not indicate that live runner connectivity or all planned features are implemented.

**Private, local-first Android app** for the eventual monitoring and management of self-hosted GitHub Actions runners on an Android device.

## Current foundation

- Four separately editable local account labels.
- Android version/API, supported ABI, internal storage, available RAM, and external-storage-state diagnostics.
- Copy diagnostics report to clipboard by explicit user action.
- Local metadata-only audit log for account-label changes and report copies.
- GitHub Device Flow, per-account Android Keystore AES-GCM token storage, refresh-token handling, identity lookup, and read-only repository/workflow/runner metadata methods are implemented on the current feature branch. The configured `FM-Runner` registration is an **OAuth App**, not a GitHub App; installation-scoped repository discovery is therefore a compatibility issue under investigation (see the 20 December authorization audit below). No package installation, runner registration, workflow dispatch, or runner Start/Stop is implemented.

## Purpose

Provide one mobile dashboard for up to four separately authorized GitHub identities, with clear isolation between accounts, repositories, runner registrations, credentials, and audit events.

## Safety rules

- **Default deny:** no GitHub action, account connection, package installation, workflow dispatch, or runner registration without explicit user action and authorization.
- **Account isolation:** never share tokens, runner registration tokens, work directories, or configuration between identities.
- **Least privilege:** use fine-grained credentials with the smallest necessary scope; do not store personal access tokens in source code, logs, or plain-text preferences.
- **No billing bypass:** the app cannot bypass GitHub billing, spending limits, repository permissions, or organization policy.
- **Package safety:** inspect the environment first. Do not blindly run `apt`, `dpkg`, root commands, or unattended installers. Explain required permissions and obtain approval before installation.
- **Audit and recovery:** record action metadata without logging secrets or project payloads. Preserve a recovery path before configuration changes.
- **Resource-aware:** prefer one active job at a time initially; provide low-data mode and avoid automatic reruns.

## Four-account model

The four slots are local display labels, not pre-authorized identities. Each account must be connected by the owner and verified independently. No account is inferred from another account's login session.

## Adapter design

See [GITHUB-RUNNER-ADAPTER-DESIGN.md](docs/GITHUB-RUNNER-ADAPTER-DESIGN.md) for the read-only GitHub adapter design, per-account credential isolation, separate local DroidRunner control interface, policy enforcement gates, and acceptance criteria. Device Flow and metadata adapter code exist on the current feature branch, but successful physical-device authorization and private-repository visibility remain unverified; runner controls are not enabled.

## Current UI upgrade — feature branch only

The UI upgrade is being promoted to `main` through a dedicated integration branch; device-level GitHub Device Flow verification remains pending.

- Dark navy dashboard with cyan accent, rounded panels, and quick access to History and Audit Log.
- Local Activity History: timestamp, action, result, and account slot; search; explicit date filter; action/result filters; copy filtered results; CSV-style export/share; confirmation before clearing.
- History is stored separately from the security Audit Log. Clearing History does not clear Audit Log.
- Device diagnostics, four account-label slots, runner/job availability notice, disabled Start/Stop controls, power/job policy preferences, refresh, and copy diagnostics remain present.
- History stores metadata only. It must not store passwords, tokens, or project/message contents.
- UI-only policy preferences are labelled as local settings; they do not enforce runner behavior until a real policy gate is integrated at the runner runtime.

## Planned modules

1. Runner dashboard: Online / Offline / Busy / Error, last check, latest job result.
2. Account & repository registry: four isolated profiles and explicit permission status.
3. Device diagnostics and report export.
4. Package readiness: detect required tools and versions; report missing items before proposing installation.
5. Runner setup guide and registration checks without exposing registration tokens.
6. Workflow activity: job status and links, with manual refresh and opt-in dispatch.
7. Audit / restore: metadata-only log and configuration backup before changes.
8. English-first interface with Urdu language option.

## Verification status

This remains a **foundation scaffold, not a production runner manager**. Historical debug APK evidence is recorded above. On the current feature branch, GitHub Device Flow code, Android Keystore-backed encrypted session/pending-authorization storage, token refresh, identity lookup, and read-only metadata methods are implemented. Physical-device authorization, private-repository discovery, live runner monitoring, FM runtime installation/execution, package installation, and runner registration remain unverified or unimplemented as detailed in the latest progress ledger. Do not paste secrets into Issues, commits, or chat.

## Development approach

- Kotlin + Android Gradle Plugin.
- Build and verify on a separate feature branch before any merge to `main`.
- Never modify other repositories as part of this project.
- Do not claim a runner is online or a package is installed unless a live check confirms it.

## FM Runner direction — updated 2026-12-09

The project direction is now to build **FM's own Android self-hosted GitHub Actions runner**, not only a monitoring dashboard. DroidRunner is the working Android/ARM64 experiment and compatibility reference; Runner_Manager is the product repository where the FM-owned implementation will be developed.

### Verified DroidRunner field experiment

The following was observed on the user's ZTE Z2352N (Android 13 / API 33, Unisoc T820, ARM64) after installing DroidRunner 0.1.2 (versionCode 1002):

- App identity reported: DroidRunner 0.1.2 (1002).
- Runtime reported: `runner-2.337.0-ubuntu-24.04.3+runtime-0.3.0`.
- PRoot reported: `7266fb3e8516`.
- Runner registration completed and GitHub connection succeeded.
- Latest supplied log (2026-12-08 23:12 UTC): `Connected to GitHub`, runner version `2.337.0`, `Listening for Jobs`.
- Earlier logs contain duplicate-session conflicts, transient network timeouts/refusals, and an attempted runner update to 2.338.2 that did not complete in the supplied log. These are observations to test, not proof that the current session is broken.
- No successful job execution was demonstrated in the supplied log (the dashboard showed zero completed/failed jobs). Do not claim job execution is verified yet.

This is evidence that an ARM64 Android phone can host the tested runner environment and connect to GitHub. It is not yet proof that every GitHub Actions workflow or arbitrary action is compatible with Android/PRoot.

### Product scope

FM Runner Manager should progressively own these responsibilities:

1. Device/runtime diagnostics and readiness checks.
2. Secure, independently isolated GitHub account profiles.
3. Runner installation/bootstrap and registration with explicit confirmation.
4. One reliable listener/session supervisor, with duplicate-session prevention and bounded recovery.
5. Job polling/listening, execution lifecycle, logs, cancellation, and result reporting.
6. Persistent runtime and app upgrades that preserve registration and user data.
7. Resource and safety policy enforcement (battery, thermal state, free storage, network, and one-job-at-a-time default).
8. A local dashboard, audit history, recovery/backup, and English-first UI with Urdu option.

### Implementation boundaries

- Build the FM-owned runner integration in this repository; do not simply rename or copy third-party code without checking its licence and attribution.
- Treat DroidRunner as an experimental reference and test environment. Reuse only components whose licences and technical interfaces permit it.
- Keep the official GitHub Actions runner binaries/runtime and any PRoot integration version-pinned and integrity-verified.
- Keep account credentials, runner registration tokens, workspaces, and configuration isolated per account/repository.
- Never put secrets in Git, README files, issue comments, logs, diagnostics, or APK assets.
- Do not promise Android compatibility for every workflow. Validate with harmless test workflows and document unsupported features.
- No silent runner registration, workflow dispatch, package installation, or destructive cleanup. Require explicit user action and preserve recovery data.
- GitHub self-hosted runners do not bypass repository permissions, plan limits, billing rules, or organization policies.

### Milestones and acceptance gates

- **M0 — Field evidence:** record device, runtime, runner version, connection state, update behavior, and known failure modes. (Partially complete; job execution still unverified.)
- **M1 — Architecture:** define FM-owned runtime supervisor, account isolation, local IPC, state machine, and recovery design.
- **M2 — Stable single listener:** prove only one listener/session can be active; recover from app process death, network loss, reboot, and runner update without duplicate registration.
- **M3 — Harmless job execution:** execute a minimal test workflow end-to-end on the ZTE device and capture logs/results.
- **M4 — Durable upgrades:** update the app/runtime without uninstalling, losing runner registration, credentials, workspaces, or job state.
- **M5 — Manager UI:** connect dashboard status, job history, logs, controls, and audit events to the real runtime (not placeholder/local-only preferences).

A milestone is complete only when its acceptance test passes on a real device and the result is recorded. Until then, mark it as planned, partial, or unverified.

### Repository ownership and fork status

This repository is currently a **public fork** of `wakilmustaqeem/Runner_Manager`. Its code and GitHub Actions history are publicly visible. It can be developed as a fork without a fixed time limit, but it remains connected to the upstream repository and cannot be made private independently while it remains a public fork. If FM wants a private, independent product repository, first preserve the code/history and deliberately detach or recreate it as a standalone private repository. Do not delete or detach this fork without an explicit decision and backup.

## Device and release status update — 9 December 2026

This section records the latest FM device screenshots and audit-log excerpt supplied on 9 December 2026. Device timestamps below are local device time (Pakistan, UTC+05:00).

### Latest device observations

- The app UI and local dashboard opened successfully.
- Device metrics shown: RAM 4.11 GiB / 7.27 GiB (56%); disk 141.98 GiB / 229.83 GiB used (61%), with 87.85 GiB free; battery 11%; not charging; battery temperature 33.6°C.
- CPU usage was reported as unavailable.
- Activity History and Local Security Audit Log screens were accessible.
- The account screen showed active slot 12 as **Not connected** and repositories not loaded. A prior history entry showed slot 13 metadata refresh, but this does not establish that slot 13 is currently connected.
- Runner & job activity showed **DISCONNECTED**. The UI explicitly reported that the runner was not connected to a DroidRunner service/control bridge and that Start/Stop would not launch or stop a runner.
- Power/job settings (mains-only, ephemeral runner, boot start, battery floor, thermal policy, and minimum free storage) are currently saved locally only. They do not yet enforce runner admission or interrupt jobs.
- The audit log recorded automatic GitHub-session reconnect events at 16:56:53, 17:00:15, and 17:09:04, alongside local minimum-free-storage preference changes at 16:56:51, 17:00:13, and 17:09:01. These are audit events, not proof of a currently authenticated account or a live runner connection.
- The log still contains older `runner_start_blocked_no_control_bridge` and `runner_integration_unavailable_viewed` events from October 2026. They are historical and do not establish a current runner process.

### Signed APK workflow status

- The manual signed-release workflow initially produced `app-release-unsigned.apk` instead of the expected signed `app-release.apk`.
- The root cause identified in `app/build.gradle.kts` was that the release build type did not consume the signing environment variables supplied by the workflow.
- A signing-configuration correction was committed to `main` (commit `c989609228a8de022cddfb4787cbff5b3053713e`). The next manual workflow run is required to verify the fix.
- **Signed APK, expected certificate fingerprint, and in-place update are not yet verified.** Do not uninstall the currently installed app or clear its data. Do not call the app upgradeable until a signed APK passes verification and is installed over the existing app with data preservation confirmed.

### Next implementation plan — FM-owned DroidRunner replacement

The target is a complete, independent Android ARM64 self-hosted GitHub Actions runner, not just a dashboard. DroidRunner remains a separate reference project while the FM implementation is built and validated.

1. **M0 — Preserve and baseline:** keep the current app/data; record package ID, version, signing identity, device/runtime details, and current local history. Back up recoverable configuration before any destructive operation.
2. **M1 — Signed update foundation:** pass the manual release workflow; verify package ID, version metadata, APK signature, and expected SHA-256 certificate; then test in-place update and data preservation.
3. **M2 — Runtime architecture:** define an FM-owned ARM64 runtime bundle, signed manifest, pinned versions, integrity checks, storage layout, installer, rollback, and safe recovery.
4. **M3 — Runtime supervisor:** implement a single-listener state machine, foreground service, process supervision, bounded restart/backoff, duplicate-session prevention, and explicit Stop behavior.
5. **M4 — GitHub registration:** implement device authorization and short-lived registration-token flow, account/repository isolation, least privilege, and safe re-registration without exposing tokens.
6. **M5 — Actual job execution:** implement listener/job lifecycle, workspace handling, logs, cancellation, result reporting, and a harmless end-to-end Actions workflow on the ZTE Z2352N.
7. **M6 — Android reliability and policies:** connect battery, thermal, storage, network, boot/unlock, and background-service behavior to real admission/control gates. Remove any UI-only claims once the policies are actually enforced and tested.
8. **M7 — Full replacement acceptance:** prove FM Runner Manager runs and completes a test job independently, without using DroidRunner as its runtime/control bridge; then verify app/runtime upgrades preserve registration and workspaces.

### Acceptance and safety gates

- A successful build is not a successful signed release; a signed APK is not proof of upgradeability.
- A GitHub reconnect audit event is not proof that an account is currently connected.
- A runner showing `Listening for Jobs` is not proof that a job completed.
- A local policy preference is not an enforced runtime policy.
- Do not install packages, register a runner, dispatch workflows, delete workspaces, clear app data, or uninstall the reference app without explicit user approval.
- Keep secrets out of Git, README files, logs, screenshots, and diagnostics.
- Reuse/adapt DroidRunner code only after checking its licence, source obligations, and technical suitability.
- Keep the project local-first and free where practical; do not imply that GitHub plan limits, billing, or repository permissions can be bypassed.

A milestone is complete only after its acceptance test passes and the evidence is recorded here. Until then, status remains planned, partial, or unverified.


## Signed release verification — 9 December 2026 (Run #5)

- **CI result: PASS.** Manual workflow run [#5](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48295727455) completed successfully on `main`, commit `c989609228a8de022cddfb4787cbff5b3053713e`.
- All job steps passed, including Java/Gradle/Android SDK setup, release keystore decode, signed Release APK build, package/version/signature verification, and artifact upload.
- Uploaded artifact: `runner-manager-signed-release-v0.1.0-1`; artifact ID `16279289095`; size 661,293 bytes; SHA-256 `ec67fac916ae8fd422ef4d5d94187611115bf082243507d7631538de52ff31c8`; expires 8 January 2027.
- The workflow's certificate verification step passed against the configured expected SHA-256 fingerprint. No secret or private key material is recorded here.
- This supersedes the earlier statement above that signed APK verification was still pending: **CI signed-APK verification is now passed.**
- **Still pending on the physical ZTE device:** download the artifact, install it as an in-place update over the existing Runner Manager app (do not uninstall or clear data), then verify app launch, preserved local history/settings, and installed version. Until this real-device test passes, data-preserving upgradeability remains **NOT VERIFIED**.
- Next step: perform the controlled in-place update only after confirming the artifact is the expected APK and the existing app remains installed. Then proceed to M2 runtime architecture; do not start runner registration or job execution yet.

---

## FM Runner Manager progress ledger — 15–19 December 2026

### Audit result

- The latest README commit identified in the inspected history is dated 9 December 2026, before this reporting window.
- No new implementation commit or current device-level verification for 15–19 December was established in the evidence reviewed for this update.
- This is an evidence gap, not proof that no local work occurred.

### Integration boundaries

FM Runner Manager remains a separate Android runner-manager project. FM Home is the intended control plane; DroidRunner is a separate Android worker/runtime project. Do not describe FM Home UI work in DroidRunner as an already integrated or released FM Runner Manager feature.

### Next steps

1. Inspect the current default-branch code and open PRs before recording additional implementation claims.
2. Verify the GitHub App authorization path separately from self-hosted Runner registration.
3. Confirm signing-safe release artifact generation and verify the signed APK certificate before any migration.
4. Test the app on the target Android device and record the exact version/build and sanitized diagnostics.
5. Preserve existing features; use additive changes and regression tests only.

**Audit limitation:** This entry deliberately records only what the inspected GitHub evidence supports. No new APK, runner connection, or successful device test is claimed for this period.

## GitHub Device Login recovery — 19 December 2026

### Code changes on PR #10

- Added encrypted persistence for an in-progress GitHub Device Flow authorization in `GitHubTokenStore`, using the existing Android Keystore AES-GCM key. The device code, user code, verification URI, expiry, and polling interval are stored as ciphertext in app-private preferences.
- Added app-start recovery for unexpired pending authorizations. The user can reopen the verification page, copy the restored one-time code to the clipboard, resume polling, or discard the pending request.
- Pending authorization is cleared after successful sign-in, explicit cancellation, discard, expiry, timeout, invalid client credentials, or local account removal.
- Existing connected-session storage remains separate from pending authorization storage.
- These are source changes only. **Compilation, unit tests, and physical-device behavior are not yet verified.**

### CI trigger correction — PR #11

- The Android debug workflow on `main` did not yet contain a `pull_request` trigger. A trigger added only on PR #10's feature branch cannot start that PR's workflow because GitHub evaluates the base-branch workflow definition for pull-request events.
- Opened [PR #11](https://github.com/fmmustaqeem/Runner_Manager/pull/11) to add the pull-request trigger on `main`, retaining the existing self-hosted build/test job and read-only workflow permissions.
- PR #11 is open and unmerged. PR #10 remains open and Draft. No PR was merged and no workflow was manually dispatched.

### Release APK status clarification

- The earlier signed-release workflow run #5 on 9 December 2026 is recorded above as a successful signed artifact build and certificate check.
- That earlier artifact does **not** verify the newer GitHub login and pending-authorization changes in PR #10.
- A fresh signed APK for PR #10 has not been built or verified. The expected output remains `app-release.apk`, with package/version/signature and configured FM certificate fingerprint checks.
- Do not install or distribute a new APK until the current branch passes build/tests and a fresh signed artifact passes certificate verification.

### Next acceptance checks

1. Merge PR #11 only after review; this is required before PR #10's pull-request build trigger can run.
2. Run Android debug build and unit tests for PR #10; record the exact run and result.
3. Exercise Device Flow on the ZTE Android 13 device, including app process termination and restart before approval, successful approval, cancellation, expiry, and multiple account slots.
4. Only after the above checks, request explicit approval for a fresh signed release build. Keep the existing installed app and its data intact during any later upgrade test.


## CI verification update — 19 December 2026

- **Debug CI: PASS** — [Android Debug Build run #85](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/50459561283), PR #10 head commit `f9e4897daf5fe58e1c83a7c1d6dc5622845b05f3`.
- The self-hosted ARM64 runner completed Android SDK setup, verified ARM64 build-tools installation, `:app:assembleDebug`, and artifact upload successfully.
- Gradle reported `BUILD SUCCESSFUL`. The configured `FM_GITHUB_APP_CLIENT_ID` was present in the build environment; the workflow variable mapping is now aligned.
- **Unit-test limitation:** Gradle reported `:app:testDebugUnitTest NO-SOURCE`. The task completed successfully, but this means there are currently no debug unit-test source files to execute; it is not evidence that login behavior has unit-test coverage.
- Debug artifact: `fm-runner-manager-debug-apk`; artifact ID `17308369249`; 882,517 bytes; SHA-256 `8182994ced0537cc03346a39cc5babf8569783a3ad561055a3b91debab2fc90c`; expires 26 December 2026.
- **Not verified:** installation on the ZTE device, GitHub Device Flow end-to-end, app restart recovery, encrypted token restore, or signed release build for this commit.
- **PR #11 correction:** PR #11 was merged on 19 December 2026 (merge commit `66ad7bd013dcec41c56339acfc031f87c6cfb32c`). The earlier statement in the section above that PR #11 was open and unmerged was accurate when written but is now superseded.
- PR #10 remains Draft and unmerged pending review and device-level acceptance. Do not treat this debug artifact as a signed release APK.


## GitHub login validation tests — 19 December 2026

- **PR #10 Debug CI run #93: PASS** — [workflow run](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/50487656044), source commit `40cbeaa28ca5208662dbe442e3f63c1b1879c767`.
- Added `GitHubInputValidationTest` with five JVM test cases covering configured/blank Client IDs, CR/LF rejection, safe repository path parts, and traversal/URL-injection rejection.
- Verified in job logs: `:app:testDebugUnitTest` executed (not `NO-SOURCE`) and Gradle reported `BUILD SUCCESSFUL`.
- Debug artifact is not a release APK: `fm-runner-manager-debug-apk`, artifact ID `17312796545`, SHA-256 `75b17db9b3d4e019ace9d89bf57c1dacc8c59191a17ab4d03f1adb2b60104315`, expires 26 December 2026.
- **Signed release still pending:** the signed workflow is configured to output `app-release.apk` and verify package/version/signature plus `FM_EXPECTED_CERT_SHA256`. No new signed artifact is claimed by this entry.

## UI contrast correction — 19 December 2026

- Fixed the Power & Job Policy dropdowns (Minimum battery, Maximum thermal policy, and Minimum free storage) to use the shared high-contrast neon adapter.
- The selected value and dropdown rows now use the app's readable cyan-on-navy styling instead of Android's default dark text that was difficult to read in Dark Mode.
- Code commit: `08ff7347ba5f5c48c08cef97986d99367ab39eb5`.
- Status: code change committed to the GitHub Device Flow draft branch; Android build and physical-device visual verification are still pending.

## Diagnostics status accuracy — 19 December 2026

- Replaced the hard-coded `GitHub connection: Not configured` diagnostics value with a live status derived from the selected account's in-memory authenticated identity and encrypted saved session.
- Diagnostics now distinguishes an active read-only GitHub session, a saved session awaiting validation/restoration, and a disconnected account.
- Corrected the capability description: repository/workflow metadata methods exist as a read-only adapter; the on-device runner runtime and GitHub runner registration are still not implemented.
- Code commit: `cdd8b0bf85f926db295144da23714cc892251b86`.
- Status: committed to the PR #10 draft branch; Android build and device verification pending.


## Read-only audit log controls — 19 December 2026

- Added **Copy** and **Export / Share** actions to the Local Security Audit Log dialog.
- Copy places the current audit entries on the Android clipboard; Export / Share opens the Android share chooser with the audit text.
- The audit log remains local to the device. These controls do not grant GitHub write access, change repository permissions, register a runner, or execute workflows.
- Code commit: `4ec3cc5bb458bad05f998c8abf826b5920c281e4`.
- **Verification pending:** Android build, unit/build checks, and physical-device testing have not yet been run for this commit.
- Read-only scope remains in force: repository/workflow metadata only; runner registration and job execution remain disabled.


## GitHub session restore diagnostics — 19 December 2026

- Session-restore failures now record a safe reason category (HTTP 401/403/404, refresh rejected, network timeout/unavailable, TLS error, or unclassified local error) instead of only a generic failure event.
- No access token, refresh token, response body, or authorization header is written to Activity History.
- Code commit: `bb5c8324eeb668b9ac297f4a69d2f7cd46334c42`.
- **Verification pending:** build and physical-device testing are still required.
- Private repository visibility still depends on the GitHub App's configured repository permissions and the signed-in account's access; the client requests the authenticated user's repositories and does not intentionally filter out private repositories.


## Public and private repository discovery hardening — 19 December 2026

- Updated the read-only repository request to explicitly ask for `visibility=all` and the `owner,collaborator,organization_member` affiliations.
- Increased the bounded repository pagination default from 5 pages (up to 500 entries) to 10 pages (up to 1,000 entries).
- The API still returns only repositories visible to the authenticated GitHub token. This client-side change cannot grant access to a private repository that the account or GitHub App authorization cannot see.
- **Verification pending:** Android build, API response inspection on the user's account, and physical-device confirmation are still required. Do not mark private-repository access fixed until a known private repository appears in the app.
- Read-only scope remains unchanged; no write endpoints, runner registration, or job execution were added.

## DroidRunner-style GitHub App repository discovery — 19 December 2026

- Audited the GitHub account/repository flow in both `fmmustaqeem/DroidRunner` and this repository.
- Root cause identified: FM previously called `GET /user/repos`; DroidRunner instead enumerates `GET /user/installations` and then reads `GET /user/installations/{installation_id}/repositories` for each installation.
- FM's repository discovery now follows the installation-scoped API sequence. This is intended to show the repositories actually granted to the FM GitHub App, including private repositories selected in that installation.
- Results are deduplicated by `owner/name`; installation and repository pagination are bounded to 10 pages of 100 items each.
- Existing per-account encrypted access/refresh token storage and account identity verification remain in place. Repository discovery still runs with the selected account's token.
- This change is read-only. It does not add repository writes, workflow dispatch, runner registration, or Start/Stop controls.
- Verification pending: Android CI build, then on-device re-login/refresh and confirmation that a private repository selected in the FM Ecosystem Reader installation appears.
- Important: DroidRunner's source repository carries GPL-2.0. This FM change reproduces the installation-based API behavior independently; no DroidRunner source file was copied. Any future direct code reuse must preserve applicable licence and attribution requirements.


## GitHub authorization and repository-discovery audit — 20 December 2026

### Confirmed registration identity

- The existing GitHub OAuth App is named **`FM-Runner`**. Its Device Flow setting is enabled. Preserve this existing registration; do not create a replacement app or change its Client Secret as part of this investigation.
- **`FM-Runner` is an OAuth App, not a GitHub App.** The separate **`FM Ecosystem Reader`** registration is a GitHub App. These are two different registrations and their Client IDs, permissions, tokens, and installation grants must not be mixed.
- The existing `FM-Runner` Client ID is supplied to the Android build through the repository configuration/BuildConfig path. Device Flow uses the public Client ID; do not put a Client Secret in the APK, README, source, logs, or chat.
- Historical settings evidence records the repository URL as the OAuth App homepage/redirect value. Do not change registration settings without first checking the existing Developer Settings entry.

### What the current feature-branch code actually does

- `GitHubDeviceFlowClient.requestDeviceCode()` posts to `https://github.com/login/device/code` with `client_id`; the current request does **not** send an OAuth `scope` parameter.
- Token polling and refresh use `https://github.com/login/oauth/access_token`. The client supports access-token and refresh-token responses, and the app stores the session per account using Android Keystore AES-GCM encryption.
- Pending device authorization (device code, user code, verification URI, expiry, polling interval) is also encrypted for app-restart recovery.
- Identity lookup uses `GET /user`. Workflow and runner metadata methods use `GET /repos/{owner}/{repo}/actions/runs` and `GET /repos/{owner}/{repo}/actions/runners`. These methods are read-only.
- Repository discovery currently enumerates `GET /user/installations`, then `GET /user/installations/{installation_id}/repositories`, with bounded pagination and de-duplication. The code comments call this a GitHub App installation flow.

### Authorization mismatch — blocking verification

The existing `FM-Runner` OAuth App identity and the current installation-scoped repository implementation do not yet line up:

1. GitHub documents `/user/installations` and installation repository listing as GitHub App user-access-token endpoints. They are not a generic replacement for an OAuth App's `/user/repos` endpoint.
2. The current Device Flow request sends no `scope`. For an OAuth App, private-repository access depends on the authorized OAuth scopes; the current code does not explicitly request the `repo` scope.
3. Therefore, do **not** claim that private repositories are supported or that the installation-based migration is verified. A successful `/user` identity response alone does not prove repository access.
4. Do not assume the separate `FM Ecosystem Reader` GitHub App installation can be used with the `FM-Runner` OAuth App token. The registration and token types must match.

Official API references:
- [GitHub App installation endpoints](https://docs.github.com/en/rest/apps/installations) — documents installation-specific repository access.
- [OAuth App scopes](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/scopes-for-oauth-apps) — documents OAuth scope-based access, including the `repo` scope.
- [Differences between GitHub Apps and OAuth Apps](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/differences-between-github-apps-and-oauth-apps).

### Current status and next verification

- **Implemented in code:** Device Flow request/polling, refresh-token handling, encrypted per-account session storage, encrypted pending-flow recovery, identity lookup, and read-only metadata methods.
- **Present but not verified:** installation-scoped repository discovery and visibility of a known private repository.
- **Not implemented:** repository writes, workflow dispatch, runner registration, FM-owned runtime launch/supervision, job execution, and Start/Stop controls.
- **Next engineering task:** reconcile the configured OAuth App registration with the repository-discovery API design before changing permissions or code. Keep the existing registration intact while auditing. Then select and implement one coherent authorization model, add tests for the exact token/API combination, and verify on-device using a known private repository that the user is authorized to access.
- **Safety:** never paste Client Secret, access token, refresh token, device code, private key, or runner registration token into README, Git, screenshots, issues, or chat. Do not perform write operations or runner registration during this read-only authorization test.

This audit supersedes earlier README wording that called the configured `FM-Runner` OAuth App a GitHub App or treated installation-based repository discovery as already compatible. The API mismatch is recorded as an unresolved engineering issue, not as a completed fix.
