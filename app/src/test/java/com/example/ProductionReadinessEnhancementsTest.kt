package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.EncryptedVectorIndexStore
import com.example.data.KeystoreCipher
import com.example.data.OfflineVaultCacheStore
import com.example.domain.BackupKeyEscrowManager
import com.example.domain.ConnectionDoctor
import com.example.domain.VectorIndexSyncWorker
import com.example.model.GraphNode
import com.example.model.SecurityClearance
import com.example.model.VaultNote
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
import com.example.ui.AiGovernanceUiState
import com.example.ui.screens.EvolutionOpsSection
import com.example.ui.theme.AndroidAutomationTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionReadinessEnhancementsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        OfflineVaultCacheStore(context).clearAll()
        EncryptedVectorIndexStore(context).clearAll()
        context.getSharedPreferences(VectorIndexSyncWorker.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun offlineVaultCache_encryptsPersistsAndLoadsReadOnlySnapshot() {
        val store = OfflineVaultCacheStore(context)
        val notes = listOf(
            VaultNote(
                id = "n1",
                title = "Tailscale Runbook",
                body = "Check MagicDNS and ACL rules when RTT spikes",
                tags = listOf("ops", "net"),
                departmentCode = "OPS",
                securityClearance = SecurityClearance.STANDARD.wireValue
            )
        )
        val nodes = listOf(
            GraphNode(id = "g1", label = "Homelab Gateway", entityType = "HOST", description = "Primary VPN node")
        )
        val playbooks = listOf(
            WorkflowPlaybook(
                id = "pb1",
                name = "Nightly Health Sweep",
                description = "Runs diagnostics across fleet",
                steps = listOf(WorkflowStep(id = "s1", label = "Status Check", kind = WorkflowStepKind.DIAGNOSTIC))
            )
        )

        val saved = store.saveSnapshot(notes, nodes, playbooks)
        assertEquals(3, saved.totalItems)
        assertTrue(saved.cachedAtEpochMs > 0L)

        // Ensure raw SharedPreferences blob is encrypted (not plaintext title)
        val prefs = context.getSharedPreferences(OfflineVaultCacheStore.PREFS_NAME, Context.MODE_PRIVATE)
        val rawBlob = prefs.getString("vault_snapshot_enc_v1", "").orEmpty()
        assertTrue(KeystoreCipher.isEncrypted(rawBlob))
        assertFalse(rawBlob.contains("Tailscale Runbook"))

        val loaded = store.loadSnapshot()
        assertEquals(1, loaded.notes.size)
        assertEquals("Tailscale Runbook", loaded.notes.first().title)
        assertEquals("Homelab Gateway", loaded.graphNodes.first().label)
        assertEquals("Nightly Health Sweep", loaded.playbooks.first().name)
        assertTrue(loaded.encryptedAtRest)
    }

    @Test
    fun vectorIndexSyncWorker_syncsFromOfflineVaultSnapshotIncrementally() {
        OfflineVaultCacheStore(context).saveSnapshot(
            notes = listOf(
                VaultNote(id = "n1", title = "DNS Guide", body = "Tailscale MagicDNS troubleshooting notes")
            ),
            graphNodes = listOf(
                GraphNode(id = "g1", label = "Vault Node", entityType = "SERVICE", description = "Encrypted store")
            ),
            playbooks = emptyList()
        )

        val first = VectorIndexSyncWorker.runSync(context, forceIgnoreThrottle = true)
        assertFalse(first.deferredForHealth)
        assertEquals(2, first.stats?.indexedCount)
        assertEquals(2, first.stats?.updatedCount)
        assertEquals(0, first.stats?.skippedUnchangedCount)

        val second = VectorIndexSyncWorker.runSync(context, forceIgnoreThrottle = true)
        assertEquals(2, second.stats?.indexedCount)
        assertEquals(0, second.stats?.updatedCount)
        assertEquals(2, second.stats?.skippedUnchangedCount)
    }

    @Test
    fun connectionDoctor_evaluatesCertificateRotationAndSpkiPin() {
        val now = 1_760_000_000_000L
        val healthy = ConnectionDoctor.evaluateCertificateRotation(now + TimeUnit.DAYS.toMillis(90), now)
        assertEquals(90L, healthy.first)
        assertFalse(healthy.second)
        assertFalse(healthy.third)

        val soon = ConnectionDoctor.evaluateCertificateRotation(now + TimeUnit.DAYS.toMillis(15), now)
        assertEquals(15L, soon.first)
        assertTrue(soon.second)
        assertFalse(soon.third)

        val expired = ConnectionDoctor.evaluateCertificateRotation(now - TimeUnit.DAYS.toMillis(2), now)
        assertFalse(expired.second)
        assertTrue(expired.third)

        val pin = ConnectionDoctor.computeSpkiPin("test-public-key-bytes".toByteArray())
        assertTrue(pin.startsWith("sha256/"))
        assertTrue(pin.length > 20)
    }

    @Test
    fun backupKeyEscrowManager_roundTripsAndDetectsTamperingOrWrongPassphrase() {
        val secret = BackupKeyEscrowManager.generateBackupMasterSecret()
        val created = BackupKeyEscrowManager.createRecoveryKit(
            secretToEscrow = secret,
            escrowPassphrase = "StrongEscrow!2026",
            verificationAnchor = "homelab.tailnet-abc.ts.net"
        ).getOrThrow()

        assertTrue(created.checksumCode.matches(Regex("[0-9A-F]{4}-[0-9A-F]{4}")))

        val recovered = BackupKeyEscrowManager.verifyAndRecoverKit(
            envelopeJson = created.envelopeJson,
            escrowPassphrase = "StrongEscrow!2026"
        ).getOrThrow()
        assertEquals(secret, recovered.backupSecret)
        assertEquals("homelab.tailnet-abc.ts.net", recovered.verificationAnchor)
        assertEquals(created.checksumCode, recovered.checksumCode)

        val wrongPass = BackupKeyEscrowManager.verifyAndRecoverKit(
            envelopeJson = created.envelopeJson,
            escrowPassphrase = "WrongPassword123"
        )
        assertTrue(wrongPass.isFailure)

        val tamperedObj = JSONObject(created.envelopeJson)
        tamperedObj.put("checksumCode", "0000-FFFF")
        val tamperedRes = BackupKeyEscrowManager.verifyAndRecoverKit(
            envelopeJson = tamperedObj.toString(),
            escrowPassphrase = "StrongEscrow!2026"
        )
        assertTrue(tamperedRes.isFailure)
        assertTrue(tamperedRes.exceptionOrNull()?.message.orEmpty().contains("checksum"))
    }

    @Test
    fun evolutionOpsSection_rendersAutoSyncOfflineVaultAndKeyEscrowDialog() {
        var generatedPass = ""
        val snapshot = OfflineVaultCacheStore(context).saveSnapshot(
            notes = listOf(VaultNote(id = "n1", title = "Cached Runbook", body = "Offline diagnostic guide")),
            graphNodes = emptyList(),
            playbooks = emptyList()
        )
        composeRule.setContent {
            AndroidAutomationTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EvolutionOpsSection(
                        state = AiGovernanceUiState(
                            vectorAutoSyncEnabled = true,
                            offlineVaultSnapshot = snapshot
                        ),
                        fleetNodeCount = 2,
                        onProbeFleetQuorum = {},
                        onRebuildVectorIndex = {},
                        onSearchVectorIndex = {},
                        onRunChaos = {},
                        onInspectHealth = {},
                        onVerifyMerkleRoot = {},
                        onExportMerkleBundle = {},
                        onGenerateRecoveryKit = { generatedPass = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("evo_vector_autosync_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("evo_toggle_offline_vault_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("evo_offline_vault_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cached Runbook", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("evo_escrow_generate_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("evo_escrow_passphrase_input").performTextInput("SafeKit!999")
        composeRule.onNodeWithTag("evo_escrow_confirm_button").performClick()
        assertEquals("SafeKit!999", generatedPass)
    }

    @Test
    fun ciWorkflowAndPlaySigningGuide_existAndRemainSecretFree() {
        var dir: File? = File(".").canonicalFile
        while (dir != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile
        }
        val root = dir ?: File(".").canonicalFile
        val ciFile = File(root, ".github/workflows/android-ci.yml")
        val guideFile = File(root, "docs/RELEASE_AND_PLAY_SIGNING.md")
        assertTrue("CI workflow should exist", ciFile.exists())
        assertTrue("Play signing guide should exist", guideFile.exists())
        val ciText = ciFile.readText()
        assertTrue(ciText.contains("testDebugUnitTest"))
        assertTrue(ciText.contains("bundleRelease"))
        assertTrue(ciText.contains("secrets.PLAY_SERVICE_ACCOUNT_JSON"))
    }
}
