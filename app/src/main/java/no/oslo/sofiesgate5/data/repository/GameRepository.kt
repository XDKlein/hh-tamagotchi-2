package no.oslo.sofiesgate5.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.data.model.CampaignMeta
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CrisisChoiceDef
import no.oslo.sofiesgate5.data.model.CrisisSceneDef
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.LocationOverrideState
import no.oslo.sofiesgate5.data.model.MicrosceneChoiceDef
import no.oslo.sofiesgate5.data.model.MicrosceneDef
import no.oslo.sofiesgate5.data.model.OutgoingSmsTemplateDef
import no.oslo.sofiesgate5.data.model.PendingInvitation
import no.oslo.sofiesgate5.data.model.RehabChoiceDef
import no.oslo.sofiesgate5.data.model.ScheduledEventItem
import no.oslo.sofiesgate5.data.model.SmsMessageItem
import no.oslo.sofiesgate5.data.model.SmsReplyOption
import no.oslo.sofiesgate5.data.model.SpecialEventChoiceDef
import no.oslo.sofiesgate5.data.model.SpecialEventDef
import no.oslo.sofiesgate5.data.model.StatEffects
import no.oslo.sofiesgate5.data.storage.GameStateStore
import no.oslo.sofiesgate5.domain.BingeStatusInfo
import no.oslo.sofiesgate5.domain.CaseEngine
import no.oslo.sofiesgate5.domain.CaseTransitionResult
import no.oslo.sofiesgate5.domain.CooldownManager
import no.oslo.sofiesgate5.domain.CrisisAndRehabEngine
import no.oslo.sofiesgate5.domain.CrisisResolutionResult
import no.oslo.sofiesgate5.domain.OutgoingSmsSendResult
import no.oslo.sofiesgate5.domain.RehabStatusInfo
import no.oslo.sofiesgate5.domain.SimulationEngine
import no.oslo.sofiesgate5.domain.SmsEngine
import no.oslo.sofiesgate5.domain.SpecialEventOutcome
import no.oslo.sofiesgate5.domain.SpecialEventsEngine

