package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ai.LiveConnectionState
import com.example.data.ai.LiveTranscriptLine
import com.example.data.device.VoiceListeningState
import com.example.domain.model.ApprovalStatus
import com.example.domain.model.TaskStatus
import com.example.ui.navigation.JarvisNavigationState
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.viewmodel.JarvisDashboardData
import com.example.ui.viewmodel.JarvisViewModel
import com.example.ui.viewmodel.StreamUiState
import com.example.ui.viewmodel.TransientUiState
import java.util.Calendar

@Composable
fun CommandScreen(
    data: JarvisDashboardData,
    navState: JarvisNavigationState,
    transient: TransientUiState,
    listeningState: VoiceListeningState,
    isSpeaking: Boolean,
    partialTranscript: String,
    liveState: LiveConnectionState,
    liveTranscripts: List<LiveTranscriptLine>,
    voiceError: String?,
    liveError: String?,
    viewModel: JarvisViewModel,
    onNavigateToTasks: () -> Unit
) {
    val context = LocalContext.current
    var commandText by remember { mutableStateOf("") }
    var pendingMicAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingMicAction?.invoke()
        }
        pendingMicAction = null
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachChatMedia(uri)
        }
    }

    fun withAudioPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val visibleMessages = remember(data.messages, navState.activeDepartment, navState.scopeDataByDepartment) {
        if (!navState.scopeDataByDepartment) {
            data.messages
        } else {
            data.messages.filter {
                it.department.equals(navState.activeDepartment.name, ignoreCase = true)
            }
        }
    }

    val orbMode = resolveOrbVisualMode(
        emergencyStopped = data.settings.emergencyStopped,
        liveState = liveState,
        listeningState = listeningState,
        streamState = transient.streamState,
        cooBusy = transient.cooBusy,
        isSpeaking = isSpeaking
    )

    val listState = rememberLazyListState()
    LaunchedEffect(visibleMessages.size, transient.streamState) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.size - 1)
        }
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greetingText = when (resolveGreetingSlot(hour)) {
        TimeGreetingSlot.MORNING -> stringResource(R.string.greeting_morning)
        TimeGreetingSlot.AFTERNOON -> stringResource(R.string.greeting_afternoon)
        TimeGreetingSlot.EVENING -> stringResource(R.string.greeting_evening)
    }

    val statusSubtitle = resolveOrbStatusSubtitle(
        orbMode = orbMode,
        partialTranscript = partialTranscript,
        cooStatusBanner = transient.cooStatusBanner,
        preferredModel = data.settings.preferredModel
    )

    val runningTasksCount = data.tasks.count {
        (it.status == TaskStatus.RUNNING.name || it.status == TaskStatus.PENDING.name) &&
            (!navState.scopeDataByDepartment || navState.activeDepartment.matchesCorpDepartment(it.department))
    }
    val pendingApprovalsCount = data.approvals.count { it.status == ApprovalStatus.PENDING.name }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            CentralJarvisHeroSection(
                greetingText = greetingText,
                activeDepartmentTitle = navState.activeDepartment.title,
                orbMode = orbMode,
                statusSubtitle = statusSubtitle,
                compactMode = visibleMessages.isNotEmpty() || transient.streamState !is StreamUiState.Idle,
                liveState = liveState,
                runningTasksCount = runningTasksCount,
                pendingApprovalsCount = pendingApprovalsCount,
                cooBusy = transient.cooBusy,
                onOrbClick = {
                    if (isSpeaking) {
                        viewModel.voiceController.stopSpeaking()
                    } else {
                        withAudioPermission { viewModel.toggleSingleMicListening() }
                    }
                },
                onToggleLiveClick = {
                    withAudioPermission { viewModel.toggleLiveVoiceSession() }
                },
                onNavigateToCorp = onNavigateToTasks
            )

            AnimatedVisibility(
                visible = transient.lastVoiceIntentSummary != null && transient.lastVoiceUtterance != null
            ) {
                VoiceIntelligenceDispatchCard(
                    utterance = transient.lastVoiceUtterance.orEmpty(),
                    intentSummary = transient.lastVoiceIntentSummary.orEmpty(),
                    onDismiss = { viewModel.clearVoiceIntentBanner() }
                )
            }

            AnimatedVisibility(
                visible = liveState != LiveConnectionState.DISCONNECTED || liveError != null || voiceError != null
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .border(1.dp, AmberPending.copy(alpha = 0.5f), MaterialTheme.shapes.medium),
                    colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (liveState) {
                                    LiveConnectionState.CONNECTING -> "Connecting Gemini 3.8 Live..."
                                    LiveConnectionState.CONNECTED_CONVERSING -> "Live Conversation Active (Aoede Voice)"
                                    LiveConnectionState.ERROR -> "Live Voice Error"
                                    LiveConnectionState.DISCONNECTED -> "Voice Notice"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberPending
                            )
                            TextButton(onClick = {
                                if (liveState != LiveConnectionState.DISCONNECTED) {
                                    viewModel.toggleLiveVoiceSession()
                                }
                                viewModel.liveVoiceController.clearError()
                                viewModel.voiceController.clearError()
                            }) {
                                Text(if (liveState != LiveConnectionState.DISCONNECTED) "End Live" else "Dismiss")
                            }
                        }
                        val err = liveError ?: voiceError
                        if (err != null) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonAlert
                            )
                        }
                        liveTranscripts.takeLast(3).forEach { line ->
                            Text(
                                text = "${line.speaker}: ${line.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleMessages.isEmpty() && transient.streamState is StreamUiState.Idle) {
                    item {
                        EmptyCommandWelcomeCard(
                            onSuggestionClick = { suggestion ->
                                commandText = suggestion
                            }
                        )
                    }
                }

                items(visibleMessages, key = { it.id.ifBlank { "${it.role}_${System.identityHashCode(it)}" } }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        isSpeaking = isSpeaking,
                        onSpeakClick = {
                            if (isSpeaking) viewModel.voiceController.stopSpeaking()
                            else viewModel.voiceController.speak(msg.text)
                        },
                        onSourceClick = { url -> viewModel.openExternalUrl(url) }
                    )
                }

                when (val stream = transient.streamState) {
                    is StreamUiState.Thinking -> {
                        item {
                            StreamingAssistantCard(
                                text = "Analyzing request (${navState.activeDepartment.title})...",
                                thoughts = "",
                                modelId = data.settings.preferredModel,
                                sources = emptyList()
                            )
                        }
                    }

                    is StreamUiState.Streaming -> {
                        item {
                            StreamingAssistantCard(
                                text = stream.partialText.ifBlank { "Synthesizing..." },
                                thoughts = stream.partialThoughts,
                                modelId = stream.modelId,
                                sources = stream.sources
                            )
                        }
                    }

                    is StreamUiState.Error -> {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, CrimsonAlert, MaterialTheme.shapes.medium),
                                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
                            ) {
                                Text(
                                    text = "Error: ${stream.message}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CrimsonAlert,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    StreamUiState.Idle -> Unit
                }
            }

            VoiceAndTextInputComposer(
                commandText = commandText,
                onCommandTextChange = { commandText = it },
                selectedMode = transient.commandMode,
                onModeSelected = { mode -> viewModel.setCommandMode(mode) },
                attachedMediaLabel = transient.attachedMediaLabel,
                onClearAttachment = { viewModel.clearChatMedia() },
                isListeningCommand = listeningState == VoiceListeningState.LISTENING_COMMAND,
                onAttachClick = {
                    mediaPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                onMicClick = {
                    withAudioPermission { viewModel.toggleSingleMicListening() }
                },
                onSendClick = {
                    val toSend = commandText
                    commandText = ""
                    viewModel.processVoiceCommand(toSend)
                }
            )
        }
    }
}
