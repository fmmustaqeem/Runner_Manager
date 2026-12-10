package com.fm.runnermanager.runnercore

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class RunnerInstanceLeaseTest {
    @Test fun refusesSecondLeaseForSameRegistrationUntilReleased() {
        val directory = createTempDir(prefix = "fm-runner-lock-")
        try {
            val first = RunnerInstanceLease.tryAcquire(directory, 1, "fm-zte-runner")
            assertNotNull(first)
            assertNull(RunnerInstanceLease.tryAcquire(directory, 1, "fm-zte-runner"))
            first!!.close()
            val afterRelease = RunnerInstanceLease.tryAcquire(directory, 1, "fm-zte-runner")
            assertNotNull(afterRelease)
            afterRelease!!.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun keepsDifferentAccountSlotsIsolated() {
        val directory = createTempDir(prefix = "fm-runner-lock-")
        try {
            val first = RunnerInstanceLease.tryAcquire(directory, 0, "shared-runner")
            val second = RunnerInstanceLease.tryAcquire(directory, 1, "shared-runner")
            assertNotNull(first)
            assertNotNull(second)
            first!!.close()
            second!!.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsInvalidSlotAndRunnerName() {
        val directory = createTempDir(prefix = "fm-runner-lock-")
        try {
            assertThrows(IllegalArgumentException::class.java) {
                RunnerInstanceLease.tryAcquire(directory, 4, "runner")
            }
            assertThrows(IllegalArgumentException::class.java) {
                RunnerInstanceLease.tryAcquire(directory, 0, "../runner")
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}
