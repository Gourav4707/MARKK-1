package com.example.voice

import com.example.domain.model.VoiceLanguage
import java.util.Locale

/**
 * Intelligent text normalization and script-detection engine for:
 * - Hindi (Devanagari: हिन्दी)
 * - English (Latin: en-IN / en-US)
 * - Hinglish (Code-switched Latin & Devanagari: "Theek hai, main call karta hoon")
 *
 * Ensures TTS engines pronounce Hinglish, Hindi, and English with natural human cadence,
 * removes markdown/emojis, expands symbols/abbreviations, inserts subtle speech pauses,
 * and routes to the optimal vocal synthesizer.
 */
object HinglishTextNormalizer {

    private val DEVANAGARI_RANGE = '\u0900'..'\u097F'

    // Strip Unicode emojis / variation selectors that Android TTS reads literally as descriptions
    private val EMOJI_PATTERN = Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u27BF\\uFE0F\\u200D]+")

    // Common Hinglish & conversational shorthand expansions for natural TTS output
    private val HINGLISH_EXPANSIONS = listOf(
        Regex("(?i)\\bmsg\\b") to "message",
        Regex("(?i)\\botp\\b") to "O.T.P.",
        Regex("(?i)\\bplz\\b") to "please",
        Regex("(?i)\\bthx\\b") to "thanks",
        Regex("(?i)\\bshuru\\b") to "shuru",
        Regex("(?i)\\bapprox\\b") to "lagbhag",
        Regex("(?i)\\bgovt\\b") to "government",
        Regex("(?i)\\bai\\b") to "A.I.",
        Regex("(?i)\\bkm/h\\b") to "kilometer per hour",
        Regex("(?i)\\binfo\\b") to "information",
        Regex("(?i)\\bmins\\b") to "minutes",
        Regex("(?i)\\bmin\\b") to "minute",
        Regex("(?i)\\bhrs\\b") to "hours",
        Regex("(?i)\\bhr\\b") to "hour",
        Regex("(?i)\\be\\.g\\.\\b") to "for example",
        Regex("(?i)\\betc\\.\\b") to "etcetera",
        Regex("(?i)\\bw/\\b") to "with"
    )

    /**
     * Checks if the text contains any Devanagari script characters (हिन्दी).
     */
    fun containsDevanagari(text: String): Boolean {
        return text.any { it in DEVANAGARI_RANGE }
    }

    /**
     * Computes the proportion of Devanagari letters to total alphabetic letters.
     */
    fun getDevanagariRatio(text: String): Float {
        var devanagariCount = 0
        var totalLetters = 0
        for (ch in text) {
            if (ch in DEVANAGARI_RANGE) {
                devanagariCount++
                totalLetters++
            } else if (ch.isLetter()) {
                totalLetters++
            }
        }
        return if (totalLetters == 0) 0f else devanagariCount.toFloat() / totalLetters
    }

    /**
     * Resolves the optimal TTS Locale based on requested language and detected script:
     * - HINDI -> Always "hi-IN"
     * - ENGLISH -> "en-IN" (Indian English phonetic base)
     * - HINGLISH -> Dynamically selects "hi-IN" if text contains substantial Devanagari script,
     *               or "en-IN" if text is Latin-script Hinglish (e.g. "Kaise ho? Main theek hoon").
     */
    fun resolveOptimalTtsLocale(text: String, requestedLanguage: VoiceLanguage): Locale {
        return when (requestedLanguage) {
            VoiceLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            VoiceLanguage.ENGLISH -> Locale.forLanguageTag("en-IN")
            VoiceLanguage.HINGLISH -> {
                if (containsDevanagari(text) && getDevanagariRatio(text) > 0.25f) {
                    Locale.forLanguageTag("hi-IN")
                } else {
                    Locale.forLanguageTag("en-IN")
                }
            }
        }
    }

    /**
     * Sanitizes raw AI text for natural spoken audio output:
     * - Strips markdown symbols (*, _, #, `, ~, >) and emojis
     * - Removes code blocks, URLs, and noisy technical formatting
     * - Converts symbols (₹, $, %, °C/°F, &, em-dashes) into natural spoken phrasing
     * - Expands Hinglish & English abbreviations
     * - Collapses redundant whitespace while preserving natural breathing pauses
     */
    fun prepareTtsSpokenText(text: String): String {
        if (text.isBlank()) return ""

        var cleaned = text

        // Remove markdown code blocks ```...```
        cleaned = cleaned.replace(Regex("```[\\s\\S]*?```"), " code snippet omitted ")

        // Remove inline code `...`
        cleaned = cleaned.replace(Regex("`([^`]+)`"), "$1")

        // Remove URLs
        cleaned = cleaned.replace(Regex("https?://\\S+"), "web link")

        // Strip emojis that TTS pronounces awkwardly
        cleaned = cleaned.replace(EMOJI_PATTERN, " ")

        // Replace markdown headers, bold, italics, strikethrough, blockquotes
        cleaned = cleaned.replace(Regex("[#*_~>]+"), " ")

        // Turn bullet markers at line start into natural pause boundaries
        cleaned = cleaned.replace(Regex("(?m)^\\s*[-*•]\\s+"), "")

        // Remove citation brackets like [1], [FRY-01]
        cleaned = cleaned.replace(Regex("\\[[A-Za-z0-9_-]+\\]"), "")

        // Naturalize symbols & units for speech
        cleaned = cleaned.replace(Regex("₹\\s*(\\d[\\d,.]*)"), "$1 rupees")
        cleaned = cleaned.replace(Regex("\\$\\s*(\\d[\\d,.]*)"), "$1 dollars")
        cleaned = cleaned.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*%"), "$1 percent")
        cleaned = cleaned.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*°\\s*[Cc]\\b"), "$1 degrees Celsius")
        cleaned = cleaned.replace(Regex("(\\d+(?:\\.\\d+)?)\\s*°\\s*[Ff]\\b"), "$1 degrees Fahrenheit")
        cleaned = cleaned.replace(Regex("(?<=\\s)&(?=\\s)"), "and")

        // Convert em-dashes and spaced en-dashes to natural spoken comma pauses
        cleaned = cleaned.replace(Regex("\\s*[—–]\\s*"), ", ")

        // Apply Hinglish & conversational expansions
        for ((pattern, replacement) in HINGLISH_EXPANSIONS) {
            cleaned = cleaned.replace(pattern, replacement)
        }

        // Convert newlines to gentle pause punctuation if line didn't end with punctuation
        cleaned = cleaned.replace(Regex("(?<![.!?।,])\\s*\\n+"), ". ")

        // Collapse multiple spaces/newlines
        cleaned = cleaned.replace(Regex("\\s+"), " ").trim()

        // Restrict to max 1500 chars per speech utterance to prevent buffer overflow
        return cleaned.take(1500)
    }
}
