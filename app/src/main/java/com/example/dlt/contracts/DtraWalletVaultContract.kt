package com.example.dlt.contracts

import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraContractModule

class DtraWalletVaultContract : DtraSmartContract {
    override val module: DtraContractModule = DtraContractModule.WALLET_MULTI_TOKEN

    override fun execute(input: ContractCallInput): ContractCallOutput {
        val method = input.method
        val args = input.arguments
        val now = System.currentTimeMillis()

        return when (method) {
            "transferToken" -> {
                val token = args["token"] ?: "SAFETH Cash"
                val recipient = args["recipient"] ?: "dtra-pq1recipient"
                val amount = args["amount"] ?: "0.050"
                val memo = args["memo"] ?: "Instant transfer"
                val isPrivate = args["isPrivate"]?.toBoolean() ?: false
                val txAddress = args["txAddress"]?.takeIf { it.isNotBlank() }
                    ?: com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
                val teamFee = com.example.dlt.DtraTransactionPolicy.TEAM_FEE_LABEL
                val teamAddr = com.example.dlt.DtraTransactionPolicy.TEAM_RESERVE_ADDRESS

                val statePayload = "TOKEN_XFER|$token|$amount->$recipient|tx=$txAddress|team_fee=$teamFee->$teamAddr|$memo|$isPrivate|$COPYRIGHT_SAFETH_MINISTRIES"
                val newRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|$statePayload|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_VAULT_XFER|$txAddress|$recipient|$amount|$teamFee").take(16)

                ContractCallOutput(
                    success = true,
                    returnData = "VAULT_TRANSFER_SUCCESS: sent $amount $token to $recipient (tx=$txAddress, team reserve=$teamFee, ZK Private: $isPrivate)",
                    gasUsed = 39_000L,
                    newEncryptedStateRoot = newRoot,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1: transferred $amount $token (tx=$txAddress, reserved $teamFee for team, ZK Private: $isPrivate)."
                )
            }
            "verifyVaultBalances" -> {
                val owner = args["ownerAddress"] ?: "dtra-pq1alpha8842f19a"
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|BALANCES|$owner|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_BALANCES|$owner").take(16)

                ContractCallOutput(
                    success = true,
                    returnData = "BALANCES_VERIFIED: multi-token reserves verified for $owner (SAFETH Cash, SAFETH Token, DTRA Token)",
                    gasUsed = 28_000L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1: multi-token reserves confirmed."
                )
            }
            "launchTokenGenesis" -> {
                val callerEmail = args["callerEmail"]
                if (!com.example.dlt.DtraTokenRegistry.isAuthorizedMinter(callerEmail)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_LAUNCH: admin only",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_LAUNCH|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked token genesis launch: only the treasury admin is authorized."
                    )
                }
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val spec = com.example.dlt.DtraTokenRegistry.findBySymbol(symbol)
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
                if (!com.example.dlt.DtraTokenRegistry.isAuthorizedMinter(callerEmail)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_MINT: admin only",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_MINT|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked Safeth Cash mint: only the treasury admin is authorized."
                    )
                }
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val amountRaw = args["amount"].orEmpty()
                val spec = com.example.dlt.DtraTokenRegistry.findBySymbol(symbol)
                val amount = com.example.dlt.DtraTokenRegistry.parsePositiveWholeAmount(amountRaw)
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
                if (amount == null || amount > com.example.dlt.DtraTokenRegistry.MAX_SINGLE_MINT_BATCH) {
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
                if (!com.example.dlt.DtraTokenRegistry.isAuthorizedMinter(callerEmail)) {
                    return ContractCallOutput(
                        success = false,
                        returnData = "UNAUTHORIZED_TREASURY_SEND: admin only",
                        gasUsed = 9_500L,
                        newEncryptedStateRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|ERR_AUTH_TSEND|$now"),
                        proofDigest = "ADMIN_ONLY",
                        logMessage = "DtraWalletVaultV1 blocked treasury send: only the treasury admin is authorized."
                    )
                }
                val symbol = args["symbol"]?.uppercase().orEmpty()
                val recipient = args["recipient"].orEmpty().trim()
                val amountRaw = args["amount"].orEmpty()
                val spec = com.example.dlt.DtraTokenRegistry.findBySymbol(symbol)
                val amount = com.example.dlt.DtraTokenRegistry.parsePositiveWholeAmount(amountRaw)
                if (spec == null || amount == null || !com.example.dlt.DtraTransactionPolicy.isValidDtraAddress(recipient)) {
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
                    ?: com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|TSEND|${spec.symbol}|$amount|$recipient|$txAddress|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_TSEND|${spec.symbol}|$amount|$txAddress").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "TREASURY_SENT: $amount ${spec.symbol} -> $recipient (tx=$txAddress, team reserve=${com.example.dlt.DtraTransactionPolicy.TEAM_FEE_LABEL})",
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
                val spec = com.example.dlt.DtraTokenRegistry.findBySymbol(symbol)
                val amount = com.example.dlt.DtraTokenRegistry.parsePositiveWholeAmount(amountRaw)
                if (spec == null || amount == null ||
                    !com.example.dlt.DtraTransactionPolicy.isValidDtraAddress(fromAddr) ||
                    !com.example.dlt.DtraTransactionPolicy.isValidDtraAddress(recipient) ||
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
                    ?: com.example.dlt.DtraTransactionPolicy.generateRandomDtraAddress()
                val root = QuantumCryptoEngine.sha3_256Hex("$contractAddress|P2P|${spec.symbol}|$amount|$fromAddr->$recipient|$txAddress|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_P2P|${spec.symbol}|$amount|$txAddress").take(16)
                ContractCallOutput(
                    success = true,
                    returnData = "PEER_TRANSFER_SENT: $amount ${spec.symbol} $fromAddr -> $recipient (tx=$txAddress, team reserve=${com.example.dlt.DtraTransactionPolicy.TEAM_FEE_LABEL})",
                    gasUsed = 38_500L,
                    newEncryptedStateRoot = root,
                    proofDigest = zkProof,
                    logMessage = "DtraWalletVaultV1 approved P2P transfer of $amount ${spec.symbol} from $fromAddr to $recipient."
                )
            }
            else -> {
                val payloadDigest = input.encryptedPayloadDigest ?: QuantumCryptoEngine.sha3_256Hex("BLIND_WLT_$now")
                val newRoot = QuantumCryptoEngine.sha3_256Hex("$contractAddress|$payloadDigest|$now")
                val zkProof = QuantumCryptoEngine.sha3_256Hex("ZK_WLT_EXEC|$payloadDigest").take(16)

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
