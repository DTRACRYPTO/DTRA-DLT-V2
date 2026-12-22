package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.BuyerDatasetPackage
import com.example.dlt.BuyerEncryptedBundleResult
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraDataNft
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ProductCategory
import com.example.dlt.RecordType
import com.example.dlt.formatSafeth
import com.example.dlt.formatSafethAmount
import com.example.ui.DltUiState
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.QuantumStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.QuantumTeal

private enum class LedgerSubTab { ROUNDS, NFTS }

@Composable
fun LedgerScreen(
    uiState: DltUiState,
    onVerifyMerkleProof: (LedgerBlock, LedgerRecord) -> Unit,
    onEncryptBuyerPackage: (BuyerDatasetPackage) -> Unit,
    onMintProductNft: (category: String, title: String) -> Unit,
    onTransferNft: (tokenId: String, recipient: String) -> Unit,
    onInspectNft: (DtraDataNft) -> Unit,
    onBuildExportJson: () -> String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(LedgerSubTab.ROUNDS) }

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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DTRA-DLT Chain & SAFETH",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "SAFETH Cash (0.0.1464649) • Product NFTs • © Safeth Ministries",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            val json = onBuildExportJson()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "DTRA-DLT Quantum Snapshot")
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Export DTRA-DLT Snapshot"))
                        },
                        modifier = Modifier.testTag("export_ledger_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Export Ledger JSON",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeTab == LedgerSubTab.ROUNDS,
                        onClick = { activeTab = LedgerSubTab.ROUNDS },
                        label = { Text("DAG Rounds (${uiState.blocks.size})") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AccountTree,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("tab_consensus_rounds")
                    )
                    FilterChip(
                        selected = activeTab == LedgerSubTab.NFTS,
                        onClick = { activeTab = LedgerSubTab.NFTS },
                        label = { Text("PQC NFTs (${uiState.contractState.mintedNfts.size})") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("tab_pqc_nfts")
                    )
                }
            }

            when (activeTab) {
                LedgerSubTab.ROUNDS -> {
                    items(uiState.blocks, key = { "${it.index}_${it.blockHash}" }) { block ->
                        val blockAudit = uiState.auditReport?.blockResults?.find { it.blockIndex == block.index }
                        DagRoundCard(
                            block = block,
                            isBlockValid = blockAudit?.isBlockValid ?: true,
                            onVerifyMerkleProof = { rec -> onVerifyMerkleProof(block, rec) }
                        )
                    }
                }



                LedgerSubTab.NFTS -> {
                    item {
                        MintNftActionCard(
                            isBusy = uiState.isBusy,
                            onMintProductNft = onMintProductNft
                        )
                    }
                    items(uiState.contractState.mintedNfts, key = { it.tokenId }) { nft ->
                        DataNftCard(
                            nft = nft,
                            onInspectNft = { onInspectNft(nft) },
                            onTransfer = { recipient -> onTransferNft(nft.tokenId, recipient) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SafethWalletTransferCard(
    walletAddress: String,
    availableSafethMicro: Long,
    totalMintedMicro: Long,
    isBusy: Boolean,
    onTransfer: (String, String, String) -> Unit
) {
    var recipient by remember { mutableStateOf("dtra-pq1buyer7739a40c") }
    var amountText by remember { mutableStateOf("0.050") }
    var memo by remember { mutableStateOf("Instant SAFETH micropayment") }
    val presets = listOf("0.005", "0.050", "0.250", "1.000")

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
                Column {
                    Text(
                        text = "SAFETH Cash Wallet",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "SAFETH Cash Token 0.0.1464649 • $COPYRIGHT_SAFETH_MINISTRIES",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = formatSafeth(availableSafethMicro),
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }
            MonospaceFieldRow("PQ Wallet Address", walletAddress)
            MonospaceFieldRow("Total CSV Minted", formatSafeth(totalMintedMicro))

            OutlinedTextField(
                value = recipient,
                onValueChange = { recipient = it },
                label = { Text("Recipient DTRA-PQ Address") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("safeth_recipient_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    FilterChip(
                        selected = amountText == preset,
                        onClick = { amountText = preset },
                        label = { Text("$preset SAFETH") },
                        modifier = Modifier.testTag("micropayment_preset_${preset.replace(".", "_")}")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Micropayment (SAFETH)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("safeth_amount_input")
                )
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text("Memo") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }
            Button(
                onClick = { onTransfer(recipient, amountText, memo) },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_safeth_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Send Instant SAFETH Micropayment")
            }
        }
    }
}

@Composable
private fun MintNftActionCard(
    isBusy: Boolean,
    onMintProductNft: (category: String, title: String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(ProductCategory.ELECTRONICS.displayName) }
    var productTitle by remember { mutableStateOf("") }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Product NFTs ($COPYRIGHT_SAFETH_MINISTRIES)",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "All NFTs represent physical or digital products (Books, Electronics, Games, TVs) minted with SHA3-256 + ML-DSA-65 provenance on DTRA-DLT.",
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
                label = { Text("Product Name (e.g. 65\" QLED TV, Hardcover Book)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_nft_title_input")
            )
            Button(
                onClick = {
                    onMintProductNft(
                        selectedCategory,
                        productTitle.ifBlank { "$selectedCategory Product Edition" }
                    )
                    productTitle = ""
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mint_dataset_nft_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Mint $selectedCategory Product NFT")
            }
        }
    }
}

@Composable
private fun DataNftCard(
    nft: DtraDataNft,
    onInspectNft: () -> Unit,
    onTransfer: (String) -> Unit
) {
    var transferTarget by remember(nft.tokenId) { mutableStateOf("dtra-pq1vault9012e4b0") }
    var showTransferBox by remember(nft.tokenId) { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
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
                    Text(
                        text = nft.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${nft.tokenId} • ${nft.productCategory} • ${nft.copyrightNotice}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (nft.screenshotProtected) "NO-SCREENSHOT" else nft.productCategory,
                    containerColor = if (nft.screenshotProtected) EmeraldContainer else LatticeCyanContainer,
                    contentColor = if (nft.screenshotProtected) EmeraldVerified else LatticeCyan
                )
            }
            MonospaceFieldRow("Category", nft.productCategory)
            MonospaceFieldRow("Copyright", nft.copyrightNotice)
            MonospaceFieldRow("Owner", nft.ownerAddress)
            MonospaceFieldRow("Merkle / SHA3", nft.merkleRootSha3.take(20) + "...")
            MonospaceFieldRow("PQC Proof", nft.pqcSignaturePrefix)

            if (nft.isImageNft && !nft.imagePath.isNullOrBlank()) {
                Button(
                    onClick = onInspectNft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("view_protected_nft_${nft.tokenId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.NoPhotography,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("View Protected Image NFT (FLAG_SECURE)")
                }
            }

            OutlinedButton(
                onClick = { showTransferBox = !showTransferBox },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle_transfer_nft_${nft.tokenId}")
            ) {
                Text(if (showTransferBox) "Cancel Transfer" else "Transfer NFT Ownership")
            }

            AnimatedVisibility(visible = showTransferBox) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = transferTarget,
                        onValueChange = { transferTarget = it },
                        label = { Text("Recipient PQ Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onTransfer(transferTarget)
                            showTransferBox = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_transfer_nft_${nft.tokenId}")
                    ) {
                        Text("Confirm ML-DSA NFT Transfer")
                    }
                }
            }
        }
    }
}

@Composable
private fun DagRoundCard(
    block: LedgerBlock,
    isBlockValid: Boolean,
    onVerifyMerkleProof: (LedgerRecord) -> Unit
) {
    var expanded by remember(block.index) { mutableStateOf(block.index <= 1) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isBlockValid) MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            else CrimsonTamper
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (block.index == 0) "Genesis Round #1" else "Round #${block.consensusRound}",
                            style = MaterialTheme.typography.titleLarge
                        )
                        StatusPill(
                            text = if (isBlockValid) "${block.quorumVotes.size}/4 BFT" else "TAMPERED",
                            containerColor = if (isBlockValid) EmeraldContainer else CrimsonContainer,
                            contentColor = if (isBlockValid) EmeraldVerified else CrimsonTamper
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Proposer ${block.proposerNodeName} • Consensus ${formatTimestamp(block.consensusTimestampMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse round" else "Expand round"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            MonospaceFieldRow(label = "Event Hash (SHA3)", value = block.blockHash.take(20) + "...")
            MonospaceFieldRow(label = "Self-Parent", value = block.previousHash.take(20) + "...")
            MonospaceFieldRow(label = "Gossip Other-Parent", value = block.otherParentHash.take(20) + "...")
            MonospaceFieldRow(label = "Merkle Root", value = block.merkleRoot.take(20) + "...")
            MonospaceFieldRow(
                label = "ML-KEM-768 Sync",
                value = "${block.kemEncapsulationBytes} B • ${block.kemEnvelopeDigest.take(14)}..."
            )

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    block.records.forEach { rec ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = if (rec.isTampered) BorderStroke(1.dp, CrimsonTamper) else null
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
                                        val badgeLabel = when (rec.recordType) {
                                            RecordType.SAFETH_TRANSFER -> "SAFETH"
                                            RecordType.MARKET_LISTING -> "MARKET"
                                            RecordType.ESCROW_LOCK -> "ON HOLD"
                                            RecordType.ESCROW_TRACKING -> "TRACKING"
                                            RecordType.ESCROW_FEEDBACK -> "FEEDBACK"
                                            RecordType.ESCROW_RELEASE -> "RELEASED"
                                            RecordType.ESCROW_REFUND -> "REFUND"
                                            RecordType.NFT_MINT -> "PROD NFT"
                                            RecordType.NFT_TRANSFER -> "NFT XFER"
                                            RecordType.CONTRACT_LAUNCH -> "DTRA-SC"
                                            RecordType.TOKEN_LAUNCH -> "TOKEN LAUNCH"
                                            RecordType.TOKEN_MINT -> "TOKEN MINT"
                                            RecordType.TREASURY_SEND -> "TREASURY"
                                            RecordType.TOKEN_TRANSFER -> "P2P SEND"
                                            RecordType.CONTRACT_CALL -> "DTRA CALL"
                                            RecordType.HASH_DELTA -> "HASHDELTA"
                                            else -> rec.dataSource.displayName
                                        }
                                        StatusPill(
                                            text = badgeLabel,
                                            containerColor = LatticeCyanContainer,
                                            contentColor = LatticeCyan
                                        )
                                        val isGhostTx = rec.isPrivate && rec.recordType in setOf(
                                            RecordType.TREASURY_SEND,
                                            RecordType.TOKEN_TRANSFER,
                                            RecordType.SAFETH_TRANSFER
                                        )
                                        Text(
                                            text = if (isGhostTx) "ZK-Shielded Ghost TX" else rec.subject,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val isGhostTxPill = rec.isPrivate && rec.recordType in setOf(
                                        RecordType.TREASURY_SEND,
                                        RecordType.TOKEN_TRANSFER,
                                        RecordType.SAFETH_TRANSFER
                                    )
                                    if (isGhostTxPill) {
                                        StatusPill(
                                            text = "SHIELDED",
                                            containerColor = EmeraldContainer,
                                            contentColor = EmeraldVerified
                                        )
                                    } else if (rec.contributionCredits > 0) {
                                        val formattedAmount = "%.2f".format(rec.safethAmount)
                                        val pillText = when (rec.recordType) {
                                            RecordType.CSV_CONTRIBUTION -> "+$formattedAmount SAFETH"
                                            RecordType.SAFETH_TRANSFER -> "-$formattedAmount SAFETH"
                                            RecordType.MARKET_LISTING -> "$formattedAmount SAFETH"
                                            RecordType.ESCROW_LOCK -> "LOCK $formattedAmount"
                                            RecordType.ESCROW_RELEASE -> "REL $formattedAmount"
                                            RecordType.ESCROW_REFUND -> "REF $formattedAmount"
                                            else -> "$formattedAmount SAFETH"
                                        }
                                        StatusPill(
                                            text = pillText,
                                            containerColor = EmeraldContainer,
                                            contentColor = EmeraldVerified
                                        )
                                    }
                                }
                                val isGhostTxMeta = rec.isPrivate && rec.recordType in setOf(
                                    RecordType.TREASURY_SEND,
                                    RecordType.TOKEN_TRANSFER,
                                    RecordType.SAFETH_TRANSFER
                                )
                                Text(
                                    text = "${rec.rowCount} rows • ${formatBytes(rec.dataBytes)} • ${rec.pqcAlgorithm.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val feeUnits = com.example.dlt.DtraTransactionPolicy.parseTeamFeeUnits(rec)
                                val txAddr = com.example.dlt.DtraTransactionPolicy.parseTxAddress(rec)
                                val hasRingProof = !rec.dagRingProofJson.isNullOrBlank() || !rec.keyImage.isNullOrBlank()
                                if (feeUnits > 0L || (txAddr != null && !isGhostTxMeta) || hasRingProof) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (hasRingProof) {
                                            StatusPill(
                                                text = "DAG-RING • KI ${rec.keyImage?.take(8) ?: "OK"}",
                                                containerColor = EmeraldContainer,
                                                contentColor = EmeraldVerified
                                            )
                                        }
                                        if (feeUnits > 0L) {
                                            StatusPill(
                                                text = "TEAM ${com.example.dlt.DtraTransactionPolicy.formatTenThousandths(feeUnits)}",
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                        if (txAddr != null && !isGhostTxMeta) {
                                            Text(
                                                text = "TX: ${txAddr.take(18)}…",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (isGhostTxMeta && !rec.isTampered) {
                                        "Encrypted in local SQLCipher database • Ghosted from public ledger • SHA3: ${rec.payloadSha3.take(16)}…"
                                    } else {
                                        rec.payload
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rec.isTampered) CrimsonTamper else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                OutlinedButton(
                                    onClick = { onVerifyMerkleProof(rec) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("verify_merkle_${rec.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Verify SHA3-256 Merkle Proof")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuyerPackageCard(
    pkg: BuyerDatasetPackage,
    isBusy: Boolean,
    onEncrypt: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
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
                        text = "${pkg.platform.displayName} Buyer Dataset",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${pkg.contributionCount} contribution(s) • ${pkg.totalRows} sanitized rows (${formatBytes(pkg.totalBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = formatSafethAmount(pkg.priceSafeth),
                    containerColor = LatticeCyanContainer,
                    contentColor = LatticeCyan
                )
            }
            MonospaceFieldRow(
                label = "Provenance Merkle Root",
                value = pkg.latestMerkleRoot.take(22) + "..."
            )
            Button(
                onClick = onEncrypt,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("encrypt_buyer_${pkg.platform.name.lowercase()}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sell & Encrypt for Buyer (ML-KEM-768)")
            }
        }
    }
}

@Composable
private fun BuyerBundleResultCard(res: BuyerEncryptedBundleResult) {
    Card(
        colors = CardDefaults.cardColors(containerColor = EmeraldContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuantumStatusBadge(
                isValid = res.verifiedByBuyerDecap,
                label = if (res.verifiedByBuyerDecap) "BUYER ML-KEM-768 DELIVERY VERIFIED" else "DECAPSULATION FAILED"
            )
            Text(
                text = "${res.platform.displayName} Buyer Package (${res.totalRows} rows • ${formatSafethAmount(res.priceSafeth)})",
                style = MaterialTheme.typography.titleMedium
            )
            MonospaceFieldRow("ML-KEM-768 Ciphertext", "${res.encapsulationBytes} bytes")
            MonospaceFieldRow("AES-256-GCM Payload", "${res.encryptedPayloadBytes} bytes")
            MonospaceFieldRow("Shared Secret SHA3", res.sharedSecretSha3)
            MonospaceFieldRow("Manifest SHA3-256", res.bundleSha3.take(22) + "...")
        }
    }
}
