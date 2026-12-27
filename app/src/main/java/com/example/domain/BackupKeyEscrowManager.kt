package com.example.domain

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

data class RecoveryKitBundle(
    val envelopeJson: String,
    val checksumCode: String,
    val createdAtEpochMs: Long,
    val verificationAnchor: String
)

data class RecoveredKeyMaterial(
    val backupSecret: String,
    val verificationAnchor: String,
    val createdAtEpochMs: Long,
    val checksumCode: String
)

/**
 * Multi-device encrypted backup key escrow using PBKDF2-HMAC-SHA256 + AES-256-GCM
 * (via [BackupEncryptionHelper]). Wraps backup encryption key material inside a portable
 * recovery kit JSON envelope protected by a user-memorized recovery passphrase and tagged
 * with a short human-readable checksum (e.g. `A1B2-C3D4`) for offline verification.
 */
object BackupKeyEscrowManager {

    const val ESCROW_SCHEMA = "android-automation.key-escrow.v1"
    private const val MIN_RECOVERY_PASSPHRASE_LENGTH = 8

    fun generateBackupMasterSecret(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val rng = SecureRandom()
        return buildString {
            repeat(32) { idx ->
                if (idx > 0 && idx % 8 == 0) append('-')
                append(alphabet[rng.nextInt(alphabet.length)])
            }
        }
    }

    fun formatChecksum(sha256Hex: String): String {
        val clean = sha256Hex.uppercase(Locale.US).filter { it in '0'..'9' || it in 'A'..'F' }
        val head = clean.padEnd(8, '0').take(8)
        return "${head.substring(0, 4)}-${head.substring(4, 8)}"
    }

    fun createRecoveryKit(
        secretToEscrow: String,
        escrowPassphrase: String,
        verificationAnchor: String = ""
    ): Result<RecoveryKitBundle> = runCatching {
        val cleanSecret = secretToEscrow.trim()
        require(cleanSecret.isNotEmpty()) { "Backup secret to escrow cannot be empty." }
        require(escrowPassphrase.length >= MIN_RECOVERY_PASSPHRASE_LENGTH) {
            "Recovery passphrase must be at least $MIN_RECOVERY_PASSPHRASE_LENGTH characters."
        }
        val now = System.currentTimeMillis()
        val inner = JSONObject().apply {
            put("backupSecret", cleanSecret)
            put("verificationAnchor", verificationAnchor.trim().take(120))
            put("createdAtEpochMs", now)
        }.toString().toByteArray(Charsets.UTF_8)

        val encryptedBytes = BackupEncryptionHelper.encryptWithPassphrase(inner, escrowPassphrase)
        val encryptedStr = encryptedBytes.toString(Charsets.UTF_8)
        val encryptedObj = JSONObject(encryptedStr)
        val checksum = formatChecksum(CryptoSecurityHelper.sha256Hex(encryptedObj.getString("ciphertextB64")))

        val kit = JSONObject().apply {
            put("schema", ESCROW_SCHEMA)
            put("createdAtEpochMs", now)
            put("checksumCode", checksum)
            put("verificationAnchor", verificationAnchor.trim().take(120))
            put("envelope", encryptedObj)
        }
        RecoveryKitBundle(
            envelopeJson = kit.toString(2),
            checksumCode = checksum,
            createdAtEpochMs = now,
            verificationAnchor = verificationAnchor.trim().take(120)
        )
    }

    fun verifyAndRecoverKit(
        envelopeJson: String,
        escrowPassphrase: String
    ): Result<RecoveredKeyMaterial> = runCatching {
        val kit = JSONObject(envelopeJson.trim())
        require(kit.optString("schema") == ESCROW_SCHEMA) {
            "Unrecognized recovery kit schema."
        }
        val claimedChecksum = kit.getString("checksumCode").uppercase(Locale.US)
        val encryptedObj = kit.getJSONObject("envelope")
        val computedChecksum = formatChecksum(CryptoSecurityHelper.sha256Hex(encryptedObj.getString("ciphertextB64")))
        require(claimedChecksum == computedChecksum) {
            "Recovery kit checksum mismatch ($claimedChecksum vs $computedChecksum). Kit may be corrupted or altered."
        }
        val plainBytes = BackupEncryptionHelper.decryptWithPassphrase(
            encryptedObj.toString().toByteArray(Charsets.UTF_8),
            escrowPassphrase
        ).getOrThrow()

        val inner = JSONObject(plainBytes.toString(Charsets.UTF_8))
        RecoveredKeyMaterial(
            backupSecret = inner.getString("backupSecret"),
            verificationAnchor = inner.optString("verificationAnchor", kit.optString("verificationAnchor")),
            createdAtEpochMs = inner.optLong("createdAtEpochMs", kit.optLong("createdAtEpochMs", 0L)),
            checksumCode = computedChecksum
        )
    }
}
