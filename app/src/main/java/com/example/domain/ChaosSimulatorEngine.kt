package com.example.domain

import com.example.model.AdaptiveNetworkPolicy
import com.example.model.AutomationTriggerKind
import com.example.model.AutomationTriggerRule
import com.example.model.ConnectivityFailureSignature
import com.example.model.NetworkServiceInfo
import com.example.model.RemediationAction
import com.example.model.WorkflowPlaybook

enum class ChaosFaultType(val label: String, val description: String) {
    CAPTIVE_PORTAL("Captive Portal Interception", "Simulates public Wi-Fi redirecting traffic to an auth portal."),
    HIGH_LATENCY_SPIKE("High Latency & Jitter", "Simulates sudden TCP round-trip latency >1200ms."),
    VPN_TUNNEL_DROP("Tailscale / VPN Tunnel Drop", "Simulates mesh tunnel disconnection."),
    POSTURE_DRIFT("Host Posture Drift", "Simulates git-status output mismatching saved baseline.")
}

data class ChaosSimulationResult(
    val faultType: ChaosFaultType,
    val simulatedNetwork: NetworkServiceInfo,
    val resultingPolicy: AdaptiveNetworkPolicy,
    val recommendedRemediation: RemediationAction,
    val autoHealTriggered: Boolean,
    val matchedTriggerRuleNames: List<String>,
    val dryRunPlaybookSteps: List<String>,
    val simulationSummary: String
)

/**
 * Chaos Engineering Dry-Run Simulator allowing operators to inject synthetic network faults
 * and baseline drift against AdaptiveConnectivityEngine, trigger rules, and playbooks without
 * touching live infrastructure.
 */
object ChaosSimulatorEngine {

    fun simulateFault(
        fault: ChaosFaultType,
        playbook: WorkflowPlaybook? = null,
        triggerRules: List<AutomationTriggerRule> = emptyList()
    ): ChaosSimulationResult {
        val baseNet = NetworkServiceInfo(
            primaryTransport = "Wi-Fi",
            isConnected = true,
            isValidatedInternet = true,
            isMetered = false,
            hasVpn = true
        )

        val simNet = when (fault) {
            ChaosFaultType.CAPTIVE_PORTAL -> baseNet.copy(isCaptivePortal = true, isValidatedInternet = false)
            ChaosFaultType.HIGH_LATENCY_SPIKE -> baseNet.copy(isCongested = true)
            ChaosFaultType.VPN_TUNNEL_DROP -> baseNet.copy(hasVpn = false, primaryTransport = "Cellular")
            ChaosFaultType.POSTURE_DRIFT -> baseNet
        }

        val policy = AdaptiveConnectivityEngine.evaluatePolicy(
            network = simNet,
            hostConfigured = true,
            hostReachable = fault != ChaosFaultType.VPN_TUNNEL_DROP,
            lastLatencyMs = if (fault == ChaosFaultType.HIGH_LATENCY_SPIKE) 1250L else 35L
        )

        val matchedRules = triggerRules.filter { rule ->
            rule.enabled && when (fault) {
                ChaosFaultType.POSTURE_DRIFT -> rule.triggerKind == AutomationTriggerKind.POSTURE_DRIFT
                ChaosFaultType.VPN_TUNNEL_DROP -> rule.triggerKind == AutomationTriggerKind.VPN_ACTIVE
                ChaosFaultType.CAPTIVE_PORTAL,
                ChaosFaultType.HIGH_LATENCY_SPIKE -> rule.triggerKind == AutomationTriggerKind.WIFI_CONNECTED
            }
        }.map { "${it.name}${if (it.requireApprovalGate) " (gated)" else ""}" }

        val effectiveFailure = if (fault == ChaosFaultType.POSTURE_DRIFT) {
            ConnectivityFailureSignature.HOST_UNREACHABLE
        } else {
            policy.activeFailure
        }

        val steps = playbook?.steps?.map { "${it.label} (${it.kind.name})" } ?: when (fault) {
            ChaosFaultType.CAPTIVE_PORTAL -> listOf("Pause mutating jobs", "Notify operator login portal", "Probe validation on reconnect")
            ChaosFaultType.HIGH_LATENCY_SPIKE -> listOf("Throttle polling to ${policy.recommendedPollSeconds}s", "Run TCP latency probe", "Re-score transport health")
            ChaosFaultType.VPN_TUNNEL_DROP -> listOf("Verify Tailscale tunnel", "Fallback to cached standby", "Queue connectivity alert")
            ChaosFaultType.POSTURE_DRIFT -> listOf("Capture baseline diff", "Scrub PII from drift log", "Queue Incident Triage review")
        }

        val ruleNote = if (matchedRules.isNotEmpty()) " Matched rules: ${matchedRules.joinToString(", ")}." else ""
        val summary = "Chaos [${fault.label}]: Tier ${policy.qualityTier.label} · ${effectiveFailure.label}. " +
            "Action: ${policy.recommendedAction.label}. Auto-heal: ${policy.shouldAutoReconnect}.$ruleNote"

        return ChaosSimulationResult(
            faultType = fault,
            simulatedNetwork = simNet,
            resultingPolicy = policy,
            recommendedRemediation = policy.recommendedAction,
            autoHealTriggered = policy.shouldAutoReconnect || fault == ChaosFaultType.POSTURE_DRIFT,
            matchedTriggerRuleNames = matchedRules,
            dryRunPlaybookSteps = steps,
            simulationSummary = summary
        )
    }
}
