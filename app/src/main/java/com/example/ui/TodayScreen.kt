package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.SleepCalculator
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
  state: CadenceUiState,
  onOpenSheet: (ActiveSheet) -> Unit,
  onToggleFocusTimer: (Long?) -> Unit,
  onResetFocusTimer: () -> Unit,
  onDismiss90MinCheck: () -> Unit,
  onSaveMoodQuickLog: (String, Int, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val surfaceColor = MaterialTheme.colorScheme.surface
  var tomorrowExpanded by remember { mutableStateOf(false) }

  val dateLabel = remember(state.today) {
    state.today.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
  }
  val phaseLabel = when (state.phase) {
    1 -> "Week 1 · Sleep & Movement"
    2 -> "Week 2 · Study Engine"
    3 -> "Week 3 · Pause & Insights"
    else -> "Week 4 · Full Rhythm"
  }
  val donePriorities = state.priorities.count { it.completed }
  val totalPriorities = state.priorities.size.coerceAtLeast(3)

  val topicsById = remember(state.topics) { state.topics.associateBy { it.id } }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .widthIn(max = 640.dp)
      .testTag("today_list"),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Header: date, current phase, done today X/3 + quick access icons
    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = dateLabel,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Spacer(Modifier.height(4.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(99.dp),
            ) {
              Text(
                text = phaseLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            Text(
              text = "Done today $donePriorities/$totalPriorities",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { onOpenSheet(ActiveSheet.MasterList) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_master_list_button"),
          ) {
            Icon(Icons.Outlined.MenuBook, contentDescription = "Master topic list")
          }
          IconButton(
            onClick = { onOpenSheet(ActiveSheet.Settings) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_settings_button"),
          ) {
            Icon(Icons.Outlined.Settings, contentDescription = "Settings")
          }
        }
      }
    }

    // 2. Now Card (time-of-day adaptive + focus timer)
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = surfaceColor),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
              drawRect(
                brush = Brush.radialGradient(
                  colors = listOf(
                    primaryColor.copy(alpha = 0.14f),
                    secondaryColor.copy(alpha = 0.05f),
                    Color.Transparent,
                  ),
                  center = Offset(size.width * 0.85f, size.height * 0.15f),
                  radius = size.maxDimension * 0.9f,
                )
              )
            }
            .padding(18.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.focusTimerRunning || state.focusElapsedSeconds > 0) {
              val focusTopicName = topicsById[state.focusTopicId]?.name ?: "Study focus block"
              val mins = state.focusElapsedSeconds / 60
              val secs = state.focusElapsedSeconds % 60

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "FOCUS BLOCK ACTIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = focusTopicName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = "%02d:%02d".format(mins, secs),
                  style = MaterialTheme.typography.headlineSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }

              // 90-minute rabbit-hole time check
              if (state.focusElapsedSeconds >= 90 * 60 && !state.focus90MinDismissed) {
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  shape = MaterialTheme.shapes.small,
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "90 min on one topic — is this still A-tier material?",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss90MinCheck) { Text("Yes") }
                  }
                }
              }

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                  onClick = { onToggleFocusTimer(state.focusTopicId) },
                  modifier = Modifier.testTag("toggle_focus_timer_button"),
                ) {
                  Icon(
                    if (state.focusTimerRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(if (state.focusTimerRunning) "Pause" else "Resume")
                }
                Button(
                  onClick = {
                    onOpenSheet(ActiveSheet.StudyLog(state.focusTopicId))
                  },
                  modifier = Modifier.testTag("finish_and_log_focus_button"),
                ) {
                  Text("Log session")
                }
                IconButton(onClick = onResetFocusTimer) {
                  Icon(Icons.Default.Close, contentDescription = "Reset focus timer")
                }
              }
            } else {
              NowCardDefaultContent(
                state = state,
                topicsById = topicsById,
                onOpenSheet = onOpenSheet,
                onStartFocus = { topicId -> onToggleFocusTimer(topicId) },
              )
            }
          }
        }
      }
    }

    // 3. Today's priorities
    item {
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = surfaceColor),
        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = if (state.phase <= 1) "Today's three" else "Today's priorities",
            style = MaterialTheme.typography.titleMedium,
          )
          state.priorities.forEach { item ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable { onOpenSheet(item.targetSheet) }
                .padding(vertical = 8.dp, horizontal = 6.dp)
                .minimumInteractiveComponentSize()
                .testTag("priority_${item.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = if (item.completed) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (item.completed) "Completed" else "Pending",
                tint = if (item.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                  item.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                Icons.Default.ChevronRight,
                contentDescription = "Open",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    // Quick tools strip (Study log, Sleep, Move, and Phase 4 English / Weekly Review)
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        QuickChipAction(
          label = "Log study",
          icon = Icons.Outlined.EditNote,
          tag = "quick_log_study_button",
          modifier = Modifier.weight(1f),
          onClick = { onOpenSheet(ActiveSheet.StudyLog(state.nextBestTopic?.id)) },
        )
        QuickChipAction(
          label = "Sleep",
          icon = Icons.Outlined.Bedtime,
          tag = "quick_sleep_button",
          modifier = Modifier.weight(1f),
          onClick = { onOpenSheet(ActiveSheet.SleepLog) },
        )
        QuickChipAction(
          label = "Move",
          icon = Icons.Outlined.FitnessCenter,
          tag = "quick_exercise_button",
          modifier = Modifier.weight(1f),
          onClick = { onOpenSheet(ActiveSheet.Exercise) },
        )
      }
    }

    // 4. Tomorrow peek (collapsible card)
    if (state.phase >= 2) {
      item {
        val tomorrowMins = state.tomorrowReviews.sumOf { it.estimatedMinutes }
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { tomorrowExpanded = !tomorrowExpanded }
                .minimumInteractiveComponentSize()
                .testTag("tomorrow_peek_toggle"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Outlined.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                  Text("Tomorrow peek", style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = if (state.tomorrowReviews.isEmpty()) "No revisions scheduled tomorrow"
                    else "${state.tomorrowReviews.size} revision(s) · ~$tomorrowMins min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Icon(
                if (tomorrowExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = "Toggle tomorrow peek",
              )
            }

            AnimatedVisibility(visible = tomorrowExpanded) {
              Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (state.tomorrowReviews.isEmpty()) {
                  Text(
                    "Log a first-pass topic today to populate tomorrow's retrieval review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  state.tomorrowReviews.forEach { rev ->
                    val topic = topicsById[rev.topicId]
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = "${topic?.name ?: "Topic"} (Rev ${rev.reviewNo})",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                      )
                      Text(
                        text = "${topic?.tier ?: "B"} · ${rev.estimatedMinutes}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 5. Pause button (always visible, neutral label) + 6. Avoiding? button
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = { onOpenSheet(ActiveSheet.Pause) },
          shape = MaterialTheme.shapes.medium,
          colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
          modifier = Modifier.weight(1.25f).heightIn(min = 52.dp).testTag("pause_button"),
        ) {
          Icon(Icons.Outlined.SelfImprovement, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Pause: ride out an urge", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (state.phase >= 3) {
          OutlinedButton(
            onClick = { onOpenSheet(ActiveSheet.Avoidance(state.nextBestTopic?.id)) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(0.85f).heightIn(min = 52.dp).testTag("avoiding_button"),
          ) {
            Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Avoiding?", maxLines = 1)
          }
        }
      }
    }

    // 7. Quick log (mood chips, urge slider 0..10, "Had a lapse? Quick review")
    item {
      QuickLogCard(
        showUrgeTools = state.phase >= 3,
        onSave = onSaveMoodQuickLog,
        onOpenLapseReview = { onOpenSheet(ActiveSheet.LapseReview) },
      )
    }

    // 8. Progress card (coverage, sleep & pace forecast)
    if (state.phase >= 2) {
      item {
        val prog = state.studyProgress
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = surfaceColor),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .clickable { onOpenSheet(ActiveSheet.ProgressAndInsights) }
            .testTag("progress_card"),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Progress & Pace", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Details",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }

            if (prog != null) {
              val aFrac = if (prog.totalATopics == 0) 0f else prog.coveredATopics.toFloat() / prog.totalATopics
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(
                    "${prog.coveredATopics} of ${prog.totalATopics} A-tier topics covered",
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  Text(
                    "${(aFrac * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                LinearProgressIndicator(
                  progress = { aFrac },
                  modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                )
              }

              val estStr = prog.estimatedACompletionDate?.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = if (estStr != null) "Est. A-tier done: $estStr" else "Log sessions to estimate pace",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.sleepStats.avg7Day24hMinutes?.let { avgMin ->
                  Text(
                    text = "7d sleep: ${SleepCalculator.formatDuration(avgMin)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Phase 4: English & Weekly review row
    if (state.phase >= 4) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { onOpenSheet(ActiveSheet.English) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_english_button"),
          ) {
            Icon(Icons.Outlined.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("English (15m)")
          }
          OutlinedButton(
            onClick = { onOpenSheet(ActiveSheet.WeeklyReview) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_weekly_review_button"),
          ) {
            Icon(Icons.Outlined.Summarize, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Weekly review")
          }
        }
      }
    }

    // 9. Week strip (dots per day, NO streak counter)
    item {
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = surfaceColor),
        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("This week", style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            state.weekStrip.forEach { dayDot ->
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = dayDot.date.dayOfWeek.name.take(2),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (dayDot.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                  repeat(dayDot.totalCount) { idx ->
                    val filled = idx < dayDot.doneCount
                    Box(
                      modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                          if (filled) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // 10. Unlocks later section in early weeks
    if (state.phase < 4) {
      item {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Unlocks later", style = MaterialTheme.typography.titleSmall)
              val upcoming = buildList {
                if (state.phase < 2) add("Study engine & revision scheduler")
                if (state.phase < 3) add("Avoidance flow, trigger log & correlations")
                if (state.phase < 4) add("English practice & Sunday weekly review")
              }.joinToString(" · ")
              Text(
                upcoming,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            TextButton(
              onClick = { onOpenSheet(ActiveSheet.Settings) },
              modifier = Modifier.testTag("unlock_early_button"),
            ) {
              Text("Unlock")
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(24.dp)) }
  }
}

@Composable
private fun NowCardDefaultContent(
  state: CadenceUiState,
  topicsById: Map<Long, com.example.data.db.TopicEntity>,
  onOpenSheet: (ActiveSheet) -> Unit,
  onStartFocus: (Long?) -> Unit,
) {
  when (state.timeOfDayBucket) {
    TimeOfDayBucket.MORNING -> {
      Text(
        "MORNING RHYTHM",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
      if (!state.todaySleepLogged) {
        Text("Log last night's sleep", style = MaterialTheme.typography.titleLarge)
        Text(
          "Capture wake time and rest quality while fresh — sleep sets the ceiling for recall.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = { onOpenSheet(ActiveSheet.SleepLog) },
          modifier = Modifier.testTag("now_log_sleep_button"),
        ) {
          Text("Log sleep")
        }
      } else if (!state.todayExerciseLogged) {
        Text("10-minute morning movement", style = MaterialTheme.typography.titleLarge)
        val prompt = state.exercisePrompts.firstOrNull()
        Text(
          text = prompt?.let { "${it.type}: ${it.repsCurrent} — or a 10-min shadow-boxing / walk." }
            ?: "Quick movement right after waking anchors focus.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
          onClick = { onOpenSheet(ActiveSheet.Exercise) },
          modifier = Modifier.testTag("now_move_button"),
        ) {
          Text("Start 10m move")
        }
      } else {
        DaytimeNowContent(state, topicsById, onOpenSheet, onStartFocus)
      }
    }

    TimeOfDayBucket.DAYTIME -> {
      DaytimeNowContent(state, topicsById, onOpenSheet, onStartFocus)
    }

    TimeOfDayBucket.EVENING -> {
      Text(
        "EVENING WIND-DOWN",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
      )
      val tomorrowCount = state.tomorrowReviews.size
      val tomorrowMins = state.tomorrowReviews.sumOf { it.estimatedMinutes }
      Text(
        text = if (tomorrowCount > 0) "Tomorrow: $tomorrowCount review(s) (~$tomorrowMins min)"
        else "Wrap up gently for ${CadenceViewModel.formatMin(state.bedtimeTargetMin)} sleep",
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        "Target wind-down starts 30 minutes before lights out. Keep screens quiet.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.dueTodayReviews.isNotEmpty() && state.phase >= 2) {
          FilledTonalButton(onClick = { onOpenSheet(ActiveSheet.Revision(state.dueTodayReviews.first().id)) }) {
            Text("Finish ${state.dueTodayReviews.size} due")
          }
        }
        OutlinedButton(onClick = { onOpenSheet(ActiveSheet.SleepLog) }) {
          Text("Sleep log")
        }
      }
    }
  }
}

@Composable
private fun DaytimeNowContent(
  state: CadenceUiState,
  topicsById: Map<Long, com.example.data.db.TopicEntity>,
  onOpenSheet: (ActiveSheet) -> Unit,
  onStartFocus: (Long?) -> Unit,
) {
  if (state.phase >= 2 && state.dueTodayReviews.isNotEmpty()) {
    val dueMins = state.dueTodayReviews.sumOf { it.estimatedMinutes }
    val firstTopic = topicsById[state.dueTodayReviews.first().topicId]
    Text(
      "REVIEWS FIRST",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      "${state.dueTodayReviews.size} revision(s) due · ~$dueMins min",
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      "Next up: ${firstTopic?.name ?: "Topic"} (Review #${state.dueTodayReviews.first().reviewNo})",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = { onOpenSheet(ActiveSheet.Revision(state.dueTodayReviews.first().id)) },
        modifier = Modifier.testTag("now_start_review_button"),
      ) {
        Text("Start review")
      }
      OutlinedButton(
        onClick = { onStartFocus(state.nextBestTopic?.id) },
        modifier = Modifier.testTag("now_start_focus_button"),
      ) {
        Text("Focus block")
      }
    }
  } else {
    val nextTopic = state.nextBestTopic
    Text(
      "NEXT BEST TOPIC",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      text = nextTopic?.name ?: "Pick any topic to review",
      style = MaterialTheme.typography.titleLarge,
    )
    Text(
      text = if (nextTopic != null) "Tier ${nextTopic.tier} · Untouched high-yield suggestion"
      else "All active topics started — review or add topics in Master List.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = { onStartFocus(nextTopic?.id) },
        modifier = Modifier.testTag("now_start_focus_button"),
      ) {
        Text("Start focus block")
      }
      OutlinedButton(
        onClick = { onOpenSheet(ActiveSheet.StudyLog(nextTopic?.id)) },
      ) {
        Text("Log directly")
      }
    }
  }
}

@Composable
private fun QuickChipAction(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surface,
    modifier = modifier
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
      .minimumInteractiveComponentSize()
      .testTag(tag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.width(6.dp))
      Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
  }
}

@Composable
private fun QuickLogCard(
  showUrgeTools: Boolean,
  onSave: (mood: String, urgeLevel: Int, note: String) -> Unit,
  onOpenLapseReview: () -> Unit,
) {
  var selectedMood by remember { mutableStateOf("okay") }
  var urgeLevel by remember { mutableFloatStateOf(0f) }
  var note by remember { mutableStateOf("") }

  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Quick log", style = MaterialTheme.typography.titleMedium)
        if (showUrgeTools) {
          TextButton(
            onClick = onOpenLapseReview,
            modifier = Modifier.testTag("had_lapse_button"),
          ) {
            Text("Had a lapse? Quick review", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("low" to "Low", "okay" to "Okay", "good" to "Good", "stressed" to "Stressed").forEach { (key, label) ->
          FilterChip(
            selected = selectedMood == key,
            onClick = { selectedMood = key },
            label = { Text(label) },
            modifier = Modifier.testTag("mood_chip_$key"),
          )
        }
      }

      Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Urge level", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text("${urgeLevel.toInt()} / 10", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
          value = urgeLevel,
          onValueChange = { urgeLevel = it },
          valueRange = 0f..10f,
          steps = 9,
          modifier = Modifier.testTag("quick_urge_slider"),
        )
      }

      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Optional one-line note") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        FilledTonalButton(
          onClick = {
            onSave(selectedMood, urgeLevel.toInt(), note)
            note = ""
          },
          modifier = Modifier.testTag("save_quick_log_button"),
        ) {
          Text("Save check-in")
        }
      }
    }
  }
}
