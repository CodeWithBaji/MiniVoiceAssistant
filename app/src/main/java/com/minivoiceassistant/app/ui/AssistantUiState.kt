package com.minivoiceassistant.app.ui

import com.minivoiceassistant.app.assistant.AssistantState

/**
 * Immutable snapshot the Compose UI renders.
 *
 * [lastCommand] and [lastResponse] are kept after the state machine
 * leaves Processing/Speaking so the screen can still show the last turn.
 */
data class AssistantUiState(
    val assistantState: AssistantState = AssistantState.Idle,
    val lastCommand: String? = null,
    val lastResponse: String? = null
) {
    val isRunning: Boolean
        get() = when (assistantState) {
            is AssistantState.Listening,
            is AssistantState.Processing,
            is AssistantState.Speaking -> true
            else -> false
        }

    val canStart: Boolean
        get() = !isRunning

    val canStop: Boolean
        get() = assistantState !is AssistantState.Idle &&
            assistantState !is AssistantState.Stopped
}
