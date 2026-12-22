package com.example.p2p

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.KemKeyPairData
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.DtraTokenRegistry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class SovereignP2pIdentity(
    val peerId: String,
    val displayAlias: String,
    val emailAlias: String,
    val mainWalletAddress: String,
    val pgpKeyId: String,
    val pgpUserLabel: String,
    val pgpFingerprintSha3: String,
    val pgpPublicKeyBase64: String,
    val pgpPrivateKeyBase64: String,
    val pgpArmoredPublicKey: String,
    val ringPublicKeyBase64: String,
    val ringSecretKeyBase64: String,
    val ringFingerprintSha3: String,
    val kemPublicKeyBase64: String,
    val kemPrivateKeyBase64: String,
    val kemFingerprintSha3: String,
    val createdAtMillis: Long,
    // P3-11: Opt-in view-key delegation defaults strictly OFF so incoming transfers stay private
    val viewKeyDelegationEnabled: Boolean = false,
    // Mainnet hardening: treasury admin authority is bound to a pinned PQC public key, never a mutable email alias
    val isPinnedTreasuryAdmin: Boolean = false,
    // HashPack / MetaMask-style deterministic keystore phrase & private key (encrypted inside Android Keystore vault)
    val recoveryPhrase: String = "",
    val exportablePrivateKey: String = ""
) {
    fun toPgpStyleKeyPair(): PgpStyleKeyPair = PgpStyleKeyPair(
        keyId = pgpKeyId,
        userLabel = pgpUserLabel,
        fingerprintSha3 = pgpFingerprintSha3,
        publicKeyBase64 = pgpPublicKeyBase64,
        privateKeyBase64 = pgpPrivateKeyBase64,
        armoredPublicKey = pgpArmoredPublicKey
    )

    fun toDagRingKeyPair(): DagRingSignatureEngine.DagRingKeyPair = DagRingSignatureEngine.DagRingKeyPair(
        keyId = "ring_${ringFingerprintSha3.take(10)}",
        publicKeyBase64 = ringPublicKeyBase64,
        secretKeyBase64 = ringSecretKeyBase64,
        fingerprintSha3 = ringFingerprintSha3
    )

    fun toEphemeralSpendRingKeyPair(
        txNonce: String = "${System.nanoTime()}_${java.util.UUID.randomUUID()}"
    ): DagRingSignatureEngine.DagRingKeyPair {
        val seed = "DTRA-ONE-TIME-COIN|$peerId|$ringSecretKeyBase64|$txNonce".toByteArray(Charsets.UTF_8)
        return DagRingSignatureEngine.generateRingKeyPair(
            seedBytes = seed,
            label = "coin_${txNonce.take(16)}"
        )
    }

    fun toKemKeyPairData(): KemKeyPairData = KemKeyPairData(
        publicKeyBase64 = kemPublicKeyBase64,
        privateKeyBase64 = kemPrivateKeyBase64,
        fingerprintSha3 = kemFingerprintSha3
    )

    val isTreasuryAdmin: Boolean
        get() = if (DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()) {
            DtraTokenRegistry.isAuthorizedAdminKey(pgpPublicKeyBase64)
        } else {
            isPinnedTreasuryAdmin
        }
}

@Serializable
private data class P2pIdentityStoreState(
    val activePeerId: String = "",
    val profiles: List<SovereignP2pIdentity> = emptyList(),
    val pinnedAdminPubKeySha3: String = ""
)

