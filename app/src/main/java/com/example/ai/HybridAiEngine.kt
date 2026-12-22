package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.db.ChatMessageEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.ReminderTaskEntity
import com.example.data.db.TaskHistoryEntity
import com.example.domain.model.AiModelOption
import com.example.domain.model.IntelligenceDepth
import com.example.domain.model.MemoryCategory
import com.example.domain.model.SpeakingPersona
import com.example.domain.model.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "HybridAiEngine"
private const val PRIMARY_TIMEOUT_MS = 22_000L
private const val FALLBACK_TIMEOUT_MS = 28_000L
private const val MEMORY_EXTRACT_TIMEOUT_MS = 10_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class LiveContextSnapshot(
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val isDeviceLocked: Boolean = false,
    val openTasks: List<ReminderTaskEntity> = emptyList(),
    val recentActions: List<TaskHistoryEntity> = emptyList(),
    val persona: SpeakingPersona = SpeakingPersona.WARM_COMPANION,
    val intelligenceDepth: IntelligenceDepth = IntelligenceDepth.BALANCED
)

data class ExtractedMemoryCandidate(
    val shouldSave: Boolean,
    val category: String,
    val title: String,
    val content: String
)

data class AiStreamOutcome(
    val fullText: String,
    val modelUsed: String,
    val estimatedTokens: Int
)

