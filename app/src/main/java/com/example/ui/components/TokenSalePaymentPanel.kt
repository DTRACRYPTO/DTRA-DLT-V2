package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TokenPurchaseEntity
import com.example.dlt.PaymentRail
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TokenSaleExchangeCalculator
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

fun saleRailAccent(rail: PaymentRail): Color = when (rail) {
    PaymentRail.BTC -> AmberWarning
    PaymentRail.ETH -> LatticeCyan
    PaymentRail.HBAR -> QuantumTeal
    PaymentRail.CASH_APP -> EmeraldVerified
    PaymentRail.CARD -> LatticeCyan
}

@Composable
fun TokenSalePaymentPanel(
    context: Context,
    order: TokenPurchaseOrder,
    rail: PaymentRail,
    config: TreasuryPurchaseConfig,
    isConfigured: Boolean,
    txHashInput: String,
    onTxHashChange: (String) -> Unit,
    isVerifying: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    onNewOrderId: () -> Unit,
    onVerify: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = saleRailAccent(rail)
    val qrPayload = TokenSaleExchangeCalculator.buildQrPayload(order)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("token_sale_payment_panel"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isConfigured) accent.copy(alpha = 0.6f) else AmberWarning.copy(alpha = 0.55f))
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isConfigured) Icons.Filled.QrCode2 else Icons.Filled.Info,
                        contentDescription = null,
                        tint = if (isConfigured) accent else AmberWarning,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.token_sale_send_heading, rail.displayName),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    text = if (isConfigured) "${rail.ticker} READY" else "SETUP NEEDED",
                    containerColor = if (isConfigured) EmeraldContainer else AmberContainer,
                    contentColor = if (isConfigured) EmeraldVerified else AmberWarning
                )
            }

            if (!isConfigured) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmberContainer,
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("token_sale_setup_required_${rail.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${rail.displayName} treasury address is not configured yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = AmberWarning
                        )
                        Text(
                            text = "Add ${rail.secretKeyName} (public receiving address only — never a private key) in the AI Studio Secrets panel and rebuild to enable live ${rail.ticker} QR checkout and automatic on-chain verification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                return@Column
            }

            // QR + Key Order Summary
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpandableTinyQrCode(
                        value = qrPayload,
                        dialogTitle = "Pay with ${rail.displayName}",
                        dialogSubtitle = "${order.nativeAmountText ?: "Enter amount"} ${rail.ticker} • Ref ${order.orderMemo}",
                        thumbnailSize = 84.dp,
                        accentColor = accent,
                        testTag = "token_sale_payment_qr",
                        expandDialogTestTag = "token_sale_qr_expanded_dialog"
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (order.nativeAmountText != null && order.usdAmount > 0.0) {
                                "${order.nativeAmountText} ${rail.ticker}"
                            } else {
                                "Enter amount above"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (order.usdAmount > 0.0) {
                                "≈ ${String.format(Locale.US, "\$%,.2f", order.usdAmount)} → ${String.format(Locale.US, "%,.2f", order.estimatedTokenAmount)} ${order.targetToken.symbol}"
                            } else {
                                "Tap QR to expand for mobile wallet scan"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = onNewOrderId,
                            modifier = Modifier.testTag("token_sale_new_ref_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = QuantumTeal
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rotate Order Ref", color = QuantumTeal)
                        }
                    }
                }
            }

            SaleCopyRow(
                label = "Safeth Ministries ${rail.displayName} Address",
                value = order.recipientAddress,
                accent = accent,
                buttonTag = "token_sale_copy_address_button",
                onCopy = {
                    copySaleValue(context, "${rail.displayName} Treasury Address", order.recipientAddress)
                }
            )

            SaleCopyRow(
                label = if (rail == PaymentRail.HBAR) "Required Hedera Memo (Do Not Omit)" else "Order Reference Memo",
                value = order.orderMemo,
                accent = if (rail == PaymentRail.HBAR) AmberWarning else accent,
                buttonTag = "token_sale_copy_memo_button",
                onCopy = {
                    copySaleValue(context, "DTRA Order Memo", order.orderMemo)
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (order.paymentUri != null) {
                    Button(
                        onClick = { openSaleWalletUri(context, order.paymentUri, order.recipientAddress) },
                        enabled = order.usdAmount > 0.0,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("token_sale_open_wallet_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open ${rail.ticker} Wallet", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = {
                            copySaleValue(
                                context,
                                "Hedera Payment Details",
                                "Account: ${order.recipientAddress}\nMemo: ${order.orderMemo}\nAmount: ${order.nativeAmountText ?: "see quote"} HBAR"
                            )
                        },
                        enabled = order.usdAmount > 0.0,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("token_sale_copy_hbar_bundle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy HBAR + Memo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Text(
                text = stringResource(R.string.token_sale_verify_heading),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (rail == PaymentRail.ETH && config.ethRpcUrl.isBlank()) {
                Text(
                    text = "Tip: Configure ETH_RPC_URL in AI Studio Secrets for dedicated Ethereum receipt checks.",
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
                            PaymentRail.ETH -> "Ethereum TX Hash (0x...)"
                            PaymentRail.HBAR -> "Hedera TX ID (0.0.x-secs-nanos)"
                            PaymentRail.CASH_APP, PaymentRail.CARD -> "Transaction ID"
                        }
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("token_sale_tx_hash_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onVerify,
                    enabled = !isVerifying && txHashInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("token_sale_verify_tx_button")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifying…")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify On-Chain")
                    }
                }
                val explorerPreview = TokenPurchaseManager.buildExplorerUrl(rail, txHashInput)
                if (explorerPreview != null) {
                    OutlinedButton(
                        onClick = { openSaleHttpsUrl(context, explorerPreview) },
                        modifier = Modifier.testTag("token_sale_explorer_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open block explorer",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (feedbackIsError) CrimsonContainer else EmeraldContainer,
                    border = BorderStroke(
                        1.dp,
                        (if (feedbackIsError) CrimsonTamper else EmeraldVerified).copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("token_sale_feedback_banner")
                ) {
                    Text(
                        text = feedbackMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (feedbackIsError) CrimsonTamper else EmeraldVerified,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SaleCopyRow(
    label: String,
    value: String,
    accent: Color,
    buttonTag: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(buttonTag)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun TokenSaleReceiptRow(
    receipt: TokenPurchaseEntity,
    onOpenExplorer: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("token_sale_receipt_${receipt.paymentRail.lowercase(Locale.US)}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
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
                    StatusPill(
                        text = receipt.paymentRail,
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                    Text(
                        text = "${receipt.nativeAmountPaid} → ${receipt.tokenAmountDisplay}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Ref: ${receipt.orderReference} • ${receipt.confirmations} conf • ${receipt.txHash.take(14)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (receipt.status == "VERIFIED_MEMO_REVIEW") {
                        "Verified on-chain • Memo review needed"
                    } else {
                        "Verified on-chain • Pending treasury DLT delivery"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (receipt.status == "VERIFIED_MEMO_REVIEW") AmberWarning else EmeraldVerified
                )
            }
            if (TokenPurchaseManager.isValidHttpsUrl(receipt.explorerUrl)) {
                IconButton(
                    onClick = { onOpenExplorer(receipt.explorerUrl) },
                    modifier = Modifier.testTag("token_sale_receipt_explorer_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open transaction on explorer",
                        tint = QuantumTeal
                    )
                }
            }
        }
    }
}

fun copySaleValue(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

fun openSaleWalletUri(context: Context, paymentUri: String, fallbackAddress: String) {
    val uri = Uri.parse(paymentUri)
    val scheme = uri.scheme?.lowercase(Locale.US)
    if (scheme != "bitcoin" && scheme != "ethereum") {
        Toast.makeText(context, "Unsupported wallet URI scheme.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    } catch (_: ActivityNotFoundException) {
        copySaleValue(context, "Payment Address", fallbackAddress)
        Toast.makeText(context, "No compatible wallet app found — address copied.", Toast.LENGTH_LONG).show()
    }
}

fun openSaleHttpsUrl(context: Context, url: String) {
    if (!TokenPurchaseManager.isValidHttpsUrl(url)) {
        Toast.makeText(context, "Blocked invalid non-HTTPS link.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    } catch (_: ActivityNotFoundException) {
        copySaleValue(context, "Explorer Link", url)
        Toast.makeText(context, "No browser found — link copied.", Toast.LENGTH_LONG).show()
    }
}
