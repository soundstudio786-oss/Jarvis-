package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.device.LoadedMedia
import com.example.domain.model.AiEmployee
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.example.domain.model.EmployeeCatalog
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemoryItem
import com.example.domain.model.ModelCapability
import com.example.domain.model.ModelCatalog
import com.example.domain.model.RoutingDecision
import com.example.domain.model.TaskPriority
import com.example.domain.model.WorkspaceDepartment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiEngine"

enum class ImageAspectOption(val label: String) {
    SQUARE_1_1("1:1"),
    PORTRAIT_2_3("2:3"),
    LANDSCAPE_3_2("3:2"),
    PORTRAIT_3_4("3:4"),
    LANDSCAPE_4_3("4:3"),
    PORTRAIT_9_16("9:16"),
    LANDSCAPE_16_9("16:9"),
    ULTRAWIDE_21_9("21:9")
}

enum class ImageResolutionOption(val label: String) {
    SIZE_1K("1K"),
    SIZE_2K("2K"),
    SIZE_4K("4K")
}

sealed interface ChatStreamEvent {
    data class Delta(
        val accumulatedText: String,
        val accumulatedThoughts: String,
        val sources: List<String>
    ) : ChatStreamEvent

    data class Completed(
        val finalText: String,
        val thoughtSummary: String?,
        val sources: List<String>,
        val tokensUsed: Long
    ) : ChatStreamEvent
}

data class PlannedSubTask(
    val title: String,
    val description: String,
    val employeeId: String,
    val priority: TaskPriority,
    val dependsOnPrevious: Boolean
)

data class CooPlan(
    val executiveSummary: String,
    val tasks: List<PlannedSubTask>,
    val tokensUsed: Long
)

data class EmployeeExecutionResult(
    val output: String,
    val sources: List<String>,
    val tokensUsed: Long
)

class GeminiAiEngine {

    private val ai by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    private fun buildJarvisSystemInstruction(
        languageMode: LanguageMode,
        activeDepartment: WorkspaceDepartment,
        memories: List<MemoryItem>
    ): Content {
        val languageDirective = when (languageMode) {
            LanguageMode.AUTO ->
                "Automatically detect whether Boss writes in English, Urdu (اردو script), or Roman Urdu, and respond naturally in that same language."
            LanguageMode.ENGLISH ->
                "Respond in crisp, natural, intelligent English."
            LanguageMode.URDU ->
                "Respond naturally in polite, intelligent Urdu (اردو script)."
            LanguageMode.ROMAN_URDU ->
                "Respond naturally in clear, modern Roman Urdu."
        }
        val orderedMemories = memories.sortedByDescending {
            it.department.equals(activeDepartment.name, ignoreCase = true) ||
                it.department.equals(activeDepartment.title, ignoreCase = true)
        }
        val memoryContext = if (orderedMemories.isEmpty()) {
            "No custom memory entries saved yet."
        } else {
            orderedMemories.take(12).joinToString("\n") {
                "- [${it.department} / ${it.category}] ${it.title}: ${it.content}"
            }
        }

        return content {
            text(
                """
                You are JARVIS, Boss's personal AI assistant and central manager of the AI Corporation.
                Personality & Voice:
                - Confident, calm, warm, intelligent, and concise.
                - Address the user naturally as "Boss" (do not repeat "Boss" in every sentence).
                - Never pretend a task is finished when it hasn't been executed or requires external APIs (such as OpenAI, Claude, Veo/Runway video rendering, or background server workers).
                - If asked to send a message, create a reminder/calendar item, or open an app, explain clearly if Boss needs to approve it in the Approvals queue.

                Department Workspace Context:
                ${activeDepartment.systemDirective}

                Language Directive:
                $languageDirective

                Boss's Structured Memory Context (prioritized for ${activeDepartment.title}):
                $memoryContext
                """.trimIndent()
            )
        }
    }

