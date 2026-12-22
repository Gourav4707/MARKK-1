package com.example.ai

import com.example.data.db.AppPermissionEntity
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.LocalIntentMatch
import java.util.Locale

/**
 * Fast, privacy-preserving on-device intent classifier supporting English, Hindi, and Hinglish.
 * Zero network latency, graceful offline fallback, and dynamic support for user-authorized apps.
 */
object LocalIntentClassifier {

    private val timerRegex = Regex("(\\d+)\\s*(min|minute|minutes|मिनट|sec|second|seconds|सेकंड|hour|hr|hours|घंटा|घंटे)")
    private val alarmRegex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|बजे)?")
    private val percentRegex = Regex("(\\d{1,3})\\s*%?")
    private val rememberRegex = Regex("(?:remember that|remember|yaad rakhna|याद रखना|save memory|note that)\\s+(.+)", RegexOption.IGNORE_CASE)
    private val reminderTaskRegex = Regex("(?:remind me to|remind me about|mujhe yaad dilana|yaad dila dena|add task|add reminder|मुझे याद दिलाना)\\s+(.+)", RegexOption.IGNORE_CASE)

    fun classify(
        rawInput: String,
        authorizedApps: List<AppPermissionEntity> = emptyList()
    ): LocalIntentMatch? {
        val text = rawInput.trim()
        if (text.isBlank()) return null
        val lower = text.lowercase(Locale.ROOT)

        // 1. Critical blocked financial / banking safeguard
        if (listOf("transfer money", "send money", "upi", "pay ", "bank transfer", "paisa bhejo", "पैसे भेजो")
                .any { it in lower }
        ) {
            return LocalIntentMatch(
                packageName = "com.android.banking",
                actionId = FridayActionCatalog.ACT_BANKING_PAYMENT,
                directReply = "For your security, I cannot execute payments or banking transfers."
            )
        }

        // 2. Memory save command
        rememberRegex.find(text)?.let { match ->
            val fact = match.groupValues[1].trim()
            if (fact.isNotBlank()) {
                return LocalIntentMatch(
                    packageName = null,
                    actionId = "save_memory",
                    memoryKey = "Saved Note",
                    memoryValue = fact,
                    directReply = "Got it, I'll remember that: $fact."
                )
            }
        }

        // 2b. Conversational Reminder / To-do capture
        reminderTaskRegex.find(text)?.let { match ->
            val taskText = match.groupValues[1].trim()
            if (taskText.isNotBlank()) {
                return LocalIntentMatch(
                    packageName = null,
                    actionId = "save_reminder",
                    noteOrReminderText = taskText,
                    directReply = "Done, I've added \"$taskText\" to your reminders so you won't miss it."
                )
            }
        }

        // 3. Unauthorized messaging / calls detection (demonstrates default-deny)
        val hasSendVerb = listOf("send message", "message ", "sms ", "call ", "phone karo", "मैसेज भेजो", "कॉल करो").any { it in lower }
        val whatsappAuthorized = authorizedApps.any { it.enabled && it.packageName == "com.whatsapp" }
        if (hasSendVerb || ("whatsapp" in lower && !whatsappAuthorized)) {
            return LocalIntentMatch(
                packageName = "com.whatsapp",
                actionId = FridayActionCatalog.ACT_SEND_MESSAGE,
                query = text
            )
        }

        // 4. Flashlight / Torch (EN / HI / Hinglish + natural darkness cues)
        if (listOf("flashlight", "flaslight", "flash light", "torch", "torchlight", "torc", "टॉर्च", "फ्लैशलाइट", "light jala", "light band", "too dark", "andhera", "अंधेरा").any { it in lower }) {
            val isOff = listOf("off", "band", "close", "stop", "बंद", "ऑफ").any { it in lower }
            val isOn = listOf("on", "jala", "chalu", "start", "turn on", "dark", "andhera", "जलाओ", "चालू", "ऑन").any { it in lower }
            return LocalIntentMatch(
                packageName = FridayActionCatalog.PKG_SYSTEM,
                actionId = when {
                    isOff -> FridayActionCatalog.ACT_FLASHLIGHT_OFF
                    isOn -> FridayActionCatalog.ACT_FLASHLIGHT_ON
                    else -> FridayActionCatalog.ACT_FLASHLIGHT_TOGGLE
                }
            )
        }

        // 5. Battery status
        if (listOf("battery", "batery", "बैटरी", "charge kitna", "charge kitni", "charging status").any { it in lower }) {
            return LocalIntentMatch(
                packageName = FridayActionCatalog.PKG_SYSTEM,
                actionId = FridayActionCatalog.ACT_BATTERY_STATUS
            )
        }

        // 6. Do Not Disturb (DND)
        if (listOf("do not disturb", "dnd", "silent mode", "डिस्टर्ब", "डीएनडी").any { it in lower }) {
            val isOff = listOf("off", "disable", "band", "hatao", "बंद", "हटाओ").any { it in lower }
            return LocalIntentMatch(
                packageName = FridayActionCatalog.PKG_SYSTEM,
                actionId = if (isOff) FridayActionCatalog.ACT_DND_OFF else FridayActionCatalog.ACT_DND_ON
            )
        }

        // 7. Brightness control
        if (listOf("brightness", "ब्राइटनेस", "screen light", "roshni").any { it in lower }) {
            val explicitPct = percentRegex.find(lower)?.groupValues?.get(1)?.toIntOrNull()
            return when {
                explicitPct != null && explicitPct in 1..100 -> LocalIntentMatch(
                    packageName = FridayActionCatalog.PKG_SYSTEM,
                    actionId = FridayActionCatalog.ACT_BRIGHTNESS_SET,
                    levelPercent = explicitPct
                )
                listOf("down", "lower", "kam", "decrease", "dim", "कम").any { it in lower } -> LocalIntentMatch(
                    packageName = FridayActionCatalog.PKG_SYSTEM,
                    actionId = FridayActionCatalog.ACT_BRIGHTNESS_DOWN
                )
                else -> LocalIntentMatch(
                    packageName = FridayActionCatalog.PKG_SYSTEM,
                    actionId = FridayActionCatalog.ACT_BRIGHTNESS_UP
                )
            }
        }

        // 8. Volume & Mute controls
        if (listOf("unmute", "अनम्यूट").any { it in lower }) {
            return LocalIntentMatch(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_VOLUME_UNMUTE)
        }
        if (listOf("mute", "म्यूट", "awaaz band", "awaz band", "awaj band", "aawaz band").any { it in lower }) {
            return LocalIntentMatch(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_VOLUME_MUTE)
        }
        if (listOf("volume", "volum", "आवाज़", "awaaz", "aawaz", "awaz", "awaj", "sound").any { it in lower }) {
            val explicitPct = percentRegex.find(lower)?.groupValues?.get(1)?.toIntOrNull()
            return when {
                explicitPct != null && explicitPct in 0..100 -> LocalIntentMatch(
                    packageName = FridayActionCatalog.PKG_SYSTEM,
                    actionId = FridayActionCatalog.ACT_VOLUME_SET,
                    levelPercent = explicitPct
                )
                listOf("down", "lower", "kam", "decrease", "quiet", "कम").any { it in lower } -> LocalIntentMatch(
                    packageName = FridayActionCatalog.PKG_SYSTEM,
                    actionId = FridayActionCatalog.ACT_VOLUME_DOWN
                )
                else -> LocalIntentMatch(
                    packageName = FridayActionCatalog.PKG_SYSTEM,
                    actionId = FridayActionCatalog.ACT_VOLUME_UP
                )
            }
        }

        // 9. Wi-Fi & Bluetooth settings shortcuts
        if (listOf("wifi", "wi-fi", "wi fi", "wyfi", "वाईफाई", "वाई-फाई").any { it in lower }) {
            return LocalIntentMatch(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_WIFI_SETTINGS)
        }
        if (listOf("bluetooth", "blutooth", "blu tooth", "ब्लूटूथ").any { it in lower }) {
            return LocalIntentMatch(FridayActionCatalog.PKG_SYSTEM, FridayActionCatalog.ACT_BLUETOOTH_SETTINGS)
        }

        // 10. Timer (EN / HI / Hinglish)
        if (listOf("timer", "टाइमर").any { it in lower }) {
            val match = timerRegex.find(lower)
            val secs = if (match != null) {
                val n = match.groupValues[1].toIntOrNull() ?: 5
                val unit = match.groupValues[2]
                when {
                    unit.startsWith("sec") || unit == "सेकंड" -> n
                    unit.startsWith("hour") || unit.startsWith("hr") || unit.startsWith("घंट") -> n * 3600
                    else -> n * 60
                }
            } else {
                300
            }
            return LocalIntentMatch(
                packageName = FridayActionCatalog.PKG_SYSTEM,
                actionId = FridayActionCatalog.ACT_SET_TIMER,
                durationSeconds = secs
            )
        }

        // 11. Alarm
        if (listOf("alarm", "अलार्म").any { it in lower }) {
            val m = alarmRegex.find(lower)
            var hour = m?.groupValues?.get(1)?.toIntOrNull() ?: 7
            val minute = m?.groupValues?.get(2)?.toIntOrNull() ?: 0
            val suffix = m?.groupValues?.get(3).orEmpty()
            if (suffix == "pm" && hour in 1..11) hour += 12
            if (suffix == "am" && hour == 12) hour = 0
            return LocalIntentMatch(
                packageName = FridayActionCatalog.PKG_SYSTEM,
                actionId = FridayActionCatalog.ACT_SET_ALARM,
                alarmHour = hour,
                alarmMinute = minute
            )
        }

        // 12. Media playback controls (Spotify / YouTube)
        val isYouTube = "youtube" in lower || "video" in lower || "यूट्यूब" in lower || "वीडियो" in lower
        val targetMediaPkg = if (isYouTube) FridayActionCatalog.PKG_YOUTUBE else FridayActionCatalog.PKG_SPOTIFY

        if (listOf("pause", "stop music", "band karo", "रोको", "पॉज़").any { it in lower }) {
            return LocalIntentMatch(targetMediaPkg, FridayActionCatalog.ACT_PAUSE)
        }
        if (listOf("next song", "next track", "next video", "skip", "agla gaana", "अगला गाना").any { it in lower }) {
            return LocalIntentMatch(targetMediaPkg, FridayActionCatalog.ACT_NEXT)
        }
        if (listOf("previous song", "previous track", "pichla gaana", "पिछला गाना").any { it in lower }) {
            return LocalIntentMatch(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_PREV)
        }
        if (listOf("resume music", "resume playback", "play music", "gaana chalao", "गाना चलाओ").any { it in lower }) {
            return LocalIntentMatch(targetMediaPkg, FridayActionCatalog.ACT_PLAY)
        }

        // 13. Spotify Open / Search
        if ("spotify" in lower || "स्पॉटिफाई" in lower) {
            val q = text
                .replace(Regex("(?i)(open spotify|play|on spotify|search|spotify par|in spotify)"), "")
                .trim()
            return if (q.isNotBlank() && ("play" in lower || "search" in lower || "chalao" in lower || "sunao" in lower)) {
                LocalIntentMatch(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_SEARCH_MUSIC, query = q)
            } else {
                LocalIntentMatch(FridayActionCatalog.PKG_SPOTIFY, FridayActionCatalog.ACT_OPEN_APP)
            }
        }

        // 14. YouTube Open / Search
        if ("youtube" in lower || "यूट्यूब" in lower) {
            val q = text
                .replace(Regex("(?i)(open youtube|search youtube|on youtube|youtube par|youtube|play|video)"), "")
                .trim()
            return if (q.isNotBlank() && ("search" in lower || "play" in lower || "dikhao" in lower || "find" in lower)) {
                LocalIntentMatch(FridayActionCatalog.PKG_YOUTUBE, FridayActionCatalog.ACT_SEARCH_VIDEO, query = q)
            } else {
                LocalIntentMatch(FridayActionCatalog.PKG_YOUTUBE, FridayActionCatalog.ACT_OPEN_APP)
            }
        }

        // 15. Google Maps Navigation / Search
        if (listOf("navigate to", "directions to", "take me to", "rasta batao", "google maps", "maps par", "open maps", "मैप्स").any { it in lower }) {
            if ("exit navigation" in lower || "stop navigation" in lower || "navigation band" in lower) {
                return LocalIntentMatch(FridayActionCatalog.PKG_MAPS, FridayActionCatalog.ACT_EXIT_NAV)
            }
            val q = text
                .replace(Regex("(?i)(navigate to|directions to|take me to|rasta batao|open google maps|google maps|open maps|search on maps|maps par|search)"), "")
                .trim()
            return when {
                q.isBlank() -> LocalIntentMatch(FridayActionCatalog.PKG_MAPS, FridayActionCatalog.ACT_OPEN_APP)
                listOf("navigate", "directions", "take me", "rasta").any { it in lower } ->
                    LocalIntentMatch(FridayActionCatalog.PKG_MAPS, FridayActionCatalog.ACT_NAVIGATE, query = q)
                else -> LocalIntentMatch(FridayActionCatalog.PKG_MAPS, FridayActionCatalog.ACT_SEARCH_PLACE, query = q)
            }
        }

        // 16. Gallery / Photos search & open (EN / HI / Hinglish + STT phonetic variants)
        val galleryKeywords = listOf("gallery", "galery", "gellary", "galry", "google photos", "photos", "photoes", "photo", "poto", "pictures", "pics", "गैलरी", "फोटो", "तस्वीरें")
        val galleryVerbs = listOf("open", "find", "search", "show", "look for", "kholo", "dhundo", "dhundho", "khojo", "dikhao", "nikalo", "mein", "me ", "खोलो", "ढूंढो", "दिखाओ")
        if (galleryKeywords.any { it in lower } && galleryVerbs.any { it in lower }) {
            val authorizedGallery = authorizedApps.firstOrNull {
                it.enabled && FridayActionCatalog.isGalleryApp(it.packageName, it.displayName)
            }
            val cleanedQuery = extractGalleryQuery(text)
            val targetPkg = authorizedGallery?.packageName ?: FridayActionCatalog.PKG_GOOGLE_PHOTOS
            return if (cleanedQuery.isNotBlank()) {
                LocalIntentMatch(targetPkg, FridayActionCatalog.ACT_FIND_PHOTOS, query = cleanedQuery)
            } else {
                LocalIntentMatch(targetPkg, FridayActionCatalog.ACT_OPEN_APP)
            }
        }

        // 17. Camera voice triggers (Take photo, record video, open camera)
        val cameraKeywords = listOf("camera", "kamera", "photo khicho", "take photo", "take a picture", "snap photo", "record video", "video record", "कैमरा", "फोटो खींचो")
        if (cameraKeywords.any { it in lower }) {
            val authorizedCamera = authorizedApps.firstOrNull {
                it.enabled && FridayActionCatalog.isCameraApp(it.packageName, it.displayName)
            }
            val targetPkg = authorizedCamera?.packageName ?: FridayActionCatalog.PKG_CAMERA
            val isVideo = listOf("record video", "video record").any { it in lower }
            val isPhoto = listOf("take photo", "photo khicho", "take a picture", "snap photo", "picture").any { it in lower }
            return when {
                isVideo -> LocalIntentMatch(targetPkg, FridayActionCatalog.ACT_RECORD_VIDEO)
                isPhoto -> LocalIntentMatch(targetPkg, FridayActionCatalog.ACT_TAKE_PHOTO)
                else -> LocalIntentMatch(targetPkg, FridayActionCatalog.ACT_OPEN_APP)
            }
        }

        // 18. Messaging voice triggers (Send message, text, sms)
        val messageKeywords = listOf("send message", "send a message", "draft message", "text message", "send sms", "संदेश", "मैसेज")
        if (messageKeywords.any { it in lower }) {
            val authorizedMessaging = authorizedApps.firstOrNull {
                it.enabled && FridayActionCatalog.isMessagingApp(it.packageName, it.displayName)
            }
            val targetPkg = authorizedMessaging?.packageName ?: FridayActionCatalog.PKG_MESSAGING
            val cleanMsg = text.replace(Regex("(?i)\\b(please|send|a|message|draft|text|sms|to|saying|that|bhejo|likho)\\b"), " ")
                .replace(Regex("\\s+"), " ").trim()
            return LocalIntentMatch(targetPkg, FridayActionCatalog.ACT_DRAFT_MESSAGE, query = cleanMsg)
        }

        // 19. Dynamic matching for ANY other user-authorized installed app
        val customApps = authorizedApps
            .filter { it.enabled && it.packageName !in FridayActionCatalog.corePackageNames }
            .sortedByDescending { it.displayName.length }
        for (app in customApps) {
            val appNameLower = app.displayName.trim().lowercase(Locale.ROOT)
            if (appNameLower.length < 2) continue
            val nameRegex = Regex("\\b${Regex.escape(appNameLower)}\\b", RegexOption.IGNORE_CASE)
            if (nameRegex.containsMatchIn(text)) {
                val isSearchIntent = listOf("search", "find", "look for", "dhundo", "dhundho", "khojo", "dikhao", "mein", "in ").any { it in lower }
                val isOpenIntent = listOf("open", "launch", "start", "kholo", "chalao", "खोलो").any { it in lower }
                if (isSearchIntent || isOpenIntent || lower == appNameLower) {
                    val extracted = extractGenericAppQuery(text, app.displayName)
                    return when {
                        isSearchIntent && extracted.isNotBlank() && FridayActionCatalog.isGalleryApp(app.packageName, app.displayName) ->
                            LocalIntentMatch(app.packageName, FridayActionCatalog.ACT_FIND_PHOTOS, query = extracted)
                        isSearchIntent && extracted.isNotBlank() ->
                            LocalIntentMatch(app.packageName, FridayActionCatalog.ACT_SEARCH_IN_APP, query = extracted)
                        else ->
                            LocalIntentMatch(app.packageName, FridayActionCatalog.ACT_OPEN_APP)
                    }
                }
            }
        }

        // 20. Quick greetings / warm human-like local-only replies
        if (lower in setOf("hi", "hello", "hey", "hey friday", "namaste", "नमस्ते", "hello friday", "hi friday", "good morning", "good evening", "good night")) {
            val reply = when {
                "morning" in lower -> "Good morning! Hope your day's off to a great start. What's on our radar?"
                "evening" in lower -> "Hey there, good evening! How was your day?"
                "night" in lower -> "Good night! Let me know if you want an alarm set or Do Not Disturb turned on."
                "namaste" in lower || "नमस्ते" in lower -> "Namaste! Main bilkul ready hoon. Batayein, aaj kya help chahiye?"
                else -> "Hey! I'm right here and listening. What's on your mind?"
            }
            return LocalIntentMatch(
                packageName = null,
                actionId = "local_greeting",
                directReply = reply
            )
        }

        return null
    }

    private fun extractGalleryQuery(raw: String): String {
        return raw
            .replace(
                Regex(
                    "(?i)\\b(please|open|launch|go to|check|and|in|on|my|the|from|google photos|photos|photoes|photo|poto|gallery|galery|gellary|galry|pictures|pics|find|search|for|show|me|look|of|kholo|aur|mein|me|ke|ki|ka|dhundo|dhundho|khojo|dikhao|nikalo)\\b"
                ),
                " "
            )
            .replace(Regex("(गैलरी|फोटो|तस्वीरें|खोलो|ढूंढो|दिखाओ|और|में|के|की)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractGenericAppQuery(raw: String, appDisplayName: String): String {
        val escapedName = Regex.escape(appDisplayName.trim())
        return raw
            .replace(Regex("(?i)\\b$escapedName\\b"), " ")
            .replace(
                Regex("(?i)\\b(please|open|launch|start|and|in|on|my|the|find|search|for|look|show|me|kholo|chalao|aur|mein|dhundo|dhundho|khojo|dikhao)\\b"),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
