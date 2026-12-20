package com.example.dlt

import java.math.BigInteger
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToLong

enum class DtraDemandRegime(val label: String) {
    BALANCED("Balanced Baseline"),
    ACCUMULATION("Rising Demand"),
    HIGH_DEMAND("High Demand"),
    SUPPLY_SURPLUS("Treasury Supply Surplus")
}

data class TokenOracleQuote(
    val symbol: String,
    val displayName: String,
    val usdPrice: Double,
    val baseUsdPrice: Double,
    val isDynamic: Boolean,
    val statusNote: String,
    val circulatingSupply: BigInteger = BigInteger.ZERO,
    val totalSupply: BigInteger = BigInteger.ZERO,
    val deltaPercent: Double = 0.0
) {
    val formattedUsdPrice: String
        get() = DtraPriceOracle.formatTokenUsd(usdPrice)

    val formattedDeltaPercent: String
        get() = when {
            !isDynamic -> "PEGGED"
            deltaPercent > 0.005 -> String.format(Locale.US, "+%.2f%%", deltaPercent)
            deltaPercent < -0.005 -> String.format(Locale.US, "%.2f%%", deltaPercent)
            else -> "0.00%"
        }
}

data class DtraPriceOracleState(
    val safethCashUsd: Double = DtraPriceOracle.SAFETH_CASH_PEG_USD,
    val safethTokenUsd: Double = DtraPriceOracle.SAFETH_TOKEN_PEG_USD,
    val dtraTokenUsd: Double = DtraPriceOracle.DTRA_BASE_USD,
    val dtraBaseUsd: Double = DtraPriceOracle.DTRA_BASE_USD,
    val dtraDeltaPercent: Double = 0.0,
    val dtraCirculatingSupply: BigInteger = BigInteger.ZERO,
    val dtraTotalSupply: BigInteger = DtraTokenRegistry.DTRA_TOKEN.genesisSupply,
    val dtraTreasuryRemaining: BigInteger = DtraTokenRegistry.DTRA_TOKEN.genesisSupply,
    val dtraTreasurySendVolume: BigInteger = BigInteger.ZERO,
    val dtraPeerTransferVolume: BigInteger = BigInteger.ZERO,
    val dtraReturnSupplyVolume: BigInteger = BigInteger.ZERO,
    val activeUserMarketDemandCount: Int = 0,
    val demandRegime: DtraDemandRegime = DtraDemandRegime.BALANCED,
    val quotes: List<TokenOracleQuote> = emptyList(),
    val safethUpdatedAtMs: Long = 0L,
    val safethNextUpdateAtMs: Long = 0L,
    val sftUpdatedAtMs: Long = 0L,
    val sftNextUpdateAtMs: Long = 0L,
    val dtraUpdatedAtMs: Long = 0L,
    val dtraNextUpdateAtMs: Long = 0L
) {
    fun usdPriceForSymbol(symbol: String): Double = when (symbol.trim().uppercase(Locale.US)) {
        DtraTokenRegistry.SAFETH_CASH.symbol -> safethCashUsd
        DtraTokenRegistry.SAFETH_TOKEN.symbol -> safethTokenUsd
        DtraTokenRegistry.DTRA_TOKEN.symbol -> dtraTokenUsd
        else -> safethCashUsd
    }

    fun usdPriceFor(token: PurchasableToken): Double = when (token) {
        PurchasableToken.SAFETH_CASH -> safethCashUsd
        PurchasableToken.SAFETH_TOKEN -> safethTokenUsd
        PurchasableToken.DTRA_TOKEN -> dtraTokenUsd
    }

    fun quoteForSymbol(symbol: String): TokenOracleQuote? =
        quotes.find { it.symbol.equals(symbol.trim(), ignoreCase = true) }

    fun safethMicroToUsd(microSafeth: Long): Double =
        (microSafeth / 1000.0) * safethCashUsd

    fun formatSafethMicroAsUsd(microSafeth: Long): String =
        DtraPriceOracle.formatUsdTotal(safethMicroToUsd(microSafeth))
}

