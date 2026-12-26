package com.example.model

/**
 * Reusable structured Agent Skill combining persona system instructions, preferred MCP tools,
 * Vault RAG focus tags, ABAC clearance floor, and output expectations.
 */
data class AgentSkillPreset(
    val id: String,
    val name: String,
    val category: String,
    val summary: String,
    val systemInstruction: String,
    val recommendedTools: List<String>,
    val ragTags: List<String>,
    val requiredClearance: SecurityClearance = SecurityClearance.STANDARD,
    val suggestedPrompt: String
)

object BuiltInAgentSkills {
    fun all(): List<AgentSkillPreset> = listOf(
        AgentSkillPreset(
            id = "skill_appsec_sast",
            name = "AppSec SAST & Secrets Gate",
            category = "AppSec",
            summary = "Inspects diffs and manifests via Semgrep/Gitleaks MCP for CWEs & secret leaks.",
            systemInstruction = "Act as Principal AppSec Reviewer. Prioritize exploitable CWEs, credential leaks, and auth bypasses. Output exact findings with file, line, severity, and minimal unified fix.",
            recommendedTools = listOf("semgrep_scan", "scan_diff", "read_file"),
            ragTags = listOf("appsec", "sast", "secrets"),
            requiredClearance = SecurityClearance.ELEVATED,
            suggestedPrompt = "Run an AppSec SAST & secret hygiene audit on current changes and propose minimal exact fixes."
        ),
        AgentSkillPreset(
            id = "skill_zero_trust",
            name = "Tailscale Zero-Trust & ACL Auditor",
            category = "NetSec",
            summary = "Audits Tailnet ACL exposure, open sockets, firewall binds, and SSH posture.",
            systemInstruction = "Act as Zero-Trust Network Architect. Verify listeners bind only to loopback or 100.64.0.0/10, flag wildcard 0.0.0.0/0 rules, and validate SSH/API bearer boundaries.",
            recommendedTools = listOf("tailscale_status", "capabilities", "trivy_fs"),
            ragTags = listOf("tailscale", "acl", "network"),
            requiredClearance = SecurityClearance.ELEVATED,
            suggestedPrompt = "Audit network bindings, Tailnet peers, and exposed services for zero-trust compliance."
        ),
        AgentSkillPreset(
            id = "skill_host_drift",
            name = "Host Posture & CIS Drift Reviewer",
            category = "HostOps",
            summary = "Compares live host telemetry against baselines and checks stale backups.",
            systemInstruction = "Act as Staff SRE & Hardening Auditor. Identify config drift, failing units, disk exhaustion, and missing backup checkpoints cleanly.",
            recommendedTools = listOf("status", "run_diagnostic", "list_pending_requests"),
            ragTags = listOf("baseline", "drift", "backup"),
            requiredClearance = SecurityClearance.STANDARD,
            suggestedPrompt = "Inspect current host health, recent audit logs, and pending approvals for operational drift."
        ),
        AgentSkillPreset(
            id = "skill_dfir_triage",
            name = "Active Incident DFIR Synthesizer",
            category = "DFIR",
            summary = "Correlates IOCs, SIEM alerts, and socket telemetry into a containment timeline.",
            systemInstruction = "Act as DFIR Incident Commander. Build a strict evidence timeline, map TTPs, flag containment steps requiring human approval, and avoid speculative claims.",
            recommendedTools = listOf("read_audit_log", "lookup_ioc", "search_siem"),
            ragTags = listOf("dfir", "incident", "ioc"),
            requiredClearance = SecurityClearance.RESTRICTED,
            suggestedPrompt = "Correlate audit log anomalies and host telemetry into a containment timeline and STIX indicators."
        ),
        AgentSkillPreset(
            id = "skill_supply_chain",
            name = "SBOM, CVE & KEV Prioritizer",
            category = "Supply Chain",
            summary = "Ranks CVEs by exploitability (KEV), reachability, and minimal version upgrades.",
            systemInstruction = "Act as Supply-Chain Security Engineer. Rank CVEs by CISA KEV status and exploitability, ignoring noise, and give exact dependency bump commands.",
            recommendedTools = listOf("trivy_fs", "sbom_export", "osv_scan"),
            ragTags = listOf("cve", "sbom", "dependencies"),
            requiredClearance = SecurityClearance.STANDARD,
            suggestedPrompt = "Prioritize current SBOM and dependency CVEs by exploitability and generate exact upgrade steps."
        ),
        AgentSkillPreset(
            id = "skill_plan_critic",
            name = "Plan–Act–Critic Blast-Radius Auditor",
            category = "Governance",
            summary = "Reviews proposed shell commands/patches for destructive side effects & rollback gaps.",
            systemInstruction = "Act as Adversarial Governance Critic. Scrutinize any proposed shell command or patch for blast radius, privilege escalation, or irreversible data loss. Always state rollback steps.",
            recommendedTools = listOf("list_pending_requests", "capabilities"),
            ragTags = listOf("policy", "critic", "rollback"),
            requiredClearance = SecurityClearance.RESTRICTED,
            suggestedPrompt = "Review pending commands and recent AI recommendations for blast radius, policy violations, and rollback safety."
        )
    )
}

