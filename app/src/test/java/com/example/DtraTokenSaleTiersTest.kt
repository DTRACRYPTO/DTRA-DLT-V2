package com.example

import com.example.data.TokenPurchaseEntity
import com.example.dlt.DtraTokenSaleTiers
import com.example.dlt.SaleTierStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.BigInteger

class DtraTokenSaleTiersTest {

    private val start = 1_700_000_000_000L
    private val twoWeeks = DtraTokenSaleTiers.TWO_WEEKS_MS
    private val treasury = BigInteger.valueOf(1_000_000L)

    @Test
    fun tierSchedule_startsAtTier1_andAutoSwitchesEveryTwoWeeks() {
        val t1 = DtraTokenSaleTiers.evaluate(start, start + 1_000L, treasury)
        assertEquals(1, t1.activeTier?.spec?.tierNumber)
        assertEquals(2.50, t1.activeTier?.spec?.priceUsd ?: 0.0, 0.0001)
        assertEquals(BigInteger.valueOf(100_000L), t1.tiers[0].allocationTokens)
        assertEquals(BigInteger.valueOf(100_000L), t1.tiers[1].allocationTokens)
        assertEquals(BigInteger.valueOf(100_000L), t1.tiers[2].allocationTokens)
        assertEquals(BigInteger.valueOf(700_000L), t1.tiers[3].allocationTokens)

        val t2 = DtraTokenSaleTiers.evaluate(start, start + twoWeeks, treasury)
        assertEquals(SaleTierStatus.ENDED_TIME, t2.tiers[0].status)
        assertEquals(2, t2.activeTier?.spec?.tierNumber)
        assertEquals(5.00, t2.activeTier?.spec?.priceUsd ?: 0.0, 0.0001)

        val t3 = DtraTokenSaleTiers.evaluate(start, start + twoWeeks * 2, treasury)
        assertEquals(SaleTierStatus.ENDED_TIME, t3.tiers[1].status)
        assertEquals(3, t3.activeTier?.spec?.tierNumber)
        assertEquals(7.50, t3.activeTier?.spec?.priceUsd ?: 0.0, 0.0001)

        val t4 = DtraTokenSaleTiers.evaluate(start, start + twoWeeks * 3, treasury)
        assertEquals(SaleTierStatus.ENDED_TIME, t4.tiers[2].status)
        assertEquals(4, t4.activeTier?.spec?.tierNumber)
        assertEquals(10.00, t4.activeTier?.spec?.priceUsd ?: 0.0, 0.0001)
        assertFalse(t4.isSaleCompleted)

        val ended = DtraTokenSaleTiers.evaluate(start, start + twoWeeks * 4, treasury)
        assertNull(ended.activeTier)
        assertTrue(ended.isSaleCompleted)
        assertEquals(12.34, ended.effectiveDtraPriceUsd(12.34), 0.0001)
    }

    @Test
    fun sellingOutTierAllocation_autoSwitchesEarly() {
        val snap = DtraTokenSaleTiers.evaluate(
            saleStartMillis = start,
            nowMillis = start + 60_000L,
            dtraTreasuryRemaining = treasury,
            totalVerifiedDtraSold = BigDecimal("100000")
        )
        assertEquals(SaleTierStatus.SOLD_OUT, snap.tiers[0].status)
        assertEquals(2, snap.activeTier?.spec?.tierNumber)
        assertEquals(5.00, snap.activeTier?.spec?.priceUsd ?: 0.0, 0.0001)
    }

    @Test
    fun tier4Allocation_leavesRemainingAvailableSupply_andClampsAtZero() {
        val exactFixed = DtraTokenSaleTiers.evaluate(start, start, BigInteger.valueOf(300_000L))
        assertEquals(BigInteger.ZERO, exactFixed.tiers[3].allocationTokens)

        val smaller = DtraTokenSaleTiers.evaluate(start, start, BigInteger.valueOf(250_000L))
        assertEquals(BigInteger.ZERO, smaller.tiers[3].allocationTokens)
    }

    @Test
    fun parseVerifiedDtraSoldTotal_sumsOnlyDtraPurchases() {
        val purchases = listOf(
            TokenPurchaseEntity(
                id = "BTC:1", ownerUid = "u", orderReference = "r1",
                targetToken = "DTRA Token", paymentRail = "BTC", txHash = "a",
                recipientAddress = "bc1", nativeAmountPaid = "0.01 BTC",
                tokenAmountDisplay = "1,250.50 DTRA", usdEstimate = 3126.25,
                confirmations = 3, status = "VERIFIED_ON_CHAIN", explorerUrl = "https://blockstream.info",
                verifiedAtMillis = start
            ),
            TokenPurchaseEntity(
                id = "ETH:2", ownerUid = "u", orderReference = "r2",
                targetToken = "SAFETH Token", paymentRail = "ETH", txHash = "b",
                recipientAddress = "0x", nativeAmountPaid = "0.1 ETH",
                tokenAmountDisplay = "300.00 SFT", usdEstimate = 300.0,
                confirmations = 2, status = "VERIFIED_ON_CHAIN", explorerUrl = "https://etherscan.io",
                verifiedAtMillis = start
            ),
            TokenPurchaseEntity(
                id = "HBAR:3", ownerUid = "u", orderReference = "r3",
                targetToken = "DTRA Token", paymentRail = "HBAR", txHash = "c",
                recipientAddress = "0.0.1", nativeAmountPaid = "100 HBAR",
                tokenAmountDisplay = "10.00 DTRA", usdEstimate = 25.0,
                confirmations = 1, status = "VERIFIED_ON_CHAIN", explorerUrl = "https://hashscan.io",
                verifiedAtMillis = start
            )
        )
        assertEquals(0, BigDecimal("1260.50").compareTo(DtraTokenSaleTiers.parseVerifiedDtraSoldTotal(purchases)))
    }

    @Test
    fun formatCountdown_formatsDaysHoursMinutesSeconds() {
        val ms = ((13L * 86_400L) + (5L * 3_600L) + (42L * 60L) + 9L) * 1_000L
        assertEquals("13d 05h 42m 09s", DtraTokenSaleTiers.formatCountdown(ms))
    }
}
