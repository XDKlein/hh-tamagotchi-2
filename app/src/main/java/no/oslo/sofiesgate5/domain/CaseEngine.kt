package no.oslo.sofiesgate5.domain

import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.ActiveCaseState
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.CaseNodeDef
import no.oslo.sofiesgate5.data.model.ClosedCaseRecord
import no.oslo.sofiesgate5.data.model.DiscoveredClue
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.SmsMessageItem
import no.oslo.sofiesgate5.data.model.SmsThreadState
import no.oslo.sofiesgate5.data.model.StatCheckDef
import kotlin.random.Random

data class CaseTransitionResult(
    val newState: GameState,
    val nextNode: CaseNodeDef?,
    val outcomeBanner: String? = null,
    val caseJustClosed: Boolean = false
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
            visitedNodeIds = listOf(caseDef.entryNodeId)
        )
        val withCase = state.copy(activeCase = active)
            .appendJournal(nowMillis, "Открыто дело: «${caseDef.title}».", "CASE")
        return deliverCaseMessagesForNode(withCase, caseDef, caseDef.entryNodeId, nowMillis)
    }

    fun applyChoice(
        state: GameState,
        caseDef: CaseDefinition,
        choice: CaseChoiceDef
    ): CaseTransitionResult {
        val active = state.activeCase ?: return CaseTransitionResult(state, null)
        val nowMillis = clock.nowMillis(state.debugOffsetMillis)
        val nowDt = clock.dateTimeAt(nowMillis)

        var updated = state.applyEffects(choice.effects)
        if (nowDt.toTimeWindow() == TimeWindow.EVENING) {
            updated = updated.copy(
                energy = (updated.energy - 4).coerceIn(0, 100),
                stress = (updated.stress + 3).coerceIn(0, 100),
                overtimeWorkedDateIso = nowDt.toLocalDate().toString()
            )
        }

        var outcomeBanner: String? = null
        val targetNodeId = if (choice.check == null) {
            choice.nextNodeId
        } else {
            val checkPassed = evaluateCheck(updated, choice.check, active.insomniaBonusReady)
            if (checkPassed) {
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

        val updatedClues = applyNodeClueChanges(active.discoveredClues, caseDef, targetNode)
        val nextActive = active.copy(
            currentNodeId = targetNode.id,
            discoveredClues = updatedClues,
            visitedNodeIds = (active.visitedNodeIds + targetNode.id).distinct(),
            errorCount = active.errorCount + if (targetNode.isErrorBranch) 1 else 0,
            insomniaBonusReady = false
        )

        updated = updated.copy(activeCase = nextActive)
        if (choice.logText.isNotBlank()) {
            updated = updated.appendJournal(nowMillis, choice.logText, "CASE")
        }
        updated = deliverCaseMessagesForNode(updated, caseDef, targetNode.id, nowMillis)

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
                    closedCases = listOf(closedRecord) + updated.closedCases
                )
                .appendJournal(nowMillis, "Дело «${caseDef.title}» закрыто.", "CASE")
            return CaseTransitionResult(updated, targetNode, outcomeBanner, caseJustClosed = true)
        }

        return CaseTransitionResult(updated, targetNode, outcomeBanner, caseJustClosed = false)
    }

    private fun evaluateCheck(state: GameState, check: StatCheckDef, insomniaBonus: Boolean): Boolean {
        val rawValue = state.statValueByKey(check.stat) + if (insomniaBonus) 10 else 0
        return when (check.operator.uppercase()) {
            "LTE" -> rawValue <= check.threshold
            else -> rawValue >= check.threshold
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

    private fun deliverCaseMessagesForNode(
        state: GameState,
        caseDef: CaseDefinition,
        nodeId: String,
        nowMillis: Long
    ): GameState {
        val dueMessages = caseDef.messages.filter {
            it.triggerNodeId == nodeId && it.id !in state.firedCaseMessageIds
        }
        if (dueMessages.isEmpty()) return state

        var current = state
        for (msg in dueMessages) {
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
            current = appendIncomingSms(
                state = current,
                threadId = msg.threadId,
                contactName = msg.senderName,
                senderId = msg.senderId,
                silhouette = msg.silhouette,
                item = smsItem
            ).copy(firedCaseMessageIds = current.firedCaseMessageIds + msg.id)

            if (msg.unlockClueIds.isNotEmpty() && current.activeCase != null) {
                val active = current.activeCase!!
                val existingIds = active.discoveredClues.map { it.id }.toSet()
                val added = msg.unlockClueIds.filter { it !in existingIds }.mapNotNull { cid ->
                    caseDef.clueCatalog.firstOrNull { it.id == cid }?.let {
                        DiscoveredClue(it.id, it.title, it.description, it.category)
                    }
                }
                if (added.isNotEmpty()) {
                    current = current.copy(activeCase = active.copy(discoveredClues = active.discoveredClues + added))
                }
            }
        }
        return current
    }

    companion object {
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
                    threads[idx] = existing.copy(messages = existing.messages + item)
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
