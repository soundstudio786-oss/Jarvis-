package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.LiveConnectionState
import com.example.data.device.VoiceListeningState
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.example.domain.model.CommandMode
import com.example.ui.components.JarvisOrb
import com.example.ui.components.OrbVisualMode
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.NeuralViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.viewmodel.StreamUiState

enum class TimeGreetingSlot {
    MORNING,
    AFTERNOON,
    EVENING
}

fun resolveGreetingSlot(hourOfDay: Int): TimeGreetingSlot = when (hourOfDay) {
    in 5..11 -> TimeGreetingSlot.MORNING
    in 12..16 -> TimeGreetingSlot.AFTERNOON
    else -> TimeGreetingSlot.EVENING
}

fun resolveOrbVisualMode(
    emergencyStopped: Boolean,
    liveState: LiveConnectionState,
    listeningState: VoiceListeningState,
    streamState: StreamUiState,
    cooBusy: Boolean,
    isSpeaking: Boolean
): OrbVisualMode = when {
    emergencyStopped -> OrbVisualMode.EMERGENCY_STOPPED
    liveState == LiveConnectionState.CONNECTED_CONVERSING ||
        liveState == LiveConnectionState.CONNECTING -> OrbVisualMode.LIVE_VOICE
    listeningState == VoiceListeningState.LISTENING_COMMAND -> OrbVisualMode.LISTENING
    streamState is StreamUiState.Thinking ||
        streamState is StreamUiState.Streaming ||
        cooBusy -> OrbVisualMode.THINKING_STREAMING
    isSpeaking -> OrbVisualMode.SPEAKING
    else -> OrbVisualMode.IDLE_ONLINE
}

fun resolveOrbStatusSubtitle(
    orbMode: OrbVisualMode,
    partialTranscript: String,
    cooStatusBanner: String?,
    preferredModel: String
): String = when (orbMode) {
    OrbVisualMode.EMERGENCY_STOPPED -> "EMERGENCY STOP ACTIVE"
    OrbVisualMode.LIVE_VOICE -> "LIVE AUDIO LINK • GEMINI 3.8 LIVE"
    OrbVisualMode.LISTENING -> if (partialTranscript.isNotBlank()) "\"$partialTranscript\"" else "Listening for Boss..."
    OrbVisualMode.THINKING_STREAMING -> cooStatusBanner ?: "Processing neural response..."
    OrbVisualMode.SPEAKING -> "Speaking (tap orb to interrupt)"
    OrbVisualMode.IDLE_ONLINE -> "JARVIS ONLINE • $preferredModel"
}

