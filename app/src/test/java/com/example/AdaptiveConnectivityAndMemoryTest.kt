package com.example

import android.content.Context
import android.util.Base64
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiProviderKeyStore
import com.example.data.ConnectivityMemoryStore
import com.example.data.KeystoreCipher
import com.example.data.McpClient
import com.example.data.ServerConfigStore
import com.example.data.TailscaleWebSocketClient
import com.example.domain.AdaptiveConnectivityEngine
import com.example.domain.IncidentBundleHelper
import com.example.domain.NetworkAndUsbDetector
import com.example.domain.PreflightCheckItem
import com.example.domain.PreflightReport
import com.example.domain.PreflightStatus
import com.example.model.AdaptiveNetworkPolicy
import com.example.model.AiProvider
import com.example.model.CellularNetworkInfo
import com.example.model.ConnectionState
import com.example.model.ConnectivityFailureSignature
import com.example.model.ConnectivityMemorySnapshot
import com.example.model.McpAuthType
import com.example.model.McpComponent
import com.example.model.McpComponentType
import com.example.model.NetworkQualityTier
import com.example.model.NetworkServiceInfo
import com.example.model.RemediationAction
import com.example.model.ServerConfig
import com.example.model.ServerProfile
import com.example.model.TransportProfileMemory
import com.example.ui.screens.AdaptiveConnectivityCard
import com.example.ui.screens.ServerSettingsDialog
import com.example.ui.theme.AndroidAutomationTheme
import com.example.widget.CommandCenterWidgetProvider
import kotlinx.coroutines.runBlocking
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
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdaptiveConnectivityAndMemoryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ConnectivityMemoryStore(context).clearAll()
        context.getSharedPreferences(ServerConfigStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun connectivityMemoryStore_learnsFromOutcomesAndImprovesRemediationChoiceOverTime() {
        val store = ConnectivityMemoryStore(context)
        val sig = "Cellular (5G NR)+VPN"
        store.recordTransportSample(sig, succeeded = true, latencyMs = 55L, downKbps = 80_000)
        store.recordTransportSample(sig, succeeded = true, latencyMs = 70L, downKbps = 75_000)
        store.recordTransportSample("Wi-Fi", succeeded = false, latencyMs = 900L, wasDrop = true, wasCaptivePortal = true)

        val profiles = ConnectivityMemoryStore(context).loadProfiles()
        val cellProfile = profiles.first { it.signature == sig }
        val wifiProfile = profiles.first { it.signature == "Wi-Fi" }
        assertTrue("Expected 5G+VPN health score (${cellProfile.healthScore}) > degraded Wi-Fi (${wifiProfile.healthScore})", cellProfile.healthScore > wifiProfile.healthScore)
        assertTrue(cellProfile.ewmaLatencyMs in 50.0..75.0)

        // Initially fail action A repeatedly and let action B succeed quickly
        val candidates = listOf(RemediationAction.RESCAN_INTERFACES, RemediationAction.TCP_HOST_PROBE)
        repeat(4) {
            store.recordRemediationOutcome(
                transportSignature = sig,
                failureSignature = ConnectivityFailureSignature.HOST_UNREACHABLE,
                action = RemediationAction.RESCAN_INTERFACES,
                recovered = false,
                recoveryMs = 2_000L
            )
        }
        repeat(4) {
            store.recordRemediationOutcome(
                transportSignature = sig,
                failureSignature = ConnectivityFailureSignature.HOST_UNREACHABLE,
                action = RemediationAction.TCP_HOST_PROBE,
                recovered = true,
                recoveryMs = 120L
            )
        }

        // Reload fresh instance to prove persistence across restarts
        val reloaded = ConnectivityMemoryStore(context)
        val best = reloaded.selectBestRemediation(ConnectivityFailureSignature.HOST_UNREACHABLE, candidates)
        assertEquals(RemediationAction.TCP_HOST_PROBE, best)
        assertEquals(8, reloaded.loadRecentEvents().size)

        // Bounded retention check + clear
        repeat(130) { idx ->
            reloaded.recordRemediationOutcome(
                transportSignature = sig,
                failureSignature = ConnectivityFailureSignature.HIGH_LATENCY,
                action = RemediationAction.THROTTLE_POLLING,
                recovered = true,
                note = "ev_$idx"
            )
        }
        assertEquals(120, reloaded.loadRecentEvents().size)
        reloaded.clearAll()
        assertTrue(reloaded.loadProfiles().isEmpty())
        assertTrue(reloaded.loadRecentEvents().isEmpty())
    }

    @Test
    fun adaptiveConnectivityEngine_classifiesTiersAndMeasuresRealLoopbackTcpLatency() = runBlocking {
        val offline = AdaptiveConnectivityEngine.evaluatePolicy(
            network = NetworkServiceInfo(isConnected = false),
            hostConfigured = true,
            hostReachable = null,
            lastLatencyMs = null
        )
        assertEquals(NetworkQualityTier.OFFLINE, offline.qualityTier)
        assertEquals(0, offline.recommendedPollSeconds)
        assertTrue(offline.preferOfflineCache)

        val portal = AdaptiveConnectivityEngine.evaluatePolicy(
            network = NetworkServiceInfo(isConnected = true, isCaptivePortal = true),
            hostConfigured = true,
            hostReachable = null,
            lastLatencyMs = null
        )
        assertEquals(NetworkQualityTier.CAPTIVE_PORTAL, portal.qualityTier)
        assertEquals(RemediationAction.PROMPT_CAPTIVE_PORTAL, portal.recommendedAction)

        val congested = AdaptiveConnectivityEngine.evaluatePolicy(
            network = NetworkServiceInfo(
                primaryTransport = "Cellular",
                isConnected = true,
                isValidatedInternet = true,
                isMetered = true,
                hasVpn = true,
                isCongested = true,
                linkDnsServers = listOf("1.1.1.1")
            ),
            hostConfigured = true,
            hostReachable = true,
            lastLatencyMs = 120L
        )
        assertEquals(NetworkQualityTier.DEGRADED, congested.qualityTier)
        assertEquals(60, congested.recommendedPollSeconds)
        assertTrue(congested.shouldAutoReconnect)

        val optimal = AdaptiveConnectivityEngine.evaluatePolicy(
            network = NetworkServiceInfo(
                primaryTransport = "Wi-Fi",
                isConnected = true,
                isValidatedInternet = true,
                isMetered = false,
                hasVpn = true,
                linkDnsServers = listOf("100.100.100.100")
            ),
            hostConfigured = true,
            hostReachable = true,
            lastLatencyMs = 28L
        )
        assertEquals(NetworkQualityTier.OPTIMAL, optimal.qualityTier)
        assertEquals(15, optimal.recommendedPollSeconds)

        // Real loopback TCP probe
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val closedPort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        try {
            val lat = AdaptiveConnectivityEngine.probeTcpLatencyMs("127.0.0.1", serverSocket.localPort, 1_500)
            assertNotNull(lat)
            assertTrue(lat!! >= 1L)
            assertNull(AdaptiveConnectivityEngine.probeTcpLatencyMs("127.0.0.1", closedPort, 400))
        } finally {
            serverSocket.close()
        }

        // NetworkAndUsbDetector populates cellular info cleanly under Robolectric
        val detected = NetworkAndUsbDetector.inspectNetwork(context)
        assertNotNull(detected.cellular)
        assertTrue(detected.transportSignature.isNotBlank())
    }

    @Test
    fun serverConfigStore_persistsTlsPinningAndEnforcesFailClosedAfterOneTimeMigration() {
        val prefs = context.getSharedPreferences(ServerConfigStore.PREFS_NAME, Context.MODE_PRIVATE)
        val rawToken = "legacy-bearer-token-at-least-32-chars-long"
        prefs.edit()
            .putString("host", "100.64.0.5")
            .putInt("port", 8443)
            .putString("auth_token", rawToken)
            .commit()

        val store = ServerConfigStore(context)
        // First load migrates legacy plaintext -> KeystoreCipher encrypted and flips migration flag
        val migrated = store.load()
        assertEquals(rawToken, migrated.authToken)
        assertTrue(KeystoreCipher.isEncrypted(prefs.getString("auth_token", "").orEmpty()))

        // Injecting unprefixed plaintext AFTER migration must fail closed (return empty)
        prefs.edit().putString("auth_token", "tampered-unencrypted-token-value-123456789").commit()
        val afterTamper = store.load()
        assertEquals("", afterTamper.authToken)

        // TLS / SPKI / Biometric-bound signing persistence
        val pin = "sha256/" + Base64.encodeToString(ByteArray(32) { 7 }, Base64.NO_WRAP)
        val secureCfg = ServerConfig(
            host = "100.64.0.9",
            port = 8443,
            authToken = rawToken,
            useTls = true,
            spkiPinsCsv = pin
        )
        store.save(secureCfg)
        store.setBiometricBoundSigningEnabled(true)
        val reloaded = store.load()
        assertTrue(reloaded.effectiveUseTls)
        assertTrue(reloaded.baseUrl.startsWith("https://"))
        assertEquals(pin, reloaded.spkiPinsCsv)
        assertTrue(store.isBiometricBoundSigningEnabled())

        store.saveProfiles(listOf(ServerProfile("p1", "Lab TLS", "100.64.0.9", 8443, rawToken, "", true, "", pin)))
        assertEquals(pin, store.loadProfiles().single().spkiPinsCsv)

        // AiProviderKeyStore finalizeLegacyMigration locks out future unprefixed values
        val aiStore = AiProviderKeyStore(context)
        aiStore.finalizeLegacyMigration()
        val aiPrefs = context.getSharedPreferences("android_automation_ai_providers", Context.MODE_PRIVATE)
        aiPrefs.edit().putString("key_${AiProvider.CHATGPT.id}", "sk-plaintext-injected-value-1234567890").commit()
        assertEquals("", aiStore.loadApiKey(AiProvider.CHATGPT))
    }

    @Test
    fun tailscaleWebSocketClient_completesHandshakeReceivesFrameAndRejectsNon101() = runBlocking {
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val exec = Executors.newSingleThreadExecutor()
        val port = serverSocket.localPort
        var serveUpgrade = true
        exec.execute {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                sock.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    var wsKey = ""
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Sec-WebSocket-Key:", ignoreCase = true)) {
                            wsKey = line.substringAfter(':').trim()
                        }
                    }
                    val out = s.getOutputStream()
                    if (!serveUpgrade) {
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray())
                        out.flush()
                        return@use
                    }
                    val accept = java.util.Base64.getEncoder().encodeToString(
                        MessageDigest.getInstance("SHA-1").digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII))
                    )
                    out.write(
                        ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n")
                            .toByteArray(Charsets.US_ASCII)
                    )
                    // Send unmasked text frame "hello-ws"
                    val msg = "hello-ws".toByteArray(Charsets.UTF_8)
                    out.write(byteArrayOf(0x81.toByte(), msg.size.toByte()))
                    out.write(msg)
                    // Send close frame
                    out.write(byteArrayOf(0x88.toByte(), 0x00))
                    out.flush()
                }
            }
        }
        try {
            val frames = mutableListOf<String>()
            TailscaleWebSocketClient.streamSession(
                config = ServerConfig(host = "127.0.0.1", port = port, authToken = "t".repeat(36)),
                path = "/ws/term",
                useTls = false
            ) { frames.add(it) }
            assertEquals(listOf("hello-ws"), frames)

            serveUpgrade = false
            val fail = runCatching {
                TailscaleWebSocketClient.streamSession(
                    config = ServerConfig(host = "127.0.0.1", port = port, authToken = "t".repeat(36)),
                    path = "/ws/term",
                    useTls = false
                ) {}
            }
            assertTrue(fail.exceptionOrNull() is TailscaleWebSocketClient.WebSocketUnsupportedException)
        } finally {
            serverSocket.close()
            exec.shutdownNow()
        }
    }

    @Test
    fun mcpClient_discoversAndInvokesToolsOverLoopbackHttp() = runBlocking {
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val exec = Executors.newCachedThreadPool()
        val port = serverSocket.localPort
        exec.execute {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                exec.execute {
                    sock.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                        var contentLen = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.lowercase().startsWith("content-length:")) {
                                contentLen = line.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        val buf = CharArray(contentLen)
                        var read = 0
                        while (read < contentLen) {
                            val r = reader.read(buf, read, contentLen - read)
                            if (r <= 0) break
                            read += r
                        }
                        val reqBody = String(buf, 0, read).replace("\\/", "/")
                        val respJson = when {
                            reqBody.contains("initialize") ->
                                """{"jsonrpc":"2.0","id":1,"result":{"capabilities":{"tools":{}}}}"""
                            reqBody.contains("tools/list") ->
                                """{"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"ping_host","description":"Ping target host","inputSchema":{"type":"object"}}]}}"""
                            else ->
                                """{"jsonrpc":"2.0","id":3,"result":{"content":[{"type":"text","text":"pong-ok"}]}}"""
                        }
                        val bytes = respJson.toByteArray(Charsets.UTF_8)
                        s.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(bytes)
                            flush()
                        }
                    }
                }
            }
        }
        try {
            val client = McpClient()
            val comp = McpComponent(
                id = "mcp_loopback",
                name = "Loopback MCP",
                description = "Loopback JSON-RPC test MCP server",
                endpointUrl = "http://127.0.0.1:$port/mcp",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.NONE
            )
            val discovered = client.discoverTools(comp, secret = "")
            assertTrue(discovered.isSuccess)
            val tool = discovered.getOrThrow().first.single()
            assertEquals("ping_host", tool.name)

            val invoked = client.invokeTool(comp, tool, "{}", secret = "")
            assertTrue(invoked.success)
            assertTrue(invoked.outputJson.contains("pong-ok"))
        } finally {
            serverSocket.close()
            exec.shutdownNow()
        }
    }

    @Test
    fun incidentBundleAndWidgetStatusColor_produceVerifiedRedactedOutputs() {
        val report = PreflightReport(
            checks = listOf(PreflightCheckItem("key", "Keystore", PreflightStatus.PASS, "AES-256-GCM OK", durationMs = 4L)),
            totalDurationMs = 12L
        )
        val mem = ConnectivityMemorySnapshot(
            profiles = listOf(TransportProfileMemory("Cellular (5G NR)", successCount = 9, failureCount = 1, ewmaLatencyMs = 45.0)),
            currentPolicy = AdaptiveNetworkPolicy(NetworkQualityTier.OPTIMAL, ConnectivityFailureSignature.NONE, RemediationAction.BOOST_POLLING, 15, false, false, "Healthy"),
            totalRecoveriesLearned = 3,
            totalRemediationsRun = 4
        )
        val bundle = IncidentBundleHelper.buildVerifiedIncidentBundle(
            hostLabel = "100.64.0.1",
            verifiedAuditSummary = "Verified: true · Records: 5 · Email: ops@example.com",
            preflightReport = report,
            connectivityMemory = mem,
            driftSummary = "- git-status saved 12:00",
            applyPiiMask = true
        )
        assertTrue(bundle.contains("Signed Audit Chain Integrity"))
        assertTrue(bundle.contains("Cellular (5G NR)"))
        assertTrue(bundle.contains("Preflight Self-Check"))
        assertFalse(bundle.contains("ops@example.com"))

        assertEquals("#FF5252", CommandCenterWidgetProvider.resolveStatusColorHex("100.64.0.1 · Unreachable"))
        assertEquals("#FFB300", CommandCenterWidgetProvider.resolveStatusColorHex("100.64.0.1 · 2 pending · Drift:1"))
        assertEquals("#00C853", CommandCenterWidgetProvider.resolveStatusColorHex("100.64.0.1 · 0 pending · Connected"))
    }

    @Test
    fun composeUi_adaptiveConnectivityCardAndServerSettingsTlsPinning() {
        var autoHealToggled = false
        var remediated = false
        var exported = false
        var reset = false

        val net = NetworkServiceInfo(
            primaryTransport = "Cellular",
            isConnected = true,
            isValidatedInternet = true,
            isMetered = true,
            hasVpn = true,
            availableTransports = listOf("Cellular", "VPN"),
            signalStrengthDbm = -88,
            cellular = CellularNetworkInfo(
                carrierName = "CarrierX",
                generationLabel = "5G NR",
                dataStateLabel = "Connected",
                simStateLabel = "Ready",
                phoneTypeLabel = "GSM",
                isRoaming = false,
                signalDbm = -88
            )
        )
        val mem = ConnectivityMemorySnapshot(
            autoHealEnabled = true,
            profiles = listOf(TransportProfileMemory("Cellular (5G NR)+VPN", successCount = 5, failureCount = 0, ewmaLatencyMs = 42.0)),
            currentPolicy = AdaptiveNetworkPolicy(NetworkQualityTier.OPTIMAL, ConnectivityFailureSignature.NONE, RemediationAction.BOOST_POLLING, 15, false, false, "Healthy link."),
            lastProbeLatencyMs = 42L,
            totalRecoveriesLearned = 2,
            totalRemediationsRun = 2
        )

        composeRule.setContent {
            AndroidAutomationTheme {
                AdaptiveConnectivityCard(
                    network = net,
                    memory = mem,
                    lastSyncedLabel = "12:30:00",
                    onToggleAutoHeal = { autoHealToggled = true },
                    onRunSmartRemediation = { remediated = true },
                    onExportVerifiedBundle = { exported = true },
                    onResetMemory = { reset = true }
                )
            }
        }
        composeRule.onNodeWithText("CarrierX · 5G NR").assertIsDisplayed()
        composeRule.onNodeWithTag("adaptive_auto_heal_switch").performClick()
        composeRule.onNodeWithTag("adaptive_run_remediation_button").performClick()
        composeRule.onNodeWithTag("adaptive_export_bundle_button").performClick()
        composeRule.onNodeWithTag("adaptive_reset_memory_button").performClick()
        assertTrue(autoHealToggled)
        assertTrue(remediated)
        assertTrue(exported)
        assertTrue(reset)
    }

    @Test
    fun composeUi_serverSettingsRejectsInvalidSpkiPinAndTogglesBioSigning() {
        var bioToggled = false
        composeRule.setContent {
            AndroidAutomationTheme {
                ServerSettingsDialog(
                    currentConfig = ServerConfig(host = "100.64.0.10", port = 8443, authToken = "a".repeat(36)),
                    localTailscaleIp = "100.64.0.10",
                    pollIntervalSeconds = 15,
                    connectionState = ConnectionState.Preview,
                    onToggleBiometricBoundSigning = { bioToggled = it },
                    onDismiss = {},
                    onSaveAndConnect = {},
                    onPollIntervalChange = {},
                    onDisconnect = {},
                    onClearTokens = {}
                )
            }
        }
        composeRule.onNodeWithTag("settings_bio_signing_switch").performScrollTo().performClick()
        assertTrue(bioToggled)

        composeRule.onNodeWithTag("toggle_tls_pinning_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_spki_pins_input").performScrollTo().performTextInput("invalid-pin")
        composeRule.onNodeWithTag("settings_connect_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun composeUi_serverSettingsEnablesConnectWithValidSpkiPin() {
        val validPin = "sha256/" + java.util.Base64.getEncoder().encodeToString(ByteArray(32) { 3 })
        composeRule.setContent {
            AndroidAutomationTheme {
                ServerSettingsDialog(
                    currentConfig = ServerConfig(
                        host = "100.64.0.10",
                        port = 8443,
                        authToken = "a".repeat(36),
                        useTls = true,
                        spkiPinsCsv = validPin
                    ),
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
        composeRule.onNodeWithTag("settings_connect_button").performScrollTo().assertIsEnabled()
    }
}