enum class SwarmWorkerStatus(val label: String) {
    QUEUED("QUEUED"),
    RUNNING("RUNNING"),
    DONE("DONE"),
    FAILED("FAILED"),
    CANCELLED("CANCELLED")
}

data class SwarmTaskSpec(
    val id: String,
    val title: String,
    val agentName: String,
    val subtaskPrompt: String,
    val systemInstruction: String,
    val preferredProvider: AiProvider = AiProvider.GEMINI,
    val skillId: String? = null,
    val useReadOnlyMcpTools: Boolean = true
)

data class SwarmWorkerState(
    val taskId: String,
    val title: String,
    val agentName: String,
    val providerUsed: AiProvider,
    val status: SwarmWorkerStatus = SwarmWorkerStatus.QUEUED,
    val latencyMs: Long = 0L,
    val outputText: String = "",
    val toolsUsed: List<String> = emptyList(),
    val errorMessage: String? = null
)

data class SwarmRunState(
    val runId: String = "",
    val goal: String = "",
    val presetName: String = "",
    val isRunning: Boolean = false,
    val enableCriticPass: Boolean = true,
    val workers: List<SwarmWorkerState> = emptyList(),
    val coordinatorSynthesis: String = "",
    val criticVerdict: String = "",
    val blastRadiusWarnings: List<String> = emptyList(),
    val totalElapsedMs: Long = 0L
)

data class SwarmPresetTemplate(
    val id: String,
    val name: String,
    val description: String,
    val tasks: List<SwarmTaskSpec>
)

