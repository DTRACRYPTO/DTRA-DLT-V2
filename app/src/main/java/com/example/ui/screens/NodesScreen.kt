package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.dlt.DltConsensusEngine
import com.example.dlt.KemHandshakeResult
import com.example.dlt.ValidatorNode
import com.example.ui.DltUiState
import com.example.ui.components.ExpandableTinyQrCode
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.QrScanMode
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.QuantumStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.QuantumTeal

@Composable
fun NodesScreen(
    uiState: DltUiState,
    onToggleNodeOnline: (String) -> Unit,
    onRotateKemKey: (String) -> Unit,
    onRunKemHandshake: (ValidatorNode, ValidatorNode) -> Unit,
    onConnectP2pPeer: (String) -> Unit = {},
    onRefreshLanDiscovery: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var peerDialInput by remember { mutableStateOf("") }
    var showPeerQrScanner by remember { mutableStateOf(false) }
    val onlineNodes = uiState.validators.filter { it.isOnline }
    val localOnlineCount = uiState.validators.count { it.isLocalDeviceNode && it.isOnline }
    val quorumMet = localOnlineCount >= DltConsensusEngine.BFT_MIN_QUORUM
    val mesh = uiState.p2pMeshStatus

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
                Column {
                    Text(
                        text = "Shared Network & BFT Nodes",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "${uiState.sharedPeerCount} joined device(s) • 4 nodes/install (${onlineNodes.size}/${uiState.validators.size} network nodes online)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("p2p_mesh_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Hub, contentDescription = null, tint = QuantumTeal)
                                Column {
                                    Text("Sovereign P2P Mesh & Dandelion++", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Zero centralized servers • Direct TCP + LAN NSD (_dtra-pqc._tcp.)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusPill(
                                text = "${mesh.connectedPeerCount} TCP • ${mesh.dandelionMode}",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                        }

                        MonospaceFieldRow(
                            label = "Listening Endpoint",
                            value = if (mesh.listeningPort > 0) "${mesh.localIpAddress}:${mesh.listeningPort}" else "Starting..."
                        )
                        MonospaceFieldRow(
                            label = "Dandelion++ Packets Relayed",
                            value = "${mesh.totalPacketsRelayed} • NSD=${if (mesh.nsdActive) "ON" else "INIT"}"
                        )

                        if (uiState.localP2pInviteUri.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ExpandableTinyQrCode(
                                    value = uiState.localP2pInviteUri,
                                    dialogTitle = "My P2P Invite QR",
                                    dialogSubtitle = "Scan from another device's Nodes tab to pair",
                                    thumbnailSize = 48.dp,
                                    accentColor = QuantumTeal,
                                    testTag = "nodes_invite_tiny_qr",
                                    expandDialogTestTag = "nodes_invite_expanded_qr_dialog"
                                )
                                OutlinedButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("DTRA P2P Invite", uiState.localP2pInviteUri))
                                        Toast.makeText(context, "Copied dtra-peer:// invite URI!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_p2p_invite_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy My dtra-peer:// Invite")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = peerDialInput,
                                onValueChange = { peerDialInput = it },
                                label = { Text("Connect Peer (dtra-peer://... or IP:port)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("p2p_peer_dial_input")
                            )
                            IconButton(
                                onClick = { showPeerQrScanner = true },
                                modifier = Modifier.testTag("p2p_scan_peer_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = "Scan Peer Invite QR",
                                    tint = EmeraldVerified
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val clean = peerDialInput.trim()
                                    if (clean.isNotEmpty()) {
                                        onConnectP2pPeer(clean)
                                        peerDialInput = ""
                                    }
                                },
                                enabled = !uiState.isBusy && peerDialInput.trim().isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("connect_p2p_peer_button")
                            ) {
                                Text("Connect Peer")
                            }
                            OutlinedButton(
                                onClick = onRefreshLanDiscovery,
                                enabled = !uiState.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_lan_nsd_button")
                            ) {
                                Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan LAN (NSD)")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (quorumMet) EmeraldVerified.copy(alpha = 0.5f) else AmberWarning.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Local 4-Node Pod + Network Peers",
                                style = MaterialTheme.typography.titleLarge
                            )
                            StatusPill(
                                text = if (quorumMet) "${localOnlineCount}/4 LOCAL • ${onlineNodes.size} NET" else "${localOnlineCount}/4 HALTED",
                                containerColor = if (quorumMet) EmeraldContainer else AmberContainer,
                                contentColor = if (quorumMet) EmeraldVerified else AmberWarning
                            )
                        }
                        Text(
                            text = if (quorumMet) {
                                "This device contributes 4 synced validator nodes to the shared DTRA-DLT network (${uiState.sharedPeerCount} peer install(s) active). Toggle one local node offline to test 3/4 BFT quorum."
                            } else {
                                "Local pod quorum below ${DltConsensusEngine.BFT_MIN_QUORUM}/4. Consensus sealing is paused to prevent fork divergence."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                val localOnline = uiState.validators.filter { it.isLocalDeviceNode && it.isOnline }
                                val sender = localOnline.firstOrNull() ?: uiState.validators.firstOrNull()
                                val receiver = onlineNodes.lastOrNull { it.id != sender?.id } ?: uiState.validators.lastOrNull()
                                if (sender != null && receiver != null) {
                                    onRunKemHandshake(sender, receiver)
                                }
                            },
                            enabled = !uiState.isBusy && uiState.validators.size >= 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_ml_kem_handshake_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Test ML-KEM-768 Gossip Tunnel")
                        }

                        uiState.kemHandshakeResult?.let { res ->
                            KemHandshakeResultBox(res)
                        }
                    }
                }
            }



            items(uiState.validators, key = { it.id }) { node ->
                ValidatorNodeCard(
                    node = node,
                    isBusy = uiState.isBusy,
                    onToggleOnline = { onToggleNodeOnline(node.id) },
                    onRotateKemKey = { onRotateKemKey(node.id) }
                )
            }
        }
    }

    if (showPeerQrScanner) {
        QrScannerDialog(
            mode = QrScanMode.PEER_INVITE,
            onResult = { scannedInvite ->
                peerDialInput = scannedInvite
                showPeerQrScanner = false
                Toast.makeText(context, "Peer invite QR scanned!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPeerQrScanner = false },
            testTag = "nodes_qr_scanner_dialog"
        )
    }
}

@Composable
private fun ValidatorNodeCard(
    node: ValidatorNode,
    isBusy: Boolean,
    onToggleOnline: () -> Unit,
    onRotateKemKey: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (node.isOnline) MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            else CrimsonTamper.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleLarge
                        )
                        StatusPill(
                            text = node.sigAlgorithm.displayName,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = QuantumTeal
                        )
                    }
                    Text(
                        text = if (node.isLocalDeviceNode) "${node.role} • This Device" else "${node.role} • Remote Peer (${node.ownerLabel})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = node.isOnline,
                    enabled = node.isLocalDeviceNode,
                    onCheckedChange = { onToggleOnline() },
                    modifier = Modifier.testTag("toggle_node_${node.id}")
                )
            }

            MonospaceFieldRow(
                label = "${node.sigAlgorithm.standardId} Key",
                value = node.sigFingerprint
            )
            MonospaceFieldRow(
                label = "ML-KEM-768 Transport",
                value = node.kemFingerprint
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = when {
                        !node.isOnline -> "OFFLINE"
                        node.isLocalDeviceNode -> "LOCAL VALIDATOR"
                        else -> "REMOTE PEER ONLINE"
                    },
                    containerColor = if (node.isOnline) EmeraldContainer else CrimsonContainer,
                    contentColor = if (node.isOnline) EmeraldVerified else CrimsonTamper
                )
                if (node.isLocalDeviceNode) {
                    OutlinedButton(
                        onClick = onRotateKemKey,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("rotate_kem_${node.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VpnKey,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rotate ML-KEM Key")
                    }
                }
            }
        }
    }
}

@Composable
private fun KemHandshakeResultBox(res: KemHandshakeResult) {
    Card(
        colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuantumStatusBadge(
                isValid = res.decryptedVerified,
                label = if (res.decryptedVerified) "ML-KEM-768 + AES-256-GCM VERIFIED" else "HANDSHAKE FAILED"
            )
            MonospaceFieldRow("Tunnel", "${res.senderNodeName} -> ${res.receiverNodeName}")
            MonospaceFieldRow("Encapsulation / Payload", "${res.encapsulationBytes} B / ${res.ciphertextBytes} B")
            MonospaceFieldRow("Shared Secret SHA3", res.sharedSecretSha3)
            MonospaceFieldRow("Roundtrip Time", "${"%.2f".format(res.durationMs)} ms")
        }
    }
}
