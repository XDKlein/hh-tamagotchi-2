package no.oslo.sofiesgate5.ui.screens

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSage
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

@Composable
fun CaseFolderScreen(
    snapshot: MainUiSnapshot,
    onContinueCase: () -> Unit,
    formatTime: (Long) -> String
) {
    val state = snapshot.gameState
    val active = state.activeCase
    val caseDef = snapshot.activeCaseDef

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
            Text(
                text = "ПАПКА ДЕЛА",
                style = MaterialTheme.typography.labelSmall,
                color = NoirAmber
            )
            Text(
                text = "Убойный отдел Осло",
                style = MaterialTheme.typography.headlineSmall
            )
        }

        item {
            if (active != null && caseDef != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "АКТИВНОЕ РАССЛЕДОВАНИЕ",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirAmber
                    )
                    Text(
                        text = caseDef.title,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (caseDef.subtitle.isNotBlank()) {
                        Text(
                            text = caseDef.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextSecondary
                        )
                    }
                    Text(
                        text = caseDef.synopsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (active.insomniaBonusReady) {
                        Text(
                            text = "Ночная заметка готова: +10 к следующей проверке.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirSage
                        )
                    }
                    if (state.alcoholStage == AlcoholStage.BINGE || state.alcoholStage == AlcoholStage.REHAB) {
                        Text(
                            text = "Расследование приостановлено из-за состояния Харри (${state.alcoholStage.displayLabel}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirCrimson
                        )
                    } else {
                        Button(
                            onClick = onContinueCase,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Продолжить расследование", color = NoirGraphite)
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
                    Text("Нет активного дела", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Закрыто дел: ${state.closedCases.size}. Новые дела и импорт .json подключатся на следующих этапах.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary
                    )
                }
            }
        }

        if (active != null) {
            item {
                Text(
                    text = "УЛИКИ (${active.discoveredClues.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary
                )
            }
            items(active.discoveredClues, key = { it.id }) { clue ->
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
                            text = if (clue.hasContradiction) "ОБНОВЛЕНО" else clue.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (clue.hasContradiction) NoirCrimson else NoirAmber
                        )
                    }
                    Text(
                        text = clue.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary
                    )
                }
            }
        }

        if (state.closedCases.isNotEmpty()) {
            item {
                HorizontalDivider(color = NoirBorder)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "АРХИВ ЗАКРЫТЫХ ДЕЛ",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirTextSecondary
                )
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
