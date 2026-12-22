package com.example.ui.navigation

object FridayRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME_VOICE = "home_voice"
    const val CHAT = "chat"
    const val COMMAND_CENTER = "command_center"
    const val MEMORY = "memory"
    const val ACCESS_CONTROL = "access_control"
    const val APP_PERMISSIONS = "app_permissions"
    const val ACTION_PERMISSIONS = "action_permissions/{packageName}"
    const val LOCKED_MODE = "locked_mode"
    const val VOICE_SETTINGS = "voice_settings"
    const val AI_MODEL_SETTINGS = "ai_model_settings"
    const val VISION = "vision"
    const val TASK_HISTORY = "task_history"
    const val PRIVACY_SETTINGS = "privacy_settings"
    const val APP_CONTROL_MATRIX = "app_control_matrix"

    fun actionPermissionsRoute(packageName: String): String =
        "action_permissions/$packageName"
}
