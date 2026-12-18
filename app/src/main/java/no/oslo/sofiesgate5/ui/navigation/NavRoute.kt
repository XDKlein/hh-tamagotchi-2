package no.oslo.sofiesgate5.ui.navigation

import android.net.Uri
import no.oslo.sofiesgate5.R

enum class BottomTab(val label: String, val iconRes: Int) {
    HARRY("Харри", R.drawable.ic_tab_harry),
    CASE("Дело", R.drawable.ic_tab_case),
    PEOPLE("Люди и SMS", R.drawable.ic_tab_people),
    JOURNAL("Журнал", R.drawable.ic_tab_journal)
}

sealed class DeepLinkTarget {
    data object Home : DeepLinkTarget()
    data object Case : DeepLinkTarget()
    data object Crisis : DeepLinkTarget()
    data object Rehab : DeepLinkTarget()
    data object SpecialEvent : DeepLinkTarget()
    data class SmsThread(val threadId: String) : DeepLinkTarget()
    data class Event(val eventId: String) : DeepLinkTarget()
}

fun parseDeepLinkUri(rawUri: String): DeepLinkTarget {
    val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return DeepLinkTarget.Home
    val host = uri.host?.lowercase() ?: return DeepLinkTarget.Home
    val segment = uri.pathSegments.firstOrNull().orEmpty()
    return when (host) {
        "sms" -> if (segment.isNotBlank()) DeepLinkTarget.SmsThread(segment) else DeepLinkTarget.Home
        "case" -> DeepLinkTarget.Case
        "crisis" -> DeepLinkTarget.Crisis
        "rehab" -> DeepLinkTarget.Rehab
        "special_event" -> DeepLinkTarget.SpecialEvent
        "event" -> if (segment.isNotBlank()) DeepLinkTarget.Event(segment) else DeepLinkTarget.Home
        else -> DeepLinkTarget.Home
    }
}
