package com.example.domain

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.nfc.NfcManager
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.core.content.ContextCompat
import com.example.model.BluetoothDeviceEntry
import com.example.model.BluetoothRadioInfo
import com.example.model.HardwareConnectionSnapshot
import com.example.model.NetworkServiceInfo
import com.example.model.NfcRadioInfo
import com.example.model.NfcTagEvent
import com.example.model.StorageVolumeEntry
import com.example.model.UsbDeviceEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Play-compliant hardware & connectivity inspector (zero broad storage or location permissions).
 * Identifies active internet transports, VPN/Tailscale overlays, DNS servers, link speeds,
 * physically attached USB peripherals/drives, mounted removable storage volumes,
 * Bluetooth radios/devices, and NFC reader state.
 */
object NetworkAndUsbDetector {

    fun inspectAll(
        context: Context,
        readerModeActive: Boolean = false,
        lastTag: NfcTagEvent? = null,
        existingBleDevices: List<BluetoothDeviceEntry> = emptyList()
    ): HardwareConnectionSnapshot = HardwareConnectionSnapshot(
        network = inspectNetwork(context),
        usbDevices = inspectUsbDevices(context),
        storageVolumes = inspectStorageVolumes(context),
        bluetooth = inspectBluetooth(context, existingBleDevices),
        nfc = inspectNfc(context, readerModeActive, lastTag)
    )

