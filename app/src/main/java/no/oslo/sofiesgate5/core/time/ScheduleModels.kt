package no.oslo.sofiesgate5.core.time

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDateTime

@Serializable
enum class TimeWindow {
    MORNING, // 07:00 - 09:00
    WORK,    // 09:00 - 18:00
    EVENING, // 18:00 - 23:00
    NIGHT    // 23:00 - 07:00
}

@Serializable
enum class DayType {
    WEEKDAY,
    WEEKEND
}

@Serializable
enum class AlcoholStage(val level: Int, val displayLabel: String) {
    SOBER(0, "Трезв"),
    DRINKING(1, "Срыв"),
    BINGE(2, "Запой"),
    REHAB(3, "Клиника")
}

fun LocalDateTime.toTimeWindow(): TimeWindow = when (hour) {
    in 7..8 -> TimeWindow.MORNING
    in 9..17 -> TimeWindow.WORK
    in 18..22 -> TimeWindow.EVENING
    else -> TimeWindow.NIGHT
}

fun LocalDateTime.isNightVisual(): Boolean = hour < 7 || hour >= 19

fun DayOfWeek.toDayType(): DayType =
    if (this == DayOfWeek.SATURDAY || this == DayOfWeek.SUNDAY) DayType.WEEKEND else DayType.WEEKDAY

fun LocalDateTime.nightCycleKey(): String =
    if (hour >= 23) toLocalDate().toString() else toLocalDate().minusDays(1).toString()

fun TimeWindow.russianLabel(): String = when (this) {
    TimeWindow.MORNING -> "Утро"
    TimeWindow.WORK -> "Рабочий день"
    TimeWindow.EVENING -> "Вечер"
    TimeWindow.NIGHT -> "Ночь"
}

fun DayOfWeek.russianShort(): String = when (this) {
    DayOfWeek.MONDAY -> "Пн"
    DayOfWeek.TUESDAY -> "Вт"
    DayOfWeek.WEDNESDAY -> "Ср"
    DayOfWeek.THURSDAY -> "Чт"
    DayOfWeek.FRIDAY -> "Пт"
    DayOfWeek.SATURDAY -> "Сб"
    DayOfWeek.SUNDAY -> "Вс"
}

fun isHourInRange(hour: Int, minHour: Int?, maxHour: Int?): Boolean {
    if (minHour == null && maxHour == null) return true
    val lo = minHour ?: 0
    val hi = maxHour ?: 24
    return if (lo <= hi) {
        hour in lo until hi
    } else {
        hour >= lo || hour < hi
    }
}
