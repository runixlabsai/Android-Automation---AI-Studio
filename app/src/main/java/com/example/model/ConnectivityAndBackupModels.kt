package com.example.model

enum class BackupTargetKind(val wireValue: String, val label: String) {
    CLOUD_FOLDER("cloud", "Cloud / Drive"),
    USB_EXTERNAL("usb", "USB / External Drive"),
    LOCAL_ARCHIVE("local", "Local Folder");

    companion object {
        fun fromWire(value: String?): BackupTargetKind =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: LOCAL_ARCHIVE
    }
}

enum class BackupSchedule(val wireValue: String, val label: String, val intervalHours: Long) {
    MANUAL("manual", "Manual only", 0L),
    HOURLY_6("6h", "Every 6h", 6L),
    DAILY("daily", "Daily", 24L),
    WEEKLY("weekly", "Weekly", 168L);

    companion object {
        fun fromWire(value: String?): BackupSchedule =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: MANUAL
    }
}

data class CellularNetworkInfo(
    val carrierName: String = "",
    val generationLabel: String = "Unknown",
    val dataStateLabel: String = "Unknown",
    val simStateLabel: String = "Unknown",
    val phoneTypeLabel: String = "Unknown",
    val isRoaming: Boolean = false,
    val signalDbm: Int? = null
)

data class NetworkServiceInfo(
    val primaryTransport: String = "Offline",
    val isConnected: Boolean = false,
    val isValidatedInternet: Boolean = false,
    val isMetered: Boolean = true,
    val hasVpn: Boolean = false,
    val tailscaleIp: String? = null,
    val activeTransports: List<String> = emptyList(),
    val availableTransports: List<String> = emptyList(),
    val downstreamKbps: Int = 0,
    val upstreamKbps: Int = 0,
    val linkDnsServers: List<String> = emptyList(),
    val interfaceNames: List<String> = emptyList(),
    val privateDnsActive: Boolean = false,
    val privateDnsServerName: String = "",
    val linkMtu: Int = 0,
    val isCaptivePortal: Boolean = false,
    val isCongested: Boolean = false,
    val isSuspended: Boolean = false,
    val isRoaming: Boolean = false,
    val signalStrengthDbm: Int? = null,
    val cellular: CellularNetworkInfo? = null,
    val scannedAt: String = ""
) {
    /** Stable signature key for persistent connectivity learning across sessions. */
    val transportSignature: String
        get() {
            val base = when {
                primaryTransport == "Cellular" && cellular != null && cellular.generationLabel != "Unknown" ->
                    "Cellular (${cellular.generationLabel})"
                else -> primaryTransport
            }
            return if (hasVpn && !base.contains("VPN", ignoreCase = true) && base != "Tailscale") {
                "$base+VPN"
            } else {
                base
            }
        }
}

enum class NetworkQualityTier(val label: String) {
    OPTIMAL("Optimal"),
    DEGRADED("Degraded"),
    ROAMING_CONSTRAINED("Roaming"),
    CAPTIVE_PORTAL("Captive Portal"),
    NO_VPN_TUNNEL("No VPN Tunnel"),
    OFFLINE("Offline")
}

enum class ConnectivityFailureSignature(val wireValue: String, val label: String) {
    NONE("none", "Healthy"),
    OFFLINE_NO_TRANSPORT("offline", "No Active Transport"),
    CAPTIVE_PORTAL("captive_portal", "Captive Portal"),
    UNVALIDATED_LINK("unvalidated", "Unvalidated Internet"),
    CONGESTED_LINK("congested", "Congested / Suspended Link"),
    ROAMING_METERED("roaming", "Roaming / Metered Constraint"),
    VPN_TUNNEL_MISSING("vpn_missing", "Tailscale / VPN Tunnel Missing"),
    DNS_MISSING("dns_missing", "DNS Servers Unavailable"),
    HOST_UNREACHABLE("host_unreachable", "Host Unreachable"),
    HIGH_LATENCY("high_latency", "High Link Latency");

    companion object {
        fun fromWire(value: String?): ConnectivityFailureSignature =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NONE
    }
}

