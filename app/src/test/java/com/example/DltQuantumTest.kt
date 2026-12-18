package com.example

import androidx.room.Room
import com.example.crypto.ImageNftVault
import com.example.crypto.MerkleTree
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.EscrowStatus
import com.example.dlt.HederaSmartContractEngine
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    @Test
    fun `pgp escrow engine signs approves and verifies htlc hashlock settlement on dag`() {
        val nodes = buildValidators()
        val buyerKey = PgpEscrowEngine.generatePgpStyleKeyPair("Buyer-Vault")
        assertTrue(buyerKey.armoredPublicKey.contains("-----BEGIN DTRA PGP PUBLIC KEY BLOCK-----"))

        val (preimage, hashLock) = PgpEscrowEngine.generateHtlcSecretPair()
        assertEquals(hashLock, QuantumCryptoEngine.sha3_256Hex(preimage))

        val item = MarketplaceItem(
            id = "mkt_test_01",
            title = "PQC Hardware Dongle",
            description = "Offline signer",
            category = "Hardware",
            priceMicroSafeth = 2_500L,
            sellerName = "Seller-Beta",
            sellerAddress = "dtra-pq1seller",
            sellerPgpKeyId = "0xSELLER1234",
            nftTokenId = "DTRA-IMG-0099",
            nftImagePath = "/tmp/test_nft.png",
            nftImageSha3 = QuantumCryptoEngine.sha3_256Hex("IMG_99"),
            nftSignaturePrefix = "ML-DSA-65:abc123...",
            status = ListingStatus.AVAILABLE,
            createdAtMillis = 1_000L
        )
        val listingRec = DltConsensusEngine.createMarketListingRecord(item, nodes[0])
        val lockRec = DltConsensusEngine.createEscrowLockRecord(
            escrowId = "esc_test_01",
            itemTitle = item.title,
            microSafethAmount = item.priceMicroSafeth,
            buyerPgpKeyId = buyerKey.keyId,
            sellerPgpKeyId = item.sellerPgpKeyId,
            htlcHashLockSha3 = hashLock,
            signerNode = nodes[1]
        )
        assertEquals(RecordType.MARKET_LISTING, listingRec.recordType)
        assertEquals(RecordType.ESCROW_LOCK, lockRec.recordType)

        val armoredApproval = PgpEscrowEngine.signEscrowApproval(
            buyerKey = buyerKey,
            escrowId = "esc_test_01",
            itemTitle = item.title,
            amountSafethFormatted = "2.500 SAFETH",
            htlcPreimage = preimage
        )
        val (valid, _) = PgpEscrowEngine.verifyEscrowApproval(
            buyerPublicKeyBase64 = buyerKey.publicKeyBase64,
            armoredMessage = armoredApproval,
            expectedEscrowId = "esc_test_01",
            expectedHashLockSha3 = hashLock
        )
        assertTrue(valid)

        // Wrong escrow ID must fail
        val (wrongIdOk, _) = PgpEscrowEngine.verifyEscrowApproval(
            buyerPublicKeyBase64 = buyerKey.publicKeyBase64,
            armoredMessage = armoredApproval,
            expectedEscrowId = "esc_wrong_99",
            expectedHashLockSha3 = hashLock
        )
        assertFalse(wrongIdOk)

        // Wrong hashlock must fail
        val (wrongLockOk, _) = PgpEscrowEngine.verifyEscrowApproval(
            buyerPublicKeyBase64 = buyerKey.publicKeyBase64,
            armoredMessage = armoredApproval,
            expectedEscrowId = "esc_test_01",
            expectedHashLockSha3 = QuantumCryptoEngine.sha3_256Hex("wrong_preimage")
        )
        assertFalse(wrongLockOk)

        // Tampered armored approval must fail signature verification
        val tamperedArmored = armoredApproval.replace("2.500 SAFETH", "99.000 SAFETH")
        val (tamperedOk, _) = PgpEscrowEngine.verifyEscrowApproval(
            buyerPublicKeyBase64 = buyerKey.publicKeyBase64,
            armoredMessage = tamperedArmored,
            expectedEscrowId = "esc_test_01",
            expectedHashLockSha3 = hashLock
        )
        assertFalse(tamperedOk)

        val releaseRec = DltConsensusEngine.createEscrowReleaseRecord(
            escrowId = "esc_test_01",
            itemTitle = item.title,
            microSafethAmount = item.priceMicroSafeth,
            buyerPgpKeyId = buyerKey.keyId,
            htlcPreimage = preimage,
            armoredApprovalSha3 = QuantumCryptoEngine.sha3_256Hex(armoredApproval),
            signerNode = nodes[2]
        )
        val refundRec = DltConsensusEngine.createEscrowRefundRecord(
            escrowId = "esc_test_02",
            itemTitle = "Timed Out Item",
            microSafethAmount = 1_000L,
            signerNode = nodes[3]
        )

        val block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("ESCROW_ANCHOR"),
            pendingRecords = listOf(listingRec, lockRec, releaseRec, refundRec),
            proposer = nodes[0],
            allNodes = nodes
        ).getOrThrow()

        val audit = DltConsensusEngine.auditChain(listOf(block), nodes)
        assertTrue(audit.isChainValid)
        assertEquals(4, audit.totalRecords)
    }

    @Test
    fun `image nft auto_mints from item photo stays screenshot_protected and transfers on pgp release`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, DltDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DltRepository(db.dltDao(), context)
            repo.ensureInitialized()

            // Verify seeded listings each include a screenshot-protected Image NFT
            val initialItems = repo.marketplaceItemsFlow.first()
            assertTrue(initialItems.isNotEmpty())
            assertTrue(initialItems.all { it.nftTokenId.startsWith("DTRA-IMG-") && it.nftImagePath.isNotBlank() })

            // Simulate sealing a captured item photo into private app storage
            val tempPhoto = java.io.File(context.cacheDir, "sample_capture.png")
            val bitmap = android.graphics.Bitmap.createBitmap(120, 90, android.graphics.Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.CYAN)
            java.io.FileOutputStream(tempPhoto).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, out)
            }
            bitmap.recycle()

            val sealedImg = ImageNftVault.sealCapturedImageToVault(context, tempPhoto, "test_item_photo").getOrThrow()
            assertFalse(tempPhoto.exists())
            assertNotNull(ImageNftVault.loadFullBitmap(sealedImg.internalPath))
            assertNotNull(ImageNftVault.loadShieldedPreviewBitmap(sealedImg.internalPath))

            val validators = repo.validatorsFlow.first()
            val signer = validators.first()
            val sellerAddress = "dtra-pq1seller_alpha"
            val buyerAddress = "dtra-pq1buyer_omega"

            val engine = HederaSmartContractEngine()
            val (_, mintedNft) = engine.mintItemImageNft(
                itemTitle = "Signed Hardware Token",
                ownerAddress = sellerAddress,
                imagePath = sealedImg.internalPath,
                imageSha3 = sealedImg.sha3Digest,
                imageBytes = sealedImg.byteSize,
                issuer = signer
            )
            assertTrue(mintedNft.isImageNft)
            assertTrue(mintedNft.screenshotProtected)
            assertEquals(sellerAddress, mintedNft.ownerAddress)

            val (listedItem, _, listingBlock) = repo.createMarketplaceListingWithImageNft(
                title = "Signed Hardware Token",
                description = "Includes camera-captured PQC Image NFT",
                category = "Hardware",
                priceMicroSafeth = 1_500L,
                sellerName = "Seller-Alpha",
                sellerAddress = sellerAddress,
                sellerPgpKeyId = "0xSELLER_PGP_01",
                sealedImage = sealedImg,
                mintedNft = mintedNft,
                signerNodeId = signer.id
            ).getOrThrow()
            assertNotNull(listingBlock)
            assertEquals(mintedNft.tokenId, listedItem.nftTokenId)

            val buyerPgp = PgpEscrowEngine.generatePgpStyleKeyPair("Buyer-Omega")
            val (escrow, _) = repo.buyItemWithEscrow(
                item = listedItem,
                buyerAddress = buyerAddress,
                buyerPgpKey = buyerPgp,
                signerNodeId = signer.id
            ).getOrThrow()
            assertEquals(mintedNft.tokenId, escrow.nftTokenId)

            val (releasedEscrow, releaseBlock) = repo.approveAndReleaseEscrowWithPgp(
                escrowId = escrow.id,
                signerNodeId = signer.id
            ).getOrThrow()
            assertNotNull(releaseBlock)
            assertEquals(EscrowStatus.RELEASED_SETTLED, releasedEscrow.status)

            // Confirm the Image NFT ownership transferred automatically to the buyer
            val allNfts = repo.nftsFlow.first()
            val transferredNft = allNfts.find { it.tokenId == mintedNft.tokenId }
            assertNotNull(transferredNft)
            assertEquals(buyerAddress, transferredNft?.ownerAddress)
            assertTrue(transferredNft?.screenshotProtected == true)
        } finally {
            db.close()
        }
    }
}
