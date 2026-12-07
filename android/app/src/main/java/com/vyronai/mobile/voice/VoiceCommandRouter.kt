package com.vyronai.mobile.voice

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.net.Uri

sealed class VoiceCommand {
    object OpenSettings : VoiceCommand()
    object OpenWifiSettings : VoiceCommand()
    object OpenBluetoothSettings : VoiceCommand()
    object OpenCamera : VoiceCommand()
    data class DialNumber(val number: String) : VoiceCommand()
    data class SetTimer(val seconds: Int) : VoiceCommand()
}

object VoiceCommandRouter {
    private val timerPattern = Regex(
        """^(?:hey vyron[, ]*)?(?:set )?timer for (\\d{1,5}) (second|seconds|sec|minute|minutes|min|hour|hours)$""",
        RegexOption.IGNORE_CASE
    )
    private val dialPattern = Regex("""^(?:please )?(?:call|dial) ([+0-9() .-]{5,24})$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): VoiceCommand? {
        val text = raw.trim().lowercase().replace(Regex("""[.!?]+$"""), "").trim()
        return when (text) {
            "open settings", "open phone settings", "settings" -> VoiceCommand.OpenSettings
            "open wifi settings", "open wi-fi settings", "turn on wifi", "turn on wi-fi" ->
                VoiceCommand.OpenWifiSettings
            "open bluetooth settings", "turn on bluetooth" -> VoiceCommand.OpenBluetoothSettings
            "open camera", "launch camera", "take a photo" -> VoiceCommand.OpenCamera
            else -> {
                val timer = timerPattern.matchEntire(text)
                if (timer != null) {
                    val amount = timer.groupValues[1].toIntOrNull() ?: return null
                    val multiplier = when (timer.groupValues[2].lowercase()) {
                        "second", "seconds", "sec" -> 1
                        "minute", "minutes", "min" -> 60
                        "hour", "hours" -> 3600
                        else -> return null
                    }
                    val seconds = amount.toLong() * multiplier
                    if (seconds !in 1..86_400) null else VoiceCommand.SetTimer(seconds.toInt())
                } else {
                    val dial = dialPattern.matchEntire(text) ?: return null
                    val number = dial.groupValues[1].filter { it.isDigit() }
                    if (number.length in 5..15) VoiceCommand.DialNumber(number) else null
                }
            }
        }
    }

    /** Opens user-confirmable Android system surfaces; never places a call or changes a setting silently. */
    fun execute(context: Context, raw: String): String? {
        val command = parse(raw) ?: return null
        val intent = when (command) {
            VoiceCommand.OpenSettings -> Intent(Settings.ACTION_SETTINGS)
            VoiceCommand.OpenWifiSettings -> Intent(Settings.ACTION_WIFI_SETTINGS)
            VoiceCommand.OpenBluetoothSettings -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            VoiceCommand.OpenCamera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            is VoiceCommand.DialNumber -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:${command.number}"))
            is VoiceCommand.SetTimer -> Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, command.seconds)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                putExtra(AlarmClock.EXTRA_MESSAGE, "VYRON timer")
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(intent)
            when (command) {
                VoiceCommand.OpenSettings -> "Opening phone settings."
                VoiceCommand.OpenWifiSettings -> "Opening Wi-Fi settings. You can confirm the change there."
                VoiceCommand.OpenBluetoothSettings -> "Opening Bluetooth settings. You can confirm the change there."
                VoiceCommand.OpenCamera -> "Opening camera."
                is VoiceCommand.DialNumber -> "Opening the dialler. Review the number before placing the call."
                is VoiceCommand.SetTimer -> "Opening the clock app to set your timer."
            }
        } catch (_: Exception) {
            "I couldn't open that feature on this phone."
        }
    }
}
