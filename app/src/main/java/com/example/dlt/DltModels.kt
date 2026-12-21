package com.example.dlt

import com.example.crypto.PqcSignatureAlgorithm
import kotlinx.serialization.Serializable

const val COPYRIGHT_SAFETH_MINISTRIES = "© Safeth Ministries"

enum class ProductCategory(val displayName: String) {
    ELECTRONICS("Electronics"),
    TVS("TVs"),
    BOOKS("Books"),
    GAMES("Games"),
    AUDIO("Audio"),
    APPLIANCES("Appliances"),
    COLLECTIBLES("Collectibles")
}

enum class DataSourcePlatform(val displayName: String, val subtitle: String) {
    AMAZON("Amazon", "Order & Purchase History CSV"),
    EBAY("eBay", "Marketplace Activity CSV"),
    TEMU("Temu", "Order & Browsing Export CSV"),
    FACEBOOK("Facebook", "Ad & Activity Archive CSV"),
    SYSTEM("Product", "Physical & Digital Product Asset")
}

enum class RecordType(val label: String) {
    CSV_CONTRIBUTION("CSV -> SAFETH Cash Mint"),
    SAFETH_TRANSFER("SAFETH Cash Transfer"),
    ESCROW_LOCK("Escrow HTLC Lock (On Hold)"),
    ESCROW_TRACKING("Escrow Tracking Delivered"),
    ESCROW_FEEDBACK("Positive Feedback Verification"),
    ESCROW_RELEASE("Escrow PGP Release"),
    ESCROW_REFUND("Escrow Timelock Refund"),
    MARKET_LISTING("Product Marketplace Listing"),
    NFT_MINT("Product NFT Mint"),
    NFT_TRANSFER("Product NFT Transfer"),
    CONTRACT_LAUNCH("DTRA Smart Contract Launch"),
    TOKEN_LAUNCH("DTRA Token Genesis Launch"),
    TOKEN_MINT("DTRA Token Supply Mint"),
    TREASURY_SEND("Admin Treasury Token Distribution"),
    TOKEN_TRANSFER("Peer-to-Peer Token Transfer"),
    CONTRACT_CALL("DTRA Smart Contract Execution"),
    HASH_DELTA("HashDelta PQC State Proof"),
    CUSTOM_TOKEN_LAUNCH("DTRA Quantum Token Launch"),
    CUSTOM_TOKEN_MINT("DTRA Token Supply Mint (Issuer)"),
    DEX_ORDER_LIST("HashDelta DEX Order Listing"),
    DEX_ORDER_FILL("HashDelta DEX Order Fill"),
    DEX_ORDER_CANCEL("HashDelta DEX Order Cancel"),
    BUYER_LICENSE("CSV Exchange Bundle"),
    KEY_ATTESTATION("Key Attestation")
}

enum class ListingStatus(val label: String) {
    AVAILABLE("Available"),
    IN_ESCROW("In Escrow"),
    SOLD("Sold")
}

enum class EscrowStatus(val label: String) {
    FUNDED_LOCKED("On Hold • Awaiting Delivery"),
    DELIVERED_AWAITING_PGP("Delivered • Awaiting Feedback"),
    RELEASED_SETTLED("Positive Feedback • Released"),
    DISPUTED("Disputed • Held in Escrow"),
    REFUNDED("Refunded to Buyer")
}

data class MarketplaceItem(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val priceMicroSafeth: Long,
    val sellerName: String,
    val sellerAddress: String,
    val sellerPgpKeyId: String,
    val nftTokenId: String,
    val nftImagePath: String,
    val nftImageSha3: String,
    val nftSignaturePrefix: String,
    val status: ListingStatus,
    val createdAtMillis: Long,
    val sellerUid: String = "",
    val buyerUid: String = "",
    val nftImageBase64: String = "",
    val copyrightNotice: String = COPYRIGHT_SAFETH_MINISTRIES,
    val isAnonymous: Boolean = false
) {
    val priceSafeth: Double
        get() = priceMicroSafeth / 1000.0
}

data class EscrowTransaction(
    val id: String,
    val itemId: String,
    val itemTitle: String,
    val amountMicroSafeth: Long,
    val buyerAddress: String,
    val buyerPgpKeyId: String,
    val buyerPgpPublicKeyBase64: String,
    val buyerPgpPrivateKeyBase64: String,
    val buyerArmoredPublicKey: String,
    val sellerAddress: String,
    val sellerPgpKeyId: String,
    val arbitratorNodeName: String,
    val htlcHashLockSha3: String,
    val htlcPreimage: String,
    val nftTokenId: String,
    val nftImagePath: String,
    val nftImageSha3: String,
    val status: EscrowStatus,
    val buyerArmoredApproval: String?,
    val fundingBlockIndex: Int,
    val settlementBlockIndex: Int?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val buyerUid: String = "",
    val sellerUid: String = "",
    val trackingCarrier: String = "",
    val trackingNumber: String = "",
    val trackingStatus: String = "AWAITING_SHIPMENT",
    val deliveredAtMillis: Long = 0L,
    val feedbackRating: String = "",
    val feedbackStars: Int = 0,
    val feedbackComment: String = "",
    val feedbackLeftAtMillis: Long = 0L
) {
    val isTrackingDelivered: Boolean
        get() = trackingStatus == "DELIVERED" ||
            status == EscrowStatus.DELIVERED_AWAITING_PGP ||
            status == EscrowStatus.RELEASED_SETTLED

    val isTrackingDeleted: Boolean
        get() = trackingStatus == "DELETED_ON_POSITIVE_FEEDBACK"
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
    val kemFingerprint: String,
    val ownerUid: String = "",
    val ownerLabel: String = "",
    val isLocalDeviceNode: Boolean = true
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
    val isTampered: Boolean = false,
    val isPrivate: Boolean = false,
    val encryptedPayload: String? = null,
    val roundDocId: String = "",
    val dagRingProofJson: String? = null,
    val keyImage: String? = null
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
    val recordFailures: List<RecordAuditFailure>,
    val ringProofCount: Int = 0,
    val validRingProofCount: Int = 0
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
    val summaryMessage: String,
    val totalRingProofs: Int = 0,
    val validRingProofs: Int = 0,
    val uniqueKeyImagesCount: Int = 0,
    val duplicateKeyImageDetected: Boolean = false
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
