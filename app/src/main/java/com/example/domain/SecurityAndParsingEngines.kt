package com.example.domain

import android.net.Uri
import com.example.model.ServerConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PolicyStatus {
    PASS,
    WARN,
    RISK
}

data class PolicyFinding(
    val ruleId: String,
    val severity: PolicyStatus,
    val title: String,
    val detail: String,
    val remediation: String
)

data class PolicyEvalResult(
    val status: PolicyStatus,
    val findings: List<PolicyFinding>,
    val summary: String
)

/**
 * Deterministic Policy-as-Code (OPA-style) pre-approval guardrail engine inspecting terminal
 * commands, shell scripts, Kubernetes/Terraform manifests, and Dockerfiles prior to queueing
 * or approval.
 */
object PolicyGuardrailEngine {

    private data class RuleSpec(
        val id: String,
        val severity: PolicyStatus,
        val title: String,
        val pattern: Regex,
        val detail: String,
        val remediation: String
    )

    private val RULES = listOf(
        RuleSpec(
            id = "POL-FS-001",
            severity = PolicyStatus.RISK,
            title = "Destructive Root/Disk Wipe",
            pattern = Regex("""(?i)(\brm\s+-[a-zA-Z]*r[a-zA-Z]*f?\s+(/|\*|\.\.)\b|\bmkfs(\.[a-z0-9]+)?\b|\bdd\b[^\n]*of=/dev/)"""),
            detail = "Command targets root/wildcard paths or raw block devices.",
            remediation = "Scope to an explicit project subdirectory and confirm paths via diagnostic `ls` first."
        ),
        RuleSpec(
            id = "POL-RCE-002",
            severity = PolicyStatus.RISK,
            title = "Remote Pipe to Shell",
            pattern = Regex("""(?i)\b(curl|wget)\b[^\n|]*\|\s*(sudo\s+)?(sh|bash|zsh|ash)\b"""),
            detail = "Streams remote unverified script output directly into a shell interpreter.",
            remediation = "Download to a temp file, verify SHA-256 checksum, inspect lines, then execute."
        ),
        RuleSpec(
            id = "POL-CRED-003",
            severity = PolicyStatus.RISK,
            title = "Inline Secret / Private Key Material",
            pattern = Regex("""(?i)(-----BEGIN\s+[A-Z ]*PRIVATE KEY-----|AWS_SECRET_ACCESS_KEY=|gh[pousr]_[A-Za-z0-9]{16,}|sk-[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9-]+)"""),
            detail = "Contains raw credentials or private keys in command text/logs.",
            remediation = "Pass credentials via Android Keystore / server environment variables instead."
        ),
        RuleSpec(
            id = "POL-K8S-004",
            severity = PolicyStatus.RISK,
            title = "Privileged Container / Host Escalation",
            pattern = Regex("""(?i)(privileged\s*:\s*true|hostNetwork\s*:\s*true|allowPrivilegeEscalation\s*:\s*true|--privileged\b)"""),
            detail = "Grants container host-level kernel/network privileges.",
            remediation = "Drop capabilities (`ALL`) and restrict securityContext to non-root UID."
        ),
        RuleSpec(
            id = "POL-NET-005",
            severity = PolicyStatus.WARN,
            title = "Public Wildcard Bind / Firewall Rule",
            pattern = Regex("""(0\.0\.0\.0/0|::/0|\bufw\s+allow\s+(from\s+any|[0-9]+)\b)"""),
            detail = "Exposes port or CIDR rule to the public internet instead of Tailscale CGNAT (`100.64.0.0/10`).",
            remediation = "Restrict source CIDR to `100.64.0.0/10` or loopback."
        ),
        RuleSpec(
            id = "POL-PERM-006",
            severity = PolicyStatus.WARN,
            title = "World-Writable Permission (`chmod 777`)",
            pattern = Regex("""(?i)\bchmod\s+(-R\s+)?0?777\b"""),
            detail = "Grants read/write/execute permission to every local user.",
            remediation = "Use least-privilege mode such as `750` or `600`."
        ),
        RuleSpec(
            id = "POL-GIT-007",
            severity = PolicyStatus.WARN,
            title = "Force Push or Hook Bypass",
            pattern = Regex("""(?i)\bgit\s+[^\n]*(--no-verify|--force\b(?!-with-lease)|-f\b)"""),
            detail = "Bypasses pre-commit/CI checks or rewrites remote commit history.",
            remediation = "Prefer `--force-with-lease` and keep verification hooks active."
        ),
        RuleSpec(
            id = "POL-IAC-008",
            severity = PolicyStatus.WARN,
            title = "Unattended Destructive Apply / Flush",
            pattern = Regex("""(?i)(\bterraform\s+(apply|destroy)\s+[^\n]*-auto-approve\b|\bFLUSHALL\b|\bDROP\s+(TABLE|DATABASE)\b)"""),
            detail = "Applies destructive infrastructure or database changes without interactive plan review.",
            remediation = "Run `terraform plan` or create a backup snapshot first."
        )
    )

