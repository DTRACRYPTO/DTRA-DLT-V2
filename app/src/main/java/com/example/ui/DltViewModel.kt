package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.CashRegisterSoundPlayer
import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.EphemeralPlaintextBuffer
import com.example.crypto.ImageNftVault
import com.example.crypto.MerkleTree
import com.example.crypto.PgpMessageEngine
import com.example.crypto.PinVerificationOutcome
import com.example.crypto.PrivacyLockManager
import com.example.crypto.PrivacyLockStatus
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.dlt.BuyerDatasetPackage
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CustomTokenLaunchValidationResult
import com.example.dlt.CustomTokenMintValidationResult
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DexApiLiveSnapshot
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraDataNft
import com.example.dlt.DtraDemandRegime
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraPriceOracleState
import com.example.dlt.DtraSmartContractEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.MintValidationResult
import com.example.dlt.OnChainVerificationResult
import com.example.dlt.PeerTokenSendValidationResult
import com.example.dlt.PriceOracleApiFormatter
import com.example.dlt.PriceOracleApiServer
import com.example.dlt.ProductCategory
import com.example.dlt.RecordType
import com.example.dlt.TokenOracleQuote
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TreasuryPurchaseConfig
import com.example.dlt.TreasurySendValidationResult
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DexFillValidationResult
import com.example.dlt.contracts.DexOrderStatus
import com.example.dlt.contracts.DexOrderValidationResult
import com.example.dlt.contracts.DtraContractRegistry
import com.example.p2p.DecodedRecoveryPayload
import com.example.p2p.WalletRecoveryEngine
import com.example.dlt.contracts.DtraHashDeltaDex
import com.example.dlt.formatSafeth
import com.example.notifications.DepositAlert
import com.example.notifications.DepositNotificationHelper
import com.example.p2p.ChatWipeSignal
import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.OrbotHelper
import com.example.p2p.P2pIdentityManager
import com.example.p2p.P2pInviteCodec
import com.example.p2p.PeerWalletSummary
import com.example.p2p.SovereignP2pIdentity
import com.example.p2p.TransportPrivacyPolicy
import com.example.p2p.UnboundPrivateTransportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigInteger
import java.net.InetAddress
import java.util.Locale
import java.util.UUID

class DltViewModel(application: Application) : AndroidViewModel(application) {

    private val database = DltDatabaseHolder.get(application)
    private val localDao = database.dltDao()
    private val repository = com.example.data.DltRepository(localDao, application)
    private val identityManager = P2pIdentityManager(application)
    private val contractEngine = DtraSmartContractEngine()
    @Volatile
    private var lastPersistedBalanceSignature: String = ""

    private val activeIdentityFlow = MutableStateFlow(
        runCatching { identityManager.getOrCreateActiveIdentity() }.getOrElse {
            SovereignP2pIdentity(
                peerId = "peer_fallback",
                displayAlias = "Sovereign Node",
                emailAlias = "",
                mainWalletAddress = "dtra-pq1fallback12345",
                pgpKeyId = "0xFALLBACK",
                pgpUserLabel = "Fallback Node",
                pgpFingerprintSha3 = "0".repeat(64),
                pgpPublicKeyBase64 = "",
                pgpPrivateKeyBase64 = "",
                pgpArmoredPublicKey = "",
                ringPublicKeyBase64 = "",
                ringSecretKeyBase64 = "",
                ringFingerprintSha3 = "",
                kemPublicKeyBase64 = "",
                kemPrivateKeyBase64 = "",
                kemFingerprintSha3 = "",
                createdAtMillis = System.currentTimeMillis()
            )
        }
    )
    private val availableProfilesFlow = MutableStateFlow(
        runCatching { identityManager.listProfiles() }.getOrDefault(emptyList())
    )
    private val localTamperedRecords = MutableStateFlow<Set<String>>(emptySet())
    private val knownWalletAddressesByPeer = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()
    private val knownWalletAddressesFlow = MutableStateFlow<Set<String>>(emptySet())
    private val activeRandomAddressFlow = MutableStateFlow(DtraTransactionPolicy.generateRandomDtraAddress())
    @Volatile
    private var latestKnownPeerMainAddresses: Set<String> = emptySet()

    // Ephemeral PGP messages live EXCLUSIVELY in RAM — NEVER written to Room, SharedPreferences, or files.
    private val ephemeralMessagesFlow = MutableStateFlow<List<EphemeralPgpMessageUi>>(emptyList())

    private val privacyLockManager = PrivacyLockManager(application)

    private val privacyPrefs: android.content.SharedPreferences
        get() = runCatching {
            getApplication<Application>().getSharedPreferences("dtra_privacy_defaults_v1", Context.MODE_PRIVATE)
        }.getOrElse {
            getApplication<Application>().getSharedPreferences("dtra_privacy_defaults_fallback", Context.MODE_PRIVATE)
        }

    private val oracleCadencePrefs: android.content.SharedPreferences
        get() = runCatching {
            getApplication<Application>().getSharedPreferences("dtra_price_oracle_cadence_v1", Context.MODE_PRIVATE)
        }.getOrElse {
            getApplication<Application>().getSharedPreferences("dtra_price_oracle_cadence_fallback", Context.MODE_PRIVATE)
        }

    @Volatile
    private var lastPublishedOracleState: DtraPriceOracleState? = null

    private val priceOracleApiServer = PriceOracleApiServer()

    private val meshEngine: DtraP2pMeshEngine = DtraP2pMeshEngine(
        context = application,
        snapshotProvider = {
            val id = activeIdentityFlow.value
            repository.exportP2pSnapshot(id.peerId, id.displayAlias)
        },
        snapshotMerger = { snap ->
            repository.mergeRemoteP2pSnapshot(snap, activeIdentityFlow.value.peerId)
        }
    )

    private val initialLockStatus = runCatching { privacyLockManager.status() }.getOrElse {
        PrivacyLockStatus(hasPrimaryPin = false, hasDuressPin = false, biometricEnabled = false)
    }

    private val _uiState = MutableStateFlow(
        DltUiState(
            currentUid = activeIdentityFlow.value.peerId,
            userDisplayName = activeIdentityFlow.value.displayAlias,
            userEmail = activeIdentityFlow.value.emailAlias,
            cloudWalletAddress = activeIdentityFlow.value.mainWalletAddress,
            userPgpKey = activeIdentityFlow.value.toPgpStyleKeyPair(),
            isPrivacyDefaultOn = privacyPrefs.getBoolean(KEY_PRIVACY_DEFAULT_ON, true),
            storageSecurityLabel = identityManager.storageSecurityLabel,
            isHardwareKeystoreBacked = identityManager.isHardwareKeystoreBacked,
            viewKeyDelegationEnabled = activeIdentityFlow.value.viewKeyDelegationEnabled,
            availableProfiles = availableProfilesFlow.value,
            contractState = contractEngine.currentState(),
            purchaseOrderId = TokenPurchaseManager.generateOrderId(),
            treasuryConfig = TreasuryPurchaseConfig.fromBuildConfig(),
            activeRandomDtraAddress = activeRandomAddressFlow.value,
            knownWalletAddresses = knownWalletAddressesFlow.value,
            isPinnedTreasuryAdmin = activeIdentityFlow.value.isTreasuryAdmin,
            adminPubKeyBase64 = activeIdentityFlow.value.pgpPublicKeyBase64,
            hasAnyAdminPin = identityManager.pinnedAdminKeySha3s().isNotEmpty(),
            allowPriceApiLanExposure = privacyPrefs.getBoolean(KEY_ALLOW_PRICE_API_LAN, false),
            strictTorOnly = TransportPrivacyPolicy.fromStorageKey(
                privacyPrefs.getString(KEY_TRANSPORT_POLICY, null)
            ) == TransportPrivacyPolicy.STRICT_SOVEREIGN,
            transportPolicy = TransportPrivacyPolicy.fromStorageKey(
                privacyPrefs.getString(KEY_TRANSPORT_POLICY, null)
            ),
            suppressMdnsDiscovery = privacyPrefs.getBoolean(KEY_SUPPRESS_MDNS, false),
            coverTrafficEnabled = privacyPrefs.getBoolean(KEY_COVER_TRAFFIC, true),
            isSqlCipherEnabled = DltDatabase.isSqlCipherActive(),
            hasPrivacyPinConfigured = initialLockStatus.hasPrimaryPin,
            hasDuressPinConfigured = initialLockStatus.hasDuressPin,
            isBiometricLockEnabled = initialLockStatus.biometricEnabled,
            isAppLocked = initialLockStatus.hasPrimaryPin,
            walletRecoveryPhrase = activeIdentityFlow.value.recoveryPhrase,
            walletExportablePrivateKey = activeIdentityFlow.value.exportablePrivateKey,
            showWalletOnboarding = !identityManager.isWalletSetupCompleted()
        )
    )
    val uiState: StateFlow<DltUiState> = _uiState.asStateFlow()

