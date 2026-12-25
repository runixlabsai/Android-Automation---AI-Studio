package com.example.domain

import com.example.model.GraphNode
import com.example.model.VaultNote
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
 * Pure Kotlin TF-IDF cosine-similarity retriever for RAG context grounding,
 * bi-directional [[Entity]] wiki-link extraction, and lightweight conflict detection.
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
        val queryTokens = tokenize(query)
        val corpus = notes.map { tokenize("${it.title} ${it.body} ${it.tags.joinToString(" ")}") } +
            nodes.map { tokenize("${it.label} ${it.entityType} ${it.description}") }
        val df = mutableMapOf<String, Int>()
        corpus.forEach { doc -> doc.distinct().forEach { term -> df[term] = (df[term] ?: 0) + 1 } }
        val docCount = corpus.size.coerceAtLeast(1).toDouble()

        val idf: (String) -> Double = { term ->
            ln((docCount + 1.0) / ((df[term] ?: 0) + 1.0)) + 1.0
        }

        val scoredNotes = notes.mapIndexed { idx, note ->
            note to cosineSimilarity(queryTokens, corpus[idx], idf)
        }.sortedByDescending { it.second }
            .filter { it.second > 0.0 || queryTokens.isEmpty() }
            .take(topNotes)
            .map { it.first }

        val nodeOffset = notes.size
        val scoredNodes = nodes.mapIndexed { idx, node ->
            node to cosineSimilarity(queryTokens, corpus[nodeOffset + idx], idf)
        }.sortedByDescending { it.second }
            .filter { it.second > 0.0 || queryTokens.isEmpty() }
            .take(topNodes)
            .map { it.first }

        val citations = buildList {
            scoredNotes.forEach { add("Note: ${it.title}") }
            scoredNodes.forEach { add("Node: ${it.label} (${it.entityType})") }
        }
        val context = buildString {
            if (scoredNotes.isNotEmpty()) {
                appendLine("[Notes Vault · TF-IDF]")
                scoredNotes.forEach { n ->
                    appendLine("- ${n.title} [${n.departmentCode}]: ${n.body.take(300).replace("\n", " ")}")
                }
            }
            if (scoredNodes.isNotEmpty()) {
                appendLine("[Knowledge Graph · TF-IDF]")
                scoredNodes.forEach { g ->
                    appendLine("- ${g.label} (${g.entityType}): ${g.description.take(180)}")
                }
            }
        }.trim()
        return RagMatchResult(scoredNotes, scoredNodes, context, citations)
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

    private fun cosineSimilarity(
        a: List<String>,
        b: List<String>,
        idf: (String) -> Double
    ): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val tfA = a.groupingBy { it }.eachCount()
        val tfB = b.groupingBy { it }.eachCount()
        val shared = tfA.keys.intersect(tfB.keys)
        if (shared.isEmpty()) return 0.0
        var dot = 0.0
        for (term in shared) {
            val w = idf(term)
            dot += (tfA.getValue(term) * w) * (tfB.getValue(term) * w)
        }
        val normA = sqrt(tfA.entries.sumOf { (t, c) -> val v = c * idf(t); v * v })
        val normB = sqrt(tfB.entries.sumOf { (t, c) -> val v = c * idf(t); v * v })
        return if (normA == 0.0 || normB == 0.0) 0.0 else dot / (normA * normB)
    }
}
