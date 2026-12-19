package com.example.cloud

import android.content.Context
import com.example.crypto.ImageNftVault
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraDataNft
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.ProductCategory
import com.example.dlt.QuorumVote
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val DTRA_SHARED_NETWORK_ID = "dtra_mainnet_v3"

private val cloudJson = Json { ignoreUnknownKeys = true }

data class CloudUserWallet(
    val userId: String,
    val displayName: String,
    val walletAddress: String,
    val pgpKey: PgpStyleKeyPair,
    val knownAddresses: List<String> = emptyList()
)

internal fun DocumentSnapshot.longField(key: String, default: Long = 0L): Long =
    (get(key) as? Number)?.toLong() ?: default

internal fun DocumentSnapshot.intField(key: String, default: Int = 0): Int =
    (get(key) as? Number)?.toInt() ?: default

internal fun DocumentSnapshot.stringField(key: String, default: String = ""): String =
    getString(key) ?: default

internal fun DocumentSnapshot.boolField(key: String, default: Boolean = false): Boolean =
    getBoolean(key) ?: default

internal fun DocumentSnapshot.stringListField(key: String): List<String> =
    (get(key) as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: emptyList()

internal fun DocumentSnapshot.toCloudWallet(): CloudUserWallet? {
    val uid = stringField("userId").ifBlank { id }
    val pub = stringField("pgpPublicKeyBase64")
    val priv = stringField("pgpPrivateKeyBase64")
    val armored = stringField("armoredPublicKey")
    val keyId = stringField("pgpKeyId")
    val addr = stringField("walletAddress")
    if (uid.isBlank() || pub.isBlank() || priv.isBlank() || keyId.isBlank()) return null
    val known = stringListField("knownAddresses")
    return CloudUserWallet(
        userId = uid,
        displayName = stringField("displayName", "DTRA Peer"),
        walletAddress = addr,
        pgpKey = PgpStyleKeyPair(
            keyId = keyId,
            userLabel = stringField("displayName", "DTRA-Buyer-Vault"),
            fingerprintSha3 = QuantumCryptoEngine.sha3_256Hex(pub),
            publicKeyBase64 = pub,
            privateKeyBase64 = priv,
            armoredPublicKey = armored
        ),
        knownAddresses = known
    )
}

internal fun CloudUserWallet.toFirestoreCreateMap(): Map<String, Any> = buildMap {
    put("userId", userId)
    put("displayName", displayName.take(80))
    put("walletAddress", walletAddress.take(120))
    put("pgpKeyId", pgpKey.keyId.take(64))
    put("pgpPublicKeyBase64", pgpKey.publicKeyBase64)
    put("pgpPrivateKeyBase64", pgpKey.privateKeyBase64)
    put("armoredPublicKey", pgpKey.armoredPublicKey)
    val mergedKnown = (knownAddresses + walletAddress)
        .map { it.trim().lowercase() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(200)
    if (mergedKnown.isNotEmpty()) {
        put("knownAddresses", mergedKnown)
    }
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}

data class PeerWalletSummary(
    val userId: String,
    val displayName: String,
    val walletAddress: String,
    val nodeCount: Int,
    val isOnline: Boolean,
    val updatedAtMillis: Long = 0L
)

internal fun PeerWalletSummary.toFirestoreCreateMap(): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "userId" to userId,
    "displayName" to displayName.ifBlank { "DTRA Peer" }.take(80),
    "walletAddress" to walletAddress.take(120),
    "nodeCount" to nodeCount.coerceIn(0, 64),
    "isOnline" to isOnline,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

internal fun DocumentSnapshot.toPeerWalletSummary(): PeerWalletSummary? {
    val uid = stringField("userId").ifBlank { id }
    val addr = stringField("walletAddress")
    if (uid.isBlank() || addr.length < 8) return null
    return PeerWalletSummary(
        userId = uid,
        displayName = stringField("displayName", "DTRA Peer"),
        walletAddress = addr,
        nodeCount = intField("nodeCount", 0),
        isOnline = boolField("isOnline", false),
        updatedAtMillis = getTimestamp("updatedAt")?.toDate()?.time ?: 0L
    )
}

internal fun ValidatorNode.toNetworkNodeCreateMap(
    ownerUid: String,
    ownerLabel: String,
    nodeSlotId: String
): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "ownerUid" to ownerUid,
    "ownerLabel" to ownerLabel.take(80),
    "nodeSlotId" to nodeSlotId.take(64),
    "name" to name.take(80),
    "role" to role.take(120),
    "isOnline" to isOnline,
    "sigAlgorithm" to sigAlgorithm.name,
    "sigPublicKeyBase64" to sigPublicKeyBase64,
    "sigFingerprint" to sigFingerprint,
    "kemPublicKeyBase64" to kemPublicKeyBase64,
    "kemFingerprint" to kemFingerprint,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

internal fun DocumentSnapshot.toValidatorNode(
    currentUid: String,
    localPrivateById: Map<String, ValidatorNode>
): ValidatorNode? {
    val nodeId = id
    val ownerUid = stringField("ownerUid")
    val algoRaw = stringField("sigAlgorithm")
    val algo = enumValues<PqcSignatureAlgorithm>().firstOrNull { it.name == algoRaw }
        ?: PqcSignatureAlgorithm.ML_DSA_65
    val sigPub = stringField("sigPublicKeyBase64")
    val kemPub = stringField("kemPublicKeyBase64")
    if (sigPub.isBlank() || kemPub.isBlank()) return null

    val localKeys = localPrivateById[nodeId]
    val isLocal = ownerUid == currentUid && localKeys != null

    return ValidatorNode(
        id = nodeId,
        name = stringField("name", nodeId),
        role = stringField("role", "Network Validator"),
        isOnline = boolField("isOnline", true),
        sigAlgorithm = algo,
        sigPublicKeyBase64 = sigPub,
        sigPrivateKeyBase64 = localKeys?.sigPrivateKeyBase64 ?: "",
        sigFingerprint = stringField("sigFingerprint"),
        kemPublicKeyBase64 = kemPub,
        kemPrivateKeyBase64 = localKeys?.kemPrivateKeyBase64 ?: "",
        kemFingerprint = stringField("kemFingerprint"),
        ownerUid = ownerUid,
        ownerLabel = stringField("ownerLabel", "Peer"),
        isLocalDeviceNode = isLocal
    )
}

internal fun LedgerBlock.toConsensusRoundCreateMap(authorUid: String): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "authorUid" to authorUid,
    "index" to index,
    "consensusRound" to consensusRound,
    "previousHash" to previousHash,
    "otherParentHash" to otherParentHash,
    "merkleRoot" to merkleRoot,
    "blockHash" to blockHash,
    "proposerNodeId" to proposerNodeId,
    "proposerNodeName" to proposerNodeName.take(80),
    "quorumVotesJson" to cloudJson.encodeToString(quorumVotes),
    "kemEnvelopeDigest" to kemEnvelopeDigest,
    "kemEncapsulationBytes" to kemEncapsulationBytes,
    "timestampMillis" to timestampMillis,
    "consensusTimestampMillis" to consensusTimestampMillis,
    "createdAt" to FieldValue.serverTimestamp()
)

internal fun LedgerRecord.toLedgerRecordCreateMap(
    authorUid: String,
    roundDocId: String
): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "authorUid" to authorUid,
    "roundDocId" to roundDocId,
    "blockIndex" to blockIndex,
    "recordType" to recordType.name,
    "dataSource" to dataSource.name,
    "subject" to subject.take(240),
    "payload" to payload.take(16000),
    "payloadSha3" to payloadSha3,
    "rowCount" to rowCount,
    "dataBytes" to dataBytes,
    "contributionCredits" to contributionCredits,
    "sanitizedColumns" to sanitizedColumns.take(1000),
    "signerNodeId" to signerNodeId,
    "signerNodeName" to signerNodeName.take(80),
    "pqcAlgorithm" to pqcAlgorithm.name,
    "signatureBase64" to signatureBase64,
    "timestampMillis" to timestampMillis,
    "merkleIndex" to merkleIndex,
    "createdAt" to FieldValue.serverTimestamp()
)

