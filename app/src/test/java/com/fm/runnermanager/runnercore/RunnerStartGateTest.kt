package com.fm.runnermanager.runnercore

import org.junit.Assert.assertEquals
import org.junit.Test

class RunnerStartGateTest {
    private val readyRuntime = RuntimeInspection(
        installed = true, version = "test-runtime", abi = "arm64-v8a", integrityVerified = true,
    )
    private val registered = RunnerRegistrationState(registered = true, targetDisplayName = "owner/repo")
    private val stopped = RunnerEngineSnapshot(RunnerEngineState.STOPPED)

    @Test fun refusesStartWithoutExplicitConfirmation() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Explicit start confirmation required"),
            RunnerStartGate.evaluate(0, null, readyRuntime, registered, stopped),
        )
    }

    @Test fun refusesUnverifiedRuntime() {
        val runtime = readyRuntime.copy(integrityVerified = false)
        assertEquals(
            RunnerStartGate.Decision.Denied("Runtime integrity is not verified"),
            RunnerStartGate.evaluate(0, confirmation(), runtime, registered, stopped),
        )
    }

    @Test fun refusesUnregisteredRunner() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Runner is not registered"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered.copy(registered = false), stopped),
        )
    }

    @Test fun refusesSecondListener() {
        val listening = RunnerEngineSnapshot(RunnerEngineState.LISTENING)
        assertEquals(
            RunnerStartGate.Decision.Denied("Runner is already active"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, listening),
        )
    }

    @Test fun refusesCrossAccountConfirmation() {
        val wrongAccount = confirmation().copy(accountSlot = 1)
        assertEquals(
            RunnerStartGate.Decision.Denied("Explicit start confirmation required"),
            RunnerStartGate.evaluate(0, wrongAccount, readyRuntime, registered, stopped),
        )
    }

    @Test fun allowsVerifiedRegisteredStoppedRunnerWithMatchingConfirmation() {
        assertEquals(
            RunnerStartGate.Decision.Allowed,
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, stopped),
        )
    }

    @Test fun refusesUnknownAccountSlot() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Unknown account slot"),
            RunnerStartGate.evaluate(4, confirmation().copy(accountSlot = 4), readyRuntime, registered, stopped),
        )
    }

    private fun confirmation() = UserConfirmation(
        accountSlot = 0,
        action = ConfirmedRunnerAction.START_RUNNER,
        confirmedAtEpochMillis = 1L,
    )
}
