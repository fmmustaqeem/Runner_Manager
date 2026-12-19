package com.fm.runnermanager.runtime

import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.File
import java.io.FileInputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale

/**
 * Verifies and activates a signed Ubuntu ARM64 tar.gz bundle.
 * The detached ECDSA/SHA-256 signature covers the exact UTF-8 manifest bytes.
 */
class FmRuntimeInstaller(
    private val runtimeHome: File,
    private val publicKeyPem: String,
    private val maxArchiveBytes: Long = 2L * 1024 * 1024 * 1024,
) {
    data class Manifest(
        val version: String,
        val versionCode: Long,
        val architecture: String,
        val sha256: String,
        val sizeBytes: Long,
        val maxExtractedBytes: Long,
    )

    data class InstallResult(
        val version: String,
        val activeDirectory: File,
        val backupDirectory: File?,
    )

    fun install(archive: File, manifestBytes: ByteArray, signatureBase64: String): InstallResult {
        require(archive.isFile && archive.canRead()) { "Runtime archive is missing or unreadable." }
        val manifest = verifyManifest(manifestBytes, signatureBase64)
        require(manifest.architecture == "aarch64") { "Only Ubuntu ARM64 runtime bundles are supported." }
        require(manifest.sizeBytes in 1..maxArchiveBytes) { "Runtime archive size is outside the allowed limit." }
        require(archive.length() == manifest.sizeBytes) { "Runtime archive size does not match its signed manifest." }
        require(sha256(archive).equals(manifest.sha256, ignoreCase = true)) {
            "Runtime archive SHA-256 does not match its signed manifest."
        }

        val parent = runtimeHome.absoluteFile.parentFile ?: error("Runtime directory must have a parent.")
        check(parent.isDirectory || parent.mkdirs()) { "Cannot create runtime parent directory." }
        check(parent.usableSpace >= manifest.maxExtractedBytes + 64L * 1024 * 1024) {
            "Not enough free storage to safely extract the runtime bundle."
        }
        val staging = File(parent, ".fm-runtime-staging")
        val backup = File(parent, ".fm-runtime-backup")
        staging.deleteRecursively()
        check(staging.mkdirs()) { "Cannot create runtime staging directory." }

        try {
            extractTarGzSafely(archive, staging, manifest.maxExtractedBytes)
            validatePayload(staging)
            val installedMarker = File(runtimeHome, ".installed")
            if (installedMarker.isFile) {
                val currentCode = installedMarker.readLines().firstOrNull { it.startsWith("versionCode=") }
                    ?.substringAfter("=")?.toLongOrNull()
                if (currentCode != null) require(manifest.versionCode >= currentCode) {
                    "Runtime downgrade rejected: installed versionCode is newer."
                }
            }
            File(staging, ".installed").writeText(
                "version=" + manifest.version + "\nversionCode=" + manifest.versionCode + "\narchitecture=" + manifest.architecture +
                    "\nsha256=" + manifest.sha256.lowercase(Locale.ROOT) + "\n",
                Charsets.UTF_8,
            )
            backup.deleteRecursively()
            var movedOldRuntime = false
            if (runtimeHome.exists()) {
                check(runtimeHome.renameTo(backup)) { "Cannot preserve previous runtime for rollback." }
                movedOldRuntime = true
            }
            if (!staging.renameTo(runtimeHome)) {
                if (movedOldRuntime) {
                    check(backup.renameTo(runtimeHome)) { "Activation failed and the previous runtime could not be restored." }
                }
                error("Cannot activate verified runtime bundle.")
            }
            return InstallResult(manifest.version, runtimeHome, backup.takeIf { it.exists() })
        } catch (failure: Throwable) {
            staging.deleteRecursively()
            throw failure
        }
    }

    fun verifyManifest(manifestBytes: ByteArray, signatureBase64: String): Manifest {
        require(manifestBytes.size in 1..(16 * 1024)) { "Runtime manifest size is outside the allowed limit." }
        require(signatureBase64.length in 1..(8 * 1024)) { "Runtime signature size is outside the allowed limit." }
        val manifest = parseManifest(manifestBytes.toString(Charsets.UTF_8))
        verifyManifestSignature(manifestBytes, signatureBase64)
        return manifest
    }

    private fun parseManifest(text: String): Manifest {
        val values = linkedMapOf<String, String>()
        text.lineSequence().forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEachIndexed
            val separator = line.indexOf('=')
            require(separator > 0) { "Invalid runtime manifest line " + (index + 1) + "." }
            val key = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            require(key.matches(Regex("[a-zA-Z][a-zA-Z0-9]*"))) { "Invalid manifest key." }
            require(values.put(key, value) == null) { "Duplicate runtime manifest key: " + key }
        }
        val allowed = setOf("version", "versionCode", "architecture", "sha256", "sizeBytes", "maxExtractedBytes")
        require(values.keys == allowed) { "Runtime manifest has missing or unknown fields." }
        val version = values.getValue("version")
        require(version.matches(Regex("[0-9A-Za-z][0-9A-Za-z._+-]{0,63}"))) { "Invalid runtime version." }
        val versionCode = values.getValue("versionCode").toLongOrNull()
            ?: error("Invalid runtime versionCode.")
        require(versionCode > 0) { "Runtime versionCode must be positive." }
        val hash = values.getValue("sha256")
        require(hash.matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid runtime SHA-256." }
        val size = values.getValue("sizeBytes").toLongOrNull() ?: error("Invalid runtime archive size.")
        val extracted = values.getValue("maxExtractedBytes").toLongOrNull()
            ?: error("Invalid maximum extracted size.")
        require(extracted in 1..(8L * 1024 * 1024 * 1024)) { "Maximum extracted size is outside allowed limit." }
        return Manifest(version, versionCode, values.getValue("architecture"), hash, size, extracted)
    }

    private fun verifyManifestSignature(bytes: ByteArray, signatureBase64: String) {
        val pemBody = publicKeyPem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .filterNot { it.isWhitespace() }
        val publicKey = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pemBody)))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(publicKey)
        verifier.update(bytes)
        require(verifier.verify(Base64.getDecoder().decode(signatureBase64.trim()))) {
            "Runtime manifest signature is invalid."
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun extractTarGzSafely(archive: File, destination: File, maxBytes: Long) {
        val root = destination.canonicalFile
        var extractedBytes = 0L
        val seenPaths = mutableSetOf<String>()
        TarArchiveInputStream(GzipCompressorInputStream(FileInputStream(archive).buffered())).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val name = entry.name
                require(name.isNotBlank() && !name.startsWith("/") && !name.startsWith("\\") &&
                    !name.contains('\u0000') && !Regex("^[A-Za-z]:").containsMatchIn(name)) {
                    "Unsafe path in runtime archive."
                }
                val output = File(destination, name).canonicalFile
                require(isInside(root, output)) { "Runtime archive contains a path traversal entry." }
                require(seenPaths.add(output.path)) { "Runtime archive contains a duplicate path." }
                when {
                    entry.isDirectory -> check(output.isDirectory || output.mkdirs()) {
                        "Cannot create runtime directory."
                    }
                    entry.isSymbolicLink -> {
                        val link = entry.linkName
                        require(link.isNotBlank() && !link.contains('\u0000')) { "Invalid runtime symlink." }
                        val resolved = if (link.startsWith("/")) {
                            File(destination, link.removePrefix("/")).canonicalFile
                        } else {
                            File(output.parentFile, link).canonicalFile
                        }
                        require(isInside(root, resolved)) { "Runtime symlink escapes its rootfs." }
                        check(output.parentFile?.isDirectory == true || output.parentFile?.mkdirs() == true) {
                            "Cannot create symlink parent."
                        }
                        require(!output.exists()) { "Duplicate runtime archive path." }
                        Os.symlink(link, output.path)
                    }
                    entry.isFile -> {
                        check(output.parentFile?.isDirectory == true || output.parentFile?.mkdirs() == true) {
                            "Cannot create runtime file parent."
                        }
                        FileOutputStreamCompat.write(tar, output, entry.mode, maxBytes) { bytes ->
                            extractedBytes += bytes
                            require(extractedBytes <= maxBytes) {
                                "Runtime archive expands beyond its signed size limit."
                            }
                        }
                    }
                    else -> error("Unsupported special file in runtime archive: " + name)
                }
            }
        }
    }

    private fun isInside(root: File, candidate: File): Boolean =
        candidate == root || candidate.path.startsWith(root.path + File.separator)

    private fun validatePayload(staging: File) {
        val rootfs = File(staging, "rootfs")
        require(File(rootfs, "usr/bin/env").isFile) { "Runtime bundle is missing rootfs/usr/bin/env." }
        require(File(rootfs, "bin/bash").exists()) { "Runtime bundle is missing rootfs/bin/bash." }
        require(File(staging, "home/runner").isDirectory) { "Runtime bundle is missing home/runner." }
    }

    private object FileOutputStreamCompat {
        fun write(
            input: TarArchiveInputStream,
            output: File,
            mode: Int,
            maxBytes: Long,
            onBytes: (Long) -> Unit,
        ) {
            var written = 0L
            output.outputStream().buffered().use { sink ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    written += count
                    require(written <= maxBytes) { "Runtime file exceeds extraction limit." }
                    onBytes(count.toLong())
                    sink.write(buffer, 0, count)
                }
            }
            if (mode and 0b001001001 != 0) output.setExecutable(true, false)
        }
    }
}
