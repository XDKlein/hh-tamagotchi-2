package no.oslo.sofiesgate5.data.storage

import android.content.Context
import android.net.Uri
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import no.oslo.sofiesgate5.data.model.CaseDefinition
import no.oslo.sofiesgate5.data.model.DailyEventsPack
import no.oslo.sofiesgate5.data.model.MessagesPoolPack
import java.io.File

enum class CustomContentKind(
    val expectedContentType: String,
    val subDirName: String,
    val russianLabel: String
) {
    CASE("case", "cases", "детективное дело"),
    DAILY_EVENTS("daily_events", "events", "пак событий / ивентов"),
    MESSAGES_POOL("messages_pool", "messages", "пак SMS-сообщений")
}

enum class CustomAssetKind(val subDirName: String, val russianLabel: String) {
    BACKGROUND("backgrounds", "фон"),
    SPRITE("sprites", "спрайт")
}

data class CustomImportReport(
    val success: Boolean,
    val message: String,
    val importedId: String? = null
)

data class CustomContentCounts(
    val casesCount: Int = 0,
    val eventsPacksCount: Int = 0,
    val messagePacksCount: Int = 0,
    val customBackgroundsCount: Int = 0,
    val customSpritesCount: Int = 0
) {
    val total: Int get() = casesCount + eventsPacksCount + messagePacksCount + customBackgroundsCount + customSpritesCount
}

class CustomContentManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val customRoot = File(context.filesDir, "custom_content").apply { mkdirs() }
    private val customAssetsRoot = File(context.filesDir, "custom_assets").apply { mkdirs() }

    private fun dirFor(kind: CustomContentKind): File =
        File(customRoot, kind.subDirName).apply { mkdirs() }

    private fun assetDirFor(kind: CustomAssetKind): File =
        File(customAssetsRoot, kind.subDirName).apply { mkdirs() }

    fun getCounts(): CustomContentCounts = CustomContentCounts(
        casesCount = listJsonFiles(CustomContentKind.CASE).size,
        eventsPacksCount = listJsonFiles(CustomContentKind.DAILY_EVENTS).size,
        messagePacksCount = listJsonFiles(CustomContentKind.MESSAGES_POOL).size,
        customBackgroundsCount = listAssetFiles(CustomAssetKind.BACKGROUND).size,
        customSpritesCount = listAssetFiles(CustomAssetKind.SPRITE).size
    )

    fun listJsonFiles(kind: CustomContentKind): List<File> =
        dirFor(kind).listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedBy { it.name }

    fun listAssetFiles(kind: CustomAssetKind): List<File> =
        assetDirFor(kind).listFiles { f ->
            f.isFile && f.extension.lowercase() in setOf("png", "webp", "jpg", "jpeg")
        }.orEmpty().sortedBy { it.name }

    fun clearAllCustomContent(): Int {
        var removed = 0
        for (kind in CustomContentKind.entries) {
            listJsonFiles(kind).forEach { file ->
                if (file.delete()) removed++
            }
        }
        for (kind in CustomAssetKind.entries) {
            listAssetFiles(kind).forEach { file ->
                if (file.delete()) removed++
            }
        }
        return removed
    }

    fun importImageAsset(uri: Uri, rawAssetKey: String, kind: CustomAssetKind): CustomImportReport {
        val cleanKey = rawAssetKey.trim().lowercase()
            .substringBeforeLast(".")
            .replace(Regex("[^a-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')

        if (cleanKey.isBlank()) {
            return CustomImportReport(false, "Укажите имя файла латиницей (например, bg_pier или waaler_normal).")
        }

        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val ext = when {
            mime.contains("webp") -> "webp"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            else -> "png"
        }

        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrElse { err ->
            return CustomImportReport(false, "Не удалось прочитать картинку: ${err.localizedMessage ?: "ошибка доступа"}.")
        }

        if (bytes == null || bytes.isEmpty()) {
            return CustomImportReport(false, "Выбранный файл изображения пуст.")
        }
        if (bytes.size > MAX_IMAGE_BYTES) {
            return CustomImportReport(false, "Картинка слишком большая (максимум 10 МБ).")
        }

        val dir = assetDirFor(kind)
        // Remove previous extensions with the same key to prevent duplicates
        for (oldExt in listOf("png", "webp", "jpg", "jpeg")) {
            File(dir, "$cleanKey.$oldExt").delete()
        }

        val target = File(dir, "$cleanKey.$ext")
        val tmp = File(dir, "$cleanKey.$ext.tmp")
        val saved = runCatching {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.isSuccess

        return if (saved) {
            CustomImportReport(
                success = true,
                message = "Загружен ${kind.russianLabel} «$cleanKey.$ext» — готов к использованию в JSON.",
                importedId = cleanKey
            )
        } else {
            CustomImportReport(false, "Ошибка записи изображения во внутреннее хранилище.")
        }
    }

    fun importRawJsonText(raw: String, expectedKind: CustomContentKind): CustomImportReport {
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
            CustomContentKind.CASE -> validateAndStoreCase(raw)
            CustomContentKind.DAILY_EVENTS -> validateAndStoreDailyEvents(raw)
            CustomContentKind.MESSAGES_POOL -> validateAndStoreMessagesPool(raw)
        }
    }

    fun importFromUri(uri: Uri, expectedKind: CustomContentKind): CustomImportReport {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrElse { err ->
            return CustomImportReport(false, "Не удалось прочитать файл: ${err.localizedMessage ?: "ошибка доступа"}.")
        }
        if (raw.isNullOrBlank()) {
            return CustomImportReport(false, "Выбранный файл пуст.")
        }
        return importRawJsonText(raw, expectedKind)
    }

    private fun validateAndStoreCase(raw: String): CustomImportReport {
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

        val savedFile = writeAtomically(CustomContentKind.CASE, parsed.id, raw)
            ?: return CustomImportReport(false, "Не удалось сохранить файл во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Дело «${parsed.title}» импортировано (${savedFile.name}).",
            importedId = parsed.id
        )
    }

    private fun validateAndStoreDailyEvents(raw: String): CustomImportReport {
        val parsed = runCatching { json.decodeFromString<DailyEventsPack>(raw) }.getOrElse { err ->
            return CustomImportReport(false, "Ошибка схемы событий: ${err.localizedMessage ?: "проверьте поля JSON"}.")
        }
        if (parsed.packId.isBlank()) {
            return CustomImportReport(false, "У пака событий должен быть указан packId.")
        }
        val totalItems = parsed.actions.size + parsed.microscenes.size + parsed.crisisChains.size +
            parsed.rehabCheckpoints.size + parsed.specialEvents.size + parsed.outgoingSmsTemplates.size
        if (totalItems == 0) {
            return CustomImportReport(false, "Пак пуст — добавьте specialEvents, microscenes, actions или crisisChains.")
        }

        val savedFile = writeAtomically(CustomContentKind.DAILY_EVENTS, parsed.packId, raw)
            ?: return CustomImportReport(false, "Не удалось сохранить пак событий во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Пак «${parsed.packId}» сохранён (ивентов: ${parsed.specialEvents.size}, микросцен: ${parsed.microscenes.size}).",
            importedId = parsed.packId
        )
    }

    private fun validateAndStoreMessagesPool(raw: String): CustomImportReport {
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

        val savedFile = writeAtomically(CustomContentKind.MESSAGES_POOL, parsed.packId, raw)
            ?: return CustomImportReport(false, "Не удалось сохранить пак SMS во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Пак SMS «${parsed.packTitle.ifBlank { parsed.packId }}» импортирован (сообщений: ${parsed.messages.size}).",
            importedId = parsed.packId
        )
    }

    private fun writeAtomically(kind: CustomContentKind, rawId: String, payload: String): File? {
        return runCatching {
            val safeName = rawId.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "custom_${System.currentTimeMillis()}" }
            val dir = dirFor(kind)
            val target = File(dir, "$safeName.json")
            val tmp = File(dir, "$safeName.json.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            target
        }.getOrNull()
    }

    companion object {
        private const val MAX_JSON_CHARS = 2_000_000
        private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024

        val SAMPLE_CUSTOM_EVENT_JSON: String = """{
  "schemaVersion": 1,
  "contentType": "daily_events",
  "packId": "my_custom_event_01",
  "specialEvents": [
    {
      "id": "ev_custom_rain_encounter",
      "title": "Встреча под дождём",
      "kind": "RARE",
      "priority": 70,
      "cooldownHours": 24,
      "background": "bg_oslo_street",
      "triggers": {
        "alcoholStages": ["SOBER", "DRINKING"],
        "chance": 0.45
      },
      "beats": [
        {
          "speakerId": "harry",
          "emotion": "normal",
          "text": "Возле входа в трамвай кто-то окликает тебя по фамилии."
        }
      ],
      "choices": [
        {
          "id": "ch_talk",
          "text": "Остановиться и выслушать",
          "effects": { "stress": -6, "energy": -4 },
          "followUpBeat": {
            "speakerId": "harry",
            "emotion": "normal",
            "text": "Старый знакомый из криминалистики поделился полезной мелочью."
          },
          "logText": "Пользовательский ивент: Харри остановился поговорить на улице."
        },
        {
          "id": "ch_walk_away",
          "text": "Пройти мимо",
          "effects": { "stress": 2 },
          "logText": "Пользовательский ивент: Харри прошёл мимо."
        }
      ]
    }
  ]
}"""
    }
}
