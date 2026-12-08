package com.vyronai.mobile.voice

import android.content.Context
import android.media.AudioManager
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings

enum class MediaVolumeAction { UP, DOWN, MUTE, UNMUTE }

sealed class VoiceCommand {
    object OpenSettings : VoiceCommand()
    object OpenWifiSettings : VoiceCommand()
    object OpenBluetoothSettings : VoiceCommand()
    object OpenCamera : VoiceCommand()
    object CheckBatteryStatus : VoiceCommand()
    object CheckStorageStatus : VoiceCommand()
    object CheckCurrentTime : VoiceCommand()
    object CheckCurrentDate : VoiceCommand()
    object CheckCurrentDay : VoiceCommand()
    object CheckDeviceInfo : VoiceCommand()
    object OpenInstagramReels : VoiceCommand()
    data class DraftWhatsAppMessage(val phoneNumber: String, val message: String) : VoiceCommand()
    data class ShareText(val text: String) : VoiceCommand()
    data class CreateCalendarEvent(val title: String, val startMillis: Long, val endMillis: Long) : VoiceCommand()
    data class SearchYouTube(val query: String) : VoiceCommand()
    data class SearchWeb(val query: String) : VoiceCommand()
    data class FindOnMap(val place: String) : VoiceCommand()
    data class AdjustMediaVolume(val action: MediaVolumeAction) : VoiceCommand()
    data class OpenApp(val appName: String) : VoiceCommand()
    data class DialNumber(val number: String) : VoiceCommand()
    data class SetTimer(val seconds: Int) : VoiceCommand()
    data class SetAlarm(val hour: Int, val minutes: Int) : VoiceCommand()
}

object VoiceCommandRouter {
    private val timerPattern = Regex(
        """^(?:hey\s+(?:b[\s-]*one|bee\s+one)[, ]*)?(?:set )?timer for (\d{1,5}) (second|seconds|sec|minute|minutes|min|hour|hours)$""",
        RegexOption.IGNORE_CASE
    )
    private val alarmPattern = Regex(
        """^(?:please )?(?:set (?:an )?alarm for|wake me up at) (\d{1,2})(?::(\d{2}))?\s*(am|pm)?$""",
        RegexOption.IGNORE_CASE
    )
    private val youtubeSearchPattern = Regex("""^(?:please )?(?:search|find) (?:on )?youtube for (.{1,120})$""", RegexOption.IGNORE_CASE)
    private val webSearchPattern = Regex("""^(?:please )?(?:search|find) (?:on )?(?:google|the web|online) for (.{1,120})$""", RegexOption.IGNORE_CASE)
    private val mapSearchPattern = Regex("""^(?:please )?(?:navigate to|directions to|take me to|find on maps|show on map|search (?:on )?(?:google )?maps for) (.{1,120})$""", RegexOption.IGNORE_CASE)
    private val mapShowPattern = Regex("""^(?:please )?show me (.{1,120}) on (?:the )?map$""", RegexOption.IGNORE_CASE)
    private val volumeUpPattern = Regex("""^(?:please )?(?:increase|raise|turn up) (?:the )?(?:media )?volume$""", RegexOption.IGNORE_CASE)
    private val volumeDownPattern = Regex("""^(?:please )?(?:decrease|lower|turn down) (?:the )?(?:media )?volume$""", RegexOption.IGNORE_CASE)
    private val volumeMutePattern = Regex("""^(?:please )?mute (?:the )?(?:media )?volume$""", RegexOption.IGNORE_CASE)
    private val volumeUnmutePattern = Regex("""^(?:please )?unmute (?:the )?(?:media )?volume$""", RegexOption.IGNORE_CASE)
    private val whatsappDraftPattern = Regex(
        """^(?:send )?(?:a )?whatsapp message to ([+0-9() .-]{7,24}) saying (.{1,500})$""",
        RegexOption.IGNORE_CASE
    )
    private val shareTextPattern = Regex(
        """^(?:please )?share (?:this text|text|message)?\s*(.{1,500})$""",
        RegexOption.IGNORE_CASE
    )
    private val calendarEventPattern = Regex(
        """^(?:please )?(?:create|add) (?:a )?(?:calendar )?event (.{1,100}) on (\d{4}-\d{2}-\d{2}) at (\d{2}:\d{2}) for (\d{1,4}) minutes$""",
        RegexOption.IGNORE_CASE
    )
    private val dialPattern = Regex("""^(?:please )?(?:call|dial) ([+0-9() .-]{5,24})$""", RegexOption.IGNORE_CASE)
    private val openAppPattern = Regex("""^(?:open|launch|start) ([a-z0-9][a-z0-9 ._+-]{0,39})$""", RegexOption.IGNORE_CASE)
    private val supportedAppNames = setOf(
        "youtube", "cricfy", "instagram", "whatsapp", "linkedin",
        "chrome", "gmail", "googlemaps", "maps", "spotify",
        "facebook", "telegram", "x", "twitter", "reddit",
        "calculator", "calendar", "clock", "files", "contacts"
    )

