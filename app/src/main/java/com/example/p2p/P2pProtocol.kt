package com.example.p2p

import android.net.Uri
import com.example.crypto.ArmoredPgpEncryptedMessage
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.TrackingCommitment
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraDataNft
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.QuorumVote
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val DTRA_SHARED_NETWORK_ID = "dtra-pqc-p2p-mainnet-v1"

fun anonymousZkSellerAlias(seed: String): String {
    val hash = QuantumCryptoEngine.sha3_256Hex("ZK-SELLER|$seed").take(8).uppercase()
    return "AnonPeer-$hash"
}

fun anonymousZkSellerAddress(seed: String): String {
    val hash = QuantumCryptoEngine.sha3_256Hex("ZK-ADDR|$seed").take(14)
    return "dtra-pq1zk$hash"
}

@Serializable
data class PeerWalletSummary(
    val userId: String,
    val displayName: String,
    val walletAddress: String,
    val pgpKeyId: String,
    val pgpPublicKeyBase64: String = "",
    val kemPublicKeyBase64: String = "",
    val ringPublicKeyBase64: String = "",
    val isOnline: Boolean = true,
    val host: String = "",
    val port: Int = 0,
    val lastSeenMillis: Long = System.currentTimeMillis(),
    val isDirectTcpConnected: Boolean = false
)

@Serializable
data class P2pValidatorDto(
    val id: String,
    val name: String,
    val role: String,
    val isOnline: Boolean,
    val sigAlgorithm: String,
    val sigPublicKeyBase64: String,
    val sigFingerprint: String,
    val kemPublicKeyBase64: String,
    val kemFingerprint: String,
    val ownerUid: String,
    val ownerLabel: String
) {
    fun toDomain(localUid: String, localPrivateMap: Map<String, Pair<String, String>> = emptyMap()): ValidatorNode {
        val localPriv = localPrivateMap[id]
        val hasLocalKeys = localPriv != null && ownerUid == localUid
        return ValidatorNode(
            id = id,
            name = name,
            role = role,
            isOnline = isOnline,
            sigAlgorithm = runCatching { PqcSignatureAlgorithm.valueOf(sigAlgorithm) }
                .getOrDefault(PqcSignatureAlgorithm.ML_DSA_65),
            sigPublicKeyBase64 = sigPublicKeyBase64,
            sigPrivateKeyBase64 = if (hasLocalKeys) localPriv!!.first else "",
            sigFingerprint = sigFingerprint,
            kemPublicKeyBase64 = kemPublicKeyBase64,
            kemPrivateKeyBase64 = if (hasLocalKeys) localPriv!!.second else "",
            kemFingerprint = kemFingerprint,
            ownerUid = ownerUid,
            ownerLabel = ownerLabel,
            isLocalDeviceNode = hasLocalKeys
        )
    }

    companion object {
        fun fromDomain(node: ValidatorNode): P2pValidatorDto = P2pValidatorDto(
            id = node.id,
            name = node.name,
            role = node.role,
            isOnline = node.isOnline,
            sigAlgorithm = node.sigAlgorithm.name,
            sigPublicKeyBase64 = node.sigPublicKeyBase64,
            sigFingerprint = node.sigFingerprint,
            kemPublicKeyBase64 = node.kemPublicKeyBase64,
            kemFingerprint = node.kemFingerprint,
            ownerUid = node.ownerUid,
            ownerLabel = node.ownerLabel
        )
    }
}

