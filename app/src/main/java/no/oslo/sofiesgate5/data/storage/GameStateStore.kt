package no.oslo.sofiesgate5.data.storage

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import no.oslo.sofiesgate5.data.model.CampaignMeta
import no.oslo.sofiesgate5.data.model.CampaignMode
import no.oslo.sofiesgate5.data.model.GameState
import java.io.File

class GameStateStore(context: Context) {

    private val savesDir = File(context.filesDir, "saves").apply { mkdirs() }
    private val metaFile = File(savesDir, "campaign_meta.json")
    private val metaTmpFile = File(savesDir, "campaign_meta.json.tmp")

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        coerceInputValues = true
    }

    private fun stateFileFor(mode: CampaignMode): File = File(savesDir, mode.saveFileName)
    private fun tempFileFor(mode: CampaignMode): File = File(savesDir, "${mode.saveFileName}.tmp")

    @Synchronized
    fun loadMeta(): CampaignMeta {
        if (!metaFile.exists()) return CampaignMeta()
        return runCatching {
            json.decodeFromString<CampaignMeta>(metaFile.readText(Charsets.UTF_8))
        }.getOrElse { CampaignMeta() }
    }

    @Synchronized
    fun saveMeta(meta: CampaignMeta) {
        val payload = json.encodeToString(meta)
        metaTmpFile.writeText(payload, Charsets.UTF_8)
        if (!metaTmpFile.renameTo(metaFile)) {
            metaTmpFile.copyTo(metaFile, overwrite = true)
            metaTmpFile.delete()
        }
    }

    @Synchronized
    fun load(mode: CampaignMode = CampaignMode.MAIN): GameState? {
        val file = stateFileFor(mode)
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<GameState>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    @Synchronized
    fun save(state: GameState, mode: CampaignMode = CampaignMode.MAIN) {
        val file = stateFileFor(mode)
        val tmp = tempFileFor(mode)
        val payload = json.encodeToString(state)
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    @Synchronized
    fun deleteSave(mode: CampaignMode) {
        stateFileFor(mode).delete()
    }

    fun exportJson(state: GameState): String = json.encodeToString(state)

    fun importJson(raw: String): Result<GameState> = runCatching {
        json.decodeFromString<GameState>(raw)
    }
}
