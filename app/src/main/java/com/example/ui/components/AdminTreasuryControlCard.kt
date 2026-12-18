package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.LaunchedTokenState
import com.example.dlt.TreasuryDistributionItem
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.QuantumTeal
import java.util.Locale

@Composable
fun AdminTreasuryControlCard(
    adminEmail: String,
    tokenStates: List<LaunchedTokenState>,
    recentSends: List<TreasuryDistributionItem>,
    liveContractCount: Int,
    totalContractCount: Int,
    isBusy: Boolean,
    onDeployAllContracts: () -> Unit,
    onLaunchAllTokens: () -> Unit,
    onSendFromTreasury: (
        symbol: String,
        amountText: String,
        recipientAddress: String,
        paymentRef: String,
        memo: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val unlaunchedCount = tokenStates.count { !it.isLaunched }
    var selectedSymbol by remember { mutableStateOf(DtraTokenRegistry.SAFETH_TOKEN.symbol) }
    var recipientAddress by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("1000") }
    var paymentRef by remember { mutableStateOf("CashApp \$Safeth") }
    var memo by remember { mutableStateOf("Buyer token order fulfillment") }

    val selectedState = tokenStates.find { it.spec.symbol == selectedSymbol }
    val amountPresets = listOf("100", "1000", "10000", "100000")

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_treasury_control_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, EmeraldVerified.copy(alpha = 0.7f))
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
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = "Admin Treasury Control Wallet",
                        tint = EmeraldVerified
                    )
                    Column {
                        Text(
                            text = "Admin Control Wallet",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Locked to $adminEmail • Fulfill buyer orders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(
                    text = "ADMIN",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tokenStates.forEach { state ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (state.isLaunched) EmeraldVerified.copy(alpha = 0.45f)
                            else AmberWarning.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_treasury_balance_${state.spec.symbol.lowercase(Locale.US)}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${state.spec.displayName} (${state.spec.symbol})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill(
                                    text = if (state.isLaunched) "${state.treasuryBalanceFormatted} AVAIL" else "NOT LAUNCHED",
                                    containerColor = if (state.isLaunched) EmeraldContainer else AmberContainer,
                                    contentColor = if (state.isLaunched) EmeraldVerified else AmberWarning
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (state.isLaunched) "Sent: ${state.distributedFormatted} (${state.distributionCount})" else "Launch supply: ${state.genesisFormatted}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (state.isLaunched) "Total: ${state.supplyFormatted}" else "Cap: ${state.maxSupplyLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (liveContractCount >= totalContractCount) EmeraldVerified.copy(alpha = 0.45f)
                    else LatticeCyan.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Contract Endpoints",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Market • Escrow • CSV Swap • Wallet Vault • ZK Privacy",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "$liveContractCount/$totalContractCount LIVE",
                        containerColor = if (liveContractCount >= totalContractCount) EmeraldContainer else LatticeCyanContainer,
                        contentColor = if (liveContractCount >= totalContractCount) EmeraldVerified else LatticeCyan
                    )
                }
            }

            val allContractsLive = liveContractCount >= totalContractCount
            Button(
                onClick = onDeployAllContracts,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (allContractsLive) MaterialTheme.colorScheme.secondary else LatticeCyan
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_deploy_all_contracts_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (allContractsLive) {
                        "Re-Deploy All $totalContractCount Smart Contracts to DAG"
                    } else {
                        "Deploy All $totalContractCount Smart Contracts to DAG"
                    }
                )
            }

            if (unlaunchedCount > 0) {
                Button(
                    onClick = onLaunchAllTokens,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_control_launch_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RocketLaunch,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch All 3 Tokens to Fill Control Wallet")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

            Text(
                text = "Send Tokens to a Buyer",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tokenStates.forEach { state ->
                    FilterChip(
                        selected = selectedSymbol == state.spec.symbol,
                        onClick = { selectedSymbol = state.spec.symbol },
                        label = { Text("${state.spec.symbol} (${if (state.isLaunched) state.treasuryBalanceFormatted else "—"})") },
                        modifier = Modifier.testTag("admin_send_chip_${state.spec.symbol.lowercase(Locale.US)}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = recipientAddress,
                    onValueChange = { recipientAddress = it.trim() },
                    label = { Text("Buyer DTRA Address (dtra-pq1...)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_send_recipient_input")
                )
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        if (pasted.isNotEmpty()) {
                            val extracted = pasted.split(Regex("[\\s|,;]+"))
                                .firstOrNull { it.startsWith("dtra-pq1") } ?: pasted
                            recipientAddress = extracted
                            Toast.makeText(context, "Buyer address pasted!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("admin_send_paste_recipient_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentPaste,
                        contentDescription = "Paste Buyer DTRA Address",
                        tint = LatticeCyan
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                amountPresets.forEach { preset ->
                    FilterChip(
                        selected = amountText == preset,
                        onClick = { amountText = preset },
                        label = { Text("$preset $selectedSymbol") },
                        modifier = Modifier.testTag("admin_send_preset_$preset")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { next ->
                        if (next.isEmpty() || next.all { it.isDigit() }) {
                            amountText = next.take(15)
                        }
                    },
                    label = { Text("Whole Amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_send_amount_input")
                )
                OutlinedTextField(
                    value = paymentRef,
                    onValueChange = { paymentRef = it.take(80) },
                    label = { Text("Payment Ref") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("admin_send_payment_ref_input")
                )
            }

            OutlinedTextField(
                value = memo,
                onValueChange = { memo = it.take(120) },
                label = { Text("Fulfillment Memo") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_send_memo_input")
            )

            Text(
                text = "Deducts from ${selectedSymbol} control wallet • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve • Random TX address auto-rotates",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    onSendFromTreasury(selectedSymbol, amountText, recipientAddress, paymentRef, memo)
                },
                enabled = !isBusy && selectedState?.isLaunched == true && recipientAddress.isNotBlank() && amountText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_treasury_send_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (selectedState?.isLaunched == true) {
                        "Send $amountText $selectedSymbol From Control Wallet"
                    } else {
                        "Launch $selectedSymbol First to Send"
                    }
                )
            }

            if (recentSends.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Text(
                    text = "Recent Buyer Fulfillments (${recentSends.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                recentSends.take(5).forEach { send ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${send.amountFormatted} ${send.symbol} -> ${send.recipientAddress.take(18)}…",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${send.paymentRef} • Round #${send.roundNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                text = "SENT",
                                containerColor = LatticeCyanContainer,
                                contentColor = LatticeCyan
                            )
                        }
                    }
                }
            }
        }
    }
}
