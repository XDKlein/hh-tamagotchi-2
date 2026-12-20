package no.oslo.sofiesgate5.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import no.oslo.sofiesgate5.SofiesGateApplication
import no.oslo.sofiesgate5.core.time.AlcoholStage
import no.oslo.sofiesgate5.widget.HarryPhoneWidgetUpdater

class SimulationSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SofiesGateApplication ?: return Result.success()
        val container = app.container
        val prevState = container.gameRepository.state.value
        val newState = container.gameRepository.syncRealTime()

        HarryPhoneWidgetUpdater.updateAllNow(applicationContext)

        if (!newState.onboardingCompleted) return Result.success()

        // 1. New binge crisis ready
        if (!newState.pendingCrisisId.isNullOrBlank() && newState.pendingCrisisId != prevState.pendingCrisisId) {
            val crisisTitle = container.contentRepository.getBundle(container.gameRepository.activeMode).dailyEvents.crisisChains
                .firstOrNull { it.id == newState.pendingCrisisId }?.title ?: "Кризисная ситуация"
            container.notificationHelper.postSilentVibrateNotification(
                state = newState,
                notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                title = "Запой • Требуется вмешательство",
                body = crisisTitle,
                deepLinkUri = "sofiesgate://crisis"
            )
            return Result.success()
        }

        // 2. New special event (Waaler rival / Philip / Ivana problem / follow-up)
        if (!newState.pendingSpecialEventId.isNullOrBlank() &&
            newState.pendingSpecialEventId != prevState.pendingSpecialEventId
        ) {
            val ev = container.gameRepository.getPendingSpecialEvent(newState)
            val title = when (ev?.kind?.uppercase()) {
                "RIVAL" -> "Том Воллер"
                "PROBLEM" -> "Срочный разговор"
                "DREAM" -> "Дурной сон"
                "WEEKLY_DOMESTIC" -> "Бытовая проблема"
                else -> "Событие в Осло"
            }
            container.notificationHelper.postSilentVibrateNotification(
                state = newState,
                notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                title = title,
                body = ev?.title ?: "Произошло важное событие.",
                deepLinkUri = "sofiesgate://special_event"
            )
            return Result.success()
        }

        // 3. New rehab checkpoint ready
        if (!newState.pendingRehabCheckpointId.isNullOrBlank() &&
            newState.pendingRehabCheckpointId != prevState.pendingRehabCheckpointId
        ) {
            container.notificationHelper.postSilentVibrateNotification(
                state = newState,
                notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                title = "Клиника • Этап восстановления",
                body = "Доступна сцена восстановления (${newState.rehabCheckpointsDone + 1}/3).",
                deepLinkUri = "sofiesgate://rehab"
            )
            return Result.success()
        }

        // 4. New unread SMS (pool, Waaler, or case)
        if (newState.unreadSmsCount() > prevState.unreadSmsCount()) {
            val unreadThread = newState.smsThreads.firstOrNull { thread ->
                thread.messages.any { it.isFromContact && !it.isRead }
            }
            val lastMsg = unreadThread?.messages?.lastOrNull { it.isFromContact && !it.isRead }
            if (unreadThread != null && lastMsg != null) {
                container.notificationHelper.postSilentVibrateNotification(
                    state = newState,
                    notificationId = NoirNotificationHelper.NOTIF_ID_SMS,
                    title = unreadThread.contactName,
                    body = lastMsg.text,
                    deepLinkUri = "sofiesgate://sms/${unreadThread.threadId}"
                )
                return Result.success()
            }
        }

        // 5. Overtime prompt when workday ends with unfinished case timer
        val activeCase = newState.activeCase
        if (activeCase != null &&
            activeCase.overtimePromptPending &&
            prevState.activeCase?.overtimePromptPending != true
        ) {
            container.notificationHelper.postSilentVibrateNotification(
                state = newState,
                notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                title = "Конец смены (18:00)",
                body = "Таймер дела не завершён — остаться сверхурочно или уйти домой?",
                deepLinkUri = "sofiesgate://case"
            )
            return Result.success()
        }

        // 6. Case next step unlocked after wait timer
        if (activeCase != null &&
            activeCase.pendingNodeEntry &&
            newState.alcoholStage != AlcoholStage.BINGE &&
            newState.alcoholStage != AlcoholStage.REHAB &&
            container.gameRepository.remainingCaseWaitMinutes(newState) <= 0L &&
            activeCase.notifiedReadyNodeId != activeCase.currentNodeId
        ) {
            val caseDef = container.contentRepository.findCaseById(activeCase.caseId, container.gameRepository.activeMode)
            val stageTitle = caseDef?.nodes?.firstOrNull { it.id == activeCase.currentNodeId }?.stageTitle ?: "Новый этап"
            container.gameRepository.markCaseStepReadyNotified(activeCase.currentNodeId)
            container.notificationHelper.postSilentVibrateNotification(
                state = newState,
                notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                title = "Полиция Осло • ${caseDef?.title ?: "Дело"}",
                body = "Готов следующий этап: «$stageTitle».",
                deepLinkUri = "sofiesgate://case"
            )
            return Result.success()
        }

        // 7. General critical alert
        val alert = newState.pendingAlertText
        if (!alert.isNullOrBlank() && alert != prevState.pendingAlertText) {
            container.notificationHelper.postSilentVibrateNotification(
                state = newState,
                notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                title = "Sofies gate 5",
                body = alert,
                deepLinkUri = "sofiesgate://home"
            )
        }

        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "sofies_gate_periodic_sync"
    }
}
