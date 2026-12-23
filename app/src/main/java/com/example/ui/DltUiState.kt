package com.example.ui

import com.example.crypto.BenchmarkResult
import com.example.crypto.EphemeralPlaintextBuffer
import com.example.crypto.MerkleProof
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.SealedNftImage
import com.example.data.BalanceLedgerEntryEntity
import com.example.data.TokenPurchaseEntity
import com.example.data.WalletBalanceEntity
import com.example.dlt.AdaptiveContractState
import com.example.dlt.BuyerDatasetPackage
import com.example.dlt.BuyerEncryptedBundleResult
import com.example.dlt.ChainAuditReport
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraDataNft
import com.example.dlt.DtraPriceOracleState
import com.example.dlt.PriceOracleApiServer
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.contracts.DexOrderListing
import com.example.dlt.contracts.DexOrderStatus
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.KemHandshakeResult
import com.example.dlt.LaunchedTokenState
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.LiveSpotQuotes
import com.example.dlt.MarketplaceItem
import com.example.dlt.RecordType
import com.example.dlt.TeamReserveSummary
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TreasuryDistributionItem
import com.example.dlt.TreasuryPurchaseConfig
import com.example.dlt.ValidatorNode
import com.example.dlt.WalletDagActivityItem
import com.example.notifications.DepositAlert
import com.example.p2p.GatedPeerInvite
import com.example.p2p.P2pMeshStatus
import com.example.p2p.TransportPrivacyPolicy
import com.example.p2p.PeerWalletSummary
import com.example.p2p.SovereignP2pIdentity
import java.math.BigInteger
import java.util.Locale

data class EphemeralPgpMessageUi(
    val messageId: String,
    val peerId: String,
    val peerAlias: String,
    val senderPgpKeyId: String,
    val isOutgoing: Boolean,
    val pgpSignatureVerified: Boolean,
    val sentAtMillis: Long,
    val ttlMillis: Long,
    val expiresAtMillis: Long,
    val remainingSeconds: Long,
    val burnAfterRead: Boolean,
    val isRead: Boolean,
    val buffer: EphemeralPlaintextBuffer
)

data class HashDeltaProofSummary(
    val recordId: String,
    val operationLabel: String,
    val hashA: String,
    val hashB: String,
    val deltaXorHex: String,
    val deltaRootSha3: String,
    val bitDifference: Int,
    val avalanchePercent: String,
    val isExactMatch: Boolean,
    val roundNumber: Long,
    val referenceRound: Long,
    val signerNodeName: String,
    val isPrivateRingVerified: Boolean,
    val timestampMillis: Long
)

