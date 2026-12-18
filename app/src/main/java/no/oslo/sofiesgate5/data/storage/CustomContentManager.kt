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
    DAILY_EVENTS("daily_events", "events", "пак бытовых событий"),
    MESSAGES_POOL("messages_pool", "messages", "пак SMS-сообщений")
}

data class CustomImportReport(
    val success: Boolean,
    val message: String,
    val importedId: String? = null
)

data class CustomContentCounts(
    val casesCount: Int = 0,
    val eventsPacksCount: Int = 0,
    val messagePacksCount: Int = 0
) {
    val total: Int get() = casesCount + eventsPacksCount + messagePacksCount
}

class CustomContentManager(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val customRoot = File(context.filesDir, "custom_content").apply { mkdirs() }

    private fun dirFor(kind: CustomContentKind): File =
        File(customRoot, kind.subDirName).apply { mkdirs() }

    fun getCounts(): CustomContentCounts = CustomContentCounts(
        casesCount = listJsonFiles(CustomContentKind.CASE).size,
        eventsPacksCount = listJsonFiles(CustomContentKind.DAILY_EVENTS).size,
        messagePacksCount = listJsonFiles(CustomContentKind.MESSAGES_POOL).size
    )

    fun listJsonFiles(kind: CustomContentKind): List<File> =
        dirFor(kind).listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .sortedBy { it.name }

    fun clearAllCustomContent(): Int {
        var removed = 0
        for (kind in CustomContentKind.entries) {
            listJsonFiles(kind).forEach { file ->
                if (file.delete()) removed++
            }
        }
        return removed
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
                "Ожидался тип «${expectedKind.expectedContentType}» (${expectedKind.russianLabel}), но в файле указан «${actualType ?: "не задан"}»."
            )
        }

        return when (expectedKind) {
            CustomContentKind.CASE -> validateAndStoreCase(raw)
            CustomContentKind.DAILY_EVENTS -> validateAndStoreDailyEvents(raw)
            CustomContentKind.MESSAGES_POOL -> validateAndStoreMessagesPool(raw)
        }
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
            return CustomImportReport(false, "Стартовый узел entryNodeId «${parsed.entryNodeId}» отсутствует в списке nodes.")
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
            return CustomImportReport(false, "Ошибка схемы бытовых событий: ${err.localizedMessage ?: "проверьте поля JSON"}.")
        }
        if (parsed.packId.isBlank()) {
            return CustomImportReport(false, "У пака бытовых событий должен быть указан packId.")
        }
        val totalItems = parsed.actions.size + parsed.microscenes.size + parsed.crisisChains.size + parsed.rehabCheckpoints.size
        if (totalItems == 0) {
            return CustomImportReport(false, "Пак событий пуст — добавьте microscenes, actions или crisisChains.")
        }

        val savedFile = writeAtomically(CustomContentKind.DAILY_EVENTS, parsed.packId, raw)
            ?: return CustomImportReport(false, "Не удалось сохранить пак событий во внутреннее хранилище.")
        return CustomImportReport(
            success = true,
            message = "Пак событий «${parsed.packId}» импортирован (микросцен: ${parsed.microscenes.size}, кризисов: ${parsed.crisisChains.size}).",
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
                return CustomImportReport(false, "Одно из сообщений в паке имеет пустые обязательные поля (id/threadId/senderId/text).")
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
    }
}
