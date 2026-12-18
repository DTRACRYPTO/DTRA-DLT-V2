package com.example.dlt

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
    val mintCount: Int
) {
    val supplyFormatted: String get() = DtraTokenRegistry.formatWholeUnits(currentSupply)
    val maxSupplyLabel: String
        get() = spec.maxSupply?.let { DtraTokenRegistry.formatWholeUnits(it) } ?: "UNLIMITED"
    val genesisFormatted: String get() = DtraTokenRegistry.formatWholeUnits(spec.genesisSupply)
}

sealed interface MintValidationResult {
    data class Allowed(
        val spec: DtraNativeTokenSpec,
        val mintAmount: BigInteger,
        val newTotalSupply: BigInteger
    ) : MintValidationResult

    data class Rejected(val reason: String) : MintValidationResult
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

    // Only this verified Google account may launch genesis tokens or mint additional Safeth Cash.
    // Server-side enforcement is also locked in firestore.rules via request.auth.token.email.
    const val DTRA_TOKEN_ADMIN_EMAIL = "JoeTattooski@gmail.com"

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

    fun parsePayloadField(payload: String, key: String): String? {
        val prefix = "$key="
        return payload.split(';')
            .firstOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?.trim()
    }

    fun deriveTokenStates(blocks: List<LedgerBlock>): List<LaunchedTokenState> {
        // Walk oldest -> newest so genesis happens before any subsequent mint deltas.
        val sortedBlocks = blocks.sortedBy { it.index }
        return allSpecs.map { spec ->
            var launched = false
            var launchRound: Long? = null
            var launchTs: Long? = null
            var launchTxId: String? = null
            var supply = BigInteger.ZERO
            var mintCount = 0

            for (block in sortedBlocks) {
                for (rec in block.records.sortedBy { it.merkleIndex }) {
                    if (rec.isTampered) continue
                    when (rec.recordType) {
                        RecordType.TOKEN_LAUNCH -> {
                            val recSymbol = parsePayloadField(rec.payload, "symbol") ?: continue
                            if (recSymbol.equals(spec.symbol, ignoreCase = true) && !launched) {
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
                                val delta = parsePayloadField(rec.payload, "mint_amount")
                                    ?.let { runCatching { BigInteger(it) }.getOrNull() }
                                if (delta != null && delta > BigInteger.ZERO) {
                                    supply = supply.add(delta)
                                    mintCount += 1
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
                mintCount = mintCount
            )
        }
    }

    fun validateMintRequest(
        symbol: String,
        rawAmountText: String,
        currentStates: List<LaunchedTokenState>,
        callerEmail: String?
    ): MintValidationResult {
        if (!isAuthorizedMinter(callerEmail)) {
            return MintValidationResult.Rejected(
                "Unauthorized: only the Safeth Ministries treasury admin may mint Safeth Cash."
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
}
