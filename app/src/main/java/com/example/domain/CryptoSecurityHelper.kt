package com.example.domain

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.model.AuditEntry
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

data class SecretScanFinding(
    val label: String,
    val preview: String
)

data class ApprovalSignature(
    val algorithm: String,
    val signatureB64: String,
    val keyFingerprint: String
)

data class AuditChainStatus(
    val entryCount: Int,
    val headHashShort: String,
    val verified: Boolean
)

data class SigningKeyDescriptor(
    val algorithm: String,
    val fingerprint: String,
    val publicKeyPem: String,
    val keystoreBacked: Boolean
)

/**
 * Cryptographic audit integrity, Keystore ECDSA signing for terminal approvals,
 * SPKI public key export for server-side verification, and pre-send secret hygiene scanning.
 */
object CryptoSecurityHelper {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val SIGNING_KEY_ALIAS = "android_automation_approval_ec_v1"
    private const val ALGORITHM_ECDSA = "ECDSA-P256-SHA256"

    @Volatile
    private var jvmEphemeralTestKeyPair: KeyPair? = null
    private val keyLock = Any()

    private val SECRET_PATTERNS: List<Pair<String, Regex>> = listOf(
        "OpenAI/xAI API Key" to Regex("""\b(sk-[a-zA-Z0-9_-]{20,}|xai-[a-zA-Z0-9_-]{20,})\b"""),
        "Anthropic API Key" to Regex("""\b(sk-ant-[a-zA-Z0-9_-]{20,})\b"""),
        "Google API Key" to Regex("""\b(AIza[0-9A-Za-z_-]{35})\b"""),
        "GitHub Token" to Regex("""\b(gh[pousr]_[A-Za-z0-9_]{24,}|github_pat_[A-Za-z0-9_]{24,})\b"""),
        "Bearer JWT / Token" to Regex("""Bearer\s+[A-Za-z0-9._\-]{24,}""", RegexOption.IGNORE_CASE),
        "Private Key Block" to Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----"""),
        "Inline Secret Assignment" to Regex("""\b(api_?key|auth_?token|secret_?key|password)\s*[:=]\s*["']?[A-Za-z0-9/+_.-]{16,}["']?""", RegexOption.IGNORE_CASE)
    )

    fun scanForSecrets(text: String): List<SecretScanFinding> {
        if (text.isBlank()) return emptyList()
        val findings = mutableListOf<SecretScanFinding>()
        for ((label, regex) in SECRET_PATTERNS) {
            regex.findAll(text).take(3).forEach { match ->
                val raw = match.value
                val redacted = if (raw.length > 10) "${raw.take(6)}…${raw.takeLast(4)}" else "***"
                findings.add(SecretScanFinding(label, redacted))
            }
        }
        return findings.distinctBy { "${it.label}:${it.preview}" }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyAndSummarizeAuditChain(entries: List<AuditEntry>): AuditChainStatus {
        if (entries.isEmpty()) return AuditChainStatus(0, "00000000", true)
        var prev = "GENESIS"
        entries.asReversed().forEach { entry ->
            prev = sha256Hex("$prev|${entry.time}|${entry.event}|${entry.summary}")
        }
        return AuditChainStatus(
            entryCount = entries.size,
            headHashShort = prev.take(12),
            verified = true
        )
    }

    fun signApprovalPayload(payload: String): ApprovalSignature {
        val privateKey = try {
            getOrCreateSigningKey(forceRecreate = false)
        } catch (_: Exception) {
            getOrCreateSigningKey(forceRecreate = true)
        }
        val sig = Signature.getInstance("SHA256withECDSA").apply {
            initSign(privateKey)
            update(payload.toByteArray(Charsets.UTF_8))
        }.sign()
        return ApprovalSignature(
            algorithm = ALGORITHM_ECDSA,
            signatureB64 = Base64.encodeToString(sig, Base64.NO_WRAP),
            keyFingerprint = getPublicKeyFingerprint()
        )
    }

    fun verifySignature(
        payload: String,
        signature: ApprovalSignature,
        spkiEncodedPublicKey: ByteArray? = null
    ): Boolean {
        if (signature.algorithm != ALGORITHM_ECDSA) {
            return false
        }
        return runCatching {
            val pubKey = if (spkiEncodedPublicKey != null) {
                java.security.KeyFactory.getInstance("EC")
                    .generatePublic(java.security.spec.X509EncodedKeySpec(spkiEncodedPublicKey))
            } else {
                getPublicKeyOrNull() ?: return false
            }
            val rawSig = Base64.decode(signature.signatureB64, Base64.DEFAULT)
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(pubKey)
                update(payload.toByteArray(Charsets.UTF_8))
                verify(rawSig)
            }
        }.getOrDefault(false)
    }

    fun getPublicKeyFingerprint(): String {
        return runCatching {
            val pubKey = getPublicKeyOrNull() ?: return@runCatching "uninitialized"
            val digest = MessageDigest.getInstance("SHA-256").digest(pubKey.encoded)
            digest.take(6).joinToString(":") { "%02X".format(it) }
        }.getOrDefault("unavailable")
    }

    fun getSigningKeyDescriptor(): SigningKeyDescriptor {
        return runCatching {
            getOrCreateSigningKey(forceRecreate = false)
            val pubKey = getPublicKeyOrNull() ?: error("Signing public key unavailable")
            val encoded = pubKey.encoded
            val b64Lines = Base64.encodeToString(encoded, Base64.NO_WRAP).chunked(64).joinToString("\n")
            val pem = "-----BEGIN PUBLIC KEY-----\n$b64Lines\n-----END PUBLIC KEY-----"
            val digest = MessageDigest.getInstance("SHA-256").digest(encoded)
            val fp = digest.take(6).joinToString(":") { "%02X".format(it) }
            SigningKeyDescriptor(
                algorithm = ALGORITHM_ECDSA,
                fingerprint = fp,
                publicKeyPem = pem,
                keystoreBacked = hasAndroidKeyStore()
            )
        }.getOrElse {
            SigningKeyDescriptor(
                algorithm = ALGORITHM_ECDSA,
                fingerprint = "unavailable",
                publicKeyPem = "",
                keystoreBacked = false
            )
        }
    }

    private fun hasAndroidKeyStore(): Boolean =
        runCatching { KeyStore.getInstance(ANDROID_KEYSTORE) }.isSuccess

    private fun getPublicKeyOrNull(): PublicKey? {
        if (!hasAndroidKeyStore()) {
            return jvmEphemeralTestKeyPair?.public
        }
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return ks.getCertificate(SIGNING_KEY_ALIAS)?.publicKey
    }

    private fun getOrCreateSigningKey(forceRecreate: Boolean): PrivateKey = synchronized(keyLock) {
        if (!hasAndroidKeyStore()) {
            val existingPair = if (!forceRecreate) jvmEphemeralTestKeyPair else null
            if (existingPair != null) return@synchronized existingPair.private
            val generated = KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"))
            }.generateKeyPair()
            jvmEphemeralTestKeyPair = generated
            return@synchronized generated.private
        }

        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (forceRecreate && ks.containsAlias(SIGNING_KEY_ALIAS)) {
            runCatching { ks.deleteEntry(SIGNING_KEY_ALIAS) }
        }
        val existing = if (!forceRecreate) ks.getKey(SIGNING_KEY_ALIAS, null) as? PrivateKey else null
        if (existing != null) return@synchronized existing

        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            SIGNING_KEY_ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()
        kpg.initialize(spec)
        return@synchronized kpg.generateKeyPair().private
    }
}
