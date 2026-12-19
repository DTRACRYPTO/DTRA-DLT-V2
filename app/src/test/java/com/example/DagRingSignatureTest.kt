package com.example

import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.LedgerBlock
import com.example.dlt.ValidatorNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DagRingSignatureTest {

    private fun buildTestValidators(): List<ValidatorNode> = listOf(
        "val_1" to PqcSignatureAlgorithm.ML_DSA_65,
        "val_2" to PqcSignatureAlgorithm.ML_DSA_65,
        "val_3" to PqcSignatureAlgorithm.ML_DSA_87,
        "val_4" to PqcSignatureAlgorithm.SLH_DSA_128F
    ).map { (id, algo) ->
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

    @Test
    fun dagRing_signVerify_tamperReject_keyImageDeterminism_andStealthScan() {
        val signerKey = DagRingSignatureEngine.generateRingKeyPair(label = "alice")
        val recipientKem = QuantumCryptoEngine.generateKemKeyPair()
        val validators = buildTestValidators()

        val signerMember = DagRingSignatureEngine.DagRingMember(
            memberId = signerKey.keyId,
            publicKeyBase64 = signerKey.publicKeyBase64,
            sourceRound = 2L,
            dagVertexHash = "0".repeat(24),
            isLivePeerKey = true
        )

        val blocks = listOf(
            LedgerBlock(
                index = 1,
                consensusRound = 1L,
                previousHash = "0".repeat(64),
                otherParentHash = "0".repeat(64),
                merkleRoot = "a".repeat(64),
                blockHash = "b".repeat(64),
                proposerNodeId = "val_1",
                proposerNodeName = "val_1",
                quorumVotes = emptyList(),
                kemEnvelopeDigest = "c".repeat(64),
                kemEncapsulationBytes = 1088,
                timestampMillis = 1000L,
                consensusTimestampMillis = 1005L,
                records = emptyList()
            )
        )

        val ring = DagRingSignatureEngine.selectDagDecoyRing(
            signerMember = signerMember,
            blocks = blocks,
            validators = validators,
            targetRingSize = DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE
        )
        assertTrue("Minimum ring size must be >= 16", ring.size >= 16)
        assertEquals(ring.size, ring.distinctBy { it.publicKeyBase64 }.size)

        val payloadSha3 = QuantumCryptoEngine.sha3_256Hex("tx|alice->bob|25.0 SAFETH")
        val proof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = signerKey,
            ringMembersInput = ring,
            messageDigestHex = payloadSha3,
            dagSelfParentHash = "b".repeat(64),
            dagOtherParentHash = "d".repeat(64),
            consensusRound = 3L,
            spendNonce = "nonce_utxo_001",
            amountDisplay = "25.000 SAFETH",
            symbol = "SAFETH",
            memo = "Zero-knowledge DAG ring payment",
            recipientKemPublicKeyBase64 = recipientKem.publicKeyBase64,
            recipientHint = "dtra-pq1recipient"
        )

        val verifyOk = DagRingSignatureEngine.verifyDagRing(proof, payloadSha3)
        assertTrue("Valid ML-LSAG DAG ring proof must verify: ${verifyOk.failureReason}", verifyOk.isValid)
        assertTrue(verifyOk.ringSize >= 16)
        assertTrue(verifyOk.canonicalNullifierVerified)
        assertTrue(verifyOk.hashFallbackVerified)

        // Tampering with payload digest must invalidate the Fiat-Shamir ring closure
        val verifyTampered = DagRingSignatureEngine.verifyDagRing(
            proof,
            QuantumCryptoEngine.sha3_256Hex("tampered-amount")
        )
        assertFalse("Tampered message digest must fail DAG ring verification", verifyTampered.isValid)

        // Reuse of the exact same spendNonce + signer secret produces the identical linkable Key Image (double-spend guard)
        val doubleSpendProof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = signerKey,
            ringMembersInput = ring,
            messageDigestHex = QuantumCryptoEngine.sha3_256Hex("tx|alice->eve|25.0 SAFETH"),
            dagSelfParentHash = "b".repeat(64),
            dagOtherParentHash = "e".repeat(64),
            consensusRound = 4L,
            spendNonce = "nonce_utxo_001",
            amountDisplay = "25.000 SAFETH"
        )
        assertEquals(proof.keyImageSha3, doubleSpendProof.keyImageSha3)

        // P0-1: Changing user-supplied spendNonce MUST yield the exact same key image for the same coin
        val forgedNonceProof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = signerKey,
            ringMembersInput = ring,
            messageDigestHex = payloadSha3,
            dagSelfParentHash = "b".repeat(64),
            dagOtherParentHash = "f".repeat(64),
            consensusRound = 5L,
            spendNonce = "nonce_utxo_002",
            amountDisplay = "25.000 SAFETH"
        )
        assertEquals(
            "User-supplied nonce must NEVER change the canonical per-coin key image",
            proof.keyImageSha3,
            forgedNonceProof.keyImageSha3
        )

        // Distinct coin keypair yields an unlinkable key image
        val secondCoinKey = DagRingSignatureEngine.generateRingKeyPair(label = "alice_coin2")
        val secondCoinMember = DagRingSignatureEngine.DagRingMember(
            memberId = secondCoinKey.keyId,
            publicKeyBase64 = secondCoinKey.publicKeyBase64,
            sourceRound = 2L,
            dagVertexHash = "0".repeat(24),
            isLivePeerKey = true
        )
        val secondRing = DagRingSignatureEngine.selectDagDecoyRing(
            signerMember = secondCoinMember,
            blocks = blocks,
            validators = validators,
            targetRingSize = DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE
        )
        val secondCoinProof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = secondCoinKey,
            ringMembersInput = secondRing,
            messageDigestHex = payloadSha3,
            dagSelfParentHash = "b".repeat(64),
            dagOtherParentHash = "f".repeat(64),
            consensusRound = 5L,
            amountDisplay = "25.000 SAFETH"
        )
        assertNotEquals(proof.keyImageSha3, secondCoinProof.keyImageSha3)

        // Stealth ML-KEM-768 output can only be decrypted by the real recipient key
        val stealth = proof.stealthOutput
        assertNotNull(stealth)
        val scannedByRecipient = DagRingSignatureEngine.scanStealthOutput(
            envelope = stealth!!,
            recipientKemPrivateKeyBase64 = recipientKem.privateKeyBase64,
            recipientKemFingerprintPrefix = recipientKem.fingerprintSha3
        )
        assertNotNull(scannedByRecipient)
        assertEquals("25.000 SAFETH", scannedByRecipient?.amountDisplay)

        val attackerKem = QuantumCryptoEngine.generateKemKeyPair()
        val scannedByAttacker = DagRingSignatureEngine.scanStealthOutput(
            envelope = stealth,
            recipientKemPrivateKeyBase64 = attackerKem.privateKeyBase64,
            recipientKemFingerprintPrefix = attackerKem.fingerprintSha3
        )
        assertNull(scannedByAttacker)
    }
}
