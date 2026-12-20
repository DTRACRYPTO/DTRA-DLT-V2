package com.example

import androidx.room.Room
import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraSmartContractEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraConfidentialPrivacyContract
import com.example.dlt.contracts.DtraContractRegistry
import com.example.dlt.contracts.DtraCsvSwapContract
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartContractV2AndOneClickLaunchTest {

    private fun buildNode(id: String = "node_test_1"): ValidatorNode {
        val sig = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
        val kem = QuantumCryptoEngine.generateKemKeyPair()
        return ValidatorNode(
            id = id,
            name = id,
            role = "Validator",
            isOnline = true,
            sigAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
            sigPublicKeyBase64 = sig.publicKeyBase64,
            sigPrivateKeyBase64 = sig.privateKeyBase64,
            sigFingerprint = sig.fingerprintSha3,
            kemPublicKeyBase64 = kem.publicKeyBase64,
            kemPrivateKeyBase64 = kem.privateKeyBase64,
            kemFingerprint = kem.fingerprintSha3
        )
    }

    private fun buildValidDagRingProofJson(
        caller: ValidatorNode,
        payloadDigestHex: String,
        spendNonce: String = "nonce_${System.nanoTime()}"
    ): String {
        val kp = DagRingSignatureEngine.generateRingKeyPair(label = caller.id)
        val member = DagRingSignatureEngine.DagRingMember(
            memberId = caller.id,
            publicKeyBase64 = kp.publicKeyBase64,
            sourceRound = 1L,
            dagVertexHash = "0".repeat(24),
            isLivePeerKey = true
        )
        val ring = DagRingSignatureEngine.selectDagDecoyRing(
            signerMember = member,
            blocks = emptyList(),
            validators = listOf(caller),
            targetRingSize = 11
        )
        val proof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = kp,
            ringMembersInput = ring,
            messageDigestHex = payloadDigestHex,
            dagSelfParentHash = "1".repeat(64),
            dagOtherParentHash = "2".repeat(64),
            consensusRound = 4L,
            spendNonce = spendNonce,
            amountDisplay = "10.000",
            symbol = "SAFETH"
        )
        return DagRingSignatureEngine.encodeProof(proof)
    }

    @Test
    fun `wallet vault launchAllTokensGenesis is admin gated and transfers default privacy ON`() {
        val caller = buildNode()
        val vault = DtraContractRegistry.walletVaultContract

        // Non-admin blocked
        val denied = vault.execute(
            ContractCallInput(
                callerNode = caller,
                method = "launchAllTokensGenesis",
                arguments = mapOf("callerEmail" to "peer@example.com"),
                isEncrypted = true
            )
        )
        assertFalse(denied.success)
        assertTrue(denied.returnData.contains("UNAUTHORIZED_BATCH_LAUNCH"))

        // Admin allowed
        val approved = vault.execute(
            ContractCallInput(
                callerNode = caller,
                method = "launchAllTokensGenesis",
                arguments = mapOf("callerEmail" to DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL),
                isEncrypted = true
            )
        )
        assertTrue(approved.success)
        assertTrue(approved.returnData.contains("ALL_TOKENS_LAUNCHED: 3/3"))

        // Default-ON privacy when isPrivate omitted
        val defaultPrivTx = vault.execute(
            ContractCallInput(
                callerNode = caller,
                method = "transferToken",
                arguments = mapOf(
                    "token" to "DTRA Token",
                    "recipient" to "dtra-pq1buyer8842f19a",
                    "amount" to "50"
                ),
                isEncrypted = true
            )
        )
        assertTrue(defaultPrivTx.success)
        assertTrue(defaultPrivTx.returnData.contains("ZK Private: true"))
        assertTrue(defaultPrivTx.returnData.contains("$"))

        // Explicit opt-out honored
        val publicOptOutTx = vault.execute(
            ContractCallInput(
                callerNode = caller,
                method = "transferToken",
                arguments = mapOf(
                    "token" to "SAFETH Cash",
                    "recipient" to "dtra-pq1buyer8842f19a",
                    "amount" to "2.500",
                    "isPrivate" to "false"
                ),
                isEncrypted = true
            )
        )
        assertTrue(publicOptOutTx.success)
        assertTrue(publicOptOutTx.returnData.contains("ZK Private: false"))
    }

    @Test
    fun `market contract defaults to anonymous supports custom categories and verifies optional ring proof`() {
        val caller = buildNode()
        val market = DtraContractRegistry.productMarketContract
        val digest = QuantumCryptoEngine.sha3_256Hex("CUSTOM_ITEM_LISTING")
        val validProofJson = buildValidDagRingProofJson(caller, digest)

        val listingOut = market.execute(
            ContractCallInput(
                callerNode = caller,
                method = "createListing",
                arguments = mapOf(
                    "itemId" to "mkt_custom_01",
                    "category" to "Collectible Vinyl",
                    "priceMicroSafeth" to "4500",
                    "dagRingProofJson" to validProofJson,
                    "payloadSha3" to digest
                ),
                isEncrypted = true,
                encryptedPayloadDigest = digest
            )
        )
        assertTrue(listingOut.success)
        assertTrue(listingOut.returnData.contains("Collectible Vinyl"))
        assertTrue(listingOut.returnData.contains("ZK Anonymous: true"))
        assertTrue(listingOut.returnData.contains("ML-LSAG KeyImage="))

        // Tampered digest should fail ring proof verification
        val badDigest = QuantumCryptoEngine.sha3_256Hex("TAMPERED_ITEM")
        val rejectedOut = market.execute(
            ContractCallInput(
                callerNode = caller,
                method = "createListing",
                arguments = mapOf(
                    "itemId" to "mkt_custom_02",
                    "category" to "Collectible Vinyl",
                    "dagRingProofJson" to validProofJson,
                    "payloadSha3" to badDigest
                ),
                isEncrypted = true,
                encryptedPayloadDigest = badDigest
            )
        )
        assertFalse(rejectedOut.success)
        assertTrue(rejectedOut.returnData.contains("DAG_RING_PROOF_REJECTED"))
    }

    @Test
    fun `csv swap enforces real csv only and anti-replay protection`() {
        val caller = buildNode()
        val csvContract = DtraCsvSwapContract()
        val realDigest = QuantumCryptoEngine.sha3_256Hex("REAL_AMAZON_EXPORT_2026_01")

        // Synthetic sample rejected
        val sampleRejected = csvContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf("isSample" to "true", "rowCount" to "5"),
                isEncrypted = true
            )
        )
        assertFalse(sampleRejected.success)
        assertTrue(sampleRejected.returnData.contains("SAMPLE_CSV_DISABLED"))

        // Zero rows rejected
        val emptyRejected = csvContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf("datasetSha3" to realDigest, "rowCount" to "0"),
                isEncrypted = true
            )
        )
        assertFalse(emptyRejected.success)
        assertTrue(emptyRejected.returnData.contains("CSV_EMPTY_OR_INVALID"))

        // Real CSV succeeds once
        val realOk = csvContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf(
                    "datasetSha3" to realDigest,
                    "rowCount" to "18",
                    "contributionCredits" to "9500",
                    "platform" to "AMAZON"
                ),
                isEncrypted = true
            )
        )
        assertTrue(realOk.success)
        assertTrue(realOk.returnData.contains("SAFETH_MINTED"))

        // Duplicate replay rejected
        val replayBlocked = csvContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf(
                    "datasetSha3" to realDigest,
                    "rowCount" to "18"
                ),
                isEncrypted = true
            )
        )
        assertFalse(replayBlocked.success)
        assertTrue(replayBlocked.returnData.contains("CSV_REPLAY_REJECTED"))

        val checkReplay = csvContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDatasetAntiReplay",
                arguments = mapOf("datasetSha3" to realDigest),
                isEncrypted = true
            )
        )
        assertFalse(checkReplay.success)
        assertTrue(checkReplay.returnData.contains("isReplayed=true"))
    }

    @Test
    fun `escrow contract supports refund and positive feedback ram chat wipe`() {
        val caller = buildNode()
        val escrow = DtraContractRegistry.escrowFeedbackContract

        val releaseOut = escrow.execute(
            ContractCallInput(
                callerNode = caller,
                method = "releaseEscrowOnFeedback",
                arguments = mapOf(
                    "escrowId" to "esc_v2_01",
                    "isPositive" to "true",
                    "stars" to "5",
                    "buyerPgpKeyId" to "0xPGP999",
                    "wipeEphemeralChat" to "true"
                ),
                isEncrypted = true
            )
        )
        assertTrue(releaseOut.success)
        assertTrue(releaseOut.returnData.contains("ESCROW_RELEASED"))
        assertTrue(releaseOut.returnData.contains("RAM ChatWipeSignal Ready"))

        val refundOut = escrow.execute(
            ContractCallInput(
                callerNode = caller,
                method = "refundEscrow",
                arguments = mapOf(
                    "escrowId" to "esc_v2_02",
                    "buyerAddress" to "dtra-pq1buyer_refund",
                    "refundAmountMicroSafeth" to "3200"
                ),
                isEncrypted = true
            )
        )
        assertTrue(refundOut.success)
        assertTrue(refundOut.returnData.contains("ESCROW_REFUNDED"))
    }

    @Test
    fun `confidential privacy contract verifies dag ring key images blocks double spends and attests flag_secure chat`() {
        val caller = buildNode()
        val privacy = DtraConfidentialPrivacyContract()
        val payloadDigest = QuantumCryptoEngine.sha3_256Hex("RING_TRANSFER_BODY_01")
        val proofJson = buildValidDagRingProofJson(caller, payloadDigest)

        val firstPass = privacy.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = mapOf(
                    "dagRingProofJson" to proofJson,
                    "payloadSha3" to payloadDigest
                ),
                isEncrypted = true,
                encryptedPayloadDigest = payloadDigest
            )
        )
        assertTrue(firstPass.success)
        assertTrue(firstPass.returnData.contains("DAG_RING_PROOF_VERIFIED"))

        val doubleSpendBlocked = privacy.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = mapOf(
                    "dagRingProofJson" to proofJson,
                    "payloadSha3" to payloadDigest
                ),
                isEncrypted = true,
                encryptedPayloadDigest = payloadDigest
            )
        )
        assertFalse(doubleSpendBlocked.success)
        assertTrue(doubleSpendBlocked.returnData.contains("KEY_IMAGE_DOUBLE_SPEND_BLOCKED"))

        val chatInsecure = privacy.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyEphemeralPgpSession",
                arguments = mapOf("flagSecureEnabled" to "false"),
                isEncrypted = true
            )
        )
        assertFalse(chatInsecure.success)

        val chatTooLongTtl = privacy.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyEphemeralPgpSession",
                arguments = mapOf(
                    "messageId" to "msg_ram_toolong",
                    "ttlMillis" to (15L * 24L * 60L * 60L * 1000L).toString(),
                    "flagSecureEnabled" to "true"
                ),
                isEncrypted = true
            )
        )
        assertFalse(chatTooLongTtl.success)
        assertTrue(chatTooLongTtl.returnData.contains("Max self-destruct TTL is 14 days"))

        val chatSecure = privacy.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyEphemeralPgpSession",
                arguments = mapOf(
                    "messageId" to "msg_ram_01",
                    "ttlMillis" to com.example.crypto.PgpMessageEngine.MAX_TTL_MILLIS.toString(),
                    "burnAfterRead" to "true",
                    "flagSecureEnabled" to "true"
                ),
                isEncrypted = true
            )
        )
        assertTrue(chatSecure.success)
        assertTrue(chatSecure.returnData.contains("FLAG_SECURE=true"))
        assertTrue(chatSecure.returnData.contains("max14d=true"))
    }

    @Test
    fun `one-click repository launch settles all 3 tokens and 5 smart contracts in one consensus round`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, DltDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DltRepository(db.dltDao(), context)
            repo.ensureInitialized()

            val validators = repo.validatorsFlow.first()
            val signer = validators.first()

            val round = repo.launchTokensAndContractsOneClick(
                tokensToLaunch = DtraTokenRegistry.allSpecs,
                signerNodeId = signer.id
            ).getOrThrow()

            val tokenLaunchCount = round.records.count { it.recordType == RecordType.TOKEN_LAUNCH }
            val contractLaunchCount = round.records.count { it.recordType == RecordType.CONTRACT_LAUNCH }
            assertEquals(3, tokenLaunchCount)
            assertEquals(DtraContractModule.entries.size, contractLaunchCount)

            val allBlocks = repo.blocksFlow.first()
            val tokenStates = DtraTokenRegistry.deriveTokenStates(allBlocks)
            assertEquals(3, tokenStates.count { it.isLaunched })
            assertEquals("21,000,000", tokenStates.first { it.spec.symbol == "SFT" }.supplyFormatted)
            assertEquals("10,000,000", tokenStates.first { it.spec.symbol == "DTRA" }.supplyFormatted)
            assertEquals("3,140,000,000", tokenStates.first { it.spec.symbol == "SAFETH" }.supplyFormatted)

            val engine = DtraSmartContractEngine()
            val updatedState = engine.launchAllContractsOnDlt(signer, round.consensusRound)
            assertEquals(5, updatedState.deployedContracts.size)
            assertTrue(updatedState.deployedContracts.all { it.isLaunchedOnDlt && it.isUsableWhileEncrypted })
        } finally {
            db.close()
        }
    }
}
