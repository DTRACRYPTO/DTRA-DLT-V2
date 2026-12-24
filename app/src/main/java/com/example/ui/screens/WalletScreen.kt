package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.WalletDagActivityItem
import com.example.dlt.formatSafeth
import com.example.ui.DltUiState
import com.example.ui.components.AdminTreasuryControlCard
import com.example.ui.components.BuyTokensCard
import com.example.ui.components.ExpandableTinyQrCode
import com.example.ui.components.MonospaceFieldRow
import com.example.ui.components.QrScanMode
import com.example.ui.components.QrScannerDialog
import com.example.p2p.TransportPrivacyPolicy
import com.example.ui.components.StatusPill
import com.example.ui.components.TokenomicsLaunchCard
import com.example.ui.components.TransportPrivacyGateBanner
import com.example.ui.components.WalletRecoveryCard
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.QuantumTeal

@Composable
fun WalletScreen(
    uiState: DltUiState,
    onTransferSafeth: (recipient: String, amountText: String, memo: String, isPrivate: Boolean, selectedTokenName: String) -> Unit,
    onRotateDtraAddress: () -> Unit,
    onSetPrivacyDefaultOn: (Boolean) -> Unit = {},
    onRefreshPurchaseQuotes: () -> Unit,
    onNewPurchaseOrderId: () -> Unit,
    onVerifyOnChainPurchase: (order: TokenPurchaseOrder, txInput: String) -> Unit,
    onLaunchTokensAndContracts: () -> Unit,
    onLaunchNativeTokens: () -> Unit,
    onDeployAllContracts: () -> Unit,
    onResetAndRedeployContracts: () -> Unit = {},
    onMintSafethCash: (amountText: String, memo: String) -> Unit,
    onSendFromTreasury: (symbol: String, amountText: String, recipientAddress: String, paymentRef: String, memo: String) -> Unit,
    onOpenIdentityVault: () -> Unit = {},
    onOpenTokenLaunchpad: () -> Unit = {},
    onOpenHashDelta: () -> Unit = {},
    onOpenTokenSale: () -> Unit = {},
    onListOnDex: (selectedTokenName: String, quantityText: String, requestedPriceText: String, quoteCurrency: String, memo: String) -> Unit = { _, _, _, _, _ -> },
    onBuildRecoveryKey: suspend (passphrase: String) -> Result<String> = { Result.failure(UnsupportedOperationException()) },
    onExportRecoveryFile: (Context, Uri, passphrase: String) -> Unit = { _, _, _ -> },
    onRestoreFromKey: (rawKey: String, passphrase: String) -> Unit = { _, _ -> },
    onRestoreFromFile: (Context, Uri, passphrase: String) -> Unit = { _, _, _ -> },
    onClearRecoveryFeedback: () -> Unit = {},
    onConnectOrbot: (Boolean) -> Unit = {},
    onSetTransportPolicy: (TransportPrivacyPolicy) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedToken by remember { mutableStateOf("SAFETH Cash") }
    var recipient by remember { mutableStateOf("") }
    var showRecipientQrScanner by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf(if (uiState.isTokenAdmin) "1000" else "0.050") }
    var memo by remember { mutableStateOf("Instant DLT transfer") }
    val isZeroKnowledgePrivate = uiState.isPrivacyDefaultOn

    val customSpecs = remember(uiState.customTokenStates) { uiState.customTokenStates.map { it.spec } }
    val tokens = remember(uiState.customTokenStates) {
        listOf("SAFETH Cash", "SAFETH Token", "DTRA Token") + uiState.customTokenStates.map { it.spec.symbol }
    }
    val selectedSymbol = DtraTokenRegistry.symbolForWalletLabel(selectedToken, customSpecs)
    val selectedLaunchedState = uiState.launchedTokenState(selectedSymbol)
    val isCustomSelected = selectedLaunchedState?.spec?.isCustomOnboarded == true
    val peerWholeBal = uiState.receivedTokenBalances[selectedSymbol] ?: java.math.BigInteger.ZERO
    val usingAdminTreasury = uiState.isTokenAdmin && !isCustomSelected && selectedLaunchedState?.isLaunched == true
    val usingPeerTokenBalance = isCustomSelected ||
        (!uiState.isTokenAdmin &&
            (selectedSymbol != DtraTokenRegistry.SAFETH_CASH.symbol || peerWholeBal > java.math.BigInteger.ZERO))
    val presets = when {
        usingAdminTreasury -> listOf("100", "1000", "10000", "100000", "1000000")
        usingPeerTokenBalance -> listOf("10", "100", "1000", "10000")
        else -> listOf("0.005", "0.050", "0.250", "1.000")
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
                TransportPrivacyGateBanner(
                    uiState = uiState,
                    onConnectOrbot = onConnectOrbot,
                    onSetTransportPolicy = onSetTransportPolicy,
                    compact = true
                )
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Main Receiving Address (Permanent)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(
                                    text = if (uiState.isTokenAdmin) {
                                        "NODE #${uiState.myNodeNumber} • ADMIN"
                                    } else {
                                        "NODE #${uiState.myNodeNumber} • PEER"
                                    },
                                    containerColor = if (uiState.isTokenAdmin) EmeraldContainer else AmberContainer,
                                    contentColor = if (uiState.isTokenAdmin) EmeraldVerified else AmberWarning
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (uiState.walletAddress.isNotBlank()) {
                                    ExpandableTinyQrCode(
                                        value = uiState.walletAddress,
                                        dialogTitle = "Main Receiving Address",
                                        dialogSubtitle = "Permanent DTRA-PQ address • Tap outside to close",
                                        thumbnailSize = 54.dp,
                                        accentColor = EmeraldVerified,
                                        testTag = "receiving_wallet_tiny_qr",
                                        expandDialogTestTag = "receiving_wallet_expanded_qr_dialog"
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = uiState.walletAddress.ifBlank { "Syncing permanent address..." },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EmeraldVerified,
                                        maxLines = 2,
                                        modifier = Modifier.testTag("receiving_wallet_address")
                                    )
                                    Text(
                                        text = "Tap QR to expand • Always stays the same to receive tokens",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val permanentAddr = uiState.walletAddress
                                        if (permanentAddr.isNotBlank()) {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("DTRA Main Receiving Address", permanentAddr))
                                            Toast.makeText(context, "Main receiving address copied!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("copy_receiving_wallet_address_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy Main Receiving Address",
                                        tint = EmeraldVerified
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "One-Time TX Privacy Tag (Auto-Rotates)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = uiState.activeRandomDtraAddress,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = QuantumTeal,
                                    modifier = Modifier.testTag("active_random_dtra_address")
                                )
                                Text(
                                    text = "Used on outgoing TX • Main & all past addresses still receive",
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

                        val cashState = uiState.nativeTokenStates.find { it.spec.symbol == DtraTokenRegistry.SAFETH_CASH.symbol }
                        val sftUserBal = uiState.displayWholeBalanceForSymbol(DtraTokenRegistry.SAFETH_TOKEN.symbol)
                        val dtraUserBal = uiState.displayWholeBalanceForSymbol(DtraTokenRegistry.DTRA_TOKEN.symbol)
                        val cashUserBal = uiState.displayWholeBalanceForSymbol(DtraTokenRegistry.SAFETH_CASH.symbol)
                        val oracle = uiState.priceOracle
                        val peerSafethText = "SAFETH: ${uiState.availableSafethCompactFormatted} BAL"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                text = when {
                                    uiState.isTokenAdmin && cashState?.isLaunched == true ->
                                        "SAFETH: ${uiState.availableSafethCompactFormatted} AVAIL (${DtraPriceOracle.formatTokenUsd(oracle.safethCashUsd)})"
                                    else -> "$peerSafethText (${DtraPriceOracle.formatTokenUsd(oracle.safethCashUsd)})"
                                },
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                            StatusPill(
                                text = if (uiState.isTokenAdmin) {
                                    "SFT: ${DtraTokenRegistry.formatWholeUnits(sftUserBal)} AVAIL (${DtraPriceOracle.formatTokenUsd(oracle.safethTokenUsd)})"
                                } else {
                                    "SFT: ${DtraTokenRegistry.formatWholeUnits(sftUserBal)} BAL (${DtraPriceOracle.formatTokenUsd(oracle.safethTokenUsd)})"
                                },
                                containerColor = LatticeCyan,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                            StatusPill(
                                text = if (uiState.isTokenAdmin) {
                                    "DTRA: ${DtraTokenRegistry.formatWholeUnits(dtraUserBal)} AVAIL (${DtraPriceOracle.formatTokenUsd(oracle.dtraTokenUsd)})"
                                } else {
                                    "DTRA: ${DtraTokenRegistry.formatWholeUnits(dtraUserBal)} BAL (${DtraPriceOracle.formatTokenUsd(oracle.dtraTokenUsd)})"
                                },
                                containerColor = QuantumTeal,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                            uiState.customTokenStates.forEach { custom ->
                                val customBal = uiState.displayWholeBalanceForSymbol(custom.spec.symbol)
                                StatusPill(
                                    text = "${custom.spec.symbol}: ${DtraTokenRegistry.formatWholeUnits(customBal)} (${custom.spec.issuerName.take(12)})",
                                    containerColor = LatticeCyanContainer,
                                    contentColor = LatticeCyan
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenTokenLaunchpad,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_open_launchpad_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RocketLaunch,
                                contentDescription = "Onboard User or Company Token",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Onboard User / Company Token on DTRA (${uiState.customTokenStates.size} Live)")
                        }
                    }
                }
            }

            item {
                WalletRecoveryCard(
                    uiState = uiState,
                    onBuildRecoveryKey = onBuildRecoveryKey,
                    onExportRecoveryFile = onExportRecoveryFile,
                    onRestoreFromKey = onRestoreFromKey,
                    onRestoreFromFile = onRestoreFromFile,
                    onClearFeedback = onClearRecoveryFeedback
                )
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
                        isAdminEmailConfigured = uiState.isAdminEmailConfigured,
                        contractDeployMessage = uiState.contractDeployMessage,
                        contractDeployIsError = uiState.contractDeployIsError,
                        walletSendMessage = uiState.walletSendMessage,
                        walletSendIsError = uiState.walletSendIsError,
                        peerWallets = uiState.otherPeerWallets,
                        nodeNumberProvider = { uid -> uiState.nodeNumberFor(uid) },
                        safethAvailableFormatted = uiState.availableSafethCompactFormatted,
                        onLaunchAllTokensAndContracts = onLaunchTokensAndContracts,
                        onLaunchAllTokens = onLaunchNativeTokens,
                        onDeployAllContracts = onDeployAllContracts,
                        onResetAndRedeployContracts = onResetAndRedeployContracts,
                        onSendFromTreasury = onSendFromTreasury
                    )
                }
            } else if (uiState.canLaunchMainnetGenesis) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.5.dp, QuantumTeal.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("one_time_genesis_launch_card")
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
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = "Pure P2P genesis launch",
                                        tint = EmeraldVerified
                                    )
                                    Text(
                                        text = "Mainnet Genesis Launch (P2P)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                StatusPill(
                                    text = "1x USE READY",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldVerified
                                )
                            }
                            Text(
                                text = "100% pure P2P — zero Google login, zero Firebase. One tap pins this device's ML-DSA-65 genesis admin key, launches SFT 21M / DTRA 10M / SAFETH 3.14B, and deploys all 5 PQC smart contracts in one atomic round, then locks permanently.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onLaunchTokensAndContracts,
                                enabled = !uiState.isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("one_time_genesis_launch_button")
                            ) {
                                Text(
                                    text = if (uiState.isBusy) {
                                        "Launching Mainnet Genesis…"
                                    } else {
                                        "Launch Mainnet (1x Only • Pin P2P Key)"
                                    }
                                )
                            }
                            if (!uiState.contractDeployMessage.isNullOrBlank()) {
                                Text(
                                    text = uiState.contractDeployMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.contractDeployIsError) AmberWarning else EmeraldVerified
                                )
                            }
                        }
                    }
                }
            }

            item {
                val otherPeers = uiState.otherPeerWallets
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("peer_wallets_card")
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
                                    imageVector = Icons.Filled.Devices,
                                    contentDescription = "Connected Peer Nodes",
                                    tint = LatticeCyan
                                )
                                Column {
                                    Text(
                                        text = "Connected Peer Nodes & Wallets",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Multi-phone network • ${uiState.sharedPeerCount} wallet(s) • You are Node #${uiState.myNodeNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            StatusPill(
                                text = "${uiState.sharedPeerCount} NODES",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldVerified
                            )
                        }
                        if (otherPeers.isEmpty()) {
                            Text(
                                text = "Peer-to-Peer TCP / LAN NSD + dtra-peer:// invite link (Zero Central Server). Discover nearby devices or connect peers in Audit -> Validators to exchange blocks, tokens, and PGP messages.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            otherPeers.forEach { peer ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("peer_wallet_row_${peer.userId.take(8)}")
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
                                                    text = "Node #${uiState.nodeNumberFor(peer.userId)} • ${peer.displayName}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                StatusPill(
                                                    text = when {
                                                        peer.isDirectTcpConnected -> "ONLINE (TCP)"
                                                        peer.isOnline -> "ONLINE"
                                                        else -> "OFFLINE"
                                                    },
                                                    containerColor = if (peer.isOnline) EmeraldContainer else AmberContainer,
                                                    contentColor = if (peer.isOnline) EmeraldVerified else AmberWarning
                                                )
                                            }
                                            Text(
                                                text = peer.walletAddress,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = QuantumTeal,
                                                maxLines = 2
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (peer.walletAddress.isNotBlank()) {
                                                ExpandableTinyQrCode(
                                                    value = peer.walletAddress,
                                                    dialogTitle = "Node #${uiState.nodeNumberFor(peer.userId)} • ${peer.displayName}",
                                                    dialogSubtitle = "Peer permanent DTRA-PQ address",
                                                    thumbnailSize = 48.dp,
                                                    accentColor = QuantumTeal,
                                                    testTag = "peer_tiny_qr_${peer.userId.take(8)}",
                                                    expandDialogTestTag = "peer_expanded_qr_${peer.userId.take(8)}"
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("Peer DTRA Address", peer.walletAddress))
                                                    Toast.makeText(context, "Copied Node #${uiState.nodeNumberFor(peer.userId)} address!", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.testTag("copy_peer_address_${peer.userId.take(8)}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ContentCopy,
                                                    contentDescription = "Copy Peer Wallet Address",
                                                    tint = QuantumTeal
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    recipient = peer.walletAddress
                                                    Toast.makeText(context, "Selected Node #${uiState.nodeNumberFor(peer.userId)} as recipient", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.testTag("use_peer_address_${peer.userId.take(8)}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Send,
                                                    contentDescription = "Send to Peer Wallet",
                                                    tint = LatticeCyan
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                WalletDagActivityCard(
                    items = uiState.walletDagActivity
                )
            }

            if (uiState.isTokenAdmin) {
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
                                    text = reserve.totalSafethReserveFormatted,
                                    containerColor = AmberContainer,
                                    contentColor = AmberWarning
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    text = "Auto-Fees: ${reserve.totalFeeFormatted}",
                                    containerColor = AmberContainer,
                                    contentColor = AmberWarning
                                )
                                if (reserve.directSafethTenThousandths > 0L) {
                                    StatusPill(
                                        text = "Direct Micro: ${reserve.directSafethFormatted}",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldVerified
                                    )
                                }
                                if (reserve.directSafethWholeUnits > java.math.BigInteger.ZERO) {
                                    StatusPill(
                                        text = "SAFETH Sent: ${DtraTokenRegistry.formatWholeUnits(reserve.directSafethWholeUnits)}",
                                        containerColor = EmeraldContainer,
                                        contentColor = EmeraldVerified
                                    )
                                }
                                if (reserve.directSftWholeUnits > java.math.BigInteger.ZERO) {
                                    StatusPill(
                                        text = "SFT Sent: ${DtraTokenRegistry.formatWholeUnits(reserve.directSftWholeUnits)}",
                                        containerColor = LatticeCyan,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                if (reserve.directDtraWholeUnits > java.math.BigInteger.ZERO) {
                                    StatusPill(
                                        text = "DTRA Sent: ${DtraTokenRegistry.formatWholeUnits(reserve.directDtraWholeUnits)}",
                                        containerColor = QuantumTeal,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Reserve Address • ${reserve.transactionCount} auto-fee TX • ${reserve.directDepositCount} direct deposit(s)",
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
            }

            item {
                TokenomicsLaunchCard(
                    tokenStates = uiState.nativeTokenStates,
                    isTokenAdmin = uiState.isTokenAdmin,
                    isAdminEmailConfigured = uiState.isAdminEmailConfigured,
                    isBusy = uiState.isBusy,
                    onLaunchAllTokens = onLaunchNativeTokens,
                    onMintSafethCash = onMintSafethCash
                )
            }

            item {
                Button(
                    onClick = onOpenTokenSale,
                    colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallet_open_token_sale_button")
                ) {
                    Text("Open DTRA Token Sale (BTC • ETH • HBAR)")
                }
            }

            item {
                BuyTokensCard(
                    walletAddress = uiState.walletAddress,
                    orderId = uiState.purchaseOrderId,
                    config = uiState.treasuryConfig,
                    spotQuotes = uiState.purchaseSpotQuotes,
                    priceOracle = uiState.priceOracle,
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

                        val activeAvailLabel = when {
                            usingAdminTreasury && selectedSymbol == DtraTokenRegistry.SAFETH_CASH.symbol ->
                                "Available: ${uiState.availableSafethCompactFormatted} SAFETH (Control Wallet)"
                            usingAdminTreasury -> "Available: ${selectedLaunchedState?.treasuryBalanceFormatted} $selectedSymbol (Control Wallet)"
                            selectedSymbol == DtraTokenRegistry.SAFETH_CASH.symbol && peerWholeBal > java.math.BigInteger.ZERO ->
                                "Available: ${uiState.availableSafethCompactFormatted} SAFETH (Wallet)"
                            selectedSymbol == DtraTokenRegistry.SAFETH_CASH.symbol -> "Available: ${uiState.availableSafethExactFormatted} (micro-faucet)"
                            else -> "Available: ${DtraTokenRegistry.formatWholeUnits(uiState.displayWholeBalanceForSymbol(selectedSymbol))} $selectedSymbol"
                        }
                        Text(
                            text = activeAvailLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldVerified,
                            modifier = Modifier.testTag("wallet_send_available_label")
                        )
                        val oracleQuote = uiState.priceOracle.quoteForSymbol(selectedSymbol)
                        val sendOracleSummary = if (oracleQuote != null) {
                            val oracleUnitUsd = oracleQuote.usdPrice
                            val sendAmountNumeric = amountText.trim().replace(",", "").toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                            if (selectedSymbol == DtraTokenRegistry.DTRA_TOKEN.symbol) {
                                "Oracle Rate: ${DtraPriceOracle.formatTokenUsd(oracleUnitUsd)} / DTRA (${uiState.priceOracle.demandRegime.label}) • Send Est: ${DtraPriceOracle.formatUsdTotal(sendAmountNumeric * oracleUnitUsd)}"
                            } else {
                                "Oracle Rate: ${DtraPriceOracle.formatTokenUsd(oracleUnitUsd)} / $selectedSymbol • Send Est: ${DtraPriceOracle.formatUsdTotal(sendAmountNumeric * oracleUnitUsd)}"
                            }
                        } else {
                            val issuer = selectedLaunchedState?.spec?.issuerName ?: "DTRA User/Company"
                            val supplyLabel = selectedLaunchedState?.supplyFormatted ?: "0"
                            "Onboarded DTRA Token • Issuer: $issuer • Live Supply: $supplyLabel $selectedSymbol"
                        }
                        Text(
                            text = sendOracleSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = LatticeCyan,
                            modifier = Modifier.testTag("wallet_send_oracle_label")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = recipient,
                                onValueChange = { recipient = it.trim() },
                                label = { Text("Recipient DTRA-PQ Address") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wallet_recipient_input")
                            )
                            IconButton(
                                onClick = { showRecipientQrScanner = true },
                                modifier = Modifier.testTag("wallet_scan_recipient_qr_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = "Scan Recipient QR Code",
                                    tint = EmeraldVerified
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                    if (pasted.isNotEmpty()) {
                                        val extracted = pasted.split(Regex("[\\s|,;]+"))
                                            .firstOrNull { it.startsWith("dtra-pq1", ignoreCase = true) } ?: pasted
                                        recipient = extracted
                                        Toast.makeText(context, "Recipient address pasted!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("wallet_paste_recipient_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = "Paste Recipient DTRA Address",
                                    tint = LatticeCyan
                                )
                            }
                        }

                        if (uiState.otherPeerWallets.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.otherPeerWallets.forEach { peer ->
                                    FilterChip(
                                        selected = recipient.equals(peer.walletAddress, ignoreCase = true),
                                        onClick = { recipient = peer.walletAddress },
                                        label = { Text("Node #${uiState.nodeNumberFor(peer.userId)}: ${peer.displayName.take(14)}") },
                                        modifier = Modifier.testTag("wallet_peer_chip_${peer.userId.take(8)}")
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
                            color = if (isZeroKnowledgePrivate) MaterialTheme.colorScheme.surfaceVariant else AmberContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (isZeroKnowledgePrivate) QuantumTeal else AmberWarning)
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PrivacyTip,
                                            contentDescription = null,
                                            tint = if (isZeroKnowledgePrivate) QuantumTeal else AmberWarning
                                        )
                                        Column {
                                            Text(
                                                text = "Default-ON DAG Ring Privacy (ML-LSAG)",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = if (isZeroKnowledgePrivate) {
                                                    "Auto-enabled: 11-member DAG Ring Signature + key-image double-spend guard + ML-KEM-768 stealth output"
                                                } else {
                                                    "Explicit Opt-Out: Public linkable DLT settlement"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = isZeroKnowledgePrivate,
                                        onCheckedChange = { onSetPrivacyDefaultOn(it) },
                                        modifier = Modifier.testTag("zk_private_transaction_switch")
                                    )
                                }
                                if (!isZeroKnowledgePrivate) {
                                    Text(
                                        text = "Privacy Opt-Out Active: Transactions are publicly linkable until Privacy Mode is re-enabled.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AmberWarning,
                                        modifier = Modifier.testTag("privacy_opt_out_warning")
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (uiState.isTokenAdmin) {
                                "Team reserve: ${DtraTransactionPolicy.TEAM_FEE_LABEL} set aside automatically • Random TX address rotates after send"
                            } else {
                                "Settled via post-quantum DTRA DAG • Random TX address rotates after send"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                onTransferSafeth(recipient, amountText, "$selectedToken: $memo", isZeroKnowledgePrivate, selectedToken)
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

                        if (!uiState.walletSendMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (uiState.walletSendIsError) MaterialTheme.colorScheme.errorContainer else EmeraldContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (uiState.walletSendIsError) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                                    else EmeraldVerified.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wallet_send_feedback")
                            ) {
                                Text(
                                    text = uiState.walletSendMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.walletSendIsError) MaterialTheme.colorScheme.onErrorContainer else EmeraldVerified,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                WalletHashDeltaListCard(
                    uiState = uiState,
                    tokens = tokens,
                    selectedToken = selectedToken,
                    onSelectToken = { selectedToken = it },
                    onListOnDex = onListOnDex,
                    onOpenHashDelta = onOpenHashDelta
                )
            }
        }
    }

    if (showRecipientQrScanner) {
        QrScannerDialog(
            mode = QrScanMode.DTRA_ADDRESS,
            onResult = { scannedAddress ->
                recipient = scannedAddress
                showRecipientQrScanner = false
                Toast.makeText(context, "Recipient address scanned!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showRecipientQrScanner = false },
            testTag = "wallet_qr_scanner_dialog"
        )
    }
}

@Composable
private fun WalletDagActivityCard(
    items: List<WalletDagActivityItem>,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldVerified.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("wallet_dag_activity_card")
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
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = "Wallet DAG Activity",
                        tint = EmeraldVerified
                    )
                    Column {
                        Text(
                            text = "My Wallet DAG Activity",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Settled incoming & outgoing token transfers on DTRA-DLT",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = "${items.size} TX",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldVerified
                )
            }

            if (items.isEmpty()) {
                Text(
                    text = "No wallet token transfers settled yet. Incoming and outgoing SFT, DTRA, and SAFETH Cash transactions appear here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                items.take(15).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (item.isIncoming) EmeraldVerified.copy(alpha = 0.45f)
                            else AmberWarning.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_dag_activity_item_${item.recordId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    StatusPill(
                                        text = if (item.isIncoming) "RECEIVED" else "SENT",
                                        containerColor = if (item.isIncoming) EmeraldContainer else AmberContainer,
                                        contentColor = if (item.isIncoming) EmeraldVerified else AmberWarning
                                    )
                                    Text(
                                        text = "Round #${item.roundNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (item.isIncoming) {
                                        "From: ${item.counterpartyAddress}"
                                    } else {
                                        "To: ${item.counterpartyAddress}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = QuantumTeal,
                                    maxLines = 2
                                )
                                Text(
                                    text = "${item.memo} • ${formatTimestamp(item.timestampMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(
                                text = "${if (item.isIncoming) "+" else "-"}${item.amountFormatted} ${item.symbol}",
                                containerColor = if (item.isIncoming) EmeraldContainer else AmberContainer,
                                contentColor = if (item.isIncoming) EmeraldVerified else AmberWarning
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletHashDeltaListCard(
    uiState: DltUiState,
    tokens: List<String>,
    selectedToken: String,
    onSelectToken: (String) -> Unit,
    onListOnDex: (selectedTokenName: String, quantityText: String, requestedPriceText: String, quoteCurrency: String, memo: String) -> Unit,
    onOpenHashDelta: () -> Unit
) {
    val customSpecs = remember(uiState.customTokenStates) { uiState.customTokenStates.map { it.spec } }
    val selectedSymbol = DtraTokenRegistry.symbolForWalletLabel(selectedToken, customSpecs)
    val launchedState = uiState.launchedTokenState(selectedSymbol)
    val availWhole = uiState.displayWholeBalanceForSymbol(selectedSymbol)

    var qtyText by remember { mutableStateOf("100") }
    var priceText by remember { mutableStateOf("1.00") }
    var quoteCurrency by remember(selectedSymbol) {
        mutableStateOf(
            if (selectedSymbol == DtraTokenRegistry.SAFETH_CASH.symbol) "USD" else "SAFETH"
        )
    }
    var memoText by remember { mutableStateOf("") }

    val parsedQty = DtraTokenRegistry.parsePositiveWholeAmount(qtyText)
    val estTotalQuote = if (parsedQty != null) {
        com.example.dlt.contracts.DtraHashDeltaDex.computeSettlementQuoteAmount(
            quantity = parsedQty,
            requestedPriceText = priceText,
            quoteCurrency = quoteCurrency
        )
    } else null
    val settleSym = com.example.dlt.contracts.DtraHashDeltaDex.settlementSymbolForQuote(quoteCurrency)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, LatticeCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wallet_dex_list_card")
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
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = "List Token on HashDelta DEX",
                        tint = LatticeCyan
                    )
                    Column {
                        Text(
                            text = "List $selectedSymbol on HashDelta DEX",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Publish a limit sell order at your requested price to our live Order Book API",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = "${uiState.openDexOrders.size} LIVE",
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
                tokens.forEach { token ->
                    FilterChip(
                        selected = selectedToken == token,
                        onClick = { onSelectToken(token) },
                        label = { Text(token) },
                        modifier = Modifier.testTag("wallet_dex_token_${token.replace(" ", "_").lowercase()}")
                    )
                }
            }

            Text(
                text = "Available to list: ${DtraTokenRegistry.formatWholeUnits(availWhole)} $selectedSymbol • API: ${uiState.exchangeApiBaseUrl}/api/v1/orderbook",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldVerified,
                maxLines = 2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Qty ($selectedSymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_dex_qty_input")
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Requested Price") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_dex_price_input")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                com.example.dlt.contracts.DexQuoteCurrency.entries.forEach { quote ->
                    FilterChip(
                        selected = quoteCurrency == quote.symbol,
                        onClick = { quoteCurrency = quote.symbol },
                        label = { Text("Quote: ${quote.symbol}") },
                        modifier = Modifier.testTag("wallet_dex_quote_${quote.symbol.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = memoText,
                onValueChange = { memoText = it.take(80) },
                label = { Text("Order Note (Optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallet_dex_memo_input")
            )

            if (estTotalQuote != null && parsedQty != null) {
                Text(
                    text = "Order Preview: Sell ${DtraTokenRegistry.formatWholeUnits(parsedQty)} $selectedSymbol @ $priceText $quoteCurrency -> Settles for ${DtraTokenRegistry.formatWholeUnits(estTotalQuote)} $settleSym",
                    style = MaterialTheme.typography.labelMedium,
                    color = QuantumTeal
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onListOnDex(selectedToken, qtyText, priceText, quoteCurrency, memoText)
                    },
                    enabled = !uiState.isBusy && launchedState?.isLaunched == true,
                    colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wallet_list_dex_button")
                ) {
                    Text(
                        text = if (uiState.isBusy) "Listing…" else "List on Order Book",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onOpenHashDelta,
                    modifier = Modifier.testTag("wallet_open_hashdelta_button")
                ) {
                    Text("Open DEX", maxLines = 1)
                }
            }

            if (!uiState.dexFeedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uiState.dexFeedbackIsError) MaterialTheme.colorScheme.errorContainer else EmeraldContainer,
                    border = BorderStroke(
                        1.dp,
                        if (uiState.dexFeedbackIsError) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        else EmeraldVerified.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wallet_dex_feedback")
                ) {
                    Text(
                        text = uiState.dexFeedbackMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.dexFeedbackIsError) MaterialTheme.colorScheme.onErrorContainer else EmeraldVerified,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

