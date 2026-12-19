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
 * Designed specifically for DTRA's blockless DAG ledger:
 *  - Post-quantum hardness based on Module-SIS / Module-RLWE (q = 8380417, n = 64, m = 2, k = 3).
 *  - Statistical zero-knowledge via rejection sampling on masked responses ||z_j||_inf <= 32739.
 *  - Linkable Key Image I = H_p(pk_signer || spendNonce) * s_signer mod q blocks double-spends of
 *    the same UTXO/nonce while keeping distinct spends unlinkable.
 *  - Dynamic cross-round DAG decoy selection draws ring members across parallel/non-adjacent rounds
 *    and binds selfParentHash + otherParentHash + consensusRound directly into the Fiat-Shamir ring.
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
    const val DEFAULT_MIN_RING_SIZE = 11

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
        val isLivePeerKey: Boolean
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
        val protocol: String = "DTRA-ML-LSAG-DAG-V1",
        val spendNonce: String,
        val dagSelfParentHash: String,
        val dagOtherParentHash: String,
        val consensusRound: Long,
        val dagAnchorSha3: String,
        val ringMembers: List<DagRingMember>,
        val livePeerRingCount: Int,
        val validatorCoverRingCount: Int,
        val keyImageBase64: String,
        val keyImageSha3: String,
        val c0Base64: String,
        val responsesBase64: List<String>,
        val amountCommitmentHex: String,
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
        val failureReason: String? = null
    )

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
     * Selects topologically spread decoys from distinct historical/parallel DAG rounds + known
     * peers and validators so ring analysis cannot narrow down the signer to recent tip vertices.
     */
    fun selectDagDecoyRing(
        signerMember: DagRingMember,
        blocks: List<LedgerBlock>,
        validators: List<ValidatorNode>,
        peerRingKeys: List<DagRingMember> = emptyList(),
        targetRingSize: Int = DEFAULT_MIN_RING_SIZE
    ): List<DagRingMember> {
        val candidatesByPub = linkedMapOf<String, DagRingMember>()
        candidatesByPub[signerMember.publicKeyBase64] = signerMember

        // 1. Pull real peer ring keys
        for (peer in peerRingKeys) {
            if (peer.publicKeyBase64.isNotBlank() && peer.publicKeyBase64 !in candidatesByPub) {
                candidatesByPub[peer.publicKeyBase64] = peer
            }
        }

        // 2. Harvest historical ring members embedded in prior non-adjacent DAG rounds
        val sortedBlocks = blocks.sortedByDescending { it.index }
        val spreadIndices = if (sortedBlocks.size > 1) {
            // Interleave recent + older DAG rounds for cross-branch entropy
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

        // 3. Derive deterministic validator-anchored ring keys from validator PQC public keys
        //    so even on a small local P2P cluster, ring size reaches >= targetRingSize transparently.
        for ((idx, v) in validators.withIndex()) {
            if (candidatesByPub.size >= targetRingSize) break
            val seed = "VALIDATOR-RING|${v.id}|${v.sigFingerprint}|${v.kemFingerprint}".toByteArray(Charsets.UTF_8)
            val kp = generateRingKeyPair(seedBytes = seed, label = v.id)
            if (kp.publicKeyBase64 !in candidatesByPub) {
                val roundRef = sortedBlocks.getOrNull(idx % sortedBlocks.size.coerceAtLeast(1))?.consensusRound ?: 1L
                val vHash = sortedBlocks.getOrNull(idx % sortedBlocks.size.coerceAtLeast(1))?.blockHash
                    ?: QuantumCryptoEngine.sha3_256Hex(seed)
                candidatesByPub[kp.publicKeyBase64] = DagRingMember(
                    memberId = "val_${v.name.take(12)}",
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = roundRef,
                    dagVertexHash = vHash.take(24),
                    isLivePeerKey = false
                )
            }
        }

        // 4. Deterministic DAG round cover decoys if fewer than targetRingSize validators exist
        var coverIdx = 0
        while (candidatesByPub.size < targetRingSize) {
            val blk = sortedBlocks.getOrNull(coverIdx % sortedBlocks.size.coerceAtLeast(1))
            val seedInput = "DAG-COVER-V1|$coverIdx|${blk?.blockHash ?: "GENESIS"}|${blk?.otherParentHash ?: "ROOT"}"
            val kp = generateRingKeyPair(seedInput.toByteArray(Charsets.UTF_8), "dag$coverIdx")
            if (kp.publicKeyBase64 !in candidatesByPub) {
                candidatesByPub[kp.publicKeyBase64] = DagRingMember(
                    memberId = "dag_r${blk?.consensusRound ?: 1}_$coverIdx",
                    publicKeyBase64 = kp.publicKeyBase64,
                    sourceRound = blk?.consensusRound ?: 1L,
                    dagVertexHash = (blk?.blockHash ?: QuantumCryptoEngine.sha3_256Hex(seedInput)).take(24),
                    isLivePeerKey = false
                )
            }
            coverIdx++
        }

        // Shuffle ring uniformly with CSPRNG so signer index is uniformly random in 0..R-1
        return candidatesByPub.values.toMutableList().apply { shuffle(secureRandom) }
    }

    fun signDagRing(
        signerKeyPair: DagRingKeyPair,
        ringMembersInput: List<DagRingMember>,
        messageDigestHex: String,
        dagSelfParentHash: String,
        dagOtherParentHash: String,
        consensusRound: Long,
        spendNonce: String,
        amountDisplay: String,
        symbol: String = "SAFETH",
        memo: String = "",
        recipientKemPublicKeyBase64: String? = null,
        recipientHint: String = ""
    ): DagRingProof {
        val ringMembers = ringMembersInput.distinctBy { it.publicKeyBase64 }
        val signerIndex = ringMembers.indexOfFirst { it.publicKeyBase64 == signerKeyPair.publicKeyBase64 }
        require(signerIndex >= 0) { "Signer key must be present in the selected DAG decoy ring." }
        require(ringMembers.size >= 2) { "DAG ring requires at least 2 members." }

        val ringSize = ringMembers.size
        val secretCoeffs = decodeShortArray(Base64.decode(signerKeyPair.secretKeyBase64, Base64.NO_WRAP))
        val secretVec = unpackVec(secretCoeffs, MODULE_COLS_K)

        val ringPubVectors = ringMembers.map { m ->
            decodeModQVec(Base64.decode(m.publicKeyBase64, Base64.NO_WRAP), MODULE_ROWS_M)
        }
        val hpMatrices = ringMembers.map { m ->
            deriveKeyImageMatrix(m.publicKeyBase64, spendNonce)
        }

        // Key Image I = H_p(pk_signer || spendNonce) * s_signer mod q
        val keyImageVec = matVecMul(hpMatrices[signerIndex], secretVec)
        val keyImageBytes = encodeModQVec(keyImageVec)
        val keyImageBase64 = Base64.encodeToString(keyImageBytes, Base64.NO_WRAP)
        val keyImageSha3 = QuantumCryptoEngine.sha3_256Hex(keyImageBytes)

        val blindingBytes = ByteArray(16).also { secureRandom.nextBytes(it) }
        val blindingHex = blindingBytes.joinToString("") { "%02x".format(it) }
        val amountCommitmentHex = QuantumCryptoEngine.sha3_256Hex(
            "DTRA-COMMIT-V1|$symbol|$amountDisplay|$blindingHex"
        )

        val dagAnchorSha3 = computeDagAnchorSha3(
            messageDigestHex = messageDigestHex,
            dagSelfParentHash = dagSelfParentHash,
            dagOtherParentHash = dagOtherParentHash,
            consensusRound = consensusRound,
            spendNonce = spendNonce,
            amountCommitmentHex = amountCommitmentHex,
            ringMembers = ringMembers
        )

        // Precompute stealth output if recipient ML-KEM-768 key is known
        val stealthEnvelope = if (!recipientKemPublicKeyBase64.isNullOrBlank()) {
            sealStealthOutput(
                recipientKemPublicKeyBase64 = recipientKemPublicKeyBase64,
                recipientHint = recipientHint,
                symbol = symbol,
                amountDisplay = amountDisplay,
                memo = memo,
                blindingHex = blindingHex,
                spendNonce = spendNonce,
                amountCommitmentHex = amountCommitmentHex
            )
        } else {
            null
        }

        // AOS sequential challenge loop with statistical-ZK rejection sampling
        val challenges = arrayOfNulls<IntArray>(ringSize)
        val responses = arrayOfNulls<IntArray>(ringSize)

        var attempts = 0
        while (true) {
            attempts++
            require(attempts <= 128) { "Rejection sampling exceeded attempt cap." }

            // 1. Sample signer mask r_k in [-MASK_BOUND, MASK_BOUND]
            val rMask = IntArray(MODULE_COLS_K * RING_DEGREE_N) {
                secureRandom.nextInt(2 * MASK_BOUND + 1) - MASK_BOUND
            }
            val rVec = unpackVec(rMask, MODULE_COLS_K)
            val wSigner = matVecMul(publicMatrixA, rVec)
            val vSigner = matVecMul(hpMatrices[signerIndex], rVec)

            var nextIdx = (signerIndex + 1) % ringSize
            challenges[nextIdx] = hashToChallenge(dagAnchorSha3, keyImageBytes, wSigner, vSigner)

            // 2. Walk the ring around decoys j != signerIndex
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

            // 3. Close the loop at signerIndex: z_k = r_k + c_k * s_k (checked over Z for ||z_k||_inf <= B)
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

        return DagRingProof(
            spendNonce = spendNonce,
            dagSelfParentHash = dagSelfParentHash,
            dagOtherParentHash = dagOtherParentHash,
            consensusRound = consensusRound,
            dagAnchorSha3 = dagAnchorSha3,
            ringMembers = ringMembers,
            livePeerRingCount = ringMembers.count { it.isLivePeerKey },
            validatorCoverRingCount = ringMembers.count { !it.isLivePeerKey },
            keyImageBase64 = keyImageBase64,
            keyImageSha3 = keyImageSha3,
            c0Base64 = Base64.encodeToString(c0Bytes, Base64.NO_WRAP),
            responsesBase64 = respBase64,
            amountCommitmentHex = amountCommitmentHex,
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
                    failureReason = "Malformed ring size or response count."
                )
            }
            if (proof.ringMembers.distinctBy { it.publicKeyBase64 }.size != rSize) {
                return DagRingVerificationResult(
                    isValid = false,
                    keyImageSha3 = proof.keyImageSha3,
                    ringSize = rSize,
                    livePeerCount = proof.livePeerRingCount,
                    validatorCoverCount = proof.validatorCoverRingCount,
                    failureReason = "Duplicate public key detected in ring."
                )
            }

            val recomputedAnchor = computeDagAnchorSha3(
                messageDigestHex = expectedMessageDigestHex,
                dagSelfParentHash = proof.dagSelfParentHash,
                dagOtherParentHash = proof.dagOtherParentHash,
                consensusRound = proof.consensusRound,
                spendNonce = proof.spendNonce,
                amountCommitmentHex = proof.amountCommitmentHex,
                ringMembers = proof.ringMembers
            )
            if (recomputedAnchor != proof.dagAnchorSha3) {
                return DagRingVerificationResult(
                    isValid = false,
                    keyImageSha3 = proof.keyImageSha3,
                    ringSize = rSize,
                    livePeerCount = proof.livePeerRingCount,
                    validatorCoverCount = proof.validatorCoverRingCount,
                    failureReason = "DAG anchor / message payload SHA3 mismatch."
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
                    failureReason = "Key image digest mismatch."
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
                failureReason = "Invalid challenge encoding."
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
                        failureReason = "Invalid response vector length at ring index $j."
                    )
                }
                if (zjCoeffs.any { abs(it) > RESPONSE_NORM_BOUND }) {
                    return DagRingVerificationResult(
                        isValid = false,
                        keyImageSha3 = proof.keyImageSha3,
                        ringSize = rSize,
                        livePeerCount = proof.livePeerRingCount,
                        validatorCoverCount = proof.validatorCoverRingCount,
                        failureReason = "Response norm bound exceeded at ring index $j."
                    )
                }

                val zjVec = unpackVec(zjCoeffs, MODULE_COLS_K)
                val yjVec = decodeModQVec(
                    Base64.decode(proof.ringMembers[j].publicKeyBase64, Base64.NO_WRAP),
                    MODULE_ROWS_M
                )
                val hj = deriveKeyImageMatrix(proof.ringMembers[j].publicKeyBase64, proof.spendNonce)

                val wj = subVec(matVecMul(publicMatrixA, zjVec), polyVecMul(cCurr, yjVec))
                val vj = subVec(matVecMul(hj, zjVec), polyVecMul(cCurr, keyImageVec))
                cCurr = hashToChallenge(recomputedAnchor, keyImageBytes, wj, vj)
            }

            val closed = cCurr.contentEquals(c0Stored)
            DagRingVerificationResult(
                isValid = closed,
                keyImageSha3 = proof.keyImageSha3,
                ringSize = rSize,
                livePeerCount = proof.livePeerRingCount,
                validatorCoverCount = proof.validatorCoverRingCount,
                failureReason = if (closed) null else "AOS DAG ring signature equation failed to close."
            )
        } catch (e: Exception) {
            DagRingVerificationResult(
                isValid = false,
                keyImageSha3 = proof.keyImageSha3,
                ringSize = proof.ringMembers.size,
                livePeerCount = proof.livePeerRingCount,
                validatorCoverCount = proof.validatorCoverRingCount,
                failureReason = e.message ?: "DAG ring verification exception."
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
        ringMembers: List<DagRingMember>
    ): String {
        val ringRoster = ringMembers.joinToString(",") { "${it.memberId}:${it.publicKeyBase64.take(24)}@${it.sourceRound}" }
        val canonical = "DTRA-DAG-ANCHOR-V1|$messageDigestHex|$dagSelfParentHash|$dagOtherParentHash|$consensusRound|$spendNonce|$amountCommitmentHex|$ringRoster"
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

    private fun deriveKeyImageMatrix(publicKeyBase64: String, spendNonce: String): Array<Array<IntArray>> {
        val seed = "DTRA-DAG-HP-V1|$publicKeyBase64|$spendNonce".toByteArray(Charsets.UTF_8)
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
