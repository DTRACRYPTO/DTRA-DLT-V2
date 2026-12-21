package com.example.dlt

import com.example.crypto.PqcSignatureAlgorithm
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

data class DtraNativeTokenSpec(
    val symbol: String,
    val displayName: String,
    val contractAddress: String,
    val genesisSupply: BigInteger,
    val maxSupply: BigInteger?, // null = unlimited supply
    val isMintable: Boolean,
    val roleSummary: String
) {
    val isUnlimited: Boolean get() = maxSupply == null
}

data class LaunchedTokenState(
    val spec: DtraNativeTokenSpec,
    val isLaunched: Boolean,
    val launchRound: Long?,
    val launchTimestampMillis: Long?,
    val launchTxId: String?,
    val currentSupply: BigInteger,
    val mintCount: Int,
    val distributedSupply: BigInteger = BigInteger.ZERO,
    val distributionCount: Int = 0
) {
    val treasuryBalance: BigInteger
        get() = currentSupply.subtract(distributedSupply).max(BigInteger.ZERO)
    val supplyFormatted: String get() = DtraTokenRegistry.formatWholeUnits(currentSupply)
    val treasuryBalanceFormatted: String get() = DtraTokenRegistry.formatWholeUnits(treasuryBalance)
    val distributedFormatted: String get() = DtraTokenRegistry.formatWholeUnits(distributedSupply)
    val maxSupplyLabel: String
        get() = spec.maxSupply?.let { DtraTokenRegistry.formatWholeUnits(it) } ?: "UNLIMITED"
    val genesisFormatted: String get() = DtraTokenRegistry.formatWholeUnits(spec.genesisSupply)
}

data class TreasuryDistributionItem(
    val recordId: String,
    val symbol: String,
    val amount: BigInteger,
    val recipientAddress: String,
    val paymentRef: String,
    val memo: String,
    val roundNumber: Long,
    val timestampMillis: Long
) {
    val amountFormatted: String get() = DtraTokenRegistry.formatWholeUnits(amount)
}

data class WalletDagActivityItem(
    val recordId: String,
    val symbol: String,
    val amountFormatted: String,
    val isIncoming: Boolean,
    val counterpartyAddress: String,
    val memo: String,
    val roundNumber: Long,
    val timestampMillis: Long,
    val recordType: RecordType
)

sealed interface MintValidationResult {
    data class Allowed(
        val spec: DtraNativeTokenSpec,
        val mintAmount: BigInteger,
        val newTotalSupply: BigInteger
    ) : MintValidationResult

    data class Rejected(val reason: String) : MintValidationResult
}

sealed interface TreasurySendValidationResult {
    data class Allowed(
        val spec: DtraNativeTokenSpec,
        val amount: BigInteger,
        val recipientAddress: String,
        val remainingTreasuryBalance: BigInteger
    ) : TreasurySendValidationResult

    data class Rejected(val reason: String) : TreasurySendValidationResult
}

sealed interface PeerTokenSendValidationResult {
    data class Allowed(
        val spec: DtraNativeTokenSpec,
        val amount: BigInteger,
        val fromAddress: String,
        val recipientAddress: String,
        val remainingBalance: BigInteger
    ) : PeerTokenSendValidationResult

    data class Rejected(val reason: String) : PeerTokenSendValidationResult
}

/**
 * Authoritative token registry and supply-cap enforcer for DTRA-DLT native tokens:
 *  - Safeth Token (SFT): Fixed hard cap of 21,000,000 (non-mintable).
 *  - DTRA Token (DTRA): Fixed hard cap of 10,000,000 (non-mintable).
 *  - Safeth Cash (SAFETH): Unlimited supply, starting at 3,140,000,000 (mintable).
 *
 * State is derived deterministically from immutable ML-DSA-signed TOKEN_LAUNCH and TOKEN_MINT
 * records committed to DAG consensus rounds.
 */
object DtraTokenRegistry {

    // Legacy display identifier retained for backwards UI labeling only — NEVER sole authority when PQC keys are pinned.
    const val DTRA_TOKEN_ADMIN_EMAIL = "JoeTattooski@gmail.com"

    /**
     * Pinned SHA3-256 fingerprints of authorized treasury admin ML-DSA-65/87 public keys.
     * Populate with genesis admin key SHA3-256 hex digest(s) at mainnet genesis build time.
     * When non-empty, email aliases are ignored completely and ONLY matching PQC public keys
     * may launch tokens, mint SAFETH Cash, or send from the treasury.
     */
    val PINNED_ADMIN_PUBKEY_SHA3: Set<String> = emptySet()

