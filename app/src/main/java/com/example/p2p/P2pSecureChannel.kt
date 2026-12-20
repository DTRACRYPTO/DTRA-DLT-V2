package com.example.p2p

import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bouncycastle.pqc.crypto.mlkem.MLKEMExtractor
import org.bouncycastle.pqc.crypto.mlkem.MLKEMGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyPairGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPublicKeyParameters
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.nio.ByteBuffer
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sovereign identity signing credentials used for mutual post-quantum P2P session authentication.
 */
data class LocalChannelIdentity(
    val peerId: String,
    val sigAlgorithm: PqcSignatureAlgorithm,
    val sigPublicKeyBase64: String,
    val sigPrivateKeyBase64: String
)

/**
 * Mutually authenticated, post-quantum forward-secret encrypted transport channel (`DTRA-P2P-PQCHAN-V1`).
 *
 * Handshake (3 messages, strictly before any ledger/chat payload leaves the socket):
 *  1. Client -> Server (`ClientHello`): ephemeral ML-KEM-768 public key, client nonce, client peerId,
 *     client ML-DSA identity public key & algorithm.
 *  2. Server -> Client (`ServerHello`): ML-KEM-768 encapsulation against client's ephemeral key,
 *     server nonce, server peerId, server ML-DSA identity public key & algorithm, and server's
 *     ML-DSA signature over the SHA3-256 handshake transcript hash.
 *  3. Client -> Server (`ClientAuth`): client's ML-DSA signature over the SHA3-256 handshake transcript
 *     hash bound to both nonces, both peer IDs, both signing keys, and the KEM encapsulation.
 *
 * Data frames:
 *  - Separate directional AES-256-GCM keys derived via SHAKE-256 from `ML-KEM secret || transcriptHash || dir`.
 *  - Deterministic 96-bit GCM nonces derived from direction prefix + strict monotonic 64-bit sequence counter.
 *  - Full AAD binding (`DTRA-P2P-PQCHAN-V1|dir|seq`) so replayed, reordered, truncated, or tampered frames
 *    are immediately rejected with `SecurityException`.
 */
object P2pSecureChannel {

    const val PROTOCOL_VERSION = "DTRA-P2P-PQCHAN-V1"
    const val MAX_FRAME_CHARS = 8 * 1024 * 1024 // 8 MiB hard frame ceiling against OOM DoS

    private val random = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    data class ClientHello(
        val version: String = PROTOCOL_VERSION,
        val peerId: String,
        val sigAlgo: String,
        val sigPubKeyBase64: String,
        val ephemeralKemPubBase64: String,
        val clientNonceBase64: String
    )

    @Serializable
    data class ServerHello(
        val version: String = PROTOCOL_VERSION,
        val peerId: String,
        val sigAlgo: String,
        val sigPubKeyBase64: String,
        val kemEncapsulationBase64: String,
        val serverNonceBase64: String,
        val transcriptSigBase64: String
    )

    @Serializable
    data class ClientAuth(
        val version: String = PROTOCOL_VERSION,
        val transcriptSigBase64: String
    )

    @Serializable
    data class EncryptedFrame(
        val seq: Long,
        val ciphertextBase64: String
    )

    data class PeerAuthInfo(
        val peerId: String,
        val sigAlgorithm: PqcSignatureAlgorithm,
        val sigPublicKeyBase64: String,
        val sigPubKeySha3: String
    )

