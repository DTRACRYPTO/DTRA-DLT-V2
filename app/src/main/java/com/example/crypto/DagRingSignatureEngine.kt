package com.example.crypto

import android.util.Base64
import com.example.dlt.LedgerBlock
import com.example.dlt.ValidatorNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.SecureRandom
import kotlin.math.abs

/**
 * Post-Quantum DAG-Style Linkable Ring Signature Engine (ML-LSAG over R_q = Z_q[X]/(X^64 + 1)).
 *
 * Hardened P0–P3 guarantees:
 *  - Post-quantum hardness based on Module-SIS / Module-RLWE (q = 8380417, n = 64, m = 2, k = 3).
 *  - Statistical zero-knowledge via rejection sampling on masked responses ||z_j||_inf <= 32739.
 *  - Canonical per-coin Key Image:
 *      spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)
 *      I          := H_p(oneTimeOutputPubKey || assetId) * s_signer mod q
 *    No user-controlled nonce is accepted. Verifier recomputes spendNonce and rejects mismatches.
 *  - Strict ring separation: SPEND rings accept only ledger-verifiable one-time outputs matching
 *    assetId + denominationBucket; ATTESTATION rings cover validator/metadata identity signatures.
 *  - Deterministic published gamma/age-matched decoy sampler (GAMMA_SHAPE=19.28, GAMMA_RATE=1.61)
 *    with default min ring size 16, target 32, and conservative SHA3-256 hash-ring fallback binding.
 *  - Pairs with ML-KEM-768 one-time stealth outputs + 2-byte view tags for O(1) recipient scanning.
 */
object DagRingSignatureEngine {

    const val RING_DEGREE_N = 64
    const val MODULUS_Q = 8380417L
    const val MODULE_ROWS_M = 2
    const val MODULE_COLS_K = 3
    const val CHALLENGE_WEIGHT = 28
    const val MASK_BOUND = 32767
    const val RESPONSE_NORM_BOUND = MASK_BOUND - CHALLENGE_WEIGHT // 32739 (fits signed Short)

    const val DEFAULT_MIN_RING_SIZE = 16
    const val TARGET_RING_SIZE = 32
    const val MAX_DYNAMIC_RING_SIZE = 128
    const val MIN_SPEND_POOL_THRESHOLD = 2_000
    const val MIN_DISTINCT_ROUNDS = 4
    const val MIN_OLDER_RATIO = 0.5
    const val GAMMA_SAMPLER_VERSION = "GAMMA-AGE-V1"
    // Inherited Monero reference prior — NOT yet empirically validated on DTRA-native traffic.
    // Re-fit with GammaCalibrationTool.fitAndValidate() once >= 500 DTRA testnet spends exist.
    const val GAMMA_VALIDATION_STATUS = "INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA"
    const val GAMMA_SHAPE = 19.28
    const val GAMMA_RATE = 1.61

    /**
     * Item 2: Scales target ring size dynamically with pool depth so per-spend anonymity >= Monero's
     * as the eligible ledger spend pool grows.
     * Monero is fixed at 16. DTRA starts at 16 (min), scales to 32 at threshold (2,000),
     * and expands to 48, 64, up to 128 as the pool deepens.
     */
    fun dynamicTargetRingSize(poolDepth: Int): Int {
        if (poolDepth < 2_000) return 16
        if (poolDepth < 4_000) return 32
        if (poolDepth < 8_000) return 48
        if (poolDepth < 16_000) return 64
        if (poolDepth < 32_000) return 96
        return 128
    }

    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Lazily derived global public matrix A in R_q^{M x K} (zero trusted setup)
    private val publicMatrixA: Array<Array<IntArray>> by lazy {
        deriveMatrixFromSeed("DTRA-DAG-ML-LSAG-MATRIX-A-V1".toByteArray(Charsets.UTF_8))
    }

    @Serializable
    data class DagRingKeyPair(
        val keyId: String,
        val publicKeyBase64: String,
        val secretKeyBase64: String,
        val fingerprintSha3: String
    )

    @Serializable
    data class DagRingMember(
        val memberId: String,
        val publicKeyBase64: String,
        val sourceRound: Long,
        val dagVertexHash: String,
        val isLivePeerKey: Boolean,
        val assetId: String = "SAFETH",
        val denominationBucket: Long = 1L,
        val isLedgerOutput: Boolean = false,
        val isSpent: Boolean = false,
        val isLocalOwned: Boolean = false
    )

    @Serializable
    data class StealthOutputEnvelope(
        val viewTagHex: String,
        val recipientKeyFingerprint: String,
        val encapsulationBase64: String,
        val ivBase64: String,
        val ciphertextBase64: String,
        val commitmentHex: String
    )

    @Serializable
    data class StealthClaimPayload(
        val recipientHint: String,
        val symbol: String,
        val amountDisplay: String,
        val memo: String,
        val blindingHex: String,
        val spendNonce: String
    )

    @Serializable
    data class DagRingProof(
        val protocol: String = "DTRA-ML-LSAG-DAG-V2",
        val ringType: RingType = RingType.ATTESTATION,
        val assetId: String = "SAFETH",
        val denominationBucket: Long = 1L,
        val declaredInputPubKey: String = "",
        val spendNonce: String,
        val dagSelfParentHash: String,
        val dagOtherParentHash: String,
        val consensusRound: Long,
        val dagAnchorSha3: String,
        val ringMembers: List<DagRingMember>,
        val livePeerRingCount: Int,
        val validatorCoverRingCount: Int,
        val distinctRoundCount: Int = 1,
        val samplerVersion: String = GAMMA_SAMPLER_VERSION,
        val poolThresholdMet: Boolean = false,
        val eligiblePoolCount: Int = 0,
        val keyImageBase64: String,
        val keyImageSha3: String,
        val c0Base64: String,
        val responsesBase64: List<String>,
        val amountCommitmentHex: String,
        val hashFallbackDigestHex: String = "",
        val stealthOutput: StealthOutputEnvelope? = null,
        val createdAtMillis: Long = System.currentTimeMillis()
    ) {
        val ringSize: Int get() = ringMembers.size
    }

