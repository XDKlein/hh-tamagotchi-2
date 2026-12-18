package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.DayType
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.DailySimulationConfig
import no.oslo.sofiesgate5.data.model.GameState
import kotlin.math.min
import kotlin.math.roundToInt

class SimulationEngine(private val clock: ClockProvider) {

    fun advance(
        initialState: GameState,
        nowMillis: Long,
        config: DailySimulationConfig
    ): GameState {
        if (initialState.lastUpdatedMillis <= 0L) {
            return initialState.copy(
                lastUpdatedMillis = nowMillis,
                stageEnteredAtMillis = if (initialState.stageEnteredAtMillis == 0L) nowMillis else initialState.stageEnteredAtMillis
            )
        }
        if (nowMillis <= initialState.lastUpdatedMillis) {
            return syncCaseTimerFreezeFlags(initialState, nowMillis)
        }

        val totalDeltaMillis = nowMillis - initialState.lastUpdatedMillis
        val totalDeltaHours = totalDeltaMillis / 3_600_000.0
        val longAbsenceGuard = totalDeltaHours >= 6.0 &&
            (initialState.alcoholStage == AlcoholStage.SOBER || initialState.alcoholStage == AlcoholStage.DRINKING)

        var state = migrateLegacyCaseTimerIfNeeded(initialState, nowMillis)
        var cursor = state.lastUpdatedMillis
        var satiety = state.satiety.toDouble()
        var energy = state.energy.toDouble()
        var health = state.health.toDouble()
        var stress = state.stress.toDouble()
        var reputation = state.reputation.toDouble()
        var ivana = state.ivanaRelation.toDouble()

        val stepMillis = 900_000L // 15-minute deterministic integration segments

        while (cursor < nowMillis) {
            val next = min(cursor + stepMillis, nowMillis)
            val dtMillis = next - cursor
            val dtHours = dtMillis / 3_600_000.0
            val dt = clock.dateTimeAt(next)
            val window = dt.toTimeWindow()
            val dayType = dt.dayOfWeek.toDayType()
            val todayIso = dt.toLocalDate().toString()
            val onDuty = dayType == DayType.WEEKDAY && window == TimeWindow.WORK && state.workLeaveDateIso != todayIso

            if (state.alcoholStage == AlcoholStage.REHAB) {
                satiety = (satiety + 4.0 * dtHours).coerceAtMost(80.0)
                energy = (energy + 5.0 * dtHours).coerceAtMost(85.0)
                health = (health + 3.5 * dtHours).coerceAtMost(75.0)
                stress = (stress - 4.0 * dtHours).coerceAtLeast(25.0)
                state = state.copy(isSmoking = false, isSleeping = false)

                val rehabElapsedHours = (next - state.stageEnteredAtMillis) / 3_600_000.0
                if (rehabElapsedHours >= config.rehabDurationHours ||
                    state.rehabCheckpointsDone >= config.rehabCheckpointsRequired
                ) {
                    satiety = 75.0
                    energy = 80.0
                    health = 70.0
                    stress = 30.0
                    state = state.copy(
                        alcoholStage = AlcoholStage.SOBER,
                        stageEnteredAtMillis = next,
                        rehabCheckpointsDone = 0,
                        bingeRecoverySteps = 0,
                        triggeredCrisisIdsInCurrentBinge = emptyList(),
                        activeCase = state.activeCase?.copy(pausedForRehab = false),
                        pendingAlertText = "Харри выписан из клиники. Физически он в норме, но доверие близких и коллег придётся возвращать заново."
                    ).appendJournal(next, "Харри выписался из клиники и вернулся на Софиес гате 5.", "REHAB")
                }
                cursor = next
                continue
            }

            if (state.isSleeping) {
                // Slower hunger drain overnight so Harry wakes up hungry for breakfast
                satiety -= 5.0 * dtHours
                energy += 12.5 * dtHours
                stress -= 3.2 * dtHours
                if (satiety > 20.0) health += 1.4 * dtHours
                state = state.copy(isSmoking = false)

                val wokeUpMorning = dt.hour in 7..11 && (next - state.sleepStartedAtMillis) >= 3_600_000L
                if (energy >= 95.0 || wokeUpMorning) {
                    state = state.copy(isSleeping = false)
                        .appendJournal(next, "Харри проснулся на Софиес гате.", "DAILY")
                }
                state = advanceActiveCaseTimerSegment(state, dtMillis, window, dayType, todayIso, onDuty, isSleeping = true)
                cursor = next
                continue
            }

            // Awake satiety drain: 100 -> 0 in 5 hours (20.0 / hr), requiring at least 3 meals/day
            val satietyDrain = 20.0
            val energyDrain = if (onDuty) 5.5 else 3.6
            satiety -= satietyDrain * dtHours
            energy -= energyDrain * dtHours

            // Advance active case timer with workday / overtime rules
            val prevCase = state.activeCase
            val workingOvertimeNow = prevCase != null &&
                prevCase.pendingNodeEntry &&
                prevCase.remainingWorkMillis > 0L &&
                prevCase.overtimeApprovedDateIso == todayIso &&
                !onDuty &&
                window != TimeWindow.NIGHT

            if (workingOvertimeNow) {
                energy -= 2.5 * dtHours
                stress += 3.2 * dtHours
            }

            state = advanceActiveCaseTimerSegment(state, dtMillis, window, dayType, todayIso, onDuty, isSleeping = false)

            // Auto-coffee during work hours when exhausted
            if (onDuty && energy < 32.0 && state.alcoholStage != AlcoholStage.BINGE) {
                energy += 6.5 * dtHours
                stress += 5.0 * dtHours
                health -= 1.8 * dtHours
            }

            // Poor satiety or low energy damages health
            var healthDelta = 0.0
            if (satiety < 25.0) healthDelta -= 3.2 * dtHours
            if (satiety <= 5.0) healthDelta -= 2.0 * dtHours
            if (energy < 25.0) healthDelta -= 2.4 * dtHours
            if (state.alcoholStage == AlcoholStage.DRINKING) healthDelta -= 3.0 * dtHours
            if (state.alcoholStage == AlcoholStage.BINGE) healthDelta -= 4.8 * dtHours
            if (satiety >= 55.0 && energy >= 55.0 && state.alcoholStage == AlcoholStage.SOBER) {
                healthDelta += 0.7 * dtHours
            }
            health += healthDelta

            // Key spiral rule: lower health accelerates stress growth
            val healthMultiplier = 1.0 + ((100.0 - health.coerceIn(0.0, 100.0)) / 55.0)
            var stressDelta = (if (onDuty) 3.2 else 1.7) * healthMultiplier * dtHours
            if (ivana < 35.0) stressDelta += 1.4 * dtHours

            val smokingNow = stress >= 58.0 && state.alcoholStage != AlcoholStage.REHAB
            if (smokingNow) {
                stressDelta -= 1.4 * dtHours
                health -= 2.0 * dtHours
            }
            stress += stressDelta
            state = state.copy(isSmoking = smokingNow)

            if (state.alcoholStage == AlcoholStage.BINGE) {
                if (onDuty) reputation -= 3.5 * dtHours
                ivana -= 2.0 * dtHours
                stress += 2.2 * dtHours
            }

            if (longAbsenceGuard) {
                satiety = satiety.coerceAtLeast(10.0)
                energy = energy.coerceAtLeast(18.0)
                health = health.coerceAtLeast(22.0)
                if (initialState.alcoholStage == AlcoholStage.SOBER) {
                    stress = stress.coerceAtMost(84.0)
                }
            }

            when (state.alcoholStage) {
                AlcoholStage.SOBER -> {
                    if (stress > 85.0 && !longAbsenceGuard) {
                        state = state.copy(
                            alcoholStage = AlcoholStage.DRINKING,
                            stageEnteredAtMillis = next,
                            pendingAlertText = "Стресс пробил предел — Харри сорвался на выпивку."
                        ).appendJournal(next, "Сигареты не помогли. Харри налил первый стакан.", "CRISIS")
                    }
                }
                AlcoholStage.DRINKING -> {
                    val hoursDrinking = (next - state.stageEnteredAtMillis) / 3_600_000.0
                    if (hoursDrinking >= 6.0 && stress >= 75.0 && !longAbsenceGuard) {
                        state = state.copy(
                            alcoholStage = AlcoholStage.BINGE,
                            stageEnteredAtMillis = next,
                            bingeRecoverySteps = 0,
                            triggeredCrisisIdsInCurrentBinge = emptyList(),
                            pendingAlertText = "Харри ушёл в полноценный запой и перестал выходить на службу."
                        ).appendJournal(next, "Срыв перешёл в запой. Харри закрылся на Софиес гате.", "CRISIS")
                    } else if (stress < 50.0 && hoursDrinking >= 4.0) {
                        state = state.copy(
                            alcoholStage = AlcoholStage.SOBER,
                            stageEnteredAtMillis = next
                        ).appendJournal(next, "Харри сумел остановиться до настоящего запоя.", "DAILY")
                    }
                }
                AlcoholStage.BINGE -> {
                    val hoursBinge = (next - state.stageEnteredAtMillis) / 3_600_000.0
                    if (hoursBinge >= 28.0) {
                        reputation = (reputation - 18.0).coerceAtLeast(5.0)
                        ivana = (ivana - 18.0).coerceAtLeast(5.0)
                        state = state.copy(
                            alcoholStage = AlcoholStage.REHAB,
                            stageEnteredAtMillis = next,
                            rehabCheckpointsDone = 0,
                            lastRehabCheckpointMillis = next,
                            philipRelation = (state.philipRelation - 14).coerceAtLeast(5),
                            activeCase = state.activeCase?.copy(pausedForRehab = true),
                            pendingAlertText = "Запой затянулся — Харри отправили в принудительную клинику."
                        ).appendJournal(next, "Харри доставили в клинику на принудительное восстановление.", "REHAB")
                    }
                }
                AlcoholStage.REHAB -> Unit
            }

            satiety = satiety.coerceIn(0.0, 100.0)
            energy = energy.coerceIn(0.0, 100.0)
            health = health.coerceIn(0.0, 100.0)
            stress = stress.coerceIn(0.0, 100.0)
            reputation = reputation.coerceIn(0.0, 100.0)
            ivana = ivana.coerceIn(0.0, 100.0)

            cursor = next
        }

        var finalState = state.copy(
            lastUpdatedMillis = nowMillis,
            satiety = satiety.roundToInt().coerceIn(0, 100),
            energy = energy.roundToInt().coerceIn(0, 100),
            health = health.roundToInt().coerceIn(0, 100),
            stress = stress.roundToInt().coerceIn(0, 100),
            reputation = reputation.roundToInt().coerceIn(0, 100),
            ivanaRelation = ivana.roundToInt().coerceIn(0, 100)
        )

        finalState = syncCaseTimerFreezeFlags(finalState, nowMillis)

        if (longAbsenceGuard && finalState.stress >= 78 && finalState.pendingAlertText == null) {
            finalState = finalState.copy(
                pendingAlertText = "Пока тебя не было, Харри дошёл до края и держится на сигаретах."
            ).appendJournal(nowMillis, "За время отсутствия Харри выдохся и вплотную подошёл к срыву.", "DAILY")
        }

        return finalState
    }