    fun evaluate(input: String): PolicyEvalResult {
        val text = input.trim()
        if (text.isEmpty()) {
            return PolicyEvalResult(PolicyStatus.PASS, emptyList(), "No command entered.")
        }
        val hits = RULES.mapNotNull { rule ->
            if (rule.pattern.containsMatchIn(text)) {
                PolicyFinding(
                    ruleId = rule.id,
                    severity = rule.severity,
                    title = rule.title,
                    detail = rule.detail,
                    remediation = rule.remediation
                )
            } else null
        }
        val status = when {
            hits.any { it.severity == PolicyStatus.RISK } -> PolicyStatus.RISK
            hits.any { it.severity == PolicyStatus.WARN } -> PolicyStatus.WARN
            else -> PolicyStatus.PASS
        }
        val summary = when (status) {
            PolicyStatus.PASS -> "POLICY PASS · 0 guardrail violations"
            PolicyStatus.WARN -> "POLICY WARN · ${hits.size} advisory check(s)"
            PolicyStatus.RISK -> "POLICY RISK · ${hits.count { it.severity == PolicyStatus.RISK }} high-risk rule(s) flagged"
        }
        return PolicyEvalResult(status, hits, summary)
    }
}

enum class FindingSeverity(val rank: Int, val label: String) {
    CRITICAL(4, "CRITICAL"),
    HIGH(3, "HIGH"),
    MEDIUM(2, "MEDIUM"),
    LOW(1, "LOW"),
    INFO(0, "INFO");

    companion object {
        fun fromRaw(raw: String?): FindingSeverity = when (raw?.trim()?.uppercase()) {
            "CRITICAL", "CRIT" -> CRITICAL
            "HIGH", "ERROR" -> HIGH
            "MEDIUM", "MODERATE", "WARNING", "WARN" -> MEDIUM
            "LOW", "NOTE" -> LOW
            else -> INFO
        }
    }
}

data class SecurityFinding(
    val id: String,
    val sourceTool: String,
    val severity: FindingSeverity,
    val ruleOrCve: String,
    val filePath: String,
    val startLine: Int?,
    val message: String,
    val snippet: String = "",
    val remediation: String = "",
    val kevFlag: Boolean = false
)

/**
 * Structured parser for Semgrep (JSON & SARIF 2.1), Trivy/OSV CVE reports, CycloneDX SBOMs,
 * and Gitleaks outputs so findings can be triaged, sorted by severity/KEV, and staged directly
 * into the Exact-Match Patcher or Knowledge Graph.
 */
object SecurityFindingsParser {

    fun looksLikeSecurityOutput(raw: String): Boolean {
        val t = raw.trim()
        if (t.length < 16 || (!t.startsWith("{") && !t.startsWith("["))) return false
        return t.contains("sarif", ignoreCase = true) ||
            t.contains("CycloneDX", ignoreCase = true) ||
            t.contains("VulnerabilityID") ||
            t.contains("RuleID") ||
            (t.contains("\"results\"") && (t.contains("check_id") || t.contains("runs") || t.contains("ruleId")))
    }