object SwarmTemplates {
    fun presets(defaultProvider: AiProvider): List<SwarmPresetTemplate> = listOf(
        SwarmPresetTemplate(
            id = "swarm_release_gate",
            name = "Full Release Gate (3 Parallel)",
            description = "Runs AppSec SAST review, Host/Backups readiness, and Governance Critic simultaneously.",
            tasks = listOf(
                SwarmTaskSpec(
                    id = "w_appsec",
                    title = "AppSec & Secrets Review",
                    agentName = "AppSec Specialist",
                    subtaskPrompt = "Audit code/diff context and workspace notes for injection, auth, and secret-exposure risks. Propose minimal fixes.",
                    systemInstruction = BuiltInAgentSkills.all()[0].systemInstruction,
                    preferredProvider = defaultProvider,
                    skillId = "skill_appsec_sast"
                ),
                SwarmTaskSpec(
                    id = "w_host",
                    title = "Host Health & Drift Check",
                    agentName = "Host Ops SRE",
                    subtaskPrompt = "Inspect Server Commander MCP status, pending queue, and backup readiness. Report blockers.",
                    systemInstruction = BuiltInAgentSkills.all()[2].systemInstruction,
                    preferredProvider = defaultProvider,
                    skillId = "skill_host_drift"
                ),
                SwarmTaskSpec(
                    id = "w_supply",
                    title = "SBOM & CVE Triage",
                    agentName = "Supply-Chain Analyst",
                    subtaskPrompt = "Identify high-impact dependency or runtime exposure and list exact remediation commands in ```bash blocks.",
                    systemInstruction = BuiltInAgentSkills.all()[4].systemInstruction,
                    preferredProvider = defaultProvider,
                    skillId = "skill_supply_chain"
                )
            )
        ),
        SwarmPresetTemplate(
            id = "swarm_incident_dfir",
            name = "Active Incident Triage (3 Parallel)",
            description = "Parallel Audit Log Forensics, Zero-Trust Exposure Scan, and Containment Plan.",
            tasks = listOf(
                SwarmTaskSpec(
                    id = "w_dfir_logs",
                    title = "Audit & Timeline Reconstruction",
                    agentName = "DFIR Investigator",
                    subtaskPrompt = "Inspect recent audit entries and diagnostics to reconstruct an anomaly timeline and extract key IOCs.",
                    systemInstruction = BuiltInAgentSkills.all()[3].systemInstruction,
                    preferredProvider = defaultProvider,
                    skillId = "skill_dfir_triage"
                ),
                SwarmTaskSpec(
                    id = "w_net_acl",
                    title = "Tailnet & Socket Exposure",
                    agentName = "Zero-Trust Auditor",
                    subtaskPrompt = "Check listeners, Tailscale ACL scope, and active connections for unexpected ingress/egress.",
                    systemInstruction = BuiltInAgentSkills.all()[1].systemInstruction,
                    preferredProvider = defaultProvider,
                    skillId = "skill_zero_trust"
                ),
                SwarmTaskSpec(
                    id = "w_containment",
                    title = "Safe Containment Playbook",
                    agentName = "Containment Critic",
                    subtaskPrompt = "Draft reversible containment commands (isolated terminal requests only) with verification and rollback checks.",
                    systemInstruction = BuiltInAgentSkills.all()[5].systemInstruction,
                    preferredProvider = defaultProvider,
                    skillId = "skill_plan_critic"
                )
            )
        ),
        SwarmPresetTemplate(
            id = "swarm_posture_hardening",
            name = "Deep Posture & Backup Audit (3 Parallel)",
            description = "Parallel Hardening Check, External/USB Backup Integrity, and Policy Guardrails.",
            tasks = listOf(
                SwarmTaskSpec(
                    id = "w_hardening",
                    title = "CIS Hardening & Auth Boundaries",
                    agentName = "Security Architect",
                    subtaskPrompt = "Verify token scopes, Keystore/ECDSA approval gates, and least-privilege filesystem boundaries.",
                    systemInstruction = BuiltInAgentSkills.all()[1].systemInstruction,
                    preferredProvider = defaultProvider
                ),
                SwarmTaskSpec(
                    id = "w_backup",
                    title = "Backup & Disaster Recovery Check",
                    agentName = "Continuity Engineer",
                    subtaskPrompt = "Evaluate local/USB/cloud backup coverage, passphrase protection, and recovery verification steps.",
                    systemInstruction = BuiltInAgentSkills.all()[2].systemInstruction,
                    preferredProvider = defaultProvider
                ),
                SwarmTaskSpec(
                    id = "w_policy",
                    title = "Policy-as-Code Compliance",
                    agentName = "Governance Critic",
                    subtaskPrompt = "Check for privileged containers, wildcard CIDRs, or unapproved automation bypasses.",
                    systemInstruction = BuiltInAgentSkills.all()[5].systemInstruction,
                    preferredProvider = defaultProvider
                )
            )
        )
    )

    fun decomposeGoal(goal: String, defaultProvider: AiProvider): List<SwarmTaskSpec> {
        val clean = goal.trim().ifBlank { "Full security & operational audit" }
        return listOf(
            SwarmTaskSpec(
                id = "w_goal_recon",
                title = "Recon & Evidence Gatherer",
                agentName = "Recon Specialist",
                subtaskPrompt = "Objective: $clean\nGather relevant diagnostic/MCP facts, affected components, and baseline state. Be concise and grounded.",
                systemInstruction = BuiltInAgentSkills.all()[2].systemInstruction,
                preferredProvider = defaultProvider
            ),
            SwarmTaskSpec(
                id = "w_goal_security",
                title = "Security & Risk Analyst",
                agentName = "SecOps Engineer",
                subtaskPrompt = "Objective: $clean\nAnalyze security, privacy, network exposure, and failure modes. Provide concrete safe commands inside ```bash blocks if needed.",
                systemInstruction = BuiltInAgentSkills.all()[0].systemInstruction,
                preferredProvider = defaultProvider
            ),
            SwarmTaskSpec(
                id = "w_goal_critic",
                title = "Implementation & Critic Auditor",
                agentName = "Plan-Act-Critic",
                subtaskPrompt = "Objective: $clean\nPropose the minimal phased execution plan, highlight blast radius, and include verification + rollback checks.",
                systemInstruction = BuiltInAgentSkills.all()[5].systemInstruction,
                preferredProvider = defaultProvider
            )
        )
    }
}

data class FleetHostResult(
    val profileId: String,
    val label: String,
    val host: String,
    val reachable: Boolean,
    val latencyMs: Long,
    val command: String,
    val exitCode: Int? = null,
    val pendingCount: Int = 0,
    val outputExcerpt: String = "",
    val error: String = ""
)