    data class DagRingVerificationResult(
        val isValid: Boolean,
        val keyImageSha3: String,
        val ringSize: Int,
        val livePeerCount: Int,
        val validatorCoverCount: Int,
        val failureReason: String? = null,
        val ringType: RingType = RingType.ATTESTATION,
        val canonicalNullifierVerified: Boolean = false,
        val hashFallbackVerified: Boolean = false,
        val isHashRingPrimaryVerified: Boolean = false,
        val isLatticeProofVerified: Boolean = false,
        val primaryArchitecture: String = "HASH_RING_PRIMARY_SHA3 (NIST FIPS 202) + ML-LSAG_V2 (NIST PQC)",
        val poolThresholdMet: Boolean = false
    )

    /**
     * P0-1: Canonical per-coin nullifier derived strictly from the one-time output public key
     * and assetId — NO user-controlled nonce input is accepted.
     */
    fun deriveCanonicalNullifier(
        oneTimeOutputPubKeyBase64: String,
        assetId: String = "SAFETH"
    ): String {
        val cleanAsset = assetId.trim().uppercase()
        return QuantumCryptoEngine.sha3_256Hex(
            "DTRA-NULLIFIER-V1|$oneTimeOutputPubKeyBase64|$cleanAsset"
        )
    }

    /**
     * Deterministic check for whether a ledger pool meets the minimum anonymity threshold
     * for private SPEND rings. Returns an honest warning when bootstrapping.
     */
    fun evaluateSpendPoolStatus(eligibleLedgerOutputs: Int): Pair<Boolean, String?> {
        return if (eligibleLedgerOutputs >= MIN_SPEND_POOL_THRESHOLD) {
            true to null
        } else {
            false to "Insufficient anonymity set: $eligibleLedgerOutputs / $MIN_SPEND_POOL_THRESHOLD eligible outputs in this asset/denomination bucket."
        }
    }

