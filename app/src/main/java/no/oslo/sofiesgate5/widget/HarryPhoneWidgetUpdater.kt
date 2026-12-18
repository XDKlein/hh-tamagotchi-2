package no.oslo.sofiesgate5.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object HarryPhoneWidgetUpdater {
    suspend fun updateAllNow(context: Context) {
        runCatching {
            HarryPhoneWidget().updateAll(context)
        }
    }
}
