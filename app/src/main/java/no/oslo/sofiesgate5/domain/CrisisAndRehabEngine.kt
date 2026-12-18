package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.data.model.CrisisChoiceDef
import no.oslo.sofiesgate5.data.model.CrisisSceneDef
import no.oslo.sofiesgate5.data.model.DailyEventsPack
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.RehabCheckpointDef
import no.oslo.sofiesgate5.data.model.RehabChoiceDef

data class BingeStatusInfo(
    val hoursInBinge: Double,
    val recoveryStepsDone: Int,
    val recoveryStepsRequired: Int,
    val availableCrisis: CrisisSceneDef?,
    val nextCrisisInMinutes: Long?
)

data class RehabStatusInfo(
    val checkpointsDone: Int,
    val checkpointsRequired: Int,
    val autoDischargeInMinutes: Long,
    val availableCheckpoint: RehabCheckpointDef?,
    val nextCheckpointInMinutes: Long?
)

data class CrisisResolutionResult(
    val newState: GameState,
    val outcomeMessage: String
)

class CrisisAndRehabEngine {

    fun syncPendingMarkers(
        state: GameState,
        pack: DailyEventsPack,
        nowMillis: Long
    ): GameState {
        return when (state.alcoholStage) {
            AlcoholStage.BINGE -> {
                val status = evaluateBingeStatus(state, pack, nowMillis)
                val crisisId = status.availableCrisis?.id
                if (crisisId != state.pendingCrisisId || state.pendingRehabCheckpointId != null) {
                    state.copy(pendingCrisisId = crisisId, pendingRehabCheckpointId = null)
                } else state
            }
            AlcoholStage.REHAB -> {
                val status = evaluateRehabStatus(state, pack, nowMillis)
                val cpId = status.availableCheckpoint?.id
                if (cpId != state.pendingRehabCheckpointId || state.pendingCrisisId != null) {
                    state.copy(pendingRehabCheckpointId = cpId, pendingCrisisId = null)
                } else state
            }
            else -> {
                if (state.pendingCrisisId != null || state.pendingRehabCheckpointId != null) {
                    state.copy(pendingCrisisId = null, pendingRehabCheckpointId = null)
                } else state
            }
        }
    }

    fun evaluateBingeStatus(
        state: GameState,
        pack: DailyEventsPack,
        nowMillis: Long
    ): BingeStatusInfo {
        val hoursInBinge = ((nowMillis - state.stageEnteredAtMillis).coerceAtLeast(0L)) / 3_600_000.0
        val unplayed = pack.crisisChains
            .filter { !it.oneTimePerBinge || it.id !in state.triggeredCrisisIdsInCurrentBinge }
            .sortedBy { it.minBingeHours }

        val ready = unplayed.firstOrNull { hoursInBinge >= it.minBingeHours }
        val nextUpcoming = if (ready == null) unplayed.firstOrNull() else null
        val waitMinutes = nextUpcoming?.let {
            (((it.minBingeHours - hoursInBinge) * 60.0).toLong()).coerceAtLeast(1L)
        }

        return BingeStatusInfo(
            hoursInBinge = hoursInBinge,
            recoveryStepsDone = state.bingeRecoverySteps,
            recoveryStepsRequired = pack.config.bingeRecoveryStepsRequired,
            availableCrisis = ready,
            nextCrisisInMinutes = waitMinutes
        )
    }

    fun applyCrisisChoice(
        state: GameState,
        pack: DailyEventsPack,
        crisis: CrisisSceneDef,
        choice: CrisisChoiceDef,
        nowMillis: Long
    ): CrisisResolutionResult {
        val hoursInBinge = ((nowMillis - state.stageEnteredAtMillis).coerceAtLeast(0L)) / 3_600_000.0
        var next = state
            .applyEffects(choice.effects)
            .copy(
                triggeredCrisisIdsInCurrentBinge = (state.triggeredCrisisIdsInCurrentBinge + crisis.id).distinct(),
                pendingCrisisId = null
            )

        if (choice.logText.isNotBlank()) {
            next = next.appendJournal(nowMillis, choice.logText, "CRISIS")
        }

        val forceRehab = choice.forceRehabIfBingeHoursGte != null && hoursInBinge >= choice.forceRehabIfBingeHoursGte
        if (forceRehab) {
            next = next.copy(
                alcoholStage = AlcoholStage.REHAB,
                stageEnteredAtMillis = nowMillis,
                rehabCheckpointsDone = 0,
                lastRehabCheckpointMillis = nowMillis,
                bingeRecoverySteps = 0,
                activeCase = next.activeCase?.copy(pausedForRehab = true),
                reputation = (next.reputation - 15).coerceAtLeast(5),
                ivanaRelation = (next.ivanaRelation - 10).coerceAtLeast(5),
                philipRelation = (next.philipRelation - 10).coerceAtLeast(5),
                pendingAlertText = "После кризиса Харри доставили в клинику. Выписка — через ${pack.config.rehabDurationHours} ч или после ${pack.config.rehabCheckpointsRequired} этапов восстановления."
            ).appendJournal(nowMillis, "Харри отправили в принудительную клинику после затянувшегося запоя.", "REHAB")
            return CrisisResolutionResult(
                newState = next,
                outcomeMessage = "Запой закончился клиникой. Восстановление займёт время — а доверие близких придётся собирать по кускам."
            )
        }

        val newSteps = next.bingeRecoverySteps + choice.bingeRecoveryDelta
        val required = pack.config.bingeRecoveryStepsRequired
        if (newSteps >= required) {
            next = next.copy(
                alcoholStage = AlcoholStage.SOBER,
                stageEnteredAtMillis = nowMillis,
                bingeRecoverySteps = 0,
                triggeredCrisisIdsInCurrentBinge = emptyList(),
                stress = next.stress.coerceAtMost(58),
                health = next.health.coerceAtLeast(38),
                isSmoking = false,
                pendingAlertText = "Харри сумел вырваться из запоя. Обычные контакты снова открыты, но последствия ещё долго будут аукаться."
            ).appendJournal(nowMillis, "Харри вышел из запоя и вернулся в строй.", "CRISIS")
            return CrisisResolutionResult(
                newState = next,
                outcomeMessage = "Выход из запоя завершён ($newSteps/$required). Харри снова трезв, но отношения и репутация пострадали."
            )
        }

        next = next.copy(bingeRecoverySteps = newSteps)
        val outcome = if (choice.bingeRecoveryDelta > 0) {
            "Шаг к выходу из запоя ($newSteps/$required). Ещё один кризисный разговор поможет вытянуть Харри."
        } else {
            "Запой продолжается ($newSteps/$required). Чем дольше он длится, тем ближе принудительная клиника."
        }
        return CrisisResolutionResult(newState = next, outcomeMessage = outcome)
    }

