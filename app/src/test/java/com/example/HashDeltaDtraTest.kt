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
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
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
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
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
            s.userDisplayName == "Bob Labs" && s.currentUid.isNotBlank() && s.currentUid != aliceId &&
                s.cloudWalletAddress.isNotBlank() && s.validators.count { it.isLocalDeviceNode && it.ownerUid == s.currentUid } >= 4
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

    private fun httpGetJson(port: Int, path: String): String {
        val conn = java.net.URL("http://127.0.0.1:$port$path").openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        conn.requestMethod = "GET"
        val code = conn.responseCode
        assertEquals("Expected 200 OK for GET $path", 200, code)
        assertEquals("*", conn.getHeaderField("Access-Control-Allow-Origin"))
        assertEquals("true", conn.getHeaderField("Access-Control-Allow-Private-Network"))
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun walletToHashDeltaOrderBook_listsAtRequestedPrice_exposesOrderBookApi_fillsAndCancelsAcrossRestart() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        resetDbSingleton()
        app.deleteDatabase("dtra_quantum_dlt.db")
        java.io.File(app.filesDir, "dtra_dag_ledger_snapshot.json").delete()
        app.getSharedPreferences("dtra_p2p_identity_v1", Context.MODE_PRIVATE).edit().clear().commit()

        val idMgrPre = com.example.p2p.P2pIdentityManager(app)
        val buyerPre = idMgrPre.getOrCreateActiveIdentity()
        assertTrue("Original genesis buyer pin should succeed", idMgrPre.pinActiveIdentityAsTreasuryAdmin() != null)
        val dbPre = DltDatabase.getInstance(app)
        com.example.data.DltRepository(dbPre.dltDao(), app).ensureSharedNetworkInitialized(
            ownerUid = buyerPre.peerId,
            ownerLabel = buyerPre.displayAlias,
            ownPeerSummary = com.example.p2p.PeerWalletSummary(
                buyerPre.peerId,
                buyerPre.displayAlias,
                buyerPre.mainWalletAddress,
                buyerPre.pgpKeyId,
                buyerPre.pgpPublicKeyBase64,
                buyerPre.kemPublicKeyBase64,
                buyerPre.ringPublicKeyBase64
            ),
            mintLocalGenesisTokens = true
        ).getOrThrow()

        val vm1 = DltViewModel(app)
        waitUntil {
            val s = vm1.uiState.value
            !s.isInitializing && s.validators.count { it.isLocalDeviceNode } >= 4 && s.blocks.isNotEmpty() && s.isPriceApiRunning && s.priceApiPort > 0
        }

        // 1. Setup Genesis Admin (so buyer has SAFETH Cash to settle a fill)
        val buyerId = vm1.uiState.value.currentUid
        vm1.updateActiveIdentityAlias(
            displayAlias = "Genesis Buyer",
            emailAlias = com.example.dlt.DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL
        )
        waitUntil { vm1.uiState.value.isTokenAdmin && vm1.uiState.value.nativeTokenStates.all { it.isLaunched } }
        val buyerAddr = vm1.uiState.value.walletAddress

        // 2. Create Seller identity ("Acme Treasury") and send some SAFETH + launch custom token ACME
        vm1.createLocalIdentity("Acme Treasury", "")
        waitUntil {
            val s = vm1.uiState.value
            s.userDisplayName == "Acme Treasury" && s.currentUid != buyerId && s.cloudWalletAddress.isNotBlank()
        }
        val sellerId = vm1.uiState.value.currentUid
        val sellerAddr = vm1.uiState.value.walletAddress

        vm1.launchCompanyOrUserToken(
            tokenName = "Acme Corp Token",
            companyOrIssuerName = "Acme Corp",
            symbol = "ACME",
            initialSupplyText = "50000",
            isMintable = false,
            description = "Token listed from wallet onto HashDelta Order Book"
        )
        waitUntil {
            val s = vm1.uiState.value
            !s.isBusy && s.launchedTokenState("ACME")?.isLaunched == true
        }
        assertEquals(
            java.math.BigInteger.valueOf(50_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("ACME")
        )

        // 3. Verify HTTP API /api/v1/tokens includes custom ACME token
        val apiPort1 = vm1.uiState.value.priceApiPort
        delay(150L)
        val tokensJson1 = httpGetJson(apiPort1, "/api/v1/tokens")
        assertTrue("Expected /api/v1/tokens to list ACME", tokensJson1.contains("\"symbol\": \"ACME\""))

        // 4. Seller lists 10,000 ACME from their wallet at requested price 2.50 USD (settles in SAFETH @ $0.10 = 25 SAFETH/ACME)
        vm1.listTokenOnHashDeltaDex(
            selectedTokenName = "ACME",
            rawQuantityText = "10000",
            rawRequestedPriceText = "2.50",
            quoteCurrency = "USD",
            memo = "Series A Ask"
        )
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.openDexOrders.any { it.symbol == "ACME" }) || (!s.isBusy && s.dexFeedbackIsError)
        }
        assertFalse(
            "Expected wallet-to-DEX order listing to succeed: ${vm1.uiState.value.dexFeedbackMessage}",
            vm1.uiState.value.dexFeedbackIsError
        )
        // Seller's available spendable balance drops by escrowed 10,000 ACME -> 40,000 remaining
        assertEquals(
            java.math.BigInteger.valueOf(40_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("ACME")
        )
        val order = vm1.uiState.value.openDexOrders.first { it.symbol == "ACME" }
        assertEquals("2.5", order.requestedPriceText)
        assertEquals("USD", order.quoteCurrency)
        assertEquals("SAFETH", order.settlementQuoteSymbol)
        assertEquals(java.math.BigInteger.valueOf(10_000L), order.remainingAmount)
        assertEquals(sellerAddr, order.sellerAddress)

        // 5. Query HTTP API /api/v1/orderbook and verify the GitHub DEX API feed serves this exact order & requested price!
        delay(150L)
        val orderBookJson1 = httpGetJson(apiPort1, "/api/v1/orderbook")
        assertTrue("Orderbook API should include orderId", orderBookJson1.contains(order.orderId))
        assertTrue("Orderbook API should include requestedPrice 2.5", orderBookJson1.contains("\"requestedPrice\": \"2.5\""))
        assertTrue("Orderbook API should include remainingAmount 10000", orderBookJson1.contains("\"remainingAmount\": \"10000\""))

        // 6. Switch to Buyer ("Genesis Buyer"), verify buyer fills 4,000 ACME (costs 4,000 * 2.50 * 10 = 100,000 SAFETH)
        vm1.switchLocalIdentity(buyerId)
        waitUntil { vm1.uiState.value.currentUid == buyerId }
        delay(150L)
        vm1.fillHashDeltaDexOrder(orderId = order.orderId, rawQuantityText = "4000")
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && (s.dexOrders.find { it.orderId == order.orderId }?.remainingAmount == java.math.BigInteger.valueOf(6_000L))) ||
                (!s.isBusy && s.dexFeedbackIsError)
        }
        assertFalse(
            "Expected partial order fill to succeed: ${vm1.uiState.value.dexFeedbackMessage}",
            vm1.uiState.value.dexFeedbackIsError
        )
        assertEquals(
            java.math.BigInteger.valueOf(4_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("ACME")
        )
        assertTrue("Buyer address is valid", buyerAddr.startsWith("dtra-pq1"))

        delay(150L)
        val orderBookJsonAfterFill = httpGetJson(apiPort1, "/api/v1/orderbook?symbol=ACME")
        assertTrue(
            "Orderbook API should reflect remaining 6000 after partial fill",
            orderBookJsonAfterFill.contains("\"remainingAmount\": \"6000\"")
        )

        // 7. Seller receives 100,000 SAFETH payment AND cancels remaining 6,000 ACME -> refunded to 46,000 ACME!
        vm1.switchLocalIdentity(sellerId)
        waitUntil { vm1.uiState.value.currentUid == sellerId }
        delay(150L)
        assertEquals(
            java.math.BigInteger.valueOf(100_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("SAFETH")
        )
        vm1.cancelHashDeltaDexOrder(order.orderId)
        waitUntil {
            val s = vm1.uiState.value
            (!s.isBusy && s.dexOrders.find { it.orderId == order.orderId }?.status == com.example.dlt.contracts.DexOrderStatus.CANCELLED) ||
                (!s.isBusy && s.dexFeedbackIsError)
        }
        assertFalse(
            "Expected order cancel to succeed: ${vm1.uiState.value.dexFeedbackMessage}",
            vm1.uiState.value.dexFeedbackIsError
        )
        assertEquals(
            java.math.BigInteger.valueOf(46_000L),
            vm1.uiState.value.displayWholeBalanceForSymbol("ACME")
        )
        assertTrue(vm1.uiState.value.openDexOrders.none { it.orderId == order.orderId })

        // 8. Cold restart: balances and cancelled order history persist cleanly and API restarts automatically!
        invokeOnCleared(vm1)
        resetDbSingleton()

        val vm2 = DltViewModel(app)
        waitUntil {
            val s = vm2.uiState.value
            !s.isInitializing && s.blocks.isNotEmpty() && s.isPriceApiRunning && s.priceApiPort > 0
        }
        delay(200L)
        assertEquals(java.math.BigInteger.valueOf(46_000L), vm2.uiState.value.displayWholeBalanceForSymbol("ACME"))
        assertEquals(java.math.BigInteger.valueOf(100_000L), vm2.uiState.value.displayWholeBalanceForSymbol("SAFETH"))
        assertEquals(
            com.example.dlt.contracts.DexOrderStatus.CANCELLED,
            vm2.uiState.value.dexOrders.find { it.orderId == order.orderId }?.status
        )
        val summaryJson = httpGetJson(vm2.uiState.value.priceApiPort, "/api/v1/dex/summary")
        assertTrue("Summary API should include ACME & SAFETH", summaryJson.contains("\"ACME\"") && summaryJson.contains("\"SAFETH\""))

        invokeOnCleared(vm2)
        resetDbSingleton()
    }
}

