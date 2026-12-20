package com.example

import com.example.ui.components.QrCodeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrCodeUtilsTest {

    @Test
    fun permanentAddress_qrRoundTrip_succeeds() {
        val address = "dtra-pq1a2b3c4d5e6f708192"
        val bitmap = QrCodeUtils.generateQrBitmap(address, sizePx = 256)
        assertNotNull("Expected non-null QR bitmap", bitmap)
        val decoded = QrCodeUtils.decodeQrFromBitmap(bitmap!!)
        assertEquals(address, decoded)
        assertEquals(address, QrCodeUtils.extractDtraAddress(decoded!!))
    }

    @Test
    fun peerInviteUri_qrRoundTrip_succeeds() {
        val invite = "dtra-peer://abcdef1234567890.onion:9444?rdv=deadbeef"
        val bitmap = QrCodeUtils.generateQrBitmap(invite, sizePx = 320)
        assertNotNull("Expected non-null peer invite QR bitmap", bitmap)
        val decoded = QrCodeUtils.decodeQrFromBitmap(bitmap!!)
        assertEquals(invite, decoded)
        assertEquals(invite, QrCodeUtils.extractPeerInviteOrEndpoint(decoded!!))
    }

    @Test
    fun extractDtraAddress_handlesUriDelimitedAndRejectsInvalid() {
        assertEquals(
            "dtra-pq1alpha8842f19a",
            QrCodeUtils.extractDtraAddress("Send to dtra-pq1alpha8842f19a please")
        )
        assertEquals(
            "dtra-pq1buyer7739a40c",
            QrCodeUtils.extractDtraAddress("dtra://pay?address=dtra-pq1buyer7739a40c&amount=5")
        )
        assertNull(QrCodeUtils.extractDtraAddress("https://evil.example/phish"))
        assertNull(QrCodeUtils.extractDtraAddress("dtra-pq1"))
        assertNull(QrCodeUtils.extractDtraAddress("   "))
    }

    @Test
    fun extractPeerInviteOrEndpoint_validatesFormatAndPortBounds() {
        assertEquals(
            "192.168.1.42:9444",
            QrCodeUtils.extractPeerInviteOrEndpoint(" 192.168.1.42:9444 ")
        )
        assertEquals(
            "dtra-peer://node1.onion:8333?rdv=abc",
            QrCodeUtils.extractPeerInviteOrEndpoint("dtra-peer://node1.onion:8333?rdv=abc")
        )
        assertNull(QrCodeUtils.extractPeerInviteOrEndpoint("192.168.1.42:70000"))
        assertNull(QrCodeUtils.extractPeerInviteOrEndpoint("192.168.1.42:0"))
        assertNull(QrCodeUtils.extractPeerInviteOrEndpoint("not-an-endpoint"))
    }
}
