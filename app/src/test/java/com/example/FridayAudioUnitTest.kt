package com.example

import android.content.Context
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.VoiceLanguage
import com.example.voice.AudioRoutingMode
import com.example.voice.FridaySpeechAudioManager
import com.example.voice.HinglishTextNormalizer
import com.example.voice.StreamingSentenceSplitter
import com.example.voice.WakePhraseMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FridayAudioUnitTest {

    private fun getContext(): Context = ApplicationProvider.getApplicationContext()

    // ─────────────────────────────────────────────────────────────
    // 1. Language Detection & Dynamic Locale Switching Tests
    // ─────────────────────────────────────────────────────────────

    @Test
    fun devanagariDetectionWorksForHindiScript() {
        val hindi = "नमस्ते फ्राइडे, आज का मौसम कैसा है?"
        assertTrue(HinglishTextNormalizer.containsDevanagari(hindi))
        assertTrue(HinglishTextNormalizer.getDevanagariRatio(hindi) > 0.5f)

        val english = "Hello Friday, what is the weather today?"
        assertFalse(HinglishTextNormalizer.containsDevanagari(english))
        assertEquals(0f, HinglishTextNormalizer.getDevanagariRatio(english), 0.001f)

        val latinHinglish = "Theek hai boss, main abhi gaana play karta hoon"
        assertFalse(HinglishTextNormalizer.containsDevanagari(latinHinglish))
    }

    @Test
    fun optimalTtsLocaleRoutingForHindiEnglishAndHinglish() {
        // 1. Hindi requested -> always hi-IN
        val locHindi = HinglishTextNormalizer.resolveOptimalTtsLocale("Hello", VoiceLanguage.HINDI)
        assertEquals("hi", locHindi.language)
        assertEquals("IN", locHindi.country)

        // 2. English requested -> always en-IN
        val locEnglish = HinglishTextNormalizer.resolveOptimalTtsLocale("Hello", VoiceLanguage.ENGLISH)
        assertEquals("en", locEnglish.language)
        assertEquals("IN", locEnglish.country)

        // 3. Hinglish requested with Devanagari script -> dynamically routes to hi-IN
        val devanagariHinglish = "अलार्म सेट कर दिया है boss"
        val locDevanagari = HinglishTextNormalizer.resolveOptimalTtsLocale(devanagariHinglish, VoiceLanguage.HINGLISH)
        assertEquals("hi", locDevanagari.language)

        // 4. Hinglish requested with Latin script -> routes to en-IN (natural Indian English phonemes)
        val latinHinglish = "Timer laga diya hai sir. Kuch aur chahiye?"
        val locLatin = HinglishTextNormalizer.resolveOptimalTtsLocale(latinHinglish, VoiceLanguage.HINGLISH)
        assertEquals("en", locLatin.language)
    }

    // ─────────────────────────────────────────────────────────────
    // 2. Speech-to-Text Intent Language Switching Tests
    // ─────────────────────────────────────────────────────────────

    @Test
    fun sttSpeechIntentLanguageSwitchingHindi() {
        val manager = FridaySpeechAudioManager(getContext())
        val intent = manager.buildSpeechIntent(VoiceLanguage.HINDI)

        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals("hi-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("hi-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE))
        val additional = intent.getStringArrayListExtra("android.speech.extra.ADDITIONAL_LANGUAGES")
        assertNotNull(additional)
        assertTrue(additional!!.contains("hi-IN"))
        assertTrue(additional.contains("en-IN"))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        assertTrue(intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 0L) in 700L..1_200L)
        assertTrue(intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 0L) in 800L..1_500L)
        assertTrue(intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 0L) in 500L..900L)
    }

    @Test
    fun sttSpeechIntentLanguageSwitchingEnglish() {
        val manager = FridaySpeechAudioManager(getContext())
        val intent = manager.buildSpeechIntent(VoiceLanguage.ENGLISH)

        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals("en-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("en-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE))

        val additionalLangs = intent.getStringArrayListExtra("android.speech.extra.ADDITIONAL_LANGUAGES")
        assertNotNull(additionalLangs)
        assertTrue(additionalLangs!!.contains("en-IN"))
        assertTrue(additionalLangs.contains("en-US"))
    }

    @Test
    fun sttSpeechIntentLanguageSwitchingHinglish() {
        val manager = FridaySpeechAudioManager(getContext())
        val intent = manager.buildSpeechIntent(VoiceLanguage.HINGLISH)

        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        // en-IN is the base recognizer for Indian multi-lingual code switching
        assertEquals("en-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("en-IN", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE))

        val additionalLangs = intent.getStringArrayListExtra("android.speech.extra.ADDITIONAL_LANGUAGES")
        assertNotNull(additionalLangs)
        assertTrue(additionalLangs!!.contains("hi-IN"))
        assertTrue(additionalLangs.contains("en-IN"))
    }

    // ─────────────────────────────────────────────────────────────
    // 3. Error States Verification Tests
    // ─────────────────────────────────────────────────────────────

    @Test
    fun speechRecognizerErrorStatesMappedAccurately() {
        val manager = FridaySpeechAudioManager(getContext())

        // Audio recording error
        val errAudio = manager.mapSpeechError(SpeechRecognizer.ERROR_AUDIO)
        assertTrue(errAudio.contains("Audio recording error"))

        // Insufficient permissions
        val errPerm = manager.mapSpeechError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        assertTrue(errPerm.contains("Microphone permission is required"))

        // Network errors
        val errNet = manager.mapSpeechError(SpeechRecognizer.ERROR_NETWORK)
        assertTrue(errNet.contains("network connectivity"))
        val errNetTimeout = manager.mapSpeechError(SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
        assertTrue(errNetTimeout.contains("network connectivity"))

        // No match found
        val errNoMatch = manager.mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH)
        assertTrue(errNoMatch.contains("No speech recognized"))

        // Recognizer busy
        val errBusy = manager.mapSpeechError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
        assertTrue(errBusy.contains("busy"))

        // Speech timeout
        val errTimeout = manager.mapSpeechError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        assertTrue(errTimeout.contains("timed out"))

        // Server error
        val errServer = manager.mapSpeechError(SpeechRecognizer.ERROR_SERVER)
        assertTrue(errServer.contains("server error"))

        // Language not supported error
        val errLang = manager.mapSpeechError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        assertTrue(errLang.contains("language is not installed"))

        // Unknown / client error code
        val errUnknown = manager.mapSpeechError(99)
        assertTrue(errUnknown.contains("interrupted (code 99)"))
    }

    @Test
    fun ttsEmptyAndBlankInputsHandledSafely() {
        assertEquals("", HinglishTextNormalizer.prepareTtsSpokenText(""))
        assertEquals("", HinglishTextNormalizer.prepareTtsSpokenText("   \n\t  "))
        assertEquals("", HinglishTextNormalizer.prepareTtsSpokenText("```code only```").replace("code snippet omitted", "").trim())
    }

    @Test
    fun markdownAndFormattingCleanedForSpokenAudio() {
        val rawAiResponse = """
            **Namaste!** Main aapki madad karne ke liye ready hoon.
            Here is your code: ```val x = 10```
            Check https://google.com for more info.
            * Item 1
            * Item 2
            AI status is online.
        """.trimIndent()

        val cleaned = HinglishTextNormalizer.prepareTtsSpokenText(rawAiResponse)

        assertFalse("Markdown asterisks should be stripped", cleaned.contains("**"))
        assertFalse("Raw code block should be omitted", cleaned.contains("val x = 10"))
        assertFalse("Raw URL should be replaced with web link", cleaned.contains("https://google.com"))
        assertTrue("Web link description should exist", cleaned.contains("web link"))
        assertTrue("A.I. abbreviation should be expanded", cleaned.contains("A.I."))
        assertTrue("Info should be expanded to information", cleaned.contains("information"))
    }

    @Test
    fun longTextIsSafelyCappedForTtsBuffer() {
        val hugeText = "Friday AI test sentence. ".repeat(200)
        val cleaned = HinglishTextNormalizer.prepareTtsSpokenText(hugeText)
        assertTrue("Output text should be capped at 1500 chars max", cleaned.length <= 1500)
    }

    @Test
    fun humanSpokenNormalizationStripsEmojisAndNaturalizesSymbols() {
        val raw = "Good morning! ☀️ It's 28°C outside — battery is at 85% and coffee was ₹250 & snacks $12 in 15 mins."
        val cleaned = HinglishTextNormalizer.prepareTtsSpokenText(raw)

        assertFalse("Emojis must be stripped for TTS", cleaned.contains("☀"))
        assertTrue(cleaned.contains("28 degrees Celsius"))
        assertTrue(cleaned.contains("85 percent"))
        assertTrue(cleaned.contains("250 rupees"))
        assertTrue(cleaned.contains("12 dollars"))
        assertTrue(cleaned.contains("and"))
        assertTrue(cleaned.contains("15 minutes"))
        assertFalse("Em-dash should become comma pause", cleaned.contains("—"))
    }

    // ─────────────────────────────────────────────────────────────
    // 4. Audio Manager Lifecycle & Hardware Modes
    // ─────────────────────────────────────────────────────────────

    @Test
    fun audioManagerInitialStateAndLifecycle() {
        val manager = FridaySpeechAudioManager(getContext())

        assertFalse(manager.isListening.value)
        assertFalse(manager.isSpeaking.value)
        assertEquals(0f, manager.amplitude.value, 0.001f)
        assertNull(manager.voiceError.value)
        assertEquals("", manager.partialTranscript.value)
        assertEquals(VoiceLanguage.HINGLISH, manager.currentLanguage.value)

        // Stopping / cancelling when idle should remain stable
        manager.stopListening()
        manager.cancelListening()
        manager.stopSpeaking()

        assertFalse(manager.isListening.value)
        assertFalse(manager.isSpeaking.value)
        assertEquals(0f, manager.amplitude.value, 0.001f)

        // Clean release
        manager.release()
    }

    @Test
    fun audioRoutingModesHaveValidLabels() {
        assertEquals("SPEAKERPHONE", AudioRoutingMode.SPEAKER.label)
        assertEquals("SPK", AudioRoutingMode.SPEAKER.shortTag)
        assertEquals("BLUETOOTH SCO", AudioRoutingMode.BLUETOOTH_SCO.label)
        assertEquals("BT", AudioRoutingMode.BLUETOOTH_SCO.shortTag)
        assertEquals("WIRED HEADSET", AudioRoutingMode.WIRED_HEADSET.label)
        assertEquals("WHD", AudioRoutingMode.WIRED_HEADSET.shortTag)
        assertEquals("DEFAULT SYSTEM", AudioRoutingMode.NORMAL.label)
        assertEquals("SYS", AudioRoutingMode.NORMAL.shortTag)
    }

    @Test
    fun audioDiagnosticsAndThemeModesAreInitializedCleanly() {
        val manager = FridaySpeechAudioManager(getContext())
        val diag = manager.diagnostics.value
        assertEquals("en-IN", diag.activeLocaleTag)
        assertNull(diag.lastError)
        manager.release()

        assertEquals("LIGHT", com.example.domain.model.AppThemeMode.LIGHT.shortTag)
        assertEquals("DARK", com.example.domain.model.AppThemeMode.DARK.shortTag)
        assertEquals("AUTO", com.example.domain.model.AppThemeMode.SYSTEM.shortTag)
    }

    @Test
    fun voiceLanguageCodesAreConfiguredCorrectly() {
        assertEquals("hi-IN", VoiceLanguage.HINDI.code)
        assertEquals("en-IN", VoiceLanguage.ENGLISH.code)
        assertEquals("en-IN", VoiceLanguage.HINGLISH.code)
    }

    @Test
    fun quietSpeechRmsNormalizationRespondsToSoftVoices() {
        val manager = FridaySpeechAudioManager(getContext())
        val softSpeech = manager.normalizeRmsForQuietSpeech(1.5f)
        val silence = manager.normalizeRmsForQuietSpeech(-3f)
        val loudSpeech = manager.normalizeRmsForQuietSpeech(10f)
        assertEquals(0f, silence, 0.001f)
        assertTrue("Soft indoor speech should register clearly", softSpeech >= 0.45f)
        assertEquals(1f, loudSpeech, 0.001f)
        manager.release()
    }

    @Test
    fun fuzzyWakePhraseMatcherExtractsInlineCommands() {
        val plainWake = WakePhraseMatcher.extractWakeMatch(listOf("hey friday"))
        assertNotNull(plainWake)
        assertEquals("", plainWake?.inlineCommand)

        val oneShot = WakePhraseMatcher.extractWakeMatch(listOf("Hey Friday open gallery and find sunset photos"))
        assertNotNull(oneShot)
        assertEquals("open gallery and find sunset photos", oneShot?.inlineCommand)

        val phonetic = WakePhraseMatcher.extractWakeMatch(listOf("a fry day torch jala do"))
        assertNotNull(phonetic)
        assertEquals("torch jala do", phonetic?.inlineCommand)

        val hindiWake = WakePhraseMatcher.extractWakeMatch(listOf("हे फ्राइडे गैलरी खोलो"))
        assertNotNull(hindiWake)
        assertEquals("गैलरी खोलो", hindiWake?.inlineCommand)

        val nonWake = WakePhraseMatcher.extractWakeMatch(listOf("what is the weather today"))
        assertNull(nonWake)
    }

    @Test
    fun streamingSentenceSplitterHandlesEnglishHindiAndDecimals() {
        val stream1 = "Sure, turning it on now. Wait"
        val r1 = StreamingSentenceSplitter.extractReadySentences(stream1, 0)
        assertEquals(listOf("Sure, turning it on now."), r1.readySentences)
        assertEquals("Wait", StreamingSentenceSplitter.extractTrailing(stream1, r1.nextConsumedIndex))

        val decimal = "Version 3.5 is fast today. "
        val r2 = StreamingSentenceSplitter.extractReadySentences(decimal, 0)
        assertEquals(listOf("Version 3.5 is fast today."), r2.readySentences)

        val hindi = "जी, मैंने टॉर्च चालू कर दी है। कुछ और?"
        val r3 = StreamingSentenceSplitter.extractReadySentences(hindi, 0)
        assertEquals(listOf("जी, मैंने टॉर्च चालू कर दी है।"), r3.readySentences)
        assertEquals("कुछ और?", StreamingSentenceSplitter.extractTrailing(hindi, r3.nextConsumedIndex))
    }
}
