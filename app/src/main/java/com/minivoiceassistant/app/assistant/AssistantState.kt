package com.minivoiceassistant.app.assistant

/**
 * Finite set of states the assistant can occupy.
 *
 * Only [AssistantStateMachine] may produce a new value. The UI renders
 * this type; it must not invent transitions of its own.
 */
sealed interface AssistantState {

    /** App launched, or the session has not been started. */
    data object Idle : AssistantState

    /** Microphone is open and waiting for a spoken command. */
    data object Listening : AssistantState

    /** Final speech text is being parsed into a response. */
    data class Processing(
        val command: String
    ) : AssistantState

    /** Text-to-speech is playing [response]. */
    data class Speaking(
        val response: String
    ) : AssistantState

    /** A failure the user can retry from with Start. */
    data class Error(
        val message: String
    ) : AssistantState

    /** User stopped the session. Start is allowed again. */
    data object Stopped : AssistantState
}
