package com.example.crypto

import android.util.Base64
import org.bouncycastle.crypto.digests.SHA3Digest
import org.bouncycastle.crypto.digests.SHAKEDigest
import org.bouncycastle.pqc.crypto.mldsa.MLDSAKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAKeyPairGenerator
import org.bouncycastle.pqc.crypto.mldsa.MLDSAParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSAPublicKeyParameters
import org.bouncycastle.pqc.crypto.mldsa.MLDSASigner
import org.bouncycastle.pqc.crypto.mlkem.MLKEMExtractor
import org.bouncycastle.pqc.crypto.mlkem.MLKEMGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyPairGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPublicKeyParameters
import org.bouncycastle.pqc.crypto.slhdsa.SLHDSAKeyGenerationParameters
import org.bouncycastle.pqc.crypto.slhdsa.SLHDSAKeyPairGenerator
import org.bouncycastle.pqc.crypto.slhdsa.SLHDSAParameters
import org.bouncycastle.pqc.crypto.slhdsa.SLHDSAPrivateKeyParameters
import org.bouncycastle.pqc.crypto.slhdsa.SLHDSAPublicKeyParameters
import org.bouncycastle.pqc.crypto.slhdsa.SLHDSASigner
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class PqcSignatureAlgorithm(
    val displayName: String,
    val standardId: String,
    val securityLevel: String
) {
    ML_DSA_65("ML-DSA-65", "NIST FIPS 204", "Category 3 (192-bit PQ)"),
    ML_DSA_87("ML-DSA-87", "NIST FIPS 204", "Category 5 (256-bit PQ)"),
    SLH_DSA_128F("SLH-DSA-128f", "NIST FIPS 205", "Category 1 (Hash-Based)")
}

data class PqcKeyPairData(
    val algorithm: PqcSignatureAlgorithm,
    val publicKeyBase64: String,
    val privateKeyBase64: String,
    val fingerprintSha3: String
)

data class KemKeyPairData(
    val publicKeyBase64: String,
    val privateKeyBase64: String,
    val fingerprintSha3: String
)

data class KemEncryptedEnvelope(
    val encapsulationBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
    val sharedSecretSha3: String
)

data class BenchmarkResult(
    val algorithmName: String,
    val standard: String,
    val isQuantumResistant: Boolean,
    val publicKeyBytes: Int,
    val signatureOrCiphertextBytes: Int,
    val keygenMs: Double,
    val signOrEncapMs: Double,
    val verifyOrDecapMs: Double
)

object QuantumCryptoEngine {

    private val random = SecureRandom()

    fun sha3_256Bytes(input: ByteArray): ByteArray {
        val digest = SHA3Digest(256)
        digest.update(input, 0, input.size)
        val out = ByteArray(digest.digestSize)
        digest.doFinal(out, 0)
        return out
    }

    fun sha3_256Hex(input: ByteArray): String = sha3_256Bytes(input).toHexString()

    fun sha3_256Hex(text: String): String = sha3_256Hex(text.toByteArray(Charsets.UTF_8))

    fun shake256Bytes(input: ByteArray, outputLengthBytes: Int): ByteArray {
        val shake = SHAKEDigest(256)
        shake.update(input, 0, input.size)
        val out = ByteArray(outputLengthBytes)
        shake.doFinal(out, 0, outputLengthBytes)
        return out
    }

    fun deterministicSecureRandom(seedBytes: ByteArray): SecureRandom {
        return object : SecureRandom() {
            private var counter: Long = 0L
            private var buffer: ByteArray = ByteArray(0)
            private var offset: Int = 0

            private fun refill() {
                val shake = SHAKEDigest(256)
                shake.update(seedBytes, 0, seedBytes.size)
                val ctr = ByteArray(8)
                var v = counter++
                for (i in 7 downTo 0) {
                    ctr[i] = (v and 0xFFL).toByte()
                    v = v ushr 8
                }
                shake.update(ctr, 0, ctr.size)
                buffer = ByteArray(256)
                shake.doFinal(buffer, 0, buffer.size)
                offset = 0
            }

            override fun nextBytes(bytes: ByteArray) {
                var written = 0
                while (written < bytes.size) {
                    if (offset >= buffer.size) refill()
                    val toCopy = minOf(bytes.size - written, buffer.size - offset)
                    System.arraycopy(buffer, offset, bytes, written, toCopy)
                    offset += toCopy
                    written += toCopy
                }
            }

            override fun generateSeed(numBytes: Int): ByteArray {
                val out = ByteArray(numBytes)
                nextBytes(out)
                return out
            }
        }
    }

