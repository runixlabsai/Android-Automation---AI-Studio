package com.example

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.EncryptedVectorIndexStore
import com.example.data.KeystoreCipher
import com.example.data.SignedAuditLogStore
import com.example.domain.ChaosFaultType
import com.example.domain.ChaosSimulatorEngine
import com.example.domain.DeviceThermalGuard
import com.example.domain.FleetMeshQuorumEngine
import com.example.domain.FleetNodeHealth
import com.example.domain.MerkleAuditProofEngine
import com.example.domain.QuorumPolicy
import com.example.model.AuditEntry
import com.example.model.AutomationTriggerAction
import com.example.model.AutomationTriggerKind
import com.example.model.AutomationTriggerRule
import com.example.model.ServerProfile
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
import com.example.ui.AiGovernanceUiState
import com.example.ui.screens.EvolutionOpsSection
import com.example.ui.theme.AndroidAutomationTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class EvolutionEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        EncryptedVectorIndexStore(context).clearAll()
        context.getSharedPreferences(SignedAuditLogStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun deviceThermalGuard_evaluatesBatteryThermalAndPowerSaveAccurately() {
        val nominal = DeviceThermalGuard.evaluateStatus(
            batteryPercent = 80,
            isCharging = false,
            thermalStatus = PowerManager.THERMAL_STATUS_NONE,
            isPowerSaveMode = false
        )
        assertFalse(nominal.shouldThrottleHeavyTasks)
        assertEquals("Nominal", nominal.thermalLabel)

        val lowBatteryCharging = DeviceThermalGuard.evaluateStatus(
            batteryPercent = 10,
            isCharging = true,
            thermalStatus = PowerManager.THERMAL_STATUS_NONE,
            isPowerSaveMode = false
        )
        assertFalse(lowBatteryCharging.shouldThrottleHeavyTasks)

        val lowBatteryDischarging = DeviceThermalGuard.evaluateStatus(
            batteryPercent = 12,
            isCharging = false,
            thermalStatus = PowerManager.THERMAL_STATUS_NONE,
            isPowerSaveMode = false
        )
        assertTrue(lowBatteryDischarging.shouldThrottleHeavyTasks)
        assertTrue(lowBatteryDischarging.reason.contains("Low battery"))

        val thermalModerate = DeviceThermalGuard.evaluateStatus(
            batteryPercent = 95,
            isCharging = true,
            thermalStatus = PowerManager.THERMAL_STATUS_MODERATE,
            isPowerSaveMode = false
        )
        assertTrue(thermalModerate.shouldThrottleHeavyTasks)
        assertEquals("Moderate", thermalModerate.thermalLabel)

        val powerSaveDischarging = DeviceThermalGuard.evaluateStatus(
            batteryPercent = 65,
            isCharging = false,
            thermalStatus = PowerManager.THERMAL_STATUS_NONE,
            isPowerSaveMode = true
        )
        assertTrue(powerSaveDischarging.shouldThrottleHeavyTasks)
        assertTrue(powerSaveDischarging.reason.contains("Power Save"))

        val powerSaveCharging = DeviceThermalGuard.evaluateStatus(
            batteryPercent = 65,
            isCharging = true,
            thermalStatus = PowerManager.THERMAL_STATUS_NONE,
            isPowerSaveMode = true
        )
        assertFalse(powerSaveCharging.shouldThrottleHeavyTasks)
    }

    @Test
    fun fleetMeshQuorumEngine_evaluatesPoliciesAndRealLoopbackProbes() = runBlocking {
        // Empty fleet never reaches quorum
        val emptyReport = FleetMeshQuorumEngine.evaluateQuorum(emptyList(), QuorumPolicy.MAJORITY)
        assertFalse(emptyReport.quorumReached)
        assertEquals(0, emptyReport.totalNodes)
        assertTrue(emptyReport.requiresHumanApproval)

        val threeNodesTwoUp = listOf(
            FleetNodeHealth("1", "Node A", "127.0.0.1", 3001, true, 12L, "TCP OK"),
            FleetNodeHealth("2", "Node B", "127.0.0.1", 3002, true, 18L, "TCP OK"),
            FleetNodeHealth("3", "Node C", "127.0.0.1", 3003, false, null, "Timeout")
        )
        val majority = FleetMeshQuorumEngine.evaluateQuorum(threeNodesTwoUp, QuorumPolicy.MAJORITY)
        assertTrue(majority.quorumReached)
        assertEquals(2, majority.requiredVotes)
        assertEquals(15L, majority.avgLatencyMs)

        val unanimous = FleetMeshQuorumEngine.evaluateQuorum(threeNodesTwoUp, QuorumPolicy.UNANIMOUS)
        assertFalse(unanimous.quorumReached)
        assertEquals(3, unanimous.requiredVotes)

        val atLeastTwo = FleetMeshQuorumEngine.evaluateQuorum(threeNodesTwoUp, QuorumPolicy.AT_LEAST_TWO)
        assertTrue(atLeastTwo.quorumReached)
        assertEquals(2, atLeastTwo.requiredVotes)

        // Real loopback probe: 1 listening socket + 1 closed ephemeral port
        ServerSocket(0).use { openSocket ->
            val closedPort = ServerSocket(0).use { it.localPort }
            val profiles = listOf(
                ServerProfile("p-open", "Loopback Open", "127.0.0.1", openSocket.localPort),
                ServerProfile("p-closed", "Loopback Closed", "127.0.0.1", closedPort)
            )
            val liveReport = FleetMeshQuorumEngine.probeFleetQuorum(
                profiles = profiles,
                policy = QuorumPolicy.MAJORITY,
                timeoutMs = 800
            )
            assertEquals(2, liveReport.totalNodes)
            assertEquals(1, liveReport.healthyNodes)
            assertFalse(liveReport.quorumReached) // Majority of 2 requires 2
            assertTrue(liveReport.nodes.first { it.profileId == "p-open" }.reachable)
            assertFalse(liveReport.nodes.first { it.profileId == "p-closed" }.reachable)
        }
    }

    @Test
    fun encryptedVectorIndexStore_encryptsScrubsPiiAndSupportsSemanticSearch() {
        val store = EncryptedVectorIndexStore(context)
        val stats = store.upsertDocuments(
            listOf(
                Triple(
                    "doc-net",
                    "NOTE",
                    "Tailscale Latency Check" to "High tailscale latency observed for alice@example.com with apiKey=sk-1234567890abcdef"
                ),
                Triple(
                    "doc-backup",
                    "PLAYBOOK",
                    "Nightly Snapshot Restore" to "Verify encrypted backup snapshot checksum before restoring production state"
                )
            )
        )
        assertEquals(2, stats.indexedCount)
        assertEquals(EncryptedVectorIndexStore.DIMENSIONS, stats.dimensions)
        assertTrue(stats.encryptedAtRest)

        // Verify stored raw SharedPreferences blob is encrypted (not plaintext)
        val rawPrefs = context.getSharedPreferences(EncryptedVectorIndexStore.PREFS_NAME, Context.MODE_PRIVATE)
        val storedBlob = rawPrefs.getString("vectors_enc_v1", null).orEmpty()
        assertTrue(KeystoreCipher.isEncrypted(storedBlob))
        assertFalse(storedBlob.contains("alice@example.com"))
        assertFalse(storedBlob.contains("sk-1234567890abcdef"))

        // Fresh instance reload preserves documents and PII scrubbing
        val reloaded = EncryptedVectorIndexStore(context)
        assertEquals(2, reloaded.stats().indexedCount)
        assertTrue(reloaded.stats().encryptedAtRest)

        // Synonym semantic hit: "slow ping" maps to "latency"
        val hits = reloaded.search("slow ping", topK = 3, minScore = 0.05)
        assertTrue(hits.isNotEmpty())
        assertEquals("doc-net", hits.first().id)
        assertFalse(hits.first().preview.contains("alice@example.com"))
        assertFalse(hits.first().preview.contains("sk-1234567890abcdef"))

        reloaded.clearAll()
        assertEquals(0, reloaded.stats().indexedCount)
    }

    @Test
    fun chaosSimulatorEngine_simulatesAllFaultsWithPlaybookAndTriggerRules() {
        val playbook = WorkflowPlaybook(
            id = "pb_chaos",
            name = "Incident Containment",
            description = "Containment steps",
            steps = listOf(
                WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Check Tailnet"),
                WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub Output")
            )
        )
        val rules = listOf(
            AutomationTriggerRule(
                id = "r1",
                name = "WiFi Guard",
                triggerKind = AutomationTriggerKind.WIFI_CONNECTED,
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "pb_chaos",
                enabled = true
            ),
            AutomationTriggerRule(
                id = "r2",
                name = "VPN Watch",
                triggerKind = AutomationTriggerKind.VPN_ACTIVE,
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "pb_chaos",
                enabled = true
            ),
            AutomationTriggerRule(
                id = "r3",
                name = "Drift Triage",
                triggerKind = AutomationTriggerKind.POSTURE_DRIFT,
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "pb_chaos",
                enabled = true
            ),
            AutomationTriggerRule(
                id = "r4",
                name = "Disabled Rule",
                triggerKind = AutomationTriggerKind.POSTURE_DRIFT,
                actionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "pb_chaos",
                enabled = false
            )
        )

        ChaosFaultType.entries.forEach { fault ->
            val result = ChaosSimulatorEngine.simulateFault(fault, playbook, rules)
            assertEquals(fault, result.faultType)
            assertEquals(2, result.dryRunPlaybookSteps.size)
            assertTrue(result.matchedTriggerRuleNames.isNotEmpty())
            assertFalse(result.matchedTriggerRuleNames.any { it.contains("Disabled Rule") })
            if (fault == ChaosFaultType.POSTURE_DRIFT) {
                assertTrue(result.autoHealTriggered)
                assertTrue(result.matchedTriggerRuleNames.any { it.contains("Drift Triage") })
            }
        }
    }

    @Test
    fun merkleAuditProofEngine_verifiesInclusionProofsTamperingAndJsonBundle() {
        val auditStore = SignedAuditLogStore(context)
        listOf(
            AuditEntry("10:00:00", "BOOT", "Command Center started"),
            AuditEntry("10:01:00", "PROBE", "Health check nominal"),
            AuditEntry("10:02:00", "BACKUP", "Encrypted snapshot saved"),
            AuditEntry("10:03:00", "QUORUM", "Fleet mesh quorum checked"),
            AuditEntry("10:04:00", "POLICY", "Governance floor applied")
        ).forEach { auditStore.append(it) }

        val verification = auditStore.verifyChain()
        val fiveRecords = auditStore.loadAll()
        assertEquals(5, fiveRecords.size)
        assertTrue(verification.verified)

        // Odd leaf count (5) — verify every leaf inclusion proof
        fiveRecords.forEach { rec ->
            val proof = MerkleAuditProofEngine.generateInclusionProof(fiveRecords, rec.seq)
            assertNotNull(proof)
            assertTrue(MerkleAuditProofEngine.verifyInclusionProof(proof!!))

            // Tampering with leafHash must fail verification
            val tampered = proof.copy(leafHash = proof.leafHash.reversed())
            assertFalse(MerkleAuditProofEngine.verifyInclusionProof(tampered))
        }

        // Even leaf count (4) — verify every leaf inclusion proof
        val fourRecords = fiveRecords.take(4)
        fourRecords.forEach { rec ->
            val proof = MerkleAuditProofEngine.generateInclusionProof(fourRecords, rec.seq)
            assertNotNull(proof)
            assertTrue(MerkleAuditProofEngine.verifyInclusionProof(proof!!))
        }

        val summary = MerkleAuditProofEngine.summarize(fiveRecords, verification)
        assertEquals(5, summary.leafCount)
        assertTrue(summary.chainVerified)
        assertTrue(summary.proofVerified)

        val bundleJson = JSONObject(MerkleAuditProofEngine.exportProofBundleJson(fiveRecords, verification))
        assertEquals("android-automation.merkle-audit-proof.v1", bundleJson.getString("schema"))
        assertEquals(5, bundleJson.getInt("leafCount"))
        assertEquals(summary.rootHash, bundleJson.getString("merkleRoot"))
        assertTrue(bundleJson.getBoolean("chainVerified"))
        assertTrue(bundleJson.getJSONObject("sampleInclusionProof").getBoolean("verified"))
    }

    @Test
    fun evolutionOpsSection_rendersAllFiveCardsAndTriggersCallbacks() {
        var probedPolicy: QuorumPolicy? = null
        var rebuilt = false
        var searchedQuery = ""
        var chaosFault: ChaosFaultType? = null
        var inspectedHealth = false
        var merkleVerified = false
        var merkleExported = false

        composeRule.setContent {
            AndroidAutomationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    EvolutionOpsSection(
                        state = AiGovernanceUiState(),
                        fleetNodeCount = 3,
                        onProbeFleetQuorum = { probedPolicy = it },
                        onRebuildVectorIndex = { rebuilt = true },
                        onSearchVectorIndex = { searchedQuery = it },
                        onRunChaos = { chaosFault = it },
                        onInspectHealth = { inspectedHealth = true },
                        onVerifyMerkleRoot = { merkleVerified = true },
                        onExportMerkleBundle = { merkleExported = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("evo_probe_quorum_button").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(QuorumPolicy.MAJORITY, probedPolicy)

        composeRule.onNodeWithTag("evo_rebuild_vectors_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(rebuilt)

        composeRule.onNodeWithTag("evo_vector_query_input").performScrollTo().performTextInput("latency")
        composeRule.onNodeWithTag("evo_search_vectors_button").performScrollTo().performClick()
        assertEquals("latency", searchedQuery)

        composeRule.onNodeWithTag("chaos_btn_CAPTIVE_PORTAL").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(ChaosFaultType.CAPTIVE_PORTAL, chaosFault)

        composeRule.onNodeWithTag("inspect_device_health_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(inspectedHealth)

        composeRule.onNodeWithTag("evo_verify_merkle_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(merkleVerified)

        composeRule.onNodeWithTag("evo_export_merkle_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(merkleExported)
    }
}
