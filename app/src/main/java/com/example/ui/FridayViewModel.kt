package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FridayApplication
import com.example.ai.LiveContextSnapshot
import com.example.ai.LocalIntentClassifier
import com.example.data.db.ActionPermissionEntity
import com.example.data.db.AppPermissionEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.PermissionAuditEntity
import com.example.data.db.ReminderTaskEntity
import com.example.data.db.TaskHistoryEntity
import com.example.data.preferences.FridaySettings
import com.example.domain.model.ActionEvaluationResult
import com.example.domain.model.ActionExecutionResult
import com.example.domain.model.AiModelOption
import com.example.domain.model.AppThemeMode
import com.example.domain.model.AssistantOrbState
import com.example.domain.model.DeviceExecutionState
import com.example.domain.model.ControlMatrixPreset
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.FridayAutomationCatalog
import com.example.domain.model.InstalledAppInfo
import com.example.domain.model.IntelligenceDepth
import com.example.domain.model.MemoryCategory
import com.example.domain.model.PendingActionRequest
import com.example.domain.model.RiskLevel
import com.example.domain.model.SpeakingPersona
import com.example.domain.model.VoiceLanguage
import com.example.security.PermissionEvaluator
import com.example.voice.AudioDiagnostics
import com.example.voice.AudioRoutingMode
import com.example.voice.WakeWordForegroundService
import com.example.voice.WakeWordServiceStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "FridayViewModel"

sealed interface VisionUiState {
    data object Idle : VisionUiState
    data object Analyzing : VisionUiState
    data class Streaming(val text: String) : VisionUiState
    data class Success(val text: String, val modelUsed: String) : VisionUiState
    data class Error(val message: String) : VisionUiState
}

class FridayViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as FridayApplication
    private val container = app.container
    private val repository = container.repository
    private val prefs = container.preferences
    private val evaluator = container.permissionEvaluator
    private val actionEngine = container.actionEngine
    private val aiEngine = container.hybridAiEngine
    private val voiceEngine = container.voiceEngine

    val settings: StateFlow<FridaySettings> = prefs.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        FridaySettings()
    )

    val appPermissions: StateFlow<List<AppPermissionEntity>> = repository.appPermissions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val allActionPermissions: StateFlow<List<ActionPermissionEntity>> = repository.allActionPermissions.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val auditLog: StateFlow<List<PermissionAuditEntity>> = repository.auditLog.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val memories: StateFlow<List<MemoryEntity>> = repository.memories.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val messages: StateFlow<List<ChatMessageEntity>> = repository.messages.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val taskHistory: StateFlow<List<TaskHistoryEntity>> = repository.taskHistory.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val reminderTasks: StateFlow<List<ReminderTaskEntity>> = repository.reminderTasks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val voiceAmplitude: StateFlow<Float> = voiceEngine.amplitude
    val availableVoices: StateFlow<List<String>> = voiceEngine.availableVoices
    val audioRoutingMode: StateFlow<AudioRoutingMode> = voiceEngine.routingMode
    val audioDiagnostics: StateFlow<AudioDiagnostics> = voiceEngine.diagnostics
    val wakeWordStatus: StateFlow<WakeWordServiceStatus> = WakeWordForegroundService.status
    val wakeWordDiagnostic: StateFlow<String> = WakeWordForegroundService.lastDiagnostic

    private val _orbState = MutableStateFlow(AssistantOrbState.IDLE)
    val orbState: StateFlow<AssistantOrbState> = _orbState.asStateFlow()

    private val _statusSubtitle = MutableStateFlow("Ready for your command.")
    val statusSubtitle: StateFlow<String> = _statusSubtitle.asStateFlow()

    private val _streamingDraft = MutableStateFlow("")
    val streamingDraft: StateFlow<String> = _streamingDraft.asStateFlow()

    private val _isOnline = MutableStateFlow(aiEngine.isNetworkAvailable())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingActionRequest?>(null)
    val pendingConfirmation: StateFlow<PendingActionRequest?> = _pendingConfirmation.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _visionState = MutableStateFlow<VisionUiState>(VisionUiState.Idle)
    val visionState: StateFlow<VisionUiState> = _visionState.asStateFlow()

    private val _voiceFallbackEvents = MutableSharedFlow<VoiceLanguage>(extraBufferCapacity = 2)
    val voiceFallbackEvents: SharedFlow<VoiceLanguage> = _voiceFallbackEvents.asSharedFlow()

    private val _micTestResult = MutableStateFlow<String?>(null)
    val micTestResult: StateFlow<String?> = _micTestResult.asStateFlow()

    private val _isAvatarHudOverlayVisible = MutableStateFlow(false)
    val isAvatarHudOverlayVisible: StateFlow<Boolean> = _isAvatarHudOverlayVisible.asStateFlow()

    @Volatile
    private var lastHandledWakeTriggerId: Long = -1L

    fun showAvatarHudOverlay(visible: Boolean) {
        _isAvatarHudOverlayVisible.value = visible
    }

    fun dismissAvatarHudOverlay() {
        _isAvatarHudOverlayVisible.value = false
        stopVoiceOrSpeech()
    }

    fun resumeWakeWordIfEnabled() {
        if (!settings.value.wakeWordEnabled || awaitingFollowUp || voiceEngine.isListening.value || voiceEngine.isSpeaking.value) {
            return
        }
        val status = WakeWordForegroundService.status.value
        if ((status == WakeWordServiceStatus.STOPPED || status == WakeWordServiceStatus.ERROR) &&
            androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            WakeWordForegroundService.start(app)
        } else {
            WakeWordForegroundService.resumeAfterAssistant(app)
        }
    }

    fun handleWakeTrigger(triggerId: Long, inlineCommand: String) {
        if (triggerId > 0L && triggerId == lastHandledWakeTriggerId) {
            return
        }
        if (triggerId > 0L) {
            lastHandledWakeTriggerId = triggerId
        }
        _isAvatarHudOverlayVisible.value = true
        val cmd = inlineCommand.trim()
        if (cmd.isNotBlank()) {
            _statusSubtitle.value = "Heard: \"$cmd\""
            submitCommand(cmd, fromVoice = true)
        } else {
            _statusSubtitle.value = "Friday detected — listening…"
            startVoiceCapture()
        }
    }

    @Volatile
    private var lastTurnFromVoice: Boolean = false

    @Volatile
    private var userStoppedManually: Boolean = false

    @Volatile
    private var awaitingFollowUp: Boolean = false

    @Volatile
    private var consecutiveListenFailures: Int = 0

    private var followUpJob: Job? = null
    private var voiceStartJob: Job? = null

    init {
        viewModelScope.launch {
            voiceEngine.isSpeaking.collect { speaking ->
                if (speaking) {
                    _orbState.value = AssistantOrbState.SPEAKING
                    WakeWordForegroundService.pauseForAssistant(app)
                } else {
                    if (_orbState.value == AssistantOrbState.SPEAKING) {
                        _orbState.value = if (aiEngine.isNetworkAvailable()) AssistantOrbState.IDLE else AssistantOrbState.OFFLINE
                    }
                    resumeWakeWordIfEnabled()
                }
            }
        }
        viewModelScope.launch {
            voiceEngine.isListening.collect { listening ->
                if (listening) {
                    _orbState.value = AssistantOrbState.LISTENING
                    _statusSubtitle.value = "Listening in ${settings.value.voiceLanguage.label}…"
                    WakeWordForegroundService.pauseForAssistant(app)
                } else if (_orbState.value == AssistantOrbState.LISTENING) {
                    _orbState.value = AssistantOrbState.PROCESSING
                }
            }
        }
        viewModelScope.launch {
            WakeWordForegroundService.wakeDetectedEvents.collect { trigger ->
                handleWakeTrigger(trigger.id, trigger.inlineCommand)
            }
        }
    }

    fun currentDeviceLocked(): Boolean =
        PermissionEvaluator.isKeyguardLocked(app) || settings.value.simulateLockedModeForTesting

    fun currentExecutionState(): DeviceExecutionState {
        val locked = currentDeviceLocked()
        return when {
            !locked -> DeviceExecutionState.UNLOCKED
            settings.value.lockedSafeModeEnabled -> DeviceExecutionState.LOCKED_SAFE
            else -> DeviceExecutionState.SECURE_REQUIRED
        }
    }

    fun refreshNetworkState() {
        val online = aiEngine.isNetworkAvailable()
        _isOnline.value = online
        if (!online && _orbState.value == AssistantOrbState.IDLE) {
            _orbState.value = AssistantOrbState.OFFLINE
        } else if (online && _orbState.value == AssistantOrbState.OFFLINE) {
            _orbState.value = AssistantOrbState.IDLE
        }
    }

    fun isAppInstalled(packageName: String): Boolean = actionEngine.isAppInstalled(packageName)

    fun clearToast() {
        _toastMessage.value = null
    }

    fun postToast(msg: String) {
        _toastMessage.value = msg
    }

    fun refreshAudioRouting() = voiceEngine.refreshAudioRouting()

    fun requestSystemVoicePrompt() {
        followUpJob?.cancel()
        voiceStartJob?.cancel()
        awaitingFollowUp = false
        userStoppedManually = false
        voiceEngine.cancelListening()
        voiceEngine.stopSpeaking(invokeCallback = false)
        if (WakeWordForegroundService.status.value == WakeWordServiceStatus.LISTENING) {
            WakeWordForegroundService.pauseForAssistant(app)
        }
        _statusSubtitle.value = "Opening Android HD voice prompt…"
        _voiceFallbackEvents.tryEmit(settings.value.voiceLanguage)
    }

    fun runMicSignalTest() {
        viewModelScope.launch {
            _micTestResult.value = "Testing microphone for 2.4 seconds — speak normally…"
            val wasWake = WakeWordForegroundService.status.value == WakeWordServiceStatus.LISTENING
            if (wasWake) {
                WakeWordForegroundService.pauseForAssistant(app)
                delay(150L)
            }
            val result = voiceEngine.runMicSignalTest()
            _micTestResult.value = result
            if (wasWake && settings.value.wakeWordEnabled) {
                WakeWordForegroundService.resumeAfterAssistant(app)
            }
        }
    }

    fun startVoiceCapture(isFollowUp: Boolean = false) {
        followUpJob?.cancel()
        voiceStartJob?.cancel()
        awaitingFollowUp = false
        userStoppedManually = false

        val wakeWasActive = WakeWordForegroundService.status.value == WakeWordServiceStatus.LISTENING ||
            WakeWordForegroundService.status.value == WakeWordServiceStatus.TRIGGERED
        if (wakeWasActive) {
            WakeWordForegroundService.pauseForAssistant(app)
        }

        voiceStartJob = viewModelScope.launch {
            // Allow Android RecognitionService binder & audio focus to release wake mic cleanly
            if (wakeWasActive) {
                delay(280L)
            }
            if (userStoppedManually) return@launch
            voiceEngine.startListening(
                language = settings.value.voiceLanguage,
                onFinalResult = { spoken ->
                    consecutiveListenFailures = 0
                    submitCommand(spoken, fromVoice = true)
                },
                onError = { err, code ->
                    // On hands-free follow-up silence/no-match, exit loop calmly back to standby
                    if (isFollowUp && (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                        lastTurnFromVoice = false
                        awaitingFollowUp = false
                        _orbState.value = if (aiEngine.isNetworkAvailable()) AssistantOrbState.IDLE else AssistantOrbState.OFFLINE
                        _statusSubtitle.value = "Standing by — tap or say Friday."
                        resumeWakeWordIfEnabled()
                        return@startListening
                    }
                    consecutiveListenFailures++
                    val hardFailure = code == -1 ||
                        code == SpeechRecognizer.ERROR_SERVER ||
                        code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        code == SpeechRecognizer.ERROR_CLIENT ||
                        code == SpeechRecognizer.ERROR_NETWORK ||
                        code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        code == SpeechRecognizer.ERROR_AUDIO
                    if (!isFollowUp && (hardFailure || consecutiveListenFailures >= 2)) {
                        consecutiveListenFailures = 0
                        _voiceFallbackEvents.tryEmit(settings.value.voiceLanguage)
                    } else {
                        resumeWakeWordIfEnabled()
                    }
                    lastTurnFromVoice = false
                    awaitingFollowUp = false
                    _orbState.value = AssistantOrbState.ERROR
                    _statusSubtitle.value = err
                    _toastMessage.value = err
                }
            )
        }
    }

    fun stopVoiceOrSpeech() {
        followUpJob?.cancel()
        voiceStartJob?.cancel()
        awaitingFollowUp = false
        userStoppedManually = true
        lastTurnFromVoice = false
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking(invokeCallback = false)
        _orbState.value = if (aiEngine.isNetworkAvailable()) AssistantOrbState.IDLE else AssistantOrbState.OFFLINE
        _statusSubtitle.value = "Standby."
        resumeWakeWordIfEnabled()
    }

    fun speakText(text: String, onDone: (() -> Unit)? = null) {
        val s = settings.value
        voiceEngine.speak(text, s.voiceLanguage, s.ttsSpeechRate, s.ttsPitch, s.selectedVoiceName, onDone = onDone)
    }

    fun submitCommand(rawInput: String, fromVoice: Boolean = false) {
        val input = rawInput.trim()
        if (input.isBlank()) return
        followUpJob?.cancel()
        lastTurnFromVoice = fromVoice
        userStoppedManually = false
        refreshNetworkState()

        viewModelScope.launch {
            val s = settings.value
            val locked = currentDeviceLocked()
            // Fetch prior history BEFORE inserting current turn so Gemini never sees duplicated trailing user messages
            val priorHistory = repository.getRecentMessages(if (fromVoice) 10 else 16)
            repository.addMessage(
                ChatMessageEntity(
                    role = "user",
                    text = input,
                    languageTag = s.voiceLanguage.code
                )
            )
            _orbState.value = AssistantOrbState.PROCESSING
            _statusSubtitle.value = if (fromVoice) "Thinking…" else "Analyzing intent…"
            _streamingDraft.value = ""

            // 1. Check Local Intent Classifier first for instant device actions & offline fallback
            val currentApps = appPermissions.value
            val localIntent = LocalIntentClassifier.classify(input, currentApps)
            val isExplicitAppAction = localIntent?.packageName != null
            if (localIntent != null && (isExplicitAppAction || s.preferLocalForSimple || !aiEngine.isNetworkAvailable() || s.localOnlyPrivacyMode)) {
                if (localIntent.actionId == "save_memory" && !localIntent.memoryValue.isNullOrBlank()) {
                    repository.saveMemory(
                        MemoryEntity(
                            category = MemoryCategory.FACTS.label,
                            title = localIntent.memoryKey ?: "User Fact",
                            content = localIntent.memoryValue,
                            approvedByUser = true
                        )
                    )
                    val reply = localIntent.directReply ?: "Saved to memory."
                    finalizeReply(reply, "local-intent-engine", isOffline = true, shouldSpeak = fromVoice || s.autoSpeakReplies)
                    return@launch
                }
                if (localIntent.actionId == "save_reminder" && !localIntent.noteOrReminderText.isNullOrBlank()) {
                    repository.saveReminderTask(
                        ReminderTaskEntity(
                            title = localIntent.noteOrReminderText,
                            kind = "REMINDER"
                        )
                    )
                    val reply = localIntent.directReply ?: "Added to your reminders."
                    finalizeReply(reply, "local-intent-engine", isOffline = true, shouldSpeak = fromVoice || s.autoSpeakReplies)
                    return@launch
                }
                if (localIntent.actionId == "local_greeting" && localIntent.directReply != null) {
                    finalizeReply(localIntent.directReply, "local-intent-engine", isOffline = !aiEngine.isNetworkAvailable(), shouldSpeak = fromVoice || s.autoSpeakReplies)
                    return@launch
                }
                if (localIntent.packageName != null) {
                    handleAuthorizedAction(
                        commandText = input,
                        packageName = localIntent.packageName,
                        actionId = localIntent.actionId,
                        query = localIntent.query,
                        durationSeconds = localIntent.durationSeconds,
                        alarmHour = localIntent.alarmHour,
                        alarmMinute = localIntent.alarmMinute,
                        levelPercent = localIntent.levelPercent,
                        isDeviceLocked = locked,
                        shouldSpeak = fromVoice || s.autoSpeakReplies
                    )
                    return@launch
                }
            }

            // 2. Local-only Privacy mode or Offline fallback
            if (s.localOnlyPrivacyMode || s.selectedModel == AiModelOption.LOCAL_ONLY) {
                val msg = "I'm in Local-Only privacy mode right now. I can still handle Spotify, YouTube, Maps, timers, alarms, and your reminders locally — just switch back to Hybrid Auto in AI Model Settings if you want full conversation."
                finalizeReply(msg, "local-offline-mode", isOffline = true, shouldSpeak = fromVoice || s.autoSpeakReplies)
                return@launch
            }

            if (!aiEngine.isNetworkAvailable()) {
                val msg = "Looks like we're offline at the moment. I can still take care of your music, timers, alarms, flashlight, and saved memories locally though."
                finalizeReply(msg, "offline-fallback", isOffline = true, shouldSpeak = fromVoice || s.autoSpeakReplies)
                return@launch
            }

            // 3. Cloud Gemini Reasoning via Firebase AI Logic (situational context + streaming sentence TTS)
            val shouldSpeakReply = fromVoice || s.autoSpeakReplies
            var spokenConsumedIndex = 0
            var startedStreamingSpeech = false
            try {
                val approvedMemories = repository.getApprovedContextMemories()
                val enabledAppNames = currentApps.filter { it.enabled }.map { it.displayName }
                val battery = actionEngine.readBatteryTelemetry()
                val snapshot = LiveContextSnapshot(
                    batteryPercent = battery?.first,
                    isCharging = battery?.second ?: false,
                    isDeviceLocked = locked,
                    openTasks = reminderTasks.value.filter { !it.completed },
                    recentActions = taskHistory.value.take(4),
                    persona = s.speakingPersona,
                    intelligenceDepth = s.intelligenceDepth
                )
                val outcome = aiEngine.streamChatReply(
                    prompt = input,
                    history = priorHistory,
                    memories = approvedMemories,
                    language = s.voiceLanguage,
                    modelOption = s.selectedModel,
                    authorizedAppNames = enabledAppNames,
                    fastVoiceMode = fromVoice,
                    contextSnapshot = snapshot,
                    onChunk = { accumulated ->
                        _streamingDraft.value = accumulated
                        _statusSubtitle.value = if (startedStreamingSpeech) "Speaking…" else "Answering…"
                        if (shouldSpeakReply && !userStoppedManually) {
                            val split = com.example.voice.StreamingSentenceSplitter.extractReadySentences(
                                accumulated,
                                spokenConsumedIndex
                            )
                            if (split.readySentences.isNotEmpty()) {
                                spokenConsumedIndex = split.nextConsumedIndex
                                split.readySentences.forEach { sentence ->
                                    voiceEngine.speak(
                                        text = sentence,
                                        language = s.voiceLanguage,
                                        speechRate = s.ttsSpeechRate,
                                        pitch = s.ttsPitch,
                                        preferredVoiceName = s.selectedVoiceName,
                                        queueAdd = startedStreamingSpeech
                                    )
                                    startedStreamingSpeech = true
                                }
                            }
                        }
                    }
                )
                _streamingDraft.value = ""
                prefs.recordTokenUsage(outcome.estimatedTokens)

                val shouldFollowUp = shouldSpeakReply && s.autoListenFollowUp && lastTurnFromVoice && !userStoppedManually
                val followUpCallback: (() -> Unit)? = if (shouldFollowUp) {
                    {
                        if (!userStoppedManually && settings.value.autoListenFollowUp) {
                            followUpJob?.cancel()
                            followUpJob = viewModelScope.launch {
                                _statusSubtitle.value = "Listening for follow-up…"
                                delay(250L)
                                if (!userStoppedManually && !voiceEngine.isSpeaking.value) {
                                    startVoiceCapture(isFollowUp = true)
                                } else {
                                    awaitingFollowUp = false
                                }
                            }
                        } else {
                            awaitingFollowUp = false
                        }
                    }
                } else null

                if (startedStreamingSpeech) {
                    val trailing = com.example.voice.StreamingSentenceSplitter.extractTrailing(
                        outcome.fullText,
                        spokenConsumedIndex
                    )
                    awaitingFollowUp = shouldFollowUp
                    if (trailing.isNotBlank() && !userStoppedManually) {
                        voiceEngine.speak(
                            text = trailing,
                            language = s.voiceLanguage,
                            speechRate = s.ttsSpeechRate,
                            pitch = s.ttsPitch,
                            preferredVoiceName = s.selectedVoiceName,
                            queueAdd = true,
                            onDone = followUpCallback
                        )
                    } else {
                        voiceEngine.attachOnSpeechQueueDone(followUpCallback)
                    }
                    finalizeReply(
                        text = outcome.fullText,
                        modelUsed = outcome.modelUsed,
                        isOffline = false,
                        shouldSpeak = false,
                        alreadyStreamingSpeech = true
                    )
                } else {
                    finalizeReply(
                        text = outcome.fullText,
                        modelUsed = outcome.modelUsed,
                        isOffline = false,
                        shouldSpeak = shouldSpeakReply
                    )
                }

                // 4. Silent background personal memory distillation (never delays voice/UI)
                if (s.autoLearnMemories && !s.localOnlyPrivacyMode) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val candidate = aiEngine.extractPersonalMemory(
                            userMessage = input,
                            assistantReply = outcome.fullText,
                            existingMemories = approvedMemories
                        )
                        if (candidate != null && candidate.shouldSave) {
                            repository.saveMemory(
                                MemoryEntity(
                                    category = candidate.category,
                                    title = candidate.title,
                                    content = candidate.content,
                                    approvedByUser = true
                                )
                            )
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                _streamingDraft.value = ""
                Log.e(TAG, "Gemini timed out", e)
                val err = "Gemini request timed out after fallback. Please try again."
                repository.addMessage(ChatMessageEntity(role = "model", text = err, isError = true, modelUsed = "timeout"))
                _orbState.value = AssistantOrbState.ERROR
                _statusSubtitle.value = err
                resumeWakeWordIfEnabled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _streamingDraft.value = ""
                Log.e(TAG, "Gemini error", e)
                val err = e.localizedMessage ?: "Gemini AI encountered an error."
                repository.addMessage(ChatMessageEntity(role = "model", text = err, isError = true, modelUsed = "error"))
                _orbState.value = AssistantOrbState.ERROR
                _statusSubtitle.value = err
                resumeWakeWordIfEnabled()
            }
        }
    }

    fun executeQuickAction(
        packageName: String,
        actionId: String,
        query: String = "",
        durationSeconds: Int? = null,
        alarmHour: Int? = null,
        alarmMinute: Int? = null,
        levelPercent: Int? = null,
        label: String
    ) {
        lastTurnFromVoice = false
        viewModelScope.launch {
            handleAuthorizedAction(
                commandText = label,
                packageName = packageName,
                actionId = actionId,
                query = query,
                durationSeconds = durationSeconds,
                alarmHour = alarmHour,
                alarmMinute = alarmMinute,
                levelPercent = levelPercent,
                isDeviceLocked = currentDeviceLocked(),
                shouldSpeak = settings.value.autoSpeakReplies
            )
        }
    }

    private suspend fun handleAuthorizedAction(
        commandText: String,
        packageName: String,
        actionId: String,
        query: String,
        durationSeconds: Int?,
        alarmHour: Int?,
        alarmMinute: Int?,
        levelPercent: Int?,
        isDeviceLocked: Boolean,
        shouldSpeak: Boolean
    ) {
        val s = settings.value
        val appName = appPermissions.value.firstOrNull { it.packageName == packageName }?.displayName
            ?: FridayActionCatalog.displayNameByPackage[packageName]
            ?: packageName
        _orbState.value = AssistantOrbState.EXECUTING
        _statusSubtitle.value = "Checking permissions for $appName…"

        when (val evaluation = evaluator.evaluate(
            packageName = packageName,
            actionId = actionId,
            isDeviceLocked = isDeviceLocked,
            lockedSafeModeEnabled = s.lockedSafeModeEnabled,
            requireConfirmForMedium = s.requireConfirmForMedium
        )) {
            is ActionEvaluationResult.Denied -> {
                repository.recordTask(
                    TaskHistoryEntity(
                        commandText = commandText,
                        targetPackage = packageName,
                        actionId = actionId,
                        riskLevel = evaluation.riskLevel.name,
                        outcome = "DENIED",
                        reason = evaluation.reason,
                        deviceLocked = isDeviceLocked
                    )
                )
                finalizeReply(evaluation.reason, "permission-engine", isOffline = true, shouldSpeak = shouldSpeak, isError = true)
            }
            is ActionEvaluationResult.RequiresUnlock -> {
                repository.recordTask(
                    TaskHistoryEntity(
                        commandText = commandText,
                        targetPackage = packageName,
                        actionId = actionId,
                        riskLevel = RiskLevel.MEDIUM.name,
                        outcome = "LOCKED",
                        reason = evaluation.reason,
                        deviceLocked = true
                    )
                )
                finalizeReply(evaluation.reason, "locked-policy", isOffline = true, shouldSpeak = shouldSpeak)
            }
            is ActionEvaluationResult.RequiresConfirmation -> {
                _pendingConfirmation.value = PendingActionRequest(
                    packageName = packageName,
                    appDisplayName = appName,
                    actionId = actionId,
                    actionDisplayName = actionId.replace('_', ' ').replaceFirstChar { it.uppercase() },
                    query = query,
                    riskLevel = evaluation.riskLevel,
                    spokenPrompt = evaluation.reason
                )
                _orbState.value = AssistantOrbState.IDLE
                _statusSubtitle.value = "Awaiting your confirmation."
                if (shouldSpeak) speakText(evaluation.reason)
            }
            ActionEvaluationResult.Allowed -> {
                runActionDirectly(commandText, packageName, actionId, query, durationSeconds, alarmHour, alarmMinute, levelPercent, isDeviceLocked, shouldSpeak)
            }
        }
    }

    fun approvePendingAction() {
        val req = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            runActionDirectly(
                commandText = "${req.actionDisplayName} ${req.query}".trim(),
                packageName = req.packageName,
                actionId = req.actionId,
                query = req.query,
                durationSeconds = null,
                alarmHour = null,
                alarmMinute = null,
                levelPercent = null,
                isDeviceLocked = currentDeviceLocked(),
                shouldSpeak = settings.value.autoSpeakReplies
            )
        }
    }

    fun cancelPendingAction() {
        val req = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            repository.recordTask(
                TaskHistoryEntity(
                    commandText = req.actionDisplayName,
                    targetPackage = req.packageName,
                    actionId = req.actionId,
                    riskLevel = req.riskLevel.name,
                    outcome = "CANCELLED",
                    reason = "Cancelled by user.",
                    deviceLocked = currentDeviceLocked()
                )
            )
            _statusSubtitle.value = "Action cancelled."
            _toastMessage.value = "Action cancelled."
        }
    }

    private suspend fun runActionDirectly(
        commandText: String,
        packageName: String,
        actionId: String,
        query: String,
        durationSeconds: Int?,
        alarmHour: Int?,
        alarmMinute: Int?,
        levelPercent: Int?,
        isDeviceLocked: Boolean,
        shouldSpeak: Boolean
    ) {
        val result = actionEngine.execute(
            packageName = packageName,
            actionId = actionId,
            query = query,
            durationSeconds = durationSeconds,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            levelPercent = levelPercent,
            isDeviceLocked = isDeviceLocked
        )
        when (result) {
            is ActionExecutionResult.Success -> {
                repository.recordTask(
                    TaskHistoryEntity(
                        commandText = commandText,
                        targetPackage = packageName,
                        actionId = actionId,
                        riskLevel = RiskLevel.LOW.name,
                        outcome = "SUCCESS",
                        reason = result.message,
                        deviceLocked = isDeviceLocked
                    )
                )
                finalizeReply(
                    text = result.spokenReply.ifBlank { result.message },
                    modelUsed = "android-action-engine",
                    isOffline = true,
                    shouldSpeak = shouldSpeak
                )
                _toastMessage.value = result.message
            }
            is ActionExecutionResult.NeedsUnlock -> {
                repository.recordTask(
                    TaskHistoryEntity(
                        commandText = commandText,
                        targetPackage = packageName,
                        actionId = actionId,
                        riskLevel = RiskLevel.MEDIUM.name,
                        outcome = "LOCKED",
                        reason = result.message,
                        deviceLocked = true
                    )
                )
                finalizeReply(result.message, "locked-policy", isOffline = true, shouldSpeak = shouldSpeak)
            }
            is ActionExecutionResult.Failed -> {
                repository.recordTask(
                    TaskHistoryEntity(
                        commandText = commandText,
                        targetPackage = packageName,
                        actionId = actionId,
                        riskLevel = RiskLevel.MEDIUM.name,
                        outcome = "FAILED",
                        reason = result.reason,
                        deviceLocked = isDeviceLocked
                    )
                )
                finalizeReply(
                    text = result.spokenReply.ifBlank { result.reason },
                    modelUsed = "android-action-engine",
                    isOffline = true,
                    shouldSpeak = shouldSpeak,
                    isError = true
                )
            }
            is ActionExecutionResult.NeedsConfirmation -> {
                _pendingConfirmation.value = result.request
            }
        }
    }

    private suspend fun finalizeReply(
        text: String,
        modelUsed: String,
        isOffline: Boolean,
        shouldSpeak: Boolean,
        isError: Boolean = false,
        alreadyStreamingSpeech: Boolean = false
    ) {
        repository.addMessage(
            ChatMessageEntity(
                role = "model",
                text = text,
                languageTag = settings.value.voiceLanguage.code,
                modelUsed = modelUsed,
                isOffline = isOffline,
                isError = isError
            )
        )
        _statusSubtitle.value = text.take(120)
        _orbState.value = when {
            isError -> AssistantOrbState.ERROR
            isOffline && !aiEngine.isNetworkAvailable() -> AssistantOrbState.OFFLINE
            else -> AssistantOrbState.IDLE
        }
        if (alreadyStreamingSpeech) {
            return
        }
        if (shouldSpeak && !isError) {
            val shouldFollowUp = settings.value.autoListenFollowUp && lastTurnFromVoice && !userStoppedManually
            awaitingFollowUp = shouldFollowUp
            speakText(
                text = text,
                onDone = if (shouldFollowUp) {
                    {
                        if (!userStoppedManually && settings.value.autoListenFollowUp) {
                            followUpJob?.cancel()
                            followUpJob = viewModelScope.launch {
                                _statusSubtitle.value = "Listening for follow-up…"
                                delay(250L)
                                if (!userStoppedManually && !voiceEngine.isSpeaking.value) {
                                    startVoiceCapture(isFollowUp = true)
                                } else {
                                    awaitingFollowUp = false
                                }
                            }
                        } else {
                            awaitingFollowUp = false
                        }
                    }
                } else null
            )
        } else {
            awaitingFollowUp = false
            resumeWakeWordIfEnabled()
        }
    }

    // Vision & Document Intelligence
    fun analyzeImage(bitmap: Bitmap, prompt: String) {
        if (settings.value.localOnlyPrivacyMode) {
            _visionState.value = VisionUiState.Error("Disable Local-Only Privacy Mode to run cloud Gemini vision analysis.")
            return
        }
        if (!aiEngine.isNetworkAvailable()) {
            _visionState.value = VisionUiState.Error("Internet connection required for multimodal image analysis.")
            return
        }
        viewModelScope.launch {
            _visionState.value = VisionUiState.Analyzing
            try {
                val out = aiEngine.analyzeImageStream(
                    bitmap = bitmap,
                    prompt = prompt.ifBlank { "Describe this image clearly, extract any visible text (OCR), and highlight key details." },
                    language = settings.value.voiceLanguage,
                    onChunk = { draft -> _visionState.value = VisionUiState.Streaming(draft) }
                )
                prefs.recordTokenUsage(out.estimatedTokens)
                _visionState.value = VisionUiState.Success(out.fullText, out.modelUsed)
            } catch (e: TimeoutCancellationException) {
                _visionState.value = VisionUiState.Error("Vision analysis timed out. Please retry with a smaller image.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision error", e)
                _visionState.value = VisionUiState.Error(e.localizedMessage ?: "Failed to analyze image.")
            }
        }
    }

    fun analyzeDocument(title: String, text: String, prompt: String) {
        if (settings.value.localOnlyPrivacyMode) {
            _visionState.value = VisionUiState.Error("Disable Local-Only Privacy Mode to summarize documents with Gemini.")
            return
        }
        viewModelScope.launch {
            _visionState.value = VisionUiState.Analyzing
            try {
                val out = aiEngine.analyzeDocumentTextStream(
                    documentTitle = title,
                    extractedText = text,
                    prompt = prompt.ifBlank { "Summarize this document with key bullet points and action items." },
                    language = settings.value.voiceLanguage,
                    onChunk = { draft -> _visionState.value = VisionUiState.Streaming(draft) }
                )
                prefs.recordTokenUsage(out.estimatedTokens)
                _visionState.value = VisionUiState.Success(out.fullText, out.modelUsed)
            } catch (e: TimeoutCancellationException) {
                _visionState.value = VisionUiState.Error("Document analysis timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis error", e)
                _visionState.value = VisionUiState.Error(e.localizedMessage ?: "Failed to analyze document.")
            }
        }
    }

    fun resetVisionState() {
        _visionState.value = VisionUiState.Idle
    }

    // Permission Management
    fun toggleAppAccess(appPerm: AppPermissionEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setAppAccess(appPerm.packageName, appPerm.displayName, enabled, appPerm.lockedModeEnabled)
            _toastMessage.value = "${appPerm.displayName} ${if (enabled) "authorized" else "revoked"} immediately."
        }
    }

    fun toggleAppLockedMode(appPerm: AppPermissionEntity, lockedEnabled: Boolean) {
        viewModelScope.launch {
            repository.setAppAccess(appPerm.packageName, appPerm.displayName, appPerm.enabled, lockedEnabled)
        }
    }

    fun updateActionPermission(action: ActionPermissionEntity) {
        viewModelScope.launch {
            repository.setActionAccess(action)
        }
    }

    fun updateActionPermissionDetailed(
        action: ActionPermissionEntity,
        enabled: Boolean,
        allowedWhenLocked: Boolean,
        requiresConfirmation: Boolean
    ) {
        viewModelScope.launch {
            val updated = action.copy(
                enabled = enabled,
                allowedWhenLocked = allowedWhenLocked,
                requiresConfirmation = requiresConfirmation
            )
            repository.setActionAccess(updated)
        }
    }

    fun toggleAutomationRule(ruleId: String, enable: Boolean) {
        viewModelScope.launch {
            prefs.toggleAutomationRule(ruleId, enable)
            val rule = FridayAutomationCatalog.defaultRules.firstOrNull { it.ruleId == ruleId }
            val name = rule?.title ?: ruleId
            _toastMessage.value = "$name ${if (enable) "active" else "paused"}."
        }
    }

    fun setAllAutomationRules(ruleIds: Set<String>) {
        viewModelScope.launch {
            prefs.setAllAutomationRules(ruleIds)
        }
    }

    fun applyControlMatrixPreset(preset: ControlMatrixPreset) {
        viewModelScope.launch {
            when (preset) {
                ControlMatrixPreset.STRICT -> {
                    prefs.setLockedSafeModeEnabled(false)
                    prefs.setRequireConfirmForMedium(true)
                    prefs.setAllAutomationRules(emptySet())
                    val apps = appPermissions.value
                    apps.forEach { app ->
                        repository.setAppAccess(app.packageName, app.displayName, enabled = app.enabled, lockedModeEnabled = false)
                    }
                    _toastMessage.value = "Strict Security Preset applied: Keyguard locked out, all actions require confirmation."
                }
                ControlMatrixPreset.BALANCED -> {
                    prefs.setLockedSafeModeEnabled(true)
                    prefs.setRequireConfirmForMedium(false)
                    prefs.setAllAutomationRules(FridayAutomationCatalog.defaultActiveRuleIds)
                    val apps = appPermissions.value
                    apps.forEach { app ->
                        val safeForLocked = app.packageName == FridayActionCatalog.PKG_SPOTIFY ||
                            app.packageName == FridayActionCatalog.PKG_SYSTEM ||
                            app.packageName == FridayActionCatalog.PKG_YOUTUBE
                        repository.setAppAccess(app.packageName, app.displayName, enabled = true, lockedModeEnabled = safeForLocked)
                    }
                    _toastMessage.value = "Balanced Preset applied: Optimized for smooth voice assistance."
                }
                ControlMatrixPreset.AUTONOMOUS -> {
                    prefs.setLockedSafeModeEnabled(true)
                    prefs.setRequireConfirmForMedium(false)
                    prefs.setAllAutomationRules(FridayAutomationCatalog.allRuleIds)
                    val apps = appPermissions.value
                    apps.forEach { app ->
                        repository.setAppAccess(app.packageName, app.displayName, enabled = true, lockedModeEnabled = true)
                    }
                    _toastMessage.value = "Max Automation Preset applied: All app controls & rules active."
                }
            }
        }
    }

    fun revokeAppAll(appPerm: AppPermissionEntity) {
        viewModelScope.launch {
            repository.revokeAppCompletely(appPerm.packageName, appPerm.displayName)
            _toastMessage.value = "All permissions revoked for ${appPerm.displayName}."
        }
    }

    suspend fun loadInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        actionEngine.listInstalledLaunchableApps()
    }

    fun authorizeInstalledApp(appInfo: InstalledAppInfo) {
        viewModelScope.launch {
            repository.authorizeInstalledApp(appInfo.packageName, appInfo.displayName)
            _toastMessage.value = if (appInfo.isGallery) {
                "${appInfo.displayName} authorized! Try saying \"open gallery and find sunset photos\"."
            } else {
                "${appInfo.displayName} authorized! Locked mode is OFF by default."
            }
        }
    }

    fun removeCustomApp(appPerm: AppPermissionEntity) {
        viewModelScope.launch {
            repository.removeCustomAppPermission(appPerm.packageName, appPerm.displayName)
            _toastMessage.value = "Removed ${appPerm.displayName} from App Registry."
        }
    }

    // Memory Management
    fun saveMemory(entity: MemoryEntity) {
        viewModelScope.launch {
            repository.saveMemory(entity)
            _toastMessage.value = "Memory saved."
        }
    }

    fun deleteMemory(id: Int) {
        viewModelScope.launch {
            repository.deleteMemory(id)
            _toastMessage.value = "Memory deleted."
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            repository.clearMemories()
            _toastMessage.value = "All memories cleared."
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearChat()
            _toastMessage.value = "Conversation history cleared."
        }
    }

    fun clearTaskHistory() {
        viewModelScope.launch {
            repository.clearTaskHistory()
            _toastMessage.value = "Task history cleared."
        }
    }

    fun clearAuditLog() {
        viewModelScope.launch {
            repository.clearAuditLog()
            _toastMessage.value = "Permission audit log cleared."
        }
    }

    // Reminders / Tasks / Notes
    fun addReminderTask(title: String, kind: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.saveReminderTask(ReminderTaskEntity(title = title.trim(), kind = kind))
        }
    }

    fun toggleReminderTask(id: Int, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleReminderCompleted(id, completed)
        }
    }

    fun deleteReminderTask(id: Int) {
        viewModelScope.launch {
            repository.deleteReminderTask(id)
        }
    }

    // Settings
    fun completeOnboarding() = viewModelScope.launch { prefs.setOnboardingCompleted(true) }
    fun setVoiceLanguage(lang: VoiceLanguage) = viewModelScope.launch { prefs.setVoiceLanguage(lang) }
    fun setTtsRate(rate: Float) = viewModelScope.launch { prefs.setTtsSpeechRate(rate) }
    fun setTtsPitch(pitch: Float) = viewModelScope.launch { prefs.setTtsPitch(pitch) }
    fun setSelectedVoice(name: String) = viewModelScope.launch { prefs.setSelectedVoiceName(name) }
    fun setSelectedModel(model: AiModelOption) = viewModelScope.launch { prefs.setSelectedModel(model) }
    fun setSpeakingPersona(persona: SpeakingPersona) = viewModelScope.launch { prefs.setSpeakingPersona(persona) }
    fun setIntelligenceDepth(depth: IntelligenceDepth) = viewModelScope.launch { prefs.setIntelligenceDepth(depth) }
    fun setAutoLearnMemories(enabled: Boolean) = viewModelScope.launch { prefs.setAutoLearnMemories(enabled) }
    fun setPreferLocalSimple(prefer: Boolean) = viewModelScope.launch { prefs.setPreferLocalForSimple(prefer) }
    fun setLockedSafeMode(enabled: Boolean) = viewModelScope.launch { prefs.setLockedSafeModeEnabled(enabled) }
    fun setRequireConfirmMedium(req: Boolean) = viewModelScope.launch { prefs.setRequireConfirmForMedium(req) }
    fun setSimulateLockedMode(sim: Boolean) = viewModelScope.launch { prefs.setSimulateLockedMode(sim) }
    fun setLocalOnlyPrivacy(enabled: Boolean) = viewModelScope.launch { prefs.setLocalOnlyPrivacyMode(enabled) }
    fun setAutoSpeak(enabled: Boolean) = viewModelScope.launch { prefs.setAutoSpeakReplies(enabled) }
    fun setAutoListenFollowUp(enabled: Boolean) = viewModelScope.launch { prefs.setAutoListenFollowUp(enabled) }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setWakeWordEnabled(enabled)
            if (enabled) {
                WakeWordForegroundService.start(app)
            } else {
                WakeWordForegroundService.stop(app)
            }
        }
    }

    fun exportUserDataJson(): String {
        val memLines = memories.value.joinToString(",\n") {
            "    {\"category\": \"${it.category}\", \"title\": \"${it.title.replace("\"", "'")}\", \"content\": \"${it.content.replace("\"", "'")}\"}"
        }
        val taskLines = reminderTasks.value.joinToString(",\n") {
            "    {\"kind\": \"${it.kind}\", \"title\": \"${it.title.replace("\"", "'")}\", \"completed\": ${it.completed}}"
        }
        return "{\n  \"app\": \"FRIDAY AI\",\n  \"memories\": [\n$memLines\n  ],\n  \"tasks\": [\n$taskLines\n  ]\n}"
    }

    override fun onCleared() {
        followUpJob?.cancel()
        voiceStartJob?.cancel()
        voiceEngine.release()
        super.onCleared()
    }
}
