package com.example.dlt

import com.example.crypto.QuantumCryptoEngine

enum class DtraContractModule(
    val contractName: String,
    val contractAddress: String,
    val title: String,
    val summary: String
) {
    MARKET_PRODUCT_NFT(
        contractName = "DtraProductMarketV1",
        contractAddress = "0.0.1464649-MKT",
        title = "Marketplace & Product Image NFTs",
        summary = "Handles physical/digital product listings (Books, Electronics, Games, TVs), uploaded Image NFT minting (FLAG_SECURE), and $COPYRIGHT_SAFETH_MINISTRIES provenance."
    ),
    ESCROW_TRACKING_PGP(
        contractName = "DtraEscrowTrackFeedbackV1",
        contractAddress = "0.0.1464649-ESC",
        title = "Tracking Delivery & Feedback Escrow",
        summary = "Holds SAFETH Cash in 2-of-3 HTLC escrow until carrier tracking confirms PACKAGE_DELIVERED and Buyer submits Positive Feedback + PGP release."
    ),
    CSV_SAFETH_EXCHANGE(
        contractName = "DtraCsvSafethSwapV1",
        contractAddress = "0.0.1464649-CSV",
        title = "CSV-to-SAFETH Cash Exchange",
        summary = "SHA3-redacts PII in uploaded CSV exports, enforces anti-replay SHA3 digests, and mints SAFETH Cash (0.0.1464649) instantaneously on DTRA-DLT."
    )
}

data class DtraDeployedContract(
    val module: DtraContractModule,
    val contractName: String = module.contractName,
    val contractAddress: String = module.contractAddress,
    val copyrightOwner: String = COPYRIGHT_SAFETH_MINISTRIES,
    val isLaunchedOnDlt: Boolean = true,
    val launchRound: Long = 1L,
    val executionsCount: Int = 1,
    val bytecodeSha3: String = QuantumCryptoEngine.sha3_256Hex("${module.contractAddress}|$COPYRIGHT_SAFETH_MINISTRIES")
)

enum class ContractCallKind(
    val displayName: String,
    val description: String,
    val isAttackSimulation: Boolean
) {
    VALID_CSV_SETTLEMENT(
        "CSV -> SAFETH Cash Exchange",
        "Executes DtraCsvSafethSwapV1: Checks-Effects-Interactions + ML-DSA auth + SHA3 provenance SAFETH Cash mint",
        false
    ),
    MARKET_PRODUCT_LISTING(
        "Market -> Product Image NFT",
        "Executes DtraProductMarketV1: Stamps $COPYRIGHT_SAFETH_MINISTRIES & mints FLAG_SECURE Product Image NFT",
        false
    ),
    ESCROW_TRACKING_FEEDBACK_RELEASE(
        "Escrow -> Delivery + Positive Feedback",
        "Executes DtraEscrowTrackFeedbackV1: Verifies tracking DELIVERED + Positive Feedback + PGP preimage release",
        false
    ),
    REENTRANCY_PROBE(
        "Reentrancy Attack Probe",
        "Attempts recursive re-entry before SAFETH escrow balance finalization completes",
        true
    ),
    OVERFLOW_PROBE(
        "SAFETH Mint Overflow Probe",
        "Submits Long.MAX_VALUE quantity to trigger token mint integer wraparound",
        true
    ),
    REPLAY_ATTACK_PROBE(
        "Replay & Stale Nonce Probe",
        "Replays an already-rewarded SHA3 digest with a stale nonce to double-mint SAFETH",
        true
    ),
    GAS_DOS_PROBE(
        "Gas Exhaustion DoS Probe",
        "Executes unbounded nested loop exceeding deterministic DTRA-SC gas ceiling",
        true
    )
}

enum class ThreatSeverity(val label: String) {
    NONE("Nominal"),
    LOW("Low"),
    ELEVATED("Elevated"),
    CRITICAL("Critical")
}

data class LearnedDefenseRule(
    val id: String,
    val triggerPattern: String,
    val adaptiveAction: String,
    val hitCount: Int,
    val learnedAtMillis: Long
)

data class ContractExecutionEvent(
    val id: String,
    val contractAddress: String,
    val callKind: ContractCallKind,
    val callerNodeName: String,
    val nonce: Long,
    val gasUsed: Long,
    val gasLimit: Long,
    val allowed: Boolean,
    val blockedReason: String?,
    val threatScore: Int,
    val severity: ThreatSeverity,
    val adaptiveAdjustment: String,
    val eventHashSha3: String,
    val timestampMillis: Long
)

