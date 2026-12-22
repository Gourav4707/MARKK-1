package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AiModelOption
import com.example.domain.model.AppThemeMode
import com.example.domain.model.FridayAutomationCatalog
import com.example.domain.model.IntelligenceDepth
import com.example.domain.model.SpeakingPersona
import com.example.domain.model.VoiceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.fridayDataStore by preferencesDataStore(name = "friday_settings")

data class FridaySettings(
    val onboardingCompleted: Boolean = false,
    val wakeWordEnabled: Boolean = true,
    val wakeWordPhrase: String = "Hey Friday",
    val voiceLanguage: VoiceLanguage = VoiceLanguage.HINGLISH,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val autoListenFollowUp: Boolean = true,
    val ttsSpeechRate: Float = 1.02f,
    val ttsPitch: Float = 1.03f,
    val selectedVoiceName: String = "",
    val selectedModel: AiModelOption = AiModelOption.HYBRID_AUTO,
    val speakingPersona: SpeakingPersona = SpeakingPersona.WARM_COMPANION,
    val intelligenceDepth: IntelligenceDepth = IntelligenceDepth.BALANCED,
    val autoLearnMemories: Boolean = true,
    val preferLocalForSimple: Boolean = true,
    val lockedSafeModeEnabled: Boolean = true,
    val requireConfirmForMedium: Boolean = false,
    val simulateLockedModeForTesting: Boolean = false,
    val localOnlyPrivacyMode: Boolean = false,
    val autoSpeakReplies: Boolean = true,
    val totalTokensUsed: Long = 0L,
    val totalAiRequests: Int = 0,
    val enabledAutomationRules: Set<String> = FridayAutomationCatalog.defaultActiveRuleIds
)

