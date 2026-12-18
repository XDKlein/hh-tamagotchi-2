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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.data.model.OutgoingSmsTemplateDef
import no.oslo.sofiesgate5.data.model.SmsReplyOption
import no.oslo.sofiesgate5.data.model.SmsThreadState
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSlate
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModel

@Composable
fun ChatThreadScreen(
    thread: SmsThreadState,
    outgoingTemplates: List<OutgoingSmsTemplateDef>,
    outgoingCooldownMinutes: Long,
    formatTime: (Long) -> String,
    remainingMinutesUntil: (Long) -> Long,
    onReply: (messageId: String, reply: SmsReplyOption) -> Unit,
    onSendOutgoing: (OutgoingSmsTemplateDef) -> Unit,
    onBack: () -> Unit
) {
    val pendingReplyMsg = thread.messages.lastOrNull {
        it.isFromContact && !it.isAnswered && !it.isIgnored && it.replies.isNotEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoirGraphite)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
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
            Column {
                Text(thread.contactName, style = MaterialTheme.typography.titleMedium, color = NoirTextPrimary)
                val roleHint = when (thread.senderId.lowercase()) {
                    "ivana" -> "Психолог, Барнехус"
                    "philip" -> "Сын Иваны"
                    "ellen" -> "Полиция Осло"
                    "waaler" -> "Инспектор (соперник)"
                    else -> "Служебный / внешний контакт"
                }
                Text(roleHint, style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (thread.messages.isEmpty()) {
                item {
                    Text(
                        text = "Переписка пока пуста. Выберите сообщение ниже, чтобы написать от лица Харри.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextMuted,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
            items(thread.messages, key = { it.id }) { msg ->
                val align = if (msg.isFromContact) Alignment.CenterStart else Alignment.CenterEnd
                val bg = if (msg.isFromContact) NoirCard else Color(0xFF283442)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .border(
                                1.dp,
                                if (msg.isIgnored) NoirCrimson else NoirBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatTime(msg.timestampMillis), style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                            if (msg.isIgnored) {
                                Text("Проигнорировано", style = MaterialTheme.typography.labelSmall, color = NoirCrimson)
                            }
                        }
                    }
                }
            }
        }

        if (pendingReplyMsg != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NoirSlate)
                    .border(1.dp, NoirBorder)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ВЫБЕРИ ОТВЕТ:", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    pendingReplyMsg.ignoreDeadlineMillis?.let { dl ->
                        val rem = remainingMinutesUntil(dl)
                        Text(
                            text = "Сгорит через ${GameViewModel.formatMinutes(rem)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (rem <= 30) NoirCrimson else NoirTextSecondary
                        )
                    }
                }
                pendingReplyMsg.replies.forEach { reply ->
                    OutlinedButton(
                        onClick = { onReply(pendingReplyMsg.id, reply) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(reply.text, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary)
                    }
                }
            }
        } else if (outgoingTemplates.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NoirSlate)
                    .border(1.dp, NoirBorder)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("НАПИСАТЬ ОТ ХАРРИ:", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    if (outgoingCooldownMinutes > 0L) {
                        Text(
                            text = "Через ${GameViewModel.formatMinutes(outgoingCooldownMinutes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted
                        )
                    }
                }
                val canSend = outgoingCooldownMinutes <= 0L
                outgoingTemplates.forEach { tpl ->
                    OutlinedButton(
                        onClick = { onSendOutgoing(tpl) },
                        enabled = canSend,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = tpl.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (canSend) NoirTextPrimary else NoirTextMuted
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Нет сообщений, ожидающих ответа.",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp)
            )
        }
    }
}
