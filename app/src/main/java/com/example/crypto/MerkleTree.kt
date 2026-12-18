package com.example.crypto

enum class MerkleSide { LEFT, RIGHT }

data class MerkleProofStep(
    val siblingHash: String,
    val siblingSide: MerkleSide
)

data class MerkleProof(
    val leafHash: String,
    val rootHash: String,
    val leafIndex: Int,
    val steps: List<MerkleProofStep>
)

object MerkleTree {

    private fun hashLeaf(leafHex: String): String {
        val prefixed = byteArrayOf(0x00) + leafHex.toByteArray(Charsets.UTF_8)
        return QuantumCryptoEngine.sha3_256Hex(prefixed)
    }

    private fun hashInternal(leftHex: String, rightHex: String): String {
        val prefixed = byteArrayOf(0x01) +
            leftHex.toByteArray(Charsets.UTF_8) +
            rightHex.toByteArray(Charsets.UTF_8)
        return QuantumCryptoEngine.sha3_256Hex(prefixed)
    }

    fun computeRoot(leafHashes: List<String>): String {
        if (leafHashes.isEmpty()) {
            return QuantumCryptoEngine.sha3_256Hex("DTRA_EMPTY_MERKLE_TREE")
        }
        var level = leafHashes.map { hashLeaf(it) }
        while (level.size > 1) {
            val next = mutableListOf<String>()
            var i = 0
            while (i < level.size) {
                val left = level[i]
                val right = if (i + 1 < level.size) level[i + 1] else left
                next.add(hashInternal(left, right))
                i += 2
            }
            level = next
        }
        return level.first()
    }

    fun generateProof(leafHashes: List<String>, targetIndex: Int): MerkleProof? {
        if (leafHashes.isEmpty() || targetIndex !in leafHashes.indices) return null
        val steps = mutableListOf<MerkleProofStep>()
        var level = leafHashes.map { hashLeaf(it) }
        val leafDigest = level[targetIndex]
        var idx = targetIndex

        while (level.size > 1) {
            val isRightNode = (idx % 2 == 1)
            val siblingIdx = if (isRightNode) idx - 1 else idx + 1
            val siblingHash = if (siblingIdx < level.size) level[siblingIdx] else level[idx]
            val side = if (isRightNode) MerkleSide.LEFT else MerkleSide.RIGHT
            steps.add(MerkleProofStep(siblingHash = siblingHash, siblingSide = side))

            val next = mutableListOf<String>()
            var i = 0
            while (i < level.size) {
                val left = level[i]
                val right = if (i + 1 < level.size) level[i + 1] else left
                next.add(hashInternal(left, right))
                i += 2
            }
            level = next
            idx /= 2
        }

        return MerkleProof(
            leafHash = leafDigest,
            rootHash = level.first(),
            leafIndex = targetIndex,
            steps = steps
        )
    }

    fun verifyProof(rawLeafHash: String, proof: MerkleProof): Boolean {
        var current = hashLeaf(rawLeafHash)
        if (current != proof.leafHash) return false
        for (step in proof.steps) {
            current = when (step.siblingSide) {
                MerkleSide.LEFT -> hashInternal(step.siblingHash, current)
                MerkleSide.RIGHT -> hashInternal(current, step.siblingHash)
            }
        }
        return current == proof.rootHash
    }
}
