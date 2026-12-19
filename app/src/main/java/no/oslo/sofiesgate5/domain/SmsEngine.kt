package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.OutgoingSmsTemplateDef
import no.oslo.sofiesgate5.data.model.PendingInvitation
import no.oslo.sofiesgate5.data.model.PoolMessageDef
import no.oslo.sofiesgate5.data.model.ScheduledEventItem
import no.oslo.sofiesgate5.data.model.SmsCategory
import no.oslo.sofiesgate5.data.model.SmsMessageItem
import no.oslo.sofiesgate5.data.model.SmsThreadState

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
        next = processExpiredInvitations(next, nowMillis)
        next = deliverScheduledCaseMessages(next, nowMillis, casesById)
        next = evaluateEverydayPool(next, nowMillis, poolMessages, forceTriggerPool)
        return next
    }

    fun fulfillMatchingInvitations(
        state: GameState,
        actionId: String,
        nowMillis: Long
    ): GameState {
        if (state.pendingInvitations.isEmpty()) return state
        val (matched, remaining) = state.pendingInvitations.partition { actionId in it.requiredActionIds }
        if (matched.isEmpty()) return state

        var next = state.copy(pendingInvitations = remaining)
        for (inv in matched) {
            next = next.applyEffects(inv.fulfillBonus)
                .appendJournal(nowMillis, "Харри сдержал обещание: ${inv.title}.", "SMS")
        }
        return next
    }

    fun sendOutgoingTemplate(
        state: GameState,
        template: OutgoingSmsTemplateDef,
        nowMillis: Long
    ): GameState {
        val (contactName, senderId, silhouette) = contactMetaForThread(template.targetThreadId)
        var next = ensureThreadExists(state, template.targetThreadId, contactName, senderId, silhouette)

        val outgoing = SmsMessageItem(
            id = "out_${template.id}_$nowMillis",
            text = template.outgoingText,
            isFromContact = false,
            timestampMillis = nowMillis,
            isRead = true,
            isAnswered = true
        )
        val reply = SmsMessageItem(
            id = "out_rep_${template.id}_$nowMillis",
            text = template.replyText,
            isFromContact = true,
            timestampMillis = nowMillis + 1500L,
            isRead = true,
            isAnswered = true
        )

        val updatedThreads = next.smsThreads.map { thread ->
            if (thread.threadId != template.targetThreadId) thread
            else thread.copy(messages = thread.messages + outgoing + reply)
        }

        next = next.copy(
            smsThreads = updatedThreads,
            outgoingSmsCooldowns = next.outgoingSmsCooldowns + (template.targetThreadId to nowMillis)
        ).applyEffects(template.effects)

        if (!template.triggersEventId.isNullOrBlank()) {
            val triggerAt = nowMillis + template.eventDelayMinutes.coerceAtLeast(0) * 60_000L
            if (next.scheduledEvents.none { it.eventId == template.triggersEventId }) {
                next = next.copy(
                    scheduledEvents = next.scheduledEvents + ScheduledEventItem(template.triggersEventId, triggerAt)
                )
            }
        }

        if (template.logText.isNotBlank()) {
            next = next.appendJournal(nowMillis, template.logText, "SMS")
        }
        return next
    }

    fun ensureThreadExists(
        state: GameState,
        threadId: String,
        contactName: String,
        senderId: String,
        silhouette: String?
    ): GameState {
        if (state.smsThreads.any { it.threadId == threadId }) return state
        val newThread = SmsThreadState(
            threadId = threadId,
            contactName = contactName,
            senderId = senderId,
            silhouette = silhouette,
            messages = emptyList()
        )
        return state.copy(smsThreads = state.smsThreads + newThread)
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

    private fun processExpiredInvitations(state: GameState, nowMillis: Long): GameState {
        if (state.pendingInvitations.isEmpty()) return state
        val (expired, active) = state.pendingInvitations.partition { nowMillis >= it.deadlineMillis }
        if (expired.isEmpty()) return state

        var next = state.copy(pendingInvitations = active)
        for (inv in expired) {
            next = next.applyEffects(inv.noShowEffects)
            val logText = inv.noShowLogText.ifBlank { "Харри не пришёл по приглашению: ${inv.title}." }
            next = next.appendJournal(nowMillis, logText, "CONFLICT")
            if (inv.noShowSmsText.isNotBlank()) {
                val (name, sender, sil) = contactMetaForThread(inv.threadId)
                val followMsg = SmsMessageItem(
                    id = "noshow_${inv.id}_$nowMillis",
                    text = inv.noShowSmsText,
                    isFromContact = true,
                    timestampMillis = nowMillis,
                    isRead = false,
                    isAnswered = true
                )
                next = CaseEngine.appendIncomingSms(
                    state = next,
                    threadId = inv.threadId,
                    contactName = name,
                    senderId = sender,
                    silhouette = sil,
                    item = followMsg
                )
            }
        }
        return next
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

        val minGlobalGapMillis = 2 * 3_600_000L
        if (!forceTrigger && state.lastPoolSmsMillis > 0L && (nowMillis - state.lastPoolSmsMillis) < minGlobalGapMillis) {
            return state
        }

        val nowDt = clock.dateTimeAt(nowMillis)
        val dayType = nowDt.dayOfWeek.toDayType()
        val window = nowDt.toTimeWindow()
        val todayIso = nowDt.toLocalDate().toString()

        val filteredPool = if (state.settings.hideBuiltInSms) {
            poolMessages.filter { it.isCustom }
        } else {
            poolMessages
        }

        val candidates = filteredPool.filter { msg ->
            if (msg.triggers.triggerTag == "ONBOARDING") return@filter false

            // Enforce strictly max 1 SMS per calendar day per category (including INVITATION max 1/day)
            val catAlreadySentToday = state.dailySmsCategoryDates[msg.category.name] == todayIso
            if (!forceTrigger && catAlreadySentToday) return@filter false

            // Extra guard: if an invitation is already pending today, don't send another invitation
            if (msg.category == SmsCategory.INVITATION && state.pendingInvitations.isNotEmpty() && !forceTrigger) {
                return@filter false
            }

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

            val tr = msg.triggers
            if (state.alcoholStage !in tr.alcoholStages) return@filter false
            if (tr.allowedSchedules.isNotEmpty() && tr.allowedSchedules.none { dayType in it.days && window in it.timeWindows }) {
                return@filter false
            }
            if (msg.senderId.lowercase() != "waaler") {
                val rel = state.relationFor(msg.senderId)
                if (tr.minRelation != null && rel < tr.minRelation) return@filter false
                if (tr.maxRelation != null && rel > tr.maxRelation) return@filter false
            }
            if (tr.minStress != null && state.stress < tr.minStress) return@filter false
            if (tr.maxStress != null && state.stress > tr.maxStress) return@filter false
            if (tr.requiresOvertime && state.overtimeWorkedDateIso != todayIso) return@filter false
            if (tr.requiresActiveCase && state.activeCase == null) return@filter false
            true
        }

        val chosen = candidates.maxByOrNull { it.priority } ?: return state
        val effectiveTimeout = chosen.ignoreTimeoutMinutes ?: 75
        val deadline = nowMillis + effectiveTimeout * 60_000L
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
        val (contactName, senderId, silhouette) = contactMetaForThread(chosen.senderId)

        return CaseEngine.appendIncomingSms(
            state = state,
            threadId = chosen.threadId,
            contactName = contactName,
            senderId = senderId,
            silhouette = silhouette,
            item = smsItem
        ).copy(
            firedPoolMessageIds = state.firedPoolMessageIds + (chosen.id to nowMillis),
            dailySmsCategoryDates = state.dailySmsCategoryDates + (chosen.category.name to todayIso),
            lastPoolSmsMillis = nowMillis
        ).appendJournal(nowMillis, "Входящее SMS (${chosen.category.name}) от $contactName.", "SMS")
    }

    companion object {
        const val OUTGOING_COOLDOWN_MILLIS = 3 * 3_600_000L

        fun contactMetaForThread(threadOrSenderId: String): Triple<String, String, String?> =
            when (threadOrSenderId.lowercase()) {
                "ivana" -> Triple("Ивана", "ivana", null)
                "philip" -> Triple("Филипп", "philip", null)
                "ellen" -> Triple("Эллен", "ellen", "npc_female")
                "waaler" -> Triple("Том Воллер", "waaler", null)
                else -> Triple(threadOrSenderId, threadOrSenderId, "npc_unknown")
            }
    }
}
