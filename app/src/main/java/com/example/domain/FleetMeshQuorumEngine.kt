package com.example.domain

import com.example.model.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

enum class QuorumPolicy(val label: String) {
    MAJORITY("Majority (>50%)"),
    UNANIMOUS("Unanimous (100%)"),
    AT_LEAST_TWO("Threshold (≥2 nodes)")
}

data class FleetNodeHealth(
    val profileId: String,
    val label: String,
    val host: String,
    val port: Int,
    val reachable: Boolean,
    val latencyMs: Long?,
    val detail: String
)

data class FleetQuorumReport(
    val policy: QuorumPolicy,
    val totalNodes: Int,
    val healthyNodes: Int,
    val requiredVotes: Int,
    val quorumReached: Boolean,
    val avgLatencyMs: Long?,
    val nodes: List<FleetNodeHealth>,
    val recommendedRemediation: String,
    val requiresHumanApproval: Boolean = true,
    val evaluatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Distributed Fleet Mesh health aggregator & quorum-gated remediation evaluator across
 * configured Tailscale / loopback ServerProfile nodes.
 */
object FleetMeshQuorumEngine {

    /**
     * Probes every configured fleet node concurrently with bounded TCP reachability checks.
     */
    suspend fun probeFleetQuorum(
        profiles: List<ServerProfile>,
        policy: QuorumPolicy = QuorumPolicy.MAJORITY,
        timeoutMs: Int = 1_500
    ): FleetQuorumReport = withContext(Dispatchers.IO) {
        val active = profiles.filter { it.host.isNotBlank() && it.port in 1..65535 }
        val results = coroutineScope {
            active.map { profile ->
                async {
                    val lat = AdaptiveConnectivityEngine.probeTcpLatencyMs(profile.host, profile.port, timeoutMs)
                    FleetNodeHealth(
                        profileId = profile.id,
                        label = profile.label.ifBlank { profile.host },
                        host = profile.host,
                        port = profile.port,
                        reachable = lat != null,
                        latencyMs = lat,
                        detail = if (lat != null) "TCP OK (${lat}ms)" else "Unreachable / timeout"
                    )
                }
            }.awaitAll()
        }
        evaluateQuorum(results, policy)
    }

    /**
     * Pure quorum evaluation helper so fleet voting rules can be tested deterministically.
     */
    fun evaluateQuorum(
        nodes: List<FleetNodeHealth>,
        policy: QuorumPolicy = QuorumPolicy.MAJORITY
    ): FleetQuorumReport {
        val total = nodes.size
        val healthy = nodes.count { it.reachable }
        val required = when {
            total == 0 -> 1
            policy == QuorumPolicy.UNANIMOUS -> total
            policy == QuorumPolicy.AT_LEAST_TWO -> minOf(2, total)
            else -> (total / 2) + 1
        }
        val quorumReached = total > 0 && healthy >= required
        val latencies = nodes.mapNotNull { it.latencyMs }
        val avgLat = if (latencies.isEmpty()) null else latencies.average().toLong()

        val recommendation = when {
            total == 0 -> "Add Server Profiles in Settings to form a fleet mesh."
            quorumReached && healthy == total -> "Fleet mesh fully healthy ($healthy/$total reachable). Safe for coordinated read-only sweep."
            quorumReached -> "Quorum reached ($healthy/$total ≥ $required). Isolate unreachable node(s) before running remediation playbook."
            else -> "Quorum NOT reached ($healthy/$total < $required). Hold automated mutating playbooks and inspect Tailscale/network path."
        }

        return FleetQuorumReport(
            policy = policy,
            totalNodes = total,
            healthyNodes = healthy,
            requiredVotes = required,
            quorumReached = quorumReached,
            avgLatencyMs = avgLat,
            nodes = nodes,
            recommendedRemediation = recommendation,
            requiresHumanApproval = true
        )
    }
}
