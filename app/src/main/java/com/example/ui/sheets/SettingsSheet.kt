package com.example.ui.sheets

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.SettingsKeys
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.ui.CadenceUiState
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsSheet(
  state: CadenceUiState,
  onUpdateSetting: (String, String, Boolean) -> Unit,
  onUpdateExamSetting: (Long?, Int) -> Unit,
  onSetPin: (String) -> Unit,
  onRemovePin: () -> Unit,
  onSetBiometric: (Boolean) -> Unit,
  onExportBackup: suspend (String) -> ByteArray,
  onRestoreBackup: (ByteArray, String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var examDaysFromNow by remember(state.examSetting.examDateEpochDay) {
    mutableStateOf(
      state.examSetting.examDateEpochDay?.let { (it - state.today.toEpochDay()).toString() } ?: ""
    )
  }
  var dailyCapText by remember(state.examSetting.dailyReviewCapMin) {
    mutableStateOf(state.examSetting.dailyReviewCapMin.toString())
  }
  var notifCapText by remember(state.notifDailyCap) {
    mutableStateOf(state.notifDailyCap.toString())
  }

  var showPinDialog by remember { mutableStateOf(false) }
  var showBackupPassphraseDialog by remember { mutableStateOf<String?>(null) } // "export" or "import"
  var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }

  val exportBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    onResult = { uri ->
      if (uri != null && pendingImportBytes != null) {
        context.contentResolver.openOutputStream(uri)?.use { it.write(pendingImportBytes!!) }
        pendingImportBytes = null
        onShowMessage("Encrypted backup saved.")
      }
    },
  )

  val importBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri ->
      if (uri != null) {
        pendingImportBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (pendingImportBytes != null) showBackupPassphraseDialog = "import"
      }
    },
  )

  val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
  val ignoringBattery = pm.isIgnoringBatteryOptimizations(context.packageName)
  val exactAlarmOk = ReminderScheduler.canScheduleExact(context)
  val notifOk = NotificationHelper.hasNotificationPermission(context)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Settings", style = MaterialTheme.typography.headlineSmall)

    // Phase progression
    Text("Active Phase (unlock early anytime)", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      (1..4).forEach { p ->
        FilterChip(
          selected = state.phase == p,
          onClick = { onUpdateSetting(SettingsKeys.CURRENT_PHASE, p.toString(), true) },
          label = { Text("Week $p") },
          modifier = Modifier.testTag("phase_chip_$p"),
        )
      }
    }

    // Theme mode
    Text("Appearance", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      ThemeMode.entries.forEach { mode ->
        FilterChip(
          selected = state.themeMode == mode,
          onClick = { onUpdateSetting(SettingsKeys.THEME_MODE, mode.name, false) },
          label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
        )
      }
    }

    HorizontalDivider()

    // Sleep & Quiet Hours
    Text("Schedule & Quiet Hours", style = MaterialTheme.typography.titleSmall)
    TimeStepperRow("Target wake time", state.wakeTimeMin, "set_wake") {
      onUpdateSetting(SettingsKeys.WAKE_TIME_MIN, it.toString(), true)
    }
    TimeStepperRow("Target bedtime", state.bedtimeTargetMin, "set_bed") {
      onUpdateSetting(SettingsKeys.BEDTIME_TARGET_MIN, it.toString(), true)
    }
    TimeStepperRow("Quiet hours start", state.quietStartMin, "set_quiet") {
      onUpdateSetting(SettingsKeys.QUIET_START_MIN, it.toString(), true)
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = notifCapText,
        onValueChange = { notifCapText = it.filter { c -> c.isDigit() } },
        label = { Text("Daily notification cap") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      Button(onClick = {
        val c = (notifCapText.toIntOrNull() ?: 5).coerceIn(1, 20)
        onUpdateSetting(SettingsKeys.NOTIF_DAILY_CAP, c.toString(), false)
        onShowMessage("Notification cap updated.")
      }) { Text("Save") }
    }

    HorizontalDivider()

    // Exam settings
    Text("Exam & Revision Cap", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = examDaysFromNow,
        onValueChange = { examDaysFromNow = it.filter { c -> c.isDigit() } },
        label = { Text("Days until exam (blank = unset)") },
        singleLine = true,
        modifier = Modifier.weight(1.2f),
      )
      OutlinedTextField(
        value = dailyCapText,
        onValueChange = { dailyCapText = it.filter { c -> c.isDigit() } },
        label = { Text("Rev cap (min)") },
        singleLine = true,
        modifier = Modifier.weight(0.8f),
      )
    }
    Button(
      onClick = {
        val examEpoch = examDaysFromNow.toLongOrNull()?.let { LocalDate.now().toEpochDay() + it }
        val cap = (dailyCapText.toIntOrNull() ?: 45).coerceIn(10, 240)
        onUpdateExamSetting(examEpoch, cap)
      },
      modifier = Modifier.fillMaxWidth(),
    ) { Text("Apply exam & cap settings") }

    HorizontalDivider()

    // Reminder Reliability & Battery Optimization Guide
    Text("Reminder Reliability & Doze", style = MaterialTheme.typography.titleSmall)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          "Notifications: ${if (notifOk) "Allowed" else "Permission needed"} · Exact alarms: ${if (exactAlarmOk) "Allowed" else "Needs permission"} · Battery unrestricted: ${if (ignoringBattery) "Yes" else "Optimized"}",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          "For reliable morning & evening reminders across Doze mode, allow exact alarms and set Battery usage to Unrestricted.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (!ignoringBattery) {
            OutlinedButton(onClick = {
              val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
              }
              runCatching { context.startActivity(intent) }.onFailure {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
              }
            }) { Text("Battery guide") }
          }
          if (!exactAlarmOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            OutlinedButton(onClick = {
              val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
              }
              runCatching { context.startActivity(intent) }
            }) { Text("Allow exact alarms") }
          }
        }
      }
    }

    HorizontalDivider()

    // Privacy & Security
    Text("Privacy & Lock", style = MaterialTheme.typography.titleSmall)
    Text(
      "Offline-only (no INTERNET permission), SQLCipher + Android Keystore encryption, cloud backup disabled.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Hide from screenshots & recents", style = MaterialTheme.typography.bodyMedium)
        Text(
          "Uses FLAG_SECURE (automatically off on emulators unless enabled)",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = state.screenPrivacySecure,
        onCheckedChange = { enabled ->
          onUpdateSetting(SettingsKeys.SCREEN_PRIVACY_SECURE, enabled.toString(), false)
        },
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = { showPinDialog = true },
        modifier = Modifier.testTag("configure_pin_button"),
      ) {
        Text(if (state.isPinConfigured) "Change PIN" else "Set launch PIN")
      }
      if (state.isPinConfigured) {
        OutlinedButton(onClick = onRemovePin) { Text("Remove PIN") }
      }
    }
    if (state.isPinConfigured) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Allow biometric unlock", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = state.biometricEnabled, onCheckedChange = onSetBiometric)
      }
    }

    HorizontalDivider()

    // Encrypted Local Backup
    Text("Encrypted Local Backup", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FilledTonalButton(
        onClick = { showBackupPassphraseDialog = "export" },
        modifier = Modifier.weight(1f),
      ) { Text("Export (.cadence)") }
      OutlinedButton(
        onClick = { importBackupLauncher.launch(arrayOf("*/*")) },
        modifier = Modifier.weight(1f),
      ) { Text("Import (.cadence)") }
    }
  }

  if (showPinDialog) {
    var pinInput by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showPinDialog = false },
      title = { Text("Set 4–6 digit PIN") },
      text = {
        OutlinedTextField(
          value = pinInput,
          onValueChange = { if (it.length <= 6) pinInput = it.filter { c -> c.isDigit() } },
          label = { Text("PIN (4–6 digits)") },
          singleLine = true,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (pinInput.length in 4..6) {
              onSetPin(pinInput)
              showPinDialog = false
            }
          },
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } },
    )
  }

  showBackupPassphraseDialog?.let { mode ->
    var pass by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showBackupPassphraseDialog = null },
      title = { Text(if (mode == "export") "Encrypt backup file" else "Decrypt backup file") },
      text = {
        OutlinedTextField(
          value = pass,
          onValueChange = { pass = it },
          label = { Text("Backup passphrase") },
          singleLine = true,
        )
      },
      confirmButton = {
        TextButton(onClick = {
          if (pass.isNotBlank()) {
            if (mode == "export") {
              showBackupPassphraseDialog = null
              scope.launch {
                pendingImportBytes = onExportBackup(pass)
                exportBackupLauncher.launch("cadence_backup_${LocalDate.now()}.cadence")
              }
            } else {
              val bytes = pendingImportBytes
              pendingImportBytes = null
              showBackupPassphraseDialog = null
              if (bytes != null) onRestoreBackup(bytes, pass)
            }
          }
        }) { Text(if (mode == "export") "Export" else "Restore") }
      },
      dismissButton = { TextButton(onClick = { showBackupPassphraseDialog = null }) { Text("Cancel") } },
    )
  }
}
