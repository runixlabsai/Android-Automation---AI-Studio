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
 * Caches the [SecretKey] handle in memory to avoid repeated Keystore Binder IPC overhead.
 * Stored format: "enc:v1:<base64(iv)>:<base64(ciphertext)>".
 */
object KeystoreCipher {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "android_automation_ai_studio_token_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc:v1:"
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var cachedKey: SecretKey? = null
    @Volatile
    private var cachedAndroidKeyStorePresent: Boolean? = null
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

    /**
     * Decrypts a stored secret. When [allowLegacyPlaintext] is false, unprefixed plaintext
     * values are rejected (returns empty string) to fail closed against tampered storage.
     */
    fun decrypt(stored: String, allowLegacyPlaintext: Boolean = true): String {
        if (stored.isEmpty()) return ""
        if (!isEncrypted(stored)) return if (allowLegacyPlaintext) stored else ""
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

    internal fun clearKeyCacheForTest() = synchronized(keyLock) {
        cachedKey = null
        cachedAndroidKeyStorePresent = null
    }

    private fun hasAndroidKeyStore(): Boolean {
        cachedAndroidKeyStorePresent?.let { return it }
        val present = runCatching { KeyStore.getInstance(KEYSTORE_PROVIDER) }.isSuccess
        cachedAndroidKeyStorePresent = present
        return present
    }

    private fun getOrCreateKey(forceRecreate: Boolean): SecretKey {
        if (!forceRecreate) {
            cachedKey?.let { return it }
        }
        return synchronized(keyLock) {
            if (!forceRecreate) {
                cachedKey?.let { return@synchronized it }
            }
            if (!hasAndroidKeyStore()) {
                val generated = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                cachedKey = generated
                return@synchronized generated
            }

            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (forceRecreate && keyStore.containsAlias(KEY_ALIAS)) {
                runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            }
            val existing = if (!forceRecreate) keyStore.getKey(KEY_ALIAS, null) as? SecretKey else null
            if (existing != null) {
                cachedKey = existing
                return@synchronized existing
            }

            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()

            val created = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).apply {
                init(spec)
            }.generateKey()
            cachedKey = created
            created
        }
    }
}
