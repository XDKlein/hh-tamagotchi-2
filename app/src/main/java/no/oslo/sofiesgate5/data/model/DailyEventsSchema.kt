package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable
import no.oslo.sofiesgate5.core.time.AlcoholStage

@Serializable
data class DailyEventsPack(
    val schemaVersion: Int = 1,
    val contentType: String = "daily_events",
    val packId: String = "core_daily_v1",
    val config: DailySimulationConfig = DailySimulationConfig(),
    val actions: List<DailyActionDef> = emptyList(),
    val microscenes: List<MicrosceneDef> = emptyList(),
    val crisisChains: List<CrisisSceneDef> = emptyList(),
    val rehabCheckpoints: List<RehabCheckpointDef> = emptyList(),
    val specialEvents: List<SpecialEventDef> = emptyList(),
    val weeklyDomesticEvents: List<SpecialEventDef> = emptyList(),
    val outgoingSmsTemplates: List<OutgoingSmsTemplateDef> = emptyList()
)

@Serializable
data class DailySimulationConfig(
    val bingeRecoveryStepsRequired: Int = 2,
    val rehabDurationHours: Int = 14,
    val rehabCheckpointsRequired: Int = 3
)

@Serializable
enum class CooldownType {
    NONE,
    HOURS,
    CALENDAR_DAY,
    NIGHT_CYCLE
}

@Serializable
data class DailyActionDef(
    val id: String,
    val title: String,
    val category: String = "BASIC",
    val cooldownType: CooldownType = CooldownType.NONE,
    val cooldownHours: Int = 0,
    val minHour: Int? = null,
    val maxHour: Int? = null,
    val allowedSchedules: List<ScheduleRule> = emptyList(),
    val allowDuringWorkIfWorkLeave: Boolean = false,
    val blockedInStages: List<AlcoholStage> = emptyList(),
    val minRelations: Map<String, Int> = emptyMap(),
    val microsceneIds: List<String> = emptyList(),
    val locationShort: String? = null,
    val statusShort: String? = null,
    val locationDurationMinutes: Int = 45
)

@Serializable
data class ActionFlags(
    val grantsWorkLeaveToday: Boolean = false,
    val startsSleep: Boolean = false,
    val grantsInsomniaCaseNote: Boolean = false
)

@Serializable
data class MicrosceneDef(
    val id: String,
    val background: String = "bg_apt_morning",
    val backgroundNight: String? = null,
    val locationShort: String? = null,
    val statusShort: String? = null,
    val beats: List<DialogueBeat> = emptyList(),
    val choices: List<MicrosceneChoiceDef> = emptyList()
)

@Serializable
data class MicrosceneChoiceDef(
    val id: String,
    val text: String,
    val effects: StatEffects = StatEffects(),
    val actionFlags: ActionFlags = ActionFlags(),
    val followUpBeat: DialogueBeat? = null,
    val triggersEventId: String? = null,
    val eventDelayMinutes: Int = 0,
    val logText: String = ""
)

@Serializable
data class CrisisSceneDef(
    val id: String,
    val title: String,
    val minBingeHours: Int = 4,
    val oneTimePerBinge: Boolean = true,
    val background: String = "bg_apt_binge",
    val backgroundNight: String? = null,
    val beats: List<DialogueBeat> = emptyList(),
    val choices: List<CrisisChoiceDef> = emptyList()
)

@Serializable
data class CrisisChoiceDef(
    val id: String,
    val text: String,
    val effects: StatEffects = StatEffects(),
    val bingeRecoveryDelta: Int = 0,
    val forceRehabIfBingeHoursGte: Int? = null,
    val logText: String = ""
)

@Serializable
data class RehabCheckpointDef(
    val id: String,
    val order: Int = 1,
    val minHoursSincePrevious: Int = 2,
    val background: String = "bg_clinic_rehab",
    val backgroundNight: String? = "bg_clinic_rehab_night",
    val beats: List<DialogueBeat> = emptyList(),
    val choices: List<RehabChoiceDef> = emptyList()
)

@Serializable
data class RehabChoiceDef(
    val id: String,
    val text: String,
    val effects: StatEffects = StatEffects(),
    val rehabProgressDelta: Int = 1,
    val logText: String = ""
)

