package com.example

import androidx.room.Room
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.data.DltRepository
import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.P2pInviteCodec
import com.example.p2p.P2pNetworkSnapshot
import com.example.p2p.PeerWalletSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P2pMeshTest {

    @Test
    fun inviteCodec_and_loopbackTcpHandshakeAndSnapshotSync() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val dbA = Room.inMemoryDatabaseBuilder(context, DltDatabase::class.java).allowMainThreadQueries().build()
        val dbB = Room.inMemoryDatabaseBuilder(context, DltDatabase::class.java).allowMainThreadQueries().build()
        val repoA = DltRepository(dbA.dltDao(), context)
        val repoB = DltRepository(dbB.dltDao(), context)

        val kemA = QuantumCryptoEngine.generateKemKeyPair()
        val kemB = QuantumCryptoEngine.generateKemKeyPair()
        val peerA = PeerWalletSummary(
            userId = "peer_alpha_001",
            displayName = "AlphaNode",
            walletAddress = "dtra-pq1alpha000001",
            pgpKeyId = "0xALPHA001",
            kemPublicKeyBase64 = kemA.publicKeyBase64
        )
        val peerB = PeerWalletSummary(
            userId = "peer_beta_002",
            displayName = "BetaNode",
            walletAddress = "dtra-pq1beta0000002",
            pgpKeyId = "0xBETA0002",
            kemPublicKeyBase64 = kemB.publicKeyBase64
        )

        repoA.ensureSharedNetworkInitialized(peerA.userId, peerA.displayName, peerA)
        repoB.ensureSharedNetworkInitialized(peerB.userId, peerB.displayName, peerB)

        val meshA = DtraP2pMeshEngine(
            context = context,
            snapshotProvider = { repoA.exportP2pSnapshot(peerA.userId, peerA.displayName) },
            snapshotMerger = { snap -> repoA.mergeRemoteP2pSnapshot(snap, peerA.userId) }
        )
        val meshB = DtraP2pMeshEngine(
            context = context,
            snapshotProvider = { repoB.exportP2pSnapshot(peerB.userId, peerB.displayName) },
            snapshotMerger = { snap -> repoB.mergeRemoteP2pSnapshot(snap, peerB.userId) }
        )

        try {
            meshA.start(peerA)
            meshB.start(peerB)

            // Wait for ephemeral ServerSockets to bind
            var waited = 0
            while ((meshA.meshStatus.value.listeningPort == 0 || meshB.meshStatus.value.listeningPort == 0) && waited < 40) {
                delay(50)
                waited++
            }
            val portB = meshB.meshStatus.value.listeningPort
            assertTrue("Mesh B should bind listening TCP port", portB > 0)

            val inviteUri = P2pInviteCodec.encode("127.0.0.1", portB, peerB)
            assertTrue("Invite URI must NOT leak raw IP", !inviteUri.contains("127.0.0.1"))
            val parsed = P2pInviteCodec.parse(inviteUri)
            assertNotNull(parsed)
            assertTrue("Invite host must be .onion rendezvous", parsed!!.host.endsWith(".onion"))
            assertTrue(parsed.isRendezvousTransport)
            assertEquals(portB, parsed.port)
            assertEquals(peerB.userId, parsed.peer.userId)

            meshA.registerLanRendezvous(parsed.host, "127.0.0.1", portB)
            val connected = meshA.connectToPeer(inviteUri).getOrThrow()
            assertEquals(peerB.userId, connected.userId)
            repoA.upsertPeerWallet(connected)

            // Mint custom contract on A and broadcast via P2P to B
            val validatorsA = repoA.validatorsFlow.first().filter { it.ownerUid == peerA.userId }
            assertTrue(validatorsA.isNotEmpty())
            repoA.deployCustomSmartContract(
                contractName = "DtraMeshSyncV1",
                contractAddress = "0.0.DTRA_SC_SYN",
                purpose = "Verify zero-server P2P block gossip",
                signerNodeId = validatorsA.first().id
            ).getOrThrow()

            val snapA: P2pNetworkSnapshot = repoA.exportP2pSnapshot(peerA.userId, peerA.displayName)
            meshA.broadcastSnapshotWithDandelion(snapA).getOrThrow()

            // Await asynchronous TCP relay & Room merge on Peer B
            val blocksOnB = kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                repoB.blocksFlow.first { list ->
                    list.any { blk -> blk.records.any { it.payload.contains("DtraMeshSyncV1") } }
                }
            }
            assertTrue(
                "Peer B must receive DtraMeshSyncV1 block over loopback TCP without Firestore",
                blocksOnB != null
            )
        } finally {
            meshA.shutdown()
            meshB.shutdown()
            dbA.close()
            dbB.close()
        }
    }
}
