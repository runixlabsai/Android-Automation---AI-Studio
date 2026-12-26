package com.example.model

enum class ScenarioDomain(val wireValue: String, val label: String) {
    SERVER_GOVERNANCE("server_gov", "Server & Governance"),
    TAILSCALE_NETWORK("tailscale", "Tailscale & Zero-Trust"),
    MCP_CONNECTORS("mcp", "MCP & Connectors"),
    DEV_CLI_IDE("dev_cli", "Codex, Zed & IDEs"),
    CLOUD_DEPLOY("cloud_deploy", "Vercel & Cloud Deploy"),
    STORAGE_BACKUP("backup", "USB & Backups"),
    VAULT_RAG_GRAPH("vault_rag", "Vault, RAG & Graph"),
    APPSEC_SUPPLY_CHAIN("appsec", "AppSec & Supply Chain"),
    SECOPS_HARDENING("secops", "Blue Team & Hardening"),
    HARDWARE_BT_NFC("bt_nfc", "BT, NFC & Hardware"),
    PREDICTIVE_AUTO("predictive", "Predictive Auto-Response")
}

enum class ScenarioPriority(val wireValue: String, val label: String) {
    CRITICAL("p0", "P0 Critical"),
    HIGH("p1", "P1 High"),
    ROUTINE("p2", "P2 Routine")
}

data class PlaybookScenarioEntry(
    val domain: ScenarioDomain,
    val priority: ScenarioPriority,
    val toolset: String,
    val playbook: WorkflowPlaybook
)

data class CommandScriptPreset(
    val id: String,
    val domain: ScenarioDomain,
    val priority: ScenarioPriority,
    val title: String,
    val toolset: String,
    val description: String,
    val command: String,
    val mode: String = "isolated",
    val precondition: String = ""
)

/**
 * Comprehensive library of 24 highest-priority operational, development, connectivity,
 * Bluetooth/NFC, backup, AppSec, Blue-Team, and Predictive Auto-Response scenario playbooks.
 */
object ScenarioPlaybooksCatalog {