    init {
        lastPublishedOracleState = loadPersistedOracleState()
        priceOracleApiServer.websiteHtml = runCatching {
            application.assets.open("dtra_quantum_site.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
        loadAddressPrefsForIdentity(activeIdentityFlow.value)
        val initIdentity = activeIdentityFlow.value
        val savedPolicy = TransportPrivacyPolicy.fromStorageKey(
            privacyPrefs.getString(KEY_TRANSPORT_POLICY, null)
        )
        meshEngine.setTransportPolicy(savedPolicy)
        meshEngine.setSuppressMdns(privacyPrefs.getBoolean(KEY_SUPPRESS_MDNS, false))
        meshEngine.setCoverTrafficEnabled(privacyPrefs.getBoolean(KEY_COVER_TRAFFIC, true))
        TokenPurchaseManager.activeSocksProxyProvider = { meshEngine.activeSocksProxy() }
        TokenPurchaseManager.strictTorOnlyProvider = { meshEngine.isStrictTorOnlyEnabled() }
        meshEngine.updateLocalSigningIdentity(
            peerId = initIdentity.peerId,
            sigPublicKeyBase64 = initIdentity.pgpPublicKeyBase64,
            sigPrivateKeyBase64 = initIdentity.pgpPrivateKeyBase64
        )
        meshEngine.start(toPeerSummary(initIdentity))

        if (!initialLockStatus.hasPrimaryPin) {
            viewModelScope.launch(Dispatchers.IO) {
                ensureExchangeApiStartedInternal()
            }
        }

        // Start ephemeral self-destruct ticker (RAM buffer overwrite on expiry)
        viewModelScope.launch {
            while (isActive) {
                delay(500L)
                tickEphemeralExpiries()
            }
        }

        // Observe P2P mesh status & invite URI
        viewModelScope.launch {
            combine(meshEngine.meshStatus, meshEngine.discoveredPeers, activeIdentityFlow) { status, tcpPeers, id ->
                Triple(status, tcpPeers, id)
            }.collect { (status, tcpPeers, id) ->
                val gated = meshEngine.currentGatedInvite()
                tcpPeers.forEach { p ->
                    runCatching { repository.upsertPeerWallet(p) }
                }
                _uiState.update { curr ->
                    curr.copy(
                        p2pMeshStatus = status,
                        localP2pInviteUri = gated.verifiedUri,
                        gatedPeerInvite = gated,
                        transportPolicy = status.transportPolicy,
                        strictTorOnly = status.strictTorOnly,
                        userDisplayName = id.displayAlias,
                        userEmail = id.emailAlias
                    )
                }
            }
        }

        // Listen for incoming PGP-encrypted P2P messages (RAM-ONLY; ZERO disk/Room storage)
        viewModelScope.launch {
            meshEngine.incomingChatFlow.collect { envelope ->
                val id = activeIdentityFlow.value
                val res = PgpMessageEngine.openAndVerifyPgpMessage(
                    envelope = envelope,
                    recipientKemPrivateKeyBase64 = id.kemPrivateKeyBase64,
                    expectedRecipientPeerId = id.peerId
                )
                res.onSuccess { verified ->
                    val existingPeer = _uiState.value.peerWallets.find { it.userId == verified.senderPeerId }
                    if (existingPeer == null) {
                        repository.upsertPeerWallet(
                            PeerWalletSummary(
                                userId = verified.senderPeerId,
                                displayName = verified.senderAlias,
                                walletAddress = "",
                                pgpKeyId = verified.senderPgpKeyId,
                                pgpPublicKeyBase64 = envelope.senderPgpPublicKeyBase64,
                                isOnline = true
                            )
                        )
                    }
                    val now = System.currentTimeMillis()
                    val cappedExpiry = minOf(verified.expiresAtMillis, now + PgpMessageEngine.MAX_TTL_MILLIS)
                    val msgUi = EphemeralPgpMessageUi(
                        messageId = verified.messageId,
                        peerId = verified.senderPeerId,
                        peerAlias = verified.senderAlias,
                        senderPgpKeyId = verified.senderPgpKeyId,
                        isOutgoing = false,
                        pgpSignatureVerified = verified.pgpSignatureVerified,
                        sentAtMillis = verified.sentAtMillis,
                        ttlMillis = verified.ttlMillis,
                        expiresAtMillis = cappedExpiry,
                        remainingSeconds = ((cappedExpiry - now + 999L) / 1000L).coerceAtLeast(1L),
                        burnAfterRead = verified.burnAfterRead,
                        isRead = false,
                        buffer = verified.buffer
                    )
                    ephemeralMessagesFlow.update { list -> list + msgUi }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            chatStatusMessage = err.message ?: "Rejected unverified P2P PGP message.",
                            chatStatusIsError = true
                        )
                    }
                }
            }
        }

        // Listen for remote erasure signals
        viewModelScope.launch {
            meshEngine.incomingWipeFlow.collect { sig ->
                applyRemoteWipeSignal(sig)
            }
        }

        // Observe Room ledger, market, escrows, NFTs, validators & P2P peers + combine with RAM-only messages
        viewModelScope.launch {
            val initId = activeIdentityFlow.value
            repository.ensureSharedNetworkInitialized(
                ownerUid = initId.peerId,
                ownerLabel = initId.displayAlias,
                ownPeerSummary = toPeerSummary(initId)
            )

            val coreFlow = combine(
                repository.validatorsFlow,
                repository.blocksFlow,
                repository.pendingRecordsFlow,
                repository.peerWalletsFlow,
                activeIdentityFlow
            ) { validators, rawBlocks, pendingRecs, peers, identity ->
                CoreSnapshot(validators, rawBlocks, pendingRecs, peers, identity)
            }

            val marketFlow = combine(
                repository.marketplaceItemsFlow,
                repository.escrowsFlow,
                repository.nftsFlow,
                localTamperedRecords
            ) { items, escrows, nfts, tampered ->
                Quad(items, escrows, nfts, tampered)
            }

            val dbBalanceFlow = combine(
                repository.walletBalancesFlow,
                repository.balanceLedgerEntriesFlow
            ) { dbBalances, dbLedgerEntries ->
                dbBalances to dbLedgerEntries
            }

            combine(
                coreFlow,
                marketFlow,
                dbBalanceFlow,
                ephemeralMessagesFlow,
                knownWalletAddressesFlow
            ) { (validators, rawBlocks, rawPending, dbPeers, identity), (items, escrows, nfts, tamperedIds), (dbBalances, dbLedgerEntries), ramMsgs, _ ->
                val blocks = if (tamperedIds.isEmpty()) rawBlocks else rawBlocks.map { blk ->
                    blk.copy(
                        records = blk.records.map { rec ->
                            if (rec.id in tamperedIds) {
                                rec.copy(payload = "${rec.payload};tampered=true", isTampered = true)
                            } else rec
                        }
                    )
                }
                val pendingRecs = if (tamperedIds.isEmpty()) rawPending else rawPending.map { rec ->
                    if (rec.id in tamperedIds) {
                        rec.copy(payload = "${rec.payload};tampered=true", isTampered = true)
                    } else rec
                }

                // Effective chronological blocks including mempool pending records so Upload, Wallet, and Treasury
                // reflect every transfer immediately (even while awaiting BFT quorum seal).
                val effectiveBlocksForBalances = if (pendingRecs.isEmpty()) {
                    blocks
                } else {
                    val nextIdx = (blocks.maxOfOrNull { it.index } ?: 0) + 1
                    val nextRound = (blocks.maxOfOrNull { it.consensusRound } ?: 0L) + 1L
                    blocks + LedgerBlock(
                        index = nextIdx,
                        consensusRound = nextRound,
                        previousHash = blocks.maxByOrNull { it.index }?.blockHash ?: "0".repeat(64),
                        otherParentHash = "0".repeat(64),
                        merkleRoot = "pending",
                        blockHash = "pending_$nextIdx",
                        proposerNodeId = "",
                        proposerNodeName = "Mempool",
                        quorumVotes = emptyList(),
                        kemEnvelopeDigest = "",
                        kemEncapsulationBytes = 0,
                        timestampMillis = System.currentTimeMillis(),
                        consensusTimestampMillis = System.currentTimeMillis(),
                        records = pendingRecs.sortedBy { it.timestampMillis }
                    )
                }

                val audit = if (blocks.isNotEmpty() && validators.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        runCatching { DltConsensusEngine.auditChain(blocks, validators) }
                            .onFailure { android.util.Log.e("DltViewModel", "auditChain failed: ${it.message}", it) }
                            .getOrNull()
                    }
                } else null

                val buyerPkgs = withContext(Dispatchers.Default) {
                    runCatching { DltConsensusEngine.buildBuyerPackages(blocks) }
                        .onFailure { android.util.Log.e("DltViewModel", "buildBuyerPackages failed: ${it.message}", it) }
                        .getOrDefault(emptyList())
                }

                val tcpPeersById = meshEngine.discoveredPeers.value.associateBy { it.userId }
                val mergedPeers = dbPeers.map { p ->
                    val live = tcpPeersById[p.userId]
                    if (live != null) {
                        p.copy(
                            isOnline = true,
                            isDirectTcpConnected = true,
                            host = live.host.ifBlank { p.host },
                            port = live.port.takeIf { it > 0 } ?: p.port,
                            kemPublicKeyBase64 = live.kemPublicKeyBase64.ifBlank { p.kemPublicKeyBase64 },
                            pgpPublicKeyBase64 = live.pgpPublicKeyBase64.ifBlank { p.pgpPublicKeyBase64 },
                            ringPublicKeyBase64 = live.ringPublicKeyBase64.ifBlank { p.ringPublicKeyBase64 }
                        )
                    } else p
                }

                val ownedByIdentity = validators.filter { it.ownerUid == identity.peerId }
                val myOwnedNodeIds = (if (ownedByIdentity.isNotEmpty()) ownedByIdentity else validators.filter { it.isLocalDeviceNode })
                    .map { it.id }
                    .toSet()

                val otherProfileMainAddresses = (availableProfilesFlow.value
                    .filter { it.peerId != identity.peerId }
                    .map { it.mainWalletAddress } +
                    mergedPeers.filter { it.userId != identity.peerId }.map { it.walletAddress })
                    .map { it.trim().lowercase(Locale.US) }
                    .filter { it.isNotEmpty() }
                    .toSet()
                latestKnownPeerMainAddresses = mergedPeers
                    .filter { it.userId != identity.peerId }
                    .map { it.walletAddress.trim().lowercase(Locale.US) }
                    .filter { it.isNotEmpty() }
                    .toSet()

                val harvested = harvestOwnedAddresses(
                    mainAddress = identity.mainWalletAddress,
                    blocks = effectiveBlocksForBalances,
                    myOwnedNodeIds = myOwnedNodeIds
                ).filter { it !in otherProfileMainAddresses }.toSet()
                if (harvested.isNotEmpty()) rememberKnownAddresses(identity.peerId, *harvested.toTypedArray())

                val latestKnown = (knownWalletAddressesByPeer[identity.peerId]
                    ?: loadKnownAddressesOnly(identity))
                    .filter { it !in otherProfileMainAddresses }
                    .toSet()
                val adminAddrs = collectAdminWalletAddresses(
                    validators = validators,
                    blocks = effectiveBlocksForBalances,
                    peerWallets = mergedPeers,
                    identity = identity,
                    activeRandomAddr = activeRandomAddressFlow.value,
                    knownWalletAddresses = latestKnown
                )

                val validatorsById = validators.associateBy { it.id }
                val pinnedAdminKeys = identityManager.pinnedAdminKeySha3s()
                val tokenStates = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveTokenStates(
                        blocks = effectiveBlocksForBalances,
                        adminWalletAddresses = adminAddrs,
                        validatorsById = validatorsById,
                        pinnedAdminKeySha3s = pinnedAdminKeys
                    )
                }
                val customTokenStates = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveCustomTokenStates(
                        blocks = effectiveBlocksForBalances,
                        validatorsById = validatorsById
                    )
                }
                val allTokenStates = tokenStates + customTokenStates
                val dexOrders = withContext(Dispatchers.Default) {
                    DtraHashDeltaDex.deriveOrderBook(effectiveBlocksForBalances, allTokenStates)
                }
                val treasurySends = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveRecentTreasurySends(effectiveBlocksForBalances)
                }
                val walletTargets = buildSet {
                    add(identity.mainWalletAddress)
                    add(activeRandomAddressFlow.value)
                    addAll(latestKnown)
                }
                val receivedBalances = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveReceivedTokenBalances(effectiveBlocksForBalances, walletTargets)
                }
                val isAdmin = identity.isTreasuryAdmin
                val walletActivity = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveWalletDagActivity(
                        blocks = effectiveBlocksForBalances,
                        walletAddresses = walletTargets,
                        ownedNodeIds = myOwnedNodeIds,
                        isAdmin = isAdmin
                    )
                }
                val candidateOracle = withContext(Dispatchers.Default) {
                    runCatching {
                        DtraPriceOracle.compute(
                            tokenStates = tokenStates,
                            blocks = blocks,
                            marketplaceItems = items,
                            escrows = escrows,
                            adminWalletAddresses = adminAddrs
                        )
                    }.onFailure { android.util.Log.e("DltViewModel", "priceOracle compute failed: ${it.message}", it) }
                        .getOrElse { lastPublishedOracleState ?: DtraPriceOracleState() }
                }
                val liveOracle = if (blocks.isNotEmpty()) {
                    val nowMs = System.currentTimeMillis()
                    val gated = DtraPriceOracle.applyUpdateCadence(
                        previous = lastPublishedOracleState,
                        candidate = candidateOracle,
                        nowMs = nowMs
                    )
                    if (lastPublishedOracleState != gated) {
                        lastPublishedOracleState = gated
                        runCatching { persistOracleState(gated) }
                    }
                    gated
                } else {
                    lastPublishedOracleState ?: candidateOracle
                }
                val safethComputedState = DltUiState(
                    currentUid = identity.peerId,
                    validators = validators,
                    blocks = blocks,
                    pendingRecords = pendingRecs,
                    escrows = escrows,
                    nativeTokenStates = tokenStates,
                    customTokenStates = customTokenStates,
                    receivedTokenBalances = receivedBalances,
                    cloudWalletAddress = identity.mainWalletAddress,
                    activeRandomDtraAddress = activeRandomAddressFlow.value,
                    knownWalletAddresses = latestKnown,
                    isPinnedTreasuryAdmin = isAdmin,
                    adminPubKeyBase64 = identity.pgpPublicKeyBase64
                )
                val apiWalletBalances = allTokenStates.associate { st ->
                    val sym = st.spec.symbol.uppercase(Locale.US)
                    val bal = if (sym == DtraTokenRegistry.SAFETH_CASH.symbol) {
                        safethComputedState.availableSafethTenThousandthsBig.divide(BigInteger.valueOf(10_000L))
                    } else if (st.spec.isCustomOnboarded) {
                        receivedBalances[sym] ?: BigInteger.ZERO
                    } else if (isAdmin && st.isLaunched) {
                        st.treasuryBalance
                    } else {
                        receivedBalances[sym] ?: BigInteger.ZERO
                    }
                    sym to bal
                }
                val tipRound = blocks.maxOfOrNull { it.consensusRound } ?: 0L
                val tipHash = blocks.maxByOrNull { it.index }?.blockHash.orEmpty()
                val safethTenThousandthsStr = safethComputedState.availableSafethTenThousandthsBig.toString()
                val balanceSignature = "${identity.peerId}|$tipRound|$tipHash|${pendingRecs.size}|" +
                    "${availableProfilesFlow.value.size}|${mergedPeers.size}|${escrows.size}|$safethTenThousandthsStr|" +
                    apiWalletBalances.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
                var finalBlocks = blocks
                var finalPending = pendingRecs
                var finalTokenStates = tokenStates
                var finalCustomTokenStates = customTokenStates
                var finalAllTokenStates = allTokenStates
                var finalDexOrders = dexOrders
                var finalTreasurySends = treasurySends
                var finalReceivedBalances = receivedBalances
                var finalWalletActivity = walletActivity
                var finalBuyerPkgs = buyerPkgs
                var finalAudit = audit
                var finalApiWalletBalances = apiWalletBalances
                var finalOracle = liveOracle
                var finalBalanceSignature = balanceSignature
                var effectiveDbBalances = dbBalances
                var effectiveDbLedgerEntries = dbLedgerEntries
                var isDbBalancesSynced = dbBalances.any { it.ownerUid == identity.peerId } &&
                    balanceSignature == lastPersistedBalanceSignature
                var dbSyncError: String? = null
                if (balanceSignature != lastPersistedBalanceSignature || dbBalances.isEmpty()) {
                    val syncRes = repository.recomputeAndPersistAllBalancesWithSnapshot()
                    syncRes.onSuccess { synced ->
                        val computed = synced.computation
                        val syncedBlocks = if (tamperedIds.isEmpty()) synced.blocks else synced.blocks.map { blk ->
                            blk.copy(
                                records = blk.records.map { rec ->
                                    if (rec.id in tamperedIds) {
                                        rec.copy(payload = "${rec.payload};tampered=true", isTampered = true)
                                    } else rec
                                }
                            )
                        }
                        val syncedPending = if (tamperedIds.isEmpty()) synced.pendingRecords else synced.pendingRecords.map { rec ->
                            if (rec.id in tamperedIds) {
                                rec.copy(payload = "${rec.payload};tampered=true", isTampered = true)
                            } else rec
                        }
                        val syncedTipRound = syncedBlocks.maxOfOrNull { it.consensusRound } ?: 0L
                        val syncedTipHash = syncedBlocks.maxByOrNull { it.index }?.blockHash.orEmpty()
                        val snapshotChanged = syncedTipRound != tipRound ||
                            syncedTipHash != tipHash ||
                            syncedBlocks.size != blocks.size ||
                            syncedPending.size != pendingRecs.size
                        if (snapshotChanged) {
                            finalBlocks = syncedBlocks
                            finalPending = syncedPending
                            val syncedEffectiveBlocks = if (syncedPending.isEmpty()) {
                                syncedBlocks
                            } else {
                                val nextIdx = (syncedBlocks.maxOfOrNull { it.index } ?: 0) + 1
                                val nextRound = (syncedBlocks.maxOfOrNull { it.consensusRound } ?: 0L) + 1L
                                syncedBlocks + LedgerBlock(
                                    index = nextIdx,
                                    consensusRound = nextRound,
                                    previousHash = syncedBlocks.maxByOrNull { it.index }?.blockHash ?: "0".repeat(64),
                                    otherParentHash = "0".repeat(64),
                                    merkleRoot = "pending",
                                    blockHash = "pending_$nextIdx",
                                    proposerNodeId = "",
                                    proposerNodeName = "Mempool",
                                    quorumVotes = emptyList(),
                                    kemEnvelopeDigest = "",
                                    kemEncapsulationBytes = 0,
                                    timestampMillis = System.currentTimeMillis(),
                                    consensusTimestampMillis = System.currentTimeMillis(),
                                    records = syncedPending.sortedBy { it.timestampMillis }
                                )
                            }
                            finalAudit = if (syncedBlocks.isNotEmpty() && validators.isNotEmpty()) {
                                withContext(Dispatchers.Default) {
                                    runCatching { DltConsensusEngine.auditChain(syncedBlocks, validators) }
                                        .onFailure { android.util.Log.e("DltViewModel", "auditChain failed: ${it.message}", it) }
                                        .getOrNull()
                                }
                            } else null
                            finalBuyerPkgs = withContext(Dispatchers.Default) {
                                runCatching { DltConsensusEngine.buildBuyerPackages(syncedBlocks) }
                                    .onFailure { android.util.Log.e("DltViewModel", "buildBuyerPackages failed: ${it.message}", it) }
                                    .getOrDefault(emptyList())
                            }
                            finalTokenStates = withContext(Dispatchers.Default) {
                                DtraTokenRegistry.deriveTokenStates(
                                    blocks = syncedEffectiveBlocks,
                                    adminWalletAddresses = adminAddrs,
                                    validatorsById = validatorsById,
                                    pinnedAdminKeySha3s = pinnedAdminKeys
                                )
                            }
                            finalCustomTokenStates = withContext(Dispatchers.Default) {
                                DtraTokenRegistry.deriveCustomTokenStates(
                                    blocks = syncedEffectiveBlocks,
                                    validatorsById = validatorsById
                                )
                            }
                            finalAllTokenStates = finalTokenStates + finalCustomTokenStates
                            finalDexOrders = withContext(Dispatchers.Default) {
                                DtraHashDeltaDex.deriveOrderBook(syncedEffectiveBlocks, finalAllTokenStates)
                            }
                            finalTreasurySends = withContext(Dispatchers.Default) {
                                DtraTokenRegistry.deriveRecentTreasurySends(syncedEffectiveBlocks)
                            }
                            finalReceivedBalances = withContext(Dispatchers.Default) {
                                DtraTokenRegistry.deriveReceivedTokenBalances(syncedEffectiveBlocks, walletTargets)
                            }
                            finalWalletActivity = withContext(Dispatchers.Default) {
                                DtraTokenRegistry.deriveWalletDagActivity(
                                    blocks = syncedEffectiveBlocks,
                                    walletAddresses = walletTargets,
                                    ownedNodeIds = myOwnedNodeIds,
                                    isAdmin = isAdmin
                                )
                            }
                            val syncedSafethState = safethComputedState.copy(
                                blocks = syncedBlocks,
                                pendingRecords = syncedPending,
                                nativeTokenStates = finalTokenStates,
                                customTokenStates = finalCustomTokenStates,
                                receivedTokenBalances = finalReceivedBalances
                            )
                            finalApiWalletBalances = finalAllTokenStates.associate { st ->
                                val sym = st.spec.symbol.uppercase(Locale.US)
                                val bal = if (sym == DtraTokenRegistry.SAFETH_CASH.symbol) {
                                    syncedSafethState.availableSafethTenThousandthsBig.divide(BigInteger.valueOf(10_000L))
                                } else if (st.spec.isCustomOnboarded) {
                                    finalReceivedBalances[sym] ?: BigInteger.ZERO
                                } else if (isAdmin && st.isLaunched) {
                                    st.treasuryBalance
                                } else {
                                    finalReceivedBalances[sym] ?: BigInteger.ZERO
                                }
                                sym to bal
                            }
                            val syncedCandidateOracle = withContext(Dispatchers.Default) {
                                runCatching {
                                    DtraPriceOracle.compute(
                                        tokenStates = finalTokenStates,
                                        blocks = syncedBlocks,
                                        marketplaceItems = items,
                                        escrows = escrows,
                                        adminWalletAddresses = adminAddrs
                                    )
                                }.getOrElse { finalOracle }
                            }
                            finalOracle = if (syncedBlocks.isNotEmpty()) {
                                DtraPriceOracle.applyUpdateCadence(
                                    previous = lastPublishedOracleState,
                                    candidate = syncedCandidateOracle,
                                    nowMs = System.currentTimeMillis()
                                ).also { gated ->
                                    if (lastPublishedOracleState != gated) {
                                        lastPublishedOracleState = gated
                                        runCatching { persistOracleState(gated) }
                                    }
                                }
                            } else finalOracle
                            finalBalanceSignature = "${identity.peerId}|$syncedTipRound|$syncedTipHash|${syncedPending.size}|" +
                                "${availableProfilesFlow.value.size}|${mergedPeers.size}|${escrows.size}|" +
                                "${syncedSafethState.availableSafethTenThousandthsBig}|" +
                                finalApiWalletBalances.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
                        }
                        lastPersistedBalanceSignature = finalBalanceSignature
                        effectiveDbBalances = computed.walletBalances
                        effectiveDbLedgerEntries = computed.ledgerEntries
                        isDbBalancesSynced = computed.walletBalances.any { it.ownerUid == identity.peerId }
                    }.onFailure { err ->
                        dbSyncError = "Database balance sync failed: ${err.message ?: "unknown error"}"
                        android.util.Log.e("DltViewModel", dbSyncError, err)
                    }
                }
                runCatching {
                    priceOracleApiServer.updateOracleState(finalOracle)
                    priceOracleApiServer.updateDexSnapshot(
                        DexApiLiveSnapshot(
                            allTokens = finalAllTokenStates,
                            orders = finalDexOrders,
                            walletAddress = identity.mainWalletAddress,
                            walletBalances = finalApiWalletBalances
                        )
                    )
                }
                runCatching { contractEngine.syncLiveDeployments(finalBlocks) }
                    .onFailure { android.util.Log.e("DltViewModel", "syncLiveDeployments failed: ${it.message}", it) }
                val syncedContract = runCatching { contractEngine.syncPersistedNfts(nfts) }
                    .onFailure { android.util.Log.e("DltViewModel", "syncPersistedNfts failed: ${it.message}", it) }
                    .getOrElse { contractEngine.currentState() }

                // Pure P2P genesis lock propagation: if a peer syncs a valid TOKEN_LAUNCH record and has
                // no local admin pin yet, cryptographically pin that genesis ML-DSA-65 key so re-launch
                // stays permanently blocked across the mesh with zero servers or Firebase.
                if (identityManager.pinnedAdminKeySha3s().isEmpty() && DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isEmpty()) {
                    val discoveredGenesisPin = finalBlocks
                        .sortedBy { it.index }
                        .asSequence()
                        .flatMap { it.records.sortedBy { r -> r.merkleIndex }.asSequence() }
                        .firstOrNull { !it.isTampered && it.recordType == RecordType.TOKEN_LAUNCH }
                        ?.let { DtraTokenRegistry.extractVerifiedEmbeddedAdminKeySha3(it.payload) }
                    if (discoveredGenesisPin != null) {
                        identityManager.applyPeerGenesisAdminSha3(discoveredGenesisPin)
                    }
                }

                val normalizedTargets = walletTargets.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
                val newlyArrivedAlert = runCatching {
                    detectAndPersistNewDeposits(
                        uid = identity.peerId,
                        blocks = finalBlocks,
                        normalizedTargets = normalizedTargets,
                        myNodeIds = myOwnedNodeIds,
                        isAdmin = isAdmin
                    )
                }.onFailure { android.util.Log.e("DltViewModel", "detectAndPersistNewDeposits failed: ${it.message}", it) }
                    .getOrNull()
                if (newlyArrivedAlert != null) {
                    runCatching {
                        CashRegisterSoundPlayer.playCashRegisterChime(getApplication())
                        DepositNotificationHelper.showDepositNotification(getApplication(), newlyArrivedAlert)
                    }
                }

                val storageWarning = when {
                    DltDatabase.isInMemoryFallbackActive() ->
                        "Warning: Persistent ledger storage fell back to in-memory mode; changes will not survive app restart."
                    !dbSyncError.isNullOrBlank() ->
                        dbSyncError
                    !identityManager.lastVaultError.isNullOrBlank() ->
                        identityManager.lastVaultError
                    else -> null
                }

                _uiState.update { curr ->
                    val localNodes = validators.filter { it.isLocalDeviceNode }
                    val ownedLocalNodes = localNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { localNodes }
                    val signerValid = ownedLocalNodes.any { it.id == curr.selectedSignerNodeId }
                    curr.copy(
                        isInitializing = false,
                        cloudError = storageWarning ?: curr.cloudError,
                        currentUid = identity.peerId,
                        userDisplayName = identity.displayAlias,
                        userEmail = identity.emailAlias,
                        cloudWalletAddress = identity.mainWalletAddress,
                        userPgpKey = identity.toPgpStyleKeyPair(),
                        storageSecurityLabel = identityManager.storageSecurityLabel,
                        isHardwareKeystoreBacked = identityManager.isHardwareKeystoreBacked,
                        viewKeyDelegationEnabled = identity.viewKeyDelegationEnabled,
                        availableProfiles = availableProfilesFlow.value,
                        knownWalletAddresses = latestKnown,
                        validators = validators,
                        blocks = finalBlocks,
                        pendingRecords = finalPending,
                        marketplaceItems = items,
                        escrows = escrows,
                        contractState = syncedContract,
                        buyerPackages = finalBuyerPkgs,
                        nativeTokenStates = finalTokenStates,
                        customTokenStates = finalCustomTokenStates,
                        dexOrders = finalDexOrders,
                        isPinnedTreasuryAdmin = identity.isTreasuryAdmin,
                        adminPubKeyBase64 = identity.pgpPublicKeyBase64,
                        hasAnyAdminPin = pinnedAdminKeys.isNotEmpty(),
                        recentTreasurySends = finalTreasurySends,
                        receivedTokenBalances = finalReceivedBalances,
                        walletDagActivity = finalWalletActivity,
                        priceOracle = finalOracle,
                        peerWallets = mergedPeers,
                        ephemeralMessages = ramMsgs,
                        dbWalletBalances = effectiveDbBalances,
                        balanceLedgerEntries = effectiveDbLedgerEntries,
                        isDbBalancesSynced = isDbBalancesSynced,
                        isSqlCipherEnabled = DltDatabase.isSqlCipherActive(),
                        walletRecoveryPhrase = identity.recoveryPhrase,
                        walletExportablePrivateKey = identity.exportablePrivateKey,
                        activeDepositAlert = newlyArrivedAlert ?: curr.activeDepositAlert,
                        teamReserveSummary = DtraTransactionPolicy.computeTeamReserveSummary(
                            blocks = finalBlocks,
                            pendingRecords = finalPending,
                            localPrivateFeeUnits = curr.localPrivateFeeTenThousandths,
                            localPrivateTxCount = curr.localPrivateTxCount,
                            localDirectSafethUnits = curr.localPrivateDirectReserveUnits,
                            localDirectDepositCount = curr.localPrivateDirectReserveCount
                        ),
                        auditReport = finalAudit,
                        selectedSignerNodeId = if (signerValid) curr.selectedSignerNodeId
                        else ownedLocalNodes.firstOrNull()?.id ?: ""
                    )
                }
            }.catch { err ->
                _uiState.update {
                    it.copy(
                        isInitializing = false,
                        cloudError = err.message ?: "P2P ledger sync issue"
                    )
                }
            }.collect { }
        }

        // Token purchase receipts observer
        viewModelScope.launch {
            localDao.observeTokenPurchases(activeIdentityFlow.value.peerId).catch { }.collect { list ->
                _uiState.update { it.copy(verifiedTokenPurchases = list) }
            }
        }
    }

    override fun onCleared() {
        priceOracleApiServer.stop()
        wipeAllEphemeralMessagesNow(silent = true)
        meshEngine.shutdown()
        super.onCleared()
    }

    fun ensureExchangeApiStarted() {
        if (_uiState.value.isDuressDecoyMode) return
        viewModelScope.launch(Dispatchers.IO) {
            ensureExchangeApiStartedInternal()
        }
    }

    private fun ensureExchangeApiStartedInternal(): Result<Int> {
        val state = _uiState.value
        val allowLan = state.allowPriceApiLanExposure
        val bindAddr = if (allowLan) null else InetAddress.getLoopbackAddress()
        if (priceOracleApiServer.isRunning) {
            val port = priceOracleApiServer.boundPort
            _uiState.update {
                it.copy(
                    isPriceApiRunning = true,
                    priceApiPort = port
                )
            }
            return Result.success(port)
        }
        priceOracleApiServer.updateOracleState(state.priceOracle)
        val primary = priceOracleApiServer.start(
            port = PriceOracleApiServer.DEFAULT_PORT,
            bindAddress = bindAddr
        )
        val resolved = if (primary.isSuccess) {
            primary
        } else {
            priceOracleApiServer.start(
                port = 0,
                bindAddress = bindAddr
            )
        }
        resolved.onSuccess { port ->
            val hostLabel = if (allowLan) {
                meshEngine.meshStatus.value.localIpAddress.ifBlank { "127.0.0.1" }
            } else {
                "127.0.0.1"
            }
            _uiState.update {
                it.copy(
                    isPriceApiRunning = true,
                    priceApiPort = port,
                    priceApiStatusMessage = "Live at http://$hostLabel:$port/api/v1/orderbook"
                )
            }
        }
        return resolved
    }

    fun buildApiOrderBookJson(): String =
        PriceOracleApiFormatter.buildOrderBookJson(priceOracleApiServer.currentDexSnapshot())

    fun buildApiTokensJson(): String =
        PriceOracleApiFormatter.buildTokensJson(_uiState.value.priceOracle, priceOracleApiServer.currentDexSnapshot())

    fun buildApiPricesJson(): String =
        PriceOracleApiFormatter.buildPricesJson(_uiState.value.priceOracle, snapshot = priceOracleApiServer.currentDexSnapshot())

    fun buildApiSummaryJson(): String =
        PriceOracleApiFormatter.buildDexSummaryJson(_uiState.value.priceOracle, priceOracleApiServer.currentDexSnapshot())

    fun togglePriceOracleApi(enable: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (enable) {
                val allowLan = _uiState.value.allowPriceApiLanExposure
                val result = ensureExchangeApiStartedInternal()
                result.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPriceApiRunning = false,
                            priceApiStatusMessage = "Could not start API (${allowLan}): ${err.message ?: "port unavailable"}"
                        )
                    }
                }
            } else {
                priceOracleApiServer.stop()
                _uiState.update {
                    it.copy(
                        isPriceApiRunning = false,
                        priceApiStatusMessage = "Price & Order Book API stopped"
                    )
                }
            }
        }
    }

    fun setAllowPriceApiLanExposure(allow: Boolean) {
        privacyPrefs.edit().putBoolean(KEY_ALLOW_PRICE_API_LAN, allow).apply()
        val wasRunning = _uiState.value.isPriceApiRunning
        _uiState.update { it.copy(allowPriceApiLanExposure = allow) }
        if (wasRunning) {
            viewModelScope.launch(Dispatchers.IO) {
                priceOracleApiServer.stop()
                priceOracleApiServer.updateOracleState(_uiState.value.priceOracle)
                val bindAddr = if (allow) null else InetAddress.getLoopbackAddress()
                val res = priceOracleApiServer.start(
                    port = PriceOracleApiServer.DEFAULT_PORT,
                    bindAddress = bindAddr
                )
                res.onSuccess { port ->
                    val hostLabel = if (allow) {
                        meshEngine.meshStatus.value.localIpAddress.ifBlank { "127.0.0.1" }
                    } else {
                        "127.0.0.1"
                    }
                    _uiState.update {
                        it.copy(
                            isPriceApiRunning = true,
                            priceApiPort = port,
                            priceApiStatusMessage = "Rebound to http://$hostLabel:$port/api/v1/prices"
                        )
                    }
                }
            }
        }
    }

    fun setTransportPolicy(policy: TransportPrivacyPolicy) {
        val strict = policy == TransportPrivacyPolicy.STRICT_SOVEREIGN
        privacyPrefs.edit()
            .putString(KEY_TRANSPORT_POLICY, policy.storageKey)
            .putBoolean(KEY_STRICT_TOR_ONLY, strict)
            .apply()
        meshEngine.setTransportPolicy(policy)
        _uiState.update {
            it.copy(
                transportPolicy = policy,
                strictTorOnly = strict,
                statusMessage = when (policy) {
                    TransportPrivacyPolicy.STRICT_SOVEREIGN ->
                        "Fail-closed Strict Sovereign Gate active (WAN/LAN blocked & bare .onion suppressed until Tor/I2P binds)."
                    TransportPrivacyPolicy.LAN_AIRGAP_ONLY ->
                        "Local LAN Air-Gap active (RFC1918 Wi-Fi & offline key QR allowed; WAN clear-net blocked)."
                    TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE ->
                        "WARNING: Clear-Net Override active — outbound TCP may expose your real IP when Tor/I2P is offline."
                }
            )
        }
    }

    fun setStrictTorOnly(enabled: Boolean) {
        setTransportPolicy(
            if (enabled) TransportPrivacyPolicy.STRICT_SOVEREIGN
            else TransportPrivacyPolicy.LAN_AIRGAP_ONLY
        )
    }

    fun setSuppressMdnsDiscovery(enabled: Boolean) {
        privacyPrefs.edit().putBoolean(KEY_SUPPRESS_MDNS, enabled).apply()
        meshEngine.setSuppressMdns(enabled)
        _uiState.update {
            it.copy(
                suppressMdnsDiscovery = enabled,
                statusMessage = if (enabled) {
                    "LAN mDNS discovery suppressed."
                } else {
                    "LAN mDNS discovery re-enabled."
                }
            )
        }
    }

    fun setCoverTrafficEnabled(enabled: Boolean) {
        privacyPrefs.edit().putBoolean(KEY_COVER_TRAFFIC, enabled).apply()
        meshEngine.setCoverTrafficEnabled(enabled)
        _uiState.update { it.copy(coverTrafficEnabled = enabled) }
    }

    fun bootstrapRingPool(batchCount: Int = 25) {
        val state = _uiState.value
        val signer = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline }
            ?: state.validators.firstOrNull { it.isOnline } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.bootstrapPrivacyPoolOutputs(
                batchCount = batchCount,
                signerNodeId = signer.id,
                peerRingKeys = peerRingMembersFromState(state)
            ).onSuccess { count ->
                triggerDandelionBroadcast()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Sealed +$count canonical ML-LSAG + SHA3-256 outputs into the live anonymity pool."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = err.message ?: "Could not bootstrap anonymity pool outputs."
                    )
                }
            }
        }
    }

    fun configurePrivacyLock(
        primaryPin: String,
        duressPin: String?,
        biometricEnabled: Boolean
    ): Result<Unit> {
        val res = privacyLockManager.configureLock(primaryPin, duressPin, biometricEnabled)
        res.onSuccess { lock ->
            _uiState.update {
                it.copy(
                    hasPrivacyPinConfigured = lock.hasPrimaryPin,
                    hasDuressPinConfigured = lock.hasDuressPin,
                    isBiometricLockEnabled = lock.biometricEnabled,
                    statusMessage = "App Privacy Lock saved${if (lock.hasDuressPin) " with Duress Wipe PIN" else ""}."
                )
            }
        }
        return res.map { }
    }

    fun disablePrivacyLock() {
        val lock = privacyLockManager.disableLock()
        _uiState.update {
            it.copy(
                hasPrivacyPinConfigured = lock.hasPrimaryPin,
                hasDuressPinConfigured = lock.hasDuressPin,
                isBiometricLockEnabled = lock.biometricEnabled,
                isAppLocked = false,
                statusMessage = "App Privacy Lock removed."
            )
        }
    }

    fun unlockWithPin(candidatePin: String): PinVerificationOutcome {
        val outcome = privacyLockManager.verifyPin(candidatePin)
        when (outcome) {
            PinVerificationOutcome.UNLOCK,
            PinVerificationOutcome.UNCONFIGURED -> {
                _uiState.update { it.copy(isAppLocked = false) }
            }
            PinVerificationOutcome.DURESS -> {
                wipeAllEphemeralMessagesNow(silent = true)
                localTamperedRecords.value = emptySet()
                priceOracleApiServer.stop()
                privacyPrefs.edit()
                    .putString(KEY_TRANSPORT_POLICY, TransportPrivacyPolicy.STRICT_SOVEREIGN.storageKey)
                    .putBoolean(KEY_STRICT_TOR_ONLY, true)
                    .putBoolean(KEY_SUPPRESS_MDNS, true)
                    .apply()
                meshEngine.setTransportPolicy(TransportPrivacyPolicy.STRICT_SOVEREIGN)
                meshEngine.setSuppressMdns(true)
                _uiState.update {
                    it.copy(
                        isAppLocked = false,
                        isDuressDecoyMode = true,
                        transportPolicy = TransportPrivacyPolicy.STRICT_SOVEREIGN,
                        strictTorOnly = true,
                        suppressMdnsDiscovery = true,
                        isPriceApiRunning = false,
                        chatStatusMessage = null,
                        marketFeedbackMessage = null,
                        walletSendMessage = null,
                        statusMessage = null
                    )
                }
            }
            PinVerificationOutcome.INVALID -> Unit
        }
        return outcome
    }

    fun unlockWithBiometric() {
        _uiState.update { it.copy(isAppLocked = false) }
    }

    fun lockAppNow() {
        if (privacyLockManager.status().hasPrimaryPin) {
            _uiState.update { it.copy(isAppLocked = true) }
        }
    }

    fun onAppBackgrounded() {
        if (privacyLockManager.status().hasPrimaryPin) {
            _uiState.update { it.copy(isAppLocked = true) }
        }
    }

    fun openWebsiteInBrowser() {
        viewModelScope.launch(Dispatchers.IO) {
            priceOracleApiServer.updateOracleState(_uiState.value.priceOracle)
            val allowLan = _uiState.value.allowPriceApiLanExposure
            val bindAddr = if (allowLan) null else InetAddress.getLoopbackAddress()
            val result = priceOracleApiServer.start(
                port = PriceOracleApiServer.DEFAULT_PORT,
                bindAddress = bindAddr
            )
            result.onSuccess { port ->
                val hostLabel = if (allowLan) {
                    meshEngine.meshStatus.value.localIpAddress.ifBlank { "127.0.0.1" }
                } else {
                    "127.0.0.1"
                }
                val siteUrl = "http://127.0.0.1:$port/site"
                _uiState.update {
                    it.copy(
                        isPriceApiRunning = true,
                        priceApiPort = port,
                        priceApiStatusMessage = "Live at http://$hostLabel:$port/api/v1/prices (Site: /site)"
                    )
                }
                withContext(Dispatchers.Main) {
                    val app = getApplication<Application>()
                    val opened = runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(siteUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        app.startActivity(intent)
                        true
                    }.getOrDefault(false)
                    if (!opened) {
                        _uiState.update {
                            it.copy(statusMessage = "Website ready at $siteUrl — open in any browser.")
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        statusMessage = "Could not open website preview: ${err.message ?: "local HTTP port busy"}"
                    )
                }
            }
        }
    }

    private fun loadPersistedOracleState(): DtraPriceOracleState? {
        val dtraUpdatedAt = oracleCadencePrefs.getLong("dtra_updated_at_ms", 0L)
        if (dtraUpdatedAt <= 0L) return null
        val safethUsd = oracleCadencePrefs.getString("safeth_usd", "0.10")?.toDoubleOrNull()
            ?: DtraPriceOracle.SAFETH_CASH_PEG_USD
        val sftUsd = oracleCadencePrefs.getString("sft_usd", "1.00")?.toDoubleOrNull()
            ?: DtraPriceOracle.SAFETH_TOKEN_PEG_USD
        val dtraUsd = oracleCadencePrefs.getString("dtra_usd", "10.00")?.toDoubleOrNull()
            ?: DtraPriceOracle.DTRA_BASE_USD
        val dtraDelta = ((dtraUsd - DtraPriceOracle.DTRA_BASE_USD) / DtraPriceOracle.DTRA_BASE_USD) * 100.0
        val dtraCirc = oracleCadencePrefs.getString("dtra_circ", "0")
            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: BigInteger.ZERO
        val dtraTotal = oracleCadencePrefs.getString("dtra_total", DtraTokenRegistry.DTRA_TOKEN.genesisSupply.toString())
            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: DtraTokenRegistry.DTRA_TOKEN.genesisSupply
        val cashTotal = oracleCadencePrefs.getString("safeth_total", DtraTokenRegistry.SAFETH_CASH.genesisSupply.toString())
            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: DtraTokenRegistry.SAFETH_CASH.genesisSupply
        val cashCirc = oracleCadencePrefs.getString("safeth_circ", "0")
            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: BigInteger.ZERO
        val sftTotal = oracleCadencePrefs.getString("sft_total", DtraTokenRegistry.SAFETH_TOKEN.genesisSupply.toString())
            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: DtraTokenRegistry.SAFETH_TOKEN.genesisSupply
        val sftCirc = oracleCadencePrefs.getString("sft_circ", "0")
            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: BigInteger.ZERO
        val demandOps = oracleCadencePrefs.getInt("dtra_demand_ops", 0)
        val regime = runCatching {
            DtraDemandRegime.valueOf(oracleCadencePrefs.getString("demand_regime", DtraDemandRegime.BALANCED.name) ?: DtraDemandRegime.BALANCED.name)
        }.getOrDefault(DtraDemandRegime.BALANCED)
        val safethUpdatedAt = oracleCadencePrefs.getLong("safeth_updated_at_ms", dtraUpdatedAt)
        val sftUpdatedAt = oracleCadencePrefs.getLong("sft_updated_at_ms", dtraUpdatedAt)

        val quotes = listOf(
            TokenOracleQuote(
                symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
                displayName = DtraTokenRegistry.SAFETH_CASH.displayName,
                usdPrice = safethUsd,
                baseUsdPrice = DtraPriceOracle.SAFETH_CASH_PEG_USD,
                isDynamic = false,
                statusNote = "10¢ Pegged Utility Currency",
                circulatingSupply = cashCirc,
                totalSupply = cashTotal,
                deltaPercent = 0.0
            ),
            TokenOracleQuote(
                symbol = DtraTokenRegistry.SAFETH_TOKEN.symbol,
                displayName = DtraTokenRegistry.SAFETH_TOKEN.displayName,
                usdPrice = sftUsd,
                baseUsdPrice = DtraPriceOracle.SAFETH_TOKEN_PEG_USD,
                isDynamic = false,
                statusNote = "Fixed $1.00 • 21M Hard Cap",
                circulatingSupply = sftCirc,
                totalSupply = sftTotal,
                deltaPercent = 0.0
            ),
            TokenOracleQuote(
                symbol = DtraTokenRegistry.DTRA_TOKEN.symbol,
                displayName = DtraTokenRegistry.DTRA_TOKEN.displayName,
                usdPrice = dtraUsd,
                baseUsdPrice = DtraPriceOracle.DTRA_BASE_USD,
                isDynamic = true,
                statusNote = "${regime.label} • Base $10.00",
                circulatingSupply = dtraCirc,
                totalSupply = dtraTotal,
                deltaPercent = dtraDelta
            )
        )

        return DtraPriceOracleState(
            safethCashUsd = safethUsd,
            safethTokenUsd = sftUsd,
            dtraTokenUsd = dtraUsd,
            dtraBaseUsd = DtraPriceOracle.DTRA_BASE_USD,
            dtraDeltaPercent = dtraDelta,
            dtraCirculatingSupply = dtraCirc,
            dtraTotalSupply = dtraTotal,
            dtraTreasuryRemaining = dtraTotal.subtract(dtraCirc).max(BigInteger.ZERO),
            activeUserMarketDemandCount = demandOps,
            demandRegime = regime,
            quotes = quotes,
            safethUpdatedAtMs = safethUpdatedAt,
            safethNextUpdateAtMs = safethUpdatedAt + DtraPriceOracle.SAFETH_CASH_UPDATE_INTERVAL_MS,
            sftUpdatedAtMs = sftUpdatedAt,
            sftNextUpdateAtMs = sftUpdatedAt + DtraPriceOracle.SAFETH_TOKEN_UPDATE_INTERVAL_MS,
            dtraUpdatedAtMs = dtraUpdatedAt,
            dtraNextUpdateAtMs = dtraUpdatedAt + DtraPriceOracle.DTRA_TOKEN_UPDATE_INTERVAL_MS
        )
    }

    private fun persistOracleState(state: DtraPriceOracleState) {
        val cashQ = state.quoteForSymbol(DtraTokenRegistry.SAFETH_CASH.symbol)
        val sftQ = state.quoteForSymbol(DtraTokenRegistry.SAFETH_TOKEN.symbol)
        oracleCadencePrefs.edit()
            .putString("safeth_usd", state.safethCashUsd.toString())
            .putString("sft_usd", state.safethTokenUsd.toString())
            .putString("dtra_usd", state.dtraTokenUsd.toString())
            .putString("dtra_circ", state.dtraCirculatingSupply.toString())
            .putString("dtra_total", state.dtraTotalSupply.toString())
            .putString("safeth_total", (cashQ?.totalSupply ?: DtraTokenRegistry.SAFETH_CASH.genesisSupply).toString())
            .putString("safeth_circ", (cashQ?.circulatingSupply ?: BigInteger.ZERO).toString())
            .putString("sft_total", (sftQ?.totalSupply ?: DtraTokenRegistry.SAFETH_TOKEN.genesisSupply).toString())
            .putString("sft_circ", (sftQ?.circulatingSupply ?: BigInteger.ZERO).toString())
            .putInt("dtra_demand_ops", state.activeUserMarketDemandCount)
            .putString("demand_regime", state.demandRegime.name)
            .putLong("safeth_updated_at_ms", state.safethUpdatedAtMs)
            .putLong("sft_updated_at_ms", state.sftUpdatedAtMs)
            .putLong("dtra_updated_at_ms", state.dtraUpdatedAtMs)
            .apply()
    }

    // ==================== Privacy Default-ON Control ====================

    fun setPrivacyDefaultOn(enabled: Boolean) {
        privacyPrefs.edit().putBoolean(KEY_PRIVACY_DEFAULT_ON, enabled).apply()
        val msg = if (enabled) {
            "Default-ON Privacy restored: ML-LSAG DAG Ring Signatures + Stealth Addressing active."
        } else {
            "Warning: Switched to Public Traceable Mode. Future transactions will not attach Ring Confidentiality."
        }
        _uiState.update {
            it.copy(
                isPrivacyDefaultOn = enabled,
                statusMessage = msg
            )
        }
    }

    // ==================== Sovereign P2P Identity Profiles ====================

    fun switchLocalIdentity(peerId: String) {
        wipeAllEphemeralMessagesNow(silent = true)
        val switched = identityManager.switchProfile(peerId)
        activateIdentity(switched, "Switched sovereign P2P identity to ${switched.displayAlias}")
    }

    fun createLocalIdentity(displayAlias: String, emailAlias: String = "") {
        wipeAllEphemeralMessagesNow(silent = true)
        val created = identityManager.createNewProfile(displayAlias, emailAlias)
        activateIdentity(created, "Created new sovereign P2P identity '${created.displayAlias}'")
    }

    fun updateActiveIdentityAlias(displayAlias: String, emailAlias: String) {
        val updated = identityManager.updateActiveIdentityAlias(displayAlias, emailAlias)
        activateIdentity(updated, "Updated peer identity to ${updated.displayAlias}")
    }

    fun rotatePgpAndRingKeys() {
        val updated = identityManager.rotateActiveCryptographicKeys()
        activateIdentity(updated, "Rotated ML-DSA-65 PGP + ML-KEM-768 + DAG Ring keypairs.")
    }

    fun exportIdentityBackupJson(): String = identityManager.exportIdentityBackupJson()

    suspend fun buildFullRecoveryKey(passphrase: String = ""): Result<String> = withContext(Dispatchers.Default) {
        runCatching {
            val cleanPass = passphrase.trim()
            if (cleanPass.isNotEmpty() && cleanPass.length < 8) {
                throw IllegalArgumentException("Passphrase must be at least 8 characters (or leave blank for an unsigned passwordless recovery key).")
            }
            val identity = activeIdentityFlow.value
            val state = _uiState.value
            val knownAddrs = buildSet {
                add(identity.mainWalletAddress)
                if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
                addAll(state.knownWalletAddresses)
                addAll(knownWalletAddressesByPeer[identity.peerId].orEmpty())
            }
            val pinSha3 = if (identity.isTreasuryAdmin) {
                DtraTokenRegistry.computePublicKeySha3(identity.pgpPublicKeyBase64)
            } else {
                ""
            }
            val summaryBalances = buildMap {
                put("SAFETH", state.availableSafethCompactFormatted)
                state.allDtraTokenStates.forEach { st ->
                    val sym = st.spec.symbol.uppercase(Locale.US)
                    if (sym != "SAFETH") {
                        put(sym, DtraTokenRegistry.formatWholeUnits(state.displayWholeBalanceForSymbol(sym)))
                    }
                }
            }
            val bundle = repository.exportFullRecoveryBundle(
                identity = identity,
                knownAddresses = knownAddrs,
                pinnedAdminPubKeySha3 = pinSha3,
                summaryBalances = summaryBalances,
                includeImages = false
            )
            WalletRecoveryEngine.encodeRecoveryBundle(bundle, passphrase = cleanPass)
        }
    }

    fun exportRecoveryKeyToFile(context: Context, uri: Uri, passphrase: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, recoveryFeedbackMessage = "Preparing encrypted recovery backup…", recoveryFeedbackIsError = false) }
            buildFullRecoveryKey(passphrase).onSuccess { encoded ->
                val writeRes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encoded.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Could not open selected backup file for writing.")
                    }
                }
                writeRes.onSuccess {
                    val label = if (passphrase.trim().isNotEmpty()) "Password-encrypted" else "Signed"
                    val msg = "$label recovery backup saved! Keep this file safe to restore your wallet & balance after reinstalling."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            recoveryFeedbackMessage = msg,
                            recoveryFeedbackIsError = false,
                            statusMessage = msg
                        )
                    }
                }.onFailure { err ->
                    val msg = "Backup save failed: ${err.message ?: "Unknown error"}"
                    _uiState.update {
                        it.copy(isBusy = false, recoveryFeedbackMessage = msg, recoveryFeedbackIsError = true, statusMessage = msg)
                    }
                }
            }.onFailure { err ->
                val msg = err.message ?: "Failed to build recovery key."
                _uiState.update {
                    it.copy(isBusy = false, recoveryFeedbackMessage = msg, recoveryFeedbackIsError = true, statusMessage = msg)
                }
            }
        }
    }

    fun restoreWalletFromFile(context: Context, uri: Uri, passphrase: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, recoveryFeedbackMessage = "Reading backup file…", recoveryFeedbackIsError = false) }
            val readRes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("Could not read the selected backup file.")
                }
            }
            readRes.onSuccess { raw ->
                restoreWalletFromRecoveryKeyInternal(raw, passphrase)
            }.onFailure { err ->
                val msg = "Could not open backup file: ${err.message ?: "Unknown error"}"
                _uiState.update {
                    it.copy(isBusy = false, recoveryFeedbackMessage = msg, recoveryFeedbackIsError = true, statusMessage = msg)
                }
            }
        }
    }

    fun restoreWalletFromRecoveryKey(rawInput: String, passphrase: String = "") {
        viewModelScope.launch {
            restoreWalletFromRecoveryKeyInternal(rawInput, passphrase)
        }
    }

    private suspend fun restoreWalletFromRecoveryKeyInternal(rawInput: String, passphrase: String) {
        _uiState.update { it.copy(isBusy = true, recoveryFeedbackMessage = "Verifying private key & balance proof…", recoveryFeedbackIsError = false) }
        val decodedRes = withContext(Dispatchers.Default) {
            WalletRecoveryEngine.decodeRecoveryInput(rawInput, passphrase)
        }
        decodedRes.onFailure { err ->
            val msg = err.message ?: "Invalid recovery key or passphrase."
            _uiState.update {
                it.copy(isBusy = false, recoveryFeedbackMessage = msg, recoveryFeedbackIsError = true, statusMessage = msg)
            }
            return
        }
        val decoded = decodedRes.getOrThrow()
        when (decoded) {
            is DecodedRecoveryPayload.FullBundle -> {
                val bundle = decoded.bundle
                // Verify genesis pin only if no conflicting pin exists on device
                val restoredId = identityManager.importRestoredIdentity(
                    identity = bundle.identity,
                    verifiedAdminPinSha3 = bundle.pinnedAdminPubKeySha3.ifBlank { null }
                )
                val restoreRes = repository.restoreFromRecoveryBundle(bundle, restoredId)
                restoreRes.onSuccess { replacedFresh ->
                    if (bundle.knownAddresses.isNotEmpty()) {
                        rememberKnownAddresses(restoredId.peerId, *bundle.knownAddresses.toTypedArray())
                    }
                    lastPersistedBalanceSignature = ""
                    loadAddressPrefsForIdentity(restoredId)
                    availableProfilesFlow.value = identityManager.listProfiles()
                    activeIdentityFlow.value = restoredId
                    meshEngine.updateLocalSigningIdentity(
                        peerId = restoredId.peerId,
                        sigPublicKeyBase64 = restoredId.pgpPublicKeyBase64,
                        sigPrivateKeyBase64 = restoredId.pgpPrivateKeyBase64
                    )
                    meshEngine.updateLocalPeerInfo(toPeerSummary(restoredId))
                    triggerDandelionBroadcast()

                    val modeNote = if (replacedFresh) "with full verified ledger & balances" else "merged with existing device ledger"
                    val msg = "Wallet '${restoredId.displayAlias}' restored $modeNote! Check Upload & Wallet tabs for your updated balance."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            showWalletOnboarding = false,
                            recoveryFeedbackMessage = msg,
                            recoveryFeedbackIsError = false,
                            statusMessage = msg
                        )
                    }
                }.onFailure { err ->
                    val msg = "Ledger restore failed: ${err.message ?: "Invalid backup data"}"
                    _uiState.update {
                        it.copy(isBusy = false, recoveryFeedbackMessage = msg, recoveryFeedbackIsError = true, statusMessage = msg)
                    }
                }
            }

            is DecodedRecoveryPayload.IdentityOnly -> {
                // Verify if the restored key matches any genesis admin key already pinned in the local DB
                val existingBlocks = repository.loadCurrentBlocksAsc()
                val discoveredPin = existingBlocks
                    .sortedBy { it.index }
                    .asSequence()
                    .flatMap { it.records.sortedBy { r -> r.merkleIndex }.asSequence() }
                    .firstOrNull { !it.isTampered && it.recordType == RecordType.TOKEN_LAUNCH }
                    ?.let { DtraTokenRegistry.extractVerifiedEmbeddedAdminKeySha3(it.payload) }
                val restoredFp = DtraTokenRegistry.computePublicKeySha3(decoded.identity.pgpPublicKeyBase64)
                val matchedPin = if (!discoveredPin.isNullOrBlank() && discoveredPin.equals(restoredFp, ignoreCase = true)) {
                    discoveredPin
                } else null

                val restoredId = identityManager.importRestoredIdentity(
                    identity = decoded.identity,
                    verifiedAdminPinSha3 = matchedPin
                )
                lastPersistedBalanceSignature = ""
                activateIdentity(restoredId, "Restored keys for '${restoredId.displayAlias}'.")

                // Immediately recompute SQLCipher DB balances for the restored wallet so upgrades transfer seamlessly
                val syncSnap = repository.recomputeAndPersistAllBalancesWithSnapshot().getOrNull()
                val safethRow = syncSnap?.computation?.walletBalances?.firstOrNull {
                    (it.ownerUid == restoredId.peerId ||
                        it.walletAddress.equals(restoredId.mainWalletAddress, ignoreCase = true)) &&
                        it.symbol.equals(DtraTokenRegistry.SAFETH_CASH.symbol, ignoreCase = true)
                }
                val hasDbActivity = syncSnap?.computation?.ledgerEntries?.any {
                    it.accountId == restoredId.peerId ||
                        it.walletAddress.equals(restoredId.mainWalletAddress, ignoreCase = true)
                } == true || (safethRow != null && safethRow.tenThousandthsUnits != "0")

                val msg = if (hasDbActivity) {
                    val balText = safethRow?.formattedCompact ?: "0.00"
                    "Wallet '${restoredId.displayAlias}' migrated! Exact verified balance ($balText SAFETH) transferred from encrypted database."
                } else {
                    "Wallet keys & address (${restoredId.mainWalletAddress.take(18)}…) restored! Connect to a peer to sync balances, or import a .dtrabak / DTRA-KEY-V1 backup for offline history."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        showWalletOnboarding = false,
                        walletRecoveryPhrase = restoredId.recoveryPhrase,
                        walletExportablePrivateKey = restoredId.exportablePrivateKey,
                        recoveryFeedbackMessage = msg,
                        recoveryFeedbackIsError = false,
                        statusMessage = msg
                    )
                }
            }
        }
    }

    fun completeWalletOnboarding() {
        identityManager.markWalletSetupCompleted()
        _uiState.update {
            it.copy(
                showWalletOnboarding = false,
                walletRecoveryPhrase = activeIdentityFlow.value.recoveryPhrase,
                walletExportablePrivateKey = activeIdentityFlow.value.exportablePrivateKey
            )
        }
    }

    fun regenerateOnboardingWallet() {
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.Default) {
                identityManager.regenerateInitialWalletForOnboarding()
            }
            lastPersistedBalanceSignature = ""
            activateIdentity(fresh, "Generated new post-quantum wallet keys.")
            _uiState.update {
                it.copy(
                    walletRecoveryPhrase = fresh.recoveryPhrase,
                    walletExportablePrivateKey = fresh.exportablePrivateKey,
                    recoveryFeedbackMessage = null,
                    recoveryFeedbackIsError = false
                )
            }
        }
    }

    fun openWalletOnboarding() {
        _uiState.update {
            it.copy(
                showWalletOnboarding = true,
                recoveryFeedbackMessage = null,
                recoveryFeedbackIsError = false
            )
        }
    }

    fun clearRecoveryFeedback() {
        _uiState.update { it.copy(recoveryFeedbackMessage = null, recoveryFeedbackIsError = false) }
    }

    fun pinActiveIdentityAsTreasuryAdmin() {
        val state = _uiState.value
        val activeEmail = activeIdentityFlow.value.emailAlias.trim()
        val emailMatchesAdmin = activeEmail.equals(DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, ignoreCase = true)
        if (!emailMatchesAdmin && DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isEmpty()) {
            val msg = "Only the authorized genesis admin can pin the 1x P2P treasury admin key."
            _uiState.update { it.copy(statusMessage = msg, contractDeployMessage = msg, contractDeployIsError = true) }
            return
        }
        val pinned = identityManager.pinActiveIdentityAsTreasuryAdmin()
        if (pinned != null) {
            val fp = DtraTokenRegistry.computePublicKeySha3(pinned.pgpPublicKeyBase64)
            _uiState.update {
                it.copy(
                    isPinnedTreasuryAdmin = true,
                    adminPubKeyBase64 = pinned.pgpPublicKeyBase64,
                    hasAnyAdminPin = true
                )
            }
            activateIdentity(pinned, "Pinned genesis admin key locally: ${fp.take(16)}...")
        } else {
            val msg = if (DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()) {
                "Treasury admin key is already locked by the compiled PINNED_ADMIN_PUBKEY_SHA3 config."
            } else {
                "A genesis admin key is already pinned on this device."
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    private fun activateIdentity(identity: SovereignP2pIdentity, statusText: String) {
        loadAddressPrefsForIdentity(identity)
        availableProfilesFlow.value = identityManager.listProfiles()
        activeIdentityFlow.value = identity
        meshEngine.updateLocalSigningIdentity(
            peerId = identity.peerId,
            sigPublicKeyBase64 = identity.pgpPublicKeyBase64,
            sigPrivateKeyBase64 = identity.pgpPrivateKeyBase64
        )
        meshEngine.updateLocalPeerInfo(toPeerSummary(identity))
        viewModelScope.launch {
            repository.ensureSharedNetworkInitialized(
                ownerUid = identity.peerId,
                ownerLabel = identity.displayAlias,
                ownPeerSummary = toPeerSummary(identity)
            )
            triggerDandelionBroadcast()
            _uiState.update { it.copy(statusMessage = statusText) }
        }
    }

    // ==================== P2P Mesh & Dandelion++ ====================

    fun connectToP2pPeer(endpointOrUri: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = meshEngine.connectToPeer(endpointOrUri)
            res.onSuccess { peer ->
                repository.upsertPeerWallet(peer)
                triggerDandelionBroadcast()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedChatPeerId = if (it.selectedChatPeerId.isBlank()) peer.userId else it.selectedChatPeerId,
                        statusMessage = "Connected over encrypted P2P TCP to ${peer.displayName} (${peer.host}:${peer.port})."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "P2P connect failed: ${err.message ?: "Unreachable"}"
                    )
                }
            }
        }
    }

    fun refreshLanPeerDiscovery() {
        meshEngine.refreshLanDiscovery()
        viewModelScope.launch(Dispatchers.IO) {
            meshEngine.probeAndBindLocalOnionProxy()
        }
        _uiState.update { it.copy(statusMessage = "Scanning LAN (NSD) & re-checking Orbot/I2P SOCKS5 proxy…") }
    }

    /**
     * Probes local Orbot/Tor (:9050 / [::1]:9050 / :9150) and I2P (:4447) via a real RFC 1928
     * SOCKS5 handshake. When [launchOrbotIfNeeded] is true and Orbot is installed, sends Orbot's
     * START broadcast and polls until Tor finishes binding.
     */
    fun probeOrbotProxy(launchOrbotIfNeeded: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val bound = meshEngine.probeAndBindLocalOnionProxy()
            if (bound != null) {
                if (launchOrbotIfNeeded) {
                    _uiState.update { it.copy(statusMessage = "Connected via ${bound.label}") }
                }
                return@launch
            }
            if (!launchOrbotIfNeeded) return@launch

            val app = getApplication<Application>()
            val orbotInstalled = OrbotHelper.isOrbotInstalled(app)
            if (!orbotInstalled) {
                val openedPlayStore = withContext(Dispatchers.Main) {
                    OrbotHelper.openOrbotPlayStore(app)
                }
                _uiState.update {
                    it.copy(
                        statusMessage = if (openedPlayStore) {
                            "Orbot not installed — opening Google Play Store to download Orbot."
                        } else {
                            "Orbot (org.torproject.android) not installed. Install Orbot from Google Play to enable Tor :9050 overlay routing."
                        }
                    )
                }
                return@launch
            }

            OrbotHelper.requestStartOrbot(app)
            _uiState.update { it.copy(statusMessage = "Starting Orbot Tor proxy… waiting for :9050") }

            var connected = false
            for (attempt in 1..12) {
                delay(1_500L)
                val cfg = meshEngine.probeAndBindLocalOnionProxy()
                if (cfg != null) {
                    _uiState.update { it.copy(statusMessage = "Orbot connected: ${cfg.label}") }
                    connected = true
                    break
                }
            }
            if (!connected) {
                OrbotHelper.openOrbotApp(app)
                _uiState.update {
                    it.copy(statusMessage = "Opened Orbot — tap Connect inside Orbot, then return to DTRA Quantum.")
                }
            }
        }
    }

    private fun triggerDandelionBroadcast() {
        viewModelScope.launch {
            val id = activeIdentityFlow.value
            val snap = repository.exportP2pSnapshot(id.peerId, id.displayAlias)
            meshEngine.broadcastSnapshotWithDandelion(snap).onFailure { err ->
                if (err is UnboundPrivateTransportException) {
                    _uiState.update { it.copy(statusMessage = err.message) }
                }
            }
        }
    }

    // ==================== Ephemeral PGP Encrypted P2P Messaging (RAM-Only) ====================

    fun selectChatPeer(peerId: String) {
        val now = System.currentTimeMillis()
        ephemeralMessagesFlow.update { list ->
            list.map { msg ->
                if (msg.peerId == peerId && !msg.isOutgoing && !msg.isRead) {
                    val nextExpiry = if (msg.burnAfterRead) {
                        minOf(msg.expiresAtMillis, now + 5_000L)
                    } else {
                        msg.expiresAtMillis
                    }
                    msg.copy(
                        isRead = true,
                        expiresAtMillis = nextExpiry,
                        remainingSeconds = ((nextExpiry - now + 999L) / 1000L).coerceAtLeast(1L)
                    )
                } else msg
            }
        }
        _uiState.update { it.copy(selectedChatPeerId = peerId, chatStatusMessage = null) }
    }

    fun setChatTtl(ttlMillis: Long) {
        _uiState.update { it.copy(selectedChatTtlMillis = PgpMessageEngine.clampTtlMillis(ttlMillis)) }
    }

    fun setChatBurnAfterRead(enabled: Boolean) {
        _uiState.update { it.copy(chatBurnAfterRead = enabled) }
    }

    fun sweepExpiredMessagesNow() {
        tickEphemeralExpiries()
    }

    fun sendEphemeralPgpMessage(recipientPeerOrInvite: String, messageTextChars: CharArray) {
        if (messageTextChars.isEmpty() || String(messageTextChars).isBlank()) {
            PgpMessageEngine.wipeCharArray(messageTextChars)
            _uiState.update {
                it.copy(chatStatusMessage = "Enter a private message before encrypting.", chatStatusIsError = true)
            }
            return
        }
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val ttl = PgpMessageEngine.clampTtlMillis(state.selectedChatTtlMillis)
        val burn = state.chatBurnAfterRead

        viewModelScope.launch {
            val parsedInvite = P2pInviteCodec.parse(recipientPeerOrInvite)
            var targetPeer: PeerWalletSummary? = if (parsedInvite != null) {
                val res = meshEngine.connectToPeer(recipientPeerOrInvite)
                res.getOrNull()?.also { repository.upsertPeerWallet(it) } ?: parsedInvite.peer
            } else {
                state.peerWallets.find { it.userId == recipientPeerOrInvite }
                    ?: state.peerWallets.find { it.userId == state.selectedChatPeerId }
                    ?: meshEngine.discoveredPeers.value.find { it.userId == recipientPeerOrInvite }
            }

            if (targetPeer == null || targetPeer.kemPublicKeyBase64.isBlank()) {
                PgpMessageEngine.wipeCharArray(messageTextChars)
                _uiState.update {
                    it.copy(
                        chatStatusMessage = "Select a connected P2P peer (with ML-KEM-768 key) or paste their dtra-peer:// invite link.",
                        chatStatusIsError = true
                    )
                }
                return@launch
            }

            val outgoingCopy = messageTextChars.copyOf()
            val sealRes = withContext(Dispatchers.Default) {
                runCatching {
                    PgpMessageEngine.sealPgpMessage(
                        senderPeerId = identity.peerId,
                        senderAlias = identity.displayAlias,
                        senderPgpKey = identity.toPgpStyleKeyPair(),
                        recipientPeerId = targetPeer.userId,
                        recipientKeyId = targetPeer.pgpKeyId.ifBlank { "0xPEER" },
                        recipientKemPublicKeyBase64 = targetPeer.kemPublicKeyBase64,
                        plaintextChars = messageTextChars,
                        ttlMillis = ttl,
                        burnAfterRead = burn
                    )
                }.also {
                    PgpMessageEngine.wipeCharArray(messageTextChars)
                }
            }

            sealRes.onSuccess { armoredEnvelope ->
                val sendRes = meshEngine.sendEncryptedPgpMessage(targetPeer.userId, armoredEnvelope)
                sendRes.onSuccess { deliveryNote ->
                    val now = System.currentTimeMillis()
                    val cappedExpiry = minOf(armoredEnvelope.expiresAtMillis, now + PgpMessageEngine.MAX_TTL_MILLIS)
                    val uiMsg = EphemeralPgpMessageUi(
                        messageId = armoredEnvelope.messageId,
                        peerId = targetPeer.userId,
                        peerAlias = targetPeer.displayName,
                        senderPgpKeyId = identity.pgpKeyId,
                        isOutgoing = true,
                        pgpSignatureVerified = true,
                        sentAtMillis = armoredEnvelope.sentAtMillis,
                        ttlMillis = armoredEnvelope.ttlMillis,
                        expiresAtMillis = cappedExpiry,
                        remainingSeconds = ((cappedExpiry - now + 999L) / 1000L).coerceAtLeast(1L),
                        burnAfterRead = burn,
                        isRead = true,
                        buffer = EphemeralPlaintextBuffer(outgoingCopy)
                    )
                    ephemeralMessagesFlow.update { it + uiMsg }
                    _uiState.update {
                        it.copy(
                            selectedChatPeerId = targetPeer.userId,
                            chatStatusMessage = deliveryNote,
                            chatStatusIsError = false
                        )
                    }
                }.onFailure { err ->
                    PgpMessageEngine.wipeCharArray(outgoingCopy)
                    _uiState.update {
                        it.copy(
                            chatStatusMessage = err.message ?: "Failed direct P2P TCP delivery.",
                            chatStatusIsError = true
                        )
                    }
                }
            }.onFailure { err ->
                PgpMessageEngine.wipeCharArray(outgoingCopy)
                _uiState.update {
                    it.copy(
                        chatStatusMessage = err.message ?: "PGP encryption failed.",
                        chatStatusIsError = true
                    )
                }
            }
        }
    }

    fun eraseEphemeralMessageNow(messageId: String) {
        val target = ephemeralMessagesFlow.value.find { it.messageId == messageId } ?: return
        target.buffer.wipe()
        ephemeralMessagesFlow.update { list -> list.filterNot { it.messageId == messageId } }
        val id = activeIdentityFlow.value
        viewModelScope.launch {
            meshEngine.sendChatWipeSignal(
                ChatWipeSignal(
                    messageId = messageId,
                    senderPeerId = id.peerId,
                    recipientPeerId = target.peerId,
                    wipeAllThread = false
                )
            )
        }
        _uiState.update {
            it.copy(
                chatStatusMessage = "Message overwritten in RAM & erased with zero traces.",
                chatStatusIsError = false
            )
        }
    }

    fun wipeConversationNow(peerId: String) {
        ephemeralMessagesFlow.update { list ->
            val (toWipe, keep) = list.partition { it.peerId == peerId }
            toWipe.forEach { it.buffer.wipe() }
            keep
        }
        val id = activeIdentityFlow.value
        viewModelScope.launch {
            meshEngine.sendChatWipeSignal(
                ChatWipeSignal(
                    messageId = "",
                    senderPeerId = id.peerId,
                    recipientPeerId = peerId,
                    wipeAllThread = true
                )
            )
        }
        _uiState.update {
            it.copy(
                chatStatusMessage = "Conversation zeroed in RAM on both sides.",
                chatStatusIsError = false
            )
        }
    }

    fun wipeAllEphemeralMessagesNow(silent: Boolean = false) {
        val snapshot = ephemeralMessagesFlow.value
        snapshot.forEach { it.buffer.wipe() }
        ephemeralMessagesFlow.value = emptyList()
        if (!silent) {
            _uiState.update {
                it.copy(
                    chatStatusMessage = "Panic Wipe: All ephemeral PGP buffers overwritten with zeros.",
                    chatStatusIsError = false
                )
            }
        }
    }

    /**
     * Explicit user-initiated Panic Wipe button action:
     * charges a 1 Safeth Token (1 SFT) fee sent to [DtraTransactionPolicy.TEAM_RESERVE_ADDRESS]
     * and only wipes RAM buffers after the fee transaction succeeds.
     * Automatic lifecycle/duress wipes continue using [wipeAllEphemeralMessagesNow(silent = true)].
     */
    fun panicWipeAllMessagesWithTeamFee() {
        val state = _uiState.value
        if (state.isBusy) return
        val identity = activeIdentityFlow.value
        val feeSpec = DtraTokenRegistry.SAFETH_TOKEN
        val feeAmount = DtraTransactionPolicy.PANIC_WIPE_FEE_SFT
        val teamAddress = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull()
            ?: run {
                _uiState.update {
                    it.copy(
                        chatStatusMessage = "Validator nodes are still initializing — please try Panic Wipe again in a moment.",
                        chatStatusIsError = true
                    )
                }
                return
            }

        val sftTreasuryBal = if (state.isTokenAdmin) {
            state.launchedTokenState(feeSpec.symbol)?.takeIf { it.isLaunched }?.treasuryBalance ?: BigInteger.ZERO
        } else {
            BigInteger.ZERO
        }
        val useTreasury = state.isTokenAdmin && sftTreasuryBal >= feeAmount

        val transferLegs = mutableListOf<Pair<String, BigInteger>>()
        var totalOwned = BigInteger.ZERO
        if (!useTreasury) {
            val candidateAddresses = buildList {
                if (state.walletAddress.isNotBlank()) add(state.walletAddress)
                if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
                addAll(state.knownWalletAddresses)
            }.distinctBy { it.lowercase(Locale.US) }

            val addressBalances = candidateAddresses.map { addr ->
                addr to (DtraTokenRegistry.deriveReceivedTokenBalances(state.blocks, setOf(addr))[feeSpec.symbol] ?: BigInteger.ZERO)
            }.filter { it.second > BigInteger.ZERO }

            totalOwned = addressBalances.fold(BigInteger.ZERO) { acc, (_, bal) -> acc.add(bal) }
            var remaining = feeAmount
            for ((addr, bal) in addressBalances.sortedByDescending { it.second }) {
                if (remaining <= BigInteger.ZERO) break
                val take = bal.min(remaining)
                if (take > BigInteger.ZERO) {
                    transferLegs.add(addr to take)
                    remaining = remaining.subtract(take)
                }
            }
            if (remaining > BigInteger.ZERO || transferLegs.isEmpty()) {
                val availableLabel = DtraTokenRegistry.formatWholeUnits(
                    if (state.isTokenAdmin) sftTreasuryBal.add(totalOwned) else totalOwned
                )
                _uiState.update {
                    it.copy(
                        chatStatusMessage = "Panic Wipe requires ${DtraTransactionPolicy.PANIC_WIPE_FEE_LABEL} (${availableLabel} SFT available) to send to team reserve.",
                        chatStatusIsError = true
                    )
                }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, chatStatusMessage = null, chatStatusIsError = false) }
            val res = if (useTreasury) {
                repository.sendFromTreasuryControlWallet(
                    spec = feeSpec,
                    amount = feeAmount,
                    recipientAddress = teamAddress,
                    paymentRef = "Panic Wipe Fee",
                    memo = "Panic Wipe ${DtraTransactionPolicy.PANIC_WIPE_FEE_LABEL} fee to team reserve",
                    signerNodeId = caller.id,
                    txAddress = state.activeRandomDtraAddress,
                    executeZkPrivacy = state.isPrivacyDefaultOn,
                    ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                    peerRingKeys = peerRingMembersFromState(state),
                    recipientKemPublicKeyBase64 = findRecipientKemKey(teamAddress, state.peerWallets),
                    adminPublicKeyBase64 = identity.pgpPublicKeyBase64,
                    adminPrivateKeyBase64 = identity.pgpPrivateKeyBase64
                )
            } else {
                repository.sendPeerTokensMultiSource(
                    spec = feeSpec,
                    transferLegs = transferLegs,
                    recipientAddress = teamAddress,
                    memo = "Panic Wipe ${DtraTransactionPolicy.PANIC_WIPE_FEE_LABEL} fee to team reserve",
                    signerNodeId = caller.id,
                    txAddress = state.activeRandomDtraAddress,
                    executeZkPrivacy = state.isPrivacyDefaultOn,
                    ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                    peerRingKeys = peerRingMembersFromState(state),
                    recipientKemPublicKeyBase64 = findRecipientKemKey(teamAddress, state.peerWallets)
                )
            }
            res.onSuccess { round ->
                wipeAllEphemeralMessagesNow(silent = true)
                triggerDandelionBroadcast()
                val okMsg = "Panic Wipe complete: All ephemeral PGP buffers zeroed. ${DtraTransactionPolicy.PANIC_WIPE_FEE_LABEL} fee sent to team reserve (Round #${round.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        chatStatusMessage = okMsg,
                        chatStatusIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        chatStatusMessage = err.message ?: "Panic Wipe fee payment failed. Messages were not wiped.",
                        chatStatusIsError = true
                    )
                }
            }
        }
    }

    private fun tickEphemeralExpiries() {
        val current = ephemeralMessagesFlow.value
        if (current.isEmpty()) return
        val now = System.currentTimeMillis()
        var changed = false
        val next = mutableListOf<EphemeralPgpMessageUi>()
        for (msg in current) {
            if (now >= msg.expiresAtMillis) {
                msg.buffer.wipe()
                changed = true
            } else {
                val remSec = ((msg.expiresAtMillis - now + 999L) / 1000L).coerceAtLeast(1L)
                if (remSec != msg.remainingSeconds) {
                    changed = true
                    next.add(msg.copy(remainingSeconds = remSec))
                } else {
                    next.add(msg)
                }
            }
        }
        if (changed) {
            ephemeralMessagesFlow.value = next
        }
    }

    private fun applyRemoteWipeSignal(sig: ChatWipeSignal) {
        ephemeralMessagesFlow.update { list ->
            val (wipeList, keep) = if (sig.wipeAllThread) {
                list.partition { it.peerId == sig.senderPeerId }
            } else {
                list.partition { it.messageId == sig.messageId }
            }
            wipeList.forEach { it.buffer.wipe() }
            keep
        }
    }

    // ==================== Core Ledger, Marketplace, Escrow, Tokens, Contracts ====================

    fun selectPlatform(platform: DataSourcePlatform) {
        _uiState.update { it.copy(selectedPlatform = platform) }
    }

    fun selectSignerNode(nodeId: String) {
        _uiState.update { it.copy(selectedSignerNodeId = nodeId) }
    }

    fun importCsvFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            try {
                val fileName = resolveFileName(context, uri)
                val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: throw IllegalStateException("Unable to read selected CSV file.")

                val result = CsvDataProcessor.parseCsv(fileName = fileName, rawCsvText = rawText, selectedPlatform = null)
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
                    _uiState.update { it.copy(isBusy = false, statusMessage = err.message ?: "CSV parse error.") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, statusMessage = e.message ?: "Failed to read CSV.") }
            }
        }
    }

    fun submitPreviewToMempool() {
        val state = _uiState.value
        val preview = state.csvPreview ?: return
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val signerNode = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        val identity = activeIdentityFlow.value
        val txAddr = state.activeRandomDtraAddress

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val t0 = System.nanoTime()
            val result = repository.submitAndSettleCsvInstant(
                preview = preview,
                signerNodeId = signerNode.id,
                txAddress = txAddr,
                isPrivate = state.isPrivacyDefaultOn,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state)
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            result.onSuccess { (record, sealedBlock) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(ContractCallKind.VALID_CSV_SETTLEMENT, signerNode, record.payloadSha3)
                }
                triggerDandelionBroadcast()
                val ringNote = if (record.dagRingProofJson != null) " • ML-LSAG Ring Shielded" else ""
                _uiState.update {
                    val nextAddr = rotateAndPersistRandomAddress(it.activeRandomDtraAddress)
                    it.copy(
                        isBusy = false,
                        csvPreview = null,
                        contractState = updatedContract,
                        activeRandomDtraAddress = nextAddr,
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        statusMessage = "P2P DAG finality in ${"%.1f".format(elapsedMs)} ms (Round #${sealedBlock?.consensusRound ?: 0})$ringNote • +${formatSafeth(record.contributionCredits)}"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message ?: "Submit failed") }
            }
        }
    }

    fun rotateRandomDtraAddress() {
        val next = rotateAndPersistRandomAddress()
        _uiState.update {
            it.copy(
                activeRandomDtraAddress = next,
                knownWalletAddresses = knownWalletAddressesFlow.value,
                statusMessage = "Generated fresh stealth DTRA address: $next"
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
        val extraSpecs = state.customTokenStates.map { it.spec }
        val symbol = DtraTokenRegistry.symbolForWalletLabel(selectedTokenName, extraSpecs)
        val tokenState = state.launchedTokenState(symbol)
        val isCustomToken = tokenState?.spec?.isCustomOnboarded == true
        val cleanedNumberText = amountSafethText.trim().replace(",", "").replace("_", "")
        val wholeAmountNormalized = DtraTokenRegistry.parseWholeOrZeroDecimalAmount(cleanedNumberText)

        if (state.isTokenAdmin && !isCustomToken) {
            if (tokenState?.isLaunched == true && wholeAmountNormalized != null) {
                val effectiveMemo = if (isPrivate) "[DAG-Ring-Shielded] ${memo.ifBlank { "Private $symbol distribution" }}" else memo.ifBlank { "Direct $symbol distribution" }
                sendFromAdminTreasuryControlWallet(
                    symbol = symbol,
                    rawAmountText = wholeAmountNormalized.toString(),
                    recipientAddress = cleanRecipient,
                    paymentRef = if (isPrivate) "DAG-Ring Send ($selectedTokenName)" else "Wallet Send ($selectedTokenName)",
                    memo = effectiveMemo,
                    executeZkPrivacy = isPrivate
                )
                return
            }
        } else {
            val receivedForSymbol = state.receivedTokenBalances[symbol] ?: BigInteger.ZERO
            val shouldRoutePeerToken = isCustomToken ||
                symbol != DtraTokenRegistry.SAFETH_CASH.symbol ||
                (wholeAmountNormalized != null && receivedForSymbol >= wholeAmountNormalized)
            if (shouldRoutePeerToken) {
                if (wholeAmountNormalized == null) {
                    val msg = "Enter a whole number amount (1 or more) to send."
                    _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
                    return
                }
                val effectiveMemo = if (isPrivate) "[DAG-Ring-Shielded] ${memo.ifBlank { "Private P2P $symbol transfer" }}" else memo.ifBlank { "P2P $symbol transfer" }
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
        val totalRequiredUnitsBig = BigInteger.valueOf(microAmount)
            .multiply(BigInteger.TEN)
            .add(BigInteger.valueOf(DtraTransactionPolicy.TEAM_FEE_TEN_THOUSANDTHS))
        if (totalRequiredUnitsBig > state.availableSafethTenThousandthsBig) {
            val msg = "Insufficient SAFETH balance (${state.availableSafethExactFormatted} available)."
            _uiState.update { it.copy(statusMessage = msg, walletSendMessage = msg, walletSendIsError = true) }
            return
        }
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val signerNode = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        val identity = activeIdentityFlow.value
        val txAddr = state.activeRandomDtraAddress
        val effectiveMemo = if (isPrivate) "[DAG-Ring-Shielded] ${memo.ifBlank { "Private SAFETH transfer" }}" else memo.ifBlank { "Instant SAFETH transfer" }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, walletSendMessage = null, walletSendIsError = false) }
            val t0 = System.nanoTime()
            val recipientKem = findRecipientKemKey(cleanRecipient, state.peerWallets)
            val result = repository.submitAndSettleMicropaymentInstant(
                recipientAddress = cleanRecipient,
                microSafethAmount = microAmount,
                memo = effectiveMemo,
                signerNodeId = signerNode.id,
                txAddress = txAddr,
                isPrivate = isPrivate,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state),
                recipientKemPublicKeyBase64 = recipientKem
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
                triggerDandelionBroadcast()
                val modeLabel = if (isPrivate) "DAG-Ring Shielded" else "Sent"
                val okMsg = if (sealedBlock != null) {
                    "$modeLabel ${formatSafeth(microAmount)} -> ${cleanRecipient.take(16)}… on Round #${sealedBlock.consensusRound} (${"%.1f".format(elapsedMs)} ms)."
                } else {
                    "$modeLabel ${formatSafeth(microAmount)} -> ${cleanRecipient.take(16)}… queued in mempool (pending BFT seal; balance deducted)."
                }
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
                val errMsg = "Send failed: ${err.message}"
                _uiState.update { it.copy(isBusy = false, statusMessage = errMsg, walletSendMessage = errMsg, walletSendIsError = true) }
            }
        }
    }

    fun regenerateUserPgpKey() {
        rotatePgpAndRingKeys()
    }

    fun sealCapturedItemPhoto(sourceFile: File) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            val res = ImageNftVault.sealCapturedImageToVault(getApplication(), sourceFile, "prod_nft_${UUID.randomUUID().toString().take(8)}")
            res.onSuccess { sealed ->
                _uiState.update { it.copy(isBusy = false, capturedItemImage = sealed, statusMessage = "Product image sealed in private vault.") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun sealUploadedProductPhoto(context: Context, imageUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            val res = ImageNftVault.sealImageUriToVault(context, imageUri, "prod_upload_${UUID.randomUUID().toString().take(8)}")
            res.onSuccess { sealed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = sealed,
                        marketFeedbackMessage = "Uploaded product image sealed in FLAG_SECURE vault.",
                        marketFeedbackIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = err.message, marketFeedbackIsError = true) }
            }
        }
    }

    fun generateProductArtworkForListing(title: String, category: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val cleanTitle = title.trim().ifBlank { "$category Verified Product" }
            val cleanCategory = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
            val res = runCatching {
                ImageNftVault.ensureSeededItemArtwork(
                    context = getApplication(),
                    fileKey = "prod_card_${UUID.randomUUID().toString().take(8)}",
                    title = cleanTitle,
                    subtitle = "$cleanCategory • P2P Verified Listing",
                    accentHex = 0xFF006D77.toInt()
                )
            }
            res.onSuccess { sealed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = sealed,
                        marketFeedbackMessage = "Generated cryptographic Product Card image — ready to publish.",
                        marketFeedbackIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = err.message, marketFeedbackIsError = true) }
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
        state.marketplaceItems.find { it.nftTokenId == tokenId }?.let { fromItem ->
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
        val sealedImg = state.capturedItemImage ?: run {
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
        val cleanCategory = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
        val microPrice = kotlin.math.round(priceDouble * 1000.0).toLong().coerceIn(1L, 1_000_000_000L)
        val identity = activeIdentityFlow.value

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val localNodes = _uiState.value.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
            val signerNode = selectMarketSigner(localNodes, _uiState.value.selectedSignerNodeId) ?: run {
                val msg = "Validator nodes syncing; please retry."
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = msg, marketFeedbackIsError = true) }
                return@launch
            }
            val txAddr = _uiState.value.activeRandomDtraAddress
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
            val res = repository.createMarketplaceListingWithImageNft(
                title = cleanTitle,
                description = description.trim().ifBlank { "Verified $cleanCategory product held in tracking+feedback HTLC escrow ($COPYRIGHT_SAFETH_MINISTRIES)." },
                category = cleanCategory,
                priceMicroSafeth = microPrice,
                sellerName = if (isAnonymous) "Anonymous ZK Peer" else identity.displayAlias,
                sellerAddress = if (isAnonymous) "dtra-pq1zk0000000000" else txAddr,
                sellerPgpKeyId = identity.pgpKeyId,
                sealedImage = sealedImg,
                mintedNft = mintedNft,
                signerNodeId = signerNode.id,
                sellerUid = identity.peerId,
                isAnonymous = isAnonymous,
                txAddress = txAddr,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(_uiState.value)
            )
            res.onSuccess { (item, nft, blk) ->
                triggerDandelionBroadcast()
                val okMsg = if (isAnonymous) {
                    "Listed '${item.title}' with DAG Ring Privacy (Round #${blk?.consensusRound ?: 0})."
                } else {
                    "Listed '${item.title}' publicly with Product NFT ${nft.tokenId}."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = null,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        knownWalletAddresses = knownWalletAddressesFlow.value,
                        marketListingCreatedCount = it.marketListingCreatedCount + 1,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = err.message, marketFeedbackIsError = true) }
            }
        }
    }

    fun removeMarketplaceListing(itemId: String) {
        val item = _uiState.value.marketplaceItems.find { it.id == itemId } ?: return
        if (item.sellerUid != _uiState.value.currentUid || item.status != ListingStatus.AVAILABLE) {
            val msg = "Only available listings created by your profile can be removed."
            _uiState.update { it.copy(marketFeedbackMessage = msg, marketFeedbackIsError = true) }
            return
        }
        viewModelScope.launch {
            repository.deleteMarketplaceListing(itemId).onSuccess {
                triggerDandelionBroadcast()
                _uiState.update { it.copy(marketFeedbackMessage = "Removed '${item.title}' from marketplace.", marketFeedbackIsError = false) }
            }
        }
    }

    fun buyWithBitcoinStyleEscrow(item: MarketplaceItem) {
        val state = _uiState.value
        if (item.sellerUid == state.currentUid) {
            _uiState.update { it.copy(marketFeedbackMessage = "Switch to another peer profile or device to buy your own listing.", marketFeedbackIsError = true) }
            return
        }
        val requiredUnits = item.priceMicroSafeth * 10L + DtraTransactionPolicy.TEAM_FEE_TEN_THOUSANDTHS
        if (requiredUnits > state.availableSafethTenThousandths) {
            _uiState.update { it.copy(marketFeedbackMessage = "Insufficient SAFETH Cash (${state.availableSafethExactFormatted} available).", marketFeedbackIsError = true) }
            return
        }
        val identity = activeIdentityFlow.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: return
        val txAddr = state.activeRandomDtraAddress

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, marketFeedbackMessage = null, marketFeedbackIsError = false) }
            val res = repository.buyItemWithEscrow(
                item = item,
                buyerAddress = txAddr,
                buyerPgpKey = identity.toPgpStyleKeyPair(),
                signerNodeId = signerNode.id,
                buyerUid = identity.peerId,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state),
                isPrivate = state.isPrivacyDefaultOn
            )
            res.onSuccess { (escrow, _) ->
                triggerDandelionBroadcast()
                val okMsg = "Escrow ${escrow.id} locked in P2P HTLC Vault."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        marketEscrowCreatedCount = it.marketEscrowCreatedCount + 1,
                        marketFeedbackMessage = okMsg,
                        marketFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = err.message, marketFeedbackIsError = true) }
            }
        }
    }

    fun updateEscrowTrackingDelivered(escrowId: String, carrier: String, trackingNumber: String, isDelivered: Boolean) {
        val state = _uiState.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ok = repository.updateEscrowTrackingDelivered(escrowId, carrier, trackingNumber, isDelivered, signerNode.id)
            if (ok) triggerDandelionBroadcast()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    marketFeedbackMessage = if (ok && isDelivered) "Tracking marked DELIVERED — Buyer can now release with PGP." else "Tracking updated.",
                    marketFeedbackIsError = !ok
                )
            }
        }
    }

    fun submitEscrowFeedback(escrowId: String, isPositive: Boolean, stars: Int, comment: String) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = repository.submitFeedbackAndSettleEscrow(
                escrowId = escrowId,
                isPositive = isPositive,
                stars = stars,
                comment = comment,
                buyerPgpKey = identity.toPgpStyleKeyPair(),
                signerNodeId = signerNode.id,
                isPrivate = state.isPrivacyDefaultOn,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state)
            )
            res.onSuccess { (settled, _) ->
                triggerDandelionBroadcast()
                val msg = if (isPositive) {
                    "Positive feedback ($stars★) + PGP release settled ${formatSafeth(settled.amountMicroSafeth)} — all tracking data deleted!"
                } else {
                    "Negative feedback recorded — Escrow held in Disputed state."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        marketFeedbackMessage = msg,
                        marketFeedbackIsError = false,
                        statusMessage = msg
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = err.message, marketFeedbackIsError = true) }
            }
        }
    }

    fun refundEscrow(escrowId: String) {
        val state = _uiState.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode && it.sigPrivateKeyBase64.isNotBlank() }
        val signerNode = selectMarketSigner(localNodes, state.selectedSignerNodeId) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.refundEscrow(escrowId, signerNode.id).onSuccess { (refunded, _) ->
                triggerDandelionBroadcast()
                val okMsg = "Escrow ${refunded.id} refunded ${formatSafeth(refunded.amountMicroSafeth)} to Buyer."
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = okMsg, marketFeedbackIsError = false, statusMessage = okMsg) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, marketFeedbackMessage = err.message, marketFeedbackIsError = true) }
            }
        }
    }

    fun sealPendingRound() {
        viewModelScope.launch {
            repository.sealPendingRound(_uiState.value.selectedSignerNodeId)
            triggerDandelionBroadcast()
            _uiState.update { it.copy(statusMessage = "DAG round sealed & propagated via Dandelion++ P2P mesh.") }
        }
    }

    fun toggleNodeOnline(nodeId: String) {
        val node = _uiState.value.validators.find { it.id == nodeId } ?: return
        if (!node.isLocalDeviceNode) {
            _uiState.update { it.copy(statusMessage = "Remote peer nodes are managed by ${node.ownerLabel}.") }
            return
        }
        viewModelScope.launch {
            repository.toggleNodeOnline(nodeId)
            triggerDandelionBroadcast()
        }
    }

    fun rotateNodeKemKey(nodeId: String) {
        val node = _uiState.value.validators.find { it.id == nodeId } ?: return
        if (!node.isLocalDeviceNode) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val updated = repository.rotateNodeKemKey(nodeId)
            triggerDandelionBroadcast()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = updated?.let { u -> "Rotated ML-KEM-768 key for ${u.name}." }
                )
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
                    statusMessage = "ML-KEM-768 gossip tunnel verified in ${"%.2f".format(res.durationMs)} ms."
                )
            }
        }
    }

    fun encryptBuyerPackage(pkg: BuyerDatasetPackage) {
        val state = _uiState.value
        val holder = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline } ?: state.validators.firstOrNull() ?: return
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isBusy = true) }
            val result = DltConsensusEngine.encryptBuyerBundle(pkg, state.blocks, holder)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    lastBuyerBundleResult = result,
                    statusMessage = "Encrypted ${pkg.platform.displayName} buyer bundle with ML-KEM-768."
                )
            }
        }
    }

    fun launchAllSmartContracts() {
        val state = _uiState.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull()
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update { it.copy(contractDeployMessage = msg, contractDeployIsError = true, statusMessage = msg) }
                return
            }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, contractDeployMessage = "Deploying 5 smart contracts onto P2P DAG…", contractDeployIsError = false) }
            repository.launchSmartContractsSuite(caller.id).onSuccess { round ->
                val updated = withContext(Dispatchers.Default) {
                    contractEngine.launchAllContractsOnDlt(caller, round.consensusRound)
                }
                triggerDandelionBroadcast()
                val okMsg = "5/5 Encrypted Smart Contracts deployed on Round #${round.consensusRound}."
                _uiState.update {
                    it.copy(isBusy = false, contractState = updated, statusMessage = okMsg, contractDeployMessage = okMsg, contractDeployIsError = false)
                }
            }.onFailure { err ->
                val msg = err.message ?: "Contract deploy failed"
                _uiState.update { it.copy(isBusy = false, contractDeployMessage = msg, contractDeployIsError = true, statusMessage = msg) }
            }
        }
    }

    fun resetAndRedeploySmartContracts() {
        val state = _uiState.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        val eligibleSigners = state.validators
            .filter { it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
            .distinctBy { it.id }
        val localPeerId = activeIdentityFlow.value.peerId
        val liveRemotePeers = meshEngine.discoveredPeers.value
            .filter { it.isOnline && it.isDirectTcpConnected }
        val channelAuthenticatedIds = meshEngine.getAuthenticatedPeerIds()
        val authenticatedLivePeerIds = buildSet {
            if (localPeerId.isNotBlank()) add(localPeerId)
            add("local-device")
            liveRemotePeers.forEach {
                if (it.userId.isNotBlank() && it.userId in channelAuthenticatedIds) add(it.userId)
            }
        }
        val peerEndpointsByPeerId = buildMap {
            if (localPeerId.isNotBlank()) put(localPeerId, "local-device")
            put("local-device", "local-device")
            liveRemotePeers.forEach { peer ->
                if (peer.userId.isNotBlank() && peer.host.isNotBlank()) {
                    put(peer.userId, peer.host.trim().lowercase())
                }
            }
        }
        val distinctDevices = eligibleSigners
            .map { DtraSmartContractEngine.resolveDevicePeerId(it) }
            .filter { it in authenticatedLivePeerIds }
            .map { peerEndpointsByPeerId[it]?.ifBlank { it } ?: it }
            .distinct()
        if (distinctDevices.size < DtraSmartContractEngine.THRESHOLD_RESET_QUORUM) {
            val errMsg = "Mainnet reset blocked: requires ${DtraSmartContractEngine.THRESHOLD_RESET_QUORUM} DISTINCT live P2P device peer identities " +
                "(live distinct endpoints: ${distinctDevices.size}; local device's 4 validators or multiple profiles on 1 endpoint count as 1). Single-device reset is dev-only."
            _uiState.update {
                it.copy(
                    contractDeployMessage = errMsg,
                    contractDeployIsError = true,
                    statusMessage = errMsg
                )
            }
            return
        }
        val reason = "v2.1.0 runtime cache reset & redeploy"
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    contractDeployMessage = "Collecting 3/4 cross-device PQ quorum & redeploying 5/5 v2.1.0 smart contracts…",
                    contractDeployIsError = false
                )
            }
            repository.launchSmartContractsSuite(caller.id).onSuccess { round ->
                val result = withContext(Dispatchers.Default) {
                    runCatching {
                        val approvals = DtraSmartContractEngine.signThresholdResetApprovals(
                            validators = state.validators,
                            roundNumber = round.consensusRound,
                            reason = reason
                        )
                        val updated = contractEngine.resetAndRedeployAllContracts(
                            caller = caller,
                            roundNumber = round.consensusRound,
                            validators = state.validators,
                            approvals = approvals,
                            reason = reason,
                            isMainnetMode = true,
                            authenticatedLivePeerIds = authenticatedLivePeerIds,
                            peerEndpointsByPeerId = peerEndpointsByPeerId
                        )
                        val verifiedDevices = DtraSmartContractEngine.verifyThresholdResetQuorum(
                            approvals = approvals,
                            validators = state.validators,
                            roundNumber = round.consensusRound,
                            reason = reason,
                            authenticatedLivePeerIds = authenticatedLivePeerIds,
                            peerEndpointsByPeerId = peerEndpointsByPeerId
                        ).second
                        updated to verifiedDevices
                    }
                }
                result.onSuccess { (updated, verifiedDevices) ->
                    triggerDandelionBroadcast()
                    val okMsg = "Cross-device quorum $verifiedDevices/${distinctDevices.size} PQ devices verified: reset caches & redeployed 5/5 v2.1.0 contracts on Round #${round.consensusRound}."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            contractState = updated,
                            statusMessage = okMsg,
                            contractDeployMessage = okMsg,
                            contractDeployIsError = false
                        )
                    }
                }.onFailure { secErr ->
                    val msg = secErr.message ?: "Threshold quorum verification failed"
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            contractDeployMessage = msg,
                            contractDeployIsError = true,
                            statusMessage = msg
                        )
                    }
                }
            }.onFailure { err ->
                val msg = err.message ?: "Contract reset & redeploy failed"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractDeployMessage = msg,
                        contractDeployIsError = true,
                        statusMessage = msg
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
        val cleanPurpose = purpose.trim().ifBlank { "Encrypted post-quantum contract ($COPYRIGHT_SAFETH_MINISTRIES)" }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.deployCustomSmartContract(cleanName, fullAddr, cleanPurpose, caller.id).onSuccess { round ->
                val (updated, _) = withContext(Dispatchers.Default) {
                    contractEngine.deployCustomEncryptedContract(cleanName, cleanSuffix, cleanPurpose, "Custom", caller, round.consensusRound)
                }
                triggerDandelionBroadcast()
                _uiState.update { it.copy(isBusy = false, contractState = updated, statusMessage = "Deployed '$cleanName' ($fullAddr) on Round #${round.consensusRound}.") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun testEncryptedContractExecution(contractAddress: String) {
        val state = _uiState.value
        val caller = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline } ?: state.validators.firstOrNull() ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val updated = contractEngine.executeEncryptedContractCall(contractAddress, caller, "Zero-Knowledge Blind State Evaluation")
            val latest = updated.executionLog.firstOrNull()
            _uiState.update { it.copy(contractState = updated, statusMessage = latest?.adaptiveAdjustment ?: "Encrypted contract verified via ML-KEM-768.") }
        }
    }

    /**
     * One-click HashDelta execution usable by ALL P2P users.
     * Computes deterministic SHA3-256 XOR & bit-avalanche delta on the live DTRA DAG (or custom inputs),
     * verifies DtraHashDeltaV1 (0.0.1464649-HDLT), and commits a signed HASH_DELTA proof onto DTRA.
     */
    fun runHashDeltaOnDtra(
        baselineInput: String? = null,
        targetInput: String? = null,
        operationLabel: String? = null
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId && it.isOnline }
            ?: ownedLocalNodes.firstOrNull { it.isOnline }
            ?: allLocalNodes.firstOrNull { it.isOnline }
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update {
                    it.copy(
                        hashDeltaFeedbackMessage = msg,
                        hashDeltaFeedbackIsError = true,
                        statusMessage = msg
                    )
                }
                return
            }

        val sortedBlocks = state.blocks.sortedByDescending { it.index }
        val tipBlock = sortedBlocks.firstOrNull()
        val prevProof = state.hashDeltaProofs.firstOrNull()
        val allTokens = state.allDtraTokenStates
        val liveBalancesBySymbol = allTokens.associate { st ->
            st.spec.symbol.uppercase(Locale.US) to state.displayWholeBalanceForSymbol(st.spec.symbol)
        }
        val liveTokensSnapshot = com.example.dlt.contracts.DtraHashDeltaContract.buildLiveTokensAndBalancesSnapshot(
            tokenStates = allTokens,
            balancesBySymbol = liveBalancesBySymbol,
            walletAddress = state.walletAddress,
            tipRound = tipBlock?.consensusRound ?: 1L,
            tipBlockHash = tipBlock?.blockHash ?: QuantumCryptoEngine.sha3_256Hex("DTRA_TIP"),
            microSafethFormatted = state.availableSafethExactFormatted
        )
        val effectiveBaseline = baselineInput?.takeIf { it.isNotEmpty() }
            ?: if (prevProof != null) {
                "PRIOR_PROOF|R#${prevProof.roundNumber}|HASH_B=${prevProof.hashB}|ROOT=${prevProof.deltaRootSha3}"
            } else {
                com.example.dlt.contracts.DtraHashDeltaContract.buildTokensGenesisBaselineSnapshot()
            }
        val effectiveTarget = targetInput?.takeIf { it.isNotEmpty() } ?: liveTokensSnapshot
        val launchedCount = allTokens.count { it.isLaunched }
        val effectiveLabel = operationLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: "DTRA Tokens & Balances ($launchedCount/${allTokens.size} Live)"

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    hashDeltaFeedbackMessage = "Computing HashDelta & anchoring proof on DTRA…",
                    hashDeltaFeedbackIsError = false
                )
            }
            val contractOut = withContext(Dispatchers.Default) {
                DtraContractRegistry.hashDeltaContract.execute(
                    ContractCallInput(
                        callerNode = caller,
                        method = "computeAndAnchorDelta",
                        arguments = mapOf(
                            "baseline" to effectiveBaseline,
                            "target" to effectiveTarget,
                            "operation" to effectiveLabel
                        ),
                        isEncrypted = true
                    )
                )
            }
            if (!contractOut.success) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hashDeltaFeedbackMessage = contractOut.logMessage,
                        hashDeltaFeedbackIsError = true,
                        statusMessage = contractOut.logMessage
                    )
                }
                return@launch
            }

            repository.recordHashDeltaProof(
                operationLabel = effectiveLabel,
                baseline = effectiveBaseline,
                target = effectiveTarget,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                executeZkPrivacy = state.isPrivacyDefaultOn,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state),
                deployContractIfMissing = !state.isHashDeltaContractLive
            ).onSuccess { (block, delta) ->
                val updatedContractState = withContext(Dispatchers.Default) {
                    contractEngine.executeEncryptedContractCall(
                        contractAddress = com.example.dlt.contracts.DtraHashDeltaContract.CONTRACT_ADDRESS,
                        caller = caller,
                        operationName = "HashDelta: $effectiveLabel",
                        encryptedPayloadDigest = delta.deltaRootSha3
                    )
                }
                triggerDandelionBroadcast()
                val pct = String.format(java.util.Locale.US, "%.1f%%", delta.avalanchePercent)
                val okMsg = "HashDelta anchored on DTRA Round #${block.consensusRound}: " +
                    "${delta.bitDifference}/256 bits ($pct) • XOR ${delta.deltaXorHex.take(16)}…"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        contractState = updatedContractState,
                        hashDeltaFeedbackMessage = okMsg,
                        hashDeltaFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "HashDelta execution on DTRA failed"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        hashDeltaFeedbackMessage = errMsg,
                        hashDeltaFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    /**
     * Self-serve token onboarding on DTRA Quantum open to ALL users & companies.
     * Credits the initial token supply to the creator's main DTRA-PQ wallet address,
     * binds mint authority (if mintable) to the creator's ML-DSA-65 public key, and settles onto DTRA.
     * Completely separate from the 1x admin genesis lock on SFT / DTRA / SAFETH.
     */
    fun launchCompanyOrUserToken(
        tokenName: String,
        companyOrIssuerName: String,
        symbol: String,
        initialSupplyText: String,
        isMintable: Boolean,
        maxSupplyText: String = "",
        description: String = ""
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val issuerWallet = identity.mainWalletAddress.ifBlank { state.walletAddress }
        val validation = DtraTokenRegistry.validateCustomTokenLaunchRequest(
            tokenName = tokenName,
            companyOrIssuerName = companyOrIssuerName.ifBlank { identity.displayAlias },
            rawSymbol = symbol,
            rawInitialSupplyText = initialSupplyText,
            isMintable = isMintable,
            rawMaxSupplyText = maxSupplyText,
            description = description,
            issuerWalletAddress = issuerWallet,
            issuerPublicKeyBase64 = identity.pgpPublicKeyBase64,
            existingCustomTokens = state.customTokenStates
        )
        if (validation is CustomTokenLaunchValidationResult.Rejected) {
            _uiState.update {
                it.copy(
                    customTokenLaunchMessage = validation.reason,
                    customTokenLaunchIsError = true,
                    statusMessage = validation.reason
                )
            }
            return
        }
        val spec = (validation as CustomTokenLaunchValidationResult.Allowed).spec
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId && it.isOnline }
            ?: ownedLocalNodes.firstOrNull { it.isOnline }
            ?: allLocalNodes.firstOrNull { it.isOnline }
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update {
                    it.copy(
                        customTokenLaunchMessage = msg,
                        customTokenLaunchIsError = true,
                        statusMessage = msg
                    )
                }
                return
            }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    customTokenLaunchMessage = "Onboarding ${spec.displayName} (${spec.symbol}) onto DTRA Quantum…",
                    customTokenLaunchIsError = false
                )
            }
            repository.launchCustomUserOrCompanyToken(
                spec = spec,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                issuerPublicKeyBase64 = identity.pgpPublicKeyBase64,
                issuerPrivateKeyBase64 = identity.pgpPrivateKeyBase64
            ).onSuccess { block ->
                triggerDandelionBroadcast()
                val supplyStr = DtraTokenRegistry.formatWholeUnits(spec.genesisSupply)
                val okMsg = "Launched ${spec.displayName} (${spec.symbol}) for ${spec.issuerName} on DTRA Round #${block.consensusRound}: +$supplyStr ${spec.symbol} credited!"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        customTokenLaunchMessage = okMsg,
                        customTokenLaunchIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Could not launch token on DTRA Quantum."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        customTokenLaunchMessage = errMsg,
                        customTokenLaunchIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun mintCompanyOrUserToken(
        symbol: String,
        rawAmountText: String,
        memo: String = ""
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val validation = DtraTokenRegistry.validateCustomTokenMintRequest(
            symbol = symbol,
            rawMintAmountText = rawAmountText,
            customStates = state.customTokenStates,
            callerPublicKeyBase64 = identity.pgpPublicKeyBase64
        )
        if (validation is CustomTokenMintValidationResult.Rejected) {
            _uiState.update {
                it.copy(
                    customTokenLaunchMessage = validation.reason,
                    customTokenLaunchIsError = true,
                    statusMessage = validation.reason
                )
            }
            return
        }
        val allowed = validation as CustomTokenMintValidationResult.Allowed
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId && it.isOnline }
            ?: ownedLocalNodes.firstOrNull { it.isOnline }
            ?: allLocalNodes.firstOrNull { it.isOnline }
            ?: run {
                val msg = "Validator nodes are still initializing — please try again."
                _uiState.update {
                    it.copy(
                        customTokenLaunchMessage = msg,
                        customTokenLaunchIsError = true,
                        statusMessage = msg
                    )
                }
                return
            }

        val recipientWallet = identity.mainWalletAddress.ifBlank { state.walletAddress }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, customTokenLaunchMessage = null, customTokenLaunchIsError = false) }
            repository.mintCustomUserOrCompanyToken(
                spec = allowed.spec,
                mintAmount = allowed.mintAmount,
                newTotalSupply = allowed.newTotalSupply,
                recipientAddress = recipientWallet,
                memo = memo,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                issuerPublicKeyBase64 = identity.pgpPublicKeyBase64,
                issuerPrivateKeyBase64 = identity.pgpPrivateKeyBase64
            ).onSuccess { block ->
                triggerDandelionBroadcast()
                val okMsg = "Minted +${DtraTokenRegistry.formatWholeUnits(allowed.mintAmount)} ${allowed.spec.symbol} (Round #${block.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        customTokenLaunchMessage = okMsg,
                        customTokenLaunchIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Issuer mint failed."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        customTokenLaunchMessage = errMsg,
                        customTokenLaunchIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun listTokenOnHashDeltaDex(
        selectedTokenName: String,
        rawQuantityText: String,
        rawRequestedPriceText: String,
        quoteCurrency: String,
        memo: String = ""
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val extraSpecs = state.customTokenStates.map { it.spec }
        val cleanSymbol = DtraTokenRegistry.symbolForWalletLabel(selectedTokenName, extraSpecs)
        val tokenState = state.launchedTokenState(cleanSymbol)
        val isCustom = tokenState?.spec?.isCustomOnboarded == true
        val isAdminTreasury = state.isTokenAdmin && !isCustom && tokenState?.isLaunched == true

        val candidateAddresses = buildList {
            if (identity.mainWalletAddress.isNotBlank()) add(identity.mainWalletAddress)
            if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
            addAll(state.knownWalletAddresses)
        }.distinctBy { it.lowercase(Locale.US) }

        val requestedQty = DtraTokenRegistry.parsePositiveWholeAmount(rawQuantityText)
        val addrWithEnough = if (!isAdminTreasury) {
            val perAddr = candidateAddresses.map { addr ->
                addr to (DtraTokenRegistry.deriveReceivedTokenBalances(state.blocks, setOf(addr))[cleanSymbol] ?: BigInteger.ZERO)
            }
            val exactFit = if (requestedQty != null) {
                perAddr.firstOrNull { it.second >= requestedQty }
            } else null
            exactFit ?: perAddr.maxByOrNull { it.second }
        } else null

        val sellerAddress = when {
            isAdminTreasury -> identity.mainWalletAddress.ifBlank { state.walletAddress }
            else -> addrWithEnough?.first?.takeIf { it.isNotBlank() }
                ?: identity.mainWalletAddress.ifBlank { state.walletAddress }
        }
        val availableBalance = when {
            isAdminTreasury -> tokenState?.treasuryBalance ?: BigInteger.ZERO
            else -> addrWithEnough?.second ?: BigInteger.ZERO
        }

        val validation = DtraHashDeltaDex.validateListOrderRequest(
            symbol = cleanSymbol,
            rawQuantityText = rawQuantityText,
            rawRequestedPriceText = rawRequestedPriceText,
            quoteCurrency = quoteCurrency,
            sellerAddress = sellerAddress,
            availableBalance = availableBalance,
            tokenState = tokenState,
            isAdminTreasuryListing = isAdminTreasury
        )
        if (validation is DexOrderValidationResult.Rejected) {
            _uiState.update {
                it.copy(
                    dexFeedbackMessage = validation.reason,
                    dexFeedbackIsError = true,
                    walletSendMessage = validation.reason,
                    walletSendIsError = true,
                    statusMessage = validation.reason
                )
            }
            return
        }
        val allowed = validation as DexOrderValidationResult.Allowed
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId && it.isOnline }
            ?: ownedLocalNodes.firstOrNull { it.isOnline }
            ?: allLocalNodes.firstOrNull { it.isOnline }
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update {
                    it.copy(
                        dexFeedbackMessage = msg,
                        dexFeedbackIsError = true,
                        statusMessage = msg
                    )
                }
                return
            }

        val sellerKeySha3 = DtraTokenRegistry.computePublicKeySha3(identity.pgpPublicKeyBase64)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    dexFeedbackMessage = "Listing ${DtraTokenRegistry.formatWholeUnits(allowed.amount)} ${allowed.symbol} @ ${allowed.requestedPriceText} ${allowed.quoteCurrency} on HashDelta Order Book…",
                    dexFeedbackIsError = false
                )
            }
            withContext(Dispatchers.IO) { ensureExchangeApiStartedInternal() }
            repository.listTokenOrderOnHashDelta(
                orderId = allowed.orderId,
                symbol = allowed.symbol,
                amount = allowed.amount,
                requestedPriceText = allowed.requestedPriceText,
                quoteCurrency = allowed.quoteCurrency,
                sellerAddress = allowed.sellerAddress,
                sellerName = identity.displayAlias.ifBlank { caller.name },
                sellerKeySha3 = sellerKeySha3,
                isTreasuryBacked = allowed.isTreasuryBacked,
                memo = memo,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                adminPublicKeyBase64 = if (allowed.isTreasuryBacked) identity.pgpPublicKeyBase64 else "",
                adminPrivateKeyBase64 = if (allowed.isTreasuryBacked) identity.pgpPrivateKeyBase64 else ""
            ).onSuccess { block ->
                triggerDandelionBroadcast()
                val okMsg = "Listed ${DtraTokenRegistry.formatWholeUnits(allowed.amount)} ${allowed.symbol} @ ${allowed.requestedPriceText} ${allowed.quoteCurrency} on HashDelta Order Book (Round #${block.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        dexFeedbackMessage = okMsg,
                        dexFeedbackIsError = false,
                        walletSendMessage = okMsg,
                        walletSendIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Could not list order on HashDelta DEX."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        dexFeedbackMessage = errMsg,
                        dexFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun fillHashDeltaDexOrder(
        orderId: String,
        rawQuantityText: String = ""
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val order = state.dexOrders.find { it.orderId == orderId } ?: run {
            val msg = "Order '$orderId' was not found on the order book."
            _uiState.update { it.copy(dexFeedbackMessage = msg, dexFeedbackIsError = true, statusMessage = msg) }
            return
        }

        val candidateAddresses = buildList {
            if (identity.mainWalletAddress.isNotBlank()) add(identity.mainWalletAddress)
            if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
            addAll(state.knownWalletAddresses)
        }.distinctBy { it.lowercase(Locale.US) }

        val settleSym = order.settlementQuoteSymbol
        val desiredQty = if (rawQuantityText.isBlank()) order.remainingAmount else {
            DtraTokenRegistry.parsePositiveWholeAmount(rawQuantityText) ?: order.remainingAmount
        }
        val neededQuote = DtraHashDeltaDex.computeSettlementQuoteAmount(
            quantity = desiredQty.coerceAtLeast(BigInteger.ONE),
            requestedPriceText = order.requestedPriceText,
            quoteCurrency = order.quoteCurrency
        ) ?: BigInteger.ZERO

        val perAddrQuotes = candidateAddresses.map { addr ->
            addr to DtraTokenRegistry.deriveReceivedTokenBalances(state.blocks, setOf(addr))
        }
        val bestBuyerPair = perAddrQuotes.firstOrNull { (_, map) ->
            (map[settleSym] ?: BigInteger.ZERO) >= neededQuote
        } ?: perAddrQuotes.maxByOrNull { (_, map) -> map[settleSym] ?: BigInteger.ZERO }

        val buyerAddress = bestBuyerPair?.first?.takeIf { it.isNotBlank() }
            ?: identity.mainWalletAddress.ifBlank { state.walletAddress }
        val buyerBalances = bestBuyerPair?.second ?: emptyMap()

        val validation = DtraHashDeltaDex.validateFillOrderRequest(
            order = order,
            rawFillQuantityText = rawQuantityText,
            buyerAddress = buyerAddress,
            buyerBalances = buyerBalances,
            isBuyerTokenAdmin = state.isTokenAdmin,
            nativeTokenStates = state.nativeTokenStates
        )
        if (validation is DexFillValidationResult.Rejected) {
            _uiState.update {
                it.copy(
                    dexFeedbackMessage = validation.reason,
                    dexFeedbackIsError = true,
                    statusMessage = validation.reason
                )
            }
            return
        }
        val allowed = validation as DexFillValidationResult.Allowed
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId && it.isOnline }
            ?: ownedLocalNodes.firstOrNull { it.isOnline }
            ?: allLocalNodes.firstOrNull { it.isOnline }
            ?: run {
                val msg = "Validator nodes are still initializing — please try again."
                _uiState.update { it.copy(dexFeedbackMessage = msg, dexFeedbackIsError = true, statusMessage = msg) }
                return
            }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    dexFeedbackMessage = "Filling ${DtraTokenRegistry.formatWholeUnits(allowed.fillAmount)} ${allowed.order.symbol} on HashDelta DEX…",
                    dexFeedbackIsError = false
                )
            }
            withContext(Dispatchers.IO) { ensureExchangeApiStartedInternal() }
            repository.fillHashDeltaDexOrder(
                orderId = allowed.order.orderId,
                symbol = allowed.order.symbol,
                fillAmount = allowed.fillAmount,
                quoteAmount = allowed.quotePaymentAmount,
                settlementQuoteSymbol = allowed.settlementQuoteSymbol,
                buyerAddress = allowed.buyerAddress,
                sellerAddress = allowed.order.sellerAddress,
                buyerIsAdminTreasury = allowed.buyerIsAdminTreasury,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                adminPublicKeyBase64 = if (allowed.buyerIsAdminTreasury) identity.pgpPublicKeyBase64 else "",
                adminPrivateKeyBase64 = if (allowed.buyerIsAdminTreasury) identity.pgpPrivateKeyBase64 else ""
            ).onSuccess { block ->
                triggerDandelionBroadcast()
                val okMsg = "Filled ${DtraTokenRegistry.formatWholeUnits(allowed.fillAmount)} ${allowed.order.symbol} for ${DtraTokenRegistry.formatWholeUnits(allowed.quotePaymentAmount)} ${allowed.settlementQuoteSymbol} (Round #${block.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        dexFeedbackMessage = okMsg,
                        dexFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Could not fill HashDelta order."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        dexFeedbackMessage = errMsg,
                        dexFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun cancelHashDeltaDexOrder(orderId: String) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val order = state.dexOrders.find { it.orderId == orderId } ?: return
        if (order.status != DexOrderStatus.OPEN) return
        val callerKeySha3 = DtraTokenRegistry.computePublicKeySha3(identity.pgpPublicKeyBase64)
        val isOwner = order.sellerAddress.lowercase(Locale.US) in state.myWalletAddresses ||
            (order.sellerKeySha3.isNotBlank() && order.sellerKeySha3.equals(callerKeySha3, ignoreCase = true))
        if (!isOwner) {
            val msg = "Only the seller who created order ${order.orderId} can cancel it."
            _uiState.update { it.copy(dexFeedbackMessage = msg, dexFeedbackIsError = true, statusMessage = msg) }
            return
        }
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId && it.isOnline }
            ?: ownedLocalNodes.firstOrNull { it.isOnline }
            ?: allLocalNodes.firstOrNull { it.isOnline }
            ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    dexFeedbackMessage = "Cancelling order ${order.orderId}…",
                    dexFeedbackIsError = false
                )
            }
            repository.cancelHashDeltaDexOrder(
                orderId = order.orderId,
                symbol = order.symbol,
                sellerAddress = order.sellerAddress,
                isTreasuryBacked = order.isTreasuryBacked,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                adminPublicKeyBase64 = if (order.isTreasuryBacked) identity.pgpPublicKeyBase64 else "",
                adminPrivateKeyBase64 = if (order.isTreasuryBacked) identity.pgpPrivateKeyBase64 else ""
            ).onSuccess { block ->
                triggerDandelionBroadcast()
                val okMsg = "Cancelled order ${order.orderId} — ${DtraTokenRegistry.formatWholeUnits(order.remainingAmount)} ${order.symbol} returned to wallet (Round #${block.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        dexFeedbackMessage = okMsg,
                        dexFeedbackIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val errMsg = err.message ?: "Could not cancel order."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        dexFeedbackMessage = errMsg,
                        dexFeedbackIsError = true,
                        statusMessage = errMsg
                    )
                }
            }
        }
    }

    fun mintProductNft(category: String, productTitle: String) {
        val state = _uiState.value
        val issuer = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline } ?: state.validators.firstOrNull() ?: return
        val latestMerkle = state.blocks.firstOrNull()?.merkleRoot ?: QuantumCryptoEngine.sha3_256Hex("DTRA_PROD_ROOT")
        val cleanCat = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
        val cleanTitle = productTitle.trim().ifBlank { "$cleanCat Product Edition" }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val (updated, nft) = withContext(Dispatchers.Default) {
                contractEngine.mintProductNftFromDapp(
                    category = cleanCat,
                    productTitle = cleanTitle,
                    ownerAddress = state.walletAddress,
                    merkleRootSha3 = QuantumCryptoEngine.sha3_256Hex("$latestMerkle|$cleanTitle|${System.currentTimeMillis()}"),
                    issuer = issuer
                )
            }
            repository.upsertNft(nft)
            triggerDandelionBroadcast()
            _uiState.update { it.copy(isBusy = false, contractState = updated, statusMessage = "Minted Product NFT ${nft.tokenId}.") }
        }
    }

    fun transferDatasetNft(tokenId: String, recipientAddress: String) {
        if (recipientAddress.isBlank()) return
        val state = _uiState.value
        val signer = state.validators.firstOrNull { it.isLocalDeviceNode && it.isOnline } ?: state.validators.firstOrNull() ?: return
        viewModelScope.launch {
            val (updated, transferred) = withContext(Dispatchers.Default) {
                contractEngine.transferDatasetNft(tokenId, recipientAddress, signer)
            }
            if (transferred != null) {
                repository.upsertNft(transferred)
                triggerDandelionBroadcast()
                _uiState.update { it.copy(contractState = updated, statusMessage = "Transferred ${transferred.tokenId} -> ${transferred.ownerAddress}.") }
            }
        }
    }

    fun launchNativeTokens() {
        val state = _uiState.value
        if (!state.isTokenAdmin || !state.isAdminEmailConfigured) {
            _uiState.update { it.copy(statusMessage = "Only the authorized genesis admin can launch mainnet genesis tokens.") }
            return
        }
        val toLaunch = state.nativeTokenStates.filter { !it.isLaunched }.map { it.spec }
        if (toLaunch.isEmpty()) return
        val activeIdentity = activeIdentityFlow.value
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull()
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update { it.copy(contractDeployMessage = msg, contractDeployIsError = true, statusMessage = msg) }
                return
            }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, contractDeployMessage = "Deploying ${toLaunch.size} native token(s)…", contractDeployIsError = false) }
            repository.launchNativeTokensSuite(
                tokensToLaunch = toLaunch,
                signerNodeId = caller.id,
                adminPublicKeyBase64 = activeIdentity.pgpPublicKeyBase64,
                adminPrivateKeyBase64 = activeIdentity.pgpPrivateKeyBase64
            ).onSuccess { round ->
                triggerDandelionBroadcast()
                val okMsg = "Launched SFT 21M, DTRA 10M & Safeth Cash 3.14B on Round #${round.consensusRound}."
                _uiState.update { it.copy(isBusy = false, contractDeployMessage = okMsg, contractDeployIsError = false, statusMessage = okMsg) }
            }.onFailure { err ->
                val msg = err.message ?: "Token launch failed"
                _uiState.update { it.copy(isBusy = false, contractDeployMessage = msg, contractDeployIsError = true, statusMessage = msg) }
            }
        }
    }

    fun launchAllTokensAndContracts() {
        val state = _uiState.value
        val allTokensLive = state.nativeTokenStates.all { it.isLaunched }
        val allContractsLive = state.areAllContractsLiveOnDag
        val existingPins = identityManager.pinnedAdminKeySha3s()

        // Hard 1x-use P2P DAG lock — once all tokens and contracts are live on the chain, launch can never run again.
        if (allTokensLive && allContractsLive && (existingPins.isNotEmpty() || DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty())) {
            val roundNote = state.genesisLaunchRound?.takeIf { it > 0L }?.let { " (Round #$it)" }.orEmpty()
            val doneMsg = "Mainnet genesis already launched permanently$roundNote — this 1x P2P launch cannot run again."
            _uiState.update {
                it.copy(
                    contractDeployMessage = doneMsg,
                    contractDeployIsError = false,
                    statusMessage = doneMsg
                )
            }
            return
        }

        // Pure P2P authorization gate (zero Google login, zero Firebase):
        // - If a compile-time or local/mesh ML-DSA-65 admin pin exists, ONLY that private key may launch.
        // - On a fresh genesis node with no pin yet, ONLY joetattooski@gmail.com may execute the 1x launch and permanently pin itself.
        val activeIdentityInitial = activeIdentityFlow.value
        val hasAdminEmail = activeIdentityInitial.emailAlias.trim()
            .equals(DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, ignoreCase = true)
        val hasExistingPin = existingPins.isNotEmpty() || DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()
        if (hasExistingPin && !state.isTokenAdmin) {
            val errMsg = "Denied: mainnet genesis is locked to the pinned ML-DSA-65 admin key."
            _uiState.update {
                it.copy(
                    statusMessage = errMsg,
                    contractDeployMessage = errMsg,
                    contractDeployIsError = true
                )
            }
            return
        }
        if (!hasExistingPin && !hasAdminEmail) {
            val errMsg = "Denied: only the authorized genesis admin can launch mainnet genesis."
            _uiState.update {
                it.copy(
                    statusMessage = errMsg,
                    contractDeployMessage = errMsg,
                    contractDeployIsError = true
                )
            }
            return
        }

        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull()
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update {
                    it.copy(
                        contractDeployMessage = msg,
                        contractDeployIsError = true,
                        statusMessage = msg
                    )
                }
                return
            }

        val unlaunchedTokens = state.nativeTokenStates.filter { !it.isLaunched }.map { it.spec }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    contractDeployMessage = "Pinning ML-DSA-65 genesis key & launching mainnet over pure P2P…",
                    contractDeployIsError = false
                )
            }

            // Pin this device's ML-DSA-65 key once as the sovereign P2P genesis admin key.
            val activeIdentity = if (!activeIdentityInitial.isTreasuryAdmin && existingPins.isEmpty() && DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isEmpty()) {
                val newlyPinned = identityManager.pinActiveIdentityAsTreasuryAdmin() ?: activeIdentityInitial
                availableProfilesFlow.value = identityManager.listProfiles()
                activeIdentityFlow.value = newlyPinned
                meshEngine.updateLocalSigningIdentity(
                    peerId = newlyPinned.peerId,
                    sigPublicKeyBase64 = newlyPinned.pgpPublicKeyBase64,
                    sigPrivateKeyBase64 = newlyPinned.pgpPrivateKeyBase64
                )
                newlyPinned
            } else {
                activeIdentityInitial
            }

            val pinnedKeys = identityManager.pinnedAdminKeySha3s()
            val pinnedKeysArg = pinnedKeys.joinToString(",")

            if (unlaunchedTokens.isNotEmpty()) {
                val vaultOut = withContext(Dispatchers.Default) {
                    DtraContractRegistry.walletVaultContract.execute(
                        ContractCallInput(
                            callerNode = caller,
                            method = "launchAllTokensGenesis",
                            arguments = mapOf(
                                "callerEmail" to DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL,
                                "callerSigPublicKeyBase64" to activeIdentity.pgpPublicKeyBase64,
                                "pinnedAdminKeySha3s" to pinnedKeysArg
                            ),
                            isEncrypted = true
                        )
                    )
                }
                if (!vaultOut.success) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            contractDeployMessage = vaultOut.returnData,
                            contractDeployIsError = true,
                            statusMessage = vaultOut.returnData
                        )
                    }
                    return@launch
                }
            }

            repository.launchTokensAndContractsOneClick(
                tokensToLaunch = unlaunchedTokens,
                signerNodeId = caller.id,
                adminPublicKeyBase64 = activeIdentity.pgpPublicKeyBase64,
                adminPrivateKeyBase64 = activeIdentity.pgpPrivateKeyBase64
            ).onSuccess { round ->
                val updated = withContext(Dispatchers.Default) {
                    contractEngine.launchAllContractsOnDlt(caller, round.consensusRound)
                }
                triggerDandelionBroadcast()
                val okMsg = "Mainnet Genesis Launch Complete (1x P2P LOCK • Round #${round.consensusRound}): Pinned ML-DSA-65 key, 3 tokens (SFT 21M, DTRA 10M, SAFETH 3.14B) & 5/5 PQC contracts live!"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        isPinnedTreasuryAdmin = activeIdentity.isTreasuryAdmin,
                        adminPubKeyBase64 = activeIdentity.pgpPublicKeyBase64,
                        hasAnyAdminPin = true,
                        contractState = updated,
                        contractDeployMessage = okMsg,
                        contractDeployIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "One-time genesis launch failed"
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractDeployMessage = msg,
                        contractDeployIsError = true,
                        statusMessage = msg
                    )
                }
            }
        }
    }

    fun mintAdditionalSafethCash(rawAmountText: String, memo: String) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val validation = DtraTokenRegistry.validateMintRequest(
            symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
            rawAmountText = rawAmountText,
            currentStates = state.nativeTokenStates,
            callerEmail = state.userEmail,
            callerSigPublicKeyBase64 = identity.pgpPublicKeyBase64,
            pinnedAdminKeySha3s = identityManager.pinnedAdminKeySha3s()
        )
        if (validation is MintValidationResult.Rejected) {
            _uiState.update { it.copy(statusMessage = validation.reason) }
            return
        }
        val allowed = validation as MintValidationResult.Allowed
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId } ?: ownedLocalNodes.firstOrNull()
            ?: run {
                _uiState.update { it.copy(statusMessage = "Validator nodes are still initializing — please try again.") }
                return
            }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.mintSafethCashSupply(
                spec = allowed.spec,
                mintAmount = allowed.mintAmount,
                newTotalSupply = allowed.newTotalSupply,
                memo = memo,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                adminPublicKeyBase64 = identity.pgpPublicKeyBase64,
                adminPrivateKeyBase64 = identity.pgpPrivateKeyBase64
            )
                .onSuccess { round ->
                    triggerDandelionBroadcast()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                            statusMessage = "Minted +${DtraTokenRegistry.formatWholeUnits(allowed.mintAmount)} Safeth Cash (Round #${round.consensusRound})."
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
                }
        }
    }

    fun sendFromAdminTreasuryControlWallet(
        symbol: String,
        rawAmountText: String,
        recipientAddress: String,
        paymentRef: String,
        memo: String,
        executeZkPrivacy: Boolean = true
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val adminAddrs = collectAdminWalletAddresses(state.validators, state.blocks, state.peerWallets, identity, state.activeRandomDtraAddress, state.knownWalletAddresses)
        val validation = DtraTokenRegistry.validateTreasurySendRequest(
            symbol = symbol,
            rawAmountText = rawAmountText,
            recipientAddress = recipientAddress,
            currentStates = state.nativeTokenStates,
            callerEmail = state.userEmail,
            adminWalletAddresses = adminAddrs,
            callerSigPublicKeyBase64 = identity.pgpPublicKeyBase64,
            pinnedAdminKeySha3s = identityManager.pinnedAdminKeySha3s()
        )
        if (validation is TreasurySendValidationResult.Rejected) {
            _uiState.update { it.copy(statusMessage = validation.reason, walletSendMessage = validation.reason, walletSendIsError = true) }
            return
        }
        val allowed = validation as TreasurySendValidationResult.Allowed
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId } ?: ownedLocalNodes.firstOrNull()
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update { it.copy(walletSendMessage = msg, walletSendIsError = true, statusMessage = msg) }
                return
            }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, walletSendMessage = null, walletSendIsError = false) }
            val res = repository.sendFromTreasuryControlWallet(
                spec = allowed.spec,
                amount = allowed.amount,
                recipientAddress = allowed.recipientAddress,
                paymentRef = paymentRef,
                memo = memo,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                executeZkPrivacy = executeZkPrivacy,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state),
                recipientKemPublicKeyBase64 = findRecipientKemKey(allowed.recipientAddress, state.peerWallets),
                adminPublicKeyBase64 = identity.pgpPublicKeyBase64,
                adminPrivateKeyBase64 = identity.pgpPrivateKeyBase64
            )
            res.onSuccess { round ->
                triggerDandelionBroadcast()
                val okMsg = "Sent ${DtraTokenRegistry.formatWholeUnits(allowed.amount)} ${allowed.spec.symbol} (Round #${round.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        statusMessage = okMsg,
                        walletSendMessage = okMsg,
                        walletSendIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, walletSendMessage = err.message, walletSendIsError = true, statusMessage = err.message) }
            }
        }
    }

    fun sendPeerTokens(
        symbol: String,
        rawAmountText: String,
        recipientAddress: String,
        memo: String,
        executeZkPrivacy: Boolean = true
    ) {
        val state = _uiState.value
        val identity = activeIdentityFlow.value
        val cleanSymbol = symbol.trim().uppercase(Locale.US)
        val extraSpecs = state.customTokenStates.map { it.spec }
        val spec = DtraTokenRegistry.findBySymbol(cleanSymbol, extraSpecs) ?: run {
            val msg = "Unknown token symbol '$cleanSymbol'."
            _uiState.update { it.copy(walletSendMessage = msg, walletSendIsError = true, statusMessage = msg) }
            return
        }
        val cleanRecipient = recipientAddress.trim()
        val requestedWhole = DtraTokenRegistry.parseWholeOrZeroDecimalAmount(rawAmountText) ?: run {
            val msg = "Enter a positive whole number amount to send."
            _uiState.update { it.copy(walletSendMessage = msg, walletSendIsError = true, statusMessage = msg) }
            return
        }

        val candidateAddresses = buildList {
            if (state.walletAddress.isNotBlank()) add(state.walletAddress)
            if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
            addAll(state.knownWalletAddresses)
        }.distinctBy { it.lowercase(Locale.US) }

        val effectiveBlocks = if (state.pendingRecords.isEmpty()) {
            state.blocks
        } else {
            val nextIdx = (state.blocks.maxOfOrNull { it.index } ?: 0) + 1
            val nextRound = (state.blocks.maxOfOrNull { it.consensusRound } ?: 0L) + 1L
            state.blocks + LedgerBlock(
                index = nextIdx,
                consensusRound = nextRound,
                previousHash = state.blocks.maxByOrNull { it.index }?.blockHash ?: "0".repeat(64),
                otherParentHash = "0".repeat(64),
                merkleRoot = "pending",
                blockHash = "pending_$nextIdx",
                proposerNodeId = "",
                proposerNodeName = "Mempool",
                quorumVotes = emptyList(),
                kemEnvelopeDigest = "",
                kemEncapsulationBytes = 0,
                timestampMillis = System.currentTimeMillis(),
                consensusTimestampMillis = System.currentTimeMillis(),
                records = state.pendingRecords.sortedBy { it.timestampMillis }
            )
        }
        val addressBalances = candidateAddresses.map { addr ->
            addr to (DtraTokenRegistry.deriveReceivedTokenBalances(effectiveBlocks, setOf(addr))[cleanSymbol] ?: BigInteger.ZERO)
        }.filter { it.second > BigInteger.ZERO }

        val totalOwned = addressBalances.fold(BigInteger.ZERO) { acc, (_, bal) -> acc.add(bal) }
        val transferLegs = mutableListOf<Pair<String, BigInteger>>()
        var remaining = requestedWhole
        for ((addr, bal) in addressBalances.sortedByDescending { it.second }) {
            if (remaining <= BigInteger.ZERO) break
            val take = bal.min(remaining)
            if (take > BigInteger.ZERO) {
                transferLegs.add(addr to take)
                remaining = remaining.subtract(take)
            }
        }
        val primaryFrom = transferLegs.firstOrNull()?.first ?: state.walletAddress
        val validation = DtraTokenRegistry.validatePeerTokenTransferRequest(
            symbol = cleanSymbol,
            rawAmountText = requestedWhole.toString(),
            fromAddress = primaryFrom,
            recipientAddress = cleanRecipient,
            ownedBalances = mapOf(cleanSymbol to totalOwned),
            extraSpecs = extraSpecs
        )
        if (validation is PeerTokenSendValidationResult.Rejected) {
            _uiState.update { it.copy(walletSendMessage = validation.reason, walletSendIsError = true, statusMessage = validation.reason) }
            return
        }
        if (remaining > BigInteger.ZERO || transferLegs.isEmpty()) {
            val msg = "Insufficient $cleanSymbol balance (${DtraTokenRegistry.formatWholeUnits(totalOwned)} available)."
            _uiState.update { it.copy(walletSendMessage = msg, walletSendIsError = true, statusMessage = msg) }
            return
        }
        val allLocalNodes = state.validators.filter { it.isLocalDeviceNode }
        val ownedLocalNodes = allLocalNodes.filter { it.ownerUid == identity.peerId }.ifEmpty { allLocalNodes }
        val caller = ownedLocalNodes.find { it.id == state.selectedSignerNodeId } ?: ownedLocalNodes.firstOrNull()
            ?: run {
                val msg = "Validator nodes are still initializing — please try again in a moment."
                _uiState.update { it.copy(walletSendMessage = msg, walletSendIsError = true, statusMessage = msg) }
                return
            }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, walletSendMessage = null, walletSendIsError = false) }
            val res = repository.sendPeerTokensMultiSource(
                spec = spec,
                transferLegs = transferLegs,
                recipientAddress = cleanRecipient,
                memo = memo,
                signerNodeId = caller.id,
                txAddress = state.activeRandomDtraAddress,
                executeZkPrivacy = executeZkPrivacy,
                ringKeyPair = identity.toEphemeralSpendRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state),
                recipientKemPublicKeyBase64 = findRecipientKemKey(cleanRecipient, state.peerWallets)
            )
            res.onSuccess { round ->
                triggerDandelionBroadcast()
                val okMsg = "Sent ${DtraTokenRegistry.formatWholeUnits(requestedWhole)} ${spec.symbol} (Round #${round.consensusRound})."
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                        statusMessage = okMsg,
                        walletSendMessage = okMsg,
                        walletSendIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, walletSendMessage = err.message, walletSendIsError = true) }
            }
        }
    }

    fun verifyRecordMerkleProof(block: LedgerBlock, record: LedgerRecord) {
        viewModelScope.launch(Dispatchers.Default) {
            val sorted = block.records.sortedBy { it.merkleIndex }
            val idx = sorted.indexOfFirst { it.id == record.id }
            val proof = if (idx >= 0) MerkleTree.generateProof(sorted.map { it.payloadSha3 }, idx) else null
            if (proof != null) _uiState.update { it.copy(activeMerkleVerification = record to proof) }
        }
    }

    fun dismissMerkleProof() {
        _uiState.update { it.copy(activeMerkleVerification = null) }
    }

    fun runFullChainAudit() {
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.Default) {
            val report = DltConsensusEngine.auditChain(state.blocks, state.validators)
            _uiState.update { it.copy(auditReport = report, statusMessage = report.summaryMessage) }
        }
    }

    fun injectTamper(recordId: String) {
        localTamperedRecords.update { it + recordId }
        _uiState.update { it.copy(statusMessage = "Simulated local tampering — SHA3 Merkle & ML-DSA audit alerted!") }
    }

    fun restoreRecord(recordId: String) {
        localTamperedRecords.update { it - recordId }
        _uiState.update { it.copy(statusMessage = "Restored verified record from P2P DAG.") }
    }

    fun resetChainToGenesis() {
        localTamperedRecords.value = emptySet()
        _uiState.update { it.copy(statusMessage = "Cleared simulated tamper state.") }
    }

    fun runPqcBenchmarks() {
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isBenchmarkRunning = true) }
            val results = QuantumCryptoEngine.runDeviceBenchmarks()
            _uiState.update { it.copy(isBenchmarkRunning = false, benchmarks = results, statusMessage = "Completed PQC benchmarks.") }
        }
    }

    fun buildExportSnapshotJson(): String {
        val state = _uiState.value
        return DltConsensusEngine.exportLedgerSnapshotJson(state.blocks, state.validators)
    }

    fun refreshPurchaseQuotes(allowClearnetQuoteFeed: Boolean = false) {
        if (_uiState.value.isRefreshingPurchaseQuotes) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingPurchaseQuotes = true) }
            val quotes = TokenPurchaseManager.fetchLiveSpotQuotes(
                allowDirectClearnet = allowClearnetQuoteFeed
            )
            _uiState.update { it.copy(isRefreshingPurchaseQuotes = false, purchaseSpotQuotes = quotes) }
        }
    }

    fun generateNewPurchaseOrderId() {
        _uiState.update {
            it.copy(
                purchaseOrderId = TokenPurchaseManager.generateOrderId(),
                activeRandomDtraAddress = rotateAndPersistRandomAddress(it.activeRandomDtraAddress),
                purchaseFeedbackMessage = null,
                purchaseFeedbackIsError = false
            )
        }
    }

    fun verifyOnChainTokenPurchase(order: TokenPurchaseOrder, rawTxInput: String) {
        if (_uiState.value.isVerifyingPurchaseTx) return
        val rail = order.paymentRail
        val normalizedCandidate = TokenPurchaseManager.normalizeTxId(rail, rawTxInput) ?: run {
            _uiState.update { it.copy(purchaseFeedbackMessage = "Invalid ${rail.ticker} transaction ID.", purchaseFeedbackIsError = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingPurchaseTx = true, purchaseFeedbackMessage = null) }
            val receiptKey = TokenPurchaseManager.receiptId(rail, normalizedCandidate)
            val existing = withContext(Dispatchers.IO) { localDao.getTokenPurchaseById(receiptKey) }
            if (existing != null) {
                _uiState.update { it.copy(isVerifyingPurchaseTx = false, purchaseFeedbackMessage = "Already verified on this device.", purchaseFeedbackIsError = true) }
                return@launch
            }
            val result = TokenPurchaseManager.verifyOnChainPayment(rail, rawTxInput, order.orderMemo, _uiState.value.treasuryConfig)
            when (result) {
                is OnChainVerificationResult.Verified -> {
                    val entity = TokenPurchaseManager.toPurchaseEntity(activeIdentityFlow.value.peerId, order, result, _uiState.value.purchaseSpotQuotes)
                    withContext(Dispatchers.IO) { runCatching { localDao.insertTokenPurchase(entity) } }
                    _uiState.update {
                        it.copy(
                            isVerifyingPurchaseTx = false,
                            purchaseOrderId = TokenPurchaseManager.generateOrderId(),
                            purchaseFeedbackMessage = "Verified ${result.nativeAmountPaidText} on ${rail.displayName}.",
                            purchaseFeedbackIsError = false
                        )
                    }
                }
                is OnChainVerificationResult.PendingConfirmation -> _uiState.update { it.copy(isVerifyingPurchaseTx = false, purchaseFeedbackMessage = result.message, purchaseFeedbackIsError = true) }
                is OnChainVerificationResult.MismatchOrRejected -> _uiState.update { it.copy(isVerifyingPurchaseTx = false, purchaseFeedbackMessage = result.reason, purchaseFeedbackIsError = true) }
                is OnChainVerificationResult.ConfigurationMissing -> _uiState.update { it.copy(isVerifyingPurchaseTx = false, purchaseFeedbackMessage = result.message, purchaseFeedbackIsError = true) }
                is OnChainVerificationResult.InvalidInput -> _uiState.update { it.copy(isVerifyingPurchaseTx = false, purchaseFeedbackMessage = result.message, purchaseFeedbackIsError = true) }
                is OnChainVerificationResult.NetworkError -> _uiState.update { it.copy(isVerifyingPurchaseTx = false, purchaseFeedbackMessage = result.message, purchaseFeedbackIsError = true) }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun dismissDepositAlert() {
        _uiState.update { it.copy(activeDepositAlert = null) }
    }

    // ==================== Helpers ====================

    private fun toPeerSummary(id: SovereignP2pIdentity): PeerWalletSummary = PeerWalletSummary(
        userId = id.peerId,
        displayName = id.displayAlias,
        walletAddress = id.mainWalletAddress,
        pgpKeyId = id.pgpKeyId,
        pgpPublicKeyBase64 = id.pgpPublicKeyBase64,
        kemPublicKeyBase64 = id.kemPublicKeyBase64,
        ringPublicKeyBase64 = id.ringPublicKeyBase64,
        isOnline = true
    )

    private fun peerRingMembersFromState(state: DltUiState): List<DagRingSignatureEngine.DagRingMember> {
        val lastBlk = state.blocks.lastOrNull()
        val roundRef = lastBlk?.consensusRound ?: 1L
        val vHash = (lastBlk?.blockHash ?: "0".repeat(24)).take(24)
        return state.peerWallets.mapNotNull { pw ->
            if (pw.ringPublicKeyBase64.isNotBlank()) {
                DagRingSignatureEngine.DagRingMember(
                    memberId = pw.userId,
                    publicKeyBase64 = pw.ringPublicKeyBase64,
                    sourceRound = roundRef,
                    dagVertexHash = vHash,
                    isLivePeerKey = true
                )
            } else null
        }
    }

    private fun findRecipientKemKey(address: String, peers: List<PeerWalletSummary>): String? {
        return peers.find {
            it.walletAddress.equals(address, ignoreCase = true) || it.userId == address
        }?.kemPublicKeyBase64?.takeIf { it.isNotBlank() }
    }

    private fun loadKnownAddressesOnly(identity: SovereignP2pIdentity): Set<String> {
        val prefs = addressPrefs(identity.peerId)
        val savedActive = prefs.getString(KEY_ACTIVE_RANDOM_ADDRESS, null)
            ?.takeIf { DtraTransactionPolicy.isValidDtraAddress(it) }
            ?: DtraTransactionPolicy.generateRandomDtraAddress().also {
                prefs.edit().putString(KEY_ACTIVE_RANDOM_ADDRESS, it).apply()
            }
        val otherMains = (availableProfilesFlow.value
            .filter { it.peerId != identity.peerId }
            .map { it.mainWalletAddress.trim().lowercase(Locale.US) } +
            latestKnownPeerMainAddresses)
            .filter { it.isNotEmpty() }
            .toSet()
        return buildSet {
            add(identity.mainWalletAddress.lowercase(Locale.US))
            add(savedActive.lowercase(Locale.US))
            prefs.getStringSet(KEY_KNOWN_RANDOM_ADDRESSES, emptySet())?.forEach { a ->
                val clean = a.trim().lowercase(Locale.US)
                if (clean.isNotEmpty() && clean !in otherMains) add(clean)
            }
        }
    }

    private fun loadAddressPrefsForIdentity(identity: SovereignP2pIdentity) {
        val prefs = addressPrefs(identity.peerId)
        val savedActive = prefs.getString(KEY_ACTIVE_RANDOM_ADDRESS, null)
            ?.takeIf { DtraTransactionPolicy.isValidDtraAddress(it) }
            ?: DtraTransactionPolicy.generateRandomDtraAddress().also {
                prefs.edit().putString(KEY_ACTIVE_RANDOM_ADDRESS, it).apply()
            }
        val known = loadKnownAddressesOnly(identity)
        knownWalletAddressesByPeer[identity.peerId] = known
        activeRandomAddressFlow.value = savedActive
        knownWalletAddressesFlow.value = known
    }

    private fun addressPrefs(uid: String) =
        getApplication<Application>().getSharedPreferences("dtra_wallet_addrs_${uid.take(28)}", Context.MODE_PRIVATE)

    private fun rememberKnownAddresses(uid: String, vararg addresses: String) {
        val otherMains = (availableProfilesFlow.value
            .filter { it.peerId != uid }
            .map { it.mainWalletAddress.trim().lowercase(Locale.US) } +
            latestKnownPeerMainAddresses)
            .filter { it.isNotEmpty() }
            .toSet()
        val normalized = addresses
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() && it !in otherMains }
        if (normalized.isEmpty()) return
        val existing = knownWalletAddressesByPeer[uid]
            ?: addressPrefs(uid).getStringSet(KEY_KNOWN_RANDOM_ADDRESSES, emptySet())
                ?.map { it.trim().lowercase(Locale.US) }
                ?.filter { it.isNotEmpty() && it !in otherMains }
                ?.toSet()
            ?: emptySet()
        if (normalized.all { it in existing }) return
        val updated = existing + normalized
        knownWalletAddressesByPeer[uid] = updated
        addressPrefs(uid).edit().putStringSet(KEY_KNOWN_RANDOM_ADDRESSES, updated).apply()
        if (activeIdentityFlow.value.peerId == uid) {
            knownWalletAddressesFlow.value = updated
        }
    }

    private fun rotateAndPersistRandomAddress(currentActive: String = activeRandomAddressFlow.value): String {
        val uid = activeIdentityFlow.value.peerId
        val next = DtraTransactionPolicy.generateRandomDtraAddress()
        val existing = knownWalletAddressesByPeer[uid] ?: knownWalletAddressesFlow.value
        val updatedSet = buildSet {
            addAll(existing)
            currentActive.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            next.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
        }
        knownWalletAddressesByPeer[uid] = updatedSet
        addressPrefs(uid).edit()
            .putString(KEY_ACTIVE_RANDOM_ADDRESS, next)
            .putStringSet(KEY_KNOWN_RANDOM_ADDRESSES, updatedSet)
            .apply()
        activeRandomAddressFlow.value = next
        knownWalletAddressesFlow.value = updatedSet
        return next
    }

    private fun harvestOwnedAddresses(
        mainAddress: String,
        blocks: List<LedgerBlock>,
        myOwnedNodeIds: Set<String>
    ): Set<String> = buildSet {
        if (mainAddress.isNotBlank()) add(mainAddress.trim().lowercase(Locale.US))
        for (block in blocks) {
            for (rec in block.records) {
                if (rec.isTampered || rec.signerNodeId !in myOwnedNodeIds) continue
                DtraTransactionPolicy.parseTxAddress(rec)?.trim()?.lowercase(Locale.US)?.takeIf { it.startsWith("dtra-pq1") }?.let(::add)
                if (rec.recordType == RecordType.TOKEN_TRANSFER) {
                    DtraTokenRegistry.parsePayloadField(rec.payload, "from")?.trim()?.lowercase(Locale.US)?.takeIf { it.startsWith("dtra-pq1") }?.let(::add)
                }
            }
        }
    }

    private fun collectAdminWalletAddresses(
        validators: List<ValidatorNode>,
        blocks: List<LedgerBlock>,
        peerWallets: List<PeerWalletSummary>,
        identity: SovereignP2pIdentity,
        activeRandomAddr: String,
        knownWalletAddresses: Set<String>
    ): Set<String> {
        val allPins = (identityManager.pinnedAdminKeySha3s() + DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3)
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.length == 64 }
            .toSet()

        val adminPeersByPin = if (allPins.isNotEmpty()) {
            peerWallets.filter { peer ->
                val fp = DtraTokenRegistry.computePublicKeySha3(peer.pgpPublicKeyBase64)
                fp.isNotEmpty() && fp in allPins
            }.map { it.walletAddress.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }

        return buildSet {
            addAll(adminPeersByPin)
            if (identity.isTreasuryAdmin) {
                add(identity.mainWalletAddress)
                if (activeRandomAddr.isNotBlank()) add(activeRandomAddr.trim())
                addAll(knownWalletAddresses)
            } else if (allPins.isEmpty()) {
                val signerToOwner = validators.associate { it.id to it.ownerUid }
                val launchUids = blocks.asSequence()
                    .flatMap { it.records.asSequence() }
                    .filter { !it.isTampered && it.recordType == RecordType.TOKEN_LAUNCH }
                    .mapNotNull { signerToOwner[it.signerNodeId]?.takeIf(String::isNotBlank) }
                    .toSet()
                peerWallets.filter { it.userId in launchUids && it.walletAddress.isNotBlank() }
                    .forEach { add(it.walletAddress.trim()) }
            }
        }
    }

    private fun detectAndPersistNewDeposits(
        uid: String,
        blocks: List<LedgerBlock>,
        normalizedTargets: Set<String>,
        myNodeIds: Set<String>,
        isAdmin: Boolean
    ): DepositAlert? {
        if (normalizedTargets.isEmpty()) return null
        val depositPrefs = getApplication<Application>().getSharedPreferences("dtra_deposit_alerts_${uid.take(28)}", Context.MODE_PRIVATE)
        val storedIds = depositPrefs.getStringSet("seen_deposit_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        val matchingAlerts = mutableListOf<DepositAlert>()
        var idsDirty = false

        for (block in blocks.sortedBy { it.index }) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered || rec.id in storedIds) continue
                // Never alert on seeded genesis placeholder records
                if (rec.blockIndex in 1..2 || rec.payload.contains("seeded_genesis=true")) {
                    storedIds.add(rec.id)
                    idsDirty = true
                    continue
                }
                val toAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US) ?: continue
                if (toAddr !in normalizedTargets) continue
                val fromAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "from")?.trim()?.lowercase(Locale.US)
                if (fromAddr != null && fromAddr in normalizedTargets) continue
                if (rec.recordType in setOf(RecordType.TREASURY_SEND, RecordType.TOKEN_TRANSFER)) {
                    if (isAdmin && rec.recordType == RecordType.TREASURY_SEND && rec.signerNodeId in myNodeIds) continue
                    val symbol = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: DtraTokenRegistry.SAFETH_CASH.symbol
                    val amt = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                    if (amt > BigInteger.ZERO) {
                        storedIds.add(rec.id)
                        idsDirty = true
                        matchingAlerts.add(DepositAlert(rec.id, symbol, DtraTokenRegistry.formatWholeUnits(amt), block.consensusRound, rec.timestampMillis))
                    }
                } else if (rec.recordType == RecordType.SAFETH_TRANSFER && (fromAddr != null || rec.signerNodeId !in myNodeIds) && rec.contributionCredits > 0L) {
                    storedIds.add(rec.id)
                    idsDirty = true
                    matchingAlerts.add(DepositAlert(rec.id, DtraTokenRegistry.SAFETH_CASH.symbol, String.format(Locale.US, "%.3f", rec.contributionCredits / 1000.0), block.consensusRound, rec.timestampMillis))
                }
            }
        }
        if (idsDirty || !depositPrefs.getBoolean("baseline_initialized", false)) {
            depositPrefs.edit()
                .putBoolean("baseline_initialized", true)
                .putStringSet("seen_deposit_ids", storedIds)
                .commit()
        }
        return matchingAlerts.lastOrNull()
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) return cursor.getString(nameIdx) ?: "uploaded_export.csv"
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "uploaded_export.csv"
    }

    private data class CoreSnapshot(
        val validators: List<ValidatorNode>,
        val rawBlocks: List<LedgerBlock>,
        val pendingRecords: List<LedgerRecord>,
        val peers: List<PeerWalletSummary>,
        val identity: SovereignP2pIdentity
    )

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private object DatabaseHolderShim
    private object DltDatabaseHolder {
        fun get(app: Application) = com.example.data.DltDatabase.getInstance(app)
    }

    companion object {
        private const val KEY_ACTIVE_RANDOM_ADDRESS = "active_random_address"
        private const val KEY_KNOWN_RANDOM_ADDRESSES = "known_random_addresses"
        private const val KEY_PRIVACY_DEFAULT_ON = "privacy_default_on"
        private const val KEY_ALLOW_PRICE_API_LAN = "allow_price_api_lan"
        private const val KEY_STRICT_TOR_ONLY = "strict_tor_only"
        private const val KEY_TRANSPORT_POLICY = "transport_privacy_policy"
        private const val KEY_SUPPRESS_MDNS = "suppress_mdns"
        private const val KEY_COVER_TRAFFIC = "cover_traffic"

        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = DltViewModel(application) as T
        }
    }
}
