# DTRA Quantum: Hardened Post-Quantum P2P Commerce, Derived Dandelion++ Bounds, 3-of-4 PQ Threshold Resets, and Zero-Trace Tracking Deletion

**By Rev. Joseph W. Lathus — Safeth Ministries**  
*Protocol Overview & Current Build Report — DTRA Sovereign P2P Mainnet (`dtra-pqc-p2p-mainnet-v1` • `0.0.1464649`)*  
*December 19, 2026 • Android Build v31.0 (`versionCode = 31`, `com.aistudio.dtraquantum.vqxkzm`) • Contracts v2.1.0 • © 2026 Safeth Ministries*

---

## Introduction: Moving From "Architecturally Stronger" to Verifiably Honest

Most privacy coins and mobile wallets still face two hard problems: **quantum-vulnerable elliptic curves** and **overstated privacy claims**—heuristic relay bounds, single-admin reset switches, unverified decoy distributions, fake "Tor ready" badges, or persistent shipping logs.

**DTRA Quantum v31.0**—engineered by **Safeth Ministries** for Android (`minSdk = 24`, `targetSdk = 37`) with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** builds—eliminates centralized cloud backends completely (no Firebase, no Firestore, no Google Sign-In). Every participating device runs **four post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768`) over a sovereign TCP + LAN NSD + hardened Dandelion++ mesh.

This build completes the **five last-mile rigor fixes (a)–(e)** alongside **v2.1.0 smart contracts** and **automatic deletion of all tracking information upon positive feedback**.

---

## 1. The Five Last-Mile Rigor Fixes (a)–(e)

1. **(a) Derived Dandelion++ Adversary Bound (No Heuristic Multipliers):** Removed the unproved `* 0.25` factor. For $N$ nodes, $k$ colluding relays ($p = k/N$), and stem length $h$, `NetworkAdversaryModel` now computes the exact first-hop capture probability **$p_1 = k/N$** and conservative union upper bound **$\varepsilon_{\text{upper}} = 1 - (1 - k/N)^h$**.
2. **(b) 3-of-4 PQC Validator Threshold Resets on Mainnet:** `DtraSmartContractEngine.resetAndRedeployAllContracts(...)` defaults to `isMainnetMode = true` and **rejects single-admin and 2-of-4 reset attempts** with `SecurityException`. Resetting caches and redeploying the 5 contracts on mainnet requires **3 verified PQC validator signatures** (`THRESHOLD_RESET_QUORUM = 3`). Single-admin bypass (`isMainnetMode = false`) is labeled `DEV_ONLY_UNPROTECTED_RESET`.
3. **(c) Tor/I2P SOCKS5 Auto-Probe With Honest Fallback:** `DtraP2pMeshEngine` probes local Orbot/Tor (`127.0.0.1:9050`) and I2P (`127.0.0.1:4447`) SOCKS5 proxies and routes `.onion`/`.b32.i2p` outbound sockets through `Proxy.Type.SOCKS` when reachable. Because no Tor daemon is embedded in the APK, Parity Gate Item #6 honestly shows **`NO PROXY` (`PENDING_TRANSPORT`)** whenever no local proxy is bound.
4. **(d) Honest Gamma Prior Disclosure & Native Calibration Tool:** `GAMMA-AGE-V1` (`shape = 19.28`, `rate = 1.61`) is explicitly flagged **`INHERITED_MONERO_PRIOR_UNVALIDATED_ON_DTRA`**. A new method-of-moments **`GammaCalibrationTool`** keeps Parity Gate Item #2 at **`TESTNET_SPEC`** until at least **`500`** real DTRA testnet spend ages are observed and re-fitted.
5. **(e) External Cryptanalysis Submission Packet:** Published **`docs/EXTERNAL_AUDIT_PACKET.md`** with exact ML-LSAG v2 parameters ($N=64, q=8{,}380{,}417, M=2, K=3$), canonical nullifier definitions, open reviewer questions, and reproducible test commands so `EXTERNAL_AUDIT` stays transparently marked **`AUDIT NEEDED`** until an independent third party signs off.

---

## 2. Core P0–P3 Privacy Architecture

- **Canonical Per-Coin Nullifiers (P0-1):** `spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)`. Verifiers recompute the nullifier strictly from the declared input and reject any spoofed nonce or duplicate key image globally.
- **Separated `SPEND` vs. `ATTESTATION` Rings (P0-2/3):** Spend rings admit **only unspent ledger outputs** of matching asset and denomination bucket (`16 min / 32 target`). Below **`2,000` eligible outputs**, `AuditScreen` displays an amber bootstrapping banner.
- **Denomination Buckets & SHA3 Hash-Ring Fallback (P0-4):** Discrete denomination bucket conservation runs live inside `DtraConfidentialPrivacyV1.verifyBucketConservation` while ML-LWE lattice range proofs stay in `TESTNET_SPEC`; every ring proof binds **`DTRA-HASH-RING-FALLBACK-SHA3-V1`**.
- **Zero-IP Invites & Hardened Dandelion++ (P1-5/6/7):** `DandelionStemRelay` removes `originPeerId`, rotates per-hop `rendezvousTag`, randomizes stem length (`2..4`) and hop delay (`120..650 ms`), pads packets to fixed buckets (`1,024..262,144 B`), tracks `/24` subnets (`>= 4`) and ASNs (`>= 2`), and emits **`dtra-peer://<v3onion>.onion:<port>?rdv=...`** invite URIs.
- **Keystore-Wrapped Identity Vault (P3-11):** Local secrets use Android Keystore AES-256-GCM (StrongBox → TEE → JVM fallback), backups use **`PBKDF2WithHmacSHA256` (120k iterations) + AES-256-GCM**, and view-key delegation defaults strictly **OFF**.

