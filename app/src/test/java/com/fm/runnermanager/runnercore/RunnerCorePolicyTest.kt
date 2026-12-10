package com.fm.runnermanager.runnercore

import org.junit.Assert.*
import org.junit.Test

class RunnerCorePolicyTest {
    @Test fun restartBackoffDoublesAndCaps() {
        assertEquals(5_000L, RestartPolicy.nextDelayMs(0, 1_000))
        assertEquals(10_000L, RestartPolicy.nextDelayMs(5_000, 1_000))
        assertEquals(5_000L, RestartPolicy.nextDelayMs(300_000, 60_000))
        assertEquals(300_000L, RestartPolicy.nextDelayMs(200_000, 1_000))
    }

    @Test fun sessionConflictIsDetectedAndBounded() {
        val line = "A session for this runner already exists"
        assertTrue(SessionConflict.isConflict(line))
        assertFalse(SessionConflict.isResolved(line))
        assertFalse(SessionConflict.shouldReplaceRunner(1_000L, 60_999L))
        assertTrue(SessionConflict.shouldReplaceRunner(1_000L, 61_000L))
        assertTrue(SessionConflict.isResolved("2026-12-09T00:00:00Z: Listening for Jobs"))
    }

    @Test fun bootGapOnlyReportsLongUnattendedBoots() {
        val record = BootGapPolicy.record(null, "boot-A", 240_000L)
        assertEquals(240_000L, BootGapPolicy.unattendedGapMs(record, "boot-A", true))
        assertNull(BootGapPolicy.unattendedGapMs(record, "boot-A", false))
        assertNull(BootGapPolicy.unattendedGapMs(record, "boot-B", true))
        assertEquals("2h 41m", BootGapPolicy.describe(9_660_000L))
    }

    @Test fun admissionRequiresThreeSamplesButCriticalHeatIsImmediate() {
        val conditions = DeviceConditions(charging = false, batteryPercent = 10, thermalStatus = ThermalStatus.NONE, freeStorageMb = 900)
        val thresholds = AdmissionThresholds(minimumBatteryPercent = 30, minimumFreeStorageMb = 2048)
        val first = AdmissionPolicy.evaluate(conditions, thresholds)
        val second = AdmissionPolicy.evaluate(conditions, thresholds, first.state)
        val third = AdmissionPolicy.evaluate(conditions, thresholds, second.state)
        assertTrue(first.admission is Admission.Pending)
        assertTrue(second.admission is Admission.Pending)
        assertTrue(third.admission is Admission.Blocked)
        val critical = AdmissionPolicy.evaluate(conditions.copy(thermalStatus = ThermalStatus.CRITICAL), thresholds)
        assertTrue((critical.admission as Admission.Blocked).urgent)
    }

    @Test fun supervisorWaitsForActiveJobUnlessHeatIsCritical() {
        val normal = SupervisorStep.decide(Admission.Blocked("low battery"), true, true, 10, 0, null, false)
        assertFalse(normal.actions.any { it is SupervisorStep.Action.Stop })
        val urgent = SupervisorStep.decide(Admission.Blocked("critical heat", urgent = true), true, true, 10, 0, null, false)
        assertTrue(urgent.actions.any { it == SupervisorStep.Action.Stop("critical heat", true) })
        assertEquals(ListenerExit.Kind.POLICY_STOP, ListenerExit.classify(false, true, false, 130))
        assertFalse(ListenerExit.countsAsFailure(ListenerExit.Kind.POLICY_STOP))
    }

