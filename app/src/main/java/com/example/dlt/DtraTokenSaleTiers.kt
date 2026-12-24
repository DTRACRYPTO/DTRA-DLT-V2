package com.example.dlt

import android.content.Context
import com.example.data.TokenPurchaseEntity
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.Locale

enum class SaleTierStatus {
    ACTIVE,
    UPCOMING,
    ENDED_TIME,
    SOLD_OUT
}

data class SaleTierSpec(
    val tierNumber: Int,
    val label: String,
    val priceUsd: Double,
    val fixedAllocationTokens: BigInteger?, // null = remaining available treasury supply
    val durationMillis: Long = DtraTokenSaleTiers.TWO_WEEKS_MS
)

data class EvaluatedSaleTier(
    val spec: SaleTierSpec,
    val startMillis: Long,
    val endMillis: Long,
    val allocationTokens: BigInteger,
    val soldTokens: BigDecimal,
    val remainingTokens: BigDecimal,
    val status: SaleTierStatus
) {
    val progressFraction: Float
        get() {
            if (allocationTokens <= BigInteger.ZERO) return 0f
            val alloc = BigDecimal(allocationTokens)
            return soldTokens.divide(alloc, 4, RoundingMode.HALF_UP)
                .toFloat()
                .coerceIn(0f, 1f)
        }
}

data class TokenSaleScheduleSnapshot(
    val saleStartMillis: Long,
    val evaluatedAtMillis: Long,
    val tiers: List<EvaluatedSaleTier>,
    val activeTier: EvaluatedSaleTier?,
    val isSaleCompleted: Boolean,
    val countdownMillis: Long
) {
    fun effectiveDtraPriceUsd(fallbackOracleUsd: Double): Double =
        activeTier?.spec?.priceUsd ?: fallbackOracleUsd
}

object DtraTokenSaleTiers {

    const val TWO_WEEKS_MS: Long = 14L * 24L * 60L * 60L * 1000L
    val FIXED_TIER_ALLOCATION: BigInteger = BigInteger.valueOf(100_000L)
    val TOTAL_FIXED_ALLOCATION: BigInteger = FIXED_TIER_ALLOCATION.multiply(BigInteger.valueOf(3L))

    private const val PREFS_NAME = "dtra_token_sale_schedule"
    private const val KEY_SALE_START_MILLIS = "sale_start_millis_v1"

    val TIER_SPECS: List<SaleTierSpec> = listOf(
        SaleTierSpec(tierNumber = 1, label = "Tier 1", priceUsd = 2.50, fixedAllocationTokens = FIXED_TIER_ALLOCATION),
        SaleTierSpec(tierNumber = 2, label = "Tier 2", priceUsd = 5.00, fixedAllocationTokens = FIXED_TIER_ALLOCATION),
        SaleTierSpec(tierNumber = 3, label = "Tier 3", priceUsd = 7.50, fixedAllocationTokens = FIXED_TIER_ALLOCATION),
        SaleTierSpec(tierNumber = 4, label = "Tier 4", priceUsd = 10.00, fixedAllocationTokens = null)
    )

