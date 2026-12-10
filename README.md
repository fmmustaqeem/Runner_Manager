# FM Runner Manager

![FM Runner Manager project thumbnail](docs/fm-runner-manager-thumbnail.svg)

> Project-preview artwork only; it does not indicate that live runner connectivity or all planned features are implemented.

**Private, local-first Android app** for the eventual monitoring and management of self-hosted GitHub Actions runners on an Android device.

## Current foundation

- Four separately editable local account labels.
- Android version/API, supported ABI, internal storage, available RAM, and external-storage-state diagnostics.
- Copy diagnostics report to clipboard by explicit user action.
- Local metadata-only audit log for account-label changes and report copies.
- GitHub OAuth App Device Flow requests the broad `repo` scope (GitHub authorizes read/write repository access); current app code uses it only for identity, repository, workflow-run, and runner metadata reads. Private-repository visibility is implemented in the API client but still requires live device verification.
- Per-account OAuth tokens are encrypted at rest with an Android Keystore AES-256-GCM key and restored on app launch; plaintext tokens are not written to preferences or logs.
- No package installation, runner registration, workflow dispatch, or runner Start/Stop is implemented.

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

See [GITHUB-RUNNER-ADAPTER-DESIGN.md](docs/GITHUB-RUNNER-ADAPTER-DESIGN.md) for the proposed read-only GitHub adapter, per-account credential isolation, separate local DroidRunner control interface, policy enforcement gates, and acceptance criteria. This is design documentation only; no live GitHub connection or runner controls are enabled.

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

This remains a **foundation scaffold, not a production runner manager**. Debug APK builds were verified on feature branch `feat/live-runner-dashboard-v1-2026-10-14`, including run `38553960072` at commit `e823caa0637533766c229610e8ec85a969bdc62c`. A follow-up fail-closed policy correction is being built separately. Device installation/runtime testing is still pending. GitHub OAuth Device Flow and Android Keystore-backed encrypted token storage are implemented in the feature branch but still require live-device verification. Live runner registration/execution, package installation, and signed release APK verification remain unimplemented. Do not paste secrets into Issues, commits, or chat.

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
- A later supplied log (2026-12-10 01:48 UTC) shows the DroidRunner listener connected to GitHub, entered `Listening for Jobs`, and picked up `Build and test debug APK`. The corresponding Android Debug Build workflow run #36 was subsequently confirmed successful with a debug APK artifact uploaded. This verifies job dispatch/pickup and that specific debug build on the DroidRunner test setup; it does not prove that the FM Runner Manager app itself executes jobs, nor that arbitrary workflows are Android/PRoot-compatible.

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



### DroidRunner core integration — 2026-12-09

An isolated first source slice has now been ported on branch `feat/droidrunner-core-integration-2026-12-09` from `fmmustaqeem/DroidRunner` into `com.fm.runnermanager.runnercore`:

- `RestartPolicy.kt` — bounded listener restart backoff and recoverable connection notices.
- `SessionConflict.kt` — detects the duplicate-runner-session condition and defines its bounded recovery patience.
- `BootGapPolicy.kt` — records and describes unattended boot gaps without Android service side effects.
- `RunnerConfig.kt` — repository/organization target model, credential-source enum, and basic validation.
- `licenses/DroidRunner-GPL-2.0.txt` — preserves the source project's GPL-2.0 licence text.

The Kotlin source files retain their policy logic and carry an adaptation/provenance header; their package was relocated so they do not replace or collide with the existing FM dashboard. The existing application ID, namespace, MainActivity, manifest, signing configuration, and DroidRunner installation are unchanged.

**Integration status: source slice committed to the feature branch; pure-policy unit tests are being added. It is not yet wired to the dashboard or Android service.** No runner registration, listener start/stop, runtime installation, or job execution is enabled by this change. Build/test verification and the remaining service/runtime dependency audit are still required before a PR can be considered ready.