    @Test fun supervisorReportsPendingOnceAndStartsOnlyWhenAllowedAndDue() {
        val pending = SupervisorStep.decide(
            Admission.Pending("battery threshold needs confirmation"),
            hasProcess = false, jobRunning = false, nowMillis = 10_000,
            nextStartAtMillis = 0, reportedFor = null, held = false,
        )
        assertEquals(
            listOf(SupervisorStep.Action.ReportCondition("battery threshold needs confirmation")),
            pending.actions,
        )

        val repeated = SupervisorStep.decide(
            Admission.Pending("battery threshold needs confirmation"),
            hasProcess = false, jobRunning = false, nowMillis = 11_000,
            nextStartAtMillis = 0, reportedFor = "battery threshold needs confirmation", held = false,
        )
        assertTrue(repeated.actions.isEmpty())

        val recovering = SupervisorStep.decide(
            Admission.Allowed, hasProcess = false, jobRunning = false,
            nowMillis = 12_000, nextStartAtMillis = 13_000,
            reportedFor = "low battery", held = true,
        )
        assertEquals(listOf(SupervisorStep.Action.Resume), recovering.actions)

        val due = SupervisorStep.decide(
            Admission.Allowed, hasProcess = false, jobRunning = false,
            nowMillis = 13_000, nextStartAtMillis = 13_000,
            reportedFor = null, held = false,
        )
        assertEquals(
            listOf(SupervisorStep.Action.SweepStrays, SupervisorStep.Action.Start),
            due.actions,
        )
    }

    @Test fun listenerExitClassificationSeparatesExpectedStopsFromFailures() {
        assertEquals(
            ListenerExit.Kind.SERVICE_STOP,
            ListenerExit.classify(stopRequested = true, stoppedOnPurpose = false, ephemeral = false, exitCode = 1),
        )
        assertEquals(
            ListenerExit.Kind.POLICY_STOP,
            ListenerExit.classify(stopRequested = false, stoppedOnPurpose = true, ephemeral = false, exitCode = 130),
        )
        assertEquals(
            ListenerExit.Kind.JOB_COMPLETED,
            ListenerExit.classify(stopRequested = false, stoppedOnPurpose = false, ephemeral = true, exitCode = 0),
        )
        assertEquals(
            ListenerExit.Kind.FAILURE,
            ListenerExit.classify(stopRequested = false, stoppedOnPurpose = false, ephemeral = false, exitCode = 130),
        )
        assertFalse(ListenerExit.countsAsFailure(ListenerExit.Kind.SERVICE_STOP))
        assertFalse(ListenerExit.countsAsFailure(ListenerExit.Kind.JOB_COMPLETED))
        assertTrue(ListenerExit.countsAsFailure(ListenerExit.Kind.FAILURE))
        assertTrue(ListenerExit.clearsBackoff(ListenerExit.Kind.POLICY_STOP))
        assertTrue(ListenerExit.clearsBackoff(ListenerExit.Kind.JOB_COMPLETED))
    }

    @Test fun alertsAreThresholdedAndLatched() {
        assertFalse(AlertPolicy.shouldAlert(AlertPolicy.Failure.LISTENER, 3, false))
        assertTrue(AlertPolicy.shouldAlert(AlertPolicy.Failure.LISTENER, 4, false))
        assertFalse(AlertPolicy.shouldAlert(AlertPolicy.Failure.LISTENER, 8, true))
        val record = AlertPolicy.recordFailure(AlertPolicy.Failure.SIGN_IN, 0, false)
        assertTrue(record.alertNow)
        assertTrue(record.alerted)
    }

    @Test fun runnerConfigValidatesRepositoryAndOrganizationTargets() {
        val repo = RunnerConfig(RunnerTarget.Repository("fm-owner", "runner_repo"), "fm-arm64", setOf("self-hosted"))
        val org = RunnerConfig(RunnerTarget.Organization("fm-org"), "fm-device", emptySet())
        val invalid = RunnerConfig(RunnerTarget.Repository("bad/name", "repo"), "runner", emptySet())
        assertNull(repo.validate())
        assertNull(org.validate())
        assertNotNull(invalid.validate())
        assertEquals("https://github.com/fm-owner/runner_repo", repo.repositoryUrl)
    }
}
