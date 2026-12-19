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

## Current state

- Signed manifest verification: implemented with ECDSA P-256 / SHA-256.
- SHA-256 and compressed-size verification: implemented.
- HTTPS resumable download with redirect downgrade protection and free-space preflight: implemented.
- Safe tar.gz extraction with executable-bit and in-root symlink handling: implemented; needs Android/device tests.
- Staging, payload validation, previous-runtime backup and activation rollback: implemented.
- Runtime manager and dashboard Install/Update control: wired; requires configured release URLs and public key.
- Ubuntu rootfs archive: **not yet built or published**.
- Android ARM64 PRoot binaries in `app/src/main/jniLibs/arm64-v8a`: **not yet built or packaged**.
- Public signing key: **not yet configured**.
- Runtime download/install UI wiring: **not yet connected**.
- No APK or device verification for this feature yet.

## PRoot build and licensing gate

The Android PRoot executable and loaders must be built for ARM64 with the Android NDK and packaged as native libraries, not extracted into ordinary app data and executed from there. The selected PRoot fork and talloc dependency carry their own GPL/LGPL obligations. Before importing or adapting DroidRunner's build scripts or source, preserve all required notices, source references, and corresponding-source obligations; do not copy its files without carrying the applicable license terms.
