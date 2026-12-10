package com.fm.runnermanager.runnercore

import java.io.File

/**
 * Read-only inspection of FM's app-private ARM64 runner runtime layout.
 *
 * Structural presence is deliberately separate from cryptographic integrity:
 * this probe can report that files exist, but it cannot authorize execution.
 * The caller must supply a verified integrity result from a future signed
 * manifest verifier. The Android adapter currently always supplies false.
 */
object RuntimeLayoutProbe {
    fun inspect(
        runtimeDir: File,
        nativeLibraryDir: File,
        supportedAbis: List<String>,
        integrityVerified: Boolean = false,
    ): RuntimeInspection {
        val abi = supportedAbis.firstOrNull()
        val required = listOf(
            File(runtimeDir, ".installed"),
            File(runtimeDir, "rootfs/usr/bin/env"),
            File(runtimeDir, "home/runner/run.sh"),
            File(runtimeDir, "home/runner/config.sh"),
            File(nativeLibraryDir, "libproot.so"),
            File(nativeLibraryDir, "libproot-loader.so"),
        )
        val missing = required.filterNot { it.isFile }.map { it.name }
        val arm64 = "arm64-v8a" in supportedAbis
        val version = File(runtimeDir, ".installed")
            .takeIf { it.isFile }
            ?.let { runCatching { it.readText().trim() }.getOrNull() }
            ?.takeIf { it.isNotBlank() }

        val installed = arm64 && missing.isEmpty() && version != null
        val diagnostic = when {
            !arm64 -> "Unsupported ABI: FM runner runtime currently requires arm64-v8a"
            missing.isNotEmpty() -> "Runtime layout incomplete; missing: ${missing.joinToString()}"
            version == null -> "Runtime version marker is missing or empty"
            !integrityVerified -> "Runtime files are present, but signed integrity verification is not implemented"
            else -> null
        }
        return RuntimeInspection(
            installed = installed,
            version = version,
            abi = abi,
            integrityVerified = installed && integrityVerified,
            diagnostic = diagnostic,
        )
    }
}
