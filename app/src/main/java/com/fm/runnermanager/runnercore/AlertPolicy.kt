/* Adapted from fmmustaqeem/DroidRunner, GPL-2.0-only. Original package: io.github.m96chan.droidrunner.runner. Adaptation: isolated FM package; Android side effects remain outside this policy layer. Source: https://github.com/fmmustaqeem/DroidRunner */
package com.fm.runnermanager.runnercore

/** Emits one alert per failure streak, with separate thresholds by failure class. */
object AlertPolicy {
    enum class Failure { LISTENER, REGISTRATION, SIGN_IN }
    data class FailureRecord(val consecutiveFailures: Int, val alerted: Boolean, val alertNow: Boolean)
    const val LISTENER_FAILURES_BEFORE_ALERT = 4
    const val REGISTRATION_FAILURES_BEFORE_ALERT = 2
    const val SIGN_IN_FAILURES_BEFORE_ALERT = 1

    fun shouldAlert(failure: Failure, consecutiveFailures: Int, alreadyAlerted: Boolean): Boolean {
        if (alreadyAlerted) return false
        val threshold = when (failure) {
            Failure.LISTENER -> LISTENER_FAILURES_BEFORE_ALERT
            Failure.REGISTRATION -> REGISTRATION_FAILURES_BEFORE_ALERT
            Failure.SIGN_IN -> SIGN_IN_FAILURES_BEFORE_ALERT
        }
        return consecutiveFailures >= threshold
    }

    fun recordFailure(failure: Failure, consecutiveFailures: Int, alreadyAlerted: Boolean): FailureRecord {
        val count = consecutiveFailures + 1
        val alertNow = shouldAlert(failure, count, alreadyAlerted)
        return FailureRecord(count, alreadyAlerted || alertNow, alertNow)
    }
}
