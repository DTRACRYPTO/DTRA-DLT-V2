package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.dlt.DltConsensusEngine
import com.example.dlt.KemHandshakeResult
import com.example.dlt.ValidatorNode
import com.example.ui.DltUiState
import com.example.ui.components.MonospaceFieldRow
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
    modifier: Modifier = Modifier
) {
    val onlineNodes = uiState.validators.filter { it.isOnline }
    val quorumMet = onlineNodes.size >= DltConsensusEngine.BFT_MIN_QUORUM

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
                        text = "Validator Quorum & ML-KEM",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Byzantine Fault Tolerance (${DltConsensusEngine.BFT_MIN_QUORUM}/4 required) • Post-Quantum Key Infrastructure",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                                text = "Virtual Voting BFT Quorum",
                                style = MaterialTheme.typography.titleLarge
                            )
                            StatusPill(
                                text = if (quorumMet) "${onlineNodes.size}/4 ONLINE" else "${onlineNodes.size}/4 HALTED",
                                containerColor = if (quorumMet) EmeraldContainer else AmberContainer,
                                contentColor = if (quorumMet) EmeraldVerified else AmberWarning
                            )
                        }
                        Text(
                            text = if (quorumMet) {
                                "Quorum satisfied (2f+1). Toggle any single node offline to verify Byzantine fault tolerance still seals consensus rounds."
                            } else {
                                "Quorum below ${DltConsensusEngine.BFT_MIN_QUORUM}/4. Consensus sealing is safely paused to prevent fork divergence."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                val sender = onlineNodes.firstOrNull() ?: uiState.validators.firstOrNull()
                                val receiver = onlineNodes.lastOrNull() ?: uiState.validators.lastOrNull()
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
                        text = node.role,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = node.isOnline,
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
                    text = if (node.isOnline) "ACTIVE VALIDATOR" else "OFFLINE",
                    containerColor = if (node.isOnline) EmeraldContainer else CrimsonContainer,
                    contentColor = if (node.isOnline) EmeraldVerified else CrimsonTamper
                )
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