@Serializable
data class P2pRecordDto(
    val id: String,
    val blockIndex: Int,
    val recordType: String,
    val dataSource: String,
    val subject: String,
    val payload: String,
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
    val roundDocId: String = "",
    val dagRingProofJson: String? = null,
    val keyImage: String? = null
) {
    fun toDomain(): LedgerRecord = LedgerRecord(
        id = id,
        blockIndex = blockIndex,
        recordType = runCatching { RecordType.valueOf(recordType) }.getOrDefault(RecordType.CSV_CONTRIBUTION),
        dataSource = runCatching { DataSourcePlatform.valueOf(dataSource) }.getOrDefault(DataSourcePlatform.SYSTEM),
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
        isTampered = false,
        isPrivate = isPrivate,
        encryptedPayload = encryptedPayload,
        roundDocId = roundDocId,
        dagRingProofJson = dagRingProofJson,
        keyImage = keyImage
    )

    companion object {
        fun fromDomain(record: LedgerRecord): P2pRecordDto = P2pRecordDto(
            id = record.id,
            blockIndex = record.blockIndex,
            recordType = record.recordType.name,
            dataSource = record.dataSource.name,
            subject = record.subject,
            payload = record.payload,
            payloadSha3 = record.payloadSha3,
            rowCount = record.rowCount,
            dataBytes = record.dataBytes,
            contributionCredits = record.contributionCredits,
            sanitizedColumns = record.sanitizedColumns,
            signerNodeId = record.signerNodeId,
            signerNodeName = record.signerNodeName,
            pqcAlgorithm = record.pqcAlgorithm.name,
            signatureBase64 = record.signatureBase64,
            timestampMillis = record.timestampMillis,
            merkleIndex = record.merkleIndex,
            isPrivate = record.isPrivate,
            encryptedPayload = record.encryptedPayload,
            roundDocId = record.roundDocId,
            dagRingProofJson = record.dagRingProofJson,
            keyImage = record.keyImage
        )
    }
}

@Serializable
data class P2pBlockDto(
    val index: Int,
    val consensusRound: Long,
    val previousHash: String,
    val otherParentHash: String,
    val merkleRoot: String,
    val blockHash: String,
    val proposerNodeId: String,
    val proposerNodeName: String,
    val quorumVotes: List<QuorumVote> = emptyList(),
    val kemEnvelopeDigest: String,
    val kemEncapsulationBytes: Int,
    val timestampMillis: Long,
    val consensusTimestampMillis: Long,
    val records: List<P2pRecordDto> = emptyList()
) {
    fun toDomain(): LedgerBlock = LedgerBlock(
        index = index,
        consensusRound = consensusRound,
        previousHash = previousHash,
        otherParentHash = otherParentHash,
        merkleRoot = merkleRoot,
        blockHash = blockHash,
        proposerNodeId = proposerNodeId,
        proposerNodeName = proposerNodeName,
        quorumVotes = quorumVotes,
        kemEnvelopeDigest = kemEnvelopeDigest,
        kemEncapsulationBytes = kemEncapsulationBytes,
        timestampMillis = timestampMillis,
        consensusTimestampMillis = consensusTimestampMillis,
        records = records.map { it.toDomain() }
    )

    companion object {
        fun fromDomain(block: LedgerBlock): P2pBlockDto = P2pBlockDto(
            index = block.index,
            consensusRound = block.consensusRound,
            previousHash = block.previousHash,
            otherParentHash = block.otherParentHash,
            merkleRoot = block.merkleRoot,
            blockHash = block.blockHash,
            proposerNodeId = block.proposerNodeId,
            proposerNodeName = block.proposerNodeName,
            quorumVotes = block.quorumVotes,
            kemEnvelopeDigest = block.kemEnvelopeDigest,
            kemEncapsulationBytes = block.kemEncapsulationBytes,
            timestampMillis = block.timestampMillis,
            consensusTimestampMillis = block.consensusTimestampMillis,
            records = block.records.map { P2pRecordDto.fromDomain(it) }
        )
    }
}

