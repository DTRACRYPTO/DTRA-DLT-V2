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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Token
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.RecordType
import com.example.ui.DltUiState
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.LatticeCyanContainer
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantumTeal
import com.example.ui.theme.QuantumTealContainer
import com.example.ui.theme.QuantumTealDark

private enum class DappFilter(val label: String, val tag: String) {
    ALL("All", "dapps_filter_all"),
    LIVE("Live dApps", "dapps_filter_live"),
    CONTRACTS("On-Chain", "dapps_filter_contracts"),
    LAUNCH("Launch New", "dapps_filter_launch")
}

private data class BuiltInDappItem(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val actionLabel: String,
    val onLaunch: () -> Unit
)

private data class DeployedOnChainDapp(
    val name: String,
    val address: String,
    val purpose: String,
    val version: String,
    val launchRound: Long,
    val isCoreModule: Boolean
)

@Composable
fun DappsScreen(
    uiState: DltUiState,
    onOpenMarket: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenUpload: () -> Unit,
    onOpenIdentityVault: () -> Unit,
    onOpenHashDelta: () -> Unit,
    onOpenTokenLaunchpad: () -> Unit = {},
    onOpenTokenSale: () -> Unit = {},
    onRunHashDeltaOneClick: () -> Unit,
    onOpenWebsiteBrowser: () -> Unit,
    onLaunchAllContracts: () -> Unit,
    onDeployCustomContract: (name: String, addressSuffix: String, purpose: String) -> Unit,
    onTestEncryptedContract: (contractAddress: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(DappFilter.ALL) }
    var dappName by remember { mutableStateOf("") }
    var dappSuffix by remember { mutableStateOf("") }
    var dappPurpose by remember { mutableStateOf("") }

    val coreAddresses = remember { DtraContractModule.entries.map { it.contractAddress }.toSet() }

    val liveRoundByAddr = remember(uiState.blocks) {
        buildMap<String, Triple<String, String, Triple<String, Long, Boolean>>> {
            for (block in uiState.blocks.sortedBy { it.index }) {
                for (rec in block.records) {
                    if (rec.isTampered || rec.recordType != RecordType.CONTRACT_LAUNCH) continue
                    val addr = DtraTransactionPolicy.parsePayloadField(rec.payload, "addr")?.trim().orEmpty()
                    if (addr.isEmpty()) continue
                    val name = DtraTransactionPolicy.parsePayloadField(rec.payload, "contract")
                        ?.takeIf { it.isNotBlank() } ?: addr
                    val purpose = DtraTransactionPolicy.parsePayloadField(rec.payload, "purpose")
                        ?.takeIf { it.isNotBlank() } ?: "Post-quantum smart contract dApp"
                    val version = DtraTransactionPolicy.parsePayloadField(rec.payload, "version")
                        ?.takeIf { it.isNotBlank() } ?: "2.1.0"
                    put(addr, Triple(name, purpose, Triple(version, block.consensusRound, addr in coreAddresses)))
                }
            }
        }
    }

    val coreContractDapps = remember(liveRoundByAddr) {
        DtraContractModule.entries.map { mod ->
            val live = liveRoundByAddr[mod.contractAddress]
            DeployedOnChainDapp(
                name = mod.contractName,
                address = mod.contractAddress,
                purpose = mod.summary,
                version = live?.third?.first ?: "2.1.0",
                launchRound = live?.third?.second ?: 0L,
                isCoreModule = true
            )
        }
    }

    val customDapps = remember(liveRoundByAddr) {
        liveRoundByAddr.entries
            .filter { (addr, _) -> addr !in coreAddresses }
            .map { (addr, meta) ->
                DeployedOnChainDapp(
                    name = meta.first,
                    address = addr,
                    purpose = meta.second,
                    version = meta.third.first,
                    launchRound = meta.third.second,
                    isCoreModule = false
                )
            }
            .sortedByDescending { it.launchRound }
    }

    val builtInDapps = remember(
        onOpenTokenSale,
        onOpenTokenLaunchpad,
        onOpenMarket,
        onOpenMessages,
        onOpenWallet,
        onOpenUpload,
        onOpenIdentityVault,
        onOpenWebsiteBrowser,
        uiState.customTokenStates.size
    ) {
        listOf(
            BuiltInDappItem(
                id = "token_sale",
                title = "DTRA Token Sale",
                category = "Direct Exchange • BTC • ETH • HBAR",
                description = "Swap Bitcoin, Ethereum, or Hedera directly for DTRA, SFT, or SAFETH Cash with QR checkout and on-chain verification.",
                icon = Icons.Filled.CurrencyBitcoin,
                accent = QuantumTeal,
                actionLabel = "Exchange",
                onLaunch = onOpenTokenSale
            ),
            BuiltInDappItem(
                id = "token_launchpad",
                title = "DTRA Token Launchpad",
                category = "Users & Companies • ${uiState.customTokenStates.size} Custom Live",
                description = "Onboard users and companies onto DTRA Quantum — launch transferable tokens directly into your wallet.",
                icon = Icons.Filled.Token,
                accent = LatticeCyan,
                actionLabel = "Launch",
                onLaunch = onOpenTokenLaunchpad
            ),
            BuiltInDappItem(
                id = "market",
                title = "DTRA Marketplace",
                category = "Commerce & Escrow",
                description = "List physical or digital goods, mint screenshot-protected image NFTs, and settle with PGP escrow.",
                icon = Icons.Filled.Storefront,
                accent = QuantumTeal,
                actionLabel = "Open",
                onLaunch = onOpenMarket
            ),
            BuiltInDappItem(
                id = "chat",
                title = "Ephemeral PGP Chat",
                category = "Private Comms",
                description = "RAM-only, self-destructing post-quantum messaging over the sovereign P2P mesh.",
                icon = Icons.Filled.ChatBubble,
                accent = LatticeCyan,
                actionLabel = "Open",
                onLaunch = onOpenMessages
            ),
            BuiltInDappItem(
                id = "wallet",
                title = "Multi-Token Wallet",
                category = "Treasury & DeFi",
                description = "Hold, mint, and transfer SFT, DTRA, SAFETH Cash, and custom tokens with rotating privacy tags.",
                icon = Icons.Filled.AccountBalanceWallet,
                accent = EmeraldVerified,
                actionLabel = "Open",
                onLaunch = onOpenWallet
            ),
            BuiltInDappItem(
                id = "csv_bridge",
                title = "CSV Data Bridge",
                category = "Data Economy",
                description = "Sanitize and anchor merchant order datasets directly into the DAG with Merkle proofs.",
                icon = Icons.Filled.CloudUpload,
                accent = AmberWarning,
                actionLabel = "Open",
                onLaunch = onOpenUpload
            ),
            BuiltInDappItem(
                id = "identity_vault",
                title = "Identity Vault",
                category = "Keys & Security",
                description = "Manage ML-DSA-65 profiles, key rotation, encrypted backups, and pinned genesis admin keys.",
                icon = Icons.Filled.ManageAccounts,
                accent = LatticeCyan,
                actionLabel = "Open",
                onLaunch = onOpenIdentityVault
            ),
            BuiltInDappItem(
                id = "oracle_site",
                title = "Price Oracle Portal",
                category = "Network Info",
                description = "Open the public DTRA Quantum price oracle dashboard and portal in your browser.",
                icon = Icons.Filled.Public,
                accent = QuantumTeal,
                actionLabel = "Launch",
                onLaunch = onOpenWebsiteBrowser
            )
        )
    }

    val coreLiveCount = coreContractDapps.count { it.launchRound > 0L }
    val showLiveSection = selectedFilter == DappFilter.ALL || selectedFilter == DappFilter.LIVE
    val showContractsSection = selectedFilter == DappFilter.ALL || selectedFilter == DappFilter.CONTRACTS
    val showLaunchSection = selectedFilter == DappFilter.ALL || selectedFilter == DappFilter.LAUNCH

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("dapps_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                DappsHeroCard(
                    builtInCount = builtInDapps.size + 1,
                    coreLiveCount = coreLiveCount,
                    totalCoreCount = coreContractDapps.size,
                    customCount = customDapps.size
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DappFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag(filter.tag)
                        )
                    }
                }
            }

            if (showLiveSection) {
                item {
                    SectionHeader(
                        title = "Live Sovereign dApps",
                        subtitle = "Ready to open now on your DTRA node",
                        badgeText = "${builtInDapps.size + 1} LIVE",
                        badgeBg = EmeraldContainer,
                        badgeFg = EmeraldVerified
                    )
                }

                item {
                    HashDeltaFeaturedDappCard(
                        uiState = uiState,
                        onRunOneClick = onRunHashDeltaOneClick,
                        onOpenHashDelta = onOpenHashDelta
                    )
                }

                items(builtInDapps, key = { it.id }) { dapp ->
                    BuiltInDappCard(item = dapp)
                }
            }

            if (showContractsSection) {
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    SectionHeader(
                        title = "Custom Launched dApps",
                        subtitle = "Registered on-chain via CONTRACT_LAUNCH records",
                        badgeText = "${customDapps.size} CUSTOM",
                        badgeBg = LatticeCyanContainer,
                        badgeFg = LatticeCyan
                    )
                }

                if (customDapps.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dapps_empty_custom_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = QuantumTealContainer
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Extension,
                                        contentDescription = null,
                                        tint = QuantumTeal,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "No custom dApps launched yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Use \"Launch a New dApp\" below to register your next app directly on the DTRA DAG.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(customDapps, key = { it.address }) { dapp ->
                        OnChainDappCard(
                            dapp = dapp,
                            isBusy = uiState.isBusy,
                            onCopyAddress = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("dApp Contract", dapp.address))
                                Toast.makeText(context, "Contract address copied!", Toast.LENGTH_SHORT).show()
                            },
                            onRunTest = { onTestEncryptedContract(dapp.address) }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Core Protocol Smart Contracts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Encrypted ML-KEM-768 modules powering the ecosystem",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            text = "$coreLiveCount/${coreContractDapps.size} LIVE",
                            containerColor = if (coreLiveCount == coreContractDapps.size) EmeraldContainer else AmberContainer,
                            contentColor = if (coreLiveCount == coreContractDapps.size) EmeraldVerified else AmberWarning
                        )
                    }
                }

                if (coreLiveCount < coreContractDapps.size) {
                    item {
                        Button(
                            onClick = onLaunchAllContracts,
                            enabled = !uiState.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dapps_deploy_core_contracts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RocketLaunch,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Deploy All ${coreContractDapps.size} Core Contracts")
                        }
                    }
                }

                items(coreContractDapps, key = { it.address }) { dapp ->
                    OnChainDappCard(
                        dapp = dapp,
                        isBusy = uiState.isBusy,
                        onCopyAddress = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Contract Address", dapp.address))
                            Toast.makeText(context, "Contract address copied!", Toast.LENGTH_SHORT).show()
                        },
                        onRunTest = { onTestEncryptedContract(dapp.address) }
                    )
                }
            }

            if (showLaunchSection) {
                item {
                    Spacer(modifier = Modifier.height(2.dp))
                    LaunchNewDappCard(
                        name = dappName,
                        onNameChange = { dappName = it.take(40) },
                        suffix = dappSuffix,
                        onSuffixChange = { dappSuffix = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(16) },
                        purpose = dappPurpose,
                        onPurposeChange = { dappPurpose = it.take(140) },
                        isBusy = uiState.isBusy,
                        deployMessage = uiState.contractDeployMessage,
                        deployIsError = uiState.contractDeployIsError,
                        onLaunch = {
                            val cleanName = dappName.trim().ifBlank { "DtraCustomDappV1" }
                            val cleanSuffix = dappSuffix.trim().ifBlank { "DAPP" }
                            val cleanPurpose = dappPurpose.trim()
                                .ifBlank { "Sovereign post-quantum dApp on DTRA ($COPYRIGHT_SAFETH_MINISTRIES)" }
                            onDeployCustomContract(cleanName, cleanSuffix, cleanPurpose)
                            dappName = ""
                            dappSuffix = ""
                            dappPurpose = ""
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DappsHeroCard(
    builtInCount: Int,
    coreLiveCount: Int,
    totalCoreCount: Int,
    customCount: Int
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = QuantumTeal.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, QuantumTeal.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Apps,
                            contentDescription = "DTRA dApps",
                            tint = QuantumTeal,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "DTRA dApp Launchpad",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Launch sovereign apps & register new post-quantum dApps directly on the DAG.",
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
                        text = "$builtInCount Apps Live",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                    StatusPill(
                        text = "$coreLiveCount/$totalCoreCount Core Contracts",
                        containerColor = if (coreLiveCount == totalCoreCount) EmeraldContainer else AmberContainer,
                        contentColor = if (coreLiveCount == totalCoreCount) EmeraldVerified else AmberWarning
                    )
                    StatusPill(
                        text = "$customCount Custom Launched",
                        containerColor = LatticeCyanContainer,
                        contentColor = LatticeCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StatusPill(
            text = badgeText,
            containerColor = badgeBg,
            contentColor = badgeFg
        )
    }
}

@Composable
private fun BuiltInDappCard(
    item: BuiltInDappItem
) {
    Card(
        onClick = item.onLaunch,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, item.accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dapp_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = item.accent.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = item.accent,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(
                        text = "LIVE",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldVerified
                    )
                }
                Text(
                    text = item.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = item.accent,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = item.onLaunch,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("dapp_open_${item.id}_button")
            ) {
                Text(item.actionLabel, maxLines = 1)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun OnChainDappCard(
    dapp: DeployedOnChainDapp,
    isBusy: Boolean,
    onCopyAddress: () -> Unit,
    onRunTest: () -> Unit
) {
    val isLive = dapp.launchRound > 0L
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            when {
                isLive && !dapp.isCoreModule -> LatticeCyan.copy(alpha = 0.65f)
                isLive -> EmeraldVerified.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onchain_dapp_${dapp.address}")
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
                        imageVector = if (dapp.isCoreModule) Icons.Filled.Code else Icons.Filled.Extension,
                        contentDescription = null,
                        tint = if (dapp.isCoreModule) EmeraldVerified else LatticeCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dapp.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dapp.address} • v${dapp.version}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(
                    text = if (isLive) "LIVE • R#${dapp.launchRound}" else "READY",
                    containerColor = if (isLive) EmeraldContainer else AmberContainer,
                    contentColor = if (isLive) EmeraldVerified else AmberWarning
                )
            }

            Text(
                text = dapp.purpose,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRunTest,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dapp_test_${dapp.address}_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Encrypted Call", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = onCopyAddress,
                    modifier = Modifier.testTag("dapp_copy_${dapp.address}_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy contract address",
                        tint = LatticeCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun LaunchNewDappCard(
    name: String,
    onNameChange: (String) -> Unit,
    suffix: String,
    onSuffixChange: (String) -> Unit,
    purpose: String,
    onPurposeChange: (String) -> Unit,
    isBusy: Boolean,
    deployMessage: String?,
    deployIsError: Boolean,
    onLaunch: () -> Unit
) {
    val previewSuffix = suffix.ifBlank { "DAPP" }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, QuantumTeal.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("launch_new_dapp_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = null,
                    tint = QuantumTeal
                )
                Column {
                    Text(
                        text = "Launch a New dApp on DTRA",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Signs and commits a CONTRACT_LAUNCH record onto the live DAG.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                label = { Text("dApp Name (e.g. DtraMusicV1)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dapp_name_input")
            )

            OutlinedTextField(
                value = suffix,
                onValueChange = onSuffixChange,
                label = { Text("Contract Suffix (e.g. MUSIC)") },
                supportingText = {
                    Text("Address preview: 0.0.1464649-$previewSuffix")
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dapp_suffix_input")
            )

            OutlinedTextField(
                value = purpose,
                onValueChange = onPurposeChange,
                label = { Text("Purpose / What this dApp does") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dapp_purpose_input")
            )

            Button(
                onClick = onLaunch,
                enabled = !isBusy && name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("launch_new_dapp_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RocketLaunch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isBusy) "Launching on DAG…" else "Launch dApp on DTRA DAG")
            }

            if (!deployMessage.isNullOrBlank()) {
                Text(
                    text = deployMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (deployIsError) AmberWarning else EmeraldVerified
                )
            }
        }
    }
}

@Composable
private fun HashDeltaFeaturedDappCard(
    uiState: DltUiState,
    onRunOneClick: () -> Unit,
    onOpenHashDelta: () -> Unit
) {
    val latestProof = uiState.hashDeltaProofs.firstOrNull()
    val apiStatus = if (uiState.isPriceApiRunning) {
        "API :${uiState.priceApiPort} LIVE"
    } else {
        "API READY"
    }
    Card(
        onClick = onOpenHashDelta,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.4.dp, QuantumTeal.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dapp_card_hashdelta")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = QuantumTeal.copy(alpha = 0.16f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = "HashDelta DEX",
                        tint = QuantumTeal,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "HashDelta DEX",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        StatusPill(
                            text = "$apiStatus • ${uiState.openDexOrders.size} ORDERS",
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldVerified
                        )
                    }
                    Text(
                        text = "${com.example.dlt.contracts.DtraHashDeltaDex.GITHUB_REPO_URL.removePrefix("https://")} • ${uiState.allDtraTokenStates.count { it.isLaunched }}/${uiState.allDtraTokenStates.size} Tokens",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = QuantumTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "One-click DEX + GitHub HashDelta WebView reading our live HTTP API (/api/v1/orderbook, /api/v1/tokens). List wallet tokens at your requested price.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (latestProof != null) {
                Text(
                    text = "Latest PQC Proof (Round #${latestProof.roundNumber}): ${latestProof.bitDifference}/256 bits • XOR ${latestProof.deltaXorHex.take(18)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = EmeraldVerified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!uiState.hashDeltaFeedbackMessage.isNullOrBlank()) {
                Text(
                    text = uiState.hashDeltaFeedbackMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.hashDeltaFeedbackIsError) AmberWarning else EmeraldVerified,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpenHashDelta,
                    colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dapp_open_hashdelta_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Launch HashDelta DEX",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Launch HashDelta DEX", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onRunOneClick,
                    enabled = !uiState.isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("hashdelta_one_click_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "Run HashDelta PQC Proof",
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (uiState.isBusy) "…" else "Proof", maxLines = 1)
                }
            }
        }
    }
}