data class DltUiState(
    val isInitializing: Boolean = true,
    val currentUid: String = "",
    val userDisplayName: String = "",
    val userEmail: String = "",
    val cloudWalletAddress: String = "",
    val cloudError: String? = null,
    val validators: List<ValidatorNode> = emptyList(),
    val blocks: List<LedgerBlock> = emptyList(),
    val pendingRecords: List<LedgerRecord> = emptyList(),
    val selectedPlatform: DataSourcePlatform = DataSourcePlatform.AMAZON,
    val selectedSignerNodeId: String = "",
    val csvPreview: CsvParsePreviewPlaceholder? = null,
    val buyerPackages: List<BuyerDatasetPackage> = emptyList(),
    val lastBuyerBundleResult: BuyerEncryptedBundleResult? = null,
    val marketplaceItems: List<MarketplaceItem> = emptyList(),
    val escrows: List<EscrowTransaction> = emptyList(),
    val userPgpKey: PgpStyleKeyPair? = null,
    val capturedItemImage: SealedNftImage? = null,
    val activeProtectedNft: DtraDataNft? = null,
    val contractState: AdaptiveContractState = AdaptiveContractState(),
    val auditReport: ChainAuditReport? = null,
    val kemHandshakeResult: KemHandshakeResult? = null,
    val benchmarks: List<BenchmarkResult> = emptyList(),
    val isBenchmarkRunning: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val activeMerkleVerification: Pair<LedgerRecord, MerkleProof>? = null,
    val purchaseOrderId: String = "",
    val treasuryConfig: TreasuryPurchaseConfig = TreasuryPurchaseConfig(),
    val purchaseSpotQuotes: LiveSpotQuotes = LiveSpotQuotes(),
    val isRefreshingPurchaseQuotes: Boolean = false,
    val isVerifyingPurchaseTx: Boolean = false,
    val purchaseFeedbackMessage: String? = null,
    val purchaseFeedbackIsError: Boolean = false,
    val verifiedTokenPurchases: List<TokenPurchaseEntity> = emptyList(),
    val nativeTokenStates: List<LaunchedTokenState> = DtraTokenRegistry.deriveTokenStates(emptyList()),
    val isPinnedTreasuryAdmin: Boolean = false,
    val adminPubKeyBase64: String = "",
    val hasAnyAdminPin: Boolean = false,
    val recentTreasurySends: List<TreasuryDistributionItem> = emptyList(),
    val receivedTokenBalances: Map<String, BigInteger> = emptyMap(),
    val contractDeployMessage: String? = null,
    val contractDeployIsError: Boolean = false,
    val walletSendMessage: String? = null,
    val walletSendIsError: Boolean = false,
    val activeRandomDtraAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
    val knownWalletAddresses: Set<String> = emptySet(),
    val localPrivateTxCount: Int = 0,
    val localPrivateFeeTenThousandths: Long = 0L,
    val localPrivateDirectReserveUnits: Long = 0L,
    val localPrivateDirectReserveCount: Int = 0,
    val teamReserveSummary: TeamReserveSummary = TeamReserveSummary(),
    val peerWallets: List<PeerWalletSummary> = emptyList(),
    val activeDepositAlert: DepositAlert? = null,
    val walletDagActivity: List<WalletDagActivityItem> = emptyList(),
    val priceOracle: DtraPriceOracleState = DtraPriceOracleState(),
    val isPriceApiRunning: Boolean = false,
    val priceApiPort: Int = PriceOracleApiServer.DEFAULT_PORT,
    val priceApiStatusMessage: String? = null,
    val marketFeedbackMessage: String? = null,
    val marketFeedbackIsError: Boolean = false,
    val marketListingCreatedCount: Int = 0,
    val marketEscrowCreatedCount: Int = 0,
    // Sovereign P2P + Privacy Default-ON + Ephemeral PGP Messaging
    val isPrivacyDefaultOn: Boolean = true,
    val storageSecurityLabel: String = "Local AES-256-GCM",
    val isHardwareKeystoreBacked: Boolean = false,
    val viewKeyDelegationEnabled: Boolean = false,
    val availableProfiles: List<SovereignP2pIdentity> = emptyList(),
    val p2pMeshStatus: P2pMeshStatus = P2pMeshStatus(),
    val localP2pInviteUri: String = "",
    val gatedPeerInvite: GatedPeerInvite? = null,
    val ephemeralMessages: List<EphemeralPgpMessageUi> = emptyList(),
    val selectedChatPeerId: String = "",
    val selectedChatTtlMillis: Long = com.example.crypto.PgpMessageEngine.DEFAULT_TTL_MILLIS,
    val chatBurnAfterRead: Boolean = false,
    val chatStatusMessage: String? = null,
    val chatStatusIsError: Boolean = false,
    // Pre-mainnet privacy & security hardening controls
    val allowPriceApiLanExposure: Boolean = false,
    val strictTorOnly: Boolean = true,
    val transportPolicy: TransportPrivacyPolicy = TransportPrivacyPolicy.STRICT_SOVEREIGN,
    val suppressMdnsDiscovery: Boolean = false,
    val coverTrafficEnabled: Boolean = true,
    val isSqlCipherEnabled: Boolean = false,
    val hasPrivacyPinConfigured: Boolean = false,
    val hasDuressPinConfigured: Boolean = false,
    val isBiometricLockEnabled: Boolean = false,
    val isAppLocked: Boolean = false,
    val isDuressDecoyMode: Boolean = false,
    // HashDelta PQC state-diff dApp feedback
    val hashDeltaFeedbackMessage: String? = null,
    val hashDeltaFeedbackIsError: Boolean = false,
    // User & company custom tokens onboarded directly on DTRA Quantum
    val customTokenStates: List<LaunchedTokenState> = emptyList(),
    val customTokenLaunchMessage: String? = null,
    val customTokenLaunchIsError: Boolean = false,
    // HashDelta DEX Order Book
    val dexOrders: List<DexOrderListing> = emptyList(),
    val dexFeedbackMessage: String? = null,
    val dexFeedbackIsError: Boolean = false,
    // Encrypted SQLCipher relational balance & ledger-entry tables across all profiles and peers
    val dbWalletBalances: List<WalletBalanceEntity> = emptyList(),
    val balanceLedgerEntries: List<BalanceLedgerEntryEntity> = emptyList(),
    val isDbBalancesSynced: Boolean = false,
    // Uninstall/reinstall private key & full balance recovery feedback
    val recoveryFeedbackMessage: String? = null,
    val recoveryFeedbackIsError: Boolean = false,
    // HashPack / MetaMask-style keystore phrase, private key & first-open setup screen
    val walletRecoveryPhrase: String = "",
    val walletExportablePrivateKey: String = "",
    val showWalletOnboarding: Boolean = false
) {
    private fun isSeededGenesisRecord(rec: LedgerRecord): Boolean {
        return rec.blockIndex in 1..2 || rec.payload.contains("seeded_genesis=true")
    }

    private fun isOwnedByMe(
        rec: LedgerRecord,
        nodes: Set<String>,
        addresses: Set<String>
    ): Boolean {
        if (rec.signerNodeId in nodes) return true
        val txAddr = DtraTransactionPolicy.parseTxAddress(rec)?.trim()?.lowercase(Locale.US)
        if (!txAddr.isNullOrEmpty() && txAddr in addresses) {
            val signerOwner = validators.firstOrNull { it.id == rec.signerNodeId }?.ownerUid?.trim().orEmpty()
            if (signerOwner.isEmpty() || signerOwner == currentUid || signerOwner == "local_peer") {
                return true
            }
        }
        return false
    }

    val unreadChatCount: Int
        get() = ephemeralMessages.count { !it.isOutgoing && !it.isRead && !it.buffer.isWiped }

    val myNodeIds: Set<String>
        get() = validators
            .filter { it.isLocalDeviceNode || (currentUid.isNotBlank() && it.ownerUid == currentUid) }
            .map { it.id }
            .toSet()

    val myWalletAddresses: Set<String>
        get() = buildSet {
            if (cloudWalletAddress.isNotBlank()) add(cloudWalletAddress.trim().lowercase(Locale.US))
            if (activeRandomDtraAddress.isNotBlank()) add(activeRandomDtraAddress.trim().lowercase(Locale.US))
            knownWalletAddresses.forEach { addr ->
                val clean = addr.trim().lowercase(Locale.US)
                if (clean.isNotEmpty()) add(clean)
            }
            val fallbackAddr = walletAddress
            if (fallbackAddr.isNotBlank()) add(fallbackAddr.trim().lowercase(Locale.US))
        }

    val totalDataCredits: Long
        get() {
            val nodes = myNodeIds
            val addrs = myWalletAddresses
            val confirmed = blocks.flatMap { it.records }
                .filter {
                    !it.isTampered &&
                        it.recordType == RecordType.CSV_CONTRIBUTION &&
                        isOwnedByMe(it, nodes, addrs) &&
                        !isSeededGenesisRecord(it)
                }
                .sumOf { it.contributionCredits }
            val pending = pendingRecords
                .filter {
                    !it.isTampered &&
                        it.recordType == RecordType.CSV_CONTRIBUTION &&
                        isOwnedByMe(it, nodes, addrs) &&
                        !isSeededGenesisRecord(it)
                }
                .sumOf { it.contributionCredits }
            return confirmed + pending
        }

    val receivedSafethWhole: BigInteger
        get() = receivedTokenBalances["SAFETH"] ?: BigInteger.ZERO

    val totalSafethTransferredOut: Long
        get() {
            val nodes = myNodeIds
            val addrs = myWalletAddresses
            return (blocks.flatMap { it.records } + pendingRecords)
                .filter {
                    !it.isTampered &&
                        it.recordType == RecordType.SAFETH_TRANSFER &&
                        isOwnedByMe(it, nodes, addrs)
                }
                .sumOf { it.contributionCredits }
        }

    val totalSafethReceivedMicro: Long
        get() {
            val nodes = myNodeIds
            val targets = myWalletAddresses
            if (targets.isEmpty()) return 0L
            return (blocks.flatMap { it.records } + pendingRecords)
                .filter { rec ->
                    if (rec.isTampered || rec.recordType != RecordType.SAFETH_TRANSFER) return@filter false
                    if (isOwnedByMe(rec, nodes, targets)) return@filter false
                    val toAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US)
                    toAddr != null && toAddr in targets
                }
                .sumOf { it.contributionCredits }
        }

    val lockedInEscrowMicro: Long
        get() = escrows.filter {
            it.buyerUid == currentUid && (
                it.status == EscrowStatus.FUNDED_LOCKED ||
                    it.status == EscrowStatus.DELIVERED_AWAITING_PGP ||
                    it.status == EscrowStatus.DISPUTED
                )
        }.sumOf { it.amountMicroSafeth }

    val releasedEscrowSpentMicro: Long
        get() = escrows.filter {
            it.buyerUid == currentUid && it.status == EscrowStatus.RELEASED_SETTLED
        }.sumOf { it.amountMicroSafeth }

    val releasedEscrowEarnedMicro: Long
        get() = escrows.filter {
            it.sellerUid == currentUid && it.buyerUid != currentUid && it.status == EscrowStatus.RELEASED_SETTLED
        }.sumOf { it.amountMicroSafeth }

    val myMicroFeeTenThousandths: Long
        get() {
            val nodes = myNodeIds
            val addrs = myWalletAddresses
            val recordFees = (blocks.flatMap { it.records } + pendingRecords)
                .filter { rec ->
                    !rec.isTampered &&
                        isOwnedByMe(rec, nodes, addrs) &&
                        !isSeededGenesisRecord(rec) &&
                        rec.recordType in setOf(
                            RecordType.CSV_CONTRIBUTION,
                            RecordType.SAFETH_TRANSFER,
                            RecordType.ESCROW_LOCK,
                            RecordType.ESCROW_RELEASE,
                            RecordType.ESCROW_REFUND,
                            RecordType.MARKET_LISTING,
                            RecordType.NFT_MINT,
                            RecordType.NFT_TRANSFER,
                            RecordType.BUYER_LICENSE,
                            RecordType.TOKEN_TRANSFER
                        )
                }
                .sumOf { DtraTransactionPolicy.parseTeamFeeUnits(it) }
            return recordFees + localPrivateFeeTenThousandths
        }

    val microNetTenThousandths: Long
        get() = (totalDataCredits + totalSafethReceivedMicro + releasedEscrowEarnedMicro -
            totalSafethTransferredOut - lockedInEscrowMicro - releasedEscrowSpentMicro) * 10L -
            myMicroFeeTenThousandths

    fun dbBalanceRowFor(symbol: String, accountId: String = currentUid): WalletBalanceEntity? {
        if (accountId.isBlank()) return null
        val cleanSym = symbol.trim().uppercase(Locale.US)
        return dbWalletBalances.firstOrNull {
            it.ownerUid == accountId && it.symbol.equals(cleanSym, ignoreCase = true)
        }
    }

    val myDbWalletBalances: List<WalletBalanceEntity>
        get() = if (currentUid.isBlank()) emptyList() else dbWalletBalances.filter { it.ownerUid == currentUid }

    val recentAccountLedgerEntries: List<BalanceLedgerEntryEntity>
        get() = if (currentUid.isBlank()) emptyList() else balanceLedgerEntries.filter { it.accountId == currentUid }

    val availableSafethTenThousandthsBig: BigInteger
        get() {
            if (isDbBalancesSynced || (blocks.isEmpty() && pendingRecords.isEmpty())) {
                val persisted = dbBalanceRowFor(DtraTokenRegistry.SAFETH_CASH.symbol)
                    ?.tenThousandthsUnits
                    ?.let { runCatching { BigInteger(it) }.getOrNull() }
                if (persisted != null) {
                    return persisted
                        .subtract(BigInteger.valueOf(localPrivateFeeTenThousandths))
                        .max(BigInteger.ZERO)
                }
            }
            val cashState = launchedTokenState(DtraTokenRegistry.SAFETH_CASH.symbol)
            val wholeUnitsBig = when {
                isTokenAdmin && cashState?.isLaunched == true -> cashState.treasuryBalance
                isTokenAdmin -> BigInteger.ZERO
                else -> receivedSafethWhole
            }
            val scale = BigInteger.valueOf(10_000L)
            return wholeUnitsBig.multiply(scale)
                .add(BigInteger.valueOf(microNetTenThousandths))
                .max(BigInteger.ZERO)
        }

    val availableSafethTenThousandths: Long
        get() = availableSafethTenThousandthsBig.min(BigInteger.valueOf(Long.MAX_VALUE)).toLong()

    val availableSafethMicro: Long
        get() = availableSafethTenThousandthsBig.divide(BigInteger.TEN)
            .min(BigInteger.valueOf(Long.MAX_VALUE))
            .toLong()

    val availableSafethExactFormatted: String
        get() = DtraTransactionPolicy.formatBigTenThousandths(availableSafethTenThousandthsBig)

    val availableSafethCompactFormatted: String
        get() {
            val totalUnits = availableSafethTenThousandthsBig
            if (totalUnits <= BigInteger.ZERO) return "0.00"
            val scale = BigInteger.valueOf(10_000L)
            val whole = totalUnits.divide(scale)
            val frac = totalUnits.remainder(scale).toInt()
            val wholeStr = DtraTokenRegistry.formatWholeUnits(whole)
            if (frac == 0) {
                return if (isTokenAdmin) wholeStr else "$wholeStr.00"
            }
            val raw4 = String.format(Locale.US, "%04d", frac)
            var trimEnd = 4
            while (trimEnd > 2 && raw4[trimEnd - 1] == '0') {
                trimEnd--
            }
            return "$wholeStr.${raw4.substring(0, trimEnd)}"
        }

    val walletAddress: String
        get() {
            if (cloudWalletAddress.isNotBlank()) return cloudWalletAddress
            val fp = validators.firstOrNull { it.id == selectedSignerNodeId }?.sigFingerprint
                ?: validators.firstOrNull { it.isLocalDeviceNode }?.sigFingerprint
                ?: ""
            return if (fp.isNotBlank()) "dtra-pq1${fp.take(14)}" else ""
        }

    val totalRowsContributed: Int
        get() = blocks.sumOf { it.totalRows } + pendingRecords.sumOf { it.rowCount }

    val totalBytesContributed: Long
        get() = blocks.sumOf { it.totalDataBytes } + pendingRecords.sumOf { it.dataBytes }

    val onlineValidatorCount: Int
        get() = validators.count { it.isOnline }

    val sharedPeerCount: Int
        get() = (peerWallets.map { it.userId } + validators.map { it.ownerUid } + listOf(currentUid))
            .filter { it.isNotBlank() }
            .distinct()
            .size
            .coerceAtLeast(1)

    val orderedPeerUids: List<String>
        get() = (peerWallets.map { it.userId } + validators.map { it.ownerUid } + listOf(currentUid))
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

    val myNodeNumber: Int
        get() = (orderedPeerUids.indexOf(currentUid) + 1).coerceAtLeast(1)

    fun nodeNumberFor(userId: String): Int =
        (orderedPeerUids.indexOf(userId) + 1).coerceAtLeast(1)

    val otherPeerWallets: List<PeerWalletSummary>
        get() = peerWallets
            .filter { it.userId != currentUid }
            .sortedWith(
                compareByDescending<PeerWalletSummary> { it.isDirectTcpConnected }
                    .thenByDescending { it.isOnline }
                    .thenBy { nodeNumberFor(it.userId) }
            )

    val hasCompileTimeAdminPin: Boolean
        get() = DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()

    val adminPubKeyFingerprintSha3: String
        get() = DtraTokenRegistry.computePublicKeySha3(adminPubKeyBase64)

    val isTokenAdmin: Boolean
        get() = if (DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()) {
            DtraTokenRegistry.isAuthorizedAdminKey(adminPubKeyBase64)
        } else {
            isPinnedTreasuryAdmin
        }

    val genesisLaunchRound: Long?
        get() = blocks
            .firstOrNull { b -> b.records.any { !it.isTampered && (it.recordType == RecordType.TOKEN_LAUNCH || it.recordType == RecordType.CONTRACT_LAUNCH) } }
            ?.consensusRound

    val isAdminEmailConfigured: Boolean
        get() = userEmail.trim().equals(DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, ignoreCase = true)

    val isMainnetGenesisPermanentlyLocked: Boolean
        get() = (nativeTokenStates.all { it.isLaunched } && areAllContractsLiveOnDag)

    val canLaunchMainnetGenesis: Boolean
        get() = isAdminEmailConfigured &&
            !isMainnetGenesisPermanentlyLocked &&
            nativeTokenStates.none { it.isLaunched } &&
            (isTokenAdmin || (!hasAnyAdminPin && !hasCompileTimeAdminPin))

    val allDtraTokenStates: List<LaunchedTokenState>
        get() = nativeTokenStates + customTokenStates

    fun launchedTokenState(symbol: String): LaunchedTokenState? =
        allDtraTokenStates.find { it.spec.symbol.equals(symbol, ignoreCase = true) }

    fun displayWholeBalanceForSymbol(symbol: String): BigInteger {
        val clean = symbol.trim().uppercase(Locale.US)
        if (clean == DtraTokenRegistry.SAFETH_CASH.symbol && (isDbBalancesSynced || (blocks.isEmpty() && pendingRecords.isEmpty()))) {
            val persisted = dbBalanceRowFor(clean)
                ?.tenThousandthsUnits
                ?.let { runCatching { BigInteger(it) }.getOrNull() }
            if (persisted != null) {
                return persisted
                    .subtract(BigInteger.valueOf(localPrivateFeeTenThousandths))
                    .max(BigInteger.ZERO)
                    .divide(BigInteger.valueOf(10_000L))
            }
        }
        if (isDbBalancesSynced || (blocks.isEmpty() && pendingRecords.isEmpty())) {
            val persistedWhole = dbBalanceRowFor(clean)
                ?.wholeUnits
                ?.let { runCatching { BigInteger(it) }.getOrNull() }
            if (persistedWhole != null) return persistedWhole.max(BigInteger.ZERO)
        }
        val state = launchedTokenState(clean)
        if (state?.spec?.isCustomOnboarded == true) {
            return receivedTokenBalances[clean] ?: BigInteger.ZERO
        }
        if (clean == DtraTokenRegistry.SAFETH_CASH.symbol) {
            return availableSafethTenThousandthsBig.divide(BigInteger.valueOf(10_000L))
        }
        return if (isTokenAdmin) {
            state?.takeIf { it.isLaunched }?.treasuryBalance
                ?: BigInteger.ZERO
        } else {
            receivedTokenBalances[clean] ?: BigInteger.ZERO
        }
    }

    val liveDeployedContractAddresses: Set<String>
        get() = blocks.flatMap { it.records }
            .filter { !it.isTampered && it.recordType == RecordType.CONTRACT_LAUNCH }
            .mapNotNull { rec -> DtraTransactionPolicy.parsePayloadField(rec.payload, "addr") }
            .toSet()

    val areAllContractsLiveOnDag: Boolean
        get() = DtraContractModule.entries.all { it.contractAddress in liveDeployedContractAddresses }

    val hashDeltaContractLaunchRound: Long?
        get() = blocks
            .sortedBy { it.index }
            .firstOrNull { block ->
                block.records.any {
                    !it.isTampered &&
                        it.recordType == RecordType.CONTRACT_LAUNCH &&
                        DtraTransactionPolicy.parsePayloadField(it.payload, "addr")
                            .equals(com.example.dlt.contracts.DtraHashDeltaContract.CONTRACT_ADDRESS, ignoreCase = true)
                }
            }?.consensusRound

    val isHashDeltaContractLive: Boolean
        get() = hashDeltaContractLaunchRound != null

    val openDexOrders: List<DexOrderListing>
        get() = dexOrders.filter { it.status == DexOrderStatus.OPEN && it.remainingAmount > BigInteger.ZERO }

    val exchangeApiBaseUrl: String
        get() = "http://127.0.0.1:${priceApiPort.takeIf { it > 0 } ?: PriceOracleApiServer.DEFAULT_PORT}"

    val isClearnetLeakExposed: Boolean
        get() = !p2pMeshStatus.isOnionProxyBound &&
            transportPolicy == TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE

    val hashDeltaProofs: List<HashDeltaProofSummary>
        get() = blocks
            .sortedByDescending { it.index }
            .flatMap { block ->
                block.records
                    .asReversed()
                    .filter { !it.isTampered && it.recordType == RecordType.HASH_DELTA }
                    .map { rec ->
                        HashDeltaProofSummary(
                            recordId = rec.id,
                            operationLabel = DtraTransactionPolicy.parsePayloadField(rec.payload, "op")
                                ?.takeIf { it.isNotBlank() } ?: rec.subject.removePrefix("HashDelta: "),
                            hashA = DtraTransactionPolicy.parsePayloadField(rec.payload, "hash_a").orEmpty(),
                            hashB = DtraTransactionPolicy.parsePayloadField(rec.payload, "hash_b").orEmpty(),
                            deltaXorHex = DtraTransactionPolicy.parsePayloadField(rec.payload, "delta_xor").orEmpty(),
                            deltaRootSha3 = DtraTransactionPolicy.parsePayloadField(rec.payload, "delta_root").orEmpty(),
                            bitDifference = DtraTransactionPolicy.parsePayloadField(rec.payload, "bit_diff")
                                ?.toIntOrNull() ?: 0,
                            avalanchePercent = DtraTransactionPolicy.parsePayloadField(rec.payload, "avalanche_pct")
                                ?.takeIf { it.isNotBlank() } ?: "0.0",
                            isExactMatch = DtraTransactionPolicy.parsePayloadField(rec.payload, "match")
                                ?.equals("true", ignoreCase = true) == true,
                            roundNumber = block.consensusRound,
                            referenceRound = DtraTransactionPolicy.parsePayloadField(rec.payload, "round_ref")
                                ?.toLongOrNull() ?: block.consensusRound,
                            signerNodeName = rec.signerNodeName,
                            isPrivateRingVerified = rec.isPrivate && !rec.dagRingProofJson.isNullOrBlank(),
                            timestampMillis = rec.timestampMillis
                        )
                    }
            }
}

typealias CsvParsePreviewPlaceholder = com.example.dlt.CsvParsePreview
