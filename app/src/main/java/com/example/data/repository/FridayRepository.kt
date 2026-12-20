package com.example.data.repository

import com.example.data.db.ActionPermissionEntity
import com.example.data.db.AppPermissionEntity
import com.example.data.db.ChatDao
import com.example.data.db.ChatMessageEntity
import com.example.data.db.MemoryDao
import com.example.data.db.MemoryEntity
import com.example.data.db.PermissionAuditEntity
import com.example.data.db.PermissionDao
import com.example.data.db.ReminderTaskDao
import com.example.data.db.ReminderTaskEntity
import com.example.data.db.TaskHistoryDao
import com.example.data.db.TaskHistoryEntity
import com.example.domain.model.FridayActionCatalog
import kotlinx.coroutines.flow.Flow

class FridayRepository(
    private val permissionDao: PermissionDao,
    private val memoryDao: MemoryDao,
    private val chatDao: ChatDao,
    private val taskHistoryDao: TaskHistoryDao,
    private val reminderTaskDao: ReminderTaskDao
) {
    // Permissions
    val appPermissions: Flow<List<AppPermissionEntity>> = permissionDao.observeAllAppPermissions()
    val allActionPermissions: Flow<List<ActionPermissionEntity>> = permissionDao.observeAllActionPermissions()
    val auditLog: Flow<List<PermissionAuditEntity>> = permissionDao.observeAuditLog()

    fun observeActionsForApp(packageName: String): Flow<List<ActionPermissionEntity>> =
        permissionDao.observeActionsForApp(packageName)

    suspend fun getAppPermission(packageName: String): AppPermissionEntity? =
        permissionDao.getAppPermission(packageName)

    suspend fun getActionPermission(packageName: String, actionId: String): ActionPermissionEntity? =
        permissionDao.getActionPermission(packageName, actionId)

    suspend fun setAppAccess(packageName: String, displayName: String, enabled: Boolean, lockedModeEnabled: Boolean) {
        permissionDao.upsertAppPermission(
            AppPermissionEntity(
                packageName = packageName,
                displayName = displayName,
                enabled = enabled,
                lockedModeEnabled = if (enabled) lockedModeEnabled else false,
                updatedAt = System.currentTimeMillis()
            )
        )
        permissionDao.insertAudit(
            PermissionAuditEntity(
                packageName = packageName,
                actionId = "APP_ACCESS",
                event = if (enabled) "ENABLED" else "REVOKED",
                detail = "$displayName app access=${enabled}, lockedMode=${if (enabled) lockedModeEnabled else false}"
            )
        )
    }

    suspend fun setActionAccess(entity: ActionPermissionEntity) {
        permissionDao.upsertActionPermission(entity.copy(updatedAt = System.currentTimeMillis()))
        permissionDao.insertAudit(
            PermissionAuditEntity(
                packageName = entity.packageName,
                actionId = entity.actionId,
                event = if (entity.enabled) "ACTION_UPDATED" else "ACTION_REVOKED",
                detail = "${entity.displayName}: enabled=${entity.enabled}, locked=${entity.allowedWhenLocked}, confirm=${entity.requiresConfirmation}"
            )
        )
    }

    suspend fun revokeAppCompletely(packageName: String, displayName: String) {
        permissionDao.revokeApp(packageName)
        permissionDao.revokeAllActionsForApp(packageName)
        permissionDao.insertAudit(
            PermissionAuditEntity(
                packageName = packageName,
                actionId = "ALL_ACTIONS",
                event = "REVOKED_ALL",
                detail = "All app, action, and locked-mode permissions revoked for $displayName"
            )
        )
    }

    suspend fun authorizeInstalledApp(packageName: String, displayName: String) {
        val now = System.currentTimeMillis()
        permissionDao.upsertAppPermission(
            AppPermissionEntity(
                packageName = packageName,
                displayName = displayName,
                enabled = true,
                lockedModeEnabled = false,
                updatedAt = now
            )
        )
        val actions = FridayActionCatalog.buildDefaultActionsForInstalledApp(packageName, displayName).map { spec ->
            ActionPermissionEntity(
                packageName = packageName,
                actionId = spec.actionId,
                displayName = spec.displayName,
                description = spec.description,
                riskLevel = spec.riskLevel.name,
                enabled = spec.defaultEnabled,
                allowedWhenLocked = spec.defaultAllowedWhenLocked,
                requiresConfirmation = spec.defaultRequiresConfirmation,
                updatedAt = now
            )
        }
        permissionDao.insertActionPermissionsIfMissing(actions)
        permissionDao.insertAudit(
            PermissionAuditEntity(
                packageName = packageName,
                actionId = "APP_ACCESS",
                event = "AUTHORIZED_CUSTOM",
                detail = "User authorized $displayName ($packageName) with ${actions.size} actions (locked mode OFF by default)"
            )
        )
    }

    suspend fun removeCustomAppPermission(packageName: String, displayName: String) {
        if (packageName in FridayActionCatalog.corePackageNames) return
        permissionDao.deleteActionsForApp(packageName)
        permissionDao.deleteAppPermission(packageName)
        permissionDao.insertAudit(
            PermissionAuditEntity(
                packageName = packageName,
                actionId = "APP_ACCESS",
                event = "REMOVED_CUSTOM",
                detail = "Removed $displayName ($packageName) from authorized registry"
            )
        )
    }

    suspend fun recordPermissionEvent(packageName: String, actionId: String, event: String, detail: String) {
        permissionDao.insertAudit(
            PermissionAuditEntity(
                packageName = packageName,
                actionId = actionId,
                event = event,
                detail = detail
            )
        )
    }

    suspend fun clearAuditLog() = permissionDao.clearAuditLog()

    // Memories
    val memories: Flow<List<MemoryEntity>> = memoryDao.observeAll()
    fun searchMemories(query: String): Flow<List<MemoryEntity>> = memoryDao.search(query)
    suspend fun getApprovedContextMemories(): List<MemoryEntity> = memoryDao.getApprovedContextMemories()
    suspend fun saveMemory(memory: MemoryEntity) = memoryDao.upsert(memory.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteMemory(id: Int) = memoryDao.deleteById(id)
    suspend fun clearMemories() = memoryDao.clearAll()

    // Chat
    val messages: Flow<List<ChatMessageEntity>> = chatDao.observeMessages()
    suspend fun getRecentMessages(limit: Int = 12): List<ChatMessageEntity> = chatDao.getRecentMessages(limit).reversed()
    suspend fun addMessage(message: ChatMessageEntity) = chatDao.insert(message)
    suspend fun clearChat() = chatDao.clearAll()

    // Task History
    val taskHistory: Flow<List<TaskHistoryEntity>> = taskHistoryDao.observeAll()
    suspend fun recordTask(entity: TaskHistoryEntity) = taskHistoryDao.insert(entity)
    suspend fun clearTaskHistory() = taskHistoryDao.clearAll()

    // Reminders / Tasks / Notes
    val reminderTasks: Flow<List<ReminderTaskEntity>> = reminderTaskDao.observeAll()
    suspend fun saveReminderTask(entity: ReminderTaskEntity) = reminderTaskDao.upsert(entity)
    suspend fun toggleReminderCompleted(id: Int, completed: Boolean) = reminderTaskDao.setCompleted(id, completed)
    suspend fun deleteReminderTask(id: Int) = reminderTaskDao.deleteById(id)
}