    class AuthenticatedSession(
        private val reader: BufferedReader,
        private val writer: BufferedWriter,
        private val txKey: SecretKeySpec,
        private val rxKey: SecretKeySpec,
        private val txDir: String,
        private val rxDir: String,
        val remotePeer: PeerAuthInfo
    ) {
        private var txSeq: Long = 0L
        private var rxSeq: Long = 0L

        @Synchronized
        fun sendJson(plaintext: String) {
            val seq = txSeq++
            val iv = buildNonce(txDir, seq)
            val aad = buildAad(txDir, seq)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, txKey, GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val frame = EncryptedFrame(
                seq = seq,
                ciphertextBase64 = Base64.encodeToString(ct, Base64.NO_WRAP or Base64.NO_PADDING)
            )
            writer.write(json.encodeToString(frame))
            writer.newLine()
            writer.flush()
        }

        @Synchronized
        fun receiveJson(): String? {
            val line = readBoundedLine(reader) ?: return null
            val frame = runCatching { json.decodeFromString<EncryptedFrame>(line) }
                .getOrElse { throw SecurityException("Malformed encrypted P2P frame") }
            val expectedSeq = rxSeq
            if (frame.seq != expectedSeq) {
                throw SecurityException("Out-of-order or replayed P2P frame (expected seq=$expectedSeq, got ${frame.seq})")
            }
            val ct = runCatching { Base64.decode(frame.ciphertextBase64, Base64.NO_WRAP) }
                .getOrElse { throw SecurityException("Invalid base64 ciphertext in P2P frame") }
            val iv = buildNonce(rxDir, expectedSeq)
            val aad = buildAad(rxDir, expectedSeq)
            val plainBytes = try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, rxKey, GCMParameterSpec(128, iv))
                cipher.updateAAD(aad)
                cipher.doFinal(ct)
            } catch (e: Exception) {
                throw SecurityException("AES-256-GCM authentication failed on P2P frame seq=$expectedSeq", e)
            }
            rxSeq = expectedSeq + 1L
            return String(plainBytes, Charsets.UTF_8)
        }
    }

    /**
     * Initiates a mutually authenticated ML-KEM-768 + ML-DSA session as the TCP client.
     */
    fun performClientHandshake(
        socket: Socket,
        localIdentity: LocalChannelIdentity,
        expectedPeerId: String? = null
    ): AuthenticatedSession {
        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
        val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

        // 1. Generate single-use ephemeral ML-KEM-768 keypair for forward secrecy
        val kemGen = MLKEMKeyPairGenerator()
        kemGen.init(MLKEMKeyGenerationParameters(random, MLKEMParameters.ml_kem_768))
        val ephPair = kemGen.generateKeyPair()
        val ephPub = (ephPair.public as MLKEMPublicKeyParameters).encoded
        val ephPriv = ephPair.private as MLKEMPrivateKeyParameters
        val clientNonce = ByteArray(32).also { random.nextBytes(it) }

        val cHello = ClientHello(
            peerId = localIdentity.peerId,
            sigAlgo = localIdentity.sigAlgorithm.name,
            sigPubKeyBase64 = localIdentity.sigPublicKeyBase64,
            ephemeralKemPubBase64 = Base64.encodeToString(ephPub, Base64.NO_WRAP),
            clientNonceBase64 = Base64.encodeToString(clientNonce, Base64.NO_WRAP)
        )
        writer.write(json.encodeToString(cHello))
        writer.newLine()
        writer.flush()

        // 2. Receive and cryptographically verify ServerHello
        val serverLine = readBoundedLine(reader)
            ?: throw IOException("Peer closed connection during PQ handshake")
        val sHello = runCatching { json.decodeFromString<ServerHello>(serverLine) }
            .getOrElse { throw SecurityException("Invalid ServerHello frame during PQ handshake") }
        if (sHello.version != PROTOCOL_VERSION) {
            throw SecurityException("Unsupported P2P channel protocol: ${sHello.version}")
        }
        if (sHello.peerId.isBlank() || sHello.sigPubKeyBase64.isBlank()) {
            throw SecurityException("ServerHello missing peer identity or signing key")
        }
        if (!expectedPeerId.isNullOrBlank() && sHello.peerId != expectedPeerId) {
            throw SecurityException("Server peerId mismatch (expected $expectedPeerId, got ${sHello.peerId})")
        }
        val serverAlgo = parseAlgorithm(sHello.sigAlgo)

        val transcriptHash = computeTranscriptHash(
            clientPeerId = cHello.peerId,
            clientAlgo = cHello.sigAlgo,
            clientSigPub = cHello.sigPubKeyBase64,
            ephKemPub = cHello.ephemeralKemPubBase64,
            clientNonce = cHello.clientNonceBase64,
            serverPeerId = sHello.peerId,
            serverAlgo = sHello.sigAlgo,
            serverSigPub = sHello.sigPubKeyBase64,
            kemEncap = sHello.kemEncapsulationBase64,
            serverNonce = sHello.serverNonceBase64
        )
        val serverTranscriptMsg = buildRoleMessage("SERVER", transcriptHash)
        if (!QuantumCryptoEngine.verify(serverAlgo, sHello.sigPubKeyBase64, serverTranscriptMsg, sHello.transcriptSigBase64)) {
            throw SecurityException("Server ML-DSA transcript signature verification failed")
        }

        // Decapsulate shared secret from ephemeral ML-KEM-768 private key
        val sharedSecret = try {
            val encapBytes = Base64.decode(sHello.kemEncapsulationBase64, Base64.NO_WRAP)
            MLKEMExtractor(ephPriv).extractSecret(encapBytes)
        } catch (e: Exception) {
            throw SecurityException("ML-KEM-768 decapsulation failed during PQ handshake", e)
        }

        // 3. Sign transcript as Client and transmit ClientAuth
        val clientTranscriptMsg = buildRoleMessage("CLIENT", transcriptHash)
        val clientSig = QuantumCryptoEngine.sign(
            algorithm = localIdentity.sigAlgorithm,
            privateKeyBase64 = localIdentity.sigPrivateKeyBase64,
            message = clientTranscriptMsg
        )
        writer.write(json.encodeToString(ClientAuth(transcriptSigBase64 = clientSig)))
        writer.newLine()
        writer.flush()

        val c2sKey = deriveDirectionKey(sharedSecret, transcriptHash, "C2S")
        val s2cKey = deriveDirectionKey(sharedSecret, transcriptHash, "S2C")
        sharedSecret.fill(0)

        return AuthenticatedSession(
            reader = reader,
            writer = writer,
            txKey = c2sKey,
            rxKey = s2cKey,
            txDir = "C2S",
            rxDir = "S2C",
            remotePeer = PeerAuthInfo(
                peerId = sHello.peerId,
                sigAlgorithm = serverAlgo,
                sigPublicKeyBase64 = sHello.sigPubKeyBase64,
                sigPubKeySha3 = QuantumCryptoEngine.sha3_256Hex(sHello.sigPubKeyBase64)
            )
        )
    }

    /**
     * Accepts a mutually authenticated ML-KEM-768 + ML-DSA session as the TCP server.
     */
    fun performServerHandshake(
        socket: Socket,
        localIdentity: LocalChannelIdentity
    ): AuthenticatedSession {
        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
        val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

        // 1. Read ClientHello
        val clientLine = readBoundedLine(reader)
            ?: throw IOException("Client closed connection before PQ handshake")
        val cHello = runCatching { json.decodeFromString<ClientHello>(clientLine) }
            .getOrElse { throw SecurityException("Plaintext or malformed frame rejected: PQ handshake required") }
        if (cHello.version != PROTOCOL_VERSION) {
            throw SecurityException("Unsupported P2P channel protocol: ${cHello.version}")
        }
        if (cHello.peerId.isBlank() || cHello.sigPubKeyBase64.isBlank()) {
            throw SecurityException("ClientHello missing peer identity or signing key")
        }
        val clientAlgo = parseAlgorithm(cHello.sigAlgo)

        // 2. Encapsulate fresh secret against client's ephemeral ML-KEM-768 public key
        val (sharedSecret, encapBytes) = try {
            val ephPubBytes = Base64.decode(cHello.ephemeralKemPubBase64, Base64.NO_WRAP)
            val ephPubKey = MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, ephPubBytes)
            val res = MLKEMGenerator(random).generateEncapsulated(ephPubKey)
            res.secret to res.encapsulation
        } catch (e: Exception) {
            throw SecurityException("Invalid ephemeral ML-KEM-768 key in ClientHello", e)
        }
        val serverNonce = ByteArray(32).also { random.nextBytes(it) }
        val encapB64 = Base64.encodeToString(encapBytes, Base64.NO_WRAP)
        val serverNonceB64 = Base64.encodeToString(serverNonce, Base64.NO_WRAP)

        val transcriptHash = computeTranscriptHash(
            clientPeerId = cHello.peerId,
            clientAlgo = cHello.sigAlgo,
            clientSigPub = cHello.sigPubKeyBase64,
            ephKemPub = cHello.ephemeralKemPubBase64,
            clientNonce = cHello.clientNonceBase64,
            serverPeerId = localIdentity.peerId,
            serverAlgo = localIdentity.sigAlgorithm.name,
            serverSigPub = localIdentity.sigPublicKeyBase64,
            kemEncap = encapB64,
            serverNonce = serverNonceB64
        )
        val serverSig = QuantumCryptoEngine.sign(
            algorithm = localIdentity.sigAlgorithm,
            privateKeyBase64 = localIdentity.sigPrivateKeyBase64,
            message = buildRoleMessage("SERVER", transcriptHash)
        )
        val sHello = ServerHello(
            peerId = localIdentity.peerId,
            sigAlgo = localIdentity.sigAlgorithm.name,
            sigPubKeyBase64 = localIdentity.sigPublicKeyBase64,
            kemEncapsulationBase64 = encapB64,
            serverNonceBase64 = serverNonceB64,
            transcriptSigBase64 = serverSig
        )
        writer.write(json.encodeToString(sHello))
        writer.newLine()
        writer.flush()

        // 3. Receive and verify ClientAuth signature
        val authLine = readBoundedLine(reader)
            ?: throw IOException("Client closed connection before ClientAuth")
        val cAuth = runCatching { json.decodeFromString<ClientAuth>(authLine) }
            .getOrElse { throw SecurityException("Malformed ClientAuth frame during PQ handshake") }
        if (cAuth.version != PROTOCOL_VERSION) {
            throw SecurityException("Mismatched ClientAuth protocol version")
        }
        val clientTranscriptMsg = buildRoleMessage("CLIENT", transcriptHash)
        if (!QuantumCryptoEngine.verify(clientAlgo, cHello.sigPubKeyBase64, clientTranscriptMsg, cAuth.transcriptSigBase64)) {
            sharedSecret.fill(0)
            throw SecurityException("Client ML-DSA transcript signature verification failed")
        }

        val c2sKey = deriveDirectionKey(sharedSecret, transcriptHash, "C2S")
        val s2cKey = deriveDirectionKey(sharedSecret, transcriptHash, "S2C")
        sharedSecret.fill(0)

        return AuthenticatedSession(
            reader = reader,
            writer = writer,
            txKey = s2cKey,
            rxKey = c2sKey,
            txDir = "S2C",
            rxDir = "C2S",
            remotePeer = PeerAuthInfo(
                peerId = cHello.peerId,
                sigAlgorithm = clientAlgo,
                sigPublicKeyBase64 = cHello.sigPubKeyBase64,
                sigPubKeySha3 = QuantumCryptoEngine.sha3_256Hex(cHello.sigPubKeyBase64)
            )
        )
    }

    /** Generates a fallback ephemeral ML-DSA-65 identity (used only if caller has not injected persisted keys yet). */
    fun generateEphemeralIdentity(peerId: String): LocalChannelIdentity {
        val kp = QuantumCryptoEngine.generateSignatureKeyPair(PqcSignatureAlgorithm.ML_DSA_65)
        return LocalChannelIdentity(
            peerId = peerId.ifBlank { "peer_${kp.fingerprintSha3.take(12)}" },
            sigAlgorithm = PqcSignatureAlgorithm.ML_DSA_65,
            sigPublicKeyBase64 = kp.publicKeyBase64,
            sigPrivateKeyBase64 = kp.privateKeyBase64
        )
    }

    private fun parseAlgorithm(raw: String): PqcSignatureAlgorithm =
        runCatching { PqcSignatureAlgorithm.valueOf(raw.trim().uppercase()) }
            .getOrElse { throw SecurityException("Unsupported PQC signature algorithm in handshake: $raw") }

    private fun computeTranscriptHash(
        clientPeerId: String,
        clientAlgo: String,
        clientSigPub: String,
        ephKemPub: String,
        clientNonce: String,
        serverPeerId: String,
        serverAlgo: String,
        serverSigPub: String,
        kemEncap: String,
        serverNonce: String
    ): ByteArray {
        val canonical = listOf(
            PROTOCOL_VERSION,
            clientPeerId,
            clientAlgo,
            clientSigPub,
            ephKemPub,
            clientNonce,
            serverPeerId,
            serverAlgo,
            serverSigPub,
            kemEncap,
            serverNonce
        ).joinToString("|")
        return QuantumCryptoEngine.sha3_256Bytes(canonical.toByteArray(Charsets.UTF_8))
    }

    private fun buildRoleMessage(role: String, transcriptHash: ByteArray): ByteArray {
        val prefix = "$PROTOCOL_VERSION|ROLE=$role|".toByteArray(Charsets.UTF_8)
        return prefix + transcriptHash
    }

    private fun deriveDirectionKey(sharedSecret: ByteArray, transcriptHash: ByteArray, dir: String): SecretKeySpec {
        val input = "$PROTOCOL_VERSION|KEY|$dir|".toByteArray(Charsets.UTF_8) + sharedSecret + transcriptHash
        val keyBytes = QuantumCryptoEngine.shake256Bytes(input, 32)
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun buildNonce(dir: String, seq: Long): ByteArray {
        val buf = ByteBuffer.allocate(12)
        val tag = if (dir == "C2S") 0x43_32_53_01 else 0x53_32_43_02
        buf.putInt(tag)
        buf.putLong(seq)
        return buf.array()
    }

    private fun buildAad(dir: String, seq: Long): ByteArray =
        "$PROTOCOL_VERSION|$dir|$seq".toByteArray(Charsets.UTF_8)

    private fun readBoundedLine(reader: BufferedReader): String? {
        val sb = StringBuilder()
        while (true) {
            val ch = reader.read()
            if (ch == -1) {
                return if (sb.isEmpty()) null else sb.toString().trim()
            }
            if (ch == '\n'.code) {
                return sb.toString().trim()
            }
            if (ch != '\r'.code) {
                sb.append(ch.toChar())
                if (sb.length > MAX_FRAME_CHARS) {
                    throw SecurityException("Incoming P2P frame exceeded maximum allowed size ($MAX_FRAME_CHARS chars)")
                }
            }
        }
    }
}
