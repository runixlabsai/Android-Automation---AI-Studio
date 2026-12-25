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

data class NetworkServiceInfo(
    val primaryTransport: String = "Offline",
    val isConnected: Boolean = false,
    val isValidatedInternet: Boolean = false,
    val isMetered: Boolean = true,
    val hasVpn: Boolean = false,
    val tailscaleIp: String? = null,
    val activeTransports: List<String> = emptyList(),
    val downstreamKbps: Int = 0,
    val upstreamKbps: Int = 0,
    val linkDnsServers: List<String> = emptyList(),
    val interfaceNames: List<String> = emptyList(),
    val scannedAt: String = ""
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

data class HardwareConnectionSnapshot(
    val network: NetworkServiceInfo = NetworkServiceInfo(),
    val usbDevices: List<UsbDeviceEntry> = emptyList(),
    val storageVolumes: List<StorageVolumeEntry> = emptyList()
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
    val autoBackupOnUsbAttach: Boolean = false
)