internal fun DocumentSnapshot.toLedgerRecord(): LedgerRecord? {
    val recTypeRaw = stringField("recordType")
    val dsRaw = stringField("dataSource")
    val algoRaw = stringField("pqcAlgorithm")
    val recType = enumValues<RecordType>().firstOrNull { it.name == recTypeRaw } ?: RecordType.CSV_CONTRIBUTION
    val ds = enumValues<DataSourcePlatform>().firstOrNull { it.name == dsRaw } ?: DataSourcePlatform.SYSTEM
    val algo = enumValues<PqcSignatureAlgorithm>().firstOrNull { it.name == algoRaw } ?: PqcSignatureAlgorithm.ML_DSA_65
    val sha3 = stringField("payloadSha3")
    if (sha3.length != 64) return null
    return LedgerRecord(
        id = id,
        blockIndex = intField("blockIndex", -1),
        recordType = recType,
        dataSource = ds,
        subject = stringField("subject"),
        payload = stringField("payload"),
        payloadSha3 = sha3,
        rowCount = intField("rowCount", 0),
        dataBytes = longField("dataBytes", 0L),
        contributionCredits = longField("contributionCredits", 0L),
        sanitizedColumns = stringField("sanitizedColumns"),
        signerNodeId = stringField("signerNodeId"),
        signerNodeName = stringField("signerNodeName"),
        pqcAlgorithm = algo,
        signatureBase64 = stringField("signatureBase64"),
        timestampMillis = longField("timestampMillis", 0L),
        merkleIndex = intField("merkleIndex", 0),
        isTampered = false,
        roundDocId = stringField("roundDocId")
    )
}

