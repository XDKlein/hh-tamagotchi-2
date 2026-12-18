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
import no.oslo.sofiesgate5.core.assets.AssetResolver
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.core.time.russianLabel
import no.oslo.sofiesgate5.core.time.russianShort
import no.oslo.sofiesgate5.core.time.toTimeWindow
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
import no.oslo.sofiesgate5.data.repository.ContentRepository
import no.oslo.sofiesgate5.data.repository.GameRepository
import no.oslo.sofiesgate5.data.storage.CustomAssetKind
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
        val beatIndex: Int = 0,
        val resolvedBeat: DialogueBeat? = null,
        val statSummary: String? = null,
        val checkBanner: String? = null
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
    val caseNextStepWaitMinutes: Long,
    val caseTimerFrozen: Boolean,
    val caseOvertimePromptPending: Boolean,
    val caseWaitingReason: String,
    val isCaseStepReadyToOpen: Boolean,
    val nextAvailableCaseTitle: String?,
    val totalCasesAvailable: Int,
    val customCounts: CustomContentCounts,
    val assetVersion: Int,
    val bingeStatus: BingeStatusInfo?,
    val rehabStatus: RehabStatusInfo?,
    val pendingSpecialEvent: SpecialEventDef?,
    val outgoingSmsTemplates: List<OutgoingSmsTemplateDef>,
    val activeScene: ActiveSceneUi? = null,
    val openSmsThreadId: String? = null,
    val statusToast: String? = null
)