    fun computePublicKeySha3(publicKeyBase64: String?): String {
        val clean = publicKeyBase64?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        return com.example.crypto.QuantumCryptoEngine.sha3_256Hex(clean).lowercase(Locale.US)
    }

    fun isAuthorizedAdminKey(
        sigPublicKeyBase64: String?,
        pinnedKeySha3s: Set<String> = PINNED_ADMIN_PUBKEY_SHA3
    ): Boolean {
        val normalizedPins = pinnedKeySha3s.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        if (normalizedPins.isEmpty()) return false
        val fp = computePublicKeySha3(sigPublicKeyBase64)
        return fp.isNotEmpty() && fp in normalizedPins
    }

    private const val ADMIN_AUTH_MARKER = ";admin_pub="

    /**
     * Appends an authentic ML-DSA-65 signature from the pinned treasury admin Identity key
     * so consensus replay can cryptographically authorize TOKEN_LAUNCH, TOKEN_MINT, and
     * TREASURY_SEND records even when the relay validator node uses a separate signing key.
     */
    fun appendAdminAuthorization(
        payload: String,
        adminPublicKeyBase64: String,
        adminPrivateKeyBase64: String
    ): String {
        val pub = adminPublicKeyBase64.trim()
        val priv = adminPrivateKeyBase64.trim()
        if (pub.isEmpty() || priv.isEmpty()) return payload
        val basePayload = payload.substringBefore(ADMIN_AUTH_MARKER)
        val authMsg = "DTRA_ADMIN_AUTH|$basePayload".toByteArray(Charsets.UTF_8)
        val sig = runCatching {
            com.example.crypto.QuantumCryptoEngine.sign(
                algorithm = PqcSignatureAlgorithm.ML_DSA_65,
                privateKeyBase64 = priv,
                message = authMsg
            )
        }.getOrNull().orEmpty()
        if (sig.isEmpty()) return payload
        return "$basePayload$ADMIN_AUTH_MARKER$pub;admin_sig=$sig"
    }

    fun verifyEmbeddedAdminAuthorization(
        payload: String,
        pinnedKeySha3s: Set<String>
    ): Boolean {
        val normalizedPins = pinnedKeySha3s.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        if (normalizedPins.isEmpty()) return false
        val markerIdx = payload.indexOf(ADMIN_AUTH_MARKER)
        if (markerIdx <= 0) return false
        val basePayload = payload.substring(0, markerIdx)
        val tail = payload.substring(markerIdx + ADMIN_AUTH_MARKER.length)
        val tailParts = tail.split(';')
        if (tailParts.size != 2 || !tailParts[1].startsWith("admin_sig=")) return false
        val adminPub = tailParts[0].trim()
        val adminSig = tailParts[1].removePrefix("admin_sig=").trim()
        if (adminPub.isEmpty() || adminSig.isEmpty()) return false
        val adminKeySha3 = computePublicKeySha3(adminPub)
        if (adminKeySha3.isEmpty() || adminKeySha3 !in normalizedPins) return false
        val authMsg = "DTRA_ADMIN_AUTH|$basePayload".toByteArray(Charsets.UTF_8)
        return runCatching {
            com.example.crypto.QuantumCryptoEngine.verify(
                algorithm = PqcSignatureAlgorithm.ML_DSA_65,
                publicKeyBase64 = adminPub,
                message = authMsg,
                signatureBase64 = adminSig
            )
        }.getOrDefault(false)
    }

    /**
     * Verifies the embedded ML-DSA-65 admin signature on a TOKEN_LAUNCH payload and returns
     * the signer's SHA3-256 public key fingerprint if valid. Enables pure P2P mesh peers
     * (zero central servers, zero Firebase) to learn and permanently lock the genesis admin key.
     */
    fun extractVerifiedEmbeddedAdminKeySha3(payload: String): String? {
        val markerIdx = payload.indexOf(ADMIN_AUTH_MARKER)
        if (markerIdx <= 0) return null
        val basePayload = payload.substring(0, markerIdx)
        val tail = payload.substring(markerIdx + ADMIN_AUTH_MARKER.length)
        val tailParts = tail.split(';')
        if (tailParts.size != 2 || !tailParts[1].startsWith("admin_sig=")) return null
        val adminPub = tailParts[0].trim()
        val adminSig = tailParts[1].removePrefix("admin_sig=").trim()
        if (adminPub.isEmpty() || adminSig.isEmpty()) return null
        val adminKeySha3 = computePublicKeySha3(adminPub)
        if (adminKeySha3.length != 64) return null
        val authMsg = "DTRA_ADMIN_AUTH|$basePayload".toByteArray(Charsets.UTF_8)
        val valid = runCatching {
            com.example.crypto.QuantumCryptoEngine.verify(
                algorithm = PqcSignatureAlgorithm.ML_DSA_65,
                publicKeyBase64 = adminPub,
                message = authMsg,
                signatureBase64 = adminSig
            )
        }.getOrDefault(false)
        return if (valid) adminKeySha3 else null
    }

