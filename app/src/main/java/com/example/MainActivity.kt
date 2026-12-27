package com.example

import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.NfcManager
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.OmniChatRepository
import com.example.data.configureAppCheck
import com.example.domain.AppShortcutManager
import com.example.domain.NfcAutomationHelper
import com.example.domain.ShortcutLaunchDirective
import com.example.model.NfcTagEvent
import com.example.ui.CommandCenterScreen
import com.example.ui.CommandCenterViewModel
import com.example.ui.OmniChatViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.AndroidAutomationTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

/**
 * Uses FragmentActivity so BiometricPrompt works cleanly across Android versions.
 */
class MainActivity : FragmentActivity() {

    private val pendingIntentNfcTag = mutableStateOf<NfcTagEvent?>(null)
    private val pendingShortcutDirective = mutableStateOf<ShortcutLaunchDirective?>(null)
    private val pendingDeepLinkUri = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        com.example.data.ServerCommanderClient.bindContext(this)
        AppShortcutManager.publishDefaultShortcuts(this)
        dispatchIncomingIntent(intent)

        setContent {
            val commandViewModel: CommandCenterViewModel = viewModel()
            val commandState by commandViewModel.uiState.collectAsStateWithLifecycle()

            val intentTag by pendingIntentNfcTag
            LaunchedEffect(intentTag) {
                intentTag?.let { ev ->
                    commandViewModel.handleNfcTagEvent(ev)
                    pendingIntentNfcTag.value = null
                }
            }

            val shortcutDir by pendingShortcutDirective
            LaunchedEffect(shortcutDir) {
                shortcutDir?.let { dir ->
                    commandViewModel.handleShortcutDirective(dir)
                    pendingShortcutDirective.value = null
                }
            }

            val deepLink by pendingDeepLinkUri
            LaunchedEffect(deepLink) {
                deepLink?.let { uriStr ->
                    commandViewModel.handleDeepLinkUri(uriStr)
                    pendingDeepLinkUri.value = null
                }
            }

            val readerActive = commandState.hardwareSnapshot.nfc.readerModeActive
            DisposableEffect(readerActive) {
                val nfcAdapter = runCatching { getSystemService(NfcManager::class.java)?.defaultAdapter }.getOrNull()
                if (readerActive && nfcAdapter != null && nfcAdapter.isEnabled) {
                    val flags = NfcAdapter.FLAG_READER_NFC_A or
                        NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_NFC_F or
                        NfcAdapter.FLAG_READER_NFC_V
                    val callback = NfcAdapter.ReaderCallback { tag ->
                        val event = NfcAutomationHelper.fromTag(tag)
                        runOnUiThread {
                            commandViewModel.handleNfcTagEvent(event)
                        }
                    }
                    runCatching { nfcAdapter.enableReaderMode(this@MainActivity, callback, flags, null) }
                    onDispose {
                        runCatching { nfcAdapter.disableReaderMode(this@MainActivity) }
                    }
                } else {
                    onDispose {}
                }
            }

            AndroidAutomationTheme(variation = commandState.visualVariation) {
                AppAuthGate(commandViewModel = commandViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    private fun dispatchIncomingIntent(intent: Intent?) {
        NfcAutomationHelper.fromIntent(intent)?.let { ev ->
            pendingIntentNfcTag.value = ev
            return
        }
        AppShortcutManager.parseLaunchDirective(intent)?.let { dir ->
            pendingShortcutDirective.value = dir
            return
        }
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.dataString?.takeIf {
                it.startsWith("androidautomation://", ignoreCase = true) ||
                    it.startsWith("server-commander://", ignoreCase = true)
            }?.let { uriStr ->
                pendingDeepLinkUri.value = uriStr
            }
        }
    }
}

@Composable
private fun AppAuthGate(commandViewModel: CommandCenterViewModel) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var localOnlyMode by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) localOnlyMode = false
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null && !localOnlyMode) {
        AuthScreen(
            onAuthSuccess = {
                localOnlyMode = false
                currentUser = Firebase.auth.currentUser
            },
            onContinueLocalOnly = { localOnlyMode = true }
        )
    } else if (user == null) {
        CommandCenterScreen(
            viewModel = commandViewModel,
            omniViewModel = null,
            signedInUserLabel = "Local Offline Mode",
            onRequestSignIn = { localOnlyMode = false }
        )
    } else {
        val uid = user.uid
        val context = LocalContext.current
        val vectorStore = remember(context) { com.example.data.EncryptedVectorIndexStore(context.applicationContext) }
        key(uid) {
            val omniViewModel: OmniChatViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        OmniChatViewModel(
                            userId = uid,
                            displayNameFallback = user.displayName ?: "Operator",
                            repository = OmniChatRepository(context.applicationContext),
                            providerKeyStore = commandViewModel.providerKeyStore,
                            encryptedVectorSearch = { q -> vectorStore.search(q, topK = 3, minScore = 0.12) }
                        )
                    }
                }
            )
            CommandCenterScreen(
                viewModel = commandViewModel,
                omniViewModel = omniViewModel,
                signedInUserLabel = user.displayName ?: user.email ?: "Signed In",
                onRequestSignIn = { localOnlyMode = false }
            )
        }
    }
}