    fun hasBluetoothConnectPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun hasBluetoothScanPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    @SuppressLint("MissingPermission")
    fun inspectBluetooth(
        context: Context,
        existingBleDevices: List<BluetoothDeviceEntry> = emptyList()
    ): BluetoothRadioInfo {
        val btMgr = runCatching { context.getSystemService(BluetoothManager::class.java) }.getOrNull()
        val adapter = btMgr?.adapter
        val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        if (adapter == null) {
            return BluetoothRadioInfo(
                isSupported = false,
                isEnabled = false,
                permissionGranted = hasBluetoothConnectPermission(context),
                scannedAt = now
            )
        }
        val canConnect = hasBluetoothConnectPermission(context)
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        val bonded = if (canConnect && enabled) {
            runCatching {
                adapter.bondedDevices.orEmpty().map { dev ->
                    val devName = runCatching { dev.name }.getOrNull().orEmpty().ifBlank { "Bluetooth Device" }
                    val devAddr = runCatching { dev.address }.getOrNull().orEmpty()
                    val majorClass = runCatching { dev.bluetoothClass?.majorDeviceClass }.getOrNull() ?: 0
                    val connectedHint = isBluetoothDeviceConnected(dev)
                    BluetoothDeviceEntry(
                        name = devName,
                        address = devAddr,
                        bondStateLabel = "Bonded",
                        deviceClassLabel = classifyBluetoothMajor(majorClass),
                        isConnectedHint = connectedHint,
                        rssi = null,
                        source = "Bonded"
                    )
                }.sortedByDescending { it.isConnectedHint }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return BluetoothRadioInfo(
            isSupported = true,
            isEnabled = enabled,
            permissionGranted = canConnect,
            bondedDevices = bonded,
            bleDiscoveredDevices = existingBleDevices,
            isScanningBle = false,
            scannedAt = now
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun scanBleDevices(
        context: Context,
        durationMs: Long = 2800L
    ): List<BluetoothDeviceEntry> = withContext(Dispatchers.Main) {
        val btMgr = runCatching { context.getSystemService(BluetoothManager::class.java) }.getOrNull()
        val adapter = btMgr?.adapter
        val scanner = runCatching { adapter?.bluetoothLeScanner }.getOrNull()
        if (adapter == null || scanner == null || !adapter.isEnabled || !hasBluetoothScanPermission(context)) {
            return@withContext emptyList()
        }
        val canReadNames = hasBluetoothConnectPermission(context)
        val found = linkedMapOf<String, BluetoothDeviceEntry>()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                val res = result ?: return
                val dev = res.device ?: return
                val addr = runCatching { dev.address }.getOrNull().orEmpty().ifBlank { "UNKNOWN" }
                val rawName = res.scanRecord?.deviceName ?: if (canReadNames) runCatching { dev.name }.getOrNull() else null
                val devName = rawName.orEmpty().ifBlank { "BLE Device (${addr.takeLast(5)})" }
                val isBonded = canReadNames && runCatching { dev.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                found[addr] = BluetoothDeviceEntry(
                    name = devName,
                    address = addr,
                    bondStateLabel = if (isBonded) "Bonded" else "BLE Nearby",
                    deviceClassLabel = "Low Energy (BLE)",
                    isConnectedHint = false,
                    rssi = res.rssi,
                    source = "BLE Scan"
                )
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        val didStart = runCatching { scanner.startScan(null, settings, cb); true }.getOrDefault(false)
        if (!didStart) return@withContext emptyList()
        try {
            delay(durationMs.coerceIn(500L, 6000L))
        } finally {
            runCatching { scanner.stopScan(cb) }
        }
        found.values.sortedByDescending { it.rssi ?: -120 }
    }

    fun inspectNfc(
        context: Context,
        readerModeActive: Boolean = false,
        lastTag: NfcTagEvent? = null
    ): NfcRadioInfo {
        val nfcMgr = runCatching { context.getSystemService(NfcManager::class.java) }.getOrNull()
        val adapter = nfcMgr?.defaultAdapter ?: return NfcRadioInfo(isSupported = false, isEnabled = false, readerModeActive = false, lastTag = lastTag)
        return NfcRadioInfo(
            isSupported = true,
            isEnabled = runCatching { adapter.isEnabled }.getOrDefault(false),
            readerModeActive = readerModeActive,
            lastTag = lastTag
        )
    }

    fun inspectNetwork(context: Context): NetworkServiceInfo {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val tailscaleIp = TailscaleSecurity.detectLocalTailscaleIPv4()
        val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        val transports = buildList {
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellular")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) add("Bluetooth")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_USB)) add("USB Tethering")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_LOWPAN)
                ) {
                    add("LoWPAN")
                }
            }
            if (tailscaleIp != null && none { it.contains("Tailscale", ignoreCase = true) }) {
                add("Tailscale ($tailscaleIp)")
            }
        }

        val primary = when {
            caps == null -> if (tailscaleIp != null) "Tailscale" else "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_USB) -> "USB Tethering"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Tunnel"
            else -> "Connected"
        }

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }?.take(6).orEmpty()
        val ifNames = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.map { it.name }
                ?.sorted()
                ?.take(8)
                .orEmpty()
        }.getOrDefault(emptyList())

        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true || tailscaleIp != null
        val metered = cm?.isActiveNetworkMetered ?: true
        val hasVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true || tailscaleIp != null

        return NetworkServiceInfo(
            primaryTransport = primary,
            isConnected = connected,
            isValidatedInternet = validated,
            isMetered = metered,
            hasVpn = hasVpn,
            tailscaleIp = tailscaleIp,
            activeTransports = transports,
            downstreamKbps = caps?.linkDownstreamBandwidthKbps ?: 0,
            upstreamKbps = caps?.linkUpstreamBandwidthKbps ?: 0,
            linkDnsServers = dnsServers,
            interfaceNames = ifNames,
            scannedAt = now
        )
    }

    fun inspectUsbDevices(context: Context): List<UsbDeviceEntry> {
        val usbMgr = context.getSystemService(UsbManager::class.java) ?: return emptyList()
        return runCatching {
            usbMgr.deviceList.values.map { dev ->
                val isMassStorage = dev.deviceClass == UsbConstants.USB_CLASS_MASS_STORAGE ||
                    (0 until dev.interfaceCount).any { idx ->
                        dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE
                    }
                val manufacturer = runCatching { dev.manufacturerName }.getOrNull().orEmpty().trim()
                val product = runCatching { dev.productName }.getOrNull().orEmpty().trim()
                val label = listOf(manufacturer, product).filter { it.isNotEmpty() }.joinToString(" ")
                    .ifBlank { "USB Device (${dev.vendorId.toHex4()}:${dev.productId.toHex4()})" }
                UsbDeviceEntry(
                    deviceName = dev.deviceName,
                    displayLabel = label,
                    vendorIdHex = dev.vendorId.toHex4(),
                    productIdHex = dev.productId.toHex4(),
                    deviceClassLabel = classifyUsbDevice(dev.deviceClass, isMassStorage),
                    isStorage = isMassStorage
                )
            }.sortedByDescending { it.isStorage }
        }.getOrDefault(emptyList())
    }

    fun inspectStorageVolumes(context: Context): List<StorageVolumeEntry> {
        val sm = context.getSystemService(StorageManager::class.java) ?: return emptyList()
        val extDirs = context.getExternalFilesDirs(null).filterNotNull()
        return runCatching {
            sm.storageVolumes.mapIndexed { idx, vol ->
                val dirPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    vol.directory?.absolutePath
                } else {
                    extDirs.getOrNull(idx)?.absolutePath
                }
                val (free, total) = dirPath?.let { path ->
                    runCatching {
                        val stat = StatFs(path)
                        stat.availableBytes to stat.totalBytes
                    }.getOrDefault(0L to 0L)
                } ?: (0L to 0L)
                StorageVolumeEntry(
                    description = vol.getDescription(context).ifBlank { if (vol.isRemovable) "Removable Drive" else "Internal Storage" },
                    isRemovable = vol.isRemovable,
                    state = vol.state.orEmpty().ifBlank { "unknown" },
                    freeBytes = free,
                    totalBytes = total
                )
            }.sortedByDescending { it.isRemovable }
        }.getOrDefault(emptyList())
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "—"
        if (bytes < 1024L) return "$bytes B"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) return String.format(Locale.US, "%.1f GB", gb)
        val mb = bytes / (1024.0 * 1024.0)
        if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }

    private fun Int.toHex4(): String = String.format(Locale.US, "%04X", this and 0xFFFF)

    private fun isBluetoothDeviceConnected(device: BluetoothDevice): Boolean = runCatching {
        val m = device.javaClass.getMethod("isConnected")
        (m.invoke(device) as? Boolean) == true
    }.getOrDefault(false)

    private fun classifyBluetoothMajor(majorClass: Int): String = when (majorClass) {
        BluetoothClass.Device.Major.AUDIO_VIDEO -> "Audio / Headset"
        BluetoothClass.Device.Major.COMPUTER -> "Workstation / Host"
        BluetoothClass.Device.Major.PERIPHERAL -> "Input / HID"
        BluetoothClass.Device.Major.PHONE -> "Mobile Device"
        BluetoothClass.Device.Major.WEARABLE -> "Wearable"
        BluetoothClass.Device.Major.NETWORKING -> "Network Access Point"
        else -> "Bluetooth Peripheral"
    }

    private fun classifyUsbDevice(deviceClass: Int, hasMassStorageInterface: Boolean): String {
        if (hasMassStorageInterface) return "Mass Storage / Drive"
        return when (deviceClass) {
            UsbConstants.USB_CLASS_HUB -> "USB Hub"
            UsbConstants.USB_CLASS_COMM, UsbConstants.USB_CLASS_CDC_DATA -> "Serial / Network"
            UsbConstants.USB_CLASS_HID -> "Input (HID)"
            UsbConstants.USB_CLASS_AUDIO -> "Audio"
            UsbConstants.USB_CLASS_VIDEO -> "Video"
            UsbConstants.USB_CLASS_PRINTER -> "Printer"
            UsbConstants.USB_CLASS_WIRELESS_CONTROLLER -> "Wireless Adapter"
            UsbConstants.USB_CLASS_PER_INTERFACE -> "Composite Device"
            else -> "Peripheral ($deviceClass)"
        }
    }
}
