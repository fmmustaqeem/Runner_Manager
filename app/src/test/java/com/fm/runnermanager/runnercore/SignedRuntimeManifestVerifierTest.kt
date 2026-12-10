package com.fm.runnermanager.runnercore

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignedRuntimeManifestVerifierTest {
    private val bytes = """
        {"schemaVersion":1,"runtimeId":"fm-actions-runner-linux-arm64-proot",
        "runtimeVersion":"0.1.0","upstreamRunnerVersion":"2.337.0",
        "architecture":"arm64-v8a","userland":"ubuntu-24.04-arm64-proot-profile-1",
        "archiveFileName":"runner-arm64.tar.gz",
        "archiveUrl":"https://example.com/runner-arm64.tar.gz",
        "archiveSizeBytes":123456789,
        "archiveSha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","minimumAppVersionCode":1,
        "createdAt":"2026-12-10T18:00:00Z","keyId":"test-key"}
    """.trimIndent().toByteArray()

    private fun signedFixture(): Pair<String, String> {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val pair = generator.generateKeyPair()
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(bytes)
        return Base64.getEncoder().encodeToString(pair.public.encoded) to
            Base64.getEncoder().encodeToString(signer.sign())
    }

    @Test fun verifiesExactBytesUsingManifestKeyId() {
        val (publicKey, signature) = signedFixture()
        val result = SignedRuntimeManifestVerifier.verifyAndParse(
            bytes, signature, mapOf("test-key" to publicKey),
        )
        assertTrue(result is SignedRuntimeManifestVerifier.Result.Verified)
    }

    @Test fun unknownKeyIdIsUnverifiable() {
        val (_, signature) = signedFixture()
        assertEquals(
            SignedRuntimeManifestVerifier.Result.Unverifiable,
            SignedRuntimeManifestVerifier.verifyAndParse(bytes, signature, emptyMap()),
        )
    }

    @Test fun modifiedManifestIsRejected() {
        val (publicKey, signature) = signedFixture()
        val changed = String(bytes).replace("example.com", "evil.example").toByteArray()
        assertTrue(
            SignedRuntimeManifestVerifier.verifyAndParse(
                changed, signature, mapOf("test-key" to publicKey),
            ) is SignedRuntimeManifestVerifier.Result.Rejected,
        )
    }

    @Test fun malformedManifestIsRejectedBeforeTrustingIt() {
        assertTrue(
            SignedRuntimeManifestVerifier.verifyAndParse(
                "{}".toByteArray(), "anything", emptyMap(),
            ) is SignedRuntimeManifestVerifier.Result.Rejected,
        )
    }
}