@Serializable
data class SpecialEventDef(
    val id: String,
    val title: String,
    val kind: String = "PROBLEM", // PROBLEM, RIVAL, DREAM, WEEKLY_DOMESTIC, FOLLOWUP, RARE
    val priority: Int = 50,
    val cooldownHours: Int = 36,
    val manualTriggerOnly: Boolean = false,
    val isCustom: Boolean = false,
    val triggers: SpecialEventTriggers = SpecialEventTriggers(),
    val background: String = "bg_oslo_street",
    val backgroundNight: String? = null,
    val entryNodeId: String? = null,
    val nodes: List<SpecialEventNodeDef> = emptyList(),
    val beats: List<DialogueBeat> = emptyList(),
    val choices: List<SpecialEventChoiceDef> = emptyList()
) {
    fun isBranching(): Boolean = !entryNodeId.isNullOrBlank() && nodes.isNotEmpty()
    fun entryNode(): SpecialEventNodeDef? = nodes.firstOrNull { it.id == entryNodeId } ?: nodes.firstOrNull()
}

@Serializable
data class SpecialEventNodeDef(
    val id: String,
    val stageTitle: String = "",
    val background: String? = null,
    val backgroundNight: String? = null,
    val endingType: String? = null, // VICTORY, PARTIAL, DEFEAT
    val endingSummary: String = "",
    val endingEffects: StatEffects = StatEffects(),
    val grantsCaseBonus: Boolean = false,
    val triggersDrinkingRelapse: Boolean = false,
    val logText: String = "",
    val beats: List<DialogueBeat> = emptyList(),
    val choices: List<SpecialEventChoiceDef> = emptyList()
) {
    fun isEnding(): Boolean = !endingType.isNullOrBlank() || choices.isEmpty()
}

@Serializable
data class SpecialEventTriggers(
    val eventCategory: String = "GENERAL", // IVANA_TIME, PHILIP_TIME, WORK_PROBLEM, INVESTIGATION, WEEKLY_DOMESTIC, DREAM
    val triggerSource: String = "AUTONOMOUS", // AUTONOMOUS, SMS_LINKED, CASE_LINKED
    val minHour: Int? = null,
    val maxHour: Int? = null,
    val maxPerDayInCategory: Int = 1,
    val categoryCooldownHours: Int = 16,
    val expiresAfterMinutes: Int? = null,
    val requiresOvertime: Boolean = false,
    val requiresDlcCompleted: String? = null,
    val allowedSchedules: List<ScheduleRule> = emptyList(),
    val alcoholStages: List<AlcoholStage> = listOf(AlcoholStage.SOBER, AlcoholStage.DRINKING),
    val maxIvanaRelation: Int? = null,
    val maxPhilipRelation: Int? = null,
    val maxReputation: Int? = null,
    val minStress: Int? = null,
    val requiresActiveCase: Boolean = false,
    val chance: Double = 0.35
)

@Serializable
data class SpecialEventChoiceDef(
    val id: String,
    val text: String,
    val check: StatCheckDef? = null,
    val nextNodeId: String? = null,
    val failNodeId: String? = null,
    val effects: StatEffects = StatEffects(),
    val failEffects: StatEffects? = null,
    val followUpBeat: DialogueBeat? = null,
    val failFollowUpBeat: DialogueBeat? = null,
    val grantsCaseBonus: Boolean = false,
    val logText: String = "",
    val failLogText: String = ""
)

@Serializable
data class OutgoingSmsTemplateDef(
    val id: String,
    val targetThreadId: String,
    val label: String,
    val outgoingText: String,
    val replyText: String = "",
    val kind: String = "ONESHOT", // ONESHOT, SWEET, CHECKIN
    val oneTimeOnly: Boolean = true,
    val cooldownHours: Int = 4,
    val requiresActiveCase: Boolean = false,
    val requiresCaseId: String? = null,
    val requiresAlcoholStages: List<AlcoholStage> = emptyList(),
    val minStress: Int? = null,
    val maxStress: Int? = null,
    val requiresWorkProblemContext: Boolean = false,
    val morningReplyText: String? = null,
    val workReplyText: String? = null,
    val eveningReplyText: String? = null,
    val nightReplyText: String? = null,
    val sarcasticSpamReplyText: String? = null,
    val workNoReplyChance: Double = 0.0,
    val otherNoReplyChance: Double = 0.0,
    val delayedReplyText: String? = null,
    val delayedReplyMinMinutes: Int = 35,
    val delayedReplyMaxMinutes: Int = 90,
    val effects: StatEffects = StatEffects(),
    val triggersEventId: String? = null,
    val eventDelayMinutes: Int = 0,
    val logText: String = ""
)
