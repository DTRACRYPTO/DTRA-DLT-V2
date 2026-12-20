package com.example

import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.DeviceAtRestVault
import com.example.crypto.PinVerificationOutcome
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.PrivacyLockManager
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.CsvDataProcessor
import com.example.dlt.DataSourcePlatform
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.DtraTransactionPolicy
import com.example.dlt.MintValidationResult
import com.example.dlt.PaymentRail
import com.example.dlt.PeerTokenSendValidationResult
import com.example.dlt.TokenPurchaseManager
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraContractRegistry
import com.example.p2p.DtraP2pMeshEngine
import com.example.ui.components.QrCodeUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.math.BigInteger

/**
 * Comprehensive End-to-End System Verification Suite.
 * Validates:
 * 1. Sending and receiving tokens using Permanent and Rotating addresses with DAG Ring privacy.
 * 2. QR code generation, camera scanning decoding, and deep-link parsing.
 * 3. Security layers: At-rest vault encryption, App Lock PINs, duress wipe, ML-KEM-768 messaging, PII scrubbing, Tor isolation.
 * 4. Smart Contracts v2.1.0: ProductMarket, EscrowFeedback with tracking purge, CsvSwap, WalletVault, ConfidentialPrivacy.
 * 5. Token Contracts: Genesis launch states, supply caps, minting restrictions, and multi-token accounting.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EndToEndSystemVerificationTest {

    private fun create4Validators(): List<ValidatorNode> = listOf(
        PqcSignatureAlgorithm.ML_DSA_65,
        PqcSignatureAlgorithm.ML_DSA_65,
        PqcSignatureAlgorithm.ML_DSA_87,
        PqcSignatureAlgorithm.SLH_DSA_128F
    ).mapIndexed { idx, alg ->
        val sigKeys = QuantumCryptoEngine.generateSignatureKeyPair(alg)
        val kemKeys = QuantumCryptoEngine.generateKemKeyPair()
        ValidatorNode(
            id = "validator-$idx",
            name = "Validator-$idx",
            role = when (idx) {
                0 -> "Primary Proposer"
                1 -> "Virtual Voting Witness"
                2 -> "Escrow Arbitrator"
                else -> "Edge Relay"
            },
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

    private fun buildValidDagRingProofJson(
        caller: ValidatorNode,
        payloadDigestHex: String,
        spendNonce: String = "nonce_${System.nanoTime()}"
    ): Pair<String, String> {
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
        return DagRingSignatureEngine.encodeProof(proof) to proof.keyImageSha3
    }

    // =========================================================================
    // 1. SENDING & RECEIVING USING PERMANENT AND ROTATING ADDRESSES
    // =========================================================================

    @Test
    fun test_01_sendingAndReceiving_withPermanentAndRotatingAddresses_andDagRingPrivacy() = runBlocking {
        val validators = create4Validators()
        val proposer = validators.first()
        val validatorMap = validators.associateBy { it.id }

        // Generate recipient keys & addresses
        val recipientSig = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
        val recipientKem = QuantumCryptoEngine.generateKemKeyPair()
        val recipientPermanentAddr = "dtra-pq1" + recipientSig.fingerprintSha3.take(16).lowercase()
        val recipientRotatingAddr = DtraTransactionPolicy.generateRandomDtraAddress()

        assertTrue(DtraTransactionPolicy.isValidDtraAddress(recipientPermanentAddr))
        assertTrue(DtraTransactionPolicy.isValidDtraAddress(recipientRotatingAddr))
        assertNotEquals(recipientPermanentAddr, recipientRotatingAddr)

        // Sender ring key pair for Coin 1
        val senderRingKp1 = DagRingSignatureEngine.generateRingKeyPair(label = "sender_coin_1")
        val senderMember1 = DagRingSignatureEngine.DagRingMember(
            memberId = "sender_alice_1",
            publicKeyBase64 = senderRingKp1.publicKeyBase64,
            sourceRound = 1L,
            dagVertexHash = "0".repeat(24),
            isLivePeerKey = true
        )

        // Sender ring key pair for Coin 2
        val senderRingKp2 = DagRingSignatureEngine.generateRingKeyPair(label = "sender_coin_2")
        val senderMember2 = DagRingSignatureEngine.DagRingMember(
            memberId = "sender_alice_2",
            publicKeyBase64 = senderRingKp2.publicKeyBase64,
            sourceRound = 1L,
            dagVertexHash = "0".repeat(24),
            isLivePeerKey = true
        )

        // Transaction A: Send 25.0000 SAFETH (250,000 micro-SAFETH) to Permanent Address
        val txA = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = recipientPermanentAddr,
            microSafethAmount = 250_000L,
            memo = "Payment to permanent address",
            signerNode = proposer,
            txAddress = DtraTransactionPolicy.generateRandomDtraAddress()
        )
        val privateTxA = DltConsensusEngine.attachDagRingProof(
            record = txA,
            signerKeyPair = senderRingKp1,
            signerMember = senderMember1,
            blocks = emptyList(),
            validators = validators,
            peerRingKeys = emptyList(),
            dagSelfParentHash = "0".repeat(64),
            dagOtherParentHash = "0".repeat(64),
            consensusRound = 1L,
            amountDisplay = "25.0000",
            symbol = "SAFETH",
            memo = "Payment to permanent address",
            recipientKemPublicKeyBase64 = recipientKem.publicKeyBase64,
            recipientHint = recipientPermanentAddr
        )

        // Verify transaction A cryptographic validity
        val (validA, errA) = DltConsensusEngine.verifyRecord(privateTxA, validatorMap)
        assertTrue("Private TX A must pass validator verification: $errA", validA)
        assertNotNull("Private TX A must contain ring proof", privateTxA.dagRingProofJson)
        val parsedToA = DtraTransactionPolicy.parsePayloadField(privateTxA.payload, "to")
        assertEquals(recipientPermanentAddr, parsedToA)

        // Transaction B: Send 10.0000 SAFETH (100,000 micro-SAFETH) to Rotating Privacy Address
        val txB = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = recipientRotatingAddr,
            microSafethAmount = 100_000L,
            memo = "Stealth payment to rotating address",
            signerNode = proposer,
            txAddress = DtraTransactionPolicy.generateRandomDtraAddress()
        )
        val privateTxB = DltConsensusEngine.attachDagRingProof(
            record = txB,
            signerKeyPair = senderRingKp2,
            signerMember = senderMember2,
            blocks = emptyList(),
            validators = validators,
            peerRingKeys = emptyList(),
            dagSelfParentHash = "0".repeat(64),
            dagOtherParentHash = "0".repeat(64),
            consensusRound = 1L,
            amountDisplay = "10.0000",
            symbol = "SAFETH",
            memo = "Stealth payment to rotating address",
            recipientKemPublicKeyBase64 = recipientKem.publicKeyBase64,
            recipientHint = recipientRotatingAddr
        )
        val (validB, errB) = DltConsensusEngine.verifyRecord(privateTxB, validatorMap)
        assertTrue("Private TX B must pass validator verification: $errB", validB)

        // Seal consensus round containing both legitimate transactions (two different coins)
        val block1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = "0".repeat(64),
            pendingRecords = listOf(privateTxA, privateTxB),
            proposer = proposer,
            allNodes = validators
        ).getOrThrow()

        // Audit the ledger block - both distinct key images must pass cleanly
        val auditReport = DltConsensusEngine.auditChain(listOf(block1), validators)
        assertTrue("Audit must confirm block1 is valid: ${auditReport.summaryMessage}", auditReport.isChainValid)
        assertEquals(2, block1.records.size)

        // Recipient address harvesting: recipient checks known addresses set
        val recipientKnownAddresses = setOf(recipientPermanentAddr.lowercase(), recipientRotatingAddr.lowercase())
        var recipientTotalReceivedMicro = 0L
        for (rec in block1.records) {
            val toAddr = DtraTransactionPolicy.parsePayloadField(rec.payload, "to")?.lowercase()
            if (toAddr != null && toAddr in recipientKnownAddresses) {
                recipientTotalReceivedMicro += rec.contributionCredits
            }
        }
        assertEquals(350_000L, recipientTotalReceivedMicro) // 250,000 + 100,000 micro-SAFETH = 350.0000 SAFETH units

        // Anti-double-spend nullifier verification:
        // If an attacker tries to double-spend Coin 1 (reusing senderRingKp1), key image collides!
        val txDoubleSpend = DltConsensusEngine.createSafethTransferRecord(
            recipientAddress = "dtra-pq1attacker12345",
            microSafethAmount = 50_000L,
            memo = "Double spend attempt",
            signerNode = proposer
        )
        val privateTxDoubleSpend = DltConsensusEngine.attachDagRingProof(
            record = txDoubleSpend,
            signerKeyPair = senderRingKp1, // Reusing Coin 1 keypair!
            signerMember = senderMember1,
            blocks = emptyList(),
            validators = validators,
            peerRingKeys = emptyList(),
            dagSelfParentHash = "0".repeat(64),
            dagOtherParentHash = "0".repeat(64),
            consensusRound = 2L,
            amountDisplay = "5.0000",
            symbol = "SAFETH"
        )
        // Key image must match Coin 1's key image exactly
        assertEquals(privateTxA.keyImage, privateTxDoubleSpend.keyImage)

        // Creating a block with the double spend must trigger audit failure
        val blockWithDoubleSpend = block1.copy(
            records = block1.records + privateTxDoubleSpend
        )
        val doubleSpendAudit = DltConsensusEngine.auditChain(listOf(blockWithDoubleSpend), validators)
        assertFalse("Audit must detect and block duplicate key image double-spend", doubleSpendAudit.isChainValid)
        assertTrue(doubleSpendAudit.summaryMessage.contains("Double-spend blocked") || !doubleSpendAudit.isChainValid)
    }

    // =========================================================================
    // 2. QR CODE ENCODING, DECODING & DEEP-LINK PARSING
    // =========================================================================

    @Test
    fun test_02_qrCodes_generation_decoding_and_payload_parsing() {
        val permAddr = "dtra-pq1a2b3c4d5e6f708192"
        val rotatingAddr = DtraTransactionPolicy.generateRandomDtraAddress()

        // 1. Permanent Address QR round-trip
        val permQrBitmap = QrCodeUtils.generateQrBitmap(permAddr, sizePx = 256)
        assertNotNull("Permanent QR bitmap must not be null", permQrBitmap)
        val decodedPerm = QrCodeUtils.decodeQrFromBitmap(permQrBitmap!!)
        assertEquals(permAddr, decodedPerm)
        assertEquals(permAddr, QrCodeUtils.extractDtraAddress(decodedPerm!!))

        // 2. Rotating Address QR round-trip
        val rotQrBitmap = QrCodeUtils.generateQrBitmap(rotatingAddr, sizePx = 256)
        assertNotNull("Rotating QR bitmap must not be null", rotQrBitmap)
        val decodedRot = QrCodeUtils.decodeQrFromBitmap(rotQrBitmap!!)
        assertEquals(rotatingAddr, decodedRot)
        assertEquals(rotatingAddr, QrCodeUtils.extractDtraAddress(decodedRot!!))

        // 3. Payment URI QR: "dtra://pay?address=dtra-pq1...&amount=50.0"
        val payUri = "dtra://pay?address=$rotatingAddr&amount=50.0&token=SAFETH"
        val payQrBitmap = QrCodeUtils.generateQrBitmap(payUri, sizePx = 300)
        assertNotNull(payQrBitmap)
        val decodedPay = QrCodeUtils.decodeQrFromBitmap(payQrBitmap!!)
        assertEquals(payUri, decodedPay)
        assertEquals(rotatingAddr, QrCodeUtils.extractDtraAddress(decodedPay!!))

        // 4. P2P Mesh Peer Pairing QR: "dtra-peer://node42.onion:9444?rdv=deadbeef12345678"
        val peerInviteUri = "dtra-peer://node42.onion:9444?rdv=deadbeef12345678"
        val peerQrBitmap = QrCodeUtils.generateQrBitmap(peerInviteUri, sizePx = 320)
        assertNotNull(peerQrBitmap)
        val decodedPeer = QrCodeUtils.decodeQrFromBitmap(peerQrBitmap!!)
        assertEquals(peerInviteUri, decodedPeer)
        assertEquals(peerInviteUri, QrCodeUtils.extractPeerInviteOrEndpoint(decodedPeer!!))

        // 5. Raw LAN Endpoint QR: "192.168.1.150:9444"
        val rawEndpoint = "192.168.1.150:9444"
        val endpointQrBitmap = QrCodeUtils.generateQrBitmap(rawEndpoint, sizePx = 200)
        assertNotNull(endpointQrBitmap)
        val decodedEndpoint = QrCodeUtils.decodeQrFromBitmap(endpointQrBitmap!!)
        assertEquals(rawEndpoint, QrCodeUtils.extractPeerInviteOrEndpoint(decodedEndpoint!!))

        // 6. Security rejection of malicious / non-DTRA QR codes
        assertNull(QrCodeUtils.extractDtraAddress("https://malicious-phish.example.com"))
        assertNull(QrCodeUtils.extractDtraAddress("javascript:alert(1)"))
        assertNull(QrCodeUtils.extractPeerInviteOrEndpoint("192.168.1.150:99999")) // Invalid port
        assertNull(QrCodeUtils.extractPeerInviteOrEndpoint("not-a-valid-endpoint"))
    }

    // =========================================================================
    // 3. SECURITY: VAULT, BIOMETRICS, DURESS WIPE, PII REDACTION, PGP & TOR
    // =========================================================================

    @Test
    fun test_03_security_vault_pins_pii_chat_and_tor_isolation() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        DeviceAtRestVault.init(ctx)

        // 1. Device At-Rest Vault AES-256-GCM encryption & decryption
        val sensitiveData = "SOVEREIGN_SEED_PHRASE_RESTRICTED_DATA".toByteArray(Charsets.UTF_8)
        val encryptedBlob = DeviceAtRestVault.encryptBytes(ctx, sensitiveData)
        assertTrue("Encrypted blob must carry DTRA-ENC1 header", DeviceAtRestVault.isEncryptedBlob(encryptedBlob))
        assertArrayEquals(sensitiveData, DeviceAtRestVault.decryptBytes(ctx, encryptedBlob))

        // 2. Privacy Lock Manager: Primary PIN vs Duress Wipe PIN
        val lockManager = PrivacyLockManager(ctx)
        lockManager.disableLock()
        assertEquals(PinVerificationOutcome.UNCONFIGURED, lockManager.verifyPin("1234"))

        // Rejection of identical PINs
        assertTrue(lockManager.configureLock("1357", "1357", biometricEnabled = false).isFailure)

        // Successful configuration
        lockManager.configureLock("1357", "9999", biometricEnabled = true).getOrThrow()
        assertEquals(PinVerificationOutcome.UNLOCK, lockManager.verifyPin("1357"))
        assertEquals(PinVerificationOutcome.DURESS, lockManager.verifyPin("9999"))
        assertEquals(PinVerificationOutcome.INVALID, lockManager.verifyPin("0000"))

        // 3. PII Redaction in CSV Uploads
        val rawCsv = """
            Customer Name,Email,Phone,Delivery Address,Transaction Amount
            Alice Johnson,alice@example.com,555-0199,123 Privacy St New York NY,150.00
            Bob Smith,bob.smith@corp.org,555-0234,456 Sovereign Ave Austin TX,300.00
        """.trimIndent()
        val preview = CsvDataProcessor.parseCsv("purchases.csv", rawCsv, DataSourcePlatform.AMAZON).getOrThrow()
        assertTrue(preview.redactedPiiColumns.isNotEmpty())
        assertTrue(preview.estimatedCredits > 0L)
        assertTrue(preview.sanitizedSummaryPayload.contains("pii_redacted="))

        // 4. Ephemeral PGP Chat: ML-KEM-768 encryption & decapsulation
        val bobKem = QuantumCryptoEngine.generateKemKeyPair()
        val plaintextMsg = "Ephemeral P2P secret message"
        val envelope = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = bobKem.publicKeyBase64,
            plaintext = plaintextMsg.toByteArray(Charsets.UTF_8)
        )
        val (decOk, decBytes) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(
            recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
            envelope = envelope
        )
        assertTrue("ML-KEM-768 decapsulation must succeed", decOk)
        assertEquals(plaintextMsg, String(decBytes, Charsets.UTF_8))

        // 5. Strict Tor-Only kill switch enforcement
        val mesh = DtraP2pMeshEngine(ctx, { error("unused") }, { })
        mesh.configureOnionProxy(null)
        mesh.setStrictTorOnly(true)
        assertTrue(mesh.isStrictTorOnlyEnabled())

        var lanBlocked = false
        try {
            mesh.openOutboundSocket("10.0.0.5", 9444, timeoutMs = 150)
        } catch (_: IOException) {
            lanBlocked = true
        }
        assertTrue("LAN socket must be blocked under Strict Tor-Only when proxy is offline", lanBlocked)

        // Spot quotes fail-closed under Strict Tor-Only without SOCKS5
        TokenPurchaseManager.activeSocksProxyProvider = { null }
        TokenPurchaseManager.strictTorOnlyProvider = { true }
        val quotes = TokenPurchaseManager.fetchLiveSpotQuotes()
        assertNull(quotes.btcUsd)
        assertNull(quotes.ethUsd)
        assertNull(quotes.hbarUsd)
        TokenPurchaseManager.strictTorOnlyProvider = { false }
    }

    // =========================================================================
    // 4. SMART CONTRACT SUITE V2.1.0 (MARKET, ESCROW, CSV, WALLET, PRIVACY)
    // =========================================================================

    @Test
    fun test_04_smartContracts_v210_full_execution_lifecycle() = runBlocking {
        val validators = create4Validators()
        val caller = validators.first()

        // 1. DtraProductMarketContract: Anonymous listing with ephemeral key
        val market = DtraContractRegistry.productMarketContract
        val listRes = market.execute(
            ContractCallInput(
                callerNode = caller,
                method = "createListing",
                arguments = mapOf(
                    "itemId" to "item_e2e_01",
                    "category" to "Electronics",
                    "priceMicroSafeth" to "150000",
                    "isAnonymous" to "true",
                    "ephemeralListingKeyId" to "ephem_${System.currentTimeMillis()}"
                ),
                isEncrypted = true
            )
        )
        assertTrue("createListing must succeed: ${listRes.returnData}", listRes.success)
        assertTrue(listRes.returnData.contains("LISTING_CREATED"))

        // 2. DtraEscrowFeedbackContract: 2-of-3 HTLC escrow & auto-purge on positive feedback
        val escrow = DtraContractRegistry.escrowFeedbackContract
        val lockEscrowRes = escrow.execute(
            ContractCallInput(
                callerNode = caller,
                method = "lockFundsInEscrow",
                arguments = mapOf(
                    "escrowId" to "esc_e2e_01",
                    "amountMicroSafeth" to "150000"
                ),
                isEncrypted = true
            )
        )
        assertTrue("lockFundsInEscrow must succeed: ${lockEscrowRes.returnData}", lockEscrowRes.success)
        assertTrue(lockEscrowRes.returnData.contains("ESCROW_LOCKED"))

        // Update tracking to package delivered
        val trackRes = escrow.execute(
            ContractCallInput(
                callerNode = caller,
                method = "updateTrackingDelivered",
                arguments = mapOf(
                    "escrowId" to "esc_e2e_01",
                    "carrier" to "UPS",
                    "trackingNumber" to "1Z9999999999999999",
                    "isDelivered" to "true"
                ),
                isEncrypted = true
            )
        )
        assertTrue("updateTrackingDelivered must succeed: ${trackRes.returnData}", trackRes.success)
        assertTrue(trackRes.returnData.contains("TRACKING_COMMITTED"))

        // Positive feedback releases escrow and auto-purges tracking
        val releaseRes = escrow.execute(
            ContractCallInput(
                callerNode = caller,
                method = "releaseEscrowOnFeedback",
                arguments = mapOf(
                    "escrowId" to "esc_e2e_01",
                    "isPositive" to "true",
                    "stars" to "5",
                    "buyerPgpKeyId" to "0xBUYER_PQC_KEY"
                ),
                isEncrypted = true
            )
        )
        assertTrue("releaseEscrowOnFeedback must succeed: ${releaseRes.returnData}", releaseRes.success)
        assertTrue(releaseRes.returnData.contains("ESCROW_RELEASED") || releaseRes.returnData.contains("TRACKING_PURGED"))

        // 3. DtraCsvSwapContract: Real CSV parsing & anti-replay
        val csvSwap = DtraContractRegistry.csvSwapContract
        val (_, sampleData) = CsvDataProcessor.generateSampleCsv(DataSourcePlatform.AMAZON)
        val parsed = CsvDataProcessor.parseCsv("sample.csv", sampleData, DataSourcePlatform.AMAZON).getOrThrow()
        val swapRes = csvSwap.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf(
                    "datasetSha3" to parsed.payloadSha3,
                    "rowCount" to parsed.rowCount.toString(),
                    "credits" to parsed.estimatedCredits.toString(),
                    "isSample" to "false"
                ),
                isEncrypted = true
            )
        )
        assertTrue("swapCsvForSafeth must succeed: ${swapRes.returnData}", swapRes.success)

        // Replay of exact dataset must be rejected
        val replayRes = csvSwap.execute(
            ContractCallInput(
                callerNode = caller,
                method = "swapCsvForSafeth",
                arguments = mapOf(
                    "datasetSha3" to parsed.payloadSha3,
                    "rowCount" to parsed.rowCount.toString(),
                    "credits" to parsed.estimatedCredits.toString(),
                    "isSample" to "false"
                ),
                isEncrypted = true
            )
        )
        assertFalse("Replaying duplicate datasetSha3 must fail", replayRes.success)
        assertTrue(replayRes.returnData.contains("CSV_REPLAY_REJECTED"))

        // 4. DtraWalletVaultContract: Token transfer with team fee deduction
        val wallet = DtraContractRegistry.walletVaultContract
        val xferRes = wallet.execute(
            ContractCallInput(
                callerNode = caller,
                method = "transferToken",
                arguments = mapOf(
                    "token" to "SAFETH Cash",
                    "recipient" to "dtra-pq1bob9999999",
                    "amount" to "1.500",
                    "memo" to "E2E test transfer",
                    "isPrivate" to "true"
                ),
                isEncrypted = true
            )
        )
        assertTrue("transferToken must succeed: ${xferRes.returnData}", xferRes.success)
        assertTrue(xferRes.returnData.contains("team reserve=0.0005 SAFETH"))

        // 5. DtraConfidentialPrivacyContract: DAG ring signature proof & double-spend protection
        val privacyContract = DtraContractRegistry.confidentialPrivacyContract
        val payloadDigest = QuantumCryptoEngine.sha3_256Hex("CONFIDENTIAL_TRANSFER_PAYLOAD")
        val (proofJson, keyImage) = buildValidDagRingProofJson(caller, payloadDigest)

        val proofRes = privacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = mapOf(
                    "dagRingProofJson" to proofJson,
                    "payloadSha3" to payloadDigest
                ),
                isEncrypted = true
            )
        )
        assertTrue("verifyDagRingTransfer must succeed: ${proofRes.returnData}", proofRes.success)
        assertTrue(proofRes.returnData.contains("DAG_RING_PROOF_VERIFIED"))

        // Replaying same keyImage must fail
        val replayProof = privacyContract.execute(
            ContractCallInput(
                callerNode = caller,
                method = "verifyDagRingTransfer",
                arguments = mapOf(
                    "dagRingProofJson" to proofJson,
                    "payloadSha3" to payloadDigest
                ),
                isEncrypted = true
            )
        )
        assertFalse("Replayed keyImage must be blocked as double-spend", replayProof.success)
        assertTrue(replayProof.returnData.contains("KEY_IMAGE_DOUBLE_SPEND_BLOCKED"))
    }

    // =========================================================================
    // 5. TOKEN CONTRACTS: GENESIS LAUNCH, CAP ENFORCEMENT, TRANSFERS & RAILS
    // =========================================================================

    @Test
    fun test_05_tokenContracts_genesis_supply_caps_transfers_and_purchase_rails() {
        // 1. Token Specifications
        val sftSpec = DtraTokenRegistry.SAFETH_TOKEN
        val safethSpec = DtraTokenRegistry.SAFETH_CASH
        val dtraSpec = DtraTokenRegistry.DTRA_TOKEN

        assertEquals("SFT", sftSpec.symbol)
        assertEquals(BigInteger("21000000"), sftSpec.maxSupply)
        assertFalse("SFT must have fixed supply and NOT be mintable", sftSpec.isMintable)

        assertEquals("SAFETH", safethSpec.symbol)
        assertTrue("SAFETH Cash must be mintable via contributions", safethSpec.isMintable)

        assertEquals("DTRA", dtraSpec.symbol)
        assertEquals(BigInteger("10000000"), dtraSpec.maxSupply)

        // 2. Mint Request Validation Rules
        // SFT cannot be minted
        val sftMintAttempt = DtraTokenRegistry.validateMintRequest(
            symbol = "SFT",
            rawAmountText = "1000",
            currentStates = emptyList(),
            callerEmail = "JoeTattooski@gmail.com"
        )
        assertTrue("SFT minting must be rejected", sftMintAttempt is MintValidationResult.Rejected)

        // 3. Peer Token Send Validation
        val senderBalanceMap = mapOf("SFT" to BigInteger("100"))
        val validSend = DtraTokenRegistry.validatePeerTokenTransferRequest(
            symbol = "SFT",
            rawAmountText = "40",
            fromAddress = "dtra-pq1sender12345678",
            recipientAddress = "dtra-pq1recipient87654",
            ownedBalances = senderBalanceMap
        )
        assertTrue("Send of 40 with balance of 100 must be allowed", validSend is PeerTokenSendValidationResult.Allowed)
        assertEquals(BigInteger("60"), (validSend as PeerTokenSendValidationResult.Allowed).remainingBalance)

        val overDraftSend = DtraTokenRegistry.validatePeerTokenTransferRequest(
            symbol = "SFT",
            rawAmountText = "150", // Overdraft!
            fromAddress = "dtra-pq1sender12345678",
            recipientAddress = "dtra-pq1recipient87654",
            ownedBalances = senderBalanceMap
        )
        assertTrue("Overdraft send must be rejected", overDraftSend is PeerTokenSendValidationResult.Rejected)

        // 4. Direct Purchase Rails & Address Validators
        assertTrue(TokenPurchaseManager.isValidBtcAddress("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"))
        assertTrue(TokenPurchaseManager.isValidEthAddress("0x1111111111111111111111111111111111111111"))
        assertTrue(TokenPurchaseManager.isValidHederaAccountId("0.0.1464649"))

        assertEquals("CASH_APP", PaymentRail.CASH_APP.name)
        assertEquals("BTC", PaymentRail.BTC.name)
        assertEquals("ETH", PaymentRail.ETH.name)
        assertEquals("HBAR", PaymentRail.HBAR.name)
    }
}
