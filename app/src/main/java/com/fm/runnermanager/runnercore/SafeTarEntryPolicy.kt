package com.fm.runnermanager.runnercore

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes

/** Fail-closed validation helpers for the forthcoming TAR extractor. */
object SafeTarEntryPolicy {
    enum class EntryType { REGULAR_FILE, DIRECTORY, SYMBOLIC_LINK, HARD_LINK, DEVICE, FIFO, UNKNOWN }

    data class Limits(
        val maxEntries: Int = 100_000,
        val maxSingleFileBytes: Long = 512L * 1024 * 1024,
        val maxExpandedBytes: Long = 2L * 1024 * 1024 * 1024,
    )

    fun validateEntryPath(name: String): String {
        require(name.isNotEmpty() && name.length <= 4096) { "Archive entry path is empty or too long" }
        require(!name.startsWith("/") && !name.startsWith("\\") && !name.matches(Regex("^[A-Za-z]:.*"))) { "Absolute archive paths are forbidden" }
        require(!name.contains("\\")) { "Backslashes are forbidden in archive paths" }
        require(name.none { it.code == 0 || it.code < 0x20 }) { "Control characters are forbidden in archive paths" }
        val parts = name.split("/")
        require(parts.none { it == ".." || it == "." }) { "Path traversal components are forbidden" }
        require(parts.none { it.isEmpty() } || name.endsWith("/")) { "Malformed archive path" }
        val normalized = parts.filter { it.isNotEmpty() }.joinToString("/")
        require(normalized.isNotEmpty()) { "Archive root entry is forbidden" }
        return normalized
    }

    fun validateEntry(type: EntryType, sizeBytes: Long, limits: Limits = Limits()) {
        require(type == EntryType.REGULAR_FILE || type == EntryType.DIRECTORY) {
            "Archive contains a link, device, FIFO, or unsupported entry type"
        }
        require(sizeBytes >= 0) { "Negative archive entry size" }
        if (type == EntryType.DIRECTORY) require(sizeBytes == 0L) { "Directory entries must be empty" }
        if (type == EntryType.REGULAR_FILE) {
            require(sizeBytes <= limits.maxSingleFileBytes) { "Archive entry exceeds per-file size limit" }
        }
    }

    fun resolveInside(stagingRoot: File, validatedRelativePath: String): File {
        val safeRelativePath = validateEntryPath(validatedRelativePath)
        val root = stagingRoot.canonicalFile
        require(root.isDirectory && !Files.isSymbolicLink(root.toPath())) { "Staging root must be a real directory" }
        val target = File(root, safeRelativePath).canonicalFile
        val rootPath = root.toPath()
        val targetPath = target.toPath()
        require(targetPath != rootPath && targetPath.startsWith(rootPath)) { "Archive path escapes staging directory" }
        var current: Path = rootPath
        for (part in rootPath.relativize(targetPath)) {
            current = current.resolve(part)
            if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                val attributes = Files.readAttributes(current, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
                require(!attributes.isSymbolicLink) { "Pre-existing symbolic link in staging path" }
            }
        }
        return target
    }
}