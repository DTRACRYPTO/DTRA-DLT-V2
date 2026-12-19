# DTRA Quantum — External Cryptanalysis & Audit Submission Packet (v2.1.0)

**Gate Status:** `EXTERNAL_AUDIT` — **`PREPARED — NOT YET SUBMITTED`**  
**Important:** Publishing this file is a *prerequisite*, **not** gate closure. The gate transitions as:
1. **`PREPARED` (current):** Parameters, formulas, and reproducible tests documented locally.
2. **`IN_AUDIT`:** Requires a verifiable external submission receipt (ePrint ID, NIST on-ramp record, or named cryptographer email thread/SHA-256).
3. **`PASS`:** Requires a completed, publicly linked third-party review report.

---

## 1. Scope & Exact Source Files

| Subsystem | Source Path | Primary Review Target |
|---|---|---|
| ML-LSAG v2 Ring Signature | `app/src/main/java/com/example/crypto/DagRingSignatureEngine.kt` | Lattice ring arithmetic, canonical nullifier, rejection sampling, gamma decoy sampler (`GAMMA-AGE-V1`) |
| Privacy Primitives & Gate | `app/src/main/java/com/example/crypto/DagPrivacyPrimitives.kt` | Ring separation, denomination buckets, `samplerVersion`-bound hash-ring fallback, conservative `UPPER_BOUND`, per-bucket `GammaCalibrationTool`, `MoneroParityGate` |
| Ephemeral PGP / RAM Wipe | `app/src/main/java/com/example/crypto/PgpMessageEngine.kt` | Ephemeral session encryption & RAM-only buffer handling |
| P2P Mesh & Hybrid SOCKS5 | `app/src/main/java/com/example/p2p/DtraP2pMeshEngine.kt` | Dandelion++ stem/fluff relay, Orbot `:9050` / I2P `:4447` SOCKS5 auto-probe, graceful LAN/clear-net fallback |
| Cross-Device Reset Quorum | `app/src/main/java/com/example/dlt/DtraSmartContractEngine.kt` | Cross-device 3-of-4 PQC reset quorum (`DTRA-THRESHOLD-RESET-V2`, deduplicated by `devicePeerId`) |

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
- **Spend pool gate:** `MIN_SPEND_POOL_THRESHOLD = 2_000` (per asset/bucket floor; note that while amounts use discrete buckets, total outputs divided across 6 buckets reduces per-bucket pools until lattice range proofs ship)
- **Conservative symmetric fallback (sampler-version bound):** `DTRA-HASH-RING-FALLBACK-SHA3-V1` hashes `schemeId | samplerVersion | canonicalNullifier | dagAnchor | keyImage | sortedMemberPubKeyDigests`, preventing cross-verification ambiguity if `GAMMA-AGE-V1` is later bumped to `GAMMA-AGE-V2`.

### Canonical Per-Coin Nullifier (Consensus Hard Rule)
```text
spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)
I          := H_p(oneTimeOutputPubKey || assetId) * s_signer  mod q
```
Verifiers recompute `spendNonce` from the declared ledger input (`oneTimeOutputPubKey` + `assetId`) and reject any proof with a mismatched `spendNonce`, duplicate key image `I`, tampered `hashFallbackDigestHex`, or mismatched `samplerVersion`. **`samplerVersion` is included in the ring proof envelope (`DagRingProof.samplerVersion`) and must match the signer's declared version during verification.**

---

## 3. Passive Adversary `UPPER_BOUND` (Dandelion++ Relay)

Heuristic scaling multipliers have been removed. Under independent uniform stem selection across $N$ nodes with $k$ passively colluding relays ($p = k / N$) and stem length $h$:

- **Exact first-hop capture probability:** $p_1 = \frac{k}{N}$
- **Conservative union upper bound:**
  $$\text{UPPER\_BOUND} = 1 - \left(1 - \frac{k}{N}\right)^h$$

Model identifier: `STEM_CAPTURE_UPPER_BOUND: 1-(1-k/N)^h (stem-hop capture only; excludes timing, fluff-phase & topology)`.  
Note: A single mid-stem relay cannot necessarily isolate the origin alone, so this value is strictly a **stem-capture upper bound** (labeled `STEM-CAPTURE UPPER_BOUND` in `AuditScreen`), not an exact identification probability or a whole-network anonymity claim. Timing correlation (120–650 ms hop delay is a mitigation, not a proven bound), fluff-phase correlation, and non-uniform graph topologies are not bounded here.

---

## 4. Decoy Distribution (`GAMMA-AGE-V1`) — Global & Per-Bucket Gates

- Current defaults: `GAMMA_SHAPE = 19.28`, `GAMMA_RATE = 1.61`.
- **Honest validation status:** `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA`.
- `GammaCalibrationTool` enforces **two distinct sample gates**:
  - **Global gate:** `MIN_CALIBRATION_SPENDS_GLOBAL = 500` observed inter-spend round ages.
  - **Per-bucket gate:** `MIN_CALIBRATION_SPENDS_PER_BUCKET = 200` samples **per `assetId:denominationBucket`** via `fitPerBucket(...)`. A global 500-sample fit spread across 5–6 buckets leaves ~80–100 samples/bucket, which remains `INHERITED_MONERO_PRIOR` until each bucket clears 200 samples independently.