/**
 * Deterministic real-time DTRA Price Oracle derived from live shared DAG consensus state:
 *  - Safeth Cash (SAFETH): $0.10 USD (10¢ pegged utility cash)
 *  - Safeth Token (SFT): $1.00 USD fixed
 *  - DTRA Token (DTRA): Starts at $10.00 USD and fluctuates continuously based on
 *    supply & demand across treasury distributions, peer transfers, treasury returns,
 *    and active marketplace/escrow demand.
 */
object DtraPriceOracle {

    const val SAFETH_CASH_PEG_USD = 0.10
    const val SAFETH_TOKEN_PEG_USD = 1.00
    const val DTRA_BASE_USD = 10.00
    const val DTRA_MIN_USD = 1.00
    const val DTRA_MAX_USD = 100.00

    /** Safeth Cash and Safeth Token update at most once per 24 hours (86,400,000 ms). */
    const val SAFETH_CASH_UPDATE_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L
    const val SAFETH_TOKEN_UPDATE_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    /** DTRA Token updates at most once every 2 hours (7,200,000 ms). */
    const val DTRA_TOKEN_UPDATE_INTERVAL_MS: Long = 2L * 60L * 60L * 1000L

    /**
     * Enforces per-token update rate limits:
     * - SAFETH (Safeth Cash): max 1 update per 24 hours
     * - SFT (Safeth Token): max 1 update per 24 hours
     * - DTRA (DTRA Token): max 1 update every 2 hours
     */
    fun applyUpdateCadence(
        previous: DtraPriceOracleState?,
        candidate: DtraPriceOracleState,
        nowMs: Long = System.currentTimeMillis()
    ): DtraPriceOracleState {
        if (previous == null || (previous.safethUpdatedAtMs <= 0L && previous.sftUpdatedAtMs <= 0L && previous.dtraUpdatedAtMs <= 0L)) {
            return candidate.copy(
                safethUpdatedAtMs = nowMs,
                safethNextUpdateAtMs = nowMs + SAFETH_CASH_UPDATE_INTERVAL_MS,
                sftUpdatedAtMs = nowMs,
                sftNextUpdateAtMs = nowMs + SAFETH_TOKEN_UPDATE_INTERVAL_MS,
                dtraUpdatedAtMs = nowMs,
                dtraNextUpdateAtMs = nowMs + DTRA_TOKEN_UPDATE_INTERVAL_MS
            )
        }

        val canUpdateSafeth = previous.safethUpdatedAtMs <= 0L || (nowMs - previous.safethUpdatedAtMs) >= SAFETH_CASH_UPDATE_INTERVAL_MS
        val canUpdateSft = previous.sftUpdatedAtMs <= 0L || (nowMs - previous.sftUpdatedAtMs) >= SAFETH_TOKEN_UPDATE_INTERVAL_MS
        val canUpdateDtra = previous.dtraUpdatedAtMs <= 0L || (nowMs - previous.dtraUpdatedAtMs) >= DTRA_TOKEN_UPDATE_INTERVAL_MS

        val safethUpdatedAt = if (canUpdateSafeth) nowMs else previous.safethUpdatedAtMs
        val safethNextAt = if (canUpdateSafeth) nowMs + SAFETH_CASH_UPDATE_INTERVAL_MS else previous.safethNextUpdateAtMs.coerceAtLeast(safethUpdatedAt + SAFETH_CASH_UPDATE_INTERVAL_MS)
        val sftUpdatedAt = if (canUpdateSft) nowMs else previous.sftUpdatedAtMs
        val sftNextAt = if (canUpdateSft) nowMs + SAFETH_TOKEN_UPDATE_INTERVAL_MS else previous.sftNextUpdateAtMs.coerceAtLeast(sftUpdatedAt + SAFETH_TOKEN_UPDATE_INTERVAL_MS)
        val dtraUpdatedAt = if (canUpdateDtra) nowMs else previous.dtraUpdatedAtMs
        val dtraNextAt = if (canUpdateDtra) nowMs + DTRA_TOKEN_UPDATE_INTERVAL_MS else previous.dtraNextUpdateAtMs.coerceAtLeast(dtraUpdatedAt + DTRA_TOKEN_UPDATE_INTERVAL_MS)

        val resolvedSafethQuote = if (canUpdateSafeth) {
            candidate.quoteForSymbol(DtraTokenRegistry.SAFETH_CASH.symbol)
        } else {
            previous.quoteForSymbol(DtraTokenRegistry.SAFETH_CASH.symbol)
        }
        val resolvedSftQuote = if (canUpdateSft) {
            candidate.quoteForSymbol(DtraTokenRegistry.SAFETH_TOKEN.symbol)
        } else {
            previous.quoteForSymbol(DtraTokenRegistry.SAFETH_TOKEN.symbol)
        }
        val resolvedDtraQuote = if (canUpdateDtra) {
            candidate.quoteForSymbol(DtraTokenRegistry.DTRA_TOKEN.symbol)
        } else {
            previous.quoteForSymbol(DtraTokenRegistry.DTRA_TOKEN.symbol)
        }
        val resolvedQuotes = listOfNotNull(resolvedSafethQuote, resolvedSftQuote, resolvedDtraQuote)
            .ifEmpty { candidate.quotes.ifEmpty { previous.quotes } }

        return DtraPriceOracleState(
            safethCashUsd = if (canUpdateSafeth) candidate.safethCashUsd else previous.safethCashUsd,
            safethTokenUsd = if (canUpdateSft) candidate.safethTokenUsd else previous.safethTokenUsd,
            dtraTokenUsd = if (canUpdateDtra) candidate.dtraTokenUsd else previous.dtraTokenUsd,
            dtraBaseUsd = if (canUpdateDtra) candidate.dtraBaseUsd else previous.dtraBaseUsd,
            dtraDeltaPercent = if (canUpdateDtra) candidate.dtraDeltaPercent else previous.dtraDeltaPercent,
            dtraCirculatingSupply = if (canUpdateDtra) candidate.dtraCirculatingSupply else previous.dtraCirculatingSupply,
            dtraTotalSupply = if (canUpdateDtra) candidate.dtraTotalSupply else previous.dtraTotalSupply,
            dtraTreasuryRemaining = if (canUpdateDtra) candidate.dtraTreasuryRemaining else previous.dtraTreasuryRemaining,
            dtraTreasurySendVolume = if (canUpdateDtra) candidate.dtraTreasurySendVolume else previous.dtraTreasurySendVolume,
            dtraPeerTransferVolume = if (canUpdateDtra) candidate.dtraPeerTransferVolume else previous.dtraPeerTransferVolume,
            dtraReturnSupplyVolume = if (canUpdateDtra) candidate.dtraReturnSupplyVolume else previous.dtraReturnSupplyVolume,
            activeUserMarketDemandCount = if (canUpdateDtra) candidate.activeUserMarketDemandCount else previous.activeUserMarketDemandCount,
            demandRegime = if (canUpdateDtra) candidate.demandRegime else previous.demandRegime,
            quotes = resolvedQuotes,
            safethUpdatedAtMs = safethUpdatedAt,
            safethNextUpdateAtMs = safethNextAt,
            sftUpdatedAtMs = sftUpdatedAt,
            sftNextUpdateAtMs = sftNextAt,
            dtraUpdatedAtMs = dtraUpdatedAt,
            dtraNextUpdateAtMs = dtraNextAt
        )
    }

