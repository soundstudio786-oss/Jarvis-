package com.example

import com.example.data.ai.LiveConnectionState
import com.example.data.device.VoiceListeningState
import com.example.ui.components.OrbVisualMode
import com.example.ui.screens.TimeGreetingSlot
import com.example.ui.screens.resolveGreetingSlot
import com.example.ui.screens.resolveOrbStatusSubtitle
import com.example.ui.screens.resolveOrbVisualMode
import com.example.ui.viewmodel.StreamUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class MainScreenLogicTest {

    @Test
    fun `resolveGreetingSlot maps hours cleanly across morning afternoon evening`() {
        assertEquals(TimeGreetingSlot.EVENING, resolveGreetingSlot(0))
        assertEquals(TimeGreetingSlot.EVENING, resolveGreetingSlot(4))
        assertEquals(TimeGreetingSlot.MORNING, resolveGreetingSlot(5))
        assertEquals(TimeGreetingSlot.MORNING, resolveGreetingSlot(11))
        assertEquals(TimeGreetingSlot.AFTERNOON, resolveGreetingSlot(12))
        assertEquals(TimeGreetingSlot.AFTERNOON, resolveGreetingSlot(16))
        assertEquals(TimeGreetingSlot.EVENING, resolveGreetingSlot(17))
        assertEquals(TimeGreetingSlot.EVENING, resolveGreetingSlot(23))
    }

    @Test
    fun `resolveOrbVisualMode enforces priority order`() {
        assertEquals(
            OrbVisualMode.EMERGENCY_STOPPED,
            resolveOrbVisualMode(
                emergencyStopped = true,
                liveState = LiveConnectionState.CONNECTED_CONVERSING,
                listeningState = VoiceListeningState.LISTENING_COMMAND,
                streamState = StreamUiState.Thinking,
                cooBusy = true,
                isSpeaking = true
            )
        )
        assertEquals(
            OrbVisualMode.LIVE_VOICE,
            resolveOrbVisualMode(
                emergencyStopped = false,
                liveState = LiveConnectionState.CONNECTED_CONVERSING,
                listeningState = VoiceListeningState.LISTENING_COMMAND,
                streamState = StreamUiState.Idle,
                cooBusy = false,
                isSpeaking = false
            )
        )
        assertEquals(
            OrbVisualMode.LISTENING,
            resolveOrbVisualMode(
                emergencyStopped = false,
                liveState = LiveConnectionState.DISCONNECTED,
                listeningState = VoiceListeningState.LISTENING_COMMAND,
                streamState = StreamUiState.Thinking,
                cooBusy = false,
                isSpeaking = false
            )
        )
        assertEquals(
            OrbVisualMode.THINKING_STREAMING,
            resolveOrbVisualMode(
                emergencyStopped = false,
                liveState = LiveConnectionState.DISCONNECTED,
                listeningState = VoiceListeningState.IDLE,
                streamState = StreamUiState.Thinking,
                cooBusy = false,
                isSpeaking = true
            )
        )
        assertEquals(
            OrbVisualMode.SPEAKING,
            resolveOrbVisualMode(
                emergencyStopped = false,
                liveState = LiveConnectionState.DISCONNECTED,
                listeningState = VoiceListeningState.IDLE,
                streamState = StreamUiState.Idle,
                cooBusy = false,
                isSpeaking = true
            )
        )
        assertEquals(
            OrbVisualMode.IDLE_ONLINE,
            resolveOrbVisualMode(
                emergencyStopped = false,
                liveState = LiveConnectionState.DISCONNECTED,
                listeningState = VoiceListeningState.IDLE,
                streamState = StreamUiState.Idle,
                cooBusy = false,
                isSpeaking = false
            )
        )
    }

    @Test
    fun `resolveOrbStatusSubtitle formats status and partial transcript properly`() {
        assertEquals(
            "\"Open market briefing\"",
            resolveOrbStatusSubtitle(
                orbMode = OrbVisualMode.LISTENING,
                partialTranscript = "Open market briefing",
                cooStatusBanner = null,
                preferredModel = "gemini-4-hydrogen"
            )
        )
        assertEquals(
            "Listening for Boss...",
            resolveOrbStatusSubtitle(
                orbMode = OrbVisualMode.LISTENING,
                partialTranscript = "   ",
                cooStatusBanner = null,
                preferredModel = "gemini-4-hydrogen"
            )
        )
        assertEquals(
            "AI COO planning subtasks...",
            resolveOrbStatusSubtitle(
                orbMode = OrbVisualMode.THINKING_STREAMING,
                partialTranscript = "",
                cooStatusBanner = "AI COO planning subtasks...",
                preferredModel = "gemini-4-hydrogen"
            )
        )
        assertEquals(
            "JARVIS ONLINE • gemini-4-hydrogen",
            resolveOrbStatusSubtitle(
                orbMode = OrbVisualMode.IDLE_ONLINE,
                partialTranscript = "",
                cooStatusBanner = null,
                preferredModel = "gemini-4-hydrogen"
            )
        )
    }
}
