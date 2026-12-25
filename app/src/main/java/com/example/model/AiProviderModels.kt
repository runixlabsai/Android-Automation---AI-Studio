package com.example.model

enum class AiProvider(
    val id: String,
    val displayName: String,
    val vendor: String,
    val endpointUrl: String,
    val defaultModel: String,
    val availableModels: List<String>,
    val requiresApiKey: Boolean,
    val supportsVision: Boolean,
    val supportsWebCitations: Boolean = false
) {
    GEMINI(
        id = "gemini",
        displayName = "Gemini",
        vendor = "Google (Firebase AI Logic)",
        endpointUrl = "firebase-ai-logic",
        defaultModel = "gemini-4-hydrogen",
        availableModels = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"),
        requiresApiKey = false,
        supportsVision = true
    ),
    GROK(
        id = "grok",
        displayName = "Grok",
        vendor = "xAI",
        endpointUrl = "https://api.x.ai/v1/chat/completions",
        defaultModel = "grok-3-mini",
        availableModels = listOf("grok-3-mini", "grok-3", "grok-2-vision-1212"),
        requiresApiKey = true,
        supportsVision = true
    ),
    CHATGPT(
        id = "chatgpt",
        displayName = "ChatGPT",
        vendor = "OpenAI",
        endpointUrl = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini",
        availableModels = listOf("gpt-4o-mini", "gpt-4o", "o4-mini"),
        requiresApiKey = true,
        supportsVision = true
    ),
    CLAUDE(
        id = "claude",
        displayName = "Claude",
        vendor = "Anthropic",
        endpointUrl = "https://api.anthropic.com/v1/messages",
        defaultModel = "claude-sonnet-4-20250514",
        availableModels = listOf("claude-sonnet-4-20250514", "claude-3-5-haiku-latest"),
        requiresApiKey = true,
        supportsVision = true
    ),
    PERPLEXITY(
        id = "perplexity",
        displayName = "Perplexity",
        vendor = "Perplexity AI",
        endpointUrl = "https://api.perplexity.ai/chat/completions",
        defaultModel = "sonar",
        availableModels = listOf("sonar", "sonar-pro", "sonar-reasoning"),
        requiresApiKey = true,
        supportsVision = false,
        supportsWebCitations = true
    ),
    DEEPSEEK(
        id = "deepseek",
        displayName = "DeepSeek",
        vendor = "DeepSeek",
        endpointUrl = "https://api.deepseek.com/chat/completions",
        defaultModel = "deepseek-chat",
        availableModels = listOf("deepseek-chat", "deepseek-reasoner"),
        requiresApiKey = true,
        supportsVision = false
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI
    }
}

data class ProviderChatResult(
    val text: String,
    val modelUsed: String,
    val citations: List<String> = emptyList()
)

data class CommandMacro(
    val id: String,
    val label: String,
    val command: String,
    val mode: String = "isolated"
)

data class ZlibInspectResult(
    val fileName: String,
    val originalBytes: Int,
    val decompressedBytes: Int,
    val textContent: String
)

data class ProviderUsageStats(
    val calls: Int = 0,
    val errors: Int = 0,
    val totalLatencyMs: Long = 0L,
    val estimatedTokens: Long = 0L
) {
    val avgLatencyMs: Long
        get() = if (calls <= 0) 0L else totalLatencyMs / calls
}

data class ArenaReply(
    val provider: AiProvider,
    val modelUsed: String,
    val text: String,
    val latencyMs: Long,
    val citations: List<String> = emptyList(),
    val error: String? = null
)

data class ChatThread(
    val id: String,
    val title: String,
    val agentId: String? = null,
    val createdAt: String = ""
)

data class PromptTemplate(
    val id: String,
    val label: String,
    val prompt: String
)
