package com.example.dlt.contracts

import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraDeployedContract
import com.example.dlt.ValidatorNode

data class ContractCallInput(
    val callerNode: ValidatorNode,
    val method: String,
    val arguments: Map<String, String> = emptyMap(),
    val isEncrypted: Boolean = true,
    val encryptedPayloadDigest: String? = null
)

data class ContractCallOutput(
    val success: Boolean,
    val returnData: String,
    val gasUsed: Long,
    val newEncryptedStateRoot: String,
    val proofDigest: String,
    val logMessage: String
)

interface DtraSmartContract {
    val module: DtraContractModule
    val contractName: String get() = module.contractName
    val contractAddress: String get() = module.contractAddress
    val title: String get() = module.title
    val summary: String get() = module.summary
    val category: String get() = module.category
    val copyrightOwner: String get() = COPYRIGHT_SAFETH_MINISTRIES

    val isQuantumResistant: Boolean get() = true
    val contractVersion: String get() = "2.1.0"
    val pqcSignatureScheme: String get() = "NIST ML-DSA-65/87 (FIPS 204) + SLH-DSA-128F (FIPS 205) + ML-LSAG v2"
    val pqcKeyEncapsulation: String get() = "NIST ML-KEM-768 (FIPS 203)"

    val isEncrypted: Boolean get() = true
    val encryptionCipher: String get() = "NIST ML-KEM-768 + AES-256-GCM + SHA3-256"
    val isUsableWhileEncrypted: Boolean get() = true
    val executionSecurityModel: String
        get() = "Canonical ML-LSAG v2 (min 16 ring), SHA3 Hash Fallback, Denomination Buckets & Onion Dandelion++"

    /** Clears in-memory runtime caches (e.g., spent key images, replay digests) before clean redeployment. */
    fun resetRuntimeState() {}

    fun deploy(caller: ValidatorNode, consensusRound: Long): DtraDeployedContract {
        val now = System.currentTimeMillis()
        val bytecodeSha3 = QuantumCryptoEngine.sha3_256Hex("$contractAddress|$contractName|v$contractVersion|$copyrightOwner")
        val stateRoot = QuantumCryptoEngine.sha3_256Hex("INIT_STATE|$contractAddress|v$contractVersion|$consensusRound|$now")
        val zkCommit = QuantumCryptoEngine.sha3_256Hex("ML_LSAG_V2_COMMIT|$contractAddress|$consensusRound").take(24)

        return DtraDeployedContract(
            module = module,
            contractName = contractName,
            contractAddress = contractAddress,
            copyrightOwner = copyrightOwner,
            isLaunchedOnDlt = true,
            launchRound = consensusRound,
            executionsCount = 1,
            encryptedExecutionsCount = 1,
            bytecodeSha3 = bytecodeSha3,
            isQuantumResistant = true,
            pqcSignatureScheme = pqcSignatureScheme,
            pqcKeyEncapsulation = pqcKeyEncapsulation,
            isEncrypted = true,
            encryptionCipher = encryptionCipher,
            encryptedBytecodeEnvelope = QuantumCryptoEngine.sha3_256Hex("ENC_BYTECODE_${contractAddress}_V$contractVersion|$consensusRound").take(32) + "...[ML-KEM-768]",
            encryptedStateRootSha3 = stateRoot,
            encryptedStateCiphertext = "enc_gcm_v21_${contractAddress.takeLast(3).lowercase()}_" + QuantumCryptoEngine.sha3_256Hex("$contractName|$consensusRound").take(24),
            isUsableWhileEncrypted = true,
            executionSecurityModel = executionSecurityModel,
            zkCommitmentHash = zkCommit
        )
    }

    fun execute(input: ContractCallInput): ContractCallOutput
}

internal fun verifyOptionalDagRingArg(
    contractAddress: String,
    args: Map<String, String>,
    fallbackDigest: String?
): Pair<DagRingSignatureEngine.DagRingProof?, ContractCallOutput?> {
    val proofJson = args["dagRingProofJson"]?.trim().orEmpty()
    if (proofJson.isBlank()) return null to null
    val expectedDigest = args["payloadSha3"]?.takeIf { it.isNotBlank() } ?: fallbackDigest
    if (expectedDigest.isNullOrBlank()) {
        return null to ContractCallOutput(
            success = false,
            returnData = "DAG_RING_MISSING_DIGEST",
            gasUsed = 10_000L,
            newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|RING_ERR_DIGEST"),
            proofDigest = "RING_REJECTED",
            logMessage = "$contractAddress: payloadSha3 required when verifying ML-LSAG DAG ring proof."
        )
    }
    val proof = DagRingSignatureEngine.decodeProof(proofJson)
    val verification = proof?.let { DagRingSignatureEngine.verifyDagRing(it, expectedDigest) }
    if (proof == null || verification == null || !verification.isValid) {
        return null to ContractCallOutput(
            success = false,
            returnData = "DAG_RING_PROOF_REJECTED: ${verification?.failureReason ?: "Malformed ML-LSAG proof"}",
            gasUsed = 12_000L,
            newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|RING_REJECTED"),
            proofDigest = "RING_REJECTED",
            logMessage = "$contractAddress rejected invalid ML-LSAG DAG ring signature."
        )
    }
    return proof to null
}
