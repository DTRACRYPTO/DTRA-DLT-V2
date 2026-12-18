package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.crypto.PgpStyleKeyPair
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.formatSafeth
import com.example.ui.DltUiState
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantumTeal

private enum class MarketSubTab { BROWSE, ESCROWS, SELL }

@Composable
fun MarketEscrowScreen(
    uiState: DltUiState,
    onCreateListing: (title: String, description: String, category: String, priceText: String) -> Unit,
    onBuyWithEscrow: (MarketplaceItem) -> Unit,
    onMarkDelivered: (String) -> Unit,
    onApproveAndReleaseWithPgp: (String) -> Unit,
    onRefundEscrow: (String) -> Unit,
    onRegeneratePgpKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(MarketSubTab.BROWSE) }
    var showPgpKeyDialog by remember { mutableStateOf(false) }

    if (showPgpKeyDialog && uiState.userPgpKey != null) {
        PgpKeyInspectorDialog(
            keyPair = uiState.userPgpKey,
            onRegenerate = onRegeneratePgpKey,
            onDismiss = { showPgpKeyDialog = false }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "P2P Marketplace & Escrow",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Bitcoin-style 2-of-3 HTLC escrow • Buyer PGP-style approval keys",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showPgpKeyDialog = true },
                        modifier = Modifier.testTag("view_pgp_key_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = "View PGP Key",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PGP Key")
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.45f))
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
                            Text("Available SAFETH", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatSafeth(uiState.availableSafethMicro),
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldVerified
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Locked in Escrow", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatSafeth(uiState.lockedInEscrowMicro),
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberWarning
                            )
                        }
                        uiState.userPgpKey?.let { key ->
                            MonospaceFieldRow("Your PGP Approval Key", key.keyId)
                        }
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
                        selected = activeTab == MarketSubTab.BROWSE,
                        onClick = { activeTab = MarketSubTab.BROWSE },
                        label = { Text("Listings (${uiState.marketplaceItems.size})") },
                        leadingIcon = {
                            Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("market_tab_browse")
                    )
                    FilterChip(
                        selected = activeTab == MarketSubTab.ESCROWS,
                        onClick = { activeTab = MarketSubTab.ESCROWS },
                        label = { Text("Escrows (${uiState.escrows.size})") },
                        leadingIcon = {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("market_tab_escrows")
                    )
                    FilterChip(
                        selected = activeTab == MarketSubTab.SELL,
                        onClick = { activeTab = MarketSubTab.SELL },
                        label = { Text("Sell Item") },
                        leadingIcon = {
                            Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("market_tab_sell")
                    )
                }
            }

            when (activeTab) {
                MarketSubTab.BROWSE -> {
                    items(uiState.marketplaceItems, key = { it.id }) { item ->
                        MarketplaceListingCard(
                            item = item,
                            isBusy = uiState.isBusy,
                            onBuyWithEscrow = {
                                onBuyWithEscrow(item)
                                activeTab = MarketSubTab.ESCROWS
                            }
                        )
                    }
                }

                MarketSubTab.ESCROWS -> {
                    if (uiState.escrows.isEmpty()) {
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
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text("No active escrow contracts", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Buy any marketplace listing to lock SAFETH into a 2-of-3 Bitcoin-style HTLC escrow, then approve release with your PGP key.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(uiState.escrows, key = { it.id }) { escrow ->
                            EscrowContractCard(
                                escrow = escrow,
                                isBusy = uiState.isBusy,
                                onMarkDelivered = { onMarkDelivered(escrow.id) },
                                onApproveAndRelease = { onApproveAndReleaseWithPgp(escrow.id) },
                                onRefund = { onRefundEscrow(escrow.id) }
                            )
                        }
                    }
                }

                MarketSubTab.SELL -> {
                    item {
                        CreateListingCard(
                            isBusy = uiState.isBusy,
                            onCreateListing = { title, desc, cat, price ->
                                onCreateListing(title, desc, cat, price)
                                activeTab = MarketSubTab.BROWSE
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketplaceListingCard(
    item: MarketplaceItem,
    isBusy: Boolean,
    onBuyWithEscrow: () -> Unit
) {
    val statusColors = when (item.status) {
        ListingStatus.AVAILABLE -> EmeraldContainer to EmeraldVerified
        ListingStatus.IN_ESCROW -> AmberContainer to AmberWarning
        ListingStatus.SOLD -> LatticeCyanContainer to LatticeCyan
    }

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
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.category} • Seller ${item.sellerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = item.status.label,
                    containerColor = statusColors.first,
                    contentColor = statusColors.second
                )
            }

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            MonospaceFieldRow("Seller PGP Key", item.sellerPgpKeyId)
            MonospaceFieldRow("Escrow Price", formatSafeth(item.priceMicroSafeth))

            Button(
                onClick = onBuyWithEscrow,
                enabled = !isBusy && item.status == ListingStatus.AVAILABLE,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buy_escrow_${item.id}")
            ) {
                Icon(Icons.Filled.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (item.status == ListingStatus.AVAILABLE) {
                        "Buy with HTLC Escrow (${formatSafeth(item.priceMicroSafeth)})"
                    } else {
                        item.status.label
                    }
                )
            }
        }
    }
}

@Composable
private fun EscrowContractCard(
    escrow: EscrowTransaction,
    isBusy: Boolean,
    onMarkDelivered: () -> Unit,
    onApproveAndRelease: () -> Unit,
    onRefund: () -> Unit
) {
    var showArmoredApproval by remember(escrow.id) { mutableStateOf(false) }

    val statusColor = when (escrow.status) {
        EscrowStatus.FUNDED_LOCKED -> AmberContainer to AmberWarning
        EscrowStatus.DELIVERED_AWAITING_PGP -> LatticeCyanContainer to LatticeCyan
        EscrowStatus.RELEASED_SETTLED -> EmeraldContainer to EmeraldVerified
        EscrowStatus.DISPUTED, EscrowStatus.REFUNDED -> CrimsonContainer to CrimsonTamper
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.second.copy(alpha = 0.6f))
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
                        text = escrow.itemTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Escrow ${escrow.id} • ${formatSafeth(escrow.amountMicroSafeth)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = escrow.status.label,
                    containerColor = statusColor.first,
                    contentColor = statusColor.second
                )
            }

            MonospaceFieldRow("Buyer PGP Key", escrow.buyerPgpKeyId)
            MonospaceFieldRow("Seller PGP Key", escrow.sellerPgpKeyId)
            MonospaceFieldRow("2-of-3 Arbitrator", escrow.arbitratorNodeName)
            MonospaceFieldRow("HTLC SHA3 Lock", escrow.htlcHashLockSha3.take(20) + "...")

            if (escrow.status == EscrowStatus.FUNDED_LOCKED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onMarkDelivered,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("escrow_deliver_${escrow.id}")
                    ) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Seller Delivered", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onRefund,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("escrow_refund_${escrow.id}")
                    ) {
                        Text("Timelock Refund", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (escrow.status == EscrowStatus.FUNDED_LOCKED || escrow.status == EscrowStatus.DELIVERED_AWAITING_PGP) {
                Button(
                    onClick = onApproveAndRelease,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldVerified,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("escrow_pgp_approve_${escrow.id}")
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Approve & Release with Buyer PGP Key")
                }
            }

            escrow.buyerArmoredApproval?.let { armored ->
                OutlinedButton(
                    onClick = { showArmoredApproval = !showArmoredApproval },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inspect_pgp_approval_${escrow.id}")
                ) {
                    Text(if (showArmoredApproval) "Hide Signed PGP Approval" else "Inspect Signed PGP Approval Block")
                }
                AnimatedVisibility(visible = showArmoredApproval) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = armored,
                            style = MaterialTheme.typography.labelSmall,
                            color = QuantumTeal,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateListingCard(
    isBusy: Boolean,
    onCreateListing: (String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Data Archive") }
    var priceText by remember { mutableStateOf("1.500") }
    val categories = listOf("Data Archive", "Hardware", "Node Service", "Digital Asset")

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "List Item on DTRA-DLT Marketplace",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Listings settle instantaneously on the DAG and lock buyer SAFETH into 2-of-3 Bitcoin-style HTLC escrow.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Item or Dataset Title") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_title_input")
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description & Delivery Terms") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_description_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) },
                        modifier = Modifier.testTag("category_chip_${cat.lowercase().replace(" ", "_")}")
                    )
                }
            }
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Escrow Price (SAFETH)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_price_input")
            )
            Button(
                onClick = { onCreateListing(title, description, category, priceText) },
                enabled = !isBusy && title.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_listing_button")
            ) {
                Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Publish Listing to DTRA-DLT")
            }
        }
    }
}

@Composable
private fun PgpKeyInspectorDialog(
    keyPair: PgpStyleKeyPair,
    onRegenerate: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Filled.Key, contentDescription = "PGP-Style Key", tint = QuantumTeal)
        },
        title = {
            Text("PGP-Style Quantum Approval Key")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MonospaceFieldRow("Key ID", keyPair.keyId)
                MonospaceFieldRow("Algorithm", "ML-DSA-65 + SHA3-256")
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = keyPair.armoredPublicKey,
                        style = MaterialTheme.typography.labelSmall,
                        color = QuantumTeal,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onRegenerate,
                modifier = Modifier.testTag("regenerate_pgp_key_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Rotate Key")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
