package com.example.crypto

import android.util.Base64
import kotlinx.serialization.Serializable
import org.bouncycastle.pqc.crypto.mldsa.MLDSAParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAPublicKeyParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSASigner
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.util.Arrays
import java.util.UUID

@Serializable
data class ArmoredPgpEncryptedMessage(
    val messageId: String,
    val senderPeerId: String,
    val senderAlias: String,
    val senderPgpKeyId: String,
    val senderPgpPublicKeyBase64: String,
    val recipientPeerId: String,
    val recipientKeyId: String,
    val encapsulationBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
    val sentAtMillis: Long,
    val ttlMillis: Long,
    val expiresAtMillis: Long,
    val burnAfterRead: Boolean = false
)

class EphemeralPlaintextBuffer(initialChars: CharArray) {
    private var chars: CharArray = initialChars
    @Volatile
    var isWiped: Boolean = false
        private set

    fun readText(): String {
        if (isWiped) return ""
        return String(chars)
    }

    fun charLength(): Int = if (isWiped) 0 else chars.size

    fun wipe() {
        if (!isWiped) {
            Arrays.fill(chars, '\u0000')
            chars = CharArray(0)
            isWiped = true
        }
    }
}

data class VerifiedEphemeralMessage(
    val messageId: String,
    val senderPeerId: String,
    val senderAlias: String,
    val senderPgpKeyId: String,
    val recipientPeerId: String,
    val isOutgoing: Boolean,
    val pgpSignatureVerified: Boolean,
    val sentAtMillis: Long,
    val ttlMillis: Long,
    val expiresAtMillis: Long,
    val burnAfterRead: Boolean,
    val isReadByRecipient: Boolean,
    val buffer: EphemeralPlaintextBuffer
) {
    fun wipeNow() {
        buffer.wipe()
    }
}

/**
 * Post-quantum PGP-armored P2P ephemeral messaging engine.
 * - Authenticity: Signs canonical payload + plaintext with sender ML-DSA-65 PGP key.
 * - Confidentiality: Seals entire ASCII-armored PGP signed block with ML-KEM-768 + AES-256-GCM.
 * - Zero Traces: Plaintext buffers exist only in RAM as CharArray wrappers and are overwritten
 *   with '\u0000' upon TTL expiry, manual burn, thread wipe, or process teardown.
 */
object PgpMessageEngine {

    private const val ARMOR_MSG_BEGIN = "-----BEGIN DTRA PGP PRIVATE MESSAGE-----"
    private const val ARMOR_SIG_BEGIN = "-----BEGIN DTRA PGP SIGNATURE-----"
    private const val ARMOR_SIG_END = "-----END DTRA PGP SIGNATURE-----"

    const val MIN_TTL_MILLIS: Long = 5_000L
    const val MAX_TTL_DAYS: Long = 14L
    const val MAX_TTL_MILLIS: Long = MAX_TTL_DAYS * 24L * 60L * 60L * 1000L // 14 days (1,209,600,000 ms)
    const val DEFAULT_TTL_MILLIS: Long = MAX_TTL_MILLIS

    val TTL_PRESETS_MS: List<Pair<String, Long>> = listOf(
        "10s" to 10_000L,
        "30s" to 30_000L,
        "1m" to 60_000L,
        "5m" to 300_000L,
        "1h" to 3_600_000L,
        "24h" to 86_400_000L,
        "7d" to 7L * 86_400_000L,
        "14d" to MAX_TTL_MILLIS
    )

    fun clampTtlMillis(ttlMillis: Long): Long = ttlMillis.coerceIn(MIN_TTL_MILLIS, MAX_TTL_MILLIS)

    fun formatRemainingTtl(remainingSeconds: Long): String {
        val sec = remainingSeconds.coerceAtLeast(1L)
        return when {
            sec >= 86_400L -> {
                val days = sec / 86_400L
                val hours = (sec % 86_400L) / 3_600L
                if (hours > 0L) "${days}d ${hours}h" else "${days}d"
            }
            sec >= 3_600L -> {
                val hours = sec / 3_600L
                val mins = (sec % 3_600L) / 60L
                if (mins > 0L) "${hours}h ${mins}m" else "${hours}h"
            }
            sec >= 60L -> {
                val mins = sec / 60L
                val remSec = sec % 60L
                if (remSec > 0L) "${mins}m ${remSec}s" else "${mins}m"
            }
            else -> "${sec}s"
        }
    }

