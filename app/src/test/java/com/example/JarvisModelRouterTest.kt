package com.example

import com.example.domain.model.CommandMode
import com.example.domain.model.Department
import com.example.domain.model.EmployeeCatalog
import com.example.domain.model.ModelCapability
import com.example.domain.model.ModelCatalog
import com.example.domain.model.ModelRouter
import com.example.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisModelRouterTest {

    @Test
    fun `employee catalog contains all 22 specialized employees across 6 departments`() {
        assertEquals(22, EmployeeCatalog.allEmployees.size)
        assertEquals(6, Department.entries.size)
        Department.entries.forEach { dept ->
            assertTrue(EmployeeCatalog.allEmployees.any { it.department == dept })
        }
    }

    @Test
    fun `auto router selects expected Gemini models per task mode`() {
        val settings = UserSettings(autoRouting = true)

        val searchDecision = ModelRouter.route(CommandMode.SEARCH, settings)
        assertEquals(ModelCatalog.MODEL_GENERAL, searchDecision.modelId)
        assertTrue(searchDecision.useSearchGrounding)

        val thinkDecision = ModelRouter.route(CommandMode.THINK, settings)
        assertEquals(ModelCatalog.MODEL_THINKING, thinkDecision.modelId)
        assertTrue(thinkDecision.useHighThinking)

        val fastDecision = ModelRouter.route(CommandMode.FAST, settings)
        assertEquals(ModelCatalog.MODEL_FAST, fastDecision.modelId)

        val mediaDecision = ModelRouter.route(CommandMode.AUTO, settings, hasVisualMedia = true)
        assertEquals(ModelCatalog.MODEL_MULTIMODAL, mediaDecision.modelId)
    }

    @Test
    fun `manual override respects user preferred connected model`() {
        val settings = UserSettings(
            autoRouting = false,
            preferredModel = ModelCatalog.MODEL_FAST
        )
        val decision = ModelRouter.route(CommandMode.AUTO, settings)
        assertEquals(ModelCatalog.MODEL_FAST, decision.modelId)
    }

    @Test
    fun `external providers are honestly marked disconnected`() {
        val openai = ModelCatalog.findById("openai-gpt-unconfigured")
        val claude = ModelCatalog.findById("anthropic-claude-unconfigured")
        val video = ModelCatalog.findById("video-gen-external-unconfigured")
        assertFalse(openai!!.connected)
        assertFalse(claude!!.connected)
        assertFalse(video!!.connected)
        assertEquals(ModelCapability.EXTERNAL_VIDEO, video.capability)
    }
}