    fun generateSignatureKeyPair(
        algorithm: PqcSignatureAlgorithm,
        seedBytes: ByteArray? = null
    ): PqcKeyPairData {
        val rng: SecureRandom = if (seedBytes != null) deterministicSecureRandom(seedBytes) else random
        return when (algorithm) {
            PqcSignatureAlgorithm.ML_DSA_65, PqcSignatureAlgorithm.ML_DSA_87 -> {
                val params = if (algorithm == PqcSignatureAlgorithm.ML_DSA_65) {
                    MLDSAParameters.ml_dsa_65
                } else {
                    MLDSAParameters.ml_dsa_87
                }
                val generator = MLDSAKeyPairGenerator()
                generator.init(MLDSAKeyGenerationParameters(rng, params))
                val pair = generator.generateKeyPair()
                val pub = (pair.public as MLDSAPublicKeyParameters).encoded
                val priv = (pair.private as MLDSAPrivateKeyParameters).encoded
                PqcKeyPairData(
                    algorithm = algorithm,
                    publicKeyBase64 = encodeBase64(pub),
                    privateKeyBase64 = encodeBase64(priv),
                    fingerprintSha3 = sha3_256Hex(pub).take(24)
                )
            }
            PqcSignatureAlgorithm.SLH_DSA_128F -> {
                val generator = SLHDSAKeyPairGenerator()
                generator.init(SLHDSAKeyGenerationParameters(rng, SLHDSAParameters.sha2_128f))
                val pair = generator.generateKeyPair()
                val pub = (pair.public as SLHDSAPublicKeyParameters).encoded
                val priv = (pair.private as SLHDSAPrivateKeyParameters).encoded
                PqcKeyPairData(
                    algorithm = algorithm,
                    publicKeyBase64 = encodeBase64(pub),
                    privateKeyBase64 = encodeBase64(priv),
                    fingerprintSha3 = sha3_256Hex(pub).take(24)
                )
            }
        }
    }

    fun sign(
        algorithm: PqcSignatureAlgorithm,
        privateKeyBase64: String,
        message: ByteArray
    ): String {
        val privBytes = decodeBase64(privateKeyBase64)
        val sigBytes = when (algorithm) {
            PqcSignatureAlgorithm.ML_DSA_65, PqcSignatureAlgorithm.ML_DSA_87 -> {
                val params = if (algorithm == PqcSignatureAlgorithm.ML_DSA_65) {
                    MLDSAParameters.ml_dsa_65
                } else {
                    MLDSAParameters.ml_dsa_87
                }
                val privKey = MLDSAPrivateKeyParameters(params, privBytes)
                val signer = MLDSASigner()
                signer.init(true, privKey)
                signer.update(message, 0, message.size)
                signer.generateSignature()
            }
            PqcSignatureAlgorithm.SLH_DSA_128F -> {
                val privKey = SLHDSAPrivateKeyParameters(SLHDSAParameters.sha2_128f, privBytes)
                val signer = SLHDSASigner()
                signer.init(true, privKey)
                signer.generateSignature(message)
            }
        }
        return encodeBase64(sigBytes)
    }

