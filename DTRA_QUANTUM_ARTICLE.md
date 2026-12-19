# DTRA Quantum: Cross-Device 3-of-4 PQ Resets, Per-Bucket Gamma Gates, Hybrid SOCKS5 Mesh, and Honest Audit Readiness

**By Rev. Joseph W. Lathus — Safeth Ministries**  
*Protocol Overview & Current Build Report — DTRA Sovereign P2P Mainnet (`dtra-pqc-p2p-mainnet-v1` • `0.0.1464649`)*  
*December 19, 2026 • Android Build v32.0 (`versionCode = 32`, `com.aistudio.dtraquantum.vqxkzm`) • Contracts v2.1.0 • © 2026 Safeth Ministries*

---

## Introduction: Engineering Rigor That Survives Code Review

Good privacy engineering doesn't stop at shipping a mechanism—it makes sure every guarantee matches what a skeptical reviewer verifies in code and tests.

**DTRA Quantum v32.0**—built by **Safeth Ministries** for Android (`minSdk = 24`, `targetSdk = 37`) with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** builds—eliminates centralized cloud backends completely (no Firebase, no Firestore, no Google Sign-In). Every device runs **four post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768`) over a sovereign TCP + LAN NSD + hardened Dandelion++ mesh.

This release closes the reviewer follow-up checks on **cross-device reset quorum**, **per-bucket gamma calibration**, **sampler-version binding**, **conservative `UPPER_BOUND` labeling**, **hybrid-network LAN sync**, and **audit submission receipt discipline**—while keeping **v2.1.0 smart contracts** and **automatic tracking deletion on positive feedback** live.

---

## 1. What Was Tightened in v32.0

1. **Cross-Device 3-of-4 PQC Reset Quorum (Local 4 Validators = 1 Device):** Every phone runs four local validators (`alpha`, `beta`, `gamma`, `delta`). `DtraSmartContractEngine` (`DTRA-THRESHOLD-RESET-V2`) now binds `devicePeerId` into every reset signature and deduplicates votes by **distinct peer identity**, not just validator ID. On mainnet, single-admin resets, 2-of-4 distinct devices, **4-of-4 signatures from a single device**, and spoofed `devicePeerId`s are all **rejected with `SecurityException`**. Single-device reset (`isMainnetMode = false`) is tagged `DEV_ONLY_UNPROTECTED_RESET`.
2. **Global (500) + Per-Bucket (200) Gamma Calibration Gates & `samplerVersion` Binding:** `GAMMA-AGE-V1` (`19.28` / `1.61`) stays honestly labeled **`INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA`**. `GammaCalibrationTool.fitPerBucket(...)` enforces **`200` samples per `assetId:denominationBucket`** independently (500 global samples split across 5 buckets = 100/bucket remain unvalidated). `HashRingFallback` now hashes `samplerVersion` directly into the canonical binding digest so old and new rings cannot cross-verify ambiguously.
3. **Conservative `UPPER_BOUND` Label on Dandelion++:** Removed ambiguity between an exact identification probability and a conservative union bound. Under uniform stem selection across $N$ nodes with $k$ colluding relays ($p = k/N$) and stem length $h$, `AuditScreen` displays **`UPPER_BOUND ≤ 1 - (1 - k/N)^h`** (`p₁ = k/N`; mid-stem relays cannot necessarily isolate origin alone).
4. **Tor/I2P SOCKS5 Auto-Probe + Hybrid-Network Graceful Degradation:** Probes local Orbot (`:9050`) and I2P (`:4447`). When unbound, Parity Gate Item #6 honestly shows **`NO PROXY` (`PENDING_TRANSPORT`)** and `.onion`/`.b32.i2p` dials fail cleanly per-call while **LAN and clear-net TCP peers continue syncing DAG consensus uninterrupted** (verified by unit test).
5. **Audit Packet Prepared — Receipt Ledger Pending:** `docs/EXTERNAL_AUDIT_PACKET.md` explicitly records **`PREPARED — NOT YET SUBMITTED`**. Writing the packet does **not** close the `EXTERNAL_AUDIT` gate; moving to `IN_AUDIT` requires a verifiable submission receipt (ePrint ID, NIST on-ramp record, or named cryptographer response), and moving to `PASS` requires a published external report.

---

## 2. Core P0–P3 Privacy & Commerce Architecture

- **Canonical Per-Coin Nullifiers & Separated Rings:** `spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)`. Spend rings accept strictly unspent ledger outputs (`16 min / 32 target`) of matching asset and denomination bucket; `2,000` eligible outputs is a **per-asset/bucket floor**.
- **Denomination Buckets & Hash-Ring Fallback:** Discrete bucket conservation runs live in `DtraConfidentialPrivacyV1.verifyBucketConservation` while ML-LWE lattice range proofs stay in `TESTNET_SPEC`.
- **Automatic Tracking Deletion on Positive Feedback:** Plaintext tracking never enters ledger blocks or P2P wire snapshots. Upon **positive feedback (4–5★ + armored `ML-DSA-65` PGP approval)**, Room rows, contract caches (`DtraEscrowTrackFeedbackV1`), pending/sealed ledger records (`DELETED_ON_POSITIVE_FEEDBACK`), and P2P wire DTOs are **automatically purged everywhere**, while chain audits pass **only** when backed by a signed `ESCROW_RELEASE` attestation.
- **Anonymous Listings, Protected NFTs & RAM-Only PGP Chat:** Per-trade ephemeral listing keys, `FLAG_SECURE` Image NFTs, and volatile `CharArray` RAM-only PGP chat wiped with `\u0000` on TTL (`10s–15m`), **Burn on View** (`5s`), remote `ChatWipeSignal`, or panic wipe.
- **Keystore Vault & Default-ON Privacy:** Android Keystore AES-256-GCM (StrongBox/TEE), `PBKDF2WithHmacSHA256` (120k rounds) encrypted exports, and view-key delegation defaulting strictly **OFF**.

---

## 3. Smart Contracts v2.1.0 & Tokenomics

All five contracts in `/contracts/` and `app/src/main/java/com/example/dlt/contracts/` remain synchronized at **v2.1.0**:
- **`DtraProductMarketV1`** (`0.0.1464649-MKT`) — Default-ON anonymous listings, per-trade ephemeral keys, custom categories, `FLAG_SECURE` Image NFTs.
- **`DtraEscrowTrackFeedbackV1`** (`0.0.1464649-ESC`) — Salted `SHA3-256` tracking commitments, **auto-delete tracking on positive feedback**, `wipeEphemeralChat` signal.
- **`DtraCsvSafethSwapV1`** (`0.0.1464649-CSV`) — Real exported CSV only, `SHA3-256` PII redaction, anti-replay digest guard.
- **`DtraWalletVaultV1`** (`0.0.1464649-WLT`) — `SAFETH` (`3.14B` genesis, `$0.10`, mintable, `0.0005 SAFETH` team reserve), `SFT` (`21M` cap, `$1.00`), `DTRA` (`10M` cap, `$10.00` base Oracle), 1-click launch.
- **`DtraConfidentialPrivacyV1`** (`0.0.1464649-ZKP`) — Canonical nullifier `verifyDagRingTransfer`, `verifyBucketConservation`, `verifyEphemeralPgpSession`.

Admin Control Wallet (`JoeTattooski@gmail.com`) provides **One-Click Launch All 3 Tokens & 5 Smart Contracts** and **Threshold Reset & Redeploy 5 SC (3/4 Devices)**.

---

## 4. Live 10-Point Parity Gate & Verified Build (**61 / 61 Passing**)

On a fresh genesis node:
- **`VERIFIED` (`PASS`):** Canonical nullifiers (#1), tracking auto-delete on positive feedback (#7), ephemeral listing keys (#8), Keystore/cross-device 3/4 quorum/view-key OFF (#10).
- **`TESTNET SPEC`:** Gamma prior (`500` global / `200` per bucket) (#2), ML-LWE lattice range proofs (#3).
- **`PENDING`:** Per-bucket spend pool `>= 2,000` (#4), `/24` subnet diversity `>= 4` with conservative `UPPER_BOUND` (#5).
- **`NO PROXY` (`PENDING_TRANSPORT`):** Tor/I2P SOCKS5 unbound; hybrid LAN/clear-net sync continues (#6).
- **`AUDIT NEEDED` (`EXTERNAL_AUDIT`):** `docs/EXTERNAL_AUDIT_PACKET.md` **`PREPARED — NOT YET SUBMITTED`** (#9).

Verified on **December 19, 2026** via `./gradlew :app:testDebugUnitTest --no-daemon` and `compile_applet` (**61 / 61 tests passing**, `0` failures, `0` errors, `0` skipped across **13 suites**). Reproducible builds via `./build-android.sh`, `build-windows.bat`, and `.github/workflows/build.yml`.

*© 2026 Safeth Ministries. All Rights Reserved.*
