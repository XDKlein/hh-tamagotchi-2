package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.isHourInRange
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.OutgoingSmsTemplateDef
import no.oslo.sofiesgate5.data.model.PoolMessageDef
import no.oslo.sofiesgate5.data.model.ScheduledDelayedReply
import no.oslo.sofiesgate5.data.model.ScheduledEventItem
import no.oslo.sofiesgate5.data.model.SmsCategory
import no.oslo.sofiesgate5.data.model.SmsMessageItem
import no.oslo.sofiesgate5.data.model.SmsThreadState
import no.oslo.sofiesgate5.data.model.StatEffects
import kotlin.random.Random

data class OutgoingSmsSendResult(
    val newState: GameState,
    val immediateReplySent: Boolean,
    val delayedReplyScheduled: Boolean,
    val sarcasmTriggered: Boolean
)

class SmsEngine(
    private val clock: ClockProvider,
    private val random: Random = Random.Default
) {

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
        next = deliverScheduledDelayedReplies(next, nowMillis)
        next = deliverScheduledCaseMessages(next, nowMillis, casesById)
        next = evaluateEverydayPool(next, nowMillis, poolMessages, forceTriggerPool)
        return next
    }

    fun getAvailableOutgoingTemplates(
        state: GameState,
        threadId: String,
        allTemplates: List<OutgoingSmsTemplateDef>,
        nowMillis: Long
    ): List<OutgoingSmsTemplateDef> {
        val activeCaseId = state.activeCase?.caseId
        val hasWaalerWorkContext = state.waalerContextUntilMillis > nowMillis ||
            state.pendingSpecialEventId?.contains("waaler", ignoreCase = true) == true

        return allTemplates.filter { tpl ->
            if (!tpl.targetThreadId.equals(threadId, ignoreCase = true)) return@filter false
            if (tpl.oneTimeOnly && tpl.id in state.usedOneShotOutgoingSmsIds) return@filter false
            if (tpl.requiresActiveCase && activeCaseId == null) return@filter false
            if (!tpl.requiresCaseId.isNullOrBlank() && tpl.requiresCaseId != activeCaseId) return@filter false
            if (tpl.requiresAlcoholStages.isNotEmpty() && state.alcoholStage !in tpl.requiresAlcoholStages) return@filter false
            if (tpl.minStress != null && state.stress < tpl.minStress) return@filter false
            if (tpl.maxStress != null && state.stress > tpl.maxStress) return@filter false
            if (tpl.requiresWorkProblemContext && !hasWaalerWorkContext) return@filter false
            true
        }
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
    ): OutgoingSmsSendResult {
        val (contactName, senderId, silhouette) = contactMetaForThread(template.targetThreadId)
        val nowDt = clock.dateTimeAt(nowMillis)
        val todayIso = nowDt.toLocalDate().toString()
        val window = nowDt.toTimeWindow()

        var next = ensureThreadExists(state, template.targetThreadId, contactName, senderId, silhouette)

        // Reset daily sweet counters on new day
        val sweetCounts = if (next.dailySweetSmsDateIso == todayIso) next.dailySweetSmsCounts else emptyMap()
        val prevSweetCount = sweetCounts[template.targetThreadId] ?: 0
        val isSweet = template.kind.equals("SWEET", ignoreCase = true)
        val isSpammingSweet = isSweet && prevSweetCount >= 1 && !template.sarcasticSpamReplyText.isNullOrBlank()

        val outgoing = SmsMessageItem(
            id = "out_${template.id}_$nowMillis",
            text = template.outgoingText,
            isFromContact = false,
            timestampMillis = nowMillis,
            isRead = true,
            isAnswered = true
        )

        val noReplyChance = if (window == TimeWindow.WORK) template.workNoReplyChance else template.otherNoReplyChance
        val willNotReplyNow = !isSpammingSweet &&
            template.triggersEventId.isNullOrBlank() &&
            noReplyChance > 0.0 &&
            random.nextDouble() < noReplyChance

        val addedMessages = mutableListOf(outgoing)
        var delayedScheduled = false
        var immediateReplySent = false
        var appliedEffects = template.effects

        when {
            isSpammingSweet -> {
                immediateReplySent = true
                addedMessages.add(
                    SmsMessageItem(
                        id = "out_sarc_${template.id}_$nowMillis",
                        text = template.sarcasticSpamReplyText!!,
                        isFromContact = true,
                        timestampMillis = nowMillis + 1500L,
                        isRead = true,
                        isAnswered = true
                    )
                )
                // Stop relation farming on spam; 3rd+ time slightly annoys contact
                appliedEffects = if (prevSweetCount >= 2) {
                    when (template.targetThreadId.lowercase()) {
                        "ivana" -> StatEffects(ivana = -2, stress = 2)
                        "philip" -> StatEffects(philip = -2)
                        "ellen" -> StatEffects(ellen = -1)
                        else -> StatEffects()
                    }
                } else {
                    StatEffects()
                }
            }
            willNotReplyNow -> {
                if (!template.delayedReplyText.isNullOrBlank()) {
                    val minM = template.delayedReplyMinMinutes.coerceAtLeast(15)
                    val maxM = template.delayedReplyMaxMinutes.coerceAtLeast(minM + 5)
                    val delayMin = random.nextInt(minM, maxM + 1)
                    val delayed = ScheduledDelayedReply(
                        id = "del_${template.id}_$nowMillis",
                        threadId = template.targetThreadId,
                        contactName = contactName,
                        senderId = senderId,
                        silhouette = silhouette,
                        text = template.delayedReplyText,
                        deliverAtMillis = nowMillis + delayMin * 60_000L
                    )
                    next = next.copy(scheduledDelayedReplies = next.scheduledDelayedReplies + delayed)
                    delayedScheduled = true
                }
                // Half-effect until they reply
                appliedEffects = StatEffects(stress = 1)
            }
            else -> {
                val chosenReply = pickTimeAwareReply(template, window)
                if (chosenReply.isNotBlank()) {
                    immediateReplySent = true
                    addedMessages.add(
                        SmsMessageItem(
                            id = "out_rep_${template.id}_$nowMillis",
                            text = chosenReply,
                            isFromContact = true,
                            timestampMillis = nowMillis + 1500L,
                            isRead = true,
                            isAnswered = true
                        )
                    )
                }
            }
        }

        val updatedThreads = next.smsThreads.map { thread ->
            if (thread.threadId != template.targetThreadId) thread
            else thread.copy(messages = thread.messages + addedMessages)
        }

        val updatedUsedOneShots = if (template.oneTimeOnly) {
            (next.usedOneShotOutgoingSmsIds + template.id).distinct()
        } else {
            next.usedOneShotOutgoingSmsIds
        }

        val updatedSweetCounts = if (isSweet) {
            sweetCounts + (template.targetThreadId to (prevSweetCount + 1))
        } else {
            sweetCounts
        }

        next = next.copy(
            smsThreads = updatedThreads,
            outgoingSmsCooldowns = next.outgoingSmsCooldowns + (template.targetThreadId to nowMillis),
            usedOneShotOutgoingSmsIds = updatedUsedOneShots,
            dailySweetSmsCounts = updatedSweetCounts,
            dailySweetSmsDateIso = todayIso
        ).applyEffects(appliedEffects)

        if (!template.triggersEventId.isNullOrBlank()) {
            val triggerAt = nowMillis + template.eventDelayMinutes.coerceAtLeast(0) * 60_000L
            if (next.scheduledEvents.none { it.eventId == template.triggersEventId }) {
                next = next.copy(
                    scheduledEvents = next.scheduledEvents + ScheduledEventItem(template.triggersEventId, triggerAt)
                )
            }
        }

        val journalLine = when {
            isSpammingSweet -> "Харри снова написал $contactName то же самое — в ответ пришёл сухой сарказм."
            willNotReplyNow -> "Харри написал $contactName, но телефон молчит."
            template.logText.isNotBlank() -> template.logText
            else -> ""
        }
        if (journalLine.isNotBlank()) {
            next = next.appendJournal(nowMillis, journalLine, "SMS")
        }

        return OutgoingSmsSendResult(
            newState = next,
            immediateReplySent = immediateReplySent,
            delayedReplyScheduled = delayedScheduled,
            sarcasmTriggered = isSpammingSweet
        )
    }

    private fun pickTimeAwareReply(tpl: OutgoingSmsTemplateDef, window: TimeWindow): String {
        val byWindow = when (window) {
            TimeWindow.MORNING -> tpl.morningReplyText
            TimeWindow.WORK -> tpl.workReplyText
            TimeWindow.EVENING -> tpl.eveningReplyText
            TimeWindow.NIGHT -> tpl.nightReplyText
        }
        return byWindow?.takeIf { it.isNotBlank() } ?: tpl.replyText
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

    private fun deliverScheduledDelayedReplies(state: GameState, nowMillis: Long): GameState {
        if (state.scheduledDelayedReplies.isEmpty()) return state
        val (due, remaining) = state.scheduledDelayedReplies.partition { it.deliverAtMillis <= nowMillis }
        if (due.isEmpty()) return state

        var next = state.copy(scheduledDelayedReplies = remaining)
        for (item in due) {
            val msg = SmsMessageItem(
                id = item.id,
                text = item.text,
                isFromContact = true,
                timestampMillis = item.deliverAtMillis,
                isRead = false,
                isAnswered = true
            )
            next = CaseEngine.appendIncomingSms(
                state = next,
                threadId = item.threadId,
                contactName = item.contactName,
                senderId = item.senderId,
                silhouette = item.silhouette,
                item = msg
            ).appendJournal(item.deliverAtMillis, "${item.contactName} ответил(а) с опозданием.", "SMS")
        }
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
        val hour = nowDt.hour
        val todayIso = nowDt.toLocalDate().toString()

        val filteredPool = if (state.settings.hideBuiltInSms) {
            poolMessages.filter { it.isCustom }
        } else {
            poolMessages
        }

        val candidates = filteredPool.filter { msg ->
            if (msg.triggers.triggerTag == "ONBOARDING") return@filter false

            val catAlreadySentToday = state.dailySmsCategoryDates[msg.category.name] == todayIso
            if (!forceTrigger && catAlreadySentToday) return@filter false

            if (msg.category == SmsCategory.INVITATION && state.pendingInvitations.isNotEmpty() && !forceTrigger) {
                return@filter false
            }

            val existingThread = state.smsThreads.firstOrNull { it.threadId == msg.threadId }
            val hasPending = existingThread?.messages?.any {
                it.isFromContact && !it.isAnswered && !it.isIgnored && it.replies.isNotEmpty()
            } == true
            if (hasPending) return@filter false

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
            if (!isHourInRange(hour, tr.minHour, tr.maxHour)) return@filter false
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

        var updated = CaseEngine.appendIncomingSms(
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
        ).appendJournal(nowMillis, "Входящее SMS от $contactName.", "SMS")

        if (chosen.senderId.equals("waaler", ignoreCase = true)) {
            updated = updated.copy(waalerContextUntilMillis = maxOf(updated.waalerContextUntilMillis, nowMillis + 24 * 3_600_000L))
        }
        return updated
    }

    companion object {
        const val OUTGOING_COOLDOWN_MILLIS = 2 * 3_600_000L

        fun contactMetaForThread(threadOrSenderId: String): Triple<String, String, String?> =
            when (threadOrSenderId.lowercase()) {
                "ivana" -> Triple("Ивана", "ivana", null)
                "philip" -> Triple("Филипп", "philip", null)
                "ellen" -> Triple("Эллен", "ellen", "npc_female")
                "waaler" -> Triple("Том Воллер", "waaler", null)
                "anders" -> Triple("Андерс", "anders", null)
                else -> Triple(threadOrSenderId, threadOrSenderId, "npc_unknown")
            }
    }
}
