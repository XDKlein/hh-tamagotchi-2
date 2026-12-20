package no.oslo.sofiesgate5.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSage
import no.oslo.sofiesgate5.ui.theme.NoirSteel
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModel
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

@Composable
fun CaseFolderScreen(
    snapshot: MainUiSnapshot,
    onContinueCase: () -> Unit,
    onStartNextCase: () -> Unit,
    onApproveOvertime: () -> Unit,
    onDeclineOvertime: () -> Unit,
    onImportCaseJson: (Uri) -> Unit,
    onLaunchDlcJustice: () -> Unit,
    onRestartDlcJustice: () -> Unit,
    onReturnToMainCampaign: () -> Unit,
    formatTime: (Long) -> String
) {
    val state = snapshot.gameState
    val active = state.activeCase
    val caseDef = snapshot.activeCaseDef
    val caseLog = state.journal.filter { it.category == "CASE" }.take(8)
    val isDlc = snapshot.activeCampaign == CampaignMode.DLC_JUSTICE

    val importCaseLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCaseJson(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirGraphite)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (isDlc) "ДОПОЛНЕНИЕ" else "ПАПКА ДЕЛА",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirAmber
                    )
                    Text(
                        text = if (isDlc) "DLC: Справедливость" else "Убойный отдел Осло",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                Text(
                    text = "Дел: ${state.closedCases.size}/${snapshot.totalCasesAvailable}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        // DLC Justice launch / status card
        item {
            if (!isDlc) {
                val meta = snapshot.campaignMeta
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E191C))
                        .border(1.dp, NoirAmber.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("СПЕЦИАЛЬНАЯ ГЛАВА • DLC", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                        if (meta.dlcJusticeCompleted) {
                            Text("ПРОЙДЕНО", style = MaterialTheme.typography.labelSmall, color = NoirSage)
                        }
                    }
                    Text("Справедливость", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Отдельное линейное расследование о гибели бывшего мужа Иваны. Основная игра ставится на паузу.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onLaunchDlcJustice,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            val label = when {
                                meta.dlcJusticeCompleted -> "Открыть DLC"
                                meta.dlcJusticeStarted -> "Продолжить DLC"
                                else -> "Начать «Справедливость»"
                            }
                            Text(label, color = NoirGraphite)
                        }
                        if (meta.dlcJusticeStarted || meta.dlcJusticeCompleted) {
                            OutlinedButton(
                                onClick = onRestartDlcJustice,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Заново", color = NoirTextPrimary)
                            }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onReturnToMainCampaign,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Вернуться в основную игру", color = NoirAmber)
                }
            }
        }

        item {
            if (active != null && caseDef != null) {
                val currentStage = caseDef.nodes.firstOrNull { it.id == active.currentNodeId }?.stageTitle ?: ""
                val waitMin = snapshot.caseNextStepWaitMinutes
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (snapshot.isCaseStepReadyToOpen) "НОВЫЙ ЭТАП ГОТОВ" else "АКТИВНОЕ РАССЛЕДОВАНИЕ",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (snapshot.isCaseStepReadyToOpen) NoirSage else NoirAmber
                        )
                        Text(
                            text = "Ошибок: ${active.errorCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active.errorCount > 0) NoirCrimson else NoirTextSecondary
                        )
                    }
                    Text(caseDef.title, style = MaterialTheme.typography.titleMedium)
                    if (currentStage.isNotBlank()) {
                        val stagePrefix = if (waitMin > 0L) "Следующий этап" else "Этап"
                        Text("$stagePrefix: $currentStage", style = MaterialTheme.typography.bodySmall, color = NoirAmber)
                    }
                    Text(caseDef.synopsis, style = MaterialTheme.typography.bodyMedium)

                    if (state.scheduledCaseMessages.any { it.caseId == caseDef.id }) {
                        Text(
                            text = "Ожидаются новые сообщения от коллег или свидетелей...",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextSecondary
                        )
                    }
                    if (active.insomniaBonusReady) {
                        Text(
                            text = "В папке есть свежая ночная заметка.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirSage
                        )
                    }

                    when {
                        state.alcoholStage == AlcoholStage.BINGE || state.alcoholStage == AlcoholStage.REHAB -> {
                            Text(
                                text = "Расследование приостановлено — ${state.alcoholStage.displayLabel.lowercase()}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirCrimson
                            )
                        }
                        waitMin > 0L -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF171D26))
                                    .border(
                                        1.dp,
                                        if (snapshot.caseTimerFrozen) NoirAmber else NoirSteel,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val header = when {
                                    snapshot.caseOvertimeActive -> "СВЕРХУРОЧНАЯ СМЕНА • ${GameViewModel.formatMinutes(waitMin).uppercase()}"
                                    snapshot.caseTimerFrozen -> "ТАЙМЕР НА ПАУЗЕ • ${GameViewModel.formatMinutes(waitMin).uppercase()}"
                                    else -> "СЛЕДУЮЩИЙ ЭТАП ЧЕРЕЗ ${GameViewModel.formatMinutes(waitMin).uppercase()}"
                                }
                                Text(header, style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                                if (snapshot.caseWaitingReason.isNotBlank()) {
                                    Text(
                                        text = snapshot.caseWaitingReason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirTextSecondary
                                    )
                                }
                                if (snapshot.caseOvertimeActive) {
                                    Text(
                                        text = "Харри работает сверхурочно. Можно прервать и уйти домой.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirSage
                                    )
                                    OutlinedButton(
                                        onClick = onDeclineOvertime,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Прервать сверхурочную", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                                    }
                                } else if (snapshot.caseTimerFrozen && !state.isSleeping) {
                                    Text(
                                        text = "Рабочий день окончен. Таймер продолжит идти в 09:00 следующего рабочего дня, либо можно остаться сверхурочно.",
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
                                            Text("Остаться сверхурочно", style = MaterialTheme.typography.labelSmall, color = NoirGraphite)
                                        }
                                        if (snapshot.caseOvertimePromptPending) {
                                            OutlinedButton(
                                                onClick = onDeclineOvertime,
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Ждать 09:00", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = onContinueCase,
                                enabled = false,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (snapshot.caseTimerFrozen) "На паузе до 09:00" else "Ожидание этапа • ${GameViewModel.formatMinutes(waitMin)}",
                                    color = NoirTextMuted
                                )
                            }
                        }
                        else -> {
                            Button(
                                onClick = onContinueCase,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                val btnLabel = if (snapshot.isCaseStepReadyToOpen && currentStage.isNotBlank()) {
                                    "Открыть этап: $currentStage"
                                } else {
                                    "Продолжить расследование"
                                }
                                Text(btnLabel, color = NoirGraphite)
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(if (isDlc) "Дополнение завершено" else "Нет активного дела", style = MaterialTheme.typography.titleMedium)
                    if (!snapshot.nextAvailableCaseTitle.isNullOrBlank()) {
                        Text(
                            text = "В отделе ждёт новое расследование: «${snapshot.nextAvailableCaseTitle}».",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextPrimary
                        )
                        Button(
                            onClick = onStartNextCase,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Взять дело «${snapshot.nextAvailableCaseTitle}»", color = NoirGraphite)
                        }
                    } else if (isDlc) {
                        Text(
                            text = "История «Справедливости» закрыта. Новые воспоминания разблокированы в основной игре.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirSage
                        )
                        Button(
                            onClick = onReturnToMainCampaign,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Вернуться в основную игру", color = NoirGraphite)
                        }
                    } else {
                        Text(
                            text = "Все доступные дела раскрыты. Новое дело можно импортировать ниже.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { importCaseLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(if (isDlc) "Импортировать дело для DLC" else "Импортировать дело JSON", color = NoirAmber)
            }
        }

        if (active != null) {
            item {
                Text(
                    text = "УЛИКИ И ЗАЦЕПКИ • ${active.discoveredClues.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary
                )
            }
            items(active.discoveredClues, key = { it.id }) { clue ->
                val catRu = when (clue.category.uppercase()) {
                    "FORENSIC" -> "ЭКСПЕРТИЗА"
                    "TESTIMONY" -> "ПОКАЗАНИЯ"
                    "LEAD" -> "ЗАЦЕПКА"
                    else -> "УЛИКА"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(NoirCard)
                        .border(
                            1.dp,
                            if (clue.hasContradiction) NoirCrimson else NoirBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(clue.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (clue.hasContradiction) "ПРОТИВОРЕЧИЕ" else catRu,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (clue.hasContradiction) NoirCrimson else NoirAmber
                        )
                    }
                    Text(clue.description, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                }
            }
        }

        if (caseLog.isNotEmpty()) {
            item {
                HorizontalDivider(color = NoirBorder)
                Spacer(modifier = Modifier.height(4.dp))
                Text("ХРОНОЛОГИЯ РАССЛЕДОВАНИЯ", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
            }
            items(caseLog) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(NoirCard)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(formatTime(entry.timestampMillis), style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Text(entry.text, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                }
            }
        }

        if (state.closedCases.isNotEmpty()) {
            item {
                HorizontalDivider(color = NoirBorder)
                Spacer(modifier = Modifier.height(4.dp))
                Text("АРХИВ ЗАКРЫТЫХ ДЕЛ", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
            }
            items(state.closedCases, key = { "${it.caseId}_${it.closedAtMillis}" }) { closed ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(closed.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (closed.solvedByInsight) "ОЗАРЕНИЕ" else formatTime(closed.closedAtMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirSage
                        )
                    }
                    Text(closed.summary, style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
