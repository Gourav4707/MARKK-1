package com.example.domain.model

import com.example.data.db.PermissionAuditEntity
import com.example.data.db.TaskHistoryEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class DailyActivityBucket(
    val dayLabel: String,
    val fullDateLabel: String,
    val dayKey: String,
    val successCount: Int,
    val failedOrDeniedCount: Int,
    val lockedOrCancelledCount: Int
) {
    val total: Int get() = successCount + failedOrDeniedCount + lockedOrCancelledCount
}

data class AppUsageSlice(
    val packageName: String,
    val displayName: String,
    val count: Int,
    val shareFraction: Float
)

data class ExecutionAnalyticsSummary(
    val totalCommands: Int,
    val successCount: Int,
    val deniedCount: Int,
    val failedCount: Int,
    val lockedCount: Int,
    val cancelledCount: Int,
    val successRatePercent: Int,
    val totalAuditEvents: Int,
    val deniedAuditEvents: Int,
    val dailyActivity: List<DailyActivityBucket>,
    val appUsage: List<AppUsageSlice>
) {
    val blockedOrFailedCount: Int get() = deniedCount + failedCount
}

/**
 * Pure Kotlin aggregator computing FRIDAY execution success rates and daily activity logs
 * directly from persisted Room task history and permission audit entries.
 */
object FridayAnalyticsCalculator {

    fun compute(
        tasks: List<TaskHistoryEntity>,
        auditLog: List<PermissionAuditEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        days: Int = 7
    ): ExecutionAnalyticsSummary {
        val safeDays = days.coerceIn(1, 30)
        val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val shortDayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val fullDateFmt = SimpleDateFormat("MMM dd", Locale.getDefault())

        var success = 0
        var denied = 0
        var failed = 0
        var locked = 0
        var cancelled = 0

        val bucketCounts = LinkedHashMap<String, Triple<Int, Int, Int>>() // success, fail/denied, locked/cancel
        val bucketLabels = LinkedHashMap<String, Pair<String, String>>()

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
        }

        for (i in 0 until safeDays) {
            val d = cal.time
            val key = dayKeyFmt.format(d)
            bucketCounts[key] = Triple(0, 0, 0)
            bucketLabels[key] = shortDayFmt.format(d).uppercase(Locale.getDefault()).take(3) to fullDateFmt.format(d)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val appCounts = mutableMapOf<String, Int>()

        for (task in tasks) {
            when (task.outcome) {
                "SUCCESS" -> success++
                "DENIED" -> denied++
                "FAILED" -> failed++
                "LOCKED" -> locked++
                "CANCELLED" -> cancelled++
                else -> failed++
            }
            appCounts[task.targetPackage] = (appCounts[task.targetPackage] ?: 0) + 1

            val key = dayKeyFmt.format(java.util.Date(task.timestamp))
            val cur = bucketCounts[key]
            if (cur != null) {
                bucketCounts[key] = when (task.outcome) {
                    "SUCCESS" -> cur.copy(first = cur.first + 1)
                    "DENIED", "FAILED" -> cur.copy(second = cur.second + 1)
                    else -> cur.copy(third = cur.third + 1)
                }
            }
        }

        val total = tasks.size
        val ratePct = if (total == 0) 0 else ((success * 100f) / total).toInt().coerceIn(0, 100)

        val dailyBuckets = bucketCounts.map { (key, triple) ->
            val labels = bucketLabels[key] ?: (key to key)
            DailyActivityBucket(
                dayLabel = labels.first,
                fullDateLabel = labels.second,
                dayKey = key,
                successCount = triple.first,
                failedOrDeniedCount = triple.second,
                lockedOrCancelledCount = triple.third
            )
        }

        val appUsage = appCounts.entries
            .sortedByDescending { it.value }
            .map { (pkg, count) ->
                AppUsageSlice(
                    packageName = pkg,
                    displayName = FridayActionCatalog.displayNameByPackage[pkg] ?: pkg.substringAfterLast('.'),
                    count = count,
                    shareFraction = if (total == 0) 0f else count.toFloat() / total.toFloat()
                )
            }

        val deniedAudit = auditLog.count { "DENIED" in it.event || "REVOKED" in it.event }

        return ExecutionAnalyticsSummary(
            totalCommands = total,
            successCount = success,
            deniedCount = denied,
            failedCount = failed,
            lockedCount = locked,
            cancelledCount = cancelled,
            successRatePercent = ratePct,
            totalAuditEvents = auditLog.size,
            deniedAuditEvents = deniedAudit,
            dailyActivity = dailyBuckets,
            appUsage = appUsage
        )
    }
}
