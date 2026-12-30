package com.swaracontrol.app.voice

/**
 * Parses Telugu, Tanglish (Romanized Telugu), and English voice transcripts
 * into strongly-typed [VoiceCommand] objects, including multi-step chains
 * (e.g., "యూట్యూబ్ ఆన్ చేసి కిందికి స్క్రోల్ చెయ్యి").
 */
object VoiceCommandParser {

    // Connectors that split two commands spoken together in one sentence.
    private val chainConnectors = listOf(
        " ఆ తర్వాత ",
        " తర్వాత ",
        " చేసి ",
        " తెరిచి ",
        " మరియు ",
        " and then ",
        " then ",
        " and "
    )

    private val fillerWords = listOf(
        "దయచేసి ",
        "ప్లీజ్ ",
        "ఒకసారి ",
        "కొంచెం ",
        "నాకు ",
        "ఫోన్లో ",
        "ఫోన్ లో ",
        "please ",
        "kindly ",
        "just "
    )

    /**
     * Parses a spoken phrase that may contain 1 or more chained commands.
     */
    fun parseChain(input: String): List<VoiceCommand> {
        val cleaned = normalizeText(input)
        if (cleaned.isEmpty()) return listOf(VoiceCommand.Unknown(input.trim()))

        // Handle Telugu "<app> ఆన్ చేసి <next>" / "<app> ఓపెన్ చేసి <next>" / "<app> తెరిచి <next>"
        val openAndMatch = Regex("^(.+?)\\s+(ఓపెన్|ఓపన్|ఆన్|స్టార్ట్)\\s+చేసి\\s+(.+)$")
            .find(cleaned)
        if (openAndMatch != null) {
            val appPart = cleanAppSuffix(openAndMatch.groupValues[1].trim())
            val secondPart = openAndMatch.groupValues[3].trim()
            val secondCmd = parse(secondPart)
            if (appPart.isNotEmpty() && secondCmd !is VoiceCommand.Unknown) {
                val firstCmd = parseOpenOrSettings(appPart)
                return listOf(firstCmd, secondCmd)
            }
        }

        val openTerichiMatch = Regex("^(.+?)\\s+తెరిచి\\s+(.+)$").find(cleaned)
        if (openTerichiMatch != null) {
            val appPart = cleanAppSuffix(openTerichiMatch.groupValues[1].trim())
            val secondPart = openTerichiMatch.groupValues[2].trim()
            val secondCmd = parse(secondPart)
            if (appPart.isNotEmpty() && secondCmd !is VoiceCommand.Unknown) {
                return listOf(parseOpenOrSettings(appPart), secondCmd)
            }
        }

        // Generic connector split (e.g., "open YouTube and scroll down")
        for (connector in chainConnectors) {
            val idx = cleaned.lowercase().indexOf(connector)
            if (idx > 0) {
                val left = cleaned.substring(0, idx).trim()
                val right = cleaned.substring(idx + connector.length).trim()
                if (left.isNotEmpty() && right.isNotEmpty()) {
                    val leftCmd = parse(left)
                    val rightCmd = parse(right)
                    if (leftCmd !is VoiceCommand.Unknown && rightCmd !is VoiceCommand.Unknown) {
                        return listOf(leftCmd, rightCmd)
                    }
                }
            }
        }

        return listOf(parse(cleaned))
    }

    /**
     * Tries all SpeechRecognizer candidates and returns the first actionable chain.
     */
    fun parseBestChain(candidates: List<String>): Pair<String, List<VoiceCommand>> {
        val nonEmpty = candidates.map { it.trim() }.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return "" to listOf(VoiceCommand.Unknown(""))

        for (candidate in nonEmpty) {
            val chain = parseChain(candidate)
            if (chain.any { it !is VoiceCommand.Unknown }) {
                return candidate to chain
            }
        }
        return nonEmpty.first() to listOf(VoiceCommand.Unknown(nonEmpty.first()))
    }

