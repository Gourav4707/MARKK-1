package com.example.voice

import com.example.domain.model.AssistantOrbState

/**
 * Expressive facial morph target states for FRIDAY's 3D model:
 * Computes dynamic facial expression multipliers (smile, surprise, concentration, warmth)
 * based on the assistant's cognitive state (speaking, listening, thinking/processing, executing).
 */
object FacialMorphTargets {

    data class ExpressionMatrix(
        val smileIntensity: Float,
        val concentrationIntensity: Float,
        val surpriseIntensity: Float,
        val browTilt: Float
    )

    fun resolveExpression(state: AssistantOrbState, timeMs: Long): ExpressionMatrix {
        return when (state) {
            AssistantOrbState.SPEAKING -> ExpressionMatrix(
                smileIntensity = 0.85f + (kotlin.math.sin(timeMs * 0.005) * 0.15f).toFloat(),
                concentrationIntensity = 0.1f,
                surpriseIntensity = 0.2f,
                browTilt = 0.0f
            )
            AssistantOrbState.LISTENING -> ExpressionMatrix(
                smileIntensity = 0.45f,
                concentrationIntensity = 0.35f,
                surpriseIntensity = 0.1f,
                browTilt = -0.05f
            )
            AssistantOrbState.PROCESSING -> ExpressionMatrix(
                smileIntensity = 0.2f,
                concentrationIntensity = 0.95f, // Deep concentration during reasoning
                surpriseIntensity = 0.3f,
                browTilt = 0.12f
            )
            AssistantOrbState.EXECUTING -> ExpressionMatrix(
                smileIntensity = 0.60f,
                concentrationIntensity = 0.75f,
                surpriseIntensity = 0.15f,
                browTilt = 0.08f
            )
            AssistantOrbState.ERROR -> ExpressionMatrix(
                smileIntensity = 0.0f,
                concentrationIntensity = 0.85f,
                surpriseIntensity = 0.65f,
                browTilt = -0.2f
            )
            else -> ExpressionMatrix( // IDLE / OFFLINE
                smileIntensity = 0.5f + (kotlin.math.sin(timeMs * 0.002) * 0.1f).toFloat(),
                concentrationIntensity = 0.2f,
                surpriseIntensity = 0.0f,
                browTilt = 0.0f
            )
        }
    }
}
