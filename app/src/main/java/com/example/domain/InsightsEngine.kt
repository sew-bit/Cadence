package com.example.domain

import com.example.data.db.AvoidanceEntryEntity
import com.example.data.db.LapseReviewEntity
import com.example.data.db.MoodLogEntity
import com.example.data.db.SleepEntryEntity
import com.example.data.db.UrgeLogEntity
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

object InsightsEngine {

  data class BehaviorInsights(
    val hasThreeWeeksData: Boolean,
    val totalUrgeLogs: Int,
    val urgesResistedCount: Int,
    val daysSinceLastLapse: Int?,
    val lapseFreePercentThisMonth: Int,
    val topUrgeTrigger: String?,
    val peakUrgeWindow: String?,
    val shortSleepUrgeNote: String?,
    val avoidanceCount: Int,
    val topAvoidanceThought: String?,
    val topAvoidanceFeeling: String?,
    val showClinicalSupportSuggestion: Boolean,
  )

  fun compute(
    urgeLogs: List<UrgeLogEntity>,
    lapseReviews: List<LapseReviewEntity>,
    avoidanceEntries: List<AvoidanceEntryEntity>,
    moodLogs: List<MoodLogEntity>,
    sleepEntries: List<SleepEntryEntity>,
    nowMillis: Long,
    todayEpochDay: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): BehaviorInsights {
    val allDates = (
      urgeLogs.map { it.tsMillis } +
        avoidanceEntries.map { it.tsMillis } +
        moodLogs.map { it.tsMillis } +
        sleepEntries.map { it.createdAtMillis }
      )
    val earliestTs = allDates.minOrNull()
    val hasThreeWeeks = earliestTs != null && ((nowMillis - earliestTs) / 86_400_000L) >= 21L

    val resisted = urgeLogs.count { it.passed == "yes" || it.passed == "partly" }
    val latestLapseTs = lapseReviews.maxOfOrNull { it.tsMillis }
    val daysSinceLastLapse = latestLapseTs?.let {
      val lapseDay = Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().toEpochDay()
      (todayEpochDay - lapseDay).toInt().coerceAtLeast(0)
    }

    val startOfMonthDay = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().withDayOfMonth(1).toEpochDay()
    val daysIntoMonth = (todayEpochDay - startOfMonthDay + 1).toInt().coerceAtLeast(1)
    val lapseDaysThisMonth = lapseReviews
      .map { Instant.ofEpochMilli(it.tsMillis).atZone(zoneId).toLocalDate().toEpochDay() }
      .filter { it in startOfMonthDay..todayEpochDay }
      .distinct()
      .size
    val lapseFreePct = (((daysIntoMonth - lapseDaysThisMonth) * 100f) / daysIntoMonth).roundToInt().coerceIn(0, 100)

    val topTrigger = urgeLogs.mapNotNull { it.trigger?.takeIf { s -> s.isNotBlank() } }
      .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    val peakWindow = urgeLogs.map { hourBucket(it.tsMillis, zoneId) }
      .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    val sleepHoursByDay = sleepEntries.associate { entry ->
      val hrs = ((entry.wakeTimeEpochMillis - entry.bedtimeEpochMillis) / 3_600_000.0)
      entry.dateEpochDay to hrs
    }
    val urgesAfterShortSleep = urgeLogs.count { u ->
      val day = Instant.ofEpochMilli(u.tsMillis).atZone(zoneId).toLocalDate().toEpochDay()
      val sleepHrs = sleepHoursByDay[day]
      sleepHrs != null && sleepHrs < 6.5
    }
    val shortSleepNote = if (urgeLogs.size >= 3 && urgesAfterShortSleep > 0) {
      "$urgesAfterShortSleep of ${urgeLogs.size} logged urges followed a night under 6.5h sleep."
    } else null

    val topThought = avoidanceEntries.map { it.thought.trim() }.filter { it.isNotEmpty() }
      .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    val topFeeling = avoidanceEntries.map { it.feeling.trim() }.filter { it.isNotEmpty() }
      .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    // Safety suggestion (non-diagnostic): repeated low mood or repeated lapses / constant avoidance
    val recentLowMoods = moodLogs.take(10).count { it.mood == "low" || it.mood == "stressed" }
    val recentLapses14d = lapseReviews.count { (nowMillis - it.tsMillis) <= 14L * 86_400_000L }
    val recentAvoidance7d = avoidanceEntries.count { (nowMillis - it.tsMillis) <= 7L * 86_400_000L }
    val showSafety = (recentLowMoods >= 4 && (recentLapses14d >= 3 || recentAvoidance7d >= 5)) || recentLapses14d >= 4

    return BehaviorInsights(
      hasThreeWeeksData = hasThreeWeeks,
      totalUrgeLogs = urgeLogs.size,
      urgesResistedCount = resisted,
      daysSinceLastLapse = daysSinceLastLapse,
      lapseFreePercentThisMonth = lapseFreePct,
      topUrgeTrigger = topTrigger,
      peakUrgeWindow = peakWindow,
      shortSleepUrgeNote = shortSleepNote,
      avoidanceCount = avoidanceEntries.size,
      topAvoidanceThought = topThought,
      topAvoidanceFeeling = topFeeling,
      showClinicalSupportSuggestion = showSafety,
    )
  }

  private fun hourBucket(tsMillis: Long, zoneId: ZoneId): String {
    val hour = Instant.ofEpochMilli(tsMillis).atZone(zoneId).hour
    return when (hour) {
      in 5..11 -> "Morning (05–12)"
      in 12..16 -> "Afternoon (12–17)"
      in 17..21 -> "Evening (17–22)"
      else -> "Late night (22–05)"
    }
  }
}
