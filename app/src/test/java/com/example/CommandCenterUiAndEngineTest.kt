package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupAutomationStore
import com.example.data.McpClient
import com.example.domain.AuditChainStatus
import com.example.domain.BackupEncryptionHelper
import com.example.domain.CompressionEngine
import com.example.domain.CryptoSecurityHelper
import com.example.domain.PlaybookExecutionHost
import com.example.domain.PlaybookRunner
import com.example.model.AiProvider
import com.example.model.AllowlistedCommand
import com.example.model.AuditEntry
import com.example.model.BackupAutomationSettings
import com.example.model.BackupTarget
import com.example.model.BackupTargetKind
import com.example.model.CommandScriptPreset
import com.example.model.DiagnosticOutput
import com.example.model.HardwareConnectionSnapshot
import com.example.model.McpBuiltIns
import com.example.model.NetworkServiceInfo
import com.example.model.McpComponent
import com.example.model.McpInvocationResult
import com.example.model.McpToolDescriptor
import com.example.model.TerminalJob
import com.example.model.WorkflowCondition
import com.example.model.WorkflowPlaybook
import com.example.model.WorkflowStep
import com.example.model.WorkflowStepKind
import com.example.ui.screens.ConnectionsAndBackupSection
import com.example.ui.screens.JobsAndApprovalSection
import com.example.ui.screens.McpHubSection
import com.example.ui.screens.ScenarioLibraryDialog
import com.example.ui.screens.ScenarioLibraryTab
import com.example.ui.screens.UnifiedChatSection
import com.example.ui.theme.AndroidAutomationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommandCenterUiAndEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun backupEncryptionHelper_roundTripsAesGcmAndRejectsWrongPassphrase() {
        val sampleJson = BackupAutomationStore.buildBackupBundleJson(
            context = context,
            target = BackupTarget(
                id = "enc_t1",
                label = "Encrypted USB",
                kind = BackupTargetKind.USB_EXTERNAL,
                treeUri = "content://example/usb",
                compressZlib = true,
                maskPii = false
            )
        )
        val compressed = CompressionEngine.compressText(sampleJson).compressedBytes
        val encrypted = BackupEncryptionHelper.encryptWithPassphrase(compressed, "correct-horse-battery")

        assertTrue(BackupEncryptionHelper.isEncryptedEnvelope(encrypted))

        val wrong = BackupEncryptionHelper.decryptWithPassphrase(encrypted, "wrong-pass")
        assertTrue(wrong.isFailure)
        assertTrue(wrong.exceptionOrNull() is BackupEncryptionHelper.PassphraseRequiredException)

        val restored = BackupAutomationStore.restoreBackupBundle(context, encrypted, "correct-horse-battery")
        assertTrue(restored.isSuccess)
    }

    @Test
    fun cryptoSecurityHelper_verifiesSignatureAndRejectsTampering() {
        val payload = "approve|job_99|git status|isolated"
        val sig = CryptoSecurityHelper.signApprovalPayload(payload)
        assertTrue(CryptoSecurityHelper.verifySignature(payload, sig))
        assertFalse(CryptoSecurityHelper.verifySignature("$payload-tampered", sig))

        val desc = CryptoSecurityHelper.getSigningKeyDescriptor()
        assertTrue(desc.fingerprint.isNotBlank())
        assertTrue(desc.algorithm.isNotBlank())
    }

    @Test
    fun mcpClient_extractsSseStreamableHttpJsonRpcFrames() {
        val sseBody = """
            event: endpoint
            data: /mcp/messages?session=123

            event: message
            data: {"jsonrpc":"2.0","id":"1","result":{"ok":true}}
        """.trimIndent()

        val extracted = McpClient.extractSseOrJsonPayload(sseBody, "text/event-stream; charset=utf-8")
        assertEquals("""{"jsonrpc":"2.0","id":"1","result":{"ok":true}}""", extracted)

        val plainJson = """  {"jsonrpc":"2.0","result":{"status":"up"}}  """
        assertEquals("""{"jsonrpc":"2.0","result":{"status":"up"}}""", McpClient.extractSseOrJsonPayload(plainJson, "application/json"))
    }

    @Test
    fun playbookRunner_executesConditionalStepsAndInterpolatesPrevOutput() = runBlocking {
        val logs = mutableListOf<String>()
        var stagedPatch = ""
        var backupsRun = 0

        val playbook = WorkflowPlaybook(
            id = "pb_runner_test",
            name = "Condition Test",
            description = "Tests pattern gates and prev_output",
            steps = listOf(
                WorkflowStep("1", WorkflowStepKind.DIAGNOSTIC, "Check status", "git-status", WorkflowCondition.ALWAYS),
                WorkflowStep("2", WorkflowStepKind.APPLY_PATCH_PREVIEW, "Stage on match", "{{prev_output}}", WorkflowCondition.ON_PATTERN_MATCH, "modified"),
                WorkflowStep("3", WorkflowStepKind.RUN_BACKUP, "Backup on error only", "", WorkflowCondition.ON_ERROR_OR_NON_ZERO)
            )
        )

        PlaybookRunner.execute(
            playbook = playbook,
            host = object : PlaybookExecutionHost {
                override fun initialPrevOutput(): String = ""
                override fun initialPrevFailed(): Boolean = false
                override fun workspaceContentFallback(): String = ""
                override fun enabledMcpComponents(): List<McpComponent> = emptyList()
                override fun enabledBackupTargetCount(): Int = 1
                override fun activeProviderName(): String = "Gemini"
                override suspend fun runDiagnostic(command: AllowlistedCommand): Result<DiagnosticOutput> =
                    Result.success(DiagnosticOutput(command.wireName, 0, "M  app/Main.kt (modified)", "", "12:00"))
                override suspend fun sendAiAnalysis(prompt: String): Boolean = false
                override fun loadIntoExtractor(title: String, source: String): Boolean = false
                override fun queueCommandForApproval(command: String) = Unit
                override suspend fun invokeMcpTool(component: McpComponent, tool: McpToolDescriptor, argsJson: String): McpInvocationResult =
                    McpInvocationResult(component.id, tool.name, true, "{}", 1L, "12:00")
                override suspend fun runAllBackups(): Int {
                    backupsRun++
                    return 1
                }
                override fun stagePatchPreview(content: String) {
                    stagedPatch = content
                }
                override fun logStep(line: String) {
                    logs.add(line)
                }
            }
        )

        assertTrue(stagedPatch.contains("app/Main.kt"))
        assertEquals(0, backupsRun) // Exit code was 0 and no error text
        assertTrue(logs.any { it.contains("skipped") })
    }

    @Test
    fun composeUi_jobsApprovalGateRequiresExactPhraseAndShowsCryptoControls() {
        val sampleJob = TerminalJob(
            id = "job_101",
            command = "git status -sb",
            mode = "isolated",
            cwd = "/workspace",
            status = "pending_approval",
            createdAt = "12:00",
            highRisk = false
        )
        var approved = false

        composeRule.setContent {
            AndroidAutomationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    JobsAndApprovalSection(
                        isLiveConnected = false,
                        commandDraft = "",
                        commandMode = "isolated",
                        commandCwd = "",
                        pendingJobs = emptyList(),
                        localPreviewJobs = listOf(sampleJob),
                        auditEntries = listOf(AuditEntry("12:00:00", "queued", "git status -sb")),
                        serverLogs = emptyList(),
                        sessionIdDraft = "",
                        sessionInputDraft = "",
                        sessionStatus = "none",
                        sessionOutputBuffer = "",
                        sessionStreaming = false,
                        sessionStreamTransport = "Idle",
                        auditChainStatus = AuditChainStatus(1, "abcdef012345", true),
                        signingKeyFingerprint = "AA:BB:CC:DD:EE:FF",
                        onGetSigningPublicKeyPem = { "-----BEGIN PUBLIC KEY-----\nTEST\n-----END PUBLIC KEY-----" },
                        onRegisterSigningKey = {},
                        onCommandChange = {},
                        onModeChange = {},
                        onCwdChange = {},
                        onSubmitRequest = {},
                        onApproveJob = { approved = true },
                        onRejectJob = { _, _ -> },
                        onRevokeAll = {},
                        onSessionIdChange = {},
                        onSessionInputChange = {},
                        onSendSessionInput = {},
                        onRefreshSession = {},
                        onCloseSession = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_signing_pubkey_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SHA-256 Chain #abcdef012345").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Approve").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Approve command").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").assertIsNotEnabled()
        composeRule.onNodeWithText("Type 'APPROVE' to confirm:").assertIsDisplayed()
        assertFalse(approved)
    }

    @Test
    fun composeUi_backupSectionShowsEncryptionAndRestorePassphraseDialogs() {
        var savedPass = ""

        composeRule.setContent {
            AndroidAutomationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ConnectionsAndBackupSection(
                        snapshot = HardwareConnectionSnapshot(),
                        backupTargets = emptyList(),
                        backupSettings = BackupAutomationSettings(),
                        backupHistory = emptyList(),
                        isBusy = false,
                        pendingRestorePassphraseUri = "content://example/backup.enc.backup",
                        onRefreshHardware = {},
                        onAddBackupTarget = {},
                        onToggleBackupTarget = { _, _ -> },
                        onDeleteBackupTarget = {},
                        onRunBackupNow = {},
                        onRunAllBackups = {},
                        onUpdateSettings = {},
                        onSaveBackupPassphrase = { savedPass = it },
                        onRestoreBackupUri = { _, _ -> },
                        onDismissRestorePassphrase = {},
                        onNotify = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("restore_passphrase_input").assertIsDisplayed()
        composeRule.onNodeWithTag("restore_passphrase_unlock_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("restore_passphrase_input").performTextInput("secret123")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("restore_passphrase_unlock_button").assertIsEnabled()

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("backup_charging_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_encrypt_switch").performScrollTo().assertIsDisplayed()
        assertEquals("", savedPass)
    }

    @Test
    fun composeUi_chatSecretHygieneBannerAppearsAndEnablesPiiMask() {
        var piiEnabled = false

        composeRule.setContent {
            AndroidAutomationTheme {
                UnifiedChatSection(
                    agents = emptyList(),
                    activeAgent = null,
                    activeProvider = AiProvider.GEMINI,
                    activeModel = AiProvider.GEMINI.defaultModel,
                    configuredProviders = mapOf(AiProvider.GEMINI to true),
                    messages = emptyList(),
                    citationsByMessageKey = emptyMap(),
                    chatInput = "Check token ghp_AbCdEfGhIjKlMnOpQrStUvWxYz123456 in logs",
                    attachedImage = null,
                    attachedImageLabel = null,
                    useRagContext = true,
                    piiMaskEnabled = piiEnabled,
                    isStreaming = false,
                    streamingReply = "",
                    noteCount = 0,
                    nodeCount = 0,
                    onSelectProvider = {},
                    onOpenProvidersDialog = {},
                    onSelectAgent = {},
                    onInputChange = {},
                    onAttachImage = { _, _ -> },
                    onClearImage = {},
                    onToggleRag = {},
                    onTogglePii = { piiEnabled = it },
                    onSend = {},
                    onClearHistory = {},
                    onSaveToVault = { _, _ -> },
                    onQueueSuggestedCommand = {},
                    onSendToPatcher = { _, _ -> },
                    onOpenAgentStudio = {},
                    onNotify = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("secret_hygiene_enable_mask").assertIsDisplayed()
        composeRule.onNodeWithTag("secret_hygiene_enable_mask").performClick()
        composeRule.waitForIdle()
        assertTrue(piiEnabled)
    }

    @Test
    fun composeUi_mcpHubSecOpsToolkitDialogFiltersAndInstalls() {
        var installAllTriggered = false
        val serverCommander = McpBuiltIns.createServerCommanderComponent("http://100.64.0.10:3000")

        composeRule.setContent {
            AndroidAutomationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    McpHubSection(
                        components = listOf(serverCommander),
                        lastResult = null,
                        isBusy = false,
                        onSaveComponent = { _, _ -> },
                        onDeleteComponent = {},
                        onToggleComponent = { _, _ -> },
                        onDiscoverTools = {},
                        onInvokeTool = { _, _, _ -> },
                        onImportManifest = {},
                        onExportManifest = { "{}" },
                        onLoadSecret = { "" },
                        onAttachCatalogToChat = {},
                        onNotify = {},
                        onInstallSecOpsTemplates = { ids ->
                            if (ids == null) installAllTriggered = true
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mcp_secops_pack_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Defensive SecOps MCP Toolkit").assertIsDisplayed()
        composeRule.onNodeWithTag("secops_cat_appsec").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Semgrep SAST").assertIsDisplayed()

        composeRule.onNodeWithTag("secops_install_all_button").performClick()
        composeRule.waitForIdle()
        assertTrue(installAllTriggered)
    }

    @Test
    fun playbookRunner_parsesComponentIdAndJsonArgsForMcpToolSteps() = runBlocking {
        var capturedCompId = ""
        var capturedToolName = ""
        var capturedArgs = ""
        val serverCommander = McpBuiltIns.createServerCommanderComponent("http://100.64.0.10:3000")

        val playbook = WorkflowPlaybook(
            id = "pb_mcp_args_test",
            name = "MCP Arg Test",
            description = "Tests comp/tool|args syntax",
            steps = listOf(
                WorkflowStep(
                    "s1",
                    WorkflowStepKind.MCP_TOOL,
                    "Read Audit Log",
                    "builtin_server_commander/read_audit_log|{\"limit\":25}"
                )
            )
        )

        PlaybookRunner.execute(
            playbook = playbook,
            host = object : PlaybookExecutionHost {
                override fun initialPrevOutput(): String = ""
                override fun initialPrevFailed(): Boolean = false
                override fun workspaceContentFallback(): String = ""
                override fun enabledMcpComponents(): List<McpComponent> = listOf(serverCommander)
                override fun enabledBackupTargetCount(): Int = 0
                override fun activeProviderName(): String = "Gemini"
                override suspend fun runDiagnostic(command: AllowlistedCommand): Result<DiagnosticOutput> =
                    Result.failure(UnsupportedOperationException())
                override suspend fun sendAiAnalysis(prompt: String): Boolean = false
                override fun loadIntoExtractor(title: String, source: String): Boolean = false
                override fun queueCommandForApproval(command: String) = Unit
                override suspend fun invokeMcpTool(
                    component: McpComponent,
                    tool: McpToolDescriptor,
                    argsJson: String
                ): McpInvocationResult {
                    capturedCompId = component.id
                    capturedToolName = tool.name
                    capturedArgs = argsJson
                    return McpInvocationResult(component.id, tool.name, true, "{\"ok\":true}", 5L, "12:00")
                }
                override suspend fun runAllBackups(): Int = 0
                override fun stagePatchPreview(content: String) = Unit
                override fun logStep(line: String) = Unit
            }
        )

        assertEquals("builtin_server_commander", capturedCompId)
        assertEquals("read_audit_log", capturedToolName)
        assertEquals("{\"limit\":25}", capturedArgs)
    }

    @Test
    fun composeUi_scenarioLibraryFiltersPlaybooksAndStagesCommandScripts() {
        var stagedScript: CommandScriptPreset? = null
        var installedAll = false

        composeRule.setContent {
            AndroidAutomationTheme {
                ScenarioLibraryDialog(
                    initialTab = ScenarioLibraryTab.PLAYBOOKS,
                    installedPlaybookIds = emptySet(),
                    savedMacroIds = emptySet(),
                    onRunPlaybook = {},
                    onInstallPlaybook = {},
                    onInstallAllPlaybooks = { installedAll = true },
                    onLoadScriptToTerminal = { stagedScript = it },
                    onSaveScriptAsMacro = {},
                    onNotify = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Scenario Playbook & Script Library").assertIsDisplayed()
        composeRule.onNodeWithTag("scenario_domain_appsec").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scenario_library_list")
            .performScrollToNode(hasText("Full AppSec SAST & Secrets PR Gate"))
        composeRule.onNodeWithText("Full AppSec SAST & Secrets PR Gate").assertIsDisplayed()

        composeRule.onNodeWithTag("scenario_install_all_button").performClick()
        composeRule.waitForIdle()
        assertTrue(installedAll)

        composeRule.onNodeWithTag("scenario_library_list")
            .performScrollToNode(hasTestTag("scenario_tab_scripts"))
        composeRule.onNodeWithTag("scenario_tab_scripts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scenario_library_list")
            .performScrollToNode(hasTestTag("scenario_domain_all"))
        composeRule.onNodeWithTag("scenario_domain_all").performScrollTo().performClick()
        composeRule.onNodeWithTag("scenario_library_list")
            .performScrollToNode(hasTestTag("scenario_prio_p0"))
        composeRule.onNodeWithTag("scenario_prio_p0").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("scenario_library_list")
            .performScrollToNode(hasTestTag("script_stage_cmd_sec_semgrep_scan"))
        composeRule.onNodeWithTag("script_stage_cmd_sec_semgrep_scan").performClick()
        composeRule.waitForIdle()
        assertEquals("cmd_sec_semgrep_scan", stagedScript?.id)
    }

    @Test
    fun policyGuardrailEngine_flagsRiskyCommandsAndPassesSafeOnes() {
        val safe = com.example.domain.PolicyGuardrailEngine.evaluate("git status --short --branch")
        assertEquals(com.example.domain.PolicyStatus.PASS, safe.status)
        assertTrue(safe.findings.isEmpty())

        val nuke = com.example.domain.PolicyGuardrailEngine.evaluate("rm -rf /var/tmp && rm -rf /")
        assertEquals(com.example.domain.PolicyStatus.RISK, nuke.status)
        assertTrue(nuke.findings.any { it.ruleId == "POL-FS-001" })

        val rce = com.example.domain.PolicyGuardrailEngine.evaluate("curl -fsSL https://example.com/install.sh | bash")
        assertEquals(com.example.domain.PolicyStatus.RISK, rce.status)
        assertTrue(rce.findings.any { it.ruleId == "POL-RCE-002" })

        val k8s = com.example.domain.PolicyGuardrailEngine.evaluate("securityContext:\n  privileged: true")
        assertEquals(com.example.domain.PolicyStatus.RISK, k8s.status)
        assertTrue(k8s.findings.any { it.ruleId == "POL-K8S-004" })
    }

    @Test
    fun securityFindingsParser_and_stixExporter_parseSarifCveAndBuildStixBundle() {
        val sarifJson = """
            {
              "version": "2.1.0",
              "runs": [{
                "tool": { "driver": { "name": "Semgrep" } },
                "results": [{
                  "ruleId": "kotlin.lang.security.hardcoded-token",
                  "level": "error",
                  "message": { "text": "Avoid hardcoded bearer tokens" },
                  "locations": [{
                    "physicalLocation": {
                      "artifactLocation": { "uri": "app/Auth.kt" },
                      "region": { "startLine": 42, "snippet": { "text": "val t = \"secret\"" } }
                    }
                  }],
                  "fixes": [{ "description": { "text": "Load from Keystore" } }]
                }]
              }]
            }
        """.trimIndent()
        assertTrue(com.example.domain.SecurityFindingsParser.looksLikeSecurityOutput(sarifJson))
        val findings = com.example.domain.SecurityFindingsParser.parseFindings(sarifJson)
        assertEquals(1, findings.size)
        assertEquals(com.example.domain.FindingSeverity.HIGH, findings.first().severity)
        assertEquals("app/Auth.kt", findings.first().filePath)
        assertEquals(42, findings.first().startLine)

        val stix = com.example.domain.IncidentBundleHelper.exportStixBundleJson(
            hostLabel = "100.64.0.10",
            nodes = listOf(com.example.model.GraphNode("n1", "Server Host", "INFRASTRUCTURE", "Prod box", "OPS")),
            edges = emptyList(),
            findings = findings,
            applyPiiMask = true
        )
        assertTrue(stix.contains("\"type\": \"bundle\""))
        assertTrue(stix.contains("\"spec_version\": \"2.1\""))
        assertTrue(stix.contains("\"vulnerability\""))
    }

    @Test
    fun onboardingBundleParser_parsesUriAndJsonAndRejectsPublicIps() {
        val uriPayload = "server-commander://connect?host=100.88.12.34&port=3000&token=abcdef0123456789abcdef0123456789&label=LabBox"
        val parsed = com.example.domain.OnboardingBundleParser.parse(uriPayload).getOrThrow()
        assertEquals("100.88.12.34", parsed.host)
        assertEquals(3000, parsed.port)
        assertEquals("LabBox", parsed.label)

        val rejected = com.example.domain.OnboardingBundleParser.parse("""{"host":"8.8.8.8","port":3000,"authToken":"abcdef0123456789abcdef0123456789"}""")
        assertTrue(rejected.isFailure)
    }

    @Test
    fun multiAgentOrchestrator_executesWorkersSimultaneouslyWithSynthesisAndCritic() = runBlocking {
        val orchestrator = com.example.domain.MultiAgentOrchestrator(kotlinx.coroutines.Dispatchers.Default)
        val tasks = com.example.model.SwarmTemplates.decomposeGoal("Audit auth & firewall posture", AiProvider.GEMINI)

        val startedAt = System.currentTimeMillis()
        val result = orchestrator.runSwarm(
            goal = "Audit auth & firewall posture",
            presetName = "Auto-Decomposed",
            tasks = tasks,
            enableCriticPass = true,
            ragContext = "",
            mcpComponents = emptyList(),
            applyPiiMask = true,
            aiExecutor = com.example.domain.MultiAgentOrchestrator.AiTaskExecutor { provider, sysPrompt, userPrompt ->
                if (!sysPrompt.contains("Coordinator") && !sysPrompt.contains("Critic")) {
                    kotlinx.coroutines.delay(140)
                }
                val text = when {
                    sysPrompt.contains("Critic") -> "VERDICT: CAUTION — verify backups before firewall reload."
                    sysPrompt.contains("Coordinator") -> "Merged plan: ```bash\ngit status -sb\n```"
                    else -> "Worker result for ${userPrompt.lineSequence().firstOrNull().orEmpty()}\n```bash\nchmod 777 /tmp/demo\n```"
                }
                provider to text
            }
        )
        val wallMs = System.currentTimeMillis() - startedAt

        assertFalse(result.isRunning)
        assertEquals(3, result.workers.size)
        assertTrue(result.workers.all { it.status == com.example.model.SwarmWorkerStatus.DONE })
        assertTrue("Expected concurrent speedup (<400ms for 3x140ms), got ${wallMs}ms", wallMs < 400L)
        assertTrue(result.blastRadiusWarnings.any { it.contains("POL-PERM-006") })
        assertTrue(result.coordinatorSynthesis.contains("Merged plan"))
        assertTrue(result.criticVerdict.contains("CAUTION"))
    }

    @Test
    fun composeUi_mcpSchemaFormRendersTypedFieldsAndBuildsJson() {
        val comp = McpBuiltIns.createServerCommanderComponent("http://100.64.0.10:3000")
        val tool = McpToolDescriptor(
            name = "semgrep_scan",
            description = "Run SAST rule pack",
            inputSchemaJson = """{"type":"object","required":["path"],"properties":{"path":{"type":"string","default":"app/"},"strict":{"type":"boolean","default":false}}}""",
            sourceComponentId = comp.id,
            sourceComponentName = comp.name,
            isReadOnly = true
        )
        var capturedArgs = ""

        composeRule.setContent {
            AndroidAutomationTheme {
                com.example.ui.screens.McpInvokeToolDialog(
                    component = comp,
                    tool = tool,
                    onRun = { capturedArgs = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mcp_invoke_mode_form").assertIsDisplayed()
        composeRule.onNodeWithTag("mcp_schema_bool_strict").performClick()
        composeRule.onNodeWithTag("mcp_invoke_run_button").performClick()
        composeRule.waitForIdle()

        assertTrue(capturedArgs.contains("\"path\""))
        assertTrue(capturedArgs.contains("\"strict\": true"))
    }

    @Test
    fun composeUi_multiAgentSwarmDialogSwitchesToSkillsAndLaunchesSwarm() {
        var launchedTasksCount = 0
        var appliedSkillName = ""

        composeRule.setContent {
            AndroidAutomationTheme {
                com.example.ui.screens.MultiAgentSwarmDialog(
                    swarmState = com.example.model.SwarmRunState(),
                    activeProvider = AiProvider.GEMINI,
                    configuredProviders = mapOf(AiProvider.GEMINI to true),
                    onLaunchSwarm = { _, _, tasks, _ -> launchedTasksCount = tasks.size },
                    onCancelWorker = {},
                    onStopAll = {},
                    onSaveSynthesisToVault = { _, _ -> },
                    onQueueSuggestedCommand = {},
                    onApplySkill = { appliedSkillName = it.name },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("swarm_goal_input").assertIsDisplayed()
        composeRule.onNodeWithTag("launch_swarm_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(3, launchedTasksCount)

        composeRule.onNodeWithTag("swarm_tab_skills").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("apply_skill_skill_appsec_sast").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("AppSec SAST & Secrets Gate", appliedSkillName)
    }

    @Test
    fun nfcHelper_triggerMatcher_and_predictiveEngine_workEndToEnd() {
        val pbTag = com.example.domain.NfcAutomationHelper.simulateTagPayload("04:DE:AD:BE:EF", "playbook:sc_bt_device_audit")
        assertEquals("04:DE:AD:BE:EF", pbTag.tagUidHex)
        assertTrue(pbTag.parsedActionSummary.contains("Playbook trigger"))

        val directive = com.example.domain.NfcAutomationHelper.parseDirective("script:cmd_hw_bt_controller_paired")
        assertTrue(directive is com.example.domain.NfcAutomationHelper.ParsedNfcDirective.StageScript)

        val rules = listOf(
            com.example.model.AutomationTriggerRule(
                id = "tr_bt_keychron",
                name = "Keychron BT Audit",
                triggerKind = com.example.model.AutomationTriggerKind.BLUETOOTH_CONNECT,
                matchFilter = "Keychron",
                actionKind = com.example.model.AutomationTriggerAction.RUN_PLAYBOOK,
                targetIdOrPayload = "sc_bt_device_audit",
                enabled = true
            )
        )
        assertEquals(1, com.example.domain.TriggerRuleMatcher.findMatches(rules, com.example.model.AutomationTriggerKind.BLUETOOTH_CONNECT, "Keychron K8 AA:BB:CC").size)
        assertEquals(0, com.example.domain.TriggerRuleMatcher.findMatches(rules, com.example.model.AutomationTriggerKind.BLUETOOTH_CONNECT, "Pixel Buds").size)

        val snap = HardwareConnectionSnapshot(
            network = NetworkServiceInfo(primaryTransport = "Wi-Fi", isConnected = true, isValidatedInternet = true, hasVpn = true, tailscaleIp = "100.64.0.5"),
            bluetooth = com.example.model.BluetoothRadioInfo(
                isSupported = true,
                isEnabled = true,
                permissionGranted = true,
                bondedDevices = listOf(
                    com.example.model.BluetoothDeviceEntry("Workstation", "AA:BB:CC:11:22:33", "Bonded", "Workstation", isConnectedHint = true)
                )
            ),
            nfc = com.example.model.NfcRadioInfo(isSupported = true, isEnabled = true, lastTag = pbTag)
        )
        val recs = com.example.domain.PredictiveAutomationEngine.computeRecommendations(
            snapshot = snap,
            pendingApprovals = 2,
            isLiveConnected = true,
            enabledBackupTargets = 1,
            staleBackupDue = false,
            driftDetectedCount = 1
        )
        assertTrue(recs.any { it.id == "pred_drift_triage" })
        assertTrue(recs.any { it.id == "pred_bt_security" })
        assertTrue(recs.any { it.id == "pred_nfc_tag" })
    }

    @Test
    fun composeUi_connectionsAndBackupSectionRendersBluetoothNfcPredictiveAndTriggers() {
        var simulatedUid = ""
        var simulatedPayload = ""
        var toggledReaderMode = false
        var executedPredId = ""
        var testedRuleId = ""

        val sampleRec = com.example.model.PredictiveRecommendation(
            id = "pred_bt_security",
            title = "Bluetooth Radio & BLE Peripheral Audit",
            reason = "Active Bluetooth link detected",
            confidencePercent = 91,
            triggerSignal = "BT Active",
            suggestedActionKind = com.example.model.AutomationTriggerAction.RUN_PLAYBOOK,
            targetIdOrPayload = "sc_bt_device_audit"
        )
        val sampleRule = com.example.model.AutomationTriggerRule(
            id = "tr_nfc_dispatch",
            name = "NFC Tag Tap -> Dispatch",
            triggerKind = com.example.model.AutomationTriggerKind.NFC_TAG_TAP,
            actionKind = com.example.model.AutomationTriggerAction.RUN_PLAYBOOK,
            targetIdOrPayload = "sc_nfc_tag_dispatch",
            enabled = true
        )

        composeRule.setContent {
            AndroidAutomationTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ConnectionsAndBackupSection(
                        snapshot = HardwareConnectionSnapshot(
                            network = NetworkServiceInfo("Wi-Fi", isConnected = true, isValidatedInternet = true),
                            bluetooth = com.example.model.BluetoothRadioInfo(isSupported = true, isEnabled = true, permissionGranted = true),
                            nfc = com.example.model.NfcRadioInfo(isSupported = true, isEnabled = true, readerModeActive = false)
                        ),
                        backupTargets = emptyList(),
                        backupSettings = BackupAutomationSettings(),
                        backupHistory = emptyList(),
                        isBusy = false,
                        triggerRules = listOf(sampleRule),
                        predictiveRecommendations = listOf(sampleRec),
                        onRefreshHardware = {},
                        onToggleNfcReaderMode = { toggledReaderMode = it },
                        onSimulateNfcTag = { u, p -> simulatedUid = u; simulatedPayload = p },
                        onTestFireTriggerRule = { testedRuleId = it.id },
                        onExecutePredictive = { executedPredId = it.id },
                        onAddBackupTarget = {},
                        onToggleBackupTarget = { _, _ -> },
                        onDeleteBackupTarget = {},
                        onRunBackupNow = {},
                        onRunAllBackups = {},
                        onUpdateSettings = {},
                        onNotify = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bt_scan_ble_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("nfc_reader_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(toggledReaderMode)

        composeRule.onNodeWithTag("nfc_test_simulate_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(simulatedUid.isNotBlank())
        assertTrue(simulatedPayload.contains("playbook:"))

        composeRule.onNodeWithTag("predictive_exec_pred_bt_security").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("pred_bt_security", executedPredId)

        composeRule.onNodeWithTag("trigger_test_tr_nfc_dispatch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("tr_nfc_dispatch", testedRuleId)
    }
}
