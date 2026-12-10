package com.fm.runnermanager.runnercore

/**
 * Binds a parsed manifest's keyId to exactly one pinned public key and verifies
 * the original manifest bytes. Parsing is only used to select the key; callers
 * must use the returned manifest only when the result is Verified.
 */
object SignedRuntimeManifestVerifier {
    sealed interface Result {
        data class Verified(val manifest: RuntimeManifest) : Result
        data object Unverifiable : Result
        data class Rejected(val reason: String) : Result
    }

    fun verifyAndParse(
        manifestBytes: ByteArray,
        signatureBase64: String?,
        trustedKeysById: Map<String, String>,
    ): Result {
        val manifest = try {
            RuntimeManifest.parse(manifestBytes)
        } catch (error: IllegalArgumentException) {
            return Result.Rejected(error.message ?: "Runtime manifest is invalid")
        }

        val key = trustedKeysById[manifest.keyId] ?: return Result.Unverifiable
        return when (
            val verification = RuntimeManifestSignatureVerifier.verify(
                manifestBytes = manifestBytes,
                signatureBase64 = signatureBase64,
                trustedPublicKeysBase64 = key,
            )
        ) {
            RuntimeManifestSignatureVerifier.Result.Valid -> Result.Verified(manifest)
            RuntimeManifestSignatureVerifier.Result.Unverifiable -> Result.Unverifiable
            is RuntimeManifestSignatureVerifier.Result.Invalid ->
                Result.Rejected(verification.reason)
        }
    }
}
