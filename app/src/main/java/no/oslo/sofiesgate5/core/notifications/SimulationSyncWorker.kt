package no.oslo.sofiesgate5.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import no.oslo.sofiesgate5.SofiesGateApplication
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

        if (newState.onboardingCompleted) {
            val alert = newState.pendingAlertText
            if (!alert.isNullOrBlank() && alert != prevState.pendingAlertText) {
                container.notificationHelper.postSilentVibrateNotification(
                    state = newState,
                    notificationId = NoirNotificationHelper.NOTIF_ID_ALERT,
                    title = "Sofies gate 5",
                    body = alert,
                    deepLinkUri = "sofiesgate://home"
                )
            } else {
                val unreadThread = newState.smsThreads.firstOrNull { thread ->
                    thread.messages.any { it.isFromContact && !it.isRead }
                }
                val prevUnread = prevState.unreadSmsCount()
                if (unreadThread != null && newState.unreadSmsCount() > prevUnread) {
                    val lastMsg = unreadThread.messages.lastOrNull { it.isFromContact && !it.isRead }
                    if (lastMsg != null) {
                        container.notificationHelper.postSilentVibrateNotification(
                            state = newState,
                            notificationId = NoirNotificationHelper.NOTIF_ID_SMS,
                            title = unreadThread.contactName,
                            body = lastMsg.text,
                            deepLinkUri = "sofiesgate://sms/${unreadThread.threadId}"
                        )
                    }
                }
            }
        }
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "sofies_gate_periodic_sync"
    }
}