    fun parse(raw: String): VoiceCommand? {
        // Preserve original message casing and punctuation for WhatsApp drafts.
        val preservedInput = raw.trim().replace(Regex("""\s+"""), " ")
        val alarmMatch = alarmPattern.matchEntire(preservedInput)
        if (alarmMatch != null) {
            val spokenHour = alarmMatch.groupValues[1].toIntOrNull() ?: return null
            val minutes = alarmMatch.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            val period = alarmMatch.groupValues[3].lowercase()
            val hour = when (period) {
                "am" -> if (spokenHour in 1..12) spokenHour % 12 else return null
                "pm" -> if (spokenHour in 1..12) (spokenHour % 12) + 12 else return null
                else -> spokenHour
            }
            if (hour !in 0..23 || minutes !in 0..59) return null
            return VoiceCommand.SetAlarm(hour, minutes)
        }

        val volumeAction = when {
            volumeUpPattern.matches(preservedInput) -> MediaVolumeAction.UP
            volumeDownPattern.matches(preservedInput) -> MediaVolumeAction.DOWN
            volumeMutePattern.matches(preservedInput) -> MediaVolumeAction.MUTE
            volumeUnmutePattern.matches(preservedInput) -> MediaVolumeAction.UNMUTE
            else -> null
        }
        if (volumeAction != null) return VoiceCommand.AdjustMediaVolume(volumeAction)

        val mapSearch = mapSearchPattern.matchEntire(preservedInput)
        val mapShow = mapShowPattern.matchEntire(preservedInput)
        val mapPlace = mapSearch?.groupValues?.get(1) ?: mapShow?.groupValues?.get(1)
        if (mapPlace != null) {
            val place = mapPlace.trim()
            return if (place.isNotBlank()) VoiceCommand.FindOnMap(place) else null
        }
        val webSearch = webSearchPattern.matchEntire(preservedInput)
        if (webSearch != null) {
            val query = webSearch.groupValues[1].trim()
            return if (query.isNotBlank()) VoiceCommand.SearchWeb(query) else null
        }
        val youtubeSearch = youtubeSearchPattern.matchEntire(preservedInput)
        if (youtubeSearch != null) {
            val query = youtubeSearch.groupValues[1].trim()
            return if (query.isNotBlank()) VoiceCommand.SearchYouTube(query) else null
        }
        val whatsappDraft = whatsappDraftPattern.matchEntire(preservedInput)
        if (whatsappDraft != null) {
            val phone = whatsappDraft.groupValues[1].filter { it.isDigit() }
            val message = whatsappDraft.groupValues[2].trim()
            return if (phone.length in 7..15 && message.isNotBlank()) {
                VoiceCommand.DraftWhatsAppMessage(phone, message)
            } else {
                null
            }
        }

        val eventMatch = calendarEventPattern.matchEntire(preservedInput)
        if (eventMatch != null) {
            val title = eventMatch.groupValues[1].trim()
            val durationMinutes = eventMatch.groupValues[4].toIntOrNull() ?: return null
            if (title.isBlank() || durationMinutes !in 1..1440) return null
            return try {
                val date = java.time.LocalDate.parse(eventMatch.groupValues[2])
                val time = java.time.LocalTime.parse(eventMatch.groupValues[3])
                val start = java.time.LocalDateTime.of(date, time).atZone(java.time.ZoneId.systemDefault())
                val end = start.plusMinutes(durationMinutes.toLong())
                VoiceCommand.CreateCalendarEvent(title, start.toInstant().toEpochMilli(), end.toInstant().toEpochMilli())
            } catch (_: java.time.DateTimeException) {
                null
            }
        }

        val shareMatch = shareTextPattern.matchEntire(preservedInput)
        if (shareMatch != null) {
            val shareContent = shareMatch.groupValues[1].trim()
            return if (shareContent.isNotBlank()) VoiceCommand.ShareText(shareContent) else null
        }

        val text = raw.trim().lowercase()
            .replace(Regex("""[.!?]+$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return when (text) {
            "open settings", "open phone settings", "settings" -> VoiceCommand.OpenSettings
            "open wifi settings", "open wi-fi settings", "turn on wifi", "turn on wi-fi" ->
                VoiceCommand.OpenWifiSettings
            "open bluetooth settings", "turn on bluetooth" -> VoiceCommand.OpenBluetoothSettings
            "open camera", "launch camera", "take a photo" -> VoiceCommand.OpenCamera
            "battery status", "check battery", "check my battery", "what is my battery level",
            "what is my battery percentage", "how much battery is left", "how much battery do i have" ->
                VoiceCommand.CheckBatteryStatus
            "storage status", "check storage", "check my storage", "how much storage is left",
            "how much free storage do i have", "check phone storage", "check internal storage" ->
                VoiceCommand.CheckStorageStatus
            "what time is it", "tell me the time", "current time", "what is the time" ->
                VoiceCommand.CheckCurrentTime
            "what is today's date", "what is the date today", "today's date", "current date" ->
                VoiceCommand.CheckCurrentDate
            "what day is it", "what day is today", "which day is it", "today's day" ->
                VoiceCommand.CheckCurrentDay
            "device info", "device information", "phone information", "what phone is this",
            "which phone am i using", "what android version is this", "android version" ->
                VoiceCommand.CheckDeviceInfo
            "open instagram reels", "open instagram and go to reels",
            "launch instagram reels", "start instagram reels" -> VoiceCommand.OpenInstagramReels
            // This opens LinkedIn only; the user remains in control of job search and applications.
            "open linkedin jobs", "open linkedin job search", "launch linkedin jobs",
            "find jobs on linkedin", "search jobs on linkedin" -> VoiceCommand.OpenApp("linkedin")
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
                    val dial = dialPattern.matchEntire(text)
                    if (dial != null) {
                        val number = dial.groupValues[1].filter { it.isDigit() }
                        if (number.length in 5..15) return VoiceCommand.DialNumber(number)
                    }
                    val app = openAppPattern.matchEntire(text)?.groupValues?.get(1)?.trim()
                        ?: return null
                    val normalized = normalizeAppName(app)
                    if (normalized in setOf("settings", "wifisettings", "bluetoothsettings", "camera")) {
                        null
                    } else {
                        val canonical = when (normalized) {
                            "ig", "insta" -> "instagram"
                            "whatsappmessenger" -> "whatsapp"
                            "googlemaps" -> "maps"
                            "twitter" -> "x"
                            "calc" -> "calculator"
                            "googlecalendar" -> "calendar"
                            "filemanager", "myfiles" -> "files"
                            "phonebook" -> "contacts"
                            else -> normalized
                        }
                        if (canonical !in supportedAppNames) null else VoiceCommand.OpenApp(canonical)
                    }
                }
            }
        }
    }

    fun execute(context: Context, raw: String): String? {
        val command = parse(raw) ?: return null
        if (command == VoiceCommand.OpenInstagramReels) {
            return AccessibilityCommandBridge.openInstagramReels(context)
        }
        if (command is VoiceCommand.CreateCalendarEvent) return createCalendarEvent(context, command)
        if (command is VoiceCommand.ShareText) return shareText(context, command.text)
        if (command is VoiceCommand.DraftWhatsAppMessage) {
            return openWhatsAppDraft(context, command)
        }
        if (command is VoiceCommand.SearchYouTube) return searchYouTube(context, command.query)
        if (command is VoiceCommand.SearchWeb) return searchWeb(context, command.query)
        if (command is VoiceCommand.FindOnMap) return findOnMap(context, command.place)
        if (command is VoiceCommand.AdjustMediaVolume) return adjustMediaVolume(context, command.action)
        if (command == VoiceCommand.CheckBatteryStatus) return checkBatteryStatus(context)
        if (command == VoiceCommand.CheckStorageStatus) return checkStorageStatus(context)
        if (command == VoiceCommand.CheckCurrentTime) return currentTime()
        if (command == VoiceCommand.CheckCurrentDate) return currentDate()
        if (command == VoiceCommand.CheckCurrentDay) return currentDay()
        if (command == VoiceCommand.CheckDeviceInfo) return deviceInfo()
        if (command is VoiceCommand.OpenApp) return openInstalledApp(context, command.appName)

        val intent = when (command) {
            VoiceCommand.OpenSettings -> Intent(Settings.ACTION_SETTINGS)
            VoiceCommand.OpenWifiSettings -> Intent(Settings.ACTION_WIFI_SETTINGS)
            VoiceCommand.OpenBluetoothSettings -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            VoiceCommand.OpenCamera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            VoiceCommand.CheckBatteryStatus -> return checkBatteryStatus(context)
            VoiceCommand.CheckStorageStatus -> return checkStorageStatus(context)
            VoiceCommand.CheckCurrentTime -> return currentTime()
            VoiceCommand.CheckCurrentDate -> return currentDate()
            VoiceCommand.CheckCurrentDay -> return currentDay()
            VoiceCommand.CheckDeviceInfo -> return deviceInfo()
            is VoiceCommand.DialNumber -> Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + command.number))
            is VoiceCommand.SetAlarm -> Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, command.hour)
                putExtra(AlarmClock.EXTRA_MINUTES, command.minutes)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                putExtra(AlarmClock.EXTRA_MESSAGE, "B-ONE alarm")
            }
            is VoiceCommand.SetTimer -> Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, command.seconds)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                putExtra(AlarmClock.EXTRA_MESSAGE, "B-ONE timer")
            }
            VoiceCommand.OpenInstagramReels -> return AccessibilityCommandBridge.openInstagramReels(context)
            is VoiceCommand.DraftWhatsAppMessage -> return openWhatsAppDraft(context, command)
            is VoiceCommand.ShareText -> return shareText(context, command.text)
            is VoiceCommand.CreateCalendarEvent -> return createCalendarEvent(context, command)
            is VoiceCommand.ShareText -> return shareText(context, command.text)
            is VoiceCommand.CreateCalendarEvent -> return createCalendarEvent(context, command)
            is VoiceCommand.SearchYouTube -> return searchYouTube(context, command.query)
            is VoiceCommand.SearchWeb -> return searchWeb(context, command.query)
            is VoiceCommand.FindOnMap -> return findOnMap(context, command.place)
            is VoiceCommand.AdjustMediaVolume -> return adjustMediaVolume(context, command.action)
            is VoiceCommand.OpenApp -> return openInstalledApp(context, command.appName)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(intent)
            when (command) {
                VoiceCommand.OpenSettings -> "Opening phone settings."
                VoiceCommand.OpenWifiSettings -> "Opening Wi-Fi settings. You can confirm the change there."
                VoiceCommand.OpenBluetoothSettings -> "Opening Bluetooth settings. You can confirm the change there."
                VoiceCommand.OpenCamera -> "Opening camera."
                VoiceCommand.CheckBatteryStatus -> "Checking battery status."
                VoiceCommand.CheckStorageStatus -> "Checking internal storage."
                VoiceCommand.CheckCurrentTime -> "The current time is " + currentTime() + "."
                VoiceCommand.CheckCurrentDate -> "Today's date is " + currentDate() + "."
                VoiceCommand.CheckCurrentDay -> "Today is " + currentDay() + "."
                is VoiceCommand.DialNumber -> "Opening the dialler. Review the number before placing the call."
                is VoiceCommand.SetTimer -> "Opening the clock app to set your timer."
                is VoiceCommand.SetAlarm -> "Opening the clock app to review and save your alarm."
                VoiceCommand.OpenInstagramReels -> "Opening Instagram Reels."
                is VoiceCommand.DraftWhatsAppMessage -> "Opening WhatsApp with a draft. Review it and tap Send yourself."
                is VoiceCommand.ShareText -> "Opening the Android share sheet. Choose an app and confirm sharing yourself."
                is VoiceCommand.CreateCalendarEvent -> "Opening Calendar to review and save your event."
                is VoiceCommand.ShareText -> "Opening the Android share sheet. Choose an app and confirm sharing yourself."
                is VoiceCommand.SearchYouTube -> "Opening YouTube search results. Choose a video yourself."
                is VoiceCommand.SearchWeb -> "Opening Google search results in your browser."
                is VoiceCommand.FindOnMap -> "Showing the place on the map. Choose your route yourself."
                is VoiceCommand.AdjustMediaVolume -> "Adjusting media volume."
                is VoiceCommand.OpenApp -> "Opening " + command.appName + "."
            }
        } catch (_: Exception) {
            "I couldn't open that feature on this phone."
        }
    }





    private fun currentTime(): String =
        java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date())

    private fun currentDate(): String =
        java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date())

    private fun currentDay(): String =
        java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault()).format(java.util.Date())

    private fun deviceInfo(): String {
        val manufacturer = android.os.Build.MANUFACTURER.orEmpty().trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.getDefault()) else it.toString() }
        val model = android.os.Build.MODEL.orEmpty().trim()
        val androidVersion = android.os.Build.VERSION.RELEASE.orEmpty().trim()
        val deviceName = listOf(manufacturer, model).filter { it.isNotBlank() }
            .distinct().joinToString(" ")
        val versionText = if (androidVersion.isNotBlank()) "Android version $androidVersion" else "Android version unavailable"
        return if (deviceName.isNotBlank()) "This phone is $deviceName. $versionText."
            else "Phone model unavailable. $versionText."
    }

    private fun checkStorageStatus(context: Context): String {
        return try {
            val stats = android.os.StatFs(android.os.Environment.getDataDirectory().path)
            val availableBytes = stats.availableBytes
            val totalBytes = stats.totalBytes
            if (availableBytes < 0L || totalBytes <= 0L || availableBytes > totalBytes) {
                return "I couldn't read internal storage details on this phone."
            }
            fun formatSize(bytes: Long): String {
                val gib = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                return if (gib >= 1.0) String.format(java.util.Locale.US, "%.1f GB", gib)
                    else String.format(java.util.Locale.US, "%.0f MB", bytes.toDouble() / (1024.0 * 1024.0))
            }
            "Your phone has ${formatSize(availableBytes)} of internal storage available, out of ${formatSize(totalBytes)} total."
        } catch (_: Exception) {
            "I couldn't read internal storage details on this phone."
        }
    }

    private fun checkBatteryStatus(context: Context): String {
        return try {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
            val batteryIntent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val reportedCapacity = batteryManager.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val level = if (reportedCapacity in 0..100) {
                reportedCapacity
            } else {
                val rawLevel = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (rawLevel >= 0 && scale > 0) (rawLevel * 100) / scale else -1
            }
            if (level !in 0..100) return "I couldn't read the battery level on this phone."
            val status = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
                status == android.os.BatteryManager.BATTERY_STATUS_FULL
            "Your battery is at $level percent. " + if (charging) "The phone is charging." else "The phone is not charging."
        } catch (_: Exception) {
            "I couldn't read the battery status on this phone."
        }
    }

    private fun adjustMediaVolume(context: Context, action: MediaVolumeAction): String {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val direction = when (action) {
                MediaVolumeAction.UP -> AudioManager.ADJUST_RAISE
                MediaVolumeAction.DOWN -> AudioManager.ADJUST_LOWER
                MediaVolumeAction.MUTE -> AudioManager.ADJUST_MUTE
                MediaVolumeAction.UNMUTE -> AudioManager.ADJUST_UNMUTE
            }
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI
            )
            when (action) {
                MediaVolumeAction.UP -> "Media volume increased."
                MediaVolumeAction.DOWN -> "Media volume decreased."
                MediaVolumeAction.MUTE -> "Media audio muted."
                MediaVolumeAction.UNMUTE -> "Media audio unmuted."
            }
        } catch (_: Exception) {
            "I couldn't adjust media volume on this phone."
        }
    }

    private fun findOnMap(context: Context, place: String): String {
        val uri = Uri.parse("geo:0,0?q=" + Uri.encode(place))
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Showing the place on the map. Choose your route yourself."
        } catch (_: Exception) {
            "I couldn't open a maps app on this phone. No route was started."
        }
    }

    private fun searchWeb(context: Context, query: String): String {
        val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening Google search results in your browser."
        } catch (_: Exception) {
            "I couldn't open web search. No search was performed."
        }
    }

    private fun searchYouTube(context: Context, query: String): String {
        val uri = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening YouTube search results. Choose a video yourself."
        } catch (_: Exception) {
            "I couldn't open YouTube search. No video was played."
        }
    }

    private fun createCalendarEvent(context: Context, command: VoiceCommand.CreateCalendarEvent): String {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = android.provider.CalendarContract.Events.CONTENT_URI
            putExtra(android.provider.CalendarContract.Events.TITLE, command.title)
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, command.startMillis)
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, command.endMillis)
            putExtra(android.provider.CalendarContract.Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
        }
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening Calendar to review and save your event."
        } catch (_: Exception) {
            "I couldn't open a calendar app. No event was created."
        }
    }

    private fun shareText(context: Context, text: String): String {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return try {
            context.startActivity(
                Intent.createChooser(sendIntent, "Share with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            "Opening the Android share sheet. Choose an app and confirm sharing yourself."
        } catch (_: Exception) {
            "I couldn't open the share sheet. Nothing was shared."
        }
    }

    private fun openWhatsAppDraft(context: Context, command: VoiceCommand.DraftWhatsAppMessage): String {
        val uri = Uri.parse(
            "https://wa.me/" + command.phoneNumber + "?text=" + Uri.encode(command.message)
        )
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening WhatsApp with your message drafted. Review it and tap Send yourself."
        } catch (_: Exception) {
            "I couldn't open a WhatsApp chat for that number. No message was sent."
        }
    }

    private fun openInstalledApp(context: Context, requestedName: String): String {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = try {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(launcherIntent, 0)
        } catch (_: Exception) {
            emptyList()
        }
        val uniqueActivities = activities.distinctBy { it.activityInfo.packageName }
        val requested = normalizeAppName(requestedName)
        val exact = uniqueActivities.filter {
            normalizeAppName(it.loadLabel(context.packageManager).toString()) == requested
        }
        val candidates = if (exact.isNotEmpty()) exact else uniqueActivities.filter {
            normalizeAppName(it.loadLabel(context.packageManager).toString()).startsWith(requested)
        }
        if (candidates.isEmpty()) return "I couldn't find an installed app named $requestedName."
        if (candidates.size > 1) {
            return "I found more than one app matching $requestedName. Please say its full app name."
        }
        val activity = candidates.first().activityInfo
        val launchIntent = context.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?: return "I found $requestedName, but Android did not provide a launch action."
        return try {
            context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening " + activity.loadLabel(context.packageManager) + "."
        } catch (_: Exception) {
            "Android couldn't open $requestedName."
        }
    }

    private fun normalizeAppName(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }
}
