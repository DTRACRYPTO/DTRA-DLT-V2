package com.example

import com.example.dlt.LiveSpotQuotes
import com.example.dlt.OnChainVerificationResult
import com.example.dlt.PaymentRail
import com.example.dlt.PurchasableToken
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.TreasuryPurchaseConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.Base64

class TokenPurchaseManagerTest {

    // Synthetic test fixtures strictly for unit testing parsers & validators.
    private val sampleBtcAddr = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"
    private val sampleHbarAddr = "0.0.123456"
    private val sampleEthAddr = "0x1111111111111111111111111111111111111111"
    private val sampleOtherEthAddr = "0x2222222222222222222222222222222222222222"
    private val sampleBtcTx = "a".repeat(64)
    private val sampleEthTx = "0x" + "b".repeat(64)
    private val sampleHbarTxAt = "0.0.99999@1700000000.123456789"
    private val sampleHbarTxDash = "0.0.99999-1700000000-123456789"

    @Test
    fun sanitizeConfiguredValue_rejectsBlankAndPlaceholders() {
        assertEquals("", TokenPurchaseManager.sanitizeConfiguredValue(""))
        assertEquals("", TokenPurchaseManager.sanitizeConfiguredValue("   "))
        assertEquals("", TokenPurchaseManager.sanitizeConfiguredValue("YOUR_BTC_ADDRESS"))
        assertEquals("", TokenPurchaseManager.sanitizeConfiguredValue("MY_KEY_HERE"))
        assertEquals("", TokenPurchaseManager.sanitizeConfiguredValue("UNCONFIGURED"))
        assertEquals("", TokenPurchaseManager.sanitizeConfiguredValue("replace_me"))
        assertEquals(sampleBtcAddr, TokenPurchaseManager.sanitizeConfiguredValue("  $sampleBtcAddr  "))
    }

    @Test
    fun validators_acceptValidAndRejectUnsafeInputs() {
        assertTrue(TokenPurchaseManager.isValidBtcAddress(sampleBtcAddr))
        assertTrue(TokenPurchaseManager.isValidBtcAddress("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"))
        assertFalse(TokenPurchaseManager.isValidBtcAddress("not-a-btc-address"))
        assertFalse(TokenPurchaseManager.isValidBtcAddress("bc1../../admin"))

        assertTrue(TokenPurchaseManager.isValidHederaAccountId(sampleHbarAddr))
        assertFalse(TokenPurchaseManager.isValidHederaAccountId("0.0.abc"))
        assertFalse(TokenPurchaseManager.isValidHederaAccountId("0.0.1?x=1"))

        assertTrue(TokenPurchaseManager.isValidEthAddress(sampleEthAddr))
        assertFalse(TokenPurchaseManager.isValidEthAddress("0x1234"))

        assertTrue(TokenPurchaseManager.isValidHttpsUrl("https://checkout.example.com/pay"))
        assertFalse(TokenPurchaseManager.isValidHttpsUrl("http://checkout.example.com/pay"))
        assertFalse(TokenPurchaseManager.isValidHttpsUrl("javascript:alert(1)"))
        assertFalse(TokenPurchaseManager.isValidHttpsUrl("https://checkout.example.com/bad url"))
    }

    @Test
    fun txHashValidationAndNormalization_blocksInjectionAndNormalizesHedera() {
        assertTrue(TokenPurchaseManager.isValidTxHash(PaymentRail.BTC, sampleBtcTx))
        assertFalse(TokenPurchaseManager.isValidTxHash(PaymentRail.BTC, "../$sampleBtcTx"))
        assertFalse(TokenPurchaseManager.isValidTxHash(PaymentRail.BTC, "${sampleBtcTx}?a=1"))

        assertTrue(TokenPurchaseManager.isValidTxHash(PaymentRail.ETH, sampleEthTx))
        assertFalse(TokenPurchaseManager.isValidTxHash(PaymentRail.ETH, "b".repeat(64)))

        assertEquals(sampleHbarTxDash, TokenPurchaseManager.normalizeTxId(PaymentRail.HBAR, sampleHbarTxAt))
        assertEquals(sampleHbarTxDash, TokenPurchaseManager.normalizeTxId(PaymentRail.HBAR, sampleHbarTxDash))
        assertNull(TokenPurchaseManager.normalizeTxId(PaymentRail.HBAR, "0.0.1/../../etc"))

        // Anti-replay ID must match across equivalent formats and casing.
        val id1 = TokenPurchaseManager.receiptId(PaymentRail.BTC, sampleBtcTx.uppercase())
        val id2 = TokenPurchaseManager.receiptId(PaymentRail.BTC, sampleBtcTx.lowercase())
        assertEquals(id1, id2)
    }