enum class RemediationAction(val wireValue: String, val label: String) {
    RESCAN_INTERFACES("rescan_interfaces", "Rescan Interfaces & Radios"),
    PREFER_FALLBACK_TRANSPORT("prefer_fallback", "Probe Fallback Transport"),
    RECONNECT_WITH_BACKOFF("reconnect_backoff", "Reconnect with Adaptive Backoff"),
    THROTTLE_POLLING("throttle_polling", "Reduce Auto-Refresh Rate"),
    BOOST_POLLING("boost_polling", "Restore Fast Auto-Refresh"),
    PROMPT_CAPTIVE_PORTAL("captive_prompt", "Notify Captive Portal Login"),
    PROMPT_VPN_TUNNEL("vpn_prompt", "Remind Tailscale / VPN Check"),
    TCP_HOST_PROBE("tcp_probe", "Run TCP Reachability Probe"),
    OFFLINE_STANDBY("offline_standby", "Switch to Cached Standby");

    companion object {
        fun fromWire(value: String?): RemediationAction =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: RESCAN_INTERFACES
    }
}

data class TransportProfileMemory(
    val signature: String,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val droppedCount: Int = 0,
    val captivePortalCount: Int = 0,
    val ewmaLatencyMs: Double = 0.0,
    val ewmaDownKbps: Double = 0.0,
    val lastLatencyMs: Long = 0L,
    val lastSeenAt: String = "",
    val lastOutcomeOk: Boolean = true
) {
    val totalSamples: Int get() = successCount + failureCount
    val reliabilityPercent: Int
        get() = if (totalSamples == 0) 50 else ((successCount * 100.0) / totalSamples).toInt().coerceIn(0, 100)

    /** Composite 0–100 health score blending reliability, latency, drops, and captive portals. */
    val healthScore: Int
        get() {
            val reliabilityPart = reliabilityPercent * 0.65
            val latencyPenalty = when {
                ewmaLatencyMs <= 0.0 -> 0.0
                ewmaLatencyMs < 80.0 -> 0.0
                ewmaLatencyMs < 250.0 -> 8.0
                ewmaLatencyMs < 600.0 -> 18.0
                else -> 28.0
            }
            val dropPenalty = (droppedCount * 3.0).coerceAtMost(18.0)
            val portalPenalty = (captivePortalCount * 5.0).coerceAtMost(20.0)
            return (reliabilityPart + 35.0 - latencyPenalty - dropPenalty - portalPenalty).toInt().coerceIn(0, 100)
        }
}

data class RemediationStats(
    val failureSignature: ConnectivityFailureSignature,
    val action: RemediationAction,
    val attempts: Int = 0,
    val recoveries: Int = 0,
    val ewmaRecoveryMs: Double = 0.0,
    val lastUsedAt: String = ""
) {
    val successRate: Double
        get() = if (attempts == 0) 0.5 else recoveries.toDouble() / attempts.toDouble()
}

data class ConnectivityLearningEvent(
    val timestamp: String,
    val transportSignature: String,
    val failureSignature: ConnectivityFailureSignature,
    val actionTaken: RemediationAction,
    val recovered: Boolean,
    val latencyMs: Long = 0L,
    val note: String = ""
)

data class AdaptiveNetworkPolicy(
    val qualityTier: NetworkQualityTier = NetworkQualityTier.OFFLINE,
    val activeFailure: ConnectivityFailureSignature = ConnectivityFailureSignature.OFFLINE_NO_TRANSPORT,
    val recommendedAction: RemediationAction = RemediationAction.OFFLINE_STANDBY,
    val recommendedPollSeconds: Int = 0,
    val shouldAutoReconnect: Boolean = false,
    val preferOfflineCache: Boolean = true,
    val reason: String = "No active network detected."
)

data class ConnectivityMemorySnapshot(
    val autoHealEnabled: Boolean = true,
    val profiles: List<TransportProfileMemory> = emptyList(),
    val remediationStats: List<RemediationStats> = emptyList(),
    val recentEvents: List<ConnectivityLearningEvent> = emptyList(),
    val currentPolicy: AdaptiveNetworkPolicy = AdaptiveNetworkPolicy(),
    val lastProbeLatencyMs: Long? = null,
    val totalRecoveriesLearned: Int = 0,
    val totalRemediationsRun: Int = 0
)

data class UsbDeviceEntry(
    val deviceName: String,
    val displayLabel: String,
    val vendorIdHex: String,
    val productIdHex: String,
    val deviceClassLabel: String,
    val isStorage: Boolean
)

data class StorageVolumeEntry(
    val description: String,
    val isRemovable: Boolean,
    val state: String,
    val freeBytes: Long,
    val totalBytes: Long
)

