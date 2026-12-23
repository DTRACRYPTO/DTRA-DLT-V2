package com.example

import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.InviteTransportCapability
import com.example.p2p.OnionProxyConfig
import com.example.p2p.P2pInviteCodec
import com.example.p2p.P2pNetworkSnapshot
import com.example.p2p.PeerWalletSummary
import com.example.p2p.TransportPrivacyPolicy
import com.example.p2p.UnboundPrivateTransportException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.ServerSocket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransportPrivacyGateTest {

    private fun samplePeer(id: String = "peer_alice_01"): PeerWalletSummary = PeerWalletSummary(
        userId = id,
        displayName = "Alice Node",
        walletAddress = "dtra-pq1alice000000000000",
        pgpKeyId = "0xALICE1",
        pgpPublicKeyBase64 = "SIG_PUB_BASE64",
        kemPublicKeyBase64 = "KEM_PUB_BASE64",
        ringPublicKeyBase64 = "RING_PUB_BASE64",
        host = "198.51.100.42",
        port = 9444
    )

    @Test
    fun defaultStrictSovereign_blocksWanAndLanWithoutProxy_allowsLoopback() {
        val ctx = RuntimeEnvironment.getApplication()
        val mesh = DtraP2pMeshEngine(ctx, { error("unused") }, { })
        mesh.configureOnionProxy(null)

        assertEquals(TransportPrivacyPolicy.STRICT_SOVEREIGN, mesh.getTransportPolicy())
        assertTrue(mesh.isStrictTorOnlyEnabled())
        assertFalse(mesh.meshStatus.value.isClearnetLeakExposed)

        val wanError = runCatching {
            mesh.openOutboundSocket("198.51.100.10", 9001, timeoutMs = 150)
        }.exceptionOrNull()
        assertTrue("Expected UnboundPrivateTransportException for WAN", wanError is UnboundPrivateTransportException)

        val lanError = runCatching {
            mesh.openOutboundSocket("192.168.1.50", 9001, timeoutMs = 150)
        }.exceptionOrNull()
        assertTrue("Expected UnboundPrivateTransportException for LAN under STRICT_SOVEREIGN", lanError is UnboundPrivateTransportException)

        ServerSocket(0).use { srv ->
            mesh.openOutboundSocket("127.0.0.1", srv.localPort, timeoutMs = 1_000).use { sock ->
                assertTrue("On-device loopback must remain allowed", sock.isConnected)
            }
        }
    }

    @Test
    fun lanAirgapAndClearnetOverride_behaveExplicitly() {
        val ctx = RuntimeEnvironment.getApplication()
        val mesh = DtraP2pMeshEngine(ctx, { error("unused") }, { })
        mesh.configureOnionProxy(null)

        mesh.setTransportPolicy(TransportPrivacyPolicy.LAN_AIRGAP_ONLY)
        assertFalse(mesh.isStrictTorOnlyEnabled())
        assertFalse(mesh.meshStatus.value.isClearnetLeakExposed)

        val wanBlocked = runCatching {
            mesh.openOutboundSocket("203.0.113.9", 9444, timeoutMs = 150)
        }.exceptionOrNull()
        assertTrue("LAN_AIRGAP_ONLY must block public WAN sockets", wanBlocked is UnboundPrivateTransportException)

        mesh.setTransportPolicy(TransportPrivacyPolicy.PERMISSIVE_CLEARNET_OVERRIDE)
        assertTrue("Unproxied clear-net override must flag IP leak exposure", mesh.meshStatus.value.isClearnetLeakExposed)

        // Binding a proxy clears the exposed warning flag
        mesh.configureOnionProxy(OnionProxyConfig("127.0.0.1", 9050, "Tor SOCKS5 (Orbot :9050)"))
        assertFalse(mesh.meshStatus.value.isClearnetLeakExposed)
    }

    @Test
    fun gatedInvite_refusesBareOnionWithoutProxy_andUnlocksWhenBound() {
        val peer = samplePeer()

        val unbound = P2pInviteCodec.encodeGated(
            localIp = "192.168.1.12",
            port = 9444,
            peer = peer,
            isOnionProxyBound = false
        )
        assertEquals(InviteTransportCapability.UNBOUND_TOR_REFUSED, unbound.capability)
        assertFalse(unbound.isVerifiedTor)
        assertEquals("", unbound.verifiedUri)
        assertNotNull(unbound.warningMessage)

        assertTrue(unbound.airgapKeyUri.contains("transport=airgap"))
        assertFalse("Air-gap URI must not promise .onion", unbound.airgapKeyUri.contains(".onion"))
        assertFalse("Air-gap URI must not leak LAN IP", unbound.airgapKeyUri.contains("192.168.1.12"))

        assertTrue(unbound.lanInviteUri.contains("transport=lan_local"))
        assertTrue(unbound.lanInviteUri.contains("warn=local_ip"))

        val bound = P2pInviteCodec.encodeGated(
            localIp = "192.168.1.12",
            port = 9444,
            peer = peer,
            isOnionProxyBound = true
        )
        assertEquals(InviteTransportCapability.TOR_V3_VERIFIED, bound.capability)
        assertTrue(bound.isVerifiedTor)
        assertTrue(bound.verifiedUri.contains(".onion:9444"))
        assertTrue(bound.verifiedUri.contains("transport=tor_v3"))
        assertTrue(bound.verifiedUri.contains("status=verified"))
        assertFalse("Verified Tor URI must not leak LAN IP", bound.verifiedUri.contains("192.168.1.12"))

        val parsedAirgap = P2pInviteCodec.parse(unbound.airgapKeyUri)
        assertNotNull(parsedAirgap)
        assertEquals(InviteTransportCapability.AIRGAP_KEY_ONLY, parsedAirgap!!.transportCapability)
        assertEquals("KEM_PUB_BASE64", parsedAirgap.peer.kemPublicKeyBase64)

        val parsedTor = P2pInviteCodec.parse(bound.verifiedUri)
        assertNotNull(parsedTor)
        assertEquals(InviteTransportCapability.TOR_V3_VERIFIED, parsedTor!!.transportCapability)
        assertEquals("verified", parsedTor.transportStatus)
    }

    @Test
    fun connectToPeer_handlesAirgapOffline_andRejectsTorInviteWhenUnbound() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val mesh = DtraP2pMeshEngine(ctx, { error("unused") }, { })
        mesh.configureOnionProxy(null)
        val peer = samplePeer("peer_bob_02")

        val airgapUri = P2pInviteCodec.encodeAirgapKeyInvite(peer)
        val imported = mesh.connectToPeer(airgapUri).getOrThrow()
        assertEquals("peer_bob_02", imported.userId)
        assertFalse(imported.isDirectTcpConnected)
        assertEquals("KEM_PUB_BASE64", imported.kemPublicKeyBase64)

        val torUri = P2pInviteCodec.encode("198.51.100.42", 9444, samplePeer("peer_carol_03"))
        val torRes = mesh.connectToPeer(torUri)
        assertTrue(torRes.isFailure)
        assertTrue(torRes.exceptionOrNull() is UnboundPrivateTransportException)
    }

    @Test
    fun broadcastSnapshot_failsClosedForWanPeerWhenUnproxied() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val mesh = DtraP2pMeshEngine(ctx, { error("unused") }, { })
        mesh.configureOnionProxy(null)
        mesh.setTransportPolicy(TransportPrivacyPolicy.STRICT_SOVEREIGN)

        // Inject a public WAN peer directly via clear-net invite parse while temporarily overriding
        val wanPeer = samplePeer("peer_wan_99")
        val wanUri = "dtra-peer://198.51.100.99:9444?peer=${wanPeer.userId}&name=WAN"
        // Confirm broadcast check blocks non-loopback peers by registering via internal peer table via reflection
        val peerMapField = DtraP2pMeshEngine::class.java.getDeclaredField("peerMap")
        peerMapField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val peerMap = peerMapField.get(mesh) as MutableMap<String, PeerWalletSummary>
        peerMap[wanPeer.userId] = wanPeer

        val snap = P2pNetworkSnapshot(
            senderPeerId = "local_self",
            senderLabel = "Local",
            exportedAtMillis = 1L
        )
        val res = mesh.broadcastSnapshotWithDandelion(snap)
        assertTrue("Broadcast to WAN peer must fail closed without proxy", res.isFailure)
        assertTrue(res.exceptionOrNull() is UnboundPrivateTransportException)
        assertEquals("HALTED — NO PROXY", mesh.meshStatus.value.dandelionMode)
        assertFalse(wanUri.isBlank())
    }
}
