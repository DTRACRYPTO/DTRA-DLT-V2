package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.contracts.DtraHashDeltaContract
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HashDeltaScreen(
    uiState: DltUiState,
    onRunOneClickHashDelta: () -> Unit,
    onRunCustomHashDelta: (baseline: String, target: String, label: String) -> Unit,
    onOpenTokenLaunchpad: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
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
    val defaultTarget = remember(liveTokenBalancesSnapshot) {
        liveTokenBalancesSnapshot
    }

    var baselineText by remember { mutableStateOf(defaultBaseline) }
    var targetText by remember { mutableStateOf(defaultTarget) }
    var labelText by remember { mutableStateOf("DTRA Tokens & Balances") }

    val liveDelta = remember(baselineText, targetText) {
        DtraHashDeltaContract.computeHashDelta(baselineText, targetText)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("hashdelta_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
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
                            text = "HashDelta on DTRA",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${DtraHashDeltaContract.CONTRACT_NAME} • ${DtraHashDeltaContract.CONTRACT_ADDRESS}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = QuantumTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StatusPill(
                        text = if (uiState.isHashDeltaContractLive) {
                            "LIVE • R#${uiState.hashDeltaContractLaunchRound ?: 1L}"
                        } else {
                            "1-CLICK READY"
                        },
                        containerColor = if (uiState.isHashDeltaContractLive) EmeraldContainer else LatticeCyanContainer,
                        contentColor = if (uiState.isHashDeltaContractLive) EmeraldVerified else LatticeCyan
                    )
                }
            }

            item {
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
                                        text = "Open to every peer • Reads all ${uiState.allDtraTokenStates.size} DTRA Quantum tokens & live balances and commits a signed HASH_DELTA proof onto Round #${(tipBlock?.consensusRound ?: 0L) + 1L}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    text = "${uiState.hashDeltaProofs.size} Proofs On DTRA",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldVerified
                                )
                                StatusPill(
                                    text = "Tip Round #${tipBlock?.consensusRound ?: 0L}",
                                    containerColor = LatticeCyanContainer,
                                    contentColor = LatticeCyan
                                )
                                StatusPill(
                                    text = if (uiState.isPrivacyDefaultOn) "ML-LSAG PRIVATE" else "ML-DSA SIGNED",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldVerified
                                )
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
                                    text = if (uiState.isBusy) {
                                        "Anchoring HashDelta on DTRA…"
                                    } else {
                                        "1-Click Run HashDelta on DTRA"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (!uiState.hashDeltaFeedbackMessage.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (uiState.hashDeltaFeedbackIsError) {
                                        AmberContainer
                                    } else {
                                        EmeraldContainer
                                    },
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

            item {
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
                                        text = "Read directly from DTRA DAG • ${uiState.allDtraTokenStates.count { it.isLaunched }}/${uiState.allDtraTokenStates.size} live",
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
                                sym == DtraTokenRegistry.SAFETH_CASH.symbol && !uiState.isTokenAdmin && balWhole == java.math.BigInteger.ZERO ->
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

            item {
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
                                text = if (liveDelta.isExactMatch) {
                                    "IDENTICAL (0/256)"
                                } else {
                                    "${liveDelta.bitDifference}/256 BITS"
                                },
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
                                    val ref = prevBlock ?: tipBlock
                                    baselineText = "DTRA_DAG|R#${ref?.consensusRound ?: 0L}|HASH=${ref?.blockHash ?: "0"}"
                                    targetText = "DTRA_DAG|R#${tipBlock?.consensusRound ?: 1L}|HASH=${tipBlock?.blockHash ?: "0"}"
                                    labelText = "Latest 2 DTRA Blocks"
                                },
                                label = { Text("Latest 2 Blocks") },
                                modifier = Modifier.testTag("hashdelta_preset_blocks")
                            )
                            FilterChip(
                                selected = labelText == "DTRA Tokens & Balances",
                                onClick = {
                                    baselineText = DtraHashDeltaContract.buildTokensGenesisBaselineSnapshot()
                                    targetText = liveTokenBalancesSnapshot
                                    labelText = "DTRA Tokens & Balances"
                                },
                                label = { Text("Tokens & Balances") },
                                modifier = Modifier.testTag("hashdelta_preset_tokens")
                            )
                            FilterChip(
                                selected = labelText == "Merkle vs Tip Hash",
                                onClick = {
                                    baselineText = tipBlock?.merkleRoot ?: "0".repeat(64)
                                    targetText = tipBlock?.blockHash ?: "0".repeat(64)
                                    labelText = "Merkle vs Tip Hash"
                                },
                                label = { Text("Merkle vs Tip") },
                                modifier = Modifier.testTag("hashdelta_preset_merkle")
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    baselineText = ""
                                    targetText = ""
                                    labelText = "Custom HashDelta"
                                },
                                label = { Text("Clear") },
                                modifier = Modifier.testTag("hashdelta_preset_clear")
                            )
                        }

                        OutlinedTextField(
                            value = labelText,
                            onValueChange = { labelText = it.take(64) },
                            label = { Text("Proof Label") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hashdelta_label_input")
                        )

                        OutlinedTextField(
                            value = baselineText,
                            onValueChange = { baselineText = it.take(512) },
                            label = { Text("Baseline Payload (A)") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("hashdelta_input_a")
                        )

                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it.take(512) },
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
                                Text(
                                    text = "SHA3(A): ${liveDelta.inputASha3.take(28)}…",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "SHA3(B): ${liveDelta.inputBSha3.take(28)}…",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("HashDelta XOR", liveDelta.deltaXorHex))
                                            Toast.makeText(context, "Copied 256-bit HashDelta XOR digest!", Toast.LENGTH_SHORT).show()
                                        },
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
                            onClick = {
                                onRunCustomHashDelta(baselineText, targetText, labelText)
                            },
                            enabled = !uiState.isBusy,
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
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = if (proof.isExactMatch) "MATCH 0/256" else "${proof.bitDifference}/256 BITS (${proof.avalanchePercent}%)",
                    containerColor = LatticeCyanContainer,
                    contentColor = LatticeCyan
                )
                if (proof.isPrivateRingVerified) {
                    StatusPill(
                        text = "ML-LSAG RING",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                }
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
