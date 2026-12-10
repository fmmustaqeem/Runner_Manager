package com.fm.runnermanager.runnercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunnerControllerTest {
    private val confirmation = UserConfirmation(0, ConfirmedRunnerAction.START_RUNNER, 1_000L)

    @Test fun submitsStartOnlyAfterAllPreflightChecksPass() {
        val engine = FakeEngine()
        val controller = controller(engine = engine)
        val result = controller.requestStart(0, confirmation)
        assertTrue(result is RunnerStartResult.Submitted)
        assertEquals(1, engine.startCalls)
    }

    @Test fun doesNotCallEngineWhenRuntimeIsUnverified() {
        val engine = FakeEngine()
        val controller = controller(engine = engine, runtime = RuntimeInspection(true, integrityVerified = false))
        val result = controller.requestStart(0, confirmation)
        assertEquals(RunnerStartResult.Denied("Runtime integrity is not verified"), result)
        assertEquals(0, engine.startCalls)
    }

    @Test fun failsClosedWhenRegistrationInspectionThrows() {
        val engine = FakeEngine()
        val brokenRegistration = object : RunnerRegistrationPort {
            override fun inspect(accountSlot: Int): RunnerRegistrationState = error("sensitive internal error")
            override fun register(config: RunnerConfig, credential: CredentialHandle, confirmation: UserConfirmation) =
                error("not used")
            override fun unregister(accountSlot: Int, confirmation: UserConfirmation) = false
        }
        val result = controller(engine = engine, registration = brokenRegistration).requestStart(0, confirmation)
        assertEquals(RunnerStartResult.Denied("Registration inspection failed"), result)
        assertEquals(0, engine.startCalls)
    }

    @Test fun reportsSubmittedStateWithoutClaimingListenerIsOnline() {
        val engine = FakeEngine().apply {
            startResult = RunnerEngineSnapshot(RunnerEngineState.STARTING, message = "starting")
        }
        val result = controller(engine = engine).requestStart(0, confirmation)
        assertEquals(RunnerStartResult.Submitted(engine.startResult), result)
    }

    private fun controller(
        engine: FakeEngine = FakeEngine(),
        runtime: RuntimeInspection = RuntimeInspection(true, integrityVerified = true),
        registration: RunnerRegistrationPort = object : RunnerRegistrationPort {
            override fun inspect(accountSlot: Int) = RunnerRegistrationState(accountSlot, true)
            override fun register(config: RunnerConfig, credential: CredentialHandle, confirmation: UserConfirmation) =
                RunnerRegistrationState(credential.accountSlot, true)
            override fun unregister(accountSlot: Int, confirmation: UserConfirmation) = true
        },
    ) = RunnerController(
        runtimeInstaller = object : RuntimeInstallerPort {
            override fun inspect() = runtime
            override fun install(confirmation: UserConfirmation) = runtime
        },
        registration = registration,
        engine = engine,
        clockMillis = { 1_000L },
    )

    private class FakeEngine : RunnerEnginePort {
        var startCalls = 0
        var startResult = RunnerEngineSnapshot(RunnerEngineState.STARTING)
        override fun snapshot(accountSlot: Int) = RunnerEngineSnapshot(RunnerEngineState.STOPPED)
        override fun start(accountSlot: Int, confirmation: UserConfirmation): RunnerEngineSnapshot {
            startCalls++
            return startResult
        }
        override fun stop(accountSlot: Int, confirmation: UserConfirmation) =
            RunnerEngineSnapshot(RunnerEngineState.STOPPED)
    }
}
