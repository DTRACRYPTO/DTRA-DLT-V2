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
    onLaunchAllContracts: () -> Unit,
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
                SmartContractsSummaryCard(
                    deployedContracts = uiState.contractState.deployedContracts,
                    isBusy = uiState.isBusy,
                    onLaunchAllContracts = onLaunchAllContracts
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
    onLaunchAllContracts: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f))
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
                        text = "DTRA Smart Contracts",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = COPYRIGHT_SAFETH_MINISTRIES,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "${deployedContracts.size} LIVE",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }
            deployedContracts.forEach { contract ->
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
                                text = contract.module.contractName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${contract.module.contractAddress} • ${contract.module.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "R#${contract.launchRound}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldVerified
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onLaunchAllContracts,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("launch_dtra_contracts_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Launch / Upgrade Contracts on DTRA-DLT")
            }
        }
    }
}
