package com.example.p2p

import android.util.Base64
import com.example.crypto.DagRingSignatureEngine
import com.example.crypto.PgpEscrowEngine
import com.example.crypto.QuantumCryptoEngine
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * HashPack / MetaMask-style deterministic post-quantum wallet seed engine.
 *
 * Generates and verifies:
 *  - A 24-word checksummed Keystore Recovery Phrase (176-bit CSPRNG entropy + 16-bit SHA3-256 checksum)
 *  - A standalone Private Key string (`DTRA-PRIV-V1:<base64url(32-byte masterSeed || 4-byte SHA3 checksum)>`)
 *
 * Both deterministically derive the exact same ML-DSA-65 PGP/signing keypair, DAG-Ring keypair,
 * ML-KEM-768 encryption keypair, peer ID, and `dtra-pq1...` main wallet address across app versions
 * and fresh reinstalls.
 */
object KeystorePhraseEngine {

    const val PRIVATE_KEY_PREFIX = "DTRA-PRIV-V1:"
    const val PHRASE_WORD_COUNT = 24
    private const val ENTROPY_BYTES = 22
    private const val CHECKSUM_BYTES = 2
    private const val MASTER_SEED_BYTES = 32
    private const val PRIV_CHECKSUM_BYTES = 4
    private const val KDF_ITERATIONS = 120_000
    private val KDF_SALT = "DTRA-QUANTUM-KEYSTORE-PHRASE-V1".toByteArray(Charsets.UTF_8)

    private val secureRandom = SecureRandom()

    // Strictly ordered 256-word alphabetized English recovery dictionary (16 x 16 = 256 unique words)
    val WORDLIST: List<String> = listOf(
        "acorn", "actor", "admit", "adopt", "adult", "agent", "agree", "ahead",
        "alarm", "album", "alert", "alive", "allow", "alpha", "amber", "anchor",
        "angel", "angle", "ankle", "apple", "april", "arena", "argue", "armor",
        "arrow", "atlas", "atom", "attic", "audio", "avoid", "awake", "axis",
        "badge", "baker", "basic", "beach", "bench", "berry", "birch", "blade",
        "blank", "blast", "blaze", "blink", "block", "bloom", "board", "boost",
        "brave", "bread", "brick", "brief", "brisk", "broad", "brook", "brush",
        "build", "cabin", "cable", "calm", "camel", "canal", "candy", "canoe",
        "cargo", "cedar", "chain", "chair", "chalk", "charm", "chart", "chase",
        "chess", "chief", "chime", "chord", "cider", "civil", "claim", "clasp",
        "clean", "clear", "cliff", "climb", "clock", "cloud", "clover", "coach",
        "coast", "comet", "coral", "couch", "craft", "crane", "creek", "crest",
        "crisp", "cross", "crown", "curve", "cycle", "daily", "dairy", "dance",
        "dawn", "delta", "depth", "desk", "dial", "diary", "digit", "diver",
        "draft", "drain", "dream", "drift", "drill", "drive", "dune", "eagle",
        "early", "earth", "echo", "edge", "elder", "ember", "empty", "entry",
        "equal", "exact", "fable", "faith", "fame", "feast", "fence", "fern",
        "field", "flame", "flash", "fleet", "flint", "float", "flock", "flora",
        "fluid", "flute", "focus", "fog", "forge", "fort", "forum", "fossil",
        "fox", "frame", "fresh", "frost", "fruit", "gable", "galaxy", "garden",
        "gate", "gem", "giant", "glad", "glass", "glide", "globe", "glory",
        "glow", "gold", "grace", "grain", "grand", "grape", "graph", "grass",
        "green", "grid", "grove", "guard", "guide", "gulf", "harbor", "harp",
        "haven", "hawk", "hazel", "heart", "helm", "herb", "heron", "hill",
        "honey", "honor", "hope", "horn", "horse", "hotel", "house", "hover",
        "icon", "ideal", "image", "index", "inlet", "ivory", "jade", "jewel",
        "joint", "judge", "juice", "jump", "kelp", "key", "kite", "knight",
        "knot", "lake", "lamp", "lance", "lark", "latch", "laurel", "lawn",
        "leaf", "ledge", "lemon", "lens", "level", "light", "lilac", "lime",
        "linen", "link", "lion", "lodge", "logic", "lotus", "lunar", "maple",
        "marsh", "mast", "meadow", "medal", "melon", "mercy", "merit", "mesa",
        "metal", "mint", "mirror", "mist", "moon", "moss", "mount", "river"
    )

