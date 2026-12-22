package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.theme.QuantumTealContainer

private enum class OnboardingStep {
    CHOICE,
    CREATE_NEW,
    IMPORT_EXISTING
}

@Composable
fun WalletOnboardingScreen(
    uiState: DltUiState,
    onConfirmNewWallet: () -> Unit,
    onRegenerateKeys: () -> Unit,
    onRestoreFromKey: (rawKey: String, passphrase: String) -> Unit,
    onRestoreFromFile: (Context, Uri, passphrase: String) -> Unit,
    onClearFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(OnboardingStep.CHOICE) }
    var revealSecrets by remember { mutableStateOf(true) }
    var savedConfirmed by remember { mutableStateOf(false) }

    var importInput by remember { mutableStateOf("") }
    var importPassphrase by remember { mutableStateOf("") }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onRestoreFromFile(context, uri, importPassphrase)
        }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            ObsidianBg,
            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (step != OnboardingStep.CHOICE) {
                    IconButton(
                        onClick = {
                            onClearFeedback()
                            step = OnboardingStep.CHOICE
                        },
                        modifier = Modifier.testTag("onboarding_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to wallet choices",
                            tint = QuantumTeal
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = QuantumTealContainer,
                        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Post-Quantum Sovereign Wallet",
                            tint = QuantumTeal,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                }

                StatusPill(
                    text = "ML-DSA-65 • ML-KEM-768",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }

            AnimatedContent(
                targetState = step,
                label = "wallet_onboarding_step"
            ) { currentStep ->
                when (currentStep) {
                    OnboardingStep.CHOICE -> ChoiceStepContent(
                        onChooseCreate = {
                            onClearFeedback()
                            savedConfirmed = false
                            step = OnboardingStep.CREATE_NEW
                        },
                        onChooseImport = {
                            onClearFeedback()
                            step = OnboardingStep.IMPORT_EXISTING
                        }
                    )

                    OnboardingStep.CREATE_NEW -> CreateNewWalletContent(
                        uiState = uiState,
                        revealSecrets = revealSecrets,
                        savedConfirmed = savedConfirmed,
                        onToggleReveal = { revealSecrets = !revealSecrets },
                        onToggleSaved = { savedConfirmed = it },
                        onCopyText = { label, text ->
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
                            Toast.makeText(context, "$label copied. Store it safely offline.", Toast.LENGTH_LONG).show()
                        },
                        onRegenerateKeys = {
                            savedConfirmed = false
                            onRegenerateKeys()
                        },
                        onOpenWallet = onConfirmNewWallet
                    )

                    OnboardingStep.IMPORT_EXISTING -> ImportExistingWalletContent(
                        uiState = uiState,
                        importInput = importInput,
                        importPassphrase = importPassphrase,
                        onInputChanged = { importInput = it },
                        onPassphraseChanged = { importPassphrase = it },
                        onPaste = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (text.isNotBlank()) {
                                importInput = text
                            } else {
                                Toast.makeText(context, "Clipboard is empty.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPickFile = { openFileLauncher.launch(arrayOf("*/*")) },
                        onRestore = { onRestoreFromKey(importInput, importPassphrase) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceStepContent(
    onChooseCreate: () -> Unit,
    onChooseImport: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Welcome to Your Sovereign Wallet",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Create a new post-quantum wallet with a 24-word keystore phrase and private key, or import your old keys to migrate balances across versions or reinstalls.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(4.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onChooseCreate)
                .testTag("onboarding_choose_create_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, EmeraldVerified.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = EmeraldContainer) {
                        Icon(
                            imageVector = Icons.Filled.AddCircle,
                            contentDescription = "Create New Wallet",
                            tint = EmeraldVerified,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Create New Wallet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Generate a fresh 24-word keystore phrase & private key",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = onChooseCreate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldVerified,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_create_wallet_button")
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Create Wallet & Generate Keys", fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onChooseImport)
                .testTag("onboarding_choose_import_card"),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, QuantumTeal.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = QuantumTealContainer) {
                        Icon(
                            imageVector = Icons.Filled.Restore,
                            contentDescription = "Import Existing Wallet",
                            tint = QuantumTeal,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import Old Keys",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Restore via 24-word phrase, private key, or .dtrabak backup",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onChooseImport,
                    border = BorderStroke(1.dp, QuantumTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_import_wallet_button")
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null, tint = QuantumTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Restore Wallet & Balances", color = QuantumTeal, fontWeight = FontWeight.Bold)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AmberContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                Text(
                    text = "Non-custodial & encrypted on-device with SQLCipher. Your keys stay exclusively with you and survive version upgrades when saved.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning
                )
            }
        }
    }
}

@Composable
private fun CreateNewWalletContent(
    uiState: DltUiState,
    revealSecrets: Boolean,
    savedConfirmed: Boolean,
    onToggleReveal: () -> Unit,
    onToggleSaved: (Boolean) -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
    onRegenerateKeys: () -> Unit,
    onOpenWallet: () -> Unit
) {
    val words = remember(uiState.walletRecoveryPhrase) {
        uiState.walletRecoveryPhrase.trim().split(" ").filter { it.isNotBlank() }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Save Your Recovery Keys",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Write down your 24-word keystore phrase or private key. Like HashPack or MetaMask, entering it on any future version restores your exact wallet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // New Wallet Address summary
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = QuantumTealContainer,
            border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = QuantumTeal, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("New Wallet Address", style = MaterialTheme.typography.labelSmall, color = QuantumTeal)
                    Text(
                        text = uiState.walletAddress.ifBlank { "Generating…" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 24-Word Keystore Phrase Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "24-Word Keystore Phrase",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldVerified
                    )
                    IconButton(
                        onClick = onToggleReveal,
                        modifier = Modifier.testTag("onboarding_toggle_reveal_button")
                    ) {
                        Icon(
                            imageVector = if (revealSecrets) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (revealSecrets) "Hide recovery keys" else "Show recovery keys",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (words.isEmpty()) {
                    Text(
                        text = "Generating post-quantum seed phrase…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        words.chunked(3).forEachIndexed { rowIdx, rowWords ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowWords.forEachIndexed { colIdx, word ->
                                    val num = rowIdx * 3 + colIdx + 1
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (revealSecrets) "$num. $word" else "$num. ••••",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopyText("24-Word Keystore Phrase", uiState.walletRecoveryPhrase) },
                        enabled = uiState.walletRecoveryPhrase.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("onboarding_copy_phrase_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Phrase", maxLines = 1)
                    }
                    TextButton(
                        onClick = onRegenerateKeys,
                        modifier = Modifier.testTag("onboarding_regenerate_keys_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Keys", maxLines = 1)
                    }
                }
            }
        }

        // Private Key Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Private Key (Single-Line Migration Key)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = QuantumTeal
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (revealSecrets) {
                            uiState.walletExportablePrivateKey.ifBlank { "Generating…" }
                        } else {
                            "DTRA-PRIV-V1:••••••••••••••••••••••••••••"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedButton(
                    onClick = { onCopyText("DTRA Private Key", uiState.walletExportablePrivateKey) },
                    enabled = uiState.walletExportablePrivateKey.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_copy_private_key_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Private Key")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = AmberContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Never share your keystore phrase or private key. Anyone with these keys controls this wallet.",
                style = MaterialTheme.typography.labelSmall,
                color = AmberWarning,
                modifier = Modifier.padding(10.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleSaved(!savedConfirmed) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = savedConfirmed,
                onCheckedChange = onToggleSaved,
                colors = CheckboxDefaults.colors(checkedColor = EmeraldVerified),
                modifier = Modifier.testTag("onboarding_saved_checkbox")
            )
            Text(
                text = "I have safely saved my keystore phrase or private key",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }

        Button(
            onClick = onOpenWallet,
            enabled = savedConfirmed && uiState.walletRecoveryPhrase.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                containerColor = EmeraldVerified,
                contentColor = ObsidianBg
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("onboarding_open_wallet_button")
        ) {
            Text("Open My Wallet", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ImportExistingWalletContent(
    uiState: DltUiState,
    importInput: String,
    importPassphrase: String,
    onInputChanged: (String) -> Unit,
    onPassphraseChanged: (String) -> Unit,
    onPaste: () -> Unit,
    onPickFile: () -> Unit,
    onRestore: () -> Unit
) {
    val needsPassword = remember(importInput) {
        WalletRecoveryEngine.isPassphraseRequired(importInput)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Import & Restore Wallet",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Paste your 24-word keystore phrase, DTRA-PRIV-V1 private key, DTRA-KEY-V1 / DTRA-ENC-V1 recovery key, or open your saved .dtrabak file. Matching balances in the encrypted database transfer automatically.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
            value = importInput,
            onValueChange = onInputChanged,
            label = { Text("24-Word Phrase, Private Key, or Recovery Key") },
            minLines = 4,
            maxLines = 7,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_import_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPaste,
                modifier = Modifier
                    .weight(1f)
                    .testTag("onboarding_import_paste_button")
            ) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Paste", maxLines = 1)
            }
            OutlinedButton(
                onClick = onPickFile,
                modifier = Modifier
                    .weight(1f)
                    .testTag("onboarding_import_file_button")
            ) {
                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Open .dtrabak", maxLines = 1)
            }
        }

        OutlinedTextField(
            value = importPassphrase,
            onValueChange = onPassphraseChanged,
            label = {
                Text(if (needsPassword) "Backup Password (Required)" else "Backup Password (if encrypted)")
            },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_import_passphrase_input")
        )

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
                        contentDescription = null,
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

        Button(
            onClick = onRestore,
            enabled = importInput.isNotBlank() && !uiState.isBusy,
            colors = ButtonDefaults.buttonColors(
                containerColor = QuantumTeal,
                contentColor = ObsidianBg
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("onboarding_confirm_import_button")
        ) {
            if (uiState.isBusy) {
                CircularProgressIndicator(
                    color = ObsidianBg,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text("Restore Wallet & Balances", fontWeight = FontWeight.Bold)
            }
        }
    }
}
