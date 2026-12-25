package com.example.domain

data class PiiMaskResult(
    val maskedText: String,
    val redactionCount: Int,
    val categories: List<String>
)

/**
 * Deterministic client-side PII & secret redaction utility applied before
 * copying, exporting, or sending text to cloud extraction / chat pipelines.
 */
object PiiMasker {
    private data class Rule(val category: String, val regex: Regex, val replacement: String)

    private val rules = listOf(
        Rule(
            category = "API Key",
            regex = Regex("""\b(AIza[0-9A-Za-z_\-]{20,}|sk-[0-9A-Za-z_\-]{16,}|gh[pousr]_[0-9A-Za-z]{20,})\b"""),
            replacement = "[REDACTED_API_KEY]"
        ),
        Rule(
            category = "Bearer Token",
            regex = Regex("""(?i)\b(bearer\s+)[A-Za-z0-9._\-+/=]{16,}"""),
            replacement = "$1[REDACTED_TOKEN]"
        ),
        Rule(
            category = "Secret Field",
            regex = Regex("""(?i)("?(?:token|secret|password|api_?key|authorization)"?\s*[:=]\s*"?)([A-Za-z0-9._\-+/=]{12,})("?)"""),
            replacement = "$1[REDACTED_SECRET]$3"
        ),
        Rule(
            category = "Email",
            regex = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b"""),
            replacement = "[REDACTED_EMAIL]"
        ),
        Rule(
            category = "SSN",
            regex = Regex("""\b\d{3}-\d{2}-\d{4}\b"""),
            replacement = "[REDACTED_SSN]"
        ),
        Rule(
            category = "Phone",
            regex = Regex("""(?<!\d)(?:\+?1[-.\s]?)?\(?\d{3}\)?[-.\s]\d{3}[-.\s]\d{4}(?!\d)"""),
            replacement = "[REDACTED_PHONE]"
        )
    )

    private val ipRule = Rule(
        category = "IPv4",
        regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b"""),
        replacement = "[REDACTED_IP]"
    )

    fun mask(input: String, maskIpv4: Boolean = false): PiiMaskResult {
        if (input.isEmpty()) return PiiMaskResult("", 0, emptyList())
        var current = input
        var totalHits = 0
        val matchedCategories = mutableListOf<String>()
        val activeRules = if (maskIpv4) rules + ipRule else rules
        activeRules.forEach { rule ->
            var ruleHits = 0
            current = rule.regex.replace(current) { match ->
                ruleHits++
                if (rule.replacement.contains("$")) {
                    rule.regex.replace(match.value, rule.replacement)
                } else {
                    rule.replacement
                }
            }
            if (ruleHits > 0) {
                totalHits += ruleHits
                matchedCategories.add(rule.category)
            }
        }
        return PiiMaskResult(
            maskedText = current,
            redactionCount = totalHits,
            categories = matchedCategories
        )
    }
}