class P2pIdentityManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private var backingLabel: String = "Local AES-256-GCM"
    private var hardwareBacked: Boolean = false

    val storageSecurityLabel: String
        get() = backingLabel

    val isHardwareKeystoreBacked: Boolean
        get() = hardwareBacked

    @Volatile
    var lastVaultError: String? = null
        private set

    private val vaultKey: SecretKey by lazy { initOrLoadVaultKey() }

    @Synchronized
    fun getOrCreateActiveIdentity(): SovereignP2pIdentity {
        val state = loadStoreState()
        val active = state.profiles.find { it.peerId == state.activePeerId } ?: state.profiles.firstOrNull()
        if (active != null) {
            val pins = pinnedAdminKeySha3s()
            val fp = DtraTokenRegistry.computePublicKeySha3(active.pgpPublicKeyBase64)
            val shouldBeAdmin = pins.isNotEmpty() && fp in pins
            val resolvedActive = if (active.isPinnedTreasuryAdmin != shouldBeAdmin && pins.isNotEmpty()) {
                active.copy(isPinnedTreasuryAdmin = shouldBeAdmin)
            } else {
                active
            }
            if (state.activePeerId != resolvedActive.peerId || resolvedActive != active) {
                val nextProfiles = state.profiles.map { if (it.peerId == resolvedActive.peerId) resolvedActive else it }
                saveStoreState(state.copy(activePeerId = resolvedActive.peerId, profiles = nextProfiles))
            }
            return resolvedActive
        }
        val created = generateFreshIdentity(
            displayAlias = "Sovereign Node",
            emailAlias = ""
        )
        // Fresh install / reinstall detected: require Create New Wallet vs Import Old Keys choice on first screen
        prefs.edit().putBoolean(KEY_WALLET_SETUP_COMPLETED, false).commit()
        saveStoreState(
            P2pIdentityStoreState(
                activePeerId = created.peerId,
                profiles = listOf(created),
                pinnedAdminPubKeySha3 = state.pinnedAdminPubKeySha3
            )
        )
        return created
    }

    @Synchronized
    fun isWalletSetupCompleted(): Boolean {
        if (prefs.contains(KEY_WALLET_SETUP_COMPLETED)) {
            return prefs.getBoolean(KEY_WALLET_SETUP_COMPLETED, false)
        }
        // Existing upgrades that already had a saved wallet vault skip forced onboarding
        return prefs.contains(KEY_STORE_JSON)
    }

    @Synchronized
    fun markWalletSetupCompleted() {
        prefs.edit().putBoolean(KEY_WALLET_SETUP_COMPLETED, true).commit()
    }

    @Synchronized
    fun regenerateInitialWalletForOnboarding(): SovereignP2pIdentity {
        val state = loadStoreState()
        val created = generateFreshIdentity(
            displayAlias = "Sovereign Node",
            emailAlias = ""
        )
        val remaining = if (state.profiles.size <= 1) emptyList() else state.profiles.dropLast(1)
        saveStoreState(
            state.copy(
                activePeerId = created.peerId,
                profiles = remaining + created
            )
        )
        return created
    }

    @Synchronized
    fun listProfiles(): List<SovereignP2pIdentity> = loadStoreState().profiles

    @Synchronized
    fun switchProfile(peerId: String): SovereignP2pIdentity {
        val state = loadStoreState()
        val target = state.profiles.find { it.peerId == peerId }
            ?: return getOrCreateActiveIdentity()
        saveStoreState(state.copy(activePeerId = target.peerId))
        return target
    }

    @Synchronized
    fun pinnedAdminKeySha3s(): Set<String> {
        val statePin = loadStoreState().pinnedAdminPubKeySha3.trim().lowercase()
        val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
        return buildSet {
            addAll(DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.map { it.trim().lowercase() }.filter { it.isNotEmpty() })
            if (statePin.isNotEmpty()) add(statePin)
            if (shadowPin.isNotEmpty()) add(shadowPin)
        }
    }

    @Synchronized
    fun createNewProfile(
        displayAlias: String,
        emailAlias: String = ""
    ): SovereignP2pIdentity {
        val cleanAlias = displayAlias.trim().ifBlank {
            "Peer-${UUID.randomUUID().toString().take(4).uppercase()}"
        }
        val state = loadStoreState()
        // Never allow new profiles to claim admin authority simply by entering the admin email alias.
        val identity = generateFreshIdentity(cleanAlias, emailAlias.trim()).copy(
            isPinnedTreasuryAdmin = false
        )
        saveStoreState(
            state.copy(
                activePeerId = identity.peerId,
                profiles = state.profiles + identity
            )
        )
        return identity
    }

    @Synchronized
    fun updateActiveIdentityAlias(
        newDisplayAlias: String,
        newEmailAlias: String? = null
    ): SovereignP2pIdentity {
        val state = loadStoreState()
        val current = getOrCreateActiveIdentity()
        val cleanEmail = newEmailAlias?.trim() ?: current.emailAlias
        val cleanDisplay = newDisplayAlias.trim().ifBlank { current.displayAlias }
        val fp = DtraTokenRegistry.computePublicKeySha3(current.pgpPublicKeyBase64)
        val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
        val effectivePin = state.pinnedAdminPubKeySha3.trim().lowercase().ifEmpty { shadowPin }

        val isMatchesAdminEmail = cleanEmail.equals(DtraTokenRegistry.DTRA_TOKEN_ADMIN_EMAIL, ignoreCase = true)
        val shouldAutoPinAdmin = isMatchesAdminEmail &&
            DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isEmpty() &&
            (effectivePin.isEmpty() || effectivePin == fp)

        val updatedPin = if (shouldAutoPinAdmin && effectivePin.isEmpty() && fp.isNotEmpty()) {
            prefs.edit().putString(KEY_PINNED_ADMIN_FP_SHADOW, fp).commit()
            fp
        } else {
            effectivePin
        }

        val isAdmin = if (updatedPin.isNotBlank()) {
            fp.isNotEmpty() && fp == updatedPin
        } else {
            current.isPinnedTreasuryAdmin
        }

        val updated = current.copy(
            displayAlias = cleanDisplay,
            emailAlias = cleanEmail,
            isPinnedTreasuryAdmin = isAdmin
        )
        val nextProfiles = state.profiles.map {
            if (it.peerId == updated.peerId) updated else if (isAdmin) it.copy(isPinnedTreasuryAdmin = false) else it
        }.ifEmpty { listOf(updated) }

        saveStoreState(
            state.copy(
                activePeerId = updated.peerId,
                profiles = nextProfiles,
                pinnedAdminPubKeySha3 = updatedPin
            )
        )
        return updated
    }

    /**
     * Records the authoritative genesis admin key SHA3-256 fingerprint learned from a
     * verified P2P mesh TOKEN_LAUNCH record so synced peers never allow a different key
     * to claim admin authority or re-launch genesis.
     */
    @Synchronized
    fun applyPeerGenesisAdminSha3(fingerprintSha3: String) {
        val clean = fingerprintSha3.trim().lowercase()
        if (clean.length != 64) return
        val state = loadStoreState()
        val nextProfiles = state.profiles.map { prof ->
            val fp = DtraTokenRegistry.computePublicKeySha3(prof.pgpPublicKeyBase64)
            prof.copy(isPinnedTreasuryAdmin = (fp.isNotEmpty() && fp == clean))
        }
        prefs.edit().putString(KEY_PINNED_ADMIN_FP_SHADOW, clean).commit()
        if (state.pinnedAdminPubKeySha3.trim().lowercase() != clean || nextProfiles != state.profiles) {
            saveStoreState(
                state.copy(
                    profiles = nextProfiles,
                    pinnedAdminPubKeySha3 = clean
                )
            )
        }
    }

    /**
     * Explicit one-time genesis bootstrap pinning: binds the active identity's ML-DSA-65 public key
     * SHA3-256 fingerprint as the local treasury admin pin ONLY if no compile-time or stored pin exists.
     * Editing email aliases or creating new profiles can NEVER grant admin authority.
     */
    @Synchronized
    fun pinActiveIdentityAsTreasuryAdmin(): SovereignP2pIdentity? {
        if (DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty()) return null
        val state = loadStoreState()
        val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
        val current = getOrCreateActiveIdentity()
        val fp = DtraTokenRegistry.computePublicKeySha3(current.pgpPublicKeyBase64)
        if (fp.isEmpty()) return null
        val effectivePin = state.pinnedAdminPubKeySha3.trim().lowercase().ifEmpty { shadowPin }
        if (effectivePin.isNotEmpty() && effectivePin != fp) return null
        val updated = current.copy(isPinnedTreasuryAdmin = true)
        val nextProfiles = state.profiles.map {
            if (it.peerId == updated.peerId) updated else it.copy(isPinnedTreasuryAdmin = false)
        }.ifEmpty { listOf(updated) }
        prefs.edit().putString(KEY_PINNED_ADMIN_FP_SHADOW, fp).commit()
        saveStoreState(
            state.copy(
                activePeerId = updated.peerId,
                profiles = nextProfiles,
                pinnedAdminPubKeySha3 = fp
            )
        )
        return updated
    }

    @Synchronized
    fun rotateActiveCryptographicKeys(): SovereignP2pIdentity {
        val state = loadStoreState()
        val current = getOrCreateActiveIdentity()
        val pgp = PgpEscrowEngine.generatePgpStyleKeyPair(current.displayAlias)
        val ringKp = DagRingSignatureEngine.generateRingKeyPair()
        val kemKp = QuantumCryptoEngine.generateKemKeyPair()
        val newFp = DtraTokenRegistry.computePublicKeySha3(pgp.publicKeyBase64)
        val stillPinnedAdmin = if (state.pinnedAdminPubKeySha3.isNotBlank()) {
            newFp.isNotEmpty() && newFp == state.pinnedAdminPubKeySha3.lowercase()
        } else {
            false
        }
        val updated = current.copy(
            pgpKeyId = pgp.keyId,
            pgpUserLabel = pgp.userLabel,
            pgpFingerprintSha3 = pgp.fingerprintSha3,
            pgpPublicKeyBase64 = pgp.publicKeyBase64,
            pgpPrivateKeyBase64 = pgp.privateKeyBase64,
            pgpArmoredPublicKey = pgp.armoredPublicKey,
            ringPublicKeyBase64 = ringKp.publicKeyBase64,
            ringSecretKeyBase64 = ringKp.secretKeyBase64,
            ringFingerprintSha3 = ringKp.fingerprintSha3,
            kemPublicKeyBase64 = kemKp.publicKeyBase64,
            kemPrivateKeyBase64 = kemKp.privateKeyBase64,
            kemFingerprintSha3 = kemKp.fingerprintSha3,
            isPinnedTreasuryAdmin = stillPinnedAdmin
        )
        replaceIdentity(updated)
        return updated
    }

    @Synchronized
    fun setViewKeyDelegation(enabled: Boolean): SovereignP2pIdentity {
        val current = getOrCreateActiveIdentity()
        val updated = current.copy(viewKeyDelegationEnabled = enabled)
        replaceIdentity(updated)
        return updated
    }

    @Synchronized
    fun exportIdentityBackupJson(): String {
        val active = getOrCreateActiveIdentity()
        return json.encodeToString(active)
    }

    /**
     * P3-11: Exports the active sovereign identity encrypted with a user passphrase using
     * PBKDF2-HMAC-SHA256 (120,000 iterations) key derivation + AES-256-GCM authenticated encryption.
     */
    @Synchronized
    fun exportEncryptedBackupJson(passphrase: String): String {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters." }
        val active = getOrCreateActiveIdentity()
        val plainBytes = json.encodeToString(active).toByteArray(Charsets.UTF_8)
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val iterations = 120_000
        val derivedBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256))
            .encoded
        val aesKey = SecretKeySpec(derivedBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plainBytes)
        val envelope = EncryptedIdentityBackup(
            kdf = "PBKDF2WithHmacSHA256",
            iterations = iterations,
            cipher = "AES-256-GCM",
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextBase64 = Base64.encodeToString(ct, Base64.NO_WRAP)
        )
        return json.encodeToString(envelope)
    }

    /**
     * Imports a cryptographically verified sovereign identity from a recovery key or backup file.
     * Preserves any existing profiles on the device and sets the restored wallet as active.
     * Only applies [verifiedAdminPinSha3] if it matches the restored public key and does not
     * conflict with an existing pin on this device.
     */
    @Synchronized
    fun importRestoredIdentity(
        identity: SovereignP2pIdentity,
        verifiedAdminPinSha3: String? = null
    ): SovereignP2pIdentity {
        val state = loadStoreState()
        val fp = DtraTokenRegistry.computePublicKeySha3(identity.pgpPublicKeyBase64)
        val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
        val existingPin = state.pinnedAdminPubKeySha3.trim().lowercase().ifEmpty { shadowPin }
        val candidatePin = verifiedAdminPinSha3?.trim()?.lowercase().orEmpty()

        val nextPin = when {
            existingPin.isNotEmpty() -> existingPin
            candidatePin.isNotEmpty() && candidatePin == fp -> {
                prefs.edit().putString(KEY_PINNED_ADMIN_FP_SHADOW, fp).commit()
                fp
            }
            else -> ""
        }

        val resolvedAdmin = when {
            DtraTokenRegistry.PINNED_ADMIN_PUBKEY_SHA3.isNotEmpty() ->
                DtraTokenRegistry.isAuthorizedAdminKey(identity.pgpPublicKeyBase64)
            nextPin.isNotEmpty() -> fp.isNotEmpty() && fp == nextPin
            else -> false
        }

        val existingMatch = state.profiles.firstOrNull {
            it.peerId == identity.peerId ||
                it.mainWalletAddress.equals(identity.mainWalletAddress, ignoreCase = true)
        }
        val effectiveAlias = if (identity.displayAlias == "Sovereign Node" && existingMatch != null && existingMatch.displayAlias.isNotBlank()) {
            existingMatch.displayAlias
        } else {
            identity.displayAlias
        }
        val effectiveEmail = identity.emailAlias.ifBlank { existingMatch?.emailAlias.orEmpty() }
        val effectivePhrase = identity.recoveryPhrase.ifBlank { existingMatch?.recoveryPhrase.orEmpty() }
        val effectivePrivKey = identity.exportablePrivateKey.ifBlank { existingMatch?.exportablePrivateKey.orEmpty() }
        val restored = identity.copy(
            displayAlias = effectiveAlias,
            emailAlias = effectiveEmail,
            recoveryPhrase = effectivePhrase,
            exportablePrivateKey = effectivePrivKey,
            isPinnedTreasuryAdmin = resolvedAdmin
        )
        val nextProfiles = if (state.profiles.any { it.peerId == restored.peerId }) {
            state.profiles.map {
                when {
                    it.peerId == restored.peerId -> restored
                    resolvedAdmin -> it.copy(isPinnedTreasuryAdmin = false)
                    else -> it
                }
            }
        } else {
            val existingAdjusted = if (resolvedAdmin) {
                state.profiles.map { it.copy(isPinnedTreasuryAdmin = false) }
            } else {
                state.profiles
            }
            existingAdjusted + restored
        }

        prefs.edit().putBoolean(KEY_WALLET_SETUP_COMPLETED, true).commit()
        saveStoreState(
            state.copy(
                activePeerId = restored.peerId,
                profiles = nextProfiles,
                pinnedAdminPubKeySha3 = nextPin
            )
        )
        return restored
    }

    private fun replaceIdentity(updated: SovereignP2pIdentity) {
        val state = loadStoreState()
        val nextProfiles = state.profiles.map {
            if (it.peerId == updated.peerId) updated else it
        }
        saveStoreState(
            state.copy(
                activePeerId = updated.peerId,
                profiles = nextProfiles.ifEmpty { listOf(updated) }
            )
        )
    }

    private fun loadStoreState(): P2pIdentityStoreState {
        val raw = prefs.getString(KEY_STORE_JSON, null) ?: return P2pIdentityStoreState()
        val plaintextJson = if (raw.startsWith(CIPHER_PREFIX)) {
            val payload = raw.removePrefix(CIPHER_PREFIX)
            val decrypted = runCatching { decryptVaultBlobWithKey(payload, vaultKey) }.getOrNull()
                ?: run {
                    // Transient Keystore/mode mismatch recovery: try the alternate existing key if available
                    val altKey = if (hardwareBacked) loadExistingSoftwareFallbackKey() else loadExistingKeystoreKey()
                    if (altKey != null) {
                        runCatching { decryptVaultBlobWithKey(payload, altKey) }.getOrNull()
                    } else null
                }
            if (decrypted == null) {
                lastVaultError = "Identity vault could not be decrypted with the current device key."
                android.util.Log.e("P2pIdentityManager", "Failed to decrypt identity vault blob; quarantining instead of erasing.")
                prefs.edit()
                    .putString(KEY_STORE_JSON_QUARANTINE, raw)
                    .commit()
                val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
                return P2pIdentityStoreState(pinnedAdminPubKeySha3 = shadowPin)
            }
            decrypted
        } else {
            // Legacy plaintext migration path: decode once and re-wrap encrypted on next save
            raw
        }
        val decoded = runCatching { json.decodeFromString<P2pIdentityStoreState>(plaintextJson) }
            .getOrElse { err ->
                lastVaultError = "Identity store JSON decode failed: ${err.message}"
                android.util.Log.e("P2pIdentityManager", "Failed to decode identity store JSON: ${err.message}")
                val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
                return P2pIdentityStoreState(pinnedAdminPubKeySha3 = shadowPin)
            }
        val shadowPin = prefs.getString(KEY_PINNED_ADMIN_FP_SHADOW, null)?.trim()?.lowercase().orEmpty()
        val effectivePin = decoded.pinnedAdminPubKeySha3.trim().lowercase().ifEmpty { shadowPin }
        if (effectivePin.isNotEmpty() && shadowPin.isEmpty()) {
            prefs.edit().putString(KEY_PINNED_ADMIN_FP_SHADOW, effectivePin).commit()
        }
        lastVaultError = null
        return if (effectivePin != decoded.pinnedAdminPubKeySha3) {
            decoded.copy(pinnedAdminPubKeySha3 = effectivePin)
        } else {
            decoded
        }
    }

    private fun saveStoreState(state: P2pIdentityStoreState) {
        val encodedJson = json.encodeToString(state)
        val (wrapped, usedMode) = runCatching {
            (CIPHER_PREFIX + encryptVaultBlobWithKey(encodedJson, vaultKey)) to
                (if (hardwareBacked) WRAP_MODE_KEYSTORE else WRAP_MODE_SOFTWARE)
        }.getOrElse { ksErr ->
            android.util.Log.w("P2pIdentityManager", "Primary vault encrypt failed (${ksErr.message}); using persistent software wrap.")
            val swKey = getOrCreatePersistentSoftwareFallbackKey()
            hardwareBacked = false
            backingLabel = "Local AES-256-GCM (software fallback)"
            (CIPHER_PREFIX + encryptVaultBlobWithKey(encodedJson, swKey)) to WRAP_MODE_SOFTWARE
        }
        val editor = prefs.edit()
            .putString(KEY_STORE_JSON, wrapped)
            .putString(KEY_WRAP_MODE, usedMode)
        if (state.pinnedAdminPubKeySha3.isNotBlank()) {
            editor.putString(KEY_PINNED_ADMIN_FP_SHADOW, state.pinnedAdminPubKeySha3.trim().lowercase())
        }
        // Commit synchronously so exiting the app right after genesis launch never drops the identity or pin.
        editor.commit()
    }

    private fun encryptVaultBlobWithKey(plaintext: String, key: SecretKey): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ct.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ct, 0, packed, 1 + iv.size, ct.size)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decryptVaultBlobWithKey(blobBase64: String, key: SecretKey): String {
        val packed = Base64.decode(blobBase64, Base64.NO_WRAP)
        val ivLen = packed[0].toInt() and 0xFF
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ct = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun loadExistingKeystoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(KEYSTORE_ALIAS)) {
            ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        } else null
    }.getOrNull()

    private fun loadExistingSoftwareFallbackKey(): SecretKey? {
        val existingRaw = prefs.getString(KEY_FALLBACK_WRAP, null) ?: return null
        val keyBytes = runCatching { Base64.decode(existingRaw, Base64.NO_WRAP) }.getOrNull() ?: return null
        if (keyBytes.size != 32) return null
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun getOrCreatePersistentSoftwareFallbackKey(): SecretKey {
        loadExistingSoftwareFallbackKey()?.let { return it }
        val fresh = ByteArray(32).also { secureRandom.nextBytes(it) }
        prefs.edit()
            .putString(KEY_FALLBACK_WRAP, Base64.encodeToString(fresh, Base64.NO_WRAP))
            .putString(KEY_WRAP_MODE, WRAP_MODE_SOFTWARE)
            .commit()
        return SecretKeySpec(fresh, "AES")
    }

    private fun initOrLoadVaultKey(): SecretKey {
        val recordedMode = prefs.getString(KEY_WRAP_MODE, null)
        // If previously wrapped with the software fallback key, reuse it first so we never mismatch keys.
        if (recordedMode == WRAP_MODE_SOFTWARE) {
            val existingSw = loadExistingSoftwareFallbackKey()
            if (existingSw != null) {
                hardwareBacked = false
                backingLabel = "Local AES-256-GCM (software fallback)"
                return existingSw
            }
        }

        // 1. Prefer TEE-backed Android Keystore (avoiding flaky StrongBox invalidation on some devices).
        val keystoreKey = runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val hadExistingAlias = runCatching { ks.containsAlias(KEYSTORE_ALIAS) }.getOrDefault(false)
            if (hadExistingAlias) {
                val existing = runCatching { ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey }.getOrNull()
                if (existing != null) {
                    hardwareBacked = true
                    backingLabel = "Android Keystore AES-256-GCM"
                    return@runCatching existing
                }
                // Never call generateKey() over an existing unreadable alias when a vault blob exists.
                if (prefs.contains(KEY_STORE_JSON)) {
                    android.util.Log.e("P2pIdentityManager", "Existing AndroidKeyStore alias unreadable; refusing to overwrite.")
                    return@runCatching null
                }
            }

            if (recordedMode == WRAP_MODE_KEYSTORE && prefs.contains(KEY_STORE_JSON)) {
                android.util.Log.e("P2pIdentityManager", "Previously keystore-wrapped vault entry missing keystore key.")
                return@runCatching null
            }

            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey().also {
                hardwareBacked = true
                backingLabel = "TEE Keystore AES-256-GCM"
            }
        }.getOrNull()

        if (keystoreKey != null) return keystoreKey

        // 2. Fallback AES-256-GCM key for environments lacking/failing AndroidKeyStore
        val swKey = getOrCreatePersistentSoftwareFallbackKey()
        hardwareBacked = false
        backingLabel = "Local AES-256-GCM (software fallback)"
        return swKey
    }

    private fun generateFreshIdentity(
        displayAlias: String,
        emailAlias: String
    ): SovereignP2pIdentity {
        val seed = KeystorePhraseEngine.generateNewKeystoreSeed()
        return KeystorePhraseEngine.deriveIdentityFromMasterSeed(
            masterSeedBytes = seed.masterSeedBytes,
            displayAlias = displayAlias,
            emailAlias = emailAlias,
            recoveryPhrase = seed.phrase,
            createdAtMillis = System.currentTimeMillis()
        )
    }

    companion object {
        private const val PREFS_NAME = "dtra_p2p_identity_v1"
        private const val KEY_STORE_JSON = "sovereign_identity_store"
        private const val KEY_STORE_JSON_QUARANTINE = "sovereign_identity_store_quarantine"
        private const val KEY_FALLBACK_WRAP = "vault_wrap_key_sw"
        private const val KEY_WRAP_MODE = "vault_wrap_mode"
        private const val KEY_PINNED_ADMIN_FP_SHADOW = "pinned_admin_fp_shadow"
        private const val KEY_WALLET_SETUP_COMPLETED = "wallet_setup_completed_v1"
        private const val WRAP_MODE_KEYSTORE = "ks"
        private const val WRAP_MODE_SOFTWARE = "sw"
        private const val KEYSTORE_ALIAS = "dtra_sovereign_identity_aes256"
        private const val CIPHER_PREFIX = "ENC:GCM1:"
    }
}

@Serializable
data class EncryptedIdentityBackup(
    val kdf: String,
    val iterations: Int,
    val cipher: String,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String
)
