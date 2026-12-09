# Upgradeable Android releases

## Identity that must remain stable

- Android application ID: `com.fm.runnermanager`
- Gradle namespace: `com.fm.runnermanager`
- Release signing certificate: one FM-controlled key lineage, retained securely outside Git.
- Android `versionCode`: strictly increases for every published upgrade.
- `versionName`: human-readable release label; it does not determine Android update compatibility.

Do not change the application ID or replace the release signing identity after the first public/device release. A different application ID installs as a separate app; a different signing certificate is rejected as an update unless a supported signing-key rotation lineage is deliberately configured.

## Release signing inputs

The Gradle release build reads these environment variables:

- `FM_RELEASE_STORE_FILE`: path to the keystore file on the build machine.
- `FM_RELEASE_STORE_PASSWORD`
- `FM_RELEASE_KEY_ALIAS`
- `FM_RELEASE_KEY_PASSWORD`

The keystore itself and all passwords must remain outside the repository. For GitHub Actions, the keystore is stored as the protected `FM_RELEASE_KEYSTORE_BASE64` Actions secret and materialized into a temporary runner file during the manually dispatched release workflow; the store password, key alias, and key password are separate Actions secrets. Never expose signing secrets to workflows triggered by fork pull requests. The four required repository secrets have been provisioned in GitHub, but their hidden values cannot be independently inspected from the settings page. The public certificate fingerprint is stored separately as the repository variable `FM_EXPECTED_CERT_SHA256`; the signed-release workflow compares the built APK's certificate SHA-256 against this value and fails closed on a missing or mismatched fingerprint.

A release task fails closed when signing inputs are missing or the keystore path does not exist. Debug CI builds do not require signing secrets.

## Versioning

Override the defaults at build time:

- `-PappVersionCode=2`
- `-PappVersionName=0.2.0`

or use `APP_VERSION_CODE` and `APP_VERSION_NAME` environment variables. The version code must be a positive integer and must be greater than the code of every release already distributed to users. Never reset it for a hotfix. CI now builds with an override and inspects the resulting APK manifest, and separately verifies that `assembleRelease` fails with the explicit missing-signing error when no keystore is configured.

## Data and runtime preservation

Android preserves the app's private data when an APK is installed as an in-place update with the same application ID and compatible signing certificate. Uninstalling the app, clearing app data, or changing to a different application ID is not an upgrade and can remove local data.

The current app stores local data in these exact private SharedPreferences files: `local_account_aliases` (keys include `account_ids` and `account_alias_<slot>`, plus `php_lint_status`), `local_activity_history` (`entries`), `local_audit_metadata` (`entries`), and `local_runner_policy` (policy-specific boolean/integer keys). Keep these file names and existing keys stable across updates. Add explicit, tested migrations before changing their schemas. The selected account/repository and GitHub token/repository caches are currently in-memory and are not durable across process death. GitHub access tokens are currently memory-only and therefore require reconnecting after process/app restart; do not imply they survive upgrades.

The Android runtime must be versioned and managed separately from the APK. A manager update must not delete or overwrite an installed runtime as a side effect. Runtime updates need staging, signature and archive-hash verification, an atomic activation step, and rollback to the last known-good runtime. Runtime installation/upgrade is not implemented yet.

## Required release acceptance test

A release is not called upgradeable until all of these pass on a real supported device:

1. Install a signed baseline APK.
2. Create account labels and local history/audit entries.
3. Install a newer APK with the same application ID and same signing certificate, without uninstalling.
4. Confirm Android accepts the update and the version code increases.
5. Confirm account labels, history, audit metadata, and policy settings remain.
6. Confirm runtime directory and registration are unchanged (once those features exist).
7. Launch the app, inspect logs, and record the result in the README.

Until this device test passes, the project status is **upgrade-ready build configuration in progress; real-device upgrade not yet verified**.
