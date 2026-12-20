package no.oslo.sofiesgate5.data.model

import kotlinx.serialization.Serializable
import no.oslo.sofiesgate5.core.time.AlcoholStage

@Serializable
data class GameState(
    val schemaVersion: Int = 1,
    val onboardingCompleted: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val debugOffsetMillis: Long = 0L,

    val satiety: Int = 72,
    val energy: Int = 76,
    val health: Int = 78,
    val stress: Int = 34,
    val reputation: Int = 65,

    val alcoholStage: AlcoholStage = AlcoholStage.SOBER,
    val stageEnteredAtMillis: Long = 0L,
    val isSmoking: Boolean = false,
    val isSleeping: Boolean = false,
    val sleepStartedAtMillis: Long = 0L,
    val wokeUpFromSleepAtMillis: Long = 0L,

    val locationOverride: LocationOverrideState? = null,

    val workLeaveDateIso: String? = null,
    val overtimeWorkedDateIso: String? = null,

    val bingeRecoverySteps: Int = 0,
    val triggeredCrisisIdsInCurrentBinge: List<String> = emptyList(),
    val rehabCheckpointsDone: Int = 0,
    val lastRehabCheckpointMillis: Long = 0L,

    val ivanaRelation: Int = 65,
    val philipRelation: Int = 60,
    val ellenRelation: Int = 65,

    val cooldowns: Map<String, CooldownRecord> = emptyMap(),

    val activeCase: ActiveCaseState? = null,
    val closedCases: List<ClosedCaseRecord> = emptyList(),

    val smsThreads: List<SmsThreadState> = emptyList(),
    val firedPoolMessageIds: Map<String, Long> = emptyMap(),
    val firedCaseMessageIds: List<String> = emptyList(),
    val scheduledCaseMessages: List<ScheduledCaseMessage> = emptyList(),
    val scheduledDelayedReplies: List<ScheduledDelayedReply> = emptyList(),
    val lastPoolSmsMillis: Long = 0L,
    val dailySmsCategoryDates: Map<String, String> = emptyMap(),
    val pendingInvitations: List<PendingInvitation> = emptyList(),
    val outgoingSmsCooldowns: Map<String, Long> = emptyMap(),
    val usedOneShotOutgoingSmsIds: List<String> = emptyList(),
    val dailySweetSmsCounts: Map<String, Int> = emptyMap(),
    val dailySweetSmsDateIso: String? = null,
    val waalerContextUntilMillis: Long = 0L,

    val scheduledEvents: List<ScheduledEventItem> = emptyList(),
    val pendingSpecialEventId: String? = null,
    val pendingSpecialEventExpiresAtMillis: Long = 0L,
    val firedSpecialEventIds: Map<String, Long> = emptyMap(),
    val dailyEventCategoryCounts: Map<String, Int> = emptyMap(),
    val dailyEventCategoryDateIso: String? = null,
    val eventCategoryLastFiredMillis: Map<String, Long> = emptyMap(),
    val lastAutonomousEventMillis: Long = 0L,
    val lastWeeklyDomesticWeekKey: String? = null,

    val pendingCrisisId: String? = null,
    val pendingRehabCheckpointId: String? = null,
    val pendingAlertText: String? = null,

    val journal: List<JournalEntry> = emptyList(),
    val settings: UserSettings = UserSettings()
) {
    fun applyEffects(effects: StatEffects): GameState = copy(
        satiety = (satiety + effects.satiety).coerceIn(0, 100),
        energy = (energy + effects.energy).coerceIn(0, 100),
        health = (health + effects.health).coerceIn(0, 100),
        stress = (stress + effects.stress).coerceIn(0, 100),
        reputation = (reputation + effects.reputation).coerceIn(0, 100),
        ivanaRelation = (ivanaRelation + effects.ivana).coerceIn(0, 100),
        philipRelation = (philipRelation + effects.philip).coerceIn(0, 100),
        ellenRelation = (ellenRelation + effects.ellen).coerceIn(0, 100)
    )

    fun relationFor(contactId: String): Int = when (contactId.lowercase()) {
        "ivana" -> ivanaRelation
        "philip" -> philipRelation
        "ellen" -> ellenRelation
        else -> 50
    }

    fun statValueByKey(statKey: String): Int = when (statKey.lowercase()) {
        "satiety" -> satiety
        "energy" -> energy
        "health" -> health
        "stress" -> stress
        "reputation" -> reputation
        "ivana" -> ivanaRelation
        "philip" -> philipRelation
        "ellen" -> ellenRelation
        else -> 50
    }

    fun appendJournal(timestampMillis: Long, text: String, category: String = "EVENT"): GameState {
        if (text.isBlank()) return this
        val updated = (listOf(JournalEntry(timestampMillis, text, category)) + journal).take(180)
        return copy(journal = updated)
    }

    fun unreadSmsCount(): Int = smsThreads.sumOf { thread ->
        thread.messages.count { it.isFromContact && !it.isRead }
    }
}

