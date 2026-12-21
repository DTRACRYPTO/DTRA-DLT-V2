package com.example.dlt

import com.example.dlt.contracts.DexOrderListing
import com.example.dlt.contracts.DexOrderStatus
import com.example.dlt.contracts.DtraHashDeltaDex
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class ExchangeTokenPriceDto(
    val symbol: String,
    val name: String,
    val contractAddress: String,
    val pair: String,
    val priceUsd: Double,
    val basePriceUsd: Double,
    val isDynamic: Boolean,
    val deltaPercent: Double,
    val pegStatus: String,
    val circulatingSupply: String,
    val totalSupply: String,
    val maxSupply: String,
    val isMintable: Boolean,
    val issuerName: String = "Safeth Ministries",
    val isCustomOnboarded: Boolean = false,
    val updateIntervalSeconds: Long = 86_400L,
    val updateCadenceLabel: String = "1x / 24h",
    val lastUpdatedEpochMs: Long = 0L,
    val nextUpdateEpochMs: Long = 0L
)

@Serializable
data class ExchangeTickerDto(
    val pair: String,
    val baseSymbol: String,
    val quoteCurrency: String,
    val lastPriceUsd: Double,
    val basePriceUsd: Double,
    val changePercent: Double,
    val isPegged: Boolean
)

@Serializable
data class ExchangePricesResponseDto(
    val schema: String,
    val network: String,
    val baseCurrency: String,
    val oracleSource: String,
    val demandRegime: String,
    val dtraDemandOps: Int,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String,
    val updateCadenceSeconds: Map<String, Long> = mapOf(
        "SAFETH" to 86_400L,
        "SFT" to 86_400L,
        "DTRA" to 7_200L
    ),
    val prices: Map<String, Double>,
    val tokens: List<ExchangeTokenPriceDto>,
    val tickers: List<ExchangeTickerDto>
)

@Serializable
data class ExchangeCompactTickerResponseDto(
    val schema: String,
    val network: String,
    val baseCurrency: String,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String,
    val prices: Map<String, Double>
)

@Serializable
data class DexOrderBookEntryDto(
    val orderId: String,
    val side: String,
    val symbol: String,
    val tokenName: String,
    val contractAddress: String,
    val issuerName: String,
    val initialAmount: String,
    val remainingAmount: String,
    val filledAmount: String,
    val requestedPrice: String,
    val requestedPriceDecimal: Double,
    val quoteSymbol: String,
    val settlementQuoteSymbol: String,
    val totalQuoteAmount: String,
    val estimatedUsdPrice: Double,
    val sellerAddress: String,
    val sellerName: String,
    val status: String,
    val roundNumber: Long,
    val createdAtEpochMs: Long
)

@Serializable
data class ApiTokenCatalogEntryDto(
    val symbol: String,
    val name: String,
    val contractAddress: String,
    val issuerName: String,
    val isCustomOnboarded: Boolean,
    val isLaunched: Boolean,
    val isMintable: Boolean,
    val currentSupply: String,
    val maxSupply: String,
    val oraclePriceUsd: Double,
    val bestAskPrice: String?,
    val bestAskQuoteSymbol: String?,
    val openOrdersCount: Int
)

@Serializable
data class ApiTokensResponseDto(
    val schema: String,
    val network: String,
    val dexRepoUrl: String,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String,
    val tokenCount: Int,
    val tokens: List<ApiTokenCatalogEntryDto>
)

@Serializable
data class DexOrderBookResponseDto(
    val schema: String,
    val network: String,
    val dexRepoUrl: String,
    val apiBaseUrl: String,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String,
    val openOrdersCount: Int,
    val totalOrdersCount: Int,
    val tokensCount: Int,
    val orders: List<DexOrderBookEntryDto>
)

@Serializable
data class DexSummaryResponseDto(
    val schema: String,
    val network: String,
    val dexRepoUrl: String,
    val apiBaseUrl: String,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String,
    val walletAddress: String,
    val walletBalances: Map<String, String>,
    val prices: Map<String, Double>,
    val tokens: List<ApiTokenCatalogEntryDto>,
    val openOrdersCount: Int,
    val orders: List<DexOrderBookEntryDto>
)

@Serializable
data class OracleHealthResponseDto(
    val status: String,
    val service: String,
    val schema: String,
    val network: String,
    val dexRepoUrl: String = DtraHashDeltaDex.GITHUB_REPO_URL,
    val supportedSymbols: List<String>,
    val endpoints: List<String>,
    val updatedAtEpochMs: Long,
    val updatedAtIso: String
)

