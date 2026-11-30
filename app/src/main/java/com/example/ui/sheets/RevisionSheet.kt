package com.example.ui.sheets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.ReviewEntity
import com.example.data.db.ReviewRating
import com.example.ui.CadenceUiState

@Composable
fun RevisionSheet(
  state: CadenceUiState,
  initialReviewId: Long?,
  onCompleteReview: (ReviewEntity, ReviewRating, String?) -> Unit,
  onClose: () -> Unit,
) {
  val dueQueue = state.dueTodayReviews
  val currentReview = dueQueue.firstOrNull { it.id == initialReviewId } ?: dueQueue.firstOrNull()
  val topic = currentReview?.let { rev -> state.topics.firstOrNull { it.id == rev.topicId } }

  var gapNotes by remember(currentReview?.id) { mutableStateOf(topic?.notes ?: "") }
  var checkedSteps by remember(currentReview?.id) { mutableStateOf(setOf<Int>()) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (currentReview == null || topic == null) {
      Text("Revisions", style = MaterialTheme.typography.headlineSmall)
      Text(
        "All scheduled reviews for today are done. Tomorrow has ${state.tomorrowReviews.size} scheduled.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Done") }
      return@Column
    }

    Text(
      "REVIEW #${currentReview.reviewNo} · TIER ${topic.tier} · ~${currentReview.estimatedMinutes} MIN",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(topic.name, style = MaterialTheme.typography.headlineSmall)
    Text(
      "${dueQueue.size} due today",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Card(
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Retrieval practice protocol", style = MaterialTheme.typography.titleSmall)
        val steps = listOf(
          1 to "1. Close notes & recall from blank page (definition, causes, features, investigations, management, complications)",
          2 to "2. Check source & mark gaps below",
          3 to "3. Answer 2–3 application / viva / short-case questions",
          4 to "4. Rate recall honestly (below ~70% = Hard)",
        )
        steps.forEach { (idx, label) ->
          Row(modifier = Modifier.fillMaxWidth()) {
            Checkbox(
              checked = checkedSteps.contains(idx),
              onCheckedChange = { checked ->
                checkedSteps = if (checked) checkedSteps + idx else checkedSteps - idx
              },
            )
            Text(
              label,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(top = 10.dp),
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = gapNotes,
      onValueChange = { gapNotes = it },
      label = { Text("Gap notes / weak spots") },
      minLines = 2,
      maxLines = 4,
      modifier = Modifier.fillMaxWidth(),
    )

    Text("Rate this recall:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onCompleteReview(currentReview, ReviewRating.HARD, gapNotes) },
        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("rate_hard_button"),
      ) {
        Text(if (currentReview.reviewNo >= 4) "Hard (+7d)" else "Hard (0.5x)")
      }
      FilledTonalButton(
        onClick = { onCompleteReview(currentReview, ReviewRating.OKAY, gapNotes) },
        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("rate_okay_button"),
      ) {
        Text("Okay (1x)")
      }
      Button(
        onClick = { onCompleteReview(currentReview, ReviewRating.EASY, gapNotes) },
        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("rate_easy_button"),
      ) {
        Text("Easy (1.3x)")
      }
    }
  }
}
