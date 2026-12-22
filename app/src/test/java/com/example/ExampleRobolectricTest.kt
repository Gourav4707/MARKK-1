package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.FridayAutomationCatalog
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
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `verify automation catalog rules and presets integrity`() {
    val rules = FridayAutomationCatalog.defaultRules
    assertTrue("Expected multiple automation rules", rules.size >= 5)
    assertTrue("All rule IDs should be unique", rules.map { it.ruleId }.distinct().size == rules.size)

    val active = FridayAutomationCatalog.defaultActiveRuleIds
    val all = FridayAutomationCatalog.allRuleIds
    assertTrue("Default active rule IDs must be a subset of all rules", all.containsAll(active))
  }

  @Test
  fun `verify camera gallery and messaging categorization`() {
    assertTrue(FridayActionCatalog.isCameraApp("com.google.android.GoogleCamera", "Camera"))
    assertTrue(FridayActionCatalog.isGalleryApp("com.google.android.apps.photos", "Google Photos"))
    assertTrue(FridayActionCatalog.isMessagingApp("com.google.android.apps.messaging", "Messages"))

    assertFalse(FridayActionCatalog.isCameraApp("com.spotify.music", "Spotify"))
    assertFalse(FridayActionCatalog.isMessagingApp("com.google.android.apps.maps", "Maps"))

    val cameraActions = FridayActionCatalog.buildDefaultActionsForInstalledApp("com.android.camera2", "Camera")
    assertTrue(cameraActions.any { it.actionId == FridayActionCatalog.ACT_TAKE_PHOTO })
    assertTrue(cameraActions.any { it.actionId == FridayActionCatalog.ACT_RECORD_VIDEO })

    val messagingActions = FridayActionCatalog.buildDefaultActionsForInstalledApp("com.google.android.apps.messaging", "Messages")
    assertTrue(messagingActions.any { it.actionId == FridayActionCatalog.ACT_DRAFT_MESSAGE })
  }

  @Test
  fun `verify wake phrase matcher supports hey friday, friday, friday sun, and hindi variants`() {
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("hey friday")))
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("friday")))
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("friday sun")))
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("sun friday")))
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("suno friday")))
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("सुनो फ्राइडे")))
    assertNotNull(WakePhraseMatcher.extractWakeMatch(listOf("फ्राइडे")))

    val inline = WakePhraseMatcher.extractWakeMatch(listOf("friday sun open spotify"))
    assertNotNull(inline)
    assertEquals("open spotify", inline?.inlineCommand)

    assertNull(WakePhraseMatcher.extractWakeMatch(listOf("hello world how are you")))
  }
}