    private fun migrateLegacyCaseTimerIfNeeded(state: GameState, nowMillis: Long): GameState {
        val active = state.activeCase ?: return state
        if (active.pendingNodeEntry && active.remainingWorkMillis <= 0L && active.nextStepAvailableAtMillis > nowMillis) {
            return state.copy(
                activeCase = active.copy(
                    remainingWorkMillis = active.nextStepAvailableAtMillis - nowMillis
                )
            )
        }
        return state
    }

    private fun advanceActiveCaseTimerSegment(
        state: GameState,
        dtMillis: Long,
        window: TimeWindow,
        dayType: DayType,
        todayIso: String,
        onDuty: Boolean,
        isSleeping: Boolean
    ): GameState {
        val active = state.activeCase ?: return state
        if (!active.pendingNodeEntry || active.remainingWorkMillis <= 0L) return state
        if (state.alcoholStage == AlcoholStage.BINGE || state.alcoholStage == AlcoholStage.REHAB || isSleeping) {
            return state.copy(activeCase = active.copy(timerFrozen = true))
        }

        val approvedToday = active.overtimeApprovedDateIso == todayIso
        val declinedToday = active.overtimeDeclinedDateIso == todayIso

        val canTickNow = when {
            onDuty -> true
            dayType == DayType.WEEKDAY && window == TimeWindow.EVENING && approvedToday -> true
            dayType == DayType.WEEKEND && window != TimeWindow.NIGHT && approvedToday -> true
            else -> false
        }

        if (canTickNow) {
            val remaining = (active.remainingWorkMillis - dtMillis).coerceAtLeast(0L)
            return state.copy(
                activeCase = active.copy(
                    remainingWorkMillis = remaining,
                    timerFrozen = false,
                    overtimePromptPending = false
                )
            )
        }

        // Workday ended (weekday EVENING or weekend daytime) and timer still running -> offer overtime!
        val shouldOfferOvertime = (
            (dayType == DayType.WEEKDAY && window == TimeWindow.EVENING) ||
                (dayType == DayType.WEEKEND && window != TimeWindow.NIGHT)
            ) && !approvedToday && !declinedToday

        return state.copy(
            activeCase = active.copy(
                timerFrozen = true,
                overtimePromptPending = shouldOfferOvertime
            )
        )
    }

