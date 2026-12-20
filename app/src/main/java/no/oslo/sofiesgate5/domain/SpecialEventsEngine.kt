package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.isHourInRange
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CampaignMeta
import no.oslo.sofiesgate5.data.model.DailyEventsPack
import no.oslo.sofiesgate5.data.model.DialogueBeat
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.SpecialEventChoiceDef
import no.oslo.sofiesgate5.data.model.SpecialEventDef
import no.oslo.sofiesgate5.data.model.SpecialEventNodeDef
import no.oslo.sofiesgate5.data.model.StatCheckDef
import java.time.temporal.WeekFields
import kotlin.random.Random

data class SpecialEventOutcome(
    val newState: GameState,
    val nextNode: SpecialEventNodeDef? = null,
    val followUpBeat: DialogueBeat? = null,
    val statSummary: String = "",
    val checkPassed: Boolean = true,
    val checkExecuted: Boolean = false,
    val eventFinished: Boolean = true,
    val endingType: String? = null,
    val endingSummary: String = ""
)

class SpecialEventsEngine(
    private val clock: ClockProvider,
    private val random: Random = Random.Default
) {

    fun isoWeekKey(epochMillis: Long): String {
        val date = clock.dateTimeAt(epochMillis).toLocalDate()
        val week = date.get(WeekFields.ISO.weekOfWeekBasedYear())
        val weekYear = date.get(WeekFields.ISO.weekBasedYear())
        return "$weekYear-W${week.toString().padStart(2, '0')}"
    }

    private fun isDlcUnlocked(requiresDlc: String?, meta: CampaignMeta): Boolean {
        if (requiresDlc.isNullOrBlank()) return true
        return when (requiresDlc.lowercase()) {
            "dlc_justice" -> meta.dlcJusticeCompleted
            else -> true
        }
    }

    private fun visibleEvents(state: GameState, pack: DailyEventsPack, meta: CampaignMeta): List<SpecialEventDef> {
        return pack.specialEvents.filter { ev ->
            val allowedByCustomSetting = !state.settings.hideBuiltInEvents || ev.isCustom
            val unlockedByDlc = isDlcUnlocked(ev.triggers.requiresDlcCompleted, meta)
            allowedByCustomSetting && unlockedByDlc
        }
    }

    private fun canFireCategory(
        state: GameState,
        ev: SpecialEventDef,
        todayIso: String,
        nowMillis: Long
    ): Boolean {
        val cat = ev.triggers.eventCategory.uppercase().ifBlank { "GENERAL" }
        val dailyCounts = if (state.dailyEventCategoryDateIso == todayIso) state.dailyEventCategoryCounts else emptyMap()
        val countToday = dailyCounts[cat] ?: 0
        if (countToday >= ev.triggers.maxPerDayInCategory.coerceAtLeast(1)) {
            return false
        }
        val lastCatMillis = state.eventCategoryLastFiredMillis[cat]
        val catCdMillis = ev.triggers.categoryCooldownHours.coerceAtLeast(0) * 3_600_000L
        if (lastCatMillis != null && catCdMillis > 0L && (nowMillis - lastCatMillis) < catCdMillis) {
            return false
        }
        return true
    }

    private fun setPendingEvent(state: GameState, ev: SpecialEventDef, nowMillis: Long): GameState {
        val expiresAt = ev.triggers.expiresAfterMinutes?.takeIf { it > 0 }?.let { nowMillis + it * 60_000L } ?: 0L
        var next = state.copy(
            pendingSpecialEventId = ev.id,
            pendingSpecialEventExpiresAtMillis = expiresAt,
            lastAutonomousEventMillis = nowMillis
        )
        if (ev.kind.equals("RIVAL", ignoreCase = true)) {
            next = next.copy(waalerContextUntilMillis = maxOf(next.waalerContextUntilMillis, nowMillis + 24 * 3_600_000L))
        }
        return next
    }

    fun syncSpecialEvents(
        state: GameState,
        pack: DailyEventsPack,
        meta: CampaignMeta,
        nowMillis: Long,
        forceKind: String? = null
    ): GameState {
        if (!state.onboardingCompleted) return state
        if (state.alcoholStage == AlcoholStage.REHAB) return state

        val pool = visibleEvents(state, pack, meta)
        val nowDt = clock.dateTimeAt(nowMillis)
        val todayIso = nowDt.toLocalDate().toString()
        val hour = nowDt.hour

        var current = state
        // Reset daily category counters when date changes
        if (current.dailyEventCategoryDateIso != todayIso) {
            current = current.copy(
                dailyEventCategoryCounts = emptyMap(),
                dailyEventCategoryDateIso = todayIso
            )
        }

        // Expire or hide stale pending event
        if (!current.pendingSpecialEventId.isNullOrBlank()) {
            val ev = pool.firstOrNull { it.id == current.pendingSpecialEventId }
            val expired = current.pendingSpecialEventExpiresAtMillis > 0L && nowMillis >= current.pendingSpecialEventExpiresAtMillis
            val outsideStrictHours = ev != null && !isHourInRange(hour, ev.triggers.minHour, ev.triggers.maxHour) &&
                ev.triggers.eventCategory.uppercase() in setOf("IVANA_TIME", "PHILIP_TIME")
            if (ev == null || expired || outsideStrictHours) {
                current = current.copy(pendingSpecialEventId = null, pendingSpecialEventExpiresAtMillis = 0L)
            } else if (forceKind == null) {
                return current
            }
        }

        // 1. Deliver due scheduled follow-up / SMS-linked events
        if (forceKind == null && current.scheduledEvents.isNotEmpty()) {
            val due = current.scheduledEvents.firstOrNull { it.triggerAtMillis <= nowMillis }
            if (due != null) {
                val remaining = current.scheduledEvents.filterNot { it.eventId == due.eventId && it.triggerAtMillis == due.triggerAtMillis }
                val ev = pool.firstOrNull { it.id == due.eventId }
                return if (ev != null) {
                    setPendingEvent(current.copy(scheduledEvents = remaining), ev, nowMillis)
                } else {
                    current.copy(scheduledEvents = remaining)
                }
            }
        }

        if (current.isSleeping && forceKind == null) return current

        // 2. Just woke up from sleep -> boosted chance for an unlocked bad dream
        val justWokeUp = forceKind == null &&
            current.wokeUpFromSleepAtMillis > 0L &&
            (nowMillis - current.wokeUpFromSleepAtMillis) <= 30 * 60_000L

        if (justWokeUp) {
            val dreamCandidates = pool.filter { ev ->
                ev.kind.equals("DREAM", ignoreCase = true) &&
                    !ev.manualTriggerOnly &&
                    current.alcoholStage in ev.triggers.alcoholStages &&
                    (!ev.triggers.requiresActiveCase || current.activeCase != null) &&
                    canFireCategory(current, ev, todayIso, nowMillis) &&
                    (current.firedSpecialEventIds[ev.id]?.let { (nowMillis - it) >= ev.cooldownHours * 3_600_000L } ?: true)
            }.sortedByDescending { it.priority }

            val dream = dreamCandidates.firstOrNull()
            return if (dream != null && random.nextDouble() <= 0.65) {
                setPendingEvent(current.copy(wokeUpFromSleepAtMillis = 0L), dream, nowMillis)
            } else {
                current.copy(wokeUpFromSleepAtMillis = 0L)
            }
        }

        // 3. Weekly domestic problem (1 per ISO calendar week)
        val currentWeek = isoWeekKey(nowMillis)
        val weeklyDue = forceKind == null &&
            current.lastWeeklyDomesticWeekKey != currentWeek &&
            current.alcoholStage in setOf(AlcoholStage.SOBER, AlcoholStage.DRINKING) &&
            (current.lastAutonomousEventMillis == 0L || (nowMillis - current.lastAutonomousEventMillis) >= 2 * 3_600_000L)

        if (weeklyDue) {
            val window = nowDt.toTimeWindow()
            val dayType = nowDt.dayOfWeek.toDayType()
            val weeklyCandidates = pool.filter { ev ->
                ev.kind.equals("WEEKLY_DOMESTIC", ignoreCase = true) &&
                    !ev.manualTriggerOnly &&
                    current.alcoholStage in ev.triggers.alcoholStages &&
                    isHourInRange(hour, ev.triggers.minHour, ev.triggers.maxHour) &&
                    (ev.triggers.allowedSchedules.isEmpty() || ev.triggers.allowedSchedules.any { dayType in it.days && window in it.timeWindows }) &&
                    (current.firedSpecialEventIds[ev.id]?.let { (nowMillis - it) >= ev.cooldownHours * 3_600_000L } ?: true)
            }
            if (weeklyCandidates.isNotEmpty()) {
                val chosen = weeklyCandidates[random.nextInt(weeklyCandidates.size)]
                return setPendingEvent(
                    current.copy(lastWeeklyDomesticWeekKey = currentWeek),
                    chosen,
                    nowMillis
                )
            }
        }

        val minAutonomousGap = 4 * 3_600_000L
        if (forceKind == null && current.lastAutonomousEventMillis > 0L && (nowMillis - current.lastAutonomousEventMillis) < minAutonomousGap) {
            return current
        }

        val dayType = nowDt.dayOfWeek.toDayType()
        val window = nowDt.toTimeWindow()
        val isOvertimeNow = current.activeCase?.isOvertimeApprovedForCurrentStep() == true

        val candidates = pool.filter { ev ->
            if (forceKind != null) {
                return@filter ev.kind.equals(forceKind, ignoreCase = true) ||
                    ev.triggers.eventCategory.equals(forceKind, ignoreCase = true)
            }
            if (ev.manualTriggerOnly) return@filter false
            if (ev.kind.equals("WEEKLY_DOMESTIC", ignoreCase = true)) return@filter false

            val tr = ev.triggers
            if (current.alcoholStage !in tr.alcoholStages) return@filter false
            if (!isHourInRange(hour, tr.minHour, tr.maxHour)) return@filter false
            if (tr.allowedSchedules.isNotEmpty() && tr.allowedSchedules.none { dayType in it.days && window in it.timeWindows }) {
                return@filter false
            }
            if (!canFireCategory(current, ev, todayIso, nowMillis)) return@filter false
            if (tr.requiresOvertime && !isOvertimeNow && current.overtimeWorkedDateIso != todayIso) return@filter false
            if (tr.maxIvanaRelation != null && current.ivanaRelation > tr.maxIvanaRelation) return@filter false
            if (tr.maxPhilipRelation != null && current.philipRelation > tr.maxPhilipRelation) return@filter false
            if (tr.maxReputation != null && current.reputation > tr.maxReputation) return@filter false
            if (tr.minStress != null && current.stress < tr.minStress) return@filter false
            if (tr.requiresActiveCase && current.activeCase == null) return@filter false

            val lastFired = current.firedSpecialEventIds[ev.id]
            if (lastFired != null && (nowMillis - lastFired) < ev.cooldownHours * 3_600_000L) {
                return@filter false
            }
            true
        }.sortedByDescending { it.priority }

        val chosen = if (forceKind != null) {
            if (candidates.isEmpty()) null else candidates[random.nextInt(candidates.size)]
        } else {
            candidates.firstOrNull { random.nextDouble() <= it.triggers.chance }
        } ?: return current

        return setPendingEvent(current, chosen, nowMillis)
    }

    fun applyChoice(
        state: GameState,
        event: SpecialEventDef,
        choice: SpecialEventChoiceDef,
        nowMillis: Long
    ): SpecialEventOutcome {
        val checkExecuted = choice.check != null
        val passed = choice.check?.let { evaluateCheck(state, it) } ?: true

        if (event.isBranching()) {
            val stepEffects = if (passed) choice.effects else (choice.failEffects ?: choice.effects)
            var next = state.applyEffects(stepEffects)
            val stepLog = if (passed) choice.logText else choice.failLogText.ifBlank { choice.logText }
            if (stepLog.isNotBlank()) {
                next = next.appendJournal(nowMillis, stepLog, journalCategoryFor(event.kind))
            }

            val targetId = if (passed) choice.nextNodeId else (choice.failNodeId ?: choice.nextNodeId)
            val targetNode = targetId?.let { tid -> event.nodes.firstOrNull { it.id == tid } }

            if (targetNode == null) {
                next = finalizeEventState(next, event, nowMillis, grantsCaseBonus = passed && choice.grantsCaseBonus, relapse = false, logText = "")
                return SpecialEventOutcome(
                    newState = next,
                    followUpBeat = if (passed) choice.followUpBeat else (choice.failFollowUpBeat ?: choice.followUpBeat),
                    statSummary = stepEffects.formatRussianSummary(),
                    checkPassed = passed,
                    checkExecuted = checkExecuted,
                    eventFinished = true
                )
            }

            if (targetNode.isEnding()) {
                next = next.applyEffects(targetNode.endingEffects)
                val combinedSummary = combineSummaries(
                    stepEffects.formatRussianSummary(),
                    targetNode.endingEffects.formatRussianSummary()
                )
                next = finalizeEventState(
                    state = next,
                    event = event,
                    nowMillis = nowMillis,
                    grantsCaseBonus = targetNode.grantsCaseBonus || (passed && choice.grantsCaseBonus),
                    relapse = targetNode.triggersDrinkingRelapse,
                    logText = targetNode.logText
                )
                return SpecialEventOutcome(
                    newState = next,
                    nextNode = targetNode,
                    statSummary = combinedSummary,
                    checkPassed = passed,
                    checkExecuted = checkExecuted,
                    eventFinished = true,
                    endingType = targetNode.endingType ?: "PARTIAL",
                    endingSummary = targetNode.endingSummary
                )
            }

            return SpecialEventOutcome(
                newState = next,
                nextNode = targetNode,
                statSummary = stepEffects.formatRussianSummary(),
                checkPassed = passed,
                checkExecuted = checkExecuted,
                eventFinished = false
            )
        }

        val effectsToApply = if (passed) choice.effects else (choice.failEffects ?: choice.effects)
        val beat = if (passed) choice.followUpBeat else (choice.failFollowUpBeat ?: choice.followUpBeat)
        val logText = if (passed) choice.logText else choice.failLogText.ifBlank { choice.logText }

        var next = state.applyEffects(effectsToApply)
        next = finalizeEventState(
            state = next,
            event = event,
            nowMillis = nowMillis,
            grantsCaseBonus = passed && choice.grantsCaseBonus,
            relapse = false,
            logText = logText
        )

        return SpecialEventOutcome(
            newState = next,
            followUpBeat = beat,
            statSummary = effectsToApply.formatRussianSummary(),
            checkPassed = passed,
            checkExecuted = checkExecuted,
            eventFinished = true
        )
    }

    private fun finalizeEventState(
        state: GameState,
        event: SpecialEventDef,
        nowMillis: Long,
        grantsCaseBonus: Boolean,
        relapse: Boolean,
        logText: String
    ): GameState {
        val todayIso = clock.dateTimeAt(nowMillis).toLocalDate().toString()
        val cat = event.triggers.eventCategory.uppercase().ifBlank { "GENERAL" }
        val baseCounts = if (state.dailyEventCategoryDateIso == todayIso) state.dailyEventCategoryCounts else emptyMap()
        val updatedCounts = baseCounts + (cat to ((baseCounts[cat] ?: 0) + 1))

        var next = state.copy(
            pendingSpecialEventId = null,
            pendingSpecialEventExpiresAtMillis = 0L,
            firedSpecialEventIds = state.firedSpecialEventIds + (event.id to nowMillis),
            dailyEventCategoryCounts = updatedCounts,
            dailyEventCategoryDateIso = todayIso,
            eventCategoryLastFiredMillis = state.eventCategoryLastFiredMillis + (cat to nowMillis)
        )
        if (event.kind.equals("WEEKLY_DOMESTIC", ignoreCase = true)) {
            next = next.copy(lastWeeklyDomesticWeekKey = isoWeekKey(nowMillis))
        }
        if (event.kind.equals("RIVAL", ignoreCase = true)) {
            next = next.copy(waalerContextUntilMillis = maxOf(next.waalerContextUntilMillis, nowMillis + 24 * 3_600_000L))
        }
        if (grantsCaseBonus && next.activeCase != null) {
            next = next.copy(activeCase = next.activeCase!!.copy(insomniaBonusReady = true))
        }
        if (relapse && next.alcoholStage == AlcoholStage.SOBER) {
            next = next.copy(
                alcoholStage = AlcoholStage.DRINKING,
                stageEnteredAtMillis = nowMillis,
                pendingAlertText = "После тяжёлого провала Харри не выдержал и сорвался на выпивку."
            ).appendJournal(nowMillis, "Нервы не выдержали — Харри налил первый стакан.", "CRISIS")
        }
        if (logText.isNotBlank()) {
            next = next.appendJournal(nowMillis, logText, journalCategoryFor(event.kind))
        }
        return next
    }

    private fun journalCategoryFor(kind: String): String = when (kind.uppercase()) {
        "RIVAL", "PROBLEM" -> "CRISIS"
        "DREAM", "WEEKLY_DOMESTIC" -> "DAILY"
        else -> "EVENT"
    }

    private fun combineSummaries(a: String, b: String): String =
        listOf(a, b).filter { it.isNotBlank() }.joinToString(" • ")

    private fun evaluateCheck(state: GameState, check: StatCheckDef): Boolean {
        val rawValue = state.statValueByKey(check.stat)
        return when (check.operator.uppercase()) {
            "LTE" -> rawValue <= check.threshold
            else -> rawValue >= check.threshold
        }
    }
}
