package com.example.cloud

import android.content.Context
import com.example.R
import com.example.crypto.ImageNftVault
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.SealedNftImage
import com.example.data.DltDao
import com.example.data.ValidatorEntity
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CsvParsePreview
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraDataNft
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.ProductCategory
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.example.dlt.formatSafeth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.UUID

class FirestoreDltRepository(
    private val dao: DltDao,
    private val appContext: Context,
    private val currentUid: String,
    private val userDisplayName: String
) {
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )

    private val uidPrefix: String = currentUid
        .replace(Regex("[^a-zA-Z0-9_-]"), "")
        .ifBlank { "peer" }
        .take(12)

    private val localNodePrefix = "${uidPrefix}_node_"
    private val activeListeners = Collections.synchronizedList(mutableListOf<ListenerRegistration>())
    private val localSeedMutex = Mutex()

    @Volatile
    private var cachedWallet: CloudUserWallet? = null

    fun detachAllListeners() {
        val snapshot = synchronized(activeListeners) {
            val copy = activeListeners.toList()
            activeListeners.clear()
            copy
        }
        snapshot.forEach { reg -> runCatching { reg.remove() } }
    }

    private fun trackListener(registration: ListenerRegistration): ListenerRegistration {
        synchronized(activeListeners) {
            activeListeners.add(registration)
        }
        return registration
    }

    private fun untrackListener(registration: ListenerRegistration) {
        synchronized(activeListeners) {
            activeListeners.remove(registration)
        }
        runCatching { registration.remove() }
    }

    fun observeWallet(): Flow<CloudUserWallet?> = callbackFlow {
        val docRef = db.collection("user_wallets").document(currentUid)
        val reg = trackListener(
            docRef.addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, "user_wallets/$currentUid")
                    close(error)
                    return@addSnapshotListener
                }
                val wallet = snap?.takeIf { it.exists() }?.toCloudWallet()
                if (wallet != null) {
                    cachedWallet = wallet
                }
                trySend(wallet)
            }
        )
        awaitClose { untrackListener(reg) }
    }

    fun observePeerWallets(): Flow<List<PeerWalletSummary>> = callbackFlow {
        val reg = trackListener(
            db.collection("peer_wallets")
                .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "peer_wallets")
                        close(error)
                        return@addSnapshotListener
                    }
                    val peers = (snap?.documents ?: emptyList())
                        .mapNotNull { it.toPeerWalletSummary() }
                        .sortedWith(
                            compareByDescending<PeerWalletSummary> { it.isOnline }
                                .thenBy { it.userId }
                        )
                    trySend(peers)
                }
        )
        awaitClose { untrackListener(reg) }
    }

    fun observeSharedValidators(): Flow<List<ValidatorNode>> = combine(
        dao.observeValidators(),
        observeRemoteNetworkNodeSnapshots()
    ) { localEntities, remoteSnaps ->
        val localNodes = localEntities
            .filter { it.id.startsWith("${uidPrefix}_") }
            .map { entity ->
                ValidatorNode(
                    id = entity.id,
                    name = entity.name,
                    role = entity.role,
                    isOnline = entity.isOnline,
                    sigAlgorithm = runCatching { PqcSignatureAlgorithm.valueOf(entity.sigAlgorithm) }
                        .getOrDefault(PqcSignatureAlgorithm.ML_DSA_65),
                    sigPublicKeyBase64 = entity.sigPublicKeyBase64,
                    sigPrivateKeyBase64 = entity.sigPrivateKeyBase64,
                    sigFingerprint = entity.sigFingerprint,
                    kemPublicKeyBase64 = entity.kemPublicKeyBase64,
                    kemPrivateKeyBase64 = entity.kemPrivateKeyBase64,
                    kemFingerprint = entity.kemFingerprint,
                    ownerUid = currentUid,
                    ownerLabel = userDisplayName.ifBlank { "This Device" },
                    isLocalDeviceNode = true
                )
            }
        val localById = localNodes.associateBy { it.id }
        val parsed = remoteSnaps.mapNotNull { snap ->
            snap.toValidatorNode(currentUid, localById)
        }
        if (parsed.isNotEmpty()) {
            // Only attach local private keys when the remote public key matches this device's keypair.
            val byId = parsed.associateBy { it.id }.toMutableMap()
            localNodes.forEach { local ->
                val remote = byId[local.id]
                byId[local.id] = if (remote != null && remote.sigPublicKeyBase64 == local.sigPublicKeyBase64) {
                    remote.copy(
                        sigPrivateKeyBase64 = local.sigPrivateKeyBase64,
                        kemPrivateKeyBase64 = local.kemPrivateKeyBase64,
                        isLocalDeviceNode = true
                    )
                } else {
                    local
                }
            }
            byId.values.sortedWith(
                compareByDescending<ValidatorNode> { it.isLocalDeviceNode }
                    .thenBy { it.ownerUid }
                    .thenBy { it.id }
            )
        } else {
            localNodes
        }
    }

    private fun observeRemoteNetworkNodeSnapshots(): Flow<List<DocumentSnapshot>> = callbackFlow {
        val reg = trackListener(
            db.collection("network_nodes")
                .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "network_nodes")
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents ?: emptyList())
                }
        )
        awaitClose { untrackListener(reg) }
    }

    private fun observeRoundSnapshots(): Flow<List<DocumentSnapshot>> = callbackFlow {
        val reg = trackListener(
            db.collection("consensus_rounds")
                .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "consensus_rounds")
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents ?: emptyList())
                }
        )
        awaitClose { untrackListener(reg) }
    }

    private fun observeRecordSnapshots(): Flow<List<DocumentSnapshot>> = callbackFlow {
        val reg = trackListener(
            db.collection("ledger_records")
                .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "ledger_records")
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents ?: emptyList())
                }
        )
        awaitClose { untrackListener(reg) }
    }

    fun observeSharedBlocks(): Flow<List<LedgerBlock>> = combine(
        observeRoundSnapshots(),
        observeRecordSnapshots()
    ) { roundDocs, recordDocs ->
        val parsedRecords = recordDocs.mapNotNull { it.toLedgerRecord() }
        val recordsByRoundId = parsedRecords.filter { it.roundDocId.isNotBlank() }
            .groupBy { it.roundDocId }
        val legacyRecordsByBlock = parsedRecords.filter { it.roundDocId.isBlank() && it.blockIndex >= 0 }
            .groupBy { it.blockIndex }

        roundDocs.mapNotNull { doc ->
            val blkIdx = doc.intField("index", -1)
            val byRound = recordsByRoundId[doc.id]
            val recs = (byRound ?: legacyRecordsByBlock[blkIdx] ?: emptyList())
                .distinctBy { it.id }
                .sortedBy { it.merkleIndex }
            doc.toLedgerBlock(recs)
        }.sortedWith(
            compareByDescending<LedgerBlock> { it.index }
                .thenByDescending { it.consensusTimestampMillis }
        )
    }

    fun observeMarketplaceItems(): Flow<List<MarketplaceItem>> = callbackFlow {
        val reg = trackListener(
            db.collection("marketplace_items")
                .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "marketplace_items")
                        close(error)
                        return@addSnapshotListener
                    }
                    val items = (snap?.documents ?: emptyList())
                        .mapNotNull { it.toMarketplaceItem(appContext) }
                        .sortedByDescending { it.createdAtMillis }
                    trySend(items)
                }
        )
        awaitClose { untrackListener(reg) }
    }

    private fun observeEscrowSecretSnapshots(): Flow<Map<String, String>> = callbackFlow {
        val path = "user_wallets/$currentUid/escrow_secrets"
        val reg = trackListener(
            db.collection("user_wallets")
                .document(currentUid)
                .collection("escrow_secrets")
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, path)
                        close(error)
                        return@addSnapshotListener
                    }
                    val secrets = (snap?.documents ?: emptyList()).associate { doc ->
                        doc.id to doc.stringField("htlcPreimage")
                    }
                    trySend(secrets)
                }
        )
        awaitClose { untrackListener(reg) }
    }

    private fun observeRawEscrowSnapshots(): Flow<List<DocumentSnapshot>> = callbackFlow {
        val reg = trackListener(
            db.collection("escrow_transactions")
                .whereArrayContains("participantUids", currentUid)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "escrow_transactions")
                        close(error)
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents ?: emptyList())
                }
        )
        awaitClose { untrackListener(reg) }
    }

    fun observeEscrows(itemsFlow: Flow<List<MarketplaceItem>>): Flow<List<EscrowTransaction>> = combine(
        observeRawEscrowSnapshots(),
        observeEscrowSecretSnapshots(),
        itemsFlow
    ) { escrowDocs, secrets, items ->
        val imgByToken = items.associate { it.nftTokenId to it.nftImagePath }
        val walletPriv = cachedWallet?.pgpKey?.privateKeyBase64 ?: ""
        escrowDocs.mapNotNull { doc ->
            doc.toEscrowTransaction(
                context = appContext,
                localWalletPgpPrivate = walletPriv,
                localPreimageByEscrowId = secrets,
                itemImagePathByTokenId = imgByToken
            )
        }.sortedByDescending { it.updatedAtMillis }
    }

    fun observeNfts(): Flow<List<DtraDataNft>> = callbackFlow {
        val reg = trackListener(
            db.collection("dtra_nfts")
                .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, "dtra_nfts")
                        close(error)
                        return@addSnapshotListener
                    }
                    val nfts = (snap?.documents ?: emptyList())
                        .mapNotNull { it.toDtraNft(appContext) }
                        .sortedByDescending { it.serialNumber }
                    trySend(nfts)
                }
        )
        awaitClose { untrackListener(reg) }
    }

    suspend fun ensureSharedNetworkInitialized(): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val localNodes = ensureLocal4NodesAndSyncToNetwork()
            val wallet = ensureUserWalletInitialized(localNodes.first())
            runCatching { upsertOwnPeerWallet(wallet, localNodes) }
            seedSharedGenesisIfNetworkEmpty(localNodes)
            migrateLegacyTemplatesToProductsIfOwned(localNodes)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "network_init")
            Result.failure(e)
        }
    }

    private suspend fun ensureLocal4NodesAndSyncToNetwork(): List<ValidatorNode> = localSeedMutex.withLock {
        val allExistingLocal = dao.getValidatorsOnce()
        var myNodes = allExistingLocal.filter { it.id.startsWith("${uidPrefix}_") }
        val shortLabel = userDisplayName.ifBlank { "Peer-$uidPrefix" }.take(24)

        val existingRemoteSnap = db.collection("network_nodes")
            .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
            .get()
            .awaitTask()
        val remotePubKeyById = existingRemoteSnap.documents.associate {
            it.id to it.stringField("sigPublicKeyBase64")
        }

        // If any local Room node collides with a remote node ID that has a different public key
        // (e.g. after app reinstall or multi-device login), clear stale local rows and mint a fresh device prefix.
        val hasKeyMismatch = myNodes.any { local ->
            val remotePub = remotePubKeyById[local.id]
            !remotePub.isNullOrBlank() && remotePub != local.sigPublicKeyBase64
        }
        if (hasKeyMismatch && myNodes.isNotEmpty()) {
            dao.deleteValidatorsByIds(myNodes.map { it.id })
            myNodes = emptyList()
        }

        if (myNodes.size < 4) {
            if (myNodes.isNotEmpty()) {
                dao.deleteValidatorsByIds(myNodes.map { it.id })
            }
            val legacyPrefixInRemote = existingRemoteSnap.documents.any { it.id.startsWith(localNodePrefix) }
            val activePrefix = if (!legacyPrefixInRemote) {
                localNodePrefix
            } else {
                val deviceTag = UUID.randomUUID().toString().replace("-", "").take(6)
                "${uidPrefix}_d${deviceTag}_node_"
            }
            val specs = listOf(
                Triple("${activePrefix}alpha", "Node-Alpha ($uidPrefix)", "Primary Gossip Proposer") to PqcSignatureAlgorithm.ML_DSA_65,
                Triple("${activePrefix}beta", "Node-Beta ($uidPrefix)", "Virtual Voting Witness") to PqcSignatureAlgorithm.ML_DSA_65,
                Triple("${activePrefix}gamma", "Node-Gamma ($uidPrefix)", "Escrow Arbitrator") to PqcSignatureAlgorithm.ML_DSA_87,
                Triple("${activePrefix}delta", "Node-Delta ($uidPrefix)", "Hash-Sig Edge Relay") to PqcSignatureAlgorithm.SLH_DSA_128F
            )
            val generated = specs.map { (meta, algo) ->
                val sigKp = QuantumCryptoEngine.generateSignatureKeyPair(algo)
                val kemKp = QuantumCryptoEngine.generateKemKeyPair()
                ValidatorEntity(
                    id = meta.first,
                    name = meta.second,
                    role = meta.third,
                    isOnline = true,
                    sigAlgorithm = algo.name,
                    sigPublicKeyBase64 = sigKp.publicKeyBase64,
                    sigPrivateKeyBase64 = sigKp.privateKeyBase64,
                    sigFingerprint = sigKp.fingerprintSha3,
                    kemPublicKeyBase64 = kemKp.publicKeyBase64,
                    kemPrivateKeyBase64 = kemKp.privateKeyBase64,
                    kemFingerprint = kemKp.fingerprintSha3
                )
            }
            dao.insertValidators(generated)
            myNodes = generated
        }

        val domainNodes = myNodes.map { ent ->
            ValidatorNode(
                id = ent.id,
                name = ent.name,
                role = ent.role,
                isOnline = ent.isOnline,
                sigAlgorithm = runCatching { PqcSignatureAlgorithm.valueOf(ent.sigAlgorithm) }
                    .getOrDefault(PqcSignatureAlgorithm.ML_DSA_65),
                sigPublicKeyBase64 = ent.sigPublicKeyBase64,
                sigPrivateKeyBase64 = ent.sigPrivateKeyBase64,
                sigFingerprint = ent.sigFingerprint,
                kemPublicKeyBase64 = ent.kemPublicKeyBase64,
                kemPrivateKeyBase64 = ent.kemPrivateKeyBase64,
                kemFingerprint = ent.kemFingerprint,
                ownerUid = currentUid,
                ownerLabel = shortLabel,
                isLocalDeviceNode = true
            )
        }

        val existingRemoteIds = existingRemoteSnap.documents
            .filter { it.stringField("ownerUid") == currentUid }
            .map { it.id }
            .toSet()

        val missing = domainNodes.filter { it.id !in existingRemoteIds }
        if (missing.isNotEmpty()) {
            val batch = db.batch()
            missing.forEach { node ->
                val slotId = node.id.substringAfterLast("_node_", node.id).ifBlank { node.id }
                batch.set(
                    db.collection("network_nodes").document(node.id),
                    node.toNetworkNodeCreateMap(
                        ownerUid = currentUid,
                        ownerLabel = shortLabel,
                        nodeSlotId = "node_$slotId"
                    )
                )
            }
            batch.commit().awaitTask()
        }

        domainNodes
    }

    private suspend fun ensureUserWalletInitialized(primaryNode: ValidatorNode): CloudUserWallet {
        val walletRef = db.collection("user_wallets").document(currentUid)
        val snap = walletRef.get().awaitTask()
        val existing = snap.takeIf { it.exists() }?.toCloudWallet()
        if (existing != null) {
            cachedWallet = existing
            return existing
        }
        val pgp = PgpEscrowEngine.generatePgpStyleKeyPair(
            userDisplayName.ifBlank { "DTRA-Peer-$uidPrefix" }
        )
        val initialAddr = "dtra-pq1${primaryNode.sigFingerprint.take(14)}"
        val wallet = CloudUserWallet(
            userId = currentUid,
            displayName = userDisplayName.ifBlank { "Peer-$uidPrefix" },
            walletAddress = initialAddr,
            pgpKey = pgp,
            knownAddresses = listOf(initialAddr.lowercase())
        )
        walletRef.set(wallet.toFirestoreCreateMap()).awaitTask()
        cachedWallet = wallet
        return wallet
    }

    suspend fun syncKnownWalletAddresses(addresses: Set<String>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleaned = addresses
                .map { it.trim().lowercase() }
                .filter { it.startsWith("dtra-pq1") && it.length in 10..120 }
                .distinct()
                .take(200)
            if (cleaned.isEmpty()) return@withContext Result.success(Unit)
            val walletRef = db.collection("user_wallets").document(currentUid)
            val snap = walletRef.get().awaitTask()
            if (!snap.exists()) return@withContext Result.success(Unit)
            val existingKnown = snap.stringListField("knownAddresses")
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
            val merged = (existingKnown + cleaned).distinct().take(200)
            if (merged.toSet() == existingKnown.toSet()) {
                return@withContext Result.success(Unit)
            }
            walletRef.update(
                mapOf(
                    "knownAddresses" to merged,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
            cachedWallet = cachedWallet?.copy(knownAddresses = merged)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "user_wallets/$currentUid")
            Result.failure(e)
        }
    }

    private suspend fun upsertOwnPeerWallet(
        wallet: CloudUserWallet,
        localNodes: List<ValidatorNode>
    ) {
        val peerRef = db.collection("peer_wallets").document(currentUid)
        val snap = peerRef.get().awaitTask()
        val safeName = wallet.displayName
            .substringBefore('@')
            .ifBlank { "Peer-$uidPrefix" }
            .take(80)
        val onlineCount = localNodes.count { it.isOnline }
        val isOnline = onlineCount > 0
        if (snap.exists()) {
            peerRef.update(
                mapOf(
                    "displayName" to safeName,
                    "walletAddress" to wallet.walletAddress.take(120),
                    "nodeCount" to onlineCount.coerceIn(0, 64),
                    "isOnline" to isOnline,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitTask()
        } else {
            peerRef.set(
                PeerWalletSummary(
                    userId = currentUid,
                    displayName = safeName,
                    walletAddress = wallet.walletAddress,
                    nodeCount = onlineCount,
                    isOnline = isOnline
                ).toFirestoreCreateMap()
            ).awaitTask()
        }
    }

    private suspend fun seedSharedGenesisIfNetworkEmpty(localNodes: List<ValidatorNode>) {
        val existingRounds = db.collection("consensus_rounds")
            .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
            .limit(1)
            .get()
            .awaitTask()
        if (!existingRounds.isEmpty) return

        val now = System.currentTimeMillis()
        val alpha = localNodes[0]
        val beta = localNodes[1]
        val gamma = localNodes[2]

        val genesisRecord = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.KEY_ATTESTATION,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "DTRA-DLT Quantum DAG Charter ($COPYRIGHT_SAFETH_MINISTRIES)",
            payload = "Shared Multi-Phone DAG-style DTRA-DLT + SAFETH Cash (0.0.1464649) + Tracking & Positive-Feedback PGP Escrow initialized. $COPYRIGHT_SAFETH_MINISTRIES.",
            rowCount = 1,
            dataBytes = 128L,
            contributionCredits = 0L,
            sanitizedColumns = "protocol, pqc_suite, bft_quorum, escrow_htlc, copyright",
            signerNode = alpha,
            timestampMillis = now - 120_000L
        )
        val contractRecords = DtraContractModule.entries.mapIndexed { idx, mod ->
            DltConsensusEngine.createContractLaunchRecord(
                contractName = mod.contractName,
                contractAddress = mod.contractAddress,
                purpose = mod.summary,
                signerNode = localNodes[idx % localNodes.size],
                timestampMillis = now - 118_000L + idx * 500L
            )
        }
        val genesisBlock = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("DTRA_DAG_ROOT_ANCHOR"),
            pendingRecords = listOf(genesisRecord) + contractRecords,
            proposer = alpha,
            allNodes = localNodes,
            timestampMillis = now - 115_000L
        ).getOrThrow()

        val (amzName, amzCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.AMAZON)
        val amzPreview = CsvDataProcessor.parseCsv(amzName, amzCsv, DataSourcePlatform.AMAZON).getOrThrow()
            .let { it.copy(sanitizedSummaryPayload = "${it.sanitizedSummaryPayload};seeded_genesis=true") }
        val amzRec = DltConsensusEngine.createCsvContributionRecord(amzPreview, beta, now - 60_000L)

        val (ebayName, ebayCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.EBAY)
        val ebayPreview = CsvDataProcessor.parseCsv(ebayName, ebayCsv, DataSourcePlatform.EBAY).getOrThrow()
            .let { it.copy(sanitizedSummaryPayload = "${it.sanitizedSummaryPayload};seeded_genesis=true") }
        val ebayRec = DltConsensusEngine.createCsvContributionRecord(ebayPreview, gamma, now - 55_000L)

        val round2Block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = genesisBlock.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("${beta.sigFingerprint}|${gamma.sigFingerprint}|R2"),
            pendingRecords = listOf(amzRec, ebayRec),
            proposer = beta,
            allNodes = localNodes,
            timestampMillis = now - 50_000L
        ).getOrThrow()

        val (temuName, temuCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.TEMU)
        val temuPreview = CsvDataProcessor.parseCsv(temuName, temuCsv, DataSourcePlatform.TEMU).getOrThrow()
            .let { it.copy(sanitizedSummaryPayload = "${it.sanitizedSummaryPayload};seeded_genesis=true") }
        val temuRec = DltConsensusEngine.createCsvContributionRecord(temuPreview, alpha, now - 10_000L)

        val round3Block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 2,
            previousHash = round2Block.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("${alpha.sigFingerprint}|${beta.sigFingerprint}|R3"),
            pendingRecords = listOf(temuRec),
            proposer = alpha,
            allNodes = localNodes,
            timestampMillis = now - 8_000L
        ).getOrThrow()

        val (seededNfts, seededListings) = buildSeededProducts(localNodes, now)

        val batch = db.batch()
        listOf(genesisBlock, round2Block, round3Block).forEach { blk ->
            val roundDocId = "round_${blk.index}_${blk.blockHash.take(10)}"
            batch.set(
                db.collection("consensus_rounds").document(roundDocId),
                blk.toConsensusRoundCreateMap(currentUid)
            )
            blk.records.forEach { rec ->
                batch.set(
                    db.collection("ledger_records").document(rec.id),
                    rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                )
            }
        }
        seededNfts.forEach { (nft, b64) ->
            batch.set(
                db.collection("dtra_nfts").document(nft.tokenId),
                nft.toFirestoreCreateMap(currentUid, b64)
            )
        }
        seededListings.forEach { (item, b64, id) ->
            batch.set(
                db.collection("marketplace_items").document(id),
                item.toFirestoreCreateMap(currentUid, b64)
            )
        }
        batch.commit().awaitTask()
    }

    private suspend fun migrateLegacyTemplatesToProductsIfOwned(localNodes: List<ValidatorNode>) {
        val legacyListingIds = listOf("mkt_amz_bundle", "mkt_hw_key", "mkt_fb_insights")
        val legacyNftIds = listOf("DTRA-NFT-0001", "DTRA-IMG-0002", "DTRA-IMG-0003", "DTRA-IMG-0004")
        val marketDocs = db.collection("marketplace_items")
            .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
            .get()
            .awaitTask()
            .documents
        val nftDocs = db.collection("dtra_nfts")
            .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
            .get()
            .awaitTask()
            .documents

        val myLegacyListings = marketDocs.filter {
            it.id in legacyListingIds &&
                it.stringField("sellerUid") == currentUid &&
                it.stringField("status") == ListingStatus.AVAILABLE.name
        }
        val myLegacyNfts = nftDocs.filter {
            it.id in legacyNftIds &&
                it.stringField("ownerUid") == currentUid &&
                it.stringField("lastEscrowId").isBlank()
        }
        val existingProductIds = marketDocs.map { it.id }.toSet()
        val existingProdNftIds = nftDocs.map { it.id }.toSet()

        if (myLegacyListings.isEmpty() && myLegacyNfts.isEmpty() && existingProductIds.contains("mkt_prod_tv")) {
            return
        }

        val now = System.currentTimeMillis()
        val (seededNfts, seededListings) = buildSeededProducts(localNodes, now)
        val batch = db.batch()
        var hasOps = false

        myLegacyListings.forEach { doc ->
            batch.delete(db.collection("marketplace_items").document(doc.id))
            hasOps = true
        }
        myLegacyNfts.forEach { doc ->
            batch.delete(db.collection("dtra_nfts").document(doc.id))
            hasOps = true
        }
        seededNfts.forEach { (nft, b64) ->
            if (nft.tokenId !in existingProdNftIds) {
                batch.set(
                    db.collection("dtra_nfts").document(nft.tokenId),
                    nft.toFirestoreCreateMap(currentUid, b64)
                )
                hasOps = true
            }
        }
        seededListings.forEach { (item, b64, id) ->
            if (id !in existingProductIds && existingProductIds.none { it.startsWith("mkt_prod_") }) {
                batch.set(
                    db.collection("marketplace_items").document(id),
                    item.toFirestoreCreateMap(currentUid, b64)
                )
                hasOps = true
            }
        }
        if (hasOps) {
            batch.commit().awaitTask()
        }
    }

    private fun buildSeededProducts(
        localNodes: List<ValidatorNode>,
        now: Long
    ): Pair<List<Pair<DtraDataNft, String>>, List<Triple<MarketplaceItem, String, String>>> {
        val alpha = localNodes[0]
        val beta = localNodes[1]
        val gamma = localNodes[2]
        val delta = localNodes.getOrElse(3) { gamma }

        val tvArt = ImageNftVault.ensureSeededItemArtwork(
            context = appContext,
            fileKey = "seed_prod_tv",
            title = "4K OLED Smart TV 55\"",
            subtitle = "DTRA-PROD-0001 • TVs • $COPYRIGHT_SAFETH_MINISTRIES",
            accentHex = 0xFF006D77.toInt()
        )
        val gamesArt = ImageNftVault.ensureSeededItemArtwork(
            context = appContext,
            fileKey = "seed_prod_games",
            title = "Retro Console & Games",
            subtitle = "DTRA-PROD-0002 • Games • $COPYRIGHT_SAFETH_MINISTRIES",
            accentHex = 0xFF1D4E89.toInt()
        )
        val bookArt = ImageNftVault.ensureSeededItemArtwork(
            context = appContext,
            fileKey = "seed_prod_book",
            title = "Applied Cryptography Book",
            subtitle = "DTRA-PROD-0003 • Books • $COPYRIGHT_SAFETH_MINISTRIES",
            accentHex = 0xFF2B6777.toInt()
        )
        val audioArt = ImageNftVault.ensureSeededItemArtwork(
            context = appContext,
            fileKey = "seed_prod_audio",
            title = "Studio ANC Headphones",
            subtitle = "DTRA-PROD-0004 • Electronics • $COPYRIGHT_SAFETH_MINISTRIES",
            accentHex = 0xFF3A5A40.toInt()
        )

        val tvB64 = ImageNftVault.encodeFileToCompactBase64(tvArt.internalPath)
        val gamesB64 = ImageNftVault.encodeFileToCompactBase64(gamesArt.internalPath)
        val bookB64 = ImageNftVault.encodeFileToCompactBase64(bookArt.internalPath)
        val audioB64 = ImageNftVault.encodeFileToCompactBase64(audioArt.internalPath)

        val wallet = cachedWallet
        val ownerAddr = wallet?.walletAddress ?: "dtra-pq1${alpha.sigFingerprint.take(14)}"
        val sellerPgp = wallet?.pgpKey?.keyId ?: "0xDTRA000000000001"
        val sellerAlias = userDisplayName.ifBlank { "SafethMerchant-$uidPrefix" }.take(40)

        val seededNfts = listOf(
            DtraDataNft(
                tokenId = "DTRA-PROD-0001",
                serialNumber = 1L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "4K OLED Smart TV 55\"",
                ownerAddress = ownerAddr,
                merkleRootSha3 = tvArt.sha3Digest,
                rowCount = 1,
                dataBytes = tvArt.byteSize,
                pqcSignaturePrefix = "${alpha.sigAlgorithm.displayName}:${tvArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 50_000L,
                isImageNft = true,
                imagePath = tvArt.internalPath,
                imageSha3 = tvArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.TVS.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ) to tvB64,
            DtraDataNft(
                tokenId = "DTRA-PROD-0002",
                serialNumber = 2L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "Retro Console & Collector Games",
                ownerAddress = ownerAddr,
                merkleRootSha3 = gamesArt.sha3Digest,
                rowCount = 1,
                dataBytes = gamesArt.byteSize,
                pqcSignaturePrefix = "${beta.sigAlgorithm.displayName}:${gamesArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 40_000L,
                isImageNft = true,
                imagePath = gamesArt.internalPath,
                imageSha3 = gamesArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.GAMES.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ) to gamesB64,
            DtraDataNft(
                tokenId = "DTRA-PROD-0003",
                serialNumber = 3L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "Applied Cryptography Hardcover Book",
                ownerAddress = ownerAddr,
                merkleRootSha3 = bookArt.sha3Digest,
                rowCount = 1,
                dataBytes = bookArt.byteSize,
                pqcSignaturePrefix = "${gamma.sigAlgorithm.displayName}:${bookArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 30_000L,
                isImageNft = true,
                imagePath = bookArt.internalPath,
                imageSha3 = bookArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.BOOKS.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ) to bookB64,
            DtraDataNft(
                tokenId = "DTRA-PROD-0004",
                serialNumber = 4L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "Studio Noise-Canceling Headphones",
                ownerAddress = ownerAddr,
                merkleRootSha3 = audioArt.sha3Digest,
                rowCount = 1,
                dataBytes = audioArt.byteSize,
                pqcSignaturePrefix = "${delta.sigAlgorithm.displayName}:${audioArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 20_000L,
                isImageNft = true,
                imagePath = audioArt.internalPath,
                imageSha3 = audioArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.ELECTRONICS.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ) to audioB64
        )

        val seededListings = listOf(
            Triple(
                MarketplaceItem(
                    id = "mkt_prod_tv",
                    title = "4K OLED Smart TV 55\"",
                    description = "Brand-new 55-inch 4K OLED HDR Smart TV. Includes screenshot-protected Product Image NFT & tracked delivery escrow.",
                    category = ProductCategory.TVS.displayName,
                    priceMicroSafeth = 4_500L,
                    sellerName = sellerAlias,
                    sellerAddress = ownerAddr,
                    sellerPgpKeyId = sellerPgp,
                    nftTokenId = "DTRA-PROD-0001",
                    nftImagePath = tvArt.internalPath,
                    nftImageSha3 = tvArt.sha3Digest,
                    nftSignaturePrefix = seededNfts[0].first.pqcSignaturePrefix,
                    status = ListingStatus.AVAILABLE,
                    createdAtMillis = now - 50_000L,
                    sellerUid = currentUid,
                    copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
                ),
                tvB64,
                "mkt_prod_tv"
            ),
            Triple(
                MarketplaceItem(
                    id = "mkt_prod_games",
                    title = "Retro Console & Collector Games",
                    description = "Dual-controller retro gaming console with 3 boxed cartridge classics. Screenshot-protected Image NFT transfers on Positive Feedback.",
                    category = ProductCategory.GAMES.displayName,
                    priceMicroSafeth = 2_400L,
                    sellerName = sellerAlias,
                    sellerAddress = ownerAddr,
                    sellerPgpKeyId = sellerPgp,
                    nftTokenId = "DTRA-PROD-0002",
                    nftImagePath = gamesArt.internalPath,
                    nftImageSha3 = gamesArt.sha3Digest,
                    nftSignaturePrefix = seededNfts[1].first.pqcSignaturePrefix,
                    status = ListingStatus.AVAILABLE,
                    createdAtMillis = now - 40_000L,
                    sellerUid = currentUid,
                    copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
                ),
                gamesB64,
                "mkt_prod_games"
            ),
            Triple(
                MarketplaceItem(
                    id = "mkt_prod_book",
                    title = "Applied Cryptography Hardcover Book",
                    description = "Collector hardcover reference book with signed Certificate Image NFT. Held in escrow until carrier tracking delivers & positive feedback is left.",
                    category = ProductCategory.BOOKS.displayName,
                    priceMicroSafeth = 1_200L,
                    sellerName = sellerAlias,
                    sellerAddress = ownerAddr,
                    sellerPgpKeyId = sellerPgp,
                    nftTokenId = "DTRA-PROD-0003",
                    nftImagePath = bookArt.internalPath,
                    nftImageSha3 = bookArt.sha3Digest,
                    nftSignaturePrefix = seededNfts[2].first.pqcSignaturePrefix,
                    status = ListingStatus.AVAILABLE,
                    createdAtMillis = now - 30_000L,
                    sellerUid = currentUid,
                    copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
                ),
                bookB64,
                "mkt_prod_book"
            ),
            Triple(
                MarketplaceItem(
                    id = "mkt_prod_audio",
                    title = "Studio Noise-Canceling Headphones",
                    description = "Wireless lossless studio headphones with PQC Product Authenticity Image NFT ($COPYRIGHT_SAFETH_MINISTRIES).",
                    category = ProductCategory.ELECTRONICS.displayName,
                    priceMicroSafeth = 1_850L,
                    sellerName = sellerAlias,
                    sellerAddress = ownerAddr,
                    sellerPgpKeyId = sellerPgp,
                    nftTokenId = "DTRA-PROD-0004",
                    nftImagePath = audioArt.internalPath,
                    nftImageSha3 = audioArt.sha3Digest,
                    nftSignaturePrefix = seededNfts[3].first.pqcSignaturePrefix,
                    status = ListingStatus.AVAILABLE,
                    createdAtMillis = now - 20_000L,
                    sellerUid = currentUid,
                    copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
                ),
                audioB64,
                "mkt_prod_audio"
            )
        )
        return seededNfts to seededListings
    }

    suspend fun regenerateUserPgpKey(): Result<PgpStyleKeyPair> = withContext(Dispatchers.Default) {
        try {
            val newKey = PgpEscrowEngine.generatePgpStyleKeyPair(
                userDisplayName.ifBlank { "DTRA-Peer-$uidPrefix" }
            )
            db.collection("user_wallets")
                .document(currentUid)
                .update(
                    mapOf(
                        "pgpKeyId" to newKey.keyId,
                        "pgpPublicKeyBase64" to newKey.publicKeyBase64,
                        "pgpPrivateKeyBase64" to newKey.privateKeyBase64,
                        "armoredPublicKey" to newKey.armoredPublicKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .awaitTask()
            cachedWallet = cachedWallet?.copy(pgpKey = newKey)
            Result.success(newKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "user_wallets/$currentUid")
            Result.failure(e)
        }
    }

    suspend fun toggleNodeOnline(nodeId: String, currentlyOnline: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val entity = dao.getValidatorsOnce().find { it.id == nodeId }
            if (entity != null) {
                dao.upsertValidator(entity.copy(isOnline = !currentlyOnline))
            }
            db.collection("network_nodes")
                .document(nodeId)
                .update(
                    mapOf(
                        "isOnline" to !currentlyOnline,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .awaitTask()
            runCatching {
                val ownNodes = dao.getValidatorsOnce().filter { it.id.startsWith(localNodePrefix) }
                val onlineCount = ownNodes.count { it.isOnline }
                db.collection("peer_wallets")
                    .document(currentUid)
                    .update(
                        mapOf(
                            "nodeCount" to onlineCount.coerceIn(0, 64),
                            "isOnline" to (onlineCount > 0),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "network_nodes/$nodeId")
            Result.failure(e)
        }
    }

    suspend fun rotateNodeKemKey(nodeId: String): Result<ValidatorNode> = withContext(Dispatchers.Default) {
        try {
            val entity = dao.getValidatorsOnce().find { it.id == nodeId }
                ?: return@withContext Result.failure(IllegalStateException("You can only rotate keys on your own device's validator nodes."))
            val newKem = QuantumCryptoEngine.generateKemKeyPair()
            val updatedEntity = entity.copy(
                kemPublicKeyBase64 = newKem.publicKeyBase64,
                kemPrivateKeyBase64 = newKem.privateKeyBase64,
                kemFingerprint = newKem.fingerprintSha3
            )
            dao.upsertValidator(updatedEntity)
            db.collection("network_nodes")
                .document(nodeId)
                .update(
                    mapOf(
                        "kemPublicKeyBase64" to newKem.publicKeyBase64,
                        "kemFingerprint" to newKem.fingerprintSha3,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .awaitTask()
            Result.success(
                ValidatorNode(
                    id = updatedEntity.id,
                    name = updatedEntity.name,
                    role = updatedEntity.role,
                    isOnline = updatedEntity.isOnline,
                    sigAlgorithm = runCatching { PqcSignatureAlgorithm.valueOf(updatedEntity.sigAlgorithm) }
                        .getOrDefault(PqcSignatureAlgorithm.ML_DSA_65),
                    sigPublicKeyBase64 = updatedEntity.sigPublicKeyBase64,
                    sigPrivateKeyBase64 = updatedEntity.sigPrivateKeyBase64,
                    sigFingerprint = updatedEntity.sigFingerprint,
                    kemPublicKeyBase64 = updatedEntity.kemPublicKeyBase64,
                    kemPrivateKeyBase64 = updatedEntity.kemPrivateKeyBase64,
                    kemFingerprint = updatedEntity.kemFingerprint,
                    ownerUid = currentUid,
                    ownerLabel = userDisplayName,
                    isLocalDeviceNode = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "network_nodes/$nodeId")
            Result.failure(e)
        }
    }

    suspend fun submitAndSettleCsvInstant(
        preview: CsvParsePreview,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<Pair<LedgerRecord, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val record = DltConsensusEngine.createCsvContributionRecord(
                preview = preview,
                signerNode = signer,
                txAddress = txAddress
            )
            val sealed = sealAndCommitSharedRound(listOf(record), signer, localValidators)
            Result.success(record to sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun submitAndSettleMicropaymentInstant(
        recipientAddress: String,
        microSafethAmount: Long,
        memo: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<Pair<LedgerRecord, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val record = DltConsensusEngine.createSafethTransferRecord(
                recipientAddress = recipientAddress.trim(),
                microSafethAmount = microSafethAmount,
                memo = memo.trim(),
                signerNode = signer,
                txAddress = txAddress
            )
            val sealed = sealAndCommitSharedRound(listOf(record), signer, localValidators)
            Result.success(record to sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun createMarketplaceListingWithImageNft(
        title: String,
        description: String,
        category: String,
        priceMicroSafeth: Long,
        sellerName: String,
        sellerAddress: String,
        sellerPgpKeyId: String,
        sealedImage: SealedNftImage,
        mintedNft: DtraDataNft,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        isAnonymous: Boolean
    ): Result<Triple<MarketplaceItem, DtraDataNft, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            val imgBase64 = ImageNftVault.encodeFileToCompactBase64(sealedImage.internalPath)
            val itemId = "mkt_${UUID.randomUUID().toString().take(8)}"
            val item = MarketplaceItem(
                id = itemId,
                title = title.trim().take(120),
                description = description.trim().take(800),
                category = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }.take(60),
                priceMicroSafeth = priceMicroSafeth,
                sellerName = sellerName.trim().take(80),
                sellerAddress = sellerAddress.trim().take(120),
                sellerPgpKeyId = sellerPgpKeyId,
                nftTokenId = mintedNft.tokenId,
                nftImagePath = sealedImage.internalPath,
                nftImageSha3 = sealedImage.sha3Digest,
                nftSignaturePrefix = mintedNft.pqcSignaturePrefix,
                status = ListingStatus.AVAILABLE,
                createdAtMillis = System.currentTimeMillis(),
                sellerUid = currentUid,
                nftImageBase64 = imgBase64,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES,
                isAnonymous = isAnonymous
            )
            val signer = localValidators.find { it.id == signerNodeId }
                ?: localValidators.firstOrNull { it.isLocalDeviceNode }
                ?: error("No local signer node")
            val nftRec = DltConsensusEngine.createNftMintRecord(mintedNft, signer)
            val listingRec = DltConsensusEngine.createMarketListingRecord(item, signer)

            val sealed = buildSharedRound(listOf(nftRec, listingRec), signer, localValidators)
            val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"

            val batch = db.batch()
            batch.set(
                db.collection("dtra_nfts").document(mintedNft.tokenId),
                mintedNft.toFirestoreCreateMap(currentUid, imgBase64)
            )
            batch.set(
                db.collection("marketplace_items").document(itemId),
                item.toFirestoreCreateMap(currentUid, imgBase64)
            )
            batch.set(
                db.collection("consensus_rounds").document(roundDocId),
                sealed.toConsensusRoundCreateMap(currentUid)
            )
            sealed.records.forEach { rec ->
                batch.set(
                    db.collection("ledger_records").document(rec.id),
                    rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                )
            }
            batch.commit().awaitTask()
            Result.success(Triple(item, mintedNft, sealed))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "marketplace_items")
            Result.failure(e)
        }
    }

    suspend fun buyItemWithEscrow(
        item: MarketplaceItem,
        buyerAddress: String,
        buyerPgpKey: PgpStyleKeyPair,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = buyerAddress.ifBlank { com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress() }
    ): Result<Pair<EscrowTransaction, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            val signer = localValidators.find { it.id == signerNodeId }
                ?: localValidators.firstOrNull { it.isLocalDeviceNode }
                ?: error("No local signer node")
            val arbitrator = localValidators.firstOrNull { it.id.endsWith("gamma") } ?: localValidators.last()
            val (preimage, hashLock) = PgpEscrowEngine.generateHtlcSecretPair()
            val escrowId = "esc_${UUID.randomUUID().toString().take(8)}"
            val now = System.currentTimeMillis()
            val sellerUid = item.sellerUid.ifBlank { currentUid }

            val lockRecord = DltConsensusEngine.createEscrowLockRecord(
                escrowId = escrowId,
                itemTitle = item.title,
                microSafethAmount = item.priceMicroSafeth,
                buyerPgpKeyId = buyerPgpKey.keyId,
                sellerPgpKeyId = item.sellerPgpKeyId,
                htlcHashLockSha3 = hashLock,
                signerNode = signer,
                timestampMillis = now,
                txAddress = txAddress
            )
            val sealed = buildSharedRound(listOf(lockRecord), signer, localValidators)
            val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"

            val escrow = EscrowTransaction(
                id = escrowId,
                itemId = item.id,
                itemTitle = item.title,
                amountMicroSafeth = item.priceMicroSafeth,
                buyerAddress = buyerAddress,
                buyerPgpKeyId = buyerPgpKey.keyId,
                buyerPgpPublicKeyBase64 = buyerPgpKey.publicKeyBase64,
                buyerPgpPrivateKeyBase64 = buyerPgpKey.privateKeyBase64,
                buyerArmoredPublicKey = buyerPgpKey.armoredPublicKey,
                sellerAddress = item.sellerAddress,
                sellerPgpKeyId = item.sellerPgpKeyId,
                arbitratorNodeName = arbitrator.name,
                htlcHashLockSha3 = hashLock,
                htlcPreimage = preimage,
                nftTokenId = item.nftTokenId,
                nftImagePath = item.nftImagePath,
                nftImageSha3 = item.nftImageSha3,
                status = EscrowStatus.FUNDED_LOCKED,
                buyerArmoredApproval = null,
                fundingBlockIndex = sealed.index,
                settlementBlockIndex = null,
                createdAtMillis = now,
                updatedAtMillis = now,
                buyerUid = currentUid,
                sellerUid = sellerUid
            )

            val batch = db.batch()
            batch.set(
                db.collection("escrow_transactions").document(escrowId),
                escrow.toFirestoreCreateMap(buyerUid = currentUid, sellerUid = sellerUid)
            )
            batch.update(
                db.collection("marketplace_items").document(item.id),
                mapOf(
                    "status" to ListingStatus.IN_ESCROW.name,
                    "buyerUid" to currentUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("user_wallets")
                    .document(currentUid)
                    .collection("escrow_secrets")
                    .document(escrowId),
                mapOf(
                    "userId" to currentUid,
                    "escrowId" to escrowId,
                    "htlcPreimage" to preimage,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("consensus_rounds").document(roundDocId),
                sealed.toConsensusRoundCreateMap(currentUid)
            )
            sealed.records.forEach { rec ->
                batch.set(
                    db.collection("ledger_records").document(rec.id),
                    rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                )
            }
            batch.commit().awaitTask()
            Result.success(escrow to sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "escrow_transactions")
            Result.failure(e)
        }
    }

    suspend fun updateEscrowTrackingDelivered(
        escrow: EscrowTransaction,
        carrier: String,
        trackingNumber: String,
        isDelivered: Boolean,
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            val cleanCarrier = carrier.trim().ifBlank { "UPS" }.take(40)
            val cleanTracking = trackingNumber.trim().take(64)
            if (cleanCarrier.length < 2 || cleanTracking.length < 4) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter carrier name and tracking number (at least 4 characters).")
                )
            }
            val now = System.currentTimeMillis()
            val newTrackingStatus = if (isDelivered) "DELIVERED" else "IN_TRANSIT"
            val newEscrowStatus = if (isDelivered) EscrowStatus.DELIVERED_AWAITING_PGP else EscrowStatus.FUNDED_LOCKED
            val deliveredAt = if (isDelivered) now else 0L

            val signer = localValidators.find { it.id == signerNodeId }
                ?: localValidators.firstOrNull { it.isLocalDeviceNode }
                ?: error("No local signer node")

            val trackingRec = DltConsensusEngine.createEscrowTrackingRecord(
                escrowId = escrow.id,
                itemTitle = escrow.itemTitle,
                carrier = cleanCarrier,
                trackingNumber = cleanTracking,
                trackingStatus = newTrackingStatus,
                signerNode = signer,
                timestampMillis = now
            )
            val sealed = buildSharedRound(listOf(trackingRec), signer, localValidators)
            val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"

            val batch = db.batch()
            batch.update(
                db.collection("escrow_transactions").document(escrow.id),
                mapOf(
                    "status" to newEscrowStatus.name,
                    "trackingCarrier" to cleanCarrier,
                    "trackingNumber" to cleanTracking,
                    "trackingStatus" to newTrackingStatus,
                    "deliveredAtMillis" to deliveredAt,
                    "updatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("consensus_rounds").document(roundDocId),
                sealed.toConsensusRoundCreateMap(currentUid)
            )
            sealed.records.forEach { rec ->
                batch.set(
                    db.collection("ledger_records").document(rec.id),
                    rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                )
            }
            batch.commit().awaitTask()

            val updated = escrow.copy(
                status = newEscrowStatus,
                trackingCarrier = cleanCarrier,
                trackingNumber = cleanTracking,
                trackingStatus = newTrackingStatus,
                deliveredAtMillis = deliveredAt,
                updatedAtMillis = now
            )
            Result.success(updated to sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "escrow_transactions/${escrow.id}")
            Result.failure(e)
        }
    }

    suspend fun markEscrowDelivered(
        escrow: EscrowTransaction,
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<Unit> {
        val carrier = escrow.trackingCarrier.ifBlank { "DTRA-Express" }
        val number = escrow.trackingNumber.ifBlank { "1Z${escrow.id.takeLast(8).uppercase()}" }
        return updateEscrowTrackingDelivered(
            escrow = escrow,
            carrier = carrier,
            trackingNumber = number,
            isDelivered = true,
            localValidators = localValidators,
            signerNodeId = signerNodeId
        ).map { Unit }
    }

    suspend fun submitFeedbackAndSettleEscrow(
        escrow: EscrowTransaction,
        isPositive: Boolean,
        stars: Int,
        comment: String,
        buyerPgpKey: PgpStyleKeyPair,
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            if (!escrow.isTrackingDelivered) {
                return@withContext Result.failure(
                    IllegalStateException("Escrow remains on hold until package tracking confirms DELIVERED.")
                )
            }
            val now = System.currentTimeMillis()
            val signer = localValidators.find { it.id == signerNodeId }
                ?: localValidators.firstOrNull { it.isLocalDeviceNode }
                ?: error("No local signer node")
            val cleanComment = comment.trim().take(240)

            if (!isPositive) {
                val negStars = stars.coerceIn(1, 3)
                val feedbackRec = DltConsensusEngine.createEscrowFeedbackRecord(
                    escrowId = escrow.id,
                    itemTitle = escrow.itemTitle,
                    rating = "NEGATIVE",
                    stars = negStars,
                    comment = cleanComment.ifBlank { "Buyer reported issue — keep escrow on hold" },
                    signerNode = signer,
                    timestampMillis = now
                )
                val sealed = buildSharedRound(listOf(feedbackRec), signer, localValidators)
                val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"

                val batch = db.batch()
                batch.update(
                    db.collection("escrow_transactions").document(escrow.id),
                    mapOf(
                        "status" to EscrowStatus.DISPUTED.name,
                        "feedbackRating" to "NEGATIVE",
                        "feedbackStars" to negStars,
                        "feedbackComment" to cleanComment,
                        "feedbackLeftAtMillis" to now,
                        "updatedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("consensus_rounds").document(roundDocId),
                    sealed.toConsensusRoundCreateMap(currentUid)
                )
                sealed.records.forEach { rec ->
                    batch.set(
                        db.collection("ledger_records").document(rec.id),
                        rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                    )
                }
                batch.commit().awaitTask()

                val disputed = escrow.copy(
                    status = EscrowStatus.DISPUTED,
                    feedbackRating = "NEGATIVE",
                    feedbackStars = negStars,
                    feedbackComment = cleanComment,
                    feedbackLeftAtMillis = now,
                    updatedAtMillis = now
                )
                return@withContext Result.success(disputed to sealed)
            }

            val posStars = stars.coerceIn(4, 5)
            val preimage = escrow.htlcPreimage.ifBlank {
                val secSnap = db.collection("user_wallets")
                    .document(currentUid)
                    .collection("escrow_secrets")
                    .document(escrow.id)
                    .get()
                    .awaitTask()
                secSnap.stringField("htlcPreimage")
            }
            if (preimage.length < 16) {
                return@withContext Result.failure(IllegalStateException("Buyer HTLC preimage secret not found on this device."))
            }

            val armoredApproval = PgpEscrowEngine.signEscrowApproval(
                buyerKey = buyerPgpKey,
                escrowId = escrow.id,
                itemTitle = escrow.itemTitle,
                amountSafethFormatted = formatSafeth(escrow.amountMicroSafeth),
                htlcPreimage = preimage
            )
            val (verified, reason) = PgpEscrowEngine.verifyEscrowApproval(
                buyerPublicKeyBase64 = escrow.buyerPgpPublicKeyBase64,
                armoredMessage = armoredApproval,
                expectedEscrowId = escrow.id,
                expectedHashLockSha3 = escrow.htlcHashLockSha3
            )
            if (!verified) {
                return@withContext Result.failure(IllegalStateException("PGP approval verification failed: $reason"))
            }

            val txMsg = "DTRA-NFT-XFER|${escrow.nftTokenId}|${escrow.sellerAddress}->${escrow.buyerAddress}|$now"
                .toByteArray(Charsets.UTF_8)
            val nftSig = QuantumCryptoEngine.sign(signer.sigAlgorithm, signer.sigPrivateKeyBase64, txMsg)

            val feedbackRec = DltConsensusEngine.createEscrowFeedbackRecord(
                escrowId = escrow.id,
                itemTitle = escrow.itemTitle,
                rating = "POSITIVE",
                stars = posStars,
                comment = cleanComment.ifBlank { "Package delivered as described ($COPYRIGHT_SAFETH_MINISTRIES)" },
                signerNode = signer,
                timestampMillis = now
            )
            val transferRecord = DltConsensusEngine.createNftTransferRecord(
                tokenId = escrow.nftTokenId,
                itemTitle = escrow.itemTitle,
                fromAddress = escrow.sellerAddress,
                toAddress = escrow.buyerAddress,
                signerNode = signer
            )
            val releaseRecord = DltConsensusEngine.createEscrowReleaseRecord(
                escrowId = escrow.id,
                itemTitle = escrow.itemTitle,
                microSafethAmount = escrow.amountMicroSafeth,
                buyerPgpKeyId = escrow.buyerPgpKeyId,
                htlcPreimage = preimage,
                armoredApprovalSha3 = QuantumCryptoEngine.sha3_256Hex(armoredApproval),
                signerNode = signer
            )

            val sealed = buildSharedRound(listOf(feedbackRec, releaseRecord, transferRecord), signer, localValidators)
            val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"

            val batch = db.batch()
            batch.update(
                db.collection("escrow_transactions").document(escrow.id),
                mapOf(
                    "status" to EscrowStatus.RELEASED_SETTLED.name,
                    "feedbackRating" to "POSITIVE",
                    "feedbackStars" to posStars,
                    "feedbackComment" to cleanComment,
                    "feedbackLeftAtMillis" to now,
                    "buyerArmoredApproval" to armoredApproval,
                    "htlcPreimage" to preimage,
                    "settlementBlockIndex" to sealed.index,
                    "updatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("marketplace_items").document(escrow.itemId),
                mapOf(
                    "status" to ListingStatus.SOLD.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("dtra_nfts").document(escrow.nftTokenId),
                mapOf(
                    "ownerUid" to currentUid,
                    "ownerAddress" to escrow.buyerAddress,
                    "pqcSignaturePrefix" to "${signer.sigAlgorithm.displayName}:${nftSig.take(20)}...",
                    "lastEscrowId" to escrow.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("consensus_rounds").document(roundDocId),
                sealed.toConsensusRoundCreateMap(currentUid)
            )
            sealed.records.forEach { rec ->
                batch.set(
                    db.collection("ledger_records").document(rec.id),
                    rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                )
            }
            batch.commit().awaitTask()

            val updated = escrow.copy(
                status = EscrowStatus.RELEASED_SETTLED,
                feedbackRating = "POSITIVE",
                feedbackStars = posStars,
                feedbackComment = cleanComment,
                feedbackLeftAtMillis = now,
                buyerArmoredApproval = armoredApproval,
                htlcPreimage = preimage,
                settlementBlockIndex = sealed.index,
                updatedAtMillis = now
            )
            Result.success(updated to sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "escrow_transactions/${escrow.id}")
            Result.failure(e)
        }
    }

    suspend fun approveAndReleaseEscrowWithPgp(
        escrow: EscrowTransaction,
        buyerPgpKey: PgpStyleKeyPair,
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock>> = submitFeedbackAndSettleEscrow(
        escrow = escrow,
        isPositive = true,
        stars = 5,
        comment = "Positive feedback verified ($COPYRIGHT_SAFETH_MINISTRIES)",
        buyerPgpKey = buyerPgpKey,
        localValidators = localValidators,
        signerNodeId = signerNodeId
    )

    private fun selectPreferredOnlineSigner(
        localValidators: List<ValidatorNode>,
        requestedSignerId: String
    ): ValidatorNode {
        val onlineSigners = localValidators.filter { it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
        val pool = if (onlineSigners.isNotEmpty()) onlineSigners else localValidators.filter { it.sigPrivateKeyBase64.isNotBlank() }
        val requested = pool.find { it.id == requestedSignerId }
        // Prefer ML-DSA (FIPS 204) for multi-record deploys/sends so batches stay compact and fast
        // while all 4 online nodes (including SLH-DSA-128f) still co-sign the BFT quorum round.
        return if (requested != null && requested.sigAlgorithm != PqcSignatureAlgorithm.SLH_DSA_128F) {
            requested
        } else {
            pool.firstOrNull { it.sigAlgorithm != PqcSignatureAlgorithm.SLH_DSA_128F }
                ?: requested
                ?: error("No local signer node with private keys is available. Wait a moment for node sync and retry.")
        }
    }

    suspend fun launchSmartContractsSuite(
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        try {
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val now = System.currentTimeMillis()
            // Ensure all 5 contract modules execute their deploy check before sealing onto the DAG.
            com.example.dlt.contracts.DtraContractRegistry.deployAll(signer, 1L)
            val launchRecords = DtraContractModule.entries.mapIndexed { idx, mod ->
                DltConsensusEngine.createContractLaunchRecord(
                    contractName = mod.contractName,
                    contractAddress = mod.contractAddress,
                    purpose = mod.summary,
                    signerNode = signer,
                    timestampMillis = now + idx
                )
            }
            val sealed = sealAndCommitSharedRound(launchRecords, signer, localValidators)
            Result.success(sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun deployCustomSmartContract(
        contractName: String,
        contractAddress: String,
        purpose: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        try {
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val record = DltConsensusEngine.createContractLaunchRecord(
                contractName = contractName,
                contractAddress = contractAddress,
                purpose = purpose,
                signerNode = signer
            )
            val sealed = sealAndCommitSharedRound(listOf(record), signer, localValidators)
            Result.success(sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun launchNativeTokensSuite(
        tokensToLaunch: List<com.example.dlt.DtraNativeTokenSpec>,
        callerEmail: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        try {
            if (!com.example.dlt.DtraTokenRegistry.isAuthorizedMinter(callerEmail)) {
                return@withContext Result.failure(
                    SecurityException("Only the Safeth Ministries treasury admin may launch native DTRA tokens.")
                )
            }
            require(tokensToLaunch.isNotEmpty()) { "All native tokens are already launched on DTRA-DLT." }
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val now = System.currentTimeMillis()
            val records = tokensToLaunch.mapIndexed { idx, spec ->
                val contractOut = com.example.dlt.contracts.DtraContractRegistry.walletVaultContract.execute(
                    com.example.dlt.contracts.ContractCallInput(
                        callerNode = signer,
                        method = "launchTokenGenesis",
                        arguments = mapOf(
                            "symbol" to spec.symbol,
                            "callerEmail" to callerEmail
                        ),
                        isEncrypted = true
                    )
                )
                check(contractOut.success) { contractOut.logMessage }
                DltConsensusEngine.createTokenLaunchRecord(
                    token = spec,
                    signerNode = signer,
                    timestampMillis = now + idx
                )
            }
            val sealed = sealAndCommitSharedRound(records, signer, localValidators)
            Result.success(sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun mintSafethCashSupply(
        spec: com.example.dlt.DtraNativeTokenSpec,
        mintAmount: java.math.BigInteger,
        newTotalSupply: java.math.BigInteger,
        memo: String,
        callerEmail: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        try {
            if (!com.example.dlt.DtraTokenRegistry.isAuthorizedMinter(callerEmail)) {
                return@withContext Result.failure(
                    SecurityException("Only the Safeth Ministries treasury admin may mint Safeth Cash.")
                )
            }
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val contractOut = com.example.dlt.contracts.DtraContractRegistry.walletVaultContract.execute(
                com.example.dlt.contracts.ContractCallInput(
                    callerNode = signer,
                    method = "mintTokenSupply",
                    arguments = mapOf(
                        "symbol" to spec.symbol,
                        "amount" to mintAmount.toString(),
                        "callerEmail" to callerEmail
                    ),
                    isEncrypted = true
                )
            )
            check(contractOut.success) { contractOut.logMessage }
            val record = DltConsensusEngine.createTokenMintRecord(
                token = spec,
                mintAmount = mintAmount,
                newTotalSupply = newTotalSupply,
                memo = memo,
                signerNode = signer,
                txAddress = txAddress
            )
            val sealed = sealAndCommitSharedRound(listOf(record), signer, localValidators)
            Result.success(sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun sendFromTreasuryControlWallet(
        spec: com.example.dlt.DtraNativeTokenSpec,
        amount: java.math.BigInteger,
        recipientAddress: String,
        paymentRef: String,
        memo: String,
        callerEmail: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        try {
            if (!com.example.dlt.DtraTokenRegistry.isAuthorizedMinter(callerEmail)) {
                return@withContext Result.failure(
                    SecurityException("Only the Safeth Ministries treasury admin may send from the control wallet.")
                )
            }
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val contractOut = com.example.dlt.contracts.DtraContractRegistry.walletVaultContract.execute(
                com.example.dlt.contracts.ContractCallInput(
                    callerNode = signer,
                    method = "treasurySend",
                    arguments = mapOf(
                        "symbol" to spec.symbol,
                        "amount" to amount.toString(),
                        "recipient" to recipientAddress.trim(),
                        "callerEmail" to callerEmail,
                        "txAddress" to txAddress
                    ),
                    isEncrypted = true
                )
            )
            check(contractOut.success) { contractOut.logMessage }
            val record = DltConsensusEngine.createTreasurySendRecord(
                token = spec,
                amount = amount,
                recipientAddress = recipientAddress,
                paymentRef = paymentRef,
                memo = memo,
                signerNode = signer,
                txAddress = txAddress
            )
            val sealed = sealAndCommitSharedRound(listOf(record), signer, localValidators)
            Result.success(sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun sendPeerTokens(
        spec: com.example.dlt.DtraNativeTokenSpec,
        amount: java.math.BigInteger,
        fromAddress: String,
        recipientAddress: String,
        memo: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<LedgerBlock> = sendPeerTokensMultiSource(
        spec = spec,
        transferLegs = listOf(fromAddress to amount),
        recipientAddress = recipientAddress,
        memo = memo,
        localValidators = localValidators,
        signerNodeId = signerNodeId,
        txAddress = txAddress
    )

    suspend fun sendPeerTokensMultiSource(
        spec: com.example.dlt.DtraNativeTokenSpec,
        transferLegs: List<Pair<String, java.math.BigInteger>>,
        recipientAddress: String,
        memo: String,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        try {
            require(transferLegs.isNotEmpty()) { "At least one funded wallet address is required." }
            val signer = selectPreferredOnlineSigner(localValidators, signerNodeId)
            val totalAmount = transferLegs.fold(java.math.BigInteger.ZERO) { acc, (_, amt) -> acc.add(amt) }
            val primaryFrom = transferLegs.first().first.trim()
            val contractOut = com.example.dlt.contracts.DtraContractRegistry.walletVaultContract.execute(
                com.example.dlt.contracts.ContractCallInput(
                    callerNode = signer,
                    method = "peerTokenTransfer",
                    arguments = mapOf(
                        "symbol" to spec.symbol,
                        "amount" to totalAmount.toString(),
                        "from" to primaryFrom,
                        "recipient" to recipientAddress.trim(),
                        "txAddress" to txAddress
                    ),
                    isEncrypted = true
                )
            )
            check(contractOut.success) { contractOut.logMessage }
            val now = System.currentTimeMillis()
            val records = transferLegs.mapIndexed { idx, (fromAddr, legAmt) ->
                DltConsensusEngine.createTokenTransferRecord(
                    token = spec,
                    amount = legAmt,
                    fromAddress = fromAddr,
                    recipientAddress = recipientAddress,
                    memo = memo,
                    signerNode = signer,
                    timestampMillis = now + idx,
                    txAddress = txAddress
                )
            }
            val sealed = sealAndCommitSharedRound(records, signer, localValidators)
            Result.success(sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "consensus_rounds")
            Result.failure(e)
        }
    }

    suspend fun refundEscrow(
        escrow: EscrowTransaction,
        localValidators: List<ValidatorNode>,
        signerNodeId: String,
        txAddress: String = com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
    ): Result<Pair<EscrowTransaction, LedgerBlock>> = withContext(Dispatchers.Default) {
        try {
            val signer = localValidators.find { it.id == signerNodeId }
                ?: localValidators.firstOrNull { it.isLocalDeviceNode }
                ?: error("No local signer node")
            val refundRecord = DltConsensusEngine.createEscrowRefundRecord(
                escrowId = escrow.id,
                itemTitle = escrow.itemTitle,
                microSafethAmount = escrow.amountMicroSafeth,
                signerNode = signer,
                txAddress = txAddress
            )
            val sealed = buildSharedRound(listOf(refundRecord), signer, localValidators)
            val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"
            val now = System.currentTimeMillis()

            val batch = db.batch()
            batch.update(
                db.collection("escrow_transactions").document(escrow.id),
                mapOf(
                    "status" to EscrowStatus.REFUNDED.name,
                    "settlementBlockIndex" to sealed.index,
                    "updatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("marketplace_items").document(escrow.itemId),
                mapOf(
                    "status" to ListingStatus.AVAILABLE.name,
                    "buyerUid" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("consensus_rounds").document(roundDocId),
                sealed.toConsensusRoundCreateMap(currentUid)
            )
            sealed.records.forEach { rec ->
                batch.set(
                    db.collection("ledger_records").document(rec.id),
                    rec.toLedgerRecordCreateMap(currentUid, roundDocId)
                )
            }
            batch.commit().awaitTask()
            val updated = escrow.copy(
                status = EscrowStatus.REFUNDED,
                settlementBlockIndex = sealed.index,
                updatedAtMillis = now
            )
            Result.success(updated to sealed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "escrow_transactions/${escrow.id}")
            Result.failure(e)
        }
    }

    suspend fun upsertSharedNft(nft: DtraDataNft): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val docRef = db.collection("dtra_nfts").document(nft.tokenId)
            val snap = docRef.get().awaitTask()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "ownerUid" to currentUid,
                        "ownerAddress" to nft.ownerAddress,
                        "pqcSignaturePrefix" to nft.pqcSignaturePrefix,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitTask()
            } else {
                val b64 = if (nft.isImageNft) ImageNftVault.encodeFileToCompactBase64(nft.imagePath) else ""
                docRef.set(nft.toFirestoreCreateMap(currentUid, b64)).awaitTask()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "dtra_nfts/${nft.tokenId}")
            Result.failure(e)
        }
    }

    private suspend fun sealAndCommitSharedRound(
        records: List<LedgerRecord>,
        signer: ValidatorNode,
        localValidators: List<ValidatorNode>
    ): LedgerBlock {
        val sealed = buildSharedRound(records, signer, localValidators)
        val roundDocId = "round_${sealed.index}_${sealed.blockHash.take(10)}"
        val batch = db.batch()
        batch.set(
            db.collection("consensus_rounds").document(roundDocId),
            sealed.toConsensusRoundCreateMap(currentUid)
        )
        sealed.records.forEach { rec ->
            batch.set(
                db.collection("ledger_records").document(rec.id),
                rec.toLedgerRecordCreateMap(currentUid, roundDocId)
            )
        }
        batch.commit().awaitTask()
        return sealed
    }

    private suspend fun buildSharedRound(
        records: List<LedgerRecord>,
        signer: ValidatorNode,
        localValidators: List<ValidatorNode>
    ): LedgerBlock {
        val onlineLocal = localValidators.filter { it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
        if (onlineLocal.size < DltConsensusEngine.BFT_MIN_QUORUM) {
            error("DAG-style BFT quorum requires at least ${DltConsensusEngine.BFT_MIN_QUORUM} online local validators (currently ${onlineLocal.size}/4).")
        }

        val allRoundsSnap = db.collection("consensus_rounds")
            .whereEqualTo("networkId", DTRA_SHARED_NETWORK_ID)
            .get()
            .awaitTask()

        val lastDoc = allRoundsSnap.documents.maxByOrNull { it.intField("index", -1) }
        val lastIdx = lastDoc?.intField("index", -1) ?: -1
        val prevHash = lastDoc?.stringField("blockHash")?.takeIf { it.length == 64 } ?: "0".repeat(64)
        val lastMerkle = lastDoc?.stringField("merkleRoot") ?: QuantumCryptoEngine.sha3_256Hex("DTRA_DAG_ANCHOR")

        val proposer = if (signer.isOnline && signer.sigPrivateKeyBase64.isNotBlank()) signer else onlineLocal.first()
        val peerGossip = onlineLocal.firstOrNull { it.id != proposer.id } ?: proposer
        val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
            "$lastMerkle|${peerGossip.sigFingerprint}|${lastIdx + 1}"
        )

        return DltConsensusEngine.sealConsensusRound(
            nextIndex = lastIdx + 1,
            previousHash = prevHash,
            otherParentHash = otherParentHash,
            pendingRecords = records,
            proposer = proposer,
            allNodes = localValidators.filter { it.sigPrivateKeyBase64.isNotBlank() },
            timestampMillis = System.currentTimeMillis()
        ).getOrThrow()
    }
}
