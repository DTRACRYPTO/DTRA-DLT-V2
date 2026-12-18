package com.example

import com.example.crypto.MerkleTree
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.HederaSmartContractEngine
import com.example.dlt.ValidatorNode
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
class DltQuantumTest {

    private fun buildValidators(): List<ValidatorNode> {
        val specs = listOf(
            "node_alpha" to PqcSignatureAlgorithm.ML_DSA_65,
            "node_beta" to PqcSignatureAlgorithm.ML_DSA_65,
            "node_gamma" to PqcSignatureAlgorithm.ML_DSA_87,
            "node_delta" to PqcSignatureAlgorithm.SLH_DSA_128F
        )
        return specs.map { (id, algo) ->
            val sig = QuantumCryptoEngine.generateSignatureKeyPair(algo)
            val kem = QuantumCryptoEngine.generateKemKeyPair()
            ValidatorNode(
                id = id,
                name = id,
                role = "Validator",
                isOnline = true,
                sigAlgorithm = algo,
                sigPublicKeyBase64 = sig.publicKeyBase64,
                sigPrivateKeyBase64 = sig.privateKeyBase64,
                sigFingerprint = sig.fingerprintSha3,
                kemPublicKeyBase64 = kem.publicKeyBase64,
                kemPrivateKeyBase64 = kem.privateKeyBase64,
                kemFingerprint = kem.fingerprintSha3
            )
        }
    }

    @Test
    fun `ml_dsa and slh_dsa sign verify and reject tampering`() {
        val msg = "DTRA-QUANTUM-TEST-PAYLOAD".toByteArray(Charsets.UTF_8)
        for (algo in PqcSignatureAlgorithm.entries) {
            val kp = QuantumCryptoEngine.generateSignatureKeyPair(algo)
            val sig = QuantumCryptoEngine.sign(algo, kp.privateKeyBase64, msg)
            assertTrue("Expected $algo signature to verify", QuantumCryptoEngine.verify(algo, kp.publicKeyBase64, msg, sig))
            val tampered = "DTRA-QUANTUM-TEST-TAMPERED".toByteArray(Charsets.UTF_8)
            assertFalse("Expected $algo to reject tampered payload", QuantumCryptoEngine.verify(algo, kp.publicKeyBase64, tampered, sig))
        }
    }

    @Test
    fun `ml_kem_768 encapsulates and decrypts aes_gcm payload`() {
        val nodes = buildValidators()
        val res = DltConsensusEngine.performKemHandshakeTest(nodes[0], nodes[1])
        assertTrue(res.decryptedVerified)
        assertTrue(res.encapsulationBytes >= 1088)
    }

    @Test
    fun `csv parser redacts pii and mints safeth cash and buyer bundle`() {
        val (name, csv) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.AMAZON)
        val preview = CsvDataProcessor.parseCsv(name, csv, DataSourcePlatform.AMAZON).getOrThrow()
        assertEquals(5, preview.rowCount)
        assertTrue(preview.redactedPiiColumns.any { it.contains("Email", ignoreCase = true) })
        assertTrue(preview.estimatedSafeth > 6.0)

        val nodes = buildValidators()
        val rec = DltConsensusEngine.createCsvContributionRecord(preview, nodes[0])
        val tx = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = "dtra-pq1buyer7739a40c",
            microSafethAmount = 2500L,
            memo = "Buyer payout",
            signerNode = nodes[1]
        )
        val genesis = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("ANCHOR"),
            pendingRecords = listOf(rec, tx),
            proposer = nodes[0],
            allNodes = nodes
        ).getOrThrow()

        val proof = MerkleTree.generateProof(genesis.records.map { it.payloadSha3 }, 0)
        assertNotNull(proof)
        assertTrue(MerkleTree.verifyProof(rec.payloadSha3, proof!!))

        val buyerPackages = DltConsensusEngine.buildBuyerPackages(listOf(genesis))
        assertEquals(1, buyerPackages.size)
        val bundle = DltConsensusEngine.encryptBuyerBundle(buyerPackages.first(), listOf(genesis), nodes[2])
        assertTrue(bundle.verifiedByBuyerDecap)

        val audit = DltConsensusEngine.auditChain(listOf(genesis), nodes)
        assertTrue(audit.isChainValid)

        val tamperedBlock = genesis.copy(
            records = genesis.records.map { it.copy(payload = it.payload + "CORRUPTED") }
        )
        val failedAudit = DltConsensusEngine.auditChain(listOf(tamperedBlock), nodes)
        assertFalse(failedAudit.isChainValid)
    }

    @Test
    fun `hedera smart contract blocks exploits adapts rules and mints transfers pqc nfts`() {
        val nodes = buildValidators()
        val engine = HederaSmartContractEngine()
        val initialRules = engine.currentState().learnedRules.size

        val afterReentrancy = engine.executeContractCall(ContractCallKind.REENTRANCY_PROBE, nodes[0])
        assertEquals(1, afterReentrancy.blockedThreatsCount)
        assertTrue(afterReentrancy.adaptiveGasLimit < 250_000L)
        assertTrue(afterReentrancy.learnedRules.size > initialRules)

        val afterOverflow = engine.executeContractCall(ContractCallKind.OVERFLOW_PROBE, nodes[1])
        assertEquals(2, afterOverflow.blockedThreatsCount)
        assertTrue(afterOverflow.maxPayloadBytesCap < 5_242_880L)

        val (_, nft) = engine.mintDatasetNftFromDapp(
            dappOrigin = "dtra.safeth.dapp",
            platform = DataSourcePlatform.FACEBOOK,
            ownerAddress = "dtra-pq1alpha8842f19a",
            merkleRootSha3 = QuantumCryptoEngine.sha3_256Hex("FB_MERKLE"),
            rowCount = 5,
            dataBytes = 640L,
            issuer = nodes[0]
        )
        val (_, transferred) = engine.transferDatasetNft(
            tokenId = nft.tokenId,
            recipientAddress = "dtra-pq1buyer7739a40c",
            signer = nodes[0]
        )
        assertEquals("dtra-pq1buyer7739a40c", transferred?.ownerAddress)
    }
}
