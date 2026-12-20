package no.oslo.sofiesgate5.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.TimeWindow
import no.oslo.sofiesgate5.core.time.russianLabel
import no.oslo.sofiesgate5.core.time.russianShort
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CampaignMeta
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.CaseNodeDef
import no.oslo.sofiesgate5.data.model.CrisisChoiceDef
import no.oslo.sofiesgate5.data.model.CrisisSceneDef
import no.oslo.sofiesgate5.data.model.DailyActionDef
import no.oslo.sofiesgate5.data.model.DialogueBeat
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.MicrosceneChoiceDef
import no.oslo.sofiesgate5.data.model.MicrosceneDef
import no.oslo.sofiesgate5.data.model.OutgoingSmsTemplateDef
import no.oslo.sofiesgate5.data.model.RehabCheckpointDef
import no.oslo.sofiesgate5.data.model.RehabChoiceDef
import no.oslo.sofiesgate5.data.model.SmsReplyOption
import no.oslo.sofiesgate5.data.model.SpecialEventChoiceDef
import no.oslo.sofiesgate5.data.model.SpecialEventDef
import no.oslo.sofiesgate5.data.model.SpecialEventNodeDef
import no.oslo.sofiesgate5.data.model.ThoughtDef
import no.oslo.sofiesgate5.data.repository.ContentRepository
import no.oslo.sofiesgate5.data.repository.GameRepository
import no.oslo.sofiesgate5.data.storage.CustomContentCounts
import no.oslo.sofiesgate5.data.storage.CustomContentKind
import no.oslo.sofiesgate5.data.storage.CustomContentManager
import no.oslo.sofiesgate5.di.AppContainer
import no.oslo.sofiesgate5.domain.ActionAvailability
import no.oslo.sofiesgate5.domain.BingeStatusInfo
import no.oslo.sofiesgate5.domain.HarryVisualState
import no.oslo.sofiesgate5.domain.HarryVisualStateResolver
import no.oslo.sofiesgate5.domain.RehabStatusInfo
import java.time.format.DateTimeFormatter
import kotlin.random.Random

sealed class ActiveSceneUi {
    data class Microscene(
        val actionId: String,
        val actionTitle: String,
        val scene: MicrosceneDef,
        val beatIndex: Int = 0,
        val resolvedBeat: DialogueBeat? = null,
        val statSummary: String? = null
    ) : ActiveSceneUi()

    data class CaseScene(
        val caseDef: CaseDefinition,
        val node: CaseNodeDef,
        val beatIndex: Int = 0,
        val banner: String? = null,
        val caseJustClosed: Boolean = false,
        val pendingWaitMinutes: Int = 0,
        val timerFrozen: Boolean = false,
        val pendingNextStageTitle: String = "",
        val pendingWaitingReason: String = "",
        val statSummary: String? = null
    ) : ActiveSceneUi()

    data class CrisisScene(
        val crisis: CrisisSceneDef,
        val beatIndex: Int = 0,
        val resolvedOutcome: String? = null,
        val statSummary: String? = null
    ) : ActiveSceneUi()

    data class RehabScene(
        val checkpoint: RehabCheckpointDef,
        val beatIndex: Int = 0,
        val resolvedOutcome: String? = null,
        val statSummary: String? = null
    ) : ActiveSceneUi()

    data class SpecialEventScene(
        val event: SpecialEventDef,
        val currentNode: SpecialEventNodeDef? = null,
        val beatIndex: Int = 0,
        val resolvedBeat: DialogueBeat? = null,
        val statSummary: String? = null,
        val checkBanner: String? = null,
        val endingType: String? = null,
        val endingSummary: String = ""
    ) : ActiveSceneUi()
}

data class HomeActionUi(
    val action: DailyActionDef,
    val availability: ActionAvailability
)

data class MainUiSnapshot(
    val gameState: GameState,
    val campaignMeta: CampaignMeta,
    val activeCampaign: CampaignMode,
    val visualState: HarryVisualState,
    val formattedClockHeader: String,
    val isNightVisual: Boolean,
    val homeActions: List<HomeActionUi>,
    val activeCaseDef: CaseDefinition?,
    val caseNextStepWaitMinutes: Long,
    val caseTimerFrozen: Boolean,
    val caseOvertimeActive: Boolean,
    val caseOvertimePromptPending: Boolean,
    val caseWaitingReason: String,
    val isCaseStepReadyToOpen: Boolean,
    val nextAvailableCaseTitle: String?,
    val totalCasesAvailable: Int,
    val customCounts: CustomContentCounts,
    val dlcCustomFilesCount: Int,
    val bingeStatus: BingeStatusInfo?,
    val rehabStatus: RehabStatusInfo?,
    val pendingSpecialEvent: SpecialEventDef?,
    val currentThought: ThoughtDef? = null,
    val totalThoughtsCount: Int = 0,
    val userCustomThoughts: List<ThoughtDef> = emptyList(),
    val activeScene: ActiveSceneUi? = null,
    val openSmsThreadId: String? = null,
    val settingsOpen: Boolean = false,
    val statusToast: String? = null
)

