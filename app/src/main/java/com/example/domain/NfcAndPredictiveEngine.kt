package com.example.domain

import android.content.Intent
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Build
import com.example.model.AutomationTriggerAction
import com.example.model.AutomationTriggerKind
import com.example.model.AutomationTriggerRule
import com.example.model.HardwareConnectionSnapshot
import com.example.model.NfcTagEvent
import com.example.model.PredictiveRecommendation
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Decodes NFC tags (ReaderMode + NDEF/TAG Intents), parses smart automation directives
 * (`playbook:<id>`, `script:<id>`, `swarm:<goal>`, `server-commander://...`), and computes
 * context-aware predictive automation recommendations from live radio/USB/network posture.
 */
object NfcAutomationHelper {

    sealed class ParsedNfcDirective {
        data class RunPlaybook(val playbookId: String) : ParsedNfcDirective()
        data class StageScript(val scriptIdOrCommand: String) : ParsedNfcDirective()
        data class LaunchSwarm(val goal: String) : ParsedNfcDirective()
        data class OnboardingUri(val rawPayload: String) : ParsedNfcDirective()
        data class TriggerBackups(val labelFilter: String) : ParsedNfcDirective()
        data class RawNote(val text: String) : ParsedNfcDirective()
    }

    fun fromTag(tag: Tag): NfcTagEvent {
        val uidHex = tag.id?.joinToString(":") { String.format(Locale.US, "%02X", it) }.orEmpty().ifBlank { "UNKNOWN" }
        val techs = tag.techList?.map { it.substringAfterLast('.') }.orEmpty()
        val ndef = runCatching { Ndef.get(tag) }.getOrNull()
        val records = mutableListOf<String>()
        if (ndef != null) {
            runCatching {
                ndef.connect()
                val msg = ndef.ndefMessage ?: ndef.cachedNdefMessage
                if (msg != null) {
                    records.addAll(decodeNdefMessage(msg))
                }
            }.also {
                runCatching { ndef.close() }
            }
        }
        val directive = records.firstNotNullOfOrNull { parseDirective(it) }
        val summary = describeDirective(directive, uidHex)
        return NfcTagEvent(
            tagUidHex = uidHex,
            techList = techs,
            ndefRecords = records,
            parsedActionSummary = summary,
            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        )
    }

