package com.example.domain.model

enum class AppThemeMode(val label: String, val shortTag: String) {
    LIGHT("Light Lab", "LIGHT"),
    DARK("Dark HUD", "DARK"),
    SYSTEM("System Default", "AUTO")
}

enum class AssistantOrbState(val hudLabel: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    PROCESSING("PROCESSING"),
    SPEAKING("SPEAKING"),
    EXECUTING("EXECUTING"),
    ERROR("ATTENTION"),
    OFFLINE("OFFLINE MODE")
}

enum class RiskLevel(val displayName: String, val requiresConfirmByDefault: Boolean) {
    LOW("LOW", false),
    MEDIUM("MEDIUM", false),
    HIGH("HIGH", true),
    CRITICAL("CRITICAL", true)
}

enum class DeviceExecutionState(val displayName: String) {
    UNLOCKED("UNLOCKED MODE"),
    LOCKED_SAFE("LOCKED SAFE MODE"),
    SECURE_REQUIRED("SECURE UNLOCK REQUIRED")
}

enum class VoiceLanguage(val code: String, val label: String, val shortTag: String) {
    ENGLISH("en-IN", "English (India)", "EN"),
    HINDI("hi-IN", "हिन्दी (Hindi)", "HI"),
    HINGLISH("en-IN", "Hinglish (Mix)", "EN/HI")
}

enum class AiModelOption(val modelId: String, val label: String, val subtitle: String, val isLocal: Boolean) {
    HYBRID_AUTO("gemini-4-hydrogen", "Hybrid Auto (Recommended)", "Local intent + Gemini 4 Hydrogen with 3.5 Flash-Lite failover", false),
    FAST_CLOUD("gemini-3.5-flash-lite", "Fast Cloud", "Gemini 3.5 Flash-Lite for ultra-low latency responses", false),
    LOCAL_ONLY("local-rule-engine", "Local Offline Only", "On-device command classification & privacy mode (no cloud calls)", true)
}

enum class SpeakingPersona(val label: String, val shortTag: String, val subtitle: String, val promptDirective: String) {
    WARM_COMPANION(
        label = "Warm Companion",
        shortTag = "WARM",
        subtitle = "Friendly, natural & empathetic like talking to a close human confidant",
        promptDirective = "Speak like a warm, caring, attentive human friend — gentle warmth, natural contractions, genuine empathy, and effortless conversational rhythm."
    ),
    STARK_WIT(
        label = "Stark Wit",
        shortTag = "WITTY",
        subtitle = "Sharp, clever, confident & subtly playful with iconic Stark composure",
        promptDirective = "Speak with poised, sharp confidence and subtle, charming wit — quick on your feet, articulate, playfully observant, never cold or robotic."
    ),
    CALM_MENTOR(
        label = "Calm Mentor",
        shortTag = "CALM",
        subtitle = "Grounded, reassuring & thoughtful for focused work or deep talks",
        promptDirective = "Speak like a composed, thoughtful mentor — soothing cadence, clear perspective, grounded reassurance, and zero rush."
    ),
    DESI_DOST(
        label = "Desi Dost",
        shortTag = "DOST",
        subtitle = "Relatable everyday Indian conversational energy with warm Hinglish flow",
        promptDirective = "Speak like an ultra-relatable, sharp Indian friend — natural everyday expressions ('Haan bilkul', 'Arre wait', 'Chalo dekhte hain', 'Honestly'), upbeat warmth, and effortless Hinglish-English flow."
    )
}

enum class IntelligenceDepth(val label: String, val shortTag: String, val subtitle: String) {
    INSTANT("Instant Voice", "FAST", "Ultra-low-latency voice cadence for quick hands-free turns"),
    BALANCED("Adaptive Genius", "SMART", "Flagship Gemini 4 Hydrogen reasoning with fast sentence streaming"),
    DEEP_REASONER("Deep Strategist", "DEEP", "Extended reasoning depth with proactive insights and thoughtful synthesis")
}

enum class MemoryCategory(val label: String) {
    PREFERENCES("Preferences"),
    FACTS("Important Facts"),
    PROJECTS("Projects"),
    INSTRUCTIONS("Custom Instructions"),
    COMMANDS("Frequent Commands"),
    SUMMARIES("Summaries")
}

data class AuthorizedAppSpec(
    val packageName: String,
    val displayName: String,
    val defaultEnabled: Boolean,
    val defaultLockedEnabled: Boolean,
    val actions: List<ActionSpec>
)