    fun evaluateRehabStatus(
        state: GameState,
        pack: DailyEventsPack,
        nowMillis: Long
    ): RehabStatusInfo {
        val required = pack.config.rehabCheckpointsRequired
        val totalRehabMillis = pack.config.rehabDurationHours * 3_600_000L
        val elapsedRehabMillis = (nowMillis - state.stageEnteredAtMillis).coerceAtLeast(0L)
        val remainingDischargeMinutes = ((totalRehabMillis - elapsedRehabMillis).coerceAtLeast(0L) + 59_999L) / 60_000L

        val nextOrder = state.rehabCheckpointsDone + 1
        val nextCp = pack.rehabCheckpoints
            .sortedBy { it.order }
            .firstOrNull { it.order == nextOrder }

        if (nextCp == null || state.rehabCheckpointsDone >= required) {
            return RehabStatusInfo(
                checkpointsDone = state.rehabCheckpointsDone,
                checkpointsRequired = required,
                autoDischargeInMinutes = remainingDischargeMinutes,
                availableCheckpoint = null,
                nextCheckpointInMinutes = null
            )
        }

        val anchorMillis = if (state.lastRehabCheckpointMillis > 0L) state.lastRehabCheckpointMillis else state.stageEnteredAtMillis
        val requiredWaitMillis = nextCp.minHoursSincePrevious * 3_600_000L
        val elapsedSinceAnchor = (nowMillis - anchorMillis).coerceAtLeast(0L)

        return if (elapsedSinceAnchor >= requiredWaitMillis) {
            RehabStatusInfo(
                checkpointsDone = state.rehabCheckpointsDone,
                checkpointsRequired = required,
                autoDischargeInMinutes = remainingDischargeMinutes,
                availableCheckpoint = nextCp,
                nextCheckpointInMinutes = null
            )
        } else {
            val waitMin = ((requiredWaitMillis - elapsedSinceAnchor) + 59_999L) / 60_000L
            RehabStatusInfo(
                checkpointsDone = state.rehabCheckpointsDone,
                checkpointsRequired = required,
                autoDischargeInMinutes = remainingDischargeMinutes,
                availableCheckpoint = null,
                nextCheckpointInMinutes = waitMin.coerceAtLeast(1L)
            )
        }
    }

    fun applyRehabChoice(
        state: GameState,
        pack: DailyEventsPack,
        choice: RehabChoiceDef,
        nowMillis: Long
    ): CrisisResolutionResult {
        var next = state.applyEffects(choice.effects)
        if (choice.logText.isNotBlank()) {
            next = next.appendJournal(nowMillis, choice.logText, "REHAB")
        }

        val newDone = next.rehabCheckpointsDone + choice.rehabProgressDelta
        val required = pack.config.rehabCheckpointsRequired
        return if (newDone >= required) {
            next = next.copy(
                alcoholStage = AlcoholStage.SOBER,
                stageEnteredAtMillis = nowMillis,
                rehabCheckpointsDone = 0,
                lastRehabCheckpointMillis = 0L,
                bingeRecoverySteps = 0,
                triggeredCrisisIdsInCurrentBinge = emptyList(),
                pendingRehabCheckpointId = null,
                satiety = 75,
                energy = 80,
                health = 70,
                stress = 30,
                isSmoking = false,
                isSleeping = false,
                activeCase = next.activeCase?.copy(pausedForRehab = false),
                pendingAlertText = "Досрочная выписка из клиники. Физически Харри восстановился, но доверие в участке и дома придётся заслужить заново."
            ).appendJournal(nowMillis, "Харри досрочно выписался из клиники и вернулся на Софиес гате 5.", "REHAB")
            CrisisResolutionResult(
                newState = next,
                outcomeMessage = "Выписка оформлена ($newDone/$required). Харри снова дома — теперь пора возвращать доверие."
            )
        } else {
            next = next.copy(
                rehabCheckpointsDone = newDone,
                lastRehabCheckpointMillis = nowMillis,
                pendingRehabCheckpointId = null
            )
            CrisisResolutionResult(
                newState = next,
                outcomeMessage = "Этап восстановления пройден ($newDone/$required)."
            )
        }
    }
}
