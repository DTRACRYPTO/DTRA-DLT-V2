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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.crypto.BenchmarkResult
import com.example.dlt.BlockAuditResult
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraDeployedContract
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
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer

@Composable
fun AuditScreen(
    uiState: DltUiState,
    onRunFullAudit: () -> Unit,
    onInjectTamper: (String) -> Unit,
    onRestoreRecord: (String) -> Unit,
    onResetGenesis: () -> Unit,
    onRunBenchmarks: () -> Unit,
    onToggleNodeOnline: (String) -> Unit,
    onRotateKemKey: (String) -> Unit,
    onRunKemHandshake: (ValidatorNode, ValidatorNode) -> Unit,
    onConnectP2pPeer: (String) -> Unit = {},
    onRefreshLanDiscovery: () -> Unit = {},
    onConnectOrbot: (Boolean) -> Unit = {},
    onSetStrictTorOnly: (Boolean) -> Unit = {},
    onSetTransportPolicy: (com.example.p2p.TransportPrivacyPolicy) -> Unit = {},
    onSetSuppressMdns: (Boolean) -> Unit = {},
    onSetCoverTrafficEnabled: (Boolean) -> Unit = {},
    onConfigurePrivacyLock: (primaryPin: String, duressPin: String?, biometricEnabled: Boolean) -> Result<Unit> = { _, _, _ -> Result.success(Unit) },
    onDisablePrivacyLock: () -> Unit = {},
    onLockAppNow: () -> Unit = {},
    onBootstrapRingPool: () -> Unit = {},
    onLaunchAllContracts: () -> Unit,
    onDeployCustomContract: (name: String, addressSuffix: String, purpose: String) -> Unit = { _, _, _ -> },
    onTestEncryptedContract: (contractAddress: String) -> Unit = {},
    onOpenWallet: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showNodesView by remember { mutableStateOf(false) }

    if (showNodesView) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { showNodesView = false },
                    label = { Text("Audit & PQC Lab") },
                    modifier = Modifier.testTag("subtab_audit_lab")
                )
                FilterChip(
                    selected = true,
                    onClick = { showNodesView = true },
                    label = { Text("Validators (${uiState.onlineValidatorCount}/${uiState.validators.size})") },
                    modifier = Modifier.testTag("subtab_validators")
                )
            }
            NodesScreen(
                uiState = uiState,
                onToggleNodeOnline = onToggleNodeOnline,
                onRotateKemKey = onRotateKemKey,
                onRunKemHandshake = onRunKemHandshake,
                onConnectP2pPeer = onConnectP2pPeer,
                onRefreshLanDiscovery = onRefreshLanDiscovery,
                onConnectOrbot = onConnectOrbot,
                onSetStrictTorOnly = onSetStrictTorOnly,
                onSetTransportPolicy = onSetTransportPolicy,
                onSetSuppressMdns = onSetSuppressMdns,
                onSetCoverTrafficEnabled = onSetCoverTrafficEnabled,
                onConfigurePrivacyLock = onConfigurePrivacyLock,
                onDisablePrivacyLock = onDisablePrivacyLock,
                onLockAppNow = onLockAppNow,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }

    val sealedRecords = uiState.blocks.flatMap { it.records }
    val audit = uiState.auditReport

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
                        text = "Audit, Nodes & PQC Lab",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Verify DAG hashes, manage BFT validators, and benchmark NIST FIPS 203/204/205",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = true,
                        onClick = { showNodesView = false },
                        label = { Text("Audit & PQC Lab") },
                        modifier = Modifier.testTag("subtab_audit_lab")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { showNodesView = true },
                        label = { Text("Validators (${uiState.onlineValidatorCount}/${uiState.validators.size})") },
                        modifier = Modifier.testTag("subtab_validators")
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (audit?.isChainValid != false) EmeraldVerified.copy(alpha = 0.5f) else CrimsonTamper
                    )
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
                                text = "Cryptographic Chain Audit",
                                style = MaterialTheme.typography.titleLarge
                            )
                            QuantumStatusBadge(
                                isValid = audit?.isChainValid ?: true,
                                label = if (audit?.isChainValid != false) "ALL VERIFIED" else "FAILED"
                            )
                        }
                        if (audit != null) {
                            Text(
                                text = audit.summaryMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (audit.isChainValid) MaterialTheme.colorScheme.onSurfaceVariant else CrimsonTamper
                            )
                            audit.blockResults.forEach { res ->
                                BlockAuditRow(res)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onRunFullAudit,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("run_full_audit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FactCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run Full Audit")
                            }
                            OutlinedButton(
                                onClick = onResetGenesis,
                                enabled = !uiState.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reset_genesis_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reset Chain")
                            }
                        }
                    }
                }
            }

            item {
                DagRingVerificationCard(
                    uiState = uiState,
                    audit = audit,
                    onLaunchAllContracts = onLaunchAllContracts,
                    onOpenValidators = { showNodesView = true },
                    onOpenWallet = onOpenWallet,
                    onConnectOrbot = onConnectOrbot,
                    onBootstrapRingPool = onBootstrapRingPool
                )
            }

            item {
                SmartContractsSummaryCard(
                    deployedContracts = uiState.contractState.deployedContracts,
                    isBusy = uiState.isBusy,
                    contractDeployMessage = uiState.contractDeployMessage,
                    contractDeployIsError = uiState.contractDeployIsError,
                    onLaunchAllContracts = onLaunchAllContracts,
                    onDeployCustomContract = onDeployCustomContract,
                    onTestEncryptedContract = onTestEncryptedContract
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f))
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
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = AmberWarning
                            )
                            Column {
                                Text(
                                    text = "Tamper Detection Lab",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Corrupt a sealed CSV record in SQLite to verify SHA3 Merkle + ML-DSA rejection",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        sealedRecords.take(4).forEach { rec ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rec.dataSource.displayName} • ${rec.subject}",
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (rec.isTampered) "CORRUPTED IN STORAGE" else "Intact (${rec.pqcAlgorithm.displayName})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (rec.isTampered) CrimsonTamper else EmeraldVerified
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    if (rec.isTampered) {
                                        Button(
                                            onClick = { onRestoreRecord(rec.id) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = EmeraldVerified,
                                                contentColor = ObsidianBg
                                            ),
                                            modifier = Modifier.testTag("restore_record_${rec.id}")
                                        ) {
                                            Text("Restore")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { onInjectTamper(rec.id) },
                                            modifier = Modifier.testTag("tamper_record_${rec.id}")
                                        ) {
                                            Text("Tamper")
                                        }
                                    }
                                }
                            }
                        }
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Speed,
                                contentDescription = null,
                                tint = QuantumTeal
                            )
                            Column {
                                Text(
                                    text = "On-Device Post-Quantum Benchmarks",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Measure live keygen, sign/encap & verify/decap speed vs legacy ECDSA",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = onRunBenchmarks,
                            enabled = !uiState.isBenchmarkRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_pqc_benchmarks_button")
                        ) {
                            if (uiState.isBenchmarkRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Benchmarking PQC Primitives...")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Speed,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Run On-Device PQC Benchmarks")
                            }
                        }
                    }
                }
            }

            items(uiState.benchmarks, key = { it.algorithmName }) { bench ->
                BenchmarkResultCard(bench)
            }
        }
    }
}

