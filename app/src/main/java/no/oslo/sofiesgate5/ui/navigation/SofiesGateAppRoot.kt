package no.oslo.sofiesgate5.ui.navigation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.data.storage.CustomContentKind
import no.oslo.sofiesgate5.ui.components.SceneOverlaySheet
import no.oslo.sofiesgate5.ui.screens.CaseFolderScreen
import no.oslo.sofiesgate5.ui.screens.ChatThreadScreen
import no.oslo.sofiesgate5.ui.screens.HarryHomeScreen
import no.oslo.sofiesgate5.ui.screens.JournalSettingsScreen
import no.oslo.sofiesgate5.ui.screens.OnboardingScreen
import no.oslo.sofiesgate5.ui.screens.PeopleAndSmsScreen
import no.oslo.sofiesgate5.ui.screens.SettingsScreen
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSlate
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModel

@Composable
fun SofiesGateAppRoot(
    viewModel: GameViewModel,
    assetResolver: AssetResolver,
    pendingDeepLink: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val snapshot by viewModel.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(BottomTab.HARRY) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snapshot.statusToast) {
        val msg = snapshot.statusToast
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusToast()
        }
    }

    LaunchedEffect(pendingDeepLink, snapshot.gameState.onboardingCompleted) {
        if (!pendingDeepLink.isNullOrBlank() && snapshot.gameState.onboardingCompleted) {
            viewModel.closeSettings()
            when (val target = parseDeepLinkUri(pendingDeepLink)) {
                is DeepLinkTarget.Home -> {
                    viewModel.closeSmsThread()
                    selectedTab = BottomTab.HARRY
                }
                is DeepLinkTarget.Case -> {
                    viewModel.closeSmsThread()
                    selectedTab = BottomTab.CASE
                }
                is DeepLinkTarget.Crisis -> {
                    viewModel.closeSmsThread()
                    selectedTab = BottomTab.HARRY
                    viewModel.openAvailableCrisisScene()
                }
                is DeepLinkTarget.Rehab -> {
                    viewModel.closeSmsThread()
                    selectedTab = BottomTab.HARRY
                    viewModel.openAvailableRehabCheckpoint()
                }
                is DeepLinkTarget.SpecialEvent -> {
                    viewModel.closeSmsThread()
                    selectedTab = BottomTab.HARRY
                    viewModel.openPendingSpecialEvent()
                }
                is DeepLinkTarget.SmsThread -> {
                    selectedTab = BottomTab.PEOPLE
                    viewModel.openSmsThread(target.threadId)
                }
                is DeepLinkTarget.Event -> {
                    selectedTab = BottomTab.HARRY
                    viewModel.startDailyAction(target.eventId)
                }
            }
            onDeepLinkConsumed()
        }
    }

    if (!snapshot.gameState.onboardingCompleted) {
        OnboardingScreen(
            assetResolver = assetResolver,
            onFinishOnboarding = { viewModel.completeOnboarding() }
        )
        return
    }

    val openThread = snapshot.openSmsThreadId?.let { tid ->
        snapshot.gameState.smsThreads.firstOrNull { it.threadId == tid }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            snapshot.settingsOpen -> {
                Scaffold(
                    containerColor = NoirGraphite,
                    snackbarHost = { NoirSnackbarHost(snackbarHostState) }
                ) { _ ->
                    SettingsScreen(
                        snapshot = snapshot,
                        onBack = { viewModel.closeSettings() },
                        onToggleIdleBreathing = { viewModel.setIdleBreathing(it) },
                        onToggleQuietHours = { viewModel.setQuietHours(it) },
                        onToggleHideBuiltInEvents = { viewModel.setHideBuiltInEvents(it) },
                        onToggleHideBuiltInSms = { viewModel.setHideBuiltInSms(it) },
                        onToggleHideBuiltInThoughts = { viewModel.setHideBuiltInThoughts(it) },
                        onImportCustomJson = { uri, kind, mode -> viewModel.importCustomJson(uri, kind, mode) },
                        onSaveCustomEventJson = { raw -> viewModel.saveCustomEventJsonText(raw) },
                        onLaunchDlcJustice = { viewModel.switchCampaign(CampaignMode.DLC_JUSTICE) },
                        onRestartDlcJustice = { viewModel.restartDlcJustice() },
                        onAddCustomThought = { text, mood -> viewModel.addCustomThought(text, mood) },
                        onDeleteCustomThought = { id -> viewModel.deleteCustomThought(id) },
                        onClearCustomContent = { viewModel.clearCustomContent() },
                        onExportSaveUri = { uri -> viewModel.exportSaveToUri(context, uri) },
                        onImportSaveUri = { uri -> viewModel.importSaveFromUri(context, uri) },
                        onDebugShiftHours = { viewModel.debugShiftHours(it) },
                        onDebugResetCooldowns = { viewModel.debugResetCooldowns() },
                        onDebugForceStage = { viewModel.debugForceStage(it) },
                        onDebugSendTestSms = { viewModel.debugSendTestSms() },
                        onDebugTriggerSpecialEvent = { kind -> viewModel.debugTriggerSpecialEvent(kind) },
                        onDebugToggleDlcCompleted = { viewModel.debugToggleDlcCompleted() },
                        onDebugResetStats = { viewModel.debugResetStats() }
                    )
                }
            }
            openThread != null -> {
                val templatesForThread = viewModel.getAvailableOutgoingTemplates(openThread.threadId)
                ChatThreadScreen(
                    thread = openThread,
                    outgoingTemplates = templatesForThread,
                    outgoingCooldownMinutes = viewModel.remainingOutgoingSmsMinutes(openThread.threadId),
                    formatTime = { viewModel.formatTimestamp(it) },
                    remainingMinutesUntil = { viewModel.remainingMinutesUntil(it) },
                    onReply = { messageId, reply -> viewModel.replyToSms(openThread.threadId, messageId, reply) },
                    onSendOutgoing = { template -> viewModel.sendOutgoingSms(template) },
                    onBack = { viewModel.closeSmsThread() }
                )
            }
            else -> {
                val unreadSms = snapshot.gameState.unreadSmsCount()
                Scaffold(
                    containerColor = NoirGraphite,
                    snackbarHost = { NoirSnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(containerColor = NoirSlate) {
                            BottomTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = {
                                        viewModel.syncNow()
                                        selectedTab = tab
                                    },
                                    icon = {
                                        if (tab == BottomTab.PEOPLE && unreadSms > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = NoirAmber, contentColor = NoirGraphite) {
                                                        Text("$unreadSms")
                                                    }
                                                }
                                            ) {
                                                Icon(painter = painterResource(tab.iconRes), contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(painter = painterResource(tab.iconRes), contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NoirAmber,
                                        selectedTextColor = NoirAmber,
                                        unselectedIconColor = NoirTextMuted,
                                        unselectedTextColor = NoirTextMuted,
                                        indicatorColor = NoirCard
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
                        when (selectedTab) {
                            BottomTab.HARRY -> HarryHomeScreen(
                                snapshot = snapshot,
                                assetResolver = assetResolver,
                                onActionClick = { viewModel.startDailyAction(it) },
                                onWakeUpClick = { viewModel.wakeUpNow() },
                                onOpenCaseClick = { viewModel.openActiveCaseScene() },
                                onOpenCrisisClick = { viewModel.openAvailableCrisisScene() },
                                onOpenRehabClick = { viewModel.openAvailableRehabCheckpoint() },
                                onOpenSpecialEventClick = { viewModel.openPendingSpecialEvent() },
                                onApproveOvertime = { viewModel.approveOvertime() },
                                onDeclineOvertime = { viewModel.declineOvertime() },
                                onCycleThought = { viewModel.cycleHarryThought() },
                                onAddCustomThought = { text, mood -> viewModel.addCustomThought(text, mood) },
                                onReturnToMainCampaign = { viewModel.switchCampaign(CampaignMode.MAIN) },
                                onDismissAlert = { viewModel.dismissPendingAlert() }
                            )
                            BottomTab.CASE -> CaseFolderScreen(
                                snapshot = snapshot,
                                onContinueCase = { viewModel.openActiveCaseScene() },
                                onStartNextCase = { viewModel.startNextCase() },
                                onApproveOvertime = { viewModel.approveOvertime() },
                                onDeclineOvertime = { viewModel.declineOvertime() },
                                onImportCaseJson = { uri -> viewModel.importCustomJson(uri, CustomContentKind.CASE) },
                                onLaunchDlcJustice = { viewModel.switchCampaign(CampaignMode.DLC_JUSTICE) },
                                onRestartDlcJustice = { viewModel.restartDlcJustice() },
                                onReturnToMainCampaign = { viewModel.switchCampaign(CampaignMode.MAIN) },
                                formatTime = { viewModel.formatTimestamp(it) }
                            )
                            BottomTab.PEOPLE -> PeopleAndSmsScreen(
                                snapshot = snapshot,
                                onSocialActionClick = { viewModel.startDailyAction(it) },
                                onOpenThread = { viewModel.openSmsThread(it) },
                                onOpenCrisisClick = { viewModel.openAvailableCrisisScene() },
                                remainingMinutesUntil = { viewModel.remainingMinutesUntil(it) },
                                formatTime = { viewModel.formatTimestamp(it) }
                            )
                            BottomTab.JOURNAL -> JournalSettingsScreen(
                                snapshot = snapshot,
                                formatTime = { viewModel.formatTimestamp(it) },
                                onOpenSettings = { viewModel.openSettings() }
                            )
                        }
                    }
                }
            }
        }

        val discoveredClueIds = snapshot.gameState.activeCase?.discoveredClues?.map { it.id }?.toSet().orEmpty()
        snapshot.activeScene?.let { activeScene ->
            SceneOverlaySheet(
                scene = activeScene,
                discoveredClueIds = discoveredClueIds,
                isNightVisual = snapshot.isNightVisual,
                isBingeGlitchActive = snapshot.gameState.alcoholStage == AlcoholStage.BINGE,
                idleBreathingEnabled = snapshot.gameState.settings.idleBreathingEnabled,
                assetResolver = assetResolver,
                onAdvanceBeat = { viewModel.advanceSceneBeat() },
                onChooseMicroscene = { viewModel.chooseMicrosceneOption(it) },
                onChooseCase = { viewModel.chooseCaseOption(it) },
                onChooseCrisis = { viewModel.chooseCrisisOption(it) },
                onChooseRehab = { viewModel.chooseRehabOption(it) },
                onChooseSpecialEvent = { viewModel.chooseSpecialEventOption(it) },
                onClose = { viewModel.closeScene() }
            )
        }
    }
}

@Composable
private fun NoirSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = NoirCard,
            contentColor = NoirTextPrimary,
            actionColor = NoirAmber,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .border(1.dp, NoirAmber.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
        )
    }
}
