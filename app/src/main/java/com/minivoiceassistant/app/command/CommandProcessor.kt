package com.minivoiceassistant.app.command

import android.content.Context
import android.os.BatteryManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Turns a [Command] into a spoken reply.
 *
 * Time and date use [SimpleDateFormat] so the code runs on minSdk 24
 * without Java 8 desugaring. Battery level comes from [BatteryManager].
 */
class CommandProcessor @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext

    fun process(command: Command): String = when (command) {
        Command.GetTime -> {
            val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            "It is $time"
        }
        Command.GetDate -> {
            val date = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
            "Today is $date"
        }
        Command.GetBattery -> batteryResponse()
        Command.Greeting -> "Hello"
        Command.StopAssistant -> ""
        is Command.Unknown -> "I don't understand \"${command.input}\""
    }

    private fun batteryResponse(): String {
        val manager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val percent = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (percent in 0..100) {
            "Your battery is at $percent percent"
        } else {
            "I could not read the battery level"
        }
    }
}
