package com.example.domain

import com.example.model.AiProvider
import com.example.model.McpComponent
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.SwarmRunState
import com.example.model.SwarmTaskSpec
import com.example.model.SwarmWorkerState
import com.example.model.SwarmWorkerStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Parallel Multi-Agent Swarm Orchestrator.
 *
 * Executes up to 5 specialist worker agents simultaneously using isolated coroutine Jobs under a
 * [supervisorScope], runs up to 3 bounded autonomous read-only MCP tool-call hops per worker with
 * repeat-loop detection and parallel per-hop tool fan-out, evaluates generated shell commands
 * through [PolicyGuardrailEngine] for blast-radius warnings, and then executes a Coordinator
 * Synthesis + optional Critic Verification pass.
 */
class MultiAgentOrchestrator(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    fun interface AiTaskExecutor {
        suspend fun execute(
            provider: AiProvider,
            systemPrompt: String,
            userPrompt: String
        ): Pair<AiProvider, String>
    }

    fun interface ReadOnlyMcpInvoker {
        suspend fun invokeReadOnly(
            component: McpComponent,
            tool: McpToolDescriptor,
            argsJson: String
        ): McpInvocationResult
    }

    private val _state = MutableStateFlow(SwarmRunState())
    val state: StateFlow<SwarmRunState> = _state.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    @Volatile
    private var activeRunJob: Job? = null

    suspend fun runSwarm(
        goal: String,
        presetName: String,
        tasks: List<SwarmTaskSpec>,
        enableCriticPass: Boolean,
        ragContext: String,
        mcpComponents: List<McpComponent>,
        applyPiiMask: Boolean,
        aiExecutor: AiTaskExecutor,
        mcpInvoker: ReadOnlyMcpInvoker? = null
    ): SwarmRunState {
        val clampedTasks = tasks.take(5)
        if (clampedTasks.isEmpty()) return _state.value

        cancelAll()
        val runId = "swarm_${UUID.randomUUID().toString().take(8)}"
        val startedMs = System.currentTimeMillis()
        val mcpAppendix = buildReadOnlyMcpAppendix(mcpComponents)

        val initialWorkers = clampedTasks.map { spec ->
            SwarmWorkerState(
                taskId = spec.id,
                title = spec.title,
                agentName = spec.agentName,
                providerUsed = spec.preferredProvider,
                status = SwarmWorkerStatus.QUEUED
            )
        }
        _state.value = SwarmRunState(
            runId = runId,
            goal = goal.trim(),
            presetName = presetName,
            isRunning = true,
            enableCriticPass = enableCriticPass,
            workers = initialWorkers
        )

        val safeGoal = if (applyPiiMask) PiiMasker.mask(goal).maskedText else goal

        supervisorScope {
            activeRunJob = coroutineContext[Job]

            val deferredWorkers = clampedTasks.map { spec ->
                val job = async(ioDispatcher) {
                    val workerStart = System.currentTimeMillis()
                    updateWorker(spec.id) {
                        it.copy(status = SwarmWorkerStatus.RUNNING)
                    }
                    try {
                        val safeTaskPrompt = if (applyPiiMask) PiiMasker.mask(spec.subtaskPrompt).maskedText else spec.subtaskPrompt
                        val sysPrompt = buildString {
                            appendLine("You are ${spec.agentName} executing a parallel subtask inside a coordinated multi-agent swarm.")
                            appendLine(spec.systemInstruction)
                            if (ragContext.isNotBlank()) {
                                appendLine("\nVault / Graph Context:\n${ragContext.take(2200)}")
                            }
                            if (spec.useReadOnlyMcpTools && mcpAppendix.isNotBlank()) {
                                appendLine("\n$mcpAppendix")
                            }
                            appendLine("\nBe crisp, evidence-grounded, and concise (under 240 words). Wrap suggested commands in ```bash blocks.")
                        }
                        val userPrompt = "Swarm Goal: $safeGoal\nYour Subtask (${spec.title}):\n$safeTaskPrompt"
                        val (usedProv, firstReply) = aiExecutor.execute(spec.preferredProvider, sysPrompt, userPrompt)
                        val toolNotes = mutableListOf<String>()
                        var finalOutput = firstReply

                        if (spec.useReadOnlyMcpTools && mcpInvoker != null) {
                            val seenCalls = mutableSetOf<String>()
                            val accumulatedObservations = mutableListOf<String>()
                            var hop = 0
                            while (hop < MAX_WORKER_MCP_HOPS) {
                                val calls = MCP_CALL_REGEX.findAll(finalOutput).take(3).toList()
                                if (calls.isEmpty()) break

                                data class ReadyToolCall(
                                    val comp: McpComponent,
                                    val tool: McpToolDescriptor,
                                    val argsJson: String,
                                    val signature: String
                                )

                                val readyReadOnly = mutableListOf<ReadyToolCall>()
                                val hopNotes = mutableListOf<String>()
                                var stoppedByRepeat = false

                                calls.forEach { m ->
                                    val compId = m.groupValues[1].trim()
                                    val toolName = m.groupValues[2].trim()
                                    val argsJson = m.groupValues[3].trim().ifBlank { "{}" }
                                    val callSig = "$compId/$toolName|$argsJson"
                                    if (!seenCalls.add(callSig)) {
                                        stoppedByRepeat = true
                                        hopNotes.add("Skipped duplicate MCP call `$compId/$toolName` to prevent loop.")
                                        return@forEach
                                    }
                                    val comp = mcpComponents.firstOrNull { it.id == compId && it.enabled }
                                    val tool = comp?.tools?.firstOrNull { it.name == toolName }
                                    when {
                                        comp != null && tool != null && tool.isReadOnly -> {
                                            readyReadOnly.add(ReadyToolCall(comp, tool, argsJson, callSig))
                                        }
                                        comp != null && tool != null -> {
                                            toolNotes.add("${comp.name}/${tool.name} [GATED]")
                                            hopNotes.add("Tool `${comp.name}/${tool.name}` requires explicit human approval and was NOT auto-run.")
                                        }
                                        else -> {
                                            hopNotes.add("Tool `$compId/$toolName` not found or component disabled.")
                                        }
                                    }
                                }

                                val readResults = if (readyReadOnly.isNotEmpty()) {
                                    coroutineScope {
                                        readyReadOnly.map { call ->
                                            async(ioDispatcher) {
                                                call to mcpInvoker.invokeReadOnly(call.comp, call.tool, call.argsJson)
                                            }
                                        }.awaitAll()
                                    }
                                } else emptyList()

                                readResults.forEach { (call, res) ->
                                    toolNotes.add("${call.comp.name}/${call.tool.name} (${if (res.success) "OK" else "ERR"})")
                                    hopNotes.add("Tool `${call.comp.name}/${call.tool.name}`:\n${res.outputJson.take(1200)}")
                                }

                                if (hopNotes.isEmpty() || (readyReadOnly.isEmpty() && stoppedByRepeat)) break
                                accumulatedObservations.addAll(hopNotes)
                                hop++

                                val followUp = buildString {
                                    appendLine("Original Subtask: $safeTaskPrompt")
                                    appendLine("\nMCP Observations (Hop $hop/$MAX_WORKER_MCP_HOPS):")
                                    appendLine(accumulatedObservations.joinToString("\n\n"))
                                    if (hop < MAX_WORKER_MCP_HOPS && readyReadOnly.isNotEmpty()) {
                                        appendLine("\nIf another read-only MCP call is needed, emit [[MCP_CALL: ...]]; otherwise synthesize your final findings.")
                                    } else {
                                        appendLine("\nSynthesize your final subtask findings cleanly without further tool calls.")
                                    }
                                }
                                finalOutput = aiExecutor.execute(usedProv, sysPrompt, followUp).second
                            }
                        }

                        finalOutput = finalOutput.replace(MCP_CALL_REGEX, "").trim()
                        val elapsed = System.currentTimeMillis() - workerStart
                        updateWorker(spec.id) {
                            it.copy(
                                providerUsed = usedProv,
                                status = SwarmWorkerStatus.DONE,
                                latencyMs = elapsed,
                                outputText = finalOutput,
                                toolsUsed = toolNotes
                            )
                        }
                    } catch (ce: CancellationException) {
                        val elapsed = System.currentTimeMillis() - workerStart
                        withContext(NonCancellable) {
                            updateWorker(spec.id) {
                                it.copy(
                                    status = SwarmWorkerStatus.CANCELLED,
                                    latencyMs = elapsed,
                                    errorMessage = "Cancelled"
                                )
                            }
                        }
                        throw ce
                    } catch (t: Throwable) {
                        val elapsed = System.currentTimeMillis() - workerStart
                        updateWorker(spec.id) {
                            it.copy(
                                status = SwarmWorkerStatus.FAILED,
                                latencyMs = elapsed,
                                errorMessage = t.message ?: "Worker failed"
                            )
                        }
                    }
                }
                activeJobs[spec.id] = job
                job
            }

            deferredWorkers.forEach { deferred ->
                try {
                    deferred.await()
                } catch (ce: CancellationException) {
                    if (!isActive) throw ce
                }
            }
            activeJobs.clear()

            val currentWorkers = _state.value.workers
            val completedOutputs = currentWorkers.filter { it.status == SwarmWorkerStatus.DONE && it.outputText.isNotBlank() }

            // Collect blast-radius PolicyGuardrail checks on all extracted shell commands across workers
            val blastWarnings = mutableListOf<String>()
            completedOutputs.forEach { w ->
                BASH_BLOCK_REGEX.findAll(w.outputText).forEach { m ->
                    val cmd = m.groupValues[1].trim()
                    val eval = PolicyGuardrailEngine.evaluate(cmd)
                    if (eval.status != PolicyStatus.PASS) {
                        eval.findings.forEach { f ->
                            blastWarnings.add("[${w.agentName}] ${f.ruleId}: ${f.title} (${cmd.lineSequence().firstOrNull()?.take(48).orEmpty()})")
                        }
                    }
                }
            }

            // Coordinator synthesis pass
            val synthesisText = if (completedOutputs.isNotEmpty()) {
                val synthesisInput = buildString {
                    appendLine("Goal: $safeGoal")
                    appendLine("\nParallel Worker Reports (${completedOutputs.size}/${currentWorkers.size} succeeded):")
                    completedOutputs.forEach { w ->
                        appendLine("\n### ${w.title} (${w.agentName} · ${w.providerUsed.displayName} · ${w.latencyMs}ms)")
                        appendLine(w.outputText.take(1500))
                    }
                }
                try {
                    aiExecutor.execute(
                        clampedTasks.first().preferredProvider,
                        "You are the Multi-Agent Coordinator. Merge parallel specialist reports into a crisp prioritized action plan with top risks, exact next commands (in ```bash blocks), and verification steps.",
                        synthesisInput
                    ).second
                } catch (ce: CancellationException) {
                    throw ce
                } catch (err: Throwable) {
                    "Synthesis fallback (${err.message}):\n\n" + completedOutputs.joinToString("\n\n") { "**${it.title}**\n${it.outputText}" }
                }
            } else {
                "No worker completed successfully. Review worker errors and retry."
            }

            // Optional Critic pass inspecting Coordinator Synthesis & blast radius
            val criticText = if (enableCriticPass && completedOutputs.isNotEmpty()) {
                try {
                    val criticPrompt = buildString {
                        appendLine("Goal: $safeGoal")
                        if (blastWarnings.isNotEmpty()) {
                            appendLine("Automated PolicyGuardrail Alerts:")
                            blastWarnings.forEach { appendLine("- $it") }
                        }
                        appendLine("\nProposed Coordinator Plan:\n${synthesisText.take(2200)}")
                    }
                    aiExecutor.execute(
                        clampedTasks.last().preferredProvider,
                        "You are an Adversarial Governance Critic. Briefly verify safety, call out missing prerequisites or destructive blast radius, and provide a VERDICT (APPROVE WITH CONTROLS / CAUTION / REVISE) plus rollback checklist.",
                        criticPrompt
                    ).second
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    "Critic check skipped: ${t.message}"
                }
            } else ""

            val totalMs = System.currentTimeMillis() - startedMs
            _state.update {
                it.copy(
                    isRunning = false,
                    coordinatorSynthesis = synthesisText,
                    criticVerdict = criticText,
                    blastRadiusWarnings = blastWarnings.distinct(),
                    totalElapsedMs = totalMs
                )
            }
            activeRunJob = null
        }

        return _state.value
    }

    fun cancelWorker(taskId: String) {
        activeJobs[taskId]?.cancel()
        updateWorker(taskId) {
            if (it.status == SwarmWorkerStatus.RUNNING || it.status == SwarmWorkerStatus.QUEUED) {
                it.copy(status = SwarmWorkerStatus.CANCELLED, errorMessage = "Cancelled by user")
            } else it
        }
    }

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        activeRunJob?.cancel()
        activeRunJob = null
        _state.update { st ->
            st.copy(
                isRunning = false,
                workers = st.workers.map { w ->
                    if (w.status == SwarmWorkerStatus.RUNNING || w.status == SwarmWorkerStatus.QUEUED) {
                        w.copy(status = SwarmWorkerStatus.CANCELLED, errorMessage = "Swarm stopped")
                    } else w
                }
            )
        }
    }

    private fun updateWorker(taskId: String, transform: (SwarmWorkerState) -> SwarmWorkerState) {
        _state.update { st ->
            st.copy(workers = st.workers.map { w -> if (w.taskId == taskId) transform(w) else w })
        }
    }

    private fun buildReadOnlyMcpAppendix(components: List<McpComponent>): String {
        val enabled = components.filter { it.enabled && it.endpointUrl.isNotBlank() && it.tools.any { t -> t.isReadOnly } }
        if (enabled.isEmpty()) return ""
        return buildString {
            appendLine("Read-Only MCP Tools Available (up to $MAX_WORKER_MCP_HOPS hops; invoke using `[[MCP_CALL: compId/toolName | {\"key\":\"val\"}]]`):")
            enabled.take(4).forEach { comp ->
                comp.tools.filter { it.isReadOnly }.take(6).forEach { t ->
                    appendLine("- ${comp.id}/${t.name}: ${t.description.take(80)}")
                }
            }
        }.trim()
    }

    companion object {
        const val MAX_WORKER_MCP_HOPS = 3
        private val MCP_CALL_REGEX = Regex("""\[\[MCP_CALL:\s*([^/\s|]+)/([^\s|]+)\s*\|\s*(\{.*?\})\s*]]""", RegexOption.DOT_MATCHES_ALL)
        private val BASH_BLOCK_REGEX = Regex("""```(?:bash|sh|shell|zsh)?\s*\n([^`]+)```""", RegexOption.IGNORE_CASE)
    }
}