    fun allScenarios(): List<PlaybookScenarioEntry> = listOf(
        // 1. Server Commander & Governance Terminal
        PlaybookScenarioEntry(
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Server Commander MCP + Audit Chain",
            playbook = WorkflowPlaybook(
                id = "sc_gov_preflight",
                name = "Host Pre-Flight & Audit Integrity Check",
                description = "Verify Server Commander runtime, inspect pending approvals, review JSONL audit tail, and summarize anomalies.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Server Health", "builtin_server_commander/status"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "List Pending Jobs", "builtin_server_commander/list_pending_requests"),
                    WorkflowStep("s3", WorkflowStepKind.MCP_TOOL, "Read Audit Trail", "builtin_server_commander/read_audit_log|{\"limit\":25}"),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Mask Sensitive Tokens"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Audit Risk Triage", "Inspect server status, pending terminal requests, and audit logs for suspicious activity or stuck jobs.")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.HIGH,
            toolset = "Diagnostics + Exact-Match Patcher",
            playbook = WorkflowPlaybook(
                id = "sc_gov_patch_staging",
                name = "Working-Tree Review & Patcher Staging",
                description = "Capture git diff, scrub PII, stage diff into Exact-Match Patcher preview, and analyze regressions with AI.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Git Status Check", "git-status"),
                    WorkflowStep("s2", WorkflowStepKind.DIAGNOSTIC, "Capture Git Diff", "git-diff"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Mask Secrets in Diff", "", WorkflowCondition.ON_NON_EMPTY),
                    WorkflowStep("s4", WorkflowStepKind.APPLY_PATCH_PREVIEW, "Stage Diff to Patcher", "{{prev_output}}", WorkflowCondition.ON_NON_EMPTY),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Code & Patch Review", "Review this diff for breaking edge cases, concurrency bugs, or missing error handling.")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Terminal Recovery + Snapshot",
            playbook = WorkflowPlaybook(
                id = "sc_gov_crash_recovery",
                name = "Build/Service Error Triage & Safe Queue",
                description = "Inspect recent commits and runtime versions, triage failures with AI, and run an encrypted snapshot if failures occur.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Recent Git Commits", "git-log"),
                    WorkflowStep("s2", WorkflowStepKind.DIAGNOSTIC, "Node Runtime Check", "node-version"),
                    WorkflowStep("s3", WorkflowStepKind.RUN_BACKUP, "Snapshot Vault on Failure", "", WorkflowCondition.ON_ERROR_OR_NON_ZERO),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Scrub PII"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Failure Diagnosis", "Correlate recent commits and runtime output to diagnose what changed and propose a safe fix command.")
                )
            )
        ),

        // 2. Tailscale & Zero-Trust Network
        PlaybookScenarioEntry(
            domain = ScenarioDomain.TAILSCALE_NETWORK,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Tailscale API + Zero-Trust ACLs",
            playbook = WorkflowPlaybook(
                id = "sc_ts_acl_audit",
                name = "Tailnet Device & ACL Zero-Trust Audit",
                description = "Fetch Tailscale tailnet nodes and ACL policy via API, scrub PII, evaluate least-privilege gaps, and graph findings.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "List Tailnet Nodes", "sec_tailscale_zt/list_tailnet_devices|{\"tailnet\":\"-\"}"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Fetch Tailnet ACL", "sec_tailscale_zt/get_tailnet_acl|{\"tailnet\":\"-\"}"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Mask Node Metadata"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Zero-Trust Review", "Audit tailnet devices for stale keys, unauthorized tags, and overly permissive ACL rules."),
                    WorkflowStep("s5", WorkflowStepKind.EXTRACT_GRAPH, "Map Tailnet Topology to Graph")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.TAILSCALE_NETWORK,
            priority = ScenarioPriority.HIGH,
            toolset = "Tailscale Mesh + Socket Probe",
            playbook = WorkflowPlaybook(
                id = "sc_ts_latency_triage",
                name = "DERP Relay & Tailscale Mesh Triage",
                description = "Verify Server Commander reachability and queue a non-destructive Tailscale status + netcheck diagnostic for approval.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Verify Host Reachability", "builtin_server_commander/capabilities"),
                    WorkflowStep("s2", WorkflowStepKind.QUEUE_APPROVAL, "Queue Tailscale Netcheck", "tailscale status && tailscale netcheck"),
                    WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "Mesh Connectivity Plan", "Summarize relay vs direct WireGuard troubleshooting steps based on host capabilities.")
                )
            )
        ),

        // 3. Extensible MCP & Connectors
        PlaybookScenarioEntry(
            domain = ScenarioDomain.MCP_CONNECTORS,
            priority = ScenarioPriority.HIGH,
            toolset = "MCP Framework + REST Bridges",
            playbook = WorkflowPlaybook(
                id = "sc_mcp_health_sweep",
                name = "MCP Server Capabilities & Queue Sweep",
                description = "Probe Server Commander MCP status and capabilities, inspect pending queue items, and extract state to Vault.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Check MCP Status", "builtin_server_commander/status"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Inspect MCP Capabilities", "builtin_server_commander/capabilities"),
                    WorkflowStep("s3", WorkflowStepKind.MCP_TOOL, "Inspect Pending Queue", "builtin_server_commander/list_pending_requests"),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Scrub Output"),
                    WorkflowStep("s5", WorkflowStepKind.EXTRACT_GRAPH, "Save Topology Snapshot")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.MCP_CONNECTORS,
            priority = ScenarioPriority.ROUTINE,
            toolset = "Workspace MCP File Tools",
            playbook = WorkflowPlaybook(
                id = "sc_mcp_workspace_inventory",
                name = "Remote Workspace File Inventory",
                description = "List workspace files over MCP JSON-RPC, inspect git branch status, and ask AI for architecture summary.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "List Workspace Root", "builtin_server_commander/list_files|{\"path\":\".\"}"),
                    WorkflowStep("s2", WorkflowStepKind.DIAGNOSTIC, "Active Git Branch", "git-branch"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Scrub Output"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Architecture Digest", "Summarize project structure and entrypoints from the workspace file list.")
                )
            )
        ),

        // 4. CLI Coding Agents & Remote IDEs (Codex, Claude Code, Gemini CLI, Zed, code-server)
        PlaybookScenarioEntry(
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Codex / Claude / Gemini CLI + Gitleaks",
            playbook = WorkflowPlaybook(
                id = "sc_dev_agent_preflight",
                name = "CLI Coding Agent Safe PR Loop",
                description = "Verify git diff, scan for secret leaks before invoking external agents, review with OmniChat AI, and queue Codex review.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Check Branch & Status", "git-status"),
                    WorkflowStep("s2", WorkflowStepKind.DIAGNOSTIC, "Inspect Working Diff", "git-diff"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Mask Secrets & PII"),
                    WorkflowStep("s4", WorkflowStepKind.MCP_TOOL, "Scan Diff for Secrets", "sec_gitleaks/scan_diff_secrets", WorkflowCondition.ON_NON_EMPTY),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Pre-Agent Diff Review", "Review diff before handing off to CLI coding agent; flag high-risk files."),
                    WorkflowStep("s6", WorkflowStepKind.QUEUE_APPROVAL, "Queue Codex Non-Destructive Review", "codex \"review current git diff for bugs and missing tests\"")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.HIGH,
            toolset = "Zed / code-server / noVNC Remote IDE",
            playbook = WorkflowPlaybook(
                id = "sc_dev_remote_ide_ready",
                name = "Remote IDE & SSH Tunnel Readiness",
                description = "Confirm git repo state and queue an approval-gated check for code-server, Zed SSH daemon, and listening ports.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Workspace Dir Check", "pwd"),
                    WorkflowStep("s2", WorkflowStepKind.QUEUE_APPROVAL, "Check Remote IDE Daemons", "pgrep -af 'code-server|websockify|sshd' || true"),
                    WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "IDE Recovery Checklist", "Provide concise recovery commands if code-server or SSH remote tunnel is down.")
                )
            )
        ),

        // 5. Vercel, Wrangler, Docker & Cloud Deploy
        PlaybookScenarioEntry(
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Vercel / Cloudflare / Fly.io",
            playbook = WorkflowPlaybook(
                id = "sc_cloud_predeploy_gate",
                name = "Production Deploy Pre-Flight Gate",
                description = "Check git cleanliness, verify npm/node, audit diff for secrets, review release risks, and queue Vercel preview.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Check Working Tree", "git-status"),
                    WorkflowStep("s2", WorkflowStepKind.DIAGNOSTIC, "Check Runtime Versions", "npm-version"),
                    WorkflowStep("s3", WorkflowStepKind.MCP_TOOL, "Gitleaks Secret Gate", "sec_gitleaks/scan_diff_secrets"),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Scrub Output"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Release Go/No-Go Check", "Verify if git status and diff indicate a clean release or uncommitted blockers."),
                    WorkflowStep("s6", WorkflowStepKind.QUEUE_APPROVAL, "Queue Vercel Preview Build", "vercel build && vercel deploy")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.HIGH,
            toolset = "Docker Compose + Container Logs",
            playbook = WorkflowPlaybook(
                id = "sc_cloud_docker_triage",
                name = "Container Crash & Health Triage",
                description = "Queue read-only Docker container status & recent logs inspection and prepare remediation guidance.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Check Host Status", "builtin_server_commander/status"),
                    WorkflowStep("s2", WorkflowStepKind.QUEUE_APPROVAL, "Inspect Container States", "docker ps -a --format 'table {{.Names}}\\t{{.Status}}\\t{{.Ports}}'"),
                    WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "Container Restart Checklist", "List standard causes of container CrashLoop/unhealthy state and non-destructive inspection commands.")
                )
            )
        ),

        // 6. USB Drives, Network Interfaces & Automated Backups
        PlaybookScenarioEntry(
            domain = ScenarioDomain.STORAGE_BACKUP,
            priority = ScenarioPriority.CRITICAL,
            toolset = "BackupAutomationStore + AES-256-GCM",
            playbook = WorkflowPlaybook(
                id = "sc_backup_verified_snapshot",
                name = "Verified Encrypted Backup & Audit Archive",
                description = "Check git workspace health, scrub PII, run all enabled cloud/USB backup targets, and log verification summary.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Workspace Sync Check", "git-status"),
                    WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Scrub Diagnostic Context"),
                    WorkflowStep("s3", WorkflowStepKind.RUN_BACKUP, "Execute Enabled Backups"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Backup Verification Note", "Summarize backup completion counts and recommend cold-storage USB rotation checks.")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.STORAGE_BACKUP,
            priority = ScenarioPriority.HIGH,
            toolset = "External USB Storage + Rsync Verification",
            playbook = WorkflowPlaybook(
                id = "sc_backup_usb_sync",
                name = "External USB Drive Mount & Capacity Audit",
                description = "Queue read-only block-device/filesystem check for approval and snapshot Vault backups before disconnecting external media.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.QUEUE_APPROVAL, "Check Mounted USB & Space", "df -h && lsblk -o NAME,SIZE,FSTYPE,MOUNTPOINT"),
                    WorkflowStep("s2", WorkflowStepKind.RUN_BACKUP, "Sync Enabled Targets Now"),
                    WorkflowStep("s3", WorkflowStepKind.EXTRACT_GRAPH, "Record Backup Snapshot Event")
                )
            )
        ),

        // 7. OmniChat Vault, Semantic RAG & Knowledge Graph
        PlaybookScenarioEntry(
            domain = ScenarioDomain.VAULT_RAG_GRAPH,
            priority = ScenarioPriority.HIGH,
            toolset = "Batch Extractor + Knowledge Graph",
            playbook = WorkflowPlaybook(
                id = "sc_vault_postmortem_graph",
                name = "Commit & Incident Postmortem to Graph",
                description = "Pull git commit history, scrub PII, extract entities/relations into the Knowledge Graph, and draft a Vault runbook.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Recent 8 Commits", "git-log"),
                    WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Mask Sensitive Identifiers"),
                    WorkflowStep("s3", WorkflowStepKind.EXTRACT_GRAPH, "Load to Graph Extractor"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Draft Postmortem Runbook", "Convert recent commits/events into a concise timeline, affected components, and follow-up actions.")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.VAULT_RAG_GRAPH,
            priority = ScenarioPriority.ROUTINE,
            toolset = "PII Masker + Vault Hygiene",
            playbook = WorkflowPlaybook(
                id = "sc_vault_pii_hygiene",
                name = "Outbound Context PII Redaction Audit",
                description = "Capture workspace diff, scrub emails/phones/keys/IPs, and verify zero secret exposure before cloud LLM dispatch.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Read Current Diff", "git-diff"),
                    WorkflowStep("s2", WorkflowStepKind.PII_SCRUB, "Run PII Redaction Pass"),
                    WorkflowStep("s3", WorkflowStepKind.AI_ANALYZE, "Confirm Redaction & Risk", "Confirm whether any residual credential patterns appear in this redacted snippet: {{prev_output}}")
                )
            )
        ),

        // 8. AppSec & Supply-Chain Security (Semgrep, Trivy, Syft, Gitleaks, OSV)
        PlaybookScenarioEntry(
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Semgrep + Gitleaks + AI CWE Triage",
            playbook = WorkflowPlaybook(
                id = "sc_appsec_sast_secrets_gate",
                name = "Full AppSec SAST & Secrets PR Gate",
                description = "Run Gitleaks diff scan & Semgrep SAST via MCP, mask PII, triage CWEs with AI, and extract risk graph.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Git Diff Baseline", "git-diff"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Gitleaks Diff Secret Scan", "sec_gitleaks/scan_diff_secrets"),
                    WorkflowStep("s3", WorkflowStepKind.MCP_TOOL, "Semgrep Repo SAST", "sec_semgrep/scan_repo|{\"path\":\".\",\"config\":\"auto\"}"),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Scrub Output"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "CWE & Exploitability Triage", "Rank findings by CWE severity and propose exact-match code fixes without inventing unverified files."),
                    WorkflowStep("s6", WorkflowStepKind.EXTRACT_GRAPH, "Map Vulnerable Modules")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.HIGH,
            toolset = "Trivy + Syft SBOM + OSV.dev",
            playbook = WorkflowPlaybook(
                id = "sc_appsec_sbom_cve",
                name = "SBOM Generation & Dependency CVE Sweep",
                description = "Generate CycloneDX SBOM via Trivy/Syft MCP, scan filesystem CVEs, check npm runtime, and prioritize upgrades.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Generate CycloneDX SBOM", "sec_trivy_syft/generate_sbom|{\"target\":\".\"}"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Trivy Filesystem Vuln Scan", "sec_trivy_syft/scan_filesystem|{\"path\":\".\"}"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Scrub PII"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Upgrade Prioritization", "Group HIGH/CRITICAL CVEs by dependency, note fixed versions, and output a safe upgrade plan.")
                )
            )
        ),

        // 9. Blue Team, Cloud Posture, SIEM & Host Hardening
        PlaybookScenarioEntry(
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.CRITICAL,
            toolset = "OSQuery + Wazuh + VirusTotal + Backup",
            playbook = WorkflowPlaybook(
                id = "sc_secops_incident_containment_prep",
                name = "Active Host Incident Triage & Evidence Snapshot",
                description = "Query listening sockets & Wazuh FIM alerts (read-only), mask PII, triage IOCs with AI, and capture forensic backup.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "OSQuery Listening Ports", "sec_osquery_wazuh/query_listening_ports"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Wazuh FIM Integrity Alerts", "sec_osquery_wazuh/check_file_integrity|{\"limit\":25}"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Mask Host PII"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Blue-Team IOC & Containment Plan", "Identify anomalous sockets, persistence mechanisms, and specify whether device key expiry or agent isolation warrants human approval."),
                    WorkflowStep("s5", WorkflowStepKind.RUN_BACKUP, "Snapshot Forensic Evidence")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.HIGH,
            toolset = "Checkov + Kubescape Kubernetes RBAC",
            playbook = WorkflowPlaybook(
                id = "sc_secops_cloud_k8s_posture",
                name = "Cloud IaC & Kubernetes RBAC Posture Audit",
                description = "Audit Kubernetes RBAC & Pod Security with Kubescape plus Checkov CIS compliance checks, then graph high-risk bindings.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Audit K8s RBAC", "sec_kubescape/audit_k8s_rbac"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Checkov CIS Posture", "sec_cloud_iac/check_cis_compliance"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Mask Account Identifiers"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Least-Privilege Remediation", "Highlight wildcard RBAC bindings or public ingress policies and propose minimal Terraform/YAML patches."),
                    WorkflowStep("s5", WorkflowStepKind.EXTRACT_GRAPH, "Map Cloud Risk Graph")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.HIGH,
            toolset = "Lynis + OpenSCAP + Patcher",
            playbook = WorkflowPlaybook(
                id = "sc_secops_cis_hardening",
                name = "TLS/DNS & Lynis CIS Hardening Diff",
                description = "Run read-only Lynis host audit, generate proposed sshd/sysctl hardening diff into Exact-Match Patcher, and review safety.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Run Lynis Quick Audit", "sec_lynis_scap/run_lynis_audit|{\"profile\":\"quick\"}"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "Generate SSH/Sysctl Diff", "sec_lynis_scap/generate_hardening_diff"),
                    WorkflowStep("s3", WorkflowStepKind.APPLY_PATCH_PREVIEW, "Stage Hardening Diff", "{{prev_output}}", WorkflowCondition.ON_NON_EMPTY),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Mask Host Details"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Lockout Safety Check", "Verify that staged SSH/CIS hardening changes do NOT sever Tailscale or key-based SSH admin access.")
                )
            )
        ),

        // 10. Bluetooth, BLE, NFC & USB Hardware Automation
        PlaybookScenarioEntry(
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.HIGH,
            toolset = "Bluetooth Classic / BLE + Host Diagnostics",
            playbook = WorkflowPlaybook(
                id = "sc_bt_device_audit",
                name = "Bluetooth & BLE Peripheral Security Audit",
                description = "Inspect Server Commander host capabilities, queue a BlueZ controller/paired-device audit for approval, mask MAC/PII, and summarize exposure.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Host Runtime Status", "builtin_server_commander/status"),
                    WorkflowStep("s2", WorkflowStepKind.QUEUE_APPROVAL, "Queue BlueZ Controller & Paired Audit", "bluetoothctl show && bluetoothctl paired-devices"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Mask MACs & Identifiers"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "BT Exposure & GATT Hardening", "Review BlueZ controller discoverability/pairable posture and identify rogue bonded peripherals.")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.HIGH,
            toolset = "NFC Reader + Signed Approval Gate",
            playbook = WorkflowPlaybook(
                id = "sc_nfc_tag_dispatch",
                name = "NFC Smart Tag Verification & Directive Dispatch",
                description = "Check host audit integrity after NFC tap, mask sensitive NDEF metadata, verify git workspace, and log tap context to the Knowledge Graph.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.MCP_TOOL, "Verify Audit Log Tail", "builtin_server_commander/read_audit_log|{\"limit\":10}"),
                    WorkflowStep("s2", WorkflowStepKind.DIAGNOSTIC, "Workspace Sync Check", "git-status"),
                    WorkflowStep("s3", WorkflowStepKind.PII_SCRUB, "Scrub Tag & Host Metadata"),
                    WorkflowStep("s4", WorkflowStepKind.EXTRACT_GRAPH, "Record NFC Dispatch Event"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Verify Tap Directive Safety", "Confirm no replay or privilege-escalation risk exists in the triggered NFC automation step.")
                )
            )
        ),
        PlaybookScenarioEntry(
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.CRITICAL,
            toolset = "USB Host + SHA-256 + Encrypted Backup",
            playbook = WorkflowPlaybook(
                id = "sc_usb_encrypted_sync",
                name = "Removable USB Drive Verification & Encrypted Sync",
                description = "Verify git workspace, trigger enabled AES-256-GCM / ZLIB backups, queue lsblk/sha256sum check, and confirm cold-storage readiness.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Check Repo Status", "git-status"),
                    WorkflowStep("s2", WorkflowStepKind.RUN_BACKUP, "Run Enabled Encrypted Backups"),
                    WorkflowStep("s3", WorkflowStepKind.QUEUE_APPROVAL, "Verify Block Devices & SHA-256", "lsblk -o NAME,SIZE,FSTYPE,MOUNTPOINT && sha256sum *.zlib *.backup 2>/dev/null || true"),
                    WorkflowStep("s4", WorkflowStepKind.AI_ANALYZE, "Cold-Storage Sync Summary", "Summarize backup target execution results and safe unmount verification steps.")
                )
            )
        ),

        // 11. Predictive & Auto-Detection Remediation
        PlaybookScenarioEntry(
            domain = ScenarioDomain.PREDICTIVE_AUTO,
            priority = ScenarioPriority.CRITICAL,
            toolset = "Governance Monitor + OSQuery + Lynis + Vault",
            playbook = WorkflowPlaybook(
                id = "pred_posture_drift_auto",
                name = "Predictive Posture Drift Auto-Remediation",
                description = "Triggered when host posture or baselines drift: capture git diff, query OSQuery sockets, run Lynis quick scan, scrub PII, and propose exact-match remediation.",
                steps = listOf(
                    WorkflowStep("s1", WorkflowStepKind.DIAGNOSTIC, "Capture Working Diff", "git-diff"),
                    WorkflowStep("s2", WorkflowStepKind.MCP_TOOL, "OSQuery Listening Ports", "sec_osquery_wazuh/query_listening_ports"),
                    WorkflowStep("s3", WorkflowStepKind.MCP_TOOL, "Lynis Quick Posture Check", "sec_lynis_scap/run_lynis_audit|{\"profile\":\"quick\"}"),
                    WorkflowStep("s4", WorkflowStepKind.PII_SCRUB, "Scrub Sensitive Output"),
                    WorkflowStep("s5", WorkflowStepKind.AI_ANALYZE, "Drift Root-Cause & Action Plan", "Compare active listening ports, recent diff, and Lynis findings to pinpoint drift cause and recommend minimal safe remediation.")
                )
            )
        )
    )
}
