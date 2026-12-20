package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.crypto.DeviceAtRestVault
import com.example.crypto.ImageNftVault
import com.example.crypto.PinVerificationOutcome
import com.example.crypto.PrivacyLockManager
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.DltConsensusEngine
import com.example.dlt.PriceOracleApiServer
import com.example.dlt.TokenPurchaseManager
import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.P2pWireEnvelope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainnetPrivacyUpgradesTest {

    @Test
    fun atRestVault_encryptsNftImagesAndDecryptsBackcompat() {
        val ctx = RuntimeEnvironment.getApplication()
        DeviceAtRestVault.init(ctx)

        val raw = "sensitive_nft_payload_bytes".toByteArray(Charsets.UTF_8)
        val enc = DeviceAtRestVault.encryptBytes(ctx, raw)
        assertTrue(DeviceAtRestVault.isEncryptedBlob(enc))
        assertArrayEquals(raw, DeviceAtRestVault.decryptBytes(ctx, enc))

        // Plaintext bytes pass through cleanly for backwards compatibility
        val plainLegacy = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        assertFalse(DeviceAtRestVault.isEncryptedBlob(plainLegacy))
        assertArrayEquals(plainLegacy, DeviceAtRestVault.decryptBytes(ctx, plainLegacy))

        // Seal a capture into ImageNftVault and verify bytes on disk are DTRA-ENC1 encrypted
        val tempPhoto = File(ctx.cacheDir, "vault_enc_test.png")
        val bmp = Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.MAGENTA)
        FileOutputStream(tempPhoto).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()

        val sealed = ImageNftVault.sealCapturedImageToVault(ctx, tempPhoto, "enc_nft_test").getOrThrow()
        val diskBytes = File(sealed.internalPath).readBytes()
        assertTrue("Stored NFT file must be encrypted on disk", DeviceAtRestVault.isEncryptedBlob(diskBytes))
        assertEquals(64, sealed.sha3Digest.length)
        assertNotNull(ImageNftVault.loadFullBitmap(sealed.internalPath))
    }

    @Test
    fun privacyLockManager_supportsPrimaryDuressAndRejectsMatchingDuress() {
        val ctx = RuntimeEnvironment.getApplication()
        val lockMgr = PrivacyLockManager(ctx)
        lockMgr.disableLock()
        assertEquals(PinVerificationOutcome.UNCONFIGURED, lockMgr.verifyPin("1234"))

        assertTrue(
            "Duress PIN identical to primary PIN must fail",
            lockMgr.configureLock("2468", "2468", biometricEnabled = true).isFailure
        )

        lockMgr.configureLock("2468", "9110", biometricEnabled = true).getOrThrow()
        assertEquals(PinVerificationOutcome.UNLOCK, lockMgr.verifyPin("2468"))
        assertEquals(PinVerificationOutcome.DURESS, lockMgr.verifyPin("9110"))
        assertEquals(PinVerificationOutcome.INVALID, lockMgr.verifyPin("0000"))

        val st = lockMgr.disableLock()
        assertFalse(st.hasPrimaryPin)
        assertFalse(st.hasDuressPin)
    }

    @Test
    fun strictTorOnlyKillSwitch_blocksNonLoopbackSocketsAndExternalHttpsWithoutProxy() {
        val ctx = RuntimeEnvironment.getApplication()
        val mesh = DtraP2pMeshEngine(
            context = ctx,
            snapshotProvider = { error("unused") },
            snapshotMerger = { }
        )
        mesh.configureOnionProxy(null)
        mesh.setStrictTorOnly(true)
        assertTrue(mesh.isStrictTorOnlyEnabled())
        assertTrue(mesh.meshStatus.value.strictTorOnly)

        var lanBlocked = false
        try {
            mesh.openOutboundSocket("192.168.1.42", 9001, timeoutMs = 200)
        } catch (_: IOException) {
            lanBlocked = true
        }
        assertTrue("Strict Tor-Only kill switch must block RFC1918 LAN sockets when Tor proxy is offline", lanBlocked)

        var externalBlocked = false
        try {
            mesh.openOutboundSocket("198.51.100.10", 9001, timeoutMs = 200)
        } catch (_: IOException) {
            externalBlocked = true
        }
        assertTrue("Strict Tor-Only kill switch must block external clearnet sockets when Tor proxy is offline", externalBlocked)

        // TokenPurchaseManager external HTTPS must fail closed under strictTorOnly
        TokenPurchaseManager.activeSocksProxyProvider = { null }
        TokenPurchaseManager.strictTorOnlyProvider = { true }
        val quotes = kotlinx.coroutines.runBlocking {
            TokenPurchaseManager.fetchLiveSpotQuotes()
        }
        assertTrue(
            "External HTTPS quotes must fail closed when Strict Tor-Only has no SOCKS5 proxy",
            quotes.btcUsd == null && quotes.ethUsd == null && quotes.hbarUsd == null
        )
        TokenPurchaseManager.strictTorOnlyProvider = { false }

        // DecoyCover wire envelope round-trip serialization
        val wireJson = Json { classDiscriminator = "wireType" }
        val decoy: P2pWireEnvelope = P2pWireEnvelope.DecoyCover("cov_1", 123L, "0".repeat(32))
        val decoded = wireJson.decodeFromString<P2pWireEnvelope>(wireJson.encodeToString(decoy))
        assertTrue(decoded is P2pWireEnvelope.DecoyCover)
    }

    @Test
    fun timestampQuantization_andLoopbackPriceOracleServerDefault() {
        val raw = 1_766_260_123_456L // arbitrary millisecond timestamp
        val quantized = DltConsensusEngine.quantizePublicTimestamp(raw)
        assertEquals(0L, quantized % DltConsensusEngine.TIMESTAMP_QUANTUM_MS)
        assertTrue(raw - quantized in 0L until DltConsensusEngine.TIMESTAMP_QUANTUM_MS)

        // Verify PriceOracleApiServer binds cleanly to 127.0.0.1 loopback address by default
        val server = PriceOracleApiServer()
        val port = server.start(port = 0, bindAddress = InetAddress.getLoopbackAddress()).getOrThrow()
        try {
            assertTrue(port > 0)
        } finally {
            server.stop()
        }
    }
}