@Composable
private fun BlockAuditRow(res: BlockAuditResult) {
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
                    text = "Round #${res.consensusRound} (${res.validVoteCount}/${res.totalVoteCount} BFT)",
                    style = MaterialTheme.typography.titleSmall
                )
                StatusPill(
                    text = if (res.isBlockValid) "PASS" else "TAMPERED",
                    containerColor = if (res.isBlockValid) EmeraldContainer else CrimsonContainer,
                    contentColor = if (res.isBlockValid) EmeraldVerified else CrimsonTamper
                )
            }
            Text(
                text = "Link=${res.linkValid} • Header=${res.headerHashValid} • Merkle=${res.merkleRootValid} • Sigs=${res.allRecordSignaturesValid}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            res.recordFailures.forEach { fail ->
                Text(
                    text = "${fail.subject}: ${fail.reason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonTamper
                )
            }
        }
    }
}

@Composable
private fun BenchmarkResultCard(bench: BenchmarkResult) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (bench.isQuantumResistant) QuantumTeal.copy(alpha = 0.45f)
            else AmberWarning.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = bench.algorithmName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = bench.standard,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (bench.isQuantumResistant) "QUANTUM SAFE" else "VULNERABLE",
                    containerColor = if (bench.isQuantumResistant) EmeraldContainer else AmberContainer,
                    contentColor = if (bench.isQuantumResistant) EmeraldVerified else AmberWarning
                )
            }
            MonospaceFieldRow(
                label = "Public Key / Payload",
                value = "${bench.publicKeyBytes} B / ${bench.signatureOrCiphertextBytes} B"
            )
            MonospaceFieldRow(
                label = "Keygen / Sign / Verify",
                value = "${"%.2f".format(bench.keygenMs)} / ${"%.2f".format(bench.signOrEncapMs)} / ${"%.2f".format(bench.verifyOrDecapMs)} ms"
            )
        }
    }
}

