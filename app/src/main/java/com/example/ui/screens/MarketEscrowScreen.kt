package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.crypto.ImageNftVault
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.SealedNftImage
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraDemandRegime
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraPriceOracleState
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.ProductCategory
import com.example.dlt.TokenOracleQuote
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
import java.util.Locale

private enum class MarketSubTab { BROWSE, ESCROWS, SELL }

@Composable
fun MarketEscrowScreen(
    uiState: DltUiState,
    onCaptureItemPhoto: (File) -> Unit,
    onUploadItemPhoto: (Uri) -> Unit,
    onGenerateProductArt: (title: String, category: String) -> Unit = { _, _ -> },
    onCreateListing: (title: String, description: String, category: String, priceText: String, isAnonymous: Boolean) -> Unit,
    onRemoveListing: (itemId: String) -> Unit = {},
    onBuyWithEscrow: (MarketplaceItem) -> Unit,
    onUpdateTracking: (escrowId: String, carrier: String, trackingNumber: String, isDelivered: Boolean) -> Unit,
    onSubmitFeedback: (escrowId: String, isPositive: Boolean, stars: Int, comment: String) -> Unit,
    onRefundEscrow: (String) -> Unit,
    onRegeneratePgpKey: () -> Unit,
    onInspectNft: (String) -> Unit,
    onTogglePriceApi: (Boolean) -> Unit = {},
    onTogglePriceApiLanExposure: (Boolean) -> Unit = {},
    onOpenWebsiteBrowser: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(MarketSubTab.BROWSE) }
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    var showPgpKeyDialog by remember { mutableStateOf(false) }
    var showSitePreviewDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.marketListingCreatedCount) {
        if (uiState.marketListingCreatedCount > 0) {
            activeTab = MarketSubTab.BROWSE
        }
    }

    LaunchedEffect(uiState.marketEscrowCreatedCount) {
        if (uiState.marketEscrowCreatedCount > 0) {
            activeTab = MarketSubTab.ESCROWS
        }
    }

    val availableCategories = remember(uiState.marketplaceItems) {
        (ProductCategory.entries.map { it.displayName } +
            uiState.marketplaceItems.map { it.category.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
    }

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

    if (showSitePreviewDialog) {
        DtraSitePreviewDialog(
            oracle = uiState.priceOracle,
            onOpenInBrowser = {
                showSitePreviewDialog = false
                onOpenWebsiteBrowser()
            },
            onDismiss = { showSitePreviewDialog = false }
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
                            text = "Live shared listings across all peers • Held on hold until DELIVERED & Positive Feedback",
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
                MarketPriceOracleCard(
                    oracle = uiState.priceOracle,
                    isPriceApiRunning = uiState.isPriceApiRunning,
                    priceApiPort = uiState.priceApiPort,
                    localIpAddress = uiState.p2pMeshStatus.localIpAddress,
                    allowPriceApiLanExposure = uiState.allowPriceApiLanExposure,
                    priceApiStatusMessage = uiState.priceApiStatusMessage,
                    onTogglePriceApi = onTogglePriceApi,
                    onTogglePriceApiLanExposure = onTogglePriceApiLanExposure,
                    onOpenWebsiteBrowser = onOpenWebsiteBrowser,
                    onPreviewWebsiteInApp = { showSitePreviewDialog = true }
                )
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
                                text = "${uiState.availableSafethCompactFormatted} SAFETH (${uiState.priceOracle.formatSafethMicroAsUsd(uiState.availableSafethMicro)})",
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
                                text = "${formatSafeth(uiState.lockedInEscrowMicro)} (${uiState.priceOracle.formatSafethMicroAsUsd(uiState.lockedInEscrowMicro)})",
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
                AnimatedVisibility(visible = !uiState.marketFeedbackMessage.isNullOrBlank()) {
                    val feedback = uiState.marketFeedbackMessage.orEmpty()
                    val isError = uiState.marketFeedbackIsError
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isError) CrimsonContainer else EmeraldContainer,
                        border = BorderStroke(
                            1.dp,
                            (if (isError) CrimsonTamper else EmeraldVerified).copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("market_feedback_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                                contentDescription = if (isError) "Marketplace error" else "Marketplace success",
                                tint = if (isError) CrimsonTamper else EmeraldVerified,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = feedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) CrimsonTamper else EmeraldVerified
                            )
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
                        BrowseCategoryDropdown(
                            selectedCategory = selectedCategoryFilter,
                            categories = availableCategories,
                            marketplaceItems = uiState.marketplaceItems,
                            onSelectCategory = { selectedCategoryFilter = it }
                        )
                    }

                    if (filteredListings.isEmpty()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Text(
                                    text = if (uiState.marketplaceItems.isEmpty()) {
                                        "Marketplace is open for user listings. Tap 'Sell Product' to upload a photo & mint a Product NFT."
                                    } else {
                                        "No products listed in $selectedCategoryFilter yet. Tap 'Sell Product' to upload a photo & mint a Product NFT."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredListings, key = { it.id }) { item ->
                            val isOwnListing = item.sellerUid.isNotBlank() && item.sellerUid == uiState.currentUid
                            MarketplaceListingCard(
                                item = item,
                                isOwnListing = isOwnListing,
                                priceOracle = uiState.priceOracle,
                                isBusy = uiState.isBusy,
                                onInspectNft = { onInspectNft(item.nftTokenId) },
                                onBuyWithEscrow = { onBuyWithEscrow(item) },
                                onRemoveListing = { onRemoveListing(item.id) }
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
                                currentUid = uiState.currentUid,
                                priceOracle = uiState.priceOracle,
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
                            isPrivacyDefaultOn = uiState.isPrivacyDefaultOn,
                            priceOracle = uiState.priceOracle,
                            availableCategories = availableCategories,
                            capturedItemImage = uiState.capturedItemImage,
                            onCaptureItemPhoto = onCaptureItemPhoto,
                            onUploadItemPhoto = onUploadItemPhoto,
                            onGenerateProductArt = onGenerateProductArt,
                            onCreateListing = onCreateListing
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketPriceOracleCard(
    oracle: DtraPriceOracleState,
    isPriceApiRunning: Boolean = false,
    priceApiPort: Int = 8787,
    localIpAddress: String = "127.0.0.1",
    allowPriceApiLanExposure: Boolean = false,
    priceApiStatusMessage: String? = null,
    onTogglePriceApi: (Boolean) -> Unit = {},
    onTogglePriceApiLanExposure: (Boolean) -> Unit = {},
    onOpenWebsiteBrowser: () -> Unit = {},
    onPreviewWebsiteInApp: () -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    val host = if (allowPriceApiLanExposure) localIpAddress.ifBlank { "127.0.0.1" } else "127.0.0.1"
    val apiUrl = "http://$host:$priceApiPort/api/v1/prices"
    var copiedNotice by remember { mutableStateOf(false) }
    val regimeColors = when (oracle.demandRegime) {
        DtraDemandRegime.HIGH_DEMAND, DtraDemandRegime.ACCUMULATION -> EmeraldContainer to EmeraldVerified
        DtraDemandRegime.BALANCED -> LatticeCyanContainer to LatticeCyan
        DtraDemandRegime.SUPPLY_SURPLUS -> AmberContainer to AmberWarning
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("market_price_oracle_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShowChart,
                        contentDescription = "Live DTRA Price Oracle",
                        tint = LatticeCyan
                    )
                    Column {
                        Text(
                            text = "Live Token Price Oracle",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "DAG Supply & Demand Pricing • SAFETH $0.10 • SFT $1.00 • DTRA Starts $10.00",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = oracle.demandRegime.label,
                    containerColor = regimeColors.first,
                    contentColor = regimeColors.second
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                oracle.quotes.forEach { quote ->
                    OracleQuoteChipCard(quote = quote)
                }
            }

            Text(
                text = "DTRA Circulating: ${DtraTokenRegistry.formatWholeUnits(oracle.dtraCirculatingSupply)} / ${DtraTokenRegistry.formatWholeUnits(oracle.dtraTotalSupply)} • Treasury Remaining: ${DtraTokenRegistry.formatWholeUnits(oracle.dtraTreasuryRemaining)} • Market Ops: ${oracle.activeUserMarketDemandCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(
                    1.dp,
                    if (isPriceApiRunning) EmeraldVerified.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Exchange Price API & Site",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                StatusPill(
                                    text = if (isPriceApiRunning) "API LIVE" else "API OFF",
                                    containerColor = if (isPriceApiRunning) EmeraldContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
                                    contentColor = if (isPriceApiRunning) EmeraldVerified else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "API Cadence: SAFETH & SFT 1x/24h • DTRA every 2h",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { onTogglePriceApi(!isPriceApiRunning) },
                            modifier = Modifier.testTag("price_api_toggle_button")
                        ) {
                            Text(if (isPriceApiRunning) "Stop API" else "Start API")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPreviewWebsiteInApp,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("preview_website_in_app_button")
                        ) {
                            Text("Preview Site")
                        }
                        OutlinedButton(
                            onClick = onOpenWebsiteBrowser,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_website_browser_button")
                        ) {
                            Text("Open in Browser")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Expose Price API to LAN",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (allowPriceApiLanExposure) {
                                    "Bound to LAN ($host) — visible on Wi-Fi"
                                } else {
                                    "Private loopback (127.0.0.1) only — zero Wi-Fi exposure"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = allowPriceApiLanExposure,
                            onCheckedChange = onTogglePriceApiLanExposure,
                            modifier = Modifier.testTag("price_api_lan_exposure_switch")
                        )
                    }

                    if (isPriceApiRunning) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = apiUrl,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = QuantumTeal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(apiUrl))
                                    copiedNotice = true
                                },
                                modifier = Modifier.testTag("copy_price_api_url_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy Price API URL",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (copiedNotice) "Copied" else "Copy")
                            }
                        }
                    } else if (!priceApiStatusMessage.isNullOrBlank()) {
                        Text(
                            text = priceApiStatusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = "Read-only JSON (/api/v1/prices, /ticker, /health) + HTML site (/site). Safeth Cash & Safeth Token update 1x/day; DTRA Token updates every 2h.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DtraSitePreviewDialog(
    oracle: DtraPriceOracleState,
    onOpenInBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val htmlWithLiveOracle = remember(
        oracle.safethCashUsd,
        oracle.safethTokenUsd,
        oracle.dtraTokenUsd,
        oracle.demandRegime,
        oracle.activeUserMarketDemandCount
    ) {
        val rawHtml = runCatching {
            context.assets.open("dtra_quantum_site.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse {
            "<!DOCTYPE html><html><body style='background:#05070b;color:#e6edf5;font-family:sans-serif;padding:24px'><h2>DTRA Quantum</h2><p>Website bundle asset missing.</p></body></html>"
        }
        val liveHook = """
            <script>
            window.__DTRA_LIVE_ORACLE = {
              schema: "dtra-price-oracle-v1",
              network: "dtra-pqc-p2p-mainnet-v1",
              baseCurrency: "USD",
              oracleSource: "DTRA_DAG_CONSENSUS_STATE",
              demandRegime: "${oracle.demandRegime.name}",
              dtraDemandOps: ${oracle.activeUserMarketDemandCount},
              updateCadenceSeconds: { SAFETH: 86400, SFT: 86400, DTRA: 7200 },
              prices: {
                SAFETH: ${String.format(Locale.US, "%.2f", oracle.safethCashUsd)},
                SFT: ${String.format(Locale.US, "%.2f", oracle.safethTokenUsd)},
                DTRA: ${String.format(Locale.US, "%.2f", oracle.dtraTokenUsd)}
              }
            };
            </script>
        """.trimIndent()
        if (rawHtml.contains("</body>", ignoreCase = true)) {
            rawHtml.replace("</body>", "$liveHook</body>", ignoreCase = true)
        } else {
            rawHtml + liveHook
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            shape = RoundedCornerShape(16.dp),
            color = ObsidianBg,
            border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DTRA Quantum Web Preview",
                            style = MaterialTheme.typography.titleSmall,
                            color = QuantumTeal
                        )
                        Text(
                            text = "Offline HTML Bundle • Live In-App Oracle",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = onOpenInBrowser,
                            modifier = Modifier.testTag("site_preview_browser_button")
                        ) {
                            Text("Browser")
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("site_preview_close_button")
                        ) {
                            Text("Close")
                        }
                    }
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    if (url.startsWith("https://dtra-quantum.local/")) {
                                        return false
                                    }
                                    return true
                                }
                            }
                            loadDataWithBaseURL(
                                "https://dtra-quantum.local/",
                                htmlWithLiveOracle,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(
                            "https://dtra-quantum.local/",
                            htmlWithLiveOracle,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun OracleQuoteChipCard(
    quote: TokenOracleQuote
) {
    val isNegative = quote.isDynamic && quote.deltaPercent < -0.005
    val isPositive = quote.isDynamic && quote.deltaPercent > 0.005
    val accent = when {
        !quote.isDynamic && quote.symbol == DtraTokenRegistry.SAFETH_CASH.symbol -> EmeraldVerified
        !quote.isDynamic -> LatticeCyan
        isNegative -> AmberWarning
        else -> QuantumTeal
    }
    val badgeBg = when {
        !quote.isDynamic -> MaterialTheme.colorScheme.surface
        isNegative -> CrimsonContainer
        else -> EmeraldContainer
    }
    val badgeFg = when {
        !quote.isDynamic -> MaterialTheme.colorScheme.onSurfaceVariant
        isNegative -> CrimsonTamper
        else -> EmeraldVerified
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .widthIn(min = 148.dp)
            .testTag("oracle_quote_${quote.symbol.lowercase(Locale.US)}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = quote.symbol,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                StatusPill(
                    text = quote.formattedDeltaPercent,
                    containerColor = badgeBg,
                    contentColor = badgeFg
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = quote.formattedUsdPrice,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isPositive) {
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = "Price rising",
                        tint = EmeraldVerified,
                        modifier = Modifier.size(16.dp)
                    )
                } else if (isNegative) {
                    Icon(
                        imageVector = Icons.Filled.TrendingDown,
                        contentDescription = "Price falling",
                        tint = CrimsonTamper,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = quote.statusNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MarketplaceListingCard(
    item: MarketplaceItem,
    isOwnListing: Boolean,
    priceOracle: DtraPriceOracleState,
    isBusy: Boolean,
    onInspectNft: () -> Unit,
    onBuyWithEscrow: () -> Unit,
    onRemoveListing: () -> Unit
) {
    val statusColors = when (item.status) {
        ListingStatus.AVAILABLE -> EmeraldContainer to EmeraldVerified
        ListingStatus.IN_ESCROW -> AmberContainer to AmberWarning
        ListingStatus.SOLD -> LatticeCyanContainer to LatticeCyan
    }
    val shieldedBitmap = remember(item.nftImagePath) {
        ImageNftVault.loadShieldedPreviewBitmap(item.nftImagePath)
    }
    val usdEquivalent = priceOracle.formatSafethMicroAsUsd(item.priceMicroSafeth)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isOwnListing) QuantumTeal.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isOwnListing) {
                        StatusPill(
                            text = "YOUR LISTING",
                            containerColor = LatticeCyanContainer,
                            contentColor = LatticeCyan
                        )
                    }
                    StatusPill(
                        text = item.status.label,
                        containerColor = statusColors.first,
                        contentColor = statusColors.second
                    )
                }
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
            MonospaceFieldRow("Escrow Price", "${formatSafeth(item.priceMicroSafeth)} ($usdEquivalent USD)")

            if (isOwnListing && item.status == ListingStatus.AVAILABLE) {
                Text(
                    text = "Visible to all peer accounts for purchase in escrow.",
                    style = MaterialTheme.typography.labelSmall,
                    color = LatticeCyan
                )
                OutlinedButton(
                    onClick = onRemoveListing,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remove_listing_${item.id}")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Remove Listing")
                }
            } else {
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
                            "Buy in Escrow (${formatSafeth(item.priceMicroSafeth)} • $usdEquivalent)"
                        } else {
                            item.status.label
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EscrowContractCard(
    escrow: EscrowTransaction,
    currentUid: String,
    priceOracle: DtraPriceOracleState,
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
    var trackingNumInput by remember(escrow.id, escrow.trackingNumber, escrow.trackingStatus) {
        mutableStateOf(
            if (escrow.isTrackingDeleted) ""
            else escrow.trackingNumber.ifBlank { "1Z999AA101${escrow.id.takeLast(4).uppercase()}" }
        )
    }
    var selectedStars by remember(escrow.id) { mutableIntStateOf(5) }
    var feedbackComment by remember(escrow.id) {
        mutableStateOf("Product arrived as described in great condition.")
    }

    val isBuyer = currentUid.isBlank() || escrow.buyerUid.isBlank() || escrow.buyerUid == currentUid
    val isSeller = currentUid.isBlank() || escrow.sellerUid.isBlank() || escrow.sellerUid == currentUid
    val roleLabel = when {
        escrow.buyerUid == currentUid && escrow.sellerUid == currentUid -> "BUYER & SELLER"
        escrow.buyerUid == currentUid -> "YOUR ROLE: BUYER"
        escrow.sellerUid == currentUid -> "YOUR ROLE: SELLER"
        else -> "NETWORK ESCROW"
    }

    val carriers = listOf("UPS", "FedEx", "USPS", "DHL")
    val statusColor = when (escrow.status) {
        EscrowStatus.FUNDED_LOCKED -> AmberContainer to AmberWarning
        EscrowStatus.DELIVERED_AWAITING_PGP -> LatticeCyanContainer to LatticeCyan
        EscrowStatus.RELEASED_SETTLED -> EmeraldContainer to EmeraldVerified
        EscrowStatus.DISPUTED, EscrowStatus.REFUNDED -> CrimsonContainer to CrimsonTamper
    }
    val usdValue = priceOracle.formatSafethMicroAsUsd(escrow.amountMicroSafeth)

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
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = escrow.itemTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Escrow ${escrow.id} • ${formatSafeth(escrow.amountMicroSafeth)} ($usdValue)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusPill(
                        text = escrow.status.label,
                        containerColor = statusColor.first,
                        contentColor = statusColor.second
                    )
                    StatusPill(
                        text = roleLabel,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = QuantumTeal
                    )
                }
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
                when {
                    escrow.isTrackingDeleted -> "Auto-deleted on positive feedback"
                    escrow.trackingNumber.isBlank() -> "Awaiting Carrier Tracking"
                    else -> "${escrow.trackingCarrier} #${escrow.trackingNumber} (${escrow.trackingStatus})"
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
                if (isSeller) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Step 1 (Seller): Shipment Tracking (Escrow On Hold)",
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
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Step 1: Waiting for Seller to upload carrier tracking and mark package DELIVERED before Buyer feedback unlocks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (escrow.isTrackingDelivered &&
                (escrow.status == EscrowStatus.DELIVERED_AWAITING_PGP || escrow.status == EscrowStatus.DISPUTED)
            ) {
                if (isBuyer) {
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
                                text = "Step 2 (Buyer): Leave Feedback to Release Escrow",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldVerified
                            )
                            Text(
                                text = "Package tracking confirms DELIVERED. Leaving Positive Feedback (4–5★) + PGP signature releases escrow funds on hold, claims the Product Image NFT, and automatically deletes all tracking information. Negative feedback (1–3★) keeps funds on hold.",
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
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LatticeCyanContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Step 2: Tracking is DELIVERED. Waiting for Buyer to submit Positive Feedback + PGP Release to unlock ${formatSafeth(escrow.amountMicroSafeth)} ($usdValue).",
                            style = MaterialTheme.typography.bodySmall,
                            color = LatticeCyan,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (escrow.feedbackRating.isNotBlank()) {
                MonospaceFieldRow(
                    "Buyer Feedback",
                    "${escrow.feedbackRating} (${escrow.feedbackStars}★) • ${escrow.feedbackComment}"
                )
            }

            if ((isBuyer || isSeller) && (escrow.status == EscrowStatus.FUNDED_LOCKED || escrow.status == EscrowStatus.DISPUTED)) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseCategoryDropdown(
    selectedCategory: String,
    categories: List<String>,
    marketplaceItems: List<MarketplaceItem>,
    onSelectCategory: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(categories) { listOf("All") + categories }
    val selectedCount = remember(selectedCategory, marketplaceItems) {
        if (selectedCategory == "All") marketplaceItems.size
        else marketplaceItems.count { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = if (selectedCategory == "All") {
                "All Categories ($selectedCount)"
            } else {
                "$selectedCategory ($selectedCount)"
            },
            onValueChange = {},
            readOnly = true,
            label = { Text("Category Filter") },
            leadingIcon = {
                Icon(Icons.Filled.Category, contentDescription = null, tint = LatticeCyan)
            },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .testTag("browse_category_dropdown")
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { cat ->
                val count = if (cat == "All") {
                    marketplaceItems.size
                } else {
                    marketplaceItems.count { it.category.equals(cat, ignoreCase = true) }
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (cat == "All") "All Categories ($count)" else "$cat ($count)"
                        )
                    },
                    onClick = {
                        onSelectCategory(cat)
                        expanded = false
                    },
                    modifier = Modifier.testTag(
                        "browse_category_option_${cat.lowercase(Locale.US).replace(" ", "_")}"
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateListingCard(
    isBusy: Boolean,
    isPrivacyDefaultOn: Boolean,
    priceOracle: DtraPriceOracleState,
    availableCategories: List<String>,
    capturedItemImage: SealedNftImage?,
    onCaptureItemPhoto: (File) -> Unit,
    onUploadItemPhoto: (Uri) -> Unit,
    onGenerateProductArt: (String, String) -> Unit,
    onCreateListing: (String, String, String, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember {
        mutableStateOf(availableCategories.firstOrNull() ?: ProductCategory.ELECTRONICS.displayName)
    }
    var isCustomCategory by remember { mutableStateOf(false) }
    var customCategoryText by remember { mutableStateOf("") }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf("1.500") }
    var isAnonymousListing by remember(isPrivacyDefaultOn) { mutableStateOf(isPrivacyDefaultOn) }

    val effectiveCategory = if (isCustomCategory) {
        customCategoryText.trim().take(60)
    } else {
        selectedCategory
    }

    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        val path = pendingCameraFilePath
        pendingCameraFilePath = null
        if (saved && !path.isNullOrBlank()) {
            onCaptureItemPhoto(File(path))
        }
    }

    val launchCameraCapture: () -> Unit = {
        runCatching {
            val (uri, file) = ImageNftVault.createCameraCaptureUri(context)
            pendingCameraFilePath = file.absolutePath
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            pendingCameraFilePath = null
            Toast.makeText(
                context,
                err.message ?: "No camera app available.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            Toast.makeText(
                context,
                "Camera permission is required to take a product photo.",
                Toast.LENGTH_SHORT
            ).show()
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
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    launchCameraCapture()
                                } else {
                                    runCatching {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Unable to request camera permission.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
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

                    OutlinedButton(
                        onClick = {
                            onGenerateProductArt(
                                title,
                                effectiveCategory.ifBlank { ProductCategory.ELECTRONICS.displayName }
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_product_art_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate Product Card Image")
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
            ExposedDropdownMenuBox(
                expanded = categoryDropdownExpanded,
                onExpandedChange = { categoryDropdownExpanded = !categoryDropdownExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = if (isCustomCategory) {
                        if (customCategoryText.isBlank()) "Custom Category (Enter below)" else customCategoryText
                    } else {
                        selectedCategory
                    },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Product Category") },
                    leadingIcon = {
                        Icon(Icons.Filled.Category, contentDescription = null, tint = QuantumTeal)
                    },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .testTag("listing_category_dropdown")
                )
                ExposedDropdownMenu(
                    expanded = categoryDropdownExpanded,
                    onDismissRequest = { categoryDropdownExpanded = false }
                ) {
                    availableCategories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat) },
                            onClick = {
                                selectedCategory = cat
                                isCustomCategory = false
                                categoryDropdownExpanded = false
                            },
                            modifier = Modifier.testTag(
                                "listing_category_option_${cat.lowercase(Locale.US).replace(" ", "_")}"
                            )
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "+ Create Custom Category",
                                color = QuantumTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = QuantumTeal)
                        },
                        onClick = {
                            isCustomCategory = true
                            categoryDropdownExpanded = false
                        },
                        modifier = Modifier.testTag("listing_category_create_custom")
                    )
                }
            }

            if (isCustomCategory) {
                OutlinedTextField(
                    value = customCategoryText,
                    onValueChange = { next ->
                        if (next.length <= 60) {
                            customCategoryText = next
                        }
                    },
                    label = { Text("Custom Category Name") },
                    supportingText = {
                        Text("Added to Marketplace category dropdown automatically (${customCategoryText.trim().length}/60)")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("listing_custom_category_input")
                )
            }
            val parsedPrice = priceText.trim().replace(",", "").toDoubleOrNull()
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Escrow Price (SAFETH Cash)") },
                supportingText = {
                    val estUsd = if (parsedPrice != null && parsedPrice.isFinite() && parsedPrice > 0.0) {
                        DtraPriceOracle.formatUsdTotal(parsedPrice * priceOracle.safethCashUsd)
                    } else {
                        "$0.00"
                    }
                    Text(
                        text = "≈ $estUsd USD (${DtraPriceOracle.formatTokenUsd(priceOracle.safethCashUsd)} / SAFETH Cash) • Max 1,000,000"
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("listing_price_input")
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isAnonymousListing) MaterialTheme.colorScheme.surfaceVariant else AmberContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, if (isAnonymousListing) QuantumTeal else AmberWarning)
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
                            text = "Default-ON DAG Ring Anonymous Listing",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isAnonymousListing) "Privacy Active: Seller identity masked + ML-LSAG DAG Ring proof attached"
                            else "Privacy Opt-Out: Standard public merchant identity",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAnonymousListing) MaterialTheme.colorScheme.onSurfaceVariant else AmberWarning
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
                onClick = {
                    onCreateListing(title, description, effectiveCategory, priceText, isAnonymousListing)
                },
                enabled = !isBusy && title.isNotBlank() && effectiveCategory.isNotBlank() && capturedItemImage != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("publish_listing_button")
            ) {
                Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    when {
                        capturedItemImage == null -> "Upload or Take Product Photo First"
                        effectiveCategory.isBlank() -> "Enter Custom Category Name"
                        isAnonymousListing -> "List Product Anonymously (ZK)"
                        else -> "List Product & Mint Image NFT"
                    }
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
