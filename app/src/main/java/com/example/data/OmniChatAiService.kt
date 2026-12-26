package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AgentPersona
import com.example.model.BatchExtractionResult
import com.example.model.ChatMessage
import com.example.model.ExtractedEntityDraft
import com.example.model.ExtractedRelationDraft
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "OmniChatAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("""\b(?:429|503|504)\b""")
private val NON_TRANSIENT_HTTP_REGEX = Regex("""\b(?:400|401|403)\b""")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val extractionSchema = Schema.obj(
    properties = mapOf(
        "summary" to Schema.string(description = "Concise 2-4 sentence summary of the source text."),
        "actionItems" to Schema.array(
            items = Schema.string(),
            description = "Up to 8 concrete follow-up action items."
        ),
        "riskFlags" to Schema.array(
            items = Schema.string(),
            description = "Up to 8 security, compliance, or operational risk flags."
        ),
        "entities" to Schema.array(
            items = Schema.obj(
                properties = mapOf(
                    "label" to Schema.string(description = "Short canonical entity name."),
                    "entityType" to Schema.string(description = "One of: Service, Policy, Component, File, Agent, Concept, Risk."),
                    "description" to Schema.string(description = "One-sentence description of the entity.")
                )
            ),
            description = "Up to 10 key entities found in the text."
        ),
        "relations" to Schema.array(
            items = Schema.obj(
                properties = mapOf(
                    "fromLabel" to Schema.string(description = "Source entity label matching an entity in entities."),
                    "toLabel" to Schema.string(description = "Target entity label matching an entity in entities."),
                    "relation" to Schema.string(description = "Short verb phrase like gated_by, depends_on, produces, monitors.")
                )
            ),
            description = "Up to 12 directed relationships between extracted entities."
        )
    )
)

/**
 * Firebase AI Logic service powering Unified Chat and Batch Extraction Pipeline.
 * Uses gemini-4-hydrogen (LOW) with automatic transient failover to gemini-3.5-flash-lite (MINIMAL).
 * Requires no client-side API key; relies on App Check attestation.
 */
class OmniChatAiService {

    private fun buildChatModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildExtractionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = extractionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildExtractionConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildExtractionConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(AI_TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatTurn(
        userMessage: String,
        historyMessages: List<ChatMessage>,
        activeAgent: AgentPersona?,
        ragContext: String,
        attachedImage: Bitmap? = null,
        preferredModel: String = PRIMARY_MODEL,
        extraSystemAppendix: String = "",
        onChunk: (String) -> Unit
    ): String {
        val basePersona = activeAgent?.let {
            "You are ${it.name} (${it.role}). Department: ${it.departmentCode}. Clearance: ${it.securityClearance}. " +
                "Toolset focus: ${it.toolset.joinToString(", ").ifBlank { "general" }}.\n${it.systemPrompt}"
        } ?: "You are OmniChat Copilot inside Android Automation - AI Studio, a stark high-contrast governance & orchestration command center. Give crisp, actionable answers."

        val systemInstruction = buildString {
            append(basePersona)
            if (ragContext.isNotBlank()) {
                append("\n\nRelevant Notes Vault & Knowledge Graph context (ground your answer in these when applicable):\n")
                append(ragContext)
            }
            if (extraSystemAppendix.isNotBlank()) {
                append("\n\n")
                append(extraSystemAppendix)
            }
        }

        val chatHistory = historyMessages.takeLast(12).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.content)
            }
        }

        val primaryName = preferredModel.takeIf {
            it in listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash")
        } ?: PRIMARY_MODEL
        val primaryLevel = if (primaryName == "gemini-3.5-flash-lite") ThinkingLevel.MINIMAL else ThinkingLevel.LOW

        val primary = buildChatModel(primaryName, primaryLevel, systemInstruction)
        val fallback = buildChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)

        val messageContent = if (attachedImage != null) {
            content {
                image(attachedImage)
                text(userMessage)
            }
        } else {
            content { text(userMessage) }
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(messageContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun runBatchExtraction(sourceTitle: String, sourceText: String): BatchExtractionResult {
        val prompt = buildString {
            appendLine("Analyze the following operational document/log titled \"$sourceTitle\".")
            appendLine("Extract a concise summary, concrete action items, security/operational risk flags, key entities, and directed relationships between those entities.")
            appendLine()
            appendLine("SOURCE:")
            append(sourceText.take(24_000))
        }

        val jsonText = runWithFallback(primaryExtractionModel, fallbackExtractionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
        require(jsonText.isNotBlank()) { "Model returned empty structured extraction output." }

        val json = JSONObject(jsonText)
        val summary = json.optString("summary", "").trim()
        require(summary.isNotEmpty()) { "Extraction response omitted summary." }

        val actionsJson = json.optJSONArray("actionItems")
        val actionItems = buildList {
            if (actionsJson != null) {
                for (i in 0 until minOf(actionsJson.length(), 20)) {
                    actionsJson.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it.take(120)) }
                }
            }
        }

        val risksJson = json.optJSONArray("riskFlags")
        val riskFlags = buildList {
            if (risksJson != null) {
                for (i in 0 until minOf(risksJson.length(), 20)) {
                    risksJson.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it.take(120)) }
                }
            }
        }

        val entitiesJson = json.optJSONArray("entities")
        val entities = buildList {
            if (entitiesJson != null) {
                for (i in 0 until minOf(entitiesJson.length(), 10)) {
                    val item = entitiesJson.optJSONObject(i) ?: continue
                    val label = item.optString("label").trim().take(100)
                    if (label.isEmpty()) continue
                    add(
                        ExtractedEntityDraft(
                            label = label,
                            entityType = item.optString("entityType", "Concept").trim().ifBlank { "Concept" }.take(40),
                            description = item.optString("description", "").trim().take(600)
                        )
                    )
                }
            }
        }

        val relationsJson = json.optJSONArray("relations")
        val relations = buildList {
            if (relationsJson != null) {
                for (i in 0 until minOf(relationsJson.length(), 12)) {
                    val item = relationsJson.optJSONObject(i) ?: continue
                    val fromLabel = item.optString("fromLabel").trim()
                    val toLabel = item.optString("toLabel").trim()
                    val rel = item.optString("relation").trim().ifBlank { "related_to" }.take(60)
                    if (fromLabel.isNotEmpty() && toLabel.isNotEmpty()) {
                        add(ExtractedRelationDraft(fromLabel, toLabel, rel))
                    }
                }
            }
        }

        return BatchExtractionResult(
            summary = summary.take(4000),
            actionItems = actionItems,
            riskFlags = riskFlags,
            entities = entities,
            relations = relations
        )
    }
}
