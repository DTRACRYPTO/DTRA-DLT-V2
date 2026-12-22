package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "validators")
data class ValidatorEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val isOnline: Boolean,
    val sigAlgorithm: String,
    val sigPublicKeyBase64: String,
    val sigPrivateKeyBase64: String,
    val sigFingerprint: String,
    val kemPublicKeyBase64: String,
    val kemPrivateKeyBase64: String,
    val kemFingerprint: String,
    val ownerUid: String = "",
    val ownerLabel: String = ""
)

@Entity(tableName = "blocks")
data class BlockEntity(
    @PrimaryKey val index: Int,
    val consensusRound: Long,
    val previousHash: String,
    val otherParentHash: String,
    val merkleRoot: String,
    val blockHash: String,
    val proposerNodeId: String,
    val proposerNodeName: String,
    val quorumVotesJson: String,
    val kemEnvelopeDigest: String,
    val kemEncapsulationBytes: Int,
    val timestampMillis: Long,
    val consensusTimestampMillis: Long
)

@Entity(tableName = "records")
data class RecordEntity(
    @PrimaryKey val id: String,
    val blockIndex: Int,
    val recordType: String,
    val dataSource: String,
    val subject: String,
    val payload: String,
    val originalPayload: String?,
    val payloadSha3: String,
    val rowCount: Int,
    val dataBytes: Long,
    val contributionCredits: Long,
    val sanitizedColumns: String,
    val signerNodeId: String,
    val signerNodeName: String,
    val pqcAlgorithm: String,
    val signatureBase64: String,
    val timestampMillis: Long,
    val merkleIndex: Int,
    val isPrivate: Boolean = false,
    val encryptedPayload: String? = null,
    val dagRingProofJson: String? = null,
    val keyImage: String? = null
)

@Entity(tableName = "marketplace_items")
data class MarketplaceItemEntity(
    @PrimaryKey val id: String,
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
    val status: String,
    val createdAtMillis: Long,
    val copyrightNotice: String = "© Safeth Ministries",
    val isAnonymous: Boolean = false,
    val sellerUid: String = "",
    val buyerUid: String = ""
)

@Entity(tableName = "escrow_transactions")
data class EscrowEntity(
    @PrimaryKey val id: String,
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
    val status: String,
    val buyerArmoredApproval: String?,
    val fundingBlockIndex: Int,
    val settlementBlockIndex: Int?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val trackingCarrier: String = "",
    val trackingNumber: String = "",
    val trackingStatus: String = "AWAITING_SHIPMENT",
    val deliveredAtMillis: Long = 0L,
    val feedbackRating: String = "",
    val feedbackStars: Int = 0,
    val feedbackComment: String = "",
    val feedbackLeftAtMillis: Long = 0L,
    val buyerUid: String = "",
    val sellerUid: String = ""
)

@Entity(tableName = "dtra_nfts")
data class NftEntity(
    @PrimaryKey val tokenId: String,
    val serialNumber: Long,
    val dappOrigin: String,
    val platform: String,
    val title: String,
    val ownerAddress: String,
    val merkleRootSha3: String,
    val rowCount: Int,
    val dataBytes: Long,
    val pqcSignaturePrefix: String,
    val mintedAtMillis: Long,
    val isImageNft: Boolean,
    val imagePath: String?,
    val imageSha3: String?,
    val screenshotProtected: Boolean,
    val productCategory: String = "Electronics",
    val copyrightNotice: String = "© Safeth Ministries"
)

@Entity(tableName = "token_purchases")
data class TokenPurchaseEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val orderReference: String,
    val targetToken: String,
    val paymentRail: String,
    val txHash: String,
    val recipientAddress: String,
    val nativeAmountPaid: String,
    val tokenAmountDisplay: String,
    val usdEstimate: Double,
    val confirmations: Int,
    val status: String,
    val explorerUrl: String,
    val verifiedAtMillis: Long
)

@Entity(tableName = "p2p_peers")
data class P2pPeerEntity(
    @PrimaryKey val peerId: String,
    val displayName: String,
    val walletAddress: String,
    val pgpKeyId: String,
    val pgpPublicKeyBase64: String = "",
    val kemPublicKeyBase64: String = "",
    val ringPublicKeyBase64: String = "",
    val host: String = "",
    val port: Int = 0,
    val isOnline: Boolean = true,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "wallet_balances",
    indices = [
        Index(name = "idx_wallet_balances_owner_uid", value = ["ownerUid"]),
        Index(name = "idx_wallet_balances_wallet_address", value = ["walletAddress"]),
        Index(name = "idx_wallet_balances_symbol", value = ["symbol"])
    ]
)
data class WalletBalanceEntity(
    @PrimaryKey val balanceKey: String,
    val ownerUid: String,
    val walletAddress: String,
    val displayName: String,
    val symbol: String,
    val wholeUnits: String,
    val tenThousandthsUnits: String,
    val formattedCompact: String,
    val isAdminWallet: Boolean,
    val lastLedgerRound: Long,
    val stateRootSha3: String,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "balance_ledger_entries",
    indices = [
        Index(name = "idx_ledger_entries_account_id", value = ["accountId"]),
        Index(name = "idx_ledger_entries_wallet_address", value = ["walletAddress"]),
        Index(name = "idx_ledger_entries_record_id", value = ["recordId"]),
        Index(name = "idx_ledger_entries_symbol", value = ["symbol"])
    ]
)
data class BalanceLedgerEntryEntity(
    @PrimaryKey val entryId: String,
    val recordId: String,
    val blockIndex: Int,
    val consensusRound: Long,
    val accountId: String,
    val walletAddress: String,
    val displayName: String,
    val symbol: String,
    val deltaTenThousandths: String,
    val balanceAfterTenThousandths: String,
    val counterpartyAddress: String,
    val entryType: String,
    val memo: String,
    val timestampMillis: Long
)
