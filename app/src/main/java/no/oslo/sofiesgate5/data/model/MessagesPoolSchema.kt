package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable
import no.oslo.sofiesgate5.core.time.AlcoholStage

@Serializable
data class MessagesPoolPack(
    val schemaVersion: Int = 1,
    val contentType: String = "messages_pool",
    val packId: String = "core_messages_v1",
    val packTitle: String = "",
    val messages: List<PoolMessageDef> = emptyList()
)

@Serializable
data class PoolMessageDef(
    val id: String,
    val threadId: String,
    val senderId: String,
    val category: SmsCategory = SmsCategory.ROUTINE,
    val priority: Int = 50,
    val repeatable: Boolean = true,
    val cooldownHours: Int = 24,
    val isCustom: Boolean = false,
    val triggers: PoolMessageTriggers = PoolMessageTriggers(),
    val text: String,
    val ignoreTimeoutMinutes: Int? = null,
    val ignorePenalty: IgnorePenalty? = null,
    val replies: List<SmsReplyOption> = emptyList()
)

@Serializable
data class PoolMessageTriggers(
    val triggerTag: String? = null,
    val minHour: Int? = null,
    val maxHour: Int? = null,
    val allowedSchedules: List<ScheduleRule> = emptyList(),
    val alcoholStages: List<AlcoholStage> = AlcoholStage.entries,
    val minRelation: Int? = null,
    val maxRelation: Int? = null,
    val minStress: Int? = null,
    val maxStress: Int? = null,
    val requiresOvertime: Boolean = false,
    val requiresActiveCase: Boolean = false
)
