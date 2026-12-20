package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.OnionProxyConfig
import com.example.p2p.P2pNetworkSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
class OrbotSocks5ProxyTest {

    private fun newMesh(): DtraP2pMeshEngine = DtraP2pMeshEngine(
        context = ApplicationProvider.getApplicationContext(),
        snapshotProvider = {
            P2pNetworkSnapshot(
                senderPeerId = "peer-test",
                senderLabel = "TestPeer"
            )
        },
        snapshotMerger = { 0 }
    )

    @Test
    fun probeAndBind_acceptsValidRfc1928Socks5Proxy() {
        val fakeSocks = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
        val port = fakeSocks.localPort
        val serverThread = thread(isDaemon = true) {
            runCatching {
                fakeSocks.accept().use { client ->
                    val inp = client.getInputStream()
                    val ver = inp.read()
                    val nMethods = inp.read()
                    val method = if (nMethods > 0) inp.read() else -1
                    if (ver == 0x05 && method == 0x00) {
                        client.getOutputStream().apply {
                            write(byteArrayOf(0x05, 0x00))
                            flush()
                        }
                    }
                }
            }
        }

        val mesh = newMesh()
        try {
            val bound = mesh.probeAndBindLocalOnionProxy(
                timeoutMs = 1_500,
                candidates = listOf(OnionProxyConfig("127.0.0.1", port, "Tor SOCKS5 (Test :$port)"))
            )
            assertNotNull("Valid SOCKS5 proxy must be bound", bound)
            assertEquals(port, bound?.port)
            assertTrue(mesh.meshStatus.value.isOnionProxyBound)
        } finally {
            mesh.shutdown()
            runCatching { fakeSocks.close() }
            serverThread.join(1_000)
        }
    }

    @Test
    fun probeAndBind_rejectsNonSocks5TcpListener() {
        val fakeHttp = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
        val port = fakeHttp.localPort
        val serverThread = thread(isDaemon = true) {
            runCatching {
                fakeHttp.accept().use { client ->
                    client.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        flush()
                    }
                }
            }
        }

        val mesh = newMesh()
        try {
            val bound = mesh.probeAndBindLocalOnionProxy(
                timeoutMs = 1_000,
                candidates = listOf(OnionProxyConfig("127.0.0.1", port, "Not SOCKS5"))
            )
            assertNull("Non-SOCKS5 listener must NOT be bound as Tor/Orbot proxy", bound)
            assertFalse(mesh.meshStatus.value.isOnionProxyBound)
        } finally {
            mesh.shutdown()
            runCatching { fakeHttp.close() }
            serverThread.join(1_000)
        }
    }

    @Test
    fun isLocalOrLanHost_bypassesProxyOnlyForLoopbackAndPrivateLan() {
        val mesh = newMesh()
        try {
            assertTrue(mesh.isLocalOrLanHost("127.0.0.1"))
            assertTrue(mesh.isLocalOrLanHost("::1"))
            assertTrue(mesh.isLocalOrLanHost("[::1]"))
            assertTrue(mesh.isLocalOrLanHost("localhost"))
            assertTrue(mesh.isLocalOrLanHost("192.168.1.42"))
            assertTrue(mesh.isLocalOrLanHost("10.0.0.8"))
            assertTrue(mesh.isLocalOrLanHost("172.16.0.5"))
            assertTrue(mesh.isLocalOrLanHost("172.31.255.1"))
            assertTrue(mesh.isLocalOrLanHost("169.254.10.20"))
            assertTrue(mesh.isLocalOrLanHost("node.local"))

            assertFalse(mesh.isLocalOrLanHost("172.32.0.1"))
            assertFalse(mesh.isLocalOrLanHost("8.8.8.8"))
            assertFalse(mesh.isLocalOrLanHost("example.com"))
            assertFalse(mesh.isLocalOrLanHost("abcdef1234567890.onion"))
            assertFalse(mesh.isLocalOrLanHost("abcdef.b32.i2p"))
        } finally {
            mesh.shutdown()
        }
    }

    @Test
    fun openOrbotPlayStore_launchesOrbotPlayStoreListingWhenNotInstalled() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        assertFalse(com.example.p2p.OrbotHelper.isOrbotInstalled(context))

        val intents = com.example.p2p.OrbotHelper.buildOrbotPlayStoreIntents()
        assertEquals(2, intents.size)
        assertEquals(
            "market://details?id=org.torproject.android",
            intents[0].dataString
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=org.torproject.android",
            intents[1].dataString
        )
        assertTrue((intents[0].flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        val launched = com.example.p2p.OrbotHelper.openOrbotPlayStore(context)
        assertTrue(launched)
        val startedIntent = org.robolectric.Shadows.shadowOf(context).nextStartedActivity
        assertNotNull("Play Store intent must be started when Orbot is missing", startedIntent)
        assertEquals("market://details?id=org.torproject.android", startedIntent.dataString)
    }
}
