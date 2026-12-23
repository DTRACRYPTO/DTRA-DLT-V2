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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.p2p.TransportPrivacyPolicy
import com.example.ui.components.GatedPeerInviteCard
import com.example.ui.components.QuantumStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TransportPrivacyGateBanner
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    onConnectOrbot: (Boolean) -> Unit = {},
    onSetStrictTorOnly: (Boolean) -> Unit = {},
    onSetTransportPolicy: (TransportPrivacyPolicy) -> Unit = {},
    onSetSuppressMdns: (Boolean) -> Unit = {},
    onSetCoverTrafficEnabled: (Boolean) -> Unit = {},
    onConfigurePrivacyLock: (primaryPin: String, duressPin: String?, biometricEnabled: Boolean) -> Result<Unit> = { _, _, _ -> Result.success(Unit) },
    onDisablePrivacyLock: () -> Unit = {},
    onLockAppNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var peerDialInput by remember { mutableStateOf("") }
    var showPeerQrScanner by remember { mutableStateOf(false) }
    var showPrivacyLockDialog by remember { mutableStateOf(false) }
    var showClearnetOverrideConfirm by remember { mutableStateOf(false) }
    val onlineNodes = uiState.validators.filter { it.isOnline }
    val localOnlineCount = uiState.validators.count { it.isLocalDeviceNode && it.isOnline }
    val quorumMet = localOnlineCount >= DltConsensusEngine.BFT_MIN_QUORUM
    val mesh = uiState.p2pMeshStatus

    if (showClearnetOverrideConfirm) {
        AlertDialog(
            onDismissRequest = { showClearnetOverrideConfirm = false },
            title = { Text("Allow Clear-Net Fallback?") },
            text = {
                Text(
                    "Disabling the Fail-Closed Gate lets DTRA Quantum broadcast over direct TCP when Tor/I2P is offline. Peers and ISPs will see your real IP address and can link it to your network activity."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearnetOverrideConfirm = false
                        onSetTransportPolicy(TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE)
                    },
                    modifier = Modifier.testTag("confirm_clearnet_override_button")
                ) {
                    Text("Expose IP (Override)", color = CrimsonTamper)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearnetOverrideConfirm = false }) {
                    Text("Stay Fail-Closed")
                }
            }
        )
    }

    if (showPrivacyLockDialog) {
        PrivacyLockSetupDialog(
            uiState = uiState,
            onSave = { primary, duress, bio ->
                onConfigurePrivacyLock(primary, duress, bio)
            },
            onDisable = {
                onDisablePrivacyLock()
                showPrivacyLockDialog = false
            },
            onDismiss = { showPrivacyLockDialog = false }
        )
    }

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

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                if (mesh.isOnionProxyBound) EmeraldVerified.copy(alpha = 0.55f)
                                else AmberWarning.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Tor / Orbot & I2P Proxy",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            StatusPill(
                                                text = if (mesh.isOnionProxyBound) "BOUND" else "NO PROXY",
                                                containerColor = if (mesh.isOnionProxyBound) EmeraldContainer else AmberContainer,
                                                contentColor = if (mesh.isOnionProxyBound) EmeraldVerified else AmberWarning
                                            )
                                        }
                                        Text(
                                            text = mesh.onionProxyLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onConnectOrbot(true) },
                                        modifier = Modifier.testTag("connect_orbot_button")
                                    ) {
                                        Text(if (mesh.isOnionProxyBound) "Re-check" else "Connect Orbot")
                                    }
                                }
                                Text(
                                    text = "Auto-probes Orbot (:9050 / [::1]:9050), :9150, and I2P (:4447) via SOCKS5 handshake. LAN Wi-Fi peers bypass the proxy automatically so local sync stays connected.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        TransportPrivacyGateBanner(
                            uiState = uiState,
                            onConnectOrbot = onConnectOrbot,
                            onSetTransportPolicy = onSetTransportPolicy
                        )

                        GatedPeerInviteCard(
                            gatedInvite = uiState.gatedPeerInvite,
                            onConnectOrbot = onConnectOrbot,
                            testTagPrefix = "nodes_invite"
                        )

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
                HardenedPrivacyControlsCard(
                    uiState = uiState,
                    onSetStrictTorOnly = onSetStrictTorOnly,
                    onSetTransportPolicy = onSetTransportPolicy,
                    onRequestClearnetOverride = { showClearnetOverrideConfirm = true },
                    onSetSuppressMdns = onSetSuppressMdns,
                    onSetCoverTrafficEnabled = onSetCoverTrafficEnabled,
                    onOpenLockSetup = { showPrivacyLockDialog = true },
                    onLockNow = onLockAppNow
                )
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

