package com.example

import com.example.dlt.PaymentRail
import com.example.dlt.PurchasableToken
import com.example.dlt.SaleInputMode
import com.example.dlt.TokenPurchaseOrder
import com.example.dlt.TokenSaleExchangeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class TokenSaleExchangeCalculatorTest {

    @Test
    fun usdToBtcAndDtra_calculatesAccurately() {
        val res = TokenSaleExchangeCalculator.calculate(
            rail = PaymentRail.BTC,
            targetToken = PurchasableToken.DTRA_TOKEN,
            inputMode = SaleInputMode.USD,
            rawInput = "100",
            spotPriceUsd = 100_000.0,
            tokenUnitPriceUsd = 10.0
        )
        assertTrue(res.hasValidAmount)
        assertEquals(100.0, res.usdEquivalent, 0.0001)
        assertEquals("0.001", res.nativePayFormatted)
        assertEquals(0, BigDecimal("10").compareTo(res.estimatedTokens))
    }

    @Test
    fun ethCryptoInput_convertsToUsdAndSftTokens() {
        val res = TokenSaleExchangeCalculator.calculate(
            rail = PaymentRail.ETH,
            targetToken = PurchasableToken.SAFETH_TOKEN,
            inputMode = SaleInputMode.CRYPTO,
            rawInput = "0.5",
            spotPriceUsd = 3_000.0,
            tokenUnitPriceUsd = 1.0
        )
        assertTrue(res.hasValidAmount)
        assertEquals(1_500.0, res.usdEquivalent, 0.0001)
        assertEquals("0.5", res.nativePayFormatted)
        assertEquals(0, BigDecimal("1500").compareTo(res.estimatedTokens))
    }

    @Test
    fun hbarUsdInput_roundsUpToTwoDecimalsAndComputesSafethCash() {
        val res = TokenSaleExchangeCalculator.calculate(
            rail = PaymentRail.HBAR,
            targetToken = PurchasableToken.SAFETH_CASH,
            inputMode = SaleInputMode.USD,
            rawInput = "25",
            spotPriceUsd = 0.25,
            tokenUnitPriceUsd = 0.10
        )
        assertTrue(res.hasValidAmount)
        assertEquals("100", res.nativePayFormatted)
        assertEquals(0, BigDecimal("250").compareTo(res.estimatedTokens))
    }

    @Test
    fun missingSpotQuote_returnsNullNativeAndInvalidForCryptoMode() {
        val usdRes = TokenSaleExchangeCalculator.calculate(
            rail = PaymentRail.BTC,
            targetToken = PurchasableToken.DTRA_TOKEN,
            inputMode = SaleInputMode.USD,
            rawInput = "50",
            spotPriceUsd = null,
            tokenUnitPriceUsd = 10.0
        )
        assertNull(usdRes.nativePayFormatted)
        assertEquals(0, BigDecimal("5").compareTo(usdRes.estimatedTokens))

        val cryptoRes = TokenSaleExchangeCalculator.calculate(
            rail = PaymentRail.BTC,
            targetToken = PurchasableToken.DTRA_TOKEN,
            inputMode = SaleInputMode.CRYPTO,
            rawInput = "0.01",
            spotPriceUsd = null,
            tokenUnitPriceUsd = 10.0
        )
        assertFalse(cryptoRes.hasValidAmount)
    }

    @Test
    fun buildQrPayload_formatsHederaMemoAndBtcUri() {
        val hbarOrder = TokenPurchaseOrder(
            orderId = "AABB1122",
            orderMemo = "DTRA-AABB1122-addr",
            targetToken = PurchasableToken.DTRA_TOKEN,
            paymentRail = PaymentRail.HBAR,
            usdAmount = 25.0,
            estimatedTokenAmount = 2.5,
            nativeAmountText = "100",
            recipientAddress = "0.0.1464649",
            paymentUri = null,
            hostedCheckoutUrl = null
        )
        assertEquals(
            "hedera:0.0.1464649?amount=100&memo=DTRA-AABB1122-addr",
            TokenSaleExchangeCalculator.buildQrPayload(hbarOrder)
        )

        val btcOrder = hbarOrder.copy(
            paymentRail = PaymentRail.BTC,
            recipientAddress = "bc1qexampleaddress",
            paymentUri = "bitcoin:bc1qexampleaddress?amount=0.001&message=DTRA-AABB1122-addr"
        )
        assertEquals(btcOrder.paymentUri, TokenSaleExchangeCalculator.buildQrPayload(btcOrder))
    }
}
