package com.example.dlt.contracts

import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.LaunchedTokenState
import com.example.dlt.LedgerBlock
import com.example.dlt.RecordType
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.Locale

enum class DexOrderStatus {
    OPEN,
    FILLED,
    CANCELLED
}

enum class DexQuoteCurrency(val symbol: String, val label: String) {
    SAFETH("SAFETH", "SAFETH Cash"),
    USD("USD", "USD (SAFETH settled)"),
    DTRA("DTRA", "DTRA Token");

    companion object {
        fun fromRaw(raw: String?): DexQuoteCurrency {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.symbol == clean } ?: SAFETH
        }
    }
}

data class DexOrderListing(
    val orderId: String,
    val symbol: String,
    val tokenName: String,
    val issuerName: String,
    val contractAddress: String,
    val initialAmount: BigInteger,
    val remainingAmount: BigInteger,
    val requestedPriceText: String,
    val requestedPriceDecimal: Double,
    val quoteCurrency: String,
    val settlementQuoteSymbol: String,
    val sellerAddress: String,
    val sellerName: String,
    val sellerKeySha3: String,
    val isTreasuryBacked: Boolean,
    val memo: String,
    val roundNumber: Long,
    val createdAtMillis: Long,
    val status: DexOrderStatus
) {
    val filledAmount: BigInteger
        get() = initialAmount.subtract(remainingAmount).max(BigInteger.ZERO)

    val totalQuoteAmountWhole: BigInteger
        get() = DtraHashDeltaDex.computeSettlementQuoteAmount(
            quantity = remainingAmount.max(BigInteger.ONE),
            requestedPriceText = requestedPriceText,
            quoteCurrency = quoteCurrency
        ) ?: BigInteger.ZERO

    val estimatedUsdPerToken: Double
        get() = DtraHashDeltaDex.estimateUsdPerToken(
            requestedPriceDecimal = requestedPriceDecimal,
            quoteCurrency = quoteCurrency,
            dtraUsdPrice = DtraPriceOracle.DTRA_BASE_USD
        )
}

sealed interface DexOrderValidationResult {
    data class Allowed(
        val orderId: String,
        val symbol: String,
        val tokenName: String,
        val amount: BigInteger,
        val requestedPriceText: String,
        val requestedPriceDecimal: Double,
        val quoteCurrency: String,
        val settlementQuoteSymbol: String,
        val totalSettlementQuote: BigInteger,
        val sellerAddress: String,
        val isTreasuryBacked: Boolean
    ) : DexOrderValidationResult

    data class Rejected(val reason: String) : DexOrderValidationResult
}

sealed interface DexFillValidationResult {
    data class Allowed(
        val order: DexOrderListing,
        val fillAmount: BigInteger,
        val quotePaymentAmount: BigInteger,
        val settlementQuoteSymbol: String,
        val buyerAddress: String,
        val buyerIsAdminTreasury: Boolean
    ) : DexFillValidationResult

    data class Rejected(val reason: String) : DexFillValidationResult
}

object DtraHashDeltaDex {
    const val GITHUB_REPO_URL = "https://github.com/DTRACRYPTO/Hashdelta"
    const val GITHUB_PAGES_DEX_URL = "https://dtracrypto.github.io/Hashdelta/"
    const val DEX_CONTRACT_ADDRESS = "0.0.1464649-HDLT"

    fun generateOrderId(symbol: String): String {
        val cleanSym = symbol.trim().uppercase(Locale.US).take(8).ifBlank { "TKN" }
        val suffix = DtraTransactionPolicy.generateRandomDtraAddress().takeLast(6).uppercase(Locale.US)
        return "HDLT-$cleanSym-$suffix-${System.currentTimeMillis().toString().takeLast(4)}"
    }