### Runner Core expansion — 2026-12-09

The isolated policy layer now also includes:

- `AdmissionPolicy.kt` — battery, mains-power, thermal and free-storage admission decisions; ordinary constraints require three consecutive samples, while critical heat is urgent.
- `SupervisorStep.kt` — pure supervisor action ordering, including waiting for an active job on ordinary holds and immediate stop for urgent thermal conditions.
- `ListenerExit` — distinguishes deliberate policy/service stops from actual listener failures.
- `AlertPolicy.kt` — thresholded, latched alerts for listener, registration and sign-in failure streaks.

These files contain policy decisions only. Android preference persistence, device sensors, process management, notifications, runtime installation and GitHub API side effects are intentionally not part of this source slice. The JVM test suite now covers seven policy/configuration cases. CI has not yet reported a run for this branch, so tests remain **added but not verified by GitHub Actions**.

### FM adapter contract layer — 2026-12-09

A second, FM-owned integration slice now defines the boundaries needed before Android side effects are connected:

- `RuntimeInstallerPort` — inspect/install runtime; concrete implementation must verify integrity and stage/rollback.
- `RunnerRegistrationPort` — inspect/register/unregister per account; credentials are represented by a non-secret Keystore handle, never token text.
- `RunnerEnginePort` — observable runner process lifecycle contract.
- `RunnerStartGate` — fail-closed preflight requiring a valid account slot, matching account-specific registration, a fresh two-minute start confirmation, installed and integrity-verified runtime, and no existing or stopping listener.
- `RunnerController` — orchestrates runtime, registration and engine inspections; refuses to submit a start request if any inspection fails; never treats a submitted command as proof that the listener is online.

The JVM suite now contains 22 tests: seven policy tests, eleven start-gate tests, and four controller orchestration tests. They have now been executed in hosted CI; see the latest verification note below. The ports are interfaces only: no Android foreground service, process execution, runtime installer, GitHub registration API, or runner job execution has been wired. DroidRunner's Android service was inspected and deliberately not copied wholesale because it is tightly coupled to its own notifications, watchdog, device agent, status store, sensors and runtime implementation. Next integration work must implement and test these adapters one at a time.


### Hosted CI path — 2026-12-09

A separate `.github/workflows/runner-manager-core-ci.yml` workflow now targets GitHub-hosted Ubuntu runners. It installs Java 17, Gradle 8.9 and Android SDK platform/build-tools 35, then runs `:app:testDebugUnitTest` and `:app:assembleDebug`. It does not use secrets and does not replace the existing ARM64 self-hosted debug workflow. The repository currently has no Gradle Wrapper; this workflow invokes the pinned Gradle 8.9 installation directly. The workflow has run; its first SDK setup issue was corrected, and the next run reached unit tests.


### Hosted CI first-run correction — 2026-12-09

