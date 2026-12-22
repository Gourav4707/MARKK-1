package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.di.configureAppCheck
import com.example.ui.FridayAppRoot
import com.example.ui.FridayViewModel
import com.example.ui.theme.FridayTheme
import com.example.voice.WakeWordForegroundService

class MainActivity : ComponentActivity() {
    private val viewModel: FridayViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (REQUIRED): Configure Firebase App Check with launch intent BEFORE setContent or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            FridayTheme(themeMode = settings.themeMode) {
                FridayAppRoot(viewModel = viewModel)
            }
        }

        handleWakeIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val settings = viewModel.settings.value
            val status = WakeWordForegroundService.status.value
            if (settings.wakeWordEnabled && (status == com.example.voice.WakeWordServiceStatus.STOPPED || status == com.example.voice.WakeWordServiceStatus.ERROR)) {
                WakeWordForegroundService.start(applicationContext)
            }
        }
    }

    private fun handleWakeIntent(intent: Intent?) {
        if (intent?.action == WakeWordForegroundService.ACTION_WAKE_TRIGGERED) {
            val triggerId = intent.getLongExtra(WakeWordForegroundService.EXTRA_TRIGGER_ID, -1L)
            val inlineCmd = intent.getStringExtra(WakeWordForegroundService.EXTRA_INLINE_COMMAND).orEmpty().trim()
            viewModel.handleWakeTrigger(triggerId, inlineCmd)
        }
    }
}