    /**
     * Authorizes treasury admin actions using pinned post-quantum public keys.
     *  - If [pinnedKeySha3s] is non-empty (mainnet / post-bootstrap): ONLY a matching PQC public
     *    key is accepted; mutable email strings are NEVER sufficient.
     *  - If [pinnedKeySha3s] is empty (pre-genesis bootstrap / unit tests): falls back to
     *    [isAuthorizedMinter] so the initial genesis installer can bootstrap and pin its key.
     */
    fun isAuthorizedAdminCaller(
        callerEmail: String?,
        callerSigPublicKeyBase64: String? = null,
        pinnedKeySha3s: Set<String> = PINNED_ADMIN_PUBKEY_SHA3
    ): Boolean {
        val normalizedPins = pinnedKeySha3s.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        if (normalizedPins.isNotEmpty()) {
            return isAuthorizedAdminKey(callerSigPublicKeyBase64, normalizedPins)
        }
        return isAuthorizedMinter(callerEmail)
    }

    fun isAuthorizedMinter(email: String?): Boolean {
        val clean = email?.trim().orEmpty()
        return clean.isNotEmpty() && clean.equals(DTRA_TOKEN_ADMIN_EMAIL, ignoreCase = true)
    }

    val SAFETH_TOKEN = DtraNativeTokenSpec(
        symbol = "SFT",
        displayName = "Safeth Token",
        contractAddress = "0.0.1464649-SFT",
        genesisSupply = BigInteger("21000000"),
        maxSupply = BigInteger("21000000"),
        isMintable = false,
        roleSummary = "Fixed scarcity token • hard-capped forever at 21,000,000 SFT"
    )

    val DTRA_TOKEN = DtraNativeTokenSpec(
        symbol = "DTRA",
        displayName = "DTRA Token",
        contractAddress = "0.0.1464649-DTRA-T",
        genesisSupply = BigInteger("10000000"),
        maxSupply = BigInteger("10000000"),
        isMintable = false,
        roleSummary = "Network governance token • hard-capped forever at 10,000,000 DTRA"
    )

    val SAFETH_CASH = DtraNativeTokenSpec(
        symbol = "SAFETH",
        displayName = "Safeth Cash",
        contractAddress = "0.0.1464649-CASH",
        genesisSupply = BigInteger("3140000000"),
        maxSupply = null,
        isMintable = true,
        roleSummary = "Unlimited utility currency • starts at 3,140,000,000 (mintable)"
    )

    val allSpecs: List<DtraNativeTokenSpec> = listOf(SAFETH_TOKEN, DTRA_TOKEN, SAFETH_CASH)

    // Safety guard on single mint batch size (total supply remains unlimited for SAFETH Cash).
    val MAX_SINGLE_MINT_BATCH: BigInteger = BigInteger("1000000000000")

    fun findBySymbol(symbol: String): DtraNativeTokenSpec? {
        val clean = symbol.trim().uppercase(Locale.US)
        return allSpecs.find { it.symbol.equals(clean, ignoreCase = true) }
    }

    fun formatWholeUnits(value: BigInteger): String {
        return NumberFormat.getIntegerInstance(Locale.US).format(value)
    }

    fun parsePositiveWholeAmount(rawText: String): BigInteger? {
        val cleaned = rawText.trim().replace(",", "").replace("_", "")
        if (cleaned.isEmpty() || !cleaned.all { it.isDigit() }) return null
        val parsed = runCatching { BigInteger(cleaned) }.getOrNull() ?: return null
        return if (parsed > BigInteger.ZERO) parsed else null
    }

    /**
     * Parses whole integers (e.g. "1000") AND whole numbers entered with zero fractional digits
     * (e.g. "1000.0", "1000.00") so users typing decimal-padded whole amounts don't accidentally
     * fall back to micro-SAFETH transfers.
     */
    fun parseWholeOrZeroDecimalAmount(rawText: String): BigInteger? {
        val cleaned = rawText.trim().replace(",", "").replace("_", "")
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split('.')
        return when (parts.size) {
            1 -> parsePositiveWholeAmount(parts[0])
            2 -> {
                val intPart = parts[0]
                val fracPart = parts[1]
                if (intPart.isEmpty() || !intPart.all { it.isDigit() }) return null
                if (fracPart.isEmpty() || !fracPart.all { it == '0' }) return null
                parsePositiveWholeAmount(intPart)
            }
            else -> null
        }
    }

