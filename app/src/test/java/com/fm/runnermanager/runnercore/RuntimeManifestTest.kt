package com.fm.runnermanager.runnercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RuntimeManifestTest {
    private fun manifest(
        extra: String = "",
        archiveUrl: String = "https://github.com/actions/runner/releases/download/v2.337.0/actions-runner-linux-arm64-2.337.0.tar.gz",
        fileName: String = "actions-runner-linux-arm64-2.337.0.tar.gz",
        digest: String = "a".repeat(64),
    ) = """
        {
          "schemaVersion": 1,
          "runtimeId": "fm-actions-runner-linux-arm64-proot",
          "runtimeVersion": "0.1.0",
          "upstreamRunnerVersion": "2.337.0",
          "architecture": "arm64-v8a",
          "userland": "ubuntu-24.04-arm64-proot-profile-1",
          "archiveFileName": "$fileName",
          "archiveUrl": "$archiveUrl",
          "archiveSizeBytes": 123456789,
          "archiveSha256": "$digest",
          "minimumAppVersionCode": 1,
          "createdAt": "2026-12-10T18:00:00Z",
          "keyId": "fm-runtime-2026-01"
          $extra
        }
    """.trimIndent().toByteArray()

    @Test fun parsesValidManifestAndNormalizesDigest() {
        val parsed = RuntimeManifest.parse(manifest(digest = "A".repeat(64)))
        assertEquals(1, parsed.schemaVersion)
        assertEquals("arm64-v8a", parsed.architecture)
        assertEquals("a".repeat(64), parsed.archiveSha256)
        assertEquals(123456789L, parsed.archiveSizeBytes)
    }

    @Test fun rejectsHttpUrl() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeManifest.parse(manifest(archiveUrl = "http://example.com/runtime.tar.gz"))
        }
    }

    @Test fun rejectsPathTraversalFilename() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeManifest.parse(manifest(fileName = "../runtime.tar.gz"))
        }
    }

    @Test fun rejectsWrongArchitecture() {
        val input = String(manifest()).replace("arm64-v8a", "x86_64").toByteArray()
        assertThrows(IllegalArgumentException::class.java) { RuntimeManifest.parse(input) }
    }

    @Test fun rejectsMalformedDigest() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeManifest.parse(manifest(digest = "abc"))
        }
    }

    @Test fun rejectsUnknownSchemaVersion() {
        val input = String(manifest()).replace("\"schemaVersion\": 1", "\"schemaVersion\": 2").toByteArray()
        assertThrows(IllegalArgumentException::class.java) { RuntimeManifest.parse(input) }
    }

    @Test fun rejectsDuplicateKeys() {
        val input = String(manifest()).replace(
            "\"schemaVersion\": 1,",
            "\"schemaVersion\": 1, \"schemaVersion\": 1,",
        ).toByteArray()
        assertThrows(IllegalArgumentException::class.java) { RuntimeManifest.parse(input) }
    }

    @Test fun rejectsTrailingJsonData() {
        val input = String(manifest()) + " false"
        assertThrows(IllegalArgumentException::class.java) { RuntimeManifest.parse(input.toByteArray()) }
    }

    @Test fun rejectsOversizedManifest() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeManifest.parse(ByteArray(16 * 1024 + 1))
        }
    }
}
