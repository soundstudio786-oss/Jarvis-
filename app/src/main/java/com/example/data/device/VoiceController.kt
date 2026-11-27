package com.example.data.device

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.domain.model.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceController"

enum class VoiceListeningState {
    IDLE,
    LISTENING_COMMAND,
    WAKE_WORD_STANDBY
}

class VoiceController(context: Context) {
    private val appContext = context.applicationContext

    private val _listeningState = MutableStateFlow(VoiceListeningState.IDLE)
    val listeningState: StateFlow<VoiceListeningState> = _listeningState.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _availableFemaleVoices = MutableStateFlow<List<String>>(emptyList())
    val availableFemaleVoices: StateFlow<List<String>> = _availableFemaleVoices.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    private var pitch = 1.05f
    private var rate = 1.0f
    private var preferredVoiceName = ""
    private var currentLanguageMode = LanguageMode.AUTO

    private var onCommandRecognized: ((String) -> Unit)? = null
    private var wakeWordActive = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRestartRunnable: Runnable? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                selectBestFemaleVoice(Locale.US)
                refreshFemaleVoicesList()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    private fun refreshFemaleVoicesList() {
        val voices = tts?.voices.orEmpty()
        val femaleLike = voices.filter { voice ->
            val name = voice.name.lowercase(Locale.ROOT)
            val lang = voice.locale.language
            (lang == "en" || lang == "ur") &&
                (name.contains("female") || name.contains("-f") || name.contains("sfg") ||
                    name.contains("tpf") || name.contains("iol") || name.contains("iom") ||
                    !name.contains("male"))
        }.map { it.name }.sorted()
        _availableFemaleVoices.value = femaleLike.take(12)
    }

    private fun selectBestFemaleVoice(locale: Locale) {
        val engine = tts ?: return
        engine.language = locale
        val voices = engine.voices.orEmpty()
        if (preferredVoiceName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredVoiceName }?.let {
                engine.voice = it
                return
            }
        }
        val match = voices.firstOrNull { v ->
            v.locale.language == locale.language &&
                (v.name.lowercase(Locale.ROOT).contains("female") ||
                    v.name.lowercase(Locale.ROOT).contains("-f"))
        } ?: voices.firstOrNull { v ->
            v.locale.language == locale.language && !v.name.lowercase(Locale.ROOT).contains("male")
        }
        if (match != null) {
            engine.voice = match
        }
    }

    fun updateSettings(
        pitch: Float,
        rate: Float,
        preferredVoiceName: String,
        languageMode: LanguageMode
    ) {
        this.pitch = pitch
        this.rate = rate
        this.preferredVoiceName = preferredVoiceName
        this.currentLanguageMode = languageMode
        if (ttsReady) {
            tts?.setPitch(pitch)
            tts?.setSpeechRate(rate)
        }
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        val clean = text
            .replace(Regex("[*#`_]"), "")
            .replace(Regex("https?://\\S+"), "link")
            .take(1500)
        val hasUrduScript = clean.any { it in '\u0600'..'\u06FF' }
        val targetLocale = when {
            hasUrduScript || currentLanguageMode == LanguageMode.URDU -> Locale("ur", "PK")
            else -> Locale.US
        }
        selectBestFemaleVoice(targetLocale)
        tts?.setPitch(pitch)
        tts?.setSpeechRate(rate)
        _isSpeaking.value = true
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "jarvis_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun startSingleCommandListening(
        languageMode: LanguageMode,
        onResult: (String) -> Unit
    ) {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _voiceError.value = "Speech recognition service is not available on this device."
            return
        }
        _voiceError.value = null
        wakeWordActive = false
        onCommandRecognized = onResult
        startRecognizerInternal(languageMode, isWakeMode = false)
    }

    fun setWakeWordStandby(
        enabled: Boolean,
        languageMode: LanguageMode,
        onWakeCommand: (String) -> Unit
    ) {
        wakeWordActive = enabled
        onCommandRecognized = onWakeCommand
        if (!enabled) {
            if (_listeningState.value == VoiceListeningState.WAKE_WORD_STANDBY) {
                stopListening()
            }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _voiceError.value = "Speech recognition unavailable for foreground wake-word standby."
            wakeWordActive = false
            return
        }
        startRecognizerInternal(languageMode, isWakeMode = true)
    }

    private fun startRecognizerInternal(languageMode: LanguageMode, isWakeMode: Boolean) {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _listeningState.value = if (isWakeMode) {
                            VoiceListeningState.WAKE_WORD_STANDBY
                        } else {
                            VoiceListeningState.LISTENING_COMMAND
                        }
                    }

                    override fun onBeginningOfSpeech() {
                        if (_isSpeaking.value) stopSpeaking()
                    }

                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit

                    override fun onError(error: Int) {
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            wakeWordActive = false
                            _listeningState.value = VoiceListeningState.IDLE
                            _voiceError.value = "Microphone permission is required for voice recognition."
                            return
                        }
                        val shouldRestartWake = isWakeMode && wakeWordActive
                        if (!shouldRestartWake) {
                            _listeningState.value = VoiceListeningState.IDLE
                            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                _voiceError.value = "Voice recognition error (code $error)."
                            }
                        } else {
                            scheduleWakeRestart(languageMode)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        _partialTranscript.value = ""
                        if (isWakeMode) {
                            val lower = text.lowercase(Locale.ROOT)
                            val wakeTriggered = lower.contains("hey jarvis") || lower.contains("jarvis")
                            if (wakeTriggered) {
                                val stripped = text
                                    .replace(Regex("(?i)hey\\s+jarvis[,\\s]*"), "")
                                    .replace(Regex("(?i)^jarvis[,\\s]*"), "")
                                    .trim()
                                if (stripped.isNotEmpty()) {
                                    onCommandRecognized?.invoke(stripped)
                                } else {
                                    speak("Yes, Boss?")
                                }
                            }
                            if (wakeWordActive) {
                                scheduleWakeRestart(languageMode)
                            } else {
                                _listeningState.value = VoiceListeningState.IDLE
                            }
                        } else {
                            _listeningState.value = VoiceListeningState.IDLE
                            if (text.isNotEmpty()) {
                                onCommandRecognized?.invoke(text)
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (!isWakeMode && partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val langTag = when (languageMode) {
                LanguageMode.URDU -> "ur-PK"
                LanguageMode.ENGLISH, LanguageMode.ROMAN_URDU, LanguageMode.AUTO -> "en-US"
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _listeningState.value = VoiceListeningState.IDLE
            _voiceError.value = e.localizedMessage ?: "Microphone recognizer failed."
        }
    }

    private fun scheduleWakeRestart(languageMode: LanguageMode) {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (wakeWordActive) {
                startRecognizerInternal(languageMode, isWakeMode = true)
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, 450L)
    }

    fun stopListening() {
        wakeWordActive = false
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        _partialTranscript.value = ""
        _listeningState.value = VoiceListeningState.IDLE
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        stopListening()
        stopSpeaking()
        tts?.shutdown()
        tts = null
    }
}
