package com.example

import android.app.Application
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.work.WorkManager
import com.example.data.db.CadenceDatabase
import com.example.data.repository.CadenceRepository
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CadenceApplication : Application() {
  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val database: CadenceDatabase by lazy { CadenceDatabase.getInstance(this) }
  val repository: CadenceRepository by lazy { CadenceRepository(database.dao()) }

  override fun onCreate() {
    super.onCreate()
    NotificationHelper.createChannels(this)
    if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
      return
    }
    Handler(Looper.getMainLooper()).post {
      if (WorkManager.isInitialized()) {
        ReminderScheduler.ensureWorkManagerScheduled(this)
      }
    }
    appScope.launch {
      runCatching {
        repository.ensureSeeded(this@CadenceApplication)
        ReminderScheduler.rescheduleAll(this@CadenceApplication)
      }
    }
  }
}
