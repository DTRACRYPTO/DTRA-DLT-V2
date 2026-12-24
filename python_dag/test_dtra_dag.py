"""Unit tests for the pure-Python DTRA Quantum DAG engine & verifier."""

import json
import tempfile
import unittest
from pathlib import Path

from dtra_dag import (
    ZERO_PARENT_HASH,
    DirectedAcyclicGraph,
    DtraBlock,
    audit_dtra_blocks,
    compute_block_hash,
    sha3_256_hex,
    verify_exported_snapshot_json,
)


class DirectedAcyclicGraphTest(unittest.TestCase):
    def test_sample_dag_algorithms(self) -> None:
        g = DirectedAcyclicGraph(directed=True)
        g.add_edges_from([("root", "a"), ("a", "b"), ("a", "e"), ("b", "c"), ("b", "d"), ("d", "e")])

        self.assertTrue(g.is_directed())
        self.assertTrue(g.is_directed_acyclic_graph())
        self.assertEqual(g.shortest_path("root", "e"), ["root", "a", "e"])
        self.assertEqual(g.dag_longest_path(), ["root", "a", "b", "d", "e"])

        order = g.topological_sort()
        for u, v in [("root", "a"), ("a", "b"), ("a", "e"), ("b", "c"), ("b", "d"), ("d", "e")]:
            self.assertLess(order.index(u), order.index(v))

    def test_cyclic_graph_rejected(self) -> None:
        g = DirectedAcyclicGraph(directed=True)
        g.add_edges_from([("1", "2"), ("2", "3"), ("3", "4"), ("4", "1")])

        self.assertTrue(g.is_directed())
        self.assertFalse(g.is_directed_acyclic_graph())
        with self.assertRaises(ValueError):
            g.topological_sort()

    def test_undirected_graph_rejected(self) -> None:
        g = DirectedAcyclicGraph(directed=False)
        g.add_edges_from([("x", "y"), ("y", "z")])

        self.assertFalse(g.is_directed())
        self.assertFalse(g.is_directed_acyclic_graph())
        with self.assertRaises(ValueError):
            g.topological_sort()

    def test_multiple_roots(self) -> None:
        g = DirectedAcyclicGraph(directed=True)
        g.add_edges_from([("m", "p"), ("n", "p"), ("o", "p"), ("p", "q")])

        self.assertTrue(g.is_directed_acyclic_graph())
        self.assertCountEqual(g.roots(), ["m", "n", "o"])
        order = g.topological_sort()
        self.assertLess(order.index("m"), order.index("p"))
        self.assertLess(order.index("n"), order.index("p"))
        self.assertLess(order.index("o"), order.index("p"))
        self.assertLess(order.index("p"), order.index("q"))


class DtraLedgerDagParityTest(unittest.TestCase):
    def _sample_chain(self) -> list[DtraBlock]:
        b0 = DtraBlock.seal(
            index=0,
            consensus_round=1,
            self_parent_hash=ZERO_PARENT_HASH,
            other_parent_hash=sha3_256_hex("DTRA_DAG_ROOT_ANCHOR"),
            merkle_root=sha3_256_hex("genesis"),
            proposer_node_id="node_alpha",
            consensus_timestamp_millis=1700000000000,
        )
        b1 = DtraBlock.seal(
            index=1,
            consensus_round=2,
            self_parent_hash=b0.block_hash,
            other_parent_hash=sha3_256_hex("gossip_r2"),
            merkle_root=sha3_256_hex("r2"),
            proposer_node_id="node_beta",
            consensus_timestamp_millis=1700000005000,
        )
        b2 = DtraBlock.seal(
            index=2,
            consensus_round=3,
            self_parent_hash=b1.block_hash,
            other_parent_hash=b0.block_hash,  # Valid cross-parent edge to earlier block
            merkle_root=sha3_256_hex("r3"),
            proposer_node_id="node_gamma",
            consensus_timestamp_millis=1700000010000,
        )
        return [b0, b1, b2]

    def test_valid_chain_and_cross_parent_edge(self) -> None:
        chain = self._sample_chain()
        res = audit_dtra_blocks(chain)
        self.assertTrue(res.is_valid, res.errors)
        self.assertTrue(res.is_acyclic)
        self.assertEqual(res.total_blocks, 3)
        self.assertEqual(res.longest_path, [b.block_hash for b in chain])

    def test_exact_header_hash_format(self) -> None:
        expected = sha3_256_hex("DTRA-DAG-EVT-V3|0|1|" + ZERO_PARENT_HASH + "|other|merkle|alpha|123")
        actual = compute_block_hash(0, 1, ZERO_PARENT_HASH, "other", "merkle", "alpha", 123)
        self.assertEqual(actual, expected)

    def test_rejects_future_other_parent_cycle(self) -> None:
        b0, b1, b2 = self._sample_chain()
        # Craft b0 referencing future b2
        tampered_b0 = DtraBlock.seal(
            index=0,
            consensus_round=1,
            self_parent_hash=ZERO_PARENT_HASH,
            other_parent_hash=b2.block_hash,
            merkle_root=b0.merkle_root,
            proposer_node_id=b0.proposer_node_id,
            consensus_timestamp_millis=b0.consensus_timestamp_millis,
        )
        res = audit_dtra_blocks([tampered_b0, b1, b2])
        self.assertFalse(res.is_valid)
        self.assertTrue(any("Cyclic/future otherParentHash" in e for e in res.errors), res.errors)

    def test_rejects_tampered_block_hash_and_broken_link(self) -> None:
        b0, b1, b2 = self._sample_chain()
        bad_b1 = DtraBlock(
            index=b1.index,
            consensus_round=b1.consensus_round,
            self_parent_hash=b1.self_parent_hash,
            other_parent_hash=b1.other_parent_hash,
            merkle_root=b1.merkle_root,
            block_hash="f" * 64,
            proposer_node_id=b1.proposer_node_id,
            consensus_timestamp_millis=b1.consensus_timestamp_millis,
        )
        res = audit_dtra_blocks([b0, bad_b1, b2])
        self.assertFalse(res.is_valid)
        self.assertTrue(any("SHA3-256 mismatch" in e for e in res.errors))
        self.assertTrue(any("Broken selfParentHash" in e for e in res.errors))

    def test_verify_exported_snapshot_json(self) -> None:
        chain = self._sample_chain()
        export_doc = {
            "ledgerProtocol": "DTRA-DLT Quantum-Resistant v3",
            "rounds": [
                {
                    "index": b.index,
                    "consensusRound": b.consensus_round,
                    "selfParentHash": b.self_parent_hash,
                    "otherParentHash": b.other_parent_hash,
                    "merkleRoot": b.merkle_root,
                    "blockHash": b.block_hash,
                    "proposerNodeId": b.proposer_node_id,
                    "consensusTimestampMillis": b.consensus_timestamp_millis,
                    "records": [],
                }
                for b in chain
            ],
        }
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "snapshot.json"
            p.write_text(json.dumps(export_doc), encoding="utf-8")
            res = verify_exported_snapshot_json(p)
            self.assertTrue(res.is_valid, res.errors)
            self.assertEqual(res.total_blocks, 3)


if __name__ == "__main__":
    unittest.main()
