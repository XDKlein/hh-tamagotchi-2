package no.oslo.sofiesgate5.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.data.storage.CustomContentKind
import no.oslo.sofiesgate5.ui.components.SceneOverlaySheet
import no.oslo.sofiesgate5.ui.screens.CaseFolderScreen
import no.oslo.sofiesgate5.ui.screens.ChatThreadScreen
import no.oslo.sofiesgate5.ui.screens.HarryHomeScreen
import no.oslo.sofiesgate5.ui.screens.JournalSettingsScreen
import no.oslo.sofiesgate5.ui.screens.OnboardingScreen
import no.oslo.sofiesgate5.ui.screens.PeopleAndSmsScreen
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSlate
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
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
        if (openThread != null) {
            ChatThreadScreen(
                thread = openThread,
                formatTime = { viewModel.formatTimestamp(it) },
                remainingMinutesUntil = { viewModel.remainingMinutesUntil(it) },
                onReply = { messageId, reply -> viewModel.replyToSms(openThread.threadId, messageId, reply) },
                onBack = { viewModel.closeSmsThread() }
            )
        } else {
            val unreadSms = snapshot.gameState.unreadSmsCount()
            Scaffold(
                containerColor = NoirGraphite,
                snackbarHost = { SnackbarHost(snackbarHostState) },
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
                            onDismissAlert = { viewModel.dismissPendingAlert() }
                        )
                        BottomTab.CASE -> CaseFolderScreen(
                            snapshot = snapshot,
                            onContinueCase = { viewModel.openActiveCaseScene() },
                            onStartNextCase = { viewModel.startNextCase() },
                            onImportCaseJson = { uri -> viewModel.importCustomJson(uri, CustomContentKind.CASE) },
                            formatTime = { viewModel.formatTimestamp(it) }
                        )
                        BottomTab.PEOPLE -> PeopleAndSmsScreen(
                            snapshot = snapshot,
                            onSocialActionClick = { viewModel.startDailyAction(it) },
                            onOpenThread = { viewModel.openSmsThread(it) },
                            onOpenCrisisClick = { viewModel.openAvailableCrisisScene() },
                            formatTime = { viewModel.formatTimestamp(it) }
                        )
                        BottomTab.JOURNAL -> JournalSettingsScreen(
                            snapshot = snapshot,
                            formatTime = { viewModel.formatTimestamp(it) },
                            onToggleIdleBreathing = { viewModel.setIdleBreathing(it) },
                            onToggleQuietHours = { viewModel.setQuietHours(it) },
                            onImportCustomJson = { uri, kind -> viewModel.importCustomJson(uri, kind) },
                            onClearCustomContent = { viewModel.clearCustomContent() },
                            onExportSaveUri = { uri -> viewModel.exportSaveToUri(context, uri) },
                            onImportSaveUri = { uri -> viewModel.importSaveFromUri(context, uri) },
                            onDebugShiftHours = { viewModel.debugShiftHours(it) },
                            onDebugResetCooldowns = { viewModel.debugResetCooldowns() },
                            onDebugForceStage = { viewModel.debugForceStage(it) },
                            onDebugSendTestSms = { viewModel.debugSendTestSms() },
                            onDebugResetStats = { viewModel.debugResetStats() }
                        )
                    }
                }
            }
        }

        snapshot.activeScene?.let { activeScene ->
            SceneOverlaySheet(
                scene = activeScene,
                isNightVisual = snapshot.isNightVisual,
                idleBreathingEnabled = snapshot.gameState.settings.idleBreathingEnabled,
                assetResolver = assetResolver,
                onAdvanceBeat = { viewModel.advanceSceneBeat() },
                onChooseMicroscene = { viewModel.chooseMicrosceneOption(it) },
                onChooseCase = { viewModel.chooseCaseOption(it) },
                onChooseCrisis = { viewModel.chooseCrisisOption(it) },
                onChooseRehab = { viewModel.chooseRehabOption(it) },
                onClose = { viewModel.closeScene() }
            )
        }
    }
}
