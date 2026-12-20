package com.example.security

import android.app.KeyguardManager
import android.content.Context
import com.example.data.repository.FridayRepository
import com.example.domain.model.ActionEvaluationResult
import com.example.domain.model.FridayActionCatalog
import com.example.domain.model.RiskLevel

interface PermissionDataSource {
    suspend fun getAppAccess(packageName: String): AppAccessRecord?
    suspend fun getActionAccess(packageName: String, actionId: String): ActionAccessRecord?
    suspend fun logDecision(packageName: String, actionId: String, event: String, detail: String)
}

data class AppAccessRecord(
    val packageName: String,
    val displayName: String,
    val enabled: Boolean,
    val lockedModeEnabled: Boolean
)

data class ActionAccessRecord(
    val packageName: String,
    val actionId: String,
    val displayName: String,
    val riskLevel: RiskLevel,
    val enabled: Boolean,
    val allowedWhenLocked: Boolean,
    val requiresConfirmation: Boolean
)

class RoomPermissionDataSource(
    private val repository: FridayRepository
) : PermissionDataSource {
    override suspend fun getAppAccess(packageName: String): AppAccessRecord? {
        val entity = repository.getAppPermission(packageName) ?: return null
        return AppAccessRecord(
            packageName = entity.packageName,
            displayName = entity.displayName,
            enabled = entity.enabled,
            lockedModeEnabled = entity.lockedModeEnabled
        )
    }

    override suspend fun getActionAccess(packageName: String, actionId: String): ActionAccessRecord? {
        val entity = repository.getActionPermission(packageName, actionId) ?: return null
        return ActionAccessRecord(
            packageName = entity.packageName,
            actionId = entity.actionId,
            displayName = entity.displayName,
            riskLevel = runCatching { RiskLevel.valueOf(entity.riskLevel) }.getOrDefault(RiskLevel.HIGH),
            enabled = entity.enabled,
            allowedWhenLocked = entity.allowedWhenLocked,
            requiresConfirmation = entity.requiresConfirmation
        )
    }

    override suspend fun logDecision(packageName: String, actionId: String, event: String, detail: String) {
        repository.recordPermissionEvent(packageName, actionId, event, detail)
    }
}

/**
 * Central 3-Level DEFAULT-DENY Security Policy Engine:
 *   LEVEL 1: App Access
 *   LEVEL 2: Action Access
 *   LEVEL 3: Locked Device Access
 * Never bypasses Android Keyguard, biometrics, or banking protections.
 */
class PermissionEvaluator(
    private val dataSource: PermissionDataSource
) {
    suspend fun evaluate(
        packageName: String,
        actionId: String,
        isDeviceLocked: Boolean,
        lockedSafeModeEnabled: Boolean,
        requireConfirmForMedium: Boolean = false
    ): ActionEvaluationResult {
        // Hard-block critical financial/security/unauthorized sensitive actions
        if (actionId == FridayActionCatalog.ACT_BANKING_PAYMENT) {
            dataSource.logDecision(
                packageName,
                actionId,
                "HARD_DENIED",
                "FRIDAY never independently performs financial transfers or banking operations."
            )
            return ActionEvaluationResult.Denied(
                reason = "Financial and banking actions are blocked for your safety.",
                riskLevel = RiskLevel.CRITICAL
            )
        }

        // System clock timers/alarms allow fallback if DB record isn't seeded yet, while respecting explicit revocations
        if (packageName == FridayActionCatalog.PKG_SYSTEM &&
            (actionId == FridayActionCatalog.ACT_SET_TIMER || actionId == FridayActionCatalog.ACT_SET_ALARM) &&
            dataSource.getAppAccess(packageName) == null
        ) {
            if (isDeviceLocked) {
                dataSource.logDecision(packageName, actionId, "LOCKED_BLOCK", "Device locked for Clock intent.")
                return ActionEvaluationResult.RequiresUnlock()
            }
            return ActionEvaluationResult.Allowed
        }

        // LEVEL 1: App Access (Default Deny)
        val appAccess = dataSource.getAppAccess(packageName)
        if (appAccess == null) {
            dataSource.logDecision(packageName, actionId, "DENIED_UNLISTED", "App $packageName is not in allowlist.")
            return ActionEvaluationResult.Denied(
                reason = "Access denied: This app is not on FRIDAY's authorized allowlist.",
                riskLevel = RiskLevel.HIGH
            )
        }
        if (!appAccess.enabled) {
            dataSource.logDecision(packageName, actionId, "DENIED_APP", "${appAccess.displayName} access is disabled.")
            return ActionEvaluationResult.Denied(
                reason = "Access denied: FRIDAY permission for ${appAccess.displayName} is turned off.",
                riskLevel = RiskLevel.MEDIUM
            )
        }

        // LEVEL 2: Action Access (Default Deny)
        val actionAccess = dataSource.getActionAccess(packageName, actionId)
        if (actionAccess == null) {
            dataSource.logDecision(packageName, actionId, "DENIED_ACTION_MISSING", "Action $actionId not registered for ${appAccess.displayName}.")
            return ActionEvaluationResult.Denied(
                reason = "Action denied: '$actionId' is not authorized for ${appAccess.displayName}.",
                riskLevel = RiskLevel.HIGH
            )
        }
        if (!actionAccess.enabled) {
            dataSource.logDecision(packageName, actionId, "DENIED_ACTION", "${actionAccess.displayName} disabled by user.")
            return ActionEvaluationResult.Denied(
                reason = "Action denied: '${actionAccess.displayName}' is disabled in permissions.",
                riskLevel = actionAccess.riskLevel
            )
        }

        // LEVEL 3: Locked Device Access (Independent check — NEVER bypasses Android Keyguard)
        if (isDeviceLocked) {
            if (!lockedSafeModeEnabled) {
                dataSource.logDecision(packageName, actionId, "LOCKED_MODE_OFF", "Locked Safe Mode is disabled globally.")
                return ActionEvaluationResult.RequiresUnlock()
            }
            if (!appAccess.lockedModeEnabled || !actionAccess.allowedWhenLocked) {
                dataSource.logDecision(
                    packageName,
                    actionId,
                    "LOCKED_ACTION_DENIED",
                    "${actionAccess.displayName} is not allowed while locked."
                )
                return ActionEvaluationResult.RequiresUnlock()
            }
            // High/Critical actions ALWAYS require unlocking
            if (actionAccess.riskLevel == RiskLevel.HIGH || actionAccess.riskLevel == RiskLevel.CRITICAL) {
                return ActionEvaluationResult.RequiresUnlock()
            }
        }

        // Risk & Confirmation Engine
        val mustConfirm = actionAccess.requiresConfirmation ||
            actionAccess.riskLevel.requiresConfirmByDefault ||
            (requireConfirmForMedium && actionAccess.riskLevel == RiskLevel.MEDIUM)

        if (mustConfirm) {
            return ActionEvaluationResult.RequiresConfirmation(
                reason = "Confirm ${actionAccess.displayName} on ${appAccess.displayName} (${actionAccess.riskLevel.displayName} risk).",
                riskLevel = actionAccess.riskLevel
            )
        }

        return ActionEvaluationResult.Allowed
    }

    companion object {
        fun isKeyguardLocked(context: Context): Boolean {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
            return km.isKeyguardLocked || km.isDeviceLocked
        }
    }
}
