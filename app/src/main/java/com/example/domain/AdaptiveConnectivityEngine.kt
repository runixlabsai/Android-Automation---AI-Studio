package com.example.domain

import com.example.data.ConnectivityMemoryStore
import com.example.model.AdaptiveNetworkPolicy
import com.example.model.ConnectivityFailureSignature
import com.example.model.ConnectivityMemorySnapshot
import com.example.model.NetworkQualityTier
import com.example.model.NetworkServiceInfo
import com.example.model.RemediationAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Classifies live cellular/Wi-Fi/VPN/Ethernet conditions, picks adaptive self-healing
 * actions informed by persistent [ConnectivityMemoryStore] history, and runs real bounded
 * TCP reachability probes against configured Tailscale/loopback hosts.
 */
object AdaptiveConnectivityEngine {

    fun candidateActionsFor(failure: ConnectivityFailureSignature): List<RemediationAction> =
        when (failure) {
            ConnectivityFailureSignature.NONE -> listOf(RemediationAction.BOOST_POLLING)
            ConnectivityFailureSignature.OFFLINE_NO_TRANSPORT -> listOf(
                RemediationAction.RESCAN_INTERFACES,
                RemediationAction.OFFLINE_STANDBY
            )
            ConnectivityFailureSignature.CAPTIVE_PORTAL -> listOf(
                RemediationAction.PROMPT_CAPTIVE_PORTAL,
                RemediationAction.PREFER_FALLBACK_TRANSPORT,
                RemediationAction.OFFLINE_STANDBY
            )
            ConnectivityFailureSignature.UNVALIDATED_LINK -> listOf(
                RemediationAction.RESCAN_INTERFACES,
                RemediationAction.PREFER_FALLBACK_TRANSPORT,
                RemediationAction.TCP_HOST_PROBE
            )
            ConnectivityFailureSignature.CONGESTED_LINK -> listOf(
                RemediationAction.THROTTLE_POLLING,
                RemediationAction.PREFER_FALLBACK_TRANSPORT,
                RemediationAction.RECONNECT_WITH_BACKOFF
            )
            ConnectivityFailureSignature.ROAMING_METERED -> listOf(
                RemediationAction.THROTTLE_POLLING,
                RemediationAction.OFFLINE_STANDBY
            )
            ConnectivityFailureSignature.VPN_TUNNEL_MISSING -> listOf(
                RemediationAction.PROMPT_VPN_TUNNEL,
                RemediationAction.RESCAN_INTERFACES,
                RemediationAction.TCP_HOST_PROBE
            )
            ConnectivityFailureSignature.DNS_MISSING -> listOf(
                RemediationAction.RESCAN_INTERFACES,
                RemediationAction.PREFER_FALLBACK_TRANSPORT,
                RemediationAction.TCP_HOST_PROBE
            )
            ConnectivityFailureSignature.HOST_UNREACHABLE -> listOf(
                RemediationAction.TCP_HOST_PROBE,
                RemediationAction.RECONNECT_WITH_BACKOFF,
                RemediationAction.RESCAN_INTERFACES,
                RemediationAction.PREFER_FALLBACK_TRANSPORT
            )
            ConnectivityFailureSignature.HIGH_LATENCY -> listOf(
                RemediationAction.THROTTLE_POLLING,
                RemediationAction.TCP_HOST_PROBE,
                RemediationAction.PREFER_FALLBACK_TRANSPORT
            )
        }

