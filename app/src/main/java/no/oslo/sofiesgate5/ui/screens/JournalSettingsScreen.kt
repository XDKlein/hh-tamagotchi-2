package no.oslo.sofiesgate5.ui.screens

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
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
    onOpenSettings: () -> Unit
) {
    val state = snapshot.gameState
    var selectedFilter by remember { mutableStateOf("ALL") }

    val filters = remember {
        listOf(
            JournalFilterTab("ALL", "Все"),
            JournalFilterTab("CASE", "Дело"),
            JournalFilterTab("SMS", "SMS"),
            JournalFilterTab("DAILY", "Быт и сны"),
            JournalFilterTab("CRISIS", "Кризисы")
        )
    }

    val filteredJournal = remember(state.journal, selectedFilter) {
        when (selectedFilter) {
            "ALL" -> state.journal
            "CRISIS" -> state.journal.filter { it.category in setOf("CRISIS", "REHAB", "CONFLICT") }
            else -> state.journal.filter { it.category == selectedFilter }
        }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ЖУРНАЛ", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    Text("Хроника Осло", style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    text = "Настройки ⚙",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirAmber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NoirCard)
                        .border(1.dp, NoirAmber.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable { onOpenSettings() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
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
            items(filteredJournal.take(100)) { entry ->
                val isCritical = entry.category in setOf("CRISIS", "REHAB", "CONFLICT")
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

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}
