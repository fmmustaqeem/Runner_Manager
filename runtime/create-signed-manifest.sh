#!/usr/bin/env bash
set -euo pipefail
if [[ $# -ne 5 ]]; then
  echo "Usage: $0 <version> <version-code> <ubuntu-arm64.tar.gz> <ec-private-key.pem> <max-extracted-bytes>" >&2
  exit 2
fi
version="$1"
version_code="$2"
archive="$3"
private_key="$4"
max_extracted="$5"
[[ "$version" =~ ^[0-9A-Za-z][0-9A-Za-z._+-]{0,63}$ ]] || { echo "Invalid runtime version." >&2; exit 2; }
[[ "$version_code" =~ ^[0-9]+$ ]] && (( version_code > 0 )) || { echo "Invalid version code." >&2; exit 2; }
[[ -s "$archive" ]] || { echo "Runtime archive is missing or empty." >&2; exit 2; }
[[ -s "$private_key" ]] || { echo "Signing key is missing or empty." >&2; exit 2; }
[[ "$max_extracted" =~ ^[0-9]+$ ]] || { echo "Invalid extracted-size limit." >&2; exit 2; }
(( max_extracted > 0 && max_extracted <= 8589934592 )) || { echo "Extracted-size limit must be 1 byte to 8 GiB." >&2; exit 2; }
archive_bytes="$(wc -c < "$archive" | tr -d ' ')"
archive_sha256="$(sha256sum "$archive" | awk '{print $1}')"
manifest="$archive.manifest"
signature="$archive.manifest.sig.b64"
umask 077
{
  printf 'version=%s\n' "$version"
  printf 'versionCode=%s\n' "$version_code"
  printf 'architecture=aarch64\n'
  printf 'sha256=%s\n' "$archive_sha256"
  printf 'sizeBytes=%s\n' "$archive_bytes"
  printf 'maxExtractedBytes=%s\n' "$max_extracted"
} > "$manifest"
openssl dgst -sha256 -sign "$private_key" -out "$signature.der" "$manifest"
base64 < "$signature.der" | tr -d '\n' > "$signature"
rm -f "$signature.der"
chmod 600 "$manifest" "$signature"
echo "Manifest: $manifest"
echo "Signature: $signature"
echo "Public key (configure this PEM in the app build):"
openssl pkey -in "$private_key" -pubout
