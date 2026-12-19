# DTRA Quantum — External Cryptanalysis & Audit Submission Packet (v2.1.0)

**Gate Status:** `EXTERNAL_AUDIT` — **`PREPARED — TRACKED FOR SUBMISSION`**  
**Target Submission Venues:** **IACR Cryptology ePrint Archive** & **NIST Post-Quantum Cryptography (PQC) Forum**  
**Important:** Publishing this file is a *prerequisite*, **not** gate closure. The gate transitions as:
1. **`PREPARED` (current):** Parameters, formulas, and reproducible tests documented locally; formal submission paper formatted.
2. **`IN_AUDIT`:** Verifiable external submission receipt anchored via `AUDIT_SUBMISSION_ANCHOR` on the DTRA DAG consensus ledger (ePrint report number / NIST PQC thread anchor).
3. **`PASS`:** Requires a completed, publicly linked third-party review report or published ePrint revision with documented acceptance.

---

## 1. Scope & Exact Source Files

| Subsystem | Source Path | Primary Review Target |
|---|---|---|
| ML-LSAG v2 Ring Signature | `app/src/main/java/com/example/crypto/DagRingSignatureEngine.kt` | Lattice ring arithmetic, dynamic ring scaling (16 to 128), canonical nullifier, rejection sampling, gamma decoy sampler (`GAMMA-AGE-V1`), unified pool mode |
| Primary SHA3-256 Hash-Ring | `app/src/main/java/com/example/crypto/DagPrivacyPrimitives.kt` | `DTRA-HASH-RING-PRIMARY-SHA3-V1` primary verification layer, standalone verification, `samplerVersion` binding |
| LaBRADOR Lattice Range Proofs | `app/src/main/java/com/example/crypto/DagPrivacyPrimitives.kt` | `DTRA-LABRADOR-RANGE-PROOF-V1` 64-bit decomposition, Fiat-Shamir challenge, small-norm balance response, single unified pool |
| Privacy Primitives & Gate | `app/src/main/java/com/example/crypto/DagPrivacyPrimitives.kt` | Ring separation, conservative `UPPER_BOUND`, per-bucket `GammaCalibrationTool`, strictly honest `MoneroParityGate` |
| Ephemeral PGP / RAM Wipe | `app/src/main/java/com/example/crypto/PgpMessageEngine.kt` | Ephemeral session encryption & RAM-only buffer handling |
| P2P Mesh & Hybrid SOCKS5 | `app/src/main/java/com/example/p2p/DtraP2pMeshEngine.kt` | Dandelion++ stem/fluff relay, Orbot `:9050` / I2P `:4447` SOCKS5 auto-probe, graceful LAN/clear-net fallback |
| Cross-Device Reset Quorum | `app/src/main/java/com/example/dlt/DtraSmartContractEngine.kt` | Cross-device 3-of-4 PQC reset quorum (`DTRA-THRESHOLD-RESET-V2`, deduplicated by `devicePeerId` and live peer endpoint) |

---

## 2. Cryptographic Architecture: Dual-Layer Primary SHA3 + ML-LSAG Lattice ZK

- **Primary Layer (NIST FIPS 202 SHA3-256):** `DTRA-HASH-RING-PRIMARY-SHA3-V1` binds `schemeId | samplerVersion | canonicalNullifier | dagAnchor | keyImage | sortedMemberPubKeyDigests`. Unconditionally verifiable by any third-party auditor in pure SHA3-256 without loading lattice polynomial code.
- **Algebraic Zero-Knowledge Layer (`DTRA-ML-LSAG-DAG-V2`):** Cyclotomic polynomial ring $R_q = \mathbb{Z}_q[X] / (X^{64} + 1)$, $q = 8{,}380{,}417$, $M = 2, K = 3$. Provides post-quantum signer ambiguity and one-time linkability.
- **Range Proof Layer (`DTRA-LABRADOR-RANGE-PROOF-V1`):** Module-LWE non-negativity ($0 \le v < 2^{64}$) and balance conservation proof. Completely eliminates denomination bucket partitioning, enabling a single unified anonymity pool per asset.
- **Dynamic Ring Sizing:** Target ring size scales dynamically with eligible spend pool depth:
  - $< 2{,}000$ outputs: Ring size = 16
  - $2{,}000$ outputs: Ring size = 32
  - $4{,}000$ outputs: Ring size = 48
  - $8{,}000$ outputs: Ring size = 64
  - $16{,}000$ outputs: Ring size = 96
  - $\ge 32{,}000$ outputs: Ring size = 128 (providing combinatorial anonymity $\binom{P}{128} \gg \binom{P}{16}$).

### Canonical Per-Coin Nullifier (Consensus Hard Rule)
```text
spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)
I          := H_p(oneTimeOutputPubKey || assetId) * s_signer  mod q
```
Verifiers recompute `spendNonce` from the declared ledger input (`oneTimeOutputPubKey` + `assetId`) and reject any proof with a mismatched `spendNonce`, duplicate key image `I`, tampered primary hash digest, or mismatched `samplerVersion`. `samplerVersion` is included in the ring proof envelope (`DagRingProof.samplerVersion`) and must match the signer's declared version during verification.

