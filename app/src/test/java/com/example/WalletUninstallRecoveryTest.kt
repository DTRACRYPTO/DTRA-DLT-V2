package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.p2p.DecodedRecoveryPayload
import com.example.p2p.P2pIdentityManager
import com.example.p2p.PeerWalletSummary
import com.example.p2p.WalletRecoveryEngine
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WalletUninstallRecoveryTest {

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

    private fun wipeAppLikeUninstall(app: Application) {
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.deleteDatabase("dtra_quantum_dlt_sealed.db")
        File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
        val prefsDir = File(app.applicationInfo.dataDir, "shared_prefs")
        prefsDir.listFiles()?.forEach { it.delete() }
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()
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
    fun encryptedRecoveryKey_restoresExactBalancesAndAdminAfterFullUninstall() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        wipeAppLikeUninstall(app)

        val targetAddr = "dtra-pq19692a27cf6768e1aa2"
        val idMgr1 = P2pIdentityManager(app)
        val adminId = idMgr1.getOrCreateActiveIdentity()
        assertTrue("Original genesis test device pin should succeed", idMgr1.pinActiveIdentityAsTreasuryAdmin() != null)
        val db1 = DltDatabase.getInstance(app)
        DltRepository(db1.dltDao(), app).ensureSharedNetworkInitialized(
            ownerUid = adminId.peerId,
            ownerLabel = adminId.displayAlias,
            ownPeerSummary = PeerWalletSummary(
                adminId.peerId,
                adminId.displayAlias,
                adminId.mainWalletAddress,
                adminId.pgpKeyId,
                adminId.pgpPublicKeyBase64,
                adminId.kemPublicKeyBase64,
                adminId.ringPublicKeyBase64
            ),
            mintLocalGenesisTokens = true
        ).getOrThrow()

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }

        // Pair Sovereign Node 2 & update display alias (email alias never grants admin; key was explicitly pinned)
        DltRepository(db1.dltDao(), app).upsertPeerWallet(
            PeerWalletSummary(
                userId = "peer_sovereign_node_2",
                displayName = "Sovereign Node 2",
                walletAddress = targetAddr,
                pgpKeyId = "0xNODE2",
                isOnline = true
            )
        )
        vm1.updateActiveIdentityAlias("Admin Vault", "joetattooski@gmail.com")
        waitUntil { vm1.uiState.value.isTokenAdmin && vm1.uiState.value.availableSafethCompactFormatted == "3,140,000,000" }

        // Send 10 SAFETH Cash to Sovereign Node 2 so both balances are non-default
        vm1.submitSafethTransfer(
            recipientAddress = targetAddr,
            amountSafethText = "10",
            memo = "Pre-uninstall transfer",
            isPrivate = true,
            selectedTokenName = "SAFETH Cash"
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted == "3,139,999,990" || s.walletSendIsError)
        }
        assertFalse("Send failed: ${vm1.uiState.value.walletSendMessage}", vm1.uiState.value.walletSendIsError)
        assertEquals("3,139,999,990", vm1.uiState.value.availableSafethCompactFormatted)

        // Export password-encrypted recovery key (DTRA-ENC-V1:...)
        val recoveryKey = vm1.buildFullRecoveryKey("StrongPass123!").getOrThrow()
        assertTrue(recoveryKey.startsWith(WalletRecoveryEngine.ENCRYPTED_KEY_PREFIX))

        // Simulate complete UNINSTALL (wipes DB, snapshot, and ALL SharedPreferences)
        invokeOnCleared(vm1)
        wipeAppLikeUninstall(app)

        // Simulate fresh REINSTALL — brand new identity & fresh dummy genesis chain
        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }
        val freshPeerId = vm2.uiState.value.currentUid
        assertTrue("Reinstall must start with a fresh peerId", freshPeerId != adminId.peerId)
        assertFalse("Reinstall must NOT be admin before recovery", vm2.uiState.value.isTokenAdmin)

        // Wrong password must fail safely without corrupting the wallet
        vm2.restoreWalletFromRecoveryKey(recoveryKey, "WrongPassword!")
        waitUntil { !vm2.uiState.value.isBusy && vm2.uiState.value.recoveryFeedbackMessage != null }
        assertTrue(vm2.uiState.value.recoveryFeedbackIsError)
        assertEquals(freshPeerId, vm2.uiState.value.currentUid)

        // Correct password restores identity, admin authority, exact balance, and paired peers!
        vm2.clearRecoveryFeedback()
        vm2.restoreWalletFromRecoveryKey(recoveryKey, "StrongPass123!")
        waitUntil {
            val s = vm2.uiState.value
            !s.isBusy && s.currentUid == adminId.peerId && s.availableSafethCompactFormatted == "3,139,999,990" &&
                s.recoveryFeedbackMessage != null
        }
        assertFalse("Restore failed: ${vm2.uiState.value.recoveryFeedbackMessage}", vm2.uiState.value.recoveryFeedbackIsError)
        assertTrue("Admin authority must be restored", vm2.uiState.value.isTokenAdmin)
        assertEquals(adminId.mainWalletAddress, vm2.uiState.value.walletAddress)
        assertEquals("3,139,999,990", vm2.uiState.value.availableSafethCompactFormatted)

        val db2 = DltDatabase.getInstance(app)
        withTimeout(10_000L) {
            while (
                db2.dltDao().getWalletBalancesByAddress(targetAddr).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact != "10.00"
            ) {
                delay(50L)
            }
        }
        assertEquals(
            "3,139,999,990",
            db2.dltDao().getWalletBalancesForOwner(adminId.peerId).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )
        assertEquals(
            "10.00",
            db2.dltDao().getWalletBalancesByAddress(targetAddr).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )

        // Cold restart after restore — everything must stay persisted!
        invokeOnCleared(vm2)
        resetDbSingleton()
        val vm3 = DltViewModel(app)
        waitUntil { !vm3.uiState.value.isInitializing && vm3.uiState.value.blocks.isNotEmpty() }
        assertEquals(adminId.peerId, vm3.uiState.value.currentUid)
        assertTrue(vm3.uiState.value.isTokenAdmin)
        assertEquals("3,139,999,990", vm3.uiState.value.availableSafethCompactFormatted)

        invokeOnCleared(vm3)
        wipeAppLikeUninstall(app)
    }

    @Test
    fun plainRecoveryKey_rejectsTampering_andLegacyJsonRestoresIdentity() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        wipeAppLikeUninstall(app)

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }
        val origId = vm1.uiState.value.currentUid
        val origAddr = vm1.uiState.value.walletAddress

        // 1) Unencrypted signed DTRA-KEY-V1:... round-trips and rejects tampering
        val plainKey = vm1.buildFullRecoveryKey("").getOrThrow()
        assertTrue(plainKey.startsWith(WalletRecoveryEngine.PLAIN_KEY_PREFIX))
        val decoded = WalletRecoveryEngine.decodeRecoveryInput(plainKey).getOrThrow()
        assertTrue(decoded is DecodedRecoveryPayload.FullBundle)

        val tampered = plainKey.dropLast(6) + if (plainKey.endsWith("AAAAAA")) "BBBBBB" else "AAAAAA"
        assertTrue("Tampered key must be rejected", WalletRecoveryEngine.decodeRecoveryInput(tampered).isFailure)

        // 2) Legacy raw identity JSON still decodes and restores cleanly
        val legacyJson = vm1.exportIdentityBackupJson()
        val legacyDecoded = WalletRecoveryEngine.decodeRecoveryInput(legacyJson).getOrThrow()
        assertTrue(legacyDecoded is DecodedRecoveryPayload.IdentityOnly)

        invokeOnCleared(vm1)
        wipeAppLikeUninstall(app)

        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }
        vm2.restoreWalletFromRecoveryKey(legacyJson, "")
        waitUntil { !vm2.uiState.value.isBusy && vm2.uiState.value.currentUid == origId }
        assertEquals(origAddr, vm2.uiState.value.walletAddress)
        assertFalse(vm2.uiState.value.recoveryFeedbackIsError)

        invokeOnCleared(vm2)
        wipeAppLikeUninstall(app)
    }
}