@Serializable
data class P2pMarketplaceItemDto(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val priceMicroSafeth: Long,
    val sellerName: String,
    val sellerAddress: String,
    val sellerUid: String,
    val sellerPgpKeyId: String,
    val nftTokenId: String,
    val nftImageSha3: String,
    val nftSignaturePrefix: String,
    val nftImageBase64: String = "",
    val copyrightNotice: String = COPYRIGHT_SAFETH_MINISTRIES,
    val status: String = ListingStatus.AVAILABLE.name,
    val isAnonymous: Boolean = true,
    val createdAtMillis: Long
) {
    fun toDomain(resolvedImagePath: String): MarketplaceItem {
        val seed = sellerUid.ifBlank { id }
        val maskedSeller = if (isAnonymous) "Anonymous ZK Peer" else sellerName
        val maskedAddr = if (isAnonymous) anonymousZkSellerAddress(seed) else sellerAddress
        return MarketplaceItem(
            id = id,
            title = title,
            description = description,
            category = category,
            priceMicroSafeth = priceMicroSafeth,
            sellerName = maskedSeller,
            sellerAddress = maskedAddr,
            sellerPgpKeyId = sellerPgpKeyId,
            nftTokenId = nftTokenId,
            nftImagePath = resolvedImagePath,
            nftImageSha3 = nftImageSha3,
            nftSignaturePrefix = nftSignaturePrefix,
            status = runCatching { ListingStatus.valueOf(status) }.getOrDefault(ListingStatus.AVAILABLE),
            createdAtMillis = createdAtMillis,
            sellerUid = sellerUid,
            nftImageBase64 = nftImageBase64,
            copyrightNotice = copyrightNotice,
            isAnonymous = isAnonymous
        )
    }

    companion object {
        fun fromDomain(item: MarketplaceItem, imageBase64: String = item.nftImageBase64): P2pMarketplaceItemDto {
            val seed = item.sellerUid.ifBlank { item.id }
            val pubName = if (item.isAnonymous) "Anonymous ZK Peer" else item.sellerName
            val pubAddr = if (item.isAnonymous) {
                if (item.sellerAddress.startsWith("dtra-pq1zk")) item.sellerAddress else anonymousZkSellerAddress(seed)
            } else {
                item.sellerAddress
            }
            return P2pMarketplaceItemDto(
                id = item.id,
                title = item.title,
                description = item.description,
                category = item.category,
                priceMicroSafeth = item.priceMicroSafeth,
                sellerName = pubName,
                sellerAddress = pubAddr,
                sellerUid = item.sellerUid,
                sellerPgpKeyId = item.sellerPgpKeyId,
                nftTokenId = item.nftTokenId,
                nftImageSha3 = item.nftImageSha3,
                nftSignaturePrefix = item.nftSignaturePrefix,
                nftImageBase64 = imageBase64,
                copyrightNotice = item.copyrightNotice,
                status = item.status.name,
                isAnonymous = item.isAnonymous,
                createdAtMillis = item.createdAtMillis
            )
        }
    }
}