---

## 3. Commerce Privacy: Automatic Tracking Deletion on Positive Feedback

Marketplace metadata is often the biggest leak in payment-only privacy systems. DTRA Quantum protects it end to end:

- **While In Transit:** Plaintext tracking numbers never enter ledger blocks or P2P wire snapshots. Sellers commit salted `SHA3-256` hashes (`tracking_hash=...`) and seal the preimage to the buyer via `ML-KEM-768 + AES-256-GCM`.
- **Upon Positive Feedback (4–5★ + Armored `ML-DSA-65` PGP Approval):**
  - Clears `trackingCarrier`, `trackingNumber`, `trackingStatus` (`DELETED_ON_POSITIVE_FEEDBACK`), and `deliveredAtMillis` in Room.
  - Purges the escrow's tracking commitment from `DtraEscrowTrackFeedbackV1` (negative feedback disputes retain tracking).
  - Deletes pending `ESCROW_TRACKING` records and purges sealed tracking records (`carrier=;tracking_hash=;status=DELETED_ON_POSITIVE_FEEDBACK`).
  - Strips all tracking fields from P2P wire DTOs so connected peers purge their copies automatically on sync.
  - Keeps chain audit verification green **only** when backed by a signed `ESCROW_RELEASE` record containing `tracking=DELETED_ON_POSITIVE_FEEDBACK`.
- **Anonymous Listings & Protected NFTs:** Anonymous listings generate **per-trade ephemeral keypairs**, and Product Image NFTs unlock full resolution only under `FLAG_SECURE`.
- **RAM-Only Ephemeral PGP Chat (`FLAG_SECURE`):** `PgpMessageEngine.kt` keeps private peer messages strictly in `CharArray` RAM buffers wiped with `\u0000` on TTL (`10s–15m`), **Burn on View** (`5s`), remote `ChatWipeSignal`, or panic wipe—zero Room chat tables exist.

---

## 4. Smart Contracts v2.1.0 & Admin Controls

All five portable JSON manifests in `/contracts/` and executable Kotlin contracts in `app/src/main/java/com/example/dlt/contracts/` are synchronized at **v2.1.0**:

| Contract | Address | Key v2.1.0 Features |
|---|---|---|
| **`DtraProductMarketV1`** | `0.0.1464649-MKT` | Default-ON anonymous listings, per-trade ephemeral listing keys, custom categories, `FLAG_SECURE` Image NFTs |
| **`DtraEscrowTrackFeedbackV1`** | `0.0.1464649-ESC` | Salted `SHA3-256` tracking commitments, **auto-delete tracking on positive feedback**, `wipeEphemeralChat` signal |
| **`DtraCsvSafethSwapV1`** | `0.0.1464649-CSV` | Real exported CSV only, `SHA3-256` PII redaction, anti-replay digest guard |
| **`DtraWalletVaultV1`** | `0.0.1464649-WLT` | Multi-token treasury (`SAFETH $0.10`, `SFT $1.00`, `DTRA $10+` Oracle), denomination buckets, 1-click launch |
| **`DtraConfidentialPrivacyV1`** | `0.0.1464649-ZKP` | Canonical nullifier `verifyDagRingTransfer`, `verifyBucketConservation`, `verifyEphemeralPgpSession` |