data class ActionSpec(
    val actionId: String,
    val displayName: String,
    val description: String,
    val riskLevel: RiskLevel,
    val defaultEnabled: Boolean,
    val defaultAllowedWhenLocked: Boolean,
    val defaultRequiresConfirmation: Boolean
)

object FridayActionCatalog {
    const val PKG_SPOTIFY = "com.spotify.music"
    const val PKG_YOUTUBE = "com.google.android.youtube"
    const val PKG_MAPS = "com.google.android.apps.maps"
    const val PKG_SYSTEM = "com.android.system.friday"
    const val PKG_GOOGLE_PHOTOS = "com.google.android.apps.photos"
    const val PKG_CAMERA = "com.google.android.GoogleCamera"
    const val PKG_MESSAGING = "com.google.android.apps.messaging"

    // Action IDs — Media, Navigation & Generic Authorized Apps
    const val ACT_OPEN_APP = "open_app"
    const val ACT_PLAY = "media_play"
    const val ACT_PAUSE = "media_pause"
    const val ACT_NEXT = "media_next"
    const val ACT_PREV = "media_previous"
    const val ACT_SEARCH_MUSIC = "search_music"
    const val ACT_SEARCH_VIDEO = "search_video"
    const val ACT_SEARCH_PLACE = "search_place"
    const val ACT_SEARCH_IN_APP = "search_in_app"
    const val ACT_FIND_PHOTOS = "find_photos"
    const val ACT_NAVIGATE = "start_navigation"
    const val ACT_EXIT_NAV = "exit_navigation"

    // Action IDs — Camera & Optics
    const val ACT_TAKE_PHOTO = "take_photo"
    const val ACT_RECORD_VIDEO = "record_video"

    // Action IDs — Messaging & Communications
    const val ACT_DRAFT_MESSAGE = "draft_message"
    const val ACT_READ_MESSAGES = "read_messages"

    // Action IDs — Clock & Utilities
    const val ACT_SET_TIMER = "set_timer"
    const val ACT_SET_ALARM = "set_alarm"

    // Action IDs — On-Device System Controls
    const val ACT_FLASHLIGHT_ON = "flashlight_on"
    const val ACT_FLASHLIGHT_OFF = "flashlight_off"
    const val ACT_FLASHLIGHT_TOGGLE = "flashlight_toggle"
    const val ACT_BATTERY_STATUS = "battery_status"
    const val ACT_VOLUME_UP = "volume_up"
    const val ACT_VOLUME_DOWN = "volume_down"
    const val ACT_VOLUME_MUTE = "volume_mute"
    const val ACT_VOLUME_UNMUTE = "volume_unmute"
    const val ACT_VOLUME_SET = "volume_set"
    const val ACT_WIFI_SETTINGS = "wifi_settings"
    const val ACT_BLUETOOTH_SETTINGS = "bluetooth_settings"
    const val ACT_BRIGHTNESS_SET = "brightness_set"
    const val ACT_BRIGHTNESS_UP = "brightness_up"
    const val ACT_BRIGHTNESS_DOWN = "brightness_down"
    const val ACT_DND_ON = "dnd_on"
    const val ACT_DND_OFF = "dnd_off"

    // Action IDs — Blocked / Restricted
    const val ACT_SEND_MESSAGE = "send_message"
    const val ACT_MAKE_CALL = "make_call"
    const val ACT_BANKING_PAYMENT = "financial_transfer"

