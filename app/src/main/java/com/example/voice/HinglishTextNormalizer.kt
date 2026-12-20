package com.example.voice

import com.example.domain.model.VoiceLanguage
import java.util.Locale

/**
 * Intelligent text normalization and script-detection engine for:
 * - Hindi (Devanagari: हिन्दी)
 * - English (Latin: en-IN / en-US)
 * - Hinglish (Code-switched Latin & Devanagari: "Theek hai, main call karta hoon")
 *
 * Ensures TTS engines pronounce Hinglish, Hindi, and English with optimal phonemes,
 * removes markdown formatting, expands abbreviations, and routes to the correct vocal synthesizer.
 */
object HinglishTextNormalizer {

    private val DEVANAGARI_RANGE = '\u0900'..'\u097F'

    // Common Hinglish shorthand expansions for natural TTS output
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
        Regex("(?i)\\binfo\\b") to "information"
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
     * - HINGLISH -> Dynamically selects "hi-IN" if text is Devanagari script,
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
                    // en-IN accurately renders Latin-script Hinglish phonemes without robotic distortion
                    Locale.forLanguageTag("en-IN")
                }
            }
        }
    }

    /**
     * Sanitizes raw AI text for natural spoken audio output:
     * - Strips markdown symbols (*, _, #, `, ~, >)
     * - Removes code blocks, URLs, and noisy technical formatting
     * - Expands Hinglish acronyms
     * - Collapses redundant whitespace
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

        // Remove markdown headers, bold, italics, strikethrough, blockquotes
        cleaned = cleaned.replace(Regex("[#*_~>]+"), " ")

        // Remove bullet markers at line start
        cleaned = cleaned.replace(Regex("(?m)^\\s*[-*•]\\s+"), "")

        // Remove citation brackets like [1], [FRY-01]
        cleaned = cleaned.replace(Regex("\\[[A-Za-z0-9_-]+\\]"), "")

        // Apply Hinglish expansions
        for ((pattern, replacement) in HINGLISH_EXPANSIONS) {
            cleaned = cleaned.replace(pattern, replacement)
        }

        // Collapse multiple spaces/newlines
        cleaned = cleaned.replace(Regex("\\s+"), " ").trim()

        // Restrict to max 1500 chars per speech utterance to prevent buffer overflow
        return cleaned.take(1500)
    }
}
