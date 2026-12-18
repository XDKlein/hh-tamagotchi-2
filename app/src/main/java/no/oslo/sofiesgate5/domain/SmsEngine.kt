package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.PoolMessageDef
import no.oslo.sofiesgate5.data.model.SmsMessageItem

class SmsEngine(private val clock: ClockProvider) {

    fun processIncomingAndTimeouts(
        state: GameState,
        nowMillis: Long,
        poolMessages: List<PoolMessageDef>,
        casesById: Map<String, CaseDefinition>,
        forceTriggerPool: Boolean = false
    ): GameState {
        if (!state.onboardingCompleted) return state

        var next = processIgnoredTimeouts(state, nowMillis)
        next = deliverScheduledCaseMessages(next, nowMillis, casesById)
        next = evaluateEverydayPool(next, nowMillis, poolMessages, forceTriggerPool)
        return next
    }

    private fun processIgnoredTimeouts(state: GameState, nowMillis: Long): GameState {
        var next = state
        var changed = false
        val updatedThreads = state.smsThreads.map { thread ->
            val updatedMsgs = thread.messages.map { msg ->
                if (msg.isFromContact && !msg.isAnswered && !msg.isIgnored &&
                    msg.ignoreDeadlineMillis != null && nowMillis >= msg.ignoreDeadlineMillis
                ) {
                    changed = true
                    msg.ignorePenalty?.let { pen ->
                        next = next.applyEffects(pen.effects)
                        if (pen.logText.isNotBlank()) {
                            next = next.appendJournal(nowMillis, pen.logText, "SMS")
                        }
                    }
                    msg.copy(isIgnored = true, isRead = true)
                } else {
                    msg
                }
            }
            thread.copy(messages = updatedMsgs)
        }
        return if (changed) next.copy(smsThreads = updatedThreads) else state
    }

    private fun deliverScheduledCaseMessages(
        state: GameState,
        nowMillis: Long,
        casesById: Map<String, CaseDefinition>
    ): GameState {
        if (state.scheduledCaseMessages.isEmpty()) return state
        val (due, remaining) = state.scheduledCaseMessages.partition { it.deliverAtMillis <= nowMillis }
        if (due.isEmpty()) return state

        var next = state.copy(scheduledCaseMessages = remaining)
        for (item in due) {
            val caseDef = casesById[item.caseId] ?: continue
            val msgDef = caseDef.messages.firstOrNull { it.id == item.messageId } ?: continue
            next = CaseEngine.deliverSingleCaseMessage(next, caseDef, msgDef, nowMillis)
        }
        return next
    }

    private fun evaluateEverydayPool(
        state: GameState,
        nowMillis: Long,
        poolMessages: List<PoolMessageDef>,
        forceTrigger: Boolean
    ): GameState {
        if (state.alcoholStage == AlcoholStage.REHAB) return state
        if (state.isSleeping && !forceTrigger) return state

        val minGlobalGapMillis = 3 * 3_600_000L
        if (!forceTrigger && state.lastPoolSmsMillis > 0L && (nowMillis - state.lastPoolSmsMillis) < minGlobalGapMillis) {
            return state
        }

        val nowDt = clock.dateTimeAt(nowMillis)
        val dayType = nowDt.dayOfWeek.toDayType()
        val window = nowDt.toTimeWindow()
        val todayIso = nowDt.toLocalDate().toString()

        val candidates = poolMessages.filter { msg ->
            if (msg.triggers.triggerTag == "ONBOARDING") return@filter false

            // Do not stack unanswered messages in the same thread
            val existingThread = state.smsThreads.firstOrNull { it.threadId == msg.threadId }
            val hasPending = existingThread?.messages?.any {
                it.isFromContact && !it.isAnswered && !it.isIgnored && it.replies.isNotEmpty()
            } == true
            if (hasPending) return@filter false

            // Cooldown & repeatability
            val lastFired = state.firedPoolMessageIds[msg.id]
            if (lastFired != null) {
                if (!msg.repeatable) return@filter false
                val cdMillis = msg.cooldownHours * 3_600_000L
                if (!forceTrigger && (nowMillis - lastFired) < cdMillis) return@filter false
            }

            if (forceTrigger) {
                return@filter state.alcoholStage in msg.triggers.alcoholStages
            }

            // Trigger conditions
            val tr = msg.triggers
            if (state.alcoholStage !in tr.alcoholStages) return@filter false
            if (tr.allowedSchedules.isNotEmpty() && tr.allowedSchedules.none { dayType in it.days && window in it.timeWindows }) {
                return@filter false
            }
            val rel = state.relationFor(msg.senderId)
            if (tr.minRelation != null && rel < tr.minRelation) return@filter false
            if (tr.maxRelation != null && rel > tr.maxRelation) return@filter false
            if (tr.minStress != null && state.stress < tr.minStress) return@filter false
            if (tr.maxStress != null && state.stress > tr.maxStress) return@filter false
            if (tr.requiresOvertime && state.overtimeWorkedDateIso != todayIso) return@filter false
            if (tr.requiresActiveCase && state.activeCase == null) return@filter false
            true
        }

        val chosen = candidates.maxByOrNull { it.priority } ?: return state
        val deadline = chosen.ignoreTimeoutMinutes?.let { nowMillis + it * 60_000L }
        val smsItem = SmsMessageItem(
            id = "${chosen.id}_$nowMillis",
            text = chosen.text,
            isFromContact = true,
            timestampMillis = nowMillis,
            isRead = false,
            isAnswered = chosen.replies.isEmpty(),
            ignoreDeadlineMillis = deadline,
            ignorePenalty = chosen.ignorePenalty,
            replies = chosen.replies
        )
        val (contactName, silhouette) = when (chosen.senderId.lowercase()) {
            "ivana" -> "Ивана" to null
            "philip" -> "Филипп" to null
            "ellen" -> "Эллен" to "npc_female"
            else -> chosen.senderId to "npc_unknown"
        }

        return CaseEngine.appendIncomingSms(
            state = state,
            threadId = chosen.threadId,
            contactName = contactName,
            senderId = chosen.senderId,
            silhouette = silhouette,
            item = smsItem
        ).copy(
            firedPoolMessageIds = state.firedPoolMessageIds + (chosen.id to nowMillis),
            lastPoolSmsMillis = nowMillis
        ).appendJournal(nowMillis, "Входящее SMS от $contactName.", "SMS")
    }
}
