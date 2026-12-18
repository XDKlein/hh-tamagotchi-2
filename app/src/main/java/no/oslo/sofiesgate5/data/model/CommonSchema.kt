package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable
import no.oslo.sofiesgate5.core.time.DayType
import no.oslo.sofiesgate5.core.time.TimeWindow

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
data class SmsReplyOption(
    val id: String,
    val text: String,
    val followUpText: String = "",
    val effects: StatEffects = StatEffects(),
    val logText: String = ""
)
