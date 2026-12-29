package com.swaracontrol.app.voice

sealed class VoiceCommand {
    // System navigation
    data object Back : VoiceCommand()
    data object Home : VoiceCommand()
    data object Recents : VoiceCommand()
    data object Notifications : VoiceCommand()
    data object QuickSettings : VoiceCommand()
    data object LockScreen : VoiceCommand()
    data object Screenshot : VoiceCommand()
    data object PowerDialog : VoiceCommand()

    // Scrolling & gestures
    data object ScrollDown : VoiceCommand()
    data object ScrollUp : VoiceCommand()
    data object SwipeLeft : VoiceCommand()
    data object SwipeRight : VoiceCommand()

    // On-screen interaction
    data class ClickText(val label: String) : VoiceCommand()
    data class TypeText(val text: String) : VoiceCommand()

    // Audio & media
    data object VolumeUp : VoiceCommand()
    data object VolumeDown : VoiceCommand()
    data object Mute : VoiceCommand()
    data object Unmute : VoiceCommand()
    data object MediaPlayPause : VoiceCommand()
    data object MediaNext : VoiceCommand()
    data object MediaPrevious : VoiceCommand()

    // Device controls & settings
    data class SetFlashlight(val enabled: Boolean) : VoiceCommand()
    data class OpenSettings(val section: String? = null) : VoiceCommand()

    // Apps, calls, web search, alarm
    data class OpenApp(val appName: String) : VoiceCommand()
    data class CallContact(val target: String) : VoiceCommand()
    data class WebSearch(val query: String) : VoiceCommand()
    data class SetAlarm(val hour: Int, val minute: Int) : VoiceCommand()

    // Fallback when phrase did not match any known action
    data class Unknown(val rawText: String) : VoiceCommand()
}

data class CommandResult(
    val success: Boolean,
    val messageTe: String,
    val messageEn: String
) {
    fun localized(languageTag: String): String =
        if (languageTag.startsWith("te", ignoreCase = true)) messageTe else messageEn
}
