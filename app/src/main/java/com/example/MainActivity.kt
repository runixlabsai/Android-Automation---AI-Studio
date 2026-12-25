package com.example

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        setContent {
            val commandViewModel: CommandCenterViewModel = viewModel()
            val commandState by commandViewModel.uiState.collectAsStateWithLifecycle()
            AndroidAutomationTheme(variation = commandState.visualVariation) {
                AppAuthGate(commandViewModel = commandViewModel)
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
        key(uid) {
            val omniViewModel: OmniChatViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        OmniChatViewModel(
                            userId = uid,
                            displayNameFallback = user.displayName ?: "Operator",
                            repository = OmniChatRepository(context.applicationContext),
                            providerKeyStore = commandViewModel.providerKeyStore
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