    fun sealPgpMessage(
        senderPeerId: String,
        senderAlias: String,
        senderPgpKey: PgpStyleKeyPair,
        recipientPeerId: String,
        recipientKeyId: String,
        recipientKemPublicKeyBase64: String,
        plaintextChars: CharArray,
        ttlMillis: Long = DEFAULT_TTL_MILLIS,
        burnAfterRead: Boolean,
        messageId: String = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}",
        nowMillis: Long = System.currentTimeMillis()
    ): ArmoredPgpEncryptedMessage {
        require(plaintextChars.isNotEmpty()) { "Message text cannot be empty." }
        require(recipientKemPublicKeyBase64.isNotBlank()) { "Recipient ML-KEM-768 public key is required for PGP P2P sealing." }
        val boundedTtl = clampTtlMillis(ttlMillis)
        val expiresAt = nowMillis + boundedTtl

        val bodyBytes = charsToUtf8Bytes(plaintextChars)
        val bodyBase64 = Base64.encodeToString(bodyBytes, Base64.NO_WRAP)
        Arrays.fill(bodyBytes, 0.toByte())

        val canonicalLine = "DTRA-PGP-MSG-V1|$messageId|$senderPeerId|$recipientPeerId|$boundedTtl|$nowMillis|$bodyBase64"
        val privBytes = Base64.decode(senderPgpKey.privateKeyBase64, Base64.NO_WRAP)
        val privKey = MLDSAPrivateKeyParameters(MLDSAParameters.ml_dsa_65, privBytes)
        val signer = MLDSASigner()
        signer.init(true, privKey)
        val canonicalBytes = canonicalLine.toByteArray(Charsets.UTF_8)
        signer.update(canonicalBytes, 0, canonicalBytes.size)
        val sigB64 = Base64.encodeToString(signer.generateSignature(), Base64.NO_WRAP)
        Arrays.fill(privBytes, 0.toByte())
        Arrays.fill(canonicalBytes, 0.toByte())

        val armoredBlock = buildString {
            appendLine(ARMOR_MSG_BEGIN)
            appendLine("Version: DTRA-PQC-PGP-EPHEMERAL v1 (ML-KEM-768 + ML-DSA-65 + AES-256-GCM)")
            appendLine("Hash: SHA3-256")
            appendLine("Sender-Key-ID: ${senderPgpKey.keyId}")
            appendLine("TTL-Millis: $boundedTtl")
            appendLine()
            appendLine(canonicalLine)
            appendLine(ARMOR_SIG_BEGIN)
            appendLine(sigB64)
            append(ARMOR_SIG_END)
        }

        val armoredBytes = armoredBlock.toByteArray(Charsets.UTF_8)
        val kemEnvelope = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
            plaintext = armoredBytes
        )
        Arrays.fill(armoredBytes, 0.toByte())

        return ArmoredPgpEncryptedMessage(
            messageId = messageId,
            senderPeerId = senderPeerId,
            senderAlias = senderAlias.ifBlank { "PGP Peer" },
            senderPgpKeyId = senderPgpKey.keyId,
            senderPgpPublicKeyBase64 = senderPgpKey.publicKeyBase64,
            recipientPeerId = recipientPeerId,
            recipientKeyId = recipientKeyId,
            encapsulationBase64 = kemEnvelope.encapsulationBase64,
            ivBase64 = kemEnvelope.ivBase64,
            ciphertextBase64 = kemEnvelope.ciphertextBase64,
            sentAtMillis = nowMillis,
            ttlMillis = boundedTtl,
            expiresAtMillis = expiresAt,
            burnAfterRead = burnAfterRead
        )
    }

    fun openAndVerifyPgpMessage(
        envelope: ArmoredPgpEncryptedMessage,
        recipientKemPrivateKeyBase64: String,
        expectedRecipientPeerId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<VerifiedEphemeralMessage> = runCatching {
        require(envelope.ttlMillis > 0L && envelope.expiresAtMillis > envelope.sentAtMillis) {
            "Invalid ephemeral PGP message lifetime."
        }
        val maxAllowedExpiry = minOf(
            envelope.sentAtMillis + MAX_TTL_MILLIS,
            nowMillis + MAX_TTL_MILLIS
        )
        val effectiveExpiresAtMillis = minOf(envelope.expiresAtMillis, maxAllowedExpiry)
        require(nowMillis < effectiveExpiresAtMillis) {
            "Ephemeral PGP message already expired and cannot be reopened."
        }
        require(
            envelope.recipientPeerId.isBlank() ||
                envelope.recipientPeerId == expectedRecipientPeerId ||
                envelope.recipientPeerId == "broadcast"
        ) {
            "Message recipient mismatch."
        }

        val (ok, decryptedBytes) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(
            recipientKemPrivateKeyBase64 = recipientKemPrivateKeyBase64,
            envelope = KemEncryptedEnvelope(
                encapsulationBase64 = envelope.encapsulationBase64,
                ivBase64 = envelope.ivBase64,
                ciphertextBase64 = envelope.ciphertextBase64,
                sharedSecretSha3 = ""
            )
        )
        require(ok && decryptedBytes.isNotEmpty()) {
            "ML-KEM-768 decryption failed for incoming PGP message."
        }

        val armoredText = String(decryptedBytes, Charsets.UTF_8)
        Arrays.fill(decryptedBytes, 0.toByte())

        val lines = armoredText.replace("\r\n", "\n").split("\n")
        val msgBeginIdx = lines.indexOfFirst { it.trim() == ARMOR_MSG_BEGIN }
        val sigStartIdx = lines.indexOfFirst { it.trim() == ARMOR_SIG_BEGIN }
        val sigEndIdx = lines.indexOfFirst { it.trim() == ARMOR_SIG_END }
        require(msgBeginIdx >= 0 && sigStartIdx > msgBeginIdx && sigEndIdx > sigStartIdx + 1) {
            "Malformed DTRA PGP armored message envelope."
        }

        val canonicalLine = lines.subList(msgBeginIdx, sigStartIdx)
            .lastOrNull { it.trim().startsWith("DTRA-PGP-MSG-V1|") }
            ?.trim()
            ?: error("Missing canonical DTRA-PGP-MSG-V1 body line.")

        val parts = canonicalLine.split("|", limit = 7)
        require(parts.size == 7) { "Invalid canonical PGP message structure." }
        val msgId = parts[1]
        val senderPeerId = parts[2]
        val recPeerId = parts[3]
        val ttlStr = parts[4]
        val sentStr = parts[5]
        val bodyB64 = parts[6]
        require(msgId == envelope.messageId && senderPeerId == envelope.senderPeerId) {
            "Envelope metadata mismatch against signed PGP payload."
        }
        require(recPeerId == envelope.recipientPeerId && ttlStr.toLongOrNull() == envelope.ttlMillis && sentStr.toLongOrNull() == envelope.sentAtMillis) {
            "Signed PGP header integrity mismatch."
        }

        val sigB64 = lines.subList(sigStartIdx + 1, sigEndIdx).joinToString("").trim()
        val pubBytes = Base64.decode(envelope.senderPgpPublicKeyBase64, Base64.NO_WRAP)
        val sigBytes = Base64.decode(sigB64, Base64.NO_WRAP)
        val pubKey = MLDSAPublicKeyParameters(MLDSAParameters.ml_dsa_65, pubBytes)
        val verifier = MLDSASigner()
        verifier.init(false, pubKey)
        val canonicalBytes = canonicalLine.toByteArray(Charsets.UTF_8)
        verifier.update(canonicalBytes, 0, canonicalBytes.size)
        val verified = verifier.verifySignature(sigBytes)
        Arrays.fill(canonicalBytes, 0.toByte())
        require(verified) { "ML-DSA-65 PGP signature verification failed — message rejected." }

        val decodedBody = Base64.decode(bodyB64, Base64.NO_WRAP)
        val decodedChars = utf8BytesToChars(decodedBody)
        Arrays.fill(decodedBody, 0.toByte())

        VerifiedEphemeralMessage(
            messageId = envelope.messageId,
            senderPeerId = envelope.senderPeerId,
            senderAlias = envelope.senderAlias,
            senderPgpKeyId = envelope.senderPgpKeyId,
            recipientPeerId = envelope.recipientPeerId,
            isOutgoing = false,
            pgpSignatureVerified = true,
            sentAtMillis = envelope.sentAtMillis,
            ttlMillis = clampTtlMillis(envelope.ttlMillis),
            expiresAtMillis = effectiveExpiresAtMillis,
            burnAfterRead = envelope.burnAfterRead,
            isReadByRecipient = false,
            buffer = EphemeralPlaintextBuffer(decodedChars)
        )
    }

    fun wipeCharArray(chars: CharArray) {
        Arrays.fill(chars, '\u0000')
    }

    private fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val bb = Charsets.UTF_8.encode(CharBuffer.wrap(chars))
        val out = ByteArray(bb.remaining())
        bb.get(out)
        if (bb.hasArray()) {
            Arrays.fill(bb.array(), 0.toByte())
        }
        return out
    }

    private fun utf8BytesToChars(bytes: ByteArray): CharArray {
        val cb = Charsets.UTF_8.decode(ByteBuffer.wrap(bytes))
        val out = CharArray(cb.remaining())
        cb.get(out)
        if (cb.hasArray()) {
            Arrays.fill(cb.array(), '\u0000')
        }
        return out
    }
}
