package com.example.data

import android.content.Context
import com.example.crypto.ImageNftVault
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.SealedNftImage
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CsvParsePreview
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraDataNft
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class DltRepository(
    private val dao: DltDao,
    private val appContext: Context
) {

    private val json = Json { ignoreUnknownKeys = true }

    val validatorsFlow: Flow<List<ValidatorNode>> = dao.observeValidators().map { list ->
        list.map { it.toDomain() }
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

    suspend fun ensureInitialized() = withContext(Dispatchers.Default) {
        val existingBlocks = dao.getBlocksAscOnce()
        val existingNodes = dao.getValidatorsOnce()
        if (existingBlocks.isNotEmpty() && existingNodes.isNotEmpty()) return@withContext
        seedInitialChain()
    }

    suspend fun resetAndReseedChain() = withContext(Dispatchers.Default) {
        dao.clearNfts()
        dao.clearEscrows()
        dao.clearMarketplaceItems()
        dao.clearRecords()
        dao.clearBlocks()
        dao.clearValidators()
        seedInitialChain()
    }

    private suspend fun seedInitialChain() {
        val specs = listOf(
            Triple("node_alpha", "Node-Alpha", "Primary Gossip Proposer") to PqcSignatureAlgorithm.ML_DSA_65,
            Triple("node_beta", "Node-Beta", "Virtual Voting Witness") to PqcSignatureAlgorithm.ML_DSA_65,
            Triple("node_gamma", "Node-Gamma", "Escrow Arbitrator") to PqcSignatureAlgorithm.ML_DSA_87,
            Triple("node_delta", "Node-Delta", "Hash-Sig Edge Relay") to PqcSignatureAlgorithm.SLH_DSA_128F
        )

        val nodes = specs.map { (meta, algo) ->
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
                kemFingerprint = kemKp.fingerprintSha3
            )
        }
        dao.insertValidators(nodes.map { it.toEntity() })

        val now = System.currentTimeMillis()
        val alpha = nodes[0]
        val beta = nodes[1]
        val gamma = nodes[2]

        val genesisRecord = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.KEY_ATTESTATION,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "DTRA-DLT Quantum DAG Charter ($COPYRIGHT_SAFETH_MINISTRIES)",
            payload = "DAG-style consensus + SAFETH Cash (0.0.1464649) + Tracking & Positive-Feedback PGP Escrow initialized. $COPYRIGHT_SAFETH_MINISTRIES.",
            rowCount = 1,
            dataBytes = 128L,
            contributionCredits = 0L,
            sanitizedColumns = "protocol, pqc_suite, bft_quorum, escrow_htlc, copyright",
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
        )

        val (ebayName, ebayCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.EBAY)
        val ebayPreview = CsvDataProcessor.parseCsv(ebayName, ebayCsv, DataSourcePlatform.EBAY).getOrThrow()
        val ebayRec = DltConsensusEngine.createCsvContributionRecord(
            preview = ebayPreview,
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
        val temuRec = DltConsensusEngine.createCsvContributionRecord(
            preview = temuPreview,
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

        dao.insertBlock(genesisBlock.toEntity())
        dao.insertBlock(round2Block.toEntity())
        dao.insertBlock(round3Block.toEntity())
        dao.insertRecords((genesisBlock.records + round2Block.records + round3Block.records).map { it.toEntity() })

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

        val seededNfts = listOf(
            DtraDataNft(
                tokenId = "DTRA-PROD-0001",
                serialNumber = 1L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "4K OLED Smart TV 55\"",
                ownerAddress = "dtra-pq1${beta.sigFingerprint.take(14)}",
                merkleRootSha3 = tvArt.sha3Digest,
                rowCount = 1,
                dataBytes = tvArt.byteSize,
                pqcSignaturePrefix = "${beta.sigAlgorithm.displayName}:${tvArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 50_000L,
                isImageNft = true,
                imagePath = tvArt.internalPath,
                imageSha3 = tvArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.TVS.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ),
            DtraDataNft(
                tokenId = "DTRA-PROD-0002",
                serialNumber = 2L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "Retro Console & Collector Games",
                ownerAddress = "dtra-pq1${gamma.sigFingerprint.take(14)}",
                merkleRootSha3 = gamesArt.sha3Digest,
                rowCount = 1,
                dataBytes = gamesArt.byteSize,
                pqcSignaturePrefix = "${gamma.sigAlgorithm.displayName}:${gamesArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 40_000L,
                isImageNft = true,
                imagePath = gamesArt.internalPath,
                imageSha3 = gamesArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.GAMES.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ),
            DtraDataNft(
                tokenId = "DTRA-PROD-0003",
                serialNumber = 3L,
                dappOrigin = "dtra.market.safeth",
                platform = DataSourcePlatform.SYSTEM,
                title = "Applied Cryptography Hardcover Book",
                ownerAddress = "dtra-pq1${nodes[3].sigFingerprint.take(14)}",
                merkleRootSha3 = bookArt.sha3Digest,
                rowCount = 1,
                dataBytes = bookArt.byteSize,
                pqcSignaturePrefix = "${nodes[3].sigAlgorithm.displayName}:${bookArt.sha3Digest.take(16)}...",
                mintedAtMillis = now - 30_000L,
                isImageNft = true,
                imagePath = bookArt.internalPath,
                imageSha3 = bookArt.sha3Digest,
                screenshotProtected = true,
                productCategory = ProductCategory.BOOKS.displayName,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            )
        )
        dao.insertNfts(seededNfts.map { it.toEntity() })

        val seededListings = listOf(
            MarketplaceItemEntity(
                id = "mkt_prod_tv",
                title = "4K OLED Smart TV 55\"",
                description = "55-inch 4K OLED HDR Smart TV bundled with screenshot-protected Product Image NFT.",
                category = ProductCategory.TVS.displayName,
                priceMicroSafeth = 4_500L,
                sellerName = "SafethStore-Beta",
                sellerAddress = "dtra-pq1${beta.sigFingerprint.take(14)}",
                sellerPgpKeyId = "0xB74E1192A08C33D1",
                nftTokenId = "DTRA-PROD-0001",
                nftImagePath = tvArt.internalPath,
                nftImageSha3 = tvArt.sha3Digest,
                nftSignaturePrefix = seededNfts[0].pqcSignaturePrefix,
                status = ListingStatus.AVAILABLE.name,
                createdAtMillis = now - 40_000L,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ),
            MarketplaceItemEntity(
                id = "mkt_prod_games",
                title = "Retro Console & Collector Games",
                description = "Dual-controller console + boxed games; includes screenshot-protected Product Image NFT.",
                category = ProductCategory.GAMES.displayName,
                priceMicroSafeth = 2_400L,
                sellerName = "CryptoForge-Gamma",
                sellerAddress = "dtra-pq1${gamma.sigFingerprint.take(14)}",
                sellerPgpKeyId = "0xC91A5502E4F812B9",
                nftTokenId = "DTRA-PROD-0002",
                nftImagePath = gamesArt.internalPath,
                nftImageSha3 = gamesArt.sha3Digest,
                nftSignaturePrefix = seededNfts[1].pqcSignaturePrefix,
                status = ListingStatus.AVAILABLE.name,
                createdAtMillis = now - 30_000L,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            ),
            MarketplaceItemEntity(
                id = "mkt_prod_book",
                title = "Applied Cryptography Hardcover Book",
                description = "Hardcover cryptography reference book + screenshot-protected Product Image NFT proof.",
                category = ProductCategory.BOOKS.displayName,
                priceMicroSafeth = 1_200L,
                sellerName = "EdgeRelay-Delta",
                sellerAddress = "dtra-pq1${nodes[3].sigFingerprint.take(14)}",
                sellerPgpKeyId = "0xD308F22177BA410E",
                nftTokenId = "DTRA-PROD-0003",
                nftImagePath = bookArt.internalPath,
                nftImageSha3 = bookArt.sha3Digest,
                nftSignaturePrefix = seededNfts[2].pqcSignaturePrefix,
                status = ListingStatus.AVAILABLE.name,
                createdAtMillis = now - 20_000L,
                copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
            )
        )
        dao.insertMarketplaceItems(seededListings)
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
        signerNodeId: String
    ): Result<Triple<MarketplaceItem, DtraDataNft, LedgerBlock?>> = withContext(Dispatchers.Default) {
        dao.upsertNft(mintedNft.toEntity())
        val item = MarketplaceItem(
            id = "mkt_${UUID.randomUUID().toString().take(8)}",
            title = title.trim(),
            description = description.trim(),
            category = category.trim().ifBlank { "General" },
            priceMicroSafeth = priceMicroSafeth,
            sellerName = sellerName.trim(),
            sellerAddress = sellerAddress.trim(),
            sellerPgpKeyId = sellerPgpKeyId,
            nftTokenId = mintedNft.tokenId,
            nftImagePath = sealedImage.internalPath,
            nftImageSha3 = sealedImage.sha3Digest,
            nftSignaturePrefix = mintedNft.pqcSignaturePrefix,
            status = ListingStatus.AVAILABLE,
            createdAtMillis = System.currentTimeMillis()
        )
        dao.upsertMarketplaceItem(item.toEntity())

        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
        val nftRec = DltConsensusEngine.createNftMintRecord(mintedNft, signer)
        val listingRec = DltConsensusEngine.createMarketListingRecord(item, signer)
        val sealedBlock = settleInstantRecords(listOf(nftRec, listingRec), signer, nodes)
        Result.success(Triple(item, mintedNft, sealedBlock))
    }

    suspend fun buyItemWithEscrow(
        item: MarketplaceItem,
        buyerAddress: String,
        buyerPgpKey: PgpStyleKeyPair,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()
        val arbitrator = nodes.firstOrNull { it.id == "node_gamma" } ?: nodes.last()
        val (preimage, hashLock) = PgpEscrowEngine.generateHtlcSecretPair()
        val escrowId = "esc_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()

        val lockRecord = DltConsensusEngine.createEscrowLockRecord(
            escrowId = escrowId,
            itemTitle = item.title,
            microSafethAmount = item.priceMicroSafeth,
            buyerPgpKeyId = buyerPgpKey.keyId,
            sellerPgpKeyId = item.sellerPgpKeyId,
            htlcHashLockSha3 = hashLock,
            signerNode = signer,
            timestampMillis = now
        )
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
            updatedAtMillis = now
        )
        dao.upsertEscrow(escrow.toEntity())
        dao.upsertMarketplaceItem(item.copy(status = ListingStatus.IN_ESCROW).toEntity())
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
        val now = System.currentTimeMillis()
        dao.upsertEscrow(
            entity.copy(
                status = if (isDelivered) EscrowStatus.DELIVERED_AWAITING_PGP.name else EscrowStatus.FUNDED_LOCKED.name,
                trackingCarrier = carrier.trim(),
                trackingNumber = trackingNumber.trim(),
                trackingStatus = if (isDelivered) "DELIVERED" else "IN_TRANSIT",
                deliveredAtMillis = if (isDelivered) now else 0L,
                updatedAtMillis = now
            )
        )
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

    suspend fun approveAndReleaseEscrowWithPgp(
        escrowId: String,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val entity = dao.getEscrowById(escrowId)
            ?: return@withContext Result.failure(IllegalArgumentException("Escrow $escrowId not found"))
        val escrow = entity.toDomain()
        val buyerKey = PgpStyleKeyPair(
            keyId = escrow.buyerPgpKeyId,
            userLabel = escrow.buyerAddress,
            fingerprintSha3 = QuantumCryptoEngine.sha3_256Hex(escrow.buyerPgpPublicKeyBase64),
            publicKeyBase64 = escrow.buyerPgpPublicKeyBase64,
            privateKeyBase64 = escrow.buyerPgpPrivateKeyBase64,
            armoredPublicKey = escrow.buyerArmoredPublicKey
        )
        val armoredApproval = PgpEscrowEngine.signEscrowApproval(
            buyerKey = buyerKey,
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

        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId } ?: nodes.first()

        // Automatically transfer the bundled Image NFT to buyer upon PGP escrow approval
        val nftEntity = dao.getNftById(escrow.nftTokenId)
        val transferRecords = mutableListOf<LedgerRecord>()
        if (nftEntity != null) {
            val txMsg = "DTRA-NFT-XFER|${nftEntity.tokenId}|${nftEntity.ownerAddress}->${escrow.buyerAddress}|${System.currentTimeMillis()}".toByteArray(Charsets.UTF_8)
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
                    signerNode = signer
                )
            )
        }

        val releaseRecord = DltConsensusEngine.createEscrowReleaseRecord(
            escrowId = escrow.id,
            itemTitle = escrow.itemTitle,
            microSafethAmount = escrow.amountMicroSafeth,
            buyerPgpKeyId = escrow.buyerPgpKeyId,
            htlcPreimage = escrow.htlcPreimage,
            armoredApprovalSha3 = QuantumCryptoEngine.sha3_256Hex(armoredApproval),
            signerNode = signer
        )
        val sealedBlock = settleInstantRecords(listOf(releaseRecord) + transferRecords, signer, nodes)
        val updated = escrow.copy(
            status = EscrowStatus.RELEASED_SETTLED,
            buyerArmoredApproval = armoredApproval,
            settlementBlockIndex = sealedBlock?.index,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertEscrow(updated.toEntity())
        dao.getMarketplaceItemById(escrow.itemId)?.let { itemEntity ->
            dao.upsertMarketplaceItem(itemEntity.copy(status = ListingStatus.SOLD.name))
        }
        Result.success(updated to sealedBlock)
    }

    suspend fun refundEscrow(
        escrowId: String,
        signerNodeId: String
    ): Result<Pair<EscrowTransaction, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val entity = dao.getEscrowById(escrowId)
            ?: return@withContext Result.failure(IllegalArgumentException("Escrow $escrowId not found"))
        val escrow = entity.toDomain()
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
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
            dao.upsertMarketplaceItem(itemEntity.copy(status = ListingStatus.AVAILABLE.name))
        }
        Result.success(updated to sealedBlock)
    }

    suspend fun submitAndSettleCsvInstant(
        preview: CsvParsePreview,
        signerNodeId: String
    ): Result<Pair<LedgerRecord, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId }
            ?: return@withContext Result.failure(IllegalArgumentException("Signer node not found"))

        val record = DltConsensusEngine.createCsvContributionRecord(
            preview = preview,
            signerNode = signer
        )
        val sealedBlock = settleInstantRecord(record, signer, nodes)
        Result.success(record to sealedBlock)
    }

    suspend fun submitAndSettleMicropaymentInstant(
        recipientAddress: String,
        microSafethAmount: Long,
        memo: String,
        signerNodeId: String
    ): Result<Pair<LedgerRecord, LedgerBlock?>> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId }
            ?: return@withContext Result.failure(IllegalArgumentException("Signer node not found"))

        val record = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = recipientAddress.trim(),
            microSafethAmount = microSafethAmount,
            memo = memo.trim(),
            signerNode = signer
        )
        val sealedBlock = settleInstantRecord(record, signer, nodes)
        Result.success(record to sealedBlock)
    }

    private suspend fun settleInstantRecord(
        record: LedgerRecord,
        signer: ValidatorNode,
        nodes: List<ValidatorNode>
    ): LedgerBlock? = settleInstantRecords(listOf(record), signer, nodes)

    private suspend fun settleInstantRecords(
        records: List<LedgerRecord>,
        signer: ValidatorNode,
        nodes: List<ValidatorNode>
    ): LedgerBlock? {
        val onlineNodes = nodes.filter { it.isOnline }
        if (onlineNodes.size < DltConsensusEngine.BFT_MIN_QUORUM) {
            dao.insertRecords(records.map { it.toEntity() })
            return null
        }

        val lastBlock = dao.getBlocksAscOnce().maxByOrNull { it.index } ?: return null
        val proposer = if (signer.isOnline) signer else onlineNodes.first()
        val peerGossip = onlineNodes.firstOrNull { it.id != proposer.id } ?: proposer
        val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
            "${lastBlock.merkleRoot}|${peerGossip.sigFingerprint}|${lastBlock.index + 1}"
        )

        val sealed = DltConsensusEngine.sealConsensusRound(
            nextIndex = lastBlock.index + 1,
            previousHash = lastBlock.blockHash,
            otherParentHash = otherParentHash,
            pendingRecords = records,
            proposer = proposer,
            allNodes = nodes
        ).getOrNull() ?: run {
            dao.insertRecords(records.map { it.toEntity() })
            return null
        }

        dao.insertBlock(sealed.toEntity())
        dao.insertRecords(sealed.records.map { it.toEntity() })
        return sealed
    }

    suspend fun sealPendingRound(proposerNodeId: String? = null): Result<LedgerBlock> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val blocks = dao.getBlocksAscOnce()
        val pending = dao.getPendingRecordsOnce().map { it.toDomain() }

        val lastBlock = blocks.maxByOrNull { it.index }
            ?: return@withContext Result.failure(IllegalStateException("Genesis round missing"))
        val proposer = nodes.find { it.id == proposerNodeId && it.isOnline }
            ?: nodes.firstOrNull { it.isOnline }
            ?: return@withContext Result.failure(IllegalStateException("No online validator available to propose round"))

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
            allNodes = nodes
        )
        sealedResult.onSuccess { blk ->
            dao.insertBlock(blk.toEntity())
            dao.insertRecords(blk.records.map { it.toEntity() })
        }
        sealedResult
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
        updated.toDomain()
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

    private fun ValidatorEntity.toDomain(): ValidatorNode = ValidatorNode(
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
        kemFingerprint = kemFingerprint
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
        kemFingerprint = kemFingerprint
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
        isTampered = originalPayload != null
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
        merkleIndex = merkleIndex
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
        isAnonymous = isAnonymous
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
        feedbackLeftAtMillis = feedbackLeftAtMillis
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
}
