package com.example.domain

import com.example.model.ServerProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class FleetDoctorNodeResult(
    val profileId: String,
    val label: String,
    val host: String,
    val port: Int,
    val report: ConnectionDoctorReport
)

data class FleetDoctorSweepReport(
    val totalProfiles: Int,
    val healthyCount: Int,
    val warningCertCount: Int,
    val failingCount: Int,
    val results: List<FleetDoctorNodeResult>,
    val sweptAtEpochMs: Long = System.currentTimeMillis()
) {
    val summaryBadge: String
        get() = when {
            totalProfiles == 0 -> "NO PROFILES"
            failingCount > 0 -> "$failingCount FAIL"
            warningCertCount > 0 -> "$warningCertCount CERT WARN"
            else -> "$healthyCount/$totalProfiles OK"
        }

    val widgetCertSuffix: String
        get() = when {
            failingCount > 0 && results.any { it.report.tlsCertInfo?.expired == true || it.report.tlsCertInfo?.pinMatchesConfigured == false } -> "CertAlert"
            warningCertCount > 0 -> "CertRotate($warningCertCount)"
            else -> ""
        }
}

/**
 * Runs [ConnectionDoctor] (Policy -> DNS -> TCP -> TLS -> X.509 rotation & SPKI pin alignment)
 * concurrently across every saved [ServerProfile].
 */
object FleetConnectionDoctor {

    suspend fun diagnoseAll(
        profiles: List<ServerProfile>,
        timeoutMs: Int = 2_000,
        runner: suspend (ServerProfile) -> ConnectionDoctorReport = { p ->
            ConnectionDoctor.diagnose(
                host = p.host,
                port = p.port,
                useTls = p.useTls || p.spkiPinsCsv.isNotBlank() || p.customCaPem.isNotBlank(),
                timeoutMs = timeoutMs,
                configuredPinsCsv = p.spkiPinsCsv
            )
        }
    ): FleetDoctorSweepReport = coroutineScope {
        if (profiles.isEmpty()) {
            return@coroutineScope FleetDoctorSweepReport(
                totalProfiles = 0,
                healthyCount = 0,
                warningCertCount = 0,
                failingCount = 0,
                results = emptyList()
            )
        }
        val nodeResults = profiles.map { profile ->
            async {
                FleetDoctorNodeResult(
                    profileId = profile.id,
                    label = profile.label,
                    host = profile.host,
                    port = profile.port,
                    report = runner(profile)
                )
            }
        }.awaitAll()

        var healthy = 0
        var certWarnings = 0
        var failing = 0
        nodeResults.forEach { nr ->
            val cert = nr.report.tlsCertInfo
            when {
                !nr.report.overallOk -> failing++
                cert != null && cert.needsRotation -> certWarnings++
                else -> healthy++
            }
        }
        FleetDoctorSweepReport(
            totalProfiles = nodeResults.size,
            healthyCount = healthy,
            warningCertCount = certWarnings,
            failingCount = failing,
            results = nodeResults
        )
    }
}
