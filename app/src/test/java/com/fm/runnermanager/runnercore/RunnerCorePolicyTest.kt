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
