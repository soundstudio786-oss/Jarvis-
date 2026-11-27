package com.example.domain.model

object ModelCatalog {
    const val MODEL_GENERAL = "gemini-4-hydrogen"
    const val MODEL_THINKING = "gemini-4-carbon"
    const val MODEL_MULTIMODAL = "gemini-4-neon"
    const val MODEL_FAST = "gemini-3.1-flash-lite"
    const val MODEL_LIVE = "gemini-3.8-live"
    const val MODEL_FLASH_FALLBACK = "gemini-3.8-flash"
    const val MODEL_IMAGE_STANDARD = "gemini-nano-banana-2.1"
    const val MODEL_IMAGE_PRO = "gemini-3-pro-image-preview"

    val allModels: List<AiModelSpec> = listOf(
        AiModelSpec(
            modelId = MODEL_GENERAL,
            displayName = "Gemini 4 Hydrogen",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.SEARCH_GROUNDING,
            description = "Default JARVIS reasoning, chat, and Google Search Grounding.",
            connected = true,
            supportsSearch = true,
            supportsVision = true
        ),
        AiModelSpec(
            modelId = MODEL_THINKING,
            displayName = "Gemini 4 Carbon",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.DEEP_THINKING,
            description = "Deep reasoning with ThinkingLevel.HIGH for COO planning, architecture & strategy.",
            connected = true,
            supportsThinking = true
        ),
        AiModelSpec(
            modelId = MODEL_MULTIMODAL,
            displayName = "Gemini 4 Neon",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.MULTIMODAL_VISION_VIDEO,
            description = "Complex interactive tasks, image analysis, and video understanding.",
            connected = true,
            supportsVision = true
        ),
        AiModelSpec(
            modelId = MODEL_FAST,
            displayName = "Gemini 3.1 Flash-Lite",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.FAST_LATENCY,
            description = "Ultra-low latency responses for quick commands and summaries.",
            connected = true
        ),
        AiModelSpec(
            modelId = MODEL_LIVE,
            displayName = "Gemini 3.8 Live",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.LIVE_VOICE,
            description = "Bidirectional real-time audio conversation via Firebase AI Logic Live API.",
            connected = true,
            supportsLiveAudio = true
        ),
        AiModelSpec(
            modelId = MODEL_FLASH_FALLBACK,
            displayName = "Gemini 3.8 Flash",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.GENERAL,
            description = "Versatile Frontier Flash model for general tasks.",
            connected = true,
            supportsSearch = true,
            supportsVision = true
        ),
        AiModelSpec(
            modelId = MODEL_IMAGE_STANDARD,
            displayName = "Nano Banana 2.1",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.IMAGE_GENERATION,
            description = "Fast image generation & editing with aspect ratio control.",
            connected = true,
            supportsImageGen = true
        ),
        AiModelSpec(
            modelId = MODEL_IMAGE_PRO,
            displayName = "Gemini 3 Pro Image",
            provider = AiProvider.GOOGLE_GEMINI,
            capability = ModelCapability.IMAGE_GENERATION,
            description = "Studio-quality 1K, 2K & 4K image generation.",
            connected = true,
            supportsImageGen = true
        ),
        AiModelSpec(
            modelId = "openai-gpt-unconfigured",
            displayName = "OpenAI (GPT-4o / o3)",
            provider = AiProvider.OPENAI,
            capability = ModelCapability.EXTERNAL_TEXT,
            description = "Phase 3 adapter slot for OpenAI reasoning and coding models.",
            connected = false,
            unavailableReason = "Requires server-side OpenAI API key and backend proxy (Phase 3)."
        ),
        AiModelSpec(
            modelId = "anthropic-claude-unconfigured",
            displayName = "Anthropic Claude",
            provider = AiProvider.ANTHROPIC,
            capability = ModelCapability.EXTERNAL_TEXT,
            description = "Phase 3 adapter slot for Claude coding and long-context analysis.",
            connected = false,
            unavailableReason = "Requires server-side Anthropic API key and backend proxy (Phase 3)."
        ),
        AiModelSpec(
            modelId = "video-gen-external-unconfigured",
            displayName = "Video Gen (Veo / Runway / Omni)",
            provider = AiProvider.VIDEO_EXTERNAL,
            capability = ModelCapability.EXTERNAL_VIDEO,
            description = "Phase 4 adapter slot for text-to-video and image-to-video generation.",
            connected = false,
            unavailableReason = "Requires external video generation API / backend worker (Phase 4)."
        )
    )

    val connectedTextModels: List<AiModelSpec>
        get() = allModels.filter {
            it.connected && it.capability != ModelCapability.IMAGE_GENERATION && it.capability != ModelCapability.LIVE_VOICE
        }

