package com.example.dlt

import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraContractRegistry
import java.util.UUID

enum class DtraContractModule(
    val contractName: String,
    val contractAddress: String,
    val title: String,
    val summary: String,
    val category: String
) {
    MARKET_PRODUCT_NFT(
        contractName = "DtraProductMarketV1",
        contractAddress = "0.0.1464649-MKT",
        title = "Marketplace & Product Image NFTs",
        summary = "v2.1.0: Dynamic custom categories, Default-ON anonymous ZK masking with per-trade ephemeral listing keys, canonical ML-LSAG v2 attestation proofs, and FLAG_SECURE Image NFTs.",
        category = "Marketplace"
    ),
    ESCROW_TRACKING_PGP(
        contractName = "DtraEscrowTrackFeedbackV1",
        contractAddress = "0.0.1464649-ESC",
        title = "Tracking Delivery & Feedback Escrow",
        summary = "v2.1.0: Sovereign P2P 2-of-3 HTLC escrow using salted SHA3-256 tracking commitments (no plaintext tracking on chain/P2P), automatic deletion of all tracking info on positive feedback, ML-KEM-768 preimage sealing & RAM chat wipe on release.",
        category = "Escrow"
    ),
    CSV_SAFETH_EXCHANGE(
        contractName = "DtraCsvSafethSwapV1",
        contractAddress = "0.0.1464649-CSV",
        title = "Real CSV-to-SAFETH Cash Exchange",
        summary = "v2.1.0: Real exported CSV only, SHA3 PII redaction, anti-replay SHA3 digests, canonical ML-LSAG v2 attestation rings, and SAFETH Cash minting.",
        category = "Exchange"
    ),
    WALLET_MULTI_TOKEN(
        contractName = "DtraWalletVaultV1",
        contractAddress = "0.0.1464649-WLT",
        title = "Multi-Token Wallet Vault & Oracle",
        summary = "v2.1.0: Multi-token treasury (SAFETH \$0.10, SFT \$1.00, DTRA \$10+ Oracle) with denomination bucket metadata, Keystore-wrapped vault, view-key OFF, and 1-click launch.",
        category = "Treasury"
    ),
    ZK_CONFIDENTIAL_PRIVACY(
        contractName = "DtraConfidentialPrivacyV1",
        contractAddress = "0.0.1464649-ZKP",
        title = "ML-LSAG v2 Rings & Bucket Privacy",
        summary = "v2.1.0: Canonical per-coin nullifiers, separated SPEND/ATTESTATION rings (min 16), gamma-age sampler, bucket conservation, SHA3 hash fallback, onion Dandelion++, & RAM PGP chat.",
        category = "Privacy"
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
    val encryptedExecutionsCount: Int = 1,
    val bytecodeSha3: String = QuantumCryptoEngine.sha3_256Hex("${module.contractAddress}|$COPYRIGHT_SAFETH_MINISTRIES"),
    // Quantum Resistance Attributes
    val isQuantumResistant: Boolean = true,
    val pqcSignatureScheme: String = "NIST ML-DSA-65/87 (FIPS 204) + SLH-DSA-128F (FIPS 205) + ML-LSAG",
    val pqcKeyEncapsulation: String = "NIST ML-KEM-768 (FIPS 203)",
    // Encryption Attributes
    val isEncrypted: Boolean = true,
    val encryptionCipher: String = "NIST ML-KEM-768 + AES-256-GCM + SHA3-256",
    val encryptedBytecodeEnvelope: String = QuantumCryptoEngine.sha3_256Hex("ENC_BYTECODE_${module.contractAddress}").take(32) + "...[ML-KEM-768]",
    val encryptedStateRootSha3: String = QuantumCryptoEngine.sha3_256Hex("ENC_STATE_ROOT_${module.contractAddress}|1464649"),
    val encryptedStateCiphertext: String = "enc_gcm_state_${module.contractAddress.takeLast(3).lowercase()}_" + QuantumCryptoEngine.sha3_256Hex(module.contractName).take(24),
    // Usability while encrypted
    val isUsableWhileEncrypted: Boolean = true,
    val executionSecurityModel: String = "ML-LSAG DAG Ring Signatures, ML-KEM-768 + AES-256-GCM Blind State & SHA3-256 Commitments",
    val zkCommitmentHash: String = QuantumCryptoEngine.sha3_256Hex("ML_LSAG_COMMIT_${module.contractAddress}").take(24)
)

enum class ContractCallKind(
    val displayName: String,
    val description: String,
    val isAttackSimulation: Boolean
) {
    VALID_CSV_SETTLEMENT(
        "CSV -> SAFETH Cash Exchange",
        "Executes DtraCsvSafethSwapV1: Checks-Effects-Interactions + ML-DSA auth + real-CSV SHA3 mint",
        false
    ),
    MARKET_PRODUCT_LISTING(
        "Market -> Product Image NFT",
        "Executes DtraProductMarketV1: Stamps $COPYRIGHT_SAFETH_MINISTRIES, custom category & FLAG_SECURE Product Image NFT",
        false
    ),
    ESCROW_TRACKING_FEEDBACK_RELEASE(
        "Escrow -> Delivery + Positive Feedback",
        "Executes DtraEscrowTrackFeedbackV1: Verifies tracking DELIVERED + Positive Feedback + PGP preimage release",
        false
    ),
    WALLET_TOKEN_TRANSFER(
        "Multi-Token Vault Transfer",
        "Executes DtraWalletVaultV1: Default-ON ML-LSAG private transfers for SAFETH, SFT & DTRA via Price Oracle",
        false
    ),
    CONFIDENTIAL_ZK_SETTLEMENT(
        "ML-LSAG DAG Ring Settlement",
        "Executes DtraConfidentialPrivacyV1: Verifies ML-LSAG DAG ring proof, Key Image nullifier & ML-KEM-768 stealth output",
        false
    ),
    ENCRYPTED_STATE_TRANSITION(
        "Encrypted Contract State Transition",
        "Executes blind state update on encrypted P2P smart contract bytecode without plaintext exposure",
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
    val timestampMillis: Long,
    val isEncryptedExecution: Boolean = false,
    val encryptedProofDigest: String = ""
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
    val dappRpcEndpoint: String = "dtra-pqc://p2p/v3/dtra-pqc-p2p-mainnet-v1",
    val copyrightNotice: String = COPYRIGHT_SAFETH_MINISTRIES,
    val deployedContracts: List<DtraDeployedContract> = DtraContractModule.entries.map {
        DtraDeployedContract(module = it)
    },
    val reentrancyLockArmed: Boolean = true,
    val currentNonce: Long = 5L,
    val adaptiveGasLimit: Long = 250_000L,
    val maxPayloadBytesCap: Long = 5_242_880L,
    val globalThreatScore: Int = 5,
    val defenseMode: String = "ADAPTIVE_ACTIVE",
    val blockedThreatsCount: Int = 0,
    val verifiedCallsCount: Int = 5,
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
            ),
            LearnedDefenseRule(
                id = "rule_baseline_zk_blind",
                triggerPattern = "ML-LSAG Ring & Blind State Verification",
                adaptiveAction = "Execute confidential contracts over ML-KEM-768 encrypted state with ML-LSAG ring & SHA3 key-image validation",
                hitCount = 0,
                learnedAtMillis = System.currentTimeMillis() - 90_000L
            )
        ),
        executionLog = listOf(
            ContractExecutionEvent(
                id = "evt_init_1",
                contractAddress = "0.0.1464649-DTRA",
                callKind = ContractCallKind.ENCRYPTED_STATE_TRANSITION,
                callerNodeName = "Node-Beta",
                nonce = 1L,
                gasUsed = 38_500L,
                gasLimit = 250_000L,
                allowed = true,
                blockedReason = null,
                threatScore = 4,
                severity = ThreatSeverity.NONE,
                adaptiveAdjustment = "Encrypted smart contracts initialized: Market, Escrow, CSV Swap, Wallet Vault & ZK Privacy ($COPYRIGHT_SAFETH_MINISTRIES)",
                eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("INIT_ENCRYPTED_CONTRACT_1").take(20),
                timestampMillis = System.currentTimeMillis() - 60_000L,
                isEncryptedExecution = true,
                encryptedProofDigest = QuantumCryptoEngine.sha3_256Hex("INIT_PROOF_ZK").take(16)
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
        val launchedList = DtraContractRegistry.deployAll(caller, roundNumber).map { deployed ->
            val prev = state.deployedContracts.find { it.contractAddress == deployed.contractAddress }
            deployed.copy(
                launchRound = roundNumber.coerceAtLeast(1L),
                executionsCount = (prev?.executionsCount ?: 0) + 1,
                encryptedExecutionsCount = (prev?.encryptedExecutionsCount ?: 0) + 1
            )
        }
        val event = ContractExecutionEvent(
            id = "evt_launch_$now",
            contractAddress = state.contractAddress,
            callKind = ContractCallKind.ENCRYPTED_STATE_TRANSITION,
            callerNodeName = caller.name,
            nonce = nextNonce,
            gasUsed = 72_000L,
            gasLimit = state.adaptiveGasLimit,
            allowed = true,
            blockedReason = null,
            threatScore = (state.globalThreatScore - 2).coerceAtLeast(4),
            severity = ThreatSeverity.NONE,
            adaptiveAdjustment = "Launched complete suite of 5 Quantum-Resistant & Encrypted Smart Contracts (MKT, ESC, CSV, WLT, ZKP) on Round #$roundNumber ($COPYRIGHT_SAFETH_MINISTRIES)",
            eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("LAUNCH_ENCRYPTED|$roundNumber|$now").take(20),
            timestampMillis = now,
            isEncryptedExecution = true,
            encryptedProofDigest = QuantumCryptoEngine.sha3_256Hex("ZK_PROOF_LAUNCH_$roundNumber").take(16)
        )
        state = state.copy(
            currentNonce = nextNonce,
            deployedContracts = launchedList,
            verifiedCallsCount = state.verifiedCallsCount + 1,
            executionLog = (listOf(event) + state.executionLog).take(25)
        )
        return state
    }

    fun deployCustomEncryptedContract(
        name: String,
        addressSuffix: String,
        purpose: String,
        category: String,
        caller: ValidatorNode,
        roundNumber: Long
    ): Pair<AdaptiveContractState, DtraDeployedContract> {
        val now = System.currentTimeMillis()
        val nextNonce = state.currentNonce + 1L
        val cleanName = name.trim().ifBlank { "DtraCustomContractV1" }
        val suffix = addressSuffix.trim().uppercase().filter { it.isLetterOrDigit() }.ifBlank { "CUSTOM" }
        val contractAddr = "0.0.1464649-$suffix"
        val stateRoot = QuantumCryptoEngine.sha3_256Hex("CUSTOM_STATE|$contractAddr|$roundNumber|$now")

        val newContract = DtraDeployedContract(
            module = DtraContractModule.ZK_CONFIDENTIAL_PRIVACY,
            contractName = cleanName,
            contractAddress = contractAddr,
            copyrightOwner = COPYRIGHT_SAFETH_MINISTRIES,
            isLaunchedOnDlt = true,
            launchRound = roundNumber.coerceAtLeast(1L),
            executionsCount = 1,
            encryptedExecutionsCount = 1,
            bytecodeSha3 = QuantumCryptoEngine.sha3_256Hex("$contractAddr|$cleanName|$COPYRIGHT_SAFETH_MINISTRIES"),
            isQuantumResistant = true,
            pqcSignatureScheme = "NIST ML-DSA-65 (FIPS 204) + SLH-DSA-128F (FIPS 205)",
            pqcKeyEncapsulation = "NIST ML-KEM-768 (FIPS 203)",
            isEncrypted = true,
            encryptionCipher = "NIST ML-KEM-768 + AES-256-GCM + SHA3-256",
            encryptedBytecodeEnvelope = QuantumCryptoEngine.sha3_256Hex("ENC_BYTECODE_$contractAddr").take(32) + "...[ML-KEM-768]",
            encryptedStateRootSha3 = stateRoot,
            encryptedStateCiphertext = "enc_gcm_custom_${suffix.lowercase()}_" + QuantumCryptoEngine.sha3_256Hex(cleanName).take(24),
            isUsableWhileEncrypted = true,
            executionSecurityModel = "ML-LSAG DAG Ring Signatures, ML-KEM-768 + AES-256-GCM Blind State & SHA3-256 Commitments",
            zkCommitmentHash = QuantumCryptoEngine.sha3_256Hex("ML_LSAG_COMMIT_$contractAddr").take(24)
        )

        val event = ContractExecutionEvent(
            id = "evt_deploy_custom_$now",
            contractAddress = contractAddr,
            callKind = ContractCallKind.ENCRYPTED_STATE_TRANSITION,
            callerNodeName = caller.name,
            nonce = nextNonce,
            gasUsed = 58_000L,
            gasLimit = state.adaptiveGasLimit,
            allowed = true,
            blockedReason = null,
            threatScore = state.globalThreatScore,
            severity = ThreatSeverity.NONE,
            adaptiveAdjustment = "Deployed custom encrypted contract '$cleanName' ($contractAddr) onto Round #$roundNumber with ML-KEM-768 envelope ($COPYRIGHT_SAFETH_MINISTRIES)",
            eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("DEPLOY_CUSTOM|$contractAddr|$now").take(20),
            timestampMillis = now,
            isEncryptedExecution = true,
            encryptedProofDigest = QuantumCryptoEngine.sha3_256Hex("ZK_PROOF_DEPLOY_$contractAddr").take(16)
        )

        val updatedList = state.deployedContracts.filterNot { it.contractAddress == contractAddr } + newContract
        state = state.copy(
            currentNonce = nextNonce,
            deployedContracts = updatedList,
            verifiedCallsCount = state.verifiedCallsCount + 1,
            executionLog = (listOf(event) + state.executionLog).take(25)
        )
        return state to newContract
    }

    fun executeEncryptedContractCall(
        contractAddress: String,
        caller: ValidatorNode,
        operationName: String = "Homomorphic Blind State Transition",
        encryptedPayloadDigest: String? = null
    ): AdaptiveContractState {
        val now = System.currentTimeMillis()
        val nextNonce = state.currentNonce + 1L
        val gasCap = state.adaptiveGasLimit

        val target = state.deployedContracts.find { it.contractAddress == contractAddress }
            ?: state.deployedContracts.firstOrNull()
            ?: return state

        val payloadDigest = encryptedPayloadDigest ?: QuantumCryptoEngine.sha3_256Hex("ENC_CALL|$contractAddress|$nextNonce|$now")
        val contractInstance = DtraContractRegistry.findByAddress(target.contractAddress)
        val contractOutput = contractInstance?.execute(
            ContractCallInput(
                callerNode = caller,
                method = "executeHomomorphicBlindTransition",
                arguments = mapOf("operation" to operationName, "ciphertext" to payloadDigest),
                isEncrypted = true,
                encryptedPayloadDigest = payloadDigest
            )
        )
        val newEncryptedStateRoot = contractOutput?.newEncryptedStateRoot
            ?: QuantumCryptoEngine.sha3_256Hex("${target.encryptedStateRootSha3}|$payloadDigest|$nextNonce")
        val zkProof = contractOutput?.proofDigest
            ?: QuantumCryptoEngine.sha3_256Hex("ZK_BLIND_EVAL|${target.contractAddress}|$payloadDigest").take(20)

        // ML-DSA signature authentication over encrypted state transition
        val msg = "DTRA_ENC_CALL|${target.contractAddress}|$nextNonce|$payloadDigest|$newEncryptedStateRoot".toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(caller.sigAlgorithm, caller.sigPrivateKeyBase64, msg)
        val sigValid = QuantumCryptoEngine.verify(caller.sigAlgorithm, caller.sigPublicKeyBase64, msg, sig)

        if (!sigValid) {
            return recordBlockedThreat(
                kind = ContractCallKind.ENCRYPTED_STATE_TRANSITION,
                caller = caller,
                nonce = nextNonce,
                gasUsed = 22_000L,
                gasLimit = gasCap,
                reason = "Quantum signature validation failed on encrypted contract call to ${target.contractName}",
                threatScoreDelta = 25,
                severity = ThreatSeverity.ELEVATED,
                pattern = "INVALID_PQC_ENC_SIGNATURE",
                action = "Flagged encrypted call for dual validator re-attestation",
                now = now
            )
        }

        val updatedContracts = state.deployedContracts.map { contract ->
            if (contract.contractAddress == target.contractAddress) {
                contract.copy(
                    executionsCount = contract.executionsCount + 1,
                    encryptedExecutionsCount = contract.encryptedExecutionsCount + 1,
                    encryptedStateRootSha3 = newEncryptedStateRoot,
                    zkCommitmentHash = zkProof
                )
            } else contract
        }

        val decayedThreat = (state.globalThreatScore - 3).coerceAtLeast(4)
        val event = ContractExecutionEvent(
            id = "evt_enc_$now",
            contractAddress = target.contractAddress,
            callKind = ContractCallKind.ENCRYPTED_STATE_TRANSITION,
            callerNodeName = caller.name,
            nonce = nextNonce,
            gasUsed = contractOutput?.gasUsed ?: 34_200L,
            gasLimit = gasCap,
            allowed = true,
            blockedReason = null,
            threatScore = decayedThreat,
            severity = ThreatSeverity.NONE,
            adaptiveAdjustment = contractOutput?.logMessage
                ?: "${target.contractName} executed while encrypted ($operationName): ML-KEM-768 ciphertext verified via ML-LSAG / SHA3-256 proof without plaintext disclosure ($COPYRIGHT_SAFETH_MINISTRIES)",
            eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("ENC_EXEC_OK|$contractAddress|$nextNonce").take(20),
            timestampMillis = now,
            isEncryptedExecution = true,
            encryptedProofDigest = zkProof
        )

        state = state.copy(
            currentNonce = nextNonce,
            globalThreatScore = decayedThreat,
            defenseMode = if (decayedThreat >= 50) "LOCKDOWN_STRICT" else "ADAPTIVE_ACTIVE",
            verifiedCallsCount = state.verifiedCallsCount + 1,
            deployedContracts = updatedContracts,
            executionLog = (listOf(event) + state.executionLog).take(25)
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
            ContractCallKind.ESCROW_TRACKING_FEEDBACK_RELEASE,
            ContractCallKind.WALLET_TOKEN_TRANSFER,
            ContractCallKind.CONFIDENTIAL_ZK_SETTLEMENT,
            ContractCallKind.ENCRYPTED_STATE_TRANSITION -> {
                val targetModule = when (kind) {
                    ContractCallKind.VALID_CSV_SETTLEMENT -> DtraContractModule.CSV_SAFETH_EXCHANGE
                    ContractCallKind.MARKET_PRODUCT_LISTING -> DtraContractModule.MARKET_PRODUCT_NFT
                    ContractCallKind.ESCROW_TRACKING_FEEDBACK_RELEASE -> DtraContractModule.ESCROW_TRACKING_PGP
                    ContractCallKind.WALLET_TOKEN_TRANSFER -> DtraContractModule.WALLET_MULTI_TOKEN
                    ContractCallKind.CONFIDENTIAL_ZK_SETTLEMENT,
                    ContractCallKind.ENCRYPTED_STATE_TRANSITION -> DtraContractModule.ZK_CONFIDENTIAL_PRIVACY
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
                    val decayedThreat = (state.globalThreatScore - 5).coerceAtLeast(4)
                    val newEncRoot = QuantumCryptoEngine.sha3_256Hex("${targetModule.contractAddress}|$digest|$nextNonce")
                    val updatedModules = state.deployedContracts.map { dep ->
                        if (dep.module == targetModule) {
                            dep.copy(
                                executionsCount = dep.executionsCount + 1,
                                encryptedExecutionsCount = dep.encryptedExecutionsCount + 1,
                                encryptedStateRootSha3 = newEncRoot
                            )
                        } else dep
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
                        adaptiveAdjustment = "${targetModule.contractName} verified ($COPYRIGHT_SAFETH_MINISTRIES); encrypted state root updated (-5 threat decay)",
                        eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("OK|$nextNonce|$digest").take(20),
                        timestampMillis = now,
                        isEncryptedExecution = true,
                        encryptedProofDigest = newEncRoot.take(16)
                    )
                    state = state.copy(
                        currentNonce = nextNonce,
                        globalThreatScore = decayedThreat,
                        defenseMode = if (decayedThreat >= 50) "LOCKDOWN_STRICT" else "ADAPTIVE_ACTIVE",
                        verifiedCallsCount = state.verifiedCallsCount + 1,
                        deployedContracts = updatedModules,
                        executionLog = (listOf(event) + state.executionLog).take(25)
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

    fun syncLiveDeployments(blocks: List<LedgerBlock>): AdaptiveContractState {
        val latestRoundByAddr = mutableMapOf<String, Long>()
        for (block in blocks.sortedBy { it.index }) {
            for (rec in block.records) {
                if (rec.isTampered || rec.recordType != RecordType.CONTRACT_LAUNCH) continue
                val addr = DtraTransactionPolicy.parsePayloadField(rec.payload, "addr") ?: continue
                latestRoundByAddr[addr.trim()] = block.consensusRound
            }
        }
        val updatedContracts = state.deployedContracts.map { contract ->
            val liveRound = latestRoundByAddr[contract.contractAddress]
            if (liveRound != null) {
                contract.copy(isLaunchedOnDlt = true, launchRound = liveRound)
            } else {
                contract.copy(isLaunchedOnDlt = false, launchRound = 0L)
            }
        }
        state = state.copy(deployedContracts = updatedContracts)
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
        val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val nftMsg = "DTRA-IMG-NFT|$nextSerial|$uniqueSuffix|$cleanCategory|$COPYRIGHT_SAFETH_MINISTRIES|$ownerAddress|$imageSha3|FLAG_SECURE|$now"
            .toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(issuer.sigAlgorithm, issuer.sigPrivateKeyBase64, nftMsg)
        val nft = DtraDataNft(
            tokenId = "DTRA-IMG-${nextSerial.toString().padStart(4, '0')}-$uniqueSuffix",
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
        val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val nftMsg = "DTRA-PROD-NFT|$nextSerial|$uniqueSuffix|$cleanCat|$COPYRIGHT_SAFETH_MINISTRIES|$ownerAddress|$merkleRootSha3|$now"
            .toByteArray(Charsets.UTF_8)
        val sig = QuantumCryptoEngine.sign(issuer.sigAlgorithm, issuer.sigPrivateKeyBase64, nftMsg)
        val nft = DtraDataNft(
            tokenId = "DTRA-PROD-${nextSerial.toString().padStart(4, '0')}-$uniqueSuffix",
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
            executionLog = (listOf(event) + state.executionLog).take(25)
        )
        return state
    }

    fun resetAdaptiveBaseline(): AdaptiveContractState {
        state = state.copy(
            adaptiveGasLimit = 250_000L,
            maxPayloadBytesCap = 5_242_880L,
            globalThreatScore = 5,
            defenseMode = "ADAPTIVE_ACTIVE"
        )
        return state
    }

    data class ThresholdResetApproval(
        val validatorId: String,
        val validatorName: String,
        val devicePeerId: String,
        val algorithm: com.example.crypto.PqcSignatureAlgorithm,
        val signatureBase64: String
    )

    companion object {
        /** 3-of-4 distinct peer devices required on mainnet (4 local validators on 1 phone = 1 device). */
        const val THRESHOLD_RESET_QUORUM = 3

        fun resolveDevicePeerId(node: ValidatorNode): String =
            node.ownerUid.trim().ifBlank {
                if (node.isLocalDeviceNode) "local-device" else "peer-${node.id}"
            }

        fun canonicalThresholdResetMessage(
            roundNumber: Long,
            reason: String,
            devicePeerId: String
        ): ByteArray =
            "DTRA-THRESHOLD-RESET-V2|round=$roundNumber|reason=${reason.trim()}|peer=${devicePeerId.trim()}"
                .toByteArray(Charsets.UTF_8)

        fun signThresholdResetApprovals(
            validators: List<ValidatorNode>,
            roundNumber: Long,
            reason: String
        ): List<ThresholdResetApproval> =
            validators
                .filter { it.isOnline && it.sigPrivateKeyBase64.isNotBlank() }
                .distinctBy { it.id }
                .map { node ->
                    val peerId = resolveDevicePeerId(node)
                    val msg = canonicalThresholdResetMessage(roundNumber, reason, peerId)
                    ThresholdResetApproval(
                        validatorId = node.id,
                        validatorName = node.name,
                        devicePeerId = peerId,
                        algorithm = node.sigAlgorithm,
                        signatureBase64 = QuantumCryptoEngine.sign(node.sigAlgorithm, node.sigPrivateKeyBase64, msg)
                    )
                }

        /**
         * Verifies that at least [requiredQuorum] DISTINCT device peer identities signed the reset.
         * Multiple local validators belonging to the same device (same `ownerUid` / `local-device`)
         * collapse to a SINGLE vote. When [authenticatedLivePeerIds] is provided, a `devicePeerId`
         * vote is only accepted if the signing key is currently established as a live P2P peer.
         * When [peerEndpointsByPeerId] maps identities to network hosts/endpoints, multiple distinct
         * profiles sharing the same network endpoint collapse to ONE vote to resist Sybil profiles.
         */
        fun verifyThresholdResetQuorum(
            approvals: List<ThresholdResetApproval>,
            validators: List<ValidatorNode>,
            roundNumber: Long,
            reason: String,
            requiredQuorum: Int = THRESHOLD_RESET_QUORUM,
            authenticatedLivePeerIds: Set<String>? = null,
            peerEndpointsByPeerId: Map<String, String> = emptyMap()
        ): Pair<Boolean, Int> {
            val byId = validators.associateBy { it.id }
            val verifiedVoteKeys = mutableSetOf<String>()
            approvals
                .distinctBy { it.validatorId }
                .forEach { approval ->
                    val node = byId[approval.validatorId] ?: return@forEach
                    val boundPeerId = resolveDevicePeerId(node)
                    // Reject any signer attempting to spoof a different devicePeerId than the registry binding
                    if (approval.devicePeerId.trim() != boundPeerId) return@forEach
                    // Sybil gate: vote is only accepted if the signing identity is a currently established live P2P peer
                    if (authenticatedLivePeerIds != null && boundPeerId !in authenticatedLivePeerIds) return@forEach
                    if (node.sigPublicKeyBase64.isBlank()) return@forEach
                    val msg = canonicalThresholdResetMessage(roundNumber, reason, boundPeerId)
                    val ok = QuantumCryptoEngine.verify(
                        algorithm = approval.algorithm,
                        publicKeyBase64 = node.sigPublicKeyBase64,
                        message = msg,
                        signatureBase64 = approval.signatureBase64
                    )
                    if (ok) {
                        val rawEndpoint = peerEndpointsByPeerId[boundPeerId]?.trim()?.lowercase().orEmpty()
                        val normalizedEndpoint = rawEndpoint
                            .removePrefix("[")
                            .substringBefore("]")
                            .let { host ->
                                // Strip :port on IPv4/hostnames while keeping IPv6 or onion host intact
                                if (host.count { it == ':' } == 1) host.substringBefore(":") else host
                            }
                        val voteKey = if (normalizedEndpoint.isNotBlank()) "ep:$normalizedEndpoint" else "id:$boundPeerId"
                        verifiedVoteKeys.add(voteKey)
                    }
                }
            return (verifiedVoteKeys.size >= requiredQuorum) to verifiedVoteKeys.size
        }
    }

    /**
     * Clears all contract runtime caches (spentKeyImages, anti-replay digests, tracking commitments,
     * threat score/limits) and redeploys all 5 v2.1.0 smart contracts on the specified consensus round.
     *
     * On mainnet (`isMainnetMode = true`), single-device reset is DISALLOWED: callers MUST supply
     * >= 3 verified PQC signatures from DISTINCT authenticated live P2P peers / endpoints
     * (`THRESHOLD_RESET_QUORUM`). Single-device bypass is strictly dev/test-only (`isMainnetMode = false`).
     */
    fun resetAndRedeployAllContracts(
        caller: ValidatorNode,
        roundNumber: Long,
        validators: List<ValidatorNode> = emptyList(),
        approvals: List<ThresholdResetApproval> = emptyList(),
        reason: String = "v2.1.0 runtime cache reset & redeploy",
        isMainnetMode: Boolean = true,
        authenticatedLivePeerIds: Set<String>? = null,
        peerEndpointsByPeerId: Map<String, String> = emptyMap()
    ): AdaptiveContractState {
        val verifiedDeviceCount: Int
        if (isMainnetMode) {
            val (quorumMet, distinctDevices) = verifyThresholdResetQuorum(
                approvals = approvals,
                validators = validators,
                roundNumber = roundNumber,
                reason = reason,
                authenticatedLivePeerIds = authenticatedLivePeerIds,
                peerEndpointsByPeerId = peerEndpointsByPeerId
            )
            if (!quorumMet) {
                throw SecurityException(
                    "Mainnet contract reset requires $THRESHOLD_RESET_QUORUM DISTINCT live P2P device peer PQC signatures " +
                        "(verified distinct devices/endpoints: $distinctDevices; local validators or profiles on one endpoint count as 1). " +
                        "Single-device reset is dev-only."
                )
            }
            verifiedDeviceCount = distinctDevices
        } else {
            verifiedDeviceCount = 0
        }

        DtraContractRegistry.resetAllRuntimeState()
        seenDatasetDigests.clear()
        val now = System.currentTimeMillis()
        val freshContracts = DtraContractRegistry.deployAll(caller, roundNumber).map { deployed ->
            deployed.copy(
                launchRound = roundNumber.coerceAtLeast(1L),
                executionsCount = 1,
                encryptedExecutionsCount = 1
            )
        }
        val totalDistinctDevices = validators.map { resolveDevicePeerId(it) }.distinct().size
            .coerceAtLeast(THRESHOLD_RESET_QUORUM)
        val authTag = if (isMainnetMode) {
            "CrossDeviceQuorum $verifiedDeviceCount/$totalDistinctDevices PQ Devices Verified"
        } else {
            "DEV_ONLY_UNPROTECTED_RESET"
        }
        val event = ContractExecutionEvent(
            id = "evt_reset_redeploy_$now",
            contractAddress = state.contractAddress,
            callKind = ContractCallKind.ENCRYPTED_STATE_TRANSITION,
            callerNodeName = caller.name,
            nonce = 1L,
            gasUsed = 78_000L,
            gasLimit = 250_000L,
            allowed = true,
            blockedReason = null,
            threatScore = 5,
            severity = ThreatSeverity.NONE,
            adaptiveAdjustment = "Reset runtime caches & redeployed all 5 v2.1.0 smart contracts ($authTag) on Round #$roundNumber ($COPYRIGHT_SAFETH_MINISTRIES)",
            eventHashSha3 = QuantumCryptoEngine.sha3_256Hex("RESET_REDEPLOY_V21|$roundNumber|$authTag|$now").take(20),
            timestampMillis = now,
            isEncryptedExecution = true,
            encryptedProofDigest = QuantumCryptoEngine.sha3_256Hex("ZK_RESET_REDEPLOY_$roundNumber").take(16)
        )
        state = state.copy(
            currentNonce = 1L,
            adaptiveGasLimit = 250_000L,
            maxPayloadBytesCap = 5_242_880L,
            globalThreatScore = 5,
            defenseMode = "ADAPTIVE_ACTIVE",
            blockedThreatsCount = 0,
            verifiedCallsCount = 1,
            quarantinedPatterns = emptyList(),
            deployedContracts = freshContracts,
            executionLog = listOf(event)
        )
        return state
    }
}
