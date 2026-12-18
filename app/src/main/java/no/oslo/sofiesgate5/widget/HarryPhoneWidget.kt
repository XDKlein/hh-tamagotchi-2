package no.oslo.sofiesgate5.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import no.oslo.sofiesgate5.MainActivity
import no.oslo.sofiesgate5.SofiesGateApplication
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.domain.VisualSeverity
import java.time.format.DateTimeFormatter

private data class WidgetNotificationCard(
    val title: String,
    val preview: String,
    val deepLinkUri: String,
    val isUrgent: Boolean
)

class HarryPhoneWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SofiesGateApplication
        val container = app.container
        val state = container.gameRepository.syncRealTime()
        val visual = container.visualStateResolver.resolve(state)
        val nowTime = container.clockProvider.nowDateTime(state.debugOffsetMillis)
            .format(DateTimeFormatter.ofPattern("HH:mm"))

        val notifications = buildList {
            if (state.alcoholStage == AlcoholStage.BINGE && !state.pendingCrisisId.isNullOrBlank()) {
                val title = container.contentRepository.getBundle().dailyEvents.crisisChains
                    .firstOrNull { it.id == state.pendingCrisisId }?.title ?: "Кризисное событие"
                add(
                    WidgetNotificationCard(
                        title = "ЗАПОЙ",
                        preview = title,
                        deepLinkUri = "sofiesgate://crisis",
                        isUrgent = true
                    )
                )
            } else if (state.alcoholStage == AlcoholStage.REHAB && !state.pendingRehabCheckpointId.isNullOrBlank()) {
                add(
                    WidgetNotificationCard(
                        title = "Клиника",
                        preview = "Доступен этап восстановления (${state.rehabCheckpointsDone + 1}/3)",
                        deepLinkUri = "sofiesgate://rehab",
                        isUrgent = true
                    )
                )
            } else if (!state.pendingAlertText.isNullOrBlank()) {
                add(
                    WidgetNotificationCard(
                        title = "Sofies gate 5",
                        preview = state.pendingAlertText,
                        deepLinkUri = "sofiesgate://home",
                        isUrgent = true
                    )
                )
            }

            for (thread in state.smsThreads) {
                val unread = thread.messages.lastOrNull { it.isFromContact && !it.isRead }
                if (unread != null && size < 2) {
                    add(
                        WidgetNotificationCard(
                            title = thread.contactName,
                            preview = unread.text,
                            deepLinkUri = "sofiesgate://sms/${thread.threadId}",
                            isUrgent = false
                        )
                    )
                }
            }

            if (size < 2 && state.activeCase != null &&
                state.alcoholStage != AlcoholStage.BINGE &&
                state.alcoholStage != AlcoholStage.REHAB
            ) {
                val caseDef = container.contentRepository.findCaseById(state.activeCase.caseId)
                if (caseDef != null) {
                    val waitMin = container.gameRepository.remainingCaseWaitMinutes(state)
                    if (state.activeCase.pendingNodeEntry && waitMin <= 0L) {
                        val stageTitle = caseDef.nodes.firstOrNull { it.id == state.activeCase.currentNodeId }?.stageTitle ?: "Новый этап"
                        add(
                            WidgetNotificationCard(
                                title = "Полиция Осло",
                                preview = "Готов этап «$stageTitle»",
                                deepLinkUri = "sofiesgate://case",
                                isUrgent = false
                            )
                        )
                    } else if (isEmpty()) {
                        val preview = if (waitMin > 0L) {
                            val h = waitMin / 60
                            val m = waitMin % 60
                            val t = if (h > 0 && m > 0) "${h}ч ${m}м" else if (h > 0) "${h}ч" else "${m}м"
                            "«${caseDef.title}»: этап через $t"
                        } else {
                            "Дело «${caseDef.title}»: ${state.activeCase.discoveredClues.size} ул."
                        }
                        add(
                            WidgetNotificationCard(
                                title = "Полиция Осло",
                                preview = preview,
                                deepLinkUri = "sofiesgate://case",
                                isUrgent = false
                            )
                        )
                    }
                }
            }
        }.take(2)

        provideContent {
            GlanceTheme {
                HarryPhoneWidgetContent(
                    context = context,
                    headerText = "${visual.locationShort} • ${visual.statusShort}",
                    timeText = nowTime,
                    severity = visual.severity,
                    health = state.health,
                    stress = state.stress,
                    notifications = notifications
                )
            }
        }
    }
}