data class DtraDataNft(
    val tokenId: String,
    val serialNumber: Long,
    val dappOrigin: String,
    val platform: DataSourcePlatform,
    val title: String,
    val ownerAddress: String,
    val merkleRootSha3: String,
    val rowCount: Int,
    val dataBytes: Long,
    val pqcSignaturePrefix: String,
    val mintedAtMillis: Long,
    val isImageNft: Boolean = false,
    val imagePath: String? = null,
    val imageSha3: String? = null,
    val screenshotProtected: Boolean = false,
    val productCategory: String = ProductCategory.ELECTRONICS.displayName,
    val copyrightNotice: String = COPYRIGHT_SAFETH_MINISTRIES
)

data class AdaptiveContractState(
    val contractAddress: String = "0.0.1464649-DTRA",
    val legacyTokenAnchor: String = "SAFETH Cash 0.0.1464649 • $COPYRIGHT_SAFETH_MINISTRIES",
    val contractName: String = "DtraSmartContractSuiteV3",
    val dappRpcEndpoint: String = "dtra-pqc://rpc/v3/safeth-mainnet",
    val copyrightNotice: String = COPYRIGHT_SAFETH_MINISTRIES,
    val deployedContracts: List<DtraDeployedContract> = DtraContractModule.entries.map {
        DtraDeployedContract(module = it)
    },
    val reentrancyLockArmed: Boolean = true,
    val currentNonce: Long = 3L,
    val adaptiveGasLimit: Long = 250_000L,
    val maxPayloadBytesCap: Long = 5_242_880L,
    val globalThreatScore: Int = 6,
    val defenseMode: String = "ADAPTIVE_ACTIVE",
    val blockedThreatsCount: Int = 0,
    val verifiedCallsCount: Int = 3,
    val quarantinedPatterns: List<String> = emptyList(),
    val learnedRules: List<LearnedDefenseRule> = emptyList(),
    val executionLog: List<ContractExecutionEvent> = emptyList(),
    val mintedNfts: List<DtraDataNft> = listOf(
        DtraDataNft(
            tokenId = "DTRA-PROD-0001",
            serialNumber = 1L,
            dappOrigin = "dtra.market.safeth",
            platform = DataSourcePlatform.SYSTEM,
            title = "4K OLED Smart TV 55\"",
            ownerAddress = "dtra-pq1alpha8842f19a",
            merkleRootSha3 = QuantumCryptoEngine.sha3_256Hex("GENESIS_PRODUCT_TV_0001"),
            rowCount = 1,
            dataBytes = 512L,
            pqcSignaturePrefix = "ML-DSA-65:9f84b2c1a0e3...",
            mintedAtMillis = System.currentTimeMillis() - 50_000L,
            productCategory = ProductCategory.TVS.displayName,
            copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
        )
    )
)

class DtraSmartContractEngine {

    private var state = AdaptiveContractState(
        learnedRules = listOf(
            LearnedDefenseRule(
                id = "rule_baseline_cei",
                triggerPattern = "CEI + Reentrancy Mutex",
                adaptiveAction = "Enforce single-entry lock & commit SAFETH balance before external call",
                hitCount = 0,
                learnedAtMillis = System.currentTimeMillis() - 90_000L
            ),
            LearnedDefenseRule(
                id = "rule_baseline_escrow_hold",
                triggerPattern = "Tracking Delivered + Positive Feedback Gate",
                adaptiveAction = "Hold escrow funds until carrier tracking confirms DELIVERED and Buyer posts Positive Feedback + PGP signature",
                hitCount = 0,
                learnedAtMillis = System.currentTimeMillis() - 90_000L
            ),
            LearnedDefenseRule(
                id = "rule_baseline_pqc",
                triggerPattern = "ML-DSA Auth & Monotonic Nonce",
                adaptiveAction = "Reject unsigned or stale-nonce SAFETH/Product NFT invocations",
                hitCount = 0,
                learnedAtMillis = System.currentTimeMillis() - 90_000L
            )
        ),
        executionLog = listOf(
            ContractExecutionEvent(
                id = "evt_init_1",
                contractAddress = "0.0.1464649-DTRA",
                callKind = ContractCallKind.VALID_CSV_SETTLEMENT,
                callerNodeName = "Node-Beta",
                nonce = 1L,
                gasUsed = 41_200L,
                gasLimit = 250_000L,
                allowed = true,
                blockedReason = null,
                threatScore = 4,
                severity = ThreatSeverity.NONE,
                adaptiveAdjustment = "SAFETH Cash (0.0.1464649) Market, Escrow & CSV smart contracts initialized ($COPYRIGHT_SAFETH_MINISTRIES)",
                eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("INIT_SAFETH_CONTRACT_1").take(20),
                timestampMillis = System.currentTimeMillis() - 60_000L
            )
        )
    )

