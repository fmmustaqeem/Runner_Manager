package com.fm.runnermanager.runnercore

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SafeTarEntryPolicyTest {
    @Test fun acceptsSafeRelativePathsAndNormalizesDirectorySuffix() {
        assertEquals("rootfs/usr/bin/env", SafeTarEntryPolicy.validateEntryPath("rootfs/usr/bin/env"))
        assertEquals("rootfs/usr/bin", SafeTarEntryPolicy.validateEntryPath("rootfs/usr/bin/"))
    }

    @Test fun rejectsAbsoluteAndTraversalPaths() {
        listOf("/etc/passwd", "../escape", "rootfs/../../escape", "rootfs/./env", "C:/windows").forEach { path ->
            assertThrows(IllegalArgumentException::class.java) {
                SafeTarEntryPolicy.validateEntryPath(path)
            }
        }
    }

    @Test fun rejectsBackslashesAndControlCharacters() {
        assertThrows(IllegalArgumentException::class.java) {
            SafeTarEntryPolicy.validateEntryPath("rootfs\\..\\escape")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SafeTarEntryPolicy.validateEntryPath("rootfs/evil\u0000name")
        }
    }

    @Test fun rejectsLinksDevicesAndUnsupportedEntryTypes() {
        listOf(
            SafeTarEntryPolicy.EntryType.SYMBOLIC_LINK,
            SafeTarEntryPolicy.EntryType.HARD_LINK,
            SafeTarEntryPolicy.EntryType.DEVICE,
            SafeTarEntryPolicy.EntryType.FIFO,
            SafeTarEntryPolicy.EntryType.UNKNOWN,
        ).forEach { type ->
            assertThrows(IllegalArgumentException::class.java) {
                SafeTarEntryPolicy.validateEntry(type, 0)
            }
        }
    }

    @Test fun rejectsNonEmptyDirectoryAndOversizedFile() {
        assertThrows(IllegalArgumentException::class.java) {
            SafeTarEntryPolicy.validateEntry(SafeTarEntryPolicy.EntryType.DIRECTORY, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SafeTarEntryPolicy.validateEntry(
                SafeTarEntryPolicy.EntryType.REGULAR_FILE,
                11,
                SafeTarEntryPolicy.Limits(maxSingleFileBytes = 10),
            )
        }
    }

    @Test fun resolvesTargetOnlyInsideStagingRoot() {
        val root = Files.createTempDirectory("fm-tar-stage").toFile()
        try {
            val target = SafeTarEntryPolicy.resolveInside(root, "rootfs/usr/bin/env")
            assertEquals(File(root, "rootfs/usr/bin/env").canonicalFile, target)
            assertThrows(IllegalArgumentException::class.java) {
                SafeTarEntryPolicy.resolveInside(root, "../outside")
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun refusesPreexistingSymlinkInStagingPath() {
        val root = Files.createTempDirectory("fm-tar-link").toFile()
        val outside = Files.createTempDirectory("fm-tar-outside")
        try {
            Files.createSymbolicLink(root.toPath().resolve("rootfs"), outside)
            assertThrows(IllegalArgumentException::class.java) {
                SafeTarEntryPolicy.resolveInside(root, "rootfs/owned.txt")
            }
        } finally {
            root.deleteRecursively()
            outside.toFile().deleteRecursively()
        }
    }
}