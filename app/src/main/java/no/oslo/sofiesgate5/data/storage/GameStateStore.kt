package no.oslo.sofiesgate5.data.storage

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import no.oslo.sofiesgate5.data.model.GameState
import java.io.File

class GameStateStore(context: Context) {

    private val savesDir = File(context.filesDir, "saves").apply { mkdirs() }
    private val stateFile = File(savesDir, "gamestate.json")
    private val tempFile = File(savesDir, "gamestate.json.tmp")

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        coerceInputValues = true
    }

    @Synchronized
    fun load(): GameState? {
        if (!stateFile.exists()) return null
        return runCatching {
            json.decodeFromString<GameState>(stateFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    @Synchronized
    fun save(state: GameState) {
        val payload = json.encodeToString(state)
        tempFile.writeText(payload, Charsets.UTF_8)
        if (!tempFile.renameTo(stateFile)) {
            tempFile.copyTo(stateFile, overwrite = true)
            tempFile.delete()
        }
    }

    fun exportJson(state: GameState): String = json.encodeToString(state)

    fun importJson(raw: String): Result<GameState> = runCatching {
        json.decodeFromString<GameState>(raw)
    }
}
