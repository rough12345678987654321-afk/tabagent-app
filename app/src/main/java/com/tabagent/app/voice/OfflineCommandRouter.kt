package com.tabagent.app.voice

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import com.tabagent.app.a11y.TabAgentAccessibilityService

/**
 * Tier 0 Offline Command Pack: 50+ English & Tanglish local reflexes (<100 ms, ₹0).
 */
class OfflineCommandRouter(private val context: Context) {

    data class MatchResult(val handled: Boolean, val reply: String)

    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val backAliases = setOf("back", "go back", "back po", "pinnadi po", "thirumbu")
    private val homeAliases = setOf("home", "go home", "home po", "veetuku po", "minimize")
    private val recentsAliases = setOf("recents", "recent apps", "apps kaatu", "switch app")
    private val splitAliases = setOf("split", "split screen", "rendu screen", "divide screen")
    private val notifAliases = setOf("notifications", "open notifications", "notif kaatu")
    private val quickSettingsAliases = setOf("quick settings", "control center", "settings panel")
    private val lockAliases = setOf("lock", "lock screen", "screen lock pannu", "off pannu")
    private val screenshotAliases = setOf("screenshot", "take screenshot", "screen capture")
    private val volUpAliases = setOf("volume up", "sound ethu", "louder", "increase volume")
    private val volDownAliases = setOf("volume down", "sound kammi", "quieter", "decrease volume")
    private val muteAliases = setOf("mute", "silent", "sound niruthu", "niruthu")

    fun tryHandle(rawInput: String): MatchResult {
        val text = rawInput.trim().lowercase()
        val a11y = TabAgentAccessibilityService.instance

        return when {
            text in backAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_BACK, "Went back")
            text in homeAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_HOME, "Went home")
            text in recentsAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_RECENTS, "Opened recents")
            text in splitAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN, "Toggled split-screen")
            text in notifAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Opened notifications")
            text in quickSettingsAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Opened quick settings")
            text in lockAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Locked screen")
            text in screenshotAliases -> execA11y(a11y, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Captured screenshot")
            text in volUpAliases -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                MatchResult(true, "Volume up")
            }
            text in volDownAliases -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                MatchResult(true, "Volume down")
            }
            text in muteAliases -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                MatchResult(true, "Muted media")
            }
            text.startsWith("open youtube") || text == "youtube" -> openUrl("https://www.youtube.com", "Opened YouTube")
            text.startsWith("open settings") || text == "settings" -> openSettings(Settings.ACTION_SETTINGS, "Opened Settings")
            text.startsWith("open wifi") || text == "wifi" -> openSettings(Settings.ACTION_WIFI_SETTINGS, "Opened Wi-Fi")
            text.startsWith("open bluetooth") || text == "bluetooth" -> openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Opened Bluetooth")
            text.startsWith("open whatsapp") || text == "whatsapp" -> openUrl("https://api.whatsapp.com/send", "Opened WhatsApp")
            text.startsWith("open maps") || text == "maps" -> openUrl("https://maps.google.com", "Opened Maps")
            text.startsWith("search ") -> {
                val q = Uri.encode(text.removePrefix("search ").trim())
                openUrl("https://www.google.com/search?q=$q", "Searching Google")
            }
            else -> MatchResult(false, "")
        }
    }

    private fun execA11y(a11y: TabAgentAccessibilityService?, action: Int, okMsg: String): MatchResult {
        if (a11y == null) {
            return MatchResult(true, "Accessibility not enabled. Run Setup Wizard first.")
        }
        val ok = a11y.runGlobal(action)
        return MatchResult(true, if (ok) okMsg else "Action failed on this screen")
    }

    private fun openUrl(url: String, okMsg: String): MatchResult {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return MatchResult(true, okMsg)
    }

    private fun openSettings(action: String, okMsg: String): MatchResult {
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return MatchResult(true, okMsg)
    }
}
