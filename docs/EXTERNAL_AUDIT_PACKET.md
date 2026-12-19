# DTRA Quantum — External Cryptanalysis & Audit Submission Packet (v2.1.0)

**Status:** `EXTERNAL_AUDIT` — **Not yet audited by an independent third party.**  
This packet exists so external cryptographers and security auditors can inspect, reproduce, and attempt to break DTRA's post-quantum ring signature, decoy selection, Dandelion++ relay bounds, and smart-contract reset authorization directly from the codebase.

---

## 1. Scope & Exact Source Files

| Subsystem | Source Path | Primary Review Target |
|---|---|---|
| ML-LSAG v2 Ring Signature | `app/src/main/java/com/example/crypto/DagRingSignatureEngine.kt` | Lattice ring arithmetic, canonical nullifier, rejection sampling, gamma decoy sampler |
| Privacy Primitives & Gate | `app/src/main/java/com/example/crypto/DagPrivacyPrimitives.kt` | Ring separation, denomination buckets, hash-ring fallback, derived adversary bound, `GammaCalibrationTool`, `MoneroParityGate` |
| Ephemeral PGP / RAM Wipe | `app/src/main/java/com/example/crypto/PgpMessageEngine.kt` | Ephemeral session encryption & RAM-only buffer handling |
| P2P Mesh & SOCKS5 Overlay | `app/src/main/java/com/example/p2p/DtraP2pMeshEngine.kt` | Dandelion++ stem/fluff relay, Orbot `:9050` / I2P `:4447` SOCKS5 proxy binding, peer scoring |
| Threshold Contract Reset | `app/src/main/java/com/example/dlt/DtraSmartContractEngine.kt` | 3-of-4 PQC validator quorum verification (`THRESHOLD_RESET_QUORUM = 3`) |

---

## 2. ML-LSAG v2 Algebraic Parameters (`DTRA-ML-LSAG-DAG-V2`)

- **Ring:** $R_q = \mathbb{Z}_q[X] / (X^N + 1)$
- **Ring degree:** $N = 64$ (`RING_DEGREE_N = 64`)
- **Modulus:** $q = 8{,}380{,}417$ (`MODULUS_Q = 8380417L`)
- **Module dimensions:** $M = 2$, $K = 3$ (`MODULE_ROWS_M = 2`, `MODULE_COLS_K = 3`)
- **Public matrix seed:** `"DTRA-DAG-ML-LSAG-MATRIX-A-V1"` (zero trusted setup)
- **Challenge weight:** $28$ (`CHALLENGE_WEIGHT = 28`)
- **Mask bound:** $32{,}767$ (`MASK_BOUND = 32767`)
- **Response norm bound:** $\|z_j\|_\infty \le 32{,}739$ (`RESPONSE_NORM_BOUND = MASK_BOUND - CHALLENGE_WEIGHT`)
- **Ring size policy:** `DEFAULT_MIN_RING_SIZE = 16`, `TARGET_RING_SIZE = 32`
- **Spend pool gate:** `MIN_SPEND_POOL_THRESHOLD = 2_000`
- **Conservative symmetric fallback:** `DTRA-HASH-RING-FALLBACK-SHA3-V1` (SHA3-256 binding digest over canonical nullifier, DAG anchor, key image, and sorted member pubkey digests)

### Canonical Per-Coin Nullifier (Consensus Hard Rule)
```text
spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)
I          := H_p(oneTimeOutputPubKey || assetId) * s_signer  mod q
```
Verifiers recompute `spendNonce` from the declared ledger input (`oneTimeOutputPubKey` + `assetId`) and reject any proof with a mismatched `spendNonce`, duplicate key image `I`, or tampered `hashFallbackDigestHex`.

---

## 3. Passive Adversary Bound (Dandelion++ Relay)

Heuristic scaling multipliers have been removed. Under independent uniform stem selection across $N$ nodes with $k$ passively colluding relays ($p = k / N$) and stem length $h$:

- **Exact first-hop capture probability:** $p_1 = \frac{k}{N}$
- **Conservative union upper bound (any relay on $h$-hop stem colludes):**
  $$\varepsilon_{\text{upper}} = 1 - \left(1 - \frac{k}{N}\right)^h$$