    fun normalizePositiveDecimalText(raw: String): Pair<String, BigDecimal>? {
        val cleaned = raw.trim().replace("$", "").replace(",", "").replace("_", "")
        if (cleaned.isEmpty()) return null
        val bd = runCatching { BigDecimal(cleaned) }.getOrNull() ?: return null
        if (bd <= BigDecimal.ZERO) return null
        val stripped = bd.stripTrailingZeros()
        val display = if (stripped.scale() <= 0) stripped.toPlainString() else stripped.toPlainString()
        return display to bd
    }

    fun settlementSymbolForQuote(quoteCurrency: String): String {
        return when (quoteCurrency.trim().uppercase(Locale.US)) {
            "DTRA" -> DtraTokenRegistry.DTRA_TOKEN.symbol
            else -> DtraTokenRegistry.SAFETH_CASH.symbol
        }
    }

    fun computeSettlementQuoteAmount(
        quantity: BigInteger,
        requestedPriceText: String,
        quoteCurrency: String
    ): BigInteger? {
        if (quantity <= BigInteger.ZERO) return null
        val (_, priceDec) = normalizePositiveDecimalText(requestedPriceText) ?: return null
        val rawTotal = when (quoteCurrency.trim().uppercase(Locale.US)) {
            "USD" -> {
                // SAFETH Cash = $0.10 USD -> 1 USD = 10 SAFETH
                BigDecimal(quantity)
                    .multiply(priceDec)
                    .multiply(BigDecimal("10"))
            }
            else -> {
                BigDecimal(quantity).multiply(priceDec)
            }
        }
        return rawTotal.setScale(0, RoundingMode.CEILING).toBigInteger().max(BigInteger.ONE)
    }

    fun estimateUsdPerToken(
        requestedPriceDecimal: Double,
        quoteCurrency: String,
        dtraUsdPrice: Double = DtraPriceOracle.DTRA_BASE_USD
    ): Double {
        if (!requestedPriceDecimal.isFinite() || requestedPriceDecimal <= 0.0) return 0.0
        return when (quoteCurrency.trim().uppercase(Locale.US)) {
            "USD" -> requestedPriceDecimal
            "DTRA" -> requestedPriceDecimal * dtraUsdPrice
            else -> requestedPriceDecimal * DtraPriceOracle.SAFETH_CASH_PEG_USD
        }
    }

    fun buildDexListPayload(
        orderId: String,
        symbol: String,
        amount: BigInteger,
        requestedPriceText: String,
        quoteCurrency: String,
        sellerAddress: String,
        sellerName: String,
        sellerKeySha3: String,
        isTreasuryBacked: Boolean,
        memo: String
    ): String {
        val cleanMemo = memo.trim().replace(";", ",").replace("\n", " ").take(100)
        val cleanSellerName = sellerName.trim().replace(";", ",").take(40).ifBlank { "DTRA Peer" }
        val cleanPrice = requestedPriceText.trim().replace(";", "")
        val quoteSym = DexQuoteCurrency.fromRaw(quoteCurrency).symbol
        val settleSym = settlementSymbolForQuote(quoteSym)
        return "order_id=${orderId.trim()};" +
            "symbol=${symbol.trim().uppercase(Locale.US)};" +
            "amount=$amount;" +
            "price=$cleanPrice;" +
            "quote=$quoteSym;" +
            "settle_quote=$settleSym;" +
            "seller_addr=${sellerAddress.trim()};" +
            "seller_name=$cleanSellerName;" +
            "seller_key_sha3=${sellerKeySha3.trim().lowercase(Locale.US)};" +
            "treasury_backed=$isTreasuryBacked;" +
            "memo=$cleanMemo"
    }

    fun buildDexFillPayload(
        orderId: String,
        symbol: String,
        fillAmount: BigInteger,
        quoteAmount: BigInteger,
        settlementQuoteSymbol: String,
        buyerAddress: String,
        sellerAddress: String,
        buyerIsAdminTreasury: Boolean
    ): String {
        return "order_id=${orderId.trim()};" +
            "symbol=${symbol.trim().uppercase(Locale.US)};" +
            "fill_amount=$fillAmount;" +
            "quote_amount=$quoteAmount;" +
            "settle_quote=${settlementQuoteSymbol.trim().uppercase(Locale.US)};" +
            "buyer_addr=${buyerAddress.trim()};" +
            "seller_addr=${sellerAddress.trim()};" +
            "buyer_treasury=$buyerIsAdminTreasury"
    }