class GameRepository(
    private val store: GameStateStore,
    private val contentRepository: ContentRepository,
    val clock: ClockProvider,
    private val simulationEngine: SimulationEngine,
    val cooldownManager: CooldownManager,
    private val caseEngine: CaseEngine,
    private val smsEngine: SmsEngine,
    private val crisisAndRehabEngine: CrisisAndRehabEngine,
    private val specialEventsEngine: SpecialEventsEngine
) {
    private val _campaignMeta = MutableStateFlow(sanitizeInitialMeta(store.loadMeta()))
    val campaignMeta: StateFlow<CampaignMeta> = _campaignMeta.asStateFlow()

    val activeMode: CampaignMode get() = _campaignMeta.value.activeCampaign

    private fun sanitizeInitialMeta(meta: CampaignMeta): CampaignMeta {
        if (meta.activeCampaign == CampaignMode.DLC_JUSTICE &&
            contentRepository.getBundle(CampaignMode.DLC_JUSTICE).cases.isEmpty()
        ) {
            val fixed = meta.copy(activeCampaign = CampaignMode.MAIN)
            store.saveMeta(fixed)
            return fixed
        }
        return meta
    }

    private val _state = MutableStateFlow(loadOrCreateInitial(activeMode))
    val state: StateFlow<GameState> = _state.asStateFlow()

    var onWidgetSyncRequested: (() -> Unit)? = null

    private fun loadOrCreateInitial(mode: CampaignMode): GameState {
        val saved = store.load(mode)
        if (saved != null) return saved
        val now = clock.nowMillis(0L)
        return GameState(
            lastUpdatedMillis = now,
            stageEnteredAtMillis = now
        )
    }

    private fun commit(newState: GameState): GameState {
        store.save(newState, activeMode)
        _state.value = newState
        onWidgetSyncRequested?.invoke()
        return newState
    }

    private fun commitMeta(newMeta: CampaignMeta): CampaignMeta {
        store.saveMeta(newMeta)
        _campaignMeta.value = newMeta
        return newMeta
    }

    fun switchCampaign(targetMode: CampaignMode): GameState {
        val currentMode = activeMode
        if (currentMode == targetMode) return syncRealTime()
        if (targetMode == CampaignMode.DLC_JUSTICE &&
            contentRepository.getBundle(CampaignMode.DLC_JUSTICE).cases.isEmpty()
        ) {
            return syncRealTime()
        }

        // Freeze current campaign timestamp cleanly before switching
        val currentSynced = syncRealTime()
        store.save(currentSynced, currentMode)

        val now = clock.nowMillis(0L)
        val existingTarget = store.load(targetMode)
        val updatedMeta = _campaignMeta.value.copy(
            activeCampaign = targetMode,
            dlcJusticeStarted = _campaignMeta.value.dlcJusticeStarted || targetMode == CampaignMode.DLC_JUSTICE
        )
        commitMeta(updatedMeta)

        val loadedTarget = if (existingTarget != null) {
            // Rebase lastUpdatedMillis so inactive campaign does NOT starve while user was away in the other mode
            val rebasedNow = clock.nowMillis(existingTarget.debugOffsetMillis)
            existingTarget.copy(lastUpdatedMillis = rebasedNow)
        } else {
            createFreshDlcOrMainState(targetMode, now)
        }

        store.save(loadedTarget, targetMode)
        _state.value = loadedTarget
        onWidgetSyncRequested?.invoke()
        return loadedTarget
    }

    fun restartDlcJustice(): GameState {
        store.deleteSave(CampaignMode.DLC_JUSTICE)
        val now = clock.nowMillis(0L)
        val meta = _campaignMeta.value.copy(
            activeCampaign = CampaignMode.DLC_JUSTICE,
            dlcJusticeStarted = true
        )
        commitMeta(meta)
        val fresh = createFreshDlcOrMainState(CampaignMode.DLC_JUSTICE, now)
        return commit(fresh)
    }

    private fun createFreshDlcOrMainState(mode: CampaignMode, now: Long): GameState {
        if (mode == CampaignMode.MAIN) {
            return GameState(lastUpdatedMillis = now, stageEnteredAtMillis = now)
        }
        // Start DLC immediately into the Justice campaign without repeating the main onboarding screen
        var dlcState = GameState(
            onboardingCompleted = true,
            lastUpdatedMillis = now,
            stageEnteredAtMillis = now,
            lastPoolSmsMillis = now,
            lastAutonomousEventMillis = now,
            ivanaRelation = 72,
            philipRelation = 65,
            ellenRelation = 68
        ).appendJournal(now, "Начато дополнение «Справедливость».", "EVENT")

        dlcState = smsEngine.ensureThreadExists(dlcState, "ivana", "Ивана", "ivana", null)
        dlcState = smsEngine.ensureThreadExists(dlcState, "philip", "Филипп", "philip", null)
        dlcState = smsEngine.ensureThreadExists(dlcState, "ellen", "Эллен", "ellen", "npc_female")

        val dlcCase = contentRepository.nextUnplayedCase(emptySet(), CampaignMode.DLC_JUSTICE)
        if (dlcCase != null) {
            dlcState = caseEngine.startCase(dlcState, dlcCase)
        }
        return dlcState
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
        val mode = activeMode
        val bundle = contentRepository.getBundle(mode)
        val casesById = bundle.cases.associateBy { it.id }

        var advanced = simulationEngine.advance(current, now, bundle.dailyEvents.config)
        // Clear expired location override cleanly
        if (advanced.locationOverride != null && now >= advanced.locationOverride.expiresAtMillis) {
            advanced = advanced.copy(locationOverride = null)
        }
        advanced = smsEngine.processIncomingAndTimeouts(
            state = advanced,
            nowMillis = now,
            poolMessages = bundle.poolMessages,
            casesById = casesById,
            forceTriggerPool = false
        )
        advanced = crisisAndRehabEngine.syncPendingMarkers(advanced, bundle.dailyEvents, now)
        advanced = specialEventsEngine.syncSpecialEvents(advanced, bundle.dailyEvents, _campaignMeta.value, now)

        return if (advanced != current) commit(advanced) else current
    }

    fun remainingCaseWaitMinutes(state: GameState = _state.value): Long {
        val active = state.activeCase ?: return 0L
        val now = clock.nowMillis(state.debugOffsetMillis)
        return caseEngine.remainingWaitMinutes(active, now)
    }

    fun approveOvertimeToday(): Pair<GameState, Boolean> {
        val synced = syncRealTime()
        val active = synced.activeCase ?: return synced to false
        if (!active.pendingNodeEntry || active.remainingWorkMillis <= 0L) {
            return synced to false
        }
        if (active.overtimeApprovedForNodeId == active.currentNodeId) {
            val fixed = synced.copy(
                activeCase = active.copy(timerFrozen = false, overtimePromptPending = false)
            )
            return commit(fixed) to false
        }
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val todayIso = clock.dateTimeAt(now).toLocalDate().toString()
        val next = synced
            .applyEffects(StatEffects(energy = -10, stress = 12, ivana = -6))
            .copy(
                overtimeWorkedDateIso = todayIso,
                activeCase = active.copy(
                    overtimeApprovedDateIso = todayIso,
                    overtimeDeclinedDateIso = null,
                    overtimeApprovedForNodeId = active.currentNodeId,
                    overtimeDeclinedForNodeId = null,
                    overtimePromptPending = false,
                    timerFrozen = false
                )
            )
            .appendJournal(now, "Харри остался работать сверхурочно. Таймер дела разморожен.", "CASE")
        return commit(next) to true
    }

    fun declineOvertimeToday(): GameState {
        val synced = syncRealTime()
        val active = synced.activeCase ?: return synced
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val todayIso = clock.dateTimeAt(now).toLocalDate().toString()
        val wasOvertime = active.overtimeApprovedForNodeId == active.currentNodeId
        val next = synced.copy(
            activeCase = active.copy(
                overtimeApprovedDateIso = null,
                overtimeDeclinedDateIso = todayIso,
                overtimeApprovedForNodeId = null,
                overtimeDeclinedForNodeId = active.currentNodeId,
                overtimePromptPending = false,
                timerFrozen = true
            )
        ).appendJournal(
            now,
            if (wasOvertime) "Харри прервал сверхурочную и ушёл домой."
            else "Харри ушёл с работы вовремя — таймер дела на паузе до утра.",
            "CASE"
        )
        return commit(next)
    }

    fun openOrEnterCurrentCaseNode(): CaseTransitionResult {
        val synced = syncRealTime()
        val active = synced.activeCase ?: return CaseTransitionResult(synced, null)
        val caseDef = contentRepository.findCaseById(active.caseId, activeMode)
            ?: return CaseTransitionResult(synced, null)
        val res = caseEngine.enterPendingNodeIfReady(synced, caseDef)
        var finalState = res.newState

        // Set persistent home background matching the current case location (e.g. bg_interrogation, bg_crime_alley)
        if (res.nextNode != null && !res.caseJustClosed) {
            val now = clock.nowMillis(finalState.debugOffsetMillis)
            val node = res.nextNode
            finalState = finalState.copy(
                locationOverride = buildLocationOverrideFromBackground(
                    bgDay = node.background,
                    bgNight = node.backgroundNight,
                    fallbackLocation = caseDef.title,
                    fallbackStatus = node.stageTitle.ifBlank { "Расследование" },
                    nowMillis = now,
                    durationMinutes = 50
                )
            )
        }
        if (res.caseJustClosed && activeMode == CampaignMode.DLC_JUSTICE) {
            markDlcJusticeCompleted(clock.nowMillis(finalState.debugOffsetMillis))
        }
        if (finalState != synced) {
            commit(finalState)
        }
        return res.copy(newState = finalState)
    }

    private fun markDlcJusticeCompleted(nowMillis: Long) {
        val currentMeta = _campaignMeta.value
        if (!currentMeta.dlcJusticeCompleted) {
            commitMeta(
                currentMeta.copy(
                    dlcJusticeCompleted = true,
                    dlcJusticeCompletedAtMillis = nowMillis
                )
            )
        }
    }

    fun markCaseStepReadyNotified(nodeId: String): GameState {
        val current = _state.value
        val active = current.activeCase ?: return current
        if (active.notifiedReadyNodeId == nodeId) return current
        return commit(current.copy(activeCase = active.copy(notifiedReadyNodeId = nodeId)))
    }

    fun getPendingSpecialEvent(state: GameState = _state.value): SpecialEventDef? {
        val id = state.pendingSpecialEventId ?: return null
        val found = contentRepository.getBundle(activeMode).dailyEvents.specialEvents.firstOrNull { it.id == id } ?: return null
        if (state.settings.hideBuiltInEvents && !found.isCustom) return null
        val reqDlc = found.triggers.requiresDlcCompleted
        if (!reqDlc.isNullOrBlank() && reqDlc.equals("dlc_justice", true) && !_campaignMeta.value.dlcJusticeCompleted) {
            return null
        }
        return found
    }

    fun applySpecialEventChoice(event: SpecialEventDef, choice: SpecialEventChoiceDef): SpecialEventOutcome {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val outcome = specialEventsEngine.applyChoice(synced, event, choice, now)
        var next = outcome.newState
        val bgDay = outcome.nextNode?.background ?: event.background
        val bgNight = outcome.nextNode?.backgroundNight ?: event.backgroundNight
        if (!next.isSleeping && next.alcoholStage != AlcoholStage.BINGE && next.alcoholStage != AlcoholStage.REHAB) {
            next = next.copy(
                locationOverride = buildLocationOverrideFromBackground(
                    bgDay = bgDay,
                    bgNight = bgNight,
                    fallbackLocation = event.title,
                    fallbackStatus = outcome.nextNode?.stageTitle?.ifBlank { event.title } ?: event.title,
                    nowMillis = now,
                    durationMinutes = 40
                )
            )
        }
        commit(next)
        return outcome.copy(newState = next)
    }

    fun getBingeStatus(state: GameState = _state.value): BingeStatusInfo {
        val now = clock.nowMillis(state.debugOffsetMillis)
        return crisisAndRehabEngine.evaluateBingeStatus(
            state = state,
            pack = contentRepository.getBundle(activeMode).dailyEvents,
            nowMillis = now
        )
    }

    fun getRehabStatus(state: GameState = _state.value): RehabStatusInfo {
        val now = clock.nowMillis(state.debugOffsetMillis)
        return crisisAndRehabEngine.evaluateRehabStatus(
            state = state,
            pack = contentRepository.getBundle(activeMode).dailyEvents,
            nowMillis = now
        )
    }

    fun applyCrisisChoice(crisis: CrisisSceneDef, choice: CrisisChoiceDef): CrisisResolutionResult {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val pack = contentRepository.getBundle(activeMode).dailyEvents
        val res = crisisAndRehabEngine.applyCrisisChoice(synced, pack, crisis, choice, now)
        val marked = crisisAndRehabEngine.syncPendingMarkers(res.newState, pack, now)
        commit(marked)
        return res.copy(newState = marked)
    }

    fun applyRehabChoice(choice: RehabChoiceDef): CrisisResolutionResult {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val pack = contentRepository.getBundle(activeMode).dailyEvents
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
            lastPoolSmsMillis = now,
            lastAutonomousEventMillis = now
        ).appendJournal(now, "Дождливый вечер в Осло. Харри возвращается к работе.", "EVENT")

        next = smsEngine.ensureThreadExists(next, "ivana", "Ивана", "ivana", null)
        next = smsEngine.ensureThreadExists(next, "philip", "Филипп", "philip", null)
        next = smsEngine.ensureThreadExists(next, "ellen", "Эллен", "ellen", "npc_female")

        val onboardingMsg = contentRepository.getBundle(activeMode).poolMessages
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

        val firstCase = contentRepository.nextUnplayedCase(emptySet(), activeMode)
        if (firstCase != null && next.activeCase == null) {
            next = caseEngine.startCase(next, firstCase)
        }
        return commit(next)
    }

    fun ensureAndMarkThreadRead(threadId: String): GameState {
        val current = _state.value
        val (name, sender, sil) = SmsEngine.contactMetaForThread(threadId)
        val ensured = smsEngine.ensureThreadExists(current, threadId, name, sender, sil)
        val updatedThreads = ensured.smsThreads.map { thread ->
            if (thread.threadId != threadId) thread
            else thread.copy(messages = thread.messages.map { it.copy(isRead = true) })
        }
        return commit(ensured.copy(smsThreads = updatedThreads))
    }

    fun getAvailableOutgoingTemplates(threadId: String, state: GameState = _state.value): List<OutgoingSmsTemplateDef> {
        val now = clock.nowMillis(state.debugOffsetMillis)
        val all = contentRepository.getBundle(activeMode).dailyEvents.outgoingSmsTemplates
        return smsEngine.getAvailableOutgoingTemplates(state, threadId, all, now)
    }

    fun remainingOutgoingSmsMinutes(threadId: String, state: GameState = _state.value): Long {
        val last = state.outgoingSmsCooldowns[threadId] ?: return 0L
        val now = clock.nowMillis(state.debugOffsetMillis)
        val rem = (last + SmsEngine.OUTGOING_COOLDOWN_MILLIS) - now
        if (rem <= 0L) return 0L
        return (rem + 59_999L) / 60_000L
    }

    fun sendOutgoingSms(template: OutgoingSmsTemplateDef): OutgoingSmsSendResult {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val result = smsEngine.sendOutgoingTemplate(synced, template, now)
        val syncedEvents = specialEventsEngine.syncSpecialEvents(
            result.newState,
            contentRepository.getBundle(activeMode).dailyEvents,
            _campaignMeta.value,
            now
        )
        commit(syncedEvents)
        return result.copy(newState = syncedEvents)
    }

    fun applyMicrosceneChoice(actionId: String, scene: MicrosceneDef, choice: MicrosceneChoiceDef): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val todayIso = clock.dateTimeAt(now).toLocalDate().toString()
        val actionDef = contentRepository.getBundle(activeMode).dailyEvents.actions.firstOrNull { it.id == actionId }

        var next = synced.applyEffects(choice.effects)
        next = cooldownManager.recordUsage(next, actionId)
        next = smsEngine.fulfillMatchingInvitations(next, actionId, now)

        if (choice.actionFlags.grantsWorkLeaveToday) {
            next = next.copy(workLeaveDateIso = todayIso)
        }
        if (choice.actionFlags.startsSleep) {
            next = next.copy(
                isSleeping = true,
                sleepStartedAtMillis = now,
                isSmoking = false,
                locationOverride = null
            )
        } else {
            val dur = (actionDef?.locationDurationMinutes ?: 45).coerceAtLeast(15)
            val locTitle = scene.locationShort ?: actionDef?.locationShort
            val statusLabel = scene.statusShort ?: actionDef?.statusShort ?: actionDef?.title
            next = next.copy(
                locationOverride = buildLocationOverrideFromBackground(
                    bgDay = scene.background,
                    bgNight = scene.backgroundNight,
                    fallbackLocation = locTitle,
                    fallbackStatus = statusLabel,
                    nowMillis = now,
                    durationMinutes = dur
                )
            )
        }
        if (choice.actionFlags.grantsInsomniaCaseNote && next.activeCase != null) {
            next = next.copy(activeCase = next.activeCase!!.copy(insomniaBonusReady = true))
        }
        if (!choice.triggersEventId.isNullOrBlank()) {
            val triggerAt = now + choice.eventDelayMinutes.coerceAtLeast(0) * 60_000L
            if (next.scheduledEvents.none { it.eventId == choice.triggersEventId }) {
                next = next.copy(scheduledEvents = next.scheduledEvents + ScheduledEventItem(choice.triggersEventId, triggerAt))
            }
        }
        if (choice.logText.isNotBlank()) {
            next = next.appendJournal(now, choice.logText, "DAILY")
        }
        return commit(next)
    }

    fun wakeUpNow(): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        var woke = synced.copy(
            isSleeping = false,
            wokeUpFromSleepAtMillis = now,
            locationOverride = null
        ).appendJournal(now, "Харри поднялся раньше будильника.", "DAILY")
        woke = specialEventsEngine.syncSpecialEvents(
            woke,
            contentRepository.getBundle(activeMode).dailyEvents,
            _campaignMeta.value,
            now
        )
        return commit(woke)
    }

    fun applyCaseChoice(choice: CaseChoiceDef): CaseTransitionResult {
        val synced = syncRealTime()
        val active = synced.activeCase ?: return CaseTransitionResult(synced, null)
        val caseDef = contentRepository.findCaseById(active.caseId, activeMode)
            ?: return CaseTransitionResult(synced, null)
        val result = caseEngine.applyChoice(synced, caseDef, choice)
        var finalState = result.newState
        val now = clock.nowMillis(finalState.debugOffsetMillis)

        // Persist the investigation location on Home screen (e.g. bg_interrogation, bg_crime_alley, bg_crime_forest)
        val targetNode = result.nextNode ?: caseDef.nodes.firstOrNull { it.id == finalState.activeCase?.currentNodeId }
        if (targetNode != null) {
            finalState = finalState.copy(
                locationOverride = buildLocationOverrideFromBackground(
                    bgDay = targetNode.background,
                    bgNight = targetNode.backgroundNight,
                    fallbackLocation = caseDef.title,
                    fallbackStatus = targetNode.stageTitle.ifBlank { "Расследование" },
                    nowMillis = now,
                    durationMinutes = 55
                )
            )
        }
        if (result.caseJustClosed && activeMode == CampaignMode.DLC_JUSTICE) {
            markDlcJusticeCompleted(now)
            finalState = finalState.appendJournal(now, "Дополнение «Справедливость» завершено.", "EVENT")
        }
        commit(finalState)
        return result.copy(newState = finalState)
    }

    fun startNextAvailableCase(): GameState {
        val synced = syncRealTime()
        if (synced.activeCase != null) return synced
        val closedIds = synced.closedCases.map { it.caseId }.toSet()
        val nextCase = contentRepository.nextUnplayedCase(closedIds, activeMode) ?: return synced
        return commit(caseEngine.startCase(synced, nextCase))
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

        if (!reply.triggersEventId.isNullOrBlank()) {
            val triggerAt = now + reply.eventDelayMinutes.coerceAtLeast(0) * 60_000L
            if (next.scheduledEvents.none { it.eventId == reply.triggersEventId }) {
                next = next.copy(scheduledEvents = next.scheduledEvents + ScheduledEventItem(reply.triggersEventId, triggerAt))
            }
        }

        reply.createsInvitation?.let { spec ->
            if (next.pendingInvitations.none { it.id == spec.id }) {
                val inv = PendingInvitation(
                    id = spec.id,
                    title = spec.title,
                    contactId = spec.contactId,
                    threadId = spec.threadId,
                    requiredActionIds = spec.requiredActionIds,
                    deadlineMillis = now + spec.deadlineHours.coerceAtLeast(1) * 3_600_000L,
                    fulfillBonus = spec.fulfillBonus,
                    noShowEffects = spec.noShowEffects,
                    noShowSmsText = spec.noShowSmsText,
                    noShowLogText = spec.noShowLogText
                )
                next = next.copy(pendingInvitations = next.pendingInvitations + inv)
            }
        }

        if (reply.logText.isNotBlank()) {
            next = next.appendJournal(now, reply.logText, "SMS")
        }
        next = specialEventsEngine.syncSpecialEvents(
            next,
            contentRepository.getBundle(activeMode).dailyEvents,
            _campaignMeta.value,
            now
        )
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

    fun updateHideBuiltInEvents(enabled: Boolean): GameState {
        val current = _state.value
        var updated = current.copy(settings = current.settings.copy(hideBuiltInEvents = enabled))
        if (enabled && !updated.pendingSpecialEventId.isNullOrBlank()) {
            val ev = contentRepository.getBundle(activeMode).dailyEvents.specialEvents.firstOrNull { it.id == updated.pendingSpecialEventId }
            if (ev != null && !ev.isCustom) {
                updated = updated.copy(pendingSpecialEventId = null, pendingSpecialEventExpiresAtMillis = 0L)
            }
        }
        return commit(updated)
    }

    fun updateHideBuiltInSms(enabled: Boolean): GameState {
        val current = _state.value
        return commit(current.copy(settings = current.settings.copy(hideBuiltInSms = enabled)))
    }

    fun updateHideBuiltInThoughts(enabled: Boolean): GameState {
        val current = _state.value
        return commit(current.copy(settings = current.settings.copy(hideBuiltInThoughts = enabled)))
    }

    fun dismissPendingAlert(): GameState =
        commit(_state.value.copy(pendingAlertText = null))

    private fun buildLocationOverrideFromBackground(
        bgDay: String,
        bgNight: String?,
        fallbackLocation: String?,
        fallbackStatus: String?,
        nowMillis: Long,
        durationMinutes: Int
    ): LocationOverrideState {
        val (defaultLoc, defaultStatus) = when (bgDay.lowercase()) {
            "bg_interrogation" -> "Допросная" to "Ведёт допрос"
            "bg_cafe_diner" -> "Кафе Осло" to "За столиком в кафе"
            "bg_gym" -> "Спортзал" to "На тренировке"
            "bg_hockey_arena" -> "Йордал Амфи" to "На хоккее"
            "bg_bar_schroder" -> "Бар «Шрёдер»" to "В «Шрёдере»"
            "bg_ivana_home", "bg_ivana_home_night" -> "У Иваны" to "В гостях у Иваны"
            "bg_crime_alley" -> "Место преступления" to "Осмотр переулка"
            "bg_crime_forest" -> "Нордмарка" to "Осмотр в лесу"
            "bg_clinic_rehab", "bg_clinic_rehab_night" -> "Поликлиника" to "На приёме у врача"
            "bg_oslo_street" -> "Улицы Осло" to "В городе"
            else -> "Участок" to "По делу"
        }
        return LocationOverrideState(
            backgroundDay = bgDay,
            backgroundNight = bgNight,
            locationShort = fallbackLocation?.takeIf { it.isNotBlank() } ?: defaultLoc,
            statusShort = fallbackStatus?.takeIf { it.isNotBlank() } ?: defaultStatus,
            expiresAtMillis = nowMillis + durationMinutes * 60_000L
        )
    }

    // --- Debug Panel Operations ---

    fun debugShiftHours(hours: Int): GameState {
        val current = _state.value
        val shifted = current.copy(debugOffsetMillis = current.debugOffsetMillis + hours * 3_600_000L)
        _state.value = shifted
        return syncRealTime()
    }

    fun debugResetCooldowns(): GameState {
        val current = _state.value
        val updatedCase = current.activeCase?.copy(
            remainingWorkMillis = 0L,
            nextStepAvailableAtMillis = 0L,
            overtimeApprovedForNodeId = null,
            overtimeDeclinedForNodeId = null,
            timerFrozen = false,
            overtimePromptPending = false
        )
        return commit(
            current.copy(
                cooldowns = emptyMap(),
                outgoingSmsCooldowns = emptyMap(),
                dailySmsCategoryDates = emptyMap(),
                dailyEventCategoryCounts = emptyMap(),
                eventCategoryLastFiredMillis = emptyMap(),
                dailySweetSmsCounts = emptyMap(),
                lastWeeklyDomesticWeekKey = null,
                locationOverride = null,
                activeCase = updatedCase
            )
        )
    }

    fun debugForceAlcoholStage(stage: AlcoholStage): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val pack = contentRepository.getBundle(activeMode).dailyEvents
        val next = when (stage) {
            AlcoholStage.BINGE -> synced.copy(
                alcoholStage = AlcoholStage.BINGE,
                stageEnteredAtMillis = now - 5 * 3_600_000L,
                bingeRecoverySteps = 0,
                triggeredCrisisIdsInCurrentBinge = emptyList(),
                locationOverride = null,
                stress = 92,
                isSleeping = false,
                pendingAlertText = "Активирован запой — доступно кризисное событие."
            )
            AlcoholStage.REHAB -> synced.copy(
                alcoholStage = AlcoholStage.REHAB,
                stageEnteredAtMillis = now - 3 * 3_600_000L,
                rehabCheckpointsDone = 0,
                lastRehabCheckpointMillis = now - 3 * 3_600_000L,
                locationOverride = null,
                isSleeping = false,
                activeCase = synced.activeCase?.copy(pausedForRehab = true),
                pendingAlertText = "Харри в клинике — доступен 1-й этап восстановления."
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
                locationOverride = null,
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
        val bundle = contentRepository.getBundle(activeMode)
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

    fun debugTriggerSpecialEvent(kind: String): GameState {
        val synced = syncRealTime()
        val now = clock.nowMillis(synced.debugOffsetMillis)
        val updated = specialEventsEngine.syncSpecialEvents(
            state = synced,
            pack = contentRepository.getBundle(activeMode).dailyEvents,
            meta = _campaignMeta.value,
            nowMillis = now,
            forceKind = kind
        )
        return commit(updated)
    }

    fun debugToggleDlcCompleted(): Boolean {
        val cur = _campaignMeta.value
        val nextCompleted = !cur.dlcJusticeCompleted
        commitMeta(
            cur.copy(
                dlcJusticeCompleted = nextCompleted,
                dlcJusticeCompletedAtMillis = if (nextCompleted) clock.nowMillis(0L) else 0L
            )
        )
        return nextCompleted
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
                pendingSpecialEventId = null,
                pendingSpecialEventExpiresAtMillis = 0L,
                locationOverride = null,
                isSmoking = false,
                isSleeping = false,
                pendingAlertText = null
            )
        )
    }
}
