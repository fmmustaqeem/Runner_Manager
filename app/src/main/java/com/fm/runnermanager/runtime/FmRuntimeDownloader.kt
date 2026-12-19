package com.fm.runnermanager.runtime

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * HTTPS-only, resumable downloader for the signed runtime archive.
 * Signature/hash verification remains the installer's responsibility.
 */
class FmRuntimeDownloader(
    private val reserveBytes: Long = 256L * 1024 * 1024,
    private val maxRedirects: Int = 5,
) {
    fun download(
        sourceUrl: String,
        destination: File,
        expectedBytes: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File {
        require(expectedBytes in 1..(2L * 1024 * 1024 * 1024)) { "Runtime download size is invalid." }
        val initial = URL(sourceUrl)
        require(initial.protocol.equals("https", true)) { "Runtime downloads must use HTTPS." }
        val parent = destination.absoluteFile.parentFile ?: error("Download destination has no parent.")
        check(parent.isDirectory || parent.mkdirs()) { "Cannot create runtime download directory." }
        check(parent.usableSpace >= expectedBytes + reserveBytes) {
            "Not enough free storage for runtime download and extraction reserve."
        }

        val finalDestination = File(parent, destination.name)
        val partial = File(parent, destination.name + ".part")
        var offset = if (partial.isFile) partial.length() else 0L
        require(offset <= expectedBytes) { "Partial runtime download is larger than expected." }
        var current = initial
        var redirects = 0

        while (true) {
            val connection = (current.openConnection() as java.net.HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("Accept-Encoding", "identity")
                if (offset > 0) setRequestProperty("Range", "bytes=" + offset + "-")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    check(redirects++ < maxRedirects) { "Too many runtime download redirects." }
                    val location = connection.getHeaderField("Location")
                        ?: error("Runtime download redirect has no destination.")
                    val redirected = URL(current, location)
                    require(redirected.protocol.equals("https", true)) {
                        "Runtime download attempted to downgrade from HTTPS."
                    }
                    current = redirected
                    continue
                }
                if (status == 416 &&
                    partial.isFile && partial.length() == expectedBytes
                ) {
                    if (finalDestination.exists()) finalDestination.delete()
                    check(partial.renameTo(finalDestination)) { "Cannot finalize resumed runtime archive." }
                    return finalDestination
                }
                check(status == HttpURLConnection.HTTP_OK || status == HttpURLConnection.HTTP_PARTIAL) {
                    "Runtime download failed with HTTP " + status + "."
                }
                if (status == HttpURLConnection.HTTP_PARTIAL) {
                    val range = connection.getHeaderField("Content-Range").orEmpty()
                    require(range.startsWith("bytes " + offset + "-")) {
                        "Runtime server returned an invalid resume range."
                    }
                } else {
                    offset = 0L
                }
                val mode = if (offset == 0L) false else true
                FileOutputStream(partial, mode).use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = offset
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            require(downloaded <= expectedBytes) {
                                "Runtime server sent more bytes than the signed manifest allows."
                            }
                            output.write(buffer, 0, count)
                            onProgress(downloaded, expectedBytes)
                        }
                    }
                }
                require(partial.length() == expectedBytes) {
                    "Runtime download is incomplete; partial data has been retained for resume."
                }
                if (finalDestination.exists()) finalDestination.delete()
                check(partial.renameTo(finalDestination)) { "Cannot finalize runtime archive." }
                return finalDestination
            } finally {
                connection.disconnect()
            }
        }
    }
}
