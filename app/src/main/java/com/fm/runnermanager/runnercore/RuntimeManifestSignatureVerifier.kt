package com.fm.runnermanager.runnercore

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Verifies the exact bytes of an FM runtime manifest using build-pinned
 * ECDSA P-256 public keys. The manifest's archive digest alone is not an
 * origin guarantee; this signature check must pass before runtime execution.
 *
 * An empty trusted-key set is explicitly UNVERIFIABLE, never trusted.
 * Public keys are configuration, not secrets. Private signing keys must
 * remain outside this repository and outside the Android application.
 */
object RuntimeManifestSignatureVerifier {
    sealed interface Result {
        data object Valid : Result
        data object Unverifiable : Result
        data class Invalid(val reason: String) : Result
    }

    /**
     * @param manifestBytes exact downloaded manifest bytes; do not re-serialize.
     * @param signatureBase64 detached signature text.
     * @param trustedPublicKeysBase64 comma-separated X.509 EC public keys.
     */
    fun verify(
        manifestBytes: ByteArray,
        signatureBase64: String?,
        trustedPublicKeysBase64: String,
    ): Result {
        val keys = trustedPublicKeysBase64.split(",")
            .map(String::trim)
            .filter(String::isNotEmpty)
        if (keys.isEmpty()) return Result.Unverifiable

        if (signatureBase64.isNullOrBlank()) {
            return Result.Invalid("Runtime manifest signature is missing")
        }
        val signatureBytes = runCatching {
            Base64.getMimeDecoder().decode(signatureBase64.trim())
        }.getOrNull() ?: return Result.Invalid("Runtime manifest signature is not valid Base64")

        val valid = keys.any { encodedKey ->
            runCatching {
                val keyBytes = Base64.getMimeDecoder().decode(encodedKey)
                val publicKey = KeyFactory.getInstance("EC")
                    .generatePublic(X509EncodedKeySpec(keyBytes))
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(publicKey)
                    update(manifestBytes)
                    verify(signatureBytes)
                }
            }.getOrDefault(false)
        }
        return if (valid) Result.Valid
        else Result.Invalid("Runtime manifest signature does not match a trusted FM key")
    }
}
