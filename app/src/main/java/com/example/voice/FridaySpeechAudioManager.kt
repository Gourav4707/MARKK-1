package com.example.voice

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.domain.model.VoiceLanguage
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.sqrt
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
    val recognizerServiceName: String = "Default",
    val micMuted: Boolean = false,
    val lastErrorCode: Int? = null,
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
    @Volatile private var lastQueuedUtteranceId: String? = null
    @Volatile private var lastCompletedUtteranceId: String? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var activeListenRunnable: Runnable? = null
    private var sessionToken: Int = 0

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
                ?.sortedWith(
                    compareByDescending<android.speech.tts.Voice> { it.quality }
                        .thenByDescending { it.locale.country == "IN" }
                        .thenBy { it.name }
                )
                ?.map { it.name }
                .orEmpty()
            _availableVoices.value = voices
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query system TTS voices", e)
        }
    }

    private fun resolveBestNaturalVoice(optimalLocale: Locale, preferredVoiceName: String): android.speech.tts.Voice? {
        val allVoices = runCatching { tts?.voices }.getOrNull() ?: return null
        if (preferredVoiceName.isNotBlank()) {
            allVoices.firstOrNull { it.name == preferredVoiceName }?.let { return it }
        }
        return allVoices
            .filter { voice ->
                voice.locale.language == optimalLocale.language && !voice.isNetworkConnectionRequired
            }
            .maxWithOrNull(
                compareBy<android.speech.tts.Voice> { it.locale.country == optimalLocale.country }
                    .thenBy { it.quality }
                    .thenBy { !it.name.contains("legacy", ignoreCase = true) }
                    .thenBy {
                        // Google TTS female-timbre natural voices often contain "hie", "end", "enc", "sfg", "tpf", "female"
                        val n = it.name.lowercase()
                        n.contains("end") || n.contains("enc") || n.contains("hie") || n.contains("hia") ||
                            n.contains("sfg") || n.contains("tpf") || n.contains("female")
                    }
            )
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
                // Echo suppression: Ensure microphone listening is terminated immediately
                if (_isListening.value || speechRecognizer != null) {
                    mainHandler.post { cancelListeningInternal() }
                }
                startSpeakingAmplitudeSimulation()
            }

            override fun onDone(utteranceId: String?) {
                lastCompletedUtteranceId = utteranceId
                val isFinalQueued = utteranceId == null || utteranceId == lastQueuedUtteranceId
                if (isFinalQueued) {
                    _isSpeaking.value = false
                    stopSpeakingAmplitudeSimulation()
                    abandonAudioFocus()
                    mainHandler.post {
                        val cb = activeUtteranceCallback
                        activeUtteranceCallback = null
                        cb?.invoke()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                lastCompletedUtteranceId = utteranceId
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

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun startListening(
        language: VoiceLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String, Int) -> Unit
    ) {
        startListeningInternal(
            language = language,
            onFinalResult = onFinalResult,
            onError = onError,
            retryCount = 0,
            useSystemDefaultLocale = false
        )
    }

    fun resolveBestRecognitionComponent(): ComponentName? {
        return runCatching {
            val pm = context.packageManager
            val intent = Intent(RecognitionService.SERVICE_INTERFACE)
            val services = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentServices(intent, 0)
            }
            if (services.isEmpty()) return null
            val pkgPriority = listOf(
                "com.google.android.googlequicksearchbox",
                "com.google.android.tts",
                "com.google.android.as"
            )
            val preferred = pkgPriority.firstNotNullOfOrNull { targetPkg ->
                services.firstOrNull { it.serviceInfo.packageName == targetPkg }
            } ?: services.first()
            ComponentName(preferred.serviceInfo.packageName, preferred.serviceInfo.name)
        }.getOrNull()
    }

    private fun createBestSpeechRecognizer(preferSystemDefault: Boolean = false): Pair<SpeechRecognizer, String> {
        if (!preferSystemDefault) {
            val preferredComponent = resolveBestRecognitionComponent()
            if (preferredComponent != null) {
                runCatching {
                    return SpeechRecognizer.createSpeechRecognizer(context, preferredComponent) to preferredComponent.packageName
                }.onFailure {
                    Log.w(TAG, "Bound SpeechRecognizer failed for $preferredComponent, trying default", it)
                }
            }
        }
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching {
                return SpeechRecognizer.createSpeechRecognizer(context) to "system-default"
            }.onFailure {
                Log.w(TAG, "Default SpeechRecognizer failed, checking on-device", it)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(context) to "on-device"
        }
        return SpeechRecognizer.createSpeechRecognizer(context) to "system-default"
    }

    fun isMicMuted(): Boolean = runCatching { audioManager?.isMicrophoneMute == true }.getOrDefault(false)

    suspend fun runMicSignalTest(durationMs: Long = 2_400L): String = withContext(Dispatchers.IO) {
        if (!hasRecordAudioPermission()) {
            return@withContext "Mic permission not granted. Allow Microphone access first."
        }
        if (isMicMuted()) {
            return@withContext "Microphone is MUTED in Android audio settings!"
        }
        val sampleRate = 16_000
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        if (minBuf <= 0) {
            return@withContext "Audio hardware returned invalid buffer size ($minBuf)."
        }
        val bufferSize = (minBuf * 2).coerceAtLeast(4096)
        val recorder = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, channelConfig, encoding, bufferSize)
        } catch (e: SecurityException) {
            return@withContext "Android blocked microphone capture: ${e.localizedMessage}"
        } catch (e: Exception) {
            return@withContext "Mic init failed: ${e.localizedMessage}"
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return@withContext "Microphone is busy or unavailable (used by another app/service)."
        }
        val pcm = ShortArray(bufferSize / 2)
        var peakDb = -90.0
        var avgDbSum = 0.0
        var chunks = 0
        try {
            recorder.startRecording()
            val endAt = System.currentTimeMillis() + durationMs
            while (System.currentTimeMillis() < endAt) {
                val read = recorder.read(pcm, 0, pcm.size)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = pcm[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read)
                    val db = if (rms > 1.0) 20.0 * log10(rms / 32767.0) else -90.0
                    if (db > peakDb) peakDb = db
                    avgDbSum += db
                    chunks++
                }
            }
        } catch (e: Exception) {
            return@withContext "Mic read error: ${e.localizedMessage}"
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
        if (chunks == 0) {
            return@withContext "No audio samples received from mic."
        }
        val avgDb = avgDbSum / chunks
        val verdict = when {
            peakDb < -52.0 -> "Very quiet/no signal detected. Check mic hole, case, or Bluetooth headset."
            peakDb < -35.0 -> "Normal soft voice detected clearly — mic is healthy."
            else -> "Strong, clear voice signal detected — mic is working great."
        }
        "Peak ${peakDb.toInt()} dBFS (avg ${avgDb.toInt()} dBFS). $verdict"
    }

    private fun startListeningInternal(
        language: VoiceLanguage,
        onFinalResult: (String) -> Unit,
        onError: (String, Int) -> Unit,
        retryCount: Int,
        useSystemDefaultLocale: Boolean
    ) {
        mainHandler.post {
            activeListenRunnable?.let { mainHandler.removeCallbacks(it) }
            activeListenRunnable = null

            // Barge-in: Immediately cut off any playing TTS audio without firing follow-up callback
            if (_isSpeaking.value) {
                stopSpeaking(invokeCallback = false)
            }

            if (!hasRecordAudioPermission()) {
                val msg = mapSpeechError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                _voiceError.value = msg
                publishDiagnostics(lastError = msg, lastErrorCode = SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                onError(msg, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                return@post
            }

            if (isMicMuted()) {
                val msg = "Your phone microphone is currently muted. Unmute it and try again."
                _voiceError.value = msg
                publishDiagnostics(lastError = msg, lastErrorCode = SpeechRecognizer.ERROR_AUDIO)
                onError(msg, SpeechRecognizer.ERROR_AUDIO)
                return@post
            }

            val hasOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            if (!isSpeechRecognitionAvailable() && !hasOnDevice) {
                val errorMsg = "No Speech Recognition service found. Opening Google voice dialog…"
                _voiceError.value = errorMsg
                publishDiagnostics(lastError = errorMsg, lastErrorCode = -1)
                onError(errorMsg, -1)
                return@post
            }

            ensureNormalAudioModeForListening()

            _currentLanguage.value = language
            _voiceError.value = null
            if (retryCount == 0) {
                _partialTranscript.value = ""
            }

            // Destroy any previous recognizer WITHOUT flashing isListening=false to UI observers
            destroyRecognizerOnly()

            val myToken = ++sessionToken
            var lastPartial = ""
            var resultDelivered = false
            var speechSeen = false

            val (recognizer, serviceLabel) = try {
                createBestSpeechRecognizer(preferSystemDefault = retryCount > 0)
            } catch (e: Exception) {
                _isListening.value = false
                val msg = e.localizedMessage ?: "Failed to create speech recognizer."
                _voiceError.value = msg
                publishDiagnostics(lastError = msg, lastErrorCode = -1)
                onError(msg, -1)
                return@post
            }
            speechRecognizer = recognizer

            fun scheduleDestroyAndCleanup() {
                val toDestroy = recognizer
                if (speechRecognizer === toDestroy) {
                    speechRecognizer = null
                }
                // Defer destroy off the RecognitionListener binder callback to prevent dead-object issues on Samsung/Pixel
                mainHandler.post {
                    runCatching {
                        toDestroy.cancel()
                        toDestroy.destroy()
                    }
                }
            }

            fun deliverResult(text: String) {
                if (resultDelivered || myToken != sessionToken) return
                resultDelivered = true
                _isListening.value = false
                _amplitude.value = 0f
                _partialTranscript.value = text
                scheduleDestroyAndCleanup()
                onFinalResult(text)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (myToken != sessionToken) return
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    if (myToken != sessionToken) return
                    speechSeen = true
                    _isListening.value = true
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (myToken != sessionToken) return
                    _amplitude.value = normalizeRmsForQuietSpeech(rmsdB)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (myToken != sessionToken) return
                    _amplitude.value = 0f
                }

                override fun onError(error: Int) {
                    if (myToken != sessionToken || resultDelivered) return
                    _amplitude.value = 0f
                    scheduleDestroyAndCleanup()

                    // Rescue partial transcript before failing on NO_MATCH/TIMEOUT
                    if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                        lastPartial.isNotBlank()
                    ) {
                        Log.i(TAG, "Rescued soft-voice partial transcript after error=$error: '$lastPartial'")
                        deliverResult(lastPartial)
                        return
                    }

                    // Fast single retry for transient busy/audio/locale errors
                    if (retryCount < 1 && error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        val r = Runnable {
                            startListeningInternal(language, onFinalResult, onError, retryCount + 1, useSystemDefaultLocale)
                        }
                        activeListenRunnable = r
                        mainHandler.postDelayed(r, 180L)
                        return
                    }
                    if (retryCount < 1 && error == SpeechRecognizer.ERROR_AUDIO && !speechSeen) {
                        val r = Runnable {
                            startListeningInternal(language, onFinalResult, onError, retryCount + 1, useSystemDefaultLocale)
                        }
                        activeListenRunnable = r
                        mainHandler.postDelayed(r, 160L)
                        return
                    }
                    if (!useSystemDefaultLocale && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_CLIENT)) {
                        val r = Runnable {
                            startListeningInternal(language, onFinalResult, onError, retryCount + 1, useSystemDefaultLocale = true)
                        }
                        activeListenRunnable = r
                        mainHandler.postDelayed(r, 100L)
                        return
                    }

                    _isListening.value = false
                    val message = "${mapSpeechError(error)} [code $error · $serviceLabel]"
                    if (error != SpeechRecognizer.ERROR_CLIENT || retryCount >= 1) {
                        _voiceError.value = message
                        publishDiagnostics(
                            recognizerServiceName = serviceLabel,
                            lastError = message,
                            lastErrorCode = error
                        )
                        onError(message, error)
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (myToken != sessionToken || resultDelivered) return
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                    val finalCandidate = best.ifBlank { lastPartial.trim() }

                    if (finalCandidate.isNotBlank()) {
                        deliverResult(finalCandidate)
                    } else {
                        _isListening.value = false
                        _amplitude.value = 0f
                        scheduleDestroyAndCleanup()
                        val msg = "No speech matched [code 7 · $serviceLabel]. Try again or tap HD Mic."
                        _voiceError.value = msg
                        publishDiagnostics(recognizerServiceName = serviceLabel, lastError = msg, lastErrorCode = SpeechRecognizer.ERROR_NO_MATCH)
                        onError(msg, SpeechRecognizer.ERROR_NO_MATCH)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (myToken != sessionToken) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        speechSeen = true
                        lastPartial = partial
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = buildSpeechIntent(language, useSystemDefaultLocale)
            try {
                recognizer.startListening(intent)
                _isListening.value = true
                publishDiagnostics(
                    activeLocaleTag = if (useSystemDefaultLocale) Locale.getDefault().toLanguageTag() else language.code,
                    recognizerServiceName = serviceLabel,
                    lastError = null,
                    lastErrorCode = null
                )
            } catch (e: Exception) {
                _isListening.value = false
                scheduleDestroyAndCleanup()
                val msg = e.localizedMessage ?: "Failed to start speech recognition."
                _voiceError.value = msg
                publishDiagnostics(recognizerServiceName = serviceLabel, lastError = msg, lastErrorCode = -1)
                onError(msg, -1)
            }
        }
    }

    internal fun normalizeRmsForQuietSpeech(rmsdB: Float): Float {
        return ((rmsdB + 3f) / 9f).coerceIn(0f, 1f)
    }

    internal fun buildSpeechIntent(
        language: VoiceLanguage,
        useSystemDefaultLocale: Boolean = false
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)

            // Snappy thresholds: fast end-of-speech capture for quick voice turns
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)

            if (useSystemDefaultLocale) {
                val sysTag = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, sysTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, sysTag)
                return@apply
            }

            when (language) {
                VoiceLanguage.HINDI -> {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                    // Allow mixed English app/action names inside Hindi sentences
                    putStringArrayListExtra(
                        EXTRA_ADDITIONAL_LANGUAGES,
                        arrayListOf("hi-IN", "en-IN")
                    )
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

    private fun ensureNormalAudioModeForListening() {
        val am = audioManager ?: return
        runCatching {
            if (am.mode == AudioManager.MODE_IN_COMMUNICATION &&
                _routingMode.value != AudioRoutingMode.BLUETOOTH_SCO
            ) {
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            activeListenRunnable?.let { mainHandler.removeCallbacks(it) }
            activeListenRunnable = null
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
            activeListenRunnable?.let { mainHandler.removeCallbacks(it) }
            activeListenRunnable = null
            sessionToken++
            cancelListeningInternal()
        }
    }

    private fun destroyRecognizerOnly() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun cancelListeningInternal() {
        destroyRecognizerOnly()
        _isListening.value = false
        _amplitude.value = 0f
    }

    // ─────────────────────────────────────────────────────────────
    // 3. Text-to-Speech Output (Hindi, English, Hinglish)
    // ─────────────────────────────────────────────────────────────

    fun speak(
        text: String,
        language: VoiceLanguage,
        speechRate: Float = 1.15f,
        pitch: Float = 1.0f,
        preferredVoiceName: String = "",
        queueAdd: Boolean = false,
        onDone: (() -> Unit)? = null
    ) {
        if (!ttsReady || text.isBlank()) {
            if (!queueAdd) onDone?.invoke()
            return
        }

        mainHandler.post {
            if (!queueAdd) {
                cancelListeningInternal()
                requestAudioFocus()
                lastCompletedUtteranceId = null
            }

            if (onDone != null || !queueAdd) {
                activeUtteranceCallback = onDone
            }

            val cleanedText = HinglishTextNormalizer.prepareTtsSpokenText(text)
            if (cleanedText.isBlank()) {
                if (!queueAdd) {
                    activeUtteranceCallback = null
                    onDone?.invoke()
                }
                return@post
            }

            val optimalLocale = HinglishTextNormalizer.resolveOptimalTtsLocale(cleanedText, language)
            try {
                tts?.language = optimalLocale
                publishDiagnostics(activeLocaleTag = optimalLocale.toLanguageTag())
            } catch (e: Exception) {
                Log.w(TAG, "Failed setting TTS locale $optimalLocale", e)
            }

            // Natural prosody modulation: slight lift on questions, slightly gentler rate on longer thoughts
            val isQuestion = cleanedText.endsWith("?")
            val isLongThought = cleanedText.length > 140
            val prosodyRate = (speechRate * if (isLongThought) 0.97f else 1.0f).coerceIn(0.6f, 1.8f)
            val prosodyPitch = (pitch + if (isQuestion) 0.03f else 0f).coerceIn(0.6f, 1.5f)
            tts?.setSpeechRate(prosodyRate)
            tts?.setPitch(prosodyPitch)

            resolveBestNaturalVoice(optimalLocale, preferredVoiceName)?.let { naturalVoice ->
                runCatching { tts?.voice = naturalVoice }
            }

            _isSpeaking.value = true
            val utteranceId = UUID.randomUUID().toString()
            lastQueuedUtteranceId = utteranceId
            val mode = if (queueAdd) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
            tts?.speak(cleanedText, mode, null, utteranceId)
        }
    }

    /**
     * Attaches a completion callback to the most recently queued streaming utterance.
     * Fires immediately if TTS has already finished speaking that utterance.
     */
    fun attachOnSpeechQueueDone(onDone: (() -> Unit)?) {
        mainHandler.post {
            if (onDone == null) {
                activeUtteranceCallback = null
                return@post
            }
            val queued = lastQueuedUtteranceId
            if (!_isSpeaking.value && (queued == null || queued == lastCompletedUtteranceId)) {
                activeUtteranceCallback = null
                onDone()
            } else {
                activeUtteranceCallback = onDone
            }
        }
    }

    fun stopSpeaking(invokeCallback: Boolean = false) {
        mainHandler.post {
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            lastQueuedUtteranceId = null
            lastCompletedUtteranceId = null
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
        recognizerServiceName: String = _diagnostics.value.recognizerServiceName,
        lastError: String? = _diagnostics.value.lastError,
        lastErrorCode: Int? = _diagnostics.value.lastErrorCode
    ) {
        val hasOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        _diagnostics.value = AudioDiagnostics(
            ttsReady = ttsReady,
            sttAvailable = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false) || hasOnDevice,
            activeLocaleTag = activeLocaleTag,
            activeVoiceCount = _availableVoices.value.size,
            routingMode = _routingMode.value,
            recognizerServiceName = recognizerServiceName,
            micMuted = isMicMuted(),
            lastErrorCode = lastErrorCode,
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
            activeListenRunnable?.let { mainHandler.removeCallbacks(it) }
            activeListenRunnable = null
            sessionToken++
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