class GameViewModel(
    private val gameRepository: GameRepository,
    private val contentRepository: ContentRepository,
    private val customContentManager: CustomContentManager,
    private val assetResolver: AssetResolver,
    private val visualStateResolver: HarryVisualStateResolver,
    val clock: ClockProvider
) : ViewModel() {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val lastMicrosceneByAction = mutableMapOf<String, String>()

    private val _activeScene = MutableStateFlow<ActiveSceneUi?>(null)
    private val _openSmsThreadId = MutableStateFlow<String?>(null)
    private val _statusToast = MutableStateFlow<String?>(null)
    private val _assetVersion = MutableStateFlow(0)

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
        val caseWaitMinutes = gameRepository.remainingCaseWaitMinutes(state)
        val caseTimerFrozen = state.activeCase?.timerFrozen == true && caseWaitMinutes > 0L
        val caseOvertimePrompt = state.activeCase?.overtimePromptPending == true && caseWaitMinutes > 0L
        val caseWaitReason = state.activeCase?.waitingReason.orEmpty()
        val isCaseStepReady = state.activeCase?.pendingNodeEntry == true && caseWaitMinutes <= 0L

        val closedIds = state.closedCases.map { it.caseId }.toSet()
        val nextUnplayed = if (state.activeCase == null) contentRepository.nextUnplayedCase(closedIds) else null
        val bingeStatus = if (state.alcoholStage == AlcoholStage.BINGE) {
            gameRepository.getBingeStatus(state)
        } else null
        val rehabStatus = if (state.alcoholStage == AlcoholStage.REHAB) {
            gameRepository.getRehabStatus(state)
        } else null
        val pendingSpecial = gameRepository.getPendingSpecialEvent(state)

        return MainUiSnapshot(
            gameState = state,
            visualState = visual,
            formattedClockHeader = header,
            isNightVisual = visual.isNightVisual,
            homeActions = actions,
            activeCaseDef = activeCaseDef,
            caseNextStepWaitMinutes = caseWaitMinutes,
            caseTimerFrozen = caseTimerFrozen,
            caseOvertimePromptPending = caseOvertimePrompt,
            caseWaitingReason = caseWaitReason,
            isCaseStepReadyToOpen = isCaseStepReady,
            nextAvailableCaseTitle = nextUnplayed?.title,
            totalCasesAvailable = bundle.cases.size,
            customCounts = customContentManager.getCounts(),
            assetVersion = _assetVersion.value,
            bingeStatus = bingeStatus,
            rehabStatus = rehabStatus,
            pendingSpecialEvent = pendingSpecial,
            outgoingSmsTemplates = bundle.dailyEvents.outgoingSmsTemplates,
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

    fun approveOvertime() {
        gameRepository.approveOvertimeToday()
        _statusToast.value = "Харри остался сверхурочно: Бодрость -10, Стресс +12, Ивана -6."
        refreshSnapshot()
    }

    fun declineOvertime() {
        gameRepository.declineOvertimeToday()
        _statusToast.value = "Таймер дела заморожен до начала следующего рабочего дня (09:00)."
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
        _activeScene.value = ActiveSceneUi.SpecialEventScene(event = ev, beatIndex = 0)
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
            _statusToast.value = "Все доступные дела закрыты. Импортируй новое дело (.json)!"
            refreshSnapshot()
            return
        }
        val caseDef = contentRepository.findCaseById(active.caseId) ?: run {
            _statusToast.value = "Файл активного дела не найден."
            refreshSnapshot()
            return
        }

        val entryResult = gameRepository.openOrEnterCurrentCaseNode()
        if (entryResult.nextNode == null && entryResult.waitMinutes > 0) {
            val suffix = if (entryResult.timerFrozen) " (заморожен до 09:00 или сверхурочной)" else ""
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
            val title = contentRepository.findCaseById(afterState.activeCase.caseId)?.title ?: ""
            _statusToast.value = "Открыто новое дело: «$title»"
            openActiveCaseScene()
        } else {
            _statusToast.value = "Нет новых нераскрытых дел — можно импортировать свой .json."
            refreshSnapshot()
        }
    }

    fun importCustomJson(uri: Uri, kind: CustomContentKind) {
        val report = customContentManager.importFromUri(uri, kind)
        if (report.success) {
            contentRepository.invalidateCache()
            contentRepository.getBundle(forceReload = true)
            gameRepository.syncRealTime()
        }
        _statusToast.value = report.message
        refreshSnapshot()
    }

    fun saveCustomEventJsonText(rawJson: String): Boolean {
        val report = customContentManager.importRawJsonText(rawJson, CustomContentKind.DAILY_EVENTS)
        if (report.success) {
            contentRepository.invalidateCache()
            contentRepository.getBundle(forceReload = true)
            gameRepository.syncRealTime()
        }
        _statusToast.value = report.message
        refreshSnapshot()
        return report.success
    }

    fun importCustomImageAsset(uri: Uri, assetKey: String, kind: CustomAssetKind) {
        val report = customContentManager.importImageAsset(uri, assetKey, kind)
        if (report.success) {
            assetResolver.clearBitmapCache()
            _assetVersion.value += 1
        }
        _statusToast.value = report.message
        refreshSnapshot()
    }

    fun clearCustomContent() {
        val count = customContentManager.clearAllCustomContent()
        contentRepository.invalidateCache()
        contentRepository.getBundle(forceReload = true)
        assetResolver.clearBitmapCache()
        _assetVersion.value += 1
        _statusToast.value = if (count > 0) "Удалено пользовательских файлов: $count." else "Пользовательских файлов нет."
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
            _statusToast.value = "Сохранение успешно загружено."
        } else {
            _statusToast.value = "Повреждённый или неверный файл сохранения: ${imported.exceptionOrNull()?.localizedMessage ?: "ошибка JSON"}."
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
                if (current.resolvedBeat != null) {
                    _activeScene.value = null
                } else if (current.beatIndex + 1 < current.event.beats.size) {
                    _activeScene.value = current.copy(beatIndex = current.beatIndex + 1)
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
                caseJustClosed = result.caseJustClosed,
                statSummary = result.appliedEffectsSummary.ifBlank { null }
            )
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
        val banner = if (choice.check != null) {
            if (outcome.checkPassed) "Проверка пройдена." else "Не повезло — ситуация пошла хуже."
        } else null
        if (outcome.followUpBeat != null) {
            _activeScene.value = current.copy(
                resolvedBeat = outcome.followUpBeat,
                statSummary = outcome.statSummary.ifBlank { null },
                checkBanner = banner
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
        gameRepository.sendOutgoingSms(template)
        val summary = template.effects.formatRussianSummary()
        _statusToast.value = when {
            !template.triggersEventId.isNullOrBlank() -> "Сообщение отправлено. Запланировано событие!"
            summary.isNotBlank() -> summary
            else -> "Сообщение отправлено."
        }
        refreshSnapshot()
    }

    fun replyToSms(threadId: String, messageId: String, reply: SmsReplyOption) {
        gameRepository.replyToSms(threadId, messageId, reply)
        val summary = reply.effects.formatRussianSummary()
        _statusToast.value = when {
            reply.createsInvitation != null -> "Договорённость записана: не забудь выполнить вовремя."
            !reply.triggersEventId.isNullOrBlank() -> "Ответ отправлен — скоро появится событие."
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

    // --- Debug actions ---
    fun debugShiftHours(hours: Int) {
        gameRepository.debugShiftHours(hours)
        _statusToast.value = "Время сдвинуто на +${hours}ч"
        refreshSnapshot()
    }

    fun debugResetCooldowns() {
        gameRepository.debugResetCooldowns()
        _statusToast.value = "Кулдауны, лимиты SMS и таймер дела сброшены"
        refreshSnapshot()
    }

    fun debugForceStage(stage: AlcoholStage) {
        gameRepository.debugForceAlcoholStage(stage)
        _statusToast.value = "Стадия: ${stage.displayLabel}"
        refreshSnapshot()
    }

    fun debugSendTestSms() {
        gameRepository.debugTriggerPoolSms()
        _statusToast.value = "Запущен триггер входящего SMS из пула"
        refreshSnapshot()
    }

    fun debugTriggerSpecialEvent(kind: String) {
        gameRepository.debugTriggerSpecialEvent(kind)
        _statusToast.value = if (kind == "RIVAL") "Событие Воллера поставлено в очередь" else "Проблемный ивент поставлен в очередь"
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
            assetResolver = container.assetResolver,
            visualStateResolver = container.visualStateResolver,
            clock = container.clockProvider
        ) as T
    }
}
