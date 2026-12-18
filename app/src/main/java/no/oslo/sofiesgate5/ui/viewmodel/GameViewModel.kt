package no.oslo.sofiesgate5.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.russianLabel
import no.oslo.sofiesgate5.core.time.russianShort
import no.oslo.sofiesgate5.core.time.toTimeWindow
import no.oslo.sofiesgate5.data.model.CaseChoiceDef
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.CaseNodeDef
import no.oslo.sofiesgate5.data.model.DailyActionDef
import no.oslo.sofiesgate5.data.model.DialogueBeat
import no.oslo.sofiesgate5.data.model.GameState
import no.oslo.sofiesgate5.data.model.MicrosceneChoiceDef
import no.oslo.sofiesgate5.data.model.MicrosceneDef
import no.oslo.sofiesgate5.data.model.SmsReplyOption
import no.oslo.sofiesgate5.data.repository.ContentRepository
import no.oslo.sofiesgate5.data.repository.GameRepository
import no.oslo.sofiesgate5.di.AppContainer
import no.oslo.sofiesgate5.domain.ActionAvailability
import no.oslo.sofiesgate5.domain.HarryVisualState
import no.oslo.sofiesgate5.domain.HarryVisualStateResolver
import java.time.format.DateTimeFormatter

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
        val caseJustClosed: Boolean = false
    ) : ActiveSceneUi()
}

data class HomeActionUi(
    val action: DailyActionDef,
    val availability: ActionAvailability
)

data class MainUiSnapshot(
    val gameState: GameState,
    val visualState: HarryVisualState,
    val formattedClockHeader: String,
    val isNightVisual: Boolean,
    val homeActions: List<HomeActionUi>,
    val activeCaseDef: CaseDefinition?,
    val activeScene: ActiveSceneUi? = null,
    val openSmsThreadId: String? = null,
    val statusToast: String? = null
)

class GameViewModel(
    private val gameRepository: GameRepository,
    private val contentRepository: ContentRepository,
    private val visualStateResolver: HarryVisualStateResolver,
    val clock: ClockProvider
) : ViewModel() {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private val _activeScene = MutableStateFlow<ActiveSceneUi?>(null)
    private val _openSmsThreadId = MutableStateFlow<String?>(null)
    private val _statusToast = MutableStateFlow<String?>(null)
    private val _clockTick = MutableStateFlow(0L)

    private val _uiState = MutableStateFlow(buildSnapshot(gameRepository.state.value))
    val uiState: StateFlow<MainUiSnapshot> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            gameRepository.state.collect { state ->
                _uiState.value = buildSnapshot(state)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                _clockTick.value = System.currentTimeMillis()
                val synced = gameRepository.syncRealTime()
                _uiState.value = buildSnapshot(synced)
            }
        }
    }

    private fun refreshSnapshot() {
        _uiState.value = buildSnapshot(gameRepository.state.value)
    }

    private fun buildSnapshot(state: GameState): MainUiSnapshot {
        val dt = clock.nowDateTime(state.debugOffsetMillis)
        val header = "${dt.dayOfWeek.russianShort()}, ${dt.format(timeFormatter)} • ${dt.toTimeWindow().russianLabel()}"
        val visual = visualStateResolver.resolve(state)
        val bundle = contentRepository.getBundle()
        val actions = bundle.dailyEvents.actions.map { act ->
            HomeActionUi(
                action = act,
                availability = gameRepository.cooldownManager.checkAvailability(act, state)
            )
        }
        val activeCaseDef = state.activeCase?.let { contentRepository.findCaseById(it.caseId) }
        return MainUiSnapshot(
            gameState = state,
            visualState = visual,
            formattedClockHeader = header,
            isNightVisual = visual.isNightVisual,
            homeActions = actions,
            activeCaseDef = activeCaseDef,
            activeScene = _activeScene.value,
            openSmsThreadId = _openSmsThreadId.value,
            statusToast = _statusToast.value
        )
    }

    fun syncNow() {
        gameRepository.syncRealTime()
        refreshSnapshot()
    }

    fun completeOnboarding() {
        gameRepository.completeOnboarding()
        refreshSnapshot()
    }

    fun startDailyAction(actionId: String) {
        val state = gameRepository.syncRealTime()
        val bundle = contentRepository.getBundle()
        val action = bundle.dailyEvents.actions.firstOrNull { it.id == actionId } ?: return
        val avail = gameRepository.cooldownManager.checkAvailability(action, state)
        if (!avail.isAvailable) {
            _statusToast.value = avail.disabledReason ?: "Сейчас недоступно"
            refreshSnapshot()
            return
        }
        val sceneId = action.microsceneIds.firstOrNull() ?: return
        val scene = bundle.dailyEvents.microscenes.firstOrNull { it.id == sceneId } ?: return
        _activeScene.value = ActiveSceneUi.Microscene(
            actionId = action.id,
            actionTitle = action.title,
            scene = scene,
            beatIndex = 0
        )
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
            _statusToast.value = "Все доступные дела пока закрыты."
            refreshSnapshot()
            return
        }
        val caseDef = contentRepository.findCaseById(active.caseId) ?: return
        val node = caseDef.nodes.firstOrNull { it.id == active.currentNodeId } ?: return
        _activeScene.value = ActiveSceneUi.CaseScene(
            caseDef = caseDef,
            node = node,
            beatIndex = 0
        )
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
                if (current.beatIndex + 1 < current.node.beats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
                } else if (current.node.choices.isEmpty()) {
                    _activeScene.value = null
                }
            }
        }
        refreshSnapshot()
    }

    fun chooseMicrosceneOption(choice: MicrosceneChoiceDef) {
        val current = _activeScene.value as? ActiveSceneUi.Microscene ?: return
        gameRepository.applyMicrosceneChoice(current.actionId, choice)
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
                caseJustClosed = result.caseJustClosed
            )
        } else {
            _activeScene.value = null
        }
        refreshSnapshot()
    }

    fun closeScene() {
        _activeScene.value = null
        refreshSnapshot()
    }

    fun openSmsThread(threadId: String) {
        gameRepository.markThreadRead(threadId)
        _openSmsThreadId.value = threadId
        refreshSnapshot()
    }

    fun closeSmsThread() {
        _openSmsThreadId.value = null
        refreshSnapshot()
    }

    fun replyToSms(threadId: String, messageId: String, reply: SmsReplyOption) {
        gameRepository.replyToSms(threadId, messageId, reply)
        val summary = reply.effects.formatRussianSummary()
        if (summary.isNotBlank()) _statusToast.value = summary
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

    // --- Debug actions ---
    fun debugShiftHours(hours: Int) {
        gameRepository.debugShiftHours(hours)
        _statusToast.value = "Время сдвинуто на +${hours}ч"
        refreshSnapshot()
    }

    fun debugResetCooldowns() {
        gameRepository.debugResetCooldowns()
        _statusToast.value = "Кулдауны сброшены"
        refreshSnapshot()
    }

    fun debugForceStage(stage: AlcoholStage) {
        gameRepository.debugForceAlcoholStage(stage)
        _statusToast.value = "Стадия: ${stage.displayLabel}"
        refreshSnapshot()
    }

    fun debugSendTestSms() {
        gameRepository.debugSendTestSms()
        _statusToast.value = "Отправлено тестовое SMS от Иваны"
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
}

class GameViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return GameViewModel(
            gameRepository = container.gameRepository,
            contentRepository = container.contentRepository,
            visualStateResolver = container.visualStateResolver,
            clock = container.clockProvider
        ) as T
    }
}
