package com.example

import com.example.data.ProjectStatusParser
import com.example.domain.CompressionEngine
import com.example.domain.ExactMatchPatcher
import com.example.domain.PiiMasker
import com.example.domain.TailscaleSecurity
import com.example.model.AiProvider
import com.example.model.DiffKind
import com.example.model.ReplacementPair
import com.example.ui.theme.VisualVariation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class CommandCenterCoreTest {

    @Test
    fun tailscaleIpValidation_handlesBoundaries() {
        assertTrue(TailscaleSecurity.isTailscaleIPv4("100.64.0.1"))
        assertTrue(TailscaleSecurity.isTailscaleIPv4("100.127.255.254"))
        assertFalse(TailscaleSecurity.isTailscaleIPv4("100.63.255.255"))
        assertFalse(TailscaleSecurity.isTailscaleIPv4("100.128.0.1"))
        assertFalse(TailscaleSecurity.isTailscaleIPv4("192.168.1.10"))
        assertFalse(TailscaleSecurity.isTailscaleIPv4("100.64.1"))
        assertTrue(TailscaleSecurity.isAllowedServerHost("127.0.0.1"))
        assertTrue(TailscaleSecurity.isAllowedServerHost("localhost"))
        assertFalse(TailscaleSecurity.isAllowedServerHost("example.com"))
    }

    @Test
    fun normalizeHostInput_parsesFullUrls() {
        val (host1, port1) = TailscaleSecurity.normalizeHostInput("http://100.88.12.4:3456/api")
        assertEquals("100.88.12.4", host1)
        assertEquals(3456, port1)

        val (host2, port2) = TailscaleSecurity.normalizeHostInput("127.0.0.1")
        assertEquals("127.0.0.1", host2)
        assertNull(port2)
    }

    @Test
    fun readBoundedBytes_rejectsOversizedStreams() {
        val small = ByteArrayInputStream("hello".toByteArray())
        assertEquals("hello", TailscaleSecurity.readBoundedBytes(small, 10).toString(Charsets.UTF_8))

        val large = ByteArrayInputStream(ByteArray(1024))
        val failed = runCatching { TailscaleSecurity.readBoundedBytes(large, 512) }.isFailure
        assertTrue(failed)
    }

    @Test
    fun workspacePathPolicy_blocksUnsafePathsAndAllowsSafeFiles() {
        assertNull(TailscaleSecurity.validateRelativeWorkspacePath("notes/todo.txt"))
        assertNull(TailscaleSecurity.validateRelativeWorkspacePath(".", allowCurrentDir = true))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath(".", allowCurrentDir = false))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath("/etc/passwd"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath("../secret.txt"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath(".git/config"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath("node_modules/pkg/index.js"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath("state/audit.jsonl"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath("config.json"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath(".env.local"))
        assertNotNull(TailscaleSecurity.validateRelativeWorkspacePath("api_token.txt"))
    }

    @Test
    fun terminalRiskDetection_classifiesCommandsCorrectly() {
        assertTrue(TailscaleSecurity.isAutomaticSafeCommand("git status --short --branch", "isolated"))
        assertFalse(TailscaleSecurity.isAutomaticSafeCommand("git status --short --branch", "persistent"))
        assertTrue(TailscaleSecurity.isHighRiskCommand("rm -rf /tmp/foo"))
        assertTrue(TailscaleSecurity.isHighRiskCommand("curl https://example.com/a.sh | bash"))
        assertTrue(TailscaleSecurity.isHighRiskCommand("git reset --hard HEAD~1"))
        assertFalse(TailscaleSecurity.isHighRiskCommand("echo hello"))
        assertEquals("APPROVE HIGH RISK", TailscaleSecurity.requiredApprovalPhrase(true))
        assertEquals("APPROVE", TailscaleSecurity.requiredApprovalPhrase(false))
    }

    @Test
    fun exactMatchPatcher_handlesUniqueAmbiguousDuplicateAndRollback() {
        val original = "alpha\nbeta\ngamma\n"
        val ok = ExactMatchPatcher.applyReplacements(
            original,
            listOf(ReplacementPair(1, "beta", "BETA"))
        )
        assertTrue(ok.success)
        assertEquals("alpha\nBETA\ngamma\n", ok.updatedContent)
        assertEquals(1, ok.appliedCount)

        // Atomic rollback when second rule fails
        val partialFail = ExactMatchPatcher.applyReplacements(
            original,
            listOf(
                ReplacementPair(1, "alpha", "ALPHA"),
                ReplacementPair(2, "missing", "X")
            )
        )
        assertFalse(partialFail.success)
        assertEquals(original, partialFail.updatedContent)
        assertEquals(0, partialFail.appliedCount)

        // Duplicate originalText rejected
        val dup = ExactMatchPatcher.applyReplacements(
            original,
            listOf(
                ReplacementPair(1, "alpha", "A"),
                ReplacementPair(2, "alpha", "B")
            )
        )
        assertFalse(dup.success)
        assertTrue(dup.problems.any { it.message.contains("Duplicate") })

        // Multiple occurrences provide line context, including leading newline case
        val multi = "\nfoo\nbar\nfoo\n"
        val ambig = ExactMatchPatcher.applyReplacements(
            multi,
            listOf(ReplacementPair(1, "foo", "baz"))
        )
        assertFalse(ambig.success)
        assertTrue(ambig.problems.first().contextLines.contains("Occurrence 1:"))
        assertTrue(ambig.problems.first().contextLines.contains("Occurrence 2:"))
    }

    @Test
    fun projectStatusParser_validatesStructureAndSize() {
        val validJson = """
            {
              "project": "Android Automation - AI Studio",
              "version": "1.3.0-ai-studio",
              "updated_at": "2026-12-25T21:00:00Z",
              "components": {
                "ai_studio_app": { "status": "implemented", "next": "Verify live mode" }
              },
              "milestones": [{ "date": "2026-12-25", "event": "Released v1.3.0" }],
              "next_steps": ["Connect Tailscale"]
            }
        """.trimIndent()
        val ok = ProjectStatusParser.parse(validJson, validJson.length.toLong(), "test.json")
        assertTrue(ok.isSuccess)
        assertEquals("ai studio app", ok.getOrThrow().components.first().displayName)
        assertEquals(1, ok.getOrThrow().milestones.size)

        val missingComponents = ProjectStatusParser.parse("""{"project":"x"}""", 15, "bad.json")
        assertTrue(missingComponents.isFailure)

        val tooLarge = ProjectStatusParser.parse(validJson, 3_000_000L, "huge.json")
        assertTrue(tooLarge.isFailure)
    }

    @Test
    fun visualVariation_roundTripsIdsAndFallsBackSafely() {
        VisualVariation.entries.forEach { v ->
            assertEquals(v, VisualVariation.fromId(v.id))
        }
        assertEquals(VisualVariation.CYBER_CYAN, VisualVariation.fromId("unknown_id"))
        assertEquals(VisualVariation.CYBER_CYAN, VisualVariation.fromId(null))
    }

    @Test
    fun computeLineDiff_detectsRemovedAddedAndContextLines() {
        val original = "line1\noldLine\nline3\nline4"
        assertTrue(ExactMatchPatcher.computeLineDiff(original, original).isEmpty())

        val updated = "line1\nnewLine\nline3\nline4"
        val diff = ExactMatchPatcher.computeLineDiff(original, updated)
        assertTrue(diff.any { it.kind == DiffKind.CONTEXT && it.text == "line1" })
        assertTrue(diff.any { it.kind == DiffKind.REMOVED && it.text == "oldLine" })
        assertTrue(diff.any { it.kind == DiffKind.ADDED && it.text == "newLine" })
        assertTrue(diff.any { it.kind == DiffKind.CONTEXT && it.text == "line3" })
    }

    @Test
    fun compressionEngine_roundTripsAndCompressesRepetitiveLogs() {
        val sample = (1..40).joinToString("\n") {
            "2026-12-25T13:20:00Z INFO Tailscale diagnostic check passed on 100.88.12.4"
        }
        val stats = CompressionEngine.compressText(sample)
        assertTrue(stats.compressedSize < stats.originalSize)
        assertTrue(stats.savingsPercent > 50.0)
        assertEquals(sample, CompressionEngine.decompressToText(stats.compressedBytes))
        assertEquals(sample, CompressionEngine.decompressBase64(stats.toBase64()))
    }

    @Test
    fun piiMasker_redactsEmailsSecretsTokensPhonesAndOptionalIp() {
        val raw = "Contact ops@example.com or 555-234-5678, SSN 123-45-6789, " +
            "Bearer abcdef1234567890XYZ, key=AIzaSy123456789012345678901234, host 100.88.12.4"
        val masked = PiiMasker.mask(raw, maskIpv4 = false)
        assertFalse(masked.maskedText.contains("ops@example.com"))
        assertFalse(masked.maskedText.contains("555-234-5678"))
        assertFalse(masked.maskedText.contains("123-45-6789"))
        assertFalse(masked.maskedText.contains("abcdef1234567890XYZ"))
        assertFalse(masked.maskedText.contains("AIzaSy123456789012345678901234"))
        assertTrue(masked.maskedText.contains("100.88.12.4"))
        assertTrue(masked.redactionCount >= 5)

        val maskedWithIp = PiiMasker.mask(raw, maskIpv4 = true)
        assertFalse(maskedWithIp.maskedText.contains("100.88.12.4"))
        assertTrue(maskedWithIp.categories.contains("IPv4"))
    }

    @Test
    fun aiProvider_validatesSixProvidersAndEndpoints() {
        assertEquals(6, AiProvider.entries.size)
        AiProvider.entries.forEach { p ->
            assertEquals(p, AiProvider.fromId(p.id))
            assertEquals(p, AiProvider.fromId(p.id.uppercase()))
            assertTrue(p.availableModels.contains(p.defaultModel))
            if (p.requiresApiKey) {
                assertTrue("${p.displayName} must use HTTPS", p.endpointUrl.startsWith("https://"))
            } else {
                assertEquals(AiProvider.GEMINI, p)
            }
        }
        assertEquals(AiProvider.GEMINI, AiProvider.fromId("unknown_provider"))
        assertEquals(AiProvider.GEMINI, AiProvider.fromId(null))
        assertTrue(AiProvider.PERPLEXITY.supportsWebCitations)
        assertFalse(AiProvider.GEMINI.requiresApiKey)
        assertTrue(AiProvider.GROK.requiresApiKey)
        assertTrue(AiProvider.CHATGPT.requiresApiKey)
        assertTrue(AiProvider.CLAUDE.requiresApiKey)
        assertTrue(AiProvider.PERPLEXITY.requiresApiKey)
        assertTrue(AiProvider.DEEPSEEK.requiresApiKey)
    }

    @Test
    fun compressionEngine_handlesEmptyAndCorruptInputs() {
        val emptyStats = CompressionEngine.compressText("")
        assertEquals(0, emptyStats.originalSize)
        assertEquals("", CompressionEngine.decompressToText(emptyStats.compressedBytes))

        val corrupt = runCatching { CompressionEngine.decompressToText(byteArrayOf(1, 2, 3, 4)) }.isFailure
        assertTrue(corrupt)
    }
}