    @Test
    fun paymentUriAndHostedCheckoutUrl_buildExpectedFormats() {
        val btcUri = TokenPurchaseManager.buildPaymentUri(
            rail = PaymentRail.BTC,
            address = sampleBtcAddr,
            nativeAmountText = "0.0005",
            memo = "DTRA-ABCD1234-testwallet"
        )
        assertNotNull(btcUri)
        assertTrue(btcUri!!.startsWith("bitcoin:$sampleBtcAddr?"))
        assertTrue(btcUri.contains("amount=0.0005"))
        assertTrue(btcUri.contains("message=DTRA-ABCD1234-testwallet"))

        val ethUri = TokenPurchaseManager.buildPaymentUri(
            rail = PaymentRail.ETH,
            address = sampleEthAddr,
            nativeAmountText = "0.01",
            memo = "DTRA-ABCD1234-testwallet"
        )
        assertEquals("ethereum:$sampleEthAddr@1?value=10000000000000000", ethUri)

        assertNull(TokenPurchaseManager.buildPaymentUri(PaymentRail.HBAR, sampleHbarAddr, "100", "memo"))

        val order = TokenPurchaseManager.buildOrder(
            token = PurchasableToken.DTRA_TOKEN,
            rail = PaymentRail.CARD,
            usdAmount = 50.0,
            buyerWalletAddress = "dtra-pq1testwallet1234",
            config = TreasuryPurchaseConfig(fiatCheckoutUrl = "https://onramp.example.com/guest"),
            quotes = LiveSpotQuotes(),
            orderId = "DEAD1234"
        )
        assertNotNull(order.hostedCheckoutUrl)
        assertTrue(order.hostedCheckoutUrl!!.startsWith("https://onramp.example.com/guest?"))
        assertTrue(order.hostedCheckoutUrl.contains("token=DTRA"))
        assertTrue(order.hostedCheckoutUrl.contains("amountUsd=50.00"))
        assertEquals(5.0, order.estimatedTokenAmount, 0.0001)
        assertEquals(10.0, order.unitPriceUsd, 0.0001)

        // Live dynamic DTRA oracle price override must scale estimatedTokenAmount accurately.
        val oracleOrder = TokenPurchaseManager.buildOrder(
            token = PurchasableToken.DTRA_TOKEN,
            rail = PaymentRail.CARD,
            usdAmount = 50.0,
            buyerWalletAddress = "dtra-pq1testwallet1234",
            config = TreasuryPurchaseConfig(fiatCheckoutUrl = "https://onramp.example.com/guest"),
            quotes = LiveSpotQuotes(),
            orderId = "DEAD9999",
            unitPriceUsdOverride = 12.50
        )
        assertEquals(12.50, oracleOrder.unitPriceUsd, 0.0001)
        assertEquals(4.0, oracleOrder.estimatedTokenAmount, 0.0001)

        // Reject insecure HTTP checkout URL.
        val insecureOrder = TokenPurchaseManager.buildOrder(
            token = PurchasableToken.SAFETH_CASH,
            rail = PaymentRail.CARD,
            usdAmount = 25.0,
            buyerWalletAddress = "dtra-pq1test",
            config = TreasuryPurchaseConfig(fiatCheckoutUrl = "http://insecure.example.com/pay"),
            quotes = LiveSpotQuotes(),
            orderId = "BEEF5678"
        )
        assertNull(insecureOrder.hostedCheckoutUrl)
        assertEquals(250.0, insecureOrder.estimatedTokenAmount, 0.0001)
    }

