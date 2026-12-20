# FRIDAY AI — Android Personal AI Assistant

FRIDAY AI is a native Android personal assistant built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, **Firebase AI Logic (Gemini)**, **Android SpeechRecognizer / TextToSpeech**, and a dedicated **Microphone Foreground Service** for `"Hey Friday"` wake-word monitoring.

## Key Features Implemented
- **15-Screen Futuristic HUD Interface** (deep navy & electric cyan, bundled Chakra Petch / Inter / JetBrains Mono fonts, custom animated Canvas AI orb with 7 states: `IDLE`, `LISTENING`, `PROCESSING`, `SPEAKING`, `EXECUTING`, `ERROR`, `OFFLINE`).
- **Voice Engine (`VoiceEngine.kt`)**: Supports English (`en-IN`), Hindi (`hi-IN`), and Hinglish, with live RMS amplitude, TTS speed/pitch/voice tuning, audio focus, barge-in interruption, and **echo suppression**.
- **Hey Friday Wake-Word Foreground Service (`WakeWordForegroundService.kt`)**: `foregroundServiceType="microphone"` with persistent notification, Stop control, scoped wake lock, and Android 14+ compliant `FridayBootReceiver`.
- **Hybrid AI Brain (`HybridAiEngine.kt` + `LocalIntentClassifier.kt`)**:
  - Instant offline local intent routing for media, navigation, timers, alarms, and memory saves.
  - Streaming Gemini reasoning, multimodal Vision/OCR, and SAF document summarization via **Firebase AI Logic** (`gemini-4-hydrogen` with automatic split-timeout failover to `gemini-3.5-flash-lite`). **Zero Gemini API keys embedded in the APK.**
- **3-Level Default-Deny Security Engine (`PermissionEvaluator.kt`)**:
  - Initial allowlist: **Spotify**, **YouTube**, **Google Maps** only. Every other app is DENIED by default.
  - Independent App Access, Action Access, Locked-Mode Access, and Risk/Confirmation checks backed by Room.
  - Hard-blocks financial transfers/banking actions and never bypasses Android Keyguard.
- **Vision & Documents**: Play-compliant Photo Picker (`PickVisualMedia`), optional Camera capture, and Storage Access Framework (`OpenDocument`).
- **Memory & Task Center**: User-approved Room memories (add/edit/delete/search/JSON export), reminders/tasks/notes, and action/permission audit logs.

## Architecture Notes & Honest Limitations
1. **Dependency Injection**: Uses a clean manual DI container (`FridayAppContainer`) instead of Hilt KSP annotation processing to ensure rock-solid compatibility with AGP 9.1.1 + Kotlin 2.4.21.
2. **Wake-Word Screen-Off Behavior**: Android 14+ restricts microphone foreground service starts from `BOOT_COMPLETED` and OEM battery killers may pause continuous `SpeechRecognizer` windows when the screen is off. True ultra-low-power always-on hotword detection requires a hardware DSP `HotwordDetectionService` or bundled native keyword model (e.g., Porcupine / openWakeWord).
3. **YouTube & Maps Limits**: YouTube background playback depends on user account eligibility. Android prevents silently force-stopping third-party Maps navigation; Exit Navigation returns to Maps home safely.
4. **PDF Parsing**: SAF document picker directly summarizes text/markdown/JSON/CSV files. For scanned/binary PDFs, capture a photo or pick a screenshot for Gemini Vision OCR.
5. **FastAPI Backend**: An optional `/backend/app/main.py` scaffold is included for teams deploying a custom gateway; the Android app connects securely via Firebase AI Logic with App Check attestation.

## Build Instructions
```bash
# Debug APK
./gradlew :app:assembleDebug

# Release App Bundle (AAB)
./gradlew :app:bundleRelease

# Local JVM Unit Tests
./gradlew :app:testDebugUnitTest
```