internal fun DocumentSnapshot.toLedgerBlock(records: List<LedgerRecord>): LedgerBlock? {
    val hash = stringField("blockHash")
    if (hash.length != 64) return null
    val votesJson = stringField("quorumVotesJson", "[]")
    val votes = runCatching { cloudJson.decodeFromString<List<QuorumVote>>(votesJson) }
        .getOrDefault(emptyList())
    return LedgerBlock(
        index = intField("index", 0),
        consensusRound = longField("consensusRound", 1L),
        previousHash = stringField("previousHash"),
        otherParentHash = stringField("otherParentHash"),
        merkleRoot = stringField("merkleRoot"),
        blockHash = hash,
        proposerNodeId = stringField("proposerNodeId"),
        proposerNodeName = stringField("proposerNodeName"),
        quorumVotes = votes,
        kemEnvelopeDigest = stringField("kemEnvelopeDigest"),
        kemEncapsulationBytes = intField("kemEncapsulationBytes", 0),
        timestampMillis = longField("timestampMillis", 0L),
        consensusTimestampMillis = longField("consensusTimestampMillis", 0L),
        records = records
    )
}

internal fun MarketplaceItem.toFirestoreCreateMap(
    sellerUid: String,
    imageBase64: String
): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "title" to title.take(120),
    "description" to description.take(800),
    "category" to category.take(60),
    "priceMicroSafeth" to priceMicroSafeth,
    "sellerUid" to sellerUid,
    "sellerName" to if (isAnonymous) "Anonymous ZK Peer" else sellerName.take(80),
    "sellerAddress" to if (isAnonymous) "dtra-pq1zk0000000000" else sellerAddress.take(120),
    "sellerPgpKeyId" to sellerPgpKeyId.take(64),
    "buyerUid" to "",
    "nftTokenId" to nftTokenId,
    "nftImageSha3" to nftImageSha3,
    "nftImageBase64" to imageBase64.take(399000),
    "nftSignaturePrefix" to nftSignaturePrefix.take(160),
    "copyrightNotice" to copyrightNotice.ifBlank { COPYRIGHT_SAFETH_MINISTRIES }.take(80),
    "status" to ListingStatus.AVAILABLE.name,
    "createdAtMillis" to createdAtMillis,
    "isAnonymous" to isAnonymous,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

