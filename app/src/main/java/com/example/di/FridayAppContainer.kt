package com.example.di

import android.content.Context
import com.example.ai.HybridAiEngine
import com.example.data.db.FridayDatabase
import com.example.data.preferences.FridayPreferences
import com.example.data.repository.FridayRepository
import com.example.execution.AndroidActionEngine
import com.example.security.PermissionEvaluator
import com.example.security.RoomPermissionDataSource
import com.example.voice.VoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Clean Architecture Dependency Container (manual constructor injection).
 * Note: Replaces Hilt annotation processor to guarantee deterministic compatibility with AGP 9.1.1 + Kotlin 2.4.
 */
class FridayAppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: FridayDatabase by lazy { FridayDatabase.getInstance(appContext) }
    val preferences: FridayPreferences by lazy { FridayPreferences(appContext) }

    val repository: FridayRepository by lazy {
        FridayRepository(
            permissionDao = database.permissionDao(),
            memoryDao = database.memoryDao(),
            chatDao = database.chatDao(),
            taskHistoryDao = database.taskHistoryDao(),
            reminderTaskDao = database.reminderTaskDao()
        )
    }

    val permissionEvaluator: PermissionEvaluator by lazy {
        PermissionEvaluator(RoomPermissionDataSource(repository))
    }

    val actionEngine: AndroidActionEngine by lazy { AndroidActionEngine(appContext) }
    val hybridAiEngine: HybridAiEngine by lazy { HybridAiEngine(appContext) }
    val voiceEngine: VoiceEngine by lazy { VoiceEngine(appContext) }
    val speechAudioManager: com.example.voice.FridaySpeechAudioManager by lazy { voiceEngine.audioManager }

    init {
        initScope.launch {
            database.ensureDefaultPoliciesSeeded()
        }
    }
}
