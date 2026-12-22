package com.example.p2p

import android.util.Base64
import com.example.crypto.PqcSignatureAlgorithm
import com.example.crypto.QuantumCryptoEngine
import com.example.data.ValidatorEntity
import com.example.dlt.DtraTokenRegistry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class RecoveryValidatorKeyDto(
    val id: String,
    val name: String,
    val role: String,
    val isOnline: Boolean,
    val sigAlgorithm: String,
    val sigPublicKeyBase64: String,
    val sigPrivateKeyBase64: String,
    val sigFingerprint: String,
    val kemPublicKeyBase64: String,
    val kemPrivateKeyBase64: String,
    val kemFingerprint: String,
    val ownerUid: String = "",
    val ownerLabel: String = ""
) {
    fun toEntity(): ValidatorEntity = ValidatorEntity(
        id = id,
        name = name,
        role = role,
        isOnline = isOnline,
        sigAlgorithm = sigAlgorithm,
        sigPublicKeyBase64 = sigPublicKeyBase64,
        sigPrivateKeyBase64 = sigPrivateKeyBase64,
        sigFingerprint = sigFingerprint,
        kemPublicKeyBase64 = kemPublicKeyBase64,
        kemPrivateKeyBase64 = kemPrivateKeyBase64,
        kemFingerprint = kemFingerprint,
        ownerUid = ownerUid,
        ownerLabel = ownerLabel
    )

    companion object {
        fun fromEntity(v: ValidatorEntity): RecoveryValidatorKeyDto = RecoveryValidatorKeyDto(
            id = v.id,
            name = v.name,
            role = v.role,
            isOnline = v.isOnline,
            sigAlgorithm = v.sigAlgorithm,
            sigPublicKeyBase64 = v.sigPublicKeyBase64,
            sigPrivateKeyBase64 = v.sigPrivateKeyBase64,
            sigFingerprint = v.sigFingerprint,
            kemPublicKeyBase64 = v.kemPublicKeyBase64,
            kemPrivateKeyBase64 = v.kemPrivateKeyBase64,
            kemFingerprint = v.kemFingerprint,
            ownerUid = v.ownerUid,
            ownerLabel = v.ownerLabel
        )
    }
}

@Serializable
data class DtraRecoveryBundle(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val identity: SovereignP2pIdentity,
    val knownAddresses: List<String> = emptyList(),
    val pinnedAdminPubKeySha3: String = "",
    val ownedValidators: List<RecoveryValidatorKeyDto> = emptyList(),
    val snapshot: P2pNetworkSnapshot? = null,
    val pendingRecords: List<P2pRecordDto> = emptyList(),
    val summaryBalances: Map<String, String> = emptyMap(),
    val bundleSha3: String = "",
    val identitySignatureBase64: String = ""
)

sealed class DecodedRecoveryPayload {
    data class FullBundle(val bundle: DtraRecoveryBundle) : DecodedRecoveryPayload()
    data class IdentityOnly(val identity: SovereignP2pIdentity) : DecodedRecoveryPayload()
}

object WalletRecoveryEngine {

