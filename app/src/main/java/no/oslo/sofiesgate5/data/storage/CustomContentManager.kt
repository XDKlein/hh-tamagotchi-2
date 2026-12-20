package no.oslo.sofiesgate5.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.DailyEventsPack
import no.oslo.sofiesgate5.data.model.MessagesPoolPack
import no.oslo.sofiesgate5.data.model.SpecialEventDef
import no.oslo.sofiesgate5.data.model.ThoughtDef
import no.oslo.sofiesgate5.data.model.ThoughtsPack
import java.io.File

enum class CustomContentKind(
    val expectedContentType: String,
    val subDirName: String,
    val russianLabel: String
) {
    CASE("case", "cases", "детективное дело"),
    DAILY_EVENTS("daily_events", "events", "пак ивентов / бытовых проблем"),
    MESSAGES_POOL("messages_pool", "messages", "пак SMS-сообщений"),
    THOUGHTS("thoughts", "thoughts", "пак мыслей Харри")
}

data class CustomImportReport(
    val success: Boolean,
    val message: String,
    val importedId: String? = null
)

data class CustomContentCounts(
    val casesCount: Int = 0,
    val eventsPacksCount: Int = 0,
    val customSpecialEventsCount: Int = 0,
    val customWeeklyDomesticCount: Int = 0,
    val messagePacksCount: Int = 0,
    val customThoughtsCount: Int = 0
) {
    val total: Int get() = casesCount + eventsPacksCount + messagePacksCount + customThoughtsCount
}

class CustomContentManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    private fun rootFor(mode: no.oslo.sofiesgate5.data.model.CampaignMode): File =
        File(context.filesDir, mode.customSubDir).apply { mkdirs() }

    private fun dirFor(
        kind: CustomContentKind,
        mode: no.oslo.sofiesgate5.data.model.CampaignMode = no.oslo.sofiesgate5.data.model.CampaignMode.MAIN
    ): File = File(rootFor(mode), kind.subDirName).apply { mkdirs() }

    private fun userThoughtsFile(): File = File(dirFor(CustomContentKind.THOUGHTS), USER_THOUGHTS_FILENAME)

    fun loadUserThoughts(): List<ThoughtDef> {
        val file = userThoughtsFile()
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<ThoughtsPack>(file.readText(Charsets.UTF_8)).thoughts
                .map { it.copy(isCustom = true) }
        }.getOrDefault(emptyList())
    }

    fun addUserThought(rawText: String, moodCode: String): CustomImportReport {
        val text = rawText.trim()
        if (text.length < 3) {
            return CustomImportReport(false, "Мысль слишком короткая (минимум 3 символа).")
        }
        if (text.length > 260) {
            return CustomImportReport(false, "Мысль слишком длинная (максимум 260 символов).")
        }
        val cleanMood = moodCode.trim().uppercase().ifBlank { "ANY" }
        val existing = loadUserThoughts()
        val id = "user_th_${System.currentTimeMillis()}"
        val newThought = ThoughtDef(id = id, text = text, mood = cleanMood, isCustom = true)
        val pack = ThoughtsPack(
            schemaVersion = 1,
            contentType = "thoughts",
            packId = "user_thoughts",
            packTitle = "Пользовательские мысли Харри",
            thoughts = listOf(newThought) + existing
        )
        val saved = writeAtomicallyRawFile(userThoughtsFile(), json.encodeToString(pack))
        return if (saved) {
            CustomImportReport(true, "Мысль добавлена в пул Харри.", importedId = id)
        } else {
            CustomImportReport(false, "Не удалось сохранить мысль во внутреннее хранилище.")
        }
    }

    fun deleteUserThought(thoughtId: String): Boolean {
        val existing = loadUserThoughts()
        val updated = existing.filterNot { it.id == thoughtId }
        if (updated.size == existing.size) return false
        val pack = ThoughtsPack(
            schemaVersion = 1,
            contentType = "thoughts",
            packId = "user_thoughts",
            packTitle = "Пользовательские мысли Харри",
            thoughts = updated
        )
        return writeAtomicallyRawFile(userThoughtsFile(), json.encodeToString(pack))
    }

    fun getCounts(): CustomContentCounts {
        val eventFiles = listJsonFiles(CustomContentKind.DAILY_EVENTS)
        var customSpecials = 0
        var customWeekly = 0
        for (file in eventFiles) {
            runCatching { json.decodeFromString<DailyEventsPack>(file.readText(Charsets.UTF_8)) }.getOrNull()?.let { pack ->
                val allEvs = pack.specialEvents + pack.weeklyDomesticEvents.map { it.copy(kind = "WEEKLY_DOMESTIC") }
                customSpecials += allEvs.size
                customWeekly += allEvs.count { it.kind.equals("WEEKLY_DOMESTIC", ignoreCase = true) }
            }
        }
        val allCustomThoughts = listJsonFiles(CustomContentKind.THOUGHTS).sumOf { file ->
            runCatching { json.decodeFromString<ThoughtsPack>(file.readText(Charsets.UTF_8)).thoughts.size }.getOrDefault(0)
        }
        return CustomContentCounts(
            casesCount = listJsonFiles(CustomContentKind.CASE).size,
            eventsPacksCount = eventFiles.size,
            customSpecialEventsCount = customSpecials,
            customWeeklyDomesticCount = customWeekly,
            messagePacksCount = listJsonFiles(CustomContentKind.MESSAGES_POOL).size,
            customThoughtsCount = allCustomThoughts
        )
    }

    fun listJsonFiles(kind: CustomContentKind): List<File> =
        dirFor(kind).listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedBy { it.name }

    fun listJsonFiles(kind: CustomContentKind, mode: no.oslo.sofiesgate5.data.model.CampaignMode): List<File> =
        dirFor(kind, mode).listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedBy { it.name }

    fun getDlcCustomFilesCount(mode: no.oslo.sofiesgate5.data.model.CampaignMode = no.oslo.sofiesgate5.data.model.CampaignMode.DLC_JUSTICE): Int =
        CustomContentKind.entries.sumOf { listJsonFiles(it, mode).size }

    fun clearAllCustomContent(): Int {
        var removed = 0
        for (mode in no.oslo.sofiesgate5.data.model.CampaignMode.entries) {
            for (kind in CustomContentKind.entries) {
                listJsonFiles(kind, mode).forEach { file ->
                    if (file.delete()) removed++
                }
            }
        }
        return removed
    }

    fun importRawJsonText(
        raw: String,
        expectedKind: CustomContentKind,
        mode: no.oslo.sofiesgate5.data.model.CampaignMode = no.oslo.sofiesgate5.data.model.CampaignMode.MAIN
    ): CustomImportReport {
        if (raw.isBlank()) {
            return CustomImportReport(false, "Текст JSON пуст.")
        }
        if (raw.length > MAX_JSON_CHARS) {
            return CustomImportReport(false, "Файл слишком большой (максимум 2 МБ).")
        }

        val rootObj = runCatching {
            json.parseToJsonElement(raw) as? JsonObject
        }.getOrElse { err ->
            return CustomImportReport(false, "Синтаксическая ошибка JSON: ${err.localizedMessage ?: "некорректный формат"}.")
        } ?: return CustomImportReport(false, "Корень JSON должен быть объектом { ... }.")

        val actualType = rootObj["contentType"]?.jsonPrimitive?.contentOrNull
        if (actualType != expectedKind.expectedContentType) {
            return CustomImportReport(
                false,
                "Ожидался тип «${expectedKind.expectedContentType}» (${expectedKind.russianLabel}), но указан «${actualType ?: "не задан"}»."
            )
        }

        return when (expectedKind) {
            CustomContentKind.CASE -> validateAndStoreCase(raw, mode)
            CustomContentKind.DAILY_EVENTS -> validateAndStoreDailyEvents(raw, mode)
            CustomContentKind.MESSAGES_POOL -> validateAndStoreMessagesPool(raw, mode)
            CustomContentKind.THOUGHTS -> validateAndStoreThoughtsPack(raw, mode)
        }
    }

    fun importFromUri(
        uri: Uri,
        expectedKind: CustomContentKind,
        mode: no.oslo.sofiesgate5.data.model.CampaignMode = no.oslo.sofiesgate5.data.model.CampaignMode.MAIN
    ): CustomImportReport {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrElse { err ->
            return CustomImportReport(false, "Не удалось прочитать файл: ${err.localizedMessage ?: "ошибка доступа"}.")
        }
        if (raw.isNullOrBlank()) {
            return CustomImportReport(false, "Выбранный файл пуст.")
        }
        return importRawJsonText(raw, expectedKind, mode)
    }

    private fun validateAndStoreCase(raw: String, mode: no.oslo.sofiesgate5.data.model.CampaignMode): CustomImportReport {
        val parsed = runCatching { json.decodeFromString<CaseDefinition>(raw) }.getOrElse { err ->
            return CustomImportReport(false, "Ошибка схемы дела: ${err.localizedMessage ?: "проверьте поля JSON"}.")
        }
        if (parsed.id.isBlank() || parsed.title.isBlank()) {
            return CustomImportReport(false, "У дела должны быть заполнены поля id и title.")
        }
        if (parsed.nodes.isEmpty()) {
            return CustomImportReport(false, "В деле нет ни одного сюжетного узла (nodes).")
        }
        val nodeIds = parsed.nodes.map { it.id }.toSet()
        if (parsed.entryNodeId !in nodeIds) {
            return CustomImportReport(false, "Стартовый узел entryNodeId «${parsed.entryNodeId}» отсутствует в nodes.")
        }
        for (node in parsed.nodes) {
            if (node.beats.isEmpty()) {
                return CustomImportReport(false, "В узле «${node.id}» отсутствует массив реплик beats.")
            }
            for (choice in node.choices) {
                if (choice.nextNodeId !in nodeIds) {
                    return CustomImportReport(false, "В узле «${node.id}» выбор «${choice.id}» ведёт на несуществующий узел «${choice.nextNodeId}».")
                }
                if (!choice.failNodeId.isNullOrBlank() && choice.failNodeId !in nodeIds) {
                    return CustomImportReport(false, "В узле «${node.id}» failNodeId «${choice.failNodeId}» не найден в nodes.")
                }
                if (!choice.insightProcNodeId.isNullOrBlank() && choice.insightProcNodeId !in nodeIds) {
                    return CustomImportReport(false, "В узле «${node.id}» insightProcNodeId «${choice.insightProcNodeId}» не найден в nodes.")
                }
            }
        }

        val savedFile = writeAtomically(CustomContentKind.CASE, parsed.id, raw, mode)
            ?: return CustomImportReport(false, "Не удалось сохранить файл во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Дело «${parsed.title}» импортировано (${savedFile.name}).",
            importedId = parsed.id
        )
    }

    private fun validateSpecialEvent(ev: SpecialEventDef): String? {
        if (ev.id.isBlank() || ev.title.isBlank()) {
            return "У ивента должны быть заполнены id и title."
        }
        if (ev.nodes.isNotEmpty()) {
            val nodeIds = ev.nodes.map { it.id }.toSet()
            if (ev.entryNodeId.isNullOrBlank() || ev.entryNodeId !in nodeIds) {
                return "В ивенте «${ev.id}» стартовый узел entryNodeId не найден в nodes."
            }
            for (node in ev.nodes) {
                if (node.beats.isEmpty()) {
                    return "В ивенте «${ev.id}» узел «${node.id}» не содержит реплик beats."
                }
                for (ch in node.choices) {
                    if (!ch.nextNodeId.isNullOrBlank() && ch.nextNodeId !in nodeIds) {
                        return "В ивенте «${ev.id}» выбор «${ch.id}» ведёт на несуществующий узел «${ch.nextNodeId}»."
                    }
                    if (!ch.failNodeId.isNullOrBlank() && ch.failNodeId !in nodeIds) {
                        return "В ивенте «${ev.id}» failNodeId «${ch.failNodeId}» не найден в nodes."
                    }
                }
            }
        } else if (ev.beats.isEmpty() || ev.choices.isEmpty()) {
            return "В ивенте «${ev.id}» задайте либо nodes+entryNodeId, либо beats+choices."
        }
        return null
    }

    private fun validateAndStoreDailyEvents(raw: String, mode: no.oslo.sofiesgate5.data.model.CampaignMode): CustomImportReport {
        val parsed = runCatching { json.decodeFromString<DailyEventsPack>(raw) }.getOrElse { err ->
            return CustomImportReport(false, "Ошибка схемы событий: ${err.localizedMessage ?: "проверьте поля JSON"}.")
        }
        if (parsed.packId.isBlank()) {
            return CustomImportReport(false, "У пака событий должен быть указан packId.")
        }
        val allEvents = parsed.specialEvents + parsed.weeklyDomesticEvents
        for (ev in allEvents) {
            validateSpecialEvent(ev)?.let { errMsg ->
                return CustomImportReport(false, errMsg)
            }
        }
        val totalItems = parsed.actions.size + parsed.microscenes.size + parsed.crisisChains.size +
            parsed.rehabCheckpoints.size + allEvents.size + parsed.outgoingSmsTemplates.size
        if (totalItems == 0) {
            return CustomImportReport(false, "Пак пуст — добавьте specialEvents, weeklyDomesticEvents или microscenes.")
        }

        val savedFile = writeAtomically(CustomContentKind.DAILY_EVENTS, parsed.packId, raw, mode)
            ?: return CustomImportReport(false, "Не удалось сохранить пак событий во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Пак «${parsed.packId}» сохранён (ивентов: ${allEvents.size}, микросцен: ${parsed.microscenes.size}).",
            importedId = parsed.packId
        )
    }

    private fun validateAndStoreMessagesPool(raw: String, mode: no.oslo.sofiesgate5.data.model.CampaignMode): CustomImportReport {
        val parsed = runCatching { json.decodeFromString<MessagesPoolPack>(raw) }.getOrElse { err ->
            return CustomImportReport(false, "Ошибка схемы пака SMS: ${err.localizedMessage ?: "проверьте поля JSON"}.")
        }
        if (parsed.packId.isBlank()) {
            return CustomImportReport(false, "У пака сообщений должен быть указан packId.")
        }
        if (parsed.messages.isEmpty()) {
            return CustomImportReport(false, "В паке сообщений пустой массив messages.")
        }
        for (msg in parsed.messages) {
            if (msg.id.isBlank() || msg.threadId.isBlank() || msg.senderId.isBlank() || msg.text.isBlank()) {
                return CustomImportReport(false, "Одно из сообщений в паке имеет пустые поля (id/threadId/senderId/text).")
            }
        }

        val savedFile = writeAtomically(CustomContentKind.MESSAGES_POOL, parsed.packId, raw, mode)
            ?: return CustomImportReport(false, "Не удалось сохранить пак SMS во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Пак SMS «${parsed.packTitle.ifBlank { parsed.packId }}» импортирован (сообщений: ${parsed.messages.size}).",
            importedId = parsed.packId
        )
    }

    private fun validateAndStoreThoughtsPack(raw: String, mode: no.oslo.sofiesgate5.data.model.CampaignMode): CustomImportReport {
        val parsed = runCatching { json.decodeFromString<ThoughtsPack>(raw) }.getOrElse { err ->
            return CustomImportReport(false, "Ошибка схемы пака мыслей: ${err.localizedMessage ?: "проверьте поля JSON"}.")
        }
        if (parsed.packId.isBlank()) {
            return CustomImportReport(false, "У пака мыслей должен быть указан packId.")
        }
        val validThoughts = parsed.thoughts.filter { it.text.isNotBlank() }
        if (validThoughts.isEmpty()) {
            return CustomImportReport(false, "В паке мыслей нет ни одной непустой фразы.")
        }
        val savedFile = writeAtomically(CustomContentKind.THOUGHTS, parsed.packId, raw, mode)
            ?: return CustomImportReport(false, "Не удалось сохранить пак мыслей во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Пак мыслей «${parsed.packTitle.ifBlank { parsed.packId }}» импортирован (${validThoughts.size} шт.).",
            importedId = parsed.packId
        )
    }

    private fun writeAtomically(
        kind: CustomContentKind,
        rawId: String,
        payload: String,
        mode: no.oslo.sofiesgate5.data.model.CampaignMode
    ): File? {
        val safeName = rawId.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "custom_${System.currentTimeMillis()}" }
        val target = File(dirFor(kind, mode), "$safeName.json")
        return if (writeAtomicallyRawFile(target, payload)) target else null
    }

    private fun writeAtomicallyRawFile(target: File, payload: String): Boolean {
        return runCatching {
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.isSuccess
    }

    companion object {
        private const val MAX_JSON_CHARS = 2_000_000
        private const val USER_THOUGHTS_FILENAME = "user_thoughts.json"

        val SAMPLE_CUSTOM_EVENT_JSON: String = """{
  "schemaVersion": 1,
  "contentType": "daily_events",
  "packId": "my_custom_branching_event",
  "weeklyDomesticEvents": [
    {
      "id": "ev_custom_weekly_power",
      "title": "Выбило пробки на Софиес гате",
      "kind": "WEEKLY_DOMESTIC",
      "priority": 80,
      "cooldownHours": 144,
      "background": "bg_apt_evening",
      "entryNodeId": "st_1",
      "triggers": {
        "alcoholStages": ["SOBER", "DRINKING"],
        "chance": 0.8
      },
      "nodes": [
        {
          "id": "st_1",
          "stageTitle": "Темнота в квартире",
          "beats": [
            {
              "speakerId": "harry",
              "emotion": "angry",
              "text": "Свет гаснет со щелчком. Холодильник замолкает, а щиток в подъезде заперт на старый замок."
            }
          ],
          "choices": [
            {
              "id": "c_fix",
              "text": "Вскрыть щиток отвёрткой и проверить пробки (Бодрость ≥ 40)",
              "check": { "stat": "energy", "operator": "GTE", "threshold": 40 },
              "effects": { "energy": -6 },
              "nextNodeId": "st_win",
              "failNodeId": "st_lose"
            },
            {
              "id": "c_call",
              "text": "Позвонить электрику и подождать в темноте",
              "effects": { "stress": 4, "energy": -4 },
              "nextNodeId": "st_part"
            }
          ]
        },
        {
          "id": "st_win",
          "stageTitle": "Свет вернулся",
          "endingType": "VICTORY",
          "endingSummary": "Харри сам нашёл сгоревший предохранитель и вернул электричество без лишней суеты.",
          "endingEffects": { "stress": -6, "health": 2 },
          "logText": "Бытовая победа: Харри починил электричество на Софиес гате.",
          "beats": [
            {
              "speakerId": "harry",
              "emotion": "normal",
              "text": "Лампа в прихожей мигнула и загорелась ровно. Хоть что-то в этом доме ещё поддаётся контролю."
            }
          ]
        },
        {
          "id": "st_part",
          "stageTitle": "Заплатка до утра",
          "endingType": "PARTIAL",
          "endingSummary": "Электрик приехал поздно и взял втридорога, но хотя бы не пришлось мёрзнуть.",
          "endingEffects": { "stress": 4 },
          "logText": "Харри вызвал электрика и потерял половину вечера.",
          "beats": [
            {
              "speakerId": "harry",
              "emotion": "sad",
              "text": "Счёт оставил неприятный осадок, зато в квартире снова светло."
            }
          ]
        },
        {
          "id": "st_lose",
          "stageTitle": "Короткое замыкание",
          "endingType": "DEFEAT",
          "endingSummary": "Искра обожгла ладонь, а щиток выгорел окончательно — пришлось сидеть без света до утра.",
          "endingEffects": { "health": -10, "stress": 14, "energy": -10 },
          "logText": "Полный проигрыш в быту: Харри получил удар током и остался без света.",
          "beats": [
            {
              "speakerId": "harry",
              "emotion": "crisis",
              "text": "Вспышка, запах горелой изоляции и резкая боль в пальцах. Отличный вечер, Холе."
            }
          ]
        }
      ]
    }
  ]
}"""
    }
}
