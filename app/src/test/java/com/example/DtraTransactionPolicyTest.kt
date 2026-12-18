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
}
