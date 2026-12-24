# DTRA Quantum Python DAG Engine & Verifier

Pure-Python 3 mirror of the Kotlin consensus DAG (`DltConsensusEngine.kt`).

- **Zero required dependencies** (`hashlib.sha3_256` matches Android byte-for-byte on `DTRA-DAG-EVT-V3|...`).
- **Graph algorithms:** `is_directed()`, `is_directed_acyclic_graph()`, `topological_sort()`, `shortest_path()`, `dag_longest_path()`, `roots()`.
- **Consensus safety checks:** SHA3-256 block header verification, `selfParentHash` chain link, `otherParentHash` self-loop/future-parent cycle rejection, duplicate hash rejection, strict `index` and `consensusRound` monotonicity, and topological cycle detection.
- **Optional visualization:** install `networkx` and `matplotlib` to use `--plot out.png` or `DirectedAcyclicGraph.save_plot(...)`.

## Usage

```bash
# Run sample DAG demo
python3 python_dag/dtra_dag.py

# Audit a ledger snapshot exported from the DTRA Quantum Android app
python3 python_dag/dtra_dag.py path/to/snapshot.json

# Run tests
python3 -m unittest discover -s python_dag -v
```
