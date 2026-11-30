package com.example.ui.sheets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.VocabCardEntity
import com.example.domain.SleepCalculator
import com.example.ui.CadenceUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ProgressAndInsightsSheet(
  state: CadenceUiState,
  onClose: () -> Unit,
) {
  val prog = state.studyProgress
  val ins = state.behaviorInsights

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Progress & Insights", style = MaterialTheme.typography.headlineSmall)

    if (prog != null) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Study coverage & retention", style = MaterialTheme.typography.titleMedium)
          Text(
            "A-tier: ${prog.coveredATopics}/${prog.totalATopics} · B-tier: ${prog.coveredBTopics}/${prog.totalBTopics} · C-tier: ${prog.coveredCTopics}/${prog.totalCTopics}",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            "Revision depth — 2x+: ${prog.revised2xPlusCount} · 3x+: ${prog.revised3xPlusCount} · 4x: ${prog.revised4xCount}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val onTime = prog.reviewsOnTimePercent?.let { "$it%" } ?: "—"
          val easyPct = prog.easyRatingPercent?.let { "$it%" } ?: "—"
          Text(
            "Reviews on time: $onTime · 'Easy' rating share: $easyPct",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val estDate = prog.estimatedACompletionDate?.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
          Text(
            text = if (estDate != null) {
              "Pace estimate (${String.format("%.2f", prog.rolling14DayTopicsPerDay)} topics/day over 14d): A-tier covered by $estDate"
            } else {
              "Estimate: log new topics over a few days to project A-tier completion date."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      Text("By system", style = MaterialTheme.typography.titleSmall)
      prog.systemCoverages.forEach { sysCov ->
        val frac = if (sysCov.totalAll == 0) 0f else sysCov.coveredAll.toFloat() / sysCov.totalAll
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(sysCov.system.name, style = MaterialTheme.typography.bodyMedium)
            Text(
              "A ${sysCov.coveredA}/${sysCov.totalA} · All ${sysCov.overallPercent}%",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          LinearProgressIndicator(
            progress = { frac },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
          )
        }
      }
    }

    if (state.phase >= 3 && ins != null) {
      HorizontalDivider()
      Text("On-device behavior patterns", style = MaterialTheme.typography.titleMedium)
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val daysSince = ins.daysSinceLastLapse?.let { "$it day(s)" } ?: "None logged"
          Text(
            "Days since last lapse: $daysSince · Urges resisted: ${ins.urgesResistedCount} · Lapse-free this month: ${ins.lapseFreePercentThisMonth}%",
            style = MaterialTheme.typography.bodyMedium,
          )
          ins.peakUrgeWindow?.let {
            Text("Most common urge window: $it", style = MaterialTheme.typography.bodySmall)
          }
          ins.topUrgeTrigger?.let {
            Text("Top trigger: $it", style = MaterialTheme.typography.bodySmall)
          }
          ins.shortSleepUrgeNote?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
          }
          if (ins.avoidanceCount > 0) {
            Text(
              "Avoidance logs: ${ins.avoidanceCount} · Top feeling: ${ins.topAvoidanceFeeling ?: "—"} · Top thought: ${ins.topAvoidanceThought ?: "—"}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (!ins.hasThreeWeeksData) {
            Text(
              "Full correlation trends stabilize after ~3 weeks of logs.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (ins.showClinicalSupportSuggestion) {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = MaterialTheme.shapes.small,
        ) {
          Text(
            "Notice: repeated low mood or frequent avoidance/urges showed up recently even with effort. Consider speaking with a clinician or therapist for support.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }

    Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
  }
}

@Composable
fun EnglishSheet(
  state: CadenceUiState,
  onLogTask: (type: String, minutes: Int?, note: String) -> Unit,
  onAddVocab: (term: String, sentence: String) -> Unit,
  onReviewVocab: (VocabCardEntity, Boolean) -> Unit,
) {
  var selectedType by remember { mutableStateOf("speaking") }
  var minsText by remember { mutableStateOf("15") }
  var note by remember { mutableStateOf("") }
  var term by remember { mutableStateOf("") }
  var sentence by remember { mutableStateOf("") }

  val todayDay = state.today.toEpochDay()
  val dueCards = state.vocabCards.filter { it.nextDueEpochDay <= todayDay }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("English consistency", style = MaterialTheme.typography.headlineSmall)
    Text(
      "Lightweight daily practice: 15m shadowing aloud, 20–30m medical talk listening, 5–10 vocab sentences.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("speaking" to "Speaking (15m)", "listening" to "Listening", "weekly_talk" to "2m Talk").forEach { (k, lbl) ->
        FilterChip(selected = selectedType == k, onClick = { selectedType = k }, label = { Text(lbl) })
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = minsText,
        onValueChange = { minsText = it.filter { c -> c.isDigit() } },
        label = { Text("Min") },
        singleLine = true,
        modifier = Modifier.weight(0.6f),
      )
      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Clip / talk note") },
        singleLine = true,
        modifier = Modifier.weight(1.4f),
      )
    }

    Button(
      onClick = {
        onLogTask(selectedType, minsText.toIntOrNull(), note)
        note = ""
      },
      modifier = Modifier.fillMaxWidth().testTag("log_english_task_button"),
    ) { Text("Log practice") }

    HorizontalDivider()
    Text("Vocab cards (${dueCards.size} due today)", style = MaterialTheme.typography.titleSmall)

    dueCards.take(3).forEach { card ->
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(card.term, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          Text(card.exampleSentence, style = MaterialTheme.typography.bodySmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onReviewVocab(card, false) }) { Text("Again (1d)") }
            Button(onClick = { onReviewVocab(card, true) }) { Text("Got it") }
          }
        }
      }
    }

    OutlinedTextField(value = term, onValueChange = { term = it }, label = { Text("New phrase / word") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(value = sentence, onValueChange = { sentence = it }, label = { Text("Example sentence") }, modifier = Modifier.fillMaxWidth())
    FilledTonalButton(
      onClick = {
        if (term.isNotBlank() && sentence.isNotBlank()) {
          onAddVocab(term, sentence)
          term = ""
          sentence = ""
        }
      },
      modifier = Modifier.fillMaxWidth(),
    ) { Text("Add vocab card") }
  }
}

@Composable
fun WeeklyReviewSheet(
  state: CadenceUiState,
  onSaveWeeklyReview: (worked: String, obstacles: String, ruleChange: String, nextFocus: String) -> Unit,
) {
  var worked by remember { mutableStateOf("") }
  var obstacles by remember { mutableStateOf("") }
  var ruleChange by remember { mutableStateOf("") }
  var nextFocus by remember { mutableStateOf("") }

  val prog = state.studyProgress
  val ins = state.behaviorInsights
  val zoneId = ZoneId.systemDefault()

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("Weekly review (5 min)", style = MaterialTheme.typography.headlineSmall)

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Auto-summary (last 7 days)", style = MaterialTheme.typography.titleSmall)
        val avgSleep = state.sleepStats.avg7Day24hMinutes?.let { SleepCalculator.formatDuration(it) } ?: "—"
        val wakeSd = state.sleepStats.wakeConsistencySdMinutes7d?.let { "±${it}m" } ?: "—"
        Text("Sleep avg: $avgSleep · Wake SD: $wakeSd · Logged nights: ${state.sleepStats.loggedNightsLast7Days}/7", style = MaterialTheme.typography.bodySmall)
        Text("Exercise: ${state.weeklyExerciseCount} sessions (${state.weeklyExerciseMinutes}m)", style = MaterialTheme.typography.bodySmall)
        if (prog != null) {
          Text("Study: ${prog.coveredATopics}/${prog.totalATopics} A-tier · On-time reviews: ${prog.reviewsOnTimePercent ?: 0}%", style = MaterialTheme.typography.bodySmall)
        }
        if (ins != null) {
          Text("Avoidance logs: ${ins.avoidanceCount} · Urges navigated: ${ins.urgesResistedCount}", style = MaterialTheme.typography.bodySmall)
        }
      }
    }

    OutlinedTextField(value = worked, onValueChange = { worked = it }, label = { Text("1. What worked this week?") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(value = obstacles, onValueChange = { obstacles = it }, label = { Text("2. What got in the way?") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(value = ruleChange, onValueChange = { ruleChange = it }, label = { Text("3. One rule to change next week") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(value = nextFocus, onValueChange = { nextFocus = it }, label = { Text("4. Next week's single focus") }, modifier = Modifier.fillMaxWidth())

    Button(
      onClick = { onSaveWeeklyReview(worked, obstacles, ruleChange, nextFocus) },
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_weekly_review_button"),
    ) { Text("Save weekly review") }

    if (state.weeklyReviews.isNotEmpty()) {
      HorizontalDivider()
      Text("Past reviews (up to 4)", style = MaterialTheme.typography.titleSmall)
      state.weeklyReviews.take(4).forEach { wr ->
        val dt = Instant.ofEpochMilli(wr.createdAtMillis).atZone(zoneId).toLocalDate()
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(dt.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            if (wr.nextFocus.isNotBlank()) Text("Focus: ${wr.nextFocus}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            if (wr.ruleChange.isNotBlank()) Text("Rule change: ${wr.ruleChange}", style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    }
  }
}
