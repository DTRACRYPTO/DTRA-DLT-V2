package com.example.ui.screens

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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.ContractCallKind
import com.example.dlt.ContractExecutionEvent
import com.example.dlt.DtraDataNft
import com.example.dlt.DtraDeployedContract
import com.example.dlt.LearnedDefenseRule
import com.example.dlt.ProductCategory
import com.example.ui.DltUiState
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal
import com.example.ui.theme.QuantumTealContainer

@Composable
fun ContractsScreen(
    uiState: DltUiState,
    onLaunchAllContracts: () -> Unit,
    onExecuteCall: (ContractCallKind) -> Unit,
    onMintProductNft: (category: String, title: String) -> Unit,
    onResetBaseline: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contract = uiState.contractState
    val threatFraction = (contract.globalThreatScore / 100f).coerceIn(0f, 1f)
    val threatColor = when {
        contract.globalThreatScore >= 50 -> CrimsonTamper
        contract.globalThreatScore >= 25 -> AmberWarning
        else -> EmeraldVerified
    }
    var selectedCategory by remember { mutableStateOf(ProductCategory.ELECTRONICS.displayName) }
    var productTitle by remember { mutableStateOf("") }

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
                        text = "DTRA Smart Contracts",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "DAG-style Market, Tracking Escrow & CSV-to-SAFETH suite • $COPYRIGHT_SAFETH_MINISTRIES",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.55f))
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Deployed DTRA-DLT Contracts",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = COPYRIGHT_SAFETH_MINISTRIES,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldVerified
                                )
                            }
                            StatusPill(
                                text = "${contract.deployedContracts.size} LIVE",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                        }

                        contract.deployedContracts.forEach { deployed ->
                            DeployedContractCard(deployed)
                        }

                        Button(
                            onClick = onLaunchAllContracts,
                            enabled = !uiState.isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = QuantumTeal,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launch_dtra_contracts_button")
                        ) {
                            Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Launch / Upgrade All 3 Contracts on DTRA-DLT")
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, threatColor.copy(alpha = 0.55f))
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
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = QuantumTeal
                                )
                                Column {
                                    Text(
                                        text = contract.contractName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${contract.contractAddress} • ${contract.copyrightNotice}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            StatusPill(
                                text = contract.defenseMode,
                                containerColor = if (contract.globalThreatScore >= 50) CrimsonContainer else QuantumTealContainer,
                                contentColor = if (contract.globalThreatScore >= 50) CrimsonTamper else QuantumTeal
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Self-Learning Threat Pressure",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${contract.globalThreatScore}/100",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = threatColor
                                )
                            }
                            LinearProgressIndicator(
                                progress = { threatFraction },
                                color = threatColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                        }

                        MonospaceFieldRow("Reentrancy Mutex", if (contract.reentrancyLockArmed) "CEI ARMED" else "OPEN")
                        MonospaceFieldRow("Monotonic Nonce", "${contract.currentNonce}")
                        MonospaceFieldRow("Adaptive Gas Cap", "${contract.adaptiveGasLimit} gas")
                        MonospaceFieldRow("Adaptive Payload Cap", formatBytes(contract.maxPayloadBytesCap))
                        MonospaceFieldRow(
                            "Calls / Blocked Exploits",
                            "${contract.verifiedCallsCount} verified • ${contract.blockedThreatsCount} blocked"
                        )

                        if (contract.globalThreatScore > 15 || contract.adaptiveGasLimit < 250_000L) {
                            OutlinedButton(
                                onClick = onResetBaseline,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reset_contract_baseline_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Recalibrate Defense Baseline")
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BugReport,
                                contentDescription = null,
                                tint = AmberWarning
                            )
                            Column {
                                Text(
                                    text = "Smart Contract Execution & Threat Lab",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Execute Market/Escrow/CSV calls or simulate attacks to tighten guards",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ContractCallKind.entries.forEach { kind ->
                            val isAttack = kind.isAttackSimulation
                            Button(
                                onClick = { onExecuteCall(kind) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAttack) CrimsonContainer else EmeraldVerified,
                                    contentColor = if (isAttack) CrimsonTamper else ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("contract_probe_${kind.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = kind.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isAttack) "PROBE" else "EXECUTE",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Product NFT Contract Minting",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "All NFTs represent verified Products (Books, Electronics, Games, TVs). Minted via ${contract.dappRpcEndpoint} • $COPYRIGHT_SAFETH_MINISTRIES.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProductCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat.displayName,
                                    onClick = { selectedCategory = cat.displayName },
                                    label = { Text(cat.displayName) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = productTitle,
                            onValueChange = { productTitle = it },
                            label = { Text("Product Name (e.g. Nintendo Switch OLED)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contract_product_title_input")
                        )
                        Button(
                            onClick = {
                                onMintProductNft(
                                    selectedCategory,
                                    productTitle.ifBlank { "$selectedCategory Certified Product" }
                                )
                                productTitle = ""
                            },
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("issue_dapp_certificate_button")
                        ) {
                            Text("Mint $selectedCategory Product NFT")
                        }
                        contract.mintedNfts.take(4).forEach { nft ->
                            DappNftRow(nft)
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = QuantumTeal
                    )
                    Text(
                        text = "Self-Learned Defense Rules (${contract.learnedRules.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            items(contract.learnedRules, key = { it.id }) { rule ->
                LearnedRuleCard(rule)
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Contract Execution & Mitigation Log",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            items(contract.executionLog, key = { it.id }) { evt ->
                ContractEventCard(evt)
            }
        }
    }
}

@Composable
private fun DeployedContractCard(deployed: DtraDeployedContract) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = deployed.contractName,
                    style = MaterialTheme.typography.titleSmall,
                    color = QuantumTeal
                )
                StatusPill(
                    text = "ROUND #${deployed.launchRound}",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }
            Text(
                text = "${deployed.module.title} • ${deployed.contractAddress}",
                style = MaterialTheme.typography.labelMedium
            )
            Text(
                text = deployed.module.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MonospaceFieldRow(
                "Bytecode SHA3 • Copyright",
                "${deployed.bytecodeSha3.take(14)}... • ${deployed.copyrightOwner}"
            )
        }
    }
}

@Composable
private fun LearnedRuleCard(rule: LearnedDefenseRule) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rule.triggerPattern,
                    style = MaterialTheme.typography.titleSmall,
                    color = QuantumTeal
                )
                StatusPill(
                    text = "${rule.hitCount} hit${if (rule.hitCount == 1) "" else "s"}",
                    containerColor = if (rule.hitCount > 0) AmberContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (rule.hitCount > 0) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = rule.adaptiveAction,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContractEventCard(evt: ContractExecutionEvent) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (evt.allowed) EmeraldVerified.copy(alpha = 0.35f) else CrimsonTamper.copy(alpha = 0.55f)
        )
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (evt.allowed) Icons.Filled.CheckCircle else Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (evt.allowed) EmeraldVerified else CrimsonTamper,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = evt.callKind.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = if (evt.allowed) "ALLOWED" else "BLOCKED",
                    containerColor = if (evt.allowed) EmeraldContainer else CrimsonContainer,
                    contentColor = if (evt.allowed) EmeraldVerified else CrimsonTamper
                )
            }
            evt.blockedReason?.let { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonTamper
                )
            }
            Text(
                text = "Adaptation: ${evt.adaptiveAdjustment}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MonospaceFieldRow(
                label = "Nonce ${evt.nonce} • Gas ${evt.gasUsed}/${evt.gasLimit}",
                value = "SHA3 ${evt.eventHashSha3} • ${formatTimestamp(evt.timestampMillis)}"
            )
        }
    }
}

@Composable
private fun DappNftRow(nft: DtraDataNft) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${nft.tokenId} • ${nft.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = QuantumTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    text = nft.productCategory,
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }
            Text(
                text = "${nft.copyrightNotice} • Owner: ${nft.ownerAddress}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
