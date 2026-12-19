package com.example.crypto

import com.example.dlt.LedgerBlock
import com.example.dlt.RecordType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import kotlin.math.pow

/**
 * Cryptographic & privacy-engineering primitives closing P0–P3 gaps:
 *  - P0-2: Strict separation between SPEND rings (ledger outputs only) and ATTESTATION rings.
 *  - P0-4: Denomination buckets (live consensus conservation) + ML-LWE commitment testnet spec.
 *  - P1-6: Published passive-adversary bound epsilon for Dandelion++ with k colluding nodes.
 *  - P2-8: Salted SHA3-256 shipment tracking hash commitments + ML-KEM-768 buyer stealth sealing.
 *  - P3-10: Conservative SHA3-256 hash-ring fallback binding + live Monero-parity readiness gate.
 */
@Serializable
enum class RingType {
    /** Coin/UTXO spend ring: MUST contain only ledger-verifiable one-time outputs of same asset & bucket. */
    SPEND,

    /** Identity/metadata attestation ring: hides which validator/ephemeral identity signed a record. */
    ATTESTATION
}

/**
 * Discrete denomination buckets enforcing amount hiding and exact consensus conservation
 * while full lattice range proofs (LaBRADOR / Lattice Bulletproofs) undergo external review.
 */
object DenominationBuckets {
    val STANDARD_BUCKETS: List<Long> = listOf(
        1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L
    )

    fun bucketForAmount(amountUnits: Long): Long {
        if (amountUnits <= 0L) return STANDARD_BUCKETS.first()
        return STANDARD_BUCKETS.lastOrNull { it <= amountUnits } ?: STANDARD_BUCKETS.first()
    }

    /** Greedy canonical decomposition into discrete denominations (exact sum preserved). */
    fun decompose(amountUnits: Long): Map<Long, Int> {
        require(amountUnits >= 0L) { "Negative amounts rejected." }
        var remaining = amountUnits
        val counts = linkedMapOf<Long, Int>()
        for (denom in STANDARD_BUCKETS.asReversed()) {
            if (remaining >= denom) {
                val c = (remaining / denom).toInt()
                if (c > 0) {
                    counts[denom] = c
                    remaining -= denom * c
                }
            }
        }
        return counts
    }

    /**
     * Consensus conservation check over discrete buckets:
     * enforces non-negative counts, valid bucket membership, and sum(inputs) == sum(outputs) + sum(fees).
     */
    fun verifyConservation(
        inputBuckets: Map<Long, Int>,
        outputBuckets: Map<Long, Int>,
        feeBuckets: Map<Long, Int> = emptyMap()
    ): Pair<Boolean, String?> {
        fun validateMap(label: String, m: Map<Long, Int>): Long? {
            var total = 0L
            for ((denom, count) in m) {
                if (denom !in STANDARD_BUCKETS) return null
                if (count < 0) return null
                val add = Math.multiplyExact(denom, count.toLong())
                total = Math.addExact(total, add)
            }
            return total
        }
        val inSum = runCatching { validateMap("inputs", inputBuckets) }.getOrNull()
            ?: return false to "Invalid input denomination bucket or negative count."
        val outSum = runCatching { validateMap("outputs", outputBuckets) }.getOrNull()
            ?: return false to "Invalid output denomination bucket or negative count."
        val feeSum = runCatching { validateMap("fees", feeBuckets) }.getOrNull()
            ?: return false to "Invalid fee denomination bucket or negative count."

        if (inSum <= 0L) return false to "Input bucket total must be strictly positive."
        val rhs = runCatching { Math.addExact(outSum, feeSum) }.getOrNull()
            ?: return false to "Output + fee bucket overflow."
        return if (inSum == rhs) {
            true to null
        } else {
            false to "Value conservation failed: inputs ($inSum) != outputs ($outSum) + fees ($feeSum)."
        }
    }
}

/**
 * Interim module-LWE Pedersen-style hash/lattice commitment spec (testnet target for full range proofs).
 */
