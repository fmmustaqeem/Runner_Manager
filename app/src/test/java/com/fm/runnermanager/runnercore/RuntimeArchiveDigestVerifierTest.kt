package com.fm.runnermanager.runnercore

import java.io.ByteArrayInputStream
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeArchiveDigestVerifierTest {
    private val data = "FM runtime archive test fixture".toByteArray()
    private val digest = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    @Test fun acceptsExactSizeAndDigest() {
        val result = RuntimeArchiveDigestVerifier.verify(ByteArrayInputStream(data), digest, data.size.toLong())
        assertEquals(RuntimeArchiveDigestVerifier.Result.Verified(data.size.toLong(), digest), result)
    }
    @Test fun rejectsDigestMismatch() {
        assertTrue(RuntimeArchiveDigestVerifier.verify(ByteArrayInputStream(data), "0".repeat(64), data.size.toLong()) is RuntimeArchiveDigestVerifier.Result.Invalid)
    }
    @Test fun rejectsTruncatedArchive() {
        assertTrue(RuntimeArchiveDigestVerifier.verify(ByteArrayInputStream(data), digest, data.size.toLong() + 1) is RuntimeArchiveDigestVerifier.Result.Invalid)
    }
    @Test fun rejectsOversizedArchiveImmediately() {
        assertTrue(RuntimeArchiveDigestVerifier.verify(ByteArrayInputStream(data), digest, data.size.toLong() - 1) is RuntimeArchiveDigestVerifier.Result.Invalid)
    }
    @Test fun rejectsMalformedExpectedDigest() {
        assertTrue(RuntimeArchiveDigestVerifier.verify(ByteArrayInputStream(data), "bad", data.size.toLong()) is RuntimeArchiveDigestVerifier.Result.Invalid)
    }
    @Test fun rejectsInvalidExpectedSize() {
        assertTrue(RuntimeArchiveDigestVerifier.verify(ByteArrayInputStream(data), digest, 0) is RuntimeArchiveDigestVerifier.Result.Invalid)
    }
}