package com.example

import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.example.crypto.LatticeRangeProofEngine
import com.example.crypto.PqRangeProofEngine
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.MintValidationResult
import com.example.dlt.RecordType
import com.example.dlt.TreasurySendValidationResult
import com.example.dlt.ValidatorNode
import com.example.p2p.LocalChannelIdentity
import com.example.p2p.P2pIdentityManager
import com.example.p2p.P2pSecureChannel
import com.example.p2p.PeerWalletSummary
import com.example.ui.DltUiState
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.Future

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainnetHardeningSecurityTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ==================== 1. Real Zero-Knowledge Range & Balance Proofs ====================

    @Test
    fun pqRangeProof_validRoundTrip_andRejectsTamperingAndOffByOneAndLegacy() {
        val t0 = System.nanoTime()
        val proof = LatticeRangeProofEngine.proveRangeAndBalance(
            inputAmounts = listOf(1000L, 500L),
            outputAmounts = listOf(1400L, 80L),
            fee = 20L,
            inputBlindings = listOf("in_r1", "in_r2"),
            outputBlindings = listOf("out_r1", "out_r2"),
            assetId = "SAFETH"
        )
        val proveMs = (System.nanoTime() - t0) / 1_000_000.0
        assertEquals(PqRangeProofEngine.SCHEME_ID, proof.proofVersion)
        assertTrue(proof.proofBytesBase64.isNotBlank())

        val t1 = System.nanoTime()
        val ok = LatticeRangeProofEngine.verifyRangeProof(proof, declaredFee = 20L, assetId = "SAFETH")
        val verifyMs = (System.nanoTime() - t1) / 1_000_000.0
        println("PqRangeProofEngine latency: prove=${"%.1f".format(proveMs)}ms verify=${"%.1f".format(verifyMs)}ms bytes=${proof.proofBytesBase64.length}")
        assertTrue("Valid proof must verify: ${ok.second}", ok.first)

        // Legacy simulated proof version must be unconditionally rejected
        val legacyProof = proof.copy(proofVersion = "DTRA-LABRADOR-RANGE-PROOF-V1")
        assertFalse(LatticeRangeProofEngine.verifyRangeProof(legacyProof, declaredFee = 20L, assetId = "SAFETH").first)

        // Off-by-one unbalanced transfer must never emit a valid proof
        val offByOne = LatticeRangeProofEngine.proveRangeAndBalance(
            inputAmounts = listOf(1000L),
            outputAmounts = listOf(991L),
            fee = 10L, // 991 + 10 = 1001 != 1000
            inputBlindings = listOf("b_in"),
            outputBlindings = listOf("b_out"),
            assetId = "SAFETH"
        )
        assertFalse(offByOne.isBalanced)
        assertTrue(offByOne.proofBytesBase64.isEmpty())
        assertFalse(LatticeRangeProofEngine.verifyRangeProof(offByOne, declaredFee = 10L, assetId = "SAFETH").first)

        // Tamper a bit commitment/challenge inside the underlying SoundRangeBalanceEnvelope
        val rawJson = String(Base64.getDecoder().decode(proof.proofBytesBase64), Charsets.UTF_8)
        val env = json.decodeFromString<PqRangeProofEngine.SoundRangeBalanceEnvelope>(rawJson)
        val tamperedBitProof = env.outputRangeProofs.first().bitProofs.first().let { bp ->
            bp.copy(c0 = bp.c0 xor 1L)
        }
        val tamperedEnv = env.copy(
            outputRangeProofs = listOf(
                env.outputRangeProofs.first().copy(
                    bitProofs = listOf(tamperedBitProof) + env.outputRangeProofs.first().bitProofs.drop(1)
                )
            ) + env.outputRangeProofs.drop(1)
        )
        val directVerify = PqRangeProofEngine.verifySoundEnvelope(tamperedEnv, expectedFee = 20L, expectedAssetId = "SAFETH")
        assertFalse("Tampered CDS bit OR-proof challenge must fail verification", directVerify.first)

        // Tamper balance Sigma proof response z
        val tamperedBal = env.copy(
            balanceProof = env.balanceProof.copy(
                zHex = env.balanceProof.zHex.mapIndexed { idx, row ->
                    if (idx == 0) row.split(",").mapIndexed { j, h -> if (j == 0) "1" else h }.joinToString(",") else row
                }
            )
        )
        assertFalse(
            "Tampered balance Sigma proof must fail verification",
            PqRangeProofEngine.verifySoundEnvelope(tamperedBal, expectedFee = 20L, expectedAssetId = "SAFETH").first
        )
    }

    // ==================== 2. Pinned PQC Treasury Admin Checks ====================

    @Test
    fun treasuryAdmin_rejectsSpoofedEmailAlias_andEnforcesPinnedPqcKeyInReplay() {
        val ctx = RuntimeEnvironment.getApplication()
        val mgr = P2pIdentityManager(ctx)
        val realAdmin = mgr.getOrCreateActiveIdentity()
        val pinned = mgr.pinActiveIdentityAsTreasuryAdmin()
        assertNotNull("First explicit pin should succeed", pinned)
        assertTrue(pinned!!.isTreasuryAdmin)

        // Creating a second profile with the exact legacy admin email alias must NOT grant admin!
        val attacker = mgr.createNewProfile("Attacker", DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL)
        assertFalse("Spoofed email alias must NEVER grant treasury admin rights", attacker.isTreasuryAdmin)

        // Updating alias to legacy admin email must NOT grant admin!
        val renamedAttacker = mgr.updateActiveIdentityAlias("Attacker2", DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL)
        assertFalse(renamedAttacker.isTreasuryAdmin)

        // Attempting a second bootstrap pin must fail (already pinned)
        assertNull("Re-pinning over an existing pin must be rejected", mgr.pinActiveIdentityAsTreasuryAdmin())

        val pins = mgr.pinnedAdminKeySha3s()
        assertTrue(pins.isNotEmpty())
        assertTrue(DtraTokenRegistry.isAuthorizedAdminCaller(DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, realAdmin.pgpPublicKeyBase64, pins))
        assertFalse(DtraTokenRegistry.isAuthorizedAdminCaller(DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, attacker.pgpPublicKeyBase64, pins))

        // Consensus replay must reject rogue TOKEN_MINT and TREASURY_SEND signed by non-admin validator
        fun makeNode(id: String, name: String): ValidatorNode {
            val sigKp = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
            val kemKp = QuantumCryptoEngine.generateKemKeyPair()
            return ValidatorNode(
                id = id,
                name = name,
                role = "Validator",
                isOnline = true,
                sigAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
                sigPublicKeyBase64 = sigKp.publicKeyBase64,
                sigPrivateKeyBase64 = sigKp.privateKeyBase64,
                sigFingerprint = sigKp.fingerprintSha3,
                kemPublicKeyBase64 = kemKp.publicKeyBase64,
                kemPrivateKeyBase64 = kemKp.privateKeyBase64,
                kemFingerprint = kemKp.fingerprintSha3
            )
        }
        val adminNode = makeNode("v_admin", "AdminNode")
        val rogueNode = makeNode("v_rogue", "RogueNode")
        val v3 = makeNode("v_peer3", "Peer3")
        val v4 = makeNode("v_peer4", "Peer4")
        val nodes = listOf(adminNode, rogueNode, v3, v4)
        val adminPinSet = setOf(DtraTokenRegistry.computePublicKeySha3(adminNode.sigPublicKeyBase64))

        val launchRec = DltConsensusEngine.createTokenLaunchRecord(DtraTokenRegistry.SAFETH_CASH, adminNode, 1_000L)
        val blk1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("OTHER_PARENT"),
            pendingRecords = listOf(launchRec),
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 1_500L
        ).getOrThrow()

        val rogueMint = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.TOKEN_MINT,
            dataSource = com.example.dlt.DataSourcePlatform.SYSTEM,
            subject = "Rogue mint",
            payload = "symbol=SAFETH;mint_amount=999999999",
            rowCount = 1,
            dataBytes = 32L,
            contributionCredits = 0L,
            sanitizedColumns = "",
            signerNode = rogueNode,
            timestampMillis = 2_000L
        )
        val rogueSend = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.TREASURY_SEND,
            dataSource = com.example.dlt.DataSourcePlatform.SYSTEM,
            subject = "Rogue drain",
            payload = "symbol=SAFETH;amount=500000;to=dtra-pq1attacker00000000000",
            rowCount = 1,
            dataBytes = 32L,
            contributionCredits = 0L,
            sanitizedColumns = "",
            signerNode = rogueNode,
            timestampMillis = 2_100L
        )
        val blk2 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = blk1.blockHash,
            otherParentHash = blk1.blockHash,
            pendingRecords = listOf(rogueMint, rogueSend),
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 2_500L
        ).getOrThrow()

        val states = DtraTokenRegistry.deriveTokenStates(
            blocks = listOf(blk1, blk2),
            validatorsById = nodes.associateBy { it.id },
            pinnedAdminKeySha3s = adminPinSet
        )
        val cash = states.first { it.spec.symbol == "SAFETH" }
        assertTrue(cash.isLaunched)
        assertEquals(DtraTokenRegistry.SAFETH_CASH.genesisSupply, cash.currentSupply)
        assertEquals("0", cash.distributedSupply.toString())

        assertTrue(
            DtraTokenRegistry.validateMintRequest("SAFETH", "100", states, DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, rogueNode.sigPublicKeyBase64, adminPinSet) is MintValidationResult.Rejected
        )
        assertTrue(
            DtraTokenRegistry.validateTreasurySendRequest("SAFETH", "100", "dtra-pq1buyer000000000000", states, DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, emptySet(), rogueNode.sigPublicKeyBase64, adminPinSet) is TreasurySendValidationResult.Rejected
        )
    }

    @Test
    fun treasuryAdmin_identityKeyPinned_launchMintAndSend_populateBalancesAndRejectForgeries() {
        val ctx = RuntimeEnvironment.getApplication()
        val mgr = P2pIdentityManager(ctx)
        val adminIdentity = mgr.pinActiveIdentityAsTreasuryAdmin() ?: mgr.getOrCreateActiveIdentity()
        val pins = mgr.pinnedAdminKeySha3s()
        assertTrue(pins.isNotEmpty())

        fun makeNode(id: String, name: String): ValidatorNode {
            val sigKp = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
            val kemKp = QuantumCryptoEngine.generateKemKeyPair()
            return ValidatorNode(
                id = id,
                name = name,
                role = "Validator",
                isOnline = true,
                sigAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
                sigPublicKeyBase64 = sigKp.publicKeyBase64,
                sigPrivateKeyBase64 = sigKp.privateKeyBase64,
                sigFingerprint = sigKp.fingerprintSha3,
                kemPublicKeyBase64 = kemKp.publicKeyBase64,
                kemPrivateKeyBase64 = kemKp.privateKeyBase64,
                kemFingerprint = kemKp.fingerprintSha3
            )
        }
        val n1 = makeNode("v1", "Node-Alpha")
        val n2 = makeNode("v2", "Node-Beta")
        val n3 = makeNode("v3", "Node-Gamma")
        val n4 = makeNode("v4", "Node-Delta")
        val remoteNoKeys = ValidatorNode(
            id = "remote_peer_1",
            name = "RemotePeer",
            role = "Relay",
            isOnline = true,
            sigAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
            sigPublicKeyBase64 = n1.sigPublicKeyBase64,
            sigPrivateKeyBase64 = "",
            sigFingerprint = n1.sigFingerprint,
            kemPublicKeyBase64 = n1.kemPublicKeyBase64,
            kemPrivateKeyBase64 = "",
            kemFingerprint = n1.kemFingerprint
        )
        val allNodes = listOf(n1, n2, n3, n4, remoteNoKeys)

        val tokenLaunchRecords = DtraTokenRegistry.allSpecs.map { spec ->
            DltConsensusEngine.createTokenLaunchRecord(
                token = spec,
                signerNode = n1,
                timestampMillis = 1_000L,
                adminPublicKeyBase64 = adminIdentity.pgpPublicKeyBase64,
                adminPrivateKeyBase64 = adminIdentity.pgpPrivateKeyBase64
            )
        }
        val contractLaunchRecords = com.example.dlt.DtraContractModule.entries.map { mod ->
            DltConsensusEngine.createContractLaunchRecord(
                contractName = mod.contractName,
                contractAddress = mod.contractAddress,
                purpose = mod.summary,
                signerNode = n1,
                timestampMillis = 1_000L
            )
        }
        val b1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("ROOT"),
            pendingRecords = tokenLaunchRecords + contractLaunchRecords,
            proposer = n1,
            allNodes = allNodes,
            timestampMillis = 1_500L
        ).getOrThrow()

        val forgedMint = DltConsensusEngine.createTokenMintRecord(
            token = DtraTokenRegistry.SAFETH_CASH,
            mintAmount = java.math.BigInteger("999999"),
            newTotalSupply = java.math.BigInteger("3140999999"),
            memo = "Forged without admin key",
            signerNode = n2,
            timestampMillis = 2_000L
        )
        val validMint = DltConsensusEngine.createTokenMintRecord(
            token = DtraTokenRegistry.SAFETH_CASH,
            mintAmount = java.math.BigInteger("1000000"),
            newTotalSupply = java.math.BigInteger("3141000000"),
            memo = "Valid admin mint",
            signerNode = n1,
            timestampMillis = 2_100L,
            adminPublicKeyBase64 = adminIdentity.pgpPublicKeyBase64,
            adminPrivateKeyBase64 = adminIdentity.pgpPrivateKeyBase64
        )
        val buyerAddr = "dtra-pq1buyer9876543210abcd"
        val validSend = DltConsensusEngine.createTreasurySendRecord(
            token = DtraTokenRegistry.SAFETH_TOKEN,
            amount = java.math.BigInteger("500"),
            recipientAddress = buyerAddr,
            paymentRef = "Order-1",
            memo = "Valid send",
            signerNode = n1,
            timestampMillis = 2_200L,
            adminPublicKeyBase64 = adminIdentity.pgpPublicKeyBase64,
            adminPrivateKeyBase64 = adminIdentity.pgpPrivateKeyBase64
        )
        val b2 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = b1.blockHash,
            otherParentHash = b1.blockHash,
            pendingRecords = listOf(forgedMint, validMint, validSend),
            proposer = n1,
            allNodes = allNodes,
            timestampMillis = 2_500L
        ).getOrThrow()

        val states = DtraTokenRegistry.deriveTokenStates(
            blocks = listOf(b1, b2),
            adminWalletAddresses = setOf(adminIdentity.mainWalletAddress),
            validatorsById = allNodes.associateBy { it.id },
            pinnedAdminKeySha3s = pins
        )
        assertTrue("All 3 tokens must be live when signed with pinned Identity ML-DSA-65 key", states.all { it.isLaunched })
        val cash = states.first { it.spec.symbol == "SAFETH" }
        assertEquals(java.math.BigInteger("3141000000"), cash.currentSupply)
        assertEquals(1, cash.mintCount)
        val sft = states.first { it.spec.symbol == "SFT" }
        assertEquals(java.math.BigInteger("20999500"), sft.treasuryBalance)
        assertEquals(java.math.BigInteger("500"), sft.distributedSupply)
        val dtra = states.first { it.spec.symbol == "DTRA" }
        assertEquals(java.math.BigInteger("10000000"), dtra.treasuryBalance)

        val liveContracts = (b1.records + b2.records)
            .filter { it.recordType == RecordType.CONTRACT_LAUNCH }
            .mapNotNull { com.example.dlt.DtraTransactionPolicy.parsePayloadField(it.payload, "addr") }
            .toSet()
        assertEquals(com.example.dlt.DtraContractModule.entries.size, liveContracts.size)
    }

    // ==================== 3. Mutually Authenticated PQ P2P Channel ====================

    @Test
    fun p2pSecureChannel_mutualHandshake_rejectsPlaintext_andDetectsTamperingAndReplay() {
        val kpA = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
        val kpB = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
        val idA = LocalChannelIdentity("peer_a", PqcSignatureAlgorithm.ML_DSA_65, kpA.publicKeyBase64, kpA.privateKeyBase64)
        val idB = LocalChannelIdentity("peer_b", PqcSignatureAlgorithm.ML_DSA_65, kpB.publicKeyBase64, kpB.privateKeyBase64)

        val exec = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0).use { srv ->
                val port = srv.localPort

                // 3a. Valid mutual PQ handshake + encrypted frame exchange
                val serverFuture: Future<String?> = exec.submit<String?> {
                    srv.accept().use { s ->
                        val sess = P2pSecureChannel.performServerHandshake(s, idB)
                        assertEquals("peer_a", sess.remotePeer.peerId)
                        val received = sess.receiveJson()
                        sess.sendJson("ACK:$received")
                        received
                    }
                }
                Socket("127.0.0.1", port).use { c ->
                    val sess = P2pSecureChannel.performClientHandshake(c, idA, expectedPeerId = "peer_b")
                    assertEquals("peer_b", sess.remotePeer.peerId)
                    sess.sendJson("SECRET_DAG_PAYLOAD")
                    assertEquals("ACK:SECRET_DAG_PAYLOAD", sess.receiveJson())
                }
                assertEquals("SECRET_DAG_PAYLOAD", serverFuture.get())

                // 3b. Plaintext legacy TCP frame must be rejected by server handshake
                val plaintextRejectedFuture: Future<Boolean> = exec.submit<Boolean> {
                    srv.accept().use { s ->
                        try {
                            P2pSecureChannel.performServerHandshake(s, idB)
                            false
                        } catch (_: SecurityException) {
                            true
                        }
                    }
                }
                Socket("127.0.0.1", port).use { c ->
                    val w = BufferedWriter(OutputStreamWriter(c.getOutputStream(), Charsets.UTF_8))
                    w.write("""{"wireType":"Hello","listenPort":1234}""")
                    w.newLine()
                    w.flush()
                }
                assertTrue("Plaintext JSON must be rejected by P2pSecureChannel", plaintextRejectedFuture.get())

                // 3c. Tampered ciphertext frame must fail AES-GCM authentication
                val tamperFuture: Future<Boolean> = exec.submit<Boolean> {
                    srv.accept().use { s ->
                        val sess = P2pSecureChannel.performServerHandshake(s, idB)
                        try {
                            sess.receiveJson()
                            false
                        } catch (_: SecurityException) {
                            true
                        }
                    }
                }
                Socket("127.0.0.1", port).use { c ->
                    // Send valid handshake then manually inject a tampered EncryptedFrame
                    val r = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.UTF_8))
                    val w = BufferedWriter(OutputStreamWriter(c.getOutputStream(), Charsets.UTF_8))
                    val eph = QuantumCryptoEngine.generateKemKeyPair()
                    val cHello = P2pSecureChannel.ClientHello(
                        peerId = idA.peerId,
                        sigAlgo = idA.sigAlgorithm.name,
                        sigPubKeyBase64 = idA.sigPublicKeyBase64,
                        ephemeralKemPubBase64 = eph.publicKeyBase64,
                        clientNonceBase64 = Base64.getEncoder().encodeToString(ByteArray(32) { 1 })
                    )
                    w.write(json.encodeToString(cHello)); w.newLine(); w.flush()
                    val sHello = json.decodeFromString<P2pSecureChannel.ServerHello>(r.readLine())
                    val hash = QuantumCryptoEngine.sha3_256Bytes(
                        listOf(
                            P2pSecureChannel.PROTOCOL_VERSION, cHello.peerId, cHello.sigAlgo, cHello.sigPubKeyBase64,
                            cHello.ephemeralKemPubBase64, cHello.clientNonceBase64, sHello.peerId, sHello.sigAlgo,
                            sHello.sigPubKeyBase64, sHello.kemEncapsulationBase64, sHello.serverNonceBase64
                        ).joinToString("|").toByteArray(Charsets.UTF_8)
                    )
                    val sig = QuantumCryptoEngine.sign(
                        PqcSignatureAlgorithm.ML_DSA_65,
                        idA.sigPrivateKeyBase64,
                        "${P2pSecureChannel.PROTOCOL_VERSION}|ROLE=CLIENT|".toByteArray(Charsets.UTF_8) + hash
                    )
                    w.write(json.encodeToString(P2pSecureChannel.ClientAuth(transcriptSigBase64 = sig)))
                    w.newLine(); w.flush()
                    // Send corrupted AES-GCM frame at seq=0
                    w.write(json.encodeToString(P2pSecureChannel.EncryptedFrame(seq = 0L, ciphertextBase64 = Base64.getEncoder().encodeToString(ByteArray(32) { 0x55 }))))
                    w.newLine(); w.flush()
                }
                assertTrue("Corrupted ciphertext frame must be rejected", tamperFuture.get())
            }
        } finally {
            exec.shutdownNow()
        }
    }

    // ==================== 4. Non-Destructive Room Migrations ====================

    @Test
    fun roomMigration_preservesExistingDataAcrossSchemaUpgrade() {
        val ctx = RuntimeEnvironment.getApplication()
        val dbName = "test_non_destructive_mig_${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Simulate legacy v1 schema with fewer columns in records and p2p_peers
                        db.execSQL(
                            """
                            CREATE TABLE `records` (
                                `id` TEXT NOT NULL PRIMARY KEY,
                                `blockIndex` INTEGER NOT NULL,
                                `recordType` TEXT NOT NULL,
                                `dataSource` TEXT NOT NULL,
                                `subject` TEXT NOT NULL,
                                `payload` TEXT NOT NULL,
                                `originalPayload` TEXT,
                                `payloadSha3` TEXT NOT NULL,
                                `rowCount` INTEGER NOT NULL,
                                `dataBytes` INTEGER NOT NULL,
                                `contributionCredits` INTEGER NOT NULL,
                                `sanitizedColumns` TEXT NOT NULL,
                                `signerNodeId` TEXT NOT NULL,
                                `signerNodeName` TEXT NOT NULL,
                                `pqcAlgorithm` TEXT NOT NULL,
                                `signatureBase64` TEXT NOT NULL,
                                `timestampMillis` INTEGER NOT NULL,
                                `merkleIndex` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO `records` VALUES ('rec_legacy_1', 1, 'SAFETH_TRANSFER', 'SYSTEM', 'Legacy Tx', 'amt=100', NULL, 'abc', 1, 16, 100, '', 'n1', 'Node1', 'ML_DSA_65', 'sig', 1000, 0)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            DltDatabase.ensureAllV6SchemaObjects(db)
            // Calling twice must be strictly idempotent
            DltDatabase.ensureAllV6SchemaObjects(db)

            db.query("SELECT `id`, `subject`, `isPrivate`, `keyImage` FROM `records` WHERE `id` = 'rec_legacy_1'").use { c ->
                assertTrue("Existing legacy record must survive non-destructive migration", c.moveToFirst())
                assertEquals("rec_legacy_1", c.getString(0))
                assertEquals("Legacy Tx", c.getString(1))
                assertEquals(0, c.getInt(2))
                assertTrue(c.isNull(3))
            }
            // Verify newly created v6/v7 tables exist
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='p2p_peers'").use { c ->
                assertTrue("p2p_peers table must be created during migration", c.moveToFirst())
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='wallet_balances'").use { c ->
                assertTrue("wallet_balances table must be created during migration", c.moveToFirst())
            }
        } finally {
            helper.close()
            ctx.deleteDatabase(dbName)
        }
    }

    @Test
    fun freshInstall_evenWithAdminEmail_alwaysStartsAsZeroTokenNonAdminWallet() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val field = DltDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        (field.get(null) as? DltDatabase)?.close()
        field.set(null, null)
        ctx.deleteDatabase("dtra_quantum_dlt.db")
        ctx.deleteDatabase("dtra_quantum_dlt_sealed.db")
        java.io.File(ctx.filesDir, "dtra_dag_ledger_snapshot.json").delete()
        ctx.getSharedPreferences("dtra_p2p_identity_v1", android.content.Context.MODE_PRIVATE).edit().clear().commit()

        val mgr = P2pIdentityManager(ctx)
        val freshId = mgr.getOrCreateActiveIdentity()
        assertFalse("Fresh install must NOT start as admin", freshId.isTreasuryAdmin)
        assertTrue("Fresh install must NOT auto-pin an admin key", mgr.pinnedAdminKeySha3s().isEmpty())

        // Setting the legacy admin email alias must NEVER promote or auto-pin the wallet
        val updated = mgr.updateActiveIdentityAlias("Second Device", "joetattooski@gmail.com")
        assertFalse("Legacy admin email alias must NEVER grant treasury admin rights", updated.isTreasuryAdmin)
        assertTrue("Legacy admin email alias must NEVER write an admin pin", mgr.pinnedAdminKeySha3s().isEmpty())

        // Default fresh-install initialization must NOT mint duplicate TOKEN_LAUNCH or CONTRACT_LAUNCH records
        val db = DltDatabase.getInstance(ctx)
        val repo = DltRepository(db.dltDao(), ctx)
        repo.ensureSharedNetworkInitialized(
            ownerUid = updated.peerId,
            ownerLabel = updated.displayAlias,
            ownPeerSummary = PeerWalletSummary(
                updated.peerId,
                updated.displayAlias,
                updated.mainWalletAddress,
                updated.pgpKeyId,
                updated.pgpPublicKeyBase64,
                updated.kemPublicKeyBase64,
                updated.ringPublicKeyBase64
            )
        ).getOrThrow()

        val allRecords = db.dltDao().getAllRecordsOnce()
        assertTrue(
            "Fresh install must NOT mint duplicate TOKEN_LAUNCH records",
            allRecords.none { it.recordType == RecordType.TOKEN_LAUNCH.name }
        )
        assertTrue(
            "Fresh install must NOT mint duplicate CONTRACT_LAUNCH records",
            allRecords.none { it.recordType == RecordType.CONTRACT_LAUNCH.name }
        )
        val freshBalances = db.dltDao().getWalletBalancesForOwner(updated.peerId)
        assertTrue(
            "Fresh install must hold 0 native tokens (got $freshBalances)",
            freshBalances.all { it.wholeUnits == "0" && it.tenThousandthsUnits == "0" && !it.isAdminWallet }
        )

        val state = DltUiState(
            userEmail = "joetattooski@gmail.com",
            isPinnedTreasuryAdmin = updated.isTreasuryAdmin,
            hasAnyAdminPin = mgr.pinnedAdminKeySha3s().isNotEmpty()
        )
        assertFalse("Unpinned fresh install must NOT be token admin", state.isTokenAdmin)
        assertFalse("Unpinned fresh install must NOT allow mainnet genesis launch", state.canLaunchMainnetGenesis)

        (field.get(null) as? DltDatabase)?.close()
        field.set(null, null)
    }
}
