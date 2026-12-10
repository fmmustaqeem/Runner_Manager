/* Adapted from fmmustaqeem/DroidRunner, GPL-2.0-only. Original package: io.github.m96chan.droidrunner.runner. Adaptation: isolated FM package; Android side effects remain outside this policy layer. Source: https://github.com/fmmustaqeem/DroidRunner */
package com.fm.runnermanager.runnercore

/** Android PowerManager thermal states, kept as numeric constants for a pure JVM policy. */
object ThermalStatus {
    const val NONE = 0
    const val LIGHT = 1
    const val MODERATE = 2
    const val SEVERE = 3
    const val CRITICAL = 4
    fun label(status: Int?): String = when (status) {
        null -> "unknown"
        NONE -> "none"
        LIGHT -> "light"
        MODERATE -> "moderate"
        SEVERE -> "severe"
        CRITICAL -> "critical"
        5 -> "emergency"
        else -> "shutdown"
    }
}

/** Runtime thresholds. Persistence belongs to the Android adapter, not this policy. */
data class AdmissionThresholds(
    val requireMains: Boolean = false,
    val minimumBatteryPercent: Int = 30,
    val maximumThermalStatus: Int = ThermalStatus.MODERATE,
    val minimumFreeStorageMb: Int = 2048,
)

data class DeviceConditions(
    val charging: Boolean,
    val batteryPercent: Int,
    val thermalStatus: Int?,
    val freeStorageMb: Long,
)

sealed interface Admission {
    data object Allowed : Admission
    data class Pending(val reason: String) : Admission
    data class Blocked(val reason: String, val urgent: Boolean = false) : Admission
}

/** Requires repeated samples for ordinary constraints; critical heat is immediate. */
object AdmissionPolicy {
    const val SAMPLES_BEFORE_HOLD = 3
    enum class ConditionKey { CRITICAL_HEAT, EXCESS_HEAT, MAINS_REQUIRED, LOW_BATTERY, LOW_STORAGE }
    data class State(val reason: String? = null, val consecutiveSamples: Int = 0, val condition: ConditionKey? = null)
    data class Result(val admission: Admission, val state: State)
    private data class Observation(val condition: ConditionKey, val admission: Admission.Blocked)

    fun evaluate(conditions: DeviceConditions, thresholds: AdmissionThresholds, previous: State = State()): Result {
        val (condition, observed) = observe(conditions, thresholds) ?: return Result(Admission.Allowed, State())
        if (observed.urgent) return Result(observed, State(observed.reason, SAMPLES_BEFORE_HOLD, condition))
        val count = if (previous.condition == condition) (previous.consecutiveSamples + 1).coerceAtMost(SAMPLES_BEFORE_HOLD) else 1
        val state = State(observed.reason, count, condition)
        return Result(if (count >= SAMPLES_BEFORE_HOLD) observed else Admission.Pending(observed.reason), state)
    }

    private fun observe(c: DeviceConditions, t: AdmissionThresholds): Observation? {
        val thermal = c.thermalStatus
        if (thermal != null && thermal >= ThermalStatus.CRITICAL)
            return Observation(ConditionKey.CRITICAL_HEAT, Admission.Blocked("thermal ${ThermalStatus.label(thermal)}", urgent = true))
        if (thermal != null && thermal > t.maximumThermalStatus)
            return Observation(ConditionKey.EXCESS_HEAT, Admission.Blocked("cooling down (thermal ${ThermalStatus.label(thermal)})"))
        val onBattery = !c.charging
        if (t.requireMains && onBattery) return Observation(ConditionKey.MAINS_REQUIRED, Admission.Blocked("running on battery"))
        if (onBattery && c.batteryPercent < t.minimumBatteryPercent)
            return Observation(ConditionKey.LOW_BATTERY, Admission.Blocked("on battery, ${c.batteryPercent}% below ${t.minimumBatteryPercent}%"))
        if (c.freeStorageMb < t.minimumFreeStorageMb)
            return Observation(ConditionKey.LOW_STORAGE, Admission.Blocked("free storage ${c.freeStorageMb}MB below ${t.minimumFreeStorageMb}MB"))
        return null
    }
}
