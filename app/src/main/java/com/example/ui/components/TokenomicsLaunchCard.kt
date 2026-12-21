package com.example.ui.components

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
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.LaunchedTokenState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.QuantumTeal
import java.util.Locale

@Composable
fun TokenomicsLaunchCard(
    tokenStates: List<LaunchedTokenState>,
    isTokenAdmin: Boolean,
    isAdminEmailConfigured: Boolean = false,
    isBusy: Boolean,
    onLaunchAllTokens: () -> Unit,
    onMintSafethCash: (amountText: String, memo: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val unlaunchedCount = tokenStates.count { !it.isLaunched }
    val safethCashState = tokenStates.find { it.spec.symbol == DtraTokenRegistry.SAFETH_CASH.symbol }
    var mintAmountText by remember { mutableStateOf("1000000") }
    var mintMemo by remember { mutableStateOf("Treasury liquidity expansion") }

    val mintPresets = listOf(
        "100000" to "100K",
        "1000000" to "1M",
        "100000000" to "100M",
        "1000000000" to "1B"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.55f))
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
                        imageVector = Icons.Filled.Token,
                        contentDescription = null,
                        tint = LatticeCyan
                    )
                    Column {
                        Text(
                            text = "Native DTRA Tokenomics",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "ML-DSA signed genesis & supply caps • $COPYRIGHT_SAFETH_MINISTRIES",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = if (unlaunchedCount == 0) "3/3 LIVE" else "${3 - unlaunchedCount}/3 LIVE",
                    containerColor = if (unlaunchedCount == 0) EmeraldContainer else AmberContainer,
                    contentColor = if (unlaunchedCount == 0) EmeraldVerified else AmberWarning
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tokenStates.forEach { tokenState ->
                    NativeTokenSupplyRow(tokenState = tokenState)
                }
            }

            if (isTokenAdmin) {
                if (unlaunchedCount > 0 && isAdminEmailConfigured) {
                    Button(
                        onClick = onLaunchAllTokens,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("launch_native_tokens_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RocketLaunch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (unlaunchedCount == tokenStates.size) {
                                "Deploy All ${tokenStates.size} Tokens (SFT, DTRA, SAFETH)"
                            } else {
                                "Deploy Remaining $unlaunchedCount Token(s) on DTRA"
                            }
                        )
                    }
                } else if (unlaunchedCount == 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer,
                        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("launch_native_tokens_done_indicator")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Genesis tokens deployed",
                                tint = EmeraldVerified,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "All ${tokenStates.size} Genesis Tokens Live (1x Completed)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldVerified
                            )
                        }
                    }
                }

                if (safethCashState?.isLaunched == true) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AllInclusive,
                                contentDescription = null,
                                tint = QuantumTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Mint More Safeth Cash (Admin Only)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        mintPresets.forEach { (raw, label) ->
                            FilterChip(
                                selected = mintAmountText == raw,
                                onClick = { mintAmountText = raw },
                                label = { Text("+$label") },
                                modifier = Modifier.testTag("mint_preset_${label.lowercase(Locale.US)}")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = mintAmountText,
                            onValueChange = { next ->
                                if (next.isEmpty() || next.all { it.isDigit() }) {
                                    mintAmountText = next.take(15)
                                }
                            },
                            label = { Text("Amount") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mint_safeth_amount_input")
                        )
                        OutlinedTextField(
                            value = mintMemo,
                            onValueChange = { mintMemo = it.take(120) },
                            label = { Text("Memo") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("mint_safeth_memo_input")
                        )
                    }
                    Button(
                        onClick = { onMintSafethCash(mintAmountText, mintMemo) },
                        enabled = !isBusy && mintAmountText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mint_safeth_cash_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mint Additional Safeth Cash")
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tokenomics_readonly_notice")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Admin-only minting",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Supply is read-only for P2P peers. Minting is restricted to the pinned genesis admin key.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeTokenSupplyRow(
    tokenState: LaunchedTokenState
) {
    val spec = tokenState.spec
    val isUnlimited = spec.isUnlimited
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            when {
                tokenState.isLaunched && isUnlimited -> QuantumTeal.copy(alpha = 0.55f)
                tokenState.isLaunched -> EmeraldVerified.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tokenomics_row_${spec.symbol.lowercase(Locale.US)}")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isUnlimited) Icons.Filled.AllInclusive else Icons.Filled.Lock,
                        contentDescription = if (isUnlimited) "Unlimited mintable supply" else "Fixed capped supply",
                        tint = if (isUnlimited) QuantumTeal else EmeraldVerified,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "${spec.displayName} (${spec.symbol})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = spec.contractAddress,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = if (tokenState.isLaunched) {
                        "LIVE • R#${tokenState.launchRound ?: 0}"
                    } else {
                        "READY"
                    },
                    containerColor = if (tokenState.isLaunched) EmeraldContainer else LatticeCyanContainer,
                    contentColor = if (tokenState.isLaunched) EmeraldVerified else LatticeCyan
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (tokenState.isLaunched) {
                        "Supply: ${tokenState.supplyFormatted}"
                    } else {
                        "Start: ${tokenState.genesisFormatted}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isUnlimited) "Cap: UNLIMITED" else "Cap: ${tokenState.maxSupplyLabel} FIXED",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUnlimited) QuantumTeal else AmberWarning,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = if (isUnlimited) {
                    val mintNote = if (tokenState.mintCount > 0) " • ${tokenState.mintCount} mint(s) recorded" else ""
                    "Mintable on DTRA via DtraWalletVaultV1$mintNote"
                } else {
                    "Hard-capped forever — minting disabled by DtraWalletVaultV1"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
