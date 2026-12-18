package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.DayType
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.toDayType
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.ActiveCaseState
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.CaseMessageDef
import no.oslo.sofiesgate5.data.model.CaseNodeDef
import no.oslo.sofiesgate5.data.model.ClosedCaseRecord
import no.oslo.sofiesgate5.data.model.DiscoveredClue
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.ScheduledCaseMessage
import no.oslo.sofiesgate5.data.model.ScheduledEventItem
import no.oslo.sofiesgate5.data.model.SmsMessageItem
import no.oslo.sofiesgate5.data.model.SmsThreadState
import no.oslo.sofiesgate5.data.model.StatCheckDef
import kotlin.random.Random

data class CaseTransitionResult(
    val newState: GameState,
    val nextNode: CaseNodeDef?,
    val outcomeBanner: String? = null,
    val caseJustClosed: Boolean = false,
    val waitMinutes: Int = 0,
    val timerFrozen: Boolean = false,
    val nextStageTitle: String = "",
    val waitingReason: String = "",
    val appliedEffectsSummary: String = ""
)

class CaseEngine(
    private val clock: ClockProvider,
    private val random: Random = Random.Default
) {

    fun startCase(state: GameState, caseDef: CaseDefinition): GameState {
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val initialClues = caseDef.initialClueIds.mapNotNull { clueId ->
            caseDef.clueCatalog.firstOrNull { it.id == clueId }?.let {
                DiscoveredClue(it.id, it.title, it.description, it.category)
            }
        }
        val active = ActiveCaseState(
            caseId = caseDef.id,
            currentNodeId = caseDef.entryNodeId,
            discoveredClues = initialClues,
            visitedNodeIds = listOf(caseDef.entryNodeId),
            nextStepAvailableAtMillis = 0L,
            remainingWorkMillis = 0L,
            waitingReason = "",
            pendingNodeEntry = false,
            overtimePromptPending = false,
            timerFrozen = false,
            notifiedReadyNodeId = null
        )
        val withCase = state.copy(activeCase = active)
            .appendJournal(nowMillis, "Открыто дело: «${caseDef.title}».", "CASE")
        return scheduleOrDeliverCaseMessages(withCase, caseDef, caseDef.entryNodeId, nowMillis)
    }

    fun remainingWaitMinutes(active: ActiveCaseState, nowMillis: Long): Long {
        if (!active.pendingNodeEntry) return 0L
        val millis = when {
            active.remainingWorkMillis > 0L -> active.remainingWorkMillis
            active.nextStepAvailableAtMillis > nowMillis -> active.nextStepAvailableAtMillis - nowMillis
            else -> 0L
        }
        if (millis <= 0L) return 0L
        return (millis + 59_999L) / 60_000L
    }

    fun hasRequiredClues(active: ActiveCaseState, choice: CaseChoiceDef): Boolean {
        if (choice.requiredClueIds.isEmpty()) return true
        val discovered = active.discoveredClues.map { it.id }.toSet()
        return choice.requiredClueIds.all { it in discovered }
    }

    fun hasBonusClues(active: ActiveCaseState, choice: CaseChoiceDef): Boolean {
        if (choice.bonusClueIds.isEmpty()) return false
        val discovered = active.discoveredClues.map { it.id }.toSet()
        return choice.bonusClueIds.any { it in discovered }
    }

    fun enterPendingNodeIfReady(
        state: GameState,
        caseDef: CaseDefinition
    ): CaseTransitionResult {
        val active = state.activeCase ?: return CaseTransitionResult(state, null)
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val remMin = remainingWaitMinutes(active, nowMillis)
        val targetNode = caseDef.nodes.firstOrNull { it.id == active.currentNodeId }
            ?: return CaseTransitionResult(state, null)

        if (active.pendingNodeEntry && remMin > 0L) {
            return CaseTransitionResult(
                newState = state,
                nextNode = null,
                waitMinutes = remMin.toInt(),
                timerFrozen = active.timerFrozen,
                nextStageTitle = targetNode.stageTitle,
                waitingReason = active.waitingReason
            )
        }

        if (!active.pendingNodeEntry) {
            return CaseTransitionResult(state, targetNode)
        }

        return enterNodeInternal(
            state = state,
            caseDef = caseDef,
            targetNode = targetNode,
            nowMillis = nowMillis,
            outcomeBanner = null,
            effectsSummary = ""
        )
    }

    fun applyChoice(
        state: GameState,
        caseDef: CaseDefinition,
        choice: CaseChoiceDef
    ): CaseTransitionResult {
        val active = state.activeCase ?: return CaseTransitionResult(state, null)
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val nowDt = clock.dateTimeAt(nowMillis)
        val todayIso = nowDt.toLocalDate().toString()
        val window = nowDt.toTimeWindow()
        val dayType = nowDt.dayOfWeek.toDayType()

        // Guard required clues
        if (!hasRequiredClues(active, choice)) {
            return CaseTransitionResult(
                newState = state,
                nextNode = caseDef.nodes.firstOrNull { it.id == active.currentNodeId },
                outcomeBanner = "Для этого действия не хватает ключевой улики — проверь SMS и папку дела."
            )
        }

        // Prevent click-through if already waiting for the next step
        val existingWait = remainingWaitMinutes(active, nowMillis)
        if (active.pendingNodeEntry && existingWait > 0L) {
            val targetStage = caseDef.nodes.firstOrNull { it.id == active.currentNodeId }?.stageTitle.orEmpty()
            return CaseTransitionResult(
                newState = state,
                nextNode = null,
                waitMinutes = existingWait.toInt(),
                timerFrozen = active.timerFrozen,
                nextStageTitle = targetStage,
                waitingReason = active.waitingReason
            )
        }

        var updated = state.applyEffects(choice.effects)
        if (window == TimeWindow.EVENING) {
            updated = updated.copy(
                energy = (updated.energy - 4).coerceIn(0, 100),
                stress = (updated.stress + 3).coerceIn(0, 100),
                overtimeWorkedDateIso = todayIso
            )
        }

        // Schedule follow-up micro-event if attached to choice
        if (!choice.triggersEventId.isNullOrBlank()) {
            val triggerAt = nowMillis + choice.eventDelayMinutes.coerceAtLeast(0) * 60_000L
            val exists = updated.scheduledEvents.any { it.eventId == choice.triggersEventId }
            if (!exists) {
                updated = updated.copy(
                    scheduledEvents = updated.scheduledEvents + ScheduledEventItem(choice.triggersEventId, triggerAt)
                )
            }
        }

        val clueBonusActive = hasBonusClues(active, choice)
        var outcomeBanner: String? = null
        val targetNodeId = if (choice.check == null) {
            if (clueBonusActive) {
                outcomeBanner = "Сработала собранная улика — ход расследования уверенный."
            }
            choice.nextNodeId
        } else {
            val checkPassed = evaluateCheck(updated, choice.check, active.insomniaBonusReady, clueBonusActive)
            if (checkPassed) {
                if (clueBonusActive) {
                    outcomeBanner = "Собранная улика дала решающее преимущество (+25 к проверке)."
                }
                choice.nextNodeId
            } else {
                val insightHit = choice.check.allowInsightProc &&
                    !choice.insightProcNodeId.isNullOrBlank() &&
                    rollInsightProc(updated, caseDef, active)
                if (insightHit) {
                    outcomeBanner = "ПРОК ОЗАРЕНИЯ: сквозь туман Харри мгновенно сложил пазл."
                    choice.insightProcNodeId!!
                } else {
                    outcomeBanner = "Проверка не пройдена — расследование уходит на ложный след."
                    choice.failNodeId ?: choice.nextNodeId
                }
            }
        }

        val targetNode = caseDef.nodes.firstOrNull { it.id == targetNodeId }
            ?: return CaseTransitionResult(updated, null)

        if (choice.logText.isNotBlank()) {
            updated = updated.appendJournal(nowMillis, choice.logText, "CASE")
        }

        val effectsSummary = choice.effects.formatRussianSummary()
        val waitMinutes = resolveWaitMinutes(choice, targetNode)

        if (waitMinutes <= 0) {
            return enterNodeInternal(
                state = updated,
                caseDef = caseDef,
                targetNode = targetNode,
                nowMillis = nowMillis,
                outcomeBanner = outcomeBanner,
                effectsSummary = effectsSummary
            )
        }

        val reason = buildWaitingReason(targetNode)
        val waitMillis = waitMinutes * 60_000L
        val onDutyNow = dayType == DayType.WEEKDAY && window == TimeWindow.WORK && updated.workLeaveDateIso != todayIso
        val approvedOvertimeToday = active.overtimeApprovedDateIso == todayIso
        val declinedOvertimeToday = active.overtimeDeclinedDateIso == todayIso
        val frozenNow = !onDutyNow && !(approvedOvertimeToday && window != TimeWindow.NIGHT)
        val offerOvertime = frozenNow && !approvedOvertimeToday && !declinedOvertimeToday &&
            ((dayType == DayType.WEEKDAY && window == TimeWindow.EVENING) ||
                (dayType == DayType.WEEKEND && window != TimeWindow.NIGHT))

        val pendingActive = active.copy(
            currentNodeId = targetNode.id,
            insomniaBonusReady = false,
            remainingWorkMillis = waitMillis,
            nextStepAvailableAtMillis = nowMillis + waitMillis,
            waitingReason = reason,
            pendingNodeEntry = true,
            timerFrozen = frozenNow,
            overtimePromptPending = offerOvertime,
            notifiedReadyNodeId = null
        )
        updated = updated.copy(activeCase = pendingActive)

        return CaseTransitionResult(
            newState = updated,
            nextNode = null,
            outcomeBanner = outcomeBanner,
            caseJustClosed = false,
            waitMinutes = waitMinutes,
            timerFrozen = frozenNow,
            nextStageTitle = targetNode.stageTitle,
            waitingReason = reason,
            appliedEffectsSummary = effectsSummary
        )
    }

    private fun resolveWaitMinutes(choice: CaseChoiceDef, targetNode: CaseNodeDef): Int {
        if (targetNode.isInsightEnding) return 0
        val explicit = choice.waitMinutes
        if (explicit != null) return explicit.coerceAtLeast(0)
        return when {
            targetNode.isErrorBranch -> DEFAULT_ERROR_WAIT_MINUTES
            targetNode.isCaseSolved -> DEFAULT_FINALE_WAIT_MINUTES
            else -> DEFAULT_STEP_WAIT_MINUTES
        }
    }

    private fun buildWaitingReason(targetNode: CaseNodeDef): String = when {
        targetNode.isErrorBranch ->
            "Проверка версии зашла в тупик — нужно рабочее время, чтобы перепроверить алиби и собрать новые данные."
        targetNode.isCaseSolved ->
            "Оформляется ордер и координируется выезд группы. Финальный этап откроется после подготовки."
        else ->
            "Идёт обработка улик, запрос записей и проверка показаний в отделе."
    }

    private fun enterNodeInternal(
        state: GameState,
        caseDef: CaseDefinition,
        targetNode: CaseNodeDef,
        nowMillis: Long,
        outcomeBanner: String?,
        effectsSummary: String
    ): CaseTransitionResult {
        val active = state.activeCase ?: return CaseTransitionResult(state, targetNode)
        val updatedClues = applyNodeClueChanges(active.discoveredClues, caseDef, targetNode)
        val nextActive = active.copy(
            currentNodeId = targetNode.id,
            discoveredClues = updatedClues,
            visitedNodeIds = (active.visitedNodeIds + targetNode.id).distinct(),
            errorCount = active.errorCount + if (targetNode.isErrorBranch) 1 else 0,
            insomniaBonusReady = false,
            remainingWorkMillis = 0L,
            nextStepAvailableAtMillis = 0L,
            waitingReason = "",
            pendingNodeEntry = false,
            timerFrozen = false,
            overtimePromptPending = false,
            notifiedReadyNodeId = null
        )

        var updated = state.copy(activeCase = nextActive)
        updated = scheduleOrDeliverCaseMessages(updated, caseDef, targetNode.id, nowMillis)

        if (targetNode.isCaseSolved) {
            val bonus = if (targetNode.isInsightEnding) {
                caseDef.resolution.insightEffects
            } else {
                caseDef.resolution.solvedEffects
            }
            val closedRecord = ClosedCaseRecord(
                caseId = caseDef.id,
                title = caseDef.title,
                summary = caseDef.resolution.archiveSummary.ifBlank { caseDef.synopsis },
                solvedByInsight = targetNode.isInsightEnding,
                closedAtMillis = nowMillis
            )
            updated = updated
                .applyEffects(bonus)
                .copy(
                    activeCase = null,
                    scheduledCaseMessages = updated.scheduledCaseMessages.filterNot { it.caseId == caseDef.id },
                    closedCases = listOf(closedRecord) + updated.closedCases
                )
                .appendJournal(nowMillis, "Дело «${caseDef.title}» закрыто.", "CASE")
            return CaseTransitionResult(
                newState = updated,
                nextNode = targetNode,
                outcomeBanner = outcomeBanner,
                caseJustClosed = true,
                appliedEffectsSummary = effectsSummary
            )
        }

        return CaseTransitionResult(
            newState = updated,
            nextNode = targetNode,
            outcomeBanner = outcomeBanner,
            caseJustClosed = false,
            appliedEffectsSummary = effectsSummary
        )
    }

    private fun evaluateCheck(
        state: GameState,
        check: StatCheckDef,
        insomniaBonus: Boolean,
        clueBonus: Boolean
    ): Boolean {
        val bonus = (if (insomniaBonus) 10 else 0) + (if (clueBonus) 25 else 0)
        val rawValue = state.statValueByKey(check.stat)
        return when (check.operator.uppercase()) {
            "LTE" -> (rawValue - bonus) <= check.threshold
            else -> (rawValue + bonus) >= check.threshold
        }
    }

    private fun rollInsightProc(state: GameState, caseDef: CaseDefinition, active: ActiveCaseState): Boolean {
        val cfg = caseDef.insightProcConfig
        if (active.discoveredClues.size < cfg.minCluesRequired) return false
        val stressOk = state.stress >= cfg.minStress
        val stageOk = state.alcoholStage in cfg.allowedStages
        val eligible = if (cfg.conditionMode.equals("AND", ignoreCase = true)) {
            stressOk && stageOk
        } else {
            stressOk || stageOk
        }
        return eligible && random.nextDouble() < cfg.chance
    }

    private fun applyNodeClueChanges(
        current: List<DiscoveredClue>,
        caseDef: CaseDefinition,
        node: CaseNodeDef
    ): List<DiscoveredClue> {
        val map = current.associateBy { it.id }.toMutableMap()
        for (clueId in node.addsClues) {
            if (clueId !in map) {
                caseDef.clueCatalog.firstOrNull { it.id == clueId }?.let { def ->
                    map[def.id] = DiscoveredClue(def.id, def.title, def.description, def.category)
                }
            }
        }
        for (upd in node.updatesClues) {
            val existing = map[upd.clueId]
            if (existing != null) {
                map[upd.clueId] = existing.copy(
                    description = upd.newDescription,
                    hasContradiction = upd.markContradiction
                )
            }
        }
        return map.values.toList()
    }

    private fun scheduleOrDeliverCaseMessages(
        state: GameState,
        caseDef: CaseDefinition,
        nodeId: String,
        nowMillis: Long
    ): GameState {
        val dueMessages = caseDef.messages.filter {
            it.triggerNodeId == nodeId &&
                it.id !in state.firedCaseMessageIds &&
                state.scheduledCaseMessages.none { s -> s.messageId == it.id }
        }
        if (dueMessages.isEmpty()) return state

        var current = state
        for (msg in dueMessages) {
            if (msg.delayMinutes <= 0) {
                current = deliverSingleCaseMessage(current, caseDef, msg, nowMillis)
            } else {
                val scheduled = ScheduledCaseMessage(
                    caseId = caseDef.id,
                    messageId = msg.id,
                    deliverAtMillis = nowMillis + msg.delayMinutes * 60_000L
                )
                current = current.copy(scheduledCaseMessages = current.scheduledCaseMessages + scheduled)
            }
        }
        return current
    }

    companion object {
        const val DEFAULT_STEP_WAIT_MINUTES = 120
        const val DEFAULT_ERROR_WAIT_MINUTES = 150
        const val DEFAULT_FINALE_WAIT_MINUTES = 90

        fun deliverSingleCaseMessage(
            state: GameState,
            caseDef: CaseDefinition,
            msg: CaseMessageDef,
            nowMillis: Long
        ): GameState {
            if (msg.id in state.firedCaseMessageIds) return state
            val deadline = msg.ignoreTimeoutMinutes?.let { nowMillis + it * 60_000L }
            val smsItem = SmsMessageItem(
                id = msg.id,
                text = msg.text,
                isFromContact = true,
                timestampMillis = nowMillis,
                isRead = false,
                isAnswered = msg.replies.isEmpty(),
                ignoreDeadlineMillis = deadline,
                ignorePenalty = msg.ignorePenalty,
                replies = msg.replies
            )
            var current = appendIncomingSms(
                state = state,
                threadId = msg.threadId,
                contactName = msg.senderName,
                senderId = msg.senderId,
                silhouette = msg.silhouette,
                item = smsItem
            ).copy(firedCaseMessageIds = state.firedCaseMessageIds + msg.id)
                .appendJournal(nowMillis, "Новое SMS по делу от ${msg.senderName}.", "SMS")

            if (msg.unlockClueIds.isNotEmpty() && current.activeCase != null && current.activeCase!!.caseId == caseDef.id) {
                val active = current.activeCase!!
                val existingIds = active.discoveredClues.map { it.id }.toSet()
                val added = msg.unlockClueIds.filter { it !in existingIds }.mapNotNull { cid ->
                    caseDef.clueCatalog.firstOrNull { it.id == cid }?.let {
                        DiscoveredClue(it.id, it.title, it.description, it.category)
                    }
                }
                if (added.isNotEmpty()) {
                    current = current.copy(
                        activeCase = active.copy(discoveredClues = active.discoveredClues + added)
                    ).appendJournal(nowMillis, "В папку дела добавлена улика из SMS: ${added.joinToString { it.title }}.", "CASE")
                }
            }
            return current
        }

        fun appendIncomingSms(
            state: GameState,
            threadId: String,
            contactName: String,
            senderId: String,
            silhouette: String?,
            item: SmsMessageItem
        ): GameState {
            val threads = state.smsThreads.toMutableList()
            val idx = threads.indexOfFirst { it.threadId == threadId }
            if (idx >= 0) {
                val existing = threads[idx]
                if (existing.messages.none { it.id == item.id }) {
                    val updated = existing.copy(messages = existing.messages + item)
                    threads.removeAt(idx)
                    threads.add(0, updated)
                }
            } else {
                threads.add(
                    0,
                    SmsThreadState(
                        threadId = threadId,
                        contactName = contactName,
                        senderId = senderId,
                        silhouette = silhouette,
                        messages = listOf(item)
                    )
                )
            }
            return state.copy(smsThreads = threads)
        }
    }
}
