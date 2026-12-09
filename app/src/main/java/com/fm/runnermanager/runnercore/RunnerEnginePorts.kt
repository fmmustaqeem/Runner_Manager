package com.fm.runnermanager.runnercore

/**
 * FM-owned integration ports for the Android runner implementation.
 *
 * These are contracts only: no Android Service, process, network, installer,
 * registration-token or GitHub API implementation is supplied here yet.
 * Keep secrets out of these types; adapters resolve credential handles through
 * an approved secure store and must never return secret material to the UI.
 */

data class RuntimeInspection(
    val installed: Boolean,
    val version: String? = null,
    val abi: String? = null,
    val integrityVerified: Boolean = false,
    val diagnostic: String? = null,
)

data class CredentialHandle(
    val accountSlot: Int,
    /** Non-secret Keystore alias/identifier; never a PAT or registration token. */
    val keyAlias: String,
)

enum class ConfirmedRunnerAction { INSTALL_RUNTIME, REGISTER_RUNNER, START_RUNNER, STOP_RUNNER }

data class UserConfirmation(
    val accountSlot: Int,
    val action: ConfirmedRunnerAction,
    val confirmedAtEpochMillis: Long,
)

data class RunnerRegistrationState(
    val accountSlot: Int,
    val registered: Boolean,
    val targetDisplayName: String? = null,
    val runnerName: String? = null,
)

enum class RunnerEngineState { STOPPED, STARTING, LISTENING, BUSY, STOPPING, FAILED }

data class RunnerEngineSnapshot(
    val state: RunnerEngineState,
    val activeJobId: Long? = null,
    val message: String? = null,
)

/** Android-side adapter contract; implementations must stage, verify and roll back. */
interface RuntimeInstallerPort {
    fun inspect(): RuntimeInspection
    fun install(confirmation: UserConfirmation): RuntimeInspection
}

/** GitHub registration adapter; token exchange and token lifetime stay inside the adapter. */
interface RunnerRegistrationPort {
    fun inspect(accountSlot: Int): RunnerRegistrationState
    fun register(
        config: RunnerConfig,
        credential: CredentialHandle,
        confirmation: UserConfirmation,
    ): RunnerRegistrationState
    fun unregister(accountSlot: Int, confirmation: UserConfirmation): Boolean
}

/** Process/service adapter; start and stop must be idempotent and observable. */
interface RunnerEnginePort {
    fun snapshot(accountSlot: Int): RunnerEngineSnapshot
    fun start(accountSlot: Int, confirmation: UserConfirmation): RunnerEngineSnapshot
    fun stop(accountSlot: Int, confirmation: UserConfirmation): RunnerEngineSnapshot
}

/** Fail-closed preflight before a start command is sent to any real adapter. */
object RunnerStartGate {
    const val CONFIRMATION_MAX_AGE_MS = 120_000L

    sealed interface Decision {
        data object Allowed : Decision
        data class Denied(val reason: String) : Decision
    }

    fun evaluate(
        accountSlot: Int,
        confirmation: UserConfirmation?,
        runtime: RuntimeInspection,
        registration: RunnerRegistrationState,
        engine: RunnerEngineSnapshot,
        nowMillis: Long,
    ): Decision = when {
        accountSlot !in 0..3 -> Decision.Denied("Unknown account slot")
        confirmation == null ||
            confirmation.accountSlot != accountSlot ||
            confirmation.action != ConfirmedRunnerAction.START_RUNNER ->
            Decision.Denied("Explicit start confirmation required")
        confirmation.confirmedAtEpochMillis > nowMillis ||
            nowMillis - confirmation.confirmedAtEpochMillis > CONFIRMATION_MAX_AGE_MS ->
            Decision.Denied("Start confirmation expired")
        !runtime.installed -> Decision.Denied("Runtime is not installed")
        !runtime.integrityVerified -> Decision.Denied("Runtime integrity is not verified")
        registration.accountSlot != accountSlot -> Decision.Denied("Registration belongs to another account")
        !registration.registered -> Decision.Denied("Runner is not registered")
        engine.state in setOf(
            RunnerEngineState.STARTING,
            RunnerEngineState.LISTENING,
            RunnerEngineState.BUSY,
            RunnerEngineState.STOPPING,
        ) -> Decision.Denied("Runner is already active or stopping")
        else -> Decision.Allowed
    }
}


/** Result of submitting a start request. Submission is not proof the listener is online. */
sealed interface RunnerStartResult {
    data class Submitted(val snapshot: RunnerEngineSnapshot) : RunnerStartResult
    data class Denied(val reason: String) : RunnerStartResult
}

/**
 * Orchestrates the preflight and delegates to ports. Call from a background
 * dispatcher; concrete Android adapters must enforce their own thread rules.
 * Any failed inspection is fail-closed and returns a safe, non-secret message.
 */
class RunnerController(
    private val runtimeInstaller: RuntimeInstallerPort,
    private val registration: RunnerRegistrationPort,
    private val engine: RunnerEnginePort,
    private val clockMillis: () -> Long,
) {
    fun requestStart(accountSlot: Int, confirmation: UserConfirmation): RunnerStartResult {
        val runtime = runCatching { runtimeInstaller.inspect() }.getOrElse {
            return RunnerStartResult.Denied("Runtime inspection failed")
        }
        val registrationState = runCatching { registration.inspect(accountSlot) }.getOrElse {
            return RunnerStartResult.Denied("Registration inspection failed")
        }
        val engineState = runCatching { engine.snapshot(accountSlot) }.getOrElse {
            return RunnerStartResult.Denied("Runner status inspection failed")
        }
        return when (
            val decision = RunnerStartGate.evaluate(
                accountSlot = accountSlot,
                confirmation = confirmation,
                runtime = runtime,
                registration = registrationState,
                engine = engineState,
                nowMillis = clockMillis(),
            )
        ) {
            RunnerStartGate.Decision.Allowed -> {
                val submitted = runCatching { engine.start(accountSlot, confirmation) }.getOrElse {
                    return RunnerStartResult.Denied("Runner start request failed")
                }
                RunnerStartResult.Submitted(submitted)
            }
            is RunnerStartGate.Decision.Denied -> RunnerStartResult.Denied(decision.reason)
        }
    }
}
