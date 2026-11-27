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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.CorpReport
import com.example.domain.model.ModelCatalog
import com.example.domain.model.ReportCategory
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianOutline
import com.example.ui.viewmodel.JarvisDashboardData
import com.example.ui.viewmodel.JarvisViewModel
import com.example.ui.viewmodel.TransientUiState

@Composable
fun ModelsAndReportsScreen(
    data: JarvisDashboardData,
    transient: TransientUiState,
    viewModel: JarvisViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }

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
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ObsidianCard,
                contentColor = HoloCyan
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("AI Model Center") },
                    modifier = Modifier.testTag("models_tab")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Reports (${data.reports.size})") },
                    modifier = Modifier.testTag("reports_tab")
                )
            }

            if (selectedTab == 0) {
                ModelCenterTab(data = data, transient = transient, viewModel = viewModel)
            } else {
                ReportsCenterTab(reports = data.reports, onOpenLink = { viewModel.openExternalUrl(it) })
            }
        }
    }
}

@Composable
private fun ModelCenterTab(
    data: JarvisDashboardData,
    transient: TransientUiState,
    viewModel: JarvisViewModel
) {
    val settings = data.settings
    val usageRatio = (settings.tokensUsed.toFloat() / settings.monthlyTokenBudget.coerceAtLeast(1L).toFloat())
        .coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Hub, contentDescription = null, tint = HoloCyan)
                        Text("Intelligent Model Router", style = MaterialTheme.typography.titleMedium, color = HoloCyan)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automatic Task-Based Routing", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (settings.autoRouting) "Routes automatically between Hydrogen, Carbon, Neon, Flash-Lite & Live" else "Manual override: ${settings.preferredModel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoRouting,
                            onCheckedChange = { viewModel.setAutoRouting(it) },
                            modifier = Modifier.testTag("auto_routing_switch")
                        )
                    }

                    if (!settings.autoRouting) {
                        Text("Preferred Manual Model", style = MaterialTheme.typography.labelLarge, color = HoloCyan)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ModelCatalog.connectedTextModels.forEach { spec ->
                                FilterChip(
                                    selected = settings.preferredModel == spec.modelId,
                                    onClick = { viewModel.setPreferredModel(spec.modelId) },
                                    label = { Text(spec.displayName) }
                                )
                            }
                        }
                    }

                    Text(
                        text = "Token Usage: ${settings.tokensUsed} / ${settings.monthlyTokenBudget} tokens",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (usageRatio > 0.85f) AmberPending else EmeraldOnline
                    )
                    LinearProgressIndicator(
                        progress = { usageRatio },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (usageRatio > 0.85f) AmberPending else HoloCyan,
                        trackColor = ObsidianOutline
                    )

                    val budgetThousands = (settings.monthlyTokenBudget / 1000L).toFloat().coerceIn(50f, 5000f)
                    Slider(
                        value = budgetThousands,
                        onValueChange = { viewModel.setMonthlyBudget((it.toLong() * 1000L)) },
                        valueRange = 50f..2000f
                    )
                }
            }
        }

        items(ModelCatalog.allModels, key = { it.modelId }) { spec ->
            val testState = transient.modelTestResults[spec.modelId]
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (spec.connected) ObsidianOutline else AmberPending.copy(alpha = 0.45f),
                        MaterialTheme.shapes.medium
                    ),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${spec.provider.displayName} • ${spec.modelId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoloCyan
                            )
                        }
                        Surface(
                            color = (if (spec.connected) EmeraldOnline else AmberPending).copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (spec.connected) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (spec.connected) EmeraldOnline else AmberPending,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (spec.connected) "CONNECTED" else "NOT CONFIGURED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (spec.connected) EmeraldOnline else AmberPending
                                )
                            }
                        }
                    }

                    Text(
                        text = spec.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!spec.connected && spec.unavailableReason != null) {
                        Text(
                            text = spec.unavailableReason,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberPending
                        )
                    } else if (spec.connected && !spec.supportsImageGen && !spec.supportsLiveAudio) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.testModel(spec.modelId) },
                                enabled = testState?.isTesting != true,
                                modifier = Modifier.testTag("test_model_${spec.modelId}")
                            ) {
                                if (testState?.isTesting == true) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(" Testing...")
                                } else {
                                    Text("Test Connection")
                                }
                            }
                            testState?.successMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldOnline,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            testState?.errorMessage?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CrimsonAlert,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsCenterTab(
    reports: List<CorpReport>,
    onOpenLink: (String) -> Unit
) {
    var categoryFilter by remember { mutableStateOf<ReportCategory?>(null) }
    val filtered = remember(reports, categoryFilter) {
        if (categoryFilter == null) reports else reports.filter { it.category == categoryFilter?.name }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = categoryFilter == null,
                onClick = { categoryFilter = null },
                label = { Text("All (${reports.size})") }
            )
            ReportCategory.entries.forEach { cat ->
                FilterChip(
                    selected = categoryFilter == cat,
                    onClick = { categoryFilter = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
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
                            Icon(Icons.Default.Description, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(36.dp))
                            Text(
                                text = "No deliverables yet. Assign tasks in AI Corp or use AI COO Plan mode to generate executive reports.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            items(filtered, key = { it.id }) { report ->
                var expanded by remember { mutableStateOf(false) }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianOutline, MaterialTheme.shapes.medium)
                        .clickable { expanded = !expanded },
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(report.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${report.category} • By ${report.authorEmployee} • ${report.modelUsed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoloCyan
                        )
                        if (expanded) {
                            Surface(color = ObsidianCardElevated, shape = MaterialTheme.shapes.small) {
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            report.sources.forEach { src ->
                                val url = src.substringAfter("— ", src).trim()
                                Text(
                                    text = src,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HoloCyan,
                                    modifier = Modifier.clickable { onOpenLink(url) }
                                )
                            }
                        } else {
                            Text(
                                text = report.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
