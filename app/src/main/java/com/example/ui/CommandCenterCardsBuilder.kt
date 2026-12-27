package com.example.ui

import com.example.model.CommandCardItem
import com.example.model.CommandTab

/**
 * Builds filtered summary/status cards for each CommandTab, keeping CommandCenterViewModel slim.
 */
object CommandCenterCardsBuilder {

    fun build(state: CommandCenterUiState): List<CommandCardItem> {
        val loaded = state.previewLoadedAt
        val isLive = state.isLiveConnected
        val tailnetLabel = state.localTailscaleIp ?: "Not detected"
        val items = when (state.activeTab) {
            CommandTab.STATUS -> listOf(
                CommandCardItem(
                    id = "status_edition",
                    title = "AI Studio edition",
                    status = "v1.5.0-ai-studio",
                    subtitle = "runixlabsai/android-automation",
                    detail = "Android Automation - AI Studio v1.5.0-ai-studio.\nNative Kotlin & Jetpack Compose Command Center featuring MagicDNS & mTLS KeyChain certs, fleet Connection Doctor sweeps, inline offline Vault cache, encrypted backup key escrow kits, background vector auto-sync, chaos simulator, and verifiable daily Merkle audit checkpoints."
                ),
                CommandCardItem(
                    id = "status_tailscale",
                    title = "Tailscale interface",
                    status = if (state.localTailscaleIp != null) "Detected: $tailnetLabel" else "Not detected",
                    subtitle = "100.64.0.0/10 check · $loaded",
                    detail = if (state.localTailscaleIp != null) {
                        "Local device Tailscale IPv4 detected: $tailnetLabel. Ready to bind or connect to your tailnet Server Commander endpoint."
                    } else {
                        "No local 100.64.0.0/10 IPv4 interface was detected on this device. Connect Tailscale or use 127.0.0.1 for local-only testing."
                    }
                ),
                CommandCardItem(
                    id = "status_termux",
                    title = "Termux",
                    status = if (isLive) "Connected" else "Not checked",
                    subtitle = if (isLive) state.serverConfig.baseUrl else "preview loaded $loaded",
                    detail = if (isLive) {
                        "Termux Server Commander API reachable at ${state.serverConfig.baseUrl}."
                    } else {
                        "Termux — Not checked. Simulated status only. Connect via Server Settings to verify live runtime status."
                    }
                ),
                CommandCardItem(
                    id = "status_ubuntu",
                    title = "Ubuntu",
                    status = "Not checked",
                    subtitle = "preview loaded $loaded",
                    detail = "Ubuntu — Not checked. Simulated status only. No runtime check has been performed."
                ),
                CommandCardItem(
                    id = "status_mcp",
                    title = "MCP server",
                    status = state.statusSnapshot?.components?.firstOrNull { it.key == "mcp" }?.status ?: "Not checked",
                    subtitle = if (isLive) "/mcp bearer auth" else "preview loaded $loaded",
                    detail = "MCP server exposes 9 read-only & request-queuing tools over stdio and /mcp HTTP (JSON-RPC + SSE). No MCP tool can approve terminal commands."
                ),
                CommandCardItem(
                    id = "status_backups",
                    title = "Automated backups",
                    status = if (state.backupTargets.isNotEmpty()) "${state.backupTargets.size} linked target(s)" else "Not configured",
                    subtitle = if (state.backupSettings.encryptWithPassphrase) "AES-256-GCM · ZLIB" else "SAF Cloud & USB",
                    detail = "Automated SAF Cloud Drive & USB external backups support ZLIB compression, PII masking, retention pruning, and optional AES-256-GCM passphrase encryption."
                )
            )
            CommandTab.CHAT -> listOf(
                CommandCardItem(
                    id = "chat_engine",
                    title = "Multi-provider AI orchestration",
                    status = "6 Providers + MCP",
                    subtitle = "Gemini · Grok · ChatGPT · Claude · Perplexity · DeepSeek",
                    detail = "Thread-scoped streaming chat with Notes Vault & Knowledge Graph RAG context, auto-compaction, client-side PII/secret scanning, and autonomous MCP tool calling."
                ),
                CommandCardItem(
                    id = "chat_workspace",
                    title = "Google Workspace Hub",
                    status = "Native intents",
                    subtitle = "Drive · Calendar · Mail",
                    detail = "Opens Google Workspace apps directly via zero-permission Android intents with extracted summaries and action items."
                )
            )
            CommandTab.VAULT -> listOf(
                CommandCardItem(
                    id = "vault_notes",
                    title = "Notes Vault & Graph",
                    status = "Firestore ABAC",
                    subtitle = "Per-user isolated sync",
                    detail = "Notes, Agent Studio personas, Batch Extraction records, and Knowledge Graph nodes/edges are strictly isolated under your signed-in account."
                ),
                CommandCardItem(
                    id = "vault_compress",
                    title = "ZLIB & AES-GCM Engines",
                    status = "Lossless + Encrypted",
                    subtitle = "java.util.zip · PBKDF2",
                    detail = "Compresses and optionally encrypts exported logs, notes, backups, and extraction bundles with real byte-savings metrics."
                )
            )
            CommandTab.JOBS -> {
                val pendingCount = if (isLive) state.pendingJobs.size else state.localPreviewJobs.count { it.status == "pending_approval" }
                listOf(
                    CommandCardItem(
                        id = "jobs_running",
                        title = "Pending approvals",
                        status = if (isLive) "$pendingCount awaiting local approval" else "Sample: $pendingCount queued",
                        subtitle = "Keystore ECDSA · ${state.signingKeyFingerprint}",
                        detail = if (isLive) {
                            "$pendingCount terminal request(s) awaiting explicit local approval via X-SC-Approval-Token and ECDSA signature."
                        } else {
                            "Offline approval simulator active. Queue a command below to verify safe vs high-risk detection rules."
                        }
                    ),
                    CommandCardItem(
                        id = "jobs_history",
                        title = "Job history",
                        status = if (isLive) "${state.auditEntries.size} audit entries" else "Sample: preview initialized",
                        subtitle = "SHA-256 Chain #${state.auditChainStatus.headHashShort}",
                        detail = "Append-only JSONL audit records track requested, started, approved, rejected, completed, timed_out, and revoked events."
                    ),
                    CommandCardItem(
                        id = "jobs_activity",
                        title = "Preview activity",
                        status = "This app session (${state.sessionEvents.size})",
                        subtitle = "Tap to inspect recent actions",
                        detail = state.sessionEvents.joinToString("\n") { "${it.time} — ${it.name}" },
                        isActivityLog = true
                    )
                )
            }
            CommandTab.FILES -> listOf(
                CommandCardItem(
                    id = "files_termux",
                    title = "Termux project",
                    status = if (isLive) "Connected" else "Local picker ready",
                    subtitle = "Bounded workspace root",
                    detail = "File access is strictly restricted to the configured workspace directory. Traversal, symlinks escaping root, .git, node_modules, state, and secret-like names are blocked."
                )
            )
        }
        val query = state.filterQuery.trim().lowercase()
        return if (query.isEmpty()) items else items.filter {
            ("${it.title} ${it.status} ${it.subtitle}").lowercase().contains(query)
        }
    }
}
