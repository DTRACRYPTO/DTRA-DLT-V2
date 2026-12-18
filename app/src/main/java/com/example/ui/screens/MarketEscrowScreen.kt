package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.crypto.ImageNftVault
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.SealedNftImage
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.ProductCategory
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
import java.io.File

private enum class MarketSubTab { BROWSE, ESCROWS, SELL }

@Composable
fun MarketEscrowScreen(
    uiState: DltUiState,
    onCaptureItemPhoto: (File) -> Unit,
    onUploadItemPhoto: (Uri) -> Unit,
    onCreateListing: (title: String, description: String, category: String, priceText: String, isAnonymous: Boolean) -> Unit,
    onBuyWithEscrow: (MarketplaceItem) -> Unit,
    onUpdateTracking: (escrowId: String, carrier: String, trackingNumber: String, isDelivered: Boolean) -> Unit,
    onSubmitFeedback: (escrowId: String, isPositive: Boolean, stars: Int, comment: String) -> Unit,
    onRefundEscrow: (String) -> Unit,
    onRegeneratePgpKey: () -> Unit,
    onInspectNft: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(MarketSubTab.BROWSE) }
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    var showPgpKeyDialog by remember { mutableStateOf(false) }

    val filteredListings = remember(uiState.marketplaceItems, selectedCategoryFilter) {
        if (selectedCategoryFilter == "All") uiState.marketplaceItems
        else uiState.marketplaceItems.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
    }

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
                            text = "Product Marketplace & Escrow",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Held on hold until tracking DELIVERED & Positive Feedback • $COPYRIGHT_SAFETH_MINISTRIES",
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
                            Text("Available SAFETH Cash", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            Text("Escrow On Hold", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        label = { Text("Products (${uiState.marketplaceItems.size})") },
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
                        label = { Text("Sell Product") },
                        leadingIcon = {
                            Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("market_tab_sell")
                    )
                }
            }

            when (activeTab) {
                MarketSubTab.BROWSE -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val filterCats = listOf("All") + ProductCategory.entries.map { it.displayName }
                            filterCats.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategoryFilter == cat,
                                    onClick = { selectedCategoryFilter = cat },
                                    label = { Text(cat) },
                                    modifier = Modifier.testTag("filter_cat_${cat.lowercase()}")
                                )
                            }
                        }
                    }

                    if (filteredListings.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Text(
                                    text = "No products listed in $selectedCategoryFilter yet. Tap 'Sell Product' to upload a photo & mint a Product NFT.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredListings, key = { it.id }) { item ->
                            MarketplaceListingCard(
                                item = item,
                                isBusy = uiState.isBusy,
                                onInspectNft = { onInspectNft(item.nftTokenId) },
                                onBuyWithEscrow = {
                                    onBuyWithEscrow(item)
                                    activeTab = MarketSubTab.ESCROWS
                                }
                            )
                        }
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
                                        text = "Buy any product to lock SAFETH Cash on hold in DtraEscrowTrackFeedbackV1. Funds stay locked until tracking confirms package DELIVERED and Buyer submits Positive Feedback + PGP release.",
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
                                onInspectNft = { onInspectNft(escrow.nftTokenId) },
                                onUpdateTracking = { carrier, trackingNum, delivered ->
                                    onUpdateTracking(escrow.id, carrier, trackingNum, delivered)
                                },
                                onSubmitFeedback = { isPositive, stars, comment ->
                                    onSubmitFeedback(escrow.id, isPositive, stars, comment)
                                },
                                onRefund = { onRefundEscrow(escrow.id) }
                            )
                        }
                    }
                }

                MarketSubTab.SELL -> {
                    item {
                        CreateListingCard(
                            isBusy = uiState.isBusy,
                            capturedItemImage = uiState.capturedItemImage,
                            onCaptureItemPhoto = onCaptureItemPhoto,
                            onUploadItemPhoto = onUploadItemPhoto,
                            onCreateListing = { title, desc, cat, price, isAnon ->
                                onCreateListing(title, desc, cat, price, isAnon)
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
    onInspectNft: () -> Unit,
    onBuyWithEscrow: () -> Unit
) {
    val statusColors = when (item.status) {
        ListingStatus.AVAILABLE -> EmeraldContainer to EmeraldVerified
        ListingStatus.IN_ESCROW -> AmberContainer to AmberWarning
        ListingStatus.SOLD -> LatticeCyanContainer to LatticeCyan
    }
    val shieldedBitmap = remember(item.nftImagePath) {
        ImageNftVault.loadShieldedPreviewBitmap(item.nftImagePath)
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianBg)
                    .clickable(onClick = onInspectNft)
                    .testTag("inspect_listing_nft_${item.id}")
            ) {
                if (shieldedBitmap != null) {
                    Image(
                        bitmap = shieldedBitmap.asImageBitmap(),
                        contentDescription = "Shielded preview for ${item.nftTokenId}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ObsidianBg.copy(alpha = 0.56f))
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NoPhotography,
                            contentDescription = null,
                            tint = QuantumTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        StatusPill(
                            text = "${item.nftTokenId} • ANTI-SCREENSHOT",
                            containerColor = EmeraldContainer.copy(alpha = 0.9f),
                            contentColor = EmeraldVerified
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tap to view Product Image NFT (${item.copyrightNotice})",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            MonospaceFieldRow("Product Image NFT", item.nftTokenId)
            MonospaceFieldRow("Copyright", item.copyrightNotice)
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
                        "Buy in Escrow (${formatSafeth(item.priceMicroSafeth)})"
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
    onInspectNft: () -> Unit,
    onUpdateTracking: (carrier: String, trackingNumber: String, isDelivered: Boolean) -> Unit,
    onSubmitFeedback: (isPositive: Boolean, stars: Int, comment: String) -> Unit,
    onRefund: () -> Unit
) {
    var showArmoredApproval by remember(escrow.id) { mutableStateOf(false) }
    var carrierInput by remember(escrow.id, escrow.trackingCarrier) {
        mutableStateOf(escrow.trackingCarrier.ifBlank { "UPS" })
    }
    var trackingNumInput by remember(escrow.id, escrow.trackingNumber) {
        mutableStateOf(escrow.trackingNumber.ifBlank { "1Z999AA101${escrow.id.takeLast(4).uppercase()}" })
    }
    var selectedStars by remember(escrow.id) { mutableIntStateOf(5) }
    var feedbackComment by remember(escrow.id) {
        mutableStateOf("Product arrived as described in great condition.")
    }

    val carriers = listOf("UPS", "FedEx", "USPS", "DHL")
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

            MonospaceFieldRow(
                "Bundled Product NFT",
                if (escrow.status == EscrowStatus.RELEASED_SETTLED) {
                    "${escrow.nftTokenId} • Owned by Buyer"
                } else {
                    "${escrow.nftTokenId} • Held Until Positive Feedback"
                }
            )
            MonospaceFieldRow(
                "Package Tracking",
                if (escrow.trackingNumber.isBlank()) {
                    "Awaiting Carrier Tracking"
                } else {
                    "${escrow.trackingCarrier} #${escrow.trackingNumber} (${escrow.trackingStatus})"
                }
            )
            MonospaceFieldRow("Buyer / Seller PGP", "${escrow.buyerPgpKeyId.take(10)} / ${escrow.sellerPgpKeyId.take(10)}")
            MonospaceFieldRow("HTLC SHA3 Lock", escrow.htlcHashLockSha3.take(20) + "...")

            OutlinedButton(
                onClick = onInspectNft,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("escrow_view_nft_${escrow.id}")
            ) {
                Icon(Icons.Filled.NoPhotography, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Inspect Product Image NFT (${escrow.nftTokenId})")
            }

            if (escrow.status == EscrowStatus.FUNDED_LOCKED) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Step 1: Shipment Tracking (Escrow On Hold)",
                            style = MaterialTheme.typography.titleSmall,
                            color = AmberWarning
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            carriers.forEach { c ->
                                FilterChip(
                                    selected = carrierInput == c,
                                    onClick = { carrierInput = c },
                                    label = { Text(c) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = trackingNumInput,
                            onValueChange = { trackingNumInput = it },
                            label = { Text("Tracking Number") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("escrow_tracking_input_${escrow.id}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onUpdateTracking(carrierInput, trackingNumInput, false) },
                                enabled = !isBusy && trackingNumInput.trim().length >= 4,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("escrow_in_transit_${escrow.id}")
                            ) {
                                Text("Save In Transit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { onUpdateTracking(carrierInput, trackingNumInput, true) },
                                enabled = !isBusy && trackingNumInput.trim().length >= 4,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("escrow_deliver_${escrow.id}")
                            ) {
                                Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mark Delivered", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (escrow.isTrackingDelivered &&
                (escrow.status == EscrowStatus.DELIVERED_AWAITING_PGP || escrow.status == EscrowStatus.DISPUTED)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Step 2: Leave Feedback to Release Escrow",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldVerified
                        )
                        Text(
                            text = "Package tracking confirms DELIVERED. Leaving Positive Feedback (4–5★) + PGP signature releases escrow funds on hold and claims the Product Image NFT. Negative feedback (1–3★) keeps funds on hold.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (1..5).forEach { star ->
                                FilterChip(
                                    selected = selectedStars == star,
                                    onClick = { selectedStars = star },
                                    label = { Text("$star★") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = if (star >= 4) EmeraldVerified else AmberWarning,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("escrow_star_${escrow.id}_$star")
                                )
                            }
                        }
                        OutlinedTextField(
                            value = feedbackComment,
                            onValueChange = { feedbackComment = it },
                            label = { Text("Buyer Feedback Comment") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("escrow_feedback_input_${escrow.id}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSubmitFeedback(true, selectedStars.coerceAtLeast(4), feedbackComment)
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldVerified,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .testTag("escrow_pgp_approve_${escrow.id}")
                            ) {
                                Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Positive + Release (PGP)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (escrow.status == EscrowStatus.DELIVERED_AWAITING_PGP) {
                                OutlinedButton(
                                    onClick = {
                                        onSubmitFeedback(false, selectedStars.coerceAtMost(3), feedbackComment)
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("escrow_negative_feedback_${escrow.id}")
                                ) {
                                    Icon(Icons.Filled.ThumbDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Hold / Issue", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (escrow.feedbackRating.isNotBlank()) {
                MonospaceFieldRow(
                    "Buyer Feedback",
                    "${escrow.feedbackRating} (${escrow.feedbackStars}★) • ${escrow.feedbackComment}"
                )
            }

            if (escrow.status == EscrowStatus.FUNDED_LOCKED || escrow.status == EscrowStatus.DISPUTED) {
                OutlinedButton(
                    onClick = onRefund,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("escrow_refund_${escrow.id}")
                ) {
                    Text("Timelock Refund to Buyer")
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
    capturedItemImage: SealedNftImage?,
    onCaptureItemPhoto: (File) -> Unit,
    onUploadItemPhoto: (Uri) -> Unit,
    onCreateListing: (String, String, String, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ProductCategory.ELECTRONICS.displayName) }
    var priceText by remember { mutableStateOf("1.500") }
    var isAnonymousListing by remember { mutableStateOf(false) }
    val categories = ProductCategory.entries.map { it.displayName }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        if (saved) {
            pendingCameraFile?.let(onCaptureItemPhoto)
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadItemPhoto(uri)
        }
    }

    val shieldedCapturedBitmap = remember(capturedItemImage?.internalPath) {
        ImageNftVault.loadShieldedPreviewBitmap(capturedItemImage?.internalPath)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "List Product & Mint Image NFT",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Upload a product photo or take a picture while listing. Publishing executes DtraProductMarketV1 ($COPYRIGHT_SAFETH_MINISTRIES) to mint a screenshot-protected Product Image NFT (FLAG_SECURE).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (capturedItemImage != null) EmeraldVerified.copy(alpha = 0.65f) else AmberWarning.copy(alpha = 0.65f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Product Photo (Required for NFT)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        StatusPill(
                            text = if (capturedItemImage != null) "NFT IMAGE SEALED" else "IMAGE REQUIRED",
                            containerColor = if (capturedItemImage != null) EmeraldContainer else AmberContainer,
                            contentColor = if (capturedItemImage != null) EmeraldVerified else AmberWarning
                        )
                    }

                    if (shieldedCapturedBitmap != null && capturedItemImage != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBg)
                        ) {
                            Image(
                                bitmap = shieldedCapturedBitmap.asImageBitmap(),
                                contentDescription = "Uploaded product shielded preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ObsidianBg.copy(alpha = 0.45f))
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NoPhotography,
                                    contentDescription = null,
                                    tint = EmeraldVerified,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Sealed SHA3: ${capturedItemImage.sha3Digest.take(18)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                pickPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upload_item_photo_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Upload Image", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val (uri, file) = ImageNftVault.createCameraCaptureUri(context)
                                    pendingCameraFile = file
                                    takePictureLauncher.launch(uri)
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "No camera app available.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("take_item_photo_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Take Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Product Name (e.g. OLED TV, PS5 Game, Book)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_title_input")
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Product Condition & Shipping Details") },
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
                label = { Text("Escrow Price (SAFETH Cash)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_price_input")
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (isAnonymousListing) QuantumTeal else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Zero-Knowledge Anonymous Listing",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isAnonymousListing) "Seller identity is hidden (Anonymous ZK-proof escrow settlement)"
                            else "Standard public merchant identity",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = isAnonymousListing,
                        onCheckedChange = { isAnonymousListing = it },
                        modifier = Modifier.testTag("zk_anonymous_listing_switch")
                    )
                }
            }

            Button(
                onClick = { onCreateListing(title, description, category, priceText, isAnonymousListing) },
                enabled = !isBusy && title.isNotBlank() && capturedItemImage != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_listing_button")
            ) {
                Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (capturedItemImage == null) "Upload or Take Product Photo First"
                    else if (isAnonymousListing) "List Product Anonymously (ZK)"
                    else "List Product & Mint Image NFT"
                )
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