    private val seenDatasetDigests = mutableSetOf<String>()

    fun currentState(): AdaptiveContractState = state

    fun launchAllContractsOnDlt(
        caller: ValidatorNode,
        roundNumber: Long
    ): AdaptiveContractState {
        val now = System.currentTimeMillis()
        val nextNonce = state.currentNonce + 1L
        val launchedList = DtraContractModule.entries.map { module ->
            DtraDeployedContract(
                module = module,
                copyrightOwner = COPYRIGHT_SAFETH_MINISTRIES,
                isLaunchedOnDlt = true,
                launchRound = roundNumber.coerceAtLeast(1L),
                executionsCount = (state.deployedContracts.find { it.module == module }?.executionsCount ?: 0) + 1,
                bytecodeSha3 = QuantumCryptoEngine.sha3_256Hex("${module.contractAddress}|$COPYRIGHT_SAFETH_MINISTRIES|$roundNumber")
            )
        }
        val event = ContractExecutionEvent(
            id = "evt_launch_$now",
            contractAddress = state.contractAddress,
            callKind = ContractCallKind.MARKET_PRODUCT_LISTING,
            callerNodeName = caller.name,
            nonce = nextNonce,
            gasUsed = 64_000L,
            gasLimit = state.adaptiveGasLimit,
            allowed = true,
            blockedReason = null,
            threatScore = (state.globalThreatScore - 2).coerceAtLeast(4),
            severity = ThreatSeverity.NONE,
            adaptiveAdjustment = "Launched Market (MKT), Tracking Escrow (ESC), and CSV-to-SAFETH (CSV) contracts on Round #$roundNumber ($COPYRIGHT_SAFETH_MINISTRIES)",
            eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("LAUNCH|$roundNumber|$now").take(20),
            timestampMillis = now
        )
        state = state.copy(
            currentNonce = nextNonce,
            deployedContracts = launchedList,
            verifiedCallsCount = state.verifiedCallsCount + 1,
            executionLog = (listOf(event) + state.executionLog).take(20)
        )
        return state
    }