    val initialAllowlist: List<AuthorizedAppSpec> = listOf(
        AuthorizedAppSpec(
            packageName = PKG_SPOTIFY,
            displayName = "Spotify",
            defaultEnabled = true,
            defaultLockedEnabled = true,
            actions = listOf(
                ActionSpec(ACT_OPEN_APP, "Open Spotify", "Launch Spotify app", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_PLAY, "Play Music", "Resume playback via MediaSession", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_PAUSE, "Pause Music", "Pause playback via MediaSession", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_NEXT, "Next Track", "Skip to next song", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_PREV, "Previous Track", "Return to previous song", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_SEARCH_MUSIC, "Search Music", "Search songs/artists via deep link", RiskLevel.MEDIUM, true, false, false)
            )
        ),
        AuthorizedAppSpec(
            packageName = PKG_YOUTUBE,
            displayName = "YouTube",
            defaultEnabled = true,
            defaultLockedEnabled = true,
            actions = listOf(
                ActionSpec(ACT_OPEN_APP, "Open YouTube", "Launch YouTube app", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_SEARCH_VIDEO, "Search Videos", "Search videos on YouTube", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_PLAY, "Resume Playback", "Send play to active session", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_PAUSE, "Pause Playback", "Send pause to active session", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_NEXT, "Next Video", "Skip to next video if supported", RiskLevel.LOW, true, true, false)
            )
        ),
        AuthorizedAppSpec(
            packageName = PKG_MAPS,
            displayName = "Google Maps",
            defaultEnabled = true,
            defaultLockedEnabled = true,
            actions = listOf(
                ActionSpec(ACT_OPEN_APP, "Open Maps", "Launch Google Maps", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_SEARCH_PLACE, "Search Places", "Find places on Maps", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_NAVIGATE, "Start Navigation", "Start turn-by-turn directions", RiskLevel.MEDIUM, true, true, false),
                ActionSpec(ACT_EXIT_NAV, "Exit Navigation", "Return to Maps home / exit guidance", RiskLevel.LOW, true, true, false)
            )
        ),
        AuthorizedAppSpec(
            packageName = PKG_SYSTEM,
            displayName = "Device Controls",
            defaultEnabled = true,
            defaultLockedEnabled = true,
            actions = listOf(
                ActionSpec(ACT_BATTERY_STATUS, "Battery Status", "Read live battery level and charging state", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_FLASHLIGHT_ON, "Flashlight On", "Turn rear camera torch on", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_FLASHLIGHT_OFF, "Flashlight Off", "Turn rear camera torch off", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_FLASHLIGHT_TOGGLE, "Toggle Flashlight", "Toggle rear camera torch on or off", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_VOLUME_UP, "Volume Up", "Increase media volume step", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_VOLUME_DOWN, "Volume Down", "Decrease media volume step", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_VOLUME_MUTE, "Mute Audio", "Mute media volume", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_VOLUME_UNMUTE, "Unmute Audio", "Restore media volume", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_VOLUME_SET, "Set Volume", "Set media volume percentage", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_BRIGHTNESS_UP, "Brightness Up", "Increase display brightness (requires Modify System Settings)", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_BRIGHTNESS_DOWN, "Brightness Down", "Decrease display brightness (requires Modify System Settings)", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_BRIGHTNESS_SET, "Set Brightness", "Set screen brightness level (requires Modify System Settings)", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_DND_ON, "Enable Do Not Disturb", "Silence interruptions (requires DND Policy Access)", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_DND_OFF, "Disable Do Not Disturb", "Restore notifications (requires DND Policy Access)", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_WIFI_SETTINGS, "Wi-Fi Settings", "Open Android Wi-Fi quick panel or settings", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_BLUETOOTH_SETTINGS, "Bluetooth Settings", "Open Android Bluetooth settings", RiskLevel.MEDIUM, true, false, false),
                ActionSpec(ACT_SET_TIMER, "Set Timer", "Create countdown timer via Clock", RiskLevel.LOW, true, true, false),
                ActionSpec(ACT_SET_ALARM, "Set Alarm", "Create alarm via Clock", RiskLevel.LOW, true, true, false)
            )
        )
    )

    val displayNameByPackage: Map<String, String> = mapOf(
        PKG_SPOTIFY to "Spotify",
        PKG_YOUTUBE to "YouTube",
        PKG_MAPS to "Google Maps",
        PKG_SYSTEM to "Device Controls",
        PKG_GOOGLE_PHOTOS to "Google Photos",
        PKG_CAMERA to "Camera",
        PKG_MESSAGING to "Messaging"
    )

    val corePackageNames: Set<String> = setOf(PKG_SPOTIFY, PKG_YOUTUBE, PKG_MAPS, PKG_SYSTEM)

    private val knownGalleryPackages: Set<String> = setOf(
        PKG_GOOGLE_PHOTOS,
        "com.sec.android.gallery3d",
        "com.miui.gallery",
        "com.coloros.gallery3d",
        "com.oneplus.gallery",
        "com.vivo.gallery",
        "com.huawei.photos",
        "com.motorola.MotGallery2",
        "com.simplemobiletools.gallery.pro",
        "com.simplemobiletools.gallery",
        "com.google.android.apps.photosgo",
        "com.android.gallery3d",
        "org.fossify.gallery"
    )

