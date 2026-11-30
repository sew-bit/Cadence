package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.db.CadenceDatabase
import com.example.data.db.SettingsKeys
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object ReminderScheduler {
  const val EXTRA_TYPE = "reminder_type"
  const val EXTRA_CUE_ID = "cue_id"

  const val TYPE_SLEEP_MORNING = "sleep_morning"
  const val TYPE_SLEEP_WIND_DOWN = "sleep_wind_down"
  const val TYPE_EXERCISE_WAKE = "exercise_wake"
  const val TYPE_EXERCISE_BREAK = "exercise_break"
  const val TYPE_REV_EVE = "rev_eve"
  const val TYPE_REV_MORNING = "rev_morning"
  const val TYPE_REV_FOLLOWUP = "rev_followup"
  const val TYPE_WEEKLY_REVIEW = "weekly_review"
  const val TYPE_IF_THEN_CUE = "if_then_cue"

  private const val WORK_NAME = "cadence_daily_sync"

  fun ensureWorkManagerScheduled(context: Context) {
    val request = PeriodicWorkRequestBuilder<CadenceDailySyncWorker>(12, TimeUnit.HOURS).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
      WORK_NAME,
      ExistingPeriodicWorkPolicy.KEEP,
      request,
    )
  }

  fun canScheduleExact(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return alarmManager.canScheduleExactAlarms()
  }

  suspend fun rescheduleAll(context: Context) {
    val dao = CadenceDatabase.getInstance(context).dao()
    val settings = dao.getSettingsOnce().associate { it.key to it.value }

    val wakeMin = settings[SettingsKeys.WAKE_TIME_MIN]?.toIntOrNull() ?: (6 * 60 + 30)
    val bedtimeMin = settings[SettingsKeys.BEDTIME_TARGET_MIN]?.toIntOrNull() ?: (22 * 60 + 30)
    val windDownOffset = settings[SettingsKeys.WIND_DOWN_OFFSET_MIN]?.toIntOrNull() ?: 30
    val revEveMin = settings[SettingsKeys.REV_EVE_TIME_MIN]?.toIntOrNull() ?: (21 * 60)
    val revMorningMin = settings[SettingsKeys.REV_MORNING_TIME_MIN]?.toIntOrNull() ?: (8 * 60)
    val revFollowupMin = settings[SettingsKeys.REV_FOLLOWUP_TIME_MIN]?.toIntOrNull() ?: (15 * 60)
    val weeklyDow = settings[SettingsKeys.WEEKLY_REVIEW_DAY_OF_WEEK]?.toIntOrNull() ?: 7
    val weeklyMin = settings[SettingsKeys.WEEKLY_REVIEW_TIME_MIN]?.toIntOrNull() ?: (19 * 60)

    scheduleDailyAtMinutes(context, 101, TYPE_SLEEP_MORNING, wakeMin + 10)
    val windDownMin = ((bedtimeMin - windDownOffset) + 1440) % 1440
    scheduleDailyAtMinutes(context, 102, TYPE_SLEEP_WIND_DOWN, windDownMin)
    scheduleDailyAtMinutes(context, 103, TYPE_EXERCISE_WAKE, wakeMin + 15)
    scheduleDailyAtMinutes(context, 104, TYPE_EXERCISE_BREAK, 13 * 60 + 30)
    scheduleDailyAtMinutes(context, 105, TYPE_REV_EVE, revEveMin)
    scheduleDailyAtMinutes(context, 106, TYPE_REV_MORNING, revMorningMin)
    scheduleDailyAtMinutes(context, 107, TYPE_REV_FOLLOWUP, revFollowupMin)
    scheduleWeeklyAt(context, 108, DayOfWeek.of(weeklyDow.coerceIn(1, 7)), weeklyMin)

    val plans = dao.getActiveIfThenPlansOnce()
    plans.forEach { plan ->
      val h = plan.reminderHour
      val m = plan.reminderMinute
      if (h != null && m != null) {
        scheduleDailyAtMinutes(
          context = context,
          requestCode = 1000 + plan.id.toInt(),
          type = TYPE_IF_THEN_CUE,
          minuteOfDay = h * 60 + m,
          cueId = plan.id,
        )
      }
    }
  }

  fun scheduleDailyAtMinutes(
    context: Context,
    requestCode: Int,
    type: String,
    minuteOfDay: Int,
    cueId: Long = -1L,
  ) {
    val normalized = ((minuteOfDay % 1440) + 1440) % 1440
    val targetTime = LocalTime.of(normalized / 60, normalized % 60)
    val now = LocalDateTime.now()
    var targetDt = LocalDateTime.of(now.toLocalDate(), targetTime)
    if (!targetDt.isAfter(now)) {
      targetDt = targetDt.plusDays(1)
    }
    val triggerMillis = targetDt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    scheduleExactOrInexact(context, requestCode, type, triggerMillis, cueId)
  }

  private fun scheduleWeeklyAt(
    context: Context,
    requestCode: Int,
    dayOfWeek: DayOfWeek,
    minuteOfDay: Int,
  ) {
    val normalized = ((minuteOfDay % 1440) + 1440) % 1440
    val targetTime = LocalTime.of(normalized / 60, normalized % 60)
    val now = LocalDateTime.now()
    var date = LocalDate.now()
    while (date.dayOfWeek != dayOfWeek) {
      date = date.plusDays(1)
    }
    var targetDt = LocalDateTime.of(date, targetTime)
    if (!targetDt.isAfter(now)) {
      targetDt = targetDt.plusWeeks(1)
    }
    val triggerMillis = targetDt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    scheduleExactOrInexact(context, requestCode, TYPE_WEEKLY_REVIEW, triggerMillis)
  }

  private fun scheduleExactOrInexact(
    context: Context,
    requestCode: Int,
    type: String,
    triggerAtMillis: Long,
    cueId: Long = -1L,
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
      putExtra(EXTRA_TYPE, type)
      if (cueId >= 0) putExtra(EXTRA_CUE_ID, cueId)
    }
    val pending = PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    if (canScheduleExact(context)) {
      alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
    } else {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
    }
  }
}
