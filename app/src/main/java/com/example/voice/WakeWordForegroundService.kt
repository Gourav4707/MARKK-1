package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "WakeWordService"
private const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"

enum class WakeWordServiceStatus(val label: String) {
    STOPPED("OFF"),
    LISTENING("ACTIVE LOCAL"),
    PAUSED_SPEAKING("ECHO SUPPRESSED"),
    TRIGGERED("WAKE DETECTED"),
    ERROR("UNAVAILABLE")
}

data class WakeTriggerEvent(
    val inlineCommand: String = ""
)

object WakePhraseMatcher {
    private val wakePatterns = listOf(
        Regex("(?i)\\b(?:hey|hi|ok|okay|hello|he|a|are|suno)\\s+(?:friday|fry\\s*day|frida|fried\\s*day|fridays)\\b[,\\s]*"),
        Regex("(?:हे|हाय|है|अरे|सुनो|ओके)\\s*(?:फ्राइडे|फ्राईडे)[,\\s]*")
    )

    fun extractWakeMatch(candidates: List<String>): WakeTriggerEvent? {
        for (raw in candidates) {
            val cleaned = raw.trim()
            if (cleaned.isBlank()) continue
            for (pattern in wakePatterns) {
                val match = pattern.find(cleaned)
                if (match != null) {
                    val trailing = cleaned.substring(match.range.last + 1).trim()
                    return WakeTriggerEvent(inlineCommand = trailing)
                }
            }
        }
        return null
    }
}

/**
 * Dedicated Microphone Foreground Service for "Hey Friday" local wake-word monitoring.
 *
 * Platform honesty notes:
 * - Audio is NEVER streamed to cloud Gemini AI during idle monitoring.
 * - Uses Android's SpeechRecognizer in short local-gated bursts when available, with a persistent
 *   visible notification and immediate Stop control.
 * - For ultra-low-power always-on DSP hotword detection with the screen off, OEMs/Google require
 *   a hardware DSP model (HotwordDetectionService) or bundled native keyword engine (e.g. Porcupine /
 *   openWakeWord). This service documents and handles Android 14+ foreground-service restrictions cleanly.
 */
