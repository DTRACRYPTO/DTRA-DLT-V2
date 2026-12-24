package com.example.dlt

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

enum class SaleInputMode {
    CRYPTO,
    USD
}

data class TokenSaleQuoteResult(
    val paymentRail: PaymentRail,
    val targetToken: PurchasableToken,
    val unitPriceUsd: Double,
    val spotPriceUsd: Double?,
    val usdEquivalent: Double,
    val nativePayAmount: BigDecimal?,
    val nativePayFormatted: String?,
    val estimatedTokens: BigDecimal
) {
    val hasValidAmount: Boolean
        get() = usdEquivalent > 0.0 && estimatedTokens > BigDecimal.ZERO
}

object TokenSaleExchangeCalculator {

    val DIRECT_EXCHANGE_RAILS: List<PaymentRail> = listOf(
        PaymentRail.BTC,
        PaymentRail.ETH,
        PaymentRail.HBAR
    )

    fun railScale(rail: PaymentRail): Int = when (rail) {
        PaymentRail.HBAR -> 2
        PaymentRail.BTC, PaymentRail.ETH -> 8
        PaymentRail.CASH_APP, PaymentRail.CARD -> 2
    }

    fun calculate(
        rail: PaymentRail,
        targetToken: PurchasableToken,
        inputMode: SaleInputMode,
        rawInput: String,
        spotPriceUsd: Double?,
        tokenUnitPriceUsd: Double
    ): TokenSaleQuoteResult {
        val safeTokenPrice = tokenUnitPriceUsd.takeIf { it.isFinite() && it > 0.0 }
            ?: targetToken.referenceUsdPrice
        val safeSpot = spotPriceUsd?.takeIf { it.isFinite() && it > 0.0 }
        val cleaned = rawInput.trim().replace(",", "")
        val parsed = cleaned.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }

        val usdBd: BigDecimal
        val nativeBd: BigDecimal?
        when (inputMode) {
            SaleInputMode.USD -> {
                usdBd = parsed ?: BigDecimal.ZERO
                nativeBd = if (safeSpot != null && usdBd > BigDecimal.ZERO) {
                    usdBd.divide(BigDecimal.valueOf(safeSpot), railScale(rail), RoundingMode.UP)
                } else {
                    null
                }
            }
            SaleInputMode.CRYPTO -> {
                nativeBd = parsed
                usdBd = if (safeSpot != null && nativeBd != null) {
                    nativeBd.multiply(BigDecimal.valueOf(safeSpot))
                } else {
                    BigDecimal.ZERO
                }
            }
        }

        val estimatedTokens = if (usdBd > BigDecimal.ZERO && safeTokenPrice > 0.0) {
            usdBd.divide(BigDecimal.valueOf(safeTokenPrice), 4, RoundingMode.DOWN)
        } else {
            BigDecimal.ZERO
        }

        return TokenSaleQuoteResult(
            paymentRail = rail,
            targetToken = targetToken,
            unitPriceUsd = safeTokenPrice,
            spotPriceUsd = safeSpot,
            usdEquivalent = usdBd.toDouble(),
            nativePayAmount = nativeBd,
            nativePayFormatted = nativeBd?.stripTrailingZeros()?.toPlainString(),
            estimatedTokens = estimatedTokens
        )
    }

    fun buildQrPayload(order: TokenPurchaseOrder): String {
        order.paymentUri?.takeIf { it.isNotBlank() }?.let { return it }
        if (order.paymentRail == PaymentRail.HBAR && order.recipientAddress.isNotBlank()) {
            val parts = mutableListOf("hedera:${order.recipientAddress}")
            val query = mutableListOf<String>()
            order.nativeAmountText?.takeIf { it.isNotBlank() }?.let { query.add("amount=$it") }
            if (order.orderMemo.isNotBlank()) query.add("memo=${order.orderMemo}")
            return if (query.isNotEmpty()) "${parts.first()}?${query.joinToString("&")}" else parts.first()
        }
        return order.recipientAddress
    }

    fun formatSpotPrice(rail: PaymentRail, priceUsd: Double?): String {
        if (priceUsd == null || !priceUsd.isFinite() || priceUsd <= 0.0) return "—"
        return if (rail == PaymentRail.HBAR) {
            String.format(Locale.US, "\$%.4f", priceUsd)
        } else {
            String.format(Locale.US, "\$%,.2f", priceUsd)
        }
    }

    fun formatTokenAmount(amount: BigDecimal): String {
        if (amount <= BigDecimal.ZERO) return "0"
        return amount.setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString()
    }

    fun cryptoPresetsFor(rail: PaymentRail): List<String> = when (rail) {
        PaymentRail.BTC -> listOf("0.001", "0.005", "0.01", "0.05")
        PaymentRail.ETH -> listOf("0.01", "0.05", "0.1", "0.5")
        PaymentRail.HBAR -> listOf("100", "500", "1000", "5000")
        PaymentRail.CASH_APP, PaymentRail.CARD -> listOf("25", "50", "100", "250")
    }
}
