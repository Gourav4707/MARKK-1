package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.db.ChatMessageEntity
import com.example.data.db.MemoryEntity
import com.example.domain.model.AiModelOption
import com.example.domain.model.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

private const val TAG = "HybridAiEngine"
private const val PRIMARY_TIMEOUT_MS = 12_000L
private const val FALLBACK_TIMEOUT_MS = 16_000L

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

data class AiStreamOutcome(
    val fullText: String,
    val modelUsed: String,
    val estimatedTokens: Int
)

/**
 * Hybrid Cloud + Local AI Engine powered by Firebase AI Logic (zero API keys in APK).
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic split-timeout failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 */
class HybridAiEngine(private val context: Context) {

    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun buildSystemPrompt(
        language: VoiceLanguage,
        memories: List<MemoryEntity>,
        authorizedAppNames: List<String>,
        fastVoiceMode: Boolean = false
    ): Content {
        val memoryBlock = if (memories.isEmpty()) {
            "No approved user memories stored yet."
        } else {
            memories.joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }
        }
        val appsList = if (authorizedAppNames.isEmpty()) {
            "Device Controls (when enabled)"
        } else {
            authorizedAppNames.joinToString(", ")
        }
        val langDirective = when (language) {
            VoiceLanguage.HINDI -> "Reply primarily in natural, warm Hindi (Devanagari script or clear spoken Hindi)."
            VoiceLanguage.HINGLISH -> "Reply naturally in crisp Hinglish (a smooth, authentic mix of English and Hindi like an intelligent Indian assistant)."
            VoiceLanguage.ENGLISH -> "Reply in sharp, calm, concise English."
        }
        val lengthDirective = if (fastVoiceMode) {
            "Speed rule: This is a live voice conversation. Answer immediately in 1-2 short, natural spoken sentences max with zero markdown or filler, unless the user explicitly asks for detailed steps."
        } else {
            "Keep voice-oriented replies concise (2-4 sentences unless the user asks for detail, code, or a document)."
        }
        val text = """
            You are FRIDAY, a warm, expressive, friendly, and human-like personal AI companion for Android.
            Tone: conversational, natural, expressive, warm, empathetic, and spoken-first (like talking to a real human friend or assistant, never robotic, stiff, or overly formal).
            Language rule: $langDirective (Always adapt smoothly if the user switches between Hindi, English, or Hinglish.)
            Safety & honesty rules:
            - Never claim to have performed an Android action (like playing Spotify, opening Gallery, toggling flashlight, or sending a message) unless the Android client actually executed and verified it.
            - You cannot access banking apps, bypass lock screens, or read unauthorized apps.
            - Currently authorized apps & controls: $appsList. Any other app must first be granted by the user in Access Control -> App Registry -> Add Installed App.
            - $lengthDirective
            User-approved memories for context:
            $memoryBlock
        """.trimIndent()
        return content("system") { text(text) }
    }

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
        cacheKey: String
    ): GenerativeModel {
        val fullKey = "$modelName:$cacheKey"
        return synchronized(modelCache) {
            modelCache.getOrPut(fullKey) {
                if (modelCache.size >= 8) modelCache.clear()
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
        onChunk: (String) -> Unit
    ): AiStreamOutcome {
        val sysPrompt = buildSystemPrompt(language, memories, authorizedAppNames, fastVoiceMode)
        val cacheKey = "${language.name}:$fastVoiceMode:${memories.hashCode()}:${authorizedAppNames.hashCode()}"
        val primary = getOrCreateModel("gemini-4-hydrogen", ThinkingLevel.LOW, sysPrompt, cacheKey)
        val fallback = getOrCreateModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysPrompt, cacheKey)

        val historyLimit = if (fastVoiceMode) 6 else 12
        val chatHistory = history
            .filter { (it.role == "user" || it.role == "model") && !it.isError && it.text.isNotBlank() }
            .takeLast(historyLimit)
            .map { msg -> content(msg.role) { text(msg.text) } }

        return runWithFallback(
            primary = primary,
            fallback = fallback,
            useFastOnly = fastVoiceMode || modelOption == AiModelOption.FAST_CLOUD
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
            AiStreamOutcome(result, modelId, approxTokens)
        }
    }

    suspend fun analyzeImageStream(
        bitmap: Bitmap,
        prompt: String,
        language: VoiceLanguage,
        onChunk: (String) -> Unit
    ): AiStreamOutcome {
        val langNote = when (language) {
            VoiceLanguage.HINDI -> "Respond in Hindi."
            VoiceLanguage.HINGLISH -> "Respond in Hinglish."
            VoiceLanguage.ENGLISH -> "Respond in English."
        }
        val scaledBitmap = downscaleIfNeeded(bitmap, maxDim = 1280)
        val requestContent = content {
            image(scaledBitmap)
            text("You are FRIDAY AI Vision. $langNote\nUser request: $prompt")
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
            VoiceLanguage.HINDI -> "Respond in Hindi."
            VoiceLanguage.HINGLISH -> "Respond in Hinglish."
            VoiceLanguage.ENGLISH -> "Respond in English."
        }
        val fullPrompt = """
            You are FRIDAY AI Document Intelligence. $langNote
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
