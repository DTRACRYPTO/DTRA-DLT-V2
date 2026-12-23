package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.example.crypto.PgpMessageEngine
import com.example.ui.DltUiState
import com.example.ui.EphemeralPgpMessageUi
import com.example.ui.SecureWindowGuard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal

@Composable
fun MessagesScreen(
    uiState: DltUiState,
    onSelectPeer: (String) -> Unit,
    onConnectP2pPeer: (String) -> Unit,
    onSetChatTtl: (Long) -> Unit,
    onSetBurnAfterRead: (Boolean) -> Unit,
    onSendEphemeralMessage: (recipientPeerOrInvite: String, messageTextChars: CharArray) -> Unit,
    onEraseMessageNow: (String) -> Unit,
    onWipeConversationNow: (String) -> Unit,
    onPanicWipeAll: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    DisposableEffect(context) {
        SecureWindowGuard.setScreenshotBlocked(context.findMsgActivity(), true)
        onDispose { }
    }

    var messageDraft by remember { mutableStateOf("") }
    var showConnectPeerDialog by remember { mutableStateOf(false) }
    var showPanicWipeConfirmDialog by remember { mutableStateOf(false) }
    var peerInviteInput by remember { mutableStateOf("") }

    val selectedPeerId = uiState.selectedChatPeerId
    val selectedPeer = uiState.otherPeerWallets.find { it.userId == selectedPeerId }
    val threadMessages = remember(uiState.ephemeralMessages, selectedPeerId) {
        if (selectedPeerId.isBlank()) {
            uiState.ephemeralMessages
        } else {
            uiState.ephemeralMessages.filter { it.peerId == selectedPeerId }
        }
    }

    if (showPanicWipeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPanicWipeConfirmDialog = false },
            icon = {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = CrimsonTamper)
            },
            title = { Text("Confirm Panic Wipe (1 SFT)") },
            text = {
                Text(
                    text = "This immediately zeroes all RAM-only ephemeral PGP messages and sends a 1 Safeth Token (1 SFT) fee to the team reserve (dtra-pq1safeth0005team). If your balance is below 1 SFT, messages will not be wiped.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showPanicWipeConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_panic_wipe_button")
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPanicWipeConfirmDialog = false
                        onPanicWipeAll()
                    },
                    enabled = !uiState.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonTamper,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_panic_wipe_button")
                ) {
                    Text("Pay 1 SFT & Wipe")
                }
            }
        )
    }

    if (showConnectPeerDialog) {
        AlertDialog(
            onDismissRequest = { showConnectPeerDialog = false },
            icon = {
                Icon(Icons.Filled.AddLink, contentDescription = null, tint = QuantumTeal)
            },
            title = { Text("Connect P2P Peer Link") },
            text = {
                val dialogView = LocalView.current
                DisposableEffect(dialogView) {
                    val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
                    SecureWindowGuard.setDialogScreenshotBlocked(dialogWindow, true)
                    onDispose {
                        SecureWindowGuard.setDialogScreenshotBlocked(dialogWindow, false)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a peer's dtra-peer:// invite link (or host:port) to establish a direct encrypted TCP tunnel without any server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = peerInviteInput,
                        onValueChange = { peerInviteInput = it },
                        label = { Text("dtra-peer:// invite URI or IP:port") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_peer_invite_input")
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectPeerDialog = false }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = peerInviteInput.trim()
                        if (trimmed.isNotEmpty()) {
                            onConnectP2pPeer(trimmed)
                            peerInviteInput = ""
                            showConnectPeerDialog = false
                        }
                    },
                    enabled = peerInviteInput.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_chat_connect_peer_button")
                ) {
                    Text("Connect")
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar with Back & Panic Wipe
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("messages_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column {
                        Text(
                            text = "Ephemeral P2P PGP Chat",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "RAM-only • Timed auto-erase • ML-KEM-768 + ML-DSA-65",
                            style = MaterialTheme.typography.labelSmall,
                            color = QuantumTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = { showPanicWipeConfirmDialog = true },
                    enabled = !uiState.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonTamper,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("panic_wipe_messages_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Panic Wipe (1 SFT)", maxLines = 1)
                }
            }

            // Zero-Trace Security Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmeraldContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NoPhotography,
                                contentDescription = "Anti-Screenshot Protected",
                                tint = EmeraldVerified,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Screenshots Blocked • 14d Max Auto-Erase",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldVerified
                            )
                        }
                        val gatedInvite = uiState.gatedPeerInvite
                        val shareableUri = gatedInvite?.verifiedUri?.takeIf { it.isNotBlank() }
                            ?: gatedInvite?.airgapKeyUri.orEmpty()
                        if (shareableUri.isNotBlank()) {
                            val isTorVerified = gatedInvite?.isVerifiedTor == true
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val label = if (isTorVerified) "DTRA Verified Tor Invite" else "DTRA Air-Gap Key Invite"
                                    clipboard.setPrimaryClip(ClipData.newPlainText(label, shareableUri))
                                    Toast.makeText(
                                        context,
                                        if (isTorVerified) "Copied verified Tor .onion invite!" else "Tor offline — copied Air-Gap Key URI (zero IP).",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.testTag("copy_my_chat_invite_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = if (isTorVerified) "Copy Verified Tor Invite URI" else "Copy Air-Gap Key URI",
                                    tint = if (isTorVerified) EmeraldVerified else QuantumTeal
                                )
                            }
                        }
                    }
                    Text(
                        text = "FLAG_SECURE & Recents blocking prevent screenshots or screen recordings. Plaintext lives only in RAM CharArrays and self-destructs within 14 days (or sooner if configured).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Peer Selection + Quick Link Connect
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showConnectPeerDialog = true },
                    modifier = Modifier.testTag("open_connect_peer_chat_button")
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Peer URI")
                }
                if (uiState.otherPeerWallets.isEmpty()) {
                    StatusPill(
                        text = "No remote peer connected yet",
                        containerColor = AmberContainer,
                        contentColor = AmberWarning
                    )
                } else {
                    uiState.otherPeerWallets.forEach { peer ->
                        FilterChip(
                            selected = peer.userId == selectedPeerId,
                            onClick = { onSelectPeer(peer.userId) },
                            label = {
                                Text(
                                    text = "${peer.displayName.take(14)}${if (peer.isDirectTcpConnected) " • TCP" else ""}",
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("chat_peer_chip_${peer.userId.take(8)}")
                        )
                    }
                }
            }

            // Timer & Burn-after-Read controls
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = QuantumTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Self-Destruct Timer (Max 14d)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        if (selectedPeer != null) {
                            TextButton(
                                onClick = { onWipeConversationNow(selectedPeer.userId) },
                                modifier = Modifier.testTag("wipe_thread_button")
                            ) {
                                Text("Wipe Thread", color = CrimsonTamper)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PgpMessageEngine.TTL_PRESETS_MS.forEach { (label, ttlMs) ->
                            FilterChip(
                                selected = uiState.selectedChatTtlMillis == ttlMs,
                                onClick = { onSetChatTtl(ttlMs) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("chat_ttl_chip_$label")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = if (uiState.chatBurnAfterRead) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Burn on View (drop to 5s once opened)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = uiState.chatBurnAfterRead,
                            onCheckedChange = onSetBurnAfterRead,
                            modifier = Modifier.testTag("chat_burn_after_read_switch")
                        )
                    }
                }
            }

            // Status / error feedback
            AnimatedVisibility(visible = !uiState.chatStatusMessage.isNullOrBlank()) {
                val msg = uiState.chatStatusMessage.orEmpty()
                val isErr = uiState.chatStatusIsError
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isErr) CrimsonContainer else EmeraldContainer,
                    border = BorderStroke(1.dp, (if (isErr) CrimsonTamper else EmeraldVerified).copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isErr) Icons.Filled.ErrorOutline else Icons.Filled.EnhancedEncryption,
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

            // Volatile RAM Message List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (threadMessages.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EnhancedEncryption,
                                    contentDescription = null,
                                    tint = QuantumTeal,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No Active Messages in RAM",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (selectedPeer == null) {
                                        "Select or connect a P2P peer above to exchange self-destructing PGP-encrypted private messages directly over TCP."
                                    } else {
                                        "Messages with ${selectedPeer.displayName} are encrypted with their ML-KEM-768 key, signed with your ML-DSA-65 PGP key, and erased automatically."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(threadMessages, key = { it.messageId }) { msg ->
                        EphemeralMessageBubble(
                            msg = msg,
                            onEraseNow = { onEraseMessageNow(msg.messageId) }
                        )
                    }
                }
            }

            // Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = messageDraft,
                    onValueChange = { messageDraft = it },
                    label = {
                        Text(
                            text = selectedPeer?.let { "PGP message to ${it.displayName.take(18)}" }
                                ?: "Select peer or paste dtra-peer://..."
                        )
                    },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ephemeral_chat_input")
                )
                Button(
                    onClick = {
                        val target = selectedPeerId.ifBlank { peerInviteInput.trim() }
                        val chars = messageDraft.toCharArray()
                        messageDraft = ""
                        onSendEphemeralMessage(target, chars)
                    },
                    enabled = messageDraft.isNotBlank() && (selectedPeerId.isNotBlank() || uiState.otherPeerWallets.isNotEmpty()),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QuantumTeal,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("send_ephemeral_pgp_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Encrypt & Send PGP P2P Message",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EphemeralMessageBubble(
    msg: EphemeralPgpMessageUi,
    onEraseNow: () -> Unit
) {
    val containerColor = if (msg.isOutgoing) {
        LatticeCyanContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (msg.pgpSignatureVerified) {
        QuantumTeal.copy(alpha = 0.6f)
    } else {
        CrimsonTamper
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ephemeral_message_${msg.messageId.take(8)}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPill(
                        text = if (msg.isOutgoing) "SEALED-SENT" else if (msg.pgpSignatureVerified) "PGP-VERIFIED" else "UNVERIFIED",
                        containerColor = if (msg.pgpSignatureVerified) EmeraldContainer else CrimsonContainer,
                        contentColor = if (msg.pgpSignatureVerified) EmeraldVerified else CrimsonTamper
                    )
                    Text(
                        text = "${msg.peerAlias.take(16)} (${msg.senderPgpKeyId})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPill(
                        text = PgpMessageEngine.formatRemainingTtl(msg.remainingSeconds),
                        containerColor = if (msg.remainingSeconds <= 10L) CrimsonContainer else AmberContainer,
                        contentColor = if (msg.remainingSeconds <= 10L) CrimsonTamper else AmberWarning
                    )
                    IconButton(
                        onClick = onEraseNow,
                        modifier = Modifier.testTag("erase_message_now_${msg.messageId.take(8)}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteForever,
                            contentDescription = "Erase Now",
                            tint = CrimsonTamper
                        )
                    }
                }
            }

            Text(
                text = msg.buffer.readText().ifBlank { "[WIPED IN RAM]" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = EmeraldVerified,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = buildString {
                        append("ML-KEM-768 + ML-DSA-65")
                        if (msg.burnAfterRead) append(" • Burn on View")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private tailrec fun Context.findMsgActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findMsgActivity()
    else -> null
}
