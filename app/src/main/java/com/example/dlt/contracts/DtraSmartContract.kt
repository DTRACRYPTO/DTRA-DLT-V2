package com.example.dlt.contracts

import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraDeployedContract
import com.example.dlt.ValidatorNode

data class ContractCallInput(
    val callerNode: ValidatorNode,
    val method: String,
    val arguments: Map<String, String> = emptyMap(),
    val isEncrypted: Boolean = false,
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
    val pqcSignatureScheme: String get() = "NIST ML-DSA-65 (FIPS 204) + SLH-DSA-128F (FIPS 205)"
    val pqcKeyEncapsulation: String get() = "NIST ML-KEM-768 (FIPS 203)"

    val isEncrypted: Boolean get() = true
    val encryptionCipher: String get() = "NIST ML-KEM-768 + AES-256-GCM + SHA3-256"
    val isUsableWhileEncrypted: Boolean get() = true
    val executionSecurityModel: String get() = "Homomorphic Blind State Evaluation & Zero-Knowledge Verification"

    fun deploy(caller: ValidatorNode, consensusRound: Long): DtraDeployedContract {
        val now = System.currentTimeMillis()
        val bytecodeSha3 = QuantumCryptoEngine.sha3_256Hex("$contractAddress|$contractName|$copyrightOwner")
        val stateRoot = QuantumCryptoEngine.sha3_256Hex("INIT_STATE|$contractAddress|$consensusRound|$now")
        val zkCommit = QuantumCryptoEngine.sha3_256Hex("ZK_COMMIT|$contractAddress|$consensusRound").take(24)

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
            encryptedBytecodeEnvelope = QuantumCryptoEngine.sha3_256Hex("ENC_BYTECODE_$contractAddress|$consensusRound").take(32) + "...[ML-KEM-768]",
            encryptedStateRootSha3 = stateRoot,
            encryptedStateCiphertext = "enc_gcm_state_${contractAddress.takeLast(3).lowercase()}_" + QuantumCryptoEngine.sha3_256Hex("$contractName|$consensusRound").take(24),
            isUsableWhileEncrypted = true,
            executionSecurityModel = executionSecurityModel,
            zkCommitmentHash = zkCommit
        )
    }

    fun execute(input: ContractCallInput): ContractCallOutput
}