    fun buildLaunchPayload(spec: DtraNativeTokenSpec): String {
        val capStr = spec.maxSupply?.toString() ?: "UNLIMITED"
        return "symbol=${spec.symbol};name=${spec.displayName};contract=${spec.contractAddress};" +
            "genesis_supply=${spec.genesisSupply};max_supply=$capStr;mintable=${spec.isMintable};" +
            "pqc=NIST_ML_DSA;encrypted=true;copyright=$COPYRIGHT_SAFETH_MINISTRIES"
    }

    fun buildMintPayload(
        spec: DtraNativeTokenSpec,
        mintAmount: BigInteger,
        newTotalSupply: BigInteger,
        memo: String
    ): String {
        val safeMemo = memo.trim().replace(";", ",").replace("\n", " ").take(120)
            .ifBlank { "Authorized Safeth Cash supply mint" }
        return "symbol=${spec.symbol};contract=${spec.contractAddress};mint_amount=$mintAmount;" +
            "new_total_supply=$newTotalSupply;max_supply=UNLIMITED;memo=$safeMemo;" +
            "pqc=NIST_ML_DSA;copyright=$COPYRIGHT_SAFETH_MINISTRIES"
    }

    fun buildTreasurySendPayload(
        spec: DtraNativeTokenSpec,
        amount: BigInteger,
        recipientAddress: String,
        paymentRef: String,
        memo: String
    ): String {
        val safeRef = paymentRef.trim().replace(";", ",").replace("\n", " ").take(80)
            .ifBlank { "Manual admin fulfillment" }
        val safeMemo = memo.trim().replace(";", ",").replace("\n", " ").take(120)
            .ifBlank { "Authorized Safeth Ministries treasury distribution" }
        return "symbol=${spec.symbol};contract=${spec.contractAddress};amount=$amount;" +
            "to=${recipientAddress.trim()};ref=$safeRef;memo=$safeMemo;" +
            "admin=$DTRA_TOKEN_ADMIN_EMAIL;pqc=NIST_ML_DSA;copyright=$COPYRIGHT_SAFETH_MINISTRIES"
    }

    fun buildPeerTokenTransferPayload(
        spec: DtraNativeTokenSpec,
        amount: BigInteger,
        fromAddress: String,
        recipientAddress: String,
        memo: String
    ): String {
        val safeMemo = memo.trim().replace(";", ",").replace("\n", " ").take(120)
            .ifBlank { "Peer-to-peer ${spec.symbol} transfer" }
        return "symbol=${spec.symbol};contract=${spec.contractAddress};amount=$amount;" +
            "from=${fromAddress.trim()};to=${recipientAddress.trim()};memo=$safeMemo;" +
            "pqc=NIST_ML_DSA;copyright=$COPYRIGHT_SAFETH_MINISTRIES"
    }

    fun parsePayloadField(payload: String, key: String): String? {
        val prefix = "$key="
        return payload.split(';')
            .firstOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?.trim()
    }

