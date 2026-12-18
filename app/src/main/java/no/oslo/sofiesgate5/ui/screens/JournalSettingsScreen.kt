package no.oslo.sofiesgate5.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import no.oslo.sofiesgate5.data.storage.CustomContentKind
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

private data class JournalFilterTab(val code: String, val label: String)

@Composable
fun JournalSettingsScreen(
    snapshot: MainUiSnapshot,
    formatTime: (Long) -> String,
    onToggleIdleBreathing: (Boolean) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onImportCustomJson: (Uri, CustomContentKind) -> Unit,
    onClearCustomContent: () -> Unit,
    onExportSaveUri: (Uri) -> Unit,
    onImportSaveUri: (Uri) -> Unit,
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
    var selectedFilter by remember { mutableStateOf("ALL") }

    val importEventsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.DAILY_EVENTS) }

    val importMessagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.MESSAGES_POOL) }

    val exportSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportSaveUri(uri) }

    val importSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportSaveUri(uri) }

    val filters = remember {
        listOf(
            JournalFilterTab("ALL", "Все"),
            JournalFilterTab("CASE", "Дело"),
            JournalFilterTab("SMS", "SMS"),
            JournalFilterTab("DAILY", "Быт"),
            JournalFilterTab("CRISIS", "Кризисы")
        )
    }

    val filteredJournal = remember(state.journal, selectedFilter) {
        when (selectedFilter) {
            "ALL" -> state.journal
            "CRISIS" -> state.journal.filter { it.category == "CRISIS" || it.category == "REHAB" }
            else -> state.journal.filter { it.category == selectedFilter }
        }
    }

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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NoirCard)
                    .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("КОНТЕНТ И СОХРАНЕНИЯ (.JSON)", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                val counts = snapshot.customCounts
                Text(
                    text = "Пользовательские файлы: дел ${counts.casesCount} • событий ${counts.eventsPacksCount} • SMS-паков ${counts.messagePacksCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { importEventsLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Импорт событий", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                    }
                    OutlinedButton(
                        onClick = { importMessagesLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Импорт SMS", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportSaveLauncher.launch("sofies_gate_5_save.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Экспорт сейва", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    }
                    OutlinedButton(
                        onClick = { importSaveLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Импорт сейва", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    }
                }

                if (counts.total > 0) {
                    OutlinedButton(
                        onClick = onClearCustomContent,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Очистить загруженные .json паки", style = MaterialTheme.typography.labelSmall, color = NoirCrimson)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { tab ->
                    val active = selectedFilter == tab.code
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) NoirGraphite else NoirTextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) NoirAmber else NoirCard)
                            .border(1.dp, if (active) NoirAmber else NoirBorder, RoundedCornerShape(6.dp))
                            .clickable { selectedFilter = tab.code }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        item {
            Text(
                text = "ЗАПИСИ (${filteredJournal.size})",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextSecondary
            )
        }

        if (filteredJournal.isEmpty()) {
            item {
                Text("В этой категории пока нет записей.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
            }
        } else {
            items(filteredJournal.take(60)) { entry ->
                val isCritical = entry.category == "CRISIS" || entry.category == "REHAB"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(NoirCard)
                        .border(1.dp, if (isCritical) NoirCrimson else NoirBorder, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "${formatTime(entry.timestampMillis)} • ${entry.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCritical) NoirCrimson else NoirAmber
                    )
                    Text(entry.text, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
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
