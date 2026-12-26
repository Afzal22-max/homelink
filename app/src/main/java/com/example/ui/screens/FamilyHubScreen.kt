package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.FamilyTask
import com.example.data.model.TaskCategory
import com.example.ui.components.HomeLinkCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.*

@Composable
fun FamilyHubScreen(
    tasks: List<FamilyTask>,
    onAddTask: (TaskCategory, String, String, String) -> Unit,
    onToggleTask: (FamilyTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    var filter by remember { mutableStateOf<TaskCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        var due by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(TaskCategory.TASK) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add to Family Hub") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TaskCategory.entries) { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = c },
                                label = { Text(c.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Details (optional)") }, maxLines = 2)
                    OutlinedTextField(value = due, onValueChange = { due = it }, label = { Text("Date / Time (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddTask(category, title, details, due)
                            showAddDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    val visible = remember(tasks, filter) {
        if (filter == null) tasks else tasks.filter { it.category == filter!!.name }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add Item") },
                modifier = Modifier.testTag("add_hub_item_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Family Hub", style = MaterialTheme.typography.titleLarge)
                        Text("Tasks, groceries, reminders, notes & events", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onNavigate("settings") }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = { onNavigate("intercom") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Intercom")
                    }
                    FilledTonalButton(onClick = { onNavigate("assist") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ScreenShare, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Assist")
                    }
                    FilledTonalButton(onClick = { onNavigate("alerts") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Emergency, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SOS")
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") })
                    }
                    items(TaskCategory.entries) { c ->
                        FilterChip(
                            selected = filter == c,
                            onClick = { filter = c },
                            label = { Text(c.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }

            item { SectionHeader(title = "Shared Board", subtitle = "${visible.size} item(s)") }

            if (visible.isEmpty()) {
                item {
                    HomeLinkCard {
                        Text("Nothing here yet.", style = MaterialTheme.typography.titleSmall)
                        Text("Tap + Add Item to share a grocery list, household chore, reminder, note, or calendar event.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(visible, key = { it.id }) { t ->
                    val badgeColor = when (t.category) {
                        TaskCategory.GROCERY.name -> StatusEmerald
                        TaskCategory.REMINDER.name -> StatusAmber
                        TaskCategory.EVENT.name -> BlueSecondary
                        TaskCategory.NOTE.name -> IndigoPrimary
                        else -> TealTertiary
                    }
                    HomeLinkCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(checked = t.completed, onCheckedChange = { onToggleTask(t) })
                            Column(modifier = Modifier.weight(1f)) {
                                StatusPill(text = t.category, color = badgeColor)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = t.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    textDecoration = if (t.completed) TextDecoration.LineThrough else TextDecoration.None
                                )
                                if (t.details.isNotBlank()) {
                                    Text(t.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    "By ${t.authorName}" + if (t.dueDateLabel.isNotBlank()) " • ${t.dueDateLabel}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteTask(t.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete item")
                            }
                        }
                    }
                }
            }
        }
    }
}
