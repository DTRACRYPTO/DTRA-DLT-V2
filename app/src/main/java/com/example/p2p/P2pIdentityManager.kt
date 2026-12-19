package com.example.p2p

import android.content.Context
import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.KemKeyPairData
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.PgpStyleKeyPair
import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.DtraTokenRegistry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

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
    val createdAtMillis: Long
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

    fun toKemKeyPairData(): KemKeyPairData = KemKeyPairData(
        publicKeyBase64 = kemPublicKeyBase64,
        privateKeyBase64 = kemPrivateKeyBase64,
        fingerprintSha3 = kemFingerprintSha3
    )

    val isTreasuryAdmin: Boolean
        get() = DtraTokenRegistry.isAuthorizedMinter(emailAlias)
}

@Serializable
private data class P2pIdentityStoreState(
    val activePeerId: String = "",
    val profiles: List<SovereignP2pIdentity> = emptyList()
)

class P2pIdentityManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    @Synchronized
    fun getOrCreateActiveIdentity(): SovereignP2pIdentity {
        val state = loadStoreState()
        val active = state.profiles.find { it.peerId == state.activePeerId } ?: state.profiles.firstOrNull()
        if (active != null) {
            if (state.activePeerId != active.peerId) {
                saveStoreState(state.copy(activePeerId = active.peerId))
            }
            return active
        }
        val created = generateFreshIdentity(
            displayAlias = "Sovereign Node",
            emailAlias = ""
        )
        saveStoreState(
            P2pIdentityStoreState(
                activePeerId = created.peerId,
                profiles = listOf(created)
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
    fun createNewProfile(
        displayAlias: String,
        emailAlias: String = ""
    ): SovereignP2pIdentity {
        val cleanAlias = displayAlias.trim().ifBlank {
            "Peer-${UUID.randomUUID().toString().take(4).uppercase()}"
        }
        val identity = generateFreshIdentity(cleanAlias, emailAlias.trim())
        val state = loadStoreState()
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
        val current = getOrCreateActiveIdentity()
        val updated = current.copy(
            displayAlias = newDisplayAlias.trim().ifBlank { current.displayAlias },
            emailAlias = newEmailAlias?.trim() ?: current.emailAlias
        )
        replaceIdentity(updated)
        return updated
    }

    @Synchronized
    fun rotateActiveCryptographicKeys(): SovereignP2pIdentity {
        val current = getOrCreateActiveIdentity()
        val pgp = PgpEscrowEngine.generatePgpStyleKeyPair(current.displayAlias)
        val ringKp = DagRingSignatureEngine.generateRingKeyPair()
        val kemKp = QuantumCryptoEngine.generateKemKeyPair()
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
            kemFingerprintSha3 = kemKp.fingerprintSha3
        )
        replaceIdentity(updated)
        return updated
    }

    @Synchronized
    fun exportIdentityBackupJson(): String {
        val active = getOrCreateActiveIdentity()
        return json.encodeToString(active)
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
        return runCatching { json.decodeFromString<P2pIdentityStoreState>(raw) }
            .getOrDefault(P2pIdentityStoreState())
    }

    private fun saveStoreState(state: P2pIdentityStoreState) {
        prefs.edit().putString(KEY_STORE_JSON, json.encodeToString(state)).apply()
    }

    private fun generateFreshIdentity(
        displayAlias: String,
        emailAlias: String
    ): SovereignP2pIdentity {
        val pgp = PgpEscrowEngine.generatePgpStyleKeyPair(displayAlias)
        val ringKp = DagRingSignatureEngine.generateRingKeyPair()
        val kemKp = QuantumCryptoEngine.generateKemKeyPair()
        val seedHex = QuantumCryptoEngine.sha3_256Hex(
            "${pgp.fingerprintSha3}|${ringKp.fingerprintSha3}|${UUID.randomUUID()}"
        )
        val peerId = "peer_${seedHex.take(16)}"
        val mainAddress = "dtra-pq1${seedHex.take(18)}"
        return SovereignP2pIdentity(
            peerId = peerId,
            displayAlias = displayAlias,
            emailAlias = emailAlias,
            mainWalletAddress = mainAddress,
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
            createdAtMillis = System.currentTimeMillis()
        )
    }

    companion object {
        private const val PREFS_NAME = "dtra_p2p_identity_v1"
        private const val KEY_STORE_JSON = "sovereign_identity_store"
    }
}
