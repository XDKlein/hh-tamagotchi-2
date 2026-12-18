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
    val rehabCheckpoints: List<RehabCheckpointDef> = emptyList()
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
    val allowedSchedules: List<ScheduleRule> = emptyList(),
    val allowDuringWorkIfWorkLeave: Boolean = false,
    val blockedInStages: List<AlcoholStage> = emptyList(),
    val minRelations: Map<String, Int> = emptyMap(),
    val microsceneIds: List<String> = emptyList()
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
