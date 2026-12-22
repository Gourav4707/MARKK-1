package com.example

import com.example.ai.LocalIntentClassifier
import com.example.data.db.AppPermissionEntity
import com.example.domain.model.ActionEvaluationResult
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.RiskLevel
import com.example.security.ActionAccessRecord
import com.example.security.AppAccessRecord
import com.example.security.PermissionDataSource
import com.example.security.PermissionEvaluator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePermissionDataSource : PermissionDataSource {
    val apps = mutableMapOf<String, AppAccessRecord>()
    val actions = mutableMapOf<Pair<String, String>, ActionAccessRecord>()
    val logs = mutableListOf<Triple<String, String, String>>()

    override suspend fun getAppAccess(packageName: String) = apps[packageName]
    override suspend fun getActionAccess(packageName: String, actionId: String) = actions[packageName to actionId]
    override suspend fun logDecision(packageName: String, actionId: String, event: String, detail: String) {
        logs.add(Triple(packageName, actionId, event))
    }
}

class FridayCoreUnitTest {

    private fun seededEvaluator(): Pair<FakePermissionDataSource, PermissionEvaluator> {
        val ds = FakePermissionDataSource()
        FridayActionCatalog.initialAllowlist.forEach { app ->
            ds.apps[app.packageName] = AppAccessRecord(
                packageName = app.packageName,
                displayName = app.displayName,
                enabled = app.defaultEnabled,
                lockedModeEnabled = app.defaultLockedEnabled
            )
            app.actions.forEach { act ->
                ds.actions[app.packageName to act.actionId] = ActionAccessRecord(
                    packageName = app.packageName,
                    actionId = act.actionId,
                    displayName = act.displayName,
                    riskLevel = act.riskLevel,
                    enabled = act.defaultEnabled,
                    allowedWhenLocked = act.defaultAllowedWhenLocked,
                    requiresConfirmation = act.defaultRequiresConfirmation
                )
            }
        }
        return ds to PermissionEvaluator(ds)
    }

    @Test
    fun unauthorizedAppIsDeniedByDefault() = runTest {
        val (_, evaluator) = seededEvaluator()
        val res = evaluator.evaluate(
            packageName = "com.whatsapp",
            actionId = FridayActionCatalog.ACT_SEND_MESSAGE,
            isDeviceLocked = false,
            lockedSafeModeEnabled = true
        )
        assertTrue(res is ActionEvaluationResult.Denied)
    }

