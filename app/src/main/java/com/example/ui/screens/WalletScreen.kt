package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.formatSafeth
import com.example.ui.DltUiState
import com.example.ui.components.AdminTreasuryControlCard
import com.example.ui.components.BuyTokensCard
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TokenomicsLaunchCard
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.QuantumTeal

@Composable
fun WalletScreen(
    uiState: DltUiState,
    onTransferSafeth: (recipient: String, amountText: String, memo: String, isPrivate: Boolean) -> Unit,
    onRotateDtraAddress: () -> Unit,
    onRefreshPurchaseQuotes: () -> Unit,
    onNewPurchaseOrderId: () -> Unit,
    onVerifyOnChainPurchase: (order: TokenPurchaseOrder, txInput: String) -> Unit,
    onLaunchNativeTokens: () -> Unit,
    onDeployAllContracts: () -> Unit,
    onMintSafethCash: (amountText: String, memo: String) -> Unit,
    onSendFromTreasury: (symbol: String, amountText: String, recipientAddress: String, paymentRef: String, memo: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedToken by remember { mutableStateOf("SAFETH Cash") }
    var recipient by remember { mutableStateOf("dtra-pq1buyer7739a40c") }
    var amountText by remember { mutableStateOf("0.050") }
    var memo by remember { mutableStateOf("Instant DLT transfer") }
    var isZeroKnowledgePrivate by remember { mutableStateOf(false) }

    val tokens = listOf("SAFETH Cash", "SAFETH Token", "DTRA Token")
    val presets = listOf("0.005", "0.050", "0.250", "1.000")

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
                        text = "Multi-Token DLT Wallet",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Manage SAFETH Cash, SAFETH Token & DTRA Token with Zero-Knowledge Privacy • $COPYRIGHT_SAFETH_MINISTRIES",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.55f))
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Fresh Random DTRA TX Address",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = uiState.activeRandomDtraAddress,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = QuantumTeal,
                                    modifier = Modifier.testTag("active_random_dtra_address")
                                )
                                Text(
                                    text = "Auto-rotates after every transaction • Base: ${uiState.walletAddress}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onRotateDtraAddress,
                                    modifier = Modifier.testTag("rotate_random_dtra_address_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Autorenew,
                                        contentDescription = "Generate New Random DTRA Address",
                                        tint = LatticeCyan
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Address", uiState.activeRandomDtraAddress))
                                        Toast.makeText(context, "Fresh random DTRA address copied!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("copy_wallet_address_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy Random DTRA Address",
                                        tint = QuantumTeal
                                    )
                                }
                            }
                        }

                        val sftState = uiState.nativeTokenStates.find { it.spec.symbol == DtraTokenRegistry.SAFETH_TOKEN.symbol }
                        val dtraState = uiState.nativeTokenStates.find { it.spec.symbol == DtraTokenRegistry.DTRA_TOKEN.symbol }
                        val cashState = uiState.nativeTokenStates.find { it.spec.symbol == DtraTokenRegistry.SAFETH_CASH.symbol }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                text = "SAFETH Cash: ${uiState.availableSafethExactFormatted}",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                            StatusPill(
                                text = if (cashState?.isLaunched == true) "Supply: ${cashState.supplyFormatted} ∞" else "SAFETH Cash: 3.14B ∞",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                            StatusPill(
                                text = if (sftState?.isLaunched == true) "SFT: ${sftState.supplyFormatted} FIXED" else "SFT: 21M FIXED",
                                containerColor = LatticeCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                            StatusPill(
                                text = if (dtraState?.isLaunched == true) "DTRA: ${dtraState.supplyFormatted} FIXED" else "DTRA: 10M FIXED",
                                containerColor = QuantumTeal,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            if (uiState.isTokenAdmin) {
                item {
                    AdminTreasuryControlCard(
                        adminEmail = uiState.userEmail,
                        tokenStates = uiState.nativeTokenStates,
                        recentSends = uiState.recentTreasurySends,
                        liveContractCount = com.example.dlt.DtraContractModule.entries.count {
                            it.contractAddress in uiState.liveDeployedContractAddresses
                        },
                        totalContractCount = com.example.dlt.DtraContractModule.entries.size,
                        isBusy = uiState.isBusy,
                        onDeployAllContracts = onDeployAllContracts,
                        onLaunchAllTokens = onLaunchNativeTokens,
                        onSendFromTreasury = onSendFromTreasury
                    )
                }
            }

            item {
                val reserve = uiState.teamReserveSummary
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("team_reserve_card")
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Savings,
                                    contentDescription = "Team Reserve Vault",
                                    tint = AmberWarning
                                )
                                Column {
                                    Text(
                                        text = "Safeth Team Reserve",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${DtraTransactionPolicy.TEAM_FEE_LABEL} auto-set aside on every transaction",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusPill(
                                text = reserve.totalFeeFormatted,
                                containerColor = AmberContainer,
                                contentColor = AmberWarning
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reserve Address • ${reserve.transactionCount} TX recorded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = reserve.teamAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Team Reserve Address", reserve.teamAddress))
                                    Toast.makeText(context, "Team reserve address copied!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("copy_team_reserve_address_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy Team Reserve Address",
                                    tint = AmberWarning
                                )
                            }
                        }
                    }
                }
            }

            item {
                TokenomicsLaunchCard(
                    tokenStates = uiState.nativeTokenStates,
                    isTokenAdmin = uiState.isTokenAdmin,
                    isBusy = uiState.isBusy,
                    onLaunchAllTokens = onLaunchNativeTokens,
                    onMintSafethCash = onMintSafethCash
                )
            }

            item {
                BuyTokensCard(
                    walletAddress = uiState.activeRandomDtraAddress,
                    orderId = uiState.purchaseOrderId,
                    config = uiState.treasuryConfig,
                    spotQuotes = uiState.purchaseSpotQuotes,
                    isRefreshingQuotes = uiState.isRefreshingPurchaseQuotes,
                    isVerifyingTx = uiState.isVerifyingPurchaseTx,
                    feedbackMessage = uiState.purchaseFeedbackMessage,
                    feedbackIsError = uiState.purchaseFeedbackIsError,
                    verifiedPurchases = uiState.verifiedTokenPurchases,
                    onRefreshQuotes = onRefreshPurchaseQuotes,
                    onNewOrderId = onNewPurchaseOrderId,
                    onVerifyOnChainPurchase = onVerifyOnChainPurchase
                )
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
                                imageVector = Icons.Filled.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Send Token ($selectedToken)",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tokens.forEach { token ->
                                FilterChip(
                                    selected = selectedToken == token,
                                    onClick = { selectedToken = token },
                                    label = { Text(token) },
                                    modifier = Modifier.testTag("token_chip_${token.replace(" ", "_").lowercase()}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = recipient,
                            onValueChange = { recipient = it },
                            label = { Text("Recipient DTRA-PQ Address") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_recipient_input")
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
                                    label = { Text("$preset $selectedToken") }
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
                                label = { Text("Amount") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wallet_amount_input")
                            )
                            OutlinedTextField(
                                value = memo,
                                onValueChange = { memo = it },
                                label = { Text("Memo") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (isZeroKnowledgePrivate) QuantumTeal else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PrivacyTip,
                                        contentDescription = null,
                                        tint = if (isZeroKnowledgePrivate) QuantumTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column {
                                        Text(
                                            text = "Zero-Knowledge Private Transaction",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (isZeroKnowledgePrivate) "Hidden from public DAG ledger & observers (ML-KEM-768 encrypted locally)"
                                            else "Broadcast to shared public DLT network",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isZeroKnowledgePrivate,
                                    onCheckedChange = { isZeroKnowledgePrivate = it },
                                    modifier = Modifier.testTag("zk_private_transaction_switch")
                                )
                            }
                        }

                        Text(
                            text = "Team reserve: ${DtraTransactionPolicy.TEAM_FEE_LABEL} set aside automatically • Random TX address rotates after send",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                onTransferSafeth(recipient, amountText, "$selectedToken: $memo", isZeroKnowledgePrivate)
                            },
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_send_button")
                        ) {
                            Icon(
                                imageVector = if (isZeroKnowledgePrivate) Icons.Filled.VpnKey else Icons.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isZeroKnowledgePrivate) "Send ZK Private $selectedToken" else "Send Public $selectedToken")
                        }
                    }
                }
            }
        }
    }
}
