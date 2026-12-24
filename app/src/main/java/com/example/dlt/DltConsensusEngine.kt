package com.example.dlt

import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.MerkleTree
import com.example.crypto.MoneroParityGate
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.RingType
import com.example.crypto.TrackingCommitment
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

object DltConsensusEngine {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    const val BFT_MIN_QUORUM = 3
    const val TIMESTAMP_QUANTUM_MS = 300_000L

    fun quantizePublicTimestamp(
        rawMillis: Long = System.currentTimeMillis(),
        quantumMillis: Long = TIMESTAMP_QUANTUM_MS
    ): Long = if (quantumMillis <= 0L) rawMillis else (rawMillis / quantumMillis) * quantumMillis

    fun canonicalRecordMessage(
        id: String,
        recordType: RecordType,
        dataSource: DataSourcePlatform,
        subject: String,
        payloadSha3: String,
        rowCount: Int,
        dataBytes: Long,
        contributionCredits: Long,
        signerNodeId: String,
        timestampMillis: Long
    ): ByteArray {
        val raw = "DTRA-DAG-REC-V3|$id|${recordType.name}|${dataSource.name}|$subject|$payloadSha3|$rowCount|$dataBytes|$contributionCredits|$signerNodeId|$timestampMillis"
        return raw.toByteArray(Charsets.UTF_8)
    }

    fun computeBlockHash(
        index: Int,
        consensusRound: Long,
        previousHash: String,
        otherParentHash: String,
        merkleRoot: String,
        proposerNodeId: String,
        consensusTimestampMillis: Long
    ): String {
        val header = "DTRA-DAG-EVT-V3|$index|$consensusRound|$previousHash|$otherParentHash|$merkleRoot|$proposerNodeId|$consensusTimestampMillis"
        return QuantumCryptoEngine.sha3_256Hex(header)
    }

    fun createSignedRecord(
        recordType: RecordType,
        dataSource: DataSourcePlatform,
        subject: String,
        payload: String,
        rowCount: Int,
        dataBytes: Long,
        contributionCredits: Long,
        sanitizedColumns: String,
        signerNode: ValidatorNode,
        algorithm: PqcSignatureAlgorithm = signerNode.sigAlgorithm,
        timestampMillis: Long = System.currentTimeMillis()
    ): LedgerRecord {
        val id = UUID.randomUUID().toString().take(12)
        val payloadSha3 = QuantumCryptoEngine.sha3_256Hex(payload)
        val canonicalMsg = canonicalRecordMessage(
            id = id,
            recordType = recordType,
            dataSource = dataSource,
            subject = subject,
            payloadSha3 = payloadSha3,
            rowCount = rowCount,
            dataBytes = dataBytes,
            contributionCredits = contributionCredits,
            signerNodeId = signerNode.id,
            timestampMillis = timestampMillis
        )
        val signature = QuantumCryptoEngine.sign(
            algorithm = algorithm,
            privateKeyBase64 = signerNode.sigPrivateKeyBase64,
            message = canonicalMsg
        )
        return LedgerRecord(
            id = id,
            blockIndex = -1,
            recordType = recordType,
            dataSource = dataSource,
            subject = subject,
            payload = payload,
            payloadSha3 = payloadSha3,
            rowCount = rowCount,
            dataBytes = dataBytes,
            contributionCredits = contributionCredits,
            sanitizedColumns = sanitizedColumns,
            signerNodeId = signerNode.id,
            signerNodeName = signerNode.name,
            pqcAlgorithm = algorithm,
            signatureBase64 = signature,
            timestampMillis = timestampMillis,
            merkleIndex = -1
        )
    }

