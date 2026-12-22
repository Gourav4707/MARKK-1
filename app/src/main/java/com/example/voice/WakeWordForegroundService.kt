package com.example.voice

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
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
import android.speech.RecognitionService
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
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "WakeWordService"
private const val EXTRA_ADDITIONAL_LANGUAGES = "android.speech.extra.ADDITIONAL_LANGUAGES"
private const val RECOGNIZER_WATCHDOG_MS = 14_000L

enum class WakeWordServiceStatus(val label: String) {
    STOPPED("OFF"),
    LISTENING("ACTIVE LOCAL"),
    PAUSED_SPEAKING("ECHO SUPPRESSED"),
    TRIGGERED("WAKE DETECTED"),
    ERROR("UNAVAILABLE")
}

data class WakeTriggerEvent(
    val id: Long = nextTriggerId.incrementAndGet(),
    val inlineCommand: String = ""
) {
    companion object {
        private val nextTriggerId = AtomicLong(1L)
    }
}

object WakePhraseMatcher {
    // Ordered from more specific multi-word triggers down to single-word "friday"
    private val wakePatterns = listOf(
        // Hindi multi-word prefixes: "सुनो फ्राइडे", "सुन फ्राइडे", "अरे फ्राइडे", "हे फ्राइडे", "ओके फ्राइडे", "ओए फ्राइडे"
        Regex("(?:सुनो|सुन|अरे|हे|हाय|है|ओके|ओए)\\s*(?:फ्राइडे|फ्राईडे)[,\\s]*", RegexOption.IGNORE_CASE),
        // Hindi suffixes: "फ्राइडे सुनो", "फ्राइडे सुन", "फ्राइडे बताओ", "फ्राइडे जी", "फ्राइडे बोल"
        Regex("(?:फ्राइडे|फ्राईडे)\\s*(?:सुनो|सुन|बताओ|जी|बोल|बोलो)[,\\s]*", RegexOption.IGNORE_CASE),
        // Hindi standalone: "फ्राइडे"
        Regex("(?:फ्राइडे|फ्राईडे)[,\\s]*", RegexOption.IGNORE_CASE),

        // English/Hinglish suffixes: "friday sun", "friday suno", "friday listen", "friday batao", "friday bol", "friday ji"
        Regex("(?i)\\b(?:friday|fry\\s*day|frida|fried\\s*day|fridays)\\s+(?:sun|suno|listen|batao|bol|bolo|ji)\\b[,\\s]*"),
        // English/Hinglish prefixes: "hey friday", "hi friday", "ok friday", "suno friday", "sun friday", "oye friday", "arre friday", "ae friday"
        Regex("(?i)\\b(?:hey|hi|ok|okay|hello|he|a|are|arre|oye|ae|suno|sun)\\s+(?:friday|fry\\s*day|frida|fried\\s*day|fridays)\\b[,\\s]*"),
        // Standalone "friday", "frida", "fryday", "frieday", "fridays"
        Regex("(?i)\\b(?:friday|fry\\s*day|frida|fried\\s*day|fridays)\\b[,\\s]*")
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
 * Dedicated Microphone Foreground Service for always-on local wake-word monitoring.
 *
 * Reliability hardening:
 * - Resolves best OEM/Google RecognitionService component with automatic fallback to system-default
 *   and API 31+ on-device recognizer when network/cloud recognizer fails in background.
 * - Automatic fallback to device default locale if en-IN/hi-IN additional languages aren't supported.
 * - Session token + deferred binder cleanup so stale SpeechRecognizer callbacks never break new sessions.
 * - Watchdog timer prevents hung SpeechRecognizer instances during screen-off / OEM doze transitions.
 * - Direct in-process pause/resume via WeakReference avoids background startService restrictions.
 */
class WakeWordForegroundService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var isStopping = false
    @Volatile private var isPausedForAssistant = false
    private var isForegroundStarted = false
    private var consecutiveErrors = 0
    private var sessionToken = 0
    private var useSystemDefaultLocaleFallback = false
    private var forceDefaultRecognizerComponent = false
    private var pendingPartialWakeRunnable: Runnable? = null
    private var latestPartialWakeMatch: WakeTriggerEvent? = null

    private val restartRunnable = Runnable {
        if (!isStopping && !isPausedForAssistant) {
            startWakeWindow()
        }
    }

    private val watchdogRunnable = Runnable {
        if (!isStopping && !isPausedForAssistant && recognizer != null) {
            Log.w(TAG, "Wake window watchdog triggered — recycling recognizer cleanly")
            scheduleDeferredDestroy(recognizer)
            recognizer = null
            sessionToken++
            scheduleRestart(500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = WeakReference(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        activeInstance = WeakReference(this)
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceGracefully()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_WINDOW -> {
                pauseInternal()
                return START_STICKY
            }
            ACTION_RESUME_WINDOW -> {
                resumeInternal()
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

        if (!ensureForegroundStarted()) {
            return START_NOT_STICKY
        }

        renewWakeLock()
        isStopping = false
        isPausedForAssistant = false
        _status.value = WakeWordServiceStatus.LISTENING
        _lastDiagnostic.value = "Always-on wake listening active. Say \"Hey Friday\", \"Friday\", or \"Friday sun\"."

        // Only start a fresh window if not already actively running
        if (recognizer == null) {
            scheduleRestart(250L)
        }
        return START_STICKY
    }

    private fun ensureForegroundStarted(): Boolean {
        if (isForegroundStarted) return true
        return try {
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
            isForegroundStarted = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "Foreground service start blocked by OS", e)
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = "Background start paused by Android battery rules. Open FRIDAY once to reactivate."
            stopSelf()
            false
        }
    }

    internal fun pauseInternal() {
        isPausedForAssistant = true
        pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
        pendingPartialWakeRunnable = null
        latestPartialWakeMatch = null
        handler.removeCallbacks(restartRunnable)
        handler.removeCallbacks(watchdogRunnable)
        sessionToken++
        _status.value = WakeWordServiceStatus.PAUSED_SPEAKING
        val toDestroy = recognizer
        recognizer = null
        scheduleDeferredDestroy(toDestroy)
    }

    internal fun resumeInternal() {
        if (isStopping) return
        isPausedForAssistant = false
        _status.value = WakeWordServiceStatus.LISTENING
        _lastDiagnostic.value = "Always-on wake listening active. Say \"Hey Friday\", \"Friday\", or \"Friday sun\"."
        scheduleRestart(450L)
    }

    private fun scheduleRestart(delayMs: Long) {
        handler.removeCallbacks(restartRunnable)
        if (!isStopping && !isPausedForAssistant) {
            handler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun scheduleDeferredDestroy(toDestroy: SpeechRecognizer?) {
        if (toDestroy == null) return
        handler.post {
            runCatching {
                toDestroy.cancel()
                toDestroy.destroy()
            }
        }
    }

    private fun resolveBestRecognitionComponent(): ComponentName? {
        return runCatching {
            val pm = packageManager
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

    private fun createRecognizer(): SpeechRecognizer? {
        if (!forceDefaultRecognizerComponent) {
            val comp = resolveBestRecognitionComponent()
            if (comp != null) {
                runCatching {
                    return SpeechRecognizer.createSpeechRecognizer(this, comp)
                }.onFailure {
                    Log.w(TAG, "Preferred recognizer failed for $comp", it)
                }
            }
        }
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            runCatching {
                return SpeechRecognizer.createSpeechRecognizer(this)
            }.onFailure {
                Log.w(TAG, "Default SpeechRecognizer creation failed", it)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            runCatching {
                return SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            }.onFailure {
                Log.w(TAG, "OnDevice SpeechRecognizer creation failed", it)
            }
        }
        return null
    }

    private fun startWakeWindow() {
        if (isStopping || isPausedForAssistant) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = "Microphone permission missing. Grant RECORD_AUDIO first."
            stopServiceGracefully()
            return
        }

        val hasOnDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
        if (!SpeechRecognizer.isRecognitionAvailable(this) && !hasOnDevice) {
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = "SpeechRecognizer unavailable on this device."
            return
        }

        renewWakeLock()
        pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
        pendingPartialWakeRunnable = null
        latestPartialWakeMatch = null

        val previous = recognizer
        recognizer = null
        scheduleDeferredDestroy(previous)

        val myToken = ++sessionToken

        try {
            val sr = createRecognizer()
            if (sr == null) {
                _status.value = WakeWordServiceStatus.ERROR
                _lastDiagnostic.value = "Unable to bind Android SpeechRecognizer service."
                scheduleRestart(4_000L)
                return
            }
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (myToken != sessionToken || isStopping || isPausedForAssistant) return
                    consecutiveErrors = 0
                    _status.value = WakeWordServiceStatus.LISTENING
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    if (myToken != sessionToken || isStopping || isPausedForAssistant) return
                    handler.removeCallbacks(watchdogRunnable)

                    // If we caught a wake phrase in partials right before silence/timeout, commit it!
                    val pendingMatch = latestPartialWakeMatch
                    if (pendingMatch != null && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                        commitWakeTrigger(pendingMatch)
                        return
                    }

                    pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
                    pendingPartialWakeRunnable = null
                    latestPartialWakeMatch = null

                    val current = recognizer
                    recognizer = null
                    scheduleDeferredDestroy(current)

                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            _status.value = WakeWordServiceStatus.ERROR
                            _lastDiagnostic.value = "Microphone permission revoked. Stopping wake-word service."
                            stopServiceGracefully()
                            return
                        }
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, 13 -> {
                            // 13 = ERROR_LANGUAGE_UNAVAILABLE on Android 13+: fall back to device locale and retry
                            useSystemDefaultLocaleFallback = true
                            consecutiveErrors = 0
                            _lastDiagnostic.value = "Switched wake recognition to device default language."
                            scheduleRestart(400L)
                            return
                        }
                        SpeechRecognizer.ERROR_CLIENT -> {
                            forceDefaultRecognizerComponent = !forceDefaultRecognizerComponent
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                            val backoffMs = (900L * consecutiveErrors).coerceAtMost(6_000L)
                            _lastDiagnostic.value = "Speech binder reset (retrying in ${backoffMs / 1000}s)…"
                            scheduleRestart(backoffMs)
                            return
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                            scheduleRestart(1_200L)
                            return
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            // Normal silence window end — gentle pause before next listening cycle
                            consecutiveErrors = 0
                            _status.value = WakeWordServiceStatus.LISTENING
                            scheduleRestart(900L)
                            return
                        }
                        SpeechRecognizer.ERROR_AUDIO -> {
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                            val backoffMs = (1_400L * consecutiveErrors).coerceAtMost(8_000L)
                            _lastDiagnostic.value = "Microphone busy with another audio stream; retrying…"
                            scheduleRestart(backoffMs)
                            return
                        }
                        else -> {
                            consecutiveErrors = (consecutiveErrors + 1).coerceAtMost(5)
                            val backoffMs = (1_200L shl (consecutiveErrors - 1)).coerceAtMost(15_000L)
                            _lastDiagnostic.value = "Wake listener reconnecting (code $error)…"
                            scheduleRestart(backoffMs)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (myToken != sessionToken || isStopping || isPausedForAssistant) return
                    handler.removeCallbacks(watchdogRunnable)
                    consecutiveErrors = 0
                    val phrases = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val fullMatch = WakePhraseMatcher.extractWakeMatch(phrases) ?: latestPartialWakeMatch

                    pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
                    pendingPartialWakeRunnable = null
                    latestPartialWakeMatch = null

                    if (fullMatch != null) {
                        commitWakeTrigger(fullMatch)
                        return
                    }

                    val current = recognizer
                    recognizer = null
                    scheduleDeferredDestroy(current)
                    if (!isStopping && !isPausedForAssistant) {
                        scheduleRestart(600L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (myToken != sessionToken || isStopping || isPausedForAssistant) return
                    val phrases = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val match = WakePhraseMatcher.extractWakeMatch(phrases) ?: return
                    latestPartialWakeMatch = match

                    // Reset short buffer window so user can finish speaking an inline command ("friday sun open spotify")
                    pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
                    val delayMs = if (match.inlineCommand.isNotBlank()) 750L else 480L
                    val commitTask = Runnable {
                        if (myToken == sessionToken && !isPausedForAssistant && !isStopping) {
                            val finalMatch = latestPartialWakeMatch ?: match
                            latestPartialWakeMatch = null
                            commitWakeTrigger(finalMatch)
                        }
                    }
                    pendingPartialWakeRunnable = commitTask
                    handler.postDelayed(commitTask, delayMs)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                if (useSystemDefaultLocaleFallback) {
                    val sysTag = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, sysTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, sysTag)
                } else {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN")
                    putStringArrayListExtra(EXTRA_ADDITIONAL_LANGUAGES, arrayListOf("hi-IN", "en-IN"))
                }
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_100L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }

            sr.startListening(intent)
            _status.value = WakeWordServiceStatus.LISTENING
            handler.removeCallbacks(watchdogRunnable)
            handler.postDelayed(watchdogRunnable, RECOGNIZER_WATCHDOG_MS)
        } catch (e: Exception) {
            Log.e(TAG, "Wake window start failed", e)
            val current = recognizer
            recognizer = null
            scheduleDeferredDestroy(current)
            _status.value = WakeWordServiceStatus.ERROR
            _lastDiagnostic.value = e.localizedMessage ?: "Wake-word service error — retrying…"
            scheduleRestart(2_500L)
        }
    }

    private fun commitWakeTrigger(match: WakeTriggerEvent) {
        if (isPausedForAssistant || isStopping) return
        pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
        pendingPartialWakeRunnable = null
        latestPartialWakeMatch = null
        handler.removeCallbacks(restartRunnable)
        handler.removeCallbacks(watchdogRunnable)

        isPausedForAssistant = true
        sessionToken++
        _status.value = WakeWordServiceStatus.TRIGGERED
        _lastDiagnostic.value = if (match.inlineCommand.isNotBlank()) {
            "Wake phrase + command heard: \"${match.inlineCommand}\""
        } else {
            "Wake phrase detected! Activating command capture."
        }

        val toDestroy = recognizer
        recognizer = null
        scheduleDeferredDestroy(toDestroy)

        _wakeDetectedEvents.tryEmit(match)

        // Light up screen immediately from locked standby
        acquireScreenWakeLock()

        // Bring MainActivity forward with high priority & lockscreen bypass
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_WAKE_TRIGGERED
            putExtra(EXTRA_INLINE_COMMAND, match.inlineCommand)
            putExtra(EXTRA_TRIGGER_ID, match.id)
            putExtra(EXTRA_FROM_STANDBY_LOCK, true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }

        postWakeFullScreenNotification(launchIntent, match.inlineCommand)
        runCatching { startActivity(launchIntent) }
    }

    @Suppress("DEPRECATION")
    private fun acquireScreenWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            val screenLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "FridayAI::ScreenWakeUp"
            )
            screenLock.acquire(12_000L)
        }
    }

    private fun postWakeFullScreenNotification(launchIntent: Intent, inlineCommand: String) {
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            WAKE_FULLSCREEN_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_WAKE_POPUP_ID)
            .setSmallIcon(R.drawable.ic_friday_logo)
            .setContentTitle("FRIDAY AI Active")
            .setContentText(if (inlineCommand.isNotBlank()) "Command: \"$inlineCommand\"" else "FRIDAY is listening…")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setAutoCancel(true)
            .setTimeoutAfter(8000L)

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID_WAKE_POPUP, builder.build())
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.d(TAG, "onTaskRemoved called - ensuring wake word persistence")
        if (!isStopping) {
            val restartServiceIntent = Intent(applicationContext, WakeWordForegroundService::class.java).apply {
                action = ACTION_START
                setPackage(packageName)
            }
            val restartPendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    applicationContext,
                    101,
                    restartServiceIntent,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getService(
                    applicationContext,
                    101,
                    restartServiceIntent,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
            }
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            alarmManager?.set(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + 800L,
                restartPendingIntent
            )
        }
    }

    private fun renewWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            val existing = wakeLock
            if (existing == null || !existing.isHeld) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FridayAI::WakeWordLock").apply {
                    setReferenceCounted(false)
                    acquire(15 * 60 * 1000L)
                }
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopServiceGracefully() {
        isStopping = true
        isForegroundStarted = false
        consecutiveErrors = 0
        sessionToken++
        pendingPartialWakeRunnable?.let { handler.removeCallbacks(it) }
        pendingPartialWakeRunnable = null
        latestPartialWakeMatch = null
        handler.removeCallbacksAndMessages(null)
        val toDestroy = recognizer
        recognizer = null
        runCatching {
            toDestroy?.cancel()
            toDestroy?.destroy()
        }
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
            val popupChannel = NotificationChannel(
                CHANNEL_WAKE_POPUP_ID,
                "FRIDAY Wake Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Awakens FRIDAY HUD overlay when wake word is called"
                setShowBadge(true)
                enableVibration(true)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
            nm?.createNotificationChannel(popupChannel)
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
        isForegroundStarted = false
        sessionToken++
        handler.removeCallbacksAndMessages(null)
        val toDestroy = recognizer
        recognizer = null
        runCatching {
            toDestroy?.cancel()
            toDestroy?.destroy()
        }
        releaseWakeLock()
        _status.value = WakeWordServiceStatus.STOPPED
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "friday_wake_word_channel"
        const val CHANNEL_WAKE_POPUP_ID = "friday_wake_popup_channel"
        const val NOTIFICATION_ID = 4201
        const val NOTIFICATION_ID_WAKE_POPUP = 4203
        const val WAKE_FULLSCREEN_REQUEST_CODE = 4204
        const val ACTION_START = "com.example.friday.ACTION_WAKE_START"
        const val ACTION_STOP = "com.example.friday.ACTION_WAKE_STOP"
        const val ACTION_PAUSE_WINDOW = "com.example.friday.ACTION_WAKE_PAUSE"
        const val ACTION_RESUME_WINDOW = "com.example.friday.ACTION_WAKE_RESUME"
        const val ACTION_WAKE_TRIGGERED = "com.example.friday.ACTION_WAKE_TRIGGERED"
        const val EXTRA_INLINE_COMMAND = "com.example.friday.EXTRA_INLINE_COMMAND"
        const val EXTRA_TRIGGER_ID = "com.example.friday.EXTRA_TRIGGER_ID"
        const val EXTRA_FROM_STANDBY_LOCK = "com.example.friday.EXTRA_FROM_STANDBY_LOCK"

        @Volatile
        private var activeInstance: WeakReference<WakeWordForegroundService>? = null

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
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { e ->
                Log.e(TAG, "Failed to start WakeWordForegroundService", e)
                _status.value = WakeWordServiceStatus.ERROR
                _lastDiagnostic.value = "Couldn't start background listener: ${e.localizedMessage ?: "OS restricted"}"
            }
        }

        fun stop(context: Context) {
            val inst = activeInstance?.get()
            if (inst != null) {
                Handler(Looper.getMainLooper()).post { inst.stopServiceGracefully() }
                return
            }
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun pauseForAssistant(context: Context) {
            if (_status.value == WakeWordServiceStatus.STOPPED) return
            val inst = activeInstance?.get()
            if (inst != null) {
                Handler(Looper.getMainLooper()).post { inst.pauseInternal() }
                return
            }
            _status.value = WakeWordServiceStatus.PAUSED_SPEAKING
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_PAUSE_WINDOW
            }
            runCatching { context.startService(intent) }
        }

        fun resumeAfterAssistant(context: Context) {
            if (_status.value == WakeWordServiceStatus.STOPPED || _status.value == WakeWordServiceStatus.ERROR) return
            val inst = activeInstance?.get()
            if (inst != null) {
                Handler(Looper.getMainLooper()).post { inst.resumeInternal() }
                return
            }
            val intent = Intent(context, WakeWordForegroundService::class.java).apply {
                action = ACTION_RESUME_WINDOW
            }
            runCatching { context.startService(intent) }
        }
    }
}
