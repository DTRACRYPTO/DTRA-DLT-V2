package com.example.ui

import android.app.Application
import android.content.Context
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
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.BuyerDatasetPackage
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraDataNft
import com.example.dlt.DtraPriceOracle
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
import com.example.dlt.ProductCategory
import com.example.dlt.RecordType
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TreasuryPurchaseConfig
import com.example.dlt.TreasurySendValidationResult
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraContractRegistry
import com.example.dlt.formatSafeth
import com.example.notifications.DepositAlert
import com.example.notifications.DepositNotificationHelper
import com.example.p2p.ChatWipeSignal
import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.P2pIdentityManager
import com.example.p2p.P2pInviteCodec
import com.example.p2p.PeerWalletSummary
import com.example.p2p.SovereignP2pIdentity
import kotlinx.coroutines.Dispatchers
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
import java.util.Locale
import java.util.UUID

class DltViewModel(application: Application) : AndroidViewModel(application) {

    private val database = DltDatabaseHolder.get(application)
    private val localDao = database.dltDao()
    private val repository = com.example.data.DltRepository(localDao, application)
    private val identityManager = P2pIdentityManager(application)
    private val contractEngine = DtraSmartContractEngine()

    private val activeIdentityFlow = MutableStateFlow(identityManager.getOrCreateActiveIdentity())
    private val availableProfilesFlow = MutableStateFlow(identityManager.listProfiles())
    private val localTamperedRecords = MutableStateFlow<Set<String>>(emptySet())
    private val knownWalletAddressesFlow = MutableStateFlow<Set<String>>(emptySet())
    private val activeRandomAddressFlow = MutableStateFlow(DtraTransactionPolicy.generateRandomDtraAddress())

    // Ephemeral PGP messages live EXCLUSIVELY in RAM — NEVER written to Room, SharedPreferences, or files.
    private val ephemeralMessagesFlow = MutableStateFlow<List<EphemeralPgpMessageUi>>(emptyList())

