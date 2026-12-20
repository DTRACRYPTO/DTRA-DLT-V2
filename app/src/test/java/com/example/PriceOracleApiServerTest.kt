package com.example

import com.example.dlt.DtraDemandRegime
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraPriceOracleState
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.ExchangeCompactTickerResponseDto
import com.example.dlt.ExchangePricesResponseDto
import com.example.dlt.ExchangeTokenPriceDto
import com.example.dlt.OracleHealthResponseDto
import com.example.dlt.PriceOracleApiServer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

class PriceOracleApiServerTest {

    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var server: PriceOracleApiServer
    private var port: Int = 0
    private var fakeNowMs: Long = 1_797_800_000_000L

    @Before
    fun setUp() {
        fakeNowMs = 1_797_800_000_000L
        server = PriceOracleApiServer(
            initialState = DtraPriceOracle.compute(
                tokenStates = DtraTokenRegistry.deriveTokenStates(emptyList()),
                blocks = emptyList()
            ),
            clockMillis = { fakeNowMs }
        )
        port = server.start(port = 0, bindAddress = InetAddress.getLoopbackAddress()).getOrThrow()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun pricesEndpoint_returnsAllThreeTokensWithCorsCadenceAndBaselinePrices() {
        val (code, body, conn) = request("GET", "/api/v1/prices")
        assertEquals(200, code)
        assertEquals("*", conn.getHeaderField("Access-Control-Allow-Origin"))
        assertEquals("nosniff", conn.getHeaderField("X-Content-Type-Options"))
        assertEquals("public, max-age=7200", conn.getHeaderField("Cache-Control"))
        assertTrue(conn.getHeaderField("Content-Type").orEmpty().contains("application/json"))

        val dto = json.decodeFromString<ExchangePricesResponseDto>(body)
        assertEquals("dtra-price-oracle-v1", dto.schema)
        assertEquals("USD", dto.baseCurrency)
        assertEquals(86_400L, dto.updateCadenceSeconds["SAFETH"])
        assertEquals(86_400L, dto.updateCadenceSeconds["SFT"])
        assertEquals(7_200L, dto.updateCadenceSeconds["DTRA"])
        assertEquals(0.10, dto.prices["SAFETH"] ?: -1.0, 0.0001)
        assertEquals(1.00, dto.prices["SFT"] ?: -1.0, 0.0001)
        assertEquals(10.00, dto.prices["DTRA"] ?: -1.0, 0.0001)
        assertEquals(3, dto.tokens.size)
        assertEquals(3, dto.tickers.size)
        assertTrue(dto.tokens.any { it.symbol == "SAFETH" && it.name == "Safeth Cash" && !it.isDynamic && it.updateIntervalSeconds == 86_400L })
        assertTrue(dto.tokens.any { it.symbol == "SFT" && it.name == "Safeth Token" && !it.isDynamic && it.updateIntervalSeconds == 86_400L })
        assertTrue(dto.tokens.any { it.symbol == "DTRA" && it.name == "DTRA Token" && it.isDynamic && it.updateIntervalSeconds == 7_200L })
    }

    @Test
    fun updateCadence_enforcesOncePerDayForSafethAndSft_andEveryTwoHoursForDtra() {
        val candidate = DtraPriceOracleState(
            safethCashUsd = 0.25,
            safethTokenUsd = 2.50,
            dtraTokenUsd = 12.45,
            dtraBaseUsd = 10.00,
            dtraDeltaPercent = 24.5,
            activeUserMarketDemandCount = 7,
            demandRegime = DtraDemandRegime.HIGH_DEMAND
        )

        // Within 2 hours (30 min later): all updates blocked; baseline values preserved
        fakeNowMs += 30L * 60L * 1000L
        val blockedEarly = server.updateOracleState(candidate)
        assertEquals(0.10, blockedEarly.safethCashUsd, 0.0001)
        assertEquals(1.00, blockedEarly.safethTokenUsd, 0.0001)
        assertEquals(10.00, blockedEarly.dtraTokenUsd, 0.0001)
        assertEquals(0, blockedEarly.activeUserMarketDemandCount)

        // At 2 hours: DTRA unlocks while SAFETH & SFT remain locked until 24h
        fakeNowMs += 90L * 60L * 1000L
        val dtraUnlocked = server.updateOracleState(candidate)
        assertEquals(12.45, dtraUnlocked.dtraTokenUsd, 0.0001)
        assertEquals(7, dtraUnlocked.activeUserMarketDemandCount)
        assertEquals(0.10, dtraUnlocked.safethCashUsd, 0.0001)
        assertEquals(1.00, dtraUnlocked.safethTokenUsd, 0.0001)

        val (dtraCode, dtraBody, dtraConn) = request("GET", "/api/v1/prices/dtra")
        assertEquals(200, dtraCode)
        assertEquals("public, max-age=7200", dtraConn.getHeaderField("Cache-Control"))
        val dtra = json.decodeFromString<ExchangeTokenPriceDto>(dtraBody)
        assertEquals("DTRA", dtra.symbol)
        assertEquals(12.45, dtra.priceUsd, 0.0001)
        assertEquals(24.5, dtra.deltaPercent, 0.01)
        assertEquals("Every 2h", dtra.updateCadenceLabel)
        assertTrue(dtra.isDynamic)

        val (cashCode, cashBody, cashConn) = request("GET", "/api/v1/prices/safeth")
        assertEquals(200, cashCode)
        assertEquals("public, max-age=86400", cashConn.getHeaderField("Cache-Control"))
        val cash = json.decodeFromString<ExchangeTokenPriceDto>(cashBody)
        assertEquals(0.10, cash.priceUsd, 0.0001)
        assertEquals("1x / 24h", cash.updateCadenceLabel)
        assertFalse(cash.isDynamic)

        // At 24 hours: SAFETH & SFT unlock too
        fakeNowMs += 22L * 60L * 60L * 1000L
        val dayUnlocked = server.updateOracleState(candidate)
        assertEquals(0.25, dayUnlocked.safethCashUsd, 0.0001)
        assertEquals(2.50, dayUnlocked.safethTokenUsd, 0.0001)
        assertEquals(fakeNowMs, dayUnlocked.safethUpdatedAtMs)
        assertEquals(fakeNowMs, dayUnlocked.sftUpdatedAtMs)

        val (unknownCode, unknownBody, _) = request("GET", "/api/v1/prices/UNKNOWN")
        assertEquals(404, unknownCode)
        assertTrue(unknownBody.contains("Unknown token symbol"))
    }

    @Test
    fun websitePreviewTickerHealthOptionsAndReadOnlyEnforcementWork() {
        server.websiteHtml = "<!DOCTYPE html><html><title>DTRA Quantum Portal</title></html>"
        val (siteCode, siteBody, siteConn) = request("GET", "/site")
        assertEquals(200, siteCode)
        assertTrue(siteConn.getHeaderField("Content-Type").orEmpty().contains("text/html"))
        assertEquals("no-store", siteConn.getHeaderField("Cache-Control"))
        assertTrue(siteBody.contains("DTRA Quantum Portal"))

        val (tickerCode, tickerBody, _) = request("GET", "/api/v1/ticker")
        assertEquals(200, tickerCode)
        val ticker = json.decodeFromString<ExchangeCompactTickerResponseDto>(tickerBody)
        assertEquals(0.10, ticker.prices["SAFETH"] ?: -1.0, 0.0001)
        assertEquals(1.00, ticker.prices["SFT"] ?: -1.0, 0.0001)
        assertEquals(10.00, ticker.prices["DTRA"] ?: -1.0, 0.0001)

        val (healthCode, healthBody, _) = request("GET", "/api/v1/health")
        assertEquals(200, healthCode)
        val health = json.decodeFromString<OracleHealthResponseDto>(healthBody)
        assertEquals("ok", health.status)
        assertTrue(health.supportedSymbols.containsAll(listOf("SAFETH", "SFT", "DTRA")))

        val (optionsCode, _, optionsConn) = request("OPTIONS", "/api/v1/prices")
        assertEquals(204, optionsCode)
        assertEquals("*", optionsConn.getHeaderField("Access-Control-Allow-Origin"))

        val (postCode, postBody, _) = request("POST", "/api/v1/prices")
        assertEquals(405, postCode)
        assertTrue(postBody.contains("not allowed"))
    }

    private fun request(method: String, path: String): Triple<Int, String, HttpURLConnection> {
        val url = URL("http://127.0.0.1:$port$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 2_000
            readTimeout = 2_000
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        return Triple(code, body, conn)
    }
}
