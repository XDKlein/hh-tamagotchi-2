package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class CampaignMode(
    val id: String,
    val title: String,
    val saveFileName: String,
    val assetPrefix: String,
    val customSubDir: String
) {
    MAIN(
        id = "main",
        title = "Sofies gate 5",
        saveFileName = "gamestate.json",
        assetPrefix = "content",
        customSubDir = "custom_content"
    ),
    DLC_JUSTICE(
        id = "dlc_justice",
        title = "DLC: Справедливость",
        saveFileName = "gamestate_dlc_justice.json",
        assetPrefix = "content/dlc/justice",
        customSubDir = "custom_content/dlc_justice"
    )
}

@Serializable
data class CampaignMeta(
    val activeCampaign: CampaignMode = CampaignMode.MAIN,
    val dlcJusticeStarted: Boolean = false,
    val dlcJusticeCompleted: Boolean = false,
    val dlcJusticeCompletedAtMillis: Long = 0L
)
