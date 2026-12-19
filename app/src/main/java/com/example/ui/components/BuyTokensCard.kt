package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TokenPurchaseEntity
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraPriceOracleState
import com.example.dlt.LiveSpotQuotes
import com.example.dlt.PaymentRail
import com.example.dlt.PurchasableToken
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TreasuryPurchaseConfig
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonTamper
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.QuantumTeal
import java.util.Locale

@Composable
fun BuyTokensCard(
    walletAddress: String,
    orderId: String,
    config: TreasuryPurchaseConfig,
    spotQuotes: LiveSpotQuotes,
    priceOracle: DtraPriceOracleState = DtraPriceOracleState(),
    isRefreshingQuotes: Boolean,
    isVerifyingTx: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    verifiedPurchases: List<TokenPurchaseEntity>,
    onRefreshQuotes: () -> Unit,
    onNewOrderId: () -> Unit,
    onVerifyOnChainPurchase: (order: TokenPurchaseOrder, txInput: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedToken by remember { mutableStateOf(PurchasableToken.SAFETH_CASH) }
    var selectedRail by remember { mutableStateOf(PaymentRail.CASH_APP) }
    var usdAmountText by remember { mutableStateOf("25") }
    var txHashInput by remember { mutableStateOf("") }

    val usdPresets = listOf("10", "25", "50", "100")
    val parsedUsd = usdAmountText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val selectedOracleUnitUsd = priceOracle.usdPriceFor(selectedToken)

    val order = remember(selectedToken, selectedRail, parsedUsd, walletAddress, config, spotQuotes, orderId, selectedOracleUnitUsd) {
        TokenPurchaseManager.buildOrder(
            token = selectedToken,
            rail = selectedRail,
            usdAmount = parsedUsd,
            buyerWalletAddress = walletAddress,
            config = config,
            quotes = spotQuotes,
            orderId = orderId,
            unitPriceUsdOverride = selectedOracleUnitUsd
        )
    }

    LaunchedEffect(Unit) {
        if (spotQuotes.updatedAtMillis == 0L) {
            onRefreshQuotes()
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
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
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = QuantumTeal
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.buy_tokens_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.buy_tokens_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onRefreshQuotes,
                    enabled = !isRefreshingQuotes,
                    modifier = Modifier.testTag("buy_refresh_quotes_button")
                ) {
                    if (isRefreshingQuotes) {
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

            // Step 1: Select Token
            Text(
                text = stringResource(R.string.buy_step_select_token),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PurchasableToken.entries.forEach { token ->
                    val tokenOracleUsd = priceOracle.usdPriceFor(token)
                    FilterChip(
                        selected = selectedToken == token,
                        onClick = { selectedToken = token },
                        label = {
                            Text("${token.displayName} (${DtraPriceOracle.formatTokenUsd(tokenOracleUsd)})")
                        },
                        modifier = Modifier.testTag("buy_token_chip_${token.symbol.lowercase(Locale.US)}")
                    )
                }
            }

            // Step 2: Amount (USD)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                usdPresets.forEach { preset ->
                    FilterChip(
                        selected = usdAmountText == preset,
                        onClick = { usdAmountText = preset },
                        label = { Text("\$$preset") },
                        modifier = Modifier.testTag("buy_amount_preset_$preset")
                    )
                }
            }
            OutlinedTextField(
                value = usdAmountText,
                onValueChange = { next ->
                    if (next.isEmpty() || next.matches(Regex("^\\d{0,7}(\\.\\d{0,2})?$"))) {
                        usdAmountText = next
                    }
                },
                label = { Text("Purchase Amount (USD reference)") },
                supportingText = {
                    val unitLabel = DtraPriceOracle.formatTokenUsd(selectedOracleUnitUsd)
                    val modeTag = if (selectedToken == PurchasableToken.DTRA_TOKEN) {
                        "Live Supply/Demand Oracle"
                    } else {
                        selectedToken.rateNote
                    }
                    Text(
                        text = if (parsedUsd > 0.0) {
                            "Est. ${String.format(Locale.US, "%.2f", order.estimatedTokenAmount)} ${selectedToken.symbol} ($unitLabel ea • $modeTag)"
                        } else {
                            "Rate: $unitLabel / ${selectedToken.symbol} ($modeTag)"
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buy_usd_amount_input")
            )

            // Step 3: Payment Rail
            Text(
                text = stringResource(R.string.buy_step_select_rail),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentRail.entries.forEach { rail ->
                    val railIcon = when (rail) {
                        PaymentRail.CASH_APP -> Icons.Filled.AttachMoney
                        PaymentRail.BTC -> Icons.Filled.CurrencyBitcoin
                        PaymentRail.HBAR -> Icons.Filled.AccountBalance
                        PaymentRail.ETH -> Icons.Filled.Security
                        PaymentRail.CARD -> Icons.Filled.CreditCard
                    }
                    FilterChip(
                        selected = selectedRail == rail,
                        onClick = {
                            selectedRail = rail
                            txHashInput = ""
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = railIcon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = {
                            Text(
                                when (rail) {
                                    PaymentRail.CASH_APP -> "Cash App (${config.cashAppTag})"
                                    PaymentRail.CARD -> "MoonPay (Card)"
                                    else -> "${rail.displayName} (${rail.ticker})"
                                }
                            )
                        },
                        modifier = Modifier.testTag("buy_rail_chip_${rail.id}")
                    )
                }
            }

            // Rail-specific checkout panel
            val railConfigured = config.isRailConfigured(selectedRail)
            when (selectedRail) {
                PaymentRail.CASH_APP -> CashAppCheckoutSection(
                    context = context,
                    order = order,
                    cashTag = config.cashAppTag,
                    onNewOrderId = onNewOrderId,
                    onOpenCashApp = { url -> openSafeHttpsUrl(context, url) }
                )
                PaymentRail.CARD -> CardCheckoutSection(
                    order = order,
                    isConfigured = railConfigured,
                    onOpenCheckout = { url -> openSafeHttpsUrl(context, url) }
                )
                else -> DirectCryptoCheckoutSection(
                    context = context,
                    order = order,
                    rail = selectedRail,
                    config = config,
                    spotQuotes = spotQuotes,
                    isConfigured = railConfigured,
                    txHashInput = txHashInput,
                    onTxHashChange = { txHashInput = it },
                    isVerifying = isVerifyingTx,
                    onNewOrderId = onNewOrderId,
                    onVerify = { onVerifyOnChainPurchase(order, txHashInput) }
                )
            }

            // Live feedback banner
            AnimatedVisibility(visible = feedbackMessage != null) {
                if (feedbackMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (feedbackIsError) CrimsonContainer else EmeraldContainer,
                        border = BorderStroke(
                            1.dp,
                            (if (feedbackIsError) CrimsonTamper else EmeraldVerified).copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (feedbackIsError) Icons.Filled.Info else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (feedbackIsError) CrimsonTamper else EmeraldVerified,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = feedbackMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (feedbackIsError) CrimsonTamper else EmeraldVerified
                            )
                        }
                    }
                }
            }

            // Verified on-chain receipts
            if (verifiedPurchases.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text(
                    text = "Verified On-Chain Receipts (${verifiedPurchases.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Receipts are cryptographically verified read-only on public chains and queued for Safeth Ministries treasury minting on the shared DLT ledger.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    verifiedPurchases.take(5).forEach { receipt ->
                        ReceiptRow(
                            receipt = receipt,
                            onOpenExplorer = { url -> openSafeHttpsUrl(context, url) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectCryptoCheckoutSection(
    context: Context,
    order: TokenPurchaseOrder,
    rail: PaymentRail,
    config: TreasuryPurchaseConfig,
    spotQuotes: LiveSpotQuotes,
    isConfigured: Boolean,
    txHashInput: String,
    onTxHashChange: (String) -> Unit,
    isVerifying: Boolean,
    onNewOrderId: () -> Unit,
    onVerify: () -> Unit
) {
    val spotPrice = spotQuotes.priceFor(rail)

    if (!isConfigured) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AmberContainer,
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("buy_unconfigured_banner_${rail.id}")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = "Setup required",
                    tint = AmberWarning,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${rail.displayName} treasury address not configured",
                        style = MaterialTheme.typography.titleSmall,
                        color = AmberWarning
                    )
                    Text(
                        text = "No payment processor signup is required for direct wallet transfers. Add ${rail.secretKeyName} in the AI Studio Secrets panel (public receiving address only — never a private key) and rebuild.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = "DIRECT WALLET • NO SIGNUP",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
                if (spotPrice != null && spotPrice > 0.0) {
                    Text(
                        text = "1 ${rail.ticker} ≈ \$${String.format(Locale.US, if (rail == PaymentRail.HBAR) "%.4f" else "%,.2f", spotPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Live quote unavailable",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning
                    )
                }
            }

            if (order.nativeAmountText != null && order.usdAmount > 0.0) {
                Text(
                    text = "Send ≈ ${order.nativeAmountText} ${rail.ticker}",
                    style = MaterialTheme.typography.titleMedium,
                    color = QuantumTeal,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "Enter the ${rail.ticker} equivalent in your wallet app",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning
                )
            }

            // Receiving address row
            CopyableValueRow(
                label = "Safeth Ministries ${rail.displayName} Address",
                value = order.recipientAddress,
                copyTag = "buy_copy_treasury_address_button",
                copyLabel = "Copy ${rail.displayName} receiving address",
                onCopy = {
                    copyToClipboard(context, "${rail.displayName} Treasury", order.recipientAddress)
                }
            )

            // Order reference memo row
            CopyableValueRow(
                label = if (rail == PaymentRail.HBAR) "Required Hedera Memo" else "Order Reference Memo",
                value = order.orderMemo,
                copyTag = "buy_copy_order_memo_button",
                copyLabel = "Copy order reference memo",
                onCopy = {
                    copyToClipboard(context, "DTRA Order Memo", order.orderMemo)
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (order.paymentUri != null) {
                    Button(
                        onClick = {
                            openWalletPaymentUri(context, order.paymentUri, order.recipientAddress)
                        },
                        enabled = order.usdAmount > 0.0,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("buy_open_wallet_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open ${rail.ticker} Wallet")
                    }
                } else {
                    Button(
                        onClick = {
                            copyToClipboard(
                                context,
                                "Hedera Payment Details",
                                "Account: ${order.recipientAddress}\nMemo: ${order.orderMemo}\nAmount: ${order.nativeAmountText ?: "see quote"} HBAR"
                            )
                        },
                        enabled = order.usdAmount > 0.0,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("buy_copy_hedera_bundle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy HBAR + Memo")
                    }
                }
                TextButton(
                    onClick = onNewOrderId,
                    modifier = Modifier.testTag("buy_new_order_ref_button")
                ) {
                    Text("New Ref")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Text(
                text = "Already sent? Verify your ${rail.displayName} transaction on-chain",
                style = MaterialTheme.typography.titleSmall
            )
            if (rail == PaymentRail.ETH && !config.hasEthRpcConfigured()) {
                Text(
                    text = "Tip: Add ETH_RPC_URL (HTTPS JSON-RPC) in AI Studio Secrets to enable automatic in-app Ethereum receipt verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning
                )
            }
            OutlinedTextField(
                value = txHashInput,
                onValueChange = onTxHashChange,
                label = {
                    Text(
                        when (rail) {
                            PaymentRail.BTC -> "Bitcoin TXID (64 hex chars)"
                            PaymentRail.HBAR -> "Hedera TX ID (e.g. 0.0.123-1700000000-000000)"
                            PaymentRail.ETH -> "Ethereum TX Hash (0x...)"
                            PaymentRail.CASH_APP, PaymentRail.CARD -> "Transaction ID"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buy_tx_hash_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onVerify,
                    enabled = !isVerifying && txHashInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = LatticeCyan),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("buy_verify_tx_button")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifying...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verify On-Chain")
                    }
                }
                val explorerPreview = TokenPurchaseManager.buildExplorerUrl(rail, txHashInput)
                if (explorerPreview != null) {
                    OutlinedButton(
                        onClick = { openSafeHttpsUrl(context, explorerPreview) },
                        modifier = Modifier.testTag("buy_open_explorer_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open block explorer",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CashAppCheckoutSection(
    context: Context,
    order: TokenPurchaseOrder,
    cashTag: String,
    onNewOrderId: () -> Unit,
    onOpenCashApp: (String) -> Unit
) {
    val noteText = order.cashAppPaymentNote.orEmpty()
    val usdDisplay = if (order.usdAmount > 0.0) String.format(Locale.US, "\$%.2f", order.usdAmount) else "\$0.00"
    val estTokens = String.format(Locale.US, "%.2f %s", order.estimatedTokenAmount, order.targetToken.symbol)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("buy_cashapp_section")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = "DIRECT FIAT • MANUAL SEND",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
                Text(
                    text = "Send $usdDisplay USD",
                    style = MaterialTheme.typography.labelMedium,
                    color = QuantumTeal,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Send $usdDisplay via Cash App to $cashTag for est. $estTokens. You MUST paste the required payment note below containing your full DTRA token address so Safeth Ministries can send your tokens manually.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            CopyableValueRow(
                label = "Safeth Ministries Cash App Tag",
                value = cashTag,
                copyTag = "buy_copy_cashapp_tag_button",
                copyLabel = "Copy Cash App tag",
                onCopy = { copyToClipboard(context, "Cash App Tag", cashTag) }
            )

            CopyableValueRow(
                label = "REQUIRED Cash App Payment Note (includes your token address)",
                value = noteText,
                copyTag = "buy_copy_cashapp_note_button",
                copyLabel = "Copy required payment note with your token address",
                onCopy = { copyToClipboard(context, "Cash App Payment Note", noteText) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        copyToClipboard(context, "Cash App Note (paste in Cash App)", noteText)
                        order.cashAppPayUrl?.let(onOpenCashApp)
                    },
                    enabled = order.usdAmount > 0.0 && order.cashAppPayUrl != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("buy_open_cashapp_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Note & Open Cash App")
                }
                TextButton(
                    onClick = onNewOrderId,
                    modifier = Modifier.testTag("buy_cashapp_new_ref_button")
                ) {
                    Text("New Ref")
                }
            }

            OutlinedButton(
                onClick = {
                    val bundle = "Cash App: $cashTag\nAmount: $usdDisplay USD\nToken: ${order.targetToken.displayName} (est. $estTokens)\nREQUIRED Note: $noteText"
                    copyToClipboard(context, "Cash App Payment Instructions", bundle)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("buy_copy_cashapp_bundle_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Copy Full Cash App Instructions")
            }

            Text(
                text = "Manual fulfillment: tokens are sent directly to the DTRA address in your Cash App note after payment is received—never auto-credited inside the app.",
                style = MaterialTheme.typography.labelSmall,
                color = AmberWarning
            )
        }
    }
}

@Composable
private fun CardCheckoutSection(
    order: TokenPurchaseOrder,
    isConfigured: Boolean,
    onOpenCheckout: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isConfigured) MaterialTheme.colorScheme.surfaceVariant else AmberContainer,
        border = BorderStroke(
            1.dp,
            if (isConfigured) QuantumTeal.copy(alpha = 0.5f) else AmberWarning.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("buy_card_checkout_section")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CreditCard,
                    contentDescription = null,
                    tint = if (isConfigured) QuantumTeal else AmberWarning
                )
                Text(
                    text = if (isConfigured) "MoonPay Hosted Guest Checkout" else "MoonPay card checkout not configured yet",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isConfigured) QuantumTeal else AmberWarning
                )
            }
            Text(
                text = "For your security and payment compliance, this app never asks for or stores raw debit/credit card numbers directly. Once Safeth Ministries connects a MoonPay hosted checkout link (or another licensed PCI-compliant processor), users can pay by debit/credit card in their browser without creating an extra app account.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (isConfigured && order.hostedCheckoutUrl != null) {
                Button(
                    onClick = { onOpenCheckout(order.hostedCheckoutUrl) },
                    enabled = order.usdAmount > 0.0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("buy_open_card_checkout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open MoonPay Checkout")
                }
            } else {
                Text(
                    text = "Operator setup: Add your MoonPay checkout URL to FIAT_ONRAMP_CHECKOUT_URL (HTTPS only) in the AI Studio Secrets panel. You can accept Cash App (\$Safeth) right now.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CopyableValueRow(
    label: String,
    value: String,
    copyTag: String,
    copyLabel: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(copyTag)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = copyLabel,
                    tint = QuantumTeal
                )
            }
        }
    }
}

@Composable
private fun ReceiptRow(
    receipt: TokenPurchaseEntity,
    onOpenExplorer: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("buy_receipt_row_${receipt.paymentRail.lowercase(Locale.US)}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = receipt.paymentRail,
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                    Text(
                        text = "${receipt.nativeAmountPaid} → est. ${receipt.tokenAmountDisplay}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Ref: ${receipt.orderReference} • ${receipt.confirmations} conf • ${receipt.txHash.take(14)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (receipt.status == "VERIFIED_MEMO_REVIEW") {
                        "Verified on-chain (memo review needed)"
                    } else {
                        "Verified on-chain • Pending treasury DLT mint"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (receipt.status == "VERIFIED_MEMO_REVIEW") AmberWarning else EmeraldVerified
                )
            }
            if (TokenPurchaseManager.isValidHttpsUrl(receipt.explorerUrl)) {
                IconButton(
                    onClick = { onOpenExplorer(receipt.explorerUrl) },
                    modifier = Modifier.testTag("buy_receipt_explorer_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "View transaction on explorer",
                        tint = QuantumTeal
                    )
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

private fun openWalletPaymentUri(context: Context, paymentUri: String, fallbackAddress: String) {
    val uri = Uri.parse(paymentUri)
    val scheme = uri.scheme?.lowercase(Locale.US)
    if (scheme != "bitcoin" && scheme != "ethereum") {
        Toast.makeText(context, "Unsupported wallet payment URI.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        copyToClipboard(context, "Payment Address", fallbackAddress)
        Toast.makeText(
            context,
            "No compatible wallet app installed — address copied to clipboard.",
            Toast.LENGTH_LONG
        ).show()
    }
}

private fun openSafeHttpsUrl(context: Context, url: String) {
    if (!TokenPurchaseManager.isValidHttpsUrl(url)) {
        Toast.makeText(context, "Blocked invalid non-HTTPS link.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        copyToClipboard(context, "Checkout / Explorer Link", url)
        Toast.makeText(context, "No browser found — link copied to clipboard.", Toast.LENGTH_LONG).show()
    }
}