class GameViewModel(
    private val gameRepository: GameRepository,
    private val contentRepository: ContentRepository,
    private val customContentManager: CustomContentManager,
    private val visualStateResolver: HarryVisualStateResolver,
    val clock: ClockProvider
) : ViewModel() {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val lastMicrosceneByAction = mutableMapOf<String, String>()

    private val _activeScene = MutableStateFlow<ActiveSceneUi?>(null)
    private val _openSmsThreadId = MutableStateFlow<String?>(null)
    private val _settingsOpen = MutableStateFlow(false)
    private val _statusToast = MutableStateFlow<String?>(null)
    private val _currentThought = MutableStateFlow<ThoughtDef?>(null)

    private val _uiState = MutableStateFlow(buildSnapshot(gameRepository.state.value))
    val uiState: StateFlow<MainUiSnapshot> = _uiState.asStateFlow()

    init {
        _currentThought.value = pickContextualThought(gameRepository.state.value, excludeId = null)
        refreshSnapshot()

        viewModelScope.launch {
            gameRepository.state.collect { state ->
                if (_currentThought.value == null) {
                    _currentThought.value = pickContextualThought(state, excludeId = null)
                }
                _uiState.value = buildSnapshot(state)
            }
        }
        viewModelScope.launch {
            gameRepository.campaignMeta.collect {
                refreshSnapshot()
            }
        }
        viewModelScope.launch {
            var tickCounter = 0
            while (isActive) {
                delay(30_000L)
                tickCounter++
                val synced = gameRepository.syncRealTime()
                if (tickCounter % 2 == 0) {
                    _currentThought.value = pickContextualThought(synced, excludeId = _currentThought.value?.id)
                }
                _uiState.value = buildSnapshot(synced)
            }
        }
    }

    private fun refreshSnapshot() {
        _uiState.value = buildSnapshot(gameRepository.state.value)
    }

    private fun pickContextualThought(state: GameState, excludeId: String?): ThoughtDef? {
        val mode = gameRepository.activeMode
        val meta = gameRepository.campaignMeta.value
        val rawAll = contentRepository.getBundle(mode).thoughts
        val unlocked = rawAll.filter { th ->
            val req = th.requiresDlcCompleted
            val dlcOk = req.isNullOrBlank() || (req.equals("dlc_justice", true) && meta.dlcJusticeCompleted)
            val customOk = !state.settings.hideBuiltInThoughts || th.isCustom
            dlcOk && customOk
        }
        if (unlocked.isEmpty()) return null

        val dt = clock.nowDateTime(state.debugOffsetMillis)
        val window = dt.toTimeWindow()
        val allowedMoods = mutableSetOf("ANY")

        when (state.alcoholStage) {
            AlcoholStage.BINGE, AlcoholStage.DRINKING -> allowedMoods += "BINGE"
            AlcoholStage.REHAB -> allowedMoods += "REHAB"
            AlcoholStage.SOBER -> {
                if (state.stress >= 58) allowedMoods += "STRESS"
                if (state.satiety <= 35) allowedMoods += "HUNGER"
                if (window == TimeWindow.NIGHT) allowedMoods += "NIGHT"
                if (window == TimeWindow.WORK || state.activeCase != null) {
                    allowedMoods += "WORK"
                    allowedMoods += "CASE"
                }
                if (state.ivanaRelation <= 65 || window == TimeWindow.EVENING || window == TimeWindow.NIGHT) {
                    allowedMoods += "IVANA"
                }
                if (state.philipRelation <= 65 || window == TimeWindow.EVENING) {
                    allowedMoods += "PHILIP"
                }
                if (state.activeCase != null || state.stress >= 50) {
                    allowedMoods += "WAALER"
                }
            }
        }

        val matching = unlocked.filter { it.mood.uppercase() in allowedMoods }
        val poolBase = if (matching.isNotEmpty()) matching else unlocked
        val filtered = if (poolBase.size > 1 && excludeId != null) {
            poolBase.filterNot { it.id == excludeId }
        } else {
            poolBase
        }
        return filtered[Random.nextInt(filtered.size)]
    }

    fun switchCampaign(target: CampaignMode) {
        _activeScene.value = null
        _openSmsThreadId.value = null
        _settingsOpen.value = false
        val newState = gameRepository.switchCampaign(target)
        _currentThought.value = pickContextualThought(newState, excludeId = null)
        _statusToast.value = if (target == CampaignMode.DLC_JUSTICE) {
            "Открыто дополнение «Справедливость»."
        } else {
            "Возврат в основную кампанию."
        }
        refreshSnapshot()
    }

    fun notifyDlcComingSoon() {
        _statusToast.value = "DLC «Справедливость» — скоро."
        refreshSnapshot()
    }

    fun restartDlcJustice() {
        _activeScene.value = null
        _openSmsThreadId.value = null
        _settingsOpen.value = false
        val fresh = gameRepository.restartDlcJustice()
        _currentThought.value = pickContextualThought(fresh, excludeId = null)
        _statusToast.value = "Дополнение «Справедливость» начато заново."
        refreshSnapshot()
    }

    fun openSettings() {
        _settingsOpen.value = true
        refreshSnapshot()
    }

    fun closeSettings() {
        _settingsOpen.value = false
        refreshSnapshot()
    }

    fun cycleHarryThought() {
        val state = gameRepository.state.value
        _currentThought.value = pickContextualThought(state, excludeId = _currentThought.value?.id)
        refreshSnapshot()
    }

    fun addCustomThought(rawText: String, moodCode: String): Boolean {
        val report = customContentManager.addUserThought(rawText, moodCode)
        if (report.success) {
            contentRepository.invalidateCache()
            val bundle = contentRepository.getBundle(gameRepository.activeMode, forceReload = true)
            val created = bundle.thoughts.firstOrNull { it.id == report.importedId }
            if (created != null) {
                _currentThought.value = created
            }
        }
        _statusToast.value = report.message
        refreshSnapshot()
        return report.success
    }

    fun deleteCustomThought(thoughtId: String) {
        val removed = customContentManager.deleteUserThought(thoughtId)
        if (removed) {
            contentRepository.invalidateCache()
            contentRepository.getBundle(gameRepository.activeMode, forceReload = true)
            if (_currentThought.value?.id == thoughtId) {
                _currentThought.value = pickContextualThought(gameRepository.state.value, excludeId = null)
            }
            _statusToast.value = "Мысль удалена."
            refreshSnapshot()
        }
    }

    private fun buildSnapshot(state: GameState): MainUiSnapshot {
        val mode = gameRepository.activeMode
        val meta = gameRepository.campaignMeta.value
        val dt = clock.nowDateTime(state.debugOffsetMillis)
        val header = "${dt.dayOfWeek.russianShort()}, ${dt.format(timeFormatter)} • ${dt.toTimeWindow().russianLabel()}"
        val visual = visualStateResolver.resolve(state)
        val bundle = contentRepository.getBundle(mode)
        val actions = bundle.dailyEvents.actions.map { act ->
            HomeActionUi(
                action = act,
                availability = gameRepository.cooldownManager.checkAvailability(act, state)
            )
        }
        val activeCaseDef = state.activeCase?.let { contentRepository.findCaseById(it.caseId, mode) }
        val caseWaitMinutes = gameRepository.remainingCaseWaitMinutes(state)
        val caseTimerFrozen = state.activeCase?.timerFrozen == true && caseWaitMinutes > 0L
        val caseOvertimeActive = state.activeCase?.isOvertimeApprovedForCurrentStep() == true &&
            caseWaitMinutes > 0L && !caseTimerFrozen
        val caseOvertimePrompt = state.activeCase?.overtimePromptPending == true &&
            caseWaitMinutes > 0L && !caseOvertimeActive
        val caseWaitReason = state.activeCase?.waitingReason.orEmpty()
        val isCaseStepReady = state.activeCase?.pendingNodeEntry == true && caseWaitMinutes <= 0L

        val closedIds = state.closedCases.map { it.caseId }.toSet()
        val nextUnplayed = if (state.activeCase == null) contentRepository.nextUnplayedCase(closedIds, mode) else null
        val bingeStatus = if (state.alcoholStage == AlcoholStage.BINGE) {
            gameRepository.getBingeStatus(state)
        } else null
        val rehabStatus = if (state.alcoholStage == AlcoholStage.REHAB) {
            gameRepository.getRehabStatus(state)
        } else null
        val pendingSpecial = gameRepository.getPendingSpecialEvent(state)

        return MainUiSnapshot(
            gameState = state,
            campaignMeta = meta,
            activeCampaign = mode,
            visualState = visual,
            formattedClockHeader = header,
            isNightVisual = visual.isNightVisual,
            homeActions = actions,
            activeCaseDef = activeCaseDef,
            caseNextStepWaitMinutes = caseWaitMinutes,
            caseTimerFrozen = caseTimerFrozen,
            caseOvertimeActive = caseOvertimeActive,
            caseOvertimePromptPending = caseOvertimePrompt,
            caseWaitingReason = caseWaitReason,
            isCaseStepReadyToOpen = isCaseStepReady,
            nextAvailableCaseTitle = nextUnplayed?.title,
            totalCasesAvailable = bundle.cases.size,
            customCounts = customContentManager.getCounts(),
            dlcCustomFilesCount = customContentManager.getDlcCustomFilesCount(CampaignMode.DLC_JUSTICE),
            bingeStatus = bingeStatus,
            rehabStatus = rehabStatus,
            pendingSpecialEvent = pendingSpecial,
            currentThought = _currentThought.value,
            totalThoughtsCount = bundle.thoughts.size,
            userCustomThoughts = customContentManager.loadUserThoughts(),
            activeScene = _activeScene.value,
            openSmsThreadId = _openSmsThreadId.value,
            settingsOpen = _settingsOpen.value,
            statusToast = _statusToast.value
        )
    }

    fun getAvailableOutgoingTemplates(threadId: String): List<OutgoingSmsTemplateDef> =
        gameRepository.getAvailableOutgoingTemplates(threadId)

    fun syncNow() {
        gameRepository.syncRealTime()
        refreshSnapshot()
    }

    fun completeOnboarding() {
        gameRepository.completeOnboarding()
        _currentThought.value = pickContextualThought(gameRepository.state.value, excludeId = null)
        refreshSnapshot()
    }

    fun approveOvertime() {
        val (_, newlyApproved) = gameRepository.approveOvertimeToday()
        _statusToast.value = if (newlyApproved) {
            "Сверхурочная смена активирована — таймер запущен."
        } else {
            "Сверхурочная смена уже активна."
        }
        refreshSnapshot()
    }

    fun declineOvertime() {
        gameRepository.declineOvertimeToday()
        _statusToast.value = "Таймер дела заморожен до 09:00."
        refreshSnapshot()
    }

    fun openPendingSpecialEvent() {
        val synced = gameRepository.syncRealTime()
        val ev = gameRepository.getPendingSpecialEvent(synced)
        if (ev == null) {
            _statusToast.value = "Активных срочных событий сейчас нет."
            refreshSnapshot()
            return
        }
        _activeScene.value = ActiveSceneUi.SpecialEventScene(
            event = ev,
            currentNode = if (ev.isBranching()) ev.entryNode() else null,
            beatIndex = 0
        )
        refreshSnapshot()
    }

    fun startDailyAction(actionId: String) {
        val state = gameRepository.syncRealTime()
        val bundle = contentRepository.getBundle(gameRepository.activeMode)
        val action = bundle.dailyEvents.actions.firstOrNull { it.id == actionId } ?: return
        val avail = gameRepository.cooldownManager.checkAvailability(action, state)
        if (!avail.isAvailable) {
            _statusToast.value = avail.disabledReason ?: "Сейчас недоступно"
            refreshSnapshot()
            return
        }
        val matchingScenes = action.microsceneIds.mapNotNull { id ->
            bundle.dailyEvents.microscenes.firstOrNull { it.id == id }
        }
        if (matchingScenes.isEmpty()) return

        val prevId = lastMicrosceneByAction[actionId]
        val pool = if (matchingScenes.size > 1 && prevId != null) {
            matchingScenes.filterNot { it.id == prevId }
        } else {
            matchingScenes
        }
        val chosenScene = pool[Random.nextInt(pool.size)]
        lastMicrosceneByAction[actionId] = chosenScene.id

        _activeScene.value = ActiveSceneUi.Microscene(
            actionId = action.id,
            actionTitle = action.title,
            scene = chosenScene,
            beatIndex = 0
        )
        refreshSnapshot()
    }

    fun openAvailableCrisisScene() {
        val state = gameRepository.syncRealTime()
        if (state.alcoholStage != AlcoholStage.BINGE) {
            _statusToast.value = "Активного кризиса запоя сейчас нет."
            refreshSnapshot()
            return
        }
        val status = gameRepository.getBingeStatus(state)
        val crisis = status.availableCrisis
        if (crisis == null) {
            val wait = status.nextCrisisInMinutes
            _statusToast.value = if (wait != null) {
                "Следующее кризисное событие через ${formatMinutes(wait)}."
            } else {
                "Запой затянулся — скоро вмешается клиника."
            }
            refreshSnapshot()
            return
        }
        _activeScene.value = ActiveSceneUi.CrisisScene(crisis = crisis, beatIndex = 0)
        refreshSnapshot()
    }

    fun openAvailableRehabCheckpoint() {
        val state = gameRepository.syncRealTime()
        if (state.alcoholStage != AlcoholStage.REHAB) {
            _statusToast.value = "Харри не в клинике."
            refreshSnapshot()
            return
        }
        val status = gameRepository.getRehabStatus(state)
        val cp = status.availableCheckpoint
        if (cp == null) {
            val wait = status.nextCheckpointInMinutes
            _statusToast.value = if (wait != null) {
                "Следующий этап восстановления через ${formatMinutes(wait)}."
            } else {
                "Автоматическая выписка через ${formatMinutes(status.autoDischargeInMinutes)}."
            }
            refreshSnapshot()
            return
        }
        _activeScene.value = ActiveSceneUi.RehabScene(checkpoint = cp, beatIndex = 0)
        refreshSnapshot()
    }

    fun wakeUpNow() {
        gameRepository.wakeUpNow()
        refreshSnapshot()
    }

    fun openActiveCaseScene() {
        val state = gameRepository.syncRealTime()
        if (state.alcoholStage == AlcoholStage.REHAB) {
            _statusToast.value = "Дело на паузе, пока Харри в клинике."
            refreshSnapshot()
            return
        }
        if (state.alcoholStage == AlcoholStage.BINGE) {
            _statusToast.value = "В запое расследование буксует — сначала вытащи Харри."
            refreshSnapshot()
            return
        }
        val active = state.activeCase ?: run {
            gameRepository.startNextAvailableCase()
            gameRepository.state.value.activeCase
        } ?: run {
            _statusToast.value = "Все доступные дела закрыты."
            refreshSnapshot()
            return
        }
        val caseDef = contentRepository.findCaseById(active.caseId, gameRepository.activeMode) ?: run {
            _statusToast.value = "Файл активного дела не найден."
            refreshSnapshot()
            return
        }

        val entryResult = gameRepository.openOrEnterCurrentCaseNode()
        if (entryResult.nextNode == null && entryResult.waitMinutes > 0) {
            val suffix = if (entryResult.timerFrozen) " — пауза до 09:00 или сверхурочной" else ""
            _statusToast.value = "До следующего этапа: ${formatMinutes(entryResult.waitMinutes.toLong())}$suffix."
            refreshSnapshot()
            return
        }
        val node = entryResult.nextNode ?: return
        _activeScene.value = ActiveSceneUi.CaseScene(
            caseDef = caseDef,
            node = node,
            beatIndex = 0,
            banner = entryResult.outcomeBanner,
            caseJustClosed = entryResult.caseJustClosed
        )
        refreshSnapshot()
    }

    fun startNextCase() {
        val before = gameRepository.state.value.activeCase
        val afterState = gameRepository.startNextAvailableCase()
        if (before == null && afterState.activeCase != null) {
            val title = contentRepository.findCaseById(afterState.activeCase.caseId, gameRepository.activeMode)?.title ?: ""
            _statusToast.value = "Открыто новое дело: «$title»"
            openActiveCaseScene()
        } else {
            _statusToast.value = "Нет новых нераскрытых дел."
            refreshSnapshot()
        }
    }

    fun importCustomJson(uri: Uri, kind: CustomContentKind, targetMode: CampaignMode = gameRepository.activeMode) {
        val report = customContentManager.importFromUri(uri, kind, targetMode)
        if (report.success) {
            contentRepository.invalidateCache()
            contentRepository.getBundle(targetMode, forceReload = true)
            gameRepository.syncRealTime()
        }
        _statusToast.value = report.message
        refreshSnapshot()
    }

    fun saveCustomEventJsonText(rawJson: String, targetMode: CampaignMode = gameRepository.activeMode): Boolean {
        val report = customContentManager.importRawJsonText(rawJson, CustomContentKind.DAILY_EVENTS, targetMode)
        if (report.success) {
            contentRepository.invalidateCache()
            contentRepository.getBundle(targetMode, forceReload = true)
            gameRepository.syncRealTime()
        }
        _statusToast.value = report.message
        refreshSnapshot()
        return report.success
    }

    fun clearCustomContent() {
        val count = customContentManager.clearAllCustomContent()
        contentRepository.invalidateCache()
        contentRepository.getBundle(gameRepository.activeMode, forceReload = true)
        _currentThought.value = pickContextualThought(gameRepository.state.value, excludeId = null)
        _statusToast.value = if (count > 0) "Удалено пользовательских JSON файлов: $count." else "Пользовательских файлов нет."
        refreshSnapshot()
    }

    fun exportSaveToUri(context: Context, uri: Uri) {
        val result = runCatching {
            val payload = gameRepository.exportSaveJson()
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                writer.write(payload)
            } ?: error("Не удалось открыть поток записи")
        }
        _statusToast.value = if (result.isSuccess) {
            "Сохранение экспортировано в JSON."
        } else {
            "Ошибка экспорта сохранения: ${result.exceptionOrNull()?.localizedMessage ?: "отказ доступа"}."
        }
        refreshSnapshot()
    }

    fun importSaveFromUri(context: Context, uri: Uri) {
        val readResult = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Файл сохранения пуст")
        }
        val raw = readResult.getOrElse { err ->
            _statusToast.value = "Ошибка чтения сохранения: ${err.localizedMessage ?: "не удалось открыть"}."
            refreshSnapshot()
            return
        }
        val imported = gameRepository.importSaveJson(raw)
        if (imported.isSuccess) {
            _activeScene.value = null
            _openSmsThreadId.value = null
            _settingsOpen.value = false
            _statusToast.value = "Сохранение успешно загружено."
        } else {
            _statusToast.value = "Повреждённый или неверный файл сохранения."
        }
        refreshSnapshot()
    }

    fun advanceSceneBeat() {
        val current = _activeScene.value ?: return
        when (current) {
            is ActiveSceneUi.Microscene -> {
                if (current.resolvedBeat != null) {
                    _activeScene.value = null
                } else if (current.beatIndex + 1 < current.scene.beats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
                }
            }
            is ActiveSceneUi.CaseScene -> {
                if (current.pendingWaitMinutes > 0) {
                    _activeScene.value = null
                } else if (current.beatIndex + 1 < current.node.beats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
                } else if (current.node.choices.isEmpty()) {
                    _activeScene.value = null
                }
            }
            is ActiveSceneUi.CrisisScene -> {
                if (current.resolvedOutcome != null) {
                    _activeScene.value = null
                } else if (current.beatIndex + 1 < current.crisis.beats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
                }
            }
            is ActiveSceneUi.RehabScene -> {
                if (current.resolvedOutcome != null) {
                    _activeScene.value = null
                } else if (current.beatIndex + 1 < current.checkpoint.beats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
                }
            }
            is ActiveSceneUi.SpecialEventScene -> {
                val activeBeats = current.currentNode?.beats ?: current.event.beats
                if (current.resolvedBeat != null) {
                    _activeScene.value = null
                } else if (current.beatIndex + 1 < activeBeats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
                } else if (current.currentNode?.isEnding() == true) {
                    _activeScene.value = null
                }
            }
        }
        refreshSnapshot()
    }

    fun chooseMicrosceneOption(choice: MicrosceneChoiceDef) {
        val current = _activeScene.value as? ActiveSceneUi.Microscene ?: return
        gameRepository.applyMicrosceneChoice(current.actionId, current.scene, choice)
        val summary = choice.effects.formatRussianSummary()
        if (choice.followUpBeat != null) {
            _activeScene.value = current.copy(
                resolvedBeat = choice.followUpBeat,
                statSummary = summary
            )
        } else {
            _activeScene.value = null
            if (summary.isNotBlank()) _statusToast.value = summary
        }
        refreshSnapshot()
    }

    fun chooseCaseOption(choice: CaseChoiceDef) {
        val current = _activeScene.value as? ActiveSceneUi.CaseScene ?: return
        val result = gameRepository.applyCaseChoice(choice)
        if (result.nextNode != null) {
            _activeScene.value = ActiveSceneUi.CaseScene(
                caseDef = current.caseDef,
                node = result.nextNode,
                beatIndex = 0,
                banner = result.outcomeBanner,
                caseJustClosed = result.caseJustClosed,
                statSummary = result.appliedEffectsSummary.ifBlank { null }
            )
            if (result.caseJustClosed && gameRepository.activeMode == CampaignMode.DLC_JUSTICE) {
                _statusToast.value = "DLC «Справедливость» пройдено. Новые воспоминания разблокированы в основной игре."
            }
        } else if (result.waitMinutes > 0) {
            _activeScene.value = current.copy(
                banner = result.outcomeBanner,
                pendingWaitMinutes = result.waitMinutes,
                timerFrozen = result.timerFrozen,
                pendingNextStageTitle = result.nextStageTitle,
                pendingWaitingReason = result.waitingReason,
                statSummary = result.appliedEffectsSummary.ifBlank { null }
            )
        } else {
            _activeScene.value = null
        }
        refreshSnapshot()
    }

    fun chooseCrisisOption(choice: CrisisChoiceDef) {
        val current = _activeScene.value as? ActiveSceneUi.CrisisScene ?: return
        val result = gameRepository.applyCrisisChoice(current.crisis, choice)
        _activeScene.value = current.copy(
            resolvedOutcome = result.outcomeMessage,
            statSummary = choice.effects.formatRussianSummary()
        )
        refreshSnapshot()
    }

    fun chooseRehabOption(choice: RehabChoiceDef) {
        val current = _activeScene.value as? ActiveSceneUi.RehabScene ?: return
        val result = gameRepository.applyRehabChoice(choice)
        _activeScene.value = current.copy(
            resolvedOutcome = result.outcomeMessage,
            statSummary = choice.effects.formatRussianSummary()
        )
        refreshSnapshot()
    }

    fun chooseSpecialEventOption(choice: SpecialEventChoiceDef) {
        val current = _activeScene.value as? ActiveSceneUi.SpecialEventScene ?: return
        val outcome = gameRepository.applySpecialEventChoice(current.event, choice)
        val checkBanner = if (outcome.checkExecuted) {
            if (outcome.checkPassed) "Проверка пройдена." else "Ситуация пошла хуже."
        } else null

        if (outcome.nextNode != null) {
            _activeScene.value = current.copy(
                currentNode = outcome.nextNode,
                beatIndex = 0,
                resolvedBeat = null,
                statSummary = outcome.statSummary.ifBlank { null },
                checkBanner = checkBanner,
                endingType = outcome.endingType,
                endingSummary = outcome.endingSummary
            )
        } else if (outcome.followUpBeat != null) {
            _activeScene.value = current.copy(
                resolvedBeat = outcome.followUpBeat,
                statSummary = outcome.statSummary.ifBlank { null },
                checkBanner = checkBanner,
                endingType = outcome.endingType,
                endingSummary = outcome.endingSummary
            )
        } else {
            _activeScene.value = null
            if (outcome.statSummary.isNotBlank()) _statusToast.value = outcome.statSummary
        }
        refreshSnapshot()
    }

    fun closeScene() {
        _activeScene.value = null
        refreshSnapshot()
    }

    fun openSmsThread(threadId: String) {
        gameRepository.ensureAndMarkThreadRead(threadId)
        _openSmsThreadId.value = threadId
        refreshSnapshot()
    }

    fun closeSmsThread() {
        _openSmsThreadId.value = null
        refreshSnapshot()
    }

    fun remainingOutgoingSmsMinutes(threadId: String): Long =
        gameRepository.remainingOutgoingSmsMinutes(threadId)

    fun sendOutgoingSms(template: OutgoingSmsTemplateDef) {
        val rem = gameRepository.remainingOutgoingSmsMinutes(template.targetThreadId)
        if (rem > 0L) {
            _statusToast.value = "Написать снова можно через ${formatMinutes(rem)}."
            refreshSnapshot()
            return
        }
        val res = gameRepository.sendOutgoingSms(template)
        val summary = template.effects.formatRussianSummary()
        _statusToast.value = when {
            !template.triggersEventId.isNullOrBlank() -> "Сообщение отправлено. Появилось новое событие."
            res.delayedReplyScheduled -> "Сообщение отправлено. Собеседник сейчас не отвечает."
            res.sarcasmTriggered -> null
            summary.isNotBlank() -> summary
            else -> "Сообщение отправлено."
        }
        refreshSnapshot()
    }

    fun replyToSms(threadId: String, messageId: String, reply: SmsReplyOption) {
        gameRepository.replyToSms(threadId, messageId, reply)
        val summary = reply.effects.formatRussianSummary()
        _statusToast.value = when {
            reply.createsInvitation != null -> "Договорённость записана."
            !reply.triggersEventId.isNullOrBlank() -> "Ответ отправлен — появилось событие."
            summary.isNotBlank() -> summary
            else -> null
        }
        refreshSnapshot()
    }

    fun clearStatusToast() {
        _statusToast.value = null
        refreshSnapshot()
    }

    fun dismissPendingAlert() {
        gameRepository.dismissPendingAlert()
        refreshSnapshot()
    }

    fun setIdleBreathing(enabled: Boolean) {
        gameRepository.updateIdleBreathing(enabled)
        refreshSnapshot()
    }

    fun setQuietHours(enabled: Boolean) {
        gameRepository.updateQuietHours(enabled)
        refreshSnapshot()
    }

    fun setHideBuiltInEvents(enabled: Boolean) {
        gameRepository.updateHideBuiltInEvents(enabled)
        _statusToast.value = if (enabled) {
            "Встроенные ивенты скрыты — активны только пользовательские."
        } else {
            "Встроенные ивенты снова включены."
        }
        refreshSnapshot()
    }

    fun setHideBuiltInSms(enabled: Boolean) {
        gameRepository.updateHideBuiltInSms(enabled)
        refreshSnapshot()
    }

    fun setHideBuiltInThoughts(enabled: Boolean) {
        gameRepository.updateHideBuiltInThoughts(enabled)
        _currentThought.value = pickContextualThought(gameRepository.state.value, excludeId = null)
        refreshSnapshot()
    }

    // --- Debug actions ---
    fun debugShiftHours(hours: Int) {
        gameRepository.debugShiftHours(hours)
        _statusToast.value = "Время сдвинуто на +${hours}ч"
        refreshSnapshot()
    }

    fun debugResetCooldowns() {
        gameRepository.debugResetCooldowns()
        _statusToast.value = "Кулдауны, лимиты и таймеры сброшены"
        refreshSnapshot()
    }

    fun debugForceStage(stage: AlcoholStage) {
        gameRepository.debugForceAlcoholStage(stage)
        _statusToast.value = "Стадия: ${stage.displayLabel}"
        refreshSnapshot()
    }

    fun debugSendTestSms() {
        gameRepository.debugTriggerPoolSms()
        _statusToast.value = "Запущен триггер входящего SMS"
        refreshSnapshot()
    }

    fun debugTriggerSpecialEvent(kind: String) {
        val before = gameRepository.state.value.pendingSpecialEventId
        val after = gameRepository.debugTriggerSpecialEvent(kind)
        if (after.pendingSpecialEventId == null || (after.pendingSpecialEventId == before && before == null)) {
            _statusToast.value = "Нет доступных ивентов этого типа."
        } else {
            _statusToast.value = when (kind) {
                "RIVAL" -> "Событие Воллера поставлено в очередь"
                "DREAM" -> "Дурной сон поставлен в очередь"
                "WEEKLY_DOMESTIC" -> "Бытовая проблема поставлена в очередь"
                else -> "Ивент поставлен в очередь"
            }
        }
        refreshSnapshot()
    }

    fun debugToggleDlcCompleted() {
        val nowDone = gameRepository.debugToggleDlcCompleted()
        _currentThought.value = pickContextualThought(gameRepository.state.value, excludeId = null)
        _statusToast.value = if (nowDone) {
            "DLC «Справедливость» отмечено пройденным — сон и мысли разблокированы."
        } else {
            "Флаг прохождения DLC снят — сон и мысли снова скрыты."
        }
        refreshSnapshot()
    }

    fun debugResetStats() {
        gameRepository.debugResetStats()
        _statusToast.value = "Статы сброшены"
        refreshSnapshot()
    }

    fun formatTimestamp(epochMillis: Long): String {
        val dt = clock.dateTimeAt(epochMillis)
        return "${dt.dayOfWeek.russianShort()} ${dt.format(timeFormatter)}"
    }

    fun remainingMinutesUntil(deadlineMillis: Long): Long {
        val now = clock.nowMillis(gameRepository.state.value.debugOffsetMillis)
        return ((deadlineMillis - now).coerceAtLeast(0L) + 59_999L) / 60_000L
    }

    companion object {
        fun formatMinutes(totalMinutes: Long): String {
            val h = totalMinutes / 60
            val m = totalMinutes % 60
            return when {
                h > 0 && m > 0 -> "${h}ч ${m}м"
                h > 0 -> "${h}ч"
                else -> "${m}м"
            }
        }
    }
}

class GameViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return GameViewModel(
            gameRepository = container.gameRepository,
            contentRepository = container.contentRepository,
            customContentManager = container.customContentManager,
            visualStateResolver = container.visualStateResolver,
            clock = container.clockProvider
        ) as T
    }
}