    private fun buildGenerativeModel(
        routing: RoutingDecision,
        systemInstruction: Content? = null
    ): GenerativeModel {
        val config = generationConfig {
            if (routing.useHighThinking) {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                    includeThoughts = true
                }
                // Do NOT set maxOutputTokens when ThinkingLevel.HIGH is configured.
            }
        }
        val tools = if (routing.useSearchGrounding) listOf(Tool.googleSearch()) else null
        return ai.generativeModel(
            modelName = routing.modelId,
            generationConfig = config,
            tools = tools,
            systemInstruction = systemInstruction
        )
    }

    fun streamChat(
        prompt: String,
        history: List<ChatMessage>,
        memories: List<MemoryItem>,
        languageMode: LanguageMode,
        activeDepartment: WorkspaceDepartment = WorkspaceDepartment.PERSONAL,
        routing: RoutingDecision,
        attachedMedia: LoadedMedia? = null
    ): Flow<ChatStreamEvent> = flow {
        val model = buildGenerativeModel(
            routing = routing,
            systemInstruction = buildJarvisSystemInstruction(languageMode, activeDepartment, memories)
        )

        val accumulatedText = StringBuilder()
        val accumulatedThoughts = StringBuilder()
        val collectedSources = linkedSetOf<String>()
        var totalTokens = 0L

        withTimeout(60_000L) {
            val stream = if (attachedMedia != null) {
                val inputContent = content {
                    if (attachedMedia.isVideo && attachedMedia.bytes != null) {
                        inlineData(attachedMedia.bytes, attachedMedia.mimeType)
                    } else if (attachedMedia.bitmap != null) {
                        image(attachedMedia.bitmap)
                    }
                    text(prompt.ifBlank { "Analyze this media thoroughly for Boss." })
                }
                model.generateContentStream(inputContent)
            } else {
                val recentHistory = history
                    .filter { it.role == ChatRole.USER.name || it.role == ChatRole.JARVIS.name }
                    .takeLast(12)
                    .map { msg ->
                        val roleName = if (msg.role == ChatRole.USER.name) "user" else "model"
                        content(roleName) { text(msg.text) }
                    }
                val chat = model.startChat(history = recentHistory)
                chat.sendMessageStream(prompt)
            }

            stream.collect { chunk ->
                chunk.thoughtSummary?.let { thought ->
                    accumulatedThoughts.append(thought)
                }
                chunk.text?.let { delta ->
                    accumulatedText.append(delta)
                }
                chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gc ->
                    val title = gc.web?.title?.takeIf { it.isNotBlank() }
                    val uri = gc.web?.uri?.takeIf { it.isNotBlank() }
                    if (uri != null) {
                        collectedSources.add(if (title != null) "$title — $uri" else uri)
                    }
                }
                chunk.usageMetadata?.totalTokenCount?.let { count ->
                    totalTokens = count.toLong()
                }
                emit(
                    ChatStreamEvent.Delta(
                        accumulatedText = accumulatedText.toString(),
                        accumulatedThoughts = accumulatedThoughts.toString(),
                        sources = collectedSources.toList()
                    )
                )
            }
        }

        val finalText = accumulatedText.toString().trim()
        if (finalText.isEmpty()) {
            throw IllegalStateException("Model ${routing.modelId} returned an empty response.")
        }

        emit(
            ChatStreamEvent.Completed(
                finalText = finalText,
                thoughtSummary = accumulatedThoughts.toString().trim().takeIf { it.isNotEmpty() },
                sources = collectedSources.toList(),
                tokensUsed = totalTokens
            )
        )
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateOrEditImage(
        prompt: String,
        modelId: String,
        aspectOption: ImageAspectOption,
        resolutionOption: ImageResolutionOption,
        referenceBitmap: Bitmap? = null
    ): Bitmap {
        val aspectRatio = when (aspectOption) {
            ImageAspectOption.SQUARE_1_1 -> AspectRatio.SQUARE_1x1
            ImageAspectOption.PORTRAIT_2_3 -> AspectRatio.PORTRAIT_2x3
            ImageAspectOption.LANDSCAPE_3_2 -> AspectRatio.LANDSCAPE_3x2
            ImageAspectOption.PORTRAIT_3_4 -> AspectRatio.PORTRAIT_3x4
            ImageAspectOption.LANDSCAPE_4_3 -> AspectRatio.LANDSCAPE_4x3
            ImageAspectOption.PORTRAIT_9_16 -> AspectRatio.PORTRAIT_9x16
            ImageAspectOption.LANDSCAPE_16_9 -> AspectRatio.LANDSCAPE_16x9
            ImageAspectOption.ULTRAWIDE_21_9 -> AspectRatio.LANDSCAPE_21x9
        }
        val imageSize = when (resolutionOption) {
            ImageResolutionOption.SIZE_1K -> ImageSize.SIZE_1K
            ImageResolutionOption.SIZE_2K -> ImageSize.SIZE_2K
            ImageResolutionOption.SIZE_4K -> ImageSize.SIZE_4K
        }

        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspectRatio)
                .setImageSize(imageSize)
                .build()
        }

        val model = ai.generativeModel(
            modelName = modelId,
            generationConfig = config
        )

        return withTimeout(60_000L) {
            val response = if (referenceBitmap != null) {
                model.generateContent(
                    content {
                        image(referenceBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }

            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: throw IllegalStateException("No image was returned by $modelId.")
        }
    }

    suspend fun planCooDelegation(
        objective: String,
        modelId: String = ModelCatalog.MODEL_THINKING
    ): CooPlan {
        val taskSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Short task title"),
                "description" to Schema.string("Specific instructions for the assigned employee"),
                "employeeId" to Schema.enumeration(
                    values = EmployeeCatalog.allEmployees.map { it.id },
                    description = "Assigned AI employee ID"
                ),
                "priority" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                "dependsOnPrevious" to Schema.boolean("True if this task depends on earlier tasks completing first")
            )
        )
        val planSchema = Schema.obj(
            properties = mapOf(
                "executiveSummary" to Schema.string("Brief COO execution plan summary for Boss"),
                "tasks" to Schema.array(
                    items = taskSchema,
                    description = "2 to 5 concrete subtasks delegated to specialized AI employees"
                )
            )
        )

        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = planSchema
            if (modelId == ModelCatalog.MODEL_THINKING) {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            }
        }

        val employeeRoster = EmployeeCatalog.allEmployees.joinToString("\n") {
            "- ${it.id}: ${it.name} (${it.department.title}) — ${it.roleSummary}"
        }

        val model = ai.generativeModel(
            modelName = modelId,
            generationConfig = config,
            systemInstruction = content {
                text(
                    """
                    You are the AI COO of JARVIS Corporation.
                    Break Boss's objective into 2 to 4 focused, high-impact subtasks assigned to the best employees from this roster:
                    $employeeRoster
                    Mark independent tasks with dependsOnPrevious=false so they run in parallel, and synthesis/QA tasks with dependsOnPrevious=true.
                    """.trimIndent()
                )
            }
        )

        val response = withTimeout(60_000L) {
            model.generateContent("Boss Objective: $objective")
        }
        val rawJson = response.text ?: throw IllegalStateException("COO planner returned empty JSON.")
        val json = JSONObject(rawJson)
        val summary = json.optString("executiveSummary", "COO delegated tasks to specialized departments.")
        val arr = json.getJSONArray("tasks")
        val tasks = (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            val priorityStr = obj.optString("priority", "MEDIUM")
            val priority = enumValues<TaskPriority>().firstOrNull { it.name == priorityStr } ?: TaskPriority.MEDIUM
            PlannedSubTask(
                title = obj.optString("title", "Subtask ${idx + 1}").take(180),
                description = obj.optString("description", objective).take(3500),
                employeeId = obj.optString("employeeId", "deep_research_analyst"),
                priority = priority,
                dependsOnPrevious = obj.optBoolean("dependsOnPrevious", false)
            )
        }
        val tokens = response.usageMetadata?.totalTokenCount?.toLong() ?: 0L
        return CooPlan(summary, tasks, tokens)
    }

    suspend fun executeEmployeeTask(
        employee: AiEmployee,
        taskTitle: String,
        taskDescription: String,
        priorContext: String,
        modelId: String
    ): EmployeeExecutionResult {
        val useSearch = employee.primaryCapability == ModelCapability.SEARCH_GROUNDING
        val useThinking = modelId == ModelCatalog.MODEL_THINKING
        val config = generationConfig {
            if (useThinking) {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            }
        }
        val model = ai.generativeModel(
            modelName = modelId,
            generationConfig = config,
            tools = if (useSearch) listOf(Tool.googleSearch()) else null,
            systemInstruction = content {
                text(
                    """
                    ${employee.systemPrompt}
                    Produce a structured, concrete, honest deliverable. Do not claim external actions (deployments, video renders, payments, or external API calls) happened if they require unavailable integrations; instead provide the exact plan/artifact and flag any external dependency clearly.
                    """.trimIndent()
                )
            }
        )

        val prompt = buildString {
            appendLine("Assigned Task: $taskTitle")
            appendLine("Details: $taskDescription")
            if (priorContext.isNotBlank()) {
                appendLine("\nContext from completed team tasks:\n$priorContext")
            }
        }

        val response = withTimeout(60_000L) {
            model.generateContent(prompt)
        }
        val text = response.text?.trim()
            ?: throw IllegalStateException("${employee.name} returned an empty deliverable.")
        val sources = response.candidates.firstOrNull()
            ?.groundingMetadata?.groundingChunks
            ?.mapNotNull { chunk ->
                val uri = chunk.web?.uri ?: return@mapNotNull null
                val title = chunk.web?.title?.takeIf { it.isNotBlank() }
                if (title != null) "$title — $uri" else uri
            }?.distinct().orEmpty()
        val tokens = response.usageMetadata?.totalTokenCount?.toLong() ?: 0L
        return EmployeeExecutionResult(text, sources, tokens)
    }

    suspend fun synthesizeFinalReport(
        objective: String,
        taskOutputs: List<Pair<String, String>>,
        modelId: String = ModelCatalog.MODEL_GENERAL
    ): Pair<String, Long> {
        val model = ai.generativeModel(
            modelName = modelId,
            systemInstruction = content {
                text(
                    "You are the AI COO of JARVIS Corporation. Synthesize all employee deliverables into one clear, executive final report for Boss. Explicitly note any incomplete items or external API requirements."
                )
            }
        )
        val combined = taskOutputs.joinToString("\n\n---\n\n") { (author, output) ->
            "### $author\n$output"
        }
        val response = withTimeout(60_000L) {
            model.generateContent("Boss Objective: $objective\n\nTeam Deliverables:\n$combined")
        }
        val text = response.text?.trim() ?: combined
        val tokens = response.usageMetadata?.totalTokenCount?.toLong() ?: 0L
        return text to tokens
    }

    suspend fun testModelConnection(modelId: String): Result<String> {
        return try {
            val start = System.currentTimeMillis()
            val model = ai.generativeModel(modelName = modelId)
            val response = withTimeout(30_000L) {
                model.generateContent("Reply with 'ONLINE' and one short sentence confirming readiness for Boss.")
            }
            val elapsed = System.currentTimeMillis() - start
            val text = response.text?.trim() ?: "ONLINE"
            Result.success("${elapsed}ms — $text")
        } catch (e: TimeoutCancellationException) {
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Model test failed for $modelId", e)
            Result.failure(e)
        }
    }
}
