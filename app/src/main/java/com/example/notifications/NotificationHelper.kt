package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppSettingEntity
import com.example.data.db.CadenceDao
import com.example.data.db.SettingsKeys
import java.time.LocalDate
import java.time.LocalTime

object NotificationHelper {
  const val CHANNEL_REVISION = "channel_revision"
  const val CHANNEL_EXERCISE = "channel_exercise"
  const val CHANNEL_SLEEP = "channel_sleep"
  const val CHANNEL_WEEKLY = "channel_weekly"
  const val CHANNEL_CUES = "channel_cues"

  fun createChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channels = listOf(
      NotificationChannel(CHANNEL_REVISION, "Study Revisions", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Evening preview and daily reminders for scheduled topic revisions"
      },
      NotificationChannel(CHANNEL_EXERCISE, "Movement Prompts", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Short morning and mid-day movement cues"
      },
      NotificationChannel(CHANNEL_SLEEP, "Sleep & Wind-down", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Morning sleep log and evening wind-down reminders"
      },
      NotificationChannel(CHANNEL_WEEKLY, "Weekly Review", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Weekly 5-minute check-in reminder"
      },
      NotificationChannel(CHANNEL_CUES, "Plan Cues", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Saved if-then implementation intention cues"
      },
    )
    channels.forEach { manager.createNotificationChannel(it) }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else true
  }

  fun isWithinQuietHours(
    nowTime: LocalTime,
    quietStartMin: Int,
    wakeTimeMin: Int,
  ): Boolean {
    val nowMin = nowTime.hour * 60 + nowTime.minute
    return if (quietStartMin > wakeTimeMin) {
      nowMin >= quietStartMin || nowMin < wakeTimeMin
    } else if (quietStartMin < wakeTimeMin) {
      nowMin in quietStartMin until wakeTimeMin
    } else false
  }

  suspend fun canSendRespectingCapAndQuietHours(
    dao: CadenceDao,
    ignoreQuietHours: Boolean = false,
  ): Boolean {
    val settings = dao.getSettingsOnce().associate { it.key to it.value }
    val quietStart = settings[SettingsKeys.QUIET_START_MIN]?.toIntOrNull() ?: (22 * 60 + 30)
    val wakeMin = settings[SettingsKeys.WAKE_TIME_MIN]?.toIntOrNull() ?: (6 * 60 + 30)
    val cap = settings[SettingsKeys.NOTIF_DAILY_CAP]?.toIntOrNull() ?: 5

    if (!ignoreQuietHours && isWithinQuietHours(LocalTime.now(), quietStart, wakeMin)) {
      return false
    }

    val todayDay = LocalDate.now().toEpochDay().toString()
    val sentDay = settings[SettingsKeys.NOTIF_SENT_DAY]
    val sentCount = if (sentDay == todayDay) {
      settings[SettingsKeys.NOTIF_SENT_COUNT]?.toIntOrNull() ?: 0
    } else 0

    if (sentCount >= cap) return false

    dao.putSetting(AppSettingEntity(SettingsKeys.NOTIF_SENT_DAY, todayDay))
    dao.putSetting(AppSettingEntity(SettingsKeys.NOTIF_SENT_COUNT, (sentCount + 1).toString()))
    return true
  }

  fun postNotification(
    context: Context,
    channelId: String,
    notificationId: Int,
    title: String,
    body: String,
  ) {
    if (!hasNotificationPermission(context)) return
    val openIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pending = PendingIntent.getActivity(
      context,
      notificationId,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = NotificationCompat.Builder(context, channelId)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(pending)
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)

    try {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    } catch (_: SecurityException) {
      // Permission revoked concurrently
    }
  }
}
