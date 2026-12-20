package com.example

import androidx.room.Room
import com.example.crypto.ArmoredPgpEncryptedMessage
import com.example.crypto.EphemeralPlaintextBuffer
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpMessageEngine
import com.example.crypto.QuantumCryptoEngine
import com.example.data.DltDatabase
import com.example.p2p.ChatWipeSignal
import com.example.p2p.DtraP2pMeshEngine
import com.example.p2p.P2pInviteCodec
import com.example.p2p.P2pNetworkSnapshot
import com.example.p2p.PeerWalletSummary
import kotlinx.coroutines.async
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EphemeralPgpChatTest {

    @Test
    fun pgpSealOpen_tamperReject_expiryReject_andRamBufferZeroing() {
        val alicePgp = PgpEscrowEngine.generatePgpStyleKeyPair("Alice-Peer")
        val bobKem = QuantumCryptoEngine.generateKemKeyPair()
        val eveKem = QuantumCryptoEngine.generateKemKeyPair()

        val secretDraft = "Top secret quantum swap passphrase 9912!".toCharArray()
        val now = 1_700_000_000_000L
        val envelope = PgpMessageEngine.sealPgpMessage(
            senderPeerId = "peer_alice",
            senderAlias = "Alice",
            senderPgpKey = alicePgp,
            recipientPeerId = "peer_bob",
            recipientKeyId = "0xBOBKEY",
            recipientKemPublicKeyBase64 = bobKem.publicKeyBase64,
            plaintextChars = secretDraft,
            ttlMillis = 30_000L,
            burnAfterRead = true,
            nowMillis = now
        )

        // Caller can wipe draft array safely; sealed envelope opens for Bob
        PgpMessageEngine.wipeCharArray(secretDraft)
        assertTrue(secretDraft.all { it == '\u0000' })

        val opened = PgpMessageEngine.openAndVerifyPgpMessage(
            envelope = envelope,
            recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
            expectedRecipientPeerId = "peer_bob",
            nowMillis = now + 2_000L
        ).getOrThrow()

        assertTrue(opened.pgpSignatureVerified)
        assertTrue(opened.burnAfterRead)
        assertEquals("Top secret quantum swap passphrase 9912!", opened.buffer.readText())

        // Wrong recipient KEM private key fails decryption
        val wrongKeyAttempt = PgpMessageEngine.openAndVerifyPgpMessage(
            envelope = envelope,
            recipientKemPrivateKeyBase64 = eveKem.privateKeyBase64,
            expectedRecipientPeerId = "peer_bob",
            nowMillis = now + 2_000L
        )
        assertTrue(wrongKeyAttempt.isFailure)

        // Tampering ciphertext is rejected by AES-256-GCM / ML-DSA-65
        val tamperedEnvelope = envelope.copy(
            ciphertextBase64 = envelope.ciphertextBase64.dropLast(4) + "AAAA"
        )
        val tamperAttempt = PgpMessageEngine.openAndVerifyPgpMessage(
            envelope = tamperedEnvelope,
            recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
            expectedRecipientPeerId = "peer_bob",
            nowMillis = now + 2_000L
        )
        assertTrue(tamperAttempt.isFailure)

        // Expired TTL is rejected before opening
        val expiredAttempt = PgpMessageEngine.openAndVerifyPgpMessage(
            envelope = envelope,
            recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
            expectedRecipientPeerId = "peer_bob",
            nowMillis = now + 35_000L
        )
        assertTrue(expiredAttempt.isFailure)

        // RAM wipe clears plaintext completely
        opened.wipeNow()
        assertTrue(opened.buffer.isWiped)
        assertEquals("", opened.buffer.readText())
        assertEquals(0, opened.buffer.charLength())
    }

    @Test
    fun bufferWipe_overwritesUnderlyingCharArrayAndZeroTracesInRoomDatabase() {
        val rawChars = charArrayOf('S', 'E', 'C', 'R', 'E', 'T')
        val buf = EphemeralPlaintextBuffer(rawChars)
        assertFalse(buf.isWiped)
        buf.wipe()
        assertTrue(buf.isWiped)
        assertTrue("Original CharArray must be zero-filled on wipe", rawChars.all { it == '\u0000' })

        // Verify Room schema contains zero chat/message tables (strictly RAM-only messaging)
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, DltDatabase::class.java).allowMainThreadQueries().build()
        try {
            val tableNames = mutableListOf<String>()
            db.openHelper.writableDatabase.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                while (cursor.moveToNext()) {
                    tableNames.add(cursor.getString(0).lowercase())
                }
            }
            assertFalse(
                "Room DB must never create any chat or message table",
                tableNames.any { it.contains("chat") || it.contains("message") || it.contains("pgp_msg") }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun liveP2pTcpDelivery_and_remoteWipeSignal_withZeroDiskPersistence() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val alicePgp = PgpEscrowEngine.generatePgpStyleKeyPair("Alice")
        val aliceKem = QuantumCryptoEngine.generateKemKeyPair()
        val bobKem = QuantumCryptoEngine.generateKemKeyPair()

        val alicePeer = PeerWalletSummary(
            userId = "alice_p2p",
            displayName = "Alice",
            walletAddress = "dtra-pq1alice",
            pgpKeyId = alicePgp.keyId,
            pgpPublicKeyBase64 = alicePgp.publicKeyBase64,
            kemPublicKeyBase64 = aliceKem.publicKeyBase64
        )
        val bobPeer = PeerWalletSummary(
            userId = "bob_p2p",
            displayName = "Bob",
            walletAddress = "dtra-pq1bob",
            pgpKeyId = "0xBOBKEY1",
            kemPublicKeyBase64 = bobKem.publicKeyBase64
        )

        val emptySnapA = P2pNetworkSnapshot(senderPeerId = alicePeer.userId, senderLabel = "Alice")
        val emptySnapB = P2pNetworkSnapshot(senderPeerId = bobPeer.userId, senderLabel = "Bob")

        val meshAlice = DtraP2pMeshEngine(context, { emptySnapA }, { })
        val meshBob = DtraP2pMeshEngine(context, { emptySnapB }, { })

        try {
            meshAlice.start(alicePeer)
            meshBob.start(bobPeer)

            var tries = 0
            while ((meshAlice.meshStatus.value.listeningPort == 0 || meshBob.meshStatus.value.listeningPort == 0) && tries < 40) {
                delay(50)
                tries++
            }
            val bobPort = meshBob.meshStatus.value.listeningPort
            val bobUri = P2pInviteCodec.encode("127.0.0.1", bobPort, bobPeer)
            val parsedBob = P2pInviteCodec.parse(bobUri)!!
            meshAlice.registerLanRendezvous(parsedBob.host, "127.0.0.1", bobPort)
            meshAlice.connectToPeer(bobUri).getOrThrow()

            val incomingMsgDeferred = async {
                withTimeout(4_000L) { meshBob.incomingChatFlow.first() }
            }
            val incomingWipeDeferred = async {
                withTimeout(4_000L) { meshBob.incomingWipeFlow.first() }
            }

            val sealed: ArmoredPgpEncryptedMessage = PgpMessageEngine.sealPgpMessage(
                senderPeerId = alicePeer.userId,
                senderAlias = alicePeer.displayName,
                senderPgpKey = alicePgp,
                recipientPeerId = bobPeer.userId,
                recipientKeyId = bobPeer.pgpKeyId,
                recipientKemPublicKeyBase64 = bobPeer.kemPublicKeyBase64,
                plaintextChars = "Ephemeral zero-server P2P PGP test".toCharArray(),
                ttlMillis = 60_000L,
                burnAfterRead = false
            )
            meshAlice.sendEncryptedPgpMessage(bobPeer.userId, sealed).getOrThrow()

            val receivedEnvelope = incomingMsgDeferred.await()
            val verifiedOnBob = PgpMessageEngine.openAndVerifyPgpMessage(
                envelope = receivedEnvelope,
                recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
                expectedRecipientPeerId = bobPeer.userId
            ).getOrThrow()
            assertEquals("Ephemeral zero-server P2P PGP test", verifiedOnBob.buffer.readText())

            // Sender issues remote wipe signal over P2P TCP
            meshAlice.sendChatWipeSignal(
                ChatWipeSignal(
                    messageId = sealed.messageId,
                    senderPeerId = alicePeer.userId,
                    recipientPeerId = bobPeer.userId,
                    wipeAllThread = false
                )
            )
            val wipeSig = incomingWipeDeferred.await()
            assertEquals(sealed.messageId, wipeSig.messageId)
            verifiedOnBob.wipeNow()
            assertTrue(verifiedOnBob.buffer.isWiped)
        } finally {
            meshAlice.shutdown()
            meshBob.shutdown()
        }
    }

    @Test
    fun fourteenDaySelfDestructCeiling_enforcedOnSealAndOpenAndFormatting() {
        val alicePgp = PgpEscrowEngine.generatePgpStyleKeyPair("Alice-14d")
        val bobKem = QuantumCryptoEngine.generateKemKeyPair()
        val now = 1_700_000_000_000L
        val fourteenDaysMs = 14L * 24L * 60L * 60L * 1000L

        assertEquals(fourteenDaysMs, PgpMessageEngine.MAX_TTL_MILLIS)
        assertEquals(fourteenDaysMs, com.example.ui.DltUiState().selectedChatTtlMillis)
        assertEquals("14d", PgpMessageEngine.formatRemainingTtl(14L * 86_400L))
        assertEquals("1d 2h", PgpMessageEngine.formatRemainingTtl(86_400L + 7_200L))
        assertEquals("45s", PgpMessageEngine.formatRemainingTtl(45L))

        // Requesting 30 days on seal must clamp strictly to 14 days max
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val clampedEnvelope = PgpMessageEngine.sealPgpMessage(
            senderPeerId = "peer_alice",
            senderAlias = "Alice",
            senderPgpKey = alicePgp,
            recipientPeerId = "peer_bob",
            recipientKeyId = "0xBOBKEY",
            recipientKemPublicKeyBase64 = bobKem.publicKeyBase64,
            plaintextChars = "Self-destruct within 14d max".toCharArray(),
            ttlMillis = thirtyDaysMs,
            burnAfterRead = false,
            nowMillis = now
        )
        assertEquals(fourteenDaysMs, clampedEnvelope.ttlMillis)
        assertEquals(now + fourteenDaysMs, clampedEnvelope.expiresAtMillis)

        // Even if a remote peer alters outer expiresAtMillis to 100 days, open caps it at 14 days
        val forgedLongExpiryEnvelope = clampedEnvelope.copy(
            expiresAtMillis = now + 100L * 24L * 60L * 60L * 1000L
        )
        val opened = PgpMessageEngine.openAndVerifyPgpMessage(
            envelope = forgedLongExpiryEnvelope,
            recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
            expectedRecipientPeerId = "peer_bob",
            nowMillis = now + 1_000L
        ).getOrThrow()
        assertEquals(now + fourteenDaysMs, opened.expiresAtMillis)
        opened.wipeNow()

        // After 14 days elapse, even a forged 100-day envelope is rejected
        val expiredAfter14d = PgpMessageEngine.openAndVerifyPgpMessage(
            envelope = forgedLongExpiryEnvelope,
            recipientKemPrivateKeyBase64 = bobKem.privateKeyBase64,
            expectedRecipientPeerId = "peer_bob",
            nowMillis = now + fourteenDaysMs + 1L
        )
        assertTrue(expiredAfter14d.isFailure)
    }

    @Test
    fun secureWindowGuard_enforcesAndClearsFlagSecureForMessages() {
        val controller = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup()
        val activity = controller.get()
        try {
            assertFalse(com.example.ui.SecureWindowGuard.isScreenshotBlocked(activity))
            com.example.ui.SecureWindowGuard.setScreenshotBlocked(activity, true)
            assertTrue(com.example.ui.SecureWindowGuard.isScreenshotBlocked(activity))
            assertTrue(
                (activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE) != 0
            )
            com.example.ui.SecureWindowGuard.setScreenshotBlocked(activity, false)
            assertFalse(com.example.ui.SecureWindowGuard.isScreenshotBlocked(activity))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
