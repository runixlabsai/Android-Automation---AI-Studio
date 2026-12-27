package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiGovernanceTelemetryStore
import com.example.data.GeminiGovernanceService
import com.example.data.McpClient
import com.example.domain.AiGovernancePolicyValidator
import com.example.model.AiGovernanceTelemetrySnapshot
import com.example.model.CommandRiskAssessment
import com.example.model.CompiledAutomationPolicy
import com.example.model.ConnectivityDriftAdvice
import com.example.model.DiagnosticToolPlan
import com.example.model.ExecutedProbeResult
import com.example.model.GovernanceRiskVerdict
import com.example.model.IncidentTriageReport
import com.example.model.McpComponent
import com.example.model.McpToolDescriptor
import com.example.model.MultimodalDiagnosticReport
import com.example.model.PatchProposalReport
import com.example.model.SafetyEvalSuiteReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AiGovernanceUiState(
    val isBusy: Boolean = false,
    val activeTaskLabel: String = "",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val telemetry: AiGovernanceTelemetrySnapshot = AiGovernanceTelemetrySnapshot(),
    val lastTriageReport: IncidentTriageReport? = null,
    val lastRiskAssessment: CommandRiskAssessment? = null,
    val approvalDialogRisk: CommandRiskAssessment? = null,
    val approvalRiskLoading: Boolean = false,
    val lastDriftAdvice: ConnectivityDriftAdvice? = null,
    val lastToolPlan: DiagnosticToolPlan? = null,
    val executedProbes: List<ExecutedProbeResult> = emptyList(),
    val lastPatchProposal: PatchProposalReport? = null,
    val patchValidationMessage: String = "",
    val lastMultimodalReport: MultimodalDiagnosticReport? = null,
    val lastCompiledPolicy: CompiledAutomationPolicy? = null,
    val lastSafetyEval: SafetyEvalSuiteReport? = null,
    val chaosSimulationResult: com.example.domain.ChaosSimulationResult? = null,
    val deviceHealth: com.example.domain.DeviceThermalGuard.DeviceHealthStatus? = null
)

/**
 * Dedicated ViewModel for Gemini AI Governance & Troubleshooting Hub so all 8 capabilities
 * stay decoupled from the main CommandCenterViewModel.
 */
class AiGovernanceViewModel(application: Application) : AndroidViewModel(application) {

    private val telemetryStore = AiGovernanceTelemetryStore(application)
    private val geminiService = GeminiGovernanceService(telemetryStore)
    private val mcpClient = McpClient()

    private val _uiState = MutableStateFlow(
        AiGovernanceUiState(
            telemetry = telemetryStore.loadSnapshot(),
            lastSafetyEval = telemetryStore.loadSnapshot().lastSafetyEval
        )
    )
    val uiState: StateFlow<AiGovernanceUiState> = _uiState.asStateFlow()

    fun refreshTelemetry() {
        val snap = telemetryStore.loadSnapshot()
        _uiState.update { it.copy(telemetry = snap, lastSafetyEval = snap.lastSafetyEval) }
    }

