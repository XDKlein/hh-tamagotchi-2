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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.DialogueBeat
import no.oslo.sofiesgate5.data.model.MicrosceneChoiceDef
import no.oslo.sofiesgate5.ui.theme.NoirAmber
import no.oslo.sofiesgate5.ui.theme.NoirBorder
import no.oslo.sofiesgate5.ui.theme.NoirCard
import no.oslo.sofiesgate5.ui.theme.NoirCrimson
import no.oslo.sofiesgate5.ui.theme.NoirGraphite
import no.oslo.sofiesgate5.ui.theme.NoirTextPrimary
import no.oslo.sofiesgate5.ui.theme.NoirTextSecondary
import no.oslo.sofiesgate5.ui.viewmodel.ActiveSceneUi

@Composable
fun SceneOverlaySheet(
    scene: ActiveSceneUi,
    isNightVisual: Boolean,
    idleBreathingEnabled: Boolean,
    assetResolver: AssetResolver,
    onAdvanceBeat: () -> Unit,
    onChooseMicroscene: (MicrosceneChoiceDef) -> Unit,
    onChooseCase: (CaseChoiceDef) -> Unit,
    onClose: () -> Unit
) {
    val (bgDay, bgNight, titleBadge, currentBeat, hasMoreBeats) = when (scene) {
        is ActiveSceneUi.Microscene -> {
            val beat = scene.resolvedBeat
                ?: scene.scene.beats.getOrNull(scene.beatIndex)
                ?: DialogueBeat("harry", text = "...")
            val more = scene.resolvedBeat == null && scene.beatIndex + 1 < scene.scene.beats.size
            SceneDisplayData(scene.scene.background, scene.scene.backgroundNight, scene.actionTitle, beat, more)
        }
        is ActiveSceneUi.CaseScene -> {
            val beat = scene.node.beats.getOrNull(scene.beatIndex)
                ?: DialogueBeat("harry", text = "...")
            val more = scene.beatIndex + 1 < scene.node.beats.size
            val badge = "${scene.caseDef.title} • ${scene.node.stageTitle}"
            SceneDisplayData(scene.node.background, scene.node.backgroundNight, badge, beat, more)
        }
    }

    val caseDef: CaseDefinition? = (scene as? ActiveSceneUi.CaseScene)?.caseDef
    val speakerMeta = resolveSpeakerDisplay(currentBeat, caseDef)

    Box(modifier = Modifier.fillMaxSize().background(NoirGraphite)) {
        NoirBackground(
            assetResolver = assetResolver,
            dayBackground = bgDay,
            nightBackground = bgNight,
            isNight = isNightVisual
        )

        // Character sprite anchored strictly to bottom behind the dialogue panel
        LiveCharacterSprite(
            assetResolver = assetResolver,
            spec = SpriteDisplaySpec(
                speakerId = currentBeat.speakerId,
                emotion = currentBeat.emotion,
                npcSilhouette = speakerMeta.silhouette,
                isSmoking = currentBeat.speakerId.equals("harry", true) && currentBeat.emotion.equals("smoking", true)
            ),
            idleBreathingEnabled = idleBreathingEnabled,
            spriteHeight = 400.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 175.dp)
        )

        // Top scene header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = titleBadge,
                style = MaterialTheme.typography.labelSmall,
                color = NoirAmber,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC121417))
                    .border(1.dp, NoirBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Text(
                text = "Закрыть",
                style = MaterialTheme.typography.labelSmall,
                color = NoirTextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC121417))
                    .border(1.dp, NoirBorder, RoundedCornerShape(6.dp))
                    .clickable { onClose() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Bottom VN dialogue & choices panel
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xEB121417), RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .border(1.dp, NoirBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (scene is ActiveSceneUi.CaseScene && !scene.banner.isNullOrBlank()) {
                Text(
                    text = scene.banner,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (scene.node.isInsightEnding) NoirAmber else NoirCrimson,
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
                    color = NoirAmber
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
                text = currentBeat.text,
                style = MaterialTheme.typography.bodyMedium,
                color = NoirTextPrimary
            )

            if (scene is ActiveSceneUi.Microscene && !scene.statSummary.isNullOrBlank()) {
                Text(
                    text = "Итог: ${scene.statSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirAmber,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(NoirCard)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            when {
                hasMoreBeats -> {
                    Button(
                        onClick = onAdvanceBeat,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NoirAmber, contentColor = NoirGraphite)
                    ) {
                        Text("Далее")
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
                scene is ActiveSceneUi.Microscene -> {
                    scene.scene.choices.forEach { choice ->
                        OutlinedButton(
                            onClick = { onChooseMicroscene(choice) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = choice.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NoirTextPrimary,
                                modifier = Modifier.padding(vertical = 3.dp)
                            )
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
                            OutlinedButton(
                                onClick = { onChooseCase(choice) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = choice.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NoirTextPrimary,
                                    modifier = Modifier.padding(vertical = 3.dp)
                                )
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
    val hasMoreBeats: Boolean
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
            else -> ""
        }
    val silhouette = npc?.silhouette ?: if (id == "ellen") "npc_female" else null
    return SpeakerMeta(name, role, silhouette)
}