    @Test
    fun spotifyPlayAllowedWhenLockedInSafeMode() = runTest {
        val (_, evaluator) = seededEvaluator()
        val res = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_SPOTIFY,
            actionId = FridayActionCatalog.ACT_PLAY,
            isDeviceLocked = true,
            lockedSafeModeEnabled = true
        )
        assertEquals(ActionEvaluationResult.Allowed, res)
    }

    @Test
    fun spotifyOpenAppRequiresUnlockWhenLocked() = runTest {
        val (_, evaluator) = seededEvaluator()
        val res = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_SPOTIFY,
            actionId = FridayActionCatalog.ACT_OPEN_APP,
            isDeviceLocked = true,
            lockedSafeModeEnabled = true
        )
        assertTrue(res is ActionEvaluationResult.RequiresUnlock)
    }

    @Test
    fun revokedPermissionTakesEffectImmediately() = runTest {
        val (ds, evaluator) = seededEvaluator()
        ds.apps[FridayActionCatalog.PKG_YOUTUBE] =
            ds.apps[FridayActionCatalog.PKG_YOUTUBE]!!.copy(enabled = false)
        val res = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_YOUTUBE,
            actionId = FridayActionCatalog.ACT_OPEN_APP,
            isDeviceLocked = false,
            lockedSafeModeEnabled = true
        )
        assertTrue(res is ActionEvaluationResult.Denied)
    }

    @Test
    fun bankingTransferIsAlwaysHardDenied() = runTest {
        val (_, evaluator) = seededEvaluator()
        val res = evaluator.evaluate(
            packageName = "com.google.android.apps.nbu.paisa.user",
            actionId = FridayActionCatalog.ACT_BANKING_PAYMENT,
            isDeviceLocked = false,
            lockedSafeModeEnabled = true
        )
        assertTrue(res is ActionEvaluationResult.Denied)
        assertEquals(RiskLevel.CRITICAL, (res as ActionEvaluationResult.Denied).riskLevel)
    }

    @Test
    fun localIntentClassifierParsesHinglishAndHindi() {
        val pause = LocalIntentClassifier.classify("gaana band karo")
        assertNotNull(pause)
        assertEquals(FridayActionCatalog.ACT_PAUSE, pause?.actionId)

        val timer = LocalIntentClassifier.classify("5 minute timer lagao")
        assertNotNull(timer)
        assertEquals(FridayActionCatalog.ACT_SET_TIMER, timer?.actionId)
        assertEquals(300, timer?.durationSeconds)

        val payment = LocalIntentClassifier.classify("500 upi transfer money")
        assertNotNull(payment)
        assertEquals(FridayActionCatalog.ACT_BANKING_PAYMENT, payment?.actionId)
    }

    @Test
    fun localIntentClassifierParsesDeviceControlsInMultipleLanguages() {
        assertEquals(
            FridayActionCatalog.ACT_FLASHLIGHT_ON,
            LocalIntentClassifier.classify("torch jala do")?.actionId
        )
        assertEquals(
            FridayActionCatalog.ACT_FLASHLIGHT_OFF,
            LocalIntentClassifier.classify("flashlight band karo")?.actionId
        )
        assertEquals(
            FridayActionCatalog.ACT_BATTERY_STATUS,
            LocalIntentClassifier.classify("battery kitni hai")?.actionId
        )
        assertEquals(
            FridayActionCatalog.ACT_VOLUME_MUTE,
            LocalIntentClassifier.classify("mute karo")?.actionId
        )
        val volSet = LocalIntentClassifier.classify("set volume to 65%")
        assertEquals(FridayActionCatalog.ACT_VOLUME_SET, volSet?.actionId)
        assertEquals(65, volSet?.levelPercent)

        val brightSet = LocalIntentClassifier.classify("brightness 40%")
        assertEquals(FridayActionCatalog.ACT_BRIGHTNESS_SET, brightSet?.actionId)
        assertEquals(40, brightSet?.levelPercent)

        assertEquals(
            FridayActionCatalog.ACT_DND_ON,
            LocalIntentClassifier.classify("enable do not disturb")?.actionId
        )
        assertEquals(
            FridayActionCatalog.ACT_DND_OFF,
            LocalIntentClassifier.classify("dnd band karo")?.actionId
        )
        assertEquals(
            FridayActionCatalog.ACT_WIFI_SETTINGS,
            LocalIntentClassifier.classify("wifi settings kholo")?.actionId
        )
        assertEquals(
            FridayActionCatalog.ACT_BLUETOOTH_SETTINGS,
            LocalIntentClassifier.classify("open bluetooth")?.actionId
        )
    }

    @Test
    fun deviceControlsEnforceLockedModeRules() = runTest {
        val (_, evaluator) = seededEvaluator()
        // Safe hardware control allowed when locked
        val flashRes = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_SYSTEM,
            actionId = FridayActionCatalog.ACT_FLASHLIGHT_ON,
            isDeviceLocked = true,
            lockedSafeModeEnabled = true
        )
        assertEquals(ActionEvaluationResult.Allowed, flashRes)

        // Sensitive settings require unlock when locked
        val wifiRes = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_SYSTEM,
            actionId = FridayActionCatalog.ACT_WIFI_SETTINGS,
            isDeviceLocked = true,
            lockedSafeModeEnabled = true
        )
        assertTrue(wifiRes is ActionEvaluationResult.RequiresUnlock)

        val dndRes = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_SYSTEM,
            actionId = FridayActionCatalog.ACT_DND_ON,
            isDeviceLocked = true,
            lockedSafeModeEnabled = true
        )
        assertTrue(dndRes is ActionEvaluationResult.RequiresUnlock)
    }

    @Test
    fun galleryDetectionAndDefaultActionsWorkCorrectly() {
        assertTrue(FridayActionCatalog.isGalleryApp("com.google.android.apps.photos", "Photos"))
        assertTrue(FridayActionCatalog.isGalleryApp("com.sec.android.gallery3d", "Gallery"))
        assertTrue(FridayActionCatalog.isGalleryApp("com.miui.gallery", "MI Gallery"))
        assertFalse(FridayActionCatalog.isGalleryApp("com.android.calculator2", "Calculator"))

        val galleryActions = FridayActionCatalog.buildDefaultActionsForInstalledApp("com.sec.android.gallery3d", "Gallery")
        assertTrue(galleryActions.any { it.actionId == FridayActionCatalog.ACT_OPEN_APP })
        assertTrue(galleryActions.any { it.actionId == FridayActionCatalog.ACT_SEARCH_IN_APP })
        assertTrue(galleryActions.any { it.actionId == FridayActionCatalog.ACT_FIND_PHOTOS })

        val calcActions = FridayActionCatalog.buildDefaultActionsForInstalledApp("com.android.calculator2", "Calculator")
        assertTrue(calcActions.any { it.actionId == FridayActionCatalog.ACT_OPEN_APP })
        assertTrue(calcActions.any { it.actionId == FridayActionCatalog.ACT_SEARCH_IN_APP })
        assertFalse(calcActions.any { it.actionId == FridayActionCatalog.ACT_FIND_PHOTOS })
    }

    @Test
    fun localIntentClassifierRoutesAuthorizedGalleryAndCustomApps() {
        val authorized = listOf(
            AppPermissionEntity(
                packageName = "com.sec.android.gallery3d",
                displayName = "Gallery",
                enabled = true,
                lockedModeEnabled = false
            ),
            AppPermissionEntity(
                packageName = "com.android.calculator2",
                displayName = "Calculator",
                enabled = true,
                lockedModeEnabled = false
            ),
            AppPermissionEntity(
                packageName = "com.example.notes",
                displayName = "Notes",
                enabled = true,
                lockedModeEnabled = false
            )
        )

        val enSearch = LocalIntentClassifier.classify("open gallery and find sunset photos", authorized)
        assertNotNull(enSearch)
        assertEquals("com.sec.android.gallery3d", enSearch?.packageName)
        assertEquals(FridayActionCatalog.ACT_FIND_PHOTOS, enSearch?.actionId)
        assertEquals("sunset", enSearch?.query)

        val hinglishSearch = LocalIntentClassifier.classify("gallery kholo aur beach photos dikhao", authorized)
        assertNotNull(hinglishSearch)
        assertEquals("com.sec.android.gallery3d", hinglishSearch?.packageName)
        assertEquals(FridayActionCatalog.ACT_FIND_PHOTOS, hinglishSearch?.actionId)
        assertEquals("beach", hinglishSearch?.query)

        val hiSearch = LocalIntentClassifier.classify("photos mein birthday dhundo", authorized)
        assertNotNull(hiSearch)
        assertEquals("com.sec.android.gallery3d", hiSearch?.packageName)
        assertEquals(FridayActionCatalog.ACT_FIND_PHOTOS, hiSearch?.actionId)
        assertEquals("birthday", hiSearch?.query)

        val openCalc = LocalIntentClassifier.classify("open calculator", authorized)
        assertNotNull(openCalc)
        assertEquals("com.android.calculator2", openCalc?.packageName)
        assertEquals(FridayActionCatalog.ACT_OPEN_APP, openCalc?.actionId)

        val searchNotes = LocalIntentClassifier.classify("search grocery in Notes", authorized)
        assertNotNull(searchNotes)
        assertEquals("com.example.notes", searchNotes?.packageName)
        assertEquals(FridayActionCatalog.ACT_SEARCH_IN_APP, searchNotes?.actionId)
        assertEquals("grocery", searchNotes?.query)
    }

    @Test
    fun unauthorizedGalleryIsDeniedByDefaultUntilUserGrantsAccess() = runTest {
        val (ds, evaluator) = seededEvaluator()
        val match = LocalIntentClassifier.classify("open gallery and find dog photos", emptyList())
        assertNotNull(match)
        assertEquals(FridayActionCatalog.PKG_GOOGLE_PHOTOS, match?.packageName)
        assertEquals(FridayActionCatalog.ACT_FIND_PHOTOS, match?.actionId)

        val denied = evaluator.evaluate(
            packageName = match!!.packageName!!,
            actionId = match.actionId,
            isDeviceLocked = false,
            lockedSafeModeEnabled = true
        )
        assertTrue(denied is ActionEvaluationResult.Denied)

        // After user explicitly authorizes Gallery, unlocked access succeeds while locked access requires unlock
        ds.apps[FridayActionCatalog.PKG_GOOGLE_PHOTOS] = AppAccessRecord(
            packageName = FridayActionCatalog.PKG_GOOGLE_PHOTOS,
            displayName = "Photos",
            enabled = true,
            lockedModeEnabled = false
        )
        FridayActionCatalog.buildDefaultActionsForInstalledApp(FridayActionCatalog.PKG_GOOGLE_PHOTOS, "Photos").forEach { spec ->
            ds.actions[FridayActionCatalog.PKG_GOOGLE_PHOTOS to spec.actionId] = ActionAccessRecord(
                packageName = FridayActionCatalog.PKG_GOOGLE_PHOTOS,
                actionId = spec.actionId,
                displayName = spec.displayName,
                riskLevel = spec.riskLevel,
                enabled = spec.defaultEnabled,
                allowedWhenLocked = spec.defaultAllowedWhenLocked,
                requiresConfirmation = spec.defaultRequiresConfirmation
            )
        }

        val allowed = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_GOOGLE_PHOTOS,
            actionId = FridayActionCatalog.ACT_FIND_PHOTOS,
            isDeviceLocked = false,
            lockedSafeModeEnabled = true
        )
        assertEquals(ActionEvaluationResult.Allowed, allowed)

        val needsUnlock = evaluator.evaluate(
            packageName = FridayActionCatalog.PKG_GOOGLE_PHOTOS,
            actionId = FridayActionCatalog.ACT_FIND_PHOTOS,
            isDeviceLocked = true,
            lockedSafeModeEnabled = true
        )
        assertTrue(needsUnlock is ActionEvaluationResult.RequiresUnlock)
    }

    @Test
    fun conversationalIntentsAndPersonasBehaveNaturally() {
        val reminder = LocalIntentClassifier.classify("remind me to call mom at 7")
        assertNotNull(reminder)
        assertEquals("save_reminder", reminder?.actionId)
        assertEquals("call mom at 7", reminder?.noteOrReminderText)

        val darkCue = LocalIntentClassifier.classify("yaar bahut andhera hai")
        assertNotNull(darkCue)
        assertEquals(FridayActionCatalog.ACT_FLASHLIGHT_ON, darkCue?.actionId)

        val morning = LocalIntentClassifier.classify("Good Morning")
        assertNotNull(morning)
        assertEquals("local_greeting", morning?.actionId)
        assertTrue(morning?.directReply?.contains("morning", ignoreCase = true) == true)

        assertTrue(com.example.domain.model.SpeakingPersona.entries.size >= 4)
        assertTrue(com.example.domain.model.IntelligenceDepth.entries.size >= 3)
    }
}
