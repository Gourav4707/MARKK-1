package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.FridayActionCatalog

@Database(
    entities = [
        AppPermissionEntity::class,
        ActionPermissionEntity::class,
        PermissionAuditEntity::class,
        MemoryEntity::class,
        ChatMessageEntity::class,
        TaskHistoryEntity::class,
        ReminderTaskEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FridayDatabase : RoomDatabase() {
    abstract fun permissionDao(): PermissionDao
    abstract fun memoryDao(): MemoryDao
    abstract fun chatDao(): ChatDao
    abstract fun taskHistoryDao(): TaskHistoryDao
    abstract fun reminderTaskDao(): ReminderTaskDao

    suspend fun ensureDefaultPoliciesSeeded() {
        val permDao = permissionDao()
        val apps = FridayActionCatalog.initialAllowlist.map { spec ->
            AppPermissionEntity(
                packageName = spec.packageName,
                displayName = spec.displayName,
                enabled = spec.defaultEnabled,
                lockedModeEnabled = spec.defaultLockedEnabled
            )
        }
        permDao.insertAppPermissionsIfMissing(apps)

        val actions = FridayActionCatalog.initialAllowlist.flatMap { spec ->
            spec.actions.map { action ->
                ActionPermissionEntity(
                    packageName = spec.packageName,
                    actionId = action.actionId,
                    displayName = action.displayName,
                    description = action.description,
                    riskLevel = action.riskLevel.name,
                    enabled = action.defaultEnabled,
                    allowedWhenLocked = action.defaultAllowedWhenLocked,
                    requiresConfirmation = action.defaultRequiresConfirmation
                )
            }
        }
        permDao.insertActionPermissionsIfMissing(actions)
    }

    companion object {
        @Volatile
        private var INSTANCE: FridayDatabase? = null

        fun getInstance(context: Context): FridayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FridayDatabase::class.java,
                    "friday_ai.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