    @Test
    fun cashApp_validationNoteAndOrderLink_requireFullWalletAddress() {
        assertTrue(TokenPurchaseManager.isValidCashAppTag("\$Safeth"))
        assertFalse(TokenPurchaseManager.isValidCashAppTag("Safeth"))
        assertFalse(TokenPurchaseManager.isValidCashAppTag("\$Safeth/../../bad"))
        assertFalse(TokenPurchaseManager.isValidCashAppTag("\$"))

        val buyerWallet = "dtra-pq1fullbuyeraddress987654"
        val order = TokenPurchaseManager.buildOrder(
            token = PurchasableToken.SAFETH_TOKEN,
            rail = PaymentRail.CASH_APP,
            usdAmount = 25.0,
            buyerWalletAddress = buyerWallet,
            config = TreasuryPurchaseConfig(),
            quotes = LiveSpotQuotes(),
            orderId = "CAFE1234"
        )
        assertEquals("\$Safeth", order.recipientAddress)
        assertEquals("https://cash.app/\$Safeth/25.00", order.cashAppPayUrl)
        val note = requireNotNull(order.cashAppPaymentNote)
        assertTrue(note.contains(buyerWallet))
        assertTrue(note.contains("SFT"))
        assertTrue(note.contains("CAFE1234"))
        assertEquals(25.0, order.estimatedTokenAmount, 0.0001)
    }

    @Test
    fun verifyOnChainPayment_returnsConfigMissingWhenTreasuryEmpty() = runTest {
        val result = TokenPurchaseManager.verifyOnChainPayment(
            rail = PaymentRail.BTC,
            rawTxInput = sampleBtcTx,
            expectedOrderMemo = "DTRA-1234",
            config = TreasuryPurchaseConfig()
        )
        assertTrue(result is OnChainVerificationResult.ConfigurationMissing)
        assertEquals("SAFETH_TREASURY_BTC_ADDRESS", (result as OnChainVerificationResult.ConfigurationMissing).secretName)
    }

    @Test
    fun parseBitcoinTxJson_handlesConfirmedPendingAndWrongRecipient() {
        val confirmedJson = """
            {
              "vout": [
                {"scriptpubkey_address": "bc1qotheraddress", "value": 10000},
                {"scriptpubkey_address": "$sampleBtcAddr", "value": 250000}
              ],
              "status": {"confirmed": true, "block_height": 870000}
            }
        """.trimIndent()
        val verified = TokenPurchaseManager.parseBitcoinTxJson(
            body = confirmedJson,
            normalizedTxId = sampleBtcTx,
            expectedRecipient = sampleBtcAddr,
            tipHeight = 870002,
            explorerUrl = "https://blockstream.info/tx/$sampleBtcTx"
        )
        assertTrue(verified is OnChainVerificationResult.Verified)
        val v = verified as OnChainVerificationResult.Verified
        assertEquals("0.0025 BTC", v.nativeAmountPaidText)
        assertEquals(3, v.confirmations)

        val mempoolJson = """
            {
              "vout": [{"scriptpubkey_address": "$sampleBtcAddr", "value": 50000}],
              "status": {"confirmed": false}
            }
        """.trimIndent()
        val pending = TokenPurchaseManager.parseBitcoinTxJson(mempoolJson, sampleBtcTx, sampleBtcAddr, null, "https://blockstream.info/tx/$sampleBtcTx")
        assertTrue(pending is OnChainVerificationResult.PendingConfirmation)

        val wrongJson = """
            {
              "vout": [{"scriptpubkey_address": "bc1qwrongaddr", "value": 50000}],
              "status": {"confirmed": true, "block_height": 870000}
            }
        """.trimIndent()
        val mismatch = TokenPurchaseManager.parseBitcoinTxJson(wrongJson, sampleBtcTx, sampleBtcAddr, 870000, "https://blockstream.info/tx/$sampleBtcTx")
        assertTrue(mismatch is OnChainVerificationResult.MismatchOrRejected)
    }

