package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.DayType
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.isNightVisual
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.GameState

data class HarryVisualState(
    val backgroundDay: String,
    val backgroundNight: String?,
    val isNightVisual: Boolean,
    val harryEmotion: String?,
    val isSmokingVisual: Boolean,
    val locationShort: String,
    val statusShort: String,
    val severity: VisualSeverity,
    val isGlitching: Boolean = false
)

enum class VisualSeverity { CALM, TENSE, CRITICAL }

class HarryVisualStateResolver(private val clock: ClockProvider) {

    fun resolve(state: GameState): HarryVisualState {
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val dt = clock.dateTimeAt(nowMillis)
        val isNight = dt.isNightVisual()
        val window = dt.toTimeWindow()
        val dayType = dt.dayOfWeek.toDayType()
        val todayIso = dt.toLocalDate().toString()
        val onDuty = dayType == DayType.WEEKDAY && window == TimeWindow.WORK && state.workLeaveDateIso != todayIso
        val workingOvertime = state.activeCase?.isOvertimeApprovedForCurrentStep() == true && !onDuty

        if (state.alcoholStage == AlcoholStage.REHAB) {
            return HarryVisualState(
                backgroundDay = "bg_clinic_rehab",
                backgroundNight = "bg_clinic_rehab_night",
                isNightVisual = isNight,
                harryEmotion = if (state.stress > 60) "crisis" else "sad",
                isSmokingVisual = false,
                locationShort = "Клиника",
                statusShort = "Восстановление ${state.rehabCheckpointsDone}/3",
                severity = VisualSeverity.CRITICAL,
                isGlitching = false
            )
        }

        if (state.alcoholStage == AlcoholStage.BINGE) {
            return HarryVisualState(
                backgroundDay = "bg_apt_binge",
                backgroundNight = "bg_apt_binge",
                isNightVisual = isNight,
                harryEmotion = "crisis",
                isSmokingVisual = state.isSmoking,
                locationShort = "Запой",
                statusShort = "Не отвечает",
                severity = VisualSeverity.CRITICAL,
                isGlitching = true
            )
        }

        if (state.isSleeping) {
            return HarryVisualState(
                backgroundDay = "bg_apt_evening",
                backgroundNight = "bg_apt_evening",
                isNightVisual = true,
                harryEmotion = null,
                isSmokingVisual = false,
                locationShort = "Софиес гате",
                statusShort = "Спит",
                severity = VisualSeverity.CALM,
                isGlitching = false
            )
        }

        val emotion = when {
            state.alcoholStage == AlcoholStage.DRINKING -> "crisis"
            state.isSmoking -> "smoking"
            state.stress >= 72 -> "angry"
            state.health <= 38 || state.energy <= 28 -> "sad"
            else -> "normal"
        }

        val severity = when {
            state.alcoholStage == AlcoholStage.DRINKING || state.stress >= 75 || state.health <= 30 -> VisualSeverity.CRITICAL
            state.stress >= 55 || state.energy <= 35 || state.satiety <= 30 -> VisualSeverity.TENSE
            else -> VisualSeverity.CALM
        }

        // Persistent location override: stay in interrogation room, cafe with Ivana, gym, hockey arena, etc.
        val override = state.locationOverride
        if (override != null && nowMillis < override.expiresAtMillis) {
            return HarryVisualState(
                backgroundDay = override.backgroundDay,
                backgroundNight = override.backgroundNight,
                isNightVisual = isNight,
                harryEmotion = emotion,
                isSmokingVisual = emotion == "smoking",
                locationShort = override.locationShort,
                statusShort = override.statusShort,
                severity = severity,
                isGlitching = false
            )
        }

        return if (onDuty || workingOvertime) {
            HarryVisualState(
                backgroundDay = "bg_office_day",
                backgroundNight = "bg_office_night",
                isNightVisual = isNight,
                harryEmotion = emotion,
                isSmokingVisual = emotion == "smoking",
                locationShort = "Участок",
                statusShort = when {
                    state.alcoholStage == AlcoholStage.DRINKING -> "На грани срыва"
                    workingOvertime -> "Сверхурочно"
                    state.activeCase != null -> "Разбирает улики"
                    state.isSmoking -> "Курит у окна"
                    else -> "На смене"
                },
                severity = severity,
                isGlitching = false
            )
        } else {
            HarryVisualState(
                backgroundDay = "bg_apt_morning",
                backgroundNight = "bg_apt_evening",
                isNightVisual = isNight,
                harryEmotion = emotion,
                isSmokingVisual = emotion == "smoking",
                locationShort = "Софиес гате",
                statusShort = when {
                    state.alcoholStage == AlcoholStage.DRINKING -> "Пьёт в одиночку"
                    state.isSmoking -> "Курит на кухне"
                    window == TimeWindow.NIGHT -> "Бессонница"
                    else -> "Дома"
                },
                severity = severity,
                isGlitching = false
            )
        }
    }
}
