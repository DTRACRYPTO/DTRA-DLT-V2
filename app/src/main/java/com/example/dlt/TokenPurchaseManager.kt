package com.example.dlt

import android.util.Base64
import com.example.BuildConfig
import com.example.data.TokenPurchaseEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Locale

enum class PurchasableToken(
    val displayName: String,
    val symbol: String,
    val referenceUsdPrice: Double,
    val rateNote: String
) {
    SAFETH_CASH("SAFETH Cash", "SAFETH", DtraPriceOracle.SAFETH_CASH_PEG_USD, "Oracle \$0.10 (10¢) / unit"),
    SAFETH_TOKEN("SAFETH Token", "SFT", DtraPriceOracle.SAFETH_TOKEN_PEG_USD, "Oracle \$1.00 / unit"),
    DTRA_TOKEN("DTRA Token", "DTRA", DtraPriceOracle.DTRA_BASE_USD, "Oracle \$10.00+ (Supply/Demand)")
}

enum class PaymentRail(
    val id: String,
    val displayName: String,
    val ticker: String,
    val secretKeyName: String,
    val supportsDirectWallet: Boolean
) {
    CASH_APP("cashapp", "Cash App", "USD", "SAFETH_CASHAPP_TAG", false),
    BTC("btc", "Bitcoin", "BTC", "SAFETH_TREASURY_BTC_ADDRESS", true),
    HBAR("hbar", "Hedera", "HBAR", "SAFETH_TREASURY_HBAR_ACCOUNT_ID", true),
    ETH("eth", "Ethereum", "ETH", "SAFETH_TREASURY_ETH_ADDRESS", true),
    CARD("card", "MoonPay Card", "USD", "FIAT_ONRAMP_CHECKOUT_URL", false)
}

data class TreasuryPurchaseConfig(
    val cashAppTag: String = TokenPurchaseManager.DEFAULT_SAFETH_CASHAPP_TAG,
    val btcAddress: String = "",
    val hbarAccountId: String = "",
    val ethAddress: String = "",
    val ethRpcUrl: String = "",
    val fiatCheckoutUrl: String = ""
) {
    fun addressFor(rail: PaymentRail): String = when (rail) {
        PaymentRail.CASH_APP -> cashAppTag
        PaymentRail.BTC -> btcAddress
        PaymentRail.HBAR -> hbarAccountId
        PaymentRail.ETH -> ethAddress
        PaymentRail.CARD -> ""
    }

    fun isRailConfigured(rail: PaymentRail): Boolean = when (rail) {
        PaymentRail.CASH_APP -> TokenPurchaseManager.isValidCashAppTag(cashAppTag)
        PaymentRail.BTC -> TokenPurchaseManager.isValidBtcAddress(btcAddress)
        PaymentRail.HBAR -> TokenPurchaseManager.isValidHederaAccountId(hbarAccountId)
        PaymentRail.ETH -> TokenPurchaseManager.isValidEthAddress(ethAddress)
        PaymentRail.CARD -> TokenPurchaseManager.isValidHttpsUrl(fiatCheckoutUrl)
    }

    fun hasEthRpcConfigured(): Boolean = true

    companion object {
        fun fromBuildConfig(): TreasuryPurchaseConfig = TreasuryPurchaseConfig(
            cashAppTag = TokenPurchaseManager.DEFAULT_SAFETH_CASHAPP_TAG,
            btcAddress = TokenPurchaseManager.sanitizeConfiguredValue(BuildConfig.SAFETH_TREASURY_BTC_ADDRESS),
            hbarAccountId = TokenPurchaseManager.sanitizeConfiguredValue(BuildConfig.SAFETH_TREASURY_HBAR_ACCOUNT_ID),
            ethAddress = TokenPurchaseManager.sanitizeConfiguredValue(BuildConfig.SAFETH_TREASURY_ETH_ADDRESS),
            ethRpcUrl = TokenPurchaseManager.sanitizeConfiguredValue(BuildConfig.ETH_RPC_URL)
                .ifBlank { "https://cloudflare-eth.com" },
            fiatCheckoutUrl = TokenPurchaseManager.sanitizeConfiguredValue(BuildConfig.FIAT_ONRAMP_CHECKOUT_URL)
        )
    }
}

