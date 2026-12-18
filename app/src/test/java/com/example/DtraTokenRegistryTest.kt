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
}
