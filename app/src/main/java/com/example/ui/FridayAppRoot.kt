package com.example.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.domain.model.FridayActionCatalog
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.components.LockscreenAvatarHudOverlay
import com.example.ui.navigation.FridayRoutes
import com.example.ui.screens.AccessControlHubScreen
import com.example.ui.screens.ActionPermissionsScreen
import com.example.ui.screens.AiModelSettingsScreen
import com.example.ui.screens.AppControlMatrixScreen
import com.example.ui.screens.AppPermissionsScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CommandCenterScreen
import com.example.ui.screens.HomeVoiceScreen
import com.example.ui.screens.LockedModeScreen
import com.example.ui.screens.MemoryDashboardScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PrivacySecuritySettingsScreen
import com.example.ui.screens.SettingsHubScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TaskHistoryScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.screens.VoiceSettingsScreen
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.DimLabel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.VoidNavy

private data class TopNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryTabs = listOf(
    TopNavItem(FridayRoutes.HOME_VOICE, "CORE", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    TopNavItem(FridayRoutes.CHAT, "LOG", Icons.Filled.Terminal, Icons.Outlined.Terminal),
    TopNavItem(FridayRoutes.COMMAND_CENTER, "OPS", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TopNavItem(FridayRoutes.ACCESS_CONTROL, "SEC", Icons.Filled.Security, Icons.Outlined.Security)
)

@Composable
fun FridayAppRoot(viewModel: FridayViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appPermissions by viewModel.appPermissions.collectAsStateWithLifecycle()
    val allActions by viewModel.allActionPermissions.collectAsStateWithLifecycle()
    val auditLog by viewModel.auditLog.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val taskHistory by viewModel.taskHistory.collectAsStateWithLifecycle()
    val tasks by viewModel.reminderTasks.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val statusSubtitle by viewModel.statusSubtitle.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val amplitude by viewModel.voiceAmplitude.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val streamingDraft by viewModel.streamingDraft.collectAsStateWithLifecycle()
    val wakeStatus by viewModel.wakeWordStatus.collectAsStateWithLifecycle()
    val wakeDiagnostic by viewModel.wakeWordDiagnostic.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val audioRoutingMode by viewModel.audioRoutingMode.collectAsStateWithLifecycle()
    val audioDiagnostics by viewModel.audioDiagnostics.collectAsStateWithLifecycle()
    val micTestResult by viewModel.micTestResult.collectAsStateWithLifecycle()
    val pendingConfirm by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val isAvatarHudVisible by viewModel.isAvatarHudOverlayVisible.collectAsStateWithLifecycle()

    val systemVoiceFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                viewModel.submitCommand(spoken, fromVoice = true)
            } else {
                viewModel.resumeWakeWordIfEnabled()
            }
        } else {
            viewModel.resumeWakeWordIfEnabled()
        }
    }

    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.voiceFallbackEvents.collect { lang ->
            val fallbackIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.code)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak naturally to FRIDAY…")
                putStringArrayListExtra("android.speech.extra.ADDITIONAL_LANGUAGES", arrayListOf("hi-IN", "en-IN"))
            }
            runCatching { systemVoiceFallbackLauncher.launch(fallbackIntent) }
                .onFailure { viewModel.postToast("No speech app installed on this phone.") }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopChrome = currentRoute != null &&
        currentRoute != FridayRoutes.SPLASH &&
        currentRoute != FridayRoutes.ONBOARDING

    fun switchTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(VoidNavy)) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = VoidNavy,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopChrome && !useRail) {
                    TechBottomDock(currentRoute = currentRoute, onSelect = { switchTab(it) })
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (showTopChrome && useRail) {
                    TechSideRail(currentRoute = currentRoute, onSelect = { switchTab(it) })
                }

                NavHost(
                    navController = navController,
                    startDestination = FridayRoutes.SPLASH,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(FridayRoutes.SPLASH) {
                        SplashScreen(
                            onboardingCompleted = settings.onboardingCompleted,
                            onContinue = { goToOnboarding ->
                                navController.navigate(
                                    if (goToOnboarding) FridayRoutes.ONBOARDING else FridayRoutes.HOME_VOICE
                                ) {
                                    popUpTo(FridayRoutes.SPLASH) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable(FridayRoutes.ONBOARDING) {
                        OnboardingScreen(
                            onComplete = {
                                viewModel.completeOnboarding()
                                navController.navigate(FridayRoutes.HOME_VOICE) {
                                    popUpTo(FridayRoutes.ONBOARDING) { inclusive = true }
                                }
                            }
                        )
                    }
                    composable(FridayRoutes.HOME_VOICE) {
                        HomeVoiceScreen(
                            orbState = orbState,
                            amplitude = amplitude,
                            statusSubtitle = statusSubtitle,
                            partialTranscript = partialTranscript,
                            isSpeaking = isSpeaking,
                            isOnline = isOnline,
                            wakeWordStatus = wakeStatus,
                            audioRoutingMode = audioRoutingMode,
                            settings = settings,
                            recentMessages = messages,
                            recentTasks = taskHistory,
                            onMicTap = { viewModel.startVoiceCapture() },
                            onSystemMicTap = { viewModel.requestSystemVoicePrompt() },
                            onStopTap = { viewModel.stopVoiceOrSpeech() },
                            onToggleWakeWord = { viewModel.setWakeWordEnabled(it) },
                            onAudioRouteTap = {
                                viewModel.refreshAudioRouting()
                                navController.navigate(FridayRoutes.VOICE_SETTINGS)
                            },
                            onOpenCommandCenter = { switchTab(FridayRoutes.COMMAND_CENTER) },
                            onOpenChat = { switchTab(FridayRoutes.CHAT) },
                            onOpenVision = { navController.navigate(FridayRoutes.VISION) },
                            onOpenMemory = { navController.navigate(FridayRoutes.MEMORY) },
                            onOpenAccessControl = { switchTab(FridayRoutes.ACCESS_CONTROL) },
                            onOpenSettings = { navController.navigate(FridayRoutes.PRIVACY_SETTINGS) },
                            onOpenHistory = { navController.navigate(FridayRoutes.TASK_HISTORY) },
                            onOpenAvatarOverlay = { viewModel.showAvatarHudOverlay(true) }
                        )
                    }
                    composable(FridayRoutes.CHAT) {
                        ChatScreen(
                            messages = messages,
                            streamingDraft = streamingDraft,
                            isSpeaking = isSpeaking,
                            isOnline = isOnline,
                            selectedLanguage = settings.voiceLanguage,
                            onLanguageChange = { viewModel.setVoiceLanguage(it) },
                            onSend = { viewModel.submitCommand(it, fromVoice = false) },
                            onMicTap = { viewModel.startVoiceCapture() },
                            onSpeak = { viewModel.speakText(it) },
                            onStopSpeaking = { viewModel.stopVoiceOrSpeech() },
                            onClearChat = { viewModel.clearChatHistory() }
                        )
                    }
                    composable(FridayRoutes.COMMAND_CENTER) {
                        CommandCenterScreen(
                            tasks = tasks,
                            isOnline = isOnline,
                            executionState = viewModel.currentExecutionState(),
                            totalTokens = settings.totalTokensUsed,
                            isAppInstalled = { viewModel.isAppInstalled(it) },
                            onQuickAction = { pkg, act, q, dur, h, m, lbl ->
                                viewModel.executeQuickAction(pkg, act, q, dur, h, m, label = lbl)
                            },
                            onAddTask = { t, k -> viewModel.addReminderTask(t, k) },
                            onToggleTask = { id, done -> viewModel.toggleReminderTask(id, done) },
                            onDeleteTask = { viewModel.deleteReminderTask(it) },
                            onOpenMemory = { navController.navigate(FridayRoutes.MEMORY) },
                            onOpenVision = { navController.navigate(FridayRoutes.VISION) },
                            onOpenAccessControl = { switchTab(FridayRoutes.ACCESS_CONTROL) },
                            onOpenAnalytics = { navController.navigate(FridayRoutes.TASK_HISTORY) },
                            onOpenMatrix = { navController.navigate(FridayRoutes.APP_CONTROL_MATRIX) }
                        )
                    }
                    composable(FridayRoutes.MEMORY) {
                        MemoryDashboardScreen(
                            memories = memories,
                            onBack = { navController.popBackStack() },
                            onSaveMemory = { viewModel.saveMemory(it) },
                            onDeleteMemory = { viewModel.deleteMemory(it) },
                            onExportJson = { viewModel.exportUserDataJson() }
                        )
                    }
                    composable(FridayRoutes.ACCESS_CONTROL) {
                        AccessControlHubScreen(
                            appPermissions = appPermissions,
                            executionState = viewModel.currentExecutionState(),
                            onBack = { switchTab(FridayRoutes.HOME_VOICE) },
                            onOpenAppPermissions = { navController.navigate(FridayRoutes.APP_PERMISSIONS) },
                            onOpenActionPermissions = { pkg -> navController.navigate(FridayRoutes.actionPermissionsRoute(pkg)) },
                            onOpenLockedMode = { navController.navigate(FridayRoutes.LOCKED_MODE) },
                            onOpenControlMatrix = { navController.navigate(FridayRoutes.APP_CONTROL_MATRIX) }
                        )
                    }
                    composable(FridayRoutes.APP_CONTROL_MATRIX) {
                        AppControlMatrixScreen(
                            settings = settings,
                            appPermissions = appPermissions,
                            allActions = allActions,
                            executionState = viewModel.currentExecutionState(),
                            loadInstalledApps = { viewModel.loadInstalledApps() },
                            onAddInstalledApp = { viewModel.authorizeInstalledApp(it) },
                            onRemoveCustomApp = { viewModel.removeCustomApp(it) },
                            onToggleApp = { p, en -> viewModel.toggleAppAccess(p, en) },
                            onToggleLocked = { p, en -> viewModel.toggleAppLockedMode(p, en) },
                            onRevokeAll = { viewModel.revokeAppAll(it) },
                            onUpdateActionPermissionDetailed = { act, en, lock, conf ->
                                viewModel.updateActionPermissionDetailed(act, en, lock, conf)
                            },
                            onToggleAutomationRule = { ruleId, en -> viewModel.toggleAutomationRule(ruleId, en) },
                            onApplyPreset = { viewModel.applyControlMatrixPreset(it) },
                            onOpenActionPermissions = { pkg -> navController.navigate(FridayRoutes.actionPermissionsRoute(pkg)) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(FridayRoutes.APP_PERMISSIONS) {
                        AppPermissionsScreen(
                            appPermissions = appPermissions,
                            isAppInstalled = { viewModel.isAppInstalled(it) },
                            loadInstalledApps = { viewModel.loadInstalledApps() },
                            onAddInstalledApp = { viewModel.authorizeInstalledApp(it) },
                            onRemoveCustomApp = { viewModel.removeCustomApp(it) },
                            onBack = { navController.popBackStack() },
                            onToggleApp = { p, en -> viewModel.toggleAppAccess(p, en) },
                            onToggleLocked = { p, en -> viewModel.toggleAppLockedMode(p, en) },
                            onRevokeAll = { viewModel.revokeAppAll(it) },
                            onOpenActions = { pkg -> navController.navigate(FridayRoutes.actionPermissionsRoute(pkg)) }
                        )
                    }
                    composable(
                        route = FridayRoutes.ACTION_PERMISSIONS,
                        arguments = listOf(navArgument("packageName") { type = NavType.StringType })
                    ) { backStack ->
                        val pkg = backStack.arguments?.getString("packageName").orEmpty()
                        val appName = appPermissions.firstOrNull { it.packageName == pkg }?.displayName
                            ?: FridayActionCatalog.displayNameByPackage[pkg] ?: pkg
                        val actions = allActions.filter { it.packageName == pkg }
                        ActionPermissionsScreen(
                            packageName = pkg,
                            appDisplayName = appName,
                            actions = actions,
                            onBack = { navController.popBackStack() },
                            onUpdateAction = { viewModel.updateActionPermission(it) }
                        )
                    }
                    composable(FridayRoutes.LOCKED_MODE) {
                        LockedModeScreen(
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onToggleLockedSafeMode = { viewModel.setLockedSafeMode(it) },
                            onToggleRequireConfirmMedium = { viewModel.setRequireConfirmMedium(it) },
                            onToggleSimulateLocked = { viewModel.setSimulateLockedMode(it) }
                        )
                    }
                    composable(FridayRoutes.VOICE_SETTINGS) {
                        VoiceSettingsScreen(
                            settings = settings,
                            wakeWordStatus = wakeStatus,
                            wakeWordDiagnostic = wakeDiagnostic,
                            audioDiagnostics = audioDiagnostics,
                            micTestResult = micTestResult,
                            availableVoices = availableVoices,
                            onBack = { navController.popBackStack() },
                            onToggleWakeWord = { viewModel.setWakeWordEnabled(it) },
                            onSetLanguage = { viewModel.setVoiceLanguage(it) },
                            onSetSpeechRate = { viewModel.setTtsRate(it) },
                            onSetPitch = { viewModel.setTtsPitch(it) },
                            onSetAutoSpeak = { viewModel.setAutoSpeak(it) },
                            onSetAutoListenFollowUp = { viewModel.setAutoListenFollowUp(it) },
                            onSelectPersona = { viewModel.setSpeakingPersona(it) },
                            onRefreshAudioRouting = { viewModel.refreshAudioRouting() },
                            onRunMicTest = { viewModel.runMicSignalTest() },
                            onSelectVoice = { viewModel.setSelectedVoice(it) },
                            onTestSpeak = {
                                viewModel.speakText("Hey there, I'm FRIDAY. How's my voice sounding right now — natural and easy to follow?")
                            }
                        )
                    }
                    composable(FridayRoutes.AI_MODEL_SETTINGS) {
                        AiModelSettingsScreen(
                            settings = settings,
                            isOnline = isOnline,
                            onBack = { navController.popBackStack() },
                            onSelectModel = { viewModel.setSelectedModel(it) },
                            onSelectIntelligenceDepth = { viewModel.setIntelligenceDepth(it) },
                            onToggleAutoLearnMemories = { viewModel.setAutoLearnMemories(it) },
                            onTogglePreferLocal = { viewModel.setPreferLocalSimple(it) }
                        )
                    }
                    composable(FridayRoutes.PRIVACY_SETTINGS) {
                        SettingsHubScreen(
                            settings = settings,
                            wakeWordStatus = wakeStatus,
                            onBack = { navController.popBackStack() },
                            onSetThemeMode = { viewModel.setThemeMode(it) },
                            onOpenVoiceSettings = { navController.navigate(FridayRoutes.VOICE_SETTINGS) },
                            onOpenModelSettings = { navController.navigate(FridayRoutes.AI_MODEL_SETTINGS) },
                            onOpenPrivacySettings = { navController.navigate("privacy_detail") },
                            onOpenAccessControl = { navController.navigate(FridayRoutes.ACCESS_CONTROL) }
                        )
                    }
                    composable("privacy_detail") {
                        PrivacySecuritySettingsScreen(
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onToggleLocalOnly = { viewModel.setLocalOnlyPrivacy(it) },
                            onClearChat = { viewModel.clearChatHistory() },
                            onClearMemories = { viewModel.clearAllMemories() },
                            onClearHistory = { viewModel.clearTaskHistory() },
                            onClearAudit = { viewModel.clearAuditLog() }
                        )
                    }
                    composable(FridayRoutes.VISION) {
                        VisionScreen(
                            visionState = visionState,
                            onBack = {
                                viewModel.resetVisionState()
                                navController.popBackStack()
                            },
                            onAnalyzeImage = { bmp, prompt -> viewModel.analyzeImage(bmp, prompt) },
                            onAnalyzeDocument = { title, text, prompt -> viewModel.analyzeDocument(title, text, prompt) },
                            onSpeakResult = { viewModel.speakText(it) }
                        )
                    }
                    composable(FridayRoutes.TASK_HISTORY) {
                        TaskHistoryScreen(
                            tasks = taskHistory,
                            auditLog = auditLog,
                            onBack = { navController.popBackStack() },
                            onClearTasks = { viewModel.clearTaskHistory() },
                            onClearAudit = { viewModel.clearAuditLog() }
                        )
                    }
                }
            }
        }
    }

    LockscreenAvatarHudOverlay(
        visible = isAvatarHudVisible,
        orbState = orbState,
        amplitude = amplitude,
        statusSubtitle = statusSubtitle,
        partialTranscript = partialTranscript,
        streamingDraft = streamingDraft,
        isSpeaking = isSpeaking,
        isDeviceLocked = viewModel.currentDeviceLocked(),
        onMicTap = { viewModel.startVoiceCapture() },
        onStopTap = { viewModel.stopVoiceOrSpeech() },
        onDismiss = { viewModel.dismissAvatarHudOverlay() },
        onOpenFullApp = {
            viewModel.dismissAvatarHudOverlay()
            switchTab(FridayRoutes.HOME_VOICE)
        }
    )

    pendingConfirm?.let { req ->
        ActionConfirmationDialog(
            request = req,
            onApprove = { viewModel.approvePendingAction() },
            onCancel = { viewModel.cancelPendingAction() }
        )
    }
}

@Composable
private fun TechBottomDock(currentRoute: String?, onSelect: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepSpace)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.75.dp, color = HairlineSlate)
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            primaryTabs.forEachIndexed { idx, tab ->
                val active = currentRoute == tab.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab.route) },
                    contentAlignment = Alignment.Center
                ) {
                    if (active) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(0.55f)
                                .height(2.dp)
                                .background(ElectricCyan)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (active) ElectricCyan else DimLabel,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) ElectricCyan else MutedBlueGrey
                        )
                    }
                }
                if (idx < primaryTabs.lastIndex) {
                    VerticalDivider(
                        modifier = Modifier.height(26.dp),
                        thickness = 0.75.dp,
                        color = HairlineSlate.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TechSideRail(currentRoute: String?, onSelect: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxHeight().background(DeepSpace).statusBarsPadding()) {
        Column(
            modifier = Modifier.width(68.dp).fillMaxHeight().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            primaryTabs.forEach { tab ->
                val active = currentRoute == tab.route
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clickable { onSelect(tab.route) },
                    contentAlignment = Alignment.Center
                ) {
                    if (active) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(2.5.dp)
                                .fillMaxHeight(0.6f)
                                .background(ElectricCyan)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(
                            imageVector = if (active) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (active) ElectricCyan else DimLabel,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(tab.label, style = MaterialTheme.typography.labelSmall, color = if (active) ElectricCyan else MutedBlueGrey)
                    }
                }
            }
        }
        VerticalDivider(thickness = 0.75.dp, color = HairlineSlate)
    }
}
