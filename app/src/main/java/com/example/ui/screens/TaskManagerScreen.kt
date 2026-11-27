package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CorpTask
import com.example.domain.model.TaskPriority
import com.example.domain.model.TaskStatus
import com.example.domain.model.WorkspaceDepartment
import com.example.ui.navigation.JarvisNavigationState
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.NeuralViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianOutline
import com.example.ui.viewmodel.JarvisDashboardData
import com.example.ui.viewmodel.JarvisViewModel

private enum class TaskManagerFilter(val label: String) {
    ALL("All"),
    OPEN("Open"),
    AI_ACTIVE("AI Running"),
    DONE("Completed")
}

@Composable
fun TaskManagerScreen(
    data: JarvisDashboardData,
    navState: JarvisNavigationState,
    viewModel: JarvisViewModel
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(TaskManagerFilter.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<CorpTask?>(null) }

    val departmentTasks = remember(data.tasks, navState.activeDepartment, navState.scopeDataByDepartment) {
        if (!navState.scopeDataByDepartment) {
            data.tasks
        } else {
            data.tasks.filter { navState.activeDepartment.matchesCorpDepartment(it.department) }
        }
    }

    val visibleTasks = remember(departmentTasks, filter, searchQuery) {
        departmentTasks.filter { task ->
            val matchesFilter = when (filter) {
                TaskManagerFilter.ALL -> true
                TaskManagerFilter.OPEN -> task.status == TaskStatus.PENDING.name || task.status == TaskStatus.WAITING_APPROVAL.name
                TaskManagerFilter.AI_ACTIVE -> task.status == TaskStatus.RUNNING.name
                TaskManagerFilter.DONE -> task.status == TaskStatus.COMPLETED.name
            }
            val matchesSearch = searchQuery.isBlank() ||
                task.title.contains(searchQuery, ignoreCase = true) ||
                task.description.contains(searchQuery, ignoreCase = true) ||
                task.department.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val completedCount = departmentTasks.count { it.status == TaskStatus.COMPLETED.name }
    val openCount = departmentTasks.count {
        it.status == TaskStatus.PENDING.name || it.status == TaskStatus.RUNNING.name || it.status == TaskStatus.WAITING_APPROVAL.name
    }
    val progress = if (departmentTasks.isEmpty()) 0f else completedCount.toFloat() / departmentTasks.size.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Summary & Create Header Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Task Manager • ${if (navState.scopeDataByDepartment) navState.activeDepartment.title else "All Departments"}",
                                style = MaterialTheme.typography.titleLarge,
                                color = HoloCyan
                            )
                            Text(
                                text = "$openCount open  •  $completedCount completed  •  ${departmentTasks.size} total",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricSapphire),
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("new_task_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" New Task")
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = EmeraldOnline,
                        trackColor = ObsidianOutline
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Filter tasks by active department (${navState.activeDepartment.title})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = navState.scopeDataByDepartment,
                            onCheckedChange = { viewModel.setScopeByDepartment(it) },
                            modifier = Modifier.testTag("task_scope_switch")
                        )
                    }
                }
            }

            // Search + Status Chips
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search tasks across ${if (navState.scopeDataByDepartment) navState.activeDepartment.title else "all departments"}...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_tasks_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskManagerFilter.entries.forEach { item ->
                    val selected = filter == item
                    FilterChip(
                        selected = selected,
                        onClick = { filter = item },
                        label = { Text(item.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HoloCyan.copy(alpha = 0.2f),
                            selectedLabelColor = HoloCyan
                        ),
                        modifier = Modifier.testTag("task_filter_${item.name.lowercase()}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleTasks.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianOutline, MaterialTheme.shapes.medium),
                            colors = CardDefaults.cardColors(containerColor = ObsidianCard)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.TaskAlt,
                                    contentDescription = null,
                                    tint = HoloCyan,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No tasks found here. Tap 'New Task' or say \"Add task review budget in Finance\" using the mic.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(visibleTasks, key = { it.id }) { task ->
                    TaskManagerItemCard(
                        task = task,
                        onToggleComplete = { viewModel.toggleTaskCompletion(task) },
                        onEdit = { editingTask = task },
                        onRunWithAi = { viewModel.runPendingTaskWithAi(task) },
                        onDelete = { viewModel.deleteTask(task.id) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        TaskEditorDialog(
            initial = null,
            defaultDepartment = navState.activeDepartment,
            onDismiss = { showCreateDialog = false },
            onSave = { title, desc, dept, priority, runWithAi ->
                viewModel.createManualTask(
                    title = title,
                    description = desc,
                    department = dept,
                    priority = priority,
                    runWithAi = runWithAi
                )
                showCreateDialog = false
            }
        )
    }

    editingTask?.let { target ->
        val matchedDept = WorkspaceDepartment.entries.firstOrNull {
            it.title.equals(target.department, ignoreCase = true) ||
                it.matchesCorpDepartment(target.department)
        } ?: navState.activeDepartment
        TaskEditorDialog(
            initial = target,
            defaultDepartment = matchedDept,
            onDismiss = { editingTask = null },
            onSave = { title, desc, dept, priority, _ ->
                viewModel.updateTask(
                    task = target,
                    title = title,
                    description = desc,
                    department = dept,
                    priority = priority
                )
                editingTask = null
            }
        )
    }
}

@Composable
private fun TaskManagerItemCard(
    task: CorpTask,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onRunWithAi: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val isDone = task.status == TaskStatus.COMPLETED.name
    val isRunning = task.status == TaskStatus.RUNNING.name
    val priorityEnum = enumValues<TaskPriority>().firstOrNull { it.name == task.priority } ?: TaskPriority.MEDIUM
    val priorityColor = when (priorityEnum) {
        TaskPriority.HIGH -> CrimsonAlert
        TaskPriority.MEDIUM -> AmberPending
        TaskPriority.LOW -> EmeraldOnline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isDone) EmeraldOnline.copy(alpha = 0.4f) else ObsidianOutline,
                shape = MaterialTheme.shapes.medium
            )
            .clickable { expanded = !expanded }
            .testTag("task_card_${task.id}"),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleComplete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_task_${task.id}")
                ) {
                    Icon(
                        imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (isDone) "Reopen task" else "Mark task completed",
                        tint = if (isDone) EmeraldOnline else HoloCyan
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${task.department} • ${task.employeeName} • ${task.status}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRunning) NeuralViolet else HoloCyan
                    )
                }

                Surface(
                    color = priorityColor.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = priorityEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = priorityColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (expanded || !task.resultSummary.isNullOrBlank()) {
                if (task.description.isNotBlank() && task.description != task.title) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) 8 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!task.resultSummary.isNullOrBlank() && expanded) {
                    Surface(
                        color = ObsidianCardElevated,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = task.resultSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isDone && !isRunning) {
                    TextButton(
                        onClick = onRunWithAi,
                        modifier = Modifier.testTag("run_ai_task_${task.id}")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeuralViolet)
                        Text(" Run with AI", color = NeuralViolet)
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit task", tint = HoloCyan)
                }
                IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete task", tint = CrimsonAlert)
                }
            }
        }
    }
}