    fun parseFindings(raw: String): List<SecurityFinding> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val findings = mutableListOf<SecurityFinding>()

        runCatching {
            if (trimmed.startsWith("[")) {
                parseArrayPayload(JSONArray(trimmed), findings)
            } else if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                when {
                    root.has("runs") -> parseSarif(root, findings)
                    root.optString("bomFormat").equals("CycloneDX", ignoreCase = true) -> parseCycloneDx(root, findings)
                    root.has("Results") -> parseTrivy(root, findings)
                    root.has("results") -> parseSemgrepOrOsv(root, findings)
                    root.has("vulnerabilities") -> parseCycloneDx(root, findings)
                }
            }
        }
        return findings.sortedWith(compareByDescending<SecurityFinding> { it.kevFlag }.thenByDescending { it.severity.rank })
    }

    private fun parseSarif(root: JSONObject, out: MutableList<SecurityFinding>) {
        val runs = root.optJSONArray("runs") ?: return
        for (r in 0 until runs.length()) {
            val run = runs.optJSONObject(r) ?: continue
            val toolName = run.optJSONObject("tool")?.optJSONObject("driver")?.optString("name")?.ifBlank { "SARIF" } ?: "SARIF"
            val results = run.optJSONArray("results") ?: continue
            for (i in 0 until results.length()) {
                val res = results.optJSONObject(i) ?: continue
                val ruleId = res.optString("ruleId").ifBlank { "sarif-rule-${i + 1}" }
                val level = res.optString("level", "warning")
                val msg = res.optJSONObject("message")?.optString("text").orEmpty().ifBlank { res.optString("message") }
                val loc = res.optJSONArray("locations")?.optJSONObject(0)?.optJSONObject("physicalLocation")
                val file = loc?.optJSONObject("artifactLocation")?.optString("uri").orEmpty()
                val region = loc?.optJSONObject("region")
                val line = region?.optInt("startLine", 0)?.takeIf { it > 0 }
                val snippet = region?.optJSONObject("snippet")?.optString("text").orEmpty()
                val fixText = res.optJSONArray("fixes")?.optJSONObject(0)
                    ?.optJSONObject("description")?.optString("text").orEmpty()
                out.add(
                    SecurityFinding(
                        id = "sarif_${r}_$i",
                        sourceTool = toolName,
                        severity = FindingSeverity.fromRaw(level),
                        ruleOrCve = ruleId,
                        filePath = file,
                        startLine = line,
                        message = msg.take(300),
                        snippet = snippet.take(300),
                        remediation = fixText.take(300)
                    )
                )
            }
        }
    }

    private fun parseTrivy(root: JSONObject, out: MutableList<SecurityFinding>) {
        val results = root.optJSONArray("Results") ?: return
        for (r in 0 until results.length()) {
            val res = results.optJSONObject(r) ?: continue
            val target = res.optString("Target")
            val vulns = res.optJSONArray("Vulnerabilities") ?: continue
            for (i in 0 until vulns.length()) {
                val v = vulns.optJSONObject(i) ?: continue
                val cve = v.optString("VulnerabilityID").ifBlank { "CVE-UNKNOWN" }
                val pkg = v.optString("PkgName")
                val installed = v.optString("InstalledVersion")
                val fixed = v.optString("FixedVersion")
                val sev = FindingSeverity.fromRaw(v.optString("Severity"))
                val title = v.optString("Title").ifBlank { v.optString("Description") }
                val kev = v.optBoolean("KnownExploited", false) || v.optString("CisaKev").isNotBlank()
                out.add(
                    SecurityFinding(
                        id = "trivy_${r}_$i",
                        sourceTool = "Trivy",
                        severity = sev,
                        ruleOrCve = "$cve ($pkg@$installed)",
                        filePath = target,
                        startLine = null,
                        message = title.take(280),
                        snippet = if (installed.isNotBlank()) "$pkg: $installed" else "",
                        remediation = if (fixed.isNotBlank()) "Upgrade $pkg to $fixed" else "No upstream fix yet; apply compensating controls.",
                        kevFlag = kev
                    )
                )
            }
        }
    }

    private fun parseCycloneDx(root: JSONObject, out: MutableList<SecurityFinding>) {
        val vulns = root.optJSONArray("vulnerabilities")
        if (vulns != null && vulns.length() > 0) {
            for (i in 0 until vulns.length()) {
                val v = vulns.optJSONObject(i) ?: continue
                val id = v.optString("id").ifBlank { "VULN-${i + 1}" }
                val rating = v.optJSONArray("ratings")?.optJSONObject(0)?.optString("severity") ?: "HIGH"
                val desc = v.optString("description").ifBlank { v.optString("detail") }
                val rec = v.optString("recommendation")
                val ref = v.optJSONArray("affects")?.optJSONObject(0)?.optString("ref").orEmpty()
                out.add(
                    SecurityFinding(
                        id = "cdx_$i",
                        sourceTool = "CycloneDX SBOM",
                        severity = FindingSeverity.fromRaw(rating),
                        ruleOrCve = id,
                        filePath = ref,
                        startLine = null,
                        message = desc.take(280),
                        remediation = rec.take(280)
                    )
                )
            }
        }
        if (out.isEmpty()) {
            val comps = root.optJSONArray("components") ?: return
            for (i in 0 until comps.length().coerceAtMost(25)) {
                val comp = comps.optJSONObject(i) ?: continue
                val name = comp.optString("name")
                val version = comp.optString("version")
                val purl = comp.optString("purl")
                out.add(
                    SecurityFinding(
                        id = "sbom_comp_$i",
                        sourceTool = "CycloneDX SBOM",
                        severity = FindingSeverity.INFO,
                        ruleOrCve = "$name@$version",
                        filePath = purl.ifBlank { comp.optString("type", "library") },
                        startLine = null,
                        message = "Inventory component ${comp.optString("group")} $name $version".trim()
                    )
                )
            }
        }
    }

    private fun parseSemgrepOrOsv(root: JSONObject, out: MutableList<SecurityFinding>) {
        val arr = root.optJSONArray("results") ?: return
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.has("check_id")) {
                val extra = item.optJSONObject("extra")
                val sev = FindingSeverity.fromRaw(extra?.optString("severity"))
                val startLine = item.optJSONObject("start")?.optInt("line", 0)?.takeIf { it > 0 }
                out.add(
                    SecurityFinding(
                        id = "semgrep_$i",
                        sourceTool = "Semgrep",
                        severity = sev,
                        ruleOrCve = item.optString("check_id"),
                        filePath = item.optString("path"),
                        startLine = startLine,
                        message = extra?.optString("message").orEmpty().take(280),
                        snippet = extra?.optString("lines").orEmpty().take(260),
                        remediation = extra?.optString("fix").orEmpty().take(260)
                    )
                )
            } else if (item.has("packages") || item.has("source")) {
                // OSV-Scanner JSON
                val sourcePath = item.optJSONObject("source")?.optString("path").orEmpty()
                val pkgs = item.optJSONArray("packages") ?: continue
                for (p in 0 until pkgs.length()) {
                    val pkgObj = pkgs.optJSONObject(p) ?: continue
                    val pkgName = pkgObj.optJSONObject("package")?.optString("name").orEmpty()
                    val pkgVer = pkgObj.optJSONObject("package")?.optString("version").orEmpty()
                    val vulns = pkgObj.optJSONArray("vulnerabilities") ?: continue
                    for (vIdx in 0 until vulns.length()) {
                        val v = vulns.optJSONObject(vIdx) ?: continue
                        out.add(
                            SecurityFinding(
                                id = "osv_${i}_${p}_$vIdx",
                                sourceTool = "OSV-Scanner",
                                severity = FindingSeverity.HIGH,
                                ruleOrCve = "${v.optString("id")} ($pkgName@$pkgVer)",
                                filePath = sourcePath,
                                startLine = null,
                                message = v.optString("summary").ifBlank { v.optString("details") }.take(280)
                            )
                        )
                    }
                }
            }
        }
    }

    private fun parseArrayPayload(arr: JSONArray, out: MutableList<SecurityFinding>) {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.has("RuleID") || obj.has("Secret")) {
                out.add(
                    SecurityFinding(
                        id = "gitleaks_$i",
                        sourceTool = "Gitleaks",
                        severity = FindingSeverity.CRITICAL,
                        ruleOrCve = obj.optString("RuleID", "secret-leak"),
                        filePath = obj.optString("File"),
                        startLine = obj.optInt("StartLine", 0).takeIf { it > 0 },
                        message = obj.optString("Description").ifBlank { "Detected committed secret (${obj.optString("RuleID")})" },
                        snippet = "[REDACTED SECRET MATCH]",
                        remediation = "Revoke/rotate credential immediately and scrub from git history."
                    )
                )
            }
        }
    }
}