internal fun DocumentSnapshot.toMarketplaceItem(context: Context): MarketplaceItem? {
    val title = stringField("title")
    val tokenId = stringField("nftTokenId")
    if (title.isBlank() || tokenId.isBlank()) return null
    val statusRaw = stringField("status")
    val status = enumValues<ListingStatus>().firstOrNull { it.name == statusRaw } ?: ListingStatus.AVAILABLE
    val imgBase64 = stringField("nftImageBase64")
    val sha3 = stringField("nftImageSha3")
    val localPath = if (imgBase64.isNotBlank()) {
        ImageNftVault.cacheRemoteBase64ToVault(context, "${tokenId}_${sha3.take(10)}", imgBase64) ?: ""
    } else ""
    return MarketplaceItem(
        id = id,
        title = title,
        description = stringField("description"),
        category = stringField("category", ProductCategory.ELECTRONICS.displayName),
        priceMicroSafeth = longField("priceMicroSafeth", 1000L),
        sellerName = stringField("sellerName", "Peer"),
        sellerAddress = stringField("sellerAddress"),
        sellerPgpKeyId = stringField("sellerPgpKeyId"),
        nftTokenId = tokenId,
        nftImagePath = localPath,
        nftImageSha3 = sha3,
        nftSignaturePrefix = stringField("nftSignaturePrefix"),
        status = status,
        createdAtMillis = longField("createdAtMillis", 0L),
        sellerUid = stringField("sellerUid"),
        buyerUid = stringField("buyerUid"),
        nftImageBase64 = imgBase64,
        copyrightNotice = stringField("copyrightNotice", COPYRIGHT_SAFETH_MINISTRIES),
        isAnonymous = boolField("isAnonymous", false)
    )
}

internal fun EscrowTransaction.toFirestoreCreateMap(
    buyerUid: String,
    sellerUid: String
): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "itemId" to itemId,
    "itemTitle" to itemTitle.take(120),
    "amountMicroSafeth" to amountMicroSafeth,
    "buyerUid" to buyerUid,
    "buyerAddress" to buyerAddress.take(120),
    "buyerPgpKeyId" to buyerPgpKeyId.take(64),
    "buyerPgpPublicKeyBase64" to buyerPgpPublicKeyBase64,
    "buyerArmoredPublicKey" to buyerArmoredPublicKey,
    "sellerUid" to sellerUid,
    "sellerAddress" to sellerAddress.take(120),
    "sellerPgpKeyId" to sellerPgpKeyId.take(64),
    "participantUids" to listOf(buyerUid, sellerUid),
    "arbitratorNodeName" to arbitratorNodeName.take(80),
    "htlcHashLockSha3" to htlcHashLockSha3,
    "htlcPreimage" to "",
    "nftTokenId" to nftTokenId,
    "nftImageSha3" to nftImageSha3,
    "status" to EscrowStatus.FUNDED_LOCKED.name,
    "trackingCarrier" to "",
    "trackingNumber" to "",
    "trackingStatus" to "AWAITING_SHIPMENT",
    "deliveredAtMillis" to 0L,
    "feedbackRating" to "",
    "feedbackStars" to 0,
    "feedbackComment" to "",
    "feedbackLeftAtMillis" to 0L,
    "buyerArmoredApproval" to "",
    "fundingBlockIndex" to fundingBlockIndex,
    "settlementBlockIndex" to -1,
    "createdAtMillis" to createdAtMillis,
    "updatedAtMillis" to updatedAtMillis,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

internal fun DocumentSnapshot.toEscrowTransaction(
    context: Context,
    localWalletPgpPrivate: String,
    localPreimageByEscrowId: Map<String, String>,
    itemImagePathByTokenId: Map<String, String>
): EscrowTransaction? {
    val itemId = stringField("itemId")
    val tokenId = stringField("nftTokenId")
    if (itemId.isBlank() || tokenId.isBlank()) return null
    val statusRaw = stringField("status")
    val status = enumValues<EscrowStatus>().firstOrNull { it.name == statusRaw } ?: EscrowStatus.FUNDED_LOCKED
    val preimage = stringField("htlcPreimage").ifBlank { localPreimageByEscrowId[id] ?: "" }
    val approval = stringField("buyerArmoredApproval").ifBlank { null }
    val settlementIdx = intField("settlementBlockIndex", -1).let { if (it >= 0) it else null }
    return EscrowTransaction(
        id = id,
        itemId = itemId,
        itemTitle = stringField("itemTitle"),
        amountMicroSafeth = longField("amountMicroSafeth", 0L),
        buyerAddress = stringField("buyerAddress"),
        buyerPgpKeyId = stringField("buyerPgpKeyId"),
        buyerPgpPublicKeyBase64 = stringField("buyerPgpPublicKeyBase64"),
        buyerPgpPrivateKeyBase64 = localWalletPgpPrivate,
        buyerArmoredPublicKey = stringField("buyerArmoredPublicKey"),
        sellerAddress = stringField("sellerAddress"),
        sellerPgpKeyId = stringField("sellerPgpKeyId"),
        arbitratorNodeName = stringField("arbitratorNodeName", "Node-Gamma"),
        htlcHashLockSha3 = stringField("htlcHashLockSha3"),
        htlcPreimage = preimage,
        nftTokenId = tokenId,
        nftImagePath = itemImagePathByTokenId[tokenId] ?: "",
        nftImageSha3 = stringField("nftImageSha3"),
        status = status,
        buyerArmoredApproval = approval,
        fundingBlockIndex = intField("fundingBlockIndex", 0),
        settlementBlockIndex = settlementIdx,
        createdAtMillis = longField("createdAtMillis", 0L),
        updatedAtMillis = longField("updatedAtMillis", 0L),
        buyerUid = stringField("buyerUid"),
        sellerUid = stringField("sellerUid"),
        trackingCarrier = stringField("trackingCarrier"),
        trackingNumber = stringField("trackingNumber"),
        trackingStatus = stringField("trackingStatus", "AWAITING_SHIPMENT"),
        deliveredAtMillis = longField("deliveredAtMillis", 0L),
        feedbackRating = stringField("feedbackRating"),
        feedbackStars = intField("feedbackStars", 0),
        feedbackComment = stringField("feedbackComment"),
        feedbackLeftAtMillis = longField("feedbackLeftAtMillis", 0L)
    )
}