@Composable
private fun TaskEditorDialog(
    initial: CorpTask?,
    defaultDepartment: WorkspaceDepartment,
    onDismiss: () -> Unit,
    onSave: (String, String, WorkspaceDepartment, TaskPriority, Boolean) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var selectedDept by remember { mutableStateOf(defaultDepartment) }
    var selectedPriority by remember {
        mutableStateOf(
            enumValues<TaskPriority>().firstOrNull { it.name == initial?.priority } ?: TaskPriority.MEDIUM
        )
    }
    var runWithAi by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(if (initial == null) "Create Task" else "Edit Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_task_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes / Instructions") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Department", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WorkspaceDepartment.entries.forEach { dept ->
                        FilterChip(
                            selected = selectedDept == dept,
                            onClick = { selectedDept = dept },
                            label = { Text(dept.title) }
                        )
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelMedium, color = HoloCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = selectedPriority == p,
                            onClick = { selectedPriority = p },
                            label = { Text(p.label) }
                        )
                    }
                }
                if (initial == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Run immediately with AI specialist",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = runWithAi, onCheckedChange = { runWithAi = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(title, description.ifBlank { title }, selectedDept, selectedPriority, runWithAi)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("dialog_task_save_button")
            ) {
                Text(if (initial == null && runWithAi) "Create & Run" else "Save Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
