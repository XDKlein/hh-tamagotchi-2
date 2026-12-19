package no.oslo.sofiesgate5.data.repository

import android.content.Context
import kotlinx.serialization.json.Json
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.DailyEventsPack
import no.oslo.sofiesgate5.data.model.MessagesPoolPack
import no.oslo.sofiesgate5.data.model.PoolMessageDef
import no.oslo.sofiesgate5.data.model.ThoughtDef
import no.oslo.sofiesgate5.data.model.ThoughtsPack
import java.io.File

data class LoadedContentBundle(
    val dailyEvents: DailyEventsPack,
    val cases: List<CaseDefinition>,
    val poolMessages: List<PoolMessageDef>,
    val thoughts: List<ThoughtDef>
)

class ContentRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val customRoot = File(context.filesDir, "custom_content").apply { mkdirs() }
    private val customCasesDir = File(customRoot, "cases").apply { mkdirs() }
    private val customEventsDir = File(customRoot, "events").apply { mkdirs() }
    private val customMessagesDir = File(customRoot, "messages").apply { mkdirs() }
    private val customThoughtsDir = File(customRoot, "thoughts").apply { mkdirs() }

    @Volatile
    private var cached: LoadedContentBundle? = null

    fun getBundle(forceReload: Boolean = false): LoadedContentBundle {
        if (!forceReload) {
            cached?.let { return it }
        }
        val daily = loadDailyEvents()
        val cases = loadCases()
        val messages = loadPoolMessages()
        val thoughts = loadThoughts()
        return LoadedContentBundle(daily, cases, messages, thoughts).also { cached = it }
    }

    fun invalidateCache() {
        cached = null
    }

    fun findCaseById(caseId: String): CaseDefinition? =
        getBundle().cases.firstOrNull { it.id == caseId }

    fun nextUnplayedCase(closedCaseIds: Set<String>): CaseDefinition? =
        getBundle().cases.sortedBy { it.order }.firstOrNull { it.id !in closedCaseIds }

    private fun loadDailyEvents(): DailyEventsPack {
        val rawBase = runCatching {
            val raw = context.assets.open("content/daily_events.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<DailyEventsPack>(raw)
        }.getOrElse { DailyEventsPack() }

        val builtInSpecials = (
            rawBase.specialEvents.map { it.copy(isCustom = false) } +
                rawBase.weeklyDomesticEvents.map { it.copy(kind = "WEEKLY_DOMESTIC", isCustom = false) }
            ).distinctBy { it.id }

        val base = rawBase.copy(
            specialEvents = builtInSpecials,
            weeklyDomesticEvents = emptyList()
        )

        val extraPacks = customEventsDir.listFiles { f -> f.extension.equals("json", true) }
            .orEmpty()
            .mapNotNull { file ->
                runCatching { json.decodeFromString<DailyEventsPack>(file.readText(Charsets.UTF_8)) }.getOrNull()
            }

        if (extraPacks.isEmpty()) return base

        val mergedActionsMap = base.actions.associateBy { it.id }.toMutableMap()
        for (extraAct in extraPacks.flatMap { it.actions }) {
            val existing = mergedActionsMap[extraAct.id]
            if (existing != null) {
                mergedActionsMap[extraAct.id] = existing.copy(
                    microsceneIds = (existing.microsceneIds + extraAct.microsceneIds).distinct()
                )
            } else {
                mergedActionsMap[extraAct.id] = extraAct
            }
        }

        val customSpecials = extraPacks.flatMap { pack ->
            pack.specialEvents.map { it.copy(isCustom = true) } +
                pack.weeklyDomesticEvents.map { it.copy(kind = "WEEKLY_DOMESTIC", isCustom = true) }
        }

        return base.copy(
            actions = mergedActionsMap.values.toList(),
            microscenes = (extraPacks.flatMap { it.microscenes } + base.microscenes).distinctBy { it.id },
            crisisChains = (base.crisisChains + extraPacks.flatMap { it.crisisChains }).distinctBy { it.id },
            rehabCheckpoints = (base.rehabCheckpoints + extraPacks.flatMap { it.rehabCheckpoints }).distinctBy { it.id },
            specialEvents = (customSpecials + base.specialEvents).distinctBy { it.id },
            outgoingSmsTemplates = (extraPacks.flatMap { it.outgoingSmsTemplates } + base.outgoingSmsTemplates).distinctBy { it.id }
        )
    }

    private fun loadCases(): List<CaseDefinition> {
        val assetCases = runCatching {
            context.assets.list("content/cases").orEmpty()
                .filter { it.endsWith(".json", ignoreCase = true) }
                .mapNotNull { fileName ->
                    runCatching {
                        val raw = context.assets.open("content/cases/$fileName").bufferedReader(Charsets.UTF_8).use { it.readText() }
                        json.decodeFromString<CaseDefinition>(raw)
                    }.getOrNull()
                }
        }.getOrDefault(emptyList())

        val customCases = customCasesDir.listFiles { f -> f.extension.equals("json", true) }
            .orEmpty()
            .mapNotNull { file ->
                runCatching { json.decodeFromString<CaseDefinition>(file.readText(Charsets.UTF_8)) }.getOrNull()
            }

        return (assetCases + customCases)
            .associateBy { it.id }
            .values
            .sortedBy { it.order }
    }

    private fun loadPoolMessages(): List<PoolMessageDef> {
        val base = runCatching {
            val raw = context.assets.open("content/messages_pool.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<MessagesPoolPack>(raw).messages.map { it.copy(isCustom = false) }
        }.getOrDefault(emptyList())

        val custom = customMessagesDir.listFiles { f -> f.extension.equals("json", true) }
            .orEmpty()
            .flatMap { file ->
                runCatching {
                    json.decodeFromString<MessagesPoolPack>(file.readText(Charsets.UTF_8)).messages
                        .map { it.copy(isCustom = true) }
                }.getOrDefault(emptyList())
            }

        return (custom + base).distinctBy { it.id }
    }

    private fun loadThoughts(): List<ThoughtDef> {
        val base = runCatching {
            val raw = context.assets.open("content/thoughts_pool.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<ThoughtsPack>(raw).thoughts.map { it.copy(isCustom = false) }
        }.getOrDefault(emptyList())

        val custom = customThoughtsDir.listFiles { f -> f.extension.equals("json", true) }
            .orEmpty()
            .flatMap { file ->
                runCatching {
                    json.decodeFromString<ThoughtsPack>(file.readText(Charsets.UTF_8)).thoughts
                        .map { it.copy(isCustom = true) }
                }.getOrDefault(emptyList())
            }

        return (custom + base).distinctBy { it.id }
    }
}
