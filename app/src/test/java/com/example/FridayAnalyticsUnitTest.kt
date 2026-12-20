package com.example

import com.example.data.db.PermissionAuditEntity
import com.example.data.db.TaskHistoryEntity
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.FridayAnalyticsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FridayAnalyticsUnitTest {

    @Test
    fun emptyLogsReturnZeroMetricsWithSevenDayBuckets() {
        val summary = FridayAnalyticsCalculator.compute(
            tasks = emptyList(),
            auditLog = emptyList(),
            days = 7
        )
        assertEquals(0, summary.totalCommands)
        assertEquals(0, summary.successRatePercent)
        assertEquals(0, summary.blockedOrFailedCount)
        assertEquals(7, summary.dailyActivity.size)
        assertTrue(summary.dailyActivity.all { it.total == 0 })
        assertTrue(summary.appUsage.isEmpty())
    }

    @Test
    fun successRateAndDailyBucketsAggregateAccurately() {
        val now = 1_760_000_000_000L
        val oneDayMs = 86_400_000L

        val tasks = listOf(
            TaskHistoryEntity(
                commandText = "Play music",
                targetPackage = FridayActionCatalog.PKG_SPOTIFY,
                actionId = FridayActionCatalog.ACT_PLAY,
                riskLevel = "LOW",
                outcome = "SUCCESS",
                reason = "OK",
                deviceLocked = false,
                timestamp = now
            ),
            TaskHistoryEntity(
                commandText = "Torch on",
                targetPackage = FridayActionCatalog.PKG_SYSTEM,
                actionId = FridayActionCatalog.ACT_FLASHLIGHT_ON,
                riskLevel = "LOW",
                outcome = "SUCCESS",
                reason = "OK",
                deviceLocked = true,
                timestamp = now
            ),
            TaskHistoryEntity(
                commandText = "Send UPI",
                targetPackage = "com.android.banking",
                actionId = FridayActionCatalog.ACT_BANKING_PAYMENT,
                riskLevel = "CRITICAL",
                outcome = "DENIED",
                reason = "Blocked",
                deviceLocked = false,
                timestamp = now - oneDayMs
            ),
            TaskHistoryEntity(
                commandText = "Open Wi-Fi",
                targetPackage = FridayActionCatalog.PKG_SYSTEM,
                actionId = FridayActionCatalog.ACT_WIFI_SETTINGS,
                riskLevel = "MEDIUM",
                outcome = "LOCKED",
                reason = "Unlock needed",
                deviceLocked = true,
                timestamp = now - 2 * oneDayMs
            )
        )

        val audits = listOf(
            PermissionAuditEntity(
                packageName = "com.android.banking",
                actionId = FridayActionCatalog.ACT_BANKING_PAYMENT,
                event = "HARD_DENIED",
                detail = "Blocked",
                timestamp = now - oneDayMs
            ),
            PermissionAuditEntity(
                packageName = FridayActionCatalog.PKG_SYSTEM,
                actionId = FridayActionCatalog.ACT_WIFI_SETTINGS,
                event = "LOCKED_BLOCK",
                detail = "Locked",
                timestamp = now - 2 * oneDayMs
            )
        )

        val summary = FridayAnalyticsCalculator.compute(
            tasks = tasks,
            auditLog = audits,
            nowMillis = now,
            days = 7
        )

        assertEquals(4, summary.totalCommands)
        assertEquals(2, summary.successCount)
        assertEquals(1, summary.deniedCount)
        assertEquals(1, summary.lockedCount)
        assertEquals(50, summary.successRatePercent)
        assertEquals(2, summary.totalAuditEvents)
        assertEquals(1, summary.deniedAuditEvents)

        // Most recent day should have 2 successful executions
        val today = summary.dailyActivity.last()
        assertEquals(2, today.successCount)
        assertEquals(2, today.total)

        // Previous day should have 1 denied execution
        val yesterday = summary.dailyActivity[summary.dailyActivity.lastIndex - 1]
        assertEquals(1, yesterday.failedOrDeniedCount)

        // Top app by command volume should be Device Controls (2 commands)
        assertEquals(FridayActionCatalog.PKG_SYSTEM, summary.appUsage.first().packageName)
        assertEquals(2, summary.appUsage.first().count)
        assertEquals(0.5f, summary.appUsage.first().shareFraction, 0.001f)
    }
}
