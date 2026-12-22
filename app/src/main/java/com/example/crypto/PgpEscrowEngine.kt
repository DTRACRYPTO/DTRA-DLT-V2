package com.example.crypto

import android.util.Base64
import org.bouncycastle.pqc.crypto.mldsa.MLDSAKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAKeyPairGenerator
import org.bouncycastle.pqc.crypto.mldsa.MLDSAParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAPublicKeyParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSASigner
import java.security.SecureRandom

data class PgpStyleKeyPair(
    val keyId: String,
    val userLabel: String,
    val fingerprintSha3: String,
    val publicKeyBase64: String,
    val privateKeyBase64: String,
    val armoredPublicKey: String
)

object PgpEscrowEngine {

    private val random = SecureRandom()

    fun generatePgpStyleKeyPair(userLabel: String, seedBytes: ByteArray? = null): PgpStyleKeyPair {
        val rng = if (seedBytes != null) QuantumCryptoEngine.deterministicSecureRandom(seedBytes) else random
        val gen = MLDSAKeyPairGenerator()
        gen.init(MLDSAKeyGenerationParameters(rng, MLDSAParameters.ml_dsa_65))
        val pair = gen.generateKeyPair()
        val pub = (pair.public as MLDSAPublicKeyParameters).encoded
        val priv = (pair.private as MLDSAPrivateKeyParameters).encoded
        val pubB64 = Base64.encodeToString(pub, Base64.NO_WRAP)
        val privB64 = Base64.encodeToString(priv, Base64.NO_WRAP)
        val fp = QuantumCryptoEngine.sha3_256Hex(pub)
        val keyId = "0x${fp.takeLast(16).uppercase()}"

        val chunkedBody = pubB64.take(256).chunked(64).joinToString("\n")
        val armored = buildString {
            appendLine("-----BEGIN DTRA PGP PUBLIC KEY BLOCK-----")
            appendLine("Version: DTRA-PQC-PGP v3 (ML-DSA-65 + SHA3-256)")
            appendLine("User-ID: $userLabel")
            appendLine("Key-ID: $keyId")
            appendLine("Fingerprint: ${fp.take(32).uppercase()}")
            appendLine()
            appendLine(chunkedBody)
            appendLine("=PQ65")
            append("-----END DTRA PGP PUBLIC KEY BLOCK-----")
        }

        return PgpStyleKeyPair(
            keyId = keyId,
            userLabel = userLabel,
            fingerprintSha3 = fp,
            publicKeyBase64 = pubB64,
            privateKeyBase64 = privB64,
            armoredPublicKey = armored
        )
    }

    fun generateHtlcSecretPair(): Pair<String, String> {
        val secretBytes = ByteArray(16).also { random.nextBytes(it) }
        val preimage = secretBytes.joinToString("") { "%02x".format(it) }
        val hashLock = QuantumCryptoEngine.sha3_256Hex(preimage)
        return preimage to hashLock
    }

    fun signEscrowApproval(
        buyerKey: PgpStyleKeyPair,
        escrowId: String,
        itemTitle: String,
        amountSafethFormatted: String,
        htlcPreimage: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val clearStatement = "ESCROW_ID=$escrowId|ITEM=$itemTitle|RELEASE=$amountSafethFormatted|HTLC_PREIMAGE=$htlcPreimage|TS=$timestampMillis"
        val privBytes = Base64.decode(buyerKey.privateKeyBase64, Base64.NO_WRAP)
        val privKey = MLDSAPrivateKeyParameters(MLDSAParameters.ml_dsa_65, privBytes)
        val signer = MLDSASigner()
        signer.init(true, privKey)
        val msgBytes = clearStatement.toByteArray(Charsets.UTF_8)
        signer.update(msgBytes, 0, msgBytes.size)
        val sigB64 = Base64.encodeToString(signer.generateSignature(), Base64.NO_WRAP)

        return buildString {
            appendLine("-----BEGIN DTRA PGP SIGNED MESSAGE-----")
            appendLine("Hash: SHA3-256")
            appendLine("Signer-Key-ID: ${buyerKey.keyId}")
            appendLine()
            appendLine(clearStatement)
            appendLine("-----BEGIN DTRA PGP SIGNATURE-----")
            appendLine(sigB64)
            append("-----END DTRA PGP SIGNATURE-----")
        }
    }

    fun verifyEscrowApproval(
        buyerPublicKeyBase64: String,
        armoredMessage: String,
        expectedEscrowId: String,
        expectedHashLockSha3: String
    ): Pair<Boolean, String> {
        return try {
            val lines = armoredMessage.replace("\r\n", "\n").split("\n")
            val sigStartIdx = lines.indexOfFirst { it.trim() == "-----BEGIN DTRA PGP SIGNATURE-----" }
            val sigEndIdx = lines.indexOfFirst { it.trim() == "-----END DTRA PGP SIGNATURE-----" }
            if (sigStartIdx < 0 || sigEndIdx <= sigStartIdx + 1) {
                return false to "Malformed PGP signature block"
            }

            val statementLine = lines.subList(0, sigStartIdx)
                .lastOrNull { it.trim().startsWith("ESCROW_ID=") }?.trim()
                ?: return false to "Missing ESCROW_ID statement in PGP block"

            if (!statementLine.contains("ESCROW_ID=$expectedEscrowId|")) {
                return false to "Escrow ID mismatch in signed PGP statement"
            }

            val preimageMatch = Regex("HTLC_PREIMAGE=([a-fA-F0-9]+)").find(statementLine)
                ?: return false to "Missing HTLC preimage in PGP approval"
            val preimage = preimageMatch.groupValues[1]
            val computedLock = QuantumCryptoEngine.sha3_256Hex(preimage)
            if (computedLock != expectedHashLockSha3) {
                return false to "Bitcoin-style HTLC hashlock verification failed"
            }

            val sigB64 = lines.subList(sigStartIdx + 1, sigEndIdx).joinToString("").trim()
            val pubBytes = Base64.decode(buyerPublicKeyBase64, Base64.NO_WRAP)
            val sigBytes = Base64.decode(sigB64, Base64.NO_WRAP)
            val pubKey = MLDSAPublicKeyParameters(MLDSAParameters.ml_dsa_65, pubBytes)
            val verifier = MLDSASigner()
            verifier.init(false, pubKey)
            val msgBytes = statementLine.toByteArray(Charsets.UTF_8)
            verifier.update(msgBytes, 0, msgBytes.size)

            if (verifier.verifySignature(sigBytes)) {
                true to "PGP-style ML-DSA-65 signature + HTLC hashlock verified"
            } else {
                false to "Invalid PGP-style ML-DSA-65 buyer signature"
            }
        } catch (e: Exception) {
            false to (e.message ?: "PGP verification error")
        }
    }
}
