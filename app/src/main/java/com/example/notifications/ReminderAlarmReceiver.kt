package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.db.CadenceDatabase
import com.example.data.db.SeedLoader
import com.example.data.db.SettingsKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val type = intent.getStringExtra(ReminderScheduler.EXTRA_TYPE) ?: return
    val cueId = intent.getLongExtra(ReminderScheduler.EXTRA_CUE_ID, -1L)
    val pendingResult = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      try {
        NotificationHelper.createChannels(context)
        val dao = CadenceDatabase.getInstance(context).dao()
        SeedLoader.seedIfEmpty(context, dao)
        val today = LocalDate.now().toEpochDay()
        val settings = dao.getSettingsOnce().associate { it.key to it.value }
        val phase = settings[SettingsKeys.CURRENT_PHASE]?.toIntOrNull() ?: 2

        when (type) {
          ReminderScheduler.TYPE_SLEEP_MORNING -> {
            val alreadyLogged = dao.getSleepEntryForDay(today) != null
            if (!alreadyLogged && NotificationHelper.canSendRespectingCapAndQuietHours(dao, ignoreQuietHours = true)) {
              NotificationHelper.postNotification(
                context,
                NotificationHelper.CHANNEL_SLEEP,
                201,
                "Morning check-in",
                "Log last night's sleep while it's fresh.",
              )
            }
          }
          ReminderScheduler.TYPE_SLEEP_WIND_DOWN -> {
            if (NotificationHelper.canSendRespectingCapAndQuietHours(dao, ignoreQuietHours = true)) {
              NotificationHelper.postNotification(
                context,
                NotificationHelper.CHANNEL_SLEEP,
                202,
                "Wind-down time",
                "Dim screens and ease into your evening routine.",
              )
            }
          }
          ReminderScheduler.TYPE_EXERCISE_WAKE, ReminderScheduler.TYPE_EXERCISE_BREAK -> {
            val alreadyMoved = dao.countExerciseOnDay(today) > 0
            if (!alreadyMoved && NotificationHelper.canSendRespectingCapAndQuietHours(dao)) {
              val prompt = dao.getExercisePromptsOnce().firstOrNull()
              val body = if (prompt != null) {
                "${prompt.type}: ${prompt.repsCurrent} — then stop if you want."
              } else {
                "10 minutes of movement or 5 pushups to reset energy."
              }
              NotificationHelper.postNotification(
                context,
                NotificationHelper.CHANNEL_EXERCISE,
                203,
                "Quick movement cue",
                body,
              )
            }
          }
          ReminderScheduler.TYPE_REV_EVE -> {
            if (phase >= 2) {
              val tomorrow = today + 1L
              val tomorrowRevs = dao.getDueReviewsOn(tomorrow)
              if (tomorrowRevs.isNotEmpty() && NotificationHelper.canSendRespectingCapAndQuietHours(dao)) {
                val mins = tomorrowRevs.sumOf { it.estimatedMinutes }
                NotificationHelper.postNotification(
                  context,
                  NotificationHelper.CHANNEL_REVISION,
                  204,
                  "Tomorrow's review plan",
                  "Tomorrow: ${tomorrowRevs.size} revisions, about $mins min.",
                )
              }
            }
          }
          ReminderScheduler.TYPE_REV_MORNING, ReminderScheduler.TYPE_REV_FOLLOWUP -> {
            if (phase >= 2) {
              val due = dao.getDueReviewsUpTo(today)
              if (due.isNotEmpty() && NotificationHelper.canSendRespectingCapAndQuietHours(dao)) {
                val mins = due.sumOf { it.estimatedMinutes }
                NotificationHelper.postNotification(
                  context,
                  NotificationHelper.CHANNEL_REVISION,
                  205,
                  "Revisions ready",
                  "${due.size} topic review(s) due today (~$mins min).",
                )
              }
            }
          }
          ReminderScheduler.TYPE_WEEKLY_REVIEW -> {
            if (phase >= 4 && NotificationHelper.canSendRespectingCapAndQuietHours(dao)) {
              NotificationHelper.postNotification(
                context,
                NotificationHelper.CHANNEL_WEEKLY,
                206,
                "Weekly reflection",
                "5-minute weekly summary is ready to review.",
              )
            }
          }
          ReminderScheduler.TYPE_IF_THEN_CUE -> {
            val plan = dao.getActiveIfThenPlansOnce().firstOrNull { it.id == cueId }
            if (plan != null && NotificationHelper.canSendRespectingCapAndQuietHours(dao)) {
              NotificationHelper.postNotification(
                context,
                NotificationHelper.CHANNEL_CUES,
                300 + plan.id.toInt(),
                "Saved plan cue",
                "If ${plan.cue} -> ${plan.action}",
              )
            }
          }
        }
        // Schedule next day/week occurrence
        ReminderScheduler.rescheduleAll(context)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