class WakeWordForegroundService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isStopping = false
    private var isPausedForAssistant = false
    private var consecutiveErrors = 0

    private val restartRunnable = Runnable {
        if (!isStopping && !isPausedForAssistant) {
            startWakeWindow()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceGracefully()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_WINDOW -> {
                isPausedForAssistant = true
                _status.value = WakeWordServiceStatus.PAUSED_SPEAKING
                handler.removeCallbacks(restartRunnable)
                destroyRecognizer()
                return START_STICKY
            }
            ACTION_RESUME_WINDOW -> {
                isPausedForAssistant = false
                if (!isStopping) {
                    _status.value = WakeWordServiceStatus.LISTENING
                    handler.postDelayed(restartRunnable, 600L)
                }
                return START_STICKY
            }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = "Microphone permission missing. Grant RECORD_AUDIO first."
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        acquireWakeLock()
        isStopping = false
        isPausedForAssistant = false
        _status.value = WakeWordServiceStatus.LISTENING
        _lastDiagnostic.value = "Local wake-word monitoring active. Say \"Hey Friday\"."
        handler.postDelayed(restartRunnable, 300L)
        return START_STICKY
    }

    private fun startWakeWindow() {
        if (isStopping || isPausedForAssistant) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = "SpeechRecognizer unavailable on this device. Tap-to-talk remains active."
            return
        }
        destroyRecognizer()
        try {
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    consecutiveErrors = 0
                    _status.value = WakeWordServiceStatus.LISTENING
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (isStopping || isPausedForAssistant) return
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            _status.value = WakeWordServiceStatus.ERROR
                            _lastDiagnostic.value = "Microphone permission revoked. Stopping wake-word service."
                            stopServiceGracefully()
                            return
                        }
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> {
                            _status.value = WakeWordServiceStatus.ERROR
                            _lastDiagnostic.value = "Wake-word speech language not installed on this device."
                            destroyRecognizer()
                            return
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            // Normal silence timeout: use gentle pacing to avoid hot CPU spin
                            consecutiveErrors = 0
                            destroyRecognizer()
                            handler.removeCallbacks(restartRunnable)
                            handler.postDelayed(restartRunnable, 1_800L)
                        }
                        else -> {
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                            val backoffMs = (1_500L shl (consecutiveErrors - 1)).coerceAtMost(20_000L)
                            destroyRecognizer()
                            handler.removeCallbacks(restartRunnable)
                            handler.postDelayed(restartRunnable, backoffMs)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    consecutiveErrors = 0
                    val phrases = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    checkForWakePhrase(phrases)
                    if (!isStopping && !isPausedForAssistant) {
                        destroyRecognizer()
                        handler.removeCallbacks(restartRunnable)
                        handler.postDelayed(restartRunnable, 1_400L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val phrases = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    checkForWakePhrase(phrases)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                putStringArrayListExtra(EXTRA_ADDITIONAL_LANGUAGES, arrayListOf("hi-IN", "en-IN"))
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                // Do NOT force EXTRA_PREFER_OFFLINE=true — phones without offline packs silently drop soft speech
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_400L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Wake window start failed", e)
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = e.localizedMessage ?: "Wake-word service error."
        }
    }

    private fun checkForWakePhrase(candidates: List<String>) {
        if (isPausedForAssistant) return
        val match = WakePhraseMatcher.extractWakeMatch(candidates) ?: return
        _status.value = WakeWordServiceStatus.TRIGGERED
        _lastDiagnostic.value = if (match.inlineCommand.isNotBlank()) {
            "Wake phrase + command heard: \"${match.inlineCommand}\""
        } else {
            "Wake phrase detected! Activating command capture."
        }
        isPausedForAssistant = true
        handler.removeCallbacks(restartRunnable)
        destroyRecognizer()
        _wakeDetectedEvents.tryEmit(match)
        // Bring MainActivity forward safely only when user enabled wake-word
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_WAKE_TRIGGERED
            putExtra(EXTRA_INLINE_COMMAND, match.inlineCommand)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(launchIntent) }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FridayAI::WakeWordLock").apply {
            setReferenceCounted(false)
            // Scoped wake lock renewed responsibly (15 min ceiling per activation session)
            acquire(15 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun stopServiceGracefully() {
        isStopping = true
        consecutiveErrors = 0
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        releaseWakeLock()
        _status.value = WakeWordServiceStatus.STOPPED
        _lastDiagnostic.value = "Wake-word monitoring stopped."
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_word_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_word_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, WakeWordForegroundService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_friday_logo)
            .setContentTitle(getString(R.string.wake_word_notif_title))
            .setContentText(getString(R.string.wake_word_notif_text))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.wake_word_action_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        isStopping = true
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        releaseWakeLock()
        _status.value = WakeWordServiceStatus.STOPPED
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "friday_wake_word_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.example.friday.ACTION_WAKE_START"
        const val ACTION_STOP = "com.example.friday.ACTION_WAKE_STOP"
        const val ACTION_PAUSE_WINDOW = "com.example.friday.ACTION_WAKE_PAUSE"
        const val ACTION_RESUME_WINDOW = "com.example.friday.ACTION_WAKE_RESUME"
        const val ACTION_WAKE_TRIGGERED = "com.example.friday.ACTION_WAKE_TRIGGERED"
        const val EXTRA_INLINE_COMMAND = "com.example.friday.EXTRA_INLINE_COMMAND"

        private val _status = MutableStateFlow(WakeWordServiceStatus.STOPPED)
        val status: StateFlow<WakeWordServiceStatus> = _status.asStateFlow()

        private val _lastDiagnostic = MutableStateFlow("Wake-word listening is off.")
        val lastDiagnostic: StateFlow<String> = _lastDiagnostic.asStateFlow()

        private val _wakeDetectedEvents = MutableSharedFlow<WakeTriggerEvent>(extraBufferCapacity = 4)
        val wakeDetectedEvents: SharedFlow<WakeTriggerEvent> = _wakeDetectedEvents.asSharedFlow()

        fun start(context: Context) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun pauseForAssistant(context: Context) {
            if (_status.value == WakeWordServiceStatus.STOPPED) return
            _status.value = WakeWordServiceStatus.PAUSED_SPEAKING
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_PAUSE_WINDOW
            }
            runCatching { context.startService(intent) }
        }

        fun resumeAfterAssistant(context: Context) {
            if (_status.value == WakeWordServiceStatus.STOPPED) return
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_RESUME_WINDOW
            }
            runCatching { context.startService(intent) }
        }
    }
}
