package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiProviderKeyStore
import com.example.data.BackupAutomationStore
import com.example.data.DevWorkspaceStore
import com.example.data.KeystoreCipher
import com.example.data.McpClient
import com.example.data.McpRegistryStore
import com.example.data.MultiProviderAiClient
import com.example.data.ServerConfigStore
import com.example.data.maskEmailForLog
import com.example.domain.ApprovalSignature
import com.example.domain.BiometricGate
import com.example.domain.CompressionEngine
import com.example.domain.CryptoSecurityHelper
import com.example.domain.IncidentBundleHelper
import com.example.domain.NetworkAndUsbDetector
import com.example.domain.SemanticRagEngine
import com.example.domain.ServiceDiscoveryHelper
import com.example.domain.TailscaleSecurity
import com.example.model.AiProvider
import com.example.model.AllowlistedCommand
import com.example.model.AuditEntry
import com.example.model.BackupAutomationSettings
import com.example.model.BackupRunLog
import com.example.model.BackupSchedule
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.ui.CommandCenterViewModel
import com.example.model.ChatThread
import com.example.model.CyberSecCategory
import com.example.model.CyberSecMcpTemplates
import com.example.model.DefaultPlaybooks
import com.example.model.DevSystemBuiltIns
import com.example.model.DevSystemCategory
import com.example.model.DevSystemPreset
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.McpAuthType
import com.example.model.McpBuiltIns
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.McpToolDescriptor
import com.example.model.PromptTemplate
import com.example.model.ScenarioCommandScripts
import com.example.model.ScenarioDomain
import com.example.model.ScenarioPlaybooksCatalog
import com.example.model.SecurityClearance
import com.example.model.ServerProfile
import com.example.model.VaultNote
import com.example.model.WorkflowCondition
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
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
            endpointUrl = "https://example.ts.net/mcp",
            componentType = McpComponentType.MCP_SERVER,
            authType = McpAuthType.BEARER_KEYSTORE,
            enabled = true,
            tools = listOf(
                McpToolDescriptor(
                    name = "list_prs",
                    description = "List open pull requests",
                    sourceComponentId = "custom_gh",
                    sourceComponentName = "GitHub Bridge"
                )
            )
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
            vendor = "Internal",
            category = DevSystemCategory.REMOTE_DESKTOP_IDE,
            description = "Test remote workspace",
            launchUrl = "https://{host}/ide",
            commandTemplate = "ssh dev@{host}",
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
        assertEquals(1, stats?.calls)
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
                userId = "u1",
                title = "Tailscale Gateway Policy",
                body = "Always enable port 3000 for Tailscale gateway. Linked to [[Zero-Trust Router]] and [[Tailscale Gateway]].",
                tags = listOf("tailscale", "gateway"),
                departmentCode = "OPS",
                securityClearance = SecurityClearance.STANDARD.wireValue
            ),
            VaultNote(
                id = "n2",
                userId = "u1",
                title = "Tailscale Gateway Policy",
                body = "Never enable port 3000 for staging Tailscale gateway; disable external ingress.",
                tags = listOf("tailscale"),
                departmentCode = "SEC",
                securityClearance = SecurityClearance.RESTRICTED.wireValue
            ),
            VaultNote(
                id = "n3",
                userId = "u1",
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
        assertTrue(result.notes.isNotEmpty())
        assertEquals("Tailscale Gateway Policy", result.notes.first().title)
        assertTrue(result.nodes.any { it.label == "Zero-Trust Router" })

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

    @Test
    fun cryptoSecurityHelper_scansSecrets_verifiesAuditChain_andSignsApprovals() {
        val cleanFindings = CryptoSecurityHelper.scanForSecrets("Check git status and disk usage cleanly.")
        assertTrue(cleanFindings.isEmpty())

        val secretFindings = CryptoSecurityHelper.scanForSecrets(
            "Use ghp_AbCdEfGhIjKlMnOpQrStUvWxYz123456 with Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"
        )
        assertTrue(secretFindings.size >= 2)
        assertFalse(secretFindings.any { it.preview.contains("GhIjKlMnOpQrStUvWxYz") })

        val entries = listOf(
            AuditEntry("10:02:00", "approved", "git status [sig:abc]"),
            AuditEntry("10:01:00", "queued", "git status")
        )
        val chain1 = CryptoSecurityHelper.verifyAndSummarizeAuditChain(entries)
        val chain2 = CryptoSecurityHelper.verifyAndSummarizeAuditChain(entries)
        assertTrue(chain1.verified)
        assertEquals(2, chain1.entryCount)
        assertEquals(chain1.headHashShort, chain2.headHashShort)

        val sig = CryptoSecurityHelper.signApprovalPayload("approve|job_1|git status")
        assertTrue(sig.signatureB64.isNotBlank())
        assertTrue(sig.keyFingerprint.isNotBlank())
    }

    @Test
    fun backupAutomationStore_restoresJsonAndZlibBundles_andPreservesSecretsAndRetention() {
        val cfgStore = ServerConfigStore(context)
        cfgStore.saveProfiles(
            listOf(ServerProfile("p_secret", "Prod Rig", "100.64.0.99", 3000, "auth-keep", "appr-keep"))
        )
        val mcpStore = McpRegistryStore(context)
        mcpStore.saveComponents(
            listOf(
                McpComponent(
                    id = "mcp_bk",
                    name = "Backup Echo MCP",
                    description = "Echo tool",
                    endpointUrl = "https://echo.ts.net/mcp",
                    componentType = McpComponentType.MCP_SERVER,
                    authType = McpAuthType.NONE,
                    enabled = true,
                    tools = listOf(
                        McpToolDescriptor(
                            name = "ping",
                            description = "Ping endpoint",
                            sourceComponentId = "mcp_bk",
                            sourceComponentName = "Backup Echo MCP"
                        )
                    )
                )
            )
        )
        val devStore = DevWorkspaceStore(context)
        val customDev = DevSystemPreset(
            id = "dev_restore_test",
            name = "Restore IDE",
            vendor = "Local",
            category = DevSystemCategory.WEB_IDE,
            description = "Test",
            launchUrl = "https://ide.local",
            commandTemplate = "code-server",
            builtIn = false
        )
        devStore.saveSystems(devStore.loadSystems() + customDev)

        val backupStore = BackupAutomationStore(context)
        backupStore.saveSettings(BackupAutomationSettings(schedule = BackupSchedule.WEEKLY, retentionCount = 10))
        assertEquals(10, backupStore.loadSettings().retentionCount)

        val target = BackupTarget(
            id = "bk_restore",
            label = "Restore Target",
            kind = BackupTargetKind.CLOUD_FOLDER,
            treeUri = "content://example/tree",
            compressZlib = true,
            maskPii = false
        )
        val bundleJson = BackupAutomationStore.buildBackupBundleJson(
            context = context,
            target = target,
            extraVaultExport = "## Restored Note [OPS/standard]\nBody line"
        )
        assertFalse(bundleJson.contains("auth-keep"))
        assertFalse(bundleJson.contains("appr-keep"))

        // Clear stores before restore, keeping profile secrets intact in cfgStore's existing p_secret
        mcpStore.saveComponents(emptyList())
        devStore.resetToDefaults()

        val compressedBytes = CompressionEngine.compressText(bundleJson).compressedBytes
        val restoredZlib = BackupAutomationStore.restoreBackupBundle(context, compressedBytes)
        assertTrue(restoredZlib.isSuccess)
        val summary = restoredZlib.getOrThrow()
        assertTrue(summary.mcpRestored >= 1)
        assertTrue(summary.devSystemsRestored >= 1)
        assertTrue(summary.profilesRestored >= 1)
        assertTrue(summary.vaultMarkdown.contains("Restored Note"))
        assertEquals("auth-keep", cfgStore.loadProfiles().first { it.id == "p_secret" }.authToken)
        assertTrue(devStore.loadSystems().any { it.id == "dev_restore_test" })

        val restoredJson = BackupAutomationStore.restoreBackupBundle(context, bundleJson.toByteArray(Charsets.UTF_8))
        assertTrue(restoredJson.isSuccess)
    }

    @Test
    fun aiProviderKeyStore_persistsThreadSummaries() {
        val store = AiProviderKeyStore(context)
        store.saveThreadSummary("thread_alpha", "Discussed Tailscale ACL updates and backup retention.")
        val loaded = store.loadThreadSummaries()
        assertEquals("Discussed Tailscale ACL updates and backup retention.", loaded["thread_alpha"])
    }

    @Test
    fun serverConfigStore_persistsConditionalChainedPlaybooks() {
        val store = ServerConfigStore(context)
        val customPlaybook = WorkflowPlaybook(
            id = "pb_chain_1",
            name = "Conditional Triage",
            description = "Tests chained conditions",
            steps = listOf(
                WorkflowStep("st1", WorkflowStepKind.DIAGNOSTIC, "Check Git", "git-status", WorkflowCondition.ALWAYS, ""),
                WorkflowStep(
                    "st2",
                    WorkflowStepKind.AI_ANALYZE,
                    "Triage Match",
                    "Review: {{prev_output}}",
                    WorkflowCondition.ON_PATTERN_MATCH,
                    "modified"
                ),
                WorkflowStep("st3", WorkflowStepKind.RUN_BACKUP, "Backup After", "", WorkflowCondition.ON_ERROR_OR_NON_ZERO, ""),
                WorkflowStep("st4", WorkflowStepKind.APPLY_PATCH_PREVIEW, "Stage Patch", "{{prev_output}}", WorkflowCondition.ON_NON_EMPTY, "")
            )
        )
        store.savePlaybooks(listOf(customPlaybook))
        val reloaded = store.loadPlaybooks()
        assertEquals(1, reloaded.size)
        val steps = reloaded.first().steps
        assertEquals(WorkflowCondition.ON_PATTERN_MATCH, steps[1].condition)
        assertEquals("modified", steps[1].matchPattern)
        assertEquals(WorkflowStepKind.RUN_BACKUP, steps[2].kind)
        assertEquals(WorkflowStepKind.APPLY_PATCH_PREVIEW, steps[3].kind)
    }

    @Test
    fun serviceDiscoveryHelper_tcpProbeHandlesClosedPortSafely() {
        assertFalse(ServiceDiscoveryHelper.isTcpReachable("127.0.0.1", 59997, timeoutMs = 150))
    }

    @Test
    fun cyberSecTemplates_coverAll12ToolsetsWithStrictReadOnlySeparationAndIdempotentMerge() {
        val specs = CyberSecMcpTemplates.allSpecs()
        assertEquals(12, specs.size)
        assertEquals(CyberSecCategory.entries.toSet(), specs.map { it.category }.toSet())

        val allTools = specs.flatMap { it.component.tools }
        assertFalse(allTools.first { it.name == "expire_device_key" }.isReadOnly)
        assertFalse(allTools.first { it.name == "isolate_agent_host" }.isReadOnly)
        assertTrue(allTools.first { it.name == "scan_repo" }.isReadOnly)
        assertTrue(allTools.first { it.name == "query_package_cve" }.isReadOnly)
        assertTrue(allTools.first { it.name == "run_lynis_audit" }.isReadOnly)

        val store = McpRegistryStore(context)
        val initial = store.loadComponents("http://100.64.0.10:3000")
        assertTrue(initial.size >= 13)

        val customized = initial.map {
            if (it.id == "sec_semgrep") it.copy(endpointUrl = "https://semgrep.ts.net/mcp", enabled = true) else it
        }.filterNot { it.id == "sec_kubescape" }
        val (merged, addedCount) = store.mergeSecOpsTemplates(customized)
        assertEquals(1, addedCount)
        assertEquals("https://semgrep.ts.net/mcp", merged.first { it.id == "sec_semgrep" }.endpointUrl)
        assertTrue(merged.any { it.id == "sec_kubescape" })

        val resolvedVt = McpClient.resolveRestTargetUrl(
            baseUrl = "https://www.virustotal.com/api/v3",
            relativePath = "/files/{hash}",
            httpMethod = "GET",
            args = org.json.JSONObject().put("hash", "abc123").put("relationships", "comments")
        )
        assertEquals("https://www.virustotal.com/api/v3/files/abc123?relationships=comments", resolvedVt)

        val devDefaults = DevSystemBuiltIns.defaults()
        val secClis = devDefaults.filter { it.category == DevSystemCategory.SEC_AUDIT }
        assertEquals(8, secClis.size)
        assertTrue(secClis.any { it.id == "sec_cli_semgrep" })
        assertTrue(secClis.any { it.id == "sec_cli_lynis" })

        val playbooks = DefaultPlaybooks.builtIns()
        assertTrue(playbooks.any { it.id == "pb_appsec_audit" })
        assertTrue(playbooks.any { it.id == "pb_secops_triage" })
    }

    @Test
    fun scenarioLibrary_coversAll11DomainsWithValidDiagnosticsMcpToolsAndScripts() {
        val scenarios = ScenarioPlaybooksCatalog.allScenarios()
        val scripts = ScenarioCommandScripts.allScripts()

        assertEquals(24, scenarios.size)
        assertEquals(52, scripts.size)
        assertEquals(ScenarioDomain.entries.toSet(), scenarios.map { it.domain }.toSet())
        assertEquals(ScenarioDomain.entries.toSet(), scripts.map { it.domain }.toSet())
        assertEquals(scenarios.size, scenarios.map { it.playbook.id }.distinct().size)
        assertEquals(scripts.size, scripts.map { it.id }.distinct().size)

        val knownDiagWire = AllowlistedCommand.entries.map { it.wireName }.toSet()
        val allComponents = listOf(McpBuiltIns.createServerCommanderComponent("http://100.64.0.10:3000")) +
            CyberSecMcpTemplates.allDefaultComponents()
        val componentById = allComponents.associateBy { it.id }

        scenarios.forEach { entry ->
            assertTrue("${entry.playbook.id} must have steps", entry.playbook.steps.isNotEmpty())
            entry.playbook.steps.forEach { step ->
                if (step.kind == WorkflowStepKind.DIAGNOSTIC) {
                    assertTrue(
                        "Unknown diagnostic '${step.parameter}' in ${entry.playbook.id}",
                        step.parameter in knownDiagWire
                    )
                }
                if (step.kind == WorkflowStepKind.MCP_TOOL) {
                    val toolSpec = step.parameter.substringBefore('|').trim()
                    val compId = toolSpec.substringBefore('/')
                    val toolName = toolSpec.substringAfter('/')
                    val comp = componentById[compId]
                    assertNotNull("Unknown MCP component '$compId' in ${entry.playbook.id}", comp)
                    assertTrue(
                        "Unknown MCP tool '$toolName' on '$compId' in ${entry.playbook.id}",
                        comp!!.tools.any { it.name == toolName }
                    )
                }
            }
        }

        scripts.forEach { s ->
            assertTrue(s.command.isNotBlank())
            assertTrue(s.command.length <= TailscaleSecurity.MAX_COMMAND_LENGTH)
            assertTrue(s.mode == "isolated" || s.mode == "interactive")
        }
    }

    @Test
    fun mcpResolveRestTargetUrl_blocksTraversalAndAuthorityEscape() {
        val base = "https://api.example.com/v3"

        // Traversal via ".." path segment must fail
        assertTrue(
            runCatching {
                McpClient.resolveRestTargetUrl(base, "/files/../../admin", "GET", org.json.JSONObject())
            }.isFailure
        )

        // Authority / scheme override via "@" or "https://" must fail
        assertTrue(
            runCatching {
                McpClient.resolveRestTargetUrl(base, "https://evil.example.org/steal", "GET", org.json.JSONObject())
            }.isFailure
        )
        assertTrue(
            runCatching {
                McpClient.resolveRestTargetUrl(base, "@evil.example.org/steal", "GET", org.json.JSONObject())
            }.isFailure
        )

        // Embedded credentials in base URL must fail
        assertTrue(
            runCatching {
                McpClient.validateEndpointUrl("https://user:secret@api.example.com/v3")
            }.isFailure
        )

        // Valid relative path resolves cleanly within base path
        val ok = McpClient.resolveRestTargetUrl(base, "/reports/daily", "GET", org.json.JSONObject().put("limit", 10))
        assertEquals("https://api.example.com/v3/reports/daily?limit=10", ok)
    }

    @Test
    fun cryptoSecurityHelper_enforcesEcdsaAndRejectsUnkeyedFallback() {
        val payload = "approve:job-991:ls -la"
        val signed = CryptoSecurityHelper.signApprovalPayload(payload)
        assertEquals("ECDSA-P256-SHA256", signed.algorithm)
        assertTrue(CryptoSecurityHelper.verifySignature(payload, signed))
        assertFalse(CryptoSecurityHelper.verifySignature("approve:job-991:rm -rf /", signed))

        // Spoofed unkeyed digest fallback must be strictly rejected
        val forged = ApprovalSignature(
            algorithm = "SHA256-DIGEST-FALLBACK",
            signatureB64 = java.util.Base64.getEncoder().encodeToString(
                CryptoSecurityHelper.sha256Hex(payload).toByteArray(Charsets.UTF_8)
            ),
            keyFingerprint = "sha256-digest"
        )
        assertFalse(CryptoSecurityHelper.verifySignature(payload, forged))
    }

    @Test
    fun keystoreCipher_encryptsAndRoundTripsWithoutPlaintextLeak() {
        val secret = "sk-test-token-value-987654"
        val encrypted = KeystoreCipher.encrypt(secret)
        assertTrue(KeystoreCipher.isEncrypted(encrypted))
        assertFalse(encrypted.contains(secret))
        assertEquals(secret, KeystoreCipher.decrypt(encrypted))
    }

    @Test
    fun firestoreErrorHandler_masksEmailBeforeLogging() {
        assertEquals("al***@example.com", maskEmailForLog("alice.smith@example.com"))
        assertEquals("a***@corp.net", maskEmailForLog("a@corp.net"))
        assertEquals("***", maskEmailForLog("not-an-email"))
        assertEquals(null, maskEmailForLog("   "))
    }

    @Test
    fun stores_serializeConcurrentUsageAndBackupHistoryWrites() {
        val aiStore = AiProviderKeyStore(context)
        val backupStore = BackupAutomationStore(context)
        val threads = (1..8).map { idx ->
            Thread {
                repeat(10) { iter ->
                    aiStore.recordUsage(AiProvider.GEMINI, latencyMs = 25L, estimatedTokens = 10L, isError = false)
                    backupStore.appendHistory(
                        BackupRunLog(
                            timestamp = "12:00:$idx:$iter",
                            targetLabel = "Target-$idx",
                            fileName = "backup-$idx-$iter.json",
                            sizeBytes = 128L,
                            success = true,
                            message = "OK"
                        )
                    )
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        val stats = aiStore.loadUsageStats()[AiProvider.GEMINI]!!
        assertEquals(80, stats.calls)
        assertEquals(800L, stats.estimatedTokens)

        // History is capped at 30 most recent entries without JSON corruption
        val history = backupStore.loadHistory()
        assertEquals(30, history.size)
    }

    @Test
    fun multiProviderAiClient_scalesOversizedVisionBitmapToCeiling() {
        val oversized = Bitmap.createBitmap(3072, 1536, Bitmap.Config.ARGB_8888)
        val scaled = MultiProviderAiClient.scaleBitmapIfNeeded(oversized)
        assertEquals(1536, scaled.width)
        assertEquals(768, scaled.height)

        val withinLimit = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val untouched = MultiProviderAiClient.scaleBitmapIfNeeded(withinLimit)
        assertTrue(untouched === withinLimit)

        oversized.recycle()
        if (scaled !== oversized) scaled.recycle()
        withinLimit.recycle()
    }

    @Test
    fun commandCenterViewModel_nfcExplicitDirectiveNotOverwrittenByCatchAllRule() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CommandCenterViewModel(app)
        vm.simulateNfcTag("DE:AD:BE:EF", "playbook:sc_appsec_sast_secrets_gate")
        assertEquals("sc_appsec_sast_secrets_gate", vm.uiState.value.pendingAutoPlaybookId)
    }

    @Test
    fun semanticRagEngine_matchesSynonymsAndInvalidatesCacheOnContentChange() {
        val notesV1 = listOf(
            VaultNote(
                id = "syn_1",
                userId = "u1",
                title = "Network Diagnostics",
                body = "Investigate elevated Tailscale latency spikes across exit nodes.",
                tags = listOf("ops"),
                departmentCode = "OPS",
                securityClearance = SecurityClearance.STANDARD.wireValue
            ),
            VaultNote(
                id = "syn_2",
                userId = "u1",
                title = "Lunch Menu",
                body = "Sandwiches, soup, and green tea.",
                tags = listOf("misc"),
                departmentCode = "GEN",
                securityClearance = SecurityClearance.STANDARD.wireValue
            )
        )
        val synResult = SemanticRagEngine.retrieve("tailnet rtt slow", notesV1, emptyList(), topNotes = 2)
        assertTrue("Expected synonym cluster hit for 'tailnet rtt slow'", synResult.notes.isNotEmpty())
        assertEquals("Network Diagnostics", synResult.notes.first().title)

        // Mutated note content with same list size must invalidate cached index
        val notesV2 = listOf(
            notesV1[0],
            notesV1[1].copy(
                title = "Backup Recovery",
                body = "Encrypted USB archive snapshot restore checklist."
            )
        )
        val afterUpdate = SemanticRagEngine.retrieve("encrypted snapshot restore", notesV2, emptyList(), topNotes = 2)
        assertTrue(afterUpdate.notes.any { it.title == "Backup Recovery" })
    }

    @Test
    fun multiAgentOrchestrator_runsParallelMultiHopReadOnlyMcpAndStopsRepeatLoops() = kotlinx.coroutines.runBlocking {
        val comp = McpComponent(
            id = "sec_obs",
            name = "Obs MCP",
            description = "Read-only observer",
            endpointUrl = "https://obs.ts.net/mcp",
            componentType = McpComponentType.MCP_SERVER,
            authType = McpAuthType.NONE,
            enabled = true,
            tools = listOf(
                McpToolDescriptor("list_alerts", "List alerts", "{}", "sec_obs", "Obs MCP", isReadOnly = true),
                McpToolDescriptor("host_status", "Host status", "{}", "sec_obs", "Obs MCP", isReadOnly = true),
                McpToolDescriptor("get_trace", "Trace details", "{}", "sec_obs", "Obs MCP", isReadOnly = true)
            )
        )
        val orchestrator = com.example.domain.MultiAgentOrchestrator(kotlinx.coroutines.Dispatchers.Default)
        val task = com.example.model.SwarmTaskSpec(
            id = "w1",
            title = "Observer",
            agentName = "SecOps Worker",
            preferredProvider = AiProvider.GEMINI,
            systemInstruction = "Check observability state.",
            subtaskPrompt = "Inspect active alerts and trace.",
            useReadOnlyMcpTools = true
        )
        val invocationLog = java.util.Collections.synchronizedList(mutableListOf<String>())
        var workerTurns = 0

        val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val maxInFlight = java.util.concurrent.atomic.AtomicInteger(0)
        val result = orchestrator.runSwarm(
            goal = "Triage alert spike",
            presetName = "Test",
            tasks = listOf(task),
            enableCriticPass = false,
            ragContext = "",
            mcpComponents = listOf(comp),
            applyPiiMask = false,
            aiExecutor = com.example.domain.MultiAgentOrchestrator.AiTaskExecutor { provider, sysPrompt, _ ->
                if (sysPrompt.contains("Coordinator")) {
                    provider to "Coordinator summary ready."
                } else {
                    workerTurns++
                    when (workerTurns) {
                        1 -> provider to "[[MCP_CALL: sec_obs/list_alerts | {}]]\n[[MCP_CALL: sec_obs/host_status | {}]]"
                        2 -> provider to "[[MCP_CALL: sec_obs/get_trace | {\"id\":\"t-1\"}]]"
                        // Repeat already-executed call: loop guard must skip and stop without re-invoking
                        3 -> provider to "[[MCP_CALL: sec_obs/list_alerts | {}]]"
                        else -> provider to "Final worker findings."
                    }
                }
            },
            mcpInvoker = com.example.domain.MultiAgentOrchestrator.ReadOnlyMcpInvoker { c, tool, _ ->
                val active = inFlight.incrementAndGet()
                maxInFlight.accumulateAndGet(active, ::maxOf)
                if (tool.name == "list_alerts" || tool.name == "host_status") {
                    kotlinx.coroutines.delay(140L)
                }
                inFlight.decrementAndGet()
                invocationLog.add("${c.id}/${tool.name}")
                com.example.model.McpInvocationResult(c.id, tool.name, true, "{\"ok\":true}", 140L, "12:00")
            }
        )

        assertTrue("Expected parallel MCP fan-out (maxInFlight >= 2), got ${maxInFlight.get()}", maxInFlight.get() >= 2)
        assertEquals(listOf("sec_obs/list_alerts", "sec_obs/host_status", "sec_obs/get_trace").toSet(), invocationLog.toSet())
        assertEquals("Duplicate call must not be re-invoked", 3, invocationLog.size)
        assertTrue("Expected 3 worker turns before repeat-loop break, got $workerTurns", workerTurns == 3)
        assertEquals(com.example.model.SwarmWorkerStatus.DONE, result.workers.first().status)
        assertTrue(result.workers.first().toolsUsed.size == 3)
    }

    @Test
    fun mcpRegistry_persistsBoundProfileIdAndResolvesActiveAndPinnedEndpoints() {
        val store = McpRegistryStore(context)
        val p1 = ServerProfile("prof_home", "Home", "100.64.0.10", 3000)
        val p2 = ServerProfile("prof_cloud", "Cloud", "100.64.0.20", 3443)
        val builtIn = McpBuiltIns.createServerCommanderComponent("http://100.64.0.10:3000")
        assertEquals(McpBuiltIns.PROFILE_BIND_ACTIVE, builtIn.boundProfileId)

        val pinned = McpComponent(
            id = "mcp_pinned",
            name = "Pinned Scanner",
            description = "Runs on Cloud box",
            endpointUrl = "http://100.64.0.10:3000/semgrep/mcp",
            componentType = McpComponentType.MCP_SERVER,
            authType = McpAuthType.NONE,
            enabled = true,
            boundProfileId = "prof_cloud"
        )
        val standalone = McpComponent(
            id = "mcp_static",
            name = "External API",
            description = "Static SaaS endpoint",
            endpointUrl = "https://api.example.com/v1",
            componentType = McpComponentType.REST_CONNECTOR,
            authType = McpAuthType.NONE,
            enabled = true,
            boundProfileId = ""
        )

        val serialized = McpRegistryStore.serializeComponents(listOf(builtIn, pinned, standalone))
        val parsed = McpRegistryStore.deserializeComponents(serialized)
        assertEquals(McpBuiltIns.PROFILE_BIND_ACTIVE, parsed.first { it.id == McpBuiltIns.SERVER_COMMANDER_ID }.boundProfileId)
        assertEquals("prof_cloud", parsed.first { it.id == "mcp_pinned" }.boundProfileId)
        assertEquals("", parsed.first { it.id == "mcp_static" }.boundProfileId)

        val resolved = McpRegistryStore.resolveAllEndpoints(
            components = parsed,
            activeServerBaseUrl = "http://100.64.0.10:3000",
            profiles = listOf(p1, p2),
            activeProfileId = "prof_home"
        )
        assertEquals("http://100.64.0.10:3000/mcp", resolved.first { it.id == McpBuiltIns.SERVER_COMMANDER_ID }.endpointUrl)
        assertEquals("http://100.64.0.20:3443/semgrep/mcp", resolved.first { it.id == "mcp_pinned" }.endpointUrl)
        assertEquals("https://api.example.com/v1", resolved.first { it.id == "mcp_static" }.endpointUrl)

        val switched = McpRegistryStore.resolveAllEndpoints(
            components = parsed,
            activeServerBaseUrl = "http://100.64.0.20:3443",
            profiles = listOf(p1, p2),
            activeProfileId = "prof_cloud"
        )
        assertEquals("http://100.64.0.20:3443/mcp", switched.first { it.id == McpBuiltIns.SERVER_COMMANDER_ID }.endpointUrl)
        assertEquals(3, store.importManifestJson(store.exportManifestJson(parsed)).getOrThrow().size)
    }

    @Test
    fun terminalRingBuffer_enforcesBoundsStripsAnsiAndFiltersRegex() {
        val ring = com.example.domain.TerminalRingBuffer(maxLines = 4, maxChars = 120)
        ring.append("\u001B[32mINFO\u001B[0m line-1\r\n")
        ring.append("\u001B[31mERROR\u001B[0m port 5432 timeout\n")
        ring.append("WARN retry attempt 1\n")
        ring.append("INFO line-4\n")
        ring.append("ERROR fatal disk full")

        assertEquals(4, ring.lineCount())
        val text = ring.snapshotText()
        assertFalse(text.contains("\u001B["))
        assertFalse("Oldest line should be evicted", text.contains("line-1"))
        assertTrue(text.contains("ERROR port 5432 timeout"))
        assertTrue(text.contains("ERROR fatal disk full"))

        val (plainMatches, plainInvalid) = ring.filterLines("port 5432", useRegex = false)
        assertFalse(plainInvalid)
        assertEquals(1, plainMatches.size)

        val (regexMatches, regexInvalid) = ring.filterLines("^ERROR\\s+.*(timeout|disk)", useRegex = true)
        assertFalse(regexInvalid)
        assertEquals(2, regexMatches.size)

        val (badMatches, badInvalid) = ring.filterLines("[unclosed", useRegex = true)
        assertTrue(badInvalid)
        assertTrue(badMatches.isEmpty())
    }

    @Test
    fun httpClientPool_retriesTransient429And503WithBackoffAndRecovers() {
        val server = java.net.ServerSocket(0, 10, java.net.InetAddress.getByName("127.0.0.1"))
        val requestCount = java.util.concurrent.atomic.AtomicInteger(0)
        val worker = Thread {
            try {
                while (!server.isClosed) {
                    val socket = server.accept()
                    socket.use { s ->
                        val reader = s.getInputStream().bufferedReader(Charsets.UTF_8)
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) {
                            line = reader.readLine()
                        }
                        val n = requestCount.incrementAndGet()
                        val (status, body) = when (n) {
                            1 -> "429 Too Many Requests" to """{"error":"rate_limited"}"""
                            2 -> "503 Service Unavailable" to """{"error":"overloaded"}"""
                            else -> "200 OK" to """{"ok":true}"""
                        }
                        val resp = buildString {
                            append("HTTP/1.1 $status\r\n")
                            append("Content-Type: application/json\r\n")
                            append("Content-Length: ${body.toByteArray(Charsets.UTF_8).size}\r\n")
                            append("Connection: close\r\n\r\n")
                            append(body)
                        }
                        s.getOutputStream().write(resp.toByteArray(Charsets.UTF_8))
                        s.getOutputStream().flush()
                    }
                }
            } catch (_: Exception) {
                // Socket closed at end of test
            }
        }
        worker.isDaemon = true
        worker.start()

        try {
            val client = com.example.data.HttpClientPool.clientWithTimeouts(connectMs = 2000L, readMs = 2000L)
            val request = okhttp3.Request.Builder()
                .url("http://127.0.0.1:${server.localPort}/health")
                .get()
                .build()
            val body = kotlinx.coroutines.runBlocking {
                com.example.data.HttpClientPool.executeWithRetry(
                    client = client,
                    request = request,
                    maxRetries = 2
                ) { response ->
                    assertEquals(200, response.code)
                    response.body?.string().orEmpty()
                }
            }
            assertEquals("""{"ok":true}""", body)
            assertEquals(3, requestCount.get())
        } finally {
            server.close()
            worker.join(1000L)
        }
    }
}