class FridayPreferences(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_LISTEN_FOLLOW_UP = booleanPreferencesKey("auto_listen_follow_up")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val SELECTED_VOICE_NAME = stringPreferencesKey("selected_voice_name")
        val SELECTED_MODEL = stringPreferencesKey("selected_model")
        val SPEAKING_PERSONA = stringPreferencesKey("speaking_persona")
        val INTELLIGENCE_DEPTH = stringPreferencesKey("intelligence_depth")
        val AUTO_LEARN_MEMORIES = booleanPreferencesKey("auto_learn_memories")
        val PREFER_LOCAL_SIMPLE = booleanPreferencesKey("prefer_local_simple")
        val LOCKED_SAFE_MODE = booleanPreferencesKey("locked_safe_mode")
        val CONFIRM_MEDIUM = booleanPreferencesKey("confirm_medium")
        val SIMULATE_LOCKED = booleanPreferencesKey("simulate_locked")
        val LOCAL_ONLY_PRIVACY = booleanPreferencesKey("local_only_privacy")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val TOTAL_TOKENS = longPreferencesKey("total_tokens")
        val TOTAL_REQUESTS = intPreferencesKey("total_requests")
        val APP_AUTOMATION_RULES = stringSetPreferencesKey("app_automation_rules")
    }

    val settings: Flow<FridaySettings> = context.fridayDataStore.data.map { prefs ->
        val langName = prefs[Keys.VOICE_LANGUAGE] ?: VoiceLanguage.HINGLISH.name
        val modelName = prefs[Keys.SELECTED_MODEL] ?: AiModelOption.HYBRID_AUTO.name
        val themeName = prefs[Keys.THEME_MODE] ?: AppThemeMode.LIGHT.name
        val personaName = prefs[Keys.SPEAKING_PERSONA] ?: SpeakingPersona.WARM_COMPANION.name
        val depthName = prefs[Keys.INTELLIGENCE_DEPTH] ?: IntelligenceDepth.BALANCED.name
        FridaySettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            wakeWordPhrase = prefs[Keys.WAKE_WORD_PHRASE] ?: "Hey Friday",
            voiceLanguage = runCatching { VoiceLanguage.valueOf(langName) }.getOrDefault(VoiceLanguage.HINGLISH),
            themeMode = runCatching { AppThemeMode.valueOf(themeName) }.getOrDefault(AppThemeMode.LIGHT),
            autoListenFollowUp = prefs[Keys.AUTO_LISTEN_FOLLOW_UP] ?: true,
            ttsSpeechRate = prefs[Keys.TTS_SPEECH_RATE] ?: 1.02f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.03f,
            selectedVoiceName = prefs[Keys.SELECTED_VOICE_NAME] ?: "",
            selectedModel = runCatching { AiModelOption.valueOf(modelName) }.getOrDefault(AiModelOption.HYBRID_AUTO),
            speakingPersona = runCatching { SpeakingPersona.valueOf(personaName) }.getOrDefault(SpeakingPersona.WARM_COMPANION),
            intelligenceDepth = runCatching { IntelligenceDepth.valueOf(depthName) }.getOrDefault(IntelligenceDepth.BALANCED),
            autoLearnMemories = prefs[Keys.AUTO_LEARN_MEMORIES] ?: true,
            preferLocalForSimple = prefs[Keys.PREFER_LOCAL_SIMPLE] ?: true,
            lockedSafeModeEnabled = prefs[Keys.LOCKED_SAFE_MODE] ?: true,
            requireConfirmForMedium = prefs[Keys.CONFIRM_MEDIUM] ?: false,
            simulateLockedModeForTesting = prefs[Keys.SIMULATE_LOCKED] ?: false,
            localOnlyPrivacyMode = prefs[Keys.LOCAL_ONLY_PRIVACY] ?: false,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            totalTokensUsed = prefs[Keys.TOTAL_TOKENS] ?: 0L,
            totalAiRequests = prefs[Keys.TOTAL_REQUESTS] ?: 0,
            enabledAutomationRules = prefs[Keys.APP_AUTOMATION_RULES] ?: FridayAutomationCatalog.defaultActiveRuleIds
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) =
        context.fridayDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }

    suspend fun setWakeWordEnabled(enabled: Boolean) =
        context.fridayDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }

    suspend fun setVoiceLanguage(language: VoiceLanguage) =
        context.fridayDataStore.edit { it[Keys.VOICE_LANGUAGE] = language.name }

    suspend fun setThemeMode(mode: AppThemeMode) =
        context.fridayDataStore.edit { it[Keys.THEME_MODE] = mode.name }

    suspend fun setAutoListenFollowUp(enabled: Boolean) =
        context.fridayDataStore.edit { it[Keys.AUTO_LISTEN_FOLLOW_UP] = enabled }

    suspend fun setTtsSpeechRate(rate: Float) =
        context.fridayDataStore.edit { it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }

    suspend fun setTtsPitch(pitch: Float) =
        context.fridayDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.6f, 1.5f) }

    suspend fun setSelectedVoiceName(voiceName: String) =
        context.fridayDataStore.edit { it[Keys.SELECTED_VOICE_NAME] = voiceName }

    suspend fun setSelectedModel(model: AiModelOption) =
        context.fridayDataStore.edit { it[Keys.SELECTED_MODEL] = model.name }

    suspend fun setSpeakingPersona(persona: SpeakingPersona) =
        context.fridayDataStore.edit { it[Keys.SPEAKING_PERSONA] = persona.name }

    suspend fun setIntelligenceDepth(depth: IntelligenceDepth) =
        context.fridayDataStore.edit { it[Keys.INTELLIGENCE_DEPTH] = depth.name }

    suspend fun setAutoLearnMemories(enabled: Boolean) =
        context.fridayDataStore.edit { it[Keys.AUTO_LEARN_MEMORIES] = enabled }

    suspend fun setPreferLocalForSimple(prefer: Boolean) =
        context.fridayDataStore.edit { it[Keys.PREFER_LOCAL_SIMPLE] = prefer }

    suspend fun setLockedSafeModeEnabled(enabled: Boolean) =
        context.fridayDataStore.edit { it[Keys.LOCKED_SAFE_MODE] = enabled }

    suspend fun setRequireConfirmForMedium(required: Boolean) =
        context.fridayDataStore.edit { it[Keys.CONFIRM_MEDIUM] = required }

    suspend fun setSimulateLockedMode(simulate: Boolean) =
        context.fridayDataStore.edit { it[Keys.SIMULATE_LOCKED] = simulate }

    suspend fun setLocalOnlyPrivacyMode(enabled: Boolean) =
        context.fridayDataStore.edit { it[Keys.LOCAL_ONLY_PRIVACY] = enabled }

    suspend fun setAutoSpeakReplies(enabled: Boolean) =
        context.fridayDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }

    suspend fun recordTokenUsage(estimatedTokens: Int) =
        context.fridayDataStore.edit {
            it[Keys.TOTAL_TOKENS] = (it[Keys.TOTAL_TOKENS] ?: 0L) + estimatedTokens.coerceAtLeast(0)
            it[Keys.TOTAL_REQUESTS] = (it[Keys.TOTAL_REQUESTS] ?: 0) + 1
        }

    suspend fun toggleAutomationRule(ruleId: String, enable: Boolean) {
        context.fridayDataStore.edit { prefs ->
            val current = prefs[Keys.APP_AUTOMATION_RULES] ?: FridayAutomationCatalog.defaultActiveRuleIds
            val updated = if (enable) current + ruleId else current - ruleId
            prefs[Keys.APP_AUTOMATION_RULES] = updated
        }
    }

    suspend fun setAllAutomationRules(rules: Set<String>) {
        context.fridayDataStore.edit { prefs ->
            prefs[Keys.APP_AUTOMATION_RULES] = rules
        }
    }
}
