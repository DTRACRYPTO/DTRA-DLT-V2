package com.example.dlt

import java.math.BigInteger
import java.security.SecureRandom
import java.text.NumberFormat
import java.util.Locale

data class TeamReserveSummary(
    val transactionCount: Int = 0,
    val totalFeeTenThousandths: Long = 0L, // 10_000 = 1.0000 SAFETH, so 5 = 0.0005 SAFETH
    val teamAddress: String = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS,
    val directSafethTenThousandths: Long = 0L, // Direct micro-SAFETH transfers to team reserve
    val directTokenDeposits: Map<String, BigInteger> = emptyMap(), // Direct whole-unit TREASURY_SEND deposits (SFT, DTRA, SAFETH)
    val directDepositCount: Int = 0
) {
    val totalFeeFormatted: String
        get() = DtraTransactionPolicy.formatTenThousandths(totalFeeTenThousandths)

    val directSafethFormatted: String
        get() = DtraTransactionPolicy.formatTenThousandths(directSafethTenThousandths)

    val directSafethWholeUnits: BigInteger
        get() = directTokenDeposits["SAFETH"] ?: BigInteger.ZERO

    val directSftWholeUnits: BigInteger
        get() = directTokenDeposits["SFT"] ?: BigInteger.ZERO

    val directDtraWholeUnits: BigInteger
        get() = directTokenDeposits["DTRA"] ?: BigInteger.ZERO

    /**
     * Exact combined SAFETH reserve balance = auto 0.0005 fees + direct micro-SAFETH sends
     * + direct whole-unit SAFETH Cash TREASURY_SEND deposits (no Long overflow).
     */
    val totalSafethReserveFormatted: String
        get() {
            val scale = BigInteger.valueOf(10_000L)
            val totalUnits = BigInteger.valueOf(totalFeeTenThousandths)
                .add(BigInteger.valueOf(directSafethTenThousandths))
                .add(directSafethWholeUnits.multiply(scale))
            return DtraTransactionPolicy.formatBigTenThousandths(totalUnits)
        }
}

/**
 * Network-wide transaction policy for DTRA-DLT (© Safeth Ministries):
 *  - Every transaction auto-generates a fresh CSPRNG random `dtra-pq1...` address.
 *  - Every transaction sets aside exactly 0.0005 SAFETH (5 ten-thousandths of a token)
 *    to the Safeth Ministries team reserve vault with zero floating-point drift.
 */
object DtraTransactionPolicy {

    const val TEAM_RESERVE_ADDRESS = "dtra-pq1safeth0005team"
    const val TEAM_FEE_SAFETH = 0.0005
    const val TEAM_FEE_TEN_THOUSANDTHS = 5L // 10_000 = 1.0000 SAFETH
    const val TEAM_FEE_LABEL = "0.0005 SAFETH"
    val PANIC_WIPE_FEE_SFT: BigInteger = BigInteger.ONE
    const val PANIC_WIPE_FEE_LABEL = "1 SFT"

    private val secureRandom = SecureRandom()
    private val randomAddressRegex = Regex("^dtra-pq1[0-9A-Za-z]{6,64}$")

    val FEE_ELIGIBLE_RECORD_TYPES: Set<RecordType> = setOf(
        RecordType.CSV_CONTRIBUTION,
        RecordType.SAFETH_TRANSFER,
        RecordType.ESCROW_LOCK,
        RecordType.ESCROW_RELEASE,
        RecordType.ESCROW_REFUND,
        RecordType.MARKET_LISTING,
        RecordType.NFT_MINT,
        RecordType.NFT_TRANSFER,
        RecordType.BUYER_LICENSE,
        RecordType.TOKEN_MINT,
        RecordType.TOKEN_TRANSFER
    )

    fun isFeeEligible(recordType: RecordType): Boolean = recordType in FEE_ELIGIBLE_RECORD_TYPES

    /**
     * Generates a fresh cryptographically random one-time `dtra-pq1...` address
     * using SecureRandom (64 bits of entropy -> 16 lowercase hex characters).
     */
    fun generateRandomDtraAddress(): String {
        val bytes = ByteArray(8)
        secureRandom.nextBytes(bytes)
        val hex = bytes.joinToString(separator = "") { "%02x".format(it) }
        return "dtra-pq1$hex"
    }

    fun isValidDtraAddress(address: String): Boolean {
        return randomAddressRegex.matches(address.trim())
    }

    /**
     * Formats integer ten-thousandths of SAFETH (10_000 = 1.0000 SAFETH) accurately to 4 decimals.
     */
    fun formatTenThousandths(units: Long): String {
        val isNeg = units < 0L
        val abs = kotlin.math.abs(units)
        val whole = abs / 10_000L
        val frac = abs % 10_000L
        val prefix = if (isNeg) "-" else ""
        return String.format(Locale.US, "%s%d.%04d SAFETH", prefix, whole, frac)
    }

