package com.example.dlt

import com.example.crypto.PqcSignatureAlgorithm
import kotlinx.serialization.Serializable

enum class DataSourcePlatform(val displayName: String, val subtitle: String) {
    AMAZON("Amazon", "Order & Purchase History CSV"),
    EBAY("eBay", "Marketplace Activity CSV"),
    TEMU("Temu", "Order & Browsing Export CSV"),
    FACEBOOK("Facebook", "Ad & Activity Archive CSV"),
    SYSTEM("System", "Protocol Governance Event")
}

enum class RecordType(val label: String) {
    CSV_CONTRIBUTION("CSV Data Mint (SAFETH)"),
    SAFETH_TRANSFER("SAFETH Cash Transfer"),
    NFT_MINT("PQC Dataset NFT Mint"),
    NFT_TRANSFER("PQC NFT Transfer"),
    BUYER_LICENSE("Buyer Dataset Purchase"),
    KEY_ATTESTATION("Key Attestation")
}

data class ValidatorNode(
    val id: String,
    val name: String,
    val role: String,
    val isOnline: Boolean,
    val sigAlgorithm: PqcSignatureAlgorithm,
    val sigPublicKeyBase64: String,
    val sigPrivateKeyBase64: String,
    val sigFingerprint: String,
    val kemPublicKeyBase64: String,
    val kemPrivateKeyBase64: String,
    val kemFingerprint: String
)

data class LedgerRecord(
    val id: String,
    val blockIndex: Int,
    val recordType: RecordType,
    val dataSource: DataSourcePlatform,
    val subject: String,
    val payload: String,
    val payloadSha3: String,
    val rowCount: Int,
    val dataBytes: Long,
    val contributionCredits: Long, // stored in micro-SAFETH (1_000 = 1.000 SAFETH)
    val sanitizedColumns: String,
    val signerNodeId: String,
    val signerNodeName: String,
    val pqcAlgorithm: PqcSignatureAlgorithm,
    val signatureBase64: String,
    val timestampMillis: Long,
    val merkleIndex: Int,
    val isTampered: Boolean = false
) {
    val safethAmount: Double
        get() = contributionCredits / 1000.0
}

@Serializable
data class QuorumVote(
    val nodeId: String,
    val nodeName: String,
    val algorithm: String,
    val signatureBase64: String
)

data class LedgerBlock(
    val index: Int,
    val consensusRound: Long,
    val previousHash: String,
    val otherParentHash: String,
    val merkleRoot: String,
    val blockHash: String,
    val proposerNodeId: String,
    val proposerNodeName: String,
    val quorumVotes: List<QuorumVote>,
    val kemEnvelopeDigest: String,
    val kemEncapsulationBytes: Int,
    val timestampMillis: Long,
    val consensusTimestampMillis: Long,
    val records: List<LedgerRecord>
) {
    val totalContributionCredits: Long
        get() = records.filter { it.recordType == RecordType.CSV_CONTRIBUTION }
            .sumOf { it.contributionCredits }

    val totalSafethMinted: Double
        get() = totalContributionCredits / 1000.0

    val totalDataBytes: Long
        get() = records.sumOf { it.dataBytes }

    val totalRows: Int
        get() = records.sumOf { it.rowCount }
}

data class CsvParsePreview(
    val fileName: String,
    val platform: DataSourcePlatform,
    val rowCount: Int,
    val columnCount: Int,
    val dataBytes: Long,
    val headers: List<String>,
    val redactedPiiColumns: List<String>,
    val estimatedCredits: Long, // micro-SAFETH (1_000 = 1.000 SAFETH)
    val payloadSha3: String,
    val sanitizedSummaryPayload: String
) {
    val estimatedSafeth: Double
        get() = estimatedCredits / 1000.0
}

data class BuyerDatasetPackage(
    val platform: DataSourcePlatform,
    val contributionCount: Int,
    val totalRows: Int,
    val totalBytes: Long,
    val latestMerkleRoot: String,
    val priceSafeth: Double,
    val recordIds: List<String>
)

data class BuyerEncryptedBundleResult(
    val platform: DataSourcePlatform,
    val totalRows: Int,
    val totalBytes: Long,
    val priceSafeth: Double,
    val encapsulationBytes: Int,
    val encryptedPayloadBytes: Int,
    val sharedSecretSha3: String,
    val verifiedByBuyerDecap: Boolean,
    val bundleSha3: String
)

data class RecordAuditFailure(
    val recordId: String,
    val subject: String,
    val reason: String
)

data class BlockAuditResult(
    val blockIndex: Int,
    val consensusRound: Long,
    val blockHash: String,
    val linkValid: Boolean,
    val headerHashValid: Boolean,
    val merkleRootValid: Boolean,
    val allRecordSignaturesValid: Boolean,
    val quorumValid: Boolean,
    val validVoteCount: Int,
    val totalVoteCount: Int,
    val recordFailures: List<RecordAuditFailure>
) {
    val isBlockValid: Boolean
        get() = linkValid && headerHashValid && merkleRootValid && allRecordSignaturesValid && quorumValid
}

data class ChainAuditReport(
    val auditedAtMillis: Long,
    val totalBlocks: Int,
    val totalRecords: Int,
    val isChainValid: Boolean,
    val blockResults: List<BlockAuditResult>,
    val summaryMessage: String
)

data class KemHandshakeResult(
    val senderNodeName: String,
    val receiverNodeName: String,
    val encapsulationBytes: Int,
    val ciphertextBytes: Int,
    val sharedSecretSha3: String,
    val decryptedVerified: Boolean,
    val durationMs: Double,
    val samplePayloadEcho: String
)

fun formatSafeth(microSafeth: Long): String = "${"%.3f".format(microSafeth / 1000.0)} SAFETH"

fun formatSafethAmount(amount: Double): String = "${"%.3f".format(amount)} SAFETH"
