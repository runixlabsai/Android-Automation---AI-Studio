package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupAutomationStore
import com.example.data.SignedAuditLogStore
import com.example.domain.AppShortcutManager
import com.example.domain.BackupEncryptionHelper
import com.example.domain.CompressionEngine
import com.example.domain.PreflightCheckItem
import com.example.domain.PreflightReport
import com.example.domain.PreflightSelfCheckEngine
import com.example.domain.PreflightStatus
import com.example.domain.ShortcutLaunchDirective
import com.example.model.AuditEntry
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.model.CommandTab
import com.example.model.HardwareConnectionSnapshot
import com.example.model.ServerConfig
import com.example.ui.CommandCenterViewModel
import com.example.ui.copyPlainTextToClipboard
import com.example.ui.screens.PreflightSelfCheckDialog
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndHardeningTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SignedAuditLogStore(context).clear()
    }

    @Test
    fun signedAuditLogStore_chainsHashesPersistsAndDetectsTampering() {
        val store = SignedAuditLogStore(context)
        val r1 = store.append(AuditEntry("10:00:01", "queued", "git status -sb"))
        val r2 = store.append(AuditEntry("10:00:05", "approved_signed", "git status -sb"))
        val r3 = store.append(AuditEntry("10:00:09", "completed", "exit 0"))

        assertEquals(r1.entryHash, r2.prevHash)
        assertEquals(r2.entryHash, r3.prevHash)

        // Fresh store instance simulates app restart
        val reloadedStore = SignedAuditLogStore(context)
        val ok = reloadedStore.verifyChain()
        assertTrue(ok.verified)
        assertEquals(3, ok.recordCount)
        assertNull(ok.firstBrokenSeq)
        assertEquals(0, ok.signatureFailures)
        assertTrue(reloadedStore.exportVerifiedJson().contains("android-automation.signed-audit.v1"))

        // Tamper with record #2 summary directly in SharedPreferences
        val prefs = context.getSharedPreferences(SignedAuditLogStore.PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray(prefs.getString(SignedAuditLogStore.KEY_RECORDS, "[]"))
        arr.getJSONObject(1).put("summary", "rm -rf /")
        prefs.edit().putString(SignedAuditLogStore.KEY_RECORDS, arr.toString()).commit()

        val afterTamper = SignedAuditLogStore(context).verifyChain()
        assertFalse(afterTamper.verified)
        assertEquals(2L, afterTamper.firstBrokenSeq)
    }

    @Test
    fun backupEncryptionHelper_signsVerifiesAndRejectsTamperedBackupPayloads() {
        val target = BackupTarget(
            id = "sig_bk1",
            label = "Signed USB",
            kind = BackupTargetKind.USB_EXTERNAL,
            treeUri = "content://example/usb",
            compressZlib = true,
            maskPii = false
        )
        val json = BackupAutomationStore.buildBackupBundleJson(context, target)
        val compressed = CompressionEngine.compressText(json).compressedBytes
        val signed = BackupEncryptionHelper.signBackupEnvelope(compressed)
        assertTrue(BackupEncryptionHelper.isSignedEnvelope(signed))

        // Full signed + encrypted round-trip restore
        val encrypted = BackupEncryptionHelper.encryptWithPassphrase(signed, "strong-pass-42")
        val restored = BackupAutomationStore.restoreBackupBundle(context, encrypted, "strong-pass-42")
        assertTrue(restored.isSuccess)

        // Tamper with payload bytes inside signed envelope -> must reject with BackupTamperedException
        val tamperedJson = org.json.JSONObject(signed.toString(Charsets.UTF_8)).apply {
            put("payloadB64", android.util.Base64.encodeToString("tampered!".toByteArray(), android.util.Base64.NO_WRAP))
        }.toString().toByteArray(Charsets.UTF_8)
        val tamperedResult = BackupAutomationStore.restoreBackupBundle(context, tamperedJson)
        assertTrue(tamperedResult.isFailure)
        assertTrue(tamperedResult.exceptionOrNull() is BackupEncryptionHelper.BackupTamperedException)

        // Tamper with signature while keeping valid digest -> must also reject
        val badSigJson = org.json.JSONObject(signed.toString(Charsets.UTF_8)).apply {
            put("signatureB64", android.util.Base64.encodeToString(ByteArray(64) { 0x42 }, android.util.Base64.NO_WRAP))
        }.toString().toByteArray(Charsets.UTF_8)
        val badSigResult = BackupEncryptionHelper.verifyAndUnwrapSignedEnvelope(badSigJson)
        assertTrue(badSigResult.isFailure)
        assertTrue(badSigResult.exceptionOrNull() is BackupEncryptionHelper.BackupTamperedException)
    }

    @Test
    fun appShortcutManager_parsesShortcutLaunchDirectives() {
        assertNull(AppShortcutManager.parseLaunchDirective(null))
        assertNull(AppShortcutManager.parseLaunchDirective(Intent(Intent.ACTION_MAIN)))

        val intent = Intent(Intent.ACTION_VIEW).apply {
            putExtra(AppShortcutManager.EXTRA_SHORTCUT_PLAYBOOK_ID, "sc_bt_device_audit")
            putExtra(AppShortcutManager.EXTRA_SHORTCUT_TAB, "JOBS")
            putExtra(AppShortcutManager.EXTRA_SHORTCUT_OPEN_PREFLIGHT, true)
        }
        val parsed = AppShortcutManager.parseLaunchDirective(intent)
        assertNotNull(parsed)
        assertEquals("sc_bt_device_audit", parsed?.playbookId)
        assertEquals("JOBS", parsed?.tabWire)
        assertEquals(true, parsed?.openPreflight)
    }

    @Test
    fun preflightSelfCheckEngine_runsAll8ProbesAndProducesZeroPiiReport() = runBlocking {
        SignedAuditLogStore(context).append(AuditEntry("12:00:00", "init", "clean startup"))
        val report = PreflightSelfCheckEngine.runAllChecks(
            context = context,
            serverConfig = ServerConfig(host = "100.64.0.10", port = 3000, authToken = "super-secret-bearer-token-xyz"),
            mcpComponents = emptyList(),
            hardwareSnapshot = HardwareConnectionSnapshot(),
            probeEndpoints = false
        )
        assertEquals(8, report.checks.size)
        assertEquals(0, report.failCount)
        assertTrue(report.checks.any { it.id == "signed_audit" && it.status == PreflightStatus.PASS })
        assertTrue(report.checks.any { it.id == "backup_integrity" && it.status == PreflightStatus.PASS })
        val text = report.toPlainTextReport()
        assertTrue(text.contains("Preflight Self-Check"))
        assertFalse("Zero-PII report must never contain bearer token", text.contains("super-secret-bearer-token-xyz"))
    }

    @Test
    fun commandCenterViewModel_handlesShortcutAndDeepLinkDirectives() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CommandCenterViewModel(app)

        vm.handleShortcutDirective(ShortcutLaunchDirective(playbookId = "sc_appsec_sast_secrets_gate", tabWire = "JOBS"))
        assertEquals(CommandTab.JOBS, vm.uiState.value.activeTab)
        assertEquals("sc_appsec_sast_secrets_gate", vm.uiState.value.pendingAutoPlaybookId)

        vm.handleDeepLinkUri("androidautomation://tab/FILES")
        assertEquals(CommandTab.FILES, vm.uiState.value.activeTab)

        vm.handleDeepLinkUri("androidautomation://playbook/sc_nfc_tag_dispatch")
        assertEquals("sc_nfc_tag_dispatch", vm.uiState.value.pendingAutoPlaybookId)

        // Public IP deep-link onboarding must be rejected cleanly by TailscaleSecurity
        vm.handleDeepLinkUri("server-commander://connect?host=8.8.8.8&port=3000&token=abcdef0123456789abcdef0123456789")
        assertTrue(vm.uiState.value.bannerFeedback?.contains("rejected", ignoreCase = true) == true)

        vm.handleDeepLinkUri("androidautomation://preflight")
        assertTrue(vm.uiState.value.showPreflightDialog)
        vm.dismissPreflightDialog()
        assertFalse(vm.uiState.value.showPreflightDialog)
    }

    @Test
    fun clipboardHelper_copiesPlainTextWithoutDeprecatedComposeApi() {
        copyPlainTextToClipboard(context, "git status --short", "Test Label")
        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
        assertEquals("git status --short", cm?.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun composeUi_preflightSelfCheckDialogRendersChecksAndTriggersActions() {
        var rerunCount = 0
        var dismissed = false
        val report = PreflightReport(
            checks = listOf(
                PreflightCheckItem("keystore_aes", "AES-256-GCM Secret Cipher", PreflightStatus.PASS, "Round-trip verified.", 4L),
                PreflightCheckItem("network_policy", "Network Security Policy", PreflightStatus.WARN, "Use HTTPS via Tailscale Serve.", 2L)
            ),
            totalDurationMs = 6L
        )

        composeRule.setContent {
            AndroidAutomationTheme {
                PreflightSelfCheckDialog(
                    report = report,
                    isRunning = false,
                    onRunChecks = { rerunCount++ },
                    onNotify = {},
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Preflight Self-Check").assertIsDisplayed()
        composeRule.onNodeWithText("1 PASS").assertIsDisplayed()
        composeRule.onNodeWithText("1 WARN").assertIsDisplayed()
        composeRule.onNodeWithText("AES-256-GCM Secret Cipher").assertIsDisplayed()
        composeRule.onNodeWithTag("preflight_run_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, rerunCount)
        composeRule.onNodeWithTag("preflight_copy_button").performClick()
        composeRule.onNodeWithTag("preflight_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }
}
