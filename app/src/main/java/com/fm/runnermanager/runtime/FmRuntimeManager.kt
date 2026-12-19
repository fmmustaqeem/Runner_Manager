package com.fm.runnermanager.runtime

import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Coordinates HTTPS manifest/signature retrieval, verified archive download,
 * and atomic runtime installation. All URLs and the trust anchor are supplied
 * by the build; no unsigned or HTTP fallback is permitted.
 */
class FmRuntimeManager(
    private val filesDir: File,
    private val runtimeDir: File,
    private val publicKeyPem: String,
    private val manifestUrl: String,
    private val signatureUrl: String,
    private val archiveUrl: String,
) {
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "FM-Runtime-Installer").apply { isDaemon = true }
    }

    fun installOrUpdate(
        onProgress: (String) -> Unit,
        onComplete: (Result<FmRuntimeInstaller.InstallResult>) -> Unit,
    ) {
        executor.execute {
            val result = synchronized(INSTALL_LOCK) { runCatching {
                require(publicKeyPem.isNotBlank()) { "FM runtime public signing key is not configured in this build." }
                require(manifestUrl.isNotBlank() && signatureUrl.isNotBlank() && archiveUrl.isNotBlank()) {
                    "FM runtime release URLs are not configured in this build."
                }
                onProgress("Fetching signed runtime manifest…")
                val manifestBytes = fetchHttps(manifestUrl, 16 * 1024)
                val signature = fetchHttps(signatureUrl, 8 * 1024).toString(Charsets.UTF_8).trim()
                val installer = FmRuntimeInstaller(runtimeDir, publicKeyPem)
                val manifest = installer.verifyManifest(manifestBytes, signature)
                onProgress("Manifest verified · Ubuntu ARM64 · " + manifest.version)
                val requiredSpace = manifest.sizeBytes + manifest.maxExtractedBytes + 256L * 1024 * 1024
                check(filesDir.usableSpace >= requiredSpace) {
                    "Not enough free storage for the archive, expanded Ubuntu rootfs, and safety reserve."
                }
                val downloadDir = File(filesDir, "fm-runtime-download")
                check(downloadDir.isDirectory || downloadDir.mkdirs()) {
                    "Cannot create private runtime download directory."
                }
                val archive = File(downloadDir, "ubuntu-" + manifest.version + "-arm64.tar.gz")
                FmRuntimeDownloader().download(archiveUrl, archive, manifest.sizeBytes) { current, total ->
                    onProgress("Downloading runtime: " + current + " / " + total + " bytes")
                }
                onProgress("Checking archive hash and installing runtime…")
                installer.install(archive, manifestBytes, signature)
            } }
            onComplete(result)
        }
    }

    fun shutdown() {
        executor.shutdown()
    }

    private fun fetchHttps(source: String, maxBytes: Int): ByteArray {
        var current = URL(source)
        require(current.protocol.equals("https", true)) { "Runtime metadata must use HTTPS." }
        var redirects = 0
        while (true) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    check(redirects++ < 5) { "Too many runtime metadata redirects." }
                    val location = connection.getHeaderField("Location")
                        ?: error("Runtime metadata redirect has no destination.")
                    current = URL(current, location)
                    require(current.protocol.equals("https", true)) {
                        "Runtime metadata attempted to downgrade from HTTPS."
                    }
                    continue
                }
                check(status == HttpURLConnection.HTTP_OK) {
                    "Runtime metadata request failed with HTTP " + status + "."
                }
                val output = ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        require(output.size() + count <= maxBytes) {
                            "Runtime metadata response exceeded its size limit."
                        }
                        output.write(buffer, 0, count)
                    }
                }
                return output.toByteArray()
            } finally {
                connection.disconnect()
            }
        }
    }

    companion object {
        private val INSTALL_LOCK = Any()
    }
}