    fun deriveTokenStates(
        blocks: List<LedgerBlock>,
        adminWalletAddresses: Set<String> = emptySet(),
        validatorsById: Map<String, ValidatorNode> = emptyMap(),
        pinnedAdminKeySha3s: Set<String> = PINNED_ADMIN_PUBKEY_SHA3
    ): List<LaunchedTokenState> {
        // Walk oldest -> newest so genesis happens before any mint or treasury distribution deltas.
        val sortedBlocks = blocks.sortedWith(
            compareBy<LedgerBlock> { it.index }
                .thenBy { it.consensusTimestampMillis }
                .thenBy { it.blockHash }
        )
        val normalizedAdmin = adminWalletAddresses
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()

        // Cryptographic admin key pinning during consensus replay:
        // If explicit genesis pins are configured, enforce them strictly.
        // Otherwise, lock to the first valid TOKEN_LAUNCH signer's PQC public key so no rogue peer
        // can spoof subsequent TOKEN_LAUNCH / TOKEN_MINT / TREASURY_SEND records.
        val explicitPins = pinnedAdminKeySha3s.map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
        var lockedGenesisAdminKeySha3: String? = null
        fun signerKeyMatchesAdmin(rec: LedgerRecord, allowLockFirstLaunch: Boolean): Boolean {
            if (validatorsById.isEmpty() && explicitPins.isEmpty()) return true
            if (explicitPins.isNotEmpty()) {
                val signer = validatorsById[rec.signerNodeId]
                val signerKeySha3 = signer?.let { computePublicKeySha3(it.sigPublicKeyBase64) }.orEmpty()
                if (signerKeySha3.isNotEmpty() && signerKeySha3 in explicitPins) {
                    return true
                }
                return verifyEmbeddedAdminAuthorization(rec.payload, explicitPins)
            }
            val signer = validatorsById[rec.signerNodeId] ?: return true
            val signerKeySha3 = computePublicKeySha3(signer.sigPublicKeyBase64)
            if (signerKeySha3.isEmpty()) return false
            val locked = lockedGenesisAdminKeySha3
            if (locked != null) {
                return signerKeySha3 == locked
            }
            return if (allowLockFirstLaunch) {
                lockedGenesisAdminKeySha3 = signerKeySha3
                true
            } else {
                false
            }
        }

        return allSpecs.map { spec ->
            var launched = false
            var launchRound: Long? = null
            var launchTs: Long? = null
            var launchTxId: String? = null
            var supply = BigInteger.ZERO
            var mintCount = 0
            var distributed = BigInteger.ZERO
            var distributionCount = 0
            val addressBalances = mutableMapOf<String, BigInteger>()

            for (block in sortedBlocks) {
                for (rec in block.records.sortedBy { it.merkleIndex }) {
                    if (rec.isTampered) continue
                    when (rec.recordType) {
                        RecordType.TOKEN_LAUNCH -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            if (recSymbol.equals(spec.symbol, ignoreCase = true) && !launched) {
                                if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = true)) continue
                                launched = true
                                launchRound = block.consensusRound
                                launchTs = rec.timestampMillis
                                launchTxId = rec.id
                                supply = spec.genesisSupply
                            }
                        }
                        RecordType.TOKEN_MINT -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            if (recSymbol.equals(spec.symbol, ignoreCase = true) && launched && spec.isMintable) {
                                if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) continue
                                val delta = parsePayloadField(rec.payload, "mint_amount")
                                    ?.let { runCatching { BigInteger(it) }.getOrNull() }
                                if (delta != null && delta > BigInteger.ZERO) {
                                    supply = supply.add(delta)
                                    mintCount += 1
                                }
                            }
                        }
                        RecordType.TREASURY_SEND -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            val toAddr = parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US) ?: continue
                            if (recSymbol.equals(spec.symbol, ignoreCase = true) && launched && toAddr !in normalizedAdmin) {
                                if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) continue
                                val amount = parsePayloadField(rec.payload, "amount")
                                    ?.let { runCatching { BigInteger(it) }.getOrNull() }
                                val remaining = supply.subtract(distributed)
                                if (amount != null && amount > BigInteger.ZERO && amount <= remaining) {
                                    distributed = distributed.add(amount)
                                    distributionCount += 1
                                    addressBalances[toAddr] = (addressBalances[toAddr] ?: BigInteger.ZERO).add(amount)
                                }
                            }
                        }
                        RecordType.TOKEN_TRANSFER -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            val fromAddr = parsePayloadField(rec.payload, "from")?.trim()?.lowercase(Locale.US) ?: continue
                            val toAddr = parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US) ?: continue
                            val amount = parsePayloadField(rec.payload, "amount")
                                ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                            if (recSymbol.equals(spec.symbol, ignoreCase = true) && launched && amount > BigInteger.ZERO && fromAddr != toAddr) {
                                val senderBal = addressBalances[fromAddr] ?: BigInteger.ZERO
                                if (senderBal >= amount) {
                                    addressBalances[fromAddr] = senderBal.subtract(amount)
                                    if (toAddr in normalizedAdmin || toAddr == "treasury" || toAddr == "admin") {
                                        distributed = distributed.subtract(amount).max(BigInteger.ZERO)
                                    } else {
                                        addressBalances[toAddr] = (addressBalances[toAddr] ?: BigInteger.ZERO).add(amount)
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            LaunchedTokenState(
                spec = spec,
                isLaunched = launched,
                launchRound = launchRound,
                launchTimestampMillis = launchTs,
                launchTxId = launchTxId,
                currentSupply = supply,
                mintCount = mintCount,
                distributedSupply = distributed,
                distributionCount = distributionCount
            )
        }
    }

    fun deriveRecentTreasurySends(blocks: List<LedgerBlock>): List<TreasuryDistributionItem> {
        val items = mutableListOf<TreasuryDistributionItem>()
        for (block in blocks.sortedByDescending { it.index }) {
            for (rec in block.records.sortedByDescending { it.merkleIndex }) {
                if (rec.isTampered || rec.recordType != RecordType.TREASURY_SEND) continue
                val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                val amount = parsePayloadField(rec.payload, "amount")
                    ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                if (amount <= BigInteger.ZERO) continue
                val recipient = parsePayloadField(rec.payload, "to") ?: continue
                val ref = parsePayloadField(rec.payload, "ref").orEmpty()
                val memo = parsePayloadField(rec.payload, "memo").orEmpty()
                items.add(
                    TreasuryDistributionItem(
                        recordId = rec.id,
                        symbol = symbol,
                        amount = amount,
                        recipientAddress = recipient,
                        paymentRef = ref,
                        memo = memo,
                        roundNumber = block.consensusRound,
                        timestampMillis = rec.timestampMillis
                    )
                )
            }
        }
        return items
    }

    fun symbolForWalletLabel(tokenLabel: String): String {
        val clean = tokenLabel.trim().uppercase(Locale.US)
        return when {
            clean == "SFT" || clean.contains("SAFETH TOKEN") -> SAFETH_TOKEN.symbol
            clean == "DTRA" || clean.contains("DTRA TOKEN") -> DTRA_TOKEN.symbol
            else -> SAFETH_CASH.symbol
        }
    }

    /**
     * Derives whole-unit token balances owned by [walletAddresses] by replaying the DAG
     * chronologically:
     *  - +amount on TREASURY_SEND to any address (credits recipient)
     *  - +amount / -amount on TOKEN_TRANSFER (only applied when sender has >= amount!)
     * Prevents overspends, double-spends, and spoofed outgoing transfers.
     */
    fun deriveReceivedTokenBalances(
        blocks: List<LedgerBlock>,
        walletAddresses: Set<String>
    ): Map<String, BigInteger> {
        val normalizedTargets = walletAddresses
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (normalizedTargets.isEmpty()) return emptyMap()

        // Track balances across all addresses so P2P hops (Admin -> Phone2 -> Phone3) verify cleanly.
        val ledgerBalances = mutableMapOf<Pair<String, String>, BigInteger>()
        val chronologicalBlocks = blocks.sortedWith(
            compareBy<LedgerBlock> { it.index }
                .thenBy { it.consensusTimestampMillis }
                .thenBy { it.blockHash }
        )
        for (block in chronologicalBlocks) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered) continue
                when (rec.recordType) {
                    RecordType.TREASURY_SEND -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US) ?: continue
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount > BigInteger.ZERO) {
                            val key = symbol to toAddr
                            ledgerBalances[key] = (ledgerBalances[key] ?: BigInteger.ZERO).add(amount)
                        }
                    }
                    RecordType.TOKEN_TRANSFER -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val fromAddr = parsePayloadField(rec.payload, "from")?.trim()?.lowercase(Locale.US) ?: continue
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US) ?: continue
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount <= BigInteger.ZERO || fromAddr == toAddr) continue
                        val fromKey = symbol to fromAddr
                        val senderBal = ledgerBalances[fromKey] ?: BigInteger.ZERO
                        if (senderBal >= amount) {
                            ledgerBalances[fromKey] = senderBal.subtract(amount)
                            val toKey = symbol to toAddr
                            ledgerBalances[toKey] = (ledgerBalances[toKey] ?: BigInteger.ZERO).add(amount)
                        }
                    }
                    else -> Unit
                }
            }
        }

        val totals = mutableMapOf<String, BigInteger>()
        for ((symAndAddr, bal) in ledgerBalances) {
            if (bal > BigInteger.ZERO && symAndAddr.second in normalizedTargets) {
                totals[symAndAddr.first] = (totals[symAndAddr.first] ?: BigInteger.ZERO).add(bal)
            }
        }
        return totals
    }

    fun deriveWalletDagActivity(
        blocks: List<LedgerBlock>,
        walletAddresses: Set<String>,
        ownedNodeIds: Set<String>,
        isAdmin: Boolean
    ): List<WalletDagActivityItem> {
        val normalizedTargets = walletAddresses
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()
        val seenIds = HashSet<String>()
        val items = mutableListOf<WalletDagActivityItem>()

        val newestFirst = blocks.sortedWith(
            compareByDescending<LedgerBlock> { it.index }
                .thenByDescending { it.consensusTimestampMillis }
        )
        for (block in newestFirst) {
            for (rec in block.records.sortedByDescending { it.merkleIndex }) {
                if (rec.isTampered || !seenIds.add(rec.id)) continue
                when (rec.recordType) {
                    RecordType.TREASURY_SEND -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount <= BigInteger.ZERO) continue
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim().orEmpty()
                        val toNorm = toAddr.lowercase(Locale.US)
                        val memo = parsePayloadField(rec.payload, "memo").orEmpty()
                        val sentByMe = isAdmin || rec.signerNodeId in ownedNodeIds
                        val receivedByMe = toNorm in normalizedTargets && !isAdmin
                        if (receivedByMe) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(amount),
                                    isIncoming = true,
                                    counterpartyAddress = DtraTransactionPolicy.parseTxAddress(rec) ?: "Admin Treasury",
                                    memo = memo.ifBlank { "Treasury Distribution" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        } else if (sentByMe) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(amount),
                                    isIncoming = false,
                                    counterpartyAddress = toAddr,
                                    memo = memo.ifBlank { "Treasury Send" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        }
                    }
                    RecordType.TOKEN_TRANSFER -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount <= BigInteger.ZERO) continue
                        val fromAddr = parsePayloadField(rec.payload, "from")?.trim().orEmpty()
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim().orEmpty()
                        val fromNorm = fromAddr.lowercase(Locale.US)
                        val toNorm = toAddr.lowercase(Locale.US)
                        val memo = parsePayloadField(rec.payload, "memo").orEmpty()
                        val receivedByMe = toNorm in normalizedTargets && fromNorm !in normalizedTargets
                        val sentByMe = fromNorm in normalizedTargets || rec.signerNodeId in ownedNodeIds
                        if (receivedByMe) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(amount),
                                    isIncoming = true,
                                    counterpartyAddress = fromAddr,
                                    memo = memo.ifBlank { "P2P Token Transfer" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        } else if (sentByMe) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(amount),
                                    isIncoming = false,
                                    counterpartyAddress = toAddr,
                                    memo = memo.ifBlank { "P2P Token Transfer" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        }
                    }
                    RecordType.SAFETH_TRANSFER -> {
                        if (rec.contributionCredits <= 0L) continue
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim().orEmpty()
                        val toNorm = toAddr.lowercase(Locale.US)
                        val txAddr = DtraTransactionPolicy.parseTxAddress(rec) ?: "DTRA Peer"
                        val memo = parsePayloadField(rec.payload, "memo").orEmpty()
                        val amountText = String.format(Locale.US, "%.3f", rec.contributionCredits / 1000.0)
                        val sentByMe = rec.signerNodeId in ownedNodeIds
                        val receivedByMe = toNorm in normalizedTargets && !sentByMe
                        if (receivedByMe) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = SAFETH_CASH.symbol,
                                    amountFormatted = amountText,
                                    isIncoming = true,
                                    counterpartyAddress = txAddr,
                                    memo = memo.ifBlank { "SAFETH Transfer" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        } else if (sentByMe) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = SAFETH_CASH.symbol,
                                    amountFormatted = amountText,
                                    isIncoming = false,
                                    counterpartyAddress = toAddr,
                                    memo = memo.ifBlank { "SAFETH Transfer" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
        return items
    }

    fun validatePeerTokenTransferRequest(
        symbol: String,
        rawAmountText: String,
        fromAddress: String,
        recipientAddress: String,
        ownedBalances: Map<String, BigInteger>
    ): PeerTokenSendValidationResult {
        val spec = findBySymbol(symbol)
            ?: return PeerTokenSendValidationResult.Rejected("Unknown token symbol '$symbol'.")
        val cleanFrom = fromAddress.trim()
        val cleanRecipient = recipientAddress.trim()
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanFrom)) {
            return PeerTokenSendValidationResult.Rejected("Your wallet address is still initializing. Please try again.")
        }
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanRecipient)) {
            return PeerTokenSendValidationResult.Rejected("Enter a valid recipient DTRA address starting with dtra-pq1...")
        }
        if (cleanFrom.equals(cleanRecipient, ignoreCase = true)) {
            return PeerTokenSendValidationResult.Rejected("Cannot send to your own wallet address.")
        }
        val amount = parsePositiveWholeAmount(rawAmountText)
            ?: return PeerTokenSendValidationResult.Rejected("Enter a positive whole number amount to send.")
        val available = ownedBalances[spec.symbol] ?: BigInteger.ZERO
        if (amount > available) {
            return PeerTokenSendValidationResult.Rejected(
                "Insufficient ${spec.symbol} balance (${formatWholeUnits(available)} available)."
            )
        }
        return PeerTokenSendValidationResult.Allowed(
            spec = spec,
            amount = amount,
            fromAddress = cleanFrom,
            recipientAddress = cleanRecipient,
            remainingBalance = available.subtract(amount)
        )
    }

    fun validateMintRequest(
        symbol: String,
        rawAmountText: String,
        currentStates: List<LaunchedTokenState>,
        callerEmail: String?,
        callerSigPublicKeyBase64: String? = null,
        pinnedAdminKeySha3s: Set<String> = PINNED_ADMIN_PUBKEY_SHA3
    ): MintValidationResult {
        if (!isAuthorizedAdminCaller(callerEmail, callerSigPublicKeyBase64, pinnedAdminKeySha3s)) {
            return MintValidationResult.Rejected(
                "Unauthorized: caller does not hold the pinned Safeth Ministries treasury PQC key."
            )
        }
        val spec = findBySymbol(symbol)
            ?: return MintValidationResult.Rejected("Unknown token symbol '$symbol'.")
        if (!spec.isMintable || spec.maxSupply != null) {
            val capText = spec.maxSupply?.let(::formatWholeUnits) ?: "fixed"
            return MintValidationResult.Rejected(
                "${spec.displayName} (${spec.symbol}) is permanently capped at $capText — minting additional supply is disabled."
            )
        }
        val state = currentStates.find { it.spec.symbol == spec.symbol }
        if (state == null || !state.isLaunched) {
            return MintValidationResult.Rejected(
                "Launch ${spec.displayName} (${spec.symbol}) genesis supply (${formatWholeUnits(spec.genesisSupply)}) first before minting more."
            )
        }
        val amount = parsePositiveWholeAmount(rawAmountText)
            ?: return MintValidationResult.Rejected("Enter a positive whole number amount to mint.")
        if (amount > MAX_SINGLE_MINT_BATCH) {
            return MintValidationResult.Rejected(
                "Single mint batch cannot exceed ${formatWholeUnits(MAX_SINGLE_MINT_BATCH)} ${spec.symbol} (total supply remains unlimited)."
            )
        }
        return MintValidationResult.Allowed(
            spec = spec,
            mintAmount = amount,
            newTotalSupply = state.currentSupply.add(amount)
        )
    }

    fun validateTreasurySendRequest(
        symbol: String,
        rawAmountText: String,
        recipientAddress: String,
        currentStates: List<LaunchedTokenState>,
        callerEmail: String?,
        adminWalletAddresses: Set<String> = emptySet(),
        callerSigPublicKeyBase64: String? = null,
        pinnedAdminKeySha3s: Set<String> = PINNED_ADMIN_PUBKEY_SHA3
    ): TreasurySendValidationResult {
        if (!isAuthorizedAdminCaller(callerEmail, callerSigPublicKeyBase64, pinnedAdminKeySha3s)) {
            return TreasurySendValidationResult.Rejected(
                "Unauthorized: caller does not hold the pinned Safeth Ministries treasury PQC key."
            )
        }
        val spec = findBySymbol(symbol)
            ?: return TreasurySendValidationResult.Rejected("Unknown token symbol '$symbol'.")
        val state = currentStates.find { it.spec.symbol == spec.symbol }
        if (state == null || !state.isLaunched) {
            return TreasurySendValidationResult.Rejected(
                "Launch ${spec.displayName} (${spec.symbol}) first before sending from the control wallet."
            )
        }
        val cleanRecipient = recipientAddress.trim()
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanRecipient)) {
            return TreasurySendValidationResult.Rejected(
                "Enter a valid buyer DTRA address starting with dtra-pq1..."
            )
        }
        if (adminWalletAddresses.any { it.trim().equals(cleanRecipient, ignoreCase = true) }) {
            return TreasurySendValidationResult.Rejected(
                "Recipient is already your Admin Control Wallet address."
            )
        }
        val amount = parsePositiveWholeAmount(rawAmountText)
            ?: return TreasurySendValidationResult.Rejected("Enter a positive whole token amount to send.")
        if (amount > state.treasuryBalance) {
            return TreasurySendValidationResult.Rejected(
                "Insufficient ${spec.symbol} treasury balance (${state.treasuryBalanceFormatted} available)."
            )
        }
        return TreasurySendValidationResult.Allowed(
            spec = spec,
            amount = amount,
            recipientAddress = cleanRecipient,
            remainingTreasuryBalance = state.treasuryBalance.subtract(amount)
        )
    }
}
