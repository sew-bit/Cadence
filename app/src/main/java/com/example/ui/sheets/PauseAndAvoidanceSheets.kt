package com.example.ui.sheets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.CadenceUiState

@Composable
fun PauseSheet(
  state: CadenceUiState,
  onToggleTimer: () -> Unit,
  onResetTimer: () -> Unit,
  onSaveUrge: (before: Int, after: Int?, redirectUsed: String?, passed: String, trigger: String?) -> Unit,
  onOpenLapseReview: () -> Unit,
  onOpenStudyQuick: () -> Unit,
  onOpenEnglishQuick: () -> Unit,
) {
  var urgeBefore by remember { mutableFloatStateOf(6f) }
  var urgeAfter by remember { mutableFloatStateOf(3f) }
  var selectedRedirect by remember { mutableStateOf<String?>(null) }
  var passed by remember { mutableStateOf("yes") }
  var trigger by remember { mutableStateOf<String?>(null) }

  val mins = state.pauseRemainingSeconds / 60
  val secs = state.pauseRemainingSeconds % 60

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("Pause: ride out an urge", style = MaterialTheme.typography.headlineSmall)
    Text(
      "Urges crest and fall like waves when you don't feed or fight them. Give yourself 10 minutes.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    // 10-minute timer
    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text("PAUSE TIMER", style = MaterialTheme.typography.labelSmall)
          Text("%02d:%02d".format(mins, secs), style = MaterialTheme.typography.displaySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(onClick = onToggleTimer, modifier = Modifier.testTag("pause_timer_toggle")) {
            Text(if (state.pauseTimerRunning) "Pause" else "Start 10m")
          }
          TextButton(onClick = onResetTimer) { Text("Reset") }
        }
      }
    }

    // 4 concrete redirects
    Text("Shift state with one redirect:", style = MaterialTheme.typography.titleSmall)
    val redirects = listOf("20 pushups", "Flashcard review", "Short walk", "5-min English task")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      redirects.take(2).forEach { r ->
        FilterChip(
          selected = selectedRedirect == r,
          onClick = {
            selectedRedirect = r
            if (r == "Flashcard review") onOpenStudyQuick()
          },
          label = { Text(r) },
          modifier = Modifier.weight(1f),
        )
      }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      redirects.drop(2).forEach { r ->
        FilterChip(
          selected = selectedRedirect == r,
          onClick = {
            selectedRedirect = r
            if (r == "5-min English task") onOpenEnglishQuick()
          },
          label = { Text(r) },
          modifier = Modifier.weight(1f),
        )
      }
    }

    // Before/After sliders
    Text("Intensity before: ${urgeBefore.toInt()}/10", style = MaterialTheme.typography.bodySmall)
    Slider(value = urgeBefore, onValueChange = { urgeBefore = it }, valueRange = 0f..10f, steps = 9)
    Text("Intensity after: ${urgeAfter.toInt()}/10", style = MaterialTheme.typography.bodySmall)
    Slider(value = urgeAfter, onValueChange = { urgeAfter = it }, valueRange = 0f..10f, steps = 9)

    Text("Did the urge pass?", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("yes" to "Yes", "partly" to "Partly", "no" to "No").forEach { (k, lbl) ->
        FilterChip(selected = passed == k, onClick = { passed = k }, label = { Text(lbl) })
      }
    }

    Text("Trigger (optional):", style = MaterialTheme.typography.titleSmall)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("boredom", "stress", "loneliness").forEach { t ->
        FilterChip(selected = trigger == t, onClick = { trigger = if (trigger == t) null else t }, label = { Text(t.replaceFirstChar { it.uppercase() }) })
      }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("tiredness", "late-night", "other").forEach { t ->
        FilterChip(selected = trigger == t, onClick = { trigger = if (trigger == t) null else t }, label = { Text(t.replaceFirstChar { it.uppercase() }) })
      }
    }

    if (state.behaviorInsights?.showClinicalSupportSuggestion == true) {
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
      ) {
        Text(
          "If distress, persistent low mood, or unmanageable urges continue, consider talking with a clinician or therapist — you don't have to carry this alone.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(onClick = onOpenLapseReview) {
        Text("Had a lapse? Quick review")
      }
      Button(
        onClick = { onSaveUrge(urgeBefore.toInt(), urgeAfter.toInt(), selectedRedirect, passed, trigger) },
        modifier = Modifier.testTag("save_pause_log_button"),
      ) {
        Text("Save check-in")
      }
    }
  }
}

