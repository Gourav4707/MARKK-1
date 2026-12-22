package com.example.voice

/**
 * Extracts completed spoken sentences from streaming AI output so TTS can start
 * vocalizing the first sentence immediately instead of waiting for full generation.
 */
object StreamingSentenceSplitter {

    data class SplitResult(
        val readySentences: List<String>,
        val nextConsumedIndex: Int
    )

    private const val MIN_FIRST_SENTENCE_CHARS = 12
    private val TERMINAL_CHARS = charArrayOf('.', '?', '!', '।', '\n')

    fun extractReadySentences(
        accumulatedText: String,
        consumedIndex: Int
    ): SplitResult {
        if (consumedIndex >= accumulatedText.length) {
            return SplitResult(emptyList(), consumedIndex)
        }
        val sentences = mutableListOf<String>()
        var start = consumedIndex
        var i = consumedIndex

        while (i < accumulatedText.length) {
            val ch = accumulatedText[i]
            val isBoundary = when {
                ch == '।' || ch == '\n' -> true
                ch == '.' || ch == '?' || ch == '!' -> {
                    val hasFollowingSpace = i + 1 < accumulatedText.length && accumulatedText[i + 1].isWhitespace()
                    val isDecimal = ch == '.' &&
                        i > start &&
                        i + 1 < accumulatedText.length &&
                        accumulatedText[i - 1].isDigit() &&
                        accumulatedText[i + 1].isDigit()
                    hasFollowingSpace && !isDecimal
                }
                else -> false
            }

            if (isBoundary) {
                val endExclusive = i + 1
                val candidate = accumulatedText.substring(start, endExclusive).trim()
                if (candidate.length >= MIN_FIRST_SENTENCE_CHARS || (sentences.isNotEmpty() && candidate.isNotBlank())) {
                    sentences.add(candidate)
                    var next = endExclusive
                    while (next < accumulatedText.length && accumulatedText[next].isWhitespace()) {
                        next++
                    }
                    start = next
                    i = next
                    continue
                }
            }
            i++
        }

        return SplitResult(sentences, start)
    }

    fun extractTrailing(accumulatedText: String, consumedIndex: Int): String {
        if (consumedIndex >= accumulatedText.length) return ""
        return accumulatedText.substring(consumedIndex).trim()
    }
}
