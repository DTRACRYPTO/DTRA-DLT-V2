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
        assertTrue("Original genesis device pin should succeed", idMgr.pinActiveIdentityAsTreasuryAdmin() != null)
        val db0 = DltDatabase.getInstance(app)
        DltRepository(db0.dltDao(), app).ensureSharedNetworkInitialized(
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

        // --- SESSION 1 (PURE P2P GENESIS STATE & TRANSFERS) ---
        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }
        val initialIdentityAddr = vm1.uiState.value.walletAddress
        val initialPeerId = vm1.uiState.value.currentUid

        // Genesis tokens and smart contracts are permanently sealed at genesis on the original genesis chain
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

        // Admin identity is authorized purely by its pinned ML-DSA-65 key (regardless of email alias)
        assertTrue(
            "Pinned genesis key must be recognized as treasury admin",
            vm1.uiState.value.isTokenAdmin
        )
        vm1.updateActiveIdentityAlias(adminId.displayAlias, "she@example.com")
        waitUntil { vm1.uiState.value.userEmail == "she@example.com" }
        assertTrue(
            "Pinned key remains admin even with a different email alias",
            vm1.uiState.value.isTokenAdmin
        )

        vm1.updateActiveIdentityAlias(adminId.displayAlias, "joetattooski@gmail.com")
        waitUntil { vm1.uiState.value.isAdminEmailConfigured && vm1.uiState.value.isTokenAdmin }

        val afterAdminSet = vm1.uiState.value
        assertTrue("Expected admin for pinned genesis key", afterAdminSet.isTokenAdmin)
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
            !s.isBusy && (s.availableSafethCompactFormatted == "3,144,998,999.9495" || s.walletSendIsError)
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

    @Test
    fun sendTenSafethToSovereignNode2_deductsUploadBalanceAndPersistsBothUsersInSqlDb() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.deleteDatabase("dtra_quantum_dlt_sealed.db")
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()

        val prefsDir = java.io.File(app.applicationInfo.dataDir, "shared_prefs")
        prefsDir.listFiles()?.filter {
            it.name.startsWith("dtra_deposit_alerts_") || it.name.startsWith("dtra_wallet_addrs_")
        }?.forEach { it.delete() }

        val targetAddr = "dtra-pq19692a27cf6768e1aa2"
        val idMgr = P2pIdentityManager(app)
        val adminId = idMgr.getOrCreateActiveIdentity()
        assertTrue("Original genesis device pin should succeed", idMgr.pinActiveIdentityAsTreasuryAdmin() != null)
        val dbPre = DltDatabase.getInstance(app)
        DltRepository(dbPre.dltDao(), app).ensureSharedNetworkInitialized(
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
        val peerNode2 = PeerWalletSummary(
            userId = "peer_sovereign_node_2",
            displayName = "Sovereign Node 2",
            walletAddress = targetAddr,
            pgpKeyId = "0xNODE2",
            isOnline = true
        )

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }

        // Seed paired Sovereign Node 2 into SQLCipher/Room database
        val db1 = DltDatabase.getInstance(app)
        val repo1 = DltRepository(db1.dltDao(), app)
        repo1.upsertPeerWallet(peerNode2)

        // Verify pinned admin identity & initial 3,140,000,000 SAFETH Cash
        vm1.updateActiveIdentityAlias(adminId.displayAlias, "joetattooski@gmail.com")
        waitUntil { vm1.uiState.value.isTokenAdmin && vm1.uiState.value.availableSafethCompactFormatted == "3,140,000,000" }

        // 1) Admin sends 10 SAFETH Cash to Sovereign Node 2 (dtra-pq19692a27cf6768e1aa2)
        vm1.submitSafethTransfer(
            recipientAddress = targetAddr,
            amountSafethText = "10",
            memo = "Send 10 SAFETH Cash to Sovereign Node 2",
            isPrivate = true,
            selectedTokenName = "SAFETH Cash"
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted == "3,139,999,990" || s.walletSendIsError)
        }
        assertFalse("Send failed: ${vm1.uiState.value.walletSendMessage}", vm1.uiState.value.walletSendIsError)
        assertEquals("3,139,999,990", vm1.uiState.value.availableSafethCompactFormatted)

        // Verify both sender AND Sovereign Node 2 exist in wallet_balances & balance_ledger_entries
        var adminRow: com.example.data.WalletBalanceEntity? = null
        var node2Row: com.example.data.WalletBalanceEntity? = null
        withTimeout(10_000L) {
            while (adminRow?.formattedCompact != "3,139,999,990" || node2Row?.formattedCompact != "10.00") {
                adminRow = db1.dltDao().getWalletBalancesForOwner(adminId.peerId)
                    .firstOrNull { it.symbol == "SAFETH" }
                node2Row = db1.dltDao().getWalletBalancesByAddress(targetAddr)
                    .firstOrNull { it.symbol == "SAFETH" }
                if (adminRow?.formattedCompact != "3,139,999,990" || node2Row?.formattedCompact != "10.00") {
                    delay(50L)
                }
            }
        }
        assertEquals("3,139,999,990", adminRow?.formattedCompact)
        assertEquals("10.00", node2Row?.formattedCompact)
        assertEquals("Sovereign Node 2", node2Row?.displayName)

        val node2Ledger = db1.dltDao().getBalanceLedgerEntriesForAccount("peer_sovereign_node_2")
        assertTrue("Expected ledger credit entry for Sovereign Node 2", node2Ledger.any { it.symbol == "SAFETH" && it.deltaTenThousandths == "100000" })

        // 2) Simulate low BFT quorum (< 3 online validators) and send 10 more SAFETH Cash via SAFETH_TRANSFER (pending mempool)
        val localValidators = db1.dltDao().getValidatorsOnce().filter { it.ownerUid == adminId.peerId }
        localValidators.drop(2).forEach { v -> db1.dltDao().upsertValidator(v.copy(isOnline = false)) }
        waitUntil { vm1.uiState.value.onlineValidatorCount < 3 }

        vm1.submitSafethTransfer(
            recipientAddress = targetAddr,
            amountSafethText = "10.000",
            memo = "Pending send test",
            isPrivate = true,
            selectedTokenName = "SAFETH Cash"
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted != "3,139,999,990" || s.walletSendIsError)
        }
        // Admin whole send routes through sendFromAdminTreasuryControlWallet which requires 3 online validators
        assertTrue("Treasury whole send should surface clear quorum error", vm1.uiState.value.walletSendIsError)
        assertTrue(
            "Failed treasury send must NOT leave an orphaned pending record",
            db1.dltDao().getPendingRecordsOnce().isEmpty()
        )

        // Restore online quorum, create non-admin profile, fund with 20 SAFETH Cash, earn CSV or send 10.50 -> verify pending deduction
        localValidators.forEach { v -> db1.dltDao().upsertValidator(v.copy(isOnline = true)) }
        waitUntil { vm1.uiState.value.onlineValidatorCount >= 3 }

        // Test micro-SAFETH pending deduction directly via repository + ViewModel observation
        val senderNode = vm1.uiState.value.validators.first { it.isLocalDeviceNode }
        localValidators.drop(2).forEach { v -> db1.dltDao().upsertValidator(v.copy(isOnline = false)) }
        waitUntil { vm1.uiState.value.onlineValidatorCount < 3 }
        val pendingRes = repo1.submitAndSettleMicropaymentInstant(
            recipientAddress = targetAddr,
            microSafethAmount = 10_000L, // 10.000 SAFETH
            memo = "Pending 10 SAFETH micro transfer",
            signerNodeId = senderNode.id,
            txAddress = vm1.uiState.value.activeRandomDtraAddress,
            isPrivate = false
        ).getOrThrow()
        assertEquals("Should be queued in mempool when <3 validators online", null, pendingRes.second)

        waitUntil {
            vm1.uiState.value.pendingRecords.isNotEmpty() &&
                vm1.uiState.value.availableSafethCompactFormatted == "3,139,999,979.9995"
        }
        assertEquals("3,139,999,979.9995", vm1.uiState.value.availableSafethCompactFormatted)

        var node2AfterPending: com.example.data.WalletBalanceEntity? = null
        withTimeout(10_000L) {
            while (node2AfterPending?.formattedCompact != "20.00") {
                node2AfterPending = db1.dltDao().getWalletBalancesByAddress(targetAddr)
                    .firstOrNull { it.symbol == "SAFETH" }
                if (node2AfterPending?.formattedCompact != "20.00") delay(50L)
            }
        }
        assertEquals("20.00", node2AfterPending?.formattedCompact)

        // Restart app cold and verify both users' balances persist identically across sessions
        invokeOnCleared(vm1)
        resetDbSingleton()

        val vm2 = DltViewModel(app)
        waitUntil { !vm2.uiState.value.isInitializing && vm2.uiState.value.blocks.isNotEmpty() }
        val db2 = DltDatabase.getInstance(app)
        assertEquals("3,139,999,979.9995", vm2.uiState.value.availableSafethCompactFormatted)
        assertEquals(
            "20.00",
            db2.dltDao().getWalletBalancesByAddress(targetAddr).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )

        invokeOnCleared(vm2)
        resetDbSingleton()
    }

    @Test
    fun roomMigration7To8_preservesAllUserBalancesAndCreatesLedgerEntriesTable() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val dbName = "test_mig_7_to_8_${System.nanoTime()}.db"
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE `wallet_balances` (
                                `balanceKey` TEXT NOT NULL PRIMARY KEY,
                                `ownerUid` TEXT NOT NULL,
                                `walletAddress` TEXT NOT NULL,
                                `displayName` TEXT NOT NULL,
                                `symbol` TEXT NOT NULL,
                                `wholeUnits` TEXT NOT NULL,
                                `tenThousandthsUnits` TEXT NOT NULL,
                                `formattedCompact` TEXT NOT NULL,
                                `isAdminWallet` INTEGER NOT NULL,
                                `lastLedgerRound` INTEGER NOT NULL,
                                `stateRootSha3` TEXT NOT NULL,
                                `updatedAtMillis` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO `wallet_balances` VALUES ('peer_sovereign_node_2|SAFETH', 'peer_sovereign_node_2', 'dtra-pq19692a27cf6768e1aa2', 'Sovereign Node 2', 'SAFETH', '10', '100000', '10.00', 0, 5, 'abc', 1000)"
                        )
                    }

                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val db = helper.writableDatabase
            DltDatabase.MIGRATION_7_8.migrate(db)

            db.query("SELECT `displayName`, `walletAddress`, `formattedCompact` FROM `wallet_balances` WHERE `ownerUid` = 'peer_sovereign_node_2'").use { c ->
                assertTrue("Existing v7 user balance must survive v7->v8 migration", c.moveToFirst())
                assertEquals("Sovereign Node 2", c.getString(0))
                assertEquals("dtra-pq19692a27cf6768e1aa2", c.getString(1))
                assertEquals("10.00", c.getString(2))
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='balance_ledger_entries'").use { c ->
                assertTrue("balance_ledger_entries table must exist after v7->v8 migration", c.moveToFirst())
            }
        } finally {
            helper.close()
            ctx.deleteDatabase(dbName)
        }
    }

    @Test
    fun sendOneSafethZkGhost_deductsDbAndUi_ghostsExport_andBlocksDoubleSpends() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.deleteDatabase("dtra_quantum_dlt_sealed.db")
        app.getSharedPreferences("dtra_p2p_identity_v1", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()

        val node2Addr = "dtra-pq156380d9d29d488b2fb"
        val idMgrPre = P2pIdentityManager(app)
        val adminPre = idMgrPre.getOrCreateActiveIdentity()
        assertTrue("Original genesis device pin should succeed", idMgrPre.pinActiveIdentityAsTreasuryAdmin() != null)
        val dbPre = DltDatabase.getInstance(app)
        DltRepository(dbPre.dltDao(), app).ensureSharedNetworkInitialized(
            ownerUid = adminPre.peerId,
            ownerLabel = adminPre.displayAlias,
            ownPeerSummary = PeerWalletSummary(
                adminPre.peerId,
                adminPre.displayAlias,
                adminPre.mainWalletAddress,
                adminPre.pgpKeyId,
                adminPre.pgpPublicKeyBase64,
                adminPre.kemPublicKeyBase64,
                adminPre.ringPublicKeyBase64
            ),
            mintLocalGenesisTokens = true
        ).getOrThrow()

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }

        val db1 = DltDatabase.getInstance(app)
        val repo1 = DltRepository(db1.dltDao(), app)
        repo1.upsertPeerWallet(
            com.example.p2p.PeerWalletSummary(
                userId = "peer_sovereign_node_2",
                displayName = "Sovereign Node 2",
                walletAddress = node2Addr,
                pgpKeyId = "0xNODE2",
                isOnline = true
            )
        )
        vm1.updateActiveIdentityAlias("Sovereign Node", "joetattooski@gmail.com")
        waitUntil {
            val s = vm1.uiState.value
            s.isTokenAdmin && s.isDbBalancesSynced && s.availableSafethCompactFormatted == "3,140,000,000"
        }
        val adminUid = vm1.uiState.value.currentUid

        // Send 1 SAFETH Cash via ZK ghost send to Sovereign Node 2
        vm1.submitSafethTransfer(
            recipientAddress = node2Addr,
            amountSafethText = "1",
            memo = "ZK Ghost 1 SAFETH",
            isPrivate = true,
            selectedTokenName = "SAFETH Cash"
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted == "3,139,999,999" || s.walletSendIsError)
        }
        assertFalse("ZK send failed: ${vm1.uiState.value.walletSendMessage}", vm1.uiState.value.walletSendIsError)
        assertTrue("UI must be synced directly from encrypted DB", vm1.uiState.value.isDbBalancesSynced)
        assertEquals("3,139,999,999", vm1.uiState.value.availableSafethCompactFormatted)

        // Verify SQL database balances & ledger entries for BOTH accounts
        val adminDbRow = db1.dltDao().getWalletBalancesForOwner(adminUid).firstOrNull { it.symbol == "SAFETH" }
        val node2DbRow = db1.dltDao().getWalletBalancesByAddress(node2Addr).firstOrNull { it.symbol == "SAFETH" }
        assertEquals("3,139,999,999", adminDbRow?.formattedCompact)
        assertEquals("1.00", node2DbRow?.formattedCompact)
        assertEquals(
            "UI must match DB row exactly",
            adminDbRow?.formattedCompact,
            vm1.uiState.value.availableSafethCompactFormatted
        )

        // Verify public ledger JSON export ghosts the ZK transaction while preserving SHA3 & keyImagePrefix
        val exportJson = com.example.dlt.DltConsensusEngine.exportLedgerSnapshotJson(
            vm1.uiState.value.blocks,
            vm1.uiState.value.validators
        )
        assertTrue("Export must ghost ZK tx subject", exportJson.contains("ZK-Shielded Ghost TX"))
        assertFalse("Export must NOT leak ghost tx recipient address", exportJson.contains(node2Addr))

        // Verify ZK double-spend guard in DltBalanceEngine ignores duplicate keyImage replay
        val lastBlk = vm1.uiState.value.blocks.maxByOrNull { it.index }!!
        val zkRec = lastBlk.records.first { it.recordType == com.example.dlt.RecordType.TREASURY_SEND && it.isPrivate }
        assertFalse("ZK send must carry a keyImage", zkRec.keyImage.isNullOrBlank())
        val dupRec = zkRec.copy(id = "dup_${zkRec.id}")
        val replayResult = com.example.data.DltBalanceEngine.computeAllAccounts(
            appContext = app,
            blocks = vm1.uiState.value.blocks,
            pendingRecords = listOf(dupRec),
            validators = vm1.uiState.value.validators,
            localProfiles = com.example.p2p.P2pIdentityManager(app).listProfiles(),
            peers = vm1.uiState.value.peerWallets,
            escrows = vm1.uiState.value.escrows,
            pinnedAdminKeySha3s = com.example.p2p.P2pIdentityManager(app).pinnedAdminKeySha3s()
        )
        val node2AfterDup = replayResult.walletBalances
            .firstOrNull { it.walletAddress.equals(node2Addr, ignoreCase = true) && it.symbol == "SAFETH" }
        assertEquals("Duplicate keyImage MUST NOT double-credit recipient", "1.00", node2AfterDup?.formattedCompact)

        // Cold restart — exact balances must persist
        invokeOnCleared(vm1)
        resetDbSingleton()
        val vm2 = DltViewModel(app)
        waitUntil { !vm2.uiState.value.isInitializing && vm2.uiState.value.isDbBalancesSynced }
        assertEquals("3,139,999,999", vm2.uiState.value.availableSafethCompactFormatted)
        val db2 = DltDatabase.getInstance(app)
        assertEquals(
            "1.00",
            db2.dltDao().getWalletBalancesByAddress(node2Addr).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )

        invokeOnCleared(vm2)
        resetDbSingleton()
    }

    @Test
    fun nonAdminPeer_sendOneSafethTokenAndMicro_deductsInDbAndUi() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        app.deleteDatabase("dtra_quantum_dlt_sealed.db")
        app.getSharedPreferences("dtra_p2p_identity_v1", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()

        val node2Addr = "dtra-pq156380d9d29d488b2fb"
        val idMgrPre = P2pIdentityManager(app)
        val adminPre = idMgrPre.getOrCreateActiveIdentity()
        assertTrue("Original genesis device pin should succeed", idMgrPre.pinActiveIdentityAsTreasuryAdmin() != null)
        val dbPre = DltDatabase.getInstance(app)
        DltRepository(dbPre.dltDao(), app).ensureSharedNetworkInitialized(
            ownerUid = adminPre.peerId,
            ownerLabel = adminPre.displayAlias,
            ownPeerSummary = PeerWalletSummary(
                adminPre.peerId,
                adminPre.displayAlias,
                adminPre.mainWalletAddress,
                adminPre.pgpKeyId,
                adminPre.pgpPublicKeyBase64,
                adminPre.kemPublicKeyBase64,
                adminPre.ringPublicKeyBase64
            ),
            mintLocalGenesisTokens = true
        ).getOrThrow()

        val vm = DltViewModel(app)
        waitUntil {
            val s = vm.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty()
        }

        // Verify pinned admin, fund a non-admin Sovereign Node profile with 5 SAFETH Cash, then switch to it
        vm.updateActiveIdentityAlias("Admin Vault", "joetattooski@gmail.com")
        waitUntil { vm.uiState.value.isTokenAdmin && vm.uiState.value.availableSafethCompactFormatted == "3,140,000,000" }
        val db = DltDatabase.getInstance(app)
        val repo = DltRepository(db.dltDao(), app)
        repo.upsertPeerWallet(
            com.example.p2p.PeerWalletSummary(
                userId = "peer_sovereign_node_2",
                displayName = "Sovereign Node 2",
                walletAddress = node2Addr,
                pgpKeyId = "0xNODE2",
                isOnline = true
            )
        )

        vm.createLocalIdentity("Sovereign Node")
        waitUntil { !vm.uiState.value.isTokenAdmin && vm.uiState.value.userDisplayName == "Sovereign Node" }
        val peerProfileId = vm.uiState.value.currentUid
        val peerAddr = vm.uiState.value.walletAddress

        // Switch back to admin to send 5 SAFETH Cash to Sovereign Node
        val adminProfile = vm.uiState.value.availableProfiles.first { it.displayAlias == "Admin Vault" }
        vm.switchLocalIdentity(adminProfile.peerId)
        waitUntil { vm.uiState.value.isTokenAdmin && vm.uiState.value.currentUid == adminProfile.peerId }
        vm.submitSafethTransfer(peerAddr, "5", "Seed Sovereign Node", isPrivate = true, selectedTokenName = "SAFETH Cash")
        waitUntil { !vm.uiState.value.isBusy && vm.uiState.value.availableSafethCompactFormatted == "3,139,999,995" }

        // Switch to non-admin Sovereign Node and send 1 SAFETH Cash via ZK TOKEN_TRANSFER
        vm.switchLocalIdentity(peerProfileId)
        waitUntil {
            val s = vm.uiState.value
            !s.isTokenAdmin && s.currentUid == peerProfileId && s.isDbBalancesSynced && s.availableSafethCompactFormatted == "5.00"
        }
        vm.submitSafethTransfer(node2Addr, "1", "Peer ZK 1 SAFETH", isPrivate = true, selectedTokenName = "SAFETH Cash")
        waitUntil {
            val s = vm.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted == "3.9995" || s.walletSendIsError)
        }
        assertFalse("Peer send failed: ${vm.uiState.value.walletSendMessage}", vm.uiState.value.walletSendIsError)
        assertEquals("3.9995", vm.uiState.value.availableSafethCompactFormatted)
        assertEquals(
            "3.9995",
            db.dltDao().getWalletBalancesForOwner(peerProfileId).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )
        assertEquals(
            "1.00",
            db.dltDao().getWalletBalancesByAddress(node2Addr).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )

        // Now test micro-SAFETH path (SAFETH_TRANSFER) by crediting 2.500 micro-SAFETH via CSV upload record
        val signer = vm.uiState.value.validators.first { it.isLocalDeviceNode && it.ownerUid == peerProfileId }
        val preview = com.example.dlt.CsvParsePreview(
            fileName = "micro_seed.csv",
            platform = com.example.dlt.DataSourcePlatform.AMAZON,
            rowCount = 25,
            columnCount = 2,
            dataBytes = 1024L,
            headers = listOf("order_id", "amount"),
            redactedPiiColumns = emptyList(),
            estimatedCredits = 2_500L, // 2.500 SAFETH
            payloadSha3 = com.example.crypto.QuantumCryptoEngine.sha3_256Hex("rows=25;platform=AMAZON"),
            sanitizedSummaryPayload = "rows=25;platform=AMAZON"
        )
        val csvRes = repo.submitAndSettleCsvInstant(
            preview = preview,
            signerNodeId = signer.id,
            txAddress = peerAddr,
            isPrivate = true
        ).getOrThrow()
        assertTrue("CSV upload should settle immediately", csvRes.second != null)
        // Wait for VM to reflect 3.9995 + 2.500 - 0.0005 fee = 6.499
        waitUntil { vm.uiState.value.availableSafethCompactFormatted == "6.499" }

        // Send 0.5 SAFETH (routes to SAFETH_TRANSFER micro path) via ZK send
        vm.submitSafethTransfer(node2Addr, "0.5", "Peer ZK micro 0.5", isPrivate = true, selectedTokenName = "SAFETH Cash")
        waitUntil {
            val s = vm.uiState.value
            !s.isBusy && (s.availableSafethCompactFormatted == "5.9985" || s.walletSendIsError)
        }
        assertFalse("Micro send failed: ${vm.uiState.value.walletSendMessage}", vm.uiState.value.walletSendIsError)
        assertEquals("5.9985", vm.uiState.value.availableSafethCompactFormatted)
        assertEquals(
            "5.9985",
            db.dltDao().getWalletBalancesForOwner(peerProfileId).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )
        assertEquals(
            "1.50",
            db.dltDao().getWalletBalancesByAddress(node2Addr).firstOrNull { it.symbol == "SAFETH" }?.formattedCompact
        )

        invokeOnCleared(vm)
        resetDbSingleton()
    }
}