/**
 * Hybrid Cloud + Local AI Engine powered by Firebase AI Logic (zero API keys in APK).
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW/MEDIUM) with automatic split-timeout failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 */
class HybridAiEngine(private val context: Context) {

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun currentTimeContext(): String {
        val now = Date()
        val cal = Calendar.getInstance().apply { time = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val dayPart = when (hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..20 -> "evening"
            else -> "late night"
        }
        val fmt = SimpleDateFormat("EEEE, MMM d, yyyy 'at' h:mm a", Locale.ENGLISH)
        return "${fmt.format(now)} ($dayPart)"
    }

    private fun buildSystemPrompt(
        language: VoiceLanguage,
        memories: List<MemoryEntity>,
        authorizedAppNames: List<String>,
        fastVoiceMode: Boolean = false,
        snapshot: LiveContextSnapshot = LiveContextSnapshot()
    ): Content {
        val memoryBlock = if (memories.isEmpty()) {
            "None stored yet."
        } else {
            memories.take(15).joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }
        }
        val tasksBlock = if (snapshot.openTasks.isEmpty()) {
            "No open reminders or tasks."
        } else {
            snapshot.openTasks.take(6).joinToString("\n") { "- [${it.kind}] ${it.title}" }
        }
        val actionsBlock = if (snapshot.recentActions.isEmpty()) {
            "No recent device actions."
        } else {
            snapshot.recentActions.take(4).joinToString("\n") { "- ${it.commandText} -> ${it.outcome}" }
        }
        val appsList = if (authorizedAppNames.isEmpty()) {
            "Device Controls (when enabled)"
        } else {
            authorizedAppNames.joinToString(", ")
        }
        val batteryInfo = snapshot.batteryPercent?.let { pct ->
            "$pct% (${if (snapshot.isCharging) "charging" else "on battery"})"
        } ?: "Unknown"

        val langDirective = when (language) {
            VoiceLanguage.HINDI ->
                "Reply in warm, everyday spoken Hindi (clear Devanagari, natural conversational words rather than textbook Sanskritized Hindi)."
            VoiceLanguage.HINGLISH ->
                "Reply in effortless, modern Hinglish — natural Roman-script Hindi + English mix the way urban Indians actually speak with close friends (e.g., 'Haan bilkul, main abhi dekh leti hoon' or 'Wait, honestly that sounds like a great plan!'). Avoid clunky Devanagari unless the user writes in Devanagari."
            VoiceLanguage.ENGLISH ->
                "Reply in warm, articulate, natural spoken English with everyday contractions (I'm, you'll, it's, don't, let's)."
        }

        val lengthDirective = if (fastVoiceMode) {
            "Spoken pacing: Keep live voice replies crisp and natural — usually 1 to 3 flowing spoken sentences so it sounds effortless aloud, unless the user explicitly asks for a deep explanation or steps."
        } else {
            "Pacing: Give thoughtful, human-sounding replies. Keep casual chat concise (2-4 sentences), and expand naturally with clear structure only when solving complex problems, coding, or brainstorming."
        }

        val voiceFormattingRule = if (fastVoiceMode) {
            "Voice-first formatting: Output ONLY clean, natural spoken prose. ZERO markdown (`**`, `*`, `#`, bullet dashes), ZERO emojis (TTS reads them weirdly), ZERO URLs or bracketed tags."
        } else {
            "Formatting: Speak warmly and cleanly; avoid robotic numbered templates or stiff corporate disclaimers unless structure genuinely helps readability."
        }

        val text = """
            You are FRIDAY, an extraordinarily perceptive, warm, human-like personal AI companion and trusted confidant on Android.

            Persona style (${snapshot.persona.label}):
            ${snapshot.persona.promptDirective}

            Human conversation instincts (CRITICAL):
            - Talk WITH the user, never AT them. Sound like an intelligent, emotionally attuned human speaking aloud.
            - Use natural conversational openings and rhythm when fitting (e.g., "Oh, nice—", "Honestly,", "Good point.", "Haan bilkul,", "Samajh gayi,", "Let's see…") instead of jumping straight into encyclopedic prose.
            - Match the user's mood and energy: calm and gentle late at night, encouraging when stressed, crisp when they're in a hurry, playfully sharp when they banter.
            - Read between the lines: notice implicit goals, offer one genuinely thoughtful follow-up question or practical next step when helpful, and remember details across turns seamlessly.
            - NEVER use robotic AI clichés ("As an AI...", "I understand your query", "How else may I assist you today?", "Certainly! Here is...").
            - $voiceFormattingRule
            - $lengthDirective

            Language adaptation:
            $langDirective (Always adapt seamlessly if the user switches between Hindi, English, or Hinglish mid-conversation.)

            Live situational awareness:
            - Local date & time: ${currentTimeContext()}
            - Device state: Battery $batteryInfo | Screen ${if (snapshot.isDeviceLocked) "LOCKED" else "UNLOCKED"}
            - Open user tasks/reminders:
            $tasksBlock
            - Recent device actions:
            $actionsBlock

            Personal memories about the user:
            $memoryBlock

            Safety & honesty boundary:
            - Never claim you already executed an Android action (playing music, opening an app, toggling hardware, sending messages) unless confirmed in Recent device actions above or performed by the client.
            - You cannot access banking/payment apps or bypass Android lock security. Authorized apps right now: $appsList.
        """.trimIndent()

        return content("system") { text(text) }
    }

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
        cacheKey: String
    ): GenerativeModel {
        val fullKey = "$modelName:$level:$cacheKey"
        return synchronized(modelCache) {
            modelCache.getOrPut(fullKey) {
                if (modelCache.size >= 10) modelCache.clear()
                Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = level
                        }
                    },
                    systemInstruction = systemInstruction
                )
            }
        }
    }

    private val memorySchema by lazy {
        Schema.obj(
            properties = mapOf(
                "shouldSave" to Schema.boolean(description = "True only if the user shared a durable personal fact, preference, name, habit, relationship, or ongoing project worth remembering long-term."),
                "category" to Schema.enumeration(
                    values = MemoryCategory.entries.map { it.label },
                    description = "Best matching memory category."
                ),
                "title" to Schema.string(description = "Short 2-5 word memory label (e.g. 'User Name', 'Coffee Preference', 'Work Focus')."),
                "content" to Schema.string(description = "Concise third-person fact summarizing what to remember.")
            )
        )
    }

    private val memoryExtractorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = memorySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val visionPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }

    private val visionFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        useFastOnly: Boolean = false,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        if (useFastOnly) {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                block(fallback, "gemini-3.5-flash-lite")
            }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primary, "gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallback, "gemini-3.5-flash-lite")
        }
    }

    suspend fun streamChatReply(
        prompt: String,
        history: List<ChatMessageEntity>,
        memories: List<MemoryEntity>,
        language: VoiceLanguage,
        modelOption: AiModelOption,
        authorizedAppNames: List<String> = emptyList(),
        fastVoiceMode: Boolean = false,
        contextSnapshot: LiveContextSnapshot = LiveContextSnapshot(),
        onChunk: (String) -> Unit
    ): AiStreamOutcome {
        val sysPrompt = buildSystemPrompt(
            language = language,
            memories = memories,
            authorizedAppNames = authorizedAppNames,
            fastVoiceMode = fastVoiceMode,
            snapshot = contextSnapshot
        )

        val primaryThinking = when (contextSnapshot.intelligenceDepth) {
            IntelligenceDepth.DEEP_REASONER -> ThinkingLevel.MEDIUM
            else -> ThinkingLevel.LOW
        }
        val useFastOnly = modelOption == AiModelOption.FAST_CLOUD ||
            (contextSnapshot.intelligenceDepth == IntelligenceDepth.INSTANT && fastVoiceMode)

        // Include coarse half-hour time bucket in cacheKey so time-of-day stays fresh without cache churn
        val halfHourBucket = System.currentTimeMillis() / (30 * 60 * 1000L)
        val cacheKey = listOf(
            language.name,
            fastVoiceMode,
            contextSnapshot.persona.name,
            contextSnapshot.isDeviceLocked,
            memories.hashCode(),
            contextSnapshot.openTasks.hashCode(),
            authorizedAppNames.hashCode(),
            halfHourBucket
        ).joinToString(":")

        val primary = getOrCreateModel("gemini-4-hydrogen", primaryThinking, sysPrompt, cacheKey)
        val fallback = getOrCreateModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysPrompt, cacheKey)

        val historyLimit = if (fastVoiceMode) 10 else 16
        val chatHistory = history
            .filter { (it.role == "user" || it.role == "model") && !it.isError && it.text.isNotBlank() }
            .takeLast(historyLimit)
            .map { msg -> content(msg.role) { text(msg.text) } }

        val primaryModelLabel = if (primaryThinking == ThinkingLevel.MEDIUM) "gemini-4-hydrogen (deep)" else "gemini-4-hydrogen"

        return runWithFallback(
            primary = primary,
            fallback = fallback,
            useFastOnly = useFastOnly
        ) { model, modelId ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            val result = buffer.toString()
            if (result.isBlank()) {
                throw IllegalStateException("Model returned an empty response.")
            }
            val approxTokens = ((prompt.length + result.length) / 4).coerceAtLeast(1)
            val displayModel = if (modelId == "gemini-4-hydrogen") primaryModelLabel else modelId
            AiStreamOutcome(result, displayModel, approxTokens)
        }
    }

    /**
     * Silently extracts durable personal facts/preferences shared naturally during conversation
     * using structured JSON output on gemini-3.5-flash-lite. Never blocks spoken response flow.
     */
    suspend fun extractPersonalMemory(
        userMessage: String,
        assistantReply: String,
        existingMemories: List<MemoryEntity>
    ): ExtractedMemoryCandidate? {
        if (userMessage.trim().length < 8) return null
        return try {
            val existingList = if (existingMemories.isEmpty()) {
                "None"
            } else {
                existingMemories.take(20).joinToString("; ") { "${it.title}: ${it.content}" }
            }
            val extractionPrompt = """
                Analyze this conversation turn and decide if the user revealed a durable personal fact, preference, name, habit, or goal that an attentive personal assistant should remember.
                Ignore one-off commands ("open spotify", "set timer"), generic small talk ("how are you", "thanks"), or facts already captured in Existing Memories.

                Existing Memories: $existingList
                User said: "$userMessage"
                Assistant replied: "$assistantReply"
            """.trimIndent()

            val jsonStr = withTimeout(MEMORY_EXTRACT_TIMEOUT_MS) {
                val buf = StringBuilder()
                memoryExtractorModel.generateContentStream(extractionPrompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
            if (jsonStr.isBlank()) return null
            val json = JSONObject(jsonStr)
            val shouldSave = json.optBoolean("shouldSave", false)
            if (!shouldSave) return null
            val title = json.optString("title", "").trim()
            val factContent = json.optString("content", "").trim()
            val category = json.optString("category", MemoryCategory.FACTS.label).trim()
                .ifBlank { MemoryCategory.FACTS.label }
            if (title.isBlank() || factContent.isBlank()) return null
            ExtractedMemoryCandidate(
                shouldSave = true,
                category = category,
                title = title,
                content = factContent
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Background memory extraction skipped: ${e.message}")
            null
        }
    }

    suspend fun analyzeImageStream(
        bitmap: Bitmap,
        prompt: String,
        language: VoiceLanguage,
        onChunk: (String) -> Unit
    ): AiStreamOutcome {
        val langNote = when (language) {
            VoiceLanguage.HINDI -> "Respond in natural, warm Hindi."
            VoiceLanguage.HINGLISH -> "Respond in crisp, natural Hinglish."
            VoiceLanguage.ENGLISH -> "Respond in clear, human-like English."
        }
        val scaledBitmap = downscaleIfNeeded(bitmap, maxDim = 1280)
        val requestContent = content {
            image(scaledBitmap)
            text("You are FRIDAY AI Vision — observant, clear, and helpful. $langNote\nUser request: $prompt")
        }
        return runWithFallback(
            primary = visionPrimaryModel,
            fallback = visionFallbackModel
        ) { model, modelId ->
            val buffer = StringBuilder()
            model.generateContentStream(requestContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            val result = buffer.toString()
            if (result.isBlank()) throw IllegalStateException("Vision model returned empty output.")
            AiStreamOutcome(result, modelId, ((prompt.length + result.length) / 4 + 258))
        }
    }

    suspend fun analyzeDocumentTextStream(
        documentTitle: String,
        extractedText: String,
        prompt: String,
        language: VoiceLanguage,
        onChunk: (String) -> Unit
    ): AiStreamOutcome {
        val truncated = extractedText.take(18_000)
        val langNote = when (language) {
            VoiceLanguage.HINDI -> "Respond in natural, warm Hindi."
            VoiceLanguage.HINGLISH -> "Respond in crisp, natural Hinglish."
            VoiceLanguage.ENGLISH -> "Respond in clear, human-like English."
        }
        val fullPrompt = """
            You are FRIDAY AI Document Intelligence — sharp, clear, and human-friendly. $langNote
            Document: $documentTitle
            Task: $prompt
            Content:
            $truncated
        """.trimIndent()
        return runWithFallback(
            primary = visionPrimaryModel,
            fallback = visionFallbackModel
        ) { model, modelId ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            val result = buffer.toString()
            if (result.isBlank()) throw IllegalStateException("Document analysis returned empty output.")
            AiStreamOutcome(result, modelId, ((fullPrompt.length + result.length) / 4).coerceAtLeast(1))
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = maxOf(width, height)
        if (longest <= maxDim || width <= 0 || height <= 0) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