    private val WORD_TO_INDEX: Map<String, Int> by lazy {
        WORDLIST.withIndex().associate { (i, w) -> w to i }
    }

    init {
        check(WORDLIST.size == 256) { "Keystore wordlist must have exactly 256 entries, got ${WORDLIST.size}" }
        check(WORD_TO_INDEX.size == 256) { "Keystore wordlist contains duplicate words" }
    }

    data class GeneratedKeystoreSeed(
        val phrase: String,
        val masterSeedBytes: ByteArray,
        val privateKeyString: String
    )

    /** Generates a brand-new CSPRNG 24-word keystore phrase + derived master seed & private key string. */
    fun generateNewKeystoreSeed(): GeneratedKeystoreSeed {
        val entropy = ByteArray(ENTROPY_BYTES).also { secureRandom.nextBytes(it) }
        val checksum = QuantumCryptoEngine.sha3_256Bytes(entropy).copyOfRange(0, CHECKSUM_BYTES)
        val combined = entropy + checksum
        val phrase = combined.joinToString(" ") { b -> WORDLIST[b.toInt() and 0xFF] }
        val masterSeed = deriveMasterSeedFromPhrase(phrase)
        val privStr = encodePrivateKey(masterSeed)
        return GeneratedKeystoreSeed(
            phrase = phrase,
            masterSeedBytes = masterSeed,
            privateKeyString = privStr
        )
    }

