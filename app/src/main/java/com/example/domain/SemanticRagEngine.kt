package com.example.domain

import com.example.model.GraphNode
import com.example.model.VaultNote
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ln
import kotlin.math.sqrt

data class RagMatchResult(
    val notes: List<VaultNote>,
    val nodes: List<GraphNode>,
    val contextText: String,
    val citations: List<String>
)

data class VaultConflictHint(
    val topic: String,
    val noteATitle: String,
    val noteBTitle: String,
    val reason: String
)

/**
 * Pure Kotlin cached hybrid BM25 + TF-IDF cosine retriever with DevOps/SecOps synonym
 * expansion, bi-directional [[Entity]] wiki-link extraction, and conflict detection.
 */
object SemanticRagEngine {
    private val TOKEN_REGEX = Regex("""[a-zA-Z0-9_]{3,}""")
    private val WIKI_LINK_REGEX = Regex("""\[\[([^\]\n]{1,64})\]\]""")
    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "from", "are", "was", "were",
        "not", "but", "have", "has", "had", "will", "would", "can", "could", "should",
        "into", "about", "using", "use", "your", "our", "all", "any", "only"
    )
    private val NEGATION_TERMS = listOf("disable", "never", "block", "remove", "off", "deny", "avoid")
    private val POSITIVE_TERMS = listOf("enable", "always", "allow", "require", "keep", "must")

    private val SYNONYM_CLUSTERS: List<Set<String>> = listOf(
        setOf("latency", "rtt", "ping", "slow", "delay", "tailscale", "tailnet"),
        setOf("secret", "token", "credential", "apikey", "key", "password", "auth"),
        setOf("container", "docker", "kubernetes", "k8s", "pod", "kubescape"),
        setOf("firewall", "acl", "iptables", "ufw", "port", "socket", "ingress", "egress"),
        setOf("backup", "snapshot", "restore", "usb", "archive", "zlib", "saf"),
        setOf("vulnerability", "vuln", "cve", "sarif", "semgrep", "trivy", "audit", "sast"),
        setOf("bluetooth", "ble", "gatt", "rfcomm", "hci", "peripheral"),
        setOf("nfc", "ndef", "tag", "rfid", "reader", "dispatch")
    )

    private val SYNONYM_LOOKUP: Map<String, Set<String>> = buildMap {
        SYNONYM_CLUSTERS.forEach { cluster ->
            cluster.forEach { term -> put(term, cluster - term) }
        }
    }

    private data class IndexedDoc(
        val tf: Map<String, Int>,
        val length: Int
    )

    private data class CachedRagIndex(
        val notesRef: List<VaultNote>,
        val nodesRef: List<GraphNode>,
        val notesCount: Int,
        val nodesCount: Int,
        val notesVersionHash: Int,
        val nodesVersionHash: Int,
        val noteDocs: List<IndexedDoc>,
        val nodeDocs: List<IndexedDoc>,
        val idfMap: Map<String, Double>,
        val avgDocLen: Double
    )

    private val cachedIndex = AtomicReference<CachedRagIndex?>(null)

    fun retrieve(
        query: String,
        notes: List<VaultNote>,
        nodes: List<GraphNode>,
        topNotes: Int = 3,
        topNodes: Int = 5
    ): RagMatchResult {
        if (query.isBlank() || (notes.isEmpty() && nodes.isEmpty())) {
            return RagMatchResult(emptyList(), emptyList(), "", emptyList())
        }
        val index = getOrBuildIndex(notes, nodes)
        val rawTokens = tokenize(query)
        if (rawTokens.isEmpty()) {
            return RagMatchResult(emptyList(), emptyList(), "", emptyList())
        }
        val expandedWeights = buildQueryWeights(rawTokens)
        val defaultIdf = ln((index.notesCount + index.nodesCount).coerceAtLeast(1) + 1.0) + 1.0

        val scoredNotes = notes.mapIndexed { idx, note ->
            note to hybridScore(expandedWeights, index.noteDocs[idx], index.idfMap, defaultIdf, index.avgDocLen)
        }.filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(topNotes)
            .map { it.first }

        val scoredNodes = nodes.mapIndexed { idx, node ->
            node to hybridScore(expandedWeights, index.nodeDocs[idx], index.idfMap, defaultIdf, index.avgDocLen)
        }.filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(topNodes)
            .map { it.first }

        val citations = buildList {
            scoredNotes.forEach { add("Note: ${it.title}") }
            scoredNodes.forEach { add("Node: ${it.label} (${it.entityType})") }
        }
        val context = buildString {
            if (scoredNotes.isNotEmpty()) {
                appendLine("[Notes Vault · Hybrid BM25/TF-IDF]")
                scoredNotes.forEach { n ->
                    appendLine("- ${n.title} [${n.departmentCode}]: ${n.body.take(300).replace("\n", " ")}")
                }
            }
            if (scoredNodes.isNotEmpty()) {
                appendLine("[Knowledge Graph · Hybrid BM25/TF-IDF]")
                scoredNodes.forEach { g ->
                    appendLine("- ${g.label} (${g.entityType}): ${g.description.take(180)}")
                }
            }
        }.trim()
        return RagMatchResult(scoredNotes, scoredNodes, context, citations)
    }

    private fun getOrBuildIndex(notes: List<VaultNote>, nodes: List<GraphNode>): CachedRagIndex {
        val notesHash = notes.hashCode()
        val nodesHash = nodes.hashCode()
        val existing = cachedIndex.get()
        if (existing != null &&
            (existing.notesRef === notes || (existing.notesCount == notes.size && existing.notesVersionHash == notesHash)) &&
            (existing.nodesRef === nodes || (existing.nodesCount == nodes.size && existing.nodesVersionHash == nodesHash))
        ) {
            return existing
        }

        val noteDocs = notes.map { n ->
            val tokens = tokenize("${n.title} ${n.body} ${n.tags.joinToString(" ")}")
            IndexedDoc(tokens.groupingBy { it }.eachCount(), tokens.size.coerceAtLeast(1))
        }
        val nodeDocs = nodes.map { g ->
            val tokens = tokenize("${g.label} ${g.entityType} ${g.description}")
            IndexedDoc(tokens.groupingBy { it }.eachCount(), tokens.size.coerceAtLeast(1))
        }

        val allDocs = noteDocs + nodeDocs
        val df = HashMap<String, Int>(allDocs.size * 8 + 16)
        var totalLen = 0L
        allDocs.forEach { doc ->
            totalLen += doc.length
            doc.tf.keys.forEach { term -> df[term] = (df[term] ?: 0) + 1 }
        }
        val docCount = allDocs.size.coerceAtLeast(1).toDouble()
        val avgDocLen = (totalLen.toDouble() / docCount).coerceAtLeast(1.0)
        val idfMap = HashMap<String, Double>(df.size)
        df.forEach { (term, count) ->
            idfMap[term] = ln((docCount + 1.0) / (count + 1.0)) + 1.0
        }

        val built = CachedRagIndex(
            notesRef = notes,
            nodesRef = nodes,
            notesCount = notes.size,
            nodesCount = nodes.size,
            notesVersionHash = notesHash,
            nodesVersionHash = nodesHash,
            noteDocs = noteDocs,
            nodeDocs = nodeDocs,
            idfMap = idfMap,
            avgDocLen = avgDocLen
        )
        cachedIndex.set(built)
        return built
    }

    private fun buildQueryWeights(rawTokens: List<String>): Map<String, Double> {
        val weights = LinkedHashMap<String, Double>()
        rawTokens.forEach { tok ->
            weights[tok] = (weights[tok] ?: 0.0) + 1.0
            SYNONYM_LOOKUP[tok]?.forEach { syn ->
                if (syn !in weights) {
                    weights[syn] = 0.55
                }
            }
        }
        return weights
    }

    fun extractWikiLinks(text: String): List<String> =
        WIKI_LINK_REGEX.findAll(text)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

    fun detectPotentialConflicts(notes: List<VaultNote>): List<VaultConflictHint> {
        if (notes.size < 2) return emptyList()
        val hints = mutableListOf<VaultConflictHint>()
        val sampled = notes.take(20)
        for (i in sampled.indices) {
            for (j in i + 1 until sampled.size) {
                val a = sampled[i]
                val b = sampled[j]
                val tokensA = tokenize("${a.title} ${a.body}").toSet()
                val tokensB = tokenize("${b.title} ${b.body}").toSet()
                val shared = tokensA.intersect(tokensB)
                if (shared.size >= 4) {
                    val aLow = a.body.lowercase()
                    val bLow = b.body.lowercase()
                    val aNeg = NEGATION_TERMS.any { it in aLow }
                    val bNeg = NEGATION_TERMS.any { it in bLow }
                    val aPos = POSITIVE_TERMS.any { it in aLow }
                    val bPos = POSITIVE_TERMS.any { it in bLow }
                    if ((aPos && bNeg && !aNeg) || (aNeg && bPos && !bNeg)) {
                        hints.add(
                            VaultConflictHint(
                                topic = shared.take(3).joinToString(", "),
                                noteATitle = a.title,
                                noteBTitle = b.title,
                                reason = "Possible opposing directive (enable/allow vs disable/block)."
                            )
                        )
                    }
                }
                if (hints.size >= 5) return hints
            }
        }
        return hints
    }

    private fun tokenize(text: String): List<String> =
        TOKEN_REGEX.findAll(text.lowercase())
            .map { it.value }
            .filter { it !in STOP_WORDS }
            .toList()

    private fun hybridScore(
        queryWeights: Map<String, Double>,
        doc: IndexedDoc,
        idfMap: Map<String, Double>,
        defaultIdf: Double,
        avgDocLen: Double
    ): Double {
        if (queryWeights.isEmpty() || doc.tf.isEmpty()) return 0.0
        val k1 = 1.2
        val b = 0.75
        val lenNorm = 1.0 - b + b * (doc.length.toDouble() / avgDocLen)

        var bm25 = 0.0
        var dot = 0.0
        var qNormSq = 0.0
        queryWeights.forEach { (term, qWeight) ->
            val idf = idfMap[term] ?: defaultIdf
            val qw = qWeight * idf
            qNormSq += qw * qw
            val tf = doc.tf[term] ?: 0
            if (tf > 0) {
                bm25 += qWeight * idf * ((tf * (k1 + 1.0)) / (tf + k1 * lenNorm))
                dot += qw * (tf * idf)
            }
        }
        if (bm25 == 0.0) return 0.0
        var dNormSq = 0.0
        doc.tf.forEach { (term, tf) ->
            val w = tf * (idfMap[term] ?: defaultIdf)
            dNormSq += w * w
        }
        val cosine = if (qNormSq > 0.0 && dNormSq > 0.0) dot / (sqrt(qNormSq) * sqrt(dNormSq)) else 0.0
        return bm25 * 0.7 + cosine * 0.3
    }
}
