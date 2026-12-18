package no.oslo.sofiesgate5.core.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

interface ClockProvider {
    val zoneId: ZoneId
    fun nowMillis(debugOffsetMillis: Long = 0L): Long
    fun dateTimeAt(epochMillis: Long): LocalDateTime
    fun nowDateTime(debugOffsetMillis: Long = 0L): LocalDateTime = dateTimeAt(nowMillis(debugOffsetMillis))
    fun today(debugOffsetMillis: Long = 0L): LocalDate = nowDateTime(debugOffsetMillis).toLocalDate()
    fun dayOfWeek(debugOffsetMillis: Long = 0L): DayOfWeek = nowDateTime(debugOffsetMillis).dayOfWeek
    fun dayType(debugOffsetMillis: Long = 0L): DayType = dayOfWeek(debugOffsetMillis).toDayType()
    fun timeWindow(debugOffsetMillis: Long = 0L): TimeWindow = nowDateTime(debugOffsetMillis).toTimeWindow()
    fun isNightVisual(debugOffsetMillis: Long = 0L): Boolean = nowDateTime(debugOffsetMillis).isNightVisual()
}

class SystemClockProvider(
    override val zoneId: ZoneId = ZoneId.systemDefault()
) : ClockProvider {
    override fun nowMillis(debugOffsetMillis: Long): Long =
        System.currentTimeMillis() + debugOffsetMillis

    override fun dateTimeAt(epochMillis: Long): LocalDateTime =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDateTime()
}
