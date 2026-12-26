package com.example.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.example.model.AiProvider
import com.example.model.CommandTab
import com.example.model.PaletteAction
import com.example.model.VaultSubTab

object CommandPaletteHelper {

    fun buildActions(
        viewModel: CommandCenterViewModel,
        omniViewModel: OmniChatViewModel?,
        omniState: OmniChatUiState?,
        onOpenProviders: () -> Unit,
        onOpenAbac: () -> Unit,
        onOpenZlibInspector: () -> Unit,
        onExportLogsZlib: () -> Unit,
        onOpenPlaybooks: () -> Unit = {},
        onOpenScenarioLibrary: () -> Unit = {},
        onOpenSwarmHub: () -> Unit = {},
        onOpenFleetFanOut: () -> Unit = {},
        onSelectVaultSubTab: (VaultSubTab) -> Unit = { omniViewModel?.selectSubTab(it) },
        onRequestSignIn: () -> Unit
    ): List<PaletteAction> = buildList {
        add(PaletteAction("nav_status", "Open Status Overview", "Command Center home", "", "Navigation") { viewModel.selectTab(CommandTab.STATUS) })
        add(PaletteAction("nav_chat", "Launch Unified Chat", "6-provider AI orchestration", "Ctrl+Shift+C", "Navigation") { viewModel.selectTab(CommandTab.CHAT) })
        add(PaletteAction("nav_mcp", "Open MCP Hub", "Plug-in tools & external servers", "", "Ecosystem") {
            viewModel.selectTab(CommandTab.VAULT); onSelectVaultSubTab(VaultSubTab.MCP)
        })
        add(PaletteAction("nav_dev", "CLI, Web & Remote IDEs", "Codex, Zed, Vercel, SSH & more", "", "Dev Systems") {
            viewModel.selectTab(CommandTab.VAULT); onSelectVaultSubTab(VaultSubTab.DEV)
        })
        add(PaletteAction("nav_io", "Network, USB & Backups", "Connections, drives & scheduled backups", "", "Automation") {
            viewModel.selectTab(CommandTab.VAULT); onSelectVaultSubTab(VaultSubTab.IO)
        })
        add(PaletteAction("act_rescan_io", "Rescan Hardware (Net/USB/BT/NFC)", "Refresh transports, USB, Bluetooth & NFC state", "", "Automation") {
            viewModel.refreshHardwareSnapshot()
            viewModel.showBanner("Rescanned network services, USB, Bluetooth & NFC radios.")
        })
        add(PaletteAction("act_bt_scan", "Bluetooth & BLE Scan", "Discover low-energy Bluetooth peripherals", "", "Automation") {
            viewModel.selectTab(CommandTab.VAULT); onSelectVaultSubTab(VaultSubTab.IO)
            viewModel.scanBluetoothLe()
        })
        add(PaletteAction("act_nfc_reader", "Toggle NFC Reader Mode", "Arm or disarm live NFC tag tap automation", "", "Automation") {
            val cur = viewModel.uiState.value.hardwareSnapshot.nfc.readerModeActive
            viewModel.setNfcReaderModeActive(!cur)
            viewModel.selectTab(CommandTab.VAULT); onSelectVaultSubTab(VaultSubTab.IO)
        })
        add(PaletteAction("act_fleet_fanout", "Tailscale Fleet Fan-Out", "Concurrent diagnostics across all saved hosts", "", "Governance", onOpenFleetFanOut))
        add(PaletteAction("act_playbooks", "Workflow Playbooks", "Multi-step diagnostic & AI automations", "", "Automation", onOpenPlaybooks))
        add(PaletteAction("act_scenario_lib", "Scenario Playbook & Script Library", "24 playbooks & 52 component command scripts", "", "Automation", onOpenScenarioLibrary))
        add(PaletteAction("nav_jobs", "Governance Terminal", "Diagnostics, macros & approvals", "", "Governance") { viewModel.selectTab(CommandTab.JOBS) })
        add(PaletteAction("nav_files", "Workspace & Patcher", "Diff preview & exact replacements", "", "Files") { viewModel.selectTab(CommandTab.FILES) })
        add(PaletteAction("act_compress_logs", "Archive Logs (ZLIB DEFLATE)", "Lossless compressed export", "Ctrl+Shift+E", "Compression", onExportLogsZlib))
        add(PaletteAction("act_inspect_zlib", "Inspect .zlib Archive", "Decompress & view archive", "", "Compression", onOpenZlibInspector))
        add(PaletteAction("act_theme", "Switch Theme Variation", "4 high-contrast dark palettes", "", "UI") { viewModel.openVariationPicker(true) })
        add(PaletteAction("act_settings", "Server Settings", "Tailscale profiles & background monitor", "", "Config") { viewModel.openSettingsDialog(true) })

        if (omniViewModel != null && omniState != null) {
            add(PaletteAction("act_swarm", "Multi-Agent Parallel Swarm", "Run simultaneous specialist subtasks + Critic", "", "AI", onOpenSwarmHub))
            add(PaletteAction("nav_notes", "Open Notes Vault", "Cloud-synced notes", "Ctrl+Shift+N", "Vault") {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.NOTES)
            })
            add(PaletteAction("nav_extract", "Trigger Batch Extraction", "Structured JSON to graph", "Ctrl+Shift+B", "Pipeline") {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.EXTRACT)
            })
            add(PaletteAction("nav_agents", "Open Agent Studio", "Personas & toolsets", "Ctrl+Shift+S", "Agents") {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.AGENTS)
            })
            add(PaletteAction("nav_graph", "Open Knowledge Graph", "Interactive entity visualizer", "Ctrl+Shift+K", "Graph") {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.GRAPH)
            })
            add(PaletteAction("act_providers", "AI Providers Hub (6)", "Gemini, Grok, ChatGPT, Claude, Perplexity, DeepSeek", "", "AI", onOpenProviders))
            add(PaletteAction("act_abac", "ABAC Security Policy", "Department & clearance settings", "", "Security", onOpenAbac))
            add(PaletteAction("act_toggle_pii", "Toggle PII Masking", if (omniState.piiMaskEnabled) "Currently ON" else "Currently OFF", "", "Privacy") {
                omniViewModel.togglePiiMask(!omniState.piiMaskEnabled)
            })
            AiProvider.entries.forEach { provider ->
                add(PaletteAction("prov_${provider.id}", "Switch AI to ${provider.displayName}", provider.vendor, "", "AI Provider") {
                    omniViewModel.selectProvider(provider); viewModel.selectTab(CommandTab.CHAT)
                })
            }
            omniState.notes.take(6).forEach { note ->
                add(PaletteAction("note_${note.id}", note.title, "${note.departmentCode} · ${note.tags.joinToString(", ")}", "", "Vault Note") {
                    viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.NOTES)
                })
            }
            omniState.agents.take(6).forEach { agent ->
                add(PaletteAction("agent_${agent.id}", agent.name, agent.role, "", "Agent Persona") {
                    omniViewModel.selectAgent(agent.id); viewModel.selectTab(CommandTab.CHAT)
                })
            }
            omniState.graphNodes.take(6).forEach { node ->
                add(PaletteAction("node_${node.id}", node.label, node.entityType, "", "Graph Entity") {
                    omniViewModel.selectGraphNode(node.id); viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.GRAPH)
                })
            }
        } else {
            add(PaletteAction("act_signin", "Sign in with Google", "Unlock cloud sync & OmniChat AI", "", "Account", onRequestSignIn))
        }
    }

    fun handleShortcut(
        event: KeyEvent,
        viewModel: CommandCenterViewModel,
        omniViewModel: OmniChatViewModel?,
        onOpenPalette: () -> Unit,
        onExportLogsZlib: () -> Unit
    ): Boolean {
        if (event.type != KeyEventType.KeyDown || (!event.isCtrlPressed && !event.isMetaPressed)) {
            return false
        }
        return when {
            !event.isShiftPressed && event.key == Key.K -> {
                onOpenPalette(); true
            }
            event.isShiftPressed && event.key == Key.B && omniViewModel != null -> {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.EXTRACT); true
            }
            event.isShiftPressed && event.key == Key.S && omniViewModel != null -> {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.AGENTS); true
            }
            event.isShiftPressed && event.key == Key.C -> {
                viewModel.selectTab(CommandTab.CHAT); true
            }
            event.isShiftPressed && event.key == Key.N && omniViewModel != null -> {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.NOTES); true
            }
            event.isShiftPressed && event.key == Key.E -> {
                onExportLogsZlib(); true
            }
            event.isShiftPressed && event.key == Key.K && omniViewModel != null -> {
                viewModel.selectTab(CommandTab.VAULT); omniViewModel.selectSubTab(VaultSubTab.GRAPH); true
            }
            else -> false
        }
    }
}
