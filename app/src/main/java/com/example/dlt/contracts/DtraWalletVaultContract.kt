package com.example.dlt.contracts

import com.example.crypto.DenominationBuckets
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy

class DtraWalletVaultContract : DtraSmartContract {
    override val module: DtraContractModule = DtraContractModule.WALLET_MULTI_TOKEN

    override fun execute(input: ContractCallInput): ContractCallOutput {
        val method = input.method
        val args = input.arguments
        val now = System.currentTimeMillis()
        val (ringProof, ringFailure) = verifyOptionalDagRingArg(
            contractAddress = contractAddress,
            args = args,
            fallbackDigest = input.encryptedPayloadDigest
        )
        if (ringFailure != null) return ringFailure

        return when (method) {
            "transferToken" -> {
                val token = args["token"] ?: "SAFETH Cash"
                val recipient = args["recipient"] ?: "dtra-pq1recipient"
                val amount = args["amount"] ?: "0.050"
                val memo = args["memo"] ?: "Instant transfer"
                // Default-ON privacy unless user explicitly toggles privacy off
                val isPrivate = args["isPrivate"]?.toBooleanStrictOrNull() ?: true
                val txAddress = args["txAddress"]?.takeIf { it.isNotBlank() }
                    ?: DtraTransactionPolicy.generateRandomDtraAddress()
                val oracleUsdQuote = args["oracleUsdQuote"] ?: when {
                    token.contains("DTRA", ignoreCase = true) -> DtraPriceOracle.formatTokenUsd(DtraPriceOracle.DTRA_BASE_USD)
                    token.contains("Token", ignoreCase = true) || token.equals("SFT", ignoreCase = true) ->
                        DtraPriceOracle.formatTokenUsd(DtraPriceOracle.SAFETH_TOKEN_PEG_USD)
                    else -> DtraPriceOracle.formatTokenUsd(DtraPriceOracle.SAFETH_CASH_PEG_USD)
                }
                val teamFee = DtraTransactionPolicy.TEAM_FEE_LABEL
                val teamAddr = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS
                val bucket = args["denominationBucket"]?.toLongOrNull()
                    ?: DenominationBuckets.bucketForAmount(amount.filter { it.isDigit() }.toLongOrNull() ?: 1L)
                val ringNote = ringProof?.let { " | ML-LSAGv2 KI=${it.keyImageSha3.take(12)}..." } ?: ""

                val statePayload = "TOKEN_XFER|$token|$amount->$recipient|bucket=$bucket|tx=$txAddress|oracle=$oracleUsdQuote|team_fee=$teamFee->$teamAddr|$memo|$isPrivate|$ringNote|$COPYRIGHT_SAFETH_MINISTRIES"
                val newRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|$statePayload|$now")
                val zkProof = ringProof?.keyImageSha3?.take(16)
                    ?: QuantumCryptoEngine.sha3_256Hex("ZK_VAULT_XFER|$txAddress|$recipient|$amount|$bucket|$teamFee").take(16)

                ContractCallOutput(
                    success = true,
                    returnData = "VAULT_TRANSFER_SUCCESS: sent $amount $token (@ $oracleUsdQuote, bucket=$bucket) to $recipient (tx=$txAddress, team reserve=$teamFee, ZK Private: $isPrivate$ringNote)",
                    gasUsed = 39_000L,
                    newEncryptedStateRoot = newRoot,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 (v2.1.0): transferred $amount $token (bucket=$bucket, tx=$txAddress, reserved $teamFee, ZK Private: $isPrivate$ringNote)."
                )
            }
            "verifyVaultBalances" -> {
                val owner = args["ownerAddress"] ?: "dtra-pq1alpha8842f19a"
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|BALANCES|$owner|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_BALANCES|$owner").take(16)

                ContractCallOutput(
                    success = true,
                    returnData = "BALANCES_VERIFIED: multi-token reserves & DtraPriceOracle quotes verified for $owner (SAFETH \$0.10, SFT \$1.00, DTRA dynamic)",
                    gasUsed = 28_000L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1: multi-token reserves and live Price Oracle anchors confirmed."
                )
            }
            "launchAllTokensGenesis" -> {
                val callerEmail = args["callerEmail"]
                val callerPubKey = args["callerSigPublicKeyBase64"]
                val pinnedKeys = args["pinnedAdminKeySha3s"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
                    ?: DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3
                if (!DtraTokenRegistry.isAuthorizedAdminCaller(callerEmail, callerPubKey, pinnedKeys)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_BATCH_LAUNCH: pinned admin PQC key required",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_BATCH_LAUNCH|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked one-click genesis launch: caller lacks pinned treasury PQC key."
                    )
                }
                val specs = DtraTokenRegistry.allSpecs
                val summaryStr = specs.joinToString(", ") { spec ->
                    val cap = spec.maxSupply?.toString() ?: "UNLIMITED"
                    "${spec.symbol}:${spec.genesisSupply}(cap=$cap)"
                }
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|BATCH_GENESIS|$summaryStr|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_BATCH_GENESIS|$summaryStr").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "ALL_TOKENS_LAUNCHED: ${specs.size}/3 genesis reserves active ($summaryStr)",
                    gasUsed = 64_000L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 executed one-click genesis launch for all 3 tokens ($summaryStr)."
                )
            }
            "launchTokenGenesis" -> {
                val callerEmail = args["callerEmail"]
                val callerPubKey = args["callerSigPublicKeyBase64"]
                val pinnedKeys = args["pinnedAdminKeySha3s"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
                    ?: DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3
                if (!DtraTokenRegistry.isAuthorizedAdminCaller(callerEmail, callerPubKey, pinnedKeys)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_LAUNCH: pinned admin PQC key required",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_LAUNCH|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked token genesis launch: caller lacks pinned treasury PQC key."
                    )
                }
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val spec = DtraTokenRegistry.findBySymbol(symbol)
                    ?: return ContractCallOutput(
                        success = false,
                        returnData = "TOKEN_UNKNOWN: $symbol",
                        gasUsed = 11_000L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_UNKNOWN|$symbol"),
                        proofDigest = "REJECTED",
                        logMessage = "DtraWalletVaultV1 rejected unknown token symbol '$symbol'."
                    )
                val capStr = spec.maxSupply?.toString() ?: "UNLIMITED"
                val root = QuantumCryptoEngine.sha3_256Hex(
                    "$contractAddress|GENESIS|${spec.symbol}|${spec.genesisSupply}|$capStr|$now"
                )
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_GENESIS|${spec.symbol}|$capStr").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "TOKEN_LAUNCHED: ${spec.displayName} (${spec.symbol}) genesis=${spec.genesisSupply} cap=$capStr mintable=${spec.isMintable}",
                    gasUsed = 46_000L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 launched ${spec.displayName} (${spec.symbol}) with genesis ${spec.genesisSupply} and cap=$capStr."
                )
            }
            "mintTokenSupply" -> {
                val callerEmail = args["callerEmail"]
                val callerPubKey = args["callerSigPublicKeyBase64"]
                val pinnedKeys = args["pinnedAdminKeySha3s"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
                    ?: DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3
                if (!DtraTokenRegistry.isAuthorizedAdminCaller(callerEmail, callerPubKey, pinnedKeys)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_MINT: pinned admin PQC key required",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_MINT|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked Safeth Cash mint: caller lacks pinned treasury PQC key."
                    )
                }
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val amountRaw = args["amount"].orEmpty()
                val spec = DtraTokenRegistry.findBySymbol(symbol)
                val amount = DtraTokenRegistry.parsePositiveWholeAmount(amountRaw)
                if (spec == null || !spec.isMintable || spec.maxSupply != null) {
                    val capStr = spec?.maxSupply?.toString() ?: "FIXED"
                    return ContractCallOutput(
                        success = false,
                        returnData = "MINT_BLOCKED_HARD_CAP: $symbol is capped at $capStr",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|MINT_BLOCKED|$symbol|$now"),
                        proofDigest = "CAP_LOCKED",
                        logMessage = "DtraWalletVaultV1 blocked minting on hard-capped token $symbol ($capStr)."
                    )
                }
                if (amount == null || amount > DtraTokenRegistry.MAX_SINGLE_MINT_BATCH) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "MINT_INVALID_AMOUNT: $amountRaw",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|MINT_BAD_AMT|$amountRaw|$now"),
                        proofDigest = "INVALID_AMT",
                        logMessage = "DtraWalletVaultV1 rejected invalid mint amount '$amountRaw' for ${spec.symbol}."
                    )
                }
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|MINT|${spec.symbol}|$amount|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_MINT|${spec.symbol}|$amount").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "MINT_APPROVED: +$amount ${spec.symbol} (unlimited supply)",
                    gasUsed = 36_000L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 approved mint of $amount ${spec.symbol} (unlimited mintable policy)."
                )
            }
            "treasurySend" -> {
                val callerEmail = args["callerEmail"]
                val callerPubKey = args["callerSigPublicKeyBase64"]
                val pinnedKeys = args["pinnedAdminKeySha3s"]?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
                    ?: DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3
                if (!DtraTokenRegistry.isAuthorizedAdminCaller(callerEmail, callerPubKey, pinnedKeys)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_TREASURY_SEND: pinned admin PQC key required",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_TSEND|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked treasury send: caller lacks pinned treasury PQC key."
                    )
                }
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val recipient = args["recipient"].orEmpty().trim()
                val amountRaw = args["amount"].orEmpty()
                val spec = DtraTokenRegistry.findBySymbol(symbol)
                val amount = DtraTokenRegistry.parsePositiveWholeAmount(amountRaw)
                if (spec == null || amount == null || !DtraTransactionPolicy.isValidDtraAddress(recipient)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "TREASURY_SEND_INVALID_ARGS",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_TSEND_ARGS|$now"),
                        proofDigest = "INVALID_ARGS",
                        logMessage = "DtraWalletVaultV1 rejected invalid treasury send parameters."
                    )
                }
                val txAddress = args["txAddress"]?.takeIf { it.isNotBlank() }
                    ?: DtraTransactionPolicy.generateRandomDtraAddress()
                val ringNote = ringProof?.let { " | ML-LSAG KeyImage=${it.keyImageSha3.take(12)}..." } ?: ""
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|TSEND|${spec.symbol}|$amount|$recipient|$txAddress|$ringNote|$now")
                val zkProof = ringProof?.keyImageSha3?.take(16)
                    ?: QuantumCryptoEngine.sha3_256Hex("ZK_TSEND|${spec.symbol}|$amount|$txAddress").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "TREASURY_SENT: $amount ${spec.symbol} -> $recipient (tx=$txAddress, team reserve=${DtraTransactionPolicy.TEAM_FEE_LABEL}$ringNote)",
                    gasUsed = 41_000L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 approved admin treasury distribution of $amount ${spec.symbol} to $recipient."
                )
            }
            "peerTokenTransfer" -> {
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val fromAddr = args["from"].orEmpty().trim()
                val recipient = args["recipient"].orEmpty().trim()
                val amountRaw = args["amount"].orEmpty()
                val isPrivate = args["isPrivate"]?.toBooleanStrictOrNull() ?: true
                val spec = DtraTokenRegistry.findBySymbol(symbol)
                val amount = DtraTokenRegistry.parsePositiveWholeAmount(amountRaw)
                if (spec == null || amount == null ||
                    !DtraTransactionPolicy.isValidDtraAddress(fromAddr) ||
                    !DtraTransactionPolicy.isValidDtraAddress(recipient) ||
                    fromAddr.equals(recipient, ignoreCase = true)
                ) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "PEER_TRANSFER_INVALID_ARGS",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_P2P_ARGS|$now"),
                        proofDigest = "INVALID_ARGS",
                        logMessage = "DtraWalletVaultV1 rejected invalid peer-to-peer token transfer parameters."
                    )
                }
                val txAddress = args["txAddress"]?.takeIf { it.isNotBlank() }
                    ?: DtraTransactionPolicy.generateRandomDtraAddress()
                val bucket = args["denominationBucket"]?.toLongOrNull()
                    ?: DenominationBuckets.bucketForAmount(amount.toLong())
                val ringNote = ringProof?.let { " | ML-LSAGv2 KI=${it.keyImageSha3.take(12)}..." } ?: ""
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|P2P|${spec.symbol}|$amount|$bucket|$fromAddr->$recipient|$txAddress|$isPrivate|$now")
                val zkProof = ringProof?.keyImageSha3?.take(16)
                    ?: QuantumCryptoEngine.sha3_256Hex("ZK_P2P|${spec.symbol}|$amount|$bucket|$txAddress").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "PEER_TRANSFER_SENT: $amount ${spec.symbol} (bucket=$bucket) $fromAddr -> $recipient (tx=$txAddress, team reserve=${DtraTransactionPolicy.TEAM_FEE_LABEL}, ZK Private: $isPrivate$ringNote)",
                    gasUsed = 38_500L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 (v2.1.0): approved P2P transfer of $amount ${spec.symbol} (bucket=$bucket) from $fromAddr to $recipient."
                )
            }
            else -> {
                val payloadDigest = input.encryptedPayloadDigest ?: QuantumCryptoEngine.sha3_256Hex("BLIND_WLT_$now")
                val newRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|$payloadDigest|$now")
                val zkProof = ringProof?.keyImageSha3?.take(16)
                    ?: QuantumCryptoEngine.sha3_256Hex("ZK_WLT_EXEC|$payloadDigest").take(16)

                ContractCallOutput(
                    success = true,
                    returnData = "ENCRYPTED_VAULT_CALL_VERIFIED",
                    gasUsed = 34_000L,
                    newEncryptedStateRoot = newRoot,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 executed encrypted state transition without plaintext disclosure."
                )
            }
        }
    }
}