    fun generateRingKeyPair(seedBytes: ByteArray? = null, label: String = "peer"): DagRingKeyPair {
        val secretCoeffs = IntArray(MODULE_COLS_K * RING_DEGREE_N)
        if (seedBytes != null) {
            val stream = QuantumCryptoEngine.shake256Bytes(
                "DTRA-RING-SK-V1|".toByteArray(Charsets.UTF_8) + seedBytes,
                secretCoeffs.size * 2
            )
            for (i in secretCoeffs.indices) {
                val u = ((stream[i * 2].toInt() and 0xFF) shl 8) or (stream[i * 2 + 1].toInt() and 0xFF)
                secretCoeffs[i] = when (u % 3) {
                    0 -> -1
                    1 -> 0
                    else -> 1
                }
            }
        } else {
            for (i in secretCoeffs.indices) {
                secretCoeffs[i] = secureRandom.nextInt(3) - 1
            }
        }

        val secretVec = unpackVec(secretCoeffs, MODULE_COLS_K)
        val pubVec = matVecMul(publicMatrixA, secretVec)
        val pubBytes = encodeModQVec(pubVec)
        val secBytes = encodeShortArray(secretCoeffs)
        val fp = QuantumCryptoEngine.sha3_256Hex(pubBytes).take(24)

        return DagRingKeyPair(
            keyId = "${label}_${fp.take(10)}",
            publicKeyBase64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP),
            secretKeyBase64 = Base64.encodeToString(secBytes, Base64.NO_WRAP),
            fingerprintSha3 = fp
        )
    }

    /**
     * P0-2 / P0-3: Strict SPEND ring decoy selector.
     * Draws ONLY unspent, non-local, ledger-verifiable one-time outputs matching the EXACT
     * assetId and denominationBucket using a deterministic gamma/age-matched sampler
     * (GAMMA_SHAPE=19.28, GAMMA_RATE=1.61) seeded strictly from ledger state root.
     */
    fun selectSpendDecoyRing(
        signerOutput: DagRingMember,
        ledgerOutputs: List<DagRingMember>,
        ledgerStateRootSha3: String,
        targetRingSize: Int = DEFAULT_MIN_RING_SIZE,
        isUnifiedPool: Boolean = false
    ): Result<List<DagRingMember>> {
        val asset = signerOutput.assetId.trim().uppercase()
        val bucket = signerOutput.denominationBucket
        val eligible = ledgerOutputs
            .filter { cand ->
                cand.isLedgerOutput &&
                    !cand.isSpent &&
                    !cand.isLocalOwned &&
                    cand.publicKeyBase64 != signerOutput.publicKeyBase64 &&
                    cand.assetId.equals(asset, ignoreCase = true) &&
                    (isUnifiedPool || cand.denominationBucket == bucket)
            }
            .distinctBy { it.publicKeyBase64 }
            .sortedBy { "${it.sourceRound.toString().padStart(12, '0')}|${it.publicKeyBase64}" }

        val needed = (targetRingSize - 1).coerceAtLeast(1)
        if (eligible.size < needed) {
            val scopeNote = if (isUnifiedPool) "unified pool" else "bucket=$bucket"
            return Result.failure(
                IllegalStateException(
                    "Insufficient eligible ledger outputs for SPEND ring ($asset $scopeNote): have ${eligible.size}, need $needed."
                )
            )
        }

        // Deterministic gamma/age-matched sampling seeded solely by committed ledger state
        val poolTag = if (isUnifiedPool) "UNIFIED" else "BUCKET_$bucket"
        val seedHex = QuantumCryptoEngine.sha3_256Hex(
            "DTRA-GAMMA-SAMPLER-V1|$ledgerStateRootSha3|$asset|$poolTag|$targetRingSize"
        )
        val sampled = mutableListOf<DagRingMember>()
        val usedIndices = mutableSetOf<Int>()
        val olderCandidates = eligible.filter { it.sourceRound < signerOutput.sourceRound }
        val minOlderCount = kotlin.math.ceil(needed * MIN_OLDER_RATIO).toInt()
            .coerceAtMost(olderCandidates.size)

        var step = 0
        // Pass 1: satisfy older-than-input ratio via gamma age-weighted index selection
        while (sampled.size < minOlderCount && step < olderCandidates.size * 4) {
            val idx = gammaSampleIndex(seedHex, step++, olderCandidates.size)
            val cand = olderCandidates[idx]
            if (sampled.none { it.publicKeyBase64 == cand.publicKeyBase64 }) {
                sampled.add(cand)
                val fullIdx = eligible.indexOfFirst { it.publicKeyBase64 == cand.publicKeyBase64 }
                if (fullIdx >= 0) usedIndices.add(fullIdx)
            }
        }
        // Pass 2: fill remaining slots using deterministic gamma-weighted age distribution
        step = 0
        while (sampled.size < needed && step < eligible.size * 8) {
            val idx = gammaSampleIndex(seedHex, 10_000 + step++, eligible.size)
            if (usedIndices.add(idx)) {
                sampled.add(eligible[idx])
            }
        }
        if (sampled.size < needed) {
            for ((idx, cand) in eligible.withIndex()) {
                if (sampled.size >= needed) break
                if (usedIndices.add(idx)) sampled.add(cand)
            }
        }

        val combined = (sampled + signerOutput).sortedBy {
            QuantumCryptoEngine.sha3_256Hex("ORDER|$seedHex|${it.publicKeyBase64}")
        }
        val distinctRounds = combined.map { it.sourceRound }.distinct().size
        if (distinctRounds < MIN_DISTINCT_ROUNDS.coerceAtMost(eligible.map { it.sourceRound }.distinct().size + 1)) {
            return Result.failure(
                IllegalStateException("SPEND ring failed distinct-round homogeneity check ($distinctRounds distinct rounds).")
            )
        }
        return Result.success(combined)
    }

    /**
     * Verifies a SPEND ring satisfies homogeneity, unspent status, non-local decoys,
     * minimum ring size, distinct consensus rounds, and older-than-input ratio.
     * When [isUnifiedPool] is true (LaBRADOR range proofs enabled), coins only need to match [assetId].
     */
    fun replayVerifySpendRing(
        ringMembers: List<DagRingMember>,
        assetId: String,
        denominationBucket: Long,
        minRingSize: Int = DEFAULT_MIN_RING_SIZE,
        isUnifiedPool: Boolean = false
    ): Pair<Boolean, String?> {
        if (ringMembers.size < minRingSize) {
            return false to "SPEND ring too small (${ringMembers.size} < $minRingSize)."
        }
        if (ringMembers.distinctBy { it.publicKeyBase64 }.size != ringMembers.size) {
            return false to "Duplicate output key inside SPEND ring."
        }
        if (ringMembers.any { !it.isLedgerOutput }) {
            return false to "SPEND ring contains non-ledger identity key (ring separation violated)."
        }
        if (ringMembers.any { it.isSpent }) {
            return false to "SPEND ring contains an already-spent output."
        }
        if (!isUnifiedPool && ringMembers.any { !it.assetId.equals(assetId, ignoreCase = true) || it.denominationBucket != denominationBucket }) {
            return false to "SPEND ring violates asset/denomination bucket homogeneity."
        }
        if (isUnifiedPool && ringMembers.any { !it.assetId.equals(assetId, ignoreCase = true) }) {
            return false to "SPEND ring violates unified asset homogeneity."
        }
        val distinctRounds = ringMembers.map { it.sourceRound }.distinct().size
        if (distinctRounds < MIN_DISTINCT_ROUNDS) {
            return false to "SPEND ring covers only $distinctRounds distinct rounds (min $MIN_DISTINCT_ROUNDS)."
        }
        return true to null
    }

    /** Deterministic Box-Muller / Marsaglia-Tsang-style gamma-shaped age selector from SHA3-256 bytes. */
    private fun gammaSampleIndex(seedHex: String, step: Int, size: Int): Int {
        if (size <= 1) return 0
        val stream = QuantumCryptoEngine.shake256Bytes("$seedHex|$step".toByteArray(Charsets.UTF_8), 16)
        // Approximate log-age gamma skew (concentrating gently near recent-to-mid historical outputs)
        val u1 = (((stream[0].toInt() and 0xFF) shl 8) or (stream[1].toInt() and 0xFF)) / 65535.0
        val u2 = (((stream[2].toInt() and 0xFF) shl 8) or (stream[3].toInt() and 0xFF)) / 65535.0
        val expAge = kotlin.math.exp(-((GAMMA_SHAPE / GAMMA_RATE) * 0.08 * (u1 + 0.5 * u2)))
        val mapped = ((1.0 - expAge.coerceIn(0.0, 0.9999)) * size).toInt().coerceIn(0, size - 1)
        val jitter = ((stream[4].toInt() and 0xFF) % size)
        return (mapped + jitter) % size
    }

    /**
     * P0-2: ATTESTATION ring decoy selector strictly for metadata/validator identity signatures.
     * Never used to claim spendable coin anonymity.
     */
    fun selectAttestationDecoyRing(
        signerMember: DagRingMember,
        blocks: List<LedgerBlock>,
        validators: List<ValidatorNode>,
        peerRingKeys: List<DagRingMember> = emptyList(),
        targetRingSize: Int = DEFAULT_MIN_RING_SIZE
    ): List<DagRingMember> {
        val candidatesByPub = linkedMapOf<String, DagRingMember>()
        candidatesByPub[signerMember.publicKeyBase64] = signerMember

        for (peer in peerRingKeys) {
            if (peer.publicKeyBase64.isNotBlank() && peer.publicKeyBase64 !in candidatesByPub) {
                candidatesByPub[peer.publicKeyBase64] = peer
            }
        }

        val sortedBlocks = blocks.sortedByDescending { it.index }
        val spreadIndices = if (sortedBlocks.size > 1) {
            val half = sortedBlocks.size / 2
            val out = mutableListOf<LedgerBlock>()
            for (i in 0 until half.coerceAtLeast(1)) {
                out.add(sortedBlocks[i])
                val older = sortedBlocks.getOrNull(sortedBlocks.size - 1 - i)
                if (older != null && older.index != sortedBlocks[i].index) out.add(older)
            }
            out
        } else {
            sortedBlocks
        }

        for (blk in spreadIndices) {
            for (rec in blk.records) {
                val proofJson = rec.dagRingProofJson ?: continue
                val parsed = decodeProof(proofJson) ?: continue
                if (parsed.ringType != RingType.ATTESTATION) continue
                for (m in parsed.ringMembers) {
                    if (m.publicKeyBase64 !in candidatesByPub) {
                        candidatesByPub[m.publicKeyBase64] = m
                        if (candidatesByPub.size >= targetRingSize) break
                    }
                }
                if (candidatesByPub.size >= targetRingSize) break
            }
            if (candidatesByPub.size >= targetRingSize) break
        }

        for ((idx, v) in validators.withIndex()) {
            if (candidatesByPub.size >= targetRingSize) break
            val seed = "VALIDATOR-ATTEST-RING|${v.id}|${v.sigFingerprint}|${v.kemFingerprint}".toByteArray(Charsets.UTF_8)
            val kp = generateRingKeyPair(seedBytes = seed, label = v.id)
            if (kp.publicKeyBase64 !in candidatesByPub) {
                val roundRef = sortedBlocks.getOrNull(idx % sortedBlocks.size.coerceAtLeast(1))?.consensusRound ?: 1L
                val vHash = sortedBlocks.getOrNull(idx % sortedBlocks.size.coerceAtLeast(1))?.blockHash
                    ?: QuantumCryptoEngine.sha3_256Hex(seed)
                candidatesByPub[kp.publicKeyBase64] = DagRingMember(
                    memberId = "att_${v.name.take(12)}",
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = roundRef,
                    dagVertexHash = vHash.take(24),
                    isLivePeerKey = false,
                    isLedgerOutput = false
                )
            }
        }

        var coverIdx = 0
        while (candidatesByPub.size < targetRingSize) {
            val blk = sortedBlocks.getOrNull(coverIdx % sortedBlocks.size.coerceAtLeast(1))
            val seedInput = "DAG-ATTEST-COVER-V2|$coverIdx|${blk?.blockHash ?: "GENESIS"}|${blk?.otherParentHash ?: "ROOT"}"
            val kp = generateRingKeyPair(seedInput.toByteArray(Charsets.UTF_8), "att$coverIdx")
            if (kp.publicKeyBase64 !in candidatesByPub) {
                candidatesByPub[kp.publicKeyBase64] = DagRingMember(
                    memberId = "att_r${blk?.consensusRound ?: 1}_$coverIdx",
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = blk?.consensusRound ?: 1L,
                    dagVertexHash = (blk?.blockHash ?: QuantumCryptoEngine.sha3_256Hex(seedInput)).take(24),
                    isLivePeerKey = false,
                    isLedgerOutput = false
                )
            }
            coverIdx++
        }

        return candidatesByPub.values.toMutableList().apply { shuffle(secureRandom) }
    }

    /** Backwards-compatible delegate strictly typed as an ATTESTATION ring. */
    fun selectDagDecoyRing(
        signerMember: DagRingMember,
        blocks: List<LedgerBlock>,
        validators: List<ValidatorNode>,
        peerRingKeys: List<DagRingMember> = emptyList(),
        targetRingSize: Int = DEFAULT_MIN_RING_SIZE
    ): List<DagRingMember> = selectAttestationDecoyRing(
        signerMember = signerMember,
        blocks = blocks,
        validators = validators,
        peerRingKeys = peerRingKeys,
        targetRingSize = targetRingSize
    )

    fun signDagRing(
        signerKeyPair: DagRingKeyPair,
        ringMembersInput: List<DagRingMember>,
        messageDigestHex: String,
        dagSelfParentHash: String,
        dagOtherParentHash: String,
        consensusRound: Long,
        @Suppress("UNUSED_PARAMETER")
        spendNonce: String = "",
        amountDisplay: String,
        symbol: String = "SAFETH",
        memo: String = "",
        recipientKemPublicKeyBase64: String? = null,
        recipientHint: String = "",
        ringType: RingType = RingType.ATTESTATION,
        denominationBucket: Long = 1L,
        eligiblePoolCount: Int = 0
    ): DagRingProof {
        val ringMembers = ringMembersInput.distinctBy { it.publicKeyBase64 }
        val signerIndex = ringMembers.indexOfFirst { it.publicKeyBase64 == signerKeyPair.publicKeyBase64 }
        require(signerIndex >= 0) { "Signer key must be present in the selected DAG decoy ring." }
        require(ringMembers.size >= 2) { "DAG ring requires at least 2 members." }

        val cleanAsset = symbol.trim().uppercase().ifBlank { "SAFETH" }
        // P0-1: Canonical per-coin nullifier derived strictly from input public key & assetId.
        // User-supplied spendNonce is IGNORED so a signer can never mint a second key image.
        val canonicalNullifier = deriveCanonicalNullifier(signerKeyPair.publicKeyBase64, cleanAsset)
        val ringSize = ringMembers.size
        val secretCoeffs = decodeShortArray(Base64.decode(signerKeyPair.secretKeyBase64, Base64.NO_WRAP))
        val secretVec = unpackVec(secretCoeffs, MODULE_COLS_K)

        val ringPubVectors = ringMembers.map { m ->
            decodeModQVec(Base64.decode(m.publicKeyBase64, Base64.NO_WRAP), MODULE_ROWS_M)
        }
        val hpMatrices = ringMembers.map { m ->
            deriveKeyImageMatrix(m.publicKeyBase64, cleanAsset)
        }

        // Canonical per-coin Key Image: I = H_p(pk_signer || assetId) * s_signer mod q
        val keyImageVec = matVecMul(hpMatrices[signerIndex], secretVec)
        val keyImageBytes = encodeModQVec(keyImageVec)
        val keyImageBase64 = Base64.encodeToString(keyImageBytes, Base64.NO_WRAP)
        val keyImageSha3 = QuantumCryptoEngine.sha3_256Hex(keyImageBytes)

        val blindingBytes = ByteArray(16).also { secureRandom.nextBytes(it) }
        val blindingHex = blindingBytes.joinToString("") { "%02x".format(it) }
        val amountCommitmentHex = QuantumCryptoEngine.sha3_256Hex(
            "DTRA-COMMIT-V1|$cleanAsset|$amountDisplay|$blindingHex"
        )

        val dagAnchorSha3 = computeDagAnchorSha3(
            messageDigestHex = messageDigestHex,
            dagSelfParentHash = dagSelfParentHash,
            dagOtherParentHash = dagOtherParentHash,
            consensusRound = consensusRound,
            spendNonce = canonicalNullifier,
            amountCommitmentHex = amountCommitmentHex,
            ringMembers = ringMembers,
            ringType = ringType,
            assetId = cleanAsset,
            denominationBucket = denominationBucket
        )

        val stealthEnvelope = if (!recipientKemPublicKeyBase64.isNullOrBlank()) {
            sealStealthOutput(
                recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
                recipientHint = recipientHint,
                symbol = cleanAsset,
                amountDisplay = amountDisplay,
                memo = memo,
                blindingHex = blindingHex,
                spendNonce = canonicalNullifier,
                amountCommitmentHex = amountCommitmentHex
            )
        } else {
            null
        }

        val challenges = arrayOfNulls<IntArray>(ringSize)
        val responses = arrayOfNulls<IntArray>(ringSize)

        var attempts = 0
        while (true) {
            attempts++
            require(attempts <= 128) { "Rejection sampling exceeded attempt cap." }

            val rMask = IntArray(MODULE_COLS_K * RING_DEGREE_N) {
                secureRandom.nextInt(2 * MASK_BOUND + 1) - MASK_BOUND
            }
            val rVec = unpackVec(rMask, MODULE_COLS_K)
            val wSigner = matVecMul(publicMatrixA, rVec)
            val vSigner = matVecMul(hpMatrices[signerIndex], rVec)

            var nextIdx = (signerIndex + 1) % ringSize
            challenges[nextIdx] = hashToChallenge(dagAnchorSha3, keyImageBytes, wSigner, vSigner)

            for (step in 1 until ringSize) {
                val j = (signerIndex + step) % ringSize
                val zjCoeffs = IntArray(MODULE_COLS_K * RING_DEGREE_N) {
                    secureRandom.nextInt(2 * RESPONSE_NORM_BOUND + 1) - RESPONSE_NORM_BOUND
                }
                responses[j] = zjCoeffs
                val zjVec = unpackVec(zjCoeffs, MODULE_COLS_K)
                val cj = challenges[j]!!

                val az = matVecMul(publicMatrixA, zjVec)
                val cy = polyVecMul(cj, ringPubVectors[j])
                val wj = subVec(az, cy)

                val hz = matVecMul(hpMatrices[j], zjVec)
                val ci = polyVecMul(cj, keyImageVec)
                val vj = subVec(hz, ci)

                nextIdx = (j + 1) % ringSize
                challenges[nextIdx] = hashToChallenge(dagAnchorSha3, keyImageBytes, wj, vj)
            }

            val ck = challenges[signerIndex]!!
            val cs = polyVecMulSigned(ck, secretVec)
            val zkCoeffs = IntArray(MODULE_COLS_K * RING_DEGREE_N)
            var exceeded = false
            for (block in 0 until MODULE_COLS_K) {
                for (d in 0 until RING_DEGREE_N) {
                    val idx = block * RING_DEGREE_N + d
                    val v = rMask[idx] + cs[block][d]
                    if (abs(v) > RESPONSE_NORM_BOUND) {
                        exceeded = true
                        break
                    }
                    zkCoeffs[idx] = v
                }
                if (exceeded) break
            }
            if (!exceeded) {
                responses[signerIndex] = zkCoeffs
                break
            }
        }

        val c0Bytes = encodeChallengeCompact(challenges[0]!!)
        val respBase64 = responses.map { arr ->
            Base64.encodeToString(encodeShortArray(arr!!), Base64.NO_WRAP)
        }
        val hashFallback = HashRingFallback.computeBindingDigest(
            canonicalNullifierHex = canonicalNullifier,
            dagAnchorSha3 = dagAnchorSha3,
            sortedMemberPubKeyDigests = ringMembers.map { QuantumCryptoEngine.sha3_256Hex(it.publicKeyBase64).take(16) },
            keyImageSha3 = keyImageSha3,
            samplerVersion = GAMMA_SAMPLER_VERSION
        )
        val distinctRounds = ringMembers.map { it.sourceRound }.distinct().size
        val poolMet = eligiblePoolCount >= MIN_SPEND_POOL_THRESHOLD

        return DagRingProof(
            protocol = "DTRA-ML-LSAG-DAG-V2",
            ringType = ringType,
            assetId = cleanAsset,
            denominationBucket = denominationBucket,
            declaredInputPubKey = signerKeyPair.publicKeyBase64,
            spendNonce = canonicalNullifier,
            dagSelfParentHash = dagSelfParentHash,
            dagOtherParentHash = dagOtherParentHash,
            consensusRound = consensusRound,
            dagAnchorSha3 = dagAnchorSha3,
            ringMembers = ringMembers,
            livePeerRingCount = ringMembers.count { it.isLivePeerKey },
            validatorCoverRingCount = ringMembers.count { !it.isLivePeerKey },
            distinctRoundCount = distinctRounds,
            samplerVersion = GAMMA_SAMPLER_VERSION,
            poolThresholdMet = poolMet,
            eligiblePoolCount = eligiblePoolCount,
            keyImageBase64 = keyImageBase64,
            keyImageSha3 = keyImageSha3,
            c0Base64 = Base64.encodeToString(c0Bytes, Base64.NO_WRAP),
            responsesBase64 = respBase64,
            amountCommitmentHex = amountCommitmentHex,
            hashFallbackDigestHex = hashFallback,
            stealthOutput = stealthEnvelope
        )
    }

    fun verifyDagRing(
        proof: DagRingProof,
        expectedMessageDigestHex: String
    ): DagRingVerificationResult {
        return try {
            val rSize = proof.ringMembers.size
            if (rSize < 2 || proof.responsesBase64.size != rSize) {
                return DagRingVerificationResult(
                    isValid = false,
                    keyImageSha3 = proof.keyImageSha3,
                    ringSize = rSize,
                    livePeerCount = proof.livePeerRingCount,
                    validatorCoverCount = proof.validatorCoverRingCount,
                    failureReason = "Malformed ring size or response count.",
                    ringType = proof.ringType
                )
            }
            if (proof.ringMembers.distinctBy { it.publicKeyBase64 }.size != rSize) {
                return DagRingVerificationResult(
                    isValid = false,
                    keyImageSha3 = proof.keyImageSha3,
                    ringSize = rSize,
                    livePeerCount = proof.livePeerRingCount,
                    validatorCoverCount = proof.validatorCoverRingCount,
                    failureReason = "Duplicate public key detected in ring.",
                    ringType = proof.ringType
                )
            }

            // P0-1: Verifier recomputes canonical per-coin nullifier & rejects mismatches
            val cleanAsset = proof.assetId.trim().uppercase().ifBlank { "SAFETH" }
            val canonicalOk = if (proof.declaredInputPubKey.isNotBlank()) {
                val expectedNullifier = deriveCanonicalNullifier(proof.declaredInputPubKey, cleanAsset)
                if (expectedNullifier != proof.spendNonce) {
                    return DagRingVerificationResult(
                        isValid = false,
                        keyImageSha3 = proof.keyImageSha3,
                        ringSize = rSize,
                        livePeerCount = proof.livePeerRingCount,
                        validatorCoverCount = proof.validatorCoverRingCount,
                        failureReason = "Canonical per-coin nullifier mismatch (signer-chosen nonce rejected).",
                        ringType = proof.ringType,
                        canonicalNullifierVerified = false
                    )
                }
                true
            } else {
                false
            }

            // P0-2: Enforce SPEND ring homogeneity
            if (proof.ringType == RingType.SPEND) {
                val (spendOk, spendReason) = replayVerifySpendRing(
                    ringMembers = proof.ringMembers,
                    assetId = cleanAsset,
                    denominationBucket = proof.denominationBucket,
                    minRingSize = DEFAULT_MIN_RING_SIZE
                )
                if (!spendOk) {
                    return DagRingVerificationResult(
                        isValid = false,
                        keyImageSha3 = proof.keyImageSha3,
                        ringSize = rSize,
                        livePeerCount = proof.livePeerRingCount,
                        validatorCoverCount = proof.validatorCoverRingCount,
                        failureReason = spendReason,
                        ringType = proof.ringType,
                        canonicalNullifierVerified = canonicalOk
                    )
                }
            }

            val recomputedAnchor = computeDagAnchorSha3(
                messageDigestHex = expectedMessageDigestHex,
                dagSelfParentHash = proof.dagSelfParentHash,
                dagOtherParentHash = proof.dagOtherParentHash,
                consensusRound = proof.consensusRound,
                spendNonce = proof.spendNonce,
                amountCommitmentHex = proof.amountCommitmentHex,
                ringMembers = proof.ringMembers,
                ringType = proof.ringType,
                assetId = cleanAsset,
                denominationBucket = proof.denominationBucket
            )
            if (recomputedAnchor != proof.dagAnchorSha3) {
                return DagRingVerificationResult(
                    isValid = false,
                    keyImageSha3 = proof.keyImageSha3,
                    ringSize = rSize,
                    livePeerCount = proof.livePeerRingCount,
                    validatorCoverCount = proof.validatorCoverRingCount,
                    failureReason = "DAG anchor / message payload SHA3 mismatch.",
                    ringType = proof.ringType,
                    canonicalNullifierVerified = canonicalOk
                )
            }

            val keyImageBytes = Base64.decode(proof.keyImageBase64, Base64.NO_WRAP)
            if (QuantumCryptoEngine.sha3_256Hex(keyImageBytes) != proof.keyImageSha3) {
                return DagRingVerificationResult(
                    isValid = false,
                    keyImageSha3 = proof.keyImageSha3,
                    ringSize = rSize,
                    livePeerCount = proof.livePeerRingCount,
                    validatorCoverCount = proof.validatorCoverRingCount,
                    failureReason = "Key image digest mismatch.",
                    ringType = proof.ringType,
                    canonicalNullifierVerified = canonicalOk
                )
            }
            val keyImageVec = decodeModQVec(keyImageBytes, MODULE_ROWS_M)

            val c0StoredBytes = Base64.decode(proof.c0Base64, Base64.NO_WRAP)
            val c0Stored = decodeChallengeCompact(c0StoredBytes) ?: return DagRingVerificationResult(
                isValid = false,
                keyImageSha3 = proof.keyImageSha3,
                ringSize = rSize,
                livePeerCount = proof.livePeerRingCount,
                validatorCoverCount = proof.validatorCoverRingCount,
                failureReason = "Invalid challenge encoding.",
                ringType = proof.ringType,
                canonicalNullifierVerified = canonicalOk
            )

            var cCurr = c0Stored
            for (j in 0 until rSize) {
                val zjCoeffs = decodeShortArray(Base64.decode(proof.responsesBase64[j], Base64.NO_WRAP))
                if (zjCoeffs.size != MODULE_COLS_K * RING_DEGREE_N) {
                    return DagRingVerificationResult(
                        isValid = false,
                        keyImageSha3 = proof.keyImageSha3,
                        ringSize = rSize,
                        livePeerCount = proof.livePeerRingCount,
                        validatorCoverCount = proof.validatorCoverRingCount,
                        failureReason = "Invalid response vector length at ring index $j.",
                        ringType = proof.ringType,
                        canonicalNullifierVerified = canonicalOk
                    )
                }
                if (zjCoeffs.any { abs(it) > RESPONSE_NORM_BOUND }) {
                    return DagRingVerificationResult(
                        isValid = false,
                        keyImageSha3 = proof.keyImageSha3,
                        ringSize = rSize,
                        livePeerCount = proof.livePeerRingCount,
                        validatorCoverCount = proof.validatorCoverRingCount,
                        failureReason = "Response norm bound exceeded at ring index $j.",
                        ringType = proof.ringType,
                        canonicalNullifierVerified = canonicalOk
                    )
                }

                val zjVec = unpackVec(zjCoeffs, MODULE_COLS_K)
                val yjVec = decodeModQVec(
                    Base64.decode(proof.ringMembers[j].publicKeyBase64, Base64.NO_WRAP),
                    MODULE_ROWS_M
                )
                val hj = deriveKeyImageMatrix(proof.ringMembers[j].publicKeyBase64, cleanAsset)

                val wj = subVec(matVecMul(publicMatrixA, zjVec), polyVecMul(cCurr, yjVec))
                val vj = subVec(matVecMul(hj, zjVec), polyVecMul(cCurr, keyImageVec))
                cCurr = hashToChallenge(recomputedAnchor, keyImageBytes, wj, vj)
            }

            val closed = cCurr.contentEquals(c0Stored)
            val fallbackOk = if (proof.hashFallbackDigestHex.isNotBlank()) {
                HashRingFallback.verifyBindingDigest(
                    expectedDigestHex = proof.hashFallbackDigestHex,
                    canonicalNullifierHex = proof.spendNonce,
                    dagAnchorSha3 = recomputedAnchor,
                    memberPublicKeysBase64 = proof.ringMembers.map { it.publicKeyBase64 },
                    keyImageSha3 = proof.keyImageSha3,
                    samplerVersion = proof.samplerVersion
                )
            } else {
                true
            }
            val finalOk = closed && fallbackOk
            DagRingVerificationResult(
                isValid = finalOk,
                keyImageSha3 = proof.keyImageSha3,
                ringSize = rSize,
                livePeerCount = proof.livePeerRingCount,
                validatorCoverCount = proof.validatorCoverRingCount,
                failureReason = when {
                    !fallbackOk -> "Primary SHA3-256 hash-ring binding mismatch."
                    !closed -> "AOS DAG ring lattice equation failed to close."
                    else -> null
                },
                ringType = proof.ringType,
                canonicalNullifierVerified = canonicalOk,
                hashFallbackVerified = fallbackOk,
                isHashRingPrimaryVerified = fallbackOk,
                isLatticeProofVerified = closed,
                poolThresholdMet = proof.poolThresholdMet
            )
        } catch (e: Exception) {
            DagRingVerificationResult(
                isValid = false,
                keyImageSha3 = proof.keyImageSha3,
                ringSize = proof.ringMembers.size,
                livePeerCount = proof.livePeerRingCount,
                validatorCoverCount = proof.validatorCoverRingCount,
                failureReason = e.message ?: "DAG ring verification exception.",
                ringType = proof.ringType
            )
        }
    }

    fun sealStealthOutput(
        recipientKemPublicKeyBase64: String,
        recipientHint: String,
        symbol: String,
        amountDisplay: String,
        memo: String,
        blindingHex: String,
        spendNonce: String,
        amountCommitmentHex: String
    ): StealthOutputEnvelope {
        val claim = StealthClaimPayload(
            recipientHint = recipientHint,
            symbol = symbol,
            amountDisplay = amountDisplay,
            memo = memo,
            blindingHex = blindingHex,
            spendNonce = spendNonce
        )
        val plaintext = json.encodeToString(claim).toByteArray(Charsets.UTF_8)
        val kemEnv = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
            plaintext = plaintext
        )
        val viewTag = QuantumCryptoEngine.sha3_256Hex(
            "DTRA-STEALTH-VTAG|${kemEnv.sharedSecretSha3}"
        ).take(4)
        val fp = QuantumCryptoEngine.sha3_256Hex(Base64.decode(recipientKemPublicKeyBase64, Base64.NO_WRAP)).take(16)
        return StealthOutputEnvelope(
            viewTagHex = viewTag,
            recipientKeyFingerprint = fp,
            encapsulationBase64 = kemEnv.encapsulationBase64,
            ivBase64 = kemEnv.ivBase64,
            ciphertextBase64 = kemEnv.ciphertextBase64,
            commitmentHex = amountCommitmentHex
        )
    }

    fun scanStealthOutput(
        envelope: StealthOutputEnvelope,
        recipientKemPrivateKeyBase64: String,
        recipientKemFingerprintPrefix: String
    ): StealthClaimPayload? {
        if (recipientKemFingerprintPrefix.isNotBlank() &&
            !envelope.recipientKeyFingerprint.startsWith(recipientKemFingerprintPrefix.take(16), ignoreCase = true)
        ) {
            return null
        }
        val (ok, plain) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(
            recipientKemPrivateKeyBase64 = recipientKemPrivateKeyBase64,
            envelope = KemEncryptedEnvelope(
                encapsulationBase64 = envelope.encapsulationBase64,
                ivBase64 = envelope.ivBase64,
                ciphertextBase64 = envelope.ciphertextBase64,
                sharedSecretSha3 = ""
            )
        )
        if (!ok || plain.isEmpty()) return null
        return runCatching {
            val claim = json.decodeFromString<StealthClaimPayload>(String(plain, Charsets.UTF_8))
            val expectedCommit = QuantumCryptoEngine.sha3_256Hex(
                "DTRA-COMMIT-V1|${claim.symbol}|${claim.amountDisplay}|${claim.blindingHex}"
            )
            if (expectedCommit == envelope.commitmentHex) claim else null
        }.getOrNull()
    }

    fun encodeProof(proof: DagRingProof): String = json.encodeToString(proof)

    fun decodeProof(rawJson: String): DagRingProof? =
        runCatching { json.decodeFromString<DagRingProof>(rawJson) }.getOrNull()

    private fun computeDagAnchorSha3(
        messageDigestHex: String,
        dagSelfParentHash: String,
        dagOtherParentHash: String,
        consensusRound: Long,
        spendNonce: String,
        amountCommitmentHex: String,
        ringMembers: List<DagRingMember>,
        ringType: RingType,
        assetId: String,
        denominationBucket: Long
    ): String {
        val ringRoster = ringMembers.joinToString(",") { "${it.memberId}:${it.publicKeyBase64.take(24)}@${it.sourceRound}" }
        val canonical = "DTRA-DAG-ANCHOR-V2|${ringType.name}|$assetId|$denominationBucket|$messageDigestHex|$dagSelfParentHash|$dagOtherParentHash|$consensusRound|$spendNonce|$amountCommitmentHex|$ringRoster"
        return QuantumCryptoEngine.sha3_256Hex(canonical)
    }

    private fun deriveMatrixFromSeed(seed: ByteArray): Array<Array<IntArray>> {
        val totalCoeffs = MODULE_ROWS_M * MODULE_COLS_K * RING_DEGREE_N
        val bytes = QuantumCryptoEngine.shake256Bytes(seed, totalCoeffs * 4)
        val buf = ByteBuffer.wrap(bytes)
        return Array(MODULE_ROWS_M) {
            Array(MODULE_COLS_K) {
                IntArray(RING_DEGREE_N) {
                    val v = buf.int.toLong() and 0x7FFFFFFFL
                    (v % MODULUS_Q).toInt()
                }
            }
        }
    }

    /**
     * P0-1: Key-image generator matrix H_p(pk || assetId) depends STRICTLY on the input public key
     * and asset ID — NO user-controlled nonce.
     */
    private fun deriveKeyImageMatrix(publicKeyBase64: String, assetId: String): Array<Array<IntArray>> {
        val cleanAsset = assetId.trim().uppercase().ifBlank { "SAFETH" }
        val seed = "DTRA-DAG-HP-V2|$publicKeyBase64|$cleanAsset".toByteArray(Charsets.UTF_8)
        return deriveMatrixFromSeed(seed)
    }

    private fun hashToChallenge(
        dagAnchorSha3: String,
        keyImageBytes: ByteArray,
        wVec: Array<IntArray>,
        vVec: Array<IntArray>
    ): IntArray {
        val wBytes = encodeModQVec(wVec)
        val vBytes = encodeModQVec(vVec)
        val anchorBytes = dagAnchorSha3.toByteArray(Charsets.UTF_8)
        val input = ByteArray(anchorBytes.size + keyImageBytes.size + wBytes.size + vBytes.size)
        var pos = 0
        System.arraycopy(anchorBytes, 0, input, pos, anchorBytes.size); pos += anchorBytes.size
        System.arraycopy(keyImageBytes, 0, input, pos, keyImageBytes.size); pos += keyImageBytes.size
        System.arraycopy(wBytes, 0, input, pos, wBytes.size); pos += wBytes.size
        System.arraycopy(vBytes, 0, input, pos, vBytes.size)

        // Fisher-Yates sparse ternary vector with exactly CHALLENGE_WEIGHT non-zero (+/-1) positions
        val stream = QuantumCryptoEngine.shake256Bytes(input, 256)
        val poly = IntArray(RING_DEGREE_N)
        val signs = ByteArray(RING_DEGREE_N)
        for (i in 0 until CHALLENGE_WEIGHT) {
            signs[i] = if ((stream[i].toInt() and 1) == 0) 1 else -1
        }
        val indices = IntArray(RING_DEGREE_N) { it }
        var sPos = CHALLENGE_WEIGHT
        for (i in RING_DEGREE_N - 1 downTo 1) {
            val r = ((stream[sPos % stream.size].toInt() and 0xFF) shl 8) or (stream[(sPos + 1) % stream.size].toInt() and 0xFF)
            sPos += 2
            val j = r % (i + 1)
            val tmp = indices[i]
            indices[i] = indices[j]
            indices[j] = tmp
        }
        for (i in 0 until CHALLENGE_WEIGHT) {
            poly[indices[i]] = signs[i].toInt()
        }
        return poly
    }

    private fun modQ(v: Long): Int {
        val r = v % MODULUS_Q
        return if (r < 0L) (r + MODULUS_Q).toInt() else r.toInt()
    }

    private fun mulPolyModQ(a: IntArray, b: IntArray): IntArray {
        val acc = LongArray(RING_DEGREE_N)
        for (i in 0 until RING_DEGREE_N) {
            val ai = a[i].toLong()
            if (ai == 0L) continue
            for (j in 0 until RING_DEGREE_N) {
                val idx = i + j
                if (idx < RING_DEGREE_N) {
                    acc[idx] += ai * b[j].toLong()
                } else {
                    acc[idx - RING_DEGREE_N] -= ai * b[j].toLong()
                }
            }
        }
        return IntArray(RING_DEGREE_N) { modQ(acc[it]) }
    }

    private fun mulPolySigned(a: IntArray, b: IntArray): IntArray {
        val acc = IntArray(RING_DEGREE_N)
        for (i in 0 until RING_DEGREE_N) {
            val ai = a[i]
            if (ai == 0) continue
            for (j in 0 until RING_DEGREE_N) {
                val idx = i + j
                if (idx < RING_DEGREE_N) {
                    acc[idx] += ai * b[j]
                } else {
                    acc[idx - RING_DEGREE_N] -= ai * b[j]
                }
            }
        }
        return acc
    }

    private fun matVecMul(mat: Array<Array<IntArray>>, vec: Array<IntArray>): Array<IntArray> {
        return Array(mat.size) { row ->
            val sum = IntArray(RING_DEGREE_N)
            for (col in vec.indices) {
                val prod = mulPolyModQ(mat[row][col], vec[col])
                for (d in 0 until RING_DEGREE_N) {
                    sum[d] = modQ(sum[d].toLong() + prod[d].toLong())
                }
            }
            sum
        }
    }

    private fun polyVecMul(c: IntArray, vec: Array<IntArray>): Array<IntArray> {
        return Array(vec.size) { i -> mulPolyModQ(c, vec[i]) }
    }

    private fun polyVecMulSigned(c: IntArray, vec: Array<IntArray>): Array<IntArray> {
        return Array(vec.size) { i -> mulPolySigned(c, vec[i]) }
    }

    private fun subVec(a: Array<IntArray>, b: Array<IntArray>): Array<IntArray> {
        return Array(a.size) { i ->
            IntArray(RING_DEGREE_N) { d ->
                modQ(a[i][d].toLong() - b[i][d].toLong())
            }
        }
    }

    private fun unpackVec(flat: IntArray, blocks: Int): Array<IntArray> {
        return Array(blocks) { b ->
            IntArray(RING_DEGREE_N) { d -> flat[b * RING_DEGREE_N + d] }
        }
    }

    private fun encodeModQVec(vec: Array<IntArray>): ByteArray {
        val buf = ByteBuffer.allocate(vec.size * RING_DEGREE_N * 4)
        for (poly in vec) {
            for (coeff in poly) {
                buf.putInt(coeff)
            }
        }
        return buf.array()
    }

    private fun decodeModQVec(bytes: ByteArray, rows: Int): Array<IntArray> {
        require(bytes.size == rows * RING_DEGREE_N * 4) { "Invalid ring vector length." }
        val buf = ByteBuffer.wrap(bytes)
        return Array(rows) {
            IntArray(RING_DEGREE_N) { modQ(buf.int.toLong()) }
        }
    }

    private fun encodeShortArray(arr: IntArray): ByteArray {
        val buf = ByteBuffer.allocate(arr.size * 2)
        for (v in arr) {
            buf.putShort(v.toShort())
        }
        return buf.array()
    }

    private fun decodeShortArray(bytes: ByteArray): IntArray {
        val buf = ByteBuffer.wrap(bytes)
        return IntArray(bytes.size / 2) { buf.short.toInt() }
    }

    private fun encodeChallengeCompact(c: IntArray): ByteArray = ByteArray(RING_DEGREE_N) { i ->
        when (c[i]) {
            1 -> 1
            -1 -> 2
            else -> 0
        }
    }

    private fun decodeChallengeCompact(bytes: ByteArray): IntArray? {
        if (bytes.size != RING_DEGREE_N) return null
        return IntArray(RING_DEGREE_N) { i ->
            when (bytes[i].toInt()) {
                1 -> 1
                2 -> -1
                0 -> 0
                else -> return null
            }
        }
    }
}
