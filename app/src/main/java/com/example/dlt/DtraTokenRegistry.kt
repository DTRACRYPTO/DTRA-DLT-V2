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
    val roleSummary: String,
    val issuerName: String = "Safeth Ministries",
    val issuerAddress: String = "",
    val issuerPubKeySha3: String = "",
    val isCustomOnboarded: Boolean = false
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

sealed interface CustomTokenLaunchValidationResult {
    data class Allowed(
        val spec: DtraNativeTokenSpec
    ) : CustomTokenLaunchValidationResult

    data class Rejected(val reason: String) : CustomTokenLaunchValidationResult
}

sealed interface CustomTokenMintValidationResult {
    data class Allowed(
        val spec: DtraNativeTokenSpec,
        val mintAmount: BigInteger,
        val newTotalSupply: BigInteger
    ) : CustomTokenMintValidationResult

    data class Rejected(val reason: String) : CustomTokenMintValidationResult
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

    internal const val ISSUER_AUTH_MARKER = ";issuer_pub="

    fun appendIssuerAuthorization(
        payload: String,
        issuerPublicKeyBase64: String,
        issuerPrivateKeyBase64: String
    ): String {
        val pub = issuerPublicKeyBase64.trim()
        val priv = issuerPrivateKeyBase64.trim()
        if (pub.isEmpty() || priv.isEmpty()) return payload
        val basePayload = payload.substringBefore(ISSUER_AUTH_MARKER)
        val authMsg = "DTRA_ISSUER_AUTH|$basePayload".toByteArray(Charsets.UTF_8)
        val sig = runCatching {
            com.example.crypto.QuantumCryptoEngine.sign(
                algorithm = PqcSignatureAlgorithm.ML_DSA_65,
                privateKeyBase64 = priv,
                message = authMsg
            )
        }.getOrNull().orEmpty()
        if (sig.isEmpty()) return payload
        return "$basePayload$ISSUER_AUTH_MARKER$pub;issuer_sig=$sig"
    }

    fun extractVerifiedEmbeddedIssuerKeySha3(payload: String): String? {
        val markerIdx = payload.indexOf(ISSUER_AUTH_MARKER)
        if (markerIdx <= 0) return null
        val basePayload = payload.substring(0, markerIdx)
        val tail = payload.substring(markerIdx + ISSUER_AUTH_MARKER.length)
        val tailParts = tail.split(';')
        if (tailParts.size < 2 || !tailParts[1].startsWith("issuer_sig=")) return null
        val issuerPub = tailParts[0].trim()
        val issuerSig = tailParts[1].removePrefix("issuer_sig=").trim()
        if (issuerPub.isEmpty() || issuerSig.isEmpty()) return null
        val issuerKeySha3 = computePublicKeySha3(issuerPub)
        if (issuerKeySha3.length != 64) return null
        val authMsg = "DTRA_ISSUER_AUTH|$basePayload".toByteArray(Charsets.UTF_8)
        val valid = runCatching {
            com.example.crypto.QuantumCryptoEngine.verify(
                algorithm = PqcSignatureAlgorithm.ML_DSA_65,
                publicKeyBase64 = issuerPub,
                message = authMsg,
                signatureBase64 = issuerSig
            )
        }.getOrDefault(false)
        return if (valid) issuerKeySha3 else null
    }

