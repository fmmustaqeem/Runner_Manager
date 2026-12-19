package com.fm.runnermanager.runtime

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-scoped FM terminal bridge.
 *
 * The bridge deliberately does not own an Activity. UI screens attach/detach
 * output listeners while this object owns the shell process. This keeps a
 * terminal session alive across Activity recreation and ordinary navigation.
 *
 * This is a line-oriented Bash session, not a PTY. It does not implement
 * terminal resize, curses, job control, or raw Ctrl-C semantics.
 */
object FmTerminalBridge {
    data class RuntimeLayout(
        val runtimeDir: File,
        val nativeLibraryDir: File,
        val filesDir: File,
    ) {
        val rootfs: File get() = File(runtimeDir, "rootfs")
        val home: File get() = File(runtimeDir, "home")
        val runnerHome: File get() = File(home, "runner")
        val proot: File get() = File(nativeLibraryDir, "libproot.so")
        val loader: File get() = File(nativeLibraryDir, "libproot-loader.so")
        val loader32: File get() = File(nativeLibraryDir, "libproot-loader32.so")
        val scratch: File get() = File(filesDir, "proot-tmp")
        val workspace: File get() = File(filesDir, "fm-workspace")
    }

    enum class State { STOPPED, STARTING, RUNNING, STOPPING, FAILED }

    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<(String) -> Unit>()
    private val outputExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "FM-Terminal-Output").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(true)
    @Volatile private var state: State = State.STOPPED
    @Volatile private var process: Process? = null
    @Volatile private var writer: BufferedWriter? = null

    fun state(): State = state

    /** Attach a screen to output without transferring ownership of the process. */
    fun attach(listener: (String) -> Unit): AutoCloseable {
        listeners += listener
        return AutoCloseable { listeners -= listener }
    }

    /**
     * Starts one shell session. Calling start while it is already running is
     * idempotent and does not create a second shell.
     */
    fun start(layout: RuntimeLayout) = synchronized(lock) {
        if (state == State.RUNNING && process?.isAlive == true) return
        check(state != State.STARTING && state != State.STOPPING) {
            "Terminal is changing state; retry shortly."
        }
        state = State.STARTING
        emit("[FM Terminal] starting Ubuntu shell")
        try {
            check(File(layout.runtimeDir, ".installed").isFile) {
                "FM Ubuntu runtime is not installed."
            }
            check(File(layout.rootfs, "usr/bin/env").isFile) {
                "Runtime rootfs is incomplete: /usr/bin/env is missing."
            }
            check(layout.runnerHome.isDirectory) {
                "Runtime home is incomplete: /home/runner is missing."
            }
            check(layout.proot.isFile && layout.loader.isFile) {
                "ARM64 PRoot executable or loader is missing from the APK."
            }
            listOf(layout.scratch, layout.workspace).forEach { dir ->
                check((dir.isDirectory || dir.mkdirs()) && dir.canWrite()) {
                    "Cannot prepare FM private directory: ${dir.name}"
                }
            }
            closed.set(false)
            val command = listOf(
                layout.proot.absolutePath,
                "--kill-on-exit", "--link2symlink", "-0",
                "-r", layout.rootfs.absolutePath,
                "-b", "/dev", "-b", "/proc", "-b", "/sys",
                "-b", "${layout.home.absolutePath}:/home",
                "-b", "${layout.workspace.absolutePath}:/workspace",
                "-w", "/workspace",
                "/usr/bin/env",
                "HOME=/home/runner",
                "LANG=C.UTF-8",
                "TMPDIR=/tmp",
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "TERM=dumb",
                "/bin/bash", "--noprofile", "--norc",
            )
            val builder = ProcessBuilder(command).redirectErrorStream(true)
            builder.environment()["PROOT_LOADER"] = layout.loader.absolutePath
            // The 32-bit guest loader is optional for an ARM64-only Ubuntu rootfs.
            // If present, PRoot can use it for armhf guests; otherwise 32-bit guest
            // execution remains unavailable without blocking the 64-bit shell.
            if (layout.loader32.isFile) {
                builder.environment()["PROOT_LOADER_32"] = layout.loader32.absolutePath
            }
            builder.environment()["PROOT_TMP_DIR"] = layout.scratch.absolutePath
            val child = builder.start()
            process = child
            writer = BufferedWriter(OutputStreamWriter(child.outputStream))
            state = State.RUNNING
            outputExecutor.execute {
                try {
                    BufferedReader(InputStreamReader(child.inputStream)).useLines { lines ->
                        lines.forEach { line -> if (!closed.get()) emit(line) }
                    }
                    if (!closed.get()) emit("[FM Terminal] shell exited")
                } catch (failure: Throwable) {
                    if (!closed.get()) emit("[FM Terminal] output error: ${failure.message ?: "unknown"}")
                } finally {
                    synchronized(lock) {
                        if (process === child) {
                            process = null
                            writer = null
                            state = if (closed.get()) State.STOPPED else State.FAILED
                        }
                    }
                }
            }
            emit("[FM Terminal] connected · Ubuntu / PRoot · line mode")
        } catch (failure: Throwable) {
            closed.set(true)
            process?.destroy()
            process = null
            writer = null
            state = State.FAILED
            emit("[FM Terminal] start failed: ${failure.message ?: "unknown error"}")
            throw failure
        }
    }

    /** Send one line to the active Bash process. */
    fun send(command: String) = synchronized(lock) {
        require(command.isNotBlank()) { "Command is empty." }
        check(state == State.RUNNING && process?.isAlive == true) {
            "Terminal is not running."
        }
        val output = writer ?: error("Terminal input is unavailable.")
        output.write(command)
        output.newLine()
        output.flush()
        emit("\$ $command")
    }

    /** Stop only the terminal shell; this never stops a runner or runtime. */
    fun stop() = synchronized(lock) {
        if (state == State.STOPPED) return
        state = State.STOPPING
        closed.set(true)
        runCatching { writer?.close() }
        process?.destroy()
        process = null
        writer = null
        state = State.STOPPED
        emit("[FM Terminal] stopped")
    }

    private fun emit(line: String) {
        listeners.forEach { listener -> runCatching { listener(line) } }
    }
}
