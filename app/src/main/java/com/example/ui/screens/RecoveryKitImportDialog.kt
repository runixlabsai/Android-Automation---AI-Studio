package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.BackupKeyEscrowManager
import com.example.domain.RecoveredKeyMaterial
import com.example.ui.theme.CommandColors

/**
 * Dialog for importing a portable PBKDF2-AES-256-GCM Recovery Kit JSON, verifying its
 * integrity checksum, decrypting the backup master secret, and applying it directly
 * to the device's backup encryption configuration.
 */
@Composable
fun RecoveryKitImportDialog(
    kitJson: String,
    onDismiss: () -> Unit,
    onApplyRecoveredSecret: (RecoveredKeyMaterial) -> Unit
) {
    val c = CommandColors
    var passphrase by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var recovered by remember { mutableStateOf<RecoveredKeyMaterial?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        title = {
            Text(
                if (recovered != null) "Recovery Kit Verified" else "Import & Restore Recovery Kit",
                color = c.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rec = recovered
                if (rec == null) {
                    Text(
                        "Enter the recovery passphrase used when this kit was created to verify its checksum and decrypt the backup secret.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = {
                            passphrase = it
                            errorMessage = null
                        },
                        label = { Text("Recovery passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = errorMessage != null,
                        modifier = Modifier.fillMaxWidth().testTag("import_kit_passphrase_input")
                    )
                    errorMessage?.let { err ->
                        Text(
                            err,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.risk,
                            modifier = Modifier.testTag("import_kit_error_text")
                        )
                    }
                } else {
                    Text(
                        "✓ Checksum verified: ${rec.checksumCode}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.safe,
                        modifier = Modifier.testTag("import_kit_verified_badge")
                    )
                    if (rec.verificationAnchor.isNotBlank()) {
                        Text(
                            "Anchor host: ${rec.verificationAnchor}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textSecondary
                        )
                    }
                    Text(
                        "Ready to apply the recovered backup secret to this device's encrypted backups. Existing encrypted archives created with this secret can now be restored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            val rec = recovered
            if (rec == null) {
                Button(
                    onClick = {
                        BackupKeyEscrowManager.verifyAndRecoverKit(kitJson, passphrase)
                            .onSuccess { material ->
                                passphrase = ""
                                errorMessage = null
                                recovered = material
                            }
                            .onFailure { err ->
                                errorMessage = err.message ?: "Could not decrypt recovery kit."
                            }
                    },
                    enabled = passphrase.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.testTag("import_kit_verify_button")
                ) {
                    Text("Verify & Decrypt", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = {
                        onApplyRecoveredSecret(rec)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.safe, contentColor = c.bg),
                    modifier = Modifier.testTag("import_kit_apply_button")
                ) {
                    Text("Apply to Backups", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = c.textSecondary)
            }
        }
    )
}