Model identifier: `DERIVED_UNION_UPPER_BOUND: 1-(1-k/N)^h (first-hop p=k/N)`.  
Note: Timing correlation and non-uniform topology graphs are **not** bounded by this formula and require Tor/I2P SOCKS5 overlay transport (`isOnionProxyBound == true`) plus cover traffic analysis.

---

## 4. Decoy Distribution (`GAMMA-AGE-V1`) — Inherited Prior Disclosure

- Current defaults: `GAMMA_SHAPE = 19.28`, `GAMMA_RATE = 1.61`.
- **Honest validation status:** `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA`.
- These constants are inherited from Monero's reference age distribution and are **not yet empirically fitted to DTRA-native traffic**.
- Re-fit using `GammaCalibrationTool.fitAndValidate(observedSpendAgesRounds)` (method-of-moments estimator: $\hat{\alpha} = \bar{x}^2 / s^2$, $\hat{\beta} = \bar{x} / s^2$) once at least `MIN_CALIBRATION_SPENDS = 500` real DTRA testnet spends are observed.
- Parity Gate Item #2 reports `TESTNET_SPEC` until `gammaSampleCount >= 500`.

---

## 5. Tor / I2P Transport Binding Disclosure

- Shareable invite URIs (`P2pInviteCodec`) strip raw IP addresses and carry `.onion` rendezvous tags.
- `DtraP2pMeshEngine` probes local SOCKS5 proxies on `127.0.0.1:9050` (Orbot/Tor) and `127.0.0.1:4447` (I2P) and routes `.onion` / `.b32.i2p` outbound sockets via `java.net.Proxy(Proxy.Type.SOCKS, ...)`.
- No embedded Tor/I2P daemon is bundled inside the APK. Parity Gate Item #6 honestly reports `PENDING_TRANSPORT` (`NO PROXY`) whenever no local SOCKS5 proxy is bound.

---

## 6. Mainnet Contract Reset Authorization

- `DtraSmartContractEngine.resetAndRedeployAllContracts(...)` defaults to `isMainnetMode = true` and enforces `THRESHOLD_RESET_QUORUM = 3` distinct verified PQC validator signatures over:
  ```text
  DTRA-THRESHOLD-RESET-V1|round=<roundNumber>|reason=<reason>
  ```
- Single-admin reset (`isMainnetMode = false`) is tagged `DEV_ONLY_UNPROTECTED_RESET` and is blocked on mainnet code paths.

---

## 7. Open Questions for Independent Reviewers

1. **Lattice soundness & zero-knowledge:** Is $N = 64, q = 8{,}380{,}417, M = 2, K = 3$ with uniform masking bound $32{,}767$ sufficient for 128-bit post-quantum security against modern BKZ lattice reduction, and does rejection sampling $\|z_j\|_\infty \le 32{,}739$ leak any statistical bias across repeated signatures?
2. **Forking Lemma & linkability:** Provide a formal proof (or counterexample) of unforgeability, signer ambiguity, and linkability for `DTRA-ML-LSAG-DAG-V2` in the Random Oracle / QROM setting, including the `DTRA-HASH-RING-FALLBACK-SHA3-V1` binding.
3. **Key-image domain separation:** Verify that `H_p(oneTimeOutputPubKey || assetId)` prevents cross-asset collisions and subgroup/small-order issues in $R_q$.
4. **Denomination buckets -> Lattice range proofs:** Evaluate the roadmap from discrete bucket conservation (`DenominationBuckets`) to full ML-LWE / LaBRADOR-style range proofs without leaking bucket-change patterns.
5. **Eclipse & traffic-analysis resistance:** Assess peer scoring thresholds, `/24` subnet heuristics, and fixed-bucket JSON padding (`1024..262144` bytes) under an active global adversary.
6. **Reset quorum replay & key rotation:** Review `canonicalThresholdResetMessage` for cross-chain or cross-epoch replay vectors if validator sets rotate.

---

## 8. Reproducible Verification Command

Run the local JVM/Robolectric test suite from the repository root:

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

Primary hardening test suite: `app/src/test/java/com/example/PrivacyHardeningP0ToP3Test.kt`.

---

## 9. Reviewer Sign-Off (Pending)

| Field | Value |
|---|---|
| External Audit Firm / Researcher | *TBD — Not Yet Engaged* |
| Commit / Tag Audited | *TBD* |
| Report URL & SHA-256 | *TBD* |
| Date Completed | *TBD* |
