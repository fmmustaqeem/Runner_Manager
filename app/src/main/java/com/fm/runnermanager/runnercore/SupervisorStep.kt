/* Adapted from fmmustaqeem/DroidRunner, GPL-2.0-only. Original package: io.github.m96chan.droidrunner.runner. Adaptation: isolated FM package; Android side effects remain outside this policy layer. Source: https://github.com/fmmustaqeem/DroidRunner */
package com.fm.runnermanager.runnercore

/** Pure supervisor decision step. Android services/processes remain adapter-owned. */
object SupervisorStep {
    sealed interface Action {
        data class Stop(val reason: String, val stopsActiveJob: Boolean) : Action
        data class ReportCondition(val reason: String) : Action
        data class AnnounceHold(val reason: String) : Action
        data object ClearCondition : Action
        data object Resume : Action
        data object SweepStrays : Action
        data object Start : Action
    }
    data class Result(val actions: List<Action>, val reportedFor: String?, val held: Boolean)

    fun decide(
        decision: Admission, hasProcess: Boolean, jobRunning: Boolean, nowMillis: Long,
        nextStartAtMillis: Long, reportedFor: String?, held: Boolean,
    ): Result {
        val actions = mutableListOf<Action>()
        var nextReportedFor = reportedFor
        var nextHeld = held
        when (decision) {
            Admission.Allowed -> {
                if (reportedFor != null) {
                    actions += if (held) Action.Resume else Action.ClearCondition
                    nextReportedFor = null
                    nextHeld = false
                }
                if (!hasProcess && nowMillis >= nextStartAtMillis) {
                    actions += Action.SweepStrays
                    actions += Action.Start
                }
            }
            is Admission.Pending -> {
                if (reportedFor != decision.reason) actions += Action.ReportCondition(decision.reason)
                nextReportedFor = decision.reason
            }
            is Admission.Blocked -> {
                if (reportedFor != decision.reason) actions += Action.ReportCondition(decision.reason)
                nextReportedFor = decision.reason
                val mayStop = !jobRunning || decision.urgent
                if (hasProcess && mayStop) actions += Action.Stop(decision.reason, decision.urgent && jobRunning)
                val willHaveProcess = hasProcess && !mayStop
                if (!willHaveProcess && !held) {
                    actions += Action.AnnounceHold(decision.reason)
                    nextHeld = true
                }
            }
        }
        return Result(actions, nextReportedFor, nextHeld)
    }
}

object ListenerExit {
    enum class Kind { SERVICE_STOP, POLICY_STOP, JOB_COMPLETED, FAILURE }
    fun classify(stopRequested: Boolean, stoppedOnPurpose: Boolean, ephemeral: Boolean, exitCode: Int): Kind = when {
        stopRequested -> Kind.SERVICE_STOP
        stoppedOnPurpose -> Kind.POLICY_STOP
        ephemeral && exitCode == 0 -> Kind.JOB_COMPLETED
        else -> Kind.FAILURE
    }
    fun clearsBackoff(kind: Kind): Boolean = kind == Kind.POLICY_STOP || kind == Kind.JOB_COMPLETED
    fun countsAsFailure(kind: Kind): Boolean = kind == Kind.FAILURE
}