    @Test
    fun parseHederaTxJson_handlesSuccessMemoMatchAndFailure() {
        val memoB64 = Base64.getEncoder().encodeToString("DTRA-ORDER1-wallet".toByteArray(StandardCharsets.UTF_8))
        val successJson = """
            {
              "transactions": [
                {
                  "result": "SUCCESS",
                  "memo_base64": "$memoB64",
                  "transfers": [
                    {"account": "0.0.99999", "amount": -1500000000},
                    {"account": "$sampleHbarAddr", "amount": 1500000000}
                  ]
                }
              ]
            }
        """.trimIndent()
        val verified = TokenPurchaseManager.parseHederaTxJson(
            body = successJson,
            normalizedTxId = sampleHbarTxDash,
            expectedRecipient = sampleHbarAddr,
            expectedOrderMemo = "DTRA-ORDER1-wallet",
            explorerUrl = "https://hashscan.io/mainnet/transaction/$sampleHbarTxDash",
            base64Decoder = { String(Base64.getDecoder().decode(it), StandardCharsets.UTF_8) }
        )
        assertTrue(verified is OnChainVerificationResult.Verified)
        val v = verified as OnChainVerificationResult.Verified
        assertEquals(0, v.nativeAmountNumeric.compareTo(BigDecimal("15")))
        assertEquals("15 HBAR", v.nativeAmountPaidText)
        assertTrue(v.memoMatchedOrder)

        val mismatchMemo = TokenPurchaseManager.parseHederaTxJson(
            body = successJson,
            normalizedTxId = sampleHbarTxDash,
            expectedRecipient = sampleHbarAddr,
            expectedOrderMemo = "DTRA-DIFFERENT",
            explorerUrl = "https://hashscan.io/mainnet/transaction/$sampleHbarTxDash",
            base64Decoder = { String(Base64.getDecoder().decode(it), StandardCharsets.UTF_8) }
        ) as OnChainVerificationResult.Verified
        assertFalse(mismatchMemo.memoMatchedOrder)

        val failedJson = """{"transactions":[{"result":"INSUFFICIENT_PAYER_BALANCE","transfers":[]}]}"""
        val rejected = TokenPurchaseManager.parseHederaTxJson(
            failedJson, sampleHbarTxDash, sampleHbarAddr, "", "https://hashscan.io",
            base64Decoder = { String(Base64.getDecoder().decode(it), StandardCharsets.UTF_8) }
        )
        assertTrue(rejected is OnChainVerificationResult.MismatchOrRejected)
    }

    @Test
    fun parseEthereumTxJson_handlesSuccessRevertAndWrongRecipient() {
        val okReceipt = """{"jsonrpc":"2.0","id":1,"result":{"status":"0x1"}}"""
        val okTx = """{"jsonrpc":"2.0","id":2,"result":{"to":"$sampleEthAddr","value":"0x2386f26fc10000"}}""" // 0.01 ETH
        val verified = TokenPurchaseManager.parseEthereumTxJson(
            receiptBody = okReceipt,
            txBody = okTx,
            normalizedTxId = sampleEthTx,
            expectedRecipient = sampleEthAddr,
            explorerUrl = "https://etherscan.io/tx/$sampleEthTx"
        )
        assertTrue(verified is OnChainVerificationResult.Verified)
        assertEquals("0.01 ETH", (verified as OnChainVerificationResult.Verified).nativeAmountPaidText)

        val revertedReceipt = """{"jsonrpc":"2.0","id":1,"result":{"status":"0x0"}}"""
        assertTrue(
            TokenPurchaseManager.parseEthereumTxJson(revertedReceipt, okTx, sampleEthTx, sampleEthAddr, "https://etherscan.io")
                is OnChainVerificationResult.MismatchOrRejected
        )

        val wrongToTx = """{"jsonrpc":"2.0","id":2,"result":{"to":"$sampleOtherEthAddr","value":"0x2386f26fc10000"}}"""
        assertTrue(
            TokenPurchaseManager.parseEthereumTxJson(okReceipt, wrongToTx, sampleEthTx, sampleEthAddr, "https://etherscan.io")
                is OnChainVerificationResult.MismatchOrRejected
        )

        val pendingReceipt = """{"jsonrpc":"2.0","id":1,"result":null}"""
        assertTrue(
            TokenPurchaseManager.parseEthereumTxJson(pendingReceipt, okTx, sampleEthTx, sampleEthAddr, "https://etherscan.io")
                is OnChainVerificationResult.PendingConfirmation
        )
    }
}