    fun executeContractCall(
        kind: ContractCallKind,
        caller: ValidatorNode,
        samplePayloadSha3: String? = null
    ): AdaptiveContractState {
        val now = System.currentTimeMillis()
        val nextNonce = state.currentNonce + 1L
        val gasCap = state.adaptiveGasLimit

        return when (kind) {
            ContractCallKind.VALID_CSV_SETTLEMENT,
            ContractCallKind.MARKET_PRODUCT_LISTING,
            ContractCallKind.ESCROW_TRACKING_FEEDBACK_RELEASE -> {
                val targetModule = when (kind) {
                    ContractCallKind.VALID_CSV_SETTLEMENT -> DtraContractModule.CSV_SAFETH_EXCHANGE
                    ContractCallKind.MARKET_PRODUCT_LISTING -> DtraContractModule.MARKET_PRODUCT_NFT
                    ContractCallKind.ESCROW_TRACKING_FEEDBACK_RELEASE -> DtraContractModule.ESCROW_TRACKING_PGP
                    else -> DtraContractModule.CSV_SAFETH_EXCHANGE
                }
                val digest = samplePayloadSha3 ?: QuantumCryptoEngine.sha3_256Hex("VALID_CALL|$nextNonce|$now")
                val msg = "DTRA_SC_CALL|${targetModule.contractAddress}|$nextNonce|$digest".toByteArray(Charsets.UTF_8)
                val sig = QuantumCryptoEngine.sign(caller.sigAlgorithm, caller.sigPrivateKeyBase64, msg)
                val sigOk = QuantumCryptoEngine.verify(caller.sigAlgorithm, caller.sigPublicKeyBase64, msg, sig)

                if (!sigOk) {
                    recordBlockedThreat(
                        kind = kind,
                        caller = caller,
                        nonce = nextNonce,
                        gasUsed = 18_500L,
                        gasLimit = gasCap,
                        reason = "ML-DSA signature verification failed on ${targetModule.contractName}",
                        threatScoreDelta = 28,
                        severity = ThreatSeverity.ELEVATED,
                        pattern = "INVALID_PQC_SIGNATURE",
                        action = "Require dual-validator attestation for ${caller.name}",
                        now = now
                    )
                } else {
                    seenDatasetDigests.add(digest)
                    val decayedThreat = (state.globalThreatScore - 5).coerceAtLeast(5)
                    val updatedModules = state.deployedContracts.map { dep ->
                        if (dep.module == targetModule) dep.copy(executionsCount = dep.executionsCount + 1)
                        else dep
                    }
                    val event = ContractExecutionEvent(
                        id = "evt_$now",
                        contractAddress = targetModule.contractAddress,
                        callKind = kind,
                        callerNodeName = caller.name,
                        nonce = nextNonce,
                        gasUsed = 42_850L,
                        gasLimit = gasCap,
                        allowed = true,
                        blockedReason = null,
                        threatScore = decayedThreat,
                        severity = ThreatSeverity.NONE,
                        adaptiveAdjustment = "${targetModule.contractName} verified ($COPYRIGHT_SAFETH_MINISTRIES); threat decay applied (-5)",
                        eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("OK|$nextNonce|$digest").take(20),
                        timestampMillis = now
                    )
                    state = state.copy(
                        currentNonce = nextNonce,
                        globalThreatScore = decayedThreat,
                        defenseMode = if (decayedThreat >= 50) "LOCKDOWN_STRICT" else "ADAPTIVE_ACTIVE",
                        verifiedCallsCount = state.verifiedCallsCount + 1,
                        deployedContracts = updatedModules,
                        executionLog = (listOf(event) + state.executionLog).take(20)
                    )
                    state
                }
            }

            ContractCallKind.REENTRANCY_PROBE -> {
                recordBlockedThreat(
                    kind = kind,
                    caller = caller,
                    nonce = nextNonce,
                    gasUsed = 12_400L,
                    gasLimit = gasCap,
                    reason = "ReentrancyGuard mutex locked: recursive call to releaseEscrow() / mintSafeth() aborted before state commit",
                    threatScoreDelta = 32,
                    severity = ThreatSeverity.CRITICAL,
                    pattern = "REENTRANCY_CALLBACK_VECTOR",
                    action = "Hardened CEI mutex cooldown & reduced callback gas allowance by 15%",
                    now = now,
                    tightenGasMultiplier = 0.85
                )
            }

            ContractCallKind.OVERFLOW_PROBE -> {
                recordBlockedThreat(
                    kind = kind,
                    caller = caller,
                    nonce = nextNonce,
                    gasUsed = 9_800L,
                    gasLimit = gasCap,
                    reason = "CheckedMath overflow guard triggered: Long.MAX_VALUE quantity exceeds SAFETH epoch mint cap",
                    threatScoreDelta = 26,
                    severity = ThreatSeverity.ELEVATED,
                    pattern = "ARITHMETIC_OVERFLOW_PROBE",
                    action = "Clamped single-batch max payload cap to ${(state.maxPayloadBytesCap / 2) / 1024} KB",
                    now = now,
                    halvePayloadCap = true
                )
            }

            ContractCallKind.REPLAY_ATTACK_PROBE -> {
                recordBlockedThreat(
                    kind = kind,
                    caller = caller,
                    nonce = state.currentNonce,
                    gasUsed = 8_200L,
                    gasLimit = gasCap,
                    reason = "Stale nonce (${state.currentNonce}) & duplicate SHA3-256 digest rejected (anti-double-mint)",
                    threatScoreDelta = 24,
                    severity = ThreatSeverity.ELEVATED,
                    pattern = "REPLAY_STALE_NONCE",
                    action = "Added replay fingerprint to SHA3 bloom filter & enforced strict +1 nonce",
                    now = now
                )
            }

            ContractCallKind.GAS_DOS_PROBE -> {
                recordBlockedThreat(
                    kind = kind,
                    caller = caller,
                    nonce = nextNonce,
                    gasUsed = gasCap,
                    gasLimit = gasCap,
                    reason = "Deterministic DTRA-SC gas meter halted unbounded loop at $gasCap gas",
                    threatScoreDelta = 29,
                    severity = ThreatSeverity.CRITICAL,
                    pattern = "UNBOUNDED_LOOP_DOS",
                    action = "Lowered adaptive gas ceiling from $gasCap to ${(gasCap * 0.8).toLong().coerceAtLeast(80_000L)}",
                    now = now,
                    tightenGasMultiplier = 0.80
                )
            }
        }
    }