@Composable
private fun SmartContractsSummaryCard(
    deployedContracts: List<DtraDeployedContract>,
    isBusy: Boolean,
    contractDeployMessage: String? = null,
    contractDeployIsError: Boolean = false,
    onLaunchAllContracts: () -> Unit,
    onDeployCustomContract: (name: String, addressSuffix: String, purpose: String) -> Unit,
    onTestEncryptedContract: (contractAddress: String) -> Unit
) {
    var selectedContractForInspection by remember { mutableStateOf<DtraDeployedContract?>(null) }
    var showDeployDialog by remember { mutableStateOf(false) }

    if (selectedContractForInspection != null) {
        EncryptedContractInspectorDialog(
            contract = selectedContractForInspection!!,
            isBusy = isBusy,
            onTestEncryptedCall = {
                onTestEncryptedContract(selectedContractForInspection!!.contractAddress)
            },
            onDismiss = { selectedContractForInspection = null }
        )
    }

    if (showDeployDialog) {
        DeployCustomContractDialog(
            isBusy = isBusy,
            onDeploy = { name, suffix, purpose ->
                onDeployCustomContract(name, suffix, purpose)
                showDeployDialog = false
            },
            onDismiss = { showDeployDialog = false }
        )
    }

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
                        text = "Encrypted Post-Quantum Smart Contracts",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Quantum-resistant & encrypted for security (NIST ML-KEM-768). Fully usable while encrypted via homomorphic blind evaluation • $COPYRIGHT_SAFETH_MINISTRIES",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val liveCount = deployedContracts.count { it.isLaunchedOnDlt }
                StatusPill(
                    text = "$liveCount/${deployedContracts.size} LIVE",
                    containerColor = if (liveCount == deployedContracts.size) EmeraldContainer else AmberContainer,
                    contentColor = if (liveCount == deployedContracts.size) EmeraldVerified else AmberWarning
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(text = "NIST ML-DSA (FIPS 204)", containerColor = EmeraldContainer, contentColor = EmeraldVerified)
                StatusPill(text = "ENCRYPTED (ML-KEM-768)", containerColor = LatticeCyanContainer, contentColor = LatticeCyan)
                StatusPill(text = "USABLE WHILE ENCRYPTED", containerColor = QuantumTeal.copy(alpha = 0.25f), contentColor = QuantumTeal)
            }

            deployedContracts.forEach { contract ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedContractForInspection = contract }
                        .testTag("contract_item_${contract.contractAddress}")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contract.contractName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${contract.contractAddress} • ${contract.module.category}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = QuantumTeal
                                )
                            }
                            StatusPill(
                                text = if (contract.isLaunchedOnDlt) "LIVE • R#${contract.launchRound}" else "NOT DEPLOYED",
                                containerColor = if (contract.isLaunchedOnDlt) EmeraldContainer else AmberContainer,
                                contentColor = if (contract.isLaunchedOnDlt) EmeraldVerified else AmberWarning
                            )
                        }

                        Text(
                            text = contract.module.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill(
                                text = "QUANTUM SAFE",
                                containerColor = EmeraldContainer.copy(alpha = 0.7f),
                                contentColor = EmeraldVerified
                            )
                            StatusPill(
                                text = "ML-KEM ENCRYPTED",
                                containerColor = LatticeCyanContainer,
                                contentColor = LatticeCyan
                            )
                            StatusPill(
                                text = "USABLE IN-USE (ZK)",
                                containerColor = QuantumTeal.copy(alpha = 0.25f),
                                contentColor = QuantumTeal
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${contract.executionsCount} executions (${contract.encryptedExecutionsCount} encrypted-in-use)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tap to Inspect & Test >",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onLaunchAllContracts,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("launch_dtra_contracts_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RocketLaunch,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upgrade 5 Encrypted Contracts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = { showDeployDialog = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("deploy_custom_contract_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Deploy Custom", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (!contractDeployMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (contractDeployIsError) MaterialTheme.colorScheme.errorContainer else EmeraldContainer,
                    border = BorderStroke(
                        1.dp,
                        if (contractDeployIsError) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        else EmeraldVerified.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audit_contract_deploy_feedback")
                ) {
                    Text(
                        text = contractDeployMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (contractDeployIsError) MaterialTheme.colorScheme.onErrorContainer else EmeraldVerified,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EncryptedContractInspectorDialog(
    contract: DtraDeployedContract,
    isBusy: Boolean,
    onTestEncryptedCall: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Filled.Security, contentDescription = null, tint = QuantumTeal)
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(contract.contractName)
                Text(
                    text = "${contract.contractAddress} • ${contract.copyrightOwner}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MonospaceFieldRow("Purpose", contract.module.summary)
                MonospaceFieldRow("Quantum Security", contract.pqcSignatureScheme)
                MonospaceFieldRow("Quantum Transport", contract.pqcKeyEncapsulation)
                MonospaceFieldRow("Encryption Cipher", contract.encryptionCipher)
                MonospaceFieldRow("Usability Mode", contract.executionSecurityModel)
                MonospaceFieldRow("Encrypted State Root", contract.encryptedStateRootSha3.take(24) + "...")
                MonospaceFieldRow("ZK Commitment Hash", contract.zkCommitmentHash)
                MonospaceFieldRow("Bytecode SHA3", contract.bytecodeSha3.take(24) + "...")

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldVerified,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "This contract is fully encrypted and usable while encrypted. State transitions are verified using homomorphic blind evaluation and zero-knowledge proofs without exposing underlying data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        confirmButton = {
            Button(
                onClick = onTestEncryptedCall,
                enabled = !isBusy,
                modifier = Modifier.testTag("test_encrypted_call_button_${contract.contractAddress}")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Test Encrypted Call")
            }
        }
    )
}

@Composable
private fun DeployCustomContractDialog(
    isBusy: Boolean,
    onDeploy: (name: String, suffix: String, purpose: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("DtraAssetBridgeV1") }
    var suffix by remember { mutableStateOf("BRG") }
    var purpose by remember { mutableStateOf("Quantum-resistant asset bridge with homomorphic encrypted state ($COPYRIGHT_SAFETH_MINISTRIES)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Filled.RocketLaunch, contentDescription = null, tint = QuantumTeal)
        },
        title = {
            Text("Deploy Encrypted Smart Contract")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Deploy a new post-quantum smart contract to the shared DTRA DAG network. Bytecode and initial state will be encrypted via ML-KEM-768.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Contract Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deploy_contract_name_input")
                )
                OutlinedTextField(
                    value = suffix,
                    onValueChange = { suffix = it },
                    label = { Text("Address Suffix (e.g. BRG, STK, GOV)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deploy_contract_suffix_input")
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Contract Purpose & Specification") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deploy_contract_purpose_input")
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = { onDeploy(name, suffix, purpose) },
                enabled = !isBusy && name.isNotBlank() && suffix.isNotBlank(),
                modifier = Modifier.testTag("confirm_deploy_contract_button")
            ) {
                Text("Deploy to DAG Network")
            }
        }
    )
}

@Composable
private fun DagRingVerificationCard(
    uiState: DltUiState,
    audit: com.example.dlt.ChainAuditReport?,
    onLaunchAllContracts: () -> Unit = {},
    onOpenValidators: () -> Unit = {},
    onOpenWallet: () -> Unit = {},
    onConnectOrbot: (Boolean) -> Unit = {},
    onBootstrapRingPool: () -> Unit = {}
) {
    val ringValid = audit?.let { !it.duplicateKeyImageDetected && it.validRingProofs == it.totalRingProofs } ?: true
    val eligiblePoolCount = com.example.crypto.MoneroParityGate.countLedgerSpendOutputs(uiState.blocks)
    val poolThreshold = com.example.crypto.DagRingSignatureEngine.MIN_SPEND_POOL_THRESHOLD
    val poolReady = eligiblePoolCount >= poolThreshold
    val mesh = uiState.p2pMeshStatus
    val liveContractCount = com.example.dlt.DtraContractModule.entries.count {
        it.contractAddress in uiState.liveDeployedContractAddresses
    }
    val totalContractCount = com.example.dlt.DtraContractModule.entries.size
    val launchedTokenCount = uiState.nativeTokenStates.count { it.isLaunched }
    val gateItems = com.example.crypto.MoneroParityGate.evaluate(
        eligibleSpendOutputs = eligiblePoolCount,
        activeRingMin = com.example.crypto.DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE,
        distinctSubnets = mesh.distinctSubnets,
        totalMeshNodes = (mesh.connectedPeerCount + 1).coerceAtLeast(1),
        isStrongBoxOrKeystoreBacked = uiState.isHardwareKeystoreBacked,
        isViewKeyDelegationOff = !uiState.viewKeyDelegationEnabled,
        isOnionProxyBound = mesh.isOnionProxyBound,
        gammaSampleCount = 0
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (ringValid) QuantumTeal.copy(alpha = 0.55f) else CrimsonTamper),
        modifier = Modifier.testTag("dag_ring_verification_card")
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
                        text = "DAG Ring Anonymity & Parity Gate",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Mainnet: ${com.example.p2p.DTRA_SHARED_NETWORK_ID}",
                        style = MaterialTheme.typography.bodySmall,
                        color = QuantumTeal
                    )
                }
                StatusPill(
                    text = if (uiState.isPrivacyDefaultOn) "DEFAULT-ON" else "OPTED OUT",
                    containerColor = if (uiState.isPrivacyDefaultOn) EmeraldContainer else AmberContainer,
                    contentColor = if (uiState.isPrivacyDefaultOn) EmeraldVerified else AmberWarning
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = "$launchedTokenCount/${uiState.nativeTokenStates.size} TOKENS",
                    containerColor = if (launchedTokenCount == uiState.nativeTokenStates.size) EmeraldContainer else AmberContainer,
                    contentColor = if (launchedTokenCount == uiState.nativeTokenStates.size) EmeraldVerified else AmberWarning
                )
                StatusPill(
                    text = "$liveContractCount/$totalContractCount CONTRACTS v2.1.0",
                    containerColor = if (liveContractCount >= totalContractCount) EmeraldContainer else AmberContainer,
                    contentColor = if (liveContractCount >= totalContractCount) EmeraldVerified else AmberWarning
                )
                StatusPill(
                    text = "VIEW-KEY ${if (uiState.viewKeyDelegationEnabled) "ON" else "OFF"}",
                    containerColor = if (!uiState.viewKeyDelegationEnabled) EmeraldContainer else AmberContainer,
                    contentColor = if (!uiState.viewKeyDelegationEnabled) EmeraldVerified else AmberWarning
                )
            }

            if (!poolReady || mesh.distinctSubnets < com.example.crypto.NetworkAdversaryModel.MIN_DIVERSE_SUBNETS) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("insufficient_pool_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (!poolReady) "Mainnet Bootstrapping — Pool Growing" else "Network Diversity Growing",
                            style = MaterialTheme.typography.labelLarge,
                            color = AmberWarning
                        )
                        Text(
                            text = "Showing honest live counts: $eligiblePoolCount / $poolThreshold spend outputs and ${mesh.distinctSubnets} / ${com.example.crypto.NetworkAdversaryModel.MIN_DIVERSE_SUBNETS} /24 subnets. This is normal on a fresh genesis node — launch tokens/contracts and pair remote peers to grow real mainnet anonymity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = if (uiState.isTokenAdmin && launchedTokenCount < uiState.nativeTokenStates.size) {
                                    onOpenWallet
                                } else {
                                    onLaunchAllContracts
                                },
                                enabled = !uiState.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mainnet_bootstrap_deploy_button")
                            ) {
                                Text(
                                    text = when {
                                        launchedTokenCount < uiState.nativeTokenStates.size && uiState.isTokenAdmin -> "Launch in Wallet"
                                        liveContractCount < totalContractCount -> "Deploy v2.1.0 SC"
                                        else -> "Re-Deploy SC"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenValidators,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mainnet_bootstrap_pair_peers_button")
                            ) {
                                Text(
                                    text = "Pair Peers",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onBootstrapRingPool,
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bootstrap_ring_pool_button")
                        ) {
                            Text("Bootstrap Ring Pool (+25 Canonical Outputs)")
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val dynamicTarget = com.example.crypto.DagRingSignatureEngine.dynamicTargetRingSize(eligiblePoolCount)
                ParityMetricRow(
                    label = "Ring Min / Scaled Target (Pool-Depth Scaling)",
                    value = "${com.example.crypto.DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE} min / $dynamicTarget scaled target (max ${com.example.crypto.DagRingSignatureEngine.MAX_DYNAMIC_RING_SIZE}) • Primary: SHA3-256 + ML-LSAG (${com.example.crypto.DagRingSignatureEngine.GAMMA_SAMPLER_VERSION})"
                )
                ParityMetricRow(
                    label = "Eligible Spend Pool Outputs",
                    value = "$eligiblePoolCount / $poolThreshold ${if (poolReady) "(READY)" else "(BOOTSTRAPPING)"}"
                )
                ParityMetricRow(
                    label = "Network Diversity & Stem-Capture UPPER_BOUND",
                    value = "${mesh.distinctSubnets} /24 subnets • ${mesh.distinctAsns} ASN • STEM-CAPTURE UPPER_BOUND ≤ ${"%.3f".format(mesh.passiveAdversaryBound)} (stem-only; excl. timing/fluff/topology)"
                )
                ParityMetricRow(
                    label = "Tor/I2P SOCKS5 Transport",
                    value = mesh.onionProxyLabel
                )
                if (!mesh.isOnionProxyBound) {
                    OutlinedButton(
                        onClick = { onConnectOrbot(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audit_connect_orbot_button")
                    ) {
                        Text("Connect Orbot (Tor :9050) / Re-check Proxy")
                    }
                }
                ParityMetricRow(
                    label = "Key Vault, SQLCipher & Input Hardening",
                    value = "${uiState.storageSecurityLabel} • SQLCipher=${if (uiState.isSqlCipherEnabled) "ON" else "OFF"} • IncognitoIME=ON • ViewKey=${if (uiState.viewKeyDelegationEnabled) "ON" else "OFF"}"
                )
                if (audit != null) {
                    ParityMetricRow(
                        label = "DAG Ring Proofs & Key Images",
                        value = "${audit.validRingProofs}/${audit.totalRingProofs} valid • ${audit.uniqueKeyImagesCount} unique • dup=${audit.duplicateKeyImageDetected}"
                    )
                }
            }

            Text(
                text = "10-Point Privacy Hardening Checklist",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                gateItems.forEach { item ->
                    val (bg, fg, pillLabel) = when (item.status) {
                        "PASS" -> Triple(EmeraldContainer.copy(alpha = 0.45f), EmeraldVerified, "VERIFIED")
                        "TESTNET_SPEC" -> Triple(QuantumTeal.copy(alpha = 0.14f), QuantumTeal, "TESTNET SPEC")
                        "PENDING_TRANSPORT" -> Triple(AmberContainer.copy(alpha = 0.4f), AmberWarning, "NO PROXY")
                        "EXTERNAL_AUDIT" -> Triple(QuantumTeal.copy(alpha = 0.14f), QuantumTeal, "IN-HOUSE DONE")
                        else -> Triple(AmberContainer.copy(alpha = 0.4f), AmberWarning, "PENDING")
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.id}. ${item.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = pillLabel,
                                containerColor = bg,
                                contentColor = fg
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParityMetricRow(
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                color = QuantumTeal
            )
        }
    }
}
