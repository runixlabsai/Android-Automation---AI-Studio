package com.example.domain

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-based portable AES-256-GCM encryption for backup archives using PBKDF2 key derivation.
 * Safe for external USB drives and cloud sync folders without exposing device Keystore keys.
 */
object BackupEncryptionHelper {
    const val ENCRYPTED_SCHEMA = "android-automation.encrypted-backup.v1"
    const val SIGNED_SCHEMA = "android-automation.signed-backup.v1"
    private const val PBKDF2_SHA256 = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_SHA1 = "PBKDF2WithHmacSHA1"
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    class PassphraseRequiredException(message: String) : IllegalStateException(message)
    class BackupTamperedException(message: String) : SecurityException(message)

    fun isEncryptedEnvelope(rawBytes: ByteArray): Boolean {
        val text = runCatching { rawBytes.toString(Charsets.UTF_8).trimStart() }.getOrNull() ?: return false
        if (!text.startsWith("{")) return false
        return runCatching {
            JSONObject(text).optString("schema") == ENCRYPTED_SCHEMA
        }.getOrDefault(false)
    }

    fun isSignedEnvelope(rawBytes: ByteArray): Boolean {
        val text = runCatching { rawBytes.toString(Charsets.UTF_8).trimStart() }.getOrNull() ?: return false
        if (!text.startsWith("{")) return false
        return runCatching {
            JSONObject(text).optString("schema") == SIGNED_SCHEMA
        }.getOrDefault(false)
    }

    /**
     * Wraps a backup payload (plain JSON or ZLIB bytes) inside a signed JSON envelope containing
     * its SHA-256 digest and an ECDSA-P256-SHA256 signature from the device Keystore key.
     */
    fun signBackupEnvelope(payloadBytes: ByteArray): ByteArray {
        val digestHex = CryptoSecurityHelper.sha256Hex(Base64.encodeToString(payloadBytes, Base64.NO_WRAP))
        val sig = CryptoSecurityHelper.signApprovalPayload(digestHex)
        val envelope = JSONObject().apply {
            put("schema", SIGNED_SCHEMA)
            put("algorithm", sig.algorithm)
            put("keyFingerprint", sig.keyFingerprint)
            put("signedAtEpochMs", System.currentTimeMillis())
            put("sha256", digestHex)
            put("signatureB64", sig.signatureB64)
            put("payloadB64", Base64.encodeToString(payloadBytes, Base64.NO_WRAP))
        }
        return envelope.toString(2).toByteArray(Charsets.UTF_8)
    }

    /**
     * Verifies the digest and ECDSA signature of a signed backup envelope and returns the inner bytes.
     * Rejects tampered payloads or invalid signatures with [BackupTamperedException].
     */
    fun verifyAndUnwrapSignedEnvelope(
        envelopeBytes: ByteArray,
        spkiEncodedPublicKey: ByteArray? = null
    ): Result<ByteArray> = runCatching {
        val root = JSONObject(envelopeBytes.toString(Charsets.UTF_8))
        if (root.optString("schema") != SIGNED_SCHEMA) {
            throw BackupTamperedException("Unrecognized signed backup envelope schema.")
        }
        val payloadB64 = root.getString("payloadB64")
        val claimedSha256 = root.getString("sha256")
        val computedSha256 = CryptoSecurityHelper.sha256Hex(payloadB64)
        if (!claimedSha256.equals(computedSha256, ignoreCase = true)) {
            throw BackupTamperedException("Backup integrity check failed: payload digest mismatch.")
        }
        val sig = ApprovalSignature(
            algorithm = root.getString("algorithm"),
            signatureB64 = root.getString("signatureB64"),
            keyFingerprint = root.optString("keyFingerprint", "")
        )
        if (!CryptoSecurityHelper.verifySignature(computedSha256, sig, spkiEncodedPublicKey)) {
            throw BackupTamperedException("Backup signature verification failed: archive may be tampered or from an untrusted key.")
        }
        Base64.decode(payloadB64, Base64.NO_WRAP)
    }

    fun encryptWithPassphrase(plainBytes: ByteArray, passphrase: String): ByteArray {
        val cleanPass = passphrase.toCharArray()
        require(cleanPass.isNotEmpty()) { "Backup encryption passphrase cannot be empty." }

        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val (kdfAlg, keyBytes) = deriveKeyBytes(cleanPass, salt, ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        }
        val cipherBytes = cipher.doFinal(plainBytes)

        val envelope = JSONObject().apply {
            put("schema", ENCRYPTED_SCHEMA)
            put("kdf", kdfAlg)
            put("iter", ITERATIONS)
            put("saltB64", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("ivB64", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertextB64", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }
        return envelope.toString(2).toByteArray(Charsets.UTF_8)
    }

    fun decryptWithPassphrase(envelopeBytes: ByteArray, passphrase: String): Result<ByteArray> = runCatching {
        if (passphrase.isBlank()) {
            throw PassphraseRequiredException("This backup archive is encrypted. Enter the backup passphrase to restore.")
        }
        val root = JSONObject(envelopeBytes.toString(Charsets.UTF_8))
        require(root.optString("schema") == ENCRYPTED_SCHEMA) {
            "Not a recognized encrypted backup envelope."
        }
        val kdf = root.optString("kdf", PBKDF2_SHA256)
        val iter = root.optInt("iter", ITERATIONS).coerceIn(10_000, 600_000)
        val salt = Base64.decode(root.getString("saltB64"), Base64.NO_WRAP)
        val iv = Base64.decode(root.getString("ivB64"), Base64.NO_WRAP)
        val cipherBytes = Base64.decode(root.getString("ciphertextB64"), Base64.NO_WRAP)

        val factory = SecretKeyFactory.getInstance(kdf)
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iter, KEY_BITS)
        val keyBytes = factory.generateSecret(spec).encoded
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            }
            cipher.doFinal(cipherBytes)
        } catch (_: Exception) {
            throw PassphraseRequiredException("Incorrect passphrase or tampered encrypted backup.")
        }
    }

    private fun deriveKeyBytes(passphrase: CharArray, salt: ByteArray, iter: Int): Pair<String, ByteArray> {
        return runCatching {
            val f = SecretKeyFactory.getInstance(PBKDF2_SHA256)
            PBKDF2_SHA256 to f.generateSecret(PBEKeySpec(passphrase, salt, iter, KEY_BITS)).encoded
        }.getOrElse {
            val f = SecretKeyFactory.getInstance(PBKDF2_SHA1)
            PBKDF2_SHA1 to f.generateSecret(PBEKeySpec(passphrase, salt, iter, KEY_BITS)).encoded
        }
    }
}
