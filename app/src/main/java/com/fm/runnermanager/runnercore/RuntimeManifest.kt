package com.fm.runnermanager.runnercore

import java.net.URI

/**
 * Strict schema-v1 metadata for a pinned Linux ARM64 runtime archive.
 * This parser accepts only a flat JSON object of string and integer fields.
 * Signature verification must be performed against the original input bytes
 * before this parsed model is trusted.
 */
data class RuntimeManifest(
    val schemaVersion: Int,
    val runtimeId: String,
    val runtimeVersion: String,
    val upstreamRunnerVersion: String,
    val architecture: String,
    val userland: String,
    val archiveFileName: String,
    val archiveUrl: String,
    val archiveSizeBytes: Long,
    val archiveSha256: String,
    val minimumAppVersionCode: Int,
    val createdAt: String,
    val keyId: String,
) {
    companion object {
        fun parse(bytes: ByteArray): RuntimeManifest {
            require(bytes.isNotEmpty() && bytes.size <= MAX_MANIFEST_BYTES) {
                "Manifest is empty or exceeds the size limit"
            }
            val text = bytes.toString(Charsets.UTF_8)
            require(text.toByteArray(Charsets.UTF_8).contentEquals(bytes)) {
                "Manifest must be valid UTF-8"
            }
            val fields = FlatJsonObjectParser(text).parse()
            val expected = setOf(
                "schemaVersion", "runtimeId", "runtimeVersion", "upstreamRunnerVersion",
                "architecture", "userland", "archiveFileName", "archiveUrl",
                "archiveSizeBytes", "archiveSha256", "minimumAppVersionCode",
                "createdAt", "keyId",
            )
            require(fields.keys == expected) { "Manifest fields do not match schema version 1" }

            fun string(name: String): String =
                fields[name] as? String ?: throw IllegalArgumentException("Invalid field: $name")
            fun integer(name: String): Long =
                fields[name] as? Long ?: throw IllegalArgumentException("Invalid field: $name")

            val schema = integer("schemaVersion").toIntExact("schemaVersion")
            require(schema == 1) { "Unsupported runtime manifest schema" }
            val runtimeId = string("runtimeId").also { require(it.matches(Regex("[a-z0-9][a-z0-9._-]{2,100}"))) }
            val runtimeVersion = string("runtimeVersion").also { require(it.isNotBlank() && it.length <= 64) }
            val upstreamVersion = string("upstreamRunnerVersion").also { require(it.isNotBlank() && it.length <= 64) }
            val architecture = string("architecture")
            require(architecture == "arm64-v8a") { "Unsupported runtime architecture" }
            val userland = string("userland").also { require(it.isNotBlank() && it.length <= 160) }
            val fileName = string("archiveFileName")
            require(fileName.matches(Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,127}")) &&
                !fileName.contains("..")) { "Unsafe archive filename" }
            val url = string("archiveUrl")
            val uri = runCatching { URI(url) }.getOrElse {
                throw IllegalArgumentException("Invalid archive URL")
            }
            require(uri.scheme == "https" && !uri.host.isNullOrBlank() &&
                uri.userInfo == null && uri.fragment == null) { "Archive URL must be HTTPS" }
            val size = integer("archiveSizeBytes")
            require(size in 1..MAX_ARCHIVE_SIZE_BYTES) { "Archive size is outside allowed bounds" }
            val digest = string("archiveSha256")
            require(digest.matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid archive SHA-256" }
            val minVersion = integer("minimumAppVersionCode").toIntExact("minimumAppVersionCode")
            require(minVersion > 0) { "Invalid minimum app version" }
            val createdAt = string("createdAt")
            require(createdAt.matches(Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"))) {
                "createdAt must be a UTC timestamp"
            }
            val keyId = string("keyId")
            require(keyId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"))) { "Invalid key ID" }

            return RuntimeManifest(
                schema, runtimeId, runtimeVersion, upstreamVersion, architecture, userland,
                fileName, url, size, digest.lowercase(), minVersion, createdAt, keyId,
            )
        }

        private const val MAX_MANIFEST_BYTES = 16 * 1024
        private const val MAX_ARCHIVE_SIZE_BYTES = 2L * 1024 * 1024 * 1024

        private fun Long.toIntExact(field: String): Int {
            require(this in 1..Int.MAX_VALUE.toLong()) { "Invalid integer field: $field" }
            return toInt()
        }
    }
}

/** Deliberately small JSON parser: object, quoted strings, and non-negative integers only. */
private class FlatJsonObjectParser(private val source: String) {
    private var index = 0

    fun parse(): Map<String, Any> {
        skipWhitespace()
        expect('{')
        skipWhitespace()
        val result = linkedMapOf<String, Any>()
        if (peek('}')) {
            index++
            finish()
            return result
        }
        while (true) {
            skipWhitespace()
            val key = readString()
            require(!result.containsKey(key)) { "Duplicate manifest key" }
            skipWhitespace()
            expect(':')
            skipWhitespace()
            val value: Any = if (peek('"')) readString() else readInteger()
            result[key] = value
            skipWhitespace()
            if (peek('}')) {
                index++
                break
            }
            expect(',')
        }
        finish()
        return result
    }

    private fun readString(): String {
        expect('"')
        val out = StringBuilder()
        while (index < source.length) {
            val c = source[index++]
            when {
                c == '"' -> return out.toString()
                c == '\\' -> {
                    require(index < source.length) { "Invalid JSON escape" }
                    when (val escaped = source[index++]) {
                        '"', '\\', '/' -> out.append(escaped)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            require(index + 4 <= source.length) { "Invalid Unicode escape" }
                            val code = source.substring(index, index + 4).toIntOrNull(16)
                                ?: throw IllegalArgumentException("Invalid Unicode escape")
                            out.append(code.toChar())
                            index += 4
                        }
                        else -> throw IllegalArgumentException("Invalid JSON escape")
                    }
                }
                c.code < 0x20 -> throw IllegalArgumentException("Control character in JSON string")
                else -> out.append(c)
            }
        }
        throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun readInteger(): Long {
        val start = index
        if (peek('-')) index++
        while (index < source.length && source[index].isDigit()) index++
        require(index > start && source.substring(start, index).matches(Regex("0|[1-9][0-9]*"))) {
            "Only non-negative integer values are supported"
        }
        return source.substring(start, index).toLongOrNull()
            ?: throw IllegalArgumentException("Integer is out of range")
    }

    private fun skipWhitespace() {
        while (index < source.length && source[index] in charArrayOf(' ', '\n', '\r', '\t')) index++
    }

    private fun peek(c: Char) = index < source.length && source[index] == c
    private fun expect(c: Char) {
        require(peek(c)) { "Malformed runtime manifest JSON" }
        index++
    }
    private fun finish() {
        skipWhitespace()
        require(index == source.length) { "Trailing data after runtime manifest" }
    }
}
