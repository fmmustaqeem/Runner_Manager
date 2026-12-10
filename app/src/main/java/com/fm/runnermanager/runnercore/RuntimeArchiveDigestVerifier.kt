package com.fm.runnermanager.runnercore

import java.io.InputStream
import java.security.MessageDigest

/** Streams an archive through SHA-256 without loading it into memory. */
object RuntimeArchiveDigestVerifier {
    sealed interface Result {
        data class Verified(val bytesRead: Long, val sha256: String) : Result
        data class Invalid(val reason: String) : Result
    }

    fun verify(input: InputStream, expectedSha256: String, expectedSizeBytes: Long): Result {
        if (!expectedSha256.matches(Regex("[a-fA-F0-9]{64}"))) return Result.Invalid("Expected archive SHA-256 is malformed")
        if (expectedSizeBytes <= 0 || expectedSizeBytes > MAX_ARCHIVE_SIZE_BYTES) return Result.Invalid("Expected archive size is outside allowed bounds")
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        return try {
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                total += count
                if (total > expectedSizeBytes || total > MAX_ARCHIVE_SIZE_BYTES) return Result.Invalid("Archive exceeds its declared size")
                digest.update(buffer, 0, count)
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            when {
                total != expectedSizeBytes -> Result.Invalid("Archive size does not match manifest")
                !MessageDigest.isEqual(actual.toByteArray(Charsets.US_ASCII), expectedSha256.lowercase().toByteArray(Charsets.US_ASCII)) -> Result.Invalid("Archive SHA-256 does not match manifest")
                else -> Result.Verified(total, actual)
            }
        } catch (error: Exception) {
            Result.Invalid("Unable to read runtime archive: " + error.javaClass.simpleName)
        }
    }
    private const val MAX_ARCHIVE_SIZE_BYTES = 2L * 1024 * 1024 * 1024
}