    fun parse(input: String): VoiceCommand {
        var raw = normalizeText(input)
        if (raw.isEmpty()) return VoiceCommand.Unknown(raw)

        // Strip polite filler words at the start (e.g. "ప్లీజ్ యూట్యూబ్ ఓపెన్ చెయ్యి")
        raw = stripLeadingFillers(raw)
        if (raw.isEmpty()) return VoiceCommand.Unknown(input.trim())

        val text = raw.lowercase().replace(Regex("\\s+"), " ")

        // 1. Typing commands (check early so free-form text isn't hijacked by other keywords)
        extractAfterPrefix(
            text,
            raw,
            listOf(
                "టైప్ చెయ్యండి ", "టైప్ చేయండి ", "టైప్ చెయ్యి ", "టైప్ చేయి ", "టైప్ చేయ్ ", "టైప్ చెయ్ ", "టైప్ ",
                "రాయండి ", "రాయి ", "type ", "write "
            )
        )?.let { return VoiceCommand.TypeText(it) }

        // 2. Web search
        extractAfterPrefix(
            text,
            raw,
            listOf(
                "సెర్చ్ చెయ్యి ", "సెర్చ్ చేయి ", "సెర్చ్ చేయ్ ", "సెర్చ్ చెయ్ ", "సెర్చ్ ",
                "గూగుల్ లో వెతుకు ", "గూగుల్లో వెతుకు ", "గూగుల్ లో ", "గూగుల్లో ", "వెతుకు ",
                "search for ", "search ", "google "
            )
        )?.let { return VoiceCommand.WebSearch(it) }

        // 3. Call commands
        extractCallTarget(text, raw)?.let { return VoiceCommand.CallContact(it) }

        // 4. Alarm command ("అలారం 6 30" / "alarm 7:15")
        extractAlarm(text)?.let { (hour, minute) -> return VoiceCommand.SetAlarm(hour, minute) }

        // 5. Screen click by visible label
        extractClickLabel(text, raw)?.let { return VoiceCommand.ClickText(it) }

        // 6. Flashlight
        if (containsAny(
                text,
                "ఫ్లాష్ ఆన్", "ఫ్లాష్ లైట్ ఆన్", "ఫ్లాష్లైట్ ఆన్", "టార్చ్ ఆన్", "టార్చ్ లైట్ ఆన్", "టార్చ్ వెలిగించు", "లైట్ ఆన్",
                "flashlight on", "torch on", "turn on flashlight", "turn on torch"
            )
        ) {
            return VoiceCommand.SetFlashlight(true)
        }
        if (containsAny(
                text,
                "ఫ్లాష్ ఆఫ్", "ఫ్లాష్ లైట్ ఆఫ్", "ఫ్లాష్లైట్ ఆఫ్", "టార్చ్ ఆఫ్", "టార్చ్ లైట్ ఆఫ్", "టార్చ్ ఆపు", "లైట్ ఆఫ్",
                "flashlight off", "torch off", "turn off flashlight", "turn off torch"
            )
        ) {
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
        if (containsAny(text, "సెట్టింగ్స్ ఓపెన్", "సెట్టింగ్స్ ఓపన్", "సెట్టింగ్స్ ఆన్", "open settings") || text == "సెట్టింగ్స్" || text == "settings") {
            return VoiceCommand.OpenSettings()
        }

        // 8. Volume & media (must run before generic scroll keywords like "up"/"down")
        if (containsAny(
                text,
                "వాల్యూమ్ పెంచు", "వాల్యూమ్ పెంచండి", "సౌండ్ పెంచు", "సౌండ్ పెంచండి", "శబ్దం పెంచు", "సౌండ్ ఎక్కువ",
                "volume up", "increase volume", "louder"
            )
        ) {
            return VoiceCommand.VolumeUp
        }
        if (containsAny(
                text,
                "వాల్యూమ్ తగ్గించు", "వాల్యూమ్ తగ్గించండి", "సౌండ్ తగ్గించు", "సౌండ్ తగ్గించండి", "శబ్దం తగ్గించు", "సౌండ్ తక్కువ",
                "volume down", "decrease volume", "quieter"
            )
        ) {
            return VoiceCommand.VolumeDown
        }
        if (containsAny(text, "అన్మ్యూట్", "అన్ మ్యూట్", "సౌండ్ ఆన్", "unmute")) {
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
        if (containsAny(text, "వెనక్కి", "వెనక్కు", "వెనుకకు", "బ్యాక్", "back", "venakki")) {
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
        if (containsAny(text, "స్క్రీన్ షాట్", "స్క్రీన్షాట్", "screenshot", "take screenshot")) {
            return VoiceCommand.Screenshot
        }
        if (containsAny(text, "పవర్ మెనూ", "power menu", "power dialog")) {
            return VoiceCommand.PowerDialog
        }
        if (containsAny(text, "స్క్రీన్ లాక్", "లాక్ స్క్రీన్", "ఫోన్ లాక్", "లాక్", "lock screen", "lock phone")) {
            return VoiceCommand.LockScreen
        }

        // 10. Scrolling & swipe gestures (includes STT typos like "స్కూల్" for "స్క్రోల్")
        if (text == "up" || containsAny(
                text,
                "పైకి", "పైకు", "పైన", "పై వైపు",
                "స్క్రోల్ అప్", "పైకి స్క్రోల్", "స్క్రోల్ పైకి", "స్కూల్ అప్",
                "ముందు వీడియో", "మునుపటి వీడియో", "పాత వీడియో", "ముందు రీల్",
                "previous video", "previous reel", "scroll up", "paiki", "swipe down"
            )
        ) {
            return VoiceCommand.ScrollUp
        }
        if (text == "down" || text == "scroll" || text == "స్క్రోల్" || text == "స్క్రూల్" || text == "స్కూల్" || containsAny(
                text,
                "కిందికి", "కిందకి", "కిందకు", "క్రిందికి", "కింద",
                "స్క్రోల్ డౌన్", "స్క్రోల్ చెయ్యి", "స్క్రోల్ చేయి", "స్క్రోల్ చేయ్", "స్క్రోల్ చేయండి", "స్క్రోల్",
                "స్కూల్ చెయ్యి", "స్కూల్ చేయి", "స్కూల్ చేయ్", "స్కూల్ డౌన్", "స్క్రూల్",
                "తరువాతి వీడియో", "తర్వాతి వీడియో", "నెక్స్ట్ వీడియో", "నెక్స్ట్ రీల్", "తరువాతి రీల్",
                "next video", "next reel", "scroll down", "kindiki", "swipe up"
            )
        ) {
            return VoiceCommand.ScrollDown
        }
        if (text == "left" || containsAny(text, "ఎడమవైపు", "ఎడమ", "swipe left")) {
            return VoiceCommand.SwipeLeft
        }
        if (text == "right" || containsAny(text, "కుడివైపు", "కుడి", "swipe right")) {
            return VoiceCommand.SwipeRight
        }

        // 11. Open app ("ఇంస్టాగ్రామ్ ఓపెన్ చెయ్యి" / "యూట్యూబ్ ఆన్ చెయ్యి" / "open whatsapp")
        extractAppName(text, raw)?.let { return VoiceCommand.OpenApp(it) }

        // 12. Direct known app name (e.g., user simply says "యూట్యూబ్", "ఇంస్టాగ్రామ్", "YouTube")
        if (AppAliases.isKnownAlias(raw)) {
            return VoiceCommand.OpenApp(raw)
        }

        return VoiceCommand.Unknown(raw)
    }

    private fun parseOpenOrSettings(appName: String): VoiceCommand {
        val cleaned = appName.trim()
        if (cleaned.lowercase() == "సెట్టింగ్స్" || cleaned.lowercase() == "settings") {
            return VoiceCommand.OpenSettings()
        }
        return VoiceCommand.OpenApp(cleaned)
    }

    private fun normalizeText(input: String): String {
        return input
            .replace("\u200C", "")
            .replace("\u200D", "")
            .trim()
            .trimEnd('.', ',', '!', '?', '।')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripLeadingFillers(input: String): String {
        var current = input
        var changed = true
        while (changed) {
            changed = false
            val lower = current.lowercase()
            for (filler in fillerWords) {
                if (lower.startsWith(filler)) {
                    current = current.substring(filler.length).trim()
                    changed = true
                    break
                }
            }
        }
        return current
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
        extractAfterPrefix(
            lower,
            raw,
            listOf(
                "కాల్ చెయ్యండి ", "కాల్ చేయండి ", "కాల్ చెయ్యి ", "కాల్ చేయి ", "కాల్ చేయ్ ", "కాల్ చెయ్ ", "కాల్ ",
                "ఫోన్ చెయ్యి ", "ఫోన్ చేయి ", "ఫోన్ చేయ్ ", "ఫోన్ చెయ్ ", "call "
            )
        )?.let { return it }

        val suffixes = listOf(
            " కి కాల్ చెయ్యండి", " కు కాల్ చెయ్యండి", " కి కాల్ చేయండి", " కు కాల్ చేయండి",
            " కి కాల్ చెయ్యి", " కు కాల్ చెయ్యి", " కి కాల్ చేయి", " కు కాల్ చేయి",
            " కి కాల్ చేయ్", " కు కాల్ చేయ్", " కి కాల్ చెయ్", " కు కాల్ చెయ్",
            " కి కాల్", " కు కాల్",
            " కి ఫోన్ చెయ్యి", " కు ఫోన్ చెయ్యి", " కి ఫోన్ చేయి", " కు ఫోన్ చేయి", " కి ఫోన్", " కు ఫోన్"
        )
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val value = raw.substring(0, raw.length - suffix.length).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun extractClickLabel(lower: String, raw: String): String? {
        extractAfterPrefix(
            lower,
            raw,
            listOf(
                "క్లిక్ చెయ్యండి ", "క్లిక్ చేయండి ", "క్లిక్ చెయ్యి ", "క్లిక్ చేయి ", "క్లిక్ చేయ్ ", "క్లిక్ ",
                "ట్యాప్ చెయ్యి ", "ట్యాప్ చేయి ", "ట్యాప్ ", "నొక్కు ", "నొక్కండి ",
                "click ", "tap ", "press "
            )
        )?.let { return it }

        val suffixes = listOf(
            " క్లిక్ చెయ్యండి", " క్లిక్ చేయండి", " క్లిక్ చెయ్యి", " క్లిక్ చేయి", " క్లిక్ చేయ్", " క్లిక్ చెయ్", " క్లిక్",
            " ట్యాప్ చెయ్యి", " ట్యాప్ చేయి", " ట్యాప్", " నొక్కండి", " నొక్కు", " నొక్కి"
        )
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val value = raw.substring(0, raw.length - suffix.length).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun extractAppName(lower: String, raw: String): String? {
        val prefixes = listOf(
            "ఓపెన్ చెయ్యండి ", "ఓపెన్ చేయండి ", "ఓపెన్ చెయ్యి ", "ఓపెన్ చేయి ", "ఓపెన్ చేయ్ ", "ఓపెన్ చెయ్ ", "ఓపెన్ చే ", "ఓపెన్ ",
            "ఓపన్ చెయ్యి ", "ఓపన్ చేయి ", "ఓపన్ ",
            "ఆన్ చెయ్యండి ", "ఆన్ చేయండి ", "ఆన్ చెయ్యి ", "ఆన్ చేయి ", "ఆన్ చేయ్ ", "ఆన్ చెయ్ ", "ఆన్ చే ", "ఆన్ ",
            "స్టార్ట్ చెయ్యి ", "స్టార్ట్ చేయి ", "స్టార్ట్ చేయ్ ", "స్టార్ట్ ",
            "చూపించండి ", "చూపించు ",
            "తెరవండి ", "తెరువు ", "తెరు ", "తెరవమ్మా ",
            "open ", "launch ", "start ", "show "
        )
        extractAfterPrefix(lower, raw, prefixes)?.let { return cleanAppSuffix(it) }

        val suffixes = listOf(
            " ఓపెన్ చెయ్యండి", " ఓపెన్ చేయండి", " ఓపెన్ చెయ్యి", " ఓపెన్ చేయి", " ఓపెన్ చేయ్", " ఓపెన్ చెయ్", " ఓపెన్ చే", " ఓపెన్",
            " ఓపన్ చెయ్యి", " ఓపన్ చేయి", " ఓపన్",
            " ఆన్ చెయ్యండి", " ఆన్ చేయండి", " ఆన్ చెయ్యి", " ఆన్ చేయి", " ఆన్ చేయ్", " ఆన్ చెయ్", " ఆన్ చే", " ఆన్",
            " స్టార్ట్ చెయ్యి", " స్టార్ట్ చేయి", " స్టార్ట్ చేయ్", " స్టార్ట్",
            " చూపించండి", " చూపించు",
            " తెరవండి", " తెరువు", " తెరు", " పెట్టు", " పెట్టండి", " పెట్టమ్మా",
            " open", " launch", " start", " show"
        )
        for (suffix in suffixes) {
            if (lower.endsWith(suffix)) {
                val value = cleanAppSuffix(raw.substring(0, raw.length - suffix.length).trim())
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }

    private fun cleanAppSuffix(name: String): String {
        return name
            .replace(Regex("\\s*(యాప్|app)$", RegexOption.IGNORE_CASE), "")
            .trim()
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
