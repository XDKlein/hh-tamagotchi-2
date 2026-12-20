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
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import no.oslo.sofiesgate5.MainActivity
import no.oslo.sofiesgate5.R
import no.oslo.sofiesgate5.SofiesGateApplication
import no.oslo.sofiesgate5.core.time.AlcoholStage
import java.time.format.DateTimeFormatter

private data class NokiaAlertStrip(
    val text: String,
    val deepLinkUri: String,
    val isInverted: Boolean,
    val showEnvelope: Boolean,
    val extraBadge: String? = null
)

private data class NokiaSoftkey(
    val label: String,
    val deepLinkUri: String
)

class HarryPhoneWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SofiesGateApplication
        val container = app.container
        val state = container.gameRepository.syncRealTime()
        val visual = container.visualStateResolver.resolve(state)
        val nowTime = container.clockProvider.nowDateTime(state.debugOffsetMillis)
            .format(DateTimeFormatter.ofPattern("HH:mm"))

        val unreadCount = state.unreadSmsCount()
        val firstUnreadThread = state.smsThreads.firstOrNull { thread ->
            thread.messages.any { it.isFromContact && !it.isRead }
        }
        val firstUnreadMsg = firstUnreadThread?.messages?.lastOrNull { it.isFromContact && !it.isRead }

        val alertStrip: NokiaAlertStrip = when {
            state.alcoholStage == AlcoholStage.BINGE && !state.pendingCrisisId.isNullOrBlank() -> {
                val crisisTitle = container.contentRepository.getBundle(container.gameRepository.activeMode).dailyEvents.crisisChains
                    .firstOrNull { it.id == state.pendingCrisisId }?.title ?: "Кризисная ситуация"
                NokiaAlertStrip(
                    text = "! $crisisTitle",
                    deepLinkUri = "sofiesgate://crisis",
                    isInverted = true,
                    showEnvelope = false,
                    extraBadge = if (unreadCount > 0) "SMS:$unreadCount" else null
                )
            }
            state.alcoholStage == AlcoholStage.REHAB && !state.pendingRehabCheckpointId.isNullOrBlank() -> {
                NokiaAlertStrip(
                    text = "КЛИНИКА: этап ${state.rehabCheckpointsDone + 1}/3",
                    deepLinkUri = "sofiesgate://rehab",
                    isInverted = true,
                    showEnvelope = false
                )
            }
            !state.pendingSpecialEventId.isNullOrBlank() -> {
                val ev = container.gameRepository.getPendingSpecialEvent(state)
                val prefix = when (ev?.kind?.uppercase()) {
                    "RIVAL" -> "! ВОЛЛЕР"
                    "DREAM" -> "! СОН:"
                    "WEEKLY_DOMESTIC" -> "! БЫТ:"
                    else -> "!"
                }
                NokiaAlertStrip(
                    text = "$prefix ${ev?.title ?: "Срочное событие"}",
                    deepLinkUri = "sofiesgate://special_event",
                    isInverted = true,
                    showEnvelope = false,
                    extraBadge = if (unreadCount > 0) "SMS:$unreadCount" else null
                )
            }
            firstUnreadThread != null && firstUnreadMsg != null -> {
                NokiaAlertStrip(
                    text = "${firstUnreadThread.contactName}: ${firstUnreadMsg.text}",
                    deepLinkUri = "sofiesgate://sms/${firstUnreadThread.threadId}",
                    isInverted = true,
                    showEnvelope = true,
                    extraBadge = if (unreadCount > 1) "+${unreadCount - 1}" else null
                )
            }
            !state.pendingAlertText.isNullOrBlank() -> {
                NokiaAlertStrip(
                    text = "! ${state.pendingAlertText}",
                    deepLinkUri = "sofiesgate://home",
                    isInverted = true,
                    showEnvelope = false
                )
            }
            state.activeCase != null &&
                state.alcoholStage != AlcoholStage.BINGE &&
                state.alcoholStage != AlcoholStage.REHAB -> {
                val caseDef = container.contentRepository.findCaseById(state.activeCase.caseId, container.gameRepository.activeMode)
                val waitMin = container.gameRepository.remainingCaseWaitMinutes(state)
                val line = if (caseDef == null) {
                    "Нет новых сообщений"
                } else if (state.activeCase.pendingNodeEntry && waitMin <= 0L) {
                    val stage = caseDef.nodes.firstOrNull { it.id == state.activeCase.currentNodeId }?.stageTitle ?: "Этап"
                    "Дело: готов «$stage»"
                } else if (waitMin > 0L && state.activeCase.isOvertimeApprovedForCurrentStep()) {
                    val h = waitMin / 60
                    val m = waitMin % 60
                    val t = if (h > 0 && m > 0) "${h}ч ${m}м" else if (h > 0) "${h}ч" else "${m}м"
                    "Сверхурочно: $t"
                } else if (waitMin > 0L && state.activeCase.overtimePromptPending) {
                    "Дело: остаться сверхурочно?"
                } else if (waitMin > 0L && state.activeCase.timerFrozen) {
                    "Дело (пауза до 09:00)"
                } else if (waitMin > 0L) {
                    val h = waitMin / 60
                    val m = waitMin % 60
                    val t = if (h > 0 && m > 0) "${h}ч ${m}м" else if (h > 0) "${h}ч" else "${m}м"
                    "Дело «${caseDef.title}»: $t"
                } else {
                    "Дело «${caseDef.title}» (${state.activeCase.discoveredClues.size} ул.)"
                }
                NokiaAlertStrip(
                    text = line,
                    deepLinkUri = "sofiesgate://case",
                    isInverted = state.activeCase.pendingNodeEntry && waitMin <= 0L,
                    showEnvelope = true
                )
            }
            else -> {
                NokiaAlertStrip(
                    text = "Нет новых сообщений",
                    deepLinkUri = "sofiesgate://home",
                    isInverted = false,
                    showEnvelope = true
                )
            }
        }

        val rightSoftkey: NokiaSoftkey = when {
            state.alcoholStage == AlcoholStage.BINGE && !state.pendingCrisisId.isNullOrBlank() ->
                NokiaSoftkey("Кризис", "sofiesgate://crisis")
            state.alcoholStage == AlcoholStage.REHAB && !state.pendingRehabCheckpointId.isNullOrBlank() ->
                NokiaSoftkey("Клиника", "sofiesgate://rehab")
            !state.pendingSpecialEventId.isNullOrBlank() ->
                NokiaSoftkey("Событие", "sofiesgate://special_event")
            firstUnreadThread != null ->
                NokiaSoftkey(
                    label = if (unreadCount > 1) "SMS($unreadCount)" else "SMS",
                    deepLinkUri = "sofiesgate://sms/${firstUnreadThread.threadId}"
                )
            else ->
                NokiaSoftkey("Дело", "sofiesgate://case")
        }

        val isCriticalLocation = state.alcoholStage == AlcoholStage.BINGE || state.alcoholStage == AlcoholStage.REHAB

        provideContent {
            GlanceTheme {
                Nokia1110WidgetContent(
                    context = context,
                    isDlcMode = container.gameRepository.activeMode == no.oslo.sofiesgate5.data.model.CampaignMode.DLC_JUSTICE,
                    locationTitle = visual.locationShort.uppercase(),
                    statusSubtitle = visual.statusShort,
                    isCriticalLocation = isCriticalLocation,
                    health = state.health,
                    stress = state.stress,
                    timeText = nowTime,
                    alertStrip = alertStrip,
                    rightSoftkey = rightSoftkey
                )
            }
        }
    }
}

