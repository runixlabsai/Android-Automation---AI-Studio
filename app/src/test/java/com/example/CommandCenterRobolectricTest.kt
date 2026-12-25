package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiProviderKeyStore
import com.example.data.BackupAutomationStore
import com.example.data.DevWorkspaceStore
import com.example.data.McpClient
import com.example.data.McpRegistryStore
import com.example.data.ServerConfigStore
import com.example.domain.BiometricGate
import com.example.domain.IncidentBundleHelper
import com.example.domain.NetworkAndUsbDetector
import com.example.domain.SemanticRagEngine
import com.example.model.AiProvider
import com.example.model.BackupAutomationSettings
import com.example.model.BackupSchedule
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.model.ChatThread
import com.example.model.DevSystemCategory
import com.example.model.DevSystemPreset
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.McpAuthType
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpToolDescriptor
import com.example.model.PromptTemplate
import com.example.model.SecurityClearance
import com.example.model.ServerProfile
import com.example.model.VaultNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommandCenterRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BiometricGate.clearUnlockWindow()
    }

    @Test
    fun mcpRegistry_loadsBuiltInTools_andRoundTripsManifestWithoutSecrets() {
        val store = McpRegistryStore(context)
        val builtIns = store.loadComponents("http://100.64.0.10:3000")
        assertTrue(builtIns.isNotEmpty())
        val serverCommander = builtIns.first()
        assertEquals(9, serverCommander.tools.size)

        val custom = McpComponent(
            id = "custom_gh",
            name = "GitHub Bridge",
            description = "PR status connector",
            type = McpComponentType.MCP_SERVER,
            endpointUrl = "https://example.ts.net/mcp",
            authType = McpAuthType.BEARER,
            enabled = true,
            tools = listOf(McpToolDescriptor("list_prs", "List open pull requests"))
        )
        store.saveAuthSecret(custom.id, "super-secret-value-do-not-export")
        val manifestJson = store.exportManifestJson(listOf(serverCommander, custom))
        assertFalse(manifestJson.contains("super-secret-value-do-not-export"))

        val imported = store.importManifestJson(manifestJson)
        assertTrue(imported.isSuccess)
        assertEquals(2, imported.getOrThrow().size)
    }

    @Test
    fun mcpClient_validateEndpointUrl_acceptsHttpHttps_andRejectsUnsupportedSchemes() {
        assertEquals("https://mcp.example.com/rpc", McpClient.validateEndpointUrl(" https://mcp.example.com/rpc "))
        assertEquals("http://100.64.0.12:3000/mcp", McpClient.validateEndpointUrl("http://100.64.0.12:3000/mcp"))
        val bad = runCatching { McpClient.validateEndpointUrl("file:///etc/passwd") }
        assertTrue(bad.isFailure)
    }

    @Test
    fun devWorkspaceStore_providesCodexZedVercel_andSupportsCrud() {
        val store = DevWorkspaceStore(context)
        val defaults = store.loadSystems()
        assertTrue(defaults.any { it.name.contains("Codex", ignoreCase = true) })
        assertTrue(defaults.any { it.name.contains("Zed", ignoreCase = true) })
        assertTrue(defaults.any { it.name.contains("Vercel", ignoreCase = true) })

        val added = DevSystemPreset(
            id = "custom_ide_1",
            name = "Custom Remote IDE",
            category = DevSystemCategory.REMOTE_DESKTOP_IDE,
            description = "Test remote workspace",
            cliTemplate = "ssh dev@{host}",
            launchUrlTemplate = "https://{host}/ide",
            supportsPrompt = false,
            builtIn = false
        )
        store.saveSystems(defaults + added)
        val reloaded = store.loadSystems()
        assertTrue(reloaded.any { it.id == "custom_ide_1" })

        val reset = store.resetToDefaults()
        assertFalse(reset.any { it.id == "custom_ide_1" })
    }

    @Test
    fun serverConfigStore_persistsMultipleProfiles() {
        val store = ServerConfigStore(context)
        val profiles = listOf(
            ServerProfile("p1", "Home Rig", "100.64.0.1", 3000),
            ServerProfile("p2", "Cloud VM", "100.64.0.2", 3443)
        )
        store.saveProfiles(profiles)
        store.saveActiveProfileId("p2")

        assertEquals(2, store.loadProfiles().size)
        assertEquals("p2", store.loadActiveProfileId())
        assertEquals("Cloud VM", store.loadProfiles()[1].label)
    }

    @Test
    fun aiProviderKeyStore_tracksTelemetryThreadsAndPrompts() {
        val store = AiProviderKeyStore(context)
        store.recordUsage(AiProvider.CLAUDE, latencyMs = 240L, estimatedTokens = 180L, isError = false)
        val stats = store.loadUsageStats()[AiProvider.CLAUDE]
        assertNotNull(stats)
        assertEquals(1, stats?.requests)
        assertEquals(180L, stats?.estimatedTokens)

        store.saveThreads(listOf(ChatThread("t1", "Incident Triage"), ChatThread("t2", "Refactor Notes")))
        assertEquals(2, store.loadThreads().size)

        store.savePrompts(listOf(PromptTemplate("pr1", "Quick Audit", "Audit this config safely.")))
        assertEquals(1, store.loadPrompts().size)
    }

    @Test
    fun semanticRagEngine_ranksNotes_extractsWikiLinks_andDetectsConflicts() {
        val notes = listOf(
            VaultNote(
                id = "n1",
                ownerId = "u1",
                title = "Tailscale Gateway Policy",
                body = "Gateway port is 3000. Linked to [[Zero-Trust Router]] and [[Tailscale Gateway]].",
                tags = listOf("tailscale", "gateway"),
                departmentCode = "OPS",
                securityClearance = SecurityClearance.STANDARD.wireValue
            ),
            VaultNote(
                id = "n2",
                ownerId = "u1",
                title = "Tailscale Gateway Policy",
                body = "Gateway port is 8443 for staging override.",
                tags = listOf("tailscale"),
                departmentCode = "SEC",
                securityClearance = SecurityClearance.RESTRICTED.wireValue
            ),
            VaultNote(
                id = "n3",
                ownerId = "u1",
                title = "Grocery List",
                body = "Apples, coffee beans, oat milk.",
                tags = listOf("personal"),
                departmentCode = "GEN",
                securityClearance = SecurityClearance.STANDARD.wireValue
            )
        )
        val nodes = listOf(
            GraphNode("g1", "u1", "Zero-Trust Router", "policy", "Enforces Tailscale allowlist", "OPS")
        )

        val result = SemanticRagEngine.retrieve("Tailscale gateway port", notes, nodes, topNotes = 2, topNodes = 1)
        assertTrue(result.matchedNotes.isNotEmpty())
        assertEquals("Tailscale Gateway Policy", result.matchedNotes.first().title)
        assertTrue(result.matchedNodes.any { it.label == "Zero-Trust Router" })

        val wikiLinks = SemanticRagEngine.extractWikiLinks(notes.first().body)
        assertEquals(listOf("Zero-Trust Router", "Tailscale Gateway"), wikiLinks)

        val conflicts = SemanticRagEngine.detectPotentialConflicts(notes)
        assertTrue(conflicts.isNotEmpty())
    }

    @Test
    fun incidentBundleHelper_parsesVaultArchive_andExportsJsonAndSvg() {
        val md = """
            ## Deployment Checklist [OPS/standard]
            Verify backup target before rotating certs.

            ## Incident 42 [SEC/restricted]
            Isolated node 100.64.0.9 after spike.
        """.trimIndent()
        val parsed = IncidentBundleHelper.parseVaultArchiveText(md)
        assertEquals(2, parsed.notes.size)
        assertEquals("Deployment Checklist", parsed.notes[0].title)
        assertEquals("SEC", parsed.notes[1].departmentCode)
        assertEquals(SecurityClearance.RESTRICTED, parsed.notes[1].clearance)

        val nodes = listOf(
            GraphNode("a", "u", "Gateway", "service", "Main ingress", "OPS"),
            GraphNode("b", "u", "Vault", "policy", "Encrypted notes", "SEC")
        )
        val edges = listOf(GraphEdge("e1", "u", "a", "b", "protects"))

        val json = IncidentBundleHelper.exportGraphJson(nodes, edges)
        assertTrue(json.contains("omnichat.knowledge-graph.v2"))
        assertTrue(json.contains("Gateway"))

        val svg = IncidentBundleHelper.exportGraphSvg(nodes, edges)
        assertTrue(svg.contains("<svg"))
        assertTrue(svg.contains("Gateway"))
    }

    @Test
    fun backupAutomationStore_persistsTargetsAndSettings_andFormatBytesWorks() {
        val store = BackupAutomationStore(context)
        val target = BackupTarget(
            id = "bk1",
            label = "USB SSD",
            kind = BackupTargetKind.USB_EXTERNAL,
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3ABackups",
            compressZlib = true,
            maskPii = true
        )
        store.saveTargets(listOf(target))
        store.saveSettings(
            BackupAutomationSettings(
                schedule = BackupSchedule.DAILY,
                wifiOnly = true,
                autoBackupOnUsbAttach = true
            )
        )

        val loadedTargets = store.loadTargets()
        assertEquals(1, loadedTargets.size)
        assertEquals("USB SSD", loadedTargets.first().label)
        assertEquals(BackupTargetKind.USB_EXTERNAL, loadedTargets.first().kind)

        val loadedSettings = store.loadSettings()
        assertEquals(BackupSchedule.DAILY, loadedSettings.schedule)
        assertTrue(loadedSettings.wifiOnly)
        assertTrue(loadedSettings.autoBackupOnUsbAttach)

        assertEquals("512 B", NetworkAndUsbDetector.formatBytes(512L))
        assertTrue(NetworkAndUsbDetector.formatBytes(2_048L).contains("KB"))
        assertTrue(NetworkAndUsbDetector.formatBytes(5L * 1024 * 1024).contains("MB"))
        assertTrue(NetworkAndUsbDetector.formatBytes(3L * 1024 * 1024 * 1024).contains("GB"))

        val bundleJson = BackupAutomationStore.buildBackupBundleJson(
            context = context,
            target = target
        )
        assertTrue(bundleJson.contains("mcpRegistry"))
        assertTrue(bundleJson.contains("devWorkspaces"))
        assertFalse(bundleJson.contains("super-secret-value-do-not-export"))
    }

    @Test
    fun biometricGate_unlockWindowInitiallyFalse() {
        assertFalse(BiometricGate.isWithinUnlockWindow())
    }
}