@Composable
fun CentralJarvisHeroSection(
    greetingText: String,
    activeDepartmentTitle: String,
    orbMode: OrbVisualMode,
    statusSubtitle: String,
    compactMode: Boolean,
    liveState: LiveConnectionState,
    runningTasksCount: Int,
    pendingApprovalsCount: Int,
    cooBusy: Boolean,
    onOrbClick: () -> Unit,
    onToggleLiveClick: () -> Unit,
    onNavigateToCorp: () -> Unit
) {
    val orbSize by animateDpAsState(
        targetValue = if (compactMode) 88.dp else 142.dp,
        animationSpec = spring(),
        label = "central_orb_size"
    )
    val isLiveConnected = liveState == LiveConnectionState.CONNECTED_CONVERSING

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .border(
                width = 1.dp,
                color = if (orbMode == OrbVisualMode.EMERGENCY_STOPPED) CrimsonAlert.copy(alpha = 0.65f) else ObsidianOutline,
                shape = MaterialTheme.shapes.large
            )
            .testTag("hero_greeting_card"),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianCardElevated.copy(alpha = 0.65f),
                            ObsidianCard
                        )
                    )
                )
        ) {
            // Top Greeting & Live Voice Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greetingText,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("greeting_headline")
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.greeting_ready_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("greeting_subtitle")
                    )
                }

                Spacer(modifier = Modifier.size(8.dp))

                Surface(
                    shape = CircleShape,
                    color = if (isLiveConnected) AmberPending.copy(alpha = 0.2f) else ObsidianCardElevated,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(
                            1.dp,
                            if (isLiveConnected) AmberPending.copy(alpha = 0.7f) else ObsidianOutline,
                            CircleShape
                        )
                        .clip(CircleShape)
                        .clickable(onClick = onToggleLiveClick)
                        .testTag("live_voice_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Toggle Gemini Live voice conversation",
                            tint = if (isLiveConnected) AmberPending else HoloCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isLiveConnected) "LIVE" else "Live",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLiveConnected) AmberPending else HoloCyan
                        )
                    }
                }
            }

            // Centered Animated JARVIS Orb Showcase
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (compactMode) 10.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                JarvisOrb(
                    mode = orbMode,
                    size = orbSize,
                    onClick = onOrbClick
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$statusSubtitle  •  Context: $activeDepartmentTitle",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (orbMode == OrbVisualMode.EMERGENCY_STOPPED) CrimsonAlert else HoloCyan,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .testTag("orb_status_label")
                )
                if (!compactMode) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.orb_tap_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Telemetry Quick Strip when AI Corp has active items
            if (runningTasksCount > 0 || pendingApprovalsCount > 0 || cooBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface)
                        .clickable(onClick = onNavigateToCorp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Corp Active: $runningTasksCount tasks  •  Approvals: $pendingApprovalsCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pendingApprovalsCount > 0) AmberPending else EmeraldOnline
                    )
                    Text(
                        text = "OPEN CORP",
                        style = MaterialTheme.typography.labelSmall,
                        color = HoloCyan
                    )
                }
            }

            if (cooBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = HoloCyan,
                    trackColor = ObsidianOutline
                )
            }
        }
    }
}

@Composable
fun EmptyCommandWelcomeCard(onSuggestionClick: (String) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Quick Commands for Boss",
                style = MaterialTheme.typography.titleMedium,
                color = HoloCyan
            )
            Text(
                text = "Speak or type in English, Urdu, or Roman Urdu. Attach media or delegate via AI COO Plan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val prompts = listOf(
                "Add high priority Finance task review Q4 budget",
                "Switch to Development department",
                "Assalam-o-Alaikum JARVIS, aaj ka brief do",
                "Prepare a message for Ahmed about tomorrow's 10 AM sync"
            )
            prompts.forEach { sample ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ObsidianCardElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onSuggestionClick(sample) }
                ) {
                    Text(
                        text = sample,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceAndTextInputComposer(
    commandText: String,
    onCommandTextChange: (String) -> Unit,
    selectedMode: CommandMode,
    onModeSelected: (CommandMode) -> Unit,
    attachedMediaLabel: String?,
    onClearAttachment: () -> Unit,
    isListeningCommand: Boolean,
    onAttachClick: () -> Unit,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CommandMode.entries.forEach { mode ->
                val selected = selectedMode == mode
                val icon = when (mode) {
                    CommandMode.AUTO -> Icons.Default.Bolt
                    CommandMode.SEARCH -> Icons.Default.Public
                    CommandMode.THINK -> Icons.Default.Psychology
                    CommandMode.FAST -> Icons.Default.Bolt
                    CommandMode.COO -> Icons.Default.Groups
                }
                FilterChip(
                    selected = selected,
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = mode.label,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HoloCyan.copy(alpha = 0.2f),
                        selectedLabelColor = HoloCyan,
                        selectedLeadingIconColor = HoloCyan
                    ),
                    modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}")
                )
            }
        }

        if (attachedMediaLabel != null) {
            AssistChip(
                onClick = onClearAttachment,
                label = { Text("$attachedMediaLabel (tap to remove)") },
                trailingIcon = {
                    Icon(Icons.Default.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp))
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = NeuralViolet.copy(alpha = 0.2f),
                    labelColor = NeuralViolet
                ),
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onAttachClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("attach_media_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = "Attach photo or video for Gemini 4 Neon",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = commandText,
                onValueChange = onCommandTextChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.command_input_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = false,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendClick() }),
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = HoloCyan,
                    unfocusedBorderColor = ObsidianOutline,
                    focusedContainerColor = ObsidianCard,
                    unfocusedContainerColor = ObsidianCard
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("command_text_input")
            )

            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .background(
                        color = if (isListeningCommand) {
                            EmeraldOnline.copy(alpha = 0.25f)
                        } else {
                            ObsidianCardElevated
                        },
                        shape = CircleShape
                    )
                    .testTag("voice_mic_button")
            ) {
                Icon(
                    imageVector = if (isListeningCommand) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = stringResource(R.string.voice_mic_placeholder_cd),
                    tint = if (isListeningCommand) EmeraldOnline else HoloCyan
                )
            }

            IconButton(
                onClick = onSendClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .background(ElectricSapphire, CircleShape)
                    .testTag("send_command_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.send_command_cd),
                    tint = MaterialTheme.colorScheme.onSecondary
                )
            }
        }
    }
}

