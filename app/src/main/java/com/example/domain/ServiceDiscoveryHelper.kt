package com.example.domain

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

enum class DiscoveredKind(val label: String) {
    SERVER_COMMANDER("Server Commander"),
    MCP_SERVER("MCP Bridge"),
    WEB_IDE("Web IDE / code-server"),
    REMOTE_DESKTOP("Remote Desktop / VNC"),
    SSH_TERMINAL("SSH Host"),
    LOCAL_AI("Local LLM / Ollama")
}

data class DiscoveredServiceEndpoint(
    val host: String,
    val port: Int,
    val serviceName: String,
    val kind: DiscoveredKind,
    val suggestedUrl: String,
    val source: String
)

/**
 * Discovers live developer/IDE/MCP/Server Commander endpoints across Tailscale/localhost
 * port probes and Android NsdManager (mDNS/Bonjour) on LAN.
 */
object ServiceDiscoveryHelper {

    private data class PortSpec(
        val port: Int,
        val name: String,
        val kind: DiscoveredKind,
        val scheme: String,
        val pathSuffix: String = ""
    )

    private val COMMON_PORTS = listOf(
        PortSpec(3000, "Server Commander", DiscoveredKind.SERVER_COMMANDER, "http"),
        PortSpec(3001, "MCP JSON-RPC Bridge", DiscoveredKind.MCP_SERVER, "http", "/mcp"),
        PortSpec(8080, "code-server / Web IDE", DiscoveredKind.WEB_IDE, "http"),
        PortSpec(8443, "code-server HTTPS", DiscoveredKind.WEB_IDE, "https"),
        PortSpec(6080, "noVNC Browser Desktop", DiscoveredKind.REMOTE_DESKTOP, "http", "/vnc.html"),
        PortSpec(5900, "VNC Desktop", DiscoveredKind.REMOTE_DESKTOP, "vnc"),
        PortSpec(22, "OpenSSH Server", DiscoveredKind.SSH_TERMINAL, "ssh"),
        PortSpec(11434, "Ollama Local LLM", DiscoveredKind.LOCAL_AI, "http")
    )

    suspend fun discoverEndpoints(
        context: Context,
        candidateHosts: List<String>
    ): List<DiscoveredServiceEndpoint> = withContext(Dispatchers.IO) {
        val cleanHosts = candidateHosts
            .map { it.trim() }
            .filter { it.isNotBlank() && TailscaleSecurity.isAllowedServerHost(it) }
            .plus("127.0.0.1")
            .distinct()
            .take(5)

        val portResults = coroutineScope {
            cleanHosts.flatMap { host ->
                COMMON_PORTS.map { spec ->
                    async {
                        if (isTcpReachable(host, spec.port, timeoutMs = 450)) {
                            DiscoveredServiceEndpoint(
                                host = host,
                                port = spec.port,
                                serviceName = "${spec.name} ($host:${spec.port})",
                                kind = spec.kind,
                                suggestedUrl = "${spec.scheme}://$host:${spec.port}${spec.pathSuffix}",
                                source = "Port Probe"
                            )
                        } else null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        val mdnsResults = discoverLanMdns(context, timeoutMs = 1300L)
        (portResults + mdnsResults).distinctBy { "${it.host}:${it.port}:${it.kind}" }
    }

    internal fun isTcpReachable(host: String, port: Int, timeoutMs: Int = 450): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    private suspend fun discoverLanMdns(
        context: Context,
        timeoutMs: Long
    ): List<DiscoveredServiceEndpoint> = withContext(Dispatchers.IO) {
        val manager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull() ?: return@withContext emptyList()

        val found = java.util.Collections.synchronizedList(mutableListOf<DiscoveredServiceEndpoint>())
        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        val serviceTypes = listOf("_http._tcp.", "_ssh._tcp.")

        try {
            serviceTypes.forEach { svcType ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}
                    override fun onServiceFound(service: NsdServiceInfo) {
                        val name = service.serviceName.orEmpty()
                        val kind = when {
                            svcType.contains("ssh") -> DiscoveredKind.SSH_TERMINAL
                            name.contains("mcp", ignoreCase = true) -> DiscoveredKind.MCP_SERVER
                            name.contains("code", ignoreCase = true) || name.contains("zed", ignoreCase = true) -> DiscoveredKind.WEB_IDE
                            else -> DiscoveredKind.SERVER_COMMANDER
                        }
                        @Suppress("DEPRECATION")
                        runCatching {
                            manager.resolveService(service, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(resolved: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val hostAddr = resolved.host?.hostAddress ?: return
                                    val p = resolved.port.takeIf { it in 1..65535 } ?: return
                                    val scheme = if (kind == DiscoveredKind.SSH_TERMINAL) "ssh" else "http"
                                    found.add(
                                        DiscoveredServiceEndpoint(
                                            host = hostAddr,
                                            port = p,
                                            serviceName = resolved.serviceName.ifBlank { "$hostAddr:$p" },
                                            kind = kind,
                                            suggestedUrl = "$scheme://$hostAddr:$p",
                                            source = "mDNS"
                                        )
                                    )
                                }
                            })
                        }
                    }

                    override fun onServiceLost(service: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                }
                listeners.add(listener)
                runCatching {
                    manager.discoverServices(svcType, NsdManager.PROTOCOL_DNS_SD, listener)
                }
            }
            delay(timeoutMs)
        } finally {
            listeners.forEach { listener ->
                runCatching { manager.stopServiceDiscovery(listener) }
            }
        }
        found.toList()
    }
}
