"""DTRA Quantum — Pure-Python Directed Acyclic Graph (DAG) Engine & Ledger Verifier.

Matches the Android Kotlin consensus header format byte-for-byte:
    DTRA-DAG-EVT-V3|{index}|{consensusRound}|{previousHash}|{otherParentHash}|{merkleRoot}|{proposerNodeId}|{consensusTimestampMillis}

Zero third-party dependencies are required to build, topologically sort, detect cycles,
compute shortest/longest paths, or audit exported DTRA ledger snapshots. If `networkx`
and `matplotlib` are installed, optional conversion and PNG graphing helpers work too.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
from collections import deque
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, Iterable, List, Optional, Sequence, Set, Tuple

ZERO_PARENT_HASH = "0" * 64


def sha3_256_hex(data: str | bytes) -> str:
    """Compute lowercase SHA3-256 hex digest matching QuantumCryptoEngine.sha3_256Hex."""
    raw = data.encode("utf-8") if isinstance(data, str) else data
    return hashlib.sha3_256(raw).hexdigest()


def compute_block_hash(
    index: int,
    consensus_round: int,
    previous_hash: str,
    other_parent_hash: str,
    merkle_root: str,
    proposer_node_id: str,
    consensus_timestamp_millis: int,
) -> str:
    """Exact Python mirror of DltConsensusEngine.computeBlockHash (DTRA-DAG-EVT-V3)."""
    header = (
        f"DTRA-DAG-EVT-V3|{index}|{consensus_round}|{previous_hash}|"
        f"{other_parent_hash}|{merkle_root}|{proposer_node_id}|{consensus_timestamp_millis}"
    )
    return sha3_256_hex(header)


class DirectedAcyclicGraph:
    """Directed graph with cycle detection, topological sort, and path algorithms.

    Provides the same core capabilities demonstrated with NetworkX (`is_directed`,
    `is_directed_acyclic_graph`, `topological_sort`, `shortest_path`, `dag_longest_path`)
    without requiring external packages.
    """

    def __init__(self, directed: bool = True) -> None:
        self._directed = directed
        self._adj: Dict[str, List[str]] = {}
        self._nodes: Set[str] = set()
        self._edge_set: Set[Tuple[str, str]] = set()

    def add_node(self, node: str) -> None:
        self._nodes.add(node)
        self._adj.setdefault(node, [])

    def add_edge(self, u: str, v: str) -> None:
        self.add_node(u)
        self.add_node(v)
        if (u, v) not in self._edge_set:
            self._edge_set.add((u, v))
            self._adj[u].append(v)
        if not self._directed and (v, u) not in self._edge_set:
            self._edge_set.add((v, u))
            self._adj[v].append(u)

    def add_edges_from(self, edges: Iterable[Tuple[str, str]]) -> None:
        for u, v in edges:
            self.add_edge(u, v)

    def nodes(self) -> List[str]:
        return list(self._nodes)

    def edges(self) -> List[Tuple[str, str]]:
        return list(self._edge_set)

    def is_directed(self) -> bool:
        return self._directed

    def roots(self) -> List[str]:
        """Nodes with in-degree 0."""
        indeg: Dict[str, int] = {n: 0 for n in self._nodes}
        for u in self._adj:
            for v in self._adj[u]:
                indeg[v] += 1
        return [n for n, d in indeg.items() if d == 0]

    def topological_sort(self) -> List[str]:
        """Return a valid topological ordering via Kahn's algorithm.

        Raises ValueError if the graph is undirected or contains a cycle.
        """
        if not self._directed:
            raise ValueError("Undirected graphs cannot be topologically sorted.")
        indeg: Dict[str, int] = {n: 0 for n in self._nodes}
        for u in self._adj:
            for v in self._adj[u]:
                indeg[v] += 1
        queue = deque(sorted(n for n, d in indeg.items() if d == 0))
        order: List[str] = []
        while queue:
            u = queue.popleft()
            order.append(u)
            for v in self._adj.get(u, ()):
                indeg[v] -= 1
                if indeg[v] == 0:
                    queue.append(v)
        if len(order) != len(self._nodes):
            raise ValueError("Graph contains a cycle and is not acyclic.")
        return order

    def is_directed_acyclic_graph(self) -> bool:
        if not self._directed:
            return False
        try:
            self.topological_sort()
            return True
        except ValueError:
            return False

    def shortest_path(self, start: str, end: str) -> List[str]:
        """Breadth-first shortest unweighted path from start to end."""
        if start not in self._nodes or end not in self._nodes:
            raise ValueError(f"Unknown node(s): {start!r}, {end!r}")
        if start == end:
            return [start]
        visited = {start}
        queue = deque([[start]])
        while queue:
            path = queue.popleft()
            for nxt in self._adj.get(path[-1], ()):
                if nxt == end:
                    return path + [nxt]
                if nxt not in visited:
                    visited.add(nxt)
                    queue.append(path + [nxt])
        raise ValueError(f"No path from {start!r} to {end!r}")

    def dag_longest_path(self) -> List[str]:
        """Return a longest directed path in the DAG (critical path)."""
        order = self.topological_sort()
        if not order:
            return []
        dist: Dict[str, int] = {n: 0 for n in order}
        parent: Dict[str, Optional[str]] = {n: None for n in order}
        for u in order:
            for v in self._adj.get(u, ()):
                if dist[u] + 1 > dist[v]:
                    dist[v] = dist[u] + 1
                    parent[v] = u
        end_node = max(order, key=lambda n: dist[n])
        path: List[str] = []
        curr: Optional[str] = end_node
        while curr is not None:
            path.append(curr)
            curr = parent[curr]
        path.reverse()
        return path

    def to_networkx(self):
        """Convert to a networkx.DiGraph / Graph if networkx is installed."""
        import networkx as nx  # type: ignore

        g = nx.DiGraph() if self._directed else nx.Graph()
        g.add_nodes_from(self._nodes)
        g.add_edges_from(self._edge_set)
        return g

    def save_plot(self, output_path: str | Path) -> Path:
        """Render the DAG to PNG using networkx + matplotlib."""
        from matplotlib import pyplot as plt  # type: ignore
        import networkx as nx  # type: ignore

        g = self.to_networkx()
        plt.tight_layout()
        nx.draw_networkx(g, arrows=self._directed)
        out = Path(output_path)
        plt.savefig(out, format="PNG")
        plt.clf()
        return out


@dataclass(frozen=True)
class DtraBlock:
    index: int
    consensus_round: int
    self_parent_hash: str
    other_parent_hash: str
    merkle_root: str
    block_hash: str
    proposer_node_id: str
    consensus_timestamp_millis: int
    records: List[dict] = field(default_factory=list)

    @classmethod
    def seal(
        cls,
        index: int,
        consensus_round: int,
        self_parent_hash: str,
        other_parent_hash: str,
        merkle_root: str,
        proposer_node_id: str,
        consensus_timestamp_millis: int,
        records: Optional[List[dict]] = None,
    ) -> "DtraBlock":
        block_hash = compute_block_hash(
            index=index,
            consensus_round=consensus_round,
            previous_hash=self_parent_hash,
            other_parent_hash=other_parent_hash,
            merkle_root=merkle_root,
            proposer_node_id=proposer_node_id,
            consensus_timestamp_millis=consensus_timestamp_millis,
        )
        return cls(
            index=index,
            consensus_round=consensus_round,
            self_parent_hash=self_parent_hash,
            other_parent_hash=other_parent_hash,
            merkle_root=merkle_root,
            block_hash=block_hash,
            proposer_node_id=proposer_node_id,
            consensus_timestamp_millis=consensus_timestamp_millis,
            records=list(records or []),
        )

    @classmethod
    def from_export_dict(cls, data: dict) -> "DtraBlock":
        return cls(
            index=int(data["index"]),
            consensus_round=int(data["consensusRound"]),
            self_parent_hash=str(data.get("selfParentHash", data.get("previousHash", ""))),
            other_parent_hash=str(data["otherParentHash"]),
            merkle_root=str(data["merkleRoot"]),
            block_hash=str(data["blockHash"]),
            proposer_node_id=str(data["proposerNodeId"]),
            consensus_timestamp_millis=int(data["consensusTimestampMillis"]),
            records=list(data.get("records", [])),
        )


@dataclass(frozen=True)
class AuditResult:
    is_valid: bool
    is_acyclic: bool
    total_blocks: int
    topological_order: List[str]
    longest_path: List[str]
    errors: List[str]


def build_dag_from_blocks(blocks: Sequence[DtraBlock]) -> DirectedAcyclicGraph:
    """Build a directed graph where edges point strictly parent -> child."""
    dag = DirectedAcyclicGraph(directed=True)
    known_hashes = {b.block_hash for b in blocks}
    for b in blocks:
        dag.add_node(b.block_hash)
    for b in blocks:
        if b.self_parent_hash != ZERO_PARENT_HASH and b.self_parent_hash in known_hashes:
            dag.add_edge(b.self_parent_hash, b.block_hash)
        if b.other_parent_hash != ZERO_PARENT_HASH and b.other_parent_hash in known_hashes:
            dag.add_edge(b.other_parent_hash, b.block_hash)
    return dag


def audit_dtra_blocks(blocks: Sequence[DtraBlock]) -> AuditResult:
    """Verify hash chain, parent/otherParent acyclicity, monotonicity, and header digests."""
    if not blocks:
        return AuditResult(
            is_valid=False,
            is_acyclic=True,
            total_blocks=0,
            topological_order=[],
            longest_path=[],
            errors=["Ledger contains no blocks."],
        )

    errors: List[str] = []
    sorted_blocks = sorted(blocks, key=lambda b: b.index)
    hash_to_index: Dict[str, int] = {}
    for b in sorted_blocks:
        if b.block_hash in hash_to_index:
            errors.append(f"Duplicate blockHash detected at index {b.index}: {b.block_hash[:12]}...")
        hash_to_index[b.block_hash] = b.index

    prev_index: Optional[int] = None
    prev_round: Optional[int] = None
    prev_hash = ZERO_PARENT_HASH

    for blk in sorted_blocks:
        if prev_index is not None and blk.index <= prev_index:
            errors.append(f"Non-monotonic block index {blk.index} after {prev_index}.")
        if prev_round is not None and blk.consensus_round <= prev_round:
            errors.append(
                f"Non-monotonic consensusRound {blk.consensus_round} after {prev_round} (index {blk.index})."
            )
        if blk.self_parent_hash != prev_hash:
            errors.append(
                f"Broken selfParentHash link at round #{blk.consensus_round}: "
                f"expected {prev_hash[:12]}..., got {blk.self_parent_hash[:12]}..."
            )
        if blk.other_parent_hash == blk.block_hash:
            errors.append(f"Self-loop otherParentHash detected at round #{blk.consensus_round}.")
        elif blk.other_parent_hash in hash_to_index:
            target_idx = hash_to_index[blk.other_parent_hash]
            if target_idx >= blk.index:
                errors.append(
                    f"Cyclic/future otherParentHash at index {blk.index} references index {target_idx}."
                )

        recomputed = compute_block_hash(
            index=blk.index,
            consensus_round=blk.consensus_round,
            previous_hash=blk.self_parent_hash,
            other_parent_hash=blk.other_parent_hash,
            merkle_root=blk.merkle_root,
            proposer_node_id=blk.proposer_node_id,
            consensus_timestamp_millis=blk.consensus_timestamp_millis,
        )
        if recomputed != blk.block_hash:
            errors.append(
                f"Block header SHA3-256 mismatch at round #{blk.consensus_round}: "
                f"expected {recomputed[:12]}..., got {blk.block_hash[:12]}..."
            )

        prev_index = blk.index
        prev_round = blk.consensus_round
        prev_hash = blk.block_hash

    dag = build_dag_from_blocks(sorted_blocks)
    try:
        topo = dag.topological_sort()
        longest = dag.dag_longest_path()
        is_acyclic = True
    except ValueError as exc:
        topo = []
        longest = []
        is_acyclic = False
        errors.append(f"DAG acyclicity failure: {exc}")

    return AuditResult(
        is_valid=(len(errors) == 0 and is_acyclic),
        is_acyclic=is_acyclic,
        total_blocks=len(sorted_blocks),
        topological_order=topo,
        longest_path=longest,
        errors=errors,
    )


def verify_exported_snapshot_json(snapshot_path: str | Path) -> AuditResult:
    """Audit a JSON ledger snapshot exported from DTRA Quantum Android app."""
    payload = json.loads(Path(snapshot_path).read_text(encoding="utf-8"))
    raw_rounds = payload.get("rounds", [])
    blocks = [DtraBlock.from_export_dict(r) for r in raw_rounds]
    return audit_dtra_blocks(blocks)


def _main(argv: Optional[Sequence[str]] = None) -> int:
    parser = argparse.ArgumentParser(description="Verify a DTRA Quantum DAG ledger snapshot.")
    parser.add_argument("snapshot", nargs="?", help="Path to exported ledger snapshot JSON.")
    parser.add_argument("--plot", help="Optional PNG output path (requires networkx + matplotlib).")
    args = parser.parse_args(argv)

    if not args.snapshot:
        g = DirectedAcyclicGraph(directed=True)
        g.add_edges_from([("root", "a"), ("a", "b"), ("a", "e"), ("b", "c"), ("b", "d"), ("d", "e")])
        print("is_directed:", g.is_directed())
        print("is_dag:", g.is_directed_acyclic_graph())
        print("topological_sort:", g.topological_sort())
        print("shortest_path(root->e):", g.shortest_path("root", "e"))
        print("dag_longest_path:", g.dag_longest_path())
        if args.plot:
            print("Saved plot to:", g.save_plot(args.plot))
        return 0

    res = verify_exported_snapshot_json(args.snapshot)
    print(f"valid={res.is_valid} acyclic={res.is_acyclic} blocks={res.total_blocks}")
    if res.errors:
        for err in res.errors:
            print(f"ERROR: {err}", file=sys.stderr)
        return 1
    if args.plot:
        payload = json.loads(Path(args.snapshot).read_text(encoding="utf-8"))
        blocks = [DtraBlock.from_export_dict(r) for r in payload.get("rounds", [])]
        print("Saved plot to:", build_dag_from_blocks(blocks).save_plot(args.plot))
    return 0


if __name__ == "__main__":
    raise SystemExit(_main())
