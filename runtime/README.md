# FM Ubuntu ARM64 Runtime Bundle

## Bundle contract

The installer expects a gzip-compressed POSIX tar archive with this top-level layout:

- `rootfs/` — Ubuntu 24.04 ARM64 filesystem, including `usr/bin/env` and `bin/bash`.
- `home/runner/` — persistent runtime home template.

The installer preserves executable bits and in-root symlinks. It rejects path traversal, duplicate archive paths, unsupported special files, symlinks that resolve outside the staged runtime, archive hash mismatches, invalid signatures, unsupported architectures, and extraction beyond the signed size cap.

The archive is staged under the same parent as the active runtime. Only after extraction and payload validation does activation rename the previous runtime to a rollback directory and atomically move the staged runtime into place. The signed monotonic `versionCode` prevents an older signed runtime from silently replacing a newer installed version.

## Signed manifest

The manifest is UTF-8 text. Its exact bytes are signed with ECDSA P-256 / SHA-256. The fields and order emitted by the helper are:

```text
version=0.1.0
versionCode=1
architecture=aarch64
sha256=<64 lowercase hex characters>
sizeBytes=<compressed archive byte length>
maxExtractedBytes=<maximum expanded bytes>
```

Generate a private signing key outside the repository and protect it as a release secret. For example:

```bash
openssl ecparam -name prime256v1 -genkey -noout -out fm-runtime-signing-private.pem
chmod 600 fm-runtime-signing-private.pem
```

Generate a manifest and detached signature:

```bash
bash runtime/create-signed-manifest.sh 0.1.0 1 ubuntu-arm64.tar.gz fm-runtime-signing-private.pem 3221225472
```

The helper writes `.manifest` and `.manifest.sig.b64` beside the archive and prints the corresponding public key. Configure only that public key in the app. Never commit the private key or upload it as an ordinary repository file.

## Current implementation status

- Signed manifest verification: implemented with ECDSA P-256 / SHA-256.
- SHA-256 and compressed-size verification: implemented.
- HTTPS resumable download with redirect downgrade protection and free-space preflight: implemented.
- Safe tar.gz extraction with executable-bit and in-root symlink handling: implemented; Android/device tests pending.
- Staging, payload validation, previous-runtime backup and activation rollback: implemented; failure-injection tests pending.
- Runtime manager and dashboard Install/Update control: wired; requires configured release URLs and public key.
- FM Terminal screen and process-scoped line-mode Bash bridge: wired; requires a working rootfs and PRoot payload.
- Ubuntu rootfs archive: **not yet built or published**.
- Android ARM64 PRoot executable and 64-bit loader in `app/src/main/jniLibs/arm64-v8a`: **not yet built or packaged**. The 32-bit guest loader is optional for the ARM64-only Ubuntu shell; if it is absent, 32-bit guest binaries will not be supported.
- PRoot source candidate `termux/proot` tag `v5.1.107.105`, talloc candidate `2.5.0`, and libandroid-shmem candidate `0.7` are recorded with source archive SHA-256 values in `THIRD_PARTY_NOTICES.md`; exact archive verification, source-level license audit, build recipe, and binary hashes: **not yet completed**.
- Public runtime signing key and HTTPS release URLs: **not yet configured**.
- Android build, APK installation, and ZTE device runtime verification: **not yet passed for this feature**.

## PRoot integration and licensing

The user has explicitly approved inclusion of PRoot under its applicable GPL terms. Proceed with an ARM64 Android build from a pinned source revision; do not use an unverified third-party prebuilt binary.

Source-level findings so far:

- PRoot's pinned `COPYING` contains GPL-2.0; Termux's recipe identifies `v5.1.107.105` and its source archive hash.
- The inspected Termux talloc recipe builds and installs a static `libtalloc.a`; do not assume a shared `libtalloc.so` exists. The final build must settle the linkage model and retain LGPL-3.0-or-later source/relinking materials required by that model.
- `libandroid-shmem` v0.7 has a BSD-3-Clause `LICENSE`.
- The talloc library headers identify LGPL-3.0-or-later, while Termux package metadata says GPL-3.0. Inspect the exact source files compiled into the library and package inventory before release.
- PRoot issue #436 reports an accept/ppoll stall on Android 16 ARM64, reproduced by the reporter on v5.1.107.105. FM's target is Android 13/API 33; applicability is unknown and requires a target-device concurrent loopback test.

Before packaging any PRoot or loader binary:

1. Download each pinned archive and independently verify its SHA-256; record the exact source commit/tag and all local patches.
2. Inspect the full talloc source file/license inventory and settle a replaceable shared-library vs static-linkage model.
3. Keep corresponding source, build scripts, patches, copyright notices, license texts, and relinking/replacement materials required by the selected license model available to APK recipients.
4. Record FM modifications separately. Do not copy DroidRunner files without their original copyright and GPL notices.
5. Build reproducibly in CI, run `file`, `readelf`, and device smoke checks, including concurrent loopback networking, and compare produced hashes with the release manifest.

An Android build-script project was reviewed as a possible recipe. Its MIT license is separate from PRoot's GPL license and talloc's LGPL license. Its currently documented dependency versions are old, so do not adopt its binaries or version pins without a fresh compatibility and security review.

## Runtime release configuration

The FM Terminal bridge requires the ARM64 PRoot executable and its 64-bit loader. A 32-bit guest loader is optional: if packaged, PRoot may support armhf guests; if absent, the 64-bit Ubuntu shell must still start. The bridge no longer blocks startup solely because the optional 32-bit loader is missing.

The app reads these build-time values:

- `FM_RUNTIME_SIGNING_PUBLIC_KEY`
- `FM_RUNTIME_MANIFEST_URL`
- `FM_RUNTIME_SIGNATURE_URL`
- `FM_RUNTIME_ARCHIVE_URL`

The public key may be embedded in the APK. The private signing key must remain outside the repository and must never be placed in the APK, runtime archive, logs, or ordinary GitHub variables.

## Device acceptance gate

On the ZTE Z2352N (Android 13 / API 33 / arm64-v8a), verify cold install, first runtime download, signature/hash rejection, interrupted download resume, low-storage refusal, safe extraction, app restart, app switching, terminal commands, stop/restart, update, and rollback. Until those tests pass, the runtime remains **not device-verified**.
