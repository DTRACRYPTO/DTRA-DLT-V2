package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.BenchmarkResult
import com.example.crypto.ImageNftVault
import com.example.crypto.MerkleProof
import com.example.crypto.MerkleTree
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.SealedNftImage
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.dlt.AdaptiveContractState
import com.example.dlt.BuyerDatasetPackage
import com.example.dlt.BuyerEncryptedBundleResult
import com.example.dlt.ChainAuditReport
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.CsvParsePreview
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraDataNft
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.HederaSmartContractEngine
import com.example.dlt.KemHandshakeResult
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.MarketplaceItem
import com.example.dlt.ValidatorNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class DltUiState(
    val isInitializing: Boolean = true,
    val validators: List<ValidatorNode> = emptyList(),
    val blocks: List<LedgerBlock> = emptyList(),
    val pendingRecords: List<LedgerRecord> = emptyList(),
    val selectedPlatform: DataSourcePlatform = DataSourcePlatform.AMAZON,
    val selectedSignerNodeId: String = "node_alpha",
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
    val activeMerkleVerification: Pair<LedgerRecord, MerkleProof>? = null
) {
    val totalDataCredits: Long
        get() = blocks.sumOf { it.totalContributionCredits } +
            pendingRecords.filter { it.recordType == com.example.dlt.RecordType.CSV_CONTRIBUTION }
                .sumOf { it.contributionCredits }

    val totalSafethTransferredOut: Long
        get() = (blocks.flatMap { it.records } + pendingRecords)
            .filter { it.recordType == com.example.dlt.RecordType.SAFETH_TRANSFER }
            .sumOf { it.contributionCredits }

    val lockedInEscrowMicro: Long
        get() = escrows.filter {
            it.status == EscrowStatus.FUNDED_LOCKED ||
                it.status == EscrowStatus.DELIVERED_AWAITING_PGP ||
                it.status == EscrowStatus.DISPUTED
        }.sumOf { it.amountMicroSafeth }

    val releasedEscrowSpentMicro: Long
        get() = escrows.filter { it.status == EscrowStatus.RELEASED_SETTLED }
            .sumOf { it.amountMicroSafeth }

    val availableSafethMicro: Long
        get() = (totalDataCredits - totalSafethTransferredOut - lockedInEscrowMicro - releasedEscrowSpentMicro)
            .coerceAtLeast(0L)

    val walletAddress: String
        get() {
            val fp = validators.firstOrNull { it.id == selectedSignerNodeId }?.sigFingerprint
                ?: validators.firstOrNull()?.sigFingerprint ?: "alpha8842f19a"
            return "dtra-pq1${fp.take(14)}"
        }

    val totalRowsContributed: Int
        get() = blocks.sumOf { it.totalRows } + pendingRecords.sumOf { it.rowCount }

    val totalBytesContributed: Long
        get() = blocks.sumOf { it.totalDataBytes } + pendingRecords.sumOf { it.dataBytes }

    val onlineValidatorCount: Int
        get() = validators.count { it.isOnline }
}

class DltViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DltRepository(DltDatabase.getInstance(application).dltDao(), application)
    private val contractEngine = HederaSmartContractEngine()

    private val _uiState = MutableStateFlow(
        DltUiState(contractState = contractEngine.currentState())
    )
    val uiState: StateFlow<DltUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val initialPgp = withContext(Dispatchers.Default) {
                PgpEscrowEngine.generatePgpStyleKeyPair("DTRA-Buyer-Vault")
            }
            _uiState.update { it.copy(userPgpKey = initialPgp) }
            repository.ensureInitialized()
            val chainFlow = combine(
                repository.validatorsFlow,
                repository.blocksFlow,
                repository.pendingRecordsFlow,
                ::Triple
            )
            val marketFlow = combine(
                repository.marketplaceItemsFlow,
                repository.escrowsFlow,
                repository.nftsFlow,
                ::Triple
            )
            combine(chainFlow, marketFlow) { (validators, blocks, pending), (items, escrows, nfts) ->
                val audit = if (blocks.isNotEmpty() && validators.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        DltConsensusEngine.auditChain(blocks, validators)
                    }
                } else null
                val buyerPkgs = withContext(Dispatchers.Default) {
                    DltConsensusEngine.buildBuyerPackages(blocks)
                }
                val syncedContract = contractEngine.syncPersistedNfts(nfts)
                _uiState.update { curr ->
                    val signerValid = validators.any { it.id == curr.selectedSignerNodeId }
                    curr.copy(
                        isInitializing = false,
                        validators = validators,
                        blocks = blocks,
                        pendingRecords = pending,
                        marketplaceItems = items,
                        escrows = escrows,
                        contractState = syncedContract,
                        buyerPackages = buyerPkgs,
                        auditReport = audit,
                        selectedSignerNodeId = if (signerValid) curr.selectedSignerNodeId
                        else validators.firstOrNull()?.id ?: "node_alpha"
                    )
                }
            }.collect { }
        }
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
        val preview = _uiState.value.csvPreview ?: return
        val signerId = _uiState.value.selectedSignerNodeId
        val signerNode = _uiState.value.validators.find { it.id == signerId } ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val t0 = System.nanoTime()
            val result = repository.submitAndSettleCsvInstant(preview, signerId)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            result.onSuccess { (record, sealedBlock) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = ContractCallKind.VALID_CSV_SETTLEMENT,
                        caller = signerNode,
                        samplePayloadSha3 = record.payloadSha3
                    )
                }
                val msg = if (sealedBlock != null) {
                    "Instant finality in ${"%.1f".format(elapsedMs)} ms (Round #${sealedBlock.consensusRound}) • +${com.example.dlt.formatSafeth(record.contributionCredits)}"
                } else {
                    "Quorum <3/4: Signed with ${record.pqcAlgorithm.displayName} & queued in mempool."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        csvPreview = null,
                        contractState = updatedContract,
                        statusMessage = msg
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = err.message ?: "Submission failed.")
                }
            }
        }
    }

    fun submitSafethTransfer(recipientAddress: String, amountSafethText: String, memo: String) {
        val state = _uiState.value
        val parsedAmount = amountSafethText.toDoubleOrNull()
        if (recipientAddress.isBlank() || parsedAmount == null || parsedAmount <= 0.0) {
            _uiState.update { it.copy(statusMessage = "Enter a valid recipient address and SAFETH amount.") }
            return
        }
        val microAmount = kotlin.math.round(parsedAmount * 1000.0).toLong().coerceAtLeast(1L)
        if (microAmount > state.availableSafethMicro) {
            _uiState.update {
                it.copy(statusMessage = "Insufficient SAFETH balance (${com.example.dlt.formatSafeth(state.availableSafethMicro)} available).")
            }
            return
        }
        val signerId = state.selectedSignerNodeId
        val signerNode = state.validators.find { it.id == signerId } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val t0 = System.nanoTime()
            val result = repository.submitAndSettleMicropaymentInstant(
                recipientAddress = recipientAddress,
                microSafethAmount = microAmount,
                memo = memo.ifBlank { "Instant SAFETH micropayment" },
                signerNodeId = signerId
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
                val msg = if (sealedBlock != null) {
                    "Instant micropayment settled in ${"%.1f".format(elapsedMs)} ms (Round #${sealedBlock.consensusRound}): ${com.example.dlt.formatSafeth(microAmount)}"
                } else {
                    "Quorum <3/4: Queued ${com.example.dlt.formatSafeth(microAmount)} micropayment in mempool."
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        statusMessage = msg
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = err.message ?: "Transfer failed.")
                }
            }
        }
    }

    fun regenerateUserPgpKey() {
        viewModelScope.launch(Dispatchers.Default) {
            val newKey = PgpEscrowEngine.generatePgpStyleKeyPair("DTRA-Buyer-Vault")
            _uiState.update {
                it.copy(
                    userPgpKey = newKey,
                    statusMessage = "Generated new PGP-style armored key ${newKey.keyId}."
                )
            }
        }
    }

    fun sealCapturedItemPhoto(sourceFile: File) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBusy = true) }
            val keyHint = "item_nft_${UUID.randomUUID().toString().take(8)}"
            val res = ImageNftVault.sealCapturedImageToVault(getApplication(), sourceFile, keyHint)
            res.onSuccess { sealed ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = sealed,
                        statusMessage = "Item photo sealed in private vault (SHA3: ${sealed.sha3Digest.take(12)}...) — ready to auto-mint Image NFT."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = err.message ?: "Failed to process item photo.")
                }
            }
        }
    }

    fun clearCapturedItemPhoto() {
        _uiState.update { it.copy(capturedItemImage = null) }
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
                        dappOrigin = "dtra.market.dapp",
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
                        screenshotProtected = true
                    )
                )
            }
        }
    }

    fun dismissProtectedNft() {
        _uiState.update { it.copy(activeProtectedNft = null) }
    }

    fun createMarketplaceListing(title: String, description: String, category: String, priceText: String) {
        val state = _uiState.value
        val sealedImg = state.capturedItemImage
        if (sealedImg == null) {
            _uiState.update { it.copy(statusMessage = "Please take a picture of the item first to auto-mint its Image NFT.") }
            return
        }
        val priceDouble = priceText.toDoubleOrNull()
        if (title.isBlank() || priceDouble == null || priceDouble <= 0.0) {
            _uiState.update { it.copy(statusMessage = "Enter a valid item title and SAFETH price.") }
            return
        }
        val microPrice = kotlin.math.round(priceDouble * 1000.0).toLong().coerceAtLeast(1L)
        val pgpKeyId = state.userPgpKey?.keyId ?: "0xDTRA000000000001"
        val signerId = state.selectedSignerNodeId
        val signerNode = state.validators.find { it.id == signerId } ?: state.validators.firstOrNull() ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val (updatedContract, mintedNft) = withContext(Dispatchers.Default) {
                contractEngine.mintItemImageNft(
                    itemTitle = title,
                    ownerAddress = state.walletAddress,
                    imagePath = sealedImg.internalPath,
                    imageSha3 = sealedImg.sha3Digest,
                    imageBytes = sealedImg.byteSize,
                    issuer = signerNode
                )
            }
            val res = repository.createMarketplaceListingWithImageNft(
                title = title,
                description = description.ifBlank { "Verified item settled via DTRA-DLT HTLC Escrow with screenshot-protected Image NFT." },
                category = category,
                priceMicroSafeth = microPrice,
                sellerName = "You (${state.walletAddress.take(12)})",
                sellerAddress = state.walletAddress,
                sellerPgpKeyId = pgpKeyId,
                sealedImage = sealedImg,
                mintedNft = mintedNft,
                signerNodeId = signerId
            )
            res.onSuccess { (item, nft, blk) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        capturedItemImage = null,
                        contractState = updatedContract,
                        statusMessage = if (blk != null) {
                            "Listed '${item.title}' & minted Image NFT ${nft.tokenId} on Round #${blk.consensusRound}."
                        } else {
                            "Listed '${item.title}' & minted Image NFT ${nft.tokenId}."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun buyWithBitcoinStyleEscrow(item: MarketplaceItem) {
        val state = _uiState.value
        if (item.priceMicroSafeth > state.availableSafethMicro) {
            _uiState.update {
                it.copy(statusMessage = "Insufficient SAFETH (${com.example.dlt.formatSafeth(state.availableSafethMicro)} available). Upload CSV data to earn more.")
            }
            return
        }
        val pgpKey = state.userPgpKey ?: return
        val signerId = state.selectedSignerNodeId
        val signerNode = state.validators.find { it.id == signerId } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val t0 = System.nanoTime()
            val res = repository.buyItemWithEscrow(
                item = item,
                buyerAddress = state.walletAddress,
                buyerPgpKey = pgpKey,
                signerNodeId = signerId
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            res.onSuccess { (escrow, blk) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = ContractCallKind.VALID_CSV_SETTLEMENT,
                        caller = signerNode,
                        samplePayloadSha3 = escrow.htlcHashLockSha3
                    )
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        statusMessage = if (blk != null) {
                            "Escrow ${escrow.id} locked in ${"%.1f".format(elapsedMs)} ms (HTLC + PGP ${pgpKey.keyId})."
                        } else {
                            "Escrow ${escrow.id} locked and queued."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun markEscrowDelivered(escrowId: String) {
        viewModelScope.launch {
            repository.markEscrowDelivered(escrowId)
            _uiState.update {
                it.copy(statusMessage = "Seller marked item delivered — ready for Buyer PGP key approval.")
            }
        }
    }

    fun approveAndReleaseEscrowWithPgp(escrowId: String) {
        val state = _uiState.value
        val signerId = state.selectedSignerNodeId
        val signerNode = state.validators.find { it.id == signerId } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val t0 = System.nanoTime()
            val res = repository.approveAndReleaseEscrowWithPgp(escrowId, signerId)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            res.onSuccess { (escrow, blk) ->
                val updatedContract = withContext(Dispatchers.Default) {
                    contractEngine.executeContractCall(
                        kind = ContractCallKind.VALID_CSV_SETTLEMENT,
                        caller = signerNode,
                        samplePayloadSha3 = escrow.htlcHashLockSha3
                    )
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        contractState = updatedContract,
                        statusMessage = if (blk != null) {
                            "PGP key ${escrow.buyerPgpKeyId} verified! Released ${com.example.dlt.formatSafeth(escrow.amountMicroSafeth)} & transferred Image NFT ${escrow.nftTokenId}."
                        } else {
                            "PGP approval verified & queued for release."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun refundEscrow(escrowId: String) {
        val signerId = _uiState.value.selectedSignerNodeId
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = repository.refundEscrow(escrowId, signerId)
            res.onSuccess { (escrow, _) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Escrow ${escrow.id} refunded ${com.example.dlt.formatSafeth(escrow.amountMicroSafeth)} to Buyer."
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, statusMessage = err.message) }
            }
        }
    }

    fun sealPendingRound() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val res = repository.sealPendingRound(_uiState.value.selectedSignerNodeId)
            res.onSuccess { blk ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Sealed DAG Round #${blk.consensusRound} (${blk.quorumVotes.size}/4 BFT votes, ML-KEM-768 synced)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, statusMessage = err.message ?: "Consensus round failed.")
                }
            }
        }
    }

    fun toggleNodeOnline(nodeId: String) {
        viewModelScope.launch {
            repository.toggleNodeOnline(nodeId)
        }
    }

    fun rotateNodeKemKey(nodeId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val updated = repository.rotateNodeKemKey(nodeId)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = updated?.let { n ->
                        "Rotated ML-KEM-768 transport key for ${n.name} (${n.kemFingerprint.take(12)}...)."
                    }
                )
            }
        }
    }

    fun runKemHandshakeTest(sender: ValidatorNode, receiver: ValidatorNode) {
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isBusy = true) }
            val res = DltConsensusEngine.performKemHandshakeTest(sender, receiver)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    kemHandshakeResult = res,
                    statusMessage = "ML-KEM-768 gossip tunnel ${sender.name} -> ${receiver.name} verified in ${"%.2f".format(res.durationMs)} ms."
                )
            }
        }
    }

    fun encryptBuyerPackage(pkg: BuyerDatasetPackage) {
        val state = _uiState.value
        val buyerKeyHolder = state.validators.firstOrNull { it.isOnline } ?: state.validators.firstOrNull() ?: return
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

    fun executeSmartContractCall(kind: ContractCallKind) {
        val state = _uiState.value
        val caller = state.validators.firstOrNull { it.isOnline } ?: state.validators.firstOrNull() ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val updated = contractEngine.executeContractCall(kind, caller)
            val latest = updated.executionLog.firstOrNull()
            _uiState.update {
                it.copy(
                    contractState = updated,
                    statusMessage = if (latest?.allowed == true) {
                        "HSCS Contract call verified (${latest.gasUsed} gas)."
                    } else {
                        "Threat Blocked: ${latest?.callKind?.displayName} — defense rules adapted."
                    }
                )
            }
        }
    }

    fun issueDappProvenanceCertificate(platform: DataSourcePlatform) {
        val state = _uiState.value
        val issuer = state.validators.firstOrNull { it.isOnline } ?: state.validators.firstOrNull() ?: return
        val latestMerkle = state.blocks.firstOrNull()?.merkleRoot
            ?: QuantumCryptoEngine.sha3_256Hex("DTRA_DEFAULT_ROOT")
        val matchingPkg = state.buyerPackages.find { it.platform == platform }
        viewModelScope.launch {
            val (updated, nft) = withContext(Dispatchers.Default) {
                contractEngine.mintDatasetNftFromDapp(
                    dappOrigin = "dtra.safeth.dapp",
                    platform = platform,
                    ownerAddress = state.walletAddress,
                    merkleRootSha3 = matchingPkg?.latestMerkleRoot ?: latestMerkle,
                    rowCount = matchingPkg?.totalRows ?: 5,
                    dataBytes = matchingPkg?.totalBytes ?: 512L,
                    issuer = issuer
                )
            }
            repository.upsertNft(nft)
            _uiState.update {
                it.copy(
                    contractState = updated,
                    statusMessage = "dApp RPC minted ${nft.tokenId} (${nft.platform.displayName}) to ${nft.ownerAddress}."
                )
            }
        }
    }

    fun transferDatasetNft(tokenId: String, recipientAddress: String) {
        val state = _uiState.value
        if (recipientAddress.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Enter a valid recipient dtra-pq1... address.") }
            return
        }
        val signer = state.validators.firstOrNull { it.isOnline } ?: state.validators.firstOrNull() ?: return
        viewModelScope.launch {
            val (updated, transferred) = withContext(Dispatchers.Default) {
                contractEngine.transferDatasetNft(
                    tokenId = tokenId,
                    recipientAddress = recipientAddress,
                    signer = signer
                )
            }
            if (transferred != null) {
                repository.upsertNft(transferred)
            }
            _uiState.update {
                it.copy(
                    contractState = updated,
                    statusMessage = transferred?.let { nft ->
                        "Transferred ${nft.tokenId} to ${nft.ownerAddress} (ML-DSA verified)."
                    } ?: "NFT $tokenId not found."
                )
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
            val leaves = block.records.sortedBy { it.merkleIndex }.map { it.payloadSha3 }
            val idx = block.records.sortedBy { it.merkleIndex }.indexOfFirst { it.id == record.id }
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
        viewModelScope.launch {
            repository.injectTamperOnRecord(recordId)
            _uiState.update {
                it.copy(statusMessage = "Tampered persisted record bytes — SHA3 Merkle & ML-DSA audit alerted!")
            }
        }
    }

    fun restoreRecord(recordId: String) {
        viewModelScope.launch {
            repository.restoreRecord(recordId)
            _uiState.update {
                it.copy(statusMessage = "Restored original verified record bytes.")
            }
        }
    }

    fun resetChainToGenesis() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.resetAndReseedChain()
            _uiState.update {
                it.copy(isBusy = false, statusMessage = "Ledger reset to verified quantum-safe Genesis.")
            }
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

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx) ?: "uploaded_export.csv"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "uploaded_export.csv"
    }
}
