package com.swaracontrol.app.voice

/**
 * Parses Telugu, Tanglish (Romanized Telugu), and English voice transcripts
 * into strongly-typed [VoiceCommand] objects.
 */
object VoiceCommandParser {

    fun parse(input: String): VoiceCommand {
        val raw = input.trim()
        if (raw.isEmpty()) return VoiceCommand.Unknown(raw)
        val text = raw.lowercase().replace(Regex("\\s+"), " ")

        // 1. Typing commands (check early so free-form text isn't hijacked by other keywords)
        extractAfterPrefix(
            text,
            raw,
            listOf("టైప్ చేయి ", "టైప్ చెయ్ ", "టైప్ ", "రాయి ", "type ", "write ")
        )?.let { return VoiceCommand.TypeText(it) }

        // 2. Web search
        extractAfterPrefix(
            text,
            raw,
            listOf("సెర్చ్ చేయి ", "సెర్చ్ ", "గూగుల్ లో వెతుకు ", "గూగుల్‌లో వెతుకు ", "గూగుల్ లో ", "search for ", "search ", "google ")
        )?.let { return VoiceCommand.WebSearch(it) }

        // 3. Call commands
        extractCallTarget(text, raw)?.let { return VoiceCommand.CallContact(it) }

        // 4. Alarm command ("అలారం 6 30" / "alarm 7:15")
        extractAlarm(text)?.let { (hour, minute) -> return VoiceCommand.SetAlarm(hour, minute) }

        // 5. Screen click by visible label
        extractClickLabel(text, raw)?.let { return VoiceCommand.ClickText(it) }

        // 6. Flashlight
        if (containsAny(text, "ఫ్లాష్ ఆన్", "టార్చ్ ఆన్", "లైట్ ఆన్", "flashlight on", "torch on", "turn on flashlight", "turn on torch")) {
            return VoiceCommand.SetFlashlight(true)
        }
        if (containsAny(text, "ఫ్లాష్ ఆఫ్", "టార్చ్ ఆఫ్", "లైట్ ఆఫ్", "flashlight off", "torch off", "turn off flashlight", "turn off torch")) {
            return VoiceCommand.SetFlashlight(false)
        }

        // 7. Specific settings panels
        if (containsAny(text, "వైఫై సెట్టింగ్స్", "వై-ఫై సెట్టింగ్స్", "wifi settings", "wi-fi settings")) {
            return VoiceCommand.OpenSettings("wifi")
        }
        if (containsAny(text, "బ్లూటూత్ సెట్టింగ్స్", "bluetooth settings")) {
            return VoiceCommand.OpenSettings("bluetooth")
        }
        if (containsAny(text, "సెట్టింగ్స్ ప్యానెల్", "క్విక్ సెట్టింగ్స్", "quick settings", "control center")) {
            return VoiceCommand.QuickSettings
        }
        if (text == "సెట్టింగ్స్" || text == "settings" || text == "సెట్టింగ్స్ ఓపెన్" || text == "open settings") {
            return VoiceCommand.OpenSettings()
        }

        // 8. Volume & media (must run before generic scroll keywords like "up"/"down")
        if (containsAny(text, "వాల్యూమ్ పెంచు", "సౌండ్ పెంచు", "శబ్దం పెంచు", "volume up", "increase volume", "louder")) {
            return VoiceCommand.VolumeUp
        }
        if (containsAny(text, "వాల్యూమ్ తగ్గించు", "సౌండ్ తగ్గించు", "శబ్దం తగ్గించు", "volume down", "decrease volume", "quieter")) {
            return VoiceCommand.VolumeDown
        }
        if (containsAny(text, "అన్‌మ్యూట్", "అన్ మ్యూట్", "సౌండ్ ఆన్", "unmute")) {
            return VoiceCommand.Unmute
        }
        if (containsAny(text, "మ్యూట్", "సైలెంట్", "mute", "silent")) {
            return VoiceCommand.Mute
        }
        if (containsAny(text, "తరువాతి పాట", "తర్వాతి పాట", "నెక్స్ట్ సాంగ్", "next song", "next track")) {
            return VoiceCommand.MediaNext
        }
        if (containsAny(text, "ముందు పాట", "మునుపటి పాట", "previous song", "previous track")) {
            return VoiceCommand.MediaPrevious
        }
        if (containsAny(text, "పాజ్", "ప్లే", "పాట ఆపు", "pause", "play", "resume")) {
            return VoiceCommand.MediaPlayPause
        }

        // 9. System navigation
        if (containsAny(text, "వెనక్కి", "వెనుకకు", "బ్యాక్", "back", "venakki")) {
            return VoiceCommand.Back
        }
        if (containsAny(text, "హోమ్", "హోం", "home screen", "go home", "home")) {
            return VoiceCommand.Home
        }
        if (containsAny(text, "రీసెంట్స్", "రీసెంట్", "recents", "recent apps", "apps list")) {
            return VoiceCommand.Recents
        }
        if (containsAny(text, "నోటిఫికేషన్లు", "నోటిఫికేషన్", "notifications", "notification panel")) {
            return VoiceCommand.Notifications
        }
        if (containsAny(text, "స్క్రీన్ షాట్", "స్క్రీన్‌షాట్", "screenshot", "take screenshot")) {
            return VoiceCommand.Screenshot
        }
        if (containsAny(text, "పవర్ మెనూ", "power menu", "power dialog")) {
            return VoiceCommand.PowerDialog
        }
        if (containsAny(text, "స్క్రీన్ లాక్", "లాక్ స్క్రీన్", "ఫోన్ లాక్", "లాక్", "lock screen", "lock phone")) {
            return VoiceCommand.LockScreen
        }

        // 10. Scrolling & swipe gestures
        if (text == "down" || containsAny(text, "కిందికి", "కిందకి", "క్రిందికి", "స్క్రోల్ డౌన్", "scroll down", "kindiki")) {
            return VoiceCommand.ScrollDown
        }
        if (text == "up" || containsAny(text, "పైకి", "స్క్రోల్ అప్", "scroll up", "paiki")) {
            return VoiceCommand.ScrollUp
        }
        if (text == "left" || containsAny(text, "ఎడమవైపు", "ఎడమ", "swipe left")) {
            return VoiceCommand.SwipeLeft
        }
        if (text == "right" || containsAny(text, "కుడివైపు", "కుడి", "swipe right")) {
            return VoiceCommand.SwipeRight
        }

        // 11. Open app ("వాట్సాప్ ఓపెన్ చేయి" / "open whatsapp")
        extractAppName(text, raw)?.let { return VoiceCommand.OpenApp(it) }

        return VoiceCommand.Unknown(raw)
    }