    const val PLAIN_KEY_PREFIX = "DTRA-KEY-V1:"
    const val ENCRYPTED_KEY_PREFIX = "DTRA-ENC-V1:"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12

    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Signs and encodes a full wallet recovery bundle (private keys + stealth addresses +
     * validator signer keypairs + signed DAG ledger snapshot + pending mempool records).
     * When [passphrase] is non-blank, wraps the gzipped payload in PBKDF2-HMAC-SHA256 + AES-256-GCM.
     */
    fun encodeRecoveryBundle(
        bundle: DtraRecoveryBundle,
        passphrase: String = ""
    ): String {
        val cleanPass = passphrase.trim()
        if (cleanPass.isNotEmpty()) {
            require(cleanPass.length >= 8) { "Recovery passphrase must be at least 8 characters." }
        }
        val unsignedBundle = bundle.copy(bundleSha3 = "", identitySignatureBase64 = "")
        val canonicalJson = json.encodeToString(unsignedBundle)
        val digestHex = QuantumCryptoEngine.sha3_256Hex(canonicalJson)
        val sigBase64 = QuantumCryptoEngine.sign(
            algorithm = PqcSignatureAlgorithm.ML_DSA_65,
            privateKeyBase64 = bundle.identity.pgpPrivateKeyBase64,
            message = digestHex.toByteArray(Charsets.UTF_8)
        )
        val signedBundle = unsignedBundle.copy(
            bundleSha3 = digestHex,
            identitySignatureBase64 = sigBase64
        )
        val compressed = gzip(json.encodeToString(signedBundle).toByteArray(Charsets.UTF_8))

        return if (cleanPass.isNotEmpty()) {
            val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
            val key = deriveAesKey(cleanPass, salt, PBKDF2_ITERATIONS)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(compressed)
            val env = EncryptedIdentityBackup(
                kdf = "PBKDF2WithHmacSHA256",
                iterations = PBKDF2_ITERATIONS,
                cipher = "AES-256-GCM",
                saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
                ciphertextBase64 = Base64.encodeToString(ct, Base64.NO_WRAP)
            )
            val envBytes = json.encodeToString(env).toByteArray(Charsets.UTF_8)
            ENCRYPTED_KEY_PREFIX + Base64.encodeToString(envBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } else {
            PLAIN_KEY_PREFIX + Base64.encodeToString(compressed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }
    }

    /**
     * Decodes and cryptographically verifies any supported recovery format:
     * - `DTRA-ENC-V1:...` (passphrase-encrypted full wallet + balance recovery key/file)
     * - `DTRA-KEY-V1:...` (signed full wallet + balance recovery key/file)
     * - Legacy `EncryptedIdentityBackup` JSON
     * - Legacy raw `SovereignP2pIdentity` JSON
     */
    fun decodeRecoveryInput(
        rawInput: String,
        passphrase: String = ""
    ): Result<DecodedRecoveryPayload> = runCatching {
        val trimmed = rawInput.trim()
        require(trimmed.isNotEmpty()) { "Paste your recovery key or select a .dtrabak backup file first." }
        val cleanPass = passphrase.trim()

        when {
            trimmed.startsWith(ENCRYPTED_KEY_PREFIX) -> {
                require(cleanPass.isNotEmpty()) {
                    "This recovery key is password-protected. Enter your passphrase to unlock it."
                }
                val b64 = trimmed.removePrefix(ENCRYPTED_KEY_PREFIX).replace("\\s+".toRegex(), "")
                val envJson = String(
                    Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                    Charsets.UTF_8
                )
                val env = json.decodeFromString<EncryptedIdentityBackup>(envJson)
                val compressed = decryptEnvelope(env, cleanPass)
                val bundleJson = String(gunzip(compressed), Charsets.UTF_8)
                val bundle = json.decodeFromString<DtraRecoveryBundle>(bundleJson)
                verifyBundleIntegrity(bundle)
                DecodedRecoveryPayload.FullBundle(bundle)
            }

            trimmed.startsWith(PLAIN_KEY_PREFIX) -> {
                val b64 = trimmed.removePrefix(PLAIN_KEY_PREFIX).replace("\\s+".toRegex(), "")
                val compressed = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                val bundleJson = String(gunzip(compressed), Charsets.UTF_8)
                val bundle = json.decodeFromString<DtraRecoveryBundle>(bundleJson)
                verifyBundleIntegrity(bundle)
                DecodedRecoveryPayload.FullBundle(bundle)
            }

            trimmed.startsWith("{") -> {
                if (trimmed.contains("\"ciphertextBase64\"") && trimmed.contains("\"saltBase64\"")) {
                    require(cleanPass.isNotEmpty()) {
                        "This encrypted identity backup requires your passphrase."
                    }
                    val env = json.decodeFromString<EncryptedIdentityBackup>(trimmed)
                    val plainJson = String(decryptEnvelope(env, cleanPass), Charsets.UTF_8)
                    val id = json.decodeFromString<SovereignP2pIdentity>(plainJson)
                    verifyIdentityKeypair(id)
                    DecodedRecoveryPayload.IdentityOnly(id)
                } else if (trimmed.contains("\"identity\"") && trimmed.contains("\"bundleSha3\"")) {
                    val bundle = json.decodeFromString<DtraRecoveryBundle>(trimmed)
                    verifyBundleIntegrity(bundle)
                    DecodedRecoveryPayload.FullBundle(bundle)
                } else {
                    val id = json.decodeFromString<SovereignP2pIdentity>(trimmed)
                    verifyIdentityKeypair(id)
                    DecodedRecoveryPayload.IdentityOnly(id)
                }
            }

            trimmed.startsWith(KeystorePhraseEngine.PRIVATE_KEY_PREFIX, ignoreCase = true) -> {
                val seed = KeystorePhraseEngine.decodePrivateKey(trimmed).getOrThrow()
                val id = KeystorePhraseEngine.deriveIdentityFromMasterSeed(
                    masterSeedBytes = seed,
                    displayAlias = "Sovereign Node",
                    recoveryPhrase = ""
                )
                verifyIdentityKeypair(id)
                DecodedRecoveryPayload.IdentityOnly(id)
            }

            KeystorePhraseEngine.isLikelyKeystorePhrase(trimmed) -> {
                val validPhrase = KeystorePhraseEngine.validatePhrase(trimmed).getOrThrow()
                val seed = KeystorePhraseEngine.deriveMasterSeedFromPhrase(validPhrase)
                val id = KeystorePhraseEngine.deriveIdentityFromMasterSeed(
                    masterSeedBytes = seed,
                    displayAlias = "Sovereign Node",
                    recoveryPhrase = validPhrase
                )
                verifyIdentityKeypair(id)
                DecodedRecoveryPayload.IdentityOnly(id)
            }

            else -> {
                // If user typed something resembling a multi-word phrase, give a specific validation error
                val wordCount = KeystorePhraseEngine.normalizePhrase(trimmed).split(" ").count { it.isNotEmpty() }
                if (wordCount >= 12 && !trimmed.contains("{") && !trimmed.startsWith("DTRA-", ignoreCase = true)) {
                    val err = KeystorePhraseEngine.validatePhrase(trimmed).exceptionOrNull()
                    if (err != null) throw err
                }
                throw IllegalArgumentException(
                    "Unrecognized format. Enter a 24-word Keystore Phrase, DTRA-PRIV-V1 private key, DTRA-KEY-V1 / DTRA-ENC-V1 recovery key, Backup JSON, or open a .dtrabak file."
                )
            }
        }
    }

    fun isPassphraseRequired(rawInput: String): Boolean {
        val trimmed = rawInput.trim()
        return trimmed.startsWith(ENCRYPTED_KEY_PREFIX) ||
            (trimmed.startsWith("{") && trimmed.contains("\"ciphertextBase64\"") && trimmed.contains("\"saltBase64\""))
    }

    private fun verifyBundleIntegrity(bundle: DtraRecoveryBundle) {
        verifyIdentityKeypair(bundle.identity)
        require(bundle.bundleSha3.length == 64 && bundle.identitySignatureBase64.isNotBlank()) {
            "Recovery bundle is missing its cryptographic integrity signature."
        }
        val unsignedBundle = bundle.copy(bundleSha3 = "", identitySignatureBase64 = "")
        val expectedHash = QuantumCryptoEngine.sha3_256Hex(json.encodeToString(unsignedBundle))
        require(expectedHash.equals(bundle.bundleSha3, ignoreCase = true)) {
            "Recovery key integrity check failed (data was modified or corrupted)."
        }
        val sigOk = QuantumCryptoEngine.verify(
            algorithm = PqcSignatureAlgorithm.ML_DSA_65,
            publicKeyBase64 = bundle.identity.pgpPublicKeyBase64,
            message = bundle.bundleSha3.toByteArray(Charsets.UTF_8),
            signatureBase64 = bundle.identitySignatureBase64
        )
        require(sigOk) {
            "Recovery key ML-DSA-65 signature verification failed."
        }
        // Verify embedded admin pin matches the restored public key if present
        val pin = bundle.pinnedAdminPubKeySha3.trim().lowercase()
        if (pin.isNotEmpty()) {
            val idFp = DtraTokenRegistry.computePublicKeySha3(bundle.identity.pgpPublicKeyBase64)
            require(idFp == pin || DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()) {
                "Recovery bundle admin pin does not match the embedded wallet public key."
            }
        }
    }

    private fun verifyIdentityKeypair(identity: SovereignP2pIdentity) {
        require(identity.peerId.isNotBlank() && identity.mainWalletAddress.startsWith("dtra-pq1")) {
            "Invalid wallet address or peer ID in recovery key."
        }
        require(identity.pgpPublicKeyBase64.isNotBlank() && identity.pgpPrivateKeyBase64.isNotBlank()) {
            "Missing ML-DSA-65 public/private key material in recovery key."
        }
        val challenge = "DTRA-KEY-VERIFY|${identity.peerId}|${identity.mainWalletAddress}".toByteArray(Charsets.UTF_8)
        val sig = runCatching {
            QuantumCryptoEngine.sign(PqcSignatureAlgorithm.ML_DSA_65, identity.pgpPrivateKeyBase64, challenge)
        }.getOrElse {
            throw IllegalArgumentException("Private key could not be decoded (${it.message}).")
        }
        val valid = QuantumCryptoEngine.verify(
            PqcSignatureAlgorithm.ML_DSA_65,
            identity.pgpPublicKeyBase64,
            challenge,
            sig
        )
        require(valid) { "Private key does not match the wallet's public key." }
    }

    private fun decryptEnvelope(env: EncryptedIdentityBackup, passphrase: String): ByteArray {
        val salt = Base64.decode(env.saltBase64, Base64.NO_WRAP)
        val iv = Base64.decode(env.ivBase64, Base64.NO_WRAP)
        val ct = Base64.decode(env.ciphertextBase64, Base64.NO_WRAP)
        val iterations = env.iterations.coerceIn(10_000, 600_000)
        val key = deriveAesKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return runCatching { cipher.doFinal(ct) }.getOrElse {
            throw IllegalArgumentException("Incorrect passphrase or corrupted encrypted recovery key.")
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256))
            .encoded
        return SecretKeySpec(derived, "AES")
    }

    private fun gzip(bytes: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(bytes) }
        return bos.toByteArray()
    }

    private fun gunzip(bytes: ByteArray): ByteArray {
        val bis = ByteArrayInputStream(bytes)
        return GZIPInputStream(bis).use { it.readBytes() }
    }
}
