package com.example.ui.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.StudyAmount
import com.example.data.db.Tier
import com.example.data.db.TopicEntity
import com.example.data.db.TrackType
import com.example.ui.CadenceUiState

@Composable
fun StudyLogSheet(
  state: CadenceUiState,
  preselectedTopicId: Long?,
  onLogSession: (Long, Set<TrackType>, StudyAmount, Int?, String) -> Unit,
  onParkTopic: (TopicEntity) -> Unit,
  onReTierTopic: (TopicEntity, Tier) -> Unit,
  onClose: () -> Unit,
) {
  var selectedTopicId by remember(preselectedTopicId) {
    mutableStateOf(preselectedTopicId ?: state.nextBestTopic?.id ?: state.topics.firstOrNull()?.id)
  }
  var showTopicPicker by remember { mutableStateOf(false) }
  var selectedTracks by remember { mutableStateOf(setOf(TrackType.CORE)) }
  var selectedAmount by remember { mutableStateOf(StudyAmount.MEDIUM) }
  var minutesText by remember {
    mutableStateOf(
      if (state.focusElapsedSeconds >= 60) (state.focusElapsedSeconds / 60).toString() else ""
    )
  }
  var gapNote by remember { mutableStateOf("") }
  var nudgeAcknowledged by remember { mutableStateOf(false) }

  val selectedTopic = state.topics.firstOrNull { it.id == selectedTopicId }
  val showRabbitHoleNudge = selectedTopic != null &&
    selectedTopic.tier == Tier.C.name &&
    state.untouchedATierCount > 0 &&
    !nudgeAcknowledged

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 18.dp)
      .padding(bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Log study session", style = MaterialTheme.typography.headlineSmall)

    // 1. Tap 1: Topic
    OutlinedCard(
      onClick = { showTopicPicker = true },
      modifier = Modifier.fillMaxWidth().testTag("study_pick_topic_card"),
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        Text("1. Topic", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(
          text = selectedTopic?.name ?: "Choose topic",
          style = MaterialTheme.typography.titleMedium,
        )
        if (selectedTopic != null) {
          Text(
            "Tier ${selectedTopic.tier} · Tap to switch",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Rabbit-hole guard soft nudge
    if (showRabbitHoleNudge && selectedTopic != null) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "${state.untouchedATierCount} A-tier topics are untouched. Continue or park this?",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { nudgeAcknowledged = true }) { Text("Continue") }
            TextButton(onClick = {
              onParkTopic(selectedTopic)
              selectedTopicId = state.nextBestTopic?.id
            }) { Text("Park for later") }
            TextButton(onClick = {
              onReTierTopic(selectedTopic, Tier.A)
              nudgeAcknowledged = true
            }) { Text("Re-tier A") }
          }
        }
      }
    }

    // 2. Tap 2: Track(s)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("2. Track(s)", style = MaterialTheme.typography.labelMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TrackType.entries.forEach { tr ->
          val isSelected = selectedTracks.contains(tr)
          FilterChip(
            selected = isSelected,
            onClick = {
              val next = if (isSelected && selectedTracks.size > 1) selectedTracks - tr else selectedTracks + tr
              selectedTracks = next
            },
            label = {
              Text(
                when (tr) {
                  TrackType.CORE -> "Core"
                  TrackType.APPROACH -> "Approach"
                  TrackType.PRACTICAL -> "Practical"
                }
              )
            },
            modifier = Modifier.testTag("track_chip_${tr.name.lowercase()}"),
          )
        }
      }
    }

    // 3. Tap 3: Amount
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("3. Amount covered", style = MaterialTheme.typography.labelMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StudyAmount.entries.forEach { amt ->
          FilterChip(
            selected = selectedAmount == amt,
            onClick = { selectedAmount = amt },
            label = { Text("${amt.label} (~${amt.estReviewMinutes}m rev)") },
            modifier = Modifier.testTag("amount_chip_${amt.name.lowercase()}"),
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      OutlinedTextField(
        value = minutesText,
        onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
        label = { Text("Minutes (optional)") },
        singleLine = true,
        modifier = Modifier.weight(0.9f),
      )
      OutlinedTextField(
        value = gapNote,
        onValueChange = { gapNote = it },
        label = { Text("One-line gap note") },
        singleLine = true,
        modifier = Modifier.weight(1.4f),
      )
    }

    Button(
      onClick = {
        val tid = selectedTopicId ?: return@Button
        onLogSession(tid, selectedTracks, selectedAmount, minutesText.toIntOrNull(), gapNote)
      },
      enabled = selectedTopicId != null,
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_study_session_button"),
    ) {
      Text("Save session")
    }
  }

  if (showTopicPicker) {
    var filter by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showTopicPicker = false },
      title = { Text("Select topic") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            placeholder = { Text("Filter topics...") },
            singleLine = true,
          )
          val list = state.topics.filter { !it.parked && (filter.isBlank() || it.name.contains(filter, true)) }
          LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
            items(list, key = { it.id }) { t ->
              ListItem(
                headlineContent = { Text(t.name) },
                supportingContent = { Text("Tier ${t.tier} · ${t.status.lowercase().replace('_', ' ')}") },
                modifier = Modifier.clickable {
                  selectedTopicId = t.id
                  nudgeAcknowledged = false
                  showTopicPicker = false
                },
              )
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = { TextButton(onClick = { showTopicPicker = false }) { Text("Cancel") } },
    )
  }
}
