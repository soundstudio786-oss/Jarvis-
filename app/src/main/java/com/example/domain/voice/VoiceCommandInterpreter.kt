package com.example.domain.voice

import com.example.domain.model.CommandMode
import com.example.domain.model.TaskPriority
import com.example.domain.model.WorkspaceDepartment
import com.example.ui.navigation.JarvisRoute

sealed interface VoiceCommandIntent {
    data class SwitchDepartment(
        val department: WorkspaceDepartment,
        val rawText: String
    ) : VoiceCommandIntent

    data class Navigate(
        val route: JarvisRoute,
        val goBack: Boolean = false,
        val departmentHint: WorkspaceDepartment? = null,
        val rawText: String
    ) : VoiceCommandIntent

    data class AddTask(
        val title: String,
        val priority: TaskPriority,
        val department: WorkspaceDepartment?,
        val runWithAi: Boolean,
        val rawText: String
    ) : VoiceCommandIntent

    data class CompleteTask(
        val query: String,
        val rawText: String
    ) : VoiceCommandIntent

    data class ListTasks(
        val department: WorkspaceDepartment?,
        val rawText: String
    ) : VoiceCommandIntent

    data class SaveMemory(
        val title: String,
        val content: String,
        val rawText: String
    ) : VoiceCommandIntent

    data class SwitchCommandMode(
        val mode: CommandMode,
        val rawText: String
    ) : VoiceCommandIntent

    data class ToggleLiveVoice(val rawText: String) : VoiceCommandIntent

    data class EmergencyStop(val rawText: String) : VoiceCommandIntent

    data class DelegateToCoo(
        val objective: String,
        val rawText: String
    ) : VoiceCommandIntent

    data class ConversationPrompt(
        val prompt: String,
        val inferredDepartment: WorkspaceDepartment?
    ) : VoiceCommandIntent
}

object VoiceCommandInterpreter {

