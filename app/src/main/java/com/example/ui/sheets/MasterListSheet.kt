package com.example.ui.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.MedicalSystemEntity
import com.example.data.db.Tier
import com.example.data.db.TopicEntity
import com.example.data.db.TopicStatus
import com.example.ui.CadenceUiState
import kotlinx.coroutines.launch

@Composable
fun MasterListSheet(
  state: CadenceUiState,
  onAddTopic: (Long, String, Tier, String) -> Unit,
  onUpdateTopic: (TopicEntity) -> Unit,
  onSplitTopic: (TopicEntity, List<String>) -> Unit,
  onMergeTopics: (TopicEntity, TopicEntity) -> Unit,
  onImportMasterList: (String, Boolean) -> Unit,
  onExportMasterListJson: suspend () -> String,
  onSelectTopicToLog: (Long) -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var searchQuery by remember { mutableStateOf("") }
  var tierFilter by remember { mutableStateOf<String>("ALL") } // ALL, A, B, C, PARKED
  var expandedSystemIds by remember { mutableStateOf(setOf<Long>()) }
  var showAddDialog by remember { mutableStateOf(false) }
  var editingTopic by remember { mutableStateOf<TopicEntity?>(null) }
  var splittingTopic by remember { mutableStateOf<TopicEntity?>(null) }
  var mergingTopic by remember { mutableStateOf<TopicEntity?>(null) }

  val importLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri ->
      if (uri != null) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@rememberLauncherForActivityResult
        val isCsv = !text.trimStart().startsWith("{")
        onImportMasterList(text, isCsv)
      }
    },
  )

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
    onResult = { uri ->
      if (uri != null) {
        scope.launch {
          val json = onExportMasterListJson()
          context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
        }
      }
    },
  )

  val filteredTopics = remember(state.topics, searchQuery, tierFilter) {
    state.topics.filter { topic ->
      val matchesQuery = searchQuery.isBlank() ||
        topic.name.contains(searchQuery, ignoreCase = true) ||
        topic.notes.contains(searchQuery, ignoreCase = true)
      val matchesFilter = when (tierFilter) {
        "PARKED" -> topic.parked
        "A", "B", "C" -> !topic.parked && topic.tier == tierFilter
        else -> !topic.parked
      }
      matchesQuery && matchesFilter
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .fillMaxHeight(0.92f)
      .padding(horizontal = 16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("Master List", style = MaterialTheme.typography.headlineSmall)
        Text(
          "${state.topics.count { !it.parked }} active · ${state.topics.count { it.parked }} parked",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row {
        IconButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/csv", "text/*")) }) {
          Icon(Icons.Default.FileUpload, contentDescription = "Import CSV or JSON")
        }
        IconButton(onClick = { exportLauncher.launch("cadence_master_list.json") }) {
          Icon(Icons.Default.FileDownload, contentDescription = "Export JSON template")
        }
        IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_topic_button")) {
          Icon(Icons.Default.Add, contentDescription = "Add topic")
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = { Text("Search topics or gap notes...") },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("master_search_input"),
    )

    Spacer(Modifier.height(8.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("ALL" to "All", "A" to "Tier A", "B" to "Tier B", "C" to "Tier C", "PARKED" to "Parked").forEach { (key, label) ->
        FilterChip(
          selected = tierFilter == key,
          onClick = { tierFilter = key },
          label = { Text(label) },
        )
      }
    }

    Text(
      "Draft tiers — review and re-tier against past exam papers.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(vertical = 4.dp),
    )

    LazyColumn(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
    ) {
      items(state.systems, key = { it.id }) { sys ->
        val sysTopics = filteredTopics.filter { it.systemId == sys.id }
        if (sysTopics.isNotEmpty() || searchQuery.isBlank()) {
          val isExpanded = searchQuery.isNotBlank() || expandedSystemIds.contains(sys.id)
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    expandedSystemIds = if (expandedSystemIds.contains(sys.id)) expandedSystemIds - sys.id else expandedSystemIds + sys.id
                  }
                  .minimumInteractiveComponentSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(sys.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${sysTopics.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Icon(
                  if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                  contentDescription = "Expand ${sys.name}",
                )
              }

              if (isExpanded) {
                Spacer(Modifier.height(6.dp))
                sysTopics.forEach { topic ->
                  val statusEnum = TopicStatus.entries.firstOrNull { it.name == topic.status } ?: TopicStatus.NOT_STARTED
                  Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTopicToLog(topic.id) }
                        .padding(10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(topic.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                          "${topic.tier}-tier · ${statusEnum.label}" + if (topic.parked) " · Parked" else "",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (topic.notes.isNotBlank()) {
                          Text(
                            topic.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                          )
                        }
                      }
                      IconButton(onClick = { editingTopic = topic }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit ${topic.name}", modifier = Modifier.size(18.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AddOrEditTopicDialog(
      systems = state.systems,
      existing = null,
      onDismiss = { showAddDialog = false },
      onSave = { sysId, name, tier, notes, _ ->
        onAddTopic(sysId, name, tier, notes)
        showAddDialog = false
      },
      onSplit = {},
      onMerge = {},
    )
  }

  editingTopic?.let { topic ->
    AddOrEditTopicDialog(
      systems = state.systems,
      existing = topic,
      onDismiss = { editingTopic = null },
      onSave = { sysId, name, tier, notes, parked ->
        onUpdateTopic(topic.copy(systemId = sysId, name = name, tier = tier.name, notes = notes, parked = parked))
        editingTopic = null
      },
      onSplit = {
        editingTopic = null
        splittingTopic = topic
      },
      onMerge = {
        editingTopic = null
        mergingTopic = topic
      },
    )
  }

  splittingTopic?.let { topic ->
    var lines by remember { mutableStateOf("${topic.name} — Part 1\n${topic.name} — Part 2") }
    AlertDialog(
      onDismissRequest = { splittingTopic = null },
      title = { Text("Split topic") },
      text = {
        OutlinedTextField(
          value = lines,
          onValueChange = { lines = it },
          label = { Text("One new topic per line") },
          minLines = 3,
        )
      },
      confirmButton = {
        TextButton(onClick = {
          onSplitTopic(topic, lines.lines())
          splittingTopic = null
        }) { Text("Split") }
      },
      dismissButton = { TextButton(onClick = { splittingTopic = null }) { Text("Cancel") } },
    )
  }

  mergingTopic?.let { primary ->
    val candidates = state.topics.filter { it.systemId == primary.systemId && it.id != primary.id }
    AlertDialog(
      onDismissRequest = { mergingTopic = null },
      title = { Text("Merge into ${primary.name}") },
      text = {
        LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
          items(candidates, key = { it.id }) { candidate ->
            ListItem(
              headlineContent = { Text(candidate.name) },
              modifier = Modifier.clickable {
                onMergeTopics(primary, candidate)
                mergingTopic = null
              },
            )
          }
        }
      },
      confirmButton = {},
      dismissButton = { TextButton(onClick = { mergingTopic = null }) { Text("Close") } },
    )
  }
}

@Composable
private fun AddOrEditTopicDialog(
  systems: List<MedicalSystemEntity>,
  existing: TopicEntity?,
  onDismiss: () -> Unit,
  onSave: (Long, String, Tier, String, Boolean) -> Unit,
  onSplit: () -> Unit,
  onMerge: () -> Unit,
) {
  var selectedSysId by remember { mutableLongStateOf(existing?.systemId ?: (systems.firstOrNull()?.id ?: 1L)) }
  var name by remember { mutableStateOf(existing?.name ?: "") }
  var tier by remember { mutableStateOf(existing?.let { Tier.fromString(it.tier) } ?: Tier.A) }
  var notes by remember { mutableStateOf(existing?.notes ?: "") }
  var parked by remember { mutableStateOf(existing?.parked ?: false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "Add topic" else "Edit topic") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (existing == null && systems.isNotEmpty()) {
          var sysExpanded by remember { mutableStateOf(false) }
          OutlinedButton(onClick = { sysExpanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(systems.firstOrNull { it.id == selectedSysId }?.name ?: "Select System")
          }
          DropdownMenu(expanded = sysExpanded, onDismissRequest = { sysExpanded = false }) {
            systems.forEach { sys ->
              DropdownMenuItem(text = { Text(sys.name) }, onClick = {
                selectedSysId = sys.id
                sysExpanded = false
              })
            }
          }
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Topic name") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Tier.entries.forEach { t ->
            FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text("Tier ${t.label}") })
          }
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / syllabus focus") }, maxLines = 3)
        if (existing != null) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = parked, onCheckedChange = { parked = it })
            Text("Park for later")
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onSplit) { Text("Split") }
            TextButton(onClick = onMerge) { Text("Merge") }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = { if (name.isNotBlank()) onSave(selectedSysId, name, tier, notes, parked) },
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