    fun compute(
        tokenStates: List<LaunchedTokenState>,
        blocks: List<LedgerBlock>,
        marketplaceItems: List<MarketplaceItem> = emptyList(),
        escrows: List<EscrowTransaction> = emptyList(),
        adminWalletAddresses: Set<String> = emptySet()
    ): DtraPriceOracleState {
        val normalizedAdmin = adminWalletAddresses
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()

        val dtraState = tokenStates.find {
            it.spec.symbol.equals(DtraTokenRegistry.DTRA_TOKEN.symbol, ignoreCase = true)
        }
        val dtraCap = DtraTokenRegistry.DTRA_TOKEN.genesisSupply
        val dtraTotal = dtraState?.currentSupply?.takeIf { it > BigInteger.ZERO } ?: dtraCap
        val dtraCirculating = dtraState?.distributedSupply?.max(BigInteger.ZERO) ?: BigInteger.ZERO
        val dtraTreasuryRemaining = dtraTotal.subtract(dtraCirculating).max(BigInteger.ZERO)

        var dtraTreasurySends = BigInteger.ZERO
        var dtraPeerTransfers = BigInteger.ZERO
        var dtraTreasuryReturns = BigInteger.ZERO

        for (block in blocks) {
            for (rec in block.records) {
                if (rec.isTampered) continue
                when (rec.recordType) {
                    RecordType.TREASURY_SEND -> {
                        val symbol = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")
                            ?.uppercase(Locale.US) ?: continue
                        if (symbol != DtraTokenRegistry.DTRA_TOKEN.symbol) continue
                        val toAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "to")
                            ?.trim()?.lowercase(Locale.US) ?: continue
                        if (toAddr in normalizedAdmin) continue
                        val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount > BigInteger.ZERO) {
                            dtraTreasurySends = dtraTreasurySends.add(amount)
                        }
                    }
                    RecordType.TOKEN_TRANSFER -> {
                        val symbol = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")
                            ?.uppercase(Locale.US) ?: continue
                        if (symbol != DtraTokenRegistry.DTRA_TOKEN.symbol) continue
                        val fromAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "from")
                            ?.trim()?.lowercase(Locale.US) ?: continue
                        val toAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "to")
                            ?.trim()?.lowercase(Locale.US) ?: continue
                        val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: continue
                        if (amount <= BigInteger.ZERO || fromAddr == toAddr) continue
                        if (toAddr in normalizedAdmin || toAddr == "treasury" || toAddr == "admin") {
                            dtraTreasuryReturns = dtraTreasuryReturns.add(amount)
                        } else {
                            dtraPeerTransfers = dtraPeerTransfers.add(amount)
                        }
                    }
                    else -> Unit
                }
            }
        }

        // Count real user listings and active/settled marketplace escrows (excluding idle initial seeded templates)
        val userCreatedListings = marketplaceItems.count { !it.id.startsWith("mkt_prod_") }
        val seededEngagedListings = marketplaceItems.count {
            it.id.startsWith("mkt_prod_") && it.status != ListingStatus.AVAILABLE
        }
        val activeEscrows = escrows.count { it.status != EscrowStatus.REFUNDED }
        val marketDemandCount = userCreatedListings + seededEngagedListings + activeEscrows

        val capDouble = dtraTotal.toDouble().coerceAtLeast(1.0)
        val circulationRatio = (dtraCirculating.toDouble() / capDouble).coerceIn(0.0, 1.0)
        val sendBoost = ln(1.0 + dtraTreasurySends.toDouble() / 1_000.0) * 0.45
        val peerVelocityBoost = ln(1.0 + dtraPeerTransfers.toDouble() / 500.0) * 0.35
        val marketBoost = (marketDemandCount * 0.15).coerceAtMost(3.0)
        val returnSupplyDrag = ln(1.0 + dtraTreasuryReturns.toDouble() / 500.0) * 0.55

        val rawDtraUsd = DTRA_BASE_USD +
            (circulationRatio * 15.0) +
            sendBoost +
            peerVelocityBoost +
            marketBoost -
            returnSupplyDrag

        val dtraPrice = ((rawDtraUsd.coerceIn(DTRA_MIN_USD, DTRA_MAX_USD)) * 100.0).roundToLong() / 100.0
        val deltaPct = ((dtraPrice - DTRA_BASE_USD) / DTRA_BASE_USD) * 100.0

        val regime = when {
            dtraPrice >= 11.50 -> DtraDemandRegime.HIGH_DEMAND
            dtraPrice > 10.00 -> DtraDemandRegime.ACCUMULATION
            dtraPrice < 10.00 -> DtraDemandRegime.SUPPLY_SURPLUS
            else -> DtraDemandRegime.BALANCED
        }

        val cashState = tokenStates.find { it.spec.symbol == DtraTokenRegistry.SAFETH_CASH.symbol }
        val sftState = tokenStates.find { it.spec.symbol == DtraTokenRegistry.SAFETH_TOKEN.symbol }

        val quotes = listOf(
            TokenOracleQuote(
                symbol = DtraTokenRegistry.SAFETH_CASH.symbol,
                displayName = DtraTokenRegistry.SAFETH_CASH.displayName,
                usdPrice = SAFETH_CASH_PEG_USD,
                baseUsdPrice = SAFETH_CASH_PEG_USD,
                isDynamic = false,
                statusNote = "10¢ Pegged Utility Currency",
                circulatingSupply = cashState?.distributedSupply ?: BigInteger.ZERO,
                totalSupply = cashState?.currentSupply ?: DtraTokenRegistry.SAFETH_CASH.genesisSupply,
                deltaPercent = 0.0
            ),
            TokenOracleQuote(
                symbol = DtraTokenRegistry.SAFETH_TOKEN.symbol,
                displayName = DtraTokenRegistry.SAFETH_TOKEN.displayName,
                usdPrice = SAFETH_TOKEN_PEG_USD,
                baseUsdPrice = SAFETH_TOKEN_PEG_USD,
                isDynamic = false,
                statusNote = "Fixed $1.00 • 21M Hard Cap",
                circulatingSupply = sftState?.distributedSupply ?: BigInteger.ZERO,
                totalSupply = sftState?.currentSupply ?: DtraTokenRegistry.SAFETH_TOKEN.genesisSupply,
                deltaPercent = 0.0
            ),
            TokenOracleQuote(
                symbol = DtraTokenRegistry.DTRA_TOKEN.symbol,
                displayName = DtraTokenRegistry.DTRA_TOKEN.displayName,
                usdPrice = dtraPrice,
                baseUsdPrice = DTRA_BASE_USD,
                isDynamic = true,
                statusNote = "${regime.label} • Base $10.00",
                circulatingSupply = dtraCirculating,
                totalSupply = dtraTotal,
                deltaPercent = deltaPct
            )
        )

        return DtraPriceOracleState(
            safethCashUsd = SAFETH_CASH_PEG_USD,
            safethTokenUsd = SAFETH_TOKEN_PEG_USD,
            dtraTokenUsd = dtraPrice,
            dtraBaseUsd = DTRA_BASE_USD,
            dtraDeltaPercent = deltaPct,
            dtraCirculatingSupply = dtraCirculating,
            dtraTotalSupply = dtraTotal,
            dtraTreasuryRemaining = dtraTreasuryRemaining,
            dtraTreasurySendVolume = dtraTreasurySends,
            dtraPeerTransferVolume = dtraPeerTransfers,
            dtraReturnSupplyVolume = dtraTreasuryReturns,
            activeUserMarketDemandCount = marketDemandCount,
            demandRegime = regime,
            quotes = quotes
        )
    }

    fun formatTokenUsd(usdPrice: Double): String =
        String.format(Locale.US, "$%.2f", usdPrice)

    fun formatUsdTotal(usdTotal: Double): String = when {
        usdTotal >= 1000.0 -> String.format(Locale.US, "$%,.2f", usdTotal)
        usdTotal > 0.0 && usdTotal < 0.01 -> String.format(Locale.US, "$%.4f", usdTotal)
        else -> String.format(Locale.US, "$%.2f", usdTotal)
    }
}
