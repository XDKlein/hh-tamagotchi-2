package no.oslo.sofiesgate5.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CrisisChoiceDef
import no.oslo.sofiesgate5.data.model.CrisisSceneDef
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.MicrosceneChoiceDef
import no.oslo.sofiesgate5.data.model.RehabChoiceDef
import no.oslo.sofiesgate5.data.model.SmsMessageItem
import no.oslo.sofiesgate5.data.model.SmsReplyOption
import no.oslo.sofiesgate5.data.storage.GameStateStore
import no.oslo.sofiesgate5.domain.BingeStatusInfo
import no.oslo.sofiesgate5.domain.CaseEngine
import no.oslo.sofiesgate5.domain.CaseTransitionResult
import no.oslo.sofiesgate5.domain.CooldownManager
import no.oslo.sofiesgate5.domain.CrisisAndRehabEngine
import no.oslo.sofiesgate5.domain.CrisisResolutionResult
import no.oslo.sofiesgate5.domain.RehabStatusInfo
import no.oslo.sofiesgate5.domain.SimulationEngine
import no.oslo.sofiesgate5.domain.SmsEngine

class GameRepository(
    private val store: GameStateStore,
    private val contentRepository: ContentRepository,
    val clock: ClockProvider,
    private val simulationEngine: SimulationEngine,
    val cooldownManager: CooldownManager,
    private val caseEngine: CaseEngine,
    private val smsEngine: SmsEngine,
    private val crisisAndRehabEngine: CrisisAndRehabEngine
) {
    private val _state = MutableStateFlow(loadOrCreateInitial())
    val state: StateFlow<GameState> = _state.asStateFlow()

    var onWidgetSyncRequested: (() -> Unit)? = null

    private fun loadOrCreateInitial(): GameState {
        val saved = store.load()
        if (saved != null) return saved
        val now = clock.nowMillis(0L)
        return GameState(
            lastUpdatedMillis = now,
            stageEnteredAtMillis = now
        )
    }

    private fun commit(newState: GameState): GameState {
        store.save(newState)
        _state.value = newState
        onWidgetSyncRequested?.invoke()
        return newState
    }

    fun exportSaveJson(): String = store.exportJson(_state.value)

    fun importSaveJson(rawJson: String): Result<GameState> {
        return store.importJson(rawJson).map { imported ->
            val now = clock.nowMillis(imported.debugOffsetMillis)
            val sanitized = imported.copy(
                satiety = imported.satiety.coerceIn(0, 100),
                energy = imported.energy.coerceIn(0, 100),
                health = imported.health.coerceIn(0, 100),
                stress = imported.stress.coerceIn(0, 100),
                reputation = imported.reputation.coerceIn(0, 100),
                ivanaRelation = imported.ivanaRelation.coerceIn(0, 100),
                philipRelation = imported.philipRelation.coerceIn(0, 100),
                ellenRelation = imported.ellenRelation.coerceIn(0, 100),
                lastUpdatedMillis = if (imported.lastUpdatedMillis <= 0L) now else imported.lastUpdatedMillis
            )
            commit(sanitized)
        }
    }

    fun syncRealTime(): GameState {
        val current = _state.value
        val now = clock.nowMillis(current.debugOffsetMillis)
        val bundle = contentRepository.getBundle()
        val casesById = bundle.cases.associateBy { it.id }

        var advanced = simulationEngine.advance(current, now, bundle.dailyEvents.config)
        advanced = smsEngine.processIncomingAndTimeouts(
            state = advanced,
            nowMillis = now,
            poolMessages = bundle.poolMessages,
            casesById = casesById,
            forceTriggerPool = false
        )
        advanced = crisisAndRehabEngine.syncPendingMarkers(advanced, bundle.dailyEvents, now)

        return if (advanced != current) commit(advanced) else current
    }

    fun remainingCaseWaitMinutes(state: GameState = _state.value): Long {
        val active = state.activeCase ?: return 0L
        val now = clock.nowMillis(state.debugOffsetMillis)
        return caseEngine.remainingWaitMinutes(active, now)
    }

    fun openOrEnterCurrentCaseNode(): CaseTransitionResult {
        val synced = syncRealTime()
        val active = synced.activeCase ?: return CaseTransitionResult(synced, null)
        val caseDef = contentRepository.findCaseById(active.caseId)
            ?: return CaseTransitionResult(synced, null)
        val res = caseEngine.enterPendingNodeIfReady(synced, caseDef)
        if (res.newState != synced) {
            commit(res.newState)
        }
        return res
    }

    fun markCaseStepReadyNotified(nodeId: String): GameState {
        val current = _state.value
        val active = current.activeCase ?: return current
        if (active.notifiedReadyNodeId == nodeId) return current
        return commit(current.copy(activeCase = active.copy(notifiedReadyNodeId = nodeId)))
    }

    fun getBingeStatus(state: GameState = _state.value): BingeStatusInfo {
        val now = clock.nowMillis(state.debugOffsetMillis)
        return crisisAndRehabEngine.evaluateBingeStatus(
            state = state,
            pack = contentRepository.getBundle().dailyEvents,
            nowMillis = now
        )
    }

    fun getRehabStatus(state: GameState = _state.value): RehabStatusInfo {
        val now = clock.nowMillis(state.debugOffsetMillis)
        return crisisAndRehabEngine.evaluateRehabStatus(
            state = state,
            pack = contentRepository.getBundle().dailyEvents,
            nowMillis = now
        )
    }

    fun applyCrisisChoice(crisis: CrisisSceneDef, choice: CrisisChoiceDef): CrisisResolutionResult {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val pack = contentRepository.getBundle().dailyEvents
        val res = crisisAndRehabEngine.applyCrisisChoice(synced, pack, crisis, choice, now)
        val marked = crisisAndRehabEngine.syncPendingMarkers(res.newState, pack, now)
        commit(marked)
        return res.copy(newState = marked)
    }

    fun applyRehabChoice(choice: RehabChoiceDef): CrisisResolutionResult {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val pack = contentRepository.getBundle().dailyEvents
        val res = crisisAndRehabEngine.applyRehabChoice(synced, pack, choice, now)
        val marked = crisisAndRehabEngine.syncPendingMarkers(res.newState, pack, now)
        commit(marked)
        return res.copy(newState = marked)
    }

    fun completeOnboarding(): GameState {
        val current = _state.value
        val now = clock.nowMillis(current.debugOffsetMillis)
        var next = current.copy(
            onboardingCompleted = true,
            lastUpdatedMillis = now,
            stageEnteredAtMillis = now,
            lastPoolSmsMillis = now
        ).appendJournal(now, "Дождливый вечер в Осло. Харри возвращается к работе.", "EVENT")

        val onboardingMsg = contentRepository.getBundle().poolMessages
            .firstOrNull { it.triggers.triggerTag == "ONBOARDING" }
        if (onboardingMsg != null && onboardingMsg.id !in next.firedPoolMessageIds) {
            val deadline = onboardingMsg.ignoreTimeoutMinutes?.let { now + it * 60_000L }
            val smsItem = SmsMessageItem(
                id = onboardingMsg.id,
                text = onboardingMsg.text,
                isFromContact = true,
                timestampMillis = now,
                isRead = false,
                ignoreDeadlineMillis = deadline,
                ignorePenalty = onboardingMsg.ignorePenalty,
                replies = onboardingMsg.replies
            )
            next = CaseEngine.appendIncomingSms(
                state = next,
                threadId = onboardingMsg.threadId,
                contactName = "Ивана",
                senderId = onboardingMsg.senderId,
                silhouette = null,
                item = smsItem
            ).copy(firedPoolMessageIds = next.firedPoolMessageIds + (onboardingMsg.id to now))
        }

        val firstCase = contentRepository.nextUnplayedCase(emptySet())
        if (firstCase != null && next.activeCase == null) {
            next = caseEngine.startCase(next, firstCase)
        }
        return commit(next)
    }

    fun applyMicrosceneChoice(actionId: String, choice: MicrosceneChoiceDef): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val todayIso = clock.dateTimeAt(now).toLocalDate().toString()

        var next = synced.applyEffects(choice.effects)
        next = cooldownManager.recordUsage(next, actionId)

        if (choice.actionFlags.grantsWorkLeaveToday) {
            next = next.copy(workLeaveDateIso = todayIso)
        }
        if (choice.actionFlags.startsSleep) {
            next = next.copy(isSleeping = true, sleepStartedAtMillis = now, isSmoking = false)
        }
        if (choice.actionFlags.grantsInsomniaCaseNote && next.activeCase != null) {
            next = next.copy(activeCase = next.activeCase!!.copy(insomniaBonusReady = true))
        }
        if (choice.logText.isNotBlank()) {
            next = next.appendJournal(now, choice.logText, "DAILY")
        }
        return commit(next)
    }

    fun wakeUpNow(): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        return commit(
            synced.copy(isSleeping = false)
                .appendJournal(now, "Харри поднялся раньше будильника.", "DAILY")
        )
    }

    fun applyCaseChoice(choice: CaseChoiceDef): CaseTransitionResult {
        val synced = syncRealTime()
        val active = synced.activeCase ?: return CaseTransitionResult(synced, null)
        val caseDef = contentRepository.findCaseById(active.caseId)
            ?: return CaseTransitionResult(synced, null)
        val result = caseEngine.applyChoice(synced, caseDef, choice)
        commit(result.newState)
        return result
    }

    fun startNextAvailableCase(): GameState {
        val synced = syncRealTime()
        if (synced.activeCase != null) return synced
        val closedIds = synced.closedCases.map { it.caseId }.toSet()
        val nextCase = contentRepository.nextUnplayedCase(closedIds) ?: return synced
        return commit(caseEngine.startCase(synced, nextCase))
    }

    fun markThreadRead(threadId: String): GameState {
        val current = _state.value
        val updatedThreads = current.smsThreads.map { thread ->
            if (thread.threadId != threadId) thread
            else thread.copy(messages = thread.messages.map { it.copy(isRead = true) })
        }
        return commit(current.copy(smsThreads = updatedThreads))
    }

    fun replyToSms(threadId: String, messageId: String, reply: SmsReplyOption): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val updatedThreads = synced.smsThreads.map { thread ->
            if (thread.threadId != threadId) thread
            else {
                val msgs = thread.messages.map {
                    if (it.id == messageId) it.copy(isRead = true, isAnswered = true) else it
                }.toMutableList()
                msgs.add(
                    SmsMessageItem(
                        id = "${messageId}_reply_${reply.id}",
                        text = reply.text,
                        isFromContact = false,
                        timestampMillis = now,
                        isRead = true,
                        isAnswered = true
                    )
                )
                if (reply.followUpText.isNotBlank()) {
                    msgs.add(
                        SmsMessageItem(
                            id = "${messageId}_follow_${reply.id}",
                            text = reply.followUpText,
                            isFromContact = true,
                            timestampMillis = now + 1000L,
                            isRead = true,
                            isAnswered = true
                        )
                    )
                }
                thread.copy(messages = msgs)
            }
        }
        var next = synced.copy(smsThreads = updatedThreads).applyEffects(reply.effects)
        if (reply.logText.isNotBlank()) {
            next = next.appendJournal(now, reply.logText, "SMS")
        }
        return commit(next)
    }

    fun updateIdleBreathing(enabled: Boolean): GameState {
        val current = _state.value
        return commit(current.copy(settings = current.settings.copy(idleBreathingEnabled = enabled)))
    }

    fun updateQuietHours(enabled: Boolean): GameState {
        val current = _state.value
        return commit(current.copy(settings = current.settings.copy(quietHoursEnabled = enabled)))
    }

    fun dismissPendingAlert(): GameState =
        commit(_state.value.copy(pendingAlertText = null))

    // --- Debug Panel Operations ---

    fun debugShiftHours(hours: Int): GameState {
        val current = _state.value
        val shifted = current.copy(debugOffsetMillis = current.debugOffsetMillis + hours * 3_600_000L)
        _state.value = shifted
        return syncRealTime()
    }

    fun debugResetCooldowns(): GameState {
        val current = _state.value
        val updatedCase = current.activeCase?.copy(nextStepAvailableAtMillis = 0L)
        return commit(current.copy(cooldowns = emptyMap(), activeCase = updatedCase))
    }

    fun debugForceAlcoholStage(stage: AlcoholStage): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val pack = contentRepository.getBundle().dailyEvents
        val next = when (stage) {
            AlcoholStage.BINGE -> synced.copy(
                alcoholStage = AlcoholStage.BINGE,
                stageEnteredAtMillis = now - 5 * 3_600_000L,
                bingeRecoverySteps = 0,
                triggeredCrisisIdsInCurrentBinge = emptyList(),
                stress = 92,
                isSleeping = false,
                pendingAlertText = "[DEBUG] Активирован запой — доступно кризисное событие."
            )
            AlcoholStage.REHAB -> synced.copy(
                alcoholStage = AlcoholStage.REHAB,
                stageEnteredAtMillis = now - 3 * 3_600_000L,
                rehabCheckpointsDone = 0,
                lastRehabCheckpointMillis = now - 3 * 3_600_000L,
                isSleeping = false,
                activeCase = synced.activeCase?.copy(pausedForRehab = true),
                pendingAlertText = "[DEBUG] Харри в клинике — доступен 1-й этап восстановления."
            )
            AlcoholStage.DRINKING -> synced.copy(
                alcoholStage = AlcoholStage.DRINKING,
                stageEnteredAtMillis = now,
                stress = 88,
                isSleeping = false
            )
            AlcoholStage.SOBER -> synced.copy(
                alcoholStage = AlcoholStage.SOBER,
                stageEnteredAtMillis = now,
                bingeRecoverySteps = 0,
                triggeredCrisisIdsInCurrentBinge = emptyList(),
                rehabCheckpointsDone = 0,
                pendingCrisisId = null,
                pendingRehabCheckpointId = null,
                stress = 30,
                health = 80,
                energy = 80,
                satiety = 80,
                isSmoking = false,
                isSleeping = false,
                activeCase = synced.activeCase?.copy(pausedForRehab = false)
            )
        }
        return commit(crisisAndRehabEngine.syncPendingMarkers(next, pack, now))
    }

    fun debugTriggerPoolSms(): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val bundle = contentRepository.getBundle()
        val casesById = bundle.cases.associateBy { it.id }
        val updated = smsEngine.processIncomingAndTimeouts(
            state = synced,
            nowMillis = now,
            poolMessages = bundle.poolMessages,
            casesById = casesById,
            forceTriggerPool = true
        )
        return commit(updated)
    }

    fun debugResetStats(): GameState {
        val current = _state.value
        return commit(
            current.copy(
                satiety = 80,
                energy = 80,
                health = 80,
                stress = 25,
                reputation = 70,
                ivanaRelation = 70,
                philipRelation = 70,
                ellenRelation = 70,
                alcoholStage = AlcoholStage.SOBER,
                bingeRecoverySteps = 0,
                triggeredCrisisIdsInCurrentBinge = emptyList(),
                rehabCheckpointsDone = 0,
                pendingCrisisId = null,
                pendingRehabCheckpointId = null,
                isSmoking = false,
                isSleeping = false,
                pendingAlertText = null
            )
        )
    }
}
