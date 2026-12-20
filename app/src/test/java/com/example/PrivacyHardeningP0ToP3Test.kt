package com.example

import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.DenominationBuckets
import com.example.crypto.GammaCalibrationTool
import com.example.crypto.HashRingFallback
import com.example.crypto.HashRingPrimary
import com.example.crypto.LabradorRangeProof
import com.example.crypto.LatticeRangeProofEngine
import com.example.crypto.MoneroParityGate
import com.example.crypto.NetworkAdversaryModel
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.crypto.RingType
import com.example.crypto.TrackingCommitment
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraSmartContractEngine
import com.example.dlt.EscrowStatus
import com.example.dlt.EscrowTransaction
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraConfidentialPrivacyContract
import com.example.dlt.contracts.DtraContractRegistry
import com.example.dlt.contracts.DtraEscrowFeedbackContract
import com.example.p2p.P2pEscrowDto
import com.example.p2p.P2pIdentityManager
import com.example.p2p.P2pInviteCodec
import com.example.p2p.P2pWireEnvelope
import com.example.p2p.PeerWalletSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivacyHardeningP0ToP3Test {

    private fun testValidator(
        id: String = "val_p0",
        name: String = "Validator-P0",
        ownerUid: String = "",
        isLocalDeviceNode: Boolean = true
    ): ValidatorNode {
        val sig = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
        val kem = QuantumCryptoEngine.generateKemKeyPair()
        return ValidatorNode(
            id = id,
            name = name,
            role = "Proposer",
            isOnline = true,
            ownerUid = ownerUid,
            isLocalDeviceNode = isLocalDeviceNode,
            sigAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
            sigPublicKeyBase64 = sig.publicKeyBase64,
            sigPrivateKeyBase64 = sig.privateKeyBase64,
            sigFingerprint = sig.fingerprintSha3,
            kemPublicKeyBase64 = kem.publicKeyBase64,
            kemPrivateKeyBase64 = kem.privateKeyBase64,
            kemFingerprint = kem.fingerprintSha3
        )
    }

    @Test
    fun p0_canonicalNullifier_rejectsSpoofedNonceAndTamperedHashFallback() {
        val kp = DagRingSignatureEngine.generateRingKeyPair(label = "coinA")
        val members = buildList {
            add(
                DagRingSignatureEngine.DagRingMember(
                    memberId = kp.keyId,
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = 10L,
                    dagVertexHash = "a".repeat(24),
                    isLivePeerKey = false,
                    assetId = "SAFETH",
                    denominationBucket = 100L,
                    isLedgerOutput = true
                )
            )
            repeat(15) { idx ->
                val d = DagRingSignatureEngine.generateRingKeyPair(label = "decoy_$idx")
                add(
                    DagRingSignatureEngine.DagRingMember(
                        memberId = d.keyId,
                        publicKeyBase64 = d.publicKeyBase64,
                        sourceRound = (idx % 6 + 1).toLong(),
                        dagVertexHash = QuantumCryptoEngine.sha3_256Hex("v$idx").take(24),
                        isLivePeerKey = false,
                        assetId = "SAFETH",
                        denominationBucket = 100L,
                        isLedgerOutput = true
                    )
                )
            }
        }
        val msg = QuantumCryptoEngine.sha3_256Hex("spend|100|SAFETH")
        val proof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = kp,
            ringMembersInput = members,
            messageDigestHex = msg,
            dagSelfParentHash = "1".repeat(64),
            dagOtherParentHash = "2".repeat(64),
            consensusRound = 11L,
            amountDisplay = "100 SAFETH",
            symbol = "SAFETH",
            ringType = RingType.SPEND,
            denominationBucket = 100L,
            eligiblePoolCount = 2_500
        )

        val ok = DagRingSignatureEngine.verifyDagRing(proof, msg)
        assertTrue("Valid canonical proof must verify: ${ok.failureReason}", ok.isValid)
        assertTrue(ok.canonicalNullifierVerified)
        assertTrue(ok.hashFallbackVerified)
        assertTrue(ok.poolThresholdMet)

        // Spoofed spendNonce must be rejected
        val spoofedNonce = proof.copy(spendNonce = "evil_attacker_nonce_override")
        val badNonce = DagRingSignatureEngine.verifyDagRing(spoofedNonce, msg)
        assertFalse("Spoofed spendNonce must be rejected", badNonce.isValid)

        // Tampered hash-ring fallback digest must be rejected
        val tamperedFallback = proof.copy(hashFallbackDigestHex = "f".repeat(64))
        val badFallback = DagRingSignatureEngine.verifyDagRing(tamperedFallback, msg)
        assertFalse("Tampered hash-ring fallback digest must fail", badFallback.isValid)

        // Tampered digest verification helper
        assertFalse(
            HashRingFallback.verifyBindingDigest(
                expectedDigestHex = proof.hashFallbackDigestHex,
                canonicalNullifierHex = "0".repeat(64),
                dagAnchorSha3 = proof.dagAnchorSha3,
                memberPublicKeysBase64 = proof.ringMembers.map { it.publicKeyBase64 },
                keyImageSha3 = proof.keyImageSha3,
                samplerVersion = proof.samplerVersion
            )
        )
        // Mismatched samplerVersion must fail canonical hash-ring binding check
        assertFalse(
            "Mismatched samplerVersion must not cross-verify",
            HashRingFallback.verifyBindingDigest(
                expectedDigestHex = proof.hashFallbackDigestHex,
                canonicalNullifierHex = proof.spendNonce,
                dagAnchorSha3 = proof.dagAnchorSha3,
                memberPublicKeysBase64 = proof.ringMembers.map { it.publicKeyBase64 },
                keyImageSha3 = proof.keyImageSha3,
                samplerVersion = "GAMMA-AGE-V2"
            )
        )
    }

    @Test
    fun p0_spendRingSelection_enforcesHomogeneityAndDeterministicGammaReplay() {
        val signerKp = DagRingSignatureEngine.generateRingKeyPair(label = "real_out")
        val signerOut = DagRingSignatureEngine.DagRingMember(
            memberId = "out_real",
            publicKeyBase64 = signerKp.publicKeyBase64,
            sourceRound = 12L,
            dagVertexHash = "c".repeat(24),
            isLivePeerKey = false,
            assetId = "SAFETH",
            denominationBucket = 100L,
            isLedgerOutput = true
        )
        val pool = (0 until 24).map { idx ->
            val kp = DagRingSignatureEngine.generateRingKeyPair(label = "u$idx")
            DagRingSignatureEngine.DagRingMember(
                memberId = "out_$idx",
                publicKeyBase64 = kp.publicKeyBase64,
                sourceRound = (idx % 10 + 1).toLong(),
                dagVertexHash = QuantumCryptoEngine.sha3_256Hex("o$idx").take(24),
                isLivePeerKey = false,
                assetId = "SAFETH",
                denominationBucket = 100L,
                isLedgerOutput = true
            )
        }
        val stateRoot = QuantumCryptoEngine.sha3_256Hex("STATE_ROOT_12")
        val ring1 = DagRingSignatureEngine.selectSpendDecoyRing(signerOut, pool, stateRoot, 16).getOrThrow()
        val ring2 = DagRingSignatureEngine.selectSpendDecoyRing(signerOut, pool, stateRoot, 16).getOrThrow()
        assertEquals(16, ring1.size)
        assertEquals(
            "Gamma sampler must be byte-for-byte deterministic",
            ring1.map { it.publicKeyBase64 },
            ring2.map { it.publicKeyBase64 }
        )

        val replay = DagRingSignatureEngine.replayVerifySpendRing(
            ringMembers = ring1,
            assetId = "SAFETH",
            denominationBucket = 100L,
            minRingSize = 16
        )
        assertTrue("Replay verification should pass: ${replay.second}", replay.first)

        // Mixing non-ledger validator identities into a SPEND ring must fail
        val nonLedger = pool.map { it.copy(isLedgerOutput = false) }
        val mixRes = DagRingSignatureEngine.selectSpendDecoyRing(signerOut, nonLedger, stateRoot, 16)
        assertTrue("Non-ledger identities must be rejected from SPEND ring", mixRes.isFailure)
    }

    @Test
    fun p0_denominationBuckets_conservationContractEnforced() {
        val decomposed = DenominationBuckets.decompose(12_345L)
        assertEquals(mapOf(10_000L to 1, 1_000L to 2, 100L to 3, 10L to 4, 1L to 5), decomposed)
        assertTrue(DenominationBuckets.verifyConservation(mapOf(1000L to 1), mapOf(100L to 9, 10L to 9), mapOf(10L to 1)).first)
        assertFalse(DenominationBuckets.verifyConservation(mapOf(1000L to 1), mapOf(1000L to 2)).first)
        assertFalse(DenominationBuckets.verifyConservation(mapOf(100L to -1), mapOf(100L to 1)).first)

        val caller = testValidator()
        val contract = DtraConfidentialPrivacyContract()
        val okRes = contract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyBucketConservation",
                arguments = mapOf("inputBuckets" to "1000:1", "outputBuckets" to "100:9,10:9", "feeBuckets" to "10:1")
            )
        )
        assertTrue(okRes.success)
        val badRes = contract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyBucketConservation",
                arguments = mapOf("inputBuckets" to "100:1", "outputBuckets" to "1000:1")
            )
        )
        assertFalse(badRes.success)
    }

    @Test
    fun p1_adversaryBound_padding_subnets_onionInvite_andNoOriginPeerId() {
        val bound = NetworkAdversaryModel.computePassiveAdversaryBound(totalNodes = 100, colludingNodes = 10, stemHops = 3)
        assertEquals(0.1, bound.firstHopCaptureProb, 1e-9)
        assertEquals(1.0 - Math.pow(0.9, 3.0), bound.originLeakProbabilityEpsilon, 1e-9)
        assertTrue(bound.derivationModel.contains("STEM_CAPTURE_UPPER_BOUND"))
        assertTrue(bound.summaryFormula.contains("STEM-CAPTURE UPPER_BOUND"))

        val raw = "{\"msg\":\"hello\"}"
        val padded = NetworkAdversaryModel.padToFixedBucket(raw)
        assertEquals(1024, padded.length)
        assertEquals(raw, padded.trim())

        assertEquals("198.51.100.0/24", NetworkAdversaryModel.ipv4Subnet24("198.51.100.42"))
        assertEquals("AS-TOR-ONION", NetworkAdversaryModel.estimatedAsnBucket("abc.onion"))

        // P1-6: DandelionStemRelay has no originPeerId field
        val propNames = P2pWireEnvelope.DandelionStemRelay::class.java.declaredFields.map { it.name }
        assertFalse("originPeerId must be removed from DandelionStemRelay", "originPeerId" in propNames)

        // P1-7: Invite URI encodes .onion with ZERO raw IP leakage
        val peer = PeerWalletSummary("peer_xyz", "Alice", "dtra-pq1xyz", "0xPGP")
        val uri = P2pInviteCodec.encode("203.0.113.55", 9001, peer)
        assertFalse("Raw IP must never appear in invite URI", uri.contains("203.0.113.55"))
        assertTrue(uri.contains(".onion"))
    }

    @Test
    fun p2_trackingCommitment_zeroPlaintextInLedgerAndP2pDto() {
        val validator = testValidator()
        val secretTracking = "1Z999AA10123456784"
        val salt = TrackingCommitment.generateSaltHex()
        val commitHash = TrackingCommitment.commitSha3(secretTracking, salt)

        val buyerKem = QuantumCryptoEngine.generateKemKeyPair()
        val sealed = TrackingCommitment.sealForBuyerKem("esc_1", "UPS", secretTracking, salt, buyerKem.publicKeyBase64)
        assertNotNull(sealed)
        val opened = TrackingCommitment.openForBuyerKem(sealed!!, buyerKem.privateKeyBase64, commitHash)
        assertEquals(secretTracking, opened?.trackingNumber)

        val wrongKem = QuantumCryptoEngine.generateKemKeyPair()
        assertNull(TrackingCommitment.openForBuyerKem(sealed, wrongKem.privateKeyBase64, commitHash))

        val rec = DltConsensusEngine.createEscrowTrackingRecord(
            escrowId = "esc_1",
            itemTitle = "Hardware Key",
            carrier = "UPS",
            trackingNumber = secretTracking,
            trackingStatus = "DELIVERED",
            signerNode = validator,
            saltHex = salt,
            trackingHashSha3 = commitHash
        )
        assertFalse("Plaintext tracking number must NOT appear in ledger subject", rec.subject.contains(secretTracking))
        assertFalse("Plaintext tracking number must NOT appear in ledger payload", rec.payload.contains(secretTracking))
        assertTrue(rec.payload.contains("tracking_hash=$commitHash"))

        val escrow = EscrowTransaction(
            id = "esc_1",
            itemId = "item_1",
            itemTitle = "Hardware Key",
            amountMicroSafeth = 5000L,
            buyerAddress = "dtra-pq1b",
            buyerPgpKeyId = "0xB",
            buyerPgpPublicKeyBase64 = "b",
            buyerPgpPrivateKeyBase64 = "priv",
            buyerArmoredPublicKey = "",
            sellerAddress = "dtra-pq1s",
            sellerPgpKeyId = "0xS",
            arbitratorNodeName = "arb",
            htlcHashLockSha3 = "h",
            htlcPreimage = "p",
            nftTokenId = "nft1",
            nftImagePath = "",
            nftImageSha3 = "i",
            status = EscrowStatus.DELIVERED_AWAITING_PGP,
            buyerArmoredApproval = null,
            fundingBlockIndex = 1,
            settlementBlockIndex = null,
            createdAtMillis = 1L,
            updatedAtMillis = 2L,
            trackingCarrier = "UPS",
            trackingNumber = secretTracking
        )
        val dto = P2pEscrowDto.fromDomain(escrow)
        assertEquals("Plaintext tracking must be blank on P2P DTO", "", dto.trackingNumber)
        assertTrue(dto.trackingHashSha3.isNotBlank())

        val contract = DtraEscrowFeedbackContract()
        val out = contract.execute(
            ContractCallInput(
                callerNode = validator,
                method = "updateTrackingDelivered",
                arguments = mapOf("escrowId" to "esc_1", "carrier" to "UPS", "trackingNumber" to secretTracking)
            )
        )
        assertFalse("Contract returnData must not echo plaintext tracking", out.returnData.contains(secretTracking))
    }

    @Test
    fun p3_identityVaultEncrypted_viewKeyOff_andParityGateReturns10Items() {
        val ctx = RuntimeEnvironment.getApplication()
        val mgr = P2pIdentityManager(ctx)
        val id = mgr.getOrCreateActiveIdentity()
        assertFalse("View-key delegation must default OFF", id.viewKeyDelegationEnabled)

        val prefs = ctx.getSharedPreferences("dtra_p2p_identity_v1", 0)
        val stored = prefs.getString("sovereign_identity_store", "").orEmpty()
        assertTrue("Persisted identity store must be AES-GCM encrypted", stored.startsWith("ENC:GCM1:"))
        assertFalse("Private key must not be stored in plaintext prefs", stored.contains(id.ringSecretKeyBase64))

        val encryptedExport = mgr.exportEncryptedBackupJson("StrongPassphrase!42")
        assertTrue(encryptedExport.contains("PBKDF2WithHmacSHA256"))
        assertFalse("Encrypted backup must not leak plaintext secret key", encryptedExport.contains(id.ringSecretKeyBase64))

        val gate = MoneroParityGate.evaluate(
            eligibleSpendOutputs = 42,
            activeRingMin = DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE,
            distinctSubnets = 1,
            totalMeshNodes = 4,
            isStrongBoxOrKeystoreBacked = false,
            isViewKeyDelegationOff = true,
            isOnionProxyBound = false,
            gammaSampleCount = 0
        )
        assertEquals(10, gate.size)
        assertEquals("TESTNET_SPEC", gate.first { it.id == 2 }.status)
        assertEquals("PENDING_POOL", gate.first { it.id == 4 }.status)
        assertEquals("PENDING_TRANSPORT", gate.first { it.id == 6 }.status)
        assertEquals("EXTERNAL_AUDIT", gate.first { it.id == 9 }.status)
        assertTrue(gate.first { it.id == 9 }.detail.contains("IACR Cryptology ePrint"))

        val gateWithProxyAndGamma = MoneroParityGate.evaluate(
            eligibleSpendOutputs = 2_500,
            activeRingMin = DagRingSignatureEngine.DEFAULT_MIN_RING_SIZE,
            distinctSubnets = 4,
            totalMeshNodes = 10,
            isStrongBoxOrKeystoreBacked = true,
            isViewKeyDelegationOff = true,
            isOnionProxyBound = true,
            gammaSampleCount = 500
        )
        assertEquals("PASS", gateWithProxyAndGamma.first { it.id == 2 }.status)
        assertEquals("PASS", gateWithProxyAndGamma.first { it.id == 6 }.status)

        // GammaCalibrationTool honestly reports INHERITED_MONERO_PRIOR below 500 samples
        val underSampled = GammaCalibrationTool.fitAndValidate(List(50) { 12.0 })
        assertFalse(underSampled.isValidatedOnDtra)
        assertEquals(GammaCalibrationTool.INHERITED_PRIOR_STATUS, underSampled.status)

        val calibratedSamples = List(500) { idx -> 8.0 + (idx % 9).toDouble() }
        val calibrated = GammaCalibrationTool.fitAndValidate(calibratedSamples)
        assertTrue(calibrated.isValidatedOnDtra)
        assertEquals(GammaCalibrationTool.VALIDATED_DTRA_STATUS, calibrated.status)
        assertTrue(calibrated.estimatedShape > 0.0)
        assertTrue(calibrated.estimatedRate > 0.0)

        // Per-bucket gate: 500 global samples spread across 5 buckets (100 each) MUST stay INHERITED_MONERO_PRIOR
        val sparseBuckets = (0 until 5).associate { b -> "SAFETH:${10L * (b + 1)}" to List(100) { 10.0 + (it % 5) } }
        val sparseFit = GammaCalibrationTool.fitPerBucket(sparseBuckets)
        assertTrue(sparseFit.values.all { !it.isValidatedOnDtra && it.status == GammaCalibrationTool.INHERITED_PRIOR_STATUS })

        val denseBuckets = mapOf(
            "SAFETH:100" to List(200) { 10.0 + (it % 7) },
            "SAFETH:1000" to List(100) { 12.0 + (it % 4) }
        )
        val denseFit = GammaCalibrationTool.fitPerBucket(denseBuckets)
        assertTrue(denseFit["SAFETH:100"]!!.isValidatedOnDtra)
        assertFalse(denseFit["SAFETH:1000"]!!.isValidatedOnDtra)
    }

    @Test
    fun contractsV21_resetAndRedeploy_clearsCachesAndRedeploysAllFive() {
        val caller = testValidator()
        val engine = DtraSmartContractEngine()

        // Seed privacy spent key-image cache with a valid canonical ML-LSAG proof & verify duplicate rejection
        val kp = DagRingSignatureEngine.generateRingKeyPair(label = "reset_coin")
        val members = buildList {
            add(
                DagRingSignatureEngine.DagRingMember(
                    memberId = kp.keyId,
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = 10L,
                    dagVertexHash = "a".repeat(24),
                    isLivePeerKey = false,
                    assetId = "SAFETH",
                    denominationBucket = 100L,
                    isLedgerOutput = true
                )
            )
            repeat(15) { idx ->
                val d = DagRingSignatureEngine.generateRingKeyPair(label = "r_decoy_$idx")
                add(
                    DagRingSignatureEngine.DagRingMember(
                        memberId = d.keyId,
                        publicKeyBase64 = d.publicKeyBase64,
                        sourceRound = (idx % 6 + 1).toLong(),
                        dagVertexHash = QuantumCryptoEngine.sha3_256Hex("rv$idx").take(24),
                        isLivePeerKey = false,
                        assetId = "SAFETH",
                        denominationBucket = 100L,
                        isLedgerOutput = true
                    )
                )
            }
        }
        val payloadDigest = QuantumCryptoEngine.sha3_256Hex("RESET_TEST_SPEND")
        val proof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = kp,
            ringMembersInput = members,
            messageDigestHex = payloadDigest,
            dagSelfParentHash = "1".repeat(64),
            dagOtherParentHash = "2".repeat(64),
            consensusRound = 11L,
            amountDisplay = "100 SAFETH",
            symbol = "SAFETH",
            ringType = RingType.SPEND,
            denominationBucket = 100L,
            eligiblePoolCount = 2_500
        )
        val proofJson = DagRingSignatureEngine.encodeProof(proof)
        val privacyContract = DtraContractRegistry.allContracts
            .filterIsInstance<DtraConfidentialPrivacyContract>()
            .first()
        val ringArgs = mapOf(
            "dagRingProofJson" to proofJson,
            "payloadSha3" to payloadDigest,
            "symbol" to "SAFETH"
        )
        val firstSpend = privacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = ringArgs
            )
        )
        assertTrue("First key image use should succeed: ${firstSpend.returnData}", firstSpend.success)
        val dupSpend = privacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = ringArgs
            )
        )
        assertFalse("Duplicate key image must be rejected before reset", dupSpend.success)

        // Single-admin mainnet reset MUST be rejected
        var singleAdminBlocked = false
        try {
            engine.resetAndRedeployAllContracts(
                caller = caller,
                roundNumber = 42L,
                isMainnetMode = true
            )
        } catch (_: SecurityException) {
            singleAdminBlocked = true
        }
        assertTrue("Single-admin reset must throw SecurityException on mainnet", singleAdminBlocked)

        // Intra-device 4-of-4 (all 4 local validators owned by the SAME device) MUST BE REJECTED
        val sameDeviceValidators = (1..4).map { idx ->
            testValidator(id = "local_v$idx", name = "Local-$idx", ownerUid = "device-A", isLocalDeviceNode = true)
        }
        val reason = "v2.1.0 threshold reset test"
        val sameDeviceApprovals = DtraSmartContractEngine.signThresholdResetApprovals(sameDeviceValidators, 42L, reason)
        var intraDeviceBlocked = false
        try {
            engine.resetAndRedeployAllContracts(
                caller = caller,
                roundNumber = 42L,
                validators = sameDeviceValidators,
                approvals = sameDeviceApprovals,
                reason = reason,
                isMainnetMode = true
            )
        } catch (_: SecurityException) {
            intraDeviceBlocked = true
        }
        assertTrue("4-of-4 signatures from a SINGLE device must throw SecurityException on mainnet", intraDeviceBlocked)

        // 2-of-4 DISTINCT devices MUST also be rejected (< THRESHOLD_RESET_QUORUM=3)
        val crossDeviceValidators = (1..4).map { idx ->
            testValidator(id = "val_q$idx", name = "Validator-Q$idx", ownerUid = "peer-device-$idx", isLocalDeviceNode = false)
        }
        val twoApprovals = DtraSmartContractEngine.signThresholdResetApprovals(crossDeviceValidators.take(2), 42L, reason)
        var twoOfFourBlocked = false
        try {
            engine.resetAndRedeployAllContracts(
                caller = caller,
                roundNumber = 42L,
                validators = crossDeviceValidators,
                approvals = twoApprovals,
                reason = reason,
                isMainnetMode = true
            )
        } catch (_: SecurityException) {
            twoOfFourBlocked = true
        }
        assertTrue("2-of-4 distinct devices must be rejected on mainnet", twoOfFourBlocked)

        // Spoofed devicePeerId on same-device approvals MUST be rejected
        val spoofedApprovals = sameDeviceApprovals.mapIndexed { idx, a ->
            a.copy(devicePeerId = "spoofed-peer-$idx")
        }
        var spoofBlocked = false
        try {
            engine.resetAndRedeployAllContracts(
                caller = caller,
                roundNumber = 42L,
                validators = sameDeviceValidators,
                approvals = spoofedApprovals,
                reason = reason,
                isMainnetMode = true
            )
        } catch (_: SecurityException) {
            spoofBlocked = true
        }
        assertTrue("Spoofed devicePeerId must be rejected on mainnet", spoofBlocked)

        // Sybil test: 3 DISTINCT profiles/identities sharing ONE network endpoint MUST be rejected (counts as 1 vote)
        val sameEndpointMap = mapOf(
            "peer-device-1" to "192.0.2.42:9001",
            "peer-device-2" to "192.0.2.42:9002",
            "peer-device-3" to "192.0.2.42:9003"
        )
        val livePeerIds = setOf("peer-device-1", "peer-device-2", "peer-device-3")
        val threeApprovals = DtraSmartContractEngine.signThresholdResetApprovals(crossDeviceValidators.take(3), 42L, reason)
        var sybilEndpointBlocked = false
        try {
            engine.resetAndRedeployAllContracts(
                caller = caller,
                roundNumber = 42L,
                validators = crossDeviceValidators,
                approvals = threeApprovals,
                reason = reason,
                isMainnetMode = true,
                authenticatedLivePeerIds = livePeerIds,
                peerEndpointsByPeerId = sameEndpointMap
            )
        } catch (_: SecurityException) {
            sybilEndpointBlocked = true
        }
        assertTrue("3 distinct identities from 1 network endpoint must be rejected on mainnet", sybilEndpointBlocked)

        // Non-live peer test: only 2 peers currently established as live P2P peers MUST be rejected
        var nonLivePeerBlocked = false
        try {
            engine.resetAndRedeployAllContracts(
                caller = caller,
                roundNumber = 42L,
                validators = crossDeviceValidators,
                approvals = threeApprovals,
                reason = reason,
                isMainnetMode = true,
                authenticatedLivePeerIds = setOf("peer-device-1", "peer-device-2"),
                peerEndpointsByPeerId = mapOf(
                    "peer-device-1" to "198.51.100.1:9001",
                    "peer-device-2" to "198.51.100.2:9001",
                    "peer-device-3" to "198.51.100.3:9001"
                )
            )
        } catch (_: SecurityException) {
            nonLivePeerBlocked = true
        }
        assertTrue("Non-live peer identity vote must be rejected on mainnet", nonLivePeerBlocked)

        // 3-of-4 DISTINCT live P2P device peers on 3 DISTINCT endpoints MUST succeed
        val resetState = engine.resetAndRedeployAllContracts(
            caller = caller,
            roundNumber = 42L,
            validators = crossDeviceValidators,
            approvals = threeApprovals,
            reason = reason,
            isMainnetMode = true,
            authenticatedLivePeerIds = livePeerIds,
            peerEndpointsByPeerId = mapOf(
                "peer-device-1" to "198.51.100.1:9001",
                "peer-device-2" to "198.51.100.2:9001",
                "peer-device-3" to "198.51.100.3:9001"
            )
        )
        assertEquals(1L, resetState.currentNonce)
        assertEquals(5, resetState.globalThreatScore)
        assertEquals(0, resetState.blockedThreatsCount)
        assertEquals(5, resetState.deployedContracts.size)
        assertTrue(resetState.deployedContracts.all { it.launchRound == 42L })
        assertTrue(resetState.deployedContracts.all { it.module.summary.contains("v2.1.0") })
        assertTrue(resetState.executionLog.first().adaptiveAdjustment.contains("CrossDeviceQuorum 3/4 PQ Devices Verified"))

        // Verify spent key image cache was cleared
        val afterReset = privacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = ringArgs
            )
        )
        assertTrue("Key image should be accepted again after runtime cache reset", afterReset.success)

        // Dev-only unprotected reset must explicitly label itself DEV_ONLY_UNPROTECTED_RESET
        val devReset = engine.resetAndRedeployAllContracts(
            caller = caller,
            roundNumber = 43L,
            isMainnetMode = false
        )
        assertTrue(devReset.executionLog.first().adaptiveAdjustment.contains("DEV_ONLY_UNPROTECTED_RESET"))
    }

    @Test
    fun p2_positiveFeedback_autoDeletesAllTrackingDataEverywhere() {
        val validator = testValidator()
        val contract = DtraEscrowFeedbackContract()
        val escrowId = "esc_purge_1"
        val secretTracking = "1Z999AA10198765432"

        // Commit tracking -> present in contract runtime cache
        contract.execute(
            ContractCallInput(
                callerNode = validator,
                method = "updateTrackingDelivered",
                arguments = mapOf(
                    "escrowId" to escrowId,
                    "carrier" to "UPS",
                    "trackingNumber" to secretTracking,
                    "isDelivered" to "true"
                )
            )
        )
        assertTrue(contract.hasTrackingCommitment(escrowId))

        // Negative feedback must NOT delete tracking
        val negRes = contract.execute(
            ContractCallInput(
                callerNode = validator,
                method = "releaseEscrowOnFeedback",
                arguments = mapOf("escrowId" to escrowId, "isPositive" to "false", "stars" to "2")
            )
        )
        assertTrue(negRes.success)
        assertTrue("Tracking must remain on negative feedback dispute", contract.hasTrackingCommitment(escrowId))

        // Positive feedback MUST auto-delete tracking
        val posRes = contract.execute(
            ContractCallInput(
                callerNode = validator,
                method = "releaseEscrowOnFeedback",
                arguments = mapOf("escrowId" to escrowId, "isPositive" to "true", "stars" to "5")
            )
        )
        assertTrue(posRes.success)
        assertTrue(posRes.returnData.contains("TRACKING_DELETED"))
        assertFalse("Tracking commitment must be purged on positive feedback", contract.hasTrackingCommitment(escrowId))

        // P2P wire DTO strips all tracking metadata when RELEASED_SETTLED
        val settled = EscrowTransaction(
            id = escrowId,
            itemId = "item_1",
            itemTitle = "Hardware Key",
            amountMicroSafeth = 5000L,
            buyerAddress = "dtra-pq1b",
            buyerPgpKeyId = "0xB",
            buyerPgpPublicKeyBase64 = "b",
            buyerPgpPrivateKeyBase64 = "priv",
            buyerArmoredPublicKey = "",
            sellerAddress = "dtra-pq1s",
            sellerPgpKeyId = "0xS",
            arbitratorNodeName = "arb",
            htlcHashLockSha3 = "h",
            htlcPreimage = "p",
            nftTokenId = "nft1",
            nftImagePath = "",
            nftImageSha3 = "i",
            status = EscrowStatus.RELEASED_SETTLED,
            buyerArmoredApproval = "sig",
            fundingBlockIndex = 1,
            settlementBlockIndex = 2,
            createdAtMillis = 1L,
            updatedAtMillis = 3L,
            trackingCarrier = "UPS",
            trackingNumber = secretTracking,
            trackingStatus = "DELIVERED",
            deliveredAtMillis = 2L
        )
        val dto = P2pEscrowDto.fromDomain(settled)
        assertEquals("", dto.trackingCarrier)
        assertEquals("", dto.trackingNumber)
        assertEquals("", dto.trackingHashSha3)
        assertEquals("", dto.encryptedTrackingEnvelopeJson)
        assertEquals(0L, dto.deliveredAtMillis)
        assertEquals(DltConsensusEngine.TRACKING_DELETED_STATUS, dto.trackingStatus)

        // Ledger verification: purged tracking record passes ONLY when authorized by a signed ESCROW_RELEASE
        val trackingRec = DltConsensusEngine.createEscrowTrackingRecord(
            escrowId = escrowId,
            itemTitle = "Hardware Key",
            carrier = "UPS",
            trackingNumber = secretTracking,
            trackingStatus = "DELIVERED",
            signerNode = validator
        )
        val purgedRec = trackingRec.copy(
            subject = "Tracking Deleted (Positive Feedback)",
            payload = "escrow=$escrowId;carrier=;tracking_hash=;status=${DltConsensusEngine.TRACKING_DELETED_STATUS}",
            sanitizedColumns = "",
            encryptedPayload = null
        )
        val releaseRec = DltConsensusEngine.createEscrowReleaseRecord(
            escrowId = escrowId,
            itemTitle = "Hardware Key",
            microSafethAmount = 5000L,
            buyerPgpKeyId = "0xB",
            htlcPreimage = "p",
            armoredApprovalSha3 = QuantumCryptoEngine.sha3_256Hex("sig"),
            signerNode = validator
        )
        val nodesById = mapOf(validator.id to validator)
        assertFalse(
            "Purged tracking without ESCROW_RELEASE attestation must fail verification",
            DltConsensusEngine.verifyRecord(purgedRec, nodesById, emptySet()).first
        )
        assertTrue(
            "Purged tracking backed by ESCROW_RELEASE must pass verification",
            DltConsensusEngine.verifyRecord(purgedRec, nodesById, setOf(escrowId)).first
        )
        assertTrue(releaseRec.payload.contains("tracking=${DltConsensusEngine.TRACKING_DELETED_STATUS}"))
    }

    @Test
    fun p1_hybridNetwork_lanSyncContinuesWhenOnionProxyUnbound() {
        val ctx = RuntimeEnvironment.getApplication()
        val mesh = com.example.p2p.DtraP2pMeshEngine(
            context = ctx,
            snapshotProvider = { error("unused") },
            snapshotMerger = { }
        )
        mesh.configureOnionProxy(null) // Simulate Orbot/I2P offline

        // Overlay (.onion) fails cleanly without stalling LAN peers
        var overlayFailedCleanly = false
        try {
            mesh.openOutboundSocket("abcdef1234567890.onion", 9001, timeoutMs = 200)
        } catch (_: java.io.IOException) {
            overlayFailedCleanly = true
        }
        assertTrue("Overlay .onion must fail cleanly when SOCKS5 proxy is unbound", overlayFailedCleanly)
        assertTrue(mesh.isOverlayHost("abcdef1234567890.onion"))
        assertFalse(mesh.isOverlayHost("127.0.0.1"))

        // Clear-net / LAN TCP loopback sync still connects normally
        java.net.ServerSocket(0).use { srv ->
            val port = srv.localPort
            mesh.openOutboundSocket("127.0.0.1", port, timeoutMs = 1_000).use { client ->
                assertTrue("LAN/clear-net TCP must remain reachable when Orbot/I2P is down", client.isConnected)
            }
        }
    }

    @Test
    fun evolutionary_labradorLatticeRangeProof_conservationAndConservationContract() {
        val caller = testValidator()
        val contract = DtraConfidentialPrivacyContract()

        // Valid LaBRADOR range & value conservation: 1000 + 500 = 1400 + 80 + 20 (fee)
        val proof = LatticeRangeProofEngine.proveRangeAndBalance(
            inputAmounts = listOf(1000L, 500L),
            outputAmounts = listOf(1400L, 80L),
            fee = 20L,
            inputBlindings = listOf("blind_in_1", "blind_in_2"),
            outputBlindings = listOf("blind_out_1", "blind_out_2"),
            feeBlinding = "fee_blind_0",
            assetId = "SAFETH"
        )
        val verifyRes = LatticeRangeProofEngine.verifyRangeProof(proof, declaredFee = 20L, assetId = "SAFETH")
        assertTrue("Valid LaBRADOR range proof must verify: ${verifyRes.second}", verifyRes.first)
        assertEquals(64, proof.rangeBits)
        assertTrue(proof.isBalanced)
        assertEquals(com.example.crypto.PqRangeProofEngine.SCHEME_ID, proof.proofVersion)
        assertTrue("Verified balance response bit-width must be positive and within M_127 bound", proof.balanceResponseNorm in 1L..115L)

        // Invalid fee mismatch
        val badFeeRes = LatticeRangeProofEngine.verifyRangeProof(proof, declaredFee = 50L, assetId = "SAFETH")
        assertFalse("Fee mismatch must fail verification", badFeeRes.first)

        // Invalid assetId mismatch
        val badAssetRes = LatticeRangeProofEngine.verifyRangeProof(proof, declaredFee = 20L, assetId = "USDT")
        assertFalse("AssetId mismatch must fail verification", badAssetRes.first)

        // Unbalanced inputs/outputs (imbalance: in = 1000, out = 2000, fee = 0)
        val unbalancedProof = LatticeRangeProofEngine.proveRangeAndBalance(
            inputAmounts = listOf(1000L),
            outputAmounts = listOf(2000L),
            fee = 0L,
            inputBlindings = listOf("b1"),
            outputBlindings = listOf("b2"),
            assetId = "SAFETH"
        )
        assertFalse("Unbalanced proof must have isBalanced=false", unbalancedProof.isBalanced)
        val unbalancedRes = LatticeRangeProofEngine.verifyRangeProof(unbalancedProof, declaredFee = 0L, assetId = "SAFETH")
        assertFalse("Unbalanced proof must be rejected by verifier", unbalancedRes.first)

        // Smart Contract execution: verifyLatticeRangeProof
        val proofJson = LatticeRangeProofEngine.encodeProof(proof)
        val contractRes = contract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyLatticeRangeProof",
                arguments = mapOf(
                    "rangeProofJson" to proofJson,
                    "declaredFee" to "20",
                    "assetId" to "SAFETH"
                )
            )
        )
        assertTrue("Contract verifyLatticeRangeProof must succeed: ${contractRes.returnData}", contractRes.success)
        assertTrue(contractRes.returnData.contains("LABRADOR_RANGE_PROOF_VERIFIED"))

        // Contract execution: verifyBucketConservation automatically delegates to LaBRADOR when rangeProofJson is provided
        val delegateRes = contract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyBucketConservation",
                arguments = mapOf(
                    "rangeProofJson" to proofJson,
                    "declaredFee" to "20",
                    "assetId" to "SAFETH"
                )
            )
        )
        assertTrue("verifyBucketConservation delegation to LaBRADOR must succeed", delegateRes.success)
        assertTrue(delegateRes.returnData.contains("LABRADOR_DELEGATION_VERIFIED"))
    }

    @Test
    fun evolutionary_dynamicRingSizeScaling_andUnifiedPoolReplay() {
        // Test dynamic ring scaling curve
        assertEquals(16, DagRingSignatureEngine.dynamicTargetRingSize(0))
        assertEquals(16, DagRingSignatureEngine.dynamicTargetRingSize(1_999))
        assertEquals(32, DagRingSignatureEngine.dynamicTargetRingSize(2_000))
        assertEquals(32, DagRingSignatureEngine.dynamicTargetRingSize(3_999))
        assertEquals(48, DagRingSignatureEngine.dynamicTargetRingSize(4_000))
        assertEquals(48, DagRingSignatureEngine.dynamicTargetRingSize(7_999))
        assertEquals(64, DagRingSignatureEngine.dynamicTargetRingSize(8_000))
        assertEquals(64, DagRingSignatureEngine.dynamicTargetRingSize(15_999))
        assertEquals(96, DagRingSignatureEngine.dynamicTargetRingSize(16_000))
        assertEquals(96, DagRingSignatureEngine.dynamicTargetRingSize(31_999))
        assertEquals(128, DagRingSignatureEngine.dynamicTargetRingSize(32_000))
        assertEquals(128, DagRingSignatureEngine.dynamicTargetRingSize(100_000))

        // Create unified pool of outputs with diverse denomination buckets
        val signerKp = DagRingSignatureEngine.generateRingKeyPair(label = "unified_real")
        val signerOut = DagRingSignatureEngine.DagRingMember(
            memberId = "out_u_real",
            publicKeyBase64 = signerKp.publicKeyBase64,
            sourceRound = 20L,
            dagVertexHash = "e".repeat(24),
            isLivePeerKey = false,
            assetId = "SAFETH",
            denominationBucket = 0L, // Unified pool output
            isLedgerOutput = true
        )
        val pool = (0 until 35).map { idx ->
            val kp = DagRingSignatureEngine.generateRingKeyPair(label = "u_decoy_$idx")
            val bucket = when (idx % 3) {
                0 -> 0L
                1 -> 100L
                else -> 1000L
            }
            DagRingSignatureEngine.DagRingMember(
                memberId = "out_u_$idx",
                publicKeyBase64 = kp.publicKeyBase64,
                sourceRound = (idx % 12 + 1).toLong(),
                dagVertexHash = QuantumCryptoEngine.sha3_256Hex("uo$idx").take(24),
                isLivePeerKey = false,
                assetId = "SAFETH",
                denominationBucket = bucket,
                isLedgerOutput = true
            )
        }
        val stateRoot = QuantumCryptoEngine.sha3_256Hex("STATE_ROOT_UNIFIED")
        // Select ring of size 32 with isUnifiedPool = true
        val ringRes = DagRingSignatureEngine.selectSpendDecoyRing(
            signerOutput = signerOut,
            ledgerOutputs = pool,
            ledgerStateRootSha3 = stateRoot,
            targetRingSize = 32,
            isUnifiedPool = true
        )
        assertTrue("Unified pool ring selection must succeed", ringRes.isSuccess)
        val ring = ringRes.getOrThrow()
        assertEquals(32, ring.size)

        // Verify replay verification passes across mixed buckets in unified mode
        val replayRes = DagRingSignatureEngine.replayVerifySpendRing(
            ringMembers = ring,
            assetId = "SAFETH",
            denominationBucket = 0L,
            minRingSize = 32,
            isUnifiedPool = true
        )
        assertTrue("Unified pool replay verification must pass: ${replayRes.second}", replayRes.first)
    }

    @Test
    fun evolutionary_primarySha3HashRing_verifiesStandaloneAndRejectsTampering() {
        val kp = DagRingSignatureEngine.generateRingKeyPair(label = "primary_coin")
        val members = buildList {
            add(
                DagRingSignatureEngine.DagRingMember(
                    memberId = kp.keyId,
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = 15L,
                    dagVertexHash = "p".repeat(24),
                    isLivePeerKey = false,
                    assetId = "SAFETH",
                    denominationBucket = 0L,
                    isLedgerOutput = true
                )
            )
            repeat(15) { idx ->
                val d = DagRingSignatureEngine.generateRingKeyPair(label = "p_decoy_$idx")
                add(
                    DagRingSignatureEngine.DagRingMember(
                        memberId = d.keyId,
                        publicKeyBase64 = d.publicKeyBase64,
                        sourceRound = (idx % 8 + 1).toLong(),
                        dagVertexHash = QuantumCryptoEngine.sha3_256Hex("pv$idx").take(24),
                        isLivePeerKey = false,
                        assetId = "SAFETH",
                        denominationBucket = 0L,
                        isLedgerOutput = true
                    )
                )
            }
        }
        val msg = QuantumCryptoEngine.sha3_256Hex("spend|primary_sha3_ring")
        val proof = DagRingSignatureEngine.signDagRing(
            signerKeyPair = kp,
            ringMembersInput = members,
            messageDigestHex = msg,
            dagSelfParentHash = "3".repeat(64),
            dagOtherParentHash = "4".repeat(64),
            consensusRound = 16L,
            amountDisplay = "250 SAFETH",
            symbol = "SAFETH",
            ringType = RingType.SPEND,
            denominationBucket = 0L,
            eligiblePoolCount = 2_500
        )

        val verifyResult = DagRingSignatureEngine.verifyDagRing(proof, msg)
        assertTrue("Proof must be valid: ${verifyResult.failureReason}", verifyResult.isValid)
        assertTrue("Primary SHA3 hash ring must be verified", verifyResult.isHashRingPrimaryVerified)
        assertTrue("ML-LSAG lattice proof must be verified", verifyResult.isLatticeProofVerified)
        assertEquals("HASH_RING_PRIMARY_SHA3 (NIST FIPS 202) + ML-LSAG_V2 (NIST PQC)", verifyResult.primaryArchitecture)

        // Standalone verification directly via HashRingPrimary
        val standaloneOk = HashRingPrimary.verifyStandalonePrimaryHashRing(
            expectedDigestHex = proof.hashFallbackDigestHex,
            canonicalNullifierHex = proof.spendNonce,
            dagAnchorSha3 = proof.dagAnchorSha3,
            memberPublicKeysBase64 = proof.ringMembers.map { it.publicKeyBase64 },
            keyImageSha3 = proof.keyImageSha3,
            samplerVersion = proof.samplerVersion
        )
        assertTrue("Standalone HashRingPrimary check must succeed without lattice engine", standaloneOk)

        // Tampering any member public key must fail standalone check
        val tamperedMembers = proof.ringMembers.map { it.publicKeyBase64 }.toMutableList()
        tamperedMembers[1] = "TamperedKeyBase64=="
        val tamperedMemberOk = HashRingPrimary.verifyStandalonePrimaryHashRing(
            expectedDigestHex = proof.hashFallbackDigestHex,
            canonicalNullifierHex = proof.spendNonce,
            dagAnchorSha3 = proof.dagAnchorSha3,
            memberPublicKeysBase64 = tamperedMembers,
            keyImageSha3 = proof.keyImageSha3,
            samplerVersion = proof.samplerVersion
        )
        assertFalse("Tampered member key must be rejected by HashRingPrimary", tamperedMemberOk)

        // Tampering canonical nullifier must fail
        val tamperedNullifierOk = HashRingPrimary.verifyStandalonePrimaryHashRing(
            expectedDigestHex = proof.hashFallbackDigestHex,
            canonicalNullifierHex = "0".repeat(64),
            dagAnchorSha3 = proof.dagAnchorSha3,
            memberPublicKeysBase64 = proof.ringMembers.map { it.publicKeyBase64 },
            keyImageSha3 = proof.keyImageSha3,
            samplerVersion = proof.samplerVersion
        )
        assertFalse("Tampered nullifier must be rejected by HashRingPrimary", tamperedNullifierOk)
    }

    @Test
    fun evolutionary_moneroParityGate_honestyEnforcement() {
        // Low pool and low subnet configuration
        val lowGate = MoneroParityGate.evaluate(
            eligibleSpendOutputs = 500,
            activeRingMin = 16,
            distinctSubnets = 2,
            totalMeshNodes = 4,
            isStrongBoxOrKeystoreBacked = true,
            isViewKeyDelegationOff = true,
            isOnionProxyBound = true,
            gammaSampleCount = 500
        )
        // Item 3: Amount privacy with LaBRADOR is PASS
        val item3 = lowGate.first { it.id == 3 }
        assertEquals("PASS", item3.status)
        assertTrue(item3.detail.contains("LaBRADOR"))

        // Item 4: Output pool depth is strictly PENDING_POOL when < 2000
        val item4Low = lowGate.first { it.id == 4 }
        assertEquals("PENDING_POOL", item4Low.status)
        assertTrue("Item 4 detail must mention ledger outputs", item4Low.detail.contains("ledger outputs"))

        // Item 5: Network topology is strictly PENDING_POOL when < 4 subnets
        val item5Low = lowGate.first { it.id == 5 }
        assertEquals("PENDING_POOL", item5Low.status)
        assertTrue("Item 5 detail must mention subnets", item5Low.detail.contains("subnets"))

        // Item 9: External audit mentions IACR ePrint and NIST PQC Forum
        val item9 = lowGate.first { it.id == 9 }
        assertEquals("EXTERNAL_AUDIT", item9.status)
        assertTrue(item9.detail.contains("IACR Cryptology ePrint"))
        assertTrue(item9.detail.contains("NIST PQC Forum"))

        // High pool and multi-subnet configuration promotes Item 4 and Item 5 to PASS
        val matureGate = MoneroParityGate.evaluate(
            eligibleSpendOutputs = 2_500,
            activeRingMin = 32,
            distinctSubnets = 5,
            totalMeshNodes = 12,
            isStrongBoxOrKeystoreBacked = true,
            isViewKeyDelegationOff = true,
            isOnionProxyBound = true,
            gammaSampleCount = 500
        )
        val item4Mature = matureGate.first { it.id == 4 }
        assertEquals("PASS", item4Mature.status)

        val item5Mature = matureGate.first { it.id == 5 }
        assertEquals("PASS", item5Mature.status)
    }

    @Test
    fun evolutionary_verifyLatticeRangeProof_contractOutput() {
        val caller = testValidator()
        val contract = DtraConfidentialPrivacyContract()
        val proof = LatticeRangeProofEngine.proveRangeAndBalance(
            inputAmounts = listOf(2000L),
            outputAmounts = listOf(1980L),
            fee = 20L,
            inputBlindings = listOf("in"),
            outputBlindings = listOf("out"),
            assetId = "SAFETH"
        )
        val proofJson = LatticeRangeProofEngine.encodeProof(proof)
        val contractRes = contract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyLatticeRangeProof",
                arguments = mapOf(
                    "rangeProofJson" to proofJson,
                    "declaredFee" to "20",
                    "assetId" to "SAFETH"
                )
            )
        )
        assertTrue(contractRes.success)
        assertTrue(contractRes.returnData.contains("LABRADOR_RANGE_PROOF_VERIFIED"))
    }
}