data class ParsedOnboardingBundle(
    val host: String,
    val port: Int,
    val authToken: String,
    val approvalToken: String,
    val label: String,
    val fingerprint: String = ""
) {
    fun toServerConfig(): ServerConfig = ServerConfig(
        host = host,
        port = port,
        authToken = authToken,
        approvalToken = approvalToken
    )
}

/**
 * Parses headless QR/CLI onboarding strings (`server-commander://connect?...` or JSON) into
 * validated Tailscale [ServerConfig] credentials without requiring camera permissions.
 */
object OnboardingBundleParser {

    fun parse(rawInput: String): Result<ParsedOnboardingBundle> = runCatching {
        val raw = rawInput.trim()
        require(raw.isNotEmpty()) { "Paste a server-commander:// URI or onboarding JSON bundle." }

        val parsed = if (raw.startsWith("server-commander://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            val uri = Uri.parse(raw)
            val host = uri.getQueryParameter("host").orEmpty().ifBlank { uri.host.orEmpty() }
            val port = uri.getQueryParameter("port")?.toIntOrNull() ?: uri.port.takeIf { it > 0 } ?: 3000
            val token = uri.getQueryParameter("token")
                ?: uri.getQueryParameter("authToken")
                ?: uri.getQueryParameter("bearer")
                ?: ""
            val approval = uri.getQueryParameter("approval")
                ?: uri.getQueryParameter("approvalToken")
                ?: ""
            val label = uri.getQueryParameter("label")
                ?: uri.getQueryParameter("name")
                ?: host
            val fp = uri.getQueryParameter("fp") ?: uri.getQueryParameter("fingerprint") ?: ""
            ParsedOnboardingBundle(host.trim(), port, token.trim(), approval.trim(), label.trim(), fp.trim())
        } else {
            val obj = JSONObject(raw)
            val host = obj.optString("host").ifBlank { obj.optString("tailscaleIp") }.ifBlank { obj.optString("serverHost") }
            val port = obj.optInt("port", 3000)
            val token = obj.optString("authToken").ifBlank { obj.optString("token") }.ifBlank { obj.optString("bearer") }
            val approval = obj.optString("approvalToken").ifBlank { obj.optString("approval") }
            val label = obj.optString("label").ifBlank { obj.optString("name") }.ifBlank { host }
            val fp = obj.optString("fingerprint").ifBlank { obj.optString("fp") }
            ParsedOnboardingBundle(host.trim(), port, token.trim(), approval.trim(), label.trim(), fp.trim())
        }

        require(TailscaleSecurity.isAllowedServerHost(parsed.host)) {
            "Host '${parsed.host}' is not a valid Tailscale CGNAT IP (100.64.0.0/10) or loopback."
        }
        require(TailscaleSecurity.isValidPort(parsed.port)) {
            "Port ${parsed.port} must be between 1024 and 65535."
        }
        require(parsed.authToken.length >= 32) {
            "Onboarding payload is missing a valid 32+ character bearer token."
        }
        parsed.copy(
            label = parsed.label.ifBlank { "Host-${UUID.randomUUID().toString().take(4)}" }
        )
    }
}