    fun fromIntent(intent: Intent?): NfcTagEvent? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != NfcAdapter.ACTION_NDEF_DISCOVERED &&
            action != NfcAdapter.ACTION_TECH_DISCOVERED &&
            action != NfcAdapter.ACTION_TAG_DISCOVERED
        ) {
            return null
        }
        @Suppress("DEPRECATION")
        val rawMsgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
        } else {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        }
        val records = rawMsgs?.mapNotNull { it as? NdefMessage }?.flatMap { decodeNdefMessage(it) }.orEmpty()

        @Suppress("DEPRECATION")
        val tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
        val uidHex = tag?.id?.joinToString(":") { String.format(Locale.US, "%02X", it) }.orEmpty().ifBlank { "INTENT_TAG" }
        val techs = tag?.techList?.map { it.substringAfterLast('.') }.orEmpty()
        val directive = records.firstNotNullOfOrNull { parseDirective(it) }
        return NfcTagEvent(
            tagUidHex = uidHex,
            techList = techs,
            ndefRecords = records,
            parsedActionSummary = describeDirective(directive, uidHex),
            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        )
    }

    fun simulateTagPayload(uidHex: String, payloadText: String): NfcTagEvent {
        val cleanPayload = payloadText.trim()
        val records = if (cleanPayload.isNotEmpty()) listOf(cleanPayload) else emptyList()
        val directive = records.firstNotNullOfOrNull { parseDirective(it) }
        return NfcTagEvent(
            tagUidHex = uidHex.trim().ifBlank { "SIM:04:A1:2B:9C" },
            techList = listOf("Ndef", "IsoDep"),
            ndefRecords = records,
            parsedActionSummary = describeDirective(directive, uidHex.ifBlank { "SIM:04:A1:2B:9C" }),
            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        )
    }

    fun decodeNdefMessage(msg: NdefMessage): List<String> = msg.records.mapNotNull { rec ->
        when (rec.tnf) {
            NdefRecord.TNF_WELL_KNOWN -> {
                when {
                    rec.type.contentEquals(NdefRecord.RTD_TEXT) && rec.payload.size > 1 -> {
                        val status = rec.payload[0].toInt()
                        val langLen = status and 0x3F
                        val charset = if ((status and 0x80) == 0) StandardCharsets.UTF_8 else StandardCharsets.UTF_16
                        if (1 + langLen <= rec.payload.size) {
                            String(rec.payload, 1 + langLen, rec.payload.size - 1 - langLen, charset).trim()
                        } else null
                    }
                    rec.type.contentEquals(NdefRecord.RTD_URI) -> {
                        runCatching { rec.toUri()?.toString() }.getOrNull()
                            ?: decodeUriPrefix(rec.payload)
                    }
                    else -> String(rec.payload, StandardCharsets.UTF_8).trim().takeIf { it.isNotEmpty() }
                }
            }
            NdefRecord.TNF_ABSOLUTE_URI -> String(rec.payload, StandardCharsets.UTF_8).trim()
            NdefRecord.TNF_MIME_MEDIA, NdefRecord.TNF_EXTERNAL_TYPE ->
                String(rec.payload, StandardCharsets.UTF_8).trim().takeIf { it.isNotEmpty() }
            else -> null
        }
    }

    fun parseDirective(raw: String): ParsedNfcDirective? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        return when {
            t.startsWith("server-commander://", ignoreCase = true) ||
                (t.startsWith("{") && t.contains("\"host\"") && t.contains("\"port\"")) ->
                ParsedNfcDirective.OnboardingUri(t)
            t.startsWith("playbook:", ignoreCase = true) ->
                ParsedNfcDirective.RunPlaybook(t.substringAfter(':').trim())
            t.startsWith("script:", ignoreCase = true) ->
                ParsedNfcDirective.StageScript(t.substringAfter(':').trim())
            t.startsWith("swarm:", ignoreCase = true) ->
                ParsedNfcDirective.LaunchSwarm(t.substringAfter(':').trim())
            t.startsWith("backup:", ignoreCase = true) ->
                ParsedNfcDirective.TriggerBackups(t.substringAfter(':').trim())
            else -> ParsedNfcDirective.RawNote(t)
        }
    }

    private fun describeDirective(directive: ParsedNfcDirective?, uidHex: String): String = when (directive) {
        is ParsedNfcDirective.RunPlaybook -> "Playbook trigger: ${directive.playbookId}"
        is ParsedNfcDirective.StageScript -> "Script trigger: ${directive.scriptIdOrCommand}"
        is ParsedNfcDirective.LaunchSwarm -> "Swarm goal: ${directive.goal}"
        is ParsedNfcDirective.OnboardingUri -> "Host onboarding payload (${directive.rawPayload.take(36)}...)"
        is ParsedNfcDirective.TriggerBackups -> "Backup trigger (${directive.labelFilter.ifBlank { "all" }})"
        is ParsedNfcDirective.RawNote -> "NDEF note: ${directive.text.take(64)}"
        null -> "Tag UID $uidHex (no NDEF directive; match via Trigger Rule UID)"
    }

    private fun decodeUriPrefix(payload: ByteArray): String? {
        if (payload.isEmpty()) return null
        val prefixes = arrayOf(
            "", "http://www.", "https://www.", "http://", "https://", "tel:", "mailto:",
            "ftp://anonymous:anonymous@", "ftp://ftp.", "ftps://", "sftp://", "smb://",
            "nfs://", "ftp://", "dav://", "news:", "telnet://", "imap:", "rtsp://", "urn:",
            "pop:", "sip:", "sips:", "tftp:", "btspp://", "btl2cap://", "btgoep://",
            "tcpobex://", "irdaobex://", "file://", "urn:epc:id:", "urn:epc:tag:",
            "urn:epc:pat:", "urn:epc:raw:", "urn:epc:", "urn:nfc:"
        )
        val idx = payload[0].toInt() and 0xFF
        val prefix = prefixes.getOrElse(idx) { "" }
        return prefix + String(payload, 1, payload.size - 1, StandardCharsets.UTF_8)
    }
}

object TriggerRuleMatcher {

    fun findMatches(
        rules: List<AutomationTriggerRule>,
        kind: AutomationTriggerKind,
        signalDetail: String
    ): List<AutomationTriggerRule> {
        val needle = signalDetail.trim().lowercase()
        return rules.filter { rule ->
            if (!rule.enabled || rule.triggerKind != kind) return@filter false
            val filter = rule.matchFilter.trim().lowercase()
            filter.isEmpty() || needle.contains(filter)
        }
    }
}

/**
 * Predicts the highest-leverage automation playbooks, scripts, or swarm audits from live
 * network, USB, Bluetooth, NFC, pending-approval, drift, and backup telemetry.
 */
object PredictiveAutomationEngine {