    private fun extractAfterPrefix(lower: String, raw: String, prefixes: List<String>): String? {
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                val value = raw.substring(prefix.length).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun extractCallTarget(lower: String, raw: String): String? {
        extractAfterPrefix(lower, raw, listOf("కాల్ చేయి ", "కాల్ చెయ్ ", "కాల్ ", "ఫోన్ చేయి ", "call "))
            ?.let { return it }

        val suffixes = listOf(" కి కాల్ చేయి", " కు కాల్ చేయి", " కి కాల్", " కు కాల్", " కి ఫోన్ చేయి", " కు ఫోన్")
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val value = raw.substring(0, raw.length - suffix.length).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun extractClickLabel(lower: String, raw: String): String? {
        extractAfterPrefix(lower, raw, listOf("క్లిక్ చేయి ", "క్లిక్ ", "నొక్కు ", "ట్యాప్ చేయి ", "click ", "tap ", "press "))
            ?.let { return it }

        val suffixes = listOf(" క్లిక్ చేయి", " క్లిక్ చెయ్", " క్లిక్", " నొక్కు", " నొక్కండి", " ట్యాప్ చేయి")
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val value = raw.substring(0, raw.length - suffix.length).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun extractAppName(lower: String, raw: String): String? {
        extractAfterPrefix(lower, raw, listOf("ఓపెన్ చేయి ", "ఓపెన్ ", "తెరువు ", "open ", "launch "))
            ?.let { return it }

        val suffixes = listOf(" ఓపెన్ చేయి", " ఓపెన్ చెయ్", " ఓపెన్", " తెరువు", " తెరవండి", " యాప్ ఓపెన్", " open")
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val value = raw.substring(0, raw.length - suffix.length).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun extractAlarm(lower: String): Pair<Int, Int>? {
        if (!containsAny(lower, "అలారం", "alarm")) return null
        val match = Regex("(\\d{1,2})[:\\s](\\d{2})").find(lower)
            ?: Regex("(\\d{1,2})").find(lower)?.let {
                val hour = it.groupValues[1].toIntOrNull() ?: return null
                return if (hour in 0..23) hour to 0 else null
            }
            ?: return null

        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean {
        return phrases.any { text.contains(it) }
    }
}
