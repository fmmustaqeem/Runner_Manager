package com.fm.runnermanager.runnercore

import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.security.MessageDigest

/**
 * Process-wide exclusive lease for one FM runner registration.
 *
 * The OS releases the advisory lock when the process dies, including a force-kill.
 * The lock file itself is intentionally persistent and contains no credentials.
 * A concrete RunnerEngine adapter must acquire this lease before spawning a listener
 * and retain it until that listener has exited and its streams are closed.
 */
class RunnerInstanceLease private constructor(
    private val file: RandomAccessFile,
    private val channel: FileChannel,
    private val lock: FileLock,
) : AutoCloseable {
    override fun close() {
        runCatching { lock.release() }
        runCatching { channel.close() }
        runCatching { file.close() }
    }

    companion object {
        /**
         * Returns null if another process/thread already owns this registration.
         * accountSlot is local identity isolation; runnerName distinguishes registrations.
         */
        fun tryAcquire(lockDirectory: File, accountSlot: Int, runnerName: String): RunnerInstanceLease? {
            require(accountSlot in 0..3) { "Unknown account slot" }
            require(runnerName.isNotBlank()) { "Runner name is required" }
            require(runnerName.length <= 128) { "Runner name is too long" }
            require(runnerName.none { it == '/' || it == '\\' || it.code < 0x20 }) {
                "Invalid runner name"
            }
            check(lockDirectory.exists() || lockDirectory.mkdirs()) {
                "Unable to create runner lock directory"
            }
            check(lockDirectory.isDirectory) { "Runner lock path is not a directory" }

            val digest = MessageDigest.getInstance("SHA-256")
                .digest(runnerName.toByteArray(Charsets.UTF_8))
                .take(12)
                .joinToString("") { "%02x".format(it) }
            val lockFile = File(lockDirectory, "runner-$accountSlot-$digest.lock")
            val file = RandomAccessFile(lockFile, "rw")
            val channel = file.channel
            val lock = try {
                channel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            } catch (error: Exception) {
                channel.close()
                file.close()
                throw error
            }
            if (lock == null) {
                channel.close()
                file.close()
                return null
            }
            return RunnerInstanceLease(file, channel, lock)
        }
    }
}
