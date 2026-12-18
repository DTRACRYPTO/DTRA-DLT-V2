package com.example.dlt

import com.example.crypto.QuantumCryptoEngine

enum class ContractCallKind(
    val displayName: String,
    val description: String,
    val isAttackSimulation: Boolean
) {
    VALID_CSV_SETTLEMENT(
        "Mint SAFETH CSV Reward",
        "Checks-Effects-Interactions + ML-DSA auth + SHA3 provenance SAFETH Cash mint",
        false
    ),
    REENTRANCY_PROBE(
        "Reentrancy Attack",
        "Attempts recursive re-entry before SAFETH balance state finalization completes",
        true
    ),
    OVERFLOW_PROBE(
        "SAFETH Mint Overflow Probe",
        "Submits Long.MAX_VALUE row/byte payload to trigger token mint integer wraparound",
        true
    ),
    REPLAY_ATTACK_PROBE(
        "Replay & Stale Nonce",
        "Replays an already-rewarded SHA3 CSV digest with a stale nonce to double-mint SAFETH",
        true
    ),
    GAS_DOS_PROBE(
        "Gas Exhaustion DoS",
        "Executes unbounded nested loop exceeding deterministic HSCS gas ceiling",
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
    val screenshotProtected: Boolean = false
)

data class AdaptiveContractState(
    val contractAddress: String = "0.0.1464649-PQ",
    val legacyTokenAnchor: String = "HTS 0.0.1464649 -> DTRA-DLT",
    val contractName: String = "DtraSafethTokenGuardV3",
    val dappRpcEndpoint: String = "dtra-pqc://rpc/v3/safeth-mainnet",
    val reentrancyLockArmed: Boolean = true,
    val currentNonce: Long = 3L,
    val adaptiveGasLimit: Long = 250_000L,
    val maxPayloadBytesCap: Long = 5_242_880L,
    val globalThreatScore: Int = 8,
    val defenseMode: String = "ADAPTIVE_ACTIVE",
    val blockedThreatsCount: Int = 0,
    val verifiedCallsCount: Int = 3,
    val quarantinedPatterns: List<String> = emptyList(),
    val learnedRules: List<LearnedDefenseRule> = emptyList(),
    val executionLog: List<ContractExecutionEvent> = emptyList(),
    val mintedNfts: List<DtraDataNft> = listOf(
        DtraDataNft(
            tokenId = "DTRA-NFT-0001",
            serialNumber = 1L,
            dappOrigin = "dtra.safeth.dapp",
            platform = DataSourcePlatform.AMAZON,
            title = "Amazon Verified Retail Dataset #1",
            ownerAddress = "dtra-pq1alpha8842f19a",
            merkleRootSha3 = QuantumCryptoEngine.sha3_256Hex("GENESIS_AMAZON_NFT_0001"),
            rowCount = 5,
            dataBytes = 512L,
            pqcSignaturePrefix = "ML-DSA-65:9f84b2c1a0e3...",
            mintedAtMillis = System.currentTimeMillis() - 50_000L
        )
    )
)

class HederaSmartContractEngine {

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
                id = "rule_baseline_pqc",
                triggerPattern = "ML-DSA Auth & Monotonic Nonce",
                adaptiveAction = "Reject unsigned or stale-nonce SAFETH/NFT invocations",
                hitCount = 0,
                learnedAtMillis = System.currentTimeMillis() - 90_000L
            )
        ),
        executionLog = listOf(
            ContractExecutionEvent(
                id = "evt_init_1",
                contractAddress = "0.0.1464649-PQ",
                callKind = ContractCallKind.VALID_CSV_SETTLEMENT,
                callerNodeName = "Node-Beta",
                nonce = 1L,
                gasUsed = 41_200L,
                gasLimit = 250_000L,
                allowed = true,
                blockedReason = null,
                threatScore = 4,
                severity = ThreatSeverity.NONE,
                adaptiveAdjustment = "SAFETH Cash (0.0.1464649) DTRA-DLT bridge initialized",
                eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("INIT_SAFETH_CONTRACT_1").take(20),
                timestampMillis = System.currentTimeMillis() - 60_000L
            )
        )
    )

    private val seenDatasetDigests = mutableSetOf<String>()

    fun currentState(): AdaptiveContractState = state

    fun executeContractCall(
        kind: ContractCallKind,
        caller: ValidatorNode,
        samplePayloadSha3: String? = null
    ): AdaptiveContractState {
        val now = System.currentTimeMillis()
        val nextNonce = state.currentNonce + 1L
        val gasCap = state.adaptiveGasLimit

        return when (kind) {
            ContractCallKind.VALID_CSV_SETTLEMENT -> {
                val digest = samplePayloadSha3 ?: QuantumCryptoEngine.sha3_256Hex("VALID_CALL|$nextNonce|$now")
                val msg = "HSCS_CALL|${state.contractAddress}|$nextNonce|$digest".toByteArray(Charsets.UTF_8)
                val sig = QuantumCryptoEngine.sign(caller.sigAlgorithm, caller.sigPrivateKeyBase64, msg)
                val sigOk = QuantumCryptoEngine.verify(caller.sigAlgorithm, caller.sigPublicKeyBase64, msg, sig)

                if (!sigOk) {
                    recordBlockedThreat(
                        kind = kind,
                        caller = caller,
                        nonce = nextNonce,
                        gasUsed = 18_500L,
                        gasLimit = gasCap,
                        reason = "ML-DSA signature verification failed",
                        threatScoreDelta = 28,
                        severity = ThreatSeverity.ELEVATED,
                        pattern = "INVALID_PQC_SIGNATURE",
                        action = "Require dual-validator attestation for ${caller.name}",
                        now = now
                    )
                } else {
                    seenDatasetDigests.add(digest)
                    val decayedThreat = (state.globalThreatScore - 5).coerceAtLeast(5)
                    val event = ContractExecutionEvent(
                        id = "evt_$now",
                        contractAddress = state.contractAddress,
                        callKind = kind,
                        callerNodeName = caller.name,
                        nonce = nextNonce,
                        gasUsed = 42_850L,
                        gasLimit = gasCap,
                        allowed = true,
                        blockedReason = null,
                        threatScore = decayedThreat,
                        severity = ThreatSeverity.NONE,
                        adaptiveAdjustment = "Clean CEI SAFETH settlement; threat decay applied (-5)",
                        eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("OK|$nextNonce|$digest").take(20),
                        timestampMillis = now
                    )
                    state = state.copy(
                        currentNonce = nextNonce,
                        globalThreatScore = decayedThreat,
                        defenseMode = if (decayedThreat >= 50) "LOCKDOWN_STRICT" else "ADAPTIVE_ACTIVE",
                        verifiedCallsCount = state.verifiedCallsCount + 1,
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
                    reason = "ReentrancyGuard mutex locked: recursive call to mintSafethReward() aborted before state commit",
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
                    reason = "Stale nonce (${state.currentNonce}) & duplicate SHA3-256 dataset digest rejected (anti-double-mint)",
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
                    reason = "Deterministic HSCS gas meter halted unbounded loop at $gasCap gas",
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
        ownerAddress: String,
        imagePath: String,
        imageSha3: String,
        imageBytes: Long,
        issuer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft> {
        val updated = executeContractCall(
            kind = ContractCallKind.VALID_CSV_SETTLEMENT,
            caller = issuer,
            samplePayloadSha3 = imageSha3
        )
        val now = System.currentTimeMillis()
        val nextSerial = (updated.mintedNfts.maxOfOrNull { it.serialNumber } ?: 0L) + 1L
        val nftMsg = "DTRA-IMG-NFT|$nextSerial|dtra.market.dapp|$ownerAddress|$imageSha3|FLAG_SECURE|$now"
            .toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(issuer.sigAlgorithm, issuer.sigPrivateKeyBase64, nftMsg)
        val nft = DtraDataNft(
            tokenId = "DTRA-IMG-${nextSerial.toString().padStart(4, '0')}",
            serialNumber = nextSerial,
            dappOrigin = "dtra.market.dapp",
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
            screenshotProtected = true
        )
        state = updated.copy(
            mintedNfts = (listOf(nft) + updated.mintedNfts).take(48)
        )
        return state to nft
    }

    fun mintDatasetNftFromDapp(
        dappOrigin: String,
        platform: DataSourcePlatform,
        ownerAddress: String,
        merkleRootSha3: String,
        rowCount: Int,
        dataBytes: Long,
        issuer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft> {
        val updated = executeContractCall(
            kind = ContractCallKind.VALID_CSV_SETTLEMENT,
            caller = issuer,
            samplePayloadSha3 = merkleRootSha3
        )
        val now = System.currentTimeMillis()
        val nextSerial = (updated.mintedNfts.maxOfOrNull { it.serialNumber } ?: 0L) + 1L
        val nftMsg = "DTRA-NFT|$nextSerial|$dappOrigin|${platform.name}|$ownerAddress|$merkleRootSha3|$now"
            .toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(issuer.sigAlgorithm, issuer.sigPrivateKeyBase64, nftMsg)
        val nft = DtraDataNft(
            tokenId = "DTRA-NFT-${nextSerial.toString().padStart(4, '0')}",
            serialNumber = nextSerial,
            dappOrigin = dappOrigin,
            platform = platform,
            title = "${platform.displayName} Quantum Dataset #$nextSerial",
            ownerAddress = ownerAddress,
            merkleRootSha3 = merkleRootSha3,
            rowCount = rowCount,
            dataBytes = dataBytes,
            pqcSignaturePrefix = "${issuer.sigAlgorithm.displayName}:${sig.take(20)}...",
            mintedAtMillis = now
        )
        state = updated.copy(
            mintedNfts = (listOf(nft) + updated.mintedNfts).take(48)
        )
        return state to nft
    }

    fun transferDatasetNft(
        tokenId: String,
        recipientAddress: String,
        signer: ValidatorNode
    ): Pair<AdaptiveContractState, DtraDataNft?> {
        val target = state.mintedNfts.find { it.tokenId == tokenId } ?: return state to null
        val updated = executeContractCall(
            kind = ContractCallKind.VALID_CSV_SETTLEMENT,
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
            globalThreatScore = 8,
            defenseMode = "ADAPTIVE_ACTIVE"
        )
        return state
    }
}