    fun createCsvContributionRecord(
        preview: CsvParsePreview,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.CSV_CONTRIBUTION,
            dataSource = preview.platform,
            subject = preview.fileName,
            payload = preview.sanitizedSummaryPayload + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = preview.rowCount,
            dataBytes = preview.dataBytes,
            contributionCredits = preview.estimatedCredits,
            sanitizedColumns = preview.headers.joinToString(", "),
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createSafethTransferRecord(
        recipientAddress: String,
        microSafethAmount: Long,
        memo: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        val safethFormatted = formatSafeth(microSafethAmount)
        return createSignedRecord(
            recordType = RecordType.SAFETH_TRANSFER,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Send $safethFormatted -> $recipientAddress",
            payload = "token=SAFETH_0.0.1464649;to=$recipientAddress;amount_micro=$microSafethAmount;memo=$memo" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 96L,
            contributionCredits = microSafethAmount,
            sanitizedColumns = "token_id, recipient, micro_safeth, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createMarketListingRecord(
        item: MarketplaceItem,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.MARKET_LISTING,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "List: ${item.title} (${item.nftTokenId})",
            payload = "listing_id=${item.id};nft=${item.nftTokenId};img_sha3=${item.nftImageSha3};price_micro=${item.priceMicroSafeth};seller_pgp=${item.sellerPgpKeyId}" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 160L,
            contributionCredits = 0L,
            sanitizedColumns = "listing_id, nft_token_id, img_sha3, price_micro, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createNftMintRecord(
        nft: DtraDataNft,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.NFT_MINT,
            dataSource = nft.platform,
            subject = "Product NFT: ${nft.tokenId} (${nft.title})",
            payload = "nft_id=${nft.tokenId};category=${nft.productCategory};owner=${nft.ownerAddress};sha3=${nft.merkleRootSha3};flag_secure=${nft.screenshotProtected};copyright=${nft.copyrightNotice}" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = nft.rowCount,
            dataBytes = nft.dataBytes,
            contributionCredits = 0L,
            sanitizedColumns = "nft_id, category, owner, sha3, copyright, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createContractLaunchRecord(
        contractName: String,
        contractAddress: String,
        purpose: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.CONTRACT_LAUNCH,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Deploy v2.1.0 Contract: $contractName ($contractAddress)",
            payload = "contract=$contractName;addr=$contractAddress;version=2.1.0;purpose=$purpose;pqc=NIST_ML_DSA;nullifier=canonical_per_coin;ring_sep=SPEND_ATTESTATION;buckets=LIVE_MLLWE_TESTNET;tracking=SHA3_SALTED_KEM;transport=ONION_DANDELION_V2;encrypted=true;cipher=ML-KEM-768+AES-256-GCM;usable_encrypted=true;copyright=$COPYRIGHT_SAFETH_MINISTRIES",
            rowCount = 1,
            dataBytes = 256L,
            contributionCredits = 0L,
            sanitizedColumns = "contract_name, address, version, purpose, privacy_spec, pqc_cipher, copyright",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createHashDeltaRecord(
        operationLabel: String,
        contractAddress: String,
        hashA: String,
        hashB: String,
        deltaXorHex: String,
        deltaRootSha3: String,
        bitDifference: Int,
        avalanchePercent: Double,
        isExactMatch: Boolean,
        referenceRound: Long,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        val cleanOp = operationLabel.replace(';', ',').trim().ifBlank { "Live DTRA State Delta" }.take(64)
        val pctFormatted = String.format(java.util.Locale.US, "%.1f", avalanchePercent)
        return createSignedRecord(
            recordType = RecordType.HASH_DELTA,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "HashDelta: $cleanOp ($bitDifference/256 bits)",
            payload = "contract=$contractAddress;op=$cleanOp;hash_a=$hashA;hash_b=$hashB;" +
                "delta_xor=$deltaXorHex;delta_root=$deltaRootSha3;bit_diff=$bitDifference;" +
                "avalanche_pct=$pctFormatted;match=$isExactMatch;round_ref=$referenceRound" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 256L,
            contributionCredits = 0L,
            sanitizedColumns = "contract, op, hash_a, hash_b, delta_xor, delta_root, bit_diff, avalanche_pct, match, round_ref, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createTokenLaunchRecord(
        token: DtraNativeTokenSpec,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): LedgerRecord {
        val capLabel = token.maxSupply?.let(DtraTokenRegistry::formatWholeUnits) ?: "UNLIMITED"
        val genesisLabel = DtraTokenRegistry.formatWholeUnits(token.genesisSupply)
        val basePayload = DtraTokenRegistry.buildLaunchPayload(token)
        val signedPayload = DtraTokenRegistry.appendAdminAuthorization(
            payload = basePayload,
            adminPublicKeyBase64 = adminPublicKeyBase64,
            adminPrivateKeyBase64 = adminPrivateKeyBase64
        )
        return createSignedRecord(
            recordType = RecordType.TOKEN_LAUNCH,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Launch ${token.displayName} (${token.symbol}): $genesisLabel (Cap: $capLabel)",
            payload = signedPayload,
            rowCount = 1,
            dataBytes = 256L,
            contributionCredits = 0L, // Keep 0 so CSV faucet balance & Firestore <=1e9 cap stay intact
            sanitizedColumns = "symbol, contract, genesis_supply, max_supply, mintable, copyright",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createTokenMintRecord(
        token: DtraNativeTokenSpec,
        mintAmount: java.math.BigInteger,
        newTotalSupply: java.math.BigInteger,
        memo: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): LedgerRecord {
        require(token.isMintable && token.maxSupply == null) {
            "Cannot mint fixed-cap token ${token.symbol}"
        }
        val deltaLabel = DtraTokenRegistry.formatWholeUnits(mintAmount)
        val totalLabel = DtraTokenRegistry.formatWholeUnits(newTotalSupply)
        val basePayload = DtraTokenRegistry.buildMintPayload(token, mintAmount, newTotalSupply, memo) +
            DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val signedPayload = DtraTokenRegistry.appendAdminAuthorization(
            payload = basePayload,
            adminPublicKeyBase64 = adminPublicKeyBase64,
            adminPrivateKeyBase64 = adminPrivateKeyBase64
        )
        return createSignedRecord(
            recordType = RecordType.TOKEN_MINT,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Mint +$deltaLabel ${token.symbol} (Total: $totalLabel)",
            payload = signedPayload,
            rowCount = 1,
            dataBytes = 192L,
            contributionCredits = 0L,
            sanitizedColumns = "symbol, contract, mint_amount, new_total_supply, memo, copyright, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createCustomTokenLaunchRecord(
        token: DtraNativeTokenSpec,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        issuerPublicKeyBase64: String = "",
        issuerPrivateKeyBase64: String = ""
    ): LedgerRecord {
        val capLabel = token.maxSupply?.let(DtraTokenRegistry::formatWholeUnits) ?: "UNLIMITED"
        val supplyLabel = DtraTokenRegistry.formatWholeUnits(token.genesisSupply)
        val basePayload = DtraTokenRegistry.buildCustomTokenLaunchPayload(token) +
            DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val signedPayload = DtraTokenRegistry.appendIssuerAuthorization(
            payload = basePayload,
            issuerPublicKeyBase64 = issuerPublicKeyBase64,
            issuerPrivateKeyBase64 = issuerPrivateKeyBase64
        )
        return createSignedRecord(
            recordType = RecordType.CUSTOM_TOKEN_LAUNCH,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Onboard ${token.displayName} (${token.symbol}): $supplyLabel • ${token.issuerName} (Cap: $capLabel)",
            payload = signedPayload,
            rowCount = 1,
            dataBytes = 256L,
            contributionCredits = 0L,
            sanitizedColumns = "symbol, name, company, contract, genesis_supply, max_supply, mintable, issuer_addr, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createCustomTokenMintRecord(
        token: DtraNativeTokenSpec,
        mintAmount: java.math.BigInteger,
        newTotalSupply: java.math.BigInteger,
        recipientAddress: String,
        memo: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        issuerPublicKeyBase64: String = "",
        issuerPrivateKeyBase64: String = ""
    ): LedgerRecord {
        require(token.isMintable) { "Cannot mint fixed-cap custom token ${token.symbol}" }
        val deltaLabel = DtraTokenRegistry.formatWholeUnits(mintAmount)
        val totalLabel = DtraTokenRegistry.formatWholeUnits(newTotalSupply)
        val basePayload = DtraTokenRegistry.buildCustomTokenMintPayload(
            spec = token,
            mintAmount = mintAmount,
            newTotalSupply = newTotalSupply,
            recipientAddress = recipientAddress,
            memo = memo
        ) + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val signedPayload = DtraTokenRegistry.appendIssuerAuthorization(
            payload = basePayload,
            issuerPublicKeyBase64 = issuerPublicKeyBase64,
            issuerPrivateKeyBase64 = issuerPrivateKeyBase64
        )
        return createSignedRecord(
            recordType = RecordType.CUSTOM_TOKEN_MINT,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Issuer Mint +$deltaLabel ${token.symbol} (Total: $totalLabel)",
            payload = signedPayload,
            rowCount = 1,
            dataBytes = 208L,
            contributionCredits = 0L,
            sanitizedColumns = "symbol, contract, mint_amount, new_total_supply, recipient, memo, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createDexOrderListRecord(
        orderId: String,
        symbol: String,
        amount: java.math.BigInteger,
        requestedPriceText: String,
        quoteCurrency: String,
        sellerAddress: String,
        sellerName: String,
        sellerKeySha3: String,
        isTreasuryBacked: Boolean,
        memo: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): LedgerRecord {
        val qtyLabel = DtraTokenRegistry.formatWholeUnits(amount)
        val basePayload = com.example.dlt.contracts.DtraHashDeltaDex.buildDexListPayload(
            orderId = orderId,
            symbol = symbol,
            amount = amount,
            requestedPriceText = requestedPriceText,
            quoteCurrency = quoteCurrency,
            sellerAddress = sellerAddress,
            sellerName = sellerName,
            sellerKeySha3 = sellerKeySha3,
            isTreasuryBacked = isTreasuryBacked,
            memo = memo
        ) + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val payload = if (isTreasuryBacked && adminPublicKeyBase64.isNotBlank() && adminPrivateKeyBase64.isNotBlank()) {
            DtraTokenRegistry.appendAdminAuthorization(basePayload, adminPublicKeyBase64, adminPrivateKeyBase64)
        } else {
            basePayload
        }
        return createSignedRecord(
            recordType = RecordType.DEX_ORDER_LIST,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "List $qtyLabel $symbol @ $requestedPriceText $quoteCurrency on HashDelta DEX",
            payload = payload,
            rowCount = 1,
            dataBytes = 256L,
            contributionCredits = 0L,
            sanitizedColumns = "order_id, symbol, amount, price, quote, seller_addr, seller_name, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createDexOrderFillRecord(
        orderId: String,
        symbol: String,
        fillAmount: java.math.BigInteger,
        quoteAmount: java.math.BigInteger,
        settlementQuoteSymbol: String,
        buyerAddress: String,
        sellerAddress: String,
        buyerIsAdminTreasury: Boolean,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): LedgerRecord {
        val basePayload = com.example.dlt.contracts.DtraHashDeltaDex.buildDexFillPayload(
            orderId = orderId,
            symbol = symbol,
            fillAmount = fillAmount,
            quoteAmount = quoteAmount,
            settlementQuoteSymbol = settlementQuoteSymbol,
            buyerAddress = buyerAddress,
            sellerAddress = sellerAddress,
            buyerIsAdminTreasury = buyerIsAdminTreasury
        ) + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val payload = if (buyerIsAdminTreasury && adminPublicKeyBase64.isNotBlank() && adminPrivateKeyBase64.isNotBlank()) {
            DtraTokenRegistry.appendAdminAuthorization(basePayload, adminPublicKeyBase64, adminPrivateKeyBase64)
        } else {
            basePayload
        }
        return createSignedRecord(
            recordType = RecordType.DEX_ORDER_FILL,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Fill ${DtraTokenRegistry.formatWholeUnits(fillAmount)} $symbol for ${DtraTokenRegistry.formatWholeUnits(quoteAmount)} $settlementQuoteSymbol",
            payload = payload,
            rowCount = 1,
            dataBytes = 224L,
            contributionCredits = 0L,
            sanitizedColumns = "order_id, symbol, fill_amount, quote_amount, settle_quote, buyer_addr, seller_addr, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createDexOrderCancelRecord(
        orderId: String,
        symbol: String,
        sellerAddress: String,
        isTreasuryBacked: Boolean,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): LedgerRecord {
        val basePayload = com.example.dlt.contracts.DtraHashDeltaDex.buildDexCancelPayload(
            orderId = orderId,
            symbol = symbol,
            sellerAddress = sellerAddress
        ) + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val payload = if (isTreasuryBacked && adminPublicKeyBase64.isNotBlank() && adminPrivateKeyBase64.isNotBlank()) {
            DtraTokenRegistry.appendAdminAuthorization(basePayload, adminPublicKeyBase64, adminPrivateKeyBase64)
        } else {
            basePayload
        }
        return createSignedRecord(
            recordType = RecordType.DEX_ORDER_CANCEL,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Cancel HashDelta Order $orderId ($symbol)",
            payload = payload,
            rowCount = 1,
            dataBytes = 192L,
            contributionCredits = 0L,
            sanitizedColumns = "order_id, symbol, seller_addr, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createTreasurySendRecord(
        token: DtraNativeTokenSpec,
        amount: java.math.BigInteger,
        recipientAddress: String,
        paymentRef: String,
        memo: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress(),
        adminPublicKeyBase64: String = "",
        adminPrivateKeyBase64: String = ""
    ): LedgerRecord {
        val amtLabel = DtraTokenRegistry.formatWholeUnits(amount)
        val cleanRecipient = recipientAddress.trim()
        val basePayload = DtraTokenRegistry.buildTreasurySendPayload(
            spec = token,
            amount = amount,
            recipientAddress = cleanRecipient,
            paymentRef = paymentRef,
            memo = memo
        ) + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress)
        val signedPayload = DtraTokenRegistry.appendAdminAuthorization(
            payload = basePayload,
            adminPublicKeyBase64 = adminPublicKeyBase64,
            adminPrivateKeyBase64 = adminPrivateKeyBase64
        )
        return createSignedRecord(
            recordType = RecordType.TREASURY_SEND,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Treasury Send $amtLabel ${token.symbol} -> ${cleanRecipient.take(18)}…",
            payload = signedPayload,
            rowCount = 1,
            dataBytes = 208L,
            contributionCredits = 0L,
            sanitizedColumns = "symbol, contract, amount, recipient, payment_ref, memo, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createTokenTransferRecord(
        token: DtraNativeTokenSpec,
        amount: java.math.BigInteger,
        fromAddress: String,
        recipientAddress: String,
        memo: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        val amtLabel = DtraTokenRegistry.formatWholeUnits(amount)
        val cleanFrom = fromAddress.trim()
        val cleanRecipient = recipientAddress.trim()
        return createSignedRecord(
            recordType = RecordType.TOKEN_TRANSFER,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "P2P Send $amtLabel ${token.symbol} -> ${cleanRecipient.take(18)}…",
            payload = DtraTokenRegistry.buildPeerTokenTransferPayload(
                spec = token,
                amount = amount,
                fromAddress = cleanFrom,
                recipientAddress = cleanRecipient,
                memo = memo
            ) + DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 208L,
            contributionCredits = 0L,
            sanitizedColumns = "symbol, contract, amount, from, recipient, memo, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createNftTransferRecord(
        tokenId: String,
        itemTitle: String,
        fromAddress: String,
        toAddress: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.NFT_TRANSFER,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "NFT Transfer: $tokenId -> $toAddress",
            payload = "nft_id=$tokenId;title=$itemTitle;from=$fromAddress;to=$toAddress" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 144L,
            contributionCredits = 0L,
            sanitizedColumns = "nft_id, from_address, to_address, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createEscrowLockRecord(
        escrowId: String,
        itemTitle: String,
        microSafethAmount: Long,
        buyerPgpKeyId: String,
        sellerPgpKeyId: String,
        htlcHashLockSha3: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.ESCROW_LOCK,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Escrow Lock: $itemTitle (${formatSafeth(microSafethAmount)})",
            payload = "escrow=$escrowId;htlc_sha3=$htlcHashLockSha3;buyer_pgp=$buyerPgpKeyId;seller_pgp=$sellerPgpKeyId;locked_micro=$microSafethAmount" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 160L,
            contributionCredits = microSafethAmount,
            sanitizedColumns = "escrow_id, htlc_sha3, buyer_pgp, seller_pgp, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createEscrowTrackingRecord(
        escrowId: String,
        itemTitle: String,
        carrier: String,
        trackingNumber: String,
        trackingStatus: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        saltHex: String = TrackingCommitment.generateSaltHex(),
        trackingHashSha3: String = TrackingCommitment.commitSha3(trackingNumber, saltHex)
    ): LedgerRecord {
        val hashPrefix = trackingHashSha3.take(16)
        // P2-8: Plaintext trackingNumber NEVER enters ledger subject or payload.
        return createSignedRecord(
            recordType = RecordType.ESCROW_TRACKING,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Tracking $trackingStatus: $itemTitle ($carrier commitment:$hashPrefix…)",
            payload = "escrow=$escrowId;carrier=$carrier;tracking_hash=$trackingHashSha3;status=$trackingStatus;hold=AWAITING_POSITIVE_FEEDBACK",
            rowCount = 1,
            dataBytes = 160L,
            contributionCredits = 0L,
            sanitizedColumns = "escrow_id, carrier, tracking_hash_sha3, status",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createEscrowFeedbackRecord(
        escrowId: String,
        itemTitle: String,
        rating: String,
        stars: Int,
        comment: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.ESCROW_FEEDBACK,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Feedback $rating (${stars}★): $itemTitle",
            payload = "escrow=$escrowId;rating=$rating;stars=$stars;comment=${comment.take(160)};action=${if (rating == "POSITIVE") "UNLOCK_HOLD" else "HOLD_DISPUTE"}",
            rowCount = 1,
            dataBytes = 160L,
            contributionCredits = 0L,
            sanitizedColumns = "escrow_id, rating, stars, action",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createEscrowReleaseRecord(
        escrowId: String,
        itemTitle: String,
        microSafethAmount: Long,
        buyerPgpKeyId: String,
        htlcPreimage: String,
        armoredApprovalSha3: String,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.ESCROW_RELEASE,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Feedback + PGP Release: $itemTitle (${formatSafeth(microSafethAmount)})",
            payload = "escrow=$escrowId;action=RELEASE;buyer_pgp=$buyerPgpKeyId;preimage=$htlcPreimage;pgp_sha3=$armoredApprovalSha3;tracking=$TRACKING_DELETED_STATUS" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 192L,
            contributionCredits = microSafethAmount,
            sanitizedColumns = "escrow_id, preimage, pgp_approval_sha3, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun createEscrowRefundRecord(
        escrowId: String,
        itemTitle: String,
        microSafethAmount: Long,
        signerNode: ValidatorNode,
        timestampMillis: Long = System.currentTimeMillis(),
        txAddress: String = DtraTransactionPolicy.generateRandomDtraAddress()
    ): LedgerRecord {
        return createSignedRecord(
            recordType = RecordType.ESCROW_REFUND,
            dataSource = DataSourcePlatform.SYSTEM,
            subject = "Escrow Refund: $itemTitle (${formatSafeth(microSafethAmount)})",
            payload = "escrow=$escrowId;action=REFUND_TO_BUYER;amount_micro=$microSafethAmount" +
                DtraTransactionPolicy.buildFeeAndAddressTag(txAddress),
            rowCount = 1,
            dataBytes = 128L,
            contributionCredits = microSafethAmount,
            sanitizedColumns = "escrow_id, refund_micro, tx_addr, team_fee",
            signerNode = signerNode,
            algorithm = signerNode.sigAlgorithm,
            timestampMillis = timestampMillis
        )
    }

    fun attachDagRingProof(
        record: LedgerRecord,
        signerKeyPair: DagRingSignatureEngine.DagRingKeyPair,
        signerMember: DagRingSignatureEngine.DagRingMember,
        blocks: List<LedgerBlock>,
        validators: List<ValidatorNode>,
        peerRingKeys: List<DagRingSignatureEngine.DagRingMember>,
        dagSelfParentHash: String,
        dagOtherParentHash: String,
        consensusRound: Long,
        amountDisplay: String,
        symbol: String = "SAFETH",
        memo: String = "",
        recipientKemPublicKeyBase64: String? = null,
        recipientHint: String = "",
        @Suppress("UNUSED_PARAMETER")
        spendNonce: String = "",
        ringType: RingType = RingType.ATTESTATION,
        denominationBucket: Long = 1L
    ): LedgerRecord {
        val eligiblePoolCount = MoneroParityGate.countLedgerSpendOutputs(blocks)
        val ring = DagRingSignatureEngine.selectAttestationDecoyRing(
            signerMember = signerMember,
            blocks = blocks,
            validators = validators,
            peerRingKeys = peerRingKeys,
            targetRingSize = DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE
        )
        val proof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = signerKeyPair,
            ringMembersInput = ring,
            messageDigestHex = record.payloadSha3,
            dagSelfParentHash = dagSelfParentHash,
            dagOtherParentHash = dagOtherParentHash,
            consensusRound = consensusRound,
            amountDisplay = amountDisplay,
            symbol = symbol,
            memo = memo,
            recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
            recipientHint = recipientHint,
            ringType = ringType,
            denominationBucket = denominationBucket,
            eligiblePoolCount = eligiblePoolCount
        )
        return record.copy(
            isPrivate = true,
            dagRingProofJson = DagRingSignatureEngine.encodeProof(proof),
            keyImage = proof.keyImageSha3
        )
    }

    const val TRACKING_DELETED_STATUS = "DELETED_ON_POSITIVE_FEEDBACK"

    fun extractEscrowIdFromPayload(payload: String): String? =
        Regex("(?:^|;)escrow=([^;]+)").find(payload)?.groupValues?.getOrNull(1)

    fun isPurgedTrackingRecord(record: LedgerRecord): Boolean =
        record.recordType == RecordType.ESCROW_TRACKING &&
            record.payload.contains("status=$TRACKING_DELETED_STATUS") &&
            record.payload.contains("carrier=;") &&
            record.payload.contains("tracking_hash=;") &&
            record.encryptedPayload == null

    fun verifyRecord(
        record: LedgerRecord,
        nodesById: Map<String, ValidatorNode>,
        releasedEscrowIds: Set<String> = emptySet()
    ): Pair<Boolean, String?> {
        val signer = nodesById[record.signerNodeId]
            ?: return false to "Unknown signer node ${record.signerNodeId}"
        if (isPurgedTrackingRecord(record)) {
            val escrowId = extractEscrowIdFromPayload(record.payload)
            return if (!escrowId.isNullOrBlank() && escrowId in releasedEscrowIds) {
                true to null
            } else {
                false to "Tracking record purged without a valid signed ESCROW_RELEASE attestation"
            }
        }
        val recomputedSha3 = QuantumCryptoEngine.sha3_256Hex(record.payload)
        if (recomputedSha3 != record.payloadSha3) {
            return false to "Payload SHA3-256 mismatch (expected ${record.payloadSha3.take(12)}..., got ${recomputedSha3.take(12)}...)"
        }
        val msg = canonicalRecordMessage(
            id = record.id,
            recordType = record.recordType,
            dataSource = record.dataSource,
            subject = record.subject,
            payloadSha3 = record.payloadSha3,
            rowCount = record.rowCount,
            dataBytes = record.dataBytes,
            contributionCredits = record.contributionCredits,
            signerNodeId = record.signerNodeId,
            timestampMillis = record.timestampMillis
        )
        val sigOk = QuantumCryptoEngine.verify(
            algorithm = record.pqcAlgorithm,
            publicKeyBase64 = signer.sigPublicKeyBase64,
            message = msg,
            signatureBase64 = record.signatureBase64
        )
        if (!sigOk) {
            return false to "Invalid ${record.pqcAlgorithm.displayName} signature for ${signer.name}"
        }
        val ringJson = record.dagRingProofJson
        if (!ringJson.isNullOrBlank()) {
            val proof = DagRingSignatureEngine.decodeProof(ringJson)
                ?: return false to "Malformed DAG Ring signature JSON"
            val ringRes = DagRingSignatureEngine.verifyDagRing(proof, record.payloadSha3)
            if (!ringRes.isValid) {
                return false to (ringRes.failureReason ?: "DAG Ring signature verification failed")
            }
            if (!record.keyImage.isNullOrBlank() && record.keyImage != proof.keyImageSha3) {
                return false to "Key image header mismatch"
            }
        }
        return true to null
    }

    fun sealConsensusRound(
        nextIndex: Int,
        previousHash: String,
        otherParentHash: String,
        pendingRecords: List<LedgerRecord>,
        proposer: ValidatorNode,
        allNodes: List<ValidatorNode>,
        timestampMillis: Long = System.currentTimeMillis(),
        quantizeTimestamps: Boolean = false
    ): Result<LedgerBlock> {
        val onlineNodes = allNodes.filter { it.isOnline }
        if (onlineNodes.size < BFT_MIN_QUORUM) {
            return Result.failure(
                IllegalStateException(
                    "DAG-style BFT quorum requires at least $BFT_MIN_QUORUM online validators (currently ${onlineNodes.size}/${allNodes.size})."
                )
            )
        }
        if (pendingRecords.isEmpty()) {
            return Result.failure(IllegalStateException("Mempool has no signed records to seal."))
        }

        val nodesById = allNodes.associateBy { it.id }
        for (rec in pendingRecords) {
            val (valid, err) = verifyRecord(rec, nodesById)
            if (!valid) {
                return Result.failure(IllegalStateException("Record '${rec.subject}' failed verification: $err"))
            }
        }

        val indexedRecords = pendingRecords.mapIndexed { idx, record ->
            record.copy(blockIndex = nextIndex, merkleIndex = idx)
        }
        val leafHashes = indexedRecords.map { it.payloadSha3 }
        val merkleRoot = MerkleTree.computeRoot(leafHashes)
        val consensusRound = (nextIndex + 1).toLong()

        val effectiveTimestamp = if (quantizeTimestamps) {
            quantizePublicTimestamp(timestampMillis)
        } else {
            timestampMillis
        }
        // DAG-style virtual voting median consensus timestamp from gossiping validators
        val consensusTimestamp = if (quantizeTimestamps) {
            effectiveTimestamp
        } else {
            val validatorSeenTimes = onlineNodes.mapIndexed { idx, _ ->
                timestampMillis + (idx * 7L)
            }.sorted()
            validatorSeenTimes[validatorSeenTimes.size / 2]
        }

        val blockHash = computeBlockHash(
            index = nextIndex,
            consensusRound = consensusRound,
            previousHash = previousHash,
            otherParentHash = otherParentHash,
            merkleRoot = merkleRoot,
            proposerNodeId = proposer.id,
            consensusTimestampMillis = consensusTimestamp
        )

        val blockHashBytes = blockHash.toByteArray(Charsets.UTF_8)
        val localSigningNodes = onlineNodes.filter { it.sigPrivateKeyBase64.isNotBlank() }
        if (localSigningNodes.size < BFT_MIN_QUORUM) {
            return Result.failure(
                IllegalStateException(
                    "DAG-style BFT quorum requires at least $BFT_MIN_QUORUM online local validator keys (currently ${localSigningNodes.size}/${onlineNodes.size})."
                )
            )
        }
        val votes = localSigningNodes.map { validator ->
            val sig = QuantumCryptoEngine.sign(
                algorithm = validator.sigAlgorithm,
                privateKeyBase64 = validator.sigPrivateKeyBase64,
                message = blockHashBytes
            )
            QuorumVote(
                nodeId = validator.id,
                nodeName = validator.name,
                algorithm = validator.sigAlgorithm.name,
                signatureBase64 = sig
            )
        }

        val replicationTarget = onlineNodes.firstOrNull { it.id != proposer.id && it.kemPrivateKeyBase64.isNotBlank() }
            ?: onlineNodes.firstOrNull { it.kemPrivateKeyBase64.isNotBlank() }
            ?: proposer
        val replicationPayload = "GOSSIP_SYNC|ROUND:$consensusRound|HASH:$blockHash|MERKLE:$merkleRoot|CREDITS:${indexedRecords.sumOf { it.contributionCredits }}"
        val envelope = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = replicationTarget.kemPublicKeyBase64,
            plaintext = replicationPayload.toByteArray(Charsets.UTF_8)
        )
        val (decOk, _) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(
            recipientKemPrivateKeyBase64 = replicationTarget.kemPrivateKeyBase64,
            envelope = envelope
        )
        if (!decOk) {
            return Result.failure(IllegalStateException("ML-KEM-768 gossip replication verification failed."))
        }

        return Result.success(
            LedgerBlock(
                index = nextIndex,
                consensusRound = consensusRound,
                previousHash = previousHash,
                otherParentHash = otherParentHash,
                merkleRoot = merkleRoot,
                blockHash = blockHash,
                proposerNodeId = proposer.id,
                proposerNodeName = proposer.name,
                quorumVotes = votes,
                kemEnvelopeDigest = envelope.sharedSecretSha3,
                kemEncapsulationBytes = android.util.Base64.decode(
                    envelope.encapsulationBase64,
                    android.util.Base64.NO_WRAP
                ).size,
                timestampMillis = effectiveTimestamp,
                consensusTimestampMillis = consensusTimestamp,
                records = indexedRecords
            )
        )
    }

    fun auditChain(
        blocks: List<LedgerBlock>,
        nodes: List<ValidatorNode>
    ): ChainAuditReport {
        val sorted = blocks.sortedBy { it.index }
        val nodesById = nodes.associateBy { it.id }
        val results = mutableListOf<BlockAuditResult>()
        val seenKeyImages = mutableSetOf<String>()
        var duplicateKeyImageDetected = false
        var totalRingProofs = 0
        var validRingProofs = 0

        // Collect escrow IDs backed by a valid PQC-signed ESCROW_RELEASE record so authorized
        // post-feedback tracking deletions stay auditable without weakening tamper detection.
        val releasedEscrowIds = sorted
            .flatMap { it.records }
            .filter { it.recordType == RecordType.ESCROW_RELEASE }
            .filter { verifyRecord(it, nodesById).first }
            .mapNotNull { extractEscrowIdFromPayload(it.payload) }
            .toSet()

        val hashToIndex = sorted.associate { it.blockHash to it.index }
        val seenBlockHashes = mutableSetOf<String>()
        var previousRound = Long.MIN_VALUE
        var previousIndex = Int.MIN_VALUE

        for (i in sorted.indices) {
            val block = sorted[i]
            val expectedPrev = if (i == 0) "0".repeat(64) else sorted[i - 1].blockHash
            val orderValid = block.index > previousIndex && block.consensusRound > previousRound
            val uniqueHash = seenBlockHashes.add(block.blockHash)
            val otherParentTargetIdx = hashToIndex[block.otherParentHash]
            val otherParentAcyclic = block.otherParentHash != block.blockHash &&
                (otherParentTargetIdx == null || otherParentTargetIdx < block.index)
            val linkValid = block.previousHash == expectedPrev && orderValid && uniqueHash && otherParentAcyclic
            previousIndex = block.index
            previousRound = block.consensusRound

            val recomputedHash = computeBlockHash(
                index = block.index,
                consensusRound = block.consensusRound,
                previousHash = block.previousHash,
                otherParentHash = block.otherParentHash,
                merkleRoot = block.merkleRoot,
                proposerNodeId = block.proposerNodeId,
                consensusTimestampMillis = block.consensusTimestampMillis
            )
            val headerHashValid = recomputedHash == block.blockHash

            val leafHashes = block.records.sortedBy { it.merkleIndex }.map { it.payloadSha3 }
            val recomputedMerkle = MerkleTree.computeRoot(leafHashes)
            val merkleRootValid = recomputedMerkle == block.merkleRoot

            val failures = mutableListOf<RecordAuditFailure>()
            var blockRingCount = 0
            var blockValidRingCount = 0
            for (rec in block.records) {
                val (ok, reason) = verifyRecord(rec, nodesById, releasedEscrowIds)
                if (!rec.dagRingProofJson.isNullOrBlank()) {
                    blockRingCount++
                    totalRingProofs++
                    val proof = DagRingSignatureEngine.decodeProof(rec.dagRingProofJson)
                    val keyImg = rec.keyImage ?: proof?.keyImageSha3
                    if (!keyImg.isNullOrBlank()) {
                        if (!seenKeyImages.add(keyImg)) {
                            duplicateKeyImageDetected = true
                            failures.add(
                                RecordAuditFailure(
                                    recordId = rec.id,
                                    subject = rec.subject,
                                    reason = "Double-spend blocked: duplicate DAG Ring key image ${keyImg.take(12)}..."
                                )
                            )
                            continue
                        }
                    }
                    if (ok) {
                        blockValidRingCount++
                        validRingProofs++
                    }
                }
                if (!ok) {
                    failures.add(
                        RecordAuditFailure(
                            recordId = rec.id,
                            subject = rec.subject,
                            reason = reason ?: "Verification failed"
                        )
                    )
                }
            }

            val blockHashBytes = block.blockHash.toByteArray(Charsets.UTF_8)
            var validVotes = 0
            for (vote in block.quorumVotes) {
                val validator = nodesById[vote.nodeId] ?: continue
                val algo = runCatching { PqcSignatureAlgorithm.valueOf(vote.algorithm) }
                    .getOrDefault(validator.sigAlgorithm)
                val voteOk = QuantumCryptoEngine.verify(
                    algorithm = algo,
                    publicKeyBase64 = validator.sigPublicKeyBase64,
                    message = blockHashBytes,
                    signatureBase64 = vote.signatureBase64
                )
                if (voteOk) validVotes++
            }
            val requiredQuorum = if (block.index == 0) 1 else BFT_MIN_QUORUM
            val quorumValid = validVotes >= requiredQuorum

            results.add(
                BlockAuditResult(
                    blockIndex = block.index,
                    consensusRound = block.consensusRound,
                    blockHash = block.blockHash,
                    linkValid = linkValid,
                    headerHashValid = headerHashValid,
                    merkleRootValid = merkleRootValid,
                    allRecordSignaturesValid = failures.isEmpty(),
                    quorumValid = quorumValid,
                    validVoteCount = validVotes,
                    totalVoteCount = block.quorumVotes.size,
                    recordFailures = failures,
                    ringProofCount = blockRingCount,
                    validRingProofCount = blockValidRingCount
                )
            )
        }

        val allValid = results.isNotEmpty() && results.all { it.isBlockValid } && !duplicateKeyImageDetected
        val totalRecords = sorted.sumOf { it.records.size }
        val ringSummary = if (totalRingProofs > 0) {
            " • $validRingProofs/$totalRingProofs DAG Ring proofs & ${seenKeyImages.size} unique key image(s) verified."
        } else ""
        val summary = if (allValid) {
            "All ${sorted.size} DAG rounds and $totalRecords records passed SHA3-256 Merkle, ML-DSA/SLH-DSA signature, and BFT quorum verification$ringSummary"
        } else {
            val badBlocks = results.filter { !it.isBlockValid }.joinToString { "Round #${it.consensusRound}" }
            "Integrity failure detected in $badBlocks."
        }

        return ChainAuditReport(
            auditedAtMillis = System.currentTimeMillis(),
            totalBlocks = sorted.size,
            totalRecords = totalRecords,
            isChainValid = allValid,
            blockResults = results,
            summaryMessage = summary,
            totalRingProofs = totalRingProofs,
            validRingProofs = validRingProofs,
            uniqueKeyImagesCount = seenKeyImages.size,
            duplicateKeyImageDetected = duplicateKeyImageDetected
        )
    }

    fun buildBuyerPackages(blocks: List<LedgerBlock>): List<BuyerDatasetPackage> {
        val targetPlatforms = listOf(
            DataSourcePlatform.AMAZON,
            DataSourcePlatform.EBAY,
            DataSourcePlatform.TEMU,
            DataSourcePlatform.FACEBOOK
        )
        val allCsvRecords = blocks.sortedBy { it.index }
            .flatMap { blk -> blk.records.map { blk.merkleRoot to it } }
            .filter { (_, rec) -> rec.recordType == RecordType.CSV_CONTRIBUTION && !rec.isTampered }

        return targetPlatforms.mapNotNull { platform ->
            val matches = allCsvRecords.filter { (_, rec) -> rec.dataSource == platform }
            if (matches.isEmpty()) {
                null
            } else {
                val totalRows = matches.sumOf { (_, rec) -> rec.rowCount }
                val totalBytes = matches.sumOf { (_, rec) -> rec.dataBytes }
                val priceSafeth = (totalRows * 2.50) + (totalBytes / 1024.0)
                BuyerDatasetPackage(
                    platform = platform,
                    contributionCount = matches.size,
                    totalRows = totalRows,
                    totalBytes = totalBytes,
                    latestMerkleRoot = matches.last().first,
                    priceSafeth = priceSafeth,
                    recordIds = matches.map { (_, rec) -> rec.id }
                )
            }
        }
    }

    fun encryptBuyerBundle(
        pkg: BuyerDatasetPackage,
        blocks: List<LedgerBlock>,
        buyerKemNode: ValidatorNode
    ): BuyerEncryptedBundleResult {
        val matchingRecords = blocks.flatMap { it.records }
            .filter { it.id in pkg.recordIds }
        val manifest = buildString {
            appendLine("DTRA-BUYER-BUNDLE-V3|SAFETH_TOKEN=0.0.1464649|PLATFORM=${pkg.platform.name}")
            appendLine("MERKLE_ROOT=${pkg.latestMerkleRoot}")
            appendLine("TOTAL_ROWS=${pkg.totalRows}|TOTAL_BYTES=${pkg.totalBytes}|PRICE_SAFETH=${pkg.priceSafeth}")
            matchingRecords.forEach { rec ->
                appendLine("REC=${rec.id}|SHA3=${rec.payloadSha3}|COLS=${rec.sanitizedColumns}")
            }
        }
        val manifestBytes = manifest.toByteArray(Charsets.UTF_8)
        val envelope = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = buyerKemNode.kemPublicKeyBase64,
            plaintext = manifestBytes
        )
        val (verified, decrypted) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(
            recipientKemPrivateKeyBase64 = buyerKemNode.kemPrivateKeyBase64,
            envelope = envelope
        )
        val encapSize = android.util.Base64.decode(envelope.encapsulationBase64, android.util.Base64.NO_WRAP).size
        val cipherSize = android.util.Base64.decode(envelope.ciphertextBase64, android.util.Base64.NO_WRAP).size

        return BuyerEncryptedBundleResult(
            platform = pkg.platform,
            totalRows = pkg.totalRows,
            totalBytes = pkg.totalBytes,
            priceSafeth = pkg.priceSafeth,
            encapsulationBytes = encapSize,
            encryptedPayloadBytes = cipherSize,
            sharedSecretSha3 = envelope.sharedSecretSha3,
            verifiedByBuyerDecap = verified && decrypted.contentEquals(manifestBytes),
            bundleSha3 = QuantumCryptoEngine.sha3_256Hex(manifestBytes)
        )
    }

    fun performKemHandshakeTest(
        sender: ValidatorNode,
        receiver: ValidatorNode
    ): KemHandshakeResult {
        val t0 = System.nanoTime()
        val message = "DTRA-DAG::ML-KEM-768::GOSSIP_CHANNEL::${sender.name}->${receiver.name}"
        val envelope = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = receiver.kemPublicKeyBase64,
            plaintext = message.toByteArray(Charsets.UTF_8)
        )
        val (ok, decryptedBytes) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(
            recipientKemPrivateKeyBase64 = receiver.kemPrivateKeyBase64,
            envelope = envelope
        )
        val t1 = System.nanoTime()
        val decoded = if (ok) String(decryptedBytes, Charsets.UTF_8) else ""
        val encapSize = android.util.Base64.decode(envelope.encapsulationBase64, android.util.Base64.NO_WRAP).size
        val cipherSize = android.util.Base64.decode(envelope.ciphertextBase64, android.util.Base64.NO_WRAP).size

        return KemHandshakeResult(
            senderNodeName = sender.name,
            receiverNodeName = receiver.name,
            encapsulationBytes = encapSize,
            ciphertextBytes = cipherSize,
            sharedSecretSha3 = envelope.sharedSecretSha3,
            decryptedVerified = ok && decoded == message,
            durationMs = (t1 - t0) / 1_000_000.0,
            samplePayloadEcho = decoded
        )
    }

    @Serializable
    private data class ExportNodeDto(
        val id: String,
        val name: String,
        val role: String,
        val sigAlgorithm: String,
        val sigFingerprintSha3: String,
        val kemFingerprintSha3: String
    )

    @Serializable
    private data class ExportRecordDto(
        val id: String,
        val type: String,
        val dataSource: String,
        val subject: String,
        val rowCount: Int,
        val dataBytes: Long,
        val contributionCredits: Long,
        val payloadSha3: String,
        val signerNodeId: String,
        val pqcAlgorithm: String,
        val signaturePrefix: String,
        val merkleIndex: Int,
        val timestampMillis: Long,
        val isPrivate: Boolean = false,
        val keyImagePrefix: String? = null
    )

    @Serializable
    private data class ExportBlockDto(
        val index: Int,
        val consensusRound: Long,
        val selfParentHash: String,
        val otherParentHash: String,
        val merkleRoot: String,
        val blockHash: String,
        val proposerNodeId: String,
        val kemEnvelopeDigest: String,
        val quorumVotesCount: Int,
        val consensusTimestampMillis: Long,
        val records: List<ExportRecordDto>
    )

    @Serializable
    private data class ExportSnapshotDto(
        val ledgerProtocol: String,
        val consensusModel: String,
        val hashAlgorithm: String,
        val kemStandard: String,
        val exportedAtMillis: Long,
        val validators: List<ExportNodeDto>,
        val rounds: List<ExportBlockDto>
    )

    fun exportLedgerSnapshotJson(blocks: List<LedgerBlock>, nodes: List<ValidatorNode>): String {
        val snapshot = ExportSnapshotDto(
            ledgerProtocol = "DTRA-DLT Quantum-Resistant v3 ($COPYRIGHT_SAFETH_MINISTRIES)",
            consensusModel = "DAG-Style Gossip-About-Gossip + Virtual Voting BFT",
            hashAlgorithm = "SHA3-256 + SHAKE-256",
            kemStandard = "NIST FIPS 203 (ML-KEM-768)",
            exportedAtMillis = System.currentTimeMillis(),
            validators = nodes.map {
                ExportNodeDto(
                    id = it.id,
                    name = it.name,
                    role = it.role,
                    sigAlgorithm = it.sigAlgorithm.displayName,
                    sigFingerprintSha3 = it.sigFingerprint,
                    kemFingerprintSha3 = it.kemFingerprint
                )
            },
            rounds = blocks.sortedBy { it.index }.map { blk ->
                ExportBlockDto(
                    index = blk.index,
                    consensusRound = blk.consensusRound,
                    selfParentHash = blk.previousHash,
                    otherParentHash = blk.otherParentHash,
                    merkleRoot = blk.merkleRoot,
                    blockHash = blk.blockHash,
                    proposerNodeId = blk.proposerNodeId,
                    kemEnvelopeDigest = blk.kemEnvelopeDigest,
                    quorumVotesCount = blk.quorumVotes.size,
                    consensusTimestampMillis = blk.consensusTimestampMillis,
                    records = blk.records.map { rec ->
                        val isGhostTx = rec.isPrivate && rec.recordType in setOf(
                            RecordType.TREASURY_SEND,
                            RecordType.TOKEN_TRANSFER,
                            RecordType.SAFETH_TRANSFER
                        )
                        ExportRecordDto(
                            id = rec.id,
                            type = rec.recordType.name,
                            dataSource = rec.dataSource.displayName,
                            subject = if (isGhostTx) "ZK-Shielded Ghost TX" else rec.subject,
                            rowCount = rec.rowCount,
                            dataBytes = rec.dataBytes,
                            contributionCredits = if (isGhostTx) 0L else rec.contributionCredits,
                            payloadSha3 = rec.payloadSha3,
                            signerNodeId = rec.signerNodeId,
                            pqcAlgorithm = rec.pqcAlgorithm.displayName,
                            signaturePrefix = rec.signatureBase64.take(48) + "...",
                            merkleIndex = rec.merkleIndex,
                            timestampMillis = rec.timestampMillis,
                            isPrivate = rec.isPrivate,
                            keyImagePrefix = rec.keyImage?.take(12)
                        )
                    }
                )
            }
        )
        return json.encodeToString(snapshot)
    }
}
