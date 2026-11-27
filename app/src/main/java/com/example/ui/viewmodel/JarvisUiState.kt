package com.example.ui.viewmodel

import android.graphics.Bitmap
import com.example.data.ai.ImageAspectOption
import com.example.data.ai.ImageResolutionOption
import com.example.data.device.LoadedMedia
import com.example.domain.model.ApprovalRequest
import com.example.domain.model.ChatMessage
import com.example.domain.model.CommandMode
import com.example.domain.model.CorpReport
import com.example.domain.model.CorpTask
import com.example.domain.model.MemoryItem
import com.example.domain.model.UserSettings

sealed interface StreamUiState {
    data object Idle : StreamUiState
    data object Thinking : StreamUiState
    data class Streaming(
        val partialText: String,
        val partialThoughts: String,
        val modelId: String,
        val sources: List<String>
    ) : StreamUiState
    data class Error(val message: String) : StreamUiState
}

sealed interface StudioImageState {
    data object Idle : StudioImageState
    data object Generating : StudioImageState
    data class Success(val bitmap: Bitmap, val modelUsed: String, val prompt: String) : StudioImageState
    data class Error(val message: String) : StudioImageState
}

sealed interface MediaAnalysisState {
    data object Idle : MediaAnalysisState
    data object Analyzing : MediaAnalysisState
    data class Success(val resultText: String, val modelUsed: String) : MediaAnalysisState
    data class Error(val message: String) : MediaAnalysisState
}

data class ModelTestResult(
    val isTesting: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null
)

data class JarvisDashboardData(
    val settings: UserSettings = UserSettings(),
    val messages: List<ChatMessage> = emptyList(),
    val memories: List<MemoryItem> = emptyList(),
    val tasks: List<CorpTask> = emptyList(),
    val reports: List<CorpReport> = emptyList(),
    val approvals: List<ApprovalRequest> = emptyList()
)

sealed interface FirestoreFeedState {
    data object Loading : FirestoreFeedState
    data class Ready(val data: JarvisDashboardData) : FirestoreFeedState
    data class Error(val message: String) : FirestoreFeedState
}

data class TransientUiState(
    val commandMode: CommandMode = CommandMode.AUTO,
    val attachedMedia: LoadedMedia? = null,
    val attachedMediaLabel: String? = null,
    val streamState: StreamUiState = StreamUiState.Idle,
    val cooBusy: Boolean = false,
    val cooStatusBanner: String? = null,
    val studioImageState: StudioImageState = StudioImageState.Idle,
    val studioReferenceBitmap: Bitmap? = null,
    val selectedAspectRatio: ImageAspectOption = ImageAspectOption.SQUARE_1_1,
    val selectedResolution: ImageResolutionOption = ImageResolutionOption.SIZE_1K,
    val useProImageModel: Boolean = false,
    val mediaAnalysisState: MediaAnalysisState = MediaAnalysisState.Idle,
    val studioMediaToAnalyze: LoadedMedia? = null,
    val studioMediaLabel: String? = null,
    val modelTestResults: Map<String, ModelTestResult> = emptyMap(),
    val lastVoiceUtterance: String? = null,
    val lastVoiceIntentSummary: String? = null,
    val snackbarMessage: String? = null
)
