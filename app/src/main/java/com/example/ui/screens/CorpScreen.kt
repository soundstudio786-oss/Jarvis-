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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AiEmployee
import com.example.domain.model.ApprovalActionType
import com.example.domain.model.ApprovalRequest
import com.example.domain.model.ApprovalStatus
import com.example.domain.model.CorpTask
import com.example.domain.model.Department
import com.example.domain.model.EmployeeCatalog
import com.example.domain.model.TaskStatus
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
import com.example.ui.viewmodel.TransientUiState

@Composable
fun CorpScreen(
    data: JarvisDashboardData,
    transient: TransientUiState,
    viewModel: JarvisViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var assignTargetEmployee by remember { mutableStateOf<AiEmployee?>(null) }
    var draftApprovalDialog by remember { mutableStateOf<ApprovalActionType?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
        ) {
            val pendingApprovals = data.approvals.count { it.status == ApprovalStatus.PENDING.name }
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ObsidianCard,
                contentColor = HoloCyan
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Employees (22)") },
                    modifier = Modifier.testTag("corp_tab_employees")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Task Center (${data.tasks.size})") },
                    modifier = Modifier.testTag("corp_tab_tasks")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = {
                        Text(if (pendingApprovals > 0) "Approvals ($pendingApprovals)" else "Controls")
                    },
                    modifier = Modifier.testTag("corp_tab_approvals")
                )
            }

            when (selectedTab) {
                0 -> DepartmentsTab(
                    data = data,
                    onAssignEmployee = { assignTargetEmployee = it }
                )
                1 -> TaskCenterTab(
                    data = data,
                    transient = transient,
                    onRunCooObjective = { viewModel.launchCooOrchestration(it) }
                )
                2 -> ApprovalsAndControlTab(
                    approvals = data.approvals,
                    onQuickAction = { draftApprovalDialog = it },
                    onApprove = { viewModel.approveAndExecuteAction(it) },
                    onReject = { viewModel.rejectAction(it) }
                )
            }
        }
    }

    assignTargetEmployee?.let { employee ->
        var taskPrompt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { assignTargetEmployee = null },
            containerColor = ObsidianCard,
            title = { Text("Assign to ${employee.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = employee.roleSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (employee.requiresExternalTool != null) {
                        Text(
                            text = "Note: ${employee.requiresExternalTool}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberPending
                        )
                    }
                    OutlinedTextField(
                        value = taskPrompt,
                        onValueChange = { taskPrompt = it },
                        label = { Text("Task instructions for ${employee.name}") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.assignSingleEmployeeTask(employee, taskPrompt)
                        assignTargetEmployee = null
                        selectedTab = 1
                    },
                    enabled = taskPrompt.isNotBlank()
                ) {
                    Text("Execute")
                }
            },
            dismissButton = {
                TextButton(onClick = { assignTargetEmployee = null }) { Text("Cancel") }
            }
        )
    }

    draftApprovalDialog?.let { actionType ->
        var recipient by remember { mutableStateOf("") }
        var payload by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { draftApprovalDialog = null },
            containerColor = ObsidianCard,
            title = { Text("Prepare ${actionType.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Safety rule: All external/device actions require explicit Boss confirmation before execution.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HoloCyan
                    )
                    OutlinedTextField(
                        value = recipient,
                        onValueChange = { recipient = it },
                        label = {
                            Text(
                                when (actionType) {
                                    ApprovalActionType.SEND_MESSAGE -> "Recipient (Name / Number / WhatsApp)"
                                    ApprovalActionType.CREATE_CALENDAR -> "Event Title"
                                    ApprovalActionType.SET_ALARM -> "Reminder Label"
                                    ApprovalActionType.OPEN_APP -> "App Name (e.g. WhatsApp, Settings, Calendar)"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = payload,
                        onValueChange = { payload = it },
                        label = { Text("Message / Details") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createApproval(
                            actionType = actionType,
                            recipient = recipient.ifBlank { actionType.label },
                            payloadText = payload.ifBlank { recipient.ifBlank { actionType.label } }
                        )
                        draftApprovalDialog = null
                    }
                ) {
                    Text("Queue for Approval")
                }
            },
            dismissButton = {
                TextButton(onClick = { draftApprovalDialog = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DepartmentsTab(
    data: JarvisDashboardData,
    onAssignEmployee: (AiEmployee) -> Unit
) {
    var selectedDept by remember { mutableStateOf<Department?>(null) }

    val filteredEmployees = remember(selectedDept) {
        if (selectedDept == null) EmployeeCatalog.allEmployees
        else EmployeeCatalog.allEmployees.filter { it.department == selectedDept }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedDept == null,
                onClick = { selectedDept = null },
                label = { Text("All (22)") }
            )
            Department.entries.forEach { dept ->
                FilterChip(
                    selected = selectedDept == dept,
                    onClick = { selectedDept = dept },
                    label = { Text(dept.title) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredEmployees, key = { it.id }) { employee ->
                val empTasks = data.tasks.filter { it.employeeId == employee.id }
                val activeTask = empTasks.firstOrNull {
                    it.status == TaskStatus.RUNNING.name || it.status == TaskStatus.PENDING.name
                }
                val completedCount = empTasks.count { it.status == TaskStatus.COMPLETED.name }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianOutline, MaterialTheme.shapes.medium),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = employee.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${employee.department.title} • ${employee.defaultModelId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoloCyan
                                )
                            }

                            val (statusText, statusColor) = when {
                                activeTask != null -> "WORKING" to NeuralViolet
                                employee.requiresExternalTool != null -> "PARTIAL / EXT API" to AmberPending
                                else -> "READY" to EmeraldOnline
                            }
                            Surface(
                                color = statusColor.copy(alpha = 0.18f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = employee.roleSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (employee.requiresExternalTool != null) {
                            Text(
                                text = employee.requiresExternalTool,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberPending
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (activeTask != null) "Current: ${activeTask.title}" else "Completed tasks: $completedCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = { onAssignEmployee(employee) },
                                modifier = Modifier.testTag("assign_emp_${employee.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Assign")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCenterTab(
    data: JarvisDashboardData,
    transient: TransientUiState,
    onRunCooObjective: (String) -> Unit
) {
    var objectiveInput by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<TaskStatus?>(null) }

    val filteredTasks = remember(data.tasks, statusFilter) {
        if (statusFilter == null) data.tasks
        else data.tasks.filter { it.status == statusFilter?.name }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // AI COO Objective Launcher
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, HoloCyan.copy(alpha = 0.45f), MaterialTheme.shapes.medium),
            colors = CardDefaults.cardColors(containerColor = ObsidianCard)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = HoloCyan)
                    Text(
                        text = "AI COO Task Orchestrator",
                        style = MaterialTheme.typography.titleMedium,
                        color = HoloCyan
                    )
                }
                OutlinedTextField(
                    value = objectiveInput,
                    onValueChange = { objectiveInput = it },
                    placeholder = { Text(stringResource(R.string.coo_objective_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coo_objective_input")
                )
                if (transient.cooBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = HoloCyan)
                    Text(
                        text = transient.cooStatusBanner ?: "AI COO coordinating employees...",
                        style = MaterialTheme.typography.labelMedium,
                        color = HoloCyan
                    )
                }
                Button(
                    onClick = {
                        val toRun = objectiveInput
                        objectiveInput = ""
                        onRunCooObjective(toRun)
                    },
                    enabled = !transient.cooBusy && objectiveInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("coo_delegate_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricSapphire)
                ) {
                    Text("Plan & Delegate via AI COO")
                }
            }
        }

        // Status filter strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = statusFilter == null,
                onClick = { statusFilter = null },
                label = { Text("All (${data.tasks.size})") }
            )
            TaskStatus.entries.forEach { st ->
                val count = data.tasks.count { it.status == st.name }
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = st },
                    label = { Text("${st.label} ($count)") }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredTasks.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = ObsidianCard)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Assignment, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(36.dp))
                            Text(
                                text = "No delegated tasks yet. Give the AI COO an objective above to orchestrate your team.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            items(filteredTasks, key = { it.id }) { task ->
                CorpTaskCard(task = task)
            }
        }
    }
}

@Composable
private fun CorpTaskCard(task: CorpTask) {
    var expanded by remember { mutableStateOf(false) }
    val statusEnum = enumValues<TaskStatus>().firstOrNull { it.name == task.status } ?: TaskStatus.PENDING
    val badgeColor = when (statusEnum) {
        TaskStatus.COMPLETED -> EmeraldOnline
        TaskStatus.RUNNING, TaskStatus.PENDING -> HoloCyan
        TaskStatus.WAITING_APPROVAL -> AmberPending
        TaskStatus.FAILED, TaskStatus.CANCELLED -> CrimsonAlert
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.medium)
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = ObsidianCard)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    color = badgeColor.copy(alpha = 0.18f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = statusEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "${task.employeeName} (${task.department}) • ${task.modelUsed} • Priority: ${task.priority}",
                style = MaterialTheme.typography.labelSmall,
                color = HoloCyan
            )

            if (expanded) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!task.resultSummary.isNullOrBlank()) {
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
                if (task.logs.isNotEmpty()) {
                    Text(
                        text = "Logs: ${task.logs.joinToString(" | ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = "Tap to view task details & deliverable",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ApprovalsAndControlTab(
    approvals: List<ApprovalRequest>,
    onQuickAction: (ApprovalActionType) -> Unit,
    onApprove: (ApprovalRequest) -> Unit,
    onReject: (ApprovalRequest) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 10.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.medium),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Android Mobile Control (Approval-Gated)",
                        style = MaterialTheme.typography.titleMedium,
                        color = HoloCyan
                    )
                    Text(
                        text = "JARVIS prepares Android intents safely without bypassing system security. Sensitive actions require Boss approval before launching.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { onQuickAction(ApprovalActionType.SEND_MESSAGE) }) {
                            Icon(Icons.Default.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Draft Message")
                        }
                        OutlinedButton(onClick = { onQuickAction(ApprovalActionType.CREATE_CALENDAR) }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Calendar")
                        }
                        OutlinedButton(onClick = { onQuickAction(ApprovalActionType.SET_ALARM) }) {
                            Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Reminder")
                        }
                        OutlinedButton(onClick = { onQuickAction(ApprovalActionType.OPEN_APP) }) {
                            Icon(Icons.Default.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Open App")
                        }
                    }
                }
            }
        }

        if (approvals.isEmpty()) {
            item {
                Text(
                    text = "No pending or past approval requests.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        items(approvals, key = { it.id }) { req ->
            val isPending = req.status == ApprovalStatus.PENDING.name
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isPending) AmberPending.copy(alpha = 0.6f) else ObsidianOutline,
                        MaterialTheme.shapes.medium
                    ),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${req.actionType} -> ${req.recipient}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = req.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (req.status) {
                                ApprovalStatus.PENDING.name -> AmberPending
                                ApprovalStatus.EXECUTED.name -> EmeraldOnline
                                else -> CrimsonAlert
                            }
                        )
                    }
                    Text(
                        text = req.payloadText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isPending) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onApprove(req) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Approve & Run")
                            }
                            OutlinedButton(onClick = { onReject(req) }) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Reject")
                            }
                        }
                    }
                }
            }
        }
    }
}
