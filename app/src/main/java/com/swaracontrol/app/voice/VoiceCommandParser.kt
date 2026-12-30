package com.swaracontrol.app.voice

/**
 * Parses Telugu, Tanglish (Romanized Telugu), and English voice transcripts
 * into strongly-typed [VoiceCommand] objects for full-phone voice control.
 */
object VoiceCommandParser {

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

    fun parseChain(input: String): List<VoiceCommand> {
        val cleaned = normalizeText(input)
        if (cleaned.isEmpty()) return listOf(VoiceCommand.Unknown(input.trim()))

        val openAndMatch = Regex("^(.+?)\\s+(ఓపెన్|ఓపన్|ఆన్|స్టార్ట్)\\s+చేసి\\s+(.+)$")
            .find(cleaned)
        if (openAndMatch != null) {
            val appPart = cleanAppSuffix(openAndMatch.groupValues[1].trim())
            val secondPart = openAndMatch.groupValues[3].trim()
            val secondCmd = parse(secondPart)
            if (appPart.isNotEmpty() && secondCmd !is VoiceCommand.Unknown) {
                return listOf(parseOpenOrSettings(appPart), secondCmd)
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

        raw = stripLeadingFillers(raw)
        if (raw.isEmpty()) return VoiceCommand.Unknown(input.trim())

        val text = raw.lowercase().replace(Regex("\\s+"), " ")

        // 1. Typing & keyboard editing
        extractAfterPrefix(
            text,
            raw,
            listOf(
                "టైప్ చెయ్యండి ", "టైప్ చేయండి ", "టైప్ చెయ్యి ", "టైప్ చేయి ", "టైప్ చేయ్ ", "టైప్ చెయ్ ", "టైప్ ",
                "రాయండి ", "రాయి ", "type ", "write "
            )
        )?.let { return VoiceCommand.TypeText(it) }

        if (containsAny(text, "టెక్స్ట్ క్లియర్", "క్లియర్ టెక్స్ట్", "మొత్తం తీసేయి", "క్లియర్ చెయ్యి", "క్లియర్ చేయి", "clear text", "delete all")) {
            return VoiceCommand.ClearText
        }
        if (containsAny(text, "ఎంటర్ నొక్కు", "ఎంటర్", "సబ్మిట్", "press enter", "enter", "submit")) {
            return VoiceCommand.PressEnter
        }
        if (text == "కాపీ" || text == "copy" || containsAny(text, "కాపీ చెయ్యి", "కాపీ చేయి", "copy text")) {
            return VoiceCommand.CopyText
        }
        if (text == "పేస్ట్" || text == "paste" || containsAny(text, "పేస్ట్ చెయ్యి", "పేస్ట్ చేయి", "paste text")) {
            return VoiceCommand.PasteText
        }

        // 2. WhatsApp quick message composer
        extractAfterPrefix(
            text,
            raw,
            listOf(
                "వాట్సాప్ లో మెసేజ్ ", "వాట్సాప్లో మెసేజ్ ", "వాట్సాప్ లో ", "వాట్సాప్లో ",
                "whatsapp message ", "send whatsapp "
            )
        )?.let { return VoiceCommand.ShareText(it) }

        // 3. YouTube direct search ("యూట్యూబ్‌లో తెలుగు సాంగ్స్ వెతుకు" / "play Telugu songs on youtube")
        extractYouTubeQuery(text, raw)?.let { return VoiceCommand.YouTubeSearch(it) }

        // 4. Web search
        extractAfterPrefix(
            text,
            raw,
            listOf(
                "సెర్చ్ చెయ్యి ", "సెర్చ్ చేయి ", "సెర్చ్ చేయ్ ", "సెర్చ్ చెయ్ ", "సెర్చ్ ",
                "గూగుల్ లో వెతుకు ", "గూగుల్లో వెతుకు ", "గూగుల్ లో ", "గూగుల్లో ", "వెతుకు ",
                "search for ", "search ", "google "
            )
        )?.let { return VoiceCommand.WebSearch(it) }

        // 5. Calls
        extractCallTarget(text, raw)?.let { return VoiceCommand.CallContact(it) }

        // 6. Timer & Alarm
        extractTimerSeconds(text)?.let { return VoiceCommand.SetTimer(it) }
        extractAlarm(text)?.let { (hour, minute) -> return VoiceCommand.SetAlarm(hour, minute) }

        // 7. Numbered screen control (Voice Access style)
        if (containsAny(text, "నంబర్లు తీసేయి", "నంబర్లు ఆపు", "నెంబర్లు తీసేయి", "నంబర్స్ ఆఫ్", "hide numbers", "remove numbers")) {
            return VoiceCommand.HideNumbers
        }
        if (containsAny(text, "నంబర్లు చూపించు", "నెంబర్లు చూపించు", "నంబర్లు", "నెంబర్లు", "show numbers", "show labels", "numbers")) {
            return VoiceCommand.ShowNumbers
        }
        extractClickNumber(text)?.let { return VoiceCommand.ClickNumber(it) }

        // 8. Screen reading
        if (containsAny(text, "స్క్రీన్ చదువు", "ఇక్కడ ఏముంది", "ఏముంది స్క్రీన్", "చదువు", "read screen", "what is on screen", "what's on screen")) {
            return VoiceCommand.ReadScreen
        }

        // 9. Double-tap / Like / Center tap
        if (containsAny(text, "డబుల్ ట్యాప్", "లైక్ చెయ్యి", "లైక్ చేయి", "లైక్ కొట్టు", "double tap", "like video", "like this") || text == "లైక్" || text == "like") {
            return VoiceCommand.DoubleTapCenter
        }
        if (containsAny(text, "మధ్యలో నొక్కు", "స్క్రీన్ మధ్యలో", "tap center", "click center")) {
            return VoiceCommand.TapCenter
        }

        // 10. Screen click by visible label
        extractClickLabel(text, raw)?.let { return VoiceCommand.ClickText(it) }

        // 11. Flashlight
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

        // 12. Brightness
        if (containsAny(text, "బ్రైట్నెస్ ఫుల్", "ఫుల్ బ్రైట్నెస్", "బ్రైట్నెస్ ఎక్కువ", "full brightness", "max brightness")) {
            return VoiceCommand.BrightnessMax
        }
        if (containsAny(text, "బ్రైట్నెస్ తక్కువ", "లో బ్రైట్నెస్", "low brightness", "min brightness")) {
            return VoiceCommand.BrightnessLow
        }
        if (containsAny(text, "బ్రైట్నెస్ పెంచు", "బ్రైట్నెస్ పెంచండి", "వెలుతురు పెంచు", "brightness up", "increase brightness")) {
            return VoiceCommand.BrightnessUp
        }
        if (containsAny(text, "బ్రైట్నెస్ తగ్గించు", "బ్రైట్నెస్ తగ్గించండి", "వెలుతురు తగ్గించు", "brightness down", "decrease brightness")) {
            return VoiceCommand.BrightnessDown
        }

        // 13. Settings panels (Wi-Fi, Bluetooth, Data, Airplane, Display, Sound, Battery, Location, Hotspot)
        if (containsAny(text, "వైఫై సెట్టింగ్స్", "వై-ఫై సెట్టింగ్స్", "వైఫై", "వై-ఫై", "ఇంటర్నెట్ సెట్టింగ్స్", "మొబైల్ డేటా", "wifi settings", "wi-fi", "wifi", "mobile data", "internet")) {
            return VoiceCommand.OpenSettings("wifi")
        }
        if (containsAny(text, "బ్లూటూత్ సెట్టింగ్స్", "బ్లూటూత్", "bluetooth")) {
            return VoiceCommand.OpenSettings("bluetooth")
        }
        if (containsAny(text, "ఫ్లైట్ మోడ్", "ఏరోప్లేన్ మోడ్", "airplane mode", "flight mode")) {
            return VoiceCommand.OpenSettings("airplane")
        }
        if (containsAny(text, "హాట్స్పాట్", "హాట్ స్పాట్", "hotspot")) {
            return VoiceCommand.OpenSettings("hotspot")
        }
        if (containsAny(text, "డిస్ప్లే సెట్టింగ్స్", "display settings")) {
            return VoiceCommand.OpenSettings("display")
        }
        if (containsAny(text, "సౌండ్ సెట్టింగ్స్", "sound settings")) {
            return VoiceCommand.OpenSettings("sound")
        }
        if (containsAny(text, "బ్యాటరీ సెట్టింగ్స్", "బ్యాటరీ సేవర్", "battery settings", "battery saver")) {
            return VoiceCommand.OpenSettings("battery")
        }
        if (containsAny(text, "లొకేషన్ సెట్టింగ్స్", "లొకేషన్", "location", "gps")) {
            return VoiceCommand.OpenSettings("location")
        }
        if (containsAny(text, "సెట్టింగ్స్ ప్యానెల్", "క్విక్ సెట్టింగ్స్", "quick settings", "control center")) {
            return VoiceCommand.QuickSettings
        }
        if (containsAny(text, "సెట్టింగ్స్ ఓపెన్", "సెట్టింగ్స్ ఓపన్", "సెట్టింగ్స్ ఆన్", "open settings") || text == "సెట్టింగ్స్" || text == "settings") {
            return VoiceCommand.OpenSettings()
        }

        // 14. Volume, ringer & media (before scroll keywords!)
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
        if (containsAny(text, "వైబ్రేట్", "vibrate")) {
            return VoiceCommand.VibrateMode
        }
        if (containsAny(text, "రింగ్ మోడ్", "నార్మల్ మోడ్", "normal mode", "ring mode")) {
            return VoiceCommand.NormalRingerMode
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

        // 15. System navigation & multitasking
        if (containsAny(text, "అన్ని యాప్స్ క్లోజ్", "క్లియర్ ఆల్", "అన్నీ క్లోజ్", "close all apps", "clear all apps", "clear recents")) {
            return VoiceCommand.ClearAllApps
        }
        if (containsAny(text, "స్ప్లిట్ స్క్రీన్", "split screen")) {
            return VoiceCommand.SplitScreen
        }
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

        // 16. Scrolling & swipe gestures (top/bottom checked first!)
        if (containsAny(text, "పైదాకా", "మొదటికి", "స్క్రోల్ టాప్", "scroll to top", "go to top")) {
            return VoiceCommand.ScrollToTop
        }
        if (containsAny(text, "కిందిదాకా", "చివరికి", "స్క్రోల్ బాటమ్", "scroll to bottom", "go to bottom")) {
            return VoiceCommand.ScrollToBottom
        }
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

        // 17. Open app
        extractAppName(text, raw)?.let { return VoiceCommand.OpenApp(it) }

        // 18. Direct known app name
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

    private fun extractYouTubeQuery(lower: String, raw: String): String? {
        val prefixes = listOf(
            "యూట్యూబ్ లో ", "యూట్యూబ్లో ", "యుట్యూబ్ లో ", "యుట్యూబ్లో ",
            "youtube search ", "search youtube for ", "search youtube ", "play on youtube "
        )
        for (prefix in prefixes) {
            if (lower.startsWith(prefix)) {
                val query = raw.substring(prefix.length)
                    .replace(Regex("\\s*(వెతుకు|సెర్చ్ చెయ్యి|సెర్చ్ చేయి|సెర్చ్|ప్లే చెయ్యి|ప్లే చేయి|పెట్టు|చూపించు)$"), "")
                    .trim()
                if (query.isNotEmpty()) return query
            }
        }
        val enPlay = Regex("^play (.+?) on youtube$", RegexOption.IGNORE_CASE).find(raw)
        if (enPlay != null) {
            val q = enPlay.groupValues[1].trim()
            if (q.isNotEmpty()) return q
        }
        return null
    }

    private fun extractClickNumber(lower: String): Int? {
        val patterns = listOf(
            Regex("^(\\d{1,2})\\s*(నొక్కు|నొక్కండి|క్లిక్|క్లిక్ చెయ్యి|క్లిక్ చేయి|ట్యాప్)$"),
            Regex("^(నంబర్|నెంబర్|number|click|tap|press)\\s*(\\d{1,2})$")
        )
        for ((idx, pattern) in patterns.withIndex()) {
            val m = pattern.find(lower) ?: continue
            val num = (if (idx == 0) m.groupValues[1] else m.groupValues[2]).toIntOrNull() ?: continue
            if (num in 1..30) return num
        }
        return null
    }

    private fun extractTimerSeconds(lower: String): Int? {
        if (!containsAny(lower, "టైమర్", "timer")) return null
        val match = Regex("(\\d{1,3})").find(lower) ?: return null
        val value = match.groupValues[1].toIntOrNull() ?: return null
        if (value <= 0) return null
        return if (containsAny(lower, "సెకను", "సెకన్ల", "సెకండ్", "second", "sec")) {
            value
        } else {
            value * 60
        }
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
