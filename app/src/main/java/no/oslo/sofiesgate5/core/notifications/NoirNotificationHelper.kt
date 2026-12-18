package no.oslo.sofiesgate5.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import no.oslo.sofiesgate5.MainActivity
import no.oslo.sofiesgate5.R
import no.oslo.sofiesgate5.core.time.ClockProvider
import no.oslo.sofiesgate5.data.model.GameState

class NoirNotificationHelper(
    private val context: Context,
    private val clock: ClockProvider
) {

    fun createChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Уведомления Осло",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Входящие SMS, события расследования и кризисы Харри Холе"
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 140L, 90L, 140L)
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isInQuietHours(state: GameState): Boolean {
        if (!state.settings.quietHoursEnabled) return false
        val hour = clock.nowDateTime(state.debugOffsetMillis).hour
        val start = state.settings.quietStartHour
        val end = state.settings.quietEndHour
        return if (start > end) {
            hour >= start || hour < end
        } else {
            hour in start until end
        }
    }

    fun postSilentVibrateNotification(
        state: GameState,
        notificationId: Int,
        title: String,
        body: String,
        deepLinkUri: String = "sofiesgate://home"
    ) {
        if (!canPostNotifications() || isInQuietHours(state)) return
        createChannel()

        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(deepLinkUri)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tab_people)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setSound(null)
            .setVibrate(longArrayOf(0L, 140L, 90L, 140L))
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "sofies_gate_noir_alerts"
        const val NOTIF_ID_SMS = 1001
        const val NOTIF_ID_ALERT = 1002
    }
}
