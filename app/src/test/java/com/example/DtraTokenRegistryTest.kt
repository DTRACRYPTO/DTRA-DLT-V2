package com.example

import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.DltConsensusEngine
import com.example.dlt.DtraTokenRegistry
import com.example.dlt.MintValidationResult
import com.example.dlt.RecordType
import com.example.dlt.ValidatorNode
import com.example.dlt.contracts.ContractCallInput
import com.example.dlt.contracts.DtraContractRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DtraTokenRegistryTest {

    private val adminEmail = DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL
    private val regularUserEmail = "otheruser@example.com"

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
    fun specs_matchExactRequestedSupplyRules() {
        val sft = DtraTokenRegistry.SAFETH_TOKEN
        assertEquals("SFT", sft.symbol)
        assertEquals(BigInteger("21000000"), sft.genesisSupply)
        assertEquals(BigInteger("21000000"), sft.maxSupply)
        assertFalse(sft.isMintable)
        assertFalse(sft.isUnlimited)

        val dtra = DtraTokenRegistry.DTRA_TOKEN
        assertEquals("DTRA", dtra.symbol)
        assertEquals(BigInteger("10000000"), dtra.genesisSupply)
        assertEquals(BigInteger("10000000"), dtra.maxSupply)
        assertFalse(dtra.isMintable)
        assertFalse(dtra.isUnlimited)

        val cash = DtraTokenRegistry.SAFETH_CASH
        assertEquals("SAFETH", cash.symbol)
        assertEquals(BigInteger("3140000000"), cash.genesisSupply)
        assertNull(cash.maxSupply)
        assertTrue(cash.isMintable)
        assertTrue(cash.isUnlimited)
    }

    @Test
    fun launchAndMintLifecycle_enforcesCapsAndTracksUnlimitedSafethCash() {
        val validators = makeValidators()
        val proposer = validators.first()

        // Before launch: minting SAFETH Cash must be rejected.
        val unlaunchedStates = DtraTokenRegistry.deriveTokenStates(emptyList())
        assertTrue(
            DtraTokenRegistry.validateMintRequest("SAFETH", "1000", unlaunchedStates, adminEmail)
                is MintValidationResult.Rejected
        )

        // Seal genesis launch round with all 3 tokens.
        val launchRecords = DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, proposer, timestampMillis = 1_000L + idx)
        }
        assertTrue(launchRecords.all { it.contributionCredits == 0L })

        val launchBlock = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("OTHER_PARENT"),
            pendingRecords = launchRecords,
            proposer = proposer,
            allNodes = validators,
            timestampMillis = 2_000L
        ).getOrThrow()

        val launchedStates = DtraTokenRegistry.deriveTokenStates(listOf(launchBlock))
        val sftState = launchedStates.first { it.spec.symbol == "SFT" }
        val dtraState = launchedStates.first { it.spec.symbol == "DTRA" }
        val cashState = launchedStates.first { it.spec.symbol == "SAFETH" }

        assertTrue(sftState.isLaunched)
        assertEquals("21,000,000", sftState.supplyFormatted)
        assertEquals("21,000,000", sftState.maxSupplyLabel)

        assertTrue(dtraState.isLaunched)
        assertEquals("10,000,000", dtraState.supplyFormatted)
        assertEquals("10,000,000", dtraState.maxSupplyLabel)

        assertTrue(cashState.isLaunched)
        assertEquals("3,140,000,000", cashState.supplyFormatted)
        assertEquals("UNLIMITED", cashState.maxSupplyLabel)

        // Non-admin authorization enforcement across registry and smart contract.
        assertFalse(DtraTokenRegistry.isAuthorizedMinter(regularUserEmail))
        assertFalse(DtraTokenRegistry.isAuthorizedMinter(""))
        assertTrue(DtraTokenRegistry.isAuthorizedMinter(adminEmail))
        assertTrue(DtraTokenRegistry.isAuthorizedMinter(adminEmail.lowercase()))
        assertTrue(DtraTokenRegistry.validateMintRequest("SAFETH", "1000", launchedStates, regularUserEmail) is MintValidationResult.Rejected)

        val vault = DtraContractRegistry.walletVaultContract
        assertFalse(vault.execute(ContractCallInput(proposer, "launchTokenGenesis", mapOf("symbol" to "SAFETH", "callerEmail" to regularUserEmail))).success)
        assertFalse(vault.execute(ContractCallInput(proposer, "mintTokenSupply", mapOf("symbol" to "SAFETH", "amount" to "1000", "callerEmail" to regularUserEmail))).success)

        // Hard-cap enforcement: minting SFT or DTRA must fail even for admin.
        assertTrue(DtraTokenRegistry.validateMintRequest("SFT", "1", launchedStates, adminEmail) is MintValidationResult.Rejected)
        assertTrue(DtraTokenRegistry.validateMintRequest("DTRA", "1", launchedStates, adminEmail) is MintValidationResult.Rejected)
        assertFalse(vault.execute(ContractCallInput(proposer, "mintTokenSupply", mapOf("symbol" to "SFT", "amount" to "1", "callerEmail" to adminEmail))).success)
        assertFalse(vault.execute(ContractCallInput(proposer, "mintTokenSupply", mapOf("symbol" to "DTRA", "amount" to "500", "callerEmail" to adminEmail))).success)
        assertTrue(vault.execute(ContractCallInput(proposer, "mintTokenSupply", mapOf("symbol" to "SAFETH", "amount" to "1000000", "callerEmail" to adminEmail))).success)

        // Mint +100,000,000 SAFETH Cash on round 2 (authorized admin).
        val mintCheck = DtraTokenRegistry.validateMintRequest("SAFETH", "100,000,000", launchedStates, adminEmail)
        assertTrue(mintCheck is MintValidationResult.Allowed)
        val allowed = mintCheck as MintValidationResult.Allowed
        assertEquals(BigInteger("3240000000"), allowed.newTotalSupply)

        val mintRecord = DltConsensusEngine.createTokenMintRecord(
            token = allowed.spec,
            mintAmount = allowed.mintAmount,
            newTotalSupply = allowed.newTotalSupply,
            memo = "Ministry expansion",
            signerNode = proposer,
            timestampMillis = 3_000L
        )
        // Also simulate a malicious forged mint record targeting fixed-cap SFT; state derivation must ignore it.
        val rogueSftMint = DltConsensusEngine.createSignedRecord(
            recordType = RecordType.TOKEN_MINT,
            dataSource = com.example.dlt.DataSourcePlatform.SYSTEM,
            subject = "Rogue SFT mint",
            payload = "symbol=SFT;mint_amount=999999",
            rowCount = 1,
            dataBytes = 64L,
            contributionCredits = 0L,
            sanitizedColumns = "symbol,mint_amount",
            signerNode = proposer,
            timestampMillis = 3_001L
        )

        val mintBlock = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = launchBlock.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("OTHER_PARENT_2"),
            pendingRecords = listOf(mintRecord, rogueSftMint),
            proposer = proposer,
            allNodes = validators,
            timestampMillis = 4_000L
        ).getOrThrow()

        val updatedStates = DtraTokenRegistry.deriveTokenStates(listOf(launchBlock, mintBlock))
        assertEquals("21,000,000", updatedStates.first { it.spec.symbol == "SFT" }.supplyFormatted)
        assertEquals("10,000,000", updatedStates.first { it.spec.symbol == "DTRA" }.supplyFormatted)
        val updatedCash = updatedStates.first { it.spec.symbol == "SAFETH" }
        assertEquals("3,240,000,000", updatedCash.supplyFormatted)
        assertEquals(1, updatedCash.mintCount)

        // Ensure invalid mint inputs are rejected.
        assertTrue(DtraTokenRegistry.validateMintRequest("SAFETH", "0", updatedStates, adminEmail) is MintValidationResult.Rejected)
        assertTrue(DtraTokenRegistry.validateMintRequest("SAFETH", "-50", updatedStates, adminEmail) is MintValidationResult.Rejected)
        assertTrue(DtraTokenRegistry.validateMintRequest("SAFETH", "12.5", updatedStates, adminEmail) is MintValidationResult.Rejected)
        assertTrue(DtraTokenRegistry.validateMintRequest("SAFETH", "999999999999999999", updatedStates, adminEmail) is MintValidationResult.Rejected)

        // Full cryptographic chain audit must remain 100% valid.
        val audit = DltConsensusEngine.auditChain(listOf(launchBlock, mintBlock), validators)
        assertTrue(audit.summaryMessage, audit.isChainValid)
    }

    @Test
    fun treasuryControlWallet_tracksBalancesAndBlocksUnauthorizedOrInvalidSends() {
        val validators = makeValidators()
        val proposer = validators.first()
        val launchRecords = DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, proposer, timestampMillis = 1_000L + idx)
        }
        val launchBlock = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("OTHER_PARENT_T1"),
            pendingRecords = launchRecords,
            proposer = proposer,
            allNodes = validators,
            timestampMillis = 2_000L
        ).getOrThrow()

        val initialStates = DtraTokenRegistry.deriveTokenStates(listOf(launchBlock))

        // Non-admin must be rejected
        val nonAdminResult = DtraTokenRegistry.validateTreasurySendRequest(
            symbol = "SFT",
            rawAmountText = "100",
            recipientAddress = "dtra-pq1buyer12345678",
            currentStates = initialStates,
            callerEmail = regularUserEmail
        )
        assertTrue(nonAdminResult is com.example.dlt.TreasurySendValidationResult.Rejected)

        // Unlaunched state must reject
        val unlaunchedResult = DtraTokenRegistry.validateTreasurySendRequest(
            symbol = "SFT",
            rawAmountText = "100",
            recipientAddress = "dtra-pq1buyer12345678",
            currentStates = DtraTokenRegistry.deriveTokenStates(emptyList()),
            callerEmail = adminEmail
        )
        assertTrue(unlaunchedResult is com.example.dlt.TreasurySendValidationResult.Rejected)

        // Invalid recipient & overspend must reject
        assertTrue(
            DtraTokenRegistry.validateTreasurySendRequest(
                "SFT", "100", "bad_addr", initialStates, adminEmail
            ) is com.example.dlt.TreasurySendValidationResult.Rejected
        )
        assertTrue(
            DtraTokenRegistry.validateTreasurySendRequest(
                "DTRA", "10000001", "dtra-pq1buyer12345678", initialStates, adminEmail
            ) is com.example.dlt.TreasurySendValidationResult.Rejected
        )

        // Valid admin sends across SFT, DTRA, and SAFETH Cash
        val sftSend = DltConsensusEngine.createTreasurySendRecord(
            token = DtraTokenRegistry.SAFETH_TOKEN,
            amount = BigInteger("25000"),
            recipientAddress = "dtra-pq1buyer12345678",
            paymentRef = "CashApp \$Safeth",
            memo = "Order #1",
            signerNode = proposer,
            timestampMillis = 3_000L
        )
        val dtraSend = DltConsensusEngine.createTreasurySendRecord(
            token = DtraTokenRegistry.DTRA_TOKEN,
            amount = BigInteger("5000"),
            recipientAddress = "dtra-pq1buyer87654321",
            paymentRef = "MoonPay #MP-9",
            memo = "Order #2",
            signerNode = proposer,
            timestampMillis = 3_001L
        )
        val sendBlock = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = launchBlock.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("OTHER_PARENT_T2"),
            pendingRecords = listOf(sftSend, dtraSend),
            proposer = proposer,
            allNodes = validators,
            timestampMillis = 4_000L
        ).getOrThrow()

        val updatedStates = DtraTokenRegistry.deriveTokenStates(listOf(launchBlock, sendBlock))
        val sftState = updatedStates.first { it.spec.symbol == "SFT" }
        assertEquals("20,975,000", sftState.treasuryBalanceFormatted)
        assertEquals("25,000", sftState.distributedFormatted)
        assertEquals(1, sftState.distributionCount)

        val dtraState = updatedStates.first { it.spec.symbol == "DTRA" }
        assertEquals("9,995,000", dtraState.treasuryBalanceFormatted)
        assertEquals("5,000", dtraState.distributedFormatted)

        val recent = DtraTokenRegistry.deriveRecentTreasurySends(listOf(launchBlock, sendBlock))
        assertEquals(2, recent.size)

        // Smart contract gate blocks non-admin
        val blockedOut = DtraContractRegistry.walletVaultContract.execute(
            ContractCallInput(
                callerNode = proposer,
                method = "treasurySend",
                arguments = mapOf(
                    "symbol" to "SFT",
                    "amount" to "100",
                    "recipient" to "dtra-pq1buyer12345678",
                    "callerEmail" to regularUserEmail
                ),
                isEncrypted = true
            )
        )
        assertFalse(blockedOut.success)

        // Tampered send record must be ignored
        val tamperedBlock = sendBlock.copy(records = sendBlock.records.map { it.copy(isTampered = true) })
        val afterTamper = DtraTokenRegistry.deriveTokenStates(listOf(launchBlock, tamperedBlock))
        assertEquals("21,000,000", afterTamper.first { it.spec.symbol == "SFT" }.treasuryBalanceFormatted)

        val audit = DltConsensusEngine.auditChain(listOf(launchBlock, sendBlock), validators)
        assertTrue(audit.summaryMessage, audit.isChainValid)
    }

    @Test
    fun contractDeploySuite_fitsFirestoreRulesAndSyncsLiveStatus() {
        val mixedNodes = listOf(
            PqcSignatureAlgorithm.ML_DSA_65,
            PqcSignatureAlgorithm.ML_DSA_65,
            PqcSignatureAlgorithm.ML_DSA_87,
            PqcSignatureAlgorithm.SLH_DSA_128F
        ).mapIndexed { i, alg ->
            val sigKeys = QuantumCryptoEngine.generateSignatureKeyPair(alg)
            val kemKeys = QuantumCryptoEngine.generateKemKeyPair()
            ValidatorNode(
                id = "mixed-node-$i",
                name = "Mixed-$i",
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
        val mlDsaSigner = mixedNodes.first()
        val slhDsaSigner = mixedNodes.last()

        // Verify even an SLH-DSA-128f record signature fits comfortably inside firestore.rules (<= 32000).
        val slhRec = DltConsensusEngine.createContractLaunchRecord(
            contractName = com.example.dlt.DtraContractModule.MARKET_PRODUCT_NFT.contractName,
            contractAddress = com.example.dlt.DtraContractModule.MARKET_PRODUCT_NFT.contractAddress,
            purpose = com.example.dlt.DtraContractModule.MARKET_PRODUCT_NFT.summary,
            signerNode = slhDsaSigner
        )
        assertTrue("SLH-DSA sig too large: ${slhRec.signatureBase64.length}", slhRec.signatureBase64.length <= 32_000)

        val launchRecords = com.example.dlt.DtraContractModule.entries.mapIndexed { idx, mod ->
            DltConsensusEngine.createContractLaunchRecord(
                contractName = mod.contractName,
                contractAddress = mod.contractAddress,
                purpose = mod.summary,
                signerNode = mlDsaSigner,
                timestampMillis = 10_000L + idx
            )
        }
        val block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 3,
            previousHash = "a".repeat(64),
            otherParentHash = "b".repeat(64),
            pendingRecords = launchRecords,
            proposer = mlDsaSigner,
            allNodes = mixedNodes,
            timestampMillis = 11_000L
        ).getOrThrow()

        val quorumJson = kotlinx.serialization.json.Json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(com.example.dlt.QuorumVote.serializer()),
            block.quorumVotes
        )
        assertTrue("quorumVotesJson too large: ${quorumJson.length}", quorumJson.length <= 200_000)
        assertEquals(64, block.blockHash.length)
        assertEquals(64, block.merkleRoot.length)
        block.records.forEach { rec ->
            assertTrue(rec.subject.length in 1..240)
            assertTrue(rec.payload.length in 1..16_000)
            assertEquals(64, rec.payloadSha3.length)
            assertTrue(rec.signatureBase64.length in 16..32_000)
        }

        // Verify DtraSmartContractEngine reflects real on-chain deployment state
        val engine = com.example.dlt.DtraSmartContractEngine()
        val beforeDeploy = engine.syncLiveDeployments(emptyList())
        assertTrue(beforeDeploy.deployedContracts.none { it.isLaunchedOnDlt })

        val afterDeploy = engine.syncLiveDeployments(listOf(block))
        assertTrue(afterDeploy.deployedContracts.all { it.isLaunchedOnDlt && it.launchRound == 4L })
    }

    @Test
    fun receivedTokenBalances_andWalletLabelMapping_workForBuyers() {
        assertEquals("SFT", DtraTokenRegistry.symbolForWalletLabel("SAFETH Token"))
        assertEquals("DTRA", DtraTokenRegistry.symbolForWalletLabel("DTRA Token"))
        assertEquals("SAFETH", DtraTokenRegistry.symbolForWalletLabel("SAFETH Cash"))

        val nodes = makeValidators()
        val signer = nodes.first()
        val buyerAddr = "dtra-pq1buyer9988aabb"
        val rec1 = DltConsensusEngine.createTreasurySendRecord(
            token = DtraTokenRegistry.SAFETH_TOKEN,
            amount = BigInteger("12500"),
            recipientAddress = buyerAddr,
            paymentRef = "Order A",
            memo = "Buyer fulfillment",
            signerNode = signer
        )
        val rec2 = DltConsensusEngine.createTreasurySendRecord(
            token = DtraTokenRegistry.SAFETH_CASH,
            amount = BigInteger("750000"),
            recipientAddress = buyerAddr.uppercase(),
            paymentRef = "Order B",
            memo = "Buyer cash fulfillment",
            signerNode = signer
        )
        val block = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = "0".repeat(64),
            pendingRecords = listOf(rec1, rec2),
            proposer = signer,
            allNodes = nodes
        ).getOrThrow()

        val balances = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(block), setOf(buyerAddr))
        assertEquals(BigInteger("12500"), balances["SFT"])
        assertEquals(BigInteger("750000"), balances["SAFETH"])
        assertNull(balances["DTRA"])
    }

    @Test
    fun peerToPeerTokenTransfers_supportMultiHopGmailWalletsAndBlockOverspends() {
        val nodes = makeValidators()
        val adminNode = nodes[0]
        val phone2Node = nodes[1]
        val phone3Node = nodes[2]

        val phone2Addr = "dtra-pq1node2walletaa"
        val phone3Addr = "dtra-pq1node3walletbb"
        val reserveAddr = com.example.dlt.DtraTransactionPolicy.TEAM_RESERVE_ADDRESS

        // Round 0: Admin launches all 3 tokens.
        val launchRecords = DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, adminNode, timestampMillis = 1_000L + idx)
        }
        val r0 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("P2P_R0"),
            pendingRecords = launchRecords,
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 2_000L
        ).getOrThrow()

        // Round 1: Admin sends all 3 tokens to 2nd phone (different Gmail).
        val r1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = r0.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("P2P_R1"),
            pendingRecords = listOf(
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_TOKEN,
                    amount = BigInteger("10000"),
                    recipientAddress = phone2Addr,
                    paymentRef = "Node2-Seed",
                    memo = "Admin -> Phone2 SFT",
                    signerNode = adminNode,
                    timestampMillis = 3_000L
                ),
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.DTRA_TOKEN,
                    amount = BigInteger("5000"),
                    recipientAddress = phone2Addr,
                    paymentRef = "Node2-Seed",
                    memo = "Admin -> Phone2 DTRA",
                    signerNode = adminNode,
                    timestampMillis = 3_001L
                ),
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("50000"),
                    recipientAddress = phone2Addr,
                    paymentRef = "Node2-Seed",
                    memo = "Admin -> Phone2 SAFETH",
                    signerNode = adminNode,
                    timestampMillis = 3_002L
                )
            ),
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 4_000L
        ).getOrThrow()

        // Round 2: Phone 2 sends tokens onward to Phone 3 AND donates 500 SAFETH to Team Reserve.
        val phone2AfterR1 = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(r0, r1), setOf(phone2Addr))
        assertTrue(
            DtraTokenRegistry.validatePeerTokenTransferRequest(
                "SFT", "2500", phone2Addr, phone3Addr, phone2AfterR1
            ) is com.example.dlt.PeerTokenSendValidationResult.Allowed
        )
        // Overspend and self-send must be rejected.
        assertTrue(
            DtraTokenRegistry.validatePeerTokenTransferRequest(
                "SFT", "10001", phone2Addr, phone3Addr, phone2AfterR1
            ) is com.example.dlt.PeerTokenSendValidationResult.Rejected
        )
        assertTrue(
            DtraTokenRegistry.validatePeerTokenTransferRequest(
                "SFT", "100", phone2Addr, phone2Addr, phone2AfterR1
            ) is com.example.dlt.PeerTokenSendValidationResult.Rejected
        )
        // Smart contract gate blocks invalid/self peer transfers.
        val vault = DtraContractRegistry.walletVaultContract
        assertFalse(
            vault.execute(
                ContractCallInput(
                    callerNode = phone2Node,
                    method = "peerTokenTransfer",
                    arguments = mapOf("symbol" to "SFT", "amount" to "100", "from" to phone2Addr, "recipient" to phone2Addr),
                    isEncrypted = true
                )
            ).success
        )
        assertTrue(
            vault.execute(
                ContractCallInput(
                    callerNode = phone2Node,
                    method = "peerTokenTransfer",
                    arguments = mapOf("symbol" to "SFT", "amount" to "2500", "from" to phone2Addr, "recipient" to phone3Addr),
                    isEncrypted = true
                )
            ).success
        )

        val forgedOverspend = DltConsensusEngine.createTokenTransferRecord(
            token = DtraTokenRegistry.SAFETH_TOKEN,
            amount = BigInteger("999999"),
            fromAddress = phone2Addr,
            recipientAddress = phone3Addr,
            memo = "Spoofed overspend",
            signerNode = phone3Node,
            timestampMillis = 5_004L
        )
        val r2 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 2,
            previousHash = r1.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("P2P_R2"),
            pendingRecords = listOf(
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_TOKEN,
                    amount = BigInteger("2500"),
                    fromAddress = phone2Addr,
                    recipientAddress = phone3Addr,
                    memo = "Phone2 -> Phone3 SFT",
                    signerNode = phone2Node,
                    timestampMillis = 5_000L
                ),
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.DTRA_TOKEN,
                    amount = BigInteger("1000"),
                    fromAddress = phone2Addr,
                    recipientAddress = phone3Addr,
                    memo = "Phone2 -> Phone3 DTRA",
                    signerNode = phone2Node,
                    timestampMillis = 5_001L
                ),
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("15000"),
                    fromAddress = phone2Addr,
                    recipientAddress = phone3Addr,
                    memo = "Phone2 -> Phone3 SAFETH",
                    signerNode = phone2Node,
                    timestampMillis = 5_002L
                ),
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("500"),
                    fromAddress = phone2Addr,
                    recipientAddress = reserveAddr,
                    memo = "Phone2 -> Team Reserve",
                    signerNode = phone2Node,
                    timestampMillis = 5_003L
                ),
                forgedOverspend
            ),
            proposer = phone2Node,
            allNodes = nodes,
            timestampMillis = 6_000L
        ).getOrThrow()

        val chain = listOf(r0, r1, r2)
        val phone2Final = DtraTokenRegistry.deriveReceivedTokenBalances(chain, setOf(phone2Addr))
        assertEquals(BigInteger("7500"), phone2Final["SFT"])
        assertEquals(BigInteger("4000"), phone2Final["DTRA"])
        assertEquals(BigInteger("34500"), phone2Final["SAFETH"])

        val phone3Final = DtraTokenRegistry.deriveReceivedTokenBalances(chain, setOf(phone3Addr))
        assertEquals(BigInteger("2500"), phone3Final["SFT"])
        assertEquals(BigInteger("1000"), phone3Final["DTRA"])
        assertEquals(BigInteger("15000"), phone3Final["SAFETH"])

        val reserve = com.example.dlt.DtraTransactionPolicy.computeTeamReserveSummary(chain)
        assertEquals(BigInteger("500"), reserve.directSafethWholeUnits)
        assertTrue(reserve.directDepositCount >= 1)

        val audit = DltConsensusEngine.auditChain(chain, nodes)
        assertTrue(audit.summaryMessage, audit.isChainValid)
    }

    @Test
    fun treasuryBalance_decreasesOnSend_increasesOnReturn_andNonAdminsStartAtZero() {
        val nodes = makeValidators()
        val adminNode = nodes[0]
        val peerNode = nodes[1]
        val adminAddr = "dtra-pq1adminwallet0001"
        val peer1Addr = "dtra-pq1peerone000001"
        val peer2Addr = "dtra-pq1peertwo000002"
        val adminAddrs = setOf(adminAddr)

        // Round 0: Admin launches all 3 native tokens.
        val launchRecords = DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, adminNode, timestampMillis = 1_000L + idx)
        }
        val r0 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("RET_R0"),
            pendingRecords = launchRecords,
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 2_000L
        ).getOrThrow()

        // Non-admin starts off at 0 balance across all tokens.
        val peerBeforeDeposit = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(r0), setOf(peer1Addr))
        assertTrue(peerBeforeDeposit.isEmpty())

        // Admin cannot accidentally send from treasury to admin's own wallet address.
        val preSendStates = DtraTokenRegistry.deriveTokenStates(listOf(r0), adminAddrs)
        assertTrue(
            DtraTokenRegistry.validateTreasurySendRequest(
                symbol = "SAFETH",
                rawAmountText = "1000",
                recipientAddress = adminAddr,
                currentStates = preSendStates,
                callerEmail = adminEmail,
                adminWalletAddresses = adminAddrs
            ) is com.example.dlt.TreasurySendValidationResult.Rejected
        )

        // Round 1: Admin sends 10,000 SAFETH, 500 SFT, 250 DTRA to Peer 1.
        val r1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = r0.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("RET_R1"),
            pendingRecords = listOf(
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("10000"),
                    recipientAddress = peer1Addr,
                    paymentRef = "Order 1",
                    memo = "Cash send",
                    signerNode = adminNode,
                    timestampMillis = 3_000L
                ),
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_TOKEN,
                    amount = BigInteger("500"),
                    recipientAddress = peer1Addr,
                    paymentRef = "Order 2",
                    memo = "SFT send",
                    signerNode = adminNode,
                    timestampMillis = 3_001L
                ),
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.DTRA_TOKEN,
                    amount = BigInteger("250"),
                    recipientAddress = peer1Addr,
                    paymentRef = "Order 3",
                    memo = "DTRA send",
                    signerNode = adminNode,
                    timestampMillis = 3_002L
                )
            ),
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 4_000L
        ).getOrThrow()

        val afterSend = DtraTokenRegistry.deriveTokenStates(listOf(r0, r1), adminAddrs)
        assertEquals(BigInteger("3139990000"), afterSend.first { it.spec.symbol == "SAFETH" }.treasuryBalance)
        assertEquals(BigInteger("20999500"), afterSend.first { it.spec.symbol == "SFT" }.treasuryBalance)
        assertEquals(BigInteger("9999750"), afterSend.first { it.spec.symbol == "DTRA" }.treasuryBalance)

        // Round 2: Peer 1 sends 3,000 SAFETH to Peer 2 (P2P must NOT change treasury balance)
        // AND sends 4,000 SAFETH + 200 SFT back to Admin's wallet (treasury must increase!).
        val r2 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 2,
            previousHash = r1.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("RET_R2"),
            pendingRecords = listOf(
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("3000"),
                    fromAddress = peer1Addr,
                    recipientAddress = peer2Addr,
                    memo = "Peer1 -> Peer2",
                    signerNode = peerNode,
                    timestampMillis = 5_000L
                ),
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("4000"),
                    fromAddress = peer1Addr,
                    recipientAddress = adminAddr,
                    memo = "Peer1 -> Admin Return SAFETH",
                    signerNode = peerNode,
                    timestampMillis = 5_001L
                ),
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_TOKEN,
                    amount = BigInteger("200"),
                    fromAddress = peer1Addr,
                    recipientAddress = adminAddr,
                    memo = "Peer1 -> Admin Return SFT",
                    signerNode = peerNode,
                    timestampMillis = 5_002L
                )
            ),
            proposer = peerNode,
            allNodes = nodes,
            timestampMillis = 6_000L
        ).getOrThrow()

        val chain = listOf(r0, r1, r2)
        val afterReturn = DtraTokenRegistry.deriveTokenStates(chain, adminAddrs)
        // SAFETH treasury: 3,139,990,000 + 4,000 returned = 3,139,994,000 (Peer1->Peer2 didn't alter treasury!)
        assertEquals(BigInteger("3139994000"), afterReturn.first { it.spec.symbol == "SAFETH" }.treasuryBalance)
        assertEquals(BigInteger("6000"), afterReturn.first { it.spec.symbol == "SAFETH" }.distributedSupply)
        // SFT treasury: 20,999,500 + 200 returned = 20,999,700
        assertEquals(BigInteger("20999700"), afterReturn.first { it.spec.symbol == "SFT" }.treasuryBalance)
        assertEquals(BigInteger("300"), afterReturn.first { it.spec.symbol == "SFT" }.distributedSupply)

        val peer1Bal = DtraTokenRegistry.deriveReceivedTokenBalances(chain, setOf(peer1Addr))
        assertEquals(BigInteger("3000"), peer1Bal["SAFETH"])
        assertEquals(BigInteger("300"), peer1Bal["SFT"])
        assertEquals(BigInteger("250"), peer1Bal["DTRA"])

        val peer2Bal = DtraTokenRegistry.deriveReceivedTokenBalances(chain, setOf(peer2Addr))
        assertEquals(BigInteger("3000"), peer2Bal["SAFETH"])
        assertNull(peer2Bal["SFT"])
    }

    @Test
    fun rotatedAddressReceiptAndSpend_retainsMainAndHistoricalAddresses() {
        val nodes = makeValidators()
        val adminNode = nodes[0]
        val cynthiaNode = nodes[1]
        val thirdPeerNode = nodes[2]

        val cynthiaMainAddr = "dtra-pq1cynthiamain01"
        val cynthiaRotatedTxAddr = "dtra-pq1cee9dd9738c24186"
        val cynthiaNextActiveAddr = "dtra-pq1nextactive9911"
        val thirdPeerAddr = "dtra-pq1thirdpeer0001"
        val cynthiaAllKnownAddrs = setOf(cynthiaMainAddr, cynthiaNextActiveAddr, cynthiaRotatedTxAddr)

        val launchRecords = DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, adminNode, timestampMillis = 1_000L + idx)
        }
        val r0 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("HIST_R0"),
            pendingRecords = launchRecords,
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 2_000L
        ).getOrThrow()

        // Admin sends 10,000 SAFETH Cash to Cynthia's rotated tag dtra-pq1cee9dd9738c24186
        val r1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = r0.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("HIST_R1"),
            pendingRecords = listOf(
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("10000"),
                    recipientAddress = cynthiaRotatedTxAddr,
                    paymentRef = "Cynthia Deposit",
                    memo = "10,000 SAFETH Cash",
                    signerNode = adminNode,
                    timestampMillis = 3_000L
                )
            ),
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 4_000L
        ).getOrThrow()

        val afterDeposit = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(r0, r1), cynthiaAllKnownAddrs)
        assertEquals(BigInteger("10000"), afterDeposit["SAFETH"])

        // Spending 2,500 SAFETH from dtra-pq1cee9dd9738c24186 must pass validation and leave 7,500 SAFETH
        val singleAddrBal = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(r0, r1), setOf(cynthiaRotatedTxAddr))
        assertTrue(
            DtraTokenRegistry.validatePeerTokenTransferRequest(
                symbol = "SAFETH",
                rawAmountText = "2500",
                fromAddress = cynthiaRotatedTxAddr,
                recipientAddress = thirdPeerAddr,
                ownedBalances = singleAddrBal
            ) is com.example.dlt.PeerTokenSendValidationResult.Allowed
        )

        val r2 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 2,
            previousHash = r1.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("HIST_R2"),
            pendingRecords = listOf(
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("2500"),
                    fromAddress = cynthiaRotatedTxAddr,
                    recipientAddress = thirdPeerAddr,
                    memo = "Spend from historical address",
                    signerNode = cynthiaNode,
                    timestampMillis = 5_000L
                )
            ),
            proposer = thirdPeerNode,
            allNodes = nodes,
            timestampMillis = 6_000L
        ).getOrThrow()

        val cynthiaFinal = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(r0, r1, r2), cynthiaAllKnownAddrs)
        val thirdPeerFinal = DtraTokenRegistry.deriveReceivedTokenBalances(listOf(r0, r1, r2), setOf(thirdPeerAddr))
        assertEquals(BigInteger("7500"), cynthiaFinal["SAFETH"])
        assertEquals(BigInteger("2500"), thirdPeerFinal["SAFETH"])
    }

    @Test
    fun parseWholeOrZeroDecimalAmount_acceptsZeroPaddedDecimalsAndRejectsFractional() {
        assertEquals(BigInteger("1000"), DtraTokenRegistry.parseWholeOrZeroDecimalAmount("1000"))
        assertEquals(BigInteger("1000"), DtraTokenRegistry.parseWholeOrZeroDecimalAmount("1000.00"))
        assertEquals(BigInteger("1000"), DtraTokenRegistry.parseWholeOrZeroDecimalAmount("1,000.0000"))
        assertNull(DtraTokenRegistry.parseWholeOrZeroDecimalAmount("1000.5"))
        assertNull(DtraTokenRegistry.parseWholeOrZeroDecimalAmount("0.050"))
        assertNull(DtraTokenRegistry.parseWholeOrZeroDecimalAmount("0.00"))
    }

    @Test
    fun multiSourceSplitSpend_andWalletDagActivity_creditReceiverAndShowFeed() {
        val nodes = makeValidators()
        val adminNode = nodes[0]
        val cynthiaNode = nodes[1]
        val receiverNode = nodes[2]

        val cynthiaAddr1 = "dtra-pq1cynthiamain0001"
        val cynthiaAddr2 = "dtra-pq1cynthiarot0002"
        val receiverAddr = "dtra-pq1receiver000003"
        val cynthiaAddrs = setOf(cynthiaAddr1, cynthiaAddr2)

        val launchRecords = DtraTokenRegistry.allSpecs.mapIndexed { idx, spec ->
            DltConsensusEngine.createTokenLaunchRecord(spec, adminNode, timestampMillis = 1_000L + idx)
        }
        val r0 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 0,
            previousHash = "0".repeat(64),
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("SPLIT_R0"),
            pendingRecords = launchRecords,
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 2_000L
        ).getOrThrow()

        // Admin sends 6,000 SAFETH to Addr1 and 5,000 SAFETH to Addr2 (ZK memo tagged)
        val r1 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 1,
            previousHash = r0.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("SPLIT_R1"),
            pendingRecords = listOf(
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("6000"),
                    recipientAddress = cynthiaAddr1,
                    paymentRef = "Batch 1",
                    memo = "Batch 1 deposit",
                    signerNode = adminNode,
                    timestampMillis = 3_000L
                ),
                DltConsensusEngine.createTreasurySendRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("5000"),
                    recipientAddress = cynthiaAddr2,
                    paymentRef = "ZK-Shielded",
                    memo = "[ZK-Shielded] Batch 2 deposit",
                    signerNode = adminNode,
                    timestampMillis = 3_001L
                )
            ),
            proposer = adminNode,
            allNodes = nodes,
            timestampMillis = 4_000L
        ).getOrThrow()

        // Cynthia spends 9,000 SAFETH in a single round split across Addr1 (6,000) and Addr2 (3,000)
        val r2 = DltConsensusEngine.sealConsensusRound(
            nextIndex = 2,
            previousHash = r1.blockHash,
            otherParentHash = QuantumCryptoEngine.sha3_256Hex("SPLIT_R2"),
            pendingRecords = listOf(
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("6000"),
                    fromAddress = cynthiaAddr1,
                    recipientAddress = receiverAddr,
                    memo = "Split leg 1",
                    signerNode = cynthiaNode,
                    timestampMillis = 5_000L
                ),
                DltConsensusEngine.createTokenTransferRecord(
                    token = DtraTokenRegistry.SAFETH_CASH,
                    amount = BigInteger("3000"),
                    fromAddress = cynthiaAddr2,
                    recipientAddress = receiverAddr,
                    memo = "Split leg 2",
                    signerNode = cynthiaNode,
                    timestampMillis = 5_001L
                ),
                DltConsensusEngine.createSafethTransferRecord(
                    recipientAddress = receiverAddr,
                    microSafethAmount = 250L,
                    memo = "Micro tip",
                    signerNode = cynthiaNode,
                    txAddress = cynthiaAddr1,
                    timestampMillis = 5_002L
                )
            ),
            proposer = receiverNode,
            allNodes = nodes,
            timestampMillis = 6_000L
        ).getOrThrow()

        val chain = listOf(r0, r1, r2)
        val cynthiaBal = DtraTokenRegistry.deriveReceivedTokenBalances(chain, cynthiaAddrs)
        val receiverBal = DtraTokenRegistry.deriveReceivedTokenBalances(chain, setOf(receiverAddr))

        assertEquals(BigInteger("2000"), cynthiaBal["SAFETH"])
        assertEquals(BigInteger("9000"), receiverBal["SAFETH"])

        val receiverActivity = DtraTokenRegistry.deriveWalletDagActivity(
            blocks = chain,
            walletAddresses = setOf(receiverAddr),
            ownedNodeIds = setOf(receiverNode.id),
            isAdmin = false
        )
        assertEquals(3, receiverActivity.size)
        assertTrue(receiverActivity.all { it.isIncoming })
        assertEquals("0.250", receiverActivity[0].amountFormatted)
        assertEquals(BigInteger("3000"), DtraTokenRegistry.parsePositiveWholeAmount(receiverActivity[1].amountFormatted))

        val cynthiaActivity = DtraTokenRegistry.deriveWalletDagActivity(
            blocks = chain,
            walletAddresses = cynthiaAddrs,
            ownedNodeIds = setOf(cynthiaNode.id),
            isAdmin = false
        )
        // 2 incoming from Admin + 3 outgoing to Receiver
        assertEquals(5, cynthiaActivity.size)
        assertEquals(2, cynthiaActivity.count { it.isIncoming })
        assertEquals(3, cynthiaActivity.count { !it.isIncoming })
    }
}