@Serializable
data class P2pEscrowDto(
    val id: String,
    val itemId: String,
    val itemTitle: String,
    val amountMicroSafeth: Long,
    val buyerAddress: String,
    val buyerUid: String,
    val buyerPgpKeyId: String,
    val buyerPgpPublicKeyBase64: String,
    val sellerAddress: String,
    val sellerUid: String,
    val sellerPgpKeyId: String,
    val arbitratorNodeName: String,
    val htlcHashLockSha3: String,
    val htlcPreimage: String,
    val nftTokenId: String,
    val nftImageSha3: String,
    val status: String,
    val buyerArmoredApproval: String? = null,
    val fundingBlockIndex: Int = -1,
    val settlementBlockIndex: Int? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val trackingCarrier: String = "",
    val trackingNumber: String = "",
    val trackingHashSha3: String = "",
    val encryptedTrackingEnvelopeJson: String = "",
    val trackingStatus: String = "AWAITING_SHIPMENT",
    val deliveredAtMillis: Long = 0L,
    val feedbackRating: String = "",
    val feedbackStars: Int = 0,
    val feedbackComment: String = "",
    val feedbackLeftAtMillis: Long = 0L
) {
    fun toDomain(localUid: String, itemImagePath: String = ""): EscrowTransaction {
        val visiblePreimage = if (buyerUid == localUid || status == EscrowStatus.RELEASED_SETTLED.name) {
            htlcPreimage
        } else {
            ""
        }
        return EscrowTransaction(
            id = id,
            itemId = itemId,
            itemTitle = itemTitle,
            amountMicroSafeth = amountMicroSafeth,
            buyerAddress = buyerAddress,
            buyerPgpKeyId = buyerPgpKeyId,
            buyerPgpPublicKeyBase64 = buyerPgpPublicKeyBase64,
            buyerPgpPrivateKeyBase64 = "",
            buyerArmoredPublicKey = "",
            sellerAddress = sellerAddress,
            sellerPgpKeyId = sellerPgpKeyId,
            arbitratorNodeName = arbitratorNodeName,
            htlcHashLockSha3 = htlcHashLockSha3,
            htlcPreimage = visiblePreimage,
            nftTokenId = nftTokenId,
            nftImagePath = itemImagePath,
            nftImageSha3 = nftImageSha3,
            status = runCatching { EscrowStatus.valueOf(status) }.getOrDefault(EscrowStatus.FUNDED_LOCKED),
            buyerArmoredApproval = buyerArmoredApproval,
            fundingBlockIndex = fundingBlockIndex,
            settlementBlockIndex = settlementBlockIndex,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
            buyerUid = buyerUid,
            sellerUid = sellerUid,
            trackingCarrier = trackingCarrier,
            trackingNumber = trackingNumber,
            trackingStatus = trackingStatus,
            deliveredAtMillis = deliveredAtMillis,
            feedbackRating = feedbackRating,
            feedbackStars = feedbackStars,
            feedbackComment = feedbackComment,
            feedbackLeftAtMillis = feedbackLeftAtMillis
        )
    }

    companion object {
        fun fromDomain(escrow: EscrowTransaction): P2pEscrowDto {
            val isTrackingPurged = escrow.status == EscrowStatus.RELEASED_SETTLED ||
                escrow.trackingStatus == "DELETED_ON_POSITIVE_FEEDBACK"
            val committedHash = if (!isTrackingPurged && escrow.trackingNumber.isNotBlank()) {
                TrackingCommitment.commitSha3(
                    trackingNumber = escrow.trackingNumber,
                    saltHex = "escrow_v1|${escrow.id}"
                )
            } else {
                ""
            }
            return P2pEscrowDto(
                id = escrow.id,
                itemId = escrow.itemId,
                itemTitle = escrow.itemTitle,
                amountMicroSafeth = escrow.amountMicroSafeth,
                buyerAddress = escrow.buyerAddress,
                buyerUid = escrow.buyerUid,
                buyerPgpKeyId = escrow.buyerPgpKeyId,
                buyerPgpPublicKeyBase64 = escrow.buyerPgpPublicKeyBase64,
                sellerAddress = escrow.sellerAddress,
                sellerUid = escrow.sellerUid,
                sellerPgpKeyId = escrow.sellerPgpKeyId,
                arbitratorNodeName = escrow.arbitratorNodeName,
                htlcHashLockSha3 = escrow.htlcHashLockSha3,
                htlcPreimage = if (escrow.status == EscrowStatus.RELEASED_SETTLED) escrow.htlcPreimage else "",
                nftTokenId = escrow.nftTokenId,
                nftImageSha3 = escrow.nftImageSha3,
                status = escrow.status.name,
                buyerArmoredApproval = escrow.buyerArmoredApproval,
                fundingBlockIndex = escrow.fundingBlockIndex,
                settlementBlockIndex = escrow.settlementBlockIndex,
                createdAtMillis = escrow.createdAtMillis,
                updatedAtMillis = escrow.updatedAtMillis,
                trackingCarrier = if (isTrackingPurged) "" else escrow.trackingCarrier,
                // P2-8: Never expose plaintext tracking numbers on public P2P wire snapshots;
                // once positive feedback settles escrow, strip all tracking metadata completely.
                trackingNumber = "",
                trackingHashSha3 = committedHash,
                encryptedTrackingEnvelopeJson = "",
                trackingStatus = if (isTrackingPurged) "DELETED_ON_POSITIVE_FEEDBACK" else escrow.trackingStatus,
                deliveredAtMillis = if (isTrackingPurged) 0L else escrow.deliveredAtMillis,
                feedbackRating = escrow.feedbackRating,
                feedbackStars = escrow.feedbackStars,
                feedbackComment = escrow.feedbackComment,
                feedbackLeftAtMillis = escrow.feedbackLeftAtMillis
            )
        }
    }
}

@Serializable
data class P2pNftDto(
    val tokenId: String,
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
    val imageSha3: String?,
    val nftImageBase64: String = "",
    val screenshotProtected: Boolean = true,
    val productCategory: String = "Electronics",
    val copyrightNotice: String = COPYRIGHT_SAFETH_MINISTRIES
) {
    fun toDomain(resolvedImagePath: String): DtraDataNft = DtraDataNft(
        tokenId = tokenId,
        serialNumber = serialNumber,
        dappOrigin = dappOrigin,
        platform = runCatching { DataSourcePlatform.valueOf(platform) }.getOrDefault(DataSourcePlatform.SYSTEM),
        title = title,
        ownerAddress = ownerAddress,
        merkleRootSha3 = merkleRootSha3,
        rowCount = rowCount,
        dataBytes = dataBytes,
        pqcSignaturePrefix = pqcSignaturePrefix,
        mintedAtMillis = mintedAtMillis,
        isImageNft = isImageNft,
        imagePath = resolvedImagePath,
        imageSha3 = imageSha3,
        screenshotProtected = screenshotProtected,
        productCategory = productCategory,
        copyrightNotice = copyrightNotice
    )

    companion object {
        fun fromDomain(nft: DtraDataNft, imageBase64: String = ""): P2pNftDto = P2pNftDto(
            tokenId = nft.tokenId,
            serialNumber = nft.serialNumber,
            dappOrigin = nft.dappOrigin,
            platform = nft.platform.name,
            title = nft.title,
            ownerAddress = nft.ownerAddress,
            merkleRootSha3 = nft.merkleRootSha3,
            rowCount = nft.rowCount,
            dataBytes = nft.dataBytes,
            pqcSignaturePrefix = nft.pqcSignaturePrefix,
            mintedAtMillis = nft.mintedAtMillis,
            isImageNft = nft.isImageNft,
            imageSha3 = nft.imageSha3,
            nftImageBase64 = imageBase64,
            screenshotProtected = nft.screenshotProtected,
            productCategory = nft.productCategory,
            copyrightNotice = nft.copyrightNotice
        )
    }
}

