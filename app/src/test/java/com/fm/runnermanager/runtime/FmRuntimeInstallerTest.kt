package com.fm.runnermanager.runtime

import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.PrivateKey
import java.util.Base64
import java.security.MessageDigest

class FmRuntimeInstallerTest {
    private data class Fixture(
        val archive: File,
        val manifest: String,
        val publicKeyPem: String,
        val signature: String,
        val signingKey: PrivateKey,
    )

    private fun sign(manifest: String, key: PrivateKey): String {
        val signer = Signature.getInstance("SHA256withECDSA").apply {
            initSign(key)
            update(manifest.toByteArray(Charsets.UTF_8))
        }
        return Base64.getEncoder().encodeToString(signer.sign())
    }

    private fun fixture(): Fixture {
        val archive = File.createTempFile("fm-runtime-test", ".tar")
        archive.writeBytes("not-a-real-tar".toByteArray())
        val hash = MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
            .joinToString("") { "%02x".format(it) }
        val manifest = listOf(
            "version=0.0.1-test",
            "versionCode=1",
            "architecture=aarch64",
            "sha256=" + hash,
            "sizeBytes=" + archive.length(),
            "maxExtractedBytes=1048576",
        ).joinToString("\n") + "\n"
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val signature = sign(manifest, pair.private)
        val publicKey = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pair.public.encoded)
        val pem = "-----BEGIN PUBLIC KEY-----\n" + publicKey + "\n-----END PUBLIC KEY-----"
        return Fixture(archive, manifest, pem, signature, pair.private)
    }

    @Test
    fun rejectsManifestTamperingBeforeExtraction() {
        val test = fixture()
        val installer = FmRuntimeInstaller(File(test.archive.parentFile, "active-runtime"), test.publicKeyPem)
        val alteredManifest = test.manifest.replace("0.0.1-test", "0.0.2-test")
        try {
            val error = assertThrows(IllegalArgumentException::class.java) {
                installer.install(test.archive, alteredManifest.toByteArray(Charsets.UTF_8), test.signature)
            }
            assertTrue(error.message.orEmpty().contains("signature"))
        } finally {
            test.archive.delete()
        }
    }

    @Test
    fun rejectsUnsupportedRuntimeArchitecture() {
        val test = fixture()
        val installer = FmRuntimeInstaller(File(test.archive.parentFile, "active-runtime"), test.publicKeyPem)
        val alteredManifest = test.manifest.replace("architecture=aarch64", "architecture=armv7")
        val alteredSignature = sign(alteredManifest, test.signingKey)
        try {
            val error = assertThrows(IllegalArgumentException::class.java) {
                installer.install(test.archive, alteredManifest.toByteArray(Charsets.UTF_8), alteredSignature)
            }
            assertTrue(error.message.orEmpty().contains("ARM64"))
        } finally {
            test.archive.delete()
        }
    }
}
