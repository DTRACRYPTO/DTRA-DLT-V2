package com.example

import com.example.dlt.TokenPurchaseManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenSaleQuoteParsingTest {

    @Test
    fun parseCoinbaseSpotUsd_readsValidAmountAndRejectsInvalid() {
        val btcJson = """{"data":{"amount":"94321.50","base":"BTC","currency":"USD"}}"""
        assertEquals(94321.50, TokenPurchaseManager.parseCoinbaseSpotUsd(btcJson) ?: 0.0, 0.001)
        assertNull(TokenPurchaseManager.parseCoinbaseSpotUsd("""{"data":{"amount":"-1"}}"""))
        assertNull(TokenPurchaseManager.parseCoinbaseSpotUsd("""{"bad":true}"""))
    }

    @Test
    fun parseCoinGeckoSpotUsd_readsBtcEthHbarSpotPrices() {
        val btc = """{"bitcoin":{"usd":95100.25}}"""
        val eth = """{"ethereum":{"usd":3420.10}}"""
        val hbar = """{"hedera-hashgraph":{"usd":0.2845}}"""

        assertEquals(95100.25, TokenPurchaseManager.parseCoinGeckoSpotUsd(btc, "bitcoin") ?: 0.0, 0.001)
        assertEquals(3420.10, TokenPurchaseManager.parseCoinGeckoSpotUsd(eth, "ethereum") ?: 0.0, 0.001)
        assertEquals(0.2845, TokenPurchaseManager.parseCoinGeckoSpotUsd(hbar, "hedera-hashgraph") ?: 0.0, 0.0001)
        assertNull(TokenPurchaseManager.parseCoinGeckoSpotUsd(hbar, "bitcoin"))
    }

    @Test
    fun parseHederaMirrorUsd_computesRateFromCentEquivalent() {
        val mirror = """{"current_rate":{"cent_equivalent":250000,"hbar_equivalent":10000}}"""
        assertEquals(0.25, TokenPurchaseManager.parseHederaMirrorUsd(mirror) ?: 0.0, 0.0001)
        assertNull(TokenPurchaseManager.parseHederaMirrorUsd("""{"current_rate":{"cent_equivalent":10,"hbar_equivalent":0}}"""))
    }

    @Test
    fun fetchLiveSpotQuotes_respectsStrictTorDefaultAndReportsError() = runBlocking {
        TokenPurchaseManager.strictTorOnlyProvider = { true }
        TokenPurchaseManager.activeSocksProxyProvider = { null }
        try {
            val quotes = TokenPurchaseManager.fetchLiveSpotQuotes(allowDirectClearnet = false)
            assertNull(quotes.btcUsd)
            assertNull(quotes.ethUsd)
            assertNull(quotes.hbarUsd)
            assertNotNull(quotes.errorMessage)
            assertTrue(quotes.errorMessage!!.contains("Orbot", ignoreCase = true))
        } finally {
            TokenPurchaseManager.strictTorOnlyProvider = { false }
        }
    }
}
