# DTRA Quantum: Hardened Post-Quantum P2P Commerce, Canonical ML-LSAG v2 Ring Signatures, Zero-Trace Tracking Deletion, and Smart Contracts v2.1.0

**By Rev. Joseph W. Lathus — Safeth Ministries**  
*Protocol Overview & Current Build Report — DTRA Sovereign P2P Mainnet (`dtra-pqc-p2p-mainnet-v1` • `0.0.1464649`)*  
*December 19, 2026 • Android Build v30.0 (`versionCode = 30`, `com.aistudio.dtraquantum.vqxkzm`) • Contracts v2.1.0 • © 2026 Safeth Ministries*

---

## Introduction: Closing Real Privacy Gaps on a Zero-Server Post-Quantum Mesh

Most privacy coins and mobile wallets still face two tough realities: **quantum-vulnerable elliptic curves** and **leaked metadata** from centralized servers, weak ring composition, raw IP invites, or persistent trade tracking logs.

**DTRA Quantum**—engineered by **Safeth Ministries** for Android (`minSdk = 24`, `targetSdk = 37`) with reproducible **Android (`build-android.sh`)** and **Windows (`build-windows.bat`)** builds—eliminates centralized cloud backends completely (no Firebase, no Firestore, no Google Sign-In). Build **v30.0** completes a full **P0–P3 privacy hardening pass**, upgrades all five smart contracts to **v2.1.0** with **one-click launch and Reset & Redeploy** in the Admin Control Wallet, and enforces **automatic deletion of all tracking information upon positive feedback**.

Every participating phone runs **four post-quantum validator nodes** (`ML-DSA-65`, `ML-DSA-65`, `ML-DSA-87`, and `SLH-DSA-128f`, each paired with `ML-KEM-768`) directly over a sovereign TCP + LAN NSD + hardened Dandelion++ mesh.

---

## 1. P0 Cryptographic Upgrades: Canonical Nullifiers, Separated Rings & Denomination Buckets

In earlier prototypes, allowing a user-chosen `spendNonce` or mixing validator identities into spend rings could weaken real-world linkability guarantees. Build **v30.0** fixes all four P0 items directly in `DagRingSignatureEngine.kt` and `DagPrivacyPrimitives.kt`:

- **Canonical Per-Coin Nullifiers (P0-1):** `spendNonce := SHA3-256("DTRA-NULLIFIER-V1" || oneTimeOutputPubKey || assetId)`. Verifiers recompute the nullifier strictly from the declared input and reject any spoofed nonce or duplicate key image globally across DAG state.
- **Separated `SPEND` vs. `ATTESTATION` Rings (P0-2):** Spend rings admit **only unspent ledger outputs** of matching asset and denomination bucket—never validator or live peer keys. Until a pool reaches **`2,000` eligible outputs**, `AuditScreen` displays an honest bootstrapping banner rather than overstating anonymity.
- **Published Deterministic Gamma Sampler & Larger Rings (P0-3):** Ring minimums rose from 11 to **`16 min / 32 target`**, sampled via **`GAMMA-AGE-V1`** (`GAMMA_SHAPE = 19.28`, `GAMMA_RATE = 1.61`) with byte-for-byte replay checking (`replayVerifySpendRing`).
- **Denomination Bucket Conservation & SHA3 Fallback (P0-4):** Discrete denomination buckets enforce exact `sum(inputs) = sum(outputs) + sum(fees)` live inside `DtraConfidentialPrivacyV1.verifyBucketConservation`, while every ring proof binds a conservative **`DTRA-HASH-RING-FALLBACK-SHA3-V1`** digest.

---

## 2. P1 Network Hardening: Dandelion++ Without Origin IDs & Onion Invites

To close the network metadata surface, DTRA Quantum upgrades `DtraP2pMeshEngine.kt` and `P2pProtocol.kt`:

- **No `originPeerId` on Relay Packets:** `DandelionStemRelay` strips sender identity completely, using rotating per-hop `rendezvousTag` values, randomized stem length (`2..4` hops), randomized hop delays (`120..650 ms`), and fixed-bucket packet padding (`1,024 B`).
- **Published Passive Adversary Bound:** Exposes an analytical upper bound (`epsilon`) on origin-identification probability against `k` colluding relays out of `N`.
- **Eclipse Resistance & Peer Scoring:** Tracks `/24` IPv4 subnet diversity (`>= 4` target) and ASN diversity (`>= 2` target), scoring peers and blacklisting relay deviations.
- **Zero-IP Onion Rendezvous Invites:** Shareable invite URIs encode **`dtra-peer://<v3onion>.onion:<port>?rdv=...`**—no raw IP address is exposed in pairing links.

