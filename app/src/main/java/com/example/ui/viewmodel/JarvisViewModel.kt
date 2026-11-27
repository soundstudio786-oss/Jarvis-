package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.LocalPrefsRepository
import com.example.core.LocalVoicePrefs
import com.example.data.ai.ChatStreamEvent
import com.example.data.ai.GeminiAiEngine
import com.example.data.ai.ImageAspectOption
import com.example.data.ai.ImageResolutionOption
import com.example.data.ai.LiveConnectionState
import com.example.data.ai.LiveTranscriptLine
import com.example.data.ai.LiveVoiceController
import com.example.data.device.AndroidDeviceController
import com.example.data.device.VoiceController
import com.example.data.device.VoiceListeningState
import com.example.data.firebase.JarvisFirestoreRepository
import com.example.domain.model.AiEmployee
import com.example.domain.model.ApprovalActionType
import com.example.domain.model.ApprovalRequest
import com.example.domain.model.ApprovalStatus
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.example.domain.model.CommandMode
import com.example.domain.model.CorpTask
import com.example.domain.model.Department
import com.example.domain.model.EmployeeCatalog
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemoryCategory
import com.example.domain.model.MemoryItem
import com.example.domain.model.ModelCatalog
import com.example.domain.model.ModelRouter
import com.example.domain.model.ReportCategory
import com.example.domain.model.TaskPriority
import com.example.domain.model.TaskStatus
import com.example.domain.model.UserSettings
import com.example.domain.model.WorkspaceDepartment
import com.example.domain.voice.VoiceCommandIntent
import com.example.domain.voice.VoiceCommandInterpreter
import com.example.ui.navigation.JarvisNavigationState
import com.example.ui.navigation.JarvisNavigator
import com.example.ui.navigation.JarvisRoute
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "JarvisViewModel"