    private val privacyPrefs by lazy {
        getApplication<Application>().getSharedPreferences("dtra_privacy_defaults_v1", Context.MODE_PRIVATE)
    }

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
            knownWalletAddresses = knownWalletAddressesFlow.value
        )
    )
    val uiState: StateFlow<DltUiState> = _uiState.asStateFlow()

    init {
        loadAddressPrefsForIdentity(activeIdentityFlow.value)
        meshEngine.start(toPeerSummary(activeIdentityFlow.value))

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
                val invite = meshEngine.currentInviteUri()
                tcpPeers.forEach { p ->
                    runCatching { repository.upsertPeerWallet(p) }
                }
                _uiState.update { curr ->
                    curr.copy(
                        p2pMeshStatus = status,
                        localP2pInviteUri = invite,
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
                    val msgUi = EphemeralPgpMessageUi(
                        messageId = verified.messageId,
                        peerId = verified.senderPeerId,
                        peerAlias = verified.senderAlias,
                        senderPgpKeyId = verified.senderPgpKeyId,
                        isOutgoing = false,
                        pgpSignatureVerified = verified.pgpSignatureVerified,
                        sentAtMillis = verified.sentAtMillis,
                        ttlMillis = verified.ttlMillis,
                        expiresAtMillis = verified.expiresAtMillis,
                        remainingSeconds = ((verified.expiresAtMillis - now) / 1000L).coerceAtLeast(1L),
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
                repository.peerWalletsFlow,
                activeIdentityFlow
            ) { validators, rawBlocks, peers, identity ->
                Quad(validators, rawBlocks, peers, identity)
            }

            val marketFlow = combine(
                repository.marketplaceItemsFlow,
                repository.escrowsFlow,
                repository.nftsFlow,
                localTamperedRecords
            ) { items, escrows, nfts, tampered ->
                Quad(items, escrows, nfts, tampered)
            }

            combine(
                coreFlow,
                marketFlow,
                ephemeralMessagesFlow,
                knownWalletAddressesFlow
            ) { (validators, rawBlocks, dbPeers, identity), (items, escrows, nfts, tamperedIds), ramMsgs, knownAddrs ->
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

                val myOwnedNodeIds = validators
                    .filter { it.isLocalDeviceNode || it.ownerUid == identity.peerId }
                    .map { it.id }
                    .toSet()

                val harvested = harvestOwnedAddresses(
                    mainAddress = identity.mainWalletAddress,
                    blocks = blocks,
                    myOwnedNodeIds = myOwnedNodeIds
                )
                if (harvested.isNotEmpty()) rememberKnownAddresses(identity.peerId, *harvested.toTypedArray())

                val latestKnown = knownWalletAddressesFlow.value
                val adminAddrs = collectAdminWalletAddresses(
                    validators = validators,
                    blocks = blocks,
                    peerWallets = mergedPeers,
                    identity = identity,
                    activeRandomAddr = activeRandomAddressFlow.value,
                    knownWalletAddresses = latestKnown
                )

                val tokenStates = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveTokenStates(blocks, adminAddrs)
                }
                val treasurySends = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveRecentTreasurySends(blocks)
                }
                val walletTargets = buildSet {
                    add(identity.mainWalletAddress)
                    add(activeRandomAddressFlow.value)
                    addAll(latestKnown)
                }
                val receivedBalances = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveReceivedTokenBalances(blocks, walletTargets)
                }
                val isAdmin = DtraTokenRegistry.isAuthorizedMinter(identity.emailAlias)
                val walletActivity = withContext(Dispatchers.Default) {
                    DtraTokenRegistry.deriveWalletDagActivity(
                        blocks = blocks,
                        walletAddresses = walletTargets,
                        ownedNodeIds = myOwnedNodeIds,
                        isAdmin = isAdmin
                    )
                }
                val liveOracle = withContext(Dispatchers.Default) {
                    DtraPriceOracle.compute(
                        tokenStates = tokenStates,
                        blocks = blocks,
                        marketplaceItems = items,
                        escrows = escrows,
                        adminWalletAddresses = adminAddrs
                    )
                }
                contractEngine.syncLiveDeployments(blocks)
                val syncedContract = contractEngine.syncPersistedNfts(nfts)

                val normalizedTargets = walletTargets.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
                val newlyArrivedAlert = detectAndPersistNewDeposits(
                    uid = identity.peerId,
                    blocks = blocks,
                    normalizedTargets = normalizedTargets,
                    myNodeIds = myOwnedNodeIds,
                    isAdmin = isAdmin
                )
                if (newlyArrivedAlert != null) {
                    CashRegisterSoundPlayer.playCashRegisterChime(getApplication())
                    DepositNotificationHelper.showDepositNotification(getApplication(), newlyArrivedAlert)
                }

                _uiState.update { curr ->
                    val localNodes = validators.filter { it.isLocalDeviceNode }
                    val signerValid = localNodes.any { it.id == curr.selectedSignerNodeId }
                    curr.copy(
                        isInitializing = false,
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
                        blocks = blocks,
                        marketplaceItems = items,
                        escrows = escrows,
                        contractState = syncedContract,
                        buyerPackages = buyerPkgs,
                        nativeTokenStates = tokenStates,
                        recentTreasurySends = treasurySends,
                        receivedTokenBalances = receivedBalances,
                        walletDagActivity = walletActivity,
                        priceOracle = liveOracle,
                        peerWallets = mergedPeers,
                        ephemeralMessages = ramMsgs,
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
        wipeAllEphemeralMessagesNow(silent = true)
        meshEngine.shutdown()
        super.onCleared()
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

    private fun activateIdentity(identity: SovereignP2pIdentity, statusText: String) {
        loadAddressPrefsForIdentity(identity)
        availableProfilesFlow.value = identityManager.listProfiles()
        activeIdentityFlow.value = identity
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
        _uiState.update { it.copy(statusMessage = "Scanning local network via NSD (_dtra-pqc._tcp.) for peer devices…") }
    }

    private fun triggerDandelionBroadcast() {
        viewModelScope.launch {
            val id = activeIdentityFlow.value
            val snap = repository.exportP2pSnapshot(id.peerId, id.displayAlias)
            meshEngine.broadcastSnapshotWithDandelion(snap)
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
                        remainingSeconds = ((nextExpiry - now) / 1000L).coerceAtLeast(1L)
                    )
                } else msg
            }
        }
        _uiState.update { it.copy(selectedChatPeerId = peerId, chatStatusMessage = null) }
    }

    fun setChatTtl(ttlMillis: Long) {
        _uiState.update { it.copy(selectedChatTtlMillis = ttlMillis) }
    }

    fun setChatBurnAfterRead(enabled: Boolean) {
        _uiState.update { it.copy(chatBurnAfterRead = enabled) }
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
        val ttl = state.selectedChatTtlMillis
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
                    val uiMsg = EphemeralPgpMessageUi(
                        messageId = armoredEnvelope.messageId,
                        peerId = targetPeer.userId,
                        peerAlias = targetPeer.displayName,
                        senderPgpKeyId = identity.pgpKeyId,
                        isOutgoing = true,
                        pgpSignatureVerified = true,
                        sentAtMillis = armoredEnvelope.sentAtMillis,
                        ttlMillis = armoredEnvelope.ttlMillis,
                        expiresAtMillis = armoredEnvelope.expiresAtMillis,
                        remainingSeconds = ((armoredEnvelope.expiresAtMillis - now) / 1000L).coerceAtLeast(1L),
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
                ringKeyPair = identity.toDagRingKeyPair(),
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
        val symbol = DtraTokenRegistry.symbolForWalletLabel(selectedTokenName)
        val tokenState = state.launchedTokenState(symbol)
        val cleanedNumberText = amountSafethText.trim().replace(",", "").replace("_", "")
        val wholeAmountNormalized = DtraTokenRegistry.parseWholeOrZeroDecimalAmount(cleanedNumberText)

        if (state.isTokenAdmin) {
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
            val shouldRoutePeerToken = symbol != DtraTokenRegistry.SAFETH_CASH.symbol ||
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
        val totalRequiredUnits = microAmount * 10L + DtraTransactionPolicy.TEAM_FEE_TEN_THOUSANDTHS
        if (totalRequiredUnits > state.availableSafethTenThousandths) {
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
                ringKeyPair = identity.toDagRingKeyPair(),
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
                val okMsg = "$modeLabel ${formatSafeth(microAmount)} -> ${cleanRecipient.take(16)}… on Round #${sealedBlock?.consensusRound ?: 0} (${"%.1f".format(elapsedMs)} ms)."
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
                ringKeyPair = identity.toDagRingKeyPair(),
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
                ringKeyPair = identity.toDagRingKeyPair(),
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
                ringKeyPair = identity.toDagRingKeyPair(),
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
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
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
        val authenticatedLivePeerIds = buildSet {
            if (localPeerId.isNotBlank()) add(localPeerId)
            add("local-device")
            liveRemotePeers.forEach { if (it.userId.isNotBlank()) add(it.userId) }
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
        if (!state.isTokenAdmin) {
            _uiState.update { it.copy(statusMessage = "Unlock Safeth Ministries Treasury alias in Identity Vault to launch genesis supply.") }
            return
        }
        val toLaunch = state.nativeTokenStates.filter { !it.isLaunched }.map { it.spec }
        if (toLaunch.isEmpty()) return
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.launchNativeTokensSuite(toLaunch, caller.id).onSuccess { round ->
                triggerDandelionBroadcast()
                _uiState.update { it.copy(isBusy = false, statusMessage = "Launched SFT 21M, DTRA 10M & Safeth Cash 3.14B on Round #${round.consensusRound}.") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun launchAllTokensAndContracts() {
        val state = _uiState.value
        if (!state.isTokenAdmin) {
            _uiState.update {
                it.copy(
                    statusMessage = "Unlock Safeth Ministries Treasury alias in Identity Vault to launch tokens & contracts.",
                    contractDeployMessage = "Admin alias required (${DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL}) to launch genesis tokens & contracts.",
                    contractDeployIsError = true
                )
            }
            return
        }
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        val unlaunchedTokens = state.nativeTokenStates.filter { !it.isLaunched }.map { it.spec }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    contractDeployMessage = "Launching 3 tokens & 5 PQC smart contracts onto Sovereign P2P DAG…",
                    contractDeployIsError = false
                )
            }
            if (unlaunchedTokens.isNotEmpty()) {
                val vaultOut = withContext(Dispatchers.Default) {
                    DtraContractRegistry.walletVaultContract.execute(
                        ContractCallInput(
                            callerNode = caller,
                            method = "launchAllTokensGenesis",
                            arguments = mapOf("callerEmail" to state.userEmail),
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

            repository.launchTokensAndContractsOneClick(unlaunchedTokens, caller.id).onSuccess { round ->
                val updated = withContext(Dispatchers.Default) {
                    contractEngine.launchAllContractsOnDlt(caller, round.consensusRound)
                }
                triggerDandelionBroadcast()
                val okMsg = if (unlaunchedTokens.isNotEmpty()) {
                    "One-Click Launch Complete (Round #${round.consensusRound}): All 3 Tokens (SFT 21M, DTRA 10M, SAFETH 3.14B) & 5/5 PQC Smart Contracts live on P2P DAG!"
                } else {
                    "One-Click Sync Complete (Round #${round.consensusRound}): 3/3 Tokens active & 5/5 PQC Smart Contracts re-deployed on P2P DAG!"
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updated,
                        contractDeployMessage = okMsg,
                        contractDeployIsError = false,
                        statusMessage = okMsg
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "One-click launch failed"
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
        val validation = DtraTokenRegistry.validateMintRequest(DtraTokenRegistry.SAFETH_CASH.symbol, rawAmountText, state.nativeTokenStates, state.userEmail)
        if (validation is MintValidationResult.Rejected) {
            _uiState.update { it.copy(statusMessage = validation.reason) }
            return
        }
        val allowed = validation as MintValidationResult.Allowed
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.mintSafethCashSupply(allowed.spec, allowed.mintAmount, allowed.newTotalSupply, memo, caller.id, state.activeRandomDtraAddress)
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
        val validation = DtraTokenRegistry.validateTreasurySendRequest(symbol, rawAmountText, recipientAddress, state.nativeTokenStates, state.userEmail, adminAddrs)
        if (validation is TreasurySendValidationResult.Rejected) {
            _uiState.update { it.copy(statusMessage = validation.reason, walletSendMessage = validation.reason, walletSendIsError = true) }
            return
        }
        val allowed = validation as TreasurySendValidationResult.Allowed
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return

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
                ringKeyPair = identity.toDagRingKeyPair(),
                peerRingKeys = peerRingMembersFromState(state),
                recipientKemPublicKeyBase64 = findRecipientKemKey(allowed.recipientAddress, state.peerWallets)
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
        val spec = DtraTokenRegistry.findBySymbol(cleanSymbol) ?: return
        val cleanRecipient = recipientAddress.trim()
        val requestedWhole = DtraTokenRegistry.parseWholeOrZeroDecimalAmount(rawAmountText) ?: return

        val candidateAddresses = buildList {
            if (state.walletAddress.isNotBlank()) add(state.walletAddress)
            if (state.activeRandomDtraAddress.isNotBlank()) add(state.activeRandomDtraAddress)
            addAll(state.knownWalletAddresses)
        }.distinctBy { it.lowercase(Locale.US) }

        val addressBalances = candidateAddresses.map { addr ->
            addr to (DtraTokenRegistry.deriveReceivedTokenBalances(state.blocks, setOf(addr))[cleanSymbol] ?: BigInteger.ZERO)
        }.filter { it.second > BigInteger.ZERO }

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
            rawAmountText = transferLegs.firstOrNull()?.second?.toString() ?: requestedWhole.toString(),
            fromAddress = primaryFrom,
            recipientAddress = cleanRecipient,
            ownedBalances = mapOf(cleanSymbol to (transferLegs.firstOrNull()?.second ?: BigInteger.ZERO))
        )
        if (validation is PeerTokenSendValidationResult.Rejected) {
            _uiState.update { it.copy(walletSendMessage = validation.reason, walletSendIsError = true, statusMessage = validation.reason) }
            return
        }
        val localNodes = state.validators.filter { it.isLocalDeviceNode }
        val caller = localNodes.find { it.id == state.selectedSignerNodeId } ?: localNodes.firstOrNull() ?: return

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
                ringKeyPair = identity.toDagRingKeyPair(),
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

    fun refreshPurchaseQuotes() {
        if (_uiState.value.isRefreshingPurchaseQuotes) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingPurchaseQuotes = true) }
            val quotes = TokenPurchaseManager.fetchLiveSpotQuotes()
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

    private fun loadAddressPrefsForIdentity(identity: SovereignP2pIdentity) {
        val prefs = addressPrefs(identity.peerId)
        val savedActive = prefs.getString(KEY_ACTIVE_RANDOM_ADDRESS, null)
            ?.takeIf { DtraTransactionPolicy.isValidDtraAddress(it) }
            ?: DtraTransactionPolicy.generateRandomDtraAddress().also {
                prefs.edit().putString(KEY_ACTIVE_RANDOM_ADDRESS, it).apply()
            }
        val known = buildSet {
            add(identity.mainWalletAddress.lowercase(Locale.US))
            add(savedActive.lowercase(Locale.US))
            prefs.getStringSet(KEY_KNOWN_RANDOM_ADDRESSES, emptySet())?.forEach { a ->
                val clean = a.trim().lowercase(Locale.US)
                if (clean.isNotEmpty()) add(clean)
            }
        }
        activeRandomAddressFlow.value = savedActive
        knownWalletAddressesFlow.value = known
    }

    private fun addressPrefs(uid: String) =
        getApplication<Application>().getSharedPreferences("dtra_wallet_addrs_${uid.take(28)}", Context.MODE_PRIVATE)

    private fun rememberKnownAddresses(uid: String, vararg addresses: String) {
        val normalized = addresses.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
        if (normalized.isEmpty()) return
        val existing = knownWalletAddressesFlow.value
        if (normalized.all { it in existing }) return
        val updated = existing + normalized
        addressPrefs(uid).edit().putStringSet(KEY_KNOWN_RANDOM_ADDRESSES, updated).apply()
        knownWalletAddressesFlow.value = updated
    }

    private fun rotateAndPersistRandomAddress(currentActive: String = activeRandomAddressFlow.value): String {
        val uid = activeIdentityFlow.value.peerId
        val next = DtraTransactionPolicy.generateRandomDtraAddress()
        val updatedSet = buildSet {
            addAll(knownWalletAddressesFlow.value)
            currentActive.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            next.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
        }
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
        val adminUids = buildSet {
            if (DtraTokenRegistry.isAuthorizedMinter(identity.emailAlias)) add(identity.peerId)
            val signerToOwner = validators.associate { it.id to it.ownerUid }
            for (blk in blocks) {
                for (rec in blk.records) {
                    if (!rec.isTampered && rec.recordType in setOf(RecordType.TOKEN_LAUNCH, RecordType.TOKEN_MINT, RecordType.TREASURY_SEND)) {
                        signerToOwner[rec.signerNodeId]?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
        }
        return buildSet {
            peerWallets.filter { it.userId in adminUids && it.walletAddress.isNotBlank() }.forEach { add(it.walletAddress.trim()) }
            if (DtraTokenRegistry.isAuthorizedMinter(identity.emailAlias)) {
                add(identity.mainWalletAddress)
                if (activeRandomAddr.isNotBlank()) add(activeRandomAddr.trim())
                addAll(knownWalletAddresses)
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
        val baselineDone = depositPrefs.getBoolean("baseline_initialized", false)
        val storedIds = depositPrefs.getStringSet("seen_deposit_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
        val matchingAlerts = mutableListOf<DepositAlert>()

        for (block in blocks.sortedBy { it.index }) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered || rec.id in storedIds) continue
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
                        matchingAlerts.add(DepositAlert(rec.id, symbol, DtraTokenRegistry.formatWholeUnits(amt), block.consensusRound, rec.timestampMillis))
                    }
                } else if (rec.recordType == RecordType.SAFETH_TRANSFER && rec.signerNodeId !in myNodeIds && rec.contributionCredits > 0L) {
                    storedIds.add(rec.id)
                    matchingAlerts.add(DepositAlert(rec.id, DtraTokenRegistry.SAFETH_CASH.symbol, String.format(Locale.US, "%.3f", rec.contributionCredits / 1000.0), block.consensusRound, rec.timestampMillis))
                }
            }
        }
        if (!baselineDone) {
            depositPrefs.edit().putBoolean("baseline_initialized", true).putStringSet("seen_deposit_ids", storedIds).apply()
            return null
        }
        if (matchingAlerts.isEmpty()) return null
        depositPrefs.edit().putStringSet("seen_deposit_ids", storedIds).apply()
        return matchingAlerts.lastOrNull()
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) return cursor.getString(nameIdx) ?: "uploaded_export.csv"
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "uploaded_export.csv"
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private object DatabaseHolderShim
    private object DltDatabaseHolder {
        fun get(app: Application) = com.example.data.DltDatabase.getInstance(app)
    }

    companion object {
        private const val KEY_ACTIVE_RANDOM_ADDRESS = "active_random_address"
        private const val KEY_KNOWN_RANDOM_ADDRESSES = "known_random_addresses"
        private const val KEY_PRIVACY_DEFAULT_ON = "privacy_default_on"

        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = DltViewModel(application) as T
        }
    }
}
