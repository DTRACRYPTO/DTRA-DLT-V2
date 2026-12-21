package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.LaunchedTokenState
import com.example.ui.DltUiState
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
import java.util.Locale

@Composable
fun TokenLaunchpadScreen(
    uiState: DltUiState,
    onLaunchToken: (
        tokenName: String,
        companyOrIssuerName: String,
        symbol: String,
        initialSupplyText: String,
        isMintable: Boolean,
        maxSupplyText: String,
        description: String
    ) -> Unit,
    onMintCustomToken: (symbol: String, amountText: String, memo: String) -> Unit,
    onOpenHashDelta: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tokenName by remember { mutableStateOf("") }
    var companyName by remember { mutableStateOf(uiState.userDisplayName) }
    var symbol by remember { mutableStateOf("") }
    var initialSupplyText by remember { mutableStateOf("1000000") }
    var isMintable by remember { mutableStateOf(true) }
    var maxSupplyText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    val cleanPreviewSym = symbol.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(10)
    val myKeySha3 = remember(uiState.adminPubKeyBase64) {
        DtraTokenRegistry.computePublicKeySha3(uiState.adminPubKeyBase64)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("token_launchpad_list"),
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
                        modifier = Modifier.testTag("launchpad_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DTRA Token Launchpad",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Self-serve User & Company token onboarding on DTRA Quantum",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "${uiState.customTokenStates.size} LIVE",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.2.dp, LatticeCyan.copy(alpha = 0.6f)),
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
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LatticeCyan.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.5f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Business,
                                        contentDescription = "Company and User Token Onboarding",
                                        tint = LatticeCyan,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Onboard Users & Companies onto DTRA",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Open to every peer & organization. Credits full genesis supply directly to your DTRA-PQ wallet, syncs over P2P, and is immediately readable by HashDelta.",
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
                                    text = "OPEN TO ALL USERS & COMPANIES",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldVerified
                                )
                                StatusPill(
                                    text = "ML-DSA-65 ISSUER SIGNED",
                                    containerColor = LatticeCyanContainer,
                                    contentColor = LatticeCyan
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("launchpad_form_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Launch New Token on DTRA Quantum",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = tokenName,
                            onValueChange = { tokenName = it.take(40) },
                            label = { Text("Token Name (e.g. Acme Loyalty Coin)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launchpad_name_input")
                        )

                        OutlinedTextField(
                            value = companyName,
                            onValueChange = { companyName = it.take(48) },
                            label = { Text("Company or Issuer Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launchpad_company_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = symbol,
                                onValueChange = {
                                    symbol = it.uppercase(Locale.US).filter { ch -> ch.isLetterOrDigit() }.take(10)
                                },
                                label = { Text("Symbol (e.g. ACME)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("launchpad_symbol_input")
                            )
                            OutlinedTextField(
                                value = initialSupplyText,
                                onValueChange = { initialSupplyText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '_' } },
                                label = { Text("Initial Supply") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("launchpad_supply_input")
                            )
                        }

                        if (cleanPreviewSym.isNotEmpty()) {
                            Text(
                                text = "DTRA Contract Preview: 0.0.1464649-TKN-$cleanPreviewSym • Recipient: ${uiState.walletAddress.ifBlank { "dtra-pq1..." }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = QuantumTeal
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isMintable) "Mintable Supply (Issuer Key Required)" else "Fixed Hard Cap Supply",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (isMintable) {
                                            "Your ML-DSA-65 identity key can mint additional tokens later."
                                        } else {
                                            "Supply is permanently locked at launch."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isMintable,
                                    onCheckedChange = { isMintable = it },
                                    modifier = Modifier.testTag("launchpad_mintable_switch")
                                )
                            }
                        }

                        if (isMintable) {
                            OutlinedTextField(
                                value = maxSupplyText,
                                onValueChange = { maxSupplyText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '_' } },
                                label = { Text("Optional Max Supply Cap (blank = unlimited)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("launchpad_max_supply_input")
                            )
                        }

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it.take(140) },
                            label = { Text("Token Utility / Purpose") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launchpad_desc_input")
                        )

                        Button(
                            onClick = {
                                onLaunchToken(
                                    tokenName,
                                    companyName,
                                    symbol,
                                    initialSupplyText,
                                    isMintable,
                                    maxSupplyText,
                                    description
                                )
                            },
                            enabled = !uiState.isBusy && tokenName.isNotBlank() && symbol.isNotBlank() && initialSupplyText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = QuantumTeal,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("launchpad_launch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RocketLaunch,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.isBusy) "Launching on DTRA…" else "Launch Token on DTRA Quantum",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (!uiState.customTokenLaunchMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (uiState.customTokenLaunchIsError) AmberContainer else EmeraldContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("launchpad_feedback_banner")
                            ) {
                                Text(
                                    text = uiState.customTokenLaunchMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.customTokenLaunchIsError) AmberWarning else EmeraldVerified,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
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
                            text = "Onboarded Tokens on DTRA Quantum",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "User & company tokens live on the DAG • $COPYRIGHT_SAFETH_MINISTRIES",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenHashDelta,
                        modifier = Modifier.testTag("launchpad_open_hashdelta_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = "Open HashDelta",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("HashDelta")
                    }
                }
            }

            if (uiState.customTokenStates.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("launchpad_empty_tokens_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Token,
                                contentDescription = null,
                                tint = LatticeCyan
                            )
                            Text(
                                text = "No user or company tokens onboarded yet. Fill out the form above to launch your token on DTRA Quantum in one tap.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(uiState.customTokenStates, key = { it.spec.symbol }) { tokenState ->
                    CustomOnboardedTokenCard(
                        tokenState = tokenState,
                        myBalanceFormatted = DtraTokenRegistry.formatWholeUnits(
                            uiState.displayWholeBalanceForSymbol(tokenState.spec.symbol)
                        ),
                        canMintAsCreator = tokenState.spec.isMintable &&
                            myKeySha3.isNotBlank() &&
                            tokenState.spec.issuerPubKeySha3.equals(myKeySha3, ignoreCase = true),
                        isBusy = uiState.isBusy,
                        onMint = { amt ->
                            onMintCustomToken(tokenState.spec.symbol, amt, "Issuer mint")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomOnboardedTokenCard(
    tokenState: LaunchedTokenState,
    myBalanceFormatted: String,
    canMintAsCreator: Boolean,
    isBusy: Boolean,
    onMint: (amountText: String) -> Unit
) {
    val sym = tokenState.spec.symbol
    var mintAmountText by remember(sym) { mutableStateOf("10000") }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("launchpad_token_card_$sym")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Live DTRA token",
                        tint = EmeraldVerified,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tokenState.spec.displayName} ($sym)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Issuer: ${tokenState.spec.issuerName} • ${tokenState.spec.contractAddress}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = QuantumTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(
                    text = "ROUND #${tokenState.launchRound ?: 0L}",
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
                    text = "MY BAL: $myBalanceFormatted $sym",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
                StatusPill(
                    text = "SUPPLY: ${tokenState.supplyFormatted} / ${tokenState.maxSupplyLabel}",
                    containerColor = LatticeCyanContainer,
                    contentColor = LatticeCyan
                )
                StatusPill(
                    text = if (tokenState.spec.isMintable) "MINTABLE" else "FIXED CAP",
                    containerColor = if (tokenState.spec.isMintable) AmberContainer else EmeraldContainer,
                    contentColor = if (tokenState.spec.isMintable) AmberWarning else EmeraldVerified
                )
            }

            Text(
                text = tokenState.spec.roleSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (canMintAsCreator) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = mintAmountText,
                        onValueChange = { mintAmountText = it.filter { ch -> ch.isDigit() || ch == ',' } },
                        label = { Text("Mint +$sym") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("launchpad_mint_amount_$sym")
                    )
                    Button(
                        onClick = { onMint(mintAmountText) },
                        enabled = !isBusy && mintAmountText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = LatticeCyan, contentColor = ObsidianBg),
                        modifier = Modifier.testTag("launchpad_mint_button_$sym")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddCircle,
                            contentDescription = "Mint $sym",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mint")
                    }
                }
            }
        }
    }
}
