package com.example.dlt.contracts

import com.example.crypto.QuantumCryptoEngine
import com.example.dlt.COPYRIGHT_SAFETH_MINISTRIES
import com.example.dlt.DtraContractModule
import java.util.Locale

data class HashDeltaComputation(
    val inputASha3: String,
    val inputBSha3: String,
    val deltaXorHex: String,
    val deltaRootSha3: String,
    val bitDifference: Int,
    val avalanchePercent: Double,
    val isExactMatch: Boolean
)

/**
 * DtraHashDeltaV1 (0.0.1464649-HDLT)
 *
 * One-click post-quantum hash & state delta verification contract running natively on DTRA-DLT.
 * Computes deterministic SHA3-256 digests, 256-bit XOR delta vectors, and Hamming avalanche metrics
 * usable by every peer on the P2P mesh without requiring admin permissions.
 */
class DtraHashDeltaContract : DtraSmartContract {

    companion object {
        const val CONTRACT_NAME = "DtraHashDeltaV1"
        const val CONTRACT_ADDRESS = "0.0.1464649-HDLT"
        const val TITLE = "HashDelta PQC State Diff"
        const val SUMMARY =
            "One-click SHA3-256 hash & state delta analyzer running on DTRA with ML-DSA-65 and ML-LSAG proofs."
        const val CATEGORY = "HashDelta"

        fun computeHashDelta(baseline: String, target: String): HashDeltaComputation {
            val hashA = QuantumCryptoEngine.sha3_256Hex(baseline).lowercase(Locale.US)
            val hashB = QuantumCryptoEngine.sha3_256Hex(target).lowercase(Locale.US)
            val bytesA = hexToBytes(hashA)
            val bytesB = hexToBytes(hashB)
            val xorBytes = ByteArray(bytesA.size)
            var bitDiff = 0
            for (i in xorBytes.indices) {
                val b = (bytesA[i].toInt() xor bytesB[i].toInt()) and 0xFF
                xorBytes[i] = b.toByte()
                bitDiff += Integer.bitCount(b)
            }
            val xorHex = xorBytes.joinToString("") { "%02x".format(it) }
            val totalBits = (xorBytes.size * 8).coerceAtLeast(1)
            val avalanchePct = (bitDiff.toDouble() * 100.0) / totalBits.toDouble()
            val deltaRoot = QuantumCryptoEngine.sha3_256Hex("HASH_DELTA|$hashA|$hashB|$xorHex").lowercase(Locale.US)
            return HashDeltaComputation(
                inputASha3 = hashA,
                inputBSha3 = hashB,
                deltaXorHex = xorHex,
                deltaRootSha3 = deltaRoot,
                bitDifference = bitDiff,
                avalanchePercent = avalanchePct,
                isExactMatch = (hashA == hashB)
            )
        }

        fun buildTokensGenesisBaselineSnapshot(): String {
            return "DTRA_QUANTUM_TOKENS_BASELINE|SFT:0|DTRA:0|SAFETH:0|CUSTOM:0|WALLET:0"
        }

        fun buildLiveTokensAndBalancesSnapshot(
            tokenStates: List<com.example.dlt.LaunchedTokenState>,
            balancesBySymbol: Map<String, java.math.BigInteger>,
            walletAddress: String,
            tipRound: Long,
            tipBlockHash: String,
            microSafethFormatted: String = ""
        ): String {
            val tokenSection = tokenStates
                .sortedBy { it.spec.symbol.uppercase(Locale.US) }
                .joinToString(",") { st ->
                    val statusTag = if (st.isLaunched) "LIVE@R${st.launchRound ?: 0L}" else "PENDING"
                    val kindTag = if (st.spec.isCustomOnboarded) "CUSTOM(${st.spec.issuerName})" else "CORE"
                    "${st.spec.symbol}:$statusTag:${st.currentSupply}:$kindTag"
                }
            val balSection = tokenStates
                .map { it.spec.symbol.uppercase(Locale.US) }
                .distinct()
                .sorted()
                .joinToString(",") { sym ->
                    val amt = balancesBySymbol[sym] ?: java.math.BigInteger.ZERO
                    if (sym == "SAFETH" && microSafethFormatted.isNotBlank()) {
                        "$sym=$amt($microSafethFormatted)"
                    } else {
                        "$sym=$amt"
                    }
                }
            return "DTRA_QUANTUM|R#$tipRound|HASH=${tipBlockHash.take(24)}|" +
                "WALLET=${walletAddress.ifBlank { "dtra-pq1" }}|TOKENS=[$tokenSection]|BALANCES=[$balSection]"
        }

        private fun hexToBytes(hex: String): ByteArray {
            val clean = hex.trim()
            val out = ByteArray(clean.length / 2)
            var i = 0
            while (i + 1 < clean.length) {
                out[i / 2] = clean.substring(i, i + 2).toInt(16).toByte()
                i += 2
            }
            return out
        }
    }

    override val module: DtraContractModule = DtraContractModule.ZK_CONFIDENTIAL_PRIVACY
    override val contractName: String = CONTRACT_NAME
    override val contractAddress: String = CONTRACT_ADDRESS
    override val title: String = TITLE
    override val summary: String = SUMMARY
    override val category: String = CATEGORY

    override fun execute(input: ContractCallInput): ContractCallOutput {
        val args = input.arguments
        val now = System.currentTimeMillis()
        val baseline = args["baseline"].orEmpty()
        val target = args["target"].orEmpty()
        val operation = args["operation"]?.ifBlank { "Live DTRA State Delta" } ?: "Live DTRA State Delta"

        val (_, ringRejection) = verifyOptionalDagRingArg(
            contractAddress = contractAddress,
            args = args,
            fallbackDigest = input.encryptedPayloadDigest
        )
        if (ringRejection != null) return ringRejection

        val delta = computeHashDelta(baseline, target)
        val newRoot = QuantumCryptoEngine.sha3_256Hex(
            "$contractAddress|$operation|${delta.deltaRootSha3}|$now"
        )
        val pctLabel = "%.1f%%".format(Locale.US, delta.avalanchePercent)
        return ContractCallOutput(
            success = true,
            returnData = "HASH_DELTA_OK: op=$operation;match=${delta.isExactMatch};bitDiff=${delta.bitDifference}/256 ($pctLabel);xor=${delta.deltaXorHex}",
            gasUsed = 28_400L,
            newEncryptedStateRoot = newRoot,
            proofDigest = delta.deltaRootSha3.take(24),
            logMessage = "$contractName executed '$operation' (${delta.bitDifference}/256 bits, $pctLabel avalanche) on DTRA ($COPYRIGHT_SAFETH_MINISTRIES)."
        )
    }
}
