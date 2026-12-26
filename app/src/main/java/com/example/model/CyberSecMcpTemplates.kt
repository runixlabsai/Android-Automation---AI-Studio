package com.example.model

enum class CyberSecCategory(val wireValue: String, val label: String, val subtitle: String) {
    APPSEC_SUPPLY_CHAIN(
        "appsec",
        "AppSec & Supply Chain",
        "SAST code rules, secret detection, SBOMs, and CVE lockfile audits"
    ),
    CLOUD_ZERO_TRUST(
        "cloud_zt",
        "Cloud, K8s & Zero-Trust",
        "Terraform/IaC posture, Kubernetes RBAC, and Tailscale ACL/device audits"
    ),
    SIEM_THREAT_INTEL(
        "siem_intel",
        "Blue Team, SIEM & Threat Intel",
        "OSQuery/Wazuh host telemetry, Sigma SIEM correlation, and IOC reputation"
    ),
    TLS_HARDENING(
        "tls_hardening",
        "TLS, DNS & Host Hardening",
        "TLS cipher inspection, DMARC/CAA checks, and Lynis/OpenSCAP CIS audits"
    )
}

data class CyberSecTemplateSpec(
    val category: CyberSecCategory,
    val setupHint: String,
    val component: McpComponent
)

/**
 * Curated catalog of 12 defensive-only cybersecurity MCP servers, REST API connectors,
 * and Tailscale local bridge toolsets.
 *
 * Strictly enforces separation of duties:
 * - Reconnaissance, SAST, SBOM, IOC lookup, TLS & host queries -> `isReadOnly = true`
 * - Host isolation, Tailscale key expiry/quarantine -> `isReadOnly = false` (cannot auto-execute without approval)
 */
object CyberSecMcpTemplates {