@Serializable
data class LocationOverrideState(
    val backgroundDay: String,
    val backgroundNight: String? = null,
    val locationShort: String,
    val statusShort: String,
    val expiresAtMillis: Long
)

@Serializable
data class ScheduledDelayedReply(
    val id: String,
    val threadId: String,
    val contactName: String,
    val senderId: String,
    val silhouette: String? = null,
    val text: String,
    val deliverAtMillis: Long
)

@Serializable
data class PendingInvitation(
    val id: String,
    val title: String,
    val contactId: String,
    val threadId: String,
    val requiredActionIds: List<String> = emptyList(),
    val deadlineMillis: Long,
    val fulfillBonus: StatEffects = StatEffects(),
    val noShowEffects: StatEffects = StatEffects(),
    val noShowSmsText: String = "",
    val noShowLogText: String = ""
)

@Serializable
data class ScheduledEventItem(
    val eventId: String,
    val triggerAtMillis: Long
)

@Serializable
data class ScheduledCaseMessage(
    val caseId: String,
    val messageId: String,
    val deliverAtMillis: Long
)

@Serializable
data class CooldownRecord(
    val lastUsedMillis: Long,
    val lastUsedDateIso: String,
    val lastUsedNightCycleKey: String
)

@Serializable
data class ActiveCaseState(
    val caseId: String,
    val currentNodeId: String,
    val discoveredClues: List<DiscoveredClue> = emptyList(),
    val visitedNodeIds: List<String> = emptyList(),
    val errorCount: Int = 0,
    val insomniaBonusReady: Boolean = false,
    val pausedForRehab: Boolean = false,
    val nextStepAvailableAtMillis: Long = 0L,
    val remainingWorkMillis: Long = 0L,
    val waitingReason: String = "",
    val pendingNodeEntry: Boolean = false,
    val overtimeApprovedDateIso: String? = null,
    val overtimeDeclinedDateIso: String? = null,
    val overtimeApprovedForNodeId: String? = null,
    val overtimeDeclinedForNodeId: String? = null,
    val overtimePromptPending: Boolean = false,
    val timerFrozen: Boolean = false,
    val notifiedReadyNodeId: String? = null
) {
    fun isOvertimeApprovedForCurrentStep(): Boolean =
        pendingNodeEntry && remainingWorkMillis > 0L && overtimeApprovedForNodeId == currentNodeId
}

@Serializable
data class DiscoveredClue(
    val id: String,
    val title: String,
    val description: String,
    val category: String = "EVIDENCE",
    val hasContradiction: Boolean = false
)

@Serializable
data class ClosedCaseRecord(
    val caseId: String,
    val title: String,
    val summary: String,
    val solvedByInsight: Boolean,
    val closedAtMillis: Long
)

@Serializable
data class SmsThreadState(
    val threadId: String,
    val contactName: String,
    val senderId: String,
    val silhouette: String? = null,
    val messages: List<SmsMessageItem> = emptyList()
)

@Serializable
data class SmsMessageItem(
    val id: String,
    val text: String,
    val isFromContact: Boolean,
    val timestampMillis: Long,
    val isRead: Boolean = false,
    val isAnswered: Boolean = false,
    val isIgnored: Boolean = false,
    val ignoreDeadlineMillis: Long? = null,
    val ignorePenalty: IgnorePenalty? = null,
    val replies: List<SmsReplyOption> = emptyList()
)

@Serializable
data class JournalEntry(
    val timestampMillis: Long,
    val text: String,
    val category: String = "EVENT"
)

@Serializable
data class UserSettings(
    val idleBreathingEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val hideBuiltInEvents: Boolean = false,
    val hideBuiltInSms: Boolean = false,
    val hideBuiltInThoughts: Boolean = false
)
