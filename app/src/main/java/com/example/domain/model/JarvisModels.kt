package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LanguageMode(val label: String) {
    AUTO("Auto (EN / UR / Roman UR)"),
    ENGLISH("English"),
    URDU("Urdu (اردو)"),
    ROMAN_URDU("Roman Urdu")
}

enum class ChatRole { USER, JARVIS, SYSTEM }

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    PROJECT("Active Project"),
    DECISION("Decision"),
    FACT("Fact")
}

enum class TaskStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    WAITING_APPROVAL("Waiting Approval"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

enum class TaskPriority(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low")
}

enum class ReportCategory(val label: String) {
    RESEARCH("Research"),
    BUSINESS("Business"),
    DEVELOPMENT("Development"),
    MEDIA("Media"),
    EXECUTIVE("Executive")
}

enum class ApprovalActionType(val label: String) {
    SEND_MESSAGE("Send Message"),
    CREATE_CALENDAR("Calendar Event"),
    SET_ALARM("Alarm / Reminder"),
    OPEN_APP("Open App")
}

enum class ApprovalStatus { PENDING, APPROVED, REJECTED, EXECUTED }

enum class Department(val title: String) {
    MANAGEMENT("Management"),
    RESEARCH("Research"),
    DEVELOPMENT("App & Software Dev"),
    VIDEO_MEDIA("Video & Media"),
    MARKETING("Marketing"),
    BUSINESS_FINANCE("Business & Finance")
}

enum class WorkspaceDepartment(
    val title: String,
    val shortCode: String,
    val contextSummary: String,
    val systemDirective: String,
    val corpDepartments: List<Department>,
    val reportCategories: List<ReportCategory>,
    val defaultEmployeeId: String
) {
    PERSONAL(
        title = "Personal",
        shortCode = "PER",
        contextSummary = "Daily routines, reminders, personal notes, and direct mobile help",
        systemDirective = "Active Department: PERSONAL. Prioritize clarity on Boss's daily schedule, personal tasks, reminders, communication drafts, and lifestyle efficiency.",
        corpDepartments = listOf(Department.MANAGEMENT),
        reportCategories = listOf(ReportCategory.EXECUTIVE),
        defaultEmployeeId = "coo_main_manager"
    ),
    FINANCE(
        title = "Finance",
        shortCode = "FIN",
        contextSummary = "Budgets, pricing models, cashflow, ROI, and revenue analysis",
        systemDirective = "Active Department: FINANCE. Focus on financial discipline, unit economics, budgeting, pricing strategies, risk analysis, and revenue impact. Flag assumptions clearly.",
        corpDepartments = listOf(Department.BUSINESS_FINANCE, Department.MANAGEMENT),
        reportCategories = listOf(ReportCategory.BUSINESS, ReportCategory.EXECUTIVE),
        defaultEmployeeId = "finance_analyst"
    ),
    DEVELOPMENT(
        title = "Development",
        shortCode = "DEV",
        contextSummary = "Android, Web, architecture, code reviews, debugging, and QA",
        systemDirective = "Active Department: DEVELOPMENT. Focus on clean software architecture, Kotlin/Compose, backend APIs, debugging, security, testing, and maintainable engineering trade-offs.",
        corpDepartments = listOf(Department.DEVELOPMENT),
        reportCategories = listOf(ReportCategory.DEVELOPMENT),
        defaultEmployeeId = "senior_software_engineer"
    ),
    RESEARCH(
        title = "Research",
        shortCode = "RES",
        contextSummary = "Deep web investigation, competitor analysis, and fact verification",
        systemDirective = "Active Department: RESEARCH. Verify claims rigorously, separate facts from assumptions, compare alternatives systematically, and cite reliable sources.",
        corpDepartments = listOf(Department.RESEARCH),
        reportCategories = listOf(ReportCategory.RESEARCH),
        defaultEmployeeId = "deep_research_analyst"
    ),
    MEDIA_MARKETING(
        title = "Media & Growth",
        shortCode = "MKT",
        contextSummary = "Video scripts, content campaigns, branding, SEO, and audience growth",
        systemDirective = "Active Department: MEDIA & GROWTH. Focus on compelling hooks, video scripting, SEO, conversion positioning, and honest notes when external video rendering is required.",
        corpDepartments = listOf(Department.VIDEO_MEDIA, Department.MARKETING),
        reportCategories = listOf(ReportCategory.MEDIA, ReportCategory.BUSINESS),
        defaultEmployeeId = "marketing_strategist"
    ),
    EXECUTIVE(
        title = "Executive HQ",
        shortCode = "HQ",
        contextSummary = "Cross-department strategy, AI COO delegation, and company oversight",
        systemDirective = "Active Department: EXECUTIVE HQ. Think like Chief of Staff & COO across Strategy, Finance, Research, Engineering, and Marketing to synthesize decisive recommendations.",
        corpDepartments = Department.entries,
        reportCategories = ReportCategory.entries,
        defaultEmployeeId = "coo_main_manager"
    );

    fun matchesCorpDepartment(deptString: String): Boolean {
        if (this == EXECUTIVE) return true
        if (deptString.equals(title, ignoreCase = true) || deptString.equals(name, ignoreCase = true)) {
            return true
        }
        return corpDepartments.any {
            it.title.equals(deptString, ignoreCase = true) || it.name.equals(deptString, ignoreCase = true)
        }
    }
}

enum class AiProvider(val displayName: String) {
    GOOGLE_GEMINI("Google Gemini (Firebase AI Logic)"),
    OPENAI("OpenAI"),
    ANTHROPIC("Anthropic Claude"),
    VIDEO_EXTERNAL("External Video Gen (Veo / Runway / Omni)")
}

enum class ModelCapability {
    GENERAL,
    FAST_LATENCY,
    DEEP_THINKING,
    SEARCH_GROUNDING,
    MULTIMODAL_VISION_VIDEO,
    IMAGE_GENERATION,
    LIVE_VOICE,
    EXTERNAL_TEXT,
    EXTERNAL_VIDEO
}

enum class EmployeeStatus(val label: String) {
    READY("Ready"),
    WORKING("Working"),
    REQUIRES_API("Needs External API")
}

enum class CommandMode(val label: String) {
    AUTO("Auto"),
    SEARCH("Web Search"),
    THINK("Deep Think"),
    FAST("Low Latency"),
    COO("AI COO Plan")
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Boss",
    val languageMode: String = LanguageMode.AUTO.name,
    val autoSpeak: Boolean = true,
    val autoRouting: Boolean = true,
    val preferredModel: String = "gemini-4-hydrogen",
    val emergencyStopped: Boolean = false,
    val monthlyTokenBudget: Long = 500_000L,
    val tokensUsed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = ChatRole.JARVIS.name,
    val text: String = "",
    val modelUsed: String = "gemini-4-hydrogen",
    val department: String = WorkspaceDepartment.PERSONAL.name,
    val thoughtSummary: String? = null,
    val sources: List<String> = emptyList(),
    val employeeName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.FACT.name,
    val title: String = "",
    val content: String = "",
    val department: String = WorkspaceDepartment.PERSONAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CorpTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val department: String = "",
    val modelUsed: String = "",
    val status: String = TaskStatus.PENDING.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val resultSummary: String? = null,
    val logs: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CorpReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = ReportCategory.EXECUTIVE.name,
    val authorEmployee: String = "",
    val modelUsed: String = "",
    val summary: String = "",
    val sources: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actionType: String = ApprovalActionType.SEND_MESSAGE.name,
    val recipient: String = "",
    val payloadText: String = "",
    val status: String = ApprovalStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AiModelSpec(
    val modelId: String,
    val displayName: String,
    val provider: AiProvider,
    val capability: ModelCapability,
    val description: String,
    val connected: Boolean,
    val supportsThinking: Boolean = false,
    val supportsSearch: Boolean = false,
    val supportsVision: Boolean = false,
    val supportsImageGen: Boolean = false,
    val supportsLiveAudio: Boolean = false,
    val unavailableReason: String? = null
)

data class AiEmployee(
    val id: String,
    val name: String,
    val department: Department,
    val roleSummary: String,
    val systemPrompt: String,
    val primaryCapability: ModelCapability,
    val defaultModelId: String,
    val requiresExternalTool: String? = null
)
