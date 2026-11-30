package com.example.domain

import com.example.data.db.NapEntity
import com.example.data.db.NightInterruptionEntity
import com.example.data.db.SleepEntryEntity
import java.time.Instant
import java.time.ZoneId
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object SleepCalculator {

  data class SleepNightSummary(
    val dateEpochDay: Long,
    val timeInBedMinutes: Int,
    val estimatedNightSleepMinutes: Int,
    val totalNapMinutes: Int,
    val total24hSleepMinutes: Int,
    val interruptionMinutes: Int,
    val interruptionCount: Int,
    val quality: Int,
  )

  data class SleepStats(
    val lastNight: SleepNightSummary?,
    val avg7Day24hMinutes: Int?,
    val avg30Day24hMinutes: Int?,
    val avg7DayNightMinutes: Int?,
    val wakeConsistencySdMinutes7d: Int?,
    val bedtimeConsistencySdMinutes7d: Int?,
    val loggedNightsLast7Days: Int,
  )

  fun summarizeNight(
    entry: SleepEntryEntity,
    interruptions: List<NightInterruptionEntity>,
    napsOnDay: List<NapEntity>,
  ): SleepNightSummary {
    val timeInBed = ((entry.wakeTimeEpochMillis - entry.bedtimeEpochMillis) / 60_000L)
      .toInt()
      .coerceAtLeast(0)
    val interruptionTotal = interruptions.sumOf { it.minutes.coerceAtLeast(0) }
    val onsetDelay = (entry.sleepOnsetMin ?: 0).coerceAtLeast(0)
    val nightSleep = (timeInBed - onsetDelay - interruptionTotal).coerceAtLeast(0)
    val napMinutes = napsOnDay.sumOf { it.durationMinutes.coerceAtLeast(0) }
    return SleepNightSummary(
      dateEpochDay = entry.dateEpochDay,
      timeInBedMinutes = timeInBed,
      estimatedNightSleepMinutes = nightSleep,
      totalNapMinutes = napMinutes,
      total24hSleepMinutes = nightSleep + napMinutes,
      interruptionMinutes = interruptionTotal,
      interruptionCount = interruptions.size,
      quality = entry.quality,
    )
  }

  fun computeStats(
    entries: List<SleepEntryEntity>,
    interruptions: List<NightInterruptionEntity>,
    naps: List<NapEntity>,
    todayEpochDay: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): SleepStats {
    val interruptionsBySleep = interruptions.groupBy { it.sleepEntryId }
    val napsByDay = naps.groupBy { it.dateEpochDay }

    val summaries = entries.sortedByDescending { it.dateEpochDay }.map { entry ->
      summarizeNight(
        entry = entry,
        interruptions = interruptionsBySleep[entry.id].orEmpty(),
        napsOnDay = napsByDay[entry.dateEpochDay].orEmpty(),
      )
    }

    val last7Entries = entries.filter { it.dateEpochDay in (todayEpochDay - 6)..todayEpochDay }
    val last7Summaries = summaries.filter { it.dateEpochDay in (todayEpochDay - 6)..todayEpochDay }
    val last30Summaries = summaries.filter { it.dateEpochDay in (todayEpochDay - 29)..todayEpochDay }

    val avg7d24h = last7Summaries.takeIf { it.isNotEmpty() }?.map { it.total24hSleepMinutes }?.average()?.roundToInt()
    val avg30d24h = last30Summaries.takeIf { it.isNotEmpty() }?.map { it.total24hSleepMinutes }?.average()?.roundToInt()
    val avg7dNight = last7Summaries.takeIf { it.isNotEmpty() }?.map { it.estimatedNightSleepMinutes }?.average()?.roundToInt()

    val wakeTimes = last7Entries.map { epochMillisToMinutesFromMidnight(it.wakeTimeEpochMillis, zoneId, anchorNoonWrap = false) }
    val bedtimes = last7Entries.map { epochMillisToMinutesFromMidnight(it.bedtimeEpochMillis, zoneId, anchorNoonWrap = true) }

    return SleepStats(
      lastNight = summaries.firstOrNull { it.dateEpochDay == todayEpochDay } ?: summaries.firstOrNull(),
      avg7Day24hMinutes = avg7d24h,
      avg30Day24hMinutes = avg30d24h,
      avg7DayNightMinutes = avg7dNight,
      wakeConsistencySdMinutes7d = standardDeviation(wakeTimes),
      bedtimeConsistencySdMinutes7d = standardDeviation(bedtimes),
      loggedNightsLast7Days = last7Entries.size,
    )
  }

  /**
   * Converts epoch millis to minutes of day in [zoneId].
   * When [anchorNoonWrap] is true (for bedtimes near midnight), times from 12:00..23:59 stay 720..1439
   * and times from 00:00..11:59 become 1440..2159 so 23:45 and 00:15 are 30 min apart.
   */
  fun epochMillisToMinutesFromMidnight(
    epochMillis: Long,
    zoneId: ZoneId,
    anchorNoonWrap: Boolean,
  ): Int {
    val localTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
    val rawMin = localTime.hour * 60 + localTime.minute
    return if (anchorNoonWrap && rawMin < 12 * 60) rawMin + 24 * 60 else rawMin
  }

  fun standardDeviation(values: List<Int>): Int? {
    if (values.size < 2) return null
    val mean = values.average()
    val variance = values.sumOf { (it - mean).pow(2) } / values.size
    return sqrt(variance).roundToInt()
  }

  fun formatDuration(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
  }

  val sleepHygieneTips = listOf(
    "Get 10–15 minutes of outdoor morning daylight within an hour of waking.",
    "Keep caffeine at least 8 hours before target bedtime.",
    "If awake for more than ~20 minutes in the dark, get up and read something low-stimulation until sleepy.",
    "Anchor wake time first — bedtime pressure builds naturally over ~16 hours.",
  )
}
