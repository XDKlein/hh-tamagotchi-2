package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable
import no.oslo.sofiesgate5.core.time.DayType
import no.oslo.sofiesgate5.core.time.TimeWindow

@Serializable
enum class SmsCategory {
    ROUTINE,
    INVITATION,
    WORK,
    CONFLICT,
    RIVAL,
    CASE
}

@Serializable
data class StatEffects(
    val satiety: Int = 0,
    val energy: Int = 0,
    val health: Int = 0,
    val stress: Int = 0,
    val reputation: Int = 0,
    val ivana: Int = 0,
    val philip: Int = 0,
    val ellen: Int = 0
) {
    fun formatRussianSummary(): String {
        val parts = mutableListOf<String>()
        fun add(label: String, value: Int) {
            if (value != 0) parts += "$label ${if (value > 0) "+$value" else "$value"}"
        }
        add("Сытость", satiety)
        add("Бодрость", energy)
        add("Здоровье", health)
        add("Стресс", stress)
        add("Доверие", reputation)
        add("Ивана", ivana)
        add("Филипп", philip)
        add("Эллен", ellen)
        return parts.joinToString(", ")
    }
}

@Serializable
data class ScheduleRule(
    val days: List<DayType> = listOf(DayType.WEEKDAY, DayType.WEEKEND),
    val timeWindows: List<TimeWindow> = TimeWindow.entries
)

@Serializable
data class DialogueBeat(
    val speakerId: String,
    val speakerName: String? = null,
    val speakerRole: String? = null,
    val emotion: String = "normal",
    val text: String
)

@Serializable
data class IgnorePenalty(
    val effects: StatEffects = StatEffects(),
    val logText: String = ""
)

@Serializable
data class InvitationSpec(
    val id: String,
    val title: String,
    val contactId: String,
    val threadId: String,
    val requiredActionIds: List<String> = emptyList(),
    val deadlineHours: Int = 6,
    val fulfillBonus: StatEffects = StatEffects(),
    val noShowEffects: StatEffects = StatEffects(),
    val noShowSmsText: String = "",
    val noShowLogText: String = ""
)

@Serializable
data class SmsReplyOption(
    val id: String,
    val text: String,
    val followUpText: String = "",
    val effects: StatEffects = StatEffects(),
    val logText: String = "",
    val triggersEventId: String? = null,
    val eventDelayMinutes: Int = 0,
    val createsInvitation: InvitationSpec? = null
)
