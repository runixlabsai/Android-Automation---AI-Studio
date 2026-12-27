package com.example.domain

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.nfc.NfcAdapter
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Observes live network transitions (Wi-Fi/Cellular/VPN/Tailscale) via NetworkCallback
 * and USB, Bluetooth ACL/radio, and NFC adapter state events via BroadcastReceiver while active.
 */
class HardwareConnectionMonitor(
    private val context: Context,
    private val onNetworkChanged: () -> Unit,
    private val onUsbAttached: () -> Unit,
    private val onUsbDetached: () -> Unit,
    private val onBluetoothChanged: (deviceLabel: String, connected: Boolean) -> Unit = { _, _ -> },
    private val onNfcChanged: () -> Unit = {}
) {
    private var started = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var transportCallback: ConnectivityManager.NetworkCallback? = null
    private var hwReceiver: BroadcastReceiver? = null

    fun start() {
        if (started) return
        started = true

        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = onNetworkChanged()
                override fun onLost(network: Network) = onNetworkChanged()
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
                    onNetworkChanged()
                override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) =
                    onNetworkChanged()
            }
            cm?.registerDefaultNetworkCallback(cb)
            networkCallback = cb

            // Track secondary / standby transports (e.g., Cellular ready when Wi-Fi degrades, VPN tunnel flips)
            val allCb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = onNetworkChanged()
                override fun onLost(network: Network) = onNetworkChanged()
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
                    onNetworkChanged()
            }
            val request = android.net.NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .addTransportType(NetworkCapabilities.TRANSPORT_USB)
                .addTransportType(NetworkCapabilities.TRANSPORT_BLUETOOTH)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            cm?.registerNetworkCallback(request, allCb)
            transportCallback = allCb
        }

        runCatching {
            val receiver = object : BroadcastReceiver() {
                @SuppressLint("MissingPermission")
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (intent?.action) {
                        UsbManager.ACTION_USB_DEVICE_ATTACHED,
                        Intent.ACTION_MEDIA_MOUNTED -> onUsbAttached()
                        UsbManager.ACTION_USB_DEVICE_DETACHED,
                        Intent.ACTION_MEDIA_EJECT -> onUsbDetached()
                        BluetoothDevice.ACTION_ACL_CONNECTED -> {
                            val label = extractBluetoothDeviceLabel(intent)
                            onBluetoothChanged(label, true)
                        }
                        BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                            val label = extractBluetoothDeviceLabel(intent)
                            onBluetoothChanged(label, false)
                        }
                        BluetoothAdapter.ACTION_STATE_CHANGED -> onBluetoothChanged("radio", false)
                        NfcAdapter.ACTION_ADAPTER_STATE_CHANGED -> onNfcChanged()
                        ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED -> onNetworkChanged()
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    addAction(ConnectivityManager.ACTION_RESTRICT_BACKGROUND_CHANGED)
                }
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            hwReceiver = receiver
        }
    }

    @SuppressLint("MissingPermission")
    private fun extractBluetoothDeviceLabel(intent: Intent): String {
        @Suppress("DEPRECATION")
        val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val canReadName = NetworkAndUsbDetector.hasBluetoothConnectPermission(context)
        val name = if (canReadName) runCatching { dev?.name }.getOrNull().orEmpty() else ""
        val addr = runCatching { dev?.address }.getOrNull().orEmpty()
        return listOf(name, addr).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Bluetooth Device" }
    }

    fun stop() {
        if (!started) return
        started = false
        val cm = runCatching { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
        networkCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        transportCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        transportCallback = null
        hwReceiver?.let { receiver ->
            runCatching { context.unregisterReceiver(receiver) }
        }
        hwReceiver = null
    }
}
