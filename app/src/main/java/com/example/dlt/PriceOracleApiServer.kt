package com.example.dlt

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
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
data class OracleHealthResponseDto(
    val status: String,
    val service: String,
    val schema: String,
    val network: String,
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

object PriceOracleApiFormatter {
    const val SCHEMA_VERSION = "dtra-price-oracle-v1"
    const val NETWORK_SCOPE = "dtra-pqc-p2p-mainnet-v1"
    const val SERVICE_NAME = "DTRA Quantum Price Oracle API"

    val SUPPORTED_SYMBOLS = listOf(
        DtraTokenRegistry.SAFETH_CASH.symbol,
        DtraTokenRegistry.SAFETH_TOKEN.symbol,
        DtraTokenRegistry.DTRA_TOKEN.symbol
    )

    val SUPPORTED_ENDPOINTS = listOf(
        "/api/v1/prices",
        "/api/v1/prices/{symbol}",
        "/api/v1/ticker",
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

    fun buildTokenDtos(oracle: DtraPriceOracleState): List<ExchangeTokenPriceDto> {
        val bySymbol = oracle.quotes.associateBy { it.symbol.uppercase(Locale.US) }
        return listOf(
            DtraTokenRegistry.SAFETH_CASH,
            DtraTokenRegistry.SAFETH_TOKEN,
            DtraTokenRegistry.DTRA_TOKEN
        ).map { spec ->
            val q = bySymbol[spec.symbol.uppercase(Locale.US)]
            val priceUsd = when (spec.symbol) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> oracle.safethCashUsd
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> oracle.safethTokenUsd
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraTokenUsd
                else -> q?.usdPrice ?: 0.0
            }
            val baseUsd = when (spec.symbol) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> DtraPriceOracle.SAFETH_CASH_PEG_USD
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> DtraPriceOracle.SAFETH_TOKEN_PEG_USD
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraBaseUsd
                else -> q?.baseUsdPrice ?: priceUsd
            }
            val isDynamic = spec.symbol == DtraTokenRegistry.DTRA_TOKEN.symbol
            val deltaPct = if (isDynamic) oracle.dtraDeltaPercent else 0.0
            val circ = when (spec.symbol) {
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraCirculatingSupply
                else -> q?.circulatingSupply ?: java.math.BigInteger.ZERO
            }
            val total = when (spec.symbol) {
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraTotalSupply
                else -> q?.totalSupply ?: spec.genesisSupply
            }
            val intervalSec = when (spec.symbol) {
                DtraTokenRegistry.DTRA_TOKEN.symbol -> DtraPriceOracle.DTRA_TOKEN_UPDATE_INTERVAL_MS / 1000L
                else -> DtraPriceOracle.SAFETH_CASH_UPDATE_INTERVAL_MS / 1000L
            }
            val cadenceLabel = if (spec.symbol == DtraTokenRegistry.DTRA_TOKEN.symbol) "Every 2h" else "1x / 24h"
            val lastUpdatedMs = when (spec.symbol) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> oracle.safethUpdatedAtMs
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> oracle.sftUpdatedAtMs
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraUpdatedAtMs
                else -> 0L
            }
            val nextUpdateMs = when (spec.symbol) {
                DtraTokenRegistry.SAFETH_CASH.symbol -> oracle.safethNextUpdateAtMs
                DtraTokenRegistry.SAFETH_TOKEN.symbol -> oracle.sftNextUpdateAtMs
                DtraTokenRegistry.DTRA_TOKEN.symbol -> oracle.dtraNextUpdateAtMs
                else -> 0L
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
                pegStatus = if (isDynamic) "DYNAMIC_ORACLE" else "FIXED_USD_PEG",
                circulatingSupply = circ.toString(),
                totalSupply = total.toString(),
                maxSupply = spec.maxSupply?.toString() ?: "UNLIMITED",
                isMintable = spec.isMintable,
                updateIntervalSeconds = intervalSec,
                updateCadenceLabel = cadenceLabel,
                lastUpdatedEpochMs = lastUpdatedMs,
                nextUpdateEpochMs = nextUpdateMs
            )
        }
    }

    fun buildPricesResponse(
        oracle: DtraPriceOracleState,
        nowMs: Long = System.currentTimeMillis()
    ): ExchangePricesResponseDto {
        val tokens = buildTokenDtos(oracle)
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
        nowMs: Long = System.currentTimeMillis()
    ): String = json.encodeToString(buildPricesResponse(oracle, nowMs))

    fun buildSingleTokenJson(
        oracle: DtraPriceOracleState,
        rawSymbol: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, String> {
        val clean = rawSymbol.trim().uppercase(Locale.US)
        val match = buildTokenDtos(oracle).find { it.symbol.equals(clean, ignoreCase = true) }
        return if (match != null) {
            200 to json.encodeToString(match)
        } else {
            404 to json.encodeToString(
                OracleErrorResponseDto(
                    error = "Unknown token symbol '$clean'.",
                    supportedSymbols = SUPPORTED_SYMBOLS,
                    endpoints = SUPPORTED_ENDPOINTS
                )
            )
        }
    }

    fun buildTickerJson(
        oracle: DtraPriceOracleState,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val tokens = buildTokenDtos(oracle)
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

    fun buildHealthJson(
        nowMs: Long = System.currentTimeMillis()
    ): String = json.encodeToString(
        OracleHealthResponseDto(
            status = "ok",
            service = SERVICE_NAME,
            schema = SCHEMA_VERSION,
            network = NETWORK_SCOPE,
            supportedSymbols = SUPPORTED_SYMBOLS,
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
 * Lightweight, read-only HTTP/1.1 JSON price oracle server so exchanges and local tooling
 * can read live SAFETH ($0.10), SFT ($1.00), and DTRA (dynamic, base $10.00) USD prices.
 * Exposes public price/supply metadata only — never private keys, addresses, or balances.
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

    /**
     * Publishes a candidate oracle state respecting strict per-token cadence limits:
     * - SAFETH (Safeth Cash) & SFT (Safeth Token): max 1 update per 24 hours
     * - DTRA (DTRA Token): max 1 update every 2 hours
     */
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

                // Consume bounded headers until blank line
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
                val oracle = oracleRef.get()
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
                    path == "/api/v1/prices" -> Triple(
                        200,
                        "OK",
                        PriceOracleApiFormatter.buildPricesJson(oracle, nowMs)
                    )
                    path.startsWith("/api/v1/prices/") -> {
                        val symbol = path.removePrefix("/api/v1/prices/").substringBefore('/')
                        if (symbol.equals("SAFETH", ignoreCase = true) || symbol.equals("SFT", ignoreCase = true)) {
                            cacheSeconds = 86_400L
                        }
                        val (code, jsonBody) = PriceOracleApiFormatter.buildSingleTokenJson(oracle, symbol, nowMs)
                        Triple(code, if (code == 200) "OK" else "Not Found", jsonBody)
                    }
                    path == "/api/v1/ticker" -> Triple(
                        200,
                        "OK",
                        PriceOracleApiFormatter.buildTickerJson(oracle, nowMs)
                    )
                    path == "/" || path == "/health" || path == "/api/v1" || path == "/api/v1/health" -> {
                        cacheSeconds = 60L
                        Triple(
                            200,
                            "OK",
                            PriceOracleApiFormatter.buildHealthJson(nowMs)
                        )
                    }
                    else -> {
                        cacheSeconds = 0L
                        Triple(
                            404,
                            "Not Found",
                            PriceOracleApiFormatter.buildNotFoundJson(path)
                        )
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
                // Idle or slow client; socket closed by use block.
            } catch (_: Exception) {
                // Ignore malformed/aborted client connections safely.
            }
        }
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
