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
    fun genesisLaunchMintAndNewWalletTransfer_persistAcrossRestartAndTriggerDepositAlert() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()

        // Clear any leftover deposit alert and wallet address prefs from earlier runs
        val prefsDir = java.io.File(app.applicationInfo.dataDir, "shared_prefs")
        prefsDir.listFiles()?.filter {
            it.name.startsWith("dtra_deposit_alerts_") || it.name.startsWith("dtra_wallet_addrs_")
        }?.forEach { it.delete() }

        // Authorize the admin identity at the repository/identity layer (pure P2P ML-DSA-65 pin)
        val idMgr = P2pIdentityManager(app)
        val adminId = idMgr.getOrCreateActiveIdentity()
        val recipientId = idMgr.createNewProfile("NewWalletB", "")
        idMgr.switchProfile(adminId.peerId)

        // --- SESSION 1 (PURE P2P GENESIS STATE & TRANSFERS) ---
        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }
        val initialIdentityAddr = vm1.uiState.value.walletAddress
        val initialPeerId = vm1.uiState.value.currentUid

        // Genesis tokens and smart contracts are permanently sealed at genesis on the DAG
        assertTrue(
            "Genesis tokens must start already launched and live from genesis block",
            vm1.uiState.value.nativeTokenStates.all { it.isLaunched }
        )
        assertTrue(
            "All smart contracts must start preinstalled on the DAG",
            vm1.uiState.value.areAllContractsLiveOnDag
        )
        assertFalse(
            "Genesis launch button must be permanently hidden since genesis is already sealed",
            vm1.uiState.value.canLaunchMainnetGenesis
        )

        // Before joetattooski@gmail.com is configured, node is not recognized as treasury admin
        assertFalse(
            "Unconfigured identity must NOT be treasury admin",
            vm1.uiState.value.isTokenAdmin
        )

        // Non-admin email ("she@example.com") must keep isTokenAdmin = false
        vm1.updateActiveIdentityAlias(adminId.displayAlias, "she@example.com")
        waitUntil { vm1.uiState.value.userEmail == "she@example.com" }
        assertFalse(
            "Non-admin user must NOT become treasury admin",
            vm1.uiState.value.isTokenAdmin
        )

        // Once admin enters joetattooski@gmail.com, sovereign ML-DSA key is bound as admin
        vm1.updateActiveIdentityAlias(adminId.displayAlias, "joetattooski@gmail.com")
        waitUntil { vm1.uiState.value.isAdminEmailConfigured && vm1.uiState.value.isTokenAdmin }

        val afterAdminSet = vm1.uiState.value
        assertTrue("Expected admin after configuring joetattooski@gmail.com", afterAdminSet.isTokenAdmin)
        assertTrue("Expected pin after genesis admin binding", afterAdminSet.hasAnyAdminPin)
        assertEquals(BigInteger("21000000"), afterAdminSet.displayWholeBalanceForSymbol("SFT"))
        assertEquals(BigInteger("10000000"), afterAdminSet.displayWholeBalanceForSymbol("DTRA"))
        assertEquals(BigInteger("3140000000"), afterAdminSet.displayWholeBalanceForSymbol("SAFETH"))

        // Non-admin Wallet B must never become admin — even if she enters the admin email
        vm1.switchLocalIdentity(recipientId.peerId)
        waitUntil { vm1.uiState.value.currentUid == recipientId.peerId }
        assertFalse("Non-admin wallet must NOT become admin", vm1.uiState.value.isTokenAdmin)
        assertFalse("Non-admin wallet must NOT see genesis launch button", vm1.uiState.value.canLaunchMainnetGenesis)
        vm1.updateActiveIdentityAlias(recipientId.displayAlias, "joetattooski@gmail.com")
        waitUntil { vm1.uiState.value.userEmail == "joetattooski@gmail.com" }
        assertFalse("Typing admin email on Wallet B must NOT grant admin rights", vm1.uiState.value.isTokenAdmin)

        // Switch back to Admin for mint + 1,000 SAFETH send
        vm1.switchLocalIdentity(adminId.peerId)
        waitUntil { vm1.uiState.value.currentUid == adminId.peerId && vm1.uiState.value.isTokenAdmin }

        vm1.mintAdditionalSafethCash("5000000", "Persist test mint")
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && s.displayWholeBalanceForSymbol("SAFETH") == BigInteger("3145000000")
        }

        // Send 1,000 SAFETH to the brand-new receiving wallet (NewWalletB)
        vm1.sendFromAdminTreasuryControlWallet(
            symbol = "SAFETH",
            rawAmountText = "1000",
            recipientAddress = recipientId.mainWalletAddress,
            paymentRef = "TestOrder1",
            memo = "Send 1k SAFETH test",
            executeZkPrivacy = true
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && (s.displayWholeBalanceForSymbol("SAFETH") == BigInteger("3144999000") || s.walletSendIsError)
        }
        assertFalse(
            "Treasury send failed: ${vm1.uiState.value.walletSendMessage} (status=${vm1.uiState.value.statusMessage})",
            vm1.uiState.value.walletSendIsError
        )
        assertEquals(BigInteger("3144999000"), vm1.uiState.value.displayWholeBalanceForSymbol("SAFETH"))
        assertEquals("3,144,999,000", vm1.uiState.value.availableSafethCompactFormatted)

        // Also verify fractional SAFETH_TRANSFER as admin updates unified balance (Upload + Wallet + Escrow)
        vm1.submitSafethTransfer(
            recipientAddress = recipientId.mainWalletAddress,
            amountSafethText = "0.050",
            memo = "Admin fractional send test",
            isPrivate = true,
            selectedTokenName = "SAFETH Cash"
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted != "3,144,999,000" || s.walletSendIsError)
        }
        assertFalse(
            "Admin fractional send failed: ${vm1.uiState.value.walletSendMessage}",
            vm1.uiState.value.walletSendIsError
        )
        assertEquals("3,144,998,999.9495", vm1.uiState.value.availableSafethCompactFormatted)
        assertEquals(BigInteger("3144998999"), vm1.uiState.value.displayWholeBalanceForSymbol("SAFETH"))

        val db1 = DltDatabase.getInstance(app)
        val blocksBefore = db1.dltDao().getBlocksAscOnce()

        // Simulate full app close / process teardown
        invokeOnCleared(vm1)
        resetDbSingleton()

        // --- SESSION 2 (COLD REOPEN AS ADMIN) ---
        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.blocks.isNotEmpty()
        }
        delay(300L)

        val db2 = DltDatabase.getInstance(app)
        val blocksAfter = db2.dltDao().getBlocksAscOnce()
        val afterReopen = vm2.uiState.value

        val snapshotFile = java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json")
        assertTrue("Encrypted ledger snapshot must exist on disk", snapshotFile.exists())
        assertTrue(
            "Disk ledger snapshot must be AES-256-GCM encrypted (DTRA-ENC1)",
            com.example.crypto.DeviceAtRestVault.isEncryptedBlob(snapshotFile.readBytes())
        )

        val adminDbBalances = db2.dltDao().getWalletBalancesForOwner(adminId.peerId)
        assertEquals(
            "3,144,998,999.9495",
            adminDbBalances.firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )

        assertFalse("Room must NOT fall back to in-memory DB", DltDatabase.isInMemoryFallbackActive())
        assertEquals("Peer ID must persist across restart", initialPeerId, afterReopen.currentUid)
        assertEquals("Wallet address must persist across restart", initialIdentityAddr, afterReopen.walletAddress)
        assertEquals("Block count must persist across restart", blocksBefore.size, blocksAfter.size)
        assertTrue("isTokenAdmin must stay true after restart", afterReopen.isTokenAdmin)
        assertTrue("hasAnyAdminPin must stay true after restart", afterReopen.hasAnyAdminPin)
        assertTrue("All 3 tokens must stay launched after restart", afterReopen.nativeTokenStates.all { it.isLaunched })
        assertTrue("All 5 contracts must stay live after restart", afterReopen.areAllContractsLiveOnDag)
        assertEquals(BigInteger("21000000"), afterReopen.displayWholeBalanceForSymbol("SFT"))
        assertEquals(BigInteger("10000000"), afterReopen.displayWholeBalanceForSymbol("DTRA"))
        assertEquals(BigInteger("3144998999"), afterReopen.displayWholeBalanceForSymbol("SAFETH"))
        assertEquals("3,144,998,999.9495", afterReopen.availableSafethCompactFormatted)

        // --- SWITCH TO BRAND-NEW WALLET B (FIRST OPEN) ---
        vm2.switchLocalIdentity(recipientId.peerId)
        waitUntil {
            val s = vm2.uiState.value
            s.currentUid == recipientId.peerId && s.displayWholeBalanceForSymbol("SAFETH") == BigInteger("1000")
        }
        val walletBState = vm2.uiState.value
        assertEquals("New wallet must receive 1,000 SAFETH", BigInteger("1000"), walletBState.displayWholeBalanceForSymbol("SAFETH"))
        assertEquals("1,000.05", walletBState.availableSafethCompactFormatted)
        val alert = walletBState.activeDepositAlert
        assertTrue(
            "Brand-new wallet MUST trigger deposit alert on first arrival instead of swallowing it (got $alert)",
            alert != null &&
                alert.symbol == "SAFETH" &&
                (alert.amountFormatted == "1,000" || alert.amountFormatted == "0.050")
        )
        var walletBDbSafeth: String? = null
        withTimeout(10_000L) {
            while (walletBDbSafeth != "1,000.05") {
                walletBDbSafeth = db2.dltDao().getWalletBalancesForOwner(recipientId.peerId)
                    .firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
                if (walletBDbSafeth != "1,000.05") delay(50L)
            }
        }
        assertEquals("1,000.05", walletBDbSafeth)

        invokeOnCleared(vm2)
        resetDbSingleton()
    }

    @Test
    fun corruptedIdentityPrefs_doesNotResetPinnedAdminOrShowZeroOnChain() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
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
