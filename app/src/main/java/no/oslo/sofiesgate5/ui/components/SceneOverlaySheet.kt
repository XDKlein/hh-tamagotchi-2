package no.oslo.sofiesgate5.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.CrisisChoiceDef
import no.oslo.sofiesgate5.data.model.DialogueBeat
import no.oslo.sofiesgate5.data.model.MicrosceneChoiceDef
import no.oslo.sofiesgate5.data.model.RehabChoiceDef
import no.oslo.sofiesgate5.data.model.SpecialEventChoiceDef
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirSage
import no.oslo.sofiesgate5.ui.theme.NoirTextMuted
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.ActiveSceneUi
import no.oslo.sofiesgate5.ui.viewmodel.GameViewModel

@Composable
fun SceneOverlaySheet(
    scene: ActiveSceneUi,
    discoveredClueIds: Set<String>,
    isNightVisual: Boolean,
    isBingeGlitchActive: Boolean,
    idleBreathingEnabled: Boolean,
    assetResolver: AssetResolver,
    onAdvanceBeat: () -> Unit,
    onChooseMicroscene: (MicrosceneChoiceDef) -> Unit,
    onChooseCase: (CaseChoiceDef) -> Unit,
    onChooseCrisis: (CrisisChoiceDef) -> Unit,
    onChooseRehab: (RehabChoiceDef) -> Unit,
    onChooseSpecialEvent: (SpecialEventChoiceDef) -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    var dialoguePanelHeightPx by remember { mutableIntStateOf(0) }
    val spriteBottomPaddingDp = with(density) {
        (dialoguePanelHeightPx.toDp() - 42.dp).coerceAtLeast(0.dp)
    }

    val display = when (scene) {
        is ActiveSceneUi.Microscene -> {
            val beat = scene.resolvedBeat
                ?: scene.scene.beats.getOrNull(scene.beatIndex)
                ?: DialogueBeat("harry", text = "...")
            val more = scene.resolvedBeat == null && scene.beatIndex + 1 < scene.scene.beats.size
            SceneDisplayData(scene.scene.background, scene.scene.backgroundNight, scene.actionTitle, beat, more, scene.statSummary, null, false)
        }
        is ActiveSceneUi.CaseScene -> {
            if (scene.pendingWaitMinutes > 0) {
                val waitFormatted = GameViewModel.formatMinutes(scene.pendingWaitMinutes.toLong())
                val stagePart = if (scene.pendingNextStageTitle.isNotBlank()) " «${scene.pendingNextStageTitle}»" else ""
                val frozenPart = if (scene.timerFrozen) " — таймер на паузе вне рабочего дня" else ""
                val debriefText = buildString {
                    append(scene.pendingWaitingReason.ifBlank { "Расследование требует времени." })
                    append("\n\nСледующий этап")
                    append(stagePart)
                    append(" откроется через ")
                    append(waitFormatted)
                    append(frozenPart)
                    append(".")
                }
                val beat = DialogueBeat("harry", emotion = "smoking", text = debriefText)
                SceneDisplayData(
                    bgDay = scene.node.background,
                    bgNight = scene.node.backgroundNight,
                    titleBadge = "${scene.caseDef.title} • $waitFormatted",
                    beat = beat,
                    hasMoreBeats = false,
                    statSummary = scene.statSummary,
                    banner = scene.banner,
                    bannerHighlightAmber = false
                )
            } else {
                val beat = scene.node.beats.getOrNull(scene.beatIndex)
                    ?: DialogueBeat("harry", text = "...")
                val more = scene.beatIndex + 1 < scene.node.beats.size
                val badge = "${scene.caseDef.title} • ${scene.node.stageTitle}"
                SceneDisplayData(scene.node.background, scene.node.backgroundNight, badge, beat, more, scene.statSummary, scene.banner, scene.node.isInsightEnding)
            }
        }
        is ActiveSceneUi.CrisisScene -> {
            val beat = if (scene.resolvedOutcome != null) {
                DialogueBeat("harry", emotion = "sad", text = scene.resolvedOutcome)
            } else {
                scene.crisis.beats.getOrNull(scene.beatIndex) ?: DialogueBeat("harry", emotion = "crisis", text = "...")
            }
            val more = scene.resolvedOutcome == null && scene.beatIndex + 1 < scene.crisis.beats.size
            SceneDisplayData(scene.crisis.background, scene.crisis.backgroundNight, "КРИЗИС • ${scene.crisis.title}", beat, more, scene.statSummary, null, false)
        }
        is ActiveSceneUi.RehabScene -> {
            val beat = if (scene.resolvedOutcome != null) {
                DialogueBeat("harry", emotion = "sad", text = scene.resolvedOutcome)
            } else {
                scene.checkpoint.beats.getOrNull(scene.beatIndex) ?: DialogueBeat("npc_official", text = "...")
            }
            val more = scene.resolvedOutcome == null && scene.beatIndex + 1 < scene.checkpoint.beats.size
            SceneDisplayData(scene.checkpoint.background, scene.checkpoint.backgroundNight, "КЛИНИКА • Этап ${scene.checkpoint.order}", beat, more, scene.statSummary, null, false)
        }
        is ActiveSceneUi.SpecialEventScene -> {
            val node = scene.currentNode
            val activeBeats = node?.beats ?: scene.event.beats
            val beat = scene.resolvedBeat
                ?: activeBeats.getOrNull(scene.beatIndex)
                ?: DialogueBeat("harry", text = "...")
            val more = scene.resolvedBeat == null && scene.beatIndex + 1 < activeBeats.size
            val prefix = when (scene.event.kind.uppercase()) {
                "RIVAL" -> "ВОЛЛЕР"
                "PROBLEM" -> "КОНФЛИКТ"
                "DREAM" -> "ДУРНОЙ СОН"
                "WEEKLY_DOMESTIC" -> "БЫТ"
                "FOLLOWUP" -> "ПОСЛЕДСТВИЕ"
                else -> "СОБЫТИЕ"
            }
            val stageSuffix = node?.stageTitle?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
            SceneDisplayData(
                bgDay = node?.background ?: scene.event.background,
                bgNight = node?.backgroundNight ?: scene.event.backgroundNight,
                titleBadge = "$prefix • ${scene.event.title}$stageSuffix",
                beat = beat,
                hasMoreBeats = more,
                statSummary = scene.statSummary,
                banner = scene.checkBanner,
                bannerHighlightAmber = scene.checkBanner?.contains("пройдена") == true
            )
        }
    }

    val caseDef: CaseDefinition? = (scene as? ActiveSceneUi.CaseScene)?.caseDef
    val speakerMeta = resolveSpeakerDisplay(display.beat, caseDef)
    val isUrgentBadge = scene is ActiveSceneUi.CrisisScene ||
        (scene is ActiveSceneUi.SpecialEventScene && scene.event.kind.uppercase() in setOf("RIVAL", "PROBLEM"))
    val glitchOn = isBingeGlitchActive || scene is ActiveSceneUi.CrisisScene

    Box(modifier = Modifier.fillMaxSize().background(NoirGraphite)) {
        NoirBackground(
            assetResolver = assetResolver,
            dayBackground = display.bgDay,
            nightBackground = display.bgNight,
            isNight = isNightVisual
        )

        // Character sprite dynamically tucked behind the measured bottom panel — NEVER floating!
        LiveCharacterSprite(
            assetResolver = assetResolver,
            spec = SpriteDisplaySpec(
                speakerId = display.beat.speakerId,
                emotion = display.beat.emotion,
                npcSilhouette = speakerMeta.silhouette,
                isSmoking = display.beat.speakerId.equals("harry", true) && display.beat.emotion.equals("smoking", true),
                isGlitching = glitchOn && display.beat.speakerId.equals("harry", true)
            ),
            idleBreathingEnabled = idleBreathingEnabled,
            spriteHeight = 440.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = spriteBottomPaddingDp)
        )

        BingeGlitchOverlay(enabled = glitchOn)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = display.titleBadge,
                style = MaterialTheme.typography.labelSmall,
                color = if (isUrgentBadge) NoirCrimson else NoirAmber,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC121417))
                    .border(1.dp, NoirBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = "Закрыть",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextSecondary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC121417))
                    .border(1.dp, NoirBorder, RoundedCornerShape(6.dp))
                    .clickable { onClose() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { dialoguePanelHeightPx = it.height }
                .background(Color(0xF0121417), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .border(1.dp, NoirBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (scene is ActiveSceneUi.SpecialEventScene && !scene.endingType.isNullOrBlank()) {
                val (endTitle, endColor, endBg) = when (scene.endingType.uppercase()) {
                    "VICTORY" -> Triple("ПОЛНАЯ ПОБЕДА", NoirSage, Color(0xFF17261E))
                    "DEFEAT" -> Triple("ПОЛНЫЙ ПРОИГРЫШ", NoirCrimson, Color(0xFF2B171A))
                    else -> Triple("КОМПРОМИСС", NoirAmber, Color(0xFF262016))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(endBg)
                        .border(1.dp, endColor, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(endTitle, style = MaterialTheme.typography.labelSmall, color = endColor)
                    if (scene.endingSummary.isNotBlank()) {
                        Text(scene.endingSummary, style = MaterialTheme.typography.bodySmall, color = NoirTextPrimary)
                    }
                }
            }

            if (!display.banner.isNullOrBlank()) {
                Text(
                    text = display.banner,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (display.bannerHighlightAmber) NoirAmber else NoirCrimson,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1D2129))
                        .padding(8.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = speakerMeta.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (display.beat.speakerId.equals("waaler", true)) NoirCrimson else NoirAmber
                )
                if (speakerMeta.role.isNotBlank()) {
                    Text(
                        text = "• ${speakerMeta.role}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirTextSecondary
                    )
                }
            }

            Text(
                text = display.beat.text,
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextPrimary
            )

            if (!display.statSummary.isNullOrBlank()) {
                Text(
                    text = display.statSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirSage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(NoirCard)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            when {
                display.hasMoreBeats -> {
                    Button(
                        onClick = onAdvanceBeat,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Далее")
                    }
                }
                scene is ActiveSceneUi.CaseScene && scene.pendingWaitMinutes > 0 -> {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Вернуться в папку дела")
                    }
                }
                scene is ActiveSceneUi.Microscene && scene.resolvedBeat != null -> {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Готово")
                    }
                }
                scene is ActiveSceneUi.SpecialEventScene && (scene.resolvedBeat != null || scene.currentNode?.isEnding() == true) -> {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Завершить событие")
                    }
                }
                scene is ActiveSceneUi.CrisisScene && scene.resolvedOutcome != null -> {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Продолжить")
                    }
                }
                scene is ActiveSceneUi.RehabScene && scene.resolvedOutcome != null -> {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Продолжить")
                    }
                }
                scene is ActiveSceneUi.Microscene -> {
                    scene.scene.choices.forEach { choice ->
                        OutlinedButton(
                            onClick = { onChooseMicroscene(choice) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(choice.text, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
                scene is ActiveSceneUi.SpecialEventScene -> {
                    val activeChoices = scene.currentNode?.choices ?: scene.event.choices
                    activeChoices.forEach { choice ->
                        OutlinedButton(
                            onClick = { onChooseSpecialEvent(choice) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(choice.text, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
                scene is ActiveSceneUi.CrisisScene -> {
                    scene.crisis.choices.forEach { choice ->
                        OutlinedButton(
                            onClick = { onChooseCrisis(choice) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(choice.text, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
                scene is ActiveSceneUi.RehabScene -> {
                    scene.checkpoint.choices.forEach { choice ->
                        OutlinedButton(
                            onClick = { onChooseRehab(choice) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(choice.text, style = MaterialTheme.typography.bodyMedium, color = NoirTextPrimary, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
                scene is ActiveSceneUi.CaseScene -> {
                    if (scene.node.choices.isEmpty()) {
                        Button(
                            onClick = onClose,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                        ) {
                            Text(if (scene.caseJustClosed) "Закрыть папку дела" else "Вернуться")
                        }
                    } else {
                        scene.node.choices.forEach { choice ->
                            val missingReq = choice.requiredClueIds.filter { it !in discoveredClueIds }
                            val matchedBonus = choice.bonusClueIds.firstOrNull { it in discoveredClueIds }
                            val enabled = missingReq.isEmpty()

                            OutlinedButton(
                                onClick = { onChooseCase(choice) },
                                enabled = enabled,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = choice.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (enabled) NoirTextPrimary else NoirTextMuted
                                    )
                                    if (!enabled) {
                                        val clueName = scene.caseDef.clueCatalog.firstOrNull { it.id == missingReq.first() }?.title ?: missingReq.first()
                                        Text(
                                            text = "Требуется улика: $clueName",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NoirCrimson
                                        )
                                    } else if (matchedBonus != null) {
                                        val clueName = scene.caseDef.clueCatalog.firstOrNull { it.id == matchedBonus }?.title ?: matchedBonus
                                        Text(
                                            text = "Улика: $clueName ✓",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NoirSage
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class SceneDisplayData(
    val bgDay: String,
    val bgNight: String?,
    val titleBadge: String,
    val beat: DialogueBeat,
    val hasMoreBeats: Boolean,
    val statSummary: String?,
    val banner: String?,
    val bannerHighlightAmber: Boolean
)

private data class SpeakerMeta(
    val displayName: String,
    val role: String,
    val silhouette: String?
)

private fun resolveSpeakerDisplay(beat: DialogueBeat, caseDef: CaseDefinition?): SpeakerMeta {
    val id = beat.speakerId.lowercase()
    val npc = caseDef?.npcs?.firstOrNull { it.id.equals(id, true) }
    val name = beat.speakerName
        ?: npc?.displayName
        ?: when (id) {
            "harry" -> "Харри Холе"
            "ivana" -> "Ивана"
            "philip" -> "Филипп"
            "ellen" -> "Эллен"
            "waaler" -> "Том Воллер"
            "anders" -> "Андерс"
            "npc_official" -> "Полиция Осло"
            "npc_female" -> "Свидетельница"
            "npc_male" -> "Свидетель"
            else -> "Неизвестный"
        }
    val role = beat.speakerRole
        ?: npc?.role
        ?: when (id) {
            "harry" -> "Инспектор"
            "ivana" -> "Психолог, Барнехус"
            "philip" -> "12 лет"
            "ellen" -> "Напарница"
            "waaler" -> "Инспектор"
            "anders" -> "Бывший муж Иваны"
            else -> ""
        }
    val silhouette = npc?.silhouette ?: if (id == "ellen") "npc_female" else null
    return SpeakerMeta(name, role, silhouette)
}
