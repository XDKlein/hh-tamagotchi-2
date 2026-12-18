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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.data.model.SmsThreadState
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
import no.oslo.sofiesgate5.ui.viewmodel.HomeActionUi
import no.oslo.sofiesgate5.ui.viewmodel.MainUiSnapshot

@Composable
fun PeopleAndSmsScreen(
    snapshot: MainUiSnapshot,
    onSocialActionClick: (String) -> Unit,
    onOpenThread: (String) -> Unit,
    onOpenCrisisClick: () -> Unit,
    remainingMinutesUntil: (Long) -> Long,
    formatTime: (Long) -> String
) {
    val state = snapshot.gameState
    fun findAct(id: String): HomeActionUi? = snapshot.homeActions.firstOrNull { it.action.id == id }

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
            Text("ЛЮДИ И SMS", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
            Text("Контакты Харри", style = MaterialTheme.typography.headlineSmall)
        }

        if (state.pendingInvitations.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF232018))
                        .border(1.dp, NoirAmber, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("АКТИВНЫЕ ПРИГЛАШЕНИЯ / ОБЕЩАНИЯ", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                    state.pendingInvitations.forEach { inv ->
                        val rem = remainingMinutesUntil(inv.deadlineMillis)
                        Text(
                            text = "• ${inv.title} — успеть за ${GameViewModel.formatMinutes(rem)} (иначе минус к отношениям)",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirTextPrimary
                        )
                    }
                }
            }
        }

        if (state.alcoholStage == AlcoholStage.BINGE) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF28171A))
                        .border(1.dp, NoirCrimson, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Мирные встречи с Иваной и Филиппом заблокированы во время запоя.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirTextPrimary
                    )
                    if (snapshot.bingeStatus?.availableCrisis != null) {
                        Button(
                            onClick = onOpenCrisisClick,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirCrimson, contentColor = NoirTextPrimary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Перейти к кризисному событию")
                        }
                    }
                }
            }
        }

        item {
            ContactRelationCard(
                name = "Ивана",
                role = "Психолог, Барнехус",
                relation = state.ivanaRelation,
                barColor = NoirAmber,
                actions = listOfNotNull(findAct("act_ivana_call"), findAct("act_ivana_cafe"), findAct("act_joint_dinner")),
                onActionClick = onSocialActionClick,
                onOpenSms = { onOpenThread("ivana") }
            )
        }
        item {
            ContactRelationCard(
                name = "Филипп",
                role = "Сын Иваны, 12 лет",
                relation = state.philipRelation,
                barColor = NoirSage,
                actions = listOfNotNull(findAct("act_philip_cafe"), findAct("act_hockey_philip")),
                onActionClick = onSocialActionClick,
                onOpenSms = { onOpenThread("philip") }
            )
        }
        item {
            ContactRelationCard(
                name = "Эллен",
                role = "Напарница, полиция Осло",
                relation = state.ellenRelation,
                barColor = NoirSteel,
                actions = listOfNotNull(findAct("act_ellen_beer"), findAct("act_ellen_cover")),
                onActionClick = onSocialActionClick,
                onOpenSms = { onOpenThread("ellen") }
            )
        }

        item {
            HorizontalDivider(color = NoirBorder)
            Spacer(modifier = Modifier.height(4.dp))
            Text("ВХОДЯЩИЕ И ИСХОДЯЩИЕ SMS", style = MaterialTheme.typography.labelSmall, color = NoirTextSecondary)
        }

        if (state.smsThreads.isEmpty()) {
            item {
                Text("Сообщений пока нет. Нажмите «Написать» на карточке контакта.", style = MaterialTheme.typography.bodySmall, color = NoirTextMuted)
            }
        } else {
            items(state.smsThreads, key = { it.threadId }) { thread ->
                SmsThreadRow(
                    thread = thread,
                    formatTime = formatTime,
                    onClick = { onOpenThread(thread.threadId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

private fun relationStatusLabel(value: Int): String = when {
    value < 25 -> "На грани разрыва"
    value < 45 -> "Напряжённо"
    value < 65 -> "Хрупко"
    value < 85 -> "Близко"
    else -> "Крепкая опора"
}

@Composable
private fun ContactRelationCard(
    name: String,
    role: String,
    relation: Int,
    barColor: Color,
    actions: List<HomeActionUi>,
    onActionClick: (String) -> Unit,
    onOpenSms: () -> Unit
) {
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
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text("$role • ${relationStatusLabel(relation)}", style = MaterialTheme.typography.bodySmall, color = NoirTextSecondary)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Написать",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirAmber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1A1F27))
                        .border(1.dp, NoirAmber.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable { onOpenSms() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                Text(
                    text = "$relation%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (relation < 30) NoirCrimson else NoirTextPrimary
                )
            }
        }

        LinearProgressIndicator(
            progress = { (relation / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = if (relation < 30) NoirCrimson else barColor,
            trackColor = Color(0xFF2B313B)
        )

        actions.forEach { item ->
            val enabled = item.availability.isAvailable
            OutlinedButton(
                onClick = { onActionClick(item.action.id) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (enabled) Color(0xFF1A1F27) else Color(0xFF15181D)
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.action.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (enabled) NoirTextPrimary else NoirTextMuted
                    )
                    if (!enabled && !item.availability.disabledReason.isNullOrBlank()) {
                        Text(
                            text = item.availability.disabledReason,
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmsThreadRow(
    thread: SmsThreadState,
    formatTime: (Long) -> String,
    onClick: () -> Unit
) {
    val unread = thread.messages.count { it.isFromContact && !it.isRead }
    val awaitingReply = thread.messages.any { it.isFromContact && !it.isAnswered && !it.isIgnored && it.replies.isNotEmpty() }
    val last = thread.messages.lastOrNull()
    val isWaaler = thread.senderId.equals("waaler", ignoreCase = true)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NoirCard)
            .border(
                1.dp,
                when {
                    isWaaler && (unread > 0 || awaitingReply) -> NoirCrimson
                    unread > 0 || awaitingReply -> NoirAmber
                    else -> NoirBorder
                },
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
            .padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = thread.contactName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isWaaler) NoirCrimson else NoirTextPrimary
                )
                if (last != null) {
                    Text(formatTime(last.timestampMillis), style = MaterialTheme.typography.labelSmall, color = NoirTextMuted)
                }
                if (awaitingReply) {
                    Text("• ждёт ответа", style = MaterialTheme.typography.labelSmall, color = NoirAmber)
                }
            }
            Text(
                text = last?.text ?: "Переписка пуста — можно написать первым",
                style = MaterialTheme.typography.bodySmall,
                color = NoirTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (unread > 0) {
            Box(
                modifier = Modifier
                    .padding(start = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isWaaler) NoirCrimson else NoirAmber)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text("$unread", style = MaterialTheme.typography.labelSmall, color = NoirGraphite)
            }
        }
    }
}
