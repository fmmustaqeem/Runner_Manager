package com.fm.runnermanager.runnercore

import java.io.File

/**
 * Concrete lifecycle/lease adapter around a platform-specific process launcher.
 *
 * This owns single-listener exclusion and confirmation checks. The supplied
 * RunnerProcessPort is responsible for the actual Android/PRoot listener.
 * No implementation of that process port is shipped yet; the app must fail
 * closed until a verified runtime-backed implementation is wired in.
 */
interface RunnerProcessPort {
    fun snapshot(accountSlot: Int): RunnerEngineSnapshot
    fun start(accountSlot: Int): RunnerEngineSnapshot
    fun stop(accountSlot: Int): RunnerEngineSnapshot
}

class LeasedRunnerEngine(
    private val lockDirectory: File,
    private val process: RunnerProcessPort,
    private val clockMillis: () -> Long,
) : RunnerEnginePort {
    private val monitor = Any()
    private val leases = mutableMapOf<Int, RunnerInstanceLease>()

    override fun snapshot(accountSlot: Int): RunnerEngineSnapshot = synchronized(monitor) {
        if (accountSlot !in 0..3) {
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "Unknown account slot")
        }
        val lease = leases[accountSlot]
        if (lease == null) {
            val observed = safeSnapshot(accountSlot)
            return@synchronized if (observed.state in ACTIVE_STATES) {
                RunnerEngineSnapshot(
                    RunnerEngineState.FAILED,
                    message = "Listener exists without this process holding its exclusive lease; stop and reconcile it",
                )
            } else observed
        }
        val observed = safeSnapshot(accountSlot)
        if (observed.state !in ACTIVE_STATES) release(accountSlot)
        observed
    }

    override fun start(
        accountSlot: Int,
        confirmation: UserConfirmation,
    ): RunnerEngineSnapshot = synchronized(monitor) {
        val invalid = validateConfirmation(accountSlot, confirmation, ConfirmedRunnerAction.START_RUNNER)
        if (invalid != null) {
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = invalid)
        }
        if (leases.containsKey(accountSlot)) {
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "Runner already owns a local lease")
        }
        val lease = runCatching {
            RunnerInstanceLease.tryAcquire(lockDirectory, accountSlot, "fm-runner-account-$accountSlot")
        }.getOrElse {
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "Could not acquire runner lease")
        } ?: return@synchronized RunnerEngineSnapshot(
            RunnerEngineState.FAILED,
            message = "Another process already owns this runner registration",
        )

        val started = runCatching { process.start(accountSlot) }.getOrElse {
            lease.close()
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "Runner process start failed")
        }
        if (started.state in ACTIVE_STATES) {
            leases[accountSlot] = lease
            started
        } else {
            lease.close()
            started
        }
    }

    override fun stop(
        accountSlot: Int,
        confirmation: UserConfirmation,
    ): RunnerEngineSnapshot = synchronized(monitor) {
        val invalid = validateConfirmation(accountSlot, confirmation, ConfirmedRunnerAction.STOP_RUNNER)
        if (invalid != null) {
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = invalid)
        }
        val stopped = runCatching { process.stop(accountSlot) }.getOrElse {
            return@synchronized RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "Runner process stop failed")
        }
        if (stopped.state !in ACTIVE_STATES) release(accountSlot)
        stopped
    }

    private fun validateConfirmation(
        accountSlot: Int,
        confirmation: UserConfirmation,
        action: ConfirmedRunnerAction,
    ): String? = when {
        accountSlot !in 0..3 -> "Unknown account slot"
        confirmation.accountSlot != accountSlot || confirmation.action != action ->
            "Matching explicit user confirmation required"
        confirmation.confirmedAtEpochMillis > clockMillis() ||
            clockMillis() - confirmation.confirmedAtEpochMillis > RunnerStartGate.CONFIRMATION_MAX_AGE_MS ->
            "User confirmation expired"
        else -> null
    }

    private fun safeSnapshot(accountSlot: Int): RunnerEngineSnapshot =
        runCatching { process.snapshot(accountSlot) }.getOrElse {
            RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "Runner status unavailable")
        }

    private fun release(accountSlot: Int) {
        leases.remove(accountSlot)?.close()
    }

    private companion object {
        val ACTIVE_STATES = setOf(
            RunnerEngineState.STARTING,
            RunnerEngineState.LISTENING,
            RunnerEngineState.BUSY,
            RunnerEngineState.STOPPING,
        )
    }
}
