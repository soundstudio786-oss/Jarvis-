package com.example.data.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.domain.model.ModelCatalog
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ActivityDetectionConfig
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.RealtimeInputConfig
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Transcription
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.realtimeInputConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "LiveVoiceController"

enum class LiveConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED_CONVERSING,
    ERROR
}

data class LiveTranscriptLine(
    val speaker: String,
    val text: String
)

@OptIn(PublicPreviewAPI::class)
class LiveVoiceController(context: Context) {
    private val appContext = context.applicationContext

    private val _connectionState = MutableStateFlow(LiveConnectionState.DISCONNECTED)
    val connectionState: StateFlow<LiveConnectionState> = _connectionState.asStateFlow()

    private val _transcripts = MutableStateFlow<List<LiveTranscriptLine>>(emptyList())
    val transcripts: StateFlow<List<LiveTranscriptLine>> = _transcripts.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var activeSession: LiveSession? = null
    private var sessionJob: Job? = null

    @SuppressLint("MissingPermission")
    fun startLiveSession(scope: CoroutineScope, languageDirective: String) {
        if (_connectionState.value == LiveConnectionState.CONNECTING ||
            _connectionState.value == LiveConnectionState.CONNECTED_CONVERSING
        ) {
            return
        }
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _connectionState.value = LiveConnectionState.ERROR
            _errorMessage.value = "Microphone permission is required for Gemini Live voice. Tap the Live button or Mic icon to grant access."
            return
        }
        _errorMessage.value = null
        _connectionState.value = LiveConnectionState.CONNECTING

        sessionJob = scope.launch(Dispatchers.IO) {
            try {
                val liveModel = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
                    modelName = ModelCatalog.MODEL_LIVE,
                    generationConfig = liveGenerationConfig {
                        responseModality = ResponseModality.AUDIO
                        // Aoede provides a clear, professional female voice
                        speechConfig = SpeechConfig(voice = Voice("Aoede"))
                        inputAudioTranscription = AudioTranscriptionConfig()
                        outputAudioTranscription = AudioTranscriptionConfig()
                        realtimeInputConfig = realtimeInputConfig {
                            automaticActivityDetection = ActivityDetectionConfig.builder()
                                .setStartSensitivity(ActivityDetectionConfig.Sensitivity.HIGH)
                                .setEndSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                                .setSilenceDurationMs(550)
                                .build()
                            activityHandling = RealtimeInputConfig.ActivityHandling.INTERRUPT
                            turnCoverage = RealtimeInputConfig.TurnCoverage.ONLY_ACTIVITY
                        }
                    },
                    systemInstruction = content {
                        text(
                            """
                            You are JARVIS, Boss's personal female AI assistant and AI Corporation manager.
                            Speak naturally, warmly, and concisely. Address the user as "Boss" occasionally.
                            $languageDirective
                            """.trimIndent()
                        )
                    }
                )

                val session = withTimeout(30_000L) {
                    liveModel.connect()
                }
                activeSession = session
                _connectionState.value = LiveConnectionState.CONNECTED_CONVERSING
                appendTranscript("JARVIS", "Live audio link established with ${ModelCatalog.MODEL_LIVE} (Aoede voice).")

                if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    throw SecurityException("RECORD_AUDIO permission revoked.")
                }
                session.startAudioConversation(
                    functionCallHandler = null,
                    transcriptHandler = ::handleTranscription
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                Log.e(TAG, "Missing microphone permission for Live API", e)
                _connectionState.value = LiveConnectionState.ERROR
                _errorMessage.value = "Microphone permission is required for Live Voice."
            } catch (e: Exception) {
                Log.e(TAG, "Live API conversation failed", e)
                _connectionState.value = LiveConnectionState.ERROR
                _errorMessage.value = e.localizedMessage
                    ?: "Live API connection failed for ${ModelCatalog.MODEL_LIVE}."
            }
        }
    }

    private fun handleTranscription(input: Transcription?, output: Transcription?) {
        input?.text?.takeIf { it.isNotBlank() }?.let { text ->
            appendTranscript("Boss", text)
        }
        output?.text?.takeIf { it.isNotBlank() }?.let { text ->
            appendTranscript("JARVIS", text)
        }
    }

    private fun appendTranscript(speaker: String, text: String) {
        val current = _transcripts.value.toMutableList()
        val last = current.lastOrNull()
        if (last != null && last.speaker == speaker && speaker != "System") {
            current[current.lastIndex] = last.copy(text = "${last.text} $text".trim())
        } else {
            current.add(LiveTranscriptLine(speaker, text.trim()))
        }
        _transcripts.value = current.takeLast(20)
    }

    suspend fun stopLiveSession() {
        try {
            activeSession?.stopAudioConversation()
            activeSession?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing LiveSession: ${e.message}")
        } finally {
            activeSession = null
            sessionJob?.cancel()
            sessionJob = null
            _connectionState.value = LiveConnectionState.DISCONNECTED
        }
    }

    fun clearError() {
        _errorMessage.value = null
        if (_connectionState.value == LiveConnectionState.ERROR) {
            _connectionState.value = LiveConnectionState.DISCONNECTED
        }
    }
}
