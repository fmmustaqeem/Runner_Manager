package com.fm.runnermanager.runnercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cryptographic fixtures adapted from DroidRunner's GPL-2.0
 * ManifestSignatureTest; see licenses/DroidRunner-GPL-2.0.txt.
 * No private signing key is included.
 */
class RuntimeManifestSignatureVerifierTest {
    private val manifest =
        """{"version":"runner-test","url":"https://example.com/runtime.tar.gz","sha256":"abc"}"""
            .toByteArray()
    private val signature =
        "MEUCIHGmFwoUiGqm4HiykXi6Smt9XHdiHRqtWRjzMB7dWx8XAiEAkDvjPUuz7DH5UiPHyMMm04Gcm19TY8Pv/BuZUoN1vDI="
    private val trustedKey =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEGG9zcB4RI2uBS7Y6tWokxlT7SOPL4LvLj854H8CvU1obd13uwKuHJ8pUlQT0s7VNzeT+CWQgg1Gr/2JkzDjmbA=="
    private val otherKey =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE+J5lEyjpYdarfwE58dn2vC9FmiJ/ibKaa/RF3upsCEIkLFHOsbpEsJsI6XcmGufqC+RHFGWmhsaaMdO+0vOLaQ=="

    @Test fun verifiesSignatureForExactManifestBytes() {
        // Fixture was signed for the source manifest; ensure the exact bytes are retained.
        val sourceManifest =
            """{"version":"runner-2.337.0-ubuntu-24.04.3","url":"https://example.com/b.tar.gz","sha256":"abc"}"""
                .toByteArray()
        assertEquals(
            RuntimeManifestSignatureVerifier.Result.Valid,
            RuntimeManifestSignatureVerifier.verify(sourceManifest, signature, trustedKey),
        )
    }

    @Test fun rejectsManifestTampering() {
        val sourceManifest =
            """{"version":"runner-2.337.0-ubuntu-24.04.3","url":"https://example.com/b.tar.gz","sha256":"abc"}"""
                .toByteArray()
        val tampered = String(sourceManifest).replace("example.com", "evil.example").toByteArray()
        assertTrue(
            RuntimeManifestSignatureVerifier.verify(tampered, signature, trustedKey)
                is RuntimeManifestSignatureVerifier.Result.Invalid,
        )
    }

    @Test fun rejectsSignatureFromUntrustedKey() {
        val sourceManifest =
            """{"version":"runner-2.337.0-ubuntu-24.04.3","url":"https://example.com/b.tar.gz","sha256":"abc"}"""
                .toByteArray()
        assertTrue(
            RuntimeManifestSignatureVerifier.verify(sourceManifest, signature, otherKey)
                is RuntimeManifestSignatureVerifier.Result.Invalid,
        )
    }

    @Test fun supportsPublicKeyRotation() {
        val sourceManifest =
            """{"version":"runner-2.337.0-ubuntu-24.04.3","url":"https://example.com/b.tar.gz","sha256":"abc"}"""
                .toByteArray()
        assertEquals(
            RuntimeManifestSignatureVerifier.Result.Valid,
            RuntimeManifestSignatureVerifier.verify(sourceManifest, signature, "$otherKey,$trustedKey"),
        )
    }

    @Test fun rejectsMissingSignatureWhenTrustKeyExists() {
        assertTrue(
            RuntimeManifestSignatureVerifier.verify(manifest, null, trustedKey)
                is RuntimeManifestSignatureVerifier.Result.Invalid,
        )
    }

    @Test fun rejectsMalformedSignature() {
        assertTrue(
            RuntimeManifestSignatureVerifier.verify(manifest, "not base64 !!", trustedKey)
                is RuntimeManifestSignatureVerifier.Result.Invalid,
        )
    }

    @Test fun emptyTrustStoreIsUnverifiableNotValid() {
        assertEquals(
            RuntimeManifestSignatureVerifier.Result.Unverifiable,
            RuntimeManifestSignatureVerifier.verify(manifest, signature, ""),
        )
    }
}
