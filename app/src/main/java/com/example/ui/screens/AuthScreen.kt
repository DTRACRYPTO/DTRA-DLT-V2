package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraTokenRegistry
import com.example.ui.DltUiState
import com.example.ui.components.ExpandableTinyQrCode
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.StatusPill
import com.example.ui.components.WalletRecoveryCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal

@Composable
fun IdentityVaultScreen(
    uiState: DltUiState,
    onSwitchIdentity: (peerId: String) -> Unit,
    onCreateIdentity: (displayAlias: String, emailAlias: String) -> Unit,
    onUpdateIdentityAlias: (displayAlias: String, emailAlias: String) -> Unit,
    onRotateKeys: () -> Unit,
    onExportBackupJson: () -> String,
    onPinGenesisAdminKey: () -> Unit = {},
    onBuildRecoveryKey: suspend (passphrase: String) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
    onExportRecoveryFile: (Context, Uri, passphrase: String) -> Unit = { _, _, _ -> },
    onRestoreFromKey: (rawKey: String, passphrase: String) -> Unit = { _, _ -> },
    onRestoreFromFile: (Context, Uri, passphrase: String) -> Unit = { _, _, _ -> },
    onClearRecoveryFeedback: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var aliasInput by remember(uiState.currentUid) { mutableStateOf(uiState.userDisplayName) }
    var emailAliasInput by remember(uiState.currentUid) { mutableStateOf(uiState.userEmail) }
    var newProfileAlias by remember { mutableStateOf("") }
    var newProfileEmail by remember { mutableStateOf("") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("identity_vault_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sovereign P2P Identity Vault",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Zero centralized accounts • ML-DSA-65 + ML-KEM-768 + DAG Ring keys • $COPYRIGHT_SAFETH_MINISTRIES",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(QuantumTeal.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Hub,
                                    contentDescription = null,
                                    tint = QuantumTeal
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.userDisplayName.ifBlank { "Sovereign Peer" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Peer ID: ${uiState.currentUid}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = QuantumTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                text = if (uiState.isTokenAdmin) "TREASURY ADMIN" else "P2P PEER",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.walletAddress.isNotBlank()) {
                                ExpandableTinyQrCode(
                                    value = uiState.walletAddress,
                                    dialogTitle = "Permanent Wallet Address",
                                    dialogSubtitle = "Tap Copy or scan with another device",
                                    thumbnailSize = 50.dp,
                                    accentColor = EmeraldVerified,
                                    testTag = "vault_wallet_tiny_qr",
                                    expandDialogTestTag = "vault_wallet_expanded_qr_dialog"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Permanent Wallet (tap QR to expand)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = uiState.walletAddress.ifBlank { "-" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldVerified,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (uiState.walletAddress.isNotBlank()) {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Permanent Wallet", uiState.walletAddress))
                                        Toast.makeText(context, "Copied permanent wallet address!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("copy_vault_wallet_address_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Permanent Wallet Address", tint = EmeraldVerified)
                            }
                        }
                        MonospaceFieldRow("PGP Approval Key", uiState.userPgpKey?.keyId ?: "-")
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Full Admin Key Fingerprint (SHA3-256)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = uiState.adminPubKeyFingerprintSha3.ifBlank { "-" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = QuantumTeal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val fp = uiState.adminPubKeyFingerprintSha3
                                            if (fp.isNotBlank()) {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Admin Key SHA3-256", fp))
                                                Toast.makeText(context, "Copied full 64-char SHA3-256 fingerprint!", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.testTag("copy_admin_pubkey_sha3_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copy full admin key SHA3-256 fingerprint",
                                            tint = QuantumTeal
                                        )
                                    }
                                }
                                if (uiState.hasCompileTimeAdminPin) {
                                    StatusPill(
                                        text = "COMPILED GENESIS PIN ACTIVE",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldVerified
                                    )
                                } else if (uiState.hasAnyAdminPin) {
                                    StatusPill(
                                        text = if (uiState.isTokenAdmin) "LOCAL GENESIS PIN ACTIVE (THIS KEY)" else "LOCAL GENESIS PIN SET (OTHER KEY)",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldVerified
                                    )
                                } else if (uiState.isMainnetGenesisPermanentlyLocked) {
                                    StatusPill(
                                        text = "MAINNET GENESIS LOCKED (1x COMPLETED)",
                                        containerColor = AmberContainer,
                                        contentColor = AmberWarning
                                    )
                                } else if (uiState.isAdminEmailConfigured) {
                                    OutlinedButton(
                                        onClick = {
                                            onPinGenesisAdminKey()
                                        },
                                        enabled = uiState.adminPubKeyFingerprintSha3.isNotBlank(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pin_genesis_admin_key_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.VerifiedUser,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Pin as Genesis Admin Key (One-Time)")
                                    }
                                } else {
                                    StatusPill(
                                        text = "SOVEREIGN P2P KEY",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldVerified
                                    )
                                }
                            }
                        }
                        if (uiState.localP2pInviteUri.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpandableTinyQrCode(
                                    value = uiState.localP2pInviteUri,
                                    dialogTitle = "P2P Peer Invite URI",
                                    dialogSubtitle = "Scan from Nodes screen to pair over P2P",
                                    thumbnailSize = 48.dp,
                                    accentColor = QuantumTeal,
                                    testTag = "vault_invite_tiny_qr",
                                    expandDialogTestTag = "vault_invite_expanded_qr_dialog"
                                )
                                Text(
                                    text = "Invite: ${uiState.localP2pInviteUri.take(38)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Peer URI", uiState.localP2pInviteUri))
                                        Toast.makeText(context, "Copied dtra-peer:// invite!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("copy_vault_invite_uri_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy P2P Invite URI", tint = QuantumTeal)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = aliasInput,
                            onValueChange = { aliasInput = it },
                            label = { Text("Display Alias (Local & Public P2P)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("identity_alias_input")
                        )
                        OutlinedTextField(
                            value = emailAliasInput,
                            onValueChange = { emailAliasInput = it },
                            label = { Text("Optional Treasury / Contact Email Alias") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("identity_email_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onUpdateIdentityAlias(aliasInput, emailAliasInput) },
                                enabled = aliasInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal, contentColor = ObsidianBg),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_identity_alias_button")
                            ) {
                                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Alias")
                            }
                            OutlinedButton(
                                onClick = onRotateKeys,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rotate_identity_keys_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Rotate Keys")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val json = onExportBackupJson()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Identity Backup JSON", json))
                                Toast.makeText(context, "Encrypted keypair backup copied to clipboard.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_identity_backup_button")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Sovereign Identity Backup JSON")
                        }
                    }
                }
            }

            item {
                WalletRecoveryCard(
                    uiState = uiState,
                    onBuildRecoveryKey = onBuildRecoveryKey,
                    onExportRecoveryFile = onExportRecoveryFile,
                    onRestoreFromKey = onRestoreFromKey,
                    onRestoreFromFile = onRestoreFromFile,
                    onClearFeedback = onClearRecoveryFeedback
                )
            }

            item {
                Text(
                    text = "Local Keypair Profiles (${uiState.availableProfiles.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            items(uiState.availableProfiles, key = { it.peerId }) { profile ->
                val isCurrent = profile.peerId == uiState.currentUid
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isCurrent) EmeraldVerified else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayAlias,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${profile.mainWalletAddress.take(22)}... • PGP ${profile.pgpKeyId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isCurrent) {
                            StatusPill(
                                text = "ACTIVE",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                        } else {
                            OutlinedButton(
                                onClick = { onSwitchIdentity(profile.peerId) },
                                modifier = Modifier.testTag("switch_profile_${profile.peerId.take(8)}")
                            ) {
                                Text("Switch")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = QuantumTeal)
                            Text(
                                text = "Create Fresh Sovereign P2P Identity",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        OutlinedTextField(
                            value = newProfileAlias,
                            onValueChange = { newProfileAlias = it },
                            label = { Text("New Peer Alias (e.g. Node-Beta)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_profile_alias_input")
                        )
                        OutlinedTextField(
                            value = newProfileEmail,
                            onValueChange = { newProfileEmail = it },
                            label = { Text("Optional Contact Email Alias") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_profile_email_input")
                        )
                        Button(
                            onClick = {
                                onCreateIdentity(newProfileAlias, newProfileEmail)
                                newProfileAlias = ""
                                newProfileEmail = ""
                            },
                            enabled = newProfileAlias.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_new_identity_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generate New Post-Quantum Identity")
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = EmeraldVerified, modifier = Modifier.size(14.dp))
                    Text(
                        text = "No servers, no Google login, and no Firebase. All ML-DSA-65, ML-KEM-768, and DAG Ring keys remain strictly in device-local encrypted storage.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
