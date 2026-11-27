package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.LocalVoicePrefs
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemoryCategory
import com.example.domain.model.MemoryItem
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianOutline
import com.example.ui.viewmodel.JarvisDashboardData
import com.example.ui.viewmodel.JarvisViewModel
import java.util.Locale

@Composable
fun SystemScreen(
    data: JarvisDashboardData,
    localPrefs: LocalVoicePrefs,
    availableFemaleVoices: List<String>,
    viewModel: JarvisViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var memorySearch by remember { mutableStateOf("") }
    var editingMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var showNewMemoryDialog by remember { mutableStateOf(false) }

    val wakeMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.toggleWakeWordStandby(granted)
    }

    val filteredMemories = remember(data.memories, memorySearch) {
        if (memorySearch.isBlank()) data.memories
        else data.memories.filter {
            it.title.contains(memorySearch, ignoreCase = true) ||
                it.content.contains(memorySearch, ignoreCase = true) ||
                it.category.contains(memorySearch, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Voice, Language & Wake-Word Settings
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = HoloCyan)
                        Text("Voice & Language Identity", style = MaterialTheme.typography.titleLarge, color = HoloCyan)
                    }

                    Text("Language Mode (EN / UR / Roman UR)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LanguageMode.entries.forEach { mode ->
                            FilterChip(
                                selected = data.settings.languageMode == mode.name,
                                onClick = { viewModel.setLanguageMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Speak Replies (Female Voice)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Read JARVIS replies aloud using Android female TTS voice",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = data.settings.autoSpeak,
                            onCheckedChange = { viewModel.setAutoSpeak(it) },
                            modifier = Modifier.testTag("auto_speak_switch")
                        )
                    }

                    Text("Voice Pitch (${String.format(Locale.US, "%.2f", localPrefs.voicePitch)})", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = localPrefs.voicePitch,
                        onValueChange = { viewModel.updateVoicePitch(it) },
                        valueRange = 0.7f..1.4f
                    )

                    Text("Speech Rate (${String.format(Locale.US, "%.2f", localPrefs.voiceRate)})", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = localPrefs.voiceRate,
                        onValueChange = { viewModel.updateVoiceRate(it) },
                        valueRange = 0.75f..1.4f
                    )

                    if (availableFemaleVoices.isNotEmpty()) {
                        Text("Device Female TTS Voices", style = MaterialTheme.typography.labelLarge, color = HoloCyan)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableFemaleVoices.forEach { voiceName ->
                                FilterChip(
                                    selected = localPrefs.preferredVoiceName == voiceName,
                                    onClick = { viewModel.updatePreferredVoice(voiceName) },
                                    label = { Text(voiceName.takeLast(18)) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Foreground \"Hey JARVIS\" Wake Standby", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.wake_word_limitation),
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberPending
                            )
                        }
                        Switch(
                            checked = localPrefs.foregroundWakeWordEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) viewModel.toggleWakeWordStandby(true)
                                    else wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    viewModel.toggleWakeWordStandby(false)
                                }
                            },
                            modifier = Modifier.testTag("wake_word_switch")
                        )
                    }
                }
            }

            // 2. Structured Memory Manager
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = HoloCyan)
                            Text("Structured Memory (${data.memories.size})", style = MaterialTheme.typography.titleLarge, color = HoloCyan)
                        }
                        Button(
                            onClick = { showNewMemoryDialog = true },
                            modifier = Modifier.testTag("add_memory_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricSapphire)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Add")
                        }
                    }

                    Text(
                        text = "Never store passwords or API secrets here. JARVIS automatically protects against saving raw keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = memorySearch,
                        onValueChange = { memorySearch = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Search memories...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_memory_input")
                    )

                    filteredMemories.forEach { mem ->
                        Surface(
                            color = ObsidianCardElevated,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${mem.category} • ${mem.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = HoloCyan
                                    )
                                    Text(
                                        text = mem.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(onClick = { editingMemory = mem }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit memory", tint = HoloCyan)
                                }
                                IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = CrimsonAlert)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.clearChatHistory() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_chat_history_button")
                    ) {
                        Text("Clear Conversation History", color = CrimsonAlert)
                    }
                }
            }

            // 3. Architecture Phase Status & Account Sign-Out
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("JARVIS Architecture & Phase Status", style = MaterialTheme.typography.titleMedium, color = HoloCyan)
                    Text(
                        text = "• Phase 1 (Active): Native Kotlin/Compose, Google Sign-In, Firestore Memory & Tasks, Female Voice STT/TTS, Gemini 3.8 Live API, Search Grounding, ThinkingLevel.HIGH, Image Studio, Vision/Video Analysis.\n" +
                            "• Phase 2 (Active Client-Side): 22 AI Employees & AI COO parallel task orchestrator.\n" +
                            "• Phase 3 (Pending Credentials): OpenAI & Anthropic Claude adapters require backend API keys.\n" +
                            "• Phase 4 (Pending External API): Veo/Runway/Omni video rendering & FFmpeg cloud worker.\n" +
                            "• Phase 6 (Pending Backend Server): 24/7 cloud task queue & push notifications when phone is closed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Sign Out of Google Account")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showNewMemoryDialog || editingMemory != null) {
        MemoryEditorDialog(
            initial = editingMemory,
            onDismiss = {
                showNewMemoryDialog = false
                editingMemory = null
            },
            onSave = { cat, title, content ->
                viewModel.saveMemory(cat, title, content, editingMemory?.id)
                showNewMemoryDialog = false
                editingMemory = null
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryItem?,
    onDismiss: () -> Unit,
    onSave: (MemoryCategory, String, String) -> Unit
) {
    var category by remember {
        mutableStateOf(
            enumValues<MemoryCategory>().firstOrNull { it.name == initial?.category } ?: MemoryCategory.FACT
        )
    }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = { Text(if (initial == null) "Add Structured Memory" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Details") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, title, content) },
                enabled = title.isNotBlank() && content.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
