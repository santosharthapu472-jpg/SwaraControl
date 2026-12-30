package com.swaracontrol.app.voice

/**
 * Detects the "హే స్వర" / "Hey Swara" wake phrase in speech transcripts
 * and separates any command spoken in the same sentence.
 */
object WakeWordDetector {

    data class WakeMatch(
        val matchedPhrase: String,
        val remainingCommand: String
    ) {
        val hasInlineCommand: Boolean get() = remainingCommand.isNotEmpty()
    }

    // Multi-word wake phrases checked first (longest first to avoid partial stripping).
    private val wakePhrases = listOf(
        // Telugu variations returned by Google Speech-to-Text
        "హేయ్ స్వరా",
        "హేయ్ స్వర",
        "హే స్వరా",
        "హే స్వర",
        "హేస్వరా",
        "హేస్వర",
        "హలో స్వరా",
        "హలో స్వర",
        "ఓ స్వరా",
        "ఓ స్వర",
        "ఏ స్వరా",
        "ఏ స్వర",
        "ఒకే స్వరా",
        "ఒకే స్వర",
        "హాయ్ స్వరా",
        "హాయ్ స్వర",
        // English / Tanglish variations
        "hey swarah",
        "hey swara",
        "hey svara",
        "hey swar",
        "hello swara",
        "hi swara",
        "ok swara",
        "okay swara",
        "o swara"
    )

    private val exactSingleWordWake = setOf("స్వర", "స్వరా", "swara", "svara")

    fun detect(rawTranscript: String): WakeMatch? {
        val cleaned = rawTranscript
            .replace("\u200C", "")
            .replace("\u200D", "")
            .trim()
            .trimEnd('.', ',', '!', '?', '।')
            .replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return null

        val lower = cleaned.lowercase()

        // 1. Check multi-word wake phrases anywhere near the beginning or inside a sentence.
        for (phrase in wakePhrases) {
            val idx = lower.indexOf(phrase)
            if (idx >= 0) {
                val endIdx = idx + phrase.length
                val after = cleaned.substring(endIdx).trim().trimStart(',', ':', '-', ' ')
                return WakeMatch(
                    matchedPhrase = cleaned.substring(idx, endIdx),
                    remainingCommand = after
                )
            }
        }

        // 2. Allow bare "స్వర" / "Swara" when spoken alone or as the first word before a command.
        if (lower in exactSingleWordWake) {
            return WakeMatch(matchedPhrase = cleaned, remainingCommand = "")
        }
        val firstSpace = lower.indexOf(' ')
        if (firstSpace > 0) {
            val firstWord = lower.substring(0, firstSpace).trimEnd(',', ':')
            if (firstWord in exactSingleWordWake) {
                val after = cleaned.substring(firstSpace + 1).trim().trimStart(',', ':', '-', ' ')
                return WakeMatch(
                    matchedPhrase = cleaned.substring(0, firstSpace),
                    remainingCommand = after
                )
            }
        }

        return null
    }
}
