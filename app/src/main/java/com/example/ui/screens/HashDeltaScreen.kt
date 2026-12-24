package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.contracts.DexOrderListing
import com.example.dlt.contracts.DexOrderStatus
import com.example.dlt.contracts.DexQuoteCurrency
import com.example.dlt.contracts.DtraHashDeltaContract
import com.example.dlt.contracts.DtraHashDeltaDex
import com.example.ui.DltUiState
import com.example.ui.HashDeltaProofSummary
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantumTeal
import com.example.ui.theme.QuantumTealDark
import java.math.BigInteger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HashDeltaMode(val label: String, val tag: String) {
    ORDER_BOOK("Order Book DEX", "hashdelta_tab_orderbook"),
    GITHUB_WEB("GitHub DEX (Web)", "hashdelta_tab_github"),
    PQC_PROOFS("PQC Proofs", "hashdelta_tab_proofs")
}

private class HashDeltaApiJsBridge(
    private val apiBaseUrlProvider: () -> String,
    private val orderBookJsonProvider: () -> String,
    private val tokensJsonProvider: () -> String,
    private val pricesJsonProvider: () -> String,
    private val summaryJsonProvider: () -> String,
    private val onListOrder: (symbol: String, qty: String, price: String, quote: String, memo: String) -> Unit,
    private val onFillOrder: (orderId: String, qty: String) -> Unit,
    private val onCancelOrder: (orderId: String) -> Unit
) {
    @JavascriptInterface
    fun getApiBaseUrl(): String = apiBaseUrlProvider()

    @JavascriptInterface
    fun getOrderBookJson(): String = orderBookJsonProvider()

    @JavascriptInterface
    fun getTokensJson(): String = tokensJsonProvider()

    @JavascriptInterface
    fun getPricesJson(): String = pricesJsonProvider()

    @JavascriptInterface
    fun getSummaryJson(): String = summaryJsonProvider()

    @JavascriptInterface
    fun listWalletToken(
        symbol: String,
        quantity: String,
        requestedPrice: String,
        quoteCurrency: String,
        memo: String = ""
    ) {
        onListOrder(symbol, quantity, requestedPrice, quoteCurrency, memo)
    }

    @JavascriptInterface
    fun fillOrder(orderId: String, quantity: String = "") {
        onFillOrder(orderId, quantity)
    }

    @JavascriptInterface
    fun cancelOrder(orderId: String) {
        onCancelOrder(orderId)
    }
}

private fun attachHashDeltaBridge(webView: WebView, bridge: HashDeltaApiJsBridge) {
    webView.addJavascriptInterface(bridge, "DtraApi")
    webView.addJavascriptInterface(bridge, "DtraQuantum")
}

