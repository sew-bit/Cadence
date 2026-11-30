package com.example.ui.sheets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.NapEntity
import com.example.domain.SleepCalculator
import com.example.ui.CadenceUiState
import com.example.ui.CadenceViewModel
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun SleepLogSheet(
  state: CadenceUiState,
  onSaveSleep: (
    dateEpochDay: Long,
    bedtimeMillis: Long,
    wakeTimeMillis: Long,
    sleepOnsetMin: Int?,
    quality: Int,
    interruptions: List<Triple<Long, Int, String?>>,
  ) -> Unit,
  onAddNap: (Long, Long, Int) -> Unit,
  onDeleteNap: (Long) -> Unit,
  onClose: () -> Unit,
) {
  val zoneId = ZoneId.systemDefault()
  val today = state.today
  val todayDay = today.toEpochDay()
  val existing = state.sleepEntries.firstOrNull { it.dateEpochDay == todayDay }

  // Prefill from existing log or user's target bedtime (yesterday) & wake time (today)
  var bedtimeMin by remember(existing?.id) {
    mutableIntStateOf(
      existing?.let { SleepCalculator.epochMillisToMinutesFromMidnight(it.bedtimeEpochMillis, zoneId, false) }
        ?: state.bedtimeTargetMin
    )
  }
  var wakeMin by remember(existing?.id) {
    mutableIntStateOf(
      existing?.let { SleepCalculator.epochMillisToMinutesFromMidnight(it.wakeTimeEpochMillis, zoneId, false) }
        ?: state.wakeTimeMin
    )
  }
  var onsetMinText by remember(existing?.id) { mutableStateOf(existing?.sleepOnsetMin?.toString() ?: "") }
  var quality by remember(existing?.id) { mutableIntStateOf(existing?.quality ?: 3) }

  val existingInterruptions = remember(existing?.id, state.nightInterruptions) {
    if (existing == null) emptyList()
    else state.nightInterruptions.filter { it.sleepEntryId == existing.id }.map {
      val m = SleepCalculator.epochMillisToMinutesFromMidnight(it.approxTimeEpochMillis, zoneId, false)
      Triple(m, it.minutes, it.reason ?: "Other")
    }
  }
  var interruptions by remember(existingInterruptions) { mutableStateOf(existingInterruptions) }
  var showInterruptionDialog by remember { mutableStateOf(false) }
  var showNapDialog by remember { mutableStateOf(false) }

  // Compute live preview across midnight
  val bedtimeMillis = remember(bedtimeMin, wakeMin, today) {
    val bedLocalTime = LocalTime.of(bedtimeMin / 60, bedtimeMin % 60)
    val bedDate = if (bedtimeMin > wakeMin || bedtimeMin >= 12 * 60) today.minusDays(1) else today
    LocalDateTime.of(bedDate, bedLocalTime).atZone(zoneId).toInstant().toEpochMilli()
  }
  val wakeMillis = remember(wakeMin, today) {
    val wakeLocalTime = LocalTime.of(wakeMin / 60, wakeMin % 60)
    LocalDateTime.of(today, wakeLocalTime).atZone(zoneId).toInstant().toEpochMilli()
  }

  val timeInBedMin = ((wakeMillis - bedtimeMillis) / 60_000L).toInt().coerceAtLeast(0)
  val totalIntMin = interruptions.sumOf { it.second }
  val onsetVal = onsetMinText.toIntOrNull() ?: 0
  val estNightSleepMin = (timeInBedMin - onsetVal - totalIntMin).coerceAtLeast(0)
  val todayNaps = state.naps.filter { it.dateEpochDay == todayDay }
  val est24hTotalMin = estNightSleepMin + todayNaps.sumOf { it.durationMinutes }

  val tip = remember(todayDay) {
    SleepCalculator.sleepHygieneTips[(todayDay % SleepCalculator.sleepHygieneTips.size).toInt()]
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("Sleep log", style = MaterialTheme.typography.headlineSmall)

    // Summary stats card (7d / 30d + SD consistency)
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          "Time in bed: ${SleepCalculator.formatDuration(timeInBedMin)} · Est. night: ${SleepCalculator.formatDuration(estNightSleepMin)} · 24h total: ${SleepCalculator.formatDuration(est24hTotalMin)}",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
        )
        val avg7 = state.sleepStats.avg7Day24hMinutes?.let { SleepCalculator.formatDuration(it) } ?: "—"
        val avg30 = state.sleepStats.avg30Day24hMinutes?.let { SleepCalculator.formatDuration(it) } ?: "—"
        val wakeSd = state.sleepStats.wakeConsistencySdMinutes7d?.let { "±${it}m" } ?: "—"
        val bedSd = state.sleepStats.bedtimeConsistencySdMinutes7d?.let { "±${it}m" } ?: "—"
        Text(
          "7d avg: $avg7 · 30d avg: $avg30 · Wake SD: $wakeSd · Bed SD: $bedSd",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Bedtime & Wake time steppers
    TimeStepperRow(
      label = "Lights out (bedtime)",
      minutesOfDay = bedtimeMin,
      tagPrefix = "bedtime",
      onChange = { bedtimeMin = it },
    )
    TimeStepperRow(
      label = "Wake time",
      minutesOfDay = wakeMin,
      tagPrefix = "waketime",
      onChange = { wakeMin = it },
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = onsetMinText,
        onValueChange = { onsetMinText = it.filter { ch -> ch.isDigit() } },
        label = { Text("Onset delay (min, opt)") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      Column(modifier = Modifier.weight(1.2f)) {
        Text("Sleep quality (1–5)", style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          (1..5).forEach { q ->
            FilterChip(
              selected = quality == q,
              onClick = { quality = q },
              label = { Text("$q") },
            )
          }
        }
      }
    }

    // Night interruptions
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Night interruptions (${interruptions.size})", style = MaterialTheme.typography.titleSmall)
      TextButton(onClick = { showInterruptionDialog = true }, modifier = Modifier.testTag("add_interruption_button")) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Add")
      }
    }
    interruptions.forEachIndexed { idx, (minOfDay, mins, reason) ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "${CadenceViewModel.formatMin(minOfDay)} · ${mins}m ($reason)",
          style = MaterialTheme.typography.bodySmall,
        )
        IconButton(onClick = { interruptions = interruptions.filterIndexed { i, _ -> i != idx } }) {
          Icon(Icons.Default.DeleteOutline, contentDescription = "Remove interruption")
        }
      }
    }

    // Naps
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Today's naps (${todayNaps.size})", style = MaterialTheme.typography.titleSmall)
      TextButton(onClick = { showNapDialog = true }, modifier = Modifier.testTag("add_nap_button")) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Quick-add nap")
      }
    }
    todayNaps.forEach { nap: NapEntity ->
      val startLabel = Instant.ofEpochMilli(nap.startEpochMillis).atZone(zoneId).toLocalTime()
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "${"%02d:%02d".format(startLabel.hour, startLabel.minute)} · ${nap.durationMinutes} min",
          style = MaterialTheme.typography.bodySmall,
        )
        IconButton(onClick = { onDeleteNap(nap.id) }) {
          Icon(Icons.Default.DeleteOutline, contentDescription = "Delete nap")
        }
      }
    }

    // Sleep hygiene tip
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
      shape = MaterialTheme.shapes.small,
    ) {
      Text(
        "Tip: $tip",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(12.dp),
      )
    }

    Button(
      onClick = {
        val mappedInterruptions = interruptions.map { (m, mins, reason) ->
          val intDate = if (m >= 12 * 60 && m > wakeMin) today.minusDays(1) else today
          val ts = LocalDateTime.of(intDate, LocalTime.of(m / 60, m % 60)).atZone(zoneId).toInstant().toEpochMilli()
          Triple(ts, mins, reason)
        }
        onSaveSleep(todayDay, bedtimeMillis, wakeMillis, onsetMinText.toIntOrNull(), quality, mappedInterruptions)
      },
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_sleep_button"),
    ) {
      Text("Save sleep log")
    }
  }

  if (showInterruptionDialog) {
    var intMin by remember { mutableIntStateOf(2 * 60 + 30) }
    var durationText by remember { mutableStateOf("15") }
    var reason by remember { mutableStateOf("Bathroom") }
    AlertDialog(
      onDismissRequest = { showInterruptionDialog = false },
      title = { Text("Add night interruption") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          TimeStepperRow("Approx time", intMin, "int_time") { intMin = it }
          OutlinedTextField(
            value = durationText,
            onValueChange = { durationText = it.filter { c -> c.isDigit() } },
            label = { Text("Minutes awake") },
            singleLine = true,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Noise", "Bathroom", "Thoughts", "Other").forEach { r ->
              FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r) })
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val d = durationText.toIntOrNull() ?: 10
          interruptions = interruptions + Triple(intMin, d, reason)
          showInterruptionDialog = false
        }) { Text("Add") }
      },
      dismissButton = { TextButton(onClick = { showInterruptionDialog = false }) { Text("Cancel") } },
    )
  }

  if (showNapDialog) {
    var durationText by remember { mutableStateOf("20") }
    AlertDialog(
      onDismissRequest = { showNapDialog = false },
      title = { Text("Add daytime nap") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 20, 30, 45).forEach { preset ->
              FilterChip(
                selected = durationText == preset.toString(),
                onClick = { durationText = preset.toString() },
                label = { Text("${preset}m") },
              )
            }
          }
          OutlinedTextField(
            value = durationText,
            onValueChange = { durationText = it.filter { c -> c.isDigit() } },
            label = { Text("Duration (minutes)") },
            singleLine = true,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = {
          val mins = (durationText.toIntOrNull() ?: 20).coerceAtLeast(1)
          onAddNap(todayDay, System.currentTimeMillis() - mins * 60_000L, mins)
          showNapDialog = false
        }) { Text("Save nap") }
      },
      dismissButton = { TextButton(onClick = { showNapDialog = false }) { Text("Cancel") } },
    )
  }
}

@Composable
fun TimeStepperRow(
  label: String,
  minutesOfDay: Int,
  tagPrefix: String,
  onChange: (Int) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      FilledTonalButton(
        onClick = { onChange(((minutesOfDay - 15) + 1440) % 1440) },
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = Modifier.testTag("${tagPrefix}_minus"),
      ) { Text("-15m") }
      Text(
        CadenceViewModel.formatMin(minutesOfDay),
        style = MaterialTheme.typography.titleMedium,
      )
      FilledTonalButton(
        onClick = { onChange((minutesOfDay + 15) % 1440) },
        contentPadding = PaddingValues(horizontal = 10.dp),
        modifier = Modifier.testTag("${tagPrefix}_plus"),
      ) { Text("+15m") }
    }
  }
}
