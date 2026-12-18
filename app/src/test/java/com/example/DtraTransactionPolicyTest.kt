package com.example

import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.CsvDataProcessor
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.LedgerBlock
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraContractRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DtraTransactionPolicyTest {

    private fun makeValidators(): List<ValidatorNode> = listOf(
        PqcSignatureAlgorithm.ML_DSA_65,
        PqcSignatureAlgorithm.ML_DSA_65,
        PqcSignatureAlgorithm.ML_DSA_65,
        PqcSignatureAlgorithm.ML_DSA_65
    ).mapIndexed { i, alg ->
        val sigKeys = QuantumCryptoEngine.generateSignatureKeyPair(alg)
        val kemKeys = QuantumCryptoEngine.generateKemKeyPair()
        ValidatorNode(
            id = "node-$i",
            name = "Node-$i",
            role = "Validator",
            isOnline = true,
            sigAlgorithm = alg,
            sigPublicKeyBase64 = sigKeys.publicKeyBase64,
            sigPrivateKeyBase64 = sigKeys.privateKeyBase64,
            sigFingerprint = sigKeys.fingerprintSha3,
            kemPublicKeyBase64 = kemKeys.publicKeyBase64,
            kemPrivateKeyBase64 = kemKeys.privateKeyBase64,
            kemFingerprint = kemKeys.fingerprintSha3
        )
    }

    @Test
    fun generateRandomDtraAddress_producesUniqueValidAddresses() {
        val generated = (1..500).map { DtraTransactionPolicy.generateRandomDtraAddress() }
        assertEquals(500, generated.toSet().size)
        generated.forEach { addr ->
            assertTrue("Expected valid address, got $addr", addr.matches(Regex("^dtra-pq1[0-9a-f]{16}$")))
            assertTrue(DtraTransactionPolicy.isValidDtraAddress(addr))
        }
    }

    @Test
    fun formatTenThousandths_preservesExactFourDecimalPrecision() {
        assertEquals("0.0005 SAFETH", DtraTransactionPolicy.formatTenThousandths(5L))
        assertEquals("0.0015 SAFETH", DtraTransactionPolicy.formatTenThousandths(15L))
        assertEquals("0.9495 SAFETH", DtraTransactionPolicy.formatTenThousandths(9495L))
        assertEquals("1.0000 SAFETH", DtraTransactionPolicy.formatTenThousandths(10_000L))
        assertEquals("0.0005 SAFETH", DtraTransactionPolicy.TEAM_FEE_LABEL)
    }

    @Test
    fun signedTransactionRecords_embedRandomTxAddressAndTeamReserveAndPassAudit() {
        val nodes = makeValidators()
        val signer = nodes.first()
        val (_, sampleCsv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.AMAZON)
        val preview = CsvDataProcessor.parseCsv("amazon.csv", sampleCsv, DataSourcePlatform.AMAZON).getOrThrow()

        val addr1 = DtraTransactionPolicy.generateRandomDtraAddress()
        val addr2 = DtraTransactionPolicy.generateRandomDtraAddress()
        val addr3 = DtraTransactionPolicy.generateRandomDtraAddress()

        val rCsv = DltConsensusEngine.createCsvContributionRecord(preview, signer, txAddress = addr1)
        val rXfer = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = "dtra-pq1recipient12345",
            microSafethAmount = 50L,
            memo = "Team fee check",
            signerNode = signer,
            txAddress = addr2
        )
        val rEscrow = DltConsensusEngine.createEscrowLockRecord(
            escrowId = "esc_test_01",
            itemTitle = "Test Widget",
            microSafethAmount = 100L,
            buyerPgpKeyId = "0xBUYER",
            sellerPgpKeyId = "0xSELLER",
            htlcHashLockSha3 = "a".repeat(64),
            signerNode = signer,
            txAddress = addr3
        )

        listOf(rCsv to addr1, rXfer to addr2, rEscrow to addr3).forEach { (rec, expectedAddr) ->
            assertEquals(expectedAddr, DtraTransactionPolicy.parseTxAddress(rec))
            assertEquals(5L, DtraTransactionPolicy.parseTeamFeeUnits(rec))
            assertTrue(rec.payload.contains("team_addr=${DtraTransactionPolicy.TEAM_RESERVE_ADDRESS}"))
            val (ok, err) = DltConsensusEngine.verifyRecord(rec, nodes.associateBy { it.id })
            assertTrue("Expected valid signature for ${rec.recordType}: $err", ok)
        }

        val block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = "0".repeat(64),
            pendingRecords = listOf(rCsv, rXfer, rEscrow),
            proposer = signer,
            allNodes = nodes
        ).getOrThrow()

        val audit = DltConsensusEngine.auditChain(listOf(block), nodes)
        assertTrue(audit.summaryMessage, audit.isChainValid)

        val summary = DtraTransactionPolicy.computeTeamReserveSummary(listOf(block))
        assertEquals(3, summary.transactionCount)
        assertEquals(15L, summary.totalFeeTenThousandths)
        assertEquals("0.0015 SAFETH", summary.totalFeeFormatted)

        // Tampered record fees must be ignored by reserve accounting
        val tamperedBlock: LedgerBlock = block.copy(
            records = block.records.mapIndexed { idx, rec ->
                if (idx == 0) rec.copy(isTampered = true) else rec
            }
        )
        val tamperedSummary = DtraTransactionPolicy.computeTeamReserveSummary(listOf(tamperedBlock))
        assertEquals(2, tamperedSummary.transactionCount)
        assertEquals(10L, tamperedSummary.totalFeeTenThousandths)
        assertEquals("0.0010 SAFETH", tamperedSummary.totalFeeFormatted)
    }

    @Test
    fun walletVaultContract_transferToken_includesRandomAddressAndTeamReserveFee() {
        val nodes = makeValidators()
        val caller = nodes.first()
        val output = DtraContractRegistry.walletVaultContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "transferToken",
                arguments = mapOf(
                    "token" to "SAFETH Cash",
                    "recipient" to "dtra-pq1peer12345678",
                    "amount" to "0.050",
                    "memo" to "Test transfer",
                    "isPrivate" to "false"
                ),
                isEncrypted = true
            )
        )
        assertTrue(output.success)
        assertTrue(output.returnData.contains("team reserve=0.0005 SAFETH"))
        assertTrue(output.returnData.contains("tx=dtra-pq1"))
        assertNotNull(output.newEncryptedStateRoot)
        assertFalse(output.returnData.contains("dtra-pq1recipient"))
    }

    @Test
    fun directReserveDeposits_updateReserveBalanceAccuratelyAndIgnoreTampering() {
        assertTrue(DtraTransactionPolicy.isValidDtraAddress("dtra-pq1ABCdef12345"))
        assertTrue(DtraTransactionPolicy.isTeamReserveAddress("DTRA-PQ1SAFETH0005TEAM"))

        val nodes = makeValidators()
        val signer = nodes.first()
        val launchRecords = com.example.dlt.DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, signer, timestampMillis = 1_000L + idx)
        }
        val directMicro = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS,
            microSafethAmount = 250L, // 0.2500 SAFETH
            memo = "Direct reserve top-up",
            signerNode = signer,
            timestampMillis = 1_100L
        )
        val directSafethWhole = DltConsensusEngine.createTreasurySendRecord(
            token = com.example.dlt.DtraTokenRegistry.SAFETH_CASH,
            amount = java.math.BigInteger("1000"),
            recipientAddress = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS,
            paymentRef = "Reserve transfer",
            memo = "Fund reserve",
            signerNode = signer,
            timestampMillis = 1_110L
        )
        val directSftWhole = DltConsensusEngine.createTreasurySendRecord(
            token = com.example.dlt.DtraTokenRegistry.SAFETH_TOKEN,
            amount = java.math.BigInteger("500"),
            recipientAddress = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS,
            paymentRef = "Reserve SFT",
            memo = "Fund SFT reserve",
            signerNode = signer,
            timestampMillis = 1_120L
        )
        val directDtraWhole = DltConsensusEngine.createTreasurySendRecord(
            token = com.example.dlt.DtraTokenRegistry.DTRA_TOKEN,
            amount = java.math.BigInteger("250"),
            recipientAddress = DtraTransactionPolicy.TEAM_RESERVE_ADDRESS,
            paymentRef = "Reserve DTRA",
            memo = "Fund DTRA reserve",
            signerNode = signer,
            timestampMillis = 1_130L
        )

        val block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = "0".repeat(64),
            pendingRecords = launchRecords + listOf(directMicro, directSafethWhole, directSftWhole, directDtraWhole),
            proposer = signer,
            allNodes = nodes,
            timestampMillis = 2_000L
        ).getOrThrow()

        // 4 records have 0.0005 auto-fee = 0.0020 SAFETH (20 ten-thousandths)
        // Plus 1 local private TX fee (5) + 0.0500 local private direct send (500)
        // Plus directMicro (2500 ten-thousandths = 0.2500 SAFETH)
        // Plus directSafethWhole (1000 SAFETH)
        // Total SAFETH reserve = 1,000.3025 SAFETH
        val summary = DtraTransactionPolicy.computeTeamReserveSummary(
            blocks = listOf(block),
            localPrivateFeeUnits = 5L,
            localPrivateTxCount = 1,
            localDirectSafethUnits = 500L,
            localDirectDepositCount = 1
        )
        assertEquals(5, summary.transactionCount)
        assertEquals(25L, summary.totalFeeTenThousandths)
        assertEquals(3000L, summary.directSafethTenThousandths)
        assertEquals(5, summary.directDepositCount)
        assertEquals(java.math.BigInteger("1000"), summary.directSafethWholeUnits)
        assertEquals(java.math.BigInteger("500"), summary.directSftWholeUnits)
        assertEquals(java.math.BigInteger("250"), summary.directDtraWholeUnits)
        assertEquals("1,000.3025 SAFETH", summary.totalSafethReserveFormatted)

        // Tampered direct deposit must NOT inflate the reserve balance
        val tamperedBlock = block.copy(
            records = block.records.map {
                if (it.id == directSafethWhole.id) it.copy(isTampered = true) else it
            }
        )
        val afterTamper = DtraTransactionPolicy.computeTeamReserveSummary(blocks = listOf(tamperedBlock))
        assertEquals(java.math.BigInteger.ZERO, afterTamper.directSafethWholeUnits)
        assertEquals("0.2515 SAFETH", afterTamper.totalSafethReserveFormatted)
    }
}
