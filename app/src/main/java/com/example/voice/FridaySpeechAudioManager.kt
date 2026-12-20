package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.domain.model.VoiceLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private const val TAG = "FridaySpeechAudioMgr"
private const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"

/**
 * Audio routing hardware mode indicator.
 */
enum class AudioRoutingMode(val label: String, val shortTag: String) {
    SPEAKER("SPEAKERPHONE", "SPK"),
    BLUETOOTH_SCO("BLUETOOTH SCO", "BT"),
    WIRED_HEADSET("WIRED HEADSET", "WHD"),
    NORMAL("DEFAULT SYSTEM", "SYS")
}

/**
 * Snapshot of live speech & audio engine health for diagnostics UI.
 */
data class AudioDiagnostics(
    val ttsReady: Boolean = false,
    val sttAvailable: Boolean = false,
    val activeLocaleTag: String = "en-IN",
    val activeVoiceCount: Int = 0,
    val routingMode: AudioRoutingMode = AudioRoutingMode.NORMAL,
    val lastError: String? = null
)

/**
 * Core Speech-to-Text and Text-to-Speech Audio Manager for FRIDAY AI.
 *
 * Uses modern Android APIs (no deprecated Locale constructors or AudioManager route flags):
 * - AudioDeviceCallback + AudioManager.getDevices(GET_DEVICES_OUTPUTS) for live routing updates
 * - Locale.forLanguageTag(...) for Hindi, English, and Hinglish routing
 * - Echo-suppression latch: STT cancels whenever TTS vocalizes
 * - Barge-in: TTS stops immediately when new listening is requested
 * - Completion callback for hands-free multi-turn conversation loops
 */
class FridaySpeechAudioManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scopeJob = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.Main + scopeJob)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var audioFocusRequest: AudioFocusRequest? = null
    private var speakingAmplitudeJob: Job? = null
    private var activeUtteranceCallback: (() -> Unit)? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null

    // ── Observable Reactive States ──

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<String>>(emptyList())
    val availableVoices: StateFlow<List<String>> = _availableVoices.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _routingMode = MutableStateFlow(AudioRoutingMode.NORMAL)
    val routingMode: StateFlow<AudioRoutingMode> = _routingMode.asStateFlow()

    private val _currentLanguage = MutableStateFlow(VoiceLanguage.HINGLISH)
    val currentLanguage: StateFlow<VoiceLanguage> = _currentLanguage.asStateFlow()

    private val _diagnostics = MutableStateFlow(
        AudioDiagnostics(
            sttAvailable = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        )
    )
    val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()

    init {
        initTtsEngine()
        registerAudioDeviceMonitor()
        refreshAudioRouting()
    }

    // ─────────────────────────────────────────────────────────────
    // 1. Text-to-Speech Engine Initialization & Management
    // ─────────────────────────────────────────────────────────────

    private fun initTtsEngine() {
        try {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.language = Locale.forLanguageTag("en-IN")
                    queryAvailableVoices()
                    setupUtteranceListener()
                    publishDiagnostics(activeLocaleTag = "en-IN")
                    Log.i(TAG, "TTS initialized successfully with en-IN base.")
                } else {
                    ttsReady = false
                    publishDiagnostics()
                    Log.w(TAG, "TTS initialization reported non-success status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TTS engine", e)
        }
    }

    private fun queryAvailableVoices() {
        try {
            val voices = tts?.voices
                ?.filter { voice ->
                    val lang = voice.locale.language
                    (lang == "en" || lang == "hi") && !voice.isNetworkConnectionRequired
                }
                ?.map { it.name }
                ?.sorted()
                .orEmpty()
            _availableVoices.value = voices
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query system TTS voices", e)
        }
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                // Echo suppression: Ensure microphone listening is terminated immediately
                mainHandler.post { cancelListeningInternal() }
                startSpeakingAmplitudeSimulation()
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
                stopSpeakingAmplitudeSimulation()
                abandonAudioFocus()
                mainHandler.post {
                    val cb = activeUtteranceCallback
                    activeUtteranceCallback = null
                    cb?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                stopSpeakingAmplitudeSimulation()
                abandonAudioFocus()
                mainHandler.post {
                    activeUtteranceCallback = null
                }
            }
        })
    }

    // ─────────────────────────────────────────────────────────────
    // 2. Speech-to-Text Recognition (Hindi, English, Hinglish)
    // ─────────────────────────────────────────────────────────────

    fun isSpeechRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startListening(
        language: VoiceLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String, Int) -> Unit
    ) {
        mainHandler.post {
            // Barge-in: Immediately cut off any playing TTS audio without firing follow-up callback
            if (_isSpeaking.value) {
                stopSpeaking(invokeCallback = false)
            }

            if (!isSpeechRecognitionAvailable()) {
                val errorMsg = "Android Speech Recognition service is unavailable on this device."
                _voiceError.value = errorMsg
                publishDiagnostics(lastError = errorMsg)
                onError(errorMsg, -1)
                return@post
            }

            _currentLanguage.value = language
            _voiceError.value = null
            _partialTranscript.value = ""
            cancelListeningInternal()

            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    _isListening.value = true
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _amplitude.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _amplitude.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _amplitude.value = 0f
                    val message = mapSpeechError(error)
                    cancelListeningInternal()
                    if (error != SpeechRecognizer.ERROR_CLIENT) {
                        _voiceError.value = message
                        publishDiagnostics(lastError = message)
                        onError(message, error)
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _amplitude.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty().trim()
                    _partialTranscript.value = text

                    if (text.isNotBlank()) {
                        onFinalResult(text)
                    } else {
                        onError("I didn't catch that. Tap the mic and try again.", SpeechRecognizer.ERROR_NO_MATCH)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = buildSpeechIntent(language)
            try {
                recognizer.startListening(intent)
                _isListening.value = true
                publishDiagnostics(activeLocaleTag = language.code, lastError = null)
            } catch (e: Exception) {
                _isListening.value = false
                val msg = e.localizedMessage ?: "Failed to start speech recognition."
                _voiceError.value = msg
                publishDiagnostics(lastError = msg)
                onError(msg, -1)
            }
        }
    }

    internal fun buildSpeechIntent(language: VoiceLanguage): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)

            when (language) {
                VoiceLanguage.HINDI -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
                }
                VoiceLanguage.ENGLISH -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                    putStringArrayListExtra(
                        EXTRA_ADDITIONAL_LANGUAGES,
                        arrayListOf("en-IN", "en-US", "en-GB")
                    )
                }
                VoiceLanguage.HINGLISH -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                    putStringArrayListExtra(
                        EXTRA_ADDITIONAL_LANGUAGES,
                        arrayListOf("hi-IN", "en-IN")
                    )
                }
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _amplitude.value = 0f
        }
    }

    fun cancelListening() {
        mainHandler.post {
            cancelListeningInternal()
        }
    }

    private fun cancelListeningInternal() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        _isListening.value = false
        _amplitude.value = 0f
    }

    // ─────────────────────────────────────────────────────────────
    // 3. Text-to-Speech Output (Hindi, English, Hinglish)
    // ─────────────────────────────────────────────────────────────

    fun speak(
        text: String,
        language: VoiceLanguage,
        speechRate: Float = 1.0f,
        pitch: Float = 1.0f,
        preferredVoiceName: String = "",
        onDone: (() -> Unit)? = null
    ) {
        if (!ttsReady || text.isBlank()) {
            onDone?.invoke()
            return
        }

        mainHandler.post {
            cancelListeningInternal()
            requestAudioFocus()

            activeUtteranceCallback = onDone

            val cleanedText = HinglishTextNormalizer.prepareTtsSpokenText(text)
            if (cleanedText.isBlank()) {
                activeUtteranceCallback = null
                onDone?.invoke()
                return@post
            }

            val optimalLocale = HinglishTextNormalizer.resolveOptimalTtsLocale(cleanedText, language)
            try {
                tts?.language = optimalLocale
                publishDiagnostics(activeLocaleTag = optimalLocale.toLanguageTag())
            } catch (e: Exception) {
                Log.w(TAG, "Failed setting TTS locale $optimalLocale", e)
            }

            tts?.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))
            tts?.setPitch(pitch.coerceIn(0.6f, 1.5f))

            if (preferredVoiceName.isNotBlank()) {
                tts?.voices?.firstOrNull { it.name == preferredVoiceName }?.let { voice ->
                    tts?.voice = voice
                }
            }

            _isSpeaking.value = true
            val utteranceId = UUID.randomUUID().toString()
            tts?.speak(cleanedText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    fun stopSpeaking(invokeCallback: Boolean = false) {
        mainHandler.post {
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            _isSpeaking.value = false
            stopSpeakingAmplitudeSimulation()
            abandonAudioFocus()
            val cb = activeUtteranceCallback
            activeUtteranceCallback = null
            if (invokeCallback) cb?.invoke()
        }
    }

    // ─────────────────────────────────────────────────────────────
    // 4. Amplitude & Vocal Energy Modulation for Visualizers
    // ─────────────────────────────────────────────────────────────

    private fun startSpeakingAmplitudeSimulation() {
        speakingAmplitudeJob?.cancel()
        speakingAmplitudeJob = scope.launch {
            var step = 0
            while (isActive && _isSpeaking.value) {
                val base = 0.35f
                val wobble = kotlin.math.sin(step * 0.45).toFloat() * 0.25f
                val randomMod = kotlin.random.Random.nextFloat() * 0.20f
                _amplitude.value = (base + wobble + randomMod).coerceIn(0.1f, 0.95f)
                step++
                delay(65L)
            }
            _amplitude.value = 0f
        }
    }

    private fun stopSpeakingAmplitudeSimulation() {
        speakingAmplitudeJob?.cancel()
        speakingAmplitudeJob = null
        _amplitude.value = 0f
    }

    // ─────────────────────────────────────────────────────────────
    // 5. AudioFocus & Modern AudioDeviceInfo Routing Controls
    // ─────────────────────────────────────────────────────────────

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener { focusChange ->
                    when (focusChange) {
                        AudioManager.AUDIOFOCUS_LOSS,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> stopSpeaking(invokeCallback = false)
                    }
                }
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        }
    }

    private fun registerAudioDeviceMonitor() {
        val am = audioManager ?: return
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                refreshAudioRouting()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                refreshAudioRouting()
            }
        }
        audioDeviceCallback = callback
        runCatching { am.registerAudioDeviceCallback(callback, mainHandler) }
    }

    fun refreshAudioRouting() {
        val am = audioManager ?: run {
            _routingMode.value = AudioRoutingMode.NORMAL
            publishDiagnostics()
            return
        }
        val mode = resolveRoutingFromOutputs(am.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
        _routingMode.value = mode
        publishDiagnostics()
    }

    internal fun resolveRoutingFromOutputs(devices: Array<AudioDeviceInfo>): AudioRoutingMode {
        val hasBluetooth = devices.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        val hasWired = devices.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val hasSpeaker = devices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        return when {
            hasBluetooth -> AudioRoutingMode.BLUETOOTH_SCO
            hasWired -> AudioRoutingMode.WIRED_HEADSET
            hasSpeaker -> AudioRoutingMode.SPEAKER
            else -> AudioRoutingMode.NORMAL
        }
    }

    private fun publishDiagnostics(
        activeLocaleTag: String = _diagnostics.value.activeLocaleTag,
        lastError: String? = _diagnostics.value.lastError
    ) {
        _diagnostics.value = AudioDiagnostics(
            ttsReady = ttsReady,
            sttAvailable = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false),
            activeLocaleTag = activeLocaleTag,
            activeVoiceCount = _availableVoices.value.size,
            routingMode = _routingMode.value,
            lastError = lastError
        )
    }

    internal fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone availability."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice commands."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs network connectivity on this device."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Please speak closer and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Wait a moment and retry."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out with no voice detected."
        SpeechRecognizer.ERROR_SERVER -> "Speech server error. Please try again."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Selected speech language is not installed on this device."
        else -> "Voice recognition interrupted (code $code)."
    }

    fun release() {
        mainHandler.post {
            audioDeviceCallback?.let { cb ->
                runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
            }
            audioDeviceCallback = null
            cancelListeningInternal()
            stopSpeakingAmplitudeSimulation()
            tts?.stop()
            tts?.shutdown()
            tts = null
            ttsReady = false
            abandonAudioFocus()
            scopeJob.cancel()
        }
    }
}