data class LiveSpotQuotes(
    val btcUsd: Double? = null,
    val ethUsd: Double? = null,
    val hbarUsd: Double? = null,
    val updatedAtMillis: Long = 0L,
    val btcSource: String = "",
    val ethSource: String = "",
    val hbarSource: String = "",
    val viaDirectClearnet: Boolean = false,
    val errorMessage: String? = null
) {
    fun priceFor(rail: PaymentRail): Double? = when (rail) {
        PaymentRail.CASH_APP -> 1.0
        PaymentRail.BTC -> btcUsd
        PaymentRail.HBAR -> hbarUsd
        PaymentRail.ETH -> ethUsd
        PaymentRail.CARD -> 1.0
    }

    fun sourceFor(rail: PaymentRail): String = when (rail) {
        PaymentRail.BTC -> btcSource
        PaymentRail.ETH -> ethSource
        PaymentRail.HBAR -> hbarSource
        PaymentRail.CASH_APP, PaymentRail.CARD -> ""
    }

    val hasAllCryptoQuotes: Boolean
        get() = btcUsd != null && ethUsd != null && hbarUsd != null
}

data class TokenPurchaseOrder(
    val orderId: String,
    val orderMemo: String,
    val targetToken: PurchasableToken,
    val paymentRail: PaymentRail,
    val usdAmount: Double,
    val estimatedTokenAmount: Double,
    val nativeAmountText: String?,
    val recipientAddress: String,
    val paymentUri: String?,
    val hostedCheckoutUrl: String?,
    val cashAppPaymentNote: String? = null,
    val cashAppPayUrl: String? = null,
    val unitPriceUsd: Double = targetToken.referenceUsdPrice
)

sealed interface OnChainVerificationResult {
    data class Verified(
        val rail: PaymentRail,
        val normalizedTxId: String,
        val recipientAddress: String,
        val nativeAmountPaidText: String,
        val nativeAmountNumeric: BigDecimal,
        val confirmations: Int,
        val memoObserved: String,
        val memoMatchedOrder: Boolean,
        val explorerUrl: String
    ) : OnChainVerificationResult

    data class PendingConfirmation(
        val message: String,
        val explorerUrl: String
    ) : OnChainVerificationResult

    data class MismatchOrRejected(val reason: String) : OnChainVerificationResult
    data class ConfigurationMissing(val secretName: String, val message: String) : OnChainVerificationResult
    data class InvalidInput(val message: String) : OnChainVerificationResult
    data class NetworkError(val message: String) : OnChainVerificationResult
}

object TokenPurchaseManager {

    const val DEFAULT_SAFETH_CASHAPP_TAG = "\$Safeth"

    @Volatile
    var activeSocksProxyProvider: () -> Proxy? = { null }

    @Volatile
    var strictTorOnlyProvider: () -> Boolean = { false }

    private const val MAX_HTTP_RESPONSE_BYTES = 1_048_576
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    private val json = Json { ignoreUnknownKeys = true }
    private val secureRandom = SecureRandom()

    private val cashAppTagRegex = Regex("^\\$[A-Za-z][A-Za-z0-9_]{0,19}$")
    private val btcBech32Regex = Regex("^bc1[ac-hj-np-z02-9]{25,87}$")
    private val btcBase58Regex = Regex("^[13][a-km-zA-HJ-NP-Z1-9]{25,34}$")
    private val hederaAccountRegex = Regex("^\\d{1,6}\\.\\d{1,6}\\.\\d{1,12}$")
    private val ethAddressRegex = Regex("^0x[a-fA-F0-9]{40}$")

    private val btcTxRegex = Regex("^[a-fA-F0-9]{64}$")
    private val ethTxRegex = Regex("^0x[a-fA-F0-9]{64}$")
    private val hederaTxRegex = Regex("^(\\d{1,6}\\.\\d{1,6}\\.\\d{1,12})[@-](\\d{9,12})[.-](\\d{1,9})$")

    private val satsPerBtc = BigDecimal("100000000")
    private val tinybarsPerHbar = BigDecimal("100000000")
    private val weiPerEth = BigDecimal("1000000000000000000")

    fun sanitizeConfiguredValue(raw: String?): String {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return ""
        val upper = cleaned.uppercase(Locale.US)
        if (upper.startsWith("YOUR_") ||
            upper.startsWith("MY_") ||
            upper.startsWith("REPLACE_") ||
            upper.startsWith("UNCONFIGURED") ||
            upper.contains("PLACEHOLDER")
        ) {
            return ""
        }
        return cleaned
    }

    fun isValidCashAppTag(tag: String): Boolean =
        cashAppTagRegex.matches(tag.trim())

    fun isValidBtcAddress(address: String): Boolean {
        val trimmed = address.trim()
        return btcBech32Regex.matches(trimmed) || btcBase58Regex.matches(trimmed)
    }

    fun isValidHederaAccountId(accountId: String): Boolean =
        hederaAccountRegex.matches(accountId.trim())