@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    isSpeaking: Boolean,
    onSpeakClick: () -> Unit,
    onSourceClick: (String) -> Unit
) {
    val isUser = message.role == ChatRole.USER.name
    var showThoughts by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .border(
                    1.dp,
                    if (isUser) ElectricSapphire.copy(alpha = 0.5f) else ObsidianOutline,
                    MaterialTheme.shapes.medium
                ),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) ObsidianCardElevated else ObsidianCard
            )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val header = if (isUser) {
                        "BOSS"
                    } else {
                        val who = message.employeeName ?: "JARVIS"
                        "$who • ${message.modelUsed}"
                    }
                    Text(
                        text = header,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) ElectricSapphire else HoloCyan
                    )
                    if (!isUser) {
                        IconButton(
                            onClick = onSpeakClick,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) {
                                    Icons.AutoMirrored.Outlined.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = "Read response aloud",
                                tint = HoloCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (!message.thoughtSummary.isNullOrBlank()) {
                    TextButton(
                        onClick = { showThoughts = !showThoughts },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = if (showThoughts) "Hide Reasoning Trace" else "View Reasoning Trace",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeuralViolet
                        )
                    }
                    if (showThoughts) {
                        Surface(
                            color = ObsidianVoid,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = message.thoughtSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (message.sources.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "GOOGLE SEARCH SOURCES",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldOnline
                    )
                    message.sources.take(5).forEach { source ->
                        val url = source.substringAfter("— ", source).trim()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSourceClick(url) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = "Source link",
                                tint = HoloCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = source,
                                style = MaterialTheme.typography.bodySmall,
                                color = HoloCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StreamingAssistantCard(
    text: String,
    thoughts: String,
    modelId: String,
    sources: List<String>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, HoloCyan.copy(alpha = 0.6f), MaterialTheme.shapes.medium),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "JARVIS • $modelId (STREAMING)",
                style = MaterialTheme.typography.labelSmall,
                color = HoloCyan,
                fontWeight = FontWeight.SemiBold
            )
            if (thoughts.isNotBlank()) {
                Text(
                    text = "Thinking: ${thoughts.takeLast(240)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeuralViolet
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (sources.isNotEmpty()) {
                Text(
                    text = "Sources grounded: ${sources.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOnline
                )
            }
        }
    }
}

@Composable
fun VoiceIntelligenceDispatchCard(
    utterance: String,
    intentSummary: String,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .border(1.dp, EmeraldOnline.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
            .testTag("voice_intelligence_card"),
        colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "VOICE INTELLIGENCE • $intentSummary",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldOnline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Heard: \"$utterance\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}