    fun interpret(rawSpokenText: String): VoiceCommandIntent {
        val text = rawSpokenText.trim()
        if (text.isEmpty()) return VoiceCommandIntent.ConversationPrompt("", null)

        val lower = text.lowercase()

        // 1. Emergency stop
        if (lower == "stop all" || lower == "emergency stop" || lower.contains("engage emergency stop")) {
            return VoiceCommandIntent.EmergencyStop(text)
        }

        // 2. Live duplex voice toggle
        if (lower.startsWith("go live") || lower.contains("start live voice") || lower.contains("live audio")) {
            return VoiceCommandIntent.ToggleLiveVoice(text)
        }

        // 3. Explicit back navigation
        if (lower == "go back" || lower == "back" || lower == "wapas jao" || lower == "piche jao") {
            return VoiceCommandIntent.Navigate(route = JarvisRoute.COMMAND, goBack = true, rawText = text)
        }

        // 4. Add task command (English + Roman Urdu)
        val addTaskRegex = Regex(
            pattern = "^(?:please\\s+)?(?:jarvis\\s+)?(?:add|create|new|make|log)\\s+(?:a\\s+|an\\s+)?(?:(high|urgent|medium|low)\\s+(?:priority\\s+)?)?(?:(personal|finance|financial|development|dev|research|marketing|media|executive)\\s+)?task(?:\\s+(?:to|for|about|named|called))?\\s+(.+)$",
            option = RegexOption.IGNORE_CASE
        )
        val romanAddTaskRegex = Regex(
            pattern = "^(?:mere\\s+liye\\s+)?(?:ek\\s+)?task\\s+(?:add|create|banao|likho)(?:\\s+karo)?\\s+(.+)$",
            option = RegexOption.IGNORE_CASE
        )
        val addMatch = addTaskRegex.find(text) ?: romanAddTaskRegex.find(text)
        if (addMatch != null) {
            val priorityWord = if (addMatch.groupValues.size > 3) addMatch.groupValues[1].lowercase() else ""
            val deptWord = if (addMatch.groupValues.size > 3) addMatch.groupValues[2].lowercase() else ""
            val bodyRaw = addMatch.groupValues.last().trim()
            val priority = parsePriority(priorityWord, lower)
            val runWithAi = lower.contains("with ai") || lower.contains("delegate") || lower.contains("ai se")
            val explicitDept = parseDepartmentToken(deptWord) ?: detectInlineDepartmentSuffix(bodyRaw)
            val cleanTitle = cleanTaskTitle(bodyRaw)
            if (cleanTitle.isNotBlank()) {
                return VoiceCommandIntent.AddTask(
                    title = cleanTitle,
                    priority = priority,
                    department = explicitDept,
                    runWithAi = runWithAi,
                    rawText = text
                )
            }
        }

        // 5. Complete task command
        val completeTaskRegex = Regex(
            pattern = "^(?:please\\s+)?(?:complete|finish|close|mark\\s+(?:as\\s+)?done)\\s+(?:task\\s+)?(.+?)(?:\\s+(?:done|complete|completed))?$",
            option = RegexOption.IGNORE_CASE
        )
        val markDoneRegex = Regex(
            pattern = "^mark\\s+(?:task\\s+)?(.+?)\\s+(?:as\\s+)?(?:done|completed?)$",
            option = RegexOption.IGNORE_CASE
        )
        val completeMatch = markDoneRegex.find(text) ?: completeTaskRegex.find(text)
        if (completeMatch != null) {
            val target = completeMatch.groupValues[1].trim()
            if (target.isNotBlank()) {
                return VoiceCommandIntent.CompleteTask(query = target, rawText = text)
            }
        }

        // 6. List / read tasks
        if ((lower.contains("list") || lower.contains("show") || lower.contains("read") || lower.contains("what are")) &&
            (lower.contains("tasks") || lower.contains("to do") || lower.contains("todo"))
        ) {
            return VoiceCommandIntent.ListTasks(
                department = detectMentionedDepartment(lower),
                rawText = text
            )
        }

        // 7. Memory capture
        val rememberRegex = Regex(
            pattern = "^(?:jarvis\\s+)?(?:remember(?:\\s+that)?|yaad\\s+rakh(?:na|o)(?:\\s+ke)?)\\s+(.+)$",
            option = RegexOption.IGNORE_CASE
        )
        rememberRegex.find(text)?.let { match ->
            val fact = match.groupValues[1].trim()
            if (fact.isNotBlank()) {
                val words = fact.split(Regex("\\s+")).take(5).joinToString(" ")
                return VoiceCommandIntent.SaveMemory(
                    title = words.take(60),
                    content = fact,
                    rawText = text
                )
            }
        }

        // 8. Delegate directly to AI COO
        val cooRegex = Regex(
            pattern = "^(?:delegate\\s+to\\s+coo|ask\\s+coo\\s+to|coo\\s+plan)\\s+(.+)$",
            option = RegexOption.IGNORE_CASE
        )
        cooRegex.find(text)?.let { match ->
            val obj = match.groupValues[1].trim()
            if (obj.isNotBlank()) {
                return VoiceCommandIntent.DelegateToCoo(objective = obj, rawText = text)
            }
        }

        // 9. Switch AI command mode
        when {
            lower.contains("search mode") || lower.contains("web search mode") ->
                return VoiceCommandIntent.SwitchCommandMode(CommandMode.SEARCH, text)
            lower.contains("deep think mode") || lower.contains("thinking mode") ->
                return VoiceCommandIntent.SwitchCommandMode(CommandMode.THINK, text)
            lower.contains("fast mode") || lower.contains("low latency mode") ->
                return VoiceCommandIntent.SwitchCommandMode(CommandMode.FAST, text)
            lower == "auto mode" || lower.contains("switch to auto mode") ->
                return VoiceCommandIntent.SwitchCommandMode(CommandMode.AUTO, text)
        }

        // 10. Switch Department (e.g., "switch to finance", "open development department", "finance par jao")
        val isSwitchVerb = lower.contains("switch to") ||
            lower.contains("change to") ||
            lower.contains("department") ||
            lower.contains("workspace") ||
            lower.contains("mode lagao") ||
            lower.contains("par jao") ||
            lower.contains("kholo") ||
            lower.startsWith("open ") ||
            lower.startsWith("go to ")

        val mentionedRoute = detectRoute(lower)
        val mentionedDept = detectMentionedDepartment(lower)

        if (isSwitchVerb && mentionedDept != null && mentionedRoute == null) {
            return VoiceCommandIntent.SwitchDepartment(department = mentionedDept, rawText = text)
        }

        // 11. Screen navigation (e.g., "open task manager", "open studio", "open models")
        if (isSwitchVerb && mentionedRoute != null) {
            return VoiceCommandIntent.Navigate(
                route = mentionedRoute,
                goBack = false,
                departmentHint = mentionedDept,
                rawText = text
            )
        }

        // 12. Conversational / AI query fallback with optional department context hint
        return VoiceCommandIntent.ConversationPrompt(
            prompt = text,
            inferredDepartment = mentionedDept
        )
    }