    fun evaluatePolicy(
        network: NetworkServiceInfo,
        hostConfigured: Boolean,
        hostReachable: Boolean?,
        lastLatencyMs: Long?,
        memoryStore: ConnectivityMemoryStore? = null
    ): AdaptiveNetworkPolicy {
        val failure = when {
            !network.isConnected -> ConnectivityFailureSignature.OFFLINE_NO_TRANSPORT
            network.isCaptivePortal -> ConnectivityFailureSignature.CAPTIVE_PORTAL
            network.isSuspended || network.isCongested -> ConnectivityFailureSignature.CONGESTED_LINK
            hostConfigured && hostReachable == false -> ConnectivityFailureSignature.HOST_UNREACHABLE
            hostConfigured && !network.hasVpn && network.tailscaleIp == null -> ConnectivityFailureSignature.VPN_TUNNEL_MISSING
            network.linkDnsServers.isEmpty() && network.primaryTransport != "Tailscale" -> ConnectivityFailureSignature.DNS_MISSING
            !network.isValidatedInternet -> ConnectivityFailureSignature.UNVALIDATED_LINK
            network.isRoaming || (network.primaryTransport == "Cellular" && network.isMetered && network.downstreamKbps in 1..2500) ->
                ConnectivityFailureSignature.ROAMING_METERED
            lastLatencyMs != null && lastLatencyMs >= 650L -> ConnectivityFailureSignature.HIGH_LATENCY
            else -> ConnectivityFailureSignature.NONE
        }

        val tier = when (failure) {
            ConnectivityFailureSignature.NONE -> NetworkQualityTier.OPTIMAL
            ConnectivityFailureSignature.OFFLINE_NO_TRANSPORT -> NetworkQualityTier.OFFLINE
            ConnectivityFailureSignature.CAPTIVE_PORTAL -> NetworkQualityTier.CAPTIVE_PORTAL
            ConnectivityFailureSignature.VPN_TUNNEL_MISSING -> NetworkQualityTier.NO_VPN_TUNNEL
            ConnectivityFailureSignature.ROAMING_METERED -> NetworkQualityTier.ROAMING_CONSTRAINED
            ConnectivityFailureSignature.CONGESTED_LINK,
            ConnectivityFailureSignature.UNVALIDATED_LINK,
            ConnectivityFailureSignature.DNS_MISSING,
            ConnectivityFailureSignature.HOST_UNREACHABLE,
            ConnectivityFailureSignature.HIGH_LATENCY -> NetworkQualityTier.DEGRADED
        }

        val candidates = candidateActionsFor(failure)
        val recommendedAction = memoryStore?.selectBestRemediation(failure, candidates) ?: candidates.first()

        val pollSeconds = when (tier) {
            NetworkQualityTier.OPTIMAL -> if (network.isMetered) 30 else 15
            NetworkQualityTier.DEGRADED, NetworkQualityTier.ROAMING_CONSTRAINED -> 60
            NetworkQualityTier.NO_VPN_TUNNEL -> 45
            NetworkQualityTier.CAPTIVE_PORTAL, NetworkQualityTier.OFFLINE -> 0
        }

        val shouldAutoReconnect = hostConfigured && failure in setOf(
            ConnectivityFailureSignature.HOST_UNREACHABLE,
            ConnectivityFailureSignature.UNVALIDATED_LINK,
            ConnectivityFailureSignature.DNS_MISSING,
            ConnectivityFailureSignature.CONGESTED_LINK
        )

        val reason = when (failure) {
            ConnectivityFailureSignature.NONE ->
                "${network.transportSignature} healthy${lastLatencyMs?.let { " (${it}ms)" }.orEmpty()}."
            ConnectivityFailureSignature.OFFLINE_NO_TRANSPORT ->
                "No active network transport detected; using cached standby."
            ConnectivityFailureSignature.CAPTIVE_PORTAL ->
                "Network requires browser sign-in before internet traffic flows."
            ConnectivityFailureSignature.CONGESTED_LINK ->
                "Carrier or Wi-Fi link reports congestion/suspension; throttling polling."
            ConnectivityFailureSignature.ROAMING_METERED ->
                "Roaming or constrained metered cellular link detected; conserving bandwidth."
            ConnectivityFailureSignature.VPN_TUNNEL_MISSING ->
                "Configured host requires Tailscale/VPN tunnel; tunnel not detected."
            ConnectivityFailureSignature.DNS_MISSING ->
                "Active interface reported no DNS resolvers; probing fallback."
            ConnectivityFailureSignature.UNVALIDATED_LINK ->
                "Connected transport has not validated internet reachability yet."
            ConnectivityFailureSignature.HOST_UNREACHABLE ->
                "Configured server did not respond; adaptive recovery selected '${recommendedAction.label}'."
            ConnectivityFailureSignature.HIGH_LATENCY ->
                "Elevated latency (${lastLatencyMs ?: 0}ms) on ${network.transportSignature}; reducing refresh rate."
        }

        return AdaptiveNetworkPolicy(
            qualityTier = tier,
            activeFailure = failure,
            recommendedAction = recommendedAction,
            recommendedPollSeconds = pollSeconds,
            shouldAutoReconnect = shouldAutoReconnect,
            preferOfflineCache = failure in setOf(
                ConnectivityFailureSignature.OFFLINE_NO_TRANSPORT,
                ConnectivityFailureSignature.CAPTIVE_PORTAL,
                ConnectivityFailureSignature.HOST_UNREACHABLE
            ),
            reason = reason
        )
    }

    fun buildSnapshot(
        memoryStore: ConnectivityMemoryStore,
        network: NetworkServiceInfo,
        hostConfigured: Boolean,
        hostReachable: Boolean?,
        lastLatencyMs: Long?
    ): ConnectivityMemorySnapshot {
        val stats = memoryStore.loadRemediationStats()
        val policy = evaluatePolicy(network, hostConfigured, hostReachable, lastLatencyMs, memoryStore)
        return ConnectivityMemorySnapshot(
            autoHealEnabled = memoryStore.isAutoHealEnabled(),
            profiles = memoryStore.loadProfiles(),
            remediationStats = stats,
            recentEvents = memoryStore.loadRecentEvents().take(12),
            currentPolicy = policy,
            lastProbeLatencyMs = lastLatencyMs,
            totalRecoveriesLearned = stats.sumOf { it.recoveries },
            totalRemediationsRun = stats.sumOf { it.attempts }
        )
    }

    /**
     * Real bounded TCP connect latency probe against an allowed Tailscale/loopback endpoint.
     * Returns round-trip connect time in milliseconds on success, or null if unreachable/blocked.
     */
    suspend fun probeTcpLatencyMs(
        host: String,
        port: Int,
        timeoutMs: Int = 2_000
    ): Long? = withContext(Dispatchers.IO) {
        if (!TailscaleSecurity.isAllowedServerHost(host) || !TailscaleSecurity.isValidPort(port)) {
            return@withContext null
        }
        runCatching {
            val startNs = System.nanoTime()
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host.trim(), port), timeoutMs.coerceIn(300, 5_000))
            }
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        }.getOrNull()
    }
}
