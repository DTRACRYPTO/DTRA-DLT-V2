package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.dlt.DtraTokenRegistry
import com.example.p2p.P2pIdentityManager
import com.example.p2p.PeerWalletSummary
import com.example.ui.DltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.math.BigInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GenesisPersistenceRestartTest {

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
    fun genesisLaunchAndMint_persistAcrossFullAppRestart_withDltViewModel() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()

        // --- SESSION 1 ---
        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }
        val initialIdentityAddr = vm1.uiState.value.walletAddress
        val initialPeerId = vm1.uiState.value.currentUid

        vm1.launchAllTokensAndContracts()
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && s.nativeTokenStates.all { it.isLaunched } && s.areAllContractsLiveOnDag
        }
        val afterLaunch = vm1.uiState.value
        println("AFTER LAUNCH: isAdmin=${afterLaunch.isTokenAdmin}, hasPin=${afterLaunch.hasAnyAdminPin}, blocks=${afterLaunch.blocks.size}, sft=${afterLaunch.displayWholeBalanceForSymbol("SFT")}, dtra=${afterLaunch.displayWholeBalanceForSymbol("DTRA")}, safeth=${afterLaunch.displayWholeBalanceForSymbol("SAFETH")}")
        assertTrue("Expected admin after genesis launch", afterLaunch.isTokenAdmin)
        assertTrue("Expected pin after genesis launch", afterLaunch.hasAnyAdminPin)
        assertEquals(BigInteger("21000000"), afterLaunch.displayWholeBalanceForSymbol("SFT"))
        assertEquals(BigInteger("10000000"), afterLaunch.displayWholeBalanceForSymbol("DTRA"))
        assertEquals(BigInteger("3140000000"), afterLaunch.displayWholeBalanceForSymbol("SAFETH"))

        vm1.mintAdditionalSafethCash("5000000", "Persist test mint")
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && s.displayWholeBalanceForSymbol("SAFETH") == BigInteger("3145000000")
        }
        val afterMint = vm1.uiState.value
        println("AFTER MINT: safeth=${afterMint.displayWholeBalanceForSymbol("SAFETH")}, blocks=${afterMint.blocks.size}, status=${afterMint.statusMessage}")

        // Also send 1000 SFT to a peer wallet
        val peerAddr = "dtra-pq1peerrecipient0001"
        vm1.sendFromAdminTreasuryControlWallet(
            symbol = "SFT",
            rawAmountText = "1000",
            recipientAddress = peerAddr,
            paymentRef = "TestOrder1",
            memo = "Send test",
            executeZkPrivacy = true
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && s.displayWholeBalanceForSymbol("SFT") == BigInteger("20999000")
        }

        // Verify raw SQLite rows before closing
        val db1 = DltDatabase.getInstance(app)
        val recordsBefore = db1.dltDao().getAllRecordsOnce()
        val blocksBefore = db1.dltDao().getBlocksAscOnce()
        val totalRecBytes = recordsBefore.sumOf {
            it.payload.length + (it.encryptedPayload?.length ?: 0) + (it.dagRingProofJson?.length ?: 0) + it.signatureBase64.length
        }
        val maxRec = recordsBefore.maxByOrNull {
            it.payload.length + (it.encryptedPayload?.length ?: 0) + (it.dagRingProofJson?.length ?: 0) + it.signatureBase64.length
        }
        val maxRecBytes = maxRec?.let {
            it.payload.length + (it.encryptedPayload?.length ?: 0) + (it.dagRingProofJson?.length ?: 0) + it.signatureBase64.length
        } ?: 0
        println("BEFORE CLOSE: inMemFallback=${DltDatabase.isInMemoryFallbackActive()}, blocks=${blocksBefore.size}, records=${recordsBefore.size}, totalRecBytes=$totalRecBytes, maxRecType=${maxRec?.recordType}, maxRecBytes=$maxRecBytes (payload=${maxRec?.payload?.length}, ring=${maxRec?.dagRingProofJson?.length}, sig=${maxRec?.signatureBase64?.length}), types=${recordsBefore.groupBy { it.recordType }.mapValues { it.value.size }}")

        // Verify persisted identity prefs exist
        val prefs = app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE)
        println("PREFS BEFORE CLOSE: keys=${prefs.all.keys}, storeLen=${prefs.getString("sovereign_identity_store", null)?.length}, mode=${prefs.getString("vault_wrap_mode", null)}, shadow=${prefs.getString("pinned_admin_fp_shadow", null)}")

        // Verify raw DB file exists on disk
        val dbFile = app.getDatabasePath("dtra_quantum_dlt.db")
        println("DB FILE BEFORE CLOSE: path=${dbFile.absolutePath}, exists=${dbFile.exists()}, bytes=${dbFile.length()}")

        // Simulate full app close / process teardown
        invokeOnCleared(vm1)
        resetDbSingleton()

        println("DB FILE AFTER CLOSE: exists=${dbFile.exists()}, bytes=${dbFile.length()}")

        // --- SESSION 2 (COLD REOPEN) ---
        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.blocks.isNotEmpty()
        }
        // Give combine flow a moment to settle
        delay(500L)

        val db2 = DltDatabase.getInstance(app)
        val blocksAfter = db2.dltDao().getBlocksAscOnce()
        val recordsAfter = db2.dltDao().getAllRecordsOnce()
        val afterReopen = vm2.uiState.value
        println("AFTER REOPEN: inMemFallback=${DltDatabase.isInMemoryFallbackActive()}, blocksDb=${blocksAfter.size}, recordsDb=${recordsAfter.size}, blocksUi=${afterReopen.blocks.size}")
        println("AFTER REOPEN UI: peerId=${afterReopen.currentUid} (was $initialPeerId), addr=${afterReopen.walletAddress} (was $initialIdentityAddr), isAdmin=${afterReopen.isTokenAdmin}, hasPin=${afterReopen.hasAnyAdminPin}, contractsLive=${afterReopen.areAllContractsLiveOnDag}")
        println("AFTER REOPEN BAL: sft=${afterReopen.displayWholeBalanceForSymbol("SFT")}, dtra=${afterReopen.displayWholeBalanceForSymbol("DTRA")}, safeth=${afterReopen.displayWholeBalanceForSymbol("SAFETH")}, availExact=${afterReopen.availableSafethExactFormatted}, cloudErr=${afterReopen.cloudError}")
        afterReopen.nativeTokenStates.forEach { st ->
            println("  TOKEN ${st.spec.symbol}: launched=${st.isLaunched}, supply=${st.currentSupply}, dist=${st.distributedSupply}, treasury=${st.treasuryBalance}, mintCount=${st.mintCount}")
        }

        assertFalse("Room must NOT fall back to in-memory DB", DltDatabase.isInMemoryFallbackActive())
        assertEquals("Peer ID must persist across restart", initialPeerId, afterReopen.currentUid)
        assertEquals("Wallet address must persist across restart", initialIdentityAddr, afterReopen.walletAddress)
        assertEquals("Block count must persist across restart", blocksBefore.size, blocksAfter.size)
        assertTrue("isTokenAdmin must stay true after restart", afterReopen.isTokenAdmin)
        assertTrue("hasAnyAdminPin must stay true after restart", afterReopen.hasAnyAdminPin)
        assertTrue("All 3 tokens must stay launched after restart", afterReopen.nativeTokenStates.all { it.isLaunched })
        assertTrue("All 5 contracts must stay live after restart", afterReopen.areAllContractsLiveOnDag)
        assertEquals(BigInteger("20999000"), afterReopen.displayWholeBalanceForSymbol("SFT"))
        assertEquals(BigInteger("10000000"), afterReopen.displayWholeBalanceForSymbol("DTRA"))
        assertEquals(BigInteger("3145000000"), afterReopen.displayWholeBalanceForSymbol("SAFETH"))

        // Re-running one-time genesis launch after reopen must stay permanently locked
        val blocksCountBeforeRetry = vm2.uiState.value.blocks.size
        vm2.launchAllTokensAndContracts()
        delay(200L)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("Genesis re-launch must NOT add new blocks after reopen", blocksCountBeforeRetry, vm2.uiState.value.blocks.size)

        invokeOnCleared(vm2)
        resetDbSingleton()
    }

    @Test
    fun corruptedIdentityPrefs_doesNotResetPinnedAdminOrShowZeroOnChain() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        val prefs = app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val idMgr1 = P2pIdentityManager(app)
        val id1 = idMgr1.getOrCreateActiveIdentity()
        val pinned1 = idMgr1.pinActiveIdentityAsTreasuryAdmin()
        assertTrue("Expected pin to succeed", pinned1 != null)
        val fp1 = DtraTokenRegistry.computePublicKeySha3(id1.pgpPublicKeyBase64)

        val db1 = DltDatabase.getInstance(app)
        val repo1 = DltRepository(db1.dltDao(), app)
        repo1.ensureSharedNetworkInitialized(
            ownerUid = id1.peerId,
            ownerLabel = id1.displayAlias,
            ownPeerSummary = PeerWalletSummary(id1.peerId, id1.displayAlias, id1.mainWalletAddress, id1.pgpKeyId, id1.pgpPublicKeyBase64, id1.kemPublicKeyBase64, id1.ringPublicKeyBase64)
        ).getOrThrow()

        val signer = db1.dltDao().getValidatorsOnce().first()
        repo1.launchTokensAndContractsOneClick(
            tokensToLaunch = DtraTokenRegistry.allSpecs,
            signerNodeId = signer.id,
            adminPublicKeyBase64 = id1.pgpPublicKeyBase64,
            adminPrivateKeyBase64 = id1.pgpPrivateKeyBase64
        ).getOrThrow()

        // Corrupt the encrypted identity blob (simulating transient Keystore loss)
        prefs.edit().putString("sovereign_identity_store", "ENC:GCM1:AAAA_CORRUPT_BLOB").commit()
        resetDbSingleton()

        val idMgr2 = P2pIdentityManager(app)
        val pinsAfter = idMgr2.pinnedAdminKeySha3s()
        println("PINS AFTER CORRUPT BLOB: $pinsAfter (expected contains $fp1)")
        assertTrue("Shadow pin must survive unreadable vault blob", fp1 in pinsAfter)
        assertEquals(
            "Unreadable vault blob must be quarantined instead of silently erased",
            "ENC:GCM1:AAAA_CORRUPT_BLOB",
            prefs.getString("sovereign_identity_store_quarantine", null)
        )
        // New profile must NOT overwrite shadow pin or be allowed to re-pin
        assertTrue("Re-pinning must be blocked", idMgr2.pinActiveIdentityAsTreasuryAdmin() == null)
        resetDbSingleton()
    }
}
