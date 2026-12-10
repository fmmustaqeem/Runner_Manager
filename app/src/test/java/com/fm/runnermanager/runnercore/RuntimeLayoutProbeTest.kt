package com.fm.runnermanager.runnercore

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeLayoutProbeTest {
    @Test
    fun completeArm64LayoutIsDetectedButNeverTrustedByDefault() {
        val root = createTempDir(prefix = "fm-runtime-")
        try {
            val runtime = File(root, "runtime")
            val native = File(root, "native")
            listOf(
                ".installed",
                "rootfs/usr/bin/env",
                "home/runner/run.sh",
                "home/runner/config.sh",
            ).forEach { relative ->
                File(runtime, relative).apply {
                    parentFile?.mkdirs()
                    writeText(if (relative == ".installed") "runner-test-version" else "test")
                }
            }
            listOf("libproot.so", "libproot-loader.so").forEach {
                File(native, it).apply {
                    parentFile?.mkdirs()
                    writeText("test")
                }
            }

            val result = RuntimeLayoutProbe.inspect(
                runtime, native, listOf("arm64-v8a", "armeabi-v7a"),
            )

            assertTrue(result.installed)
            assertEquals("runner-test-version", result.version)
            assertEquals("arm64-v8a", result.abi)
            assertFalse(result.integrityVerified)
            assertNotNull(result.diagnostic)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun missingRunnerScriptFailsClosed() {
        val root = createTempDir(prefix = "fm-runtime-missing-")
        try {
            val runtime = File(root, "runtime")
            val native = File(root, "native")
            listOf(".installed", "rootfs/usr/bin/env", "home/runner/config.sh").forEach {
                File(runtime, it).apply {
                    parentFile?.mkdirs()
                    writeText("test")
                }
            }
            listOf("libproot.so", "libproot-loader.so").forEach {
                File(native, it).apply {
                    parentFile?.mkdirs()
                    writeText("test")
                }
            }

            val result = RuntimeLayoutProbe.inspect(runtime, native, listOf("arm64-v8a"))

            assertFalse(result.installed)
            assertFalse(result.integrityVerified)
            assertTrue(result.diagnostic.orEmpty().contains("run.sh"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun nonArm64DeviceIsRejectedEvenWhenFilesExist() {
        val root = createTempDir(prefix = "fm-runtime-abi-")
        try {
            val runtime = File(root, "runtime")
            val native = File(root, "native")
            listOf(
                ".installed",
                "rootfs/usr/bin/env",
                "home/runner/run.sh",
                "home/runner/config.sh",
            ).forEach {
                File(runtime, it).apply {
                    parentFile?.mkdirs()
                    writeText(if (it == ".installed") "runner-test-version" else "test")
                }
            }
            listOf("libproot.so", "libproot-loader.so").forEach {
                File(native, it).apply {
                    parentFile?.mkdirs()
                    writeText("test")
                }
            }

            val result = RuntimeLayoutProbe.inspect(runtime, native, listOf("x86_64"))

            assertFalse(result.installed)
            assertTrue(result.diagnostic.orEmpty().contains("arm64-v8a"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun integrityCanOnlyBeReportedWhenStructureIsComplete() {
        val root = createTempDir(prefix = "fm-runtime-integrity-")
        try {
            val runtime = File(root, "runtime")
            val native = File(root, "native")
            listOf(
                ".installed",
                "rootfs/usr/bin/env",
                "home/runner/run.sh",
                "home/runner/config.sh",
            ).forEach {
                File(runtime, it).apply {
                    parentFile?.mkdirs()
                    writeText(if (it == ".installed") "runner-test-version" else "test")
                }
            }
            listOf("libproot.so", "libproot-loader.so").forEach {
                File(native, it).apply {
                    parentFile?.mkdirs()
                    writeText("test")
                }
            }

            val result = RuntimeLayoutProbe.inspect(
                runtime, native, listOf("arm64-v8a"), integrityVerified = true,
            )

            assertTrue(result.installed)
            assertTrue(result.integrityVerified)
        } finally {
            root.deleteRecursively()
        }
    }
}
