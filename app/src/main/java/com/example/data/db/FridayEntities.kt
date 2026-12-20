package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "app_permissions")
data class AppPermissionEntity(
    @PrimaryKey val packageName: String,
    val displayName: String,
    val enabled: Boolean,
    val lockedModeEnabled: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "action_permissions",
    indices = [Index(value = ["packageName", "actionId"], unique = true)]
)
data class ActionPermissionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val packageName: String,
    val actionId: String,
    val displayName: String,
    val description: String,
    val riskLevel: String,
    val enabled: Boolean,
    val allowedWhenLocked: Boolean,
    val requiresConfirmation: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "permission_audit")
data class PermissionAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val packageName: String,
    val actionId: String,
    val event: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val category: String,
    val title: String,
    val content: String,
    val approvedByUser: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val role: String, // "user" or "model" or "system"
    val text: String,
    val languageTag: String = "en-IN",
    val modelUsed: String = "",
    val isOffline: Boolean = false,
    val isError: Boolean = false,
    val imageUri: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_history")
data class TaskHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val commandText: String,
    val targetPackage: String,
    val actionId: String,
    val riskLevel: String,
    val outcome: String, // "SUCCESS", "DENIED", "FAILED", "LOCKED", "CANCELLED"
    val reason: String,
    val deviceLocked: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "reminder_tasks")
data class ReminderTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val kind: String, // "TASK", "REMINDER", "NOTE"
    val completed: Boolean = false,
    val dueAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
