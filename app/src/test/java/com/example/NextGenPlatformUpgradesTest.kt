package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.HttpClientPool
import com.example.data.OfflineVaultCacheStore
import com.example.data.ServerConfigStore
import com.example.data.TlsPinConfig
import com.example.domain.BackupKeyEscrowManager
import com.example.domain.ConnectionDoctorReport
import com.example.domain.ConnectionDoctorStep
import com.example.domain.FleetConnectionDoctor
import com.example.domain.RecoveredKeyMaterial
import com.example.domain.TlsCertificateInfo
import com.example.model.GraphNode
import com.example.model.ServerConfig
import com.example.model.ServerProfile
import com.example.model.VaultNote
import com.example.ui.screens.FleetConnectionDoctorCard
import com.example.ui.screens.OfflineVaultGraphView
import com.example.ui.screens.OfflineVaultNotesView
import com.example.ui.screens.RecoveryKitImportDialog
import com.example.ui.theme.AndroidAutomationTheme
import com.example.widget.CommandCenterWidgetProvider
import kotlinx.coroutines.runBlocking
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextGenPlatformUpgradesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        OfflineVaultCacheStore(context).clearAll()
        context.getSharedPreferences(ServerConfigStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun serverConfigAndStore_persistMtlsClientCertAliasAndEnforceTls() {
        val store = ServerConfigStore(context)
        val cfg = ServerConfig(
            host = "100.64.0.42",
            port = 8443,
            authToken = "a".repeat(40),
            useTls = false,
            clientCertAlias = "ops-device-mtls-2026"
        )
        assertTrue(cfg.hasMtlsClientCert)
        assertTrue(cfg.effectiveUseTls)
        assertNotNull(cfg.toTlsPinConfig())
        assertEquals("ops-device-mtls-2026", cfg.toTlsPinConfig()?.clientCertAlias)

        store.save(cfg)
        val loaded = store.load()
        assertEquals("ops-device-mtls-2026", loaded.clientCertAlias)

        val profile = ServerProfile(
            id = "p1",
            label = "ZeroTrust Proxy",
            host = "proxy.tailnet-abc.ts.net",
            port = 8443,
            clientCertAlias = "proxy-client-cert"
        )
        store.saveProfiles(listOf(profile))
        val loadedProfiles = store.loadProfiles()
        assertEquals(1, loadedProfiles.size)
        assertEquals("proxy-client-cert", loadedProfiles.first().clientCertAlias)
        assertEquals("proxy-client-cert", loadedProfiles.first().toServerConfig().clientCertAlias)

        assertTrue(TlsPinConfig(clientCertAlias = "alias-1").isConfigured)
        assertTrue(HttpClientPool.buildPinnedClient(TlsPinConfig(clientCertAlias = "alias-1")).isSuccess)
    }

    @Test
    fun fleetConnectionDoctor_aggregatesHealthyWarningsAndFailures() = runBlocking {
        val profiles = listOf(
            ServerProfile(id = "p1", label = "Healthy Node", host = "100.64.0.1", port = 8443),
            ServerProfile(id = "p2", label = "Rotating Node", host = "100.64.0.2", port = 8443),
            ServerProfile(id = "p3", label = "Down Node", host = "100.64.0.3", port = 8443)
        )
        val sweep = FleetConnectionDoctor.diagnoseAll(profiles) { p ->
            when (p.id) {
                "p1" -> ConnectionDoctorReport(
                    host = p.host, port = p.port, useTls = true, overallOk = true,
                    steps = listOf(ConnectionDoctorStep("TLS", true, "OK")),
                    headline = "All connection checks passed", remediationTip = "",
                    tlsCertInfo = TlsCertificateInfo("CN=ok", "CN=ca", 0L, 120, "sha256/ok", false, false, true, "OK")
                )
                "p2" -> ConnectionDoctorReport(
                    host = p.host, port = p.port, useTls = true, overallOk = true,
                    steps = listOf(ConnectionDoctorStep("TLS", true, "Rotate soon")),
                    headline = "TLS OK · Certificate rotation due soon", remediationTip = "",
                    tlsCertInfo = TlsCertificateInfo("CN=rot", "CN=ca", 0L, 12, "sha256/rot", true, false, true, "Rotate")
                )
                else -> ConnectionDoctorReport(
                    host = p.host, port = p.port, useTls = true, overallOk = false,
                    steps = listOf(ConnectionDoctorStep("TLS", false, "Expired")),
                    headline = "TLS certificate expired", remediationTip = "",
                    tlsCertInfo = TlsCertificateInfo("CN=exp", "CN=ca", 0L, -3, "sha256/exp", false, true, false, "Expired")
                )
            }
        }
        assertEquals(3, sweep.totalProfiles)
        assertEquals(1, sweep.healthyCount)
        assertEquals(1, sweep.warningCertCount)
        assertEquals(1, sweep.failingCount)
        assertEquals("CertAlert", sweep.widgetCertSuffix)
    }

    @Test
    fun widgetStatusColor_recognizesCertAndQuorumStatuses() {
        assertEquals("#FF5252", CommandCenterWidgetProvider.resolveStatusColorHex("lab · CertAlert"))
        assertEquals("#FF5252", CommandCenterWidgetProvider.resolveStatusColorHex("fleet · NO QUORUM"))
        assertEquals("#FFB300", CommandCenterWidgetProvider.resolveStatusColorHex("lab · CertRotate(2)"))
        assertEquals("#00C853", CommandCenterWidgetProvider.resolveStatusColorHex("fleet · QUORUM OK"))
    }

    @Test
    fun offlineVaultNotesAndGraphViews_renderAndFilterReadOnlySnapshot() {
        val snapshot = OfflineVaultCacheStore(context).saveSnapshot(
            notes = listOf(
                VaultNote(id = "n1", title = "WireGuard Tuning", body = "MTU 1280 for LTE links", departmentCode = "NET"),
                VaultNote(id = "n2", title = "Incident Checklist", body = "Verify Merkle root first", departmentCode = "SEC")
            ),
            graphNodes = listOf(
                GraphNode(id = "g1", label = "Gateway", entityType = "HOST", description = "Primary VPN host"),
                GraphNode(id = "g2", label = "Postgres", entityType = "SERVICE", description = "Primary DB")
            ),
            playbooks = emptyList()
        )
        composeRule.setContent {
            AndroidAutomationTheme {
                OfflineVaultNotesView(snapshot = snapshot, onRequestSignIn = {})
            }
        }
        composeRule.onNodeWithTag("offline_vault_notes_view").assertIsDisplayed()
        composeRule.onNodeWithText("READ-ONLY").assertIsDisplayed()
        composeRule.onNodeWithTag("offline_vault_notes_search").performTextInput("Merkle")
        composeRule.onNodeWithText("Incident Checklist").assertIsDisplayed()
        assertFalse(runCatching { composeRule.onNodeWithText("WireGuard Tuning").assertIsDisplayed() }.isSuccess)
    }

    @Test
    fun offlineVaultGraphView_rendersEntities() {
        val snapshot = OfflineVaultCacheStore(context).saveSnapshot(
            notes = emptyList(),
            graphNodes = listOf(
                GraphNode(id = "g1", label = "EdgeRouter", entityType = "HOST", description = "Home router")
            ),
            playbooks = emptyList()
        )
        composeRule.setContent {
            AndroidAutomationTheme {
                OfflineVaultGraphView(snapshot = snapshot, onRequestSignIn = {})
            }
        }
        composeRule.onNodeWithTag("offline_vault_graph_view").assertIsDisplayed()
        composeRule.onNodeWithText("EdgeRouter").assertIsDisplayed()
    }

    @Test
    fun recoveryKitImportDialog_verifiesDecryptsAndAppliesSecret() {
        val kit = BackupKeyEscrowManager.createRecoveryKit(
            secretToEscrow = "MasterSecret-987654",
            escrowPassphrase = "Passphrase!2026",
            verificationAnchor = "lab.ts.net"
        ).getOrThrow()

        var applied: RecoveredKeyMaterial? = null
        composeRule.setContent {
            AndroidAutomationTheme {
                RecoveryKitImportDialog(
                    kitJson = kit.envelopeJson,
                    onDismiss = {},
                    onApplyRecoveredSecret = { applied = it }
                )
            }
        }
        composeRule.onNodeWithTag("import_kit_passphrase_input").performTextInput("Passphrase!2026")
        composeRule.onNodeWithTag("import_kit_verify_button").performClick()
        composeRule.onNodeWithTag("import_kit_verified_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("import_kit_apply_button").performClick()
        assertEquals("MasterSecret-987654", applied?.backupSecret)
        assertEquals(kit.checksumCode, applied?.checksumCode)
    }

    @Test
    fun fleetConnectionDoctorCard_displaysSweepResultsAndTriggersSweep() {
        var swept = false
        composeRule.setContent {
            AndroidAutomationTheme {
                FleetConnectionDoctorCard(
                    profileCount = 2,
                    sweepReport = null,
                    isBusy = false,
                    onRunSweep = { swept = true }
                )
            }
        }
        composeRule.onNodeWithTag("evo_fleet_doctor_sweep_button").performClick()
        assertTrue(swept)
    }

    @Test
    fun ciWorkflowAndDocs_liveAtRepositoryRoot() {
        var dir: File? = File(".").canonicalFile
        while (dir != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile
        }
        val root = dir ?: File(".").canonicalFile
        assertTrue(File(root, ".github/workflows/android-ci.yml").exists())
        assertTrue(File(root, "docs/RELEASE_AND_PLAY_SIGNING.md").exists())
        assertTrue(File(root, "docs/PLAY_STORE_LISTING_AND_QA.md").exists())
        assertTrue(File(root, "keystore.properties.example").exists())
    }
}
