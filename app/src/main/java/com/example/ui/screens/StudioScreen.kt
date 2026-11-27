package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ai.ImageAspectOption
import com.example.data.ai.ImageResolutionOption
import com.example.ui.theme.AmberPending
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricSapphire
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianOutline
import com.example.ui.viewmodel.JarvisViewModel
import com.example.ui.viewmodel.MediaAnalysisState
import com.example.ui.viewmodel.StudioImageState
import com.example.ui.viewmodel.TransientUiState

@Composable
fun StudioScreen(
    transient: TransientUiState,
    viewModel: JarvisViewModel
) {
    var imagePrompt by remember { mutableStateOf("") }
    var analysisQuestion by remember { mutableStateOf("") }

    val refImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setStudioReferenceImage(uri)
    }

    val mediaAnalyzerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.pickStudioMediaForAnalysis(uri)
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
            // 1. Image Generation & Editing Studio
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = HoloCyan)
                        Text(
                            text = "Image Studio (Nano Banana 2.1 & Gemini 3 Pro)",
                            style = MaterialTheme.typography.titleLarge,
                            color = HoloCyan
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (transient.useProImageModel) "Gemini 3 Pro Image Preview" else "Nano Banana 2.1 (Fast)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Switch to Studio Pro for high-fidelity typography & 4K branding",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = transient.useProImageModel,
                            onCheckedChange = { viewModel.setUseProImageModel(it) },
                            modifier = Modifier.testTag("studio_pro_model_switch")
                        )
                    }

                    Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge, color = HoloCyan)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ImageAspectOption.entries.forEach { ratio ->
                            FilterChip(
                                selected = transient.selectedAspectRatio == ratio,
                                onClick = { viewModel.setStudioAspectRatio(ratio) },
                                label = { Text(ratio.label) }
                            )
                        }
                    }

                    Text("Resolution", style = MaterialTheme.typography.labelLarge, color = HoloCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ImageResolutionOption.entries.forEach { res ->
                            FilterChip(
                                selected = transient.selectedResolution == res,
                                onClick = { viewModel.setStudioResolution(res) },
                                label = { Text(res.label) }
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                refImagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Text(if (transient.studioReferenceBitmap != null) "Change Reference Photo" else "Edit Reference Photo (Optional)")
                        }
                        if (transient.studioReferenceBitmap != null) {
                            IconButton(onClick = { viewModel.clearStudioReferenceImage() }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear reference image")
                            }
                        }
                    }

                    transient.studioReferenceBitmap?.let { refBmp ->
                        Image(
                            bitmap = refBmp.asImageBitmap(),
                            contentDescription = "Reference image for editing",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentScale = ContentScale.Fit
                        )
                    }

                    OutlinedTextField(
                        value = imagePrompt,
                        onValueChange = { imagePrompt = it },
                        label = { Text("Describe the image or edit for Boss...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_image_prompt")
                    )

                    Button(
                        onClick = { viewModel.generateStudioImage(imagePrompt) },
                        enabled = imagePrompt.isNotBlank() && transient.studioImageState !is StudioImageState.Generating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("studio_generate_image_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricSapphire)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Generate Image")
                    }

                    when (val state = transient.studioImageState) {
                        is StudioImageState.Idle -> Unit
                        is StudioImageState.Generating -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(color = HoloCyan)
                                Text(
                                    text = "Synthesizing ${transient.selectedAspectRatio.label} at ${transient.selectedResolution.label} (30-60s)...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        is StudioImageState.Success -> {
                            Text(
                                text = "Generated via ${state.modelUsed}",
                                style = MaterialTheme.typography.labelSmall,
                                color = HoloCyan
                            )
                            Image(
                                bitmap = state.bitmap.asImageBitmap(),
                                contentDescription = "Generated image: ${state.prompt}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(300.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        is StudioImageState.Error -> {
                            Text(
                                text = "Error: ${state.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonAlert
                            )
                        }
                    }
                }
            }

            // 2. Photo & Video Understanding (Gemini 4 Neon)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = HoloCyan)
                        Text(
                            text = "Vision & Video Analyzer (Gemini 4 Neon)",
                            style = MaterialTheme.typography.titleLarge,
                            color = HoloCyan
                        )
                    }
                    Text(
                        text = "Select a photo or video (<19MB) via Android's zero-permission Photo Picker for deep multimodal inspection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            mediaAnalyzerPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        modifier = Modifier.testTag("studio_pick_media_button")
                    ) {
                        Text(transient.studioMediaLabel ?: "Pick Photo or Video")
                    }

                    OutlinedTextField(
                        value = analysisQuestion,
                        onValueChange = { analysisQuestion = it },
                        label = { Text("What should Gemini 4 Neon inspect?") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_analysis_question")
                    )

                    Button(
                        onClick = { viewModel.analyzeStudioMedia(analysisQuestion) },
                        enabled = transient.studioMediaToAnalyze != null && transient.mediaAnalysisState !is MediaAnalysisState.Analyzing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("studio_analyze_button")
                    ) {
                        Text("Analyze Media")
                    }

                    when (val mState = transient.mediaAnalysisState) {
                        MediaAnalysisState.Idle -> Unit
                        MediaAnalysisState.Analyzing -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = HoloCyan)
                                Text("Analyzing with Gemini 4 Neon...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is MediaAnalysisState.Success -> {
                            Card(colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Model: ${mState.modelUsed}", style = MaterialTheme.typography.labelSmall, color = HoloCyan)
                                    Text(mState.resultText, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        is MediaAnalysisState.Error -> {
                            Text("Error: ${mState.message}", style = MaterialTheme.typography.bodySmall, color = CrimsonAlert)
                        }
                    }
                }
            }

            // 3. Honest Phase 4 Video Generation & Editing Status
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmberPending.copy(alpha = 0.5f), MaterialTheme.shapes.large),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.MovieCreation, contentDescription = null, tint = AmberPending)
                        Text(
                            text = "Video Generation & FFmpeg Pipeline (Phase 4)",
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberPending
                        )
                    }
                    Text(
                        text = "Not Connected Yet: Real text-to-video (Veo / Runway / Omni) and automated FFmpeg rendering require a Phase 4 cloud media worker and external video API credentials. Meanwhile, AI Video Producer & Script Writer in AI Corp can generate complete storyboards, shot lists, and subtitle scripts right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
