package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable
import no.oslo.sofiesgate5.core.time.AlcoholStage

@Serializable
data class CaseDefinition(
    val schemaVersion: Int = 1,
    val contentType: String = "case",
    val id: String,
    val order: Int = 999,
    val title: String,
    val subtitle: String = "",
    val synopsis: String = "",
    val entryNodeId: String,
    val insightProcConfig: InsightProcConfig = InsightProcConfig(),
    val npcs: List<CaseNpcDef> = emptyList(),
    val initialClueIds: List<String> = emptyList(),
    val clueCatalog: List<ClueDef> = emptyList(),
    val messages: List<CaseMessageDef> = emptyList(),
    val nodes: List<CaseNodeDef> = emptyList(),
    val resolution: CaseResolutionDef = CaseResolutionDef()
)

@Serializable
data class InsightProcConfig(
    val chance: Double = 0.08,
    val conditionMode: String = "OR",
    val minStress: Int = 80,
    val allowedStages: List<AlcoholStage> = listOf(AlcoholStage.DRINKING, AlcoholStage.BINGE),
    val minCluesRequired: Int = 1
)

@Serializable
data class CaseNpcDef(
    val id: String,
    val displayName: String,
    val role: String = "",
    val silhouette: String = "npc_unknown"
)

@Serializable
data class ClueDef(
    val id: String,
    val title: String,
    val description: String,
    val category: String = "EVIDENCE"
)

@Serializable
data class ClueUpdateDef(
    val clueId: String,
    val newDescription: String,
    val markContradiction: Boolean = false
)

@Serializable
data class CaseMessageDef(
    val id: String,
    val threadId: String,
    val senderId: String,
    val senderName: String,
    val silhouette: String? = null,
    val triggerNodeId: String,
    val delayMinutes: Int = 0,
    val importance: String = "NORMAL",
    val text: String,
    val unlockClueIds: List<String> = emptyList(),
    val ignoreTimeoutMinutes: Int? = null,
    val ignorePenalty: IgnorePenalty? = null,
    val replies: List<SmsReplyOption> = emptyList()
)

@Serializable
data class CaseNodeDef(
    val id: String,
    val stageTitle: String = "",
    val background: String = "bg_office_day",
    val backgroundNight: String? = null,
    val allowOvertimeEvening: Boolean = true,
    val isErrorBranch: Boolean = false,
    val isCaseSolved: Boolean = false,
    val isInsightEnding: Boolean = false,
    val addsClues: List<String> = emptyList(),
    val updatesClues: List<ClueUpdateDef> = emptyList(),
    val beats: List<DialogueBeat> = emptyList(),
    val choices: List<CaseChoiceDef> = emptyList()
)

@Serializable
data class StatCheckDef(
    val stat: String,
    val operator: String = "GTE",
    val threshold: Int = 50,
    val hidden: Boolean = false,
    val allowInsightProc: Boolean = false
)

@Serializable
data class CaseChoiceDef(
    val id: String,
    val text: String,
    val check: StatCheckDef? = null,
    val requiredClueIds: List<String> = emptyList(),
    val bonusClueIds: List<String> = emptyList(),
    val effects: StatEffects = StatEffects(),
    val nextNodeId: String,
    val failNodeId: String? = null,
    val insightProcNodeId: String? = null,
    val waitMinutes: Int? = null,
    val triggersEventId: String? = null,
    val eventDelayMinutes: Int = 0,
    val logText: String = ""
)

@Serializable
data class CaseResolutionDef(
    val solvedEffects: StatEffects = StatEffects(reputation = 15, stress = -15),
    val insightEffects: StatEffects = StatEffects(reputation = 8, stress = -5),
    val archiveSummary: String = ""
)