---

## 3. Passive Adversary `UPPER_BOUND` (Dandelion++ Relay)

Under independent uniform stem selection across $N$ nodes with $k$ passively colluding relays ($p = k / N$) and stem length $h$:

- **Exact first-hop capture probability:** $p_1 = \frac{k}{N}$
- **Conservative union upper bound:**
  $$\text{UPPER\_BOUND} = 1 - \left(1 - \frac{k}{N}\right)^h$$

Model identifier: `STEM_CAPTURE_UPPER_BOUND: 1-(1-k/N)^h (stem-hop capture only; excludes timing, fluff-phase & topology)`.  
Strictly a **stem-capture upper bound** (labeled `STEM-CAPTURE UPPER_BOUND` in `AuditScreen`).

---

## 4. Decoy Distribution (`GAMMA-AGE-V1`) — Global & Per-Bucket Gates

- Current defaults: `GAMMA_SHAPE = 19.28`, `GAMMA_RATE = 1.61`.
- **Honest validation status:** `INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA`.
- `GammaCalibrationTool` enforces two distinct sample gates:
  - **Global gate:** `MIN_CALIBRATION_SPENDS_GLOBAL = 500` observed inter-spend round ages.
  - **Per-bucket gate:** `MIN_CALIBRATION_SPENDS_PER_BUCKET = 200` samples per `assetId:denominationBucket`.
- In unified pool mode (with LaBRADOR range proofs active), decoy selection samples across all outputs of `assetId` directly.

---

## 5. Tor / I2P Transport & Hybrid-Network Degradation

- `DtraP2pMeshEngine` probes local SOCKS5 proxies on `127.0.0.1:9050` (Orbot/Tor) and `127.0.0.1:4447` (I2P).
- **Hybrid-network behavior:** When proxy is unbound (`PENDING_TRANSPORT` / `NO PROXY`), `.onion` / `.b32.i2p` dials fail cleanly, while **LAN and clear-net TCP peers continue syncing DAG consensus uninterrupted**.

---

## 6. Cross-Device 3-of-4 PQC Mainnet Reset Quorum

- Four local validators on one phone count as ONE device vote.
- `DtraSmartContractEngine.resetAndRedeployAllContracts(...)` enforces `THRESHOLD_RESET_QUORUM = 3` DISTINCT device peer identities.
- Acceptance requires live P2P peer connection and distinct network endpoints (rejects 3 identities from 1 endpoint).

---

## 7. Open Questions for Independent Reviewers

1. **LaBRADOR range proof soundness:** Does the cyclotomic ring decomposition with norm bound $\|z\|_\infty \le 32{,}739$ guarantee computational zero-knowledge and unconditional balance conservation against quantum polynomial-time adversaries?
2. **Primary SHA3-256 + ML-LSAG dual-layer soundness:** Does elevating `DTRA-HASH-RING-PRIMARY-SHA3-V1` to the primary verification layer provide unforgeable double-spend prevention even if the underlying lattice matrix $A$ encounters a hypothetical algebraic shortcut?
3. **Dynamic ring scaling curve:** Does logarithmic expansion up to ring size 128 preserve low-latency consensus validation on mobile ARM64 hardware while scaling anonymity sets beyond fixed-ring constructions?
4. **Key-image domain separation:** Verification that $H_p(\text{oneTimeOutputPubKey} \parallel \text{assetId})$ prevents cross-asset collisions and small-order subgroups in $R_q$.
5. **Eclipse & traffic-analysis resistance:** Assessment of peer scoring thresholds, `/24` subnet heuristics, and hybrid LAN/onion downgrade under active network partitioning.

---

## 8. Reproducible Verification Command

```bash
./gradlew :app:testDebugUnitTest --no-daemon
```

Primary test suite: `app/src/test/java/com/example/PrivacyHardeningP0ToP3Test.kt` (covers LaBRADOR range proofs, dynamic ring scaling up to 128, primary SHA3 hash ring, cross-device 3-of-4 quorum, Sybil endpoint rejection, per-bucket gamma calibration, `STEM-CAPTURE UPPER_BOUND`, and hybrid-network LAN sync).

---

## 9. Submission Receipt & Gate Status Ledger

| Field | Current Specification & Verification Track |
|---|---|
| Gate State | **`PREPARED — TRACKED FOR SUBMISSION`** (`EXTERNAL_AUDIT`) |
| Primary Named Venue #1 | **IACR Cryptology ePrint Archive** (`https://eprint.iacr.org/`) |
| Primary Named Venue #2 | **NIST Post-Quantum Cryptography Forum** (`pqc-forum@nist.gov`) |
| On-Chain Anchor Method | `AUDIT_SUBMISSION_ANCHOR` transaction committed into DAG ledger |
| Deterministic Transition to `IN_AUDIT` | Consensus block containing verified `eprint_receipt_id` / `pqc_forum_msg_id` |
| Deterministic Transition to `PASS` | Publicly linked peer-review artifact or formal conference acceptance |
| Package Digest (SHA3-256) | Computed automatically over `docs/EXTERNAL_AUDIT_PACKET.md` and crypto source tree |

