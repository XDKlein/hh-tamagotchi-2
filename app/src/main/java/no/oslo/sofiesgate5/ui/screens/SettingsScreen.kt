package no.oslo.sofiesgate5.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.data.storage.CustomContentKind
import no.oslo.sofiesgate5.data.storage.CustomContentManager
import no.oslo.sofiesgate5.ui.components.AddThoughtDialog
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSlate
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

@Composable
fun SettingsScreen(
    snapshot: MainUiSnapshot,
    onBack: () -> Unit,
    onToggleIdleBreathing: (Boolean) -> Unit,
    onToggleQuietHours: (Boolean) -> Unit,
    onToggleHideBuiltInEvents: (Boolean) -> Unit,
    onToggleHideBuiltInSms: (Boolean) -> Unit,
    onToggleHideBuiltInThoughts: (Boolean) -> Unit,
    onImportCustomJson: (Uri, CustomContentKind, CampaignMode) -> Unit,
    onSaveCustomEventJson: (String) -> Boolean,
    onLaunchDlcJustice: () -> Unit,
    onRestartDlcJustice: () -> Unit,
    onAddCustomThought: (String, String) -> Boolean,
    onDeleteCustomThought: (String) -> Unit,
    onClearCustomContent: () -> Unit,
    onExportSaveUri: (Uri) -> Unit,
    onImportSaveUri: (Uri) -> Unit,
    onDebugShiftHours: (Int) -> Unit,
    onDebugResetCooldowns: () -> Unit,
    onDebugForceStage: (AlcoholStage) -> Unit,
    onDebugSendTestSms: () -> Unit,
    onDebugTriggerSpecialEvent: (String) -> Unit,
    onDebugToggleDlcCompleted: () -> Unit,
    onDebugResetStats: () -> Unit
) {
    val state = snapshot.gameState
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMillis by remember { mutableLongStateOf(0L) }
    var showDebugDialog by remember { mutableStateOf(false) }
    var showCreateEventDialog by remember { mutableStateOf(false) }
    var showAddThoughtDialog by remember { mutableStateOf(false) }
    var eventJsonDraft by remember { mutableStateOf(CustomContentManager.SAMPLE_CUSTOM_EVENT_JSON) }

    val importCaseLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.CASE, CampaignMode.MAIN) }

    val importEventsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.DAILY_EVENTS, CampaignMode.MAIN) }

    val importMessagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.MESSAGES_POOL, CampaignMode.MAIN) }

    val importThoughtsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.THOUGHTS, CampaignMode.MAIN) }

    val importDlcCaseLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.CASE, CampaignMode.DLC_JUSTICE) }

    val importDlcEventsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.DAILY_EVENTS, CampaignMode.DLC_JUSTICE) }

    val importDlcMessagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.MESSAGES_POOL, CampaignMode.DLC_JUSTICE) }

    val importDlcThoughtsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportCustomJson(uri, CustomContentKind.THOUGHTS, CampaignMode.DLC_JUSTICE) }

    val exportSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportSaveUri(uri) }

    val importSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportSaveUri(uri) }

    if (showDebugDialog) {
        DebugPanelDialog(
            currentClockHeader = snapshot.formattedClockHeader,
            onShiftHours = onDebugShiftHours,
            onResetCooldowns = onDebugResetCooldowns,
            onForceStage = onDebugForceStage,
            onSendTestSms = onDebugSendTestSms,
            onTriggerSpecialEvent = onDebugTriggerSpecialEvent,
            dlcCompleted = snapshot.campaignMeta.dlcJusticeCompleted,
            onToggleDlcCompleted = onDebugToggleDlcCompleted,
            onResetStats = onDebugResetStats,
            onDismiss = { showDebugDialog = false }
        )
    }

    if (showAddThoughtDialog) {
        AddThoughtDialog(
            onSave = onAddCustomThought,
            onDismiss = { showAddThoughtDialog = false }
        )
    }

    if (showCreateEventDialog) {
        AlertDialog(
            onDismissRequest = { showCreateEventDialog = false },
            containerColor = NoirCard,
            title = {
                Text("Создать разветвлённый ивент (JSON)", style = MaterialTheme.typography.titleMedium, color = NoirAmber)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Поддерживаются ветки nodes + entryNodeId, концовки VICTORY / PARTIAL / DEFEAT и недельные бытовые проблемы (weeklyDomesticEvents).",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary
                    )
                    OutlinedTextField(
                        value = eventJsonDraft,
                        onValueChange = { eventJsonDraft = it },
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        textStyle = MaterialTheme.typography.labelSmall.copy(color = NoirTextPrimary)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (onSaveCustomEventJson(eventJsonDraft)) {
                            showCreateEventDialog = false
                        }
                    }
                ) {
                    Text("Сохранить ивент", color = NoirAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateEventDialog = false }) {
                    Text("Отмена", color = NoirTextSecondary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirGraphite)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Dedicated Settings Window Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NoirSlate)
                .border(1.dp, NoirBorder)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "← Назад",
                style = MaterialTheme.typography.titleSmall,
                color = NoirAmber,
                modifier = Modifier.clickable { onBack() }
            )
            Text(
                text = "Настройки и контент",
                style = MaterialTheme.typography.titleMedium,
                color = NoirTextPrimary
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            // 1. General behavior toggles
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
                    Text("ИНТЕРФЕЙС И УВЕДОМЛЕНИЯ", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    SettingsSwitchRow(
                        title = "Дыхание спрайта (idle)",
                        subtitle = "Плавное смещение персонажа на экране",
                        checked = state.settings.idleBreathingEnabled,
                        onCheckedChange = onToggleIdleBreathing
                    )
                    HorizontalDivider(color = NoirBorder)
                    SettingsSwitchRow(
                        title = "Тихие часы (23:00–07:00)",
                        subtitle = "Не вибрировать пушами ночью",
                        checked = state.settings.quietHoursEnabled,
                        onCheckedChange = onToggleQuietHours
                    )
                }
            }

            // 2. Built-in vs Custom-Only toggles
            item {
                val counts = snapshot.customCounts
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("РЕЖИМ КОНТЕНТА (КАСТОМ / ВСТРОЕННОЕ)", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    SettingsSwitchRow(
                        title = "Скрыть встроенные ивенты",
                        subtitle = "Использовать только кастомные ивенты и бытовые проблемы (своих: ${counts.customSpecialEventsCount})",
                        checked = state.settings.hideBuiltInEvents,
                        onCheckedChange = onToggleHideBuiltInEvents
                    )
                    HorizontalDivider(color = NoirBorder)
                    SettingsSwitchRow(
                        title = "Скрыть встроенные SMS",
                        subtitle = "Только загруженные паки переписок (паков: ${counts.messagePacksCount})",
                        checked = state.settings.hideBuiltInSms,
                        onCheckedChange = onToggleHideBuiltInSms
                    )
                    HorizontalDivider(color = NoirBorder)
                    SettingsSwitchRow(
                        title = "Скрыть встроенные мысли",
                        subtitle = "Показывать только добавленные вами мысли (своих: ${counts.customThoughtsCount})",
                        checked = state.settings.hideBuiltInThoughts,
                        onCheckedChange = onToggleHideBuiltInThoughts
                    )
                }
            }

            // 3. JSON Content & Weekly Domestic Importer
            item {
                val counts = snapshot.customCounts
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("ПОЛЬЗОВАТЕЛЬСКИЕ ИВЕНТЫ И JSON", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Text(
                        text = "Загружено: дел ${counts.casesCount} • паков ивентов ${counts.eventsPacksCount} (недельных бытовых: ${counts.customWeeklyDomesticCount}) • SMS ${counts.messagePacksCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary
                    )

                    OutlinedButton(
                        onClick = { showCreateEventDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Создать разветвлённый ивент (JSON редактор)", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { importEventsLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Импорт ивентов / быта", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                        OutlinedButton(
                            onClick = { importCaseLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Импорт дела", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                    }

                    OutlinedButton(
                        onClick = { importMessagesLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Импорт пака SMS (.json)", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                    }

                    if (counts.total > 0) {
                        OutlinedButton(
                            onClick = onClearCustomContent,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Очистить все загруженные JSON паки", style = MaterialTheme.typography.labelSmall, color = NoirCrimson)
                        }
                    }
                }
            }

            // 4. Harry's Thoughts Manager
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
                    Text("СЛУЧАЙНЫЕ МЫСЛИ ХАРРИ", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAddThoughtDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("+ Добавить мысль", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                        }
                        OutlinedButton(
                            onClick = { importThoughtsLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Импорт мыслей (.json)", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                    }

                    if (snapshot.userCustomThoughts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "ВАШИ МЫСЛИ (${snapshot.userCustomThoughts.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirTextSecondary
                            )
                            snapshot.userCustomThoughts.take(12).forEach { th ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(NoirGraphite)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "[${th.mood}] ${th.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirTextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "✕",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NoirCrimson,
                                        modifier = Modifier
                                            .clickable { onDeleteCustomThought(th.id) }
                                            .padding(start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4.5 DLC: Justice content management
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statusStr = if (snapshot.campaignMeta.dlcJusticeCompleted) "пройдено" else "не пройдено"
                    Text("DLC: СПРАВЕДЛИВОСТЬ • $statusStr", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Text(
                        text = "Загружено файлов для DLC: ${snapshot.dlcCustomFilesCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onLaunchDlcJustice,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Открыть DLC", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                        }
                        OutlinedButton(
                            onClick = onRestartDlcJustice,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Сбросить DLC", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { importDlcCaseLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Дело DLC", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                        OutlinedButton(
                            onClick = { importDlcEventsLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Ивенты DLC", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { importDlcMessagesLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("SMS DLC", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                        OutlinedButton(
                            onClick = { importDlcThoughtsLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Мысли DLC", style = MaterialTheme.typography.labelSmall, color = NoirTextPrimary)
                        }
                    }
                }
            }

            // 5. Save File Export / Import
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
                    Text("СОХРАНЕНИЯ ПРОГРЕССА", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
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
                }
            }

            // 6. Hidden Debug Panel trigger (5 rapid taps on version)
            item {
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
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