    fun allSpecs(): List<CyberSecTemplateSpec> = listOf(
        // 1. Code, Secrets & Supply-Chain Security (AppSec / DevSecOps)
        CyberSecTemplateSpec(
            category = CyberSecCategory.APPSEC_SUPPLY_CHAIN,
            setupHint = "Point to your self-hosted or Tailscale Semgrep MCP server (/mcp).",
            component = McpComponent(
                id = "sec_semgrep",
                name = "Semgrep SAST",
                description = "Static code security scanning returning structured SARIF/JSON findings by severity & CWE.",
                endpointUrl = "",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "appsec", "sast", "sarif"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "scan_repo",
                        description = "Run Semgrep SAST rules against a workspace path or diff.",
                        inputSchemaJson = """{"type":"object","properties":{"path":{"type":"string","default":"."},"config":{"type":"string","default":"auto"}}}""",
                        sourceComponentId = "sec_semgrep",
                        sourceComponentName = "Semgrep SAST",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "list_rulesets",
                        description = "List available OWASP/CWE language rulesets.",
                        inputSchemaJson = """{"type":"object","properties":{"language":{"type":"string"}}}""",
                        sourceComponentId = "sec_semgrep",
                        sourceComponentName = "Semgrep SAST",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "explain_finding",
                        description = "Fetch remediation guidance and CWE context for a rule ID.",
                        inputSchemaJson = """{"type":"object","required":["rule_id"],"properties":{"rule_id":{"type":"string"}}}""",
                        sourceComponentId = "sec_semgrep",
                        sourceComponentName = "Semgrep SAST",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.APPSEC_SUPPLY_CHAIN,
            setupHint = "Connect to a Trivy/Grype + Syft MCP bridge on your workstation or CI runner.",
            component = McpComponent(
                id = "sec_trivy_syft",
                name = "Trivy / Grype + Syft SBOM",
                description = "Container image, IaC misconfiguration, and CycloneDX/SPDX SBOM vulnerability auditing.",
                endpointUrl = "",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "appsec", "sbom", "containers"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "scan_image",
                        description = "Audit a container image tag for HIGH/CRITICAL CVEs.",
                        inputSchemaJson = """{"type":"object","required":["image"],"properties":{"image":{"type":"string"},"severity":{"type":"string","default":"HIGH,CRITICAL"}}}""",
                        sourceComponentId = "sec_trivy_syft",
                        sourceComponentName = "Trivy / Grype + Syft SBOM",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "scan_filesystem",
                        description = "Scan workspace dependencies and IaC files for known vulnerabilities.",
                        inputSchemaJson = """{"type":"object","properties":{"path":{"type":"string","default":"."}}}""",
                        sourceComponentId = "sec_trivy_syft",
                        sourceComponentName = "Trivy / Grype + Syft SBOM",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "generate_sbom",
                        description = "Generate CycloneDX/SPDX Software Bill of Materials JSON.",
                        inputSchemaJson = """{"type":"object","properties":{"target":{"type":"string","default":"."},"format":{"type":"string","default":"cyclonedx-json"}}}""",
                        sourceComponentId = "sec_trivy_syft",
                        sourceComponentName = "Trivy / Grype + Syft SBOM",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.APPSEC_SUPPLY_CHAIN,
            setupHint = "Connect to your Gitleaks or TruffleHog MCP wrapper to scan diffs before PRs.",
            component = McpComponent(
                id = "sec_gitleaks",
                name = "Gitleaks / TruffleHog Secrets",
                description = "Detect accidentally committed API keys, private certs, and high-entropy credentials.",
                endpointUrl = "",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "appsec", "secrets"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "scan_repo_secrets",
                        description = "Scan repository history or working tree for leaked secrets.",
                        inputSchemaJson = """{"type":"object","properties":{"path":{"type":"string","default":"."},"redact":{"type":"boolean","default":true}}}""",
                        sourceComponentId = "sec_gitleaks",
                        sourceComponentName = "Gitleaks / TruffleHog Secrets",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "scan_diff_secrets",
                        description = "Audit staged or unstaged git diff for exposed credentials.",
                        inputSchemaJson = """{"type":"object","properties":{"base_ref":{"type":"string","default":"HEAD"}}}""",
                        sourceComponentId = "sec_gitleaks",
                        sourceComponentName = "Gitleaks / TruffleHog Secrets",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "verify_allowlist",
                        description = "Validate .gitleaks.toml allowlist rules without scanning history.",
                        inputSchemaJson = """{"type":"object","properties":{"config_path":{"type":"string","default":".gitleaks.toml"}}}""",
                        sourceComponentId = "sec_gitleaks",
                        sourceComponentName = "Gitleaks / TruffleHog Secrets",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.APPSEC_SUPPLY_CHAIN,
            setupHint = "Ready immediately using public OSV.dev REST API (no key required) or point to Dependency-Track.",
            component = McpComponent(
                id = "sec_osv",
                name = "OSV.dev / Dependency CVE",
                description = "Live open-source package & commit vulnerability lookup against the OSV database.",
                endpointUrl = "https://api.osv.dev",
                componentType = McpComponentType.REST_CONNECTOR,
                authType = McpAuthType.NONE,
                capabilities = listOf("secops", "appsec", "cve", "supply-chain"),
                enabled = true,
                builtIn = false,
                healthStatus = "ready",
                tools = listOf(
                    McpToolDescriptor(
                        name = "query_package_cve",
                        description = "Query CVEs for a package name, ecosystem (npm/PyPI/Maven/Go), and version.",
                        inputSchemaJson = """{"type":"object","required":["package"],"properties":{"package":{"type":"object","properties":{"name":{"type":"string"},"ecosystem":{"type":"string"}}},"version":{"type":"string"}}}""",
                        sourceComponentId = "sec_osv",
                        sourceComponentName = "OSV.dev / Dependency CVE",
                        isReadOnly = true,
                        httpMethod = "POST",
                        relativePath = "/v1/query"
                    ),
                    McpToolDescriptor(
                        name = "query_batch_cves",
                        description = "Batch query multiple dependencies for known vulnerabilities.",
                        inputSchemaJson = """{"type":"object","required":["queries"],"properties":{"queries":{"type":"array"}}}""",
                        sourceComponentId = "sec_osv",
                        sourceComponentName = "OSV.dev / Dependency CVE",
                        isReadOnly = true,
                        httpMethod = "POST",
                        relativePath = "/v1/querybatch"
                    ),
                    McpToolDescriptor(
                        name = "get_vulnerability_by_id",
                        description = "Retrieve full advisory JSON for an OSV/CVE/GHSA identifier.",
                        inputSchemaJson = """{"type":"object","required":["id"],"properties":{"id":{"type":"string"}}}""",
                        sourceComponentId = "sec_osv",
                        sourceComponentName = "OSV.dev / Dependency CVE",
                        isReadOnly = true,
                        httpMethod = "GET",
                        relativePath = "/v1/vulns/{id}"
                    )
                )
            )
        ),

        // 2. Cloud, Container & Zero-Trust Posture (CSPM / IAM)
        CyberSecTemplateSpec(
            category = CyberSecCategory.CLOUD_ZERO_TRUST,
            setupHint = "Point to your Checkov/Prowler/tfsec MCP bridge for Terraform & cloud posture checks.",
            component = McpComponent(
                id = "sec_cloud_iac",
                name = "Checkov / Prowler / tfsec",
                description = "Static IaC policy scanning (Terraform, CloudFormation, K8s manifests) and cloud IAM posture audits.",
                endpointUrl = "",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "cspm", "iac", "cis"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "scan_terraform_iac",
                        description = "Check Terraform/OpenTofu directories for misconfigurations.",
                        inputSchemaJson = """{"type":"object","properties":{"directory":{"type":"string","default":"."},"framework":{"type":"string","default":"terraform"}}}""",
                        sourceComponentId = "sec_cloud_iac",
                        sourceComponentName = "Checkov / Prowler / tfsec",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "audit_cloud_posture",
                        description = "Run read-only CIS/IAM posture checks on configured cloud accounts.",
                        inputSchemaJson = """{"type":"object","properties":{"provider":{"type":"string","default":"aws"},"service":{"type":"string"}}}""",
                        sourceComponentId = "sec_cloud_iac",
                        sourceComponentName = "Checkov / Prowler / tfsec",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "check_cis_compliance",
                        description = "Summarize failed CIS benchmark controls with severity counts.",
                        inputSchemaJson = """{"type":"object","properties":{"benchmark":{"type":"string","default":"cis_2.0"}}}""",
                        sourceComponentId = "sec_cloud_iac",
                        sourceComponentName = "Checkov / Prowler / tfsec",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.CLOUD_ZERO_TRUST,
            setupHint = "Connect to your Kubescape / Kube-bench MCP endpoint inside your cluster or bastion.",
            component = McpComponent(
                id = "sec_kubescape",
                name = "Kubescape / Kube-bench",
                description = "Kubernetes RBAC privilege auditing, NSA/MITRE framework checks, and CIS node benchmarks.",
                endpointUrl = "",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "kubernetes", "rbac", "cis"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "audit_k8s_rbac",
                        description = "Detect over-privileged ClusterRoleBindings and wildcard RBAC subjects.",
                        inputSchemaJson = """{"type":"object","properties":{"namespace":{"type":"string"}}}""",
                        sourceComponentId = "sec_kubescape",
                        sourceComponentName = "Kubescape / Kube-bench",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "scan_pod_security",
                        description = "Check workloads against Pod Security Standards (privileged/hostPath/root).",
                        inputSchemaJson = """{"type":"object","properties":{"namespace":{"type":"string","default":"default"}}}""",
                        sourceComponentId = "sec_kubescape",
                        sourceComponentName = "Kubescape / Kube-bench",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "run_kube_bench",
                        description = "Run read-only CIS Kubernetes benchmark inspection.",
                        inputSchemaJson = """{"type":"object","properties":{"targets":{"type":"string","default":"node"}}}""",
                        sourceComponentId = "sec_kubescape",
                        sourceComponentName = "Kubescape / Kube-bench",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.CLOUD_ZERO_TRUST,
            setupHint = "Add your Tailscale API token in Keystore Secret and toggle ON to audit devices & ACLs.",
            component = McpComponent(
                id = "sec_tailscale_zt",
                name = "Tailscale Zero-Trust API",
                description = "Audit tailnet devices, inspect ACL policy posture, or expire compromised device keys (approval-gated).",
                endpointUrl = "https://api.tailscale.com",
                componentType = McpComponentType.REST_CONNECTOR,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "zero-trust", "tailscale", "acl"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-api-key",
                tools = listOf(
                    McpToolDescriptor(
                        name = "list_tailnet_devices",
                        description = "List tailnet nodes, OS versions, tags, and key expiry state.",
                        inputSchemaJson = """{"type":"object","properties":{"tailnet":{"type":"string","default":"-"}}}""",
                        sourceComponentId = "sec_tailscale_zt",
                        sourceComponentName = "Tailscale Zero-Trust API",
                        isReadOnly = true,
                        httpMethod = "GET",
                        relativePath = "/api/v2/tailnet/{tailnet}/devices"
                    ),
                    McpToolDescriptor(
                        name = "get_tailnet_acl",
                        description = "Fetch the current tailnet ACL policy JSON for zero-trust audit.",
                        inputSchemaJson = """{"type":"object","properties":{"tailnet":{"type":"string","default":"-"}}}""",
                        sourceComponentId = "sec_tailscale_zt",
                        sourceComponentName = "Tailscale Zero-Trust API",
                        isReadOnly = true,
                        httpMethod = "GET",
                        relativePath = "/api/v2/tailnet/{tailnet}/acl"
                    ),
                    McpToolDescriptor(
                        name = "expire_device_key",
                        description = "Expire a tailnet node key immediately (mutating action, approval-gated).",
                        inputSchemaJson = """{"type":"object","required":["deviceId"],"properties":{"deviceId":{"type":"string"}}}""",
                        sourceComponentId = "sec_tailscale_zt",
                        sourceComponentName = "Tailscale Zero-Trust API",
                        isReadOnly = false,
                        httpMethod = "POST",
                        relativePath = "/api/v2/device/{deviceId}/expire"
                    )
                )
            )
        ),

        // 3. Host Telemetry, SIEM & Threat Intelligence (SecOps / Blue Team)
        CyberSecTemplateSpec(
            category = CyberSecCategory.SIEM_THREAT_INTEL,
            setupHint = "Point to your Tailscale OSQuery/Wazuh bridge. Isolate action stays approval-gated.",
            component = McpComponent(
                id = "sec_osquery_wazuh",
                name = "OSQuery / Wazuh HIDS",
                description = "Read-only host telemetry (sockets, startup items, FIM) and active Wazuh alerts; host isolation gated.",
                endpointUrl = "",
                componentType = McpComponentType.LOCAL_BRIDGE,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "edr", "osquery", "wazuh"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "query_listening_ports",
                        description = "Query active listening sockets and owning processes via OSQuery.",
                        inputSchemaJson = """{"type":"object","properties":{"host":{"type":"string"}}}""",
                        sourceComponentId = "sec_osquery_wazuh",
                        sourceComponentName = "OSQuery / Wazuh HIDS",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "query_startup_items",
                        description = "Inspect systemd units, cron jobs, and launch agents for persistence anomalies.",
                        inputSchemaJson = """{"type":"object","properties":{"host":{"type":"string"}}}""",
                        sourceComponentId = "sec_osquery_wazuh",
                        sourceComponentName = "OSQuery / Wazuh HIDS",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "check_file_integrity",
                        description = "List recent Wazuh FIM / syscheck file modification alerts.",
                        inputSchemaJson = """{"type":"object","properties":{"limit":{"type":"integer","default":25}}}""",
                        sourceComponentId = "sec_osquery_wazuh",
                        sourceComponentName = "OSQuery / Wazuh HIDS",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "isolate_agent_host",
                        description = "Quarantine a compromised Wazuh agent (mutating containment, requires approval).",
                        inputSchemaJson = """{"type":"object","required":["agent_id"],"properties":{"agent_id":{"type":"string"},"reason":{"type":"string"}}}""",
                        sourceComponentId = "sec_osquery_wazuh",
                        sourceComponentName = "OSQuery / Wazuh HIDS",
                        isReadOnly = false
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.SIEM_THREAT_INTEL,
            setupHint = "Connect to your Zeek/Suricata/Loki + Sigma MCP aggregator over Tailscale.",
            component = McpComponent(
                id = "sec_siem_sigma",
                name = "Zeek / Suricata / Loki + Sigma",
                description = "Validate Sigma detection rules, search Suricata/Zeek alerts, and correlate SIEM timelines.",
                endpointUrl = "",
                componentType = McpComponentType.MCP_SERVER,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "siem", "sigma", "ndr"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "validate_sigma_rule",
                        description = "Lint a Sigma YAML rule and transpile target SIEM query syntax.",
                        inputSchemaJson = """{"type":"object","required":["rule_yaml"],"properties":{"rule_yaml":{"type":"string"},"target":{"type":"string","default":"opensearch"}}}""",
                        sourceComponentId = "sec_siem_sigma",
                        sourceComponentName = "Zeek / Suricata / Loki + Sigma",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "search_eve_alerts",
                        description = "Search Suricata EVE JSON / Zeek notices within a bounded time window.",
                        inputSchemaJson = """{"type":"object","properties":{"query":{"type":"string"},"window_minutes":{"type":"integer","default":60}}}""",
                        sourceComponentId = "sec_siem_sigma",
                        sourceComponentName = "Zeek / Suricata / Loki + Sigma",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "correlate_siem_events",
                        description = "Correlate Loki/OpenSearch log entries around a host, IP, or trace ID.",
                        inputSchemaJson = """{"type":"object","required":["indicator"],"properties":{"indicator":{"type":"string"},"window_minutes":{"type":"integer","default":30}}}""",
                        sourceComponentId = "sec_siem_sigma",
                        sourceComponentName = "Zeek / Suricata / Loki + Sigma",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.SIEM_THREAT_INTEL,
            setupHint = "Enter your VirusTotal API key (header: x-apikey) or swap URL to MISP/OpenCTI/AbuseIPDB.",
            component = McpComponent(
                id = "sec_threat_intel",
                name = "VirusTotal / Threat Intel IOC",
                description = "Read-only IOC enrichment for SHA-256 file hashes, suspicious IPs, and domains via Keystore API key.",
                endpointUrl = "https://www.virustotal.com/api/v3",
                componentType = McpComponentType.REST_CONNECTOR,
                authType = McpAuthType.API_KEY_HEADER,
                authHeaderName = "x-apikey",
                capabilities = listOf("secops", "threat-intel", "ioc", "virustotal"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-api-key",
                tools = listOf(
                    McpToolDescriptor(
                        name = "enrich_file_hash",
                        description = "Look up a SHA-256 / MD5 file hash reputation and detection stats.",
                        inputSchemaJson = """{"type":"object","required":["hash"],"properties":{"hash":{"type":"string"}}}""",
                        sourceComponentId = "sec_threat_intel",
                        sourceComponentName = "VirusTotal / Threat Intel IOC",
                        isReadOnly = true,
                        httpMethod = "GET",
                        relativePath = "/files/{hash}"
                    ),
                    McpToolDescriptor(
                        name = "check_ip_reputation",
                        description = "Inspect IP address reputation, ASN ownership, and recent malicious votes.",
                        inputSchemaJson = """{"type":"object","required":["ip"],"properties":{"ip":{"type":"string"}}}""",
                        sourceComponentId = "sec_threat_intel",
                        sourceComponentName = "VirusTotal / Threat Intel IOC",
                        isReadOnly = true,
                        httpMethod = "GET",
                        relativePath = "/ip_addresses/{ip}"
                    ),
                    McpToolDescriptor(
                        name = "check_domain_reputation",
                        description = "Inspect domain WHOIS metadata, DNS records, and threat vendor verdicts.",
                        inputSchemaJson = """{"type":"object","required":["domain"],"properties":{"domain":{"type":"string"}}}""",
                        sourceComponentId = "sec_threat_intel",
                        sourceComponentName = "VirusTotal / Threat Intel IOC",
                        isReadOnly = true,
                        httpMethod = "GET",
                        relativePath = "/domains/{domain}"
                    )
                )
            )
        ),

        // 4. TLS, DNS & Host Hardening Audits
        CyberSecTemplateSpec(
            category = CyberSecCategory.TLS_HARDENING,
            setupHint = "Point to your Tailscale local bridge hosting testssl.sh / SSLyze / DNS checkers.",
            component = McpComponent(
                id = "sec_tls_dns",
                name = "testssl.sh / SSLyze / DNS Audit",
                description = "Inspect TLS cipher suites, certificate expiry chains, HSTS, and SPF/DKIM/DMARC/CAA records.",
                endpointUrl = "",
                componentType = McpComponentType.LOCAL_BRIDGE,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "tls", "dns", "certificates"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "inspect_tls_ciphers",
                        description = "Inspect supported TLS versions, weak ciphers, and chain trust for a target host.",
                        inputSchemaJson = """{"type":"object","required":["target"],"properties":{"target":{"type":"string"}}}""",
                        sourceComponentId = "sec_tls_dns",
                        sourceComponentName = "testssl.sh / SSLyze / DNS Audit",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "check_cert_expiry",
                        description = "Return certificate subject, issuer, SANs, and days until expiry.",
                        inputSchemaJson = """{"type":"object","required":["host"],"properties":{"host":{"type":"string"},"port":{"type":"integer","default":443}}}""",
                        sourceComponentId = "sec_tls_dns",
                        sourceComponentName = "testssl.sh / SSLyze / DNS Audit",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "audit_dns_dmarc_caa",
                        description = "Check domain SPF, DMARC policy enforcement, and CAA certificate authority locks.",
                        inputSchemaJson = """{"type":"object","required":["domain"],"properties":{"domain":{"type":"string"}}}""",
                        sourceComponentId = "sec_tls_dns",
                        sourceComponentName = "testssl.sh / SSLyze / DNS Audit",
                        isReadOnly = true
                    )
                )
            )
        ),
        CyberSecTemplateSpec(
            category = CyberSecCategory.TLS_HARDENING,
            setupHint = "Point to your Tailscale Server Commander / Lynis + OpenSCAP bridge to audit Linux baselines.",
            component = McpComponent(
                id = "sec_lynis_scap",
                name = "Lynis / OpenSCAP Hardening",
                description = "Run CIS host hardening audits and generate actionable Exact-Match Patcher remediation diffs.",
                endpointUrl = "",
                componentType = McpComponentType.LOCAL_BRIDGE,
                authType = McpAuthType.BEARER_KEYSTORE,
                capabilities = listOf("secops", "hardening", "cis", "openscap"),
                enabled = false,
                builtIn = false,
                healthStatus = "needs-endpoint",
                tools = listOf(
                    McpToolDescriptor(
                        name = "run_lynis_audit",
                        description = "Run read-only Lynis security audit and return hardening index + warnings.",
                        inputSchemaJson = """{"type":"object","properties":{"profile":{"type":"string","default":"quick"}}}""",
                        sourceComponentId = "sec_lynis_scap",
                        sourceComponentName = "Lynis / OpenSCAP Hardening",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "evaluate_openscap_profile",
                        description = "Evaluate host against a CIS/STIG XCCDF profile (read-only assessment).",
                        inputSchemaJson = """{"type":"object","properties":{"profile":{"type":"string","default":"xccdf_org.ssgproject.content_profile_cis"}}}""",
                        sourceComponentId = "sec_lynis_scap",
                        sourceComponentName = "Lynis / OpenSCAP Hardening",
                        isReadOnly = true
                    ),
                    McpToolDescriptor(
                        name = "generate_hardening_diff",
                        description = "Produce a proposed SSH/sysctl config diff ready for Exact-Match Patcher review.",
                        inputSchemaJson = """{"type":"object","properties":{"target_file":{"type":"string","default":"/etc/ssh/sshd_config"}}}""",
                        sourceComponentId = "sec_lynis_scap",
                        sourceComponentName = "Lynis / OpenSCAP Hardening",
                        isReadOnly = true
                    )
                )
            )
        )
    )

    fun allDefaultComponents(): List<McpComponent> = allSpecs().map { it.component }
}
