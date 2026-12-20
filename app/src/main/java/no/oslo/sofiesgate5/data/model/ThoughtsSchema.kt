package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ThoughtsPack(
    val schemaVersion: Int = 1,
    val contentType: String = "thoughts",
    val packId: String = "core_thoughts_v1",
    val packTitle: String = "",
    val thoughts: List<ThoughtDef> = emptyList()
)

@Serializable
data class ThoughtDef(
    val id: String,
    val text: String,
    val mood: String = "ANY", // ANY, NIGHT, WORK, STRESS, HUNGER, BINGE, REHAB, IVANA, PHILIP, CASE, WAALER
    val requiresDlcCompleted: String? = null,
    val isCustom: Boolean = false
)

enum class ThoughtMoodOption(val code: String, val label: String) {
    ANY("ANY", "Любое состояние"),
    STRESS("STRESS", "Высокий стресс"),
    NIGHT("NIGHT", "Ночь / бессонница"),
    WORK("WORK", "Работа / дело"),
    HUNGER("HUNGER", "Голод"),
    BINGE("BINGE", "Срыв / запой"),
    IVANA("IVANA", "Ивана / прошлое"),
    PHILIP("PHILIP", "Филипп"),
    WAALER("WAALER", "Том Воллер")
}
