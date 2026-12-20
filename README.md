# MARK 1 — FRIDAY AI

**MARK 1** is the project name. **FRIDAY** is the personal AI assistant being built inside it.

A native Android assistant focused on voice interaction, practical device actions, and user-controlled intelligence. The aim is to keep the experience capable without making the interface feel crowded.

> **Status:** Active development. The capabilities below describe the current repository implementation; Android and device-specific behavior can still vary.

## Product direction

- Voice-first interaction with tap-to-talk and optional “Hey Friday” wake-word monitoring.
- Hindi, English, and Hinglish support.
- Local intent handling for supported everyday commands, with Gemini-powered cloud reasoning for more complex requests.
- Explicit, granular permissions for app actions.
- User-controlled memory, task history, and vision/document input.
- A restrained, premium interface direction: clear hierarchy, generous spacing, and technical detail only where it helps. The current command-deck UI is still being refined toward this direction.

## Implemented capabilities

- **Android app:** 15-screen Jetpack Compose interface, custom animated assistant orb, and seven assistant states: IDLE, LISTENING, PROCESSING, SPEAKING, EXECUTING, ERROR, and OFFLINE.
- **Voice engine (VoiceEngine.kt):** English (en-IN), Hindi (hi-IN), and Hinglish support, live RMS amplitude, TTS controls, audio focus, interruption handling, and echo suppression.
- **Wake-word service (WakeWordForegroundService.kt):** microphone foreground service with persistent notification, Stop control, scoped wake lock, and a boot receiver subject to Android's background-start restrictions.
- **Hybrid AI (HybridAiEngine.kt / LocalIntentClassifier.kt):** local intent routing for supported media, navigation, timers, alarms, and memory actions; Gemini streaming, vision/OCR, and document summarization through Firebase AI Logic.
- **Permission engine (PermissionEvaluator.kt):** default-deny app access, per-action and locked-mode checks, risk/confirmation checks, and financial-action blocking.
- **Initial app allowlist:** Spotify, YouTube, and Google Maps. Other apps are denied by default.
- **Vision and documents:** Android Photo Picker, optional camera capture, and Storage Access Framework document selection.
- **Memory and tasks:** user-approved memories with add/edit/delete/search/export, reminders, tasks, notes, and action/permission audit history.

## Architecture

```text
MARKK-1/
├── app/                  # Kotlin Android application
│   └── src/
│       ├── main/         # UI, voice, AI, security, data and execution
│       ├── test/         # JVM and Robolectric tests
│       └── androidTest/  # Instrumented tests
├── backend/              # Optional FastAPI gateway scaffold
├── gradle/               # Gradle wrapper and version catalog
├── public/               # Project assets
├── .env.example
└── README.md
```

The app uses a manual dependency-injection container (FridayAppContainer). It does not currently use Hilt.

## Technology

| Area | Current implementation |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Local data | Room, DataStore |
| Navigation | Navigation Compose |
| AI | Firebase AI Logic (Gemini) |
| Voice | Android SpeechRecognizer and TextToSpeech |
| Backend scaffold | Python, FastAPI |
| Build | Gradle Kotlin DSL |

## Build and test

Open the repository root in Android Studio and allow Gradle sync to complete.

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Build release App Bundle
./gradlew :app:bundleRelease

# Run local JVM unit tests
./gradlew :app:testDebugUnitTest
```

**Android configuration:** minimum SDK 24; compile SDK 37; target SDK 37. Use a compatible JDK and Android SDK installed through Android Studio.

## Important limitations

1. **Wake-word reliability:** Android 14+ restricts starting microphone foreground services from BOOT_COMPLETED. OEM battery management and SpeechRecognizer behavior can interrupt screen-off listening. Reliable low-power always-on hotword detection may require hardware DSP support or a dedicated keyword model.
2. **Third-party apps:** YouTube background playback depends on account eligibility and app policy. Maps navigation is controlled by Google Maps; MARK 1 does not silently force-stop it.
3. **Documents:** Text-based documents can be summarized through the document flow. Scanned or binary PDFs may need to be supplied as images for OCR.
4. **Backend:** The FastAPI service is an optional scaffold. The Android app currently uses Firebase AI Logic with App Check; the backend is not required for the primary AI path.
5. **Security boundaries:** Locked-mode permissions never bypass Android Keyguard, biometrics, app authentication, or platform restrictions.

## Configuration and security

- Do not commit .env, API keys, App Check debug tokens, keystores, or signing credentials.
- The Android app uses Firebase AI Logic; do not add a Gemini API key to the APK.
- Configure optional backend secrets only in local environment files based on backend/.env.example.
- App integrations are default-deny and permissions must be checked when an action is executed.

---

**MARK 1 / FRIDAY** — capable by design, quiet by default.