---

## 3. P2 Commerce Privacy: Automatic Tracking Deletion on Positive Feedback & Ephemeral Trade Keys

Marketplace metadata is often the biggest blind spot in payment-only privacy coins. DTRA Quantum closes it end to end:

- **Salted Tracking Commitments While In Transit:** Plaintext tracking numbers never appear in ledger blocks or P2P wire snapshots. Sellers commit `tracking_hash = SHA3-256("DTRA-TRACK-V1|" + tracking + "|" + salt)` and seal the preimage to the buyer via `ML-KEM-768 + AES-256-GCM`.
- **Automatic Deletion Upon Positive Feedback:** The moment a buyer submits **positive feedback (4–5★) + armored `ML-DSA-65` PGP approval**, DTRA Quantum automatically wipes **all** tracking data everywhere:
  - Clears `trackingCarrier`, `trackingNumber`, `trackingStatus` (`DELETED_ON_POSITIVE_FEEDBACK`), and `deliveredAtMillis` in Room.
  - Purges the escrow's tracking commitment from `DtraEscrowTrackFeedbackV1`.
  - Deletes pending `ESCROW_TRACKING` records and crypto-shreds sealed tracking records (`carrier=;tracking_hash=;status=DELETED_ON_POSITIVE_FEEDBACK`).
  - Strips all tracking fields from P2P wire DTOs so connected peers purge their copies automatically on sync.
  - Keeps ledger audit verification 100% green **only** when backed by a valid, signed `ESCROW_RELEASE` record—preventing tampering on open or disputed orders (negative feedback keeps dispute tracking intact).
- **Per-Trade Ephemeral Listing Keys:** Anonymous listings generate fresh ephemeral listing PGP keypairs per item and mask seller addresses automatically.
- **Protected Image NFTs (`FLAG_SECURE`):** Blurred in previews and unlocked full-resolution only under Android's screenshot-blocking `FLAG_SECURE`.

---

## 4. RAM-Only Ephemeral PGP P2P Messaging (`FLAG_SECURE`)

`PgpMessageEngine.kt` and `MessagesScreen.kt` keep private peer chat strictly in volatile memory:

- **Double-Sealed PQC PGP:** `ML-DSA-65` ASCII-armored PGP blocks encrypted inside `ML-KEM-768 + AES-256-GCM` envelopes sent directly over TCP sockets.
- **Zero Disk / Zero Database Traces:** Room SQLite v6 contains **zero chat or message tables** (verified automatically by `EphemeralPgpChatTest`).
- **Active Destruction:** `CharArray` buffers overwrite with `\u0000` on TTL expiry (`10s–15m`), **Burn on View** (`5s`), manual wipe, **Panic Wipe All**, remote peer `ChatWipeSignal`, or ViewModel teardown, shielded by `FLAG_SECURE`.

---

## 5. Smart Contracts v2.1.0 & Admin One-Click Launch + Reset/Redeploy

All five modular contracts in `/contracts/` and `app/src/main/java/com/example/dlt/contracts/` are upgraded to **v2.1.0**:

| Contract | Address | Key v2.1.0 Features |
|---|---|---|
| **`DtraProductMarketV1`** | `0.0.1464649-MKT` | Default-ON anonymous listings, per-trade ephemeral listing keys, custom categories, `FLAG_SECURE` Image NFTs |
| **`DtraEscrowTrackFeedbackV1`** | `0.0.1464649-ESC` | Salted `SHA3-256` tracking commitments, **auto-delete tracking on positive feedback**, `wipeEphemeralChat` signal |
| **`DtraCsvSafethSwapV1`** | `0.0.1464649-CSV` | Real exported CSV only, `SHA3-256` PII redaction, anti-replay digest guard |
| **`DtraWalletVaultV1`** | `0.0.1464649-WLT` | Multi-token treasury (`SAFETH $0.10`, `SFT $1.00`, `DTRA $10+` Oracle), denomination buckets, 1-click launch |
| **`DtraConfidentialPrivacyV1`** | `0.0.1464649-ZKP` | Canonical nullifier `verifyDagRingTransfer`, `verifyBucketConservation`, `verifyEphemeralPgpSession` |

