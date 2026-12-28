package com.example.data

import android.content.Context
import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.DeviceAtRestVault
import com.example.crypto.ImageNftVault
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.SealedNftImage
import com.example.crypto.TrackingCommitment
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CsvParsePreview
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraDataNft
import com.example.dlt.DtraNativeTokenSpec
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.ProductCategory
import com.example.dlt.QuorumVote
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.example.dlt.formatSafeth
import com.example.p2p.DtraRecoveryBundle
import com.example.p2p.P2pBlockDto
import com.example.p2p.P2pEscrowDto
import com.example.p2p.P2pIdentityManager
import com.example.p2p.P2pMarketplaceItemDto
import com.example.p2p.P2pNetworkSnapshot
import com.example.p2p.P2pNftDto
import com.example.p2p.P2pRecordDto
import com.example.p2p.P2pValidatorDto
import com.example.p2p.PeerWalletSummary
import com.example.p2p.RecoveryValidatorKeyDto
import com.example.p2p.SovereignP2pIdentity
import com.example.p2p.anonymousZkSellerAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.math.BigInteger
import java.util.UUID

class DltRepository(
    private val dao: DltDao,
    private val appContext: Context
) {

    private val json = Json { ignoreUnknownKeys = true }
    private val initMutex = Mutex()
    private val ledgerWriteMutex = Mutex()
    private val balanceSyncMutex = Mutex()

    private val activeOwnerUidFlow = MutableStateFlow("local_peer")
    private val activeOwnerLabelFlow = MutableStateFlow("This Device")

    private val activeOwnerUid: String
        get() = activeOwnerUidFlow.value

    private val activeOwnerLabel: String
        get() = activeOwnerLabelFlow.value

    val validatorsFlow: Flow<List<ValidatorNode>> = combine(
        dao.observeValidators(),
        activeOwnerUidFlow,
        activeOwnerLabelFlow
    ) { list, ownerUid, _ ->
        list.map { it.toDomain(ownerUid) }
    }

    val blocksFlow: Flow<List<LedgerBlock>> = combine(
        dao.observeBlocks(),
        dao.observeAllRecords()
    ) { blockEntities, recordEntities ->
        val recordsByBlock = recordEntities.filter { it.blockIndex >= 0 }
            .groupBy { it.blockIndex }
        blockEntities.map { blk ->
            val recs = (recordsByBlock[blk.index] ?: emptyList())
                .sortedBy { it.merkleIndex }
                .map { it.toDomain() }
            blk.toDomain(recs)
        }
    }

    val pendingRecordsFlow: Flow<List<LedgerRecord>> = dao.observeAllRecords().map { list ->
        list.filter { it.blockIndex == -1 }.map { it.toDomain() }
    }

    val marketplaceItemsFlow: Flow<List<MarketplaceItem>> = dao.observeMarketplaceItems().map { list ->
        list.map { it.toDomain() }
    }

    val escrowsFlow: Flow<List<EscrowTransaction>> = dao.observeEscrows().map { list ->
        list.map { it.toDomain() }
    }

    val nftsFlow: Flow<List<DtraDataNft>> = dao.observeNfts().map { list ->
        list.map { it.toDomain() }
    }

    val peerWalletsFlow: Flow<List<PeerWalletSummary>> = dao.observeP2pPeers().map { list ->
        list.map { it.toDomain() }
    }

    val walletBalancesFlow: Flow<List<WalletBalanceEntity>> = dao.observeWalletBalances()

    val balanceLedgerEntriesFlow: Flow<List<BalanceLedgerEntryEntity>> = dao.observeBalanceLedgerEntries()

    suspend fun ensureInitialized(
        mintLocalGenesisTokens: Boolean = false
    ) = withContext(Dispatchers.Default) {
        initMutex.withLock {
            val existingBlocks = dao.getBlocksAscOnce()
            val existingNodes = dao.getValidatorsOnce()
            if (existingBlocks.isEmpty() || existingNodes.isEmpty()) {
                seedInitialChain(
                    ownerUid = activeOwnerUid,
                    ownerLabel = activeOwnerLabel,
                    mintLocalGenesisTokens = mintLocalGenesisTokens
                )
            }
        }
        recomputeAndPersistAllBalances()
    }

    suspend fun ensureSharedNetworkInitialized(
        ownerUid: String,
        ownerLabel: String,
        ownPeerSummary: PeerWalletSummary,
        mintLocalGenesisTokens: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val resolvedUid = ownerUid.ifBlank { "local_peer" }
            val resolvedLabel = ownerLabel.ifBlank { "This Device" }
            initMutex.withLock {
                val allNodes = dao.getValidatorsOnce()
                val alreadyOwnedNodes = allNodes.filter {
                    it.sigPrivateKeyBase64.isNotBlank() && it.ownerUid == resolvedUid
                }
                val unclaimedLegacyNodes = if (alreadyOwnedNodes.isEmpty()) {
                    allNodes.filter { it.sigPrivateKeyBase64.isNotBlank() && it.ownerUid.isBlank() }
                } else {
                    emptyList()
                }
                val myLocalNodes = alreadyOwnedNodes + unclaimedLegacyNodes
                if (myLocalNodes.size < 4) {
                    val existingBlocks = dao.getBlocksAscOnce()
                    if (existingBlocks.isEmpty()) {
                        val restored = tryRestoreLedgerSnapshotFromDisk()
                        if (!restored) {
                            seedInitialChain(
                                ownerUid = resolvedUid,
                                ownerLabel = resolvedLabel,
                                mintLocalGenesisTokens = mintLocalGenesisTokens
                            )
                        }
                    } else {
                        val suffix = resolvedUid.replace(Regex("[^a-zA-Z0-9]"), "").take(8)
                        val generated = create4Validators(
                            prefix = "${suffix}_node_",
                            ownerUid = resolvedUid,
                            ownerLabel = resolvedLabel
                        )
                        dao.insertValidators(generated.map { it.toEntity() })
                    }
                } else if (unclaimedLegacyNodes.isNotEmpty()) {
                    val updated = myLocalNodes.map {
                        it.copy(ownerUid = resolvedUid, ownerLabel = resolvedLabel)
                    }
                    dao.insertValidators(updated)
                }

                // Publish the new active owner only AFTER its validator nodes are persisted
                // so validatorsFlow never emits a transient empty isLocalDeviceNode list mid-switch.
                activeOwnerUidFlow.value = resolvedUid
                activeOwnerLabelFlow.value = resolvedLabel

                if (dao.getBlocksAscOnce().isEmpty()) {
                    val restored = tryRestoreLedgerSnapshotFromDisk()
                    if (!restored) {
                        seedInitialChain(
                            ownerUid = resolvedUid,
                            ownerLabel = resolvedLabel,
                            mintLocalGenesisTokens = mintLocalGenesisTokens
                        )
                    }
                } else if (mintLocalGenesisTokens) {
                    ensureGenesisTokensPresent(resolvedUid)
                }
                // Keep ledger snapshot synchronized on disk
                saveLedgerSnapshotToDisk(loadCurrentBlocksAsc())

                // Remove any legacy pre-seeded demo listings/NFTs that are not in escrow or user-created.
                dao.deleteSeededMarketplaceItems()
                dao.deleteSeededProductNfts()
                dao.upsertP2pPeer(ownPeerSummary.toEntity())
            }
            recomputeAndPersistAllBalances()
            Unit
        }
    }

    private suspend fun ensureGenesisTokensPresent(ownerUid: String = activeOwnerUid) {
        val allBlocks = dao.getBlocksAscOnce()
        if (allBlocks.isEmpty()) return
        val allRecs = dao.getAllRecordsOnce()
        val hasTokenLaunch = allRecs.any { it.recordType == RecordType.TOKEN_LAUNCH.name }
        if (!hasTokenLaunch) {
            val lastBlock = allBlocks.maxByOrNull { it.index } ?: return
            val nodes = dao.getValidatorsOnce().map { it.toDomain(ownerUid) }
            val alpha = nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline } ?: nodes.firstOrNull() ?: return
            val now = System.currentTimeMillis()
            val tokenRecords = DtraTokenRegistry.allSpecs.map { spec ->
                DltConsensusEngine.createTokenLaunchRecord(
                    token = spec,
                    signerNode = alpha,
                    timestampMillis = now - 2_000L
                )
            }
            val contractRecords = DtraContractModule.entries.map { mod ->
                DltConsensusEngine.createContractLaunchRecord(
                    contractName = mod.contractName,
                    contractAddress = mod.contractAddress,
                    purpose = mod.summary,
                    signerNode = alpha,
                    timestampMillis = now - 2_000L
                )
            }
            val sealed = DltConsensusEngine.sealConsensusRound(
                nextIndex = lastBlock.index + 1,
                previousHash = lastBlock.blockHash,
                otherParentHash = QuantumCryptoEngine.sha3_256Hex("${alpha.sigFingerprint}|AutoGenesisTokenLaunch"),
                pendingRecords = tokenRecords + contractRecords,
                proposer = alpha,
                allNodes = nodes,
                timestampMillis = now - 1_000L
            ).getOrNull()
            if (sealed != null) {
                dao.insertBlockWithRecords(sealed.toEntity(), sealed.records.map { it.toEntity() })
            }
        }
    }

    private suspend fun tryRestoreLedgerSnapshotFromDisk(): Boolean {
        val file = java.io.File(appContext.filesDir, "dtra_dag_ledger_snapshot.json")
        if (!file.exists() || file.length() == 0L) return false
        return runCatching {
            val rawBytes = file.readBytes()
            val plainBytes = DeviceAtRestVault.decryptBytes(appContext, rawBytes)
            val jsonStr = plainBytes.toString(Charsets.UTF_8)
            val dtos = json.decodeFromString<List<P2pBlockDto>>(jsonStr)
            if (dtos.isEmpty()) return false
            val domainBlocks = dtos.map { it.toDomain() }
            for (blk in domainBlocks.sortedBy { it.index }) {
                dao.insertBlockWithRecords(blk.toEntity(), blk.records.map { it.toEntity() })
            }
            true
        }.onFailure {
            android.util.Log.e("DltRepository", "Failed to restore ledger snapshot from disk: ${it.message}", it)
        }.getOrDefault(false)
    }

    private fun saveLedgerSnapshotToDisk(blocks: List<LedgerBlock>) {
        if (blocks.isEmpty()) return
        runCatching {
            val dtos = blocks.map { P2pBlockDto.fromDomain(it) }
            val jsonBytes = json.encodeToString(dtos).toByteArray(Charsets.UTF_8)
            val sealedBytes = DeviceAtRestVault.encryptBytes(appContext, jsonBytes)
            val file = java.io.File(appContext.filesDir, "dtra_dag_ledger_snapshot.json")
            val tmp = java.io.File(appContext.filesDir, "dtra_dag_ledger_snapshot.json.tmp")
            tmp.writeBytes(sealedBytes)
            if (!tmp.renameTo(file)) {
                file.writeBytes(sealedBytes)
                tmp.delete()
            }
        }.onFailure {
            android.util.Log.e("DltRepository", "Failed to save ledger snapshot to disk: ${it.message}", it)
        }
    }

    suspend fun syncWalletBalances(balances: List<WalletBalanceEntity>) = withContext(Dispatchers.IO) {
        if (balances.isNotEmpty()) {
            dao.upsertWalletBalances(balances)
        }
    }

    suspend fun getSavedWalletBalances(): List<WalletBalanceEntity> = withContext(Dispatchers.IO) {
        dao.getWalletBalancesOnce()
    }

    data class SyncedBalanceSnapshot(
        val computation: DltBalanceEngine.ComputationResult,
        val blocks: List<LedgerBlock>,
        val pendingRecords: List<LedgerRecord>
    )

    suspend fun recomputeAndPersistAllBalances(): Result<DltBalanceEngine.ComputationResult> =
        recomputeAndPersistAllBalancesWithSnapshot().map { it.computation }

    suspend fun recomputeAndPersistAllBalancesWithSnapshot(): Result<SyncedBalanceSnapshot> = withContext(Dispatchers.IO) {
        balanceSyncMutex.withLock {
            runCatching {
                val idManager = P2pIdentityManager(appContext)
                val profiles = idManager.listProfiles()
                val pinnedKeys = idManager.pinnedAdminKeySha3s()
                val blocks = loadCurrentBlocksAsc()
                val pending = dao.getPendingRecordsOnce().map { it.toDomain() }
                val validators = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
                val peers = dao.getP2pPeersOnce().map { it.toDomain() }
                val escrows = dao.getEscrowsOnce().map { it.toDomain() }
                val computed = DltBalanceEngine.computeAllAccounts(
                    appContext = appContext,
                    blocks = blocks,
                    pendingRecords = pending,
                    validators = validators,
                    localProfiles = profiles,
                    peers = peers,
                    escrows = escrows,
                    pinnedAdminKeySha3s = pinnedKeys
                )
                dao.replaceAllBalancesAndLedgerEntries(
                    balances = computed.walletBalances,
                    entries = computed.ledgerEntries
                )
                SyncedBalanceSnapshot(
                    computation = computed,
                    blocks = blocks,
                    pendingRecords = pending
                )
            }.onFailure { err ->
                android.util.Log.e("DltRepository", "recomputeAndPersistAllBalances failed: ${err.message}", err)
            }
        }
    }

    suspend fun upsertPeerWallet(peer: PeerWalletSummary) = withContext(Dispatchers.IO) {
        dao.upsertP2pPeer(peer.toEntity())
        recomputeAndPersistAllBalances()
    }

    suspend fun resetAndReseedChain() = withContext(Dispatchers.Default) {
        initMutex.withLock {
            dao.clearNfts()
            dao.clearEscrows()
            dao.clearMarketplaceItems()
            dao.clearRecords()
            dao.clearBlocks()
            dao.clearValidators()
            seedInitialChain(ownerUid = activeOwnerUid, ownerLabel = activeOwnerLabel)
        }
        recomputeAndPersistAllBalances()
    }

    private fun create4Validators(
        prefix: String = "node_",
        ownerUid: String,
        ownerLabel: String
    ): List<ValidatorNode> {
        val specs = listOf(
            Triple("${prefix}alpha", "Node-Alpha", "Primary Gossip Proposer") to PqcSignatureAlgorithm.ML_DSA_65,
            Triple("${prefix}beta", "Node-Beta", "Virtual Voting Witness") to PqcSignatureAlgorithm.ML_DSA_65,
            Triple("${prefix}gamma", "Node-Gamma", "Escrow Arbitrator") to PqcSignatureAlgorithm.ML_DSA_87,
            Triple("${prefix}delta", "Node-Delta", "Hash-Sig Edge Relay") to PqcSignatureAlgorithm.SLH_DSA_128F
        )
        return specs.map { (meta, algo) ->
            val sigKp = QuantumCryptoEngine.generateSignatureKeyPair(algo)
            val kemKp = QuantumCryptoEngine.generateKemKeyPair()
            ValidatorNode(
                id = meta.first,
                name = meta.second,
                role = meta.third,
                isOnline = true,
                sigAlgorithm = algo,
                sigPublicKeyBase64 = sigKp.publicKeyBase64,
                sigPrivateKeyBase64 = sigKp.privateKeyBase64,
                sigFingerprint = sigKp.fingerprintSha3,
                kemPublicKeyBase64 = kemKp.publicKeyBase64,
                kemPrivateKeyBase64 = kemKp.privateKeyBase64,
                kemFingerprint = kemKp.fingerprintSha3,
                ownerUid = ownerUid,
                ownerLabel = ownerLabel,
                isLocalDeviceNode = true
            )
        }
    }

    private suspend fun seedInitialChain(
        ownerUid: String,
        ownerLabel: String,
        mintLocalGenesisTokens: Boolean = false
    ) {
        val suffix = ownerUid.replace(Regex("[^a-zA-Z0-9]"), "").take(8).ifBlank { "local" }
        val nodes = create4Validators(prefix = "${suffix}_node_", ownerUid = ownerUid, ownerLabel = ownerLabel)
        dao.insertValidators(nodes.map { it.toEntity() })

        val now = System.currentTimeMillis()
        val alpha = nodes[0]
        val beta = nodes[1]
        val gamma = nodes[2]

        val genesisRecord = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.KEY_ATTESTATION,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "DTRA-DLT Quantum DAG Charter ($COPYRIGHT_SAFETH_MINISTRIES)",
            payload = "DAG-style consensus + ML-LSAG Ring Privacy + P2P Mesh + SAFETH Cash (0.0.1464649) + Ephemeral PGP P2P. $COPYRIGHT_SAFETH_MINISTRIES.",
            rowCount = 1,
            dataBytes = 128L,
            contributionCredits = 0L,
            sanitizedColumns = "protocol, pqc_suite, dag_ring_sig, bft_quorum, escrow_htlc, copyright",
            signerNode = alpha,
            timestampMillis = now - 120_000L
        )
        val genesisBlock = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("DTRA_DAG_ROOT_ANCHOR"),
            pendingRecords = listOf(genesisRecord),
            proposer = alpha,
            allNodes = nodes,
            timestampMillis = now - 115_000L
        ).getOrThrow()

        val (amzName, amzCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.AMAZON)
        val amzPreview = CsvDataProcessor.parseCsv(amzName, amzCsv, DataSourcePlatform.AMAZON).getOrThrow()
        val amzRec = DltConsensusEngine.createCsvContributionRecord(
            preview = amzPreview,
            signerNode = beta,
            timestampMillis = now - 60_000L
        ).let { it.copy(payload = "${it.payload};seeded_genesis=true") }
            .let { rec ->
                // Re-sign after seeded tag so chain audit always passes
                DltConsensusEngine.createSignedRecord(
                    recordType = rec.recordType,
                    dataSource = rec.dataSource,
                    subject = rec.subject,
                    payload = rec.payload,
                    rowCount = rec.rowCount,
                    dataBytes = rec.dataBytes,
                    contributionCredits = rec.contributionCredits,
                    sanitizedColumns = rec.sanitizedColumns,
                    signerNode = beta,
                    timestampMillis = now - 60_000L
                )
            }

        val (ebayName, ebayCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.EBAY)
        val ebayPreview = CsvDataProcessor.parseCsv(ebayName, ebayCsv, DataSourcePlatform.EBAY).getOrThrow()
        val ebayRec = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.CSV_CONTRIBUTION,
            dataSource = ebayPreview.platform,
            subject = ebayPreview.fileName,
            payload = "${ebayPreview.sanitizedSummaryPayload};seeded_genesis=true",
            rowCount = ebayPreview.rowCount,
            dataBytes = ebayPreview.dataBytes,
            contributionCredits = ebayPreview.estimatedCredits,
            sanitizedColumns = ebayPreview.headers.joinToString(", "),
            signerNode = gamma,
            timestampMillis = now - 55_000L
        )

        val round2Block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = genesisBlock.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("${beta.sigFingerprint}|${gamma.sigFingerprint}|R2"),
            pendingRecords = listOf(amzRec, ebayRec),
            proposer = beta,
            allNodes = nodes,
            timestampMillis = now - 50_000L
        ).getOrThrow()

        val (temuName, temuCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.TEMU)
        val temuPreview = CsvDataProcessor.parseCsv(temuName, temuCsv, DataSourcePlatform.TEMU).getOrThrow()
        val temuRec = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.CSV_CONTRIBUTION,
            dataSource = temuPreview.platform,
            subject = temuPreview.fileName,
            payload = "${temuPreview.sanitizedSummaryPayload};seeded_genesis=true",
            rowCount = temuPreview.rowCount,
            dataBytes = temuPreview.dataBytes,
            contributionCredits = temuPreview.estimatedCredits,
            sanitizedColumns = temuPreview.headers.joinToString(", "),
            signerNode = alpha,
            timestampMillis = now - 10_000L
        )
        val round3Block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 2,
            previousHash = round2Block.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("${alpha.sigFingerprint}|${beta.sigFingerprint}|R3"),
            pendingRecords = listOf(temuRec),
            proposer = alpha,
            allNodes = nodes,
            timestampMillis = now - 8_000L
        ).getOrThrow()

        val baseBlocks = mutableListOf(genesisBlock, round2Block, round3Block)
        dao.insertBlockWithRecords(genesisBlock.toEntity(), genesisBlock.records.map { it.toEntity() })
        dao.insertBlockWithRecords(round2Block.toEntity(), round2Block.records.map { it.toEntity() })
        dao.insertBlockWithRecords(round3Block.toEntity(), round3Block.records.map { it.toEntity() })

        // Never auto-mint a fresh duplicate set of TOKEN_LAUNCH records on new Play Store installs.
        // Only the single original genesis wallet (or a synced P2P peer snapshot) carries the
        // canonical minted token supply so new devices never spawn competing token chains.
        if (mintLocalGenesisTokens) {
            val tokenRecords = DtraTokenRegistry.allSpecs.map { spec ->
                DltConsensusEngine.createTokenLaunchRecord(
                    token = spec,
                    signerNode = alpha,
                    timestampMillis = now - 5_000L
                )
            }
            val contractRecords = DtraContractModule.entries.map { mod ->
                DltConsensusEngine.createContractLaunchRecord(
                    contractName = mod.contractName,
                    contractAddress = mod.contractAddress,
                    purpose = mod.summary,
                    signerNode = alpha,
                    timestampMillis = now - 5_000L
                )
            }
            val round4Block = DltConsensusEngine.sealConsensusRound(
                nextIndex = 3,
                previousHash = round3Block.blockHash,
                otherParentHash = QuantumCryptoEngine.sha3_256Hex("${alpha.sigFingerprint}|${gamma.sigFingerprint}|GenesisMainnetLaunch"),
                pendingRecords = tokenRecords + contractRecords,
                proposer = alpha,
                allNodes = nodes,
                timestampMillis = now - 4_000L
            ).getOrThrow()
            dao.insertBlockWithRecords(round4Block.toEntity(), round4Block.records.map { it.toEntity() })
            baseBlocks.add(round4Block)
        }
        saveLedgerSnapshotToDisk(baseBlocks)
        // Marketplace starts empty — only user-created listings and product NFTs fill it.
    }

    suspend fun upsertNft(nft: DtraDataNft) = withContext(Dispatchers.IO) {
        dao.upsertNft(nft.toEntity())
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
        signerNodeId: String,
        sellerUid: String = activeOwnerUid,
        isAnonymous: Boolean = true,
        txAddress: String = sellerAddress,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList()
    ): Result<Triple<MarketplaceItem, DtraDataNft, LedgerBlock?>> = withContext(Dispatchers.Default) {
        dao.upsertNft(mintedNft.toEntity())
        val itemId = "mkt_${UUID.randomUUID().toString().take(8)}"
        val pubName = if (isAnonymous) "Anonymous ZK Peer" else sellerName.trim()
        val pubAddr = if (isAnonymous) anonymousZkSellerAddress(itemId) else sellerAddress.trim()
        // P2-9: Fresh per-trade ephemeral signing identity for anonymous listings
        val listingPgpKeyId = if (isAnonymous) {
            PgpEscrowEngine.generatePgpStyleKeyPair("trade_$itemId").keyId
        } else {
            sellerPgpKeyId
        }
        val item = MarketplaceItem(
            id = itemId,
            title = title.trim(),
            description = description.trim(),
            category = category.trim().ifBlank { "General" },
            priceMicroSafeth = priceMicroSafeth,
            sellerName = pubName,
            sellerAddress = pubAddr,
            sellerPgpKeyId = listingPgpKeyId,
            nftTokenId = mintedNft.tokenId,
            nftImagePath = sealedImage.internalPath,
            nftImageSha3 = sealedImage.sha3Digest,
            nftSignaturePrefix = mintedNft.pqcSignaturePrefix,
            status = ListingStatus.AVAILABLE,
            createdAtMillis = System.currentTimeMillis(),
            sellerUid = sellerUid,
            copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES,
            isAnonymous = isAnonymous
        )
        dao.upsertMarketplaceItem(item.toEntity())

        val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
        val ledgerTxAddr = if (isAnonymous) pubAddr else txAddress
        var nftRec = DltConsensusEngine.createNftMintRecord(mintedNft, signer, txAddress = ledgerTxAddr)
        var listingRec = DltConsensusEngine.createMarketListingRecord(item, signer, txAddress = ledgerTxAddr)
        if (isAnonymous && ringKeyPair != null) {
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val member = DagRingSignatureEngine.DagRingMember(
                memberId = sellerUid.ifBlank { signer.id },
                publicKeyBase64 = ringKeyPair.publicKeyBase64,
                sourceRound = lastBlock?.consensusRound ?: 1L,
                dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                isLivePeerKey = true
            )
            listingRec = DltConsensusEngine.attachDagRingProof(
                record = listingRec,
                signerKeyPair = ringKeyPair,
                signerMember = member,
                blocks = blocks,
                validators = nodes,
                peerRingKeys = peerRingKeys,
                dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                amountDisplay = formatSafeth(priceMicroSafeth),
                symbol = "SAFETH",
                memo = "ZK Market Listing: ${item.title}"
            )
        }
        val sealedBlock = settleInstantRecords(listOf(nftRec, listingRec), signer, nodes)
        Result.success(Triple(item, mintedNft, sealedBlock))
    }

    suspend fun deleteMarketplaceListing(itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.deleteMarketplaceItemById(itemId)
        }
    }

    suspend fun buyItemWithEscrow(
        item: MarketplaceItem,
        buyerAddress: String,
        buyerPgpKey: PgpStyleKeyPair,
        signerNodeId: String,
        buyerUid: String = activeOwnerUid,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList(),
        isPrivate: Boolean = true
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
        val arbitrator = nodes.firstOrNull { it.id.endsWith("gamma") } ?: nodes.last()
        val (preimage, hashLock) = PgpEscrowEngine.generateHtlcSecretPair()
        val escrowId = "esc_${UUID.randomUUID().toString().take(8)}"
        val now = DltConsensusEngine.quantizePublicTimestamp()

        var lockRecord = DltConsensusEngine.createEscrowLockRecord(
            escrowId = escrowId,
            itemTitle = item.title,
            microSafethAmount = item.priceMicroSafeth,
            buyerPgpKeyId = buyerPgpKey.keyId,
            sellerPgpKeyId = item.sellerPgpKeyId,
            htlcHashLockSha3 = hashLock,
            signerNode = signer,
            timestampMillis = now,
            txAddress = buyerAddress
        )
        if (isPrivate && ringKeyPair != null) {
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val member = DagRingSignatureEngine.DagRingMember(
                memberId = buyerUid.ifBlank { signer.id },
                publicKeyBase64 = ringKeyPair.publicKeyBase64,
                sourceRound = lastBlock?.consensusRound ?: 1L,
                dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                isLivePeerKey = true
            )
            lockRecord = DltConsensusEngine.attachDagRingProof(
                record = lockRecord,
                signerKeyPair = ringKeyPair,
                signerMember = member,
                blocks = blocks,
                validators = nodes,
                peerRingKeys = peerRingKeys,
                dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                amountDisplay = formatSafeth(item.priceMicroSafeth),
                symbol = "SAFETH",
                memo = "HTLC Escrow Lock ${item.title}"
            )
        }
        val sealedBlock = settleInstantRecord(lockRecord, signer, nodes)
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
            fundingBlockIndex = sealedBlock?.index ?: -1,
            settlementBlockIndex = null,
            createdAtMillis = now,
            updatedAtMillis = now,
            buyerUid = buyerUid,
            sellerUid = item.sellerUid
        )
        dao.upsertEscrow(escrow.toEntity())
        dao.upsertMarketplaceItem(item.copy(status = ListingStatus.IN_ESCROW, buyerUid = buyerUid).toEntity())
        recomputeAndPersistAllBalances()
        Result.success(escrow to sealedBlock)
    }

    suspend fun updateEscrowTrackingDelivered(
        escrowId: String,
        carrier: String,
        trackingNumber: String,
        isDelivered: Boolean,
        signerNodeId: String
    ): Boolean = withContext(Dispatchers.IO) {
        val entity = dao.getEscrowById(escrowId) ?: return@withContext false
        val now = DltConsensusEngine.quantizePublicTimestamp()
        val updated = entity.copy(
            status = if (isDelivered) EscrowStatus.DELIVERED_AWAITING_PGP.name else EscrowStatus.FUNDED_LOCKED.name,
            trackingCarrier = carrier.trim(),
            trackingNumber = trackingNumber.trim(),
            trackingStatus = if (isDelivered) "DELIVERED" else "IN_TRANSIT",
            deliveredAtMillis = if (isDelivered) now else 0L,
            updatedAtMillis = now
        )
        dao.upsertEscrow(updated)
        val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.firstOrNull()
        if (signer != null) {
            val saltHex = TrackingCommitment.generateSaltHex()
            val trackingHash = TrackingCommitment.commitSha3(updated.trackingNumber, saltHex)
            val trackRec = DltConsensusEngine.createEscrowTrackingRecord(
                escrowId = escrowId,
                itemTitle = entity.itemTitle,
                carrier = updated.trackingCarrier,
                trackingNumber = updated.trackingNumber,
                trackingStatus = updated.trackingStatus,
                signerNode = signer,
                timestampMillis = now,
                saltHex = saltHex,
                trackingHashSha3 = trackingHash
            )
            settleInstantRecord(trackRec, signer, nodes)
        }
        true
    }

    suspend fun markEscrowDelivered(escrowId: String): Boolean = withContext(Dispatchers.IO) {
        val entity = dao.getEscrowById(escrowId) ?: return@withContext false
        val now = System.currentTimeMillis()
        dao.upsertEscrow(
            entity.copy(
                status = EscrowStatus.DELIVERED_AWAITING_PGP.name,
                trackingCarrier = entity.trackingCarrier.ifBlank { "DTRA-Express" },
                trackingNumber = entity.trackingNumber.ifBlank { "1Z${escrowId.takeLast(8).uppercase()}" },
                trackingStatus = "DELIVERED",
                deliveredAtMillis = now,
                updatedAtMillis = now
            )
        )
        true
    }

    suspend fun submitFeedbackAndSettleEscrow(
        escrowId: String,
        isPositive: Boolean,
        stars: Int,
        comment: String,
        buyerPgpKey: PgpStyleKeyPair?,
        signerNodeId: String,
        isPrivate: Boolean = true,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList()
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val entity = dao.getEscrowById(escrowId)
            ?: return@withContext Result.failure(IllegalArgumentException("Escrow $escrowId not found"))
        val escrow = entity.toDomain()
        val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
        val now = DltConsensusEngine.quantizePublicTimestamp()
        val ratingStr = if (isPositive) "POSITIVE" else "NEGATIVE"

        val feedbackRecord = DltConsensusEngine.createEscrowFeedbackRecord(
            escrowId = escrow.id,
            itemTitle = escrow.itemTitle,
            rating = ratingStr,
            stars = stars.coerceIn(1, 5),
            comment = comment.trim(),
            signerNode = signer,
            timestampMillis = now
        )

        if (!isPositive) {
            val sealedBlock = settleInstantRecord(feedbackRecord, signer, nodes)
            val disputed = escrow.copy(
                status = EscrowStatus.DISPUTED,
                feedbackRating = ratingStr,
                feedbackStars = stars.coerceIn(1, 5),
                feedbackComment = comment.trim(),
                feedbackLeftAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsertEscrow(disputed.toEntity())
            return@withContext Result.success(disputed to sealedBlock)
        }

        val activeBuyerKey = PgpStyleKeyPair(
            keyId = escrow.buyerPgpKeyId,
            userLabel = escrow.buyerAddress,
            fingerprintSha3 = QuantumCryptoEngine.sha3_256Hex(escrow.buyerPgpPublicKeyBase64),
            publicKeyBase64 = escrow.buyerPgpPublicKeyBase64,
            privateKeyBase64 = buyerPgpKey?.privateKeyBase64?.ifBlank { escrow.buyerPgpPrivateKeyBase64 } ?: escrow.buyerPgpPrivateKeyBase64,
            armoredPublicKey = buyerPgpKey?.armoredPublicKey?.ifBlank { escrow.buyerArmoredPublicKey } ?: escrow.buyerArmoredPublicKey
        )
        val armoredApproval = PgpEscrowEngine.signEscrowApproval(
            buyerKey = activeBuyerKey,
            escrowId = escrow.id,
            itemTitle = escrow.itemTitle,
            amountSafethFormatted = formatSafeth(escrow.amountMicroSafeth),
            htlcPreimage = escrow.htlcPreimage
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

        val nftEntity = dao.getNftById(escrow.nftTokenId)
        val transferRecords = mutableListOf<LedgerRecord>()
        if (nftEntity != null) {
            val txMsg = "DTRA-NFT-XFER|${nftEntity.tokenId}|${nftEntity.ownerAddress}->${escrow.buyerAddress}|$now".toByteArray(Charsets.UTF_8)
            val nftSig = QuantumCryptoEngine.sign(signer.sigAlgorithm, signer.sigPrivateKeyBase64, txMsg)
            dao.upsertNft(
                nftEntity.copy(
                    ownerAddress = escrow.buyerAddress,
                    pqcSignaturePrefix = "${signer.sigAlgorithm.displayName}:${nftSig.take(20)}..."
                )
            )
            transferRecords.add(
                DltConsensusEngine.createNftTransferRecord(
                    tokenId = nftEntity.tokenId,
                    itemTitle = escrow.itemTitle,
                    fromAddress = escrow.sellerAddress,
                    toAddress = escrow.buyerAddress,
                    signerNode = signer,
                    timestampMillis = now
                )
            )
        }

        var releaseRecord = DltConsensusEngine.createEscrowReleaseRecord(
            escrowId = escrow.id,
            itemTitle = escrow.itemTitle,
            microSafethAmount = escrow.amountMicroSafeth,
            buyerPgpKeyId = escrow.buyerPgpKeyId,
            htlcPreimage = escrow.htlcPreimage,
            armoredApprovalSha3 = QuantumCryptoEngine.sha3_256Hex(armoredApproval),
            signerNode = signer,
            timestampMillis = now
        )
        if (isPrivate && ringKeyPair != null) {
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val member = DagRingSignatureEngine.DagRingMember(
                memberId = escrow.buyerUid.ifBlank { signer.id },
                publicKeyBase64 = ringKeyPair.publicKeyBase64,
                sourceRound = lastBlock?.consensusRound ?: 1L,
                dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                isLivePeerKey = true
            )
            releaseRecord = DltConsensusEngine.attachDagRingProof(
                record = releaseRecord,
                signerKeyPair = ringKeyPair,
                signerMember = member,
                blocks = blocks,
                validators = nodes,
                peerRingKeys = peerRingKeys,
                dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                amountDisplay = formatSafeth(escrow.amountMicroSafeth),
                symbol = "SAFETH",
                memo = "PGP Release ${escrow.id}"
            )
        }

        val sealedBlock = settleInstantRecords(
            listOf(feedbackRecord, releaseRecord) + transferRecords,
            signer,
            nodes
        )
        val updated = escrow.copy(
            status = EscrowStatus.RELEASED_SETTLED,
            buyerArmoredApproval = armoredApproval,
            settlementBlockIndex = sealedBlock?.index,
            trackingCarrier = "",
            trackingNumber = "",
            trackingStatus = DltConsensusEngine.TRACKING_DELETED_STATUS,
            deliveredAtMillis = 0L,
            feedbackRating = ratingStr,
            feedbackStars = stars.coerceIn(1, 5),
            feedbackComment = comment.trim(),
            feedbackLeftAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertEscrow(updated.toEntity())
        purgeEscrowTrackingRecords(escrow.id)
        dao.getMarketplaceItemById(escrow.itemId)?.let { itemEntity ->
            dao.upsertMarketplaceItem(itemEntity.copy(status = ListingStatus.SOLD.name))
        }
        recomputeAndPersistAllBalances()
        Result.success(updated to sealedBlock)
    }

    private suspend fun purgeEscrowTrackingRecords(escrowId: String) {
        val pattern = "%escrow=$escrowId;%"
        dao.deletePendingEscrowTrackingRecords(pattern)
        val sealedTrackingRows = dao.getEscrowTrackingRecordsForEscrow(pattern)
        if (sealedTrackingRows.isNotEmpty()) {
            val purged = sealedTrackingRows.map { row ->
                row.copy(
                    subject = "Tracking Deleted (Positive Feedback)",
                    payload = "escrow=$escrowId;carrier=;tracking_hash=;status=${DltConsensusEngine.TRACKING_DELETED_STATUS}",
                    sanitizedColumns = "",
                    encryptedPayload = null
                )
            }
            dao.insertRecords(purged)
        }
        com.example.dlt.contracts.DtraContractRegistry.allContracts
            .filterIsInstance<com.example.dlt.contracts.DtraEscrowFeedbackContract>()
            .forEach { it.purgeTrackingForEscrow(escrowId) }
    }

    suspend fun approveAndReleaseEscrowWithPgp(
        escrowId: String,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> =
        submitFeedbackAndSettleEscrow(
            escrowId = escrowId,
            isPositive = true,
            stars = 5,
            comment = "Delivered & verified positive ($COPYRIGHT_SAFETH_MINISTRIES)",
            buyerPgpKey = null,
            signerNodeId = signerNodeId,
            isPrivate = false
        )

    suspend fun refundEscrow(
        escrowId: String,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val entity = dao.getEscrowById(escrowId)
            ?: return@withContext Result.failure(IllegalArgumentException("Escrow $escrowId not found"))
        val escrow = entity.toDomain()
        val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
        val refundRecord = DltConsensusEngine.createEscrowRefundRecord(
            escrowId = escrow.id,
            itemTitle = escrow.itemTitle,
            microSafethAmount = escrow.amountMicroSafeth,
            signerNode = signer
        )
        val sealedBlock = settleInstantRecord(refundRecord, signer, nodes)
        val updated = escrow.copy(
            status = EscrowStatus.REFUNDED,
            settlementBlockIndex = sealedBlock?.index,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertEscrow(updated.toEntity())
        dao.getMarketplaceItemById(escrow.itemId)?.let { itemEntity ->
            dao.upsertMarketplaceItem(itemEntity.copy(status = ListingStatus.AVAILABLE.name, buyerUid = ""))
        }
        recomputeAndPersistAllBalances()
        Result.success(updated to sealedBlock)
    }

    suspend fun submitAndSettleCsvInstant(
        preview: CsvParsePreview,
        signerNodeId: String,
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        isPrivate: Boolean = true,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList()
    ): Result<Pair<LedgerRecord, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
        val signer = nodes.find { it.id == signerNodeId }
            ?: return@withContext Result.failure(IllegalArgumentException("Signer node not found"))

        var record = DltConsensusEngine.createCsvContributionRecord(
            preview = preview,
            signerNode = signer,
            txAddress = txAddress
        )
        if (isPrivate && ringKeyPair != null) {
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val member = DagRingSignatureEngine.DagRingMember(
                memberId = activeOwnerUid.ifBlank { signer.id },
                publicKeyBase64 = ringKeyPair.publicKeyBase64,
                sourceRound = lastBlock?.consensusRound ?: 1L,
                dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                isLivePeerKey = true
            )
            record = DltConsensusEngine.attachDagRingProof(
                record = record,
                signerKeyPair = ringKeyPair,
                signerMember = member,
                blocks = blocks,
                validators = nodes,
                peerRingKeys = peerRingKeys,
                dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                amountDisplay = formatSafeth(preview.estimatedCredits),
                symbol = "SAFETH",
                memo = "CSV Mint: ${preview.fileName}"
            )
        }
        val sealedBlock = settleInstantRecord(record, signer, nodes)
        Result.success(record to sealedBlock)
    }

    suspend fun submitAndSettleMicropaymentInstant(
        recipientAddress: String,
        microSafethAmount: Long,
        memo: String,
        signerNodeId: String,
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        isPrivate: Boolean = false,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList(),
        recipientKemPublicKeyBase64: String? = null
    ): Result<Pair<LedgerRecord, LedgerBlock?>> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId }
                ?: throw IllegalArgumentException("Signer node not found")

            var record = DltConsensusEngine.createSafethTransferRecord(
                recipientAddress = recipientAddress.trim(),
                microSafethAmount = microSafethAmount,
                memo = memo.trim(),
                signerNode = signer,
                txAddress = txAddress
            )
            if (isPrivate && ringKeyPair != null) {
                val blocks = loadCurrentBlocksAsc()
                val lastBlock = blocks.lastOrNull()
                val member = DagRingSignatureEngine.DagRingMember(
                    memberId = activeOwnerUid.ifBlank { signer.id },
                    publicKeyBase64 = ringKeyPair.publicKeyBase64,
                    sourceRound = lastBlock?.consensusRound ?: 1L,
                    dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                    isLivePeerKey = true
                )
                record = DltConsensusEngine.attachDagRingProof(
                    record = record,
                    signerKeyPair = ringKeyPair,
                    signerMember = member,
                    blocks = blocks,
                    validators = nodes,
                    peerRingKeys = peerRingKeys,
                    dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                    dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                    consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                    amountDisplay = formatSafeth(microSafethAmount),
                    symbol = "SAFETH",
                    memo = memo.trim(),
                    recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
                    recipientHint = recipientAddress.trim()
                )
            }
            val sealedBlock = settleInstantRecord(record, signer, nodes)
            record to sealedBlock
        }
    }

    suspend fun launchSmartContractsSuite(signerNodeId: String): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
            val now = DltConsensusEngine.quantizePublicTimestamp()
            val records = DtraContractModule.entries.mapIndexed { idx, mod ->
                DltConsensusEngine.createContractLaunchRecord(
                    contractName = mod.contractName,
                    contractAddress = mod.contractAddress,
                    purpose = mod.summary,
                    signerNode = signer,
                    timestampMillis = now
                )
            }
            settleInstantRecords(records, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to deploy smart contracts.")
        }
    }

    suspend fun deployCustomSmartContract(
        contractName: String,
        contractAddress: String,
        purpose: String,
        signerNodeId: String
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
            val record = DltConsensusEngine.createContractLaunchRecord(
                contractName = contractName,
                contractAddress = contractAddress,
                purpose = purpose,
                signerNode = signer
            )
            settleInstantRecord(record, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to deploy custom contract.")
        }
    }

    suspend fun recordHashDeltaProof(
        operationLabel: String,
        baseline: String,
        target: String,
        signerNodeId: String,
        txAddress: String,
        executeZkPrivacy: Boolean,
        ringKeyPair: com.example.crypto.DagRingSignatureEngine.DagRingKeyPair?,
        peerRingKeys: List<com.example.crypto.DagRingSignatureEngine.DagRingMember>,
        deployContractIfMissing: Boolean
    ): Result<Pair<LedgerBlock, com.example.dlt.contracts.HashDeltaComputation>> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.first()
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val nextRound = (lastBlock?.consensusRound ?: 0L) + 1L
            val computation = com.example.dlt.contracts.DtraHashDeltaContract.computeHashDelta(baseline, target)
            val now = DltConsensusEngine.quantizePublicTimestamp()

            val baseProofRecord = DltConsensusEngine.createHashDeltaRecord(
                operationLabel = operationLabel,
                contractAddress = com.example.dlt.contracts.DtraHashDeltaContract.CONTRACT_ADDRESS,
                hashA = computation.inputASha3,
                hashB = computation.inputBSha3,
                deltaXorHex = computation.deltaXorHex,
                deltaRootSha3 = computation.deltaRootSha3,
                bitDifference = computation.bitDifference,
                avalanchePercent = computation.avalanchePercent,
                isExactMatch = computation.isExactMatch,
                referenceRound = lastBlock?.consensusRound ?: 1L,
                signerNode = signer,
                timestampMillis = now,
                txAddress = txAddress
            )
            val proofRecord = if (executeZkPrivacy && ringKeyPair != null) {
                val ephemeralProofKeyPair = com.example.crypto.DagRingSignatureEngine.generateRingKeyPair(
                    label = "hdlt_${now}_${nextRound}"
                )
                val member = com.example.crypto.DagRingSignatureEngine.DagRingMember(
                    memberId = activeOwnerUid.ifBlank { signer.id },
                    publicKeyBase64 = ephemeralProofKeyPair.publicKeyBase64,
                    sourceRound = lastBlock?.consensusRound ?: 1L,
                    dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                    isLivePeerKey = true
                )
                DltConsensusEngine.attachDagRingProof(
                    record = baseProofRecord,
                    signerKeyPair = ephemeralProofKeyPair,
                    signerMember = member,
                    blocks = blocks,
                    validators = nodes,
                    peerRingKeys = peerRingKeys,
                    dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                    dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                    consensusRound = nextRound,
                    amountDisplay = "${computation.bitDifference}/256",
                    symbol = "HDLT",
                    memo = operationLabel,
                    ringType = com.example.crypto.RingType.ATTESTATION
                )
            } else {
                baseProofRecord
            }

            val pending = buildList {
                if (deployContractIfMissing) {
                    add(
                        DltConsensusEngine.createContractLaunchRecord(
                            contractName = com.example.dlt.contracts.DtraHashDeltaContract.CONTRACT_NAME,
                            contractAddress = com.example.dlt.contracts.DtraHashDeltaContract.CONTRACT_ADDRESS,
                            purpose = com.example.dlt.contracts.DtraHashDeltaContract.SUMMARY,
                            signerNode = signer,
                            timestampMillis = now
                        )
                    )
                }
                add(proofRecord)
            }
            val block = settleInstantRecords(pending, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to commit HashDelta on DTRA.")
            block to computation
        }
    }

    suspend fun launchNativeTokensSuite(
        tokensToLaunch: List<DtraNativeTokenSpec>,
        signerNodeId: String,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline }
                ?: nodes.first()
            val now = DltConsensusEngine.quantizePublicTimestamp()
            val records = tokensToLaunch.map { spec ->
                DltConsensusEngine.createTokenLaunchRecord(
                    token = spec,
                    signerNode = signer,
                    timestampMillis = now,
                    adminPublicKeyBase64 = adminPublicKeyBase64,
                    adminPrivateKeyBase64 = adminPrivateKeyBase64
                )
            }
            settleInstantRecords(records, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to launch tokens.")
        }
    }

    suspend fun launchTokensAndContractsOneClick(
        tokensToLaunch: List<DtraNativeTokenSpec>,
        signerNodeId: String,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline }
                ?: nodes.first()
            val now = DltConsensusEngine.quantizePublicTimestamp()
            val tokenRecords = tokensToLaunch.map { spec ->
                DltConsensusEngine.createTokenLaunchRecord(
                    token = spec,
                    signerNode = signer,
                    timestampMillis = now,
                    adminPublicKeyBase64 = adminPublicKeyBase64,
                    adminPrivateKeyBase64 = adminPrivateKeyBase64
                )
            }
            val contractRecords = DtraContractModule.entries.map { mod ->
                DltConsensusEngine.createContractLaunchRecord(
                    contractName = mod.contractName,
                    contractAddress = mod.contractAddress,
                    purpose = mod.summary,
                    signerNode = signer,
                    timestampMillis = now
                )
            }
            val combined = tokenRecords + contractRecords
            settleInstantRecords(combined, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to launch tokens & contracts.")
        }
    }

    suspend fun mintSafethCashSupply(
        spec: DtraNativeTokenSpec,
        mintAmount: BigInteger,
        newTotalSupply: BigInteger,
        memo: String,
        signerNodeId: String,
        txAddress: String,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline }
                ?: nodes.first()
            val rec = DltConsensusEngine.createTokenMintRecord(
                token = spec,
                mintAmount = mintAmount,
                newTotalSupply = newTotalSupply,
                memo = memo,
                signerNode = signer,
                txAddress = txAddress,
                adminPublicKeyBase64 = adminPublicKeyBase64,
                adminPrivateKeyBase64 = adminPrivateKeyBase64
            )
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to mint SAFETH Cash.")
        }
    }

    suspend fun launchCustomUserOrCompanyToken(
        spec: DtraNativeTokenSpec,
        signerNodeId: String,
        txAddress: String,
        issuerPublicKeyBase64: String,
        issuerPrivateKeyBase64: String
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.first()
            val rec = DltConsensusEngine.createCustomTokenLaunchRecord(
                token = spec,
                signerNode = signer,
                txAddress = txAddress,
                issuerPublicKeyBase64 = issuerPublicKeyBase64,
                issuerPrivateKeyBase64 = issuerPrivateKeyBase64
            )
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to launch token on DTRA Quantum.")
        }
    }

    suspend fun mintCustomUserOrCompanyToken(
        spec: DtraNativeTokenSpec,
        mintAmount: BigInteger,
        newTotalSupply: BigInteger,
        recipientAddress: String,
        memo: String,
        signerNodeId: String,
        txAddress: String,
        issuerPublicKeyBase64: String,
        issuerPrivateKeyBase64: String
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.first()
            val rec = DltConsensusEngine.createCustomTokenMintRecord(
                token = spec,
                mintAmount = mintAmount,
                newTotalSupply = newTotalSupply,
                recipientAddress = recipientAddress,
                memo = memo,
                signerNode = signer,
                txAddress = txAddress,
                issuerPublicKeyBase64 = issuerPublicKeyBase64,
                issuerPrivateKeyBase64 = issuerPrivateKeyBase64
            )
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to mint ${spec.symbol}.")
        }
    }

    suspend fun listTokenOrderOnHashDelta(
        orderId: String,
        symbol: String,
        amount: BigInteger,
        requestedPriceText: String,
        quoteCurrency: String,
        sellerAddress: String,
        sellerName: String,
        sellerKeySha3: String,
        isTreasuryBacked: Boolean,
        memo: String,
        signerNodeId: String,
        txAddress: String,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.first()
            val rec = DltConsensusEngine.createDexOrderListRecord(
                orderId = orderId,
                symbol = symbol,
                amount = amount,
                requestedPriceText = requestedPriceText,
                quoteCurrency = quoteCurrency,
                sellerAddress = sellerAddress,
                sellerName = sellerName,
                sellerKeySha3 = sellerKeySha3,
                isTreasuryBacked = isTreasuryBacked,
                memo = memo,
                signerNode = signer,
                txAddress = txAddress,
                adminPublicKeyBase64 = adminPublicKeyBase64,
                adminPrivateKeyBase64 = adminPrivateKeyBase64
            )
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to list $symbol on HashDelta DEX.")
        }
    }

    suspend fun fillHashDeltaDexOrder(
        orderId: String,
        symbol: String,
        fillAmount: BigInteger,
        quoteAmount: BigInteger,
        settlementQuoteSymbol: String,
        buyerAddress: String,
        sellerAddress: String,
        buyerIsAdminTreasury: Boolean,
        signerNodeId: String,
        txAddress: String,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.first()
            val rec = DltConsensusEngine.createDexOrderFillRecord(
                orderId = orderId,
                symbol = symbol,
                fillAmount = fillAmount,
                quoteAmount = quoteAmount,
                settlementQuoteSymbol = settlementQuoteSymbol,
                buyerAddress = buyerAddress,
                sellerAddress = sellerAddress,
                buyerIsAdminTreasury = buyerIsAdminTreasury,
                signerNode = signer,
                txAddress = txAddress,
                adminPublicKeyBase64 = adminPublicKeyBase64,
                adminPrivateKeyBase64 = adminPrivateKeyBase64
            )
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to settle HashDelta order.")
        }
    }

    suspend fun cancelHashDeltaDexOrder(
        orderId: String,
        symbol: String,
        sellerAddress: String,
        isTreasuryBacked: Boolean,
        signerNodeId: String,
        txAddress: String,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.first()
            val rec = DltConsensusEngine.createDexOrderCancelRecord(
                orderId = orderId,
                symbol = symbol,
                sellerAddress = sellerAddress,
                isTreasuryBacked = isTreasuryBacked,
                signerNode = signer,
                txAddress = txAddress,
                adminPublicKeyBase64 = adminPublicKeyBase64,
                adminPrivateKeyBase64 = adminPrivateKeyBase64
            )
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to cancel HashDelta order.")
        }
    }

    suspend fun sendFromTreasuryControlWallet(
        spec: DtraNativeTokenSpec,
        amount: BigInteger,
        recipientAddress: String,
        paymentRef: String,
        memo: String,
        signerNodeId: String,
        txAddress: String,
        executeZkPrivacy: Boolean = true,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList(),
        recipientKemPublicKeyBase64: String? = null,
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId && it.sigPrivateKeyBase64.isNotBlank() }
                ?: nodes.firstOrNull { it.isLocalDeviceNode && it.isOnline }
                ?: nodes.first()
            var rec = DltConsensusEngine.createTreasurySendRecord(
                token = spec,
                amount = amount,
                recipientAddress = recipientAddress,
                paymentRef = paymentRef,
                memo = memo,
                signerNode = signer,
                txAddress = txAddress,
                adminPublicKeyBase64 = adminPublicKeyBase64,
                adminPrivateKeyBase64 = adminPrivateKeyBase64
            )
            val idManager = P2pIdentityManager(appContext)
            val activePins = idManager.pinnedAdminKeySha3s()
            val signerMatchesPin = activePins.isNotEmpty() &&
                DtraTokenRegistry.computePublicKeySha3(signer.sigPublicKeyBase64) in activePins
            val embeddedMatchesPin = activePins.isNotEmpty() &&
                DtraTokenRegistry.verifyEmbeddedAdminAuthorization(rec.payload, activePins)
            if (activePins.isNotEmpty() && !signerMatchesPin && !embeddedMatchesPin) {
                error("Treasury send rejected: admin ML-DSA-65 authorization signature missing or does not match pinned admin key.")
            }
            if (executeZkPrivacy && ringKeyPair != null) {
                val blocks = loadCurrentBlocksAsc()
                val lastBlock = blocks.lastOrNull()
                val member = DagRingSignatureEngine.DagRingMember(
                    memberId = activeOwnerUid.ifBlank { signer.id },
                    publicKeyBase64 = ringKeyPair.publicKeyBase64,
                    sourceRound = lastBlock?.consensusRound ?: 1L,
                    dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                    isLivePeerKey = true
                )
                rec = DltConsensusEngine.attachDagRingProof(
                    record = rec,
                    signerKeyPair = ringKeyPair,
                    signerMember = member,
                    blocks = blocks,
                    validators = nodes,
                    peerRingKeys = peerRingKeys,
                    dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                    dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                    consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                    amountDisplay = "$amount ${spec.symbol}",
                    symbol = spec.symbol,
                    memo = memo,
                    recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
                    recipientHint = recipientAddress
                )
            }
            settleInstantRecord(rec, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to send from treasury.")
        }
    }

    suspend fun sendPeerTokensMultiSource(
        spec: DtraNativeTokenSpec,
        transferLegs: List<Pair<String, BigInteger>>,
        recipientAddress: String,
        memo: String,
        signerNodeId: String,
        txAddress: String,
        executeZkPrivacy: Boolean = true,
        ringKeyPair: DagRingSignatureEngine.DagRingKeyPair? = null,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList(),
        recipientKemPublicKeyBase64: String? = null
    ): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        runCatching {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val now = DltConsensusEngine.quantizePublicTimestamp()
            val member = ringKeyPair?.let {
                DagRingSignatureEngine.DagRingMember(
                    memberId = activeOwnerUid.ifBlank { signer.id },
                    publicKeyBase64 = it.publicKeyBase64,
                    sourceRound = lastBlock?.consensusRound ?: 1L,
                    dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                    isLivePeerKey = true
                )
            }
            val records = transferLegs.mapIndexed { idx, (fromAddr, legAmt) ->
                var rec = DltConsensusEngine.createTokenTransferRecord(
                    token = spec,
                    amount = legAmt,
                    fromAddress = fromAddr,
                    recipientAddress = recipientAddress,
                    memo = memo,
                    signerNode = signer,
                    timestampMillis = now,
                    txAddress = txAddress
                )
                if (executeZkPrivacy && ringKeyPair != null && member != null) {
                    rec = DltConsensusEngine.attachDagRingProof(
                        record = rec,
                        signerKeyPair = ringKeyPair,
                        signerMember = member,
                        blocks = blocks,
                        validators = nodes,
                        peerRingKeys = peerRingKeys,
                        dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                        dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                        consensusRound = (lastBlock?.consensusRound ?: 0L) + 1L,
                        amountDisplay = "$legAmt ${spec.symbol}",
                        symbol = spec.symbol,
                        memo = memo,
                        recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
                        recipientHint = recipientAddress,
                        spendNonce = "utxo_${rec.id}_$idx"
                    )
                }
                rec
            }
            settleInstantRecords(records, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to send tokens.")
        }
    }

    /**
     * Mints a batch of canonical ML-LSAG + SHA3-256 ring-proved outputs onto the live DAG so validators
     * can legitimately grow real anonymity pool depth & Gamma calibration sample size without spoofing metrics.
     */
    suspend fun bootstrapPrivacyPoolOutputs(
        batchCount: Int = 25,
        signerNodeId: String,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember> = emptyList()
    ): Result<Int> = withContext(Dispatchers.Default) {
        runCatching {
            val safeCount = batchCount.coerceIn(1, 50)
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
            val blocks = loadCurrentBlocksAsc()
            val lastBlock = blocks.lastOrNull()
            val quantizedNow = DltConsensusEngine.quantizePublicTimestamp()
            val baseRound = (lastBlock?.consensusRound ?: 0L) + 1L
            val spec = DtraTokenRegistry.SAFETH_CASH

            val records = (0 until safeCount).map { idx ->
                val oneTimeKp = DagRingSignatureEngine.generateRingKeyPair(label = "pool_${quantizedNow}_$idx")
                val oneTimeMember = DagRingSignatureEngine.DagRingMember(
                    memberId = oneTimeKp.keyId,
                    publicKeyBase64 = oneTimeKp.publicKeyBase64,
                    sourceRound = lastBlock?.consensusRound ?: 1L,
                    dagVertexHash = (lastBlock?.blockHash ?: "0".repeat(24)).take(24),
                    isLivePeerKey = false,
                    assetId = spec.symbol,
                    denominationBucket = 10L,
                    isLedgerOutput = true
                )
                val txAddr = DtraTransactionPolicy.generateRandomDtraAddress()
                val rawRec = DltConsensusEngine.createTokenTransferRecord(
                    token = spec,
                    amount = BigInteger.TEN,
                    fromAddress = DtraTransactionPolicy.generateRandomDtraAddress(),
                    recipientAddress = txAddr,
                    memo = "Anonymity Pool Output #$idx",
                    signerNode = signer,
                    timestampMillis = quantizedNow,
                    txAddress = txAddr
                )
                DltConsensusEngine.attachDagRingProof(
                    record = rawRec,
                    signerKeyPair = oneTimeKp,
                    signerMember = oneTimeMember,
                    blocks = blocks,
                    validators = nodes,
                    peerRingKeys = peerRingKeys,
                    dagSelfParentHash = lastBlock?.blockHash ?: "0".repeat(64),
                    dagOtherParentHash = lastBlock?.otherParentHash ?: "0".repeat(64),
                    consensusRound = baseRound,
                    amountDisplay = "10 ${spec.symbol}",
                    symbol = spec.symbol,
                    memo = "Pool output #$idx",
                    spendNonce = "pool_${rawRec.id}_$idx",
                    ringType = com.example.crypto.RingType.SPEND,
                    denominationBucket = 10L
                )
            }
            val block = settleInstantRecords(records, signer, nodes, queueOnNoQuorum = false)
                ?: error("Need at least ${DltConsensusEngine.BFT_MIN_QUORUM} online validator nodes to seal pool outputs.")
            block.records.size
        }
    }

    suspend fun exportP2pSnapshot(
        senderPeerId: String,
        senderLabel: String
    ): P2pNetworkSnapshot = withContext(Dispatchers.IO) {
        val validators = dao.getValidatorsOnce().map { it.toDomain(senderPeerId) }
        val blocks = loadCurrentBlocksAsc()
        val items = dao.getMarketplaceItemsOnce().map { it.toDomain() }
        val escrows = dao.getEscrowsOnce().map { it.toDomain() }
        val nfts = dao.getNftsOnce().map { it.toDomain() }
        val peers = dao.getP2pPeersOnce().map { it.toDomain() }

        P2pNetworkSnapshot(
            senderPeerId = senderPeerId,
            senderLabel = senderLabel,
            validators = validators.map { P2pValidatorDto.fromDomain(it) },
            blocks = blocks.map { P2pBlockDto.fromDomain(it) },
            marketplaceItems = items.map { item ->
                val b64 = ImageNftVault.encodeFileToCompactBase64(item.nftImagePath)
                P2pMarketplaceItemDto.fromDomain(item, imageBase64 = b64)
            },
            escrows = escrows.map { P2pEscrowDto.fromDomain(it) },
            nfts = nfts.map { nft ->
                val b64 = ImageNftVault.encodeFileToCompactBase64(nft.imagePath)
                P2pNftDto.fromDomain(nft, imageBase64 = b64)
            },
            peerWallets = peers
        )
    }

    /**
     * Builds a complete self-contained recovery bundle for uninstall/reinstall safety:
     * includes the active identity's private keys, known stealth addresses, owned validator
     * signer keypairs, signed DAG ledger snapshot, pending mempool records, and paired peers.
     */
    suspend fun exportFullRecoveryBundle(
        identity: SovereignP2pIdentity,
        knownAddresses: Set<String>,
        pinnedAdminPubKeySha3: String,
        summaryBalances: Map<String, String> = emptyMap(),
        includeImages: Boolean = false
    ): DtraRecoveryBundle = withContext(Dispatchers.IO) {
        val allValidators = dao.getValidatorsOnce()
        val ownedValidators = allValidators.filter {
            it.sigPrivateKeyBase64.isNotBlank() &&
                (it.ownerUid == identity.peerId || (it.ownerUid.isBlank() && identity.peerId == "local_peer"))
        }.map { RecoveryValidatorKeyDto.fromEntity(it) }

        val blocks = loadCurrentBlocksAsc()
        val pending = dao.getPendingRecordsOnce().map { P2pRecordDto.fromDomain(it.toDomain()) }
        val items = dao.getMarketplaceItemsOnce().map { it.toDomain() }
        val escrows = dao.getEscrowsOnce().map { it.toDomain() }
        val nfts = dao.getNftsOnce().map { it.toDomain() }
        val peers = dao.getP2pPeersOnce().map { it.toDomain() }

        val snapshot = P2pNetworkSnapshot(
            senderPeerId = identity.peerId,
            senderLabel = identity.displayAlias,
            validators = allValidators.map { P2pValidatorDto.fromDomain(it.toDomain(identity.peerId)) },
            blocks = blocks.map { P2pBlockDto.fromDomain(it) },
            marketplaceItems = items.map { item ->
                val b64 = if (includeImages) ImageNftVault.encodeFileToCompactBase64(item.nftImagePath) else ""
                P2pMarketplaceItemDto.fromDomain(item, imageBase64 = b64)
            },
            escrows = escrows.map { P2pEscrowDto.fromDomain(it) },
            nfts = nfts.map { nft ->
                val b64 = if (includeImages) ImageNftVault.encodeFileToCompactBase64(nft.imagePath) else ""
                P2pNftDto.fromDomain(nft, imageBase64 = b64)
            },
            peerWallets = peers
        )

        DtraRecoveryBundle(
            version = 1,
            exportedAtMillis = System.currentTimeMillis(),
            identity = identity,
            knownAddresses = knownAddresses.map { it.trim().lowercase() }.filter { it.startsWith("dtra-pq1") }.distinct(),
            pinnedAdminPubKeySha3 = pinnedAdminPubKeySha3.trim().lowercase(),
            ownedValidators = ownedValidators,
            snapshot = snapshot,
            pendingRecords = pending,
            summaryBalances = summaryBalances
        )
    }

    /**
     * Restores verified DAG ledger state, validator signer keys, pending records, paired peers,
     * and recomputes encrypted SQLCipher wallet_balances & balance_ledger_entries for ALL users.
     *
     * On a freshly reinstalled device (auto-seeded dummy genesis with no user activity) or matching
     * genesis chain, replaces the chain atomically so the exact old balance returns immediately.
     * On a device that already holds a different active user ledger, merges safely without wiping it.
     */
    suspend fun restoreFromRecoveryBundle(
        bundle: DtraRecoveryBundle,
        restoredIdentity: SovereignP2pIdentity
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            var replacedFreshChain = false
            val snapshot = bundle.snapshot
            val shouldMergeIntoExisting = if (snapshot != null && snapshot.blocks.isNotEmpty()) {
                ledgerWriteMutex.withLock {
                    val localBlocks = dao.getBlocksAscOnce()
                    val localGenesisHash = localBlocks.firstOrNull { it.index == 0 }?.blockHash
                    val bundleGenesisHash = snapshot.blocks.firstOrNull { it.index == 0 }?.blockHash
                    val canReplace = isFreshAutoSeededChain() ||
                        (localGenesisHash != null && bundleGenesisHash != null && localGenesisHash == bundleGenesisHash)

                    if (canReplace) {
                        // Build validator map from bundle so we can verify every block record before replacing local DB
                        val verifierNodes = buildMap<String, ValidatorNode> {
                            snapshot.validators.forEach { dto ->
                                put(dto.id, dto.toDomain(restoredIdentity.peerId))
                            }
                            bundle.ownedValidators.forEach { v ->
                                put(v.id, v.toEntity().toDomain(restoredIdentity.peerId))
                            }
                        }
                        val sortedBlocks = snapshot.blocks.sortedBy { it.index }.map { it.toDomain() }
                        for (blk in sortedBlocks) {
                            for (rec in blk.records) {
                                val (ok, reason) = DltConsensusEngine.verifyRecord(rec, verifierNodes)
                                if (!ok && verifierNodes.containsKey(rec.signerNodeId)) {
                                    throw IllegalStateException("Recovery block #${blk.index} failed verification: $reason")
                                }
                            }
                        }

                        // Atomically replace dummy fresh-install chain with the verified restored chain
                        dao.clearNfts()
                        dao.clearEscrows()
                        dao.clearMarketplaceItems()
                        dao.clearRecords()
                        dao.clearBlocks()
                        dao.clearP2pPeers()

                        // Preserve any existing local validators belonging to OTHER profiles already on this device
                        val existingOtherValidators = dao.getValidatorsOnce().filter {
                            it.ownerUid.isNotBlank() && it.ownerUid != restoredIdentity.peerId
                        }.associateBy { it.id }

                        val restoredOwned = bundle.ownedValidators.map { it.toEntity() }
                        val restoredOwnedIds = restoredOwned.map { it.id }.toSet()
                        val publicRemoteValidators = snapshot.validators
                            .filter { it.id !in restoredOwnedIds && it.id !in existingOtherValidators }
                            .map { dto ->
                                ValidatorEntity(
                                    id = dto.id,
                                    name = dto.name,
                                    role = dto.role,
                                    isOnline = dto.isOnline,
                                    sigAlgorithm = dto.sigAlgorithm,
                                    sigPublicKeyBase64 = dto.sigPublicKeyBase64,
                                    sigPrivateKeyBase64 = "",
                                    sigFingerprint = dto.sigFingerprint,
                                    kemPublicKeyBase64 = dto.kemPublicKeyBase64,
                                    kemPrivateKeyBase64 = "",
                                    kemFingerprint = dto.kemFingerprint,
                                    ownerUid = dto.ownerUid,
                                    ownerLabel = dto.ownerLabel
                                )
                            }
                        if (restoredOwned.isNotEmpty()) dao.insertValidators(restoredOwned)
                        if (publicRemoteValidators.isNotEmpty()) dao.insertValidators(publicRemoteValidators)

                        for (blk in sortedBlocks) {
                            dao.insertBlockWithRecords(blk.toEntity(), blk.records.map { it.toEntity() })
                        }
                        if (bundle.pendingRecords.isNotEmpty()) {
                            dao.insertRecords(
                                bundle.pendingRecords.map { it.toDomain().copy(blockIndex = -1).toEntity() }
                            )
                        }
                        snapshot.peerWallets.forEach { peer ->
                            dao.upsertP2pPeer(peer.toEntity())
                        }
                        snapshot.nfts.forEach { nftDto ->
                            val cachedPath = ImageNftVault.cacheRemoteBase64ToVault(appContext, nftDto.tokenId, nftDto.nftImageBase64).orEmpty()
                            dao.upsertNft(nftDto.toDomain(cachedPath).toEntity())
                        }
                        snapshot.marketplaceItems.forEach { itemDto ->
                            val cachedPath = ImageNftVault.cacheRemoteBase64ToVault(appContext, itemDto.nftTokenId, itemDto.nftImageBase64).orEmpty()
                            dao.upsertMarketplaceItem(itemDto.toDomain(cachedPath).toEntity())
                        }
                        snapshot.escrows.forEach { escDto ->
                            val imgPath = dao.getNftById(escDto.nftTokenId)?.imagePath.orEmpty()
                            dao.upsertEscrow(escDto.toDomain(restoredIdentity.peerId, imgPath).toEntity())
                        }

                        activeOwnerUidFlow.value = restoredIdentity.peerId
                        activeOwnerLabelFlow.value = restoredIdentity.displayAlias
                        saveLedgerSnapshotToDisk(loadCurrentBlocksAsc())
                        replacedFreshChain = true
                        false
                    } else {
                        // Restore only missing owned validator keypairs before running non-destructive merge
                        val existingIds = dao.getValidatorsOnce().map { it.id }.toSet()
                        val newOwned = bundle.ownedValidators.map { it.toEntity() }.filter { it.id !in existingIds }
                        if (newOwned.isNotEmpty()) dao.insertValidators(newOwned)
                        true
                    }
                }
            } else {
                ledgerWriteMutex.withLock {
                    val existingIds = dao.getValidatorsOnce().map { it.id }.toSet()
                    val newOwned = bundle.ownedValidators.map { it.toEntity() }.filter { it.id !in existingIds }
                    if (newOwned.isNotEmpty()) dao.insertValidators(newOwned)
                    activeOwnerUidFlow.value = restoredIdentity.peerId
                    activeOwnerLabelFlow.value = restoredIdentity.displayAlias
                }
                false
            }

            if (shouldMergeIntoExisting && snapshot != null) {
                mergeRemoteP2pSnapshot(snapshot, restoredIdentity.peerId)
                ledgerWriteMutex.withLock {
                    if (bundle.pendingRecords.isNotEmpty()) {
                        val existingIds = dao.getAllRecordsOnce().map { it.id }.toSet()
                        val missingPending = bundle.pendingRecords
                            .map { it.toDomain().copy(blockIndex = -1) }
                            .filter { it.id !in existingIds }
                        if (missingPending.isNotEmpty()) {
                            dao.insertRecords(missingPending.map { it.toEntity() })
                        }
                    }
                    activeOwnerUidFlow.value = restoredIdentity.peerId
                    activeOwnerLabelFlow.value = restoredIdentity.displayAlias
                    saveLedgerSnapshotToDisk(loadCurrentBlocksAsc())
                }
            }

            recomputeAndPersistAllBalances()
            replacedFreshChain
        }
    }

    private suspend fun isFreshAutoSeededChain(): Boolean {
        val allRecs = dao.getAllRecordsOnce()
        if (allRecs.isEmpty()) return true
        val userActivityTypes = setOf(
            RecordType.SAFETH_TRANSFER.name,
            RecordType.TREASURY_SEND.name,
            RecordType.TOKEN_MINT.name,
            RecordType.TOKEN_TRANSFER.name,
            RecordType.CUSTOM_TOKEN_LAUNCH.name,
            RecordType.CUSTOM_TOKEN_MINT.name,
            RecordType.MARKET_LISTING.name,
            RecordType.ESCROW_LOCK.name,
            RecordType.ESCROW_RELEASE.name,
            RecordType.ESCROW_REFUND.name,
            RecordType.DEX_ORDER_LIST.name,
            RecordType.DEX_ORDER_FILL.name,
            RecordType.NFT_MINT.name,
            RecordType.NFT_TRANSFER.name,
            RecordType.HASH_DELTA.name
        )
        if (allRecs.any { it.recordType in userActivityTypes }) return false
        if (allRecs.any { it.recordType == RecordType.CSV_CONTRIBUTION.name && !it.payload.contains("seeded_genesis=true") }) {
            return false
        }
        if (dao.getEscrowsOnce().isNotEmpty() || dao.getMarketplaceItemsOnce().isNotEmpty()) return false
        return true
    }

    suspend fun mergeRemoteP2pSnapshot(
        snapshot: P2pNetworkSnapshot,
        localPeerId: String
    ) = withContext(Dispatchers.IO) {
        ledgerWriteMutex.withLock {
            // Merge peer directory
            snapshot.peerWallets.forEach { remotePeer ->
                if (remotePeer.userId != localPeerId) {
                    dao.upsertP2pPeer(remotePeer.toEntity())
                }
            }

            // Merge remote validator public keys ONLY (never overwrite local private keys)
            val existingValidators = dao.getValidatorsOnce().associateBy { it.id }
            val validatorsToInsert = snapshot.validators.mapNotNull { dto ->
                val local = existingValidators[dto.id]
                if (local != null && local.sigPrivateKeyBase64.isNotBlank()) {
                    null
                } else {
                    ValidatorEntity(
                        id = dto.id,
                        name = dto.name,
                        role = dto.role,
                        isOnline = dto.isOnline,
                        sigAlgorithm = dto.sigAlgorithm,
                        sigPublicKeyBase64 = dto.sigPublicKeyBase64,
                        sigPrivateKeyBase64 = "",
                        sigFingerprint = dto.sigFingerprint,
                        kemPublicKeyBase64 = dto.kemPublicKeyBase64,
                        kemPrivateKeyBase64 = "",
                        kemFingerprint = dto.kemFingerprint,
                        ownerUid = dto.ownerUid,
                        ownerLabel = dto.ownerLabel
                    )
                }
            }
            if (validatorsToInsert.isNotEmpty()) {
                dao.insertValidators(validatorsToInsert)
            }

            // Merge non-conflicting verified blocks and reconcile concurrent token/contract records
            // so real-time sends between wallets are never dropped on round-number collisions.
            val localBlocksList = dao.getBlocksAscOnce().toMutableList()
            val localBlocks = localBlocksList.associateBy { it.index }.toMutableMap()
            val existingAllRecords = dao.getAllRecordsOnce()
            val knownRecordIds = existingAllRecords.map { it.id }.toMutableSet()
            val existingKeyImages = existingAllRecords
                .filter { !it.keyImage.isNullOrBlank() }
                .mapNotNull { it.keyImage }
                .toMutableSet()
            val allNodesDomain = dao.getValidatorsOnce().map { it.toDomain(localPeerId) }
            val allNodesById = allNodesDomain.associateBy { it.id }
            val reconcileTypes = setOf(
                RecordType.TOKEN_LAUNCH,
                RecordType.TOKEN_MINT,
                RecordType.CUSTOM_TOKEN_LAUNCH,
                RecordType.CUSTOM_TOKEN_MINT,
                RecordType.TREASURY_SEND,
                RecordType.TOKEN_TRANSFER,
                RecordType.CONTRACT_LAUNCH,
                RecordType.HASH_DELTA,
                RecordType.DEX_ORDER_LIST,
                RecordType.DEX_ORDER_FILL,
                RecordType.DEX_ORDER_CANCEL,
                RecordType.SAFETH_TRANSFER
            )
            val recordsToReconcile = mutableListOf<LedgerRecord>()

            for (blkDto in snapshot.blocks.sortedBy { it.index }) {
                val domainBlk = blkDto.toDomain()
                if (domainBlk.index == 0) continue
                val existingAtIndex = localBlocks[domainBlk.index]
                if (existingAtIndex != null && existingAtIndex.blockHash == domainBlk.blockHash) continue

                val verifiedStatuses = domainBlk.records.map { rec ->
                    rec to DltConsensusEngine.verifyRecord(rec, allNodesById)
                }
                val allVerified = verifiedStatuses.all { it.second.first }
                if (!allVerified) {
                    android.util.Log.w(
                        "DltRepository",
                        "Remote block #${domainBlk.index} had unverified record(s); reconciling valid token/contract records individually."
                    )
                    for ((rec, status) in verifiedStatuses) {
                        if (!status.first || rec.recordType !in reconcileTypes) continue
                        if (rec.id in knownRecordIds) continue
                        val ki = rec.keyImage
                        if (!ki.isNullOrBlank() && !existingKeyImages.add(ki)) continue
                        knownRecordIds.add(rec.id)
                        recordsToReconcile.add(rec)
                    }
                    continue
                }

                val tip = localBlocksList.maxByOrNull { it.index }
                val extendsTipCleanly = existingAtIndex == null &&
                    tip != null &&
                    domainBlk.index == tip.index + 1 &&
                    domainBlk.previousHash == tip.blockHash

                if (extendsTipCleanly) {
                    val blkEntity = domainBlk.toEntity()
                    dao.insertBlockWithRecords(blkEntity, domainBlk.records.map { it.toEntity() })
                    localBlocksList.add(blkEntity)
                    localBlocks[blkEntity.index] = blkEntity
                    domainBlk.records.forEach { rec ->
                        knownRecordIds.add(rec.id)
                        rec.keyImage?.takeIf { it.isNotBlank() }?.let { existingKeyImages.add(it) }
                    }
                } else {
                    for (rec in domainBlk.records.sortedBy { it.merkleIndex }) {
                        if (rec.recordType !in reconcileTypes) continue
                        if (rec.id in knownRecordIds) continue
                        val ki = rec.keyImage
                        if (!ki.isNullOrBlank() && !existingKeyImages.add(ki)) continue
                        knownRecordIds.add(rec.id)
                        recordsToReconcile.add(rec)
                    }
                }
            }

            if (recordsToReconcile.isNotEmpty()) {
                val localOnline = allNodesDomain.filter { it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                val tip = localBlocksList.maxByOrNull { it.index }
                if (tip != null && localOnline.size >= DltConsensusEngine.BFT_MIN_QUORUM) {
                    val proposer = localOnline.first()
                    val peerGossip = localOnline.firstOrNull { it.id != proposer.id } ?: proposer
                    val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
                        "${tip.merkleRoot}|${peerGossip.sigFingerprint}|${tip.index + 1}"
                    )
                    DltConsensusEngine.sealConsensusRound(
                        nextIndex = tip.index + 1,
                        previousHash = tip.blockHash,
                        otherParentHash = otherParentHash,
                        pendingRecords = recordsToReconcile,
                        proposer = proposer,
                        allNodes = allNodesDomain,
                        quantizeTimestamps = true
                    ).onSuccess { reconciledBlock ->
                        dao.insertBlockWithRecords(
                            reconciledBlock.toEntity(),
                            reconciledBlock.records.map { it.toEntity() }
                        )
                    }
                }
            }

            // Merge NFTs & compact images into local vault (ignore legacy pre-seeded demo NFTs)
            val legacyDemoNftIds = setOf("DTRA-PROD-0001", "DTRA-PROD-0002", "DTRA-PROD-0003")
            val legacyDemoListingIds = setOf("mkt_prod_tv", "mkt_prod_games", "mkt_prod_book")
            for (nftDto in snapshot.nfts) {
                if (nftDto.tokenId in legacyDemoNftIds) continue
                val existing = dao.getNftById(nftDto.tokenId)
                val cachedPath = existing?.imagePath?.takeIf { it.isNotBlank() }
                    ?: ImageNftVault.cacheRemoteBase64ToVault(appContext, nftDto.tokenId, nftDto.nftImageBase64)
                    ?: ""
                val resolved = nftDto.toDomain(cachedPath)
                if (existing == null || resolved.mintedAtMillis >= existing.mintedAtMillis) {
                    dao.upsertNft(resolved.toEntity())
                }
            }

            // Merge Marketplace Listings (ignore legacy pre-seeded demo listings)
            for (itemDto in snapshot.marketplaceItems) {
                if (itemDto.id in legacyDemoListingIds) continue
                val existing = dao.getMarketplaceItemById(itemDto.id)
                val cachedPath = existing?.nftImagePath?.takeIf { it.isNotBlank() }
                    ?: ImageNftVault.cacheRemoteBase64ToVault(appContext, itemDto.nftTokenId, itemDto.nftImageBase64)
                    ?: ""
                val resolved = itemDto.toDomain(cachedPath)
                if (existing == null || resolved.createdAtMillis >= existing.createdAtMillis) {
                    dao.upsertMarketplaceItem(resolved.toEntity())
                }
            }

            // Merge Escrows (only if strictly newer update timestamp and preserves local buyer PGP private key)
            for (escDto in snapshot.escrows) {
                val existing = dao.getEscrowById(escDto.id)
                if (existing == null || escDto.updatedAtMillis > existing.updatedAtMillis) {
                    val imgPath = existing?.nftImagePath
                        ?: dao.getNftById(escDto.nftTokenId)?.imagePath
                        ?: ""
                    val mergedDomain = escDto.toDomain(localPeerId, imgPath)
                    val preservedPriv = existing?.buyerPgpPrivateKeyBase64.orEmpty()
                    val preservedArmored = existing?.buyerArmoredPublicKey.orEmpty()
                    val preservedPreimage = existing?.htlcPreimage?.ifBlank { mergedDomain.htlcPreimage }
                        ?: mergedDomain.htlcPreimage
                    val isTrackingPurged = mergedDomain.status == EscrowStatus.RELEASED_SETTLED ||
                        mergedDomain.trackingStatus == DltConsensusEngine.TRACKING_DELETED_STATUS
                    dao.upsertEscrow(
                        mergedDomain.copy(
                            buyerPgpPrivateKeyBase64 = preservedPriv,
                            buyerArmoredPublicKey = preservedArmored,
                            htlcPreimage = preservedPreimage,
                            trackingCarrier = if (isTrackingPurged) "" else mergedDomain.trackingCarrier,
                            trackingNumber = if (isTrackingPurged) "" else mergedDomain.trackingNumber,
                            trackingStatus = if (isTrackingPurged) DltConsensusEngine.TRACKING_DELETED_STATUS else mergedDomain.trackingStatus,
                            deliveredAtMillis = if (isTrackingPurged) 0L else mergedDomain.deliveredAtMillis
                        ).toEntity()
                    )
                    if (isTrackingPurged) {
                        purgeEscrowTrackingRecords(escDto.id)
                    }
                }
            }
        }
        recomputeAndPersistAllBalances()
    }

    internal suspend fun loadCurrentBlocksAsc(): List<LedgerBlock> {
        val blocks = dao.getBlocksAscOnce()
        val allRecs = dao.getAllRecordsOnce().filter { it.blockIndex >= 0 }.groupBy { it.blockIndex }
        return blocks.map { blk ->
            blk.toDomain((allRecs[blk.index] ?: emptyList()).sortedBy { it.merkleIndex }.map { it.toDomain() })
        }
    }

    private suspend fun settleInstantRecord(
        record: LedgerRecord,
        signer: ValidatorNode,
        nodes: List<ValidatorNode>,
        queueOnNoQuorum: Boolean = true
    ): LedgerBlock? = settleInstantRecords(listOf(record), signer, nodes, queueOnNoQuorum)

    private suspend fun settleInstantRecords(
        records: List<LedgerRecord>,
        signer: ValidatorNode,
        nodes: List<ValidatorNode>,
        queueOnNoQuorum: Boolean = true
    ): LedgerBlock? = ledgerWriteMutex.withLock {
        val onlineNodes = nodes.filter { it.isOnline }
        val localOnline = onlineNodes.filter { it.sigPrivateKeyBase64.isNotBlank() }
        if (localOnline.size < DltConsensusEngine.BFT_MIN_QUORUM) {
            if (queueOnNoQuorum) {
                dao.insertRecords(records.map { it.toEntity() })
                recomputeAndPersistAllBalances()
            }
            return@withLock null
        }

        // P0-1: Enforce global key-image uniqueness across confirmed AND pending mempool before committing any round
        val existingKeyImages = dao.getAllRecordsOnce()
            .filter { !it.keyImage.isNullOrBlank() }
            .mapNotNull { it.keyImage }
            .toMutableSet()
        val dedupedBatch = records.filter { rec ->
            val ki = rec.keyImage
            if (ki.isNullOrBlank()) true else existingKeyImages.add(ki)
        }
        if (dedupedBatch.isEmpty()) {
            throw IllegalStateException("Duplicate DAG ring key image rejected (double-spend guard).")
        }

        val lastBlock = dao.getBlocksAscOnce().maxByOrNull { it.index } ?: return@withLock null
        val proposer = if (signer.isOnline && signer.sigPrivateKeyBase64.isNotBlank()) signer else localOnline.first()
        val peerGossip = localOnline.firstOrNull { it.id != proposer.id } ?: proposer
        val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
            "${lastBlock.merkleRoot}|${peerGossip.sigFingerprint}|${lastBlock.index + 1}"
        )

        val sealedResult = DltConsensusEngine.sealConsensusRound(
            nextIndex = lastBlock.index + 1,
            previousHash = lastBlock.blockHash,
            otherParentHash = otherParentHash,
            pendingRecords = dedupedBatch,
            proposer = proposer,
            allNodes = nodes,
            quantizeTimestamps = true
        )
        val sealed = sealedResult.getOrElse { err ->
            dao.insertRecords(dedupedBatch.map { it.toEntity() })
            throw err
        }

        dao.insertBlockWithRecords(sealed.toEntity(), sealed.records.map { it.toEntity() })
        saveLedgerSnapshotToDisk(loadCurrentBlocksAsc())
        recomputeAndPersistAllBalances()
        return@withLock sealed
    }

    suspend fun sealPendingRound(proposerNodeId: String? = null): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        ledgerWriteMutex.withLock {
            val nodes = dao.getValidatorsOnce().map { it.toDomain(activeOwnerUid) }
            val blocks = dao.getBlocksAscOnce()
            val pending = dao.getPendingRecordsOnce().map { it.toDomain() }

            val lastBlock = blocks.maxByOrNull { it.index }
                ?: return@withLock Result.failure(IllegalStateException("Genesis round missing"))
            val proposer = nodes.find { it.id == proposerNodeId && it.isOnline }
                ?: nodes.firstOrNull { it.isOnline }
                ?: return@withLock Result.failure(IllegalStateException("No online validator available to propose round"))

            val peerGossip = nodes.firstOrNull { it.isOnline && it.id != proposer.id } ?: proposer
            val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
                "${lastBlock.merkleRoot}|${peerGossip.sigFingerprint}|${lastBlock.index + 1}"
            )

            val sealedResult = DltConsensusEngine.sealConsensusRound(
                nextIndex = lastBlock.index + 1,
                previousHash = lastBlock.blockHash,
                otherParentHash = otherParentHash,
                pendingRecords = pending,
                proposer = proposer,
                allNodes = nodes,
                quantizeTimestamps = true
            )
            sealedResult.onSuccess { blk ->
                dao.insertBlockWithRecords(blk.toEntity(), blk.records.map { it.toEntity() })
                saveLedgerSnapshotToDisk(loadCurrentBlocksAsc())
            }
            if (sealedResult.isSuccess) {
                recomputeAndPersistAllBalances()
            }
            sealedResult
        }
    }

    suspend fun toggleNodeOnline(nodeId: String) = withContext(Dispatchers.IO) {
        val entity = dao.getValidatorsOnce().find { it.id == nodeId } ?: return@withContext
        dao.upsertValidator(entity.copy(isOnline = !entity.isOnline))
    }

    suspend fun rotateNodeKemKey(nodeId: String): ValidatorNode? = withContext(Dispatchers.Default) {
        val entity = dao.getValidatorsOnce().find { it.id == nodeId } ?: return@withContext null
        val newKem = QuantumCryptoEngine.generateKemKeyPair()
        val updated = entity.copy(
            kemPublicKeyBase64 = newKem.publicKeyBase64,
            kemPrivateKeyBase64 = newKem.privateKeyBase64,
            kemFingerprint = newKem.fingerprintSha3
        )
        dao.upsertValidator(updated)
        updated.toDomain(activeOwnerUid)
    }

    suspend fun injectTamperOnRecord(recordId: String): Boolean = withContext(Dispatchers.IO) {
        val rec = dao.getRecordById(recordId) ?: return@withContext false
        if (rec.originalPayload != null) return@withContext true
        val tampered = rec.copy(
            originalPayload = rec.payload,
            payload = "${rec.payload};tampered=true"
        )
        dao.insertRecord(tampered)
        true
    }

    suspend fun restoreRecord(recordId: String): Boolean = withContext(Dispatchers.IO) {
        val rec = dao.getRecordById(recordId) ?: return@withContext false
        val original = rec.originalPayload ?: return@withContext false
        dao.insertRecord(rec.copy(payload = original, originalPayload = null))
        true
    }

    private fun ValidatorEntity.toDomain(localOwnerUid: String): ValidatorNode = ValidatorNode(
        id = id,
        name = name,
        role = role,
        isOnline = isOnline,
        sigAlgorithm = runCatching { PqcSignatureAlgorithm.valueOf(sigAlgorithm) }
            .getOrDefault(PqcSignatureAlgorithm.ML_DSA_65),
        sigPublicKeyBase64 = sigPublicKeyBase64,
        sigPrivateKeyBase64 = sigPrivateKeyBase64,
        sigFingerprint = sigFingerprint,
        kemPublicKeyBase64 = kemPublicKeyBase64,
        kemPrivateKeyBase64 = kemPrivateKeyBase64,
        kemFingerprint = kemFingerprint,
        ownerUid = ownerUid.ifBlank { localOwnerUid },
        ownerLabel = ownerLabel.ifBlank { activeOwnerLabel },
        isLocalDeviceNode = sigPrivateKeyBase64.isNotBlank() &&
            (ownerUid == localOwnerUid || (ownerUid.isBlank() && localOwnerUid == "local_peer"))
    )

    private fun ValidatorNode.toEntity(): ValidatorEntity = ValidatorEntity(
        id = id,
        name = name,
        role = role,
        isOnline = isOnline,
        sigAlgorithm = sigAlgorithm.name,
        sigPublicKeyBase64 = sigPublicKeyBase64,
        sigPrivateKeyBase64 = sigPrivateKeyBase64,
        sigFingerprint = sigFingerprint,
        kemPublicKeyBase64 = kemPublicKeyBase64,
        kemPrivateKeyBase64 = kemPrivateKeyBase64,
        kemFingerprint = kemFingerprint,
        ownerUid = ownerUid,
        ownerLabel = ownerLabel
    )

    private fun BlockEntity.toDomain(records: List<LedgerRecord>): LedgerBlock {
        val votes = runCatching { json.decodeFromString<List<QuorumVote>>(quorumVotesJson) }
            .getOrDefault(emptyList())
        return LedgerBlock(
            index = index,
            consensusRound = consensusRound,
            previousHash = previousHash,
            otherParentHash = otherParentHash,
            merkleRoot = merkleRoot,
            blockHash = blockHash,
            proposerNodeId = proposerNodeId,
            proposerNodeName = proposerNodeName,
            quorumVotes = votes,
            kemEnvelopeDigest = kemEnvelopeDigest,
            kemEncapsulationBytes = kemEncapsulationBytes,
            timestampMillis = timestampMillis,
            consensusTimestampMillis = consensusTimestampMillis,
            records = records
        )
    }

    private fun LedgerBlock.toEntity(): BlockEntity = BlockEntity(
        index = index,
        consensusRound = consensusRound,
        previousHash = previousHash,
        otherParentHash = otherParentHash,
        merkleRoot = merkleRoot,
        blockHash = blockHash,
        proposerNodeId = proposerNodeId,
        proposerNodeName = proposerNodeName,
        quorumVotesJson = json.encodeToString(quorumVotes),
        kemEnvelopeDigest = kemEnvelopeDigest,
        kemEncapsulationBytes = kemEncapsulationBytes,
        timestampMillis = timestampMillis,
        consensusTimestampMillis = consensusTimestampMillis
    )

    private fun RecordEntity.toDomain(): LedgerRecord = LedgerRecord(
        id = id,
        blockIndex = blockIndex,
        recordType = runCatching { RecordType.valueOf(recordType) }.getOrDefault(RecordType.CSV_CONTRIBUTION),
        dataSource = runCatching { DataSourcePlatform.valueOf(dataSource) }.getOrDefault(DataSourcePlatform.AMAZON),
        subject = subject,
        payload = payload,
        payloadSha3 = payloadSha3,
        rowCount = rowCount,
        dataBytes = dataBytes,
        contributionCredits = contributionCredits,
        sanitizedColumns = sanitizedColumns,
        signerNodeId = signerNodeId,
        signerNodeName = signerNodeName,
        pqcAlgorithm = runCatching { PqcSignatureAlgorithm.valueOf(pqcAlgorithm) }
            .getOrDefault(PqcSignatureAlgorithm.ML_DSA_65),
        signatureBase64 = signatureBase64,
        timestampMillis = timestampMillis,
        merkleIndex = merkleIndex,
        isTampered = originalPayload != null,
        isPrivate = isPrivate,
        encryptedPayload = encryptedPayload,
        dagRingProofJson = dagRingProofJson,
        keyImage = keyImage
    )

    private fun LedgerRecord.toEntity(): RecordEntity = RecordEntity(
        id = id,
        blockIndex = blockIndex,
        recordType = recordType.name,
        dataSource = dataSource.name,
        subject = subject,
        payload = payload,
        originalPayload = null,
        payloadSha3 = payloadSha3,
        rowCount = rowCount,
        dataBytes = dataBytes,
        contributionCredits = contributionCredits,
        sanitizedColumns = sanitizedColumns,
        signerNodeId = signerNodeId,
        signerNodeName = signerNodeName,
        pqcAlgorithm = pqcAlgorithm.name,
        signatureBase64 = signatureBase64,
        timestampMillis = timestampMillis,
        merkleIndex = merkleIndex,
        isPrivate = isPrivate,
        encryptedPayload = encryptedPayload,
        dagRingProofJson = dagRingProofJson,
        keyImage = keyImage
    )

    private fun MarketplaceItemEntity.toDomain(): MarketplaceItem = MarketplaceItem(
        id = id,
        title = title,
        description = description,
        category = category,
        priceMicroSafeth = priceMicroSafeth,
        sellerName = sellerName,
        sellerAddress = sellerAddress,
        sellerPgpKeyId = sellerPgpKeyId,
        nftTokenId = nftTokenId,
        nftImagePath = nftImagePath,
        nftImageSha3 = nftImageSha3,
        nftSignaturePrefix = nftSignaturePrefix,
        status = runCatching { ListingStatus.valueOf(status) }.getOrDefault(ListingStatus.AVAILABLE),
        createdAtMillis = createdAtMillis,
        sellerUid = sellerUid,
        buyerUid = buyerUid,
        copyrightNotice = copyrightNotice,
        isAnonymous = isAnonymous
    )

    private fun MarketplaceItem.toEntity(): MarketplaceItemEntity = MarketplaceItemEntity(
        id = id,
        title = title,
        description = description,
        category = category,
        priceMicroSafeth = priceMicroSafeth,
        sellerName = sellerName,
        sellerAddress = sellerAddress,
        sellerPgpKeyId = sellerPgpKeyId,
        nftTokenId = nftTokenId,
        nftImagePath = nftImagePath,
        nftImageSha3 = nftImageSha3,
        nftSignaturePrefix = nftSignaturePrefix,
        status = status.name,
        createdAtMillis = createdAtMillis,
        copyrightNotice = copyrightNotice,
        isAnonymous = isAnonymous,
        sellerUid = sellerUid,
        buyerUid = buyerUid
    )

    private fun EscrowEntity.toDomain(): EscrowTransaction = EscrowTransaction(
        id = id,
        itemId = itemId,
        itemTitle = itemTitle,
        amountMicroSafeth = amountMicroSafeth,
        buyerAddress = buyerAddress,
        buyerPgpKeyId = buyerPgpKeyId,
        buyerPgpPublicKeyBase64 = buyerPgpPublicKeyBase64,
        buyerPgpPrivateKeyBase64 = buyerPgpPrivateKeyBase64,
        buyerArmoredPublicKey = buyerArmoredPublicKey,
        sellerAddress = sellerAddress,
        sellerPgpKeyId = sellerPgpKeyId,
        arbitratorNodeName = arbitratorNodeName,
        htlcHashLockSha3 = htlcHashLockSha3,
        htlcPreimage = htlcPreimage,
        nftTokenId = nftTokenId,
        nftImagePath = nftImagePath,
        nftImageSha3 = nftImageSha3,
        status = runCatching { EscrowStatus.valueOf(status) }.getOrDefault(EscrowStatus.FUNDED_LOCKED),
        buyerArmoredApproval = buyerArmoredApproval,
        fundingBlockIndex = fundingBlockIndex,
        settlementBlockIndex = settlementBlockIndex,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        buyerUid = buyerUid,
        sellerUid = sellerUid,
        trackingCarrier = trackingCarrier,
        trackingNumber = trackingNumber,
        trackingStatus = trackingStatus,
        deliveredAtMillis = deliveredAtMillis,
        feedbackRating = feedbackRating,
        feedbackStars = feedbackStars,
        feedbackComment = feedbackComment,
        feedbackLeftAtMillis = feedbackLeftAtMillis
    )

    private fun EscrowTransaction.toEntity(): EscrowEntity = EscrowEntity(
        id = id,
        itemId = itemId,
        itemTitle = itemTitle,
        amountMicroSafeth = amountMicroSafeth,
        buyerAddress = buyerAddress,
        buyerPgpKeyId = buyerPgpKeyId,
        buyerPgpPublicKeyBase64 = buyerPgpPublicKeyBase64,
        buyerPgpPrivateKeyBase64 = buyerPgpPrivateKeyBase64,
        buyerArmoredPublicKey = buyerArmoredPublicKey,
        sellerAddress = sellerAddress,
        sellerPgpKeyId = sellerPgpKeyId,
        arbitratorNodeName = arbitratorNodeName,
        htlcHashLockSha3 = htlcHashLockSha3,
        htlcPreimage = htlcPreimage,
        nftTokenId = nftTokenId,
        nftImagePath = nftImagePath,
        nftImageSha3 = nftImageSha3,
        status = status.name,
        buyerArmoredApproval = buyerArmoredApproval,
        fundingBlockIndex = fundingBlockIndex,
        settlementBlockIndex = settlementBlockIndex,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
        trackingCarrier = trackingCarrier,
        trackingNumber = trackingNumber,
        trackingStatus = trackingStatus,
        deliveredAtMillis = deliveredAtMillis,
        feedbackRating = feedbackRating,
        feedbackStars = feedbackStars,
        feedbackComment = feedbackComment,
        feedbackLeftAtMillis = feedbackLeftAtMillis,
        buyerUid = buyerUid,
        sellerUid = sellerUid
    )

    private fun NftEntity.toDomain(): DtraDataNft = DtraDataNft(
        tokenId = tokenId,
        serialNumber = serialNumber,
        dappOrigin = dappOrigin,
        platform = runCatching { DataSourcePlatform.valueOf(platform) }.getOrDefault(DataSourcePlatform.SYSTEM),
        title = title,
        ownerAddress = ownerAddress,
        merkleRootSha3 = merkleRootSha3,
        rowCount = rowCount,
        dataBytes = dataBytes,
        pqcSignaturePrefix = pqcSignaturePrefix,
        mintedAtMillis = mintedAtMillis,
        isImageNft = isImageNft,
        imagePath = imagePath,
        imageSha3 = imageSha3,
        screenshotProtected = screenshotProtected,
        productCategory = productCategory,
        copyrightNotice = copyrightNotice
    )

    private fun DtraDataNft.toEntity(): NftEntity = NftEntity(
        tokenId = tokenId,
        serialNumber = serialNumber,
        dappOrigin = dappOrigin,
        platform = platform.name,
        title = title,
        ownerAddress = ownerAddress,
        merkleRootSha3 = merkleRootSha3,
        rowCount = rowCount,
        dataBytes = dataBytes,
        pqcSignaturePrefix = pqcSignaturePrefix,
        mintedAtMillis = mintedAtMillis,
        isImageNft = isImageNft,
        imagePath = imagePath,
        imageSha3 = imageSha3,
        screenshotProtected = screenshotProtected,
        productCategory = productCategory,
        copyrightNotice = copyrightNotice
    )

    private fun P2pPeerEntity.toDomain(): PeerWalletSummary = PeerWalletSummary(
        userId = peerId,
        displayName = displayName,
        walletAddress = walletAddress,
        pgpKeyId = pgpKeyId,
        pgpPublicKeyBase64 = pgpPublicKeyBase64,
        kemPublicKeyBase64 = kemPublicKeyBase64,
        ringPublicKeyBase64 = ringPublicKeyBase64,
        isOnline = isOnline,
        host = host,
        port = port,
        lastSeenMillis = lastSeenMillis,
        isDirectTcpConnected = host.isNotBlank() && port > 0
    )

    private fun PeerWalletSummary.toEntity(): P2pPeerEntity = P2pPeerEntity(
        peerId = userId,
        displayName = displayName,
        walletAddress = walletAddress,
        pgpKeyId = pgpKeyId,
        pgpPublicKeyBase64 = pgpPublicKeyBase64,
        kemPublicKeyBase64 = kemPublicKeyBase64,
        ringPublicKeyBase64 = ringPublicKeyBase64,
        host = host,
        port = port,
        isOnline = isOnline,
        lastSeenMillis = lastSeenMillis
    )
}