@Serializable
data class P2pNetworkSnapshot(
    val networkId: String = DTRA_SHARED_NETWORK_ID,
    val senderPeerId: String,
    val senderLabel: String,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val validators: List<P2pValidatorDto> = emptyList(),
    val blocks: List<P2pBlockDto> = emptyList(),
    val marketplaceItems: List<P2pMarketplaceItemDto> = emptyList(),
    val escrows: List<P2pEscrowDto> = emptyList(),
    val nfts: List<P2pNftDto> = emptyList(),
    val peerWallets: List<PeerWalletSummary> = emptyList()
)

@Serializable
data class ChatWipeSignal(
    val messageId: String,
    val senderPeerId: String,
    val recipientPeerId: String,
    val wipeAllThread: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Serializable
sealed class P2pWireEnvelope {
    @Serializable
    @SerialName("hello")
    data class Hello(
        val networkId: String = DTRA_SHARED_NETWORK_ID,
        val peer: PeerWalletSummary,
        val listenPort: Int
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("snapshot_req")
    data class SnapshotRequest(
        val senderPeerId: String
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("snapshot_res")
    data class SnapshotResponse(
        val snapshot: P2pNetworkSnapshot
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("dandelion_stem")
    data class DandelionStemRelay(
        val packetId: String,
        val remainingStemHops: Int,
        // P1-6: Rotating per-hop rendezvous tag replaces originPeerId (zero origin IP/ID in packet)
        val rendezvousTag: String = "",
        val hopDelayMs: Long = 0L,
        val bucketSize: Int = 0,
        val snapshot: P2pNetworkSnapshot
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("fluff_broadcast")
    data class FluffLedgerBroadcast(
        val packetId: String,
        val snapshot: P2pNetworkSnapshot
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("pgp_chat_msg")
    data class EncryptedChatMessage(
        val packetId: String,
        val armoredMessage: ArmoredPgpEncryptedMessage
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("chat_wipe_signal")
    data class ChatWipe(
        val signal: ChatWipeSignal
    ) : P2pWireEnvelope()

    @Serializable
    @SerialName("decoy_cover")
    data class DecoyCover(
        val packetId: String,
        val epochBucket: Long,
        val padding: String
    ) : P2pWireEnvelope()
}

enum class TransportPrivacyPolicy(
    val storageKey: String,
    val label: String,
    val shortBadge: String,
    val description: String
) {
    STRICT_SOVEREIGN(
        storageKey = "STRICT_SOVEREIGN",
        label = "Strict Sovereign (Fail-Closed)",
        shortBadge = "STRICT LOCK",
        description = "Blocks all WAN & LAN sockets, clear-net broadcasts, and bare .onion invites unless Tor/I2P SOCKS5 is verified active."
    ),
    LAN_AIRGAP_ONLY(
        storageKey = "LAN_AIRGAP_ONLY",
        label = "Local LAN Air-Gap",
        shortBadge = "LAN ONLY",
        description = "Allows RFC1918 local Wi-Fi peers and offline key QR exchange; blocks public WAN clear-net traffic when Tor/I2P is offline."
    ),
    PERMISSIVE_CLEARNET_OVERRIDE(
        storageKey = "PERMISSIVE_CLEARNET_OVERRIDE",
        label = "Clear-Net Override (IP Exposed)",
        shortBadge = "IP EXPOSED",
        description = "Explicit opt-in override allowing direct clear-net TCP when Tor/I2P is offline. Links your real IP to peer relays."
    );

    companion object {
        fun fromStorageKey(raw: String?): TransportPrivacyPolicy =
            entries.firstOrNull { it.storageKey.equals(raw?.trim(), ignoreCase = true) }
                ?: STRICT_SOVEREIGN
    }
}

class UnboundPrivateTransportException(message: String) : java.io.IOException(message)

enum class InviteTransportCapability(val wireTag: String, val badgeLabel: String) {
    TOR_V3_VERIFIED("tor_v3", "TOR VERIFIED"),
    LAN_LOCAL_ONLY("lan_local", "LAN LOCAL IP"),
    AIRGAP_KEY_ONLY("airgap", "AIR-GAP KEYS"),
    UNBOUND_TOR_REFUSED("tor_unbound", "TOR REQUIRED")
}

data class GatedPeerInvite(
    val capability: InviteTransportCapability,
    val verifiedUri: String,
    val airgapKeyUri: String,
    val lanInviteUri: String,
    val warningMessage: String? = null
) {
    val isVerifiedTor: Boolean
        get() = capability == InviteTransportCapability.TOR_V3_VERIFIED && verifiedUri.isNotBlank()
}

data class ParsedPeerInvite(
    val host: String,
    val port: Int,
    val peer: PeerWalletSummary,
    val isRendezvousTransport: Boolean = false,
    val rendezvousTag: String = "",
    val transportCapability: InviteTransportCapability = if (isRendezvousTransport) {
        InviteTransportCapability.TOR_V3_VERIFIED
    } else {
        InviteTransportCapability.LAN_LOCAL_ONLY
    },
    val transportStatus: String = ""
)

object P2pInviteCodec {
    private const val BASE32_ALPHABET = "abcdefghijklmnopqrstuvwxyz234567"
    const val AIRGAP_HOST = "airgap.local"
    const val AIRGAP_PORT = 1

    /**
     * P1-7: Derives a deterministic Tor v3-style onion rendezvous hostname from peer identity
     * without embedding any raw IPv4/LAN address into shareable invite URIs.
     */
    fun deriveV3OnionHost(peerId: String): String {
        val seedHex = QuantumCryptoEngine.sha3_256Hex("DTRA-ONION-V3|${peerId.trim()}")
        val raw = seedHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val sb = StringBuilder(56)
        var buffer = 0
        var bitsLeft = 0
        var idx = 0
        while (sb.length < 56) {
            if (bitsLeft < 5) {
                val nextByte = raw[idx % raw.size].toInt() and 0xFF
                idx++
                buffer = (buffer shl 8) or nextByte
                bitsLeft += 8
            }
            bitsLeft -= 5
            sb.append(BASE32_ALPHABET[(buffer shr bitsLeft) and 0x1F])
        }
        return "${sb}.onion"
    }

    fun deriveRendezvousTag(peerId: String, port: Int): String =
        QuantumCryptoEngine.sha3_256Hex("DTRA-RDV-V1|$peerId|$port").take(16)

    /**
     * P1-7: Emits a privacy-preserving rendezvous URI (`dtra-peer://<v3onion>:<port>?rdv=...`).
     * The `host` parameter is intentionally NOT embedded in the invite URI to prevent IP leakage.
     * For user-facing UI generation, prefer [encodeGated] so unproxied devices never emit
     * unroutable bare `.onion` promises.
     */
    fun encode(
        host: String,
        port: Int,
        peer: PeerWalletSummary,
        onionHostOverride: String = "",
        transportTag: String = "tor_v3",
        transportStatus: String = "verified"
    ): String {
        val candidateHost = when {
            onionHostOverride.trim().endsWith(".onion", ignoreCase = true) ||
                onionHostOverride.trim().endsWith(".b32.i2p", ignoreCase = true) -> onionHostOverride.trim()
            host.trim().endsWith(".onion", ignoreCase = true) ||
                host.trim().endsWith(".b32.i2p", ignoreCase = true) -> host.trim()
            else -> deriveV3OnionHost(peer.userId)
        }
        val rdvTag = deriveRendezvousTag(peer.userId, port)
        val builder = Uri.Builder()
            .scheme("dtra-peer")
            .encodedAuthority("$candidateHost:$port")
            .appendQueryParameter("rdv", rdvTag)
            .appendQueryParameter("transport", transportTag)
            .appendQueryParameter("status", transportStatus)
            .appendQueryParameter("peer", peer.userId)
            .appendQueryParameter("name", peer.displayName)
            .appendQueryParameter("addr", peer.walletAddress)
            .appendQueryParameter("pgpid", peer.pgpKeyId)
            .appendQueryParameter("pgp", peer.pgpPublicKeyBase64)
            .appendQueryParameter("kem", peer.kemPublicKeyBase64)
            .appendQueryParameter("ring", peer.ringPublicKeyBase64)
        return builder.build().toString()
    }

    /**
     * Encodes an offline, zero-IP, zero-`.onion` cryptographic key exchange URI for air-gapped
     * QR pairing when Tor/I2P is unavailable.
     */
    fun encodeAirgapKeyInvite(peer: PeerWalletSummary): String {
        val builder = Uri.Builder()
            .scheme("dtra-peer")
            .encodedAuthority("$AIRGAP_HOST:$AIRGAP_PORT")
            .appendQueryParameter("transport", InviteTransportCapability.AIRGAP_KEY_ONLY.wireTag)
            .appendQueryParameter("status", "offline_keys")
            .appendQueryParameter("peer", peer.userId)
            .appendQueryParameter("name", peer.displayName)
            .appendQueryParameter("addr", peer.walletAddress)
            .appendQueryParameter("pgpid", peer.pgpKeyId)
            .appendQueryParameter("pgp", peer.pgpPublicKeyBase64)
            .appendQueryParameter("kem", peer.kemPublicKeyBase64)
            .appendQueryParameter("ring", peer.ringPublicKeyBase64)
        return builder.build().toString()
    }

    /**
     * Encodes an explicit RFC1918 local Wi-Fi LAN invite with a clear IP-exposure warning tag.
     */
    fun encodeLanLocalInvite(localIp: String, port: Int, peer: PeerWalletSummary): String {
        if (localIp.isBlank() || port !in 1..65535) return ""
        val builder = Uri.Builder()
            .scheme("dtra-peer")
            .encodedAuthority("$localIp:$port")
            .appendQueryParameter("transport", InviteTransportCapability.LAN_LOCAL_ONLY.wireTag)
            .appendQueryParameter("status", "lan_only")
            .appendQueryParameter("warn", "local_ip")
            .appendQueryParameter("peer", peer.userId)
            .appendQueryParameter("name", peer.displayName)
            .appendQueryParameter("addr", peer.walletAddress)
            .appendQueryParameter("pgpid", peer.pgpKeyId)
            .appendQueryParameter("pgp", peer.pgpPublicKeyBase64)
            .appendQueryParameter("kem", peer.kemPublicKeyBase64)
            .appendQueryParameter("ring", peer.ringPublicKeyBase64)
        return builder.build().toString()
    }

    /**
     * Capability-gated invite attestation:
     *  - Emits a verified `dtra-peer://<v3onion>:<port>?transport=tor_v3&status=verified` URI ONLY
     *    when Tor/I2P SOCKS5 is actually bound.
     *  - When no private proxy is bound, REFUSES to emit a bare `.onion` invite as active and
     *    instead provides honest `airgapKeyUri` (zero IP, zero `.onion`) and optional
     *    `lanInviteUri` (explicitly marked `transport=lan_local&warn=local_ip`).
     */
    fun encodeGated(
        localIp: String,
        port: Int,
        peer: PeerWalletSummary,
        isOnionProxyBound: Boolean,
        onionHostOverride: String = ""
    ): GatedPeerInvite {
        val airgapUri = encodeAirgapKeyInvite(peer)
        val lanUri = if (localIp.isNotBlank() && port in 1..65535) {
            encodeLanLocalInvite(localIp, port, peer)
        } else {
            ""
        }
        return if (isOnionProxyBound && port in 1..65535) {
            val onionHost = onionHostOverride.trim().takeIf {
                it.endsWith(".onion", ignoreCase = true) || it.endsWith(".b32.i2p", ignoreCase = true)
            } ?: deriveV3OnionHost(peer.userId)
            GatedPeerInvite(
                capability = InviteTransportCapability.TOR_V3_VERIFIED,
                verifiedUri = encode(
                    host = onionHost,
                    port = port,
                    peer = peer,
                    onionHostOverride = onionHost,
                    transportTag = InviteTransportCapability.TOR_V3_VERIFIED.wireTag,
                    transportStatus = "verified"
                ),
                airgapKeyUri = airgapUri,
                lanInviteUri = lanUri,
                warningMessage = null
            )
        } else {
            GatedPeerInvite(
                capability = InviteTransportCapability.UNBOUND_TOR_REFUSED,
                verifiedUri = "",
                airgapKeyUri = airgapUri,
                lanInviteUri = lanUri,
                warningMessage = "Tor/I2P proxy is offline. Bare .onion invite suppressed because this device cannot honor it yet. Connect Orbot to unlock a verified .onion URI, or share the Air-Gap Key QR."
            )
        }
    }

    fun parse(rawInput: String): ParsedPeerInvite? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("dtra-peer://", ignoreCase = true)) {
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
            val host = uri.host?.trim().orEmpty()
            val port = uri.port.takeIf { it in 1..65535 } ?: return null
            if (host.isEmpty()) return null
            val transportParam = uri.getQueryParameter("transport").orEmpty().lowercase()
            val statusParam = uri.getQueryParameter("status").orEmpty().lowercase()
            val isAirgap = transportParam == InviteTransportCapability.AIRGAP_KEY_ONLY.wireTag ||
                host.equals(AIRGAP_HOST, ignoreCase = true)
            val isRdv = !isAirgap && (
                host.endsWith(".onion", ignoreCase = true) ||
                    host.endsWith(".b32.i2p", ignoreCase = true)
                )
            val capability = when {
                isAirgap -> InviteTransportCapability.AIRGAP_KEY_ONLY
                isRdv -> InviteTransportCapability.TOR_V3_VERIFIED
                else -> InviteTransportCapability.LAN_LOCAL_ONLY
            }
            val rdvTag = uri.getQueryParameter("rdv").orEmpty()
            val peerId = uri.getQueryParameter("peer").orEmpty().ifBlank { "peer_${host}_$port" }
            val peer = PeerWalletSummary(
                userId = peerId,
                displayName = uri.getQueryParameter("name").orEmpty().ifBlank {
                    when {
                        isAirgap -> "Air-Gap Peer (${peerId.takeLast(6)})"
                        isRdv -> "Onion Peer (${host.take(10)}…)"
                        else -> "LAN Peer"
                    }
                },
                walletAddress = uri.getQueryParameter("addr").orEmpty(),
                pgpKeyId = uri.getQueryParameter("pgpid").orEmpty(),
                pgpPublicKeyBase64 = uri.getQueryParameter("pgp").orEmpty(),
                kemPublicKeyBase64 = uri.getQueryParameter("kem").orEmpty(),
                ringPublicKeyBase64 = uri.getQueryParameter("ring").orEmpty(),
                isOnline = !isAirgap,
                host = if (isRdv || isAirgap) "" else host,
                port = if (isAirgap) 0 else port,
                lastSeenMillis = System.currentTimeMillis(),
                isDirectTcpConnected = false
            )
            return ParsedPeerInvite(
                host = host,
                port = port,
                peer = peer,
                isRendezvousTransport = isRdv,
                rendezvousTag = rdvTag,
                transportCapability = capability,
                transportStatus = statusParam
            )
        }
        val colonIdx = trimmed.lastIndexOf(':')
        if (colonIdx > 0 && colonIdx < trimmed.lastIndex) {
            val host = trimmed.substring(0, colonIdx).trim()
            val port = trimmed.substring(colonIdx + 1).trim().toIntOrNull() ?: return null
            if (host.isNotEmpty() && port in 1..65535) {
                val isRdv = host.endsWith(".onion", ignoreCase = true) ||
                    host.endsWith(".b32.i2p", ignoreCase = true)
                return ParsedPeerInvite(
                    host = host,
                    port = port,
                    peer = PeerWalletSummary(
                        userId = "peer_${host.replace('.', '_')}_$port",
                        displayName = if (isRdv) "Onion Peer (${host.take(10)}…)" else "LAN Peer $port",
                        walletAddress = "",
                        pgpKeyId = "",
                        isOnline = true,
                        host = if (isRdv) "" else host,
                        port = port
                    ),
                    isRendezvousTransport = isRdv,
                    transportCapability = if (isRdv) {
                        InviteTransportCapability.TOR_V3_VERIFIED
                    } else {
                        InviteTransportCapability.LAN_LOCAL_ONLY
                    }
                )
            }
        }
        return null
    }
}
