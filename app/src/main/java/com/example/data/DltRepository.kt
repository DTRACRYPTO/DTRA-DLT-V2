package com.example.data

import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CsvParsePreview
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.QuorumVote
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class DltRepository(private val dao: DltDao) {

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

    suspend fun ensureInitialized() = withContext(Dispatchers.Default) {
        val existingBlocks = dao.getBlocksAscOnce()
        val existingNodes = dao.getValidatorsOnce()
        if (existingBlocks.isNotEmpty() && existingNodes.isNotEmpty()) return@withContext
        seedInitialChain()
    }

    suspend fun resetAndReseedChain() = withContext(Dispatchers.Default) {
        dao.clearRecords()
        dao.clearBlocks()
        dao.clearValidators()
        seedInitialChain()
    }

    private suspend fun seedInitialChain() {
        val specs = listOf(
            Triple("node_alpha", "Node-Alpha", "Primary Gossip Proposer") to PqcSignatureAlgorithm.ML_DSA_65,
            Triple("node_beta", "Node-Beta", "Virtual Voting Witness") to PqcSignatureAlgorithm.ML_DSA_65,
            Triple("node_gamma", "Node-Gamma", "Buyer Bundle Sealer") to PqcSignatureAlgorithm.ML_DSA_87,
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
            subject = "DTRA-DLT Quantum DAG Charter",
            payload = "Hedera-style DAG consensus initialized with ML-DSA (FIPS 204), ML-KEM-768 (FIPS 203), SLH-DSA (FIPS 205), SHA3-256.",
            rowCount = 1,
            dataBytes = 128L,
            contributionCredits = 0L,
            sanitizedColumns = "protocol, pqc_suite, bft_quorum",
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
    }

    suspend fun submitCsvContribution(
        preview: CsvParsePreview,
        signerNodeId: String
    ): Result<LedgerRecord> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId }
            ?: return@withContext Result.failure(IllegalArgumentException("Signer node not found"))

        val record = DltConsensusEngine.createCsvContributionRecord(
            preview = preview,
            signerNode = signer
        )
        dao.insertRecord(record.toEntity())
        Result.success(record)
    }

    suspend fun submitSafethTransfer(
        recipientAddress: String,
        microSafethAmount: Long,
        memo: String,
        signerNodeId: String
    ): Result<LedgerRecord> = withContext(Dispatchers.Default) {
        val nodes = dao.getValidatorsOnce().map { it.toDomain() }
        val signer = nodes.find { it.id == signerNodeId }
            ?: return@withContext Result.failure(IllegalArgumentException("Signer node not found"))

        val record = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = recipientAddress.trim(),
            microSafethAmount = microSafethAmount,
            memo = memo.trim(),
            signerNode = signer
        )
        dao.insertRecord(record.toEntity())
        Result.success(record)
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
        val onlineNodes = nodes.filter { it.isOnline }
        if (onlineNodes.size < DltConsensusEngine.BFT_MIN_QUORUM) {
            dao.insertRecord(record.toEntity())
            return@withContext Result.success(record to null)
        }

        val lastBlock = dao.getBlocksAscOnce().maxByOrNull { it.index }
            ?: return@withContext Result.failure(IllegalStateException("Genesis round missing"))
        val proposer = if (signer.isOnline) signer else onlineNodes.first()
        val peerGossip = onlineNodes.firstOrNull { it.id != proposer.id } ?: proposer
        val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
            "${lastBlock.merkleRoot}|${peerGossip.sigFingerprint}|${lastBlock.index + 1}"
        )

        val sealed = DltConsensusEngine.sealConsensusRound(
            nextIndex = lastBlock.index + 1,
            previousHash = lastBlock.blockHash,
            otherParentHash = otherParentHash,
            pendingRecords = listOf(record),
            proposer = proposer,
            allNodes = nodes
        )
        sealed.fold(
            onSuccess = { blk ->
                dao.insertBlock(blk.toEntity())
                dao.insertRecords(blk.records.map { it.toEntity() })
                Result.success(blk.records.first() to blk)
            },
            onFailure = { err -> Result.failure(err) }
        )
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
        val onlineNodes = nodes.filter { it.isOnline }
        if (onlineNodes.size < DltConsensusEngine.BFT_MIN_QUORUM) {
            dao.insertRecord(record.toEntity())
            return@withContext Result.success(record to null)
        }

        val lastBlock = dao.getBlocksAscOnce().maxByOrNull { it.index }
            ?: return@withContext Result.failure(IllegalStateException("Genesis round missing"))
        val proposer = if (signer.isOnline) signer else onlineNodes.first()
        val peerGossip = onlineNodes.firstOrNull { it.id != proposer.id } ?: proposer
        val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
            "${lastBlock.merkleRoot}|${peerGossip.sigFingerprint}|${lastBlock.index + 1}"
        )

        val sealed = DltConsensusEngine.sealConsensusRound(
            nextIndex = lastBlock.index + 1,
            previousHash = lastBlock.blockHash,
            otherParentHash = otherParentHash,
            pendingRecords = listOf(record),
            proposer = proposer,
            allNodes = nodes
        )
        sealed.fold(
            onSuccess = { blk ->
                dao.insertBlock(blk.toEntity())
                dao.insertRecords(blk.records.map { it.toEntity() })
                Result.success(blk.records.first() to blk)
            },
            onFailure = { err -> Result.failure(err) }
        )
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

        val peerGossipNode = nodes.firstOrNull { it.isOnline && it.id != proposer.id } ?: proposer
        val otherParentHash = QuantumCryptoEngine.sha3_256Hex(
            "${lastBlock.merkleRoot}|${peerGossipNode.sigFingerprint}|${lastBlock.index + 1}"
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
}
