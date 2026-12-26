package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Non-deprecated clipboard helper using the platform [ClipboardManager] and [ClipData.newPlainText]
 * across API 24–36 without requiring Compose's deprecated `LocalClipboardManager`.
 */
fun copyPlainTextToClipboard(context: Context, text: String, label: String = "Android Automation") {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun rememberClipboardCopier(): (String) -> Unit {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        { text: String -> copyPlainTextToClipboard(context, text) }
    }
}