internal fun DtraDataNft.toFirestoreCreateMap(
    ownerUid: String,
    imageBase64: String
): Map<String, Any> = mapOf(
    "networkId" to DTRA_SHARED_NETWORK_ID,
    "serialNumber" to serialNumber,
    "dappOrigin" to dappOrigin.take(120),
    "platform" to platform.name,
    "title" to title.take(140),
    "productCategory" to productCategory.ifBlank { ProductCategory.ELECTRONICS.displayName }.take(60),
    "copyrightNotice" to copyrightNotice.ifBlank { COPYRIGHT_SAFETH_MINISTRIES }.take(80),
    "ownerUid" to ownerUid,
    "ownerAddress" to ownerAddress.take(120),
    "merkleRootSha3" to merkleRootSha3,
    "rowCount" to rowCount,
    "dataBytes" to dataBytes,
    "pqcSignaturePrefix" to pqcSignaturePrefix.take(160),
    "mintedAtMillis" to mintedAtMillis,
    "isImageNft" to isImageNft,
    "imageSha3" to (imageSha3 ?: ""),
    "imageBase64" to imageBase64.take(399000),
    "screenshotProtected" to screenshotProtected,
    "lastEscrowId" to "",
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

internal fun DocumentSnapshot.toDtraNft(context: Context): DtraDataNft? {
    val title = stringField("title")
    val merkle = stringField("merkleRootSha3")
    if (title.isBlank() || merkle.isBlank()) return null
    val platformRaw = stringField("platform")
    val platform = enumValues<DataSourcePlatform>().firstOrNull { it.name == platformRaw } ?: DataSourcePlatform.SYSTEM
    val isImg = boolField("isImageNft", false)
    val imgSha3 = stringField("imageSha3").ifBlank { null }
    val imgB64 = stringField("imageBase64")
    val localPath = if (isImg && imgB64.isNotBlank()) {
        ImageNftVault.cacheRemoteBase64ToVault(context, "${id}_${(imgSha3 ?: merkle).take(10)}", imgB64)
    } else null

    return DtraDataNft(
        tokenId = id,
        serialNumber = longField("serialNumber", 0L),
        dappOrigin = stringField("dappOrigin", "dtra.market.safeth"),
        platform = platform,
        title = title,
        ownerAddress = stringField("ownerAddress"),
        merkleRootSha3 = merkle,
        rowCount = intField("rowCount", 1),
        dataBytes = longField("dataBytes", 0L),
        pqcSignaturePrefix = stringField("pqcSignaturePrefix"),
        mintedAtMillis = longField("mintedAtMillis", 0L),
        isImageNft = isImg,
        imagePath = localPath,
        imageSha3 = imgSha3,
        screenshotProtected = boolField("screenshotProtected", isImg),
        productCategory = stringField("productCategory", ProductCategory.ELECTRONICS.displayName),
        copyrightNotice = stringField("copyrightNotice", COPYRIGHT_SAFETH_MINISTRIES)
    )
}
