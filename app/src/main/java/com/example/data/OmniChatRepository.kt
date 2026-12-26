package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AgentPersona
import com.example.model.BatchExtractionResult
import com.example.model.ChatMessage
import com.example.model.ExtractionRecord
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.SecurityClearance
import com.example.model.UserAbacProfile
import com.example.model.VaultNote
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Cloud-backed Firestore repository strictly scoped to the signed-in user (/users/{uid}/...).
 * Always resolves the named database via R.string.firestore_database_id.
 */
class OmniChatRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to access OmniChat Hub.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeUserCollection(
        subcollection: String,
        clazz: Class<T>,
        sort: (List<T>) -> List<T> = { it }
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/$subcollection"
        emitAll(
            userDoc(uid).collection(subcollection)
                .snapshots()
                .map { snapshot ->
                    sort(
                        snapshot.toObjects(
                            clazz,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeNotes(): Flow<List<VaultNote>> =
        observeUserCollection("notes", VaultNote::class.java) { list ->
            list.sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }

    fun observeAgents(): Flow<List<AgentPersona>> =
        observeUserCollection("agents", AgentPersona::class.java) { list ->
            list.sortedWith(
                compareByDescending<AgentPersona> { it.active }
                    .thenBy { it.name.lowercase() }
            )
        }

    fun observeGraphNodes(): Flow<List<GraphNode>> =
        observeUserCollection("graphNodes", GraphNode::class.java) { list ->
            list.sortedByDescending { it.updatedAt?.seconds ?: 0L }
        }

    fun observeGraphEdges(): Flow<List<GraphEdge>> =
        observeUserCollection("graphEdges", GraphEdge::class.java)

    fun observeChatMessages(): Flow<List<ChatMessage>> =
        observeUserCollection("chatMessages", ChatMessage::class.java) { list ->
            list.sortedWith(
                compareBy<ChatMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
            )
        }

    fun observeExtractions(): Flow<List<ExtractionRecord>> =
        observeUserCollection("extractions", ExtractionRecord::class.java) { list ->
            list.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    fun observeProfile(): Flow<UserAbacProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid/private/profile"
        emitAll(
            userDoc(uid).collection("private").document("profile")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            UserAbacProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveNote(
        existingId: String?,
        title: String,
        body: String,
        tags: List<String>,
        departmentCode: String,
        clearance: SecurityClearance,
        source: String = "manual"
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Note title cannot be empty." }
            val cleanBody = body.take(12000)
            val cleanTags = tags.map { it.trim().take(120) }.filter { it.isNotEmpty() }.distinct().take(10)
            val cleanDept = departmentCode.trim().ifBlank { "OPS" }.uppercase().take(32)
            val cleanSource = source.trim().ifBlank { "manual" }.take(64)

            val col = userDoc(uid).collection("notes")
            val docRef = if (!existingId.isNullOrBlank()) col.document(existingId) else col.document()
            path = docRef.path

            if (!existingId.isNullOrBlank()) {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "body" to cleanBody,
                        "tags" to cleanTags,
                        "departmentCode" to cleanDept,
                        "securityClearance" to clearance.wireValue,
                        "source" to cleanSource,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "body" to cleanBody,
                        "tags" to cleanTags,
                        "departmentCode" to cleanDept,
                        "securityClearance" to clearance.wireValue,
                        "source" to cleanSource,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> =
        deleteUserDoc("notes", noteId)

    suspend fun saveAgent(
        existingId: String?,
        name: String,
        role: String,
        systemPrompt: String,
        departmentCode: String,
        clearance: SecurityClearance,
        toolset: List<String>,
        active: Boolean = true
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            val cleanRole = role.trim().ifBlank { "Orchestration Specialist" }.take(100)
            val cleanPrompt = systemPrompt.trim().take(4000)
            require(cleanName.isNotEmpty()) { "Agent name cannot be empty." }
            require(cleanPrompt.isNotEmpty()) { "System prompt cannot be empty." }
            val cleanDept = departmentCode.trim().ifBlank { "OPS" }.uppercase().take(32)
            val cleanTools = toolset.map { it.trim().take(120) }.filter { it.isNotEmpty() }.distinct().take(8)

            val col = userDoc(uid).collection("agents")
            val docRef = if (!existingId.isNullOrBlank()) col.document(existingId) else col.document()
            path = docRef.path

            if (!existingId.isNullOrBlank()) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "role" to cleanRole,
                        "systemPrompt" to cleanPrompt,
                        "departmentCode" to cleanDept,
                        "securityClearance" to clearance.wireValue,
                        "toolset" to cleanTools,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "role" to cleanRole,
                        "systemPrompt" to cleanPrompt,
                        "departmentCode" to cleanDept,
                        "securityClearance" to clearance.wireValue,
                        "toolset" to cleanTools,
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAgentActive(agentId: String, active: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/agents/$agentId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("agents").document(agentId)
            path = ref.path
            ref.update(mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAgent(agentId: String): Result<Unit> =
        deleteUserDoc("agents", agentId)

    suspend fun addChatMessage(
        role: String,
        content: String,
        agentId: String,
        agentName: String,
        piiRedactedCount: Int
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatMessages"
        return try {
            val uid = requireUserId()
            val cleanRole = if (role == "model") "model" else "user"
            val cleanContent = content.trim().take(16000)
            require(cleanContent.isNotEmpty()) { "Message content cannot be empty." }
            val ref = userDoc(uid).collection("chatMessages").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "role" to cleanRole,
                    "content" to cleanContent,
                    "agentId" to agentId.take(128),
                    "agentName" to agentName.take(80),
                    "piiRedactedCount" to piiRedactedCount.coerceIn(0, 1000).toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(messageIds: List<String>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chatMessages"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            messageIds.take(400).forEach { id ->
                batch.delete(userDoc(uid).collection("chatMessages").document(id))
            }
            path = "users/$uid/chatMessages"
            if (messageIds.isNotEmpty()) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun commitExtractionBundle(
        sourceTitle: String,
        extraction: BatchExtractionResult,
        departmentCode: String,
        originalBytes: Int,
        compressedBytes: Int,
        piiRedactedCount: Int,
        saveSummaryNote: Boolean,
        existingNodes: List<GraphNode> = emptyList()
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/extractions"
        return try {
            val uid = requireUserId()
            val cleanDept = departmentCode.trim().ifBlank { "OPS" }.uppercase().take(32)
            val cleanTitle = sourceTitle.trim().ifBlank { "Extracted Document" }.take(160)
            val extractionRef = userDoc(uid).collection("extractions").document()
            path = extractionRef.path

            val batch = db.batch()
            val nodeIdByLabel = existingNodes
                .associate { it.label.trim().lowercase() to it.id }
                .toMutableMap()
            var createdNodeCount = 0

            extraction.entities.take(10).forEach { entity ->
                val key = entity.label.trim().lowercase()
                if (key in nodeIdByLabel) {
                    val existingId = nodeIdByLabel.getValue(key)
                    if (entity.description.isNotBlank()) {
                        batch.update(
                            userDoc(uid).collection("graphNodes").document(existingId),
                            mapOf(
                                "description" to entity.description.take(600),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    val nodeRef = userDoc(uid).collection("graphNodes").document()
                    nodeIdByLabel[key] = nodeRef.id
                    createdNodeCount++
                    batch.set(
                        nodeRef,
                        mapOf(
                            "userId" to uid,
                            "label" to entity.label.take(100),
                            "entityType" to entity.entityType.take(40),
                            "description" to entity.description.take(600),
                            "departmentCode" to cleanDept,
                            "sourceRef" to extractionRef.id.take(160),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            var edgeCount = 0
            extraction.relations.take(12).forEach { rel ->
                val fromId = nodeIdByLabel[rel.fromLabel.lowercase()]
                val toId = nodeIdByLabel[rel.toLabel.lowercase()]
                if (fromId != null && toId != null && fromId != toId) {
                    val edgeRef = userDoc(uid).collection("graphEdges").document()
                    batch.set(
                        edgeRef,
                        mapOf(
                            "userId" to uid,
                            "fromNodeId" to fromId,
                            "toNodeId" to toId,
                            "relationLabel" to rel.relation.take(60),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    edgeCount++
                }
            }

            batch.set(
                extractionRef,
                mapOf(
                    "userId" to uid,
                    "sourceTitle" to cleanTitle,
                    "summary" to extraction.summary.trim().ifBlank { "No summary generated." }.take(4000),
                    "actionItems" to extraction.actionItems.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(20),
                    "riskFlags" to extraction.riskFlags.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(20),
                    "entityCount" to createdNodeCount.toLong(),
                    "edgeCount" to edgeCount.toLong(),
                    "originalBytes" to originalBytes.coerceIn(0, 2_000_000).toLong(),
                    "compressedBytes" to compressedBytes.coerceIn(0, 2_000_000).toLong(),
                    "piiRedactedCount" to piiRedactedCount.coerceIn(0, 5000).toLong(),
                    "departmentCode" to cleanDept,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (saveSummaryNote) {
                val noteRef = userDoc(uid).collection("notes").document()
                val noteBody = buildString {
                    appendLine(extraction.summary)
                    if (extraction.actionItems.isNotEmpty()) {
                        appendLine()
                        appendLine("Action Items:")
                        extraction.actionItems.forEach { appendLine("• $it") }
                    }
                    if (extraction.riskFlags.isNotEmpty()) {
                        appendLine()
                        appendLine("Risk Flags:")
                        extraction.riskFlags.forEach { appendLine("⚠ $it") }
                    }
                }.trim().take(12000)

                batch.set(
                    noteRef,
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "body" to noteBody,
                        "tags" to listOf("extracted", cleanDept.lowercase()),
                        "departmentCode" to cleanDept,
                        "securityClearance" to SecurityClearance.STANDARD.wireValue,
                        "source" to "extraction",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(extractionRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGraphNode(nodeId: String, connectedEdgeIds: List<String>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/graphNodes/$nodeId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            connectedEdgeIds.forEach { edgeId ->
                batch.delete(userDoc(uid).collection("graphEdges").document(edgeId))
            }
            val ref = userDoc(uid).collection("graphNodes").document(nodeId)
            path = ref.path
            batch.delete(ref)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExtraction(extractionId: String): Result<Unit> =
        deleteUserDoc("extractions", extractionId)

    suspend fun saveManualGraphNode(
        existingId: String?,
        label: String,
        entityType: String,
        description: String,
        departmentCode: String
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/graphNodes"
        return try {
            val uid = requireUserId()
            val cleanLabel = label.trim().take(100)
            require(cleanLabel.isNotEmpty()) { "Node label cannot be empty." }
            val cleanType = entityType.trim().ifBlank { "Concept" }.take(40)
            val cleanDesc = description.trim().take(600)
            val cleanDept = departmentCode.trim().ifBlank { "OPS" }.uppercase().take(32)
            val col = userDoc(uid).collection("graphNodes")
            val ref = if (!existingId.isNullOrBlank()) col.document(existingId) else col.document()
            path = ref.path
            if (!existingId.isNullOrBlank()) {
                ref.update(
                    mapOf(
                        "label" to cleanLabel,
                        "entityType" to cleanType,
                        "description" to cleanDesc,
                        "departmentCode" to cleanDept,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "label" to cleanLabel,
                        "entityType" to cleanType,
                        "description" to cleanDesc,
                        "departmentCode" to cleanDept,
                        "sourceRef" to "manual",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveManualGraphEdge(
        fromNodeId: String,
        toNodeId: String,
        relationLabel: String
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/graphEdges"
        return try {
            val uid = requireUserId()
            require(fromNodeId.isNotBlank() && toNodeId.isNotBlank() && fromNodeId != toNodeId) {
                "Choose two distinct nodes to connect."
            }
            val cleanRel = relationLabel.trim().ifBlank { "related_to" }.take(60)
            val ref = userDoc(uid).collection("graphEdges").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "fromNodeId" to fromNodeId,
                    "toNodeId" to toNodeId,
                    "relationLabel" to cleanRel,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAbacProfile(
        displayName: String,
        departmentCode: String,
        clearance: SecurityClearance,
        piiMaskEnabled: Boolean,
        exists: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/private/profile"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("private").document("profile")
            path = ref.path
            val cleanName = displayName.trim().ifBlank { "Operator" }.take(80)
            val cleanDept = departmentCode.trim().ifBlank { "OPS" }.uppercase().take(32)
            if (exists) {
                ref.update(
                    mapOf(
                        "displayName" to cleanName,
                        "departmentCode" to cleanDept,
                        "securityClearance" to clearance.wireValue,
                        "piiMaskEnabled" to piiMaskEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "departmentCode" to cleanDept,
                        "securityClearance" to clearance.wireValue,
                        "piiMaskEnabled" to piiMaskEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteUserDoc(subcollection: String, docId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/$subcollection/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank()) { "Document ID cannot be blank." }
            val ref = userDoc(uid).collection(subcollection).document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