@Serializable
data class OracleErrorResponseDto(
    val error: String,
    val supportedSymbols: List<String>,
    val endpoints: List<String>
)

data class DexApiLiveSnapshot(
    val allTokens: List<LaunchedTokenState> = DtraTokenRegistry.deriveTokenStates(emptyList()),
    val orders: List<DexOrderListing> = emptyList(),
    val walletAddress: String = "",
    val walletBalances: Map<String, BigInteger> = emptyMap(),
    val baseUrl: String = "http://127.0.0.1:${PriceOracleApiServer.DEFAULT_PORT}"
)

object PriceOracleApiFormatter {
    const val SCHEMA_VERSION = "dtra-price-oracle-v1"
    const val DEX_SCHEMA_VERSION = "dtra-hashdelta-dex-v1"
    const val NETWORK_SCOPE = "dtra-pqc-p2p-mainnet-v1"
    const val SERVICE_NAME = "DTRA Quantum Exchange & HashDelta DEX API"

    val SUPPORTED_SYMBOLS = listOf(
        DtraTokenRegistry.SAFETH_CASH.symbol,
        DtraTokenRegistry.SAFETH_TOKEN.symbol,
        DtraTokenRegistry.DTRA_TOKEN.symbol
    )

    val SUPPORTED_ENDPOINTS = listOf(
        "/api/v1/prices",
        "/api/v1/prices/{symbol}",
        "/api/v1/ticker",
        "/api/v1/tokens",
        "/api/v1/orderbook",
        "/api/v1/dex/orders",
        "/api/v1/dex/summary",
        "/api/v1/health"
    )

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun formatIsoUtc(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(epochMs))
    }

    fun buildTokenDtos(
        oracle: DtraPriceOracleState,
        snapshot: DexApiLiveSnapshot = DexApiLiveSnapshot()
    ): List<ExchangeTokenPriceDto> {
        val bySymbol = oracle.quotes.associateBy { it.symbol.uppercase(Locale.US) }
        val openOrdersBySym = snapshot.orders
            .filter { it.status == DexOrderStatus.OPEN && it.remainingAmount > BigInteger.ZERO }
            .groupBy { it.symbol.uppercase(Locale.US) }
        val allSpecs = snapshot.allTokens.ifEmpty { DtraTokenRegistry.deriveTokenStates(emptyList()) }

        return allSpecs.map { tokenState ->
            val spec = tokenState.spec
            val symUpper = spec.symbol.uppercase(Locale.US)
            val q = bySymbol[symUpper]
            val bestAsk = openOrdersBySym[symUpper]?.minByOrNull { it.estimatedUsdPerToken }
            val priceUsd = when (symUpper) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> oracle.safethCashUsd
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> oracle.safethTokenUsd
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraTokenUsd
                else -> q?.usdPrice ?: bestAsk?.estimatedUsdPerToken ?: 0.0
            }
            val baseUsd = when (symUpper) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> DtraPriceOracle.SAFETH_CASH_PEG_USD
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> DtraPriceOracle.SAFETH_TOKEN_PEG_USD
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraBaseUsd
                else -> q?.baseUsdPrice ?: priceUsd
            }
            val isDynamic = symUpper == DtraTokenRegistry.DTRA_TOKEN.symbol || spec.isCustomOnboarded
            val deltaPct = if (symUpper == DtraTokenRegistry.DTRA_TOKEN.symbol) oracle.dtraDeltaPercent else 0.0
            val circ = when (symUpper) {
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraCirculatingSupply
                else -> if (spec.isCustomOnboarded) tokenState.currentSupply else (q?.circulatingSupply ?: BigInteger.ZERO)
            }
            val total = when (symUpper) {
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraTotalSupply
                else -> if (spec.isCustomOnboarded) tokenState.currentSupply else (q?.totalSupply ?: spec.genesisSupply)
            }
            val intervalSec = when (symUpper) {
                DtraTokenRegistry.DTRA_TOKEN.symbol -> DtraPriceOracle.DTRA_TOKEN_UPDATE_INTERVAL_MS / 1000L
                else -> DtraPriceOracle.SAFETH_CASH_UPDATE_INTERVAL_MS / 1000L
            }
            val cadenceLabel = when {
                spec.isCustomOnboarded -> "Order Book Live"
                symUpper == DtraTokenRegistry.DTRA_TOKEN.symbol -> "Every 2h"
                else -> "1x / 24h"
            }
            val lastUpdatedMs = when (symUpper) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> oracle.safethUpdatedAtMs
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> oracle.sftUpdatedAtMs
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraUpdatedAtMs
                else -> tokenState.launchTimestampMillis ?: oracle.dtraUpdatedAtMs
            }
            val nextUpdateMs = when (symUpper) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> oracle.safethNextUpdateAtMs
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> oracle.sftNextUpdateAtMs
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraNextUpdateAtMs
                else -> lastUpdatedMs
            }
            ExchangeTokenPriceDto(
                symbol = spec.symbol,
                name = spec.displayName,
                contractAddress = spec.contractAddress,
                pair = "${spec.symbol}/USD",
                priceUsd = priceUsd,
                basePriceUsd = baseUsd,
                isDynamic = isDynamic,
                deltaPercent = Math.round(deltaPct * 100.0) / 100.0,
                pegStatus = when {
                    spec.isCustomOnboarded -> "HASHDELTA_ORDERBOOK"
                    isDynamic -> "DYNAMIC_ORACLE"
                    else -> "FIXED_USD_PEG"
                },
                circulatingSupply = circ.toString(),
                totalSupply = total.toString(),
                maxSupply = spec.maxSupply?.toString() ?: "UNLIMITED",
                isMintable = spec.isMintable,
                issuerName = spec.issuerName,
                isCustomOnboarded = spec.isCustomOnboarded,
                updateIntervalSeconds = intervalSec,
                updateCadenceLabel = cadenceLabel,
                lastUpdatedEpochMs = lastUpdatedMs,
                nextUpdateEpochMs = nextUpdateMs
            )
        }
    }

    fun buildPricesResponse(
        oracle: DtraPriceOracleState,
        nowMs: Long = System.currentTimeMillis(),
        snapshot: DexApiLiveSnapshot = DexApiLiveSnapshot()
    ): ExchangePricesResponseDto {
        val tokens = buildTokenDtos(oracle, snapshot)
        return ExchangePricesResponseDto(
            schema = SCHEMA_VERSION,
            network = NETWORK_SCOPE,
            baseCurrency = "USD",
            oracleSource = "DTRA_DAG_CONSENSUS_STATE",
            demandRegime = oracle.demandRegime.name,
            dtraDemandOps = oracle.activeUserMarketDemandCount,
            updatedAtEpochMs = nowMs,
            updatedAtIso = formatIsoUtc(nowMs),
            prices = tokens.associate { it.symbol to it.priceUsd },
            tokens = tokens,
            tickers = tokens.map {
                ExchangeTickerDto(
                    pair = it.pair,
                    baseSymbol = it.symbol,
                    quoteCurrency = "USD",
                    lastPriceUsd = it.priceUsd,
                    basePriceUsd = it.basePriceUsd,
                    changePercent = it.deltaPercent,
                    isPegged = !it.isDynamic
                )
            }
        )
    }

    fun buildPricesJson(
        oracle: DtraPriceOracleState,
        nowMs: Long = System.currentTimeMillis(),
        snapshot: DexApiLiveSnapshot = DexApiLiveSnapshot()
    ): String = json.encodeToString(buildPricesResponse(oracle, nowMs, snapshot))

    fun buildSingleTokenJson(
        oracle: DtraPriceOracleState,
        rawSymbol: String,
        nowMs: Long = System.currentTimeMillis(),
        snapshot: DexApiLiveSnapshot = DexApiLiveSnapshot()
    ): Pair<Int, String> {
        val clean = rawSymbol.trim().uppercase(Locale.US)
        val dtos = buildTokenDtos(oracle, snapshot)
        val match = dtos.find { it.symbol.equals(clean, ignoreCase = true) }
        return if (match != null) {
            200 to json.encodeToString(match)
        } else {
            404 to json.encodeToString(
                OracleErrorResponseDto(
                    error = "Unknown token symbol '$clean'.",
                    supportedSymbols = dtos.map { it.symbol },
                    endpoints = SUPPORTED_ENDPOINTS
                )
            )
        }
    }

    fun buildTickerJson(
        oracle: DtraPriceOracleState,
        nowMs: Long = System.currentTimeMillis(),
        snapshot: DexApiLiveSnapshot = DexApiLiveSnapshot()
    ): String {
        val tokens = buildTokenDtos(oracle, snapshot)
        return json.encodeToString(
            ExchangeCompactTickerResponseDto(
                schema = SCHEMA_VERSION,
                network = NETWORK_SCOPE,
                baseCurrency = "USD",
                updatedAtEpochMs = nowMs,
                updatedAtIso = formatIsoUtc(nowMs),
                prices = tokens.associate { it.symbol to it.priceUsd }
            )
        )
    }

    fun buildApiTokenCatalog(
        oracle: DtraPriceOracleState,
        snapshot: DexApiLiveSnapshot
    ): List<ApiTokenCatalogEntryDto> {
        val openOrdersBySym = snapshot.orders
            .filter { it.status == DexOrderStatus.OPEN && it.remainingAmount > BigInteger.ZERO }
            .groupBy { it.symbol.uppercase(Locale.US) }
        val tokenDtos = buildTokenDtos(oracle, snapshot).associateBy { it.symbol.uppercase(Locale.US) }
        val allStates = snapshot.allTokens.ifEmpty { DtraTokenRegistry.deriveTokenStates(emptyList()) }
        return allStates.map { st ->
            val symUpper = st.spec.symbol.uppercase(Locale.US)
            val openForSym = openOrdersBySym[symUpper].orEmpty()
            val bestAsk = openForSym.minByOrNull { it.estimatedUsdPerToken }
            ApiTokenCatalogEntryDto(
                symbol = st.spec.symbol,
                name = st.spec.displayName,
                contractAddress = st.spec.contractAddress,
                issuerName = st.spec.issuerName,
                isCustomOnboarded = st.spec.isCustomOnboarded,
                isLaunched = st.isLaunched,
                isMintable = st.spec.isMintable,
                currentSupply = st.currentSupply.toString(),
                maxSupply = st.maxSupplyLabel,
                oraclePriceUsd = tokenDtos[symUpper]?.priceUsd ?: bestAsk?.estimatedUsdPerToken ?: 0.0,
                bestAskPrice = bestAsk?.requestedPriceText,
                bestAskQuoteSymbol = bestAsk?.quoteCurrency,
                openOrdersCount = openForSym.size
            )
        }
    }

    fun buildOrderDtos(
        orders: List<DexOrderListing>,
        symbolFilter: String? = null,
        statusFilter: String? = null
    ): List<DexOrderBookEntryDto> {
        val cleanSym = symbolFilter?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val cleanStatus = statusFilter?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        return orders
            .asSequence()
            .filter { cleanSym == null || it.symbol.equals(cleanSym, ignoreCase = true) }
            .filter { cleanStatus == null || it.status.name.equals(cleanStatus, ignoreCase = true) }
            .map { order ->
                DexOrderBookEntryDto(
                    orderId = order.orderId,
                    side = "SELL",
                    symbol = order.symbol,
                    tokenName = order.tokenName,
                    contractAddress = order.contractAddress,
                    issuerName = order.issuerName,
                    initialAmount = order.initialAmount.toString(),
                    remainingAmount = order.remainingAmount.toString(),
                    filledAmount = order.filledAmount.toString(),
                    requestedPrice = order.requestedPriceText,
                    requestedPriceDecimal = order.requestedPriceDecimal,
                    quoteSymbol = order.quoteCurrency,
                    settlementQuoteSymbol = order.settlementQuoteSymbol,
                    totalQuoteAmount = order.totalQuoteAmountWhole.toString(),
                    estimatedUsdPrice = Math.round(order.estimatedUsdPerToken * 10_000.0) / 10_000.0,
                    sellerAddress = order.sellerAddress,
                    sellerName = order.sellerName,
                    status = order.status.name,
                    roundNumber = order.roundNumber,
                    createdAtEpochMs = order.createdAtMillis
                )
            }
            .toList()
    }

    fun buildTokensJson(
        oracle: DtraPriceOracleState,
        snapshot: DexApiLiveSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val catalog = buildApiTokenCatalog(oracle, snapshot)
        return json.encodeToString(
            ApiTokensResponseDto(
                schema = DEX_SCHEMA_VERSION,
                network = NETWORK_SCOPE,
                dexRepoUrl = DtraHashDeltaDex.GITHUB_REPO_URL,
                updatedAtEpochMs = nowMs,
                updatedAtIso = formatIsoUtc(nowMs),
                tokenCount = catalog.size,
                tokens = catalog
            )
        )
    }

    fun buildOrderBookJson(
        snapshot: DexApiLiveSnapshot,
        symbolFilter: String? = null,
        statusFilter: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val filtered = buildOrderDtos(snapshot.orders, symbolFilter, statusFilter)
        val openCount = snapshot.orders.count { it.status == DexOrderStatus.OPEN && it.remainingAmount > BigInteger.ZERO }
        return json.encodeToString(
            DexOrderBookResponseDto(
                schema = DEX_SCHEMA_VERSION,
                network = NETWORK_SCOPE,
                dexRepoUrl = DtraHashDeltaDex.GITHUB_REPO_URL,
                apiBaseUrl = snapshot.baseUrl,
                updatedAtEpochMs = nowMs,
                updatedAtIso = formatIsoUtc(nowMs),
                openOrdersCount = openCount,
                totalOrdersCount = snapshot.orders.size,
                tokensCount = snapshot.allTokens.size,
                orders = filtered
            )
        )
    }

    fun buildDexSummaryJson(
        oracle: DtraPriceOracleState,
        snapshot: DexApiLiveSnapshot,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val catalog = buildApiTokenCatalog(oracle, snapshot)
        val orders = buildOrderDtos(snapshot.orders)
        val openCount = snapshot.orders.count { it.status == DexOrderStatus.OPEN && it.remainingAmount > BigInteger.ZERO }
        return json.encodeToString(
            DexSummaryResponseDto(
                schema = DEX_SCHEMA_VERSION,
                network = NETWORK_SCOPE,
                dexRepoUrl = DtraHashDeltaDex.GITHUB_REPO_URL,
                apiBaseUrl = snapshot.baseUrl,
                updatedAtEpochMs = nowMs,
                updatedAtIso = formatIsoUtc(nowMs),
                walletAddress = snapshot.walletAddress,
                walletBalances = snapshot.walletBalances.mapValues { it.value.toString() },
                prices = buildTokenDtos(oracle, snapshot).associate { it.symbol to it.priceUsd },
                tokens = catalog,
                openOrdersCount = openCount,
                orders = orders
            )
        )
    }

    fun buildHealthJson(
        nowMs: Long = System.currentTimeMillis(),
        supportedSymbols: List<String> = SUPPORTED_SYMBOLS
    ): String = json.encodeToString(
        OracleHealthResponseDto(
            status = "ok",
            service = SERVICE_NAME,
            schema = SCHEMA_VERSION,
            network = NETWORK_SCOPE,
            supportedSymbols = supportedSymbols,
            endpoints = SUPPORTED_ENDPOINTS,
            updatedAtEpochMs = nowMs,
            updatedAtIso = formatIsoUtc(nowMs)
        )
    )

    fun buildNotFoundJson(path: String): String = json.encodeToString(
        OracleErrorResponseDto(
            error = "Endpoint '$path' not found.",
            supportedSymbols = SUPPORTED_SYMBOLS,
            endpoints = SUPPORTED_ENDPOINTS
        )
    )

    fun buildMethodNotAllowedJson(method: String): String = json.encodeToString(
        OracleErrorResponseDto(
            error = "Method '$method' not allowed. Read-only GET, HEAD, and OPTIONS are supported.",
            supportedSymbols = SUPPORTED_SYMBOLS,
            endpoints = SUPPORTED_ENDPOINTS
        )
    )
}