@Composable
private fun HardenedPrivacyControlsCard(
    uiState: DltUiState,
    onSetStrictTorOnly: (Boolean) -> Unit,
    onSetTransportPolicy: (TransportPrivacyPolicy) -> Unit,
    onRequestClearnetOverride: () -> Unit,
    onSetSuppressMdns: (Boolean) -> Unit,
    onSetCoverTrafficEnabled: (Boolean) -> Unit,
    onOpenLockSetup: () -> Unit,
    onLockNow: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.5f)),
        modifier = Modifier.testTag("hardened_privacy_controls_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = EmeraldVerified)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mainnet Privacy & Vault Hardening",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "SQLCipher=${if (uiState.isSqlCipherEnabled) "ON" else "DEV_FALLBACK"} • Encrypted NFT Vault • Incognito IME ON",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Transport Privacy Policy", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TransportPrivacyPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = uiState.transportPolicy == policy,
                            onClick = {
                                if (policy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE &&
                                    uiState.transportPolicy != policy
                                ) {
                                    onRequestClearnetOverride()
                                } else {
                                    onSetTransportPolicy(policy)
                                }
                            },
                            label = { Text(policy.shortBadge) },
                            modifier = Modifier.testTag("transport_policy_${policy.storageKey.lowercase()}")
                        )
                    }
                }
                Text(
                    text = uiState.transportPolicy.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.transportPolicy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE) {
                        CrimsonTamper
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strict Tor-Only Kill Switch", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Block all direct clearnet & LAN sockets + external HTTPS if Tor :9050 is offline.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.strictTorOnly,
                    onCheckedChange = onSetStrictTorOnly,
                    modifier = Modifier.testTag("strict_tor_only_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Suppress LAN mDNS Broadcasts", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Stop advertising _dtra-pqc._tcp. on local Wi-Fi routers.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.suppressMdnsDiscovery || uiState.strictTorOnly,
                    enabled = !uiState.strictTorOnly,
                    onCheckedChange = onSetSuppressMdns,
                    modifier = Modifier.testTag("suppress_mdns_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dandelion++ Cover Traffic", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Fixed-bucket jittered decoy envelopes (${uiState.p2pMeshStatus.coverPacketsRelayed} relayed).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.coverTrafficEnabled,
                    onCheckedChange = onSetCoverTrafficEnabled,
                    modifier = Modifier.testTag("cover_traffic_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenLockSetup,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("configure_privacy_lock_button")
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (uiState.hasPrivacyPinConfigured) "Update PIN / Duress" else "Set PIN & Duress")
                }
                if (uiState.hasPrivacyPinConfigured) {
                    Button(
                        onClick = onLockNow,
                        modifier = Modifier.testTag("lock_app_now_button")
                    ) {
                        Text("Lock Vault")
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyLockSetupDialog(
    uiState: DltUiState,
    onSave: (primaryPin: String, duressPin: String?, biometricEnabled: Boolean) -> Result<Unit>,
    onDisable: () -> Unit,
    onDismiss: () -> Unit
) {
    var primaryPin by remember { mutableStateOf("") }
    var duressPin by remember { mutableStateOf("") }
    var biometricEnabled by remember { mutableStateOf(uiState.isBiometricLockEnabled) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = QuantumTeal)
        },
        title = {
            Text("App Privacy Lock & Duress PIN")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Set a 4–12 digit Unlock PIN. Optionally set a separate Duress Wipe PIN that silently purges ephemeral RAM chats, stops the Price API, and locks down into Tor-Only mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = primaryPin,
                    onValueChange = {
                        primaryPin = it
                        errorText = null
                    },
                    label = { Text("Primary Unlock PIN (4–12 digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        autoCorrectEnabled = false
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_primary_pin_input")
                )
                OutlinedTextField(
                    value = duressPin,
                    onValueChange = {
                        duressPin = it
                        errorText = null
                    },
                    label = { Text("Optional Duress Wipe PIN (must differ)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                        autoCorrectEnabled = false
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_duress_pin_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow Biometric Unlock", style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = biometricEnabled,
                        onCheckedChange = { biometricEnabled = it },
                        modifier = Modifier.testTag("setup_biometric_switch")
                    )
                }
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonTamper
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (uiState.hasPrivacyPinConfigured) {
                    TextButton(
                        onClick = onDisable,
                        modifier = Modifier.testTag("disable_privacy_lock_button")
                    ) {
                        Text("Remove Lock", color = CrimsonTamper)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = onSave(primaryPin, duressPin.ifBlank { null }, biometricEnabled)
                    res.onSuccess { onDismiss() }
                        .onFailure { err -> errorText = err.message ?: "Invalid PIN settings" }
                },
                enabled = primaryPin.isNotBlank(),
                modifier = Modifier.testTag("save_privacy_lock_button")
            ) {
                Text("Save Lock")
            }
        }
    )
}
