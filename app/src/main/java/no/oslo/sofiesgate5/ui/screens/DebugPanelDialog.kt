package no.oslo.sofiesgate5.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary

@Composable
fun DebugPanelDialog(
    currentClockHeader: String,
    onShiftHours: (Int) -> Unit,
    onResetCooldowns: () -> Unit,
    onForceStage: (AlcoholStage) -> Unit,
    onSendTestSms: () -> Unit,
    onTriggerSpecialEvent: (String) -> Unit,
    dlcCompleted: Boolean,
    onToggleDlcCompleted: () -> Unit,
    onResetStats: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoirCard,
        title = {
            Column {
                Text("DEBUG • ClockProvider", style = MaterialTheme.typography.titleMedium, color = NoirAmber)
                Text(currentClockHeader, style = MaterialTheme.typography.labelSmall)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { onShiftHours(1) }, modifier = Modifier.weight(1f)) {
                        Text("+1 час", color = NoirTextPrimary)
                    }
                    OutlinedButton(onClick = { onShiftHours(4) }, modifier = Modifier.weight(1f)) {
                        Text("+4 часа", color = NoirTextPrimary)
                    }
                }
                OutlinedButton(onClick = onResetCooldowns, modifier = Modifier.fillMaxWidth()) {
                    Text("Сбросить кулдауны и таймеры", color = NoirTextPrimary)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onForceStage(AlcoholStage.BINGE) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NoirCrimson)
                    ) {
                        Text("Запой", color = NoirCrimson)
                    }
                    OutlinedButton(
                        onClick = { onForceStage(AlcoholStage.REHAB) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Рехаб", color = NoirAmber)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onTriggerSpecialEvent("RIVAL") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Воллер", color = NoirCrimson, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onTriggerSpecialEvent("PROBLEM") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Проблема", color = NoirAmber, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { onTriggerSpecialEvent("DREAM") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Сон", color = NoirTextPrimary, style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedButton(
                    onClick = { onTriggerSpecialEvent("WEEKLY_DOMESTIC") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Недельная бытовая проблема", color = NoirAmber)
                }
                OutlinedButton(onClick = onSendTestSms, modifier = Modifier.fillMaxWidth()) {
                    Text("Вызвать тестовое SMS", color = NoirTextPrimary)
                }
                OutlinedButton(onClick = onToggleDlcCompleted, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (dlcCompleted) "DLC «Справедливость»: пройдено ✓" else "Отметить DLC пройденным",
                        color = NoirAmber
                    )
                }
                OutlinedButton(onClick = onResetStats, modifier = Modifier.fillMaxWidth()) {
                    Text("Сбросить статы и трезвость", color = NoirTextPrimary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = NoirAmber)
            }
        }
    )
}
