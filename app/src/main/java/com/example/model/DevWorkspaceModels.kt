package com.example.model

enum class DevSystemCategory(val wireValue: String, val label: String) {
    CLI_AGENT("cli_agent", "CLI Agents"),
    WEB_IDE("web_ide", "Web IDEs"),
    REMOTE_DESKTOP_IDE("remote_ide", "Remote / Desktop"),
    DEPLOY_CLOUD("deploy_cloud", "Cloud & Deploy"),
    SEC_AUDIT("sec_audit", "SecOps CLI");

    companion object {
        fun fromWire(value: String?): DevSystemCategory =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: CLI_AGENT
    }
}

data class DevSystemPreset(
    val id: String,
    val name: String,
    val vendor: String,
    val category: DevSystemCategory,
    val description: String,
    val launchUrl: String = "",
    val commandTemplate: String = "",
    val uriScheme: String = "",
    val healthCheckCmd: String = "",
    val tags: List<String> = emptyList(),
    val builtIn: Boolean = false
)

object DevSystemBuiltIns {
    fun defaults(): List<DevSystemPreset> = listOf(
        // CLI Coding Agents
        DevSystemPreset(
            id = "cli_codex",
            name = "OpenAI Codex CLI",
            vendor = "OpenAI",
            category = DevSystemCategory.CLI_AGENT,
            description = "Terminal coding agent for repo edits, reviews, and test loops. Routes safely through Governance Terminal approval.",
            launchUrl = "https://github.com/openai/codex",
            commandTemplate = "codex \"{prompt}\"",
            healthCheckCmd = "codex --version",
            tags = listOf("cli", "agent", "codex"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "cli_claude",
            name = "Claude Code CLI",
            vendor = "Anthropic",
            category = DevSystemCategory.CLI_AGENT,
            description = "Agentic CLI coder inside Termux/SSH for refactors, debugging, and PR workflows.",
            launchUrl = "https://docs.anthropic.com/en/docs/claude-code",
            commandTemplate = "claude -p \"{prompt}\"",
            healthCheckCmd = "claude --version",
            tags = listOf("cli", "agent", "claude"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "cli_gemini",
            name = "Gemini CLI",
            vendor = "Google",
            category = DevSystemCategory.CLI_AGENT,
            description = "Open-source terminal coding agent with MCP server tool support.",
            launchUrl = "https://github.com/google-gemini/gemini-cli",
            commandTemplate = "gemini -p \"{prompt}\"",
            healthCheckCmd = "gemini --version",
            tags = listOf("cli", "agent", "mcp"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "cli_aider",
            name = "Aider",
            vendor = "Open Source",
            category = DevSystemCategory.CLI_AGENT,
            description = "Git-aware AI pair programmer supporting OpenAI, Claude, DeepSeek, and Grok.",
            launchUrl = "https://aider.chat",
            commandTemplate = "aider --message \"{prompt}\"",
            healthCheckCmd = "aider --version",
            tags = listOf("cli", "git"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "cli_opencode",
            name = "OpenCode CLI",
            vendor = "Open Source",
            category = DevSystemCategory.CLI_AGENT,
            description = "Multi-provider TUI coding agent with local and remote MCP support.",
            launchUrl = "https://opencode.ai",
            commandTemplate = "opencode run \"{prompt}\"",
            healthCheckCmd = "opencode --version",
            tags = listOf("cli", "mcp"),
            builtIn = true
        ),
        // Web-Based IDEs
        DevSystemPreset(
            id = "web_v0",
            name = "Vercel v0",
            vendor = "Vercel",
            category = DevSystemCategory.WEB_IDE,
            description = "Generative web UI builder and preview environment.",
            launchUrl = "https://v0.dev",
            tags = listOf("web", "ui", "vercel"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "web_vscode",
            name = "VS Code for Web / code-server",
            vendor = "Microsoft / Self-Hosted",
            category = DevSystemCategory.WEB_IDE,
            description = "Zero-install browser editor. Edit URL to point to your own Tailscale code-server host.",
            launchUrl = "https://vscode.dev",
            commandTemplate = "code-server --bind-addr 127.0.0.1:8080",
            healthCheckCmd = "code-server --version",
            tags = listOf("web", "ide", "tailscale"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "web_codespaces",
            name = "GitHub Codespaces",
            vendor = "GitHub",
            category = DevSystemCategory.WEB_IDE,
            description = "Cloud dev containers straight from your GitHub repositories.",
            launchUrl = "https://github.com/codespaces",
            commandTemplate = "gh codespace list",
            healthCheckCmd = "gh --version",
            tags = listOf("web", "cloud", "git"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "web_stackblitz",
            name = "StackBlitz",
            vendor = "StackBlitz",
            category = DevSystemCategory.WEB_IDE,
            description = "Instant WebContainer browser IDE for Node.js, React, and Next.js.",
            launchUrl = "https://stackblitz.com",
            tags = listOf("web", "sandbox"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "web_replit",
            name = "Replit Workspace",
            vendor = "Replit",
            category = DevSystemCategory.WEB_IDE,
            description = "Collaborative browser IDE and deployment runtime.",
            launchUrl = "https://replit.com",
            tags = listOf("web", "ide"),
            builtIn = true
        ),
        // Remote & Desktop IDEs
        DevSystemPreset(
            id = "remote_zed",
            name = "Zed Remote IDE",
            vendor = "Zed Industries",
            category = DevSystemCategory.REMOTE_DESKTOP_IDE,
            description = "Multiplayer high-performance editor with SSH remote development and MCP support.",
            launchUrl = "https://zed.dev",
            commandTemplate = "zed ssh://{prompt}",
            uriScheme = "zed://",
            healthCheckCmd = "zed --version",
            tags = listOf("desktop", "remote", "ssh"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "remote_vscode_ssh",
            name = "VS Code Remote SSH",
            vendor = "Microsoft",
            category = DevSystemCategory.REMOTE_DESKTOP_IDE,
            description = "Open remote workspaces over Tailscale SSH using desktop/tunnel URI.",
            launchUrl = "https://code.visualstudio.com/docs/remote/ssh",
            commandTemplate = "code --remote ssh-remote+{prompt} .",
            uriScheme = "vscode://",
            healthCheckCmd = "code --version",
            tags = listOf("desktop", "ssh"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "remote_jetbrains",
            name = "JetBrains Gateway",
            vendor = "JetBrains",
            category = DevSystemCategory.REMOTE_DESKTOP_IDE,
            description = "Thin client launcher for IntelliJ, WebStorm, and Android Studio remote backends.",
            launchUrl = "https://www.jetbrains.com/remote-development/gateway/",
            uriScheme = "jetbrains-gateway://",
            tags = listOf("desktop", "remote"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "remote_novnc",
            name = "noVNC / Web Desktop",
            vendor = "Self-Hosted Tailscale",
            category = DevSystemCategory.REMOTE_DESKTOP_IDE,
            description = "Browser-based remote Linux desktop over your Tailscale mesh. Set your custom host URL.",
            launchUrl = "http://127.0.0.1:6080/vnc.html",
            commandTemplate = "websockify --web=/usr/share/novnc 6080 localhost:5901",
            tags = listOf("remote-desktop", "vnc", "tailscale"),
            builtIn = true
        ),
        // Cloud & Deploy Platforms
        DevSystemPreset(
            id = "deploy_vercel",
            name = "Vercel CLI & Dashboard",
            vendor = "Vercel",
            category = DevSystemCategory.DEPLOY_CLOUD,
            description = "Deploy previews, inspect build logs, and manage env vars from CLI or dashboard.",
            launchUrl = "https://vercel.com/dashboard",
            commandTemplate = "vercel {prompt}",
            healthCheckCmd = "vercel --version",
            tags = listOf("deploy", "vercel", "cli"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "deploy_cloudflare",
            name = "Cloudflare Wrangler",
            vendor = "Cloudflare",
            category = DevSystemCategory.DEPLOY_CLOUD,
            description = "Workers & Pages CLI deployment and log tailing.",
            launchUrl = "https://dash.cloudflare.com",
            commandTemplate = "wrangler {prompt}",
            healthCheckCmd = "wrangler --version",
            tags = listOf("deploy", "edge"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "deploy_docker",
            name = "Docker Compose",
            vendor = "Docker",
            category = DevSystemCategory.DEPLOY_CLOUD,
            description = "Inspect or orchestrate containerized dev services via the approval gate.",
            launchUrl = "https://docs.docker.com/compose/",
            commandTemplate = "docker compose {prompt}",
            healthCheckCmd = "docker --version",
            tags = listOf("containers", "cli"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "deploy_fly",
            name = "Fly.io CLI",
            vendor = "Fly.io",
            category = DevSystemCategory.DEPLOY_CLOUD,
            description = "Check status, logs, or deploy apps via flyctl.",
            launchUrl = "https://fly.io/dashboard",
            commandTemplate = "flyctl {prompt}",
            healthCheckCmd = "flyctl version",
            tags = listOf("deploy", "cloud"),
            builtIn = true
        ),
        // Defensive SecOps & AppSec Audit CLIs (Approval-Gated)
        DevSystemPreset(
            id = "sec_cli_semgrep",
            name = "Semgrep SAST CLI",
            vendor = "Semgrep",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Static security code scanner producing SARIF/JSON findings across 30+ languages.",
            launchUrl = "https://semgrep.dev/docs/",
            commandTemplate = "semgrep scan --config auto --json {prompt}",
            healthCheckCmd = "semgrep --version",
            tags = listOf("secops", "sast", "appsec"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_trivy",
            name = "Trivy Security Scanner",
            vendor = "Aqua Security",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Scan filesystems, containers, and IaC configs for CVEs, secrets, and misconfigurations.",
            launchUrl = "https://trivy.dev/latest/docs/",
            commandTemplate = "trivy fs --scanners vuln,misconfig,secret {prompt}",
            healthCheckCmd = "trivy --version",
            tags = listOf("secops", "sbom", "cve"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_gitleaks",
            name = "Gitleaks Secret Scanner",
            vendor = "Gitleaks",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Detect hardcoded API keys, tokens, and private keys before committing.",
            launchUrl = "https://github.com/gitleaks/gitleaks",
            commandTemplate = "gitleaks detect --source {prompt} --no-banner",
            healthCheckCmd = "gitleaks version",
            tags = listOf("secops", "secrets", "git"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_osv",
            name = "OSV-Scanner CLI",
            vendor = "Google Open Source Security",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Match dependency lockfiles against the OSV vulnerability database.",
            launchUrl = "https://google.github.io/osv-scanner/",
            commandTemplate = "osv-scanner scan source -r {prompt}",
            healthCheckCmd = "osv-scanner --version",
            tags = listOf("secops", "cve", "supply-chain"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_checkov",
            name = "Checkov IaC Auditor",
            vendor = "Bridgecrew",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Static IaC policy audit for Terraform, Dockerfiles, and Kubernetes YAML.",
            launchUrl = "https://www.checkov.io/",
            commandTemplate = "checkov -d {prompt} --compact",
            healthCheckCmd = "checkov --version",
            tags = listOf("secops", "iac", "cspm"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_kubescape",
            name = "Kubescape K8s CLI",
            vendor = "ARMO / CNCF",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Audit Kubernetes clusters and manifests against NSA/MITRE/CIS hardening baselines.",
            launchUrl = "https://kubescape.io/docs/",
            commandTemplate = "kubescape scan framework nsa {prompt}",
            healthCheckCmd = "kubescape version",
            tags = listOf("secops", "kubernetes", "rbac"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_testssl",
            name = "testssl.sh TLS Auditor",
            vendor = "Open Source",
            category = DevSystemCategory.SEC_AUDIT,
            description = "Audit authorized TLS endpoints for protocol versions, weak ciphers, and certificate chain expiry.",
            launchUrl = "https://testssl.sh/",
            commandTemplate = "testssl.sh --severity HIGH {prompt}",
            healthCheckCmd = "testssl.sh --version",
            tags = listOf("secops", "tls", "cert"),
            builtIn = true
        ),
        DevSystemPreset(
            id = "sec_cli_lynis",
            name = "Lynis Host Hardening",
            vendor = "CISOfy",
            category = DevSystemCategory.SEC_AUDIT,
            description = "System hardening audit yielding actionable CIS configuration suggestions.",
            launchUrl = "https://cisofy.com/lynis/",
            commandTemplate = "lynis audit system --quick",
            healthCheckCmd = "lynis show version",
            tags = listOf("secops", "cis", "hardening"),
            builtIn = true
        )
    )
}