    fun syncCaseTimerFreezeFlags(state: GameState, nowMillis: Long): GameState {
        val active = state.activeCase ?: return state
        if (!active.pendingNodeEntry || active.remainingWorkMillis <= 0L) {
            return if (active.timerFrozen || active.overtimePromptPending) {
                state.copy(activeCase = active.copy(timerFrozen = false, overtimePromptPending = false))
            } else state
        }
        val dt = clock.dateTimeAt(nowMillis)
        val window = dt.toTimeWindow()
        val dayType = dt.dayOfWeek.toDayType()
        val todayIso = dt.toLocalDate().toString()
        val onDuty = dayType == DayType.WEEKDAY && window == TimeWindow.WORK && state.workLeaveDateIso != todayIso
        val approvedToday = active.overtimeApprovedDateIso == todayIso
        val declinedToday = active.overtimeDeclinedDateIso == todayIso

        val activeNow = !state.isSleeping &&
            state.alcoholStage != AlcoholStage.BINGE &&
            state.alcoholStage != AlcoholStage.REHAB &&
            (onDuty || (approvedToday && window != TimeWindow.NIGHT))

        val offerOvertime = !activeNow &&
            !state.isSleeping &&
            state.alcoholStage != AlcoholStage.BINGE &&
            state.alcoholStage != AlcoholStage.REHAB &&
            !approvedToday && !declinedToday &&
            ((dayType == DayType.WEEKDAY && window == TimeWindow.EVENING) ||
                (dayType == DayType.WEEKEND && window != TimeWindow.NIGHT))

        return state.copy(
            activeCase = active.copy(
                timerFrozen = !activeNow,
                overtimePromptPending = offerOvertime
            )
        )
    }
}
