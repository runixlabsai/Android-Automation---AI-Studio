package com.example.domain

/**
 * Bounded O(1)-eviction terminal ring buffer that strips ANSI escape sequences upon ingestion
 * and supports instant line/regex filtering and export without unbounded string growth.
 */
class TerminalRingBuffer(
    private val maxLines: Int = DEFAULT_MAX_LINES,
    private val maxChars: Int = DEFAULT_MAX_CHARS
) {
    private val lines = ArrayDeque<String>()
    private var partialLine = StringBuilder()
    private var totalChars = 0

    @Synchronized
    fun append(rawChunk: String) {
        if (rawChunk.isEmpty()) return
        val clean = rawChunk.replace(ANSI_ESCAPE_REGEX, "").replace("\r\n", "\n").replace("\r", "\n")
        for (ch in clean) {
            if (ch == '\n') {
                commitPartialLine()
            } else {
                partialLine.append(ch)
                if (partialLine.length >= 2048) {
                    commitPartialLine()
                }
            }
        }
        trimToBounds()
    }

    @Synchronized
    fun clear() {
        lines.clear()
        partialLine.setLength(0)
        totalChars = 0
    }

    @Synchronized
    fun lineCount(): Int = lines.size + if (partialLine.isNotEmpty()) 1 else 0

    @Synchronized
    fun charCount(): Int = totalChars + partialLine.length

    @Synchronized
    fun snapshotLines(): List<String> {
        if (partialLine.isEmpty()) return lines.toList()
        return ArrayList<String>(lines.size + 1).apply {
            addAll(lines)
            add(partialLine.toString())
        }
    }

    @Synchronized
    fun snapshotText(): String {
        if (lines.isEmpty() && partialLine.isEmpty()) return ""
        val sb = StringBuilder(charCount() + lines.size)
        for (line in lines) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
        }
        if (partialLine.isNotEmpty()) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(partialLine)
        }
        return sb.toString()
    }

    @Synchronized
    fun filterLines(query: String, useRegex: Boolean = false): Pair<List<String>, Boolean> {
        val all = snapshotLines()
        val q = query.trim()
        if (q.isEmpty()) return all to false
        return if (useRegex) {
            val regex = runCatching { Regex(q, RegexOption.IGNORE_CASE) }.getOrNull()
            if (regex == null) {
                emptyList<String>() to true
            } else {
                all.filter { regex.containsMatchIn(it) } to false
            }
        } else {
            all.filter { it.contains(q, ignoreCase = true) } to false
        }
    }

    private fun commitPartialLine() {
        val line = partialLine.toString()
        partialLine.setLength(0)
        lines.addLast(line)
        totalChars += line.length
    }

    private fun trimToBounds() {
        while (lines.isNotEmpty() && (lineCount() > maxLines || totalChars + partialLine.length > maxChars)) {
            val removed = lines.removeFirst()
            totalChars = (totalChars - removed.length).coerceAtLeast(0)
        }
    }

    companion object {
        const val DEFAULT_MAX_LINES = 350
        const val DEFAULT_MAX_CHARS = 64_000
        val ANSI_ESCAPE_REGEX = Regex("""\u001B\[[0-9;]*[A-Za-z]""")
    }
}