    fun isValidEthAddress(address: String): Boolean =
        ethAddressRegex.matches(address.trim())

    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.code < 0x20 }) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isValidTxHash(rail: PaymentRail, rawInput: String): Boolean {
        val trimmed = rawInput.trim()
        return when (rail) {
            PaymentRail.BTC -> btcTxRegex.matches(trimmed)
            PaymentRail.ETH -> ethTxRegex.matches(trimmed)
            PaymentRail.HBAR -> hederaTxRegex.matches(trimmed)
            PaymentRail.CASH_APP, PaymentRail.CARD -> false
        }
    }

    fun normalizeTxId(rail: PaymentRail, rawInput: String): String? {
        val trimmed = rawInput.trim()
        return when (rail) {
            PaymentRail.BTC -> if (btcTxRegex.matches(trimmed)) trimmed.lowercase(Locale.US) else null
            PaymentRail.ETH -> if (ethTxRegex.matches(trimmed)) trimmed.lowercase(Locale.US) else null
            PaymentRail.HBAR -> normalizeHederaTxIdForMirrorNode(trimmed)
            PaymentRail.CASH_APP, PaymentRail.CARD -> null
        }
    }

    fun normalizeHederaTxIdForMirrorNode(raw: String): String? {
        val match = hederaTxRegex.matchEntire(raw.trim()) ?: return null
        val (account, seconds, nanos) = match.destructured
        return "$account-$seconds-$nanos"
    }

    fun receiptId(rail: PaymentRail, normalizedTxId: String): String =
        "${rail.name}:${normalizedTxId.lowercase(Locale.US)}"

    fun generateOrderId(): String {
        val bytes = ByteArray(4)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02X".format(it) }
    }

    fun buildOrderMemo(orderId: String, buyerWalletAddress: String): String {
        val cleanId = orderId.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(12)
        val walletTail = buyerWalletAddress.trim().removePrefix("dtra-pq1").take(10)
        return "DTRA-$cleanId-$walletTail"
    }

    fun buildCashAppNote(
        orderId: String,
        buyerWalletAddress: String,
        token: PurchasableToken
    ): String {
        val cleanId = orderId.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(12)
        val cleanWallet = buyerWalletAddress.trim().replace("\n", " ").take(80)
        return "DTRA-$cleanId | ${token.symbol} | $cleanWallet"
    }

    fun buildCashAppPaymentUrl(cashTag: String, usdAmount: Double): String? {
        val cleanTag = cashTag.trim()
        if (!isValidCashAppTag(cleanTag)) return null
        val url = if (usdAmount.isFinite() && usdAmount > 0.0) {
            val formatted = String.format(Locale.US, "%.2f", usdAmount)
            "https://cash.app/$cleanTag/$formatted"
        } else {
            "https://cash.app/$cleanTag"
        }
        return if (isValidHttpsUrl(url)) url else null
    }

    fun buildOrder(
        token: PurchasableToken,
        rail: PaymentRail,
        usdAmount: Double,
        buyerWalletAddress: String,
        config: TreasuryPurchaseConfig,
        quotes: LiveSpotQuotes,
        orderId: String = generateOrderId(),
        unitPriceUsdOverride: Double? = null
    ): TokenPurchaseOrder {
        val safeUsd = usdAmount.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        val effectiveUnitPrice = unitPriceUsdOverride
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?: token.referenceUsdPrice
        val estimatedTokens = if (effectiveUnitPrice > 0.0) safeUsd / effectiveUnitPrice else 0.0
        val memo = buildOrderMemo(orderId, buyerWalletAddress)
        val spotPrice = quotes.priceFor(rail)
        val nativeAmountText = if (rail.supportsDirectWallet && spotPrice != null && spotPrice > 0.0 && safeUsd > 0.0) {
            val nativeBd = BigDecimal.valueOf(safeUsd)
                .divide(BigDecimal.valueOf(spotPrice), if (rail == PaymentRail.HBAR) 2 else 8, RoundingMode.UP)
            nativeBd.stripTrailingZeros().toPlainString()
        } else {
            null
        }
        val recipient = config.addressFor(rail)
        val paymentUri = if (config.isRailConfigured(rail)) {
            buildPaymentUri(rail, recipient, nativeAmountText, memo)
        } else {
            null
        }
        val cashAppNote = if (rail == PaymentRail.CASH_APP) {
            buildCashAppNote(orderId, buyerWalletAddress, token)
        } else null
        val cashAppUrl = if (rail == PaymentRail.CASH_APP && config.isRailConfigured(PaymentRail.CASH_APP)) {
            buildCashAppPaymentUrl(config.cashAppTag, safeUsd)
        } else null
        val order = TokenPurchaseOrder(
            orderId = orderId,
            orderMemo = memo,
            targetToken = token,
            paymentRail = rail,
            usdAmount = safeUsd,
            estimatedTokenAmount = estimatedTokens,
            nativeAmountText = nativeAmountText,
            recipientAddress = recipient,
            paymentUri = paymentUri,
            hostedCheckoutUrl = null,
            cashAppPaymentNote = cashAppNote,
            cashAppPayUrl = cashAppUrl,
            unitPriceUsd = effectiveUnitPrice
        )
        val checkoutUrl = if (rail == PaymentRail.CARD && config.isRailConfigured(PaymentRail.CARD)) {
            buildHostedCardCheckoutUrl(config.fiatCheckoutUrl, order, buyerWalletAddress)
        } else {
            null
        }
        return order.copy(hostedCheckoutUrl = checkoutUrl)
    }

    fun buildPaymentUri(
        rail: PaymentRail,
        address: String,
        nativeAmountText: String?,
        memo: String
    ): String? {
        val trimmed = address.trim()
        return when (rail) {
            PaymentRail.BTC -> {
                if (!isValidBtcAddress(trimmed)) return null
                val params = mutableListOf<String>()
                nativeAmountText?.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }?.let {
                    params.add("amount=${it.setScale(8, RoundingMode.UP).stripTrailingZeros().toPlainString()}")
                }
                params.add("label=${urlEncode("Safeth Ministries")}")
                if (memo.isNotBlank()) {
                    params.add("message=${urlEncode(memo)}")
                }
                "bitcoin:$trimmed?${params.joinToString("&")}"
            }
            PaymentRail.ETH -> {
                if (!isValidEthAddress(trimmed)) return null
                val wei = nativeAmountText?.toBigDecimalOrNull()
                    ?.takeIf { it > BigDecimal.ZERO }
                    ?.multiply(weiPerEth)
                    ?.setScale(0, RoundingMode.UP)
                    ?.toBigInteger()
                if (wei != null && wei > BigInteger.ZERO) {
                    "ethereum:$trimmed@1?value=$wei"
                } else {
                    "ethereum:$trimmed@1"
                }
            }
            PaymentRail.HBAR, PaymentRail.CASH_APP, PaymentRail.CARD -> null
        }
    }

    fun buildHostedCardCheckoutUrl(
        baseHttpsUrl: String,
        order: TokenPurchaseOrder,
        buyerWalletAddress: String
    ): String? {
        if (!isValidHttpsUrl(baseHttpsUrl)) return null
        val separator = if (baseHttpsUrl.contains('?')) "&" else "?"
        val amountFormatted = String.format(Locale.US, "%.2f", order.usdAmount.coerceAtLeast(0.0))
        val params = listOf(
            "reference" to order.orderMemo,
            "token" to order.targetToken.symbol,
            "amountUsd" to amountFormatted,
            "wallet" to buyerWalletAddress.trim()
        ).joinToString("&") { (k, v) -> "${urlEncode(k)}=${urlEncode(v)}" }
        val fullUrl = "$baseHttpsUrl$separator$params"
        return if (isValidHttpsUrl(fullUrl)) fullUrl else null
    }

    fun buildExplorerUrl(rail: PaymentRail, rawTxId: String): String? {
        val normalized = normalizeTxId(rail, rawTxId) ?: return null
        return when (rail) {
            PaymentRail.BTC -> "https://blockstream.info/tx/$normalized"
            PaymentRail.HBAR -> "https://hashscan.io/mainnet/transaction/$normalized"
            PaymentRail.ETH -> "https://etherscan.io/tx/$normalized"
            PaymentRail.CASH_APP, PaymentRail.CARD -> null
        }
    }

    suspend fun fetchLiveSpotQuotes(
        allowDirectClearnet: Boolean = false
    ): LiveSpotQuotes = withContext(Dispatchers.IO) {
        val proxy = activeSocksProxyProvider()
        val strictBlocked = strictTorOnlyProvider() && proxy == null
        if (strictBlocked && !allowDirectClearnet) {
            return@withContext LiveSpotQuotes(
                updatedAtMillis = System.currentTimeMillis(),
                errorMessage = "Strict Sovereign mode blocked background lookup while Orbot/Tor is offline."
            )
        }
        val usingDirect = strictBlocked && allowDirectClearnet
        val errors = mutableListOf<String>()

        val btc = fetchSpotWithFallback(
            label = "BTC",
            coinbasePair = "BTC-USD",
            coingeckoId = "bitcoin",
            includeHederaMirror = false,
            allowDirectClearnet = allowDirectClearnet,
            errors = errors
        )
        val eth = fetchSpotWithFallback(
            label = "ETH",
            coinbasePair = "ETH-USD",
            coingeckoId = "ethereum",
            includeHederaMirror = false,
            allowDirectClearnet = allowDirectClearnet,
            errors = errors
        )
        val hbar = fetchSpotWithFallback(
            label = "HBAR",
            coinbasePair = "HBAR-USD",
            coingeckoId = "hedera-hashgraph",
            includeHederaMirror = true,
            allowDirectClearnet = allowDirectClearnet,
            errors = errors
        )

        val anyQuote = btc != null || eth != null || hbar != null
        LiveSpotQuotes(
            btcUsd = btc?.first,
            ethUsd = eth?.first,
            hbarUsd = hbar?.first,
            updatedAtMillis = System.currentTimeMillis(),
            btcSource = btc?.second.orEmpty(),
            ethSource = eth?.second.orEmpty(),
            hbarSource = hbar?.second.orEmpty(),
            viaDirectClearnet = usingDirect && anyQuote,
            errorMessage = if (!anyQuote) {
                errors.firstOrNull() ?: "Unable to reach live price feeds. Check network connection."
            } else null
        )
    }

    private fun fetchSpotWithFallback(
        label: String,
        coinbasePair: String,
        coingeckoId: String,
        includeHederaMirror: Boolean,
        allowDirectClearnet: Boolean,
        errors: MutableList<String>
    ): Pair<Double, String>? {
        runCatching {
            val body = httpGetHttps("https://api.coinbase.com/v2/prices/$coinbasePair/spot", allowDirectClearnet)
            parseCoinbaseSpotUsd(body)
        }.onSuccess { price ->
            if (price != null && price > 0.0) return price to "Coinbase"
        }.onFailure { err ->
            errors.add("$label Coinbase: ${err.message ?: "failed"}")
        }

        runCatching {
            val body = httpGetHttps(
                "https://api.coingecko.com/api/v3/simple/price?ids=$coingeckoId&vs_currencies=usd",
                allowDirectClearnet
            )
            parseCoinGeckoSpotUsd(body, coingeckoId)
        }.onSuccess { price ->
            if (price != null && price > 0.0) return price to "CoinGecko"
        }.onFailure { err ->
            errors.add("$label CoinGecko: ${err.message ?: "failed"}")
        }

        if (includeHederaMirror) {
            runCatching {
                val body = httpGetHttps(
                    "https://mainnet-public.mirrornode.hedera.com/api/v1/network/exchangerate",
                    allowDirectClearnet
                )
                parseHederaMirrorUsd(body)
            }.onSuccess { price ->
                if (price != null && price > 0.0) return price to "Hedera Mirror"
            }.onFailure { err ->
                errors.add("$label Hedera Mirror: ${err.message ?: "failed"}")
            }
        }
        return null
    }

    internal fun parseCoinbaseSpotUsd(body: String): Double? = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        root["data"]?.jsonObject?.get("amount")?.jsonPrimitive?.content?.toDoubleOrNull()
    }.getOrNull()?.takeIf { it.isFinite() && it > 0.0 }

    internal fun parseCoinGeckoSpotUsd(body: String, coinId: String): Double? = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        root[coinId]?.jsonObject?.get("usd")?.jsonPrimitive?.doubleOrNull
    }.getOrNull()?.takeIf { it.isFinite() && it > 0.0 }

    internal fun parseHederaMirrorUsd(body: String): Double? = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        val current = root["current_rate"]?.jsonObject ?: return@runCatching null
        val centEquiv = current["cent_equivalent"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
        val hbarEquiv = current["hbar_equivalent"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
        if (hbarEquiv <= 0.0) return@runCatching null
        (centEquiv / hbarEquiv) / 100.0
    }.getOrNull()?.takeIf { it.isFinite() && it > 0.0 }

    suspend fun verifyOnChainPayment(
        rail: PaymentRail,
        rawTxInput: String,
        expectedOrderMemo: String,
        config: TreasuryPurchaseConfig
    ): OnChainVerificationResult = withContext(Dispatchers.IO) {
        if (!rail.supportsDirectWallet) {
            return@withContext OnChainVerificationResult.InvalidInput(
                "Debit/Credit purchases settle through the hosted checkout provider, not a blockchain hash."
            )
        }
        if (!config.isRailConfigured(rail)) {
            return@withContext OnChainVerificationResult.ConfigurationMissing(
                secretName = rail.secretKeyName,
                message = "Configure ${rail.secretKeyName} in AI Studio Secrets before verifying ${rail.displayName} payments."
            )
        }
        val normalizedTx = normalizeTxId(rail, rawTxInput)
            ?: return@withContext OnChainVerificationResult.InvalidInput(
                when (rail) {
                    PaymentRail.BTC -> "Enter a valid 64-character hexadecimal Bitcoin transaction ID."
                    PaymentRail.ETH -> "Enter a valid Ethereum transaction hash starting with 0x (66 characters)."
                    PaymentRail.HBAR -> "Enter a valid Hedera transaction ID (e.g., 0.0.12345-1700000000-123456789)."
                    PaymentRail.CASH_APP -> "Cash App payments are fulfilled manually after confirming your note."
                    PaymentRail.CARD -> "Unsupported rail."
                }
            )
        val recipient = config.addressFor(rail)
        val explorerUrl = buildExplorerUrl(rail, normalizedTx).orEmpty()

        try {
            when (rail) {
                PaymentRail.BTC -> {
                    val txJson = httpGetHttps("https://blockstream.info/api/tx/$normalizedTx")
                    val tipHeight = runCatching {
                        httpGetHttps("https://blockstream.info/api/blocks/tip/height").trim().toIntOrNull()
                    }.getOrNull()
                    parseBitcoinTxJson(txJson, normalizedTx, recipient, tipHeight, explorerUrl)
                }
                PaymentRail.HBAR -> {
                    val txJson = httpGetHttps("https://mainnet-public.mirrornode.hedera.com/api/v1/transactions/$normalizedTx")
                    parseHederaTxJson(txJson, normalizedTx, recipient, expectedOrderMemo, explorerUrl)
                }
                PaymentRail.ETH -> {
                    if (!config.hasEthRpcConfigured()) {
                        return@withContext OnChainVerificationResult.ConfigurationMissing(
                            secretName = "ETH_RPC_URL",
                            message = "Automatic Ethereum verification requires ETH_RPC_URL (HTTPS JSON-RPC) in AI Studio Secrets. You can still inspect the transaction on Etherscan."
                        )
                    }
                    val receiptBody = httpPostJsonHttps(
                        urlString = config.ethRpcUrl,
                        payload = """{"jsonrpc":"2.0","method":"eth_getTransactionReceipt","params":["$normalizedTx"],"id":1}"""
                    )
                    val txBody = httpPostJsonHttps(
                        urlString = config.ethRpcUrl,
                        payload = """{"jsonrpc":"2.0","method":"eth_getTransactionByHash","params":["$normalizedTx"],"id":2}"""
                    )
                    parseEthereumTxJson(receiptBody, txBody, normalizedTx, recipient, explorerUrl)
                }
                PaymentRail.CASH_APP, PaymentRail.CARD -> OnChainVerificationResult.InvalidInput("Unsupported rail.")
            }
        } catch (e: HttpNotFoundException) {
            OnChainVerificationResult.PendingConfirmation(
                message = "Transaction was not found on ${rail.displayName} mainnet yet. Wait a moment for broadcast and try again.",
                explorerUrl = explorerUrl
            )
        } catch (e: Exception) {
            OnChainVerificationResult.NetworkError(
                message = "Unable to verify on ${rail.displayName} right now (${e.message ?: "network error"})."
            )
        }
    }

    internal fun parseBitcoinTxJson(
        body: String,
        normalizedTxId: String,
        expectedRecipient: String,
        tipHeight: Int?,
        explorerUrl: String
    ): OnChainVerificationResult {
        val root = json.parseToJsonElement(body).jsonObject
        val vouts = root["vout"]?.jsonArray ?: JsonArray(emptyList())
        var receivedSats = 0L
        for (elem in vouts) {
            val outObj = elem.jsonObject
            val addr = outObj["scriptpubkey_address"]?.jsonPrimitive?.content.orEmpty()
            if (addr == expectedRecipient) {
                receivedSats += outObj["value"]?.jsonPrimitive?.longOrNull ?: 0L
            }
        }
        if (receivedSats <= 0L) {
            return OnChainVerificationResult.MismatchOrRejected(
                "This Bitcoin transaction did not send any BTC to the configured Safeth Ministries address."
            )
        }
        val statusObj = root["status"]?.jsonObject
        val confirmed = statusObj?.get("confirmed")?.jsonPrimitive?.booleanOrNull == true
        val blockHeight = statusObj?.get("block_height")?.jsonPrimitive?.intOrNull
        if (!confirmed || blockHeight == null) {
            return OnChainVerificationResult.PendingConfirmation(
                message = "Bitcoin payment to treasury detected in mempool (${formatBtc(receivedSats)} BTC). Waiting for first block confirmation.",
                explorerUrl = explorerUrl
            )
        }
        val confirmations = if (tipHeight != null && tipHeight >= blockHeight) (tipHeight - blockHeight + 1) else 1
        val btcAmount = BigDecimal.valueOf(receivedSats).divide(satsPerBtc, 8, RoundingMode.DOWN)
        return OnChainVerificationResult.Verified(
            rail = PaymentRail.BTC,
            normalizedTxId = normalizedTxId,
            recipientAddress = expectedRecipient,
            nativeAmountPaidText = "${btcAmount.stripTrailingZeros().toPlainString()} BTC",
            nativeAmountNumeric = btcAmount,
            confirmations = confirmations,
            memoObserved = "",
            memoMatchedOrder = true,
            explorerUrl = explorerUrl
        )
    }

    internal fun parseHederaTxJson(
        body: String,
        normalizedTxId: String,
        expectedRecipient: String,
        expectedOrderMemo: String,
        explorerUrl: String,
        base64Decoder: (String) -> String = { b64 ->
            String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8)
        }
    ): OnChainVerificationResult {
        val root = json.parseToJsonElement(body).jsonObject
        val txs = root["transactions"]?.jsonArray ?: JsonArray(emptyList())
        val tx = txs.firstOrNull()?.jsonObject
            ?: return OnChainVerificationResult.PendingConfirmation(
                message = "Hedera transaction not indexed on the Mirror Node yet. Please retry in a few seconds.",
                explorerUrl = explorerUrl
            )
        val result = tx["result"]?.jsonPrimitive?.content.orEmpty()
        if (result != "SUCCESS") {
            return OnChainVerificationResult.MismatchOrRejected("Hedera transaction status is $result (not SUCCESS).")
        }
        val transfers = tx["transfers"]?.jsonArray ?: JsonArray(emptyList())
        var receivedTinybars = 0L
        for (elem in transfers) {
            val tObj = elem.jsonObject
            val acct = tObj["account"]?.jsonPrimitive?.content.orEmpty()
            val amount = tObj["amount"]?.jsonPrimitive?.longOrNull ?: 0L
            if (acct == expectedRecipient && amount > 0L) {
                receivedTinybars += amount
            }
        }
        if (receivedTinybars <= 0L) {
            return OnChainVerificationResult.MismatchOrRejected(
                "This Hedera transaction did not credit the configured Safeth Ministries account ($expectedRecipient)."
            )
        }
        val memoRaw = tx["memo_base64"]?.jsonPrimitive?.content.orEmpty()
        val decodedMemo = if (memoRaw.isNotBlank()) runCatching { base64Decoder(memoRaw) }.getOrDefault("") else ""
        val memoMatched = expectedOrderMemo.isBlank() || decodedMemo.contains(expectedOrderMemo, ignoreCase = true)
        val hbarAmount = BigDecimal.valueOf(receivedTinybars).divide(tinybarsPerHbar, 8, RoundingMode.DOWN)
        return OnChainVerificationResult.Verified(
            rail = PaymentRail.HBAR,
            normalizedTxId = normalizedTxId,
            recipientAddress = expectedRecipient,
            nativeAmountPaidText = "${hbarAmount.stripTrailingZeros().toPlainString()} HBAR",
            nativeAmountNumeric = hbarAmount,
            confirmations = 1,
            memoObserved = decodedMemo,
            memoMatchedOrder = memoMatched,
            explorerUrl = explorerUrl
        )
    }

    internal fun parseEthereumTxJson(
        receiptBody: String,
        txBody: String,
        normalizedTxId: String,
        expectedRecipient: String,
        explorerUrl: String
    ): OnChainVerificationResult {
        val receiptResult = json.parseToJsonElement(receiptBody).jsonObject["result"]
        val txResult = json.parseToJsonElement(txBody).jsonObject["result"]
        if (receiptResult == null || receiptResult.toString() == "null" || receiptResult !is JsonObject) {
            return OnChainVerificationResult.PendingConfirmation(
                message = "Ethereum transaction receipt is not mined yet. Please wait for confirmation and retry.",
                explorerUrl = explorerUrl
            )
        }
        if (txResult == null || txResult !is JsonObject) {
            return OnChainVerificationResult.PendingConfirmation(
                message = "Ethereum transaction details are still propagating. Please retry shortly.",
                explorerUrl = explorerUrl
            )
        }
        val statusHex = receiptResult["status"]?.jsonPrimitive?.content.orEmpty()
        if (!statusHex.equals("0x1", ignoreCase = true)) {
            return OnChainVerificationResult.MismatchOrRejected("Ethereum transaction reverted or failed (status=$statusHex).")
        }
        val toAddr = txResult["to"]?.jsonPrimitive?.content.orEmpty()
        if (!toAddr.equals(expectedRecipient, ignoreCase = true)) {
            return OnChainVerificationResult.MismatchOrRejected(
                "Ethereum recipient ($toAddr) does not match configured Safeth Ministries address."
            )
        }
        val valueHex = txResult["value"]?.jsonPrimitive?.content.orEmpty().removePrefix("0x").ifBlank { "0" }
        val wei = runCatching { BigInteger(valueHex, 16) }.getOrDefault(BigInteger.ZERO)
        if (wei <= BigInteger.ZERO) {
            return OnChainVerificationResult.MismatchOrRejected("Ethereum transaction value is zero ETH.")
        }
        val ethAmount = BigDecimal(wei).divide(weiPerEth, 8, RoundingMode.DOWN)
        return OnChainVerificationResult.Verified(
            rail = PaymentRail.ETH,
            normalizedTxId = normalizedTxId,
            recipientAddress = expectedRecipient,
            nativeAmountPaidText = "${ethAmount.stripTrailingZeros().toPlainString()} ETH",
            nativeAmountNumeric = ethAmount,
            confirmations = 1,
            memoObserved = "",
            memoMatchedOrder = true,
            explorerUrl = explorerUrl
        )
    }

    fun toPurchaseEntity(
        ownerUid: String,
        order: TokenPurchaseOrder,
        verified: OnChainVerificationResult.Verified,
        spotQuotes: LiveSpotQuotes
    ): TokenPurchaseEntity {
        val spot = spotQuotes.priceFor(verified.rail)
        val usdPaid = if (spot != null && spot > 0.0) {
            verified.nativeAmountNumeric.toDouble() * spot
        } else {
            order.usdAmount
        }
        val effectiveUnitPrice = order.unitPriceUsd.takeIf { it > 0.0 } ?: order.targetToken.referenceUsdPrice
        val computedTokens = if (effectiveUnitPrice > 0.0) {
            usdPaid / effectiveUnitPrice
        } else {
            0.0
        }
        val tokenDisplay = String.format(Locale.US, "%.2f %s", computedTokens, order.targetToken.symbol)
        val statusLabel = if (verified.memoMatchedOrder) {
            "VERIFIED_ON_CHAIN"
        } else {
            "VERIFIED_MEMO_REVIEW"
        }
        return TokenPurchaseEntity(
            id = receiptId(verified.rail, verified.normalizedTxId),
            ownerUid = ownerUid,
            orderReference = order.orderMemo,
            targetToken = order.targetToken.displayName,
            paymentRail = verified.rail.ticker,
            txHash = verified.normalizedTxId,
            recipientAddress = verified.recipientAddress,
            nativeAmountPaid = verified.nativeAmountPaidText,
            tokenAmountDisplay = tokenDisplay,
            usdEstimate = usdPaid,
            confirmations = verified.confirmations,
            status = statusLabel,
            explorerUrl = verified.explorerUrl,
            verifiedAtMillis = System.currentTimeMillis()
        )
    }

    private fun formatBtc(sats: Long): String =
        BigDecimal.valueOf(sats).divide(satsPerBtc, 8, RoundingMode.DOWN).stripTrailingZeros().toPlainString()

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private class HttpNotFoundException : Exception("HTTP 404")

    private fun openExternalHttpsConnection(
        urlString: String,
        allowDirectClearnet: Boolean = false
    ): HttpURLConnection {
        val proxy = activeSocksProxyProvider()
        if (strictTorOnlyProvider() && proxy == null && !allowDirectClearnet) {
            throw IOException("Strict Tor-Only Kill Switch blocked external HTTPS request (start Orbot Tor :9050).")
        }
        val url = URL(urlString)
        return (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
    }

    private fun httpGetHttps(
        urlString: String,
        allowDirectClearnet: Boolean = false
    ): String {
        require(isValidHttpsUrl(urlString)) { "Only HTTPS endpoints are permitted." }
        val conn = openExternalHttpsConnection(urlString, allowDirectClearnet).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json, text/plain")
            setRequestProperty("User-Agent", "DtraQuantumAndroid/14.0")
        }
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) throw HttpNotFoundException()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            readBounded(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPostJsonHttps(urlString: String, payload: String): String {
        require(isValidHttpsUrl(urlString)) { "Only HTTPS endpoints are permitted." }
        val conn = openExternalHttpsConnection(urlString).apply {
            requestMethod = "POST"
            doOutput = true
            instanceFollowRedirects = false
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "DtraQuantumAndroid/14.0")
        }
        return try {
            conn.outputStream.use { os ->
                os.write(payload.toByteArray(StandardCharsets.UTF_8))
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) throw HttpNotFoundException()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            readBounded(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBounded(conn: HttpURLConnection): String {
        val stream = conn.inputStream ?: return ""
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_HTTP_RESPONSE_BYTES) {
                    throw IllegalStateException("Response exceeded size limit")
                }
                out.write(buf, 0, read)
            }
            out.toString(StandardCharsets.UTF_8.name())
        }
    }
}
