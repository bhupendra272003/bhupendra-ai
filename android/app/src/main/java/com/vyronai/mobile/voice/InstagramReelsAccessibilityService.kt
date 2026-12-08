package com.vyronai.mobile.voice

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Narrow, opt-in navigation helper. Android only runs this service after the user
 * explicitly enables it in Accessibility settings. It observes Instagram only
 * and performs one exact "Reels" tab click after a matching voice request.
 */
object AccessibilityCommandBridge {
    private const val INSTAGRAM_PACKAGE = "com.instagram.android"
    @Volatile private var reelsRequestAt: Long = 0L

    fun openInstagramReels(context: Context): String {
        if (!isEnabled(context)) {
            return try {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                "Please enable BHUPENDRA'S AI Instagram navigation in Accessibility settings, then say the command again."
            } catch (_: Exception) {
                "Open Android Accessibility settings and enable BHUPENDRA'S AI Instagram navigation first."
            }
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(INSTAGRAM_PACKAGE)
            ?: return "Instagram is not installed on this phone."
        reelsRequestAt = SystemClock.elapsedRealtime()
        return try {
            context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening Instagram. I'll select Reels if its tab is available."
        } catch (_: Exception) {
            reelsRequestAt = 0L
            "Android couldn't open Instagram."
        }
    }

    fun hasPendingInstagramReelsRequest(): Boolean {
        val requestedAt = reelsRequestAt
        if (requestedAt == 0L) return false
        if (SystemClock.elapsedRealtime() - requestedAt > 15_000L) {
            reelsRequestAt = 0L
            return false
        }
        return true
    }

    fun clearInstagramReelsRequest() {
        reelsRequestAt = 0L
    }

    private fun isEnabled(context: Context): Boolean {
        val expected = ComponentName(
            context,
            InstagramReelsAccessibilityService::class.java
        ).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private const val INSTAGRAM_PACKAGE_UNUSED = "com.instagram.android"
}

class InstagramReelsAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !AccessibilityCommandBridge.hasPendingInstagramReelsRequest()) return
        if (event.packageName?.toString() != INSTAGRAM_PACKAGE) return

        val root = rootInActiveWindow ?: return
        val candidates = try {
            root.findAccessibilityNodeInfosByText("Reels")
        } catch (_: Exception) {
            emptyList<AccessibilityNodeInfo>()
        }

        for (candidate in candidates) {
            val exactText = candidate.text?.toString()?.trim()
                ?.equals("Reels", ignoreCase = true) == true
            val exactDescription = candidate.contentDescription?.toString()?.trim()
                ?.equals("Reels", ignoreCase = true) == true
            if (!exactText && !exactDescription) continue

            var clickable: AccessibilityNodeInfo? = candidate
            repeat(5) {
                if (clickable != null && !clickable!!.isClickable) {
                    clickable = clickable!!.parent
                }
            }
            val clicked = clickable?.takeIf { it.isClickable }
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
            if (clicked) {
                AccessibilityCommandBridge.clearInstagramReelsRequest()
                return
            }
        }
    }

    override fun onInterrupt() {
        AccessibilityCommandBridge.clearInstagramReelsRequest()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityCommandBridge.clearInstagramReelsRequest()
    }

    companion object {
        private const val INSTAGRAM_PACKAGE = "com.instagram.android"
    }
}
