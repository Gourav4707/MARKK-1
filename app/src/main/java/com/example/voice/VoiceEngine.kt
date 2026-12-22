package com.example.voice

import android.content.Context
import com.example.domain.model.VoiceLanguage
import kotlinx.coroutines.flow.StateFlow

/**
 * Unified Voice Engine for FRIDAY AI.
 * Backed by [FridaySpeechAudioManager] providing:
 * - Multi-lingual Speech-to-Text for Hindi, English, and Hinglish
 * - Multi-lingual Text-to-Speech with script-aware Devanagari vs Latin detection
 * - Echo-suppression and Barge-in audio management
 * - Modern AudioDeviceInfo routing & real-time diagnostics
 */
class VoiceEngine(context: Context) {

    val audioManager = FridaySpeechAudioManager(context)

    val isListening: StateFlow<Boolean> = audioManager.isListening
    val isSpeaking: StateFlow<Boolean> = audioManager.isSpeaking
    val partialTranscript: StateFlow<String> = audioManager.partialTranscript
    val amplitude: StateFlow<Float> = audioManager.amplitude
    val availableVoices: StateFlow<List<String>> = audioManager.availableVoices
    val voiceError: StateFlow<String?> = audioManager.voiceError
    val routingMode: StateFlow<AudioRoutingMode> = audioManager.routingMode
    val diagnostics: StateFlow<AudioDiagnostics> = audioManager.diagnostics

    fun isSpeechRecognitionAvailable(): Boolean =
        audioManager.isSpeechRecognitionAvailable()

    fun refreshAudioRouting() = audioManager.refreshAudioRouting()

    suspend fun runMicSignalTest(): String = audioManager.runMicSignalTest()

    fun startListening(
        language: VoiceLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String, Int) -> Unit
    ) {
        audioManager.startListening(language, onFinalResult, onError)
    }

    fun stopListening() {
        audioManager.stopListening()
    }

    fun cancelListening() {
        audioManager.cancelListening()
    }

    fun speak(
        text: String,
        language: VoiceLanguage,
        speechRate: Float,
        pitch: Float,
        preferredVoiceName: String = "",
        queueAdd: Boolean = false,
        onDone: (() -> Unit)? = null
    ) {
        audioManager.speak(text, language, speechRate, pitch, preferredVoiceName, queueAdd, onDone)
    }

    fun attachOnSpeechQueueDone(onDone: (() -> Unit)?) {
        audioManager.attachOnSpeechQueueDone(onDone)
    }

    fun stopSpeaking(invokeCallback: Boolean = false) {
        audioManager.stopSpeaking(invokeCallback)
    }

    fun release() {
        audioManager.release()
    }
}
