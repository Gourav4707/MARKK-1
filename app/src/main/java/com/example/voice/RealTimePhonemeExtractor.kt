package com.example.voice

import kotlin.math.sin

/**
 * Real-time Phoneme & Viseme Extractor for speech audio synchronization.
 * Maps spoken text and audio RMS amplitude to mouth/jaw viseme shapes (closed, open, wide)
 * for synchronized 3D avatar talking animation.
 */
object RealTimePhonemeExtractor {

    enum class VisemeShape(val jawOpenRatio: Float, val lipWidthRatio: Float) {
        CLOSED(0.0f, 1.0f),      // M, B, P, silence
        SLIGHT(0.25f, 1.05f),    // S, T, D, N
        OPEN(0.70f, 1.15f),      // A, O, E vowels
        WIDE(0.90f, 1.25f)       // U, I, exclamation
    }

    fun extractViseme(textSegment: String, currentAmplitude: Float): VisemeShape {
        if (textSegment.isBlank() || currentAmplitude < 0.05f) {
            return VisemeShape.CLOSED
        }
        val lastChar = textSegment.takeLast(1).lowercase().firstOrNull() ?: 'a'
        return when (lastChar) {
            in "aeiou" -> VisemeShape.OPEN
            in "bmp" -> VisemeShape.CLOSED
            in "szth" -> VisemeShape.SLIGHT
            else -> VisemeShape.WIDE
        }
    }

    fun calculatePhonemeScale(amplitude: Float, timeMs: Long): Float {
        val speechPulse = sin(timeMs * 0.025).toFloat() * 0.08f
        return 1.0f + (amplitude * 0.12f) + (if (amplitude > 0.1f) speechPulse else 0f)
    }
}
