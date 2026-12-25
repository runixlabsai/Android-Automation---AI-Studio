package com.example.domain

import com.example.model.DiffKind
import com.example.model.DiffLine
import com.example.model.PatchProblem
import com.example.model.PatchResult
import com.example.model.ReplacementPair

/**
 * Port of exact unique-match replacement rules from api/readEditTextFile2Handler.js
 * and line-context reporting from serverModules/fileEdit.js.
 * No changes are returned when any replacement is missing or ambiguous.
 */
object ExactMatchPatcher {

    fun applyReplacements(originalContent: String, replacements: List<ReplacementPair>): PatchResult {
        if (replacements.isEmpty()) {
            return PatchResult(
                success = false,
                updatedContent = originalContent,
                problems = listOf(PatchProblem(0, "Provide at least one replacement rule.")),
                appliedCount = 0
            )
        }
        if (replacements.size > 50) {
            return PatchResult(
                success = false,
                updatedContent = originalContent,
                problems = listOf(PatchProblem(0, "Maximum of 50 replacements per operation.")),
                appliedCount = 0
            )
        }

        var working = originalContent
        val problems = mutableListOf<PatchProblem>()
        val seenOriginals = mutableSetOf<String>()
        var applied = 0

        replacements.forEachIndexed { index, pair ->
            if (pair.originalText.isEmpty()) {
                problems.add(
                    PatchProblem(index, "Each replacement requires non-empty originalText.")
                )
                return@forEachIndexed
            }
            if (!seenOriginals.add(pair.originalText)) {
                problems.add(
                    PatchProblem(index, "Duplicate originalText rule; combine or make each rule unique.")
                )
                return@forEachIndexed
            }

            val occurrences = findAllOccurrences(working, pair.originalText)
            when {
                occurrences.isEmpty() -> {
                    problems.add(
                        PatchProblem(index, "Original text was not found in the file.")
                    )
                }
                occurrences.size > 1 -> {
                    val contextPreview = occurrences.take(5).mapIndexed { occIdx, startIndex ->
                        val snippet = extractLinesAround(working, startIndex, startIndex + pair.originalText.length)
                        "Occurrence ${occIdx + 1}:\n$snippet"
                    }.joinToString("\n---\n")
                    problems.add(
                        PatchProblem(
                            index = index,
                            message = "Original text occurs ${occurrences.size} times; provide a more specific unique section.",
                            contextLines = contextPreview
                        )
                    )
                }
                else -> {
                    val start = occurrences.first()
                    working = working.substring(0, start) +
                        pair.replacementText +
                        working.substring(start + pair.originalText.length)
                    applied++
                }
            }
        }

        return if (problems.isNotEmpty()) {
            // Atomic behavior: revert to originalContent on any problem
            PatchResult(
                success = false,
                updatedContent = originalContent,
                problems = problems,
                appliedCount = 0
            )
        } else {
            PatchResult(
                success = true,
                updatedContent = working,
                problems = emptyList(),
                appliedCount = applied
            )
        }
    }

    private fun findAllOccurrences(text: String, needle: String): List<Int> {
        val result = mutableListOf<Int>()
        var start = 0
        while (start <= text.length - needle.length) {
            val found = text.indexOf(needle, start)
            if (found < 0) break
            result.add(found)
            start = found + 1
        }
        return result
    }

    private fun extractLinesAround(
        content: String,
        startIndex: Int,
        endIndex: Int,
        surroundingLines: Int = 2
    ): String {
        var lineStart = if (startIndex <= 0) {
            0
        } else {
            val idx = content.lastIndexOf('\n', startIndex - 1)
            if (idx == -1) 0 else idx + 1
        }

        var startCursor = (lineStart - 1).coerceAtLeast(0)
        repeat(surroundingLines) {
            if (startCursor <= 0) return@repeat
            val prev = content.lastIndexOf('\n', startCursor - 1)
            if (prev == -1) {
                lineStart = 0
                startCursor = 0
            } else {
                lineStart = prev + 1
                startCursor = prev
            }
        }

        var lineEnd = content.indexOf('\n', endIndex.coerceAtMost(content.length))
        if (lineEnd == -1) lineEnd = content.length
        repeat(surroundingLines) {
            if (lineEnd >= content.length) return@repeat
            val next = content.indexOf('\n', lineEnd + 1)
            lineEnd = if (next == -1) content.length else next
        }

        val firstLineNumber = content.substring(0, lineStart).count { it == '\n' } + 1
        return content.substring(lineStart, lineEnd)
            .split('\n')
            .mapIndexed { offset, line -> "${firstLineNumber + offset}: $line" }
            .joinToString("\n")
    }

    /**
     * Generates a compact unified-style before/after diff limited to changed regions
     * with 1 line of surrounding context.
     */
    fun computeLineDiff(original: String, updated: String, maxLines: Int = 80): List<DiffLine> {
        if (original == updated) return emptyList()
        val oldLines = original.split('\n')
        val newLines = updated.split('\n')
        var prefix = 0
        while (prefix < oldLines.size && prefix < newLines.size && oldLines[prefix] == newLines[prefix]) {
            prefix++
        }
        var oldEnd = oldLines.size - 1
        var newEnd = newLines.size - 1
        while (oldEnd >= prefix && newEnd >= prefix && oldLines[oldEnd] == newLines[newEnd]) {
            oldEnd--
            newEnd--
        }

        val result = mutableListOf<DiffLine>()
        val contextStart = (prefix - 1).coerceAtLeast(0)
        for (i in contextStart until prefix) {
            result.add(DiffLine(DiffKind.CONTEXT, oldLines[i], i + 1))
        }
        for (i in prefix..oldEnd) {
            if (result.size >= maxLines) break
            result.add(DiffLine(DiffKind.REMOVED, oldLines[i], i + 1))
        }
        for (i in prefix..newEnd) {
            if (result.size >= maxLines) break
            result.add(DiffLine(DiffKind.ADDED, newLines[i], i + 1))
        }
        val suffixStart = oldEnd + 1
        val suffixEnd = (suffixStart + 1).coerceAtMost(oldLines.size)
        for (i in suffixStart until suffixEnd) {
            if (result.size >= maxLines) break
            result.add(DiffLine(DiffKind.CONTEXT, oldLines[i], i + 1))
        }
        return result
    }
}
