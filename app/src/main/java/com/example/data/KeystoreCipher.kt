package com.example.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive local tokens using Android Keystore AES-256-GCM.
 * Stored format: "enc:v1:<base64(iv)>:<base64(ciphertext)>".
 * Never falls back to storing plaintext.
 */
object KeystoreCipher {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "android_automation_ai_studio_token_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var jvmEphemeralTestKey: SecretKey? = null
    private val keyLock = Any()

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val key = try {
            getOrCreateKey(forceRecreate = false)
        } catch (_: Exception) {
            getOrCreateKey(forceRecreate = true)
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$PREFIX$ivB64:$ctB64"
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!isEncrypted(stored)) return stored
        return runCatching {
            val parts = stored.removePrefix(PREFIX).split(':')
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(forceRecreate = false), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        }.getOrElse { "" }
    }

    private fun hasAndroidKeyStore(): Boolean =
        runCatching { KeyStore.getInstance(KEYSTORE_PROVIDER) }.isSuccess

    private fun getOrCreateKey(forceRecreate: Boolean): SecretKey = synchronized(keyLock) {
        if (!hasAndroidKeyStore()) {
            val existingTestKey = if (!forceRecreate) jvmEphemeralTestKey else null
            if (existingTestKey != null) return@synchronized existingTestKey
            val generated = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            jvmEphemeralTestKey = generated
            return@synchronized generated
        }

        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (forceRecreate && keyStore.containsAlias(KEY_ALIAS)) {
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
        }
        val existing = if (!forceRecreate) keyStore.getKey(KEY_ALIAS, null) as? SecretKey else null
        if (existing != null) return@synchronized existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        return@synchronized KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).apply {
            init(spec)
        }.generateKey()
    }
}
