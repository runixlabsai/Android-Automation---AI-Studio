package com.example.domain

import android.app.Activity
import android.content.Context
import android.security.KeyChain
import android.security.KeyChainAliasCallback
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.KeyManager
import javax.net.ssl.X509ExtendedKeyManager

/**
 * Android KeyChain-backed mutual TLS (mTLS) helper.
 * Allows operators to bind a hardware-backed or imported PKCS#12 client certificate alias
 * to Server Commander HTTPS connections without storing raw private keys in SharedPreferences.
 */
object ClientCertificateHelper {

    private val cachedKeyManagers = ConcurrentHashMap<String, KeyManager>()

    /**
     * Opens the system Android KeyChain picker so the user can authorize a client certificate alias
     * for [host]:[port].
     */
    fun chooseClientCertificate(
        activity: Activity,
        host: String,
        port: Int,
        preselectedAlias: String? = null,
        onSelected: (alias: String?) -> Unit
    ) {
        runCatching {
            KeyChain.choosePrivateKeyAlias(
                activity,
                KeyChainAliasCallback { alias -> onSelected(alias) },
                arrayOf("RSA", "EC"),
                null,
                host.ifBlank { null },
                if (port in 1..65535) port else -1,
                preselectedAlias?.ifBlank { null }
            )
        }.onFailure {
            onSelected(null)
        }
    }

    /**
     * Resolves an [X509ExtendedKeyManager] backed by the authorized KeyChain alias.
     * Must be called off the main thread when KeyChain IPC runs.
     */
    fun loadKeyManager(context: Context, alias: String): Result<KeyManager> = runCatching {
        val cleanAlias = alias.trim()
        require(cleanAlias.isNotEmpty()) { "Client certificate alias is empty." }
        cachedKeyManagers[cleanAlias]?.let { return@runCatching it }
        val appCtx = context.applicationContext
        val chain: Array<X509Certificate> = KeyChain.getCertificateChain(appCtx, cleanAlias)
            ?: error("No certificate chain found for alias '$cleanAlias'.")
        val privateKey: PrivateKey = KeyChain.getPrivateKey(appCtx, cleanAlias)
            ?: error("Private key unavailable for alias '$cleanAlias'. Re-select it in Server Settings.")
        val km = SingleAliasKeyManager(cleanAlias, chain, privateKey)
        cachedKeyManagers[cleanAlias] = km
        km
    }

    fun clearCache(alias: String? = null) {
        if (alias.isNullOrBlank()) {
            cachedKeyManagers.clear()
        } else {
            cachedKeyManagers.remove(alias.trim())
        }
    }

    private class SingleAliasKeyManager(
        private val alias: String,
        private val chain: Array<X509Certificate>,
        private val privateKey: PrivateKey
    ) : X509ExtendedKeyManager() {
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> =
            arrayOf(alias)

        override fun chooseClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String = alias

        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null

        override fun chooseServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            socket: Socket?
        ): String? = null

        override fun getCertificateChain(requestedAlias: String?): Array<X509Certificate>? =
            if (requestedAlias == alias) chain else null

        override fun getPrivateKey(requestedAlias: String?): PrivateKey? =
            if (requestedAlias == alias) privateKey else null
    }
}