@Composable
private fun Nokia1110WidgetContent(
    context: Context,
    isDlcMode: Boolean,
    locationTitle: String,
    statusSubtitle: String,
    isCriticalLocation: Boolean,
    health: Int,
    stress: Int,
    timeText: String,
    alertStrip: NokiaAlertStrip,
    rightSoftkey: NokiaSoftkey
) {
    // Classic Nokia 1110 casing & monochrome olive-green LCD palette
    val phoneRimOuter = Color(0xFF23262A)
    val phoneFaceplate = Color(0xFF777570)
    val lcdBezel = Color(0xFF1A2116)
    val lcdBg = Color(0xFF8E9E7F)
    val lcdBgSubtle = Color(0xFF7E8F70)
    val lcdGhost = Color(0xFF6E7E61)
    val lcdInk = Color(0xFF141A10)

    val inkText = ColorProvider(lcdInk)
    val lcdGreenText = ColorProvider(lcdBg)
    val faceplateBrandText = ColorProvider(Color(0xFFE0E2E5))

    val homeIntent = deepLinkIntent(context, "sofiesgate://home")
    val alertIntent = deepLinkIntent(context, alertStrip.deepLinkUri)
    val rightKeyIntent = deepLinkIntent(context, rightSoftkey.deepLinkUri)

    // Outer dark rubberized rim
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(phoneRimOuter)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity(homeIntent))
            .padding(3.dp)
    ) {
        // Inner matte silver-grey Nokia faceplate
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(phoneFaceplate)
                .cornerRadius(13.dp)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle top faceplate label (where "NOKIA" sits)
            Text(
                text = if (isDlcMode) "DLC: СПРАВЕДЛИВОСТЬ" else "SOFIES GATE 5",
                style = TextStyle(
                    color = faceplateBrandText,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif
                ),
                maxLines = 1
            )

            Spacer(modifier = GlanceModifier.height(3.dp))

            // Recessed dark LCD frame
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(lcdBezel)
                    .cornerRadius(4.dp)
                    .padding(2.dp)
            ) {
                // Monochrome Nokia LCD canvas
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(lcdBg)
                        .cornerRadius(2.dp)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    // 1. TOP LCD STATUS BAR: Stress (Signal bars) + Health (Battery bars)
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: Antenna + 5 ascending signal bars = STRESS
                        NokiaStressSignalIndicator(
                            stress = stress,
                            inkColor = lcdInk,
                            ghostColor = lcdGhost,
                            inkText = inkText
                        )

                        Spacer(modifier = GlanceModifier.defaultWeight())

                        // Right: HEALTH + 5-segment pixel battery
                        NokiaHealthBatteryIndicator(
                            health = health,
                            inkColor = lcdInk,
                            ghostColor = lcdGhost,
                            lcdBg = lcdBg,
                            inkText = inkText
                        )
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    // 2. CENTER OPERATOR / LOCATION BLOCK (where "VELCOM" sits)
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(if (isCriticalLocation) lcdInk else lcdBg)
                            .cornerRadius(2.dp)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = locationTitle,
                            style = TextStyle(
                                color = if (isCriticalLocation) lcdGreenText else inkText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = statusSubtitle,
                            style = TextStyle(
                                color = if (isCriticalLocation) lcdGreenText else inkText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = GlanceModifier.height(3.dp))

                    // 3. SMS / NOTIFICATION STRIP (clickable deep-link)
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(if (alertStrip.isInverted) lcdInk else lcdBgSubtle)
                            .cornerRadius(2.dp)
                            .clickable(actionStartActivity(alertIntent))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (alertStrip.showEnvelope) {
                            Image(
                                provider = ImageProvider(
                                    if (alertStrip.isInverted) R.drawable.ic_nokia_envelope_inverted
                                    else R.drawable.ic_nokia_envelope
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = GlanceModifier.width(12.dp).height(9.dp)
                            )
                            Spacer(modifier = GlanceModifier.width(4.dp))
                        }
                        Text(
                            text = alertStrip.text,
                            style = TextStyle(
                                color = if (alertStrip.isInverted) lcdGreenText else inkText,
                                fontSize = 10.sp,
                                fontWeight = if (alertStrip.isInverted) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (!alertStrip.extraBadge.isNullOrBlank()) {
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = alertStrip.extraBadge,
                                style = TextStyle(
                                    color = if (alertStrip.isInverted) lcdGreenText else inkText,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    // 4. ICONIC NOKIA HORIZONTAL LINE + DIAGONAL INVERTED CLOCK BLOCK ("15:00")
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .height(1.5.dp)
                                .background(lcdInk)
                        ) {}
                        Image(
                            provider = ImageProvider(R.drawable.ic_nokia_wedge),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = GlanceModifier.width(12.dp).height(14.dp)
                        )
                        Box(
                            modifier = GlanceModifier
                                .height(14.dp)
                                .background(lcdInk)
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = timeText,
                                style = TextStyle(
                                    color = lcdGreenText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(2.dp))

                    // 5. CLASSIC NOKIA SOFTKEYS ("Меню" / "SMS" or "Дело")
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Меню",
                            style = TextStyle(
                                color = inkText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier
                                .clickable(actionStartActivity(homeIntent))
                                .padding(horizontal = 3.dp)
                        )
                        Spacer(modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = rightSoftkey.label,
                            style = TextStyle(
                                color = inkText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier
                                .clickable(actionStartActivity(rightKeyIntent))
                                .padding(horizontal = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NokiaStressSignalIndicator(
    stress: Int,
    inkColor: Color,
    ghostColor: Color,
    inkText: ColorProvider
) {
    val filledBars = when {
        stress >= 85 -> 5
        stress >= 65 -> 4
        stress >= 45 -> 3
        stress >= 25 -> 2
        stress > 5 -> 1
        else -> 0
    }
    val barHeights = listOf(4.dp, 6.dp, 8.dp, 10.dp, 12.dp)

    Row(verticalAlignment = Alignment.Bottom) {
        Image(
            provider = ImageProvider(R.drawable.ic_nokia_antenna),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = GlanceModifier.size(11.dp)
        )
        Spacer(modifier = GlanceModifier.width(2.dp))
        barHeights.forEachIndexed { idx, h ->
            Box(
                modifier = GlanceModifier
                    .width(2.5.dp)
                    .height(h)
                    .background(if (idx < filledBars) inkColor else ghostColor)
            ) {}
            Spacer(modifier = GlanceModifier.width(1.5.dp))
        }
        Spacer(modifier = GlanceModifier.width(2.dp))
        Text(
            text = "СТР $stress%",
            style = TextStyle(
                color = inkText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun NokiaHealthBatteryIndicator(
    health: Int,
    inkColor: Color,
    ghostColor: Color,
    lcdBg: Color,
    inkText: ColorProvider
) {
    val filledCells = when {
        health >= 85 -> 5
        health >= 65 -> 4
        health >= 45 -> 3
        health >= 25 -> 2
        health > 5 -> 1
        else -> 0
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "ЗДР $health%",
            style = TextStyle(
                color = inkText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.width(4.dp))
        // Battery outer pixel shell
        Box(
            modifier = GlanceModifier
                .background(inkColor)
                .padding(1.5.dp)
        ) {
            Row(
                modifier = GlanceModifier
                    .background(lcdBg)
                    .padding(1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 5) {
                    Box(
                        modifier = GlanceModifier
                            .width(3.dp)
                            .height(7.dp)
                            .background(if (i < filledCells) inkColor else ghostColor)
                    ) {}
                    if (i < 4) {
                        Spacer(modifier = GlanceModifier.width(1.dp))
                    }
                }
            }
        }
        // Battery positive terminal nub
        Box(
            modifier = GlanceModifier
                .width(2.dp)
                .height(5.dp)
                .background(inkColor)
        ) {}
    }
}

private fun deepLinkIntent(context: Context, uriString: String): Intent {
    return Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        data = Uri.parse(uriString)
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
}