Inside **Wallet → Admin Control Wallet** (`JoeTattooski@gmail.com`):
- **One-Click Launch All 3 Tokens & 5 Smart Contracts** for instant genesis deployment.
- **Threshold Reset & Redeploy 5 SC (3/4 PQ)** enforcing 3-of-4 verified PQC validator signatures on mainnet (single-admin bypass is dev-only).

---

## 5. Multi-Token Economy, Real CSV & Live 10-Point Parity Gate

- **Tokens:** `SAFETH` (`3.14B` genesis, `$0.10` peg, admin mintable, `0.0005 SAFETH` team reserve), `SFT` (`21M` hard cap, `$1.00`), and `DTRA` (`10M` hard cap, `$10.00` base fluctuating `$1.00–$100.00` via deterministic `DtraPriceOracle`).
- **Real CSV Only & Direct Rails:** Genuine `Amazon`/`eBay`/`Temu`/`Facebook` CSV exports with on-device `SHA3-256` PII redaction; Cash App (`$Safeth`), BTC, HBAR, ETH, and MoonPay rails.
- **Honest 10-Point Parity Gate (`AuditScreen`):** On a fresh genesis node, canonical nullifiers (#1), tracking auto-delete (#7), ephemeral listing keys (#8), and Keystore/3-of-4 quorum/view-key OFF (#10) report **`VERIFIED`**, while gamma prior (#2) and lattice range proofs (#3) show **`TESTNET SPEC`**, pool/subnet thresholds (#4, #5) show **`PENDING`**, unbound Tor/I2P proxy (#6) shows **`NO PROXY`**, and external review (#9) shows **`AUDIT NEEDED`**.

---

## 6. Verified Build & Automated Test Summary (**60 / 60 Passing**)

Verified on **December 19, 2026** via `./gradlew :app:testDebugUnitTest --no-daemon` and `compile_applet`:

- **`60 / 60` tests passed** (`0` failed, `0` errors, `0` skipped) across **13 test suites**, including:
  - `PrivacyHardeningP0ToP3Test` (**8/8**, `0.549 s`) — canonical nullifiers, gamma replay, bucket conservation, **exact derived epsilon bound**, onion invites, tracking shielding & **auto-delete on positive feedback**, **`GammaCalibrationTool` (<500 vs >=500)**, `PENDING_TRANSPORT` vs `PASS`, and **3-of-4 PQ threshold reset quorum**.
  - `SmartContractV2AndOneClickLaunchTest` (**6/6**, `0.749 s`) — v2.1.0 contracts, one-click launch, anonymous market listings, ring-proof checks.
  - `DagRingSignatureTest` (**1/1**), `EphemeralPgpChatTest` (**3/3**), `P2pMeshTest` (**1/1**), `PlatformStressTest` (**5/5**, `15.478 s`), `DltQuantumTest` (**7/7**), `DtraTokenRegistryTest` (**10/10**), `DtraPriceOracleTest` (**3/3**), `DtraTransactionPolicyTest` (**5/5**), `TokenPurchaseManagerTest` (**9/9**), `ExampleRobolectricTest` (**1/1**), `ExampleUnitTest` (**1/1**).
- Reproducible cross-platform builds via `./build-android.sh`, `build-windows.bat`, and `.github/workflows/build.yml`.

---

## Conclusion

DTRA Quantum **v31.0** closes the gap between privacy ambition and engineering honesty: exact derived relay bounds, 3-of-4 PQ threshold resets on mainnet, real Tor/I2P SOCKS5 probing with truthful `NO PROXY` reporting, an explicit `INHERITED_MONERO_PRIOR` gamma status paired with `GammaCalibrationTool`, a complete `docs/EXTERNAL_AUDIT_PACKET.md`, synchronized **v2.1.0** smart contracts, automatic tracking deletion on positive feedback, and **60/60 passing tests**.

*© 2026 Safeth Ministries. All Rights Reserved.*
