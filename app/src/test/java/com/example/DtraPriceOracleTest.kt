package com.example

import com.example.crypto.PqcSignatureAlgorithm
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DtraDemandRegime
import com.example.dlt.DtraPriceOracle
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.LaunchedTokenState
import com.example.dlt.LedgerBlock
import com.example.dlt.LedgerRecord
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class DtraPriceOracleTest {

    private val adminAddr = "dtra-pq1adminwallet0000"
    private val peerA = "dtra-pq1peeralice1111"
    private val peerB = "dtra-pq1peerbob22222"

    @Test
    fun baselineOracle_fixesSafethCashAndSafethToken_andStartsDtraAtTenDollarsEvenWithSeededListings() {
        val baseStates = DtraTokenRegistry.deriveTokenStates(emptyList())
        val idleSeededItem = MarketplaceItem(
            id = "mkt_prod_01",
            title = "Sample OLED TV",
            description = "Seeded sample",
            category = "Electronics",
            priceMicroSafeth = 1500L,
            sellerName = "Demo",
            sellerAddress = adminAddr,
            sellerPgpKeyId = "0xDEMO",
            nftTokenId = "DTRA-PROD-0001",
            nftImagePath = "",
            nftImageSha3 = "a".repeat(64),
            nftSignaturePrefix = "MLDSA65",
            status = ListingStatus.AVAILABLE,
            createdAtMillis = 1000L
        )

        val oracle = DtraPriceOracle.compute(
            tokenStates = baseStates,
            blocks = emptyList(),
            marketplaceItems = listOf(idleSeededItem),
            escrows = emptyList(),
            adminWalletAddresses = setOf(adminAddr)
        )

        assertEquals(0.10, oracle.safethCashUsd, 0.0001)
        assertEquals(1.00, oracle.safethTokenUsd, 0.0001)
        assertEquals(10.00, oracle.dtraTokenUsd, 0.0001)
        assertEquals(DtraDemandRegime.BALANCED, oracle.demandRegime)
        assertEquals(0, oracle.activeUserMarketDemandCount)
        assertEquals("$10.00", oracle.formatSafethMicroAsUsd(100_000L)) // 100.000 SAFETH * $0.10 = $10.00
    }

    @Test
    fun dtraPrice_risesOnDemandFromTreasurySendsPeerTransfersAndUserMarketListings() {
        val treasurySendRec = record(
            id = "rec_send_1",
            type = RecordType.TREASURY_SEND,
            payload = "symbol=DTRA;amount=500000;to=$peerA;from=$adminAddr"
        )
        val peerTransferRec = record(
            id = "rec_p2p_1",
            type = RecordType.TOKEN_TRANSFER,
            payload = "symbol=DTRA;amount=50000;from=$peerA;to=$peerB"
        )
        val blocks = listOf(block(index = 3, records = listOf(treasurySendRec, peerTransferRec)))

        val launchedDtra = LaunchedTokenState(
            spec = DtraTokenRegistry.DTRA_TOKEN,
            isLaunched = true,
            launchRound = 2L,
            launchTimestampMillis = 1000L,
            launchTxId = "tx_launch_dtra",
            currentSupply = DtraTokenRegistry.DTRA_TOKEN.genesisSupply,
            mintCount = 1,
            distributedSupply = BigInteger.valueOf(500_000L)
        )
        val userListing = MarketplaceItem(
            id = "mkt_user_99",
            title = "Custom Collectible Coin",
            description = "User listed item",
            category = "Collectibles",
            priceMicroSafeth = 100_000L,
            sellerName = "Alice",
            sellerAddress = peerA,
            sellerPgpKeyId = "0xALICE",
            nftTokenId = "DTRA-IMG-0010-ABCDEF",
            nftImagePath = "",
            nftImageSha3 = "b".repeat(64),
            nftSignaturePrefix = "MLDSA65",
            status = ListingStatus.AVAILABLE,
            createdAtMillis = 2000L,
            sellerUid = "uid_alice"
        )

        val oracle = DtraPriceOracle.compute(
            tokenStates = listOf(launchedDtra),
            blocks = blocks,
            marketplaceItems = listOf(userListing),
            escrows = emptyList(),
            adminWalletAddresses = setOf(adminAddr)
        )

        assertTrue("DTRA should rise above $10.00 baseline under demand, was ${oracle.dtraTokenUsd}", oracle.dtraTokenUsd > 10.00)
        assertEquals(0.10, oracle.safethCashUsd, 0.0001)
        assertEquals(1.00, oracle.safethTokenUsd, 0.0001)
        assertEquals(1, oracle.activeUserMarketDemandCount)
        assertTrue(oracle.demandRegime == DtraDemandRegime.HIGH_DEMAND || oracle.demandRegime == DtraDemandRegime.ACCUMULATION)
    }

    @Test
    fun dtraPrice_dropsBelowBaselineOnTreasuryReturnSupplySurplus() {
        val returnRec = record(
            id = "rec_return_1",
            type = RecordType.TOKEN_TRANSFER,
            payload = "symbol=DTRA;amount=250000;from=$peerA;to=$adminAddr"
        )
        val blocks = listOf(block(index = 4, records = listOf(returnRec)))
        val baseStates = DtraTokenRegistry.deriveTokenStates(emptyList())

        val oracle = DtraPriceOracle.compute(
            tokenStates = baseStates,
            blocks = blocks,
            marketplaceItems = emptyList(),
            escrows = emptyList(),
            adminWalletAddresses = setOf(adminAddr)
        )

        assertTrue("DTRA should drop below $10.00 when tokens return to treasury, was ${oracle.dtraTokenUsd}", oracle.dtraTokenUsd < 10.00)
        assertTrue("DTRA must never drop below $1.00 floor", oracle.dtraTokenUsd >= DtraPriceOracle.DTRA_MIN_USD)
        assertEquals(DtraDemandRegime.SUPPLY_SURPLUS, oracle.demandRegime)
    }

    private fun record(id: String, type: RecordType, payload: String): LedgerRecord = LedgerRecord(
        id = id,
        blockIndex = 3,
        recordType = type,
        dataSource = DataSourcePlatform.SYSTEM,
        subject = "oracle-test",
        payload = payload,
        payloadSha3 = "c".repeat(64),
        rowCount = 1,
        dataBytes = 64L,
        contributionCredits = 0L,
        sanitizedColumns = "symbol,amount",
        signerNodeId = "node-1",
        signerNodeName = "Node 1",
        pqcAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
        signatureBase64 = "c2lnbmF0dXJlX3Rlc3RfZGF0YQ==",
        timestampMillis = 1_000L,
        merkleIndex = 0
    )

    private fun block(index: Int, records: List<LedgerRecord>): LedgerBlock = LedgerBlock(
        index = index,
        consensusRound = index.toLong(),
        previousHash = "0".repeat(64),
        otherParentHash = "1".repeat(64),
        merkleRoot = "2".repeat(64),
        blockHash = "3".repeat(64),
        proposerNodeId = "node-1",
        proposerNodeName = "Node 1",
        quorumVotes = emptyList(),
        kemEnvelopeDigest = "4".repeat(64),
        kemEncapsulationBytes = 1088,
        timestampMillis = 1_000L,
        consensusTimestampMillis = 1_000L,
        records = records
    )
}