@Composable
private fun HarryPhoneWidgetContent(
    context: Context,
    headerText: String,
    timeText: String,
    severity: VisualSeverity,
    health: Int,
    stress: Int,
    notifications: List<WidgetNotificationCard>
) {
    val bgRoot = Color(0xFF121417)
    val bgCard = Color(0xFF1D222A)
    val bgUrgent = Color(0xFF2E1A1D)
    val textPrimary = ColorProvider(Color(0xFFE4E8EE))
    val textSecondary = ColorProvider(Color(0xFF98A2B0))
    val textMuted = ColorProvider(Color(0xFF6B7482))
    val amber = Color(0xFFD99B43)
    val crimson = Color(0xFFB83B3B)
    val sage = Color(0xFF5E8A6E)
    val steel = Color(0xFF5B7691)

    val dotColor = when (severity) {
        VisualSeverity.CALM -> sage
        VisualSeverity.TENSE -> amber
        VisualSeverity.CRITICAL -> crimson
    }

    val homeIntent = deepLinkIntent(context, "sofiesgate://home")

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgRoot)
            .cornerRadius(14.dp)
            .clickable(actionStartActivity(homeIntent))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(8.dp)
                    .background(dotColor)
                    .cornerRadius(4.dp)
            ) {}
            Spacer(modifier = GlanceModifier.width(7.dp))
            Text(
                text = headerText,
                style = TextStyle(color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = timeText,
                style = TextStyle(color = textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.height(7.dp))

        Row(modifier = GlanceModifier.fillMaxWidth()) {
            WidgetStatBar(
                label = "Здоровье $health%",
                progress = health / 100f,
                fillColor = if (health <= 30) crimson else sage,
                labelColor = if (health <= 30) ColorProvider(crimson) else textSecondary,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(10.dp))
            WidgetStatBar(
                label = "Стресс $stress%",
                progress = stress / 100f,
                fillColor = if (stress >= 75) crimson else if (stress >= 55) amber else steel,
                labelColor = if (stress >= 75) ColorProvider(crimson) else textSecondary,
                modifier = GlanceModifier.defaultWeight()
            )
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (notifications.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(bgCard)
                    .cornerRadius(8.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Новых уведомлений нет",
                    style = TextStyle(color = textMuted, fontSize = 11.sp),
                    maxLines = 1
                )
            }
        } else {
            notifications.forEachIndexed { idx, item ->
                val itemIntent = deepLinkIntent(context, item.deepLinkUri)
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(if (item.isUrgent) bgUrgent else bgCard)
                        .cornerRadius(8.dp)
                        .clickable(actionStartActivity(itemIntent))
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${item.title}: ${item.preview}",
                        style = TextStyle(
                            color = if (item.isUrgent) ColorProvider(Color(0xFFF2D0D0)) else textPrimary,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
                if (idx == 0 && notifications.size > 1) {
                    Spacer(modifier = GlanceModifier.height(5.dp))
                }
            }
        }
    }
}

@Composable
private fun WidgetStatBar(
    label: String,
    progress: Float,
    fillColor: Color,
    labelColor: ColorProvider,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = TextStyle(color = labelColor, fontSize = 10.sp),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.height(3.dp))
        LinearProgressIndicator(
            progress = progress.coerceIn(0f, 1f),
            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
            color = ColorProvider(fillColor),
            backgroundColor = ColorProvider(Color(0xFF282F3A))
        )
    }
}

private fun deepLinkIntent(context: Context, uriString: String): Intent {
    return Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse(uriString)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
}
