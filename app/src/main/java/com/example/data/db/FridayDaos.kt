package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PermissionDao {
    @Query("SELECT * FROM app_permissions ORDER BY displayName ASC")
    fun observeAllAppPermissions(): Flow<List<AppPermissionEntity>>

    @Query("SELECT * FROM app_permissions WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppPermission(packageName: String): AppPermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppPermission(entity: AppPermissionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAppPermissionsIfMissing(entities: List<AppPermissionEntity>)

    @Query("SELECT * FROM action_permissions WHERE packageName = :packageName ORDER BY displayName ASC")
    fun observeActionsForApp(packageName: String): Flow<List<ActionPermissionEntity>>

    @Query("SELECT * FROM action_permissions ORDER BY packageName ASC, displayName ASC")
    fun observeAllActionPermissions(): Flow<List<ActionPermissionEntity>>

    @Query("SELECT * FROM action_permissions WHERE packageName = :packageName AND actionId = :actionId LIMIT 1")
    suspend fun getActionPermission(packageName: String, actionId: String): ActionPermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActionPermission(entity: ActionPermissionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertActionPermissionsIfMissing(entities: List<ActionPermissionEntity>)

    @Query("UPDATE app_permissions SET enabled = 0, lockedModeEnabled = 0, updatedAt = :now WHERE packageName = :packageName")
    suspend fun revokeApp(packageName: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE action_permissions SET enabled = 0, allowedWhenLocked = 0, updatedAt = :now WHERE packageName = :packageName")
    suspend fun revokeAllActionsForApp(packageName: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM app_permissions WHERE packageName = :packageName")
    suspend fun deleteAppPermission(packageName: String)

    @Query("DELETE FROM action_permissions WHERE packageName = :packageName")
    suspend fun deleteActionsForApp(packageName: String)

    @Insert
    suspend fun insertAudit(entity: PermissionAuditEntity)

    @Query("SELECT * FROM permission_audit ORDER BY timestamp DESC LIMIT 100")
    fun observeAuditLog(): Flow<List<PermissionAuditEntity>>

    @Query("DELETE FROM permission_audit")
    suspend fun clearAuditLog()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE approvedByUser = 1 ORDER BY updatedAt DESC LIMIT 20")
    suspend fun getApprovedContextMemories(): List<MemoryEntity>

    @Query("SELECT * FROM memories WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun search(query: String): Flow<List<MemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MemoryEntity)

    @Update
    suspend fun update(entity: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM memories")
    suspend fun clearAll()
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentMessages(limit: Int): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE text LIKE '%' || :query || '%' ORDER BY timestamp DESC")
    fun searchMessages(query: String): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insert(entity: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface TaskHistoryDao {
    @Query("SELECT * FROM task_history ORDER BY timestamp DESC LIMIT 150")
    fun observeAll(): Flow<List<TaskHistoryEntity>>

    @Insert
    suspend fun insert(entity: TaskHistoryEntity)

    @Query("DELETE FROM task_history")
    suspend fun clearAll()
}

@Dao
interface ReminderTaskDao {
    @Query("SELECT * FROM reminder_tasks ORDER BY completed ASC, createdAt DESC")
    fun observeAll(): Flow<List<ReminderTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReminderTaskEntity)

    @Query("UPDATE reminder_tasks SET completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: Int, completed: Boolean)

    @Query("DELETE FROM reminder_tasks WHERE id = :id")
    suspend fun deleteById(id: Int)
}
