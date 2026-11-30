package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootAndTimeReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (
      action == Intent.ACTION_BOOT_COMPLETED ||
      action == Intent.ACTION_MY_PACKAGE_REPLACED ||
      action == Intent.ACTION_TIMEZONE_CHANGED ||
      action == Intent.ACTION_TIME_CHANGED
    ) {
      val pendingResult = goAsync()
      CoroutineScope(Dispatchers.IO).launch {
        try {
          NotificationHelper.createChannels(context)
          ReminderScheduler.ensureWorkManagerScheduled(context)
          ReminderScheduler.rescheduleAll(context)
        } finally {
          pendingResult.finish()
        }
      }
    }
  }
}