    fun formatBigTenThousandths(units: BigInteger): String {
        val isNeg = units < BigInteger.ZERO
        val abs = units.abs()
        val scale = BigInteger.valueOf(10_000L)
        val whole = abs.divide(scale)
        val frac = abs.remainder(scale).toLong()
        val wholeStr = NumberFormat.getIntegerInstance(Locale.US).format(whole)
        val prefix = if (isNeg) "-" else ""
        return String.format(Locale.US, "%s%s.%04d SAFETH", prefix, wholeStr, frac)
    }

    fun isTeamReserveAddress(address: String?): Boolean {
        return address?.trim()?.equals(TEAM_RESERVE_ADDRESS, ignoreCase = true) == true
    }

    /**
     * Canonical payload metadata tag appended inside signed LedgerRecord payloads so both
     * the fresh random TX address and the 0.0005 SAFETH team reserve are bound to the record's
     * SHA3-256 digest and ML-DSA signature.
     */
    fun buildFeeAndAddressTag(txAddress: String): String {
        val safeAddr = txAddress.trim().ifBlank { generateRandomDtraAddress() }
        return ";tx_addr=$safeAddr;team_fee=0.0005;team_fee_units=$TEAM_FEE_TEN_THOUSANDTHS;team_addr=$TEAM_RESERVE_ADDRESS"
    }

    fun parsePayloadField(payload: String, key: String): String? {
        val prefix = "$key="
        return payload.split(';')
            .firstOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?.trim()
    }

    fun parseTxAddress(record: LedgerRecord): String? {
        if (record.isTampered) return null
        return parsePayloadField(record.payload, "tx_addr")?.takeIf { it.isNotBlank() }
    }

    fun parseTeamFeeUnits(record: LedgerRecord): Long {
        if (record.isTampered) return 0L
        return parsePayloadField(record.payload, "team_fee_units")?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    }

    fun computeTeamReserveSummary(
        blocks: List<LedgerBlock>,
        pendingRecords: List<LedgerRecord> = emptyList(),
        localPrivateFeeUnits: Long = 0L,
        localPrivateTxCount: Int = 0,
        localDirectSafethUnits: Long = 0L,
        localDirectDepositCount: Int = 0
    ): TeamReserveSummary {
        var count = localPrivateTxCount.coerceAtLeast(0)
        var totalUnits = localPrivateFeeUnits.coerceAtLeast(0L)
        var directSafethUnits = localDirectSafethUnits.coerceAtLeast(0L)
        var directCount = localDirectDepositCount.coerceAtLeast(0)
        val directTokens = mutableMapOf<String, BigInteger>()
        val seenIds = HashSet<String>()

        fun process(rec: LedgerRecord) {
            if (!seenIds.add(rec.id)) return
            val units = parseTeamFeeUnits(rec)
            if (units > 0L) {
                count += 1
                totalUnits += units
            }
            if (rec.isTampered) return
            when (rec.recordType) {
                RecordType.SAFETH_TRANSFER -> {
                    val toAddr = parsePayloadField(rec.payload, "to")
                    if (isTeamReserveAddress(toAddr) && rec.contributionCredits > 0L) {
                        directSafethUnits += rec.contributionCredits * 10L
                        directCount += 1
                    }
                }
                RecordType.TREASURY_SEND, RecordType.TOKEN_TRANSFER -> {
                    val toAddr = parsePayloadField(rec.payload, "to")
                    if (isTeamReserveAddress(toAddr)) {
                        val symbol = parsePayloadField(rec.payload, "symbol")?.uppercase(Locale.US) ?: return
                        val amount = parsePayloadField(rec.payload, "amount")
                            ?.let { runCatching { BigInteger(it) }.getOrNull() } ?: return
                        if (amount > BigInteger.ZERO) {
                            directTokens[symbol] = (directTokens[symbol] ?: BigInteger.ZERO).add(amount)
                            directCount += 1
                        }
                    }
                }
                else -> Unit
            }
        }

        for (block in blocks) {
            for (rec in block.records) {
                process(rec)
            }
        }
        for (rec in pendingRecords) {
            process(rec)
        }

        return TeamReserveSummary(
            transactionCount = count,
            totalFeeTenThousandths = totalUnits,
            teamAddress = TEAM_RESERVE_ADDRESS,
            directSafethTenThousandths = directSafethUnits,
            directTokenDeposits = directTokens.toMap(),
            directDepositCount = directCount
        )
    }
}