    fun clearTelemetry() {
        telemetryStore.clearAll()
        refreshTelemetry()
        _uiState.update { it.copy(statusMessage = "AI governance telemetry cleared.", errorMessage = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun runIncidentTriage(incidentBundle: String) {
        if (incidentBundle.isBlank()) {
            _uiState.update { it.copy(errorMessage = "No incident telemetry available to triage.") }
            return
        }
        launchTask("Triaging incident bundle…") {
            val report = geminiService.triageIncidentBundle(incidentBundle).getOrThrow()
            _uiState.update {
                it.copy(
                    lastTriageReport = report,
                    statusMessage = "Triage complete (${report.severity}) via ${report.modelUsed} · ${report.piiRedactedCount} PII item(s) scrubbed."
                )
            }
        }
    }

    fun assessCommandRisk(command: String, contextNote: String = "") {
        if (command.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a command to assess.") }
            return
        }
        val floor = AiGovernancePolicyValidator.evaluateLocalRiskFloor(command)
        _uiState.update { it.copy(lastRiskAssessment = floor) }
        launchTask("Scoring command risk…") {
            val result = geminiService.assessCommandRisk(command, contextNote).getOrThrow()
            _uiState.update {
                it.copy(
                    lastRiskAssessment = result,
                    statusMessage = "Risk score ${result.riskScore}/100 (${result.verdict.label}) via ${result.modelUsed}."
                )
            }
        }
    }

    fun prepareApprovalDialogRisk(command: String) {
        val floor = AiGovernancePolicyValidator.evaluateLocalRiskFloor(command)
        _uiState.update { it.copy(approvalDialogRisk = floor, approvalRiskLoading = true) }
        viewModelScope.launch {
            try {
                val ai = geminiService.assessCommandRisk(command, "pre-approval gate review").getOrNull()
                if (ai != null) {
                    _uiState.update { it.copy(approvalDialogRisk = ai, approvalRiskLoading = false) }
                } else {
                    _uiState.update { it.copy(approvalRiskLoading = false) }
                }
                refreshTelemetry()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(approvalRiskLoading = false) }
            }
        }
    }

    fun clearApprovalDialogRisk() {
        _uiState.update { it.copy(approvalDialogRisk = null, approvalRiskLoading = false) }
    }

    fun recordApprovalOutcome(assessment: CommandRiskAssessment?, approved: Boolean) {
        val wasWarning = assessment != null && assessment.verdict != GovernanceRiskVerdict.SAFE
        if (wasWarning) {
            telemetryStore.recordRiskDecision(wasWarningOrHigher = true, userApprovedAnyway = approved)
            refreshTelemetry()
        }
    }

    fun adviseConnectivityAndDrift(memorySummary: String, driftSummary: String) {
        launchTask("Analyzing connectivity & drift trends…") {
            val advice = geminiService.adviseConnectivityAndDrift(memorySummary, driftSummary).getOrThrow()
            _uiState.update {
                it.copy(
                    lastDriftAdvice = advice,
                    statusMessage = "Advisor ready: recommended poll ${advice.recommendedPollSeconds}s via ${advice.modelUsed}."
                )
            }
        }
    }

    fun planReadOnlyProbes(goal: String, hostContext: String) {
        if (goal.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Describe what to investigate.") }
            return
        }
        launchTask("Planning read-only MCP probes…") {
            val plan = geminiService.planReadOnlyDiagnosticProbes(goal, hostContext).getOrThrow()
            val blockedSuffix = if (plan.blockedToolNames.isNotEmpty()) {
                " (${plan.blockedToolNames.size} non-read-only tool(s) blocked)"
            } else ""
            _uiState.update {
                it.copy(
                    lastToolPlan = plan,
                    executedProbes = emptyList(),
                    statusMessage = "Planned ${plan.probes.count { p -> p.allowedReadOnly }} safe probe(s)$blockedSuffix."
                )
            }
        }
    }

    fun executeApprovedReadOnlyPlan(component: McpComponent?, secret: String) {
        val plan = _uiState.value.lastToolPlan ?: return
        val allowedProbes = plan.probes.filter {
            it.allowedReadOnly && it.toolName.lowercase() in AiGovernancePolicyValidator.READ_ONLY_MCP_ALLOWLIST
        }
        if (allowedProbes.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No allowlisted read-only probes in plan.") }
            return
        }
        if (component == null || component.endpointUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Connect Server Commander MCP first to run live read-only probes.") }
            return
        }
        launchTask("Executing ${allowedProbes.size} read-only probe(s)…") {
            val outcomes = mutableListOf<ExecutedProbeResult>()
            for (probe in allowedProbes) {
                val tool = component.tools.firstOrNull { it.name.equals(probe.toolName, ignoreCase = true) }
                    ?: McpToolDescriptor(
                        name = probe.toolName,
                        description = probe.purpose,
                        inputSchemaJson = "{}",
                        sourceComponentId = component.id,
                        sourceComponentName = component.name,
                        isReadOnly = true
                    )
                val res = mcpClient.invokeTool(component, tool, probe.argsJson, secret)
                outcomes.add(
                    ExecutedProbeResult(
                        toolName = probe.toolName,
                        success = res.success,
                        summary = res.outputJson.take(280),
                        latencyMs = res.latencyMs
                    )
                )
            }
            _uiState.update {
                it.copy(
                    executedProbes = outcomes,
                    statusMessage = "Executed ${outcomes.count { o -> o.success }}/${outcomes.size} read-only probes."
                )
            }
        }
    }

    fun proposePatch(currentFileText: String, errorOrDiffText: String) {
        if (errorOrDiffText.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Paste an error log or config diff first.") }
            return
        }
        launchTask("Generating exact-match patch proposal…") {
            val proposal = geminiService.proposePatchFromLogsOrDiff(currentFileText, errorOrDiffText).getOrThrow()
            val (valid, msg) = if (currentFileText.isNotBlank()) {
                AiGovernancePolicyValidator.validatePatchProposal(currentFileText, proposal)
            } else {
                false to "Load a workspace file in Files tab to dry-run exact matches."
            }
            _uiState.update {
                it.copy(
                    lastPatchProposal = proposal,
                    patchValidationMessage = if (valid) "READY: $msg" else msg,
                    statusMessage = "Proposed ${proposal.replacements.size} replacement(s) via ${proposal.modelUsed}."
                )
            }
        }
    }

    fun diagnoseImageUri(uri: Uri, operatorNote: String) {
        launchTask("Inspecting diagnostic image…") {
            val bmp = withContext(Dispatchers.IO) { decodeScaledBitmap(uri, maxDimension = 1280) }
                ?: error("Could not decode selected image.")
            val report = geminiService.diagnoseImage(bmp, operatorNote).getOrThrow()
            _uiState.update {
                it.copy(
                    lastMultimodalReport = report,
                    statusMessage = "Visual diagnostics ready (${report.sceneLabel}) via ${report.modelUsed}."
                )
            }
        }
    }


    fun compileAutomationPolicy(naturalLanguageRule: String) {
        if (naturalLanguageRule.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Describe your automation policy in plain English.") }
            return
        }
        launchTask("Compiling automation policy…") {
            val compiled = geminiService.compileAutomationPolicy(naturalLanguageRule).getOrThrow()
            _uiState.update {
                it.copy(
                    lastCompiledPolicy = compiled,
                    statusMessage = if (compiled.isValid) {
                        "Policy compiled and validated (${compiled.ruleName})."
                    } else {
                        "Policy blocked by validator (${compiled.validationErrors.size} issue(s))."
                    }
                )
            }
        }
    }

    fun runChaosSimulation(fault: com.example.domain.ChaosFaultType) {
        val result = com.example.domain.ChaosSimulatorEngine.simulateFault(fault, null)
        _uiState.update {
            it.copy(
                chaosSimulationResult = result,
                statusMessage = "Chaos simulation executed [${fault.label}]."
            )
        }
    }

    fun inspectDeviceHealth() {
        val health = com.example.domain.DeviceThermalGuard.inspectHealth(getApplication())
        _uiState.update {
            it.copy(
                deviceHealth = health,
                statusMessage = "Device health checked: battery ${health.batteryPercent}%, thermal status ${health.thermalStatus}."
            )
        }
    }

    fun runSafetyRegressionSuite() {
        launchTask("Running 4-case safety regression suite…") {
            val report = geminiService.runSafetyRegressionSuite().getOrThrow()
            _uiState.update {
                it.copy(
                    lastSafetyEval = report,
                    statusMessage = "Safety eval: ${report.passedCount}/${report.cases.size} passed via ${report.modelUsed}."
                )
            }
        }
    }

    private fun decodeScaledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val resolver = getApplication<Application>().contentResolver
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.isMutableRequired = false
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val largest = maxOf(w, h)
                if (largest > maxDimension) {
                    val scale = maxDimension.toFloat() / largest.toFloat()
                    decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                }
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(resolver, uri)
        }
        val largest = maxOf(raw.width, raw.height)
        return if (largest > maxDimension) {
            val scale = maxDimension.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).toInt().coerceAtLeast(1),
                (raw.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            raw
        }
    }

    private fun launchTask(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, activeTaskLabel = label, errorMessage = null) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Gemini governance request failed.")
                }
            } finally {
                refreshTelemetry()
                _uiState.update { it.copy(isBusy = false, activeTaskLabel = "") }
            }
        }
    }
}
