package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AgentPersona
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.SecurityClearance
import com.example.ui.components.BadgeTone
import com.example.ui.components.CommandCardSurface
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.CommandColors
import com.example.ui.rememberClipboardCopier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.outlined.Fullscreen
import com.example.domain.IncidentBundleHelper
import com.example.model.GraphLayoutMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val GRAPH_ENTITY_TYPES = listOf("Service", "Policy", "Component", "File", "Agent", "Concept", "Risk")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentStudioSection(
    agents: List<AgentPersona>,
    defaultDepartment: String,
    onSaveAgent: (String?, String, String, String, String, SecurityClearance, String) -> Unit,
    onToggleActive: (AgentPersona) -> Unit,
    onDeleteAgent: (String) -> Unit,
    onSeedStarters: () -> Unit,
    onLaunchInChat: (String) -> Unit
) {
    val c = CommandColors
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var tools by remember { mutableStateOf("audit, diff, vault") }
    var dept by remember(defaultDepartment) { mutableStateOf(defaultDepartment) }
    var clearance by remember { mutableStateOf(SecurityClearance.STANDARD) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingId == null) "Agent Studio · New Persona" else "Edit Agent Persona",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    OutlinedButton(
                        onClick = onSeedStarters,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("seed_agents_button")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Load Matrix")
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Agent name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it },
                    label = { Text("Role / domain") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("System instruction") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tools,
                        onValueChange = { tools = it },
                        label = { Text("Toolsets (comma)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dept,
                        onValueChange = { dept = it.uppercase().take(12) },
                        label = { Text("Dept") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SecurityClearance.entries.forEach { level ->
                        FilterChip(
                            selected = clearance == level,
                            onClick = { clearance = level },
                            label = { Text(level.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveAgent(editingId, name, role, prompt, dept, clearance, tools)
                            editingId = null
                            name = ""
                            role = ""
                            prompt = ""
                        },
                        enabled = name.isNotBlank() && prompt.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (editingId == null) "Save Persona" else "Update Persona", fontWeight = FontWeight.Bold)
                    }
                    if (editingId != null) {
                        OutlinedButton(onClick = { editingId = null; name = ""; role = ""; prompt = "" }) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        if (agents.isEmpty()) {
            CommandCardSurface {
                Text(
                    text = "No agent personas yet. Tap \"Load Matrix\" to populate the 3 starter orchestration agents or create a custom persona above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )
            }
        } else {
            agents.forEach { agent ->
                key(agent.id) {
                CommandCardSurface(accentColor = if (agent.active) c.safe else null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = agent.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.textPrimary
                                )
                                Text(
                                    text = "${agent.role} · ${agent.departmentCode}/${agent.securityClearance}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.accent
                                )
                            }
                            Switch(
                                checked = agent.active,
                                onCheckedChange = { onToggleActive(agent) }
                            )
                        }
                        Text(
                            text = agent.systemPrompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            maxLines = 3
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            agent.toolset.forEach { tool ->
                                StatusBadgePill(text = tool, tone = BadgeTone.NEUTRAL)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onLaunchInChat(agent.id) },
                                enabled = agent.active,
                                border = BorderStroke(1.dp, c.accent)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Chat", color = c.accent)
                            }
                            Row {
                                OutlinedButton(
                                    onClick = {
                                        editingId = agent.id
                                        name = agent.name
                                        role = agent.role
                                        prompt = agent.systemPrompt
                                        tools = agent.toolset.joinToString(", ")
                                        dept = agent.departmentCode
                                        clearance = SecurityClearance.fromWire(agent.securityClearance)
                                    },
                                    border = BorderStroke(1.dp, c.border)
                                ) {
                                    Text("Edit")
                                }
                                IconButton(onClick = { onDeleteAgent(agent.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete agent", tint = c.risk)
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KnowledgeGraphSection(
    nodes: List<GraphNode>,
    edges: List<GraphEdge>,
    selectedNodeId: String?,
    searchQuery: String,
    typeFilter: String = "ALL",
    defaultDepartment: String = "OPS",
    onSelectNode: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (String) -> Unit = {},
    onSaveNode: (existingId: String?, label: String, entityType: String, description: String, departmentCode: String) -> Unit = { _, _, _, _, _ -> },
    onSaveEdge: (fromNodeId: String, toNodeId: String, relationLabel: String) -> Unit = { _, _, _ -> },
    onDeleteNode: (String) -> Unit,
    onOpenExtractor: () -> Unit,
    onNotify: (String) -> Unit = {}
) {
    val c = CommandColors
    val textMeasurer = rememberTextMeasurer()
    val copyToClipboard = rememberClipboardCopier()

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var showNodeDialog by remember { mutableStateOf(false) }
    var editingNode by remember { mutableStateOf<GraphNode?>(null) }
    var showEdgeDialog by remember { mutableStateOf(false) }
    var layoutMode by remember { mutableStateOf(GraphLayoutMode.CIRCLE) }
    var fullScreen by remember { mutableStateOf(false) }

    val typeColor: (String) -> Color = { type ->
        when (type.lowercase()) {
            "service" -> c.accent
            "policy" -> c.safe
            "risk" -> c.risk
            "agent" -> c.warn
            "file", "component" -> c.textPrimary
            else -> c.textSecondary
        }
    }

    val filteredNodes = remember(nodes, searchQuery, typeFilter) {
        val q = searchQuery.trim().lowercase()
        nodes.filter { node ->
            val typeOk = typeFilter == "ALL" || node.entityType.equals(typeFilter, ignoreCase = true)
            val queryOk = q.isEmpty() ||
                node.label.lowercase().contains(q) ||
                node.entityType.lowercase().contains(q) ||
                node.description.lowercase().contains(q)
            typeOk && queryOk
        }
    }
    val selectedNode = nodes.firstOrNull { it.id == selectedNodeId }
    val displayed = remember(filteredNodes) { filteredNodes.take(16) }

    fun computeBaseNodePositions(size: IntSize, list: List<GraphNode>, mode: GraphLayoutMode): Map<String, Offset> {
        if (size.width == 0 || size.height == 0 || list.isEmpty()) return emptyMap()
        val center = Offset(size.width / 2f, size.height / 2f)
        val rx = (size.width * 0.36f).coerceAtLeast(60f)
        val ry = (size.height * 0.34f).coerceAtLeast(50f)
        return when (mode) {
            GraphLayoutMode.CIRCLE -> list.mapIndexed { idx, node ->
                val angle = (2.0 * PI * idx / list.size.coerceAtLeast(1)) - PI / 2.0
                node.id to Offset(center.x + (rx * cos(angle)).toFloat(), center.y + (ry * sin(angle)).toFloat())
            }.toMap()
            GraphLayoutMode.CLUSTERED -> {
                val grouped = list.groupBy { it.entityType.lowercase() }
                val keys = grouped.keys.toList()
                buildMap {
                    keys.forEachIndexed { gIdx, key ->
                        val clusterAngle = (2.0 * PI * gIdx / keys.size.coerceAtLeast(1)) - PI / 2.0
                        val ccx = center.x + (rx * 0.62f * cos(clusterAngle)).toFloat()
                        val ccy = center.y + (ry * 0.62f * sin(clusterAngle)).toFloat()
                        val members = grouped.getValue(key)
                        members.forEachIndexed { mIdx, node ->
                            val a = 2.0 * PI * mIdx / members.size.coerceAtLeast(1)
                            val rad = if (members.size == 1) 0f else 34f
                            put(node.id, Offset(ccx + (rad * cos(a)).toFloat(), ccy + (rad * sin(a)).toFloat()))
                        }
                    }
                }
            }
            GraphLayoutMode.FORCE -> {
                val pos = list.mapIndexed { idx, node ->
                    val angle = (2.0 * PI * idx / list.size.coerceAtLeast(1))
                    node.id to Offset(center.x + (rx * 0.8f * cos(angle)).toFloat(), center.y + (ry * sin(angle)).toFloat())
                }.toMap().toMutableMap()
                val ids = list.map { it.id }
                repeat(12) {
                    val forces = ids.associateWith { Offset.Zero }.toMutableMap()
                    for (i in ids.indices) {
                        for (j in i + 1 until ids.size) {
                            val a = pos.getValue(ids[i])
                            val b = pos.getValue(ids[j])
                            val delta = a - b
                            val dist = hypot(delta.x, delta.y).coerceAtLeast(12f)
                            val push = (2600f / (dist * dist)).coerceAtMost(14f)
                            val unit = Offset(delta.x / dist, delta.y / dist)
                            forces[ids[i]] = forces.getValue(ids[i]) + unit * push
                            forces[ids[j]] = forces.getValue(ids[j]) - unit * push
                        }
                    }
                    edges.forEach { e ->
                        val a = pos[e.fromNodeId] ?: return@forEach
                        val b = pos[e.toNodeId] ?: return@forEach
                        val pull = (b - a) * 0.04f
                        forces[e.fromNodeId] = forces.getValue(e.fromNodeId) + pull
                        forces[e.toNodeId] = forces.getValue(e.toNodeId) - pull
                    }
                    ids.forEach { id ->
                        val p = pos.getValue(id)
                        val gravity = (center - p) * 0.03f
                        pos[id] = p + forces.getValue(id) + gravity
                    }
                }
                pos
            }
        }
    }

    val basePositions = remember(displayed, edges, layoutMode, canvasSize) {
        computeBaseNodePositions(canvasSize, displayed, layoutMode)
    }
    val measuredLabels = remember(displayed, selectedNodeId, textMeasurer, c.textPrimary) {
        displayed.associate { node ->
            val isSel = node.id == selectedNodeId
            val ringColor = typeColor(node.entityType)
            node.id to textMeasurer.measure(
                text = node.label.take(14),
                style = TextStyle(
                    color = if (isSel) ringColor else c.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
    var fullScreenSize by remember { mutableStateOf(IntSize.Zero) }
    val fullScreenPositions = remember(displayed, edges, layoutMode, fullScreenSize, fullScreen) {
        if (fullScreen) computeBaseNodePositions(fullScreenSize, displayed, layoutMode) else emptyMap()
    }
    val fullScreenLabels = remember(displayed, textMeasurer, c.textPrimary, fullScreen) {
        if (fullScreen) {
            displayed.associate { node ->
                node.id to textMeasurer.measure(node.label.take(18), TextStyle(color = c.textPrimary, fontSize = 11.sp))
            }
        } else emptyMap()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CommandCardSurface(accentColor = c.accent, highlightBorder = true) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Knowledge Graph (${nodes.size} · ${edges.size} edges)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    Row {
                        IconButton(onClick = { fullScreen = true }) {
                            Icon(Icons.Outlined.Fullscreen, contentDescription = "Full screen graph", tint = c.accent)
                        }
                        IconButton(onClick = { zoom = 1f; pan = Offset.Zero }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Reset graph pan and zoom", tint = c.accent)
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { editingNode = null; showNodeDialog = true },
                        border = BorderStroke(1.dp, c.accent),
                        modifier = Modifier.testTag("graph_add_node_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Add Node", color = c.accent)
                    }
                    OutlinedButton(
                        onClick = { showEdgeDialog = true },
                        enabled = nodes.size >= 2,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("graph_add_edge_button")
                    ) {
                        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Link Edge")
                    }
                    OutlinedButton(onClick = onOpenExtractor, border = BorderStroke(1.dp, c.border)) {
                        Text("Extract")
                    }
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(IncidentBundleHelper.exportGraphJson(nodes, edges))
                            onNotify("Copied graph JSON.")
                        },
                        enabled = nodes.isNotEmpty(),
                        border = BorderStroke(1.dp, c.border)
                    ) { Text("JSON") }
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(IncidentBundleHelper.exportGraphSvg(nodes, edges))
                            onNotify("Copied graph SVG.")
                        },
                        enabled = nodes.isNotEmpty(),
                        border = BorderStroke(1.dp, c.border)
                    ) { Text("SVG") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GraphLayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = layoutMode == mode,
                            onClick = { layoutMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                // Type filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (listOf("ALL") + GRAPH_ENTITY_TYPES).forEach { type ->
                        FilterChip(
                            selected = typeFilter == type,
                            onClick = { onTypeFilterChange(type) },
                            label = { Text(if (type == "ALL") "All" else type) }
                        )
                    }
                }

                if (nodes.isEmpty()) {
                    Text(
                        text = "Graph is empty. Run Batch Extraction or tap Add Node above to build your entity graph.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                } else {
                    val tapRadiusPx = with(LocalDensity.current) { 28.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.bg)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .onSizeChanged { canvasSize = it }
                            .semantics {
                                contentDescription = "Interactive knowledge graph with ${displayed.size} visible nodes and ${edges.size} edges. Pinch to zoom, drag to pan, or tap a node."
                            }
                            .pointerInput(basePositions, zoom, pan, canvasSize, tapRadiusPx) {
                                detectTapGestures { tapOffset ->
                                    val center = Offset(canvasSize.width / 2f, canvasSize.height / 2f)
                                    val hit = basePositions.entries.minByOrNull { (_, basePt) ->
                                        val pt = center + (basePt - center) * zoom + pan
                                        hypot(pt.x - tapOffset.x, pt.y - tapOffset.y)
                                    }
                                    if (hit != null) {
                                        val pt = center + (hit.value - center) * zoom + pan
                                        if (hypot(pt.x - tapOffset.x, pt.y - tapOffset.y) <= tapRadiusPx) {
                                            onSelectNode(if (hit.key == selectedNodeId) null else hit.key)
                                        }
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectTransformGestures { _, panChange, zoomChange, _ ->
                                    zoom = (zoom * zoomChange).coerceIn(0.6f, 2.5f)
                                    pan += panChange
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(250.dp)) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            edges.forEach { edge ->
                                val baseFrom = basePositions[edge.fromNodeId]
                                val baseTo = basePositions[edge.toNodeId]
                                if (baseFrom != null && baseTo != null) {
                                    val from = center + (baseFrom - center) * zoom + pan
                                    val to = center + (baseTo - center) * zoom + pan
                                    val highlight = edge.fromNodeId == selectedNodeId || edge.toNodeId == selectedNodeId
                                    drawLine(
                                        color = if (highlight) c.accent else c.border.copy(alpha = 0.85f),
                                        start = from,
                                        end = to,
                                        strokeWidth = if (highlight) 3.5f else 2f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            displayed.forEach { node ->
                                val basePt = basePositions[node.id] ?: return@forEach
                                val pt = center + (basePt - center) * zoom + pan
                                val isSel = node.id == selectedNodeId
                                val ringColor = typeColor(node.entityType)
                                val r = if (isSel) 20f else 14f
                                drawCircle(
                                    color = if (isSel) ringColor else c.surfaceElevated,
                                    radius = r,
                                    center = pt
                                )
                                drawCircle(
                                    color = if (isSel) c.textPrimary else ringColor,
                                    radius = r,
                                    center = pt,
                                    style = Stroke(width = if (isSel) 3.5f else 2.5f)
                                )
                                val measured = measuredLabels[node.id] ?: return@forEach
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(
                                        x = (pt.x - measured.size.width / 2f).coerceIn(4f, (size.width - measured.size.width - 4f).coerceAtLeast(4f)),
                                        y = (pt.y + r + 4f).coerceIn(4f, (size.height - measured.size.height - 2f).coerceAtLeast(4f))
                                    )
                                )
                            }
                        }
                    }
                    Text(
                        text = "Tip: Tap nodes to inspect · Pinch to zoom · Drag to pan",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted
                    )
                }
            }
        }

        selectedNode?.let { node ->
            val connectedEdges = edges.filter { it.fromNodeId == node.id || it.toNodeId == node.id }
            CommandCardSurface(accentColor = typeColor(node.entityType), highlightBorder = true) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            Text(
                                text = "${node.entityType} · ${node.departmentCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = typeColor(node.entityType)
                            )
                        }
                        Row {
                            IconButton(onClick = { editingNode = node; showNodeDialog = true }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit node", tint = c.accent)
                            }
                            IconButton(onClick = { onDeleteNode(node.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete node", tint = c.risk)
                            }
                        }
                    }
                    if (node.description.isNotBlank()) {
                        Text(node.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    if (connectedEdges.isNotEmpty()) {
                        connectedEdges.forEach { edge ->
                            val otherId = if (edge.fromNodeId == node.id) edge.toNodeId else edge.fromNodeId
                            val otherLabel = nodes.firstOrNull { it.id == otherId }?.label ?: otherId
                            val dir = if (edge.fromNodeId == node.id) "→" else "←"
                            Text(
                                text = "$dir ${edge.relationLabel} $otherLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent
                            )
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            label = { Text("Filter graph nodes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        filteredNodes.forEach { node ->
            key(node.id) {
            val selected = node.id == selectedNodeId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) c.accentSoft else c.surface)
                    .border(1.dp, if (selected) typeColor(node.entityType) else c.border, RoundedCornerShape(10.dp))
                    .clickable { onSelectNode(if (selected) null else node.id) }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = c.textPrimary
                    )
                    Text(
                        text = "${node.entityType} · ${node.description.take(80)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted
                    )
                }
                StatusBadgePill(text = node.entityType, tone = if (selected) BadgeTone.ACCENT else BadgeTone.NEUTRAL)
            }
            }
        }
    }

    if (showNodeDialog) {
        GraphNodeDialog(
            initial = editingNode,
            defaultDepartment = defaultDepartment,
            onSave = { label, type, desc, dept ->
                onSaveNode(editingNode?.id, label, type, desc, dept)
                showNodeDialog = false
            },
            onDismiss = { showNodeDialog = false }
        )
    }

    if (showEdgeDialog && nodes.size >= 2) {
        GraphEdgeDialog(
            nodes = nodes,
            initialFromId = selectedNodeId ?: nodes.first().id,
            onSave = { fromId, toId, relation ->
                onSaveEdge(fromId, toId, relation)
                showEdgeDialog = false
            },
            onDismiss = { showEdgeDialog = false }
        )
    }

    if (fullScreen && nodes.isNotEmpty()) {
        val fsTapRadiusPx = with(LocalDensity.current) { 30.dp.toPx() }
        var fsZoom by remember(fullScreen) { mutableFloatStateOf(1f) }
        var fsPan by remember(fullScreen) { mutableStateOf(Offset.Zero) }
        Dialog(onDismissRequest = { fullScreen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bg)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Knowledge Graph · ${layoutMode.label} (${displayed.size}/${nodes.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { fsZoom = 1f; fsPan = Offset.Zero },
                            modifier = Modifier.testTag("graph_fullscreen_reset_button")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Reset full-screen graph view", tint = c.accent)
                        }
                        TextButton(
                            onClick = { fullScreen = false },
                            modifier = Modifier.testTag("graph_fullscreen_close_button")
                        ) { Text("Close", color = c.accent) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GraphLayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = layoutMode == mode,
                            onClick = { layoutMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (listOf("ALL") + GRAPH_ENTITY_TYPES).forEach { type ->
                        FilterChip(
                            selected = typeFilter == type,
                            onClick = { onTypeFilterChange(type) },
                            label = { Text(if (type == "ALL") "All" else type) }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(12.dp))
                        .onSizeChanged { fullScreenSize = it }
                        .testTag("graph_fullscreen_canvas")
                        .pointerInput(fullScreenPositions, fsZoom, fsPan, fullScreenSize, fsTapRadiusPx) {
                            detectTapGestures { tapOffset ->
                                val center = Offset(fullScreenSize.width / 2f, fullScreenSize.height / 2f)
                                val hit = fullScreenPositions.entries.minByOrNull { (_, basePt) ->
                                    val pt = center + (basePt - center) * fsZoom + fsPan
                                    hypot(pt.x - tapOffset.x, pt.y - tapOffset.y)
                                }
                                if (hit != null) {
                                    val pt = center + (hit.value - center) * fsZoom + fsPan
                                    if (hypot(pt.x - tapOffset.x, pt.y - tapOffset.y) <= fsTapRadiusPx) {
                                        onSelectNode(if (hit.key == selectedNodeId) null else hit.key)
                                    }
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, panChange, zoomChange, _ ->
                                fsZoom = (fsZoom * zoomChange).coerceIn(0.5f, 3.0f)
                                fsPan += panChange
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(420.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        edges.forEach { edge ->
                            val baseFrom = fullScreenPositions[edge.fromNodeId]
                            val baseTo = fullScreenPositions[edge.toNodeId]
                            if (baseFrom != null && baseTo != null) {
                                val from = center + (baseFrom - center) * fsZoom + fsPan
                                val to = center + (baseTo - center) * fsZoom + fsPan
                                val highlight = edge.fromNodeId == selectedNodeId || edge.toNodeId == selectedNodeId
                                drawLine(
                                    color = if (highlight) c.accent else c.border.copy(alpha = 0.85f),
                                    start = from,
                                    end = to,
                                    strokeWidth = if (highlight) 3.5f else 2f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        displayed.forEach { node ->
                            val basePt = fullScreenPositions[node.id] ?: return@forEach
                            val pt = center + (basePt - center) * fsZoom + fsPan
                            val isSel = node.id == selectedNodeId
                            val ringColor = typeColor(node.entityType)
                            val r = if (isSel) 24f else 18f
                            drawCircle(color = if (isSel) ringColor else c.surfaceElevated, radius = r, center = pt)
                            drawCircle(color = if (isSel) c.textPrimary else ringColor, radius = r, center = pt, style = Stroke(width = if (isSel) 4f else 3f))
                            val measured = fullScreenLabels[node.id] ?: return@forEach
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(
                                    x = (pt.x - measured.size.width / 2f).coerceIn(4f, (size.width - measured.size.width - 4f).coerceAtLeast(4f)),
                                    y = (pt.y + r + 4f).coerceIn(4f, (size.height - measured.size.height - 2f).coerceAtLeast(4f))
                                )
                            )
                        }
                    }
                }
                selectedNode?.let { node ->
                    val connectedCount = edges.count { it.fromNodeId == node.id || it.toNodeId == node.id }
                    CommandCardSurface(accentColor = typeColor(node.entityType)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${node.label} · ${node.entityType} ($connectedCount link(s))",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.textPrimary
                            )
                            if (node.description.isNotBlank()) {
                                Text(node.description, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            }
                        }
                    }
                } ?: Text(
                    "Pinch to zoom · Drag to pan · Tap any node to inspect links",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphNodeDialog(
    initial: GraphNode?,
    defaultDepartment: String,
    onSave: (String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var label by remember(initial) { mutableStateOf(initial?.label.orEmpty()) }
    var type by remember(initial) { mutableStateOf(initial?.entityType ?: "Component") }
    var desc by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var dept by remember(initial, defaultDepartment) { mutableStateOf(initial?.departmentCode ?: defaultDepartment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(if (initial == null) "Add Graph Node" else "Edit Graph Node", color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it.take(100) }, label = { Text("Entity label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GRAPH_ENTITY_TYPES.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it.take(600) }, label = { Text("Description") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dept, onValueChange = { dept = it.uppercase().take(16) }, label = { Text("Department") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, type, desc, dept) },
                enabled = label.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphEdgeDialog(
    nodes: List<GraphNode>,
    initialFromId: String,
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = CommandColors
    var fromId by remember { mutableStateOf(initialFromId) }
    var toId by remember { mutableStateOf(nodes.firstOrNull { it.id != initialFromId }?.id ?: nodes.first().id) }
    var relation by remember { mutableStateOf("depends_on") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Link Graph Edge", color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("From node:", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    nodes.take(10).forEach { n ->
                        FilterChip(selected = fromId == n.id, onClick = { fromId = n.id }, label = { Text(n.label.take(14)) })
                    }
                }
                Text("To node:", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    nodes.take(10).forEach { n ->
                        FilterChip(selected = toId == n.id, onClick = { toId = n.id }, label = { Text(n.label.take(14)) })
                    }
                }
                OutlinedTextField(value = relation, onValueChange = { relation = it.take(60) }, label = { Text("Relation verb") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(fromId, toId, relation) },
                enabled = fromId != toId && relation.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
            ) {
                Text("Link", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } }
    )
}
