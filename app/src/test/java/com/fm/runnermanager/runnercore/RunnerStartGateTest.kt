package com.fm.runnermanager.runnercore

import org.junit.Assert.assertEquals
import org.junit.Test

class RunnerStartGateTest {
    private val readyRuntime = RuntimeInspection(
        installed = true, version = "test-runtime", abi = "arm64-v8a", integrityVerified = true,
    )
    private val registered = RunnerRegistrationState(accountSlot = 0, registered = true, targetDisplayName = "owner/repo")
    private val stopped = RunnerEngineSnapshot(RunnerEngineState.STOPPED)

    @Test fun refusesStartWithoutExplicitConfirmation() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Explicit start confirmation required"),
            RunnerStartGate.evaluate(0, null, readyRuntime, registered, stopped, nowMillis = 1L),
        )
    }

    @Test fun refusesUnverifiedRuntime() {
        val runtime = readyRuntime.copy(integrityVerified = false)
        assertEquals(
            RunnerStartGate.Decision.Denied("Runtime integrity is not verified"),
            RunnerStartGate.evaluate(0, confirmation(), runtime, registered, stopped, nowMillis = 1L),
        )
    }

    @Test fun refusesUnregisteredRunner() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Runner is not registered"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered.copy(registered = false), stopped, nowMillis = 1L),
        )
    }

    @Test fun refusesSecondListener() {
        val listening = RunnerEngineSnapshot(RunnerEngineState.LISTENING)
        assertEquals(
            RunnerStartGate.Decision.Denied("Runner is already active or stopping"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, listening, nowMillis = 1L),
        )
    }

    @Test fun refusesCrossAccountConfirmation() {
        val wrongAccount = confirmation().copy(accountSlot = 1)
        assertEquals(
            RunnerStartGate.Decision.Denied("Explicit start confirmation required"),
            RunnerStartGate.evaluate(0, wrongAccount, readyRuntime, registered, stopped, nowMillis = 1L),
        )
    }

    @Test fun allowsVerifiedRegisteredStoppedRunnerWithMatchingConfirmation() {
        assertEquals(
            RunnerStartGate.Decision.Allowed,
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, stopped, nowMillis = 1L),
        )
    }

    @Test fun refusesUnknownAccountSlot() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Unknown account slot"),
            RunnerStartGate.evaluate(4, confirmation().copy(accountSlot = 4), readyRuntime, registered, stopped, nowMillis = 1L),
        )
    }


    @Test fun refusesConfirmationOlderThanTwoMinutes() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Start confirmation expired"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, stopped, nowMillis = 120_002L),
        )
    }

    @Test fun refusesFutureDatedConfirmation() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Start confirmation expired"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, stopped, nowMillis = 0L),
        )
    }

    @Test fun refusesRegistrationFromAnotherAccount() {
        assertEquals(
            RunnerStartGate.Decision.Denied("Registration belongs to another account"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered.copy(accountSlot = 1), stopped, nowMillis = 1L),
        )
    }

    @Test fun refusesStartWhilePreviousRunnerIsStopping() {
        val stopping = RunnerEngineSnapshot(RunnerEngineState.STOPPING)
        assertEquals(
            RunnerStartGate.Decision.Denied("Runner is already active or stopping"),
            RunnerStartGate.evaluate(0, confirmation(), readyRuntime, registered, stopping, nowMillis = 1L),
        )
    }

    private fun confirmation() = UserConfirmation(
        accountSlot = 0,
        action = ConfirmedRunnerAction.START_RUNNER,
        confirmedAtEpochMillis = 1L,
    )
}
