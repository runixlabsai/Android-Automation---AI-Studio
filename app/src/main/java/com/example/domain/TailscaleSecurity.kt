package com.example.domain

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Port of serverModules/tailscale.js, serverModules/terminalControl.js,
 * serverModules/workspace.js, and mcp/tools.mjs security rules.
 */
object TailscaleSecurity {

    val SAFE_AUTOMATIC_COMMANDS: Set<String> = setOf(
        "pwd",
        "ls",
        "ls -la",
        "git status --short --branch",
        "git branch --show-current",
        "git log -5 --oneline",
        "node --version",
        "npm --version"
    )

    private val HIGH_RISK_PATTERN = Regex(
        """(^|[;&|\s])(rm\s+(?:-[^\s]*r[^\s]*|--recursive(?:=|\s|$))|mkfs(?:\.|\s)|dd\s+if=|shutdown|reboot|poweroff|su(?:\s|$)|chmod\s+-R|chown\s+-R|git\s+(?:reset\s+--hard|clean\s+-[a-z]*f)|find\s+[^\n]*-delete)(?=$|[;&|\s])""",
        RegexOption.IGNORE_CASE
    )

    private val PIPE_TO_SHELL_PATTERN = Regex(
        """(?:curl|wget)[^\n]*\|\s*(?:bash|sh)""",
        RegexOption.IGNORE_CASE
    )

    private val BLOCKED_SEGMENTS = setOf(".git", "node_modules", "state")

    private val BLOCKED_NAMES = Regex(
        """^(?:config\.json|\.env(?:\..*)?|.*(?:secret|credential|token|private[-_]?key).*)$""",
        RegexOption.IGNORE_CASE
    )

    const val MAX_COMMAND_LENGTH = 8000
    const val MAX_STATUS_FILE_BYTES = 2_000_000L
    const val MAX_WORKSPACE_FILE_BYTES = 2 * 1024 * 1024

    fun isTailscaleIPv4(value: String): Boolean {
        val parts = value.trim().split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 100 && octets[1] in 64..127
    }

    fun isLoopbackHost(value: String): Boolean {
        val normalized = value.trim().lowercase()
        return normalized == "127.0.0.1" || normalized == "localhost"
    }

    private val MAGIC_DNS_PATTERN = Regex(
        """^(?=.{8,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+ts\.net\.?$""",
        RegexOption.IGNORE_CASE
    )

    fun isTailscaleMagicDns(value: String): Boolean {
        val normalized = value.trim().lowercase().removeSuffix(".")
        if (normalized.isEmpty() || normalized.contains("..")) return false
        return MAGIC_DNS_PATTERN.matches(normalized)
    }

    fun isAllowedServerHost(value: String): Boolean =
        isTailscaleIPv4(value) || isLoopbackHost(value) || isTailscaleMagicDns(value)

    fun isValidPort(port: Int): Boolean = port in 1024..65535

    /**
     * Extracts bare host and optional port if a user pastes a full URL like http://100.64.1.2:3000.
     */
    fun normalizeHostInput(raw: String): Pair<String, Int?> {
        var cleaned = raw.trim()
        cleaned = cleaned.removePrefix("http://").removePrefix("https://")
        cleaned = cleaned.substringBefore('/').substringBefore('?').substringBefore('#')
        val colonIdx = cleaned.lastIndexOf(':')
        return if (colonIdx > 0 && cleaned.substring(colonIdx + 1).all { it.isDigit() }) {
            val host = cleaned.substring(0, colonIdx).trim()
            val port = cleaned.substring(colonIdx + 1).toIntOrNull()
            host to port
        } else {
            cleaned to null
        }
    }

    /**
     * Reads up to maxBytes from an InputStream without buffering an unbounded file into memory.
     */
    fun readBoundedBytes(stream: InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("File too large (exceeds ${maxBytes / 1000} KB limit).")
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    /**
     * Real Android interface scan matching tailscale.js networkInterfaces() check.
     */
    fun detectLocalTailscaleIPv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val isUp = runCatching { iface.isUp }.getOrDefault(true)
                if (!isUp) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (isTailscaleIPv4(host)) return host
                    }
                }
            }
            null
        }.getOrNull()
    }

    fun isHighRiskCommand(command: String): Boolean =
        HIGH_RISK_PATTERN.containsMatchIn(command) || PIPE_TO_SHELL_PATTERN.containsMatchIn(command)

    fun isAutomaticSafeCommand(command: String, mode: String = "isolated"): Boolean =
        mode == "isolated" && command.trim() in SAFE_AUTOMATIC_COMMANDS

    fun requiredApprovalPhrase(highRisk: Boolean): String =
        if (highRisk) "APPROVE HIGH RISK" else "APPROVE"

    /**
     * Mirrors workspace.js + mcp/tools.mjs read-only path policy.
     * Returns null when valid, or a descriptive error message when rejected.
     */
    fun validateRelativeWorkspacePath(rawPath: String, allowCurrentDir: Boolean = false): String? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return "filePath must be a non-empty relative path."
        if (trimmed.contains('\u0000')) return "filePath contains an invalid null byte."
        if (trimmed.startsWith("/") || trimmed.startsWith("\\") || Regex("^[a-zA-Z]:").containsMatchIn(trimmed)) {
            return "Absolute paths are not allowed. Use a path relative to the workspace."
        }
        val segments = trimmed.split('/', '\\').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty()) {
            return if (allowCurrentDir) null else "Specify a file path, not the workspace root directory."
        }
        if (segments.any { it == ".." }) {
            return "Path escapes the configured workspace."
        }
        if (segments.any { it in BLOCKED_SEGMENTS }) {
            return "Path segment is restricted by the security policy (.git, node_modules, state)."
        }
        if (segments.any { BLOCKED_NAMES.matches(it) }) {
            return "Secret-like filenames (config.json, .env, *token*, *secret*, *key*) are blocked."
        }
        return null
    }
}