class JarvisViewModel(
    private val currentUserId: String,
    private val displayName: String,
    private val firestoreRepo: JarvisFirestoreRepository,
    private val localPrefsRepo: LocalPrefsRepository,
    private val aiEngine: GeminiAiEngine,
    val voiceController: VoiceController,
    val liveVoiceController: LiveVoiceController,
    private val deviceController: AndroidDeviceController
) : ViewModel() {

    private val _transient = MutableStateFlow(TransientUiState())
    val transient: StateFlow<TransientUiState> = _transient.asStateFlow()

    private val _navState = MutableStateFlow(JarvisNavigationState())
    val navState: StateFlow<JarvisNavigationState> = _navState.asStateFlow()

    private var initialDeptLoaded = false

    val localVoicePrefs: StateFlow<LocalVoicePrefs> = localPrefsRepo.voicePrefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalVoicePrefs())

    val listeningState: StateFlow<VoiceListeningState> = voiceController.listeningState
    val isSpeaking: StateFlow<Boolean> = voiceController.isSpeaking
    val partialTranscript: StateFlow<String> = voiceController.partialTranscript
    val availableFemaleVoices: StateFlow<List<String>> = voiceController.availableFemaleVoices
    val voiceError: StateFlow<String?> = voiceController.voiceError

    val liveState: StateFlow<LiveConnectionState> = liveVoiceController.connectionState
    val liveTranscripts: StateFlow<List<LiveTranscriptLine>> = liveVoiceController.transcripts
    val liveError: StateFlow<String?> = liveVoiceController.errorMessage

    private var activeAiJob: Job? = null
    private var activeCooJob: Job? = null

    val feedState: StateFlow<FirestoreFeedState> = combine(
        firestoreRepo.observeUserSettings(currentUserId),
        firestoreRepo.observeMessages(currentUserId),
        firestoreRepo.observeMemories(currentUserId),
        firestoreRepo.observeTasks(currentUserId),
        firestoreRepo.observeReports(currentUserId),
        firestoreRepo.observeApprovals(currentUserId)
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val settings = arr[0] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val messages = arr[1] as List<ChatMessage>
        @Suppress("UNCHECKED_CAST")
        val memories = arr[2] as List<MemoryItem>
        @Suppress("UNCHECKED_CAST")
        val tasks = arr[3] as List<com.example.domain.model.CorpTask>
        @Suppress("UNCHECKED_CAST")
        val reports = arr[4] as List<com.example.domain.model.CorpReport>
        @Suppress("UNCHECKED_CAST")
        val approvals = arr[5] as List<ApprovalRequest>
        JarvisDashboardData(settings, messages, memories, tasks, reports, approvals)
    }
        .map<JarvisDashboardData, FirestoreFeedState> { FirestoreFeedState.Ready(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing JARVIS workspace", rootError)
            emit(FirestoreFeedState.Error(rootError.message ?: "Failed to sync JARVIS workspace."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = FirestoreFeedState.Loading
        )

    init {
        viewModelScope.launch {
            firestoreRepo.ensureUserSettingsInitialized(currentUserId, displayName)
        }
        viewModelScope.launch {
            localPrefsRepo.voicePrefs.collect { prefs ->
                if (!initialDeptLoaded) {
                    val savedDept = enumValues<WorkspaceDepartment>()
                        .firstOrNull { it.name == prefs.activeDepartmentName }
                        ?: WorkspaceDepartment.PERSONAL
                    _navState.update {
                        it.copy(
                            activeDepartment = savedDept,
                            scopeDataByDepartment = prefs.scopeByDepartment
                        )
                    }
                    initialDeptLoaded = true
                }
            }
        }
        viewModelScope.launch {
            combine(localVoicePrefs, feedState) { prefs, feed ->
                val lang = (feed as? FirestoreFeedState.Ready)?.data?.settings?.languageMode
                val mode = enumValues<LanguageMode>().firstOrNull { it.name == lang } ?: LanguageMode.AUTO
                prefs to mode
            }.collect { (prefs, langMode) ->
                voiceController.updateSettings(
                    pitch = prefs.voicePitch,
                    rate = prefs.voiceRate,
                    preferredVoiceName = prefs.preferredVoiceName,
                    languageMode = langMode
                )
            }
        }
    }

    private fun currentData(): JarvisDashboardData =
        (feedState.value as? FirestoreFeedState.Ready)?.data ?: JarvisDashboardData()

    private fun currentSettings(): UserSettings = currentData().settings

    private fun currentLanguageMode(): LanguageMode =
        enumValues<LanguageMode>().firstOrNull { it.name == currentSettings().languageMode }
            ?: LanguageMode.AUTO

    fun setCommandMode(mode: CommandMode) {
        _transient.update { it.copy(commandMode = mode) }
    }

    fun clearSnackbar() {
        _transient.update { it.copy(snackbarMessage = null) }
    }

    fun attachChatMedia(uri: Uri) {
        val loaded = deviceController.loadMediaFromUri(uri)
        loaded.onSuccess { media ->
            _transient.update {
                it.copy(
                    attachedMedia = media,
                    attachedMediaLabel = if (media.isVideo) "Video (${media.sizeBytes / 1024} KB)" else "Photo attached"
                )
            }
        }.onFailure { err ->
            _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Failed to attach media") }
        }
    }

    fun clearChatMedia() {
        _transient.update { it.copy(attachedMedia = null, attachedMediaLabel = null) }
    }

    fun sendCommand(rawInput: String) {
        val input = rawInput.trim()
        val media = _transient.value.attachedMedia
        if (input.isEmpty() && media == null) return

        val data = currentData()
        if (data.settings.emergencyStopped) {
            _transient.update {
                it.copy(snackbarMessage = "Emergency Stop is active. Tap RESUME to re-enable JARVIS.")
            }
            return
        }

        if (data.settings.tokensUsed >= data.settings.monthlyTokenBudget) {
            _transient.update {
                it.copy(snackbarMessage = "Monthly token budget reached. Adjust budget in Models Center.")
            }
            return
        }

        voiceController.stopSpeaking()

        // If Boss explicitly selected COO Mode, delegate directly to COO orchestrator
        if (_transient.value.commandMode == CommandMode.COO && media == null) {
            launchCooOrchestration(input)
            return
        }

        // Check for Android Control phrases requiring approval
        maybeQueueAndroidActionFromCommand(input)

        val promptToSend = input.ifBlank { "Analyze the attached media for Boss." }
        val userDisplay = if (media != null) "$promptToSend\n[Attached: ${_transient.value.attachedMediaLabel}]" else promptToSend
        val routing = ModelRouter.route(
            mode = _transient.value.commandMode,
            settings = data.settings,
            hasVisualMedia = media != null
        )

        _transient.update {
            it.copy(
                attachedMedia = null,
                attachedMediaLabel = null,
                streamState = StreamUiState.Thinking
            )
        }

        val activeDept = _navState.value.activeDepartment
        val deptFilteredHistory = data.messages.filter {
            !_navState.value.scopeDataByDepartment ||
                it.department.equals(activeDept.name, ignoreCase = true)
        }

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            firestoreRepo.addMessage(
                ChatMessage(
                    userId = currentUserId,
                    role = ChatRole.USER.name,
                    text = userDisplay,
                    modelUsed = routing.modelId,
                    department = activeDept.name
                )
            )
            try {
                aiEngine.streamChat(
                    prompt = promptToSend,
                    history = deptFilteredHistory,
                    memories = data.memories,
                    languageMode = currentLanguageMode(),
                    activeDepartment = activeDept,
                    routing = routing,
                    attachedMedia = media
                ).collect { event ->
                    when (event) {
                        is ChatStreamEvent.Delta -> {
                            _transient.update {
                                it.copy(
                                    streamState = StreamUiState.Streaming(
                                        partialText = event.accumulatedText,
                                        partialThoughts = event.accumulatedThoughts,
                                        modelId = routing.modelId,
                                        sources = event.sources
                                    )
                                )
                            }
                        }

                        is ChatStreamEvent.Completed -> {
                            _transient.update { it.copy(streamState = StreamUiState.Idle) }
                            firestoreRepo.addMessage(
                                ChatMessage(
                                    userId = currentUserId,
                                    role = ChatRole.JARVIS.name,
                                    text = event.finalText,
                                    modelUsed = routing.modelId,
                                    department = activeDept.name,
                                    thoughtSummary = event.thoughtSummary,
                                    sources = event.sources
                                )
                            )
                            if (event.tokensUsed > 0) {
                                firestoreRepo.updateUserSettings(
                                    currentUserId,
                                    mapOf("tokensUsed" to (currentSettings().tokensUsed + event.tokensUsed))
                                )
                            }
                            if (currentSettings().autoSpeak) {
                                voiceController.speak(event.finalText)
                            }
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out", e)
                _transient.update {
                    it.copy(streamState = StreamUiState.Error("Request timed out after 60s on ${routing.modelId}."))
                }
            } catch (e: CancellationException) {
                _transient.update { it.copy(streamState = StreamUiState.Idle) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _transient.update {
                    it.copy(streamState = StreamUiState.Error(e.localizedMessage ?: "Model call failed on ${routing.modelId}."))
                }
            }
        }
    }

    private fun maybeQueueAndroidActionFromCommand(input: String) {
        val lower = input.lowercase()
        viewModelScope.launch {
            when {
                lower.contains("prepare a message for") || lower.contains("send message to") -> {
                    val recipient = input.substringAfter("for ", "").substringAfter("to ", "").trim()
                        .ifBlank { "Recipient" }.take(80)
                    firestoreRepo.createApproval(
                        actionType = ApprovalActionType.SEND_MESSAGE,
                        recipient = recipient,
                        payloadText = "Draft message requested by Boss: $input"
                    )
                    _transient.update {
                        it.copy(snackbarMessage = "Draft message queued in AI Corp -> Approvals for Boss confirmation.")
                    }
                }
                lower.contains("open whatsapp") -> {
                    firestoreRepo.createApproval(
                        actionType = ApprovalActionType.OPEN_APP,
                        recipient = "WhatsApp",
                        payloadText = "Launch WhatsApp"
                    )
                }
                lower.contains("open my calendar") || lower.contains("create a reminder") -> {
                    firestoreRepo.createApproval(
                        actionType = if (lower.contains("reminder")) ApprovalActionType.SET_ALARM else ApprovalActionType.CREATE_CALENDAR,
                        recipient = "Boss Schedule",
                        payloadText = input
                    )
                }
            }
        }
    }

    fun launchCooOrchestration(objective: String) {
        val cleanObjective = objective.trim()
        if (cleanObjective.isEmpty()) return
        if (currentSettings().emergencyStopped) {
            _transient.update { it.copy(snackbarMessage = "Emergency Stop is active. Resume first.") }
            return
        }

        val activeDept = _navState.value.activeDepartment
        activeCooJob?.cancel()
        activeCooJob = viewModelScope.launch {
            _transient.update {
                it.copy(cooBusy = true, cooStatusBanner = "AI COO planning subtasks via Gemini 4 Carbon...")
            }
            firestoreRepo.addMessage(
                ChatMessage(
                    userId = currentUserId,
                    role = ChatRole.USER.name,
                    text = "[COO Objective] $cleanObjective",
                    modelUsed = ModelCatalog.MODEL_THINKING,
                    department = activeDept.name
                )
            )
            try {
                val plan = aiEngine.planCooDelegation(cleanObjective, ModelCatalog.MODEL_THINKING)
                var totalTokens = plan.tokensUsed

                val wave1 = plan.tasks.filter { !it.dependsOnPrevious }
                val wave2 = plan.tasks.filter { it.dependsOnPrevious }

                val completedOutputs = mutableListOf<Pair<String, String>>()

                suspend fun runSubtask(sub: com.example.data.ai.PlannedSubTask, contextText: String) {
                    val employee = EmployeeCatalog.findById(sub.employeeId)
                    val decision = ModelRouter.route(
                        mode = CommandMode.AUTO,
                        settings = currentSettings(),
                        requiredCapability = employee.primaryCapability
                    )
                    val initialLogs = listOf("COO assigned to ${employee.name} using ${decision.modelId}")
                    val taskIdResult = firestoreRepo.createTask(
                        title = sub.title,
                        description = sub.description,
                        employeeId = employee.id,
                        employeeName = employee.name,
                        department = employee.department.title,
                        modelUsed = decision.modelId,
                        priority = sub.priority,
                        initialLog = initialLogs.first()
                    )
                    val taskId = taskIdResult.getOrNull() ?: return
                    try {
                        val res = aiEngine.executeEmployeeTask(
                            employee = employee,
                            taskTitle = sub.title,
                            taskDescription = sub.description,
                            priorContext = contextText,
                            modelId = decision.modelId
                        )
                        totalTokens += res.tokensUsed
                        val finalStatus = if (employee.requiresExternalTool != null) {
                            TaskStatus.WAITING_APPROVAL
                        } else {
                            TaskStatus.COMPLETED
                        }
                        val updatedLogs = initialLogs + listOfNotNull(
                            "Executed via ${decision.modelId} (${res.tokensUsed} tokens)",
                            employee.requiresExternalTool?.let { "External note: $it" }
                        )
                        firestoreRepo.updateTaskProgress(
                            taskId = taskId,
                            status = finalStatus,
                            modelUsed = decision.modelId,
                            resultSummary = res.output,
                            logs = updatedLogs
                        )
                        synchronized(completedOutputs) {
                            completedOutputs.add(employee.name to res.output)
                        }
                    } catch (e: CancellationException) {
                        firestoreRepo.updateTaskProgress(
                            taskId = taskId,
                            status = TaskStatus.CANCELLED,
                            modelUsed = decision.modelId,
                            resultSummary = "Cancelled by Emergency Stop.",
                            logs = initialLogs + "Cancelled by Boss"
                        )
                        throw e
                    } catch (e: Exception) {
                        firestoreRepo.updateTaskProgress(
                            taskId = taskId,
                            status = TaskStatus.FAILED,
                            modelUsed = decision.modelId,
                            resultSummary = e.localizedMessage ?: "Execution failed",
                            logs = initialLogs + "Error: ${e.localizedMessage}"
                        )
                    }
                }

                _transient.update {
                    it.copy(cooStatusBanner = "Executing ${wave1.size} parallel department tasks...")
                }
                coroutineScope {
                    wave1.map { sub -> async { runSubtask(sub, "") } }.awaitAll()
                }

                if (wave2.isNotEmpty()) {
                    _transient.update {
                        it.copy(cooStatusBanner = "Executing ${wave2.size} dependent review/synthesis tasks...")
                    }
                    val priorContext = completedOutputs.joinToString("\n\n") { (emp, out) ->
                        "[$emp]: ${out.take(1500)}"
                    }
                    for (sub in wave2) {
                        runSubtask(sub, priorContext)
                    }
                }

                _transient.update {
                    it.copy(cooStatusBanner = "COO synthesizing final deliverable report...")
                }
                val (finalReport, synthTokens) = aiEngine.synthesizeFinalReport(
                    objective = cleanObjective,
                    taskOutputs = completedOutputs,
                    modelId = ModelCatalog.MODEL_GENERAL
                )
                totalTokens += synthTokens

                firestoreRepo.createReport(
                    title = cleanObjective.take(180),
                    category = ReportCategory.EXECUTIVE,
                    authorEmployee = "AI COO / Main Manager",
                    modelUsed = ModelCatalog.MODEL_THINKING,
                    summary = finalReport,
                    sources = emptyList()
                )
                firestoreRepo.addMessage(
                    ChatMessage(
                        userId = currentUserId,
                        role = ChatRole.JARVIS.name,
                        text = finalReport,
                        modelUsed = ModelCatalog.MODEL_THINKING,
                        department = activeDept.name,
                        employeeName = "AI COO"
                    )
                )
                if (totalTokens > 0) {
                    firestoreRepo.updateUserSettings(
                        currentUserId,
                        mapOf("tokensUsed" to (currentSettings().tokensUsed + totalTokens))
                    )
                }
                if (currentSettings().autoSpeak) {
                    voiceController.speak("Boss, the AI COO has completed your objective and saved the executive report.")
                }
                _transient.update {
                    it.copy(cooBusy = false, cooStatusBanner = null, snackbarMessage = "COO report ready in Reports Center.")
                }
            } catch (e: CancellationException) {
                _transient.update { it.copy(cooBusy = false, cooStatusBanner = null) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "COO orchestration failed", e)
                _transient.update {
                    it.copy(
                        cooBusy = false,
                        cooStatusBanner = null,
                        snackbarMessage = "COO Error: ${e.localizedMessage ?: "Failed to execute plan."}"
                    )
                }
            }
        }
    }

    fun assignSingleEmployeeTask(employee: AiEmployee, taskPrompt: String) {
        val clean = taskPrompt.trim()
        if (clean.isEmpty()) return
        if (currentSettings().emergencyStopped) {
            _transient.update { it.copy(snackbarMessage = "Emergency Stop is active. Resume first.") }
            return
        }
        viewModelScope.launch {
            val decision = ModelRouter.route(
                mode = CommandMode.AUTO,
                settings = currentSettings(),
                requiredCapability = employee.primaryCapability
            )
            val taskId = firestoreRepo.createTask(
                title = "${employee.name}: ${clean.take(80)}",
                description = clean,
                employeeId = employee.id,
                employeeName = employee.name,
                department = employee.department.title,
                modelUsed = decision.modelId,
                priority = TaskPriority.HIGH,
                initialLog = "Direct assignment by Boss via ${decision.modelId}"
            ).getOrNull() ?: return@launch

            try {
                val result = aiEngine.executeEmployeeTask(
                    employee = employee,
                    taskTitle = clean.take(100),
                    taskDescription = clean,
                    priorContext = "",
                    modelId = decision.modelId
                )
                val finalStatus = if (employee.requiresExternalTool != null) {
                    TaskStatus.WAITING_APPROVAL
                } else {
                    TaskStatus.COMPLETED
                }
                firestoreRepo.updateTaskProgress(
                    taskId = taskId,
                    status = finalStatus,
                    modelUsed = decision.modelId,
                    resultSummary = result.output,
                    logs = listOf(
                        "Direct assignment via ${decision.modelId}",
                        "Completed (${result.tokensUsed} tokens)"
                    )
                )
                val repCat = when (employee.department) {
                    Department.RESEARCH -> ReportCategory.RESEARCH
                    Department.DEVELOPMENT -> ReportCategory.DEVELOPMENT
                    Department.VIDEO_MEDIA -> ReportCategory.MEDIA
                    Department.BUSINESS_FINANCE, Department.MARKETING -> ReportCategory.BUSINESS
                    Department.MANAGEMENT -> ReportCategory.EXECUTIVE
                }
                firestoreRepo.createReport(
                    title = "${employee.name} — ${clean.take(90)}",
                    category = repCat,
                    authorEmployee = employee.name,
                    modelUsed = decision.modelId,
                    summary = result.output,
                    sources = result.sources
                )
                _transient.update { it.copy(snackbarMessage = "${employee.name} completed the task.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                firestoreRepo.updateTaskProgress(
                    taskId = taskId,
                    status = TaskStatus.FAILED,
                    modelUsed = decision.modelId,
                    resultSummary = e.localizedMessage ?: "Failed",
                    logs = listOf("Error: ${e.localizedMessage}")
                )
                _transient.update { it.copy(snackbarMessage = "${employee.name} failed: ${e.localizedMessage}") }
            }
        }
    }

    fun emergencyStopAll() {
        activeAiJob?.cancel()
        activeCooJob?.cancel()
        voiceController.stopSpeaking()
        voiceController.stopListening()
        viewModelScope.launch {
            liveVoiceController.stopLiveSession()
            val newStopState = !currentSettings().emergencyStopped
            firestoreRepo.updateUserSettings(
                currentUserId,
                mapOf("emergencyStopped" to newStopState)
            )
            _transient.update {
                it.copy(
                    streamState = StreamUiState.Idle,
                    cooBusy = false,
                    cooStatusBanner = null,
                    snackbarMessage = if (newStopState) "EMERGENCY STOP ENGAGED. All AI workers halted." else "JARVIS Systems Resumed."
                )
            }
        }
    }

    // --- Studio Image Generation & Vision/Video Inspection ---
    fun setStudioAspectRatio(option: ImageAspectOption) {
        _transient.update { it.copy(selectedAspectRatio = option) }
    }

    fun setStudioResolution(option: ImageResolutionOption) {
        _transient.update { it.copy(selectedResolution = option) }
    }

    fun setUseProImageModel(usePro: Boolean) {
        _transient.update { it.copy(useProImageModel = usePro) }
    }

    fun setStudioReferenceImage(uri: Uri) {
        deviceController.loadMediaFromUri(uri).onSuccess { media ->
            if (!media.isVideo && media.bitmap != null) {
                _transient.update { it.copy(studioReferenceBitmap = media.bitmap) }
            } else {
                _transient.update { it.copy(snackbarMessage = "Please choose an image for image-to-image editing.") }
            }
        }.onFailure { err ->
            _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Failed to load image.") }
        }
    }

    fun clearStudioReferenceImage() {
        _transient.update { it.copy(studioReferenceBitmap = null) }
    }

    fun generateStudioImage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val state = _transient.value
        val modelId = if (state.useProImageModel) {
            ModelCatalog.MODEL_IMAGE_PRO
        } else {
            ModelCatalog.MODEL_IMAGE_STANDARD
        }

        _transient.update { it.copy(studioImageState = StudioImageState.Generating) }
        viewModelScope.launch {
            try {
                val bitmap = aiEngine.generateOrEditImage(
                    prompt = clean,
                    modelId = modelId,
                    aspectOption = state.selectedAspectRatio,
                    resolutionOption = state.selectedResolution,
                    referenceBitmap = state.studioReferenceBitmap
                )
                _transient.update {
                    it.copy(studioImageState = StudioImageState.Success(bitmap, modelId, clean))
                }
            } catch (e: TimeoutCancellationException) {
                _transient.update {
                    it.copy(studioImageState = StudioImageState.Error("Image generation timed out after 60s."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio image generation failed", e)
                _transient.update {
                    it.copy(studioImageState = StudioImageState.Error(e.localizedMessage ?: "Image generation failed."))
                }
            }
        }
    }

    fun pickStudioMediaForAnalysis(uri: Uri) {
        deviceController.loadMediaFromUri(uri).onSuccess { media ->
            _transient.update {
                it.copy(
                    studioMediaToAnalyze = media,
                    studioMediaLabel = if (media.isVideo) "Video ready (${media.sizeBytes / 1024} KB)" else "Photo ready (${media.sizeBytes / 1024} KB)",
                    mediaAnalysisState = MediaAnalysisState.Idle
                )
            }
        }.onFailure { err ->
            _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Could not load media.") }
        }
    }

    fun analyzeStudioMedia(question: String) {
        val media = _transient.value.studioMediaToAnalyze ?: return
        val prompt = question.trim().ifBlank {
            if (media.isVideo) "Analyze this video for key events, visual details, and actionable takeaways."
            else "Analyze this image in detail for Boss."
        }
        val routing = ModelRouter.route(CommandMode.AUTO, currentSettings(), hasVisualMedia = true)
        _transient.update { it.copy(mediaAnalysisState = MediaAnalysisState.Analyzing) }
        viewModelScope.launch {
            try {
                var finalOutput = ""
                aiEngine.streamChat(
                    prompt = prompt,
                    history = emptyList(),
                    memories = emptyList(),
                    languageMode = currentLanguageMode(),
                    routing = routing,
                    attachedMedia = media
                ).collect { event ->
                    if (event is ChatStreamEvent.Completed) {
                        finalOutput = event.finalText
                    }
                }
                _transient.update {
                    it.copy(mediaAnalysisState = MediaAnalysisState.Success(finalOutput, routing.modelId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _transient.update {
                    it.copy(mediaAnalysisState = MediaAnalysisState.Error(e.localizedMessage ?: "Media analysis failed."))
                }
            }
        }
    }

    // --- State-Managed Navigation & Department Context ---
    fun navigateTo(route: JarvisRoute) {
        _navState.update { JarvisNavigator.navigateTo(it, route) }
    }

    fun navigateBack() {
        _navState.update { JarvisNavigator.navigateBack(it) }
    }

    fun selectDepartment(department: WorkspaceDepartment) {
        initialDeptLoaded = true
        _navState.update { JarvisNavigator.selectDepartment(it, department) }
        viewModelScope.launch {
            localPrefsRepo.setActiveDepartment(department)
        }
    }

    fun setScopeByDepartment(scoped: Boolean) {
        initialDeptLoaded = true
        _navState.update { JarvisNavigator.setScopeByDepartment(it, scoped) }
        viewModelScope.launch {
            localPrefsRepo.setScopeByDepartment(scoped)
        }
    }

    // --- Task Manager CRUD ---
    fun createManualTask(
        title: String,
        description: String,
        department: WorkspaceDepartment,
        priority: TaskPriority,
        runWithAi: Boolean
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val specialist = EmployeeCatalog.findById(department.defaultEmployeeId)
        val routing = ModelRouter.route(
            mode = CommandMode.AUTO,
            settings = currentSettings(),
            requiredCapability = specialist.primaryCapability
        )
        viewModelScope.launch {
            val taskResult = firestoreRepo.createTask(
                title = cleanTitle,
                description = description.ifBlank { cleanTitle },
                employeeId = if (runWithAi) specialist.id else "boss_manual",
                employeeName = if (runWithAi) specialist.name else "Boss",
                department = department.title,
                modelUsed = if (runWithAi) routing.modelId else "manual",
                priority = priority,
                initialLog = if (runWithAi) "Assigned to ${specialist.name} (${department.title})" else "Created in ${department.title} Task Manager",
                status = if (runWithAi) TaskStatus.RUNNING else TaskStatus.PENDING
            )
            val taskId = taskResult.getOrNull()
            if (taskId == null) {
                _transient.update { it.copy(snackbarMessage = "Failed to save task.") }
                return@launch
            }
            if (!runWithAi) {
                _transient.update { it.copy(snackbarMessage = "Task added to ${department.title}.") }
            } else {
                executeAiTaskAsync(
                    taskId = taskId,
                    employeeId = specialist.id,
                    title = cleanTitle,
                    description = description.ifBlank { cleanTitle }
                )
            }
        }
    }

    fun runPendingTaskWithAi(task: CorpTask) {
        if (currentSettings().emergencyStopped) {
            _transient.update { it.copy(snackbarMessage = "Emergency Stop is active. Resume first.") }
            return
        }
        val deptEnum = WorkspaceDepartment.entries.firstOrNull {
            it.title.equals(task.department, ignoreCase = true) || it.matchesCorpDepartment(task.department)
        } ?: _navState.value.activeDepartment
        val empId = if (task.employeeId.isBlank() || task.employeeId == "boss_manual") {
            deptEnum.defaultEmployeeId
        } else {
            task.employeeId
        }
        viewModelScope.launch {
            val specialist = EmployeeCatalog.findById(empId)
            val routing = ModelRouter.route(
                mode = CommandMode.AUTO,
                settings = currentSettings(),
                requiredCapability = specialist.primaryCapability
            )
            firestoreRepo.updateTaskProgress(
                taskId = task.id,
                status = TaskStatus.RUNNING,
                modelUsed = routing.modelId,
                resultSummary = task.resultSummary,
                logs = task.logs + "Started AI execution via ${specialist.name}"
            )
            executeAiTaskAsync(task.id, specialist.id, task.title, task.description)
        }
    }

    private suspend fun executeAiTaskAsync(
        taskId: String,
        employeeId: String,
        title: String,
        description: String
    ) {
        val employee = EmployeeCatalog.findById(employeeId)
        val decision = ModelRouter.route(
            mode = CommandMode.AUTO,
            settings = currentSettings(),
            requiredCapability = employee.primaryCapability
        )
        try {
            val result = aiEngine.executeEmployeeTask(
                employee = employee,
                taskTitle = title,
                taskDescription = description,
                priorContext = "",
                modelId = decision.modelId
            )
            val finalStatus = if (employee.requiresExternalTool != null) {
                TaskStatus.WAITING_APPROVAL
            } else {
                TaskStatus.COMPLETED
            }
            firestoreRepo.updateTaskProgress(
                taskId = taskId,
                status = finalStatus,
                modelUsed = decision.modelId,
                resultSummary = result.output,
                logs = listOf("Executed via ${decision.modelId} (${result.tokensUsed} tokens)")
            )
            _transient.update { it.copy(snackbarMessage = "${employee.name} completed '$title'.") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            firestoreRepo.updateTaskProgress(
                taskId = taskId,
                status = TaskStatus.FAILED,
                modelUsed = decision.modelId,
                resultSummary = e.localizedMessage ?: "Task execution failed",
                logs = listOf("Error: ${e.localizedMessage}")
            )
        }
    }

    fun toggleTaskCompletion(task: CorpTask) {
        val newStatus = if (task.status == TaskStatus.COMPLETED.name) {
            TaskStatus.PENDING
        } else {
            TaskStatus.COMPLETED
        }
        viewModelScope.launch {
            firestoreRepo.updateTaskDetails(
                taskId = task.id,
                updates = mapOf(
                    "status" to newStatus.name,
                    "logs" to (task.logs + "Marked ${newStatus.label} by Boss").takeLast(30)
                )
            ).onFailure { err ->
                _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Failed to update task") }
            }
        }
    }

    fun updateTask(
        task: CorpTask,
        title: String,
        description: String,
        department: WorkspaceDepartment,
        priority: TaskPriority
    ) {
        viewModelScope.launch {
            firestoreRepo.updateTaskDetails(
                taskId = task.id,
                updates = mapOf(
                    "title" to title.trim().take(200),
                    "description" to description.trim().take(4000),
                    "department" to department.title,
                    "priority" to priority.name
                )
            ).onSuccess {
                _transient.update { it.copy(snackbarMessage = "Task updated.") }
            }.onFailure { err ->
                _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Could not edit task.") }
            }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteTask(taskId).onSuccess {
                _transient.update { it.copy(snackbarMessage = "Task deleted.") }
            }
        }
    }

    // --- Voice Command Intelligence & Live API ---
    fun clearVoiceIntentBanner() {
        _transient.update { it.copy(lastVoiceUtterance = null, lastVoiceIntentSummary = null) }
    }

    fun processVoiceCommand(spokenText: String) {
        if (_transient.value.attachedMedia != null) {
            sendCommand(spokenText)
            return
        }
        val intent = VoiceCommandInterpreter.interpret(spokenText)
        when (intent) {
            is VoiceCommandIntent.EmergencyStop -> {
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "Action: Emergency Stop"
                    )
                }
                emergencyStopAll()
            }

            is VoiceCommandIntent.ToggleLiveVoice -> {
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "Action: Toggle Gemini Live Audio"
                    )
                }
                toggleLiveVoiceSession()
            }

            is VoiceCommandIntent.SwitchDepartment -> {
                selectDepartment(intent.department)
                val msg = "Switched to ${intent.department.title} department, Boss."
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "Department -> ${intent.department.title}",
                        snackbarMessage = msg
                    )
                }
                if (currentSettings().autoSpeak) voiceController.speak(msg)
            }

            is VoiceCommandIntent.Navigate -> {
                if (intent.goBack) {
                    navigateBack()
                    _transient.update {
                        it.copy(
                            lastVoiceUtterance = spokenText,
                            lastVoiceIntentSummary = "Navigation -> Back"
                        )
                    }
                    if (currentSettings().autoSpeak) voiceController.speak("Going back, Boss.")
                } else {
                    intent.departmentHint?.let { selectDepartment(it) }
                    navigateTo(intent.route)
                    val label = intent.route.name.lowercase().replaceFirstChar { c -> c.uppercase() }
                    _transient.update {
                        it.copy(
                            lastVoiceUtterance = spokenText,
                            lastVoiceIntentSummary = "Navigate -> $label"
                        )
                    }
                    if (currentSettings().autoSpeak) voiceController.speak("Opening $label, Boss.")
                }
            }

            is VoiceCommandIntent.AddTask -> {
                val targetDept = intent.department ?: _navState.value.activeDepartment
                if (intent.department != null) selectDepartment(targetDept)
                createManualTask(
                    title = intent.title,
                    description = "Voice command: $spokenText",
                    department = targetDept,
                    priority = intent.priority,
                    runWithAi = intent.runWithAi
                )
                val feedback = "Added ${intent.priority.label} priority ${targetDept.title} task: ${intent.title}"
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "Task Added (${targetDept.title}) -> ${intent.title}"
                    )
                }
                if (currentSettings().autoSpeak) voiceController.speak(feedback)
            }

            is VoiceCommandIntent.CompleteTask -> {
                val openTasks = currentData().tasks.filter { it.status != TaskStatus.COMPLETED.name }
                val match = openTasks.firstOrNull {
                    it.title.contains(intent.query, ignoreCase = true) ||
                        intent.query.split(" ").any { word -> word.length >= 3 && it.title.contains(word, ignoreCase = true) }
                }
                if (match != null) {
                    toggleTaskCompletion(match)
                    val msg = "Marked '${match.title}' completed, Boss."
                    _transient.update {
                        it.copy(
                            lastVoiceUtterance = spokenText,
                            lastVoiceIntentSummary = "Task Completed -> ${match.title}",
                            snackbarMessage = msg
                        )
                    }
                    if (currentSettings().autoSpeak) voiceController.speak(msg)
                } else {
                    val msg = "I could not find an open task matching '${intent.query}'."
                    _transient.update {
                        it.copy(
                            lastVoiceUtterance = spokenText,
                            lastVoiceIntentSummary = "Task Match Not Found -> ${intent.query}",
                            snackbarMessage = msg
                        )
                    }
                    if (currentSettings().autoSpeak) voiceController.speak(msg)
                }
            }

            is VoiceCommandIntent.ListTasks -> {
                val dept = intent.department ?: _navState.value.activeDepartment
                if (intent.department != null) selectDepartment(dept)
                navigateTo(JarvisRoute.TASKS)
                val openInDept = currentData().tasks.filter {
                    dept.matchesCorpDepartment(it.department) && it.status != TaskStatus.COMPLETED.name
                }
                val spoken = if (openInDept.isEmpty()) {
                    "You have no open tasks in ${dept.title}, Boss."
                } else {
                    val top = openInDept.take(3).joinToString(", ") { it.title }
                    "You have ${openInDept.size} open ${dept.title} tasks, Boss. Top items: $top."
                }
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "List Tasks (${dept.title}): ${openInDept.size} open"
                    )
                }
                if (currentSettings().autoSpeak) voiceController.speak(spoken)
            }

            is VoiceCommandIntent.SaveMemory -> {
                saveMemory(
                    category = MemoryCategory.FACT,
                    title = intent.title,
                    content = intent.content
                )
                val msg = "Saved to ${_navState.value.activeDepartment.title} memory, Boss."
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "Memory Saved -> ${intent.title}",
                        snackbarMessage = msg
                    )
                }
                if (currentSettings().autoSpeak) voiceController.speak(msg)
            }

            is VoiceCommandIntent.SwitchCommandMode -> {
                setCommandMode(intent.mode)
                val msg = "Switched to ${intent.mode.label} mode."
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "AI Mode -> ${intent.mode.label}",
                        snackbarMessage = msg
                    )
                }
                if (currentSettings().autoSpeak) voiceController.speak(msg)
            }

            is VoiceCommandIntent.DelegateToCoo -> {
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "AI COO Delegation -> ${intent.objective.take(40)}"
                    )
                }
                launchCooOrchestration(intent.objective)
            }

            is VoiceCommandIntent.ConversationPrompt -> {
                intent.inferredDepartment?.let { selectDepartment(it) }
                _transient.update {
                    it.copy(
                        lastVoiceUtterance = spokenText,
                        lastVoiceIntentSummary = "AI Query (${_navState.value.activeDepartment.title})"
                    )
                }
                sendCommand(intent.prompt)
            }
        }
    }

    fun toggleSingleMicListening() {
        if (listeningState.value == VoiceListeningState.LISTENING_COMMAND) {
            voiceController.stopListening()
        } else {
            voiceController.startSingleCommandListening(currentLanguageMode()) { recognized ->
                processVoiceCommand(recognized)
            }
        }
    }

    fun toggleWakeWordStandby(enabled: Boolean) {
        viewModelScope.launch {
            localPrefsRepo.setWakeWordEnabled(enabled)
            voiceController.setWakeWordStandby(enabled, currentLanguageMode()) { command ->
                processVoiceCommand(command)
            }
        }
    }

    fun toggleLiveVoiceSession() {
        if (liveState.value == LiveConnectionState.CONNECTED_CONVERSING ||
            liveState.value == LiveConnectionState.CONNECTING
        ) {
            viewModelScope.launch { liveVoiceController.stopLiveSession() }
        } else {
            voiceController.stopListening()
            voiceController.stopSpeaking()
            val langDesc = when (currentLanguageMode()) {
                LanguageMode.AUTO -> "Match Boss's language automatically across English, Urdu, and Roman Urdu."
                LanguageMode.ENGLISH -> "Speak in English."
                LanguageMode.URDU -> "Speak in Urdu."
                LanguageMode.ROMAN_URDU -> "Speak in Roman Urdu / Urdu."
            }
            val deptContext = _navState.value.activeDepartment.systemDirective
            liveVoiceController.startLiveSession(viewModelScope, "$langDesc $deptContext")
        }
    }

    // --- Models, Memory, Approvals & Settings ---
    fun testModel(modelId: String) {
        _transient.update { state ->
            state.copy(modelTestResults = state.modelTestResults + (modelId to ModelTestResult(isTesting = true)))
        }
        viewModelScope.launch {
            val res = aiEngine.testModelConnection(modelId)
            _transient.update { state ->
                val result = res.fold(
                    onSuccess = { ModelTestResult(isTesting = false, successMessage = it) },
                    onFailure = { ModelTestResult(isTesting = false, errorMessage = it.localizedMessage ?: "Failed") }
                )
                state.copy(modelTestResults = state.modelTestResults + (modelId to result))
            }
        }
    }

    fun setAutoRouting(enabled: Boolean) {
        viewModelScope.launch {
            firestoreRepo.updateUserSettings(currentUserId, mapOf("autoRouting" to enabled))
        }
    }

    fun setPreferredModel(modelId: String) {
        viewModelScope.launch {
            firestoreRepo.updateUserSettings(currentUserId, mapOf("preferredModel" to modelId))
        }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch {
            firestoreRepo.updateUserSettings(currentUserId, mapOf("languageMode" to mode.name))
        }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            firestoreRepo.updateUserSettings(currentUserId, mapOf("autoSpeak" to enabled))
        }
    }

    fun setMonthlyBudget(tokens: Long) {
        viewModelScope.launch {
            firestoreRepo.updateUserSettings(
                currentUserId,
                mapOf("monthlyTokenBudget" to tokens.coerceIn(10_000L, 50_000_000L))
            )
        }
    }

    fun updateVoicePitch(pitch: Float) {
        viewModelScope.launch { localPrefsRepo.updateVoicePitch(pitch) }
    }

    fun updateVoiceRate(rate: Float) {
        viewModelScope.launch { localPrefsRepo.updateVoiceRate(rate) }
    }

    fun updatePreferredVoice(name: String) {
        viewModelScope.launch { localPrefsRepo.updatePreferredVoice(name) }
    }

    fun saveMemory(category: MemoryCategory, title: String, content: String, existingId: String? = null) {
        // Security check: refuse storing obvious API keys or passwords in ordinary memory
        val lower = content.lowercase()
        if (lower.contains("sk-") || lower.contains("aiza") || lower.contains("password=")) {
            _transient.update {
                it.copy(snackbarMessage = "Security guard: Do not store API keys or passwords in conversation memory.")
            }
            return
        }
        val activeDeptName = _navState.value.activeDepartment.name
        viewModelScope.launch {
            firestoreRepo.saveMemory(
                category = category,
                title = title,
                content = content,
                existingId = existingId,
                department = activeDeptName
            ).onFailure { err ->
                _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Failed to save memory.") }
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch { firestoreRepo.deleteMemory(memoryId) }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            firestoreRepo.clearMessages(currentUserId).onSuccess {
                _transient.update { it.copy(snackbarMessage = "Conversation history cleared.") }
            }
        }
    }

    fun createApproval(actionType: ApprovalActionType, recipient: String, payloadText: String) {
        viewModelScope.launch {
            firestoreRepo.createApproval(actionType, recipient, payloadText)
                .onSuccess {
                    _transient.update { it.copy(snackbarMessage = "Queued for Boss approval.") }
                }
        }
    }

    fun approveAndExecuteAction(request: ApprovalRequest) {
        viewModelScope.launch {
            val exec = deviceController.executeApprovedAction(request)
            exec.onSuccess { msg ->
                firestoreRepo.updateApprovalStatus(request.id, ApprovalStatus.EXECUTED)
                _transient.update { it.copy(snackbarMessage = msg) }
            }.onFailure { err ->
                _transient.update { it.copy(snackbarMessage = err.localizedMessage ?: "Action failed.") }
            }
        }
    }

    fun rejectAction(request: ApprovalRequest) {
        viewModelScope.launch {
            firestoreRepo.updateApprovalStatus(request.id, ApprovalStatus.REJECTED)
        }
    }

    fun openExternalUrl(url: String) {
        if (!deviceController.openExternalUrl(url)) {
            _transient.update { it.copy(snackbarMessage = "No browser app found to open link.") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceController.release()
        activeAiJob?.cancel()
        activeCooJob?.cancel()
    }

    companion object {
        fun provideFactory(
            currentUserId: String,
            displayName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                JarvisViewModel(
                    currentUserId = currentUserId,
                    displayName = displayName,
                    firestoreRepo = JarvisFirestoreRepository(app),
                    localPrefsRepo = LocalPrefsRepository(app),
                    aiEngine = GeminiAiEngine(),
                    voiceController = VoiceController(app),
                    liveVoiceController = LiveVoiceController(app),
                    deviceController = AndroidDeviceController(app)
                )
            }
        }
    }
}
