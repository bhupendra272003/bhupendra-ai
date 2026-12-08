package com.vyronai.mobile.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandRouterTest {
    @Test fun parsesSafeSystemActions() {
        assertEquals(VoiceCommand.OpenSettings, VoiceCommandRouter.parse("open settings"))
        assertEquals(VoiceCommand.OpenWifiSettings, VoiceCommandRouter.parse("open Wi-Fi settings"))
        assertEquals(VoiceCommand.OpenBluetoothSettings, VoiceCommandRouter.parse("turn on bluetooth"))
        assertEquals(VoiceCommand.OpenCamera, VoiceCommandRouter.parse("take a photo"))
    }

    @Test fun parsesInstalledAppLaunchRequests() {
        assertEquals(VoiceCommand.OpenApp("youtube"), VoiceCommandRouter.parse("open YouTube"))
        assertEquals(VoiceCommand.OpenApp("cricfy"), VoiceCommandRouter.parse("start Cricfy"))
        assertEquals(VoiceCommand.OpenApp("instagram"), VoiceCommandRouter.parse("launch Instagram"))
        assertEquals(VoiceCommand.OpenApp("whatsapp"), VoiceCommandRouter.parse("open WhatsApp Messenger"))
        assertEquals(VoiceCommand.OpenApp("instagram"), VoiceCommandRouter.parse("open insta"))
        assertEquals(VoiceCommand.OpenApp("linkedin"), VoiceCommandRouter.parse("open LinkedIn jobs"))
        assertEquals(VoiceCommand.OpenApp("linkedin"), VoiceCommandRouter.parse("open LinkedIn job search"))
        assertEquals(VoiceCommand.OpenApp("linkedin"), VoiceCommandRouter.parse("find jobs on LinkedIn"))
        assertNull(VoiceCommandRouter.parse("open Instagram and go to messages"))
    }

    @Test fun parsesEssentialEverydayAppLaunchRequests() {
        assertEquals(VoiceCommand.OpenApp("calculator"), VoiceCommandRouter.parse("open calculator"))
        assertEquals(VoiceCommand.OpenApp("calendar"), VoiceCommandRouter.parse("open calendar"))
        assertEquals(VoiceCommand.OpenApp("clock"), VoiceCommandRouter.parse("open clock"))
        assertEquals(VoiceCommand.OpenApp("files"), VoiceCommandRouter.parse("open files"))
        assertEquals(VoiceCommand.OpenApp("contacts"), VoiceCommandRouter.parse("open contacts"))
        assertEquals(VoiceCommand.OpenApp("calculator"), VoiceCommandRouter.parse("open calc"))
        assertEquals(VoiceCommand.OpenApp("calendar"), VoiceCommandRouter.parse("open Google Calendar"))
        assertEquals(VoiceCommand.OpenApp("files"), VoiceCommandRouter.parse("open file manager"))
        assertNull(VoiceCommandRouter.parse("delete files"))
    }

    @Test fun parsesOnlyExplicitInstagramReelsNavigation() {
        assertEquals(VoiceCommand.OpenInstagramReels, VoiceCommandRouter.parse("open Instagram Reels"))
        assertEquals(VoiceCommand.OpenInstagramReels, VoiceCommandRouter.parse("open Instagram and go to Reels"))
        assertEquals(VoiceCommand.OpenInstagramReels, VoiceCommandRouter.parse("launch instagram reels"))
        assertNull(VoiceCommandRouter.parse("open Instagram and send a message"))
    }

    @Test fun parsesYouTubeSearchAndPreservesQueryText() {
        assertEquals(
            VoiceCommand.SearchYouTube("Virat Kohli best innings 2026"),
            VoiceCommandRouter.parse("Search YouTube for Virat Kohli best innings 2026")
        )
        assertEquals(
            VoiceCommand.SearchYouTube("Power BI interview preparation"),
            VoiceCommandRouter.parse("find on YouTube for Power BI interview preparation")
        )
        assertNull(VoiceCommandRouter.parse("search YouTube for"))
        assertNull(VoiceCommandRouter.parse("search YouTube for " + "x".repeat(121)))
    }

    @Test fun parsesCalendarEventRequestsAndRejectsInvalidDetails() {
        val parsed = VoiceCommandRouter.parse(
            "create calendar event Project review on 2026-12-09 at 14:30 for 45 minutes"
        )
        assertTrue(parsed is VoiceCommand.CreateCalendarEvent)
        parsed as VoiceCommand.CreateCalendarEvent
        assertEquals("Project review", parsed.title)
        assertEquals(45L * 60_000L, parsed.endMillis - parsed.startMillis)

        assertNull(VoiceCommandRouter.parse("create event Meeting on 2026-02-30 at 14:30 for 45 minutes"))
        assertNull(VoiceCommandRouter.parse("create event Meeting on 2026-12-09 at 25:30 for 45 minutes"))
        assertNull(VoiceCommandRouter.parse("create event Meeting on 2026-12-09 at 14:30 for 0 minutes"))
        assertNull(VoiceCommandRouter.parse("create event Meeting on 2026-12-09 at 14:30 for 1441 minutes"))
    }

    @Test fun parsesShareTextRequestsWithoutSendingAutomatically() {
        assertEquals(
            VoiceCommand.ShareText("Hello from B-ONE!"),
            VoiceCommandRouter.parse("share text Hello from B-ONE!")
        )
        assertEquals(
            VoiceCommand.ShareText("Meeting notes for tomorrow"),
            VoiceCommandRouter.parse("please share this text Meeting notes for tomorrow")
        )
        assertEquals(
            VoiceCommand.ShareText("https://example.com"),
            VoiceCommandRouter.parse("share https://example.com")
        )
        assertNull(VoiceCommandRouter.parse("share"))
        assertNull(VoiceCommandRouter.parse("share text " + "x".repeat(501)))
    }

    @Test fun parsesGoogleWebSearchAndPreservesQueryText() {
        assertEquals(
            VoiceCommand.SearchWeb("latest Android privacy settings"),
            VoiceCommandRouter.parse("Search Google for latest Android privacy settings")
        )
        assertEquals(
            VoiceCommand.SearchWeb("Power BI DAX interview questions"),
            VoiceCommandRouter.parse("find on the web for Power BI DAX interview questions")
        )
        assertEquals(
            VoiceCommand.SearchWeb("Udaipur weather tomorrow"),
            VoiceCommandRouter.parse("search online for Udaipur weather tomorrow")
        )
        assertNull(VoiceCommandRouter.parse("search Google for"))
        assertNull(VoiceCommandRouter.parse("search Google for " + "x".repeat(121)))
    }

    @Test fun parsesStorageStatusRequests() {
        assertEquals(VoiceCommand.CheckStorageStatus, VoiceCommandRouter.parse("storage status"))
        assertEquals(VoiceCommand.CheckStorageStatus, VoiceCommandRouter.parse("check my storage"))
        assertEquals(VoiceCommand.CheckStorageStatus, VoiceCommandRouter.parse("how much storage is left"))
        assertEquals(VoiceCommand.CheckStorageStatus, VoiceCommandRouter.parse("check internal storage"))
        assertNull(VoiceCommandRouter.parse("delete my storage"))
    }

    @Test fun parsesBatteryStatusRequests() {
        assertEquals(VoiceCommand.CheckBatteryStatus, VoiceCommandRouter.parse("battery status"))
        assertEquals(VoiceCommand.CheckBatteryStatus, VoiceCommandRouter.parse("check my battery"))
        assertEquals(VoiceCommand.CheckBatteryStatus, VoiceCommandRouter.parse("what is my battery level"))
        assertEquals(VoiceCommand.CheckBatteryStatus, VoiceCommandRouter.parse("how much battery is left"))
        assertNull(VoiceCommandRouter.parse("replace my battery"))
    }

    @Test fun parsesMediaVolumeCommands() {
        assertEquals(
            VoiceCommand.AdjustMediaVolume(MediaVolumeAction.UP),
            VoiceCommandRouter.parse("increase volume")
        )
        assertEquals(
            VoiceCommand.AdjustMediaVolume(MediaVolumeAction.DOWN),
            VoiceCommandRouter.parse("turn down media volume")
        )
        assertEquals(
            VoiceCommand.AdjustMediaVolume(MediaVolumeAction.MUTE),
            VoiceCommandRouter.parse("mute volume")
        )
        assertEquals(
            VoiceCommand.AdjustMediaVolume(MediaVolumeAction.UNMUTE),
            VoiceCommandRouter.parse("unmute media volume")
        )
        assertNull(VoiceCommandRouter.parse("increase phone brightness"))
    }

    @Test fun parsesMapPlaceSearchAndPreservesDestination() {
        assertEquals(
            VoiceCommand.FindOnMap("City Palace, Udaipur"),
            VoiceCommandRouter.parse("navigate to City Palace, Udaipur")
        )
        assertEquals(
            VoiceCommand.FindOnMap("Railway Station Udaipur"),
            VoiceCommandRouter.parse("take me to Railway Station Udaipur")
        )
        assertEquals(
            VoiceCommand.FindOnMap("Fateh Sagar Lake"),
            VoiceCommandRouter.parse("find on maps Fateh Sagar Lake")
        )
        assertEquals(
            VoiceCommand.FindOnMap("Sajjangarh Monsoon Palace"),
            VoiceCommandRouter.parse("search Google Maps for Sajjangarh Monsoon Palace")
        )
        assertEquals(
            VoiceCommand.FindOnMap("City Palace Udaipur"),
            VoiceCommandRouter.parse("show me City Palace Udaipur on the map")
        )
        assertEquals(
            VoiceCommand.FindOnMap("Railway Station Udaipur"),
            VoiceCommandRouter.parse("search maps for Railway Station Udaipur")
        )
        assertNull(VoiceCommandRouter.parse("navigate to"))
        assertNull(VoiceCommandRouter.parse("navigate to " + "x".repeat(121)))
    }

    @Test fun parsesWhatsAppDraftWithoutLosingMessageCapitalization() {
        assertEquals(
            VoiceCommand.DraftWhatsAppMessage("919876543210", "Hello Rahul, I'll reach by 6 PM!"),
            VoiceCommandRouter.parse("Send WhatsApp message to +91 98765 43210 saying Hello Rahul, I'll reach by 6 PM!")
        )
        assertNull(VoiceCommandRouter.parse("send WhatsApp message to Rahul saying hello"))
        assertNull(VoiceCommandRouter.parse("send WhatsApp message to +91 123 saying hello"))
    }

    @Test fun parsesOfflineDateAndTimeRequests() {
        assertEquals(VoiceCommand.CheckCurrentTime, VoiceCommandRouter.parse("what time is it"))
        assertEquals(VoiceCommand.CheckCurrentTime, VoiceCommandRouter.parse("tell me the time"))
        assertEquals(VoiceCommand.CheckCurrentDate, VoiceCommandRouter.parse("what is today's date"))
        assertEquals(VoiceCommand.CheckCurrentDate, VoiceCommandRouter.parse("current date"))
        assertEquals(VoiceCommand.CheckCurrentDay, VoiceCommandRouter.parse("what day is today"))
        assertEquals(VoiceCommand.CheckCurrentDay, VoiceCommandRouter.parse("which day is it"))
        assertNull(VoiceCommandRouter.parse("change today's date"))
    }

    @Test fun parsesOfflineDeviceInformationRequests() {
        assertEquals(VoiceCommand.CheckDeviceInfo, VoiceCommandRouter.parse("device info"))
        assertEquals(VoiceCommand.CheckDeviceInfo, VoiceCommandRouter.parse("phone information"))
        assertEquals(VoiceCommand.CheckDeviceInfo, VoiceCommandRouter.parse("what phone is this"))
        assertEquals(VoiceCommand.CheckDeviceInfo, VoiceCommandRouter.parse("which phone am I using"))
        assertEquals(VoiceCommand.CheckDeviceInfo, VoiceCommandRouter.parse("android version"))
        assertNull(VoiceCommandRouter.parse("change my android version"))
    }

    @Test fun parsesAlarmRequestsWithTwelveAndTwentyFourHourTimes() {
        assertEquals(VoiceCommand.SetAlarm(6, 30), VoiceCommandRouter.parse("set alarm for 6:30 am"))
        assertEquals(VoiceCommand.SetAlarm(18, 5), VoiceCommandRouter.parse("wake me up at 6:05 pm"))
        assertEquals(VoiceCommand.SetAlarm(6, 30), VoiceCommandRouter.parse("please set an alarm for 6:30"))
        assertEquals(VoiceCommand.SetAlarm(0, 0), VoiceCommandRouter.parse("set alarm for 12 am"))
        assertEquals(VoiceCommand.SetAlarm(12, 0), VoiceCommandRouter.parse("set alarm for 12 pm"))
        assertNull(VoiceCommandRouter.parse("set alarm for 13 pm"))
        assertNull(VoiceCommandRouter.parse("set alarm for 6:75 am"))
        assertNull(VoiceCommandRouter.parse("set alarm for tomorrow"))
    }

    @Test fun parsesTimersWithUnitConversionAndBounds() {
        assertEquals(VoiceCommand.SetTimer(300), VoiceCommandRouter.parse("set timer for 5 minutes"))
        assertEquals(VoiceCommand.SetTimer(90), VoiceCommandRouter.parse("timer for 90 seconds"))
        assertEquals(VoiceCommand.SetTimer(3600), VoiceCommandRouter.parse("set timer for 1 hour"))
        assertEquals(VoiceCommand.SetTimer(300), VoiceCommandRouter.parse("hey B-One set timer for 5 minutes"))
        assertNull(VoiceCommandRouter.parse("set timer for 0 seconds"))
        assertNull(VoiceCommandRouter.parse("set timer for 25 hours"))
        assertNull(VoiceCommandRouter.parse("hey vyron set timer for 5 minutes"))
    }

    @Test fun dialCommandOnlyOpensDiallerWithDigits() {
        assertEquals(VoiceCommand.DialNumber("9876543210"), VoiceCommandRouter.parse("call 98765 43210"))
        assertNull(VoiceCommandRouter.parse("call emergency services"))
        assertNull(VoiceCommandRouter.parse("call 123"))
    }

    @Test fun unknownOrAmbiguousCommandsStayInChat() {
        assertNull(VoiceCommandRouter.parse("turn off all security"))
        assertNull(VoiceCommandRouter.parse("send money to Rahul"))
    }
}
