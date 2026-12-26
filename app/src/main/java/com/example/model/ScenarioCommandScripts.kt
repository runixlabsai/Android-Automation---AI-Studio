package com.example.model

/**
 * Comprehensive library of 52 ready-to-queue, approval-gated command scripts covering every
 * major component and toolset in the Command Center: Server Commander, Tailscale, MCP,
 * CLI Coding Agents, Web/Remote IDEs, Cloud/Deploy, USB/Backups, Vault/RAG, AppSec,
 * Blue-Team SecOps, Bluetooth/BLE, NFC Readers, and Predictive Auto-Response.
 */
object ScenarioCommandScripts {

    fun allScripts(): List<CommandScriptPreset> = listOf(
        // 1. Server Commander & Host Governance
        CommandScriptPreset(
            id = "cmd_srv_health",
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.CRITICAL,
            title = "Host CPU, Memory & Uptime Snapshot",
            toolset = "Server Commander / Linux Host",
            description = "Non-destructive load average, memory pressure, and uptime check.",
            command = "uptime && free -h && df -h .",
            precondition = "Server Commander host connected"
        ),
        CommandScriptPreset(
            id = "cmd_srv_git_tree",
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.HIGH,
            title = "Git Repo Status, Branch & Last 8 Commits",
            toolset = "Git / Workspace",
            description = "Quickly inspect dirty files, upstream tracking, and recent commits.",
            command = "git status --short --branch && git log -n 8 --oneline"
        ),
        CommandScriptPreset(
            id = "cmd_srv_node_procs",
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.HIGH,
            title = "Node / Server Commander Process Audit",
            toolset = "Server Commander Runtime",
            description = "List active Node, Python, or MCP daemon processes and PIDs.",
            command = "ps -ef | grep -E 'node|python|mcp|uvicorn' | grep -v grep"
        ),
        CommandScriptPreset(
            id = "cmd_srv_largest_dirs",
            domain = ScenarioDomain.SERVER_GOVERNANCE,
            priority = ScenarioPriority.ROUTINE,
            title = "Workspace Disk Bloat Top-15 Folders",
            toolset = "Workspace Filesystem",
            description = "Identify oversized build caches, node_modules, or log directories.",
            command = "du -h --max-depth=2 . 2>/dev/null | sort -hr | head -n 15"
        ),

        // 2. Tailscale & Zero-Trust Network
        CommandScriptPreset(
            id = "cmd_ts_status_netcheck",
            domain = ScenarioDomain.TAILSCALE_NETWORK,
            priority = ScenarioPriority.CRITICAL,
            title = "Tailscale Peer Status & DERP Netcheck",
            toolset = "Tailscale Mesh",
            description = "Verify tailnet peer reachability, direct vs DERP relay state, and UDP health.",
            command = "tailscale status && tailscale netcheck",
            precondition = "tailscaled running on host"
        ),
        CommandScriptPreset(
            id = "cmd_ts_sockets",
            domain = ScenarioDomain.TAILSCALE_NETWORK,
            priority = ScenarioPriority.CRITICAL,
            title = "Listening TCP/UDP Sockets Audit",
            toolset = "Linux Network Stack",
            description = "Inspect bound IP/port pairs (0.0.0.0 vs 127.0.0.1 vs 100.x Tailscale CGNAT).",
            command = "ss -tulpn"
        ),
        CommandScriptPreset(
            id = "cmd_ts_ping_peer",
            domain = ScenarioDomain.TAILSCALE_NETWORK,
            priority = ScenarioPriority.HIGH,
            title = "Tailscale Peer Direct-Path Ping",
            toolset = "Tailscale Mesh",
            description = "Confirm low-latency WireGuard tunnel connectivity to another tailnet node.",
            command = "tailscale ping --c 4 <peer-hostname-or-100-ip>"
        ),
        CommandScriptPreset(
            id = "cmd_ts_dns_routes",
            domain = ScenarioDomain.TAILSCALE_NETWORK,
            priority = ScenarioPriority.ROUTINE,
            title = "MagicDNS & IP Route Table Check",
            toolset = "DNS / Routing",
            description = "Inspect active interfaces, default routes, and resolv.conf nameservers.",
            command = "ip -brief addr && ip route && cat /etc/resolv.conf"
        ),

        // 3. Extensible MCP & Connectors
        CommandScriptPreset(
            id = "cmd_mcp_rpc_init",
            domain = ScenarioDomain.MCP_CONNECTORS,
            priority = ScenarioPriority.CRITICAL,
            title = "MCP JSON-RPC Initialize & Tools/List Probe",
            toolset = "MCP Server (/mcp)",
            description = "Verify local/Tailscale MCP server handshake and advertised tool list cleanly.",
            command = "curl -sS -X POST http://127.0.0.1:3000/mcp -H 'Content-Type: application/json' -d '{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"method\":\"tools/list\",\"params\":{}}' | head -c 2000"
        ),
        CommandScriptPreset(
            id = "cmd_mcp_sse_probe",
            domain = ScenarioDomain.MCP_CONNECTORS,
            priority = ScenarioPriority.HIGH,
            title = "Streamable HTTP / SSE MCP Endpoint Check",
            toolset = "MCP Streamable HTTP",
            description = "Check headers and response framing on an MCP server supporting text/event-stream.",
            command = "curl -i -sS --max-time 5 -X POST http://127.0.0.1:3000/mcp -H 'Accept: application/json, text/event-stream' -H 'Content-Type: application/json' -d '{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-03-26\",\"capabilities\":{},\"clientInfo\":{\"name\":\"probe\",\"version\":\"1.0\"}}}'"
        ),
        CommandScriptPreset(
            id = "cmd_mcp_ports",
            domain = ScenarioDomain.MCP_CONNECTORS,
            priority = ScenarioPriority.ROUTINE,
            title = "Scan Common Local MCP & IDE Ports",
            toolset = "Service Discovery",
            description = "Inspect open developer & MCP ports (3000, 3001, 6080, 8080, 11434).",
            command = "ss -tlpn | grep -E ':(3000|3001|6080|8080|11434)\\b' || true"
        ),

        // 4. CLI Coding Agents, Web IDEs & Remote Desktop IDEs
        CommandScriptPreset(
            id = "cmd_cli_codex_review",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.CRITICAL,
            title = "OpenAI Codex CLI Diff Security & Bug Review",
            toolset = "Codex CLI",
            description = "Ask Codex CLI in interactive terminal mode to inspect staged changes without auto-committing.",
            command = "codex \"Review staged and unstaged git changes for bugs, security risks, and missing tests\"",
            mode = "interactive",
            precondition = "codex CLI + OPENAI_API_KEY configured on host"
        ),
        CommandScriptPreset(
            id = "cmd_cli_claude_triage",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.HIGH,
            title = "Claude Code Print-Mode Root-Cause Triage",
            toolset = "Claude Code CLI",
            description = "Run Claude Code headless print analysis over failing test output or build logs.",
            command = "claude -p \"Analyze recent git diff and summarize any regression risks or test failures\"",
            precondition = "claude CLI authenticated on host"
        ),
        CommandScriptPreset(
            id = "cmd_cli_gemini_arch",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.HIGH,
            title = "Gemini CLI Repo & MCP Context Check",
            toolset = "Gemini CLI",
            description = "Inspect workspace structure and generate an actionable plan with Gemini CLI.",
            command = "gemini -p \"Summarize key modules, entrypoints, and unresolved TODOs in this repository\"",
            precondition = "gemini CLI authenticated on host"
        ),
        CommandScriptPreset(
            id = "cmd_cli_aider_status",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.ROUTINE,
            title = "Aider Git-Aware Pair Fix Session",
            toolset = "Aider CLI",
            description = "Launch Aider with a focused fix prompt tied strictly to dirty git files.",
            command = "aider --no-auto-commits --message \"Inspect modified files and fix lint or type errors\"",
            mode = "interactive"
        ),
        CommandScriptPreset(
            id = "cmd_cli_opencode_run",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.ROUTINE,
            title = "OpenCode CLI Health & Summary",
            toolset = "OpenCode CLI",
            description = "Run OpenCode headless task summary against workspace root.",
            command = "opencode run \"List build scripts and verify project test commands\""
        ),
        CommandScriptPreset(
            id = "cmd_ide_zed_remote",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.HIGH,
            title = "Verify Zed / VS Code / code-server Headless",
            toolset = "Zed & code-server",
            description = "Confirm remote IDE server binaries, ports, and systemd units are healthy.",
            command = "which zed code code-server websockify 2>&1; pgrep -af 'code-server|websockify' || true"
        ),
        CommandScriptPreset(
            id = "cmd_ide_novnc_start",
            domain = ScenarioDomain.DEV_CLI_IDE,
            priority = ScenarioPriority.ROUTINE,
            title = "Start Localhost-Bound noVNC Bridge (Tailscale Safe)",
            toolset = "noVNC / Web Desktop",
            description = "Bind noVNC websocket proxy strictly to localhost/Tailscale for remote desktop access.",
            command = "websockify --daemon --web=/usr/share/novnc 127.0.0.1:6080 localhost:5901",
            precondition = "VNC server active on :5901"
        ),

        // 5. Cloud & Deploy Platforms (Vercel, Wrangler, Docker, Fly.io)
        CommandScriptPreset(
            id = "cmd_cloud_vercel_preview",
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.CRITICAL,
            title = "Vercel Build Verify & Preview Deploy",
            toolset = "Vercel CLI",
            description = "Compile locally with Vercel CLI and ship a non-production preview deployment.",
            command = "vercel build && vercel deploy",
            precondition = "Linked .vercel project + token"
        ),
        CommandScriptPreset(
            id = "cmd_cloud_vercel_logs",
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.HIGH,
            title = "Vercel Recent Deployments & Logs",
            toolset = "Vercel CLI",
            description = "List recent Vercel deployments and inspect runtime errors.",
            command = "vercel ls && vercel logs --limit 50"
        ),
        CommandScriptPreset(
            id = "cmd_cloud_wrangler_tail",
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.HIGH,
            title = "Cloudflare Wrangler Deployments & Whoami",
            toolset = "Cloudflare Wrangler",
            description = "Verify Cloudflare Worker auth identity and inspect recent Worker deployments.",
            command = "wrangler whoami && wrangler deployments list"
        ),
        CommandScriptPreset(
            id = "cmd_cloud_docker_ps",
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.CRITICAL,
            title = "Docker Compose Status & Recent Logs",
            toolset = "Docker Compose",
            description = "Show all container states, health checks, and tail last 40 log lines.",
            command = "docker compose ps -a && docker compose logs --tail=40"
        ),
        CommandScriptPreset(
            id = "cmd_cloud_fly_status",
            domain = ScenarioDomain.CLOUD_DEPLOY,
            priority = ScenarioPriority.ROUTINE,
            title = "Fly.io App Machines & Releases",
            toolset = "Fly.io CLI",
            description = "Check running Fly machines, region health, and recent deployment history.",
            command = "flyctl status && flyctl releases -n 10"
        ),

        // 6. USB Drives, Network Interfaces & Automated Backups
        CommandScriptPreset(
            id = "cmd_bak_usb_storage",
            domain = ScenarioDomain.STORAGE_BACKUP,
            priority = ScenarioPriority.CRITICAL,
            title = "External USB & Block Storage Inventory",
            toolset = "USB / External Drives",
            description = "Inspect attached USB block devices, filesystems, and mount points safely.",
            command = "lsblk -o NAME,TRAN,SIZE,FSTYPE,LABEL,MOUNTPOINT && lsusb 2>/dev/null || true"
        ),
        CommandScriptPreset(
            id = "cmd_bak_rsync_dry",
            domain = ScenarioDomain.STORAGE_BACKUP,
            priority = ScenarioPriority.HIGH,
            title = "Rsync Dry-Run Mirror Diff (Safe Preview)",
            toolset = "Backup Automation",
            description = "Preview exact files that would copy to external drive without writing a byte.",
            command = "rsync -avhn --delete --exclude='.git/objects' ./ /mnt/backup/workspace-mirror/",
            precondition = "External drive mounted at /mnt/backup"
        ),
        CommandScriptPreset(
            id = "cmd_bak_checksum_verify",
            domain = ScenarioDomain.STORAGE_BACKUP,
            priority = ScenarioPriority.HIGH,
            title = "Verify Backup Archive SHA-256 Checksums",
            toolset = "Backup Integrity",
            description = "Compute or verify SHA-256 digests on exported .zlib / .enc.backup archives.",
            command = "sha256sum *.zlib *.backup 2>/dev/null || ls -lh"
        ),
        CommandScriptPreset(
            id = "cmd_bak_adb_devices",
            domain = ScenarioDomain.STORAGE_BACKUP,
            priority = ScenarioPriority.ROUTINE,
            title = "USB / Wireless Connected Device Check",
            toolset = "USB Host / ADB",
            description = "Check attached USB development devices and transport interfaces.",
            command = "adb devices -l 2>/dev/null || lsusb"
        ),

        // 7. OmniChat Vault, Semantic RAG & Knowledge Graph
        CommandScriptPreset(
            id = "cmd_rag_secret_grep",
            domain = ScenarioDomain.VAULT_RAG_GRAPH,
            priority = ScenarioPriority.CRITICAL,
            title = "Workspace Pre-RAG Secret Pattern Check",
            toolset = "PII / Secret Hygiene",
            description = "Search working files (excluding .git) for accidental API keys before Vault import.",
            command = "grep -rnE '(AIza[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9]{20,}|ghp_[A-Za-z0-9]{20,}|BEGIN (RSA|EC|OPENSSH) PRIVATE KEY)' . --exclude-dir=.git --exclude-dir=node_modules || echo 'Clean: no patterns matched'"
        ),
        CommandScriptPreset(
            id = "cmd_rag_repo_outline",
            domain = ScenarioDomain.VAULT_RAG_GRAPH,
            priority = ScenarioPriority.ROUTINE,
            title = "Generate Clean Repo File Tree for Vault RAG",
            toolset = "Vault / Graph Extractor",
            description = "Produce a bounded file manifest ready to paste into Batch Extractor -> Knowledge Graph.",
            command = "find . -maxdepth 3 -not -path '*/.*' -not -path '*/node_modules*' -not -path '*/build*' | sort | head -n 120"
        ),

        // 8. AppSec & Supply-Chain Security (Semgrep, Trivy, Syft, Gitleaks, OSV)
        CommandScriptPreset(
            id = "cmd_sec_semgrep_scan",
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.CRITICAL,
            title = "Semgrep OWASP & Security Audit Scan",
            toolset = "Semgrep SAST",
            description = "Run Semgrep auto + p/security-audit rules and print high-signal summary.",
            command = "semgrep scan --config auto --config p/secrets --severity WARNING --severity ERROR ."
        ),
        CommandScriptPreset(
            id = "cmd_sec_gitleaks_diff",
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.CRITICAL,
            title = "Gitleaks Working Tree & Uncommitted Secret Audit",
            toolset = "Gitleaks Secrets",
            description = "Scan workspace files cleanly with redacted output before committing.",
            command = "gitleaks detect --source . --no-git --redact --no-banner"
        ),
        CommandScriptPreset(
            id = "cmd_sec_trivy_fs",
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.CRITICAL,
            title = "Trivy Vuln + Misconfig + Secret Scan",
            toolset = "Trivy Scanner",
            description = "Comprehensive read-only HIGH/CRITICAL filesystem security audit.",
            command = "trivy fs --scanners vuln,misconfig,secret --severity HIGH,CRITICAL ."
        ),
        CommandScriptPreset(
            id = "cmd_sec_osv_lockfiles",
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.HIGH,
            title = "OSV-Scanner Recursive Dependency CVE Check",
            toolset = "OSV-Scanner",
            description = "Cross-check package-lock, Gradle, Cargo, Go, and Python lockfiles against OSV.",
            command = "osv-scanner scan source -r ."
        ),
        CommandScriptPreset(
            id = "cmd_sec_syft_sbom",
            domain = ScenarioDomain.APPSEC_SUPPLY_CHAIN,
            priority = ScenarioPriority.ROUTINE,
            title = "Syft CycloneDX SBOM Generation",
            toolset = "Syft / Grype",
            description = "Produce sbom.cdx.json software bill of materials and optionally pipe to Grype.",
            command = "syft dir:. -o cyclonedx-json=sbom.cdx.json && grype sbom:sbom.cdx.json --only-fixed"
        ),

        // 9. Blue Team, Cloud Posture, SIEM & Host Hardening
        CommandScriptPreset(
            id = "cmd_bt_osquery_sockets_startup",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.CRITICAL,
            title = "OSQuery Listening Ports & Startup Persistence",
            toolset = "OSQuery HIDS",
            description = "Structured SQL telemetry for open ports, owning binaries, and startup/cron persistence.",
            command = "osqueryi --json \"SELECT lp.port, lp.address, p.name, p.path FROM listening_ports lp JOIN processes p ON lp.pid = p.pid ORDER BY lp.port LIMIT 40;\""
        ),
        CommandScriptPreset(
            id = "cmd_bt_wazuh_alerts",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.CRITICAL,
            title = "Tail High-Level Wazuh / Auth Security Alerts",
            toolset = "Wazuh / Host Logs",
            description = "Inspect recent high-severity HIDS alerts or SSH authentication failures read-only.",
            command = "tail -n 40 /var/ossec/logs/alerts/alerts.json 2>/dev/null || journalctl -u ssh -u sshd -n 40 --no-pager"
        ),
        CommandScriptPreset(
            id = "cmd_bt_checkov_iac",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.HIGH,
            title = "Checkov Terraform & Dockerfile Policy Audit",
            toolset = "Checkov / CSPM",
            description = "Check IaC templates and Dockerfiles for CIS and cloud IAM misconfigurations.",
            command = "checkov -d . --compact --quiet"
        ),
        CommandScriptPreset(
            id = "cmd_bt_kubescape_nsa",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.HIGH,
            title = "Kubescape NSA / MITRE K8s Audit",
            toolset = "Kubescape",
            description = "Audit Kubernetes cluster or manifests against NSA hardening guidelines.",
            command = "kubescape scan framework nsa ."
        ),
        CommandScriptPreset(
            id = "cmd_bt_tls_cert_check",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.HIGH,
            title = "testssl.sh & OpenSSL TLS Certificate Expiry Audit",
            toolset = "testssl.sh / TLS",
            description = "Inspect authorized TLS endpoint ciphers, HSTS, and cert expiration date cleanly.",
            command = "testssl.sh --severity HIGH --warnings off <target-host:443> 2>/dev/null || echo | openssl s_client -connect <target-host>:443 -servername <target-host> 2>/dev/null | openssl x509 -noout -subject -issuer -dates"
        ),
        CommandScriptPreset(
            id = "cmd_bt_dns_dmarc_caa",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.ROUTINE,
            title = "DNS SPF, DMARC & CAA Hygiene Lookup",
            toolset = "DNS Hygiene",
            description = "Check TXT/SPF, _dmarc, and CAA records on an authorized domain.",
            command = "dig +short TXT <domain> && dig +short TXT _dmarc.<domain> && dig +short CAA <domain>"
        ),
        CommandScriptPreset(
            id = "cmd_bt_lynis_quick",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.HIGH,
            title = "Lynis CIS System Hardening Quick Audit",
            toolset = "Lynis / OpenSCAP",
            description = "Run non-destructive Lynis hardening index scan and review warnings/suggestions.",
            command = "lynis audit system --quick --no-colors | tail -n 60"
        ),
        CommandScriptPreset(
            id = "cmd_bt_sigma_lint",
            domain = ScenarioDomain.SECOPS_HARDENING,
            priority = ScenarioPriority.ROUTINE,
            title = "Sigma Detection Rule Lint & Transpile",
            toolset = "Sigma / SIEM",
            description = "Validate Sigma YAML rules and transpile query targets without altering SIEM config.",
            command = "sigma check ./rules/ && sigma convert -t opensearch ./rules/"
        ),

        // 10. Bluetooth, BLE, NFC & Hardware Automation
        CommandScriptPreset(
            id = "cmd_hw_bt_controller_paired",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.HIGH,
            title = "BlueZ Controller & Paired Devices Audit",
            toolset = "Bluetooth / BlueZ",
            description = "Inspect Bluetooth adapter discoverability, pairable flags, and currently paired MAC devices.",
            command = "bluetoothctl show && bluetoothctl paired-devices",
            precondition = "Linux host with BlueZ daemon running"
        ),
        CommandScriptPreset(
            id = "cmd_hw_btmgmt_info",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.HIGH,
            title = "Bluetooth Kernel Capabilities & LE Settings",
            toolset = "btmgmt / Kernel HCI",
            description = "Read HCI controller features (LE, Secure Connections, Privacy) and current radio settings.",
            command = "btmgmt info && rfkill list bluetooth"
        ),
        CommandScriptPreset(
            id = "cmd_hw_ble_scan_short",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.ROUTINE,
            title = "Bounded 6s Bluetooth Low Energy Scan",
            toolset = "Bluetooth LE",
            description = "Run a time-boxed 6-second BLE advertisement sweep cleanly without hanging the shell.",
            command = "timeout 6 bluetoothctl --timeout 5 scan on || true"
        ),
        CommandScriptPreset(
            id = "cmd_hw_bt_journal_errors",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.ROUTINE,
            title = "Bluetooth Service Recent Journal Tail",
            toolset = "systemd / BlueZ",
            description = "Check recent Bluetooth daemon pairing, ACL drop, or GATT errors.",
            command = "journalctl -u bluetooth -n 40 --no-pager"
        ),
        CommandScriptPreset(
            id = "cmd_hw_nfc_list_tags",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.HIGH,
            title = "NFC Reader & Smart Card Presence Probe",
            toolset = "libnfc / PC/SC",
            description = "Probe attached USB NFC / CCID readers and enumerate any card/tag UID present.",
            command = "nfc-list 2>/dev/null || pcsc_scan -r 2>/dev/null || lsusb | grep -iE 'nfc|acr|yubikey|smart'"
        ),
        CommandScriptPreset(
            id = "cmd_hw_usb_topology",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.HIGH,
            title = "USB Device Tree & Block Filesystems",
            toolset = "USB Host / lsusb",
            description = "Print hierarchical USB bus topology and mounted filesystem UUIDs/labels read-only.",
            command = "lsusb -tv 2>/dev/null || lsusb && lsblk -f"
        ),
        CommandScriptPreset(
            id = "cmd_hw_bt_hcidump_info",
            domain = ScenarioDomain.HARDWARE_BT_NFC,
            priority = ScenarioPriority.ROUTINE,
            title = "HCI Interface Link & Version Summary",
            toolset = "hciconfig / BlueZ",
            description = "Inspect HCI hardware address, RX/TX packet counters, and LMP/HCI spec version.",
            command = "hciconfig -a 2>/dev/null || bt-adapter -i 2>/dev/null || bluetoothctl list"
        ),

        // 11. Predictive Auto-Response & Drift Triage
        CommandScriptPreset(
            id = "cmd_pred_service_diff",
            domain = ScenarioDomain.PREDICTIVE_AUTO,
            priority = ScenarioPriority.CRITICAL,
            title = "Systemd Failed Units & Listening Socket Check",
            toolset = "Predictive Drift Triage",
            description = "List failed services alongside active TCP/UDP listeners after posture drift alert.",
            command = "systemctl --failed --no-pager 2>/dev/null || true && ss -tulpen | head -n 30"
        ),
        CommandScriptPreset(
            id = "cmd_pred_tailscale_status_json",
            domain = ScenarioDomain.PREDICTIVE_AUTO,
            priority = ScenarioPriority.CRITICAL,
            title = "Tailscale Mesh Peer & DERP Status Probe",
            toolset = "Predictive Zero-Trust",
            description = "Verify Tailscale backend state, peer relay paths, and key expiry flags cleanly.",
            command = "tailscale status --peers=true && tailscale netcheck"
        ),
        CommandScriptPreset(
            id = "cmd_pred_backup_sha_verify",
            domain = ScenarioDomain.PREDICTIVE_AUTO,
            priority = ScenarioPriority.HIGH,
            title = "Workspace Git State & Backup Hash Audit",
            toolset = "Predictive Recovery",
            description = "Verify clean working tree and compute SHA-256 checksums across recent archives.",
            command = "git status -sb && sha256sum *.zlib *.backup 2>/dev/null || ls -lt | head -n 15"
        )
    )
}