    fun verify(
        algorithm: PqcSignatureAlgorithm,
        publicKeyBase64: String,
        message: ByteArray,
        signatureBase64: String
    ): Boolean {
        return try {
            val pubBytes = decodeBase64(publicKeyBase64)
            val sigBytes = decodeBase64(signatureBase64)
            when (algorithm) {
                PqcSignatureAlgorithm.ML_DSA_65, PqcSignatureAlgorithm.ML_DSA_87 -> {
                    val params = if (algorithm == PqcSignatureAlgorithm.ML_DSA_65) {
                        MLDSAParameters.ml_dsa_65
                    } else {
                        MLDSAParameters.ml_dsa_87
                    }
                    val pubKey = MLDSAPublicKeyParameters(params, pubBytes)
                    val verifier = MLDSASigner()
                    verifier.init(false, pubKey)
                    verifier.update(message, 0, message.size)
                    verifier.verifySignature(sigBytes)
                }
                PqcSignatureAlgorithm.SLH_DSA_128F -> {
                    val pubKey = SLHDSAPublicKeyParameters(SLHDSAParameters.sha2_128f, pubBytes)
                    val verifier = SLHDSASigner()
                    verifier.init(false, pubKey)
                    verifier.verifySignature(message, sigBytes)
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    fun generateKemKeyPair(seedBytes: ByteArray? = null): KemKeyPairData {
        val rng: SecureRandom = if (seedBytes != null) deterministicSecureRandom(seedBytes) else random
        val generator = MLKEMKeyPairGenerator()
        generator.init(MLKEMKeyGenerationParameters(rng, MLKEMParameters.ml_kem_768))
        val pair = generator.generateKeyPair()
        val pub = (pair.public as MLKEMPublicKeyParameters).encoded
        val priv = (pair.private as MLKEMPrivateKeyParameters).encoded
        return KemKeyPairData(
            publicKeyBase64 = encodeBase64(pub),
            privateKeyBase64 = encodeBase64(priv),
            fingerprintSha3 = sha3_256Hex(pub).take(24)
        )
    }

    fun kemEncapsulateAndEncrypt(
        recipientKemPublicKeyBase64: String,
        plaintext: ByteArray
    ): KemEncryptedEnvelope {
        val pubBytes = decodeBase64(recipientKemPublicKeyBase64)
        val pubKey = MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, pubBytes)
        val kemGen = MLKEMGenerator(random)
        val secretWithEncap = kemGen.generateEncapsulated(pubKey)
        val sharedSecret = secretWithEncap.secret
        val encapsulation = secretWithEncap.encapsulation

        val aesKey = shake256Bytes(sharedSecret, 32)
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext)

        return KemEncryptedEnvelope(
            encapsulationBase64 = encodeBase64(encapsulation),
            ivBase64 = encodeBase64(iv),
            ciphertextBase64 = encodeBase64(ciphertext),
            sharedSecretSha3 = sha3_256Hex(sharedSecret).take(24)
        )
    }

    fun kemDecapsulateAndDecrypt(
        recipientKemPrivateKeyBase64: String,
        envelope: KemEncryptedEnvelope
    ): Pair<Boolean, ByteArray> {
        return try {
            val privBytes = decodeBase64(recipientKemPrivateKeyBase64)
            val privKey = MLKEMPrivateKeyParameters(MLKEMParameters.ml_kem_768, privBytes)
            val extractor = MLKEMExtractor(privKey)
            val sharedSecret = extractor.extractSecret(decodeBase64(envelope.encapsulationBase64))
            val aesKey = shake256Bytes(sharedSecret, 32)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(aesKey, "AES"),
                GCMParameterSpec(128, decodeBase64(envelope.ivBase64))
            )
            val plaintext = cipher.doFinal(decodeBase64(envelope.ciphertextBase64))
            true to plaintext
        } catch (_: Exception) {
            false to ByteArray(0)
        }
    }

    fun runDeviceBenchmarks(): List<BenchmarkResult> {
        val samplePayload = "DTRA-DLT::POST_QUANTUM_BENCHMARK::SHA3_256_ROOT".toByteArray(Charsets.UTF_8)
        val results = mutableListOf<BenchmarkResult>()

        // Classical baseline: ECDSA P-256 (vulnerable to Shor's algorithm)
        run {
            val t0 = System.nanoTime()
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(ECGenParameterSpec("secp256r1"), random)
            val kp = kpg.generateKeyPair()
            val t1 = System.nanoTime()

            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initSign(kp.private, random)
            sig.update(samplePayload)
            val sigBytes = sig.sign()
            val t2 = System.nanoTime()

            sig.initVerify(kp.public)
            sig.update(samplePayload)
            sig.verify(sigBytes)
            val t3 = System.nanoTime()

            results += BenchmarkResult(
                algorithmName = "ECDSA P-256 (Legacy)",
                standard = "FIPS 186-4 (Broken by Shor)",
                isQuantumResistant = false,
                publicKeyBytes = kp.public.encoded.size,
                signatureOrCiphertextBytes = sigBytes.size,
                keygenMs = (t1 - t0) / 1_000_000.0,
                signOrEncapMs = (t2 - t1) / 1_000_000.0,
                verifyOrDecapMs = (t3 - t2) / 1_000_000.0
            )
        }

        // ML-DSA-44, ML-DSA-65, ML-DSA-87
        listOf(
            Triple("ML-DSA-44", MLDSAParameters.ml_dsa_44, "NIST FIPS 204 (Cat 2)"),
            Triple("ML-DSA-65", MLDSAParameters.ml_dsa_65, "NIST FIPS 204 (Cat 3)"),
            Triple("ML-DSA-87", MLDSAParameters.ml_dsa_87, "NIST FIPS 204 (Cat 5)")
        ).forEach { (name, params, std) ->
            val t0 = System.nanoTime()
            val kpg = MLDSAKeyPairGenerator()
            kpg.init(MLDSAKeyGenerationParameters(random, params))
            val kp = kpg.generateKeyPair()
            val t1 = System.nanoTime()

            val signer = MLDSASigner()
            signer.init(true, kp.private as MLDSAPrivateKeyParameters)
            signer.update(samplePayload, 0, samplePayload.size)
            val sigBytes = signer.generateSignature()
            val t2 = System.nanoTime()

            val verifier = MLDSASigner()
            verifier.init(false, kp.public as MLDSAPublicKeyParameters)
            verifier.update(samplePayload, 0, samplePayload.size)
            verifier.verifySignature(sigBytes)
            val t3 = System.nanoTime()

            results += BenchmarkResult(
                algorithmName = name,
                standard = std,
                isQuantumResistant = true,
                publicKeyBytes = (kp.public as MLDSAPublicKeyParameters).encoded.size,
                signatureOrCiphertextBytes = sigBytes.size,
                keygenMs = (t1 - t0) / 1_000_000.0,
                signOrEncapMs = (t2 - t1) / 1_000_000.0,
                verifyOrDecapMs = (t3 - t2) / 1_000_000.0
            )
        }

        // ML-KEM-768
        run {
            val t0 = System.nanoTime()
            val kpg = MLKEMKeyPairGenerator()
            kpg.init(MLKEMKeyGenerationParameters(random, MLKEMParameters.ml_kem_768))
            val kp = kpg.generateKeyPair()
            val t1 = System.nanoTime()

            val encap = MLKEMGenerator(random).generateEncapsulated(kp.public as MLKEMPublicKeyParameters)
            val t2 = System.nanoTime()

            MLKEMExtractor(kp.private as MLKEMPrivateKeyParameters).extractSecret(encap.encapsulation)
            val t3 = System.nanoTime()

            results += BenchmarkResult(
                algorithmName = "ML-KEM-768",
                standard = "NIST FIPS 203 (Cat 3 KEM)",
                isQuantumResistant = true,
                publicKeyBytes = (kp.public as MLKEMPublicKeyParameters).encoded.size,
                signatureOrCiphertextBytes = encap.encapsulation.size,
                keygenMs = (t1 - t0) / 1_000_000.0,
                signOrEncapMs = (t2 - t1) / 1_000_000.0,
                verifyOrDecapMs = (t3 - t2) / 1_000_000.0
            )
        }

        // SLH-DSA-SHA2-128f
        run {
            val t0 = System.nanoTime()
            val kpg = SLHDSAKeyPairGenerator()
            kpg.init(SLHDSAKeyGenerationParameters(random, SLHDSAParameters.sha2_128f))
            val kp = kpg.generateKeyPair()
            val t1 = System.nanoTime()

            val signer = SLHDSASigner()
            signer.init(true, kp.private as SLHDSAPrivateKeyParameters)
            val sigBytes = signer.generateSignature(samplePayload)
            val t2 = System.nanoTime()

            val verifier = SLHDSASigner()
            verifier.init(false, kp.public as SLHDSAPublicKeyParameters)
            verifier.verifySignature(samplePayload, sigBytes)
            val t3 = System.nanoTime()

            results += BenchmarkResult(
                algorithmName = "SLH-DSA-128f",
                standard = "NIST FIPS 205 (Hash-Based)",
                isQuantumResistant = true,
                publicKeyBytes = (kp.public as SLHDSAPublicKeyParameters).encoded.size,
                signatureOrCiphertextBytes = sigBytes.size,
                keygenMs = (t1 - t0) / 1_000_000.0,
                signOrEncapMs = (t2 - t1) / 1_000_000.0,
                verifyOrDecapMs = (t3 - t2) / 1_000_000.0
            )
        }

        return results
    }

    private fun encodeBase64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decodeBase64(encoded: String): ByteArray =
        Base64.decode(encoded, Base64.NO_WRAP)

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02x".format(it) }
}
