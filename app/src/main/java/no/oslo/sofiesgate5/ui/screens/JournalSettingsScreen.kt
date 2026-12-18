package no.oslo.sofiesgate5.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.BuildConfig
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

@Composable
fun JournalSettingsScreen(
    snapshot: MainUiSnapshot,
    formatTime: (Long) -> String,
    onToggleIdleBreathing: (Boolean) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onDebugShiftHours: (Int) -> Unit,
    onDebugResetCooldowns: () -> Unit,
    onDebugForceStage: (AlcoholStage) -> Unit,
    onDebugSendTestSms: () -> Unit,
    onDebugResetStats: () -> Unit
) {
    val state = snapshot.gameState
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMillis by remember { mutableLongStateOf(0L) }
    var showDebugDialog by remember { mutableStateOf(false) }

    if (showDebugDialog) {
        DebugPanelDialog(
            currentClockHeader = snapshot.formattedClockHeader,
            onShiftHours = onDebugShiftHours,
            onResetCooldowns = onDebugResetCooldowns,
            onForceStage = onDebugForceStage,
            onSendTestSms = onDebugSendTestSms,
            onResetStats = onDebugResetStats,
            onDismiss = { showDebugDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirGraphite)
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("ЖУРНАЛ И НАСТРОЙКИ", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
            Text("Хроника Осло", style = MaterialTheme.typography.headlineSmall)
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NoirCard)
                    .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Дыхание спрайта (idle)", style = MaterialTheme.typography.titleSmall)
                        Text("Плавное смещение персонажа", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = state.settings.idleBreathingEnabled,
                        onCheckedChange = onToggleIdleBreathing
                    )
                }
                HorizontalDivider(color = NoirBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Тихие часы (23:00–07:00)", style = MaterialTheme.typography.titleSmall)
                        Text("Не вибрировать пушами ночью", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = state.settings.quietHoursEnabled,
                        onCheckedChange = onToggleQuietHours
                    )
                }
            }
        }

        item {
            Text(
                text = "ПОСЛЕДНИЕ СОБЫТИЯ (${state.journal.size})",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextSecondary
            )
        }

        if (state.journal.isEmpty()) {
            item {
                Text("Журнал пока пуст.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
            }
        } else {
            items(state.journal.take(40)) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "${formatTime(entry.timestampMillis)} • ${entry.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirAmber
                    )
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Sofies gate 5 • v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMillis > 1600L) {
                            tapCount = 1
                        } else {
                            tapCount += 1
                        }
                        lastTapMillis = now
                        if (tapCount >= 5) {
                            tapCount = 0
                            showDebugDialog = true
                        }
                    }
                    .padding(vertical = 10.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