@Composable
fun HashDeltaScreen(
    uiState: DltUiState,
    onEnsureApiStarted: () -> Unit = {},
    onListTokenOnDex: (selectedTokenName: String, qtyText: String, requestedPriceText: String, quoteCurrency: String, memo: String) -> Unit = { _, _, _, _, _ -> },
    onFillDexOrder: (orderId: String, qtyText: String) -> Unit = { _, _ -> },
    onCancelDexOrder: (orderId: String) -> Unit = {},
    onBuildOrderBookJson: () -> String = { "{}" },
    onBuildTokensJson: () -> String = { "{}" },
    onBuildPricesJson: () -> String = { "{}" },
    onBuildSummaryJson: () -> String = { "{}" },
    onRunOneClickHashDelta: () -> Unit,
    onRunCustomHashDelta: (baseline: String, target: String, label: String) -> Unit,
    onOpenTokenLaunchpad: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeMode by remember { mutableStateOf(HashDeltaMode.ORDER_BOOK) }

    LaunchedEffect(Unit) {
        onEnsureApiStarted()
    }

    val sortedBlocks = remember(uiState.blocks) { uiState.blocks.sortedByDescending { it.index } }
    val tipBlock = sortedBlocks.firstOrNull()
    val prevBlock = sortedBlocks.getOrNull(1)

    val liveTokenBalancesSnapshot = remember(
        uiState.allDtraTokenStates,
        uiState.receivedTokenBalances,
        uiState.availableSafethExactFormatted,
        uiState.walletAddress,
        tipBlock?.consensusRound,
        tipBlock?.blockHash,
        uiState.isTokenAdmin
    ) {
        val balMap = uiState.allDtraTokenStates.associate { st ->
            st.spec.symbol.uppercase(Locale.US) to uiState.displayWholeBalanceForSymbol(st.spec.symbol)
        }
        DtraHashDeltaContract.buildLiveTokensAndBalancesSnapshot(
            tokenStates = uiState.allDtraTokenStates,
            balancesBySymbol = balMap,
            walletAddress = uiState.walletAddress,
            tipRound = tipBlock?.consensusRound ?: 1L,
            tipBlockHash = tipBlock?.blockHash ?: "0".repeat(24),
            microSafethFormatted = uiState.availableSafethExactFormatted
        )
    }

    val defaultBaseline = remember(prevBlock?.blockHash, tipBlock?.blockHash) {
        DtraHashDeltaContract.buildTokensGenesisBaselineSnapshot()
    }
    var baselineText by remember { mutableStateOf(defaultBaseline) }
    var targetText by remember { mutableStateOf(liveTokenBalancesSnapshot) }
    var labelText by remember { mutableStateOf("DTRA Tokens & Balances") }
    val liveDelta = remember(baselineText, targetText) {
        DtraHashDeltaContract.computeHashDelta(baselineText, targetText)
    }

    // Order book listing form state
    val tokenOptions = remember(uiState.allDtraTokenStates) {
        uiState.allDtraTokenStates.map { it.spec.symbol }
    }
    var selectedListToken by remember(tokenOptions) {
        mutableStateOf(
            tokenOptions.lastOrNull { sym ->
                uiState.displayWholeBalanceForSymbol(sym) > BigInteger.ZERO
            } ?: tokenOptions.firstOrNull() ?: DtraTokenRegistry.SAFETH_TOKEN.symbol
        )
    }
    var listQtyText by remember { mutableStateOf("100") }
    var listPriceText by remember { mutableStateOf("1.50") }
    var listQuoteCurrency by remember(selectedListToken) {
        mutableStateOf(
            if (selectedListToken.equals(DtraTokenRegistry.SAFETH_CASH.symbol, ignoreCase = true)) {
                "USD"
            } else {
                "SAFETH"
            }
        )
    }
    var listMemoText by remember { mutableStateOf("") }
    var orderSymbolFilter by remember { mutableStateOf("ALL") }

    // GitHub DEX WebView state
    var webUrlInput by remember { mutableStateOf(DtraHashDeltaDex.GITHUB_PAGES_DEX_URL) }
    var activeWebUrl by remember { mutableStateOf(DtraHashDeltaDex.GITHUB_PAGES_DEX_URL) }
    var webErrorBanner by remember { mutableStateOf<String?>(null) }
    var webProgress by remember { mutableIntStateOf(0) }
    var webReloadNonce by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            // Top bar + mode switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("hashdelta_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dApps"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HashDelta DEX",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${DtraHashDeltaDex.GITHUB_REPO_URL.removePrefix("https://")} • Reads DTRA HTTP API",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = QuantumTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StatusPill(
                        text = if (uiState.isPriceApiRunning) "API :${uiState.priceApiPort}" else "API STARTING",
                        containerColor = if (uiState.isPriceApiRunning) EmeraldContainer else AmberContainer,
                        contentColor = if (uiState.isPriceApiRunning) EmeraldVerified else AmberWarning
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HashDeltaMode.entries.forEach { mode ->
                        FilterChip(
                            selected = activeMode == mode,
                            onClick = { activeMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag(mode.tag)
                        )
                    }
                }
            }

            if (activeMode == HashDeltaMode.GITHUB_WEB) {
                HashDeltaGithubWebPane(
                    uiState = uiState,
                    webUrlInput = webUrlInput,
                    onWebUrlInputChange = { webUrlInput = it },
                    activeWebUrl = activeWebUrl,
                    onLoadUrl = { target ->
                        webErrorBanner = null
                        webUrlInput = target
                        activeWebUrl = target
                        webReloadNonce++
                    },
                    webErrorBanner = webErrorBanner,
                    onWebError = { errMsg -> webErrorBanner = errMsg },
                    webProgress = webProgress,
                    onProgressChange = { webProgress = it },
                    reloadNonce = webReloadNonce,
                    onListTokenOnDex = onListTokenOnDex,
                    onFillDexOrder = onFillDexOrder,
                    onCancelDexOrder = onCancelDexOrder,
                    onBuildOrderBookJson = onBuildOrderBookJson,
                    onBuildTokensJson = onBuildTokensJson,
                    onBuildPricesJson = onBuildPricesJson,
                    onBuildSummaryJson = onBuildSummaryJson,
                    onSwitchToBuiltInDex = { activeMode = HashDeltaMode.ORDER_BOOK }
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("hashdelta_screen_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (activeMode == HashDeltaMode.ORDER_BOOK) {
                        item {
                            DexApiEndpointBannerCard(
                                uiState = uiState,
                                onCopyUrl = { url ->
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("DTRA HashDelta API", url))
                                    Toast.makeText(context, "Copied API URL: $url", Toast.LENGTH_SHORT).show()
                                },
                                onOpenGithubWeb = {
                                    webErrorBanner = null
                                    activeWebUrl = DtraHashDeltaDex.GITHUB_PAGES_DEX_URL
                                    webUrlInput = DtraHashDeltaDex.GITHUB_PAGES_DEX_URL
                                    activeMode = HashDeltaMode.GITHUB_WEB
                                },
                                onOpenGithubBrowser = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(DtraHashDeltaDex.GITHUB_REPO_URL))
                                        )
                                    }
                                },
                                onOpenTokenLaunchpad = onOpenTokenLaunchpad
                            )
                        }

                        item {
                            DexListWalletTokenCard(
                                uiState = uiState,
                                tokenOptions = tokenOptions,
                                selectedToken = selectedListToken,
                                onSelectToken = { selectedListToken = it },
                                qtyText = listQtyText,
                                onQtyChange = { listQtyText = it },
                                priceText = listPriceText,
                                onPriceChange = { listPriceText = it },
                                quoteCurrency = listQuoteCurrency,
                                onQuoteChange = { listQuoteCurrency = it },
                                memoText = listMemoText,
                                onMemoChange = { listMemoText = it.take(80) },
                                onSubmitList = {
                                    onListTokenOnDex(
                                        selectedListToken,
                                        listQtyText,
                                        listPriceText,
                                        listQuoteCurrency,
                                        listMemoText
                                    )
                                }
                            )
                        }

                        item {
                            val filteredOrders = remember(uiState.dexOrders, orderSymbolFilter) {
                                if (orderSymbolFilter == "ALL") uiState.dexOrders
                                else uiState.dexOrders.filter { it.symbol.equals(orderSymbolFilter, ignoreCase = true) }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "HashDelta Order Book",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Live from ${uiState.exchangeApiBaseUrl}/api/v1/orderbook",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = LatticeCyan,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusPill(
                                        text = "${uiState.openDexOrders.size} OPEN",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldVerified
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = orderSymbolFilter == "ALL",
                                        onClick = { orderSymbolFilter = "ALL" },
                                        label = { Text("All (${uiState.openDexOrders.size})") },
                                        modifier = Modifier.testTag("dex_filter_all")
                                    )
                                    tokenOptions.forEach { sym ->
                                        val symCount = uiState.openDexOrders.count { it.symbol.equals(sym, ignoreCase = true) }
                                        FilterChip(
                                            selected = orderSymbolFilter == sym,
                                            onClick = { orderSymbolFilter = sym },
                                            label = { Text("$sym ($symCount)") },
                                            modifier = Modifier.testTag("dex_filter_${sym.lowercase(Locale.US)}")
                                        )
                                    }
                                }

                                if (filteredOrders.isEmpty()) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("dex_empty_orderbook_card")
                                    ) {
                                        Text(
                                            text = "No orders listed yet. Select a token from your wallet above, enter your requested price, and tap \"List to Order Book\".",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val visibleOrders = if (orderSymbolFilter == "ALL") {
                            uiState.dexOrders
                        } else {
                            uiState.dexOrders.filter { it.symbol.equals(orderSymbolFilter, ignoreCase = true) }
                        }
                        items(visibleOrders, key = { it.orderId }) { order ->
                            DexOrderRowCard(
                                order = order,
                                isMyOrder = order.sellerAddress.lowercase(Locale.US) in uiState.myWalletAddresses,
                                isBusy = uiState.isBusy,
                                onFillOrder = { qty -> onFillDexOrder(order.orderId, qty) },
                                onCancelOrder = { onCancelDexOrder(order.orderId) }
                            )
                        }

                        item {
                            LiveDtraTokensBalancesCard(
                                uiState = uiState,
                                onOpenTokenLaunchpad = onOpenTokenLaunchpad
                            )
                        }
                    } else {
                        // PQC Proofs tab (preserves one-click + custom HashDelta PQC XOR proofs)
                        item {
                            HashDeltaProofHeroCard(
                                uiState = uiState,
                                tipRound = tipBlock?.consensusRound ?: 0L,
                                onRunOneClickHashDelta = onRunOneClickHashDelta
                            )
                        }

                        item {
                            LiveDtraTokensBalancesCard(
                                uiState = uiState,
                                onOpenTokenLaunchpad = onOpenTokenLaunchpad
                            )
                        }

                        item {
                            HashDeltaCustomAnalyzerCard(
                                labelText = labelText,
                                onLabelChange = { labelText = it },
                                baselineText = baselineText,
                                onBaselineChange = { baselineText = it },
                                targetText = targetText,
                                onTargetChange = { targetText = it },
                                liveDelta = liveDelta,
                                prevBlockRound = prevBlock?.consensusRound ?: 0L,
                                prevBlockHash = prevBlock?.blockHash ?: "0",
                                tipBlockRound = tipBlock?.consensusRound ?: 1L,
                                tipBlockHash = tipBlock?.blockHash ?: "0",
                                tipMerkleRoot = tipBlock?.merkleRoot ?: "0".repeat(64),
                                liveTokenBalancesSnapshot = liveTokenBalancesSnapshot,
                                isBusy = uiState.isBusy,
                                onAnchorCustomProof = {
                                    onRunCustomHashDelta(baselineText, targetText, labelText)
                                },
                                onCopyXor = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("HashDelta XOR", liveDelta.deltaXorHex))
                                    Toast.makeText(context, "Copied 256-bit HashDelta XOR digest!", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "On-Chain HashDelta Proofs",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Persisted on DTRA DAG & synced over P2P • $COPYRIGHT_SAFETH_MINISTRIES",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = "${uiState.hashDeltaProofs.size} VERIFIED",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldVerified
                                )
                            }
                        }

                        if (uiState.hashDeltaProofs.isEmpty()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("hashdelta_empty_proofs_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Hub,
                                            contentDescription = null,
                                            tint = QuantumTeal
                                        )
                                        Text(
                                            text = "No HashDelta proofs anchored yet. Tap \"1-Click Run HashDelta on DTRA\" above to commit your first verified proof.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(uiState.hashDeltaProofs, key = { it.recordId }) { proof ->
                                HashDeltaProofCard(
                                    proof = proof,
                                    onCopyXor = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("HashDelta Proof", proof.deltaXorHex))
                                        Toast.makeText(context, "Copied HashDelta proof XOR!", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DexApiEndpointBannerCard(
    uiState: DltUiState,
    onCopyUrl: (String) -> Unit,
    onOpenGithubWeb: () -> Unit,
    onOpenGithubBrowser: () -> Unit,
    onOpenTokenLaunchpad: () -> Unit
) {
    val apiOrderbookUrl = "${uiState.exchangeApiBaseUrl}/api/v1/orderbook"
    Surface(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, QuantumTeal.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            ObsidianSurface,
                            QuantumTealDark.copy(alpha = 0.85f),
                            ObsidianSurface
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = QuantumTeal.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Api,
                            contentDescription = "HashDelta DEX API",
                            tint = QuantumTeal,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HashDelta DEX • Read Our API",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Wallet listings publish to the DTRA DAG & live HTTP API (/api/v1/orderbook, /api/v1/tokens).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBg.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = apiOrderbookUrl,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = EmeraldVerified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dex_api_endpoint_label")
                        )
                        IconButton(
                            onClick = { onCopyUrl(apiOrderbookUrl) },
                            modifier = Modifier.testTag("dex_copy_api_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy Order Book API URL",
                                tint = LatticeCyan
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenGithubWeb,
                        modifier = Modifier.testTag("dex_launch_github_web_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = "Open GitHub DEX WebView",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("GitHub DEX Web")
                    }
                    OutlinedButton(
                        onClick = onOpenGithubBrowser,
                        modifier = Modifier.testTag("dex_open_github_repo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open GitHub Repository",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("GitHub Repo")
                    }
                    OutlinedButton(
                        onClick = onOpenTokenLaunchpad,
                        modifier = Modifier.testTag("dex_open_launchpad_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RocketLaunch,
                            contentDescription = "Onboard New Token",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Onboard Token")
                    }
                }
            }
        }
    }
}

@Composable
private fun DexListWalletTokenCard(
    uiState: DltUiState,
    tokenOptions: List<String>,
    selectedToken: String,
    onSelectToken: (String) -> Unit,
    qtyText: String,
    onQtyChange: (String) -> Unit,
    priceText: String,
    onPriceChange: (String) -> Unit,
    quoteCurrency: String,
    onQuoteChange: (String) -> Unit,
    memoText: String,
    onMemoChange: (String) -> Unit,
    onSubmitList: () -> Unit
) {
    val launchedState = uiState.launchedTokenState(selectedToken)
    val availWhole = uiState.displayWholeBalanceForSymbol(selectedToken)
    val parsedQty = DtraTokenRegistry.parsePositiveWholeAmount(qtyText)
    val settleSym = DtraHashDeltaDex.settlementSymbolForQuote(quoteCurrency)
    val settleTotal = if (parsedQty != null) {
        DtraHashDeltaDex.computeSettlementQuoteAmount(parsedQty, priceText, quoteCurrency)
    } else null

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, LatticeCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dex_list_token_card")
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
                        imageVector = Icons.Filled.Storefront,
                        contentDescription = "List Wallet Token",
                        tint = LatticeCyan
                    )
                    Column {
                        Text(
                            text = "List Wallet Token to Order Book",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Available: ${DtraTokenRegistry.formatWholeUnits(availWhole)} $selectedToken",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldVerified
                        )
                    }
                }
                StatusPill(
                    text = selectedToken,
                    containerColor = LatticeCyanContainer,
                    contentColor = LatticeCyan
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tokenOptions.forEach { sym ->
                    FilterChip(
                        selected = selectedToken.equals(sym, ignoreCase = true),
                        onClick = { onSelectToken(sym) },
                        label = { Text(sym) },
                        modifier = Modifier.testTag("dex_select_token_${sym.lowercase(Locale.US)}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = onQtyChange,
                    label = { Text("Quantity ($selectedToken)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dex_list_qty_input")
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = onPriceChange,
                    label = { Text("Requested Price") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dex_list_price_input")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DexQuoteCurrency.entries.forEach { quote ->
                    FilterChip(
                        selected = quoteCurrency == quote.symbol,
                        onClick = { onQuoteChange(quote.symbol) },
                        label = { Text(quote.label) },
                        modifier = Modifier.testTag("dex_quote_${quote.symbol.lowercase(Locale.US)}")
                    )
                }
            }

            OutlinedTextField(
                value = memoText,
                onValueChange = onMemoChange,
                label = { Text("Memo / Terms (Optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dex_list_memo_input")
            )

            if (settleTotal != null && parsedQty != null) {
                Text(
                    text = "Order Summary: ${DtraTokenRegistry.formatWholeUnits(parsedQty)} $selectedToken @ $priceText $quoteCurrency • Total Settlement: ${DtraTokenRegistry.formatWholeUnits(settleTotal)} $settleSym",
                    style = MaterialTheme.typography.labelMedium,
                    color = QuantumTeal
                )
            }

            Button(
                onClick = onSubmitList,
                enabled = !uiState.isBusy && launchedState?.isLaunched == true,
                colors = ButtonDefaults.buttonColors(
                    containerColor = QuantumTeal,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dex_submit_list_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isBusy) "Publishing to Order Book…" else "List $selectedToken @ Requested Price",
                    fontWeight = FontWeight.Bold
                )
            }

            if (!uiState.dexFeedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.dexFeedbackIsError) AmberContainer else EmeraldContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dex_feedback_banner")
                ) {
                    Text(
                        text = uiState.dexFeedbackMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.dexFeedbackIsError) AmberWarning else EmeraldVerified,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DexOrderRowCard(
    order: DexOrderListing,
    isMyOrder: Boolean,
    isBusy: Boolean,
    onFillOrder: (qtyText: String) -> Unit,
    onCancelOrder: () -> Unit
) {
    var fillQtyInput by remember(order.orderId, order.remainingAmount) {
        mutableStateOf(order.remainingAmount.toString())
    }
    val statusColors = when (order.status) {
        DexOrderStatus.OPEN -> EmeraldContainer to EmeraldVerified
        DexOrderStatus.FILLED -> LatticeCyanContainer to LatticeCyan
        DexOrderStatus.CANCELLED -> AmberContainer to AmberWarning
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (order.status == DexOrderStatus.OPEN) EmeraldVerified.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dex_order_row_${order.orderId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                            text = "${DtraTokenRegistry.formatWholeUnits(order.remainingAmount)} ${order.symbol}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        StatusPill(
                            text = "@ ${order.requestedPriceText} ${order.quoteCurrency}",
                            containerColor = LatticeCyanContainer,
                            contentColor = LatticeCyan
                        )
                    }
                    Text(
                        text = "${order.tokenName} • Est ${DtraPriceOracle.formatTokenUsd(order.estimatedUsdPerToken)}/token • Seller: ${order.sellerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                    Text(
                        text = "ID: ${order.orderId} • Round #${order.roundNumber} • ${order.sellerAddress.take(18)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = QuantumTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = order.status.name,
                    containerColor = statusColors.first,
                    contentColor = statusColors.second
                )
            }

            if (order.memo.isNotBlank()) {
                Text(
                    text = "Note: ${order.memo}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (order.status == DexOrderStatus.OPEN && order.remainingAmount > BigInteger.ZERO) {
                if (isMyOrder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Your Wallet Listing • Settles in ${order.settlementQuoteSymbol}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LatticeCyan,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onCancelOrder,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("dex_cancel_order_${order.orderId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Cancel,
                                contentDescription = "Cancel Listing",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Order")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = fillQtyInput,
                            onValueChange = { fillQtyInput = it },
                            label = { Text("Buy Qty") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dex_fill_qty_${order.orderId}")
                        )
                        Button(
                            onClick = { onFillOrder(fillQtyInput) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                            modifier = Modifier.testTag("dex_fill_order_${order.orderId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ShoppingCart,
                                contentDescription = "Buy from Order Book",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buy")
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HashDeltaGithubWebPane(
    uiState: DltUiState,
    webUrlInput: String,
    onWebUrlInputChange: (String) -> Unit,
    activeWebUrl: String,
    onLoadUrl: (String) -> Unit,
    webErrorBanner: String?,
    onWebError: (String?) -> Unit,
    webProgress: Int,
    onProgressChange: (Int) -> Unit,
    reloadNonce: Int,
    onListTokenOnDex: (selectedTokenName: String, qtyText: String, requestedPriceText: String, quoteCurrency: String, memo: String) -> Unit,
    onFillDexOrder: (orderId: String, qtyText: String) -> Unit,
    onCancelDexOrder: (orderId: String) -> Unit,
    onBuildOrderBookJson: () -> String,
    onBuildTokensJson: () -> String,
    onBuildPricesJson: () -> String,
    onBuildSummaryJson: () -> String,
    onSwitchToBuiltInDex: () -> Unit
) {
    val context = LocalContext.current
    val latestApiBase by rememberUpdatedState(uiState.exchangeApiBaseUrl)
    val latestOrderBookJson by rememberUpdatedState(onBuildOrderBookJson)
    val latestTokensJson by rememberUpdatedState(onBuildTokensJson)
    val latestPricesJson by rememberUpdatedState(onBuildPricesJson)
    val latestSummaryJson by rememberUpdatedState(onBuildSummaryJson)
    val latestListHandler by rememberUpdatedState(onListTokenOnDex)
    val latestFillHandler by rememberUpdatedState(onFillDexOrder)
    val latestCancelHandler by rememberUpdatedState(onCancelDexOrder)

    val jsBridge: HashDeltaApiJsBridge = remember {
        HashDeltaApiJsBridge(
            apiBaseUrlProvider = { latestApiBase },
            orderBookJsonProvider = { latestOrderBookJson() },
            tokensJsonProvider = { latestTokensJson() },
            pricesJsonProvider = { latestPricesJson() },
            summaryJsonProvider = { latestSummaryJson() },
            onListOrder = { sym, qty, price, quote, memo ->
                latestListHandler(sym, qty, price, quote, memo)
            },
            onFillOrder = { id, qty -> latestFillHandler(id, qty) },
            onCancelOrder = { id -> latestCancelHandler(id) }
        )
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(uiState.dexOrders, uiState.allDtraTokenStates, uiState.priceApiPort, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val escapedBase = uiState.exchangeApiBaseUrl.replace("\"", "\\\"")
        val summaryJson = latestSummaryJson()
        val script = """
            (function() {
              try {
                window.__DTRA_API_BASE__ = "$escapedBase";
                window.__DTRA_API_SUMMARY__ = $summaryJson;
                window.dispatchEvent(new CustomEvent("dtra:api-update", { detail: window.__DTRA_API_SUMMARY__ }));
              } catch (e) {}
            })();
        """.trimIndent()
        wv.evaluateJavascript(script, null)
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = activeWebUrl == DtraHashDeltaDex.GITHUB_PAGES_DEX_URL,
                onClick = { onLoadUrl(DtraHashDeltaDex.GITHUB_PAGES_DEX_URL) },
                label = { Text("Netlify DEX") },
                modifier = Modifier.testTag("github_dex_preset_pages")
            )
            FilterChip(
                selected = activeWebUrl == DtraHashDeltaDex.GITHUB_REPO_URL,
                onClick = { onLoadUrl(DtraHashDeltaDex.GITHUB_REPO_URL) },
                label = { Text("GitHub Repo") },
                modifier = Modifier.testTag("github_dex_preset_repo")
            )
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeWebUrl)))
                    }
                },
                modifier = Modifier.testTag("github_dex_open_external_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open in Browser",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Browser")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = webUrlInput,
                onValueChange = onWebUrlInputChange,
                label = { Text("HashDelta DEX URL") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("github_dex_url_input")
            )
            IconButton(
                onClick = {
                    val trimmed = webUrlInput.trim().let { raw ->
                        if (raw.startsWith("https://") || raw.startsWith("http://")) raw else "https://$raw"
                    }
                    onLoadUrl(trimmed)
                },
                modifier = Modifier.testTag("github_dex_reload_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Load HashDelta DEX URL",
                    tint = QuantumTeal
                )
            }
        }

        Text(
            text = "API Bridge Active: ${uiState.exchangeApiBaseUrl}/api/v1/orderbook • window.DtraApi",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = EmeraldVerified,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (webProgress in 1..99) {
            LinearProgressIndicator(
                progress = { webProgress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = QuantumTeal
            )
        }

        if (!webErrorBanner.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AmberContainer,
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("github_dex_error_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = webErrorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarning
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSwitchToBuiltInDex,
                            colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                            modifier = Modifier.testTag("github_dex_fallback_builtin_button")
                        ) {
                            Text("Use Built-In Order Book DEX")
                        }
                        OutlinedButton(
                            onClick = { onLoadUrl(DtraHashDeltaDex.GITHUB_REPO_URL) },
                            modifier = Modifier.testTag("github_dex_load_repo_fallback_button")
                        ) {
                            Text("Load GitHub Repo")
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(bottom = 12.dp)
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        attachHashDeltaBridge(this, jsBridge)
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                onProgressChange(newProgress)
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val scheme = request?.url?.scheme?.lowercase(Locale.US)
                                return scheme != "https" && scheme != "http"
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                val escaped = latestApiBase.replace("\"", "\\\"")
                                val summaryJson = latestSummaryJson()
                                view?.evaluateJavascript(
                                    """
                                    (function() {
                                      try {
                                        window.__DTRA_API_BASE__ = "$escaped";
                                        window.__DTRA_API_SUMMARY__ = $summaryJson;
                                        window.dispatchEvent(new CustomEvent("dtra:api-update", { detail: window.__DTRA_API_SUMMARY__ }));
                                      } catch (e) {}
                                    })();
                                    """.trimIndent(),
                                    null
                                )
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    onWebError("Could not reach ${request.url} (${error?.description ?: "network error"}). Our API (${latestApiBase}) is live — use Built-In Order Book DEX or check repo Pages settings.")
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?
                            ) {
                                if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                    onWebError("${request.url} returned HTTP ${errorResponse?.statusCode}. Switch to Built-In Order Book DEX or try ${DtraHashDeltaDex.GITHUB_REPO_URL}.")
                                }
                            }
                        }
                        loadUrl(activeWebUrl)
                        webViewRef = this
                    }
                },
                update = { view ->
                    if (view.url != activeWebUrl || view.tag != reloadNonce) {
                        view.tag = reloadNonce
                        view.loadUrl(activeWebUrl)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hashdelta_github_webview")
            )
        }
    }
}

@Composable
private fun LiveDtraTokensBalancesCard(
    uiState: DltUiState,
    onOpenTokenLaunchpad: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hashdelta_live_tokens_card")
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
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = "Live DTRA Quantum Tokens and Balances",
                        tint = EmeraldVerified
                    )
                    Column {
                        Text(
                            text = "Live Tokens & Balances on DTRA Quantum",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Synced to /api/v1/tokens • ${uiState.allDtraTokenStates.count { it.isLaunched }}/${uiState.allDtraTokenStates.size} live",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = "${uiState.customTokenStates.size} CUSTOM",
                    containerColor = LatticeCyanContainer,
                    contentColor = LatticeCyan
                )
            }

            uiState.allDtraTokenStates.forEach { st ->
                val sym = st.spec.symbol
                val balWhole = uiState.displayWholeBalanceForSymbol(sym)
                val balDisplay = when {
                    sym == DtraTokenRegistry.SAFETH_CASH.symbol && !uiState.isTokenAdmin && balWhole == BigInteger.ZERO ->
                        uiState.availableSafethExactFormatted
                    else -> "${DtraTokenRegistry.formatWholeUnits(balWhole)} $sym"
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (st.spec.isCustomOnboarded) LatticeCyan.copy(alpha = 0.45f)
                        else QuantumTeal.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hashdelta_token_row_${sym.lowercase(Locale.US)}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${st.spec.displayName} ($sym)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                StatusPill(
                                    text = if (st.spec.isCustomOnboarded) st.spec.issuerName.take(14) else "CORE",
                                    containerColor = if (st.spec.isCustomOnboarded) LatticeCyanContainer else EmeraldContainer,
                                    contentColor = if (st.spec.isCustomOnboarded) LatticeCyan else EmeraldVerified
                                )
                            }
                            Text(
                                text = if (st.isLaunched) {
                                    "Supply: ${st.supplyFormatted} / ${st.maxSupplyLabel} • R#${st.launchRound ?: 0L}"
                                } else {
                                    "Pending genesis • Cap: ${st.maxSupplyLabel}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = "BAL: $balDisplay",
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldVerified
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenTokenLaunchpad,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hashdelta_onboard_token_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = "Onboard New Token",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Onboard User / Company Token on DTRA Quantum")
            }
        }
    }
}

@Composable
private fun HashDeltaProofHeroCard(
    uiState: DltUiState,
    tipRound: Long,
    onRunOneClickHashDelta: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, QuantumTeal.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            ObsidianSurface,
                            QuantumTealDark.copy(alpha = 0.85f),
                            ObsidianSurface
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = QuantumTeal.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = "HashDelta PQC State Diff",
                            tint = QuantumTeal,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "One-Click DTRA HashDelta",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Reads all ${uiState.allDtraTokenStates.size} DTRA Quantum tokens & live balances and commits a signed HASH_DELTA proof onto Round #${tipRound + 1L}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = onRunOneClickHashDelta,
                    enabled = !uiState.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QuantumTeal,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hashdelta_screen_one_click_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (uiState.isBusy) "Anchoring HashDelta on DTRA…" else "1-Click Run HashDelta on DTRA",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!uiState.hashDeltaFeedbackMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (uiState.hashDeltaFeedbackIsError) AmberContainer else EmeraldContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hashdelta_feedback_banner")
                    ) {
                        Text(
                            text = uiState.hashDeltaFeedbackMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.hashDeltaFeedbackIsError) AmberWarning else EmeraldVerified,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HashDeltaCustomAnalyzerCard(
    labelText: String,
    onLabelChange: (String) -> Unit,
    baselineText: String,
    onBaselineChange: (String) -> Unit,
    targetText: String,
    onTargetChange: (String) -> Unit,
    liveDelta: com.example.dlt.contracts.HashDeltaComputation,
    prevBlockRound: Long,
    prevBlockHash: String,
    tipBlockRound: Long,
    tipBlockHash: String,
    tipMerkleRoot: String,
    liveTokenBalancesSnapshot: String,
    isBusy: Boolean,
    onAnchorCustomProof: () -> Unit,
    onCopyXor: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hashdelta_analyzer_card")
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
                    text = "Custom State & Hash Delta",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    text = if (liveDelta.isExactMatch) "IDENTICAL (0/256)" else "${liveDelta.bitDifference}/256 BITS",
                    containerColor = if (liveDelta.isExactMatch) EmeraldContainer else LatticeCyanContainer,
                    contentColor = if (liveDelta.isExactMatch) EmeraldVerified else LatticeCyan
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = labelText == "Latest 2 DTRA Blocks",
                    onClick = {
                        onBaselineChange("DTRA_DAG|R#$prevBlockRound|HASH=$prevBlockHash")
                        onTargetChange("DTRA_DAG|R#$tipBlockRound|HASH=$tipBlockHash")
                        onLabelChange("Latest 2 DTRA Blocks")
                    },
                    label = { Text("Latest 2 Blocks") },
                    modifier = Modifier.testTag("hashdelta_preset_blocks")
                )
                FilterChip(
                    selected = labelText == "DTRA Tokens & Balances",
                    onClick = {
                        onBaselineChange(DtraHashDeltaContract.buildTokensGenesisBaselineSnapshot())
                        onTargetChange(liveTokenBalancesSnapshot)
                        onLabelChange("DTRA Tokens & Balances")
                    },
                    label = { Text("Tokens & Balances") },
                    modifier = Modifier.testTag("hashdelta_preset_tokens")
                )
                FilterChip(
                    selected = labelText == "Merkle vs Tip Hash",
                    onClick = {
                        onBaselineChange(tipMerkleRoot)
                        onTargetChange(tipBlockHash)
                        onLabelChange("Merkle vs Tip Hash")
                    },
                    label = { Text("Merkle vs Tip") },
                    modifier = Modifier.testTag("hashdelta_preset_merkle")
                )
            }

            OutlinedTextField(
                value = labelText,
                onValueChange = { onLabelChange(it.take(64)) },
                label = { Text("Proof Label") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hashdelta_label_input")
            )
            OutlinedTextField(
                value = baselineText,
                onValueChange = { onBaselineChange(it.take(512)) },
                label = { Text("Baseline Payload (A)") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hashdelta_input_a")
            )
            OutlinedTextField(
                value = targetText,
                onValueChange = { onTargetChange(it.take(512)) },
                label = { Text("Target Payload (B)") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hashdelta_input_b")
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Live SHA3-256 XOR Delta Preview (${String.format(Locale.US, "%.1f", liveDelta.avalanchePercent)}% avalanche)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = QuantumTeal
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "XOR: ${liveDelta.deltaXorHex.take(36)}…",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = EmeraldVerified,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onCopyXor,
                            modifier = Modifier.testTag("hashdelta_copy_xor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy XOR digest",
                                tint = LatticeCyan
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onAnchorCustomProof,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hashdelta_anchor_custom_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Anchor Custom HashDelta Proof on DTRA")
            }
        }
    }
}

@Composable
private fun HashDeltaProofCard(
    proof: HashDeltaProofSummary,
    onCopyXor: () -> Unit
) {
    val timeStr = remember(proof.timestampMillis) {
        SimpleDateFormat("MMM d • HH:mm:ss", Locale.US).format(Date(proof.timestampMillis))
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hashdelta_proof_card_${proof.recordId}")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Verified HashDelta proof",
                        tint = EmeraldVerified,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = proof.operationLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = "ROUND #${proof.roundNumber}",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "XOR: ${proof.deltaXorHex.take(36)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = QuantumTeal
                    )
                    Text(
                        text = "Signer: ${proof.signerNodeName} • $timeStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onCopyXor,
                    modifier = Modifier.testTag("hashdelta_copy_proof_${proof.recordId}_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy HashDelta XOR",
                        tint = LatticeCyan
                    )
                }
            }
        }
    }
}
