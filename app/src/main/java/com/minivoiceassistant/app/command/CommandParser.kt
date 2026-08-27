package com.minivoiceassistant.app.command

import javax.inject.Inject

/**
 * Maps recognized speech to a [Command] using simple keyword checks.
 *
 * Matching is case-insensitive. `stop` is checked first so
 * "stop assistant" is not treated as an unknown phrase.
 */
class CommandParser @Inject constructor() {

    fun parse(input: String): Command {
        val text = input.lowercase()
        return when {
            text.contains("stop") -> Command.StopAssistant
            text.contains("time") -> Command.GetTime
            text.contains("date") -> Command.GetDate
            text.contains("battery") -> Command.GetBattery
            text.contains("hello") -> Command.Greeting
            else -> Command.Unknown(input)
        }
    }
}
