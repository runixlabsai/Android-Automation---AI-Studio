package com.example.domain

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.model.AuditEntry
import com.example.model.DiagnosticOutput
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.ParsedVaultArchive
import com.example.model.RestoredVaultNote
import com.example.model.SecurityClearance
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates PII-scrubbed Incident Bundles, portable Knowledge Graph JSON/SVG exports,
 * full .zlib Vault archive restoration parsing, and Android Share Sheet dispatch via FileProvider.
 */
object IncidentBundleHelper {

    fun buildSanitizedIncidentMarkdown(
        hostLabel: String,
        diagnostic: DiagnosticOutput?,
        auditEntries: List<AuditEntry>,
        diffSummary: String,
        latestAiSummary: String,
        applyPiiMask: Boolean
    ): String {
        val raw = buildString {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.getDefault()).format(Date())
            appendLine("# Android Automation - AI Studio · Incident Bundle")
            appendLine("Generated: $stamp")
            appendLine("Target Host: ${hostLabel.ifBlank { "Local/Preview" }}")
            appendLine()
            if (latestAiSummary.isNotBlank()) {
                appendLine("## Latest AI Analysis")
                appendLine(latestAiSummary.take(2500))
                appendLine()
            }
            if (diagnostic != null) {
                appendLine("## Diagnostic Snapshot (${diagnostic.command} · exit ${diagnostic.exitCode ?: "?"})")
                appendLine("```")
                appendLine(diagnostic.stdout.take(3000))
                if (diagnostic.stderr.isNotBlank()) appendLine(diagnostic.stderr.take(1500))
                appendLine("```")
                appendLine()
            }
            if (diffSummary.isNotBlank()) {
                appendLine("## Patch / Diff Summary")
                appendLine("```diff")
                appendLine(diffSummary.take(3000))
                appendLine("```")
                appendLine()
            }
            if (auditEntries.isNotEmpty()) {
                appendLine("## Recent Audit Entries (${auditEntries.size})")
                auditEntries.take(25).forEach { e ->
                    appendLine("- ${e.time} · **${e.event}** ${e.summary}")
                }
            }
        }
        return if (applyPiiMask) PiiMasker.mask(raw).maskedText else raw
    }

    fun exportGraphJson(nodes: List<GraphNode>, edges: List<GraphEdge>): String {
        val root = JSONObject()
        val nArr = JSONArray()
        nodes.forEach { n ->
            nArr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("label", n.label)
                    put("entityType", n.entityType)
                    put("description", n.description)
                    put("departmentCode", n.departmentCode)
                }
            )
        }
        val eArr = JSONArray()
        edges.forEach { e ->
            eArr.put(
                JSONObject().apply {
                    put("fromNodeId", e.fromNodeId)
                    put("toNodeId", e.toNodeId)
                    put("relationLabel", e.relationLabel)
                }
            )
        }
        root.put("schema", "omnichat.knowledge-graph.v2")
        root.put("nodes", nArr)
        root.put("edges", eArr)
        return root.toString(2)
    }

    fun exportGraphSvg(nodes: List<GraphNode>, edges: List<GraphEdge>): String {
        val w = 800
        val h = 520
        val cx = w / 2.0
        val cy = h / 2.0
        val rx = 280.0
        val ry = 185.0
        val displayed = nodes.take(24)
        val pos = displayed.mapIndexed { idx, node ->
            val angle = (2.0 * PI * idx / displayed.size.coerceAtLeast(1)) - PI / 2.0
            node.id to ((cx + rx * cos(angle)) to (cy + ry * sin(angle)))
        }.toMap()
        return buildString {
            appendLine("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $w $h" style="background:#0B0F14">""")
            edges.forEach { e ->
                val p1 = pos[e.fromNodeId]
                val p2 = pos[e.toNodeId]
                if (p1 != null && p2 != null) {
                    appendLine("""  <line x1="${p1.first.toInt()}" y1="${p1.second.toInt()}" x2="${p2.first.toInt()}" y2="${p2.second.toInt()}" stroke="#30363D" stroke-width="2"/>""")
                }
            }
            displayed.forEach { n ->
                val p = pos[n.id] ?: return@forEach
                val safeLabel = n.label.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                appendLine("""  <circle cx="${p.first.toInt()}" cy="${p.second.toInt()}" r="14" fill="#161B22" stroke="#00E5FF" stroke-width="2"/>""")
                appendLine("""  <text x="${p.first.toInt()}" y="${(p.second + 28).toInt()}" text-anchor="middle" fill="#E6EDF3" font-size="11" font-family="sans-serif">$safeLabel</text>""")
            }
            appendLine("</svg>")
        }
    }

    /**
     * Parses our OmniChat Hub Markdown export (`## Title [DEPT/clearance]\nbody`) back into
     * restorable VaultNote drafts so .zlib archives can be fully restored into Firestore.
     */
    fun parseVaultArchiveText(text: String): ParsedVaultArchive {
        val headerRegex = Regex("""^##\s+(.+?)(?:\s+\[([^/\]]+)/([^\]]+)\])?\s*$""")
        val notes = mutableListOf<RestoredVaultNote>()
        var currentTitle: String? = null
        var currentDept = "OPS"
        var currentClearance = SecurityClearance.STANDARD
        val bodyBuf = StringBuilder()

        fun flush() {
            val t = currentTitle?.trim()
            if (!t.isNullOrEmpty()) {
                notes.add(
                    RestoredVaultNote(
                        title = t.take(160),
                        departmentCode = currentDept.uppercase().take(32),
                        clearance = currentClearance,
                        body = bodyBuf.toString().trim().take(12_000)
                    )
                )
            }
            bodyBuf.clear()
        }

        text.lines().forEach { line ->
            val match = headerRegex.matchEntire(line)
            if (match != null) {
                flush()
                currentTitle = match.groupValues[1]
                currentDept = match.groupValues[2].ifBlank { "OPS" }
                currentClearance = SecurityClearance.fromWire(match.groupValues[3])
            } else if (currentTitle != null) {
                bodyBuf.appendLine(line)
            }
        }
        flush()
        return ParsedVaultArchive(notes, text)
    }

    fun shareTextFile(context: Context, fileName: String, content: String, mimeType: String = "text/markdown"): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "bundles").apply { mkdirs() }
        val file = File(dir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share sanitized bundle"))
    }
}