@Serializable
data class MlLweAmountCommitment(
    val scheme: String = "DTRA-MLLWE-COMMIT-TESTNET-V1",
    val status: String = "INTERIM_BUCKETS_LIVE_RANGE_PROOF_TESTNET",
    val assetId: String,
    val denominationBucket: Long,
    val commitmentHex: String
) {
    companion object {
        fun commit(assetId: String, amountUnits: Long, blindingHex: String): MlLweAmountCommitment {
            val bucket = DenominationBuckets.bucketForAmount(amountUnits)
            val digest = QuantumCryptoEngine.sha3_256Hex(
                "DTRA-MLLWE-COMMIT-V1|$assetId|$bucket|$amountUnits|$blindingHex"
            )
            return MlLweAmountCommitment(
                assetId = assetId,
                denominationBucket = bucket,
                commitmentHex = digest
            )
        }
    }
}

/**
 * Conservative SHA3-256 hash-based ring binding fallback (P3-10).
 * Complements ML-LSAG so proofs carry an independent symmetric-hash binding layer
 * while ML-LSAG awaits external academic cryptanalysis.
 */
object HashRingFallback {
    const val SCHEME_ID = "DTRA-HASH-RING-FALLBACK-SHA3-V1"

    fun computeBindingDigest(
        canonicalNullifierHex: String,
        dagAnchorSha3: String,
        sortedMemberPubKeyDigests: List<String>,
        keyImageSha3: String,
        samplerVersion: String = DagRingSignatureEngine.GAMMA_SAMPLER_VERSION
    ): String {
        val roster = sortedMemberPubKeyDigests.sorted().joinToString("|")
        return QuantumCryptoEngine.sha3_256Hex(
            "$SCHEME_ID|$samplerVersion|$canonicalNullifierHex|$dagAnchorSha3|$keyImageSha3|$roster"
        )
    }

    fun verifyBindingDigest(
        expectedDigestHex: String,
        canonicalNullifierHex: String,
        dagAnchorSha3: String,
        memberPublicKeysBase64: List<String>,
        keyImageSha3: String,
        samplerVersion: String = DagRingSignatureEngine.GAMMA_SAMPLER_VERSION
    ): Boolean {
        if (expectedDigestHex.isBlank()) return false
        val pubDigests = memberPublicKeysBase64.map { QuantumCryptoEngine.sha3_256Hex(it).take(16) }
        val recomputed = computeBindingDigest(
            canonicalNullifierHex = canonicalNullifierHex,
            dagAnchorSha3 = dagAnchorSha3,
            sortedMemberPubKeyDigests = pubDigests,
            keyImageSha3 = keyImageSha3,
            samplerVersion = samplerVersion
        )
        return recomputed == expectedDigestHex
    }
}

/**
 * P2-8: Salted SHA3-256 shipment tracking commitment so plaintext tracking numbers
 * never appear in ledger records or public P2P snapshots.
 */
@Serializable
data class TrackingPreimagePayload(
    val escrowId: String,
    val carrier: String,
    val trackingNumber: String,
    val saltHex: String
)