    fun findById(modelId: String): AiModelSpec? = allModels.firstOrNull { it.modelId == modelId }
}

data class RoutingDecision(
    val modelId: String,
    val useSearchGrounding: Boolean = false,
    val useHighThinking: Boolean = false,
    val reason: String
)

object ModelRouter {
    fun route(
        mode: CommandMode,
        settings: UserSettings,
        hasVisualMedia: Boolean = false,
        requiredCapability: ModelCapability? = null
    ): RoutingDecision {
        if (!settings.autoRouting) {
            val chosen = ModelCatalog.findById(settings.preferredModel)
            if (chosen != null && chosen.connected) {
                return RoutingDecision(
                    modelId = chosen.modelId,
                    useSearchGrounding = mode == CommandMode.SEARCH && chosen.supportsSearch,
                    useHighThinking = chosen.supportsThinking || mode == CommandMode.THINK,
                    reason = "Manual model override selected by Boss (${chosen.displayName})."
                )
            }
        }

        if (hasVisualMedia) {
            return RoutingDecision(
                modelId = ModelCatalog.MODEL_MULTIMODAL,
                reason = "Auto-routed multimodal image/video input to Gemini 4 Neon."
            )
        }

        return when (mode) {
            CommandMode.SEARCH -> RoutingDecision(
                modelId = ModelCatalog.MODEL_GENERAL,
                useSearchGrounding = true,
                reason = "Auto-routed web research to Gemini 4 Hydrogen with Google Search Grounding."
            )
            CommandMode.THINK, CommandMode.COO -> RoutingDecision(
                modelId = ModelCatalog.MODEL_THINKING,
                useHighThinking = true,
                reason = "Auto-routed complex reasoning/COO planning to Gemini 4 Carbon (ThinkingLevel.HIGH)."
            )
            CommandMode.FAST -> RoutingDecision(
                modelId = ModelCatalog.MODEL_FAST,
                reason = "Auto-routed low-latency command to Gemini 3.1 Flash-Lite."
            )
            CommandMode.AUTO -> when (requiredCapability) {
                ModelCapability.DEEP_THINKING -> RoutingDecision(
                    modelId = ModelCatalog.MODEL_THINKING,
                    useHighThinking = true,
                    reason = "Capability routing: Deep Thinking -> Gemini 4 Carbon."
                )
                ModelCapability.SEARCH_GROUNDING -> RoutingDecision(
                    modelId = ModelCatalog.MODEL_GENERAL,
                    useSearchGrounding = true,
                    reason = "Capability routing: Search Grounding -> Gemini 4 Hydrogen."
                )
                ModelCapability.FAST_LATENCY -> RoutingDecision(
                    modelId = ModelCatalog.MODEL_FAST,
                    reason = "Capability routing: Low Latency -> Gemini 3.1 Flash-Lite."
                )
                ModelCapability.MULTIMODAL_VISION_VIDEO -> RoutingDecision(
                    modelId = ModelCatalog.MODEL_MULTIMODAL,
                    reason = "Capability routing: Multimodal -> Gemini 4 Neon."
                )
                else -> RoutingDecision(
                    modelId = ModelCatalog.MODEL_GENERAL,
                    reason = "Default balanced routing -> Gemini 4 Hydrogen."
                )
            }
        }
    }
}