    private fun parsePriority(token: String, fullLower: String): TaskPriority = when {
        token == "high" || token == "urgent" || fullLower.contains("high priority") || fullLower.contains("urgent") ->
            TaskPriority.HIGH
        token == "low" || fullLower.contains("low priority") ->
            TaskPriority.LOW
        else -> TaskPriority.MEDIUM
    }

    private fun parseDepartmentToken(token: String): WorkspaceDepartment? = when (token.lowercase()) {
        "personal" -> WorkspaceDepartment.PERSONAL
        "finance", "financial" -> WorkspaceDepartment.FINANCE
        "development", "dev" -> WorkspaceDepartment.DEVELOPMENT
        "research" -> WorkspaceDepartment.RESEARCH
        "marketing", "media" -> WorkspaceDepartment.MEDIA_MARKETING
        "executive", "hq" -> WorkspaceDepartment.EXECUTIVE
        else -> null
    }

    private fun detectMentionedDepartment(lower: String): WorkspaceDepartment? = when {
        lower.contains("finance") || lower.contains("financial") || lower.contains("budget") -> WorkspaceDepartment.FINANCE
        lower.contains("development") || lower.contains("coding") || lower.contains("software") ||
            Regex("\\bdev\\b").containsMatchIn(lower) -> WorkspaceDepartment.DEVELOPMENT
        lower.contains("personal") -> WorkspaceDepartment.PERSONAL
        lower.contains("research") -> WorkspaceDepartment.RESEARCH
        lower.contains("marketing") || lower.contains("media") || lower.contains("growth") -> WorkspaceDepartment.MEDIA_MARKETING
        lower.contains("executive") || lower.contains("headquarters") || Regex("\\bhq\\b").containsMatchIn(lower) ->
            WorkspaceDepartment.EXECUTIVE
        else -> null
    }

    private fun detectInlineDepartmentSuffix(body: String): WorkspaceDepartment? {
        val match = Regex("(?:in|under|for)\\s+(personal|finance|financial|development|dev|research|marketing|media|executive)\\b", RegexOption.IGNORE_CASE)
            .find(body)
        return match?.groupValues?.getOrNull(1)?.let(::parseDepartmentToken)
    }

    private fun cleanTaskTitle(raw: String): String {
        return raw
            .replace(Regex("\\s+(?:in|under)\\s+(?:personal|finance|financial|development|dev|research|marketing|media|executive)(?:\\s+department)?\\s*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:with\\s+ai|ai\\s+se)\\s*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+(?:high|medium|low)\\s+priority\\s*$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun detectRoute(lower: String): JarvisRoute? = when {
        lower.contains("task manager") || lower.contains("tasks") -> JarvisRoute.TASKS
        lower.contains("corp") || lower.contains("employees") || lower.contains("approvals") -> JarvisRoute.CORP
        lower.contains("studio") || lower.contains("image generator") -> JarvisRoute.STUDIO
        lower.contains("models") || lower.contains("reports") -> JarvisRoute.MODELS
        lower.contains("system") || lower.contains("settings") || lower.contains("memory") -> JarvisRoute.SYSTEM
        lower.contains("command center") || lower.contains("home") -> JarvisRoute.COMMAND
        else -> null
    }
}