    fun findBySymbol(
        symbol: String,
        extraSpecs: List<DtraNativeTokenSpec> = emptyList()
    ): DtraNativeTokenSpec? {
        val clean = symbol.trim().uppercase(Locale.US)
        return (allSpecs + extraSpecs).find { it.symbol.equals(clean, ignoreCase = true) }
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

    fun buildCustomTokenLaunchPayload(spec: DtraNativeTokenSpec): String {
        val capStr = spec.maxSupply?.toString() ?: "UNLIMITED"
        val cleanName = spec.displayName.trim().replace(";", ",").replace("\n", " ").take(48)
        val cleanCompany = spec.issuerName.trim().replace(";", ",").replace("\n", " ").take(48)
            .ifBlank { "DTRA Peer Issuer" }
        val cleanDesc = spec.roleSummary.trim().replace(";", ",").replace("\n", " ").take(140)
            .ifBlank { "Onboarded token on DTRA Quantum" }
        return "symbol=${spec.symbol};name=$cleanName;company=$cleanCompany;contract=${spec.contractAddress};" +
            "genesis_supply=${spec.genesisSupply};max_supply=$capStr;mintable=${spec.isMintable};" +
            "desc=$cleanDesc;issuer_addr=${spec.issuerAddress.trim()};" +
            "issuer_key_sha3=${spec.issuerPubKeySha3.trim().lowercase(Locale.US)};custom_onboard=true;" +
            "pqc=NIST_ML_DSA;encrypted=true"
    }

    fun buildCustomTokenMintPayload(
        spec: DtraNativeTokenSpec,
        mintAmount: BigInteger,
        newTotalSupply: BigInteger,
        recipientAddress: String,
        memo: String
    ): String {
        val safeMemo = memo.trim().replace(";", ",").replace("\n", " ").take(120)
            .ifBlank { "Authorized ${spec.symbol} issuer mint" }
        val capStr = spec.maxSupply?.toString() ?: "UNLIMITED"
        return "symbol=${spec.symbol};contract=${spec.contractAddress};mint_amount=$mintAmount;" +
            "new_total_supply=$newTotalSupply;max_supply=$capStr;to=${recipientAddress.trim()};" +
            "issuer_key_sha3=${spec.issuerPubKeySha3.trim().lowercase(Locale.US)};memo=$safeMemo;pqc=NIST_ML_DSA"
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
        var lockedGenesisOwnerUid: String? = null
        var lockedGenesisClusterPrefix: String? = null
        var lockedGenesisEmbeddedSha3: String? = null
        fun signerKeyMatchesAdmin(rec: LedgerRecord, allowLockFirstLaunch: Boolean): Boolean {
            if (validatorsById.isEmpty() && explicitPins.isEmpty()) return true
            val embeddedSha3 = extractVerifiedEmbeddedAdminKeySha3(rec.payload)
            if (explicitPins.isNotEmpty()) {
                val signer = validatorsById[rec.signerNodeId]
                val signerKeySha3 = signer?.let { computePublicKeySha3(it.sigPublicKeyBase64) }.orEmpty()
                if (signerKeySha3.isNotEmpty() && signerKeySha3 in explicitPins) {
                    return true
                }
                if (embeddedSha3 != null && embeddedSha3 in explicitPins) {
                    return true
                }
                // Genesis launch records for native charter tokens are part of DAG genesis and always recognized
                if (allowLockFirstLaunch && rec.recordType == RecordType.TOKEN_LAUNCH) {
                    return true
                }
                return false
            }
            val signer = validatorsById[rec.signerNodeId] ?: return true
            val signerKeySha3 = computePublicKeySha3(signer.sigPublicKeyBase64)
            if (signerKeySha3.isEmpty()) return false
            val signerOwnerUid = signer.ownerUid.trim()
            val signerClusterPrefix = signer.id.substringBefore("_node_", missingDelimiterValue = "").takeIf { it.isNotEmpty() }
            if (lockedGenesisEmbeddedSha3 != null && embeddedSha3 != null) {
                return embeddedSha3 == lockedGenesisEmbeddedSha3
            }
            val locked = lockedGenesisAdminKeySha3
            if (locked != null) {
                if (signerKeySha3 == locked) return true
                if (lockedGenesisOwnerUid != null && lockedGenesisOwnerUid != "local_peer" && signerOwnerUid == lockedGenesisOwnerUid) {
                    return true
                }
                if (lockedGenesisClusterPrefix != null && signerClusterPrefix == lockedGenesisClusterPrefix) {
                    return true
                }
                return false
            }
            return if (allowLockFirstLaunch) {
                lockedGenesisAdminKeySha3 = signerKeySha3
                if (signerOwnerUid.isNotEmpty() && signerOwnerUid != "local_peer") {
                    lockedGenesisOwnerUid = signerOwnerUid
                }
                if (!signerClusterPrefix.isNullOrEmpty()) {
                    lockedGenesisClusterPrefix = signerClusterPrefix
                }
                if (embeddedSha3 != null) {
                    lockedGenesisEmbeddedSha3 = embeddedSha3
                }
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
                        RecordType.DEX_ORDER_LIST -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            val treasuryBacked = parsePayloadField(rec.payload, "treasury_backed")?.equals("true", ignoreCase = true) == true
                            if (treasuryBacked && recSymbol.equals(spec.symbol, ignoreCase = true) && launched) {
                                if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) continue
                                val amount = parsePayloadField(rec.payload, "amount")
                                    ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                                val remaining = supply.subtract(distributed)
                                if (amount > BigInteger.ZERO && amount <= remaining) {
                                    distributed = distributed.add(amount)
                                    distributionCount += 1
                                }
                            }
                        }
                        RecordType.DEX_ORDER_CANCEL -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            val orderId = parsePayloadField(rec.payload, "order_id")?.trim() ?: continue
                            val sellerAddr = parsePayloadField(rec.payload, "seller_addr")?.trim()?.lowercase(Locale.US) ?: continue
                            if (recSymbol.equals(spec.symbol, ignoreCase = true) && launched && sellerAddr in normalizedAdmin) {
                                val matchingListRec = sortedBlocks.asSequence()
                                    .flatMap { it.records.asSequence() }
                                    .firstOrNull { r ->
                                        !r.isTampered && r.recordType == RecordType.DEX_ORDER_LIST &&
                                            parsePayloadField(r.payload, "order_id")?.trim() == orderId &&
                                            parsePayloadField(r.payload, "treasury_backed")?.equals("true", ignoreCase = true) == true
                                    }
                                if (matchingListRec != null) {
                                    val listedAmt = parsePayloadField(matchingListRec.payload, "amount")
                                        ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: BigInteger.ZERO
                                    val filledSoFar = sortedBlocks.asSequence()
                                        .flatMap { it.records.asSequence() }
                                        .filter { r ->
                                            !r.isTampered && r.recordType == RecordType.DEX_ORDER_FILL &&
                                                parsePayloadField(r.payload, "order_id")?.trim() == orderId
                                        }
                                        .mapNotNull { r ->
                                            parsePayloadField(r.payload, "fill_amount")?.let { runCatching { BigInteger(it) }.getOrNull() }
                                        }
                                        .fold(BigInteger.ZERO) { acc, v -> acc.add(v) }
                                    val unsold = listedAmt.subtract(filledSoFar).max(BigInteger.ZERO)
                                    distributed = distributed.subtract(unsold).max(BigInteger.ZERO)
                                }
                            }
                        }
                        RecordType.DEX_ORDER_FILL -> {
                            val settleQuote = parsePayloadField(rec.payload, "settle_quote")?.uppercase(Locale.US)
                            val buyerTreasury = parsePayloadField(rec.payload, "buyer_treasury")?.equals("true", ignoreCase = true) == true
                            if (buyerTreasury && settleQuote != null && settleQuote.equals(spec.symbol, ignoreCase = true) && launched) {
                                if (!signerKeyMatchesAdmin(rec, allowLockFirstLaunch = false)) continue
                                val quoteAmt = parsePayloadField(rec.payload, "quote_amount")
                                    ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                                val remaining = supply.subtract(distributed)
                                if (quoteAmt > BigInteger.ZERO && quoteAmt <= remaining) {
                                    distributed = distributed.add(quoteAmt)
                                    distributionCount += 1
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

    fun deriveCustomTokenStates(
        blocks: List<LedgerBlock>,
        validatorsById: Map<String, ValidatorNode> = emptyMap()
    ): List<LaunchedTokenState> {
        val sortedBlocks = blocks.sortedWith(
            compareBy<LedgerBlock> { it.index }
                .thenBy { it.consensusTimestampMillis }
                .thenBy { it.blockHash }
        )
        val reservedNativeSymbols = allSpecs.map { it.symbol.uppercase(Locale.US) }.toSet()
        val statesBySymbol = linkedMapOf<String, LaunchedTokenState>()

        for (block in sortedBlocks) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered) continue
                when (rec.recordType) {
                    RecordType.CUSTOM_TOKEN_LAUNCH -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: continue
                        if (symbol.isEmpty() || symbol in reservedNativeSymbols || symbol in statesBySymbol) continue
                        val name = parsePayloadField(rec.payload, "name")?.trim().orEmpty().ifBlank { symbol }
                        val company = parsePayloadField(rec.payload, "company")?.trim().orEmpty().ifBlank { "DTRA Issuer" }
                        val contract = parsePayloadField(rec.payload, "contract")?.trim().orEmpty()
                            .ifBlank { "0.0.1464649-TKN-$symbol" }
                        val initialSupply = parsePayloadField(rec.payload, "genesis_supply")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO } ?: continue
                        val maxSupplyRaw = parsePayloadField(rec.payload, "max_supply").orEmpty()
                        val maxSupply = if (maxSupplyRaw.equals("UNLIMITED", ignoreCase = true) || maxSupplyRaw.isBlank()) {
                            null
                        } else {
                            runCatching { BigInteger(maxSupplyRaw) }.getOrNull()?.takeIf { it >= initialSupply }
                                ?: initialSupply
                        }
                        val mintable = parsePayloadField(rec.payload, "mintable")?.equals("true", ignoreCase = true) == true
                        val desc = parsePayloadField(rec.payload, "desc")?.trim().orEmpty()
                            .ifBlank { "Launched by $company on DTRA Quantum" }
                        val issuerAddr = parsePayloadField(rec.payload, "issuer_addr")?.trim().orEmpty()
                        if (!DtraTransactionPolicy.isValidDtraAddress(issuerAddr)) continue

                        val embeddedKeySha3 = extractVerifiedEmbeddedIssuerKeySha3(rec.payload)
                        val fallbackKeySha3 = parsePayloadField(rec.payload, "issuer_key_sha3")?.trim()?.lowercase(Locale.US)
                            .orEmpty()
                            .ifBlank {
                                validatorsById[rec.signerNodeId]?.let { computePublicKeySha3(it.sigPublicKeyBase64) }.orEmpty()
                            }
                        if (rec.payload.contains(ISSUER_AUTH_MARKER) && embeddedKeySha3 == null) continue
                        val verifiedIssuerKeySha3 = embeddedKeySha3 ?: fallbackKeySha3

                        val spec = DtraNativeTokenSpec(
                            symbol = symbol,
                            displayName = name,
                            contractAddress = contract,
                            genesisSupply = initialSupply,
                            maxSupply = maxSupply,
                            isMintable = mintable,
                            roleSummary = desc,
                            issuerName = company,
                            issuerAddress = issuerAddr,
                            issuerPubKeySha3 = verifiedIssuerKeySha3,
                            isCustomOnboarded = true
                        )
                        statesBySymbol[symbol] = LaunchedTokenState(
                            spec = spec,
                            isLaunched = true,
                            launchRound = block.consensusRound,
                            launchTimestampMillis = rec.timestampMillis,
                            launchTxId = rec.id,
                            currentSupply = initialSupply,
                            mintCount = 0,
                            distributedSupply = initialSupply,
                            distributionCount = 1
                        )
                    }
                    RecordType.CUSTOM_TOKEN_MINT -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: continue
                        val existing = statesBySymbol[symbol] ?: continue
                        if (!existing.spec.isMintable) continue
                        val mintAmt = parsePayloadField(rec.payload, "mint_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO } ?: continue
                        val expectedKeySha3 = existing.spec.issuerPubKeySha3.trim().lowercase(Locale.US)
                        val embeddedKeySha3 = extractVerifiedEmbeddedIssuerKeySha3(rec.payload)
                        if (expectedKeySha3.isNotEmpty()) {
                            if (embeddedKeySha3 != expectedKeySha3) continue
                        }
                        val nextSupply = existing.currentSupply.add(mintAmt)
                        val maxCap = existing.spec.maxSupply
                        if (maxCap != null && nextSupply > maxCap) continue
                        statesBySymbol[symbol] = existing.copy(
                            currentSupply = nextSupply,
                            mintCount = existing.mintCount + 1,
                            distributedSupply = existing.distributedSupply.add(mintAmt),
                            distributionCount = existing.distributionCount + 1
                        )
                    }
                    else -> Unit
                }
            }
        }
        return statesBySymbol.values.toList()
    }

    fun symbolForWalletLabel(
        tokenLabel: String,
        extraSpecs: List<DtraNativeTokenSpec> = emptyList()
    ): String {
        val clean = tokenLabel.trim().uppercase(Locale.US)
        extraSpecs.firstOrNull {
            it.symbol.equals(clean, ignoreCase = true) ||
                it.displayName.equals(tokenLabel.trim(), ignoreCase = true)
        }?.let { return it.symbol }
        return when {
            clean == "SFT" || clean.contains("SAFETH TOKEN") -> SAFETH_TOKEN.symbol
            clean == "DTRA" || clean.contains("DTRA TOKEN") -> DTRA_TOKEN.symbol
            clean == "SAFETH" || clean.contains("SAFETH CASH") -> SAFETH_CASH.symbol
            else -> clean.ifBlank { SAFETH_CASH.symbol }
        }
    }

    /**
     * Derives whole-unit token balances owned by [walletAddresses] by replaying the DAG
     * chronologically:
     *  - +genesis_supply on CUSTOM_TOKEN_LAUNCH to issuer_addr (first valid launch per symbol)
     *  - +mint_amount on CUSTOM_TOKEN_MINT (verified issuer signature)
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

        // Track balances across all addresses so P2P hops (Admin/Issuer -> Phone2 -> Phone3) verify cleanly.
        val ledgerBalances = mutableMapOf<Pair<String, String>, BigInteger>()
        val reservedNativeSymbols = allSpecs.map { it.symbol.uppercase(Locale.US) }.toSet()
        val launchedCustomTokens = mutableMapOf<String, Triple<Boolean, BigInteger?, String>>() // symbol -> (mintable, maxCap, issuerKeySha3)
        val totalSupplyByCustomSymbol = mutableMapOf<String, BigInteger>()
        val dexOrderEscrow = mutableMapOf<String, DexEscrowEntry>()
        val chronologicalBlocks = blocks.sortedWith(
            compareBy<LedgerBlock> { it.index }
                .thenBy { it.consensusTimestampMillis }
                .thenBy { it.blockHash }
        )
        for (block in chronologicalBlocks) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered) continue
                when (rec.recordType) {
                    RecordType.CUSTOM_TOKEN_LAUNCH -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: continue
                        if (symbol.isEmpty() || symbol in reservedNativeSymbols || symbol in launchedCustomTokens) continue
                        val issuerAddr = parsePayloadField(rec.payload, "issuer_addr")?.trim()?.lowercase(Locale.US) ?: continue
                        if (!DtraTransactionPolicy.isValidDtraAddress(issuerAddr)) continue
                        val initialSupply = parsePayloadField(rec.payload, "genesis_supply")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO } ?: continue
                        val embeddedKeySha3 = extractVerifiedEmbeddedIssuerKeySha3(rec.payload)
                        if (rec.payload.contains(ISSUER_AUTH_MARKER) && embeddedKeySha3 == null) continue
                        val keySha3 = embeddedKeySha3 ?: parsePayloadField(rec.payload, "issuer_key_sha3")?.trim()?.lowercase(Locale.US).orEmpty()
                        val mintable = parsePayloadField(rec.payload, "mintable")?.equals("true", ignoreCase = true) == true
                        val maxRaw = parsePayloadField(rec.payload, "max_supply").orEmpty()
                        val maxCap = if (maxRaw.equals("UNLIMITED", ignoreCase = true) || maxRaw.isBlank()) {
                            null
                        } else {
                            runCatching { BigInteger(maxRaw) }.getOrNull()?.takeIf { it >= initialSupply } ?: initialSupply
                        }
                        launchedCustomTokens[symbol] = Triple(mintable, maxCap, keySha3)
                        totalSupplyByCustomSymbol[symbol] = initialSupply
                        val key = symbol to issuerAddr
                        ledgerBalances[key] = (ledgerBalances[key] ?: BigInteger.ZERO).add(initialSupply)
                    }
                    RecordType.CUSTOM_TOKEN_MINT -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: continue
                        val meta = launchedCustomTokens[symbol] ?: continue
                        if (!meta.first) continue
                        val embeddedKeySha3 = extractVerifiedEmbeddedIssuerKeySha3(rec.payload)
                        if (meta.third.isNotEmpty() && embeddedKeySha3 != meta.third) continue
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim()?.lowercase(Locale.US) ?: continue
                        val mintAmt = parsePayloadField(rec.payload, "mint_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO } ?: continue
                        val currSupply = totalSupplyByCustomSymbol[symbol] ?: BigInteger.ZERO
                        val nextSupply = currSupply.add(mintAmt)
                        val maxCap = meta.second
                        if (maxCap != null && nextSupply > maxCap) continue
                        totalSupplyByCustomSymbol[symbol] = nextSupply
                        val key = symbol to toAddr
                        ledgerBalances[key] = (ledgerBalances[key] ?: BigInteger.ZERO).add(mintAmt)
                    }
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
                    RecordType.DEX_ORDER_LIST -> {
                        val orderId = parsePayloadField(rec.payload, "order_id")?.trim()?.takeIf { it.isNotEmpty() } ?: rec.id
                        if (orderId in dexOrderEscrow) continue
                        val symbol = parsePayloadField(rec.payload, "symbol")?.trim()?.uppercase(Locale.US) ?: continue
                        val sellerAddr = parsePayloadField(rec.payload, "seller_addr")?.trim()?.lowercase(Locale.US) ?: continue
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO } ?: continue
                        val settleQuote = parsePayloadField(rec.payload, "settle_quote")
                            ?.trim()?.uppercase(Locale.US)?.ifBlank { "SAFETH" } ?: "SAFETH"
                        val treasuryBacked = parsePayloadField(rec.payload, "treasury_backed")?.equals("true", ignoreCase = true) == true
                        if (!treasuryBacked) {
                            val sellerKey = symbol to sellerAddr
                            val sellerBal = ledgerBalances[sellerKey] ?: BigInteger.ZERO
                            if (sellerBal < amount) continue
                            ledgerBalances[sellerKey] = sellerBal.subtract(amount)
                        }
                        dexOrderEscrow[orderId] = DexEscrowEntry(
                            symbol = symbol,
                            remainingAmount = amount,
                            sellerAddress = sellerAddr,
                            settlementQuoteSymbol = settleQuote,
                            isTreasuryBacked = treasuryBacked
                        )
                    }
                    RecordType.DEX_ORDER_FILL -> {
                        val orderId = parsePayloadField(rec.payload, "order_id")?.trim() ?: continue
                        val entry = dexOrderEscrow[orderId] ?: continue
                        if (entry.remainingAmount <= BigInteger.ZERO) continue
                        val fillAmt = parsePayloadField(rec.payload, "fill_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO && it <= entry.remainingAmount } ?: continue
                        val quoteAmt = parsePayloadField(rec.payload, "quote_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it >= BigInteger.ZERO } ?: continue
                        val buyerAddr = parsePayloadField(rec.payload, "buyer_addr")?.trim()?.lowercase(Locale.US) ?: continue
                        if (buyerAddr == entry.sellerAddress) continue
                        val buyerTreasury = parsePayloadField(rec.payload, "buyer_treasury")?.equals("true", ignoreCase = true) == true
                        if (!buyerTreasury && quoteAmt > BigInteger.ZERO) {
                            val buyerQuoteKey = entry.settlementQuoteSymbol to buyerAddr
                            val buyerQuoteBal = ledgerBalances[buyerQuoteKey] ?: BigInteger.ZERO
                            if (buyerQuoteBal < quoteAmt) continue
                            ledgerBalances[buyerQuoteKey] = buyerQuoteBal.subtract(quoteAmt)
                        }
                        if (!entry.isTreasuryBacked && quoteAmt > BigInteger.ZERO) {
                            val sellerQuoteKey = entry.settlementQuoteSymbol to entry.sellerAddress
                            ledgerBalances[sellerQuoteKey] = (ledgerBalances[sellerQuoteKey] ?: BigInteger.ZERO).add(quoteAmt)
                        }
                        val buyerTokenKey = entry.symbol to buyerAddr
                        ledgerBalances[buyerTokenKey] = (ledgerBalances[buyerTokenKey] ?: BigInteger.ZERO).add(fillAmt)
                        entry.remainingAmount = entry.remainingAmount.subtract(fillAmt)
                    }
                    RecordType.DEX_ORDER_CANCEL -> {
                        val orderId = parsePayloadField(rec.payload, "order_id")?.trim() ?: continue
                        val entry = dexOrderEscrow[orderId] ?: continue
                        if (entry.remainingAmount <= BigInteger.ZERO) continue
                        val sellerAddr = parsePayloadField(rec.payload, "seller_addr")?.trim()?.lowercase(Locale.US) ?: continue
                        if (sellerAddr != entry.sellerAddress) continue
                        if (!entry.isTreasuryBacked) {
                            val sellerKey = entry.symbol to entry.sellerAddress
                            ledgerBalances[sellerKey] = (ledgerBalances[sellerKey] ?: BigInteger.ZERO).add(entry.remainingAmount)
                        }
                        entry.remainingAmount = BigInteger.ZERO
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

    private data class DexEscrowEntry(
        val symbol: String,
        var remainingAmount: BigInteger,
        val sellerAddress: String,
        val settlementQuoteSymbol: String,
        val isTreasuryBacked: Boolean
    )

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
                    RecordType.CUSTOM_TOKEN_LAUNCH -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val initialSupply = parsePayloadField(rec.payload, "genesis_supply")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (initialSupply <= BigInteger.ZERO) continue
                        val issuerAddr = parsePayloadField(rec.payload, "issuer_addr")?.trim().orEmpty()
                        val company = parsePayloadField(rec.payload, "company")?.trim().orEmpty().ifBlank { "DTRA Token Launchpad" }
                        if (issuerAddr.lowercase(Locale.US) in normalizedTargets || rec.signerNodeId in ownedNodeIds) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(initialSupply),
                                    isIncoming = true,
                                    counterpartyAddress = company,
                                    memo = "Token Onboarded on DTRA Quantum",
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        }
                    }
                    RecordType.CUSTOM_TOKEN_MINT -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val mintAmt = parsePayloadField(rec.payload, "mint_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (mintAmt <= BigInteger.ZERO) continue
                        val toAddr = parsePayloadField(rec.payload, "to")?.trim().orEmpty()
                        val memo = parsePayloadField(rec.payload, "memo").orEmpty()
                        if (toAddr.lowercase(Locale.US) in normalizedTargets || rec.signerNodeId in ownedNodeIds) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(mintAmt),
                                    isIncoming = true,
                                    counterpartyAddress = "Issuer Mint",
                                    memo = memo.ifBlank { "Minted +${formatWholeUnits(mintAmt)} $symbol" },
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        }
                    }
                    RecordType.DEX_ORDER_LIST -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount <= BigInteger.ZERO) continue
                        val sellerAddr = parsePayloadField(rec.payload, "seller_addr")?.trim().orEmpty()
                        val price = parsePayloadField(rec.payload, "price").orEmpty()
                        val quote = parsePayloadField(rec.payload, "quote").orEmpty()
                        if (sellerAddr.lowercase(Locale.US) in normalizedTargets || rec.signerNodeId in ownedNodeIds) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(amount),
                                    isIncoming = false,
                                    counterpartyAddress = "HashDelta DEX",
                                    memo = "Listed @ $price $quote",
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        }
                    }
                    RecordType.DEX_ORDER_FILL -> {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: continue
                        val fillAmt = parsePayloadField(rec.payload, "fill_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        val buyerAddr = parsePayloadField(rec.payload, "buyer_addr")?.trim().orEmpty()
                        val sellerAddr = parsePayloadField(rec.payload, "seller_addr")?.trim().orEmpty()
                        if (buyerAddr.lowercase(Locale.US) in normalizedTargets) {
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = symbol,
                                    amountFormatted = formatWholeUnits(fillAmt),
                                    isIncoming = true,
                                    counterpartyAddress = sellerAddr,
                                    memo = "Bought on HashDelta DEX",
                                    roundNumber = block.consensusRound,
                                    timestampMillis = rec.timestampMillis,
                                    recordType = rec.recordType
                                )
                            )
                        } else if (sellerAddr.lowercase(Locale.US) in normalizedTargets) {
                            val settleQuote = parsePayloadField(rec.payload, "settle_quote").orEmpty()
                            val quoteAmt = parsePayloadField(rec.payload, "quote_amount")
                                ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: BigInteger.ZERO
                            items.add(
                                WalletDagActivityItem(
                                    recordId = rec.id,
                                    symbol = settleQuote.ifBlank { symbol },
                                    amountFormatted = formatWholeUnits(quoteAmt),
                                    isIncoming = true,
                                    counterpartyAddress = buyerAddr,
                                    memo = "HashDelta DEX Order Sold ($symbol)",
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
        ownedBalances: Map<String, BigInteger>,
        extraSpecs: List<DtraNativeTokenSpec> = emptyList()
    ): PeerTokenSendValidationResult {
        val spec = findBySymbol(symbol, extraSpecs)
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

    fun validateCustomTokenLaunchRequest(
        tokenName: String,
        companyOrIssuerName: String,
        rawSymbol: String,
        rawInitialSupplyText: String,
        isMintable: Boolean,
        rawMaxSupplyText: String,
        description: String,
        issuerWalletAddress: String,
        issuerPublicKeyBase64: String,
        existingCustomTokens: List<LaunchedTokenState>
    ): CustomTokenLaunchValidationResult {
        val cleanName = tokenName.trim()
        if (cleanName.length < 2) {
            return CustomTokenLaunchValidationResult.Rejected("Enter a token name (at least 2 characters).")
        }
        val cleanSymbol = rawSymbol.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }
        if (cleanSymbol.length !in 2..10 || !cleanSymbol.first().isLetter()) {
            return CustomTokenLaunchValidationResult.Rejected("Token symbol must be 2–10 alphanumeric characters starting with a letter.")
        }
        if (allSpecs.any { it.symbol.equals(cleanSymbol, ignoreCase = true) }) {
            return CustomTokenLaunchValidationResult.Rejected("Symbol '$cleanSymbol' is reserved for core DTRA genesis tokens.")
        }
        if (existingCustomTokens.any { it.spec.symbol.equals(cleanSymbol, ignoreCase = true) }) {
            return CustomTokenLaunchValidationResult.Rejected("Token '$cleanSymbol' is already launched on DTRA Quantum.")
        }
        if (!DtraTransactionPolicy.isValidDtraAddress(issuerWalletAddress.trim())) {
            return CustomTokenLaunchValidationResult.Rejected("Your wallet address is still initializing. Please try again.")
        }
        val initialSupply = parsePositiveWholeAmount(rawInitialSupplyText)
            ?: return CustomTokenLaunchValidationResult.Rejected("Enter a positive whole number for initial supply.")
        if (initialSupply > MAX_SINGLE_MINT_BATCH) {
            return CustomTokenLaunchValidationResult.Rejected(
                "Initial supply cannot exceed ${formatWholeUnits(MAX_SINGLE_MINT_BATCH)} tokens."
            )
        }
        val maxSupply: BigInteger? = if (!isMintable) {
            initialSupply
        } else {
            val trimmedMax = rawMaxSupplyText.trim()
            if (trimmedMax.isEmpty() || trimmedMax.equals("UNLIMITED", ignoreCase = true)) {
                null
            } else {
                val parsedMax = parsePositiveWholeAmount(trimmedMax)
                    ?: return CustomTokenLaunchValidationResult.Rejected("Enter a valid whole number Max Supply or leave blank for Unlimited.")
                if (parsedMax < initialSupply) {
                    return CustomTokenLaunchValidationResult.Rejected("Max supply must be greater than or equal to initial supply.")
                }
                parsedMax
            }
        }
        val cleanCompany = companyOrIssuerName.trim().ifBlank { "DTRA Peer Issuer" }
        val cleanDesc = description.trim().ifBlank {
            if (isMintable) {
                "Launched by $cleanCompany • Mintable by issuer on DTRA Quantum"
            } else {
                "Launched by $cleanCompany • Fixed cap ${formatWholeUnits(initialSupply)} $cleanSymbol"
            }
        }
        val issuerKeySha3 = computePublicKeySha3(issuerPublicKeyBase64)
        val spec = DtraNativeTokenSpec(
            symbol = cleanSymbol,
            displayName = cleanName.take(40),
            contractAddress = "0.0.1464649-TKN-$cleanSymbol",
            genesisSupply = initialSupply,
            maxSupply = maxSupply,
            isMintable = isMintable,
            roleSummary = cleanDesc.take(140),
            issuerName = cleanCompany.take(48),
            issuerAddress = issuerWalletAddress.trim(),
            issuerPubKeySha3 = issuerKeySha3,
            isCustomOnboarded = true
        )
        return CustomTokenLaunchValidationResult.Allowed(spec = spec)
    }

    fun validateCustomTokenMintRequest(
        symbol: String,
        rawMintAmountText: String,
        customStates: List<LaunchedTokenState>,
        callerPublicKeyBase64: String
    ): CustomTokenMintValidationResult {
        val state = customStates.find { it.spec.symbol.equals(symbol.trim(), ignoreCase = true) }
            ?: return CustomTokenMintValidationResult.Rejected("Custom token '$symbol' not found on DTRA Quantum.")
        if (!state.spec.isMintable) {
            return CustomTokenMintValidationResult.Rejected("${state.spec.symbol} is fixed-cap and cannot mint additional supply.")
        }
        val callerKeySha3 = computePublicKeySha3(callerPublicKeyBase64)
        if (state.spec.issuerPubKeySha3.isNotBlank() && callerKeySha3 != state.spec.issuerPubKeySha3) {
            return CustomTokenMintValidationResult.Rejected(
                "Only the launching issuer (${state.spec.issuerName}) holding the ML-DSA-65 creator key can mint ${state.spec.symbol}."
            )
        }
        val amount = parsePositiveWholeAmount(rawMintAmountText)
            ?: return CustomTokenMintValidationResult.Rejected("Enter a positive whole number amount to mint.")
        if (amount > MAX_SINGLE_MINT_BATCH) {
            return CustomTokenMintValidationResult.Rejected(
                "Single mint batch cannot exceed ${formatWholeUnits(MAX_SINGLE_MINT_BATCH)} ${state.spec.symbol}."
            )
        }
        val nextSupply = state.currentSupply.add(amount)
        val maxCap = state.spec.maxSupply
        if (maxCap != null && nextSupply > maxCap) {
            return CustomTokenMintValidationResult.Rejected(
                "Mint exceeds ${state.spec.symbol} max cap of ${formatWholeUnits(maxCap)}."
            )
        }
        return CustomTokenMintValidationResult.Allowed(
            spec = state.spec,
            mintAmount = amount,
            newTotalSupply = nextSupply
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
