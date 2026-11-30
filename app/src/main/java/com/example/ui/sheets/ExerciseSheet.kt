package com.example.ui.sheets

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.CadenceUiState

@Composable
fun ExerciseSheet(
  state: CadenceUiState,
  onToggleTimer: () -> Unit,
  onResetTimer: () -> Unit,
  onLogExercise: (type: String, minutes: Int?, promptId: Long?) -> Unit,
  onClose: () -> Unit,
) {
  val todayPrompt = remember(state.exercisePrompts, state.today) {
    if (state.exercisePrompts.isEmpty()) null
    else state.exercisePrompts[(state.today.toEpochDay() % state.exercisePrompts.size).toInt()]
  }
  var selectedType by remember { mutableStateOf("Solo Muay Thai") }
  var minutesText by remember { mutableStateOf("10") }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("Movement", style = MaterialTheme.typography.headlineSmall)
        Text(
          "${state.weeklyExerciseCount} sessions · ${state.weeklyExerciseMinutes} / 150 min this week",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Tiny prompt card with auto-progression
    if (todayPrompt != null) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("TODAY'S TINY PROMPT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
          Text(
            "${todayPrompt.repsCurrent} ${todayPrompt.type} — then stop if you want.",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            todayPrompt.text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          TextButton(
            onClick = { onLogExercise(todayPrompt.type, 2, todayPrompt.id) },
            modifier = Modifier.testTag("log_tiny_prompt_button"),
          ) {
            Text("Done tiny prompt (1 tap)")
          }
        }
      }
    }

    // 10-minute timer
    val mins = state.exerciseRemainingSeconds / 60
    val secs = state.exerciseRemainingSeconds % 60
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("10-min movement timer", style = MaterialTheme.typography.titleSmall)
          Text("%02d:%02d".format(mins, secs), style = MaterialTheme.typography.headlineMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(onClick = onToggleTimer) {
            Text(if (state.exerciseTimerRunning) "Pause" else "Start")
          }
          TextButton(onClick = onResetTimer) { Text("Reset") }
        }
      }
    }

    Text("Or log a session:", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Solo Muay Thai", "Walk", "Strength", "Pushups/Core").forEach { t ->
        FilterChip(
          selected = selectedType == t,
          onClick = { selectedType = t },
          label = { Text(t) },
        )
      }
    }

    OutlinedTextField(
      value = minutesText,
      onValueChange = { minutesText = it.filter { c -> c.isDigit() } },
      label = { Text("Minutes (optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )

    Button(
      onClick = { onLogExercise(selectedType, minutesText.toIntOrNull(), null) },
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_exercise_button"),
    ) {
      Text("Log movement session")
    }
  }
}