The first hosted run (#4, [job log](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48199439520)) stopped during Android SDK setup, before Gradle, JVM tests, or APK compilation. The setup action's default package list included the obsolete SDK package `tools`; Google's current SDK repository no longer provides it. The workflow now explicitly requests `platform-tools` from the setup action, then installs the required API 35 platform and build-tools packages in the next step. **Run #6** passed SDK setup and compiled production and test Kotlin sources, then ran all 22 tests. Twenty-one passed; `refusesSecondListener` failed because its expected denial text was stale (`Runner is already active`) while the gate correctly returned `Runner is already active or stopping`. The test assertion is being aligned with the gate's existing fail-closed behavior; no production policy change is intended. The APK assembly step did not run because the test task failed.


### Hosted CI run #6 — test assertion correction — 2026-12-09

Run #6: [GitHub Actions](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48199880329). Android SDK setup, Gradle startup, Android resource/manifest processing, production Kotlin compilation, and test Kotlin compilation succeeded. The test task executed all 22 tests: 21 passed and one failed due only to an outdated expected message in `RunnerStartGateTest.refusesSecondListener`. The gate already denies a second listener with the more precise message "Runner is already active or stopping". The test expectation is updated to match that existing policy. No production logic is weakened or changed. A fresh CI run is required; APK assembly remains unverified until tests pass.


### Hosted CI run #7 — PASS — 2026-12-09

The corrected feature-branch commit was verified by hosted CI run [#7](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48200308258) (run ID 48200308258). The complete job **JVM tests and Android debug build** finished with conclusion **success**. All workflow steps completed successfully: checkout, Java 17 setup, Gradle 8.9 setup, Android SDK setup, required SDK package installation, JVM unit tests, Android debug APK assembly, and APK artifact upload. This verifies the 22-test JVM suite and debug APK build in hosted CI. It does **not** verify installation on the user's phone, release signing, live runner registration/listening, or successful execution of a GitHub Actions job. PR #2 remains draft and unmerged; Android/process adapters are still not wired to live runner operations.


### Runtime layout and signature verification — 2026-12-09

The Android runtime-layout probe and read-only inspector are now covered by hosted CI run [#11](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48201510219), which completed successfully: JVM tests, Android debug APK assembly, and artifact upload all passed.

A new FM-owned `RuntimeManifestSignatureVerifier` adds detached ECDSA P-256 / SHA-256 verification over the exact manifest bytes, accepts a comma-separated set of trusted X.509 EC public keys for controlled key rotation, rejects missing/malformed/untrusted signatures and modified manifest bytes, and reports an empty trust store as **Unverifiable** (never Valid). Its test fixtures are attributed to DroidRunner's GPL-2.0 test source; no private signing key is included.

**Important integration boundary:** no FM production trusted public key has been provisioned yet, no signed runtime manifest is currently published by FM, and the verifier is not yet wired into the Android inspector or installer. Therefore the Android inspector continues to report `integrityVerified=false`, and the Runner Start Gate remains closed. This change does not enable downloads, extraction, installation, registration, process execution, or job execution.


### Upgradeable app foundation — 2026-12-09

The Android update identity is fixed as `applicationId = com.fm.runnermanager` and namespace `com.fm.runnermanager`. The app already uses private, named SharedPreferences stores for account labels, activity history, audit metadata, and local policy settings; Android preserves these during a compatible in-place APK update. GitHub OAuth access tokens are stored as per-account AES-256-GCM ciphertext using an Android Keystore key; session restoration still requires live-device verification.

The app Gradle configuration now supports release version overrides (`appVersionCode` / `appVersionName`, or matching environment variables) and external release signing inputs. Release artifact tasks fail closed if the signing keystore and all required credentials are not supplied. No keystore, private key, or password is committed. The four required release-signing Actions secrets have now been provisioned, and the manually dispatched signed-release workflow is configured. Their secret values remain hidden and have not been independently verified. The repository variable `FM_EXPECTED_CERT_SHA256` stores the expected public certificate fingerprint; the workflow now checks the built APK against it. A signed APK has not yet been built or verified.

See [Upgradeable Android releases](docs/UPGRADABLE-RELEASES.md) for signing, versioning, data-preservation rules, runtime separation, and the required real-device upgrade acceptance test.

**Status:** stable package identity and release-signing/version configuration are being established; no signed baseline APK or real-device in-place upgrade has yet been verified. Do not uninstall the installed app as part of an upgrade test.


### Upgradeable build verification — 2026-12-09

CI run [#18](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48203059924) passed the JVM tests, Android debug APK assembly, and artifact upload for the initial upgradeable Gradle foundation. The next CI revision adds two explicit regression checks: (1) build a debug APK with versionCode 2/versionName 0.2.0 and inspect the APK manifest, and (2) prove a release build is rejected with the expected fail-closed signing error when the FM keystore is absent.

Persistent local preference stores currently used by the app are `local_account_aliases`, `local_activity_history`, `local_audit_metadata`, and `local_runner_policy`. Keep their names and existing keys stable. GitHub tokens are encrypted in the `encrypted_github_sessions` preference store; account/repository selection and metadata caches remain in-memory unless separately persisted. Same-key in-place update preservation still requires a signed real-device acceptance test.


### FM release certificate pinning — 2026-12-09

The repository variable `FM_EXPECTED_CERT_SHA256` has been added with the FM Runner Manager release certificate fingerprint. The manual signed-release workflow now:

- Fails if the expected fingerprint variable is missing or malformed.
- Verifies the APK signature with Android `apksigner`.
- Extracts the APK signer certificate SHA-256 digest and compares it with the configured fingerprint.
- Fails the release if the certificate does not match.

The workflow and documentation change is on `feat/droidrunner-core-integration-2026-12-09` (commit `2600e1a8d8c818cabcbfe2808c9bf9110dfb61de` for the workflow; follow-up documentation commits are on the same branch). The ordinary hosted CI workflow must pass after these edits. The signed-release workflow has **not** been dispatched; no signed APK has been produced. The expected fingerprint comparison is implemented but still needs CI/workflow execution evidence. PR #2 remains unmerged.


### Certificate-pinning workflow CI — 2026-12-09

After adding the APK signer-certificate SHA-256 comparison, hosted Core CI run [#34](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48277988265) completed successfully on commit `bee483d722929c186cc7fa88ff72e36d6836ae33`. All 23 reported job steps succeeded, including all JVM unit tests, Android debug APK assembly, version-override verification, release-signing fail-closed verification, and debug artifact upload.

This CI run verifies the ordinary core workflow and repository commit; it does **not** execute the manual signed-release workflow or prove the expected fingerprint against a signed APK. The signed-release workflow remains un-dispatched pending explicit approval. No signed APK or device upgrade test is claimed.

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


### Single-listener lease foundation — 2026-12-10

A process-level exclusivity primitive has been added in `RunnerInstanceLease.kt`:

- Uses an OS-backed exclusive file lock, so a second process or overlapping in-process listener cannot acquire the same account-slot/runner-name lease.
- The operating system releases the lock if the owning process exits or is force-killed; the persistent lock file contains no token or other credential.
- Account slots are isolated, runner names are hashed for lock-file naming, and invalid slot/name input is rejected.
- JVM tests cover duplicate acquisition, release/reacquisition, account-slot isolation, and invalid input.

**Integration boundary:** this is a tested building block, not yet connected to a concrete Android foreground service or runner process adapter. The engine must acquire the lease before spawning a listener and hold it until the listener and its streams have fully exited. It does not register a runner, create a runtime, or execute a GitHub Actions job. The test count is now 25 expected cases; the new tests require a fresh hosted CI run before being marked verified.


### FM runner engine lease adapter — 2026-12-10

Added `LeasedRunnerEngine.kt`, which implements the existing `RunnerEnginePort` contract and:

- Requires a matching, recent explicit start/stop confirmation at the adapter boundary.
- Acquires the OS-backed per-account runner lease before delegating process start.
- Retains the lease while the process reports STARTING, LISTENING, BUSY, or STOPPING.
- Releases it only after the process explicitly reports STOPPED; uncertain or FAILED states retain the lease until explicit stop/reconciliation.
- Fails closed if a process appears active but this app process does not own its lease.

A `RunnerProcessPort` boundary and JVM fake tests are included. **No production Android/PRoot process launcher or foreground service is connected yet.** The adapter deliberately cannot start a real listener until that separately verified process implementation is supplied. Android UI controls remain disabled.

### Core CI verification — 2026-12-10 (Run #77)

- **CI result: PASS.** [Runner Manager Core CI #77](https://github.com/fmmustaqeem/Runner_Manager/actions/runs/48618680052) completed successfully for the README evidence update commit.
- JVM unit tests passed; Android debug APK assembly passed; version override verification passed; the release build's missing-signing-key fail-closed test passed; debug APK artifact upload passed.
- Uploaded artifact: `runner-manager-debug-ci`; size 917,622 bytes; artifact ID 16440141042. This is a **debug CI artifact**, not a signed release APK.
- This validates the current JVM policy/test suite and Android debug build pipeline only. It does not implement or verify FM's PRoot runtime, Android foreground service, runner registration, live listener, or independent job execution.

### Android ARM64 runtime plan — 2026-12-10

A dedicated engineering specification is now available at [docs/ANDROID-ARM64-RUNTIME-PLAN.md](docs/ANDROID-ARM64-RUNTIME-PLAN.md). It defines upstream Linux ARM64 runner pinning, signed-manifest fields, archive SHA-256 verification, safe staged extraction, atomic activation/rollback, Android/PRoot device acceptance tests, and the fail-closed gates before Start can be enabled.

This is a design milestone only. No FM runtime archive has been bundled or installed, no trusted FM runtime signing key has been provisioned in the app, and no production Android foreground-service/process adapter exists yet.

### Runtime manifest parser and signature binding — 2026-12-10

Implemented the first Kotlin runtime-metadata verification layer:

- `RuntimeManifest` parses a strict schema-v1 flat JSON manifest with required-field equality, duplicate-key rejection, bounded input size, HTTPS-only archive URLs, safe archive filenames, ARM64-only architecture, bounded archive size, SHA-256 format validation, positive minimum app version, UTC timestamp format, and key ID validation.
- `SignedRuntimeManifestVerifier` selects exactly the trusted public key named by `keyId`, then verifies the original unmodified manifest bytes with the existing ECDSA/SHA-256 verifier. Unknown key IDs remain UNVERIFIABLE; malformed/tampered manifests are rejected.
- Added JVM tests for valid parsing, URL and path rejection, unsupported architecture/schema, malformed digest, duplicate keys, trailing JSON, input size bounds, key selection, unknown keys, and signature tampering.

**Verification status: implementation and tests added, but this commit has not yet been confirmed by a fresh CI run.** No trusted production FM public key is provisioned, no runtime archive is published, and no installer or execution path is connected. Runtime remains fail-closed.

### Runtime archive integrity verification — 2026-12-10

Added `RuntimeArchiveDigestVerifier`, which streams the archive through SHA-256 without loading the full archive into memory. It enforces a bounded expected size, aborts if the stream exceeds the declared size, rejects truncated content, validates the expected digest format, and compares the computed digest using a constant-time byte comparison. JVM tests cover matching content, digest mismatch, truncation, oversize input, malformed digest, and invalid size.

A push-triggered Android Debug Build #58 is pending for commit `d972db6`; this is not yet a passing CI result. The separate Core CI workflow has not been confirmed for this commit. No archive is downloaded or installed, and runtime execution remains disabled pending trusted production keys, installer hardening, and device acceptance tests.

### TAR extraction safety policy foundation — 2026-12-10

Added `SafeTarEntryPolicy` and JVM tests. The policy rejects absolute paths, traversal components, backslashes, control characters, symbolic/hard links, devices, FIFOs, unknown entry types, non-empty directory entries, oversized files, and paths that escape the staging root or cross a pre-existing symlink. This is a validation foundation only: a TAR/GZIP parser and actual extraction/rollback are not yet implemented, so no archive is extracted.

Core CI #102 (run ID `48622297756`) is currently in progress on the latest branch commit; the previous Core CI #96 and Debug Build #58 were cancelled before completion. Do not treat either cancelled run as a test result.

Follow-up hardening: the path policy also rejects drive-qualified paths such as `C:/...` and re-validates paths at the staging resolver boundary (commit `705dc3a`). Core CI #102 was cancelled during Gradle setup before JVM tests ran; the subsequent path-hardening commit has no confirmed CI run yet. No extraction or installer is active.