    fun isGalleryApp(packageName: String, displayName: String): Boolean {
        val pkgLower = packageName.lowercase()
        val nameLower = displayName.lowercase()
        return packageName in knownGalleryPackages ||
            pkgLower.contains("gallery") ||
            pkgLower.contains("photos") ||
            nameLower.contains("gallery") ||
            nameLower.contains("photos") ||
            nameLower.contains("गैलरी") ||
            nameLower.contains("फोटो")
    }

    fun isCameraApp(packageName: String, displayName: String): Boolean {
        val pkgLower = packageName.lowercase()
        val nameLower = displayName.lowercase()
        return pkgLower.contains("camera") ||
            nameLower.contains("camera") ||
            nameLower.contains("कैमरा")
    }

    fun isMessagingApp(packageName: String, displayName: String): Boolean {
        val pkgLower = packageName.lowercase()
        val nameLower = displayName.lowercase()
        return pkgLower.contains("messaging") ||
            pkgLower.contains("mms") ||
            pkgLower.contains("sms") ||
            nameLower.contains("message") ||
            nameLower.contains("messaging") ||
            nameLower.contains("sms") ||
            nameLower.contains("मैसेज")
    }

    fun buildDefaultActionsForInstalledApp(packageName: String, displayName: String): List<ActionSpec> {
        val base = mutableListOf(
            ActionSpec(
                actionId = ACT_OPEN_APP,
                displayName = "Open $displayName",
                description = "Launch $displayName on this device",
                riskLevel = RiskLevel.MEDIUM,
                defaultEnabled = true,
                defaultAllowedWhenLocked = false,
                defaultRequiresConfirmation = false
            ),
            ActionSpec(
                actionId = ACT_SEARCH_IN_APP,
                displayName = "Search in $displayName",
                description = "Send public Android search query to $displayName when supported",
                riskLevel = RiskLevel.MEDIUM,
                defaultEnabled = true,
                defaultAllowedWhenLocked = false,
                defaultRequiresConfirmation = false
            )
        )
        if (isGalleryApp(packageName, displayName)) {
            base.add(
                ActionSpec(
                    actionId = ACT_FIND_PHOTOS,
                    displayName = "Find Photos",
                    description = "Open $displayName and search for requested photos (uses supported deep links/search intents)",
                    riskLevel = RiskLevel.MEDIUM,
                    defaultEnabled = true,
                    defaultAllowedWhenLocked = false,
                    defaultRequiresConfirmation = false
                )
            )
        }
        if (isCameraApp(packageName, displayName)) {
            base.add(
                ActionSpec(
                    actionId = ACT_TAKE_PHOTO,
                    displayName = "Take Photo",
                    description = "Trigger camera capture mode with voice commands",
                    riskLevel = RiskLevel.MEDIUM,
                    defaultEnabled = true,
                    defaultAllowedWhenLocked = false,
                    defaultRequiresConfirmation = false
                )
            )
            base.add(
                ActionSpec(
                    actionId = ACT_RECORD_VIDEO,
                    displayName = "Record Video",
                    description = "Launch camera video recording mode with voice commands",
                    riskLevel = RiskLevel.MEDIUM,
                    defaultEnabled = true,
                    defaultAllowedWhenLocked = false,
                    defaultRequiresConfirmation = false
                )
            )
        }
        if (isMessagingApp(packageName, displayName)) {
            base.add(
                ActionSpec(
                    actionId = ACT_DRAFT_MESSAGE,
                    displayName = "Draft Message",
                    description = "Open message composer with voice-dictated message body",
                    riskLevel = RiskLevel.HIGH,
                    defaultEnabled = true,
                    defaultAllowedWhenLocked = false,
                    defaultRequiresConfirmation = true
                )
            )
        }
        return base
    }
}

data class InstalledAppInfo(
    val packageName: String,
    val displayName: String,
    val isGallery: Boolean,
    val isCamera: Boolean = false,
    val isMessaging: Boolean = false
)

enum class ControlMatrixPreset(val label: String, val subtitle: String) {
    STRICT("Strict Security", "Keyguard blocked, confirm all actions, no autonomous background access"),
    BALANCED("Balanced Assistant", "Recommended: Smooth voice controls for Gallery, Camera & Media with safety prompts"),
    AUTONOMOUS("Max Automation", "Autonomous photo search, voice shutter, and direct app actions enabled")
}

data class AppAutomationRule(
    val ruleId: String,
    val appCategory: String, // "GALLERY", "CAMERA", "MESSAGING", "MEDIA", "SYSTEM"
    val title: String,
    val description: String,
    val safetyBadge: String
)