    fun buildDexCancelPayload(
        orderId: String,
        symbol: String,
        sellerAddress: String
    ): String {
        return "order_id=${orderId.trim()};" +
            "symbol=${symbol.trim().uppercase(Locale.US)};" +
            "seller_addr=${sellerAddress.trim()}"
    }

    fun validateListOrderRequest(
        symbol: String,
        rawQuantityText: String,
        rawRequestedPriceText: String,
        quoteCurrency: String,
        sellerAddress: String,
        availableBalance: BigInteger,
        tokenState: LaunchedTokenState?,
        isAdminTreasuryListing: Boolean
    ): DexOrderValidationResult {
        val spec = tokenState?.spec
            ?: return DexOrderValidationResult.Rejected("Token '$symbol' is not available on DTRA yet.")
        if (!tokenState.isLaunched) {
            return DexOrderValidationResult.Rejected("Launch ${spec.symbol} before listing it on HashDelta DEX.")
        }
        val cleanSeller = sellerAddress.trim()
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanSeller)) {
            return DexOrderValidationResult.Rejected("Wallet address is still initializing.")
        }
        val qty = DtraTokenRegistry.parsePositiveWholeAmount(rawQuantityText)
            ?: return DexOrderValidationResult.Rejected("Enter a positive whole-number quantity to list.")
        if (qty > availableBalance) {
            return DexOrderValidationResult.Rejected(
                "Insufficient ${spec.symbol} balance (${DtraTokenRegistry.formatWholeUnits(availableBalance)} available)."
            )
        }
        val (priceText, priceDec) = normalizePositiveDecimalText(rawRequestedPriceText)
            ?: return DexOrderValidationResult.Rejected("Enter a valid positive price per token.")
        val normalizedQuote = DexQuoteCurrency.fromRaw(quoteCurrency).symbol
        val settleSym = settlementSymbolForQuote(normalizedQuote)
        if (spec.symbol.equals(settleSym, ignoreCase = true)) {
            return DexOrderValidationResult.Rejected(
                "Cannot quote ${spec.symbol} against itself. Choose ${if (settleSym == "SAFETH") "DTRA" else "SAFETH"} as quote currency."
            )
        }
        val totalSettlement = computeSettlementQuoteAmount(qty, priceText, normalizedQuote)
            ?: return DexOrderValidationResult.Rejected("Could not compute settlement total for requested price.")
        return DexOrderValidationResult.Allowed(
            orderId = generateOrderId(spec.symbol),
            symbol = spec.symbol,
            tokenName = spec.displayName,
            amount = qty,
            requestedPriceText = priceText,
            requestedPriceDecimal = priceDec.toDouble(),
            quoteCurrency = normalizedQuote,
            settlementQuoteSymbol = settleSym,
            totalSettlementQuote = totalSettlement,
            sellerAddress = cleanSeller,
            isTreasuryBacked = isAdminTreasuryListing
        )
    }

    fun validateFillOrderRequest(
        order: DexOrderListing,
        rawFillQuantityText: String,
        buyerAddress: String,
        buyerBalances: Map<String, BigInteger>,
        isBuyerTokenAdmin: Boolean,
        nativeTokenStates: List<LaunchedTokenState>
    ): DexFillValidationResult {
        if (order.status != DexOrderStatus.OPEN || order.remainingAmount <= BigInteger.ZERO) {
            return DexFillValidationResult.Rejected("Order ${order.orderId} is no longer open.")
        }
        val cleanBuyer = buyerAddress.trim()
        if (!DtraTransactionPolicy.isValidDtraAddress(cleanBuyer)) {
            return DexFillValidationResult.Rejected("Buyer wallet address is still initializing.")
        }
        if (cleanBuyer.equals(order.sellerAddress, ignoreCase = true)) {
            return DexFillValidationResult.Rejected("Cannot fill your own order. Tap Cancel to return tokens.")
        }
        val fillQty = if (rawFillQuantityText.isBlank()) {
            order.remainingAmount
        } else {
            DtraTokenRegistry.parsePositiveWholeAmount(rawFillQuantityText)
                ?: return DexFillValidationResult.Rejected("Enter a positive whole quantity to buy.")
        }
        if (fillQty > order.remainingAmount) {
            return DexFillValidationResult.Rejected(
                "Only ${DtraTokenRegistry.formatWholeUnits(order.remainingAmount)} ${order.symbol} remaining on this order."
            )
        }
        val settleSym = order.settlementQuoteSymbol
        val paymentAmt = computeSettlementQuoteAmount(
            quantity = fillQty,
            requestedPriceText = order.requestedPriceText,
            quoteCurrency = order.quoteCurrency
        ) ?: return DexFillValidationResult.Rejected("Invalid order price.")

        val buyerPeerBal = buyerBalances[settleSym] ?: BigInteger.ZERO
        val quoteTokenState = nativeTokenStates.find { it.spec.symbol.equals(settleSym, ignoreCase = true) }
        val useAdminTreasuryForQuote = isBuyerTokenAdmin &&
            buyerPeerBal < paymentAmt &&
            quoteTokenState?.isLaunched == true &&
            quoteTokenState.treasuryBalance >= paymentAmt

        if (!useAdminTreasuryForQuote && buyerPeerBal < paymentAmt) {
            return DexFillValidationResult.Rejected(
                "Insufficient $settleSym to fill order (need ${DtraTokenRegistry.formatWholeUnits(paymentAmt)} $settleSym, have ${DtraTokenRegistry.formatWholeUnits(buyerPeerBal)})."
            )
        }
        return DexFillValidationResult.Allowed(
            order = order,
            fillAmount = fillQty,
            quotePaymentAmount = paymentAmt,
            settlementQuoteSymbol = settleSym,
            buyerAddress = cleanBuyer,
            buyerIsAdminTreasury = useAdminTreasuryForQuote
        )
    }

    fun deriveOrderBook(
        blocks: List<LedgerBlock>,
        allTokenStates: List<LaunchedTokenState>
    ): List<DexOrderListing> {
        val sortedBlocks = blocks.sortedWith(
            compareBy<LedgerBlock> { it.index }
                .thenBy { it.consensusTimestampMillis }
                .thenBy { it.blockHash }
        )
        val specsBySymbol = allTokenStates.associate { it.spec.symbol.uppercase(Locale.US) to it.spec }
        val ordersById = linkedMapOf<String, DexOrderListing>()

        for (block in sortedBlocks) {
            for (rec in block.records.sortedBy { it.merkleIndex }) {
                if (rec.isTampered) continue
                when (rec.recordType) {
                    RecordType.DEX_ORDER_LIST -> {
                        val orderId = DtraTokenRegistry.parsePayloadField(rec.payload, "order_id")?.trim()
                            ?.takeIf { it.isNotEmpty() } ?: rec.id
                        if (orderId in ordersById) continue
                        val symbol = DtraTokenRegistry.parsePayloadField(rec.payload, "symbol")?.trim()
                            ?.uppercase(Locale.US) ?: continue
                        val amount = DtraTokenRegistry.parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO } ?: continue
                        val rawPrice = DtraTokenRegistry.parsePayloadField(rec.payload, "price").orEmpty()
                        val (priceText, priceDec) = normalizePositiveDecimalText(rawPrice) ?: continue
                        val quote = DexQuoteCurrency.fromRaw(
                            DtraTokenRegistry.parsePayloadField(rec.payload, "quote")
                        ).symbol
                        val settleQuote = DtraTokenRegistry.parsePayloadField(rec.payload, "settle_quote")
                            ?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
                            ?: settlementSymbolForQuote(quote)
                        val sellerAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "seller_addr")?.trim()
                            ?: continue
                        if (!DtraTransactionPolicy.isValidDtraAddress(sellerAddr)) continue
                        val sellerName = DtraTokenRegistry.parsePayloadField(rec.payload, "seller_name")?.trim()
                            ?.takeIf { it.isNotEmpty() } ?: rec.signerNodeName
                        val sellerKeySha3 = DtraTokenRegistry.parsePayloadField(rec.payload, "seller_key_sha3")
                            ?.trim()?.lowercase(Locale.US).orEmpty()
                        val treasuryBacked = DtraTokenRegistry.parsePayloadField(rec.payload, "treasury_backed")
                            ?.equals("true", ignoreCase = true) == true
                        val memo = DtraTokenRegistry.parsePayloadField(rec.payload, "memo").orEmpty()
                        val spec = specsBySymbol[symbol]
                        ordersById[orderId] = DexOrderListing(
                            orderId = orderId,
                            symbol = symbol,
                            tokenName = spec?.displayName ?: symbol,
                            issuerName = spec?.issuerName ?: sellerName,
                            contractAddress = spec?.contractAddress ?: "0.0.1464649-TKN-$symbol",
                            initialAmount = amount,
                            remainingAmount = amount,
                            requestedPriceText = priceText,
                            requestedPriceDecimal = priceDec.toDouble(),
                            quoteCurrency = quote,
                            settlementQuoteSymbol = settleQuote,
                            sellerAddress = sellerAddr,
                            sellerName = sellerName,
                            sellerKeySha3 = sellerKeySha3,
                            isTreasuryBacked = treasuryBacked,
                            memo = memo,
                            roundNumber = block.consensusRound,
                            createdAtMillis = rec.timestampMillis,
                            status = DexOrderStatus.OPEN
                        )
                    }
                    RecordType.DEX_ORDER_FILL -> {
                        val orderId = DtraTokenRegistry.parsePayloadField(rec.payload, "order_id")?.trim()
                            ?: continue
                        val existing = ordersById[orderId] ?: continue
                        if (existing.status != DexOrderStatus.OPEN || existing.remainingAmount <= BigInteger.ZERO) continue
                        val fillAmt = DtraTokenRegistry.parsePayloadField(rec.payload, "fill_amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() }
                            ?.takeIf { it > BigInteger.ZERO && it <= existing.remainingAmount } ?: continue
                        val buyerAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "buyer_addr")?.trim()
                            ?: continue
                        if (buyerAddr.equals(existing.sellerAddress, ignoreCase = true)) continue
                        val nextRem = existing.remainingAmount.subtract(fillAmt)
                        ordersById[orderId] = existing.copy(
                            remainingAmount = nextRem,
                            status = if (nextRem == BigInteger.ZERO) DexOrderStatus.FILLED else DexOrderStatus.OPEN
                        )
                    }
                    RecordType.DEX_ORDER_CANCEL -> {
                        val orderId = DtraTokenRegistry.parsePayloadField(rec.payload, "order_id")?.trim()
                            ?: continue
                        val existing = ordersById[orderId] ?: continue
                        if (existing.status != DexOrderStatus.OPEN) continue
                        val sellerAddr = DtraTokenRegistry.parsePayloadField(rec.payload, "seller_addr")?.trim()
                            ?: continue
                        if (!sellerAddr.equals(existing.sellerAddress, ignoreCase = true)) continue
                        ordersById[orderId] = existing.copy(
                            remainingAmount = BigInteger.ZERO,
                            status = DexOrderStatus.CANCELLED
                        )
                    }
                    else -> Unit
                }
            }
        }

        return ordersById.values.sortedWith(
            compareBy<DexOrderListing> { it.status != DexOrderStatus.OPEN }
                .thenBy { it.estimatedUsdPerToken }
                .thenByDescending { it.createdAtMillis }
        )
    }
}
