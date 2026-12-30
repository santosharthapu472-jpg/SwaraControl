package com.swaracontrol.app.voice

/**
 * Shared dictionary mapping Telugu, Tanglish, and typo-prone voice transcripts
 * to canonical English app names and Android package names.
 */
object AppAliases {

    val aliasToName: Map<String, String> = mapOf(
        // Messaging & Social
        "వాట్సాప్" to "whatsapp",
        "వాట్సప్" to "whatsapp",
        "వాట్సాబ్" to "whatsapp",
        "వాట్స్యాప్" to "whatsapp",
        "వట్సాప్" to "whatsapp",
        "whatsapp" to "whatsapp",
        "what'sapp" to "whatsapp",
        "whats app" to "whatsapp",

        "ఇంస్టాగ్రామ్" to "instagram",
        "ఇన్స్టాగ్రామ్" to "instagram",
        "ఇన్ష్టాగ్రామ్" to "instagram",
        "ఇంస్టాగ్రామ" to "instagram",
        "ఇంస్టా" to "instagram",
        "ఇన్స్టా" to "instagram",
        "ఇన్స్తాగ్రామ్" to "instagram",
        "ఇంస్తగ్రామ్" to "instagram",
        "instagram" to "instagram",
        "insta" to "instagram",

        "ఫేస్బుక్" to "facebook",
        "ఫేస్బుక్కు" to "facebook",
        "ఫేస్బక్" to "facebook",
        "facebook" to "facebook",
        "fb" to "facebook",

        "టెలిగ్రామ్" to "telegram",
        "టెలిగ్రామ" to "telegram",
        "telegram" to "telegram",

        "స్నాప్చాట్" to "snapchat",
        "snapchat" to "snapchat",

        "ట్విట్టర్" to "twitter",
        "twitter" to "twitter",

        // Video & Music
        "యూట్యూబ్" to "youtube",
        "యుట్యూబ్" to "youtube",
        "యూటుబ్" to "youtube",
        "యూట్యుబ్" to "youtube",
        "యూటూబ్" to "youtube",
        "యూట్యూబు" to "youtube",
        "యుటూబ్" to "youtube",
        "యూట్యూబ్స్" to "youtube",
        "youtube" to "youtube",
        "you tube" to "youtube",
        "utube" to "youtube",

        "జియోహాట్స్టార్" to "jiohotstar",
        "హాట్స్టార్" to "hotstar",
        "hotstar" to "hotstar",
        "jiohotstar" to "jiohotstar",

        "నెట్ఫ్లిక్స్" to "netflix",
        "netflix" to "netflix",

        "స్పాటిఫై" to "spotify",
        "spotify" to "spotify",

        // Google & Browsers
        "క్రోమ్" to "chrome",
        "క్రోము" to "chrome",
        "chrome" to "chrome",

        "గూగుల్" to "google",
        "google" to "google",

        "జిమెయిల్" to "gmail",
        "జీమెయిల్" to "gmail",
        "మెయిల్" to "gmail",
        "gmail" to "gmail",

        "మ్యాప్స్" to "maps",
        "గూగుల్మ్యాప్స్" to "maps",
        "maps" to "maps",

        "ప్లేస్టోర్" to "play store",
        "playstore" to "play store",

        "ట్రాన్స్లేట్" to "translate",
        "translate" to "translate",

        // System Apps
        "కెమెరా" to "camera",
        "కెమరా" to "camera",
        "camera" to "camera",

        "ఫోన్" to "phone",
        "డయలర్" to "phone",
        "phone" to "phone",
        "dialer" to "phone",

        "మెసేజెస్" to "messages",
        "మెసేజ్" to "messages",
        "messages" to "messages",

        "సెట్టింగ్స్" to "settings",
        "settings" to "settings",

        "క్యాలిక్యులేటర్" to "calculator",
        "కాల్కులేటర్" to "calculator",
        "calculator" to "calculator",

        "గ్యాలరీ" to "gallery",
        "ఫోటోస్" to "photos",
        "ఆల్బమ్స్" to "albums",
        "gallery" to "gallery",
        "photos" to "photos",
        "albums" to "albums",

        "క్లాక్" to "clock",
        "అలారం" to "clock",
        "clock" to "clock",

        "ఫైల్స్" to "files",
        "ఫైల్మేనేజర్" to "files",
        "files" to "files",

        "కాంటాక్ట్స్" to "contacts",
        "contacts" to "contacts",

        "క్యాలెండర్" to "calendar",
        "calendar" to "calendar",

        "నోట్స్" to "notes",
        "notes" to "notes",

        // Payments & Shopping (India)
        "ఫోన్పే" to "phonepe",
        "ఫోనపే" to "phonepe",
        "phonepe" to "phonepe",

        "గూగుల్పే" to "google pay",
        "జీపే" to "google pay",
        "gpay" to "google pay",

        "పేటీఎం" to "paytm",
        "పేటిఎం" to "paytm",
        "paytm" to "paytm",

        "అమెజాన్" to "amazon",
        "amazon" to "amazon",

        "ఫ్లిప్కార్ట్" to "flipkart",
        "flipkart" to "flipkart",

        "మీషో" to "meesho",
        "meesho" to "meesho",

        "స్విగ్గీ" to "swiggy",
        "swiggy" to "swiggy",

        "జొమాటో" to "zomato",
        "zomato" to "zomato",

        "ట్రూకాలర్" to "truecaller",
        "truecaller" to "truecaller",

        "ఎక్సెల్" to "excel",
        "excel" to "excel",

        "పబ్లిక్" to "public",
        "public" to "public"
    )

    val knownPackages: Map<String, String> = mapOf(
        "instagram" to "com.instagram.android",
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "play store" to "com.android.vending",
        "telegram" to "org.telegram.messenger",
        "facebook" to "com.facebook.katana",
        "snapchat" to "com.snapchat.android",
        "truecaller" to "com.truecaller",
        "phonepe" to "com.phonepe.app",
        "google pay" to "com.google.android.apps.nbu.paisa.user",
        "paytm" to "net.one97.paytm",
        "spotify" to "com.spotify.music",
        "netflix" to "com.netflix.mediaclient",
        "excel" to "com.microsoft.office.excel",
        "translate" to "com.google.android.apps.translate"
    )

    fun cleanKey(input: String): String = input
        .replace("\u200C", "")
        .replace("\u200D", "")
        .trim()
        .lowercase()
        .replace(Regex("[.,!?।'\"]"), "")
        .replace(Regex("\\s+"), " ")

    fun resolve(raw: String): String {
        val cleaned = cleanKey(raw)
        val compact = cleaned.replace(" ", "")
        return aliasToName[cleaned] ?: aliasToName[compact] ?: cleaned
    }

    fun isKnownAlias(raw: String): Boolean {
        val cleaned = cleanKey(raw)
        val compact = cleaned.replace(" ", "")
        return aliasToName.containsKey(cleaned) || aliasToName.containsKey(compact)
    }

    /**
     * Computes Levenshtein edit distance for gentle typo-tolerant matching.
     */
    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