    /** Normalizes pasted phrase text (lowercase, collapses whitespace/commas/newlines/hyphens). */
    fun normalizePhrase(rawInput: String): String {
        return rawInput
            .trim()
            .lowercase(Locale.US)
            .replace(Regex("[,;\\n\\r\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("^(\\d+[.)]\\s*)+"), "")
            .split(" ")
            .map { it.trim().replace(Regex("^\\d+[.)]"), "") }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    fun isLikelyKeystorePhrase(rawInput: String): Boolean {
        val words = normalizePhrase(rawInput).split(" ").filter { it.isNotEmpty() }
        return words.size == PHRASE_WORD_COUNT && words.all { it in WORD_TO_INDEX }
    }

    fun isPrivateKeyString(rawInput: String): Boolean {
        return rawInput.trim().startsWith(PRIVATE_KEY_PREFIX, ignoreCase = true)
    }

    /** Validates word count, dictionary membership, and embedded SHA3-256 checksum. */
    fun validatePhrase(rawInput: String): Result<String> = runCatching {
        val normalized = normalizePhrase(rawInput)
        val words = normalized.split(" ").filter { it.isNotEmpty() }
        require(words.size == PHRASE_WORD_COUNT) {
            "Keystore phrase must contain exactly $PHRASE_WORD_COUNT words (found ${words.size})."
        }
        val bytes = ByteArray(PHRASE_WORD_COUNT)
        for (i in words.indices) {
            val w = words[i]
            val idx = WORD_TO_INDEX[w]
                ?: throw IllegalArgumentException("Unknown word '${w}' at position ${i + 1}. Check spelling.")
            bytes[i] = idx.toByte()
        }
        val entropy = bytes.copyOfRange(0, ENTROPY_BYTES)
        val givenChecksum = bytes.copyOfRange(ENTROPY_BYTES, PHRASE_WORD_COUNT)
        val expectedChecksum = QuantumCryptoEngine.sha3_256Bytes(entropy).copyOfRange(0, CHECKSUM_BYTES)
        require(givenChecksum.contentEquals(expectedChecksum)) {
            "Keystore phrase checksum failed. One or more words may be misspelled or out of order."
        }
        normalized
    }

    fun deriveMasterSeedFromPhrase(validatedPhrase: String, passphrase: String = ""): ByteArray {
        val cleanPhrase = normalizePhrase(validatedPhrase)
        val salt = if (passphrase.isBlank()) {
            KDF_SALT
        } else {
            KDF_SALT + "|".toByteArray(Charsets.UTF_8) + passphrase.trim().toByteArray(Charsets.UTF_8)
        }
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(cleanPhrase.toCharArray(), salt, KDF_ITERATIONS, MASTER_SEED_BYTES * 8))
            .encoded
    }

    fun encodePrivateKey(masterSeedBytes: ByteArray): String {
        require(masterSeedBytes.size == MASTER_SEED_BYTES) { "Master seed must be $MASTER_SEED_BYTES bytes." }
        val checksum = QuantumCryptoEngine.sha3_256Bytes(masterSeedBytes).copyOfRange(0, PRIV_CHECKSUM_BYTES)
        val packed = masterSeedBytes + checksum
        return PRIVATE_KEY_PREFIX + Base64.encodeToString(
            packed,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    fun decodePrivateKey(rawInput: String): Result<ByteArray> = runCatching {
        val trimmed = rawInput.trim()
        require(trimmed.startsWith(PRIVATE_KEY_PREFIX, ignoreCase = true)) {
            "Private key must start with '$PRIVATE_KEY_PREFIX'."
        }
        val encodedBody = trimmed.substring(PRIVATE_KEY_PREFIX.length).replace(Regex("\\s+"), "")
        val packed = Base64.decode(encodedBody, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        require(packed.size == MASTER_SEED_BYTES + PRIV_CHECKSUM_BYTES) {
            "Private key length is invalid (may be truncated or corrupted)."
        }
        val seed = packed.copyOfRange(0, MASTER_SEED_BYTES)
        val givenCheck = packed.copyOfRange(MASTER_SEED_BYTES, packed.size)
        val expectedCheck = QuantumCryptoEngine.sha3_256Bytes(seed).copyOfRange(0, PRIV_CHECKSUM_BYTES)
        require(givenCheck.contentEquals(expectedCheck)) {
            "Private key checksum failed (corrupted or mistyped key)."
        }
        seed
    }

    /**
     * Deterministically derives the complete post-quantum [SovereignP2pIdentity] from a 32-byte
     * master seed (from either a 24-word keystore phrase or `DTRA-PRIV-V1:...` private key).
     */
    fun deriveIdentityFromMasterSeed(
        masterSeedBytes: ByteArray,
        displayAlias: String = "Sovereign Node",
        emailAlias: String = "",
        recoveryPhrase: String = "",
        createdAtMillis: Long = System.currentTimeMillis()
    ): SovereignP2pIdentity {
        require(masterSeedBytes.size == MASTER_SEED_BYTES) { "Master seed must be $MASTER_SEED_BYTES bytes." }
        val pgpSeed = QuantumCryptoEngine.shake256Bytes(
            "DTRA-PQ-PGP-MLDSA65-V1|".toByteArray(Charsets.UTF_8) + masterSeedBytes,
            64
        )
        val ringSeed = QuantumCryptoEngine.shake256Bytes(
            "DTRA-PQ-DAG-RING-V1|".toByteArray(Charsets.UTF_8) + masterSeedBytes,
            64
        )
        val kemSeed = QuantumCryptoEngine.shake256Bytes(
            "DTRA-PQ-MLKEM768-V1|".toByteArray(Charsets.UTF_8) + masterSeedBytes,
            64
        )

        val cleanAlias = displayAlias.trim().ifBlank { "Sovereign Node" }
        val pgp = PgpEscrowEngine.generatePgpStyleKeyPair(cleanAlias, seedBytes = pgpSeed)
        val ringKp = DagRingSignatureEngine.generateRingKeyPair(seedBytes = ringSeed)
        val kemKp = QuantumCryptoEngine.generateKemKeyPair(seedBytes = kemSeed)

        val idSeedHex = QuantumCryptoEngine.sha3_256Hex(
            "DTRA-PQ-IDENTITY-V1|${pgp.fingerprintSha3}|${ringKp.fingerprintSha3}|${kemKp.fingerprintSha3}"
        )
        val peerId = "peer_${idSeedHex.take(16)}"
        val mainAddress = "dtra-pq1${idSeedHex.take(18)}"
        val privKeyString = encodePrivateKey(masterSeedBytes)

        return SovereignP2pIdentity(
            peerId = peerId,
            displayAlias = cleanAlias,
            emailAlias = emailAlias.trim(),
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
            createdAtMillis = createdAtMillis,
            recoveryPhrase = recoveryPhrase.trim(),
            exportablePrivateKey = privKeyString
        )
    }
}
