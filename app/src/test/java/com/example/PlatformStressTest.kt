package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import com.example.cloud.toFirestoreCreateMap
import com.example.crypto.ImageNftVault
import com.example.crypto.MerkleTree
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.ContractCallKind
import com.example.dlt.CsvDataProcessor
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraContractModule
import com.example.dlt.DtraSmartContractEngine
import com.example.dlt.EscrowStatus
import com.example.dlt.ListingStatus
import com.example.dlt.MarketplaceItem
import com.example.dlt.ProductCategory
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraContractRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformStressTest {

    private fun buildMultiDeviceCluster(deviceCount: Int = 4): List<ValidatorNode> {
        val algos = listOf(
            PqcSignatureAlgorithm.ML_DSA_65,
            PqcSignatureAlgorithm.ML_DSA_65,
            PqcSignatureAlgorithm.ML_DSA_87,
            PqcSignatureAlgorithm.SLH_DSA_128F
        )
        val nodes = mutableListOf<ValidatorNode>()
        for (deviceIdx in 1..deviceCount) {
            algos.forEachIndexed { slotIdx, algo ->
                val id = "dev${deviceIdx}_node_${slotIdx + 1}"
                val sig = QuantumCryptoEngine.generateSignatureKeyPair(algo)
                val kem = QuantumCryptoEngine.generateKemKeyPair()
                nodes += ValidatorNode(
                    id = id,
                    name = "Dev$deviceIdx-Node${slotIdx + 1}",
                    role = when (slotIdx) {
                        0 -> "Primary Gossip Proposer"
                        1 -> "Virtual Voting Witness"
                        2 -> "Escrow Arbitrator"
                        else -> "Hash-Sig Edge Relay"
                    },
                    isOnline = true,
                    sigAlgorithm = algo,
                    sigPublicKeyBase64 = sig.publicKeyBase64,
                    sigPrivateKeyBase64 = sig.privateKeyBase64,
                    sigFingerprint = sig.fingerprintSha3,
                    kemPublicKeyBase64 = kem.publicKeyBase64,
                    kemPrivateKeyBase64 = kem.privateKeyBase64,
                    kemFingerprint = kem.fingerprintSha3,
                    ownerUid = "uid_device_$deviceIdx",
                    ownerLabel = "Device-$deviceIdx",
                    isLocalDeviceNode = deviceIdx == 1
                )
            }
        }
        return nodes
    }

    @Test
    fun `deploy 16_node multi_device cluster run pqc benchmarks and cross_node kem handshake stress`() {
        val tStart = System.nanoTime()
        val cluster = buildMultiDeviceCluster(deviceCount = 4)
        assertEquals(16, cluster.size)
        assertEquals(16, cluster.map { it.sigFingerprint }.distinct().size)
        assertEquals(16, cluster.map { it.kemFingerprint }.distinct().size)

        // Execute 24 cross-device ML-KEM-768 encapsulated handshakes across nodes
        var handshakesOk = 0
        for (i in 0 until 24) {
            val sender = cluster[i % cluster.size]
            val receiver = cluster[(i + 5) % cluster.size]
            val res = DltConsensusEngine.performKemHandshakeTest(sender, receiver)
            assertTrue("Handshake failed between ${sender.name} and ${receiver.name}", res.decryptedVerified)
            assertTrue("ML-KEM-768 encapsulation must be >= 1088 bytes", res.encapsulationBytes >= 1088)
            handshakesOk++
        }
        assertEquals(24, handshakesOk)

        // Run device cryptographic benchmarks comparing ECDSA baseline vs NIST FIPS 203/204/205
        val benchmarks = QuantumCryptoEngine.runDeviceBenchmarks()
        assertEquals(6, benchmarks.size)
        val pqcBenchmarks = benchmarks.filter { it.isQuantumResistant }
        assertEquals(5, pqcBenchmarks.size)
        benchmarks.forEach { b ->
            println(
                "[PQC BENCHMARK] ${b.algorithmName} (${b.standard}): " +
                    "keygen=${"%.2f".format(b.keygenMs)}ms, " +
                    "sign/encap=${"%.2f".format(b.signOrEncapMs)}ms, " +
                    "verify/decap=${"%.2f".format(b.verifyOrDecapMs)}ms, " +
                    "pub=${b.publicKeyBytes}B, sig/ct=${b.signatureOrCiphertextBytes}B"
            )
        }
        val elapsedMs = (System.nanoTime() - tStart) / 1_000_000.0
        println("[DEPLOY STRESS] 16-node PQC cluster + 24 ML-KEM handshakes + benchmarks completed in ${"%.1f".format(elapsedMs)}ms")
    }

    @Test
    fun `deploy all 5 dtra smart contracts and custom contracts then burst execute encrypted methods`() {
        val tStart = System.nanoTime()
        val cluster = buildMultiDeviceCluster(deviceCount = 2)
        val caller = cluster.first()

        // 1. Deploy all 5 modular contracts from DtraContractRegistry
        val deployedDirect = DtraContractRegistry.deployAll(caller, consensusRound = 1L)
        assertEquals(5, deployedDirect.size)
        DtraContractModule.entries.forEach { module ->
            val contract = DtraContractRegistry.findByModule(module)
            assertEquals(module.contractAddress, contract.contractAddress)
            assertTrue(contract.isQuantumResistant)
            assertTrue(contract.isEncrypted)
            assertTrue(contract.isUsableWhileEncrypted)
            assertEquals(COPYRIGHT_SAFETH_MINISTRIES, contract.copyrightOwner)
        }

        // 2. Exercise every method on every contract directly
        val mktNftOut = DtraContractRegistry.productMarketContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "mintProductImageNft",
                arguments = mapOf(
                    "title" to "Quantum Ledger Hardware Vault",
                    "category" to ProductCategory.ELECTRONICS.displayName,
                    "imageSha3" to QuantumCryptoEngine.sha3_256Hex("HW_VAULT_IMG"),
                    "ownerAddress" to "dtra-pq1vault001"
                ),
                isEncrypted = true
            )
        )
        assertTrue(mktNftOut.success && mktNftOut.returnData.contains("FLAG_SECURE"))

        val mktAnonListOut = DtraContractRegistry.productMarketContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "createListing",
                arguments = mapOf("itemId" to "mkt_zk_99", "priceMicroSafeth" to "4200", "isAnonymous" to "true"),
                isEncrypted = true
            )
        )
        assertTrue(mktAnonListOut.success && mktAnonListOut.returnData.contains("ZK Anonymous: true"))

        val escLockOut = DtraContractRegistry.escrowFeedbackContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "lockFundsInEscrow",
                arguments = mapOf("escrowId" to "esc_99", "amountMicroSafeth" to "4200"),
                isEncrypted = true
            )
        )
        assertTrue(escLockOut.success && escLockOut.returnData.contains("ESCROW_LOCKED"))

        val escTrackOut = DtraContractRegistry.escrowFeedbackContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "updateTrackingDelivered",
                arguments = mapOf("escrowId" to "esc_99", "carrier" to "FedEx", "trackingNumber" to "FX998877", "isDelivered" to "true"),
                isEncrypted = true
            )
        )
        assertTrue(escTrackOut.success && escTrackOut.returnData.contains("Delivered=true"))

        val escDisputeOut = DtraContractRegistry.escrowFeedbackContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "releaseEscrowOnFeedback",
                arguments = mapOf("escrowId" to "esc_99", "isPositive" to "false", "stars" to "2"),
                isEncrypted = true
            )
        )
        assertTrue(escDisputeOut.success && escDisputeOut.returnData.contains("ESCROW_HELD_ON_DISPUTE"))

        val escReleaseOut = DtraContractRegistry.escrowFeedbackContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "releaseEscrowOnFeedback",
                arguments = mapOf("escrowId" to "esc_99", "isPositive" to "true", "stars" to "5", "buyerPgpKeyId" to "0xPGPBOB99"),
                isEncrypted = true
            )
        )
        assertTrue(escReleaseOut.success && escReleaseOut.returnData.contains("ESCROW_RELEASED"))

        val csvOut = DtraContractRegistry.csvSwapContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf("rowCount" to "25", "contributionCredits" to "12500", "platform" to "AMAZON"),
                isEncrypted = true
            )
        )
        assertTrue(csvOut.success && csvOut.returnData.contains("SAFETH_MINTED"))

        val wltPublicOut = DtraContractRegistry.walletVaultContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "transferToken",
                arguments = mapOf("token" to "DTRA Token", "recipient" to "dtra-pq1peer", "amount" to "12.500", "isPrivate" to "false"),
                isEncrypted = true
            )
        )
        assertTrue(wltPublicOut.success && wltPublicOut.returnData.contains("ZK Private: false"))

        val wltPrivateOut = DtraContractRegistry.walletVaultContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "transferToken",
                arguments = mapOf("token" to "SAFETH Token", "recipient" to "dtra-pq1stealth", "amount" to "7.250", "isPrivate" to "true"),
                isEncrypted = true
            )
        )
        assertTrue(wltPrivateOut.success && wltPrivateOut.returnData.contains("ZK Private: true"))

        val wltBalanceOut = DtraContractRegistry.walletVaultContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyVaultBalances",
                arguments = mapOf("ownerAddress" to "dtra-pq1alpha8842f19a"),
                isEncrypted = true
            )
        )
        assertTrue(wltBalanceOut.success && wltBalanceOut.returnData.contains("BALANCES_VERIFIED"))

        val zkAnonOut = DtraContractRegistry.confidentialPrivacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyAnonymousSaleProof",
                arguments = mapOf("listingId" to "mkt_zk_99"),
                isEncrypted = true
            )
        )
        assertTrue(zkAnonOut.success && zkAnonOut.returnData.contains("ANONYMOUS_SALE_CONFIRMED"))

        val zkBlindOut = DtraContractRegistry.confidentialPrivacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "executeHomomorphicBlindTransition",
                arguments = mapOf("operation" to "Confidential Escrow Evaluation"),
                isEncrypted = true
            )
        )
        assertTrue(zkBlindOut.success && zkBlindOut.returnData.contains("BLIND_STATE_TRANSITION_SUCCESS"))

        // 3. Engine launch + 5 custom encrypted contracts + 50 burst encrypted calls + 20 typed calls
        val engine = DtraSmartContractEngine()
        var state = engine.launchAllContractsOnDlt(caller, roundNumber = 2L)
        assertEquals(5, state.deployedContracts.size)

        repeat(5) { idx ->
            val (nextState, custom) = engine.deployCustomEncryptedContract(
                name = "DtraStressBridgeV${idx + 1}",
                addressSuffix = "SB${idx + 1}",
                purpose = "High-throughput encrypted bridge #$idx",
                category = "Bridge",
                caller = cluster[idx % cluster.size],
                roundNumber = 3L + idx
            )
            state = nextState
            assertTrue(custom.isQuantumResistant && custom.isEncrypted && custom.isUsableWhileEncrypted)
        }
        assertEquals(10, state.deployedContracts.size)

        val initialNonce = state.currentNonce
        val seenRoots = mutableSetOf<String>()
        repeat(50) { step ->
            val targetContract = state.deployedContracts[step % state.deployedContracts.size]
            val signer = cluster[step % cluster.size]
            state = engine.executeEncryptedContractCall(
                contractAddress = targetContract.contractAddress,
                caller = signer,
                operationName = "StressBlindEval#$step",
                encryptedPayloadDigest = QuantumCryptoEngine.sha3_256Hex("BURST_CT_$step")
            )
            val updated = state.deployedContracts.first { it.contractAddress == targetContract.contractAddress }
            seenRoots += updated.encryptedStateRootSha3
        }

        val validKinds = ContractCallKind.entries.filter { !it.isAttackSimulation }
        repeat(20) { step ->
            state = engine.executeContractCall(
                kind = validKinds[step % validKinds.size],
                caller = cluster[step % cluster.size],
                samplePayloadSha3 = QuantumCryptoEngine.sha3_256Hex("VALID_TYPED_$step")
            )
        }

        assertEquals(initialNonce + 70L, state.currentNonce)
        assertEquals(0, state.blockedThreatsCount)
        assertTrue(seenRoots.size >= 40)
        val elapsedMs = (System.nanoTime() - tStart) / 1_000_000.0
        println("[CONTRACT STRESS] 10 encrypted contracts deployed + 70 contract executions verified in ${"%.1f".format(elapsedMs)}ms")
    }

    @Test
    fun `adversarial exploit wave triggers adaptive lockdown then valid traffic recovers baseline`() {
        val cluster = buildMultiDeviceCluster(deviceCount = 1)
        val engine = DtraSmartContractEngine()
        engine.launchAllContractsOnDlt(cluster[0], roundNumber = 1L)

        val attackKinds = listOf(
            ContractCallKind.REENTRANCY_PROBE,
            ContractCallKind.OVERFLOW_PROBE,
            ContractCallKind.REPLAY_ATTACK_PROBE,
            ContractCallKind.GAS_DOS_PROBE
        )

        // Fire 5 waves = 20 attack probes across all 4 vectors
        var state = engine.currentState()
        repeat(20) { idx ->
            state = engine.executeContractCall(attackKinds[idx % attackKinds.size], cluster[idx % cluster.size])
        }

        assertEquals(20, state.blockedThreatsCount)
        assertEquals("LOCKDOWN_STRICT", state.defenseMode)
        assertEquals(100, state.globalThreatScore)
        assertEquals(80_000L, state.adaptiveGasLimit)
        assertEquals(262_144L, state.maxPayloadBytesCap)
        assertTrue(state.quarantinedPatterns.containsAll(
            listOf(
                "REENTRANCY_CALLBACK_VECTOR",
                "ARITHMETIC_OVERFLOW_PROBE",
                "REPLAY_STALE_NONCE",
                "UNBOUNDED_LOOP_DOS"
            )
        ))
        assertTrue(state.learnedRules.any { it.hitCount >= 5 })

        // Reset baseline and confirm legitimate traffic keeps threat score low
        state = engine.resetAdaptiveBaseline()
        assertEquals("ADAPTIVE_ACTIVE", state.defenseMode)
        assertEquals(250_000L, state.adaptiveGasLimit)
        assertEquals(5_242_880L, state.maxPayloadBytesCap)

        repeat(5) { idx ->
            state = engine.executeEncryptedContractCall(
                contractAddress = state.deployedContracts.first().contractAddress,
                caller = cluster[idx % cluster.size],
                operationName = "PostRecoveryValidTx#$idx"
            )
        }
        assertEquals(4, state.globalThreatScore)
        assertEquals("ADAPTIVE_ACTIVE", state.defenseMode)
    }

    @Test
    fun `20_round dag consensus stress with 100 mixed records merkle proofs buyer kem bundles and tamper audit`() {
        val tStart = System.nanoTime()
        val cluster = buildMultiDeviceCluster(deviceCount = 4)
        val blocks = mutableListOf<com.example.dlt.LedgerBlock>()

        val csvPreviews = DataSourcePlatform.entries
            .filter { it != DataSourcePlatform.SYSTEM }
            .map { platform ->
                val (name, csv) = CsvDataProcessor.generateSampleCsv(platform)
                val parsed = CsvDataProcessor.parseCsv(name, csv, platform).getOrThrow()
                assertTrue("Expected PII redaction on $platform", parsed.redactedPiiColumns.isNotEmpty())
                parsed
            }
        assertEquals(4, csvPreviews.size)

        var prevHash = "0".repeat(64)
        for (roundIdx in 0 until 20) {
            val proposer = cluster[roundIdx % cluster.size]
            val peer = cluster[(roundIdx + 3) % cluster.size]
            val otherParent = QuantumCryptoEngine.sha3_256Hex("${proposer.sigFingerprint}|${peer.sigFingerprint}|R$roundIdx")
            val tsBase = 1_760_000_000_000L + (roundIdx * 5_000L)

            val rCsv = DltConsensusEngine.createCsvContributionRecord(
                preview = csvPreviews[roundIdx % csvPreviews.size],
                signerNode = cluster[(roundIdx + 0) % cluster.size],
                timestampMillis = tsBase + 10L
            )
            val rTx = DltConsensusEngine.createSafethTransferRecord(
                recipientAddress = "dtra-pq1peer$roundIdx",
                microSafethAmount = 1_000L + roundIdx * 50L,
                memo = "Stress payment #$roundIdx",
                signerNode = cluster[(roundIdx + 1) % cluster.size],
                timestampMillis = tsBase + 20L
            )
            val rContract = DltConsensusEngine.createContractLaunchRecord(
                contractName = "DtraStressModuleR$roundIdx",
                contractAddress = "0.0.1464649-R$roundIdx",
                purpose = "Encrypted DAG execution round #$roundIdx",
                signerNode = cluster[(roundIdx + 2) % cluster.size],
                timestampMillis = tsBase + 30L
            )
            val (preimage, hashLock) = PgpEscrowEngine.generateHtlcSecretPair()
            val rLock = DltConsensusEngine.createEscrowLockRecord(
                escrowId = "esc_stress_$roundIdx",
                itemTitle = "Stress Product #$roundIdx",
                microSafethAmount = 2_500L,
                buyerPgpKeyId = "0xBUYER$roundIdx",
                sellerPgpKeyId = "0xSELLER$roundIdx",
                htlcHashLockSha3 = hashLock,
                signerNode = cluster[(roundIdx + 3) % cluster.size],
                timestampMillis = tsBase + 40L
            )
            val rRelease = DltConsensusEngine.createEscrowReleaseRecord(
                escrowId = "esc_stress_$roundIdx",
                itemTitle = "Stress Product #$roundIdx",
                microSafethAmount = 2_500L,
                buyerPgpKeyId = "0xBUYER$roundIdx",
                htlcPreimage = preimage,
                armoredApprovalSha3 = QuantumCryptoEngine.sha3_256Hex("PGP_APPROVAL_$roundIdx"),
                signerNode = cluster[(roundIdx + 4) % cluster.size],
                timestampMillis = tsBase + 50L
            )

            val sealed = DltConsensusEngine.sealConsensusRound(
                nextIndex = roundIdx,
                previousHash = prevHash,
                otherParentHash = otherParent,
                pendingRecords = listOf(rCsv, rTx, rContract, rLock, rRelease),
                proposer = proposer,
                allNodes = cluster,
                timestampMillis = tsBase + 100L
            ).getOrThrow()

            assertEquals(16, sealed.quorumVotes.size)
            assertEquals(5, sealed.records.size)

            // Verify every Merkle inclusion proof in the round
            val leaves = sealed.records.map { it.payloadSha3 }
            sealed.records.forEachIndexed { recIdx, rec ->
                val proof = MerkleTree.generateProof(leaves, recIdx)
                assertNotNull(proof)
                assertTrue(MerkleTree.verifyProof(rec.payloadSha3, proof!!))
            }

            blocks += sealed
            prevHash = sealed.blockHash
        }

        // Full 20-round 100-record chain audit
        val audit = DltConsensusEngine.auditChain(blocks, cluster)
        assertTrue("Expected full 20-round chain audit to pass: ${audit.summaryMessage}", audit.isChainValid)
        assertEquals(20, audit.totalBlocks)
        assertEquals(100, audit.totalRecords)

        // Buyer dataset packages across all 4 CSV platforms + ML-KEM-768 bundle verification
        val packages = DltConsensusEngine.buildBuyerPackages(blocks)
        assertEquals(4, packages.size)
        packages.forEach { pkg ->
            val bundle = DltConsensusEngine.encryptBuyerBundle(pkg, blocks, cluster.last())
            assertTrue("ML-KEM buyer decap failed for ${pkg.platform}", bundle.verifiedByBuyerDecap)
        }

        // Ledger snapshot JSON export integrity
        val snapshotJson = DltConsensusEngine.exportLedgerSnapshotJson(blocks, cluster)
        assertTrue(snapshotJson.contains(COPYRIGHT_SAFETH_MINISTRIES))
        assertTrue(snapshotJson.contains("ML-KEM-768"))

        // Inject tamper into middle block (index 10, record 2) and confirm audit rejects it
        val tamperedBlocks = blocks.toMutableList()
        val victim = tamperedBlocks[10]
        tamperedBlocks[10] = victim.copy(
            records = victim.records.mapIndexed { idx, rec ->
                if (idx == 2) rec.copy(payload = rec.payload + ";evil_tamper=1") else rec
            }
        )
        val tamperedAudit = DltConsensusEngine.auditChain(tamperedBlocks, cluster)
        assertFalse("Tampered chain MUST fail audit", tamperedAudit.isChainValid)
        assertTrue(tamperedAudit.summaryMessage.contains("Round #11"))

        val elapsedMs = (System.nanoTime() - tStart) / 1_000_000.0
        println("[DAG STRESS] 20 rounds / 100 PQC-signed records / 16-node quorum + Merkle + KEM bundles + tamper audit in ${"%.1f".format(elapsedMs)}ms")
    }

    @Test
    fun `end_to_end repository anonymous zk listing negative dispute vs positive pgp escrow and refund`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, DltDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DltRepository(db.dltDao(), context)
            repo.ensureInitialized()

            // Initial chain audit must pass cleanly
            val initialAudit = DltConsensusEngine.auditChain(repo.blocksFlow.first(), repo.validatorsFlow.first())
            assertTrue(initialAudit.isChainValid)

            val validators = repo.validatorsFlow.first()
            val signer = validators.first()
            val engine = DtraSmartContractEngine()

            // Helper to seal an image into ImageNftVault
            fun createSealedImage(tag: String, color: Int): com.example.crypto.SealedNftImage {
                val file = File(context.cacheDir, "stress_$tag.png")
                val bmp = Bitmap.createBitmap(96, 72, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(color)
                FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                bmp.recycle()
                return ImageNftVault.sealCapturedImageToVault(context, file, "stress_$tag").getOrThrow()
            }

            // 1. Create Anonymous ZK listing + Product Image NFT
            val anonImg = createSealedImage("anon_gpu", Color.MAGENTA)
            val (_, anonNft) = engine.mintItemImageNft(
                itemTitle = "Privacy Hardware Security Key",
                category = ProductCategory.ELECTRONICS.displayName,
                ownerAddress = "dtra-pq1zk0000000000",
                imagePath = anonImg.internalPath,
                imageSha3 = anonImg.sha3Digest,
                imageBytes = anonImg.byteSize,
                issuer = signer
            )
            val (anonItem, _, anonBlock) = repo.createMarketplaceListingWithImageNft(
                title = "Privacy Hardware Security Key",
                description = "Zero-Knowledge anonymous product listing",
                category = ProductCategory.ELECTRONICS.displayName,
                priceMicroSafeth = 3_200L,
                sellerName = "Anonymous ZK Peer",
                sellerAddress = "dtra-pq1zk0000000000",
                sellerPgpKeyId = "0xZKSELLER0001",
                sealedImage = anonImg,
                mintedNft = anonNft,
                signerNodeId = signer.id
            ).getOrThrow()
            assertNotNull(anonBlock)

            // Verify Firestore create map preserves sellerUid for security rules while masking public sellerName/sellerAddress when anonymous
            val anonFlagged = anonItem.copy(isAnonymous = true, sellerName = "RealAliceName", sellerAddress = "dtra-pq1realalice")
            val fsMap = anonFlagged.toFirestoreCreateMap(sellerUid = "uid_alice_real", imageBase64 = "BASE64DATA")
            assertEquals("uid_alice_real", fsMap["sellerUid"])
            assertEquals("Anonymous ZK Peer", fsMap["sellerName"])
            assertEquals("dtra-pq1zk0000000000", fsMap["sellerAddress"])
            assertEquals(true, fsMap["isAnonymous"])
            assertEquals(COPYRIGHT_SAFETH_MINISTRIES, fsMap["copyrightNotice"])

            // 2. Buyer purchases -> Tracking Delivered -> Negative Feedback cannot release -> Positive PGP Feedback settles + transfers Image NFT
            val buyerPgp = PgpEscrowEngine.generatePgpStyleKeyPair("AnonBuyer-01")
            val buyerAddr = "dtra-pq1anonbuyer01"
            val (escrow, lockBlock) = repo.buyItemWithEscrow(
                item = anonItem,
                buyerAddress = buyerAddr,
                buyerPgpKey = buyerPgp,
                signerNodeId = signer.id
            ).getOrThrow()
            assertNotNull(lockBlock)
            assertEquals(EscrowStatus.FUNDED_LOCKED, escrow.status)

            assertTrue(
                repo.updateEscrowTrackingDelivered(
                    escrowId = escrow.id,
                    carrier = "DHL",
                    trackingNumber = "DHL-99881122",
                    isDelivered = true,
                    signerNodeId = signer.id
                )
            )

            // Simulate tamper check on escrow armored PGP block failing wrong hashlock before genuine release
            val fakeArmored = PgpEscrowEngine.signEscrowApproval(
                buyerKey = buyerPgp,
                escrowId = escrow.id,
                itemTitle = escrow.itemTitle,
                amountSafethFormatted = "3.200 SAFETH",
                htlcPreimage = "0000000000000000"
            )
            val (badLockOk, _) = PgpEscrowEngine.verifyEscrowApproval(
                buyerPublicKeyBase64 = buyerPgp.publicKeyBase64,
                armoredMessage = fakeArmored,
                expectedEscrowId = escrow.id,
                expectedHashLockSha3 = escrow.htlcHashLockSha3
            )
            assertFalse("Wrong HTLC preimage must not unlock escrow", badLockOk)

            val (released, releaseBlock) = repo.approveAndReleaseEscrowWithPgp(
                escrowId = escrow.id,
                signerNodeId = signer.id
            ).getOrThrow()
            assertNotNull(releaseBlock)
            assertEquals(EscrowStatus.RELEASED_SETTLED, released.status)

            val transferredNft = repo.nftsFlow.first().first { it.tokenId == anonNft.tokenId }
            assertEquals(buyerAddr, transferredNft.ownerAddress)
            assertTrue(transferredNft.screenshotProtected)

            // 3. Second item goes through Escrow -> Refund and relists as AVAILABLE
            val refundImg = createSealedImage("refund_book", Color.BLUE)
            val (_, refundNft) = engine.mintItemImageNft(
                itemTitle = "Timed-Out Collectible Edition",
                category = ProductCategory.BOOKS.displayName,
                ownerAddress = "dtra-pq1seller_two",
                imagePath = refundImg.internalPath,
                imageSha3 = refundImg.sha3Digest,
                imageBytes = refundImg.byteSize,
                issuer = signer
            )
            val (refundItem, _, _) = repo.createMarketplaceListingWithImageNft(
                title = "Timed-Out Collectible Edition",
                description = "Tests timelock refund to buyer",
                category = ProductCategory.BOOKS.displayName,
                priceMicroSafeth = 1_500L,
                sellerName = "BookSeller",
                sellerAddress = "dtra-pq1seller_two",
                sellerPgpKeyId = "0xSELLER_BOOK_2",
                sealedImage = refundImg,
                mintedNft = refundNft,
                signerNodeId = signer.id
            ).getOrThrow()

            val (esc2, _) = repo.buyItemWithEscrow(
                item = refundItem,
                buyerAddress = "dtra-pq1buyer_two",
                buyerPgpKey = PgpEscrowEngine.generatePgpStyleKeyPair("Buyer-Two"),
                signerNodeId = signer.id
            ).getOrThrow()
            val (refunded, refundBlock) = repo.refundEscrow(esc2.id, signer.id).getOrThrow()
            assertNotNull(refundBlock)
            assertEquals(EscrowStatus.REFUNDED, refunded.status)
            val relisted = repo.marketplaceItemsFlow.first().first { it.id == refundItem.id }
            assertEquals(ListingStatus.AVAILABLE, relisted.status)

            // 4. Multi-payment stress + node KEM key rotation + tamper & restore audit cycle
            val prevBlockCount = repo.blocksFlow.first().size
            repeat(5) { idx ->
                val (_, txBlock) = repo.submitAndSettleMicropaymentInstant(
                    recipientAddress = "dtra-pq1wallet_target_$idx",
                    microSafethAmount = 500L + idx * 100L,
                    memo = "Wallet stress payout #$idx",
                    signerNodeId = validators[idx % validators.size].id
                ).getOrThrow()
                assertNotNull(txBlock)
            }
            assertEquals(prevBlockCount + 5, repo.blocksFlow.first().size)

            val rotated = repo.rotateNodeKemKey(signer.id)
            assertNotNull(rotated)
            assertNotEquals(signer.kemFingerprint, rotated!!.kemFingerprint)

            val latestBlocks = repo.blocksFlow.first()
            val latestNodes = repo.validatorsFlow.first()
            val cleanAudit = DltConsensusEngine.auditChain(latestBlocks, latestNodes)
            assertTrue("Final repository chain audit failed: ${cleanAudit.summaryMessage}", cleanAudit.isChainValid)

            val targetRecordId = latestBlocks.last().records.first().id
            assertTrue(repo.injectTamperOnRecord(targetRecordId))
            val brokenAudit = DltConsensusEngine.auditChain(repo.blocksFlow.first(), latestNodes)
            assertFalse(brokenAudit.isChainValid)

            assertTrue(repo.restoreRecord(targetRecordId))
            val restoredAudit = DltConsensusEngine.auditChain(repo.blocksFlow.first(), latestNodes)
            assertTrue(restoredAudit.isChainValid)
        } finally {
            db.close()
        }
    }
}
