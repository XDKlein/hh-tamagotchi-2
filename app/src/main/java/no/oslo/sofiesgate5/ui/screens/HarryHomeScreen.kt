package no.oslo.sofiesgate5.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.ui.components.AddThoughtDialog
import no.oslo.sofiesgate5.ui.components.BingeGlitchOverlay
import no.oslo.sofiesgate5.ui.components.LiveCharacterSprite
import no.oslo.sofiesgate5.ui.components.NoirBackground
import no.oslo.sofiesgate5.ui.components.SpriteDisplaySpec
import no.oslo.sofiesgate5.ui.components.StatBarsPanel
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirCrimsonDim
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSteel
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModel
import no.oslo.sofiesgate5.ui.viewmodel.HomeActionUi
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

@Composable
fun HarryHomeScreen(
    snapshot: MainUiSnapshot,
    assetResolver: AssetResolver,
    onActionClick: (String) -> Unit,
    onWakeUpClick: () -> Unit,
    onOpenCaseClick: () -> Unit,
    onOpenCrisisClick: () -> Unit,
    onOpenRehabClick: () -> Unit,
    onOpenSpecialEventClick: () -> Unit,
    onApproveOvertime: () -> Unit,
    onDeclineOvertime: () -> Unit,
    onCycleThought: () -> Unit,
    onAddCustomThought: (String, String) -> Boolean,
    onReturnToMainCampaign: () -> Unit,
    onDismissAlert: () -> Unit
) {
    val state = snapshot.gameState
    val visual = snapshot.visualState
    val density = LocalDensity.current
    var showAllBasic by remember { mutableStateOf(false) }
    var showAddThoughtDialog by remember { mutableStateOf(false) }
    var controlPanelHeightPx by remember { mutableIntStateOf(0) }

    // Sprite sits strictly behind the bottom control card with 42dp overlap — NEVER exposes cut edge
    val spriteBottomPaddingDp = with(density) {
        (controlPanelHeightPx.toDp() - 42.dp).coerceAtLeast(0.dp)
    }

    val primaryActions = remember(snapshot.homeActions, state.isSleeping) {
        val ids = if (state.isSleeping) {
            listOf("act_night_insomnia")
        } else {
            listOf("act_eat_proper", "act_sleep", "act_night_insomnia", "act_gym", "act_doctor")
        }
        ids.mapNotNull { id -> snapshot.homeActions.firstOrNull { it.action.id == id } }
    }

    if (showAddThoughtDialog) {
        AddThoughtDialog(
            onSave = onAddCustomThought,
            onDismiss = { showAddThoughtDialog = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NoirBackground(
            assetResolver = assetResolver,
            dayBackground = visual.backgroundDay,
            nightBackground = visual.backgroundNight,
            isNight = visual.isNightVisual,
            dimmedForSleep = state.isSleeping
        )

        if (visual.harryEmotion != null && !state.isSleeping) {
            LiveCharacterSprite(
                assetResolver = assetResolver,
                spec = SpriteDisplaySpec(
                    speakerId = "harry",
                    emotion = visual.harryEmotion,
                    isSmoking = visual.isSmokingVisual,
                    isGlitching = visual.isGlitching
                ),
                idleBreathingEnabled = state.settings.idleBreathingEnabled,
                spriteHeight = 450.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = spriteBottomPaddingDp)
            )
        } else if (state.isSleeping) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xAA121417))
                    .border(1.dp, NoirBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Харри спит", style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Бодрость восстанавливается • Софиес гате 5", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
            }
        }

        // Glitch effect across screen during BINGE
        BingeGlitchOverlay(enabled = visual.isGlitching)

        // Top HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (snapshot.activeCampaign == CampaignMode.DLC_JUSTICE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xE622191C))
                        .border(1.dp, NoirAmber, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DLC • СПРАВЕДЛИВОСТЬ", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Text(
                        text = "В основную игру →",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextPrimary,
                        modifier = Modifier.clickable { onReturnToMainCampaign() }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xCC121417))
                    .border(1.dp, NoirBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(snapshot.formattedClockHeader, style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Text(
                        text = "${visual.locationShort} • ${visual.statusShort}",
                        style = MaterialTheme.typography.titleSmall,
                        color = NoirTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.activeCase != null && state.alcoholStage != AlcoholStage.BINGE && state.alcoholStage != AlcoholStage.REHAB) {
                    val waitMin = snapshot.caseNextStepWaitMinutes
                    val pillText = when {
                        waitMin > 0L && snapshot.caseOvertimeActive -> "Сверхур. • ${GameViewModel.formatMinutes(waitMin)}"
                        waitMin > 0L && snapshot.caseTimerFrozen -> "Дело • пауза"
                        waitMin > 0L -> "Дело • ${GameViewModel.formatMinutes(waitMin)}"
                        else -> "К делу →"
                    }
                    val pillColor = if (waitMin > 0L && !snapshot.caseOvertimeActive) NoirTextSecondary else NoirAmber
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelSmall,
                        color = pillColor,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(NoirCard)
                            .border(1.dp, pillColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { onOpenCaseClick() }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    )
                }
            }

            snapshot.pendingSpecialEvent?.let { ev ->
                val kind = ev.kind.uppercase()
                val borderCol = when (kind) {
                    "RIVAL", "PROBLEM" -> NoirCrimson
                    "DREAM" -> NoirSteel
                    else -> NoirAmber
                }
                val bgCol = when (kind) {
                    "RIVAL", "PROBLEM" -> Color(0xEB2A171B)
                    "DREAM" -> Color(0xEB151D26)
                    else -> Color(0xEB232018)
                }
                val prefix = when (kind) {
                    "RIVAL" -> "ВОЛЛЕР"
                    "PROBLEM" -> "ПРОБЛЕМА"
                    "DREAM" -> "ДУРНОЙ СОН"
                    "WEEKLY_DOMESTIC" -> "БЫТОВАЯ ПРОБЛЕМА"
                    "FOLLOWUP" -> "ПОСЛЕДСТВИЕ"
                    else -> "СОБЫТИЕ"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bgCol)
                        .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                        .clickable { onOpenSpecialEventClick() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(prefix, style = MaterialTheme.typography.labelSmall, color = borderCol)
                        Text(ev.title, style = MaterialTheme.typography.titleSmall, color = NoirTextPrimary)
                    }
                    Text("Открыть →", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                }
            }

            if (snapshot.caseOvertimePromptPending && snapshot.caseNextStepWaitMinutes > 0L) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xEB191E26))
                        .border(1.dp, NoirAmber, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "КОНЕЦ СМЕНЫ • ОСТАЛОСЬ ${GameViewModel.formatMinutes(snapshot.caseNextStepWaitMinutes).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirAmber
                    )
                    Text(
                        text = "Остаться сверхурочно или отложить дело до следующего рабочего дня?",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onApproveOvertime,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Сверхурочно", style = MaterialTheme.typography.labelSmall, color = NoirGraphite)
                        }
                        OutlinedButton(
                            onClick = onDeclineOvertime,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Уйти домой", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                    }
                }
            }

            if (!state.pendingAlertText.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(NoirCrimsonDim.copy(alpha = 0.92f))
                        .border(1.dp, NoirCrimson, RoundedCornerShape(8.dp))
                        .clickable { onDismissAlert() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.pendingAlertText,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text("✕", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        // Bottom dock: thought strip + measured control panel
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            if (!state.isSleeping && snapshot.currentThought != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xCC121417))
                        .border(1.dp, NoirBorder.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                        .clickable { onCycleThought() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "«${snapshot.currentThought.text}»",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = NoirTextPrimary.copy(alpha = 0.92f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleSmall,
                        color = NoirAmber,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NoirCard)
                            .border(1.dp, NoirAmber.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { showAddThoughtDialog = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { controlPanelHeightPx = it.height }
                    .background(Color(0xF0121417), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .border(1.dp, NoirBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatBarsPanel(state = state)

                when {
                    state.alcoholStage == AlcoholStage.BINGE -> {
                        val binge = snapshot.bingeStatus
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF28171A))
                                .border(1.dp, NoirCrimson, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ЗАПОЙ • Шаги выхода: ${binge?.recoveryStepsDone ?: 0}/${binge?.recoveryStepsRequired ?: 2}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirCrimson
                            )
                            val crisis = binge?.availableCrisis
                            if (crisis != null) {
                                Button(
                                    onClick = onOpenCrisisClick,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = NoirCrimson, contentColor = NoirTextPrimary),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(crisis.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                val waitText = binge?.nextCrisisInMinutes?.let {
                                    "Следующее событие через ${GameViewModel.formatMinutes(it)}"
                                } ?: "Остаётся ждать, пока кто-то до него достучится."
                                Text(waitText, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                            }
                        }
                    }
                    state.alcoholStage == AlcoholStage.REHAB -> {
                        val rehab = snapshot.rehabStatus
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF17222D))
                                .border(1.dp, NoirSteel, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val dischargeStr = rehab?.let { GameViewModel.formatMinutes(it.autoDischargeInMinutes) } ?: "—"
                            Text(
                                text = "КЛИНИКА • Этапы: ${rehab?.checkpointsDone ?: 0}/${rehab?.checkpointsRequired ?: 3} • Выписка: $dischargeStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirAmber
                            )
                            val cp = rehab?.availableCheckpoint
                            if (cp != null) {
                                Button(
                                    onClick = onOpenRehabClick,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Пройти этап восстановления ${cp.order}/${rehab.checkpointsRequired}", color = NoirGraphite)
                                }
                            } else {
                                val waitStr = rehab?.nextCheckpointInMinutes?.let {
                                    "Следующий этап через ${GameViewModel.formatMinutes(it)}"
                                } ?: "Ожидание выписки..."
                                Text(waitStr, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
                            }
                        }
                    }
                    state.isSleeping -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onWakeUpClick,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Разбудить Харри", style = MaterialTheme.typography.titleSmall, color = NoirGraphite)
                            }
                            primaryActions.firstOrNull()?.let { insomnia ->
                                ContextActionButton(
                                    item = insomnia,
                                    onClick = { onActionClick(insomnia.action.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    else -> {
                        val visibleList = if (showAllBasic) primaryActions else primaryActions.take(3)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            visibleList.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        ContextActionButton(
                                            item = item,
                                            onClick = { onActionClick(item.action.id) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                            if (primaryActions.size > 3) {
                                Text(
                                    text = if (showAllBasic) "Скрыть ▲" else "Спортзал / Врач ▼",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NoirTextSecondary,
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .clickable { showAllBasic = !showAllBasic }
                                        .padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextActionButton(
    item: HomeActionUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val enabled = item.availability.isAvailable
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (enabled) NoirCard else Color(0xFF16191F)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = item.action.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) NoirTextPrimary else NoirTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!enabled && !item.availability.disabledReason.isNullOrBlank()) {
                Text(
                    text = item.availability.disabledReason,
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
