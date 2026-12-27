package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VaultSubTab(val label: String) {
    NOTES("Notes"),
    EXTRACT("Extract"),
    AGENTS("Agents"),
    GRAPH("Graph"),
    MCP("MCP"),
    DEV("IDE"),
    IO("I/O"),
    AI_OPS("AI Ops")
}

enum class SecurityClearance(val wireValue: String, val label: String) {
    STANDARD("standard", "Standard"),
    ELEVATED("elevated", "Elevated"),
    RESTRICTED("restricted", "Restricted");

    companion object {
        fun fromWire(value: String?): SecurityClearance =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: STANDARD
    }
}

@Keep
@IgnoreExtraProperties
data class VaultNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val tags: List<String> = emptyList(),
    val departmentCode: String = "OPS",
    val securityClearance: String = "standard",
    val source: String = "manual",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentPersona(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val role: String = "",
    val systemPrompt: String = "",
    val departmentCode: String = "OPS",
    val securityClearance: String = "standard",
    val toolset: List<String> = emptyList(),
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GraphNode(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val entityType: String = "Concept",
    val description: String = "",
    val departmentCode: String = "OPS",
    val sourceRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GraphEdge(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fromNodeId: String = "",
    val toNodeId: String = "",
    val relationLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val content: String = "",
    val agentId: String = "default",
    val agentName: String = "OmniChat Copilot",
    val piiRedactedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ExtractionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceTitle: String = "",
    val summary: String = "",
    val actionItems: List<String> = emptyList(),
    val riskFlags: List<String> = emptyList(),
    val entityCount: Long = 0L,
    val edgeCount: Long = 0L,
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val piiRedactedCount: Long = 0L,
    val departmentCode: String = "OPS",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserAbacProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Operator",
    val departmentCode: String = "OPS",
    val securityClearance: String = "standard",
    val piiMaskEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ExtractedEntityDraft(
    val label: String,
    val entityType: String,
    val description: String
)

data class ExtractedRelationDraft(
    val fromLabel: String,
    val toLabel: String,
    val relation: String
)

data class BatchExtractionResult(
    val summary: String,
    val actionItems: List<String>,
    val riskFlags: List<String>,
    val entities: List<ExtractedEntityDraft>,
    val relations: List<ExtractedRelationDraft>
)

data class PaletteAction(
    val id: String,
    val title: String,
    val subtitle: String,
    val shortcut: String = "",
    val category: String,
    val onSelect: () -> Unit
)
