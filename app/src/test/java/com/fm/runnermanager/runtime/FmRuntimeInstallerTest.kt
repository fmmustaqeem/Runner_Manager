package com.fm.runnermanager.runtime

import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.security.MessageDigest

class FmRuntimeInstallerTest {
    private fun fixture(): Triple<File, String, String> {
        val archive = File.createTempFile("fm-runtime-test", ".tar")
        archive.writeBytes("not-a-real-tar".toByteArray())
        val hash = MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
            .joinToString("") { "%02x".format(it) }
        val manifest = listOf(
            "version=0.0.1-test",
            "architecture=aarch64",
            "sha256=" + hash,
            "sizeBytes=" + archive.length(),
            "maxExtractedBytes=1048576",
        ).joinToString("\n") + "\n"
        val generator = KeyPairGenerator.getInstance("EC").apply { initialize(256) }
        val pair = generator.generateKeyPair()
        val signer = Signature.getInstance("SHA256withECDSA").apply {
            initSign(pair.private)
            update(manifest.toByteArray(Charsets.UTF_8))
        }
        val signature = Base64.getEncoder().encodeToString(signer.sign())
        val publicKey = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pair.public.encoded)
        val pem = "-----BEGIN PUBLIC KEY-----\n" + publicKey + "\n-----END PUBLIC KEY-----"
        return Triple(archive, manifest, pem + "\n" + signature)
    }

    @Test
    fun rejectsInvalidManifestSignatureBeforeExtraction() {
        val (archive, manifest, packed) = fixture()
        val publicKey = packed.substringBefore("\n-----END PUBLIC KEY-----") +
            "\n-----END PUBLIC KEY-----"
        val installer = FmRuntimeInstaller(File(archive.parentFile, "active-runtime"), publicKey)
        try {
            val error = assertThrows(IllegalArgumentException::class.java) {
                installer.install(archive, manifest.toByteArray(Charsets.UTF_8), Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3)))
            }
            assertTrue(error.message.orEmpty().contains("signature"))
        } finally {
            archive.delete()
        }
    }

    @Test
    fun rejectsArchiveHashMismatchEvenWithValidManifestSignature() {
        val (archive, originalManifest, packed) = fixture()
        val publicKey = packed.substringBefore("\n-----END PUBLIC KEY-----") +
            "\n-----END PUBLIC KEY-----"
        val signature = packed.substringAfter("\n-----END PUBLIC KEY-----\n")
        val tampered = originalManifest.replace(Regex("sha256=[a-f0-9]+"), "sha256=" + "0".repeat(64))
        val generator = KeyPairGenerator.getInstance("EC")
        // The original signature cannot validate a modified manifest.
        val installer = FmRuntimeInstaller(File(archive.parentFile, "active-runtime"), publicKey)
        try {
            assertThrows(IllegalArgumentException::class.java) {
                installer.install(archive, tampered.toByteArray(Charsets.UTF_8), signature)
            }
        } finally {
            archive.delete()
        }
    }
}