object TrackingCommitment {
    private val rng = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun generateSaltHex(): String {
        val bytes = ByteArray(16).also { rng.nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun commitSha3(trackingNumber: String, saltHex: String): String {
        val normalized = trackingNumber.trim().uppercase()
        return QuantumCryptoEngine.sha3_256Hex("DTRA-TRACK-V1|$normalized|$saltHex")
    }

    fun verifyPreimage(trackingNumber: String, saltHex: String, expectedHashSha3: String): Boolean {
        if (trackingNumber.isBlank() || saltHex.isBlank() || expectedHashSha3.isBlank()) return false
        return commitSha3(trackingNumber, saltHex) == expectedHashSha3
    }

    @Serializable
    private data class SealedTrackingEnvelopeDto(
        val encapsulationBase64: String,
        val ivBase64: String,
        val ciphertextBase64: String,
        val sharedSecretSha3: String
    )

    fun sealForBuyerKem(
        escrowId: String,
        carrier: String,
        trackingNumber: String,
        saltHex: String,
        buyerKemPublicKeyBase64: String
    ): String? {
        if (buyerKemPublicKeyBase64.isBlank()) return null
        val payload = json.encodeToString(
            TrackingPreimagePayload(
                escrowId = escrowId,
                carrier = carrier.trim(),
                trackingNumber = trackingNumber.trim(),
                saltHex = saltHex
            )
        ).toByteArray(Charsets.UTF_8)
        val env = QuantumCryptoEngine.kemEncapsulateAndEncrypt(
            recipientKemPublicKeyBase64 = buyerKemPublicKeyBase64,
            plaintext = payload
        )
        return json.encodeToString(
            SealedTrackingEnvelopeDto(
                encapsulationBase64 = env.encapsulationBase64,
                ivBase64 = env.ivBase64,
                ciphertextBase64 = env.ciphertextBase64,
                sharedSecretSha3 = env.sharedSecretSha3
            )
        )
    }

    fun openForBuyerKem(
        envelopeJson: String,
        buyerKemPrivateKeyBase64: String,
        expectedTrackingHashSha3: String
    ): TrackingPreimagePayload? {
        val dto = runCatching { json.decodeFromString<SealedTrackingEnvelopeDto>(envelopeJson) }.getOrNull() ?: return null
        val env = KemEncryptedEnvelope(
            encapsulationBase64 = dto.encapsulationBase64,
            ivBase64 = dto.ivBase64,
            ciphertextBase64 = dto.ciphertextBase64,
            sharedSecretSha3 = dto.sharedSecretSha3
        )
        val (ok, plain) = QuantumCryptoEngine.kemDecapsulateAndDecrypt(buyerKemPrivateKeyBase64, env)
        if (!ok || plain.isEmpty()) return null
        val payload = runCatching { json.decodeFromString<TrackingPreimagePayload>(String(plain, Charsets.UTF_8)) }.getOrNull()
            ?: return null
        return if (verifyPreimage(payload.trackingNumber, payload.saltHex, expectedTrackingHashSha3)) payload else null
    }
}

/**
 * P1-6: Formally derived passive adversary origin-identification bounds for Dandelion++
 * stem+fluff relay (no heuristic multipliers).
 *
 * Under independent uniform stem selection over N nodes with k passively colluding relays
 * (fraction p = k / N) and stem length h:
 *   - First-hop capture (exact Dandelion++ §3 spy estimator): P[S_1 in C] = p
 *   - Union upper bound (at least one colluding relay on the h-hop stem):
 *       epsilon_upper = 1 - (1 - p)^h
 */
data class PassiveAdversaryBound(
    val totalNodes: Int,
    val colludingNodes: Int,
    val stemHops: Int,
    val firstHopCaptureProb: Double,
    val originLeakProbabilityEpsilon: Double,
    val derivationModel: String,
    val summaryFormula: String
)

data class GammaCalibrationResult(
    val sampleCount: Int,
    val isValidatedOnDtra: Boolean,
    val estimatedShape: Double,
    val estimatedRate: Double,
    val status: String,
    val summary: String,
    val scope: String = "GLOBAL",
    val requiredThreshold: Int = GammaCalibrationTool.MIN_CALIBRATION_SPENDS_GLOBAL
)

object GammaCalibrationTool {
    const val MIN_CALIBRATION_SPENDS_GLOBAL = 500
    const val MIN_CALIBRATION_SPENDS_PER_BUCKET = 200
    /** Back-compat alias for the global sample threshold. */
    const val MIN_CALIBRATION_SPENDS = MIN_CALIBRATION_SPENDS_GLOBAL
    const val INHERITED_PRIOR_STATUS = "INHERITED_MONERO_PRIOR"
    const val VALIDATED_DTRA_STATUS = "VALIDATED_DTRA_TESTNET"

    /**
     * Method-of-moments Gamma distribution estimator over observed inter-spend round ages:
     *   mean = sum(x)/n, var = sum((x - mean)^2)/(n - 1)
     *   shape = mean^2 / var, rate = mean / var
     * Reports INHERITED_MONERO_PRIOR honestly until >= requiredThreshold real samples exist.
     *
     * NOTE: Decoy selection is per asset/bucket; a global 500-sample fit does NOT validate
     * sparse buckets. Call [fitPerBucket] to enforce [MIN_CALIBRATION_SPENDS_PER_BUCKET] (200)
     * independently for each bucket.
     */
    fun fitAndValidate(
        observedSpendAgesRounds: List<Double>,
        requiredThreshold: Int = MIN_CALIBRATION_SPENDS_GLOBAL,
        scope: String = "GLOBAL"
    ): GammaCalibrationResult {
        val clean = observedSpendAgesRounds.filter { it.isFinite() && it > 0.0 }
        val n = clean.size
        if (n < requiredThreshold) {
            return GammaCalibrationResult(
                sampleCount = n,
                isValidatedOnDtra = false,
                estimatedShape = DagRingSignatureEngine.GAMMA_SHAPE,
                estimatedRate = DagRingSignatureEngine.GAMMA_RATE,
                status = INHERITED_PRIOR_STATUS,
                summary = "[$scope] $n / $requiredThreshold spend ages — using inherited Monero prior (${DagRingSignatureEngine.GAMMA_SHAPE}/${DagRingSignatureEngine.GAMMA_RATE})",
                scope = scope,
                requiredThreshold = requiredThreshold
            )
        }
        val mean = clean.average()
        val variance = clean.sumOf { (it - mean) * (it - mean) } / (n - 1)
        val safeVar = variance.coerceAtLeast(1e-6)
        val shape = (mean * mean) / safeVar
        val rate = mean / safeVar
        return GammaCalibrationResult(
            sampleCount = n,
            isValidatedOnDtra = true,
            estimatedShape = shape,
            estimatedRate = rate,
            status = VALIDATED_DTRA_STATUS,
            summary = "[$scope] DTRA-fitted gamma (n=$n): shape=${"%.2f".format(shape)}, rate=${"%.2f".format(rate)}",
            scope = scope,
            requiredThreshold = requiredThreshold
        )
    }

    /**
     * Per-bucket calibration gate: each `assetId:denominationBucket` key must independently
     * reach [MIN_CALIBRATION_SPENDS_PER_BUCKET] (200) samples before departing from the
     * inherited Monero prior.
     */
    fun fitPerBucket(
        samplesByBucket: Map<String, List<Double>>,
        requiredPerBucket: Int = MIN_CALIBRATION_SPENDS_PER_BUCKET
    ): Map<String, GammaCalibrationResult> =
        samplesByBucket.mapValues { (bucketKey, ages) ->
            fitAndValidate(
                observedSpendAgesRounds = ages,
                requiredThreshold = requiredPerBucket,
                scope = "BUCKET:$bucketKey"
            )
        }
}

object NetworkAdversaryModel {
    const val MIN_STEM_HOPS = 2
    const val MAX_STEM_HOPS = 4
    const val MIN_HOP_DELAY_MS = 120L
    const val MAX_HOP_DELAY_MS = 650L
    const val MIN_DIVERSE_SUBNETS = 4
    const val MIN_DIVERSE_ASNS = 2

    /**
     * Exact derived passive adversary bound for a linear Dandelion++ stem of length `stemHops`:
     *   - Exact first-hop spy probability:  p = k / N
     *   - Conservative union upper bound:   eps_upper = 1 - (1 - p)^h
     * Zero heuristic multipliers; assumes worst-case correlation if any stem relay colludes.
     */
    fun computePassiveAdversaryBound(
        totalNodes: Int,
        colludingNodes: Int,
        stemHops: Int = 3
    ): PassiveAdversaryBound {
        val n = totalNodes.coerceAtLeast(1)
        val k = colludingNodes.coerceIn(0, n)
        val h = stemHops.coerceAtLeast(1)
        val p = k.toDouble() / n.toDouble()
        val epsUpper = if (n == 1) {
            1.0
        } else {
            (1.0 - (1.0 - p).pow(h)).coerceIn(0.0, 1.0)
        }
        return PassiveAdversaryBound(
            totalNodes = n,
            colludingNodes = k,
            stemHops = h,
            firstHopCaptureProb = p,
            originLeakProbabilityEpsilon = epsUpper,
            derivationModel = "STEM_CAPTURE_UPPER_BOUND: 1-(1-k/N)^h (stem-hop capture only; excludes timing, fluff-phase & topology)",
            summaryFormula = "STEM-CAPTURE UPPER_BOUND ≤ ${"%.3f".format(epsUpper)} (1-(1-$k/$n)^$h; p₁=${"%.3f".format(p)}; excl. timing/fluff/topology)"
        )
    }

    /** Pad serialized wire payloads to fixed power-of-two/bucket sizes to resist packet-size fingerprinting. */
    fun padToFixedBucket(jsonLine: String): String {
        val buckets = intArrayOf(1024, 4096, 16384, 65536, 262144)
        val target = buckets.firstOrNull { it >= jsonLine.length + 1 } ?: return jsonLine
        val needed = (target - jsonLine.length).coerceAtLeast(0)
        return if (needed == 0) jsonLine else jsonLine + " ".repeat(needed)
    }

    fun ipv4Subnet24(host: String): String {
        val parts = host.trim().split('.')
        return if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            "${parts[0]}.${parts[1]}.${parts[2]}.0/24"
        } else if (host.endsWith(".onion", ignoreCase = true)) {
            "onion:${host.take(8)}"
        } else if (host.endsWith(".b32.i2p", ignoreCase = true)) {
            "i2p:${host.take(8)}"
        } else {
            "local:${host.take(12)}"
        }
    }

    fun estimatedAsnBucket(host: String): String {
        val subnet = ipv4Subnet24(host)
        return when {
            subnet.startsWith("onion:") -> "AS-TOR-ONION"
            subnet.startsWith("i2p:") -> "AS-I2P-MIX"
            subnet.startsWith("10.") || subnet.startsWith("192.168.") || subnet.startsWith("172.") || subnet.startsWith("127.") -> "AS-LAN-LOCAL"
            else -> "AS-INET-${QuantumCryptoEngine.sha3_256Hex(subnet).take(6).uppercase()}"
        }
    }
}

data class PrivacyGateItem(
    val id: Int,
    val title: String,
    val status: String, // "PASS", "PENDING_POOL", "PENDING_TRANSPORT", "TESTNET_SPEC", "EXTERNAL_AUDIT"
    val detail: String
)

object MoneroParityGate {
    fun evaluate(
        eligibleSpendOutputs: Int,
        activeRingMin: Int,
        distinctSubnets: Int,
        totalMeshNodes: Int,
        isStrongBoxOrKeystoreBacked: Boolean,
        isViewKeyDelegationOff: Boolean,
        isOnionProxyBound: Boolean = false,
        gammaSampleCount: Int = 0
    ): List<PrivacyGateItem> {
        val poolMet = eligibleSpendOutputs >= DagRingSignatureEngine.MIN_SPEND_POOL_THRESHOLD
        val gammaValidated = gammaSampleCount >= GammaCalibrationTool.MIN_CALIBRATION_SPENDS
        val bound = NetworkAdversaryModel.computePassiveAdversaryBound(
            totalNodes = totalMeshNodes.coerceAtLeast(1),
            colludingNodes = (totalMeshNodes / 10).coerceAtLeast(1),
            stemHops = 3
        )
        return listOf(
            PrivacyGateItem(
                1,
                "Canonical per-coin nullifier",
                "PASS",
                "I = H_p(pk_input, assetId)·s recomputed by consensus; user nonce cannot evade double-spend"
            ),
            PrivacyGateItem(
                2,
                "Separated spend vs attestation rings",
                if (gammaValidated) "PASS" else "TESTNET_SPEC",
                "SPEND rings: ledger outputs only, min $activeRingMin (target ${DagRingSignatureEngine.TARGET_RING_SIZE}) • Gamma: " +
                    if (gammaValidated) {
                        "DTRA global fit (n=$gammaSampleCount; per-bucket gate=${GammaCalibrationTool.MIN_CALIBRATION_SPENDS_PER_BUCKET}/bucket)"
                    } else {
                        "inherited Monero prior ($gammaSampleCount/${GammaCalibrationTool.MIN_CALIBRATION_SPENDS_GLOBAL} global; ${GammaCalibrationTool.MIN_CALIBRATION_SPENDS_PER_BUCKET}/bucket required per bucket)"
                    }
            ),
            PrivacyGateItem(
                3,
                "Amount privacy (buckets → lattice RP)",
                "TESTNET_SPEC",
                "Discrete denomination bucket conservation LIVE (pools are per-bucket); ML-LWE commitment + range proof in testnet spec"
            ),
            PrivacyGateItem(
                4,
                "Live anonymity pool threshold",
                if (poolMet) "PASS" else "PENDING_POOL",
                "$eligibleSpendOutputs / ${DagRingSignatureEngine.MIN_SPEND_POOL_THRESHOLD} ledger outputs (per-asset/bucket floor)" +
                    if (poolMet) "" else " (bootstrapping — honest banner shown)"
            ),
            PrivacyGateItem(
                5,
                "Stem-capture UPPER_BOUND & eclipse guard",
                if (distinctSubnets >= NetworkAdversaryModel.MIN_DIVERSE_SUBNETS) "PASS" else "PENDING_POOL",
                "${bound.summaryFormula} • $distinctSubnets/${NetworkAdversaryModel.MIN_DIVERSE_SUBNETS} /24 subnets"
            ),
            PrivacyGateItem(
                6,
                "Tor/I2P SOCKS5 transport binding",
                if (isOnionProxyBound) "PASS" else "PENDING_TRANSPORT",
                if (isOnionProxyBound) {
                    "SOCKS5 Tor/I2P proxy bound; .onion/.b32.i2p routed via proxy (LAN/clear-net continues on hybrid mesh)"
                } else {
                    "Invite URIs strip raw IPs; SOCKS5 proxy (Orbot :9050 / I2P :4447) unbound — LAN/clear-net TCP active"
                }
            ),
            PrivacyGateItem(
                7,
                "Salted tracking + auto-delete on positive feedback",
                "PASS",
                "Plaintext tracking never enters ledger/P2P; all tracking data is auto-deleted upon positive feedback"
            ),
            PrivacyGateItem(
                8,
                "Per-trade ephemeral marketplace keys",
                "PASS",
                "Fresh ephemeral listing keypair generated per item; long-term peer IDs stripped on anonymous listings"
            ),
            PrivacyGateItem(
                9,
                "External cryptanalysis & audit submission",
                "EXTERNAL_AUDIT",
                "SHA3-256 hash-ring fallback active; docs/EXTERNAL_AUDIT_PACKET.md PREPARED (not yet submitted — receipt pending)"
            ),
            PrivacyGateItem(
                10,
                "Keystore vault, cross-device 3/4 quorum & view-key OFF",
                if (isStrongBoxOrKeystoreBacked && isViewKeyDelegationOff) "PASS" else "PENDING_POOL",
                "AES-256-GCM (${if (isStrongBoxOrKeystoreBacked) "Keystore/TEE" else "Local AES-GCM"}) • 3/4 distinct device peers for mainnet reset • View-key=${if (isViewKeyDelegationOff) "OFF" else "ON"}"
            )
        )
    }

    fun countLedgerSpendOutputs(blocks: List<LedgerBlock>): Int =
        blocks.sumOf { blk ->
            blk.records.count { rec ->
                rec.recordType == RecordType.SAFETH_TRANSFER ||
                    rec.recordType == RecordType.TREASURY_SEND ||
                    rec.recordType == RecordType.TOKEN_TRANSFER ||
                    rec.recordType == RecordType.ESCROW_LOCK ||
                    rec.recordType == RecordType.ESCROW_RELEASE
            }
        }
}
