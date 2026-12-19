package no.oslo.sofiesgate5.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.data.model.ThoughtMoodOption
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSlate
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary

@Composable
fun AddThoughtDialog(
    onSave: (text: String, moodCode: String) -> Boolean,
    onDismiss: () -> Unit
) {
    var thoughtText by remember { mutableStateOf("") }
    var selectedMood by remember { mutableStateOf(ThoughtMoodOption.ANY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoirCard,
        title = {
            Text("Добавить мысль Харри", style = MaterialTheme.typography.titleMedium, color = NoirAmber)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Мысль будет случайно всплывать на главном экране в подходящем состоянии.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirTextSecondary
                )
                OutlinedTextField(
                    value = thoughtText,
                    onValueChange = { if (it.length <= 260) thoughtText = it },
                    placeholder = { Text("Например: Снова дождь. И снова пачка почти пуста...", style = MaterialTheme.typography.bodySmall) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = NoirTextPrimary)
                )
                Text("Когда может появляться:", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThoughtMoodOption.entries.forEach { option ->
                        val active = selectedMood == option
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) NoirGraphite else NoirTextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) NoirAmber else NoirSlate)
                                .border(1.dp, if (active) NoirAmber else NoirBorder, RoundedCornerShape(6.dp))
                                .clickable { selectedMood = option }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (onSave(thoughtText, selectedMood.code)) {
                        onDismiss()
                    }
                }
            ) {
                Text("Добавить", color = NoirAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = NoirTextSecondary)
            }
        }
    )
}
