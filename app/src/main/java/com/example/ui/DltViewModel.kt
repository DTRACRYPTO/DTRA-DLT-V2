package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.audio.CashRegisterSoundPlayer
import com.example.notifications.DepositAlert
import com.example.notifications.DepositNotificationHelper
import java.math.BigInteger
import java.util.Locale
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.cloud.CloudUserWallet
import com.example.cloud.FirestoreDltRepository
import com.example.cloud.OperationType
import com.example.cloud.PeerWalletSummary
import com.example.cloud.extractFriendlyFirestoreMessage
import com.example.cloud.handleFirestoreError
import com.example.crypto.BenchmarkResult
import com.example.crypto.ImageNftVault
import com.example.crypto.MerkleProof
import com.example.crypto.MerkleTree
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.SealedNftImage
import com.example.data.DltDatabase
import com.example.data.TokenPurchaseEntity
import com.example.dlt.AdaptiveContractState
import com.example.dlt.BuyerDatasetPackage
import com.example.dlt.BuyerEncryptedBundleResult
import com.example.dlt.ChainAuditReport
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CsvParsePreview
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraDataNft
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraPriceOracleState
import com.example.dlt.DtraSmartContractEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.KemHandshakeResult
import com.example.dlt.LaunchedTokenState
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.LiveSpotQuotes
import com.example.dlt.MarketplaceItem
import com.example.dlt.MintValidationResult
import com.example.dlt.OnChainVerificationResult
import com.example.dlt.PeerTokenSendValidationResult
import com.example.dlt.ProductCategory
import com.example.dlt.RecordType
import com.example.dlt.TeamReserveSummary
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TreasuryDistributionItem
import com.example.dlt.TreasuryPurchaseConfig
import com.example.dlt.TreasurySendValidationResult
import com.example.dlt.ValidatorNode
import com.example.dlt.WalletDagActivityItem
import com.example.dlt.formatSafeth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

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
    val csvPreview: CsvParsePreview? = null,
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
    val recentTreasurySends: List<TreasuryDistributionItem> = emptyList(),
    val receivedTokenBalances: Map<String, java.math.BigInteger> = emptyMap(),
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
    val marketFeedbackMessage: String? = null,
    val marketFeedbackIsError: Boolean = false,
    val marketListingCreatedCount: Int = 0,
    val marketEscrowCreatedCount: Int = 0
) {
    private fun isSeededGenesisRecord(rec: LedgerRecord): Boolean {
        return rec.blockIndex in 1..2 || rec.payload.contains("seeded_genesis=true")
    }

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
            val confirmed = blocks.flatMap { it.records }
                .filter {
                    !it.isTampered &&
                        it.recordType == RecordType.CSV_CONTRIBUTION &&
                        it.signerNodeId in nodes &&
                        !isSeededGenesisRecord(it)
                }
                .sumOf { it.contributionCredits }
            val pending = pendingRecords
                .filter {
                    !it.isTampered &&
                        it.recordType == RecordType.CSV_CONTRIBUTION &&
                        it.signerNodeId in nodes &&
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
            return (blocks.flatMap { it.records } + pendingRecords)
                .filter {
                    !it.isTampered &&
                        it.recordType == RecordType.SAFETH_TRANSFER &&
                        it.signerNodeId in nodes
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
                    if (rec.signerNodeId in nodes) return@filter false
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
            val recordFees = (blocks.flatMap { it.records } + pendingRecords)
                .filter { rec ->
                    !rec.isTampered &&
                        rec.signerNodeId in nodes &&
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

    val availableSafethTenThousandths: Long
        get() {
            val microNetTenThousandths =
                (totalDataCredits + totalSafethReceivedMicro + releasedEscrowEarnedMicro -
                    totalSafethTransferredOut - lockedInEscrowMicro - releasedEscrowSpentMicro) * 10L -
                    myMicroFeeTenThousandths
            val cashState = launchedTokenState(DtraTokenRegistry.SAFETH_CASH.symbol)
            val wholeUnitsBig = when {
                isTokenAdmin && cashState?.isLaunched == true -> cashState.treasuryBalance
                isTokenAdmin -> BigInteger.ZERO
                else -> receivedSafethWhole
            }
            val maxWholeUnits = BigInteger.valueOf(90_000_000_000L)
            val wholeTenThousandths = wholeUnitsBig.min(maxWholeUnits).toLong() * 10_000L
            return (microNetTenThousandths + wholeTenThousandths).coerceAtLeast(0L)
        }

    val availableSafethMicro: Long
        get() = (availableSafethTenThousandths / 10L).coerceAtLeast(0L)

    val availableSafethExactFormatted: String
        get() = DtraTransactionPolicy.formatTenThousandths(availableSafethTenThousandths)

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
        get() = (peerWallets.map { it.userId } + validators.map { it.ownerUid })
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
                compareByDescending<PeerWalletSummary> { it.isOnline }
                    .thenBy { nodeNumberFor(it.userId) }
            )

    val isTokenAdmin: Boolean
        get() = DtraTokenRegistry.isAuthorizedMinter(userEmail)

    fun launchedTokenState(symbol: String): LaunchedTokenState? =
        nativeTokenStates.find { it.spec.symbol.equals(symbol, ignoreCase = true) }

    fun displayWholeBalanceForSymbol(symbol: String): BigInteger {
        val clean = symbol.trim().uppercase(Locale.US)
        return if (isTokenAdmin) {
            launchedTokenState(clean)?.takeIf { it.isLaunched }?.treasuryBalance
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
        get() = com.example.dlt.DtraContractModule.entries.all { it.contractAddress in liveDeployedContractAddresses }
}

class DltViewModel(
    application: Application,
    val currentUid: String,
    val userDisplayName: String,
    val userEmail: String
) : AndroidViewModel(application) {

    private val localDao = DltDatabase.getInstance(application).dltDao()
    private val cloudRepository = FirestoreDltRepository(
        dao = localDao,
        appContext = application,
        currentUid = currentUid,
        userDisplayName = userDisplayName.ifBlank { userEmail.substringBefore('@') }
    )
    private val contractEngine = DtraSmartContractEngine()
    private val localTamperedRecords = MutableStateFlow<Set<String>>(emptySet())
    private val depositPrefs by lazy {
        val safeSuffix = currentUid.ifBlank { "default" }.take(28)
        getApplication<Application>().getSharedPreferences("dtra_deposit_alerts_$safeSuffix", Context.MODE_PRIVATE)
    }
    private val walletAddrPrefs by lazy {
        val safeSuffix = currentUid.ifBlank { "default" }.take(28)
        getApplication<Application>().getSharedPreferences("dtra_wallet_addrs_$safeSuffix", Context.MODE_PRIVATE)
    }
    private val initialMainAddress: String by lazy {
        walletAddrPrefs.getString(KEY_MAIN_ADDRESS, "").orEmpty().trim()
    }
    private val activeRandomAddressFlow: MutableStateFlow<String> by lazy {
        MutableStateFlow(loadOrInitActiveRandomAddress())
    }
    private val knownWalletAddressesFlow: MutableStateFlow<Set<String>> by lazy {
        MutableStateFlow(loadAndEnsureKnownAddresses())
    }
    @Volatile
    private var lastSyncedCloudAddresses: Set<String> = emptySet()

    private val _uiState = MutableStateFlow(
        DltUiState(
            currentUid = currentUid,
            userDisplayName = userDisplayName.ifBlank { userEmail.substringBefore('@') },
            userEmail = userEmail,
            cloudWalletAddress = initialMainAddress,
            contractState = contractEngine.currentState(),
            purchaseOrderId = TokenPurchaseManager.generateOrderId(),
            treasuryConfig = TreasuryPurchaseConfig.fromBuildConfig(),
            activeRandomDtraAddress = activeRandomAddressFlow.value,
            knownWalletAddresses = knownWalletAddressesFlow.value
        )
    )
    val uiState: StateFlow<DltUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            localDao.observeTokenPurchases(currentUid).catch { /* non-fatal local cache read */ }.collect { list ->
                _uiState.update { it.copy(verifiedTokenPurchases = list) }
            }
        }
        viewModelScope.launch {
            cloudRepository.observePeerWallets()
                .catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.LIST, "peer_wallets")
                    emit(emptyList())
                }
                .collect { peers ->
                    val myPeer = peers.find { it.userId == currentUid }
                    if (myPeer != null && isCynthiaPustelakIdentity(myPeer.displayName, userEmail)) {
                        rememberKnownAddresses(RECOVERED_CYNTHIA_TX_ADDRESS)
                    }
                    _uiState.update {
                        it.copy(
                            peerWallets = peers,
                            knownWalletAddresses = knownWalletAddressesFlow.value
                        )
                    }
                }
        }
        viewModelScope.launch {
            val initResult = cloudRepository.ensureSharedNetworkInitialized()
            if (initResult.isFailure) {
                val err = initResult.exceptionOrNull()
                _uiState.update {
                    it.copy(
                        isInitializing = false,
                        cloudError = err?.let(::extractFriendlyFirestoreMessage) ?: "Unable to connect to shared network",
                        statusMessage = err?.let(::extractFriendlyFirestoreMessage)
                    )
                }
            }

            val itemsFlow = cloudRepository.observeMarketplaceItems()
                .catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.LIST, "marketplace_items")
                    _uiState.update { it.copy(cloudError = extractFriendlyFirestoreMessage(e)) }
                    emit(emptyList())
                }

            val networkCoreFlow = combine(
                cloudRepository.observeWallet().catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.GET, "user_wallets/$currentUid")
                    emit(null)
                },
                cloudRepository.observeSharedValidators().catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.LIST, "network_nodes")
                    emit(emptyList())
                },
                cloudRepository.observeSharedBlocks().catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.LIST, "consensus_rounds")
                    emit(emptyList())
                },
                ::Triple
            )

            val marketFlow = combine(
                itemsFlow,
                cloudRepository.observeEscrows(itemsFlow).catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.LIST, "escrow_transactions")
                    emit(emptyList())
                },
                cloudRepository.observeNfts().catch { e ->
                    if (e is CancellationException &&
                        generateSequence<Throwable>(e) { it.cause }.none { it is FirebaseFirestoreException }
                    ) throw e
                    handleFirestoreError(e, OperationType.LIST, "dtra_nfts")
                    emit(emptyList())
                },
                ::Triple
            )

            combine(networkCoreFlow, marketFlow, localTamperedRecords, knownWalletAddressesFlow) { (wallet, validators, rawBlocks), (items, escrows, nfts), tamperedIds, knownAddrs ->
                val blocks = if (tamperedIds.isEmpty()) rawBlocks else rawBlocks.map { blk ->
                    blk.copy(
                        records = blk.records.map { rec ->
                            if (rec.id in tamperedIds) {
                                rec.copy(payload = "${rec.payload};tampered=true", isTampered = true)
                            } else rec
                        }
                    )
                }

                val audit = if (blocks.isNotEmpty() && validators.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        DltConsensusEngine.auditChain(blocks, validators)
                    }
                } else null

                val buyerPkgs = withContext(Dispatchers.Default) {
                    DltConsensusEngine.buildBuyerPackages(blocks)
                }
                val cloudWallet = wallet as? CloudUserWallet
                val cloudAddr = cloudWallet?.walletAddress.orEmpty().trim()
                val persistedMainAddr = walletAddrPrefs.getString(KEY_MAIN_ADDRESS, "").orEmpty().trim()
                val effectiveMainAddr = cloudAddr.ifBlank { persistedMainAddr }
                if (cloudAddr.isNotBlank() && cloudAddr != persistedMainAddr) {
                    walletAddrPrefs.edit().putString(KEY_MAIN_ADDRESS, cloudAddr).apply()
                }
                val myOwnedNodeIds = validators
                    .filter { it.isLocalDeviceNode || (currentUid.isNotBlank() && it.ownerUid == currentUid) }
                    .map { it.id }
                    .toSet()

                val harvestedAddresses = harvestOwnedAddresses(
                    cloudWallet = cloudWallet,
                    effectiveMainAddr = effectiveMainAddr,
                    blocks = blocks,
                    myOwnedNodeIds = myOwnedNodeIds,
                    peerWallets = _uiState.value.peerWallets
                )
                rememberKnownAddresses(*harvestedAddresses.toTypedArray())

                val currentActiveRand = activeRandomAddressFlow.value
                val latestKnownAddrs = knownWalletAddressesFlow.value
                if (cloudWallet != null) {
                    val remoteKnown = cloudWallet.knownAddresses
                        .map { it.trim().lowercase(Locale.US) }
                        .filter { it.isNotEmpty() }
                        .toSet()
                    val fullKnown = (latestKnownAddrs + effectiveMainAddr.trim().lowercase(Locale.US) + currentActiveRand.trim().lowercase(Locale.US))
                        .filter { it.startsWith("dtra-pq1") }
                        .toSet()
                    if (!fullKnown.all { it in remoteKnown } && fullKnown != lastSyncedCloudAddresses) {
                        lastSyncedCloudAddresses = fullKnown
                        viewModelScope.launch {
                            cloudRepository.syncKnownWalletAddresses(fullKnown)
                        }
                    }
                }

                val adminWalletAddresses = collectAdminWalletAddresses(
                    validators = validators,
                    blocks = blocks,
                    peerWallets = _uiState.value.peerWallets,
                    cloudWalletAddr = effectiveMainAddr,
                    activeRandomAddr = currentActiveRand,
                    knownWalletAddresses = latestKnownAddrs
                )
                val tokenStates = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveTokenStates(blocks, adminWalletAddresses)
                }
                val treasurySends = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveRecentTreasurySends(blocks)
                }
                val walletTargets = buildSet {
                    if (effectiveMainAddr.isNotBlank()) add(effectiveMainAddr)
                    if (currentActiveRand.isNotBlank()) add(currentActiveRand)
                    addAll(latestKnownAddrs)
                }
                val receivedBalances = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveReceivedTokenBalances(blocks, walletTargets)
                }
                val isAdminUser = DtraTokenRegistry.isAuthorizedMinter(userEmail)
                val walletActivity = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveWalletDagActivity(
                        blocks = blocks,
                        walletAddresses = walletTargets,
                        ownedNodeIds = myOwnedNodeIds,
                        isAdmin = isAdminUser
                    )
                }
                val liveOracle = withContext(Dispatchers.Default) {
                    DtraPriceOracle.compute(
                        tokenStates = tokenStates,
                        blocks = blocks,
                        marketplaceItems = items,
                        escrows = escrows,
                        adminWalletAddresses = adminWalletAddresses
                    )
                }
                contractEngine.syncLiveDeployments(blocks)
                val syncedContract = contractEngine.syncPersistedNfts(nfts)

                val normalizedTargets = walletTargets.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
                val newlyArrivedAlert = if (effectiveMainAddr.isNotBlank()) {
                    detectAndPersistNewDeposits(
                        blocks = blocks,
                        normalizedTargets = normalizedTargets,
                        myNodeIds = myOwnedNodeIds,
                        isAdmin = isAdminUser
                    )
                } else {
                    null
                }
                if (newlyArrivedAlert != null) {
                    CashRegisterSoundPlayer.playCashRegisterChime(getApplication())
                    DepositNotificationHelper.showDepositNotification(getApplication(), newlyArrivedAlert)
                }

                _uiState.update { curr ->
                    val localNodes = validators.filter { it.isLocalDeviceNode }
                    val signerValid = localNodes.any { it.id == curr.selectedSignerNodeId }
                    curr.copy(
                        isInitializing = false,
                        cloudWalletAddress = effectiveMainAddr.ifBlank { curr.cloudWalletAddress },
                        knownWalletAddresses = latestKnownAddrs,
                        userPgpKey = cloudWallet?.pgpKey ?: curr.userPgpKey,
                        validators = validators,
                        blocks = blocks,
                        pendingRecords = emptyList(),
                        marketplaceItems = items,
                        escrows = escrows,
                        contractState = syncedContract,
                        buyerPackages = buyerPkgs,
                        nativeTokenStates = tokenStates,
                        recentTreasurySends = treasurySends,
                        receivedTokenBalances = receivedBalances,
                        walletDagActivity = walletActivity,
                        priceOracle = liveOracle,
                        activeDepositAlert = newlyArrivedAlert ?: curr.activeDepositAlert,
                        teamReserveSummary = DtraTransactionPolicy.computeTeamReserveSummary(
                            blocks = blocks,
                            pendingRecords = emptyList(),
                            localPrivateFeeUnits = curr.localPrivateFeeTenThousandths,
                            localPrivateTxCount = curr.localPrivateTxCount,
                            localDirectSafethUnits = curr.localPrivateDirectReserveUnits,
                            localDirectDepositCount = curr.localPrivateDirectReserveCount
                        ),
                        auditReport = audit,
                        selectedSignerNodeId = if (signerValid) curr.selectedSignerNodeId
                        else localNodes.firstOrNull()?.id ?: ""
                    )
                }
            }.catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && fsErr == null) throw error
                handleFirestoreError(error, OperationType.LIST, "shared_network_sync")
                _uiState.update {
                    it.copy(
                        isInitializing = false,
                        cloudError = extractFriendlyFirestoreMessage(error)
                    )
                }
            }.collect { }
        }
    }

    fun prepareSignOut() {
        cloudRepository.detachAllListeners()
    }

    override fun onCleared() {
        cloudRepository.detachAllListeners()
        super.onCleared()
    }

    fun selectPlatform(platform: DataSourcePlatform) {
        _uiState.update { it.copy(selectedPlatform = platform) }
    }

    fun selectSignerNode(nodeId: String) {
        _uiState.update { it.copy(selectedSignerNodeId = nodeId) }
    }

    fun loadSampleCsv(platform: DataSourcePlatform = _uiState.value.selectedPlatform) {
        viewModelScope.launch(Dispatchers.Default) {
            val (fileName, csvText) = CsvDataProcessor.generateSampleCsv(platform)
            val result = CsvDataProcessor.parseCsv(fileName, csvText, platform)
            result.onSuccess { preview ->
                _uiState.update {
                    it.copy(
                        selectedPlatform = platform,
                        csvPreview = preview,
                        statusMessage = "Loaded ${preview.rowCount} ${platform.displayName} rows (${preview.estimatedCredits} Data Credits)."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message) }
            }
        }
    }

    fun importCsvFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val fileName = resolveFileName(context, uri)
                val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: throw IllegalStateException("Unable to read selected CSV file.")

                val result = CsvDataProcessor.parseCsv(
                    fileName = fileName,
                    rawCsvText = rawText,
                    selectedPlatform = null
                )
                result.onSuccess { preview ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedPlatform = preview.platform,
                            csvPreview = preview,
                            statusMessage = "Parsed $fileName: ${preview.rowCount} rows, ${preview.redactedPiiColumns.size} PII column(s) SHA3-redacted."
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = err.message ?: "CSV parse error.")
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = e.message ?: "Failed to read CSV.")
                }
            }
        }
    }

    fun submitPreviewToMempool() {
        val state = _uiState.value
        val preview = state.csvPreview ?: return
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val signerId = state.selectedSignerNodeId
        val signerNode = localNodes.find { it.id == signerId } ?: localNodes.firstOrNull() ?: return
        val txAddr = state.activeRandomDtraAddress

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val t0 = System.nanoTime()
            val result = cloudRepository.submitAndSettleCsvInstant(
                preview = preview,
                localValidators = localNodes,
                signerNodeId = signerNode.id,
                txAddress = txAddr
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            result.onSuccess { (record, sealedBlock) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = ContractCallKind.VALID_CSV_SETTLEMENT,
                        caller = signerNode,
                        samplePayloadSha3 = record.payloadSha3
                    )
                }
                _uiState.update {
                    val nextAddr = rotateAndPersistRandomAddress(it.activeRandomDtraAddress)
                    it.copy(
                        isBusy = false,
                        csvPreview = null,
                        contractState = updatedContract,
                        activeRandomDtraAddress = nextAddr,
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        statusMessage = "Shared DLT finality in ${"%.1f".format(elapsedMs)} ms (Round #${sealedBlock.consensusRound}) • +${formatSafeth(record.contributionCredits)} • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun rotateRandomDtraAddress() {
        val next = rotateAndPersistRandomAddress()
        _uiState.update {
            it.copy(
                activeRandomDtraAddress = next,
                knownWalletAddresses = knownWalletAddressesFlow.value,
                statusMessage = "Generated fresh random DTRA address: $next"
            )
        }
    }

    fun submitSafethTransfer(
        recipientAddress: String,
        amountSafethText: String,
        memo: String,
        isPrivate: Boolean,
        selectedTokenName: String = "SAFETH Cash"
    ) {
        val state = _uiState.value
        val cleanRecipient = recipientAddress.trim()
        val symbol = DtraTokenRegistry.symbolForWalletLabel(selectedTokenName)
        val tokenState = state.launchedTokenState(symbol)
        val cleanedNumberText = amountSafethText.trim().replace(",", "").replace("_", "")

        // Route launched native token sends from the Admin Control Wallet treasury so the
        // admin can distribute ANY amount of minted SFT (21M), DTRA (10M), or SAFETH Cash (3.14B+).
        val wholeAmountNormalized = DtraTokenRegistry.parseWholeOrZeroDecimalAmount(cleanedNumberText)
        if (state.isTokenAdmin) {
            if (tokenState?.isLaunched == true && wholeAmountNormalized != null) {
                val effectiveMemo = if (isPrivate) {
                    "[ZK-Shielded] ${memo.ifBlank { "Private $symbol distribution" }}"
                } else {
                    memo.ifBlank { "Direct $symbol distribution" }
                }
                sendFromAdminTreasuryControlWallet(
                    symbol = symbol,
                    rawAmountText = wholeAmountNormalized.toString(),
                    recipientAddress = cleanRecipient,
                    paymentRef = if (isPrivate) "ZK Wallet Send ($selectedTokenName)" else "Wallet Send ($selectedTokenName)",
                    memo = effectiveMemo,
                    executeZkPrivacy = isPrivate
                )
                return
            }
            if (symbol != DtraTokenRegistry.SAFETH_CASH.symbol) {
                val msg = if (tokenState?.isLaunched != true) {
                    "Launch ${tokenState?.spec?.displayName ?: selectedTokenName} ($symbol) first to unlock your treasury balance."
                } else {
                    "Enter a whole number amount (1 or more) to send from your ${tokenState.treasuryBalanceFormatted} $symbol balance."
                }
                _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
                return
            }
        }

        // Route non-admin whole-unit transfers of received SFT, DTRA, or SAFETH Cash
        // over the shared DAG as signed peer-to-peer TOKEN_TRANSFER records (including when ZK-shielded).
        if (!state.isTokenAdmin) {
            val receivedForSymbol = state.receivedTokenBalances[symbol] ?: java.math.BigInteger.ZERO
            val shouldRoutePeerToken = symbol != DtraTokenRegistry.SAFETH_CASH.symbol ||
                (wholeAmountNormalized != null && receivedForSymbol >= wholeAmountNormalized)
            if (shouldRoutePeerToken) {
                if (wholeAmountNormalized == null) {
                    val msg = "Enter a whole number amount (1 or more) to send from your ${DtraTokenRegistry.formatWholeUnits(receivedForSymbol)} $symbol balance."
                    _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
                    return
                }
                val effectiveMemo = if (isPrivate) {
                    "[ZK-Shielded] ${memo.ifBlank { "Private P2P $symbol transfer" }}"
                } else {
                    memo.ifBlank { "Peer-to-peer $symbol transfer" }
                }
                sendPeerTokens(
                    symbol = symbol,
                    rawAmountText = wholeAmountNormalized.toString(),
                    recipientAddress = cleanRecipient,
                    memo = effectiveMemo,
                    executeZkPrivacy = isPrivate
                )
                return
            }
        }

        val parsedAmount = cleanedNumberText.toDoubleOrNull()
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanRecipient) || parsedAmount == null || parsedAmount <= 0.0) {
            val msg = "Enter a valid recipient DTRA address (dtra-pq1...) and $symbol amount."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val microAmount = kotlin.math.round(parsedAmount * 1000.0).toLong().coerceAtLeast(1L)
        val totalRequiredUnits = microAmount * 10L + DtraTransactionPolicy.TEAM_FEE_TEN_THOUSANDTHS
        if (totalRequiredUnits > state.availableSafethTenThousandths) {
            val msg = if (state.isTokenAdmin && tokenState?.isLaunched == true) {
                "Enter a whole amount (1 or more) to send from your ${tokenState.treasuryBalanceFormatted} $symbol minted balance (micro-faucet balance is ${state.availableSafethExactFormatted})."
            } else if (state.isTokenAdmin) {
                "Launch all 3 tokens first to unlock your 3.14B SAFETH, 21M SFT, and 10M DTRA balances (micro-faucet balance is ${state.availableSafethExactFormatted})."
            } else {
                "Insufficient SAFETH balance (${state.availableSafethExactFormatted} available; includes ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve)."
            }
            _uiState.update {
                it.copy(
                    statusMessage = msg,
                    walletSendMessage = msg,
                    walletSendIsError = true
                )
            }
            return
        }
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val signerNode = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: run {
            val msg = "Local validator nodes are still syncing. Please wait a moment and try again."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val txAddr = state.activeRandomDtraAddress
        val effectiveMemo = if (isPrivate) {
            "[ZK-Shielded] ${memo.ifBlank { "Private SAFETH transfer" }}"
        } else {
            memo.ifBlank { "Instant SAFETH micropayment" }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, walletSendMessage = null, walletSendIsError = false) }
            val t0 = System.nanoTime()
            val result = cloudRepository.submitAndSettleMicropaymentInstant(
                recipientAddress = cleanRecipient,
                microSafethAmount = microAmount,
                memo = effectiveMemo,
                localValidators = localNodes,
                signerNodeId = signerNode.id,
                txAddress = txAddr
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            result.onSuccess { (record, sealedBlock) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = if (isPrivate) ContractCallKind.CONFIDENTIAL_ZK_SETTLEMENT else ContractCallKind.WALLET_TOKEN_TRANSFER,
                        caller = signerNode,
                        samplePayloadSha3 = record.payloadSha3
                    )
                }
                val modeLabel = if (isPrivate) "ZK-shielded transfer" else "Sent"
                val okMsg = "$modeLabel ${formatSafeth(microAmount)} to ${cleanRecipient.take(18)}… on DAG Round #${sealedBlock.consensusRound} • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve (${"%.1f".format(elapsedMs)} ms)."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        statusMessage = okMsg,
                        walletSendMessage = okMsg,
                        walletSendIsError = false
                    )
                }
            }.onFailure { err ->
                val errMsg = "Send failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = errMsg,
                        walletSendMessage = errMsg,
                        walletSendIsError = true
                    )
                }
            }
        }
    }

    fun regenerateUserPgpKey() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = cloudRepository.regenerateUserPgpKey()
            res.onSuccess { newKey ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        userPgpKey = newKey,
                        statusMessage = "Generated & synced new PGP-style armored key ${newKey.keyId}."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun sealCapturedItemPhoto(sourceFile: File) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            val keyHint = "prod_nft_${UUID.randomUUID().toString().take(8)}"
            val res = ImageNftVault.sealCapturedImageToVault(getApplication(), sourceFile, keyHint)
            res.onSuccess { sealed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = sealed,
                        statusMessage = "Product image sealed in private vault (SHA3: ${sealed.sha3Digest.take(12)}...) — ready to mint Image NFT."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = err.message ?: "Failed to process product photo.")
                }
            }
        }
    }

    fun sealUploadedProductPhoto(context: Context, imageUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            val keyHint = "prod_upload_${UUID.randomUUID().toString().take(8)}"
            val res = ImageNftVault.sealImageUriToVault(context, imageUri, keyHint)
            res.onSuccess { sealed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = sealed,
                        marketFeedbackMessage = "Uploaded product image sealed in FLAG_SECURE vault.",
                        marketFeedbackIsError = false,
                        statusMessage = "Uploaded product image sealed in FLAG_SECURE vault (SHA3: ${sealed.sha3Digest.take(12)}...)."
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Failed to upload product image."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = errMsg,
                        marketFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun generateProductArtworkForListing(title: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val cleanTitle = title.trim().ifBlank { "$category Verified Product" }
            val cleanCategory = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
            val keyHint = "prod_card_${UUID.randomUUID().toString().take(8)}"
            val res = runCatching {
                ImageNftVault.ensureSeededItemArtwork(
                    context = getApplication(),
                    fileKey = keyHint,
                    title = cleanTitle,
                    subtitle = "$cleanCategory • Verified Peer Listing",
                    accentHex = 0xFF006D77.toInt()
                )
            }
            res.onSuccess { sealed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = sealed,
                        marketFeedbackMessage = "Generated cryptographic Product Card image — ready to publish.",
                        marketFeedbackIsError = false,
                        statusMessage = "Generated sealed Product Card image (SHA3: ${sealed.sha3Digest.take(12)}...)."
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Unable to generate product card image."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = errMsg,
                        marketFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun inspectProtectedNft(nft: DtraDataNft) {
        _uiState.update { it.copy(activeProtectedNft = nft) }
    }

    fun inspectProtectedNftById(tokenId: String) {
        val state = _uiState.value
        val existing = state.contractState.mintedNfts.find { it.tokenId == tokenId }
        if (existing != null) {
            _uiState.update { it.copy(activeProtectedNft = existing) }
            return
        }
        val fromItem = state.marketplaceItems.find { it.nftTokenId == tokenId }
        if (fromItem != null) {
            _uiState.update {
                it.copy(
                    activeProtectedNft = DtraDataNft(
                        tokenId = fromItem.nftTokenId,
                        serialNumber = 0L,
                        dappOrigin = "dtra.market.safeth",
                        platform = DataSourcePlatform.SYSTEM,
                        title = fromItem.title,
                        ownerAddress = fromItem.sellerAddress,
                        merkleRootSha3 = fromItem.nftImageSha3,
                        rowCount = 1,
                        dataBytes = 0L,
                        pqcSignaturePrefix = fromItem.nftSignaturePrefix,
                        mintedAtMillis = fromItem.createdAtMillis,
                        isImageNft = true,
                        imagePath = fromItem.nftImagePath,
                        imageSha3 = fromItem.nftImageSha3,
                        screenshotProtected = true,
                        productCategory = fromItem.category,
                        copyrightNotice = fromItem.copyrightNotice
                    )
                )
            }
        }
    }

    fun dismissProtectedNft() {
        _uiState.update { it.copy(activeProtectedNft = null) }
    }

    private fun selectMarketSigner(localNodes: List<ValidatorNode>, preferredId: String): ValidatorNode? {
        val online = localNodes.filter { it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
        val pool = if (online.isNotEmpty()) online else localNodes.filter { it.sigPrivateKeyBase64.isNotBlank() }
        val preferred = pool.find { it.id == preferredId }
        return if (preferred != null && preferred.sigAlgorithm != com.example.crypto.PqcSignatureAlgorithm.SLH_DSA_128F) {
            preferred
        } else {
            pool.firstOrNull { it.sigAlgorithm != com.example.crypto.PqcSignatureAlgorithm.SLH_DSA_128F } ?: preferred
        }
    }

    fun createMarketplaceListing(title: String, description: String, category: String, priceText: String, isAnonymous: Boolean) {
        val state = _uiState.value
        val sealedImg = state.capturedItemImage
        if (sealedImg == null) {
            val msg = "Upload, take a photo, or generate a Product Card image first to mint its NFT."
            _uiState.update { it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }
        val cleanTitle = title.trim()
        val priceDouble = priceText.trim().replace(",", "").toDoubleOrNull()
        if (cleanTitle.isEmpty() || priceDouble == null || !priceDouble.isFinite() || priceDouble <= 0.0) {
            val msg = "Enter a valid product title and positive SAFETH Cash price."
            _uiState.update { it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }
        if (priceDouble > 1_000_000.0) {
            val msg = "Maximum listing price is 1,000,000 SAFETH Cash per item."
            _uiState.update { it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }
        val cleanCategory = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
        val microPrice = kotlin.math.round(priceDouble * 1000.0).toLong().coerceIn(1L, 1_000_000_000L)
        val pgpKeyId = state.userPgpKey?.keyId ?: "0xDTRA000000000001"

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            var currentState = _uiState.value
            var localNodes = currentState.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
            if (localNodes.count { it.isOnline } < DltConsensusEngine.BFT_MIN_QUORUM) {
                cloudRepository.ensureSharedNetworkInitialized()
                currentState = _uiState.value
                localNodes = currentState.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
            }
            val signerNode = selectMarketSigner(localNodes, currentState.selectedSignerNodeId)
            if (signerNode == null || localNodes.count { it.isOnline } < DltConsensusEngine.BFT_MIN_QUORUM) {
                val errMsg = "Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online local validator nodes to seal a shared listing (check Audit tab)."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = errMsg,
                        marketFeedbackMessage = errMsg,
                        marketFeedbackIsError = true
                    )
                }
                return@launch
            }

            val txAddr = currentState.activeRandomDtraAddress
            val (_, mintedNft) = withContext(Dispatchers.Default) {
                contractEngine.mintItemImageNft(
                    itemTitle = cleanTitle,
                    category = cleanCategory,
                    ownerAddress = if (isAnonymous) "dtra-pq1zk0000000000" else txAddr,
                    imagePath = sealedImg.internalPath,
                    imageSha3 = sealedImg.sha3Digest,
                    imageBytes = sealedImg.byteSize,
                    issuer = signerNode
                )
            }
            val sellerAlias = if (isAnonymous) {
                "Anonymous ZK Peer"
            } else {
                currentState.userDisplayName.ifBlank { currentState.userEmail.substringBefore('@') }
                    .ifBlank { "Merchant (${txAddr.take(10)})" }
            }
            val res = cloudRepository.createMarketplaceListingWithImageNft(
                title = cleanTitle,
                description = description.trim().ifBlank { "Verified $cleanCategory product held in tracking+feedback HTLC escrow ($COPYRIGHT_SAFETH_MINISTRIES)." },
                category = cleanCategory,
                priceMicroSafeth = microPrice,
                sellerName = sellerAlias,
                sellerAddress = if (isAnonymous) "dtra-pq1zk0000000000" else txAddr,
                sellerPgpKeyId = pgpKeyId,
                sealedImage = sealedImg,
                mintedNft = mintedNft,
                localValidators = localNodes,
                signerNodeId = signerNode.id,
                isAnonymous = isAnonymous
            )
            res.onSuccess { (item, nft, blk) ->
                val contractRouted = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = if (isAnonymous) ContractCallKind.CONFIDENTIAL_ZK_SETTLEMENT else ContractCallKind.MARKET_PRODUCT_LISTING,
                        caller = signerNode,
                        samplePayloadSha3 = nft.merkleRootSha3
                    )
                }
                val okMsg = if (isAnonymous) {
                    "Listed '${item.title}' anonymously on the shared Market (Round #${blk.consensusRound})."
                } else {
                    "Listed '${item.title}' on the shared Market with Product NFT ${nft.tokenId} (Round #${blk.consensusRound})."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = null,
                        contractState = contractRouted,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        marketListingCreatedCount = it.marketListingCreatedCount + 1,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = "$okMsg • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve."
                    )
                }
            }.onFailure { err ->
                val errMsg = "Listing failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = errMsg,
                        marketFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun removeMarketplaceListing(itemId: String) {
        val item = _uiState.value.marketplaceItems.find { it.id == itemId } ?: return
        if (item.sellerUid != _uiState.value.currentUid || item.status != com.example.dlt.ListingStatus.AVAILABLE) {
            val msg = "Only available listings created by your account can be removed."
            _uiState.update { it.copy(marketFeedbackMessage = msg, marketFeedbackIsError = true, statusMessage = msg) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val res = cloudRepository.deleteMarketplaceListing(itemId)
            res.onSuccess {
                val okMsg = "Removed '${item.title}' from the marketplace."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = "Remove failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = errMsg,
                        marketFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun buyWithBitcoinStyleEscrow(item: MarketplaceItem) {
        val state = _uiState.value
        if (item.sellerUid == state.currentUid) {
            val msg = "You listed this item on your own account. Switch to another peer account to buy it, or tap Remove Listing."
            _uiState.update { it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }
        if (item.status != com.example.dlt.ListingStatus.AVAILABLE) {
            val msg = "This item is already ${item.status.label}."
            _uiState.update { it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }
        val requiredUnits = item.priceMicroSafeth * 10L + DtraTransactionPolicy.TEAM_FEE_TEN_THOUSANDTHS
        if (requiredUnits > state.availableSafethTenThousandths) {
            val msg = "Insufficient SAFETH Cash (${state.availableSafethExactFormatted} available; includes ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve)."
            _uiState.update {
                it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true)
            }
            return
        }
        val pgpKey = state.userPgpKey ?: run {
            val msg = "PGP escrow approval key is still initializing. Please try again."
            _uiState.update { it.copy(statusMessage = msg, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            var currentState = _uiState.value
            var localNodes = currentState.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
            if (localNodes.count { it.isOnline } < DltConsensusEngine.BFT_MIN_QUORUM) {
                cloudRepository.ensureSharedNetworkInitialized()
                currentState = _uiState.value
                localNodes = currentState.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
            }
            val signerNode = selectMarketSigner(localNodes, currentState.selectedSignerNodeId)
            if (signerNode == null || localNodes.count { it.isOnline } < DltConsensusEngine.BFT_MIN_QUORUM) {
                val errMsg = "Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online local validator nodes to lock escrow."
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = errMsg, marketFeedbackMessage = errMsg, marketFeedbackIsError = true)
                }
                return@launch
            }
            val txAddr = currentState.activeRandomDtraAddress
            val t0 = System.nanoTime()
            val res = cloudRepository.buyItemWithEscrow(
                item = item,
                buyerAddress = txAddr,
                buyerPgpKey = pgpKey,
                localValidators = localNodes,
                signerNodeId = signerNode.id,
                txAddress = txAddr
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            res.onSuccess { (escrow, _) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = ContractCallKind.ESCROW_TRACKING_FEEDBACK_RELEASE,
                        caller = signerNode,
                        samplePayloadSha3 = escrow.htlcHashLockSha3
                    )
                }
                val okMsg = "Escrow ${escrow.id} locked via DtraEscrowFeedbackV1 in ${"%.1f".format(elapsedMs)} ms."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        marketEscrowCreatedCount = it.marketEscrowCreatedCount + 1,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = "$okMsg • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve."
                    )
                }
            }.onFailure { err ->
                val errMsg = "Purchase failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = errMsg, marketFeedbackMessage = errMsg, marketFeedbackIsError = true)
                }
            }
        }
    }

    fun updateEscrowTrackingDelivered(
        escrowId: String,
        carrier: String,
        trackingNumber: String,
        isDelivered: Boolean
    ) {
        val state = _uiState.value
        val escrow = state.escrows.find { it.id == escrowId } ?: return
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: run {
            val errMsg = "Local validator nodes are still syncing. Please retry."
            _uiState.update { it.copy(statusMessage = errMsg, marketFeedbackMessage = errMsg, marketFeedbackIsError = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val res = cloudRepository.updateEscrowTrackingDelivered(
                escrow = escrow,
                carrier = carrier,
                trackingNumber = trackingNumber,
                isDelivered = isDelivered,
                localValidators = localNodes,
                signerNodeId = signerNode.id
            )
            res.onSuccess { (updated, _) ->
                val okMsg = if (isDelivered) {
                    "Tracking ${updated.trackingCarrier} #${updated.trackingNumber} DELIVERED — Buyer can now leave feedback to release escrow."
                } else {
                    "Tracking ${updated.trackingCarrier} #${updated.trackingNumber} synced (In Transit — Escrow remains On Hold)."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = extractFriendlyFirestoreMessage(err)
                _uiState.update {
                    it.copy(isBusy = false, marketFeedbackMessage = errMsg, marketFeedbackIsError = true, statusMessage = errMsg)
                }
            }
        }
    }

    fun markEscrowDelivered(escrowId: String) {
        val escrow = _uiState.value.escrows.find { it.id == escrowId } ?: return
        updateEscrowTrackingDelivered(
            escrowId = escrowId,
            carrier = escrow.trackingCarrier.ifBlank { "DTRA-Express" },
            trackingNumber = escrow.trackingNumber.ifBlank { "1Z${escrowId.takeLast(8).uppercase()}" },
            isDelivered = true
        )
    }

    fun submitEscrowFeedback(
        escrowId: String,
        isPositive: Boolean,
        stars: Int,
        comment: String
    ) {
        val state = _uiState.value
        val escrow = state.escrows.find { it.id == escrowId } ?: return
        val pgpKey = state.userPgpKey ?: return
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: run {
            val errMsg = "Local validator nodes are still syncing. Please retry."
            _uiState.update { it.copy(statusMessage = errMsg, marketFeedbackMessage = errMsg, marketFeedbackIsError = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val res = cloudRepository.submitFeedbackAndSettleEscrow(
                escrow = escrow,
                isPositive = isPositive,
                stars = stars,
                comment = comment,
                buyerPgpKey = pgpKey,
                localValidators = localNodes,
                signerNodeId = signerNode.id
            )
            res.onSuccess { (settled, _) ->
                if (isPositive) {
                    val updatedContract = withContext(Dispatchers.Default) {
                        contractEngine.executeContractCall(
                            kind = ContractCallKind.ESCROW_TRACKING_FEEDBACK_RELEASE,
                            caller = signerNode,
                            samplePayloadSha3 = settled.htlcHashLockSha3
                        )
                    }
                    val okMsg = "Positive feedback ($stars★) + PGP ${settled.buyerPgpKeyId} released ${formatSafeth(settled.amountMicroSafeth)} & claimed Product NFT ${settled.nftTokenId}!"
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            contractState = updatedContract,
                            activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                            knownWalletAddresses = knownWalletAddressesFlow.value,
                            marketFeedbackMessage = okMsg,
                            marketFeedbackIsError = false,
                            statusMessage = "$okMsg • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve."
                        )
                    }
                } else {
                    val holdMsg = "Negative feedback ($stars★) recorded — Escrow kept ON HOLD in Disputed state."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            marketFeedbackMessage = holdMsg,
                            marketFeedbackIsError = false,
                            statusMessage = holdMsg
                        )
                    }
                }
            }.onFailure { err ->
                val errMsg = extractFriendlyFirestoreMessage(err)
                _uiState.update {
                    it.copy(isBusy = false, marketFeedbackMessage = errMsg, marketFeedbackIsError = true, statusMessage = errMsg)
                }
            }
        }
    }

    fun approveAndReleaseEscrowWithPgp(escrowId: String) {
        submitEscrowFeedback(
            escrowId = escrowId,
            isPositive = true,
            stars = 5,
            comment = "Delivered & verified positive ($COPYRIGHT_SAFETH_MINISTRIES)"
        )
    }

    fun refundEscrow(escrowId: String) {
        val state = _uiState.value
        val escrow = state.escrows.find { it.id == escrowId } ?: return
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: run {
            val errMsg = "Local validator nodes are still syncing. Please retry."
            _uiState.update { it.copy(statusMessage = errMsg, marketFeedbackMessage = errMsg, marketFeedbackIsError = true) }
            return
        }

        val txAddr = state.activeRandomDtraAddress
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val res = cloudRepository.refundEscrow(escrow, localNodes, signerNode.id, txAddr)
            res.onSuccess { (refunded, _) ->
                val okMsg = "Escrow ${refunded.id} refunded ${formatSafeth(refunded.amountMicroSafeth)} to Buyer."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = "$okMsg • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve."
                    )
                }
            }.onFailure { err ->
                val errMsg = extractFriendlyFirestoreMessage(err)
                _uiState.update {
                    it.copy(isBusy = false, marketFeedbackMessage = errMsg, marketFeedbackIsError = true, statusMessage = errMsg)
                }
            }
        }
    }

    fun sealPendingRound() {
        _uiState.update {
            it.copy(statusMessage = "All transactions settle instantaneously via DAG-style virtual voting across peers.")
        }
    }

    fun toggleNodeOnline(nodeId: String) {
        val node = _uiState.value.validators.find { it.id == nodeId } ?: return
        if (!node.isLocalDeviceNode) {
            _uiState.update {
                it.copy(statusMessage = "Remote peer nodes are managed by their owner device (${node.ownerLabel}).")
            }
            return
        }
        viewModelScope.launch {
            val res = cloudRepository.toggleNodeOnline(nodeId, node.isOnline)
            res.onFailure { err ->
                _uiState.update { it.copy(statusMessage = extractFriendlyFirestoreMessage(err)) }
            }
        }
    }

    fun rotateNodeKemKey(nodeId: String) {
        val node = _uiState.value.validators.find { it.id == nodeId } ?: return
        if (!node.isLocalDeviceNode) {
            _uiState.update {
                it.copy(statusMessage = "You can only rotate ML-KEM-768 keys on your own device's 4 nodes.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = cloudRepository.rotateNodeKemKey(nodeId)
            res.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Rotated & synced ML-KEM-768 transport key for ${updated.name} (${updated.kemFingerprint.take(12)}...)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun runKemHandshakeTest(sender: ValidatorNode, receiver: ValidatorNode) {
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isBusy = true) }
            val localReceiver = _uiState.value.validators.firstOrNull {
                it.isLocalDeviceNode && it.kemPrivateKeyBase64.isNotBlank() && it.id != sender.id
            } ?: receiver
            val res = DltConsensusEngine.performKemHandshakeTest(sender, localReceiver)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    kemHandshakeResult = res,
                    statusMessage = "ML-KEM-768 gossip tunnel ${sender.name} -> ${localReceiver.name} verified in ${"%.2f".format(res.durationMs)} ms."
                )
            }
        }
    }

    fun encryptBuyerPackage(pkg: BuyerDatasetPackage) {
        val state = _uiState.value
        val buyerKeyHolder = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline }
            ?: state.validators.firstOrNull { it.isLocalDeviceNode }
            ?: return
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isBusy = true) }
            val result = DltConsensusEngine.encryptBuyerBundle(pkg, state.blocks, buyerKeyHolder)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastBuyerBundleResult = result,
                    statusMessage = "Encrypted ${pkg.platform.displayName} buyer bundle (${pkg.totalRows} rows) with ML-KEM-768 + AES-256-GCM."
                )
            }
        }
    }

    fun launchAllSmartContracts() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    contractDeployMessage = "Deploying 5 encrypted smart contracts onto DTRA-DAG…",
                    contractDeployIsError = false
                )
            }
            var localNodes = _uiState.value.validators.filter { it.isLocalDeviceNode }
            if (localNodes.size < DltConsensusEngine.BFT_MIN_QUORUM) {
                val initRes = cloudRepository.ensureSharedNetworkInitialized()
                if (initRes.isFailure) {
                    val errText = initRes.exceptionOrNull()?.let(::extractFriendlyFirestoreMessage)
                        ?: "Could not initialize validator nodes for contract deployment."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = errText,
                            contractDeployMessage = errText,
                            contractDeployIsError = true
                        )
                    }
                    return@launch
                }
                localNodes = _uiState.value.validators.filter { it.isLocalDeviceNode }
            }
            if (localNodes.isEmpty()) {
                val msg = "No local validator nodes are ready yet. Wait a second for sync and tap Deploy again."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = msg,
                        contractDeployMessage = msg,
                        contractDeployIsError = true
                    )
                }
                return@launch
            }
            val onlineCount = localNodes.count { it.isOnline }
            if (onlineCount < DltConsensusEngine.BFT_MIN_QUORUM) {
                val msg = "Contract deploy needs at least ${DltConsensusEngine.BFT_MIN_QUORUM} online local validators (currently $onlineCount/${localNodes.size}). Turn nodes online in Audit → Nodes."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = msg,
                        contractDeployMessage = msg,
                        contractDeployIsError = true
                    )
                }
                return@launch
            }
            val caller = localNodes.find { it.id == _uiState.value.selectedSignerNodeId } ?: localNodes.first()
            val res = cloudRepository.launchSmartContractsSuite(localNodes, caller.id)
            res.onSuccess { round ->
                val updated = withContext(Dispatchers.Default) {
                    contractEngine.launchAllContractsOnDlt(caller, round.consensusRound)
                }
                val okMsg = "5/5 Encrypted Smart Contracts deployed live on DAG Round #${round.consensusRound} (Market, Escrow, CSV Swap, Wallet Vault, ZK Privacy)."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updated,
                        statusMessage = okMsg,
                        contractDeployMessage = okMsg,
                        contractDeployIsError = false
                    )
                }
            }.onFailure { err ->
                val errMsg = "Contract deploy failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = errMsg,
                        contractDeployMessage = errMsg,
                        contractDeployIsError = true
                    )
                }
            }
        }
    }

    fun deployCustomEncryptedContract(name: String, addressSuffix: String, purpose: String) {
        val state = _uiState.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        val cleanName = name.trim().ifBlank { "DtraCustomContractV1" }
        val cleanSuffix = addressSuffix.trim().uppercase().filter { it.isLetterOrDigit() }.ifBlank { "CUSTOM" }
        val fullAddr = "0.0.1464649-$cleanSuffix"
        val cleanPurpose = purpose.trim().ifBlank { "Encrypted post-quantum smart contract on DTRA-DLT ($COPYRIGHT_SAFETH_MINISTRIES)" }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = cloudRepository.deployCustomSmartContract(
                contractName = cleanName,
                contractAddress = fullAddr,
                purpose = cleanPurpose,
                localValidators = localNodes,
                signerNodeId = caller.id
            )
            res.onSuccess { round ->
                val (updated, newContract) = withContext(Dispatchers.Default) {
                    contractEngine.deployCustomEncryptedContract(
                        name = cleanName,
                        addressSuffix = cleanSuffix,
                        purpose = cleanPurpose,
                        category = "Custom",
                        caller = caller,
                        roundNumber = round.consensusRound
                    )
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updated,
                        statusMessage = "Deployed encrypted contract '${newContract.contractName}' (${newContract.contractAddress}) on Round #${round.consensusRound} (ML-KEM-768 envelope verified)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun testEncryptedContractExecution(contractAddress: String) {
        val state = _uiState.value
        val caller = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline }
            ?: state.validators.firstOrNull { it.isLocalDeviceNode }
            ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val updated = contractEngine.executeEncryptedContractCall(
                contractAddress = contractAddress,
                caller = caller,
                operationName = "Zero-Knowledge Blind State Evaluation"
            )
            val latest = updated.executionLog.firstOrNull()
            _uiState.update {
                it.copy(
                    contractState = updated,
                    statusMessage = latest?.adaptiveAdjustment ?: "Encrypted contract state transition verified via ML-KEM-768."
                )
            }
        }
    }

    fun executeSmartContractCall(kind: ContractCallKind) {
        val state = _uiState.value
        val caller = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline }
            ?: state.validators.firstOrNull { it.isLocalDeviceNode }
            ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val updated = contractEngine.executeContractCall(kind, caller)
            val latest = updated.executionLog.firstOrNull()
            _uiState.update {
                it.copy(
                    contractState = updated,
                    statusMessage = if (latest?.allowed == true) {
                        "DTRA-SC contract verified (${latest.gasUsed} gas) • $COPYRIGHT_SAFETH_MINISTRIES."
                    } else {
                        "Threat Blocked: ${latest?.callKind?.displayName} — defense rules adapted."
                    }
                )
            }
        }
    }

    fun mintProductNft(category: String, productTitle: String) {
        val state = _uiState.value
        val issuer = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline }
            ?: state.validators.firstOrNull { it.isLocalDeviceNode }
            ?: return
        val latestMerkle = state.blocks.firstOrNull()?.merkleRoot
            ?: QuantumCryptoEngine.sha3_256Hex("DTRA_PROD_ROOT")
        val cleanCategory = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
        val cleanTitle = productTitle.trim().ifBlank { "$cleanCategory Product Edition" }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val (updated, nft) = withContext(Dispatchers.Default) {
                contractEngine.mintProductNftFromDapp(
                    category = cleanCategory,
                    productTitle = cleanTitle,
                    ownerAddress = state.walletAddress,
                    merkleRootSha3 = QuantumCryptoEngine.sha3_256Hex("$latestMerkle|$cleanTitle|${System.currentTimeMillis()}"),
                    issuer = issuer
                )
            }
            val res = cloudRepository.upsertSharedNft(nft)
            res.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updated,
                        statusMessage = "Minted Product NFT ${nft.tokenId} ($cleanCategory: ${nft.title}) • $COPYRIGHT_SAFETH_MINISTRIES."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun issueDappProvenanceCertificate(platform: DataSourcePlatform) {
        val cat = when (platform) {
            DataSourcePlatform.AMAZON -> ProductCategory.BOOKS.displayName
            DataSourcePlatform.EBAY -> ProductCategory.COLLECTIBLES.displayName
            DataSourcePlatform.TEMU -> ProductCategory.ELECTRONICS.displayName
            DataSourcePlatform.FACEBOOK -> ProductCategory.GAMES.displayName
            DataSourcePlatform.SYSTEM -> ProductCategory.TVS.displayName
        }
        mintProductNft(cat, "$cat Verified Product NFT")
    }

    fun transferDatasetNft(tokenId: String, recipientAddress: String) {
        val state = _uiState.value
        if (recipientAddress.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Enter a valid recipient dtra-pq1... address.") }
            return
        }
        val signer = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline }
            ?: state.validators.firstOrNull { it.isLocalDeviceNode }
            ?: return
        viewModelScope.launch {
            val (updated, transferred) = withContext(Dispatchers.Default) {
                contractEngine.transferDatasetNft(
                    tokenId = tokenId,
                    recipientAddress = recipientAddress,
                    signer = signer
                )
            }
            if (transferred != null) {
                val res = cloudRepository.upsertSharedNft(transferred)
                res.onSuccess {
                    _uiState.update {
                        it.copy(
                            contractState = updated,
                            statusMessage = "Transferred & synced ${transferred.tokenId} to ${transferred.ownerAddress}."
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { it.copy(statusMessage = extractFriendlyFirestoreMessage(err)) }
                }
            } else {
                _uiState.update { it.copy(statusMessage = "NFT $tokenId not found.") }
            }
        }
    }

    fun resetContractBaseline() {
        val updated = contractEngine.resetAdaptiveBaseline()
        _uiState.update {
            it.copy(
                contractState = updated,
                statusMessage = "Adaptive contract defense thresholds recalibrated to nominal baseline."
            )
        }
    }

    fun verifyRecordMerkleProof(block: LedgerBlock, record: LedgerRecord) {
        viewModelScope.launch(Dispatchers.Default) {
            val sorted = block.records.sortedBy { it.merkleIndex }
            val leaves = sorted.map { it.payloadSha3 }
            val idx = sorted.indexOfFirst { it.id == record.id }
            val proof = if (idx >= 0) MerkleTree.generateProof(leaves, idx) else null
            if (proof != null) {
                _uiState.update { it.copy(activeMerkleVerification = record to proof) }
            }
        }
    }

    fun dismissMerkleProof() {
        _uiState.update { it.copy(activeMerkleVerification = null) }
    }

    fun runFullChainAudit() {
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.Default) {
            val report = DltConsensusEngine.auditChain(state.blocks, state.validators)
            _uiState.update {
                it.copy(
                    auditReport = report,
                    statusMessage = report.summaryMessage
                )
            }
        }
    }

    fun injectTamper(recordId: String) {
        localTamperedRecords.update { it + recordId }
        _uiState.update {
            it.copy(statusMessage = "Simulated local cache tampering — SHA3 Merkle & ML-DSA audit alerted!")
        }
    }

    fun restoreRecord(recordId: String) {
        localTamperedRecords.update { it - recordId }
        _uiState.update {
            it.copy(statusMessage = "Restored verified record state from shared DLT.")
        }
    }

    fun resetChainToGenesis() {
        localTamperedRecords.value = emptySet()
        _uiState.update {
            it.copy(statusMessage = "Local audit simulation cleared; synced to shared DTRA-DLT network.")
        }
    }

    fun runPqcBenchmarks() {
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isBenchmarkRunning = true) }
            val results = QuantumCryptoEngine.runDeviceBenchmarks()
            _uiState.update {
                it.copy(
                    isBenchmarkRunning = false,
                    benchmarks = results,
                    statusMessage = "Completed on-device PQC benchmark suite (${results.size} algorithms)."
                )
            }
        }
    }

    fun buildExportSnapshotJson(): String {
        val state = _uiState.value
        return DltConsensusEngine.exportLedgerSnapshotJson(state.blocks, state.validators)
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun dismissDepositAlert() {
        _uiState.update { it.copy(activeDepositAlert = null) }
    }

    private fun isCynthiaPustelakIdentity(displayName: String, email: String): Boolean {
        val cleanName = displayName.trim().lowercase(Locale.US)
        val cleanEmail = email.trim().lowercase(Locale.US)
        return cleanName.contains("pustelak") ||
            cleanEmail.contains("pustelak") ||
            (cleanName.contains("cynthia") && !DtraTokenRegistry.isAuthorizedMinter(email))
    }

    private fun loadOrInitActiveRandomAddress(): String {
        val saved = walletAddrPrefs.getString(KEY_ACTIVE_RANDOM_ADDRESS, null)
            ?.trim()
            ?.takeIf { DtraTransactionPolicy.isValidDtraAddress(it) }
        if (saved != null) return saved
        val fresh = DtraTransactionPolicy.generateRandomDtraAddress()
        walletAddrPrefs.edit().putString(KEY_ACTIVE_RANDOM_ADDRESS, fresh).apply()
        return fresh
    }

    private fun loadAndEnsureKnownAddresses(): Set<String> {
        val set = mutableSetOf<String>()
        walletAddrPrefs.getStringSet(KEY_KNOWN_RANDOM_ADDRESSES, emptySet())
            ?.forEach { addr ->
                val clean = addr.trim().lowercase(Locale.US)
                if (clean.isNotEmpty()) set.add(clean)
            }
        walletAddrPrefs.getString(KEY_MAIN_ADDRESS, null)
            ?.trim()
            ?.lowercase(Locale.US)
            ?.takeIf { it.isNotEmpty() }
            ?.let(set::add)
        activeRandomAddressFlow.value
            .trim()
            .lowercase(Locale.US)
            .takeIf { it.isNotEmpty() }
            ?.let(set::add)
        if (isCynthiaPustelakIdentity(userDisplayName, userEmail)) {
            set.add(RECOVERED_CYNTHIA_TX_ADDRESS)
        }
        walletAddrPrefs.edit().putStringSet(KEY_KNOWN_RANDOM_ADDRESSES, set).apply()
        return set
    }

    private fun rememberKnownAddresses(vararg addresses: String) {
        val normalizedIncoming = addresses
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
        if (normalizedIncoming.isEmpty()) return
        val existing = knownWalletAddressesFlow.value
        if (normalizedIncoming.all { it in existing }) return
        val updated = existing + normalizedIncoming
        walletAddrPrefs.edit().putStringSet(KEY_KNOWN_RANDOM_ADDRESSES, updated).apply()
        knownWalletAddressesFlow.value = updated
    }

    private fun harvestOwnedAddresses(
        cloudWallet: CloudUserWallet?,
        effectiveMainAddr: String,
        blocks: List<LedgerBlock>,
        myOwnedNodeIds: Set<String>,
        peerWallets: List<PeerWalletSummary>
    ): Set<String> = buildSet {
        if (effectiveMainAddr.isNotBlank()) add(effectiveMainAddr.trim().lowercase(Locale.US))
        cloudWallet?.knownAddresses?.forEach { addr ->
            val clean = addr.trim().lowercase(Locale.US)
            if (clean.startsWith("dtra-pq1")) add(clean)
        }
        peerWallets.find { it.userId == currentUid }?.walletAddress
            ?.trim()
            ?.lowercase(Locale.US)
            ?.takeIf { it.startsWith("dtra-pq1") }
            ?.let(::add)

        if (myOwnedNodeIds.isNotEmpty()) {
            for (block in blocks) {
                for (rec in block.records) {
                    if (rec.isTampered || rec.signerNodeId !in myOwnedNodeIds) continue
                    DtraTransactionPolicy.parseTxAddress(rec)
                        ?.trim()
                        ?.lowercase(Locale.US)
                        ?.takeIf { it.startsWith("dtra-pq1") }
                        ?.let(::add)
                    if (rec.recordType == RecordType.TOKEN_TRANSFER) {
                        DtraTokenRegistry.parsePayloadField(rec.payload, "from")
                            ?.trim()
                            ?.lowercase(Locale.US)
                            ?.takeIf { it.startsWith("dtra-pq1") }
                            ?.let(::add)
                    }
                }
            }
        }
    }

    private fun rotateAndPersistRandomAddress(
        currentActive: String = activeRandomAddressFlow.value
    ): String {
        val next = DtraTransactionPolicy.generateRandomDtraAddress()
        val updatedSet = buildSet {
            addAll(knownWalletAddressesFlow.value)
            currentActive.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            next.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
        }
        walletAddrPrefs.edit()
            .putString(KEY_ACTIVE_RANDOM_ADDRESS, next)
            .putStringSet(KEY_KNOWN_RANDOM_ADDRESSES, updatedSet)
            .apply()
        activeRandomAddressFlow.value = next
        knownWalletAddressesFlow.value = updatedSet
        if (updatedSet != lastSyncedCloudAddresses) {
            lastSyncedCloudAddresses = updatedSet
            viewModelScope.launch {
                cloudRepository.syncKnownWalletAddresses(updatedSet)
            }
        }
        return next
    }

    private fun collectAdminWalletAddresses(
        validators: List<ValidatorNode>,
        blocks: List<LedgerBlock>,
        peerWallets: List<PeerWalletSummary>,
        cloudWalletAddr: String,
        activeRandomAddr: String,
        knownWalletAddresses: Set<String> = emptySet()
    ): Set<String> {
        val adminUids = buildSet {
            if (DtraTokenRegistry.isAuthorizedMinter(userEmail) && currentUid.isNotBlank()) {
                add(currentUid)
            }
            val signerToOwner = validators.associate { it.id to it.ownerUid }
            for (blk in blocks) {
                for (rec in blk.records) {
                    if (!rec.isTampered && rec.recordType in setOf(
                            RecordType.TOKEN_LAUNCH,
                            RecordType.TOKEN_MINT,
                            RecordType.TREASURY_SEND
                        )
                    ) {
                        signerToOwner[rec.signerNodeId]?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
        }
        return buildSet {
            for (peer in peerWallets) {
                if (peer.userId in adminUids && peer.walletAddress.isNotBlank()) {
                    add(peer.walletAddress.trim())
                }
            }
            if (DtraTokenRegistry.isAuthorizedMinter(userEmail)) {
                if (cloudWalletAddr.isNotBlank()) add(cloudWalletAddr.trim())
                if (activeRandomAddr.isNotBlank()) add(activeRandomAddr.trim())
                knownWalletAddresses.forEach { addr ->
                    val clean = addr.trim()
                    if (clean.isNotEmpty()) add(clean)
                }
            }
        }
    }

    private fun detectAndPersistNewDeposits(
        blocks: List<LedgerBlock>,
        normalizedTargets: Set<String>,
        myNodeIds: Set<String>,
        isAdmin: Boolean
    ): DepositAlert? {
        if (normalizedTargets.isEmpty()) return null
        val baselineDone = depositPrefs.getBoolean("baseline_initialized", false)
        val storedIds = depositPrefs.getStringSet("seen_deposit_ids", emptySet())?.toMutableSet()
            ?: mutableSetOf()
        val matchingAlerts = mutableListOf<DepositAlert>()

        for (block in blocks.sortedBy { it.index }) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered || rec.id in storedIds) continue
                val toAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US)
                    ?: continue
                if (toAddr !in normalizedTargets) continue
                val fromAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "from")?.trim()?.lowercase(Locale.US)
                if (fromAddr != null && fromAddr in normalizedTargets) continue

                when (rec.recordType) {
                    RecordType.TREASURY_SEND -> {
                        if (isAdmin && rec.signerNodeId in myNodeIds) continue
                        val symbol = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US)
                            ?: DtraTokenRegistry.SAFETH_CASH.symbol
                        val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?: continue
                        if (amount > BigInteger.ZERO) {
                            storedIds.add(rec.id)
                            matchingAlerts.add(
                                DepositAlert(
                                    id = rec.id,
                                    symbol = symbol,
                                    amountFormatted = DtraTokenRegistry.formatWholeUnits(amount),
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis
                                )
                            )
                        }
                    }
                    RecordType.TOKEN_TRANSFER -> {
                        val symbol = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US)
                            ?: DtraTokenRegistry.SAFETH_CASH.symbol
                        val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?: continue
                        if (amount > BigInteger.ZERO) {
                            storedIds.add(rec.id)
                            matchingAlerts.add(
                                DepositAlert(
                                    id = rec.id,
                                    symbol = symbol,
                                    amountFormatted = DtraTokenRegistry.formatWholeUnits(amount),
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis
                                )
                            )
                        }
                    }
                    RecordType.SAFETH_TRANSFER -> {
                        if (rec.signerNodeId in myNodeIds) continue
                        val micro = rec.contributionCredits
                        if (micro > 0L) {
                            storedIds.add(rec.id)
                            val formatted = String.format(Locale.US, "%.3f", micro / 1000.0)
                            matchingAlerts.add(
                                DepositAlert(
                                    id = rec.id,
                                    symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
                                    amountFormatted = formatted,
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis
                                )
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        if (!baselineDone) {
            depositPrefs.edit()
                .putBoolean("baseline_initialized", true)
                .putStringSet("seen_deposit_ids", storedIds)
                .apply()
            val recentCutoffMs = System.currentTimeMillis() - 10 * 60_000L
            return matchingAlerts.lastOrNull { it.timestampMillis >= recentCutoffMs }
        }

        if (matchingAlerts.isEmpty()) return null
        depositPrefs.edit()
            .putStringSet("seen_deposit_ids", storedIds)
            .apply()
        return matchingAlerts.lastOrNull()
    }

    fun launchNativeTokens() {
        val state = _uiState.value
        if (!state.isTokenAdmin) {
            _uiState.update {
                it.copy(statusMessage = "Only the Safeth Ministries treasury admin may launch native tokens.")
            }
            return
        }
        val toLaunch = state.nativeTokenStates.filter { !it.isLaunched }.map { it.spec }
        if (toLaunch.isEmpty()) {
            _uiState.update {
                it.copy(statusMessage = "All 3 native tokens (SFT 21M, DTRA 10M, Safeth Cash 3.14B unlimited) are already launched.")
            }
            return
        }
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = cloudRepository.launchNativeTokensSuite(
                tokensToLaunch = toLaunch,
                callerEmail = state.userEmail,
                localValidators = localNodes,
                signerNodeId = caller.id
            )
            res.onSuccess { round ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = ContractCallKind.WALLET_TOKEN_TRANSFER,
                        caller = caller
                    )
                }
                val summary = toLaunch.joinToString(", ") { "${it.displayName} (${it.symbol})" }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        statusMessage = "Launched on Round #${round.consensusRound}: $summary • SFT 21M fixed, DTRA 10M fixed, Safeth Cash 3.14B unlimited."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun mintAdditionalSafethCash(rawAmountText: String, memo: String) {
        val state = _uiState.value
        val validation = DtraTokenRegistry.validateMintRequest(
            symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
            rawAmountText = rawAmountText,
            currentStates = state.nativeTokenStates,
            callerEmail = state.userEmail
        )
        if (validation is MintValidationResult.Rejected) {
            _uiState.update { it.copy(statusMessage = validation.reason) }
            return
        }
        val allowed = validation as MintValidationResult.Allowed
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        val txAddr = state.activeRandomDtraAddress
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = cloudRepository.mintSafethCashSupply(
                spec = allowed.spec,
                mintAmount = allowed.mintAmount,
                newTotalSupply = allowed.newTotalSupply,
                memo = memo,
                callerEmail = state.userEmail,
                localValidators = localNodes,
                signerNodeId = caller.id,
                txAddress = txAddr
            )
            res.onSuccess { round ->
                val deltaStr = DtraTokenRegistry.formatWholeUnits(allowed.mintAmount)
                val totalStr = DtraTokenRegistry.formatWholeUnits(allowed.newTotalSupply)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        statusMessage = "Minted +$deltaStr Safeth Cash on Round #${round.consensusRound} (Total: $totalStr • Unlimited) • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = extractFriendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun sendFromAdminTreasuryControlWallet(
        symbol: String,
        rawAmountText: String,
        recipientAddress: String,
        paymentRef: String,
        memo: String,
        executeZkPrivacy: Boolean = false
    ) {
        val state = _uiState.value
        val adminWalletAddresses = collectAdminWalletAddresses(
            validators = state.validators,
            blocks = state.blocks,
            peerWallets = state.peerWallets,
            cloudWalletAddr = state.cloudWalletAddress,
            activeRandomAddr = state.activeRandomDtraAddress,
            knownWalletAddresses = state.knownWalletAddresses
        )
        val validation = DtraTokenRegistry.validateTreasurySendRequest(
            symbol = symbol,
            rawAmountText = rawAmountText,
            recipientAddress = recipientAddress,
            currentStates = state.nativeTokenStates,
            callerEmail = state.userEmail,
            adminWalletAddresses = adminWalletAddresses
        )
        if (validation is TreasurySendValidationResult.Rejected) {
            _uiState.update {
                it.copy(
                    statusMessage = validation.reason,
                    walletSendMessage = validation.reason,
                    walletSendIsError = true
                )
            }
            return
        }
        val allowed = validation as TreasurySendValidationResult.Allowed
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: run {
            val msg = "Local validator nodes are still syncing. Please wait a moment and try again."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val txAddr = state.activeRandomDtraAddress
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, walletSendMessage = null, walletSendIsError = false) }
            val res = cloudRepository.sendFromTreasuryControlWallet(
                spec = allowed.spec,
                amount = allowed.amount,
                recipientAddress = allowed.recipientAddress,
                paymentRef = paymentRef,
                memo = memo,
                callerEmail = state.userEmail,
                localValidators = localNodes,
                signerNodeId = caller.id,
                txAddress = txAddr
            )
            res.onSuccess { round ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = if (executeZkPrivacy) ContractCallKind.CONFIDENTIAL_ZK_SETTLEMENT else ContractCallKind.WALLET_TOKEN_TRANSFER,
                        caller = caller,
                        samplePayloadSha3 = round.blockHash
                    )
                }
                val sentStr = DtraTokenRegistry.formatWholeUnits(allowed.amount)
                val remainStr = DtraTokenRegistry.formatWholeUnits(allowed.remainingTreasuryBalance)
                val prefix = if (executeZkPrivacy) "ZK-shielded send:" else "Sent"
                val okMsg = "$prefix $sentStr ${allowed.spec.symbol} to ${allowed.recipientAddress.take(18)}… (Round #${round.consensusRound} • Remaining: $remainStr ${allowed.spec.symbol})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        statusMessage = "$okMsg • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve.",
                        walletSendMessage = okMsg,
                        walletSendIsError = false
                    )
                }
            }.onFailure { err ->
                val errMsg = "Send failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = errMsg,
                        walletSendMessage = errMsg,
                        walletSendIsError = true
                    )
                }
            }
        }
    }

    fun sendPeerTokens(
        symbol: String,
        rawAmountText: String,
        recipientAddress: String,
        memo: String,
        executeZkPrivacy: Boolean = false
    ) {
        val state = _uiState.value
        val permanentAddr = state.walletAddress
        val requestedWhole = DtraTokenRegistry.parseWholeOrZeroDecimalAmount(rawAmountText)
        val cleanSymbol = symbol.trim().uppercase(Locale.US)
        val spec = DtraTokenRegistry.findBySymbol(cleanSymbol) ?: run {
            val msg = "Unknown token symbol '$symbol'."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val cleanRecipient = recipientAddress.trim()
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanRecipient)) {
            val msg = "Enter a valid recipient DTRA address starting with dtra-pq1..."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val candidateAddresses = buildList {
            if (permanentAddr.isNotBlank()) add(permanentAddr)
            if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
            addAll(state.knownWalletAddresses)
        }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.US) }

        if (candidateAddresses.any { it.equals(cleanRecipient, ignoreCase = true) }) {
            val msg = "Cannot send to your own wallet address."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        if (requestedWhole == null) {
            val msg = "Enter a positive whole number amount to send."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }

        val addressBalances = candidateAddresses.map { addr ->
            val bal = DtraTokenRegistry.deriveReceivedTokenBalances(state.blocks, setOf(addr))[cleanSymbol]
                ?: BigInteger.ZERO
            addr to bal
        }.filter { it.second > BigInteger.ZERO }

        val totalAvailable = DtraTokenRegistry.deriveReceivedTokenBalances(
            state.blocks,
            candidateAddresses.toSet()
        )[cleanSymbol] ?: BigInteger.ZERO

        if (requestedWhole > totalAvailable || addressBalances.isEmpty()) {
            val msg = "Insufficient ${spec.symbol} balance (${DtraTokenRegistry.formatWholeUnits(totalAvailable)} available)."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }

        // Prefer single source if one address holds enough; otherwise assemble multi-source legs in one DAG round.
        val singleSource = addressBalances.firstOrNull { (_, bal) -> bal >= requestedWhole }
        val transferLegs: List<Pair<String, BigInteger>> = if (singleSource != null) {
            listOf(singleSource.first to requestedWhole)
        } else {
            val legs = mutableListOf<Pair<String, BigInteger>>()
            var remainingToCover: BigInteger = requestedWhole
            for ((addr, bal) in addressBalances.sortedByDescending { it.second }) {
                if (remainingToCover <= BigInteger.ZERO) break
                val takeAmt = bal.min(remainingToCover)
                if (takeAmt > BigInteger.ZERO) {
                    legs.add(addr to takeAmt)
                    remainingToCover = remainingToCover.subtract(takeAmt)
                }
            }
            legs
        }

        val primaryFrom = transferLegs.firstOrNull()?.first ?: permanentAddr
        val validation = DtraTokenRegistry.validatePeerTokenTransferRequest(
            symbol = cleanSymbol,
            rawAmountText = transferLegs.firstOrNull()?.second?.toString() ?: requestedWhole.toString(),
            fromAddress = primaryFrom,
            recipientAddress = cleanRecipient,
            ownedBalances = mapOf(cleanSymbol to (transferLegs.firstOrNull()?.second ?: BigInteger.ZERO))
        )
        if (validation is PeerTokenSendValidationResult.Rejected) {
            _uiState.update {
                it.copy(
                    statusMessage = validation.reason,
                    walletSendMessage = validation.reason,
                    walletSendIsError = true
                )
            }
            return
        }
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: run {
            val msg = "Local validator nodes are still syncing. Please wait a moment and try again."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val txAddr = state.activeRandomDtraAddress
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, walletSendMessage = null, walletSendIsError = false) }
            val res = cloudRepository.sendPeerTokensMultiSource(
                spec = spec,
                transferLegs = transferLegs,
                recipientAddress = cleanRecipient,
                memo = memo,
                localValidators = localNodes,
                signerNodeId = caller.id,
                txAddress = txAddr
            )
            res.onSuccess { round ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = if (executeZkPrivacy) ContractCallKind.CONFIDENTIAL_ZK_SETTLEMENT else ContractCallKind.WALLET_TOKEN_TRANSFER,
                        caller = caller,
                        samplePayloadSha3 = round.blockHash
                    )
                }
                val sentStr = DtraTokenRegistry.formatWholeUnits(requestedWhole)
                val totalRemain = totalAvailable.subtract(requestedWhole).coerceAtLeast(BigInteger.ZERO)
                val remainStr = DtraTokenRegistry.formatWholeUnits(totalRemain)
                val prefix = if (executeZkPrivacy) "ZK-shielded P2P send:" else "Sent"
                val okMsg = "$prefix $sentStr ${spec.symbol} to ${cleanRecipient.take(18)}… (Round #${round.consensusRound} • Remaining: $remainStr ${spec.symbol})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        statusMessage = "$okMsg • ${DtraTransactionPolicy.TEAM_FEE_LABEL} team reserve.",
                        walletSendMessage = okMsg,
                        walletSendIsError = false
                    )
                }
            }.onFailure { err ->
                val errMsg = "Send failed: ${extractFriendlyFirestoreMessage(err)}"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = errMsg,
                        walletSendMessage = errMsg,
                        walletSendIsError = true
                    )
                }
            }
        }
    }

    fun refreshPurchaseQuotes() {
        if (_uiState.value.isRefreshingPurchaseQuotes) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingPurchaseQuotes = true) }
            val quotes = TokenPurchaseManager.fetchLiveSpotQuotes()
            _uiState.update {
                it.copy(
                    isRefreshingPurchaseQuotes = false,
                    purchaseSpotQuotes = quotes
                )
            }
        }
    }

    fun generateNewPurchaseOrderId() {
        _uiState.update {
            it.copy(
                purchaseOrderId = TokenPurchaseManager.generateOrderId(),
                activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                knownWalletAddresses = knownWalletAddressesFlow.value,
                purchaseFeedbackMessage = null,
                purchaseFeedbackIsError = false
            )
        }
    }

    fun verifyOnChainTokenPurchase(order: TokenPurchaseOrder, rawTxInput: String) {
        if (_uiState.value.isVerifyingPurchaseTx) return
        val rail = order.paymentRail
        val normalizedCandidate = TokenPurchaseManager.normalizeTxId(rail, rawTxInput)
        if (normalizedCandidate == null) {
            _uiState.update {
                it.copy(
                    purchaseFeedbackMessage = when (rail) {
                        com.example.dlt.PaymentRail.BTC -> "Enter a valid 64-character hexadecimal Bitcoin transaction ID."
                        com.example.dlt.PaymentRail.ETH -> "Enter a valid Ethereum transaction hash starting with 0x (66 characters)."
                        com.example.dlt.PaymentRail.HBAR -> "Enter a valid Hedera transaction ID (e.g. 0.0.12345-1700000000-123456789)."
                        com.example.dlt.PaymentRail.CASH_APP -> "Cash App payments to \$Safeth are fulfilled manually once your note is confirmed."
                        com.example.dlt.PaymentRail.CARD -> "MoonPay card checkout is verified directly by the payment provider."
                    },
                    purchaseFeedbackIsError = true
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isVerifyingPurchaseTx = true,
                    purchaseFeedbackMessage = null,
                    purchaseFeedbackIsError = false
                )
            }
            val receiptKey = TokenPurchaseManager.receiptId(rail, normalizedCandidate)
            val existing = withContext(Dispatchers.IO) {
                localDao.getTokenPurchaseById(receiptKey)
            }
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        isVerifyingPurchaseTx = false,
                        purchaseFeedbackMessage = "This ${rail.ticker} transaction was already verified on this device (anti-replay protection).",
                        purchaseFeedbackIsError = true
                    )
                }
                return@launch
            }

            val config = _uiState.value.treasuryConfig
            val result = TokenPurchaseManager.verifyOnChainPayment(
                rail = rail,
                rawTxInput = rawTxInput,
                expectedOrderMemo = order.orderMemo,
                config = config
            )
            when (result) {
                is OnChainVerificationResult.Verified -> {
                    val entity = TokenPurchaseManager.toPurchaseEntity(
                        ownerUid = currentUid,
                        order = order,
                        verified = result,
                        spotQuotes = _uiState.value.purchaseSpotQuotes
                    )
                    val insertResult = withContext(Dispatchers.IO) {
                        runCatching { localDao.insertTokenPurchase(entity) }
                    }
                    if (insertResult.isFailure) {
                        _uiState.update {
                            it.copy(
                                isVerifyingPurchaseTx = false,
                                purchaseFeedbackMessage = "This transaction receipt is already recorded (duplicate blocked).",
                                purchaseFeedbackIsError = true
                            )
                        }
                    } else {
                        val memoNote = if (result.memoMatchedOrder) "" else " Memo did not match ${order.orderMemo}; flagged for review."
                        _uiState.update {
                            it.copy(
                                isVerifyingPurchaseTx = false,
                                purchaseOrderId = TokenPurchaseManager.generateOrderId(),
                                purchaseFeedbackMessage = "Verified ${result.nativeAmountPaidText} on ${rail.displayName} (${result.confirmations} conf). Receipt saved pending treasury DLT mint.$memoNote",
                                purchaseFeedbackIsError = false,
                                statusMessage = "Verified ${result.nativeAmountPaidText} payment on ${rail.displayName}."
                            )
                        }
                    }
                }
                is OnChainVerificationResult.PendingConfirmation -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingPurchaseTx = false,
                            purchaseFeedbackMessage = result.message,
                            purchaseFeedbackIsError = true
                        )
                    }
                }
                is OnChainVerificationResult.MismatchOrRejected -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingPurchaseTx = false,
                            purchaseFeedbackMessage = result.reason,
                            purchaseFeedbackIsError = true
                        )
                    }
                }
                is OnChainVerificationResult.ConfigurationMissing -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingPurchaseTx = false,
                            purchaseFeedbackMessage = result.message,
                            purchaseFeedbackIsError = true
                        )
                    }
                }
                is OnChainVerificationResult.InvalidInput -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingPurchaseTx = false,
                            purchaseFeedbackMessage = result.message,
                            purchaseFeedbackIsError = true
                        )
                    }
                }
                is OnChainVerificationResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingPurchaseTx = false,
                            purchaseFeedbackMessage = result.message,
                            purchaseFeedbackIsError = true
                        )
                    }
                }
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx) ?: "uploaded_export.csv"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "uploaded_export.csv"
    }

    companion object {
        private const val KEY_MAIN_ADDRESS = "main_wallet_address"
        private const val KEY_ACTIVE_RANDOM_ADDRESS = "active_random_address"
        private const val KEY_KNOWN_RANDOM_ADDRESSES = "known_random_addresses"
        private const val RECOVERED_CYNTHIA_TX_ADDRESS = "dtra-pq1cee9dd9738c24186"

        fun factory(
            application: Application,
            uid: String,
            displayName: String,
            email: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DltViewModel(
                    application = application,
                    currentUid = uid,
                    userDisplayName = displayName,
                    userEmail = email
                ) as T
            }
        }
    }
}