Inside **Wallet → Admin Control Wallet** (`JoeTattooski@gmail.com`), admins now have:
- **One-Click Launch All 3 Tokens & 5 Smart Contracts** for instant genesis deployment.
- **Individual Deploy Buttons** for tokens or contracts.
- **Reset & Redeploy 5 Contracts (v2.1.0)** to clear cached contract runtime state (`spentKeyImages`, `seenDatasetDigests`, tracking caches, and threat counters) and redeploy all 5 v2.1.0 contracts cleanly on a fresh consensus round.

---

## 6. Keystore Identity Vault & Live 10-Point Monero Parity Gate

- **Encrypted Local Vault (`P2pIdentityManager.kt`):** Identity secrets are wrapped via Android Keystore AES-256-GCM (StrongBox → TEE → JVM fallback on unit test hosts).
- **Encrypted Backups:** Exported backups use **`PBKDF2WithHmacSHA256` (120,000 iterations) + AES-256-GCM**.
- **View-Key Delegation Default OFF:** `viewKeyDelegationEnabled` defaults strictly to `false`.
- **Honest Parity Reporting (`AuditScreen`):** The live 10-point `MoneroParityGate` clearly distinguishes **`PASS`** (canonical nullifiers, separated rings, gamma sampler, bucket conservation, onion invites, tracking deletion, Keystore vault), **`PENDING_POOL`** (`2,000` spend outputs and `>= 4` `/24` subnets), and **`EXTERNAL_AUDIT`** (independent third-party academic cryptanalysis).

---

## 7. Multi-Token Economy, Real CSV & Direct Purchase Rails

- **Three-Token Ecosystem:** `SAFETH` (`3.14B` genesis, `$0.10` peg, `0.0005 SAFETH` team reserve), `SFT` (`21M` hard cap, `$1.00`), and `DTRA` (`10M` hard cap, `$10.00` base fluctuating `$1.00–$100.00` via deterministic `DtraPriceOracle`).
- **Real CSV Only:** Genuine `Amazon`, `eBay`, `Temu`, and `Facebook` exports via Android's document picker with on-device `SHA3-256` PII redaction.
- **Direct Rails:** Cash App (`$Safeth`), BTC, HBAR, ETH, and MoonPay card checkout with instant deposit popups and cash-register audio alerts.

---

## 8. Verified Build & Automated Test Summary (**60 / 60 Passing**)

Verified on **December 19, 2026** via `./gradlew :app:testDebugUnitTest --no-daemon` and `compile_applet`:

- **`60 / 60` tests passed** (`0` failed, `0` errors, `0` skipped) across **13 test suites**, including:
  - `PrivacyHardeningP0ToP3Test` (**8/8**) — canonical nullifiers, gamma replay, bucket conservation, onion invites, tracking shielding, **automatic tracking deletion on positive feedback**, encrypted Keystore vault, and **v2.1.0 contract reset & redeploy**.
  - `SmartContractV2AndOneClickLaunchTest` (**6/6**) — v2.1.0 contracts, one-click launch, anonymous market listings, and ring-proof checks.
  - `DagRingSignatureTest` (**1/1**), `EphemeralPgpChatTest` (**3/3**), `P2pMeshTest` (**1/1**), `PlatformStressTest` (**5/5**), `DltQuantumTest` (**7/7**), `DtraTokenRegistryTest` (**10/10**), `DtraPriceOracleTest` (**3/3**), `DtraTransactionPolicyTest` (**5/5**), `TokenPurchaseManagerTest` (**9/9**), `ExampleRobolectricTest` (**1/1**), `ExampleUnitTest` (**1/1**).
- Reproducible cross-platform builds via `./build-android.sh`, `build-windows.bat`, and `.github/workflows/build.yml`.

---

## Conclusion

With **canonical per-coin nullifiers**, **separated `SPEND`/`ATTESTATION` rings**, **hardened Dandelion++ with `.onion` invites**, **salted tracking commitments that auto-delete completely on positive feedback**, **RAM-only `FLAG_SECURE` PGP chat**, **Keystore-wrapped identity vaults**, **v2.1.0 smart contracts with one-click launch and Reset & Redeploy**, and **60/60 passing tests**, DTRA Quantum v30.0 replaces promises with auditable code—while remaining transparent about the live network scale and external cryptanalysis needed next.

*© 2026 Safeth Ministries. All Rights Reserved.*
