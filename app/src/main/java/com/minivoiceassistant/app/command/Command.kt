package com.minivoiceassistant.app.command

/** Local, rule-based intents the assistant can handle. */
sealed interface Command {
    data object GetTime : Command
    data object GetDate : Command
    data object GetBattery : Command
    data object Greeting : Command
    data object StopAssistant : Command
    data class Unknown(val input: String) : Command
}
