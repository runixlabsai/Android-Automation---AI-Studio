package com.example.domain

import com.example.model.AdaptiveNetworkPolicy
import com.example.model.ConnectivityFailureSignature
import com.example.model.ConnectivityMemorySnapshot
import com.example.model.NetworkQualityTier
import com.example.model.NetworkServiceInfo
import com.example.model.RemediationAction
import com.example.model.WorkflowPlaybook

enum class ChaosFaultType(val label: String, val description: String) {
    CAPTIVE_PORTAL("Captive Portal Interception", "Simulates public Wi-Fi redirecting traffic to an auth portal."),
    HIGH_LATENCY_SPIKE("High Latency & Jitter", "Simulates sudden TCP round-trip latency >900ms."),
    VPN_TUNNEL_DROP("Tailscale / VPN Tunnel Drop", "Simulates mesh tunnel disconnection."),
    POSTURE_DRIFT("Host Posture Drift", "Simulates git status output mismatching saved baseline.")
}

data class ChaosSimulationResult(
    val faultType: ChaosFaultType,
    val simulatedNetwork: NetworkServiceInfo,
    val resultingPolicy: AdaptiveNetworkPolicy,
    val recommendedRemediation: RemediationAction,
    val autoHealTriggered: Boolean,
    val dryRunPlaybookSteps: List<String>,
    val simulationSummary: String
)

/**
 * Chaos Engineering Dry-Run Simulator allowing operators to test system resilience
 * against network faults and drift without touching production nodes.
 */
object ChaosSimulatorEngine {

    fun simulateFault(
        fault: ChaosFaultType,
        playbook: WorkflowPlaybook?
    ): ChaosSimulationResult {
        val baseNet = NetworkServiceInfo(
            primaryTransport = "Wi-Fi",
            isConnected = true,
            isValidatedInternet = true,
            isMetered = false,
            hasVpn = true
        )

        val (simNet, sig) = when (fault) {
            ChaosFaultType.CAPTIVE_PORTAL -> baseNet.copy(isCaptivePortal = true, isValidatedInternet = false) to ConnectivityFailureSignature.CAPTIVE_PORTAL
            ChaosFaultType.HIGH_LATENCY_SPIKE -> baseNet.copy(isCongested = true) to ConnectivityFailureSignature.HIGH_LATENCY
            ChaosFaultType.VPN_TUNNEL_DROP -> baseNet.copy(hasVpn = false, primaryTransport = "Cellular") to ConnectivityFailureSignature.VPN_TUNNEL_MISSING
            ChaosFaultType.POSTURE_DRIFT -> baseNet to ConnectivityFailureSignature.NONE
        }

        val policy = AdaptiveConnectivityEngine.evaluatePolicy(
            network = simNet,
            hostConfigured = true,
            hostReachable = fault != ChaosFaultType.VPN_TUNNEL_DROP,
            lastLatencyMs = if (fault == ChaosFaultType.HIGH_LATENCY_SPIKE) 1250L else 35L
        )

        val steps = playbook?.steps?.map { "${it.label} (${it.kind.name})" } ?: listOf("Run Incident Triage", "Verify Health")
        val summary = "Chaos Simulation [${fault.label}]: Classified as tier ${policy.qualityTier.label}. Recommended action: ${policy.recommendedAction.label}. Auto-heal: ${policy.shouldAutoReconnect}."

        return ChaosSimulationResult(
            faultType = fault,
            simulatedNetwork = simNet,
            resultingPolicy = policy,
            recommendedRemediation = policy.recommendedAction,
            autoHealTriggered = policy.shouldAutoReconnect,
            dryRunPlaybookSteps = steps,
            simulationSummary = summary
        )
    }
}
