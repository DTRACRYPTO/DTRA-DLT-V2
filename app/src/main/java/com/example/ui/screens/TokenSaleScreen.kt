package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTokenSaleTiers
import com.example.dlt.PaymentRail
import com.example.dlt.PurchasableToken
import com.example.dlt.SaleInputMode
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TokenSaleExchangeCalculator
import com.example.p2p.TransportPrivacyPolicy
import com.example.ui.DltUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.TokenSalePaymentPanel
import com.example.ui.components.TokenSaleReceiptRow
import com.example.ui.components.TokenSaleTiersCard
import com.example.ui.components.openSaleHttpsUrl
import com.example.ui.components.saleRailAccent
import kotlinx.coroutines.delay
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantumTeal
import com.example.ui.theme.QuantumTealContainer
import com.example.ui.theme.QuantumTealDark
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TokenSaleScreen(
    uiState: DltUiState,
    onRefreshQuotes: (allowDirectClearnet: Boolean) -> Unit,
    onNewOrderId: () -> Unit,
    onVerifyOnChainPurchase: (order: TokenPurchaseOrder, txInput: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var selectedToken by remember { mutableStateOf(PurchasableToken.DTRA_TOKEN) }
    var selectedRail by remember { mutableStateOf(PaymentRail.BTC) }
    var inputMode by remember { mutableStateOf(SaleInputMode.USD) }
    var amountInput by remember { mutableStateOf("100") }
    var txHashInput by remember { mutableStateOf("") }

    val quotes = uiState.purchaseSpotQuotes
    val oracle = uiState.priceOracle
    val config = uiState.treasuryConfig
    val spotPriceUsd = quotes.priceFor(selectedRail)

    val saleStartMillis = remember(context) {
        DtraTokenSaleTiers.getOrInitSaleStartMillis(context)
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val verifiedDtraSold = remember(uiState.verifiedTokenPurchases) {
        DtraTokenSaleTiers.parseVerifiedDtraSoldTotal(uiState.verifiedTokenPurchases)
    }
    val tierSchedule = remember(saleStartMillis, nowMillis, oracle.dtraTreasuryRemaining, verifiedDtraSold) {
        DtraTokenSaleTiers.evaluate(
            saleStartMillis = saleStartMillis,
            nowMillis = nowMillis,
            dtraTreasuryRemaining = oracle.dtraTreasuryRemaining,
            totalVerifiedDtraSold = verifiedDtraSold
        )
    }
    val activeTier = tierSchedule.activeTier
    val dtraEffectivePriceUsd = tierSchedule.effectiveDtraPriceUsd(oracle.dtraTokenUsd)
    val targetUnitPriceUsd = if (selectedToken == PurchasableToken.DTRA_TOKEN) {
        dtraEffectivePriceUsd
    } else {
        oracle.usdPriceFor(selectedToken)
    }

    val torStrictOffline = uiState.transportPolicy == TransportPrivacyPolicy.STRICT_SOVEREIGN &&
        !uiState.p2pMeshStatus.isOnionProxyBound
    var publicFeedOptIn by remember { mutableStateOf(false) }

    LaunchedEffect(torStrictOffline, publicFeedOptIn) {
        if (!torStrictOffline || publicFeedOptIn) {
            onRefreshQuotes(publicFeedOptIn)
            while (true) {
                delay(60_000L)
                onRefreshQuotes(publicFeedOptIn)
            }
        }
    }

    val calc = remember(selectedRail, selectedToken, inputMode, amountInput, spotPriceUsd, targetUnitPriceUsd) {
        TokenSaleExchangeCalculator.calculate(
            rail = selectedRail,
            targetToken = selectedToken,
            inputMode = inputMode,
            rawInput = amountInput,
            spotPriceUsd = spotPriceUsd,
            tokenUnitPriceUsd = targetUnitPriceUsd
        )
    }

    val order = remember(
        selectedToken,
        selectedRail,
        calc.usdEquivalent,
        uiState.walletAddress,
        config,
        quotes,
        uiState.purchaseOrderId,
        targetUnitPriceUsd
    ) {
        TokenPurchaseManager.buildOrder(
            token = selectedToken,
            rail = selectedRail,
            usdAmount = calc.usdEquivalent,
            buyerWalletAddress = uiState.walletAddress,
            config = config,
            quotes = quotes,
            orderId = uiState.purchaseOrderId,
            unitPriceUsdOverride = targetUnitPriceUsd
        )
    }

    val directReceipts = remember(uiState.verifiedTokenPurchases) {
        uiState.verifiedTokenPurchases.filter {
            it.paymentRail in setOf("BTC", "ETH", "HBAR")
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("token_sale_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar with Back & Refresh Rates
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("token_sale_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.token_sale_back_cd)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.token_sale_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.token_sale_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (torStrictOffline) publicFeedOptIn = true
                            onRefreshQuotes(torStrictOffline || publicFeedOptIn)
                        },
                        enabled = !uiState.isRefreshingPurchaseQuotes,
                        modifier = Modifier.testTag("token_sale_refresh_rates_button")
                    ) {
                        if (uiState.isRefreshingPurchaseQuotes) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = QuantumTeal
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.buy_refresh_rates_cd),
                                tint = QuantumTeal
                            )
                        }
                    }
                }
            }

            // Atmospheric Hero Banner
            item {
                TokenSaleHeroBanner(
                    dtraPriceText = String.format(Locale.US, "\$%.2f", dtraEffectivePriceUsd),
                    dtraRemainingText = DtraTokenRegistry.formatWholeUnits(oracle.dtraTreasuryRemaining),
                    dtraDeltaPercent = oracle.dtraDeltaPercent,
                    activeTierLabel = activeTier?.spec?.label ?: "Sale Ended"
                )
            }

            // 4 Timed 2-Week Tiers (auto-switching)
            item {
                TokenSaleTiersCard(schedule = tierSchedule)
            }

            // Live Price Feed Consent / Status Strip
            if (torStrictOffline && !publicFeedOptIn) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberContainer,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_sale_tor_strict_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Orbot/Tor is offline under Strict Sovereign mode. Tap below to load live public BTC, ETH & HBAR spot prices (no wallet or key data is sent).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Button(
                                onClick = {
                                    publicFeedOptIn = true
                                    onRefreshQuotes(true)
                                },
                                enabled = !uiState.isRefreshingPurchaseQuotes,
                                colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("token_sale_fetch_live_rates_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (uiState.isRefreshingPurchaseQuotes) {
                                        "Loading Live BTC / ETH / HBAR Prices…"
                                    } else {
                                        "Fetch Live BTC / ETH / HBAR Prices"
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    val timeLabel = remember(quotes.updatedAtMillis) {
                        if (quotes.updatedAtMillis > 0L) {
                            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(quotes.updatedAtMillis))
                        } else {
                            "—"
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = when {
                                uiState.isRefreshingPurchaseQuotes -> "UPDATING LIVE RATES…"
                                quotes.hasAllCryptoQuotes && quotes.viaDirectClearnet -> "LIVE FEED (PUBLIC) • $timeLabel"
                                quotes.hasAllCryptoQuotes -> "LIVE FEED (TOR) • $timeLabel"
                                quotes.btcUsd != null || quotes.ethUsd != null || quotes.hbarUsd != null -> "PARTIAL FEED • $timeLabel"
                                else -> "RATES UNAVAILABLE"
                            },
                            containerColor = if (quotes.btcUsd != null || quotes.ethUsd != null || quotes.hbarUsd != null) {
                                EmeraldContainer
                            } else {
                                AmberContainer
                            },
                            contentColor = if (quotes.btcUsd != null || quotes.ethUsd != null || quotes.hbarUsd != null) {
                                EmeraldVerified
                            } else {
                                AmberWarning
                            }
                        )
                        Text(
                            text = "Auto-refresh 60s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!quotes.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = quotes.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                            modifier = Modifier.testTag("token_sale_quote_error_text")
                        )
                    }
                }
            }

            // Live Rates Strip for BTC / ETH / HBAR
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TokenSaleExchangeCalculator.DIRECT_EXCHANGE_RAILS.forEach { rail ->
                        val accent = saleRailAccent(rail)
                        val isSelected = selectedRail == rail
                        val configured = config.isRailConfigured(rail)
                        val rateText = TokenSaleExchangeCalculator.formatSpotPrice(rail, quotes.priceFor(rail))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    selectedRail = rail
                                    txHashInput = ""
                                }
                                .testTag("token_sale_rate_tile_${rail.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = when (rail) {
                                            PaymentRail.BTC -> Icons.Filled.CurrencyBitcoin
                                            PaymentRail.ETH -> Icons.Filled.Security
                                            PaymentRail.HBAR -> Icons.Filled.AccountBalance
                                            PaymentRail.CASH_APP, PaymentRail.CARD -> Icons.Filled.AccountBalance
                                        },
                                        contentDescription = rail.displayName,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (configured) "LIVE" else "SETUP",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (configured) EmeraldVerified else AmberWarning
                                    )
                                }
                                Text(
                                    text = rail.ticker,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = rateText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (rateText == "—") MaterialTheme.colorScheme.onSurfaceVariant else accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val src = quotes.sourceFor(rail)
                                if (src.isNotBlank()) {
                                    Text(
                                        text = src,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Direct Exchange Swap Calculator Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("token_sale_swap_card")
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
                            Text(
                                text = stringResource(R.string.token_sale_calculator_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                text = if (selectedToken == PurchasableToken.DTRA_TOKEN && activeTier != null) {
                                    "${activeTier.spec.label.uppercase(Locale.US)} ${String.format(Locale.US, "\$%.2f", targetUnitPriceUsd)}"
                                } else {
                                    "ORACLE ${DtraPriceOracle.formatTokenUsd(targetUnitPriceUsd)}"
                                },
                                containerColor = QuantumTealContainer,
                                contentColor = QuantumTeal
                            )
                        }

                        // Target token chips
                        Text(
                            text = "Receive Token",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PurchasableToken.entries.forEach { token ->
                                FilterChip(
                                    selected = selectedToken == token,
                                    onClick = { selectedToken = token },
                                    label = {
                                        val unitUsd = if (token == PurchasableToken.DTRA_TOKEN) {
                                            dtraEffectivePriceUsd
                                        } else {
                                            oracle.usdPriceFor(token)
                                        }
                                        Text("${token.symbol} (${DtraPriceOracle.formatTokenUsd(unitUsd)})")
                                    },
                                    modifier = Modifier.testTag("token_sale_target_${token.symbol.lowercase(Locale.US)}")
                                )
                            }
                        }

                        // Input mode switch (USD vs native crypto)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (inputMode == SaleInputMode.USD) {
                                    "Enter USD Equivalent"
                                } else {
                                    "Enter ${selectedRail.ticker} Amount"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    inputMode = if (inputMode == SaleInputMode.USD) SaleInputMode.CRYPTO else SaleInputMode.USD
                                    amountInput = if (inputMode == SaleInputMode.USD) {
                                        "100"
                                    } else {
                                        TokenSaleExchangeCalculator.cryptoPresetsFor(selectedRail).first()
                                    }
                                },
                                modifier = Modifier.testTag("token_sale_toggle_input_mode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SwapVert,
                                    contentDescription = "Switch between USD and ${selectedRail.ticker} input",
                                    tint = QuantumTeal
                                )
                            }
                        }

                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { next ->
                                amountInput = next.filter { ch -> ch.isDigit() || ch == '.' }.take(14)
                            },
                            label = {
                                Text(
                                    if (inputMode == SaleInputMode.USD) "Amount (USD)" else "Amount (${selectedRail.ticker})"
                                )
                            },
                            prefix = {
                                Text(
                                    if (inputMode == SaleInputMode.USD) "\$" else "${selectedRail.ticker} ",
                                    fontWeight = FontWeight.Bold,
                                    color = saleRailAccent(selectedRail)
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("token_sale_amount_input")
                        )

                        // Quick preset chips
                        val presets = if (inputMode == SaleInputMode.USD) {
                            listOf("25", "50", "100", "250", "500")
                        } else {
                            TokenSaleExchangeCalculator.cryptoPresetsFor(selectedRail)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = amountInput == preset,
                                    onClick = { amountInput = preset },
                                    label = {
                                        Text(
                                            if (inputMode == SaleInputMode.USD) "\$$preset" else "$preset ${selectedRail.ticker}"
                                        )
                                    },
                                    modifier = Modifier.testTag("token_sale_preset_${preset.replace(".", "_")}")
                                )
                            }
                        }

                        // Output Quote Box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("token_sale_quote_summary")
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
                                    Text(
                                        text = "You Receive (Est.)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${TokenSaleExchangeCalculator.formatTokenAmount(calc.estimatedTokens)} ${selectedToken.symbol}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = QuantumTeal
                                    )
                                }
                                if (spotPriceUsd != null && spotPriceUsd > 0.0 && targetUnitPriceUsd > 0.0) {
                                    val perTokenNative = BigDecimal.valueOf(targetUnitPriceUsd)
                                        .divide(
                                            BigDecimal.valueOf(spotPriceUsd),
                                            TokenSaleExchangeCalculator.railScale(selectedRail),
                                            RoundingMode.UP
                                        )
                                        .stripTrailingZeros()
                                        .toPlainString()
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Live Conversion",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "1 ${selectedToken.symbol} = $perTokenNative ${selectedRail.ticker}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "You Send",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (calc.nativePayFormatted != null) {
                                            "${calc.nativePayFormatted} ${selectedRail.ticker}"
                                        } else {
                                            "Rate unavailable"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (calc.nativePayFormatted != null) saleRailAccent(selectedRail) else AmberWarning,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Recipient DTRA Wallet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = uiState.walletAddress.take(14) + "…",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (selectedToken == PurchasableToken.DTRA_TOKEN && activeTier != null && calc.estimatedTokens > activeTier.remainingTokens) {
                                    Text(
                                        text = "Exceeds ${activeTier.spec.label} remaining allocation (${TokenSaleExchangeCalculator.formatTokenAmount(activeTier.remainingTokens)} DTRA left).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberWarning,
                                        modifier = Modifier.testTag("token_sale_tier_cap_warning")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Payment Execution, QR Code & On-Chain Verifier
            item {
                TokenSalePaymentPanel(
                    context = context,
                    order = order,
                    rail = selectedRail,
                    config = config,
                    isConfigured = config.isRailConfigured(selectedRail),
                    txHashInput = txHashInput,
                    onTxHashChange = { txHashInput = it },
                    isVerifying = uiState.isVerifyingPurchaseTx,
                    feedbackMessage = uiState.purchaseFeedbackMessage,
                    feedbackIsError = uiState.purchaseFeedbackIsError,
                    onNewOrderId = onNewOrderId,
                    onVerify = { onVerifyOnChainPurchase(order, txHashInput) }
                )
            }

            // Verified Direct Exchange Receipts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.token_sale_receipts_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(
                        text = "${directReceipts.size} VERIFIED",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                }
            }

            if (directReceipts.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("token_sale_empty_receipts_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "No verified BTC, ETH, or HBAR swaps yet. After sending funds, paste your transaction ID above to verify it directly on-chain.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(directReceipts, key = { it.id }) { receipt ->
                    TokenSaleReceiptRow(
                        receipt = receipt,
                        onOpenExplorer = { url -> openSaleHttpsUrl(context, url) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TokenSaleHeroBanner(
    dtraPriceText: String,
    dtraRemainingText: String,
    dtraDeltaPercent: Double,
    activeTierLabel: String
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.55f)),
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
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DTRA Direct Exchange",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Exchange Bitcoin (BTC), Ethereum (ETH), or Hedera (HBAR) directly for DTRA, SFT, or SAFETH Cash with on-chain TX verification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPill(
                        text = "$activeTierLabel • $dtraPriceText",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        text = "BTC • ETH • HBAR",
                        containerColor = QuantumTealContainer,
                        contentColor = QuantumTeal
                    )
                    StatusPill(
                        text = "Treasury: $dtraRemainingText DTRA",
                        containerColor = ObsidianSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                    val deltaSign = if (dtraDeltaPercent >= 0.0) "+" else ""
                    StatusPill(
                        text = "Oracle $deltaSign${String.format(Locale.US, "%.1f", dtraDeltaPercent)}%",
                        containerColor = if (dtraDeltaPercent >= 0.0) EmeraldContainer else AmberContainer,
                        contentColor = if (dtraDeltaPercent >= 0.0) EmeraldVerified else AmberWarning
                    )
                }
            }
        }
    }
}