/**
 * Lightweight, read-only HTTP/1.1 JSON server exposing:
 * - Price Oracle feeds (/api/v1/prices, /api/v1/ticker)
 * - DTRA Token Catalog (/api/v1/tokens)
 * - HashDelta DEX Order Book (/api/v1/orderbook, /api/v1/dex/orders, /api/v1/dex/summary)
 *
 * Exposes public orderbook, token metadata, and prices with CORS + Private Network Access headers
 * so GitHub/external DEX frontends (e.g. https://github.com/DTRACRYPTO/Hashdelta) read directly from the API.
 */
class PriceOracleApiServer(
    initialState: DtraPriceOracleState = DtraPriceOracleState(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val DEFAULT_PORT = 8787
        private const val SOCKET_TIMEOUT_MS = 3_000
        private const val MAX_HEADER_LINES = 32
        private const val MAX_LINE_CHARS = 2_048
        private const val MAX_WORKERS = 4
    }

    private val oracleLock = Any()
    private val oracleRef = AtomicReference(
        if (initialState.dtraUpdatedAtMs > 0L) initialState
        else DtraPriceOracle.applyUpdateCadence(null, initialState, clockMillis())
    )
    private val dexSnapshotRef = AtomicReference(DexApiLiveSnapshot())
    private val running = AtomicBoolean(false)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var acceptThread: Thread? = null
    @Volatile private var workerPool: ExecutorService? = null
    @Volatile var websiteHtml: String? = null

    @Volatile
    var boundPort: Int = 0
        private set

    val isRunning: Boolean
        get() = running.get()

    fun updateOracleState(
        state: DtraPriceOracleState,
        nowMs: Long = clockMillis()
    ): DtraPriceOracleState = synchronized(oracleLock) {
        val next = DtraPriceOracle.applyUpdateCadence(
            previous = oracleRef.get(),
            candidate = state,
            nowMs = nowMs
        )
        oracleRef.set(next)
        next
    }

    fun updateDexSnapshot(snapshot: DexApiLiveSnapshot) {
        val port = boundPort.takeIf { it > 0 } ?: DEFAULT_PORT
        dexSnapshotRef.set(
            snapshot.copy(baseUrl = "http://127.0.0.1:$port")
        )
    }

    fun currentDexSnapshot(): DexApiLiveSnapshot = dexSnapshotRef.get()

    fun currentOracleState(): DtraPriceOracleState = oracleRef.get()

    fun start(
        port: Int = DEFAULT_PORT,
        bindAddress: InetAddress? = null
    ): Result<Int> {
        if (running.get()) {
            return Result.success(boundPort)
        }
        return runCatching {
            val socket = ServerSocket(port, 32, bindAddress)
            serverSocket = socket
            boundPort = socket.localPort
            val cur = dexSnapshotRef.get()
            dexSnapshotRef.set(cur.copy(baseUrl = "http://127.0.0.1:$boundPort"))
            running.set(true)
            val pool = Executors.newFixedThreadPool(MAX_WORKERS) { runnable ->
                Thread(runnable, "dtra-price-api-worker").apply { isDaemon = true }
            }
            workerPool = pool
            val acceptor = Thread({
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    try {
                        pool.execute { handleClient(client) }
                    } catch (_: Exception) {
                        runCatching { client.close() }
                    }
                }
            }, "dtra-price-api-accept").apply { isDaemon = true }
            acceptThread = acceptor
            acceptor.start()
            boundPort
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        running.set(false)
        boundPort = 0
        runCatching { serverSocket?.close() }
        serverSocket = null
        workerPool?.shutdownNow()
        workerPool = null
        acceptThread = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                client.soTimeout = SOCKET_TIMEOUT_MS
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
                val requestLine = readBoundedLine(reader) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeResponse(client, 400, "Bad Request", """{"error":"Malformed HTTP request line"}""", headOnly = false)
                    return
                }
                val method = parts[0].trim().uppercase(Locale.US)
                val rawTarget = parts[1].trim()

                var headerCount = 0
                while (headerCount < MAX_HEADER_LINES) {
                    val line = readBoundedLine(reader) ?: break
                    if (line.isEmpty()) break
                    headerCount++
                }

                if (method == "OPTIONS") {
                    writeResponse(client, 204, "No Content", "", headOnly = true)
                    return
                }
                if (method != "GET" && method != "HEAD") {
                    writeResponse(
                        client,
                        405,
                        "Method Not Allowed",
                        PriceOracleApiFormatter.buildMethodNotAllowedJson(method),
                        headOnly = false
                    )
                    return
                }

                val path = rawTarget.substringBefore('?').trimEnd('/').ifEmpty { "/" }
                val queryParams = parseQueryParams(rawTarget.substringAfter('?', ""))
                val oracle = oracleRef.get()
                val snapshot = dexSnapshotRef.get()
                val nowMs = clockMillis()

                if (path == "/site" || path == "/website") {
                    val html = websiteHtml
                        ?: "<!DOCTYPE html><html><body style='background:#05070b;color:#e6edf5;font-family:sans-serif;padding:24px'><h1>DTRA Quantum</h1><p>Open <code>DTRA_QUANTUM_WEBSITE.html</code> or deploy <code>netlify-site/</code>.</p></body></html>"
                    writeResponse(
                        socket = client,
                        statusCode = 200,
                        statusText = "OK",
                        body = html,
                        headOnly = method == "HEAD",
                        contentType = "text/html; charset=utf-8",
                        cacheSeconds = 0
                    )
                    return
                }

                var cacheSeconds = 7_200L
                val (statusCode, statusText, body) = when {
                    path == "/api/v1/prices" -> {
                        cacheSeconds = 5L
                        Triple(200, "OK", PriceOracleApiFormatter.buildPricesJson(oracle, nowMs, snapshot))
                    }
                    path.startsWith("/api/v1/prices/") -> {
                        val symbol = path.removePrefix("/api/v1/prices/").substringBefore('/')
                        cacheSeconds = if (symbol.equals("SAFETH", ignoreCase = true) || symbol.equals("SFT", ignoreCase = true)) {
                            86_400L
                        } else {
                            5L
                        }
                        val (code, jsonBody) = PriceOracleApiFormatter.buildSingleTokenJson(oracle, symbol, nowMs, snapshot)
                        Triple(code, if (code == 200) "OK" else "Not Found", jsonBody)
                    }
                    path == "/api/v1/ticker" -> {
                        cacheSeconds = 5L
                        Triple(200, "OK", PriceOracleApiFormatter.buildTickerJson(oracle, nowMs, snapshot))
                    }
                    path == "/api/v1/tokens" -> {
                        cacheSeconds = 0L
                        Triple(200, "OK", PriceOracleApiFormatter.buildTokensJson(oracle, snapshot, nowMs))
                    }
                    path == "/api/v1/orderbook" || path == "/api/v1/dex/orders" -> {
                        cacheSeconds = 0L
                        Triple(
                            200,
                            "OK",
                            PriceOracleApiFormatter.buildOrderBookJson(
                                snapshot = snapshot,
                                symbolFilter = queryParams["symbol"],
                                statusFilter = queryParams["status"],
                                nowMs = nowMs
                            )
                        )
                    }
                    path == "/api/v1/dex" || path == "/api/v1/dex/summary" -> {
                        cacheSeconds = 0L
                        Triple(200, "OK", PriceOracleApiFormatter.buildDexSummaryJson(oracle, snapshot, nowMs))
                    }
                    path == "/" || path == "/health" || path == "/api/v1" || path == "/api/v1/health" -> {
                        cacheSeconds = 30L
                        val syms = snapshot.allTokens.map { it.spec.symbol }.ifEmpty { PriceOracleApiFormatter.SUPPORTED_SYMBOLS }
                        Triple(200, "OK", PriceOracleApiFormatter.buildHealthJson(nowMs, syms))
                    }
                    else -> {
                        cacheSeconds = 0L
                        Triple(404, "Not Found", PriceOracleApiFormatter.buildNotFoundJson(path))
                    }
                }

                writeResponse(
                    socket = client,
                    statusCode = statusCode,
                    statusText = statusText,
                    body = body,
                    headOnly = method == "HEAD",
                    cacheSeconds = cacheSeconds
                )
            } catch (_: SocketTimeoutException) {
            } catch (_: Exception) {
            }
        }
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        return rawQuery.split('&')
            .mapNotNull { part ->
                val eq = part.indexOf('=')
                if (eq <= 0) null
                else part.substring(0, eq).trim().lowercase(Locale.US) to part.substring(eq + 1).trim()
            }
            .toMap()
    }

    private fun readBoundedLine(reader: BufferedReader): String? {
        val sb = StringBuilder()
        var count = 0
        while (count < MAX_LINE_CHARS) {
            val ch = reader.read()
            if (ch == -1) return if (count == 0) null else sb.toString()
            if (ch == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(ch.toChar())
            count++
        }
        return sb.toString().trimEnd('\r')
    }

    private fun writeResponse(
        socket: Socket,
        statusCode: Int,
        statusText: String,
        body: String,
        headOnly: Boolean,
        contentType: String = "application/json; charset=utf-8",
        cacheSeconds: Long = 15L
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val cacheHeader = if (cacheSeconds > 0L) "public, max-age=$cacheSeconds" else "no-store"
        val headers = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            if (statusCode != 204) {
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${bodyBytes.size}\r\n")
            }
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Accept\r\n")
            append("Access-Control-Allow-Private-Network: true\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Cache-Control: $cacheHeader\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(Charsets.US_ASCII)

        val out = BufferedOutputStream(socket.getOutputStream())
        out.write(headers)
        if (!headOnly && bodyBytes.isNotEmpty()) {
            out.write(bodyBytes)
        }
        out.flush()
    }
}