data class BluetoothDeviceEntry(
    val name: String,
    val address: String,
    val bondStateLabel: String,
    val deviceClassLabel: String,
    val isConnectedHint: Boolean = false,
    val rssi: Int? = null,
    val source: String = "Bonded"
)

data class BluetoothRadioInfo(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val permissionGranted: Boolean = false,
    val bondedDevices: List<BluetoothDeviceEntry> = emptyList(),
    val bleDiscoveredDevices: List<BluetoothDeviceEntry> = emptyList(),
    val isScanningBle: Boolean = false,
    val scannedAt: String = ""
)

data class NfcTagEvent(
    val tagUidHex: String,
    val techList: List<String>,
    val ndefRecords: List<String>,
    val parsedActionSummary: String,
    val timestamp: String
)

data class NfcRadioInfo(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val readerModeActive: Boolean = false,
    val lastTag: NfcTagEvent? = null
)

data class HardwareConnectionSnapshot(
    val network: NetworkServiceInfo = NetworkServiceInfo(),
    val usbDevices: List<UsbDeviceEntry> = emptyList(),
    val storageVolumes: List<StorageVolumeEntry> = emptyList(),
    val bluetooth: BluetoothRadioInfo = BluetoothRadioInfo(),
    val nfc: NfcRadioInfo = NfcRadioInfo()
)

enum class AutomationTriggerKind(val wireValue: String, val label: String) {
    USB_ATTACH("usb_attach", "USB Drive / Peripheral Attach"),
    BLUETOOTH_CONNECT("bt_connect", "Bluetooth Device Connect"),
    NFC_TAG_TAP("nfc_tap", "NFC Tag Tap"),
    WIFI_CONNECTED("wifi_up", "Wi-Fi Network Available"),
    VPN_ACTIVE("vpn_up", "Tailscale / VPN Tunnel Active"),
    POSTURE_DRIFT("drift", "Host Posture Drift");

    companion object {
        fun fromWire(value: String?): AutomationTriggerKind =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: USB_ATTACH
    }
}

enum class AutomationTriggerAction(val wireValue: String, val label: String) {
    RUN_PLAYBOOK("playbook", "Execute Playbook"),
    QUEUE_SCRIPT("script", "Queue Command Script"),
    RUN_BACKUPS("backup", "Run Enabled Backups"),
    LAUNCH_SWARM("swarm", "Launch Parallel Swarm"),
    IMPORT_ONBOARDING("onboarding", "Parse Host Onboarding");

    companion object {
        fun fromWire(value: String?): AutomationTriggerAction =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: RUN_PLAYBOOK
    }
}

data class AutomationTriggerRule(
    val id: String,
    val name: String,
    val triggerKind: AutomationTriggerKind,
    val matchFilter: String = "",
    val actionKind: AutomationTriggerAction,
    val targetIdOrPayload: String,
    val requireApprovalGate: Boolean = true,
    val enabled: Boolean = true,
    val lastFiredAt: String = "",
    val fireCount: Int = 0
)

data class PredictiveRecommendation(
    val id: String,
    val title: String,
    val reason: String,
    val confidencePercent: Int,
    val triggerSignal: String,
    val suggestedActionKind: AutomationTriggerAction,
    val targetIdOrPayload: String
)

data class BackupTarget(
    val id: String,
    val label: String,
    val kind: BackupTargetKind,
    val treeUri: String,
    val compressZlib: Boolean = true,
    val maskPii: Boolean = true,
    val includeMcpRegistry: Boolean = true,
    val includeDevWorkspaces: Boolean = true,
    val includeProfiles: Boolean = true,
    val enabled: Boolean = true,
    val lastRunAt: String = "",
    val lastStatus: String = "Not run yet",
    val lastSizeBytes: Long = 0L
)

data class BackupRunLog(
    val timestamp: String,
    val targetLabel: String,
    val fileName: String,
    val sizeBytes: Long,
    val success: Boolean,
    val message: String
)

data class BackupAutomationSettings(
    val schedule: BackupSchedule = BackupSchedule.MANUAL,
    val wifiOnly: Boolean = true,
    val autoBackupOnUsbAttach: Boolean = false,
    val retentionCount: Int = 5,
    val requiresCharging: Boolean = false,
    val encryptWithPassphrase: Boolean = false,
    val hasEncryptionPassphrase: Boolean = false
)

data class RestoredBackupSummary(
    val mcpRestored: Int,
    val devSystemsRestored: Int,
    val profilesRestored: Int,
    val vaultMarkdown: String,
    val createdAt: String
)