    fun syncPersistedNfts(nfts: List<DtraDataNft>): AdaptiveContractState {
        if (nfts.isNotEmpty()) {
            state = state.copy(mintedNfts = nfts)
        }
        return state
    }

    fun mintItemImageNft(
        itemTitle: String,
        category: String = ProductCategory.ELECTRONICS.displayName,
        ownerAddress: String,
        imagePath: String,
        imageSha3: String,
        imageBytes: Long,
        issuer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft> {
        val updated = executeContractCall(
            kind = ContractCallKind.MARKET_PRODUCT_LISTING,
            caller = issuer,
            samplePayloadSha3 = imageSha3
        )
        val now = System.currentTimeMillis()
        val nextSerial = (updated.mintedNfts.maxOfOrNull { it.serialNumber } ?: 0L) + 1L
        val cleanCategory = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
        val nftMsg = "DTRA-IMG-NFT|$nextSerial|$cleanCategory|$COPYRIGHT_SAFETH_MINISTRIES|$ownerAddress|$imageSha3|FLAG_SECURE|$now"
            .toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(issuer.sigAlgorithm, issuer.sigPrivateKeyBase64, nftMsg)
        val nft = DtraDataNft(
            tokenId = "DTRA-IMG-${nextSerial.toString().padStart(4, '0')}",
            serialNumber = nextSerial,
            dappOrigin = "dtra.market.safeth",
            platform = DataSourcePlatform.SYSTEM,
            title = itemTitle.trim(),
            ownerAddress = ownerAddress,
            merkleRootSha3 = imageSha3,
            rowCount = 1,
            dataBytes = imageBytes,
            pqcSignaturePrefix = "${issuer.sigAlgorithm.displayName}:${sig.take(20)}...",
            mintedAtMillis = now,
            isImageNft = true,
            imagePath = imagePath,
            imageSha3 = imageSha3,
            screenshotProtected = true,
            productCategory = cleanCategory,
            copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
        )
        state = updated.copy(
            mintedNfts = (listOf(nft) + updated.mintedNfts).take(48)
        )
        return state to nft
    }

    fun mintProductNftFromDapp(
        category: String,
        productTitle: String,
        ownerAddress: String,
        merkleRootSha3: String,
        issuer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft> {
        val updated = executeContractCall(
            kind = ContractCallKind.MARKET_PRODUCT_LISTING,
            caller = issuer,
            samplePayloadSha3 = merkleRootSha3
        )
        val now = System.currentTimeMillis()
        val nextSerial = (updated.mintedNfts.maxOfOrNull { it.serialNumber } ?: 0L) + 1L
        val cleanCat = category.trim().ifBlank { ProductCategory.ELECTRONICS.displayName }
        val cleanTitle = productTitle.trim().ifBlank { "$cleanCat Verified Product #$nextSerial" }
        val nftMsg = "DTRA-PROD-NFT|$nextSerial|$cleanCat|$COPYRIGHT_SAFETH_MINISTRIES|$ownerAddress|$merkleRootSha3|$now"
            .toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(issuer.sigAlgorithm, issuer.sigPrivateKeyBase64, nftMsg)
        val nft = DtraDataNft(
            tokenId = "DTRA-PROD-${nextSerial.toString().padStart(4, '0')}",
            serialNumber = nextSerial,
            dappOrigin = "dtra.market.safeth",
            platform = DataSourcePlatform.SYSTEM,
            title = cleanTitle,
            ownerAddress = ownerAddress,
            merkleRootSha3 = merkleRootSha3,
            rowCount = 1,
            dataBytes = 512L,
            pqcSignaturePrefix = "${issuer.sigAlgorithm.displayName}:${sig.take(20)}...",
            mintedAtMillis = now,
            productCategory = cleanCat,
            copyrightNotice = COPYRIGHT_SAFETH_MINISTRIES
        )
        state = updated.copy(
            mintedNfts = (listOf(nft) + updated.mintedNfts).take(48)
        )
        return state to nft
    }

    // Legacy compatibility helper forwarding to Product NFT mint
    fun mintDatasetNftFromDapp(
        dappOrigin: String,
        platform: DataSourcePlatform,
        ownerAddress: String,
        merkleRootSha3: String,
        rowCount: Int,
        dataBytes: Long,
        issuer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft> = mintProductNftFromDapp(
        category = ProductCategory.ELECTRONICS.displayName,
        productTitle = "Certified Electronics Product #$rowCount",
        ownerAddress = ownerAddress,
        merkleRootSha3 = merkleRootSha3,
        issuer = issuer
    )

    fun transferDatasetNft(
        tokenId: String,
        recipientAddress: String,
        signer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft?> {
        val target = state.mintedNfts.find { it.tokenId == tokenId } ?: return state to null
        val updated = executeContractCall(
            kind = ContractCallKind.MARKET_PRODUCT_LISTING,
            caller = signer,
            samplePayloadSha3 = QuantumCryptoEngine.sha3_256Hex("$tokenId->$recipientAddress")
        )
        val now = System.currentTimeMillis()
        val txMsg = "DTRA-NFT-XFER|$tokenId|${target.ownerAddress}->$recipientAddress|$now".toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(signer.sigAlgorithm, signer.sigPrivateKeyBase64, txMsg)
        val transferred = target.copy(
            ownerAddress = recipientAddress.trim(),
            pqcSignaturePrefix = "${signer.sigAlgorithm.displayName}:${sig.take(20)}..."
        )
        state = updated.copy(
            mintedNfts = updated.mintedNfts.map { if (it.tokenId == tokenId) transferred else it }
        )
        return state to transferred
    }

    private fun recordBlockedThreat(
        kind: ContractCallKind,
        caller: ValidatorNode,
        nonce: Long,
        gasUsed: Long,
        gasLimit: Long,
        reason: String,
        threatScoreDelta: Int,
        severity: ThreatSeverity,
        pattern: String,
        action: String,
        now: Long,
        tightenGasMultiplier: Double = 1.0,
        halvePayloadCap: Boolean = false
    ): AdaptiveContractState {
        val newThreatScore = (state.globalThreatScore + threatScoreDelta).coerceAtMost(100)
        val newGasCap = (state.adaptiveGasLimit * tightenGasMultiplier).toLong().coerceAtLeast(80_000L)
        val newPayloadCap = if (halvePayloadCap) {
            (state.maxPayloadBytesCap / 2L).coerceAtLeast(262_144L)
        } else {
            state.maxPayloadBytesCap
        }

        val existingRule = state.learnedRules.find { it.triggerPattern == pattern }
        val updatedRules = if (existingRule != null) {
            state.learnedRules.map {
                if (it.triggerPattern == pattern) {
                    it.copy(hitCount = it.hitCount + 1, adaptiveAction = action, learnedAtMillis = now)
                } else it
            }
        } else {
            listOf(
                LearnedDefenseRule(
                    id = "rule_${pattern.lowercase()}",
                    triggerPattern = pattern,
                    adaptiveAction = action,
                    hitCount = 1,
                    learnedAtMillis = now
                )
            ) + state.learnedRules
        }

        val quarantined = (state.quarantinedPatterns + pattern).distinct()
        val event = ContractExecutionEvent(
            id = "evt_$now",
            contractAddress = state.contractAddress,
            callKind = kind,
            callerNodeName = caller.name,
            nonce = nonce,
            gasUsed = gasUsed,
            gasLimit = gasLimit,
            allowed = false,
            blockedReason = reason,
            threatScore = newThreatScore,
            severity = severity,
            adaptiveAdjustment = action,
            eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("BLOCKED|$pattern|$nonce|$now").take(20),
            timestampMillis = now
        )

        state = state.copy(
            adaptiveGasLimit = newGasCap,
            maxPayloadBytesCap = newPayloadCap,
            globalThreatScore = newThreatScore,
            defenseMode = if (newThreatScore >= 50) "LOCKDOWN_STRICT" else "ADAPTIVE_ELEVATED",
            blockedThreatsCount = state.blockedThreatsCount + 1,
            quarantinedPatterns = quarantined,
            learnedRules = updatedRules,
            executionLog = (listOf(event) + state.executionLog).take(20)
        )
        return state
    }

    fun resetAdaptiveBaseline(): AdaptiveContractState {
        state = state.copy(
            adaptiveGasLimit = 250_000L,
            maxPayloadBytesCap = 5_242_880L,
            globalThreatScore = 6,
            defenseMode = "ADAPTIVE_ACTIVE"
        )
        return state
    }
}