@Composable
fun LapseReviewSheet(
  onSaveLapse: (ledUpTo: String, trigger: String, changePlan: String, nextIfThen: String) -> Unit,
) {
  var ledUpTo by remember { mutableStateOf("") }
  var trigger by remember { mutableStateOf("") }
  var changePlan by remember { mutableStateOf("") }
  var nextIfThen by remember { mutableStateOf("") }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("Quick review (no blame)", style = MaterialTheme.typography.headlineSmall)
    Text(
      "A lapse is just data — nothing resets to zero. Four brief notes to adjust tomorrow's environment.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
      value = ledUpTo,
      onValueChange = { ledUpTo = it },
      label = { Text("1. What led up to it?") },
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = trigger,
      onValueChange = { trigger = it },
      label = { Text("2. What was the trigger?") },
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = changePlan,
      onValueChange = { changePlan = it },
      label = { Text("3. What will I change?") },
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = nextIfThen,
      onValueChange = { nextIfThen = it },
      label = { Text("4. What is my next if-then plan?") },
      modifier = Modifier.fillMaxWidth(),
    )

    Button(
      onClick = { onSaveLapse(ledUpTo, trigger, changePlan, nextIfThen) },
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_lapse_review_button"),
    ) {
      Text("Save review")
    }
  }
}

@Composable
fun AvoidanceSheet(
  state: CadenceUiState,
  topicId: Long?,
  onSaveAvoidance: (
    topicId: Long?,
    thought: String,
    feeling: String,
    body: String,
    behavior: String,
    balancedThought: String,
    firstStep: String,
    cue: String?,
    reminderHour: Int?,
    reminderMinute: Int?,
    startFiveMinNow: Boolean,
  ) -> Unit,
) {
  val topicName = state.topics.firstOrNull { it.id == topicId }?.name ?: "this topic"
  var thought by remember { mutableStateOf("It's too much to finish right now") }
  var feeling by remember { mutableStateOf("Overwhelmed") }
  var body by remember { mutableStateOf("Tension") }
  var behavior by remember { mutableStateOf("Checked phone / drifted") }
  var balancedThought by remember { mutableStateOf("I only need 5 minutes to get started, not master the whole chapter today.") }
  var firstStep by remember { mutableStateOf("Open $topicName and write only the headings") }
  var cue by remember { mutableStateOf("") }
  var addReminder by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("I'm avoiding — 1-min reset", style = MaterialTheme.typography.headlineSmall)

    // Self-compassion line
    Surface(
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
      shape = MaterialTheme.shapes.small,
    ) {
      Text(
        "Avoidance is a normal stress reflex before hard work — noticing it is already a win.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(10.dp),
      )
    }

    // 1. CBT 4-part grid
    Text("1. CBT check-in", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Too much", "I'll fail", "Too tired").forEach { chip ->
        FilterChip(selected = thought.contains(chip, true), onClick = { thought = chip }, label = { Text(chip) })
      }
    }
    OutlinedTextField(value = thought, onValueChange = { thought = it }, label = { Text("Thought: what am I telling myself?") }, modifier = Modifier.fillMaxWidth())

    Text("Feeling:", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Anxious", "Bored", "Overwhelmed", "Tired").forEach { f ->
        FilterChip(selected = feeling == f, onClick = { feeling = f }, label = { Text(f) })
      }
    }

    Text("Body:", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Tension", "Restlessness", "Heaviness", "Other").forEach { b ->
        FilterChip(selected = body == b, onClick = { body = b }, label = { Text(b) })
      }
    }

    OutlinedTextField(value = behavior, onValueChange = { behavior = it }, label = { Text("Behavior: what did I do instead?") }, modifier = Modifier.fillMaxWidth())

    // 2. Balanced thought + ACT defusion cue
    OutlinedTextField(
      value = balancedThought,
      onValueChange = { balancedThought = it },
      label = { Text("2. Balanced thought (or ACT: 'I notice I'm having the thought...')") },
      modifier = Modifier.fillMaxWidth(),
    )

    // 3. Task shrinking
    OutlinedTextField(
      value = firstStep,
      onValueChange = { firstStep = it },
      label = { Text("3. 5-minute first step") },
      modifier = Modifier.fillMaxWidth(),
    )

    // 4. Implementation intention
    OutlinedTextField(
      value = cue,
      onValueChange = { cue = it },
      label = { Text("4. If [time or place cue], then I will do step above (opt)") },
      modifier = Modifier.fillMaxWidth(),
    )
    if (cue.isNotBlank()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = addReminder, onCheckedChange = { addReminder = it })
        Text("Set daily cue reminder (19:00)", style = MaterialTheme.typography.bodySmall)
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = {
          onSaveAvoidance(
            topicId, thought, feeling, body, behavior, balancedThought, firstStep,
            cue.takeIf { it.isNotBlank() }, if (addReminder) 19 else null, if (addReminder) 0 else null, false
          )
        },
        modifier = Modifier.weight(1f),
      ) { Text("Save only") }
      Button(
        onClick = {
          onSaveAvoidance(
            topicId, thought, feeling, body, behavior, balancedThought, firstStep,
            cue.takeIf { it.isNotBlank() }, if (addReminder) 19 else null, if (addReminder) 0 else null, true
          )
        },
        modifier = Modifier.weight(1.3f).testTag("start_5min_step_button"),
      ) { Text("Start 5-min step now") }
    }
  }
}