object FridayAutomationCatalog {
    val defaultRules = listOf(
        AppAutomationRule(
            ruleId = "gallery_auto_search",
            appCategory = "GALLERY",
            title = "Voice Photo Deep Search",
            description = "Auto-query Gallery & Google Photos when asking 'find photos of...'",
            safetyBadge = "SAFE"
        ),
        AppAutomationRule(
            ruleId = "gallery_briefing_memories",
            appCategory = "GALLERY",
            title = "Proactive Memory Highlights",
            description = "Allow FRIDAY to surface relevant photo memories in contextual briefings",
            safetyBadge = "SAFE"
        ),
        AppAutomationRule(
            ruleId = "camera_voice_snap",
            appCategory = "CAMERA",
            title = "Voice Shutter Trigger",
            description = "Instantly open Camera ready to snap photo when saying 'take a photo'",
            safetyBadge = "SAFE"
        ),
        AppAutomationRule(
            ruleId = "camera_video_record",
            appCategory = "CAMERA",
            title = "Hands-Free Video Recording",
            description = "Dispatch camera in video recording mode on voice command",
            safetyBadge = "SAFE"
        ),
        AppAutomationRule(
            ruleId = "messaging_draft_confirm",
            appCategory = "MESSAGING",
            title = "Voice Message Compose & Confirm",
            description = "Draft dictated text in Messaging app and prompt for verification",
            safetyBadge = "CAUTION"
        ),
        AppAutomationRule(
            ruleId = "spotify_instant_resume",
            appCategory = "MEDIA",
            title = "Instant Media Key Relay",
            description = "Directly play/pause active Spotify & YouTube sessions without asking",
            safetyBadge = "SAFE"
        ),
        AppAutomationRule(
            ruleId = "system_smart_dim",
            appCategory = "SYSTEM",
            title = "Autonomous Device Telemetry",
            description = "Direct control of flashlight, volume, and Do Not Disturb on voice demand",
            safetyBadge = "SAFE"
        )
    )

    val defaultActiveRuleIds: Set<String> = setOf(
        "gallery_auto_search",
        "camera_voice_snap",
        "messaging_draft_confirm",
        "spotify_instant_resume",
        "system_smart_dim"
    )

    val allRuleIds: Set<String> = defaultRules.map { it.ruleId }.toSet()
}

data class PendingActionRequest(
    val id: String = System.currentTimeMillis().toString(),
    val packageName: String,
    val appDisplayName: String,
    val actionId: String,
    val actionDisplayName: String,
    val query: String = "",
    val riskLevel: RiskLevel,
    val requiresUnlock: Boolean = false,
    val spokenPrompt: String
)

sealed interface ActionEvaluationResult {
    data object Allowed : ActionEvaluationResult
    data class RequiresConfirmation(val reason: String, val riskLevel: RiskLevel) : ActionEvaluationResult
    data class RequiresUnlock(val reason: String = "Please unlock your phone to complete this action.") : ActionEvaluationResult
    data class Denied(val reason: String, val riskLevel: RiskLevel) : ActionEvaluationResult
}

sealed interface ActionExecutionResult {
    data class Success(val message: String, val spokenReply: String, val verified: Boolean = true) : ActionExecutionResult
    data class NeedsUnlock(val message: String = "Please unlock your phone to complete this action.") : ActionExecutionResult
    data class NeedsConfirmation(val request: PendingActionRequest) : ActionExecutionResult
    data class Failed(val reason: String, val spokenReply: String) : ActionExecutionResult
}

sealed interface AiGenerationResult {
    data class Success(
        val text: String,
        val modelUsed: String,
        val estimatedTokens: Int,
        val actionRequest: PendingActionRequest? = null,
        val memorySuggestion: Pair<String, String>? = null
    ) : AiGenerationResult

    data class OfflineFallback(
        val text: String,
        val reason: String
    ) : AiGenerationResult

    data class Error(val message: String) : AiGenerationResult
}

data class LocalIntentMatch(
    val packageName: String?,
    val actionId: String,
    val query: String = "",
    val durationSeconds: Int? = null,
    val alarmHour: Int? = null,
    val alarmMinute: Int? = null,
    val levelPercent: Int? = null,
    val noteOrReminderText: String? = null,
    val memoryKey: String? = null,
    val memoryValue: String? = null,
    val directReply: String? = null
)
