package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.db.CadenceDatabase
import com.example.data.db.SeedLoader

class CadenceDailySyncWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    return try {
      val dao = CadenceDatabase.getInstance(applicationContext).dao()
      SeedLoader.seedIfEmpty(applicationContext, dao)
      NotificationHelper.createChannels(applicationContext)
      ReminderScheduler.rescheduleAll(applicationContext)
      Result.success()
    } catch (_: Exception) {
      Result.retry()
    }
  }
}