- Changing sampler parameters requires bumping `GAMMA_SAMPLER_VERSION`, which is bound inside `HashRingFallback` so old and new rings never cross-verify ambiguously.

---

## 5. Tor / I2P Transport & Hybrid-Network Degradation

- `DtraP2pMeshEngine` probes local SOCKS5 proxies on `127.0.0.1:9050` (Orbot/Tor) and `127.0.0.1:4447` (I2P).
- **Hybrid-network behavior:**
  - When a proxy is bound, `.onion` / `.b32.i2p` outbound sockets route via `Proxy.Type.SOCKS` with unresolved DNS.
  - When no proxy is bound (`PENDING_TRANSPORT` / `NO PROXY`), `.onion` / `.b32.i2p` dials fail cleanly per-call and are skipped, while **LAN and clear-net TCP peers continue syncing DAG consensus uninterrupted**.
- No embedded Tor/I2P daemon is bundled inside the APK.

---

## 6. Cross-Device 3-of-4 PQC Mainnet Reset Quorum

- Every device runs four local validators (`alpha`, `beta`, `gamma`, `delta`). **Four local validators on one phone count as ONE device vote**, not four.
- `DtraSmartContractEngine.resetAndRedeployAllContracts(...)` defaults to `isMainnetMode = true` and enforces `THRESHOLD_RESET_QUORUM = 3` **DISTINCT device peer identities** (`resolveDevicePeerId(node)` bound to `ownerUid` / `"local-device"`).
- Canonical signed message:
  ```text
  DTRA-THRESHOLD-RESET-V2|round=<roundNumber>|reason=<reason>|peer=<devicePeerId>
  ```
- Any reset attempt supplying:
  - single-admin (0 approvals),
  - 3-of-4 or 4-of-4 signatures from a **single device**, or
  - spoofed `devicePeerId` values mismatched against the validator registry
  - **a `devicePeerId` vote is only accepted if the signing key is currently established as a live P2P peer**
  - 3 distinct profiles/identities sharing 1 network endpoint (endpoint-deduplicated to 1 vote)
  throws `SecurityException` on mainnet. Single-device reset (`isMainnetMode = false`) is tagged `DEV_ONLY_UNPROTECTED_RESET`.

---

## 7. Open Questions for Independent Reviewers

1. **Lattice soundness & zero-knowledge:** Is $N = 64, q = 8{,}380{,}417, M = 2, K = 3$ with uniform masking bound $32{,}767$ sufficient for 128-bit post-quantum security against modern BKZ reduction, and does rejection sampling $\|z_j\|_\infty \le 32{,}739$ leak any statistical bias across repeated signatures?
2. **Forking Lemma & linkability:** Formal proof (or counterexample) of unforgeability, signer ambiguity, and linkability for `DTRA-ML-LSAG-DAG-V2` in the ROM/QROM setting, including the `samplerVersion`-bound `DTRA-HASH-RING-FALLBACK-SHA3-V1` digest.
3. **Key-image domain separation:** Verify that `H_p(oneTimeOutputPubKey || assetId)` prevents cross-asset collisions and small-order issues in $R_q$.
4. **Denomination buckets -> Lattice range proofs:** Evaluate the migration path from per-bucket discrete conservation to ML-LWE / LaBRADOR-style range proofs.
5. **Eclipse & traffic-analysis resistance:** Assess peer scoring thresholds, `/24` subnet heuristics, hybrid LAN/onion downgrade surface, and fixed-bucket padding under an active global adversary.
6. **Cross-device reset quorum & key rotation:** Review `DTRA-THRESHOLD-RESET-V2` for cross-epoch replay or Sybil peer-ID minting risks.

---

## 8. Reproducible Verification Command

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

Primary hardening test suite: `app/src/test/java/com/example/PrivacyHardeningP0ToP3Test.kt` (covers intra-device 3-of-4 & 4-of-4 rejection, 3 identities on 1 network endpoint rejection, non-live peer rejection, cross-device 3-of-4 acceptance, spoofed `devicePeerId` rejection, per-bucket gamma gate, `samplerVersion` binding mismatch, `STEM-CAPTURE UPPER_BOUND` formula, and hybrid-network LAN sync with Tor proxy unbound).

---

## 9. Submission Receipt & Gate Status Ledger

| Field | Current Value |
|---|---|
| Gate State | **`PREPARED — NOT YET SUBMITTED`** (`EXTERNAL_AUDIT` / `AUDIT NEEDED`) |
| External Audit Firm / Researcher | *TBD — Not Yet Submitted* |
| Submission Channel (ePrint / NIST / Direct Email) | *TBD* |
| Submission Receipt / Tracking ID | *TBD* |
| Commit / Tag Submitted | *TBD* |
| Packet SHA-256 at Submission | *TBD* |
| Final Public Report URL & Date | *TBD* |