    fun getOrInitSaleStartMillis(context: Context, nowMillis: Long = System.currentTimeMillis()): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getLong(KEY_SALE_START_MILLIS, 0L)
        if (existing > 0L) return existing
        prefs.edit().putLong(KEY_SALE_START_MILLIS, nowMillis).apply()
        return nowMillis
    }

    /**
     * Parses verified DTRA token purchase amounts from [TokenPurchaseEntity.tokenAmountDisplay],
     * e.g., "12.50 DTRA" -> 12.50. Non-DTRA purchases return 0.
     */
    fun parseVerifiedDtraSoldTotal(purchases: List<TokenPurchaseEntity>): BigDecimal {
        var total = BigDecimal.ZERO
        for (p in purchases) {
            val isDtra = p.targetToken.contains("DTRA", ignoreCase = true) ||
                p.tokenAmountDisplay.contains("DTRA", ignoreCase = true)
            if (!isDtra) continue
            val numericToken = p.tokenAmountDisplay
                .trim()
                .replace(",", "")
                .substringBefore(' ')
                .toBigDecimalOrNull()
            if (numericToken != null && numericToken > BigDecimal.ZERO) {
                total = total.add(numericToken)
            }
        }
        return total
    }

    /**
     * Evaluates all 4 timed 2-week tiers deterministically at [nowMillis].
     *
     * Auto-switch rules:
     * - Each tier has a strict 2-week (14-day) window starting from [saleStartMillis].
     * - If a tier's 2-week window has elapsed, it transitions to [SaleTierStatus.ENDED_TIME]
     *   and the sale automatically switches to the next tier.
     * - If a tier's 100,000 DTRA allocation is completely sold, it transitions to
     *   [SaleTierStatus.SOLD_OUT] and the sale automatically switches to the next tier
     *   early without waiting for the 2-week timer to finish.
     */
    fun evaluate(
        saleStartMillis: Long,
        nowMillis: Long,
        dtraTreasuryRemaining: BigInteger,
        totalVerifiedDtraSold: BigDecimal = BigDecimal.ZERO
    ): TokenSaleScheduleSnapshot {
        val safeSold = totalVerifiedDtraSold.max(BigDecimal.ZERO)
        val tier4Allocation = dtraTreasuryRemaining
            .subtract(TOTAL_FIXED_ALLOCATION)
            .max(BigInteger.ZERO)

        var unallocatedSold = safeSold
        var cursorStart = saleStartMillis
        val rawWindows = TIER_SPECS.map { spec ->
            val start = cursorStart
            val end = start + spec.durationMillis
            cursorStart = end
            val alloc = spec.fixedAllocationTokens ?: tier4Allocation
            val allocBd = BigDecimal(alloc)
            val soldInTier = if (allocBd > BigDecimal.ZERO) {
                unallocatedSold.min(allocBd)
            } else {
                BigDecimal.ZERO
            }
            unallocatedSold = unallocatedSold.subtract(soldInTier).max(BigDecimal.ZERO)
            Triple(spec, start to end, Triple(alloc, soldInTier, (allocBd - soldInTier).max(BigDecimal.ZERO)))
        }

        // First pass: identify sold-out or time-ended tiers; first tier that is neither becomes ACTIVE.
        var activeAssigned = false
        val evaluated = rawWindows.map { (spec, window, amounts) ->
            val (start, end) = window
            val (alloc, sold, remaining) = amounts
            val isSoldOut = alloc > BigInteger.ZERO && remaining <= BigDecimal.ZERO
            val isTimeExpired = nowMillis >= end
            val status = when {
                isSoldOut -> SaleTierStatus.SOLD_OUT
                isTimeExpired -> SaleTierStatus.ENDED_TIME
                !activeAssigned -> {
                    activeAssigned = true
                    SaleTierStatus.ACTIVE
                }
                else -> SaleTierStatus.UPCOMING
            }
            EvaluatedSaleTier(
                spec = spec,
                startMillis = start,
                endMillis = end,
                allocationTokens = alloc,
                soldTokens = sold,
                remainingTokens = remaining,
                status = status
            )
        }

        val activeTier = evaluated.firstOrNull { it.status == SaleTierStatus.ACTIVE }
        val isCompleted = activeTier == null
        val countdownMs = if (activeTier != null) {
            (activeTier.endMillis - nowMillis).coerceAtLeast(0L)
        } else {
            0L
        }

        return TokenSaleScheduleSnapshot(
            saleStartMillis = saleStartMillis,
            evaluatedAtMillis = nowMillis,
            tiers = evaluated,
            activeTier = activeTier,
            isSaleCompleted = isCompleted,
            countdownMillis = countdownMs
        )
    }

    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = (remainingMillis.coerceAtLeast(0L)) / 1000L
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%dd %02dh %02dm %02ds", days, hours, minutes, seconds)
    }
}
