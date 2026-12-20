package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.DayType
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.isHourInRange
import no.oslo.sofiesgate5.core.time.nightCycleKey
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CooldownRecord
import no.oslo.sofiesgate5.data.model.CooldownType
import no.oslo.sofiesgate5.data.model.DailyActionDef
import no.oslo.sofiesgate5.data.model.GameState

data class ActionAvailability(
    val isAvailable: Boolean,
    val disabledReason: String? = null
)

class CooldownManager(private val clock: ClockProvider) {

    fun checkAvailability(action: DailyActionDef, state: GameState): ActionAvailability {
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val nowDt = clock.dateTimeAt(nowMillis)
        val todayIso = nowDt.toLocalDate().toString()
        val window = nowDt.toTimeWindow()
        val dayType = nowDt.dayOfWeek.toDayType()

        if (state.alcoholStage in action.blockedInStages) {
            val reason = when (state.alcoholStage) {
                AlcoholStage.BINGE -> "Недоступно в запое"
                AlcoholStage.REHAB -> "Харри в клинике"
                else -> "Сейчас недоступно"
            }
            return ActionAvailability(false, reason)
        }

        if (state.isSleeping && action.id != "act_night_insomnia") {
            return ActionAvailability(false, "Харри спит")
        }

        // Strict hour bounds (e.g. Ivana cafe <= 21:00, Ivana home <= 22:00, Philip <= 20:00)
        if (!isHourInRange(nowDt.hour, action.minHour, action.maxHour)) {
            val reason = when {
                action.maxHour != null && nowDt.hour >= action.maxHour -> "Слишком поздно"
                action.minHour != null && nowDt.hour < action.minHour -> "Слишком рано"
                else -> "Неподходящее время"
            }
            return ActionAvailability(false, reason)
        }

        val hasWorkLeaveToday = state.workLeaveDateIso == todayIso
        val matchesSchedule = action.allowedSchedules.isEmpty() || action.allowedSchedules.any { rule ->
            dayType in rule.days && window in rule.timeWindows
        }
        val allowedByLeave = action.allowDuringWorkIfWorkLeave && window == TimeWindow.WORK && hasWorkLeaveToday

        if (!matchesSchedule && !allowedByLeave) {
            val reason = when {
                window == TimeWindow.WORK && dayType == DayType.WEEKDAY -> "Рабочая смена"
                window == TimeWindow.NIGHT -> "Ночное время"
                action.category == "NIGHT" -> "Только ночью"
                else -> "Неподходящее время"
            }
            return ActionAvailability(false, reason)
        }

        for ((contact, minVal) in action.minRelations) {
            if (state.relationFor(contact) < minVal) {
                return ActionAvailability(false, "Недостаточно доверия")
            }
        }

        val record = state.cooldowns[action.id] ?: return ActionAvailability(true)
        return when (action.cooldownType) {
            CooldownType.NONE -> ActionAvailability(true)
            CooldownType.HOURS -> {
                val cooldownMillis = action.cooldownHours * 3_600_000L
                val remaining = (record.lastUsedMillis + cooldownMillis) - nowMillis
                if (remaining > 0L) {
                    val totalMin = (remaining / 60_000L).coerceAtLeast(1L)
                    val h = totalMin / 60
                    val m = totalMin % 60
                    val formatted = if (h > 0) "Через ${h}ч ${m}м" else "Через ${m}м"
                    ActionAvailability(false, formatted)
                } else {
                    ActionAvailability(true)
                }
            }
            CooldownType.CALENDAR_DAY -> {
                if (record.lastUsedDateIso == todayIso) {
                    ActionAvailability(false, "Уже был сегодня")
                } else {
                    ActionAvailability(true)
                }
            }
            CooldownType.NIGHT_CYCLE -> {
                if (record.lastUsedNightCycleKey == nowDt.nightCycleKey()) {
                    ActionAvailability(false, "Уже было этой ночью")
                } else {
                    ActionAvailability(true)
                }
            }
        }
    }

    fun recordUsage(state: GameState, actionId: String): GameState {
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val nowDt = clock.dateTimeAt(nowMillis)
        val rec = CooldownRecord(
            lastUsedMillis = nowMillis,
            lastUsedDateIso = nowDt.toLocalDate().toString(),
            lastUsedNightCycleKey = nowDt.nightCycleKey()
        )
        return state.copy(cooldowns = state.cooldowns + (actionId to rec))
    }
}
