package com.minivoiceassistant.app.assistant

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * Owns assistant state and the only legal transitions between states.
 *
 * This is not a ViewModel and has no Android lifecycle. Callers should
 * serialize events on one coroutine (the controller's scope).
 * [MutableStateFlow] updates are thread-safe, but overlapping events
 * still need a single owner so a late speech result after Stop is ordered.
 */
class AssistantStateMachine @Inject constructor() {

    private val _state = MutableStateFlow<AssistantState>(AssistantState.Idle)

    /** Current state. Collect from the UI via the ViewModel. */
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    /** Idle, Stopped, or Error → Listening. No-op if already Listening. */
    fun start() {
        when (val current = _state.value) {
            is AssistantState.Listening -> return
            else -> transition(from = current, to = AssistantState.Listening)
        }
    }

    /** Listening → Processing. Ignored if already Stopped. */
    fun onSpeechDetected(command: String) {
        when (val current = _state.value) {
            is AssistantState.Stopped -> return
            else -> transition(from = current, to = AssistantState.Processing(command))
        }
    }

    /** Processing → Speaking. Ignored if already Stopped. */
    fun onCommandProcessed(response: String) {
        when (val current = _state.value) {
            is AssistantState.Stopped -> return
            else -> transition(from = current, to = AssistantState.Speaking(response))
        }
    }

    /** Speaking → Listening. Ignored if already Stopped. */
    fun onSpeechCompleted() {
        when (val current = _state.value) {
            is AssistantState.Stopped -> return
            else -> transition(from = current, to = AssistantState.Listening)
        }
    }

    /** Any state → Error. */
    fun onError(message: String) {
        transition(from = _state.value, to = AssistantState.Error(message))
    }

    /** Any state except Stopped → Stopped. */
    fun stop() {
        when (val current = _state.value) {
            is AssistantState.Stopped -> return
            else -> transition(from = current, to = AssistantState.Stopped)
        }
    }

    private fun transition(from: AssistantState, to: AssistantState) {
        check(isAllowed(from, to)) {
            "Invalid assistant transition: ${from.label()} → ${to.label()}"
        }
        _state.value = to
    }

    private fun isAllowed(from: AssistantState, to: AssistantState): Boolean {
        if (to is AssistantState.Error) return true

        return when (from) {
            is AssistantState.Idle ->
                to is AssistantState.Listening || to is AssistantState.Stopped

            is AssistantState.Listening ->
                to is AssistantState.Processing || to is AssistantState.Stopped

            is AssistantState.Processing ->
                to is AssistantState.Speaking || to is AssistantState.Stopped

            is AssistantState.Speaking ->
                to is AssistantState.Listening || to is AssistantState.Stopped

            is AssistantState.Error ->
                to is AssistantState.Listening || to is AssistantState.Stopped

            is AssistantState.Stopped ->
                to is AssistantState.Listening
        }
    }

    private fun AssistantState.label(): String = this::class.simpleName ?: toString()
}
