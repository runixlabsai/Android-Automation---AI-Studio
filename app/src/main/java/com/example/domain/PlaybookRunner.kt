package com.example.domain

import com.example.model.AllowlistedCommand
import com.example.model.DiagnosticOutput
import com.example.model.McpComponent
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.WorkflowCondition
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind

interface PlaybookExecutionHost {
    fun initialPrevOutput(): String
    fun initialPrevFailed(): Boolean
    fun workspaceContentFallback(): String
    fun enabledMcpComponents(): List<McpComponent>
    fun enabledBackupTargetCount(): Int
    fun activeProviderName(): String
    suspend fun runDiagnostic(command: AllowlistedCommand): Result<DiagnosticOutput>
    suspend fun sendAiAnalysis(prompt: String): Boolean
    fun loadIntoExtractor(title: String, source: String): Boolean
    fun queueCommandForApproval(command: String)
    suspend fun invokeMcpTool(component: McpComponent, tool: McpToolDescriptor, argsJson: String): McpInvocationResult
    suspend fun runAllBackups(): Int
    fun stagePatchPreview(content: String)
    fun logStep(line: String)
}

/**
 * Sequential, condition-aware workflow playbook engine supporting {{prev_output}} interpolation.
 */
object PlaybookRunner {

    fun shouldExecuteStep(
        step: WorkflowStep,
        prevOutput: String,
        prevFailed: Boolean
    ): Boolean = when (step.condition) {
        WorkflowCondition.ALWAYS -> true
        WorkflowCondition.ON_NON_EMPTY -> prevOutput.isNotBlank()
        WorkflowCondition.ON_ERROR_OR_NON_ZERO -> prevFailed ||
            prevOutput.contains("error", ignoreCase = true) ||
            prevOutput.contains("fail", ignoreCase = true)
        WorkflowCondition.ON_PATTERN_MATCH -> {
            val pattern = step.matchPattern.trim()
            if (pattern.isBlank()) true
            else prevOutput.contains(pattern, ignoreCase = true) ||
                runCatching { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(prevOutput) }.getOrDefault(false)
        }
    }

    fun interpolateParameter(parameter: String, prevOutput: String): String =
        parameter.replace("{{prev_output}}", prevOutput.take(1800))

    suspend fun execute(playbook: WorkflowPlaybook, host: PlaybookExecutionHost) {
        host.logStep("Started playbook: ${playbook.name} (${playbook.steps.size} steps)")
        var prevOutput = host.initialPrevOutput()
        var prevFailed = host.initialPrevFailed()

        playbook.steps.forEachIndexed { idx, step ->
            if (!shouldExecuteStep(step, prevOutput, prevFailed)) {
                host.logStep("• Step ${idx + 1} (${step.label}) skipped [${step.condition.label}]")
                return@forEachIndexed
            }

            val resolvedParam = interpolateParameter(step.parameter, prevOutput)
            when (step.kind) {
                WorkflowStepKind.DIAGNOSTIC -> {
                    val cmd = AllowlistedCommand.entries.firstOrNull {
                        it.wireName.equals(resolvedParam.trim(), ignoreCase = true)
                    } ?: AllowlistedCommand.GIT_STATUS
                    host.runDiagnostic(cmd).onSuccess { out ->
                        prevOutput = out.stdout.ifBlank { out.stderr }
                        prevFailed = out.exitCode != 0
                        host.logStep("• Diagnostic ${cmd.wireName}: exit ${out.exitCode} (${prevOutput.length} chars)")
                    }.onFailure { err ->
                        prevOutput = err.message ?: "Diagnostic failed"
                        prevFailed = true
                        host.logStep("• Diagnostic ${cmd.wireName} failed: ${err.message}")
                    }
                }
                WorkflowStepKind.PII_SCRUB -> {
                    val src = prevOutput.ifBlank { host.workspaceContentFallback() }
                    val res = PiiMasker.mask(src)
                    prevOutput = res.maskedText
                    host.logStep("• PII scrub complete (${res.redactionCount} redaction(s))")
                }
                WorkflowStepKind.AI_ANALYZE -> {
                    val prompt = buildString {
                        append(resolvedParam.ifBlank { "Summarize key risks and next safe remediation steps." })
                        if (prevOutput.isNotBlank() && !step.parameter.contains("{{prev_output}}")) {
                            append("\n\nPrevious step output:\n```\n${prevOutput.take(1600)}\n```")
                        }
                    }
                    if (host.sendAiAnalysis(prompt)) {
                        host.logStep("• Dispatched AI analysis to ${host.activeProviderName()}")
                    } else {
                        host.logStep("• AI analysis skipped (sign in to unlock OmniChat AI)")
                    }
                }
                WorkflowStepKind.EXTRACT_GRAPH -> {
                    val src = prevOutput.ifBlank { host.workspaceContentFallback() }
                    if (src.isNotBlank() && host.loadIntoExtractor(playbook.name, src)) {
                        host.logStep("• Loaded ${src.length} chars into Batch Extractor")
                    } else {
                        host.logStep("• Extract skipped (no signed-in vault or source text)")
                    }
                }
                WorkflowStepKind.QUEUE_APPROVAL -> {
                    val cmd = resolvedParam.ifBlank { "git status --short --branch" }
                    host.queueCommandForApproval(cmd)
                    host.logStep("• Queued command for Governance approval: $cmd")
                }
                WorkflowStepKind.MCP_TOOL -> {
                    val toolSpec = resolvedParam.substringBefore('|').trim()
                    val argsJson = resolvedParam.substringAfter('|', "{}").trim().ifBlank { "{}" }
                    val requestedCompId = if ('/' in toolSpec) toolSpec.substringBefore('/').trim() else ""
                    val targetName = toolSpec.substringAfter('/').trim()
                    val comps = host.enabledMcpComponents()
                    val comp = if (requestedCompId.isNotEmpty()) {
                        comps.firstOrNull { it.id == requestedCompId && it.tools.any { t -> t.name == targetName } }
                    } else {
                        null
                    } ?: comps.firstOrNull { it.tools.any { t -> t.name == targetName } }
                    val tool = comp?.tools?.firstOrNull { it.name == targetName }
                    if (comp != null && tool != null) {
                        val res = host.invokeMcpTool(comp, tool, argsJson)
                        prevOutput = res.outputJson
                        prevFailed = !res.success
                        host.logStep("• MCP ${comp.name}/${tool.name}: ${if (res.success) "OK" else "ERR"} (${res.latencyMs}ms)")
                    } else {
                        prevFailed = true
                        host.logStep("• MCP tool '$toolSpec' not active (enable component in MCP Hub)")
                    }
                }
                WorkflowStepKind.RUN_BACKUP -> {
                    val okCount = host.runAllBackups()
                    val enabledTotal = host.enabledBackupTargetCount()
                    prevOutput = "Backups completed: $okCount/$enabledTotal"
                    prevFailed = enabledTotal > 0 && okCount == 0
                    host.logStep("• $prevOutput")
                }
                WorkflowStepKind.APPLY_PATCH_PREVIEW -> {
                    val patchText = resolvedParam.ifBlank { prevOutput }.take(4000)
                    if (patchText.isNotBlank()) {
                        host.stagePatchPreview(patchText)
                        host.logStep("• Staged ${patchText.length} chars into Patcher preview")
                    } else {
                        host.logStep("• Stage to Patcher skipped (empty payload)")
                    }
                }
            }
        }
    }
}
