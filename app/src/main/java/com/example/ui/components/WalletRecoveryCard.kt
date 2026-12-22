package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.p2p.WalletRecoveryEngine
import com.example.ui.DltUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal
import kotlinx.coroutines.launch

@Composable
fun WalletRecoveryCard(
    uiState: DltUiState,
    onBuildRecoveryKey: suspend (passphrase: String) -> Result<String>,
    onExportRecoveryFile: (Context, Uri, passphrase: String) -> Unit,
    onRestoreFromKey: (rawKey: String, passphrase: String) -> Unit,
    onRestoreFromFile: (Context, Uri, passphrase: String) -> Unit,
    onClearFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showExportDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var exportError by remember { mutableStateOf<String?>(null) }
    var isBuildingKey by remember { mutableStateOf(false) }

    var restoreKeyInput by remember { mutableStateOf("") }
    var restorePassphrase by remember { mutableStateOf("") }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportRecoveryFile(context, uri, exportPassphrase)
            showExportDialog = false
            exportPassphrase = ""
            exportError = null
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onRestoreFromFile(context, uri, restorePassphrase)
            showRestoreDialog = false
            restoreKeyInput = ""
            restorePassphrase = ""
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = "Recovery Key Backup",
                        tint = EmeraldVerified,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Uninstall Recovery Key",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(
                    text = "PRIVATE KEY + BALANCES",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }

            Text(
                text = "Save your recovery key or .dtrabak file before uninstalling. Paste it or open the file after reinstalling to restore your wallet keys, paired peers, and exact verified balance offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        exportError = null
                        onClearFeedback()
                        showExportDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldVerified,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_export_recovery_dialog_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Backup Key", maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        onClearFeedback()
                        showRestoreDialog = true
                    },
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_restore_recovery_dialog_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        tint = QuantumTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Restore Wallet", color = QuantumTeal, maxLines = 1)
                }
            }

            uiState.recoveryFeedbackMessage?.let { msg ->
                val isErr = uiState.recoveryFeedbackIsError
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isErr) CrimsonContainer else EmeraldContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isErr) Icons.Filled.Warning else Icons.Filled.VerifiedUser,
                            contentDescription = if (isErr) "Recovery error" else "Recovery succeeded",
                            tint = if (isErr) CrimsonTamper else EmeraldVerified,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) CrimsonTamper else EmeraldVerified
                        )
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isBuildingKey) {
                    showExportDialog = false
                    exportError = null
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = EmeraldVerified)
                    Text("Export Recovery Key")
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "This recovery bundle contains your private key, stealth addresses, paired peers, and signed ledger balances (${uiState.availableSafethCompactFormatted} SAFETH).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Never share your recovery key. Anyone with it can access this wallet. Setting a password (recommended) encrypts it with AES-256-GCM.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = {
                            exportPassphrase = it
                            exportError = null
                        },
                        label = { Text("Optional Password (8+ chars, recommended)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_recovery_passphrase_input")
                    )
                    exportError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonTamper
                        )
                    }
                }
            },
            confirmButton = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val cleanPass = exportPassphrase.trim()
                                if (cleanPass.isNotEmpty() && cleanPass.length < 8) {
                                    exportError = "Password must be at least 8 characters, or leave it blank."
                                    return@Button
                                }
                                isBuildingKey = true
                                scope.launch {
                                    val res = onBuildRecoveryKey(cleanPass)
                                    isBuildingKey = false
                                    res.onSuccess { encoded ->
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Wallet Recovery Key", encoded))
                                        Toast.makeText(
                                            context,
                                            "Recovery key copied! Save it outside the app before uninstalling.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        showExportDialog = false
                                        exportPassphrase = ""
                                    }.onFailure { err ->
                                        exportError = err.message ?: "Could not export recovery key."
                                    }
                                }
                            },
                            enabled = !isBuildingKey,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldVerified,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_recovery_key_button")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isBuildingKey) "Building…" else "Copy Key", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val cleanPass = exportPassphrase.trim()
                                if (cleanPass.isNotEmpty() && cleanPass.length < 8) {
                                    exportError = "Password must be at least 8 characters, or leave it blank."
                                    return@OutlinedButton
                                }
                                val aliasSlug = uiState.userDisplayName
                                    .replace(Regex("[^a-zA-Z0-9]+"), "_")
                                    .trim('_')
                                    .lowercase()
                                    .ifBlank { "wallet" }
                                saveFileLauncher.launch("dtra_recovery_${aliasSlug}.dtrabak")
                            },
                            enabled = !isBuildingKey,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_recovery_file_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save File", maxLines = 1)
                        }
                    }
                    TextButton(
                        onClick = {
                            showExportDialog = false
                            exportError = null
                        },
                        enabled = !isBuildingKey,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (showRestoreDialog) {
        val needsPassword = remember(restoreKeyInput) {
            WalletRecoveryEngine.isPassphraseRequired(restoreKeyInput)
        }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, tint = QuantumTeal)
                    Text("Restore Wallet & Balance")
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Paste your saved DTRA recovery key (DTRA-KEY-V1 / DTRA-ENC-V1), Identity Backup JSON, or open a saved .dtrabak file to restore your wallet and balance after reinstalling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = restoreKeyInput,
                        onValueChange = { restoreKeyInput = it },
                        label = { Text("Recovery Key or Backup JSON") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_recovery_key_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (text.isNotBlank()) {
                                    restoreKeyInput = text
                                } else {
                                    Toast.makeText(context, "Clipboard is empty.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("paste_recovery_key_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                openFileLauncher.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_recovery_file_button")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open File", maxLines = 1)
                        }
                    }
                    OutlinedTextField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it },
                        label = {
                            Text(if (needsPassword) "Backup Password (Required)" else "Backup Password (if encrypted)")
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_recovery_passphrase_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreFromKey(restoreKeyInput, restorePassphrase)
                        showRestoreDialog = false
                        restoreKeyInput = ""
                        restorePassphrase = ""
                    },
                    enabled = restoreKeyInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QuantumTeal,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier.testTag("confirm_restore_recovery_button")
                ) {
                    Text("Restore Balance")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
