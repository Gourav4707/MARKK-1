package com.example.execution

import android.app.NotificationManager
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.domain.model.ActionExecutionResult
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.InstalledAppInfo
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Executes ONLY verified, supported Android Intents, deep links, MediaSession key events,
 * and standard public hardware/system APIs (Torch, Battery, Volume, Brightness, DND, Quick Panels).
 * Never uses private/hidden APIs and never fakes success if permissions or hardware are missing.
 */
class AndroidActionEngine(private val context: Context) {

    @Volatile
    private var torchEnabled: Boolean = false

    fun isAppInstalled(packageName: String): Boolean {
        if (packageName == FridayActionCatalog.PKG_SYSTEM) return true
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun listInstalledLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        return resolved
            .asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault(pkg)
                InstalledAppInfo(
                    packageName = pkg,
                    displayName = label.ifBlank { pkg },
                    isGallery = FridayActionCatalog.isGalleryApp(pkg, label),
                    isCamera = FridayActionCatalog.isCameraApp(pkg, label),
                    isMessaging = FridayActionCatalog.isMessagingApp(pkg, label)
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.isGallery || it.isCamera || it.isMessaging }
                    .thenBy { it.displayName.lowercase() }
            )
            .toList()
    }

    fun execute(
        packageName: String,
        actionId: String,
        query: String = "",
        durationSeconds: Int? = null,
        alarmHour: Int? = null,
        alarmMinute: Int? = null,
        levelPercent: Int? = null,
        isDeviceLocked: Boolean = false
    ): ActionExecutionResult {
        return try {
            when (packageName) {
                FridayActionCatalog.PKG_SPOTIFY -> executeSpotify(actionId, query, isDeviceLocked)
                FridayActionCatalog.PKG_YOUTUBE -> executeYouTube(actionId, query, isDeviceLocked)
                FridayActionCatalog.PKG_MAPS -> executeMaps(actionId, query, isDeviceLocked)
                FridayActionCatalog.PKG_SYSTEM -> executeSystemAction(
                    actionId = actionId,
                    label = query,
                    durationSeconds = durationSeconds,
                    alarmHour = alarmHour,
                    alarmMinute = alarmMinute,
                    levelPercent = levelPercent,
                    isDeviceLocked = isDeviceLocked
                )
                else -> executeGenericAuthorizedApp(packageName, actionId, query, isDeviceLocked)
            }
        } catch (e: SecurityException) {
            ActionExecutionResult.Failed(
                reason = "Android blocked the action: ${e.localizedMessage}",
                spokenReply = "Android restricted that action for security."
            )
        } catch (e: ActivityNotFoundException) {
            ActionExecutionResult.Failed(
                reason = "No compatible handler installed on this device.",
                spokenReply = "I couldn't find the required app on this phone."
            )
        } catch (e: Exception) {
            ActionExecutionResult.Failed(
                reason = e.localizedMessage ?: "Execution error",
                spokenReply = "Action failed due to a system error."
            )
        }
    }

    private fun executeSpotify(actionId: String, query: String, isDeviceLocked: Boolean): ActionExecutionResult {
        if (actionId in listOf(
                FridayActionCatalog.ACT_PLAY,
                FridayActionCatalog.ACT_PAUSE,
                FridayActionCatalog.ACT_NEXT,
                FridayActionCatalog.ACT_PREV
            )
        ) {
            val keyCode = when (actionId) {
                FridayActionCatalog.ACT_PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
                FridayActionCatalog.ACT_PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
                FridayActionCatalog.ACT_NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
                FridayActionCatalog.ACT_PREV -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                else -> return ActionExecutionResult.Failed("Unsupported media key", "Unsupported media command.")
            }
            val dispatched = dispatchMediaKey(keyCode)
            val actionLabel = when (actionId) {
                FridayActionCatalog.ACT_PLAY -> "Play"
                FridayActionCatalog.ACT_PAUSE -> "Pause"
                FridayActionCatalog.ACT_NEXT -> "Next track"
                else -> "Previous track"
            }
            return if (dispatched) {
                ActionExecutionResult.Success(
                    message = "Sent '$actionLabel' command to active media session.",
                    spokenReply = when (actionId) {
                        FridayActionCatalog.ACT_PLAY -> "Sure, resuming your music on Spotify."
                        FridayActionCatalog.ACT_PAUSE -> "Got it, pausing the music."
                        FridayActionCatalog.ACT_NEXT -> "Skipping to the next track."
                        else -> "Going back to the previous track."
                    }
                )
            } else {
                ActionExecutionResult.Failed(
                    reason = "MediaSession audio manager unavailable.",
                    spokenReply = "I couldn't find an active Spotify playback session right now."
                )
            }
        }

        if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock()

        if (!isAppInstalled(FridayActionCatalog.PKG_SPOTIFY)) {
            return ActionExecutionResult.Failed(
                reason = "Spotify is not installed on this device.",
                spokenReply = "Spotify isn't installed on this phone."
            )
        }

        return when (actionId) {
            FridayActionCatalog.ACT_OPEN_APP -> {
                val launch = context.packageManager.getLaunchIntentForPackage(FridayActionCatalog.PKG_SPOTIFY)
                    ?: return ActionExecutionResult.Failed("Spotify launch intent unavailable.", "I couldn't open Spotify.")
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                ActionExecutionResult.Success("Launched Spotify.", "Opening Spotify.")
            }
            FridayActionCatalog.ACT_SEARCH_MUSIC -> {
                val cleanQuery = query.ifBlank { "focus instrumental" }
                val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
                val uri = Uri.parse("spotify:search:$encoded")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(FridayActionCatalog.PKG_SPOTIFY)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    ActionExecutionResult.Success("Opened Spotify search for '$cleanQuery'.", "Searching Spotify for $cleanQuery.")
                } else {
                    ActionExecutionResult.Failed("Spotify search deep link not handled.", "Spotify didn't accept that search request.")
                }
            }
            else -> ActionExecutionResult.Failed("Unsupported Spotify action: $actionId", "That Spotify action isn't supported yet.")
        }
    }

    private fun executeYouTube(actionId: String, query: String, isDeviceLocked: Boolean): ActionExecutionResult {
        if (actionId in listOf(FridayActionCatalog.ACT_PLAY, FridayActionCatalog.ACT_PAUSE, FridayActionCatalog.ACT_NEXT)) {
            val keyCode = when (actionId) {
                FridayActionCatalog.ACT_PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
                FridayActionCatalog.ACT_PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
                else -> KeyEvent.KEYCODE_MEDIA_NEXT
            }
            val dispatched = dispatchMediaKey(keyCode)
            return if (dispatched) {
                ActionExecutionResult.Success(
                    message = "Sent media control to active YouTube session (subject to background playback eligibility).",
                    spokenReply = "Playback command sent."
                )
            } else {
                ActionExecutionResult.Failed(
                    reason = "No active media session responded.",
                    spokenReply = "YouTube playback session isn't active right now."
                )
            }
        }

        if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock()

        if (!isAppInstalled(FridayActionCatalog.PKG_YOUTUBE)) {
            return ActionExecutionResult.Failed(
                reason = "YouTube is not installed on this device.",
                spokenReply = "YouTube isn't installed on this phone."
            )
        }

        return when (actionId) {
            FridayActionCatalog.ACT_OPEN_APP -> {
                val launch = context.packageManager.getLaunchIntentForPackage(FridayActionCatalog.PKG_YOUTUBE)
                    ?: return ActionExecutionResult.Failed("YouTube launch intent unavailable.", "Couldn't open YouTube.")
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                ActionExecutionResult.Success("Launched YouTube.", "Opening YouTube.")
            }
            FridayActionCatalog.ACT_SEARCH_VIDEO -> {
                val cleanQuery = query.ifBlank { "latest tech news" }
                val intent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage(FridayActionCatalog.PKG_YOUTUBE)
                    putExtra("query", cleanQuery)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    ActionExecutionResult.Success("Searched YouTube for '$cleanQuery'.", "Searching YouTube for $cleanQuery.")
                } else {
                    val webUri = Uri.parse("https://www.youtube.com/results?search_query=${URLEncoder.encode(cleanQuery, "UTF-8")}")
                    val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                        setPackage(FridayActionCatalog.PKG_YOUTUBE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(webIntent)
                    ActionExecutionResult.Success("Opened YouTube results for '$cleanQuery'.", "Showing YouTube results for $cleanQuery.")
                }
            }
            else -> ActionExecutionResult.Failed("Unsupported YouTube action: $actionId", "That YouTube action isn't supported.")
        }
    }

    private fun executeMaps(actionId: String, query: String, isDeviceLocked: Boolean): ActionExecutionResult {
        if (actionId == FridayActionCatalog.ACT_EXIT_NAV) {
            return if (isDeviceLocked) {
                ActionExecutionResult.NeedsUnlock("Please unlock your phone to exit Maps navigation.")
            } else {
                val launch = context.packageManager.getLaunchIntentForPackage(FridayActionCatalog.PKG_MAPS)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    context.startActivity(launch)
                    ActionExecutionResult.Success(
                        message = "Returned to Google Maps home. Note: Android prevents silently force-stopping third-party navigation.",
                        spokenReply = "Opened Maps home. Tap exit if guidance is still active."
                    )
                } else {
                    ActionExecutionResult.Failed("Google Maps not installed.", "Google Maps isn't installed.")
                }
            }
        }

        if (!isAppInstalled(FridayActionCatalog.PKG_MAPS)) {
            return ActionExecutionResult.Failed(
                reason = "Google Maps is not installed on this device.",
                spokenReply = "Google Maps isn't installed on this phone."
            )
        }

        return when (actionId) {
            FridayActionCatalog.ACT_OPEN_APP -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock()
                val launch = context.packageManager.getLaunchIntentForPackage(FridayActionCatalog.PKG_MAPS)
                    ?: return ActionExecutionResult.Failed("Maps launch intent unavailable.", "Couldn't open Google Maps.")
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                ActionExecutionResult.Success("Launched Google Maps.", "Opening Google Maps.")
            }
            FridayActionCatalog.ACT_SEARCH_PLACE -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock()
                val q = query.ifBlank { "coffee shop near me" }
                val uri = Uri.parse("geo:0,0?q=${URLEncoder.encode(q, "UTF-8")}")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(FridayActionCatalog.PKG_MAPS)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ActionExecutionResult.Success("Searching Maps for '$q'.", "Searching Google Maps for $q.")
            }
            FridayActionCatalog.ACT_NAVIGATE -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Please unlock your phone to start Google Maps navigation.")
                val dest = query.ifBlank { "home" }
                val uri = Uri.parse("google.navigation:q=${URLEncoder.encode(dest, "UTF-8")}")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage(FridayActionCatalog.PKG_MAPS)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                ActionExecutionResult.Success("Started turn-by-turn navigation to '$dest'.", "Starting navigation to $dest.")
            }
            else -> ActionExecutionResult.Failed("Unsupported Maps action: $actionId", "That Maps action isn't supported.")
        }
    }

    private fun executeSystemAction(
        actionId: String,
        label: String,
        durationSeconds: Int?,
        alarmHour: Int?,
        alarmMinute: Int?,
        levelPercent: Int?,
        isDeviceLocked: Boolean
    ): ActionExecutionResult {
        return when (actionId) {
            FridayActionCatalog.ACT_SET_TIMER -> {
                val secs = (durationSeconds ?: 300).coerceIn(1, 86_400)
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, secs)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "FRIDAY Timer" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                val mins = secs / 60
                val display = if (mins > 0 && secs % 60 == 0) "$mins minute" else "$secs second"
                ActionExecutionResult.Success("Set $display timer.", "Timer set for $display.")
            }
            FridayActionCatalog.ACT_SET_ALARM -> {
                val hour = (alarmHour ?: 7).coerceIn(0, 23)
                val minute = (alarmMinute ?: 0).coerceIn(0, 59)
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "FRIDAY Alarm" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                val formatted = String.format("%02d:%02d", hour, minute)
                ActionExecutionResult.Success("Set alarm for $formatted.", "Alarm set for $formatted.")
            }
            FridayActionCatalog.ACT_FLASHLIGHT_ON -> setTorch(true)
            FridayActionCatalog.ACT_FLASHLIGHT_OFF -> setTorch(false)
            FridayActionCatalog.ACT_FLASHLIGHT_TOGGLE -> setTorch(!torchEnabled)
            FridayActionCatalog.ACT_BATTERY_STATUS -> readBatteryStatus()
            FridayActionCatalog.ACT_VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE, "Volume raised.")
            FridayActionCatalog.ACT_VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER, "Volume lowered.")
            FridayActionCatalog.ACT_VOLUME_MUTE -> adjustVolume(AudioManager.ADJUST_MUTE, "Media audio muted.")
            FridayActionCatalog.ACT_VOLUME_UNMUTE -> adjustVolume(AudioManager.ADJUST_UNMUTE, "Media audio unmuted.")
            FridayActionCatalog.ACT_VOLUME_SET -> setVolumePercent(levelPercent ?: 50)
            FridayActionCatalog.ACT_WIFI_SETTINGS -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to open Wi-Fi settings.")
                openWifiSettings()
            }
            FridayActionCatalog.ACT_BLUETOOTH_SETTINGS -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to open Bluetooth settings.")
                openBluetoothSettings()
            }
            FridayActionCatalog.ACT_BRIGHTNESS_UP -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to adjust brightness.")
                adjustBrightness(deltaPercent = 20)
            }
            FridayActionCatalog.ACT_BRIGHTNESS_DOWN -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to adjust brightness.")
                adjustBrightness(deltaPercent = -20)
            }
            FridayActionCatalog.ACT_BRIGHTNESS_SET -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to adjust brightness.")
                setBrightnessPercent(levelPercent ?: 60)
            }
            FridayActionCatalog.ACT_DND_ON -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to enable Do Not Disturb.")
                setDoNotDisturb(true)
            }
            FridayActionCatalog.ACT_DND_OFF -> {
                if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock("Unlock your phone to disable Do Not Disturb.")
                setDoNotDisturb(false)
            }
            else -> ActionExecutionResult.Failed("Unsupported system action: $actionId", "Unsupported system command.")
        }
    }

    private fun setTorch(enabled: Boolean): ActionExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ActionExecutionResult.Failed("CameraManager unavailable.", "Flashlight hardware is unavailable.")
        val rearFlashCameraId = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
        } ?: cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return ActionExecutionResult.Failed("No flashlight hardware detected.", "This device does not have a rear flashlight.")

        cm.setTorchMode(rearFlashCameraId, enabled)
        torchEnabled = enabled
        val msg = if (enabled) "Flashlight turned ON." else "Flashlight turned OFF."
        val spoken = if (enabled) "Turning your flashlight on now." else "Flashlight is back off."
        return ActionExecutionResult.Success(msg, spoken)
    }

    fun readBatteryTelemetry(): Pair<Int, Boolean>? {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val pct = if (level >= 0) {
            ((level * 100f) / scale).roundToInt()
        } else {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
        }
        if (pct < 0) return null
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return pct to charging
    }

    private fun readBatteryStatus(): ActionExecutionResult {
        val telemetry = readBatteryTelemetry()
            ?: return ActionExecutionResult.Failed("Unable to read battery telemetry.", "I couldn't check the battery level right now.")
        val (pct, charging) = telemetry
        val statusWord = if (charging) "charging" else "on battery"
        val msg = "Battery is at $pct% ($statusWord)."
        val spoken = when {
            charging && pct >= 95 -> "Your phone's nearly full at $pct percent and still charging."
            charging -> "You're at $pct percent right now and charging nicely."
            pct <= 18 -> "Heads up — your battery is getting low at $pct percent. You might want to plug in soon."
            else -> "You've got $pct percent battery left right now."
        }
        return ActionExecutionResult.Success(msg, spoken)
    }

    private fun adjustVolume(direction: Int, successLabel: String): ActionExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionExecutionResult.Failed("AudioManager unavailable.", "Unable to access audio controls.")
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val pct = ((cur * 100f) / max).roundToInt()
        val msg = "$successLabel Media volume: $pct%."
        val spoken = when (direction) {
            AudioManager.ADJUST_MUTE -> "Muted media audio for you."
            AudioManager.ADJUST_UNMUTE -> "Media audio is back on at $pct percent."
            else -> "Got it, media volume is now at $pct percent."
        }
        return ActionExecutionResult.Success(msg, spoken)
    }

    private fun setVolumePercent(percent: Int): ActionExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionExecutionResult.Failed("AudioManager unavailable.", "Unable to access audio controls.")
        val clamped = percent.coerceIn(0, 100)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).roundToInt()
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        val msg = "Media volume set to $clamped%."
        return ActionExecutionResult.Success(msg, "Media volume set to $clamped percent.")
    }

    private fun openWifiSettings(): ActionExecutionResult {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ActionExecutionResult.Success("Opened Wi-Fi settings panel.", "Opening Wi-Fi settings.")
        } else {
            val fallback = Intent(Settings.ACTION_WIFI_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(fallback)
            ActionExecutionResult.Success("Opened Wi-Fi settings.", "Opening Wi-Fi settings.")
        }
    }

    private fun openBluetoothSettings(): ActionExecutionResult {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return ActionExecutionResult.Success("Opened Bluetooth settings.", "Opening Bluetooth settings.")
    }

    private fun adjustBrightness(deltaPercent: Int): ActionExecutionResult {
        if (!Settings.System.canWrite(context)) {
            val grant = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(grant) }
            return ActionExecutionResult.Failed(
                reason = "Modify System Settings access required. Opened Android permission screen.",
                spokenReply = "Please enable Modify System Settings permission to adjust brightness."
            )
        }
        val currentRaw = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        val currentPct = ((currentRaw * 100f) / 255f).roundToInt()
        return setBrightnessPercent((currentPct + deltaPercent).coerceIn(5, 100))
    }

    private fun setBrightnessPercent(percent: Int): ActionExecutionResult {
        if (!Settings.System.canWrite(context)) {
            val grant = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(grant) }
            return ActionExecutionResult.Failed(
                reason = "Modify System Settings access required. Opened Android permission screen.",
                spokenReply = "Please enable Modify System Settings permission to set brightness."
            )
        }
        val clamped = percent.coerceIn(5, 100)
        val raw = ((clamped / 100f) * 255f).roundToInt().coerceIn(1, 255)
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, raw)
        val msg = "Screen brightness set to $clamped%."
        return ActionExecutionResult.Success(msg, "Screen brightness set to $clamped percent.")
    }

    private fun setDoNotDisturb(enabled: Boolean): ActionExecutionResult {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return ActionExecutionResult.Failed("NotificationManager unavailable.", "Unable to access Do Not Disturb.")
        if (!nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
            return ActionExecutionResult.Failed(
                reason = "Do Not Disturb access not granted. Opened Android policy settings.",
                spokenReply = "Please grant Do Not Disturb access for FRIDAY in Android settings."
            )
        }
        val filter = if (enabled) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        nm.setInterruptionFilter(filter)
        val msg = if (enabled) "Do Not Disturb enabled (Priority mode)." else "Do Not Disturb disabled."
        return ActionExecutionResult.Success(msg, msg)
    }

    private fun executeGenericAuthorizedApp(
        packageName: String,
        actionId: String,
        query: String,
        isDeviceLocked: Boolean
    ): ActionExecutionResult {
        if (isDeviceLocked) return ActionExecutionResult.NeedsUnlock()

        val pm = context.packageManager
        val appLabel = runCatching {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        }.getOrDefault(packageName)

        if (!isAppInstalled(packageName)) {
            return ActionExecutionResult.Failed(
                reason = "$appLabel is not installed on this device.",
                spokenReply = "$appLabel isn't installed on this phone."
            )
        }

        val cleanQuery = query.trim()

        return when (actionId) {
            FridayActionCatalog.ACT_OPEN_APP -> {
                val launch = pm.getLaunchIntentForPackage(packageName)
                    ?: return ActionExecutionResult.Failed(
                        reason = "Launch intent unavailable for $appLabel.",
                        spokenReply = "I couldn't open $appLabel."
                    )
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                ActionExecutionResult.Success("Opened $appLabel.", "Opening $appLabel.")
            }
            FridayActionCatalog.ACT_FIND_PHOTOS -> {
                if (cleanQuery.isNotBlank()) {
                    // 1. Google Photos supports HTTPS search deep links when targeted directly
                    if (packageName == FridayActionCatalog.PKG_GOOGLE_PHOTOS) {
                        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
                        val photosIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://photos.google.com/search/$encoded")).apply {
                            setPackage(packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        if (photosIntent.resolveActivity(pm) != null) {
                            context.startActivity(photosIntent)
                            return ActionExecutionResult.Success(
                                message = "Opened $appLabel searching for '$cleanQuery' photos.",
                                spokenReply = "Searching $appLabel for $cleanQuery photos."
                            )
                        }
                    }

                    // 2. Try standard Android ACTION_SEARCH intent scoped strictly to this authorized Gallery app
                    val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                        setPackage(packageName)
                        putExtra(SearchManager.QUERY, cleanQuery)
                        putExtra("query", cleanQuery)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (searchIntent.resolveActivity(pm) != null) {
                        context.startActivity(searchIntent)
                        return ActionExecutionResult.Success(
                            message = "Sent photo search '$cleanQuery' to $appLabel.",
                            spokenReply = "Searching $appLabel for $cleanQuery."
                        )
                    }
                }

                // 3. Honest fallback: open the authorized Gallery app directly without faking automatic search
                val launch = pm.getLaunchIntentForPackage(packageName)
                    ?: Intent(Intent.ACTION_VIEW).apply {
                        setPackage(packageName)
                        type = "image/*"
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }.takeIf { it.resolveActivity(pm) != null }
                    ?: return ActionExecutionResult.Failed(
                        reason = "Couldn't launch $appLabel.",
                        spokenReply = "I couldn't open $appLabel."
                    )
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                val msg = if (cleanQuery.isNotBlank()) {
                    "Opened $appLabel. This gallery app doesn't accept external search queries, so please search for '$cleanQuery' inside it."
                } else {
                    "Opened $appLabel."
                }
                ActionExecutionResult.Success(
                    message = msg,
                    spokenReply = if (cleanQuery.isNotBlank()) "Opening $appLabel. Please search for $cleanQuery inside the app." else "Opening $appLabel.",
                    verified = cleanQuery.isBlank()
                )
            }
            FridayActionCatalog.ACT_SEARCH_IN_APP -> {
                if (cleanQuery.isNotBlank()) {
                    val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                        setPackage(packageName)
                        putExtra(SearchManager.QUERY, cleanQuery)
                        putExtra("query", cleanQuery)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (searchIntent.resolveActivity(pm) != null) {
                        context.startActivity(searchIntent)
                        return ActionExecutionResult.Success(
                            message = "Searched $appLabel for '$cleanQuery'.",
                            spokenReply = "Searching $appLabel for $cleanQuery."
                        )
                    }
                }
                val launch = pm.getLaunchIntentForPackage(packageName)
                    ?: return ActionExecutionResult.Failed(
                        reason = "Launch intent unavailable for $appLabel.",
                        spokenReply = "I couldn't open $appLabel."
                    )
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                val msg = if (cleanQuery.isNotBlank()) {
                    "Opened $appLabel. External search isn't exposed by this app, so please search for '$cleanQuery' inside it."
                } else {
                    "Opened $appLabel."
                }
                ActionExecutionResult.Success(msg, if (cleanQuery.isNotBlank()) "Opening $appLabel. Search for $cleanQuery inside." else "Opening $appLabel.")
            }
            FridayActionCatalog.ACT_TAKE_PHOTO -> {
                val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }.takeIf { it.resolveActivity(pm) != null }
                    ?: Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                        setPackage(packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }.takeIf { it.resolveActivity(pm) != null }
                    ?: pm.getLaunchIntentForPackage(packageName)
                if (cameraIntent != null) {
                    cameraIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(cameraIntent)
                    ActionExecutionResult.Success("Opened Camera ready to take photo.", "Opening Camera.")
                } else {
                    ActionExecutionResult.Failed("Couldn't launch camera for $appLabel.", "Couldn't open camera.")
                }
            }
            FridayActionCatalog.ACT_RECORD_VIDEO -> {
                val videoIntent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }.takeIf { it.resolveActivity(pm) != null }
                    ?: Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA).apply {
                        setPackage(packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }.takeIf { it.resolveActivity(pm) != null }
                    ?: pm.getLaunchIntentForPackage(packageName)
                if (videoIntent != null) {
                    videoIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(videoIntent)
                    ActionExecutionResult.Success("Opened Camera in video mode.", "Opening video camera.")
                } else {
                    ActionExecutionResult.Failed("Couldn't launch video camera for $appLabel.", "Couldn't open video camera.")
                }
            }
            FridayActionCatalog.ACT_DRAFT_MESSAGE -> {
                val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("smsto:")
                    setPackage(packageName)
                    if (cleanQuery.isNotBlank()) {
                        putExtra("sms_body", cleanQuery)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }.takeIf { it.resolveActivity(pm) != null }
                    ?: Intent(Intent.ACTION_VIEW).apply {
                        type = "vnd.android-dir/mms-sms"
                        setPackage(packageName)
                        if (cleanQuery.isNotBlank()) {
                            putExtra("sms_body", cleanQuery)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }.takeIf { it.resolveActivity(pm) != null }
                    ?: pm.getLaunchIntentForPackage(packageName)
                if (smsIntent != null) {
                    smsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(smsIntent)
                    val msg = if (cleanQuery.isNotBlank()) "Drafted message in $appLabel: '$cleanQuery'." else "Opened $appLabel compose screen."
                    ActionExecutionResult.Success(msg, msg)
                } else {
                    ActionExecutionResult.Failed("Couldn't open message composer for $appLabel.", "Couldn't open message composer.")
                }
            }
            else -> ActionExecutionResult.Failed(
                reason = "Action '$actionId' is not supported for $appLabel.",
                spokenReply = "That action isn't supported for $appLabel."
            )
        }
    }

    private fun dispatchMediaKey(keyCode: Int): Boolean {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            true
        } catch (_: Exception) {
            false
        }
    }
}