    fun computeRecommendations(
        snapshot: HardwareConnectionSnapshot,
        pendingApprovals: Int,
        isLiveConnected: Boolean,
        enabledBackupTargets: Int,
        staleBackupDue: Boolean,
        driftDetectedCount: Int
    ): List<PredictiveRecommendation> = buildList {
        if (driftDetectedCount > 0) {
            add(
                PredictiveRecommendation(
                    id = "pred_drift_triage",
                    title = "Investigate Host Posture Drift",
                    reason = "$driftDetectedCount baseline drift mismatch(es) detected vs saved snapshot.",
                    confidencePercent = 96,
                    triggerSignal = "Baseline Diff",
                    suggestedActionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                    targetIdOrPayload = "pred_posture_drift_auto"
                )
            )
        }

        if (pendingApprovals > 0) {
            add(
                PredictiveRecommendation(
                    id = "pred_approval_critic",
                    title = "Run Governance Pre-Flight & Critic Audit",
                    reason = "$pendingApprovals pending command approval(s) queued on host.",
                    confidencePercent = 94,
                    triggerSignal = "$pendingApprovals Pending Job(s)",
                    suggestedActionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                    targetIdOrPayload = "sc_gov_preflight"
                )
            )
        }

        val hasUsbDrive = snapshot.usbDevices.any { it.isStorage } || snapshot.storageVolumes.any { it.isRemovable }
        if (hasUsbDrive) {
            add(
                PredictiveRecommendation(
                    id = "pred_usb_sync",
                    title = "External Drive Encrypted Sync & Checksum",
                    reason = "Removable storage/USB drive attached (${snapshot.storageVolumes.count { it.isRemovable }} vol, ${snapshot.usbDevices.size} USB).",
                    confidencePercent = 92,
                    triggerSignal = "USB Storage Attached",
                    suggestedActionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                    targetIdOrPayload = "sc_usb_encrypted_sync"
                )
            )
        }

        if (snapshot.bluetooth.bondedDevices.any { it.isConnectedHint } || snapshot.bluetooth.bleDiscoveredDevices.isNotEmpty()) {
            val activeBt = snapshot.bluetooth.bondedDevices.firstOrNull { it.isConnectedHint }?.name
                ?: snapshot.bluetooth.bleDiscoveredDevices.firstOrNull()?.name
                ?: "Bluetooth Device"
            add(
                PredictiveRecommendation(
                    id = "pred_bt_security",
                    title = "Bluetooth Radio & BLE Peripheral Audit",
                    reason = "Active Bluetooth link detected ($activeBt · ${snapshot.bluetooth.bondedDevices.size} bonded).",
                    confidencePercent = 88,
                    triggerSignal = "BT Active",
                    suggestedActionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                    targetIdOrPayload = "sc_bt_device_audit"
                )
            )
        }

        if (snapshot.nfc.lastTag != null) {
            add(
                PredictiveRecommendation(
                    id = "pred_nfc_tag",
                    title = "Verify NFC Tag & Dispatch Signed Check",
                    reason = "Last NFC tap: ${snapshot.nfc.lastTag.tagUidHex} (${snapshot.nfc.lastTag.parsedActionSummary.take(48)}).",
                    confidencePercent = 90,
                    triggerSignal = "NFC Tap",
                    suggestedActionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                    targetIdOrPayload = "sc_nfc_tag_dispatch"
                )
            )
        }

        if (snapshot.network.hasVpn && isLiveConnected) {
            add(
                PredictiveRecommendation(
                    id = "pred_tailscale_zerotrust",
                    title = "Predictive Zero-Trust Exposure Sweep",
                    reason = "Tailscale/VPN active (${snapshot.network.tailscaleIp ?: "tunnel"}) and Server Commander live.",
                    confidencePercent = 84,
                    triggerSignal = "Tailnet Live",
                    suggestedActionKind = AutomationTriggerAction.RUN_PLAYBOOK,
                    targetIdOrPayload = "sc_ts_acl_audit"
                )
            )
        }

        if (staleBackupDue && enabledBackupTargets > 0) {
            add(
                PredictiveRecommendation(
                    id = "pred_backup_due",
                    title = "Run Encrypted Multi-Target Backup Now",
                    reason = "$enabledBackupTargets backup target(s) configured and latest snapshot is missing or stale.",
                    confidencePercent = 89,
                    triggerSignal = "Backup Due",
                    suggestedActionKind = AutomationTriggerAction.RUN_BACKUPS,
                    targetIdOrPayload = ""
                )
            )
        }

        if (isEmpty()) {
            add(
                PredictiveRecommendation(
                    id = "pred_default_swarm",
                    title = "Launch Parallel Pre-Flight Security Swarm",
                    reason = "Run concurrent AppSec, Host Health, and Supply-Chain specialist agents proactively.",
                    confidencePercent = 78,
                    triggerSignal = "Standby Baseline",
                    suggestedActionKind = AutomationTriggerAction.LAUNCH_SWARM,
                    targetIdOrPayload = "Proactive security, backup & hardware posture verification"
                )
            )
        }
    }.sortedByDescending { it.confidencePercent }
}
