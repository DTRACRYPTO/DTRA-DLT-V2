package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.dlt.CsvParsePreview
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.LedgerRecord
import com.example.dlt.ValidatorNode
import com.example.ui.DltUiState
import java.text.NumberFormat
import java.util.Locale
import com.example.ui.components.MetricStatCard
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.QuantumStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal

@Composable
fun UploadScreen(
    uiState: DltUiState,
    onSelectPlatform: (DataSourcePlatform) -> Unit,
    onSelectSigner: (String) -> Unit,
    onImportCsvUri: (Uri) -> Unit,
    onLoadSampleCsv: (DataSourcePlatform) -> Unit,
    onSubmitPreview: () -> Unit,
    onSealConsensusRound: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportCsvUri(uri)
        }
    }

    val chainValid = uiState.auditReport?.isChainValid ?: true
    val uploadPlatforms = listOf(
        DataSourcePlatform.AMAZON,
        DataSourcePlatform.EBAY,
        DataSourcePlatform.TEMU,
        DataSourcePlatform.FACEBOOK
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroLatticeBanner(
                    chainValid = chainValid,
                    latestRound = uiState.blocks.maxOfOrNull { it.consensusRound } ?: 1L,
                    onlineQuorum = uiState.onlineValidatorCount,
                    totalValidators = uiState.validators.size
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val cashState = uiState.launchedTokenState(DtraTokenRegistry.SAFETH_CASH.symbol)
                    val safethCashDisplay = if (uiState.isTokenAdmin && cashState?.isLaunched == true) {
                        cashState.treasuryBalanceFormatted
                    } else {
                        formatUploadSafethBalance(uiState.availableSafethMicro)
                    }
                    MetricStatCard(
                        title = "SAFETH Cash",
                        value = safethCashDisplay,
                        subtitle = "0.0.1464649 • © Safeth Ministries",
                        icon = Icons.Filled.Stars,
                        accentColor = QuantumTeal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_safeth_cash_card")
                    )
                    MetricStatCard(
                        title = "Dataset Volume",
                        value = formatBytes(uiState.totalBytesContributed),
                        subtitle = "${uiState.totalRowsContributed} rows • ${uiState.blocks.size} rounds",
                        icon = Icons.Filled.DataObject,
                        accentColor = LatticeCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Upload CSV & Earn SAFETH Cash",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "Wallet ${uiState.walletAddress} • PII SHA3 redacted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uploadPlatforms.forEach { platform ->
                                FilterChip(
                                    selected = uiState.selectedPlatform == platform,
                                    onClick = { onSelectPlatform(platform) },
                                    label = { Text(platform.displayName) },
                                    modifier = Modifier.testTag("platform_chip_${platform.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    csvPickerLauncher.launch(
                                        arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain", "*/*")
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_csv_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pick CSV File", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = { onLoadSampleCsv(uiState.selectedPlatform) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("load_sample_csv_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Science,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "Sample ${uiState.selectedPlatform.displayName}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        AnimatedVisibility(visible = uiState.csvPreview != null) {
                            uiState.csvPreview?.let { preview ->
                                CsvPreviewCard(
                                    preview = preview,
                                    validators = uiState.validators,
                                    selectedSignerId = uiState.selectedSignerNodeId,
                                    onSelectSigner = onSelectSigner,
                                    onSubmit = onSubmitPreview
                                )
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Hub,
                                    contentDescription = null,
                                    tint = EmeraldVerified
                                )
                                Text(
                                    text = "Gossip Mempool (${uiState.pendingRecords.size})",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            StatusPill(
                                text = "${uiState.onlineValidatorCount}/${uiState.validators.size} BFT",
                                containerColor = if (uiState.onlineValidatorCount >= DltConsensusEngine.BFT_MIN_QUORUM) {
                                    EmeraldContainer
                                } else {
                                    AmberContainer
                                },
                                contentColor = if (uiState.onlineValidatorCount >= DltConsensusEngine.BFT_MIN_QUORUM) {
                                    EmeraldVerified
                                } else {
                                    AmberWarning
                                }
                            )
                        }

                        if (uiState.pendingRecords.isEmpty()) {
                            Text(
                                text = "Instant DAG-style finality active — CSV-to-SAFETH swaps, Product NFTs, and tracking+feedback escrow settle directly into DAG rounds with zero wait.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            uiState.pendingRecords.forEach { rec ->
                                PendingRecordRow(rec)
                            }
                            Button(
                                onClick = onSealConsensusRound,
                                enabled = !uiState.isBusy && uiState.onlineValidatorCount >= DltConsensusEngine.BFT_MIN_QUORUM,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldVerified,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("seal_consensus_round_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Gavel,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Seal DAG Consensus Round (BFT + ML-KEM-768)")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroLatticeBanner(
    chainValid: Boolean,
    latestRound: Long,
    onlineQuorum: Int,
    totalValidators: Int
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_quantum_lattice_hero_1797550997307),
                contentDescription = "Quantum lattice distributed ledger banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = 0.45f),
                                ObsidianBg.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuantumStatusBadge(
                        isValid = chainValid,
                        label = if (chainValid) "QUANTUM VERIFIED" else "TAMPER ALERT"
                    )
                    StatusPill(
                        text = "ROUND #$latestRound",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        contentColor = QuantumTeal
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "DTRA Quantum DAG Ledger",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "DAG-Style Gossip Consensus • NIST ML-DSA + ML-KEM-768 • Quorum $onlineQuorum/$totalValidators • © Safeth Ministries",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CsvPreviewCard(
    preview: CsvParsePreview,
    validators: List<ValidatorNode>,
    selectedSignerId: String,
    onSelectSigner: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f))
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preview.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${preview.platform.displayName} • ${preview.rowCount} rows • ${formatBytes(preview.dataBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = "+${"%.2f".format(preview.estimatedSafeth)} SAFETH",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }

            MonospaceFieldRow(
                label = "Payload SHA3-256",
                value = preview.payloadSha3.take(24) + "..."
            )
            MonospaceFieldRow(
                label = "PII Columns Redacted",
                value = if (preview.redactedPiiColumns.isEmpty()) "None detected"
                else preview.redactedPiiColumns.joinToString(", ")
            )

            Text(
                text = "Signing Validator (Post-Quantum Key)",
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                validators.filter { it.isLocalDeviceNode }.forEach { node ->
                    FilterChip(
                        selected = node.id == selectedSignerId,
                        onClick = { onSelectSigner(node.id) },
                        label = {
                            Text("${node.name} (${node.sigAlgorithm.displayName})")
                        }
                    )
                }
            }

            Button(
                onClick = onSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_submit_csv_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign (PQC) & Settle Instantly")
            }
        }
    }
}

@Composable
private fun PendingRecordRow(record: LedgerRecord) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val badgeLabel = when (record.recordType) {
                        com.example.dlt.RecordType.SAFETH_TRANSFER -> "SAFETH"
                        com.example.dlt.RecordType.MARKET_LISTING -> "MARKET"
                        com.example.dlt.RecordType.ESCROW_LOCK -> "ON HOLD"
                        com.example.dlt.RecordType.ESCROW_TRACKING -> "TRACKING"
                        com.example.dlt.RecordType.ESCROW_FEEDBACK -> "FEEDBACK"
                        com.example.dlt.RecordType.ESCROW_RELEASE -> "RELEASED"
                        com.example.dlt.RecordType.ESCROW_REFUND -> "REFUNDED"
                        com.example.dlt.RecordType.CONTRACT_LAUNCH -> "DTRA-SC"
                        com.example.dlt.RecordType.TOKEN_LAUNCH -> "TOKEN"
                        com.example.dlt.RecordType.TOKEN_MINT -> "MINT"
                        com.example.dlt.RecordType.TREASURY_SEND -> "TREASURY"
                        com.example.dlt.RecordType.TOKEN_TRANSFER -> "P2P"
                        else -> record.dataSource.displayName
                    }
                    StatusPill(
                        text = badgeLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = record.subject,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${record.rowCount} rows • ${formatBytes(record.dataBytes)} • Signed by ${record.signerNodeName} (${record.pqcAlgorithm.displayName})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "SHA3: ${record.payloadSha3.take(26)}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Verified,
                    contentDescription = "PQC Signed",
                    tint = EmeraldVerified,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                val amountStr = "%.2f".format(record.safethAmount)
                val displayText = when (record.recordType) {
                    com.example.dlt.RecordType.CSV_CONTRIBUTION -> "+$amountStr"
                    com.example.dlt.RecordType.SAFETH_TRANSFER -> "-$amountStr"
                    com.example.dlt.RecordType.ESCROW_LOCK -> "HOLD $amountStr"
                    com.example.dlt.RecordType.ESCROW_TRACKING -> "TRACK"
                    com.example.dlt.RecordType.ESCROW_FEEDBACK -> "RATE"
                    com.example.dlt.RecordType.ESCROW_RELEASE -> "REL $amountStr"
                    com.example.dlt.RecordType.ESCROW_REFUND -> "REF $amountStr"
                    com.example.dlt.RecordType.CONTRACT_LAUNCH -> "LAUNCH"
                    com.example.dlt.RecordType.TOKEN_LAUNCH -> "GENESIS"
                    com.example.dlt.RecordType.TOKEN_MINT -> "MINTED"
                    com.example.dlt.RecordType.TREASURY_SEND -> "SENT"
                    com.example.dlt.RecordType.TOKEN_TRANSFER -> "SENT"
                    else -> amountStr
                }
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.labelLarge,
                    color = EmeraldVerified
                )
            }
        }
    }
}

private fun formatUploadSafethBalance(microSafeth: Long): String {
    if (microSafeth <= 0L) return "0.00"
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return formatter.format(microSafeth / 1000.0)
}
