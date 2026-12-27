package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.EncryptedVectorIndexStore
import com.example.data.MerkleCheckpointStore
import com.example.domain.AppShortcutManager
import com.example.domain.ConnectionDoctor
import com.example.domain.FleetNodeHealth
import com.example.domain.FleetQuorumReport
import com.example.domain.MerkleAuditSummary
import com.example.domain.QuorumPolicy
import com.example.domain.TailscaleSecurity
import com.example.model.ConnectionState
import com.example.model.GraphEdge
import com.example.model.GraphNode
import com.example.model.ServerConfig
import com.example.ui.AiGovernanceUiState
import com.example.ui.screens.EvolutionOpsSection
import com.example.ui.screens.KnowledgeGraphSection
import com.example.ui.screens.ServerSettingsDialog
import com.example.ui.theme.AndroidAutomationTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformHardeningAndFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        EncryptedVectorIndexStore(context).clearAll()
        MerkleCheckpointStore(context).clearAll()
    }

    @Test
    fun tailscaleMagicDns_validatesAndEnforcesHttps() {
        assertTrue(TailscaleSecurity.isTailscaleMagicDns("my-lab.tailnet-abc.ts.net"))
        assertTrue(TailscaleSecurity.isTailscaleMagicDns("srv01.tail1234.ts.net."))
        assertTrue(TailscaleSecurity.isAllowedServerHost("my-lab.tailnet-abc.ts.net"))

        assertFalse(TailscaleSecurity.isTailscaleMagicDns("evil.com"))
        assertFalse(TailscaleSecurity.isTailscaleMagicDns("foo.ts.net.evil.com"))
        assertFalse(TailscaleSecurity.isTailscaleMagicDns("my lab.ts.net"))
        assertFalse(TailscaleSecurity.isTailscaleMagicDns(""))
        assertFalse(TailscaleSecurity.isTailscaleMagicDns("bad..host.ts.net"))
        assertFalse(TailscaleSecurity.isTailscaleMagicDns("https://lab.ts.net"))

        val magicCfg = ServerConfig(host = "homelab.tailnet-xyz.ts.net", port = 8443, useTls = false)
        assertTrue("MagicDNS must enforce HTTPS even when useTls=false", magicCfg.effectiveUseTls)

        val localCfg = ServerConfig(host = "127.0.0.1", port = 8080, useTls = false)
        assertFalse(localCfg.effectiveUseTls)
    }

    @Test
    fun connectionDoctor_checksPolicyDnsAndLoopbackTcp() = runBlocking {
        val blocked = ConnectionDoctor.diagnose(host = "example.com", port = 8443, useTls = true, timeoutMs = 400)
        assertFalse(blocked.overallOk)
        assertEquals("POLICY", blocked.steps.first().stage)
        assertFalse(blocked.steps.first().passed)

        val dnsFail = ConnectionDoctor.diagnose(
            host = "nonexistent-node-zz99.invalid-tailnet.ts.net",
            port = 8443,
            useTls = false,
            timeoutMs = 500
        )
        assertFalse(dnsFail.overallOk)
        assertEquals("DNS", dnsFail.steps.last().stage)
        assertTrue(dnsFail.remediationTip.contains("MagicDNS"))

        ServerSocket(0).use { server ->
            val openPort = server.localPort
            val okReport = ConnectionDoctor.diagnose(host = "127.0.0.1", port = openPort, useTls = false, timeoutMs = 800)
            assertTrue(okReport.overallOk)
            assertTrue(okReport.steps.any { it.stage == "TCP" && it.passed })
        }

        val closedPort = ServerSocket(0).use { it.localPort }
        val refused = ConnectionDoctor.diagnose(host = "127.0.0.1", port = closedPort, useTls = false, timeoutMs = 500)
        assertFalse(refused.overallOk)
        assertEquals("TCP", refused.steps.last().stage)
        assertFalse(refused.steps.last().passed)
    }

    @Test
    fun merkleCheckpointStore_verifiesMultiDayHistoryAndDetectsDriftAndTampering() {
        val store = MerkleCheckpointStore(context)
        val day1 = MerkleAuditSummary(
            dateBucketUtc = "2026-12-25",
            leafCount = 5,
            rootHash = "aaaa".repeat(16),
            chainVerified = true,
            proofVerified = true
        )
        val day2 = MerkleAuditSummary(
            dateBucketUtc = "2026-12-26",
            leafCount = 8,
            rootHash = "bbbb".repeat(16),
            chainVerified = true,
            proofVerified = true
        )
        store.recordCheckpoint(day1)
        store.recordCheckpoint(day2)

        val validStatus = store.verifyHistory()
        assertEquals(2, validStatus.totalDays)
        assertEquals(2, validStatus.validSignatures)
        assertNull(validStatus.driftWarning)
        assertEquals("2026-12-26", validStatus.latestCheckpoint?.dateBucketUtc)

        // Add day3 with fewer leaves than day2 -> shrinkage drift warning
        store.recordCheckpoint(day2.copy(dateBucketUtc = "2026-12-27", leafCount = 4))
        val driftStatus = store.verifyHistory()
        assertEquals(3, driftStatus.totalDays)
        assertEquals(3, driftStatus.validSignatures)
        assertNotNull(driftStatus.driftWarning)
        assertTrue(driftStatus.driftWarning!!.contains("shrank"))

        // Tamper with stored rootHash directly in SharedPreferences -> signature mismatch
        val prefs = context.getSharedPreferences(MerkleCheckpointStore.PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("daily_checkpoints_v1", "[]")!!)
        arr.getJSONObject(0).put("rootHash", "dead".repeat(16))
        prefs.edit().putString("daily_checkpoints_v1", arr.toString()).commit()

        val tampered = store.verifyHistory()
        assertEquals(2, tampered.validSignatures)
        assertTrue(tampered.driftWarning!!.contains("Signature mismatch"))
    }

    @Test
    fun encryptedVectorIndexStore_skipsUnchangedDocumentsIncrementally() {
        val store = EncryptedVectorIndexStore(context)
        val docs = listOf(
            Triple("doc_1", "Note", "Tailscale Latency" to "WireGuard RTT spike on homelab node"),
            Triple("doc_2", "Playbook", "Nightly Snapshot" to "Encrypted backup verification run")
        )
        val first = store.upsertDocuments(docs)
        assertEquals(2, first.indexedCount)
        assertEquals(2, first.updatedCount)
        assertEquals(0, first.skippedUnchangedCount)

        val second = store.upsertDocuments(docs)
        assertEquals(2, second.indexedCount)
        assertEquals(0, second.updatedCount)
        assertEquals(2, second.skippedUnchangedCount)

        val modifiedDocs = listOf(
            Triple("doc_1", "Note", "Tailscale Latency" to "WireGuard RTT spike on homelab node"),
            Triple("doc_2", "Playbook", "Nightly Snapshot" to "Updated backup retention to 30 days")
        )
        val third = store.upsertDocuments(modifiedDocs)
        assertEquals(2, third.indexedCount)
        assertEquals(1, third.updatedCount)
        assertEquals(1, third.skippedUnchangedCount)
    }

    @Test
    fun appShortcutManager_routesBtAuditToVaultIo() {
        AppShortcutManager.publishDefaultShortcuts(context)
        val shortcuts = ShortcutManagerCompat.getDynamicShortcuts(context)
        val btShortcut = shortcuts.firstOrNull { it.id == "sc_bt_audit" }
        assertNotNull("Expected sc_bt_audit shortcut to be registered", btShortcut)
        val directive = AppShortcutManager.parseLaunchDirective(btShortcut?.intent ?: Intent())
        assertEquals("VAULT_IO", directive?.tabWire)
        assertEquals("sc_bt_device_audit", directive?.playbookId)
    }

    @Test
    fun serverSettingsDialog_showsMagicDnsNoticeAndConnectionDoctorButton() {
        composeRule.setContent {
            AndroidAutomationTheme {
                ServerSettingsDialog(
                    currentConfig = ServerConfig(host = "homelab.tailnet-abc.ts.net", port = 8443, useTls = false),
                    localTailscaleIp = "100.64.0.10",
                    pollIntervalSeconds = 15,
                    connectionState = ConnectionState.Preview,
                    onDismiss = {},
                    onSaveAndConnect = {},
                    onPollIntervalChange = {},
                    onDisconnect = {},
                    onClearTokens = {}
                )
            }
        }
        composeRule.onNodeWithTag("settings_connection_doctor_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("MagicDNS detected — HTTPS/TLS enforced automatically.", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun evolutionOpsSection_quorumPlaybookShowsConfirmationDialogAndExecutes() {
        var executed = false
        val report = FleetQuorumReport(
            policy = QuorumPolicy.MAJORITY,
            requiredVotes = 2,
            healthyNodes = 2,
            totalNodes = 3,
            quorumReached = true,
            avgLatencyMs = 24L,
            nodes = listOf(
                FleetNodeHealth("p1", "Node A", "100.64.0.1", 8443, true, 20L, "TCP OK"),
                FleetNodeHealth("p2", "Node B", "100.64.0.2", 8443, true, 28L, "TCP OK"),
                FleetNodeHealth("p3", "Node C", "100.64.0.3", 8443, false, null, "Timeout")
            ),
            recommendedRemediation = "Quorum satisfied; proceed with healthy nodes."
        )
        composeRule.setContent {
            AndroidAutomationTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EvolutionOpsSection(
                        state = AiGovernanceUiState(fleetQuorumReport = report),
                        fleetNodeCount = 3,
                        onProbeFleetQuorum = {},
                        onRebuildVectorIndex = {},
                        onSearchVectorIndex = {},
                        onRunChaos = {},
                        onInspectHealth = {},
                        onVerifyMerkleRoot = {},
                        onExportMerkleBundle = {},
                        playbookName = "Health Sweep",
                        onRunQuorumPlaybook = { executed = true }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("evo_run_quorum_playbook_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Confirm Quorum-Gated Playbook").assertIsDisplayed()
        composeRule.onNodeWithText("Isolated unreachable node(s): Node C").assertIsDisplayed()
        composeRule.onNodeWithTag("evo_quorum_confirm_execute_button").performClick()
        assertTrue(executed)
    }

    @Test
    fun knowledgeGraphSection_fullscreenDialogRendersInteractiveControls() {
        val nodes = listOf(
            GraphNode(id = "n1", label = "Gateway", entityType = "HOST", description = "Primary Tailscale host"),
            GraphNode(id = "n2", label = "Vault", entityType = "SERVICE", description = "Encrypted store")
        )
        val edges = listOf(
            GraphEdge(id = "e1", fromNodeId = "n1", toNodeId = "n2", relationLabel = "HOSTS")
        )
        composeRule.setContent {
            AndroidAutomationTheme {
                KnowledgeGraphSection(
                    nodes = nodes,
                    edges = edges,
                    selectedNodeId = "n1",
                    searchQuery = "",
                    onSelectNode = {},
                    onSearchChange = {},
                    onDeleteNode = {},
                    onOpenExtractor = {}
                )
            }
        }
        composeRule.onNodeWithContentDescription("Full screen graph").performClick()
        composeRule.onNodeWithTag("graph_fullscreen_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("graph_fullscreen_reset_button").assertIsDisplayed()
        composeRule.onNodeWithTag("graph_fullscreen_close_button").assertIsDisplayed().performClick()
    }
}
