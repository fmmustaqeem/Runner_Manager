package com.fm.runnermanager.runnercore

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LeasedRunnerEngineTest {
    private val confirmationTime = 10_000L

    @Test fun holdsExclusiveLeaseWhileProcessIsActiveAndReleasesWhenStopped() {
        val directory = createTempDir(prefix = "fm-engine-")
        val process = FakeProcess()
        try {
            val engine = engine(directory, process)
            assertEquals(RunnerEngineState.STARTING, engine.start(0, confirm(ConfirmedRunnerAction.START_RUNNER)).state)
            assertNull(RunnerInstanceLease.tryAcquire(directory, 0, "fm-runner-account-0"))
            process.current = RunnerEngineSnapshot(RunnerEngineState.STOPPED)
            assertEquals(RunnerEngineState.STOPPED, engine.snapshot(0).state)
            val reacquired = RunnerInstanceLease.tryAcquire(directory, 0, "fm-runner-account-0")
            assertNotNull(reacquired)
            reacquired!!.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsWrongOrExpiredConfirmationWithoutStartingProcess() {
        val directory = createTempDir(prefix = "fm-engine-")
        val process = FakeProcess()
        try {
            val engine = engine(directory, process)
            assertEquals(
                RunnerEngineState.FAILED,
                engine.start(0, confirm(ConfirmedRunnerAction.STOP_RUNNER)).state,
            )
            assertEquals(
                RunnerEngineState.FAILED,
                engine.start(0, confirm(ConfirmedRunnerAction.START_RUNNER, -200_001L)).state,
            )
            assertEquals(0, process.startCalls)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun releasesLeaseAfterStopCompletes() {
        val directory = createTempDir(prefix = "fm-engine-")
        val process = FakeProcess()
        try {
            val engine = engine(directory, process)
            engine.start(1, confirm(ConfirmedRunnerAction.START_RUNNER, slot = 1))
            assertEquals(
                RunnerEngineState.STOPPED,
                engine.stop(1, confirm(ConfirmedRunnerAction.STOP_RUNNER, slot = 1)).state,
            )
            val reacquired = RunnerInstanceLease.tryAcquire(directory, 1, "fm-runner-account-1")
            assertNotNull(reacquired)
            reacquired!!.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun failsClosedIfProcessAppearsActiveWithoutLease() {
        val directory = createTempDir(prefix = "fm-engine-")
        val process = FakeProcess().apply { current = RunnerEngineSnapshot(RunnerEngineState.LISTENING) }
        try {
            val result = engine(directory, process).snapshot(0)
            assertEquals(RunnerEngineState.FAILED, result.state)
            assertTrue(result.message.orEmpty().contains("without this process"))
        } finally {
            directory.deleteRecursively()
        }
    }
 
    @Test fun retainsLeaseWhenProcessStateIsFailedOrUncertain() {
        val directory = createTempDir(prefix = "fm-engine-")
        val process = FakeProcess()
        try {
            val engine = engine(directory, process)
            engine.start(0, confirm(ConfirmedRunnerAction.START_RUNNER))
            process.current = RunnerEngineSnapshot(RunnerEngineState.FAILED, message = "status uncertain")
            assertEquals(RunnerEngineState.FAILED, engine.snapshot(0).state)
            assertNull(RunnerInstanceLease.tryAcquire(directory, 0, "fm-runner-account-0"))
            process.current = RunnerEngineSnapshot(RunnerEngineState.STOPPED)
            assertEquals(RunnerEngineState.STOPPED, engine.stop(0, confirm(ConfirmedRunnerAction.STOP_RUNNER)).state)
            val reacquired = RunnerInstanceLease.tryAcquire(directory, 0, "fm-runner-account-0")
            assertNotNull(reacquired)
            reacquired!!.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun engine(directory: File, process: FakeProcess) =
        LeasedRunnerEngine(directory, process) { confirmationTime }

    private fun confirm(action: ConfirmedRunnerAction, at: Long = confirmationTime, slot: Int = 0) =
        UserConfirmation(slot, action, at)

    private class FakeProcess : RunnerProcessPort {
        var current = RunnerEngineSnapshot(RunnerEngineState.STOPPED)
        var startCalls = 0
        override fun snapshot(accountSlot: Int) = current
        override fun start(accountSlot: Int): RunnerEngineSnapshot {
            startCalls++
            current = RunnerEngineSnapshot(RunnerEngineState.STARTING, message = "fake process starting")
            return current
        }
        override fun stop(accountSlot: Int): RunnerEngineSnapshot {
            current = RunnerEngineSnapshot(RunnerEngineState.STOPPED)
            return current
        }
    }
}
