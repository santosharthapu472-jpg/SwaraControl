package com.swaracontrol.app.voice

sealed class VoiceCommand {
    // System navigation
    data object Back : VoiceCommand()
    data object Home : VoiceCommand()
    data object Recents : VoiceCommand()
    data object ClearAllApps : VoiceCommand()
    data object Notifications : VoiceCommand()
    data object QuickSettings : VoiceCommand()
    data object LockScreen : VoiceCommand()
    data object Screenshot : VoiceCommand()
    data object PowerDialog : VoiceCommand()
    data object SplitScreen : VoiceCommand()

    // Scrolling & gestures
    data object ScrollDown : VoiceCommand()
    data object ScrollUp : VoiceCommand()
    data object ScrollToTop : VoiceCommand()
    data object ScrollToBottom : VoiceCommand()
    data object SwipeLeft : VoiceCommand()
    data object SwipeRight : VoiceCommand()
    data object TapCenter : VoiceCommand()
    data object DoubleTapCenter : VoiceCommand()

    // Numbered screen control (Voice Access style)
    data object ShowNumbers : VoiceCommand()
    data object HideNumbers : VoiceCommand()
    data class ClickNumber(val number: Int) : VoiceCommand()

    // On-screen reading & interaction
    data object ReadScreen : VoiceCommand()
    data class ClickText(val label: String) : VoiceCommand()
    data class TypeText(val text: String) : VoiceCommand()
    data object ClearText : VoiceCommand()
    data object PressEnter : VoiceCommand()
    data object CopyText : VoiceCommand()
    data object PasteText : VoiceCommand()

    // Audio, ringer & media
    data object VolumeUp : VoiceCommand()
    data object VolumeDown : VoiceCommand()
    data object Mute : VoiceCommand()
    data object Unmute : VoiceCommand()
    data object VibrateMode : VoiceCommand()
    data object NormalRingerMode : VoiceCommand()
    data object MediaPlayPause : VoiceCommand()
    data object MediaNext : VoiceCommand()
    data object MediaPrevious : VoiceCommand()

    // Brightness
    data object BrightnessUp : VoiceCommand()
    data object BrightnessDown : VoiceCommand()
    data object BrightnessMax : VoiceCommand()
    data object BrightnessLow : VoiceCommand()

    // Device controls & settings panels
    data class SetFlashlight(val enabled: Boolean) : VoiceCommand()
    data class OpenSettings(val section: String? = null) : VoiceCommand()

    // Apps, calls, messaging, search, YouTube, timer, alarm
    data class OpenApp(val appName: String) : VoiceCommand()
    data class CallContact(val target: String) : VoiceCommand()
    data class WebSearch(val query: String) : VoiceCommand()
    data class YouTubeSearch(val query: String) : VoiceCommand()
    data class ShareText(val text: String) : VoiceCommand()
    data class SetAlarm(val hour: Int, val minute: Int) : VoiceCommand()
    data class SetTimer(val seconds: Int) : VoiceCommand()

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
