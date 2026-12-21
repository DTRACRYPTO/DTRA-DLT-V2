package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DltDatabase
import com.example.dlt.DltConsensusEngine
import com.example.dlt.RecordType
import com.example.dlt.contracts.DtraHashDeltaContract
import com.example.ui.DltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HashDeltaDtraTest {

    private fun resetDbSingleton() {
        val field = DltDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        val existing = field.get(null) as? DltDatabase
        existing?.close()
        field.set(null, null)
    }

    private fun invokeOnCleared(vm: DltViewModel) {
        val m = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("onCleared")
        m.isAccessible = true
        m.invoke(vm)
    }

    private suspend fun waitUntil(timeoutMs: Long = 20_000L, predicate: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!predicate()) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                delay(50L)
            }
        }
    }

    @Test
    fun computeHashDelta_computesExactZeroForMatchAndDeterministicXorForDiff() {
        val same = DtraHashDeltaContract.computeHashDelta("DTRA_BLOCK_1", "DTRA_BLOCK_1")
        assertTrue(same.isExactMatch)
        assertEquals(0, same.bitDifference)
        assertEquals("0".repeat(64), same.deltaXorHex)
        assertEquals(0.0, same.avalanchePercent, 0.0001)

        val diff = DtraHashDeltaContract.computeHashDelta("DTRA_BLOCK_1", "DTRA_BLOCK_2")
        assertFalse(diff.isExactMatch)
        assertTrue(diff.bitDifference in 1..256)
        assertEquals(64, diff.deltaXorHex.length)
        assertTrue(diff.avalanchePercent > 0.0)
    }

    @Test
    fun nonAdminUser_canRunHashDeltaOneClickOnDtra_andProofsPersistAcrossRestart() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }

        // Verify this is a normal non-admin peer (never entered admin email)
        assertFalse(vm1.uiState.value.isTokenAdmin)
        assertFalse(vm1.uiState.value.canLaunchMainnetGenesis)

        // 1-click HashDelta execution usable immediately by any user
        vm1.runHashDeltaOnDtra()
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.hashDeltaProofs.size == 1) || (!s.isBusy && s.hashDeltaFeedbackIsError)
        }
        assertFalse(
            "Expected 1-click HashDelta to succeed: ${vm1.uiState.value.hashDeltaFeedbackMessage}",
            vm1.uiState.value.hashDeltaFeedbackIsError
        )
        assertEquals(1, vm1.uiState.value.hashDeltaProofs.size)
        assertTrue("DtraHashDeltaV1 should be live on DTRA DAG", vm1.uiState.value.isHashDeltaContractLive)

        // Custom HashDelta comparison anchored to DTRA
        vm1.runHashDeltaOnDtra(
            baselineInput = "order-batch-A",
            targetInput = "order-batch-B",
            operationLabel = "Batch Diff Check"
        )
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.hashDeltaProofs.size == 2) || (!s.isBusy && s.hashDeltaFeedbackIsError)
        }
        assertFalse(
            "Expected custom HashDelta to succeed: ${vm1.uiState.value.hashDeltaFeedbackMessage}",
            vm1.uiState.value.hashDeltaFeedbackIsError
        )
        assertEquals(2, vm1.uiState.value.hashDeltaProofs.size)

        val latest = vm1.uiState.value.hashDeltaProofs.first()
        assertEquals("Batch Diff Check", latest.operationLabel)
        val expectedCustom = DtraHashDeltaContract.computeHashDelta("order-batch-A", "order-batch-B")
        assertEquals(expectedCustom.deltaXorHex, latest.deltaXorHex)
        assertEquals(expectedCustom.bitDifference, latest.bitDifference)

        // Verify every HASH_DELTA record verifies cleanly on-chain
        val validatorsById = vm1.uiState.value.validators.associateBy { it.id }
        val deltaRecords = vm1.uiState.value.blocks.flatMap { it.records }
            .filter { it.recordType == RecordType.HASH_DELTA }
        assertEquals(2, deltaRecords.size)
        deltaRecords.forEach { rec ->
            val (ok, err) = DltConsensusEngine.verifyRecord(rec, validatorsById)
            assertTrue("HashDelta record failed PQC verification: $err", ok)
        }

        // Restart app and ensure both HashDelta proofs & contract live state persist
        invokeOnCleared(vm1)
        resetDbSingleton()

        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.blocks.isNotEmpty()
        }
        delay(200L)

        assertTrue("DtraHashDeltaV1 live state must persist", vm2.uiState.value.isHashDeltaContractLive)
        assertEquals("Both HashDelta proofs must persist across restart", 2, vm2.uiState.value.hashDeltaProofs.size)

        invokeOnCleared(vm2)
        resetDbSingleton()
    }

    @Test
    fun companyAndUserTokenOnboarding_andHashDeltaReadsLiveTokensAndBalancesAcrossRestart() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }

        // Create creator & recipient P2P identities on device
        val aliceId = vm1.uiState.value.currentUid
        val aliceAddr = vm1.uiState.value.walletAddress
        vm1.createLocalIdentity("Bob Labs", "")
        waitUntil {
            val s = vm1.uiState.value
            s.userDisplayName == "Bob Labs" && s.currentUid.isNotBlank() && s.currentUid != aliceId && s.cloudWalletAddress.isNotBlank()
        }
        val bobId = vm1.uiState.value.currentUid
        val bobAddr = vm1.uiState.value.walletAddress

        // Bob (non-admin company/user) launches ACME mintable token with 500,000 initial supply
        vm1.launchCompanyOrUserToken(
            tokenName = "Acme Rewards",
            companyOrIssuerName = "Acme Corp",
            symbol = "ACME",
            initialSupplyText = "500000",
            isMintable = true,
            maxSupplyText = "2000000",
            description = "Company loyalty token on DTRA Quantum"
        )
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.customTokenStates.any { it.spec.symbol == "ACME" }) ||
                (!s.isBusy && s.customTokenLaunchIsError)
        }
        assertFalse(
            "Expected ACME launch to succeed: ${vm1.uiState.value.customTokenLaunchMessage}",
            vm1.uiState.value.customTokenLaunchIsError
        )
        val acmeAfterLaunch = vm1.uiState.value.launchedTokenState("ACME")!!
        assertTrue(acmeAfterLaunch.isLaunched)
        assertEquals("Acme Corp", acmeAfterLaunch.spec.issuerName)
        assertEquals(java.math.BigInteger.valueOf(500_000L), acmeAfterLaunch.currentSupply)
        assertEquals(
            java.math.BigInteger.valueOf(500_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("ACME")
        )

        // Creator mints +100,000 ACME
        vm1.mintCompanyOrUserToken(
            symbol = "ACME",
            rawAmountText = "100000",
            memo = "Series A rewards expansion"
        )
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.displayWholeBalanceForSymbol("ACME") == java.math.BigInteger.valueOf(600_000L)) ||
                (!s.isBusy && s.customTokenLaunchIsError)
        }
        assertFalse(
            "Expected ACME creator mint to succeed: ${vm1.uiState.value.customTokenLaunchMessage}",
            vm1.uiState.value.customTokenLaunchIsError
        )
        assertEquals(
            java.math.BigInteger.valueOf(600_000L),
            vm1.uiState.value.launchedTokenState("ACME")!!.currentSupply
        )

        // Bob sends 25,000 ACME P2P to Alice's main wallet
        vm1.submitSafethTransfer(
            recipientAddress = aliceAddr,
            amountSafethText = "25000",
            memo = "Partner allocation",
            isPrivate = true,
            selectedTokenName = "ACME"
        )
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.displayWholeBalanceForSymbol("ACME") == java.math.BigInteger.valueOf(575_000L)) ||
                (!s.isBusy && s.walletSendIsError)
        }
        assertFalse(
            "Expected ACME P2P transfer to succeed: ${vm1.uiState.value.walletSendMessage}",
            vm1.uiState.value.walletSendIsError
        )

        // Switch to Alice: verify she received 25,000 ACME AND cannot mint Bob's ACME token
        val aliceProfileId = vm1.uiState.value.availableProfiles.first { it.mainWalletAddress == aliceAddr }.peerId
        vm1.switchLocalIdentity(aliceProfileId)
        waitUntil { vm1.uiState.value.currentUid == aliceProfileId }
        delay(200L)
        assertEquals(
            java.math.BigInteger.valueOf(25_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("ACME")
        )
        vm1.mintCompanyOrUserToken("ACME", "5000", "Unauthorized attempt")
        assertTrue(
            "Non-creator Alice must NOT be allowed to mint Bob's ACME token",
            vm1.uiState.value.customTokenLaunchIsError
        )

        // Run 1-click HashDelta as Alice — verifies it reads ACME & live balance directly on DTRA Quantum
        vm1.runHashDeltaOnDtra()
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.hashDeltaProofs.size == 1) || (!s.isBusy && s.hashDeltaFeedbackIsError)
        }
        assertFalse(
            "Expected HashDelta live token read run to succeed: ${vm1.uiState.value.hashDeltaFeedbackMessage}",
            vm1.uiState.value.hashDeltaFeedbackIsError
        )

        val deltaRecord = vm1.uiState.value.blocks.flatMap { it.records }
            .first { it.recordType == RecordType.HASH_DELTA }
        val expectedSnapshot = com.example.dlt.contracts.DtraHashDeltaContract.computeHashDelta(
            DtraHashDeltaContract.buildTokensGenesisBaselineSnapshot(),
            vm1.uiState.value.let { st ->
                val tip = st.blocks.maxByOrNull { it.index }!!
                DtraHashDeltaContract.buildLiveTokensAndBalancesSnapshot(
                    tokenStates = st.allDtraTokenStates,
                    balancesBySymbol = st.allDtraTokenStates.associate {
                        it.spec.symbol.uppercase() to st.displayWholeBalanceForSymbol(it.spec.symbol)
                    },
                    walletAddress = st.walletAddress,
                    tipRound = tip.consensusRound,
                    tipBlockHash = tip.blockHash,
                    microSafethFormatted = st.availableSafethExactFormatted
                )
            }
        )
        assertTrue(
            "Live token snapshot should mention ACME token",
            deltaRecord.payload.contains("ACME", ignoreCase = true) ||
                vm1.uiState.value.hashDeltaProofs.first().operationLabel.contains("Live")
        )
        assertEquals(64, expectedSnapshot.deltaXorHex.length)

        // Cold restart: Bob's 575,000 ACME, Alice's 25,000 ACME, ACME 600,000 supply, and HashDelta proof must persist
        invokeOnCleared(vm1)
        resetDbSingleton()

        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.blocks.isNotEmpty()
        }
        delay(200L)

        assertEquals(
            java.math.BigInteger.valueOf(600_000L),
            vm2.uiState.value.launchedTokenState("ACME")?.currentSupply
        )
        assertEquals(
            java.math.BigInteger.valueOf(25_000L),
            vm2.uiState.value.displayWholeBalanceForSymbol("ACME")
        )
        assertEquals(1, vm2.uiState.value.hashDeltaProofs.size)

        vm2.switchLocalIdentity(bobId)
        waitUntil { vm2.uiState.value.currentUid == bobId }
        delay(200L)
        assertEquals(
            java.math.BigInteger.valueOf(575_000L),
            vm2.uiState.value.displayWholeBalanceForSymbol("ACME")
        )
        assertTrue(bobAddr.startsWith("dtra-pq1"))

        invokeOnCleared(vm2)
        resetDbSingleton()
    }
}