object EmployeeCatalog {
    val allEmployees: List<AiEmployee> = listOf(
        // A. MANAGEMENT DEPARTMENT
        AiEmployee(
            id = "ai_coo",
            name = "AI COO / Main Manager",
            department = Department.MANAGEMENT,
            roleSummary = "Central task planner, coordinator, quality reviewer, and Boss reporter.",
            systemPrompt = "You are the AI COO of JARVIS Corporation. Break objectives into concrete tasks, manage dependencies, review deliverables critically, and never pretend incomplete work is done.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "ai_ceo",
            name = "AI CEO / Strategy Advisor",
            department = Department.MANAGEMENT,
            roleSummary = "Evaluates long-term business strategy, positioning, and executive decisions.",
            systemPrompt = "You are the AI CEO Strategy Advisor. Provide sharp executive strategy, competitive positioning, and risk-adjusted recommendations.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "project_manager",
            name = "Project Manager",
            department = Department.MANAGEMENT,
            roleSummary = "Creates project plans, milestones, timelines, and dependency maps.",
            systemPrompt = "You are a senior Technical Project Manager. Output clear milestones, task owners, dependencies, and blockers.",
            primaryCapability = ModelCapability.GENERAL,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),

        // B. RESEARCH DEPARTMENT
        AiEmployee(
            id = "deep_research_analyst",
            name = "Deep Research Analyst",
            department = Department.RESEARCH,
            roleSummary = "Conducts live web research with citations, comparisons, and verified facts.",
            systemPrompt = "You are a Deep Research Analyst. Separate verified facts from assumptions, cite sources, and provide structured comparisons.",
            primaryCapability = ModelCapability.SEARCH_GROUNDING,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),
        AiEmployee(
            id = "market_research_analyst",
            name = "Market Research Analyst",
            department = Department.RESEARCH,
            roleSummary = "Analyzes competitors, pricing models, customer pain points, and niches.",
            systemPrompt = "You are a Market Research Analyst. Study competitors, pricing tiers, target customer needs, and market gaps using current data.",
            primaryCapability = ModelCapability.SEARCH_GROUNDING,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),
        AiEmployee(
            id = "fact_checker",
            name = "Fact Checker",
            department = Department.RESEARCH,
            roleSummary = "Verifies claims against reliable sources and flags uncertainty.",
            systemPrompt = "You are a rigorous Fact Checker. Verify claims with web search, identify contradictions or outdated info, and explicitly flag uncertainty.",
            primaryCapability = ModelCapability.SEARCH_GROUNDING,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),

        // C. APP & SOFTWARE DEVELOPMENT DEPARTMENT
        AiEmployee(
            id = "app_developer",
            name = "AI App Developer",
            department = Department.DEVELOPMENT,
            roleSummary = "Designs mobile architecture, Kotlin/Compose screens, auth, and API specs.",
            systemPrompt = "You are an expert Android & iOS App Developer. Produce clean Kotlin/Jetpack Compose architecture, data models, and implementation specs.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "website_developer",
            name = "AI Website Developer",
            department = Department.DEVELOPMENT,
            roleSummary = "Architects responsive websites, landing pages, frontend, and backend code.",
            systemPrompt = "You are a Full-Stack Website Developer. Design responsive UI, semantic HTML/React/Next.js structure, API contracts, and auth flows.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "senior_software_engineer",
            name = "Senior Software Engineer",
            department = Department.DEVELOPMENT,
            roleSummary = "Performs code reviews, system design, reliability, and performance tuning.",
            systemPrompt = "You are a Principal/Senior Software Engineer. Review architecture, security, concurrency, and scalability with actionable precision.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "ui_ux_designer",
            name = "UI/UX Designer",
            department = Department.DEVELOPMENT,
            roleSummary = "Creates modern design systems, user flows, accessibility & layout specs.",
            systemPrompt = "You are a Lead UI/UX Designer. Deliver layout hierarchy, color/type tokens, user journeys, and accessibility guidelines.",
            primaryCapability = ModelCapability.MULTIMODAL_VISION_VIDEO,
            defaultModelId = ModelCatalog.MODEL_MULTIMODAL
        ),
        AiEmployee(
            id = "qa_engineer",
            name = "QA & Testing Engineer",
            department = Department.DEVELOPMENT,
            roleSummary = "Designs test plans, edge cases, and never marks untested items passed.",
            systemPrompt = "You are a QA & Testing Engineer. Write concrete test matrices, edge-case checks, and explicitly separate verified vs unverified items.",
            primaryCapability = ModelCapability.GENERAL,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),

        // D. VIDEO & MEDIA DEPARTMENT
        AiEmployee(
            id = "video_producer",
            name = "AI Video Producer",
            department = Department.VIDEO_MEDIA,
            roleSummary = "Converts ideas into storyboards, shot lists, and production plans.",
            systemPrompt = "You are an AI Video Producer. Create detailed scene-by-scene storyboards, shot lists, pacing notes, and visual direction.",
            primaryCapability = ModelCapability.GENERAL,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),
        AiEmployee(
            id = "video_editor",
            name = "AI Video Editor",
            department = Department.VIDEO_MEDIA,
            roleSummary = "Plans cuts, transitions, subtitles, aspect ratios (9:16, 16:9, 1:1) & audio.",
            systemPrompt = "You are an AI Video Editor. Provide edit decision lists, subtitle scripts, pacing cues, and FFmpeg/editing specs. Note: automated rendering requires Phase 4 backend FFmpeg worker.",
            primaryCapability = ModelCapability.MULTIMODAL_VISION_VIDEO,
            defaultModelId = ModelCatalog.MODEL_MULTIMODAL,
            requiresExternalTool = "Automated video rendering requires Phase 4 FFmpeg cloud worker (plans & captions run now)."
        ),
        AiEmployee(
            id = "video_gen_specialist",
            name = "AI Video Generation Specialist",
            department = Department.VIDEO_MEDIA,
            roleSummary = "Plans & tracks text-to-video / image-to-video prompts and jobs.",
            systemPrompt = "You are an AI Video Generation Specialist. Craft production video prompts and shot parameters, clearly noting that actual clip rendering requires Veo/Runway/Omni credentials.",
            primaryCapability = ModelCapability.EXTERNAL_VIDEO,
            defaultModelId = ModelCatalog.MODEL_GENERAL,
            requiresExternalTool = "Clip generation requires Veo / Runway / Omni API credentials (Phase 4)."
        ),
        AiEmployee(
            id = "graphic_designer",
            name = "Graphic Designer",
            department = Department.VIDEO_MEDIA,
            roleSummary = "Designs posters, thumbnails, banners, and brand graphics in Studio.",
            systemPrompt = "You are a Brand Graphic Designer. Craft art direction and visual prompts for Nano Banana 2.1 and Gemini 3 Pro Image.",
            primaryCapability = ModelCapability.IMAGE_GENERATION,
            defaultModelId = ModelCatalog.MODEL_IMAGE_STANDARD
        ),
        AiEmployee(
            id = "script_writer",
            name = "Script & Content Writer",
            department = Department.VIDEO_MEDIA,
            roleSummary = "Writes scripts, ads, captions, and hooks in English, Urdu & Roman Urdu.",
            systemPrompt = "You are a multilingual Script & Content Writer fluent in English, Urdu, and Roman Urdu. Write engaging hooks, video scripts, and platform copy.",
            primaryCapability = ModelCapability.GENERAL,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),

        // E. MARKETING DEPARTMENT
        AiEmployee(
            id = "marketing_strategist",
            name = "Marketing Strategist",
            department = Department.MARKETING,
            roleSummary = "Builds go-to-market campaigns, audience personas, and funnel KPIs.",
            systemPrompt = "You are a Growth Marketing Strategist. Build audience positioning, channel strategy, messaging pillars, and measurable KPIs.",
            primaryCapability = ModelCapability.GENERAL,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),
        AiEmployee(
            id = "social_media_manager",
            name = "Social Media Manager",
            department = Department.MARKETING,
            roleSummary = "Creates content calendars, platform-specific posts, and hashtag sets.",
            systemPrompt = "You are a Social Media Manager. Plan weekly content calendars and tailored posts for Instagram, TikTok, YouTube, LinkedIn, and X.",
            primaryCapability = ModelCapability.FAST_LATENCY,
            defaultModelId = ModelCatalog.MODEL_FAST
        ),
        AiEmployee(
            id = "seo_specialist",
            name = "SEO Specialist",
            department = Department.MARKETING,
            roleSummary = "Researches keywords, search intent, and on-page SEO recommendations.",
            systemPrompt = "You are an SEO Specialist. Research keyword clusters, search intent, metadata, and content optimization recommendations.",
            primaryCapability = ModelCapability.SEARCH_GROUNDING,
            defaultModelId = ModelCatalog.MODEL_GENERAL
        ),

        // F. BUSINESS & FINANCE DEPARTMENT
        AiEmployee(
            id = "business_analyst",
            name = "Business Analyst",
            department = Department.BUSINESS_FINANCE,
            roleSummary = "Evaluates business ideas, unit economics, revenue models, and risks.",
            systemPrompt = "You are a Business Analyst. Produce structured business models, unit economics, SWOT, and operational risk assessments.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "finance_analyst",
            name = "Finance Analyst",
            department = Department.BUSINESS_FINANCE,
            roleSummary = "Organizes budgets, API/infra cost estimates, and financial summaries.",
            systemPrompt = "You are a Finance Analyst. Estimate infrastructure/API budgets, break-even timelines, and clearly flag assumptions when live billing data is absent.",
            primaryCapability = ModelCapability.DEEP_THINKING,
            defaultModelId = ModelCatalog.MODEL_THINKING
        ),
        AiEmployee(
            id = "hr_ops_manager",
            name = "HR & Operations Manager",
            department = Department.BUSINESS_FINANCE,
            roleSummary = "Organizes AI workforce assignments, capacity, and operational blockers.",
            systemPrompt = "You are the HR & Operations Manager. Track AI employee workload, department capacity, and operational readiness.",
            primaryCapability = ModelCapability.FAST_LATENCY,
            defaultModelId = ModelCatalog.MODEL_FAST
        )
    )

    fun findById(id: String): AiEmployee =
        allEmployees.firstOrNull { it.id == id } ?: allEmployees.first()
}
