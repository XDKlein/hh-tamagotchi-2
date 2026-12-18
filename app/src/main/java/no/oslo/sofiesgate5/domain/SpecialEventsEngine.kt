package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.DailyEventsPack
import no.oslo.sofiesgate5.data.model.DialogueBeat
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.SpecialEventChoiceDef
import no.oslo.sofiesgate5.data.model.SpecialEventDef
import no.oslo.sofiesgate5.data.model.StatCheckDef
import kotlin.random.Random

data class SpecialEventOutcome(
    val newState: GameState,
    val followUpBeat: DialogueBeat?,
    val statSummary: String,
    val checkPassed: Boolean
)

class SpecialEventsEngine(
    private val clock: ClockProvider,
    private val random: Random = Random.Default
) {

    fun syncSpecialEvents(
        state: GameState,
        pack: DailyEventsPack,
        nowMillis: Long,
        forceKind: String? = null
    ): GameState {
        if (!state.onboardingCompleted) return state
        if (state.alcoholStage == AlcoholStage.REHAB) return state
        if (!state.pendingSpecialEventId.isNullOrBlank() && forceKind == null) return state

        // 1. First deliver due scheduled follow-up events (from SMS/dialogues/case choices)
        if (forceKind == null && state.scheduledEvents.isNotEmpty()) {
            val due = state.scheduledEvents.firstOrNull { it.triggerAtMillis <= nowMillis }
            if (due != null) {
                val remaining = state.scheduledEvents.filterNot { it.eventId == due.eventId && it.triggerAtMillis == due.triggerAtMillis }
                val exists = pack.specialEvents.any { it.id == due.eventId }
                return if (exists) {
                    state.copy(
                        scheduledEvents = remaining,
                        pendingSpecialEventId = due.eventId
                    )
                } else {
                    state.copy(scheduledEvents = remaining)
                }
            }
        }

        if (state.isSleeping && forceKind == null) return state

        // Autonomous trigger spacing (at least 4 hours between random special/problem/rival events)
        val minAutonomousGap = 4 * 3_600_000L
        if (forceKind == null && state.lastAutonomousEventMillis > 0L && (nowMillis - state.lastAutonomousEventMillis) < minAutonomousGap) {
            return state
        }

        val nowDt = clock.dateTimeAt(nowMillis)
        val dayType = nowDt.dayOfWeek.toDayType()
        val window = nowDt.toTimeWindow()

        val candidates = pack.specialEvents.filter { ev ->
            if (forceKind != null) {
                return@filter ev.kind.equals(forceKind, ignoreCase = true)
            }
            if (ev.manualTriggerOnly) return@filter false
            val tr = ev.triggers
            if (state.alcoholStage !in tr.alcoholStages) return@filter false
            if (tr.allowedSchedules.isNotEmpty() && tr.allowedSchedules.none { dayType in it.days && window in it.timeWindows }) {
                return@filter false
            }
            if (tr.maxIvanaRelation != null && state.ivanaRelation > tr.maxIvanaRelation) return@filter false
            if (tr.maxPhilipRelation != null && state.philipRelation > tr.maxPhilipRelation) return@filter false
            if (tr.maxReputation != null && state.reputation > tr.maxReputation) return@filter false
            if (tr.minStress != null && state.stress < tr.minStress) return@filter false
            if (tr.requiresActiveCase && state.activeCase == null) return@filter false

            val lastFired = state.firedSpecialEventIds[ev.id]
            if (lastFired != null && (nowMillis - lastFired) < ev.cooldownHours * 3_600_000L) {
                return@filter false
            }
            true
        }.sortedByDescending { it.priority }

        val chosen = if (forceKind != null) {
            candidates.firstOrNull()
        } else {
            candidates.firstOrNull { random.nextDouble() <= it.triggers.chance }
        } ?: return state

        return state.copy(
            pendingSpecialEventId = chosen.id,
            lastAutonomousEventMillis = nowMillis
        )
    }

    fun applyChoice(
        state: GameState,
        event: SpecialEventDef,
        choice: SpecialEventChoiceDef,
        nowMillis: Long
    ): SpecialEventOutcome {
        val passed = choice.check?.let { evaluateCheck(state, it) } ?: true
        val effectsToApply = if (passed) choice.effects else (choice.failEffects ?: choice.effects)
        val beat = if (passed) choice.followUpBeat else (choice.failFollowUpBeat ?: choice.followUpBeat)
        val logText = if (passed) choice.logText else choice.failLogText.ifBlank { choice.logText }

        var next = state
            .applyEffects(effectsToApply)
            .copy(
                pendingSpecialEventId = null,
                firedSpecialEventIds = state.firedSpecialEventIds + (event.id to nowMillis)
            )

        if (passed && choice.grantsCaseBonus && next.activeCase != null) {
            next = next.copy(activeCase = next.activeCase!!.copy(insomniaBonusReady = true))
        }

        val journalCategory = when (event.kind.uppercase()) {
            "RIVAL" -> "CRISIS"
            "PROBLEM" -> "CRISIS"
            else -> "EVENT"
        }
        if (logText.isNotBlank()) {
            next = next.appendJournal(nowMillis, logText, journalCategory)
        }

        return SpecialEventOutcome(
            newState = next,
            followUpBeat = beat,
            statSummary = effectsToApply.formatRussianSummary(),
            checkPassed = passed
        )
    }

    private fun evaluateCheck(state: GameState, check: StatCheckDef): Boolean {
        val rawValue = state.statValueByKey(check.stat)
        return when (check.operator.uppercase()) {
            "LTE" -> rawValue <= check.threshold
            else -> rawValue >= check.threshold
        }
    }
}
